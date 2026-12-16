package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.energy.CableType;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.PipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

public class ConduitBundleRendererSC
        implements BlockEntityRenderer<BlockEntityConduitBundleSC> {

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ConduitKind[] KINDS = ConduitKind.values();

    private static final Map<CableType, Textures> CABLE_TEXTURES =
            new EnumMap<>(CableType.class);

    private static final Map<PipeType, Textures> PIPE_TEXTURES =
            new EnumMap<>(PipeType.class);

    private static final Textures TUBE_TEXTURES =
            textures("tube_item_pneumatic");

    private static final int WHITE = 0xFFFFFFFF;

    static {
        for (CableType cable : CableType.values()) {
            CABLE_TEXTURES.put(cable, textures(cable.id));
        }

        for (PipeType pipe : PipeType.values()) {
            PIPE_TEXTURES.put(pipe, textures(pipe.id));
        }
    }

    private record Textures(
            ResourceLocation core,
            ResourceLocation arm
    ) {
    }

    private static Textures textures(String id) {
        String path = "block/conduit/" + id;

        return new Textures(
                ResourceLocation.fromNamespaceAndPath(
                        "siliconage", path + "_core"
                ),
                ResourceLocation.fromNamespaceAndPath(
                        "siliconage", path
                )
        );
    }

    public ConduitBundleRendererSC(
            BlockEntityRendererProvider.Context ctx
    ) {
    }

    @Override
    public void render(
            BlockEntityConduitBundleSC be,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        Function<ResourceLocation, TextureAtlasSprite> atlas =
                Minecraft.getInstance()
                        .getTextureAtlas(InventoryMenu.BLOCK_ATLAS);

        VertexConsumer buffer = bufferSource.getBuffer(
                Sheets.cutoutBlockSheet()
        );

        PoseStack.Pose pose = poseStack.last();

        for (ConduitKind kind : KINDS) {
            if (!be.hasChannel(kind)) {
                continue;
            }

            Textures textures = switch (kind) {
                case CABLE -> CABLE_TEXTURES.get(be.getCable());
                case PIPE -> PIPE_TEXTURES.get(be.getPipeType());
                case TUBE -> TUBE_TEXTURES;
            };

            if (textures == null) {
                continue;
            }

            TextureAtlasSprite coreSprite = atlas.apply(textures.core());
            TextureAtlasSprite armSprite = atlas.apply(textures.arm());

            float x0 = kind.lo(0);
            float y0 = kind.lo(1);
            float z0 = kind.lo(2);
            float x1 = kind.hi(0);
            float y1 = kind.hi(1);
            float z1 = kind.hi(2);

            cuboid(
                    buffer, pose, coreSprite,
                    x0, y0, z0,
                    x1, y1, z1,
                    packedLight, packedOverlay
            );

            for (Direction dir : DIRECTIONS) {
                if (!be.isVisuallyConnected(kind, dir)) {
                    continue;
                }

                switch (dir) {
                    case DOWN -> cuboid(
                            buffer, pose, armSprite,
                            x0, 0.0F, z0,
                            x1, y0, z1,
                            packedLight, packedOverlay
                    );

                    case UP -> cuboid(
                            buffer, pose, armSprite,
                            x0, y1, z0,
                            x1, 1.0F, z1,
                            packedLight, packedOverlay
                    );

                    case NORTH -> cuboid(
                            buffer, pose, armSprite,
                            x0, y0, 0.0F,
                            x1, y1, z0,
                            packedLight, packedOverlay
                    );

                    case SOUTH -> cuboid(
                            buffer, pose, armSprite,
                            x0, y0, z1,
                            x1, y1, 1.0F,
                            packedLight, packedOverlay
                    );

                    case WEST -> cuboid(
                            buffer, pose, armSprite,
                            0.0F, y0, z0,
                            x0, y1, z1,
                            packedLight, packedOverlay
                    );

                    case EAST -> cuboid(
                            buffer, pose, armSprite,
                            x1, y0, z0,
                            1.0F, y1, z1,
                            packedLight, packedOverlay
                    );
                }
            }
        }
    }

    private static void cuboid(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            TextureAtlasSprite sprite,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            int light,
            int overlay
    ) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        // UP (+Y)
        vertex(buffer, pose, x0, y1, z0, u0, v0,
                light, overlay, 0, 1, 0);
        vertex(buffer, pose, x0, y1, z1, u0, v1,
                light, overlay, 0, 1, 0);
        vertex(buffer, pose, x1, y1, z1, u1, v1,
                light, overlay, 0, 1, 0);
        vertex(buffer, pose, x1, y1, z0, u1, v0,
                light, overlay, 0, 1, 0);

        // DOWN (-Y)
        vertex(buffer, pose, x0, y0, z0, u0, v1,
                light, overlay, 0, -1, 0);
        vertex(buffer, pose, x1, y0, z0, u1, v1,
                light, overlay, 0, -1, 0);
        vertex(buffer, pose, x1, y0, z1, u1, v0,
                light, overlay, 0, -1, 0);
        vertex(buffer, pose, x0, y0, z1, u0, v0,
                light, overlay, 0, -1, 0);

        // NORTH (-Z)
        vertex(buffer, pose, x1, y0, z0, u0, v1,
                light, overlay, 0, 0, -1);
        vertex(buffer, pose, x0, y0, z0, u1, v1,
                light, overlay, 0, 0, -1);
        vertex(buffer, pose, x0, y1, z0, u1, v0,
                light, overlay, 0, 0, -1);
        vertex(buffer, pose, x1, y1, z0, u0, v0,
                light, overlay, 0, 0, -1);

        // SOUTH (+Z)
        vertex(buffer, pose, x0, y0, z1, u0, v1,
                light, overlay, 0, 0, 1);
        vertex(buffer, pose, x1, y0, z1, u1, v1,
                light, overlay, 0, 0, 1);
        vertex(buffer, pose, x1, y1, z1, u1, v0,
                light, overlay, 0, 0, 1);
        vertex(buffer, pose, x0, y1, z1, u0, v0,
                light, overlay, 0, 0, 1);

        // WEST (-X)
        vertex(buffer, pose, x0, y0, z0, u0, v1,
                light, overlay, -1, 0, 0);
        vertex(buffer, pose, x0, y0, z1, u1, v1,
                light, overlay, -1, 0, 0);
        vertex(buffer, pose, x0, y1, z1, u1, v0,
                light, overlay, -1, 0, 0);
        vertex(buffer, pose, x0, y1, z0, u0, v0,
                light, overlay, -1, 0, 0);

        // EAST (+X)
        vertex(buffer, pose, x1, y0, z1, u0, v1,
                light, overlay, 1, 0, 0);
        vertex(buffer, pose, x1, y0, z0, u1, v1,
                light, overlay, 1, 0, 0);
        vertex(buffer, pose, x1, y1, z0, u1, v0,
                light, overlay, 1, 0, 0);
        vertex(buffer, pose, x1, y1, z1, u0, v0,
                light, overlay, 1, 0, 0);
    }

    private static void vertex(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            float x,
            float y,
            float z,
            float u,
            float v,
            int light,
            int overlay,
            float nx,
            float ny,
            float nz
    ) {
        buffer.addVertex(pose.pose(), x, y, z)
                .setColor(WHITE)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
