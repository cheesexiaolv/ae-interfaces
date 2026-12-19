package com.cheesexiaolv.aeinterfaces.menu;

import appeng.api.config.Settings;
import appeng.api.util.IConfigManager;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import appeng.menu.slot.FakeSlot;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/**
 * 跨网络 IO 端口菜单：继承 {@link UpgradeableMenu} 以复用右侧升级面板、工具箱与红石模式同步。
 *
 * <p>{@code @GuiSync} 编号避开父类已占用的 0 / 1 / 5 / 6，从 10 起算。
 */
public class InterportMenu extends UpgradeableMenu<InterportBlockEntity> {

    public static final MenuType<InterportMenu> TYPE =
            MenuTypeBuilder.create(InterportMenu::new, InterportBlockEntity.class).build("interport");

    @GuiSync(10)
    public boolean bToA;
    @GuiSync(11)
    public boolean pullMode;
    @GuiSync(12)
    public int sideAOrdinal = Direction.NORTH.get3DDataValue();
    @GuiSync(13)
    public int sideBOrdinal = Direction.SOUTH.get3DDataValue();
    @GuiSync(14)
    public int facingOrdinal = Direction.NORTH.get3DDataValue();
    @GuiSync(15)
    public int gridAState;
    @GuiSync(16)
    public int gridASize;
    @GuiSync(17)
    public int gridBState;
    @GuiSync(18)
    public int gridBSize;
    @GuiSync(19)
    public long ratePerSec;
    @GuiSync(20)
    public long totalBuffered;
    @GuiSync(21)
    public int selectedSlot;
    @GuiSync(22)
    public long selectedKeep;
    @GuiSync(23)
    public long selectedCap;
    @GuiSync(24)
    public long selectedBuffered;
    @GuiSync(25)
    public int selectedStatus;
    @GuiSync(26)
    public int selectedAmountPerUnit = 1;
    @GuiSync(27)
    public boolean highFreq;

    public InterportMenu(int id, Inventory playerInventory, InterportBlockEntity host) {
        super(TYPE, id, playerInventory, host);

        this.registerClientAction("selectSlot", Integer.class, this::handleSelectSlot);
        this.registerClientAction("clearSlot", Integer.class, this::handleClearSlot);
        this.registerClientAction("setKeep", String.class, this::handleSetKeep);
        this.registerClientAction("setCap", String.class, this::handleSetCap);
        this.registerClientAction("adjust", String.class, this::handleAdjust);
        this.registerClientAction("toggleDir", this::handleToggleDir);
        this.registerClientAction("toggleMode", this::handleToggleMode);
        this.registerClientAction("toggleFreq", this::handleToggleFreq);
        this.registerClientAction("setSide", String.class, this::handleSetSide);
    }

    @Override
    protected void setupConfig() {
        InterportBlockEntity port = this.getHost();
        var configWrapper = port.getConfigInventory().createMenuWrapper();
        for (int i = 0; i < InterportBlockEntity.SLOTS; i++) {
            this.addSlot(new FakeSlot(configWrapper, i), SlotSemantics.CONFIG);
        }
    }

    @Override
    protected void loadSettingsFromHost(IConfigManager cm) {
        this.setRedStoneMode(cm.getSetting(Settings.REDSTONE_CONTROLLED));
    }

    @Override
    public void broadcastChanges() {
        if (this.isServerSide()) {
            InterportBlockEntity port = this.getHost();
            this.bToA = port.getDirection() == InterportBlockEntity.TransferDirection.B_TO_A;
            this.pullMode = port.getTransferMode() == InterportBlockEntity.TransferMode.PULL;
            this.highFreq = port.getFrequencyMode() == InterportBlockEntity.FrequencyMode.HIGH;
            this.sideAOrdinal = port.getSideA().get3DDataValue();
            this.sideBOrdinal = port.getSideB().get3DDataValue();
            this.facingOrdinal = port.getFacing().get3DDataValue();
            this.gridAState = port.getGridStateA();
            this.gridASize = port.getGridSizeA();
            this.gridBState = port.getGridStateB();
            this.gridBSize = port.getGridSizeB();
            this.ratePerSec = port.getRatePerSecond();
            this.totalBuffered = port.getBufferStorage().totalBuffered();

            int slot = Math.max(0, Math.min(InterportBlockEntity.SLOTS - 1, this.selectedSlot));
            this.selectedSlot = slot;
            this.selectedKeep = port.getSlotKeep(slot);
            this.selectedCap = port.getSlotCap(slot);
            this.selectedBuffered = port.getSlotBuffered(slot);
            this.selectedStatus = port.getSlotStatusCode(slot);
            var key = port.getSlotItem(slot);
            this.selectedAmountPerUnit = key != null ? Math.max(1, key.getAmountPerUnit()) : 1;
        }
        super.broadcastChanges();
    }

    // ---- 服务端动作处理 ----

    private void handleSelectSlot(Integer slot) {
        if (slot != null && slot >= 0 && slot < InterportBlockEntity.SLOTS) {
            this.selectedSlot = slot;
            this.broadcastChanges();
        }
    }

    private void handleClearSlot(Integer slot) {
        if (slot != null && slot >= 0 && slot < InterportBlockEntity.SLOTS) {
            this.getHost().clearSlot(slot);
        }
    }

    private void handleSetKeep(String payload) {
        long[] parsed = parseSlotValue(payload);
        if (parsed != null) {
            this.getHost().setSlotKeep((int) parsed[0], parsed[1]);
        }
    }

    private void handleSetCap(String payload) {
        long[] parsed = parseSlotValue(payload);
        if (parsed != null) {
            this.getHost().setSlotCap((int) parsed[0], parsed[1]);
        }
    }

    private void handleAdjust(String payload) {
        String[] parts = payload.split(":");
        if (parts.length != 3) {
            return;
        }
        try {
            int slot = Integer.parseInt(parts[0]);
            long rawDelta = Long.parseLong(parts[2]);
            InterportBlockEntity port = this.getHost();
            var key = port.getSlotItem(slot);
            long unit = key != null ? Math.max(1L, key.getAmountPerUnit()) : 1L;
            long delta = rawDelta * unit;
            if ("k".equals(parts[1])) {
                port.setSlotKeep(slot, port.getSlotKeep(slot) + delta);
            } else {
                port.setSlotCap(slot, port.getSlotCap(slot) + delta);
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private void handleToggleDir() {
        InterportBlockEntity port = this.getHost();
        port.setDirection(port.getDirection() == InterportBlockEntity.TransferDirection.A_TO_B
                ? InterportBlockEntity.TransferDirection.B_TO_A
                : InterportBlockEntity.TransferDirection.A_TO_B);
    }

    private void handleToggleMode() {
        InterportBlockEntity port = this.getHost();
        port.setTransferMode(port.getTransferMode() == InterportBlockEntity.TransferMode.PUSH
                ? InterportBlockEntity.TransferMode.PULL
                : InterportBlockEntity.TransferMode.PUSH);
    }

    private void handleToggleFreq() {
        InterportBlockEntity port = this.getHost();
        port.setFrequencyMode(port.getFrequencyMode() == InterportBlockEntity.FrequencyMode.LOW
                ? InterportBlockEntity.FrequencyMode.HIGH
                : InterportBlockEntity.FrequencyMode.LOW);
    }

    private void handleSetSide(String payload) {
        InterportBlockEntity port = this.getHost();
        if ("reset".equals(payload)) {
            port.resetSides();
            return;
        }
        String[] parts = payload.split(":");
        if (parts.length != 2) {
            return;
        }
        try {
            Direction dir = Direction.from3DDataValue(Integer.parseInt(parts[1]));
            if ("A".equals(parts[0])) {
                port.setSideA(dir);
            } else if ("B".equals(parts[0])) {
                port.setSideB(dir);
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private static long[] parseSlotValue(String payload) {
        String[] parts = payload.split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            int slot = Integer.parseInt(parts[0]);
            long val = Long.parseLong(parts[1]);
            if (slot < 0 || slot >= InterportBlockEntity.SLOTS) {
                return null;
            }
            return new long[]{slot, Math.max(0L, val)};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    // ---- 给客户端屏幕调用的入口 ----

    public void selectSlot(int slot) {
        this.sendClientAction("selectSlot", slot);
    }

    public void clearSlot(int slot) {
        this.sendClientAction("clearSlot", slot);
    }

    public void setKeep(int slot, long value) {
        this.sendClientAction("setKeep", slot + ":" + Math.max(0L, value));
    }

    public void setCap(int slot, long value) {
        this.sendClientAction("setCap", slot + ":" + Math.max(0L, value));
    }

    public void adjust(int slot, char field, long delta) {
        this.sendClientAction("adjust", slot + ":" + field + ":" + delta);
    }

    public void toggleDirection() {
        this.sendClientAction("toggleDir");
    }

    public void toggleMode() {
        this.sendClientAction("toggleMode");
    }

    public void toggleFrequency() {
        this.sendClientAction("toggleFreq");
    }

    public void setSide(boolean isA, Direction dir) {
        this.sendClientAction("setSide", (isA ? "A:" : "B:") + dir.get3DDataValue());
    }

    public void resetSides() {
        this.sendClientAction("setSide", "reset");
    }
}
