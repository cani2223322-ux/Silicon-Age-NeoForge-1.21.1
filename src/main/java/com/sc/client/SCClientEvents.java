package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.client.gui.CrusherScreen;
import com.sc.client.gui.SolidFuelGeneratorScreen;
import com.sc.init.SCContent0;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class SCClientEvents {

    private SCClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(
                SCContent0.SOLID_FUEL_MENU.get(),
                SolidFuelGeneratorScreen::new
        );

        event.register(
                SCContent0.CRUSHER_MENU.get(),
                CrusherScreen::new
        );
    }
}
