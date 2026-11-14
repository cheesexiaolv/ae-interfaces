package com.cheesexiaolv.aeinterfaces;

import com.cheesexiaolv.aeinterfaces.BlockEntities.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.Init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.Init.ModBlocks;
import com.cheesexiaolv.aeinterfaces.Init.ModItems;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * AE Interfaces —— 在 ME 网络边界之间搬运物品的接口集合。
 *
 * <p>里程碑 1（当前）：一个方块同时挂两张网、且两张网不被合并（由 {@link InterportBlockEntity}
 * 的两个独立网格节点实现）。
 */
@Mod(AeInterfaces.MODID)
public class AeInterfaces {
    public static final String MODID = "ae_interfaces";
    public static final Logger LOGGER = LoggerFactory.getLogger("ae_interfaces");

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("ae_interfaces",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.ae_interfaces"))
                    .icon(() -> new ItemStack(ModItems.INTERPORT.get()))
                    .displayItems((params, output) -> output.accept(ModItems.INTERPORT.get()))
                    .build());

    public AeInterfaces(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        TABS.register(modEventBus);

        modEventBus.addListener(this::commonSetup);
    }

    /**
     * AE2 的 {@code AEBaseEntityBlock} 需要显式 setBlockEntity（见 AGENTS.md §2.4：
     * 漏了就是方块没有 BE / 不 tick，而且不报任何错）。
     * 放在 FMLCommonSetupEvent 是因为此时所有 registry 已经填充完，可以安全 .get()。
     */
    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> ModBlocks.INTERPORT.get().setBlockEntity(
                InterportBlockEntity.class,
                ModBlockEntities.INTERPORT.get(),
                null,
                null));
    }
}
