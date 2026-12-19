package com.cheesexiaolv.aeinterfaces.init;

import appeng.block.AEBaseBlock;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.block.BlackHoleInterfaceBlock;
import com.cheesexiaolv.aeinterfaces.block.InterportBlock;
import com.cheesexiaolv.aeinterfaces.block.StockInterfaceBlock;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    private ModBlocks() {
    }

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AeInterfaces.MODID);

    /** 跨网络 IO 端口（正面 = 网络 A，背面 = 网络 B）。 */
    public static final DeferredBlock<InterportBlock> INTERPORT =
            BLOCKS.registerBlock("interport", InterportBlock::new, AEBaseBlock.metalProps());

    /** ME 黑洞接口（每槽容量 2,147,483,647，自动化可完整识别）。 */
    public static final DeferredBlock<BlackHoleInterfaceBlock> BLACK_HOLE_INTERFACE =
            BLOCKS.registerBlock("black_hole_interface", props -> new BlackHoleInterfaceBlock(), AEBaseBlock.metalProps());

    /** ME 库存接口（不抽离物品，直接暴露网络实时库存）。 */
    public static final DeferredBlock<StockInterfaceBlock> STOCK_INTERFACE =
            BLOCKS.registerBlock("stock_interface", props -> new StockInterfaceBlock(), AEBaseBlock.metalProps());
}
