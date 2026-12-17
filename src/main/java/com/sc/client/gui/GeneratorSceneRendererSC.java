package com.sc.client.gui;

import com.sc.client.scene.GuiSceneSC;
import com.sc.energy.GeneratorType;
import net.minecraft.client.gui.GuiGraphics;

public final class GeneratorSceneRendererSC {

    private static final int HEAT_BAR_HEIGHT = 5;
    private static final int HEAT_BAR_GAP = 3;
    private static final int HEAT_BAR_MARGIN = 4;

    private GeneratorSceneRendererSC() {
    }

    public static void render(
            GuiGraphics g,
            GeneratorType type,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean active,
            boolean ignited,
            boolean structureValid,
            float heatFrac,
            float rampFrac,
            float fuelFrac,
            boolean hasFuelA,
            boolean hasFuelB,
            boolean day,
            boolean rain,
            float sunArc,
            int tierTint
    ) {
        if (w <= 0 || h <= 0) {
            return;
        }

        final float heat = Math.clamp(heatFrac, 0.0F, 1.0F);
        final float ramp = Math.clamp(rampFrac, 0.0F, 1.0F);
        final float fuel = Math.clamp(fuelFrac, 0.0F, 1.0F);

        final int cx = x + w / 2;
        final int cy = y + h / 2;
        final int radius = Math.min(w, h) / 2;
        final int reactorHeight = Math.max(
                1, h - HEAT_BAR_HEIGHT - HEAT_BAR_GAP
        );

        GuiSceneSC.withGraphics(g, () -> {
            switch (type) {
                case SOLAR_SI,
                     SOLAR_GAAS,
                     SOLAR_NANO,
                     SOLAR_QUANTUM,
                     SOLAR_EXO -> {
                    GuiSceneSC.sky(
                            x, y, w, h, t,
                            day, rain, sunArc, !active && day
                    );
                }

                case WIND_TURBINE -> {
                    GuiSceneSC.windBlades(
                            cx, cy,
                            Math.max(8, radius - 3),
                            t, active ? t * 0.25F : 0.0F
                    );
                }

                case WATER_WHEEL -> {
                    int state = active ? 1 : 0;

                    GuiSceneSC.waterCross(
                            cx, cy,
                            Math.max(8, radius - 4),
                            t,
                            new int[]{state, state, state, state},
                            active ? t * 0.2F : 0.0F
                    );
                }

                case SOLID_FUEL -> {
                    GuiSceneSC.firebox(
                            x, y, w, h, t, active, fuel
                    );
                    GuiSceneSC.furnaceFlame(
                            cx - 7, cy - 7,
                            active ? fuel : 0.0F
                    );
                }

                case COMBUSTION -> {
                    GuiSceneSC.engine(x, y, w, h, t, active);
                }

                case THERMOELECTRIC -> {
                    GuiSceneSC.peltier(
                            x, y, w, h, t,
                            active ? 4 : 1, 6
                    );
                }

                case GEOTHERMAL -> {
                    GuiSceneSC.heatExchanger(x, y, w, h, t, active);
                }

                case FUEL_CELL -> {
                    GuiSceneSC.fuelCellSection(x, y, w, h, t, active);
                }

                case RTG -> {
                    GuiSceneSC.rtgBody(
                            x, y, w, h, t, hasFuelA, hasFuelB
                    );
                }

                case STEAM_TURBINE -> {
                    GuiSceneSC.turbineSide(x, y, w, h, t, active);
                }

                case GAS_TURBINE -> {
                    GuiSceneSC.gasTurbine(x, y, w, h, t, active);
                }

                case PLASMA_GENERATOR, PLASMA_REACTOR -> {
                    GuiSceneSC.plasmaChannel(x, y, w, h, t, active);
                }

                case FUSION_REACTOR -> {
                    GuiSceneSC.fusionTorus(
                            x, y, w, reactorHeight, t, heat, ignited
                    );
                    renderHeatBar(x, y, w, h, heat, ramp);
                }

                case TOKAMAK, TOKAMAK_XV -> {
                    GuiSceneSC.fusionTorus(
                            x, y, w, reactorHeight, t, heat, ignited
                    );
                    GuiSceneSC.tokamakRing(
                            x + w - 12, y + 12, 8,
                            structureValid ? 0xFF : 0x55
                    );
                    renderHeatBar(x, y, w, h, heat, ramp);
                }

                case EXO_REACTOR -> {
                    GuiSceneSC.singularity(
                            x, y, w, reactorHeight, t, ignited, heat
                    );
                    renderHeatBar(x, y, w, h, heat, ramp);
                }

                case SINGULAR_REACTOR -> {
                    GuiSceneSC.singularity(
                            x, y, w, h, t, ignited, heat
                    );
                    renderHeatBar(x, y, w, h, heat, ramp);
                }

                case CREATIVE -> {
                    GuiSceneSC.storageCell(
                            x, y, w, h, t,
                            1.0F, tierTint, active ? 1 : 0
                    );
                }
            }
        });
    }

    private static void renderHeatBar(
            int x, int y, int w, int h,
            float heat, float ramp
    ) {
        if (w <= HEAT_BAR_MARGIN * 2 || h < HEAT_BAR_HEIGHT) {
            return;
        }

        GuiSceneSC.heatBar(
                x + HEAT_BAR_MARGIN,
                y + h - HEAT_BAR_HEIGHT,
                w - HEAT_BAR_MARGIN * 2,
                HEAT_BAR_HEIGHT,
                heat,
                ramp
        );
    }
}
