package com.sc.compat;

import com.sc.client.gui.Gui25DSceneSC;
import com.sc.client.gui.GuiEnergyGaugeSC;
import com.sc.client.gui.GuiHoloSC;
import com.sc.client.gui.MachineSceneRendererSC;
import com.sc.client.gui.TextFitSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.machine.MachineType;
import com.sc.util.TooltipSC;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Shared branded Silicon Age machine-interface renderer for JEI and EMI recipe views (1.7.10 NEI canon).
 * Renders the riveted steel chassis, inset title header with Tier badge, dark recessed holo viewport,
 * holo slot pockets, riveted fluid tanks, the machine's/generator's live 2.5D scene, animated cyan
 * progress bar, right-side GuiEnergyGaugeSC power pillar with ON switch, and Russian telemetry.
 * Strictly shader-safe (pure GuiGraphics/RenderType), zero U+00D7, zero guillemets.
 */
public final class SCRecipeViewRendererSC {

    public static final int W = 196;
    public static final int H = 98;

    public static final int HOLO_X = 5;
    public static final int HOLO_Y = 19;
    public static final int HOLO_W = 162;
    public static final int HOLO_H = 74;

    public static final int POWER_X = 170;
    public static final int POWER_BTN_Y = 19;
    public static final int POWER_GAUGE_Y = 29;
    public static final int POWER_W = 21;
    public static final int POWER_GAUGE_H = 64;

    public static final int TANK_W = 10;
    public static final int TANK_H = 38;
    public static final int TANK_Y = 26;

    private static final int BORDER = 0xFF242D35;
    private static final int LIGHT = 0xFFD8E1E8;
    private static final int SHADOW = 0xFF53616D;
    private static final int STEEL_TOP = 0xFFA8B5C0;
    private static final int STEEL_BOTTOM = 0xFF84939F;

    private record SceneSpec(String id, int w, int h) {}

    public record Pos(int x, int y) {}

    public record Rect(int x, int y, int w, int h) {}

    private SCRecipeViewRendererSC() {
    }

    // ------------------------------------------------------------------ Shared Slot / Tank / Scene Geometry

    public static Pos inputItemPos(int index, int total) {
        int clamped = Math.max(1, Math.min(3, total));
        int y = switch (clamped) {
            case 1 -> 37;
            case 2 -> (index == 0) ? 26 : 47;
            default -> 22 + index * 19;
        };
        return new Pos(10, y);
    }

    public static Pos inputTankPos(int tankIndex, boolean hasItemInputs) {
        int baseX = hasItemInputs ? 31 : 12;
        return new Pos(baseX + tankIndex * 16, TANK_Y);
    }

    public static Pos outputItemPos(int index, int total, boolean hasOutputFluids) {
        if (!hasOutputFluids && total > 3) {
            int col = index % 2;
            int row = index / 2;
            return new Pos(126 + col * 20, 26 + row * 21);
        }
        int clamped = Math.max(1, Math.min(3, total));
        int y = switch (clamped) {
            case 1 -> 37;
            case 2 -> (index == 0) ? 26 : 47;
            default -> 22 + Math.min(2, index) * 19;
        };
        return new Pos(146, y);
    }

    public static Pos outputTankPos(int tankIndex, int totalOutputTanks, boolean hasItemOutputs) {
        int rightEdge = hasItemOutputs ? 131 : 150;
        int x = rightEdge - (totalOutputTanks - 1 - tankIndex) * 16;
        return new Pos(x, TANK_Y);
    }

    public static Rect machineSceneRect(int inItems, int inFluids, int outItems, int outFluids) {
        int left = 10;
        if (inItems > 0) left = 30;
        if (inFluids > 0) left = (inItems > 0 ? 31 : 12) + inFluids * 16 + 3;

        int right = 162;
        if (outItems > 0) {
            right = (! (outFluids > 0) && outItems > 3) ? 123 : 142;
        }
        if (outFluids > 0) {
            int rightEdge = (outItems > 0) ? 131 : 150;
            right = rightEdge - (outFluids - 1) * 16 - 4;
        }
        int w = Math.max(36, right - left);
        return new Rect(left, 22, w, 40);
    }

    public static Pos genFuelItemPos(int index, int total) {
        int y = (total <= 1) ? 37 : (index == 0 ? 26 : 47);
        return new Pos(10, y);
    }

    public static Pos genFuelTankPos(int index, boolean hasFuelItems) {
        int baseX = hasFuelItems ? 31 : 12;
        return new Pos(baseX + index * 16, TANK_Y);
    }

    public static Pos genBlockPos() {
        return new Pos(146, 37);
    }

    public static Rect genSceneRect(int fuelItems, int fuelFluids) {
        int left = 10;
        if (fuelItems > 0) left = 30;
        if (fuelFluids > 0) left = (fuelItems > 0 ? 31 : 12) + fuelFluids * 16 + 3;
        int right = 142;
        return new Rect(left, 22, Math.max(44, right - left), 40);
    }

    // ------------------------------------------------------------------ Machine Card Render

    public static void drawMachineCard(
            GuiGraphics g,
            MachineType type,
            Component title,
            int euPerTick,
            int ticks,
            float defectChance,
            int inItems,
            FluidStack inFluidA,
            FluidStack inFluidB,
            int outItems,
            FluidStack outFluidA,
            FluidStack outFluidB,
            float[] chanceBadges
    ) {
        long ms = Util.getMillis();
        float cycleMs = Math.max(1200.0F, Math.min(5000.0F, ticks * 35.0F));
        float progress = (ms % (long) cycleMs) / cycleMs;
        float animT = ms / 50.0F;

        drawChassisAndHeader(g, title, type.tier());
        GuiHoloSC.screen(g, HOLO_X, HOLO_Y, HOLO_W, HOLO_H);
        drawRightPowerPillar(g, type.tier(), 0.72F + 0.12F * (float) Math.sin(animT * 0.12F));

        // Input item pockets
        int shownIn = Math.min(3, inItems);
        for (int i = 0; i < shownIn; i++) {
            Pos p = inputItemPos(i, shownIn);
            GuiHoloSC.slot(g, p.x(), p.y(), false);
        }

        // Input fluid tank casings
        int inFluids = (inFluidA.isEmpty() ? 0 : 1) + (inFluidB.isEmpty() ? 0 : 1);
        int fi = 0;
        if (!inFluidA.isEmpty()) {
            Pos p = inputTankPos(fi++, shownIn > 0);
            drawTankFrame(g, p.x(), p.y(), TANK_W, TANK_H, 0xFF3CAADC);
        }
        if (!inFluidB.isEmpty()) {
            Pos p = inputTankPos(fi++, shownIn > 0);
            drawTankFrame(g, p.x(), p.y(), TANK_W, TANK_H, 0xFF52E8A8);
        }

        // Output fluid tank casings
        int outFluids = (outFluidA.isEmpty() ? 0 : 1) + (outFluidB.isEmpty() ? 0 : 1);
        int fo = 0;
        if (!outFluidA.isEmpty()) {
            Pos p = outputTankPos(fo++, outFluids, outItems > 0);
            drawTankFrame(g, p.x(), p.y(), TANK_W, TANK_H, 0xFFE8A448);
        }
        if (!outFluidB.isEmpty()) {
            Pos p = outputTankPos(fo++, outFluids, outItems > 0);
            drawTankFrame(g, p.x(), p.y(), TANK_W, TANK_H, 0xFFD478F0);
        }

        // Output item pockets
        int shownOut = Math.min(4, outItems);
        for (int i = 0; i < shownOut; i++) {
            Pos p = outputItemPos(i, shownOut, outFluids > 0);
            GuiHoloSC.slot(g, p.x(), p.y(), i == 0);
        }

        // Central live 2.5D machine scene + animated holo progress bar
        Rect scene = machineSceneRect(shownIn, inFluids, shownOut, outFluids);
        drawSceneBezel(g, scene.x(), scene.y(), scene.w(), scene.h());
        SceneSpec spec = machineScene(type);
        if (spec != null) {
            Gui25DSceneSC.draw(g, spec.id(), spec.w(), spec.h(),
                    scene.x() + 1, scene.y() + 1, scene.w() - 2, scene.h() - 2, true, true);
            // Subtle animated processing pulse line sweeping over the active machine
            int pulseX = scene.x() + 2 + Math.round(progress * Math.max(1, scene.w() - 6));
            g.fill(pulseX, scene.y() + 2, pulseX + 2, scene.y() + scene.h() - 2, 0x266EE6FF);
        } else {
            MachineSceneRendererSC.render(g, type,
                    scene.x() + 1, scene.y() + 1, scene.w() - 2, scene.h() - 2,
                    animT, true, progress, 0.65F, 0.7F, progress, false);
        }
        GuiHoloSC.bar(g, scene.x() + 1, scene.y() + scene.h() + 3, scene.w() - 2, 5,
                progress, Math.max(6, scene.w() / 6), GuiHoloSC.CYAN);

        // Chance badges on secondary outputs
        Font font = Minecraft.getInstance().font;
        if (chanceBadges != null) {
            for (int i = 0; i < Math.min(shownOut, chanceBadges.length); i++) {
                float ch = chanceBadges[i];
                if (ch > 0.0F && ch < 0.999F) {
                    Pos p = outputItemPos(i, shownOut, outFluids > 0);
                    String txt = percentage(ch);
                    TextFitSC.draw(g, font, txt, p.x(), p.y() - 7, 18, 0xFFFFC858);
                }
            }
        }

        // Bottom Russian telemetry strip
        String sec = String.format(Locale.ROOT, "%.1f", ticks / 20.0F);
        String cost = TooltipSC.tr("sc.nei.cost", euPerTick, sec);
        int defectPct = Math.round(defectChance * 100.0F);
        String warn = defectPct > 0
                ? (type.isHeatCapable() ? "Брак " + defectPct + "% (нагрев)" : "Брак " + defectPct + "%")
                : (type.isHeatCapable() ? "Греется" : null);

        int bottomY = HOLO_Y + HOLO_H - 11;
        g.fill(HOLO_X + 3, bottomY - 2, HOLO_X + HOLO_W - 3, bottomY - 1, 0x443CAADC);
        if (warn != null) {
            TextFitSC.draw(g, font, cost, HOLO_X + 5, bottomY, 84, GuiHoloSC.VALUE);
            TextFitSC.draw(g, font, warn, HOLO_X + 92, bottomY, 66, 0xFFFF9A5A);
        } else {
            long totalEu = (long) euPerTick * Math.max(1, ticks);
            String full = cost + " (" + TooltipSC.shortEu(totalEu) + " EU)";
            TextFitSC.draw(g, font, full, HOLO_X + 5, bottomY, HOLO_W - 10, GuiHoloSC.VALUE);
        }

        GuiHoloSC.glint(g, HOLO_X, HOLO_Y, HOLO_W, HOLO_H);
    }

    // ------------------------------------------------------------------ Generator Card Render

    public static void drawGeneratorCard(GuiGraphics g, SCGeneratorRecipeInfo info) {
        long ms = Util.getMillis();
        float progress = (ms % 2600L) / 2600.0F;
        float animT = ms / 50.0F;
        GeneratorType type = info.type();

        drawChassisAndHeader(g, info.generatorStack().getHoverName(), type.tier());
        GuiHoloSC.screen(g, HOLO_X, HOLO_Y, HOLO_W, HOLO_H);
        drawRightPowerPillar(g, type.tier(), 0.78F + 0.14F * (float) Math.sin(animT * 0.16F));

        int fuelItems = (type == GeneratorType.SOLID_FUEL
                || (type == GeneratorType.COMBUSTION && !info.fuelItems().isEmpty()))
                ? 1
                : Math.min(2, info.fuelItems().size());
        for (int i = 0; i < fuelItems; i++) {
            Pos p = genFuelItemPos(i, fuelItems);
            GuiHoloSC.slot(g, p.x(), p.y(), false);
        }
        int fuelFluids = Math.min(2, info.fuelFluids().size());
        for (int i = 0; i < fuelFluids; i++) {
            Pos p = genFuelTankPos(i, fuelItems > 0);
            drawTankFrame(g, p.x(), p.y(), TANK_W, TANK_H, i == 0 ? 0xFFFFAA40 : 0xFF4AD8FF);
        }

        Pos genPos = genBlockPos();
        GuiHoloSC.slot(g, genPos.x(), genPos.y(), true);

        Rect scene = genSceneRect(fuelItems, fuelFluids);
        drawSceneBezel(g, scene.x(), scene.y(), scene.w(), scene.h());
        SceneSpec spec = generatorScene(type);
        if (spec != null) {
            Gui25DSceneSC.draw(g, spec.id(), spec.w(), spec.h(),
                    scene.x() + 1, scene.y() + 1, scene.w() - 2, scene.h() - 2, true, true);
        }
        GuiHoloSC.bar(g, scene.x() + 1, scene.y() + scene.h() + 3, scene.w() - 2, 5,
                progress, Math.max(6, scene.w() / 6), GuiHoloSC.OK);

        Font font = Minecraft.getInstance().font;
        int line1Y = HOLO_Y + HOLO_H - 19;
        int line2Y = HOLO_Y + HOLO_H - 10;
        g.fill(HOLO_X + 3, line1Y - 2, HOLO_X + HOLO_W - 3, line1Y - 1, 0x445AE66E);
        TextFitSC.draw(g, font, info.line1(), HOLO_X + 5, line1Y, HOLO_W - 10, GuiHoloSC.OK);
        TextFitSC.draw(g, font, info.line2(), HOLO_X + 5, line2Y, HOLO_W - 10, GuiHoloSC.VALUE);

        GuiHoloSC.glint(g, HOLO_X, HOLO_Y, HOLO_W, HOLO_H);
    }

    // ------------------------------------------------------------------ Shared Visual Primitives

    private static void drawChassisAndHeader(GuiGraphics g, Component title, Tier tier) {
        g.drawManaged(() -> {
            g.fill(0, 0, W, H, BORDER);
            g.fillGradient(1, 1, W - 1, H - 1, STEEL_TOP, STEEL_BOTTOM);
            g.fill(1, 1, W - 1, 3, LIGHT);
            g.fill(1, 3, 3, H - 3, LIGHT);
            g.fill(W - 3, 3, W - 1, H - 1, SHADOW);
            g.fill(3, H - 3, W - 3, H - 1, SHADOW);

            // Dark inset title bar (exact GuiBigSC style)
            g.fill(4, 4, W - 4, 16, 0xFF1A232B);
            g.fillGradient(5, 5, W - 5, 15, 0xFF202C36, 0xFF394C59);
            g.fill(5, 14, W - 5, 15, 0x446EE6FF);

            // Tier badge on top-right of title bar
            int badgeCol = tierColor(tier);
            g.fill(W - 26, 6, W - 6, 14, 0xFF101820);
            g.fill(W - 26, 6, W - 6, 7, badgeCol);
            g.fill(W - 26, 13, W - 6, 14, badgeCol);
        });

        Font font = Minecraft.getInstance().font;
        TextFitSC.draw(g, font, TooltipSC.sanitize(title.getString()), 8, 6, W - 38, 0xFFEAF8FF);
        String tierName = tier.name();
        int tw = font.width(tierName);
        g.drawString(font, tierName, W - 16 - tw / 2, 6, tierColor(tier), false);
    }

    private static void drawRightPowerPillar(GuiGraphics g, Tier tier, float level) {
        // Lit green SiliconAge ON switch above energy gauge
        g.drawManaged(() -> {
            g.fill(POWER_X, POWER_BTN_Y, POWER_X + POWER_W, POWER_BTN_Y + 9, 0xFF1A2228);
            g.fillGradient(POWER_X + 1, POWER_BTN_Y + 1, POWER_X + POWER_W - 1, POWER_BTN_Y + 8,
                    0xFF2C8A46, 0xFF1B5B2D);
            g.fill(POWER_X + 2, POWER_BTN_Y + 2, POWER_X + POWER_W - 2, POWER_BTN_Y + 3, 0x8892FFAA);
            // Tiny ON power glyph
            int cx = POWER_X + POWER_W / 2;
            g.fill(cx - 1, POWER_BTN_Y + 2, cx + 1, POWER_BTN_Y + 7, 0xFFE8FFF0);
        });
        GuiEnergyGaugeSC.draw(g, POWER_X, POWER_GAUGE_Y, POWER_W, POWER_GAUGE_H, level, tierColor(tier));
    }

    private static void drawTankFrame(GuiGraphics g, int x, int y, int w, int h, int capCol) {
        g.drawManaged(() -> {
            // Riveted steel housing
            g.fill(x - 2, y - 4, x + w + 2, y + h + 2, 0xFF1B242D);
            g.fill(x - 1, y - 3, x + w + 1, y + h + 1, 0xFF6B7886);
            // Colored header cap + central glowing LED
            g.fill(x - 1, y - 3, x + w + 1, y - 1, capCol);
            int cx = x + w / 2;
            g.fill(cx - 1, y - 3, cx + 1, y - 1, 0xFFE8FAFF);
            // Dark recessed glass chamber
            g.fill(x, y, x + w, y + h, 0xFF0A141E);
            // Gold 0% / 50% / 100% tick marks on right border
            g.fill(x + w, y, x + w + 1, y + 1, 0xFFFFD866);
            g.fill(x + w, y + h / 2, x + w + 1, y + h / 2 + 1, 0xFFFFD866);
            g.fill(x + w, y + h - 1, x + w + 1, y + h, 0xFFFFD866);
        });
    }

    private static void drawSceneBezel(GuiGraphics g, int x, int y, int w, int h) {
        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, 0xFF1D3B4C);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF071018);
            // Corner accents
            g.fill(x, y, x + 4, y + 1, GuiHoloSC.CYAN);
            g.fill(x + w - 4, y, x + w, y + 1, GuiHoloSC.CYAN);
            g.fill(x, y + h - 1, x + 4, y + h, GuiHoloSC.CYAN);
            g.fill(x + w - 4, y + h - 1, x + w, y + h, GuiHoloSC.CYAN);
        });
    }

    public static int tierColor(Tier tier) {
        return switch (tier) {
            case LV -> 0xFF9ED0FF;
            case MV -> 0xFF5AE6A0;
            case HV -> 0xFFFFC850;
            case EV -> 0xFFC580FF;
            case IV -> 0xFFFF7A9A;
            case QV -> 0xFF5AE8FF;
            case XV -> 0xFFFF6E4A;
            case SV -> 0xFFE060FF;
        };
    }

    public static String percentage(float chance) {
        return String.format(Locale.ROOT, "%.1f%%", chance * 100.0F).replace(".0%", "%");
    }

    private static @Nullable SceneSpec machineScene(MachineType type) {
        return switch (type) {
            case CRUSHER -> new SceneSpec("crusher", 192, 128);
            case ORE_WASHER -> new SceneSpec("ore_washer_chamber", 192, 128);
            case WATER_PUMP -> new SceneSpec("water_pump", 144, 144);
            case BLAST_FURNACE -> new SceneSpec("blast_furnace", 176, 128);
            case ELECTRIC_FURNACE -> new SceneSpec("electric_furnace", 160, 128);
            case INDUCTION_FURNACE -> new SceneSpec("induction_furnace", 160, 128);
            case KILN -> new SceneSpec("kiln", 176, 112);
            case BOILER_LV, BOILER_MV -> new SceneSpec("boiler_v3", 128, 160);
            case CHEM_REACTOR -> new SceneSpec("chem_reactor", 96, 160);
            case CVD_CHAMBER -> new SceneSpec("cvd_chamber", 112, 144);
            case CZOCHRALSKI_PULLER, CZOCHRALSKI_PULLER_EV -> new SceneSpec("czochralski", 112, 128);
            case WIRE_SAW -> new SceneSpec("wire_saw", 176, 96);
            case OXIDATION_FURNACE -> new SceneSpec("oxidation_furnace", 192, 80);
            case PHOTORESIST_COATER -> new SceneSpec("photoresist_coater", 160, 112);
            case STEPPER, STEPPER_EV -> new SceneSpec("stepper", 112, 128);
            case EUV_LITHOGRAPH -> new SceneSpec("euv_lithograph", 176, 112);
            case ETCHING_BATH -> new SceneSpec("etching_bath", 160, 128);
            case ION_IMPLANTER -> new SceneSpec("ion_implanter", 144, 112);
            case SPUTTERER -> new SceneSpec("sputterer", 160, 112);
            case DICING_SAW -> new SceneSpec("dicing_saw", 176, 128);
            case PACKAGER -> new SceneSpec("packager", 144, 144);
            case CENTRIFUGE -> new SceneSpec("centrifuge", 160, 96);
            case CHLOR_ALKALI_ELECTROLYZER -> new SceneSpec("chlor_alkali", 80, 128);
            case AIR_SEPARATOR -> new SceneSpec("air_separator", 96, 144);
            case REFINERY -> new SceneSpec("refinery", 112, 128);
            case ROLLING_MACHINE -> new SceneSpec("rolling_machine", 192, 112);
            case UPGRADE_STATION_MV, UPGRADE_STATION_HV, UPGRADE_STATION_EV -> new SceneSpec("upgrade_station", 192, 112);
            case FLUID_CELL_FILLER -> new SceneSpec("cell_filler", 128, 144);
            case MATTER_COMPRESSOR -> new SceneSpec("matter_compressor", 128, 144);
            default -> null;
        };
    }

    private static @Nullable SceneSpec generatorScene(GeneratorType type) {
        return switch (type) {
            case SOLID_FUEL -> new SceneSpec("solid_fuel", 128, 128);
            case COMBUSTION -> new SceneSpec("combustion", 240, 112);
            case STEAM_TURBINE -> new SceneSpec("steam_turbine", 240, 96);
            case GAS_TURBINE -> new SceneSpec("gas_turbine", 240, 96);
            case GEOTHERMAL -> new SceneSpec("geothermal", 224, 96);
            case THERMOELECTRIC -> new SceneSpec("thermoelectric", 224, 112);
            case RTG -> new SceneSpec("rtg", 208, 112);
            case SOLAR_SI, SOLAR_GAAS, SOLAR_NANO, SOLAR_QUANTUM, SOLAR_EXO -> new SceneSpec("solar_panel", 176, 112);
            case WIND_TURBINE -> new SceneSpec("wind_turbine", 112, 144);
            case WATER_WHEEL -> new SceneSpec("water_wheel", 256, 96);
            case FUEL_CELL -> new SceneSpec("fuel_cell", 176, 96);
            case PLASMA_GENERATOR -> new SceneSpec("plasma_generator", 192, 112);
            case PLASMA_REACTOR -> new SceneSpec("plasma_reactor", 176, 112);
            case FUSION_REACTOR -> new SceneSpec("fusion_reactor", 192, 96);
            case TOKAMAK -> new SceneSpec("tokamak", 192, 144);
            case TOKAMAK_XV -> new SceneSpec("tokamak_xv", 160, 112);
            case EXO_REACTOR -> new SceneSpec("exo_reactor", 176, 128);
            case SINGULAR_REACTOR -> new SceneSpec("singular_reactor", 160, 112);
            case CREATIVE -> new SceneSpec("creative_gen", 144, 112);
        };
    }
}
