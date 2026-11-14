package com.cheesexiaolv.aeinterfaces.BlockEntities;

import appeng.api.config.Actionable;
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
import appeng.api.util.AECableType;
import appeng.api.util.INetworkToolAware;
import appeng.blockentity.grid.AENetworkedBlockEntity;
import appeng.core.settings.TickRates;
import appeng.me.InWorldGridNode;
import appeng.me.helpers.MachineSource;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.Init.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 跨网络 IO 端口。
 *
 * <p>一个方块实体挂两个**互不相连**的网格节点（AE2 只在相邻方块之间连接，所以同方块内的两个节点永远不会合并）：
 * 正面 {@code facing} = 网络 A → 主节点；背面 = 网络 B → {@code nodeB}。两侧各消耗 1 频道。
 *
 * <p>搬运模型（v1，单向）：
 * <ol>
 *   <li>9 个配置槽，每槽 { 标记物品、源网保留下限 K、端口缓存上限 C }；</li>
 *   <li>A→B 时先把缓存推给 B（{@code StorageHelper.poweredInsert}，B 网付电），再从 A 补货；</li>
 *   <li>补货遵守：A 网该物品**总储量**低于 K 就不抽；缓存达到 C 就不抽；</li>
 *   <li>每 tick 总搬运预算 {@value #RATE_BASE} 个操作单位，槽位轮转起点避免饿死。</li>
 * </ol>
 */
public class InterportBlockEntity extends AENetworkedBlockEntity implements INetworkToolAware, IGridTickable,
        InternalInventoryHost, appeng.api.upgrades.IUpgradeableObject {

    /** 配置槽数量（9 列 × 1 行，用户 2026-11-13 定）。 */
    public static final int SLOTS = 9;

    /** 每 tick 搬运预算（对齐原版 IO 端口的 256 基数）。 */
    private static final long RATE_BASE = 256;

    /** 朝向不可用时的兜底。 */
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

    /** 界面用的 9 个配置槽（真实物品槽，AE2 的 FakeSlot 负责"点一下不放物品"的假槽语义）。 */
    private final AppEngInternalInventory configInv = new AppEngInternalInventory(this, SLOTS, 1);
    /** 升级槽：速度卡 ×3（每张让每 tick 预算翻倍，对齐原版 IO 端口的 ×2/×4/×8）。 */
    private final appeng.api.upgrades.IUpgradeInventory upgrades =
            appeng.api.upgrades.UpgradeInventories.forMachine(
                    com.cheesexiaolv.aeinterfaces.Init.ModBlocks.INTERPORT.get(), 3, this::saveChanges);
    /** 防重入：把 slotKeys 同步进 configInv 时不要反过来又触发 onChangeInventory。 */
    private boolean syncingConfigInv;

    // ---- 配置 ----
    private final AEKey[] slotKeys = new AEKey[SLOTS];
    private final long[] slotKeep = new long[SLOTS];
    private final long[] slotCap = new long[SLOTS];
    /** 槽位里当前缓存了多少（单位 = 该 key 的操作单位）。 */
    private final long[] slotBuffered = new long[SLOTS];
    /** 客户端缓存（只用于界面显示，服务端不同步时的兜底）。 */
    private final ItemStack[] clientStacks = new ItemStack[SLOTS];
    private final long[] clientBuffered = new long[SLOTS];
    private boolean clientBtoA;
    private TransferDirection direction = TransferDirection.A_TO_B;
    private int roundRobin;
    private int lastLoggedBudget = -1;

    private static final AtomicInteger QUERY_LOG_BUDGET = new AtomicInteger(24);

    public InterportBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.INTERPORT.get(), pos, state);
    }

    public InterportBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        // ⚠️ AE2 的「网络状态」界面（控制器 / 网络工具，见 NetworkStatus#getKey）用
        // IGridNode#getVisualRepresentation 给每台机器配图标；它来自 AEBaseBlockEntity 的
        // REPRESENTATIVE_ITEMS 表，而附属的 BE 类型不在表里 → 默认 AIR → 该机器会被**静默跳过**，
        // 表现为"频道扣了，但控制器里看不到这台机器"。这里显式补上。
        this.getMainNode().setVisualRepresentation(new ItemStack(com.cheesexiaolv.aeinterfaces.Init.ModBlocks.INTERPORT.get()));
        // 只在主节点（A 侧）注册 tickable：两个节点都注册会被两张网各 tick 一次（design.md §8.3 第 4 条）。
        this.getMainNode().addService(IGridTickable.class, this);
    }

    public AppEngInternalInventory getConfigInventory() {
        return this.configInv;
    }

    @Override
    public appeng.api.upgrades.IUpgradeInventory getUpgrades() {
        return this.upgrades;
    }

    /** 每 tick 预算：基础 256 × 速度卡倍率（0/1/2/3 张 → ×1/×2/×4/×8）。 */
    private long rateBudget() {
        int cards = Math.min(3, this.upgrades.getInstalledUpgrades(appeng.core.definitions.AEItems.SPEED_CARD));
        return RATE_BASE << cards;
    }

    /** 守恒：拆方块时把升级卡 + 缓存里的物品全部掉出来（spec.md §2.2 硬要求）。 */
    @Override
    public void addAdditionalDrops(net.minecraft.world.level.Level level, BlockPos pos,
            java.util.List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        for (ItemStack stack : this.upgrades) {
            if (!stack.isEmpty()) {
                drops.add(stack);
            }
        }
        for (int i = 0; i < SLOTS; i++) {
            long amount = this.slotBuffered[i];
            if (this.slotKeys[i] instanceof AEItemKey itemKey && amount > 0) {
                long remaining = amount;
                while (remaining > 0) {
                    int chunk = (int) Math.min(remaining, 64);
                    drops.add(itemKey.toStack(chunk));
                    remaining -= chunk;
                }
            }
        }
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
        this.slotKeys[slot] = stack.isEmpty() ? null : AEItemKey.of(stack);
        if (!stack.isEmpty() && this.slotCap[slot] <= 0) {
            this.slotCap[slot] = 64;
        }
        this.slotBuffered[slot] = 0;
        this.saveChanges();
        this.markForUpdate();
        this.getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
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

    /** 主节点（A 侧）：消耗 1 频道。 */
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
        boolean isA = dir == this.sideA();
        boolean isB = dir == this.sideB();
        IGridNode node = isA ? exposedNode(this.getMainNode(), dir)
                : isB ? exposedNode(this.nodeB, dir)
                : null;

        if (QUERY_LOG_BUDGET.getAndDecrement() > 0) {
            AeInterfaces.LOGGER.info("[ae_interfaces] getGridNode({}) @{} -> {} (A={} B={} node={})",
                    dir, this.worldPosition, isA ? "A" : isB ? "B" : "none",
                    this.sideA(), this.sideB(), node == null ? "null" : "ok");
        }
        return node;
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
        this.nodeB.setVisualRepresentation(new ItemStack(com.cheesexiaolv.aeinterfaces.Init.ModBlocks.INTERPORT.get()));
        this.nodeB.create(this.getLevel(), this.worldPosition);

        AeInterfaces.LOGGER.info("[ae_interfaces] ready @{}: A={} B={} mainNode={} nodeB={}",
                this.worldPosition, this.sideA(), this.sideB(),
                this.getMainNode().getNode() == null ? "null" : "created",
                this.nodeB.getNode() == null ? "null" : "created");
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
        long total = 0;
        for (int i = 0; i < SLOTS; i++) {
            total += this.slotBuffered[i];
        }
        return total;
    }

    private boolean hasWork() {
        for (int i = 0; i < SLOTS; i++) {
            if (this.slotKeys[i] != null && this.slotCap[i] > 0) {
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
        // 任一侧没频道/没电就不搬（频道语义：两面各占 1 频道，见 README）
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
        var targetEnergy = targetGrid.getEnergyService();
        var cachedSource = sourceGrid.getStorageService().getCachedInventory();

        long budget = this.rateBudget();
        boolean moved = false;

        for (int step = 0; step < SLOTS && budget > 0; step++) {
            int idx = (this.roundRobin + step) % SLOTS;
            AEKey key = this.slotKeys[idx];
            if (key == null || this.slotCap[idx] <= 0) {
                continue;
            }

            // 1) 先把缓存推给目标网（目标网付电；能量不足时 poweredInsert 会静默减量）
            if (this.slotBuffered[idx] > 0) {
                long want = Math.min(this.slotBuffered[idx], budget);
                long inserted = StorageHelper.poweredInsert(targetEnergy, target, key, want, this.actionSource);
                if (inserted > 0) {
                    this.slotBuffered[idx] -= inserted;
                    budget -= inserted;
                    moved = true;
                }
            }

            // 2) 再从源网补货：受 K（源网总储量）与 C（缓存上限）双重约束
            if (budget > 0 && this.slotBuffered[idx] < this.slotCap[idx]) {
                long space = this.slotCap[idx] - this.slotBuffered[idx];
                long totalInSource = cachedSource.get(key);
                long allowedByKeep = Math.max(0, totalInSource - this.slotKeep[idx]);
                long want = Math.min(Math.min(space, allowedByKeep), budget);
                if (want > 0) {
                    long got = source.extract(key, want, Actionable.MODULATE, this.actionSource);
                    if (got > 0) {
                        this.slotBuffered[idx] += got;
                        budget -= got;
                        moved = true;
                    }
                }
            }
        }

        this.roundRobin = (this.roundRobin + 1) % SLOTS;

        if (budget == 0 && moved) {
            return TickRateModulation.URGENT;
        }
        if (moved) {
            return TickRateModulation.IDLE;
        }
        return TickRateModulation.SLOWER;
    }

    // ------------------------------------------------------------------ 配置（暂由命令驱动，UI 后续）

    public TransferDirection getDirection() {
        return this.direction;
    }

    public void setDirection(TransferDirection direction) {
        this.direction = direction;
        this.saveChanges();
        this.markForUpdate();
    }

    public void setSlotItem(int slot, @Nullable AEKey key) {
        this.slotKeys[slot] = key;
        this.slotBuffered[slot] = 0;
        this.syncingConfigInv = true;
        try {
            this.configInv.setItemDirect(slot, key instanceof AEItemKey itemKey ? itemKey.toStack(1) : ItemStack.EMPTY);
        } finally {
            this.syncingConfigInv = false;
        }
        this.saveChanges();
        this.markForUpdate();
        this.getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    public void setSlotKeep(int slot, long keep) {
        this.slotKeep[slot] = Math.max(0, keep);
        this.saveChanges();
        this.markForUpdate();
    }

    public void setSlotCap(int slot, long cap) {
        this.slotCap[slot] = Math.max(0, cap);
        if (this.slotBuffered[slot] > this.slotCap[slot]) {
            this.slotBuffered[slot] = this.slotCap[slot];
        }
        this.saveChanges();
        this.markForUpdate();
    }

    public void clearSlot(int slot) {
        this.slotKeys[slot] = null;
        this.slotKeep[slot] = 0;
        this.slotCap[slot] = 0;
        this.slotBuffered[slot] = 0;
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

    // ------------------------------------------------------------------ 客户端同步（界面用）

    @Override
    protected void writeToStream(RegistryFriendlyByteBuf data) {
        super.writeToStream(data);
        data.writeBoolean(this.direction == TransferDirection.B_TO_A);
        for (int i = 0; i < SLOTS; i++) {
            String id = "";
            if (this.slotKeys[i] instanceof AEItemKey itemKey) {
                ResourceLocation key = BuiltInRegistries.ITEM.getKey(itemKey.getItem());
                id = key == null ? "" : key.toString();
            }
            data.writeUtf(id);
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
            String id = data.readUtf();
            this.clientStacks[i] = ItemStack.EMPTY;
            if (!id.isEmpty()) {
                ResourceLocation key = ResourceLocation.tryParse(id);
                if (key != null) {
                    var item = BuiltInRegistries.ITEM.get(key);
                    this.clientStacks[i] = new ItemStack(item);
                }
            }
            this.slotKeep[i] = data.readLong();
            this.slotCap[i] = data.readLong();
            this.clientBuffered[i] = data.readLong();
        }
        return changed;
    }

    public ItemStack clientStack(int slot) {
        ItemStack stack = this.clientStacks[slot];
        return stack == null ? ItemStack.EMPTY : stack;
    }

    public long clientBuffered(int slot) {
        return this.clientBuffered[slot];
    }

    public boolean isClientBtoA() {
        return this.clientBtoA;
    }

    /** 界面点选槽位时用：把玩家手上的物品写进配置（空手 = 清空）。 */
    public void setSlotFromStack(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOTS) {
            return;
        }
        this.setSlotItem(slot, stack.isEmpty() ? null : AEItemKey.of(stack));
        if (!stack.isEmpty() && this.slotCap[slot] <= 0) {
            this.slotCap[slot] = 64;
        }
        this.markForUpdate();
    }

    // ------------------------------------------------------------------ 状态查询（给玩家看的）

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

    /** 单行槽位描述（命令输出用）。 */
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

    // ------------------------------------------------------------------ 诊断日志

    @Override
    public void onMainNodeStateChanged(IGridNodeListener.State reason) {
        if (reason == IGridNodeListener.State.GRID_BOOT) {
            this.logGrids("main GRID_BOOT");
        }
    }

    void onNodeBStateChanged(IGridNodeListener.State state) {
        if (state == IGridNodeListener.State.GRID_BOOT) {
            this.logGrids("nodeB GRID_BOOT");
        }
    }

    private void logGrids(String why) {
        IGrid gridA = this.gridA();
        IGrid gridB = this.gridB();
        boolean sameGrid = gridA != null && gridA == gridB;

        AeInterfaces.LOGGER.info(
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
            AeInterfaces.LOGGER.info("[ae_interfaces] nodeA connection changed @{}", owner.worldPosition);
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
            AeInterfaces.LOGGER.info("[ae_interfaces] nodeB connection changed @{}", owner.worldPosition);
        }

        @Override
        public void onStateChanged(InterportBlockEntity owner, IGridNode node, State state) {
            owner.onNodeBStateChanged(state);
        }
    }
}
