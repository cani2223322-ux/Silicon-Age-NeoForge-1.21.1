package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import com.sc.init.SCContent1;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * Native NeoForge connected-texture (CTM) wrapper for formed lead-shell multiblock reactors:
 * - #8 Tokamak XV (7x3x7) — Variant 2 "Cryo-Station XV": dark graphite-lead armor, steel-cobalt ribs,
 *   corner hazard pillars, and seamless panoramic lead glass.
 * - #9 Singular Reactor (SV, 7x5x7) — Variant 2 "Gravity-Cage Crimson Cube": heavy graphite armor plating,
 *   radiation-hazard corner bands, crimson-cyan trim plates, and seamless 3-high panoramic lead glass.
 * Standalone Lead Blocks and Lead Glass outside formed reactors stay 100% vanilla-style (0 X-ray).
 */
public final class TokamakXvCtmModelSC extends BakedModelWrapper<BakedModel> {

    public enum Role { LEAD_BLOCK, LEAD_GLASS, SINGULAR_INTERIOR }

    private static final int KIND_XV = 1;
    private static final int KIND_SINGULAR = 2;
    private static final int HIDE_INTERIOR = -2;

    // Packed: (dx+3) [0..2] | ((dz+3) << 3) [3..5] | ((dy+2) << 6) [6..8] | (kind << 9) [9..10]
    private static final ModelProperty<Integer> REACTOR_POS = new ModelProperty<>();
    private static final ModelProperty<Integer> GLASS_HIDE_MASK = new ModelProperty<>();

    private record Sprites(
            TextureAtlasSprite xvWallPanel,
            TextureAtlasSprite xvWallRib,
            TextureAtlasSprite xvWallCorner,
            TextureAtlasSprite xvWallGlass,
            TextureAtlasSprite xvRoofPanel,
            TextureAtlasSprite xvRoofEdge,
            TextureAtlasSprite sgWallPanel,
            TextureAtlasSprite sgWallHazard,
            TextureAtlasSprite sgWallCorner,
            TextureAtlasSprite sgWallTrim,
            TextureAtlasSprite sgWallGlass,
            TextureAtlasSprite sgRoofPanel,
            TextureAtlasSprite sgRoofEdge
    ) {}

    private final Role role;
    private volatile Sprites sprites;

    public TokamakXvCtmModelSC(BakedModel original, Role role) {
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
                String pXv = "block/tokamak_xv_ctm/";
                String pSg = "block/singular_ctm/";
                s = new Sprites(
                        atlas.apply(SiliconAgeMod.id(pXv + "wall_panel")),
                        atlas.apply(SiliconAgeMod.id(pXv + "wall_rib")),
                        atlas.apply(SiliconAgeMod.id(pXv + "wall_corner")),
                        atlas.apply(SiliconAgeMod.id(pXv + "wall_glass")),
                        atlas.apply(SiliconAgeMod.id(pXv + "roof_panel")),
                        atlas.apply(SiliconAgeMod.id(pXv + "roof_edge")),
                        atlas.apply(SiliconAgeMod.id(pSg + "wall_panel")),
                        atlas.apply(SiliconAgeMod.id(pSg + "wall_hazard")),
                        atlas.apply(SiliconAgeMod.id(pSg + "wall_corner")),
                        atlas.apply(SiliconAgeMod.id(pSg + "wall_trim")),
                        atlas.apply(SiliconAgeMod.id(pSg + "wall_glass")),
                        atlas.apply(SiliconAgeMod.id(pSg + "roof_panel")),
                        atlas.apply(SiliconAgeMod.id(pSg + "roof_edge"))
                );
                this.sprites = s;
            }
            return s;
        }
    }

    private static int findPackedReactorPos(BlockAndTintGetter level, BlockPos pos) {
        // Primary: thread-safe ClientMultiblockRegistrySC (100% reliable under Sodium LevelSlice across chunk borders!)
        ClientMultiblockRegistrySC.ReactorEntry entry = ClientMultiblockRegistrySC.findReactorContaining(pos);
        if (entry != null) {
            BlockPos c = entry.center();
            int rdx = pos.getX() - c.getX();
            int rdy = pos.getY() - c.getY();
            int rdz = pos.getZ() - c.getZ();
            return (rdx + 3) | ((rdz + 3) << 3) | ((rdy + 2) << 6) | (entry.kind() << 9);
        }
        // Fallback: direct lookup when not using Sodium or during non-world renders
        for (int dy = -2; dy <= 2; dy++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    BlockPos c = pos.offset(dx, dy, dz);
                    if (level.getBlockEntity(c) instanceof BlockEntityGeneratorSC g && g.isStructureValid()) {
                        GeneratorType t = g.getGeneratorType();
                        if (t == GeneratorType.TOKAMAK_XV && Math.abs(dy) <= 1) {
                            int rdx = pos.getX() - c.getX();
                            int rdy = pos.getY() - c.getY();
                            int rdz = pos.getZ() - c.getZ();
                            return (rdx + 3) | ((rdz + 3) << 3) | ((rdy + 2) << 6) | (KIND_XV << 9);
                        }
                        if (t == GeneratorType.SINGULAR_REACTOR) {
                            int rdx = pos.getX() - c.getX();
                            int rdy = pos.getY() - c.getY();
                            int rdz = pos.getZ() - c.getZ();
                            return (rdx + 3) | ((rdz + 3) << 3) | ((rdy + 2) << 6) | (KIND_SINGULAR << 9);
                        }
                    }
                }
            }
        }
        return -1;
    }

    @Override
    public @NotNull ModelData getModelData(
            @NotNull BlockAndTintGetter level,
            @NotNull BlockPos pos,
            @NotNull BlockState state,
            @NotNull ModelData modelData
    ) {
        if (role == Role.SINGULAR_INTERIOR) {
            // Hide inner gravity coils & central reactor cube ONLY when Singular Reactor ignition is active!
            ClientMultiblockRegistrySC.ReactorEntry entry = ClientMultiblockRegistrySC.findReactorContaining(pos);
            if (entry != null && entry.kind() == KIND_SINGULAR && entry.active()) {
                return ModelData.builder().with(REACTOR_POS, HIDE_INTERIOR).build();
            }
            return ModelData.EMPTY;
        }
        int packed = findPackedReactorPos(level, pos);
        if (packed < 0) {
            return ModelData.EMPTY;
        }
        int hideMask = 0;
        if (role == Role.LEAD_GLASS) {
            // Selectively hide ONLY seams between adjacent lead glass blocks (0 X-ray on opaque walls/pillars!)
            for (Direction d : Direction.values()) {
                if (level.getBlockState(pos.relative(d)).is(SCContent1.LEAD_GLASS.get())) {
                    hideMask |= (1 << d.get3DDataValue());
                }
            }
        }
        return ModelData.builder()
                .with(REACTOR_POS, packed)
                .with(GLASS_HIDE_MASK, hideMask)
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
        Integer packedObj = extraData.get(REACTOR_POS);
        if (packedObj != null && packedObj == HIDE_INTERIOR) {
            return List.of();
        }
        List<BakedQuad> base = super.getQuads(state, side, rand, extraData, renderType);
        if (state == null || base.isEmpty()) {
            return base;
        }
        if (packedObj == null || packedObj < 0) {
            return base;
        }
        int packed = packedObj;
        int dx = (packed & 7) - 3;
        int dz = ((packed >> 3) & 7) - 3;
        int dy = ((packed >> 6) & 7) - 2;
        int kind = (packed >> 9) & 3;
        int hideMask = extraData.get(GLASS_HIDE_MASK) != null ? extraData.get(GLASS_HIDE_MASK) : 0;

        Sprites s = sprites();

        boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
        boolean rib = (Math.abs(dx) == 3 && Math.abs(dz) == 2) || (Math.abs(dz) == 3 && Math.abs(dx) == 2);
        boolean outerEdge = Math.abs(dx) == 3 || Math.abs(dz) == 3;

        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            if (role == Role.LEAD_GLASS && (hideMask & (1 << face.get3DDataValue())) != 0) {
                continue;
            }
            TextureAtlasSprite target;
            if (kind == KIND_SINGULAR) {
                if (role == Role.LEAD_GLASS) {
                    target = s.sgWallGlass();
                } else if (dy == 2 && face == Direction.UP) {
                    target = (corner || outerEdge) ? s.sgRoofEdge() : s.sgRoofPanel();
                } else if (face.getAxis().isHorizontal()) {
                    if (corner) {
                        target = Math.abs(dy) == 1 ? s.sgWallHazard() : s.sgWallCorner();
                    } else if (Math.abs(dy) == 2 && rib) {
                        target = s.sgWallTrim();
                    } else {
                        target = s.sgWallPanel();
                    }
                } else {
                    target = s.sgRoofPanel();
                }
            } else {
                if (role == Role.LEAD_GLASS) {
                    target = s.xvWallGlass();
                } else if (dy == 1 && face == Direction.UP) {
                    target = (corner || outerEdge) ? s.xvRoofEdge() : s.xvRoofPanel();
                } else if (face.getAxis().isHorizontal()) {
                    if (corner) target = s.xvWallCorner();
                    else if (rib) target = s.xvWallRib();
                    else target = s.xvWallPanel();
                } else {
                    target = s.xvRoofPanel();
                }
            }
            out.add(remapQuad(quad, target));
        }
        return out;
    }

    private static BakedQuad remapQuad(BakedQuad quad, TextureAtlasSprite target) {
        TextureAtlasSprite old = quad.getSprite();
        float oldDu = old.getU1() - old.getU0();
        float oldDv = old.getV1() - old.getV0();
        if (oldDu == 0.0F || oldDv == 0.0F) {
            return quad;
        }
        int[] verts = quad.getVertices().clone();
        float newDu = target.getU1() - target.getU0();
        float newDv = target.getV1() - target.getV0();
        for (int i = 0; i < 4; i++) {
            int base = i * 8;
            float u = Float.intBitsToFloat(verts[base + 4]);
            float v = Float.intBitsToFloat(verts[base + 5]);
            float nu = (u - old.getU0()) / oldDu;
            float nv = (v - old.getV0()) / oldDv;
            verts[base + 4] = Float.floatToRawIntBits(target.getU0() + nu * newDu);
            verts[base + 5] = Float.floatToRawIntBits(target.getV0() + nv * newDv);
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
