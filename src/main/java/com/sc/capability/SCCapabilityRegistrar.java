package com.sc.capability;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent0;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.item.ItemBatterySC;
import com.sc.item.ItemWrenchSC;
import net.minecraft.world.item.Item;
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

        event.registerItem(
                SCCapabilities.EU_ITEM,
                (stack, ctx) -> stack.getItem() instanceof ItemBatterySC b
                        ? b : null,
                SCContent2.BATTERIES.values().stream()
                        .map(h -> (Item) h.get())
                        .toArray(Item[]::new)
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent2.ENERGY_STORAGE_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent2.CHARGE_PAD_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent2.TRANSFORMER_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent2.ENERGY_BANK_PORT_BE.get(),
                (be, side) -> side == null || be.canConnectEnergy(side)
                        ? be : null
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent2.WIRELESS_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent2.ENERGY_CONVERTER_BE.get(),
                (be, side) -> side == null || be.canConnectEnergy(side)
                        ? be : null
        );

        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                SCContent2.ENERGY_CONVERTER_BE.get(),
                (be, side) -> be.getFeCapability(side)
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.ENERGY_STORAGE_BE.get(),
                (be, side) -> be.getItemInventory()
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.CHARGE_PAD_BE.get(),
                (be, side) -> be.getItemInventory()
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.WIRELESS_BE.get(),
                (be, side) -> be.getSlotInventory()
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.ENERGY_CONVERTER_BE.get(),
                (be, side) -> be.getChargeInventory()
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent3.PIPE_BE.get(),
                (be, side) -> be.getFluidCapability(side)
        );

        event.registerBlockEntity(
                SCCapabilities.CABLE_BLOCK,
                SCContent3.CONDUIT_BUNDLE_BE.get(),
                (be, side) -> be.getCableCapability(side)
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent3.CONDUIT_BUNDLE_BE.get(),
                (be, side) -> be.getFluidCapability(side)
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent3.WATER_INTAKE_BE.get(),
                (be, side) -> be.getFluidHandler()
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent3.DISPOSAL_TANK_BE.get(),
                (be, side) -> be.getFluidHandler()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent4.MACHINE_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent4.MACHINE_BE.get(),
                (be, side) -> be.getAutomationItemHandler()
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent4.MACHINE_BE.get(),
                (be, side) -> be.getAutomationFluidHandler()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                SCContent4.GENERATOR_BE.get(),
                (be, side) -> be
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent4.GENERATOR_BE.get(),
                (be, side) -> be.getItemInventory()
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent4.GENERATOR_BE.get(),
                (be, side) -> be.getAutomationFluidHandler()
        );
    }
}
