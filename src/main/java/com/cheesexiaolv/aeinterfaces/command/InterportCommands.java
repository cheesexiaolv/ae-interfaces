package com.cheesexiaolv.aeinterfaces.command;

import appeng.api.stacks.AEItemKey;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 临时配置入口（UI 做好之前的替代品）。
 *
 * <p>{@code /aei status} —— 看你 8 格内准星所指的端口；
 * {@code /aei set <槽>} —— 用主手物品标记该槽；
 * {@code /aei keep <槽> <n>} / {@code /aei cap <槽> <n>} —— 源网保留下限 / 缓存上限；
 * {@code /aei clear <槽>} · {@code /aei dir a2b|b2a}。
 *
 * <p>全部要求 OP 2 级，避免误触。
 */
public final class InterportCommands {
    private InterportCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("aei")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("status").executes(ctx -> {
                    InterportBlockEntity be = lookAt(ctx);
                    if (be == null) {
                        return 0;
                    }
                    ctx.getSource().sendSuccess(be::describeNetwork, false);
                    for (int i = 0; i < InterportBlockEntity.SLOTS; i++) {
                        final int slot = i;
                        ctx.getSource().sendSuccess(() -> be.describeSlot(slot), false);
                    }
                    return 1;
                }))
                .then(Commands.literal("set")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, InterportBlockEntity.SLOTS - 1))
                                .executes(ctx -> {
                                    InterportBlockEntity be = lookAt(ctx);
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    if (be == null) {
                                        return 0;
                                    }
                                    ItemStack held = player.getMainHandItem();
                                    if (held.isEmpty()) {
                                        ctx.getSource().sendFailure(Component.literal("主手要拿一个物品"));
                                        return 0;
                                    }
                                    int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                    be.setSlotItem(slot, AEItemKey.of(held));
                                    if (be.getSlotCap(slot) <= 0) {
                                        be.setSlotCap(slot, 64);
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal("槽 " + slot + " = "
                                            + held.getHoverName().getString() + "（C=" + be.getSlotCap(slot) + "）"), false);
                                    return 1;
                                })))
                .then(Commands.literal("keep")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, InterportBlockEntity.SLOTS - 1))
                                .then(Commands.argument("value", LongArgumentType.longArg(0))
                                        .executes(ctx -> {
                                            InterportBlockEntity be = lookAt(ctx);
                                            if (be == null) {
                                                return 0;
                                            }
                                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                            long value = LongArgumentType.getLong(ctx, "value");
                                            be.setSlotKeep(slot, value);
                                            ctx.getSource().sendSuccess(() -> Component.literal("槽 " + slot + " K=" + value), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("cap")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, InterportBlockEntity.SLOTS - 1))
                                .then(Commands.argument("value", LongArgumentType.longArg(0))
                                        .executes(ctx -> {
                                            InterportBlockEntity be = lookAt(ctx);
                                            if (be == null) {
                                                return 0;
                                            }
                                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                            long value = LongArgumentType.getLong(ctx, "value");
                                            be.setSlotCap(slot, value);
                                            ctx.getSource().sendSuccess(() -> Component.literal("槽 " + slot + " C=" + value), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("clear")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(0, InterportBlockEntity.SLOTS - 1))
                                .executes(ctx -> {
                                    InterportBlockEntity be = lookAt(ctx);
                                    if (be == null) {
                                        return 0;
                                    }
                                    int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                    be.clearSlot(slot);
                                    ctx.getSource().sendSuccess(() -> Component.literal("槽 " + slot + " 已清空"), false);
                                    return 1;
                                })))
                .then(Commands.literal("dir")
                        .then(Commands.literal("a2b").executes(ctx -> setDirection(ctx, InterportBlockEntity.TransferDirection.A_TO_B)))
                        .then(Commands.literal("b2a").executes(ctx -> setDirection(ctx, InterportBlockEntity.TransferDirection.B_TO_A)))));
    }

    private static int setDirection(CommandContext<CommandSourceStack> ctx,
            InterportBlockEntity.TransferDirection direction) {
        InterportBlockEntity be = lookAt(ctx);
        if (be == null) {
            return 0;
        }
        be.setDirection(direction);
        ctx.getSource().sendSuccess(() -> Component.literal("方向 = "
                + (direction == InterportBlockEntity.TransferDirection.A_TO_B ? "A->B" : "B->A")), false);
        return 1;
    }

    /** 准星所指 8 格内的方块实体；找不到就提示并返回 null。 */
    private static InterportBlockEntity lookAt(CommandContext<CommandSourceStack> ctx) {
        try {
            Player player = ctx.getSource().getPlayerOrException();
            HitResult hit = player.pick(8.0, 0.0F, false);
            if (hit instanceof BlockHitResult blockHit) {
                if (player.level().getBlockEntity(blockHit.getBlockPos()) instanceof InterportBlockEntity be) {
                    return be;
                }
            }
            ctx.getSource().sendFailure(Component.literal("准星没有指向一个跨网络 IO 端口（8 格内）"));
            return null;
        } catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal("需要由玩家执行"));
            return null;
        }
    }
}
