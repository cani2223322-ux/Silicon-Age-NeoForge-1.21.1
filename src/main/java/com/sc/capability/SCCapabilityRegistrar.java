package com.sc.capability;

import com.sc.SiliconAgeMod;
import com.sc.energy.IEnergyItemSC;
import com.sc.init.SCContent0;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.item.ItemBatterySC;
import com.sc.item.ItemWrenchSC;
import java.util.function.BiPredicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SCCapabilityRegistrar {

    private SCCapabilityRegistrar() {
    }

    private static IItemHandler insertOnly(IItemHandler inner) {
        return extractFiltered(inner, (slot, stack) -> false);
    }

    private static IItemHandler extractFiltered(IItemHandler inner, BiPredicate<Integer, ItemStack> canExtract) {
        return new IItemHandler() {
            @Override public int getSlots() { return inner.getSlots(); }
            @Override public ItemStack getStackInSlot(int slot) { return inner.getStackInSlot(slot); }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return inner.insertItem(slot, stack, simulate);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (amount <= 0 || slot < 0 || slot >= inner.getSlots()) return ItemStack.EMPTY;
                ItemStack cur = inner.getStackInSlot(slot);
                if (cur.isEmpty() || !canExtract.test(slot, cur)) return ItemStack.EMPTY;
                return inner.extractItem(slot, amount, simulate);
            }
            @Override public int getSlotLimit(int slot) { return inner.getSlotLimit(slot); }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return inner.isItemValid(slot, stack); }
        };
    }

    private static boolean isBatteryFull(ItemStack stack) {
        if (!(stack.getItem() instanceof IEnergyItemSC eu)) return false;
        long max = eu.getMaxEnergy(stack);
        return max > 0L && eu.getEnergy(stack) >= max;
    }

    private static boolean isBatteryEmpty(ItemStack stack) {
        return stack.getItem() instanceof IEnergyItemSC eu && eu.getEnergy(stack) <= 0L;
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
                (be, side) -> extractFiltered(be.getFuelInventory(), (slot, stack) -> stack.is(Items.BUCKET))
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent0.CRUSHER_BE.get(),
                (be, side) -> be.getAutomationItemHandler()
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent0.TANK_BE.get(),
                (be, side) -> {
                    IFluidHandler inner = be.getTank();
                    return new IFluidHandler() {
                        @Override public int getTanks() { return inner.getTanks(); }
                        @Override public FluidStack getFluidInTank(int tank) { return inner.getFluidInTank(tank).copy(); }
                        @Override public int getTankCapacity(int tank) { return inner.getTankCapacity(tank); }
                        @Override public boolean isFluidValid(int tank, FluidStack stack) { return inner.isFluidValid(tank, stack); }
                        @Override public int fill(FluidStack resource, FluidAction action) { return inner.fill(resource, action); }
                        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return inner.drain(resource, action); }
                        @Override public FluidStack drain(int maxDrain, FluidAction action) { return inner.drain(maxDrain, action); }
                    };
                }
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
                (be, side) -> extractFiltered(be.getItemInventory(), (slot, stack) ->
                        (slot == com.sc.blockentity.BlockEntityEnergyStorageSC.SLOT_CHARGE && isBatteryFull(stack))
                        || (slot == com.sc.blockentity.BlockEntityEnergyStorageSC.SLOT_DISCHARGE && isBatteryEmpty(stack)))
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.CHARGE_PAD_BE.get(),
                (be, side) -> {
                    IItemHandler inner = be.getItemInventory();
                    return new IItemHandler() {
                        @Override public int getSlots() { return inner.getSlots(); }
                        @Override public ItemStack getStackInSlot(int slot) { return inner.getStackInSlot(slot); }
                        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                            return be.isOwnerOnly() ? stack : inner.insertItem(slot, stack, simulate);
                        }
                        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                            return ItemStack.EMPTY;
                        }
                        @Override public int getSlotLimit(int slot) { return inner.getSlotLimit(slot); }
                        @Override public boolean isItemValid(int slot, ItemStack stack) {
                            return !be.isOwnerOnly() && inner.isItemValid(slot, stack);
                        }
                    };
                }
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.WIRELESS_BE.get(),
                (be, side) -> insertOnly(be.getSlotInventory())
        );

        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SCContent2.ENERGY_CONVERTER_BE.get(),
                (be, side) -> extractFiltered(be.getChargeInventory(), (slot, stack) -> isBatteryFull(stack))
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
                Capabilities.FluidHandler.BLOCK,
                SCContent3.CREATIVE_FLUID_GENERATOR_BE.get(),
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
                (be, side) -> extractFiltered(be.getItemInventory(),
                        (slot, stack) -> slot == 0 && stack.is(Items.BUCKET))
        );

        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                SCContent4.GENERATOR_BE.get(),
                (be, side) -> be.getAutomationFluidHandler()
        );

        // Phase 5 capabilities
        event.registerBlock(
                SCCapabilities.EU_BLOCK,
                (level, pos, state, be, side) ->
                        com.sc.block.BlockReactorPartSC.findFormedTokamakQvForSide(level, pos, side),
                com.sc.init.SCContent5.TOKAMAK_COIL.get()
        );
        event.registerBlock(
                Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> {
                    var tok = com.sc.block.BlockReactorPartSC.findFormedTokamakQvForSide(level, pos, side);
                    return tok != null ? extractFiltered(tok.getItemInventory(),
                            (slot, stack) -> slot == 0 && stack.is(Items.BUCKET)) : null;
                },
                com.sc.init.SCContent5.TOKAMAK_COIL.get()
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent5.CAPSULE_PORT_BE.get(),
                (be, side) -> be.getItemHandler()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent5.SHOWER_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent5.SHOWER_BE.get(),
                (be, side) -> be.getWaterTank()
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent5.SHOWER_BE.get(),
                (be, side) -> insertOnly(be.getBatteryInventory())
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent5.FIELD_GENERATOR_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent5.FIELD_GENERATOR_BE.get(),
                (be, side) -> insertOnly(be.getBatteryInventory())
        );

        event.registerItem(
                Capabilities.FluidHandler.ITEM,
                (stack, ctx) -> new com.sc.item.ItemSingularCellSC.FluidHandler(stack),
                com.sc.init.SCContent5.SINGULAR_MATTER_CELL.get()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent5.REPLICATOR_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent5.REPLICATOR_BE.get(),
                (be, side) -> be.getAutomationItemHandler()
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent5.REPLICATOR_BE.get(),
                (be, side) -> be.getMatterTank()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent5.FARM_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent5.FARM_BE.get(),
                (be, side) -> be.getAutomationItemHandler()
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent5.FARM_BE.get(),
                (be, side) -> be.getWaterTank()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent5.QUARRY_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent5.QUARRY_BE.get(),
                (be, side) -> be.getAutomationItemHandler()
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent5.QUARRY_BE.get(),
                (be, side) -> new net.neoforged.neoforge.fluids.capability.IFluidHandler() {
                    @Override public int getTanks() { return 1 + be.getUnlockedPumpTanks(); }
                    @Override public net.neoforged.neoforge.fluids.FluidStack getFluidInTank(int t) {
                        if (t == 0) return be.getWashTank().getFluid().copy();
                        int p = t - 1;
                        return p >= 0 && p < be.getUnlockedPumpTanks()
                                ? be.getPumpTank(p).getFluid().copy()
                                : net.neoforged.neoforge.fluids.FluidStack.EMPTY;
                    }
                    @Override public int getTankCapacity(int t) {
                        if (t == 0) return be.getWashTank().getCapacity();
                        int p = t - 1;
                        return p >= 0 && p < be.getUnlockedPumpTanks() ? be.getPumpTank(p).getCapacity() : 0;
                    }
                    @Override public boolean isFluidValid(int t, net.neoforged.neoforge.fluids.FluidStack s) {
                        return t == 0 && be.getWashTank().isFluidValid(s);
                    }
                    @Override public int fill(net.neoforged.neoforge.fluids.FluidStack r, FluidAction a) {
                        return be.getWashTank().fill(r, a);
                    }
                    @Override public net.neoforged.neoforge.fluids.FluidStack drain(net.neoforged.neoforge.fluids.FluidStack r, FluidAction a) {
                        int n = be.getUnlockedPumpTanks();
                        for (int i = 0; i < n; i++) {
                            var out = be.getPumpTank(i).drain(r, a);
                            if (!out.isEmpty()) return out;
                        }
                        return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
                    }
                    @Override public net.neoforged.neoforge.fluids.FluidStack drain(int maxDrain, FluidAction a) {
                        int n = be.getUnlockedPumpTanks();
                        for (int i = 0; i < n; i++) {
                            var out = be.getPumpTank(i).drain(maxDrain, a);
                            if (!out.isEmpty()) return out;
                        }
                        return net.neoforged.neoforge.fluids.FluidStack.EMPTY;
                    }
                }
        );

        // Phase 6 industrial plant capabilities (ONLY socket accepts EU; hatches expose item/fluid)
        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent6.FACTORY_SOCKET_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent6.FACTORY_HATCH_BE.get(),
                (be, side) -> be.getItemCapability()
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent6.FACTORY_HATCH_BE.get(),
                (be, side) -> be.getFluidCapability()
        );

        // Phase 7 equipment & service station capabilities
        java.util.List<Item> phase7EuItems = new java.util.ArrayList<>();
        com.sc.init.SCContent7.ARMOR_PIECES.values().forEach(
                m -> m.values().forEach(h -> phase7EuItems.add(h.get())));
        com.sc.init.SCContent7.DRILLS.values().forEach(h -> phase7EuItems.add(h.get()));
        com.sc.init.SCContent7.SAWS.values().forEach(h -> phase7EuItems.add(h.get()));
        com.sc.init.SCContent7.BLADES.values().forEach(h -> phase7EuItems.add(h.get()));
        com.sc.init.SCContent7.GREATSWORDS.values().forEach(h -> phase7EuItems.add(h.get()));
        com.sc.init.SCContent7.SHIELDS.values().forEach(h -> phase7EuItems.add(h.get()));
        com.sc.init.SCContent7.BOWS.values().forEach(h -> phase7EuItems.add(h.get()));
        com.sc.init.SCContent7.WEAPONS.values().forEach(h -> phase7EuItems.add(h.get()));
        phase7EuItems.add(com.sc.init.SCContent7.EMP_GUN.get());
        phase7EuItems.add(com.sc.init.SCContent7.EMP_GUN_M.get());
        event.registerItem(
                SCCapabilities.EU_ITEM,
                (stack, ctx) -> stack.getItem() instanceof com.sc.energy.IEnergyItemSC eu ? eu : null,
                phase7EuItems.toArray(Item[]::new)
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent7.ARMOR_STATION_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent7.ARMOR_STATION_BE.get(),
                (be, side) -> insertOnly(be.getItemInventory())
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent7.ARMOR_STATION_BE.get(),
                (be, side) -> be.getFluidHandler()
        );

        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent7.SINGULAR_STATION_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent7.SINGULAR_STATION_BE.get(),
                (be, side) -> insertOnly(be.getItemInventory())
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent7.SINGULAR_STATION_BE.get(),
                (be, side) -> be.getFluidHandler()
        );

        // Phase 8 Ground & Space Bridge capabilities
        event.registerItem(
                SCCapabilities.EU_ITEM,
                (stack, ctx) -> stack.getItem() instanceof com.sc.energy.IEnergyItemSC eu ? eu : null,
                com.sc.init.SCContent8.BRIDGE_REMOTE.get()
        );
        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent8.BRIDGE_ENERGY_PORT_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                com.sc.init.SCContent8.BRIDGE_GAS_PORT_BE.get(),
                (be, side) -> be.getFluidCapability()
        );
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                com.sc.init.SCContent8.BRIDGE_CONTROLLER_BE.get(),
                (be, side) -> insertOnly(be.getItemInventory())
        );

        // Phase 9 Substrate & Embassy energy capabilities
        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent9.ARC_CRACK_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent9.STOLEN_SOLAR_BE.get(),
                (be, side) -> be
        );
        event.registerBlockEntity(
                SCCapabilities.EU_BLOCK,
                com.sc.init.SCContent9.RELAY_BE.get(),
                (be, side) -> be
        );
    }
}
