package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.machine.PlantKind;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 3D roof superstructure renderer for the formed MV Ore Processing Plant (Variant 3):
 * renders the industrial exhaust hood, central roof duct bridge, rear intake cap,
 * and tall riveted smokestack chimney directly on top of the 5x3x5 roof.
 * Pure PoseStack + RenderType.entitySolid, shader-compatible.
 */
public final class FactoryStructureRendererSC implements BlockEntityRenderer<BlockEntityFactoryControllerSC> {

    private static final ResourceLocation TEX_METAL =
            SiliconAgeMod.id("textures/block/factory_roof_metal.png");
    private static final ResourceLocation TEX_VENT =
            SiliconAgeMod.id("textures/block/factory_vent.png");
    private static final ResourceLocation TEX_DARK =
            SiliconAgeMod.id("textures/block/factory_ctm/factory/roof_0.png");

    private static final ResourceLocation TEX_ADV_METAL =
            SiliconAgeMod.id("textures/block/factory_adv_roof_metal.png");
    private static final ResourceLocation TEX_ADV_VENT =
            SiliconAgeMod.id("textures/block/factory_adv_vent.png");
    private static final ResourceLocation TEX_ADV_DARK =
            SiliconAgeMod.id("textures/block/factory_ctm/factory_adv/roof_0.png");

    private static final ResourceLocation TEX_CHEM_VESSEL =
            SiliconAgeMod.id("textures/block/factory_chem_vessel.png");
    private static final ResourceLocation TEX_CHEM_COPPER =
            SiliconAgeMod.id("textures/block/factory_chem_copper.png");
    private static final ResourceLocation TEX_CHEM_VENT =
            SiliconAgeMod.id("textures/block/factory_chem_vent.png");
    private static final ResourceLocation TEX_CHEM_DARK =
            SiliconAgeMod.id("textures/block/factory_ctm/factory_chem/roof_0.png");

    private static final ResourceLocation TEX_ELEC_HEPA =
            SiliconAgeMod.id("textures/block/factory_elec_hepa.png");
    private static final ResourceLocation TEX_ELEC_DUCT =
            SiliconAgeMod.id("textures/block/factory_elec_duct.png");
    private static final ResourceLocation TEX_ELEC_RAD =
            SiliconAgeMod.id("textures/block/factory_elec_radiator.png");
    private static final ResourceLocation TEX_ELEC_DARK =
            SiliconAgeMod.id("textures/block/factory_ctm/factory_elec/roof_0.png");

    private static final ResourceLocation TEX_EADV_CRYO =
            SiliconAgeMod.id("textures/block/factory_elec_adv_cryo.png");
    private static final ResourceLocation TEX_EADV_DUCT =
            SiliconAgeMod.id("textures/block/factory_elec_adv_duct.png");
    private static final ResourceLocation TEX_EADV_RAD =
            SiliconAgeMod.id("textures/block/factory_elec_adv_radiator.png");
    private static final ResourceLocation TEX_EADV_VENT =
            SiliconAgeMod.id("textures/block/factory_elec_adv_vent.png");
    private static final ResourceLocation TEX_EADV_LED =
            SiliconAgeMod.id("textures/block/factory_elec_adv_led.png");
    private static final ResourceLocation TEX_EADV_DARK =
            SiliconAgeMod.id("textures/block/factory_ctm/factory_elec_adv/wall_0.png");

    private static final ResourceLocation TEX_CADV_PIPE_ON =
            SiliconAgeMod.id("textures/block/factory_chem_adv_pipe_on.png");
    private static final ResourceLocation TEX_CADV_PIPE_OFF =
            SiliconAgeMod.id("textures/block/factory_chem_adv_pipe_off.png");
    private static final ResourceLocation TEX_CADV_CONDENSER =
            SiliconAgeMod.id("textures/block/factory_chem_adv_condenser.png");
    private static final ResourceLocation TEX_CADV_SCRUBBER_ON =
            SiliconAgeMod.id("textures/block/factory_chem_adv_scrubber_on.png");
    private static final ResourceLocation TEX_CADV_SCRUBBER_OFF =
            SiliconAgeMod.id("textures/block/factory_chem_adv_scrubber_off.png");
    private static final ResourceLocation TEX_CADV_TRUSS =
            SiliconAgeMod.id("textures/block/factory_chem_adv_truss.png");
    private static final ResourceLocation TEX_CADV_SILVER =
            SiliconAgeMod.id("textures/block/factory_ctm/factory_chem_adv/roof_15.png");

    public FactoryStructureRendererSC(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntityFactoryControllerSC be) {
        BlockPos p = be.getBlockPos();
        if (be.isFormed()) {
            BlockPos o = be.getBoxOrigin();
            int side = be.getPlantKind().footprintSide();
            int h = Math.max(3, be.getFormedHeight());
            return new AABB(o.getX() - 1, o.getY(), o.getZ() - 1,
                    o.getX() + side + 1, o.getY() + h + 3, o.getZ() + side + 1);
        }
        return new AABB(p).inflate(5.0);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public void render(
            BlockEntityFactoryControllerSC be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay
    ) {
        PlantKind kind = be.getPlantKind();
        if ((kind != PlantKind.ORES && kind != PlantKind.ORES_ADV
                && kind != PlantKind.CHEMISTRY && kind != PlantKind.CHEMISTRY_ADV
                && kind != PlantKind.ELECTRONICS && kind != PlantKind.ELECTRONICS_ADV) || !be.isFormed()) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        BlockPos ctrl = be.getBlockPos();
        BlockPos origin = be.getBoxOrigin();
        int side = kind.footprintSide();
        int h = Math.max(3, be.getFormedHeight());

        // Roof center in local coordinates relative to the controller block (works for H = 3, 4, 5!)
        double cx = (origin.getX() + side * 0.5) - ctrl.getX();
        double cy = (origin.getY() + h) - ctrl.getY();
        double cz = (origin.getZ() + side * 0.5) - ctrl.getZ();

        Direction facing = be.getBlockState().hasProperty(BlockFactoryPartSC.FACING)
                ? be.getBlockState().getValue(BlockFactoryPartSC.FACING)
                : Direction.NORTH;
        float rotY = switch (facing) {
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            case EAST -> -90.0F;
            default -> 0.0F;
        };

        BlockPos roofSample = origin.offset(side / 2, h, side / 2);
        int roofLight = LevelRenderer.getLightColor(level, roofSample);

        pose.pushPose();
        try {
            pose.translate(cx, cy, cz);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(rotY));

            if (kind == PlantKind.ORES) {
                renderOresRoof(pose, buffers, roofLight);
            } else if (kind == PlantKind.ORES_ADV) {
                renderOresAdvRoof(pose, buffers, roofLight);
            } else if (kind == PlantKind.CHEMISTRY) {
                renderChemRoof(pose, buffers, roofLight);
            } else if (kind == PlantKind.CHEMISTRY_ADV) {
                boolean active = be.getBlockState().hasProperty(BlockFactoryPartSC.LOOK)
                        && be.getBlockState().getValue(BlockFactoryPartSC.LOOK) == 1;
                renderChemAdvRoof(pose, buffers, roofLight, active);
            } else if (kind == PlantKind.ELECTRONICS) {
                renderElecRoof(pose, buffers, roofLight);
            } else {
                boolean active = be.getBlockState().hasProperty(BlockFactoryPartSC.LOOK)
                        && be.getBlockState().getValue(BlockFactoryPartSC.LOOK) == 1;
                renderElecAdvRoof(pose, buffers, roofLight, active);
            }
        } finally {
            pose.popPose();
        }
    }

    private static void renderOresRoof(PoseStack pose, MultiBufferSource buffers, int roofLight) {
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
        // 1. Left Industrial Exhaust Hood (matching Variant 3 top-left)
        drawBox(pose, metal, -1.55F, 0.00F, -0.70F, -0.75F, 0.36F, 0.10F, roofLight);
        drawBox(pose, metal, -1.78F, 0.36F, -0.92F, -0.52F, 0.54F, 0.32F, roofLight);
        drawBox(pose, metal, -1.62F, 0.54F, -0.76F, -0.68F, 0.72F, 0.16F, roofLight);
        drawBox(pose, metal, -1.42F, 0.72F, -0.56F, -0.88F, 0.84F, -0.04F, roofLight);

        // 2. Central Overhead Duct Bridge
        drawBox(pose, metal, -0.65F, 0.00F, -0.55F, -0.30F, 0.42F, 0.15F, roofLight);
        drawBox(pose, metal,  0.30F, 0.00F, -0.55F,  0.65F, 0.42F, 0.15F, roofLight);
        drawBox(pose, metal, -0.72F, 0.24F, -0.48F,  0.72F, 0.54F, 0.08F, roofLight);

        // 3. Tall Riveted Smokestack Chimney
        drawBox(pose, metal,  0.86F, 0.00F, -0.68F,  1.54F, 0.20F, 0.00F, roofLight);
        drawBox(pose, metal,  0.96F, 0.20F, -0.58F,  1.44F, 1.24F, -0.10F, roofLight);
        drawBox(pose, metal,  0.90F, 1.24F, -0.64F,  1.50F, 1.40F, -0.04F, roofLight);

        // 4. Rear Low Vent Cap / Exhaust Dome
        drawBox(pose, metal, -0.55F, 0.00F,  0.55F,  0.55F, 0.26F, 1.45F, roofLight);
        drawBox(pose, metal, -0.42F, 0.26F,  0.68F,  0.42F, 0.40F, 1.32F, roofLight);

        VertexConsumer vent = buffers.getBuffer(RenderType.entitySolid(TEX_VENT));
        drawBox(pose, vent, -0.46F, 0.04F,  0.53F,  0.46F, 0.22F, 1.47F, roofLight);

        VertexConsumer dark = buffers.getBuffer(RenderType.entitySolid(TEX_DARK));
        drawBox(pose, dark,  1.04F, 1.38F, -0.50F,  1.36F, 1.42F, -0.18F, roofLight);
    }

    /**
     * 3D rooftop assembly for HV Improved Ore Processing Plant (Variant 3, 7x3/4/5x7):
     * twin tall riveted chimneys on left, dual curved industrial exhaust ducts in center,
     * rear pressure stack, and right-side HV louver chiller/receiver unit.
     */
    private static void renderOresAdvRoof(PoseStack pose, MultiBufferSource buffers, int roofLight) {
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_ADV_METAL));

        // 1. Twin tall HV smokestacks on left-rear (-2.05 and -1.25 X, -0.85 Z)
        // Base plinth linking both chimneys
        drawBox(pose, metal, -2.55F, 0.00F, -1.35F, -0.75F, 0.34F, -0.35F, roofLight);
        // Tall primary chimney
        drawBox(pose, metal, -2.32F, 0.34F, -1.12F, -1.78F, 1.66F, -0.58F, roofLight);
        drawBox(pose, metal, -2.38F, 1.66F, -1.18F, -1.72F, 1.84F, -0.52F, roofLight);
        // Secondary chimney slightly lower
        drawBox(pose, metal, -1.50F, 0.34F, -1.10F, -1.00F, 1.46F, -0.60F, roofLight);
        drawBox(pose, metal, -1.56F, 1.46F, -1.16F, -0.94F, 1.64F, -0.54F, roofLight);

        // 2. Dual arched exhaust ducts in center (signature silhouette of adv_ctm_v3!)
        for (float dx : new float[]{-0.45F, 0.50F}) {
            drawBox(pose, metal, dx - 0.36F, 0.00F, -0.95F, dx + 0.36F, 0.65F, -0.25F, roofLight);
            drawBox(pose, metal, dx - 0.34F, 0.65F, -0.85F, dx + 0.34F, 1.02F,  0.15F, roofLight);
            drawBox(pose, metal, dx - 0.36F, 0.35F,  0.00F, dx + 0.36F, 0.88F,  0.58F, roofLight);
            drawBox(pose, metal, dx - 0.36F, 0.00F,  0.22F, dx + 0.36F, 0.45F,  0.76F, roofLight);
        }
        // Horizontal collector manifold connecting ducts to rear vent
        drawBox(pose, metal, -0.95F, 0.14F,  0.45F,  1.65F, 0.56F,  0.95F, roofLight);

        // 3. Rear-right secondary flue stack
        drawBox(pose, metal,  1.25F, 0.00F, -1.25F,  1.75F, 0.96F, -0.75F, roofLight);
        drawBox(pose, metal,  1.20F, 0.96F, -1.30F,  1.80F, 1.12F, -0.70F, roofLight);

        // 4. Right-side HV louver chiller / exhaust cabinet
        drawBox(pose, metal,  1.45F, 0.00F,  0.05F,  2.55F, 0.68F,  1.35F, roofLight);
        drawBox(pose, metal,  1.58F, 0.68F,  0.18F,  2.42F, 0.84F,  1.22F, roofLight);

        // 5. Front-left low gas receiver drum
        drawBox(pose, metal, -2.35F, 0.00F,  0.55F, -1.15F, 0.52F,  1.45F, roofLight);

        // Louver vents on roof cabinets
        VertexConsumer vent = buffers.getBuffer(RenderType.entitySolid(TEX_ADV_VENT));
        drawBox(pose, vent,  1.43F, 0.08F,  0.20F,  2.57F, 0.58F,  1.20F, roofLight);
        drawBox(pose, vent, -2.25F, 0.08F,  0.53F, -1.25F, 0.44F,  1.47F, roofLight);

        // Dark flue bores inside chimneys
        VertexConsumer dark = buffers.getBuffer(RenderType.entitySolid(TEX_ADV_DARK));
        drawBox(pose, dark, -2.24F, 1.82F, -1.04F, -1.86F, 1.86F, -0.66F, roofLight);
        drawBox(pose, dark, -1.42F, 1.62F, -1.02F, -1.08F, 1.66F, -0.68F, roofLight);
        drawBox(pose, dark,  1.33F, 1.10F, -1.17F,  1.67F, 1.14F, -0.83F, roofLight);
    }

    /**
     * 3D rooftop assembly for HV Chemical Plant (Variant 2, 5x3x5):
     * pale mint-steel spherical gas holder on 4 dark legs with copper equatorial rings,
     * copper overhead pipe bridge, horizontal condenser/chiller drum, and tall distillation tower.
     */
    private static void renderChemRoof(PoseStack pose, MultiBufferSource buffers, int roofLight) {
        VertexConsumer vessel = buffers.getBuffer(RenderType.entitySolid(TEX_CHEM_VESSEL));
        VertexConsumer copper = buffers.getBuffer(RenderType.entitySolid(TEX_CHEM_COPPER));
        VertexConsumer vent = buffers.getBuffer(RenderType.entitySolid(TEX_CHEM_VENT));
        VertexConsumer dark = buffers.getBuffer(RenderType.entitySolid(TEX_CHEM_DARK));

        // 1. Left-rear Spherical Gas Holder (3-tier chamfered sphere silhouette, -1.55..-0.45 X, -1.25..-0.15 Z)
        // 4 dark steel support legs
        drawBox(pose, dark, -1.42F, 0.00F, -1.12F, -1.26F, 0.42F, -0.96F, roofLight);
        drawBox(pose, dark, -0.74F, 0.00F, -1.12F, -0.58F, 0.42F, -0.96F, roofLight);
        drawBox(pose, dark, -1.42F, 0.00F, -0.44F, -1.26F, 0.42F, -0.28F, roofLight);
        drawBox(pose, dark, -0.74F, 0.00F, -0.44F, -0.58F, 0.42F, -0.28F, roofLight);
        // Chamfered mint-steel gas sphere
        drawBox(pose, vessel, -1.36F, 0.24F, -1.06F, -0.64F, 1.24F, -0.34F, roofLight);
        drawBox(pose, vessel, -1.52F, 0.40F, -1.22F, -0.48F, 1.08F, -0.18F, roofLight);
        drawBox(pose, vessel, -1.24F, 1.24F, -0.94F, -0.76F, 1.38F, -0.46F, roofLight);
        // Copper equatorial pressure band + top pressure relief dome
        drawBox(pose, copper, -1.56F, 0.68F, -1.26F, -0.44F, 0.80F, -0.14F, roofLight);
        drawBox(pose, copper, -1.10F, 1.38F, -0.80F, -0.90F, 1.54F, -0.60F, roofLight);

        // 2. Central Copper Overhead Pipe Bridge (gas holder -> condenser -> distillation tower)
        drawBox(pose, copper, -0.48F, 0.72F, -0.82F,  0.98F, 0.88F, -0.66F, roofLight);
        drawBox(pose, copper, -0.48F, 0.48F, -0.56F,  0.98F, 0.60F, -0.44F, roofLight);
        // Vertical riser legs supporting the pipe bridge
        drawBox(pose, dark,   -0.06F, 0.00F, -0.86F,  0.10F, 0.90F, -0.40F, roofLight);
        drawBox(pose, dark,    0.44F, 0.00F, -0.86F,  0.60F, 0.90F, -0.40F, roofLight);

        // 3. Front-center Horizontal Condenser / Heat-Exchanger Drum + Chiller Box
        drawBox(pose, dark,   -0.46F, 0.00F,  0.34F,  0.64F, 0.16F,  1.06F, roofLight);
        drawBox(pose, vessel, -0.42F, 0.16F,  0.40F,  0.60F, 0.62F,  1.00F, roofLight);
        drawBox(pose, copper, -0.26F, 0.14F,  0.38F, -0.16F, 0.64F,  1.02F, roofLight);
        drawBox(pose, copper,  0.34F, 0.14F,  0.38F,  0.44F, 0.64F,  1.02F, roofLight);
        // Copper feed pipe from condenser back to overhead manifold
        drawBox(pose, copper,  0.04F, 0.62F, -0.50F,  0.18F, 0.74F,  0.66F, roofLight);
        // Front-left compact louver vent unit
        drawBox(pose, dark,   -1.45F, 0.00F,  0.35F, -0.75F, 0.42F,  1.15F, roofLight);
        drawBox(pose, vent,   -1.47F, 0.06F,  0.42F, -0.73F, 0.36F,  1.08F, roofLight);

        // 4. Right-rear Tall Distillation Column / Rectification Tower (+1.28 X, -0.80 Z)
        drawBox(pose, dark,    0.88F, 0.00F, -1.20F,  1.68F, 0.24F, -0.40F, roofLight);
        drawBox(pose, vessel,  0.96F, 0.24F, -1.12F,  1.60F, 1.62F, -0.48F, roofLight);
        // 3 Copper rectification flange rings
        drawBox(pose, copper,  0.92F, 0.56F, -1.16F,  1.64F, 0.66F, -0.44F, roofLight);
        drawBox(pose, copper,  0.92F, 1.02F, -1.16F,  1.64F, 1.12F, -0.44F, roofLight);
        drawBox(pose, copper,  0.92F, 1.48F, -1.16F,  1.64F, 1.60F, -0.44F, roofLight);
        // Top vapor cap & dark flue bore (matches animateTick steam coordinates +1.28 X, -0.80 Z!)
        drawBox(pose, vessel,  1.04F, 1.62F, -1.04F,  1.52F, 1.78F, -0.56F, roofLight);
        drawBox(pose, dark,    1.12F, 1.76F, -0.96F,  1.44F, 1.82F, -0.64F, roofLight);
        // Side maintenance service rail
        drawBox(pose, dark,    1.60F, 0.24F, -0.88F,  1.70F, 1.56F, -0.72F, roofLight);
    }

    /**
     * 3D rooftop assembly for HV Electronics Cleanroom Fab (Variant 1, 5x3x5):
     * twin pearl-white rectangular HEPA air-handler filter units, brushed aluminum cleanroom
     * overhead intake/exhaust ducts, and a finned chilled-water radiator cooling rack.
     */
    private static void renderElecRoof(PoseStack pose, MultiBufferSource buffers, int roofLight) {
        VertexConsumer hepa = buffers.getBuffer(RenderType.entitySolid(TEX_ELEC_HEPA));
        VertexConsumer duct = buffers.getBuffer(RenderType.entitySolid(TEX_ELEC_DUCT));
        VertexConsumer rad = buffers.getBuffer(RenderType.entitySolid(TEX_ELEC_RAD));
        VertexConsumer dark = buffers.getBuffer(RenderType.entitySolid(TEX_ELEC_DARK));

        // 1. Twin Pearl-White HEPA Air-Handler Units (left-rear & right-rear)
        for (float hx : new float[]{-1.08F, 1.08F}) {
            drawBox(pose, dark, hx - 0.56F, 0.00F, -1.24F, hx + 0.56F, 0.14F, -0.26F, roofLight);
            drawBox(pose, hepa, hx - 0.52F, 0.14F, -1.20F, hx + 0.52F, 0.82F, -0.30F, roofLight);
            drawBox(pose, dark, hx - 0.56F, 0.82F, -1.24F, hx + 0.56F, 0.90F, -0.26F, roofLight);
            // Louver intake face
            drawBox(pose, rad,  hx - 0.40F, 0.24F, -1.22F, hx + 0.40F, 0.72F, -0.28F, roofLight);
        }

        // 2. Central Brushed-Aluminum Cleanroom Air Duct Bridge & Plenums
        drawBox(pose, duct, -0.56F, 0.36F, -0.92F,  0.56F, 0.72F, -0.58F, roofLight);
        drawBox(pose, dark, -0.18F, 0.00F, -0.96F,  0.18F, 0.76F, -0.54F, roofLight);
        // Forward supply duct branching to central chilled-water unit
        drawBox(pose, duct, -0.24F, 0.24F, -0.58F,  0.24F, 0.56F,  0.48F, roofLight);
        drawBox(pose, dark, -0.28F, 0.22F, -0.12F,  0.28F, 0.58F, -0.02F, roofLight);

        // 3. Front-center Finned Chilled-Water Cooling Rack / Radiator Manifold
        drawBox(pose, dark, -1.16F, 0.00F,  0.42F,  1.16F, 0.14F,  1.24F, roofLight);
        drawBox(pose, hepa, -1.10F, 0.14F,  0.48F,  1.10F, 0.54F,  1.18F, roofLight);
        drawBox(pose, rad,  -1.02F, 0.18F,  0.45F,  1.02F, 0.48F,  1.21F, roofLight);
        // Twin circular-style fan shrouds on top of chiller rack
        drawBox(pose, dark, -0.78F, 0.54F,  0.56F, -0.22F, 0.68F,  1.10F, roofLight);
        drawBox(pose, dark,  0.22F, 0.54F,  0.56F,  0.78F, 0.68F,  1.10F, roofLight);
        drawBox(pose, duct, -0.68F, 0.66F,  0.66F, -0.32F, 0.72F,  1.00F, roofLight);
        drawBox(pose, duct,  0.32F, 0.66F,  0.66F,  0.68F, 0.72F,  1.00F, roofLight);
    }

    /**
     * 3D rooftop assembly for EV Improved Electronics Mega-Fab (Variant 2, 7x3/4/5x7):
     * 4 raised heavy dark-graphite corner turret caps, twin sculpted finned cryo-radiator banks
     * with elbow exhaust ducts, central HEPA cleanroom air-scrubber unit, dual rear exhaust stacks,
     * and glowing sapphire-cyan manifold indicator when running.
     */
    private static void renderElecAdvRoof(PoseStack pose, MultiBufferSource buffers, int roofLight, boolean active) {
        VertexConsumer cryo = buffers.getBuffer(RenderType.entitySolid(TEX_EADV_CRYO));
        VertexConsumer duct = buffers.getBuffer(RenderType.entitySolid(TEX_EADV_DUCT));
        VertexConsumer rad = buffers.getBuffer(RenderType.entitySolid(TEX_EADV_RAD));
        VertexConsumer vent = buffers.getBuffer(RenderType.entitySolid(TEX_EADV_VENT));
        VertexConsumer dark = buffers.getBuffer(RenderType.entitySolid(TEX_EADV_DARK));

        // 1. 4 Raised Heavy Dark-Graphite Corner Pillar Caps (signature silhouette of Variant 2!)
        for (float cx : new float[]{-3.00F, 3.00F}) {
            for (float cz : new float[]{-3.00F, 3.00F}) {
                drawBox(pose, dark, cx - 0.48F, 0.00F, cz - 0.48F, cx + 0.48F, 0.28F, cz + 0.48F, roofLight);
                drawBox(pose, duct, cx - 0.36F, 0.28F, cz - 0.36F, cx + 0.36F, 0.36F, cz + 0.36F, roofLight);
            }
        }

        // 2. Twin Sculpted 3D Finned Cryo-Radiator Banks (left-rear & front-right of 7x7 roof)
        float[][] bankCoords = {
                {-2.15F, -1.95F, -0.35F, 0.35F},
                { 0.35F, -0.35F,  2.15F, 1.95F}
        };
        for (float[] b : bankCoords) {
            float x0 = b[0], z0 = b[1], x1 = b[2], z1 = b[3];
            // Heavy dark foundation plinth + silver cryo housing
            drawBox(pose, dark, x0 - 0.08F, 0.00F, z0 - 0.08F, x1 + 0.08F, 0.16F, z1 + 0.08F, roofLight);
            drawBox(pose, cryo, x0, 0.16F, z0, x1, 0.68F, z1, roofLight);
            // 7 individual 3D sculpted radiator cooling fins on top of the bank
            int fins = 7;
            float spanZ = (z1 - z0) - 0.24F;
            for (int f = 0; f < fins; f++) {
                float fz0 = z0 + 0.12F + (spanZ * f / fins);
                float fz1 = fz0 + (spanZ / fins) * 0.52F;
                drawBox(pose, rad, x0 + 0.10F, 0.68F, fz0, x1 - 0.10F, 1.04F, fz1, roofLight);
            }
            // Curved silver elbow intake/exhaust ducts flanking the bank
            for (float dz : new float[]{z0 + 0.42F, (z0 + z1) * 0.5F, z1 - 0.42F}) {
                float sideX = x0 < 0 ? x0 - 0.36F : x1;
                drawBox(pose, duct, sideX, 0.00F, dz - 0.16F, sideX + 0.36F, 0.48F, dz + 0.16F, roofLight);
                drawBox(pose, dark, sideX - 0.02F, 0.44F, dz - 0.18F, sideX + 0.38F, 0.52F, dz + 0.18F, roofLight);
            }
        }

        // 3. Central HEPA Cleanroom Air-Scrubber Unit linking both cryo banks
        drawBox(pose, dark, -0.82F, 0.00F, -1.65F,  0.82F, 0.18F,  1.65F, roofLight);
        drawBox(pose, cryo, -0.72F, 0.18F, -1.45F,  0.72F, 0.78F,  1.45F, roofLight);
        drawBox(pose, vent, -0.62F, 0.26F, -1.48F,  0.62F, 0.70F,  1.48F, roofLight);
        drawBox(pose, vent, -0.58F, 0.78F, -1.25F,  0.58F, 0.84F,  1.25F, roofLight);
        // Overhead transverse cleanroom plenum duct bridge
        drawBox(pose, duct, -1.30F, 0.32F, -0.26F,  1.30F, 0.64F,  0.26F, roofLight);

        // 4. Dual Cleanroom Exhaust Stacks on far left-front & right-rear corners
        drawBox(pose, dark, -2.35F, 0.00F,  1.25F, -1.65F, 0.24F,  1.95F, roofLight);
        drawBox(pose, duct, -2.26F, 0.24F,  1.34F, -1.74F, 0.96F,  1.86F, roofLight);
        drawBox(pose, dark, -2.18F, 0.94F,  1.42F, -1.82F, 1.00F,  1.78F, roofLight);

        drawBox(pose, dark,  1.65F, 0.00F, -1.95F,  2.35F, 0.24F, -1.25F, roofLight);
        drawBox(pose, duct,  1.74F, 0.24F, -1.86F,  2.26F, 0.96F, -1.34F, roofLight);
        drawBox(pose, dark,  1.82F, 0.94F, -1.78F,  2.18F, 1.00F, -1.42F, roofLight);

        // 5. Glowing Sapphire-Cyan Roof Telemetry Strip (fullbright when active!)
        int ledLight = active ? 0x00F000F0 : roofLight;
        VertexConsumer led = buffers.getBuffer(RenderType.entitySolid(active ? TEX_EADV_LED : TEX_EADV_DARK));
        drawBox(pose, led, -0.56F, 0.56F,  1.45F,  0.56F, 0.68F,  1.50F, ledLight);
        drawBox(pose, led, -0.56F, 0.56F, -1.50F,  0.56F, 0.68F, -1.45F, ledLight);
    }

    /**
     * 3D roof superstructure for the EV Improved Chemical Plant (Variant 3: Silver-Cobalt Reactor Complex):
     * perimeter glowing lime-emerald reagent pipe loop with cobalt clamps, industrial condenser fan-exchanger bank,
     * and twin metallic chemical exhaust scrubbers with cyan-emerald status bands. Adapts automatically to H=3/4/5.
     */
    private static void renderChemAdvRoof(PoseStack pose, MultiBufferSource buffers, int roofLight, boolean active) {
        int glowLight = active ? 0x00F000F0 : roofLight;
        VertexConsumer pipe = buffers.getBuffer(RenderType.entitySolid(active ? TEX_CADV_PIPE_ON : TEX_CADV_PIPE_OFF));
        VertexConsumer cond = buffers.getBuffer(RenderType.entitySolid(TEX_CADV_CONDENSER));
        VertexConsumer scrub = buffers.getBuffer(RenderType.entitySolid(active ? TEX_CADV_SCRUBBER_ON : TEX_CADV_SCRUBBER_OFF));
        VertexConsumer truss = buffers.getBuffer(RenderType.entitySolid(TEX_CADV_TRUSS));
        VertexConsumer silver = buffers.getBuffer(RenderType.entitySolid(TEX_CADV_SILVER));

        // 1. Perimeter Glowing Lime-Emerald Reagent Pipe Ring around the 7x7 roof edge + cobalt support stanchions
        float rOut = 2.68F, rIn = 2.34F;
        drawBox(pose, pipe, -rOut, 0.24F, -rOut,  rOut, 0.54F, -rIn, glowLight); // Rear (-Z)
        drawBox(pose, pipe, -rOut, 0.24F,  rIn,   rOut, 0.54F,  rOut, glowLight); // Front (+Z)
        drawBox(pose, pipe, -rOut, 0.24F, -rIn,  -rIn,  0.54F,  rIn,  glowLight); // Left (-X)
        drawBox(pose, pipe,  rIn,  0.24F, -rIn,   rOut, 0.54F,  rIn,  glowLight); // Right (+X)

        // Cobalt mounting stanchions & elbows around the pipe ring
        for (float p : new float[]{-2.51F, -1.25F, 0.0F, 1.25F, 2.51F}) {
            drawBox(pose, truss, p - 0.14F, 0.00F, -2.64F, p + 0.14F, 0.26F, -2.38F, roofLight);
            drawBox(pose, truss, p - 0.14F, 0.00F,  2.38F, p + 0.14F, 0.26F,  2.64F, roofLight);
        }
        for (float p : new float[]{-1.25F, 0.0F, 1.25F}) {
            drawBox(pose, truss, -2.64F, 0.00F, p - 0.14F, -2.38F, 0.26F, p + 0.14F, roofLight);
            drawBox(pose, truss,  2.38F, 0.00F, p - 0.14F,  2.64F, 0.26F, p + 0.14F, roofLight);
        }

        // 2. Heavy Industrial Condenser / Heat-Exchanger Bank (left-rear half of roof, matching Variant 3)
        drawBox(pose, truss,  -2.08F, 0.00F, -1.96F,  0.34F, 0.16F,  0.14F, roofLight);
        drawBox(pose, silver, -1.98F, 0.16F, -1.86F,  0.24F, 0.88F,  0.04F, roofLight);
        // 4 top condenser fan/louver modules (2x2 grid)
        drawBox(pose, cond,   -1.88F, 0.88F, -1.76F, -0.94F, 0.96F, -0.94F, roofLight);
        drawBox(pose, cond,   -0.80F, 0.88F, -1.76F,  0.14F, 0.96F, -0.94F, roofLight);
        drawBox(pose, cond,   -1.88F, 0.88F, -0.82F, -0.94F, 0.96F, -0.04F, roofLight);
        drawBox(pose, cond,   -0.80F, 0.88F, -0.82F,  0.14F, 0.96F, -0.04F, roofLight);
        // Side louvered heat-sink plates
        drawBox(pose, cond,   -2.02F, 0.26F, -1.70F, -1.98F, 0.78F, -0.10F, roofLight);
        drawBox(pose, cond,   -1.84F, 0.26F,  0.04F,  0.10F, 0.78F,  0.08F, roofLight);
        // Glowing lime feeder pipe from perimeter ring into condenser bank
        drawBox(pose, pipe,   -2.36F, 0.30F, -0.68F, -1.98F, 0.52F, -0.44F, glowLight);
        drawBox(pose, pipe,   -0.68F, 0.30F,  0.04F, -0.44F, 0.52F,  2.36F, glowLight);

        // 3. Twin Tall Metallic Exhaust Scrubber Towers (right-front quadrant, matching Variant 3)
        float[][] towers = {
                {0.62F, 0.26F, 1.48F, 1.12F, 1.72F},
                {1.42F, -0.74F, 2.22F, 0.06F, 1.98F}
        };
        for (float[] tw : towers) {
            float x0 = tw[0], z0 = tw[1], x1 = tw[2], z1 = tw[3], topY = tw[4];
            // Heavy base plinth
            drawBox(pose, truss,  x0 - 0.08F, 0.00F, z0 - 0.08F, x1 + 0.08F, 0.52F, z1 + 0.08F, roofLight);
            drawBox(pose, silver, x0,         0.52F, z0,         x1,         0.72F, z1,         roofLight);
            // Mid glowing scrubber column shaft
            drawBox(pose, scrub,  x0 + 0.08F, 0.72F, z0 + 0.08F, x1 - 0.08F, topY - 0.24F, z1 - 0.08F, glowLight);
            // Upper exhaust crown lip
            drawBox(pose, truss,  x0 + 0.04F, topY - 0.24F, z0 + 0.04F, x1 - 0.04F, topY, z1 - 0.04F, roofLight);
        }
        // Horizontal manifold duct joining both scrubbers to the condenser
        drawBox(pose, silver, 0.24F, 0.28F, -0.50F, 1.42F, 0.58F, -0.16F, roofLight);
        drawBox(pose, pipe,   0.92F, 0.30F,  1.12F, 1.16F, 0.52F,  2.36F, glowLight);
    }

    private static void drawBox(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int light
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;

        // Top (+Y)
        quad(m, last, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, 1.0F, light, ov);
        // Bottom (-Y)
        quad(m, last, vc, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, 0.55F, light, ov);
        // North (-Z)
        quad(m, last, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, 0.82F, light, ov);
        // South (+Z)
        quad(m, last, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, 0.82F, light, ov);
        // West (-X)
        quad(m, last, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, 0.68F, light, ov);
        // East (+X)
        quad(m, last, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, 0.68F, light, ov);
    }

    private static void quad(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float shade, int light, int ov
    ) {
        int c = Math.clamp(Math.round(255 * shade), 0, 255);
        vc.addVertex(m, x0, y0, z0).setColor(c, c, c, 255).setUv(0.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(c, c, c, 255).setUv(0.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(c, c, c, 255).setUv(1.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(c, c, c, 255).setUv(1.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
    }
}
