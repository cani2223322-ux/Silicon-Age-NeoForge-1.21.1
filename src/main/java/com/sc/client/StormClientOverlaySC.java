package com.sc.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import com.sc.substrate.SubstrateDimensionSC;
import com.sc.substrate.SubstrateEmpStormSC;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * 1.7.10-parity shader-safe EMP Storm client visuals & sound (pure GuiGraphics + RenderSystem, shader-safe):
 * - Running scanlines (textures/misc/storm_scan.png) under open sky during storm
 * - Violet-white pulse flash (stronger under open sky, dimmer under cover) + SCSounds.STORM_CRACKLE
 * - Periodic static crackle under open sky during storm
 * - Compact top-center HUD banner: warning countdown / storm timer + cover indicator
 */
public final class StormClientOverlaySC {

    private static final ResourceLocation SCAN_TEX = SiliconAgeMod.id("textures/misc/storm_scan.png");
    private static final int FLASH_TICKS = 12;

    private static volatile int phase = SubstrateEmpStormSC.PHASE_CALM;
    private static volatile int remainingTicks = 0;
    private static volatile int flashRemaining = 0;
    private static volatile boolean pendingPulseSound = false;

    private static float skyVisibility = 0.0F;
    private static volatile boolean serverCovered = false;

    private StormClientOverlaySC() {}

    private static void installHandler() {
        SCNetwork.setClientStormHandler(payload -> {
            phase = payload.phase();
            remainingTicks = Math.max(0, payload.remainingTicks());
            serverCovered = payload.covered();
            if (payload.pulse()) {
                flashRemaining = FLASH_TICKS;
                pendingPulseSound = true;
            }
        });
    }

    public static void reset() {
        phase = SubstrateEmpStormSC.PHASE_CALM;
        remainingTicks = 0;
        flashRemaining = 0;
        pendingPulseSound = false;
        skyVisibility = 0.0F;
        serverCovered = false;
    }

    public static int currentPhase() { return phase; }

    @EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
            installHandler();
            event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, SiliconAgeMod.id("emp_storm_overlay"),
                    StormClientOverlaySC::renderStormScreenEffects);
            event.registerAbove(VanillaGuiLayers.HOTBAR, SiliconAgeMod.id("emp_storm_hud"),
                    StormClientOverlaySC::renderStormHudBanner);
        }
    }

    @EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
    public static final class GameBus {
        @SubscribeEvent
        public static void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
            reset();
        }

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            Player p = mc.player;
            if (p == null || mc.level == null || !SubstrateDimensionSC.isSubstrate(mc.level)) {
                if (phase != SubstrateEmpStormSC.PHASE_CALM || flashRemaining > 0) reset();
                return;
            }

            if (remainingTicks > 0) remainingTicks--;
            if (flashRemaining > 0) flashRemaining--;

            int solid = SubstrateEmpStormSC.countSolidCoverAbove(mc.level, p.blockPosition());
            boolean covered = serverCovered || solid >= SubstrateEmpStormSC.COVER_BLOCKS;
            float targetSky = (!covered && phase == SubstrateEmpStormSC.PHASE_STORM) ? 1.0F
                    : (!covered && phase == SubstrateEmpStormSC.PHASE_WARNING ? 0.35F : 0.0F);
            skyVisibility += (targetSky - skyVisibility) * 0.12F;
            if (Math.abs(skyVisibility) < 0.005F) skyVisibility = 0.0F;

            if (pendingPulseSound) {
                pendingPulseSound = false;
                float vol = covered ? 0.35F : 0.95F;
                mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(),
                        SCSounds.STORM_CRACKLE.get(), SoundSource.WEATHER, vol, 0.95F + mc.level.random.nextFloat() * 0.15F, false);
            } else if (phase == SubstrateEmpStormSC.PHASE_STORM && !covered
                    && mc.level.random.nextInt(95) == 0) {
                mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(),
                        SCSounds.STORM_CRACKLE.get(), SoundSource.WEATHER, 0.30F, 0.85F + mc.level.random.nextFloat() * 0.3F, false);
            }
        }
    }

    private static void renderStormScreenEffects(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (!SubstrateDimensionSC.isSubstrate(mc.level)) return;

        int w = g.guiWidth();
        int h = g.guiHeight();

        // 1. Subtle violet atmospheric tint + running scanlines under open sky
        if (skyVisibility > 0.01F) {
            int tintA = (int) (skyVisibility * (phase == SubstrateEmpStormSC.PHASE_STORM ? 42 : 18));
            if (tintA > 0) {
                g.fill(0, 0, w, h, (tintA << 24) | 0x4C1A7A);
            }
            float scanAlpha = skyVisibility * (phase == SubstrateEmpStormSC.PHASE_STORM ? 0.38F : 0.14F);
            float time = (mc.level.getGameTime() % 10000L) + delta.getGameTimeDeltaPartialTick(true);
            int vOff = (int) (time * 2.2F) & 127;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(0.86F, 0.66F, 1.0F, scanAlpha);
            for (int y = -vOff; y < h; y += 128) {
                for (int x = 0; x < w; x += 128) {
                    g.blit(SCAN_TEX, x, y, 0, 0, 128, 128, 128, 128);
                }
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // 2. Violet-white EMP pulse flash
        if (flashRemaining > 0) {
            float k = flashRemaining / (float) FLASH_TICKS;
            float maxA = serverCovered ? 0.16F : 0.48F;
            int a = Math.clamp((int) (k * k * maxA * 255.0F), 0, 220);
            if (a > 0) {
                g.fill(0, 0, w, h, (a << 24) | 0xE6D4FF);
            }
        }
    }

    private static void renderStormHudBanner(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (!SubstrateDimensionSC.isSubstrate(mc.level)) return;
        int p = phase;
        if (p == SubstrateEmpStormSC.PHASE_CALM) return;

        Font font = mc.font;
        String text;
        int col;
        if (p == SubstrateEmpStormSC.PHASE_WARNING) {
            int sec = Math.max(1, (remainingTicks + 19) / 20);
            text = "ЭМИ-БУРЯ ЧЕРЕЗ " + sec + " с";
            col = ((mc.level.getGameTime() / 10L) & 1L) == 0L ? 0xFFFFD040 : 0xFFFF8A30;
        } else {
            String cover = serverCovered ? " | УКРЫТИЕ" : " | ОТКРЫТОЕ НЕБО!";
            text = "ЭМИ-БУРЯ: " + SubstrateEmpStormSC.formatTime(remainingTicks) + cover;
            col = serverCovered ? 0xFFC890FF : 0xFFFF6E8A;
        }

        int tw = font.width(text);
        int bx = (g.guiWidth() - tw) / 2;
        int by = 8;
        int pad = 5;
        g.fill(bx - pad, by - 2, bx + tw + pad, by + 11, 0xA8101622);
        int borderCol = p == SubstrateEmpStormSC.PHASE_WARNING ? 0xFFD99A2B : 0xFFB068FF;
        g.fill(bx - pad, by - 2, bx + tw + pad, by - 1, borderCol);
        g.fill(bx - pad, by + 10, bx + tw + pad, by + 11, borderCol);
        g.drawString(font, text, bx, by + 1, col, true);
    }
}
