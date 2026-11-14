package com.cheesexiaolv.aeinterfaces.client;

import appeng.init.client.InitScreens;
import com.cheesexiaolv.aeinterfaces.AeInterfaces;
import com.cheesexiaolv.aeinterfaces.menu.InterportMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 客户端：把菜单接到屏幕上（样式 JSON 在 assets/ae2/screens/interport.json）。 */
@EventBusSubscriber(modid = AeInterfaces.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        InitScreens.register(event, InterportMenu.TYPE, InterportScreen::new, "/screens/interport.json");
    }
}
