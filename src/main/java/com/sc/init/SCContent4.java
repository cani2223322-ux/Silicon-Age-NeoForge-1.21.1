package com.sc.init;

import com.sc.block.BlockGeneratorSC;
import com.sc.block.BlockMachineSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.energy.GeneratorType;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.machine.SCToolType;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.MachineMenu;
import com.sc.recipe.MachineRecipe;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent4 {

    // -------------------------------------------------------------------------
    // Remaining 34 MachineType blocks (CRUSHER lives in SCContent0.CRUSHER)
    // -------------------------------------------------------------------------

    public static final Map<MachineType, DeferredBlock<BlockMachineSC>>
            EXTRA_MACHINES = registerExtraMachines();

    // -------------------------------------------------------------------------
    // Remaining 22 GeneratorType blocks (SOLID_FUEL lives in SCContent0)
    // -------------------------------------------------------------------------

    public static final Map<GeneratorType, DeferredBlock<BlockGeneratorSC>>
            EXTRA_GENERATORS = registerExtraGenerators();

    // -------------------------------------------------------------------------
    // All 17 Consumable Durability Tools, Press Molds, Masks, Rotors & Capsules
    // -------------------------------------------------------------------------

    public static final Map<SCToolType, DeferredItem<ItemToolSC>>
            TOOLS = registerTools();

    // -------------------------------------------------------------------------
    // BlockEntityTypes, MenuTypes & MachineRecipe Type/Serializer
    // -------------------------------------------------------------------------

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityMachineSC>>
            MACHINE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "machine",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityMachineSC(
                                    SCContent4.MACHINE_BE.get(), pos, state
                            ),
                            EXTRA_MACHINES.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityGeneratorSC>>
            GENERATOR_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "generator",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityGeneratorSC(
                                    SCContent4.GENERATOR_BE.get(), pos, state
                            ),
                            EXTRA_GENERATORS.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>>
            MACHINE_MENU = SCRegistries.MENUS.register(
                    "machine",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new MachineMenu(
                                    SCContent4.MACHINE_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<GeneratorMenu>>
            GENERATOR_MENU = SCRegistries.MENUS.register(
                    "generator",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new GeneratorMenu(
                                    SCContent4.GENERATOR_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<RecipeType<?>, RecipeType<MachineRecipe>>
            MACHINE_RECIPE_TYPE = SCRegistries.RECIPE_TYPES.register(
                    "machine_processing",
                    () -> MachineRecipe.TYPE_INSTANCE
            );

    public static final DeferredHolder<RecipeSerializer<?>, MachineRecipe.Serializer>
            MACHINE_RECIPE_SERIALIZER = SCRegistries.RECIPE_SERIALIZERS.register(
                    "machine_processing",
                    () -> MachineRecipe.SERIALIZER_INSTANCE
            );

    private SCContent4() {
    }

    public static void init() {
    }

    public static DeferredBlock<? extends Block> machineBlock(MachineType type) {
        return type == MachineType.CRUSHER
                ? SCContent0.CRUSHER
                : EXTRA_MACHINES.get(type);
    }

    public static DeferredBlock<? extends Block> generatorBlock(GeneratorType type) {
        return type == GeneratorType.SOLID_FUEL
                ? SCContent0.SOLID_FUEL_GENERATOR
                : EXTRA_GENERATORS.get(type);
    }

    public static DeferredItem<ItemToolSC> tool(SCToolType type) {
        return TOOLS.get(type);
    }

    private static Map<MachineType, DeferredBlock<BlockMachineSC>> registerExtraMachines() {
        EnumMap<MachineType, DeferredBlock<BlockMachineSC>> map =
                new EnumMap<>(MachineType.class);
        for (MachineType type : MachineType.values()) {
            if (type == MachineType.CRUSHER) {
                continue;
            }
            map.put(
                    type,
                    registerBlock(
                            type.id(),
                            () -> new BlockMachineSC(
                                    type,
                                    () -> SCContent4.MACHINE_BE.get(),
                                    (sp, be) -> sp.openMenu(
                                            new SimpleMenuProvider(
                                                    (id, inv, p) -> new MachineMenu(
                                                            SCContent4.MACHINE_MENU.get(),
                                                            id, inv, be
                                                    ),
                                                    be.getBlockState().getBlock().getName()
                                            ),
                                            be.getBlockPos()
                                    ),
                                    BlockBehaviour.Properties.of()
                                            .strength(3.5F, 8.0F)
                                            .sound(SoundType.METAL)
                                            .requiresCorrectToolForDrops()
                                            .lightLevel(st -> st.getValue(BlockStateProperties.LIT) ? 10 : 0)
                            ),
                            "machine." + type.id()
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<GeneratorType, DeferredBlock<BlockGeneratorSC>> registerExtraGenerators() {
        EnumMap<GeneratorType, DeferredBlock<BlockGeneratorSC>> map =
                new EnumMap<>(GeneratorType.class);
        for (GeneratorType type : GeneratorType.values()) {
            if (type == GeneratorType.SOLID_FUEL) {
                continue;
            }
            map.put(
                    type,
                    registerBlock(
                            type.id(),
                            () -> new BlockGeneratorSC(
                                    type,
                                    () -> SCContent4.GENERATOR_BE.get(),
                                    (sp, be) -> sp.openMenu(
                                            new SimpleMenuProvider(
                                                    (id, inv, p) -> new GeneratorMenu(
                                                            SCContent4.GENERATOR_MENU.get(),
                                                            id, inv, be
                                                    ),
                                                    be.getBlockState().getBlock().getName()
                                            ),
                                            be.getBlockPos()
                                    ),
                                    type == GeneratorType.SINGULAR_REACTOR
                                            ? BlockBehaviour.Properties.of()
                                                    .noOcclusion()
                                                    .strength(4.0F, 9.0F)
                                                    .sound(SoundType.METAL)
                                                    .requiresCorrectToolForDrops()
                                                    .lightLevel(st -> st.getValue(BlockStateProperties.LIT) ? 12 : 0)
                                            : BlockBehaviour.Properties.of()
                                                    .strength(4.0F, 9.0F)
                                                    .sound(SoundType.METAL)
                                                    .requiresCorrectToolForDrops()
                                                    .lightLevel(st -> st.getValue(BlockStateProperties.LIT) ? 12 : 0)
                            ),
                            "generator." + type.id()
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<SCToolType, DeferredItem<ItemToolSC>> registerTools() {
        EnumMap<SCToolType, DeferredItem<ItemToolSC>> map =
                new EnumMap<>(SCToolType.class);
        for (SCToolType type : SCToolType.values()) {
            map.put(
                    type,
                    registerItem(
                            type.id(),
                            () -> new ItemToolSC(type, new Item.Properties()),
                            "tools." + type.id()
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
                () -> new BlockItem(block.get(), new Item.Properties()),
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
