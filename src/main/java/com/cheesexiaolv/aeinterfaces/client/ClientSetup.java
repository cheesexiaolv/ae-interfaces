package com.cheesexiaolv.aeinterfaces.client;

import appeng.init.client.InitScreens;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.menu.BlackHoleInterfaceMenu;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import com.cheesexiaolv.aeinterfaces.menu.StockInterfaceMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端：把全部自定义菜单接到对应 AE2 样式屏幕上（样式 JSON 位于 assets/ae2/screens/）。 */
@EventBusSubscriber(modid = AeInterfaces.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        InitScreens.register(event, InterportMenu.TYPE, InterportScreen::new, "/screens/interport.json");
        InitScreens.register(event, BlackHoleInterfaceMenu.TYPE, BlackHoleInterfaceScreen::new,
                "/screens/ae_interfaces_black_hole_interface.json");
        InitScreens.register(event, StockInterfaceMenu.TYPE, StockInterfaceScreen::new,
                "/screens/ae_interfaces_stock_interface.json");
    }
}
