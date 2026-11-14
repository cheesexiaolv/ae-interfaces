package com.cheesexiaolv.aeinterfaces.Blocks;

import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import appeng.block.AEBaseEntityBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * 跨网络 IO 端口。
 *
 * <p>里程碑 1 只做"两个面各接一张网、两网不合并"。南北固定（不随机朝向），
 * 后续再加速两个连接面可切换（见 docs/spec.md §1.1）。
 */
public class InterportBlock extends AEBaseEntityBlock<InterportBlockEntity> {
    public InterportBlock(BlockBehaviour.Properties props) {
        super(props);
    }
}
