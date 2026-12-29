package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.genetics.AnalyzerMenu;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.Genome.Crop;
import com.immersiveaeronautics.genetics.Genome.Minerals;
import com.immersiveaeronautics.genetics.Genome.Pair;
import com.immersiveaeronautics.registry.IAContent;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collections;
import java.util.Map;

import static com.immersiveaeronautics.genetics.Genome.Mineral.*;
import static com.immersiveaeronautics.registry.IADataComponents.GENOME;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GeneticsTests {
    private static ItemStack hemp() {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:seed")));
    }

    @GameTest(template="empty")
    public static void sugarCaneAndHempInheritance(GameTestHelper h) {
        var random = RandomSource.create(7331);
        var low = Collections.nCopies(7, new Pair(1, 2));
        var high = Collections.nCopies(7, new Pair(4, 5));
        var cane = new Genome(Crop.CANE, 1, low, QUARTZ, NONE);
        var sweet = new Genome(Crop.CANE, 3, high, QUARTZ, QUARTZ);
        h.assertTrue(cane.expressed() == NONE && cane.other() == QUARTZ, "Quartz carrier");
        h.assertTrue(cane.mineralOutcomes(cane).equals(Map.of(new Minerals(NONE, NONE), 1,
                new Minerals(NONE, QUARTZ), 2, new Minerals(QUARTZ, QUARTZ), 1)), "Cane carrier odds");
        h.assertTrue(cane.mineralOutcomes(sweet).equals(Map.of(
                new Minerals(NONE, QUARTZ), 2, new Minerals(QUARTZ, QUARTZ), 2)), "Cane test cross");
        var a = new Genome(Crop.HEMP, 4, low, VANADIUM, NICKEL);
        var b = new Genome(Crop.HEMP, 2, high, NICKEL, VANADIUM);
        h.assertTrue(a.expressed() == NICKEL && a.other() == VANADIUM, "Nickel dominance");
        h.assertTrue(new Genome(Crop.HEMP, 0, low, NICKEL, COPPER).expressed() == COPPER, "Copper dominance");
        var odds = Map.of(new Minerals(NICKEL, NICKEL), 1, new Minerals(NICKEL, VANADIUM), 2,
                new Minerals(VANADIUM, VANADIUM), 1);
        h.assertTrue(a.mineralOutcomes(b).equals(odds) && b.mineralOutcomes(a).equals(odds), "Hemp odds");
        var fixed = new Genome(Crop.HEMP, 6, high, VANADIUM, VANADIUM);
        int quartz = 0, vanadium = 0;
        for (int i = 0; i < 4096; i++) {
            var c = cane.cross(sweet, random);
            var child = a.cross(b, random);
            if (c.expressed() == QUARTZ) quartz++;
            if (child.expressed() == VANADIUM) vanadium++;
            h.assertTrue(c.generation() == 4 && child.generation() == 5, "Wrong generation");
            h.assertTrue(fixed.cross(fixed, random).minerals().equals(fixed.minerals()), "Fixed line drift");
            for (var pair : child.traits())
                h.assertTrue(pair.low() <= 2 && pair.high() >= 4, "Must inherit one allele from each parent");
        }
        h.assertTrue(Math.abs(quartz - 2048) < 130 && Math.abs(vanadium - 1024) < 130,
                "Seeded distribution " + quartz + "/" + vanadium);
        h.assertTrue(new Pair(2, 1).outcomes(new Pair(1, 2)).equals(Map.of(
                new Pair(1, 1), 1, new Pair(1, 2), 2, new Pair(2, 2), 1)), "Trait probabilities");
        try {
            a.cross(cane, random);
            h.fail("Cross-species child");
        } catch (IllegalArgumentException expected) {
            h.succeed();
        }
    }

    @GameTest(template="empty")
    public static void genomeStorageAndNetwork(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var traits = Genome.founder(Crop.HEMP, RandomSource.create(2)).traits();
        var genes = new Genome(Crop.HEMP, 2, traits, NICKEL, VANADIUM);
        var stack = hemp();
        stack.set(GENOME, genes);
        var restored = ItemStack.parse(access, stack.save(access)).orElseThrow();
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            ItemStack.STREAM_CODEC.encode(buf, restored);
            var decoded = ItemStack.STREAM_CODEC.decode(buf);
            h.assertTrue(Genome.accepts(decoded) && genes.equals(decoded.get(GENOME)), "Component round trip");
            stack.set(GENOME, new Genome(Crop.HEMP, 2, traits, VANADIUM, NICKEL));
            h.assertTrue(ItemStack.isSameItemSameComponents(stack, decoded), "Allele order must not split stacks");
        } finally {
            buf.release();
        }
        var wrong = new ItemStack(Items.SUGAR_CANE);
        wrong.set(GENOME, genes);
        h.assertTrue(!Genome.accepts(wrong), "Mismatched component accepted");
        var json = Genome.CODEC.encodeStart(JsonOps.INSTANCE, genes).getOrThrow().getAsJsonObject();
        json.addProperty("crop", "cane");
        h.assertTrue(Genome.CODEC.parse(JsonOps.INSTANCE, json).isError(), "Vanadium cane");
        json.addProperty("crop", "hemp");
        var badScore = json.deepCopy();
        badScore.getAsJsonArray("traits").get(0).getAsJsonArray().set(1, new com.google.gson.JsonPrimitive(6));
        h.assertTrue(Genome.CODEC.parse(JsonOps.INSTANCE, badScore).isError(), "Out-of-range trait score");
        json.getAsJsonArray("traits").remove(0);
        h.assertTrue(Genome.CODEC.parse(JsonOps.INSTANCE, json).isError(), "Short genome");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void analyzerAssembly(GameTestHelper h) {
        var level = h.getLevel();
        var input = new ItemStack[9];
        String[] ids = {"air", "electron_tube", "air", "tinted_glass", "component_electronic", "sheetmetal_steel",
                "treated_wood_horizontal", "light_engineering", "treated_wood_horizontal"};
        for (int i = 0; i < ids.length; i++) {
            var namespace = i == 0 || i == 2 || i == 3 ? "minecraft" : "immersiveengineering";
            input[i] = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(namespace, ids[i])));
        }
        var grid = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(input));
        var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                grid, level).orElseThrow();
        h.assertTrue(recipe.value().assemble(grid, level.registryAccess()).is(IAContent.GENE_ANALYZER.get().asItem()),
                "Analyzer recipe unavailable");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void analyzerRecordsOnce(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var level = h.getLevel();
        level.setBlockAndUpdate(pos, IAContent.GENE_ANALYZER.get().defaultBlockState());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.getCenter().add(0, 0, 1));
        var inv = player.getInventory();
        var menu = new AnalyzerMenu(3, inv, pos);
        inv.setItem(9, new ItemStack(Items.SUGAR_CANE, 32));
        inv.setItem(10, hemp());
        menu.quickMoveStack(player, 2);
        menu.quickMoveStack(player, 3);
        h.assertTrue(inv.getItem(9).getCount() == 31 && !inv.getItem(9).has(GENOME), "Plain stack changed");
        h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Items.WHEAT_SEEDS)), "Wrong seed accepted");
        h.assertTrue(!menu.clickMenuButton(player, 0) && menu.genome(0) == null, "Free sampling");
        inv.setItem(0, new ItemStack(Items.PAPER, 3));
        h.assertTrue(!menu.clickMenuButton(player, -1) && !menu.clickMenuButton(player, 2), "Invalid button");
        h.assertTrue(menu.clickMenuButton(player, 0) && menu.clickMenuButton(player, 1), "Samples");
        var record = menu.genome(0);
        h.assertTrue(record.crop() == Crop.CANE && menu.genome(1).crop() == Crop.HEMP, "Species");
        for (int i = 0; i < 2; i++)
            h.assertTrue(menu.genome(i).generation() == 0 && menu.genome(i).other() == NONE, "Founder gained mineral");
        h.assertTrue(!menu.clickMenuButton(player, 0) && record.equals(menu.genome(0))
                && inv.countItem(Items.PAPER) == 1, "Repeat sampling changed data or consumed paper");
        menu.quickMoveStack(player, 0);
        h.assertTrue(inv.countItem(Items.SUGAR_CANE) == 32 && inv.getItem(9).getCount() == 31, "Merged unlike samples");
        inv.setItem(11, new ItemStack(Items.OAK_SAPLING, 2));
        menu.quickMoveStack(player, 4);
        h.assertTrue(menu.clickMenuButton(player, 0) && menu.genome(0).crop() == Crop.OAK
                && menu.genome(0).other() == NONE && inv.getItem(11).getCount() == 1
                && !inv.getItem(11).has(GENOME), "Oak sampling touched the ordinary stack");
        level.removeBlock(pos, false);
        h.assertTrue(!menu.stillValid(player), "Broken analyzer stayed open");
        h.succeed();
    }
}
