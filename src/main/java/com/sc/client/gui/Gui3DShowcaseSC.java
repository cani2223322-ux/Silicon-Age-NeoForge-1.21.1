package com.sc.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorItem;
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
 * Real-time 3D viewport helpers for Silicon Age machine GUIs (zero GL11, shader-safe).
 * Supports interactive mouse-drag rotation for:
 * - Autofarm LV 3D block diorama (5x5 real Minecraft blocks + Autofarm controller + cyan 3D laser box)
 * - Armor Maintenance Station MV 3D ArmorStand mannequin wearing actual armor from menu slots 0..3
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

    private Gui3DShowcaseSC() {}

    /**
     * Renders a real 3D 5x5 Minecraft farm diorama inside the GUI viewport.
     */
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

        // Sci-fi viewport frame & dark backdrop
        LVMachineViewHelperSC.drawCard(g, vx, vy, vw, vh);
        g.fill(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, 0xFF071622);
        // Subtle horizon gradient
        g.fill(vx + 1, vy + vh - 14, vx + vw - 1, vy + vh - 1, 0xFF0A2030);

        g.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);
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

            // Layer y = 0: 5x5 farm terrain base
            for (int bx = 0; bx < 5; bx++) {
                for (int bz = 0; bz < 5; bz++) {
                    BlockState ground = pickGroundBlock(bx, bz);
                    renderBlockAt(brd, g, pose, ground, bx, 0, bz);
                }
            }

            // Layer y = 1: center Autofarm controller + surrounding real 3D crops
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

            // Glowing cyan 3D laser zone boundary box + live scan plane
            VertexConsumer lines = g.bufferSource().getBuffer(RenderType.lines());
            float r = running ? 0.36F : 0.20F;
            float gr = running ? 0.96F : 0.58F;
            float b = running ? 1.00F : 0.72F;
            float a = running ? 0.92F : 0.62F;
            LevelRenderer.renderLineBox(pose, lines, -0.04, 0.0, -0.04, 5.04, 2.05, 5.04, r, gr, b, a);

            if (running) {
                double scanY = 0.25 + ((Math.sin(anim * 0.18F) * 0.5 + 0.5) * 1.55);
                LevelRenderer.renderLineBox(
                        pose, lines,
                        -0.02, scanY, -0.02,
                        5.02, scanY + 0.02, 5.02,
                        0.45F, 1.0F, 0.85F, 0.85F
                );
            }

            g.flush();
            pose.popPose();
        } finally {
            g.disableScissor();
        }

        // Corner brackets & subtle 3D badge
        int br = running ? 0xFF56EEFF : 0xFF2B6F85;
        g.fill(vx + 2, vy + 2, vx + 6, vy + 3, br);
        g.fill(vx + 2, vy + 2, vx + 3, vy + 6, br);
        g.fill(vx + vw - 6, vy + vh - 3, vx + vw - 2, vy + vh - 2, br);
        g.fill(vx + vw - 3, vy + vh - 6, vx + vw - 2, vy + vh - 2, br);
        draw3DBadge(g, vx + vw - 14, vy + 2, running);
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
            // Сад: melons, pumpkins, berries, oak saplings
            return switch (hash) {
                case 0 -> Blocks.MELON.defaultBlockState();
                case 1 -> Blocks.PUMPKIN.defaultBlockState();
                case 2 -> Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
                default -> Blocks.OAK_SAPLING.defaultBlockState();
            };
        }
        if (farmMode == 1) {
            // Смешанная: crops + melons/pumpkins
            if ((bx == 0 || bx == 4) && bz == 2) {
                return bx == 0 ? Blocks.MELON.defaultBlockState() : Blocks.PUMPKIN.defaultBlockState();
            }
            return switch (hash) {
                case 0, 1 -> Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 6 + pulseStage);
                case 2 -> Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7);
                default -> Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, 7);
            };
        }
        // Поля: golden wheat + carrots + potatoes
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

    /**
     * Renders a real 3D ArmorStand mannequin wearing the actual armor items from slots 0..3.
     */
    public static void renderArmorMannequin3D(
            GuiGraphics g,
            int vx, int vy, int vw, int vh,
            float yawDeg, float pitchDeg,
            float anim, boolean powerOn,
            ItemStack... armorStacks
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return;
        }

        // Holographic projection chamber backdrop
        g.fill(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, 0xFF061622);
        // Subtle vertical holo rays
        int cx = vx + vw / 2;
        g.fill(cx - 20, vy + 4, cx + 20, vy + vh - 9, 0x1622B8D8);
        g.fill(cx - 12, vy + 6, cx + 12, vy + vh - 9, 0x1834DCFF);

        // Glowing cyan projection pedestal under the mannequin's feet
        int pedY = vy + vh - 10;
        g.fill(cx - 22, pedY, cx + 23, pedY + 2, 0xFF144256);
        g.fill(cx - 18, pedY + 2, cx + 19, pedY + 5, 0xFF1E647C);
        g.fill(cx - 14, pedY + 1, cx + 15, pedY + 2, powerOn ? 0xFF6CF2FF : 0xFF2D6E84);

        ArmorStand stand = acquireArmorStand(mc.level);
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

        g.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);
        try {
            g.flush();
            InventoryScreen.renderEntityInInventory(
                    g,
                    vx + vw * 0.5F,
                    vy + vh * 0.49F,
                    scale,
                    translate,
                    poseQuat,
                    camQuat.conjugate(),
                    stand
            );
            g.flush();
        } finally {
            g.disableScissor();
        }

        // Translucent holo scanlines & live scanning sweep on top of the 3D mannequin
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

    private static ArmorStand acquireArmorStand(ClientLevel level) {
        if (cachedStand == null || cachedLevel != level) {
            cachedLevel = level;
            cachedStand = new ArmorStand(level, 0.0, 0.0, 0.0);
            cachedStand.setNoBasePlate(true);
            cachedStand.setShowArms(true);
            cachedStand.setNoGravity(true);
        }
        return cachedStand;
    }

    private static void draw3DBadge(GuiGraphics g, int x, int y, boolean lit) {
        int bg = 0xAA081B28;
        int bd = lit ? 0xFF56EEFF : 0xFF2B6F85;
        g.fill(x, y, x + 12, y + 7, bd);
        g.fill(x + 1, y + 1, x + 11, y + 6, bg);
        // Tiny crisp 3x5 pixel "3D" glyphs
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
