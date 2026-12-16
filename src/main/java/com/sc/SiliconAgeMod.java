package com.sc;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(SiliconAgeMod.MODID)
public final class SiliconAgeMod {

    public static final String MODID = "siliconage";
    public static final Logger LOGGER = LogUtils.getLogger();

    public SiliconAgeMod(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("[Silicon Age] Bootstrapping NeoForge 1.21.1 core ({})", MODID);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
