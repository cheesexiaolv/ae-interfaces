package com.cheesexiaolv.aeinterfaces.command;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 跨网络 IO 端口调试命令 {@code /aei ...}（要求 OP 2 级）：
 * status / set / keep / cap / clear / dir a2b|b2a / mode push|pull / side a|b &lt;dir&gt; / side reset。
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
                                .executes(ctx -> setSlot(ctx, false))
                                .then(Commands.literal("contained")
                                        .executes(ctx -> setSlot(ctx, true)))))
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
                        .then(Commands.literal("b2a").executes(ctx -> setDirection(ctx, InterportBlockEntity.TransferDirection.B_TO_A))))
                .then(Commands.literal("mode")
                        .then(Commands.literal("push").executes(ctx -> setMode(ctx, InterportBlockEntity.TransferMode.PUSH)))
                        .then(Commands.literal("pull").executes(ctx -> setMode(ctx, InterportBlockEntity.TransferMode.PULL))))
                .then(Commands.literal("freq")
                        .then(Commands.literal("low").executes(ctx -> setFreq(ctx, InterportBlockEntity.FrequencyMode.LOW)))
                        .then(Commands.literal("high").executes(ctx -> setFreq(ctx, InterportBlockEntity.FrequencyMode.HIGH))))
                .then(Commands.literal("side")
                        .then(Commands.literal("reset").executes(ctx -> {
                            InterportBlockEntity be = lookAt(ctx);
                            if (be == null) {
                                return 0;
                            }
                            be.resetSides();
                            ctx.getSource().sendSuccess(() -> Component.literal("连接面已复位：A="
                                    + be.getSideA().getName() + " B=" + be.getSideB().getName()), false);
                            return 1;
                        }))
                        .then(Commands.literal("a")
                                .then(Commands.argument("dir", StringArgumentType.word())
                                        .executes(ctx -> setSide(ctx, true))))
                        .then(Commands.literal("b")
                                .then(Commands.argument("dir", StringArgumentType.word())
                                        .executes(ctx -> setSide(ctx, false))))));
    }

    private static int setSlot(CommandContext<CommandSourceStack> ctx, boolean contained)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        InterportBlockEntity be = lookAt(ctx);
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (be == null) {
            return 0;
        }
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("主手要拿一个物品或流体/化学品容器"));
            return 0;
        }
        AEKey key;
        if (contained) {
            GenericStack stack = ContainerItemStrategies.getContainedStack(held);
            if (stack == null) {
                ctx.getSource().sendFailure(Component.literal("该物品不包含受支持的流体/化学品"));
                return 0;
            }
            key = stack.what();
        } else {
            key = AEItemKey.of(held);
        }
        int slot = IntegerArgumentType.getInteger(ctx, "slot");
        be.setSlotItem(slot, key);
        if (be.getSlotCap(slot) <= 0L) {
            be.setSlotCap(slot, InterportBlockEntity.defaultCapFor(key));
        }
        ctx.getSource().sendSuccess(() -> Component.literal("槽 " + slot + " = "
                + key.getDisplayName().getString() + "（C=" + be.getSlotCap(slot) + "）"), false);
        return 1;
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

    private static int setMode(CommandContext<CommandSourceStack> ctx,
                               InterportBlockEntity.TransferMode mode) {
        InterportBlockEntity be = lookAt(ctx);
        if (be == null) {
            return 0;
        }
        be.setTransferMode(mode);
        ctx.getSource().sendSuccess(() -> Component.literal("模式 = "
                + (mode == InterportBlockEntity.TransferMode.PULL ? "拉(PULL)" : "推(PUSH)")), false);
        return 1;
    }

    private static int setFreq(CommandContext<CommandSourceStack> ctx,
                               InterportBlockEntity.FrequencyMode freq) {
        InterportBlockEntity be = lookAt(ctx);
        if (be == null) {
            return 0;
        }
        be.setFrequencyMode(freq);
        ctx.getSource().sendSuccess(() -> Component.literal("频率 = "
                + (freq == InterportBlockEntity.FrequencyMode.HIGH ? "高频(HIGH)" : "低频(LOW)")), false);
        return 1;
    }

    private static int setSide(CommandContext<CommandSourceStack> ctx, boolean isA) {
        InterportBlockEntity be = lookAt(ctx);
        if (be == null) {
            return 0;
        }
        String raw = StringArgumentType.getString(ctx, "dir");
        Direction dir = Direction.byName(raw);
        if (dir == null) {
            ctx.getSource().sendFailure(Component.literal("无效方向：" + raw + "（可用 north/south/east/west/up/down）"));
            return 0;
        }
        if (isA) {
            be.setSideA(dir);
        } else {
            be.setSideB(dir);
        }
        ctx.getSource().sendSuccess(() -> Component.literal("连接面：A=" + be.getSideA().getName()
                + " B=" + be.getSideB().getName()), false);
        return 1;
    }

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
