package com.cheesexiaolv.aeinterfaces;

import appeng.api.AECapabilities;
import appeng.api.upgrades.Upgrades;
import appeng.blockentity.AEBaseBlockEntity;
import appeng.blockentity.misc.InterfaceBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import com.cheesexiaolv.aeinterfaces.blockentity.InterportBlockEntity;
import com.cheesexiaolv.aeinterfaces.command.InterportCommands;
import com.cheesexiaolv.aeinterfaces.init.ModBlockEntities;
import com.cheesexiaolv.aeinterfaces.init.ModBlocks;
import com.cheesexiaolv.aeinterfaces.init.ModItems;
import com.cheesexiaolv.aeinterfaces.menu.BlackHoleInterfaceMenu;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import com.cheesexiaolv.aeinterfaces.menu.StockInterfaceMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * AE Interfaces —— 面向 ME 网络边界与高吞吐自动化的接口集合。
 */
@Mod(AeInterfaces.MODID)
public class AeInterfaces {
    public static final String MODID = "ae_interfaces";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("ae_interfaces",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.ae_interfaces"))
                    .icon(() -> new ItemStack(ModItems.INTERPORT.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.INTERPORT.get());
                        output.accept(ModItems.BLACK_HOLE_INTERFACE.get());
                        output.accept(ModItems.STOCK_INTERFACE.get());
                    })
                    .build());

    public AeInterfaces(IEventBus modEventBus, ModContainer modContainer) {
        // 触发自定义 Menu 静态初始化：MenuTypeBuilder.build(id) 会自行注册进 ae2: 命名空间
        Objects.requireNonNull(InterportMenu.TYPE, "interport menu type");
        Objects.requireNonNull(BlackHoleInterfaceMenu.TYPE, "black hole interface menu type");
        Objects.requireNonNull(StockInterfaceMenu.TYPE, "stock interface menu type");

        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        TABS.register(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        InterportCommands.register(event.getDispatcher());
    }

    /**
     * AE2 只为自己的方块实体批量注册 capability；附属方块实体必须显式注册：
     * <ul>
     *   <li>{@code IN_WORLD_GRID_NODE_HOST}：让 AE2 线缆识别并连网；</li>
     *   <li>{@code GENERIC_INTERNAL_INV}：AE2 会自动为其补挂 {@code IItemHandler} / {@code IFluidHandler} 适配器；</li>
     *   <li>{@code ME_STORAGE}：让存储总线/外部 ME 访问识别接口存储。</li>
     * </ul>
     */
    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModBlockEntities.INTERPORT.get(),
                (blockEntity, context) -> blockEntity);

        registerInterfaceCapabilities(event, ModBlockEntities.BLACK_HOLE_INTERFACE.get());
        registerInterfaceCapabilities(event, ModBlockEntities.STOCK_INTERFACE.get());
    }

    private static void registerInterfaceCapabilities(RegisterCapabilitiesEvent event,
                                                      net.minecraft.world.level.block.entity.BlockEntityType<InterfaceBlockEntity> type) {
        event.registerBlockEntity(
                AECapabilities.IN_WORLD_GRID_NODE_HOST,
                type,
                (blockEntity, context) -> blockEntity);
        event.registerBlockEntity(
                AECapabilities.GENERIC_INTERNAL_INV,
                type,
                (blockEntity, context) -> blockEntity.getInterfaceLogic().getStorage());
        event.registerBlockEntity(
                AECapabilities.ME_STORAGE,
                type,
                (blockEntity, context) -> blockEntity.getInterfaceLogic().getInventory());
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModBlocks.INTERPORT.get().setBlockEntity(
                    InterportBlockEntity.class,
                    ModBlockEntities.INTERPORT.get(),
                    null,
                    null);
            ModBlocks.BLACK_HOLE_INTERFACE.get().setBlockEntity(
                    InterfaceBlockEntity.class,
                    ModBlockEntities.BLACK_HOLE_INTERFACE.get(),
                    null,
                    null);
            ModBlocks.STOCK_INTERFACE.get().setBlockEntity(
                    InterfaceBlockEntity.class,
                    ModBlockEntities.STOCK_INTERFACE.get(),
                    null,
                    null);

            // 补全 REPRESENTATIVE_ITEMS，确保网络状态界面与 getItemFromBlockEntity 正常显示图标
            AEBaseBlockEntity.registerBlockEntityItem(
                    ModBlockEntities.INTERPORT.get(), ModBlocks.INTERPORT.get().asItem());
            AEBaseBlockEntity.registerBlockEntityItem(
                    ModBlockEntities.BLACK_HOLE_INTERFACE.get(), ModBlocks.BLACK_HOLE_INTERFACE.get().asItem());
            AEBaseBlockEntity.registerBlockEntityItem(
                    ModBlockEntities.STOCK_INTERFACE.get(), ModBlocks.STOCK_INTERFACE.get().asItem());

            // 升级卡登记：跨网络 IO 端口（速度卡×3 + 红石卡×1）；两个新接口（合成卡/模糊卡，库存接口另含反相卡）
            Upgrades.add(AEItems.SPEED_CARD, ModBlocks.INTERPORT.get(), 3);
            Upgrades.add(AEItems.REDSTONE_CARD, ModBlocks.INTERPORT.get(), 1);
            String interfaceGroup = GuiText.Interface.getTranslationKey();
            Upgrades.add(AEItems.CRAFTING_CARD, ModBlocks.BLACK_HOLE_INTERFACE.get(), 1, interfaceGroup);
            Upgrades.add(AEItems.FUZZY_CARD, ModBlocks.BLACK_HOLE_INTERFACE.get(), 1, interfaceGroup);
            Upgrades.add(AEItems.CRAFTING_CARD, ModBlocks.STOCK_INTERFACE.get(), 1, interfaceGroup);
            Upgrades.add(AEItems.FUZZY_CARD, ModBlocks.STOCK_INTERFACE.get(), 1, interfaceGroup);
            Upgrades.add(AEItems.INVERTER_CARD, ModBlocks.STOCK_INTERFACE.get(), 1, interfaceGroup);
        });
    }
}
