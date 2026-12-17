package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.Tier;
import com.sc.item.ItemUpgradeSC;
import com.sc.item.QuarryItemsSC.*;
import com.sc.machine.*;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.DynamicCrusherCompatSC;
import com.sc.recipe.MachineRecipe;
import com.sc.init.SCContent1;
import com.sc.worldgen.OreEntry;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.*;
import org.jetbrains.annotations.Nullable;
import static com.sc.machine.QuarryModuleKind.*;

// Непроверенные контракты проекта: SCContent1, OreKind, CrusherRecipe,
// тип результата getArea() и сигнатуры методов предметов. Сборка не запускалась.
public class BlockQuarrySC extends Block implements EntityBlock {
    public static final TicketController QUARRY_TICKETS = new TicketController(
            SiliconAgeMod.id("quarry_loader"),
            (level, helper) -> helper.getBlockTickets().keySet().forEach(helper::removeAllTickets)
    );
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final Tier tier;
    private final Supplier<BlockEntityType<QuarryBlockEntity>> type;
    private final BiConsumer<ServerPlayer, QuarryBlockEntity> opener;

    public BlockQuarrySC(BlockBehaviour.Properties props, Tier quarryTier,
            Supplier<BlockEntityType<QuarryBlockEntity>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, QuarryBlockEntity> menuOpener) {
        super(props);
        tier = quarryTier; type = beTypeSupplier; opener = menuOpener;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }
    public Tier getQuarryTier() { return tier; }
    public boolean isExo() { return tier == Tier.XV; }
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new QuarryBlockEntity(type.get(), p, s); }
    @Nullable public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide || t != type.get() ? null : (w,p,b,e) -> ((QuarryBlockEntity)e).serverTick((ServerLevel)w);
    }
    public void setPlacedBy(Level l, BlockPos p, BlockState s, @Nullable LivingEntity who, ItemStack stack) {
        super.setPlacedBy(l,p,s,who,stack);
        if (!l.isClientSide && l.getBlockEntity(p) instanceof QuarryBlockEntity q) {
            q.applyPlacedFromItem(stack); q.owner = who == null ? null : who.getUUID(); q.setChanged();
        }
    }
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (opener == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof QuarryBlockEntity q) opener.accept(sp,q);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && l instanceof ServerLevel sl && l.getBlockEntity(p) instanceof QuarryBlockEntity q) {
            q.tickets(sl,null);
            for (int i=0;i<56;i++) popResource(l,p,q.items.extractItem(i,Integer.MAX_VALUE,false));
        }
        super.onRemove(s,l,p,next,moving);
    }

    public static class QuarryBlockEntity extends BlockEntityEnergyBase {
        public static final int SLOT_HEAD=45, SLOT_SCANNER=46, SLOT_CARD=47, SLOT_LENS=48;
        private static final TagKey<Block> ORES = BlockTags.create(ResourceLocation.fromNamespaceAndPath("c","ores"));
        private static final Set<Item> JUNK = Set.of(Items.STONE,Items.COBBLESTONE,Items.DEEPSLATE,
                Items.COBBLED_DEEPSLATE,Items.DIRT,Items.GRAVEL,Items.SAND,Items.NETHERRACK,
                Items.TUFF,Items.ANDESITE,Items.DIORITE,Items.GRANITE);
        private final Set<ChunkPos> forced = new HashSet<>();
        private UUID owner;
        private int sizeX,sizeZ,bottomY=Integer.MIN_VALUE,layerY=Integer.MIN_VALUE,cursor;
        private boolean running=true,done,loading;
        private long minedCount;
        private double workProgress;
        private final FluidTank pumpTank = new FluidTank(32000) { protected void onContentsChanged(){setChanged();} };
        private final FluidTank washTank = new FluidTank(32000,f->f.getFluid()==Fluids.WATER) {
            protected void onContentsChanged(){setChanged();}
        };
        private final ItemStackHandler items = new ItemStackHandler(56) {
            public int getSlotLimit(int i){return i<27?64:1;}
            public boolean isItemValid(int i,ItemStack s){
                if(i<27)return false;
                if(i<45){
                    var k=ItemQuarryModuleSC.kindOf(s);
                    return k!=null ? k.allowedIn(isExo(),baseTier) && moduleCount(k)<k.maxCount()
                            : ItemUpgradeSC.typeOf(s)!=null;
                }
                return switch(i){
                    case 45 -> !isExo() && ItemDrillHeadSC.kindOf(s)!=null;
                    case 46 -> s.getItem() instanceof ItemOreScannerSC;
                    case 47 -> !isExo() && s.getItem() instanceof ItemAreaCardSC;
                    default -> isExo() && i<52+moduleCount(RESONATOR) && s.getItem() instanceof ItemOreLensSC;
                };
            }
            protected void onContentsChanged(int i){
                if(loading)return;
                if(i>=27&&i<45){resize();onUpgradesChanged();}
                if(i==47){layerY=Integer.MIN_VALUE;cursor=0;done=false;}
                setChanged();
            }
        };
        private boolean inMineTransaction;
        private final IItemHandler automationItems = new IItemHandler(){
            public int getSlots(){return 27;}
            public ItemStack getStackInSlot(int i){return i>=0&&i<27?items.getStackInSlot(i):ItemStack.EMPTY;}
            public ItemStack insertItem(int i,ItemStack s,boolean sim){return s;}
            public ItemStack extractItem(int i,int n,boolean sim){return !inMineTransaction&&i>=0&&i<27?items.extractItem(i,n,sim):ItemStack.EMPTY;}
            public int getSlotLimit(int i){return 64;}
            public boolean isItemValid(int i,ItemStack s){return false;}
        };
        private static Tier resolveTier(BlockState s){return ((BlockQuarrySC)s.getBlock()).getQuarryTier();}
        public QuarryBlockEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){
            super(type,pos,state,resolveTier(state),4); resize();
        }
        public boolean isExo(){return baseTier==Tier.XV;}
        public boolean isEnergySink(@Nullable Direction d){return true;}
        public boolean isEnergySource(@Nullable Direction d){return false;}
        public ItemStackHandler getItemInventory(){return items;}
        public IItemHandler getAutomationItemHandler(){return automationItems;}
        public FluidTank getPumpTank(){return pumpTank;}
        public FluidTank getWashTank(){return washTank;}
        public boolean isRunning(){return running;}
        public boolean isDone(){return done;}
        public int getLayerY(){return layerY;}
        public long getMinedCount(){return minedCount;}
        public int getBottomY(){return bottomY==Integer.MIN_VALUE&&level!=null?level.getMinBuildHeight():bottomY;}
        public void setBottomY(int y){bottomY=y;done=false;markDirtyAndSync();}
        public void setRunning(boolean b){running=b;if(!b&&level instanceof ServerLevel s)tickets(s,null);markDirtyAndSync();}
        public int moduleCount(QuarryModuleKind k){
            int n=0;
            if(items!=null&&k.allowedIn(isExo(),baseTier))for(int i=27;i<45;i++)
                if(ItemQuarryModuleSC.kindOf(items.getStackInSlot(i))==k)n+=items.getStackInSlot(i).getCount();
            return Math.min(n,k.maxCount());
        }
        public int upgradeCount(UpgradeType t){
            int n=super.upgradeCount(t);
            if(items!=null)for(int i=27;i<45;i++)if(ItemUpgradeSC.typeOf(items.getStackInSlot(i))==t)n+=items.getStackInSlot(i).getCount();
            return t.effectiveCount(n);
        }
        public long getMaxEnergyStored(){
            return (isExo()?20_000_000L:super.getMaxEnergyStored())+(long)upgradeCount(UpgradeType.ENERGY_STORAGE)*100_000L;
        }
        private void resize(){
            sizeX=sizeZ=switch(baseTier){case LV->8;case MV->16;case HV->32;default->64;}+8*moduleCount(RADIUS);
            pumpTank.setCapacity(32000*(1+moduleCount(TANK)));
        }
        private void tickets(ServerLevel s,@Nullable BlockPos target){
            Set<ChunkPos> wanted=new HashSet<>();
            if(target!=null&&moduleCount(CHUNK_LOADER)>0&&running&&!done&&isEffectivePowerOn()){
                wanted.add(new ChunkPos(worldPosition));wanted.add(new ChunkPos(target));
            }
            forced.removeIf(c->{if(wanted.contains(c))return false;
                QUARRY_TICKETS.forceChunk(s,worldPosition,c.x,c.z,false,true);return true;});
            for(var c:wanted)if(!forced.contains(c)&&QUARRY_TICKETS.forceChunk(s,worldPosition,c.x,c.z,true,true))forced.add(c);
        }
        public void setRemoved(){if(level instanceof ServerLevel s)tickets(s,null);super.setRemoved();}
        private void eject(ServerLevel s){
            for(var d:Direction.values()){
                var h=s.getCapability(Capabilities.ItemHandler.BLOCK,worldPosition.relative(d),d.getOpposite());
                if(h==null)continue;
                for(int i=0;i<27;i++){
                    var a=items.getStackInSlot(i);if(a.isEmpty())continue;
                    var r=ItemHandlerHelper.insertItemStacked(h,a.copy(),false);
                    items.extractItem(i,a.getCount()-r.getCount(),false);
                }
            }
        }
        private ItemStack virtualPickWithFortune(ServerLevel s,int n){
            var pick=new ItemStack(Items.NETHERITE_PICKAXE);
            if(n>0)pick.enchant(s.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.FORTUNE),n);
            return pick;
        }
        private Block haul(ServerLevel s){
            Map<Block,Long> pool=new LinkedHashMap<>();
            for(var o:OreEntry.values())pool.put(SCContent1.stoneOre(o).get(),1L);
            for(var b:List.of(SCContent1.LIMESTONE.get(),Blocks.COAL_ORE,Blocks.IRON_ORE,Blocks.COPPER_ORE,
                    Blocks.GOLD_ORE,Blocks.REDSTONE_ORE,Blocks.LAPIS_ORE,Blocks.DIAMOND_ORE,Blocks.EMERALD_ORE))pool.put(b,1L);
            boolean deep=moduleCount(DEEP_SCAN)>0;
            if(deep)for(var b:BuiltInRegistries.BLOCK)if(b.defaultBlockState().is(ORES)&&b.asItem()!=Items.AIR)pool.putIfAbsent(b,1L);
            for(int i=48;i<52+moduleCount(RESONATOR);i++){
                var lens=items.getStackInSlot(i);if(lens.isEmpty())continue;
                var b=ItemOreLensSC.targetBlockOf(lens);
                if(b!=null&&(deep||!ItemOreLensSC.isForeignModOre(lens)))pool.computeIfPresent(b,(k,v)->v*(moduleCount(STABILIZER)>0?7:5));
            }
            long r=(long)(s.random.nextDouble()*pool.values().stream().mapToLong(Long::longValue).sum());
            for(var e:pool.entrySet())if((r-=e.getValue())<0)return e.getKey();
            return Blocks.IRON_ORE;
        }
        private int water;
        private List<ItemStack> process(ServerLevel s,List<ItemStack> drops,QuarryModuleKind k){
            if(moduleCount(k)==0)return drops;
            List<ItemStack> out=new ArrayList<>();
            for(var a:drops){
                if(k==CRUSH){
                    var in=new SingleRecipeInput(a);
                    var rec=DynamicCrusherCompatSC.findRecipe(s,a);
                    if(rec!=null){var b=rec.value().assemble(in,s.registryAccess());
                        if(!b.isEmpty()){out.add(b.copyWithCount(b.getCount()*a.getCount()));continue;}}
                }else if(k!=WASH||water>=1000){
                    var in=new MachineRecipe.MachineInput(k==WASH?MachineType.ORE_WASHER:MachineType.CENTRIFUGE,
                            List.of(a),k==WASH?new FluidStack(Fluids.WATER,1000):FluidStack.EMPTY,FluidStack.EMPTY);
                    var rec=s.getRecipeManager().getRecipeFor(MachineRecipe.TYPE_INSTANCE,in,s);
                    if(rec.isPresent()&&rec.get().value().itemInputs().size()==1){
                        var m=rec.get().value();int n=m.itemInputs().getFirst().count(),count=a.getCount();
                        while(count>=n&&(k!=WASH||water>=1000)){
                            count-=n;if(k==WASH)water-=1000;out.addAll(m.itemOutputs());
                            for(var b:m.byproducts())if(s.random.nextFloat()<b.chance())out.add(b.stack().copy());
                        }
                        if(count>0)out.add(a.copyWithCount(count));continue;
                    }
                }
                out.add(a);
            }
            return out;
        }
        private ItemStack insertIntoBuffer(ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return ItemStack.EMPTY;
            ItemStack rem = stack.copy();
            for (int pass = 0; pass < 2 && !rem.isEmpty(); pass++) {
                for (int i = 0; i < 27 && !rem.isEmpty(); i++) {
                    ItemStack cur = items.getStackInSlot(i);
                    if (pass == 0) {
                        if (cur.isEmpty() || !ItemStack.isSameItemSameComponents(cur, rem)) continue;
                        int add = Math.min(rem.getCount(), Math.min(64, cur.getMaxStackSize()) - cur.getCount());
                        if (add <= 0) continue;
                        if (!simulate) {
                            ItemStack next = cur.copy();
                            next.grow(add);
                            items.setStackInSlot(i, next);
                        }
                        rem.shrink(add);
                    } else if (cur.isEmpty()) {
                        int add = Math.min(rem.getCount(), Math.min(64, rem.getMaxStackSize()));
                        if (!simulate) items.setStackInSlot(i, rem.copyWithCount(add));
                        rem.shrink(add);
                    }
                }
            }
            return rem;
        }
        private boolean mine(ServerLevel s,BlockPos p,BlockState b,long cost){
            var f=b.getFluidState();boolean pump=!isExo()&&b.getBlock() instanceof LiquidBlock;
            var fluid=pump?new FluidStack(f.getType(),1000):FluidStack.EMPTY;
            if(pump&&pumpTank.fill(fluid,FluidAction.SIMULATE)!=1000)return false;
            List<ItemStack> drops=pump?List.of():moduleCount(SILK)>0||isExo()&&moduleCount(PICK)==0
                    ?List.of(new ItemStack(b.getBlock())):Block.getDrops(b,s,p,isExo()?null:s.getBlockEntity(p),null,virtualPickWithFortune(s,moduleCount(FORTUNE)));
            water=washTank.getFluidAmount();
            for(var k:List.of(CRUSH,WASH,CENTRIFUGE))drops=process(s,drops,k);
            var buffer=new ItemStackHandler(27);
            for(int i=0;i<27;i++)buffer.setStackInSlot(i,items.getStackInSlot(i).copy());
            List<ItemStack> kept=new ArrayList<>();
            for(var a:drops)if(moduleCount(TRASH)>0&&JUNK.contains(a.getItem()))cost+=a.getCount();
                else if(!a.isEmpty()){
                    if(!ItemHandlerHelper.insertItemStacked(buffer,a.copy(),false).isEmpty())return false;
                    kept.add(a.copy());
                }
            if(energyStored<cost)return false;
            inMineTransaction=true;
            try{
                if(!isExo()&&!s.setBlock(p,Blocks.AIR.defaultBlockState(),3))return false;
                consumeEnergyInternal(cost);washTank.drain(washTank.getFluidAmount()-water,FluidAction.EXECUTE);
                if(pump)pumpTank.fill(fluid,FluidAction.EXECUTE);
                for(var a:kept)insertIntoBuffer(a,false);
            }finally{inMineTransaction=false;}
            if(!isExo()&&moduleCount(FLUID_GUARD)>0)for(var d:Direction.values()){
                var q=p.relative(d);var state=s.getBlockState(q);
                if(state.is(Blocks.WATER)||state.is(Blocks.LAVA))s.setBlockAndUpdate(q,Blocks.STONE.defaultBlockState());
            }
            minedCount++;return true;
        }
        public void serverTick(ServerLevel s){
            if(s.getGameTime()%10==0)eject(s);
            boolean active=running&&!done&&isEffectivePowerOn();
            if(getBlockState().getValue(LIT)!=active)s.setBlock(worldPosition,getBlockState().setValue(LIT,active),3);
            if(!active){tickets(s,null);return;}
            int speed=moduleCount(SPEED);boolean eco=moduleCount(ECONOMY)>0;
            double rate=Math.pow(1.4,speed)/20,eu=Math.pow(1.6,speed)*(eco?.75:1);
            setChanged();
            if(isExo()){
                tickets(s,worldPosition);long cost=Math.round(200000*eu*(moduleCount(STABILIZER)>0?1.5:1));
                workProgress=Math.min(2,workProgress+rate);
                if(workProgress>=1&&energyStored>=cost&&mine(s,worldPosition,haul(s).defaultBlockState(),cost))workProgress--;return;
            }
            var stack=items.getStackInSlot(45);var head=ItemDrillHeadSC.kindOf(stack);
            if(head==null){tickets(s,null);return;}
            if(moduleCount(REPAIR)>0&&stack.isDamaged()){
                int n=(int)Math.min(Math.min(20,stack.getDamageValue()),energyStored/25);
                consumeEnergyInternal(25L*n);stack.setDamageValue(stack.getDamageValue()-n);tickets(s,worldPosition);return;
            }
            var area=ItemAreaCardSC.getArea(items.getStackInSlot(47),s.dimension());
            int x=area==null?worldPosition.getX()-sizeX/2:area.minX(),z=area==null?worldPosition.getZ()-sizeZ/2:area.minZ();
            int dx=area==null?sizeX:area.maxX()-x+1,dz=area==null?sizeZ:area.maxZ()-z+1;
            int min=Math.max(s.getMinBuildHeight(),Math.max(bottomY,area==null?Integer.MIN_VALUE:area.minY()));
            if(layerY==Integer.MIN_VALUE)layerY=Math.min(s.getMaxBuildHeight()-1,area==null?worldPosition.getY()-1:area.maxY());
            double tierSpeed=switch(baseTier){case LV->1;case MV->2;case HV->4;default->8;};
            workProgress=Math.min(64,workProgress+rate*head.blocksPerSecond()*tierSpeed*(moduleCount(DOUBLE)>0?2:1)*(eco?.8:1));
            long cost=Math.max(8,Math.round(32*eu));
            for(int limit=0;limit<256&&layerY>=min;limit++){
                var p=new BlockPos(x+cursor%dx,layerY,z+cursor/dx);tickets(s,p);
                if(!s.hasChunkAt(p)||workProgress<1)return;
                var b=s.getBlockState(p);float h=b.getDestroySpeed(s,p);
                boolean dig=b.getBlock() instanceof LiquidBlock?moduleCount(PUMP)>0&&b.getFluidState().isSource():h>=0&&h<=head.maxHardness();
                if(!b.isAir()&&!p.equals(worldPosition)&&dig){
                    if(energyStored<cost||!mine(s,p,b,cost))return;
                    workProgress--;
                    if(!head.isUnbreakable()){stack.setDamageValue(stack.getDamageValue()+1);if(stack.getDamageValue()>=head.durability())stack.shrink(1);}
                }
                if(++cursor>=(long)dx*dz){cursor=0;layerY--;}
                if(stack.isEmpty())break;
            }
            if(layerY<min){done=true;tickets(s,null);markDirtyAndSync();}
        }
        private void writeState(CompoundTag t){
            t.putInt("Bottom",bottomY);t.putInt("Layer",layerY);t.putInt("Cursor",cursor);
            t.putLong("Mined",minedCount);t.putDouble("Progress",workProgress);t.putBoolean("Running",running);t.putBoolean("Done",done);
            if(owner!=null)t.putUUID("Owner",owner);
        }
        private void readState(CompoundTag t){
            bottomY=t.contains("Bottom")?t.getInt("Bottom"):Integer.MIN_VALUE;layerY=t.contains("Layer")?t.getInt("Layer"):Integer.MIN_VALUE;
            cursor=t.getInt("Cursor");minedCount=t.getLong("Mined");workProgress=t.getDouble("Progress");
            running=!t.contains("Running")||t.getBoolean("Running");done=t.getBoolean("Done");owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;
        }
        protected void saveAdditional(CompoundTag t,HolderLookup.Provider r){
            super.saveAdditional(t,r);writeState(t);t.put("Items",items.serializeNBT(r));
            t.put("Pump",pumpTank.writeToNBT(r,new CompoundTag()));t.put("Wash",washTank.writeToNBT(r,new CompoundTag()));
        }
        protected void loadAdditional(CompoundTag t,HolderLookup.Provider r){
            loading=true;try{if(t.contains("Items"))items.deserializeNBT(r,t.getCompound("Items"));resize();
                super.loadAdditional(t,r);readState(t);pumpTank.readFromNBT(r,t.getCompound("Pump"));washTank.readFromNBT(r,t.getCompound("Wash"));
            }finally{loading=false;}
        }
        protected FluidStack exportSavedTank1(){return pumpTank.getFluid().copy();}
        protected FluidStack exportSavedTank2(){return washTank.getFluid().copy();}
        protected void importSavedTanks(FluidStack a,FluidStack b){pumpTank.setFluid(a);washTank.setFluid(b);}
        protected void writeSavedExtra(CompoundTag t){writeState(t);}
        protected void readSavedExtra(CompoundTag t){readState(t);}
    }
}
