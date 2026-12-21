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
 * Native NeoForge connected-texture (CTM) wrapper for #8 Tokamak XV (7x3x7) — Variant 2 "Cryo-Station XV":
 * - Applies dark graphite-lead armor plating, steel-cobalt structural ribs, corner hazard pillars,
 *   and clean panoramic lead-glass (with selective inter-glass face hiding, 0 X-ray) ONLY to Lead Block
 *   and Lead Glass blocks that belong to a formed Tokamak XV.
 * - Standalone Lead Blocks and Lead Glass outside a formed Tokamak XV remain 100% vanilla-style.
 */
public final class TokamakXvCtmModelSC extends BakedModelWrapper<BakedModel> {

    public enum Role { LEAD_BLOCK, LEAD_GLASS }

    // Packed (dx+3) | ((dz+3) << 3) | ((dy+1) << 6), or -1 if not part of a formed Tokamak XV
    private static final ModelProperty<Integer> XV_POS = new ModelProperty<>();
    private static final ModelProperty<Integer> GLASS_HIDE_MASK = new ModelProperty<>();

    private final Role role;
    private TextureAtlasSprite wallPanel, wallRib, wallCorner, wallGlass, roofPanel, roofEdge;
    private boolean resolved;

    public TokamakXvCtmModelSC(BakedModel original, Role role) {
        super(original);
        this.role = role;
    }

    private void ensureSprites() {
        if (resolved) return;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        String p = "block/tokamak_xv_ctm/";
        wallPanel = atlas.apply(SiliconAgeMod.id(p + "wall_panel"));
        wallRib = atlas.apply(SiliconAgeMod.id(p + "wall_rib"));
        wallCorner = atlas.apply(SiliconAgeMod.id(p + "wall_corner"));
        wallGlass = atlas.apply(SiliconAgeMod.id(p + "wall_glass"));
        roofPanel = atlas.apply(SiliconAgeMod.id(p + "roof_panel"));
        roofEdge = atlas.apply(SiliconAgeMod.id(p + "roof_edge"));
        resolved = true;
    }

    private static @Nullable BlockPos findFormedXvCenter(BlockAndTintGetter level, BlockPos pos) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    BlockPos c = pos.offset(dx, dy, dz);
                    if (level.getBlockEntity(c) instanceof BlockEntityGeneratorSC g
                            && g.getGeneratorType() == GeneratorType.TOKAMAK_XV
                            && g.isStructureValid()) {
                        return c;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public @NotNull ModelData getModelData(
            @NotNull BlockAndTintGetter level,
            @NotNull BlockPos pos,
            @NotNull BlockState state,
            @NotNull ModelData modelData
    ) {
        BlockPos center = findFormedXvCenter(level, pos);
        if (center == null) {
            return ModelData.EMPTY;
        }
        int dx = pos.getX() - center.getX();
        int dy = pos.getY() - center.getY();
        int dz = pos.getZ() - center.getZ();
        int packed = (dx + 3) | ((dz + 3) << 3) | ((dy + 1) << 6);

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
                .with(XV_POS, packed)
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
        List<BakedQuad> base = super.getQuads(state, side, rand, extraData, renderType);
        if (state == null || base.isEmpty()) {
            return base;
        }
        Integer packedObj = extraData.get(XV_POS);
        if (packedObj == null || packedObj < 0) {
            return base;
        }
        int packed = packedObj;
        int dx = (packed & 7) - 3;
        int dz = ((packed >> 3) & 7) - 3;
        int dy = ((packed >> 6) & 3) - 1;
        int hideMask = extraData.get(GLASS_HIDE_MASK) != null ? extraData.get(GLASS_HIDE_MASK) : 0;

        ensureSprites();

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
            if (role == Role.LEAD_GLASS) {
                target = wallGlass;
            } else if (dy == 1 && face == Direction.UP) {
                target = (corner || outerEdge) ? roofEdge : roofPanel;
            } else if (face.getAxis().isHorizontal()) {
                if (corner) target = wallCorner;
                else if (rib) target = wallRib;
                else target = wallPanel;
            } else {
                target = roofPanel;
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
