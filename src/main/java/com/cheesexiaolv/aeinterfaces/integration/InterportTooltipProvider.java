package com.cheesexiaolv.aeinterfaces.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.Blocks.InterportBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Jade / WTHIT 适配：悬浮显示这个端口两面的网络归属与状态。
 *
 * <p>走的不是 Jade 原生 API，而是 **AE2 自己的 IGTooltip 扩展点**：
 * AE2 用 {@code ServiceLoader.load(TooltipProvider.class)} 发现附属实现
 * （19.2.17 {@code appeng/integration/modules/igtooltip/TooltipProviders.java:LOADER}），
 * 再由它的 Jade / WTHIT 模块桥接过去。所以本类只需要实现 AE2 的接口 +
 * {@code META-INF/services/appeng.api.integrations.igtooltip.TooltipProvider} 一行清单，
 * **不依赖任何 Jade 类**（Jade 没装时这段代码根本不会被调用）。
 */
public final class InterportTooltipProvider implements TooltipProvider {

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(AeInterfaces.MODID, "interport");

    @Override
    public void registerCommon(CommonRegistration registration) {
        registration.addBlockEntityData(ID, InterportBlockEntity.class,
                (player, blockEntity, tag) -> blockEntity.writeTooltipData(tag));
    }

    @Override
    public void registerClient(ClientRegistration registration) {
        registration.addBlockEntityBody(InterportBlockEntity.class, InterportBlock.class, ID,
                (blockEntity, context, tooltip) -> {
                    CompoundTag tag = context.serverData();
                    if (tag == null || !tag.contains("sideA")) {
                        return;
                    }
                    tooltip.addLine(Component.literal("网络 A（正面 " + tag.getString("sideA") + "）："
                            + status(tag, "a")).withStyle(ChatFormatting.GRAY));
                    tooltip.addLine(Component.literal("网络 B（背面 " + tag.getString("sideB") + "）："
                            + status(tag, "b")).withStyle(ChatFormatting.GRAY));
                    if (tag.getBoolean("same")) {
                        tooltip.addLine(Component.literal("⚠ 两网被合并（异常）").withStyle(ChatFormatting.RED));
                    }
                    tooltip.addLine(Component.literal("频道消耗：A 1 / B 1").withStyle(ChatFormatting.DARK_GRAY));
                });
    }

    private static String status(CompoundTag tag, String prefix) {
        if (!tag.getBoolean(prefix + "Online")) {
            return "未联网";
        }
        String channel = tag.getBoolean(prefix + "Active") ? "已获得频道" : "无频道/未供电";
        return "在线 · " + tag.getInt(prefix + "Size") + " 个节点 · " + channel;
    }
}
