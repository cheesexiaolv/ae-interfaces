package com.cheesexiaolv.aeinterfaces.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.slot.FakeSlot;
import appeng.menu.slot.RestrictedInputSlot;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/**
 * 跨网络 IO 端口配置界面（9 个 {@link FakeSlot} 配置槽 + 3 个速度卡升级槽 + K/C 与方向操作）。
 *
 * <p>界面布局见 {@code assets/ae2/screens/interport.json} 与 {@code guis/ae_interfaces_interport.png}。
 */
public class InterportMenu extends AEBaseMenu {

    public static final MenuType<InterportMenu> TYPE =
            MenuTypeBuilder.create(InterportMenu::new, InterportBlockEntity.class).build("interport");

    @GuiSync(1)
    public int posX;
    @GuiSync(2)
    public int posY;
    @GuiSync(3)
    public int posZ;

    public InterportMenu(int id, Inventory playerInventory, InterportBlockEntity host) {
        super(TYPE, id, playerInventory, host);

        if (this.getBlockEntity() instanceof InterportBlockEntity port) {
            var configInv = port.getConfigInventory();
            for (int i = 0; i < InterportBlockEntity.SLOTS; i++) {
                this.addSlot(new FakeSlot(configInv, i), SlotSemantics.CONFIG);
            }
            var upgrades = port.getUpgrades();
            for (int i = 0; i < upgrades.size(); i++) {
                this.addSlot(new RestrictedInputSlot(RestrictedInputSlot.PlacableItemType.UPGRADES, upgrades, i),
                        SlotSemantics.UPGRADE);
            }
        }

        this.createPlayerInventorySlots(playerInventory);

        this.registerClientAction("clearSlot", Integer.class, this::handleClearSlot);
        this.registerClientAction("adjust", String.class, this::handleAdjust);
        this.registerClientAction("toggleDir", this::handleToggleDir);
    }

    public InterportBlockEntity getPort() {
        return this.getBlockEntity() instanceof InterportBlockEntity port ? port : null;
    }

    @Override
    public void broadcastChanges() {
        if (this.isServerSide() && this.getBlockEntity() instanceof InterportBlockEntity port) {
            this.posX = port.getBlockPos().getX();
            this.posY = port.getBlockPos().getY();
            this.posZ = port.getBlockPos().getZ();
        }
        super.broadcastChanges();
    }

    private void handleClearSlot(Integer slot) {
        if (this.getBlockEntity() instanceof InterportBlockEntity port) {
            port.clearSlot(slot);
        }
    }

    /** 参数格式 "槽下标:字段(k|c):增量"。 */
    private void handleAdjust(String payload) {
        if (!(this.getBlockEntity() instanceof InterportBlockEntity port)) {
            return;
        }
        String[] parts = payload.split(":");
        if (parts.length != 3) {
            return;
        }
        try {
            int slot = Integer.parseInt(parts[0]);
            long delta = Long.parseLong(parts[2]);
            if ("k".equals(parts[1])) {
                port.setSlotKeep(slot, port.getSlotKeep(slot) + delta);
            } else {
                port.setSlotCap(slot, port.getSlotCap(slot) + delta);
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private void handleToggleDir() {
        if (this.getBlockEntity() instanceof InterportBlockEntity port) {
            port.setDirection(port.getDirection() == InterportBlockEntity.TransferDirection.A_TO_B
                    ? InterportBlockEntity.TransferDirection.B_TO_A
                    : InterportBlockEntity.TransferDirection.A_TO_B);
        }
    }

    public void clearSlot(int slot) {
        this.sendClientAction("clearSlot", slot);
    }

    public void adjust(int slot, char field, long delta) {
        this.sendClientAction("adjust", slot + ":" + field + ":" + delta);
    }

    public void toggleDirection() {
        this.sendClientAction("toggleDir");
    }
}
