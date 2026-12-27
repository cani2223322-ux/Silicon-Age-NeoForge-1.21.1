package com.sc.item;

import com.sc.block.BlockCableSC;
import com.sc.block.BlockConduitBundleSC;
import com.sc.block.BlockItemTubeSC;
import com.sc.block.BlockPipeSC;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.logistics.ConduitKind;
import com.sc.energy.CableType;
import com.sc.energy.EnergyNetSC;
import com.sc.init.SCContent3;
import com.sc.logistics.PipeType;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

public final class ItemConduitSC extends BlockItem {

    private final ConduitKind kind;
    @Nullable
    private final CableType cableType;
    @Nullable
    private final PipeType pipeType;

    public ItemConduitSC(
            Block legacyBlock,
            ConduitKind kind,
            @Nullable CableType cableType,
            @Nullable PipeType pipeType,
            Item.Properties props
    ) {
        super(legacyBlock, props);
        this.kind = Objects.requireNonNull(kind);
        this.cableType = cableType;
        this.pipeType = pipeType;

        if ((kind == ConduitKind.CABLE) != (cableType != null)
                || (kind == ConduitKind.PIPE) != (pipeType != null)) {
            throw new IllegalArgumentException("Invalid conduit subtype");
        }
    }

    public static BlockItem create(Block block) {
        Item.Properties props = new Item.Properties();

        if (block instanceof BlockCableSC cable) {
            return new ItemConduitSC(
                    block, ConduitKind.CABLE,
                    cable.getCableType(), null, props
            );
        }
        if (block instanceof BlockPipeSC pipe) {
            return new ItemConduitSC(
                    block, ConduitKind.PIPE,
                    null, pipe.getPipeType(), props
            );
        }
        if (block instanceof BlockItemTubeSC) {
            return new ItemConduitSC(
                    block, ConduitKind.TUBE,
                    null, null, props
            );
        }
        return new BlockItem(block, props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos clickedPos = ctx.getClickedPos();
        Direction face = ctx.getClickedFace();

        if (ctx.getItemInHand().isEmpty()) {
            return InteractionResult.FAIL;
        }

        InteractionResult result = tryMerge(ctx, clickedPos);
        if (result != InteractionResult.PASS) {
            return result;
        }

        BlockPlaceContext placement = new BlockPlaceContext(ctx);
        BlockPos placePos = placement.getClickedPos();

        if (!placePos.equals(clickedPos)) {
            result = tryMerge(ctx, placePos);
            if (result != InteractionResult.PASS) {
                return result;
            }
        }

        if (!placement.canPlace()
                || !canEdit(ctx, placePos)
                || !level.getBlockState(placePos).canBeReplaced(placement)) {
            return InteractionResult.FAIL;
        }

        return placeBundle(ctx, placePos, null, null, null);
    }

    private InteractionResult tryMerge(
            UseOnContext ctx,
            BlockPos pos
    ) {
        Level level = ctx.getLevel();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();

        if (block instanceof BlockConduitBundleSC) {
            if (!(level.getBlockEntity(pos)
                    instanceof BlockEntityConduitBundleSC be)) {
                return InteractionResult.FAIL;
            }

            if (be.hasChannel(kind)) {
                return InteractionResult.PASS;
            }

            if (!canEdit(ctx, pos)) {
                return InteractionResult.FAIL;
            }

            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }

            Player player = ctx.getPlayer();
            BlockSnapshot snapshot = BlockSnapshot.create(
                    level.dimension(), level, pos
            );

            if (player != null && EventHooks.onBlockPlace(
                    player, snapshot, ctx.getClickedFace()
            )) {
                return InteractionResult.FAIL;
            }

            if (level.getBlockEntity(pos) != be || be.hasChannel(kind)) {
                return InteractionResult.FAIL;
            }

            be.addChannel(kind, cableType, pipeType);
            return finish(ctx, pos, be);
        }

        ConduitKind oldKind;
        CableType oldCable = null;
        PipeType oldPipe = null;

        if (block instanceof BlockCableSC cable) {
            oldKind = ConduitKind.CABLE;
            oldCable = cable.getCableType();
        } else if (block instanceof BlockPipeSC pipe) {
            oldKind = ConduitKind.PIPE;
            oldPipe = pipe.getPipeType();
        } else if (block instanceof BlockItemTubeSC) {
            oldKind = ConduitKind.TUBE;
        } else {
            return InteractionResult.PASS;
        }

        if (oldKind == kind) {
            return InteractionResult.PASS;
        }

        if (!canEdit(ctx, pos)) {
            return InteractionResult.FAIL;
        }

        return placeBundle(ctx, pos, oldKind, oldCable, oldPipe);
    }

    private InteractionResult placeBundle(
            UseOnContext ctx,
            BlockPos pos,
            @Nullable ConduitKind oldKind,
            @Nullable CableType oldCable,
            @Nullable PipeType oldPipe
    ) {
        Level level = ctx.getLevel();

        BlockState state = SCContent3.CONDUIT_BUNDLE.get()
                .defaultBlockState();

        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(
                    BlockStateProperties.WATERLOGGED,
                    level.getFluidState(pos).getType() == Fluids.WATER
            );
        }

        if (!state.canSurvive(level, pos)) {
            return InteractionResult.FAIL;
        }

        VoxelShape shape = state.getCollisionShape(
                level, pos, CollisionContext.empty()
        );

        if (!shape.isEmpty() && !level.isUnobstructed(
                null, shape.move(pos.getX(), pos.getY(), pos.getZ())
        )) {
            return InteractionResult.FAIL;
        }

        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        // Snapshot existing single-conduit BE state before replacing it with a ConduitBundle (P1-5)
        net.neoforged.neoforge.fluids.FluidStack savedFluid = net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        int savedCorrosion = 0;
        com.sc.logistics.ConduitMode[] savedPipeModes = null;
        com.sc.logistics.ConduitMode[] savedTubeModes = null;
        int savedCableBlocked = 0;
        net.minecraft.world.level.block.entity.BlockEntity existingBe = level.getBlockEntity(pos);
        if (existingBe instanceof com.sc.blockentity.BlockEntityPipeSC oldP) {
            savedFluid = oldP.getInternalBufferTank().getFluid().copy();
            savedCorrosion = oldP.getCorrosionTicks();
            savedPipeModes = new com.sc.logistics.ConduitMode[6];
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                savedPipeModes[d.get3DDataValue()] = oldP.getPipeMode(d);
            }
        } else if (existingBe instanceof com.sc.blockentity.BlockEntityItemTubeSC oldT) {
            savedTubeModes = new com.sc.logistics.ConduitMode[6];
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                savedTubeModes[d.get3DDataValue()] = oldT.getTubeMode(d);
            }
        } else if (existingBe instanceof com.sc.blockentity.BlockEntityCableSC oldC) {
            savedCableBlocked = oldC.getBlockedSidesMask();
        }

        BlockSnapshot snapshot = BlockSnapshot.create(
                level.dimension(), level, pos
        );

        if (!level.setBlock(pos, state, Block.UPDATE_CLIENTS)) {
            return InteractionResult.FAIL;
        }

        if (!(level.getBlockEntity(pos)
                instanceof BlockEntityConduitBundleSC be)) {
            snapshot.restore(Block.UPDATE_ALL);
            return InteractionResult.FAIL;
        }

        if (oldKind != null) {
            be.addChannel(oldKind, oldCable, oldPipe);
            if (oldKind == ConduitKind.PIPE) {
                be.importPipeState(savedFluid, savedCorrosion);
                if (savedPipeModes != null) {
                    for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                        be.setMode(ConduitKind.PIPE, d, savedPipeModes[d.get3DDataValue()]);
                    }
                }
            } else if (oldKind == ConduitKind.TUBE && savedTubeModes != null) {
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                    be.setMode(ConduitKind.TUBE, d, savedTubeModes[d.get3DDataValue()]);
                }
            } else if (oldKind == ConduitKind.CABLE && savedCableBlocked != 0) {
                be.importCableBlockedSides(savedCableBlocked);
            }
        }

        be.addChannel(kind, cableType, pipeType);

        return finish(ctx, pos, be);
    }

    private static boolean canEdit(UseOnContext ctx, BlockPos pos) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();

        return !level.isOutsideBuildHeight(pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && (player == null
                    || (level.mayInteract(player, pos)
                        && player.mayUseItemAt(
                                pos,
                                ctx.getClickedFace(),
                                ctx.getItemInHand()
                        )));
    }

    private static InteractionResult finish(
            UseOnContext ctx,
            BlockPos pos,
            BlockEntityConduitBundleSC be
    ) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        BlockState state = level.getBlockState(pos);

        be.setChanged();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
        level.updateNeighborsAt(pos, state.getBlock());
        level.invalidateCapabilities(pos);

        EnergyNetSC.instance().invalidate(level);

        SoundType sound = SoundType.METAL;

        level.playSound(
                null,
                pos,
                sound.getPlaceSound(),
                SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F
        );

        if (player == null || !player.getAbilities().instabuild) {
            ctx.getItemInHand().shrink(1);
        }

        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        super.appendHoverText(stack, context, tooltip, flag);

        if (cableType != null) {
            tooltip.add(Component.literal(
                    "Тир: " + cableType.tier.name()
                            + " | " + cableType.tier.getVoltage() + " EU/t"
            ).withStyle(ChatFormatting.AQUA));

            tooltip.add(Component.literal(
                    "Макс.: " + cableType.maxThroughput() + " EU/t ("
                            + cableType.maxAmps + "A) | Потери: "
                            + cableType.lossPerBlock + " EU/блок"
            ).withStyle(ChatFormatting.GRAY));

        } else if (pipeType != null) {
            tooltip.add(Component.literal(
                    "Пропускная способность: "
                            + pipeType.throughputMbPerTick + " мБ/т"
            ).withStyle(ChatFormatting.AQUA));

            tooltip.add(Component.literal(
                    pipeType == PipeType.PTFE
                            ? "Химостойкая"
                            : "Подвержена кислотной коррозии"
            ).withStyle(
                    pipeType == PipeType.PTFE
                            ? ChatFormatting.GREEN
                            : ChatFormatting.YELLOW
            ));

        } else {
            tooltip.add(Component.literal(
                    "Пневматическая транспортировка предметов"
            ).withStyle(ChatFormatting.AQUA));

            tooltip.add(Component.literal(
                    "Встроенный фильтр: 16 слотов"
            ).withStyle(ChatFormatting.GRAY));
        }
    }
}
