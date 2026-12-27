package com.sc.blockentity;

import com.sc.block.BlockReactorPartSC;
import com.sc.block.BlockReactorPartSC.CapsulePortBlockEntity;
import com.sc.block.BlockReactorPartSC.DataPortBlockEntity;
import com.sc.block.BlockReactorPartSC.PartKind;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent1;
import com.sc.machine.UpgradeType;
import com.sc.material.SimpleComponentId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public final class MultiblockReactorsSC {

    @FunctionalInterface
    public interface RadiationReporter {
        void report(ServerLevel level, BlockPos pos, float radLevel, int radius);
    }

    public static volatile RadiationReporter radiationReporter =
            (lvl, p, rad, r) -> {};

    private static final TagKey<Block> LEAD = BlockTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/lead"));

    private static final SCFluidId[] XV_GASES = {
            SCFluidId.LIQUID_HELIUM,
            SCFluidId.HYDROGEN,
            SCFluidId.ARGON,
            SCFluidId.DEUTERIUM
    };

    private static final String[] XV_GAS_PATHS = {
            "liquid_helium", "hydrogen", "argon", "deuterium"
    };

    private static final String[] SING_GAS_PATHS = {
            "liquid_helium", "deuterium", "argon"
    };

    private static final class Walls {
        final List<BlockEntityTankSC> tanks = new ArrayList<>(8);
        final List<BlockEntityTankSC> smTanks = new ArrayList<>(4);
        final List<BlockEntityEnergyStorageSC> storages = new ArrayList<>(4);
        final List<DataPortBlockEntity> dataPorts = new ArrayList<>(4);
        final List<CapsulePortBlockEntity> capsulePorts = new ArrayList<>(4);
        final List<BlockPos> gravityCoils = new ArrayList<>(16);
    }

    private record CachedWalls(long tick, Walls walls) {}
    private static final long WALL_CACHE_TICKS = 10L;
    private static final java.util.WeakHashMap<BlockEntityGeneratorSC, CachedWalls> SAME_TICK_WALLS =
            new java.util.WeakHashMap<>();

    public static void invalidateWallCache() {
        SAME_TICK_WALLS.clear();
    }

    public static void clearWallsForLevel(Level level) {
        SAME_TICK_WALLS.keySet().removeIf(gen -> gen == null || gen.getLevel() == level || gen.isRemoved());
    }

    private static Walls getOrScanXvWalls(Level level, BlockPos c, BlockEntityGeneratorSC gen) {
        long now = level.getGameTime();
        CachedWalls cw = SAME_TICK_WALLS.get(gen);
        if (cw != null && now >= cw.tick() && (now - cw.tick()) < WALL_CACHE_TICKS) return cw.walls();
        Walls w = scanTokamakXvWalls(level, c, gen);
        SAME_TICK_WALLS.put(gen, new CachedWalls(now, w));
        return w;
    }

    private static Walls getOrScanSingularWalls(Level level, BlockPos c, BlockEntityGeneratorSC gen) {
        long now = level.getGameTime();
        CachedWalls cw = SAME_TICK_WALLS.get(gen);
        if (cw != null && now >= cw.tick() && (now - cw.tick()) < WALL_CACHE_TICKS) return cw.walls();
        Walls w = scanSingularWalls(level, c, gen);
        SAME_TICK_WALLS.put(gen, new CachedWalls(now, w));
        return w;
    }

    private MultiblockReactorsSC() {}

    public static void installHooks() {
        BlockEntityGeneratorSC.multiblockValidator = MultiblockReactorsSC::validate;
        BlockEntityGeneratorSC.singularReactorTicker = MultiblockReactorsSC::tickSingular;
        BlockEntityGeneratorSC.tokamakXvTicker = MultiblockReactorsSC::tickTokamakXv;
        BlockEntityGeneratorSC.tokamakXvManualStopper = MultiblockReactorsSC::manualSoftStopXv;
        BlockEntityGeneratorSC.singularActionHandler = MultiblockReactorsSC::handleSingularAction;
    }

    private static boolean part(BlockState state, PartKind kind) {
        return state.getBlock() instanceof BlockReactorPartSC b
                && b.getPartKind() == kind;
    }

    public static boolean isLeadShell(Level level, BlockPos p) {
        BlockState state = level.getBlockState(p);
        return state.is(SCContent1.LEAD_BLOCK.get())
                || state.is(SCContent1.LEAD_GLASS.get())
                || state.is(LEAD)
                || part(state, PartKind.DATA_PORT);
    }

    private static boolean validStorage(BlockEntityEnergyStorageSC storage, Tier minInputTier) {
        boolean isChargePad = BuiltInRegistries.BLOCK.getKey(storage.getBlockState().getBlock())
                .getPath().startsWith("charge_pad_");
        return !isChargePad
                && (storage.acceptsAnyVoltage() || storage.inputTier().ordinal() >= minInputTier.ordinal());
    }

    public static int wallIndex(int dx, int dz) {
        int k = 0;
        for (int z = -3; z <= 3; z++) {
            for (int x = -3; x <= 3; x++) {
                if (Math.abs(x) == 3 || Math.abs(z) == 3) {
                    if (x == dx && z == dz) return k;
                    k++;
                }
            }
        }
        return -1;
    }

    public static int coilIndex(int dx, int dz) {
        int k = 0;
        for (int z = -2; z <= 2; z++) {
            for (int x = -2; x <= 2; x++) {
                if (x == 0 && z == 0) continue;
                if (x == dx && z == dz) return k;
                k++;
            }
        }
        return -1;
    }

    private static int gasIndexOf(FluidStack fs) {
        if (fs == null || fs.isEmpty()) return -1;
        String path = BuiltInRegistries.FLUID.getKey(fs.getFluid()).getPath();
        for (int i = 0; i < XV_GAS_PATHS.length; i++) {
            if (XV_GAS_PATHS[i].equals(path)) return i;
        }
        return -1;
    }

    private static int gasIndexByName(String path) {
        if (path == null) return -1;
        for (int i = 0; i < XV_GAS_PATHS.length; i++) {
            if (XV_GAS_PATHS[i].equals(path)) return i;
        }
        return -1;
    }

    public static boolean validate(BlockEntityGeneratorSC gen) {
        Level level = gen.getLevel();
        if (level == null) return false;
        BlockPos c = gen.getBlockPos();
        GeneratorType type = gen.getGeneratorType();

        if (type == GeneratorType.TOKAMAK) {
            if (!level.isAreaLoaded(c, 1)) return false;
            int mask = 0;
            int bit = 0;
            List<BlockPos> coils = new ArrayList<>(8);
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    if (x == 0 && z == 0) continue;
                    BlockPos p = c.offset(x, 0, z);
                    if (part(level.getBlockState(p), PartKind.TOKAMAK_COIL)) {
                        mask |= (1 << bit);
                        coils.add(p);
                    }
                    bit++;
                }
            }
            gen.setTokamakMask(mask);
            boolean formed = (mask == 0xFF);
            if (!level.isClientSide && !formed) {
                for (BlockPos cp : coils) {
                    BlockState cs = level.getBlockState(cp);
                    if (cs.hasProperty(BlockReactorPartSC.LIT)
                            && cs.getValue(BlockReactorPartSC.LIT)) {
                        level.setBlock(cp, cs.setValue(BlockReactorPartSC.LIT, false), 3);
                    }
                }
            }
            if (formed && level instanceof ServerLevel sl && gen.isIgnited()
                    && gen.isEffectivePowerOn() && !gen.hasRadShielding()
                    && sl.getGameTime() % 20 == 0) {
                radiationReporter.report(sl, c, 6.0F, 12);
            }
            return formed;
        }

        if (type == GeneratorType.TOKAMAK_XV) {
            boolean ok = validateTokamakXv(level, gen);
            com.sc.block.BlockLeadShellSC.updateReactorRoof(level, c, type, ok);
            return ok;
        }

        if (type == GeneratorType.SINGULAR_REACTOR) {
            boolean ok = validateSingular(level, gen);
            com.sc.block.BlockLeadShellSC.updateReactorRoof(level, c, type, ok);
            return ok;
        }
        return true;
    }

    // ------------------------------------------------------------------ #8 Tokamak XV (7x3x7, XV/SV, 65 536 EU/t)

    private static Walls scanTokamakXvWalls(Level level, BlockPos c, BlockEntityGeneratorSC gen) {
        Walls walls = new Walls();
        int coilMask = 0;
        int wallMask = 0;
        int portMask = 0;
        long capTop = 0L;
        long capBottom = 0L;
        int capMissing = 0;
        int weakStores = 0;
        boolean permitted = true;
        int[] portFluid = new int[4];
        int[] portCap = new int[4];
        int[] portLabels = new int[3];
        long storesHave = 0L;
        long storesMax = 0L;
        boolean anySvStore = false;
        boolean anySubSvStore = false;
        String[] mem = gen.getXvPortMem();

        // Floor (y = -1) & Roof (y = +1): 7x7 = 49 blocks each
        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                int bit = (dz + 3) * 7 + (dx + 3);
                BlockPos pt = c.offset(dx, 1, dz);
                if (isLeadShell(level, pt)) {
                    capTop |= (1L << bit);
                    if (part(level.getBlockState(pt), PartKind.DATA_PORT)
                            && level.getBlockEntity(pt) instanceof DataPortBlockEntity dp) {
                        walls.dataPorts.add(dp);
                        if (!gen.isIgnited() && dp.getMode() == DataPortBlockEntity.MODE_PERMIT
                                && !level.hasNeighborSignal(pt)) permitted = false;
                    }
                } else {
                    capMissing++;
                }

                BlockPos pb = c.offset(dx, -1, dz);
                if (isLeadShell(level, pb)) {
                    capBottom |= (1L << bit);
                    if (part(level.getBlockState(pb), PartKind.DATA_PORT)
                            && level.getBlockEntity(pb) instanceof DataPortBlockEntity dp) {
                        walls.dataPorts.add(dp);
                        if (!gen.isIgnited() && dp.getMode() == DataPortBlockEntity.MODE_PERMIT
                                && !level.hasNeighborSignal(pb)) permitted = false;
                    }
                } else {
                    capMissing++;
                }
            }
        }

        // Inner 5x5 coil ring (y = 0, 24 coils)
        int ci = 0;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = c.offset(dx, 0, dz);
                if (part(level.getBlockState(p), PartKind.TOKAMAK_COIL)) {
                    coilMask |= (1 << ci);
                }
                ci++;
            }
        }

        // Outer 7x7 perimeter wall (y = 0, 24 cells)
        int wi = 0;
        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                if (Math.abs(dx) != 3 && Math.abs(dz) != 3) continue;
                BlockPos p = c.offset(dx, 0, dz);
                BlockState state = level.getBlockState(p);
                int label = BlockEntityGeneratorSC.LABEL_NONE;

                if (isLeadShell(level, p)) {
                    wallMask |= (1 << wi);
                    mem[wi] = null;
                    if (part(state, PartKind.DATA_PORT)
                            && level.getBlockEntity(p) instanceof DataPortBlockEntity dp) {
                        walls.dataPorts.add(dp);
                        if (!gen.isIgnited() && dp.getMode() == DataPortBlockEntity.MODE_PERMIT
                                && !level.hasNeighborSignal(p)) permitted = false;
                    }
                } else {
                    var be = level.getBlockEntity(p);
                    if (be instanceof BlockEntityTankSC tank) {
                        if (walls.tanks.size() < 8) {
                            walls.tanks.add(tank);
                            wallMask |= (1 << wi);
                            portMask |= (1 << wi);
                            FluidStack fs = tank.getTank().getFluid();
                            int gi = gasIndexOf(fs);
                            if (gi >= 0) {
                                mem[wi] = XV_GAS_PATHS[gi];
                                portFluid[gi] += fs.getAmount();
                                portCap[gi] += tank.getTank().getCapacity();
                                label = BlockEntityGeneratorSC.LABEL_HE + gi;
                            } else if (fs.isEmpty()) {
                                int remembered = gasIndexByName(mem[wi]);
                                if (remembered >= 0) {
                                    portCap[remembered] += tank.getTank().getCapacity();
                                    label = BlockEntityGeneratorSC.LABEL_HE + remembered;
                                } else {
                                    label = BlockEntityGeneratorSC.LABEL_FREE;
                                }
                            } else {
                                mem[wi] = null;
                                label = BlockEntityGeneratorSC.LABEL_OTHER;
                            }
                        }
                    } else if (be instanceof BlockEntityEnergyStorageSC storage) {
                        mem[wi] = null;
                        if (validStorage(storage, Tier.XV)) {
                            if (walls.storages.size() < 4) {
                                walls.storages.add(storage);
                                wallMask |= (1 << wi);
                                portMask |= (1 << wi);
                                label = BlockEntityGeneratorSC.LABEL_STORE;
                                storesHave += storage.getEnergyStored();
                                storesMax += storage.getMaxEnergyStored();
                                if (storage.inputTier().ordinal() >= Tier.SV.ordinal()) {
                                    anySvStore = true;
                                } else {
                                    anySubSvStore = true;
                                }
                            }
                        } else {
                            weakStores++;
                        }
                    } else {
                        mem[wi] = null;
                    }
                }

                // Pack 3-bit label for wall cell wi (0..23) across 3 ints (8 cells per int)
                portLabels[wi / 8] |= (label & 0x7) << ((wi % 8) * 3);
                wi++;
            }
        }

        boolean svOut = anySvStore && !anySubSvStore;
        gen.updateXvScan(
                coilMask, wallMask, portMask, capTop, capBottom, capMissing,
                walls.tanks.size(), walls.storages.size(), weakStores, walls.dataPorts.size(),
                permitted, svOut, portFluid, portCap, portLabels, storesHave, storesMax
        );
        return walls;
    }

    private static boolean validateTokamakXv(Level level, BlockEntityGeneratorSC gen) {
        BlockPos c = gen.getBlockPos();
        if (!level.isAreaLoaded(c, 3)) return gen.isStructureValid();

        Walls walls = getOrScanXvWalls(level, c, gen);
        if (!level.isClientSide) {
            for (var dp : walls.dataPorts) dp.bind(c);
        }
        return gen.getXvCoilMask() == 0xFFFFFF
                && gen.getXvWallMask() == 0xFFFFFF
                && gen.getXvCapMissing() == 0
                && gen.getXvPortStores() > 0
                && gen.getXvWeakStores() == 0
                && gen.isXvPermitted();
    }

    private static int portAmountXv(Walls walls, SCFluidId id) {
        Fluid target = SCFluids.source(id).get();
        int sum = 0;
        for (var tank : walls.tanks) {
            FluidStack fs = tank.getTank().getFluid();
            if (!fs.isEmpty() && fs.getFluid() == target) {
                sum += fs.getAmount();
            }
        }
        return sum;
    }

    private static int drainPortsXv(Walls walls, SCFluidId id, int mb, boolean allOrNothing) {
        if (mb <= 0) return 0;
        if (allOrNothing && portAmountXv(walls, id) < mb) return 0;
        Fluid target = SCFluids.source(id).get();
        int left = mb;
        for (var tank : walls.tanks) {
            if (left <= 0) break;
            FluidTank ft = tank.getTank();
            FluidStack fs = ft.getFluid();
            if (!fs.isEmpty() && fs.getFluid() == target) {
                FluidStack got = ft.drain(left, FluidAction.EXECUTE);
                if (!got.isEmpty()) {
                    left -= got.getAmount();
                    tank.setChanged();
                }
            }
        }
        return mb - left;
    }

    private static void chargeXvFromPorts(BlockEntityGeneratorSC gen, Walls walls) {
        long thresh = gen.getEffectiveIgnitionThreshold();
        long need = Math.min(BlockEntityGeneratorSC.PORT_CHARGE_PER_TICK, thresh - gen.getIgnitionEu());
        if (need <= 0L) return;
        for (var storage : walls.storages) {
            if (need <= 0L) break;
            long took = storage.extractForReactorIgnition(need);
            if (took > 0L) {
                gen.setIgnitionEuInternal(gen.getIgnitionEu() + took);
                need -= took;
                gen.setChanged();
            }
        }
    }

    private static boolean hasItemComponent(ItemStack stack, SimpleComponentId id) {
        return stack.is(SCContent1.component(id).get());
    }

    private static void manualSoftStopXv(BlockEntityGeneratorSC gen) {
        if (!(gen.getLevel() instanceof ServerLevel sl)) {
            gen.shutDownXv(BlockEntityGeneratorSC.EVENT_SOFT);
            return;
        }
        Walls walls = scanTokamakXvWalls(sl, gen.getBlockPos(), gen);
        // Drain 1000 mB Argon if available for canonical argon quench
        drainPortsXv(walls, SCFluidId.ARGON, BlockEntityGeneratorSC.BIG_ARGON_STOP, true);
        gen.shutDownXv(BlockEntityGeneratorSC.EVENT_SOFT);
    }

    private static void disruptTokamakXv(ServerLevel level, BlockEntityGeneratorSC gen) {
        BlockPos c = gen.getBlockPos();
        gen.setXvBurstTicks(BlockEntityGeneratorSC.BURST_TICKS);
        List<BlockPos> coils = new ArrayList<>(24);
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = c.offset(dx, 0, dz);
                if (part(level.getBlockState(p), PartKind.TOKAMAK_COIL)) {
                    coils.add(p);
                }
            }
        }
        Collections.shuffle(coils, new java.util.Random(level.getRandom().nextLong()));
        int throwCount = 3 + level.getRandom().nextInt(3); // 3..5 coils thrown out as items
        for (int i = 0; i < throwCount && i < coils.size(); i++) {
            level.destroyBlock(coils.get(i), true);
        }
        level.playSound(null, c, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.5F, 0.6F);
        radiationReporter.report(level, c, BlockEntityGeneratorSC.BURST_RADIATION, BlockEntityGeneratorSC.BURST_RADIUS);
        gen.setXvStability(100.0F);
        gen.shutDownXv(BlockEntityGeneratorSC.EVENT_BROKE);
    }

    private static long pushEnergyToPorts(BlockEntityGeneratorSC gen, Walls walls, long eu) {
        if (eu <= 0L) return 0L;
        Tier outTier = gen.outputTier();
        int voltage = outTier.getVoltage();
        long remaining = eu;
        for (var storage : walls.storages) {
            if (remaining <= 0L) break;
            if (!storage.acceptsAnyVoltage() && storage.inputTier().excessTiersOf(outTier) > 0) continue;
            long accepted = storage.receiveEnergy(null, voltage, remaining, false);
            if (accepted > 0L) {
                remaining -= Math.min(remaining, accepted);
            }
        }
        long pushed = eu - remaining;
        if (remaining > 0L) {
            pushed += gen.addEnergyInternal(remaining);
        }
        return pushed;
    }

    public static long tickTokamakXv(ServerLevel level, BlockEntityGeneratorSC gen) {
        BlockPos c = gen.getBlockPos();
        if (!level.isAreaLoaded(c, 3)) return 0L;
        Walls walls = getOrScanXvWalls(level, c, gen);
        boolean ready = gen.isStructureValid();
        boolean powerOn = gen.isEffectivePowerOn();

        // 1. Not ignited: cool down, draw ignition EU from port storages, auto-ignite once ready!
        if (!gen.isIgnited()) {
            gen.setHeatInternal(gen.getHeat() - 5);
            if (!powerOn || !ready || gen.getXvEvent() != BlockEntityGeneratorSC.EVENT_NONE) {
                return 0L;
            }
            chargeXvFromPorts(gen, walls);
            long needEu = gen.getEffectiveIgnitionThreshold();
            if (gen.getIgnitionEu() < needEu) return 0L;
            if (portAmountXv(walls, SCFluidId.LIQUID_HELIUM) < BlockEntityGeneratorSC.BIG_HE_START) return 0L;

            var inv = gen.getItemInventory();
            boolean hasOldBlanket = gen.getModuleLifeRemaining() > 0;
            if (!hasOldBlanket && !hasItemComponent(inv.getStackInSlot(1), SimpleComponentId.LI_BLANKET_MODULE)) {
                return 0L;
            }
            boolean hasDeuterium = portAmountXv(walls, SCFluidId.DEUTERIUM) > 0
                    || gen.getCellBurnRemaining() > 0
                    || hasItemComponent(inv.getStackInSlot(0), SimpleComponentId.DEUTERIUM_CELL);
            if (!hasDeuterium) return 0L;

            // Consume 50 mB H2 if it halved ignition threshold
            if (portAmountXv(walls, SCFluidId.HYDROGEN) >= BlockEntityGeneratorSC.BIG_H2_START) {
                drainPortsXv(walls, SCFluidId.HYDROGEN, BlockEntityGeneratorSC.BIG_H2_START, true);
            }
            if (!hasOldBlanket) {
                inv.extractItem(1, 1, false);
                gen.setModuleLifeInternal(BlockEntityGeneratorSC.MODULE_LIFE_TICKS);
            }
            gen.igniteXvFromHook();
        }

        // 2. Ignited: Li-Blanket check
        var inv = gen.getItemInventory();
        if (gen.getModuleLifeRemaining() <= 0) {
            if (hasItemComponent(inv.getStackInSlot(1), SimpleComponentId.LI_BLANKET_MODULE)) {
                inv.extractItem(1, 1, false);
                gen.setModuleLifeInternal(BlockEntityGeneratorSC.MODULE_LIFE_TICKS);
            } else {
                gen.shutDownXv(BlockEntityGeneratorSC.EVENT_NONE);
                return 0L;
            }
        }

        double fm = Math.max(0.01D, gen.getFuelPercent() / 100.0D);
        int ramp = gen.getRamp();
        double load = Math.clamp(ramp, 0, BlockEntityGeneratorSC.RAMP_FULL)
                / (double) BlockEntityGeneratorSC.RAMP_FULL;

        // 3. Deuterium: port tanks first, fallback to Deuterium Cells (12x faster burn)
        boolean fluidD = portAmountXv(walls, SCFluidId.DEUTERIUM) > 0;
        if (fluidD) {
            double dDebt = gen.getXvDDebt() + BlockEntityGeneratorSC.BIG_D_PER_TICK * fm * load;
            int dmb = (int) dDebt;
            if (dmb > 0) {
                int got = drainPortsXv(walls, SCFluidId.DEUTERIUM, dmb, false);
                dDebt -= got;
                if (got < dmb) {
                    dDebt = 0.0D;
                    fluidD = false;
                }
            }
            gen.setXvDDebt(dDebt);
        }
        boolean noD = false;
        if (!fluidD) {
            if (gen.getCellBurnRemaining() <= 0) {
                ItemStack cell = inv.getStackInSlot(0);
                if (!hasItemComponent(cell, SimpleComponentId.DEUTERIUM_CELL)) {
                    gen.setHeatInternal(gen.getHeat() - 2);
                    gen.setRampInternal(ramp - 2);
                    noD = true;
                } else {
                    inv.extractItem(0, 1, false);
                    gen.addOwedBucketInternal();
                    gen.setBurnTicksInternal(BlockEntityGeneratorSC.CELL_BURN_TICKS);
                }
            }
            if (!noD) {
                int burnDelta = Math.max(1, (int) Math.round(fm * BlockEntityGeneratorSC.BIG_CELL_MUL * load));
                gen.setBurnTicksInternal(gen.getCellBurnRemaining() - burnDelta);
            }
        }

        // 4. Liquid Helium: ALWAYS 3 mB/t regardless of load (cools superconducting coils)
        double heDebt = gen.getXvHeDebt() + BlockEntityGeneratorSC.BIG_HE_PER_TICK;
        int he = (int) heDebt;
        if (he > 0) {
            int got = drainPortsXv(walls, SCFluidId.LIQUID_HELIUM, he, false);
            heDebt -= got;
            boolean heShort = got < he;
            gen.setXvHeShort(heShort);
            if (heShort) heDebt = 0.0D;
        }
        gen.setXvHeDebt(heDebt);

        // 5. Hydrogen heating: 1 mB/t * load (shortage drops output to x0.7)
        double h2Debt = gen.getXvH2Debt() + BlockEntityGeneratorSC.BIG_H2_PER_TICK * load;
        int h2 = (int) h2Debt;
        if (h2 > 0) {
            int got = drainPortsXv(walls, SCFluidId.HYDROGEN, h2, false);
            h2Debt -= got;
            boolean h2Short = got < h2;
            gen.setXvH2Short(h2Short);
            if (h2Short) h2Debt = 0.0D;
        }
        gen.setXvH2Debt(h2Debt);

        // 6. Stability update once per second (every 20 ticks): Argon soft-stop or Disruption!
        if (level.getGameTime() % 20L == 0L) {
            float delta = 0.0F;
            if (gen.isXvHeShort()) delta -= BlockEntityGeneratorSC.STAB_NO_HE;
            if (!ready) delta -= BlockEntityGeneratorSC.STAB_BROKEN;
            if (gen.getHeat() > BlockEntityGeneratorSC.HEAT_LIMIT * 9 / 10) {
                delta -= BlockEntityGeneratorSC.STAB_HOT;
            }
            int od = gen.upgradeCount(UpgradeType.OVERDRIVE);
            delta = (delta == 0.0F ? BlockEntityGeneratorSC.STAB_RECOVER : delta)
                    - BlockEntityGeneratorSC.STAB_OVERDRIVE * od;
            float stab = Math.clamp(gen.getXvStability() + delta, 0.0F, 100.0F);
            gen.setXvStability(stab);

            if (stab < BlockEntityGeneratorSC.STAB_ARGON
                    && drainPortsXv(walls, SCFluidId.ARGON, BlockEntityGeneratorSC.BIG_ARGON_STOP, true)
                            == BlockEntityGeneratorSC.BIG_ARGON_STOP) {
                gen.shutDownXv(BlockEntityGeneratorSC.EVENT_SOFT);
                return 0L;
            }
            if (stab <= 0.0F) {
                disruptTokamakXv(level, gen);
                return 0L;
            }
            if (!gen.hasRadShielding()) {
                radiationReporter.report(level, c, BlockEntityGeneratorSC.BIG_RADIATION, BlockEntityGeneratorSC.BIG_RADIUS);
            }
            gen.setChanged();
        }

        if (noD) return 0L;

        // 7. Blanket wear (2x load) + Heat + Ramp + Every-tick output directly into port storages!
        double bDebt = gen.getXvBlanketDebt() + BlockEntityGeneratorSC.BIG_BLANKET_WEAR * load;
        int bWear = (int) bDebt;
        if (bWear > 0) {
            gen.setModuleLifeInternal(gen.getModuleLifeRemaining() - bWear);
            bDebt -= bWear;
        }
        gen.setXvBlanketDebt(bDebt);

        int newRamp = Math.min(BlockEntityGeneratorSC.RAMP_FULL, ramp + 1);
        gen.setRampInternal(newRamp);
        int targetHeat = gen.runningHeat(600) * newRamp / BlockEntityGeneratorSC.RAMP_FULL;
        int curHeat = gen.getHeat();
        if (curHeat < targetHeat) gen.setHeatInternal(Math.min(targetHeat, curHeat + 2));
        else if (curHeat > targetHeat) gen.setHeatInternal(Math.max(targetHeat, curHeat - 1));

        long rated = gen.getRatedOutputEu();
        double h2Mul = gen.isXvH2Short() ? BlockEntityGeneratorSC.BIG_NO_H2_OUTPUT : 1.0D;
        long produced = Math.max(1L, Math.round(rated * (newRamp / (double) BlockEntityGeneratorSC.RAMP_FULL) * h2Mul));
        long delivered = powerOn ? pushEnergyToPorts(gen, walls, produced) : 0L;
        // If all port storages + internal buffer are completely full, throttle gently
        if (powerOn && delivered <= 0L) {
            gen.setRampInternal(Math.max(BlockEntityGeneratorSC.RAMP_FULL / 10, newRamp - 3));
        }
        return delivered;
    }

    // ------------------------------------------------------------------ #9 Singular Reactor (SV, 7x5x7)

    private static int singGasIndexOf(FluidStack fs) {
        if (fs == null || fs.isEmpty()) return -1;
        String path = BuiltInRegistries.FLUID.getKey(fs.getFluid()).getPath();
        for (int i = 0; i < SING_GAS_PATHS.length; i++) {
            if (SING_GAS_PATHS[i].equals(path)) return i;
        }
        return -1;
    }

    private static int singGasIndexByName(String path) {
        if (path == null) return -1;
        for (int i = 0; i < SING_GAS_PATHS.length; i++) {
            if (SING_GAS_PATHS[i].equals(path)) return i;
        }
        return -1;
    }

    private static Walls scanSingularWalls(Level level, BlockPos c, BlockEntityGeneratorSC gen) {
        SingularReactorStateSC st = gen.getSingularState();
        Walls walls = new Walls();
        int coilMask = 0;
        int[] wl = new int[3];
        int[] pm = new int[3];
        int[] jk = new int[3];
        long capTop = 0L, capBottom = 0L;
        int capMissing = 0, weakStores = 0;
        boolean permitted = true;
        int[] pFluid = new int[3];
        int[] pCap = new int[3];
        long storesHave = 0L, storesMax = 0L;

        // Caps: floor (y=-2) & roof (y=+2), 7x7 = 49 blocks each
        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                int bit = (dz + 3) * 7 + (dx + 3);
                BlockPos pt = c.offset(dx, 2, dz);
                if (isLeadShell(level, pt)) {
                    capTop |= (1L << bit);
                    if (part(level.getBlockState(pt), PartKind.DATA_PORT)
                            && level.getBlockEntity(pt) instanceof DataPortBlockEntity dp) {
                        walls.dataPorts.add(dp);
                        if (!st.hasHole() && dp.getMode() == DataPortBlockEntity.MODE_PERMIT
                                && !level.hasNeighborSignal(pt)) permitted = false;
                    }
                } else {
                    capMissing++;
                }

                BlockPos pb = c.offset(dx, -2, dz);
                if (isLeadShell(level, pb)) {
                    capBottom |= (1L << bit);
                    if (part(level.getBlockState(pb), PartKind.DATA_PORT)
                            && level.getBlockEntity(pb) instanceof DataPortBlockEntity dp) {
                        walls.dataPorts.add(dp);
                        if (!st.hasHole() && dp.getMode() == DataPortBlockEntity.MODE_PERMIT
                                && !level.hasNeighborSignal(pb)) permitted = false;
                    }
                } else {
                    capMissing++;
                }
            }
        }

        // Three interior & wall layers: l=0 (y=-1), l=1 (y=0), l=2 (y=+1)
        for (int l = 0; l < 3; l++) {
            int dy = l - 1;
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    int role = SingularReactorStateSC.cellRole(dx, dy, dz);
                    if (role == 4) continue;
                    BlockPos p = c.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(p);
                    if (role == 2) {
                        if (part(state, PartKind.GRAVITY_COIL)) {
                            coilMask |= (1 << (SingularReactorStateSC.ringIndex(dx, dz) + (dy > 0 ? 8 : 0)));
                            walls.gravityCoils.add(p);
                        }
                        continue;
                    }
                    if (role == 3) {
                        if (!state.isAir()) {
                            jk[l] |= (1 << ((dz + 2) * 5 + (dx + 2)));
                        }
                        continue;
                    }

                    int wi = wallIndex(dx, dz);
                    int cell = l * 24 + wi;
                    st.wallLabels[cell] = SingularReactorStateSC.LABEL_NONE;
                    if (isLeadShell(level, p)) {
                        wl[l] |= (1 << wi);
                        st.portMem[cell] = null;
                        if (part(state, PartKind.DATA_PORT)
                                && level.getBlockEntity(p) instanceof DataPortBlockEntity dp) {
                            walls.dataPorts.add(dp);
                            if (!st.hasHole() && dp.getMode() == DataPortBlockEntity.MODE_PERMIT
                                    && !level.hasNeighborSignal(p)) permitted = false;
                        }
                    } else {
                        var be = level.getBlockEntity(p);
                        if (part(state, PartKind.CAPSULE_PORT) && be instanceof CapsulePortBlockEntity cp) {
                            wl[l] |= (1 << wi);
                            pm[l] |= (1 << wi);
                            st.portMem[cell] = null;
                            st.wallLabels[cell] = SingularReactorStateSC.LABEL_CAPSULE;
                            walls.capsulePorts.add(cp);
                        } else if (be instanceof BlockEntityTankSC tank) {
                            if (walls.tanks.size() < 8) {
                                walls.tanks.add(tank);
                                wl[l] |= (1 << wi);
                                pm[l] |= (1 << wi);
                                FluidStack fs = tank.getTank().getFluid();
                                String path = fs.isEmpty() ? null : BuiltInRegistries.FLUID.getKey(fs.getFluid()).getPath();
                                if (path != null) st.portMem[cell] = path;
                                String memPath = st.portMem[cell];
                                if ("singular_matter".equals(memPath)) {
                                    walls.smTanks.add(tank);
                                    st.wallLabels[cell] = SingularReactorStateSC.LABEL_OTHER;
                                } else {
                                    int gi = singGasIndexOf(fs);
                                    if (gi >= 0) {
                                        pFluid[gi] += fs.getAmount();
                                        pCap[gi] += tank.getTank().getCapacity();
                                        st.wallLabels[cell] = SingularReactorStateSC.LABEL_HE + gi;
                                    } else if (fs.isEmpty()) {
                                        int rem = singGasIndexByName(memPath);
                                        if (rem >= 0) {
                                            pCap[rem] += tank.getTank().getCapacity();
                                            st.wallLabels[cell] = SingularReactorStateSC.LABEL_HE + rem;
                                        } else {
                                            st.wallLabels[cell] = SingularReactorStateSC.LABEL_FREE;
                                        }
                                    } else {
                                        st.wallLabels[cell] = SingularReactorStateSC.LABEL_OTHER;
                                    }
                                }
                            }
                        } else if (be instanceof BlockEntityEnergyStorageSC storage) {
                            st.portMem[cell] = null;
                            if (validStorage(storage, Tier.SV)) {
                                if (walls.storages.size() < 4) {
                                    walls.storages.add(storage);
                                    wl[l] |= (1 << wi);
                                    pm[l] |= (1 << wi);
                                    st.wallLabels[cell] = SingularReactorStateSC.LABEL_STORE;
                                    storesHave += storage.getEnergyStored();
                                    storesMax += storage.getMaxEnergyStored();
                                }
                            } else {
                                weakStores++;
                            }
                        } else {
                            st.portMem[cell] = null;
                        }
                    }
                }
            }
        }

        st.coilMask = coilMask;
        System.arraycopy(wl, 0, st.wallMask, 0, 3);
        System.arraycopy(pm, 0, st.portMask, 0, 3);
        System.arraycopy(jk, 0, st.junkMask, 0, 3);
        st.capTop = capTop;
        st.capBottom = capBottom;
        st.capMissing = capMissing;
        st.portTanks = walls.tanks.size();
        st.portStores = walls.storages.size();
        st.weakStores = weakStores;
        st.dataPorts = walls.dataPorts.size();
        st.capsulePorts = walls.capsulePorts.size();
        st.smPorts = walls.smTanks.size();
        st.permitted = permitted;
        System.arraycopy(pFluid, 0, st.portFluid, 0, 3);
        System.arraycopy(pCap, 0, st.portCap, 0, 3);
        st.storesHave = storesHave;
        st.storesMax = storesMax;
        return walls;
    }

    private static boolean validateSingular(Level level, BlockEntityGeneratorSC gen) {
        BlockPos c = gen.getBlockPos();
        if (!level.isAreaLoaded(c, 3)) return gen.isStructureValid();
        Walls walls = getOrScanSingularWalls(level, c, gen);
        SingularReactorStateSC st = gen.getSingularState();
        if (!level.isClientSide) {
            for (var dp : walls.dataPorts) dp.bind(c);
            for (var cp : walls.capsulePorts) cp.bind(c);
            boolean lit = st.isChamberLit();
            for (var gp : walls.gravityCoils) {
                BlockState gs = level.getBlockState(gp);
                if (gs.hasProperty(BlockReactorPartSC.LIT)
                        && gs.getValue(BlockReactorPartSC.LIT) != lit) {
                    level.setBlock(gp, gs.setValue(BlockReactorPartSC.LIT, lit), 3);
                }
            }
        }
        return st.coilMask == 0xFFFF
                && st.wallMask[0] == 0xFFFFFF && st.wallMask[1] == 0xFFFFFF && st.wallMask[2] == 0xFFFFFF
                && st.junkMask[0] == 0 && st.junkMask[1] == 0 && st.junkMask[2] == 0
                && st.capMissing == 0
                && st.weakStores == 0
                && st.permitted;
    }

    public static double getSingularMass(BlockEntityGeneratorSC gen) {
        SingularReactorStateSC st = gen.getSingularState();
        return st.hasHole() ? st.mass : SingularReactorStateSC.START_MASS;
    }

    private static void returnSingularCharge(Walls walls) {
        long left = Math.round(SingularReactorStateSC.IGNITION_EU * SingularReactorStateSC.RETURN_SHARE);
        for (var storage : walls.storages) {
            if (left <= 0L) break;
            int v = storage.inputTier().getVoltage();
            while (left > 0L) {
                long accepted = storage.receiveEnergy(null, v, left, false);
                if (accepted <= 0L) break;
                left -= accepted;
            }
            storage.setChanged();
        }
    }

    private static void handleSingularAction(BlockEntityGeneratorSC gen, int action) {
        SingularReactorStateSC st = gen.getSingularState();
        if (!(gen.getLevel() instanceof ServerLevel sl)) return;
        Walls walls = scanSingularWalls(sl, gen.getBlockPos(), gen);
        switch (action) {
            case 0 -> { // LIGHT ("Зажечь")
                if (st.phase == SingularReactorStateSC.PHASE_IDLE
                        && st.event == SingularReactorStateSC.EVENT_NONE
                        && gen.isStructureValid()
                        && st.portStores > 0) {
                    st.phase = SingularReactorStateSC.PHASE_CHARGE;
                    st.phaseTicks = 0;
                    gen.markDirtyAndSync();
                }
            }
            case 1 -> { // STOP / CANCEL / ALLOW RESTART
                switch (st.phase) {
                    case SingularReactorStateSC.PHASE_IDLE -> {
                        if (st.event != SingularReactorStateSC.EVENT_NONE) {
                            st.event = SingularReactorStateSC.EVENT_NONE;
                            st.containment = 100.0F;
                        }
                    }
                    case SingularReactorStateSC.PHASE_CHARGE -> st.phase = SingularReactorStateSC.PHASE_IDLE;
                    case SingularReactorStateSC.PHASE_COMPRESS -> {
                        returnSingularCharge(walls);
                        st.phase = SingularReactorStateSC.PHASE_IDLE;
                        st.phaseTicks = 0;
                    }
                    case SingularReactorStateSC.PHASE_RUN -> {
                        st.phase = SingularReactorStateSC.PHASE_DRAIN;
                        st.phaseTicks = SingularReactorStateSC.DRAIN_TICKS;
                        st.drainFrom = st.mass;
                    }
                    default -> {}
                }
                gen.markDirtyAndSync();
            }
            case 2 -> { // CYCLE FEED MODE (Eco -> Normal -> Force)
                st.feedMode = (st.feedMode + 1) % 3;
                gen.setChanged();
            }
            case 3 -> { // TOGGLE AUTO
                st.auto = !st.auto;
                gen.setChanged();
            }
            default -> {}
        }
    }

    private static boolean drainSingularHelium(BlockEntityGeneratorSC gen, Walls walls, SingularReactorStateSC st) {
        st.heDebt += SingularReactorStateSC.HE_PER_TICK;
        int need = (int) st.heDebt;
        if (need <= 0) return true;
        int got = drainPortsXv(walls, SCFluidId.LIQUID_HELIUM, need, false);
        // Fallback to direct internal fuelTankA for backwards compatibility & direct-piped setups
        if (got < need) {
            FluidTank ft = gen.getFuelTankA();
            Fluid he = SCFluids.source(SCFluidId.LIQUID_HELIUM).get();
            if (!ft.isEmpty() && ft.getFluid().getFluid() == he) {
                FluidStack d = ft.drain(need - got, FluidAction.EXECUTE);
                got += d.getAmount();
            }
        }
        st.heDebt -= got;
        st.heShort = got < need;
        if (st.heShort) st.heDebt = 0.0D;
        return !st.heShort;
    }

    private static void drainSingularDeuterium(Walls walls, SingularReactorStateSC st) {
        st.dDebt += SingularReactorStateSC.D_PER_TICK;
        int need = (int) st.dDebt;
        if (need <= 0) return;
        int got = drainPortsXv(walls, SCFluidId.DEUTERIUM, need, false);
        st.dDebt -= got;
        st.dShort = got < need;
        if (st.dShort) st.dDebt = 0.0D;
    }

    private static void feedSingularCapsule(BlockEntityGeneratorSC gen, SingularReactorStateSC st) {
        double want = SingularReactorStateSC.feedRate(st.feedMode, st.auto, st.mass);
        if (want <= 0.0D) {
            st.noCapsule = false;
            return;
        }
        if (st.capsuleLeft < want) {
            var inv = gen.getItemInventory();
            if (hasItemComponent(inv.getStackInSlot(0), SimpleComponentId.MATTER_CAPSULE)) {
                inv.extractItem(0, 1, false);
                st.capsuleLeft += SingularReactorStateSC.CAPSULE_MASS;
            }
        }
        double put = Math.min(want, st.capsuleLeft);
        st.noCapsule = put < want;
        st.capsuleLeft -= put;
        st.mass = Math.min(1.0D, st.mass + put);
    }

    private static void endSingularHole(BlockEntityGeneratorSC gen, SingularReactorStateSC st, int eventCode) {
        st.phase = SingularReactorStateSC.PHASE_IDLE;
        st.phaseTicks = 0;
        st.event = eventCode;
        st.mass = 0.0D;
        st.capsuleLeft = 0.0D;
        st.containment = 100.0F;
        st.heShort = false;
        st.dShort = false;
        st.noCapsule = false;
        gen.setIgnitedDirectFromHook(false);
    }

    private static void pullEntitiesTowardSingular(ServerLevel level, BlockPos c) {
        double cx = c.getX() + 0.5D, cy = c.getY() + 0.5D, cz = c.getZ() + 0.5D;
        int r = SingularReactorStateSC.PULL_RADIUS;
        var box = new net.minecraft.world.phys.AABB(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r);
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box)) {
            if (!(e instanceof net.minecraft.world.entity.item.ItemEntity)
                    && !(e instanceof net.minecraft.world.entity.LivingEntity)) continue;
            if (e instanceof net.minecraft.world.entity.player.Player p
                    && (p.isCreative() || p.getAbilities().flying)) continue;
            double dx = cx - e.getX(), dy = cy - e.getY(), dz = cz - e.getZ();
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > r || d < 0.8D) continue;
            double k = 0.06D * (1.0D - d / (r + 1.0D)) / d;
            var v = e.getDeltaMovement();
            double vx = Math.clamp(v.x + dx * k, -0.6D, 0.6D);
            double vy = Math.clamp(v.y + dy * k + 0.02D, -0.6D, 0.6D);
            double vz = Math.clamp(v.z + dz * k, -0.6D, 0.6D);
            e.setDeltaMovement(vx, vy, vz);
            e.fallDistance = 0.0F;
            e.hurtMarked = true;
        }
    }

    private static void knockGravityCoils(ServerLevel level, BlockPos c, int count) {
        List<BlockPos> coils = new ArrayList<>(16);
        for (int dy = -1; dy <= 1; dy += 2) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    BlockPos p = c.offset(dx, dy, dz);
                    if (part(level.getBlockState(p), PartKind.GRAVITY_COIL)) {
                        coils.add(p);
                    }
                }
            }
        }
        Collections.shuffle(coils, new java.util.Random(level.getRandom().nextLong()));
        for (int i = 0; i < count && i < coils.size(); i++) {
            level.destroyBlock(coils.get(i), true);
        }
    }

    private static void emitSingularBurst(ServerLevel level, BlockPos c, SingularReactorStateSC st, float rad, int radius) {
        st.burstLevel = rad;
        st.burstRadius = radius;
        st.burstTicks = SingularReactorStateSC.BURST_TICKS;
        level.playSound(null, c, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.8F, 0.5F);
        radiationReporter.report(level, c, rad, radius);
    }

    private static void singularByProduct(BlockEntityGeneratorSC gen, Walls walls) {
        Fluid matter = SCFluids.source(SCFluidId.SINGULAR_MATTER).get();
        FluidTank out = gen.getOutputTank();
        out.fill(new FluidStack(matter, SingularReactorStateSC.SM_PER_SECOND), FluidAction.EXECUTE);
        for (var smTank : walls.smTanks) {
            if (out.isEmpty()) break;
            FluidTank dst = smTank.getTank();
            int fit = dst.fill(out.getFluid().copy(), FluidAction.SIMULATE);
            if (fit > 0) {
                FluidStack drained = out.drain(fit, FluidAction.EXECUTE);
                if (!drained.isEmpty()) {
                    dst.fill(drained, FluidAction.EXECUTE);
                    smTank.setChanged();
                }
            }
        }
    }

    public static long tickSingular(ServerLevel level, BlockEntityGeneratorSC gen) {
        BlockPos c = gen.getBlockPos();
        if (!level.isAreaLoaded(c, 3)) return 0L;
        SingularReactorStateSC st = gen.getSingularState();
        long time = level.getGameTime();
        if (st.burstTicks > 0) {
            st.burstTicks--;
            if (time % 20L == 0L) {
                float lvl = Math.max(SingularReactorStateSC.PULL_LEVEL,
                        st.burstLevel * st.burstTicks / (float) SingularReactorStateSC.BURST_TICKS);
                radiationReporter.report(level, c, lvl, st.burstRadius);
            }
        }
        if (time % 20L == 5L) {
            st.recordMassSample();
        }

        Walls walls = getOrScanSingularWalls(level, c, gen);
        boolean ready = gen.isStructureValid();
        boolean powerOn = gen.isEffectivePowerOn();
        int prevPhase = st.phase;
        long outEu = 0L;

        // Embassy showcase Singular Reactor: permanently stabilized at optimal 55% black-hole mass
        // with full Dyson rings + containment shield, zero radiation hazard, and steady SV output.
        if (st.embassySustained && ready) {
            st.phase = SingularReactorStateSC.PHASE_RUN;
            st.mass = SingularReactorStateSC.AUTO_TARGET;
            st.containment = 100.0F;
            st.event = SingularReactorStateSC.EVENT_NONE;
            st.heShort = false;
            st.dShort = false;
            st.noCapsule = false;
            if (!gen.isIgnited()) {
                gen.setIgnitedDirectFromHook(true);
            }
            if (powerOn) {
                outEu = pushEnergyToPorts(gen, walls, SingularReactorStateSC.RATED);
            }
            if (st.phase != prevPhase) {
                for (var gp : walls.gravityCoils) {
                    BlockState gs = level.getBlockState(gp);
                    if (gs.hasProperty(BlockReactorPartSC.LIT) && !gs.getValue(BlockReactorPartSC.LIT)) {
                        level.setBlock(gp, gs.setValue(BlockReactorPartSC.LIT, true), 3);
                    }
                }
                gen.markDirtyAndSync();
            }
            return outEu;
        }

        switch (st.phase) {
            case SingularReactorStateSC.PHASE_CHARGE -> {
                if (ready && powerOn) {
                    long need = Math.min(SingularReactorStateSC.CHARGE_PER_TICK,
                            SingularReactorStateSC.IGNITION_EU - gen.getIgnitionEu());
                    for (var storage : walls.storages) {
                        if (need <= 0L) break;
                        long took = storage.extractForReactorIgnition(need);
                        if (took > 0L) {
                            gen.setIgnitionEuInternal(gen.getIgnitionEu() + took);
                            need -= took;
                        }
                    }
                    var inv = gen.getItemInventory();
                    if (gen.getIgnitionEu() >= SingularReactorStateSC.IGNITION_EU
                            && hasItemComponent(inv.getStackInSlot(0), SimpleComponentId.MATTER_CAPSULE)
                            && portAmountXv(walls, SCFluidId.LIQUID_HELIUM) >= SingularReactorStateSC.HE_START
                            && drainPortsXv(walls, SCFluidId.DEUTERIUM, SingularReactorStateSC.D_IGNITION, true)
                                    == SingularReactorStateSC.D_IGNITION) {
                        inv.extractItem(0, 1, false);
                        gen.setIgnitionEuInternal(gen.getIgnitionEu() - SingularReactorStateSC.IGNITION_EU);
                        st.phase = SingularReactorStateSC.PHASE_COMPRESS;
                        st.phaseTicks = SingularReactorStateSC.COMPRESS_TICKS;
                        st.heDebt = 0.0D;
                        level.playSound(null, c, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1.4F, 0.5F);
                    }
                }
            }
            case SingularReactorStateSC.PHASE_COMPRESS -> {
                if (!ready || !drainSingularHelium(gen, walls, st)) {
                    returnSingularCharge(walls);
                    endSingularHole(gen, st, SingularReactorStateSC.EVENT_SOFT);
                } else if (--st.phaseTicks <= 0) {
                    st.phase = SingularReactorStateSC.PHASE_RUN;
                    st.mass = SingularReactorStateSC.START_MASS;
                    st.capsuleLeft = 0.0D;
                    st.containment = 100.0F;
                    st.dDebt = 0.0D;
                    gen.setIgnitedDirectFromHook(true);
                    level.playSound(null, c, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.2F, 0.35F);
                }
            }
            case SingularReactorStateSC.PHASE_RUN -> {
                if (time % 20L == 0L) {
                    singularByProduct(gen, walls);
                }
                drainSingularHelium(gen, walls, st);
                drainSingularDeuterium(walls, st);
                feedSingularCapsule(gen, st);
                st.mass -= SingularReactorStateSC.evaporation(st.mass);
                if (st.mass < SingularReactorStateSC.EVAP_MASS) {
                    emitSingularBurst(level, c, st, SingularReactorStateSC.EVAP_LEVEL, SingularReactorStateSC.EVAP_RADIUS);
                    endSingularHole(gen, st, SingularReactorStateSC.EVENT_EVAP);
                    break;
                }
                if (time % 20L == 0L) {
                    st.containment = Math.clamp(
                            st.containment + SingularReactorStateSC.containmentDelta(st.heShort, st.dShort, ready, st.mass),
                            0.0F, 100.0F);
                    if (st.containment < SingularReactorStateSC.CONT_ARGON
                            && drainPortsXv(walls, SCFluidId.ARGON, SingularReactorStateSC.ARGON_STOP, true)
                                    == SingularReactorStateSC.ARGON_STOP) {
                        endSingularHole(gen, st, SingularReactorStateSC.EVENT_SOFT);
                        break;
                    }
                    if (st.containment <= 0.0F) {
                        st.phase = SingularReactorStateSC.PHASE_PULL;
                        st.phaseTicks = SingularReactorStateSC.PULL_TICKS;
                        gen.setIgnitedDirectFromHook(false);
                        level.playSound(null, c, SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 1.4F, 0.5F);
                        break;
                    }
                    if (!gen.hasRadShielding()) {
                        radiationReporter.report(level, c,
                                SingularReactorStateSC.radiationLevelFor(st.mass),
                                SingularReactorStateSC.radiationRadiusFor(st.mass));
                    }
                }
                if (powerOn) {
                    long produced = SingularReactorStateSC.outputFor(st.mass);
                    outEu = pushEnergyToPorts(gen, walls, produced);
                }
            }
            case SingularReactorStateSC.PHASE_DRAIN -> {
                drainSingularHelium(gen, walls, st);
                if (time % 20L == 0L) {
                    st.containment = Math.clamp(
                            st.containment + SingularReactorStateSC.containmentDelta(st.heShort, false, ready, SingularReactorStateSC.START_MASS),
                            0.0F, 100.0F);
                    if (st.containment < SingularReactorStateSC.CONT_ARGON
                            && drainPortsXv(walls, SCFluidId.ARGON, SingularReactorStateSC.ARGON_STOP, true)
                                    == SingularReactorStateSC.ARGON_STOP) {
                        endSingularHole(gen, st, SingularReactorStateSC.EVENT_SOFT);
                        break;
                    }
                    if (st.containment <= 0.0F) {
                        st.phase = SingularReactorStateSC.PHASE_PULL;
                        st.phaseTicks = SingularReactorStateSC.PULL_TICKS;
                        gen.setIgnitedDirectFromHook(false);
                        break;
                    }
                }
                st.phaseTicks--;
                st.mass = st.drainFrom * Math.max(0, st.phaseTicks) / (double) SingularReactorStateSC.DRAIN_TICKS;
                if (st.phaseTicks <= 0) {
                    returnSingularCharge(walls);
                    endSingularHole(gen, st, SingularReactorStateSC.EVENT_SOFT);
                } else if (powerOn) {
                    outEu = pushEnergyToPorts(gen, walls, SingularReactorStateSC.outputFor(st.mass));
                }
            }
            case SingularReactorStateSC.PHASE_PULL -> {
                pullEntitiesTowardSingular(level, c);
                if (time % 20L == 0L) {
                    radiationReporter.report(level, c, SingularReactorStateSC.PULL_LEVEL, SingularReactorStateSC.PULL_RADIUS);
                }
                if (--st.phaseTicks <= 0) {
                    emitSingularBurst(level, c, st, SingularReactorStateSC.EJECT_LEVEL, SingularReactorStateSC.EJECT_RADIUS);
                    knockGravityCoils(level, c, 2 + level.getRandom().nextInt(3)); // 2..4 gravity coils thrown
                    endSingularHole(gen, st, SingularReactorStateSC.EVENT_EJECT);
                }
            }
            default -> {}
        }

        if (st.phase != prevPhase) {
            boolean lit = st.isChamberLit();
            for (var gp : walls.gravityCoils) {
                BlockState gs = level.getBlockState(gp);
                if (gs.hasProperty(BlockReactorPartSC.LIT)
                        && gs.getValue(BlockReactorPartSC.LIT) != lit) {
                    level.setBlock(gp, gs.setValue(BlockReactorPartSC.LIT, lit), 3);
                }
            }
            gen.markDirtyAndSync();
        } else if (st.phase != SingularReactorStateSC.PHASE_IDLE) {
            long syncPeriod = (st.phase == SingularReactorStateSC.PHASE_RUN) ? 10L : 5L;
            if (time % syncPeriod == 0L) {
                gen.markDirtyAndSync();
            } else {
                gen.setChanged();
            }
        }
        return outEu;
    }
}
