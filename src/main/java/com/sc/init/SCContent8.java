package com.sc.init;

import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgeControllerSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgePartSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgeVortexSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeEnergyPortBlockEntity;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeGasPortBlockEntity;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgePartKind;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeVortexBlockEntity;
import com.sc.bridge.BridgeItemsAndMenuSC.BridgeControllerMenu;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemBridgeLinkModuleSC;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemBridgeRemoteSC;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemCoordinatorSC;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemReturnCapsuleSC;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.function.Supplier;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent8 {
    private SCContent8() {}

    private static BlockBehaviour.Properties metalProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(5.0F, 20.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops();
    }

    public static final DeferredBlock<BlockBridgeControllerSC> BRIDGE_CONTROLLER =
            registerBlock("bridge_controller",
                    () -> new BlockBridgeControllerSC(metalProps()
                            .lightLevel(s -> s.getValue(BlockBridgeControllerSC.ACTIVE) ? 10 : 2)),
                    "bridge.controller");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_ENERGY_PORT =
            registerBlock("bridge_energy_port",
                    () -> new BlockBridgePartSC(BridgePartKind.ENERGY_PORT, metalProps()),
                    "bridge.parts");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_GAS_PORT =
            registerBlock("bridge_gas_port",
                    () -> new BlockBridgePartSC(BridgePartKind.GAS_PORT, metalProps()),
                    "bridge.parts");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_CAPACITOR =
            registerBlock("bridge_capacitor",
                    () -> new BlockBridgePartSC(BridgePartKind.CAPACITOR, metalProps()),
                    "bridge.parts");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_FOCUSER =
            registerBlock("bridge_focuser",
                    () -> new BlockBridgePartSC(BridgePartKind.FOCUSER, metalProps().lightLevel(s -> 4)),
                    "bridge.space");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_RING_COOLER =
            registerBlock("bridge_ring_cooler",
                    () -> new BlockBridgePartSC(BridgePartKind.COOLER, metalProps()),
                    "bridge.modules");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_MASS_COMPENSATOR =
            registerBlock("bridge_mass_compensator",
                    () -> new BlockBridgePartSC(BridgePartKind.MASS_COMPENSATOR, metalProps()),
                    "bridge.modules");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_NAV_COMPUTER =
            registerBlock("bridge_nav_computer",
                    () -> new BlockBridgePartSC(BridgePartKind.NAV_COMPUTER, metalProps()),
                    "bridge.modules");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_PORTAL_SHIELD =
            registerBlock("bridge_portal_shield",
                    () -> new BlockBridgePartSC(BridgePartKind.PORTAL_SHIELD, metalProps()),
                    "bridge.modules");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_DIM_ANCHOR =
            registerBlock("bridge_dim_anchor",
                    () -> new BlockBridgePartSC(BridgePartKind.DIM_ANCHOR, metalProps().lightLevel(s -> 6)),
                    "bridge.space");

    public static final DeferredBlock<BlockBridgePartSC> BRIDGE_RECEIVER_BEACON =
            registerBlock("bridge_receiver_beacon",
                    () -> new BlockBridgePartSC(BridgePartKind.RECEIVER_BEACON, metalProps().lightLevel(s -> 7)),
                    "bridge.beacon");

    public static final DeferredBlock<BlockBridgeVortexSC> BRIDGE_VORTEX =
            SCRegistries.BLOCKS.register("bridge_vortex",
                    () -> new BlockBridgeVortexSC(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_PURPLE)
                            .noCollission()
                            .noOcclusion()
                            .noLootTable()
                            .strength(-1.0F, 3600000.0F)
                            .pushReaction(PushReaction.BLOCK)
                            .lightLevel(s -> 14)));

    static {
        SCBookLinks.markTechnical(BRIDGE_VORTEX.getId());
    }

    public static final DeferredItem<ItemCoordinatorSC> COORDINATOR =
            registerItem("coordinator", () -> new ItemCoordinatorSC(new Item.Properties()), "bridge.coordinator");

    public static final DeferredItem<ItemBridgeRemoteSC> BRIDGE_REMOTE =
            registerItem("bridge_remote", () -> new ItemBridgeRemoteSC(new Item.Properties()), "bridge.remote");

    public static final DeferredItem<ItemBridgeLinkModuleSC> BRIDGE_LINK_MODULE =
            registerItem("bridge_link_module", () -> new ItemBridgeLinkModuleSC(new Item.Properties()), "bridge.link_module");

    public static final DeferredItem<ItemReturnCapsuleSC> RETURN_CAPSULE =
            registerItem("return_capsule", () -> new ItemReturnCapsuleSC(new Item.Properties()), "bridge.return_capsule");

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BridgeControllerBlockEntity>>
            BRIDGE_CONTROLLER_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "bridge_controller",
                    () -> BlockEntityType.Builder.of(
                            BridgeControllerBlockEntity::new,
                            BRIDGE_CONTROLLER.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BridgeEnergyPortBlockEntity>>
            BRIDGE_ENERGY_PORT_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "bridge_energy_port",
                    () -> BlockEntityType.Builder.of(
                            BridgeEnergyPortBlockEntity::new,
                            BRIDGE_ENERGY_PORT.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BridgeGasPortBlockEntity>>
            BRIDGE_GAS_PORT_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "bridge_gas_port",
                    () -> BlockEntityType.Builder.of(
                            BridgeGasPortBlockEntity::new,
                            BRIDGE_GAS_PORT.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BridgeVortexBlockEntity>>
            BRIDGE_VORTEX_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "bridge_vortex",
                    () -> BlockEntityType.Builder.of(
                            BridgeVortexBlockEntity::new,
                            BRIDGE_VORTEX.get()
                    ).build(null)
            );

    public static final DeferredHolder<MenuType<?>, MenuType<BridgeControllerMenu>>
            BRIDGE_MENU = SCRegistries.MENUS.register(
                    "bridge_controller",
                    () -> IMenuTypeExtension.create(BridgeControllerMenu::new)
            );

    private static <T extends Block> DeferredBlock<T> registerBlock(
            String id, Supplier<T> factory, String bookEntry) {
        DeferredBlock<T> block = SCRegistries.BLOCKS.register(id, factory);
        DeferredItem<BlockItem> item = SCRegistries.ITEMS.register(
                id, () -> new BlockItem(block.get(), new Item.Properties()));
        SCBookLinks.bind(block, bookEntry);
        SCBookLinks.bind(item, bookEntry);
        return block;
    }

    private static <T extends Item> DeferredItem<T> registerItem(
            String id, Supplier<T> factory, String bookEntry) {
        DeferredItem<T> item = SCRegistries.ITEMS.register(id, factory);
        SCBookLinks.bind(item, bookEntry);
        return item;
    }

    public static void init() {}
}
