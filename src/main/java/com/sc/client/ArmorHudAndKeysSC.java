package com.sc.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sc.SiliconAgeMod;
import com.sc.client.gui.ArmorControlScreenSC;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.lwjgl.glfw.GLFW;

/**
 * Compact top-left Armor Telemetry HUD (Variant H1, pure GuiGraphics) + Keybinds:
 * - [K]: Open Armor Control Console (ArmorControlScreenSC)
 * - [R]: Trigger Kinetic / Phase Dash
 * - [V]: Quick-toggle Night Vision (Shift+V toggles HUD visibility)
 */
public final class ArmorHudAndKeysSC {

    public static final String CATEGORY = "key.categories.siliconage";

    public static final KeyMapping KEY_ARMOR_MENU = new KeyMapping(
            "key.siliconage.armor_menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);
    public static final KeyMapping KEY_ARMOR_DASH = new KeyMapping(
            "key.siliconage.armor_dash", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping KEY_ARMOR_QUICK = new KeyMapping(
            "key.siliconage.armor_quick", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);

    private static final EquipmentSlot[] EQS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static boolean hudEnabled = true;

    private ArmorHudAndKeysSC() {}

    @EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY_ARMOR_MENU);
            event.register(KEY_ARMOR_DASH);
            event.register(KEY_ARMOR_QUICK);
        }

        @SubscribeEvent
        public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.HOTBAR, SiliconAgeMod.id("armor_hud"), ArmorHudAndKeysSC::renderHud);
        }
    }

    @EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
    public static final class GameBus {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;

            while (KEY_ARMOR_MENU.consumeClick()) {
                mc.setScreen(new ArmorControlScreenSC());
            }
            while (KEY_ARMOR_DASH.consumeClick()) {
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_DASH, 2, 0);
            }
            while (KEY_ARMOR_QUICK.consumeClick()) {
                if (mc.player.isShiftKeyDown()) {
                    hudEnabled = !hudEnabled;
                } else {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_QUICK_NV, 0, 0);
                }
            }
        }
    }

    private static void renderHud(GuiGraphics g, DeltaTracker delta) {
        if (!hudEnabled) return;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator() || mc.options.hideGui) return;

        boolean wearingAny = false;
        long euSum = 0, euMax = 0;
        int heSum = 0, heMax = 0;
        boolean anyJam = false;
        List<ArmorChipKind> activeChips = new ArrayList<>();

        int[] pieceCol = new int[4];
        for (int i = 0; i < 4; i++) {
            ItemStack s = p.getItemBySlot(EQS[i]);
            if (s.getItem() instanceof ItemEnergyArmorSC a) {
                wearingAny = true;
                long e = a.getEnergy(s), em = Math.max(1L, a.getMaxEnergy(s));
                int he = a.getGasMb(s, "liquid_helium"), hem = Math.max(1, a.getGasCapacityMb(s, "liquid_helium"));
                euSum += e;
                euMax += em;
                heSum += he;
                heMax += hem;
                boolean jam = ItemEnergyArmorSC.isJammed(s);
                anyJam |= jam;
                pieceCol[i] = jam ? 0xFFFF4A5E
                        : (e <= 0 || he <= 0) ? 0xFFFFAA30
                        : (e * 100L < em * 15L) ? 0xFFFFD84D : 0xFF4CE8FF;
                for (ArmorChipKind c : ItemEnergyArmorSC.getInstalledChips(s)) {
                    if (a.canUseChip(s, c) && activeChips.size() < 8) {
                        activeChips.add(c);
                    }
                }
            } else {
                pieceCol[i] = 0xFF283844;
            }
        }
        if (!wearingAny) return;

        Font font = mc.font;
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        int d2Pct = 0;
        if (core != null && chest.getItem() instanceof ItemEnergyArmorSC ca) {
            int d2 = ca.getGasMb(chest, "deuterium");
            int d2Max = Math.max(1, ca.getGasCapacityMb(chest, "deuterium"));
            d2Pct = d2 * 100 / d2Max;
        }

        int x = 6, y = 6, w = 148;
        int h = (core != null ? 58 : 48) + (activeChips.isEmpty() ? 0 : 12);
        int euPct = euMax > 0 ? (int) (euSum * 100L / euMax) : 0;
        int hePct = heMax > 0 ? (heSum * 100 / heMax) : 0;

        final boolean jammed = anyJam;
        final boolean hasCore = core != null;
        final int euFill = Math.round(114 * euPct / 100.0F);
        final int heFill = Math.round(114 * hePct / 100.0F);
        final int d2Fill = Math.round(114 * d2Pct / 100.0F);
        final int hePctF = hePct;
        final int d2PctF = d2Pct;
        final int panelH = h;

        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + panelH, jammed ? 0xCCFF4050 : 0xCC2C6882);
            g.fill(x + 1, y + 1, x + w - 1, y + panelH - 1, 0xCC09131C);

            // Mini armored suit silhouette (head, chest, legs, boots)
            g.fill(x + 9, y + 7, x + 17, y + 14, pieceCol[0]);
            g.fill(x + 6, y + 16, x + 20, y + 29, pieceCol[1]);
            g.fill(x + 7, y + 31, x + 12, y + 41, pieceCol[2]);
            g.fill(x + 14, y + 31, x + 19, y + 41, pieceCol[2]);
            g.fill(x + 6, y + 43, x + 12, y + 47, pieceCol[3]);
            g.fill(x + 14, y + 43, x + 19, y + 47, pieceCol[3]);

            // EU Bar
            g.fill(x + 26, y + 14, x + 140, y + 18, 0xFF152A36);
            if (euFill > 0) g.fill(x + 26, y + 14, x + 26 + euFill, y + 18, 0xFF42E2FF);

            // He Cooling Bar
            g.fill(x + 26, y + 28, x + 140, y + 32, 0xFF152A36);
            if (heFill > 0) g.fill(x + 26, y + 28, x + 26 + heFill, y + 32, hePctF > 0 ? 0xFF74F2FF : 0xFFFF5060);

            // Deuterium (D2) Core Fuel Bar
            if (hasCore) {
                g.fill(x + 26, y + 46, x + 140, y + 50, 0xFF281D10);
                if (d2Fill > 0) g.fill(x + 26, y + 46, x + 26 + d2Fill, y + 50, d2PctF > 0 ? 0xFFFFA838 : 0xFFFF5060);
            }
        });

        g.drawString(font, "EU: " + euPct + "%", x + 26, y + 5, 0xFF72EEFF, false);
        g.drawString(font, "He (Охл.): " + hePct + "%", x + 26, y + 19, hePct > 0 ? 0xFF9AF5FF : 0xFFFF6878, false);

        if (anyJam) {
            g.drawString(font, "ЭМИ! Броня заглушена", x + 26, y + 36, 0xFFFF6878, false);
        } else if (core != null) {
            String coreLine = "D2: " + d2Pct + "% | "
                    + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest))
                    + " +" + core.euPerTick();
            g.drawString(font, coreLine, x + 26, y + 36, d2Pct > 0 ? 0xFFFFC54D : 0xFFFF6878, false);
        } else {
            g.drawString(font, "Чипов: " + activeChips.size() + " | Меню [K]", x + 26, y + 36, 0xFF9AB4C2, false);
        }

        // Compact row of active chip icons at bottom of HUD
        if (!activeChips.isEmpty()) {
            int iconY = y + (core != null ? 53 : 45);
            for (int i = 0; i < activeChips.size(); i++) {
                g.pose().pushPose();
                g.pose().translate(x + 26 + i * 13, iconY, 0);
                g.pose().scale(0.625F, 0.625F, 1.0F);
                g.renderItem(new ItemStack(SCContent7.chip(activeChips.get(i)).get()), 0, 0);
                g.pose().popPose();
            }
        }
    }
}
