package com.sc.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.init.SCContent1;
import com.sc.init.SCContent5;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Real-time 3D viewport helpers for Silicon Age NeoForge 1.21.1 GUIs (shader-safe, zero legacy GL calls).
 * Supports interactive mouse-drag rotation and RMB reset across:
 * 1. Autofarm LV: 5x5 real 3D block diorama + autofarm controller + cyan 3D laser zone box
 * 2. TreeFarm LV: 5x5 real 3D forest diorama (oak/birch/spruce) + treefarm controller + 3D zone box
 * 3. Livestock LV: real live 3D Minecraft animal (Sheep/Cow/Pig/Chicken per mode tab)
 * 4. Plantation LV: real 3D Hevea rubber tree diorama with HEVEA_CUT and LATEX_CUP blocks
 * 5. Armor Station MV: real 3D ArmorStand mannequin wearing actual armor from slots 0..3
 * 6. Replicator XV: real 3D rotating hologram of the scanned/synthesized ItemStack
 * 7. Singular Station SV: real 3D rotating showcase of Singular armor (ArmorStand) or tool/weapon ItemStack
 */
public final class Gui3DShowcaseSC {

    private static final EquipmentSlot[] DEFAULT_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private static ClientLevel cachedLevel;
    private static ArmorStand cachedStand;
    private static Sheep cachedSheep;
    private static Cow cachedCow;
    private static Pig cachedPig;
    private static Chicken cachedChicken;

    private Gui3DShowcaseSC() {}

    public static void clearCache() {
        cachedLevel = null;
        cachedStand = null;
        cachedSheep = null;
        cachedCow = null;
        cachedPig = null;
        cachedChicken = null;
    }

    // -------------------------------------------------------------------------
    // 1. Autofarm LV — real 3D 5x5 block diorama
    // -------------------------------------------------------------------------

    public static void renderFarmDiorama3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, int farmMode, boolean running
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }

        drawViewportFrame(g, vx, vy, vw, vh, 0xFF071622, 0xFF0A2030);

        var poseMat = g.pose().last().pose();
        int scX0 = Math.round(poseMat.m00() * (vx + 1) + poseMat.m30());
        int scY0 = Math.round(poseMat.m11() * (vy + 1) + poseMat.m31());
        int scX1 = Math.round(poseMat.m00() * (vx + vw - 1) + poseMat.m30());
        int scY1 = Math.round(poseMat.m11() * (vy + vh - 1) + poseMat.m31());
        g.enableScissor(Math.min(scX0, scX1), Math.min(scY0, scY1), Math.max(scX0, scX1), Math.max(scY0, scY1));
        try {
            g.flush();
            Lighting.setupFor3DItems();

            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(vx + vw * 0.5F, vy + vh * 0.62F, 150.0F);
            float scale = Math.min(vw, vh) * 0.145F;
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
            pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
            pose.translate(-2.5F, -0.5F, -2.5F);

            BlockRenderDispatcher brd = mc.getBlockRenderer();
            int pulseStage = running ? ((int) (anim * 0.12F)) % 2 : 0;

            for (int bx = 0; bx < 5; bx++) {
                for (int bz = 0; bz < 5; bz++) {
                    renderBlockAt(brd, g, pose, pickGroundBlock(bx, bz), bx, 0, bz);
                }
            }

            BlockState controller = SCContent5.AUTOFARM.get().defaultBlockState();
            if (controller.hasProperty(BlockStateProperties.LIT)) {
                controller = controller.setValue(BlockStateProperties.LIT, running);
            }
            renderBlockAt(brd, g, pose, controller, 2, 1, 2);

            for (int bx = 0; bx < 5; bx++) {
                for (int bz = 0; bz < 5; bz++) {
                    if (bx == 2 && bz == 2) {
                        continue;
                    }
                    BlockState crop = pickCropBlock(bx, bz, farmMode, pulseStage);
                    if (crop != null) {
                        renderBlockAt(brd, g, pose, crop, bx, 1, bz);
                    }
                }
            }

            drawLaserZoneBox(g, pose, 5.0, 2.05, anim, running);
            g.flush();
            pose.popPose();
        } finally {
            g.disableScissor();
        }

        drawCornersAndBadge(g, vx, vy, vw, vh, running);
    }

    // -------------------------------------------------------------------------
    // 2. TreeFarm LV — real 3D 5x5 forest diorama (Oak / Birch / Spruce)
    // -------------------------------------------------------------------------

    public static void renderForestDiorama3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, int treeMode, boolean running
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }

        drawViewportFrame(g, vx, vy, vw, vh, 0xFF071622, 0xFF0C2420);

        var poseMat = g.pose().last().pose();
        int scX0 = Math.round(poseMat.m00() * (vx + 1) + poseMat.m30());
        int scY0 = Math.round(poseMat.m11() * (vy + 1) + poseMat.m31());
        int scX1 = Math.round(poseMat.m00() * (vx + vw - 1) + poseMat.m30());
        int scY1 = Math.round(poseMat.m11() * (vy + vh - 1) + poseMat.m31());
        g.enableScissor(Math.min(scX0, scX1), Math.min(scY0, scY1), Math.max(scX0, scX1), Math.max(scY0, scY1));
        try {
            g.flush();
            Lighting.setupFor3DItems();

            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(vx + vw * 0.5F, vy + vh * 0.69F, 150.0F);
            float scale = Math.min(vw, vh) * 0.132F;
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
            pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
            pose.translate(-2.5F, -1.0F, -2.5F);

            BlockRenderDispatcher brd = mc.getBlockRenderer();
            BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
            for (int bx = 0; bx < 5; bx++) {
                for (int bz = 0; bz < 5; bz++) {
                    renderBlockAt(brd, g, pose, grass, bx, 0, bz);
                }
            }

            // Center TreeFarm controller
            BlockState ctrl = SCContent5.TREEFARM.get().defaultBlockState();
            if (ctrl.hasProperty(BlockStateProperties.LIT)) {
                ctrl = ctrl.setValue(BlockStateProperties.LIT, running);
            }
            renderBlockAt(brd, g, pose, ctrl, 2, 1, 2);

            if (treeMode == 0) {
                // Посадка: saplings ready to sprout around controller
                renderBlockAt(brd, g, pose, Blocks.OAK_SAPLING.defaultBlockState(), 1, 1, 1);
                renderBlockAt(brd, g, pose, Blocks.BIRCH_SAPLING.defaultBlockState(), 3, 1, 1);
                renderBlockAt(brd, g, pose, Blocks.SPRUCE_SAPLING.defaultBlockState(), 1, 1, 3);
                renderBlockAt(brd, g, pose, SCContent1.HEVEA_SAPLING.get().defaultBlockState(), 3, 1, 3);
            } else {
                // Full mini 3D oak & birch trees
                renderMiniTree(brd, g, pose, 1, 1, Blocks.OAK_LOG.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState());
                renderMiniTree(brd, g, pose, 3, 3, Blocks.BIRCH_LOG.defaultBlockState(), Blocks.BIRCH_LEAVES.defaultBlockState());
                renderBlockAt(brd, g, pose, Blocks.SPRUCE_LOG.defaultBlockState(), 4, 1, 0);
                renderBlockAt(brd, g, pose, Blocks.SPRUCE_LEAVES.defaultBlockState(), 4, 2, 0);
            }

            drawLaserZoneBox(g, pose, 5.0, 3.8, anim, running);
            g.flush();
            pose.popPose();
        } finally {
            g.disableScissor();
        }

        drawCornersAndBadge(g, vx, vy, vw, vh, running);
    }

    private static void renderMiniTree(
            BlockRenderDispatcher brd, GuiGraphics g, PoseStack pose,
            int tx, int tz, BlockState log, BlockState leaves
    ) {
        renderBlockAt(brd, g, pose, log, tx, 1, tz);
        renderBlockAt(brd, g, pose, log, tx, 2, tz);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) == 1 && Math.abs(dz) == 1) {
                    continue;
                }
                renderBlockAt(brd, g, pose, leaves, tx + dx, 3, tz + dz);
            }
        }
        renderBlockAt(brd, g, pose, leaves, tx, 4, tz);
    }

    // -------------------------------------------------------------------------
    // 3. Livestock LV — real live 3D Minecraft Animal (Sheep / Cow / Pig / Chicken)
    // -------------------------------------------------------------------------

    public static void renderLivestock3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, int animalMode, boolean running
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return;
        }

        drawViewportFrame(g, vx, vy, vw, vh, 0xFF071924, 0xFF103020);

        // Glowing pasture pedestal
        int cx = vx + vw / 2;
        int pedY = vy + vh - 6;
        g.fill(cx - 22, pedY, cx + 23, pedY + 2, 0xFF287236);
        g.fill(cx - 17, pedY + 2, cx + 18, pedY + 4, 0xFF4C3420);
        if (running) {
            g.fill(cx - 14, pedY, cx + 15, pedY + 1, 0xFF66FFAA);
        }

        LivingEntity animal = acquireAnimal(mc.level, animalMode);
        animal.yBodyRot = 180.0F + yawDeg;
        animal.yBodyRotO = animal.yBodyRot;
        animal.setYRot(180.0F + yawDeg);
        animal.yRotO = animal.getYRot();
        animal.yHeadRot = animal.getYRot();
        animal.yHeadRotO = animal.getYRot();
        animal.setXRot(0.0F);
        animal.xRotO = 0.0F;

        float pitchRad = (float) Math.toRadians(Math.clamp(pitchDeg, -25.0F, 32.0F));
        Quaternionf poseQuat = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camQuat = new Quaternionf().rotateX(pitchRad);
        poseQuat.mul(camQuat);

        float scale = switch (animalMode) {
            case 1 -> Math.min(vw, vh) * 0.44F; // Cow
            case 2 -> Math.min(vw, vh) * 0.56F; // Pig
            case 3 -> Math.min(vw, vh) * 0.68F; // Chicken
            default -> Math.min(vw, vh) * 0.48F; // Sheep
        };
        Vector3f translate = new Vector3f(0.0F, animal.getBbHeight() * 0.5F + 0.04F, 0.0F);

        var poseMat = g.pose().last().pose();
        int scX0 = Math.round(poseMat.m00() * (vx + 1) + poseMat.m30());
        int scY0 = Math.round(poseMat.m11() * (vy + 1) + poseMat.m31());
        int scX1 = Math.round(poseMat.m00() * (vx + vw - 1) + poseMat.m30());
        int scY1 = Math.round(poseMat.m11() * (vy + vh - 1) + poseMat.m31());
        g.enableScissor(Math.min(scX0, scX1), Math.min(scY0, scY1), Math.max(scX0, scX1), Math.max(scY0, scY1));
        try {
            g.flush();
            InventoryScreen.renderEntityInInventory(
                    g,
                    vx + vw * 0.5F,
                    vy + vh * 0.54F,
                    scale,
                    translate,
                    poseQuat,
                    camQuat,
                    animal
            );
            g.flush();
        } finally {
            g.disableScissor();
        }

        if (running) {
            int scanY = vy + 3 + ((int) (anim * 0.9F)) % Math.max(8, vh - 8);
            g.fill(vx + 3, scanY, vx + vw - 3, scanY + 1, 0x5566FFAA);
        }

        drawCornersAndBadge(g, vx, vy, vw, vh, running);
    }

    // -------------------------------------------------------------------------
    // 4. Plantation LV — real 3D Hevea rubber tree diorama with HEVEA_CUT & LATEX_CUP
    // -------------------------------------------------------------------------

    public static void renderHeveaDiorama3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, boolean running
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }

        drawViewportFrame(g, vx, vy, vw, vh, 0xFF071622, 0xFF0D2520);

        var poseMat = g.pose().last().pose();
        int scX0 = Math.round(poseMat.m00() * (vx + 1) + poseMat.m30());
        int scY0 = Math.round(poseMat.m11() * (vy + 1) + poseMat.m31());
        int scX1 = Math.round(poseMat.m00() * (vx + vw - 1) + poseMat.m30());
        int scY1 = Math.round(poseMat.m11() * (vy + vh - 1) + poseMat.m31());
        g.enableScissor(Math.min(scX0, scX1), Math.min(scY0, scY1), Math.max(scX0, scX1), Math.max(scY0, scY1));
        try {
            g.flush();
            Lighting.setupFor3DItems();

            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(vx + vw * 0.5F, vy + vh * 0.72F, 150.0F);
            float scale = Math.min(vw, vh) * 0.165F;
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
            pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
            pose.translate(-1.5F, -1.2F, -1.5F);

            BlockRenderDispatcher brd = mc.getBlockRenderer();
            BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
            for (int bx = 0; bx < 3; bx++) {
                for (int bz = 0; bz < 3; bz++) {
                    renderBlockAt(brd, g, pose, grass, bx, 0, bz);
                }
            }

            // Central Hevea rubber tree trunk with latex cut & cup
            BlockState log = SCContent1.HEVEA_LOG.get().defaultBlockState();
            BlockState cut = SCContent1.HEVEA_CUT.get().defaultBlockState();
            BlockState cup = SCContent1.LATEX_CUP.get().defaultBlockState();
            BlockState leaves = SCContent1.HEVEA_LEAVES.get().defaultBlockState();

            renderBlockAt(brd, g, pose, log, 1, 1, 1);
            renderBlockAt(brd, g, pose, cut, 1, 2, 1);
            renderBlockAt(brd, g, pose, cup, 1, 2, 2);
            renderBlockAt(brd, g, pose, log, 1, 3, 1);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (Math.abs(dx) == 1 && Math.abs(dz) == 1) {
                        continue;
                    }
                    renderBlockAt(brd, g, pose, leaves, 1 + dx, 4, 1 + dz);
                }
            }
            renderBlockAt(brd, g, pose, leaves, 1, 5, 1);

            drawLaserZoneBox(g, pose, 3.0, 5.2, anim, running);
            g.flush();
            pose.popPose();
        } finally {
            g.disableScissor();
        }

        // Animated golden latex drip shimmer when actively collecting
        if (running) {
            int dropY = vy + Math.round(vh * 0.45F) + (((int) (anim * 1.2F)) % Math.max(4, Math.round(vh * 0.25F)));
            int cx = vx + vw / 2 + 2;
            g.fill(cx, dropY, cx + 2, dropY + 3, 0xEEFFF0A8);
        }

        drawCornersAndBadge(g, vx, vy, vw, vh, running);
    }

    // -------------------------------------------------------------------------
    // 5. Armor Maintenance Station MV — real 3D ArmorStand mannequin
    // -------------------------------------------------------------------------

    public static void renderArmorMannequin3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, boolean powerOn,
            ItemStack... armorStacks
    ) {
        renderArmorMannequin3D(g, vx, vy, vw, vh, yawDeg, pitchDeg, anim, powerOn, false, armorStacks);
    }

    public static void renderArmorMannequin3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, boolean powerOn,
            boolean liveHudState,
            ItemStack... armorStacks
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return;
        }

        g.fill(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, 0xFF061622);
        int cx = vx + vw / 2;
        int maxHalf = Math.max(4, vw / 2 - 2);
        int aura1 = Math.min(20, maxHalf);
        int aura2 = Math.min(12, Math.max(3, maxHalf - 4));
        g.fill(cx - aura1, vy + 4, cx + aura1, vy + vh - 9, 0x1622B8D8);
        g.fill(cx - aura2, vy + 6, cx + aura2, vy + vh - 9, 0x1834DCFF);

        int pedY = vy + vh - 10;
        int p1 = Math.min(22, maxHalf);
        int p2 = Math.min(18, Math.max(3, p1 - 3));
        int p3 = Math.min(14, Math.max(2, p2 - 3));
        g.fill(cx - p1, pedY, cx + p1 + 1, pedY + 2, 0xFF144256);
        g.fill(cx - p2, pedY + 2, cx + p2 + 1, pedY + 5, 0xFF1E647C);
        g.fill(cx - p3, pedY + 1, cx + p3 + 1, pedY + 2, powerOn ? 0xFF6CF2FF : 0xFF2D6E84);

        ArmorStand stand = acquireArmorStand(mc.level);
        if (liveHudState) {
            stand.addTag(com.sc.client.render.Armor3DRendererSC.LIVE_HUD_TAG);
        } else {
            stand.removeTag(com.sc.client.render.Armor3DRendererSC.LIVE_HUD_TAG);
        }
        for (EquipmentSlot slot : DEFAULT_SLOTS) {
            stand.setItemSlot(slot, ItemStack.EMPTY);
        }
        if (armorStacks != null) {
            for (int i = 0; i < armorStacks.length && i < DEFAULT_SLOTS.length; i++) {
                ItemStack stack = armorStacks[i];
                if (stack != null && !stack.isEmpty()) {
                    EquipmentSlot target = DEFAULT_SLOTS[i];
                    if (stack.getItem() instanceof ArmorItem armorItem) {
                        target = armorItem.getEquipmentSlot();
                    }
                    stand.setItemSlot(target, stack.copy());
                }
            }
        }

        stand.yBodyRot = 180.0F + yawDeg;
        stand.yBodyRotO = stand.yBodyRot;
        stand.setYRot(180.0F + yawDeg);
        stand.yRotO = stand.getYRot();
        stand.yHeadRot = stand.getYRot();
        stand.yHeadRotO = stand.getYRot();
        stand.setXRot(0.0F);
        stand.xRotO = 0.0F;

        float pitchRad = (float) Math.toRadians(Math.clamp(pitchDeg, -32.0F, 32.0F));
        Quaternionf poseQuat = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camQuat = new Quaternionf().rotateX(pitchRad);
        poseQuat.mul(camQuat);

        float scale = Math.min(vw * 0.56F, vh * 0.41F);
        Vector3f translate = new Vector3f(0.0F, stand.getBbHeight() * 0.5F + 0.04F, 0.0F);

        var poseMat = g.pose().last().pose();
        int scX0 = Math.round(poseMat.m00() * (vx + 1) + poseMat.m30());
        int scY0 = Math.round(poseMat.m11() * (vy + 1) + poseMat.m31());
        int scX1 = Math.round(poseMat.m00() * (vx + vw - 1) + poseMat.m30());
        int scY1 = Math.round(poseMat.m11() * (vy + vh - 1) + poseMat.m31());
        g.enableScissor(Math.min(scX0, scX1), Math.min(scY0, scY1), Math.max(scX0, scX1), Math.max(scY0, scY1));
        try {
            g.flush();
            InventoryScreen.renderEntityInInventory(
                    g,
                    vx + vw * 0.5F,
                    vy + vh * 0.49F,
                    scale,
                    translate,
                    poseQuat,
                    camQuat,
                    stand
            );
            g.flush();
        } finally {
            if (liveHudState) {
                stand.removeTag(com.sc.client.render.Armor3DRendererSC.LIVE_HUD_TAG);
            }
            g.disableScissor();
        }

        for (int row = vy + 4; row < vy + vh - 10; row += 4) {
            g.fill(vx + 2, row, vx + vw - 2, row + 1, 0x1604121C);
        }
        if (powerOn) {
            int scanH = Math.max(12, vh - 14);
            int scanY = vy + 3 + ((int) (anim * 0.9F)) % scanH;
            g.fill(vx + 3, scanY, vx + vw - 3, scanY + 2, 0x1A56F2FF);
            g.fill(vx + 5, scanY, vx + vw - 5, scanY + 1, 0x3A80FFFF);
        }

        draw3DBadge(g, vx + 3, vy + 3, powerOn);
    }

    // -------------------------------------------------------------------------
    // 6. Replicator XV & Singular Station SV — real 3D rotating ItemStack showcase
    // -------------------------------------------------------------------------

    public static void renderSpinningItem3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, boolean active, int accentColor,
            ItemStack stack
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }

        int cx = vx + vw / 2;
        int cy = vy + vh / 2;
        if (active) {
            Gui25DSceneSC.drawPulseAura(g, cx, cy, Math.min(vw, vh) / 3, anim, accentColor);
        }

        // Pedestal disc
        int pedY = vy + vh - 5;
        g.fill(cx - 12, pedY, cx + 13, pedY + 2, 0xFF1D334A);
        g.fill(cx - 8, pedY, cx + 9, pedY + 1, active ? accentColor : 0xFF3E6478);

        if (stack != null && !stack.isEmpty()) {
            var poseMat = g.pose().last().pose();
        int scX0 = Math.round(poseMat.m00() * (vx + 1) + poseMat.m30());
        int scY0 = Math.round(poseMat.m11() * (vy + 1) + poseMat.m31());
        int scX1 = Math.round(poseMat.m00() * (vx + vw - 1) + poseMat.m30());
        int scY1 = Math.round(poseMat.m11() * (vy + vh - 1) + poseMat.m31());
        g.enableScissor(Math.min(scX0, scX1), Math.min(scY0, scY1), Math.max(scX0, scX1), Math.max(scY0, scY1));
            try {
                g.flush();
                Lighting.setupFor3DItems();
                PoseStack pose = g.pose();
                pose.pushPose();
                float bob = active ? (float) Math.sin(anim * 0.28F) * 2.0F : 0.0F;
                pose.translate(cx, cy - 1.0F + bob, 150.0F);
                float scale = Math.min(vw, vh) * 0.72F;
                pose.scale(scale, -scale, scale);
                pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
                pose.mulPose(Axis.YP.rotationDegrees(yawDeg));

                var model = mc.getItemRenderer().getModel(stack, mc.level, null, 0);
                mc.getItemRenderer().render(
                        stack,
                        ItemDisplayContext.GROUND,
                        false,
                        pose,
                        g.bufferSource(),
                        LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,
                        model
                );
                g.flush();
                pose.popPose();
            } finally {
                g.disableScissor();
            }
        }

        draw3DBadge(g, vx + vw - 14, vy + 2, active);
    }

    /**
     * Singular Station SV 3D showcase: renders ArmorStand if an ArmorItem is loaded,
     * otherwise renders a real 3D rotating weapon/tool hologram on a violet singular pedestal.
     */
    public static void renderSingularShowcase3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, boolean active,
            ItemStack item
    ) {
        if (item != null && !item.isEmpty() && item.getItem() instanceof ArmorItem) {
            renderArmorMannequin3D(g, vx, vy, vw, vh, yawDeg, pitchDeg, anim, active, item);
            return;
        }
        g.fill(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, 0xFF0A0E1E);
        renderSpinningItem3D(g, vx, vy, vw, vh, yawDeg, pitchDeg, anim, active, 0xFFD068FF, item);
    }

    // -------------------------------------------------------------------------
    // Shared helpers
    // -------------------------------------------------------------------------

    private static void drawViewportFrame(GuiGraphics g, int vx, int vy, int vw, int vh, int topBg, int botBg) {
        LVMachineViewHelperSC.drawCard(g, vx, vy, vw, vh);
        g.fill(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, topBg);
        g.fill(vx + 1, vy + vh - Math.max(8, vh / 3), vx + vw - 1, vy + vh - 1, botBg);
    }

    private static void drawLaserZoneBox(GuiGraphics g, PoseStack pose, double side, double height, float anim, boolean running) {
        VertexConsumer lines = g.bufferSource().getBuffer(RenderType.lines());
        float r = running ? 0.36F : 0.20F;
        float gr = running ? 0.96F : 0.58F;
        float b = running ? 1.00F : 0.72F;
        float a = running ? 0.92F : 0.62F;
        LevelRenderer.renderLineBox(pose, lines, -0.04, 0.0, -0.04, side + 0.04, height, side + 0.04, r, gr, b, a);
        if (running) {
            double scanY = 0.25 + ((Math.sin(anim * 0.18F) * 0.5 + 0.5) * (height - 0.5));
            LevelRenderer.renderLineBox(
                    pose, lines,
                    -0.02, scanY, -0.02,
                    side + 0.02, scanY + 0.02, side + 0.02,
                    0.45F, 1.0F, 0.85F, 0.85F
            );
        }
    }

    private static void drawCornersAndBadge(GuiGraphics g, int vx, int vy, int vw, int vh, boolean lit) {
        int br = lit ? 0xFF56EEFF : 0xFF2B6F85;
        g.fill(vx + 2, vy + 2, vx + 6, vy + 3, br);
        g.fill(vx + 2, vy + 2, vx + 3, vy + 6, br);
        g.fill(vx + vw - 6, vy + vh - 3, vx + vw - 2, vy + vh - 2, br);
        g.fill(vx + vw - 3, vy + vh - 6, vx + vw - 2, vy + vh - 2, br);
        draw3DBadge(g, vx + vw - 14, vy + 2, lit);
    }

    private static BlockState pickGroundBlock(int bx, int bz) {
        if (bx == 2 && bz == 2) {
            return Blocks.SMOOTH_STONE.defaultBlockState();
        }
        if ((bx == 1 && bz == 2) || (bx == 3 && bz == 2)) {
            return Blocks.BLUE_ICE.defaultBlockState();
        }
        boolean corner = (bx == 0 || bx == 4) && (bz == 0 || bz == 4);
        if (corner) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }
        return Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
    }

    private static BlockState pickCropBlock(int bx, int bz, int farmMode, int pulseStage) {
        if ((bx == 1 && bz == 2) || (bx == 3 && bz == 2)) {
            return null;
        }
        boolean corner = (bx == 0 || bx == 4) && (bz == 0 || bz == 4);
        if (corner) {
            return null;
        }

        int hash = (bx * 7 + bz * 13) & 3;
        if (farmMode == 2) {
            return switch (hash) {
                case 0 -> Blocks.MELON.defaultBlockState();
                case 1 -> Blocks.PUMPKIN.defaultBlockState();
                case 2 -> Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
                default -> Blocks.OAK_SAPLING.defaultBlockState();
            };
        }
        if (farmMode == 1) {
            if ((bx == 0 || bx == 4) && bz == 2) {
                return bx == 0 ? Blocks.MELON.defaultBlockState() : Blocks.PUMPKIN.defaultBlockState();
            }
            return switch (hash) {
                case 0, 1 -> Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 6 + pulseStage);
                case 2 -> Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7);
                default -> Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, 7);
            };
        }
        return switch (hash) {
            case 0, 1 -> Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, Math.min(7, 6 + ((bx + bz + pulseStage) & 1)));
            case 2 -> Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7);
            default -> Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, 7);
        };
    }

    private static void renderBlockAt(
            BlockRenderDispatcher brd,
            GuiGraphics g,
            PoseStack pose,
            BlockState state,
            int bx, int by, int bz
    ) {
        pose.pushPose();
        pose.translate(bx, by, bz);
        brd.renderSingleBlock(
                state,
                pose,
                g.bufferSource(),
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                null
        );
        pose.popPose();
    }

    private static void ensureLevelCache(ClientLevel level) {
        if (cachedLevel != level) {
            cachedLevel = level;
            cachedStand = null;
            cachedSheep = null;
            cachedCow = null;
            cachedPig = null;
            cachedChicken = null;
        }
    }

    private static ArmorStand acquireArmorStand(ClientLevel level) {
        ensureLevelCache(level);
        if (cachedStand == null) {
            cachedStand = new ArmorStand(level, 0.0, 0.0, 0.0);
            cachedStand.setNoBasePlate(true);
            cachedStand.setShowArms(true);
            cachedStand.setNoGravity(true);
        }
        return cachedStand;
    }

    private static LivingEntity acquireAnimal(ClientLevel level, int mode) {
        ensureLevelCache(level);
        return switch (mode) {
            case 1 -> {
                if (cachedCow == null) cachedCow = new Cow(EntityType.COW, level);
                yield cachedCow;
            }
            case 2 -> {
                if (cachedPig == null) cachedPig = new Pig(EntityType.PIG, level);
                yield cachedPig;
            }
            case 3 -> {
                if (cachedChicken == null) cachedChicken = new Chicken(EntityType.CHICKEN, level);
                yield cachedChicken;
            }
            default -> {
                if (cachedSheep == null) cachedSheep = new Sheep(EntityType.SHEEP, level);
                yield cachedSheep;
            }
        };
    }

    public static final class Rotation {
        private final float initialYaw, initialPitch, speed, minPitch, maxPitch;
        private float yaw, pitch;
        private long started;
        private boolean dragging, manual;

        public Rotation(float yaw, float pitch, float speed, float minPitch, float maxPitch) {
            this.initialYaw = yaw;
            this.initialPitch = pitch;
            this.speed = speed;
            this.minPitch = minPitch;
            this.maxPitch = maxPitch;
            reset();
        }

        public float yaw() {
            return manual ? yaw : (yaw +
                    (net.minecraft.Util.getMillis() - started) * speed / 50.0F) % 360.0F;
        }

        public float pitch() {
            return pitch;
        }

        public boolean dragging() {
            return dragging;
        }

        public void reset() {
            yaw = initialYaw;
            pitch = initialPitch;
            started = net.minecraft.Util.getMillis();
            dragging = manual = false;
        }

        public boolean click(int button) {
            if (button == 1) {
                reset();
                return true;
            }
            if (button != 0) return false;
            yaw = yaw();
            dragging = manual = true;
            return true;
        }

        public boolean drag(int button, double dx, double dy) {
            if (!dragging || button != 0) return false;
            yaw = (yaw + (float) dx * 2.2F) % 360.0F;
            pitch = Math.clamp(pitch + (float) dy * 1.6F, minPitch, maxPitch);
            return true;
        }

        public boolean release(int button) {
            if (!dragging || button != 0) return false;
            dragging = false;
            return true;
        }
    }

    public static void tooltip3D(GuiGraphics g, net.minecraft.client.gui.Font font,
                                 int mx, int my, String label) {
        g.renderComponentTooltip(font, java.util.List.of(
                net.minecraft.network.chat.Component.literal(label)
                        .withStyle(net.minecraft.ChatFormatting.AQUA),
                net.minecraft.network.chat.Component.literal("ЛКМ + движение — вращать 3D")
                        .withStyle(net.minecraft.ChatFormatting.GRAY),
                net.minecraft.network.chat.Component.literal("ПКМ — сбросить ракурс")
                        .withStyle(net.minecraft.ChatFormatting.DARK_GRAY)
        ), mx, my);
    }

    private static void draw3DBadge(GuiGraphics g, int x, int y, boolean lit) {
        int bg = 0xAA081B28;
        int bd = lit ? 0xFF56EEFF : 0xFF2B6F85;
        g.fill(x, y, x + 12, y + 7, bd);
        g.fill(x + 1, y + 1, x + 11, y + 6, bg);
        int col = lit ? 0xFFB8FFFF : 0xFF6AB0C8;
        // '3'
        g.fill(x + 2, y + 2, x + 5, y + 3, col);
        g.fill(x + 3, y + 3, x + 5, y + 4, col);
        g.fill(x + 2, y + 4, x + 5, y + 5, col);
        g.fill(x + 4, y + 2, x + 5, y + 5, col);
        // 'D'
        g.fill(x + 7, y + 2, x + 8, y + 5, col);
        g.fill(x + 8, y + 2, x + 9, y + 3, col);
        g.fill(x + 9, y + 3, x + 10, y + 4, col);
        g.fill(x + 8, y + 4, x + 9, y + 5, col);
    }
}
