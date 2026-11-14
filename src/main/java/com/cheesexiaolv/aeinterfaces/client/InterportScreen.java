package com.cheesexiaolv.aeinterfaces.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 端口配置界面（第一版）。
 *
 * <p>布局（相对容器原点，背景图 176×190）：
 * <ul>
 *   <li>y=18：9 个配置槽（背景图已画好凹槽；左键=用持物标记，右键=清空）</li>
 *   <li>y=38 / y=56：选中槽的 K（源网保留下限）/ C（缓存上限），各 4 个按钮 -10 -1 +1 +10</li>
 *   <li>y=74：方向切换 + 清空选中槽</li>
 *   <li>y=88：状态两行（方向 / 缓存量）</li>
 *   <li>y=108 起：玩家背包（样式 JSON 的 player_inventory）</li>
 * </ul>
 */
public class InterportScreen extends AEBaseScreen<InterportMenu> {

    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 18;
    private static final int SLOT_STEP = 18;

    private int selected;

    public InterportScreen(InterportMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    @Override
    protected void init() {
        super.init();

        // K 行
        addAdjustButton(0, "K", 'k', -10, 44, 38);
        addAdjustButton(1, "", 'k', -1, 66, 38);
        addAdjustButton(2, "", 'k', 1, 88, 38);
        addAdjustButton(3, "", 'k', 10, 110, 38);

        // C 行
        addAdjustButton(4, "C", 'c', -10, 44, 56);
        addAdjustButton(5, "", 'c', -1, 66, 56);
        addAdjustButton(6, "", 'c', 1, 88, 56);
        addAdjustButton(7, "", 'c', 10, 110, 56);

        this.addRenderableWidget(Button.builder(Component.literal("方向 A<->B"), b -> menu.toggleDirection())
                .bounds(this.leftPos + 8, this.topPos + 74, 78, 14).build());
        this.addRenderableWidget(Button.builder(Component.literal("清空选中槽"), b -> menu.clearSlot(selected))
                .bounds(this.leftPos + 90, this.topPos + 74, 78, 14).build());
    }

    private void addAdjustButton(int id, String label, char field, long delta, int x, int y) {
        String text = label.isEmpty() ? (delta > 0 ? "+" + delta : Long.toString(delta)) : label + " " + delta;
        this.addRenderableWidget(Button.builder(Component.literal(text), b -> menu.adjust(selected, field, delta))
                .bounds(this.leftPos + x, this.topPos + y, 20, 14).build());
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        var port = this.port();
        for (int i = 0; i < 9; i++) {
            int x = SLOT_X + i * SLOT_STEP;
            int y = SLOT_Y;

            if (i == this.selected) {
                g.fill(x - 1, y - 1, x + 17, y + 17, 0x66FFD37F);
            }

            if (port != null) {
                ItemStack stack = port.clientStack(i);
                if (!stack.isEmpty()) {
                    g.renderItem(stack, x, y);
                }
            }
        }

        String dir = port != null && port.isClientBtoA() ? "B -> A" : "A -> B";
        g.drawString(this.font, "方向: " + dir, 8, 90, 0xAAAAAAAA, false);
        if (port != null) {
            g.drawString(this.font, "K = " + port.getSlotKeep(this.selected), 8, 40, 0xFFFFFFFF, false);
            g.drawString(this.font, "C = " + port.getSlotCap(this.selected), 8, 58, 0xFFFFFFFF, false);
            g.drawString(this.font, "缓存 = " + port.clientBuffered(this.selected), 90, 90, 0xAAAAAAAA, false);
        }
    }

    private com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity port() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        return level.getBlockEntity(new net.minecraft.core.BlockPos(
                this.menu.posX, this.menu.posY, this.menu.posZ)) instanceof com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity p
                        ? p
                        : null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int rx = (int) (mouseX - this.leftPos);
        int ry = (int) (mouseY - this.topPos);

        if (ry >= SLOT_Y && ry <= SLOT_Y + 17) {
            int col = (rx - SLOT_X) / SLOT_STEP;
            if (rx >= SLOT_X && col >= 0 && col < 9) {
                if (button == 0) {
                    this.selected = col;
                    this.menu.selectSlot(col);
                } else if (button == 1) {
                    this.menu.clearSlot(col);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
