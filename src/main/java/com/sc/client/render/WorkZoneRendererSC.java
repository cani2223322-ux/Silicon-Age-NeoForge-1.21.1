package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.block.BlockFarmSC;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockQuarrySC;
import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.blockentity.FieldShapeSC;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

public final class WorkZoneRendererSC<T extends BlockEntity>
        implements BlockEntityRenderer<T> {

    private record Zone(AABB box, float r, float g, float b, boolean openTop) {}

    private final Predicate<T> visible;
    private final Function<T, Zone> zoneFactory;

    private WorkZoneRendererSC(
            Predicate<T> visible,
            Function<T, Zone> zoneFactory
    ) {
        this.visible = visible;
        this.zoneFactory = zoneFactory;
    }

    public static WorkZoneRendererSC<BlockFarmSC.FarmBlockEntity> forFarm(
            BlockEntityRendererProvider.Context context
    ) {
        return new WorkZoneRendererSC<>(
                BlockFarmSC.FarmBlockEntity::isShowing,
                be -> {
                    int x = be.getOffX();
                    int y = be.getOffY();
                    int z = be.getOffZ();
                    int r = be.getRadius();

                    int height = switch (be.getFarmKind()) {
                        case AUTOFARM -> 2;
                        case TREEFARM -> 18;
                        case LIVESTOCK -> 4;
                    };

                    AABB box = new AABB(
                            x - r, y, z - r,
                            x + r + 1, y + height, z + r + 1
                    );

                    return switch (be.getFarmKind()) {
                        case AUTOFARM -> new Zone(box, 0.15F, 0.85F, 1.0F, false);
                        case TREEFARM -> new Zone(box, 0.25F, 1.0F, 0.35F, true);
                        case LIVESTOCK -> new Zone(box, 1.0F, 0.78F, 0.12F, false);
                    };
                }
        );
    }

    public static WorkZoneRendererSC<BlockEntityMachineSC> forMachine(
            BlockEntityRendererProvider.Context context
    ) {
        return new WorkZoneRendererSC<>(
                be -> be.getMachineType().isPlantation() && be.isPlantShowing(),
                be -> {
                    int x = be.getPlantOffX();
                    int z = be.getPlantOffZ();
                    return new Zone(
                            new AABB(x - 4, -1, z - 4, x + 5, 17, z + 5),
                            0.05F, 1.0F, 0.72F, true
                    );
                }
        );
    }

    public static WorkZoneRendererSC<BlockQuarrySC.QuarryBlockEntity> forQuarry(
            BlockEntityRendererProvider.Context context
    ) {
        return new WorkZoneRendererSC<>(
                be -> !be.isExo() && be.isShowZone(),
                be -> {
                    int[] b = be.computeEffectiveBounds(be.getLevel());
                    BlockPos pos = be.getBlockPos();
                    double minX = b[0] - pos.getX();
                    double minZ = b[1] - pos.getZ();
                    double maxX = minX + b[2];
                    double maxZ = minZ + b[3];
                    double minY = b[4] - pos.getY();
                    double maxY = b[5] - pos.getY() + 1.0D;
                    return new Zone(
                            new AABB(minX, minY, minZ, maxX, maxY, maxZ),
                            1.0F, 0.72F, 0.16F, false
                    );
                }
        );
    }

    public static WorkZoneRendererSC<BlockFieldGeneratorSC.FieldGeneratorBlockEntity> forFieldGenerator(
            BlockEntityRendererProvider.Context context
    ) {
        return new WorkZoneRendererSC<>(
                BlockFieldGeneratorSC.FieldGeneratorBlockEntity::isShowZone,
                be -> {
                    BlockPos pos = be.getBlockPos();
                    List<BlockPos> shifted = be.getShiftedNodes(be.getActiveClusterNodes());
                    int minW = be.getLevel() != null ? be.getLevel().getMinBuildHeight() : -64;
                    int maxW = be.getLevel() != null ? be.getLevel().getMaxBuildHeight() : 320;
                    AABB worldBox = FieldShapeSC.bounds(
                            be.getFieldMode(), shifted, be.getRange(), be.getCustomHeight(), minW, maxW
                    );
                    AABB local = worldBox.move(-pos.getX(), -pos.getY(), -pos.getZ());
                    boolean active = be.isFieldActive();
                    return new Zone(
                            local,
                            active ? 0.18F : 0.45F,
                            active ? 0.92F : 0.68F,
                            1.0F,
                            false
                    );
                }
        );
    }

    @Override
    public void render(
            T be,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        if (!visible.test(be) || be.getLevel() == null) return;

        Zone zone = zoneFactory.apply(be);
        AABB box = zone.box();
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());

        float time = (be.getLevel().getGameTime() % 10000L) + partialTick;
        float pulse = 0.82F + 0.18F * (float) Math.sin(time * 0.12F);

        poseStack.pushPose();
        try {
            if (zone.openTop()) {
                // Ground footprint frame + rising vertical corner beams indicating unlimited upward height
                LevelRenderer.renderLineBox(
                        poseStack, lines,
                        new AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY + 0.04D, box.maxZ).inflate(0.002D),
                        zone.r(), zone.g(), zone.b(), 0.95F
                );
                double[][] corners = {
                        {box.minX, box.minZ}, {box.maxX, box.minZ},
                        {box.minX, box.maxZ}, {box.maxX, box.maxZ}
                };
                for (double[] c : corners) {
                    LevelRenderer.renderLineBox(
                            poseStack, lines,
                            new AABB(c[0] - 0.02D, box.minY, c[1] - 0.02D, c[0] + 0.02D, box.maxY, c[1] + 0.02D),
                            zone.r(), zone.g(), zone.b(), 0.85F
                    );
                    LevelRenderer.renderLineBox(
                            poseStack, lines,
                            new AABB(c[0] - 0.012D, box.maxY, c[1] - 0.012D, c[0] + 0.012D, box.maxY + 12.0D, c[1] + 0.012D),
                            zone.r(), zone.g(), zone.b(), pulse * 0.45F
                    );
                }
                for (double ringY = box.minY + 6.0D; ringY <= box.maxY; ringY += 6.0D) {
                    LevelRenderer.renderLineBox(
                            poseStack, lines,
                            new AABB(box.minX, ringY, box.minZ, box.maxX, ringY + 0.02D, box.maxZ),
                            zone.r(), zone.g(), zone.b(), pulse * 0.40F
                    );
                }
            } else {
                LevelRenderer.renderLineBox(
                        poseStack, lines,
                        box.inflate(0.002D),
                        zone.r(), zone.g(), zone.b(), 0.95F
                );
            }

            double size = 0.065D;
            for (int i = 0; i < 8; i++) {
                double x = (i & 1) == 0 ? box.minX : box.maxX;
                double y = (i & 2) == 0 ? box.minY : box.maxY;
                double z = (i & 4) == 0 ? box.minZ : box.maxZ;
                LevelRenderer.renderLineBox(
                        poseStack, lines,
                        new AABB(x - size, y - size, z - size, x + size, y + size, z + size),
                        0.75F + zone.r() * 0.25F,
                        0.75F + zone.g() * 0.25F,
                        0.75F + zone.b() * 0.25F,
                        pulse
                );
            }

            double cx = (box.minX + box.maxX) * 0.5D;
            double cz = (box.minZ + box.maxZ) * 0.5D;
            LevelRenderer.renderLineBox(
                    poseStack, lines,
                    new AABB(cx - 0.015D, box.minY, cz - 0.015D, cx + 0.015D, box.maxY, cz + 0.015D),
                    zone.r(), zone.g(), zone.b(), pulse * 0.65F
            );
            LevelRenderer.renderLineBox(
                    poseStack, lines,
                    new AABB(cx - 0.35D, box.minY + 0.01D, cz - 0.35D, cx + 0.35D, box.minY + 0.04D, cz + 0.35D),
                    zone.r(), zone.g(), zone.b(), pulse
            );
        } finally {
            poseStack.popPose();
        }
    }

    @Override
    public AABB getRenderBoundingBox(T be) {
        return new AABB(be.getBlockPos()).inflate(96.0D, 128.0D, 96.0D);
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return visible.test(be);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
