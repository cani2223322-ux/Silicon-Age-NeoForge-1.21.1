package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.item.ItemFluidBucketSC;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.registries.DeferredItem;

@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class SCPhase1ClientEvents {

    private SCPhase1ClientEvents() {
    }

    @SubscribeEvent
    public static void registerClientExtensions(
            RegisterClientExtensionsEvent event
    ) {
        for (SCFluidId id : SCFluidId.values()) {
            String textureBase = "block/fluids/" + id.textureStem();

            ResourceLocation still = SiliconAgeMod.id(textureBase + "_still");
            ResourceLocation flow = SiliconAgeMod.id(textureBase + "_flow");

            event.registerFluidType(
                    new IClientFluidTypeExtensions() {
                        @Override
                        public ResourceLocation getStillTexture() {
                            return still;
                        }

                        @Override
                        public ResourceLocation getFlowingTexture() {
                            return flow;
                        }

                        @Override
                        public int getTintColor() {
                            // Исходные PNG уже содержат цвет жидкости.
                            return 0xFFFFFFFF;
                        }
                    },
                    SCFluids.type(id).get()
            );
        }
    }

    @SubscribeEvent
    public static void registerItemColors(
            RegisterColorHandlersEvent.Item event
    ) {
        for (DeferredItem<ItemFluidBucketSC> b : SCFluids.allBuckets()) {
            event.register(
                    (stack, tintIndex) -> tintIndex == 1
                            ? (0xFF000000
                                    | (b.get().getFluidId().colorArgb()
                                            & 0xFFFFFF))
                            : 0xFFFFFFFF,
                    b.get()
            );
        }
    }
}
