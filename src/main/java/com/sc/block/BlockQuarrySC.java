package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.init.SCContent1;
import com.sc.item.ItemUpgradeSC;
import com.sc.item.QuarryItemsSC.*;
import com.sc.machine.*;
import com.sc.recipe.DynamicCrusherCompatSC;
import com.sc.recipe.MachineRecipe;
import com.sc.worldgen.OreEntry;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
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

public class BlockQuarrySC extends Block implements EntityBlock {
    public static final TicketController QUARRY_TICKETS = new TicketController(
            SiliconAgeMod.id("quarry_loader"),
            (level, helper) -> helper.getBlockTickets().forEach((pos, chunks) -> {
                if (!(level.getBlockState(pos).getBlock() instanceof BlockQuarrySC)) {
                    helper.removeAllTickets(pos);
                }
            })
    );

    private static volatile @Nullable List<Block> cachedDeepScanOres;

    public static void invalidateDeepOreCache() {
        cachedDeepScanOres = null;
    }

    private static List<Block> getDeepScanOres() {
        List<Block> cached = cachedDeepScanOres;
        if (cached != null) return cached;
        List<Block> list = new ArrayList<>();
        for (var b : BuiltInRegistries.BLOCK) {
            if (b.defaultBlockState().is(QuarryBlockEntity.ORES) && b.asItem() != Items.AIR) {
                list.add(b);
            }
        }
        List<Block> frozen = List.copyOf(list);
        cachedDeepScanOres = frozen;
        return frozen;
    }
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final Tier tier;
    private final Supplier<BlockEntityType<QuarryBlockEntity>> type;
    private final BiConsumer<ServerPlayer, QuarryBlockEntity> opener;

    public BlockQuarrySC(BlockBehaviour.Properties props, Tier quarryTier,
            Supplier<BlockEntityType<QuarryBlockEntity>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, QuarryBlockEntity> menuOpener) {
        super(props);
        tier = quarryTier;
        type = beTypeSupplier;
        opener = menuOpener;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    public Tier getQuarryTier() { return tier; }
    public boolean isExo() { return tier == Tier.XV; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) {
        return new QuarryBlockEntity(type.get(), p, s);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide || t != type.get() ? null
                : (w, p, b, e) -> ((QuarryBlockEntity) e).serverTick((ServerLevel) w);
    }

    @Override
    public void setPlacedBy(Level l, BlockPos p, BlockState s, @Nullable LivingEntity who, ItemStack stack) {
        super.setPlacedBy(l, p, s, who, stack);
        if (!l.isClientSide && l.getBlockEntity(p) instanceof QuarryBlockEntity q) {
            q.applyPlacedFromItem(stack);
            if (who != null) {
                q.owner = who.getUUID();
                if (who instanceof Player pl) {
                    q.ownerName = pl.getGameProfile().getName();
                }
            }
            q.markDirtyAndSync();
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (opener == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof QuarryBlockEntity q) {
            if (!q.hasAccess(sp)) {
                return InteractionResult.FAIL;
            }
            opener.accept(sp, q);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && l instanceof ServerLevel sl && l.getBlockEntity(p) instanceof QuarryBlockEntity q) {
            q.tickets(sl, null);
            for (int i = 0; i < 56; i++) {
                popResource(l, p, q.items.extractItem(i, Integer.MAX_VALUE, false));
            }
            popResource(l, p, q.batteryInventory.extractItem(0, Integer.MAX_VALUE, false));
        }
        super.onRemove(s, l, p, next, moving);
    }

    public static class QuarryBlockEntity extends BlockEntityEnergyBase {
        public static final int SLOT_HEAD = 45, SLOT_SCANNER = 46, SLOT_CARD = 47, SLOT_LENS = 48;
        public static final int PUMP_TANK_COUNT = 4;
        public static final int FILTER_SLOTS = 9;
        public static final int MAX_TRUSTED = 16;
        public static final int SHOW_ALWAYS = 0, SHOW_WRENCH = 1, SHOW_MENU = 2, SHOW_NEVER = 3;
        public static final int V_DASH = 1, V_PLANE = 2;
        public static final int[] PALETTE = {
                0xFFB020, 0x9CF03A, 0x40D8FF, 0xFF4040,
                0xB070FF, 0xFFFFFF, 0xFF70C0, 0xFF8A20
        };

        private static final TagKey<Block> ORES = BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "ores"));
        private static final Set<Item> JUNK = Set.of(
                Items.STONE, Items.COBBLESTONE, Items.DEEPSLATE,
                Items.COBBLED_DEEPSLATE, Items.DIRT, Items.GRAVEL, Items.SAND, Items.NETHERRACK,
                Items.TUFF, Items.ANDESITE, Items.DIORITE, Items.GRANITE
        );

        private final Set<ChunkPos> forced = new HashSet<>();
        private @Nullable UUID owner;
        private String ownerName = "";
        private final List<String> trusted = new ArrayList<>();

        private int maxAreaSize, customSizeX, customSizeZ;
        private int offX, offZ;
        private int shape; // 0 = square, 1 = circle
        private int replaceMode; // 0 = air, 1 = cobble, 2 = dirt, 3 = glass
        private int showMode = SHOW_ALWAYS;
        private int vflags = V_DASH | V_PLANE;
        private int brightness = 3; // 1..4 (25..100%)
        private int colorFrame = PALETTE[0];
        private int colorPlane = PALETTE[2];
        private int bottomY = Integer.MIN_VALUE;
        private int layerY = Integer.MIN_VALUE;
        private long cursor;
        private boolean running = true, done, loading;
        private int powerMode = 1; // 0 = eco, 1 = std, 2 = turbo
        private int storedXp;
        private int filterMode; // 0 = off, 1 = whitelist, 2 = blacklist
        private int outSide; // 0 = auto, 1..6 = Direction ordinal + 1
        private int disabledModulesMask;
        private int activeFortuneCap = 5;
        private long minedCount;
        private long lastEuPerTick;
        private long tickEuAccum;
        private double workProgress;
        private int lastScannedOres;
        private long mapBitsLo, mapBitsHi;
        private int water;
        private final Map<ResourceLocation, Integer> oreCounts = new LinkedHashMap<>();

        public record ExoOreChance(Block block, long weight, int lensCount, int multiplier) {}

        private final FluidTank[] pumpTanks = new FluidTank[PUMP_TANK_COUNT];
        private final FluidTank washTank = new FluidTank(32000, f -> f.getFluid() == Fluids.WATER) {
            @Override protected void onContentsChanged() { setChanged(); }
        };

        private final ItemStackHandler batteryInventory = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int slot) { return 1; }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getItem() instanceof IEnergyItemSC;
            }
            @Override protected void onContentsChanged(int slot) {
                if (!loading) setChanged();
            }
        };

        private final ItemStackHandler filterGhost = new ItemStackHandler(FILTER_SLOTS) {
            @Override public int getSlotLimit(int slot) { return 1; }
            @Override protected void onContentsChanged(int slot) {
                if (!loading) setChanged();
            }
        };

        private final ItemStackHandler items = new ItemStackHandler(56) {
            @Override public int getSlotLimit(int i) { return i < 27 ? 64 : 1; }
            @Override public boolean isItemValid(int i, ItemStack s) {
                if (i < 27) return false;
                if (i < 45) {
                    int rel = i - 27;
                    if (rel >= getUnlockedModuleSlots()) return false;
                    var k = ItemQuarryModuleSC.kindOf(s);
                    return k != null ? k.allowedIn(isExo(), baseTier) && moduleCount(k) < k.maxCount()
                            : ItemUpgradeSC.typeOf(s) != null;
                }
                return switch (i) {
                    case 45 -> !isExo() && ItemDrillHeadSC.kindOf(s) != null;
                    case 46 -> s.getItem() instanceof ItemOreScannerSC;
                    case 47 -> !isExo() && s.getItem() instanceof ItemAreaCardSC;
                    default -> isExo() && i < 52 + moduleCount(RESONATOR) && s.getItem() instanceof ItemOreLensSC;
                };
            }
            @Override protected void onContentsChanged(int i) {
                if (loading) return;
                if (i >= 27 && i < 45) {
                    resize();
                    onUpgradesChanged();
                }
                if (i >= 27) {
                    cachedExoChances = null;
                }
                if (i == 47) {
                    layerY = Integer.MIN_VALUE;
                    cursor = 0;
                    done = false;
                }
                setChanged();
            }
        };

        private boolean inMineTransaction;
        private final IItemHandler automationItems = new IItemHandler() {
            @Override public int getSlots() { return 27; }
            @Override public ItemStack getStackInSlot(int i) { return i >= 0 && i < 27 ? items.getStackInSlot(i) : ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int i, ItemStack s, boolean sim) { return s; }
            @Override public ItemStack extractItem(int i, int n, boolean sim) {
                return n > 0 && !inMineTransaction && i >= 0 && i < 27 ? items.extractItem(i, n, sim) : ItemStack.EMPTY;
            }
            @Override public int getSlotLimit(int i) { return 64; }
            @Override public boolean isItemValid(int i, ItemStack s) { return false; }
        };

        private static Tier resolveTier(BlockState s) {
            return ((BlockQuarrySC) s.getBlock()).getQuarryTier();
        }

        public QuarryBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state, resolveTier(state), 4);
            for (int i = 0; i < PUMP_TANK_COUNT; i++) {
                pumpTanks[i] = new FluidTank(32000) {
                    @Override protected void onContentsChanged() { setChanged(); }
                };
            }
            if (isExo()) {
                colorFrame = PALETTE[4];
                colorPlane = PALETTE[6];
            }
            resize();
        }

        public boolean isExo() { return baseTier == Tier.XV; }
        @Override public boolean isEnergySink(@Nullable Direction d) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction d) { return false; }
        public ItemStackHandler getItemInventory() { return items; }
        public ItemStackHandler getBatteryInventory() { return batteryInventory; }
        public ItemStackHandler getFilterGhost() { return filterGhost; }
        public IItemHandler getAutomationItemHandler() { return automationItems; }
        public FluidTank getPumpTank() { return pumpTanks[0]; }
        public FluidTank getPumpTank(int idx) { return pumpTanks[Math.clamp(idx, 0, PUMP_TANK_COUNT - 1)]; }
        public FluidTank getWashTank() { return washTank; }
        public int getUnlockedPumpTanks() {
            if (isExo()) return 0;
            return switch (baseTier) {
                case LV -> 1;
                case MV -> 2;
                case HV -> 3;
                default -> 4;
            };
        }
        public int getUnlockedModuleSlots() {
            if (isExo()) return 18;
            return switch (baseTier) {
                case LV -> 6;
                case MV -> 10;
                case HV -> 14;
                default -> 18;
            };
        }
        public int getUnlockedLensSlots() {
            return isExo() ? Math.min(8, 4 + moduleCount(RESONATOR)) : 0;
        }

        public boolean isRunning() { return running; }
        public boolean isDone() { return done; }
        public int getLayerY() { return layerY; }
        public int getDisplayLayerY() {
            if (layerY != Integer.MIN_VALUE) return layerY;
            if (level == null) return worldPosition.getY() - 1;
            int minY = Math.max(level.getMinBuildHeight(), getBottomY());
            return Math.max(minY, worldPosition.getY() - 1);
        }
        public long getMinedCount() { return minedCount; }
        public long getLastEuPerTick() { return lastEuPerTick; }
        public int getWorkProgressPct() { return (int) Math.clamp(Math.round(workProgress * 100.0), 0, 100); }
        public int getBottomY() { return bottomY == Integer.MIN_VALUE && level != null ? level.getMinBuildHeight() : bottomY; }
        public void setBottomY(int y) {
            int lo = level != null ? level.getMinBuildHeight() : -64;
            int hi = worldPosition.getY() - 1;
            bottomY = Math.clamp(y, lo, Math.max(lo, hi));
            done = false;
            markDirtyAndSync();
        }
        public void setRunning(boolean b) {
            running = b;
            if (!b && level instanceof ServerLevel s) tickets(s, null);
            markDirtyAndSync();
        }
        public void resetQuarry() {
            layerY = Integer.MIN_VALUE;
            cursor = 0;
            done = false;
            workProgress = 0;
            markDirtyAndSync();
        }

        public int getMaxAreaSize() { return maxAreaSize; }
        public int getEffectiveSizeX() {
            return customSizeX > 0 ? Math.clamp(customSizeX, 4, maxAreaSize) : maxAreaSize;
        }
        public int getEffectiveSizeZ() {
            return customSizeZ > 0 ? Math.clamp(customSizeZ, 4, maxAreaSize) : maxAreaSize;
        }
        public void adjustSizeX(int delta) {
            customSizeX = Math.clamp(getEffectiveSizeX() + delta, 4, maxAreaSize);
            resetQuarry();
        }
        public void adjustSizeZ(int delta) {
            customSizeZ = Math.clamp(getEffectiveSizeZ() + delta, 4, maxAreaSize);
            resetQuarry();
        }
        public int getOffX() { return offX; }
        public int getOffZ() { return offZ; }
        public void adjustOffset(int dx, int dz) {
            offX = Math.clamp(offX + dx, -64, 64);
            offZ = Math.clamp(offZ + dz, -64, 64);
            resetQuarry();
        }
        public void resetOffset() {
            offX = 0;
            offZ = 0;
            resetQuarry();
        }
        public int getShape() { return shape; }
        public void cycleShape() {
            shape = (shape + 1) % 2;
            resetQuarry();
        }
        public int getReplaceMode() { return replaceMode; }
        public void cycleReplaceMode() {
            replaceMode = (replaceMode + 1) % 4;
            markDirtyAndSync();
        }
        public boolean isShowZone() { return showMode != SHOW_NEVER; }
        public void setShowZone(boolean v) {
            showMode = v ? SHOW_ALWAYS : SHOW_NEVER;
            markDirtyAndSync();
        }
        public int getShowMode() { return showMode; }
        public void cycleShowMode() {
            showMode = (showMode + 1) % 4;
            markDirtyAndSync();
        }
        public int getVflags() { return vflags; }
        public void toggleVflag(int bit) {
            vflags ^= (bit & (V_DASH | V_PLANE));
            markDirtyAndSync();
        }
        public int getBrightness() { return brightness; }
        public void cycleBrightness() {
            brightness = (brightness % 4) + 1;
            markDirtyAndSync();
        }
        public int getColorFrame() { return colorFrame; }
        public void cycleColorFrame() {
            colorFrame = nextPaletteColor(colorFrame);
            markDirtyAndSync();
        }
        public int getColorPlane() { return colorPlane; }
        public void cycleColorPlane() {
            colorPlane = nextPaletteColor(colorPlane);
            markDirtyAndSync();
        }
        private static int nextPaletteColor(int current) {
            for (int i = 0; i < PALETTE.length; i++) {
                if (PALETTE[i] == current) return PALETTE[(i + 1) % PALETTE.length];
            }
            return PALETTE[0];
        }
        public boolean usesAreaCard(@Nullable Level lvl) {
            return lvl != null && ItemAreaCardSC.getArea(items.getStackInSlot(SLOT_CARD), lvl.dimension()) != null;
        }
        public int getPowerMode() { return powerMode; }
        public void cyclePowerMode() {
            powerMode = (powerMode + 1) % 3;
            markDirtyAndSync();
        }
        public int getStoredXp() { return storedXp; }
        public boolean takeXp(ServerPlayer player) {
            if (storedXp <= 0) return false;
            player.giveExperiencePoints(storedXp);
            storedXp = 0;
            markDirtyAndSync();
            return true;
        }
        public int getFilterMode() { return filterMode; }
        public void cycleFilterMode() {
            filterMode = (filterMode + 1) % 3;
            markDirtyAndSync();
        }
        public void setFilterGhostSlot(int slot, ItemStack sample) {
            if (slot < 0 || slot >= FILTER_SLOTS) return;
            filterGhost.setStackInSlot(slot, sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1));
            markDirtyAndSync();
        }
        public int getOutSide() { return outSide; }
        public void cycleOutSide() {
            outSide = (outSide + 1) % 7;
            markDirtyAndSync();
        }
        public int getDisabledModulesMask() { return disabledModulesMask; }
        public void toggleModuleEnabled(int ord) {
            if (ord < 0 || ord >= QuarryModuleKind.values().length) return;
            disabledModulesMask ^= (1 << ord);
            markDirtyAndSync();
        }
        public int getActiveFortuneCap() { return activeFortuneCap; }
        public void adjustFortuneCap(int delta) {
            int max = Math.max(0, moduleCount(FORTUNE));
            activeFortuneCap = Math.clamp(activeFortuneCap + delta, 0, Math.max(5, max));
            markDirtyAndSync();
        }
        public int getInstalledModulesMask() {
            int mask = 0;
            for (var k : QuarryModuleKind.values()) {
                if (moduleCount(k) > 0) mask |= (1 << k.ordinal());
            }
            return mask;
        }
        public boolean isModuleActive(QuarryModuleKind k) {
            return moduleCount(k) > 0 && ((disabledModulesMask & (1 << k.ordinal())) == 0);
        }
        public int getLastScannedOres() { return lastScannedOres; }
        public long getMapBitsLo() { return mapBitsLo; }
        public long getMapBitsHi() { return mapBitsHi; }
        public Map<ResourceLocation, Integer> getOreCounts() { return Collections.unmodifiableMap(oreCounts); }
        public String getOwnerName() { return ownerName; }
        public List<String> getTrusted() { return List.copyOf(trusted); }
        public boolean hasAccess(@Nullable Player player) {
            if (player == null || owner == null || owner.equals(player.getUUID()) || player.hasPermissions(2)) {
                return true;
            }
            String name = player.getGameProfile().getName();
            for (String t : trusted) {
                if (t.equalsIgnoreCase(name)) return true;
            }
            return false;
        }
        public boolean addTrusted(String name) {
            if (name == null) return false;
            String clean = name.trim();
            if (clean.isEmpty() || clean.length() > 32 || trusted.size() >= MAX_TRUSTED) return false;
            for (String t : trusted) {
                if (t.equalsIgnoreCase(clean)) return false;
            }
            trusted.add(clean);
            markDirtyAndSync();
            return true;
        }
        public boolean removeTrusted(String name) {
            if (name == null) return false;
            boolean removed = trusted.removeIf(t -> t.equalsIgnoreCase(name.trim()));
            if (removed) markDirtyAndSync();
            return removed;
        }
        public boolean clearPumpTank(int idx) {
            if (idx < 0 || idx >= getUnlockedPumpTanks()) return false;
            if (pumpTanks[idx].isEmpty()) return false;
            pumpTanks[idx].setFluid(FluidStack.EMPTY);
            markDirtyAndSync();
            return true;
        }
        public boolean clearWashTank() {
            if (washTank.isEmpty()) return false;
            washTank.setFluid(FluidStack.EMPTY);
            markDirtyAndSync();
            return true;
        }

        public int moduleCount(QuarryModuleKind k) {
            int n = 0;
            if (items != null && k.allowedIn(isExo(), baseTier)) {
                for (int i = 27; i < 45; i++) {
                    if (ItemQuarryModuleSC.kindOf(items.getStackInSlot(i)) == k) {
                        n += items.getStackInSlot(i).getCount();
                    }
                }
            }
            return Math.min(n, k.maxCount());
        }

        @Override
        public int upgradeCount(UpgradeType t) {
            int n = super.upgradeCount(t);
            if (items != null) {
                for (int i = 27; i < 45; i++) {
                    if (ItemUpgradeSC.typeOf(items.getStackInSlot(i)) == t) {
                        n += items.getStackInSlot(i).getCount();
                    }
                }
            }
            return t.effectiveCount(n);
        }

        @Override
        public long getMaxEnergyStored() {
            return (isExo() ? 20_000_000L : super.getMaxEnergyStored())
                    + (long) upgradeCount(UpgradeType.ENERGY_STORAGE) * 100_000L;
        }

        private void resize() {
            int nextMax = switch (baseTier) {
                case LV -> 8;
                case MV -> 16;
                case HV -> 32;
                default -> 64;
            } + 8 * moduleCount(RADIUS);
            if (nextMax < maxAreaSize) {
                cursor = 0L;
            }
            maxAreaSize = nextMax;
            int cap = 32000 * (1 + moduleCount(TANK));
            for (FluidTank t : pumpTanks) {
                if (t != null) t.setCapacity(cap);
            }
        }

        /** Returns [minX, minZ, dx, dz, minY, maxY] in world coordinates. */
        public int[] computeEffectiveBounds(@Nullable Level lvl) {
            var area = lvl != null ? ItemAreaCardSC.getArea(items.getStackInSlot(SLOT_CARD), lvl.dimension()) : null;
            int sx = getEffectiveSizeX();
            int sz = getEffectiveSizeZ();
            int minX;
            int minZ;
            int dx;
            int dz;
            if (area == null) {
                minX = worldPosition.getX() - sx / 2 + offX;
                minZ = worldPosition.getZ() - sz / 2 + offZ;
                dx = sx;
                dz = sz;
            } else {
                int limit = Math.max(1, maxAreaSize);
                int maxRange = Math.max(64, limit * 2);
                minX = Math.clamp(area.minX(), worldPosition.getX() - maxRange, worldPosition.getX() + maxRange);
                minZ = Math.clamp(area.minZ(), worldPosition.getZ() - maxRange, worldPosition.getZ() + maxRange);
                dx = (int) Math.clamp((long) area.maxX() - minX + 1L, 1L, (long) limit);
                dz = (int) Math.clamp((long) area.maxZ() - minZ + 1L, 1L, (long) limit);
            }
            int worldMin = lvl != null ? lvl.getMinBuildHeight() : -64;
            int worldMax = lvl != null ? lvl.getMaxBuildHeight() - 1 : 319;
            int minY = Math.max(worldMin, Math.max(bottomY, area == null ? Integer.MIN_VALUE : area.minY()));
            int maxY = Math.min(worldMax, area == null ? worldPosition.getY() - 1 : area.maxY());
            return new int[]{minX, minZ, dx, dz, minY, Math.max(minY, maxY)};
        }

        public void scanCurrentLayer(ServerLevel s) {
            if (isExo()) {
                lastScannedOres = 0;
                mapBitsLo = 0L;
                mapBitsHi = 0L;
                return;
            }
            int[] b = computeEffectiveBounds(s);
            int minX = b[0], minZ = b[1], dx = b[2], dz = b[3];
            int y = getDisplayLayerY();
            long lo = 0L, hi = 0L;
            int ores = 0;
            for (int cell = 0; cell < 64; cell++) {
                int gx = cell % 8;
                int gz = cell / 8;
                int wx = minX + (int) ((gx + 0.5) * dx / 8.0);
                int wz = minZ + (int) ((gz + 0.5) * dz / 8.0);
                BlockPos p = new BlockPos(wx, y, wz);
                int code = 0;
                if (s.hasChunkAt(p)) {
                    BlockState st = s.getBlockState(p);
                    if (st.isAir()) {
                        code = 0;
                    } else if (st.getBlock() instanceof LiquidBlock) {
                        code = 3;
                    } else if (st.is(ORES)) {
                        code = 2;
                        ores++;
                    } else {
                        code = 1;
                    }
                }
                if (cell < 32) {
                    lo |= ((long) code << (cell * 2));
                } else {
                    hi |= ((long) code << ((cell - 32) * 2));
                }
            }
            mapBitsLo = lo;
            mapBitsHi = hi;
            lastScannedOres = ores;
            setChanged();
        }

        private void dischargeBattery() {
            ItemStack stack = batteryInventory.getStackInSlot(0);
            if (stack.isEmpty() || !(stack.getItem() instanceof IEnergyItemSC battery)) return;
            long space = getMaxEnergyStored() - energyStored;
            if (space <= 0) return;
            Tier targetTier = inputTier();
            long got = battery.discharge(stack, Math.min(space, targetTier.getVoltage()), targetTier, false);
            if (got > 0) {
                addEnergyInternal(got);
                setChanged();
            }
        }

        private @Nullable ChunkPos lastTicketTargetChunk;
        private boolean lastTicketActive;
        private @Nullable List<ExoOreChance> cachedExoChances;
        private int cachedExoKey = Integer.MIN_VALUE;

        private void tickets(ServerLevel s, @Nullable BlockPos target) {
            boolean wantActive = target != null && isModuleActive(CHUNK_LOADER) && running && !done && isEffectivePowerOn();
            ChunkPos targetChunk = wantActive ? new ChunkPos(target) : null;
            if (wantActive == lastTicketActive && Objects.equals(targetChunk, lastTicketTargetChunk)) {
                return;
            }
            Set<ChunkPos> wanted = new HashSet<>();
            if (wantActive) {
                wanted.add(new ChunkPos(worldPosition));
                wanted.add(targetChunk);
            }
            forced.removeIf(c -> {
                if (wanted.contains(c)) return false;
                QUARRY_TICKETS.forceChunk(s, worldPosition, c.x, c.z, false, true);
                return true;
            });
            for (var c : wanted) {
                if (!forced.contains(c) && QUARRY_TICKETS.forceChunk(s, worldPosition, c.x, c.z, true, true)) {
                    forced.add(c);
                }
            }
            lastTicketActive = wantActive;
            lastTicketTargetChunk = targetChunk;
        }

        @Override
        public boolean canDismantle(@Nullable Player player) {
            return player == null || hasAccess(player);
        }

        @Override
        public void setRemoved() {
            if (level instanceof ServerLevel s) tickets(s, null);
            lastTicketActive = false;
            lastTicketTargetChunk = null;
            super.setRemoved();
        }

        private void eject(ServerLevel s) {
            Direction[] dirs = outSide >= 1 && outSide <= 6
                    ? new Direction[]{Direction.values()[outSide - 1]}
                    : Direction.values();
            for (var d : dirs) {
                var h = s.getCapability(Capabilities.ItemHandler.BLOCK, worldPosition.relative(d), d.getOpposite());
                if (h == null) continue;
                for (int i = 0; i < 27; i++) {
                    var a = items.getStackInSlot(i);
                    if (a.isEmpty()) continue;
                    var r = ItemHandlerHelper.insertItemStacked(h, a.copy(), false);
                    items.extractItem(i, a.getCount() - r.getCount(), false);
                }
            }
        }

        private ItemStack virtualPickWithFortune(ServerLevel s, int n) {
            var pick = new ItemStack(Items.NETHERITE_PICKAXE);
            if (n > 0) {
                pick.enchant(s.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(Enchantments.FORTUNE), n);
            }
            return pick;
        }

        /**
         * Builds the deterministic Exo Rig ore probability table using the exact same
         * weights, deep-scan rules, and lens/stabilizer multipliers as server-side haul().
         */
        public List<ExoOreChance> computeExoChances() {
            boolean deep = isModuleActive(DEEP_SCAN);
            boolean stab = isModuleActive(STABILIZER);
            int unlocked = getUnlockedLensSlots();
            int key = (deep ? 1 : 0) | (stab ? 2 : 0) | (unlocked << 2) | (disabledModulesMask << 6);
            if (cachedExoChances != null && cachedExoKey == key && cachedDeepScanOres != null) {
                return cachedExoChances;
            }
            List<ExoOreChance> built = computeExoChances(deep, stab, unlocked);
            cachedExoChances = built;
            cachedExoKey = key;
            return built;
        }

        public List<ExoOreChance> computeExoChances(boolean deep, boolean stab, int unlockedLenses) {
            Map<Block, Long> pool = new LinkedHashMap<>();
            for (var o : OreEntry.values()) pool.put(SCContent1.stoneOre(o).get(), 1L);
            for (var b : List.of(
                    SCContent1.LIMESTONE.get(), Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE,
                    Blocks.GOLD_ORE, Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE)) {
                pool.put(b, 1L);
            }
            if (deep) {
                for (var b : getDeepScanOres()) {
                    pool.putIfAbsent(b, 1L);
                }
            }
            Map<Block, Integer> lensCounts = new HashMap<>();
            int factor = stab ? 7 : 5;
            int endSlot = Math.min(56, 48 + Math.clamp(unlockedLenses, 0, 8));
            for (int i = 48; i < endSlot; i++) {
                var lens = items.getStackInSlot(i);
                if (lens.isEmpty()) continue;
                var b = ItemOreLensSC.targetBlockOf(lens);
                if (b != null && (deep || !ItemOreLensSC.isForeignModOre(lens)) && pool.containsKey(b)) {
                    pool.computeIfPresent(b, (k, v) -> v * factor);
                    lensCounts.merge(b, 1, Integer::sum);
                }
            }
            List<ExoOreChance> list = new ArrayList<>(pool.size());
            for (var e : pool.entrySet()) {
                int lc = lensCounts.getOrDefault(e.getKey(), 0);
                int mult = 1;
                for (int k = 0; k < lc; k++) mult *= factor;
                list.add(new ExoOreChance(e.getKey(), e.getValue(), lc, mult));
            }
            list.sort((a, b) -> {
                int cmp = Long.compare(b.weight(), a.weight());
                if (cmp != 0) return cmp;
                return Integer.compare(b.lensCount(), a.lensCount());
            });
            return list;
        }

        private Block haul(ServerLevel s) {
            List<ExoOreChance> table = computeExoChances();
            long total = 0L;
            for (var e : table) total += e.weight();
            long r = (long) (s.random.nextDouble() * Math.max(1L, total));
            for (var e : table) {
                if ((r -= e.weight()) < 0) return e.block();
            }
            return Blocks.IRON_ORE;
        }

        private boolean passesItemFilter(ItemStack stack) {
            if (filterMode == 0) return true;
            boolean hasAny = false;
            boolean matched = false;
            for (int i = 0; i < FILTER_SLOTS; i++) {
                ItemStack g = filterGhost.getStackInSlot(i);
                if (g.isEmpty()) continue;
                hasAny = true;
                if (ItemStack.isSameItem(g, stack)) {
                    matched = true;
                    break;
                }
            }
            if (!hasAny) return true;
            return filterMode == 1 ? matched : !matched;
        }

        private int selectPumpTankFor(FluidStack fluid) {
            int unlocked = getUnlockedPumpTanks();
            for (int i = 0; i < unlocked; i++) {
                if (!pumpTanks[i].isEmpty()
                        && pumpTanks[i].getFluid().getFluid() == fluid.getFluid()
                        && pumpTanks[i].fill(fluid, FluidAction.SIMULATE) == fluid.getAmount()) {
                    return i;
                }
            }
            for (int i = 0; i < unlocked; i++) {
                if (pumpTanks[i].isEmpty()
                        && pumpTanks[i].fill(fluid, FluidAction.SIMULATE) == fluid.getAmount()) {
                    return i;
                }
            }
            return -1;
        }

        private List<ItemStack> process(ServerLevel s, List<ItemStack> drops, QuarryModuleKind k) {
            if (!isModuleActive(k)) return drops;
            List<ItemStack> out = new ArrayList<>();
            for (var a : drops) {
                if (k == CRUSH) {
                    var in = new SingleRecipeInput(a);
                    var rec = DynamicCrusherCompatSC.findRecipe(s, a);
                    if (rec != null) {
                        var b = rec.value().assemble(in, s.registryAccess());
                        if (!b.isEmpty()) {
                            out.add(b.copyWithCount(b.getCount() * a.getCount()));
                            continue;
                        }
                    }
                } else if (k != WASH || water >= 1000) {
                    var in = new MachineRecipe.MachineInput(
                            k == WASH ? MachineType.ORE_WASHER : MachineType.CENTRIFUGE,
                            List.of(a),
                            k == WASH ? new FluidStack(Fluids.WATER, 1000) : FluidStack.EMPTY,
                            FluidStack.EMPTY
                    );
                    var rec = s.getRecipeManager().getRecipeFor(MachineRecipe.TYPE_INSTANCE, in, s);
                    if (rec.isPresent() && rec.get().value().itemInputs().size() == 1) {
                        var m = rec.get().value();
                        int n = m.itemInputs().getFirst().count(), count = a.getCount();
                        while (count >= n && (k != WASH || water >= 1000)) {
                            count -= n;
                            if (k == WASH) water -= 1000;
                            out.addAll(m.itemOutputs());
                            for (var bp : m.byproducts()) {
                                if (s.random.nextFloat() < bp.chance()) out.add(bp.stack().copy());
                            }
                        }
                        if (count > 0) out.add(a.copyWithCount(count));
                        continue;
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

        private BlockState replacementState() {
            return switch (replaceMode) {
                case 1 -> Blocks.COBBLESTONE.defaultBlockState();
                case 2 -> Blocks.DIRT.defaultBlockState();
                case 3 -> Blocks.GLASS.defaultBlockState();
                default -> Blocks.AIR.defaultBlockState();
            };
        }

        private boolean mine(ServerLevel s, BlockPos p, BlockState b, long cost) {
            if (!isExo()) {
                if (com.sc.substrate.EmbassyWorldGenSC.isInsideEmbassyCampus(s, p)
                        || com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.isProtected(s, p)
                        || BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBlockChangeBlocked(s, p, null)) {
                    return false;
                }
            }
            var f = b.getFluidState();
            boolean pump = !isExo() && b.getBlock() instanceof LiquidBlock;
            var fluid = pump ? new FluidStack(f.getType(), 1000) : FluidStack.EMPTY;
            int targetTank = pump ? selectPumpTankFor(fluid) : -1;
            if (pump && targetTank < 0) return false;

            int fort = isModuleActive(FORTUNE) ? Math.min(moduleCount(FORTUNE), activeFortuneCap) : 0;
            List<ItemStack> drops = pump ? List.of()
                    : (isModuleActive(SILK) || (isExo() && !isModuleActive(PICK)))
                    ? List.of(new ItemStack(b.getBlock()))
                    : Block.getDrops(b, s, p, isExo() ? null : s.getBlockEntity(p), null,
                    virtualPickWithFortune(s, fort));
            water = washTank.getFluidAmount();
            for (var k : List.of(CRUSH, WASH, CENTRIFUGE)) {
                drops = process(s, drops, k);
            }
            var buffer = new ItemStackHandler(27);
            for (int i = 0; i < 27; i++) buffer.setStackInSlot(i, items.getStackInSlot(i).copy());
            List<ItemStack> kept = new ArrayList<>();
            boolean trashOn = isModuleActive(TRASH);
            for (var a : drops) {
                if (a.isEmpty()) continue;
                if ((trashOn && JUNK.contains(a.getItem())) || !passesItemFilter(a)) {
                    cost += a.getCount();
                } else {
                    if (!ItemHandlerHelper.insertItemStacked(buffer, a.copy(), false).isEmpty()) return false;
                    kept.add(a.copy());
                }
            }
            if (replaceMode != 0 && !isExo()) cost += 8;
            if (energyStored < cost) return false;
            inMineTransaction = true;
            try {
                if (!isExo() && !s.setBlock(p, replacementState(), 3)) return false;
                consumeEnergyInternal(cost);
                tickEuAccum += cost;
                washTank.drain(washTank.getFluidAmount() - water, FluidAction.EXECUTE);
                if (pump && targetTank >= 0) pumpTanks[targetTank].fill(fluid, FluidAction.EXECUTE);
                for (var a : kept) insertIntoBuffer(a, false);
                if (isExo() || b.is(ORES)) {
                    storedXp = Math.min(100_000, storedXp + 1 + s.random.nextInt(3));
                    ResourceLocation bid = BuiltInRegistries.BLOCK.getKey(b.getBlock());
                    if (bid != null) {
                        oreCounts.merge(bid, 1, Integer::sum);
                    }
                }
            } finally {
                inMineTransaction = false;
            }
            if (!isExo() && isModuleActive(FLUID_GUARD)) {
                for (var d : Direction.values()) {
                    var q = p.relative(d);
                    var state = s.getBlockState(q);
                    if (state.is(Blocks.WATER) || state.is(Blocks.LAVA)) {
                        s.setBlockAndUpdate(q, Blocks.STONE.defaultBlockState());
                    }
                }
            }
            minedCount++;
            return true;
        }

        public void serverTick(ServerLevel s) {
            dischargeBattery();
            if (s.getGameTime() % 10 == 0) eject(s);
            tickEuAccum = 0;
            boolean active = running && !done && isEffectivePowerOn();
            if (getBlockState().getValue(LIT) != active) {
                s.setBlock(worldPosition, getBlockState().setValue(LIT, active), 3);
            }
            if (!active) {
                lastEuPerTick = 0;
                tickets(s, null);
                return;
            }
            int speed = isModuleActive(SPEED) ? moduleCount(SPEED) : 0;
            boolean eco = isModuleActive(ECONOMY);
            double pmRate = switch (powerMode) { case 0 -> 0.55; case 2 -> 1.75; default -> 1.0; };
            double pmEu = switch (powerMode) { case 0 -> 0.70; case 2 -> 2.15; default -> 1.0; };
            double rate = Math.pow(1.4, speed) / 20.0 * pmRate;
            double eu = Math.pow(1.6, speed) * (eco ? 0.75 : 1.0) * pmEu;
            if (s.getGameTime() % 20L == 0L) setChanged();
            if (isExo()) {
                tickets(s, worldPosition);
                long cost = Math.round(200000 * eu * (isModuleActive(STABILIZER) ? 1.5 : 1.0));
                workProgress = Math.min(2.0, workProgress + rate);
                if (workProgress >= 1.0 && energyStored >= cost
                        && mine(s, worldPosition, haul(s).defaultBlockState(), cost)) {
                    workProgress -= 1.0;
                    setChanged();
                }
                lastEuPerTick = tickEuAccum > 0 ? tickEuAccum : Math.round(cost * rate);
                return;
            }
            var stack = items.getStackInSlot(SLOT_HEAD);
            var head = ItemDrillHeadSC.kindOf(stack);
            if (head == null) {
                lastEuPerTick = 0;
                tickets(s, null);
                return;
            }
            if (isModuleActive(REPAIR) && stack.isDamaged()) {
                int n = (int) Math.min(Math.min(20, stack.getDamageValue()), energyStored / 25);
                consumeEnergyInternal(25L * n);
                lastEuPerTick = 25L * n;
                stack.setDamageValue(stack.getDamageValue() - n);
                tickets(s, worldPosition);
                return;
            }
            int[] bounds = computeEffectiveBounds(s);
            int x = bounds[0], z = bounds[1], dx = bounds[2], dz = bounds[3], min = bounds[4], maxY = bounds[5];
            if (layerY == Integer.MIN_VALUE) layerY = maxY;
            if (s.getGameTime() % 40 == 0 && !items.getStackInSlot(SLOT_SCANNER).isEmpty()) {
                scanCurrentLayer(s);
            }
            double tierSpeed = switch (baseTier) { case LV -> 1; case MV -> 2; case HV -> 4; default -> 8; };
            double stepRate = rate * head.blocksPerSecond() * tierSpeed
                    * (isModuleActive(DOUBLE) ? 2 : 1) * (eco ? 0.8 : 1.0);
            workProgress = Math.min(64.0, workProgress + stepRate);
            long cost = Math.max(8, Math.round(32 * eu));
            double cx = x + (dx - 1) * 0.5;
            double cz = z + (dz - 1) * 0.5;
            double rx = Math.max(0.5, dx * 0.5);
            double rz = Math.max(0.5, dz * 0.5);
            for (int limit = 0; limit < 256 && layerY >= min; limit++) {
                int bx = x + (int) (cursor % dx);
                int bz = z + (int) (cursor / dx);
                var p = new BlockPos(bx, layerY, bz);
                tickets(s, p);
                if (!s.hasChunkAt(p) || workProgress < 1.0) {
                    lastEuPerTick = tickEuAccum > 0 ? tickEuAccum : Math.round(cost * stepRate);
                    return;
                }
                boolean inShape = shape == 0
                        || (((bx - cx) * (bx - cx)) / (rx * rx) + ((bz - cz) * (bz - cz)) / (rz * rz) <= 1.05);
                if (inShape) {
                    var b = s.getBlockState(p);
                    float h = b.getDestroySpeed(s, p);
                    boolean dig = b.getBlock() instanceof LiquidBlock
                            ? isModuleActive(PUMP) && b.getFluidState().isSource()
                            : h >= 0 && h <= head.maxHardness();
                    if (!b.isAir() && !p.equals(worldPosition) && dig) {
                        if (!isExo() && (com.sc.substrate.EmbassyWorldGenSC.isInsideEmbassyCampus(s, p)
                                || com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.isProtected(s, p)
                                || BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBlockChangeBlocked(s, p, null))) {
                            // Skip protected block without stalling the quarry cursor
                        } else {
                            if (energyStored < cost || !mine(s, p, b, cost)) {
                                lastEuPerTick = tickEuAccum;
                                return;
                            }
                            workProgress -= 1.0;
                            if (!head.isUnbreakable()) {
                                stack.setDamageValue(stack.getDamageValue() + 1);
                                if (stack.getDamageValue() >= head.durability()) stack.shrink(1);
                            }
                        }
                    }
                }
                if (++cursor >= (long) dx * dz) {
                    cursor = 0;
                    layerY--;
                    markDirtyAndSync();
                }
                if (stack.isEmpty()) break;
            }
            lastEuPerTick = tickEuAccum > 0 ? tickEuAccum : Math.round(cost * stepRate);
            if (layerY < min) {
                done = true;
                lastEuPerTick = 0;
                tickets(s, null);
                markDirtyAndSync();
            }
        }

        private void writeState(CompoundTag t) {
            t.putInt("Bottom", bottomY);
            t.putInt("Layer", layerY);
            t.putLong("Cursor", cursor);
            t.putLong("Mined", minedCount);
            t.putDouble("Progress", workProgress);
            t.putBoolean("Running", running);
            t.putBoolean("Done", done);
            t.putInt("CustomSizeX", customSizeX);
            t.putInt("CustomSizeZ", customSizeZ);
            t.putInt("OffX", offX);
            t.putInt("OffZ", offZ);
            t.putInt("Shape", shape);
            t.putInt("ReplaceMode", replaceMode);
            t.putInt("ShowMode", showMode);
            t.putInt("VFlags", vflags);
            t.putInt("Brightness", brightness);
            t.putInt("ColorFrame", colorFrame);
            t.putInt("ColorPlane", colorPlane);
            t.putBoolean("ShowZone", showMode != SHOW_NEVER);
            t.putInt("PowerMode", powerMode);
            t.putInt("StoredXp", storedXp);
            t.putInt("FilterMode", filterMode);
            t.putInt("OutSide", outSide);
            t.putInt("DisabledModules", disabledModulesMask);
            t.putInt("FortuneCap", activeFortuneCap);
            t.putInt("ScanOres", lastScannedOres);
            t.putLong("MapLo", mapBitsLo);
            t.putLong("MapHi", mapBitsHi);
            if (owner != null) t.putUUID("Owner", owner);
            t.putString("OwnerName", ownerName);
            ListTag tl = new ListTag();
            for (String s : trusted) tl.add(StringTag.valueOf(s));
            t.put("Trusted", tl);
            CompoundTag oc = new CompoundTag();
            for (var e : oreCounts.entrySet()) {
                oc.putInt(e.getKey().toString(), e.getValue());
            }
            t.put("OreCounts", oc);
            t.putLongArray("ForcedChunks", forced.stream().mapToLong(ChunkPos::toLong).toArray());
        }

        private void readState(CompoundTag t) {
            bottomY = t.contains("Bottom") ? t.getInt("Bottom") : Integer.MIN_VALUE;
            layerY = t.contains("Layer") ? t.getInt("Layer") : Integer.MIN_VALUE;
            cursor = Math.max(0L, t.getLong("Cursor"));
            minedCount = t.getLong("Mined");
            workProgress = t.getDouble("Progress");
            running = !t.contains("Running") || t.getBoolean("Running");
            done = t.getBoolean("Done");
            customSizeX = t.getInt("CustomSizeX");
            customSizeZ = t.getInt("CustomSizeZ");
            offX = Math.clamp(t.getInt("OffX"), -64, 64);
            offZ = Math.clamp(t.getInt("OffZ"), -64, 64);
            shape = Math.clamp(t.getInt("Shape"), 0, 1);
            replaceMode = Math.clamp(t.getInt("ReplaceMode"), 0, 3);
            if (t.contains("ShowMode")) {
                showMode = Math.clamp(t.getInt("ShowMode"), 0, 3);
            } else if (t.contains("ShowZone")) {
                showMode = t.getBoolean("ShowZone") ? SHOW_ALWAYS : SHOW_NEVER;
            } else {
                showMode = SHOW_ALWAYS;
            }
            vflags = t.contains("VFlags") ? (t.getInt("VFlags") & (V_DASH | V_PLANE)) : (V_DASH | V_PLANE);
            brightness = t.contains("Brightness") ? Math.clamp(t.getInt("Brightness"), 1, 4) : 3;
            colorFrame = t.contains("ColorFrame") ? (t.getInt("ColorFrame") & 0xFFFFFF)
                    : (isExo() ? PALETTE[4] : PALETTE[0]);
            colorPlane = t.contains("ColorPlane") ? (t.getInt("ColorPlane") & 0xFFFFFF)
                    : (isExo() ? PALETTE[6] : PALETTE[2]);
            powerMode = t.contains("PowerMode") ? Math.clamp(t.getInt("PowerMode"), 0, 2) : 1;
            storedXp = Math.max(0, t.getInt("StoredXp"));
            filterMode = Math.clamp(t.getInt("FilterMode"), 0, 2);
            outSide = Math.clamp(t.getInt("OutSide"), 0, 6);
            disabledModulesMask = t.getInt("DisabledModules");
            activeFortuneCap = t.contains("FortuneCap") ? Math.clamp(t.getInt("FortuneCap"), 0, 5) : 5;
            lastScannedOres = t.getInt("ScanOres");
            mapBitsLo = t.getLong("MapLo");
            mapBitsHi = t.getLong("MapHi");
            owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
            ownerName = t.getString("OwnerName");
            trusted.clear();
            ListTag tl = t.getList("Trusted", Tag.TAG_STRING);
            for (int i = 0; i < Math.min(tl.size(), MAX_TRUSTED); i++) {
                String v = tl.getString(i).trim();
                if (!v.isEmpty()) trusted.add(v);
            }
            oreCounts.clear();
            if (t.contains("OreCounts", Tag.TAG_COMPOUND)) {
                CompoundTag oc = t.getCompound("OreCounts");
                for (String k : oc.getAllKeys()) {
                    ResourceLocation id = ResourceLocation.tryParse(k);
                    int cnt = oc.getInt(k);
                    if (id != null && cnt > 0) oreCounts.put(id, cnt);
                }
            }
        }

        @Override
        protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            writeState(t);
            t.put("Items", items.serializeNBT(r));
            t.put("Battery", batteryInventory.serializeNBT(r));
            t.put("FilterGhost", filterGhost.serializeNBT(r));
            t.put("Pump", pumpTanks[0].writeToNBT(r, new CompoundTag()));
            for (int i = 1; i < PUMP_TANK_COUNT; i++) {
                t.put("Pump" + i, pumpTanks[i].writeToNBT(r, new CompoundTag()));
            }
            t.put("Wash", washTank.writeToNBT(r, new CompoundTag()));
        }

        @Override
        protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            loading = true;
            try {
                if (t.contains("Items")) BlockEntityEnergyBase.deserializeFixedInventory(items, r, t.getCompound("Items"));
                if (t.contains("Battery")) BlockEntityEnergyBase.deserializeFixedInventory(batteryInventory, r, t.getCompound("Battery"));
                if (t.contains("FilterGhost")) BlockEntityEnergyBase.deserializeFixedInventory(filterGhost, r, t.getCompound("FilterGhost"));
                resize();
                super.loadAdditional(t, r);
                readState(t);
                pumpTanks[0].readFromNBT(r, t.getCompound("Pump"));
                for (int i = 1; i < PUMP_TANK_COUNT; i++) {
                    if (t.contains("Pump" + i)) pumpTanks[i].readFromNBT(r, t.getCompound("Pump" + i));
                    else pumpTanks[i].setFluid(FluidStack.EMPTY);
                }
                washTank.readFromNBT(r, t.getCompound("Wash"));
                forced.clear();
                for (long packed : t.getLongArray("ForcedChunks")) {
                    forced.add(new ChunkPos(packed));
                }
                lastTicketActive = !forced.isEmpty();
                lastTicketTargetChunk = null;
                cachedExoChances = null;
            } finally {
                loading = false;
            }
        }

        @Override protected FluidStack exportSavedTank1() { return pumpTanks[0].getFluid().copy(); }
        @Override protected FluidStack exportSavedTank2() { return washTank.getFluid().copy(); }
        @Override protected void importSavedTanks(FluidStack a, FluidStack b) { pumpTanks[0].setFluid(a); washTank.setFluid(b); }
        @Override protected void writeSavedExtra(CompoundTag t) {
            writeState(t);
            if (level != null) {
                var r = level.registryAccess();
                for (int i = 1; i < PUMP_TANK_COUNT; i++) {
                    t.put("Pump" + i, pumpTanks[i].writeToNBT(r, new CompoundTag()));
                }
                t.put("FilterGhost", filterGhost.serializeNBT(r));
            }
        }
        @Override protected void readSavedExtra(CompoundTag t) {
            readState(t);
            if (level != null) {
                var r = level.registryAccess();
                for (int i = 1; i < PUMP_TANK_COUNT; i++) {
                    if (t.contains("Pump" + i)) pumpTanks[i].readFromNBT(r, t.getCompound("Pump" + i));
                }
                if (t.contains("FilterGhost")) BlockEntityEnergyBase.deserializeFixedInventory(filterGhost, r, t.getCompound("FilterGhost"));
            }
        }
    }
}
