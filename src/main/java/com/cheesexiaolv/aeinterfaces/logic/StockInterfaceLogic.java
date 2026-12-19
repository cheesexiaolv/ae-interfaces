package com.cheesexiaolv.aeinterfaces.logic;

import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.config.Settings;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.settings.TickRates;
import appeng.helpers.InterfaceLogic;
import appeng.helpers.InterfaceLogicHost;
import appeng.helpers.externalstorage.GenericStackInv;
import appeng.util.ConfigInventory;
import appeng.util.ConfigMenuInventory;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * ME 库存接口逻辑（参考 ae2lt {@code OverloadedInterfaceLogic}）。
 *
 * <p>核心语义：标记物品时<strong>不</strong>从 ME 网络抽走物品，而是直接把网络中该物品的实时库存
 * 暴露在对应槽位供自动化读取/抽取与写入；不占用接口本地缓存、拆方块绝不掉落/复制全网物品。
 * 保留父类 {@code InterfaceLogic} 实例与 {@code upgrades} 字段不动，兼容原版与第三方 Mixin/升级卡。
 */
public class StockInterfaceLogic extends InterfaceLogic {

    public static final int SLOT_COUNT = 9;
    private static final long REACTIVE_COOLDOWN_TICKS = 5L;

    private final ProxiedStorageInv proxiedStorage;
    private long lastReactiveTick = -1L;

    public StockInterfaceLogic(IManagedGridNode gridNode, InterfaceLogicHost host) {
        // 传入 AEBlocks.INTERFACE.asItem() 且不替换 upgrades，确保所有面向原版接口的升级卡与 Mixin 正常生效
        super(gridNode, host, AEBlocks.INTERFACE.asItem(), SLOT_COUNT);

        this.proxiedStorage = new ProxiedStorageInv(SLOT_COUNT);
        this.proxiedStorage.useRegisteredCapacities();
        InterfaceLogicReflect.setStorage(this, this.proxiedStorage);

        BlackHoleConfigInv config = new BlackHoleConfigInv(
                null,
                GenericStackInv.Mode.CONFIG_STACKS,
                SLOT_COUNT,
                () -> {
                    this.proxiedStorage.invalidateCache();
                    InterfaceLogicReflect.onConfigRowChanged(this);
                    this.wakeTicker();
                });
        config.useRegisteredCapacities();
        InterfaceLogicReflect.setConfig(this, config);

        // 替换父类默认的 InterfaceLogic.Ticker，防止父类把虚拟库存误当成实体库存拉取或退回
        this.mainNode.addService(IGridTickable.class, new StockProxyTicker());
    }

    private void wakeTicker() {
        if (this.mainNode.isActive()) {
            this.mainNode.ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
        }
    }

    /** 守恒：虚拟库存物品始终在 ME 网络里，拆方块绝不掉落 storage，只掉落升级卡。 */
    @Override
    public void addDrops(List<ItemStack> drops) {
        for (ItemStack is : this.getUpgrades()) {
            if (!is.isEmpty()) {
                drops.add(is);
            }
        }
    }

    /** 守恒：绝不清空网络库存，仅清空升级卡。 */
    @Override
    public void clearContent() {
        this.getUpgrades().clear();
    }

    private boolean matchesSlot(int slot, AEKey what) {
        AEKey configured = this.getConfig().getKey(slot);
        if (configured == null || what == null) {
            return false;
        }
        if (configured.equals(what)) {
            return true;
        }
        if (this.getUpgrades().isInstalled(AEItems.FUZZY_CARD) && configured.supportsFuzzyRangeSearch()) {
            FuzzyMode fuzzyMode = this.getConfigManager().getSetting(Settings.FUZZY_MODE);
            return configured.fuzzyEquals(what, fuzzyMode);
        }
        return false;
    }

    private void triggerReactiveCrafting(int slot, AEKey key, long deficit) {
        if (deficit <= 0L || !this.getUpgrades().isInstalled(AEItems.CRAFTING_CARD)) {
            return;
        }
        IGrid grid = this.mainNode.getGrid();
        Level level = this.host.getBlockEntity().getLevel();
        if (grid == null || level == null) {
            return;
        }
        long now = level.getGameTime();
        if (this.lastReactiveTick >= 0L && now - this.lastReactiveTick < REACTIVE_COOLDOWN_TICKS) {
            return;
        }
        this.lastReactiveTick = now;
        InterfaceLogicReflect.getCraftingTracker(this).handleCrafting(
                slot, key, deficit, level, grid.getCraftingService(), this.actionSource);
    }

    /**
     * 代理到所属 ME 网络的虚拟 {@link ConfigInventory}。
     */
    private final class ProxiedStorageInv extends ConfigInventory {

        private boolean proxying;
        private long cacheTick = Long.MIN_VALUE;
        private final AEKey[] displayKeys;
        private final long[] displayAmounts;

        ProxiedStorageInv(int size) {
            super(AEKeyTypes.getAll(), null, GenericStackInv.Mode.STORAGE, size, null, true);
            this.displayKeys = new AEKey[size];
            this.displayAmounts = new long[size];
            Arrays.fill(this.displayAmounts, -1L);
        }

        void invalidateCache() {
            this.cacheTick = Long.MIN_VALUE;
            Arrays.fill(this.displayKeys, null);
            Arrays.fill(this.displayAmounts, -1L);
        }

        @Override
        public void useRegisteredCapacities() {
            for (AEKeyType type : AEKeyTypes.getAll()) {
                this.setCapacity(type, BlackHoleConfigInv.SLOT_CAPACITY);
            }
        }

        @Override
        public long getCapacity(AEKeyType space) {
            return BlackHoleConfigInv.SLOT_CAPACITY;
        }

        @Override
        public long getMaxAmount(AEKey key) {
            return BlackHoleConfigInv.SLOT_CAPACITY;
        }

        @Override
        public boolean isAllowedIn(int slot, AEKey what) {
            return what != null && this.isSupportedType(what);
        }

        private long simulateNetworkExtract(IGrid grid, AEKey what, long amount) {
            if (grid == null || what == null || amount <= 0L || this.proxying) {
                return 0L;
            }
            this.proxying = true;
            try {
                MEStorage networkInv = grid.getStorageService().getInventory();
                return networkInv.extract(what, amount, Actionable.SIMULATE, StockInterfaceLogic.this.interfaceRequestSource);
            } finally {
                this.proxying = false;
            }
        }

        private void refreshSlotCacheIfNeeded(int slot) {
            Level level = StockInterfaceLogic.this.host.getBlockEntity().getLevel();
            long now = level != null ? level.getGameTime() : Long.MIN_VALUE;
            if (level != null && now != this.cacheTick) {
                Arrays.fill(this.displayKeys, null);
                Arrays.fill(this.displayAmounts, -1L);
                this.cacheTick = now;
            }
            if (level != null && this.displayAmounts[slot] >= 0L) {
                return;
            }

            AEKey resolvedKey = null;
            long resolvedAmount = 0L;
            IGrid grid = StockInterfaceLogic.this.mainNode.getGrid();
            if (!this.proxying && grid != null && StockInterfaceLogic.this.mainNode.isActive()) {
                AEKey configured = StockInterfaceLogic.this.getConfig().getKey(slot);
                if (configured != null) {
                    long exact = this.simulateNetworkExtract(grid, configured, Long.MAX_VALUE);
                    if (exact > 0L) {
                        resolvedKey = configured;
                        resolvedAmount = exact;
                    } else if (StockInterfaceLogic.this.getUpgrades().isInstalled(AEItems.FUZZY_CARD)
                            && configured.supportsFuzzyRangeSearch()) {
                        FuzzyMode fuzzyMode = StockInterfaceLogic.this.getConfigManager().getSetting(Settings.FUZZY_MODE);
                        for (Object2LongMap.Entry<AEKey> entry
                                : grid.getStorageService().getCachedInventory().findFuzzy(configured, fuzzyMode)) {
                            AEKey candidate = entry.getKey();
                            long available = this.simulateNetworkExtract(grid, candidate, Long.MAX_VALUE);
                            if (available > 0L) {
                                resolvedKey = candidate;
                                resolvedAmount = available;
                                break;
                            }
                        }
                    }
                }
            }

            if (level != null) {
                this.displayKeys[slot] = resolvedKey;
                this.displayAmounts[slot] = resolvedAmount;
            } else {
                this.displayKeys[slot] = null;
                this.displayAmounts[slot] = -1L;
            }
        }

        @Nullable
        @Override
        public GenericStack getStack(int slot) {
            // 客户端没有 grid，直接返回由 StockMenuWrapper#setItemDirect 同步下来的显示快照
            if (StockInterfaceLogic.this.mainNode.getGrid() == null) {
                return super.getStack(slot);
            }
            this.refreshSlotCacheIfNeeded(slot);
            AEKey key = this.displayKeys[slot];
            long amount = this.displayAmounts[slot];
            GenericStack result = (key != null && amount > 0L) ? new GenericStack(key, amount) : null;
            this.stacks[slot] = result;
            return result;
        }

        @Nullable
        @Override
        public AEKey getKey(int slot) {
            if (StockInterfaceLogic.this.mainNode.getGrid() == null) {
                return super.getKey(slot);
            }
            GenericStack stack = this.getStack(slot);
            return stack != null ? stack.what() : null;
        }

        @Override
        public long getAmount(int slot) {
            if (StockInterfaceLogic.this.mainNode.getGrid() == null) {
                return super.getAmount(slot);
            }
            GenericStack stack = this.getStack(slot);
            return stack != null ? stack.amount() : 0L;
        }

        @Override
        public long insert(int slot, AEKey what, long amount, Actionable mode) {
            return this.proxyInsert(what, amount, mode);
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            return this.proxyInsert(what, amount, mode);
        }

        private long proxyInsert(AEKey what, long amount, Actionable mode) {
            if (this.proxying || what == null || amount <= 0L || !this.isSupportedType(what)) {
                return 0L;
            }
            IGrid grid = StockInterfaceLogic.this.mainNode.getGrid();
            if (grid == null || !StockInterfaceLogic.this.mainNode.isActive()) {
                return 0L;
            }
            long inserted;
            this.proxying = true;
            try {
                inserted = StorageHelper.poweredInsert(
                        grid.getEnergyService(),
                        grid.getStorageService().getInventory(),
                        what,
                        amount,
                        StockInterfaceLogic.this.interfaceRequestSource,
                        mode);
            } finally {
                this.proxying = false;
            }
            if (inserted > 0L && mode == Actionable.MODULATE) {
                this.invalidateCache();
            }
            return inserted;
        }

        @Override
        public long extract(int slot, AEKey what, long amount, Actionable mode) {
            if (what == null || amount <= 0L || !StockInterfaceLogic.this.matchesSlot(slot, what)) {
                return 0L;
            }
            long extracted = this.proxyExtract(what, amount, mode);
            if (mode == Actionable.MODULATE && extracted < amount) {
                StockInterfaceLogic.this.triggerReactiveCrafting(slot, what, amount - extracted);
            }
            return extracted;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (this.proxying || what == null || amount <= 0L) {
                return 0L;
            }
            int matchedSlot = -1;
            for (int i = 0; i < this.size(); i++) {
                if (StockInterfaceLogic.this.matchesSlot(i, what)) {
                    matchedSlot = i;
                    break;
                }
            }
            if (matchedSlot < 0) {
                return 0L;
            }
            long extracted = this.proxyExtract(what, amount, mode);
            if (mode == Actionable.MODULATE && extracted < amount) {
                StockInterfaceLogic.this.triggerReactiveCrafting(matchedSlot, what, amount - extracted);
            }
            return extracted;
        }

        private long proxyExtract(AEKey what, long amount, Actionable mode) {
            if (this.proxying || what == null || amount <= 0L) {
                return 0L;
            }
            IGrid grid = StockInterfaceLogic.this.mainNode.getGrid();
            if (grid == null || !StockInterfaceLogic.this.mainNode.isActive()) {
                return 0L;
            }
            long extracted;
            this.proxying = true;
            try {
                extracted = StorageHelper.poweredExtraction(
                        grid.getEnergyService(),
                        grid.getStorageService().getInventory(),
                        what,
                        amount,
                        StockInterfaceLogic.this.interfaceRequestSource,
                        mode);
            } finally {
                this.proxying = false;
            }
            if (extracted > 0L && mode == Actionable.MODULATE) {
                this.invalidateCache();
            }
            return extracted;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            if (this.proxying || !StockInterfaceLogic.this.mainNode.isActive()) {
                return;
            }
            IGrid grid = StockInterfaceLogic.this.mainNode.getGrid();
            if (grid == null) {
                return;
            }
            boolean fuzzyInstalled = StockInterfaceLogic.this.getUpgrades().isInstalled(AEItems.FUZZY_CARD);
            FuzzyMode fuzzyMode = StockInterfaceLogic.this.getConfigManager().getSetting(Settings.FUZZY_MODE);
            KeyCounter cachedInv = grid.getStorageService().getCachedInventory();
            Set<AEKey> reported = new HashSet<>();

            for (int i = 0; i < this.size(); i++) {
                AEKey configured = StockInterfaceLogic.this.getConfig().getKey(i);
                if (configured == null) {
                    continue;
                }
                if (fuzzyInstalled && configured.supportsFuzzyRangeSearch()) {
                    for (Object2LongMap.Entry<AEKey> entry : cachedInv.findFuzzy(configured, fuzzyMode)) {
                        AEKey candidate = entry.getKey();
                        if (reported.add(candidate)) {
                            long available = this.simulateNetworkExtract(grid, candidate, Long.MAX_VALUE);
                            if (available > 0L) {
                                out.add(candidate, available);
                            }
                        }
                    }
                } else if (reported.add(configured)) {
                    long available = this.simulateNetworkExtract(grid, configured, Long.MAX_VALUE);
                    if (available > 0L) {
                        out.add(configured, available);
                    }
                }
            }
        }

        @Override
        public void writeToChildTag(CompoundTag tag, String name, HolderLookup.Provider registries) {
            // 虚拟库存绝不写入 NBT
            tag.remove(name);
        }

        @Override
        public void readFromChildTag(CompoundTag tag, String name, HolderLookup.Provider registries) {
            // 虚拟库存绝不从 NBT 读取
        }

        @Override
        public ConfigMenuInventory createMenuWrapper() {
            return new StockMenuWrapper(this);
        }

        void setDisplayStack(int slot, @Nullable GenericStack stack) {
            this.stacks[slot] = stack;
        }
    }

    /**
     * 只读的界面槽位包装器：允许客户端接收实时网络库存显示快照，禁止通过 GUI 放入/拿取物品，防止刷物或吞物。
     */
    private static final class StockMenuWrapper extends ConfigMenuInventory {

        private final ProxiedStorageInv proxy;

        StockMenuWrapper(ProxiedStorageInv proxy) {
            super(proxy);
            this.proxy = proxy;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setItemDirect(int slotIndex, @NotNull ItemStack stack) {
            if (stack.isEmpty()) {
                this.proxy.setDisplayStack(slotIndex, null);
            } else {
                this.proxy.setDisplayStack(slotIndex, this.convertToSuitableStack(stack));
            }
        }
    }

    /**
     * 替代父类默认 Ticker：仅在安装合成卡时按配置目标量检查缺口并发起自动合成。
     */
    private final class StockProxyTicker implements IGridTickable {

        @Override
        public TickingRequest getTickingRequest(IGridNode node) {
            return new TickingRequest(TickRates.Interface, false);
        }

        @Override
        public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
            if (!StockInterfaceLogic.this.mainNode.isActive()
                    || !StockInterfaceLogic.this.getUpgrades().isInstalled(AEItems.CRAFTING_CARD)) {
                return TickRateModulation.SLOWER;
            }
            IGrid grid = StockInterfaceLogic.this.mainNode.getGrid();
            Level level = StockInterfaceLogic.this.host.getBlockEntity().getLevel();
            if (grid == null || level == null) {
                return TickRateModulation.SLOWER;
            }

            ConfigInventory config = StockInterfaceLogic.this.getConfig();
            KeyCounter cachedInv = grid.getStorageService().getCachedInventory();
            var craftingTracker = InterfaceLogicReflect.getCraftingTracker(StockInterfaceLogic.this);
            var craftingService = grid.getCraftingService();
            boolean didWork = false;

            for (int i = 0; i < config.size(); i++) {
                GenericStack req = config.getStack(i);
                if (req == null || req.amount() <= 0L) {
                    continue;
                }
                long current = cachedInv.get(req.what());
                long deficit = req.amount() - current;
                if (deficit > 0L) {
                    didWork |= craftingTracker.handleCrafting(
                            i, req.what(), deficit, level, craftingService, StockInterfaceLogic.this.actionSource);
                }
            }
            return didWork ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
        }
    }
}
