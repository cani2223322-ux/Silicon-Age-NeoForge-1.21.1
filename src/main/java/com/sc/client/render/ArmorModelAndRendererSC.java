package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Shader-safe (pure RenderType/BufferSource) port of 1.7.10 ModelArmorGlowSC to NeoForge 1.21.1:
 * - Forces hat.visible = false in renderToBuffer so UV nets stored in the hat area never corrupt the helmet
 * - Adds exact 3D suit add-on geometry (knees, Nano battery/shoulders/lamp, Quantum gold pauldrons/spine/ears,
 *   Exo/Singular shoulder orbs/3 helmet fins/anti-grav boot rings/radiator)
 * - Renders full-bright animated glow layer (*_glow_1_0..7.png / *_glow_2_0..7.png, *_gloww_*, *_glowred_*)
 *   on BOTH PlayerRenderer (default/slim) and ArmorStandRenderer (for the 3D station mannequin!)
 */
public final class ArmorModelAndRendererSC {

    public static final int GLOW_FRAMES = 8;

    public static final ModelLayerLocation OUTER_LAYER =
            new ModelLayerLocation(SiliconAgeMod.id("tech_armor"), "outer");
    public static final ModelLayerLocation INNER_LAYER =
            new ModelLayerLocation(SiliconAgeMod.id("tech_armor"), "inner");
    public static final ModelLayerLocation OUTER_3D_LAYER =
            new ModelLayerLocation(SiliconAgeMod.id("tech_armor_3d"), "outer");
    public static final ModelLayerLocation INNER_3D_LAYER =
            new ModelLayerLocation(SiliconAgeMod.id("tech_armor_3d"), "inner");

    private static final Map<String, ResourceLocation> TEX_CACHE = new ConcurrentHashMap<>();

    private static TechArmorModel cachedOuter;
    private static TechArmorModel cachedInner;
    private static TechArmorModel cachedOuter3D;
    private static TechArmorModel cachedInner3D;

    private ArmorModelAndRendererSC() {}

    public static ResourceLocation armorTex(String name) {
        return TEX_CACHE.computeIfAbsent(name,
                n -> SiliconAgeMod.id("textures/models/armor/" + n + ".png"));
    }

    public static String textureBase(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemEnergyArmorSC armor)) return "nano";
        if (armor.getSuit() == ArmorSuit.SINGULAR) {
            return "singular_" + ItemEnergyArmorSC.getScheme(stack).key();
        }
        return armor.getSuit().slug();
    }

    public static ResourceLocation baseLayerTexture(ItemStack stack, boolean innerModel) {
        return armorTex(textureBase(stack) + "_layer_" + (innerModel ? 2 : 1));
    }

    // ---- Model Layer Definitions (exact 1.7.10 ModelArmorGlowSC boxes on 64x32 logical UV grid) ----

    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(OUTER_LAYER, ArmorModelAndRendererSC::createOuterLayer);
        event.registerLayerDefinition(INNER_LAYER, ArmorModelAndRendererSC::createInnerLayer);
        event.registerLayerDefinition(OUTER_3D_LAYER, () -> LayerDefinition.create(
                HumanoidModel.createMesh(new CubeDeformation(0.35F), 0.0F), 64, 32));
        event.registerLayerDefinition(INNER_3D_LAYER, () -> LayerDefinition.create(
                HumanoidModel.createMesh(new CubeDeformation(0.28F), 0.0F), 64, 32));
    }

    private static LayerDefinition createInnerLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(0.5F), 0.0F);
        PartDefinition root = mesh.getRoot();
        root.getChild("right_leg").addOrReplaceChild("knee_r",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.0F, 4.0F, -3.5F, 4, 3, 1),
                PartPose.ZERO);
        root.getChild("left_leg").addOrReplaceChild("knee_l",
                CubeListBuilder.create().texOffs(0, 0).mirror().addBox(-2.0F, 4.0F, -3.5F, 4, 3, 1),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }

    private static LayerDefinition createOuterLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(new CubeDeformation(1.0F), 0.0F);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.getChild("head");
        PartDefinition body = root.getChild("body");
        PartDefinition rightArm = root.getChild("right_arm");
        PartDefinition leftArm = root.getChild("left_arm");
        PartDefinition rightLeg = root.getChild("right_leg");
        PartDefinition leftLeg = root.getChild("left_leg");

        // Nano: battery pack, shoulder pads, helmet side lamp
        body.addOrReplaceChild("nano_pack",
                CubeListBuilder.create().texOffs(32, 0).addBox(-3.0F, 1.0F, 3.0F, 6, 7, 2),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("nano_pad_r",
                CubeListBuilder.create().texOffs(32, 9).addBox(-4.0F, -4.0F, -2.5F, 5, 2, 5, new CubeDeformation(0.6F)),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("nano_pad_l",
                CubeListBuilder.create().texOffs(32, 9).mirror().addBox(-1.0F, -4.0F, -2.5F, 5, 2, 5, new CubeDeformation(0.6F)),
                PartPose.ZERO);
        head.addOrReplaceChild("nano_lamp",
                CubeListBuilder.create().texOffs(48, 0).addBox(5.0F, -6.0F, -1.5F, 1, 2, 3),
                PartPose.ZERO);

        // Quantum: gold pauldrons, energy spine, helmet ear discs
        rightArm.addOrReplaceChild("q_pauldron_r",
                CubeListBuilder.create().texOffs(32, 0).addBox(-5.0F, -4.5F, -3.5F, 6, 3, 7),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("q_pauldron_l",
                CubeListBuilder.create().texOffs(32, 0).mirror().addBox(-1.0F, -4.5F, -3.5F, 6, 3, 7),
                PartPose.ZERO);
        body.addOrReplaceChild("q_spine",
                CubeListBuilder.create().texOffs(58, 0).addBox(-1.0F, 1.0F, 3.0F, 2, 9, 1),
                PartPose.ZERO);
        head.addOrReplaceChild("q_ear_r",
                CubeListBuilder.create().texOffs(32, 10).addBox(5.0F, -5.5F, -1.5F, 1, 3, 3),
                PartPose.ZERO);
        head.addOrReplaceChild("q_ear_l",
                CubeListBuilder.create().texOffs(32, 10).mirror().addBox(-6.0F, -5.5F, -1.5F, 1, 3, 3),
                PartPose.ZERO);

        // Exo & Singular: shoulder orbs, 3 helmet fins, anti-grav boot rings, back radiator
        rightArm.addOrReplaceChild("exo_orb_r",
                CubeListBuilder.create().texOffs(32, 0).addBox(-3.0F, -5.0F, -1.5F, 3, 3, 3),
                PartPose.ZERO);
        leftArm.addOrReplaceChild("exo_orb_l",
                CubeListBuilder.create().texOffs(32, 0).mirror().addBox(0.0F, -5.0F, -1.5F, 3, 3, 3),
                PartPose.ZERO);
        head.addOrReplaceChild("exo_fins",
                CubeListBuilder.create().texOffs(44, 0)
                        .addBox(-3.0F, -11.0F, -3.0F, 1, 2, 6)
                        .addBox(-0.5F, -11.0F, -3.0F, 1, 2, 6)
                        .addBox(2.0F, -11.0F, -3.0F, 1, 2, 6),
                PartPose.ZERO);
        rightLeg.addOrReplaceChild("exo_ring_r",
                CubeListBuilder.create().texOffs(32, 8).addBox(-3.0F, 11.5F, -3.0F, 6, 1, 6, new CubeDeformation(0.5F)),
                PartPose.ZERO);
        leftLeg.addOrReplaceChild("exo_ring_l",
                CubeListBuilder.create().texOffs(32, 8).mirror().addBox(-3.0F, 11.5F, -3.0F, 6, 1, 6, new CubeDeformation(0.5F)),
                PartPose.ZERO);
        body.addOrReplaceChild("exo_radiator",
                CubeListBuilder.create().texOffs(56, 16).addBox(-1.5F, 1.5F, 3.0F, 3, 6, 1),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32);
    }

    private static TechArmorModel modelFor(boolean inner) {
        if (inner) {
            if (cachedInner == null) {
                cachedInner = new TechArmorModel(
                        Minecraft.getInstance().getEntityModels().bakeLayer(INNER_LAYER), true, false);
            }
            return cachedInner;
        }
        if (cachedOuter == null) {
            cachedOuter = new TechArmorModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(OUTER_LAYER), false, false);
        }
        return cachedOuter;
    }

    private static TechArmorModel modelFor3D(boolean inner) {
        if (inner) {
            if (cachedInner3D == null) {
                cachedInner3D = new TechArmorModel(
                        Minecraft.getInstance().getEntityModels().bakeLayer(INNER_3D_LAYER), true, true);
            }
            return cachedInner3D;
        }
        if (cachedOuter3D == null) {
            cachedOuter3D = new TechArmorModel(
                    Minecraft.getInstance().getEntityModels().bakeLayer(OUTER_3D_LAYER), false, true);
        }
        return cachedOuter3D;
    }

    // ---- NeoForge Client Item Extensions ----

    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        IClientItemExtensions ext = new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(
                    LivingEntity livingEntity, ItemStack itemStack,
                    EquipmentSlot equipmentSlot, HumanoidModel<?> original) {
                if (!(itemStack.getItem() instanceof ItemEnergyArmorSC armor)) {
                    return original;
                }
                boolean inner = equipmentSlot == EquipmentSlot.LEGS;
                TechArmorModel model = com.sc.config.SCConfig.armor3dModels()
                        ? modelFor3D(inner)
                        : modelFor(inner);
                model.configureFor(armor.getSuit(), equipmentSlot);
                return model;
            }
        };
        for (var suitMap : SCContent7.ARMOR_PIECES.values()) {
            for (var pieceHolder : suitMap.values()) {
                event.registerItem(ext, pieceHolder.get());
            }
        }
    }

    // ---- Emissive Animated Glow Layer on PlayerRenderer + ArmorStandRenderer ----

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        // Reset cached baked models across F3+T resource reloads
        cachedOuter = null;
        cachedInner = null;
        cachedOuter3D = null;
        cachedInner3D = null;
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer pr = event.getSkin(skin);
            if (pr != null) {
                pr.addLayer(new ArmorGlowLayerSC(pr));
            }
        }
        for (EntityType<?> type : event.getEntityTypes()) {
            var r = event.getRenderer((EntityType) type);
            if (r instanceof LivingEntityRenderer ler && ler.getModel() instanceof HumanoidModel<?>) {
                ler.addLayer(new ArmorGlowLayerSC(ler));
            }
        }
    }

    // ---- Custom 3D HumanoidModel ----

    public static final class TechArmorModel extends HumanoidModel<LivingEntity> {
        private final boolean inner;
        private final boolean slim3D;
        private final Map<ArmorSuit, List<ModelPart>> suitParts = new EnumMap<>(ArmorSuit.class);

        public TechArmorModel(ModelPart root, boolean inner, boolean slim3D) {
            super(root);
            this.inner = inner;
            this.slim3D = slim3D;
            if (!slim3D) {
                if (inner) {
                    List<ModelPart> knees = List.of(
                            this.rightLeg.getChild("knee_r"),
                            this.leftLeg.getChild("knee_l"));
                    for (ArmorSuit s : ArmorSuit.values()) suitParts.put(s, knees);
                } else {
                    suitParts.put(ArmorSuit.NANO, List.of(
                            this.body.getChild("nano_pack"),
                            this.rightArm.getChild("nano_pad_r"),
                            this.leftArm.getChild("nano_pad_l"),
                            this.head.getChild("nano_lamp")));
                    suitParts.put(ArmorSuit.QUANTUM, List.of(
                            this.rightArm.getChild("q_pauldron_r"),
                            this.leftArm.getChild("q_pauldron_l"),
                            this.body.getChild("q_spine"),
                            this.head.getChild("q_ear_r"),
                            this.head.getChild("q_ear_l")));
                    List<ModelPart> exo = List.of(
                            this.rightArm.getChild("exo_orb_r"),
                            this.leftArm.getChild("exo_orb_l"),
                            this.head.getChild("exo_fins"),
                            this.rightLeg.getChild("exo_ring_r"),
                            this.leftLeg.getChild("exo_ring_l"),
                            this.body.getChild("exo_radiator"));
                    suitParts.put(ArmorSuit.EXO, exo);
                    suitParts.put(ArmorSuit.SINGULAR, exo);
                }
            }
        }

        public void configureFor(ArmorSuit suit, EquipmentSlot slot) {
            for (var entry : suitParts.entrySet()) {
                for (ModelPart p : entry.getValue()) p.visible = false;
            }
            List<ModelPart> own = suitParts.get(suit);
            if (own != null) {
                for (ModelPart p : own) p.visible = true;
            }
            this.head.visible = slot == EquipmentSlot.HEAD;
            this.hat.visible = false;
            this.body.visible = slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS;
            this.rightArm.visible = slot == EquipmentSlot.CHEST;
            this.leftArm.visible = slot == EquipmentSlot.CHEST;
            this.rightLeg.visible = slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
            this.leftLeg.visible = slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
        }

        @Override
        public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer,
                                   int packedLight, int packedOverlay, int color) {
            // In 3D Variant A2 mode, Armor3DRendererSC renders the complete slim-aware 3D suit & undersleeves;
            // emitting legacy 2D armor cubes here would bleed through 3D plates.
            if (this.slim3D) return;
            // NeoForge copies hat.visible from parent humanoid model right before rendering — force it OFF!
            this.hat.visible = false;
            super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, color);
        }
    }

    private record GlowSpec(ResourceLocation tex, boolean fullBright, int argb) {}

    private static GlowSpec resolveGlowSpec(
            ItemStack stack, ItemEnergyArmorSC armor, EquipmentSlot slot,
            LivingEntity entity, long time, boolean isMannequin
    ) {
        int layerNum = slot == EquipmentSlot.LEGS ? 2 : 1;
        String base = textureBase(stack);
        long maxEu = Math.max(1L, armor.getMaxEnergy(stack));
        float charge = (float) armor.getEnergy(stack) / (float) maxEu;
        boolean hasHe = armor.getGasMb(stack, "liquid_helium") > 0;
        boolean jammed = ItemEnergyArmorSC.isJammed(stack);
        int customRgb = ItemEnergyArmorSC.getGlowColorRgb(stack);

        String glowName;
        float r = 1.0F, g = 1.0F, b = 1.0F, alpha = 1.0F;
        boolean fullBright = true;

        if (jammed) {
            int n = (int) ((time * 7919L + entity.getId() * 131L + slot.ordinal() * 17L) % 23L);
            if (n == 0 || n == 7) {
                glowName = base + "_gloww_" + layerNum;
                r = 0.43F; g = 0.84F; b = 1.0F;
                alpha = n == 0 ? 1.0F : 0.55F;
            } else {
                glowName = base + "_glow_" + layerNum + "_0";
                r = g = b = 0.18F;
                fullBright = false;
            }
        } else if (!isMannequin && (charge <= 0.0F || !hasHe)) {
            // Empty EU or missing mandatory Liquid Helium -> slow warning red pulse
            glowName = base + "_glowred_" + layerNum;
            alpha = 0.35F + 0.35F * (float) Math.sin(time * 0.14);
        } else if (!isMannequin && ItemEnergyArmorSC.isOverheated(stack)) {
            glowName = base + "_glowred_" + layerNum;
            alpha = 0.55F + 0.40F * (float) Math.sin(time * 0.40);
        } else if (customRgb != 0) {
            glowName = base + "_gloww_" + layerNum;
            float breath = 0.85F + 0.15F * (float) Math.sin(time * 0.15);
            r = ((customRgb >> 16) & 0xFF) / 255.0F * breath;
            g = ((customRgb >> 8) & 0xFF) / 255.0F * breath;
            b = (customRgb & 0xFF) / 255.0F * breath;
        } else {
            int frame = (int) ((time / 3L) % GLOW_FRAMES);
            glowName = base + "_glow_" + layerNum + "_" + frame;
            float k = isMannequin ? 0.95F
                    : (charge < 0.15F
                    ? (((time * 7919L + entity.getId() * 31L) % 10L) < 4 ? 0.30F : 0.78F)
                    : (0.65F + 0.35F * charge));
            r = g = b = k;
        }

        if (!isMannequin && !jammed && hasHe && charge > 0F
                && !ItemEnergyArmorSC.isOverheated(stack) && allToggleableChipsOff(stack)) {
            fullBright = false;
            r *= 0.25F; g *= 0.25F; b *= 0.25F;
        }

        int argb = FastColor.ARGB32.color(
                Math.clamp(Math.round(alpha * 255.0F), 10, 255),
                Math.clamp(Math.round(r * 255.0F), 0, 255),
                Math.clamp(Math.round(g * 255.0F), 0, 255),
                Math.clamp(Math.round(b * 255.0F), 0, 255));
        return new GlowSpec(armorTex(glowName), fullBright, argb);
    }

    private static boolean allToggleableChipsOff(ItemStack stack) {
        List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(stack);
        boolean anyToggleable = false;
        for (ArmorChipKind c : chips) {
            if (c.toggleable()) {
                anyToggleable = true;
                if (!ItemEnergyArmorSC.isChipDisabled(stack, c)) return false;
            }
        }
        return anyToggleable;
    }

    /**
     * Renders the worn Silicon Age armor sleeve & glove over a first-person player arm anchored at the fist.
     * Hides bulky shoulder pauldrons/orbs in first person to keep sightlines clean.
     * Uses strict sequential MultiBufferSource passes (base -> emissive glow).
     */
    public static void renderFirstPersonArmorArm(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            AbstractClientPlayer player, HumanoidArm arm, boolean slim, ModelPart srcArm
    ) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty() || !(chest.getItem() instanceof ItemEnergyArmorSC armor)) return;

        boolean use3D = com.sc.config.SCConfig.armor3dModels();
        TechArmorModel model = use3D ? modelFor3D(false) : modelFor(false);
        ModelPart armPart = (arm == HumanoidArm.RIGHT) ? model.rightArm : model.leftArm;
        PartPose saved = armPart.storePose();

        model.configureFor(armor.getSuit(), EquipmentSlot.CHEST);
        if (!use3D) {
            // Hide shoulder bulk in first-person view so only the armored forearm & glove render
            for (String child : new String[]{"nano_pad_r", "nano_pad_l", "q_pauldron_r", "q_pauldron_l", "exo_orb_r", "exo_orb_l"}) {
                if (armPart.hasChild(child)) {
                    armPart.getChild(child).visible = false;
                }
            }
        }

        poseStack.pushPose();
        try {
            if (srcArm != null) {
                srcArm.translateAndRotate(poseStack);
            }
            armPart.loadPose(PartPose.ZERO);
            armPart.visible = true;

            if (use3D) {
                // Slim-aware 3D undersleeve + gauntlet & orbital wrist ring (no oversized legacy 2D sleeve)
                Armor3DRendererSC.renderFirstPersonArm(poseStack, buffer, packedLight, player, arm, slim, chest, armor);
            } else {
                if (slim) {
                    poseStack.translate((arm == HumanoidArm.RIGHT ? 0.5F : -0.5F) / 16.0F, 0.0F, 0.0F);
                }
                // Pass 1: base armor sleeve texture
                VertexConsumer baseVc = buffer.getBuffer(RenderType.armorCutoutNoCull(baseLayerTexture(chest, false)));
                armPart.render(poseStack, baseVc, packedLight, OverlayTexture.NO_OVERLAY);
                if (chest.hasFoil()) {
                    armPart.render(poseStack, buffer.getBuffer(RenderType.armorEntityGlint()),
                            packedLight, OverlayTexture.NO_OVERLAY);
                }

                // Pass 2: live animated glow layer
                long time = player.level() != null ? player.level().getGameTime() : 0L;
                GlowSpec spec = resolveGlowSpec(chest, armor, EquipmentSlot.CHEST, player, time, false);
                RenderType glowRt = spec.fullBright()
                        ? RenderType.entityTranslucentEmissive(spec.tex())
                        : RenderType.armorCutoutNoCull(spec.tex());
                VertexConsumer glowVc = buffer.getBuffer(glowRt);
                armPart.render(poseStack, glowVc,
                        spec.fullBright() ? LightTexture.FULL_BRIGHT : packedLight,
                        OverlayTexture.NO_OVERLAY, spec.argb());
            }
        } finally {
            armPart.loadPose(saved);
            model.configureFor(armor.getSuit(), EquipmentSlot.CHEST);
            poseStack.popPose();
        }
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = SiliconAgeMod.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class FirstPersonEmptyArmHook {
        private FirstPersonEmptyArmHook() {}

        @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
        public static void onRenderArm(net.neoforged.neoforge.client.event.RenderArmEvent event) {
            AbstractClientPlayer player = event.getPlayer();
            ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
            if (chest.isEmpty() || !(chest.getItem() instanceof ItemEnergyArmorSC)) return;
            if (player.isInvisible()) return;

            HumanoidArm arm = event.getArm();
            boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
            var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
            if (!(renderer instanceof PlayerRenderer pr)) return;

            event.setCanceled(true);
            var pm = pr.getModel();
            pm.setAllVisible(true);
            pm.rightArmPose = HumanoidModel.ArmPose.EMPTY;
            pm.leftArmPose = HumanoidModel.ArmPose.EMPTY;
            pm.attackTime = 0.0F;
            pm.crouching = false;
            pm.swimAmount = 0.0F;
            pm.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            ModelPart srcArm = (arm == HumanoidArm.RIGHT) ? pm.rightArm : pm.leftArm;
            ModelPart srcSleeve = (arm == HumanoidArm.RIGHT) ? pm.rightSleeve : pm.leftSleeve;
            srcArm.xRot = 0.0F;
            srcArm.yRot = 0.0F;
            srcArm.zRot = 0.0F;
            srcSleeve.xRot = 0.0F;
            srcSleeve.yRot = 0.0F;
            srcSleeve.zRot = 0.0F;

            // In 2D mode, draw vanilla bare arm + sleeve underneath; in 3D mode, the 3D gauntlet + undersleeve
            // fully encloses the arm so skipping vanilla hand avoids overdraw and rightSleeve bleed-through.
            if (!com.sc.config.SCConfig.armor3dModels()) {
                ResourceLocation skinTex = player.getSkin().texture();
                srcArm.render(event.getPoseStack(),
                        event.getMultiBufferSource().getBuffer(RenderType.entitySolid(skinTex)),
                        event.getPackedLight(), OverlayTexture.NO_OVERLAY);
                net.minecraft.world.entity.player.PlayerModelPart sleevePart = (arm == HumanoidArm.RIGHT)
                        ? net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE
                        : net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE;
                if (player.isModelPartShown(sleevePart)) {
                    srcSleeve.render(event.getPoseStack(),
                            event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(skinTex)),
                            event.getPackedLight(), OverlayTexture.NO_OVERLAY);
                }
            }

            renderFirstPersonArmorArm(event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight(), player, arm, slim, srcArm);
        }
    }

    // ---- Shader-Safe Full-Bright Animated Glow RenderLayer ----

    public static final class ArmorGlowLayerSC<T extends LivingEntity, M extends HumanoidModel<T>>
            extends RenderLayer<T, M> {

        private static final EquipmentSlot[] SLOTS = {
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };

        public ArmorGlowLayerSC(RenderLayerParent<T, M> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                           T entity, float limbSwing, float limbSwingAmount, float partialTick,
                           float ageInTicks, float netHeadYaw, float headPitch) {
            if (com.sc.config.SCConfig.armor3dModels()) {
                Armor3DRendererSC.renderAllEquipped(
                        poseStack, bufferSource, packedLight, entity, this.getParentModel(), partialTick);
                return;
            }
            long time = entity.level() != null ? entity.level().getGameTime() : 0L;
            boolean isMannequin = (entity instanceof ArmorStand)
                    && !entity.getTags().contains(Armor3DRendererSC.LIVE_HUD_TAG);

            for (EquipmentSlot slot : SLOTS) {
                ItemStack stack = entity.getItemBySlot(slot);
                if (stack.isEmpty() || !(stack.getItem() instanceof ItemEnergyArmorSC armor)) continue;

                boolean inner = slot == EquipmentSlot.LEGS;
                TechArmorModel model = modelFor(inner);

                // Copy live pose from parent humanoid model
                this.getParentModel().copyPropertiesTo((HumanoidModel) model);
                model.configureFor(armor.getSuit(), slot);

                GlowSpec spec = resolveGlowSpec(stack, armor, slot, entity, time, isMannequin);
                RenderType rt = spec.fullBright()
                        ? RenderType.entityTranslucentEmissive(spec.tex())
                        : RenderType.armorCutoutNoCull(spec.tex());
                VertexConsumer vc = bufferSource.getBuffer(rt);
                model.renderToBuffer(poseStack, vc,
                        spec.fullBright() ? LightTexture.FULL_BRIGHT : packedLight,
                        OverlayTexture.NO_OVERLAY, spec.argb());
            }
        }
    }
}
