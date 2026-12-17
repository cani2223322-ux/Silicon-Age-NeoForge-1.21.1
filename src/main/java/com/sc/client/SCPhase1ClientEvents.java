package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent1;
import com.sc.item.ItemFluidBucketSC;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SimpleComponentId;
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

        // Ingots: vanilla's (greyscale) iron ingot icon tinted per metal.
        // Dusts: the mod's greyscale dust / tiny-dust base textures tinted per material.
        for (Material m : Material.values()) {
            if (m.has(MaterialItemKind.INGOT)) {
                final int rgb = ingotTint(m);
                event.register(
                        (stack, tintIndex) -> tintIndex == 0
                                ? (0xFF000000 | rgb)
                                : 0xFFFFFFFF,
                        SCContent1.MATERIAL_ITEMS.get(m)
                                .get(MaterialItemKind.INGOT)
                                .get()
                );
            }
            if (m.has(MaterialItemKind.DUST)) {
                final int rgb = dustTint(m);
                event.register(
                        (stack, tintIndex) -> tintIndex == 0
                                ? (0xFF000000 | rgb)
                                : 0xFFFFFFFF,
                        SCContent1.MATERIAL_ITEMS.get(m)
                                .get(MaterialItemKind.DUST)
                                .get()
                );
            }
            if (m.has(MaterialItemKind.DUST_TINY)) {
                final int rgb = dustTint(m);
                event.register(
                        (stack, tintIndex) -> tintIndex == 0
                                ? (0xFF000000 | rgb)
                                : 0xFFFFFFFF,
                        SCContent1.MATERIAL_ITEMS.get(m)
                                .get(MaterialItemKind.DUST_TINY)
                                .get()
                );
            }
        }

        // Nb3Sn superconductor alloy ingot (a separate component item) borrows the iron ingot icon.
        event.register(
                (stack, tintIndex) -> tintIndex == 0
                        ? (0xFF000000 | NB3SN_TINT)
                        : 0xFFFFFFFF,
                SCContent1.SIMPLE_COMPONENTS.get(SimpleComponentId.NB3_SN_INGOT).get()
        );
    }

    /** Nb3Sn (the superconductor alloy ingot, a separate component item). */
    private static final int NB3SN_TINT = 0x98A2C0;

    /** RGB multiplied onto the grey vanilla iron ingot icon (ported from IngotLookSC). */
    private static int ingotTint(Material material) {
        switch (material) {
            case COPPER: return 0xFF9A5A;
            case TIN: return 0xE6EEF6;
            case LEAD: return 0x9EA0C8;
            case ZINC: return 0xCCDCE4;
            case GERMANIUM: return 0xB8C0CC;
            case TITANIUM: return 0xD8CCF0;
            case TUNGSTEN: return 0x8C96A0;
            case TANTALUM: return 0xA0A8C8;
            case ZIRCONIUM: return 0xEEE6CC;
            case PLATINUM: return 0xF4F6FF;
            case NEODYMIUM: return 0xC4CCB0;
            case LITHIUM: return 0xF0EAF8;
            case ALUMINIUM: return 0xEEF4FA;
            case SILVER: return 0xE8F0FF;
            case GALLIUM: return 0xCCDCEC;
            case INDIUM: return 0xDCD4EC;
            case NIOBIUM: return 0xB0B8E8;
            case HAFNIUM: return 0x98A0B0;
            case PALLADIUM: return 0xEEE8DE;
            case CERIUM: return 0xE8DCB8;
            case LANTHANUM: return 0xE0ECD8;
            case STEEL: return 0x9CA4AC;
            case MAGNESIUM: return 0xF6F6F2;
            default: return 0xFFFFFF;
        }
    }

    /**
     * RGB multiplied onto the grey dust / tiny-dust base texture (ported from DustLookSC).
     * Metals match their ingots; oxides and the rest get their own colour.
     */
    private static int dustTint(Material material) {
        switch (material) {
            case ALUMINIUM: return 0xF4F2EE;   // the "dust" is Al2O3 powder
            case MAGNESIUM: return 0xF8F6F0;   // MgO
            case TITANIUM: return 0x9A94A6;    // titanium concentrate (ilmenite, dark)
            case CARBON: return 0x3C3C40;
            case ASH: return 0xB4B0AC;
            case ARSENIC: return 0x8C9098;
            case SCRAP: return 0xA0907C;
            case IRON: return 0xD8CCC4;
            case GOLD: return 0xFFE070;
            case DIAMOND: return 0x9CF4EC;
            default: return ingotTint(material);
        }
    }
}
