package com.cheesexiaolv.aeinterfaces.client;

import appeng.api.config.FuzzyMode;
import appeng.api.config.Settings;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;
import appeng.client.gui.widgets.ServerSettingToggleButton;
import appeng.client.gui.widgets.SettingToggleButton;
import appeng.core.definitions.AEItems;
import appeng.core.localization.ButtonToolTips;
import com.cheesexiaolv.aeinterfaces.menu.BlackHoleInterfaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * ME 黑洞接口屏幕（36 格，2 页×18 格，带专属标题与翻页）。
 */
public class BlackHoleInterfaceScreen extends UpgradeableScreen<BlackHoleInterfaceMenu> {

    private final SettingToggleButton<FuzzyMode> fuzzyMode;
    private final List<Button> amountButtons = new ArrayList<>();
    private final PageButton nextPage;
    private final PageButton prevPage;

    public BlackHoleInterfaceScreen(BlackHoleInterfaceMenu menu, Inventory playerInventory,
                                      Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);

        this.fuzzyMode = new ServerSettingToggleButton<>(Settings.FUZZY_MODE, FuzzyMode.IGNORE_ALL);
        this.nextPage = new PageButton(b -> menu.setPage(1), Icon.ARROW_RIGHT);
        this.prevPage = new PageButton(b -> menu.setPage(0), Icon.ARROW_LEFT);
        this.nextPage.setMessage(Component.translatable("gui.ae_interfaces.black_hole_interface.next"));
        this.prevPage.setMessage(Component.translatable("gui.ae_interfaces.black_hole_interface.prev"));
        this.addToLeftToolbar(this.fuzzyMode);
        this.addToLeftToolbar(this.nextPage);
        this.addToLeftToolbar(this.prevPage);

        this.widgets.addOpenPriorityButton();

        List<Slot> configSlots = menu.getConfigSlots();
        for (int i = 0; i < configSlots.size(); i++) {
            final int slotIndex = configSlots.get(i).getSlotIndex();
            SetAmountButton button = new SetAmountButton(btn -> menu.openSetAmountMenu(slotIndex));
            button.setDisableBackground(true);
            button.setMessage(ButtonToolTips.InterfaceSetStockAmount.text());
            this.widgets.add("amtButton" + (1 + i), button);
            this.amountButtons.add(button);
        }
    }

    @Override
    public void drawFG(GuiGraphics guiGraphics, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(guiGraphics, offsetX, offsetY, mouseX, mouseY);
        guiGraphics.drawString(
                this.font,
                Component.translatable("gui.ae_interfaces.black_hole_interface.config", this.menu.page + 1),
                8,
                24,
                this.style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB(),
                false);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();

        this.fuzzyMode.set(this.menu.getFuzzyMode());
        this.fuzzyMode.setVisibility(this.menu.hasUpgrade(AEItems.FUZZY_CARD));

        this.menu.showPage(this.menu.page);
        for (Button button : this.amountButtons) {
            button.visible = false;
        }
        this.nextPage.setVisibility(this.menu.page == 0);
        this.prevPage.setVisibility(this.menu.page != 0);

        List<Slot> configSlots = this.menu.getConfigSlots();
        int base = this.menu.page * BlackHoleInterfaceMenu.PAGE_SIZE;
        for (int i = 0; i < BlackHoleInterfaceMenu.PAGE_SIZE && base + i < this.amountButtons.size(); i++) {
            Button button = this.amountButtons.get(base + i);
            button.visible = !configSlots.get(base + i).getItem().isEmpty();
        }
    }

    private static final class PageButton extends IconButton {
        private final Icon icon;

        PageButton(OnPress onPress, Icon icon) {
            super(onPress);
            this.icon = icon;
        }

        @Override
        protected Icon getIcon() {
            return this.icon;
        }
    }

    private static final class SetAmountButton extends IconButton {
        SetAmountButton(OnPress onPress) {
            super(onPress);
        }

        @Override
        protected Icon getIcon() {
            return this.isHoveredOrFocused() ? Icon.COG : Icon.COG_DISABLED;
        }
    }
}
