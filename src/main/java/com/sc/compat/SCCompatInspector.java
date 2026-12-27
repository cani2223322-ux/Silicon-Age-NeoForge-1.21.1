package com.sc.compat;

import com.sc.blockentity.BlockEntityCableSC;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.BlockEntityItemTubeSC;
import com.sc.blockentity.BlockEntityPipeSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.capability.SCCapabilities;
import com.sc.energy.CableType;
import com.sc.energy.GeneratorType;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.init.SCContent0;
import com.sc.init.SCContent4;
import com.sc.init.SCContent6;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.PipeType;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Общий инспектор телеметрии и соответствий машин.
 * Не зависит от классов опциональных модов.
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

    public static Block blockForGenerator(GeneratorType type) {
        if (type == GeneratorType.SOLID_FUEL) {
            return SCContent0.SOLID_FUEL_GENERATOR.get();
        }
        var holder = SCContent4.EXTRA_GENERATORS.get(type);
        return holder != null ? holder.get() : SCContent0.SOLID_FUEL_GENERATOR.get();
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

    public static void populateServerTag(
            CompoundTag tag,
            Level level,
            BlockPos pos,
            @Nullable BlockEntity be
    ) {
        populateServerTag(tag, level, pos, be, null);
    }

    public static void populateServerTag(
            CompoundTag tag,
            Level level,
            BlockPos pos,
            @Nullable BlockEntity be,
            @Nullable Direction hitSide
    ) {
        if (be == null) {
            return;
        }

        IEnergyHandlerSC eu = be instanceof BlockEntityEnergyBase base
                ? base
                : (level != null
                        ? level.getCapability(SCCapabilities.EU_BLOCK, pos, null)
                        : null);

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

            CableType cable = bundle.getCableType();
            PipeType pipe = bundle.getPipeType();

            if (cable != null) {
                tag.putString("scBundleCable", cable.name());

                boolean liveBare = !cable.insulated
                        && level instanceof ServerLevel serverLevel
                        && bundle.hasLiveBareCable(serverLevel);

                putCableData(tag, cable, liveBare);

                if (hitSide != null) {
                    putBundleSideData(tag, bundle, ConduitKind.CABLE, hitSide);
                }
            }

            if (pipe != null) {
                tag.putString("scBundlePipe", pipe.name());
                IFluidHandler pipeHandler = bundle.getFluidCapability(null);
                int pipeCap = (pipeHandler != null && pipeHandler.getTanks() > 0)
                        ? pipeHandler.getTankCapacity(0)
                        : pipe.throughput();
                putPipeData(tag, pipe, bundle.getPipeFluid(), pipeCap);

                if (hitSide != null) {
                    putBundleSideData(tag, bundle, ConduitKind.PIPE, hitSide);
                }
            }

            tag.putBoolean("scBundleTube", bundle.hasTube());

            if (bundle.hasTube()) {
                int speed = hitSide != null
                        ? bundle.getSpeedUpgradeCount(hitSide)
                        : 0;

                putTubeData(tag, speed);

                if (hitSide != null) {
                    putBundleSideData(tag, bundle, ConduitKind.TUBE, hitSide);
                }
            }
        } else if (be instanceof BlockEntityCableSC cable) {
            // Одиночный кабель не предоставляет метода проверки напряжения.
            putCableData(tag, cable.getCableType(), false);

            if (hitSide != null) {
                ConduitMode mode = cable.isSideBlocked(hitSide)
                        ? ConduitMode.OFF
                        : ConduitMode.NORMAL;

                putSideData(tag, ConduitKind.CABLE, hitSide, mode);
            }
        } else if (be instanceof BlockEntityPipeSC pipe) {
            PipeType type = pipe.getPipeType();
            IFluidHandler handler = pipe.getFluidCapability(null);

            FluidStack fluid = FluidStack.EMPTY;
            int capacity = type.throughput();

            if (handler != null && handler.getTanks() > 0) {
                fluid = handler.getFluidInTank(0);
                capacity = handler.getTankCapacity(0);
            }

            putPipeData(tag, type, fluid, capacity);

            if (hitSide != null) {
                putSideData(
                        tag,
                        ConduitKind.PIPE,
                        hitSide,
                        pipe.getPipeMode(hitSide)
                );
            }
        } else if (be instanceof BlockEntityItemTubeSC tube) {
            putTubeData(tag, 0);

            if (hitSide != null) {
                putSideData(
                        tag,
                        ConduitKind.TUBE,
                        hitSide,
                        tube.getTubeMode(hitSide)
                );
            }
        }

        if (be instanceof BridgeControllerBlockEntity bridge) {
            tag.putBoolean("scBridge", true);
            tag.putBoolean("scBridgeOpen", bridge.isVortexOpen());
        }

        if (be instanceof SettlementCoreBlockEntity) {
            tag.putBoolean("scSettlementCore", true);
        }
    }

    private static void putCableData(
            CompoundTag tag,
            CableType type,
            boolean liveBare
    ) {
        tag.putBoolean("scCable", true);
        tag.putString("scCableTier", type.tier.name());
        tag.putLong("scCableVoltage", type.tier.getVoltage());
        tag.putLong("scCableThroughput", type.maxThroughput());
        tag.putInt("scCableAmps", type.maxAmps);
        tag.putInt("scCableLoss", type.lossPerBlock);
        tag.putBoolean("scCableInsulated", type.insulated);
        tag.putBoolean("scCableLiveBare", liveBare);
    }

    private static void putPipeData(
            CompoundTag tag,
            PipeType type,
            @Nullable FluidStack fluid,
            int capacity
    ) {
        tag.putBoolean("scPipe", true);
        tag.putString("scPipeType", type.name());
        tag.putInt("scPipeThroughput", type.throughput());
        tag.putBoolean("scPipeResistant", type.isChemicallyResistant());

        if (fluid != null && !fluid.isEmpty()) {
            tag.putString(
                    "scPipeFluidDescription",
                    fluid.getFluidType().getDescriptionId()
            );
            tag.putInt("scPipeFluidAmount", fluid.getAmount());
            tag.putInt("scPipeFluidCapacity", capacity);
        }
    }

    private static void putTubeData(CompoundTag tag, int speed) {
        tag.putBoolean("scTube", true);
        tag.putInt("scTubeSpeed", Math.max(0, speed));
    }

    private static void putSideData(
            CompoundTag tag,
            ConduitKind kind,
            Direction side,
            ConduitMode mode
    ) {
        tag.putString("scHitSide", side.name());
        tag.putString("scMode_" + kind.name(), mode.name());
    }

    private static void putBundleSideData(
            CompoundTag tag,
            BlockEntityConduitBundleSC bundle,
            ConduitKind kind,
            Direction side
    ) {
        putSideData(tag, kind, side, bundle.getMode(kind, side));

        if (kind == ConduitKind.CABLE) {
            return;
        }

        tag.putInt(
                "scFilterCount_" + kind.name(),
                Math.max(0, bundle.getFilterCount(kind, side))
        );
        tag.putBoolean(
                "scBlacklist_" + kind.name(),
                bundle.isBlacklist(kind, side)
        );
    }

    public static List<Component> buildTooltipLines(CompoundTag data) {
        List<Component> lines = new ArrayList<>();

        if (data.contains("scEu")) {
            String tier = data.contains("scTier")
                    ? " [" + data.getString("scTier") + "]"
                    : "";

            String state = data.contains("scPowerOn")
                    ? (data.getBoolean("scPowerOn") ? " ВКЛ" : " ВЫКЛ")
                    : "";

            lines.add(Component.literal(
                    "EU: " + data.getLong("scEu")
                            + " / " + data.getLong("scMaxEu")
                            + tier + state
            ).withStyle(ChatFormatting.AQUA));
        }

        if (data.getBoolean("scPlant")) {
            boolean formed = data.getBoolean("scPlantFormed");

            lines.add(Component.literal(formed
                    ? "Завод: собран (высота: " + data.getInt("scPlantHeight")
                            + ", люков: " + data.getInt("scPlantHatches")
                            + ", розеток: " + data.getInt("scPlantSockets")
                            + ", обработано: " + data.getLong("scPlantProcessed") + ")"
                    : "Завод: структура не собрана"
            ).withStyle(formed ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        }

        if (data.getBoolean("scCable")) {
            appendCableLines(lines, data);
        }

        if (data.getBoolean("scPipe")) {
            appendPipeLines(lines, data);
        }

        if (data.getBoolean("scTube")) {
            appendTubeLines(lines, data);
        }

        if (data.getBoolean("scBundle")
                && !data.getBoolean("scCable")
                && !data.getBoolean("scPipe")
                && !data.getBoolean("scTube")) {
            lines.add(Component.literal("Каналы отсутствуют")
                    .withStyle(ChatFormatting.GRAY));
        }

        if (data.contains("scHitSide")) {
            appendSideLines(lines, data);
        }

        if (data.getBoolean("scBridge")) {
            boolean open = data.getBoolean("scBridgeOpen");

            lines.add(Component.literal(
                    "Вихрь моста: " + (open ? "АКТИВЕН" : "ОЖИДАНИЕ")
            ).withStyle(open ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        }

        if (data.getBoolean("scSettlementCore")) {
            lines.add(Component.literal("Защита купола 24x16x24 активна")
                    .withStyle(ChatFormatting.DARK_AQUA));
        }

        return lines;
    }

    private static void appendCableLines(
            List<Component> lines,
            CompoundTag data
    ) {
        String tier = data.getString("scCableTier");
        long voltage = data.getLong("scCableVoltage");
        long throughput = data.getLong("scCableThroughput");
        int amps = data.getInt("scCableAmps");
        int loss = data.getInt("scCableLoss");
        boolean insulated = data.getBoolean("scCableInsulated");

        lines.add(Component.literal(
                "Кабель [" + tier + "]: "
                        + formatNumber(voltage) + " EU/t"
                        + " · макс. " + formatNumber(throughput)
                        + " EU/t (" + amps + "A)"
        ).withStyle(ChatFormatting.AQUA));

        lines.add(Component.literal(
                "Потери: " + formatNumber(loss) + " EU/блок"
                        + " · " + (insulated ? "Изолированный" : "Оголённый")
        ).withStyle(insulated ? ChatFormatting.GRAY : ChatFormatting.YELLOW));

        if (data.getBoolean("scCableLiveBare")) {
            lines.add(Component.literal("ОПАСНО: провод под напряжением!")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        }
    }

    private static void appendPipeLines(
            List<Component> lines,
            CompoundTag data
    ) {
        String material = pipeName(data.getString("scPipeType"));
        int throughput = data.getInt("scPipeThroughput");
        boolean resistant = data.getBoolean("scPipeResistant");

        lines.add(Component.literal(
                "Труба (" + material + "): "
                        + formatNumber(throughput) + " мБ/т"
                        + (resistant ? " · химостойкая" : "")
        ).withStyle(resistant ? ChatFormatting.GREEN : ChatFormatting.BLUE));

        if (data.contains("scPipeFluidDescription")
                && data.getInt("scPipeFluidAmount") > 0) {
            lines.add(Component.literal("Жидкость: ")
                    .append(Component.translatable(
                            data.getString("scPipeFluidDescription")
                    ))
                    .append(" " + formatNumber(data.getInt("scPipeFluidAmount"))
                            + " / " + formatNumber(data.getInt("scPipeFluidCapacity"))
                            + " мБ")
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    private static void appendTubeLines(
            List<Component> lines,
            CompoundTag data
    ) {
        int speed = Math.max(0, data.getInt("scTubeSpeed"));
        long itemsPerCycle = 4L + 4L * speed;

        lines.add(Component.literal(
                "Пневмотруба: " + formatNumber(itemsPerCycle)
                        + " предм./цикл"
                        + (speed > 0 ? " (+" + speed + " ускор.)" : "")
        ).withStyle(ChatFormatting.GOLD));
    }

    private static void appendSideLines(
            List<Component> lines,
            CompoundTag data
    ) {
        String side = sideName(data.getString("scHitSide"));
        List<String> modes = new ArrayList<>(3);

        for (ConduitKind kind : ConduitKind.values()) {
            String modeKey = "scMode_" + kind.name();

            if (!data.contains(modeKey)) {
                continue;
            }

            modes.add(channelName(kind) + ": "
                    + modeName(kind, data.getString(modeKey)));
        }

        if (!modes.isEmpty()) {
            lines.add(Component.literal(
                    "Сторона (" + side + "): " + String.join(" · ", modes)
            ).withStyle(ChatFormatting.YELLOW));
        }

        for (ConduitKind kind : ConduitKind.values()) {
            String countKey = "scFilterCount_" + kind.name();

            if (!data.contains(countKey)) {
                continue;
            }

            int count = data.getInt(countKey);
            boolean blacklist = data.getBoolean("scBlacklist_" + kind.name());

            lines.add(Component.literal(
                    channelName(kind) + " · "
                            + (blacklist ? "Чёрный список: " : "Белый список: ")
                            + count
            ).withStyle(blacklist ? ChatFormatting.RED : ChatFormatting.GREEN));
        }
    }

    private static String formatNumber(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    private static String pipeName(String type) {
        return switch (type) {
            case "COPPER" -> "Медная";
            case "STEEL" -> "Стальная";
            case "PTFE" -> "ПТФЭ";
            case "TITANIUM" -> "Титановая";
            default -> "Неизвестная";
        };
    }

    private static String sideName(String side) {
        return switch (side) {
            case "DOWN" -> "Низ";
            case "UP" -> "Верх";
            case "NORTH" -> "Север";
            case "SOUTH" -> "Юг";
            case "WEST" -> "Запад";
            case "EAST" -> "Восток";
            default -> "Неизвестно";
        };
    }

    private static String channelName(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> "Кабель";
            case PIPE -> "Труба";
            case TUBE -> "Пневмотруба";
        };
    }

    private static String modeName(ConduitKind kind, String mode) {
        return switch (mode) {
            case "NORMAL" -> kind == ConduitKind.CABLE
                    ? "Ввод и вывод"
                    : "Ввод";
            case "EXTRACT" -> "Вывод";
            case "INSERT" -> "Ввод";
            case "OFF" -> "Отключено";
            case "BOTH" -> "Ввод и вывод";
            default -> "Неизвестно";
        };
    }
}
