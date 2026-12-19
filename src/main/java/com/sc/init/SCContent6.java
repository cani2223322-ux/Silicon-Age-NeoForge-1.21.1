package com.sc.init;

import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFactoryPartSC.HatchBlockEntity;
import com.sc.block.BlockFactoryPartSC.SocketBlockEntity;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.FactoryProcessEngineSC;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.menu.FactoryMenu;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class SCContent6 {
    private SCContent6() {}

    public static final Map<PlantKind, Map<PlantPartKind, DeferredBlock<BlockFactoryPartSC>>>
            PLANT_BLOCKS = new EnumMap<>(PlantKind.class);

    static {
        for (PlantKind kind : PlantKind.values()) {
            Map<PlantPartKind, DeferredBlock<BlockFactoryPartSC>> parts =
                    new EnumMap<>(PlantPartKind.class);
            PLANT_BLOCKS.put(kind, parts);

            for (PlantPartKind part : PlantPartKind.values()) {
                if (!kind.supportsPart(part)) continue;

                String id = kind.blockId(part);
                var block = SCRegistries.BLOCKS.register(id,
                        () -> createPart(kind, part));
                var item = SCRegistries.ITEMS.register(id,
                        () -> new BlockItem(block.get(), new Item.Properties()));

                parts.put(part, block);
                SCBookLinks.bind(block, "plants." + id);
                SCBookLinks.bind(item, "plants." + id);
            }
        }
    }

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockEntityFactoryControllerSC>> FACTORY_CONTROLLER_BE =
            SCRegistries.BLOCK_ENTITIES.register("factory_controller",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityFactoryControllerSC(
                                    SCContent6.FACTORY_CONTROLLER_BE.get(), pos, state),
                            validBlocks(PlantPartKind.CONTROLLER)
                    ).build(null));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<HatchBlockEntity>> FACTORY_HATCH_BE =
            SCRegistries.BLOCK_ENTITIES.register("factory_hatch",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new HatchBlockEntity(
                                    SCContent6.FACTORY_HATCH_BE.get(), pos, state),
                            validBlocks(PlantPartKind.ITEM_HATCH, PlantPartKind.FLUID_HATCH)
                    ).build(null));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<SocketBlockEntity>> FACTORY_SOCKET_BE =
            SCRegistries.BLOCK_ENTITIES.register("factory_socket",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new SocketBlockEntity(
                                    SCContent6.FACTORY_SOCKET_BE.get(), pos, state),
                            validBlocks(PlantPartKind.SOCKET)
                    ).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<FactoryMenu>> FACTORY_MENU =
            SCRegistries.MENUS.register("factory",
                    () -> IMenuTypeExtension.create((id, inv, buf) ->
                            new FactoryMenu(SCContent6.FACTORY_MENU.get(), id, inv, buf)));

    public static DeferredBlock<BlockFactoryPartSC> plantBlock(
            PlantKind kind, PlantPartKind part) {
        return PLANT_BLOCKS.get(kind).get(part);
    }

    private static Block[] validBlocks(PlantPartKind... parts) {
        var blocks = new java.util.ArrayList<Block>();
        for (var group : PLANT_BLOCKS.values()) {
            for (PlantPartKind part : parts) {
                var holder = group.get(part);
                if (holder != null) blocks.add(holder.get());
            }
        }
        return blocks.toArray(Block[]::new);
    }

    private static BlockFactoryPartSC createPart(PlantKind kind, PlantPartKind part) {
        Supplier<BlockEntityType<?>> beType = switch (part) {
            case CONTROLLER -> () -> FACTORY_CONTROLLER_BE.get();
            case ITEM_HATCH, FLUID_HATCH -> () -> FACTORY_HATCH_BE.get();
            case SOCKET -> () -> FACTORY_SOCKET_BE.get();
            case CASING, VENT, RADIATOR -> null;
        };

        BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                .strength(5.0F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops();
        if (kind == PlantKind.ORES || kind == PlantKind.ORES_ADV
                || kind == PlantKind.CHEMISTRY || kind == PlantKind.CHEMISTRY_ADV
                || kind == PlantKind.ELECTRONICS || kind == PlantKind.ELECTRONICS_ADV) {
            props = props.noOcclusion();
        }
        if (part == PlantPartKind.CONTROLLER) {
            props = props.lightLevel(st -> st.getValue(BlockFactoryPartSC.LOOK) == 1 ? 13 : 0);
        } else if (BlockFactoryPartSC.hasLitProperty(kind, part)) {
            props = props.lightLevel(st -> st.getValue(BlockFactoryPartSC.LIT) ? 13 : 0);
        }

        return new BlockFactoryPartSC(
                props,
                kind, part, beType,
                (sp, ctl) -> sp.openMenu(new SimpleMenuProvider(
                        (id, inv, p) -> new FactoryMenu(FACTORY_MENU.get(), id, inv, ctl),
                        ctl.getBlockState().getBlock().getName()),
                        ctl.getBlockPos()));
    }

    public static synchronized void init() {
        FactoryProcessEngineSC.installHook();
    }
}
