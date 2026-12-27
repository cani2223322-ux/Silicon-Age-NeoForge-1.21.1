package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockGeneratorSC;
import com.sc.block.BlockReactorPartSC;
import com.sc.energy.GeneratorType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Native NeoForge connected-texture (CTM) model wrapper for #7 Tokamak (QV, 3x1x3, Variant 4):
 * seamlessly merges the 8 Tokamak Coils around a central Tokamak block into one heavy riveted
 * gunmetal platform with yellow-black corner hazard trim, side cryo-vents, and a continuous
 * top induction plasma channel that lights up on LIT=true.
 */
public final class TokamakCtmModelSC extends BakedModelWrapper<BakedModel> {

    public enum Role { CORE, COIL }

    // Offset of this coil relative to adjacent TOKAMAK center: packed (dx+1) + (dz+1)*3, or -1 if standalone
    private static final ModelProperty<Integer> RING_SLOT = new ModelProperty<>();
    private static final ModelProperty<Boolean> RING_LIT = new ModelProperty<>();

    private record Sprites(
            TextureAtlasSprite coreTopOff,
            TextureAtlasSprite coreTopOn,
            TextureAtlasSprite coreSideOff,
            TextureAtlasSprite coreSideOn,
            TextureAtlasSprite coilTopEdgeOff,
            TextureAtlasSprite coilTopEdgeOn,
            TextureAtlasSprite coilTopCornerOff,
            TextureAtlasSprite coilTopCornerOn,
            TextureAtlasSprite coilSideEdgeOff,
            TextureAtlasSprite coilSideEdgeOn,
            TextureAtlasSprite coilSideCornerOff,
            TextureAtlasSprite coilSideCornerOn
    ) {}

    private final Role role;
    private volatile Sprites sprites;

    public TokamakCtmModelSC(BakedModel original, Role role) {
        super(original);
        this.role = role;
    }

    private Sprites sprites() {
        Sprites s = this.sprites;
        if (s != null) return s;
        synchronized (this) {
            s = this.sprites;
            if (s == null) {
                var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
                String p = "block/tokamak_ctm/";
                s = new Sprites(
                        atlas.apply(SiliconAgeMod.id(p + "core_top_off")),
                        atlas.apply(SiliconAgeMod.id(p + "core_top_on")),
                        atlas.apply(SiliconAgeMod.id(p + "core_side_off")),
                        atlas.apply(SiliconAgeMod.id(p + "core_side_on")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_top_edge_off")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_top_edge_on")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_top_corner_off")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_top_corner_on")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_side_edge_off")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_side_edge_on")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_side_corner_off")),
                        atlas.apply(SiliconAgeMod.id(p + "coil_side_corner_on"))
                );
                this.sprites = s;
            }
            return s;
        }
    }

    private static boolean isTokamakCore(BlockAndTintGetter level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof BlockGeneratorSC gb
                && gb.getGeneratorType() == GeneratorType.TOKAMAK;
    }

    @Override
    public @NotNull ModelData getModelData(
            @NotNull BlockAndTintGetter level,
            @NotNull BlockPos pos,
            @NotNull BlockState state,
            @NotNull ModelData modelData
    ) {
        boolean lit = (state.hasProperty(BlockGeneratorSC.LIT) && state.getValue(BlockGeneratorSC.LIT))
                || (state.hasProperty(BlockReactorPartSC.LIT) && state.getValue(BlockReactorPartSC.LIT));
        if (role == Role.CORE) {
            return ModelData.builder()
                    .with(RING_SLOT, 4)
                    .with(RING_LIT, lit)
                    .build();
        }
        int slot = -1;
        for (int dz = -1; dz <= 1 && slot < 0; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                // If core is at pos + (-dx, 0, -dz), then this coil is at (dx, dz) relative to core
                if (isTokamakCore(level, pos.offset(-dx, 0, -dz))) {
                    slot = (dx + 1) + (dz + 1) * 3;
                    break;
                }
            }
        }
        return ModelData.builder()
                .with(RING_SLOT, slot)
                .with(RING_LIT, lit)
                .build();
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(
            @Nullable BlockState state,
            @Nullable Direction side,
            @NotNull RandomSource rand,
            @NotNull ModelData extraData,
            @Nullable RenderType renderType
    ) {
        List<BakedQuad> base = super.getQuads(state, side, rand, extraData, renderType);
        if (state == null || base.isEmpty()) {
            return base;
        }
        Integer slotObj = extraData.get(RING_SLOT);
        if (slotObj == null || slotObj < 0) {
            return base;
        }
        int slot = slotObj;
        boolean lit = Boolean.TRUE.equals(extraData.get(RING_LIT));
        Sprites s = sprites();

        int dx = (slot % 3) - 1;
        int dz = (slot / 3) - 1;
        boolean corner = (dx != 0 && dz != 0);

        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            TextureAtlasSprite target = null;
            int rotQuarter = 0;

            if (role == Role.CORE) {
                if (face == Direction.UP) {
                    target = lit ? s.coreTopOn() : s.coreTopOff();
                } else if (face.getAxis().isHorizontal()) {
                    target = lit ? s.coreSideOn() : s.coreSideOff();
                }
            } else {
                if (face == Direction.UP) {
                    if (corner) {
                        target = lit ? s.coilTopCornerOn() : s.coilTopCornerOff();
                        // Canonical corner texture is NW (dx=-1, dz=-1):
                        // NW -> 0, NE (1,-1) -> 1 (90 CW), SE (1,1) -> 2 (180), SW (-1,1) -> 3 (270)
                        if (dx == -1 && dz == -1) rotQuarter = 0;
                        else if (dx == 1 && dz == -1) rotQuarter = 1;
                        else if (dx == 1 && dz == 1) rotQuarter = 2;
                        else rotQuarter = 3;
                    } else {
                        target = lit ? s.coilTopEdgeOn() : s.coilTopEdgeOff();
                        // Canonical edge texture runs East-West (for N/S edges dx=0, dz=+-1); rotate 90 for W/E edges
                        rotQuarter = (dz == 0) ? 1 : 0;
                    }
                } else if (face.getAxis().isHorizontal()) {
                    target = corner
                            ? (lit ? s.coilSideCornerOn() : s.coilSideCornerOff())
                            : (lit ? s.coilSideEdgeOn() : s.coilSideEdgeOff());
                }
            }

            if (target == null) {
                out.add(quad);
            } else {
                out.add(remapQuad(quad, target, rotQuarter));
            }
        }
        return out;
    }

    private static BakedQuad remapQuad(BakedQuad quad, TextureAtlasSprite target, int rotQuarter) {
        TextureAtlasSprite old = quad.getSprite();
        float oldDu = old.getU1() - old.getU0();
        float oldDv = old.getV1() - old.getV0();
        if (oldDu == 0.0F || oldDv == 0.0F) {
            return quad;
        }
        int[] verts = quad.getVertices().clone();
        float newDu = target.getU1() - target.getU0();
        float newDv = target.getV1() - target.getV0();
        int rot = rotQuarter & 3;
        for (int i = 0; i < 4; i++) {
            int base = i * 8;
            float u = Float.intBitsToFloat(verts[base + 4]);
            float v = Float.intBitsToFloat(verts[base + 5]);
            float nu = (u - old.getU0()) / oldDu;
            float nv = (v - old.getV0()) / oldDv;
            float ru = switch (rot) {
                case 1 -> nv;
                case 2 -> 1.0F - nu;
                case 3 -> 1.0F - nv;
                default -> nu;
            };
            float rv = switch (rot) {
                case 1 -> 1.0F - nu;
                case 2 -> 1.0F - nv;
                case 3 -> nu;
                default -> nv;
            };
            verts[base + 4] = Float.floatToRawIntBits(target.getU0() + ru * newDu);
            verts[base + 5] = Float.floatToRawIntBits(target.getV0() + rv * newDv);
        }
        return new BakedQuad(
                verts,
                quad.getTintIndex(),
                quad.getDirection(),
                target,
                quad.isShade(),
                quad.hasAmbientOcclusion()
        );
    }
}
