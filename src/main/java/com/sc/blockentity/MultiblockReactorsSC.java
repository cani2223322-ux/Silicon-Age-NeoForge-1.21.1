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
import com.sc.material.SimpleComponentId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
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

        boolean singular = type == GeneratorType.SINGULAR_REACTOR;
        if (!singular && type != GeneratorType.TOKAMAK_XV) return true;
        if (!level.isAreaLoaded(c, 3)) return false;

        int height = singular ? 2 : 1;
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
                        if (singular && part(state, PartKind.CAPSULE_PORT)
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

                    if (!singular) {
                        if (!part(state, PartKind.TOKAMAK_COIL)) return false;
                    } else if (Math.abs(y) == 1 && distance == 1) {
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
        if (!singular && level instanceof ServerLevel sl && gen.isIgnited()
                && sl.getGameTime() % 20 == 0) {
            radiationReporter.report(sl, c, 12.0F, 20);
            pushEnergy(gen, walls.storages);
        }
        return true;
    }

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
