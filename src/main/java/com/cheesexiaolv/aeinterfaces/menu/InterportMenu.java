package com.cheesexiaolv.aeinterfaces.menu;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.slot.FakeSlot;
import appeng.menu.slot.RestrictedInputSlot;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * 端口的配置界面（9 槽 × {标记物品, K, C} + 方向）。
 *
 * <p>设计取舍：**不注册 FakeSlot**，配置槽由客户端屏幕自己画、自己命中测试，
 * 改配置时只把「槽位下标 / 增减量」发给服务端，物品从 {@code getCarried()} 取——
 * 这样不用把 ItemStack 塞进网络包（AE2 的 client action 用的是无 registry 的 FriendlyByteBuf）。
 *
 * <p>界面坐标来自 {@code assets/ae2/screens/interport.json} + {@code guis/ae_interfaces_interport.png}。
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

        // 9 个配置槽：FakeSlot = "只记物品、不真正存"的 AE2 假槽，点击/拖入由 AE2 处理。
        if (this.getBlockEntity() instanceof InterportBlockEntity port) {
            var configInv = port.getConfigInventory();
            for (int i = 0; i < InterportBlockEntity.SLOTS; i++) {
                this.addSlot(new FakeSlot(configInv, i), SlotSemantics.CONFIG);
            }
            // 升级槽：速度卡 ×3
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

    private void handleSetSlot(Integer slot) {
        if (!(this.getBlockEntity() instanceof InterportBlockEntity port)) {
            return;
        }
        ItemStack carried = this.getCarried();
        port.setSlotFromStack(slot, carried);
    }

    private void handleClearSlot(Integer slot) {
        if (this.getBlockEntity() instanceof InterportBlockEntity port) {
            port.clearSlot(slot);
        }
    }

    /** 参数格式 "槽下标:字段:k 或 c:增量"。 */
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

    // ---- 给屏幕用的公开入口（屏幕不能直接调 protected 的 sendClientAction）----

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
