package com.sc.manual;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.capability.SCCapabilities;
import com.sc.debug.ShowcaseWorldBuilderSC;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.equipment.ArmorSuit;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.substrate.SubstrateDimensionSC;
import com.sc.substrate.SubstrateEntitiesSC.BreakdownWardenBossSC;
import com.sc.substrate.SubstrateEntitiesSC.RenegadeArmoredMobSC;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class HandbookAndCommandsSC {
    private HandbookAndCommandsSC() {}

    public static volatile Consumer<ItemStack> clientOpenManualHook = s -> {};

    public static class ItemManualSC extends Item {
        public ItemManualSC(Properties props) {
            super(props);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(
                Level level, Player player, InteractionHand hand) {
            if (level.isClientSide) {
                clientOpenManualHook.accept(ItemStack.EMPTY);
            }
            return InteractionResultHolder.sidedSuccess(
                    player.getItemInHand(hand), level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                    List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("sc.book.gkey")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    public static boolean grantAdvancement(ServerPlayer player, String advPath) {
        return grantAdvancement(player, advPath, new java.util.HashSet<>());
    }

    private static boolean grantAdvancement(ServerPlayer player, String advPath, java.util.Set<ResourceLocation> visited) {
        ResourceLocation targetId = SiliconAgeMod.id(advPath);
        if (!visited.add(targetId)) return false;

        var manager = player.serverLevel().getServer().getAdvancements();
        AdvancementHolder holder = manager.get(targetId);
        if (holder == null) return false;

        var advancements = player.getAdvancements();
        AdvancementProgress progress = advancements.getOrStartProgress(holder);
        if (progress.isDone()) return true;

        holder.value().parent().ifPresent(parentId -> {
            if (!SiliconAgeMod.MODID.equals(parentId.getNamespace())) return;
            AdvancementHolder parent = manager.get(parentId);
            if (parent != null && !advancements.getOrStartProgress(parent).isDone()) {
                grantAdvancement(player, parentId.getPath(), visited);
            }
        });

        List<String> remaining = new ArrayList<>();
        progress.getRemainingCriteria().forEach(remaining::add);
        boolean granted = false;
        for (String criterion : remaining) {
            granted |= advancements.award(holder, criterion);
        }
        return granted;
    }

    private static boolean isMaxSingular(ItemStack stack) {
        return !stack.isEmpty()
                && stack.getItem() instanceof ItemEnergyArmorSC armor
                && armor.getSuit() == ArmorSuit.SINGULAR
                && armor.getSingularLevel(stack) >= 5;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)
                || sp.isSpectator() || sp.tickCount % 40 != 0) return;

        if (sp.serverLevel().dimension().equals(SubstrateDimensionSC.SUBSTRATE_LEVEL)) {
            grantAdvancement(sp, "main/substrate");
        }

        int leadCount = 0;
        int armorCount = 0;
        ArmorSuit suit = null;
        boolean sameSuit = true;
        boolean singularMax = false;

        for (ItemStack stack : sp.getArmorSlots()) {
            if (stack.isEmpty()) continue;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (SiliconAgeMod.MODID.equals(id.getNamespace())
                    && id.getPath().startsWith("lead_")) {
                leadCount++;
            }
            if (stack.getItem() instanceof ItemEnergyArmorSC armor) {
                if (armorCount == 0) suit = armor.getSuit();
                else if (suit != armor.getSuit()) sameSuit = false;
                armorCount++;
                singularMax |= isMaxSingular(stack);
            }
        }

        if (leadCount == 4) grantAdvancement(sp, "main/lead_suit");
        if (armorCount == 4 && sameSuit && suit != null) {
            grantAdvancement(sp, "main/full_set");
        }

        var inventory = sp.getInventory();
        for (int i = 0; !singularMax && i < inventory.getContainerSize(); i++) {
            singularMax = isMaxSingular(inventory.getItem(i));
        }
        if (singularMax) grantAdvancement(sp, "main/singular_max");
    }

    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof RenegadeArmoredMobSC
                && event.getSource().getEntity() instanceof ServerPlayer sp) {
            grantAdvancement(sp, "main/armored_kill");
        }
        if (event.getEntity() instanceof BreakdownWardenBossSC boss
                && boss.level() instanceof ServerLevel sl) {
            for (ServerPlayer p : sl.players()) {
                if (p.distanceToSqr(boss) <= 4096.0) {
                    grantAdvancement(p, "main/warden");
                }
            }
        }
    }

    public static List<String> describeEnergyArea(
            ServerLevel level, BlockPos center, int radius) {
        int r = Math.clamp(radius, 0, 32);
        List<String> lines = new ArrayList<>();
        int minX = (center.getX() - r) >> 4;
        int maxX = (center.getX() + r) >> 4;
        int minZ = (center.getZ() - r) >> 4;
        int maxZ = (center.getZ() + r) >> 4;

        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos pos = be.getBlockPos();
                    int chebyshev = Math.max(Math.abs(pos.getX() - center.getX()),
                            Math.max(Math.abs(pos.getY() - center.getY()), Math.abs(pos.getZ() - center.getZ())));
                    if (be.isRemoved() || chebyshev > r) continue;

                    IEnergyHandlerSC eu = be instanceof BlockEntityEnergyBase base
                            ? base : level.getCapability(SCCapabilities.EU_BLOCK, pos, null);
                    if (eu == null) continue;

                    String line = "@ " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                            + " " + be.getClass().getSimpleName()
                            + " E=" + eu.getEnergyStored() + "/" + eu.getMaxEnergyStored()
                            + " tier=" + eu.getTier()
                            + " sink=" + eu.isEnergySink(null)
                            + " source=" + eu.isEnergySource(null)
                            + " on=" + (be instanceof BlockEntityEnergyBase machine
                                    ? machine.isPowerOn() : "n/a");
                    lines.add(line);
                    SiliconAgeMod.LOGGER.info("[SC-ENET] {}", line);
                }
            }
        }
        return lines;
    }

    private static volatile boolean profilingUpdates;
    private static long profileStartMs;
    private static final ConcurrentHashMap<String, AtomicInteger> UPDATE_COUNTS =
            new ConcurrentHashMap<>();

    public static void recordBlockUpdate(Level level, BlockPos pos, BlockState state) {
        if (!profilingUpdates || level == null || level.isClientSide) return;
        String key = BuiltInRegistries.BLOCK.getKey(state.getBlock())
                + " @ chunk(" + (pos.getX() >> 4) + "," + (pos.getZ() >> 4) + ")";
        UPDATE_COUNTS.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
    }

    public static synchronized void resetUpdateProfiler() {
        profilingUpdates = false;
        UPDATE_COUNTS.clear();
        profileStartMs = 0L;
    }

    public static synchronized void startUpdateProfiler() {
        profilingUpdates = false;
        UPDATE_COUNTS.clear();
        profileStartMs = System.currentTimeMillis();
        profilingUpdates = true;
    }

    public static boolean isUpdateProfilerRunning() {
        return profilingUpdates;
    }

    public static synchronized String stopUpdateProfiler(int top) {
        if (!profilingUpdates) return "[SC-UPD] Profiler is not running.";
        profilingUpdates = false;
        long elapsed = Math.max(1L, System.currentTimeMillis() - profileStartMs);
        long total = UPDATE_COUNTS.values().stream().mapToLong(AtomicInteger::get).sum();
        StringBuilder out = new StringBuilder("[SC-UPD] elapsed=")
                .append(elapsed).append("ms updates=").append(total)
                .append(" entries=").append(UPDATE_COUNTS.size());
        UPDATE_COUNTS.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue().get(), a.getValue().get()))
                .limit(Math.clamp(top, 1, 100))
                .forEach(e -> out.append("\n").append(e.getValue().get())
                        .append(" x ").append(e.getKey()));
        String result = out.toString();
        SiliconAgeMod.LOGGER.info("{}", result);
        return result;
    }

    private static int energy(CommandSourceStack s, BlockPos pos, int radius) {
        List<String> lines = describeEnergyArea(s.getLevel(), pos, radius);
        s.sendSuccess(() -> Component.literal("[SC-ENET] nodes=" + lines.size()), false);
        for (String line : lines) s.sendSuccess(() -> Component.literal(line), false);
        return lines.size();
    }

    private static int stop(CommandSourceStack s, int top) {
        String result = stopUpdateProfiler(top);
        s.sendSuccess(() -> Component.literal(result), false);
        return 1;
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scenergy")
                .requires(s -> s.hasPermission(2))
                .executes(c -> energy(c.getSource(),
                        BlockPos.containing(c.getSource().getPosition()), 10))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32))
                        .executes(c -> energy(c.getSource(),
                                BlockPos.containing(c.getSource().getPosition()),
                                IntegerArgumentType.getInteger(c, "radius"))))
                .then(Commands.literal("at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> energy(c.getSource(),
                                        BlockPosArgument.getBlockPos(c, "pos"), 10)))));

        event.getDispatcher().register(Commands.literal("scupdates")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("start").executes(c -> {
                    startUpdateProfiler();
                    c.getSource().sendSuccess(() ->
                            Component.literal("[SC-UPD] Profiler started."), false);
                    return 1;
                }))
                .then(Commands.literal("stop")
                        .executes(c -> stop(c.getSource(), 10))
                        .then(Commands.argument("top", IntegerArgumentType.integer(1, 100))
                                .executes(c -> stop(c.getSource(),
                                        IntegerArgumentType.getInteger(c, "top"))))));

        var showcase = event.getDispatcher().register(Commands.literal("sc_showcase")
                .requires(s -> s.hasPermission(2))
                .executes(c -> runShowcase(c.getSource(),
                        BlockPos.containing(c.getSource().getPosition()).offset(0, 0, 4), true))
                .then(Commands.literal("at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> runShowcase(c.getSource(),
                                        BlockPosArgument.getBlockPos(c, "pos"), false)))));

        event.getDispatcher().register(Commands.literal("scshowcase")
                .requires(s -> s.hasPermission(2))
                .redirect(showcase));
    }

    private static int runShowcase(CommandSourceStack source, BlockPos origin, boolean orientPlayer) {
        ServerLevel level = source.getLevel();
        ShowcaseWorldBuilderSC.BuildSummary summary = ShowcaseWorldBuilderSC.build(level, origin, true);
        if (orientPlayer && source.getEntity() instanceof ServerPlayer sp) {
            sp.teleportTo(level, origin.getX() + 0.5, origin.getY(), origin.getZ() - 3.5, 0.0F, 10.0F);
        }
        int multiZ = origin.getZ() + com.sc.energy.Tier.values().length
                * ShowcaseWorldBuilderSC.TIER_ROW_STEP_Z + 4;
        BlockPos fc = summary.fieldCenter();
        String tpMachines = "/tp @s " + origin.getX() + " " + origin.getY() + " " + (origin.getZ() - 3);
        String tpMulti = "/tp @s " + origin.getX() + " " + origin.getY() + " " + (multiZ - 3);
        String tpField = "/tp @s " + fc.getX() + " " + fc.getY() + " " + (fc.getZ() - 3);
        source.sendSuccess(() -> Component.literal(
                "[Silicon Age] Выставка построена в (" + origin.getX() + ", " + origin.getY() + ", " + origin.getZ()
                        + "): машин и механизмов " + summary.totalMachines()
                        + " (8 уровней LV..SV, интервал 3 бл.), мультиблоков "
                        + summary.formedMultiblocks() + "/" + summary.totalMultiblocks()
                        + " (интервал 5 бл.), защитное поле " + (summary.fieldActive() ? "ВКЛ (R=64, без мобов)" : "ВЫКЛ") + ". ")
                .append(Component.literal("[К машинам]").withStyle(st -> st
                        .withColor(ChatFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tpMachines))))
                .append(Component.literal(" "))
                .append(Component.literal("[К мультиблокам]").withStyle(st -> st
                        .withColor(ChatFormatting.GREEN).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tpMulti))))
                .append(Component.literal(" "))
                .append(Component.literal("[К генератору поля]").withStyle(st -> st
                        .withColor(ChatFormatting.GOLD).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tpField)))), true);
        if (!summary.failedMultiblocks().isEmpty()) {
            source.sendFailure(Component.literal(
                    "[Silicon Age] Не собрались: " + String.join(", ", summary.failedMultiblocks())));
        }
        return summary.formedMultiblocks();
    }
}
