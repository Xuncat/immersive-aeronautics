package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.RareEarth;
import com.immersiveaeronautics.flight.LunarSun;
import com.immersiveaeronautics.flight.Milestones;
import com.immersiveaeronautics.registry.IASounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FeedbackTests {
    @GameTest(template="empty")
    public static void feedbackRegistrations(GameTestHelper h) {
        var manager = h.getLevel().getServer().getAdvancements();
        var visible = manager.getAllAdvancements().stream()
                .filter(a -> a.id().getNamespace().equals(ImmersiveAeronautics.MOD_ID) && a.value().display().isPresent())
                .toList();
        h.assertTrue(visible.size() == 55, "Expected both advancement trees, got " + visible.size());
        for (var holder : visible) {
            var advancement = holder.value();
            h.assertTrue(!advancement.display().orElseThrow().getIcon().isEmpty(), "Missing icon " + holder.id());
            advancement.parent().ifPresent(id -> h.assertTrue(manager.get(id) != null, "Missing parent " + id));
        }
        for (String mineral : java.util.List.of("quartz", "copper", "nickel", "vanadium", "enchanted_apple", "totem", "apatite")) {
            var entry = manager.get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "crop_" + mineral));
            h.assertTrue(entry != null && entry.value().display().orElseThrow().isHidden()
                    && entry.value().criteria().get("done").trigger() == net.minecraft.advancements.CriteriaTriggers.IMPOSSIBLE,
                    "Hidden breeding discovery " + mineral);
        }
        var glow = manager.get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "crop_glowstone"));
        h.assertTrue(glow != null && !glow.value().display().orElseThrow().isHidden(), "Glowstone should be public");
        var gold = manager.get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "crop_golden_apple"));
        h.assertTrue(gold != null && !gold.value().display().orElseThrow().isHidden(), "Golden apple should be public");
        var collection = manager.get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "collection"));
        for (var element : RareEarth.values())
            h.assertTrue(collection.value().criteria().containsKey(element.getSerializedName()), "Missing " + element);
        for (var cue : IASounds.values())
            h.assertTrue(BuiltInRegistries.SOUND_EVENT.get(cue.event.getLocation()) == cue.event, "Unregistered " + cue);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void continuousLunarNight(GameTestHelper h) {
        long sunset = 3L * LunarSun.PERIOD + LunarSun.HALF_CYCLE;
        long sunrise = sunset + LunarSun.HALF_CYCLE;
        var progress = new CompoundTag();
        for (long t = sunset; t < sunrise; ++t) {
            if (Milestones.survivedNight(progress, t, true)) h.fail("Premature completion at " + t);
            if (t == sunset + 100) progress = progress.copy();
        }
        h.assertTrue(Milestones.survivedNight(progress, sunrise, true), "Continuous night missed");
        h.assertTrue(progress.isEmpty(), "Completed tracking should be cleared");
        Milestones.survivedNight(progress, sunset, true);
        Milestones.survivedNight(progress, sunset + 1, false);
        h.assertTrue(progress.isEmpty(), "Leaving the Moon must clear progress");
        Milestones.survivedNight(progress, sunset, true);
        h.assertTrue(!Milestones.survivedNight(progress, sunrise, true), "Skipped time credited");
        h.assertTrue(progress.isEmpty(), "Time gap should clear tracking");
        Milestones.survivedNight(progress, sunrise - 1, true);
        h.assertTrue(!Milestones.survivedNight(progress, sunrise, true), "Late arrival credited");
        h.succeed();
    }
}
