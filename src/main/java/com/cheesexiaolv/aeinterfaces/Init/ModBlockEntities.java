package com.cheesexiaolv.aeinterfaces.Init;

import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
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

    /**
     * 注意：supplier 里用两参构造（pos, state），里面的 {@code INTERPORT.get()} 只在
     * "世界里真正创建 BE" 时求值（那时注册已完成），不会在注册阶段自引用。
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InterportBlockEntity>> INTERPORT =
            BLOCK_ENTITIES.register("interport",
                    () -> BlockEntityType.Builder
                            .of(InterportBlockEntity::new, ModBlocks.INTERPORT.get())
                            .build(null));
}
