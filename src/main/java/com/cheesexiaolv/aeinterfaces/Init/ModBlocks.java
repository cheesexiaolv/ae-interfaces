package com.cheesexiaolv.aeinterfaces.Init;

import appeng.block.AEBaseBlock;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.Blocks.InterportBlock;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    private ModBlocks() {
    }

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AeInterfaces.MODID);

    /**
     * 跨网络 IO 端口（方块）。
     *
     * <p>贴图暂时直接引用 AE2 原版贴图（用户 2026-11-13："方块贴图先按 ae2 原版的来"），
     * 所以用 {@link AEBaseBlock#metalProps()} 保持与原版机器一致的音效/硬度手感。
     */
    public static final DeferredBlock<InterportBlock> INTERPORT =
            BLOCKS.registerBlock("interport", InterportBlock::new, AEBaseBlock.metalProps());
}
