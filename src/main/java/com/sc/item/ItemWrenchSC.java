package com.sc.item;

import com.sc.block.BlockConduitBundleSC;
import com.sc.block.IWrenchActionBlockSC;
import com.sc.blockentity.IDismantlableSC;
import com.sc.component.SCDataComponents;
import com.sc.component.SCDataComponents.EuCharge;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class ItemWrenchSC extends Item implements IEnergyItemSC {

    public enum WrenchTier {
        BASIC("wrench", 0L, 0L, Tier.LV),
        ELECTRIC("wrench_electric", 10_000L, 250L, Tier.LV),
        QUANTUM("wrench_quantum", 100_000L, 250L, Tier.HV);

        private final String id;
        private final long maxCharge;
        private final long dismantleCost;
        private final Tier chargeTier;

        WrenchTier(
                String id,
                long maxCharge,
                long dismantleCost,
                Tier chargeTier
        ) {
            this.id = id;
            this.maxCharge = maxCharge;
            this.dismantleCost = dismantleCost;
            this.chargeTier = chargeTier;
        }

        public String id() {
            return id;
        }

        public long maxCharge() {
            return maxCharge;
        }

        public long dismantleCost() {
            return dismantleCost;
        }

        public Tier chargeTier() {
            return chargeTier;
        }
    }

    public static final int MODE_ROTATE = 0, MODE_DISMANTLE = 1;

    private static final String MODE_KEY = "WrenchMode";
    private static final EuCharge EMPTY_CHARGE = new EuCharge(0L, 0L);

    private final WrenchTier wrenchTier;

    public ItemWrenchSC(WrenchTier wrenchTier, Item.Properties properties) {
        super(properties.stacksTo(1));
        this.wrenchTier = Objects.requireNonNull(wrenchTier);
    }

    public WrenchTier getWrenchTier() {
        return wrenchTier;
    }

    @Override
    public Tier getTier(ItemStack stack) {
        return wrenchTier.chargeTier();
    }

    @Override
    public long getEnergy(ItemStack stack) {
        if (wrenchTier.maxCharge() <= 0L) {
            return 0L;
        }

        EuCharge charge = stack.getOrDefault(
                SCDataComponents.EU_CHARGE.get(),
                EMPTY_CHARGE
        );

        return Math.clamp(charge.energy(), 0L, wrenchTier.maxCharge());
    }

    @Override
    public long getMaxEnergy(ItemStack stack) {
        return wrenchTier.maxCharge();
    }

    private void setEnergy(ItemStack stack, long energy) {
        stack.set(
                SCDataComponents.EU_CHARGE.get(),
                new EuCharge(
                        Math.clamp(energy, 0L, wrenchTier.maxCharge()),
                        0L
                )
        );
    }

    @Override
    public long charge(
            ItemStack stack,
            long maxReceive,
            Tier chargerTier,
            boolean simulate
    ) {
        if (maxReceive <= 0L
                || wrenchTier.maxCharge() <= 0L
                || chargerTier == null
                || chargerTier.ordinal() < wrenchTier.chargeTier().ordinal()) {
            return 0L;
        }

        long stored = getEnergy(stack);
        long accepted = Math.min(maxReceive, getMaxEnergy(stack) - stored);

        if (!simulate && accepted > 0L) {
            setEnergy(stack, stored + accepted);
        }

        return accepted;
    }

    @Override
    public long discharge(
            ItemStack stack,
            long maxExtract,
            Tier targetTier,
            boolean simulate
    ) {
        if (maxExtract <= 0L
                || wrenchTier.maxCharge() <= 0L
                || targetTier == null
                || targetTier.ordinal() < wrenchTier.chargeTier().ordinal()) {
            return 0L;
        }

        long stored = getEnergy(stack);
        long extracted = Math.min(maxExtract, stored);

        if (!simulate && extracted > 0L) {
            setEnergy(stack, stored - extracted);
        }

        return extracted;
    }

    private boolean spendCharge(
            ItemStack stack,
            @Nullable Player player,
            long cost
    ) {
        if (cost <= 0L
                || (player != null && player.getAbilities().instabuild)) {
            return true;
        }

        long stored = getEnergy(stack);

        if (stored < cost) {
            if (player != null) {
                player.displayClientMessage(
                        Component.translatable("sc.wrench.nocharge"),
                        true
                );
            }
            return false;
        }

        setEnergy(stack, stored - cost);
        return true;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return wrenchTier.maxCharge() > 0L;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        long capacity = getMaxEnergy(stack);

        if (capacity <= 0L) {
            return 0;
        }

        return (int) Math.round(13.0D * getEnergy(stack) / capacity);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        long capacity = getMaxEnergy(stack);

        if (capacity <= 0L) {
            return 0;
        }

        float fraction = (float) getEnergy(stack) / capacity;
        return Mth.hsvToRgb(fraction / 3.0F, 1.0F, 1.0F);
    }

    public static int getMode(ItemStack stack) {
        CustomData data = stack.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        );

        return data.copyTag().getInt(MODE_KEY) == MODE_DISMANTLE
                ? MODE_DISMANTLE
                : MODE_ROTATE;
    }

    public static void setMode(ItemStack stack, int mode) {
        int normalized = mode == MODE_DISMANTLE
                ? MODE_DISMANTLE
                : MODE_ROTATE;

        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> tag.putInt(MODE_KEY, normalized)
        );
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide) {
            int next = getMode(stack) == MODE_ROTATE
                    ? MODE_DISMANTLE
                    : MODE_ROTATE;

            setMode(stack, next);

            player.displayClientMessage(
                    Component.translatable(
                            "sc.wrench.mode",
                            Component.translatable("sc.wrench.mode." + next)
                    ),
                    true
            );
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult onItemUseFirst(
            ItemStack stack,
            UseOnContext context
    ) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        int mode = getMode(stack);

        if (level.getBlockState(pos).getBlock() instanceof BlockConduitBundleSC bundle
                && (mode == MODE_DISMANTLE || (player != null && player.isShiftKeyDown()))) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (player != null && !canModifyBlock(level, pos, level.getBlockState(pos), player)) {
                return InteractionResult.FAIL;
            }
            long cost = wrenchTier.dismantleCost();
            if (cost > 0L && (player == null || !player.getAbilities().instabuild)
                    && getEnergy(stack) < cost) {
                if (player != null) {
                    player.displayClientMessage(Component.translatable("sc.wrench.nocharge", cost), true);
                }
                return InteractionResult.CONSUME;
            }
            boolean removed = bundle.dismantleAimedChannel(
                    level.getBlockState(pos), level, pos, player, context.getClickLocation()
            );
            if (removed && cost > 0L) {
                spendCharge(stack, player, cost);
            }
            return InteractionResult.CONSUME;
        }

        if ((mode == MODE_DISMANTLE
                || (player != null && player.isShiftKeyDown()))
                && level.getBlockEntity(pos) instanceof IDismantlableSC) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }

            dismantleBlock(level, pos, player, stack);
            return InteractionResult.CONSUME;
        }

        if (mode == MODE_ROTATE) {
            BlockState state = level.getBlockState(pos);
            boolean isActionBlock = state.getBlock() instanceof IWrenchActionBlockSC;
            BlockState rotated = state.rotate(level, pos, Rotation.CLOCKWISE_90);
            if (!isActionBlock && rotated == state) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide && player != null && !canModifyBlock(level, pos, state, player, false)) {
                return InteractionResult.FAIL;
            }
            if (isActionBlock) {
                return ((IWrenchActionBlockSC) state.getBlock()).onWrenchUse(
                                state,
                                level,
                                pos,
                                player,
                                context.getClickedFace()
                        )
                        ? InteractionResult.sidedSuccess(level.isClientSide)
                        : InteractionResult.FAIL;
            }
            if (rotated != state) {
                if (!level.isClientSide) {
                    level.setBlock(pos, rotated, Block.UPDATE_ALL);
                    level.invalidateCapabilities(pos);
                    EnergyNetSC.instance().invalidate(level);
                }

                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        return InteractionResult.PASS;
    }

    public static boolean canModifyBlock(Level level, BlockPos pos, BlockState state, @Nullable Player player) {
        return canModifyBlock(level, pos, state, player, true);
    }

    public static boolean canModifyBlock(Level level, BlockPos pos, BlockState state,
                                          @Nullable Player player, boolean postBreakEvent) {
        if (player == null) return true;
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return false;
        if (level instanceof net.minecraft.server.level.ServerLevel sl) {
            if (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBlockChangeBlocked(sl, pos, player)) {
                return false;
            }
            if (postBreakEvent && net.neoforged.neoforge.common.NeoForge.EVENT_BUS
                    .post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(sl, pos, state, player))
                    .isCanceled()) {
                return false;
            }
        }
        return true;
    }

    public static boolean dismantleBlock(
            Level level,
            BlockPos pos,
            @Nullable Player player,
            ItemStack wrenchStack
    ) {
        if (level.isClientSide) {
            return false;
        }

        if (!(level.getBlockEntity(pos) instanceof IDismantlableSC dismantlable)
                || !dismantlable.canDismantle(player)) {
            return false;
        }
        if (player != null && !canModifyBlock(level, pos, level.getBlockState(pos), player, false)) {
            return false;
        }

        ItemWrenchSC electricWrench = null;
        long cost = 0L;
        if (wrenchStack.getItem() instanceof ItemWrenchSC wrench
                && wrench.wrenchTier.dismantleCost() > 0L) {
            electricWrench = wrench;
            cost = wrench.wrenchTier.dismantleCost();
            if ((player == null || !player.getAbilities().instabuild)
                    && wrench.getEnergy(wrenchStack) < cost) {
                if (player != null) {
                    player.displayClientMessage(
                            Component.translatable("sc.wrench.nocharge", cost),
                            true
                    );
                }
                return false;
            }
        }

        if (player != null && !canModifyBlock(level, pos, level.getBlockState(pos), player, true)) {
            return false;
        }

        ItemStack dropped = dismantlable.createDismantledStack();

        if (dropped.isEmpty()) {
            return false;
        }

        if (!level.removeBlock(pos, false)) {
            return false;
        }

        // Idempotent fallback for blocks whose onRemove does not drop working slots.
        dismantlable.dropLooseWorkingInventory(level, pos);

        if (electricWrench != null && cost > 0L) {
            electricWrench.spendCharge(wrenchStack, player, cost);
        }

        level.invalidateCapabilities(pos);
        EnergyNetSC.instance().invalidate(level);

        if (player != null) {
            if (!player.getInventory().add(dropped)) {
                player.drop(dropped, false);
            }
        } else {
            Block.popResource(level, pos, dropped);
        }

        level.playSound(
                null,
                pos,
                SoundEvents.ITEM_FRAME_REMOVE_ITEM,
                SoundSource.BLOCKS,
                1.0F,
                1.0F
        );

        return true;
    }
}
