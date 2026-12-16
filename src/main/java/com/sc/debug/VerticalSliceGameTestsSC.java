package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityCrusherSC;
import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
import com.sc.blockentity.BlockEntityTankSC;
import com.sc.component.SCDataComponents;
import com.sc.component.SCDataComponents.SavedMachineData;
import com.sc.energy.Tier;
import com.sc.init.SCContent0;
import com.sc.item.ItemWrenchSC;
import com.sc.machine.UpgradeType;
import com.sc.recipe.CrusherRecipe;
import com.sc.registry.SCBookLinks;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class VerticalSliceGameTestsSC {

    private static final BlockPos LEFT = new BlockPos(0, 1, 1);
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);
    private static final BlockPos RIGHT = new BlockPos(2, 1, 1);

    private VerticalSliceGameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bookLinksAndResourceAudit(GameTestHelper helper) {
        var missing = SCBookLinks.findUnboundRegisteredContent();

        check(
                missing.isEmpty(),
                "Missing handbook entries: " + missing
        );

        auditLanguageResource("/assets/siliconage/lang/ru_ru.json");
        auditLanguageResource("/assets/siliconage/lang/en_us.json");

        boolean recipePresent = helper.getLevel()
                .getRecipeManager()
                .getRecipeFor(
                        CrusherRecipe.TYPE_INSTANCE,
                        new SingleRecipeInput(
                                new ItemStack(
                                        SCContent0.CHALCOPYRITE_ORE.asItem()
                                )
                        ),
                        helper.getLevel()
                )
                .isPresent();

        check(
                recipePresent,
                "Missing chalcopyrite crushing recipe. "
                        + "Check data/siliconage/recipe/"
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void dataComponentsRoundTripAndEquality(
            GameTestHelper helper
    ) {
        ItemStack a = new ItemStack(SCContent0.CRUSHER.asItem());
        ItemStack b = new ItemStack(SCContent0.CRUSHER.asItem());

        SavedMachineData original = createSavedMachineData();
        SavedMachineData independent = createSavedMachineData();

        a.set(SCDataComponents.SAVED_MACHINE.get(), original);
        b.set(SCDataComponents.SAVED_MACHINE.get(), independent);

        check(
                ItemStack.isSameItemSameComponents(a, b),
                "Independent machine stacks have unequal components"
        );

        check(
                a.getComponents().hashCode()
                        == b.getComponents().hashCode(),
                "Equal component maps have different hash codes"
        );

        var registries = helper.getLevel().registryAccess();
        RegistryOps<Tag> ops = RegistryOps.create(
                NbtOps.INSTANCE,
                registries
        );

        Tag encoded = SavedMachineData.CODEC
                .encodeStart(ops, original)
                .getOrThrow(message -> new GameTestAssertException(
                        "SavedMachineData NBT encode failed: " + message
                ));

        SavedMachineData decodedNbt = SavedMachineData.CODEC
                .parse(ops, encoded)
                .getOrThrow(message -> new GameTestAssertException(
                        "SavedMachineData NBT decode failed: " + message
                ));

        check(
                decodedNbt.equals(original),
                "SavedMachineData NBT round-trip changed the value"
        );

        check(
                decodedNbt.hashCode() == original.hashCode(),
                "SavedMachineData NBT round-trip changed the hash code"
        );

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(
                Unpooled.buffer(),
                registries,
                ConnectionType.NEOFORGE
        );

        try {
            SavedMachineData.STREAM_CODEC.encode(buffer, original);

            SavedMachineData decodedNetwork =
                    SavedMachineData.STREAM_CODEC.decode(buffer);

            check(
                    decodedNetwork.equals(original),
                    "SavedMachineData network round-trip changed the value"
            );

            check(
                    decodedNetwork.hashCode() == original.hashCode(),
                    "SavedMachineData network round-trip changed the hash code"
            );

            check(
                    buffer.readableBytes() == 0,
                    "SavedMachineData decoder left unread bytes: "
                            + buffer.readableBytes()
            );
        } finally {
            buffer.release();
        }

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void powerOffGateUnderSvVoltageNoExplosion(
            GameTestHelper helper
    ) {
        helper.setBlock(CENTER, SCContent0.CRUSHER.get());

        BlockEntityCrusherSC crusher = requireBlockEntity(
                helper,
                CENTER,
                BlockEntityCrusherSC.class
        );

        crusher.applyPlacedFromItem(
                new ItemStack(SCContent0.CRUSHER.asItem())
        );

        check(
                !crusher.isPowerOn(),
                "Freshly placed crusher must start powered off"
        );

        check(
                crusher.demandedEnergy() == 0L,
                "Powered-off crusher must demand zero EU"
        );

        check(
                crusher.offerableEnergy() == 0L,
                "Powered-off crusher must offer zero EU"
        );

        long accepted = crusher.receiveEnergy(
                Direction.NORTH,
                Tier.SV.getVoltage(),
                131_072L,
                false
        );

        check(
                accepted == 0L,
                "Powered-off crusher accepted SV energy: " + accepted
        );

        check(
                helper.getBlockState(CENTER).is(SCContent0.CRUSHER.get()),
                "Powered-off crusher was destroyed by SV voltage"
        );

        check(
                !crusher.isRemoved(),
                "Powered-off crusher block entity was removed"
        );

        check(
                crusher.getEnergyStored() == 0L,
                "Powered-off crusher stored unexpected energy: "
                        + crusher.getEnergyStored()
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void transformerUpgradesAndOvervoltage(
            GameTestHelper helper
    ) {
        helper.setBlock(CENTER, SCContent0.CRUSHER.get());

        BlockEntityCrusherSC crusher = requireBlockEntity(
                helper,
                CENTER,
                BlockEntityCrusherSC.class
        );

        crusher.setPowerOn(true);

        check(
                crusher.inputTier() == Tier.LV,
                "Expected initial LV input tier, got: " + crusher.inputTier()
        );

        long simulated = crusher.receiveEnergy(
                Direction.NORTH,
                Tier.HV.getVoltage(),
                512L,
                true
        );

        check(
                simulated == 0L,
                "Unprotected LV crusher accepted simulated HV voltage"
        );

        check(
                crusher.getEnergyStored() == 0L && !crusher.isRemoved(),
                "Simulated overvoltage changed crusher state"
        );

        insertUpgrade(crusher, 0, UpgradeType.TRANSFORMER, 2);

        check(
                crusher.inputTier() == Tier.HV,
                "Two transformers must raise LV input to HV, got: "
                        + crusher.inputTier()
        );

        long acceptedHv = crusher.receiveEnergy(
                Direction.NORTH,
                Tier.HV.getVoltage(),
                512L,
                false
        );

        check(
                acceptedHv == 512L,
                "Expected 512 EU at HV, accepted: " + acceptedHv
        );

        insertUpgrade(crusher, 1, UpgradeType.UNIVERSAL_TRANSFORMER, 1);

        check(
                crusher.acceptsAnyVoltage(),
                "Universal transformer did not enable all voltage tiers"
        );

        long acceptedSv = crusher.receiveEnergy(
                Direction.NORTH,
                Tier.SV.getVoltage(),
                1_000L,
                false
        );

        check(
                acceptedSv == 1_000L,
                "Expected 1000 EU at SV, accepted: " + acceptedSv
        );

        check(
                crusher.getEnergyStored() == 1_512L,
                "Unexpected stored EU after HV and SV packets: "
                        + crusher.getEnergyStored()
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void generatorToCableToCrusherEndToEnd(
            GameTestHelper helper
    ) {
        helper.setBlock(LEFT, SCContent0.SOLID_FUEL_GENERATOR.get());
        helper.setBlock(CENTER, SCContent0.CABLE_COPPER_INSULATED.get());
        helper.setBlock(RIGHT, SCContent0.CRUSHER.get());

        BlockEntitySolidFuelGeneratorSC gen = requireBlockEntity(
                helper,
                LEFT,
                BlockEntitySolidFuelGeneratorSC.class
        );

        BlockEntityCrusherSC crusher = requireBlockEntity(
                helper,
                RIGHT,
                BlockEntityCrusherSC.class
        );

        ItemStack fuelRemainder = gen.getFuelInventory().insertItem(
                0,
                new ItemStack(Items.COAL, 2),
                false
        );

        check(
                fuelRemainder.isEmpty(),
                "Generator rejected coal: " + fuelRemainder
        );

        gen.setPowerOn(true);

        insertUpgrade(crusher, 0, UpgradeType.OVERCLOCKER, 4);

        ItemStack inputRemainder = crusher.getWorkingInventory().insertItem(
                BlockEntityCrusherSC.SLOT_INPUT,
                new ItemStack(SCContent0.CHALCOPYRITE_ORE.asItem(), 1),
                false
        );

        check(
                inputRemainder.isEmpty(),
                "Crusher rejected chalcopyrite ore: " + inputRemainder
        );

        crusher.setPowerOn(true);

        helper.succeedWhen(() -> {
            ItemStack out = crusher.getWorkingInventory().getStackInSlot(
                    BlockEntityCrusherSC.SLOT_OUTPUT_PRIMARY
            );

            if (!out.is(SCContent0.CRUSHED_ORE_COPPER.get())
                    || out.getCount() < 2) {
                throw new GameTestAssertException(
                        "Waiting for 2x crushed_ore_copper, got: " + out
                );
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void wrenchDismantlePreservesOverBufferChargeAndFluidNoDupe(
            GameTestHelper helper
    ) {
        helper.setBlock(LEFT, SCContent0.CRUSHER.get());

        BlockEntityCrusherSC crusher = requireBlockEntity(
                helper,
                LEFT,
                BlockEntityCrusherSC.class
        );

        insertUpgrade(crusher, 0, UpgradeType.ENERGY_STORAGE, 2);

        check(
                crusher.getMaxEnergyStored() == 23_200L,
                "Expected upgraded capacity of 23200 EU, got: "
                        + crusher.getMaxEnergyStored()
        );

        crusher.setEnergyStoredDirect(18_000L);

        crusher.getWorkingInventory().setStackInSlot(
                BlockEntityCrusherSC.SLOT_INPUT,
                new ItemStack(SCContent0.CHALCOPYRITE_ORE.asItem(), 3)
        );

        ItemStack dismantled = crusher.createDismantledStack();

        check(
                dismantled.is(SCContent0.CRUSHER.asItem())
                        && dismantled.getCount() == 1,
                "Invalid dismantled crusher stack: " + dismantled
        );

        check(
                dismantled.has(SCDataComponents.SAVED_MACHINE.get()),
                "Dismantled crusher is missing SAVED_MACHINE"
        );

        BlockPos absoluteLeft = helper.absolutePos(LEFT);

        boolean removed = ItemWrenchSC.dismantleBlock(
                helper.getLevel(),
                absoluteLeft,
                null,
                new ItemStack(SCContent0.WRENCH.get())
        );

        check(removed, "Basic wrench failed to dismantle crusher");

        check(
                helper.getBlockState(LEFT).isAir(),
                "Crusher block remained after dismantling"
        );

        check(
                crusher.getWorkingInventory()
                        .getStackInSlot(BlockEntityCrusherSC.SLOT_INPUT)
                        .isEmpty(),
                "Dismantled crusher retained loose input items"
        );

        List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(
                ItemEntity.class,
                new AABB(absoluteLeft).inflate(1.0D)
        );

        int oreCount = 0;
        int crusherCount = 0;
        int looseUpgradeCount = 0;

        for (ItemEntity entity : drops) {
            ItemStack drop = entity.getItem();

            if (drop.is(SCContent0.CHALCOPYRITE_ORE.asItem())) {
                oreCount += drop.getCount();
            } else if (drop.is(SCContent0.CRUSHER.asItem())) {
                crusherCount += drop.getCount();

                check(
                        ItemStack.isSameItemSameComponents(drop, dismantled),
                        "Actual wrench drop differs from dismantled snapshot"
                );
            } else if (drop.is(
                    SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get()
            )) {
                looseUpgradeCount += drop.getCount();
            }
        }

        check(
                oreCount == 3,
                "Expected exactly 3 loose chalcopyrite ore, got: " + oreCount
        );

        check(
                crusherCount == 1,
                "Expected exactly one dropped crusher, got: " + crusherCount
        );

        check(
                looseUpgradeCount == 0,
                "Storage upgrades duplicated as loose drops: "
                        + looseUpgradeCount
        );

        helper.setBlock(CENTER, SCContent0.CRUSHER.get());

        BlockEntityCrusherSC placed = requireBlockEntity(
                helper,
                CENTER,
                BlockEntityCrusherSC.class
        );

        placed.applyPlacedFromItem(dismantled);

        check(
                !placed.isPowerOn(),
                "Replaced crusher must start powered off"
        );

        check(
                placed.upgradeCount(UpgradeType.ENERGY_STORAGE) == 2,
                "Replaced crusher lost storage upgrades"
        );

        check(
                placed.getEnergyStored() == 18_000L,
                "Replaced crusher lost over-buffer charge, got: "
                        + placed.getEnergyStored()
        );

        check(
                placed.getWorkingInventory()
                        .getStackInSlot(BlockEntityCrusherSC.SLOT_INPUT)
                        .isEmpty(),
                "Loose input was duplicated into the replaced crusher"
        );

        helper.setBlock(RIGHT, SCContent0.TANK_STEEL.get());

        BlockEntityTankSC tank = requireBlockEntity(
                helper,
                RIGHT,
                BlockEntityTankSC.class
        );

        int filled = tank.getTank().fill(
                new FluidStack(Fluids.WATER, 5_000),
                IFluidHandler.FluidAction.EXECUTE
        );

        check(
                filled == 5_000,
                "Expected tank to accept 5000 mB, got: " + filled
        );

        tank.setAutoOutput(true);

        ItemStack tankItem = tank.createDismantledStack();

        check(
                tankItem.is(SCContent0.TANK_STEEL.asItem())
                        && tankItem.has(SCDataComponents.SAVED_MACHINE.get()),
                "Dismantled tank is missing saved machine data"
        );

        helper.setBlock(LEFT, SCContent0.TANK_STEEL.get());

        BlockEntityTankSC tank2 = requireBlockEntity(
                helper,
                LEFT,
                BlockEntityTankSC.class
        );

        tank2.applyPlacedFromItem(tankItem);

        check(
                tank2.getTank().getFluidAmount() == 5_000,
                "Restored tank fluid amount mismatch: "
                        + tank2.getTank().getFluidAmount()
        );

        check(
                tank2.getTank().getFluid().getFluid() == Fluids.WATER,
                "Restored tank contains the wrong fluid"
        );

        check(
                tank2.isAutoOutput(),
                "Restored tank lost auto-output setting"
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void nbtReloadPreservesPowerOnAndEnergy(
            GameTestHelper helper
    ) {
        helper.setBlock(CENTER, SCContent0.CRUSHER.get());

        BlockEntityCrusherSC crusher = requireBlockEntity(
                helper,
                CENTER,
                BlockEntityCrusherSC.class
        );

        insertUpgrade(crusher, 0, UpgradeType.ENERGY_STORAGE, 2);

        crusher.setEnergyStoredDirect(19_500L);
        crusher.setPowerOn(true);
        crusher.setRedstoneMode(2);

        CompoundTag saved = crusher.saveWithFullMetadata(
                helper.getLevel().registryAccess()
        );

        helper.setBlock(RIGHT, SCContent0.CRUSHER.get());

        BlockEntityCrusherSC reloaded = requireBlockEntity(
                helper,
                RIGHT,
                BlockEntityCrusherSC.class
        );

        // Ensure the default power state cannot mask a missing NBT restore.
        reloaded.setPowerOn(false);

        reloaded.loadWithComponents(
                saved,
                helper.getLevel().registryAccess()
        );

        check(
                reloaded.isPowerOn(),
                "NBT reload failed to preserve powerOn=true"
        );

        check(
                reloaded.getRedstoneMode() == 2,
                "NBT reload changed redstone mode: "
                        + reloaded.getRedstoneMode()
        );

        check(
                reloaded.upgradeCount(UpgradeType.ENERGY_STORAGE) == 2,
                "NBT reload lost storage upgrades"
        );

        check(
                reloaded.getEnergyStored() == 19_500L,
                "NBT reload changed stored energy: "
                        + reloaded.getEnergyStored()
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void lvSourceOverHvCableDoesNotExplodeLvCrusher(
            GameTestHelper helper
    ) {
        helper.setBlock(LEFT, SCContent0.SOLID_FUEL_GENERATOR.get());
        helper.setBlock(CENTER, SCContent0.CABLE_TUNGSTEN.get());
        helper.setBlock(RIGHT, SCContent0.CRUSHER.get());

        var gen = requireBlockEntity(
                helper,
                LEFT,
                com.sc.blockentity.BlockEntitySolidFuelGeneratorSC.class
        );
        BlockEntityCrusherSC crusher = requireBlockEntity(
                helper,
                RIGHT,
                BlockEntityCrusherSC.class
        );

        gen.getFuelInventory().setStackInSlot(
                0,
                new ItemStack(net.minecraft.world.item.Items.COAL, 2)
        );
        gen.setPowerOn(true);

        insertUpgrade(crusher, 0, UpgradeType.OVERCLOCKER, 4);
        crusher.getWorkingInventory().setStackInSlot(
                BlockEntityCrusherSC.SLOT_INPUT,
                new ItemStack(SCContent0.CHALCOPYRITE_ORE.asItem(), 1)
        );
        crusher.setPowerOn(true);

        check(
                !crusher.isLineTooStrong(),
                "HV cable fed only by LV generator must report LV line tier, not HV!"
        );

        helper.succeedWhen(() -> {
            check(
                    helper.getBlockState(RIGHT).is(SCContent0.CRUSHER.get()),
                    "LV crusher exploded when fed by LV generator through HV tungsten cable!"
            );
            ItemStack out = crusher.getWorkingInventory().getStackInSlot(
                    BlockEntityCrusherSC.SLOT_OUTPUT_PRIMARY
            );
            if (!out.is(SCContent0.CRUSHED_ORE_COPPER.get()) || out.getCount() < 2) {
                throw new net.minecraft.gametest.framework.GameTestAssertException(
                        "Waiting for 2x crushed_ore_copper over tungsten cable, got: " + out
                );
            }
        });
    }

    private static SavedMachineData createSavedMachineData() {
        CompoundTag extra = new CompoundTag();
        extra.putInt("TestKey", 42);

        return SavedMachineData.of(
                false,
                0,
                15_000L,
                List.of(new ItemStack(
                        SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get(),
                        2
                )),
                new FluidStack(Fluids.WATER, 1_000),
                FluidStack.EMPTY,
                extra
        );
    }

    private static void auditLanguageResource(String path) {
        try (InputStream stream =
                     VerticalSliceGameTestsSC.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new GameTestAssertException(
                        "Missing language resource: " + path
                );
            }

            String content = new String(
                    stream.readAllBytes(),
                    StandardCharsets.UTF_8
            );

            check(
                    !content.isBlank(),
                    "Empty language resource: " + path
            );

            check(
                    content.indexOf('\u00D7') < 0,
                    "Forbidden U+00D7 in " + path
            );

            check(
                    content.indexOf('\u00AB') < 0,
                    "Forbidden U+00AB in " + path
            );

            check(
                    content.indexOf('\u00BB') < 0,
                    "Forbidden U+00BB in " + path
            );
        } catch (IOException exception) {
            throw new GameTestAssertException(
                    "Cannot read " + path + ": " + exception.getMessage()
            );
        }
    }

    private static void insertUpgrade(
            BlockEntityCrusherSC crusher,
            int slot,
            UpgradeType type,
            int count
    ) {
        ItemStack remainder = crusher.getUpgradeInventory().insertItem(
                slot,
                new ItemStack(SCContent0.upgrade(type).get(), count),
                false
        );

        check(
                remainder.isEmpty(),
                "Failed to insert " + count + "x " + type
                        + " into upgrade slot " + slot
                        + ", remainder: " + remainder
        );
    }

    private static <T extends BlockEntity> T requireBlockEntity(
            GameTestHelper helper,
            BlockPos relativePos,
            Class<T> expectedType
    ) {
        BlockEntity entity = helper.getLevel().getBlockEntity(
                helper.absolutePos(relativePos)
        );

        if (!expectedType.isInstance(entity)) {
            throw new GameTestAssertException(
                    "Expected " + expectedType.getSimpleName()
                            + " at " + relativePos
                            + ", got: "
                            + (entity == null
                                    ? "null"
                                    : entity.getClass().getSimpleName())
            );
        }

        return expectedType.cast(entity);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
