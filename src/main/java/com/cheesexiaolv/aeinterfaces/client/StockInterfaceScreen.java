package com.cheesexiaolv.aeinterfaces.client;

import appeng.client.gui.Icon;
import appeng.client.gui.implementations.InterfaceScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;
import appeng.menu.SlotSemantics;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.menu.StockInterfaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * ME 库存接口屏幕：继承原版 {@link InterfaceScreen}，在 9 个存储槽下方镜像对齐一组
 * 无背景扁平 AE2 风格模式图标按钮（限额 / 反相保留 / 全量 ∞），反相状态提示走 {@link PaletteColor}。
 */
public class StockInterfaceScreen extends InterfaceScreen<StockInterfaceMenu> {

    private static final ResourceLocation MODE_ICONS =
            ResourceLocation.fromNamespaceAndPath(AeInterfaces.MODID, "textures/guis/stock_mode_icons.png");

    private static final int ICON_CAP = 0;
    private static final int ICON_KEEP = 16;
    private static final int ICON_FULL = 32;

    private final List<StockModeButton> modeButtons = new ArrayList<>(9);

    public StockInterfaceScreen(StockInterfaceMenu menu, Inventory playerInventory,
                                Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);

        List<Slot> configSlots = menu.getSlots(SlotSemantics.CONFIG);
        for (int i = 0; i < configSlots.size(); i++) {
            final int slotIdx = i;
            StockModeButton btn = new StockModeButton(b -> menu.toggleFullExposure(slotIdx));
            btn.setDisableBackground(true);
            this.widgets.add("modeButton" + (1 + i), btn);
            this.modeButtons.add(btn);
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        List<Slot> configSlots = this.menu.getSlots(SlotSemantics.CONFIG);
        boolean inverted = this.menu.inverterInstalled;
        for (int i = 0; i < this.modeButtons.size() && i < configSlots.size(); i++) {
            StockModeButton btn = this.modeButtons.get(i);
            boolean hasItem = !configSlots.get(i).getItem().isEmpty();
            btn.setVisibility(hasItem);
            if (hasItem) {
                btn.setState(this.menu.isSlotFullExposure(i), inverted);
            }
        }
    }

    @Override
    public void drawFG(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(guiGraphics, offsetX, offsetY, mouseX, mouseY);
        if (this.menu.inverterInstalled) {
            Component label = Component.translatable("gui.ae_interfaces.stock_interface.inverter_active");
            int x = 168 - this.font.width(label);
            int color = this.style.getColor(PaletteColor.MUTED_TEXT_COLOR).toARGB();
            guiGraphics.drawString(this.font, label, x, 24, color, false);
        }
    }

    /** 对齐原版 {@code SetAmountButton} 的无底框扁平图标开关（闲置灰 / 悬停白 / 全量 ∞ 高亮）。 */
    private static final class StockModeButton extends IconButton {
        private boolean full;
        private boolean inverted;

        StockModeButton(OnPress onPress) {
            super(onPress);
        }

        void setState(boolean full, boolean inverted) {
            this.full = full;
            this.inverted = inverted;
        }

        @Override
        protected Icon getIcon() {
            return Icon.COG;
        }

        @Override
        public List<Component> getTooltipMessage() {
            if (this.full) {
                return List.of(
                        Component.translatable("gui.ae_interfaces.stock_interface.mode.full.tooltip"));
            }
            if (this.inverted) {
                return List.of(
                        Component.translatable("gui.ae_interfaces.stock_interface.mode.keep.tooltip"));
            }
            return List.of(
                    Component.translatable("gui.ae_interfaces.stock_interface.mode.cap.tooltip"));
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            if (!this.visible) {
                return;
            }
            int u = this.full ? ICON_FULL : (this.inverted ? ICON_KEEP : ICON_CAP);
            int v = this.isHoveredOrFocused() ? 16 : 0;
            Blitter.texture(MODE_ICONS, 64, 64)
                    .src(u, v, 16, 16)
                    .dest(this.getX(), this.getY(), 16, 16)
                    .zOffset(3)
                    .blit(g);
        }
    }
}
