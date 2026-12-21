package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.*;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC.ItemArmorChipSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.machine.UpgradeType;
import com.sc.menu.Phase7MenusSC;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class ArmorStationsAndBlocksSC {
    private ArmorStationsAndBlocksSC() {}
    public static final List<String> SUIT_GASES = List.of("liquid_helium", "oxygen", "hydrogen", "argon",
            "krypton", "heavy_water", "deuterium", "singular_matter");
    public static final List<String> SINGULAR_GASES = List.of("singular_matter", "liquid_helium", "deuterium", "krypton");

    public static class BlockLightSC extends Block {
        public BlockLightSC(Properties p) { super(p); }
        @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }
        @Override public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
            if (!l.isClientSide) l.scheduleTick(p, this, 10);
        }
        public static boolean isLitByPlayer(ServerLevel l, BlockPos p) {
            for (Player player : l.players()) {
                if (player.isSpectator() || player.distanceToSqr(Vec3.atCenterOf(p)) > 1024) continue;
                ItemStack s = player.getItemBySlot(EquipmentSlot.HEAD);
                if (s.getItem() instanceof ItemEnergyArmorSC a && a.getType() == ArmorItem.Type.HELMET
                        && !ItemEnergyArmorSC.isJammed(s) && a.getEnergy(s) > 0 && a.getGasMb(s, "krypton") > 0
                        && s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("scSearchlight")) return true;
            }
            return false;
        }
        @Override protected void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) {
            if (isLitByPlayer(l, p)) l.scheduleTick(p, this, 10);
            else l.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { tick(s, l, p, r); }
        public static void placeSearchlight(ServerLevel l, BlockPos p) {
            if (l.isEmptyBlock(p)) l.setBlockAndUpdate(p, SCContent7.LIGHT_SC.get().defaultBlockState());
        }
    }

    public static class BlockGravStabiliserSC extends Block {
        public static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 12, 11);
        public BlockGravStabiliserSC(Properties p) { super(p); }
        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    }

    private abstract static class StationBlock extends Block implements EntityBlock {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
        StationBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ACTIVE); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(ACTIVE, false);
        }
        @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
        @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (l.getBlockEntity(pos) instanceof StationBE be && FluidUtil.getFluidContained(stack)
                    .filter(f -> be.index(f) >= 0).isPresent()) {
                if (l.isClientSide || FluidUtil.interactWithFluidHandler(player, hand, be.getFluidHandler()))
                    return ItemInteractionResult.sidedSuccess(l.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && l.getBlockEntity(pos) instanceof StationBE be)
                sp.openMenu(new SimpleMenuProvider((id, inv, p) -> be instanceof ArmorStationBlockEntity a
                        ? new Phase7MenusSC.ArmorStationMenu(id, inv, a)
                        : new Phase7MenusSC.SingularStationMenu(id, inv, (SingularStationBlockEntity) be), getName()), pos);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
            if (!s.is(next.getBlock()) && !l.isClientSide && l.getBlockEntity(p) instanceof StationBE be) {
                if (be instanceof SingularStationBlockEntity singular) singular.cancelProcess();
                be.dropLooseWorkingInventory(l, p);
            }
            super.onRemove(s, l, p, next, moving);
        }
        @SuppressWarnings("unchecked")
        static <T extends BlockEntity, E extends BlockEntity> BlockEntityTicker<T> ticker(
                Level l, BlockEntityType<T> actual, BlockEntityType<E> expected, BlockEntityTicker<E> tick) {
            return !l.isClientSide && actual == expected ? (BlockEntityTicker<T>) tick : null;
        }
    }
    public static class BlockArmorStationSC extends StationBlock {
        public BlockArmorStationSC(Properties p) { super(p); }
        @Override public ArmorStationBlockEntity newBlockEntity(BlockPos p, BlockState s) { return new ArmorStationBlockEntity(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return ticker(l, t, SCContent7.ARMOR_STATION_BE.get(), ArmorStationBlockEntity::serverTick);
        }
    }
    public static class BlockSingularStationSC extends StationBlock {
        public BlockSingularStationSC(Properties p) { super(p); }
        @Override public SingularStationBlockEntity newBlockEntity(BlockPos p, BlockState s) { return new SingularStationBlockEntity(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return ticker(l, t, SCContent7.SINGULAR_STATION_BE.get(), SingularStationBlockEntity::serverTick);
        }
    }

    private abstract static class StationBE extends BlockEntityEnergyBase implements IFluidHandler {
        final List<String> names;
        final int[] gases;
        final int capacity;
        final ItemStackHandler items;
        boolean loading;
        StationBE(BlockEntityType<?> type, BlockPos p, BlockState s, Tier tier, int slots, List<String> names, int capacity) {
            super(type, p, s, tier, 4);
            this.names = names; this.capacity = capacity; gases = new int[names.size()];
            items = new ItemStackHandler(slots) {
                @Override public int getSlotLimit(int i) { return i < 4 ? 1 : 64; }
                @Override public boolean isItemValid(int i, ItemStack stack) {
                    if (i < 4) return !locked() && stack.getItem() instanceof IEnergyItemSC;
                    return slots == 8 || (i == 4 ? stack.getItem() instanceof ItemArmorChipSC
                            : FluidUtil.getFluidHandler(stack).isPresent());
                }
                @Override public ItemStack extractItem(int i, int n, boolean sim) {
                    return i < 4 && locked() ? ItemStack.EMPTY : super.extractItem(i, n, sim);
                }
                @Override public void setStackInSlot(int i, ItemStack stack) {
                    if (loading || i >= 4 || !locked()) super.setStackInSlot(i, stack);
                }
                @Override protected void onContentsChanged(int i) { if (!loading) setChanged(); }
            };
        }
        boolean locked() { return false; }
        public ItemStackHandler getItemInventory() { return items; }
        public IFluidHandler getFluidHandler() { return this; }
        @Override public boolean isEnergySink(Direction side) { return true; }
        @Override public boolean isEnergySource(Direction side) { return false; }
        @Override public int getTanks() { return gases.length; }
        @Override public int getTankCapacity(int i) { return effectiveTankCapacity(); }
        protected int effectiveTankCapacity() { return capacity; }
        @Override public FluidStack getFluidInTank(int i) {
            var f = BuiltInRegistries.FLUID.get(SiliconAgeMod.id(names.get(i)));
            return gases[i] <= 0 || f == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(f, gases[i]);
        }
        int index(FluidStack f) {
            if (!f.isEmpty()) for (int i = 0; i < gases.length; i++)
                if (f.getFluid() == BuiltInRegistries.FLUID.get(SiliconAgeMod.id(names.get(i)))) return i;
            return -1;
        }
        @Override public boolean isFluidValid(int i, FluidStack f) { return i >= 0 && index(f) == i; }
        public int getGasAmount(String gas) { int i = names.indexOf(gas); return i < 0 ? 0 : gases[i]; }
        public int fillGas(String gas, int amount, boolean simulate) {
            int i = names.indexOf(gas); if (i < 0 || amount <= 0) return 0;
            int n = Math.min(amount, effectiveTankCapacity() - gases[i]);
            if (!simulate && n > 0) { gases[i] += n; setChanged(); }
            return n;
        }
        @Override public int fill(FluidStack f, FluidAction action) {
            int i = index(f); return i < 0 ? 0 : fillGas(names.get(i), f.getAmount(), action.simulate());
        }
        @Override public FluidStack drain(FluidStack f, FluidAction action) {
            int i = index(f); if (i < 0 || gases[i] == 0) return FluidStack.EMPTY;
            FluidStack out = getFluidInTank(i).copyWithAmount(Math.min(gases[i], f.getAmount()));
            if (action.execute()) { gases[i] -= out.getAmount(); setChanged(); }
            return out;
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            if (amount > 0) for (int i = 0; i < gases.length; i++)
                if (gases[i] > 0) return drain(getFluidInTank(i).copyWithAmount(amount), action);
            return FluidStack.EMPTY;
        }
        @Override protected void writeSavedExtra(CompoundTag t) { t.putIntArray("StationGases", gases.clone()); }
        @Override protected void readSavedExtra(CompoundTag t) {
            int[] a = t.getIntArray("StationGases");
            int cap = effectiveTankCapacity();
            for (int i = 0; i < gases.length; i++) gases[i] = i < a.length ? Math.clamp(a[i], 0, cap) : 0;
        }
        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r); writeSavedExtra(t); t.put("StationItems", items.serializeNBT(r));
        }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r); readSavedExtra(t); loading = true;
            try { if (t.contains("StationItems")) items.deserializeNBT(r, t.getCompound("StationItems")); }
            finally { loading = false; }
        }
        public void dropLooseWorkingInventory(Level l, BlockPos p) {
            for (int i = 0; i < items.getSlots(); i++) {
                ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) { items.setStackInSlot(i, ItemStack.EMPTY); Containers.dropItemStack(l, p.getX(), p.getY(), p.getZ(), stack); }
            }
        }
        void active(boolean value) {
            BlockState s = getBlockState();
            if (level != null && !level.isClientSide && !isRemoved()
                    && level.getBlockState(worldPosition).is(s.getBlock())
                    && s.getValue(StationBlock.ACTIVE) != value)
                level.setBlockAndUpdate(worldPosition, s.setValue(StationBlock.ACTIVE, value));
        }
    }

    public static class ArmorStationBlockEntity extends StationBE {
        public ArmorStationBlockEntity(BlockPos p, BlockState s) { super(SCContent7.ARMOR_STATION_BE.get(), p, s, Tier.MV, 6, SUIT_GASES, 16000); }
        @Override public long getMaxEnergyStored() { return 500_000L + 100_000L * upgradeCount(UpgradeType.ENERGY_STORAGE); }
        @Override protected int effectiveTankCapacity() {
            return capacity + UpgradeType.tankBonusMb(upgradeCount(UpgradeType.TANK_EXTENSION));
        }
        @Override public boolean canAcceptUpgrade(UpgradeType type) {
            return type == UpgradeType.ENERGY_STORAGE
                    || type == UpgradeType.TRANSFORMER
                    || type == UpgradeType.UNIVERSAL_TRANSFORMER
                    || type == UpgradeType.TANK_EXTENSION;
        }
        public boolean installChipIntoSlots() {
            ItemStack chip = items.getStackInSlot(4);
            if (chip.getItem() instanceof ItemArmorChipSC c) for (int i = 0; i < 4; i++)
                if (ItemEnergyArmorSC.installChip(items.getStackInSlot(i), c.getKind())) { chip.shrink(1); setChanged(); return true; }
            return false;
        }
        private long budget;
        private boolean service(ItemStack s) {
            boolean changed = false;
            if (s.getItem() instanceof IEnergyItemSC item && budget > 0) {
                long n = item.charge(s, budget, item.getTier(s), false);
                if (n > 0) { budget -= consumeEnergyInternal(n); changed = true; }
            }
            if (s.getItem() instanceof ItemEnergyArmorSC a) for (int i = 0; i < gases.length; i++) {
                int n = a.fillGas(s, names.get(i), gases[i], false);
                if (n > 0) { gases[i] -= n; changed = true; }
            }
            return changed;
        }
        public static void serverTick(Level l, BlockPos p, BlockState s, ArmorStationBlockEntity be) {
            boolean work = false;
            if (be.isEffectivePowerOn()) {
                be.budget = Math.min(2048L, be.energyStored);
                for (int i = 0; i < 4; i++) work |= be.service(be.items.getStackInSlot(i));
                for (Player player : l.getEntitiesOfClass(Player.class, new AABB(p.above()), x -> !x.isSpectator()))
                    for (ItemStack armor : player.getArmorSlots()) work |= be.service(armor);
            }
            if (work) be.setChanged(); be.active(work);
        }
    }

    public static class SingularStationBlockEntity extends StationBE {
        private int mode, progress, totalTicks, mask;
        private long drawnEu;
        private final int[] drawnGases = new int[4];
        public SingularStationBlockEntity(BlockPos p, BlockState s) { super(SCContent7.SINGULAR_STATION_BE.get(), p, s, Tier.SV, 8, SINGULAR_GASES, 32000); }
        @Override public long getMaxEnergyStored() {
            return 500_000_000L + 10_000_000L * upgradeCount(UpgradeType.ENERGY_STORAGE);
        }
        @Override public boolean canAcceptUpgrade(UpgradeType type) {
            return type == UpgradeType.ENERGY_STORAGE
                    || type == UpgradeType.TRANSFORMER
                    || type == UpgradeType.UNIVERSAL_TRANSFORMER;
        }
        public boolean isWorking() { return mode != 0; }
        @Override boolean locked() { return isWorking(); }
        public int getProgressTicks() { return progress; }
        public int getTotalTicks() { return totalTicks; }
        public int getProcessMode() { return mode; }
        public int countNearbyStabilisers() {
            int n = 0;
            if (level != null) for (BlockPos p : BlockPos.betweenClosed(worldPosition.offset(-4,-1,-4), worldPosition.offset(4,1,4)))
                if (level.hasChunkAt(p) && level.getBlockState(p).getBlock() instanceof BlockGravStabiliserSC && ++n == 4) break;
            return n;
        }
        public boolean hasReactorResonance() {
            if (level != null) for (BlockPos p : BlockPos.betweenClosed(worldPosition.offset(-8,-8,-8), worldPosition.offset(8,8,8))) {
                if (!level.hasChunkAt(p)) continue;
                BlockState s = level.getBlockState(p);
                if (s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT)
                        && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().equals("singular_reactor")) return true;
            }
            return false;
        }
        private Item target(ItemStack s) {
            if (s.getItem() instanceof ItemEnergyArmorSC a && a.getSuit() == ArmorSuit.EXO) return SCContent7.armor(ArmorSuit.SINGULAR, a.getType()).get();
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            if (!s.is(BuiltInRegistries.ITEM.get(SiliconAgeMod.id(id)))) return null;
            return switch (id) {
                case "drill_exo" -> SCContent7.drill(DrillType.SINGULAR).get();
                case "saw_exo" -> SCContent7.saw(SawType.SINGULAR).get();
                case "blade_exo" -> SCContent7.blade(BladeType.SINGULAR).get();
                default -> null;
            };
        }
        public boolean startConversion() { return start(1); }
        public boolean startModernisation() { return start(2); }
        private boolean start(int kind) {
            if (isWorking() || level == null || level.isClientSide || !isEffectivePowerOn()) return false;
            int bits = 0, sum = 0, max = 1;
            var types = EnumSet.noneOf(ArmorItem.Type.class);
            for (int i = 0; i < 4; i++) {
                ItemStack s = items.getStackInSlot(i); int lvl = 1;
                if (s.getCount() != 1) continue;
                if (kind == 1) { if (target(s) == null) continue; }
                else {
                    if (!(s.getItem() instanceof ItemEnergyArmorSC a) || a.getSuit() != ArmorSuit.SINGULAR || (lvl = a.getSingularLevel(s)) >= 5) continue;
                    types.add(a.getType());
                }
                bits |= 1 << i; sum += lvl; max = Math.max(max, lvl);
            }
            int rate = types.size() == 4 ? 80 : 100;
            long eu = (kind == 1 ? 5_000_000L : 10_000_000L) * sum * rate / 100;
            int matter = (kind == 1 ? 100 : 50) * sum * rate / 100, helium = matter * 10;
            if (kind == 2 && hasReactorResonance()) eu = eu * 90 / 100;
            if (bits == 0 || energyStored < eu || gases[0] < matter || gases[1] < helium) return false;
            energyStored -= drawnEu = eu; gases[0] -= drawnGases[0] = matter; gases[1] -= drawnGases[1] = helium;
            mask = bits; mode = kind; progress = 0; totalTicks = 200 * max; markDirtyAndSync(); return true;
        }
        private void reset() { mode = progress = totalTicks = mask = 0; drawnEu = 0; Arrays.fill(drawnGases, 0); active(false); markDirtyAndSync(); }
        public boolean cancelProcess() {
            if (!isWorking()) return false;
            addEnergyInternal(drawnEu / 2);
            for (int i = 0; i < 4; i++) fillGas(names.get(i), drawnGases[i] / 2, false);
            reset(); return true;
        }
        private void finish() {
            int kind = mode; mode = 0;
            for (int i = 0; i < 4; i++) if ((mask & (1 << i)) != 0) {
                ItemStack s = items.getStackInSlot(i);
                if (kind == 2 && s.getItem() instanceof ItemEnergyArmorSC a) a.setSingularLevel(s, a.getSingularLevel(s) + 1);
                else if (kind == 1 && target(s) != null) {
                    items.setStackInSlot(i, s.transmuteCopy(target(s), 1));
                }
            }
            reset();
        }
        public static void serverTick(Level l, BlockPos p, BlockState s, SingularStationBlockEntity be) {
            boolean run = be.isWorking() && be.isEffectivePowerOn(); be.active(run);
            if (!run) return;
            be.progress += be.mode == 1 ? 1 : Math.max(1, (int) Math.round(1 + .25 * be.countNearbyStabilisers() + (be.hasReactorResonance() ? .3 : 0)));
            if (be.progress >= be.totalTicks) be.finish(); else be.setChanged();
        }
        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r); t.putIntArray("Process", new int[]{mode, progress, totalTicks, mask, drawnGases[0], drawnGases[1]}); t.putLong("DrawnEU", drawnEu);
        }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r); int[] a = t.getIntArray("Process");
            if (a.length == 6 && a[0] >= 0 && a[0] <= 2) {
                mode = a[0]; totalTicks = Math.max(0, a[2]); progress = Math.clamp(a[1], 0, Math.max(1, totalTicks));
                mask = a[3] & 0xF; drawnGases[0] = Math.clamp(a[4], 0, 32000); drawnGases[1] = Math.clamp(a[5], 0, 32000);
                drawnEu = Math.clamp(t.getLong("DrawnEU"), 0L, getMaxEnergyStored());
                if (mode != 0 && totalTicks <= 0) mode = 0;
            }
        }
    }
}
