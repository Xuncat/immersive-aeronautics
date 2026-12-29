package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.ArcFurnaceRecipe;
import blusunrize.immersiveengineering.api.crafting.BlueprintCraftingRecipe;
import blusunrize.immersiveengineering.api.crafting.MetalPressRecipe;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.RareEarthComposition;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

import static com.immersiveaeronautics.excavator.RareEarth.*;
import static com.immersiveaeronautics.registry.IAContent.*;
import static com.immersiveaeronautics.registry.IADataComponents.RARE_EARTHS;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MagnetTests {
    private static Item ie(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("immersiveengineering", path));
    }

    @GameTest(template="empty")
    public static void magnetAlloyAssay(GameTestHelper h) {
        var level = h.getLevel();
        var clay = new MineralVein(new ColumnPos(0, 0),
                ResourceLocation.parse("immersiveengineering:mineral/hardened_clay_pan"), 32).getMineral(level);
        h.assertTrue(clay != null && clay.failChance == 0.05f && clay.outputs.size() == 4
                && clay.outputs.stream().anyMatch(o -> o.stack().get().is(BORAX.get()) && o.chance() == 0.1f),
                "borax in hardened clay pan");
        var additives = NonNullList.withSize(4, ItemStack.EMPTY);
        additives.set(0, new ItemStack(Items.IRON_INGOT, 2));
        additives.set(2, new ItemStack(BORAX.get()));
        var lot = new ItemStack(RARE_EARTH_METAL.get());
        h.assertTrue(ArcFurnaceRecipe.findRecipe(level, lot, additives) == null, "unassayed metal");
        for (var mix : java.util.List.of(Map.of(ND, 100_000), Map.of(PR, 100_000), Map.of(PR, 30_000, ND, 60_000, CE, 10_000))) {
            lot.set(RARE_EARTHS, new RareEarthComposition(mix));
            var arc = ArcFurnaceRecipe.findRecipe(level, lot, additives);
            h.assertTrue(arc != null && ArcFurnaceRecipe.isValidRecipeInput(level, lot), "qualified lot "+mix);
            var alloy = arc.value().generateActualOutput(lot, additives, 0).getFirst();
            h.assertTrue(alloy.is(INGOT_NDFEB.get()) && alloy.getCount() == 3 && !alloy.has(RARE_EARTHS),
                    "three stackable alloy ingots");
        }
        additives.get(0).shrink(1);
        h.assertTrue(ArcFurnaceRecipe.findRecipe(level, lot, additives) == null, "insufficient iron");
        additives.get(0).grow(1);
        additives.set(2, ItemStack.EMPTY);
        h.assertTrue(ArcFurnaceRecipe.findRecipe(level, lot, additives) == null, "missing borax");
        additives.set(2, new ItemStack(BORAX.get()));
        lot.set(RARE_EARTHS, new RareEarthComposition(Map.of(PR, 29_999, ND, 60_000, CE, 10_001)));
        h.assertTrue(ArcFurnaceRecipe.findRecipe(level, lot, additives) == null
                && !ArcFurnaceRecipe.isValidRecipeInput(level, lot), "below 90% after a matching lot");
        lot.set(RARE_EARTHS, new RareEarthComposition(Map.of(ND, 1)));
        h.assertTrue(ArcFurnaceRecipe.findRecipe(level, lot, additives) == null, "underweight lot");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void magnetAndMotor(GameTestHelper h) {
        var level = h.getLevel();
        var steel = ie("plate_steel");
        var coil = ie("wirecoil_copper");
        var inputs = NonNullList.withSize(6, ItemStack.EMPTY);
        inputs.set(0, new ItemStack(steel, 3));
        inputs.set(1, new ItemStack(coil, 2));
        inputs.set(2, new ItemStack(ie("wirecutter")));
        var blueprint = BlueprintCraftingRecipe.findRecipes(level, "molds").stream()
                .map(holder -> holder.value()).filter(r -> r.output.get().is(MAGNET_MOLD.get())).findFirst().orElseThrow();
        h.assertTrue(blueprint.getMaxCrafted(inputs) == 1, "mold blueprint");
        var mold = blueprint.output.get();
        var alloy = new ItemStack(INGOT_NDFEB.get());
        var press = MetalPressRecipe.findRecipe(mold, alloy, level);
        h.assertTrue(MetalPressRecipe.isValidMold(level, mold) && press != null
                && press.value().output.get().is(NDFEB_MAGNET.get()) && press.value().output.get().getCount() == 1,
                "press one magnet");
        h.assertTrue(MetalPressRecipe.findRecipe(new ItemStack(SEAL_MOLD.get()), alloy, level) == null, "wrong mold");
        var magnet = NDFEB_MAGNET.get();
        AviationMaterialTests.craft(h, HIGH_PERFORMANCE_MOTOR.get(), 1, 3,
                null, coil, null, magnet, ie("component_steel"), magnet, null, coil, null);
        h.succeed();
    }
}
