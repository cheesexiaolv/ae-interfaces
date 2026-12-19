package com.cheesexiaolv.aeinterfaces.blockentity;

import appeng.api.config.Actionable;
import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.api.config.YesNo;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigurableObject;
import appeng.api.util.INetworkToolAware;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.me.InWorldGridNode;
import appeng.me.helpers.MachineSource;
import appeng.util.ConfigInventory;
import appeng.util.Platform;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.block.InterportBlock;
import com.cheesexiaolv.aeinterfaces.init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import com.cheesexiaolv.aeinterfaces.logic.InterportBufferStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 跨网络 IO 端口。
 *
 * <p>单方块实体挂载两个互不相连的网格节点（默认正面 = A、背面 = B，可在 GUI 中自定义为任意两个不重合的面），
 * 两侧各消耗 1 频道。支持：
 * <ul>
 *   <li>9 槽配置（标记物品 / 源网保留下限 K / 缓存上限 C）；</li>
 *   <li>A→B / B→A 方向切换、推（PUSH，直传）/ 拉（PULL，挂载缓存）模式切换；</li>
 *   <li>低频大批量（默认，低 MSPT：4096×2^n op / ~10t）/ 高频（512×2^n op / 1t）双频率模式；</li>
 *   <li>升级槽 ×4：速度卡 ×3 + 红石卡 ×1（原版 {@link Settings#REDSTONE_CONTROLLED}）；</li>
 *   <li>20-tick 滑动窗口吞吐速率统计与槽位状态码；</li>
 *   <li>改槽 / 清槽 / 调低 C / 拆方块严格守恒。</li>
 * </ul>
 */
public class InterportBlockEntity extends AENetworkedBlockEntity implements INetworkToolAware, IGridTickable,
        IUpgradeableObject, IConfigurableObject {

    public static final int SLOTS = 9;
    public static final int UPGRADE_SLOTS = 4;
    private static final long LOW_RATE_BASE = 4096L;
    private static final long HIGH_RATE_BASE = 512L;
    private static final long DEFAULT_ITEM_CAP = 1024L;
    private static final long DEFAULT_OTHER_CAP = 64L;
    private static final int LOW_MIN_INTERVAL = 9;
    private static final int LOW_MAX_INTERVAL = 11;
    private static final int RATE_WINDOW = 20;
    private static final Direction DEFAULT_FACING = Direction.NORTH;

    // 槽位状态码（供 GUI @GuiSync 使用）
    public static final int STATUS_EMPTY = 0;
    public static final int STATUS_ACTIVE = 1;
    public static final int STATUS_WAIT_KEEP = 2;
    public static final int STATUS_BACKPRESSURE = 3;
    public static final int STATUS_REDSTONE_OFF = 4;
    public static final int STATUS_OFFLINE = 5;

    // 网络连接状态码（供 GUI @GuiSync 使用）
    public static final int GRID_OFFLINE = 0;
    public static final int GRID_NO_CHANNEL = 1;
    public static final int GRID_ONLINE = 2;

    public enum TransferDirection {
        A_TO_B,
        B_TO_A
    }

    public enum TransferMode {
        PUSH,
        PULL
    }

    public enum FrequencyMode {
        LOW,
        HIGH
    }

    public static long defaultCapFor(AEKey key) {
        if (key instanceof AEItemKey) {
            return DEFAULT_ITEM_CAP;
        }
        return DEFAULT_OTHER_CAP * Math.max(1L, key.getAmountPerUnit());
    }

    private final IManagedGridNode nodeB = GridHelper
            .createManagedNode(this, NodeBListener.INSTANCE)
            .setInWorldNode(true)
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setTagName("node_b")
            .addService(IStorageProvider.class, mounts -> this.mountForSide(false, mounts));

    private final IActionSource actionSource = new MachineSource(this);
    private final ConfigInventory configInv = ConfigInventory.configTypes(SLOTS)
            .changeListener(this::onConfigInvChanged)
            .build();
    private final IUpgradeInventory upgrades =
            UpgradeInventories.forMachine(ModBlocks.INTERPORT.get(), UPGRADE_SLOTS, this::onUpgradesChanged);
    private final IConfigManager configManager;
    private final InterportBufferStorage bufferStorage;

    @Nullable
    private Direction customSideA;
    @Nullable
    private Direction customSideB;
    private TransferDirection direction = TransferDirection.A_TO_B;
    private TransferMode transferMode = TransferMode.PUSH;
    private FrequencyMode frequencyMode = FrequencyMode.LOW;
    private long lastLowWorkTick = Long.MIN_VALUE;
    private YesNo lastRedstoneState = YesNo.UNDECIDED;
    private boolean pendingPulse;
    private int roundRobin;

    // 20-tick 滑动窗口吞吐速率统计
    private final long[] rateBuckets = new long[RATE_WINDOW];
    private long lastRateTick = -1L;

    public InterportBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.INTERPORT.get(), pos, state);
    }

    public InterportBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.configManager = IConfigManager.builder(this::onConfigManagerChanged)
                .registerSetting(Settings.REDSTONE_CONTROLLED, RedstoneMode.IGNORE)
                .build();
        this.bufferStorage = new InterportBufferStorage(
                SLOTS,
                Component.translatable("block.ae_interfaces.interport"),
                this::onPullExtracted);

        this.getMainNode().setVisualRepresentation(new ItemStack(ModBlocks.INTERPORT.get()));
        // 仅在主节点注册 IGridTickable，避免两张网各 tick 一次
        this.getMainNode().addService(IGridTickable.class, this);
        // 两侧均注册 IStorageProvider，但 mountForSide 只在拉模式下挂给当前目标网
        this.getMainNode().addService(IStorageProvider.class, mounts -> this.mountForSide(true, mounts));
    }

    public ConfigInventory getConfigInventory() {
        return this.configInv;
    }

    public InterportBufferStorage getBufferStorage() {
        return this.bufferStorage;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return this.upgrades;
    }

    @Override
    public IConfigManager getConfigManager() {
        return this.configManager;
    }

    private long rateBudget() {
        int cards = Math.min(3, this.upgrades.getInstalledUpgrades(AEItems.SPEED_CARD));
        long base = this.frequencyMode == FrequencyMode.HIGH ? HIGH_RATE_BASE : LOW_RATE_BASE;
        return base << cards;
    }

    // ------------------------------------------------------------------ 吞吐速率统计

    private void recordMoved(long amount) {
        if (amount <= 0L) {
            return;
        }
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        long now = level.getGameTime();
        this.advanceRateWindow(now);
        this.rateBuckets[(int) Math.floorMod(now, RATE_WINDOW)] += amount;
    }

    private void advanceRateWindow(long now) {
        if (this.lastRateTick < 0L) {
            Arrays.fill(this.rateBuckets, 0L);
            this.lastRateTick = now;
            return;
        }
        long diff = now - this.lastRateTick;
        if (diff <= 0L) {
            return;
        }
        if (diff >= RATE_WINDOW) {
            Arrays.fill(this.rateBuckets, 0L);
        } else {
            for (long t = this.lastRateTick + 1L; t <= now; t++) {
                this.rateBuckets[(int) Math.floorMod(t, RATE_WINDOW)] = 0L;
            }
        }
        this.lastRateTick = now;
    }

    public long getRatePerSecond() {
        Level level = this.getLevel();
        if (level != null && !level.isClientSide()) {
            this.advanceRateWindow(level.getGameTime());
        }
        long sum = 0L;
        for (long bucket : this.rateBuckets) {
            sum += bucket;
        }
        return sum;
    }

    private void onPullExtracted(long amount) {
        this.recordMoved(amount);
        this.saveChanges();
        this.wakeTicker();
    }

    // ------------------------------------------------------------------ 守恒

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (ItemStack stack : this.upgrades) {
            if (!stack.isEmpty()) {
                drops.add(stack);
            }
        }
        // 拆方块前先尝试退回在线网络（流体/化学品等无法以物品形式掉落，优先退回网内保住守恒）
        for (int i = 0; i < SLOTS; i++) {
            AEKey key = this.bufferStorage.getKey(i);
            long amount = this.bufferStorage.getBuffered(i);
            if (key != null && amount > 0L) {
                long remaining = this.refundToNetworks(key, amount);
                if (remaining > 0L) {
                    key.addDrops(remaining, drops, level, pos);
                }
                this.bufferStorage.clearBuffered(i);
            }
        }
    }

    /** 优先把缓存退回在线源网，其次在线目标网；返回仍未退回的剩余数量。 */
    private long refundToNetworks(AEKey key, long amount) {
        if (key == null || amount <= 0L) {
            return 0L;
        }
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return amount;
        }
        boolean aToB = this.direction == TransferDirection.A_TO_B;
        IGrid first = aToB ? this.gridA() : this.gridB();
        IGrid second = aToB ? this.gridB() : this.gridA();
        boolean firstActive = aToB ? this.getMainNode().isActive() : this.nodeB.isActive();
        boolean secondActive = aToB ? this.nodeB.isActive() : this.getMainNode().isActive();

        long remaining = amount;
        if (first != null && firstActive) {
            remaining -= StorageHelper.poweredInsert(
                    first.getEnergyService(), first.getStorageService().getInventory(), key, remaining, this.actionSource);
        }
        if (remaining > 0L && second != null && secondActive) {
            remaining -= StorageHelper.poweredInsert(
                    second.getEnergyService(), second.getStorageService().getInventory(), key, remaining, this.actionSource);
        }
        return remaining;
    }

    /** 守恒：改槽/清槽前把该槽已有缓存退回在线网络，剩余在方块位置掉落。 */
    private void refundOrDropBuffer(int slot) {
        AEKey key = this.bufferStorage.getKey(slot);
        long amount = this.bufferStorage.getBuffered(slot);
        if (key == null || amount <= 0L) {
            this.bufferStorage.clearBuffered(slot);
            return;
        }
        Level level = this.getLevel();
        if (level != null && !level.isClientSide()) {
            long remaining = this.refundToNetworks(key, amount);
            if (remaining > 0L) {
                List<ItemStack> drops = new ArrayList<>();
                key.addDrops(remaining, drops, level, this.worldPosition);
                if (!drops.isEmpty()) {
                    Platform.spawnDrops(level, this.worldPosition, drops);
                }
            }
        }
        this.bufferStorage.clearBuffered(slot);
    }

    // ------------------------------------------------------------------ 调度 & 红石

    private void onConfigManagerChanged() {
        this.pendingPulse = false;
        this.saveChanges();
        this.refreshStorageMounts();
        this.wakeOrSleepTicker();
    }

    private void onUpgradesChanged() {
        this.pendingPulse = false;
        this.saveChanges();
        this.refreshStorageMounts();
        this.wakeOrSleepTicker();
    }

    public void updateRedstoneState() {
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        YesNo current = level.getBestNeighborSignal(this.worldPosition) != 0 ? YesNo.YES : YesNo.NO;
        if (this.lastRedstoneState != current) {
            boolean risingEdge = this.lastRedstoneState == YesNo.NO && current == YesNo.YES;
            this.lastRedstoneState = current;
            if (risingEdge
                    && this.upgrades.isInstalled(AEItems.REDSTONE_CARD)
                    && this.configManager.getSetting(Settings.REDSTONE_CONTROLLED) == RedstoneMode.SIGNAL_PULSE) {
                this.pendingPulse = true;
            }
            this.saveChanges();
            this.refreshStorageMounts();
            this.wakeOrSleepTicker();
        }
    }

    private boolean getRedstoneSignal() {
        if (this.lastRedstoneState == YesNo.UNDECIDED && this.getLevel() != null && !this.getLevel().isClientSide()) {
            this.lastRedstoneState = this.getLevel().getBestNeighborSignal(this.worldPosition) != 0
                    ? YesNo.YES : YesNo.NO;
        }
        return this.lastRedstoneState == YesNo.YES;
    }

    public boolean isRedstoneEnabled() {
        if (!this.upgrades.isInstalled(AEItems.REDSTONE_CARD)) {
            return true;
        }
        RedstoneMode mode = this.configManager.getSetting(Settings.REDSTONE_CONTROLLED);
        return switch (mode) {
            case IGNORE -> true;
            case HIGH_SIGNAL -> this.getRedstoneSignal();
            case LOW_SIGNAL -> !this.getRedstoneSignal();
            case SIGNAL_PULSE -> this.pendingPulse;
        };
    }

    private void wakeTicker() {
        this.getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    private void wakeOrSleepTicker() {
        this.getMainNode().ifPresent((grid, node) -> {
            if (this.bufferStorage.hasAnyWork() && this.isRedstoneEnabled()) {
                grid.getTickManager().wakeDevice(node);
            } else {
                grid.getTickManager().sleepDevice(node);
            }
        });
    }

    // ------------------------------------------------------------------ 拉模式存储挂载

    private void mountForSide(boolean isSideA, IStorageMounts mounts) {
        if (this.transferMode != TransferMode.PULL) {
            return;
        }
        boolean targetIsA = this.direction == TransferDirection.B_TO_A;
        if (isSideA != targetIsA) {
            return;
        }
        if (!this.isRedstoneEnabled()) {
            return;
        }
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();
        if (gridA == null || gridB == null || gridA == gridB) {
            return;
        }
        if (!this.getMainNode().isActive() || !this.nodeB.isActive()) {
            return;
        }
        mounts.mount(this.bufferStorage, 0);
    }

    private void refreshStorageMounts() {
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        requestStorageProviderUpdate(this.getMainNode());
        requestStorageProviderUpdate(this.nodeB);
    }

    private static void requestStorageProviderUpdate(IManagedGridNode managedNode) {
        IGridNode node = managedNode.getNode();
        if (node != null && node.getGrid() != null) {
            IStorageProvider.requestUpdate(managedNode);
        }
    }

    // ---- ConfigInventory 监听与同步 ----

    private void onConfigInvChanged() {
        boolean changed = false;
        for (int i = 0; i < SLOTS; i++) {
            AEKey newKey = this.configInv.getKey(i);
            AEKey oldKey = this.bufferStorage.getKey(i);
            if (oldKey != null ? !oldKey.equals(newKey) : newKey != null) {
                if (oldKey != null) {
                    this.refundOrDropBuffer(i);
                }
                this.bufferStorage.setKey(i, newKey);
                if (newKey != null && this.bufferStorage.getCap(i) <= 0L) {
                    this.bufferStorage.setCap(i, defaultCapFor(newKey));
                }
                changed = true;
            }
        }
        if (changed) {
            this.saveChanges();
            this.markForUpdate();
            this.refreshStorageMounts();
            this.wakeOrSleepTicker();
        }
    }

    private void syncConfigInv() {
        this.configInv.beginBatch();
        try {
            for (int i = 0; i < SLOTS; i++) {
                AEKey key = this.bufferStorage.getKey(i);
                this.configInv.setStack(i, key != null ? new GenericStack(key, 0L) : null);
            }
        } finally {
            this.configInv.endBatchSuppressed();
        }
    }

    // ------------------------------------------------------------------ 6 面连接配置

    public Direction getFacing() {
        BlockState state = this.getBlockState();
        if (state != null && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        return DEFAULT_FACING;
    }

    public Direction getSideA() {
        return this.customSideA != null ? this.customSideA : this.getFacing();
    }

    public Direction getSideB() {
        Direction a = this.getSideA();
        if (this.customSideB != null && this.customSideB != a) {
            return this.customSideB;
        }
        return a.getOpposite();
    }

    public void setSideA(Direction dir) {
        if (dir == null) {
            return;
        }
        Direction oldA = this.getSideA();
        Direction oldB = this.getSideB();
        if (dir == oldA) {
            return;
        }
        if (dir == oldB) {
            // 撞面自动互换，保证硬约束 sideA != sideB
            this.customSideA = oldB;
            this.customSideB = oldA;
        } else {
            this.customSideA = dir;
            this.customSideB = oldB;
        }
        this.onSidesChanged();
    }

    public void setSideB(Direction dir) {
        if (dir == null) {
            return;
        }
        Direction oldA = this.getSideA();
        Direction oldB = this.getSideB();
        if (dir == oldB) {
            return;
        }
        if (dir == oldA) {
            this.customSideA = oldB;
            this.customSideB = oldA;
        } else {
            this.customSideA = oldA;
            this.customSideB = dir;
        }
        this.onSidesChanged();
    }

    public void resetSides() {
        this.customSideA = null;
        this.customSideB = null;
        this.onSidesChanged();
    }

    private void onSidesChanged() {
        this.applyExposedSides();
        this.syncBlockStateSides();
        Level level = this.getLevel();
        if (level != null && !level.isClientSide()) {
            this.invalidateCapabilities();
            level.updateNeighborsAt(this.worldPosition, this.getBlockState().getBlock());
        }
        this.saveChanges();
        this.markForUpdate();
        this.refreshStorageMounts();
        this.wakeTicker();
    }

    private void syncBlockStateSides() {
        Level level = this.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = this.getBlockState();
        if (!state.hasProperty(InterportBlock.SIDE_A) || !state.hasProperty(InterportBlock.SIDE_B)) {
            return;
        }
        Direction a = this.getSideA();
        Direction b = this.getSideB();
        if (state.getValue(InterportBlock.SIDE_A) != a || state.getValue(InterportBlock.SIDE_B) != b) {
            level.setBlock(this.worldPosition,
                    state.setValue(InterportBlock.SIDE_A, a).setValue(InterportBlock.SIDE_B, b),
                    Block.UPDATE_ALL);
        }
    }

    private void applyExposedSides() {
        this.getMainNode().setExposedOnSides(EnumSet.of(this.getSideA()));
        this.nodeB.setExposedOnSides(EnumSet.of(this.getSideB()));
    }

    // ------------------------------------------------------------------ 网格节点

    @Override
    protected IManagedGridNode createMainNode() {
        return GridHelper.createManagedNode(this, NodeAListener.INSTANCE)
                .setFlags(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.of(this.getSideA());
    }

    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        if (dir == this.getSideA()) {
            return exposedNode(this.getMainNode(), dir);
        }
        if (dir == this.getSideB()) {
            return exposedNode(this.nodeB, dir);
        }
        return null;
    }

    @Nullable
    private static IGridNode exposedNode(IManagedGridNode managedNode, Direction dir) {
        IGridNode node = managedNode.getNode();
        if (node instanceof InWorldGridNode inWorldNode && inWorldNode.isExposedOnSide(dir)) {
            return node;
        }
        return null;
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return (dir == this.getSideA() || dir == this.getSideB()) ? AECableType.SMART : AECableType.NONE;
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void onReady() {
        this.applyExposedSides();
        this.syncBlockStateSides();
        super.onReady();

        this.nodeB.setVisualRepresentation(new ItemStack(ModBlocks.INTERPORT.get()));
        this.nodeB.create(this.getLevel(), this.worldPosition);

        this.refreshStorageMounts();
        this.logGrids("onReady");
    }

    @Override
    protected void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation);
        this.applyExposedSides();
        this.syncBlockStateSides();
        this.refreshStorageMounts();
        this.logGrids("orientationChanged");
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        this.nodeB.saveToNBT(data);
        this.upgrades.writeToNBT(data, "upgrades", registries);
        this.configManager.writeToNBT(data, registries);
        data.putInt("lastRedstoneState", this.lastRedstoneState.ordinal());
        data.putString("dir", this.direction.name());
        data.putString("mode", this.transferMode.name());
        data.putString("freq", this.frequencyMode.name());
        if (this.customSideA != null) {
            data.putString("sideA", this.customSideA.getName());
        }
        if (this.customSideB != null) {
            data.putString("sideB", this.customSideB.getName());
        }
        this.bufferStorage.writeToNBT(data, registries);
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        super.loadTag(data, registries);
        this.nodeB.loadFromNBT(data);
        this.upgrades.readFromNBT(data, "upgrades", registries);
        this.configManager.readFromNBT(data, registries);

        if (data.contains("lastRedstoneState")) {
            int ord = data.getInt("lastRedstoneState");
            YesNo[] values = YesNo.values();
            if (ord >= 0 && ord < values.length) {
                this.lastRedstoneState = values[ord];
            }
        }
        if (data.contains("dir")) {
            try {
                this.direction = TransferDirection.valueOf(data.getString("dir"));
            } catch (IllegalArgumentException ignored) {
                this.direction = TransferDirection.A_TO_B;
            }
        }
        if (data.contains("mode")) {
            try {
                this.transferMode = TransferMode.valueOf(data.getString("mode"));
            } catch (IllegalArgumentException ignored) {
                this.transferMode = TransferMode.PUSH;
            }
        }
        if (data.contains("freq")) {
            try {
                this.frequencyMode = FrequencyMode.valueOf(data.getString("freq"));
            } catch (IllegalArgumentException ignored) {
                this.frequencyMode = FrequencyMode.LOW;
            }
        }
        this.customSideA = data.contains("sideA") ? Direction.byName(data.getString("sideA")) : null;
        this.customSideB = data.contains("sideB") ? Direction.byName(data.getString("sideB")) : null;
        if (this.customSideA != null && this.customSideA == this.customSideB) {
            this.customSideB = this.customSideA.getOpposite();
        }
        this.bufferStorage.readFromNBT(data, registries);
        this.syncConfigInv();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        this.nodeB.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.nodeB.destroy();
    }

    // ------------------------------------------------------------------ 搬运

    private IGrid gridA() {
        return this.getMainNode().getGrid();
    }

    private IGrid gridB() {
        return this.nodeB.getGrid();
    }

    public int getGridStateA() {
        return computeGridState(this.gridA(), this.getMainNode().isActive());
    }

    public int getGridStateB() {
        return computeGridState(this.gridB(), this.nodeB.isActive());
    }

    public int getGridSizeA() {
        IGrid grid = this.gridA();
        return grid == null ? 0 : grid.size();
    }

    public int getGridSizeB() {
        IGrid grid = this.gridB();
        return grid == null ? 0 : grid.size();
    }

    private static int computeGridState(@Nullable IGrid grid, boolean active) {
        if (grid == null) {
            return GRID_OFFLINE;
        }
        return active ? GRID_ONLINE : GRID_NO_CHANNEL;
    }

    public int getSlotStatusCode(int slot) {
        AEKey key = this.bufferStorage.getKey(slot);
        if (key == null) {
            return STATUS_EMPTY;
        }
        if (!this.isRedstoneEnabled()) {
            return STATUS_REDSTONE_OFF;
        }
        IGrid sourceGrid = this.direction == TransferDirection.A_TO_B ? this.gridA() : this.gridB();
        IGrid targetGrid = this.direction == TransferDirection.A_TO_B ? this.gridB() : this.gridA();
        if (sourceGrid == null || targetGrid == null || !this.getMainNode().isActive() || !this.nodeB.isActive()) {
            return STATUS_OFFLINE;
        }
        if (this.transferMode == TransferMode.PULL) {
            if (this.bufferStorage.getBuffered(slot) >= this.bufferStorage.getCap(slot) && this.bufferStorage.getCap(slot) > 0L) {
                return STATUS_BACKPRESSURE;
            }
        } else if (this.bufferStorage.getBuffered(slot) > 0L) {
            return STATUS_BACKPRESSURE;
        }
        long totalInSource = sourceGrid.getStorageService().getCachedInventory().get(key);
        if (totalInSource <= this.bufferStorage.getKeep(slot)) {
            return STATUS_WAIT_KEEP;
        }
        return STATUS_ACTIVE;
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(1, 40, !(this.bufferStorage.hasAnyWork() && this.isRedstoneEnabled()), 10);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!this.bufferStorage.hasAnyWork() || !this.isRedstoneEnabled()) {
            return TickRateModulation.SLEEP;
        }
        if (!this.getMainNode().isActive() || !this.nodeB.isActive()) {
            return TickRateModulation.SLOWER;
        }

        IGrid sourceGrid = this.direction == TransferDirection.A_TO_B ? this.gridA() : this.gridB();
        IGrid targetGrid = this.direction == TransferDirection.A_TO_B ? this.gridB() : this.gridA();
        if (sourceGrid == null || targetGrid == null || sourceGrid == targetGrid) {
            return TickRateModulation.SLEEP;
        }

        Level level = this.getLevel();
        if (this.frequencyMode == FrequencyMode.LOW && level != null) {
            long now = level.getGameTime();
            if (this.lastLowWorkTick != Long.MIN_VALUE && now - this.lastLowWorkTick < LOW_MIN_INTERVAL) {
                return TickRateModulation.SLOWER;
            }
            this.lastLowWorkTick = now;
        }

        MEStorage source = sourceGrid.getStorageService().getInventory();
        MEStorage target = targetGrid.getStorageService().getInventory();
        var sourceEnergy = sourceGrid.getEnergyService();
        var targetEnergy = targetGrid.getEnergyService();
        var cachedSource = sourceGrid.getStorageService().getCachedInventory();

        long budget = this.rateBudget();
        boolean moved = false;
        boolean bufferDirty = false;
        boolean moreWork = false;
        boolean pushMode = this.transferMode == TransferMode.PUSH;

        for (int step = 0; step < SLOTS && budget > 0L; step++) {
            int idx = (this.roundRobin + step) % SLOTS;
            AEKey key = this.bufferStorage.getKey(idx);
            if (key == null) {
                continue;
            }
            long perOp = Math.max(1L, key.getAmountPerOperation());
            long maxByBudget = budget > Long.MAX_VALUE / perOp ? Long.MAX_VALUE : budget * perOp;

            if (pushMode) {
                // 1) 推模式：先排空残留缓存（例如从拉模式切换过来时）
                long buffered = this.bufferStorage.getBuffered(idx);
                if (buffered > 0L) {
                    long wantDrain = Math.min(buffered, maxByBudget);
                    long inserted = StorageHelper.poweredInsert(targetEnergy, target, key, wantDrain, this.actionSource);
                    if (inserted > 0L) {
                        this.bufferStorage.consumeBuffered(idx, inserted);
                        long opsUsed = Math.max(1L, (inserted + perOp - 1L) / perOp);
                        this.recordMoved(opsUsed);
                        budget = Math.max(0L, budget - opsUsed);
                        maxByBudget = budget > Long.MAX_VALUE / perOp ? Long.MAX_VALUE : budget * perOp;
                        moved = true;
                        bufferDirty = true;
                        if (this.bufferStorage.getBuffered(idx) > 0L) {
                            moreWork = true;
                        }
                    }
                }

                // 2) 推模式直传：直接从源网移入目标网，不经 buffer 中转、预算只扣一次
                if (budget > 0L && this.bufferStorage.getBuffered(idx) == 0L) {
                    long totalInSource = cachedSource.get(key);
                    long allowedByKeep = Math.max(0L, totalInSource - this.bufferStorage.getKeep(idx));
                    long want = Math.min(allowedByKeep, maxByBudget);
                    if (want > 0L) {
                        long simGot = StorageHelper.poweredExtraction(
                                sourceEnergy, source, key, want, this.actionSource, Actionable.SIMULATE);
                        if (simGot > 0L) {
                            long simAccept = StorageHelper.poweredInsert(
                                    targetEnergy, target, key, simGot, this.actionSource, Actionable.SIMULATE);
                            if (simAccept > 0L) {
                                long got = StorageHelper.poweredExtraction(
                                        sourceEnergy, source, key, simAccept, this.actionSource, Actionable.MODULATE);
                                if (got > 0L) {
                                    long inserted = StorageHelper.poweredInsert(
                                            targetEnergy, target, key, got, this.actionSource, Actionable.MODULATE);
                                    if (inserted < got) {
                                        long leftover = got - inserted;
                                        long refunded = StorageHelper.poweredInsert(
                                                sourceEnergy, source, key, leftover, this.actionSource, Actionable.MODULATE);
                                        if (refunded < leftover) {
                                            this.bufferStorage.addBuffered(idx, leftover - refunded);
                                            bufferDirty = true;
                                        }
                                    }
                                    if (inserted > 0L) {
                                        long opsUsed = Math.max(1L, (inserted + perOp - 1L) / perOp);
                                        this.recordMoved(opsUsed);
                                        budget = Math.max(0L, budget - opsUsed);
                                        moved = true;
                                        if (allowedByKeep > inserted && simAccept == want) {
                                            moreWork = true;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 拉模式：按 K（源网保留下限）与 C（缓存上限）双重约束补货到只读挂载缓存
                long buffered = this.bufferStorage.getBuffered(idx);
                long cap = this.bufferStorage.getCap(idx);
                if (buffered < cap) {
                    long space = cap - buffered;
                    long totalInSource = cachedSource.get(key);
                    long allowedByKeep = Math.max(0L, totalInSource - this.bufferStorage.getKeep(idx));
                    long want = Math.min(Math.min(space, allowedByKeep), maxByBudget);
                    if (want > 0L) {
                        long got = StorageHelper.poweredExtraction(sourceEnergy, source, key, want, this.actionSource);
                        if (got > 0L) {
                            this.bufferStorage.addBuffered(idx, got);
                            long opsUsed = Math.max(1L, (got + perOp - 1L) / perOp);
                            this.recordMoved(opsUsed);
                            budget = Math.max(0L, budget - opsUsed);
                            moved = true;
                            bufferDirty = true;
                            if (space > got && allowedByKeep > got) {
                                moreWork = true;
                            }
                        }
                    }
                }
            }
        }

        this.roundRobin = (this.roundRobin + 1) % SLOTS;

        // 脉冲模式执行一轮后清除触发标志
        if (this.pendingPulse
                && this.upgrades.isInstalled(AEItems.REDSTONE_CARD)
                && this.configManager.getSetting(Settings.REDSTONE_CONTROLLED) == RedstoneMode.SIGNAL_PULSE) {
            this.pendingPulse = false;
            this.refreshStorageMounts();
        }

        // 仅在缓存实际变动时标脏存盘，推模式直传零区块 NBT 脏写开销
        if (bufferDirty) {
            this.saveChanges();
        }

        if (!moved) {
            return TickRateModulation.SLOWER;
        }
        if (this.frequencyMode == FrequencyMode.HIGH) {
            return (budget == 0L || moreWork) ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }
        if (budget == 0L || moreWork) {
            if (ticksSinceLastCall < LOW_MIN_INTERVAL) {
                return TickRateModulation.SLOWER;
            }
            if (ticksSinceLastCall > LOW_MAX_INTERVAL) {
                return TickRateModulation.FASTER;
            }
            return TickRateModulation.SAME;
        }
        return TickRateModulation.SLOWER;
    }

    // ------------------------------------------------------------------ 配置接口

    public TransferDirection getDirection() {
        return this.direction;
    }

    public void setDirection(TransferDirection direction) {
        if (this.direction == direction) {
            return;
        }
        this.direction = direction;
        this.saveChanges();
        this.markForUpdate();
        this.refreshStorageMounts();
        this.wakeTicker();
    }

    public TransferMode getTransferMode() {
        return this.transferMode;
    }

    public void setTransferMode(TransferMode mode) {
        if (this.transferMode == mode) {
            return;
        }
        this.transferMode = mode;
        this.saveChanges();
        this.markForUpdate();
        this.refreshStorageMounts();
        this.wakeTicker();
    }

    public FrequencyMode getFrequencyMode() {
        return this.frequencyMode;
    }

    public void setFrequencyMode(FrequencyMode mode) {
        if (mode == null || this.frequencyMode == mode) {
            return;
        }
        this.frequencyMode = mode;
        this.lastLowWorkTick = Long.MIN_VALUE;
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void setSlotItem(int slot, @Nullable AEKey key) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        AEKey oldKey = this.bufferStorage.getKey(slot);
        if (oldKey != null && !oldKey.equals(key)) {
            this.refundOrDropBuffer(slot);
        }
        this.bufferStorage.setKey(slot, key);
        if (key != null && this.bufferStorage.getCap(slot) <= 0L) {
            this.bufferStorage.setCap(slot, defaultCapFor(key));
        }
        this.configInv.beginBatch();
        try {
            this.configInv.setStack(slot, key != null ? new GenericStack(key, 0L) : null);
        } finally {
            this.configInv.endBatchSuppressed();
        }
        this.saveChanges();
        this.markForUpdate();
        this.refreshStorageMounts();
        this.wakeOrSleepTicker();
    }

    public void setSlotKeep(int slot, long keep) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        this.bufferStorage.setKeep(slot, keep);
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void setSlotCap(int slot, long cap) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        // 不截断已有缓存，让超出新 C 的部分继续输出至目标网
        this.bufferStorage.setCap(slot, cap);
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void clearSlot(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        this.refundOrDropBuffer(slot);
        this.bufferStorage.clearSlot(slot);
        this.configInv.beginBatch();
        try {
            this.configInv.setStack(slot, null);
        } finally {
            this.configInv.endBatchSuppressed();
        }
        this.saveChanges();
        this.markForUpdate();
        this.refreshStorageMounts();
    }

    public AEKey getSlotItem(int slot) {
        return this.bufferStorage.getKey(slot);
    }

    public long getSlotKeep(int slot) {
        return this.bufferStorage.getKeep(slot);
    }

    public long getSlotCap(int slot) {
        return this.bufferStorage.getCap(slot);
    }

    public long getSlotBuffered(int slot) {
        return this.bufferStorage.getBuffered(slot);
    }

    // ------------------------------------------------------------------ 客户端同步（仅配置变更时）

    @Override
    protected void writeToStream(RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeByte(this.getSideA().get3DDataValue());
        data.writeByte(this.getSideB().get3DDataValue());
        data.writeBoolean(this.direction == TransferDirection.B_TO_A);
        data.writeBoolean(this.transferMode == TransferMode.PULL);
        data.writeBoolean(this.frequencyMode == FrequencyMode.HIGH);
    }

    @Override
    protected boolean readFromStream(RegistryFriendlyByteBuf data) {
        boolean changed = super.readFromStream(data);
        Direction a = Direction.from3DDataValue(data.readByte());
        Direction b = Direction.from3DDataValue(data.readByte());
        TransferDirection dir = data.readBoolean() ? TransferDirection.B_TO_A : TransferDirection.A_TO_B;
        TransferMode mode = data.readBoolean() ? TransferMode.PULL : TransferMode.PUSH;
        FrequencyMode freq = data.readBoolean() ? FrequencyMode.HIGH : FrequencyMode.LOW;
        if (!a.equals(this.customSideA) || !b.equals(this.customSideB)
                || dir != this.direction || mode != this.transferMode || freq != this.frequencyMode) {
            this.customSideA = a;
            this.customSideB = b;
            this.direction = dir;
            this.transferMode = mode;
            this.frequencyMode = freq;
            changed = true;
        }
        return changed;
    }

    // ------------------------------------------------------------------ 状态查询

    public Component describeNetwork() {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();
        boolean sameGrid = gridA != null && gridA == gridB;

        String a = gridA == null ? "未联网" : "在线(" + gridA.size() + " 个节点)";
        String b = gridB == null ? "未联网" : "在线(" + gridB.size() + " 个节点)";
        String rs = this.isRedstoneEnabled() ? "允许运行" : "红石停机";

        return Component.literal("[AE 接口] 面 " + this.getSideA().getName() + " = 网络 A：" + a
                + "；面 " + this.getSideB().getName() + " = 网络 B：" + b
                + "；合并：" + (sameGrid ? "是（异常！）" : "否")
                + "；方向：" + (this.direction == TransferDirection.A_TO_B ? "A→B" : "B→A")
                + "；模式：" + (this.transferMode == TransferMode.PULL ? "拉(PULL)" : "推(PUSH)")
                + "；频率：" + (this.frequencyMode == FrequencyMode.HIGH ? "高频(HIGH)" : "低频(LOW)")
                + "；红石：" + rs
                + "；缓存：" + this.bufferStorage.totalBuffered());
    }

    public Component describeSlot(int slot) {
        AEKey key = this.bufferStorage.getKey(slot);
        if (key == null) {
            return Component.literal("[" + slot + "] （空）");
        }
        return Component.literal("[" + slot + "] " + key.getDisplayName().getString()
                + " · K=" + this.bufferStorage.getKeep(slot)
                + " · C=" + this.bufferStorage.getCap(slot)
                + " · 缓存=" + this.bufferStorage.getBuffered(slot));
    }

    public void writeTooltipData(CompoundTag tag) {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();

        tag.putString("sideA", this.getSideA().getName());
        tag.putString("sideB", this.getSideB().getName());
        tag.putBoolean("aOnline", gridA != null);
        tag.putBoolean("bOnline", gridB != null);
        tag.putInt("aSize", gridA == null ? 0 : gridA.size());
        tag.putInt("bSize", gridB == null ? 0 : gridB.size());
        tag.putBoolean("aActive", this.getMainNode().isActive());
        tag.putBoolean("bActive", this.nodeB.isActive());
        tag.putBoolean("same", gridA != null && gridA == gridB);
        tag.putString("dir", this.direction == TransferDirection.A_TO_B ? "A→B" : "B→A");
        tag.putString("mode", this.transferMode == TransferMode.PULL ? "拉" : "推");
        tag.putString("freq", this.frequencyMode == FrequencyMode.HIGH ? "高频" : "低频");
        tag.putBoolean("rsOff", !this.isRedstoneEnabled());
        tag.putLong("buffered", this.bufferStorage.totalBuffered());
        tag.putInt("configured", this.bufferStorage.configuredCount());
    }

    @Override
    public boolean showNetworkInfo(UseOnContext context) {
        if (context.getLevel().isClientSide()) {
            return true;
        }
        Player player = context.getPlayer();
        if (player != null) {
            player.displayClientMessage(this.describeNetwork(), false);
        }
        return true;
    }

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        if (reason == IGridNodeListener.State.GRID_BOOT || reason == IGridNodeListener.State.CHANNEL
                || reason == IGridNodeListener.State.POWER) {
            this.refreshStorageMounts();
            this.wakeOrSleepTicker();
            if (reason == IGridNodeListener.State.GRID_BOOT) {
                this.logGrids("main GRID_BOOT");
            }
        }
    }

    void onNodeBStateChanged(IGridNodeListener.State state) {
        if (state == IGridNodeListener.State.GRID_BOOT || state == IGridNodeListener.State.CHANNEL
                || state == IGridNodeListener.State.POWER) {
            this.refreshStorageMounts();
            this.wakeOrSleepTicker();
            if (state == IGridNodeListener.State.GRID_BOOT) {
                this.logGrids("nodeB GRID_BOOT");
            }
        }
    }

    private void logGrids(String why) {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();
        boolean sameGrid = gridA != null && gridA == gridB;
        AeInterfaces.LOGGER.debug(
                "[ae_interfaces] {} @{}: A({}) grid={} size={} | B({}) grid={} size={} | sameGrid={}",
                why, this.worldPosition,
                this.getSideA(),
                gridA == null ? "null" : Integer.toHexString(System.identityHashCode(gridA)),
                gridA == null ? -1 : gridA.size(),
                this.getSideB(),
                gridB == null ? "null" : Integer.toHexString(System.identityHashCode(gridB)),
                gridB == null ? -1 : gridB.size(),
                sameGrid);
    }

    private static final class NodeAListener implements IGridNodeListener<InterportBlockEntity> {
        static final NodeAListener INSTANCE = new NodeAListener();

        @Override
        public void onSaveChanges(InterportBlockEntity owner, IGridNode node) {
            owner.saveChanges();
        }

        @Override
        public void onInWorldConnectionChanged(InterportBlockEntity owner, IGridNode node) {
            AeInterfaces.LOGGER.debug("[ae_interfaces] nodeA connection changed @{}", owner.worldPosition);
        }

        @Override
        public void onStateChanged(InterportBlockEntity owner, IGridNode node, State state) {
            owner.onMainNodeStateChanged(state);
        }
    }

    private static final class NodeBListener implements IGridNodeListener<InterportBlockEntity> {
        static final NodeBListener INSTANCE = new NodeBListener();

        @Override
        public void onSaveChanges(InterportBlockEntity owner, IGridNode node) {
            owner.saveChanges();
        }

        @Override
        public void onInWorldConnectionChanged(InterportBlockEntity owner, IGridNode node) {
            AeInterfaces.LOGGER.debug("[ae_interfaces] nodeB connection changed @{}", owner.worldPosition);
        }

        @Override
        public void onStateChanged(InterportBlockEntity owner, IGridNode node, State state) {
            owner.onNodeBStateChanged(state);
        }
    }
}
