package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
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
 * Native NeoForge connected-texture (CTM Variant 3) model wrapper for all 6 Silicon Age factories.
 * Merges adjacent walls into a single riveted industrial structure with foundation, cornice,
 * diagonal hazard corner pillars, and seamless corrugated panels — shader-safe, zero external mods.
 */
public final class FactoryCtmModelSC extends BakedModelWrapper<BakedModel> {

    private static final ModelProperty<int[]> FACE_MASKS = new ModelProperty<>();
    private static final Direction[] DIRECTIONS = Direction.values();

    private final PlantKind plantKind;
    private final PlantPartKind partKind;
    private final TextureAtlasSprite[] wallSprites = new TextureAtlasSprite[16];
    private final TextureAtlasSprite[] roofSprites = new TextureAtlasSprite[16];
    private boolean spritesResolved;

    public FactoryCtmModelSC(BakedModel original, PlantKind plantKind, PlantPartKind partKind) {
        super(original);
        this.plantKind = plantKind;
        this.partKind = partKind;
    }

    private void ensureSprites() {
        if (spritesResolved) return;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        String prefix = plantKind.prefix();
        for (int mask = 0; mask < 16; mask++) {
            ResourceLocation wId = SiliconAgeMod.id("block/factory_ctm/" + prefix + "/wall_" + mask);
            ResourceLocation rId = SiliconAgeMod.id("block/factory_ctm/" + prefix + "/roof_" + mask);
            wallSprites[mask] = atlas.apply(wId);
            roofSprites[mask] = atlas.apply(rId);
        }
        spritesResolved = true;
    }

    private boolean connects(BlockAndTintGetter level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof BlockFactoryPartSC part && part.getPlantKind() == plantKind;
    }

    @Override
    public @NotNull ModelData getModelData(
            @NotNull BlockAndTintGetter level,
            @NotNull BlockPos pos,
            @NotNull BlockState state,
            @NotNull ModelData modelData
    ) {
        int[] masks = new int[6];
        for (Direction face : DIRECTIONS) {
            int mask = 0;
            if (face.getAxis().isHorizontal()) {
                if (connects(level, pos.above())) mask |= 1;
                if (connects(level, pos.below())) mask |= 2;
                if (connects(level, pos.relative(face.getClockWise()))) mask |= 4;
                if (connects(level, pos.relative(face.getCounterClockWise()))) mask |= 8;
            } else if (face == Direction.UP) {
                if (connects(level, pos.north())) mask |= 1;
                if (connects(level, pos.south())) mask |= 2;
                if (connects(level, pos.west())) mask |= 4;
                if (connects(level, pos.east())) mask |= 8;
            } else {
                if (connects(level, pos.south())) mask |= 1;
                if (connects(level, pos.north())) mask |= 2;
                if (connects(level, pos.west())) mask |= 4;
                if (connects(level, pos.east())) mask |= 8;
            }
            masks[face.ordinal()] = mask;
        }
        return modelData.derive().with(FACE_MASKS, masks).build();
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
        int[] masks = extraData.get(FACE_MASKS);
        if (masks == null) {
            return base;
        }

        Direction controllerFront = partKind == PlantPartKind.CONTROLLER
                && state.hasProperty(BlockFactoryPartSC.FACING)
                ? state.getValue(BlockFactoryPartSC.FACING)
                : null;

        ensureSprites();
        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            if (controllerFront != null && face == controllerFront) {
                out.add(quad);
                continue;
            }
            int mask = masks[face.ordinal()] & 15;
            TextureAtlasSprite target = face.getAxis().isHorizontal()
                    ? wallSprites[mask]
                    : roofSprites[mask];
            if (target == null) {
                out.add(quad);
            } else {
                out.add(remapQuad(quad, target));
            }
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
