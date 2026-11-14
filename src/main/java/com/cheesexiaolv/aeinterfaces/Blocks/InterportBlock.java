package com.cheesexiaolv.aeinterfaces.Blocks;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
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
 *
 * <p>交互：右键 = 打开配置界面；潜行 + 右键 = 聊天栏打印两侧网络状态（诊断用）。
 */
public class InterportBlock extends AEBaseEntityBlock<InterportBlockEntity> {
    public InterportBlock(BlockBehaviour.Properties props) {
        super(props);
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (level.getBlockEntity(pos) instanceof InterportBlockEntity be) {
            if (!level.isClientSide()) {
                if (player.isShiftKeyDown()) {
                    player.displayClientMessage(be.describeNetwork(), false);
                } else {
                    MenuOpener.open(InterportMenu.TYPE, player, MenuLocators.forBlockEntity(be));
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
