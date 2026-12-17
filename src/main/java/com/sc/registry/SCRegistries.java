package com.sc.registry;

import com.sc.SiliconAgeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SCRegistries {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(SiliconAgeMod.MODID);

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(SiliconAgeMod.MODID);

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(
                    Registries.DATA_COMPONENT_TYPE, SiliconAgeMod.MODID);

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SiliconAgeMod.MODID);

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SiliconAgeMod.MODID);

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, SiliconAgeMod.MODID);

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SiliconAgeMod.MODID);

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, SiliconAgeMod.MODID);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, SiliconAgeMod.MODID);

    public static final DeferredRegister<net.neoforged.neoforge.fluids.FluidType> FLUID_TYPES =
            DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.FLUID_TYPES, SiliconAgeMod.MODID);

    public static final DeferredRegister<net.minecraft.world.level.material.Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, SiliconAgeMod.MODID);

    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, SiliconAgeMod.MODID);

    public static final DeferredRegister<net.minecraft.world.item.ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, SiliconAgeMod.MODID);

    public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator>>
            CHUNK_GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, SiliconAgeMod.MODID);

    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, SiliconAgeMod.MODID);

    private SCRegistries() {
    }

    public static void register(IEventBus modBus) {
        SCSounds.init();
        com.sc.component.SCDataComponents.init();
        com.sc.fluid.SCFluids.init();
        com.sc.init.SCContent0.init();
        com.sc.init.SCContent1.init();
        com.sc.init.SCContent2.init();
        com.sc.init.SCContent3.init();
        com.sc.init.SCContent4.init();
        com.sc.init.SCContent5.init();
        com.sc.init.SCContent6.init();
        com.sc.init.SCContent7.init();
        com.sc.init.SCContent8.init();
        com.sc.init.SCContent9.init();
        com.sc.init.SCContent10.init();
        com.sc.init.SCContent11.init();

        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        DATA_COMPONENTS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        SOUNDS.register(modBus);
        CREATIVE_TABS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        FLUID_TYPES.register(modBus);
        FLUIDS.register(modBus);
        FEATURES.register(modBus);
        ARMOR_MATERIALS.register(modBus);
        CHUNK_GENERATORS.register(modBus);
        ENTITIES.register(modBus);
    }
}
