package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgeControllerSC;
import com.sc.bridge.BridgeCoreSC;
import com.sc.init.SCContent8;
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
 * Sodium-safe connected-texture (CTM) wrapper for #11 Ground Bridge (5x5) and #12 Space Bridge (7x7)
 * — Variant 2 ("Quantum Crown") in 1.7.10 emerald-green & dark-green palette.
 * Queries ClientMultiblockRegistrySC so chunk borders never break under Sodium LevelSlice.
 * Chains cleanly with TokamakXvCtmModelSC on GRAVITY_COIL by delegating super.getModelData() when
 * a coil is not part of a formed bridge.
 */
public final class BridgeCtmModelSC extends BakedModelWrapper<BakedModel> {

    public enum Role { RING_COIL, PODIUM, FOCUSER, VORTEX }

    private static final int HIDE_VORTEX = -2;
    private static final ModelProperty<Integer> BRIDGE_INFO = new ModelProperty<>();

    private record Sprites(
            TextureAtlasSprite ringArmor,
            TextureAtlasSprite emitterOff,
            TextureAtlasSprite emitterOn,
            TextureAtlasSprite podiumPanel,
            TextureAtlasSprite podiumTop
    ) {}

    private final Role role;
    private volatile Sprites sprites;

    public BridgeCtmModelSC(BakedModel original, Role role) {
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
                String base = "block/bridge_ctm/";
                s = new Sprites(
                        atlas.apply(SiliconAgeMod.id(base + "ring_armor")),
                        atlas.apply(SiliconAgeMod.id(base + "emitter_off")),
                        atlas.apply(SiliconAgeMod.id(base + "emitter_on")),
                        atlas.apply(SiliconAgeMod.id(base + "podium_panel")),
                        atlas.apply(SiliconAgeMod.id(base + "podium_top"))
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
        if (role == Role.VORTEX) {
            // Hide tiled 1x1 block quads for both End A (inside ring) and End B (far return portal rendered by BridgeVortexRendererSC)
            if (ClientMultiblockRegistrySC.isInsideOpenBridgeVortex(pos)
                    || level.getBlockEntity(pos) instanceof com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeVortexBlockEntity) {
                return ModelData.builder().with(BRIDGE_INFO, HIDE_VORTEX).build();
            }
            return super.getModelData(level, pos, state, modelData);
        }

        ClientMultiblockRegistrySC.BridgeEntry entry = ClientMultiblockRegistrySC.findBridgeContaining(pos);
        if (entry == null) {
            // Preserve upstream model data (e.g. TokamakXvCtmModelSC on GRAVITY_COIL inside Singular Reactor!)
            return super.getModelData(level, pos, state, modelData);
        }

        int innerMask = 0;
        if (role == Role.RING_COIL) {
            int n = entry.ringSize();
            int r = n / 2;
            BlockPos c = entry.controllerPos();
            int dx = pos.getX() - c.getX();
            int dy = pos.getY() - c.getY();
            int dz = pos.getZ() - c.getZ();
            int u = entry.axis() == Direction.Axis.X ? dx : dz;
            int d = entry.axis() == Direction.Axis.X ? dz : dx;
            if (d == 0 && dy >= 1 && dy <= n) {
                if (dy == 1 && Math.abs(u) < r) {
                    innerMask |= (1 << Direction.UP.get3DDataValue());
                }
                if (dy == n && Math.abs(u) < r) {
                    innerMask |= (1 << Direction.DOWN.get3DDataValue());
                }
                if (u == -r && dy > 1 && dy < n) {
                    Direction inward = entry.axis() == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
                    innerMask |= (1 << inward.get3DDataValue());
                }
                if (u == r && dy > 1 && dy < n) {
                    Direction inward = entry.axis() == Direction.Axis.X ? Direction.WEST : Direction.NORTH;
                    innerMask |= (1 << inward.get3DDataValue());
                }
            }
        }

        int packed = innerMask
                | (entry.vortexOpen() ? 64 : 0)
                | (entry.kind() == BridgeCoreSC.SPACE ? 128 : 0);
        return ModelData.builder().with(BRIDGE_INFO, packed).build();
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(
            @Nullable BlockState state,
            @Nullable Direction side,
            @NotNull RandomSource rand,
            @NotNull ModelData extraData,
            @Nullable RenderType renderType
    ) {
        Integer packedObj = extraData.get(BRIDGE_INFO);
        if (packedObj != null && packedObj == HIDE_VORTEX) {
            return List.of();
        }
        List<BakedQuad> base = super.getQuads(state, side, rand, extraData, renderType);
        if (state == null || base.isEmpty() || packedObj == null || packedObj < 0) {
            return base;
        }

        int packed = packedObj;
        int innerMask = packed & 63;
        boolean vortexOpen = (packed & 64) != 0;

        Sprites s = sprites();

        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad quad : base) {
            Direction face = quad.getDirection();
            if (role == Role.PODIUM) {
                // Keep controller front screen & horizontal energy/gas port sockets crisp & recognizable
                if (state.getBlock() instanceof BlockBridgeControllerSC
                        && state.hasProperty(BlockBridgeControllerSC.FACING)
                        && face == state.getValue(BlockBridgeControllerSC.FACING)) {
                    out.add(quad);
                    continue;
                }
                if ((state.is(SCContent8.BRIDGE_ENERGY_PORT.get()) || state.is(SCContent8.BRIDGE_GAS_PORT.get()))
                        && face.getAxis().isHorizontal()) {
                    out.add(quad);
                    continue;
                }
                out.add(remapQuad(quad, face == Direction.UP ? s.podiumTop() : s.podiumPanel()));
            } else if (role == Role.FOCUSER) {
                TextureAtlasSprite target = (face == Direction.UP || face == Direction.DOWN)
                        ? (vortexOpen ? s.emitterOn() : s.emitterOff())
                        : s.ringArmor();
                out.add(remapQuad(quad, target));
            } else {
                boolean isInner = (innerMask & (1 << face.get3DDataValue())) != 0;
                TextureAtlasSprite target = isInner
                        ? (vortexOpen ? s.emitterOn() : s.emitterOff())
                        : s.ringArmor();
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
