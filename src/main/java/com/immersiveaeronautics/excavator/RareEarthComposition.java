package com.immersiveaeronautics.excavator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.SplittableRandom;

/** Absolute parts per million of the entire rock. Absent elements have no entry. */
public record RareEarthComposition(Map<RareEarth, Integer> ppm) {
    public static final int MAGNET_PERMILLE = 900;
    public static final Codec<RareEarthComposition> CODEC = Codec.unboundedMap(RareEarth.CODEC, Codec.intRange(1, 1_000_000))
            .validate(map -> valid(map) ? DataResult.success(map) : DataResult.error(() -> "Invalid rare earth content"))
            .xmap(RareEarthComposition::new, RareEarthComposition::ppm);
    public static final StreamCodec<ByteBuf, RareEarthComposition> STREAM = ByteBufCodecs.fromCodec(CODEC);

    public RareEarthComposition {
        if (!valid(ppm)) throw new IllegalArgumentException("Invalid rare earth content");
        ppm = Collections.unmodifiableMap(new EnumMap<>(ppm));
    }

    private static boolean valid(Map<RareEarth, Integer> map) {
        return !map.isEmpty() && map.values().stream().allMatch(n -> n > 0)
                && map.values().stream().mapToLong(Integer::longValue).sum() <= 1_000_000;
    }

    public int totalPpm() {
        return ppm.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** A trace of an incompatible constituent disqualifies the mixture. */
    public boolean supports(TagKey<RareEarth> purpose) {
        return ppm.keySet().stream().allMatch(e -> RareEarth.REGISTRY.wrapAsHolder(e).is(purpose));
    }

    public static RareEarthComposition roll(long seed) {
        var random = new SplittableRandom(seed);
        int total = random.nextInt(200, 1501) * 100;
        var weights = new EnumMap<RareEarth, Integer>(RareEarth.class);
        // Finish all presence rolls before drawing any abundance weights.
        do {
            for (var element : RareEarth.values())
                if (random.nextInt(100) < element.presence) weights.put(element, 0);
        } while (weights.isEmpty());
        weights.replaceAll((element, ignored) -> abundance(random));
        int sum = weights.values().stream().mapToInt(Integer::intValue).sum();
        // Round cumulative boundaries, so even the smallest trace survives and no ppm are lost.
        int running = 0, allocated = 0;
        for (var entry : weights.entrySet()) {
            running += entry.getValue();
            int end = (total * running + sum / 2) / sum;
            entry.setValue(end - allocated);
            allocated = end;
        }
        return new RareEarthComposition(weights);
    }

    private static int abundance(SplittableRandom random) {
        int roll = random.nextInt(100);
        if (roll < 25) return random.nextInt(1, 6);
        if (roll < 60) return random.nextInt(6, 21);
        if (roll < 90) return random.nextInt(21, 51);
        return random.nextInt(51, 101);
    }

    public int effectivePpm(TagKey<RareEarth> purpose) {
        int amount=0;
        for(var entry:ppm.entrySet())
            if(RareEarth.REGISTRY.wrapAsHolder(entry.getKey()).is(purpose)) amount+=entry.getValue();
        return amount;
    }

    public boolean qualifies(TagKey<RareEarth> purpose,int minimumPermille) {
        return minimumPermille>0 && minimumPermille<=1000 && effectivePpm(purpose)*1000>=totalPpm()*minimumPermille;
    }
}
