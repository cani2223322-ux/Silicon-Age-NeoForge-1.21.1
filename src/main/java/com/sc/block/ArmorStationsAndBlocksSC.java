package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.BowType;
import com.sc.equipment.DrillType;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SawType;
import com.sc.equipment.ShieldType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EmpEquipmentSC.ItemEmpModuleSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemArmorChipSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemArmorCoreSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.EnergyShieldSC;
import com.sc.item.EnergyShieldSC.ItemEnergyShieldSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import com.sc.item.ToolModulesSC;
import com.sc.item.ToolModulesSC.ItemToolChipSC;
import com.sc.machine.UpgradeType;
import com.sc.menu.Phase7MenusSC;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class ArmorStationsAndBlocksSC {
    private ArmorStationsAndBlocksSC() {}

    /** 7 buffer gases for Armor Station MV (Nano & Quantum). */
    public static final List<String> SUIT_GASES = List.of(
            "liquid_helium", "deuterium", "oxygen", "hydrogen", "argon", "krypton", "heavy_water"
    );

    /** 8 buffer gases for Singular Station SV (Exo & Singular). */
    public static final List<String> SINGULAR_GASES = List.of(
            "singular_matter", "liquid_helium", "deuterium", "oxygen",
            "hydrogen", "argon", "krypton", "heavy_water"
    );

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
                        && a.canUseChip(s, ArmorChipKind.SEARCHLIGHT)
                        && s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("scSearchlight")) {
                    return true;
                }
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

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING, ACTIVE);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()).setValue(ACTIVE, false);
        }

        @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
        @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

        @Override
        public void setPlacedBy(Level l, BlockPos p, BlockState s, @org.jetbrains.annotations.Nullable LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(l, p, s, placer, stack);
            if (!l.isClientSide && l.getBlockEntity(p) instanceof StationBE be) {
                be.applyPlacedFromItem(stack);
            }
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (l.getBlockEntity(pos) instanceof StationBE be && FluidUtil.getFluidContained(stack)
                    .filter(f -> be.index(f) >= 0).isPresent()) {
                if (l.isClientSide || FluidUtil.interactWithFluidHandler(player, hand, be.getFluidHandler())) {
                    return ItemInteractionResult.sidedSuccess(l.isClientSide);
                }
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && l.getBlockEntity(pos) instanceof StationBE be) {
                sp.openMenu(new SimpleMenuProvider((id, inv, p) -> be instanceof ArmorStationBlockEntity a
                        ? new Phase7MenusSC.ArmorStationMenu(id, inv, a)
                        : new Phase7MenusSC.SingularStationMenu(id, inv, (SingularStationBlockEntity) be), getName()), pos);
            }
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

    /** Equipment slot indices inside StationBE.items: 0..3 armor, 6 blade/weapon/EMP, 7 drill, 8 saw/tool, 9 shield. */
    public static final int SLOT_COMBAT = 6;
    public static final int SLOT_DRILL = 7;
    public static final int SLOT_SAW = 8;
    public static final int SLOT_SHIELD = 9;
    public static final int[] EQUIP_SLOTS = {0, 1, 2, 3, SLOT_COMBAT, SLOT_SHIELD, SLOT_DRILL, SLOT_SAW};

    public static boolean isEquipmentSlotIndex(int idx) {
        return (idx >= 0 && idx < 4) || idx == SLOT_COMBAT || idx == SLOT_DRILL || idx == SLOT_SAW || idx == SLOT_SHIELD;
    }

    public abstract static class StationBE extends BlockEntityEnergyBase implements IFluidHandler {
        final List<String> names;
        final int[] gases;
        final int capacity;
        final ItemStackHandler items;
        boolean loading;
        protected boolean autoFillGases = true;

        StationBE(BlockEntityType<?> type, BlockPos p, BlockState s, Tier tier, int slots, List<String> names, int capacity) {
            super(type, p, s, tier, 4);
            this.names = names;
            this.capacity = capacity;
            this.gases = new int[names.size()];
            this.items = new ItemStackHandler(slots) {
                @Override public int getSlotLimit(int i) { return isEquipmentSlotIndex(i) ? 1 : 64; }

                @Override public boolean isItemValid(int i, ItemStack stack) {
                    if (i < 0 || i >= getSlots()) return false;
                    if (i < 4) return !locked() && isArmorSlotValid(stack);
                    if (i == 4) return isModuleSlotValid(stack);
                    if (i == 5) return FluidUtil.getFluidHandler(stack).isPresent();
                    if (i == SLOT_COMBAT) return !locked() && isCombatSlotValid(stack);
                    if (i == SLOT_DRILL) return !locked() && isDrillSlotValid(stack);
                    if (i == SLOT_SAW) return !locked() && isSawSlotValid(stack);
                    if (i == SLOT_SHIELD) return !locked() && isShieldSlotValid(stack);
                    return true;
                }

                @Override public ItemStack extractItem(int i, int n, boolean sim) {
                    return isEquipmentSlotIndex(i) && locked() ? ItemStack.EMPTY : super.extractItem(i, n, sim);
                }

                @Override public void setStackInSlot(int i, ItemStack stack) {
                    if (loading || !isEquipmentSlotIndex(i) || !locked()) super.setStackInSlot(i, stack);
                }

                @Override protected void onContentsChanged(int i) { if (!loading) setChanged(); }
            };
        }

        protected abstract boolean isArmorSlotValid(ItemStack stack);
        protected abstract boolean isModuleSlotValid(ItemStack stack);
        protected abstract boolean canServiceArmor(ArmorSuit suit);
        protected abstract boolean canServiceTool(ItemStack stack);

        protected boolean isCombatSlotValid(ItemStack stack) {
            return ToolModulesSC.isCombatSlotItem(stack) && canServiceTool(stack);
        }

        protected boolean isDrillSlotValid(ItemStack stack) {
            return stack.getItem() instanceof ItemDrillSC && canServiceTool(stack);
        }

        protected boolean isSawSlotValid(ItemStack stack) {
            if (stack.getItem() instanceof ItemSawSC) return canServiceTool(stack);
            return stack.getItem() instanceof IEnergyItemSC
                    && !(stack.getItem() instanceof ItemEnergyArmorSC)
                    && !(stack.getItem() instanceof ItemEnergyShieldSC)
                    && canServiceTool(stack);
        }

        protected boolean isShieldSlotValid(ItemStack stack) {
            return stack.getItem() instanceof ItemEnergyShieldSC && canServiceTool(stack);
        }

        boolean locked() { return false; }

        public boolean isAutoFillGases() { return autoFillGases; }

        public void setAutoFillGases(boolean v) {
            autoFillGases = v;
            setChanged();
        }

        public ItemStackHandler getItemInventory() { return items; }
        public IFluidHandler getFluidHandler() { return this; }
        @Override public boolean isEnergySink(Direction side) { return true; }
        @Override public boolean isEnergySource(Direction side) { return false; }
        @Override public int getTanks() { return gases.length; }
        @Override public int getTankCapacity(int i) { return effectiveTankCapacity(); }
        protected int effectiveTankCapacity() { return capacity; }

        @Override public FluidStack getFluidInTank(int i) {
            if (i < 0 || i >= gases.length) return FluidStack.EMPTY;
            var f = BuiltInRegistries.FLUID.get(SiliconAgeMod.id(names.get(i)));
            return gases[i] <= 0 || f == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(f, gases[i]);
        }

        int index(FluidStack f) {
            if (!f.isEmpty()) {
                for (int i = 0; i < gases.length; i++) {
                    if (f.getFluid() == BuiltInRegistries.FLUID.get(SiliconAgeMod.id(names.get(i)))) return i;
                }
            }
            return -1;
        }

        @Override public boolean isFluidValid(int i, FluidStack f) { return i >= 0 && index(f) == i; }

        public int getGasAmount(String gas) {
            int i = names.indexOf(gas);
            return i < 0 ? 0 : gases[i];
        }

        public int fillGas(String gas, int amount, boolean simulate) {
            int i = names.indexOf(gas);
            if (i < 0 || amount <= 0) return 0;
            int n = Math.min(amount, effectiveTankCapacity() - gases[i]);
            if (!simulate && n > 0) {
                gases[i] += n;
                setChanged();
            }
            return n;
        }

        @Override public int fill(FluidStack f, FluidAction action) {
            int i = index(f);
            return i < 0 ? 0 : fillGas(names.get(i), f.getAmount(), action.simulate());
        }

        @Override public FluidStack drain(FluidStack f, FluidAction action) {
            int i = index(f);
            if (i < 0 || gases[i] == 0) return FluidStack.EMPTY;
            FluidStack out = getFluidInTank(i).copyWithAmount(Math.min(gases[i], f.getAmount()));
            if (action.execute()) {
                gases[i] -= out.getAmount();
                setChanged();
            }
            return out;
        }

        @Override public FluidStack drain(int amount, FluidAction action) {
            if (amount > 0) {
                for (int i = 0; i < gases.length; i++) {
                    if (gases[i] > 0) return drain(getFluidInTank(i).copyWithAmount(amount), action);
                }
            }
            return FluidStack.EMPTY;
        }

        protected void returnGasesToBuffer(Map<String, Integer> returned) {
            if (returned == null || returned.isEmpty()) return;
            for (Map.Entry<String, Integer> e : returned.entrySet()) {
                fillGas(e.getKey(), e.getValue(), false);
            }
        }

        /** Drain fluid container in slot 5 into station multi-gas buffer. */
        protected boolean tickFluidCapsuleSlot() {
            ItemStack capStack = items.getStackInSlot(5);
            if (capStack.isEmpty()) return false;
            var opt = FluidUtil.getFluidHandler(capStack.copyWithCount(1));
            if (opt.isEmpty()) return false;
            var handler = opt.get();
            FluidStack avail = handler.drain(1000, FluidAction.SIMULATE);
            if (avail.isEmpty() || index(avail) < 0) return false;
            int accepted = fill(avail, FluidAction.SIMULATE);
            if (accepted <= 0) return false;
            FluidStack drained = handler.drain(accepted, FluidAction.EXECUTE);
            if (drained.isEmpty()) return false;
            fill(drained, FluidAction.EXECUTE);
            ItemStack container = handler.getContainer();
            if (capStack.getCount() == 1) {
                items.setStackInSlot(5, container);
            } else {
                capStack.shrink(1);
                if (!container.isEmpty() && level != null && !level.isClientSide) {
                    Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, container);
                }
            }
            setChanged();
            return true;
        }

        // ---- Shared Modular Operations (Install/Eject Chip, Install/Eject Core, Remove All, Charge All) ----

        public boolean installModuleIntoSlot(int targetSlot) {
            if (locked()) return false;
            ItemStack mod = items.getStackInSlot(4);
            if (mod.isEmpty()) return false;

            if (mod.getItem() instanceof ItemArmorCoreSC coreItem) {
                ArmorCoreKind core = coreItem.getKind();
                int[] order = targetSlot >= 0 && targetSlot < 4
                        ? new int[]{targetSlot, 0, 1, 2, 3}
                        : new int[]{0, 1, 2, 3};
                for (int idx : order) {
                    ItemStack target = items.getStackInSlot(idx);
                    if (target.getItem() instanceof ItemEnergyArmorSC a
                            && canServiceArmor(a.getSuit())
                            && ItemEnergyArmorSC.installCore(target, core)) {
                        mod.shrink(1);
                        setChanged();
                        return true;
                    }
                }
                return false;
            }

            if (mod.getItem() instanceof ItemArmorChipSC chipItem) {
                ArmorChipKind chip = chipItem.getKind();
                int[] order = targetSlot >= 0 && targetSlot < 4
                        ? new int[]{targetSlot, 0, 1, 2, 3}
                        : new int[]{0, 1, 2, 3};
                for (int idx : order) {
                    ItemStack target = items.getStackInSlot(idx);
                    if (target.getItem() instanceof ItemEnergyArmorSC a
                            && canServiceArmor(a.getSuit())
                            && ItemEnergyArmorSC.installChip(target, chip)) {
                        mod.shrink(1);
                        setChanged();
                        return true;
                    }
                }
                return false;
            }

            if (mod.getItem() instanceof ItemToolChipSC toolChipItem) {
                ToolChipKind chip = toolChipItem.getKind();
                int[] order = isEquipmentSlotIndex(targetSlot)
                        ? new int[]{targetSlot, SLOT_COMBAT, SLOT_SHIELD, SLOT_DRILL, SLOT_SAW, 0, 1, 2, 3}
                        : new int[]{SLOT_COMBAT, SLOT_SHIELD, SLOT_DRILL, SLOT_SAW, 0, 1, 2, 3};
                for (int idx : order) {
                    ItemStack target = items.getStackInSlot(idx);
                    if (ToolModulesSC.isModularEquipment(target)
                            && canServiceTool(target)
                            && ToolModulesSC.installChip(target, chip)) {
                        mod.shrink(1);
                        setChanged();
                        return true;
                    }
                }
                return false;
            }

            if (mod.getItem() instanceof ItemEmpModuleSC empModItem) {
                EmpModuleKind kind = empModItem.getKind();
                int[] order = isEquipmentSlotIndex(targetSlot)
                        ? new int[]{targetSlot, SLOT_COMBAT, SLOT_SAW, 0, 1, 2, 3}
                        : new int[]{SLOT_COMBAT, SLOT_SAW, 0, 1, 2, 3};
                for (int idx : order) {
                    ItemStack target = items.getStackInSlot(idx);
                    if (target.getItem() instanceof ItemEmpGunSC gun
                            && canServiceTool(target)
                            && gun.installModule(target, kind)) {
                        mod.shrink(1);
                        setChanged();
                        return true;
                    }
                }
            }
            return false;
        }

        public boolean ejectToolChipFromSlot(int slotIdx, ToolChipKind chip, Player receiver) {
            if (locked() || !isEquipmentSlotIndex(slotIdx) || chip == null) return false;
            ItemStack target = items.getStackInSlot(slotIdx);
            if (!ToolModulesSC.isModularEquipment(target) || !canServiceTool(target)) return false;
            if (!ToolModulesSC.removeChip(target, chip)) return false;
            giveItem(new ItemStack(SCContent7.toolChip(chip).get()), receiver);
            setChanged();
            return true;
        }

        public boolean ejectEmpModuleFromSlot(int slotIdx, EmpModuleKind kind, Player receiver) {
            if (locked() || !isEquipmentSlotIndex(slotIdx) || kind == null) return false;
            ItemStack target = items.getStackInSlot(slotIdx);
            if (!(target.getItem() instanceof ItemEmpGunSC gun) || !canServiceTool(target)) return false;
            if (!gun.removeModule(target, kind)) return false;
            giveItem(new ItemStack(SCContent7.empModule(kind).get()), receiver);
            setChanged();
            return true;
        }

        public boolean ejectChipFromSlot(int armorSlot, ArmorChipKind chip, Player receiver) {
            if (locked() || armorSlot < 0 || armorSlot >= 4 || chip == null) return false;
            ItemStack target = items.getStackInSlot(armorSlot);
            if (!(target.getItem() instanceof ItemEnergyArmorSC a) || !canServiceArmor(a.getSuit())) return false;
            Map<String, Integer> returned = new LinkedHashMap<>();
            if (!ItemEnergyArmorSC.removeChip(target, chip, returned)) return false;
            returnGasesToBuffer(returned);
            giveItem(new ItemStack(SCContent7.chip(chip).get()), receiver);
            setChanged();
            return true;
        }

        public boolean removeAllChipsFromSlot(int slotIdx, Player receiver) {
            if (locked() || !isEquipmentSlotIndex(slotIdx)) return false;
            ItemStack target = items.getStackInSlot(slotIdx);
            if (target.getItem() instanceof ItemEnergyArmorSC a && canServiceArmor(a.getSuit())) {
                Map<String, Integer> returned = new LinkedHashMap<>();
                List<ArmorChipKind> removed = ItemEnergyArmorSC.removeAllChips(target, returned);
                if (removed.isEmpty()) return false;
                returnGasesToBuffer(returned);
                for (ArmorChipKind c : removed) {
                    giveItem(new ItemStack(SCContent7.chip(c).get()), receiver);
                }
                setChanged();
                return true;
            }
            if (ToolModulesSC.isModularEquipment(target) && canServiceTool(target)) {
                boolean any = false;
                for (ToolChipKind c : ToolModulesSC.removeAllChips(target)) {
                    giveItem(new ItemStack(SCContent7.toolChip(c).get()), receiver);
                    any = true;
                }
                if (target.getItem() instanceof ItemEmpGunSC gun) {
                    for (EmpModuleKind m : gun.removeAllModules(target)) {
                        giveItem(new ItemStack(SCContent7.empModule(m).get()), receiver);
                        any = true;
                    }
                }
                if (any) setChanged();
                return any;
            }
            return false;
        }

        public boolean ejectCoreFromSlot(int armorSlot, Player receiver) {
            if (locked() || armorSlot < 0 || armorSlot >= 4) return false;
            ItemStack target = items.getStackInSlot(armorSlot);
            if (!(target.getItem() instanceof ItemEnergyArmorSC a) || !canServiceArmor(a.getSuit())) return false;
            Map<String, Integer> returned = new LinkedHashMap<>();
            ArmorCoreKind core = ItemEnergyArmorSC.removeCore(target, returned);
            if (core == null) return false;
            returnGasesToBuffer(returned);
            giveItem(new ItemStack(SCContent7.core(core).get()), receiver);
            setChanged();
            return true;
        }

        public boolean setCoreModeForSlot(int armorSlot, int mode) {
            if (armorSlot < 0 || armorSlot >= 4) return false;
            ItemStack target = items.getStackInSlot(armorSlot);
            if (!(target.getItem() instanceof ItemEnergyArmorSC a) || ItemEnergyArmorSC.getCore(target) == null) return false;
            ItemEnergyArmorSC.setCoreMode(target, mode);
            setChanged();
            return true;
        }

        public boolean chargeAllNow() {
            if (!isEffectivePowerOn() || locked()) return false;
            boolean changed = false;
            long burst = Math.min(getMaxEnergyStored() / 2L, energyStored);
            for (int i : EQUIP_SLOTS) {
                ItemStack s = items.getStackInSlot(i);
                if (s.getItem() instanceof ItemEnergyArmorSC a && !canServiceArmor(a.getSuit())) continue;
                if (s.getItem() instanceof IEnergyItemSC item && burst > 0) {
                    long n = item.charge(s, burst, item.getTier(s), false);
                    if (n > 0) {
                        burst -= consumeEnergyInternal(n);
                        changed = true;
                    }
                }
                if (s.getItem() instanceof ItemEnergyArmorSC a) {
                    for (String gas : a.getUnlockedGases(s)) {
                        int avail = getGasAmount(gas);
                        if (avail <= 0) continue;
                        int n = a.fillGas(s, gas, avail, false);
                        if (n > 0) {
                            int idx = names.indexOf(gas);
                            if (idx >= 0) gases[idx] -= n;
                            changed = true;
                        }
                    }
                }
            }
            if (changed) setChanged();
            return changed;
        }

        protected void giveItem(ItemStack stack, Player receiver) {
            if (stack.isEmpty()) return;
            if (receiver != null) {
                if (!receiver.getInventory().add(stack)) {
                    receiver.drop(stack, false);
                }
            } else if (level != null && !level.isClientSide) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, stack);
            }
        }

        protected boolean serviceItem(ItemStack s, long[] budgetRef) {
            boolean changed = false;
            if (s.getItem() instanceof ItemEnergyArmorSC a && !canServiceArmor(a.getSuit())) return false;
            if (s.getItem() instanceof IEnergyItemSC item && budgetRef[0] > 0L) {
                long n = item.charge(s, budgetRef[0], item.getTier(s), false);
                if (n > 0) {
                    budgetRef[0] -= consumeEnergyInternal(n);
                    changed = true;
                }
            }
            if (autoFillGases && s.getItem() instanceof ItemEnergyArmorSC a) {
                for (int i = 0; i < gases.length; i++) {
                    if (gases[i] <= 0) continue;
                    int n = a.fillGas(s, names.get(i), Math.min(gases[i], 250), false);
                    if (n > 0) {
                        gases[i] -= n;
                        changed = true;
                    }
                }
            }
            return changed;
        }

        @Override protected void writeSavedExtra(CompoundTag t) {
            t.putIntArray("StationGases", gases.clone());
            t.putBoolean("AutoFillGases", autoFillGases);
        }

        @Override protected void readSavedExtra(CompoundTag t) {
            int[] a = t.getIntArray("StationGases");
            int cap = effectiveTankCapacity();
            for (int i = 0; i < gases.length; i++) gases[i] = i < a.length ? Math.clamp(a[i], 0, cap) : 0;
            autoFillGases = !t.contains("AutoFillGases") || t.getBoolean("AutoFillGases");
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            writeSavedExtra(t);
            t.put("StationItems", items.serializeNBT(r));
        }

        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            readSavedExtra(t);
            loading = true;
            try {
                if (t.contains("StationItems")) {
                    CompoundTag invTag = t.getCompound("StationItems");
                    // Safe migration if old SingularStation saved Size=8 and now has Size=6
                    ItemStackHandler tmp = new ItemStackHandler(items.getSlots());
                    tmp.deserializeNBT(r, invTag);
                    for (int i = 0; i < Math.min(items.getSlots(), tmp.getSlots()); i++) {
                        items.setStackInSlot(i, tmp.getStackInSlot(i));
                    }
                }
            } finally {
                loading = false;
            }
        }

        public void dropLooseWorkingInventory(Level l, BlockPos p) {
            for (int i = 0; i < items.getSlots(); i++) {
                ItemStack stack = items.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    items.setStackInSlot(i, ItemStack.EMPTY);
                    Containers.dropItemStack(l, p.getX(), p.getY(), p.getZ(), stack);
                }
            }
        }

        void active(boolean value) {
            BlockState s = getBlockState();
            if (level != null && !level.isClientSide && !isRemoved()
                    && level.getBlockState(worldPosition).is(s.getBlock())
                    && s.getValue(StationBlock.ACTIVE) != value) {
                level.setBlockAndUpdate(worldPosition, s.setValue(StationBlock.ACTIVE, value));
            }
        }
    }

    /**
     * Regular Armor Service Station (MV): services NANO and QUANTUM armor ONLY (up to T2 chips & cores).
     * Rejects EXO and SINGULAR armor (those require the Singular Service Station).
     */
    public static class ArmorStationBlockEntity extends StationBE {
        public ArmorStationBlockEntity(BlockPos p, BlockState s) {
            super(SCContent7.ARMOR_STATION_BE.get(), p, s, Tier.MV, 10, SUIT_GASES, 16000);
        }

        @Override protected boolean isArmorSlotValid(ItemStack stack) {
            if (stack.getItem() instanceof ItemEnergyArmorSC a) {
                return canServiceArmor(a.getSuit());
            }
            return stack.getItem() instanceof IEnergyItemSC && canServiceTool(stack);
        }

        @Override protected boolean isModuleSlotValid(ItemStack stack) {
            if (stack.getItem() instanceof ItemArmorChipSC c) return c.getKind().tier() <= 2;
            if (stack.getItem() instanceof ItemArmorCoreSC c) return c.getKind().tier() <= 2;
            if (stack.getItem() instanceof ItemToolChipSC c) return c.getKind().tier() <= 2;
            return stack.getItem() instanceof ItemEmpModuleSC;
        }

        @Override protected boolean canServiceArmor(ArmorSuit suit) {
            return suit != null && !suit.requiresSingularStation(); // NANO and QUANTUM only
        }

        @Override protected boolean canServiceTool(ItemStack stack) {
            return !ToolModulesSC.requiresSingularStation(stack);
        }

        @Override public long getMaxEnergyStored() {
            return 500_000L + 100_000L * upgradeCount(UpgradeType.ENERGY_STORAGE);
        }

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
            return installModuleIntoSlot(-1);
        }

        private int idlePlayerScanCooldown;

        public static void serverTick(Level l, BlockPos p, BlockState s, ArmorStationBlockEntity be) {
            boolean work = be.tickFluidCapsuleSlot();
            if (be.isEffectivePowerOn()) {
                long[] budget = {Math.min(4096L, be.energyStored)};
                for (int i : EQUIP_SLOTS) work |= be.serviceItem(be.items.getStackInSlot(i), budget);
                if (be.idlePlayerScanCooldown > 0) {
                    be.idlePlayerScanCooldown--;
                } else {
                    List<Player> players = l.getEntitiesOfClass(Player.class, new AABB(p.above()), x -> !x.isSpectator());
                    if (players.isEmpty()) {
                        be.idlePlayerScanCooldown = 4;
                    } else {
                        for (Player player : players) {
                            for (ItemStack armor : player.getArmorSlots()) work |= be.serviceItem(armor, budget);
                        }
                    }
                }
            }
            if (work) be.setChanged();
            be.active(work);
        }
    }

    /**
     * Singular Service Station (SV): services EXO and SINGULAR armor (all T1..T4 chips & cores),
     * 14 Singular color schemes, Exo -> Singular conversion, and L1..L5 modernisation.
     */
    public static class SingularStationBlockEntity extends StationBE {
        private int mode, progress, totalTicks, mask;
        private long drawnEu;
        private final int[] drawnGases = new int[2];

        public SingularStationBlockEntity(BlockPos p, BlockState s) {
            super(SCContent7.SINGULAR_STATION_BE.get(), p, s, Tier.SV, 10, SINGULAR_GASES, 32000);
        }

        @Override protected boolean isArmorSlotValid(ItemStack stack) {
            if (stack.getItem() instanceof ItemEnergyArmorSC a) {
                return canServiceArmor(a.getSuit());
            }
            return target(stack) != null || (stack.getItem() instanceof IEnergyItemSC && canServiceTool(stack));
        }

        @Override protected boolean isModuleSlotValid(ItemStack stack) {
            return stack.getItem() instanceof ItemArmorChipSC
                    || stack.getItem() instanceof ItemArmorCoreSC
                    || stack.getItem() instanceof ItemToolChipSC
                    || stack.getItem() instanceof ItemEmpModuleSC;
        }

        @Override protected boolean canServiceArmor(ArmorSuit suit) {
            return suit != null && suit.requiresSingularStation(); // EXO and SINGULAR
        }

        @Override protected boolean canServiceTool(ItemStack stack) {
            return true; // Singular Station services all Exo/Singular tools + PE-1M and backwards-compatible tools
        }

        @Override public long getMaxEnergyStored() {
            return 500_000_000L + 10_000_000L * upgradeCount(UpgradeType.ENERGY_STORAGE);
        }

        @Override protected int effectiveTankCapacity() {
            return capacity + UpgradeType.tankBonusMb(upgradeCount(UpgradeType.TANK_EXTENSION));
        }

        @Override public boolean canAcceptUpgrade(UpgradeType type) {
            return type == UpgradeType.ENERGY_STORAGE
                    || type == UpgradeType.TRANSFORMER
                    || type == UpgradeType.UNIVERSAL_TRANSFORMER
                    || type == UpgradeType.TANK_EXTENSION;
        }

        public boolean isWorking() { return mode != 0; }
        @Override boolean locked() { return isWorking(); }
        public int getProgressTicks() { return progress; }
        public int getTotalTicks() { return totalTicks; }
        public int getProcessMode() { return mode; }

        public boolean applyScheme(SingularScheme scheme, int armorSlot) {
            if (scheme == null || locked()) return false;
            boolean changed = false;
            if (isEquipmentSlotIndex(armorSlot)) {
                ItemStack s = items.getStackInSlot(armorSlot);
                if (s.getItem() instanceof ItemEnergyArmorSC a && a.getSuit() == ArmorSuit.SINGULAR) {
                    ItemEnergyArmorSC.setScheme(s, scheme);
                    changed = true;
                } else if (s.getItem() instanceof ItemEnergyShieldSC sh && sh.getShieldType() == ShieldType.SINGULAR) {
                    EnergyShieldSC.setScheme(s, scheme);
                    changed = true;
                } else if (s.getItem() instanceof ItemEnergyBowSC bw && bw.getBowType() == BowType.SINGULAR) {
                    EnergyBowSC.setScheme(s, scheme);
                    changed = true;
                } else if (s.getItem() instanceof com.sc.item.PoweredCombatToolsSC.ItemBladeSC bl
                        && bl.getBladeType() == BladeType.SINGULAR) {
                    com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setScheme(s, scheme);
                    changed = true;
                } else if (s.getItem() instanceof ItemDrillSC dr
                        && dr.getDrillType() == DrillType.SINGULAR) {
                    com.sc.item.PoweredMiningToolsSC.setScheme(s, scheme);
                    changed = true;
                } else if (s.getItem() instanceof ItemSawSC sw
                        && sw.getSawType() == SawType.SINGULAR) {
                    com.sc.item.PoweredMiningToolsSC.setScheme(s, scheme);
                    changed = true;
                }
            }
            if (!changed) {
                for (int i : EQUIP_SLOTS) {
                    ItemStack s = items.getStackInSlot(i);
                    if (s.getItem() instanceof ItemEnergyArmorSC a && a.getSuit() == ArmorSuit.SINGULAR) {
                        ItemEnergyArmorSC.setScheme(s, scheme);
                        changed = true;
                    } else if (s.getItem() instanceof ItemEnergyShieldSC sh && sh.getShieldType() == ShieldType.SINGULAR) {
                        EnergyShieldSC.setScheme(s, scheme);
                        changed = true;
                    } else if (s.getItem() instanceof ItemEnergyBowSC bw && bw.getBowType() == BowType.SINGULAR) {
                        EnergyBowSC.setScheme(s, scheme);
                        changed = true;
                    } else if (s.getItem() instanceof com.sc.item.PoweredCombatToolsSC.ItemBladeSC bl
                            && bl.getBladeType() == BladeType.SINGULAR) {
                        com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setScheme(s, scheme);
                        changed = true;
                    } else if (s.getItem() instanceof ItemDrillSC dr
                            && dr.getDrillType() == DrillType.SINGULAR) {
                        com.sc.item.PoweredMiningToolsSC.setScheme(s, scheme);
                        changed = true;
                    } else if (s.getItem() instanceof ItemSawSC sw
                            && sw.getSawType() == SawType.SINGULAR) {
                        com.sc.item.PoweredMiningToolsSC.setScheme(s, scheme);
                        changed = true;
                    }
                }
            }
            if (changed) setChanged();
            return changed;
        }

        private int cachedStabilisers;
        private boolean cachedResonance;
        private long lastEnvScanTick = Long.MIN_VALUE;

        private void refreshEnvCache(boolean force) {
            if (level == null) {
                cachedStabilisers = 0;
                cachedResonance = false;
                return;
            }
            long now = level.getGameTime();
            if (!force && lastEnvScanTick != Long.MIN_VALUE && (now - lastEnvScanTick) < 40L) {
                return;
            }
            lastEnvScanTick = now;
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(worldPosition.offset(-4, -1, -4), worldPosition.offset(4, 1, 4))) {
                if (level.hasChunkAt(p) && level.getBlockState(p).getBlock() instanceof BlockGravStabiliserSC && ++n == 4) break;
            }
            cachedStabilisers = n;

            boolean res = false;
            Block singBlock = BuiltInRegistries.BLOCK.get(SiliconAgeMod.id("singular_reactor"));
            for (BlockPos p : BlockPos.betweenClosed(worldPosition.offset(-8, -8, -8), worldPosition.offset(8, 8, 8))) {
                if (!level.hasChunkAt(p)) continue;
                BlockState s = level.getBlockState(p);
                if (s.is(singBlock) && s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT)) {
                    res = true;
                    break;
                }
            }
            cachedResonance = res;
        }

        public int countNearbyStabilisers() {
            refreshEnvCache(false);
            return cachedStabilisers;
        }

        public boolean hasReactorResonance() {
            refreshEnvCache(false);
            return cachedResonance;
        }

        private Item target(ItemStack s) {
            if (s.getItem() instanceof ItemEnergyArmorSC a && a.getSuit() == ArmorSuit.EXO) {
                return SCContent7.armor(ArmorSuit.SINGULAR, a.getType()).get();
            }
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            if (!s.is(BuiltInRegistries.ITEM.get(SiliconAgeMod.id(id)))) return null;
            return switch (id) {
                case "drill_exo" -> SCContent7.drill(DrillType.SINGULAR).get();
                case "saw_exo" -> SCContent7.saw(SawType.SINGULAR).get();
                case "blade_exo" -> SCContent7.blade(BladeType.SINGULAR).get();
                case "greatsword_exo" -> SCContent7.greatsword(BladeType.SINGULAR).get();
                case "shield_exo" -> SCContent7.shield(ShieldType.SINGULAR).get();
                case "bow_exo" -> SCContent7.bow(BowType.SINGULAR).get();
                default -> null;
            };
        }

        public boolean startConversion() { return start(1); }
        public boolean startModernisation() { return start(2); }

        private boolean start(int kind) {
            if (isWorking() || level == null || level.isClientSide || !isEffectivePowerOn()) return false;
            int bits = 0, sum = 0, max = 1;
            var types = EnumSet.noneOf(ArmorItem.Type.class);
            for (int i : EQUIP_SLOTS) {
                ItemStack s = items.getStackInSlot(i);
                int lvl = 1;
                if (s.getCount() != 1) continue;
                if (kind == 1) {
                    if (target(s) == null) continue;
                } else {
                    if (!(s.getItem() instanceof ItemEnergyArmorSC a) || a.getSuit() != ArmorSuit.SINGULAR
                            || (lvl = a.getSingularLevel(s)) >= 5) continue;
                    types.add(a.getType());
                }
                bits |= 1 << i;
                sum += lvl;
                max = Math.max(max, lvl);
            }
            int rate = types.size() == 4 ? 80 : 100;
            long eu = (kind == 1 ? 5_000_000L : 10_000_000L) * sum * rate / 100;
            int matter = (kind == 1 ? 100 : 50) * sum * rate / 100;
            int helium = matter * 10;
            if (kind == 2) {
                refreshEnvCache(true);
                if (cachedResonance) eu = eu * 90 / 100;
            }
            if (bits == 0 || energyStored < eu || gases[0] < matter || gases[1] < helium) return false;
            energyStored -= drawnEu = eu;
            gases[0] -= drawnGases[0] = matter;
            gases[1] -= drawnGases[1] = helium;
            mask = bits;
            mode = kind;
            progress = 0;
            totalTicks = 200 * max;
            markDirtyAndSync();
            return true;
        }

        private void reset() {
            mode = progress = totalTicks = mask = 0;
            drawnEu = 0;
            Arrays.fill(drawnGases, 0);
            active(false);
            markDirtyAndSync();
        }

        @Override
        public void saveToItemStack(ItemStack stack) {
            cancelProcess();
            super.saveToItemStack(stack);
        }

        public boolean cancelProcess() {
            if (!isWorking()) return false;
            addEnergyInternal(drawnEu / 2);
            fillGas(names.get(0), drawnGases[0] / 2, false);
            fillGas(names.get(1), drawnGases[1] / 2, false);
            reset();
            return true;
        }

        private void finish() {
            int kind = mode;
            mode = 0;
            for (int i : EQUIP_SLOTS) {
                if ((mask & (1 << i)) != 0) {
                    ItemStack s = items.getStackInSlot(i);
                    if (kind == 2 && s.getItem() instanceof ItemEnergyArmorSC a) {
                        a.setSingularLevel(s, a.getSingularLevel(s) + 1);
                    } else if (kind == 1 && target(s) != null) {
                        ItemStack converted = s.transmuteCopy(target(s), 1);
                        if (ToolModulesSC.isModularEquipment(s)) {
                            ToolModulesSC.copyToolChips(s, converted);
                        }
                        items.setStackInSlot(i, converted);
                    }
                }
            }
            reset();
        }

        private int idlePlayerScanCooldown;

        public static void serverTick(Level l, BlockPos p, BlockState s, SingularStationBlockEntity be) {
            boolean work = be.tickFluidCapsuleSlot();
            if (be.isWorking() && be.isEffectivePowerOn()) {
                be.active(true);
                be.progress += be.mode == 1 ? 1
                        : Math.max(1, (int) Math.round(1 + 0.25 * be.countNearbyStabilisers()
                        + (be.hasReactorResonance() ? 0.3 : 0.0)));
                if (be.progress >= be.totalTicks) be.finish();
                else be.setChanged();
                return;
            }
            if (!be.isWorking() && be.isEffectivePowerOn()) {
                long[] budget = {Math.min(131_072L, be.energyStored)};
                for (int i : EQUIP_SLOTS) work |= be.serviceItem(be.items.getStackInSlot(i), budget);
                if (be.idlePlayerScanCooldown > 0) {
                    be.idlePlayerScanCooldown--;
                } else {
                    List<Player> players = l.getEntitiesOfClass(Player.class, new AABB(p.above()), x -> !x.isSpectator());
                    if (players.isEmpty()) {
                        be.idlePlayerScanCooldown = 4;
                    } else {
                        for (Player player : players) {
                            for (ItemStack armor : player.getArmorSlots()) work |= be.serviceItem(armor, budget);
                        }
                    }
                }
            }
            if (work) be.setChanged();
            be.active(work);
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            t.putIntArray("Process", new int[]{mode, progress, totalTicks, mask, drawnGases[0], drawnGases[1]});
            t.putLong("DrawnEU", drawnEu);
        }

        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            int[] a = t.getIntArray("Process");
            if (a.length == 6 && a[0] >= 0 && a[0] <= 2) {
                mode = a[0];
                totalTicks = Math.max(0, a[2]);
                progress = Math.clamp(a[1], 0, Math.max(1, totalTicks));
                mask = a[3] & 0x3FF;
                drawnGases[0] = Math.clamp(a[4], 0, effectiveTankCapacity());
                drawnGases[1] = Math.clamp(a[5], 0, effectiveTankCapacity());
                drawnEu = Math.clamp(t.getLong("DrawnEU"), 0L, getMaxEnergyStored());
                if (mode != 0 && totalTicks <= 0) mode = 0;
            }
        }
    }
}
