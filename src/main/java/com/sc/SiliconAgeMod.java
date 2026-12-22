package com.sc;

import com.mojang.logging.LogUtils;
import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.config.SCConfig;
import com.sc.energy.EnergyNetSC;
import com.sc.registry.SCRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import org.slf4j.Logger;

@Mod(SiliconAgeMod.MODID)
public final class SiliconAgeMod {

    public static final String MODID = "siliconage";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SiliconAgeMod(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("[Silicon Age] Bootstrapping NeoForge 1.21.1 core ({})", MODID);
        modContainer.registerConfig(ModConfig.Type.COMMON, SCConfig.COMMON_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, SCConfig.CLIENT_SPEC);

        SCRegistries.register(modEventBus);
        modEventBus.addListener(
                (RegisterTicketControllersEvent e) -> {
                    e.register(BlockEntityWirelessSC.QUANTUM_TICKETS);
                    e.register(com.sc.block.BlockQuarrySC.QUARRY_TICKETS);
                    e.register(com.sc.bridge.BridgeBlocksAndEntitiesSC.BRIDGE_TICKETS);
                }
        );
        EnergyNetSC.registerEvents(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TagsUpdatedEvent e) -> {
            com.sc.recipe.DynamicCrusherCompatSC.clearCache();
            com.sc.block.BlockQuarrySC.invalidateDeepOreCache();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent e) -> {
            com.sc.recipe.DynamicCrusherCompatSC.clearCache();
            com.sc.block.BlockQuarrySC.invalidateDeepOreCache();
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
