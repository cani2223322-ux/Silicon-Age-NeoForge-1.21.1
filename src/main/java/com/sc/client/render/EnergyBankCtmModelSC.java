package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.energy.EnergyBankMathSC;
import com.sc.init.SCContent2;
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
 * Native NeoForge connected-texture (CTM) wrapper for #10 Energy Bank (3x3x3, 5x5x5, 7x7x7)
 * — Variant C "Brushed Titanium Frame + Seamless Panoramic Glass + Hollow Core Chamber":
 * - When part of a formed Energy Bank:
 *   - CASING: brushed matte dark-titanium corner/edge armor plates.
 *   - GLASS: seamless panoramic glass hiding ONLY seams between adjacent Energy Bank Glass blocks (0 X-ray).
 *   - CELL4 / CELL16: hidden inside the formed cube so the central pulsing red-violet energy core
 *     rendered by EnergyBankRendererSC is clearly visible through all 6 glass faces!
 * - Standalone Energy Bank blocks outside a formed cube remain 100% standard visible blocks.
 */
public final class EnergyBankCtmModelSC extends BakedModelWrapper<BakedModel> {

    public enum Role { CASING, GLASS, CELL }

    // Packed: 0 = not formed; else (1) | (corner << 1) | (glassHideMask << 2)
    private static final ModelProperty<Integer> BANK_DATA = new ModelProperty<>();

    private record Sprites(
            TextureAtlasSprite casingEdge,
            TextureAtlasSprite casingCorner,
            TextureAtlasSprite glassClear
    ) {}

    private final Role role;
    private volatile Sprites sprites;

    public EnergyBankCtmModelSC(BakedModel original, Role role) {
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
                String p = "block/energy_bank_ctm/";
                s = new Sprites(
                        atlas.apply(SiliconAgeMod.id(p + "casing_edge")),
                        atlas.apply(SiliconAgeMod.id(p + "casing_corner")),
                        atlas.apply(SiliconAgeMod.id(p + "glass_clear"))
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
        BlockPos o;
        int n;
        // Primary: thread-safe ClientMultiblockRegistrySC (100% reliable under Sodium LevelSlice!)
        ClientMultiblockRegistrySC.BankEntry entry = ClientMultiblockRegistrySC.findEnergyBankContaining(pos);
        if (entry != null) {
            o = entry.origin();
            n = entry.size();
        } else {
            BlockEntityEnergyBankControllerSC ctrl =
                    BlockEntityEnergyBankControllerSC.findFormedControllerContaining(level, pos);
            if (ctrl == null) {
                return ModelData.EMPTY;
            }
            o = ctrl.getOrigin();
            n = ctrl.getSize();
        }
        int dx = pos.getX() - o.getX();
        int dy = pos.getY() - o.getY();
        int dz = pos.getZ() - o.getZ();
        int b = EnergyBankMathSC.boundaries(n, dx, dy, dz);
        int isCorner = (b == 3) ? 1 : 0;

        int hideMask = 0;
        if (role == Role.GLASS) {
            for (Direction d : Direction.values()) {
                if (level.getBlockState(pos.relative(d)).is(SCContent2.ENERGY_BANK_GLASS.get())) {
                    hideMask |= (1 << d.get3DDataValue());
                }
            }
        }
        int packed = 1 | (isCorner << 1) | (hideMask << 2);
        return ModelData.builder().with(BANK_DATA, packed).build();
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(
            @Nullable BlockState state,
            @Nullable Direction side,
            @NotNull RandomSource rand,
            @NotNull ModelData extraData,
            @Nullable RenderType renderType
    ) {
        Integer packedObj = extraData.get(BANK_DATA);
        if (state == null || packedObj == null || (packedObj & 1) == 0) {
            return super.getQuads(state, side, rand, extraData, renderType);
        }
        if (role == Role.CELL) {
            // Inside a formed Energy Bank, internal cells become invisible so the glowing core shines cleanly
            return List.of();
        }
        List<BakedQuad> base = super.getQuads(state, side, rand, extraData, renderType);
        if (base.isEmpty()) {
            return base;
        }
        int packed = packedObj;
        boolean corner = ((packed >> 1) & 1) != 0;
        int hideMask = (packed >> 2) & 0x3F;

        Sprites s = sprites();

        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            if (role == Role.GLASS && (hideMask & (1 << face.get3DDataValue())) != 0) {
                continue;
            }
            TextureAtlasSprite target = role == Role.GLASS
                    ? s.glassClear()
                    : (corner ? s.casingCorner() : s.casingEdge());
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
