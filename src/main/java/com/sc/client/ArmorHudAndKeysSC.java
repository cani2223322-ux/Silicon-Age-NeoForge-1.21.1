package com.sc.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sc.SiliconAgeMod;
import com.sc.client.gui.ArmorControlScreenSC;
import com.sc.client.gui.Gui3DShowcaseSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyShieldSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import com.sc.item.ToolModulesSC;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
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
 * Adaptive Armor & Equipment Telemetry HUD (pure GuiGraphics + live 3D worn suit):
 * - Automatically scales to fit any game window size (never overlaps the hotbar)
 * - Supports 2 display styles (Full 3D + Compact strip), custom scale, custom position, and toggle ON/OFF
 *   persisted via ArmorHudConfigSC and configurable from ArmorControlScreenSC [K] or HudPositionScreenSC.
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

    public record HudLayout(int drawX, int drawY, int scaledW, int scaledH, float scale, int logicalW, int logicalH) {}

    private static float lastComputedScale = 1.0F;

    private ArmorHudAndKeysSC() {}

    public static float getLastComputedScale() {
        return lastComputedScale;
    }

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
            if (mc.player == null) return;

            // Client-side Water/Lava Walk physics sync (matches ArmorLogicHandlerSC to prevent flight kicks)
            Player cp = mc.player;
            if (!cp.isShiftKeyDown() && !cp.isSpectator() && !cp.getAbilities().flying) {
                ItemStack boots = cp.getItemBySlot(EquipmentSlot.FEET);
                if (boots.getItem() instanceof ItemEnergyArmorSC armor
                        && armor.canUseChip(boots, ArmorChipKind.WATER_WALK)) {
                    net.minecraft.core.BlockPos below = net.minecraft.core.BlockPos.containing(cp.getX(), cp.getY() - 0.15, cp.getZ());
                    net.minecraft.world.level.material.FluidState fs = cp.level().getFluidState(below);
                    if ((fs.is(net.minecraft.tags.FluidTags.WATER) || fs.is(net.minecraft.tags.FluidTags.LAVA))
                            && cp.getDeltaMovement().y < 0.0) {
                        double vy = cp.level().getFluidState(cp.blockPosition()).isEmpty() ? 0.0 : 0.06;
                        cp.setDeltaMovement(cp.getDeltaMovement().x, vy, cp.getDeltaMovement().z);
                        cp.setOnGround(true);
                        cp.fallDistance = 0F;
                    }
                }
            }

            if (mc.screen != null) return;

            while (KEY_ARMOR_MENU.consumeClick()) {
                mc.setScreen(new ArmorControlScreenSC());
            }
            while (KEY_ARMOR_DASH.consumeClick()) {
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_DASH, 2, 0);
            }
            while (KEY_ARMOR_QUICK.consumeClick()) {
                if (mc.player.isShiftKeyDown()) {
                    ArmorHudConfigSC.toggleVisible();
                } else {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_QUICK_NV, 0, 0);
                }
            }
            ArmorKeyBindsSC.tick(mc);
        }

        @SubscribeEvent
        public static void onPlaySound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent event) {
            var snd = event.getSound();
            if (snd == null || !SiliconAgeMod.MODID.equals(snd.getLocation().getNamespace())) return;
            if (!com.sc.config.SCConfig.machineSounds()) {
                event.setSound(null);
                return;
            }
            double mul = com.sc.config.SCConfig.soundVolume();
            if (Math.abs(mul - 1.0) > 0.001) {
                final float scale = (float) Math.clamp(mul, 0.0, 2.0);
                event.setSound(new net.minecraft.client.resources.sounds.SoundInstance() {
                    @Override public net.minecraft.resources.ResourceLocation getLocation() { return snd.getLocation(); }
                    @Override public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager m) { return snd.resolve(m); }
                    @Override public net.minecraft.client.resources.sounds.Sound getSound() { return snd.getSound(); }
                    @Override public net.minecraft.sounds.SoundSource getSource() { return snd.getSource(); }
                    @Override public boolean isLooping() { return snd.isLooping(); }
                    @Override public boolean isRelative() { return snd.isRelative(); }
                    @Override public int getDelay() { return snd.getDelay(); }
                    @Override public float getVolume() { return snd.getVolume() * scale; }
                    @Override public float getPitch() { return snd.getPitch(); }
                    @Override public double getX() { return snd.getX(); }
                    @Override public double getY() { return snd.getY(); }
                    @Override public double getZ() { return snd.getZ(); }
                    @Override public Attenuation getAttenuation() { return snd.getAttenuation(); }
                });
            }
        }

        @SubscribeEvent
        public static void onClientLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            com.sc.client.gui.Gui3DShowcaseSC.clearCache();
            com.sc.client.gui.TokamakViewSC.resetScope();
            com.sc.client.gui.PlantationViewSC.clearMenu();
            com.sc.util.SCTooltipProviderSC.clearCache();
        }

        @SubscribeEvent
        public static void onClientLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
            if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide) {
                com.sc.client.gui.Gui3DShowcaseSC.clearCache();
                com.sc.client.gui.PlantationViewSC.clearMenu();
                com.sc.util.SCTooltipProviderSC.clearCache();
            }
        }

        @SubscribeEvent
        public static void onComputeFov(net.neoforged.neoforge.client.event.ComputeFovModifierEvent event) {
            Player p = event.getPlayer();
            if (p == null || !p.isUsingItem()) return;
            ItemStack use = p.getUseItem();
            if (!(use.getItem() instanceof EnergyBowSC.ItemEnergyBowSC)) return;
            float pull = EnergyBowSC.ItemEnergyBowSC.getDrawProgress(use, p, 0.0F);
            boolean scope = ToolModulesSC.isChipActive(use, com.sc.equipment.ToolChipKind.BOW_OPTIC_ZOOM);
            float zoomFactor = scope ? (1.0F - 0.44F * pull) : (1.0F - 0.15F * pull);
            event.setNewFovModifier(event.getNewFovModifier() * zoomFactor);
        }
    }

    private record GasStat(String id, String label, String shortCode, int amt, int max, int barColor, int textColor) {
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

    private static String codeGas(String gas) {
        return switch (gas) {
            case "krypton" -> "Kr";
            case "oxygen" -> "O2";
            case "hydrogen" -> "H2";
            case "argon" -> "Ar";
            case "heavy_water" -> "D2O";
            case "singular_matter" -> "СМ";
            case "deuterium" -> "D2";
            case "liquid_helium" -> "He";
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
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || p.isSpectator() || mc.options.hideGui) return;
        // ArmorControlScreenSC & HudPositionScreenSC render the live interactive HUD themselves above the dim/blur
        if (mc.screen instanceof ArmorControlScreenSC || mc.screen instanceof com.sc.client.gui.HudPositionScreenSC) return;
        if (!ArmorHudConfigSC.isVisible()) return;
        renderArmorHud(g, p, g.guiWidth(), g.guiHeight(), false);
    }

    /**
     * Renders the Armor & Equipment HUD with automatic/manual scaling and normalized positioning.
     * Used both by the live HUD layer and by HudPositionScreenSC for live drag preview.
     */
    public static HudLayout renderArmorHud(GuiGraphics g, Player p, int screenW, int screenH, boolean editorPreview) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        boolean wearingAny = false;
        long euSum = 0, euMax = 0;
        int heSum = 0, heMax = 0;
        int maxHeatPct = 0;
        boolean anyJam = false;
        boolean anyOverheat = false;
        List<ArmorChipKind> activeChips = new ArrayList<>();
        Map<String, int[]> extraGases = new LinkedHashMap<>();

        ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ItemStack legs = p.getItemBySlot(EquipmentSlot.LEGS);
        ItemStack feet = p.getItemBySlot(EquipmentSlot.FEET);

        for (EquipmentSlot eq : EQS) {
            ItemStack s = p.getItemBySlot(eq);
            if (s.getItem() instanceof ItemEnergyArmorSC a) {
                wearingAny = true;
                long e = a.getEnergy(s), em = Math.max(1L, a.getMaxEnergy(s));
                int he = a.getGasMb(s, "liquid_helium"), hem = Math.max(1, a.getGasCapacityMb(s, "liquid_helium"));
                euSum += e;
                euMax += em;
                heSum += he;
                heMax += hem;
                maxHeatPct = Math.max(maxHeatPct, a.getHeatPercent(s));
                anyJam |= ItemEnergyArmorSC.isJammed(s);
                anyOverheat |= ItemEnergyArmorSC.isOverheated(s);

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
            }
        }

        List<ItemStack> heldList = new ArrayList<>(2);
        if (ToolModulesSC.isModularEquipment(p.getMainHandItem())) heldList.add(p.getMainHandItem());
        if (ToolModulesSC.isModularEquipment(p.getOffhandItem()) && p.getOffhandItem() != p.getMainHandItem()) {
            heldList.add(p.getOffhandItem());
        }

        boolean demoMode = false;
        if (!wearingAny && heldList.isEmpty()) {
            if (!editorPreview) return null;
            wearingAny = true;
            demoMode = true;
            euSum = 100;
            euMax = 100;
            heSum = 100;
            heMax = 100;
        }

        List<GasStat> extraList = new ArrayList<>();
        for (var entry : extraGases.entrySet()) {
            String id = entry.getKey();
            int[] v = entry.getValue();
            extraList.add(new GasStat(id, shortGasRu(id), codeGas(id), v[0], v[1], gasBarColor(id), gasTextColor(id)));
        }

        ArmorCoreKind core = demoMode ? null : ItemEnergyArmorSC.getCore(chest);
        int d2Pct = 0;
        if (core != null && chest.getItem() instanceof ItemEnergyArmorSC ca) {
            int d2 = ca.getGasMb(chest, "deuterium");
            int d2Max = Math.max(1, ca.getGasCapacityMb(chest, "deuterium"));
            d2Pct = d2 * 100 / d2Max;
        }

        boolean compact = ArmorHudConfigSC.getStyle() == ArmorHudConfigSC.STYLE_COMPACT;
        int logicalW = compact ? 156 : 166;

        // Calculate exact logical height before drawing so auto-scale & positioning are exact
        int armorPanelH = 0;
        int extraStartY = 0;
        int chipsY = 0;
        if (wearingAny) {
            if (compact) {
                int h = 23; // EU / He / Heat compact row
                int limit1 = core != null ? 2 : 3;
                if (anyJam || core != null || !extraList.isEmpty()) {
                    h += 11;
                    if (extraList.size() > limit1) h += 10;
                }
                armorPanelH = h + 3;
            } else {
                int curY = core != null ? 64 : 58;
                extraStartY = curY;
                curY += extraList.size() * 14;
                chipsY = curY + 1;
                if (!activeChips.isEmpty()) curY += 13;
                armorPanelH = Math.max(66, curY + 3);
            }
        }

        int heldCardH = compact ? 16 : 26;
        int heldGap = compact ? 2 : 3;
        int logicalH = 0;
        if (wearingAny) {
            logicalH += armorPanelH;
            if (!heldList.isEmpty()) logicalH += compact ? 2 : 4;
        }
        if (!heldList.isEmpty()) {
            logicalH += heldList.size() * heldCardH + Math.max(0, heldList.size() - 1) * heldGap;
        }
        logicalH = Math.max(16, logicalH);

        // Compute adaptive scale (Auto or clamped Manual)
        float scale = computeScale(logicalW, logicalH, screenW, screenH, compact);
        lastComputedScale = scale;

        int scaledW = Math.max(1, Math.round(logicalW * scale));
        int scaledH = Math.max(1, Math.round(logicalH * scale));

        int margin = 4;
        int minX = margin;
        int maxX = Math.max(minX, screenW - scaledW - margin);
        int minY = margin;
        // Keep clear of the hotbar when pinned at default top or near bottom-center
        int bottomSafe = editorPreview ? margin : (ArmorHudConfigSC.getPosY() > 0.85F ? margin : 4);
        int maxY = Math.max(minY, screenH - scaledH - bottomSafe);

        int drawX = minX + Math.round((maxX - minX) * ArmorHudConfigSC.getPosX());
        int drawY = minY + Math.round((maxY - minY) * ArmorHudConfigSC.getPosY());

        g.pose().pushPose();
        g.pose().translate(drawX, drawY, 0.0F);
        g.pose().scale(scale, scale, 1.0F);

        int nextY = 0;
        int euPct = euMax > 0 ? (int) (euSum * 100L / euMax) : 0;
        int hePct = heMax > 0 ? (heSum * 100 / heMax) : 0;

        if (wearingAny) {
            if (compact) {
                renderCompactArmorPanel(g, font, logicalW, armorPanelH, euPct, hePct, maxHeatPct,
                        anyJam, anyOverheat, core, chest, d2Pct, extraList, demoMode);
            } else {
                renderFullArmorPanel(g, font, logicalW, armorPanelH, extraStartY, chipsY,
                        euPct, hePct, maxHeatPct, anyJam, anyOverheat, core, chest, d2Pct,
                        head, chest, legs, feet, extraList, activeChips, demoMode);
            }
            nextY = armorPanelH + (compact ? 2 : 4);
        }

        for (ItemStack ht : heldList) {
            if (compact) {
                renderCompactHeldCard(g, font, ht, nextY, logicalW, heldCardH);
            } else {
                renderFullHeldCard(g, font, ht, nextY, logicalW, heldCardH);
            }
            nextY += heldCardH + heldGap;
        }

        g.pose().popPose();
        return new HudLayout(drawX, drawY, scaledW, scaledH, scale, logicalW, logicalH);
    }

    private static float computeScale(int logicalW, int logicalH, int screenW, int screenH, boolean compact) {
        float maxFit = Math.min((screenW - 8.0F) / logicalW, (screenH - 12.0F) / logicalH);
        if (!ArmorHudConfigSC.isAutoScale()) {
            return Math.clamp(Math.min(ArmorHudConfigSC.getManualScale(), maxFit), 0.40F, 1.30F);
        }
        // Keep full 100% standard size on normal windows; shrink smoothly only when window is too small
        float maxWFrac = compact ? 0.40F : 0.36F;
        float availH = Math.max(48.0F, screenH - 52.0F);
        float auto = Math.min((screenW * maxWFrac) / logicalW, (availH * 0.86F) / logicalH);
        return Math.clamp(Math.min(auto, maxFit), 0.45F, 1.0F);
    }

    private static void renderFullArmorPanel(GuiGraphics g, Font font, int w, int panelH, int extraStartY, int chipsY,
                                             int euPct, int hePct, int maxHeatPct,
                                             boolean anyJam, boolean anyOverheat,
                                             ArmorCoreKind core, ItemStack chest, int d2Pct,
                                             ItemStack head, ItemStack chestStack, ItemStack legs, ItemStack feet,
                                             List<GasStat> extraList, List<ArmorChipKind> activeChips,
                                             boolean demoMode) {
        int barX = 44;
        int barW = 114;
        int heatRowY = 33;
        int coreRowY = 47;

        final boolean alert = anyJam || anyOverheat;
        final boolean hasCore = core != null;
        final int euFill = Math.round(barW * euPct / 100.0F);
        final int heFill = Math.round(barW * hePct / 100.0F);
        final int heatFill = Math.round(barW * maxHeatPct / 100.0F);
        final int heatBarCol = (anyOverheat || maxHeatPct >= 80) ? 0xFFE84C5E
                : maxHeatPct >= 50 ? 0xFFE6A838 : 0xFF45C47A;
        final int d2Fill = Math.round(barW * d2Pct / 100.0F);

        g.drawManaged(() -> {
            g.fill(0, 0, w, panelH, alert ? 0xCCDF4656 : 0xCC2C5D73);
            g.fill(1, 1, w - 1, panelH - 1, 0xD40A131C);

            // EU Bar
            g.fill(barX, 14, barX + barW, 18, 0xFF152A36);
            if (euFill > 0) g.fill(barX, 14, barX + euFill, 18, 0xFF3CC2DC);

            // He Cooling Bar
            g.fill(barX, 28, barX + barW, 32, 0xFF152A36);
            if (heFill > 0) g.fill(barX, 28, barX + heFill, 32, hePct > 0 ? 0xFF56CCE0 : 0xFFE84C5E);

            // Thermal Heat Bar
            g.fill(barX, heatRowY + 9, barX + barW, heatRowY + 13, 0xFF1A1E24);
            if (heatFill > 0) g.fill(barX, heatRowY + 9, barX + heatFill, heatRowY + 13, heatBarCol);

            // Deuterium Core Fuel Bar
            if (hasCore) {
                g.fill(barX, coreRowY + 10, barX + barW, coreRowY + 14, 0xFF281D10);
                if (d2Fill > 0) g.fill(barX, coreRowY + 10, barX + d2Fill, coreRowY + 14, d2Pct > 0 ? 0xFFE09838 : 0xFFE84C5E);
            }

            for (int i = 0; i < extraList.size(); i++) {
                GasStat gs = extraList.get(i);
                int by = extraStartY + i * 14 + 9;
                int fill = Math.round(barW * gs.pct() / 100.0F);
                g.fill(barX, by, barX + barW, by + 3, 0xFF152430);
                if (fill > 0) g.fill(barX, by, barX + fill, by + 3, gs.amt() > 0 ? gs.barColor() : 0xFFE84C5E);
            }
        });

        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        float yaw = (-22.0F + anim * 0.65F) % 360.0F;
        Gui3DShowcaseSC.renderArmorMannequin3D(
                g, 4, 4, 36, 58,
                yaw, 4.0F, anim, !alert, !demoMode,
                head, chestStack, legs, feet
        );

        g.drawString(font, "EU: " + euPct + "%", barX, 5, 0xFFA2E8F5, true);
        g.drawString(font, "Гелий (He): " + hePct + "%", barX, 19, hePct > 0 ? 0xFFACEAF5 : 0xFFFF7A88, true);

        String heatLabel = anyOverheat ? ("ПЕРЕГРЕВ! " + maxHeatPct + "%") : ("Нагрев: " + maxHeatPct + "%");
        int heatTxtCol = (anyOverheat || maxHeatPct >= 80) ? 0xFFFF7A88
                : maxHeatPct >= 50 ? 0xFFFFCF7A : 0xFF8EE8B0;
        g.drawString(font, heatLabel, barX, heatRowY, heatTxtCol, true);

        if (demoMode) {
            g.drawString(font, "Предпросмотр HUD | [K]", barX, coreRowY, 0xFFA5BDC9, true);
        } else if (anyJam) {
            g.drawString(font, "ЭМИ! Броня заглушена", barX, coreRowY, 0xFFFF7A88, true);
        } else if (core != null) {
            String coreLine = "D2: " + d2Pct + "% | "
                    + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest))
                    + " +" + core.euPerTick();
            g.drawString(font, coreLine, barX, coreRowY, d2Pct > 0 ? 0xFFFFCF7A : 0xFFFF7A88, true);
        } else {
            g.drawString(font, "Чипов: " + activeChips.size() + " | [K]", barX, coreRowY, 0xFFA5BDC9, true);
        }

        for (int i = 0; i < extraList.size(); i++) {
            GasStat gs = extraList.get(i);
            int ty = extraStartY + i * 14;
            int col = gs.amt() > 0 ? gs.textColor() : 0xFFFF7A88;
            g.drawString(font, gs.label() + ": " + gs.pct() + "%", barX, ty, col, true);
        }

        if (!activeChips.isEmpty()) {
            for (int i = 0; i < activeChips.size(); i++) {
                g.pose().pushPose();
                g.pose().translate(barX + i * 13, chipsY, 0);
                g.pose().scale(0.625F, 0.625F, 1.0F);
                g.renderItem(new ItemStack(SCContent7.chip(activeChips.get(i)).get()), 0, 0);
                g.pose().popPose();
            }
        }
    }

    private static void renderCompactArmorPanel(GuiGraphics g, Font font, int w, int panelH,
                                                int euPct, int hePct, int maxHeatPct,
                                                boolean anyJam, boolean anyOverheat,
                                                ArmorCoreKind core, ItemStack chest, int d2Pct,
                                                List<GasStat> extraList, boolean demoMode) {
        final boolean alert = anyJam || anyOverheat;
        final int colW = 46;
        final int euFill = Math.round(colW * euPct / 100.0F);
        final int heFill = Math.round(colW * hePct / 100.0F);
        final int heatFill = Math.round(colW * maxHeatPct / 100.0F);
        final int heatBarCol = (anyOverheat || maxHeatPct >= 80) ? 0xFFE84C5E
                : maxHeatPct >= 50 ? 0xFFE6A838 : 0xFF45C47A;

        g.drawManaged(() -> {
            g.fill(0, 0, w, panelH, alert ? 0xCCDF4656 : 0xCC2C5D73);
            g.fill(1, 1, w - 1, panelH - 1, 0xD40A131C);

            // 3 compact mini-bars side by side: EU | He | Heat
            g.fill(5, 14, 5 + colW, 18, 0xFF152A36);
            if (euFill > 0) g.fill(5, 14, 5 + euFill, 18, 0xFF3CC2DC);

            g.fill(55, 14, 55 + colW, 18, 0xFF152A36);
            if (heFill > 0) g.fill(55, 14, 55 + heFill, 18, hePct > 0 ? 0xFF56CCE0 : 0xFFE84C5E);

            g.fill(105, 14, 105 + colW, 18, 0xFF1A1E24);
            if (heatFill > 0) g.fill(105, 14, 105 + heatFill, 18, heatBarCol);
        });

        g.drawString(font, "EU:" + euPct + "%", 5, 4, 0xFFA2E8F5, true);
        g.drawString(font, "He:" + hePct + "%", 55, 4, hePct > 0 ? 0xFFACEAF5 : 0xFFFF7A88, true);
        int heatTxtCol = (anyOverheat || maxHeatPct >= 80) ? 0xFFFF7A88
                : maxHeatPct >= 50 ? 0xFFFFCF7A : 0xFF8EE8B0;
        g.drawString(font, (anyOverheat ? "!!" : "Т:") + maxHeatPct + "%", 105, 4, heatTxtCol, true);

        int ry = 22;
        if (anyJam) {
            g.drawString(font, "ЭМИ! Броня заглушена", 5, ry, 0xFFFF7A88, true);
            return;
        }
        if (demoMode) {
            return;
        }
        if (core != null || !extraList.isEmpty()) {
            StringBuilder row1 = new StringBuilder();
            if (core != null) {
                row1.append("D2:").append(d2Pct).append("% ");
            }
            int limit1 = core != null ? 2 : 3;
            for (int i = 0; i < Math.min(limit1, extraList.size()); i++) {
                GasStat gs = extraList.get(i);
                if (!row1.isEmpty()) row1.append(" ");
                row1.append(gs.shortCode()).append(":").append(gs.pct()).append("%");
            }
            g.drawString(font, row1.toString().trim(), 5, ry, core != null ? 0xFFFFCF7A : 0xFFA2E8F5, true);
            if (extraList.size() > limit1) {
                StringBuilder row2 = new StringBuilder();
                for (int i = limit1; i < Math.min(limit1 + 3, extraList.size()); i++) {
                    GasStat gs = extraList.get(i);
                    if (!row2.isEmpty()) row2.append(" ");
                    row2.append(gs.shortCode()).append(":").append(gs.pct()).append("%");
                }
                g.drawString(font, row2.toString(), 5, ry + 10, 0xFF9ED4FF, true);
            }
        }
    }

    private static String heldExtraText(ItemStack ht) {
        if (ht.getItem() instanceof ItemBladeSC) {
            return ItemBladeSC.isActive(ht) ? "ВКЛ" : "ВЫКЛ";
        }
        if (ht.getItem() instanceof ItemDrillSC d) {
            int sz = 2 * d.getAreaRadius(ht) + 1;
            return sz + "x" + sz;
        }
        if (ht.getItem() instanceof ItemSawSC sw) {
            return ToolModulesSC.hasChip(ht, ToolChipKind.SAW_FELL)
                    ? (sw.isTreeMode(ht) ? "Валка" : "1 блок")
                    : "1 блок";
        }
        if (ht.getItem() instanceof ItemEmpGunSC gun) {
            return gun.getMode(ht).ruName;
        }
        if (ht.getItem() instanceof EnergyShieldSC.ItemEnergyShieldSC sh) {
            if (EnergyShieldSC.isEnergyFieldLive(ht)) {
                boolean priv = EnergyShieldSC.isFieldPrivate(ht);
                return (priv ? "Приват R" : "Поле R") + EnergyShieldSC.getFieldRadius(ht);
            }
            return Math.round(sh.getShieldType().blockArcDeg()) + "°";
        }
        if (ht.getItem() instanceof EnergyBowSC.ItemEnergyBowSC) {
            return EnergyBowSC.ItemEnergyBowSC.activeModeShortRu(ht);
        }
        return "";
    }

    private static void renderFullHeldCard(GuiGraphics g, Font font, ItemStack ht, int ty, int w, int th) {
        int euPct = 0;
        if (ht.getItem() instanceof IEnergyItemSC eu) {
            euPct = (int) (eu.getEnergy(ht) * 100L / Math.max(1L, eu.getMaxEnergy(ht)));
        }
        int heatPct = ToolModulesSC.getHeatPercent(ht);
        String title = ToolModulesSC.getEquipmentCategoryRu(ht) + " T" + ToolModulesSC.getEquipmentTier(ht);
        String extra = heldExtraText(ht);
        String line1 = title + (extra.isEmpty() ? "" : (" | " + extra));
        String line2 = "EU:" + euPct + "% | Нагр:" + heatPct + "% | [K]";

        g.drawManaged(() -> {
            g.fill(0, ty, w, ty + th, 0xCC705226);
            g.fill(1, ty + 1, w - 1, ty + th - 1, 0xD40A131C);
        });
        g.renderItem(ht, 5, ty + 5);
        g.drawString(font, line1, 25, ty + 4, 0xFFFFD07A, true);
        g.drawString(font, line2, 25, ty + 14, 0xFFA2E8F5, true);
    }

    private static void renderCompactHeldCard(GuiGraphics g, Font font, ItemStack ht, int ty, int w, int th) {
        int euPct = 0;
        if (ht.getItem() instanceof IEnergyItemSC eu) {
            euPct = (int) (eu.getEnergy(ht) * 100L / Math.max(1L, eu.getMaxEnergy(ht)));
        }
        String title = ToolModulesSC.getEquipmentCategoryRu(ht) + " T" + ToolModulesSC.getEquipmentTier(ht);
        String extra = heldExtraText(ht);
        String line = title + (extra.isEmpty() ? "" : (" " + extra)) + " | " + euPct + "%";

        g.drawManaged(() -> {
            g.fill(0, ty, w, ty + th, 0xCC705226);
            g.fill(1, ty + 1, w - 1, ty + th - 1, 0xD40A131C);
        });
        g.pose().pushPose();
        g.pose().translate(3, ty + 3, 0);
        g.pose().scale(0.625F, 0.625F, 1.0F);
        g.renderItem(ht, 0, 0);
        g.pose().popPose();
        g.drawString(font, line, 16, ty + 4, 0xFFFFD07A, true);
    }
}
