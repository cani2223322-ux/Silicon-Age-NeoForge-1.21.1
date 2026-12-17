package com.sc.compat;

import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.init.SCContent0;
import com.sc.init.SCContent4;
import com.sc.init.SCContent6;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Optional-mod-agnostic inspector used by Jade WAILA tooltips, JEI/EMI catalyst mapping, and GameTests.
 * Contains zero references to optional mod classes so it loads safely on bare Dedicated Servers.
 */
public final class SCCompatInspector {
    private SCCompatInspector() {}

    public static Block blockForMachine(MachineType type) {
        if (type == MachineType.CRUSHER) {
            return SCContent0.CRUSHER.get();
        }
        var holder = SCContent4.EXTRA_MACHINES.get(type);
        return holder != null ? holder.get() : SCContent0.CRUSHER.get();
    }

    public static List<Block> plantControllersFor(MachineType type) {
        List<Block> out = new ArrayList<>();
        for (PlantKind kind : PlantKind.values()) {
            if (kind.allowedInteriorMachines().contains(type)) {
                var map = SCContent6.PLANT_BLOCKS.get(kind);
                if (map != null && map.containsKey(PlantPartKind.CONTROLLER)) {
                    out.add(map.get(PlantPartKind.CONTROLLER).get());
                }
            }
        }
        return out;
    }

    public static void populateServerTag(CompoundTag tag, Level level, BlockPos pos, @Nullable BlockEntity be) {
        if (be == null) return;

        IEnergyHandlerSC eu = be instanceof BlockEntityEnergyBase base
                ? base : (level != null ? level.getCapability(SCCapabilities.EU_BLOCK, pos, null) : null);
        if (eu != null) {
            tag.putLong("scEu", eu.getEnergyStored());
            tag.putLong("scMaxEu", eu.getMaxEnergyStored());
            if (eu.getTier() != null) {
                tag.putString("scTier", eu.getTier().name());
            }
            if (be instanceof BlockEntityEnergyBase base) {
                tag.putBoolean("scPowerOn", base.isPowerOn());
            }
        }

        if (be instanceof BlockEntityFactoryControllerSC plant) {
            tag.putBoolean("scPlant", true);
            tag.putBoolean("scPlantFormed", plant.isFormed());
            tag.putInt("scPlantHeight", plant.getFormedHeight());
            tag.putInt("scPlantHatches", plant.getBoundHatchCount());
            tag.putInt("scPlantSockets", plant.getBoundSocketCount());
            tag.putLong("scPlantProcessed", plant.getProcessedCount());
        }

        if (be instanceof BlockEntityConduitBundleSC bundle) {
            tag.putBoolean("scBundle", true);
            if (bundle.getCableType() != null) tag.putString("scBundleCable", bundle.getCableType().name());
            if (bundle.getPipeType() != null) tag.putString("scBundlePipe", bundle.getPipeType().name());
            tag.putBoolean("scBundleTube", bundle.hasTube());
        }

        if (be instanceof BridgeControllerBlockEntity bridge) {
            tag.putBoolean("scBridge", true);
            tag.putBoolean("scBridgeOpen", bridge.isVortexOpen());
        }

        if (be instanceof SettlementCoreBlockEntity) {
            tag.putBoolean("scSettlementCore", true);
        }
    }

    public static List<Component> buildTooltipLines(CompoundTag data) {
        List<Component> lines = new ArrayList<>();
        if (data.contains("scEu")) {
            String tier = data.contains("scTier") ? " [" + data.getString("scTier") + "]" : "";
            String state = data.contains("scPowerOn") ? (data.getBoolean("scPowerOn") ? " ON" : " OFF") : "";
            lines.add(Component.literal("EU: " + data.getLong("scEu") + " / " + data.getLong("scMaxEu") + tier + state)
                    .withStyle(ChatFormatting.AQUA));
        }
        if (data.getBoolean("scPlant")) {
            boolean formed = data.getBoolean("scPlantFormed");
            lines.add(Component.literal(formed
                            ? "Plant: Formed (H=" + data.getInt("scPlantHeight")
                            + ", Hatches=" + data.getInt("scPlantHatches")
                            + ", Sockets=" + data.getInt("scPlantSockets")
                            + ", Done=" + data.getLong("scPlantProcessed") + ")"
                            : "Plant: Incomplete Structure")
                    .withStyle(formed ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        }
        if (data.getBoolean("scBundle")) {
            List<String> ch = new ArrayList<>(3);
            if (data.contains("scBundleCable")) ch.add("EU(" + data.getString("scBundleCable") + ")");
            if (data.contains("scBundlePipe")) ch.add("Fluid(" + data.getString("scBundlePipe") + ")");
            if (data.getBoolean("scBundleTube")) ch.add("Item(Pneumatic)");
            lines.add(Component.literal("Conduit: " + (ch.isEmpty() ? "Empty" : String.join(" + ", ch)))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (data.getBoolean("scBridge")) {
            boolean open = data.getBoolean("scBridgeOpen");
            lines.add(Component.literal("Bridge Vortex: " + (open ? "ACTIVE" : "STANDBY"))
                    .withStyle(open ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        }
        if (data.getBoolean("scSettlementCore")) {
            lines.add(Component.literal("Dome Protection: 24x16x24 Active").withStyle(ChatFormatting.DARK_AQUA));
        }
        return lines;
    }
}
