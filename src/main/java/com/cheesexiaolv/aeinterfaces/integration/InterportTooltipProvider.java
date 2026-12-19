package com.cheesexiaolv.aeinterfaces.integration;

import appeng.api.integrations.igtooltip.ClientRegistration;
import appeng.api.integrations.igtooltip.CommonRegistration;
import appeng.api.integrations.igtooltip.TooltipProvider;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.block.InterportBlock;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Jade / WTHIT 适配：通过 AE2 {@code IGTooltip} 扩展点精简显示端口两面状态、方向、模式与频率。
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
                    tooltip.addLine(Component.literal("网络 A（" + tag.getString("sideA") + "）："
                            + status(tag, "a")).withStyle(ChatFormatting.GRAY));
                    tooltip.addLine(Component.literal("网络 B（" + tag.getString("sideB") + "）："
                            + status(tag, "b")).withStyle(ChatFormatting.GRAY));
                    if (tag.getBoolean("same")) {
                        tooltip.addLine(Component.literal("⚠ 两网被合并（异常）").withStyle(ChatFormatting.RED));
                    }
                    String mode = tag.getString("mode");
                    long buffered = tag.getLong("buffered");
                    String freq = tag.contains("freq") ? " · " + tag.getString("freq") : "";
                    String bufPart = (buffered > 0L || "拉".equals(mode)) ? " · 缓存：" + buffered : "";
                    tooltip.addLine(Component.literal("方向：" + tag.getString("dir")
                            + " · 模式：" + mode
                            + freq
                            + bufPart)
                            .withStyle(ChatFormatting.AQUA));
                    if (tag.getBoolean("rsOff")) {
                        tooltip.addLine(Component.literal("红石信号停机").withStyle(ChatFormatting.RED));
                    }
                });
    }

    private static String status(CompoundTag tag, String prefix) {
        if (!tag.getBoolean(prefix + "Online")) {
            return "未联网";
        }
        return tag.getBoolean(prefix + "Active") ? "在线" : "无频道/未供电";
    }
}
