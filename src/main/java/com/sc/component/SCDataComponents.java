package com.sc.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sc.registry.SCRegistries;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class SCDataComponents {

    private SCDataComponents() {}

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<EuCharge>>
            EU_CHARGE = SCRegistries.DATA_COMPONENTS.register(
                    "eu_charge",
                    () -> DataComponentType.<EuCharge>builder()
                            .persistent(EuCharge.CODEC)
                            .networkSynchronized(EuCharge.STREAM_CODEC)
                            .build()
            );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SavedMachineData>>
            SAVED_MACHINE = SCRegistries.DATA_COMPONENTS.register(
                    "saved_machine",
                    () -> DataComponentType.<SavedMachineData>builder()
                            .persistent(SavedMachineData.CODEC)
                            .networkSynchronized(SavedMachineData.STREAM_CODEC)
                            .build()
            );

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LinkTarget>>
            LINK_TARGET = SCRegistries.DATA_COMPONENTS.register(
                    "link_target",
                    () -> DataComponentType.<LinkTarget>builder()
                            .persistent(LinkTarget.CODEC)
                            .networkSynchronized(LinkTarget.STREAM_CODEC)
                            .build()
            );

    public static void init() {}

    public record EuCharge(long energy, long capacityOverride) {

        public static final Codec<EuCharge> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.LONG.optionalFieldOf("energy", 0L)
                                .forGetter(EuCharge::energy),
                        Codec.LONG.optionalFieldOf("capacity_override", 0L)
                                .forGetter(EuCharge::capacityOverride)
                ).apply(instance, EuCharge::new)
        );

        public static final StreamCodec<RegistryFriendlyByteBuf, EuCharge> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_LONG, EuCharge::energy,
                        ByteBufCodecs.VAR_LONG, EuCharge::capacityOverride,
                        EuCharge::new
                );

        public EuCharge {
            energy = Math.max(0L, energy);
        }
    }

    public record SavedMachineData(
            int schemaVersion,
            boolean powerOn,
            int redstoneMode,
            long energy,
            ItemContainerContents upgrades,
            SimpleFluidContent tank1,
            SimpleFluidContent tank2,
            CustomData extra
    ) {

        public static final SavedMachineData EMPTY = new SavedMachineData(
                1,
                false,
                0,
                0L,
                ItemContainerContents.EMPTY,
                SimpleFluidContent.EMPTY,
                SimpleFluidContent.EMPTY,
                CustomData.EMPTY
        );

        public static final Codec<SavedMachineData> CODEC =
                RecordCodecBuilder.create(instance ->
                        instance.group(
                                Codec.INT.optionalFieldOf("schema_version", 1)
                                        .forGetter(SavedMachineData::schemaVersion),
                                Codec.BOOL.optionalFieldOf("power_on", false)
                                        .forGetter(SavedMachineData::powerOn),
                                Codec.INT.optionalFieldOf("redstone_mode", 0)
                                        .forGetter(SavedMachineData::redstoneMode),
                                Codec.LONG.optionalFieldOf("energy", 0L)
                                        .forGetter(SavedMachineData::energy),
                                ItemContainerContents.CODEC
                                        .optionalFieldOf("upgrades", ItemContainerContents.EMPTY)
                                        .forGetter(SavedMachineData::upgrades),
                                SimpleFluidContent.CODEC
                                        .optionalFieldOf("tank1", SimpleFluidContent.EMPTY)
                                        .forGetter(SavedMachineData::tank1),
                                SimpleFluidContent.CODEC
                                        .optionalFieldOf("tank2", SimpleFluidContent.EMPTY)
                                        .forGetter(SavedMachineData::tank2),
                                CustomData.CODEC.optionalFieldOf("extra", CustomData.EMPTY)
                                        .forGetter(SavedMachineData::extra)
                        ).apply(instance, SavedMachineData::new)
                );

        public static final StreamCodec<RegistryFriendlyByteBuf, SavedMachineData>
                STREAM_CODEC = StreamCodec.of(
                        SavedMachineData::encode,
                        SavedMachineData::decode
                );

        // Все три обёртки реализуют equals/hashCode по содержимому.
        // Стандартные equals/hashCode записи сохраняют семантику значений.
        public SavedMachineData {
            schemaVersion = Math.max(1, schemaVersion);
            redstoneMode = Math.clamp(redstoneMode, 0, 2);
            energy = Math.max(0L, energy);
            upgrades = Objects.requireNonNullElse(upgrades, ItemContainerContents.EMPTY);
            tank1 = Objects.requireNonNullElse(tank1, SimpleFluidContent.EMPTY);
            tank2 = Objects.requireNonNullElse(tank2, SimpleFluidContent.EMPTY);
            extra = Objects.requireNonNullElse(extra, CustomData.EMPTY);
        }

        private static void encode(RegistryFriendlyByteBuf buf, SavedMachineData data) {
            ByteBufCodecs.VAR_INT.encode(buf, data.schemaVersion());
            ByteBufCodecs.BOOL.encode(buf, data.powerOn());
            ByteBufCodecs.VAR_INT.encode(buf, data.redstoneMode());
            ByteBufCodecs.VAR_LONG.encode(buf, data.energy());
            ItemContainerContents.STREAM_CODEC.encode(buf, data.upgrades());
            SimpleFluidContent.STREAM_CODEC.encode(buf, data.tank1());
            SimpleFluidContent.STREAM_CODEC.encode(buf, data.tank2());
            CustomData.STREAM_CODEC.encode(buf, data.extra());
        }

        private static SavedMachineData decode(RegistryFriendlyByteBuf buf) {
            return new SavedMachineData(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_LONG.decode(buf),
                    ItemContainerContents.STREAM_CODEC.decode(buf),
                    SimpleFluidContent.STREAM_CODEC.decode(buf),
                    SimpleFluidContent.STREAM_CODEC.decode(buf),
                    CustomData.STREAM_CODEC.decode(buf)
            );
        }

        public List<ItemStack> copyUpgrades(int slotCount) {
            if (slotCount < 0) {
                throw new IllegalArgumentException("Negative slot count: " + slotCount);
            }

            NonNullList<ItemStack> result =
                    NonNullList.withSize(slotCount, ItemStack.EMPTY);
            upgrades.copyInto(result);
            return result;
        }

        public FluidStack copyTank1() {
            return tank1.copy();
        }

        public FluidStack copyTank2() {
            return tank2.copy();
        }

        public CompoundTag copyExtraTag() {
            return extra.copyTag();
        }

        public static SavedMachineData of(
                boolean powerOn,
                int redstoneMode,
                long energy,
                List<ItemStack> upgrades,
                FluidStack tank1,
                FluidStack tank2,
                CompoundTag extra
        ) {
            return new SavedMachineData(
                    1,
                    powerOn,
                    redstoneMode,
                    energy,
                    upgrades == null || upgrades.isEmpty()
                            ? ItemContainerContents.EMPTY
                            : ItemContainerContents.fromItems(upgrades),
                    tank1 == null
                            ? SimpleFluidContent.EMPTY
                            : SimpleFluidContent.copyOf(tank1),
                    tank2 == null
                            ? SimpleFluidContent.EMPTY
                            : SimpleFluidContent.copyOf(tank2),
                    extra == null || extra.isEmpty()
                            ? CustomData.EMPTY
                            : CustomData.of(extra)
            );
        }
    }

    public record LinkTarget(GlobalPos target, String label) {

        public static final Codec<LinkTarget> CODEC =
                RecordCodecBuilder.create(instance ->
                        instance.group(
                                GlobalPos.CODEC.fieldOf("target")
                                        .forGetter(LinkTarget::target),
                                Codec.STRING.optionalFieldOf("label", "")
                                        .forGetter(LinkTarget::label)
                        ).apply(instance, LinkTarget::new)
                );

        public static final StreamCodec<RegistryFriendlyByteBuf, LinkTarget> STREAM_CODEC =
                StreamCodec.composite(
                        GlobalPos.STREAM_CODEC, LinkTarget::target,
                        ByteBufCodecs.STRING_UTF8, LinkTarget::label,
                        LinkTarget::new
                );

        public LinkTarget {
            Objects.requireNonNull(target, "target");
            target = GlobalPos.of(target.dimension(), target.pos().immutable());
            label = Objects.requireNonNullElse(label, "");
        }
    }
}
