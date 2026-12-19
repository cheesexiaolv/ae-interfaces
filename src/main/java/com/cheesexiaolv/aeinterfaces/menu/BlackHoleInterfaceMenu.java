package com.cheesexiaolv.aeinterfaces.menu;

import appeng.api.config.Actionable;
import appeng.api.config.Settings;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.upgrades.Upgrades;
import appeng.api.util.IConfigManager;
import appeng.helpers.InterfaceLogicHost;
import appeng.helpers.externalstorage.GenericStackInv;
import appeng.menu.SlotSemantic;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.SetStockAmountMenu;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.slot.AppEngSlot;
import appeng.menu.slot.FakeSlot;
import com.cheesexiaolv.aeinterfaces.blockentity.BlackHoleInterfaceBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * ME 黑洞接口菜单（36 格，2 页×18 格）：
 * <ul>
 *   <li>拦截存储槽点击与 Shift 转移，直接走 {@link GenericStackInv#insert} / {@link GenericStackInv#extract}，
 *       突破原版 64 堆叠上限，单格手动可叠放至 {@code 2,147,483,647}；</li>
 *   <li>保留原版 {@link SetStockAmountMenu} 配置目标数量。</li>
 * </ul>
 */
public class BlackHoleInterfaceMenu extends UpgradeableMenu<InterfaceLogicHost> {

    public static final int PAGE_SIZE = 18;
    public static final int ROW_SIZE = 9;

    public static final SlotSemantic SEM_C1 = SlotSemantics.register("AE_IF_C1", false);
    public static final SlotSemantic SEM_C2 = SlotSemantics.register("AE_IF_C2", false);
    public static final SlotSemantic SEM_C3 = SlotSemantics.register("AE_IF_C3", false);
    public static final SlotSemantic SEM_C4 = SlotSemantics.register("AE_IF_C4", false);
    public static final SlotSemantic SEM_S1 = SlotSemantics.register("AE_IF_S1", false);
    public static final SlotSemantic SEM_S2 = SlotSemantics.register("AE_IF_S2", false);
    public static final SlotSemantic SEM_S3 = SlotSemantics.register("AE_IF_S3", false);
    public static final SlotSemantic SEM_S4 = SlotSemantics.register("AE_IF_S4", false);

    private static final SlotSemantic[] CONFIG_SEMANTICS = new SlotSemantic[]{SEM_C1, SEM_C2, SEM_C3, SEM_C4};
    private static final SlotSemantic[] STORAGE_SEMANTICS = new SlotSemantic[]{SEM_S1, SEM_S2, SEM_S3, SEM_S4};

    public static final MenuType<BlackHoleInterfaceMenu> TYPE =
            MenuTypeBuilder.create(BlackHoleInterfaceMenu::new, InterfaceLogicHost.class)
                    .build("ae_interfaces_black_hole_interface");

    private final List<Slot> configSlots = new ArrayList<>(36);
    private final List<Slot> storageSlots = new ArrayList<>(36);

    @GuiSync(7)
    public int page;

    public BlackHoleInterfaceMenu(int id, Inventory ip, InterfaceLogicHost host) {
        super(TYPE, id, ip, host);
        this.registerClientAction("setAmount", Integer.class, this::openSetAmountMenu);
        this.registerClientAction("setPage", Integer.class, this::setPage);

        var logic = host.getInterfaceLogic();
        var config = logic.getConfig().createMenuWrapper();
        for (int i = 0; i < config.size(); i++) {
            int p = i / PAGE_SIZE;
            int row = (i - p * PAGE_SIZE) / ROW_SIZE;
            this.configSlots.add(this.addSlot(new FakeSlot(config, i), CONFIG_SEMANTICS[2 * p + row]));
        }
        var storage = logic.getStorage().createMenuWrapper();
        for (int i = 0; i < storage.size(); i++) {
            int p = i / PAGE_SIZE;
            int row = (i - p * PAGE_SIZE) / ROW_SIZE;
            this.storageSlots.add(this.addSlot(new AppEngSlot(storage, i), STORAGE_SEMANTICS[2 * p + row]));
        }
        if (host instanceof BlackHoleInterfaceBlockEntity bh) {
            this.page = bh.getPage();
        }
        this.showPage(this.page);
    }

    public List<Slot> getConfigSlots() {
        return this.configSlots;
    }

    public void showPage(int page) {
        for (int i = 0; i < CONFIG_SEMANTICS.length; i++) {
            boolean active = page == (i / 2);
            for (Slot s : this.getSlots(CONFIG_SEMANTICS[i])) {
                if (s instanceof AppEngSlot as) {
                    as.setActive(active);
                }
            }
            for (Slot s : this.getSlots(STORAGE_SEMANTICS[i])) {
                if (s instanceof AppEngSlot as) {
                    as.setActive(active);
                }
            }
        }
    }

    public void setPage(int page) {
        int clamped = Math.max(0, Math.min(1, page));
        if (this.isClientSide()) {
            this.page = clamped;
            this.showPage(clamped);
            this.sendClientAction("setPage", clamped);
            return;
        }
        this.page = clamped;
        if (this.getHost() instanceof BlackHoleInterfaceBlockEntity bh) {
            bh.setPage(clamped);
        }
        this.showPage(clamped);
        this.broadcastChanges();
    }

    @Override
    protected void loadSettingsFromHost(IConfigManager cm) {
        this.setFuzzyMode(cm.getSetting(Settings.FUZZY_MODE));
    }

    @Override
    public void broadcastChanges() {
        if (this.isServerSide() && this.getHost() instanceof BlackHoleInterfaceBlockEntity bh) {
            this.page = bh.getPage();
        }
        super.broadcastChanges();
    }

    public void openSetAmountMenu(int configSlot) {
        if (this.isClientSide()) {
            this.sendClientAction("setAmount", configSlot);
            return;
        }
        GenericStack stack = this.getHost().getConfig().getStack(configSlot);
        if (stack != null) {
            SetStockAmountMenu.open((ServerPlayer) this.getPlayer(), this.getLocator(), configSlot, stack.what(), (int) stack.amount());
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < this.slots.size()) {
            Slot slot = this.slots.get(slotId);
            int storageIdx = this.storageSlots.indexOf(slot);
            if (storageIdx >= 0) {
                if (!slot.isActive()) {
                    return;
                }
                if (clickType == ClickType.QUICK_MOVE) {
                    this.quickMoveStack(player, slotId);
                    return;
                }
                if (clickType != ClickType.PICKUP) {
                    // 屏蔽 SWAP / QUICK_CRAFT / PICKUP_ALL / THROW 等原版逻辑，防止破坏 WrappedGenericStack
                    return;
                }
                if (this.isClientSide()) {
                    return;
                }
                this.handleStoragePickup(storageIdx, button);
                this.broadcastChanges();
                return;
            }
        }
        super.clicked(slotId, button, clickType, player);
    }

    private void handleStoragePickup(int storageIdx, int button) {
        GenericStackInv storage = this.getHost().getStorage();
        ItemStack carried = this.getCarried();

        if (!carried.isEmpty()) {
            AEItemKey itemKey = AEItemKey.of(carried);
            if (itemKey == null) {
                return;
            }
            long toInsert = (button == 1) ? 1L : carried.getCount();
            long inserted = storage.insert(storageIdx, itemKey, toInsert, Actionable.MODULATE);
            if (inserted > 0L) {
                ItemStack remain = carried.copy();
                remain.shrink((int) inserted);
                this.setCarried(remain.isEmpty() ? ItemStack.EMPTY : remain);
            }
        } else {
            if (!(storage.getKey(storageIdx) instanceof AEItemKey storedKey)) {
                return;
            }
            long available = storage.getAmount(storageIdx);
            if (available <= 0L) {
                return;
            }
            long maxStack = storedKey.getMaxStackSize();
            long want = (button == 1)
                    ? Math.max(1L, Math.min(available, maxStack) / 2L)
                    : maxStack;
            long extracted = storage.extract(storageIdx, storedKey, want, Actionable.MODULATE);
            if (extracted > 0L) {
                this.setCarried(storedKey.toStack((int) extracted));
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int idx) {
        if (this.isClientSide() || idx < 0 || idx >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot clickSlot = this.slots.get(idx);
        int storageIdx = this.storageSlots.indexOf(clickSlot);
        if (storageIdx >= 0) {
            this.quickMoveFromStorage(storageIdx);
            this.broadcastChanges();
            return ItemStack.EMPTY;
        }

        if (this.isPlayerSideSlot(clickSlot) && clickSlot.hasItem()) {
            ItemStack stack = clickSlot.getItem();
            if (Upgrades.isUpgradeCardItem(stack)) {
                return super.quickMoveStack(player, idx);
            }
            AEItemKey itemKey = AEItemKey.of(stack);
            if (itemKey != null) {
                long remaining = this.insertIntoBestStorageSlot(itemKey, stack.getCount());
                if (remaining < stack.getCount()) {
                    clickSlot.setByPlayer(remaining <= 0L ? ItemStack.EMPTY : stack.copyWithCount((int) remaining));
                    this.broadcastChanges();
                    return ItemStack.EMPTY;
                }
            }
        }
        return super.quickMoveStack(player, idx);
    }

    private void quickMoveFromStorage(int storageIdx) {
        GenericStackInv storage = this.getHost().getStorage();
        if (!(storage.getKey(storageIdx) instanceof AEItemKey storedKey)) {
            return;
        }
        long available = storage.getAmount(storageIdx);
        if (available <= 0L) {
            return;
        }
        long take = Math.min(available, storedKey.getMaxStackSize());
        long extracted = storage.extract(storageIdx, storedKey, take, Actionable.MODULATE);
        if (extracted <= 0L) {
            return;
        }
        ItemStack stack = storedKey.toStack((int) extracted);
        int remaining = this.moveToPlayerInventory(stack);
        if (remaining > 0) {
            storage.insert(storageIdx, storedKey, remaining, Actionable.MODULATE);
        }
    }

    private int moveToPlayerInventory(ItemStack stack) {
        for (Slot dest : this.slots) {
            if (!this.isPlayerSideSlot(dest)) {
                continue;
            }
            if (dest.hasItem() && !stack.isEmpty()) {
                stack = dest.safeInsert(stack);
            }
        }
        for (Slot dest : this.slots) {
            if (!this.isPlayerSideSlot(dest)) {
                continue;
            }
            if (!dest.hasItem() && !stack.isEmpty()) {
                stack = dest.safeInsert(stack);
            }
        }
        return stack.getCount();
    }

    private long insertIntoBestStorageSlot(AEItemKey itemKey, long amount) {
        GenericStackInv storage = this.getHost().getStorage();
        long remaining = amount;
        int pageStart = this.page * PAGE_SIZE;
        int pageEnd = pageStart + PAGE_SIZE;

        // 1) 优先叠入当前页同物品槽；2) 其余页同物品槽；3) 当前页空槽；4) 其余页空槽
        for (int i = pageStart; i < pageEnd && remaining > 0L; i++) {
            if (itemKey.equals(storage.getKey(i))) {
                remaining -= storage.insert(i, itemKey, remaining, Actionable.MODULATE);
            }
        }
        for (int i = 0; i < storage.size() && remaining > 0L; i++) {
            if ((i < pageStart || i >= pageEnd) && itemKey.equals(storage.getKey(i))) {
                remaining -= storage.insert(i, itemKey, remaining, Actionable.MODULATE);
            }
        }
        for (int i = pageStart; i < pageEnd && remaining > 0L; i++) {
            if (storage.getKey(i) == null) {
                remaining -= storage.insert(i, itemKey, remaining, Actionable.MODULATE);
            }
        }
        for (int i = 0; i < storage.size() && remaining > 0L; i++) {
            if ((i < pageStart || i >= pageEnd) && storage.getKey(i) == null) {
                remaining -= storage.insert(i, itemKey, remaining, Actionable.MODULATE);
            }
        }
        return remaining;
    }
}
