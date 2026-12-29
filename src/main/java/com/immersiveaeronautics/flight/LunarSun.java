package com.immersiveaeronautics.flight;

import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Uses the persisted, client-synced game clock. Sleeping changes dayTime, never gameTime. */
public final class LunarSun {
    public static final int HALF_CYCLE = 14 * 24_000;
    public static final int PERIOD = 2 * HALF_CYCLE;

    private LunarSun() {}

    // Minecraft measures turns from noon. Tick zero is sunrise, halfway round is sunset.
    public static float angle(long gameTime) {
        int phase = Math.floorMod(gameTime, PERIOD);
        return Math.floorMod(phase - PERIOD / 4, PERIOD) / (float) PERIOD;
    }

    /** Daytime sky darkening 3..0 corresponds to IT's four incidence steps.
     * Preserve vanilla twilight and starlight below the horizon. */
    public static int skyDarken(long gameTime, int vanilla) {
        int phase = Math.floorMod(gameTime, PERIOD);
        if (phase >= HALF_CYCLE) return Math.max(4, vanilla);
        double elevation = Math.sin(Math.PI * phase / HALF_CYCLE);
        return 3 - Math.min(3, (int)(elevation * 4));
    }

    // ClientLevel initializes the integer light cache only at construction. IT reads it for its
    // incidence steps, so refresh it after client ticks as ServerLevel already does each tick.
    public static void refreshClientLight(LevelTickEvent.Post event) {
        var level = event.getLevel();
        if (level.isClientSide && level.dimension() == LunarRoutes.MOON) level.updateSkyBrightness();
    }

    public static int collectorOutput(int base) {
        return base + base / 2;
    }
}
