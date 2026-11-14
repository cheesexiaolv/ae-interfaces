package com.cheesexiaolv.aeinterfaces.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * 端口配置界面（第三版：**标准 176×166**，与箱子/物品栏同尺寸）。
 *
 * <p>省掉 K/C 按钮行，改用滚轮调参，这样面板里只需要"9 槽 + 两行提示 + 一个方向按钮"，
 * 不再挤占玩家背包空间：
 * <ul>
 *   <li>9 个配置槽（AE2 {@code FakeSlot} + 样式 JSON 的 {@code slots.CONFIG}）</li>
 *   <li>点一下槽 = 用光标物品标记；右键槽 = 清空</li>
 *   <li>悬停槽 + <b>滚轮</b> = 调 K（源网保留下限）；<b>Shift+滚轮</b> = 调 C（缓存上限）；
 *       <b>Ctrl+滚轮</b> = 一次 ±10</li>
 *   <li>方向按钮 = A→B / B→A</li>
 * </ul>
 *
 * <p>⚠️ 所有坐标都用**真实槽位坐标**（{@code menu.slots.get(i).x/y}）推导，不硬编码，
 * 这样即使 AE2 的样式把槽位放在别处，高亮和按钮也不会错位。
 */
public class InterportScreen extends AEBaseScreen<InterportMenu> {

    private static final int CONFIG_SLOTS = InterportBlockEntity.SLOTS;

    private int selected;

    public InterportScreen(InterportMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    @Override
    protected void init() {
        super.init();

        // 方向按钮放在配置槽行下方、玩家背包上方（用真实槽位坐标推导，避免重叠）
        int rowBottom = this.configRowBottom();
        int y = Math.min(rowBottom + 26, this.imageHeight - 102);
        this.addRenderableWidget(Button.builder(Component.literal("方向 A<->B"), b -> menu.toggleDirection())
                .bounds(this.leftPos + 8, this.topPos + y, 76, 14).build());
        this.addRenderableWidget(Button.builder(Component.literal("清空选中槽"), b -> menu.clearSlot(selected))
                .bounds(this.leftPos + 88, this.topPos + y, 80, 14).build());
    }

    private int configRowTop() {
        return this.menu.slots.size() > 0 ? this.menu.slots.get(0).y : 20;
    }

    private int configRowBottom() {
        return this.configRowTop() + 18;
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        var port = this.port();

        // 选中高亮：直接用真实槽位坐标
        if (this.selected >= 0 && this.selected < CONFIG_SLOTS) {
            Slot slot = this.menu.slots.get(this.selected);
            g.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, 0x66FFD37F);
        }

        if (port != null) {
            int hovered = this.hoveredConfigSlot(mouseX, mouseY);
            int idx = hovered >= 0 ? hovered : this.selected;
            int textY = this.configRowBottom() + 5;

            String dir = port.isClientBtoA() ? "B->A" : "A->B";
            g.drawString(this.font, "方向 " + dir + " · 缓存 " + port.clientBuffered(idx),
                    8, textY, 0xFFE0E0E0, false);
            g.drawString(this.font, "K=" + port.getSlotKeep(idx) + "  C=" + port.getSlotCap(idx)
                    + "  (滚轮=K, Shift+滚轮=C)", 8, textY + 11, 0xFFFFD37F, false);
        }
    }

    /** 悬停到第几个配置槽（-1 = 没有）。 */
    private int hoveredConfigSlot(double mouseX, double mouseY) {
        int rx = (int) (mouseX - this.leftPos);
        int ry = (int) (mouseY - this.topPos);
        for (int i = 0; i < CONFIG_SLOTS && i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            if (rx >= slot.x && rx < slot.x + 18 && ry >= slot.y && ry < slot.y + 18) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int idx = this.hoveredConfigSlot(mouseX, mouseY);
        if (idx >= 0) {
            if (button == 0) {
                this.selected = idx;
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
            boolean ctrl = net.minecraft.client.gui.screens.Screen.hasControlDown();
            boolean shift = net.minecraft.client.gui.screens.Screen.hasShiftDown();
            long step = (ctrl ? 10 : 1) * (scrollY > 0 ? 1 : -1);
            this.menu.adjust(idx, shift ? 'c' : 'k', step);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private InterportBlockEntity port() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        return level.getBlockEntity(new BlockPos(this.menu.posX, this.menu.posY, this.menu.posZ))
                instanceof InterportBlockEntity port ? port : null;
    }
}
