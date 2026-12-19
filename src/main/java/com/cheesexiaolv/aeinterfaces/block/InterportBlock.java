package com.cheesexiaolv.aeinterfaces.block;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 跨网络 IO 端口。
 *
 * <p>默认正面（朝放置者）= 网络 A（赛特斯蓝接口）、背面 = 网络 B（福鲁伊克斯紫接口）；
 * 可在界面中的 6 面配置窗里自定义任意两面，并同步 {@link #SIDE_A} / {@link #SIDE_B} 方块状态供渲染器切换贴图。
 * <p>交互：右键 = 打开配置界面；潜行 + 右键 = 聊天栏打印两侧网络状态（诊断用）。
 */
public class InterportBlock extends AEBaseEntityBlock<InterportBlockEntity> {

    public static final DirectionProperty SIDE_A = DirectionProperty.create("side_a");
    public static final DirectionProperty SIDE_B = DirectionProperty.create("side_b");

    public InterportBlock(BlockBehaviour.Properties props) {
        super(props);
        this.registerDefaultState(this.defaultBlockState()
                .setValue(SIDE_A, Direction.NORTH)
                .setValue(SIDE_B, Direction.SOUTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIDE_A, SIDE_B);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state != null && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return state.setValue(SIDE_A, facing).setValue(SIDE_B, facing.getOpposite());
        }
        return state;
    }

    @Override
    public IOrientationStrategy getOrientationStrategy() {
        return OrientationStrategies.horizontalFacing();
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                   BlockPos neighborPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, isMoving);
        InterportBlockEntity be = this.getBlockEntity(level, pos);
        if (be != null) {
            be.updateRedstoneState();
        }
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
