package com.cheesexiaolv.aeinterfaces.Blocks;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 跨网络 IO 端口。
 *
 * <p>两个连接面跟随方块朝向：**正面（朝放置者）= 网络 A，背面 = 网络 B**。
 * 贴图暂时直接引用 AE2 原版贴图（正面用 io_port_front，其余用 io_port_side），
 * 这样玩家一眼能看出哪面接哪张网。
 *
 * <p>**潜行 + 右键** = 在聊天栏打印两侧网络状态（临时诊断入口，正式 UI 做好后改由 GUI 承担）。
 */
public class InterportBlock extends AEBaseEntityBlock<InterportBlockEntity> {
    public InterportBlock(BlockBehaviour.Properties props) {
        super(props);
    }

    /** 水平四向朝向：AE2 的策略会自动加 FACING 属性并按玩家放置方向赋值。 */
    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof InterportBlockEntity be) {
            if (!level.isClientSide()) {
                player.displayClientMessage(be.describeNetwork(), false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
