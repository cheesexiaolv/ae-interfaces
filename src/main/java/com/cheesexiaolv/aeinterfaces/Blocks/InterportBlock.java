package com.cheesexiaolv.aeinterfaces.Blocks;

import appeng.api.orientation.IOrientationStrategy;
import appeng.api.orientation.OrientationStrategies;
import appeng.block.AEBaseEntityBlock;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * 跨网络 IO 端口。
 *
 * <p>两个连接面跟随方块朝向：**正面（facing）= 网络 A，背面 = 网络 B**。
 * 贴图暂时直接引用 AE2 原版贴图（正面用 io_port_front，其余用 io_port_side），
 * 这样玩家一眼能看出哪面接哪张网。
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
}
