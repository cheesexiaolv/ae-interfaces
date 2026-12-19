package com.cheesexiaolv.aeinterfaces.menu;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.api.upgrades.Upgrades;
import appeng.helpers.InterfaceLogicHost;
import appeng.helpers.externalstorage.GenericStackInv;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.InterfaceMenu;
import appeng.menu.implementations.MenuTypeBuilder;
import com.cheesexiaolv.aeinterfaces.logic.StockInterfaceLogic;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * ME 库存接口菜单：直接继承原版 {@link InterfaceMenu}，保持对界面类 Mixin 的兼容性，
 * 补充每槽「全量模式」掩码与反相卡状态同步，并安全拦截存储槽点击/Shift 转移直接代理到 ME 网络。
 */
public class StockInterfaceMenu extends InterfaceMenu {

    public static final MenuType<StockInterfaceMenu> TYPE =
            MenuTypeBuilder.create(StockInterfaceMenu::new, InterfaceLogicHost.class)
                    .build("ae_interfaces_stock_interface");

    @GuiSync(10)
    public int fullExposureMask;
    @GuiSync(11)
    public boolean inverterInstalled;

    public StockInterfaceMenu(int id, Inventory ip, InterfaceLogicHost host) {
        super(TYPE, id, ip, host);
        this.registerClientAction("toggleFullExposure", Integer.class, this::handleToggleFullExposure);
    }

    @Override
    public void broadcastChanges() {
        if (this.isServerSide() && this.getHost().getInterfaceLogic() instanceof StockInterfaceLogic logic) {
            this.fullExposureMask = logic.getFullExposureMask();
            this.inverterInstalled = logic.isInverterInstalled();
        }
        super.broadcastChanges();
    }

    public boolean isSlotFullExposure(int slot) {
        return (this.fullExposureMask & (1 << slot)) != 0;
    }

    public void toggleFullExposure(int slot) {
        this.sendClientAction("toggleFullExposure", slot);
    }

    private void handleToggleFullExposure(Integer slot) {
        if (slot != null && this.getHost().getInterfaceLogic() instanceof StockInterfaceLogic logic) {
            logic.setSlotFullExposure(slot, !logic.isSlotFullExposure(slot));
            this.fullExposureMask = logic.getFullExposureMask();
            this.broadcastChanges();
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < this.slots.size()) {
            Slot slot = this.slots.get(slotId);
            List<Slot> storageSlots = this.getSlots(SlotSemantics.STORAGE);
            int storageIdx = storageSlots.indexOf(slot);
            if (storageIdx >= 0) {
                if (!slot.isActive()) {
                    return;
                }
                if (clickType == ClickType.QUICK_MOVE) {
                    this.quickMoveStack(player, slotId);
                    return;
                }
                if (clickType != ClickType.PICKUP) {
                    // 屏蔽 SWAP / QUICK_CRAFT / PICKUP_ALL / THROW，防止原版槽位逻辑绕过代理存储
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
            // extract 会走 ProxiedStorageInv#extract，严格实时校验限额/反相保留/全量规则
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
        List<Slot> storageSlots = this.getSlots(SlotSemantics.STORAGE);
        int storageIdx = storageSlots.indexOf(clickSlot);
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
                long inserted = this.getHost().getStorage().insert(0, itemKey, stack.getCount(), Actionable.MODULATE);
                if (inserted > 0L) {
                    long remaining = stack.getCount() - inserted;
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
}
