package com.sc.compat.jade;

import com.sc.SiliconAgeMod;
import com.sc.compat.SCCompatInspector;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin(SiliconAgeMod.MODID)
public final class SiliconAgeJadePlugin implements IWailaPlugin {
    private static final ResourceLocation UID = SiliconAgeMod.id("block_telemetry");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(Provider.INSTANCE, BlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Provider.INSTANCE, Block.class);
    }

    private enum Provider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() {
            return UID;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (BuiltInRegistries.BLOCK.getKey(accessor.getBlock())
                    .getNamespace().equals(SiliconAgeMod.MODID)) {
                SCCompatInspector.populateServerTag(
                        data,
                        accessor.getLevel(),
                        accessor.getPosition(),
                        accessor.getBlockEntity(),
                        accessor.getSide()
                );
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (BuiltInRegistries.BLOCK.getKey(accessor.getBlock())
                    .getNamespace().equals(SiliconAgeMod.MODID)) {
                SCCompatInspector.buildTooltipLines(accessor.getServerData())
                        .forEach(tooltip::add);
            }
        }
    }
}
