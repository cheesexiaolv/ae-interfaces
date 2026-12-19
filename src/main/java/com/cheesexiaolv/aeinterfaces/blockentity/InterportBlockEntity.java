package com.cheesexiaolv.aeinterfaces.blockentity;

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
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.api.util.INetworkToolAware;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.core.settings.TickRates;
import appeng.me.InWorldGridNode;
import appeng.me.helpers.MachineSource;
import appeng.util.Platform;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 跨网络 IO 端口。
 *
 * <p>单方块实体挂载两个互不相连的网格节点：正面 {@code facing} = 网络 A（主节点），
 * 背面 = 网络 B（{@code nodeB}），两侧各消耗 1 频道。
 *
 * <p>搬运模型（v1 单向）：
 * <ol>
 *   <li>9 个配置槽，每槽 { 标记物品、源网保留下限 K、端口缓存上限 C }；</li>
 *   <li>先把缓存推给目标网（{@code StorageHelper.poweredInsert}），再从源网按需补货（{@code StorageHelper.poweredExtraction}）；</li>
 *   <li>每 tick 搬运预算 {@value #RATE_BASE} × 2^(速度卡数)，槽位轮转避免饿死；</li>
 *   <li>改槽 / 清槽 / 拆方块严格守恒（先尝试退回网络，退不回则在方块位置掉落）。</li>
 * </ol>
 */
public class InterportBlockEntity extends AENetworkedBlockEntity implements INetworkToolAware, IGridTickable,
        InternalInventoryHost, IUpgradeableObject {

    public static final int SLOTS = 9;
    private static final long RATE_BASE = 256L;
    private static final long DEFAULT_CAP = 64L;
    private static final Direction DEFAULT_FACING = Direction.NORTH;

    public enum TransferDirection {
        A_TO_B,
        B_TO_A
    }

    private final IManagedGridNode nodeB = GridHelper
            .createManagedNode(this, NodeBListener.INSTANCE)
            .setInWorldNode(true)
            .setFlags(GridFlags.REQUIRE_CHANNEL)
            .setTagName("node_b");

    private final IActionSource actionSource = new MachineSource(this);
    private final AppEngInternalInventory configInv = new AppEngInternalInventory(this, SLOTS, 1);
    private final IUpgradeInventory upgrades =
            UpgradeInventories.forMachine(ModBlocks.INTERPORT.get(), 3, this::saveChanges);
    private boolean syncingConfigInv;

    private final AEKey[] slotKeys = new AEKey[SLOTS];
    private final long[] slotKeep = new long[SLOTS];
    private final long[] slotCap = new long[SLOTS];
    private final long[] slotBuffered = new long[SLOTS];
    private final long[] clientBuffered = new long[SLOTS];
    private boolean clientBtoA;
    private TransferDirection direction = TransferDirection.A_TO_B;
    private int roundRobin;

    public InterportBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.INTERPORT.get(), pos, state);
    }

    public InterportBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.getMainNode().setVisualRepresentation(new ItemStack(ModBlocks.INTERPORT.get()));
        // 仅在主节点注册 IGridTickable，避免两张网各 tick 一次
        this.getMainNode().addService(IGridTickable.class, this);
    }

    public AppEngInternalInventory getConfigInventory() {
        return this.configInv;
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return this.upgrades;
    }

    private long rateBudget() {
        int cards = Math.min(3, this.upgrades.getInstalledUpgrades(AEItems.SPEED_CARD));
        return RATE_BASE << cards;
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (ItemStack stack : this.upgrades) {
            if (!stack.isEmpty()) {
                drops.add(stack);
            }
        }
        for (int i = 0; i < SLOTS; i++) {
            long amount = this.slotBuffered[i];
            if (this.slotKeys[i] != null && amount > 0L) {
                this.slotKeys[i].addDrops(amount, drops, level, pos);
            }
        }
    }

    /** 守恒：改槽/清槽前把该槽已有缓存退回在线网络（优先源网，其次目标网），剩余在方块位置掉落。 */
    private void refundOrDropBuffer(int slot) {
        AEKey key = this.slotKeys[slot];
        long amount = this.slotBuffered[slot];
        if (key == null || amount <= 0L) {
            this.slotBuffered[slot] = 0L;
            return;
        }
        Level level = this.getLevel();
        if (level != null && !level.isClientSide()) {
            IGrid first = this.direction == TransferDirection.A_TO_B ? this.gridA() : this.gridB();
            IGrid second = this.direction == TransferDirection.A_TO_B ? this.gridB() : this.gridA();
            boolean firstActive = this.direction == TransferDirection.A_TO_B
                    ? this.getMainNode().isActive() : this.nodeB.isActive();
            boolean secondActive = this.direction == TransferDirection.A_TO_B
                    ? this.nodeB.isActive() : this.getMainNode().isActive();

            if (first != null && firstActive) {
                amount -= StorageHelper.poweredInsert(
                        first.getEnergyService(), first.getStorageService().getInventory(), key, amount, this.actionSource);
            }
            if (amount > 0L && second != null && secondActive) {
                amount -= StorageHelper.poweredInsert(
                        second.getEnergyService(), second.getStorageService().getInventory(), key, amount, this.actionSource);
            }
            if (amount > 0L) {
                List<ItemStack> drops = new ArrayList<>();
                key.addDrops(amount, drops, level, this.worldPosition);
                if (!drops.isEmpty()) {
                    Platform.spawnDrops(level, this.worldPosition, drops);
                }
            }
        }
        this.slotBuffered[slot] = 0L;
    }

    private void wakeTicker() {
        this.getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    // ---- InternalInventoryHost ----

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        this.saveChanges();
        this.markForUpdate();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        if (this.syncingConfigInv || inv != this.configInv || slot < 0 || slot >= SLOTS) {
            return;
        }
        ItemStack stack = inv.getStackInSlot(slot);
        AEKey newKey = stack.isEmpty() ? null : AEItemKey.of(stack);
        if (this.slotKeys[slot] != null && !this.slotKeys[slot].equals(newKey)) {
            this.refundOrDropBuffer(slot);
        }
        this.slotKeys[slot] = newKey;
        if (newKey != null && this.slotCap[slot] <= 0L) {
            this.slotCap[slot] = DEFAULT_CAP;
        }
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    @Override
    public boolean isClientSide() {
        return this.getLevel() != null && this.getLevel().isClientSide();
    }

    private void syncConfigInv() {
        this.syncingConfigInv = true;
        try {
            for (int i = 0; i < SLOTS; i++) {
                ItemStack stack = this.slotKeys[i] instanceof AEItemKey itemKey ? itemKey.toStack(1) : ItemStack.EMPTY;
                this.configInv.setItemDirect(i, stack);
            }
        } finally {
            this.syncingConfigInv = false;
        }
    }

    // ------------------------------------------------------------------ 朝向

    private Direction sideA() {
        BlockState state = this.getBlockState();
        if (state != null && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        return DEFAULT_FACING;
    }

    private Direction sideB() {
        return this.sideA().getOpposite();
    }

    // ------------------------------------------------------------------ 网格节点

    @Override
    protected IManagedGridNode createMainNode() {
        return GridHelper.createManagedNode(this, NodeAListener.INSTANCE)
                .setFlags(GridFlags.REQUIRE_CHANNEL);
    }

    @Override
    public Set<Direction> getGridConnectableSides(BlockOrientation orientation) {
        return EnumSet.of(this.sideA());
    }

    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        if (dir == this.sideA()) {
            return exposedNode(this.getMainNode(), dir);
        }
        if (dir == this.sideB()) {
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
        return AECableType.SMART;
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void onReady() {
        this.getMainNode().setExposedOnSides(EnumSet.of(this.sideA()));
        super.onReady();

        this.nodeB.setExposedOnSides(EnumSet.of(this.sideB()));
        this.nodeB.setVisualRepresentation(new ItemStack(ModBlocks.INTERPORT.get()));
        this.nodeB.create(this.getLevel(), this.worldPosition);

        this.logGrids("onReady");
    }

    @Override
    protected void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation);
        if (this.nodeB.getNode() != null) {
            this.nodeB.setExposedOnSides(EnumSet.of(this.sideB()));
        }
        this.logGrids("orientationChanged");
    }

    @Override
    public void saveAdditional(CompoundTag data, HolderLookup.Provider registries) {
        super.saveAdditional(data, registries);
        this.nodeB.saveToNBT(data);
        this.upgrades.writeToNBT(data, "upgrades", registries);

        data.putString("dir", this.direction.name());
        for (int i = 0; i < SLOTS; i++) {
            CompoundTag slot = new CompoundTag();
            if (this.slotKeys[i] instanceof AEItemKey itemKey) {
                slot.put("item", itemKey.toStack(1).save(registries));
            }
            slot.putLong("keep", this.slotKeep[i]);
            slot.putLong("cap", this.slotCap[i]);
            slot.putLong("buffered", this.slotBuffered[i]);
            data.put("slot" + i, slot);
        }
    }

    @Override
    public void loadTag(CompoundTag data, HolderLookup.Provider registries) {
        super.loadTag(data, registries);
        this.nodeB.loadFromNBT(data);
        this.upgrades.readFromNBT(data, "upgrades", registries);

        if (data.contains("dir")) {
            try {
                this.direction = TransferDirection.valueOf(data.getString("dir"));
            } catch (IllegalArgumentException ignored) {
                this.direction = TransferDirection.A_TO_B;
            }
        }
        for (int i = 0; i < SLOTS; i++) {
            CompoundTag slot = data.getCompound("slot" + i);
            this.slotKeys[i] = null;
            if (slot.contains("item", Tag.TAG_COMPOUND)) {
                ItemStack stack = ItemStack.parseOptional(registries, slot.getCompound("item"));
                if (!stack.isEmpty()) {
                    this.slotKeys[i] = AEItemKey.of(stack);
                }
            }
            this.slotKeep[i] = slot.getLong("keep");
            this.slotCap[i] = slot.getLong("cap");
            this.slotBuffered[i] = slot.getLong("buffered");
        }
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

    private long buffered() {
        long total = 0L;
        for (int i = 0; i < SLOTS; i++) {
            total += this.slotBuffered[i];
        }
        return total;
    }

    private boolean hasWork() {
        for (int i = 0; i < SLOTS; i++) {
            if (this.slotBuffered[i] > 0L || (this.slotKeys[i] != null && this.slotCap[i] > 0L)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(TickRates.IOPort, !this.hasWork());
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (!this.hasWork()) {
            return TickRateModulation.SLEEP;
        }
        if (!this.getMainNode().isActive() || !this.nodeB.isActive()) {
            return TickRateModulation.IDLE;
        }

        IGrid sourceGrid = this.direction == TransferDirection.A_TO_B ? this.gridA() : this.gridB();
        IGrid targetGrid = this.direction == TransferDirection.A_TO_B ? this.gridB() : this.gridA();
        if (sourceGrid == null || targetGrid == null) {
            return TickRateModulation.SLEEP;
        }

        MEStorage source = sourceGrid.getStorageService().getInventory();
        MEStorage target = targetGrid.getStorageService().getInventory();
        var sourceEnergy = sourceGrid.getEnergyService();
        var targetEnergy = targetGrid.getEnergyService();
        var cachedSource = sourceGrid.getStorageService().getCachedInventory();

        long budget = this.rateBudget();
        boolean moved = false;

        for (int step = 0; step < SLOTS && budget > 0L; step++) {
            int idx = (this.roundRobin + step) % SLOTS;
            AEKey key = this.slotKeys[idx];
            if (key == null) {
                continue;
            }

            // 1) 先将已有缓存推向目标网（即使 cap 被调低或置 0 也会继续排空，保证守恒）
            if (this.slotBuffered[idx] > 0L) {
                long want = Math.min(this.slotBuffered[idx], budget);
                long inserted = StorageHelper.poweredInsert(targetEnergy, target, key, want, this.actionSource);
                if (inserted > 0L) {
                    this.slotBuffered[idx] -= inserted;
                    budget -= inserted;
                    moved = true;
                }
            }

            // 2) 再从源网按 K 与 C 双重约束补货（源网正常扣电）
            if (budget > 0L && this.slotBuffered[idx] < this.slotCap[idx]) {
                long space = this.slotCap[idx] - this.slotBuffered[idx];
                long totalInSource = cachedSource.get(key);
                long allowedByKeep = Math.max(0L, totalInSource - this.slotKeep[idx]);
                long want = Math.min(Math.min(space, allowedByKeep), budget);
                if (want > 0L) {
                    long got = StorageHelper.poweredExtraction(sourceEnergy, source, key, want, this.actionSource);
                    if (got > 0L) {
                        this.slotBuffered[idx] += got;
                        budget -= got;
                        moved = true;
                    }
                }
            }
        }

        this.roundRobin = (this.roundRobin + 1) % SLOTS;

        if (moved) {
            this.saveChanges();
            this.markForUpdate();
            return budget == 0L ? TickRateModulation.URGENT : TickRateModulation.IDLE;
        }
        return TickRateModulation.SLOWER;
    }

    // ------------------------------------------------------------------ 配置

    public TransferDirection getDirection() {
        return this.direction;
    }

    public void setDirection(TransferDirection direction) {
        this.direction = direction;
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void setSlotItem(int slot, @Nullable AEKey key) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        if (this.slotKeys[slot] != null && !this.slotKeys[slot].equals(key)) {
            this.refundOrDropBuffer(slot);
        }
        this.slotKeys[slot] = key;
        this.syncingConfigInv = true;
        try {
            this.configInv.setItemDirect(slot, key instanceof AEItemKey itemKey ? itemKey.toStack(1) : ItemStack.EMPTY);
        } finally {
            this.syncingConfigInv = false;
        }
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void setSlotKeep(int slot, long keep) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        this.slotKeep[slot] = Math.max(0L, keep);
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void setSlotCap(int slot, long cap) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        // 不再截断 slotBuffered，已缓存物品会继续输出到目标网，避免调低 C 吞物
        this.slotCap[slot] = Math.max(0L, cap);
        this.saveChanges();
        this.markForUpdate();
        this.wakeTicker();
    }

    public void clearSlot(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        this.refundOrDropBuffer(slot);
        this.slotKeys[slot] = null;
        this.slotKeep[slot] = 0L;
        this.slotCap[slot] = 0L;
        this.syncingConfigInv = true;
        try {
            this.configInv.setItemDirect(slot, ItemStack.EMPTY);
        } finally {
            this.syncingConfigInv = false;
        }
        this.saveChanges();
        this.markForUpdate();
    }

    public AEKey getSlotItem(int slot) {
        return this.slotKeys[slot];
    }

    public long getSlotKeep(int slot) {
        return this.slotKeep[slot];
    }

    public long getSlotCap(int slot) {
        return this.slotCap[slot];
    }

    public long getSlotBuffered(int slot) {
        return this.slotBuffered[slot];
    }

    // ------------------------------------------------------------------ 客户端同步

    @Override
    protected void writeToStream(RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeBoolean(this.direction == TransferDirection.B_TO_A);
        for (int i = 0; i < SLOTS; i++) {
            data.writeLong(this.slotKeep[i]);
            data.writeLong(this.slotCap[i]);
            data.writeLong(this.slotBuffered[i]);
        }
    }

    @Override
    protected boolean readFromStream(RegistryFriendlyByteBuf data) {
        boolean changed = super.readFromStream(data);
        this.clientBtoA = data.readBoolean();
        for (int i = 0; i < SLOTS; i++) {
            this.slotKeep[i] = data.readLong();
            this.slotCap[i] = data.readLong();
            this.clientBuffered[i] = data.readLong();
        }
        return changed;
    }

    public long clientBuffered(int slot) {
        return this.clientBuffered[slot];
    }

    public boolean isClientBtoA() {
        return this.clientBtoA;
    }

    // ------------------------------------------------------------------ 状态查询

    public Component describeNetwork() {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();
        boolean sameGrid = gridA != null && gridA == gridB;

        String a = gridA == null ? "未联网" : "在线(" + gridA.size() + " 个节点)";
        String b = gridB == null ? "未联网" : "在线(" + gridB.size() + " 个节点)";

        return Component.literal("[AE 接口] 正面 " + this.sideA() + " = 网络 A：" + a
                + "；背面 " + this.sideB() + " = 网络 B：" + b
                + "；两网是否合并：" + (sameGrid ? "是（异常！）" : "否")
                + "；方向：" + (this.direction == TransferDirection.A_TO_B ? "A→B" : "B→A")
                + "；缓存：" + this.buffered());
    }

    public Component describeSlot(int slot) {
        AEKey key = this.slotKeys[slot];
        if (key == null) {
            return Component.literal("[" + slot + "] （空）");
        }
        return Component.literal("[" + slot + "] " + key.getDisplayName().getString()
                + " · 保留下限 K=" + this.slotKeep[slot]
                + " · 缓存上限 C=" + this.slotCap[slot]
                + " · 当前缓存=" + this.slotBuffered[slot]);
    }

    public void writeTooltipData(CompoundTag tag) {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();

        tag.putString("sideA", this.sideA().getName());
        tag.putString("sideB", this.sideB().getName());
        tag.putBoolean("aOnline", gridA != null);
        tag.putBoolean("bOnline", gridB != null);
        tag.putInt("aSize", gridA == null ? 0 : gridA.size());
        tag.putInt("bSize", gridB == null ? 0 : gridB.size());
        tag.putBoolean("aActive", this.getMainNode().isActive());
        tag.putBoolean("bActive", this.nodeB.isActive());
        tag.putBoolean("same", gridA != null && gridA == gridB);
        tag.putString("dir", this.direction == TransferDirection.A_TO_B ? "A→B" : "B→A");
        tag.putLong("buffered", this.buffered());

        int configured = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (this.slotKeys[i] != null) {
                configured++;
            }
        }
        tag.putInt("configured", configured);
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
        if (reason == IGridNodeListener.State.GRID_BOOT) {
            this.logGrids("main GRID_BOOT");
            this.wakeTicker();
        }
    }

    void onNodeBStateChanged(IGridNodeListener.State state) {
        if (state == IGridNodeListener.State.GRID_BOOT) {
            this.logGrids("nodeB GRID_BOOT");
            this.wakeTicker();
        }
    }

    private void logGrids(String why) {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();
        boolean sameGrid = gridA != null && gridA == gridB;
        AeInterfaces.LOGGER.debug(
                "[ae_interfaces] {} @{}: A({}) grid={} size={} | B({}) grid={} size={} | sameGrid={}",
                why, this.worldPosition,
                this.sideA(),
                gridA == null ? "null" : Integer.toHexString(System.identityHashCode(gridA)),
                gridA == null ? -1 : gridA.size(),
                this.sideB(),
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
