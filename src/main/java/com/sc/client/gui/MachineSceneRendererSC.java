package com.sc.client.gui;

import com.sc.client.scene.GuiSceneSC;
import com.sc.machine.MachineType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.StringJoiner;

public final class MachineSceneRendererSC {
    private static final int WATER = 0xFF429FE8;
    private static final int ACID = 0xFF83D65A;
    private static final int BASE = 0xFF56CADA;
    private static final int RESIST = 0xFFD87C39;
    private static final int COPPER = 0xFFE18B50;
    private static final int SILICON = 0xFF94A6CE;
    private static final int GOLD = 0xFFFFCF57;
    private static final int LV = 0xFFAAAAAA;
    private static final int MV = 0xFF58BDE8;
    private static final int HV = 0xFFFFB348;
    private static final int EV = 0xFFBC77FF;
    private static final float RESUME_HEAT = 0.75F;

    private MachineSceneRendererSC() {}

    public static void render(
            GuiGraphics g, MachineType type,
            int x, int y, int w, int h,
            float t, boolean running, float progress,
            float heatFrac, float fluidLevel, float matterFill,
            boolean liquidMatterMode) {

        if (w <= 0 || h <= 0) return;

        float p = fraction(progress);
        float heat = fraction(heatFrac);
        float fluid = fraction(fluidLevel);
        float fill = fraction(matterFill);

        boolean thermal = type.isHeatCapable()
                || type == MachineType.ELECTRIC_FURNACE
                || type == MachineType.INDUCTION_FURNACE;

        int barH = thermal && h >= 24 ? 5 : 0;
        int sceneH = h - barH;
        boolean thermometer = thermal && w >= 48 && h >= 32;
        int sceneW = w - (thermometer ? 9 : 0);

        GuiSceneSC.withGraphics(g, () -> {
            Runnable scene = switch (type) {
                case CRUSHER -> () ->
                        GuiSceneSC.crusher(x, y, w, h, t, running, p);
                case ORE_WASHER -> () ->
                        GuiSceneSC.washer(x, y, w, h, t, running, fluid);
                case WATER_PUMP -> () ->
                        GuiSceneSC.waterPump(x, y, w, h, t, running);
                case BLAST_FURNACE, ELECTRIC_FURNACE, INDUCTION_FURNACE -> () ->
                        GuiSceneSC.furnace(x, y, sceneW, sceneH, t, running, heat);
                case CHEM_REACTOR -> () ->
                        GuiSceneSC.flask(x, y, w, h, t, running,
                                ACID, BASE, WATER, p);
                case CVD_CHAMBER -> () ->
                        GuiSceneSC.bell(x, y, w, h, t, running, p,
                                BASE, SILICON);
                case CZOCHRALSKI_PULLER, CZOCHRALSKI_PULLER_EV -> () ->
                        GuiSceneSC.puller(x, y, sceneW, sceneH,
                                t, running, p, heat);
                case WIRE_SAW -> () ->
                        GuiSceneSC.wireSaw(x, y, w, h, t, running, p);
                case OXIDATION_FURNACE -> () ->
                        GuiSceneSC.tubeFurnace(x, y, w, h, t, running,
                                p, 5, true, true);
                case PHOTORESIST_COATER -> () ->
                        GuiSceneSC.spinCoater(x, y, w, h, t, running, p, RESIST);
                case STEPPER, STEPPER_EV -> () ->
                        GuiSceneSC.stepperColumn(x, y, sceneW, sceneH,
                                t, running, p);
                case EUV_LITHOGRAPH -> () ->
                        GuiSceneSC.euvColumn(x, y, sceneW, sceneH,
                                t, running, p);
                case ETCHING_BATH -> () ->
                        GuiSceneSC.etchBaths(x, y, w, h, t, running, p, ACID, BASE);
                case ION_IMPLANTER -> () ->
                        GuiSceneSC.beamLine(x, y, sceneW, sceneH, t, running, p);
                case SPUTTERER -> () ->
                        GuiSceneSC.sputterChamber(x, y, w, h, t, running, p, COPPER);
                case DICING_SAW -> () ->
                        GuiSceneSC.dicingSaw(x, y, w, h, t, running, p);
                case PACKAGER -> () ->
                        GuiSceneSC.packager(x, y, w, h, t, running, p, 8, 1);
                case CENTRIFUGE -> () ->
                        GuiSceneSC.centrifuge(x, y, w, h, t, running, p, GOLD);
                case CHLOR_ALKALI_ELECTROLYZER -> () ->
                        GuiSceneSC.electrolysisCell(x, y, w, h, t, running,
                                ACID, BASE);
                case AIR_SEPARATOR -> () ->
                        GuiSceneSC.airColumn(x, y, w, h, t, running, p);
                case REFINERY -> () ->
                        GuiSceneSC.refineryTower(x, y, w, h, t, running, running ? 3 : 0);
                case ROLLING_MACHINE -> () ->
                        GuiSceneSC.rollingMill(x, y, w, h, t, running, p, COPPER);
                case UPGRADE_STATION_MV -> () ->
                        GuiSceneSC.upgradeBench(x, y, w, h, t, running,
                                p, LV, MV, false);
                case UPGRADE_STATION_HV -> () ->
                        GuiSceneSC.upgradeBench(x, y, w, h, t, running,
                                p, MV, HV, false);
                case UPGRADE_STATION_EV -> () ->
                        GuiSceneSC.upgradeBench(x, y, w, h, t, running,
                                p, HV, EV, true);
                case KILN -> () -> {
                    int curveH = h >= 32 ? Math.min(20, h / 3) : 0;
                    GuiSceneSC.kiln(x, y, w, h - curveH, t, running,
                            p, 0xFFB88C68, 0xFFC65F39);
                    if (curveH > 0) {
                        GuiSceneSC.firingCurve(x, y + h - curveH, w, curveH, p);
                    }
                };
                case FLUID_CELL_FILLER -> () ->
                        GuiSceneSC.cellFiller(x, y, w, h, t, running, p, WATER);
                case BOILER_LV, BOILER_MV -> () -> {
                    int r = Math.min(10, Math.min(w, h) / 5);
                    GuiSceneSC.boiler(x, y, w, h, t, running, false);
                    if (r >= 4) {
                        GuiSceneSC.dial(x + w - r - 2, y + r + 2, r, heat);
                    }
                };
                case MATTER_COMPRESSOR -> () ->
                        GuiSceneSC.matterPress(x, y, w, h, t, running, p, fill);
                // В предоставленном API отдельная сцена plantation отсутствует.
                case PLANTATION -> () -> {
                    int soilY = y + h * 4 / 5;
                    g.fill(x, soilY, x + w, y + h, 0xFF765136);
                    int growth = Math.max(1, (int) ((soilY - y) * p));
                    for (int i = 1; i <= 5; i++) {
                        int cx = x + w * i / 6;
                        int top = soilY - growth;
                        g.fill(cx, top, cx + 1, soilY, 0xFF74BB42);
                        if (growth >= 6 && w >= 36) {
                            g.fill(cx - 3, top + 2, cx, top + 4, 0xFF579C36);
                            g.fill(cx + 1, top, cx + 4, top + 2, 0xFF91D554);
                        }
                    }
                };
            };

            scene.run();

            if (barH > 0) {
                GuiSceneSC.heatBar(x, y + sceneH, w, barH, heat, RESUME_HEAT);
            }
            if (thermometer) {
                GuiSceneSC.thermometer(x + sceneW + 1, y, sceneH,
                        heat, RESUME_HEAT);
            }
        });
    }

    private static float fraction(float value) {
        return Float.isFinite(value) ? Math.clamp(value, 0F, 1F) : 0F;
    }

    public static String[] upgradeSummaryLines(
            AbstractContainerMenu menu, int upgradeStartSlot, int upgradeSlotCount) {

        if (upgradeStartSlot < 0 || upgradeSlotCount <= 0
                || upgradeStartSlot >= menu.slots.size()) {
            return new String[]{"", null};
        }

        int count = Math.min(upgradeSlotCount, menu.slots.size() - upgradeStartSlot);
        StringJoiner first = new StringJoiner(" / ");
        StringJoiner second = new StringJoiner(" / ");
        int installed = 0;

        for (int i = 0; i < count; i++) {
            ItemStack stack = menu.getSlot(upgradeStartSlot + i).getItem();
            if (stack.isEmpty()) continue;

            String name = stack.getHoverName().getString();
            String label = stack.getCount() > 1
                    ? name + " x" + stack.getCount() : name;
            (installed++ < 2 ? first : second).add(label);
        }

        return new String[]{first.toString(),
                second.length() == 0 ? null : second.toString()};
    }

    public static String[] formatUpgradeSummary(
            int overclockers, int transformers, int energyUpgrades,
            int ejectors, int pullers, int heatSinks, int quality,
            boolean univTransformer) {

        StringJoiner effects = new StringJoiner(" / ");

        if (ejectors > 0) effects.add("Ej");
        if (pullers > 0) effects.add("Pull");
        if (univTransformer) effects.add("UT");
        if (transformers > 0) effects.add("+" + transformers + "T");
        if (energyUpgrades > 0) effects.add("EU+" + energyUpgrades);
        if (heatSinks > 0) effects.add("Cool+" + heatSinks);
        if (quality > 0) effects.add("Q+" + quality);

        if (overclockers <= 0) {
            return new String[]{effects.toString(), null};
        }

        // Коэффициенты из примера. Сверить с серверной логикой улучшений.
        String speed = String.format(Locale.ROOT, "Spd x%.1f  EU x%.1f",
                Math.pow(1.4, overclockers), Math.pow(1.6, overclockers));

        return new String[]{speed, effects.length() == 0 ? null : effects.toString()};
    }
}
