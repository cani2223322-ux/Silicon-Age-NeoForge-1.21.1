package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityTransformerSC;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Dynamic per-face BakedModelWrapper for all 7 Silicon Age Transformers (LV-MV .. XV-SV).
 * Remaps each of the 6 cube faces independently to Variant 1 Substation textures:
 * - ROLE_HIGH + step-down -> transformer_<pair>_front_down (3-socket + yellow-black hazard trim)
 * - ROLE_HIGH + step-up   -> transformer_<pair>_front_up   (3-socket + cyan-black hazard trim)
 * - ROLE_LOW              -> transformer_<pair>_side       (1-socket + lower-tier trim)
 * - ROLE_OFF              -> transformer_<pair>_off        (bolted blind cover plate, no port)
 * 100% pure BakedQuad UV remap, Sodium-safe, shader-safe.
 */
public final class TransformerModelSC extends BakedModelWrapper<BakedModel> {

    private record Sprites(
            TextureAtlasSprite highDown,
            TextureAtlasSprite highUp,
            TextureAtlasSprite low,
            TextureAtlasSprite off
    ) {}

    private final String pairSlug;
    private volatile Sprites sprites;

    public TransformerModelSC(BakedModel original, String pairSlug) {
        super(original);
        this.pairSlug = pairSlug;
    }

    private Sprites sprites() {
        Sprites s = this.sprites;
        if (s != null) {
            return s;
        }
        synchronized (this) {
            s = this.sprites;
            if (s == null) {
                var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
                String p = "block/transformer_" + pairSlug + "_";
                s = new Sprites(
                        atlas.apply(SiliconAgeMod.id(p + "front_down")),
                        atlas.apply(SiliconAgeMod.id(p + "front_up")),
                        atlas.apply(SiliconAgeMod.id(p + "side")),
                        atlas.apply(SiliconAgeMod.id(p + "off"))
                );
                this.sprites = s;
            }
            return s;
        }
    }

    @Override
    public @NotNull ModelData getModelData(
            @NotNull BlockAndTintGetter level,
            @NotNull BlockPos pos,
            @NotNull BlockState state,
            @NotNull ModelData modelData
    ) {
        if (modelData.has(BlockEntityTransformerSC.PROP_SIDE_MASK)) {
            return modelData;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof BlockEntityTransformerSC tr) {
            return tr.getModelData();
        }
        return modelData;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(
            @Nullable BlockState state,
            @Nullable Direction side,
            @NotNull RandomSource rand,
            @NotNull ModelData extraData,
            @Nullable RenderType renderType
    ) {
        Integer maskObj = extraData.get(BlockEntityTransformerSC.PROP_SIDE_MASK);
        if (state == null || maskObj == null) {
            return super.getQuads(state, side, rand, extraData, renderType);
        }
        List<BakedQuad> base = super.getQuads(state, side, rand, extraData, renderType);
        if (base.isEmpty()) {
            return base;
        }
        int mask = maskObj;
        boolean stepUp = Boolean.TRUE.equals(extraData.get(BlockEntityTransformerSC.PROP_STEP_UP));
        Sprites s = sprites();

        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            int role = BlockEntityTransformerSC.unpackSideRole(mask, face);
            TextureAtlasSprite target = switch (role) {
                case BlockEntityTransformerSC.ROLE_HIGH -> stepUp ? s.highUp() : s.highDown();
                case BlockEntityTransformerSC.ROLE_OFF -> s.off();
                default -> s.low();
            };
            out.add(remapQuad(quad, target));
        }
        return out;
    }

    private static BakedQuad remapQuad(BakedQuad quad, TextureAtlasSprite target) {
        TextureAtlasSprite old = quad.getSprite();
        if (old == target) {
            return quad;
        }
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
