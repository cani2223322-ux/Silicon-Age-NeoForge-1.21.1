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
    private static final ModelProperty<int[]> FACE_EXTRAS = new ModelProperty<>();
    private static final ModelProperty<boolean[]> FACE_HIDDEN = new ModelProperty<>();
    private static final Direction[] DIRECTIONS = Direction.values();

    private record Sprites(
            TextureAtlasSprite[] wallSprites,
            TextureAtlasSprite[] roofSprites,
            TextureAtlasSprite[] advExtraSprites
    ) {}

    private final PlantKind plantKind;
    private final PlantPartKind partKind;
    private volatile Sprites sprites;

    public FactoryCtmModelSC(BakedModel original, PlantKind plantKind, PlantPartKind partKind) {
        super(original);
        this.plantKind = plantKind;
        this.partKind = partKind;
    }

    private Sprites sprites() {
        Sprites s = this.sprites;
        if (s != null) return s;
        synchronized (this) {
            s = this.sprites;
            if (s == null) {
                var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
                String prefix = plantKind.prefix();
                TextureAtlasSprite[] walls = new TextureAtlasSprite[16];
                TextureAtlasSprite[] roofs = new TextureAtlasSprite[16];
                for (int mask = 0; mask < 16; mask++) {
                    ResourceLocation wId = SiliconAgeMod.id("block/factory_ctm/" + prefix + "/wall_" + mask);
                    ResourceLocation rId = SiliconAgeMod.id("block/factory_ctm/" + prefix + "/roof_" + mask);
                    walls[mask] = atlas.apply(wId);
                    roofs[mask] = atlas.apply(rId);
                }
                // Height-adaptive sprites for ORES_ADV (7x3x7, 7x4x7, 7x5x7):
                // 0=win_mid, 1=win_left, 2=win_right, 3=win_single, 4=pipe_15/belt_15, 5=panel_15
                TextureAtlasSprite[] extras = new TextureAtlasSprite[6];
                if (plantKind == PlantKind.ORES_ADV || plantKind == PlantKind.CHEMISTRY
                        || plantKind == PlantKind.CHEMISTRY_ADV
                        || plantKind == PlantKind.ELECTRONICS || plantKind == PlantKind.ELECTRONICS_ADV) {
                    String base = "block/factory_ctm/" + prefix + "/";
                    extras[0] = atlas.apply(SiliconAgeMod.id(base + "wall_win_mid"));
                    extras[1] = atlas.apply(SiliconAgeMod.id(base + "wall_win_left"));
                    extras[2] = atlas.apply(SiliconAgeMod.id(base + "wall_win_right"));
                    extras[3] = atlas.apply(SiliconAgeMod.id(base + "wall_win_single"));
                    if (plantKind == PlantKind.ORES_ADV) {
                        extras[4] = atlas.apply(SiliconAgeMod.id(base + "wall_pipe_15"));
                        extras[5] = atlas.apply(SiliconAgeMod.id(base + "wall_panel_15"));
                    } else if (plantKind == PlantKind.ELECTRONICS_ADV || plantKind == PlantKind.CHEMISTRY_ADV) {
                        extras[4] = atlas.apply(SiliconAgeMod.id(base + "wall_belt_15"));
                        extras[5] = atlas.apply(SiliconAgeMod.id(base + "wall_panel_15"));
                    }
                }
                s = new Sprites(walls, roofs, extras);
                this.sprites = s;
            }
            return s;
        }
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
        boolean useExtras = plantKind == PlantKind.ORES_ADV
                || plantKind == PlantKind.CHEMISTRY
                || plantKind == PlantKind.CHEMISTRY_ADV
                || plantKind == PlantKind.ELECTRONICS
                || plantKind == PlantKind.ELECTRONICS_ADV;
        int[] extras = useExtras ? new int[6] : null;
        int belowCount = 0;
        int aboveCount = 0;
        if (plantKind == PlantKind.ORES_ADV || plantKind == PlantKind.ELECTRONICS_ADV
                || plantKind == PlantKind.CHEMISTRY_ADV) {
            for (int dy = 1; dy <= 4; dy++) {
                if (connects(level, pos.below(dy))) belowCount++;
                else break;
            }
            for (int dy = 1; dy <= 4; dy++) {
                if (connects(level, pos.above(dy))) aboveCount++;
                else break;
            }
        }
        int totalH = 1 + belowCount + aboveCount;
        boolean selfIsWindow = false;
        boolean selfIsCasing = partKind == PlantPartKind.CASING;
        for (Direction face : DIRECTIONS) {
            int mask = 0;
            if (face.getAxis().isHorizontal()) {
                if (connects(level, pos.above())) mask |= 1;
                if (connects(level, pos.below())) mask |= 2;
                if (connects(level, pos.relative(face.getClockWise()))) mask |= 4;
                if (connects(level, pos.relative(face.getCounterClockWise()))) mask |= 8;
                if (selfIsCasing && mask == 15) {
                    boolean isPipeTier = plantKind == PlantKind.ORES_ADV && totalH >= 4 && aboveCount == 1;
                    boolean isPanelTier = plantKind == PlantKind.ORES_ADV && totalH >= 5 && belowCount == 1;
                    boolean isMidBelt = (plantKind == PlantKind.ELECTRONICS_ADV || plantKind == PlantKind.CHEMISTRY_ADV)
                            && totalH >= 5 && belowCount == 2 && aboveCount == 2;
                    if (!isPipeTier && !isPanelTier && !isMidBelt) {
                        selfIsWindow = true;
                    }
                }
                if (extras != null) {
                    int ex = -1;
                    if (mask == 15) {
                        // Height-adaptive facade tiers for 7x3x7, 7x4x7, 7x5x7:
                        // ORES_ADV: H=3 y=1 win; H=4 y=1 win + y=2 pipe; H=5 y=1 panel + y=2 win + y=3 pipe
                        // ELECTRONICS_ADV (V2) & CHEMISTRY_ADV (V3): H=3 y=1 win; H=4 y=1,2 dual panoramic win; H=5 y=1 lower win + y=2 mid-belt + y=3 upper win
                        boolean isPipeTier = (plantKind == PlantKind.ORES_ADV && totalH >= 4 && aboveCount == 1)
                                || ((plantKind == PlantKind.ELECTRONICS_ADV || plantKind == PlantKind.CHEMISTRY_ADV)
                                && totalH >= 5 && belowCount == 2 && aboveCount == 2);
                        boolean isPanelTier = plantKind == PlantKind.ORES_ADV && totalH >= 5 && belowCount == 1;
                        if (isPipeTier) {
                            ex = 4;
                        } else if (isPanelTier) {
                            ex = 5;
                        } else {
                            // Panoramic window row: detect whether left/right neighbors are outer pillars
                            BlockPos leftPos = pos.relative(face.getCounterClockWise());
                            BlockPos rightPos = pos.relative(face.getClockWise());
                            boolean leftIsPillar = !connects(level, leftPos.relative(face.getCounterClockWise()));
                            boolean rightIsPillar = !connects(level, rightPos.relative(face.getClockWise()));
                            // Also frame neatly if an adjacent block is a non-casing port (controller/hatch)
                            boolean leftIsCasing = isCasing(level, leftPos);
                            boolean rightIsCasing = isCasing(level, rightPos);
                            boolean openL = leftIsCasing && !leftIsPillar;
                            boolean openR = rightIsCasing && !rightIsPillar;
                            ex = openL && openR ? 0 : (!openL && openR ? 1 : (openL ? 2 : 3));
                        }
                    }
                    extras[face.ordinal()] = ex;
                }
            } else if (face == Direction.UP) {
                if (connects(level, pos.north())) mask |= 1;
                if (connects(level, pos.south())) mask |= 2;
                if (connects(level, pos.west())) mask |= 4;
                if (connects(level, pos.east())) mask |= 8;
                if (extras != null) extras[face.ordinal()] = -1;
            } else {
                if (connects(level, pos.south())) mask |= 1;
                if (connects(level, pos.north())) mask |= 2;
                if (connects(level, pos.west())) mask |= 4;
                if (connects(level, pos.east())) mask |= 8;
                if (extras != null) extras[face.ordinal()] = -1;
            }
            masks[face.ordinal()] = mask;
        }
        boolean[] hidden = null;
        if (selfIsWindow) {
            hidden = new boolean[6];
            for (Direction face : DIRECTIONS) {
                // Hide ONLY the window block's own faces that touch another factory block.
                // Adjacent solid corner pillars, foundation, cornice, and hatches keep their
                // faces 100% solid so viewing diagonally through glass NEVER shows grass or sky!
                if (connects(level, pos.relative(face))) {
                    hidden[face.ordinal()] = true;
                }
            }
        }
        var builder = modelData.derive().with(FACE_MASKS, masks);
        if (extras != null) builder.with(FACE_EXTRAS, extras);
        if (hidden != null) builder.with(FACE_HIDDEN, hidden);
        return builder.build();
    }

    private boolean isCasing(BlockAndTintGetter level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof BlockFactoryPartSC part
                && part.getPlantKind() == plantKind
                && part.getPartKind() == PlantPartKind.CASING;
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
        int[] extras = extraData.get(FACE_EXTRAS);
        boolean[] hidden = extraData.get(FACE_HIDDEN);

        Direction controllerFront = partKind == PlantPartKind.CONTROLLER
                && state.hasProperty(BlockFactoryPartSC.FACING)
                ? state.getValue(BlockFactoryPartSC.FACING)
                : null;

        Sprites s = sprites();
        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            if (hidden != null && hidden[face.ordinal()]) {
                continue;
            }
            if (controllerFront != null && face == controllerFront) {
                out.add(quad);
                continue;
            }
            int mask = masks[face.ordinal()] & 15;
            TextureAtlasSprite target;
            if (face.getAxis().isHorizontal()) {
                int ex = extras != null ? extras[face.ordinal()] : -1;
                if (ex >= 0 && ex < s.advExtraSprites().length && s.advExtraSprites()[ex] != null) {
                    target = s.advExtraSprites()[ex];
                } else {
                    target = s.wallSprites()[mask];
                }
            } else {
                target = s.roofSprites()[mask];
            }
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
