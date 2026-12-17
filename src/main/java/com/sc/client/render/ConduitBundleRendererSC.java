package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.energy.CableType;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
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
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/*
 * Сверено с исходниками GitHub. Локальное чтение заблокировано.
 * Требуются заявленные методы hasConnector() и getPipeFluid(),
 * отсутствующие в проверенной версии GitHub.
 * Компиляция и визуальная проверка не выполнялись.
 */
public class ConduitBundleRendererSC
        implements BlockEntityRenderer<BlockEntityConduitBundleSC> {

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ConduitKind[] KINDS = ConduitKind.values();

    private static final float FLUID_INSET = 0.015625F;
    private static final float CONNECTOR_DEPTH = 0.0625F;
    private static final float CONNECTOR_MARGIN = 0.0625F;

    private static final int WHITE = 0xFFFFFFFF;

    private static final Map<CableType, Textures> CABLE_TEXTURES =
            new EnumMap<>(CableType.class);

    private static final Map<PipeType, Textures> PIPE_TEXTURES =
            new EnumMap<>(PipeType.class);

    private static final Textures TUBE_TEXTURES =
            textures("tube_item_pneumatic");

    private static final ResourceLocation CONNECTOR =
            texture("connector");

    private static final ResourceLocation CONNECTOR_EXTRACT =
            texture("connector_extract");

    private static final ResourceLocation CONNECTOR_INSERT =
            texture("connector_insert");

    private static final ResourceLocation CONNECTOR_BOTH =
            texture("connector_both");

    /*
     * Индекс вершины задаётся битами координат.
     * bit 0 = X, bit 1 = Y, bit 2 = Z.
     * Обход против часовой стрелки снаружи кубоида.
     */
    private static final int[][] FACE_CORNERS = {
            {0, 1, 5, 4}, // DOWN
            {6, 7, 3, 2}, // UP
            {1, 0, 2, 3}, // NORTH
            {4, 5, 7, 6}, // SOUTH
            {0, 4, 6, 2}, // WEST
            {5, 1, 3, 7}  // EAST
    };

    private static final int[] FACE_U_AXIS = {
            0, 0, 0, 0, 2, 2
    };

    private static final int[] FACE_V_AXIS = {
            2, 2, 1, 1, 1, 1
    };

    private static final float[] FACE_SHADE = {
            0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F
    };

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

    private static ResourceLocation texture(String id) {
        return ResourceLocation.fromNamespaceAndPath(
                "siliconage",
                "block/conduit/" + id
        );
    }

    private static Textures textures(String id) {
        return new Textures(
                texture(id + "_core"),
                texture(id)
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

        PoseStack.Pose pose = poseStack.last();

        VertexConsumer buffer = bufferSource.getBuffer(
                Sheets.cutoutBlockSheet()
        );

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

            float[] core = coreBox(kind);

            box(
                    buffer, pose, core, coreSprite, -1,
                    packedLight, packedOverlay, WHITE
            );

            for (Direction dir : DIRECTIONS) {
                if (!be.isVisuallyConnected(kind, dir)) {
                    continue;
                }

                int axis = axisOf(dir);

                float[] arm = armBox(
                        core, dir, be.hasConnector(kind, dir)
                );

                box(
                        buffer, pose, arm, armSprite, axis,
                        packedLight, packedOverlay, WHITE
                );
            }
        }

        // Одна объединённая коннекторная пластина на грань.
        for (Direction dir : DIRECTIONS) {
            float[] plate = null;
            ResourceLocation icon = CONNECTOR;

            for (ConduitKind kind : KINDS) {
                if (!be.hasChannel(kind)
                        || !be.hasConnector(kind, dir)) {
                    continue;
                }

                ConduitMode mode = be.getMode(kind, dir);

                boolean out = mode.extracts(kind);
                boolean in = mode.inserts(kind);

                // Первый цветной режим определяет текстуру пластины.
                // Двунаправленный кабель сохраняет обычную пластину.
                if (icon == CONNECTOR
                        && !(kind == ConduitKind.CABLE && out && in)) {

                    if (out && in) {
                        icon = CONNECTOR_BOTH;
                    } else if (out) {
                        icon = CONNECTOR_EXTRACT;
                    } else if (in) {
                        icon = CONNECTOR_INSERT;
                    }
                }

                float[] part = plateBox(dir, kind);

                plate = plate == null
                        ? part
                        : union(plate, part);
            }

            if (plate != null) {
                box(
                        buffer, pose, plate, atlas.apply(icon), -1,
                        packedLight, packedOverlay, WHITE
                );
            }
        }

        // Отдельный проход жидкости сохраняет альфа-канал тинта.
        if (be.hasChannel(ConduitKind.PIPE)
                && PIPE_TEXTURES.containsKey(be.getPipeType())) {

            renderFluid(
                    be, pose, bufferSource, atlas,
                    packedLight, packedOverlay
            );
        }
    }

    private static void renderFluid(
            BlockEntityConduitBundleSC be,
            PoseStack.Pose pose,
            MultiBufferSource bufferSource,
            Function<ResourceLocation, TextureAtlasSprite> atlas,
            int packedLight,
            int packedOverlay
    ) {
        FluidStack fluid = be.getPipeFluid();

        if (fluid == null || fluid.isEmpty()) {
            return;
        }

        IClientFluidTypeExtensions ext =
                IClientFluidTypeExtensions.of(fluid.getFluid());

        ResourceLocation still = ext.getStillTexture(fluid);

        if (still == null) {
            return;
        }

        TextureAtlasSprite sprite = atlas.apply(still);
        int tint = ext.getTintColor(fluid);

        VertexConsumer buffer = bufferSource.getBuffer(
                Sheets.translucentCullBlockSheet()
        );

        ConduitKind kind = ConduitKind.PIPE;
        float[] core = coreBox(kind);

        box(
                buffer, pose, inset(core), sprite, -1,
                packedLight, packedOverlay, tint
        );

        for (Direction dir : DIRECTIONS) {
            if (!be.isVisuallyConnected(kind, dir)) {
                continue;
            }

            int axis = axisOf(dir);

            float[] arm = armBox(
                    core, dir, be.hasConnector(kind, dir)
            );

            box(
                    buffer, pose, inset(arm, axis), sprite, axis,
                    packedLight, packedOverlay, tint
            );
        }
    }

    private static int axisOf(Direction dir) {
        return switch (dir.getAxis()) {
            case X -> 0;
            case Y -> 1;
            case Z -> 2;
        };
    }

    private static float[] coreBox(ConduitKind kind) {
        return new float[]{
                kind.lo(0),
                kind.lo(1),
                kind.lo(2),
                kind.hi(0),
                kind.hi(1),
                kind.hi(2)
        };
    }

    private static float[] armBox(
            float[] core,
            Direction dir,
            boolean connector
    ) {
        float[] arm = core.clone();

        int axis = axisOf(dir);

        boolean positive =
                dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;

        float depth = connector ? CONNECTOR_DEPTH : 0.0F;

        if (positive) {
            arm[axis] = core[axis + 3];
            arm[axis + 3] = 1.0F - depth;
        } else {
            arm[axis] = depth;
            arm[axis + 3] = core[axis];
        }

        return arm;
    }

    private static float[] plateBox(
            Direction dir,
            ConduitKind kind
    ) {
        float[] b = {
                kind.lo(0) - CONNECTOR_MARGIN,
                kind.lo(1) - CONNECTOR_MARGIN,
                kind.lo(2) - CONNECTOR_MARGIN,
                kind.hi(0) + CONNECTOR_MARGIN,
                kind.hi(1) + CONNECTOR_MARGIN,
                kind.hi(2) + CONNECTOR_MARGIN
        };

        int axis = axisOf(dir);

        boolean positive =
                dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;

        b[axis] = positive
                ? 1.0F - CONNECTOR_DEPTH
                : 0.0F;

        b[axis + 3] = positive
                ? 1.0F
                : CONNECTOR_DEPTH;

        return b;
    }

    private static float[] union(float[] a, float[] b) {
        for (int i = 0; i < 3; i++) {
            a[i] = Math.min(a[i], b[i]);
            a[i + 3] = Math.max(a[i + 3], b[i + 3]);
        }

        return a;
    }

    private static float[] inset(float[] b) {
        return inset(b, -1);
    }

    private static float[] inset(float[] b, int keepAxis) {
        float[] result = b.clone();

        for (int i = 0; i < 3; i++) {
            if (i != keepAxis) {
                result[i] += FLUID_INSET;
                result[i + 3] -= FLUID_INSET;
            }
        }

        return result;
    }

    private static void box(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            float[] b,
            TextureAtlasSprite sprite,
            int axis,
            int light,
            int overlay,
            int color
    ) {
        if (sprite == null
                || b[0] >= b[3]
                || b[1] >= b[4]
                || b[2] >= b[5]) {
            return;
        }

        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        for (Direction dir : DIRECTIONS) {
            int face = dir.get3DDataValue();

            int uAxis = FACE_U_AXIS[face];
            int vAxis = FACE_V_AXIS[face];

            /*
             * Полоса кабеля и окна трубы расположены вдоль U.
             * На продольных гранях U всегда совпадает с осью рукава.
             * Торцы, ядро и пластины сохраняют базовую ориентацию.
             */
            boolean rotate = axis >= 0 && axis == vAxis;

            int shadedColor = shade(color, FACE_SHADE[face]);

            int nx = dir.getStepX();
            int ny = dir.getStepY();
            int nz = dir.getStepZ();

            for (int corner : FACE_CORNERS[face]) {
                float x = b[(corner & 1) != 0 ? 3 : 0];
                float y = b[(corner & 2) != 0 ? 4 : 1];
                float z = b[(corner & 4) != 0 ? 5 : 2];

                boolean highU = (corner & (1 << uAxis)) != 0;
                boolean highV = (corner & (1 << vAxis)) != 0;

                float u;
                float v;

                if (rotate) {
                    u = highV ? u1 : u0;
                    v = highU ? v1 : v0;
                } else {
                    u = highU ? u1 : u0;
                    v = highV ? v0 : v1;
                }

                buffer.addVertex(pose.pose(), x, y, z)
                        .setColor(shadedColor)
                        .setUv(u, v)
                        .setOverlay(overlay)
                        .setLight(light)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }

    private static int shade(int color, float brightness) {
        int alpha = color & 0xFF000000;

        int red = Math.round(
                ((color >>> 16) & 0xFF) * brightness
        );

        int green = Math.round(
                ((color >>> 8) & 0xFF) * brightness
        );

        int blue = Math.round(
                (color & 0xFF) * brightness
        );

        return alpha
                | (red << 16)
                | (green << 8)
                | blue;
    }
}
