package com.cheesexiaolv.aeinterfaces.init;

import appeng.blockentity.misc.InterfaceBlockEntity;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.blockentity.BlackHoleInterfaceBlockEntity;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.blockentity.StockInterfaceBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    private ModBlockEntities() {
    }

    @SuppressWarnings("ConstantConditions")
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AeInterfaces.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InterportBlockEntity>> INTERPORT =
            BLOCK_ENTITIES.register("interport",
                    () -> BlockEntityType.Builder
                            .of(InterportBlockEntity::new, ModBlocks.INTERPORT.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InterfaceBlockEntity>> BLACK_HOLE_INTERFACE =
            BLOCK_ENTITIES.register("black_hole_interface",
                    () -> BlockEntityType.Builder
                            .<InterfaceBlockEntity>of(BlackHoleInterfaceBlockEntity::new, ModBlocks.BLACK_HOLE_INTERFACE.get())
                            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InterfaceBlockEntity>> STOCK_INTERFACE =
            BLOCK_ENTITIES.register("stock_interface",
                    () -> BlockEntityType.Builder
                            .<InterfaceBlockEntity>of(StockInterfaceBlockEntity::new, ModBlocks.STOCK_INTERFACE.get())
                            .build(null));
}
