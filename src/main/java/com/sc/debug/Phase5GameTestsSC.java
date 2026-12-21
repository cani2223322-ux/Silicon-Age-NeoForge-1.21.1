package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFarmSC.FarmBlockEntity;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.LinkResult;
import com.sc.block.BlockQuarrySC.QuarryBlockEntity;
import com.sc.block.BlockReactorPartSC;
import com.sc.block.BlockReactorPartSC.CapsulePortBlockEntity;
import com.sc.block.BlockReplicatorSC.ReplicatorBlockEntity;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.*;
import com.sc.item.ItemSingularCellSC;
import com.sc.item.QuarryItemsSC.ItemAreaCardSC;
import com.sc.item.QuarryItemsSC.ItemOreLensSC;
import com.sc.machine.*;
import com.sc.material.SimpleComponentId;
import com.sc.radiation.RadiationSC;
import com.sc.worldgen.OreEntry;
import java.lang.reflect.Modifier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static com.sc.block.BlockReplicatorSC.ReplicatorBlockEntity.*;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase5GameTestsSC {
    private Phase5GameTestsSC() {}

    // Read-only: сборка не запускалась. Не переданные контракты требуют сверки.
    private static void check(GameTestHelper h, boolean ok, String message) {
        h.assertTrue(ok, message);
    }

    private static <T> T place(GameTestHelper h, BlockPos p, Block block, Class<T> type) {
        h.setBlock(p, block);
        return type.cast(h.getLevel().getBlockEntity(h.absolutePos(p)));
    }

    private static void put(GameTestHelper h, IItemHandler inv, int slot, ItemStack stack) {
        check(h, inv.insertItem(slot, stack, false).isEmpty(), "Rejected slot " + slot);
    }

    private static boolean contains(IItemHandler inv, int from, int to, String path) {
        for (int i = from; i < to; i++) {
            var s = inv.getStackInSlot(i);
            if (!s.isEmpty() && (path == null ||
                    BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals(path))) return true;
        }
        return false;
    }

    private static void registered(GameTestHelper h, Object value, String name) {
        if (value instanceof Block b) {
            var id = BuiltInRegistries.BLOCK.getKey(b);
            check(h, b != Blocks.AIR && id.getNamespace().equals(SiliconAgeMod.MODID)
                    && BuiltInRegistries.BLOCK.get(id) == b, "Missing block " + name);
        } else if (value instanceof Item i) {
            var id = BuiltInRegistries.ITEM.getKey(i);
            check(h, i != Items.AIR && id.getNamespace().equals(SiliconAgeMod.MODID)
                    && BuiltInRegistries.ITEM.get(id) == i, "Missing item " + name);
        } else h.fail("Unexpected registry value " + name);
    }

    private static Object invoke(Object target, String name, Object... args) {
        Class<?> type = target instanceof Class<?> c ? c : target.getClass();
        for (var m : type.getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length) continue;
            try {
                return m.invoke(target instanceof Class<?> ? null : target, args);
            } catch (IllegalArgumentException ignored) {
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(type.getName() + "." + name, e);
            }
        }
        throw new AssertionError("Missing method " + type.getName() + "." + name);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void tick(ServerLevel level, BlockEntity be, int count) {
        for (int i = 0; i < count; i++) {
            var state = level.getBlockState(be.getBlockPos());
            BlockEntityTicker ticker = state.getTicker(level, be.getType());
            if (ticker == null) throw new AssertionError("No ticker for " + state);
            ticker.tick(level, be.getBlockPos(), state, be);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void phase5RegistryAndHandbookCoverage(GameTestHelper h) {
        int blocks = 0, items = 0;
        try {
            for (var f : SCContent5.class.getFields()) {
                if (!Modifier.isStatic(f.getModifiers()) || !(f.get(null) instanceof Supplier<?> s))
                    continue;
                Object value = s.get();
                if (value instanceof Block) blocks++;
                else if (value instanceof Item) items++;
                else continue;
                registered(h, value, f.getName());
            }
            check(h, blocks == 15, "Expected 15 Phase 5 blocks, got " + blocks);
            check(h, items > 0, "No standalone Phase 5 items");
            registered(h, SCContent5.LEAD_HELMET.get(), "lead_helmet");
            registered(h, SCContent5.ORE_LENS.get(), "ore_lens");
            check(h, QuarryModuleKind.values().length == 25, "Expected 25 modules");
            check(h, DrillHeadKind.values().length == 5, "Expected 5 drill heads");
            for (var k : QuarryModuleKind.values())
                registered(h, SCContent5.QUARRY_MODULES.get(k).get(), k.name());
            for (var k : DrillHeadKind.values())
                registered(h, SCContent5.DRILL_HEADS.get(k).get(), k.name());
            var missing = com.sc.registry.SCBookLinks.findUnboundRegisteredContent();
            check(h, missing.isEmpty(), "Unbound handbook content " + missing);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void tokamakAndSingularReactorMultiblocksGenerateAndProduceMatter(GameTestHelper h) {
        var t = new BlockPos(2, 7, 2);
        var tok = place(h, t, SCContent4.generatorBlock(GeneratorType.TOKAMAK).get(),
                BlockEntityGeneratorSC.class);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            if (x != 0 || z != 0) h.setBlock(t.offset(x, 0, z), SCContent5.TOKAMAK_COIL.get());
        put(h, tok.getItemInventory(), 0, new ItemStack(
                SCContent1.component(SimpleComponentId.DEUTERIUM_CELL).get()));
        put(h, tok.getItemInventory(), 1, new ItemStack(
                SCContent1.component(SimpleComponentId.LI_BLANKET_MODULE).get()));
        tok.setPowerOn(true);
        tok.setIgnitedForTest(true);
        var c = new BlockPos(3, 3, 3);
        for (int y = -2; y <= 2; y++) for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                int d = Math.max(Math.abs(x), Math.abs(z));
                h.setBlock(c.offset(x, y, z), Math.abs(y) == 2 || d == 3
                        ? SCContent1.LEAD_BLOCK.get() : Math.abs(y) == 1 && d == 1
                        ? SCContent5.GRAVITY_COIL.get() : Blocks.AIR);
            }
        var port = place(h, c.offset(3, 0, 0), SCContent5.CAPSULE_PORT.get(),
                CapsulePortBlockEntity.class);
        var gen = place(h, c, SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get(),
                BlockEntityGeneratorSC.class);
        check(h, gen.getFuelTankA().fill(new FluidStack(
                SCFluids.source(SCFluidId.LIQUID_HELIUM).get(), 4000), FluidAction.EXECUTE)
                == 4000, "Helium rejected");
        check(h, com.sc.blockentity.MultiblockReactorsSC.validate(gen), "Invalid singular shell");
        put(h, port.getItemHandler(), 0, new ItemStack(
                SCContent1.component(SimpleComponentId.MATTER_CAPSULE).get()));
        gen.setPowerOn(true);
        gen.setIgnitedForTest(true);
        h.runAfterDelay(25, () -> {
            check(h, tok.isStructureValid(), "Invalid tokamak");
            check(h, ((Number) invoke(tok, "getLastOutputEu")).longValue() > 0, "No tokamak EU");
            check(h, gen.isStructureValid(), "Invalid singular reactor");
            check(h, ((Number) invoke(gen, "getLastOutputEu")).longValue() >= 131_072L, "Low EU");
            check(h, h.getBlockState(c.offset(1, 1, 0)).getValue(BlockReactorPartSC.LIT), "Dark coil");
            var out = gen.getOutputTank().getFluid();
            check(h, !out.isEmpty() && out.getFluid() == SCFluids.source(
                    SCFluidId.SINGULAR_MATTER).get(), "No singular matter");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void radiationLeadShieldingProtectorAndShowerDecontamination(GameTestHelper h) {
        var l = h.getLevel();
        var a = new BlockPos(1, 3, 1);
        var p = h.absolutePos(a);
        for (int i = 1; i <= 2; i++) h.setBlock(a.east(i), Blocks.AIR);
        var end = h.absolutePos(a.east(3));
        Supplier<Float> pass = () -> RadiationSC.through(l, p.getX() + .5, p.getY() + .5,
                p.getZ() + .5, end.getX() + .5, end.getY() + .5, end.getZ() + .5);
        check(h, pass.get() == 1F, "Air attenuation");
        for (int i = 1; i <= 2; i++) h.setBlock(a.east(i), SCContent1.LEAD_BLOCK.get());
        check(h, pass.get() <= .001F, "Lead shielding failed");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        RadiationSC.setDose(player, 50F);
        var drug = SCContent5.RADIOPROTECTOR.get();
        drug.finishUsingItem(new ItemStack(drug), l, player);
        check(h, RadiationSC.doseOf(player) == 20F, "Incorrect radioprotector dose");
        var shower = place(h, new BlockPos(2, 1, 2), SCContent5.SHOWER.get(), BlockEntityEnergyBase.class);
        var tank = (FluidTank) invoke(shower, "getWaterTank");
        check(h, tank.fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE) == 4000, "Water");
        shower.setEnergyStoredDirect(10_000L);
        shower.setPowerOn(true);
        var q = shower.getBlockPos();
        player.setPos(q.getX() + .5, q.getY() + 1, q.getZ() + .5);
        check(h, l.addFreshEntity(player), "Mock player not added");
        h.runAfterDelay(25, () -> {
            float dose = RadiationSC.doseOf(player);
            player.discard();
            check(h, tank.getFluidAmount() < 4000 && dose < 20F, "Shower inactive");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void forceFieldClusterAndReplicatorAntiDupeScanAndClone(GameTestHelper h) {
        var l = h.getLevel();
        var a = place(h, new BlockPos(1, 1, 1), SCContent5.FIELD_GENERATOR.get(), FieldGeneratorBlockEntity.class);
        var b = place(h, new BlockPos(5, 1, 1), SCContent5.FIELD_GENERATOR.get(), FieldGeneratorBlockEntity.class);
        check(h, FieldGeneratorBlockEntity.linkNodes(l, a.getBlockPos(), b.getBlockPos(), null) == LinkResult.LINKED, "Link");
        a.setPowerOn(true);
        b.setPowerOn(true);
        a.setEnergyStoredDirect(100_000L);
        tick(l, a, 2);
        check(h, a.isFieldActive() && a.getActiveClusterNodes().size() == 2, "Inactive cluster");
        check(h, FieldGeneratorBlockEntity.isBlockProtectedFromExplosion(l, a.getBlockPos().east(), 200), "Explosion");
        var r = place(h, new BlockPos(3, 1, 4), SCContent5.REPLICATOR.get(), ReplicatorBlockEntity.class);
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        pick.setDamageValue(1);
        var diamond = new ItemStack(Items.DIAMOND);
        var named = diamond.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("QA"));
        check(h, !ReplicatorCatalogSC.canScan(pick) && !ReplicatorCatalogSC.canScan(named)
                && ReplicatorCatalogSC.canScan(diamond), "Scan whitelist");
        var inv = r.getItemInventory();
        put(h, inv, SLOT_SCAN, diamond);
        put(h, inv, SLOT_CELL_IN, ItemSingularCellSC.filled(SCContent5.SINGULAR_MATTER_CELL.get(), 1000));
        put(h, inv, SLOT_CHIP, new ItemStack(SCContent5.REPLICATOR_CHIP.get()));
        var blank = inv.getStackInSlot(SLOT_CHIP).copy();
        r.getMatterTank().fill(new FluidStack(SCFluids.source(SCFluidId.SINGULAR_MATTER).get(), 3000), FluidAction.EXECUTE);
        r.setPowerOn(true);
        r.setEnergyStoredDirect(50_000_000L);
        check(h, r.startScan(), "Scan rejected");
        tick(l, r, r.getTotalTicks());
        check(h, !r.isScanning() && r.getPatterns().contains(ReplicatorCatalogSC.keyOf(new ItemStack(Items.DIAMOND)))
                && inv.getStackInSlot(SLOT_SCAN).isEmpty() && r.getMatterTank().getFluidAmount() == 4000, "Scan failed");
        check(h, !ItemStack.isSameItemSameComponents(blank, inv.getStackInSlot(SLOT_CHIP)), "Chip unchanged");
        r.setRunMode(MODE_SINGLE);
        tick(l, r, 1);
        check(h, r.isReplicating(), "Clone rejected");
        tick(l, r, r.getTotalTicks());
        var out = inv.getStackInSlot(SLOT_OUTPUT);
        check(h, out.is(Items.DIAMOND) && out.getCount() == 1 && r.getRunMode() == MODE_STOP, "Clone count");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void autofarmQuarryToMinYAndExoRigOreLens(GameTestHelper h) {
        var l = h.getLevel();
        var f = place(h, new BlockPos(1, 2, 1), SCContent5.AUTOFARM.get(), FarmBlockEntity.class);
        f.setPowerOn(true);
        f.setEnergyStoredDirect(10_000L);
        f.getWaterTank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        h.setBlock(new BlockPos(1, 1, 1), Blocks.WATER);
        h.setBlock(new BlockPos(2, 1, 1), Blocks.FARMLAND);
        h.setBlock(new BlockPos(2, 2, 1), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        var q = place(h, new BlockPos(4, 6, 1), SCContent5.QUARRY_LV.get(), QuarryBlockEntity.class);
        var inv = q.getItemInventory();
        put(h, inv, 45, new ItemStack(SCContent5.DRILL_HEADS.get(DrillHeadKind.DIAMOND).get()));
        put(h, inv, 27, new ItemStack(SCContent5.QUARRY_MODULES.get(QuarryModuleKind.CRUSH).get()));
        var lo = new BlockPos(3, 4, 1);
        var hi = lo.offset(1, 1, 1);
        for (var p : BlockPos.betweenClosed(lo, hi)) h.setBlock(p, Blocks.AIR);
        h.setBlock(lo.above(), SCContent0.CHALCOPYRITE_ORE.get());
        put(h, inv, 47, (ItemStack) invoke(ItemAreaCardSC.class, "createWithArea",
                SCContent5.AREA_CARD.get(), l.dimension(), h.absolutePos(lo), h.absolutePos(hi)));
        q.setPowerOn(true);
        q.setEnergyStoredDirect(100_000L);
        var exo = place(h, new BlockPos(4, 6, 4), SCContent5.QUARRY_XV.get(), QuarryBlockEntity.class);
        put(h, exo.getItemInventory(), 48, ItemOreLensSC.ofBlock(SCContent5.ORE_LENS.get(),
                SCContent1.stoneOre(OreEntry.ILMENITE).get()));
        exo.setPowerOn(true);
        exo.setEnergyStoredDirect(20_000_000L);
        h.runAfterDelay(25, () -> {
            check(h, contains(f.getItemInventory(), 6, 15, "wheat"), "No wheat");
            check(h, exo.getMinedCount() >= 1 && contains(exo.getItemInventory(), 0, 27, null), "No Exo haul");
            for (int i = 0; i < 200 && !q.isDone(); i++) q.serverTick(l);
            check(h, q.getMinedCount() == 1 && contains(inv, 0, 27, "crushed_ore_copper"), "Copper crushing");
            check(h, q.getBottomY() == l.getMinBuildHeight(), "Default bottom Y " + q.getBottomY());
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void tokamakQvCanonRingIgnitionModulesOverheatRadAndLit(GameTestHelper h) {
        var level = h.getLevel();
        var center = new BlockPos(2, 3, 2);
        var tok = place(h, center, SCContent4.generatorBlock(GeneratorType.TOKAMAK).get(),
                BlockEntityGeneratorSC.class);

        // 1. Standard #1: starts powered OFF
        check(h, !tok.isPowerOn(), "Tokamak QV must start powered OFF");

        // 2. Module acceptance rules (Standard 7.15 + 1.7.10 canon: no TANK_EXTENSION, accepts OVERDRIVE/ECONOMIZER/RAD_SHIELDING/TRANSFORMER/ENERGY_STORAGE)
        check(h, !tok.canAcceptUpgrade(com.sc.machine.UpgradeType.TANK_EXTENSION), "Tokamak must reject TANK_EXTENSION");
        check(h, tok.canAcceptUpgrade(com.sc.machine.UpgradeType.OVERDRIVE)
                        && tok.canAcceptUpgrade(com.sc.machine.UpgradeType.ECONOMIZER)
                        && tok.canAcceptUpgrade(com.sc.machine.UpgradeType.RAD_SHIELDING)
                        && tok.canAcceptUpgrade(com.sc.machine.UpgradeType.TRANSFORMER)
                        && tok.canAcceptUpgrade(com.sc.machine.UpgradeType.ENERGY_STORAGE),
                "Tokamak must accept OVERDRIVE, ECONOMIZER, RAD_SHIELDING, TRANSFORMER, ENERGY_STORAGE");

        // 3. Incomplete ring (7/8 coils): mask has 7 bits, not formed, cannot ignite even with 10M EU
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx == 0 && dz == 0) || (dx == 1 && dz == 1)) continue;
                h.setBlock(center.offset(dx, 0, dz), SCContent5.TOKAMAK_COIL.get());
            }
        }
        tok.setPowerOn(true);
        tok.serverTick();
        check(h, !tok.isStructureValid() && Integer.bitCount(tok.getTokamakMask()) == 7,
                "Expected 7/8 coil mask, got " + Integer.toBinaryString(tok.getTokamakMask()));

        // Charge full 10M EU ignition while ring is open -> charge kept, NOT ignited
        long accepted = tok.receiveEnergy(null, com.sc.energy.Tier.QV.getVoltage(),
                GeneratorType.TOKAMAK.ignitionThreshold(), false);
        check(h, accepted == GeneratorType.TOKAMAK.ignitionThreshold() && !tok.isIgnited(),
                "Tokamak must store 10M ignition EU without igniting on open ring");

        // 4. Complete 3x1x3 ring (8/8 coils) without blanket -> still not ignited
        h.setBlock(center.offset(1, 0, 1), SCContent5.TOKAMAK_COIL.get());
        tok.serverTick();
        check(h, tok.isStructureValid() && tok.getTokamakMask() == 0xFF && !tok.isIgnited(),
                "Tokamak with 8/8 ring but no blanket must wait for blanket");

        // 5. Feed Deuterium Cell + Li-Blanket Module -> ignites, consumes blanket, produces EU, lights all 8 coils
        put(h, tok.getItemInventory(), 0, new ItemStack(
                SCContent1.component(SimpleComponentId.DEUTERIUM_CELL).get(), 2));
        put(h, tok.getItemInventory(), 1, new ItemStack(
                SCContent1.component(SimpleComponentId.LI_BLANKET_MODULE).get(), 1));
        for (int t = 0; t < 20; t++) tok.serverTick();
        check(h, tok.isIgnited() && tok.getLastOutputEu() > 0L && tok.getModuleLifeRemaining() > 0
                        && tok.getItemInventory().getStackInSlot(1).isEmpty(),
                "Tokamak failed to ignite and consume blanket on 8/8 ring");
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                check(h, h.getBlockState(center.offset(dx, 0, dz)).getValue(BlockReactorPartSC.LIT),
                        "Coil at " + dx + "," + dz + " must be LIT while Tokamak runs");
            }
        }

        // 6. Client sync tag carries Ignited, StructureValid, TokamakMask for 3D crown renderer
        var syncTag = tok.getUpdateTag(level.registryAccess());
        check(h, syncTag.getBoolean("Ignited") && syncTag.getBoolean("StructureValid")
                        && syncTag.getInt("TokamakMask") == 0xFF,
                "Tokamak sync tag missing client 3D renderer state");

        // 6a. Physical collision above formed Tokamak core (solenoid) & coils (upper magnetic yokes) prevents walking through
        BlockPos absCenter = h.absolutePos(center);
        BlockPos absEastCoil = h.absolutePos(center.offset(1, 0, 0));
        var coreCol = level.getBlockState(absCenter).getCollisionShape(level, absCenter);
        var coilCol = level.getBlockState(absEastCoil).getCollisionShape(level, absEastCoil);
        check(h, coreCol.max(net.minecraft.core.Direction.Axis.Y) > 2.2D,
                "Formed Tokamak central solenoid must block walking through above core, maxY=" + coreCol.max(net.minecraft.core.Direction.Axis.Y));
        check(h, coilCol.max(net.minecraft.core.Direction.Axis.Y) > 2.0D,
                "Formed Tokamak Coil upper yoke must block walking through above coil, maxY=" + coilCol.max(net.minecraft.core.Direction.Axis.Y));
        var playerAboveCore = new net.minecraft.world.phys.AABB(
                absCenter.getX() + 0.2, absCenter.getY() + 1.1, absCenter.getZ() + 0.2,
                absCenter.getX() + 0.8, absCenter.getY() + 2.9, absCenter.getZ() + 0.8);
        var playerAboveCoil = new net.minecraft.world.phys.AABB(
                absEastCoil.getX() + 0.2, absEastCoil.getY() + 1.1, absEastCoil.getZ() + 0.2,
                absEastCoil.getX() + 0.8, absEastCoil.getY() + 2.9, absEastCoil.getZ() + 0.8);
        check(h, level.getBlockCollisions(null, playerAboveCore).iterator().hasNext(),
                "Engine BlockCollisions must block entity walking through Tokamak solenoid at Y+1");
        check(h, level.getBlockCollisions(null, playerAboveCoil).iterator().hasNext(),
                "Engine BlockCollisions must block entity walking through Tokamak upper coil yoke at Y+1");

        // 6b. Side/bottom coil proxy: QV cable visually connects to outer Tokamak Coil face, transfers EU out to storage, and item handler accepts deuterium
        BlockPos eastCoil = center.offset(1, 0, 0);
        BlockPos cablePos = center.offset(2, 0, 0);
        BlockPos storePos = center.offset(3, 0, 0);
        var qvCable = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                com.sc.SiliconAgeMod.id("cable_quantum"));
        var qvStoreBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                com.sc.SiliconAgeMod.id("energy_storage_qv"));
        h.setBlock(cablePos, qvCable);
        var store = place(h, storePos, qvStoreBlock, com.sc.blockentity.BlockEntityEnergyStorageSC.class);
        store.setPowerOn(true);
        // Trigger neighbor connection refresh & network tick
        BlockPos absCable = h.absolutePos(cablePos);
        BlockPos absCoil = h.absolutePos(eastCoil);
        level.updateNeighborsAt(absCoil, SCContent5.TOKAMAK_COIL.get());
        level.updateNeighborsAt(absCable, qvCable);
        check(h, h.getBlockState(cablePos).getValue(com.sc.block.BlockCableSC.WEST),
                "QV cable must visually connect to outer side of Tokamak Coil");
        check(h, level.getCapability(com.sc.capability.SCCapabilities.EU_BLOCK, absCoil, net.minecraft.core.Direction.UP) == null,
                "Top face of Tokamak Coil must NOT connect cables (reserved for 3D magnetic crown)");
        var coilItemCap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                absCoil, net.minecraft.core.Direction.EAST);
        check(h, coilItemCap != null && coilItemCap.isItemValid(0, new ItemStack(
                        SCContent1.component(SimpleComponentId.DEUTERIUM_CELL).get())),
                "Outer side of Tokamak Coil must expose ItemHandler proxy to Tokamak");
        com.sc.energy.EnergyNetSC.instance().invalidate(level);
        tok.setEnergyStoredDirect(100_000L);
        h.runAfterDelay(5, () -> {
            check(h, store.getEnergyStored() > 0L,
                    "Tokamak must deliver EU to storage through cable attached to Tokamak Coil");
            h.setBlock(cablePos, Blocks.AIR);
            h.setBlock(storePos, Blocks.AIR);

            // 7. OVERDRIVE increases output & runningHeat; RAD_SHIELDING raises runningHeat and suppresses radiation
            long baseRated = tok.getRatedOutputEu();
            int baseNormHeat = tok.runningHeat(600);
            tok.getUpgradeInventory().setStackInSlot(0, new ItemStack(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            com.sc.SiliconAgeMod.id("upgrade_overdrive")), 2));
            tok.getUpgradeInventory().setStackInSlot(1, new ItemStack(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            com.sc.SiliconAgeMod.id("upgrade_rad_shielding")), 1));
            check(h, tok.getRatedOutputEu() > baseRated && tok.runningHeat(600) > baseNormHeat
                            && tok.hasRadShielding(),
                    "OVERDRIVE / RAD_SHIELDING did not apply to Tokamak");

            // 8. Full buffer overheating at full ramp (with 2x OVERDRIVE + RAD_SHIELDING: runningHeat=900) softly shuts down with coolingDown = true (no blast)
            for (int t = 0; t < 950; t++) {
                tok.setEnergyStoredDirect(0L);
                tok.serverTick();
            }
            int heatBeforeFull = tok.getHeat();
            check(h, heatBeforeFull >= 850 && tok.getRamp() == BlockEntityGeneratorSC.RAMP_FULL,
                    "Tokamak heat/ramp did not reach full load: heat=" + heatBeforeFull + ", ramp=" + tok.getRamp());
            tok.setEnergyStoredDirect(tok.getMaxEnergyStored());
            int fullTicks = 0;
            while (tok.isIgnited() && fullTicks < 600) {
                tok.setEnergyStoredDirect(tok.getMaxEnergyStored());
                tok.serverTick();
                fullTicks++;
            }
            check(h, !tok.isIgnited() && tok.isCoolingDown(),
                    "Full buffer must trigger soft overheat shutdown with coolingDown=true (heat=" + tok.getHeat() + ")");

            // 9. Power OFF -> all 8 coils extinguish (LIT = false)
            tok.setPowerOn(false);
            tok.serverTick();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    check(h, !h.getBlockState(center.offset(dx, 0, dz)).getValue(BlockReactorPartSC.LIT),
                            "Coil at " + dx + "," + dz + " must turn OFF when Tokamak stops");
                }
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void tokamakXvCanon7x3x7PortsIgnitionArgonDisruptionAndCollision(GameTestHelper h) {
        var level = h.getLevel();
        var center = new BlockPos(4, 3, 4);
        var lead = SCContent1.LEAD_BLOCK.get();
        var glass = SCContent1.LEAD_GLASS.get();
        var coil = SCContent5.TOKAMAK_COIL.get();
        var tankBlock = SCContent3.EXTRA_TANKS.get(com.sc.block.BlockTankSC.TankTier.SUPERCONDUCTOR).get();

        // Build complete 7x3x7 Tokamak XV shell + 24 inner coils
        for (int y = -1; y <= 1; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    BlockPos p = center.offset(x, y, z);
                    int d = Math.max(Math.abs(x), Math.abs(z));
                    if (Math.abs(y) == 1 || d == 3) {
                        boolean win = y == 0 && z == -3 && Math.abs(x) <= 1;
                        h.setBlock(p, win ? glass : lead);
                    } else {
                        h.setBlock(p, coil);
                    }
                }
            }
        }
        // Wall ports: 4 gas tanks (He, H2, Ar, D) + 1 SV Energy Storage + 1 Data Port
        var heTank = place(h, center.offset(-3, 0, -2), tankBlock, com.sc.blockentity.BlockEntityTankSC.class);
        var h2Tank = place(h, center.offset(-3, 0, 2), tankBlock, com.sc.blockentity.BlockEntityTankSC.class);
        var arTank = place(h, center.offset(3, 0, -2), tankBlock, com.sc.blockentity.BlockEntityTankSC.class);
        var dTank = place(h, center.offset(3, 0, 2), tankBlock, com.sc.blockentity.BlockEntityTankSC.class);
        var store = place(h, center.offset(2, 0, -3), SCContent2.ENERGY_STORAGES.get(com.sc.energy.Tier.SV).get(),
                com.sc.blockentity.BlockEntityEnergyStorageSC.class);
        h.setBlock(center.offset(-2, 0, -3), SCContent5.DATA_PORT.get());

        var xv = place(h, center, SCContent4.generatorBlock(GeneratorType.TOKAMAK_XV).get(),
                BlockEntityGeneratorSC.class);

        // 1. Standard #1: starts powered OFF
        check(h, !xv.isPowerOn(), "Tokamak XV must start powered OFF");

        // 2. Fill wall tanks & charge SV port storage
        heTank.getTank().fill(new FluidStack(SCFluids.source(SCFluidId.LIQUID_HELIUM).get(), 20_000), FluidAction.EXECUTE);
        h2Tank.getTank().fill(new FluidStack(SCFluids.source(SCFluidId.HYDROGEN).get(), 10_000), FluidAction.EXECUTE);
        arTank.getTank().fill(new FluidStack(SCFluids.source(SCFluidId.ARGON).get(), 4_000), FluidAction.EXECUTE);
        dTank.getTank().fill(new FluidStack(SCFluids.source(SCFluidId.DEUTERIUM).get(), 10_000), FluidAction.EXECUTE);
        store.setPowerOn(true);
        store.setEnergyStoredDirect(100_000_000L);
        put(h, xv.getItemInventory(), 1, new ItemStack(SCContent1.component(SimpleComponentId.LI_BLANKET_MODULE).get()));

        xv.serverTick();
        check(h, xv.isStructureValid(), "Tokamak XV 7x3x7 must form cleanly");
        check(h, xv.getXvCoilMask() == 0xFFFFFF && xv.getXvWallMask() == 0xFFFFFF && xv.getXvCapMissing() == 0,
                "Tokamak XV masks must be 100% complete");
        check(h, xv.isXvSvOut() && xv.outputTier() == com.sc.energy.Tier.SV,
                "Tokamak XV with SV port storage must adaptively output at SV tier");
        check(h, xv.getEffectiveIgnitionThreshold() == 5_000_000L,
                "50+ mB H2 must halve ignition threshold to 5M EU, got " + xv.getEffectiveIgnitionThreshold());

        // 3. Solid 3D roof collision on cryo tower (dx=2, dz=2, dy=+1) and central crown (dx=1, dz=0, dy=+1)
        BlockPos towerRoofAbs = h.absolutePos(center.offset(2, 1, 2));
        var towerAbove = new net.minecraft.world.phys.AABB(
                towerRoofAbs.getX() + 0.3, towerRoofAbs.getY() + 1.1, towerRoofAbs.getZ() + 0.3,
                towerRoofAbs.getX() + 0.7, towerRoofAbs.getY() + 1.9, towerRoofAbs.getZ() + 0.7);
        check(h, level.getBlockCollisions(null, towerAbove).iterator().hasNext(),
                "Cryo tower on Tokamak XV roof must have solid collision");

        // 4. Power ON -> draws 5M EU from port storage (131 072 EU/t -> ~39 ticks) and ignites!
        xv.setPowerOn(true);
        for (int t = 0; t < 45 && !xv.isIgnited(); t++) {
            xv.serverTick();
        }
        check(h, xv.isIgnited(), "Tokamak XV must auto-ignite after drawing 5M EU from port storage");
        check(h, h2Tank.getTank().getFluidAmount() <= 9_950, "Ignition must consume 50 mB H2");

        // 5. Active tick pushes EU into port storage and lights all 24 inner coils
        long storeBefore = store.getEnergyStored();
        xv.serverTick();
        check(h, xv.getLastOutputEu() > 0L && store.getEnergyStored() > storeBefore,
                "Ignited Tokamak XV must push EU directly into port storage every tick");
        check(h, h.getBlockState(center.offset(2, 0, 2)).getValue(BlockReactorPartSC.LIT),
                "Inner Tokamak coils must light up (LIT=true) when Tokamak XV runs");

        // 6. Argon auto soft-stop when stability drops below 10% (drained He -> stability drops 5%/s -> hits <10% -> consumes 1000 mB Ar & latches EVENT_SOFT)
        heTank.getTank().drain(20_000, FluidAction.EXECUTE);
        xv.setXvStability(12.0F);
        int arBefore = arTank.getTank().getFluidAmount();
        long savedTime = level.getGameTime();
        for (int t = 0; t < 40 && xv.isIgnited(); t++) {
            // Tick on world-time aligned boundary or run via helper delay
            xv.serverTick();
            if (xv.isIgnited() && t == 5) {
                // Force stability evaluation tick by invoking with stability already < 10% if gameTime % 20 != 0
                xv.setXvStability(9.0F);
            }
        }
        // Wait up to 25 real ticks for gameTime % 20 == 0 evaluation
        h.runAfterDelay(25, () -> {
            xv.serverTick();
            check(h, !xv.isIgnited() && xv.getXvEvent() == BlockEntityGeneratorSC.EVENT_SOFT,
                    "Low stability with Argon must trigger EVENT_SOFT soft-stop (ignited=" + xv.isIgnited()
                            + ", ev=" + xv.getXvEvent() + ", stab=" + xv.getXvStability() + ")");
            check(h, arTank.getTank().getFluidAmount() <= arBefore - 1_000,
                    "Argon soft-stop must drain 1000 mB Argon");
            // Verify latched: stays OFF even when He refilled until "Allow Restart" is triggered
            heTank.getTank().fill(new FluidStack(SCFluids.source(SCFluidId.LIQUID_HELIUM).get(), 20_000), FluidAction.EXECUTE);
            xv.serverTick();
            check(h, !xv.isIgnited(), "Tokamak XV must remain latched after EVENT_SOFT until player allows restart");

            // Allow restart & test disruption (NO Argon, stability -> 0 -> throws 3-5 coils!)
            xv.triggerXvSoftStopOrAllow();
            check(h, xv.getXvEvent() == BlockEntityGeneratorSC.EVENT_NONE, "Allow restart must clear EVENT_SOFT");
            arTank.getTank().drain(10_000, FluidAction.EXECUTE);
            xv.igniteXvFromHook();
            heTank.getTank().drain(20_000, FluidAction.EXECUTE);
            xv.setXvStability(1.0F);
            h.runAfterDelay(25, () -> {
                xv.serverTick();
                check(h, !xv.isIgnited() && xv.getXvEvent() == BlockEntityGeneratorSC.EVENT_BROKE,
                        "Zero stability without Argon must trigger EVENT_BROKE disruption");
                int remainingCoils = 0;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        if (h.getBlockState(center.offset(dx, 0, dz)).is(coil)) remainingCoils++;
                    }
                }
                int thrown = 24 - remainingCoils;
                check(h, thrown >= 3 && thrown <= 5, "Disruption must throw 3..5 coils, threw " + thrown);
                h.succeed();
            });
        });
    }
}
