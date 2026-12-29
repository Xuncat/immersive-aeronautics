package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.LunarSun;
import mctmods.immersivetechnology.common.multiblocks.metal.logic.SolarCollectorLogic;
import mctmods.immersivetechnology.core.util.SunTracking;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LunarSolarTests {
    @GameTest(template="empty")
    public static void lunarClockAndDaylight(GameTestHelper h) {
        h.assertTrue(LunarSun.PERIOD == 672000, "28 game days");
        h.assertTrue(LunarSun.angle(0) == .75f && LunarSun.angle(168000) == 0f
                && LunarSun.angle(336000) == .25f && LunarSun.angle(504000) == .5f, "sunrise, noon, sunset, midnight");
        h.assertTrue(LunarSun.angle(672000) == .75f && LunarSun.angle(672000L * 100000 + 168000) == 0f,
                "full cycle and long-running server");
        int daylight = 0;
        for (int tick = 0; tick < LunarSun.PERIOD; tick++) {
            int dark = LunarSun.skyDarken(tick, tick < LunarSun.HALF_CYCLE ? 0 : 11);
            if (dark < 4) daylight++;
            if ((dark < 4) != (tick < 336000)) h.fail("incorrect horizon at tick " + tick);
        }
        h.assertTrue(daylight == 336000 && LunarSun.skyDarken(504000,11) == 11, "equal day and night");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void solarPowerAndEarthClock(GameTestHelper h) {
        int[] times = {11000,40000,69000,168000};
        int[] power = {48,96,144,192};
        for (int i = 0; i < times.length; i++) {
            int stage = 4 - LunarSun.skyDarken(times[i],0);
            h.assertTrue(stage == i + 1 && LunarSun.skyDarken(336000-times[i],0) == 4-stage,
                    "symmetric solar stages");
            h.assertTrue(LunarSun.collectorOutput(stage * 32) == power[i], "default collector output");
            int base = SolarCollectorLogic.energyPerTick(stage);
            h.assertTrue(LunarSun.collectorOutput(base) == (int)(base * 1.5), "respect IT configuration");
        }
        h.assertTrue(LunarSun.collectorOutput(0)==0, "no yield when stopped");
        var earth = h.getLevel();
        h.assertTrue(earth.getTimeOfDay(1) == earth.dimensionType().timeOfDay(earth.dayTime()),
                "Earth retains the vanilla clock");
        h.assertTrue(SunTracking.incidenceSection(earth) == Math.max(0,4-earth.getSkyDarken()),
                "Earth retains IT sky stages");
        h.succeed();
    }
}
