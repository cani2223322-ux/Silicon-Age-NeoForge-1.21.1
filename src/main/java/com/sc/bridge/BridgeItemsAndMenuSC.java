package com.sc.bridge;

import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.component.SCDataComponents;
import com.sc.component.SCDataComponents.EuCharge;
import com.sc.component.SCDataComponents.LinkTarget;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.init.SCContent8;
import com.sc.menu.Phase7MenusSC;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

public final class BridgeItemsAndMenuSC {
    private BridgeItemsAndMenuSC() {}

    public static final int BTN_CALIBRATE = 10, BTN_OPEN = 11, BTN_CLOSE = 12;
    public static final int BTN_CYCLE_DIM = 13, BTN_TARGET_SELF = 14;
    public static final int BTN_ADJ_X = 15, BTN_ADJ_Y = 16, BTN_ADJ_Z = 17;
    public static final int BTN_TAB = 18;
    public static final int BTN_CLEAR_GAS_BASE = 30; // 30..35

    public static class ItemCoordinatorSC extends Item {
        public ItemCoordinatorSC(Properties props) { super(props.stacksTo(16)); }

        public static void recordTarget(ItemStack stack, ServerLevel level,
                                        BlockPos pos, String label) {
            stack.set(SCDataComponents.LINK_TARGET.get(),
                    new LinkTarget(GlobalPos.of(level.dimension(), pos.immutable()), label));
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putBoolean("Safe3", BridgeCoreSC.isSpaceSafe(level, pos, 3));
                tag.putBoolean("Safe5", BridgeCoreSC.isSpaceSafe(level, pos, 5));
            });
        }

        public static @Nullable LinkTarget getTarget(ItemStack stack) {
            return stack.get(SCDataComponents.LINK_TARGET.get());
        }

        private static void record(Player player, ItemStack stack, ServerLevel level, BlockPos pos) {
            recordTarget(stack, level, pos, pos.toShortString());
            player.displayClientMessage(Component.literal("Координаты записаны: "
                    + level.dimension().location() + " " + pos.toShortString()), true);
        }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            Player player = ctx.getPlayer();
            if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
            if (ctx.getLevel() instanceof ServerLevel level)
                record(player, ctx.getItemInHand(), level, ctx.getClickedPos().above());
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                               InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
            if (level instanceof ServerLevel sl) record(player, stack, sl, player.blockPosition());
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    // Пакеты и сигнатуры IEnergyItemSC/Tier предполагаются, исходники не переданы.
    public static class ItemBridgeRemoteSC extends Item implements IEnergyItemSC {
        private static final long CAPACITY = 1_000_000L, COST = 10_000L;

        public ItemBridgeRemoteSC(Properties props) { super(props.stacksTo(1)); }

        @Override public Tier getTier(ItemStack stack) { return Tier.EV; }
        @Override public long getMaxEnergy(ItemStack stack) { return CAPACITY; }

        @Override public long getEnergy(ItemStack stack) {
            EuCharge data = stack.get(SCDataComponents.EU_CHARGE.get());
            return data == null ? 0L : Math.min(CAPACITY, data.energy());
        }

        public long getCharge(ItemStack stack) { return getEnergy(stack); }

        public void setCharge(ItemStack stack, long energy) {
            stack.set(SCDataComponents.EU_CHARGE.get(),
                    new EuCharge(Math.clamp(energy, 0L, CAPACITY), 0L));
        }

        @Override public long charge(ItemStack stack, long amount, Tier sourceTier,
                                     boolean simulate) {
            if (amount <= 0 || sourceTier == null) return 0L;
            long energy = getCharge(stack), accepted = Math.min(amount, CAPACITY - energy);
            if (!simulate && accepted > 0) setCharge(stack, energy + accepted);
            return accepted;
        }

        @Override public long discharge(ItemStack stack, long amount, Tier targetTier,
                                        boolean simulate) {
            if (amount <= 0 || targetTier == null) return 0L;
            long energy = getCharge(stack), extracted = Math.min(amount, energy);
            if (!simulate && extracted > 0) setCharge(stack, energy - extracted);
            return extracted;
        }

        @Override public boolean isBarVisible(ItemStack stack) { return getCharge(stack) < CAPACITY; }
        @Override public int getBarWidth(ItemStack stack) {
            return Math.round(13.0F * getCharge(stack) / CAPACITY);
        }
        @Override public int getBarColor(ItemStack stack) { return 0x36CFFF; }

        public static void bindController(ItemStack remote, ServerLevel level, BlockPos controllerPos) {
            remote.set(SCDataComponents.LINK_TARGET.get(), new LinkTarget(
                    GlobalPos.of(level.dimension(), controllerPos.immutable()), "controller"));
        }

        public static void setRemoteDestination(ItemStack remote, GlobalPos dest, String label) {
            CustomData.update(DataComponents.CUSTOM_DATA, remote, tag -> {
                tag.putString("RemoteDim", dest.dimension().location().toString());
                tag.putLong("RemotePos", dest.pos().asLong());
                tag.putString("RemoteLabel", label == null ? "" : label);
            });
        }

        public static @Nullable LinkTarget getRemoteDestination(ItemStack remote) {
            CompoundTag tag = remote.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("RemoteDim"));
            if (dim == null || !tag.contains("RemotePos", Tag.TAG_LONG)) return null;
            return new LinkTarget(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim),
                    BlockPos.of(tag.getLong("RemotePos"))), tag.getString("RemoteLabel"));
        }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            Player player = ctx.getPlayer();
            if (player == null || !player.isShiftKeyDown() || !ctx.getLevel()
                    .getBlockState(ctx.getClickedPos()).is(SCContent8.BRIDGE_CONTROLLER.get()))
                return InteractionResult.PASS;
            if (ctx.getLevel() instanceof ServerLevel sl)
                bindController(ctx.getItemInHand(), sl, ctx.getClickedPos());
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }

        public static boolean triggerRemote(ServerLevel level, @Nullable Player player, ItemStack remote) {
            if (!(remote.getItem() instanceof ItemBridgeRemoteSC item) || item.getCharge(remote) < COST)
                return false;
            LinkTarget bound = remote.get(SCDataComponents.LINK_TARGET.get());
            if (bound == null) return false;
            GlobalPos pos = bound.target();
            ServerLevel world = level.getServer().getLevel(pos.dimension());
            if (world == null || !world.isLoaded(pos.pos())
                    || !(world.getBlockEntity(pos.pos()) instanceof BridgeControllerBlockEntity ctl)
                    || ctl.isRemoved()) return false;
            LinkTarget dest = getRemoteDestination(remote);
            if (dest != null) ctl.setCustomTarget(dest.target(), dest.label());
            if (ctl.isVortexOpen()) ctl.closeBridge(true);
            else if (!ctl.openBridge()) return false;
            item.discharge(remote, COST, Tier.EV, false);
            return true;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                               InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand), off = player.getOffhandItem();
            LinkTarget dest = off.getItem() instanceof ItemCoordinatorSC
                    ? ItemCoordinatorSC.getTarget(off) : null;
            if (player.isShiftKeyDown() && dest != null) {
                if (!level.isClientSide) setRemoteDestination(stack, dest.target(), dest.label());
            } else if (level instanceof ServerLevel sl && !triggerRemote(sl, player, stack))
                return InteractionResultHolder.fail(stack);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    public static class ItemBridgeLinkModuleSC extends Item {
        public ItemBridgeLinkModuleSC(Properties props) { super(props.stacksTo(16)); }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                               InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand), helmet = player.getItemBySlot(EquipmentSlot.HEAD);
            if (!player.isShiftKeyDown() || !BuiltInRegistries.ITEM.getKey(helmet.getItem())
                    .getPath().equals("armor_singular_helmet"))
                return InteractionResultHolder.pass(stack);
            if (!level.isClientSide) {
                CustomData.update(DataComponents.CUSTOM_DATA, helmet, t -> t.putBoolean("scBridgeLink", true));
                stack.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    public static class ItemReturnCapsuleSC extends Item {
        public ItemReturnCapsuleSC(Properties props) { super(props.stacksTo(16)); }

        public static void bindDestination(ItemStack stack, GlobalPos dest, String label) {
            stack.set(SCDataComponents.LINK_TARGET.get(), new LinkTarget(dest, label));
        }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            Player player = ctx.getPlayer();
            if (player == null || !player.isShiftKeyDown() || !ctx.getLevel()
                    .getBlockState(ctx.getClickedPos()).is(SCContent8.BRIDGE_RECEIVER_BEACON.get()))
                return InteractionResult.PASS;
            if (ctx.getLevel() instanceof ServerLevel sl)
                bindDestination(ctx.getItemInHand(),
                        GlobalPos.of(sl.dimension(), ctx.getClickedPos().above()), "beacon");
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }

        public static boolean activate(ServerLevel level, ServerPlayer player, ItemStack stack) {
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemReturnCapsuleSC)) return false;
            LinkTarget link = stack.get(SCDataComponents.LINK_TARGET.get());
            ServerLevel dest = level.getServer().getLevel(link != null
                    ? link.target().dimension() : player.getRespawnDimension());
            BlockPos pos = link != null ? link.target().pos() : player.getRespawnPosition();
            if (dest == null || pos == null) {
                dest = level.getServer().overworld();
                pos = dest.getSharedSpawnPos();
            }
            if (BridgeCoreSC.teleport(player, dest, Vec3.atBottomCenterOf(pos), player.getYRot()) == null)
                return false;
            BridgeCoreSC.startSoftLanding(player);
            if (!player.isCreative()) stack.shrink(1);
            return true;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                               InteractionHand hand) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 20; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BOW; }
        @Override public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            if (level instanceof ServerLevel sl && entity instanceof ServerPlayer sp) activate(sl, sp, stack);
            return stack;
        }
    }

    public static final class BridgeControllerMenu extends Phase7MenusSC.Base<BridgeControllerBlockEntity> {
        public static final int SLOT_COORD_X = 213;
        public static final int SLOT_MOD_X = 237;
        public static final int SLOT_ROW_Y = 138;
        private int activeTab = 0;

        public BridgeControllerMenu(int id, Inventory inv, FriendlyByteBuf buf) {
            this(id, inv, (BridgeControllerBlockEntity) inv.player.level().getBlockEntity(buf.readBlockPos()));
        }

        public BridgeControllerMenu(int id, Inventory inv, BridgeControllerBlockEntity be) {
            super(SCContent8.BRIDGE_MENU.get(), id, inv, be);
            addCustomSlot(new net.neoforged.neoforge.items.SlotItemHandler(be.getItemInventory(), 0, SLOT_COORD_X, SLOT_ROW_Y) {
                @Override public boolean isActive() { return activeTab == 0; }
            });
            addCustomSlot(new net.neoforged.neoforge.items.SlotItemHandler(be.getItemInventory(), 1, SLOT_MOD_X, SLOT_ROW_Y) {
                @Override public boolean isActive() { return activeTab == 0; }
            });
            finishWide(inv, be.getUpgradeInventory());
        }

        public int getActiveTab() { return activeTab; }
        public void setClientTab(int tab) { activeTab = Math.clamp(tab, 0, 2); }

        @Override protected long[] snapshot() {
            var scan = be.getLastScan();
            boolean valid = scan != null ? scan.valid() : be.isClientValid();
            int kind = scan != null ? scan.kind() : be.getSyncedKind();
            int ringSize = scan != null ? scan.ringSize() : be.getSyncedRingSize();
            int axis = (scan != null ? scan.ringAxis() : be.getSyncedAxis()) == net.minecraft.core.Direction.Axis.Z ? 1 : 0;
            GlobalPos t = be.getEffectiveTarget();
            int dimIdx = BridgeControllerBlockEntity.dimIndexOf(t != null ? t.dimension() : null);
            String pk = be.getProblemKey();
            int probIdx = switch (pk) {
                case "bridge.error.ring" -> 1;
                case "bridge.error.interior" -> 2;
                case "bridge.error.clearance" -> 3;
                case "bridge.error.focuser" -> 4;
                case "bridge.error.energy_port" -> 5;
                case "bridge.error.gas_port" -> 6;
                default -> pk.isEmpty() ? 0 : 7;
            };
            int flags = (be.hasNav() ? 1 : 0)
                    | (be.hasMass() ? 2 : 0)
                    | (be.hasCooler() ? 4 : 0)
                    | (be.hasShield() ? 8 : 0)
                    | (t != null ? 16 : 0)
                    | ((dimIdx & 7) << 5)
                    | ((probIdx & 15) << 8);
            return new long[]{
                    be.getEnergyStored(), be.getMaxEnergyStored(),
                    be.isPowerOn() ? 1 : 0, be.getRedstoneMode(), be.isCalibrated() ? 1 : 0,
                    be.isVortexOpen() ? 1 : 0, be.getRemainingLifeTicks(), be.getCoolingTicks(),
                    valid ? 1 : 0, kind,
                    ringSize, axis, be.getBoundCapacitors(), be.getBoundGasPorts(), be.getSyncedStabilisers(),
                    flags,
                    t != null ? t.pos().getX() : 0L,
                    t != null ? t.pos().getY() : 64L,
                    t != null ? t.pos().getZ() : 0L,
                    be.estimateJumpEuCost()
            };
        }

        @Override protected List<SimpleFluidContent> tanks() {
            var result = new ArrayList<SimpleFluidContent>(6);
            for (int i = 0; i < 6; i++)
                result.add(SimpleFluidContent.copyOf(be.getFluidHandler().getFluidInTank(i)));
            return result;
        }

        @Override protected boolean click(int button, int arg) {
            if (button >= BTN_CLEAR_GAS_BASE && button < BTN_CLEAR_GAS_BASE + 6) {
                return arg == 0 && be.clearGas(button - BTN_CLEAR_GAS_BASE);
            }
            return switch (button) {
                case BTN_CALIBRATE -> arg == 0 && be.calibrate();
                case BTN_OPEN -> arg == 0 && be.openBridge();
                case BTN_CLOSE -> {
                    if (arg != 0 || !be.isVortexOpen()) yield false;
                    be.closeBridge(true);
                    yield true;
                }
                case BTN_CYCLE_DIM -> arg == 0 && be.cycleTargetDimension();
                case BTN_TARGET_SELF -> arg == 0 && be.setTargetToSelf();
                case BTN_ADJ_X -> arg != 0 && be.adjustTargetCoord(0, Math.clamp(arg, -10000, 10000));
                case BTN_ADJ_Y -> arg != 0 && be.adjustTargetCoord(1, Math.clamp(arg, -512, 512));
                case BTN_ADJ_Z -> arg != 0 && be.adjustTargetCoord(2, Math.clamp(arg, -10000, 10000));
                case BTN_TAB -> { activeTab = Math.clamp(arg, 0, 2); yield true; }
                default -> false;
            };
        }
    }
}
