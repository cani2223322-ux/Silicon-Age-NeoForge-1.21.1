package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.Tier;
import com.sc.init.SCContent1;
import com.sc.machine.UpgradeType;
import com.sc.material.SimpleComponentId;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.*;
import org.jetbrains.annotations.Nullable;

public class BlockFarmSC extends Block implements EntityBlock {
    public enum FarmKind {
        AUTOFARM("autofarm"), TREEFARM("treefarm"), LIVESTOCK("livestock");
        private final String id;
        FarmKind(String id) { this.id = id; }
        public String id() { return id; }
    }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final FarmKind kind;
    private final Supplier<BlockEntityType<FarmBlockEntity>> type;
    private final BiConsumer<ServerPlayer, FarmBlockEntity> menu;

    public BlockFarmSC(BlockBehaviour.Properties props, FarmKind kind,
            Supplier<BlockEntityType<FarmBlockEntity>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, FarmBlockEntity> menuOpener) {
        super(props);
        this.kind = kind; type = beTypeSupplier; menu = menuOpener;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }
    public FarmKind getFarmKind() { return kind; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override public FarmBlockEntity newBlockEntity(BlockPos p, BlockState s) { return new FarmBlockEntity(type.get(), p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide || t != type.get() ? null : (w,p,b,e) -> ((FarmBlockEntity)e).tick((ServerLevel)w);
    }
    @Override public void setPlacedBy(Level l, BlockPos p, BlockState s, @Nullable LivingEntity e, ItemStack stack) {
        super.setPlacedBy(l,p,s,e,stack);
        if (!l.isClientSide && l.getBlockEntity(p) instanceof FarmBlockEntity f) f.applyPlacedFromItem(stack);
    }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState n, boolean moving) {
        if (!s.is(n.getBlock()) && !l.isClientSide && l.getBlockEntity(p) instanceof FarmBlockEntity f)
            for (int i=0;i<f.items.getSlots();i++) popResource(l,p,f.items.extractItem(i,Integer.MAX_VALUE,false));
        super.onRemove(s,l,p,n,moving);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player a, InteractionHand h, BlockHitResult hit) {
        if (kind == FarmKind.AUTOFARM && l.getBlockEntity(p) instanceof FarmBlockEntity f) {
            if (l.isClientSide) {
                return net.neoforged.neoforge.fluids.FluidUtil.getFluidHandler(stack).isPresent()
                        ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (FluidUtil.interactWithFluidHandler(a, h, f.water)) {
                return ItemInteractionResult.CONSUME;
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player a, BlockHitResult hit) {
        if (menu == null || !(l.getBlockEntity(p) instanceof FarmBlockEntity f)) return InteractionResult.PASS;
        if (a instanceof ServerPlayer sp) menu.accept(sp,f);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    public static class FarmBlockEntity extends BlockEntityEnergyBase {
        public static final int TOTAL_SLOTS = 17;
        public static final int SLOT_EXTRA_0 = 15;
        public static final int SLOT_EXTRA_1 = 16;

        private int mode, herdLimit=10, offX, offY, offZ, doneOps, cursor, inZoneCount;
        private boolean fatten, showing, activeTick;
        private final ItemStackHandler items = new ItemStackHandler(TOTAL_SLOTS) {
            @Override public int getSlotLimit(int slot) {
                return (getFarmKind() == FarmKind.LIVESTOCK && slot == SLOT_EXTRA_0) ? 1 : super.getSlotLimit(slot);
            }
            @Override protected void onContentsChanged(int slot) { setChanged(); }
        };
        private final IItemHandler automationItems = new IItemHandler() {
            public int getSlots() { return TOTAL_SLOTS; }
            public ItemStack getStackInSlot(int i) { return items.getStackInSlot(i); }
            public int getSlotLimit(int i) {
                return (getFarmKind() == FarmKind.LIVESTOCK && i == SLOT_EXTRA_0) ? 1 : items.getSlotLimit(i);
            }
            public boolean isItemValid(int i, ItemStack s) {
                if (i >= 0 && i < 6) return true;
                if (getFarmKind() == FarmKind.LIVESTOCK) return i == SLOT_EXTRA_0 && s.is(Items.SHEARS);
                return (i == SLOT_EXTRA_0 || i == SLOT_EXTRA_1) && s.is(Items.BONE_MEAL);
            }
            public ItemStack insertItem(int i, ItemStack s, boolean sim) { return isItemValid(i,s) ? items.insertItem(i,s,sim) : s; }
            public ItemStack extractItem(int i,int n,boolean sim) { return n>0 && i>=6 && i<15 ? items.extractItem(i,n,sim) : ItemStack.EMPTY; }
        };
        private final FluidTank water = new FluidTank(8000, f -> f.getFluid()==Fluids.WATER) {
            @Override protected void onContentsChanged() { setChanged(); }
        };
        public FarmBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type,pos,state,Tier.LV,4); }
        public FarmKind getFarmKind() { return ((BlockFarmSC)getBlockState().getBlock()).kind; }
        public FluidTank getWaterTank() { return water; }
        public ItemStackHandler getItemInventory() { return items; }
        public IItemHandler getAutomationItemHandler() { return automationItems; }
        public int getMode() { return mode; }
        public void setMode(int v) {
            int maxMode = getFarmKind() == FarmKind.LIVESTOCK ? 3 : 2;
            mode = Math.clamp(v, 0, maxMode);
            markDirtyAndSync();
        }
        public int getHerdLimit() { return herdLimit; }
        public void setHerdLimit(int v) { herdLimit=Math.clamp(v,2,256); markDirtyAndSync(); }
        public boolean isFatten() { return fatten; }
        public void setFatten(boolean v) { fatten=v; markDirtyAndSync(); }
        public boolean isShowing() { return showing; }
        public void toggleShow() { showing = !showing; markDirtyAndSync(); }
        public boolean isActiveNow() { return activeTick; }
        public int getInZoneCount() { return inZoneCount; }
        public int getOffX() { return offX; }
        public int getOffY() { return offY; }
        public int getOffZ() { return offZ; }
        public void setOffsets(int x,int y,int z) {
            offX = Math.clamp(x, -4, 4);
            offY = Math.clamp(y, -4, 4);
            offZ = Math.clamp(z, -4, 4);
            markDirtyAndSync();
        }
        public void changeOffset(int axis, int delta) {
            if (axis == 0) offX = Math.clamp(offX + delta, -4, 4);
            else if (axis == 1) offY = Math.clamp(offY + delta, -4, 4);
            else offZ = Math.clamp(offZ + delta, -4, 4);
            markDirtyAndSync();
        }
        public void centreOffsets() { offX = 0; offY = 0; offZ = 0; markDirtyAndSync(); }
        public void clearWaterTank() {
            if (water.isEmpty()) return;
            water.setFluid(FluidStack.EMPTY);
            markDirtyAndSync();
        }
        public int getDoneOps() { return doneOps; }
        public int halfSize() { return 4+2*Math.min(2,upgradeCount(UpgradeType.FARM_RANGE)); }
        public int getRadius() { return halfSize(); }
        @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction side) { return false; }
        @Override public boolean canAcceptUpgrade(UpgradeType t) {
            return t==UpgradeType.FARM_RANGE || (t.treeFarmOnly() && getFarmKind()==FarmKind.TREEFARM)
                    || t==UpgradeType.TRANSFORMER || t==UpgradeType.UNIVERSAL_TRANSFORMER || t==UpgradeType.ENERGY_STORAGE;
        }
        private int find(Predicate<ItemStack> test) {
            for(int i=0;i<6;i++) if(!items.getStackInSlot(i).isEmpty() && test.test(items.getStackInSlot(i))) return i;
            return -1;
        }
        private ItemStack insert(ItemStack s,int from,int to) {
            for(int i=from;i<to && !s.isEmpty();i++) s=items.insertItem(i,s,false);
            return s;
        }
        private void output(ServerLevel l,ItemStack s) { popResource(l,worldPosition.above(),insert(s,6,15)); }
        private boolean paid(int eu) { consumeEnergyInternal(eu); doneOps++; setChanged(); return true; }
        private void push(ServerLevel l) {
            for(Direction d:Direction.values()) {
                BlockPos p=worldPosition.relative(d);
                if(!l.hasChunkAt(p)) continue;
                IItemHandler h=l.getCapability(Capabilities.ItemHandler.BLOCK,p,d.getOpposite());
                if(h==null || h==automationItems) continue;
                for(int i=6;i<15;i++) {
                    ItemStack s=items.getStackInSlot(i);
                    if(!s.isEmpty()) items.extractItem(i,s.getCount()-ItemHandlerHelper.insertItemStacked(h,s.copy(),false).getCount(),false);
                }
            }
        }
        private boolean isProtectedTarget(ServerLevel l, BlockPos p) {
            return BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isBlockChangeBlockedByOtherField(l, worldPosition, p);
        }
        private boolean isValidLivestockTarget(ServerLevel l, Animal a) {
            return a.isAlive()
                    && !a.hasCustomName()
                    && !a.isLeashed()
                    && !a.isVehicle()
                    && !a.isInvulnerable()
                    && !isProtectedTarget(l, a.blockPosition());
        }
        private void tick(ServerLevel l) {
            long time=l.getGameTime();
            if(time%10==0) push(l);
            if(time%20!=0) return;
            boolean active=false;
            if(isEffectivePowerOn()) {
                BlockPos c=worldPosition.offset(offX,offY-1,offZ);
                int r=halfSize(), n=2*r+1;
                if(getFarmKind()==FarmKind.LIVESTOCK) active=animals(l,new AABB(c).inflate(r,3,r));
                else {
                    boolean tree=getFarmKind()==FarmKind.TREEFARM;
                    if(!tree && water.getFluidAmount()>=1000 && l.hasChunkAt(c) && !isProtectedTarget(l,c)) {
                        BlockState g=l.getBlockState(c);
                        if((g.is(Blocks.DIRT)||g.is(Blocks.GRASS_BLOCK)||g.is(Blocks.FARMLAND)||g.isAir())
                                && l.setBlockAndUpdate(c,Blocks.WATER.defaultBlockState())) { water.drain(1000,FluidAction.EXECUTE); active=paid(0); }
                    }
                    for(int i=0;i<n*n && !active;i++) {
                        int k=Math.floorMod(cursor++,n*n), x=k%n-r,z=k/n-r;
                        BlockPos p=c.offset(x,1,z);
                        if(l.hasChunkAt(p) && !p.equals(worldPosition) && !isProtectedTarget(l,p)) active=tree ? tree(l,p,x,z) : crop(l,p);
                    }
                }
            }
            activeTick = active;
            if(getBlockState().getValue(LIT)!=active) l.setBlock(worldPosition,getBlockState().setValue(LIT,active),Block.UPDATE_CLIENTS);
        }
        private boolean meal(ServerLevel l,BlockPos p) {
            int i = -1;
            for (int s = SLOT_EXTRA_0; s <= SLOT_EXTRA_1; s++) {
                if (items.getStackInSlot(s).is(Items.BONE_MEAL)) { i = s; break; }
            }
            if (i < 0) i = find(s->s.is(Items.BONE_MEAL));
            if(i<0 || energyStored<100 || !BoneMealItem.growCrop(items.getStackInSlot(i),l,p)) return false;
            return paid(100);
        }
        private static boolean seed(ItemStack s) {
            return s.is(Items.WHEAT_SEEDS)||s.is(Items.CARROT)||s.is(Items.POTATO)||s.is(Items.BEETROOT_SEEDS)||s.is(Items.SUGAR_CANE);
        }
        private boolean crop(ServerLevel l,BlockPos p) {
            BlockState b=l.getBlockState(p),g=l.getBlockState(p.below());
            int caneSteps = 0;
            while(caneSteps++ < 4 && b.is(Blocks.SUGAR_CANE) && l.getBlockState(p.above()).is(Blocks.SUGAR_CANE)) {
                p=p.above();
                b=l.getBlockState(p);
            }
            if(isProtectedTarget(l,p)) return false;
            boolean cane=b.is(Blocks.SUGAR_CANE) && l.getBlockState(p.below()).is(Blocks.SUGAR_CANE);
            if(energyStored>=30 && (cane || b.getBlock() instanceof CropBlock crop && crop.isMaxAge(b))) {
                List<ItemStack> drops=Block.getDrops(b,l,p,null);
                Block cropBlock = b.getBlock();
                if(!cane) {
                    ItemStack planting=drops.stream().filter(s->Block.byItem(s.getItem())==cropBlock).findFirst().orElse(ItemStack.EMPTY);
                    if(planting.isEmpty()) return false;
                    planting.shrink(1);
                }
                if(!l.setBlockAndUpdate(p,cane?Blocks.AIR.defaultBlockState():b.getBlock().defaultBlockState())) return false;
                for(ItemStack s:drops) {
                    if(seed(s)) {
                        int keep=32;
                        for(int i=0;i<6;i++) if(items.getStackInSlot(i).is(s.getItem())) keep-=items.getStackInSlot(i).getCount();
                        if(keep>0) s.grow(insert(s.split(Math.min(keep,s.getCount())),0,6).getCount());
                    }
                    output(l,s);
                }
                return paid(30);
            }
            if(!b.isAir()) return b.getBlock() instanceof CropBlock && meal(l,p);
            if(energyStored<20) return false;
            final BlockPos target=p;
            int i=find(s->seed(s) && Block.byItem(s.getItem()).defaultBlockState().canSurvive(l,target));
            if(i>=0 && l.setBlockAndUpdate(p,Block.byItem(items.getStackInSlot(i).getItem()).defaultBlockState())) { items.extractItem(i,1,false); return paid(20); }
            return energyStored>=50 && !isProtectedTarget(l,p.below()) && (g.is(Blocks.DIRT)||g.is(Blocks.GRASS_BLOCK)) && l.setBlockAndUpdate(p.below(),Blocks.FARMLAND.defaultBlockState()) && paid(50);
        }
        private boolean tree(ServerLevel l,BlockPos base,int x,int z) {
            int maxY = Math.min(l.getMaxBuildHeight() - 1,
                    l.getHeight(Heightmap.Types.WORLD_SURFACE, base.getX(), base.getZ()));
            int topDy = Math.max(0, maxY - base.getY());
            BlockPos.MutableBlockPos cursorPos = new BlockPos.MutableBlockPos(base.getX(), 0, base.getZ());
            for(int y=topDy;y>=0;y--) {
                cursorPos.setY(base.getY() + y);
                BlockState b=l.getBlockState(cursorPos);
                if(b.isAir() || b.is(SCContent1.HEVEA_LOG.get()) || b.is(SCContent1.HEVEA_LEAVES.get())) continue;
                if(isProtectedTarget(l, cursorPos)) continue;
                if(b.getBlock() instanceof BlockHeveaCutSC) {
                    if(energyStored>=20 && upgradeCount(UpgradeType.TREE_TAP)>0) {
                        BlockPos p = cursorPos.immutable();
                        int n=BlockHeveaCutSC.harvest(l,p,l.random);
                        if(n>0) { output(l,new ItemStack(SCContent1.component(SimpleComponentId.LATEX).get(),n)); return paid(20); }
                    }
                    continue;
                }
                boolean leaf=b.is(BlockTags.LEAVES); int cost=leaf?5:40;
                if((leaf||b.is(BlockTags.LOGS)) && energyStored>=cost) {
                    BlockPos p = cursorPos.immutable();
                    List<ItemStack> drops=leaf && upgradeCount(UpgradeType.TREE_SHEARS)>0 ? List.of(new ItemStack(b.getBlock())) : Block.getDrops(b,l,p,null);
                    if(l.removeBlock(p,false)) { drops.forEach(s->output(l,s)); return paid(cost); }
                }
            }
            if(isProtectedTarget(l, base)) return false;
            BlockState b=l.getBlockState(base);
            if(b.getBlock() instanceof SaplingBlock || b.is(SCContent1.HEVEA_SAPLING.get())) return meal(l,base);
            if(!b.isAir() || ((x|z)&1)!=0 || energyStored<20) return false;
            int i=find(s->{ Block a=Block.byItem(s.getItem()); return (a instanceof SaplingBlock || a==SCContent1.HEVEA_SAPLING.get()) && a.defaultBlockState().canSurvive(l,base); });
            if(i<0 || !l.setBlockAndUpdate(base,Block.byItem(items.getStackInSlot(i).getItem()).defaultBlockState())) return false;
            items.extractItem(i,1,false); return paid(20);
        }
        private void collect(ServerLevel l,AABB box) {
            for(ItemEntity e:l.getEntitiesOfClass(ItemEntity.class,box)) {
                if(isProtectedTarget(l,e.blockPosition())) continue;
                ItemStack rest=insert(e.getItem().copy(),6,15);
                if(rest.isEmpty()) e.discard(); else e.setItem(rest);
            }
        }
        private boolean animals(ServerLevel l,AABB box) {
            collect(l,box);
            var fake=FakePlayerFactory.getMinecraft(l);
            List<Animal> herd=l.getEntitiesOfClass(Animal.class,box,a->a.isAlive() && !isProtectedTarget(l,a.blockPosition()) && switch(mode) {
                case 0 -> a instanceof Sheep; case 1 -> a instanceof Cow; case 2 -> a instanceof Pig; default -> a instanceof Chicken;
            });
            inZoneCount = herd.size();
            List<Animal> adults=herd.stream().filter(a->!a.isBaby()).toList();
            int shearsSlot = items.getStackInSlot(SLOT_EXTRA_0).is(Items.SHEARS) ? SLOT_EXTRA_0 : find(s->s.is(Items.SHEARS));
            if(shearsSlot>=0 && energyStored>=200) {
                for(Animal a:adults) if(a instanceof Sheep sheep && sheep.readyForShearing() && isValidLivestockTarget(l,sheep)) {
                    sheep.shear(SoundSource.BLOCKS);
                    items.getStackInSlot(shearsSlot).hurtAndBreak(1,l,fake,item->{});
                    collect(l,box); return paid(200);
                }
            }
            if((mode!=0 || fatten) && adults.size()>Math.max(2,herdLimit) && energyStored>=600) {
                for(int idx=adults.size()-1; idx>=0; idx--) {
                    Animal a=adults.get(idx);
                    if(!isValidLivestockTarget(l,a)) continue;
                    if(a.hurt(l.damageSources().playerAttack(fake),100.0F)) { collect(l,box); return paid(600); }
                }
            }
            if(energyStored<400 || herd.size()>=herdLimit+(fatten?8:0)) return false;
            var pair=adults.stream().filter(a->a.getAge()==0 && !a.isInLove()).limit(2).toList();
            if(pair.size()<2) return false;
            int i=find(s->s.getCount()>=2 && pair.getFirst().isFood(s) && pair.getLast().isFood(s));
            if(i<0) return false;
            items.extractItem(i,2,false); pair.forEach(a->a.setInLove(fake)); return paid(400);
        }
        @Override protected FluidStack exportSavedTank1() { return water.getFluid().copy(); }
        @Override protected void importSavedTanks(FluidStack a,FluidStack b) { water.setFluid(FluidStack.EMPTY); water.fill(a,FluidAction.EXECUTE); }
        @Override protected void writeSavedExtra(CompoundTag t) {
            t.putInt("Mode",mode); t.putInt("HerdLimit",herdLimit); t.putBoolean("Fatten",fatten);
            t.putBoolean("Showing",showing); t.putInt("InZone",inZoneCount);
            t.putInt("OffX",offX); t.putInt("OffY",offY); t.putInt("OffZ",offZ); t.putInt("DoneOps",doneOps);
        }
        @Override protected void readSavedExtra(CompoundTag t) {
            mode=Math.clamp(t.getInt("Mode"),0,3); herdLimit=t.contains("HerdLimit")?Math.clamp(t.getInt("HerdLimit"),2,256):10;
            fatten=t.getBoolean("Fatten"); showing=t.getBoolean("Showing"); inZoneCount=Math.max(0,t.getInt("InZone"));
            offX=Math.clamp(t.getInt("OffX"),-4,4); offY=Math.clamp(t.getInt("OffY"),-4,4); offZ=Math.clamp(t.getInt("OffZ"),-4,4);
            doneOps=Math.max(0,t.getInt("DoneOps"));
        }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r) {
            super.saveAdditional(t,r); writeSavedExtra(t); t.put("FarmItems",items.serializeNBT(r)); t.put("Water",water.writeToNBT(r,new CompoundTag()));
        }
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r) {
            super.loadAdditional(t,r); readSavedExtra(t);
            if (t.contains("FarmItems")) {
                ItemStackHandler legacy = new ItemStackHandler();
                legacy.deserializeNBT(r, t.getCompound("FarmItems"));
                for (int i = 0; i < TOTAL_SLOTS; i++) {
                    items.setStackInSlot(i, i < legacy.getSlots() ? legacy.getStackInSlot(i) : ItemStack.EMPTY);
                }
            }
            water.readFromNBT(r,t.getCompound("Water"));
        }
    }
}
