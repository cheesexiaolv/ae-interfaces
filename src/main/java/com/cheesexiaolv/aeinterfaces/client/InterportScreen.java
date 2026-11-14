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

/**
 * 端口配置界面（第二版：标准 AE2 176×166 布局）。
 *
 * <p>9 个配置槽是真实的 {@code FakeSlot}（位置由 {@code assets/ae2/screens/interport.json} 的
 * {@code slots.CONFIG} 决定，背景图凹槽与之一致）；玩家背包由 {@code common/player_inventory.json}
 * 的 bottom 语义定位。
 *
 * <p>界面只负责：槽位选中高亮（K/C 作用于哪个槽）+ K/C/方向 的按钮 + 数值文本。
 */
public class InterportScreen extends AEBaseScreen<InterportMenu> {

    /** 与 style JSON 的 slots.CONFIG 保持一致。 */
    private static final int SLOT_X = 8;
    private static final int SLOT_Y = 20;
    private static final int SLOT_STEP = 18;

    private int selected;

    public InterportScreen(InterportMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    @Override
    protected void init() {
        super.init();

        // K 行（源网保留下限）
        addAdjustButton("K -10", 'k', -10, 40, 36, 26);
        addAdjustButton("K -1", 'k', -1, 68, 36, 22);
        addAdjustButton("K +1", 'k', 1, 92, 36, 22);
        addAdjustButton("K +10", 'k', 10, 116, 36, 26);

        // C 行（端口缓存上限）
        addAdjustButton("C -10", 'c', -10, 40, 54, 26);
        addAdjustButton("C -1", 'c', -1, 68, 54, 22);
        addAdjustButton("C +1", 'c', 1, 92, 54, 22);
        addAdjustButton("C +10", 'c', 10, 116, 54, 26);

        this.addRenderableWidget(Button.builder(Component.literal("方向 A<->B"), b -> menu.toggleDirection())
                .bounds(this.leftPos + 8, this.topPos + 72, 76, 12).build());
        this.addRenderableWidget(Button.builder(Component.literal("清空选中槽"), b -> menu.clearSlot(selected))
                .bounds(this.leftPos + 88, this.topPos + 72, 80, 12).build());
    }

    private void addAdjustButton(String label, char field, long delta, int x, int y, int width) {
        this.addRenderableWidget(Button.builder(Component.literal(label), b -> menu.adjust(selected, field, delta))
                .bounds(this.leftPos + x, this.topPos + y, width, 14).build());
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        // 选中高亮（物品本身由 FakeSlot 渲染）
        g.fill(SLOT_X + this.selected * SLOT_STEP - 1, SLOT_Y - 1,
                SLOT_X + this.selected * SLOT_STEP + 17, SLOT_Y + 17, 0x66FFD37F);

        var port = this.port();
        if (port != null) {
            g.drawString(this.font, "K=" + port.getSlotKeep(this.selected), 8, 40, 0xFFFFFFFF, false);
            g.drawString(this.font, "C=" + port.getSlotCap(this.selected), 8, 58, 0xFFFFFFFF, false);
            String dir = port.isClientBtoA() ? "B->A" : "A->B";
            g.drawString(this.font, "方向 " + dir + "  缓存 " + port.clientBuffered(this.selected),
                    8, 88, 0xFFB0B0B0, false);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int rx = (int) (mouseX - this.leftPos);
        int ry = (int) (mouseY - this.topPos);
        if (ry >= SLOT_Y && ry <= SLOT_Y + 17 && rx >= SLOT_X) {
            int col = (rx - SLOT_X) / SLOT_STEP;
            if (col >= 0 && col < InterportBlockEntity.SLOTS) {
                this.selected = col;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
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
