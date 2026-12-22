package com.sc.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sc.SiliconAgeMod;
import com.sc.client.gui.ArmorControlScreenSC;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.network.SCNetwork;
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
        int activeChips = 0;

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
                    if (a.canUseChip(s, c)) activeChips++;
                }
            } else {
                pieceCol[i] = 0xFF283844;
            }
        }
        if (!wearingAny) return;

        Font font = mc.font;
        int x = 6, y = 6, w = 132, h = 54;
        int euPct = euMax > 0 ? (int) (euSum * 100L / euMax) : 0;
        int hePct = heMax > 0 ? (heSum * 100 / heMax) : 0;

        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);

        final boolean jammed = anyJam;
        final int euFillFinal = Math.round(100 * euPct / 100.0F);
        final int heFillFinal = Math.round(100 * hePct / 100.0F);
        final int hePctFinal = hePct;

        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, jammed ? 0xCCFF4050 : 0xCC2C6882);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xCC09131C);

            // Mini armored suit silhouette (head, chest, legs, boots)
            g.fill(x + 9, y + 7, x + 17, y + 14, pieceCol[0]);
            g.fill(x + 6, y + 16, x + 20, y + 29, pieceCol[1]);
            g.fill(x + 7, y + 31, x + 12, y + 41, pieceCol[2]);
            g.fill(x + 14, y + 31, x + 19, y + 41, pieceCol[2]);
            g.fill(x + 6, y + 43, x + 12, y + 47, pieceCol[3]);
            g.fill(x + 14, y + 43, x + 19, y + 47, pieceCol[3]);

            // EU Bar
            g.fill(x + 26, y + 14, x + 126, y + 18, 0xFF152A36);
            if (euFillFinal > 0) g.fill(x + 26, y + 14, x + 26 + euFillFinal, y + 18, 0xFF42E2FF);

            // He Cooling Bar
            g.fill(x + 26, y + 28, x + 126, y + 32, 0xFF152A36);
            if (heFillFinal > 0) g.fill(x + 26, y + 28, x + 26 + heFillFinal, y + 32, hePctFinal > 0 ? 0xFF74F2FF : 0xFFFF5060);
        });

        g.drawString(font, "EU: " + euPct + "%", x + 26, y + 5, 0xFF72EEFF, false);
        g.drawString(font, "He: " + hePct + "%", x + 26, y + 19, hePct > 0 ? 0xFF9AF5FF : 0xFFFF6878, false);
        String line3 = anyJam ? "ЭМИ! Броня заглушена"
                : core != null
                ? ("Ядро " + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest)) + " +" + core.euPerTick())
                : ("Чипов: " + activeChips + " | [K]");
        g.drawString(font, line3, x + 26, y + 36, anyJam ? 0xFFFF6878 : core != null ? 0xFFFFC54D : 0xFF9AB4C2, false);
    }
}
