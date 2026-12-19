package com.cheesexiaolv.aeinterfaces.client;

import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AETextField;
import appeng.client.gui.widgets.IconButton;
import appeng.client.gui.widgets.ServerSettingToggleButton;
import appeng.client.gui.widgets.SettingToggleButton;
import appeng.core.definitions.AEItems;
import appeng.menu.SlotSemantics;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.List;
import java.util.Optional;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * 跨网络 IO 端口界面（176×224，画布 256×256，严格遵循 AE2 1.21.1 原生风格）：
 * <ul>
 *   <li>左侧工具栏：帮助（原生）、红石控制（装红石卡显示）、A↔B 方向、推/拉模式、低频/高频切换；</li>
 *   <li>右侧浮动面板：升级槽 ×4（速度卡 ×3 + 红石卡 ×1）与工具箱；</li>
 *   <li>顶部：9 个配置槽（左键选中、右键清空、滚轮调 K、Shift+滚轮调 C、Ctrl ×10）；</li>
 *   <li>中左区：AE2 原生 {@link AETextField} + {@code AE2Button}（K/C 精确设置）及凹槽状态视口；</li>
 *   <li>中右区：凹槽 6 面连接配置小立方体（左键设 A 面，右键设 B 面，撞面互换，底部复位按钮）。</li>
 * </ul>
 */
public class InterportScreen extends UpgradeableScreen<InterportMenu> {

    private static final ResourceLocation ICONS =
            ResourceLocation.fromNamespaceAndPath(AeInterfaces.MODID, "textures/guis/interport_icons.png");

    private static final int ICON_PUSH = 0;
    private static final int ICON_PULL = 16;
    private static final int ICON_FREQ_LOW = 32;
    private static final int ICON_FREQ_HIGH = 48;

    private static final int CONFIG_SLOTS = InterportBlockEntity.SLOTS;
    private static final int CUBE_X = 119;
    private static final int CUBE_Y = 48;
    private static final int FACE_SIZE = 14;
    private static final int FACE_GAP = 2;

    private record FaceCell(int gx, int gy, String relKey, String shortLabel) {
        int x() {
            return CUBE_X + this.gx * (FACE_SIZE + FACE_GAP);
        }

        int y() {
            return CUBE_Y + this.gy * (FACE_SIZE + FACE_GAP);
        }

        boolean hit(int rx, int ry) {
            int x0 = this.x();
            int y0 = this.y();
            return rx >= x0 && rx < x0 + FACE_SIZE && ry >= y0 && ry < y0 + FACE_SIZE;
        }
    }

    private static final FaceCell[] FACES = new FaceCell[]{
            new FaceCell(1, 0, "up", "U"),
            new FaceCell(0, 1, "left", "L"),
            new FaceCell(1, 1, "front", "F"),
            new FaceCell(2, 1, "right", "R"),
            new FaceCell(1, 2, "down", "D"),
            new FaceCell(2, 2, "back", "B")
    };

    private final SettingToggleButton<RedstoneMode> redstoneMode;
    private final AETextField keepBox;
    private final AETextField capBox;

    private int selected;
    private int lastSyncedSlot = -1;
    private long lastSyncedKeep = -1L;
    private long lastSyncedCap = -1L;

    public InterportScreen(InterportMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);

        // 左侧原生工具栏：红石控制 + 方向 + 推/拉 + 低频/高频
        this.redstoneMode = new ServerSettingToggleButton<>(Settings.REDSTONE_CONTROLLED, RedstoneMode.IGNORE);
        this.addToLeftToolbar(this.redstoneMode);

        this.addToLeftToolbar(new NativeIconButton(
                b -> menu.toggleDirection(),
                () -> menu.bToA ? Icon.ARROW_LEFT : Icon.ARROW_RIGHT,
                () -> List.of(
                        Component.translatable(menu.bToA
                                ? "gui.ae_interfaces.interport.dir.b2a"
                                : "gui.ae_interfaces.interport.dir.a2b"),
                        Component.translatable("gui.ae_interfaces.interport.dir.tooltip")
                )));

        this.addToLeftToolbar(new InterportIconButton(
                b -> menu.toggleMode(),
                () -> menu.pullMode ? ICON_PULL : ICON_PUSH,
                () -> List.of(
                        Component.translatable(menu.pullMode
                                ? "gui.ae_interfaces.interport.mode.pull.title"
                                : "gui.ae_interfaces.interport.mode.push.title"),
                        Component.translatable(menu.pullMode
                                ? "gui.ae_interfaces.interport.mode.pull.tooltip"
                                : "gui.ae_interfaces.interport.mode.push.tooltip")
                )));

        this.addToLeftToolbar(new InterportIconButton(
                b -> menu.toggleFrequency(),
                () -> menu.highFreq ? ICON_FREQ_HIGH : ICON_FREQ_LOW,
                () -> List.of(
                        Component.translatable(menu.highFreq
                                ? "gui.ae_interfaces.interport.freq.high.title"
                                : "gui.ae_interfaces.interport.freq.low.title"),
                        Component.translatable(menu.highFreq
                                ? "gui.ae_interfaces.interport.freq.high.tooltip"
                                : "gui.ae_interfaces.interport.freq.low.tooltip")
                )));

        // 原生 AE2 输入框与键帽按钮（必须在构造器中注册，由 AEBaseScreen#init 统一布局）
        this.keepBox = this.widgets.addTextField("keepInput");
        this.keepBox.setMaxLength(15);
        this.keepBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        this.keepBox.setTooltipMessage(List.of(Component.translatable("gui.ae_interfaces.interport.keep.tooltip")));

        this.capBox = this.widgets.addTextField("capInput");
        this.capBox.setMaxLength(15);
        this.capBox.setFilter(s -> s.isEmpty() || s.chars().allMatch(Character::isDigit));
        this.capBox.setTooltipMessage(List.of(Component.translatable("gui.ae_interfaces.interport.cap.tooltip")));

        this.widgets.addButton("applyKeep", Component.translatable("gui.ae_interfaces.interport.apply"), this::applyKeep);
        this.widgets.addButton("applyCap", Component.translatable("gui.ae_interfaces.interport.apply"), this::applyCap);
        this.widgets.addButton("resetSides", Component.translatable("gui.ae_interfaces.interport.reset_sides"), menu::resetSides);
    }

    @Override
    protected void init() {
        super.init();
        this.keepBox.setValue(Long.toString(this.menu.selectedKeep));
        this.capBox.setValue(Long.toString(this.menu.selectedCap));
        this.menu.selectSlot(this.selected);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        this.redstoneMode.set(this.menu.getRedStoneMode());
        this.redstoneMode.setVisibility(this.menu.hasUpgrade(AEItems.REDSTONE_CARD));

        boolean slotChanged = this.menu.selectedSlot != this.lastSyncedSlot;
        if (slotChanged || (!this.keepBox.isFocused() && this.menu.selectedKeep != this.lastSyncedKeep)) {
            this.keepBox.setValue(Long.toString(this.menu.selectedKeep));
            this.lastSyncedKeep = this.menu.selectedKeep;
        }
        if (slotChanged || (!this.capBox.isFocused() && this.menu.selectedCap != this.lastSyncedCap)) {
            this.capBox.setValue(Long.toString(this.menu.selectedCap));
            this.lastSyncedCap = this.menu.selectedCap;
        }
        this.lastSyncedSlot = this.menu.selectedSlot;
    }

    private void applyKeep() {
        long val = parseBox(this.keepBox);
        if (val >= 0L) {
            this.menu.setKeep(this.selected, val);
            this.lastSyncedKeep = val;
            this.keepBox.setFocused(false);
        }
    }

    private void applyCap() {
        long val = parseBox(this.capBox);
        if (val >= 0L) {
            this.menu.setCap(this.selected, val);
            this.lastSyncedCap = val;
            this.capBox.setFocused(false);
        }
    }

    private static long parseBox(AETextField box) {
        String text = box.getValue().trim();
        if (text.isEmpty()) {
            return 0L;
        }
        try {
            return Math.max(0L, Long.parseLong(text));
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    private Direction faceToWorld(FaceCell cell) {
        Direction front = Direction.from3DDataValue(this.menu.facingOrdinal);
        return switch (cell.relKey()) {
            case "up" -> Direction.UP;
            case "down" -> Direction.DOWN;
            case "front" -> front;
            case "back" -> front.getOpposite();
            case "left" -> front.getClockWise();
            case "right" -> front.getCounterClockWise();
            default -> front;
        };
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(g, offsetX, offsetY, mouseX, mouseY);

        int defaultText = this.style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();

        // 选中配置槽高亮（AE2 赛特斯青蓝选区；必须从 SlotSemantics.CONFIG 取槽，避免误中前面的升级槽）
        List<Slot> configSlots = this.menu.getSlots(SlotSemantics.CONFIG);
        if (this.selected >= 0 && this.selected < configSlots.size()) {
            Slot slot = configSlots.get(this.selected);
            g.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, 0xFFDAFFFF);
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x66ACE9FF);
        }

        // K / C 行标签（与 12px 输入框、20px 按钮共享垂直中轴）
        g.drawString(this.font, "K", 8, 47, defaultText, false);
        g.drawString(this.font, "C", 8, 71, defaultText, false);

        // 凹槽状态视口（x=8..109, y=92..122）：3 行紧凑状态信息
        String lineNet = "A:" + stateSymbol(this.menu.gridAState) + this.menu.gridASize
                + "  B:" + stateSymbol(this.menu.gridBState) + this.menu.gridBSize;
        String freqTag = Component.translatable(this.menu.highFreq
                ? "gui.ae_interfaces.interport.freq.high.short"
                : "gui.ae_interfaces.interport.freq.low.short").getString();
        String lineRate = formatCompact(this.menu.ratePerSec) + " op/s · " + freqTag;
        String unitSuffix = this.menu.selectedAmountPerUnit > 1 ? "mB" : "";
        String lineSlot = "#" + this.selected + " " + formatCompact(this.menu.selectedBuffered) + unitSuffix
                + " · " + statusLabel(this.menu.selectedStatus);

        g.drawString(this.font, lineNet, 11, 94, 0xFFF2F2F2, false);
        g.drawString(this.font, lineRate, 11, 104, 0xFFDAFFFF, false);
        g.drawString(this.font, lineSlot, 11, 114, statusColorOnSlate(this.menu.selectedStatus), false);

        // 6 面连接配置小立方体（A=赛特斯蓝，B=福鲁伊克斯紫，未分配=冷靛灰）
        Direction sideA = Direction.from3DDataValue(this.menu.sideAOrdinal);
        Direction sideB = Direction.from3DDataValue(this.menu.sideBOrdinal);
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;
        for (FaceCell cell : FACES) {
            Direction worldDir = this.faceToWorld(cell);
            boolean isA = worldDir == sideA;
            boolean isB = worldDir == sideB;
            int bg = isA ? 0xFF7DA9D2 : isB ? 0xFF915DCD : 0xFF696D88;
            int border = cell.hit(rx, ry) ? 0xFFDAFFFF : 0xFF413F54;
            int x0 = cell.x();
            int y0 = cell.y();
            g.fill(x0, y0, x0 + FACE_SIZE, y0 + FACE_SIZE, border);
            g.fill(x0 + 1, y0 + 1, x0 + FACE_SIZE - 1, y0 + FACE_SIZE - 1, bg);
            String mark = isA ? "A" : isB ? "B" : cell.shortLabel();
            int tw = this.font.width(mark);
            g.drawString(this.font, mark, x0 + (FACE_SIZE - tw) / 2, y0 + 3, 0xFFF2F2F2, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        super.render(g, mouseX, mouseY, partialTicks);
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;
        Direction sideA = Direction.from3DDataValue(this.menu.sideAOrdinal);
        Direction sideB = Direction.from3DDataValue(this.menu.sideBOrdinal);
        for (FaceCell cell : FACES) {
            if (cell.hit(rx, ry)) {
                Direction worldDir = this.faceToWorld(cell);
                String owner = worldDir == sideA ? "A" : worldDir == sideB ? "B" : "-";
                g.renderTooltip(
                        this.font,
                        List.of(
                                Component.translatable("gui.ae_interfaces.interport.face." + cell.relKey())
                                        .append(" (" + worldDir.getName() + "): " + owner),
                                Component.translatable("gui.ae_interfaces.interport.face.hint")
                        ),
                        Optional.empty(),
                        mouseX,
                        mouseY);
                break;
            }
        }
    }

    private static String stateSymbol(int state) {
        return switch (state) {
            case InterportBlockEntity.GRID_ONLINE -> "●";
            case InterportBlockEntity.GRID_NO_CHANNEL -> "◐";
            default -> "○";
        };
    }

    private static String statusLabel(int code) {
        return switch (code) {
            case InterportBlockEntity.STATUS_ACTIVE -> Component.translatable("gui.ae_interfaces.interport.status.active").getString();
            case InterportBlockEntity.STATUS_WAIT_KEEP -> Component.translatable("gui.ae_interfaces.interport.status.wait_keep").getString();
            case InterportBlockEntity.STATUS_BACKPRESSURE -> Component.translatable("gui.ae_interfaces.interport.status.backpressure").getString();
            case InterportBlockEntity.STATUS_REDSTONE_OFF -> Component.translatable("gui.ae_interfaces.interport.status.redstone_off").getString();
            case InterportBlockEntity.STATUS_OFFLINE -> Component.translatable("gui.ae_interfaces.interport.status.offline").getString();
            default -> Component.translatable("gui.ae_interfaces.interport.status.empty").getString();
        };
    }

    private static int statusColorOnSlate(int code) {
        return switch (code) {
            case InterportBlockEntity.STATUS_ACTIVE -> 0xFFA1FF9C;
            case InterportBlockEntity.STATUS_WAIT_KEEP, InterportBlockEntity.STATUS_BACKPRESSURE -> 0xFFE8C64B;
            case InterportBlockEntity.STATUS_REDSTONE_OFF, InterportBlockEntity.STATUS_OFFLINE -> 0xFFFF9B9B;
            default -> 0xFFDEDFE3;
        };
    }

    private static String formatCompact(long value) {
        if (value >= 1_000_000L) {
            return String.format("%.1fM", value / 1_000_000.0);
        }
        if (value >= 10_000L) {
            return String.format("%.1fK", value / 1_000.0);
        }
        return Long.toString(value);
    }

    private int hoveredConfigSlot(double mouseX, double mouseY) {
        int rx = (int) (mouseX - this.leftPos);
        int ry = (int) (mouseY - this.topPos);
        List<Slot> configSlots = this.menu.getSlots(SlotSemantics.CONFIG);
        for (int i = 0; i < CONFIG_SLOTS && i < configSlots.size(); i++) {
            Slot slot = configSlots.get(i);
            if (rx >= slot.x && rx < slot.x + 18 && ry >= slot.y && ry < slot.y + 18) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int rx = (int) (mouseX - this.leftPos);
        int ry = (int) (mouseY - this.topPos);

        // 1) 6 面连接配置小立方体：左键设 A，右键设 B
        for (FaceCell cell : FACES) {
            if (cell.hit(rx, ry)) {
                Direction worldDir = this.faceToWorld(cell);
                if (button == 0) {
                    this.menu.setSide(true, worldDir);
                    return true;
                } else if (button == 1) {
                    this.menu.setSide(false, worldDir);
                    return true;
                }
            }
        }

        // 2) 配置槽：左键选中并同步，右键清空
        int idx = this.hoveredConfigSlot(mouseX, mouseY);
        if (idx >= 0) {
            if (button == 0) {
                this.selected = idx;
                this.menu.selectSlot(idx);
            } else if (button == 1) {
                this.menu.clearSlot(idx);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int idx = this.hoveredConfigSlot(mouseX, mouseY);
        if (idx >= 0 && scrollY != 0) {
            this.selected = idx;
            this.menu.selectSlot(idx);
            boolean ctrl = Screen.hasControlDown();
            boolean shift = Screen.hasShiftDown();
            long step = (ctrl ? 10L : 1L) * (scrollY > 0 ? 1L : -1L);
            this.menu.adjust(idx, shift ? 'c' : 'k', step);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.keepBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                this.applyKeep();
                return true;
            }
            if (keyCode == 256) {
                this.keepBox.setFocused(false);
                return true;
            }
            return this.keepBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        if (this.capBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                this.applyCap();
                return true;
            }
            if (keyCode == 256) {
                this.capBox.setFocused(false);
                return true;
            }
            return this.capBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** 直接复用 AE2 原生 {@link Icon} 枚举图标（例如方向箭头 {@code ARROW_RIGHT / ARROW_LEFT}）。 */
    private static final class NativeIconButton extends IconButton {
        private final Supplier<Icon> iconSupplier;
        private final Supplier<List<Component>> tooltipSupplier;

        NativeIconButton(OnPress onPress, Supplier<Icon> iconSupplier, Supplier<List<Component>> tooltipSupplier) {
            super(onPress);
            this.iconSupplier = iconSupplier;
            this.tooltipSupplier = tooltipSupplier;
        }

        @Override
        protected Icon getIcon() {
            return this.iconSupplier.get();
        }

        @Override
        public List<Component> getTooltipMessage() {
            return this.tooltipSupplier.get();
        }
    }

    /** 遵循 ae2-modern-style §4：复用原生 18×20 工具栏底板并叠加纯白单色 16×16 图标。 */
    private static final class InterportIconButton extends IconButton {
        private final IntSupplier iconU;
        private final Supplier<List<Component>> tooltipSupplier;

        InterportIconButton(OnPress onPress, IntSupplier iconU, Supplier<List<Component>> tooltipSupplier) {
            super(onPress);
            this.iconU = iconU;
            this.tooltipSupplier = tooltipSupplier;
        }

        @Override
        protected Icon getIcon() {
            return Icon.HELP;
        }

        @Override
        public List<Component> getTooltipMessage() {
            return this.tooltipSupplier.get();
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            if (!this.visible) {
                return;
            }
            int x = this.getX();
            int y = this.getY();
            int yOffset = this.isHovered() ? 1 : 0;
            Icon bg = this.isHovered()
                    ? Icon.TOOLBAR_BUTTON_BACKGROUND_HOVER
                    : this.isFocused()
                            ? Icon.TOOLBAR_BUTTON_BACKGROUND_FOCUS
                            : Icon.TOOLBAR_BUTTON_BACKGROUND;
            bg.getBlitter()
                    .dest(x - 1, y + yOffset, 18, 20)
                    .zOffset(2)
                    .blit(g);
            Blitter.texture(ICONS, 128, 128)
                    .src(this.iconU.getAsInt(), 0, 16, 16)
                    .dest(x, y + 1 + yOffset, 16, 16)
                    .zOffset(3)
                    .blit(g);
        }
    }
}
