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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * Dynamically displays EU, mandatory Liquid Helium (He), Core Deuterium (D2),
 * and every extra gas unlocked by installed chips (Kr, O2, H2, Ar, D2O, SM).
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
            ArmorKeyBindsSC.tick(mc);
        }
    }

    private record GasStat(String id, String label, int amt, int max, int barColor, int textColor) {
        int pct() { return max > 0 ? amt * 100 / max : 0; }
    }

    private static String shortGasRu(String gas) {
        return switch (gas) {
            case "krypton" -> "Криптон (Kr)";
            case "oxygen" -> "Кислород (O2)";
            case "hydrogen" -> "Водород (H2)";
            case "argon" -> "Аргон (Ar)";
            case "heavy_water" -> "Тяж. вода (D2O)";
            case "singular_matter" -> "Синг. мат. (СМ)";
            case "deuterium" -> "Дейтерий (D2)";
            case "liquid_helium" -> "Гелий (He)";
            default -> gas;
        };
    }

    private static int gasBarColor(String gas) {
        return switch (gas) {
            case "krypton" -> 0xFF47C784;
            case "oxygen" -> 0xFF5FAEF0;
            case "hydrogen" -> 0xFF4594E8;
            case "argon" -> 0xFF7B6CE0;
            case "heavy_water" -> 0xFF3FB8B0;
            case "singular_matter" -> 0xFFB854DE;
            case "deuterium" -> 0xFFE09838;
            default -> 0xFF4CCCE0;
        };
    }

    private static int gasTextColor(String gas) {
        return switch (gas) {
            case "krypton" -> 0xFF8EE8B8;
            case "oxygen" -> 0xFF9ED4FF;
            case "hydrogen" -> 0xFF8EC2FF;
            case "argon" -> 0xFFB8AEFF;
            case "heavy_water" -> 0xFF8AE2DC;
            case "singular_matter" -> 0xFFE0A2F5;
            case "deuterium" -> 0xFFFFCA78;
            default -> 0xFF9AE8F5;
        };
    }

    private static void renderHud(GuiGraphics g, DeltaTracker delta) {
        if (!hudEnabled) return;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator() || mc.options.hideGui) return;

        boolean wearingAny = false;
        long euSum = 0, euMax = 0;
        int heSum = 0, heMax = 0;
        int maxHeatPct = 0;
        boolean anyJam = false;
        boolean anyOverheat = false;
        List<ArmorChipKind> activeChips = new ArrayList<>();
        Map<String, int[]> extraGases = new LinkedHashMap<>();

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
                int hPct = a.getHeatPercent(s);
                if (hPct > maxHeatPct) maxHeatPct = hPct;
                boolean jam = ItemEnergyArmorSC.isJammed(s);
                boolean over = ItemEnergyArmorSC.isOverheated(s);
                anyJam |= jam;
                anyOverheat |= over;
                pieceCol[i] = (jam || over) ? 0xFFE84C5E
                        : (e <= 0 || he <= 0) ? 0xFFE09A38
                        : (e * 100L < em * 15L) ? 0xFFE6C24C : 0xFF48CBE0;

                // Collect every extra dynamic gas unlocked on worn armor (krypton, oxygen, hydrogen, argon, heavy_water, singular_matter)
                for (String gas : a.getUnlockedGases(s)) {
                    if ("liquid_helium".equals(gas) || "deuterium".equals(gas)) continue;
                    int cap = a.getGasCapacityMb(s, gas);
                    if (cap <= 0) continue;
                    int[] pair = extraGases.computeIfAbsent(gas, k -> new int[2]);
                    pair[0] += a.getGasMb(s, gas);
                    pair[1] += cap;
                }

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

        List<GasStat> extraList = new ArrayList<>();
        for (var entry : extraGases.entrySet()) {
            String id = entry.getKey();
            int[] v = entry.getValue();
            extraList.add(new GasStat(id, shortGasRu(id), v[0], v[1], gasBarColor(id), gasTextColor(id)));
        }

        Font font = mc.font;
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        int d2Pct = 0;
        if (core != null && chest.getItem() instanceof ItemEnergyArmorSC ca) {
            int d2 = ca.getGasMb(chest, "deuterium");
            int d2Max = Math.max(1, ca.getGasCapacityMb(chest, "deuterium"));
            d2Pct = d2 * 100 / d2Max;
        }

        int x = 6, y = 6, w = 152;
        int heatRowY = 33;
        int coreRowY = 47;
        int curY = core != null ? 64 : 58;
        int extraStartY = curY;
        curY += extraList.size() * 14;
        int chipsY = curY + 1;
        if (!activeChips.isEmpty()) curY += 13;
        int panelH = Math.max(60, curY + 3);

        int euPct = euMax > 0 ? (int) (euSum * 100L / euMax) : 0;
        int hePct = heMax > 0 ? (heSum * 100 / heMax) : 0;

        final boolean alert = anyJam || anyOverheat;
        final boolean hasCore = core != null;
        final int euFill = Math.round(118 * euPct / 100.0F);
        final int heFill = Math.round(118 * hePct / 100.0F);
        final int heatFill = Math.round(118 * maxHeatPct / 100.0F);
        final int heatBarCol = (anyOverheat || maxHeatPct >= 80) ? 0xFFE84C5E
                : maxHeatPct >= 50 ? 0xFFE6A838 : 0xFF45C47A;
        final int d2Fill = Math.round(118 * d2Pct / 100.0F);
        final int hePctF = hePct;
        final int d2PctF = d2Pct;
        final int hFinal = panelH;
        final int extraYFinal = extraStartY;

        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + hFinal, alert ? 0xCCDF4656 : 0xCC2C5D73);
            g.fill(x + 1, y + 1, x + w - 1, y + hFinal - 1, 0xD40A131C);

            // Mini armored suit silhouette (head, chest, legs, boots)
            g.fill(x + 9, y + 7, x + 17, y + 14, pieceCol[0]);
            g.fill(x + 6, y + 16, x + 20, y + 29, pieceCol[1]);
            g.fill(x + 7, y + 31, x + 12, y + 41, pieceCol[2]);
            g.fill(x + 14, y + 31, x + 19, y + 41, pieceCol[2]);
            g.fill(x + 6, y + 43, x + 12, y + 47, pieceCol[3]);
            g.fill(x + 14, y + 43, x + 19, y + 47, pieceCol[3]);

            // EU Bar
            g.fill(x + 26, y + 14, x + 144, y + 18, 0xFF152A36);
            if (euFill > 0) g.fill(x + 26, y + 14, x + 26 + euFill, y + 18, 0xFF3CC2DC);

            // He Cooling Bar
            g.fill(x + 26, y + 28, x + 144, y + 32, 0xFF152A36);
            if (heFill > 0) g.fill(x + 26, y + 28, x + 26 + heFill, y + 32, hePctF > 0 ? 0xFF56CCE0 : 0xFFE84C5E);

            // Thermal Heat Bar (always visible!)
            g.fill(x + 26, y + heatRowY + 9, x + 144, y + heatRowY + 13, 0xFF1A1E24);
            if (heatFill > 0) g.fill(x + 26, y + heatRowY + 9, x + 26 + heatFill, y + heatRowY + 13, heatBarCol);

            // Deuterium (D2) Core Fuel Bar
            if (hasCore) {
                g.fill(x + 26, y + coreRowY + 10, x + 144, y + coreRowY + 14, 0xFF281D10);
                if (d2Fill > 0) g.fill(x + 26, y + coreRowY + 10, x + 26 + d2Fill, y + coreRowY + 14, d2PctF > 0 ? 0xFFE09838 : 0xFFE84C5E);
            }

            // Dynamic Chip Gas Bars (Kr, O2, H2, Ar, D2O, SM)
            for (int i = 0; i < extraList.size(); i++) {
                GasStat gs = extraList.get(i);
                int by = y + extraYFinal + i * 14 + 9;
                int fill = Math.round(118 * gs.pct() / 100.0F);
                g.fill(x + 26, by, x + 144, by + 3, 0xFF152430);
                if (fill > 0) g.fill(x + 26, by, x + 26 + fill, by + 3, gs.amt() > 0 ? gs.barColor() : 0xFFE84C5E);
            }
        });

        g.drawString(font, "EU: " + euPct + "%", x + 26, y + 5, 0xFFA2E8F5, true);
        g.drawString(font, "Гелий (He): " + hePct + "%", x + 26, y + 19, hePct > 0 ? 0xFFACEAF5 : 0xFFFF7A88, true);

        String heatLabel = anyOverheat ? ("ПЕРЕГРЕВ! " + maxHeatPct + "%") : ("Нагрев: " + maxHeatPct + "%");
        int heatTxtCol = (anyOverheat || maxHeatPct >= 80) ? 0xFFFF7A88
                : maxHeatPct >= 50 ? 0xFFFFCF7A : 0xFF8EE8B0;
        g.drawString(font, heatLabel, x + 26, y + heatRowY, heatTxtCol, true);

        if (anyJam) {
            g.drawString(font, "ЭМИ! Броня заглушена", x + 26, y + coreRowY, 0xFFFF7A88, true);
        } else if (core != null) {
            String coreLine = "D2: " + d2Pct + "% | "
                    + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest))
                    + " +" + core.euPerTick();
            g.drawString(font, coreLine, x + 26, y + coreRowY, d2Pct > 0 ? 0xFFFFCF7A : 0xFFFF7A88, true);
        } else {
            g.drawString(font, "Чипов: " + activeChips.size() + " | Меню [K]", x + 26, y + coreRowY, 0xFFA5BDC9, true);
        }

        // Dynamic Chip Gas Labels
        for (int i = 0; i < extraList.size(); i++) {
            GasStat gs = extraList.get(i);
            int ty = y + extraStartY + i * 14;
            int col = gs.amt() > 0 ? gs.textColor() : 0xFFFF7A88;
            g.drawString(font, gs.label() + ": " + gs.pct() + "%", x + 26, ty, col, true);
        }

        // Compact row of active chip icons at bottom of HUD
        if (!activeChips.isEmpty()) {
            for (int i = 0; i < activeChips.size(); i++) {
                g.pose().pushPose();
                g.pose().translate(x + 26 + i * 13, y + chipsY, 0);
                g.pose().scale(0.625F, 0.625F, 1.0F);
                g.renderItem(new ItemStack(SCContent7.chip(activeChips.get(i)).get()), 0, 0);
                g.pose().popPose();
            }
        }
    }
}
