package com.sc.capability;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent0;
import com.sc.item.ItemWrenchSC;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SCCapabilityRegistrar {

    private SCCapabilityRegistrar() {
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                SCCapabilities.CABLE_BLOCK,
                SCContent0.CABLE_BE.get(),
                (be, side) -> side == null || be.canCableConnect(side)
                        ? be : null
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent0.SOLID_FUEL_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent0.CRUSHER_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent0.SOLID_FUEL_BE.get(),
                (be, side) -> be.getFuelInventory()
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent0.CRUSHER_BE.get(),
                (be, side) -> be.getAutomationItemHandler()
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent0.TANK_BE.get(),
                (be, side) -> be.getTank()
        );

        event.registerItem(
                SCCapabilities.EU_ITEM,
                (stack, ctx) -> stack.getItem() instanceof ItemWrenchSC w
                        ? w : null,
                SCContent0.WRENCH_ELECTRIC.get(),
                SCContent0.WRENCH_QUANTUM.get()
        );
    }
}
