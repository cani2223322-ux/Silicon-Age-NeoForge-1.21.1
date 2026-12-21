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

    private static final class Walls {
        final List<BlockEntityTankSC> tanks = new ArrayList<>(8);
        final List<BlockEntityEnergyStorageSC> storages = new ArrayList<>(4);
        final List<DataPortBlockEntity> dataPorts = new ArrayList<>(4);
        final List<CapsulePortBlockEntity> capsulePorts = new ArrayList<>(4);
        final List<BlockPos> gravityCoils = new ArrayList<>(16);
    }

    private MultiblockReactorsSC() {}

    public static void installHooks() {
        BlockEntityGeneratorSC.multiblockValidator = MultiblockReactorsSC::validate;
        BlockEntityGeneratorSC.singularReactorTicker = MultiblockReactorsSC::tickSingular;
        BlockEntityGeneratorSC.tokamakXvTicker = MultiblockReactorsSC::tickTokamakXv;
        BlockEntityGeneratorSC.tokamakXvManualStopper = MultiblockReactorsSC::manualSoftStopXv;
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

    private static boolean validStorage(BlockEntityEnergyStorageSC storage) {
        return storage.outputTier().ordinal() >= Tier.IV.ordinal()
                && !BuiltInRegistries.BLOCK.getKey(storage.getBlockState().getBlock())
                        .getPath().startsWith("charge_pad_");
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
            return validateTokamakXv(level, gen);
        }

        boolean singular = type == GeneratorType.SINGULAR_REACTOR;
        if (!singular) return true;
        if (!level.isAreaLoaded(c, 3)) return false;

        int height = 2;
        boolean lit = gen.isIgnited() && gen.isEffectivePowerOn();
        boolean permitted = true;
        Walls walls = new Walls();

        for (int y = -height; y <= height; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;

                    BlockPos p = c.offset(x, y, z);
                    BlockState state = level.getBlockState(p);
                    int distance = Math.max(Math.abs(x), Math.abs(z));
                    boolean cap = Math.abs(y) == height;

                    if (cap || distance == 3) {
                        if (isLeadShell(level, p)) {
                            if (part(state, PartKind.DATA_PORT)) {
                                if (!(level.getBlockEntity(p)
                                        instanceof DataPortBlockEntity port)) return false;
                                walls.dataPorts.add(port);
                                if (!gen.isIgnited()
                                        && port.getMode() == DataPortBlockEntity.MODE_PERMIT
                                        && !level.hasNeighborSignal(p)) permitted = false;
                            }
                            continue;
                        }
                        if (cap) return false;

                        var be = level.getBlockEntity(p);
                        if (part(state, PartKind.CAPSULE_PORT)
                                && be instanceof CapsulePortBlockEntity port) {
                            walls.capsulePorts.add(port);
                        } else if (be instanceof BlockEntityTankSC tank) {
                            if (walls.tanks.size() >= 8) return false;
                            walls.tanks.add(tank);
                        } else if (be instanceof BlockEntityEnergyStorageSC storage
                                && validStorage(storage)) {
                            if (walls.storages.size() >= 4) return false;
                            walls.storages.add(storage);
                        } else {
                            return false;
                        }
                        continue;
                    }

                    if (Math.abs(y) == 1 && distance == 1) {
                        if (!part(state, PartKind.GRAVITY_COIL)) return false;
                        walls.gravityCoils.add(p);
                    } else if (!state.isAir()) {
                        return false;
                    }
                }
            }
        }

        if (!permitted) return false;
        if (!level.isClientSide) {
            for (var dp : walls.dataPorts) dp.bind(c);
            for (var cp : walls.capsulePorts) cp.bind(c);
            for (var gp : walls.gravityCoils) {
                BlockState gs = level.getBlockState(gp);
                if (gs.hasProperty(BlockReactorPartSC.LIT)
                        && gs.getValue(BlockReactorPartSC.LIT) != lit) {
                    level.setBlock(gp, gs.setValue(BlockReactorPartSC.LIT, lit), 3);
                }
            }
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
                        if (validStorage(storage)) {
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
        if (!level.isAreaLoaded(c, 3)) return false;

        Walls walls = scanTokamakXvWalls(level, c, gen);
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
        int voltage = gen.outputTier().getVoltage();
        long remaining = eu;
        for (var storage : walls.storages) {
            if (remaining <= 0L) break;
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
        Walls walls = scanTokamakXvWalls(level, c, gen);
        boolean ready = gen.isStructureValid();

        // 1. Not ignited: cool down, draw ignition EU from port storages, auto-ignite once ready!
        if (!gen.isIgnited()) {
            gen.setHeatInternal(gen.getHeat() - 5);
            if (!ready || gen.getXvEvent() != BlockEntityGeneratorSC.EVENT_NONE) {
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
        long delivered = pushEnergyToPorts(gen, walls, produced);
        // If all port storages + internal buffer are completely full, throttle gently
        if (delivered <= 0L) {
            gen.setRampInternal(Math.max(BlockEntityGeneratorSC.RAMP_FULL / 10, newRamp - 3));
        }
        return delivered;
    }

    // ------------------------------------------------------------------ #9 Singular Reactor (SV, 7x5x7)

    private static Walls singularWalls(ServerLevel level, BlockPos c) {
        Walls walls = new Walls();
        for (int y = -1; y <= 1; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (Math.abs(x) != 3 && Math.abs(z) != 3) continue;
                    var be = level.getBlockEntity(c.offset(x, y, z));
                    if (be instanceof BlockEntityTankSC tank && walls.tanks.size() < 8) {
                        walls.tanks.add(tank);
                    } else if (be instanceof BlockEntityEnergyStorageSC storage
                            && walls.storages.size() < 4 && validStorage(storage)) {
                        walls.storages.add(storage);
                    }
                }
            }
        }
        return walls;
    }

    private static void pushEnergy(BlockEntityGeneratorSC gen,
                                   List<BlockEntityEnergyStorageSC> storages) {
        int voltage = gen.outputTier().getVoltage();
        for (var storage : storages) {
            long send = Math.min(gen.energyStored, (long) voltage);
            if (send <= 0) break;
            long accepted = storage.receiveEnergy(null, voltage, send, false);
            if (accepted > 0) gen.consumeEnergyInternal(Math.min(send, accepted));
        }
    }

    private static void transfer(FluidTank from, FluidTank to, Fluid fluid) {
        if (from.isEmpty() || from.getFluid().getFluid() != fluid) return;
        int amount = to.fill(from.getFluid().copy(), FluidAction.SIMULATE);
        if (amount <= 0) return;

        FluidStack drained = from.drain(amount, FluidAction.EXECUTE);
        if (drained.isEmpty()) return;
        int filled = to.fill(drained.copy(), FluidAction.EXECUTE);
        if (filled < drained.getAmount()) {
            from.fill(drained.copyWithAmount(drained.getAmount() - filled),
                    FluidAction.EXECUTE);
        }
    }

    public static double getSingularMass(BlockEntityGeneratorSC gen) {
        var data = gen.getPersistentData();
        return data.contains("scSingMass") ? data.getDouble("scSingMass") : 0.50;
    }

    public static long tickSingular(ServerLevel level, BlockEntityGeneratorSC gen) {
        BlockPos c = gen.getBlockPos();
        if (!gen.isIgnited() || !gen.isStructureValid() || !gen.isEffectivePowerOn()
                || !level.isAreaLoaded(c, 3)) return 0L;

        var data = gen.getPersistentData();
        double mass = data.contains("scSingMass") ? data.getDouble("scSingMass") : 0.50;
        int capsuleTicks = data.getInt("scSingTicks");

        Walls walls = singularWalls(level, c);
        Fluid helium = SCFluids.source(SCFluidId.LIQUID_HELIUM).get();
        FluidTank fuel = gen.getFuelTankA();

        for (var wall : walls.tanks) {
            if (fuel.getFluidAmount() >= fuel.getCapacity()) break;
            transfer(wall.getTank(), fuel, helium);
        }

        if (fuel.getFluidAmount() < 2 || fuel.getFluid().getFluid() != helium) return 0L;

        if (capsuleTicks <= 0) {
            var inventory = gen.getItemInventory();
            if (inventory.getStackInSlot(0).is(
                    SCContent1.component(SimpleComponentId.MATTER_CAPSULE).get())) {
                if (inventory.extractItem(0, 1, false).isEmpty()) return 0L;
                capsuleTicks = 1200;
                mass = Math.min(0.90, mass + 0.10);
            } else if (mass <= 0.10) {
                data.remove("scSingMass");
                data.remove("scSingTicks");
                gen.setIgnitedForTest(false);
                return 0L;
            }
        }

        fuel.drain(2, FluidAction.EXECUTE);
        capsuleTicks--;
        mass = Math.max(0.05, mass
                - (0.10 / 9000.0) * (0.55 / Math.max(0.05, mass)));
        data.putDouble("scSingMass", mass);
        data.putInt("scSingTicks", capsuleTicks);
        gen.setChanged();

        double factor = mass < 0.20 ? 1.5 : mass < 0.40 ? 1.2 : mass <= 0.70 ? 1.0 : 0.6;

        if (level.getGameTime() % 20 == 0) {
            Fluid matter = SCFluids.source(SCFluidId.SINGULAR_MATTER).get();
            FluidTank output = gen.getOutputTank();
            output.fill(new FluidStack(matter, 1), FluidAction.EXECUTE);

            for (var wall : walls.tanks) {
                if (output.isEmpty()) break;
                FluidTank target = wall.getTank();
                if (!target.isEmpty() && target.getFluid().getFluid() == matter) {
                    transfer(output, target, matter);
                }
            }
            radiationReporter.report(level, c, mass < 0.20 ? 16.0F : 9.0F, 20);
        }

        pushEnergy(gen, walls.storages);
        return Math.round(GeneratorType.SINGULAR_REACTOR.euPerTick() * factor);
    }
}
