package com.sc.debug;

import com.mojang.blaze3d.platform.NativeImage;
import com.sc.SiliconAgeMod;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.ToolModulesSC;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Automated visual showcase capture harness (dormant unless SC_VISUAL_CAPTURE_OUT env var is set).
 * Captures multi-angle 3rd-person orbits (all 4 armor sets + 2H greatswords + 1H blades),
 * first-person combat animations (1H blade, 2H greatswords, guard stance, empty armored gauntlet),
 * and a 4-suit lineup on a clean daylight studio platform.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class VisualShowcaseCaptureSC {

    private VisualShowcaseCaptureSC() {}

    private static final String ENV_OUT = System.getenv("SC_VISUAL_CAPTURE_OUT");
    private static final boolean ACTIVE = ENV_OUT != null && !ENV_OUT.isBlank();
    private static final boolean TOOLS_MODE = "tools".equalsIgnoreCase(System.getenv("SC_VISUAL_CAPTURE_MODE"));
    private static final boolean PROMO_MODE = "promo".equalsIgnoreCase(System.getenv("SC_VISUAL_CAPTURE_MODE"));
    private static final boolean PROMO_FIX_MODE = "promo_fix".equalsIgnoreCase(System.getenv("SC_VISUAL_CAPTURE_MODE"));
    private static final Path OUT_DIR = ACTIVE ? Path.of(ENV_OUT.trim()) : null;

    private static final int STUDIO_Y = 140;
    private static final ArmorSuit[] SUITS = {
            ArmorSuit.NANO, ArmorSuit.QUANTUM, ArmorSuit.EXO, ArmorSuit.SINGULAR
    };
    private static final BladeType[] BLADES = {
            BladeType.NANO, BladeType.QUANTUM, BladeType.EXO, BladeType.SINGULAR
    };
    private static final com.sc.equipment.DrillType[] DRILLS = {
            com.sc.equipment.DrillType.NANO, com.sc.equipment.DrillType.QUANTUM,
            com.sc.equipment.DrillType.EXO, com.sc.equipment.DrillType.SINGULAR
    };
    private static final com.sc.equipment.SawType[] SAWS = {
            com.sc.equipment.SawType.NANO, com.sc.equipment.SawType.QUANTUM,
            com.sc.equipment.SawType.EXO, com.sc.equipment.SawType.SINGULAR
    };

    private enum Phase {
        WAIT_TITLE,
        WAIT_WORLD,
        BUILD_STUDIO,
        SETTLE,
        ORBIT_SETUP,
        ORBIT_CAPTURE,
        BLADE_1H_FRONT_WAIT,
        BLADE_1H_SIDE_WAIT,
        FP_SETUP,
        FP_CAPTURE,
        LINEUP_SETUP,
        LINEUP_WAIT,
        UNARMED_LINEUP_SETUP,
        UNARMED_LINEUP_WAIT,
        CLOSEUP_SETUP,
        CLOSEUP_WAIT,
        TOOLS_DRILLS_LINEUP_SETUP,
        TOOLS_DRILLS_LINEUP_WAIT,
        TOOLS_SAWS_LINEUP_SETUP,
        TOOLS_SAWS_LINEUP_WAIT,
        TOOLS_FP_DRILL_SETUP,
        TOOLS_FP_DRILL_WAIT,
        TOOLS_FP_SAW_SETUP,
        TOOLS_FP_SAW_WAIT,
        TOOLS_ANIM_SETUP,
        TOOLS_ANIM_CAPTURE,
        PROMO_BOWS_SETUP,
        PROMO_BOWS_WAIT,
        PROMO_ARSENAL_SETUP,
        PROMO_ARSENAL_WAIT,
        PROMO_BUILD_EXHIBITION,
        PROMO_EXHIBITION_SETTLE,
        PROMO_STILLS,
        PROMO_FLYBY_FACTORIES,
        PROMO_FLYBY_REACTORS,
        PROMO_BUILD_EMBASSY,
        PROMO_EMBASSY_SETTLE,
        PROMO_EMBASSY_STILLS,
        PROMO_FLYBY_EMBASSY,
        DONE
    }

    private static Phase phase = Phase.WAIT_TITLE;
    private static boolean worldLaunched;
    private static int tickCounter;
    private static int suitIndex;
    private static int frameIndex;
    private static int waitTicks;
    private static volatile String pendingCapturePath;
    private static ArmorStand camRig;
    private static boolean captureDoneThisStep;
    private static boolean loggedResolution;
    private static boolean overrideCamAngles;
    private static float activeCamYaw;
    private static float activeCamPitch;
    private static volatile boolean embassyBuildDone;

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles ev) {
        if (!ACTIVE || !overrideCamAngles) return;
        ev.setYaw(activeCamYaw);
        ev.setPitch(activeCamPitch);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post ev) {
        if (!ACTIVE || phase == Phase.DONE) return;
        Minecraft mc = Minecraft.getInstance();
        tickCounter++;

        if (phase == Phase.WAIT_TITLE) {
            if (!worldLaunched && tickCounter >= 20
                    && (mc.screen instanceof TitleScreen || mc.screen instanceof AccessibilityOnboardingScreen)) {
                worldLaunched = true;
                SiliconAgeMod.LOGGER.info("[VisualShowcase] Starting showcase from screen={}, out={}",
                        mc.screen.getClass().getSimpleName(), OUT_DIR);
                mc.options.onboardAccessibility = false;
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(8);
                mc.options.hideGui = true;
                mc.options.gamma().set(1.0D);
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                mc.options.tutorialStep = TutorialSteps.NONE;
                mc.options.chatVisibility().set(ChatVisiblity.HIDDEN);
                mc.getTutorial().stop();
                try {
                    Files.createDirectories(OUT_DIR);
                } catch (IOException ignored) {
                }
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                String worldName = "sc_visual_showcase_" + System.currentTimeMillis();
                LevelSettings ls = new LevelSettings(
                        worldName,
                        GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                        rules, WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(
                        worldName,
                        ls, new WorldOptions(12345L, false, false),
                        WorldPresets::createNormalWorldDimensions, null);
                phase = Phase.WAIT_WORLD;
            }
            return;
        }

        IntegratedServer srv = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || srv == null) return;
        if (pendingCapturePath != null) return;

        switch (phase) {
            case WAIT_WORLD -> {
                if (tickCounter > 40) {
                    phase = Phase.BUILD_STUDIO;
                }
            }
            case BUILD_STUDIO -> {
                srv.execute(() -> buildStudio(srv));
                waitTicks = 45;
                phase = Phase.SETTLE;
            }
            case SETTLE -> {
                if (--waitTicks <= 0) {
                    suitIndex = 0;
                    phase = PROMO_FIX_MODE ? Phase.PROMO_BUILD_EMBASSY
                            : (PROMO_MODE ? Phase.PROMO_BOWS_SETUP
                            : (TOOLS_MODE ? Phase.TOOLS_DRILLS_LINEUP_SETUP : Phase.ORBIT_SETUP));
                }
            }
            case PROMO_BOWS_SETUP -> {
                srv.execute(() -> spawnWeaponsLineupStands(srv, true));
                mc.options.hideGui = true;
                mc.options.fov().set(46);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (camRig != null) {
                    mc.setCameraEntity(mc.level.getEntity(camRig.getId()) != null
                            ? mc.level.getEntity(camRig.getId()) : mc.player);
                }
                aimRigAt(srv, mc, 0.0D, STUDIO_Y + 1.0D, 2.75D, 0.0D, STUDIO_Y + 1.05D, -2.0D);
                waitTicks = 30;
                captureDoneThisStep = false;
                phase = Phase.PROMO_BOWS_WAIT;
            }
            case PROMO_BOWS_WAIT -> {
                if (waitTicks > 0) { waitTicks--; return; }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    phase = PROMO_FIX_MODE ? Phase.PROMO_BUILD_EMBASSY : Phase.PROMO_ARSENAL_SETUP;
                    return;
                }
                pendingCapturePath = OUT_DIR.resolve("weapons_bows_lineup.png").toString();
                captureDoneThisStep = true;
            }
            case ORBIT_SETUP -> {
                ArmorSuit suit = SUITS[suitIndex];
                BladeType bt = BLADES[suitIndex];
                boolean airborne = suit == ArmorSuit.EXO || suit == ArmorSuit.SINGULAR;
                String dirName = suit.name().toLowerCase(Locale.ROOT) + "_gs";
                try {
                    Files.createDirectories(OUT_DIR.resolve(dirName));
                } catch (IOException ignored) {
                }
                srv.execute(() -> equipServerPlayer(srv, suit, bt, true, airborne, false));
                mc.options.hideGui = true;
                mc.options.fov().set(66);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (camRig != null && !camRig.isRemoved()) {
                    mc.setCameraEntity(mc.level.getEntity(camRig.getId()) != null
                            ? mc.level.getEntity(camRig.getId()) : mc.player);
                }
                frameIndex = 0;
                waitTicks = 10;
                phase = Phase.ORBIT_CAPTURE;
                captureDoneThisStep = false;
            }
            case ORBIT_CAPTURE -> {
                if (waitTicks > 0) {
                    lockOrbitPose(mc, SUITS[suitIndex], 180.0F, 6.0F);
                    waitTicks--;
                    return;
                }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    frameIndex++;
                    if (frameIndex >= 60) {
                        ArmorSuit suit = SUITS[suitIndex];
                        BladeType bt = BLADES[suitIndex];
                        boolean airborne = suit == ArmorSuit.EXO || suit == ArmorSuit.SINGULAR;
                        srv.execute(() -> equipServerPlayer(srv, suit, bt, false, airborne, false));
                        waitTicks = 8;
                        phase = Phase.BLADE_1H_FRONT_WAIT;
                        return;
                    }
                }
                if (tickCounter % 2 != 0) {
                    float yaw = 180.0F + frameIndex * 6.0F;
                    lockOrbitPose(mc, SUITS[suitIndex], yaw, 6.0F);
                    return;
                }
                float yaw = 180.0F + frameIndex * 6.0F;
                if (frameIndex == 12 || frameIndex == 40) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                }
                lockOrbitPose(mc, SUITS[suitIndex], yaw, 6.0F);
                String name = SUITS[suitIndex].name().toLowerCase(Locale.ROOT)
                        + "_gs/f_" + String.format(Locale.ROOT, "%03d", frameIndex) + ".png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case BLADE_1H_FRONT_WAIT -> {
                lockOrbitPose(mc, SUITS[suitIndex], 205.0F, 6.0F);
                if (waitTicks > 0) {
                    waitTicks--;
                    return;
                }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    waitTicks = 6;
                    phase = Phase.BLADE_1H_SIDE_WAIT;
                    return;
                }
                String name = SUITS[suitIndex].name().toLowerCase(Locale.ROOT) + "_1h_front.png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case BLADE_1H_SIDE_WAIT -> {
                lockOrbitPose(mc, SUITS[suitIndex], 255.0F, 6.0F);
                if (waitTicks > 0) {
                    waitTicks--;
                    return;
                }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    suitIndex++;
                    phase = (suitIndex < SUITS.length) ? Phase.ORBIT_SETUP : Phase.FP_SETUP;
                    return;
                }
                String name = SUITS[suitIndex].name().toLowerCase(Locale.ROOT) + "_1h_side.png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case FP_SETUP -> {
                try {
                    Files.createDirectories(OUT_DIR.resolve("fp"));
                } catch (IOException ignored) {
                }
                mc.getToasts().clear();
                mc.gui.getChat().clearMessages(true);
                overrideCamAngles = false;
                mc.setCameraEntity(mc.player);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.fov().set(70);
                mc.options.hideGui = false;
                frameIndex = 0;
                waitTicks = 8;
                captureDoneThisStep = false;
                srv.execute(() -> equipServerPlayer(srv, ArmorSuit.SINGULAR, BladeType.SINGULAR, false, false, false));
                phase = Phase.FP_CAPTURE;
            }
            case FP_CAPTURE -> {
                mc.getToasts().clear();
                mc.player.setYRot(0.0F);
                mc.player.setXRot(2.0F);
                mc.player.yRotO = 0.0F;
                mc.player.xRotO = 2.0F;
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    frameIndex++;
                    if (frameIndex >= 48) {
                        phase = Phase.LINEUP_SETUP;
                        return;
                    }
                    // Switch weapon at segment boundaries (wait 16 ticks so equipProgress finishes reaching 0.0!)
                    if (frameIndex == 12) {
                        srv.execute(() -> equipServerPlayer(srv, ArmorSuit.QUANTUM, BladeType.QUANTUM, true, false, false));
                        waitTicks = 16;
                        return;
                    } else if (frameIndex == 22) {
                        srv.execute(() -> equipServerPlayer(srv, ArmorSuit.EXO, BladeType.EXO, true, false, false));
                        waitTicks = 16;
                        return;
                    } else if (frameIndex == 32) {
                        srv.execute(() -> equipServerPlayer(srv, ArmorSuit.SINGULAR, BladeType.SINGULAR, true, false, true));
                        waitTicks = 16;
                        return;
                    } else if (frameIndex == 42) {
                        srv.execute(() -> {
                            ServerPlayer sp = firstPlayer(srv);
                            if (sp != null) {
                                sp.stopUsingItem();
                                sp.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                                sp.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                            }
                        });
                        waitTicks = 16;
                        return;
                    }
                }
                if (waitTicks > 0) {
                    waitTicks--;
                    return;
                }
                if (frameIndex == 4 || frameIndex == 15 || frameIndex == 25 || frameIndex == 34) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                }
                if (frameIndex == 37) {
                    srv.execute(() -> {
                        ServerPlayer sp = firstPlayer(srv);
                        if (sp != null) sp.startUsingItem(InteractionHand.MAIN_HAND);
                    });
                    mc.player.startUsingItem(InteractionHand.MAIN_HAND);
                }
                String name = "fp/f_" + String.format(Locale.ROOT, "%03d", frameIndex) + ".png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case LINEUP_SETUP -> {
                srv.execute(() -> spawnLineupStands(srv));
                mc.options.hideGui = true;
                mc.options.fov().set(58);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                waitTicks = 16;
                captureDoneThisStep = false;
                phase = Phase.LINEUP_WAIT;
            }
            case LINEUP_WAIT -> {
                var clientRig = camRig != null && mc.level != null ? mc.level.getEntity(camRig.getId()) : null;
                if (clientRig != null) {
                    mc.setCameraEntity(clientRig);
                    clientRig.setPos(0.0D, STUDIO_Y + 0.9D, 4.2D);
                    setRigAngles(clientRig, 180.0F, 6.0F);
                }
                if (waitTicks > 0) {
                    waitTicks--;
                    return;
                }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    phase = Phase.UNARMED_LINEUP_SETUP;
                    return;
                }
                pendingCapturePath = OUT_DIR.resolve("lineup_all4.png").toString();
                captureDoneThisStep = true;
            }
            case UNARMED_LINEUP_SETUP -> {
                srv.execute(() -> spawnUnarmedLineupStands(srv));
                mc.options.hideGui = true;
                mc.options.fov().set(50);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                waitTicks = 16;
                captureDoneThisStep = false;
                phase = Phase.UNARMED_LINEUP_WAIT;
            }
            case UNARMED_LINEUP_WAIT -> {
                var clientRig = camRig != null && mc.level != null ? mc.level.getEntity(camRig.getId()) : null;
                if (clientRig != null) {
                    mc.setCameraEntity(clientRig);
                    clientRig.setPos(0.0D, STUDIO_Y + 0.90D, 3.4D);
                    setRigAngles(clientRig, 180.0F, 6.0F);
                }
                if (waitTicks > 0) {
                    waitTicks--;
                    return;
                }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    suitIndex = 0;
                    phase = Phase.CLOSEUP_SETUP;
                    return;
                }
                pendingCapturePath = OUT_DIR.resolve("lineup_unarmed_all4.png").toString();
                captureDoneThisStep = true;
            }
            case CLOSEUP_SETUP -> {
                ArmorSuit suit = SUITS[suitIndex];
                BladeType bt = BLADES[suitIndex];
                boolean airborne = suit == ArmorSuit.EXO || suit == ArmorSuit.SINGULAR;
                srv.execute(() -> {
                    clearLineupStands(srv);
                    equipServerPlayerUnarmed(srv, suit, airborne);
                });
                mc.options.hideGui = true;
                mc.options.fov().set(44);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                waitTicks = 12;
                captureDoneThisStep = false;
                phase = Phase.CLOSEUP_WAIT;
            }
            case CLOSEUP_WAIT -> {
                lockOrbitPose(mc, SUITS[suitIndex], 208.0F, 8.0F);
                if (waitTicks > 0) {
                    waitTicks--;
                    return;
                }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    suitIndex++;
                    if (suitIndex >= SUITS.length) {
                        SiliconAgeMod.LOGGER.info("[VisualShowcase] DONE capturing all closeups -> stopping client");
                        phase = Phase.DONE;
                        mc.stop();
                        return;
                    }
                    phase = Phase.CLOSEUP_SETUP;
                    return;
                }
                String name = "closeup_" + SUITS[suitIndex].name().toLowerCase(Locale.ROOT) + ".png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case TOOLS_DRILLS_LINEUP_SETUP -> {
                srv.execute(() -> spawnToolsLineupStands(srv, true));
                mc.options.hideGui = true;
                mc.options.fov().set(44);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (camRig != null) {
                    mc.setCameraEntity(mc.level.getEntity(camRig.getId()) != null
                            ? mc.level.getEntity(camRig.getId()) : mc.player);
                }
                overrideCamAngles = true;
                activeCamYaw = 180.0F;
                activeCamPitch = 7.0F;
                waitTicks = 18;
                captureDoneThisStep = false;
                phase = Phase.TOOLS_DRILLS_LINEUP_WAIT;
            }
            case TOOLS_DRILLS_LINEUP_WAIT -> {
                if (waitTicks > 0) { waitTicks--; return; }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    phase = Phase.TOOLS_SAWS_LINEUP_SETUP;
                    return;
                }
                pendingCapturePath = OUT_DIR.resolve("drills_lineup_all4.png").toString();
                captureDoneThisStep = true;
            }
            case TOOLS_SAWS_LINEUP_SETUP -> {
                srv.execute(() -> spawnToolsLineupStands(srv, false));
                mc.options.hideGui = true;
                mc.options.fov().set(44);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                overrideCamAngles = true;
                activeCamYaw = 180.0F;
                activeCamPitch = 7.0F;
                waitTicks = 16;
                captureDoneThisStep = false;
                phase = Phase.TOOLS_SAWS_LINEUP_WAIT;
            }
            case TOOLS_SAWS_LINEUP_WAIT -> {
                if (waitTicks > 0) { waitTicks--; return; }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    suitIndex = 0;
                    phase = Phase.TOOLS_FP_DRILL_SETUP;
                    return;
                }
                pendingCapturePath = OUT_DIR.resolve("saws_lineup_all4.png").toString();
                captureDoneThisStep = true;
            }
            case TOOLS_FP_DRILL_SETUP -> {
                final int idx = suitIndex;
                srv.execute(() -> {
                    clearLineupStands(srv);
                    fillToolsHotbar(srv, idx);
                });
                mc.player.getInventory().selected = idx;
                overrideCamAngles = false;
                mc.setCameraEntity(mc.player);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
                mc.options.fov().set(70);
                waitTicks = 14;
                captureDoneThisStep = false;
                phase = Phase.TOOLS_FP_DRILL_WAIT;
            }
            case TOOLS_FP_DRILL_WAIT -> {
                if (waitTicks > 0) { waitTicks--; return; }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    suitIndex++;
                    if (suitIndex >= DRILLS.length) {
                        suitIndex = 0;
                        phase = Phase.TOOLS_FP_SAW_SETUP;
                        return;
                    }
                    phase = Phase.TOOLS_FP_DRILL_SETUP;
                    return;
                }
                String name = "fp_drill_" + DRILLS[suitIndex].suit().slug() + ".png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case TOOLS_FP_SAW_SETUP -> {
                final int idx = 4 + suitIndex;
                srv.execute(() -> fillToolsHotbar(srv, idx));
                mc.player.getInventory().selected = idx;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
                mc.options.fov().set(70);
                waitTicks = 14;
                captureDoneThisStep = false;
                phase = Phase.TOOLS_FP_SAW_WAIT;
            }
            case TOOLS_FP_SAW_WAIT -> {
                if (waitTicks > 0) { waitTicks--; return; }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    suitIndex++;
                    if (suitIndex >= SAWS.length) {
                        phase = Phase.TOOLS_ANIM_SETUP;
                        return;
                    }
                    phase = Phase.TOOLS_FP_SAW_SETUP;
                    return;
                }
                String name = "fp_saw_" + SAWS[suitIndex].suit().slug() + ".png";
                pendingCapturePath = OUT_DIR.resolve(name).toString();
                captureDoneThisStep = true;
            }
            case TOOLS_ANIM_SETUP -> {
                try {
                    Files.createDirectories(OUT_DIR.resolve("fp_tools_anim"));
                } catch (IOException ignored) {
                }
                srv.execute(() -> fillToolsHotbar(srv, 3));
                mc.player.getInventory().selected = 3;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
                mc.options.fov().set(70);
                frameIndex = 0;
                waitTicks = 10;
                phase = Phase.TOOLS_ANIM_CAPTURE;
            }
            case TOOLS_ANIM_CAPTURE -> {
                if (waitTicks > 0) { waitTicks--; return; }
                // 32 animated frames: 0..7 Singular Drill, 8..15 Exo Drill, 16..23 Singular Saw, 24..31 Exo Saw
                if (frameIndex >= 32) {
                    SiliconAgeMod.LOGGER.info("[VisualShowcase] DONE capturing tools showcase -> stopping client");
                    phase = Phase.DONE;
                    mc.stop();
                    return;
                }
                String fname = String.format(Locale.ROOT, "fp_tools_anim/f_%03d.png", frameIndex);
                pendingCapturePath = OUT_DIR.resolve(fname).toString();
                frameIndex++;
                if (frameIndex == 8) { srv.execute(() -> fillToolsHotbar(srv, 2)); mc.player.getInventory().selected = 2; waitTicks = 8; }
                else if (frameIndex == 16) { srv.execute(() -> fillToolsHotbar(srv, 7)); mc.player.getInventory().selected = 7; waitTicks = 8; }
                else if (frameIndex == 24) { srv.execute(() -> fillToolsHotbar(srv, 6)); mc.player.getInventory().selected = 6; waitTicks = 8; }
                else { waitTicks = 1; }
            }
            case PROMO_ARSENAL_SETUP -> {
                srv.execute(() -> spawnWeaponsLineupStands(srv, false));
                mc.options.hideGui = true;
                mc.options.fov().set(46);
                aimRigAt(srv, mc, 0.0D, STUDIO_Y + 1.0D, 2.75D, 0.0D, STUDIO_Y + 1.05D, -2.0D);
                waitTicks = 16;
                captureDoneThisStep = false;
                phase = Phase.PROMO_ARSENAL_WAIT;
            }
            case PROMO_ARSENAL_WAIT -> {
                if (waitTicks > 0) { waitTicks--; return; }
                if (captureDoneThisStep) {
                    captureDoneThisStep = false;
                    phase = Phase.PROMO_BUILD_EXHIBITION;
                    return;
                }
                pendingCapturePath = OUT_DIR.resolve("weapons_arsenal_lineup.png").toString();
                captureDoneThisStep = true;
            }
            case PROMO_BUILD_EXHIBITION -> {
                mc.options.renderDistance().set(14);
                srv.execute(() -> {
                    clearLineupStands(srv);
                    ShowcaseWorldBuilderSC.build(srv.overworld(), new BlockPos(0, STUDIO_Y, 0), true);
                    ServerPlayer sp = firstPlayer(srv);
                    if (sp != null) {
                        sp.getAbilities().mayfly = true;
                        sp.getAbilities().flying = true;
                        sp.onUpdateAbilities();
                        sp.teleportTo(srv.overworld(), 40.0D, STUDIO_Y + 22.0D, 36.0D, 0.0F, 24.0F);
                    }
                });
                mc.options.hideGui = true;
                mc.options.fov().set(58);
                aimRigAt(srv, mc, 38.0D, STUDIO_Y + 22.0D, 30.0D, 36.0D, STUDIO_Y + 2.0D, 74.0D);
                waitTicks = 55;
                frameIndex = 0;
                captureDoneThisStep = false;
                phase = Phase.PROMO_EXHIBITION_SETTLE;
            }
            case PROMO_EXHIBITION_SETTLE -> {
                if (--waitTicks <= 0) {
                    frameIndex = 0;
                    waitTicks = 8;
                    phase = Phase.PROMO_STILLS;
                }
            }
            case PROMO_STILLS -> {
                // 7 curated multiblock & exhibition stills
                double[][] shots = {
                        {38.0, STUDIO_Y + 22.0, 29.0,  36.0, STUDIO_Y + 2.0, 74.0, 60.0}, // 0 mb_panorama
                        {27.0, STUDIO_Y + 9.0,  43.0,  22.0, STUDIO_Y + 2.0, 61.0, 58.0}, // 1 mb_factories
                        {6.0,  STUDIO_Y + 5.5,  73.5,  11.0, STUDIO_Y + 1.5, 85.0, 56.0}, // 2 mb_tokamak
                        {18.0, STUDIO_Y + 6.5,  72.5,  23.0, STUDIO_Y + 2.5, 85.0, 56.0}, // 3 mb_singular_reactor
                        {44.0, STUDIO_Y + 8.5,  70.0,  45.0, STUDIO_Y + 3.0, 86.0, 58.0}, // 4 mb_energy_banks
                        {68.0, STUDIO_Y + 7.5,  69.5,  72.0, STUDIO_Y + 3.8, 84.0, 60.0}, // 5 mb_bridges
                        {-8.0, STUDIO_Y + 13.0, 6.0,   24.0, STUDIO_Y + 1.5, 28.0, 60.0}, // 6 mb_machines_field
                };
                String[] names = {
                        "mb_panorama.png", "mb_factories.png", "mb_tokamak.png",
                        "mb_singular_reactor.png", "mb_energy_banks.png", "mb_bridges.png",
                        "mb_machines_field.png"
                };
                if (frameIndex >= names.length) {
                    try { Files.createDirectories(OUT_DIR.resolve("flyby_factories")); } catch (IOException ignored) {}
                    frameIndex = 0;
                    waitTicks = 6;
                    phase = Phase.PROMO_FLYBY_FACTORIES;
                    return;
                }
                double[] sh = shots[frameIndex];
                if (waitTicks == 8) {
                    mc.options.fov().set((int) sh[6]);
                    aimRigAt(srv, mc, sh[0], sh[1], sh[2], sh[3], sh[4], sh[5]);
                }
                if (waitTicks > 0) { waitTicks--; return; }
                pendingCapturePath = OUT_DIR.resolve(names[frameIndex]).toString();
                frameIndex++;
                waitTicks = 8;
            }
            case PROMO_FLYBY_FACTORIES -> {
                int total = 28;
                if (frameIndex >= total) {
                    try { Files.createDirectories(OUT_DIR.resolve("flyby_reactors_bridges")); } catch (IOException ignored) {}
                    frameIndex = 0;
                    waitTicks = 6;
                    phase = Phase.PROMO_FLYBY_REACTORS;
                    return;
                }
                float t = frameIndex / (float) (total - 1);
                double cx = 1.0D + t * 58.0D;
                double tx = cx + 4.0D;
                mc.options.fov().set(60);
                aimRigAt(srv, mc, cx, STUDIO_Y + 10.5D, 42.5D, tx, STUDIO_Y + 2.5D, 62.0D);
                if (waitTicks > 0) { waitTicks--; return; }
                pendingCapturePath = OUT_DIR.resolve(String.format(Locale.ROOT, "flyby_factories/f_%03d.png", frameIndex)).toString();
                frameIndex++;
                waitTicks = 2;
            }
            case PROMO_FLYBY_REACTORS -> {
                int total = 28;
                if (frameIndex >= total) {
                    phase = Phase.PROMO_BUILD_EMBASSY;
                    return;
                }
                float t = frameIndex / (float) (total - 1);
                double cx = 4.0D + t * 74.0D;
                double tx = cx + 3.0D;
                mc.options.fov().set(60);
                aimRigAt(srv, mc, cx, STUDIO_Y + 8.0D, 70.5D, tx, STUDIO_Y + 2.8D, 85.0D);
                if (waitTicks > 0) { waitTicks--; return; }
                pendingCapturePath = OUT_DIR.resolve(String.format(Locale.ROOT, "flyby_reactors_bridges/f_%03d.png", frameIndex)).toString();
                frameIndex++;
                waitTicks = 2;
            }
            case PROMO_BUILD_EMBASSY -> {
                mc.options.renderDistance().set(20);
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                embassyBuildDone = false;
                srv.execute(() -> {
                    try {
                        clearLineupStands(srv);
                        BlockPos embCenter = new BlockPos(0, STUDIO_Y, 380);
                        int placed = com.sc.substrate.EmbassyWorldGenSC.buildEmbassyCampus(srv.overworld(), embCenter,
                                net.minecraft.core.Direction.Axis.X, 130, false);
                        SiliconAgeMod.LOGGER.info("[VisualShowcase] Built Embassy campus (full runway): {} blocks", placed);
                        ServerPlayer sp = firstPlayer(srv);
                        if (sp != null) {
                            sp.getAbilities().mayfly = true;
                            sp.getAbilities().flying = true;
                            sp.onUpdateAbilities();
                            sp.teleportTo(srv.overworld(), 0.0D, STUDIO_Y + 34.0D, 435.0D, 0.0F, 26.0F);
                        }
                        if (camRig != null && !camRig.isRemoved()) {
                            camRig.setPos(-98.0D, STUDIO_Y + 52.0D, 326.0D);
                        }
                    } finally {
                        embassyBuildDone = true;
                    }
                });
                mc.options.hideGui = true;
                mc.options.fov().set(70);
                waitTicks = 0;
                frameIndex = 0;
                phase = Phase.PROMO_EMBASSY_SETTLE;
            }
            case PROMO_EMBASSY_SETTLE -> {
                if (!embassyBuildDone) {
                    return;
                }
                waitTicks++;
                if (waitTicks == 1) {
                    aimRigAt(srv, mc, -98.0D, STUDIO_Y + 52.0D, 326.0D, 0.0D, STUDIO_Y + 6.0D, 450.0D);
                }
                if (camRig != null && mc.level != null) {
                    var ce = mc.level.getEntity(camRig.getId());
                    if (ce != null && mc.getCameraEntity() != ce) {
                        mc.setCameraEntity(ce);
                    }
                }
                boolean cornersLoaded = mc.level != null
                        && mc.level.getChunkSource().getChunkNow(-5, 25) != null
                        && mc.level.getChunkSource().getChunkNow(5, 25) != null
                        && mc.level.getChunkSource().getChunkNow(-5, 31) != null
                        && mc.level.getChunkSource().getChunkNow(5, 31) != null
                        && mc.level.getChunkSource().getChunkNow(0, 23) != null;
                if ((cornersLoaded && waitTicks >= 110) || waitTicks >= 260) {
                    SiliconAgeMod.LOGGER.info("[VisualShowcase] Embassy settle done at tick {} (cornersLoaded={}, camOnRig={})",
                            waitTicks, cornersLoaded, camRig != null && mc.getCameraEntity() != null && mc.getCameraEntity().getId() == camRig.getId());
                    frameIndex = 0;
                    waitTicks = 30;
                    phase = Phase.PROMO_EMBASSY_STILLS;
                }
            }
            case PROMO_EMBASSY_STILLS -> {
                double[][] shots = {
                        {-98.0,  STUDIO_Y + 52.0, 326.0,  0.0,  STUDIO_Y + 6.0, 450.0, 70.0}, // 0 embassy_aerial_dome
                        {0.0,    STUDIO_Y + 7.5,  404.0,  0.0,  STUDIO_Y + 3.5, 466.0, 64.0}, // 1 embassy_avenue_bridge
                        {-18.0,  STUDIO_Y + 4.2,  444.0,  10.0, STUDIO_Y + 1.8, 464.0, 60.0}, // 2 embassy_wardens_plaza
                        {88.0,   STUDIO_Y + 22.0, 366.0,  0.0,  STUDIO_Y + 2.0, 422.0, 68.0}, // 3 embassy_reactor_runway
                };
                String[] names = {
                        "embassy_aerial_dome.png", "embassy_avenue_bridge.png",
                        "embassy_wardens_plaza.png", "embassy_reactor_runway.png"
                };
                if (frameIndex >= names.length) {
                    try { Files.createDirectories(OUT_DIR.resolve("flyby_embassy")); } catch (IOException ignored) {}
                    frameIndex = 0;
                    waitTicks = 12;
                    phase = Phase.PROMO_FLYBY_EMBASSY;
                    return;
                }
                double[] sh = shots[frameIndex];
                if (waitTicks == 30) {
                    mc.options.fov().set((int) sh[6]);
                    aimRigAt(srv, mc, sh[0], sh[1], sh[2], sh[3], sh[4], sh[5]);
                }
                if (camRig != null && mc.level != null) {
                    var ce = mc.level.getEntity(camRig.getId());
                    if (ce != null && mc.getCameraEntity() != ce) {
                        mc.setCameraEntity(ce);
                    }
                }
                if (waitTicks > 0) { waitTicks--; return; }
                pendingCapturePath = OUT_DIR.resolve(names[frameIndex]).toString();
                frameIndex++;
                waitTicks = 30;
            }
            case PROMO_FLYBY_EMBASSY -> {
                int total = 32;
                if (frameIndex >= total) {
                    SiliconAgeMod.LOGGER.info("[VisualShowcase] DONE capturing promo showcase -> stopping client");
                    phase = Phase.DONE;
                    mc.stop();
                    return;
                }
                float t = frameIndex / (float) (total - 1);
                double ang = Math.toRadians(-60.0D + t * 120.0D);
                double cx = Math.sin(ang) * 82.0D;
                double cz = 450.0D - Math.cos(ang) * 76.0D;
                double cy = STUDIO_Y + 28.0D - Math.sin(t * Math.PI) * 10.0D;
                mc.options.fov().set(64);
                aimRigAt(srv, mc, cx, cy, cz, 0.0D, STUDIO_Y + 4.0D, 450.0D);
                if (waitTicks > 0) { waitTicks--; return; }
                pendingCapturePath = OUT_DIR.resolve(String.format(Locale.ROOT, "flyby_embassy/f_%03d.png", frameIndex)).toString();
                frameIndex++;
                waitTicks = 2;
            }
            case DONE -> {}
        }
    }

    @SubscribeEvent
    public static void onRenderFramePost(RenderFrameEvent.Post ev) {
        String target = pendingCapturePath;
        if (!ACTIVE || target == null) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            if (!loggedResolution) {
                loggedResolution = true;
                SiliconAgeMod.LOGGER.info("[VisualShowcase] Capture framebuffer={}x{}, image={}x{}",
                        mc.getMainRenderTarget().width, mc.getMainRenderTarget().height,
                        img.getWidth(), img.getHeight());
            }
            Path path = Path.of(target);
            Files.createDirectories(path.getParent());
            img.writeToFile(path);
            img.close();
        } catch (Exception e) {
            SiliconAgeMod.LOGGER.error("[VisualShowcase] Failed capturing {}: {}", target, e.toString());
        } finally {
            pendingCapturePath = null;
        }
    }

    private static void setRigAngles(net.minecraft.world.entity.Entity e, float yaw, float pitch) {
        overrideCamAngles = true;
        activeCamYaw = yaw;
        activeCamPitch = pitch;
        e.setYRot(yaw);
        e.setXRot(pitch);
        e.yRotO = yaw;
        e.xRotO = pitch;
        if (e instanceof net.minecraft.world.entity.LivingEntity le) {
            le.setYHeadRot(yaw);
            le.yHeadRotO = yaw;
            le.setYBodyRot(yaw);
            le.yBodyRotO = yaw;
        }
    }

    private static void lockOrbitPose(Minecraft mc, ArmorSuit suit, float yaw, float pitch) {
        double targetY = STUDIO_Y + ((suit == ArmorSuit.EXO || suit == ArmorSuit.SINGULAR) ? 2.1D : 1.0D);
        mc.player.setPos(0.5D, targetY, 0.5D);
        mc.player.setYRot(0.0F);
        mc.player.setXRot(0.0F);
        mc.player.yRotO = 0.0F;
        mc.player.xRotO = 0.0F;
        mc.player.yBodyRot = 0.0F;
        mc.player.yBodyRotO = 0.0F;
        mc.player.yHeadRot = 0.0F;
        mc.player.yHeadRotO = 0.0F;
        if (camRig != null && mc.level != null) {
            var ce = mc.level.getEntity(camRig.getId());
            if (ce != null) {
                if (mc.getCameraEntity() != ce) {
                    mc.setCameraEntity(ce);
                }
                // ArmorStand eyeHeight is ~1.77 -> place feet at targetY - 0.55 so camera orbits waist/chest (boots+helmet fully in frame!)
                ce.setPos(0.5D, targetY - 0.55D, 0.5D);
                setRigAngles(ce, yaw, pitch);
            }
        }
    }

    private static ServerPlayer firstPlayer(IntegratedServer srv) {
        var list = srv.getPlayerList().getPlayers();
        return list.isEmpty() ? null : list.getFirst();
    }

    private static void buildStudio(IntegratedServer srv) {
        ServerLevel sl = srv.overworld();
        sl.setDayTime(6000L);
        sl.setWeatherParameters(100000, 0, false, false);
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                boolean border = Math.abs(x) == 10 || Math.abs(z) == 10;
                sl.setBlock(new BlockPos(x, STUDIO_Y, z),
                        border ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
                                : ((x + z) & 1) == 0
                                ? Blocks.SMOOTH_QUARTZ.defaultBlockState()
                                : Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
                for (int y = STUDIO_Y + 1; y <= STUDIO_Y + 14; y++) {
                    sl.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        // Subtle backdrop wall far behind the lineup so colors pop
        for (int x = -8; x <= 8; x++) {
            for (int y = STUDIO_Y + 1; y <= STUDIO_Y + 6; y++) {
                sl.setBlock(new BlockPos(x, y, -7), Blocks.DEEPSLATE_TILES.defaultBlockState(), 3);
            }
        }
        ServerPlayer sp = firstPlayer(srv);
        if (sp != null) {
            sp.teleportTo(sl, 0.5D, STUDIO_Y + 1.0D, 0.5D, 0.0F, 0.0F);
            sp.setNoGravity(true);
        }
        camRig = EntityType.ARMOR_STAND.create(sl);
        if (camRig != null) {
            camRig.setPos(0.5D, STUDIO_Y + 1.95D, 0.5D);
            camRig.setInvisible(true);
            camRig.setNoGravity(true);
            sl.addFreshEntity(camRig);
        }
    }

    private static ItemStack makeArmorPiece(ArmorSuit suit, ArmorItem.Type type, boolean flying) {
        ItemEnergyArmorSC item = SCContent7.armor(suit, type).get();
        ItemStack st = new ItemStack(item);
        item.chargeInternal(st, item.getMaxEnergy(st));
        item.fillGas(st, "liquid_helium", item.getGasCapacityMb(st, "liquid_helium"), false);
        if (item.getGasCapacityMb(st, "deuterium") > 0) {
            item.fillGas(st, "deuterium", item.getGasCapacityMb(st, "deuterium"), false);
        }
        if (suit == ArmorSuit.SINGULAR) {
            ItemEnergyArmorSC.setScheme(st, SingularScheme.A);
        }
        if (type == ArmorItem.Type.CHESTPLATE) {
            ItemEnergyArmorSC.setFlightVisualActive(st, flying);
        }
        return st;
    }

    private static ItemStack makeWeapon(BladeType bt, boolean greatsword, boolean withGuard) {
        ItemBladeSC item = greatsword ? SCContent7.greatsword(bt).get() : SCContent7.blade(bt).get();
        ItemStack st = new ItemStack(item);
        item.charge(st, item.getMaxEnergy(st), item.getTier(st), false);
        ItemBladeSC.setActive(st, true);
        if (bt == BladeType.SINGULAR) {
            ItemBladeSC.setScheme(st, SingularScheme.A);
        }
        if (greatsword && withGuard) {
            ToolModulesSC.installChip(st, ToolChipKind.GREATSWORD_GUARD_STANCE);
        }
        return st;
    }

    private static void equipServerPlayer(IntegratedServer srv, ArmorSuit suit, BladeType bt,
                                          boolean greatsword, boolean airborne, boolean withGuard) {
        ServerPlayer sp = firstPlayer(srv);
        if (sp == null) return;
        sp.stopUsingItem();
        sp.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(suit, ArmorItem.Type.HELMET, airborne));
        sp.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(suit, ArmorItem.Type.CHESTPLATE, airborne));
        sp.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(suit, ArmorItem.Type.LEGGINGS, airborne));
        sp.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(suit, ArmorItem.Type.BOOTS, airborne));
        sp.setItemSlot(EquipmentSlot.MAINHAND, makeWeapon(bt, greatsword, withGuard));
        sp.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        sp.getAbilities().mayfly = true;
        sp.getAbilities().flying = airborne;
        sp.onUpdateAbilities();
        double y = STUDIO_Y + (airborne ? 2.1D : 1.0D);
        sp.teleportTo(srv.overworld(), 0.5D, y, 0.5D, 0.0F, 0.0F);
    }

    private static void spawnLineupStands(IntegratedServer srv) {
        ServerLevel sl = srv.overworld();
        ServerPlayer sp = firstPlayer(srv);
        if (sp != null) {
            sp.stopUsingItem();
            sp.teleportTo(sl, 0.5D, STUDIO_Y + 1.0D, -12.0D, 0.0F, 0.0F);
        }
        double[] xs = {-3.0D, -1.0D, 1.0D, 3.0D};
        for (int i = 0; i < SUITS.length; i++) {
            ArmorStand stand = EntityType.ARMOR_STAND.create(sl);
            if (stand == null) continue;
            boolean airborne = SUITS[i] == ArmorSuit.EXO || SUITS[i] == ArmorSuit.SINGULAR;
            stand.setPos(xs[i], STUDIO_Y + 1.0D, -2.0D);
            stand.setYRot(0.0F);
            stand.setNoGravity(true);
            CompoundTag nbt = new CompoundTag();
            stand.saveWithoutId(nbt);
            nbt.putBoolean("ShowArms", true);
            nbt.putBoolean("NoBasePlate", true);
            stand.load(nbt);
            stand.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(SUITS[i], ArmorItem.Type.HELMET, airborne));
            stand.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(SUITS[i], ArmorItem.Type.CHESTPLATE, airborne));
            stand.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(SUITS[i], ArmorItem.Type.LEGGINGS, airborne));
            stand.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(SUITS[i], ArmorItem.Type.BOOTS, airborne));
            stand.setItemSlot(EquipmentSlot.MAINHAND, makeWeapon(BLADES[i], true, false));
            stand.setItemSlot(EquipmentSlot.OFFHAND, makeWeapon(BLADES[i], false, false));
            sl.addFreshEntity(stand);
        }
        if (camRig != null) {
            camRig.setPos(0.0D, STUDIO_Y + 0.9D, 4.2D);
            setRigAngles(camRig, 180.0F, 6.0F);
        }
    }

    private static void clearLineupStands(IntegratedServer srv) {
        ServerLevel sl = srv.overworld();
        var list = sl.getEntitiesOfClass(ArmorStand.class,
                new net.minecraft.world.phys.AABB(-12.0D, STUDIO_Y - 2.0D, -12.0D, 12.0D, STUDIO_Y + 12.0D, 12.0D),
                st -> camRig == null || st.getId() != camRig.getId());
        for (ArmorStand st : list) {
            st.discard();
        }
    }

    private static void spawnUnarmedLineupStands(IntegratedServer srv) {
        clearLineupStands(srv);
        ServerLevel sl = srv.overworld();
        ServerPlayer sp = firstPlayer(srv);
        if (sp != null) {
            sp.stopUsingItem();
            sp.teleportTo(sl, 0.5D, STUDIO_Y + 1.0D, -12.0D, 0.0F, 0.0F);
        }
        double[] xs = {-2.55D, -0.85D, 0.85D, 2.55D};
        for (int i = 0; i < SUITS.length; i++) {
            ArmorStand stand = EntityType.ARMOR_STAND.create(sl);
            if (stand == null) continue;
            boolean airborne = SUITS[i] == ArmorSuit.EXO || SUITS[i] == ArmorSuit.SINGULAR;
            stand.setPos(xs[i], STUDIO_Y + 1.0D, -2.0D);
            stand.setYRot(0.0F);
            stand.setNoGravity(true);
            CompoundTag nbt = new CompoundTag();
            stand.saveWithoutId(nbt);
            nbt.putBoolean("ShowArms", true);
            nbt.putBoolean("NoBasePlate", true);
            stand.load(nbt);
            stand.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(SUITS[i], ArmorItem.Type.HELMET, airborne));
            stand.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(SUITS[i], ArmorItem.Type.CHESTPLATE, airborne));
            stand.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(SUITS[i], ArmorItem.Type.LEGGINGS, airborne));
            stand.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(SUITS[i], ArmorItem.Type.BOOTS, airborne));
            stand.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            stand.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            sl.addFreshEntity(stand);
        }
        if (camRig != null) {
            camRig.setPos(0.0D, STUDIO_Y + 0.90D, 3.4D);
            setRigAngles(camRig, 180.0F, 6.0F);
        }
    }

    private static void equipServerPlayerUnarmed(IntegratedServer srv, ArmorSuit suit, boolean airborne) {
        ServerPlayer sp = firstPlayer(srv);
        if (sp == null) return;
        sp.stopUsingItem();
        sp.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(suit, ArmorItem.Type.HELMET, airborne));
        sp.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(suit, ArmorItem.Type.CHESTPLATE, airborne));
        sp.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(suit, ArmorItem.Type.LEGGINGS, airborne));
        sp.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(suit, ArmorItem.Type.BOOTS, airborne));
        sp.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        sp.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        sp.getAbilities().mayfly = true;
        sp.getAbilities().flying = airborne;
        sp.onUpdateAbilities();
        double y = STUDIO_Y + (airborne ? 2.1D : 1.0D);
        sp.teleportTo(srv.overworld(), 0.5D, y, 0.5D, 0.0F, 0.0F);
    }

    private static ItemStack makeDrill(com.sc.equipment.DrillType dt) {
        var item = SCContent7.drill(dt).get();
        ItemStack st = new ItemStack(item);
        item.charge(st, item.getMaxEnergy(st), item.getTier(st), false);
        if (dt == com.sc.equipment.DrillType.SINGULAR) {
            com.sc.item.PoweredMiningToolsSC.setScheme(st, SingularScheme.A);
        }
        return st;
    }

    private static ItemStack makeSaw(com.sc.equipment.SawType sw) {
        var item = SCContent7.saw(sw).get();
        ItemStack st = new ItemStack(item);
        item.charge(st, item.getMaxEnergy(st), item.getTier(st), false);
        if (sw == com.sc.equipment.SawType.SINGULAR) {
            com.sc.item.PoweredMiningToolsSC.setScheme(st, SingularScheme.A);
        }
        return st;
    }

    private static void spawnToolsLineupStands(IntegratedServer srv, boolean drills) {
        clearLineupStands(srv);
        ServerLevel sl = srv.overworld();
        ServerPlayer sp = firstPlayer(srv);
        if (sp != null) {
            sp.stopUsingItem();
            sp.teleportTo(sl, 0.5D, STUDIO_Y + 1.0D, -12.0D, 0.0F, 0.0F);
        }
        double[] xs = {-2.85D, -0.95D, 0.95D, 2.85D};
        for (int i = 0; i < SUITS.length; i++) {
            ArmorStand stand = EntityType.ARMOR_STAND.create(sl);
            if (stand == null) continue;
            boolean airborne = SUITS[i] == ArmorSuit.EXO || SUITS[i] == ArmorSuit.SINGULAR;
            stand.setPos(xs[i], STUDIO_Y + 1.0D, -2.0D);
            stand.setYRot(-18.0F);
            stand.setNoGravity(true);
            CompoundTag nbt = new CompoundTag();
            stand.saveWithoutId(nbt);
            nbt.putBoolean("ShowArms", true);
            nbt.putBoolean("NoBasePlate", true);
            CompoundTag pose = new CompoundTag();
            net.minecraft.nbt.ListTag rArm = new net.minecraft.nbt.ListTag();
            rArm.add(net.minecraft.nbt.FloatTag.valueOf(drills ? -42.0F : -48.0F));
            rArm.add(net.minecraft.nbt.FloatTag.valueOf(-15.0F));
            rArm.add(net.minecraft.nbt.FloatTag.valueOf(0.0F));
            pose.put("RightArm", rArm);
            nbt.put("Pose", pose);
            stand.load(nbt);
            stand.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(SUITS[i], ArmorItem.Type.HELMET, airborne));
            stand.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(SUITS[i], ArmorItem.Type.CHESTPLATE, airborne));
            stand.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(SUITS[i], ArmorItem.Type.LEGGINGS, airborne));
            stand.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(SUITS[i], ArmorItem.Type.BOOTS, airborne));
            stand.setItemSlot(EquipmentSlot.MAINHAND, drills ? makeDrill(DRILLS[i]) : makeSaw(SAWS[i]));
            stand.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            sl.addFreshEntity(stand);
        }
        if (camRig != null) {
            camRig.setPos(0.0D, STUDIO_Y + 0.90D, 2.55D);
            setRigAngles(camRig, 180.0F, 7.0F);
        }
    }

    private static void fillToolsHotbar(IntegratedServer srv, int selectSlot) {
        ServerPlayer sp = firstPlayer(srv);
        if (sp == null) return;
        sp.stopUsingItem();
        for (int i = 0; i < 4; i++) {
            sp.getInventory().setItem(i, makeDrill(DRILLS[i]));
            sp.getInventory().setItem(4 + i, makeSaw(SAWS[i]));
        }
        sp.getInventory().selected = Math.clamp(selectSlot, 0, 7);
        sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(sp.getInventory().selected));
        sp.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        sp.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(ArmorSuit.SINGULAR, ArmorItem.Type.CHESTPLATE, false));
        sp.getAbilities().mayfly = true;
        sp.getAbilities().flying = false;
        sp.onUpdateAbilities();
        sp.teleportTo(srv.overworld(), 0.5D, STUDIO_Y + 1.0D, 0.5D, 180.0F, 0.0F);
    }

    private static void aimRigAt(IntegratedServer srv, Minecraft mc,
                                 double cx, double cy, double cz,
                                 double tx, double ty, double tz) {
        double dx = tx - cx, dy = ty - cy, dz = tz - cz;
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, horiz));
        overrideCamAngles = true;
        activeCamYaw = yaw;
        activeCamPitch = pitch;
        if (camRig != null) {
            int rid = camRig.getId();
            srv.execute(() -> {
                if (camRig != null && !camRig.isRemoved()) {
                    camRig.setPos(cx, cy, cz);
                    setRigAngles(camRig, yaw, pitch);
                }
            });
            var cliEnt = mc.level != null ? mc.level.getEntity(rid) : null;
            if (cliEnt != null) {
                cliEnt.setPos(cx, cy, cz);
                cliEnt.setYRot(yaw);
                cliEnt.setXRot(pitch);
                cliEnt.yRotO = yaw;
                cliEnt.xRotO = pitch;
            }
        }
        if (mc.player != null) {
            srv.execute(() -> {
                ServerPlayer sp = firstPlayer(srv);
                if (sp != null) {
                    sp.teleportTo(srv.overworld(), cx, Math.max(STUDIO_Y + 2.0D, cy + 4.0D), cz, yaw, pitch);
                }
            });
        }
    }

    private static void spawnWeaponsLineupStands(IntegratedServer srv, boolean bowsMode) {
        clearLineupStands(srv);
        ServerLevel sl = srv.overworld();
        ServerPlayer sp = firstPlayer(srv);
        if (sp != null) {
            sp.stopUsingItem();
            sp.teleportTo(sl, 0.5D, STUDIO_Y + 1.0D, -12.0D, 0.0F, 0.0F);
        }
        com.sc.equipment.BowType[] bowTypes = {
                com.sc.equipment.BowType.NANO, com.sc.equipment.BowType.QUANTUM,
                com.sc.equipment.BowType.EXO, com.sc.equipment.BowType.SINGULAR
        };
        com.sc.equipment.ShieldType[] shieldTypes = {
                com.sc.equipment.ShieldType.NANO, com.sc.equipment.ShieldType.QUANTUM,
                com.sc.equipment.ShieldType.EXO, com.sc.equipment.ShieldType.SINGULAR
        };
        double[] xs = {-2.85D, -0.95D, 0.95D, 2.85D};
        for (int i = 0; i < SUITS.length; i++) {
            ArmorStand stand = EntityType.ARMOR_STAND.create(sl);
            if (stand == null) continue;
            boolean airborne = SUITS[i] == ArmorSuit.EXO || SUITS[i] == ArmorSuit.SINGULAR;
            stand.setPos(xs[i], STUDIO_Y + 1.0D, -2.0D);
            stand.setYRot(-12.0F);
            stand.setNoGravity(true);
            CompoundTag nbt = new CompoundTag();
            stand.saveWithoutId(nbt);
            nbt.putBoolean("ShowArms", true);
            nbt.putBoolean("NoBasePlate", true);
            CompoundTag pose = new CompoundTag();
            net.minecraft.nbt.ListTag rArm = new net.minecraft.nbt.ListTag();
            rArm.add(net.minecraft.nbt.FloatTag.valueOf(bowsMode ? -75.0F : -38.0F));
            rArm.add(net.minecraft.nbt.FloatTag.valueOf(-14.0F));
            rArm.add(net.minecraft.nbt.FloatTag.valueOf(0.0F));
            net.minecraft.nbt.ListTag lArm = new net.minecraft.nbt.ListTag();
            lArm.add(net.minecraft.nbt.FloatTag.valueOf(-28.0F));
            lArm.add(net.minecraft.nbt.FloatTag.valueOf(18.0F));
            lArm.add(net.minecraft.nbt.FloatTag.valueOf(0.0F));
            pose.put("RightArm", rArm);
            pose.put("LeftArm", lArm);
            nbt.put("Pose", pose);
            stand.load(nbt);
            stand.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(SUITS[i], ArmorItem.Type.HELMET, airborne));
            stand.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(SUITS[i], ArmorItem.Type.CHESTPLATE, airborne));
            stand.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(SUITS[i], ArmorItem.Type.LEGGINGS, airborne));
            stand.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(SUITS[i], ArmorItem.Type.BOOTS, airborne));

            if (bowsMode) {
                var bwItem = SCContent7.bow(bowTypes[i]).get();
                ItemStack bw = new ItemStack(bwItem);
                bwItem.charge(bw, bwItem.getMaxEnergy(bw), bwItem.getTier(bw), false);
                if (bowTypes[i] == com.sc.equipment.BowType.SINGULAR) {
                    com.sc.item.EnergyBowSC.setScheme(bw, SingularScheme.A);
                }
                stand.setItemSlot(EquipmentSlot.MAINHAND, bw);
                stand.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            } else {
                var shItem = SCContent7.shield(shieldTypes[i]).get();
                ItemStack sh = new ItemStack(shItem);
                shItem.charge(sh, shItem.getMaxEnergy(sh), shItem.getTier(sh), false);
                if (shieldTypes[i] == com.sc.equipment.ShieldType.SINGULAR) {
                    com.sc.item.EnergyShieldSC.setScheme(sh, SingularScheme.A);
                }
                ItemStack main = switch (i) {
                    case 0 -> makeWeapon(BladeType.NANO, false, false);
                    case 1 -> makeWeapon(BladeType.QUANTUM, true, false);
                    case 2 -> {
                        var empItem = SCContent7.EMP_GUN_M.get();
                        ItemStack emp = new ItemStack(empItem);
                        empItem.charge(emp, empItem.getMaxEnergy(emp), empItem.getTier(emp), false);
                        yield emp;
                    }
                    default -> makeWeapon(BladeType.SINGULAR, true, false);
                };
                stand.setItemSlot(EquipmentSlot.MAINHAND, main);
                stand.setItemSlot(EquipmentSlot.OFFHAND, sh);
            }
            sl.addFreshEntity(stand);
        }
        if (camRig != null) {
            camRig.setPos(0.0D, STUDIO_Y + 1.0D, 2.75D);
            setRigAngles(camRig, 180.0F, 6.0F);
        }
    }
}
