package com.cheesexiaolv.aeinterfaces.init;

import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    private ModItems() {
    }

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AeInterfaces.MODID);

    public static final DeferredItem<BlockItem> INTERPORT =
            ITEMS.registerSimpleBlockItem("interport", ModBlocks.INTERPORT);

    public static final DeferredItem<BlockItem> BLACK_HOLE_INTERFACE =
            ITEMS.registerSimpleBlockItem("black_hole_interface", ModBlocks.BLACK_HOLE_INTERFACE);

    public static final DeferredItem<BlockItem> STOCK_INTERFACE =
            ITEMS.registerSimpleBlockItem("stock_interface", ModBlocks.STOCK_INTERFACE);
}
