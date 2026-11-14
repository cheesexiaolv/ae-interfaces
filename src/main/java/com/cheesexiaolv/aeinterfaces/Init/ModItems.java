package com.cheesexiaolv.aeinterfaces.Init;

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
}
