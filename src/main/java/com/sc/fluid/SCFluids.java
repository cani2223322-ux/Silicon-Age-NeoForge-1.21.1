package com.sc.fluid;

import com.sc.SiliconAgeMod;
import com.sc.item.ItemFluidBucketSC;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Deferred registration of all Silicon Age fluids and their buckets.
 * No LiquidBlock instances are registered.
 *
 * Call SCFluids.init() from SCRegistries.register() before attaching
 * the deferred registers to the mod event bus.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SCFluids {

    private static final EnumMap<SCFluidId, Entry> ENTRIES =
            new EnumMap<>(SCFluidId.class);

    private static final List<DeferredItem<ItemFluidBucketSC>> ALL_BUCKETS;

    static {
        for (SCFluidId id : SCFluidId.values()) {
            register(id);
        }

        ALL_BUCKETS = ENTRIES.values().stream()
                .map(Entry::bucket)
                .toList();
    }

    private SCFluids() {
    }

    /**
     * Triggers class initialization and deferred registration exactly once.
     */
    public static void init() {
        // Registration is performed by the static initializer.
    }

    private static void register(SCFluidId id) {
        DeferredHolder<FluidType, FluidType> typeHolder =
                SCRegistries.FLUID_TYPES.register(
                        id.id(),
                        () -> new FluidType(
                                FluidType.Properties.create()
                                        .descriptionId(id.legacyLangKey())
                                        .density(id.isGaseous() ? -500 : 1000)
                                        .viscosity(id.isGaseous() ? 200 : 1000)) {
                        });

        // Resolve cross-references only when the deferred factories run.
        DeferredHolder<Fluid, BaseFlowingFluid.Source> sourceHolder =
                SCRegistries.FLUIDS.register(
                        id.id(),
                        () -> new BaseFlowingFluid.Source(properties(id)));

        DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowingHolder =
                SCRegistries.FLUIDS.register(
                        id.flowingId(),
                        () -> new BaseFlowingFluid.Flowing(properties(id)));

        DeferredItem<ItemFluidBucketSC> bucketHolder =
                SCRegistries.ITEMS.register(
                        id.bucketId(),
                        () -> new ItemFluidBucketSC(
                                id,
                                sourceHolder,
                                new Item.Properties()
                                        .stacksTo(1)
                                        .craftRemainder(Items.BUCKET)));

        ENTRIES.put(id, new Entry(
                typeHolder,
                sourceHolder,
                flowingHolder,
                bucketHolder));

        SCBookLinks.bind(bucketHolder, "fluids." + id.id());

        if (id.isCorrosive()) {
            CorrosiveFluids.registerPath(id.id());
            CorrosiveFluids.registerPath(id.flowingId());
        }
    }

    private static BaseFlowingFluid.Properties properties(SCFluidId id) {
        Entry entry = entry(id);

        return new BaseFlowingFluid.Properties(
                entry.type(),
                entry.source(),
                entry.flowing())
                .bucket(entry.bucket());
    }

    private static Entry entry(SCFluidId id) {
        Objects.requireNonNull(id, "id");

        Entry entry = ENTRIES.get(id);

        if (entry == null) {
            throw new IllegalStateException(
                    "Fluid registration is incomplete for " + id);
        }

        return entry;
    }

    public static DeferredHolder<FluidType, FluidType> type(SCFluidId id) {
        return entry(id).type();
    }

    public static DeferredHolder<Fluid, BaseFlowingFluid.Source> source(
            SCFluidId id) {
        return entry(id).source();
    }

    public static DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing(
            SCFluidId id) {
        return entry(id).flowing();
    }

    public static DeferredItem<ItemFluidBucketSC> bucket(SCFluidId id) {
        return entry(id).bucket();
    }

    public static List<DeferredItem<ItemFluidBucketSC>> allBuckets() {
        return ALL_BUCKETS;
    }

    /**
     * Filled buckets expose an atomic drain-only capability.
     * Vanilla empty buckets retain NeoForge's built-in FluidBucketWrapper.
     */
    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (DeferredItem<ItemFluidBucketSC> bucketHolder : ALL_BUCKETS) {
            event.registerItem(
                    Capabilities.FluidHandler.ITEM,
                    (stack, context) -> new ItemFluidBucketSC.FluidHandler(stack),
                    bucketHolder.get());
        }
    }

    private record Entry(
            DeferredHolder<FluidType, FluidType> type,
            DeferredHolder<Fluid, BaseFlowingFluid.Source> source,
            DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing,
            DeferredItem<ItemFluidBucketSC> bucket) {
    }
}
