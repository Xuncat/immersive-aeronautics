package com.immersiveaeronautics;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server-side gameplay values. Values that affect a trip are latched at departure. */
public final class IAConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    public static final int MAIN_CAPACITY = 80_000, SIDE_CAPACITY = 28_000;
    public static final ModConfigSpec.IntValue TEST_COST = B.defineInRange("travel.testBucketUnits", 8000, 1, MAIN_CAPACITY);
    public static final ModConfigSpec.IntValue MOON_COST = B.defineInRange("travel.moonLegBucketUnits", 24000, 1, MAIN_CAPACITY);
    public static final ModConfigSpec.IntValue HEIGHT = B.defineInRange("travel.climbBlocks", 48, 12, 128);
    public static final ModConfigSpec.IntValue DAMAGE_TICKS = B.defineInRange("moon.exposureInterval", 100, 10, 24000);
    public static final ModConfigSpec.DoubleValue DAMAGE = B.defineInRange("moon.exposureDamage", 1d, 0d, 20d);
    public static final ModConfigSpec.BooleanValue FINITE_WATER = B.define("moon.finiteWater", true);
    public static final ModConfigSpec.IntValue BREATH_INTERVAL = B.defineInRange("moon.ticksPerOxygenMb", 4, 1, 200);
    public static final ModConfigSpec.DoubleValue GRAVITY = B.defineInRange("moon.gravityMultiplier", 1d/6, .01d, 1d);
    public static final ModConfigSpec.DoubleValue ENERGY = B.defineInRange("factory.energyMultiplier", 1d, .05d, 20d);
    public static final ModConfigSpec.BooleanValue ORES = B.define("world.generateIlmenite", true);
    public static final ModConfigSpec SPEC = B.build();
    private IAConfig() {}
}
