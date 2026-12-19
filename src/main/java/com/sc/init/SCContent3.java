package com.sc.init;

import com.sc.block.BlockConduitBundleSC;
import com.sc.block.BlockCreativeFluidGeneratorSC;
import com.sc.block.BlockDisposalTankSC;
import com.sc.block.BlockItemTubeSC;
import com.sc.block.BlockPipeSC;
import com.sc.block.BlockTankSC;
import com.sc.block.BlockTankSC.TankTier;
import com.sc.block.BlockWaterIntakeSC;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC;
import com.sc.blockentity.BlockEntityDisposalTankSC;
import com.sc.blockentity.BlockEntityItemTubeSC;
import com.sc.blockentity.BlockEntityPipeSC;
import com.sc.blockentity.BlockEntityWaterIntakeSC;
import com.sc.item.ItemFluidFilterSC;
import com.sc.item.ItemItemFilterSC;
import com.sc.item.ItemTubeSpeedSC;
import com.sc.logistics.PipeType;
import com.sc.menu.ConduitBundleMenu;
import com.sc.menu.CreativeFluidGeneratorMenu;
import com.sc.recipe.TankUpgradeRecipe;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import com.sc.item.ItemConduitSC;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent3 {

    // -------------------------------------------------------------------------
    // 4 Fluid Pipes (with acid corrosion on non-PTFE) & Pneumatic Item Tube
    // -------------------------------------------------------------------------

    public static final Map<PipeType, DeferredBlock<BlockPipeSC>> PIPES =
            registerPipes();

    public static final DeferredBlock<BlockItemTubeSC> TUBE_ITEM_PNEUMATIC =
            registerBlock(
                    "tube_item_pneumatic",
                    () -> new BlockItemTubeSC(
                            () -> SCContent3.ITEM_TUBE_BE.get(),
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(1.5F, 4.0F)
                                    .sound(SoundType.METAL)
                    ),
                    "logistics.tubes"
            );

    // -------------------------------------------------------------------------
    // 3-Channel Conduit Bundle (EU + Fluid + Item; NO 4th ME channel)
    // -------------------------------------------------------------------------

    public static final DeferredBlock<BlockConduitBundleSC> CONDUIT_BUNDLE =
            registerBlock(
                    "conduit_bundle",
                    () -> new BlockConduitBundleSC(
                            () -> SCContent3.CONDUIT_BUNDLE_BE.get(),
                            (sp, be, hitSide) -> sp.openMenu(
                                    new SimpleMenuProvider(
                                            (id, inv, p) -> new ConduitBundleMenu(
                                                    SCContent3.CONDUIT_BUNDLE_MENU.get(),
                                                    id, inv, be, hitSide
                                            ),
                                            be.getBlockState().getBlock().getName()
                                    ),
                                    buf -> {
                                        buf.writeBlockPos(be.getBlockPos());
                                        buf.writeByte(hitSide.get3DDataValue());
                                    }
                            ),
                            cableType -> SCContent2.cable(cableType).asItem(),
                            pipeType -> SCContent3.PIPES.get(pipeType).asItem(),
                            () -> SCContent3.TUBE_ITEM_PNEUMATIC.asItem(),
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(1.5F, 5.0F)
                                    .sound(SoundType.METAL)
                    ),
                    "logistics.conduit_bundle"
            );

    // -------------------------------------------------------------------------
    // Remaining 4 Portable Tanks (Titanium, Tungsten, Superconductor, Singular)
    // -------------------------------------------------------------------------

    public static final Map<TankTier, DeferredBlock<BlockTankSC>> EXTRA_TANKS =
            registerExtraTanks();

    // -------------------------------------------------------------------------
    // Water Intake & Disposal Tank
    // -------------------------------------------------------------------------

    public static final DeferredBlock<BlockWaterIntakeSC> WATER_INTAKE =
            registerBlock(
                    "water_intake",
                    () -> new BlockWaterIntakeSC(
                            () -> SCContent3.WATER_INTAKE_BE.get(),
                            BlockBehaviour.Properties.of()
                                    .strength(3.0F, 6.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                    ),
                    "logistics.water_intake"
            );

    public static final DeferredBlock<BlockDisposalTankSC> DISPOSAL_TANK =
            registerBlock(
                    "disposal_tank",
                    () -> new BlockDisposalTankSC(
                            () -> SCContent3.DISPOSAL_TANK_BE.get(),
                            BlockBehaviour.Properties.of()
                                    .strength(3.0F, 6.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                    ),
                    "logistics.disposal_tank"
            );

    public static final DeferredBlock<BlockCreativeFluidGeneratorSC> CREATIVE_FLUID_GENERATOR =
            registerBlock(
                    "creative_fluid_generator",
                    () -> new BlockCreativeFluidGeneratorSC(
                            () -> SCContent3.CREATIVE_FLUID_GENERATOR_BE.get(),
                            (sp, be) -> sp.openMenu(
                                    new SimpleMenuProvider(
                                            (id, inv, p) -> new CreativeFluidGeneratorMenu(
                                                    SCContent3.CREATIVE_FLUID_GENERATOR_MENU.get(),
                                                    id, inv, be
                                            ),
                                            be.getBlockState().getBlock().getName()
                                    ),
                                    be.getBlockPos()
                            ),
                            BlockBehaviour.Properties.of()
                                    .strength(4.0F, 12.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                                    .lightLevel(st -> st.getValue(BlockCreativeFluidGeneratorSC.LIT) ? 12 : 0)
                    ),
                    "logistics.creative_fluid_generator"
            );

    // -------------------------------------------------------------------------
    // Filters & Tube Speed Upgrade
    // -------------------------------------------------------------------------

    public static final DeferredItem<ItemItemFilterSC> ITEM_FILTER_BASIC =
            registerItem(
                    "item_filter_basic",
                    () -> new ItemItemFilterSC(false),
                    "logistics.filters"
            );

    public static final DeferredItem<ItemItemFilterSC> ITEM_FILTER_ADVANCED =
            registerItem(
                    "item_filter_advanced",
                    () -> new ItemItemFilterSC(true),
                    "logistics.filters"
            );

    public static final DeferredItem<ItemFluidFilterSC> FLUID_FILTER =
            registerItem(
                    "fluid_filter",
                    ItemFluidFilterSC::new,
                    "logistics.filters"
            );

    public static final DeferredItem<ItemTubeSpeedSC> TUBE_SPEED_UPGRADE =
            registerItem(
                    "tube_speed_upgrade",
                    ItemTubeSpeedSC::new,
                    "logistics.tubes"
            );

    // -------------------------------------------------------------------------
    // BlockEntityTypes, MenuTypes & RecipeSerializer
    // -------------------------------------------------------------------------

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityPipeSC>>
            PIPE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "pipe",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityPipeSC(
                                    SCContent3.PIPE_BE.get(), pos, state
                            ),
                            PIPES.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityItemTubeSC>>
            ITEM_TUBE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "item_tube",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityItemTubeSC(
                                    SCContent3.ITEM_TUBE_BE.get(), pos, state
                            ),
                            TUBE_ITEM_PNEUMATIC.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityConduitBundleSC>>
            CONDUIT_BUNDLE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "conduit_bundle",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityConduitBundleSC(
                                    SCContent3.CONDUIT_BUNDLE_BE.get(), pos, state
                            ),
                            CONDUIT_BUNDLE.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityWaterIntakeSC>>
            WATER_INTAKE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "water_intake",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityWaterIntakeSC(
                                    SCContent3.WATER_INTAKE_BE.get(), pos, state
                            ),
                            WATER_INTAKE.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityDisposalTankSC>>
            DISPOSAL_TANK_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "disposal_tank",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityDisposalTankSC(
                                    SCContent3.DISPOSAL_TANK_BE.get(), pos, state
                            ),
                            DISPOSAL_TANK.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityCreativeFluidGeneratorSC>>
            CREATIVE_FLUID_GENERATOR_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "creative_fluid_generator",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityCreativeFluidGeneratorSC(
                                    SCContent3.CREATIVE_FLUID_GENERATOR_BE.get(), pos, state
                            ),
                            CREATIVE_FLUID_GENERATOR.get()
                    ).build(null)
            );

    public static final DeferredHolder<MenuType<?>, MenuType<ConduitBundleMenu>>
            CONDUIT_BUNDLE_MENU = SCRegistries.MENUS.register(
                    "conduit_bundle",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new ConduitBundleMenu(
                                    SCContent3.CONDUIT_BUNDLE_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<CreativeFluidGeneratorMenu>>
            CREATIVE_FLUID_GENERATOR_MENU = SCRegistries.MENUS.register(
                    "creative_fluid_generator",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new CreativeFluidGeneratorMenu(
                                    SCContent3.CREATIVE_FLUID_GENERATOR_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<RecipeSerializer<?>, TankUpgradeRecipe.Serializer>
            TANK_UPGRADE_SERIALIZER = SCRegistries.RECIPE_SERIALIZERS.register(
                    "tank_upgrade",
                    () -> TankUpgradeRecipe.SERIALIZER_INSTANCE
            );

    private SCContent3() {
    }

    public static void init() {
    }

    public static DeferredBlock<BlockTankSC> tank(TankTier tier) {
        return tier == TankTier.STEEL
                ? SCContent0.TANK_STEEL
                : EXTRA_TANKS.get(tier);
    }

    public static Block[] allTankBlocks() {
        List<Block> list = new ArrayList<>(TankTier.values().length);
        for (TankTier tier : TankTier.values()) {
            list.add(tank(tier).get());
        }
        return list.toArray(Block[]::new);
    }

    private static Map<PipeType, DeferredBlock<BlockPipeSC>> registerPipes() {
        EnumMap<PipeType, DeferredBlock<BlockPipeSC>> map = new EnumMap<>(PipeType.class);
        for (PipeType type : PipeType.values()) {
            map.put(
                    type,
                    registerBlock(
                            type.id(),
                            () -> new BlockPipeSC(
                                    type,
                                    () -> SCContent3.PIPE_BE.get(),
                                    BlockBehaviour.Properties.of()
                                            .noOcclusion()
                                            .strength(1.5F, 4.0F)
                                            .sound(SoundType.METAL)
                            ),
                            "logistics.pipes"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<TankTier, DeferredBlock<BlockTankSC>> registerExtraTanks() {
        EnumMap<TankTier, DeferredBlock<BlockTankSC>> map = new EnumMap<>(TankTier.class);
        for (TankTier tier : TankTier.values()) {
            if (tier == TankTier.STEEL) {
                continue;
            }
            map.put(
                    tier,
                    registerBlock(
                            tier.id(),
                            () -> new BlockTankSC(
                                    tier,
                                    () -> SCContent0.TANK_BE.get(),
                                    BlockBehaviour.Properties.of()
                                            .noOcclusion()
                                            .strength(3.5F, 12.0F)
                                            .sound(SoundType.GLASS)
                            ),
                            "logistics.tanks"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static <B extends Block> DeferredBlock<B> registerBlock(
            String id,
            Supplier<B> factory,
            String bookKey
    ) {
        DeferredBlock<B> block = SCRegistries.BLOCKS.register(id, factory);
        SCBookLinks.bind(block, bookKey);
        registerItem(
                id,
                () -> ItemConduitSC.create(block.get()),
                bookKey
        );
        return block;
    }

    private static <I extends Item> DeferredItem<I> registerItem(
            String id,
            Supplier<I> factory,
            String bookKey
    ) {
        DeferredItem<I> item = SCRegistries.ITEMS.register(id, factory);
        SCBookLinks.bind(item, bookKey);
        return item;
    }
}
