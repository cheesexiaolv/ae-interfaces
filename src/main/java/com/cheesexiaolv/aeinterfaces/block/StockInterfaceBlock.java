package com.cheesexiaolv.aeinterfaces.block;

import appeng.block.misc.InterfaceBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * ME 库存接口方块：继承原版 {@link InterfaceBlock}，打开原版接口界面。
 */
public class StockInterfaceBlock extends InterfaceBlock {

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("block.ae_interfaces.stock_interface.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }
}
