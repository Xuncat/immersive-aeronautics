package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.*;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OreMaterialTests {
    private static ResourceLocation id(String namespace, String path) { return ResourceLocation.fromNamespaceAndPath(namespace, path); }
    private static Item item(String namespace, String path) { return BuiltInRegistries.ITEM.get(id(namespace, path)); }
    private static ItemStack stack(String namespace, String path, int count) { return new ItemStack(item(namespace, path), count); }
    private static ItemStack ia(String path, int count) { return stack(ImmersiveAeronautics.MOD_ID, path, count); }

    @GameTest(template="empty") public static void oreAndMetalContentIsRegistered(GameTestHelper h){
        for(String path:new String[]{"ilmenite_ore","deepslate_ilmenite_ore","ingot_titanium","dust_vanadium","dust_molybdenum","ingot_aerospace_alloy","plate_aerospace_alloy","ingot_heat_resistant_alloy"})
            h.assertTrue(item(ImmersiveAeronautics.MOD_ID,path)!=Items.AIR,"content must be registered: "+path);
        for(String path:new String[]{"ilmenite_ore","deepslate_ilmenite_ore"}){
            Block block=BuiltInRegistries.BLOCK.get(id(ImmersiveAeronautics.MOD_ID,path));
            h.assertTrue(block.defaultBlockState().requiresCorrectToolForDrops(),"ore must require a correct tool: "+path);
        }
        h.succeed();
    }

    @GameTest(template="empty") public static void titaniumSmeltingMatchesArcFurnace(GameTestHelper h){
        var additives=NonNullList.withSize(1,ItemStack.EMPTY);
        additives.set(0,stack("immersiveengineering","coal_coke",1));
        var found=ArcFurnaceRecipe.findRecipe(h.getLevel(),ia("ilmenite_ore",1),additives);
        h.assertTrue(found!=null&&found.id().getNamespace().equals(ImmersiveAeronautics.MOD_ID),"arc furnace must find ilmenite smelting");
        h.assertTrue(found.value().output.get().get(0).is(item(ImmersiveAeronautics.MOD_ID,"ingot_titanium"))&&found.value().output.get().get(0).getCount()==2,"one ore smelts to two titanium ingots");
        h.succeed();
    }

    @GameTest(template="empty") public static void alloysMatchArcFurnace(GameTestHelper h){
        var aerospaceAdditives=NonNullList.withSize(2,ItemStack.EMPTY);
        aerospaceAdditives.set(0,ia("dust_vanadium",1));aerospaceAdditives.set(1,stack("immersiveengineering","ingot_aluminum",1));
        var aerospace=ArcFurnaceRecipe.findRecipe(h.getLevel(),ia("ingot_titanium",4),aerospaceAdditives);
        h.assertTrue(aerospace!=null&&aerospace.id().equals(id(ImmersiveAeronautics.MOD_ID,"arcfurnace/alloy_aerospace")),"titanium with vanadium and aluminium must match the aerospace alloy recipe");
        h.assertTrue(aerospace.value().output.get().get(0).is(item(ImmersiveAeronautics.MOD_ID,"ingot_aerospace_alloy"))&&aerospace.value().output.get().get(0).getCount()==4,"aerospace alloy yields four ingots");

        var heatAdditives=NonNullList.withSize(1,ItemStack.EMPTY);
        heatAdditives.set(0,stack("immersivetechnology","ingot_chromium",1));
        var heat=ArcFurnaceRecipe.findRecipe(h.getLevel(),stack("immersiveengineering","ingot_nickel",2),heatAdditives);
        h.assertTrue(heat!=null&&heat.id().equals(id(ImmersiveAeronautics.MOD_ID,"arcfurnace/alloy_heat_resistant")),"nickel with chromium must match the heat-resistant alloy recipe");
        h.assertTrue(heat.value().output.get().get(0).is(item(ImmersiveAeronautics.MOD_ID,"ingot_heat_resistant_alloy"))&&heat.value().output.get().get(0).getCount()==3,"heat-resistant alloy output");
        h.succeed();
    }

    @GameTest(template="empty") public static void aerospacePlatePressesFromIngot(GameTestHelper h){
        var found=MetalPressRecipe.findRecipe(stack("immersiveengineering","mold_plate",1),ia("ingot_aerospace_alloy",1),h.getLevel());
        h.assertTrue(found!=null&&found.value().output.get().is(item(ImmersiveAeronautics.MOD_ID,"plate_aerospace_alloy")),"metal press must turn aerospace ingot into plate");
        h.succeed();
    }

    @GameTest(template="empty") public static void lateriteKeepsDepletionAndResolvesTitanium(GameTestHelper h){
        var center=new net.minecraft.server.level.ColumnPos(230,90);
        var vein=new blusunrize.immersiveengineering.api.excavator.MineralVein(center,id("immersiveengineering","mineral/laterite"),32);
        vein.setDepletion(107);
        var loaded=blusunrize.immersiveengineering.api.excavator.MineralVein.readFromNBT(vein.writeToNBT());
        h.assertTrue(loaded.getPos().equals(center)&&loaded.getDepletion()==107&&loaded.getRadius()==32,"saved vein metadata");
        var ore=loaded.getMineral(h.getLevel());
        var random=new java.util.Random(17);
        var titanium=net.minecraft.tags.ItemTags.create(id("c","ores/titanium"));
        int hits=0;
        for(int i=0;i<2048;i++)if(ore.getRandomOre(random).is(titanium))hits++;
        h.assertTrue(hits>100 && hits<300,"normalized titanium share in laterite samples: "+hits);
        h.assertTrue(loaded.getDepletion()==107,"lookup does not consume a vein");
        h.succeed();
    }

    @GameTest(template="empty") public static void ilmeniteMineralMixLoads(GameTestHelper h){
        var recipeId=id(ImmersiveAeronautics.MOD_ID,"mineral/ia_ilmenite");
        var found=h.getLevel().getRecipeManager().byKey(recipeId);
        h.assertTrue(found.isPresent(),"ilmenite mineral mix must load: "+recipeId);
        var serializer=BuiltInRegistries.RECIPE_SERIALIZER.getKey(found.orElseThrow().value().getSerializer());
        h.assertTrue(serializer.equals(id("immersiveengineering","mineral_mix")),"mineral mix uses the excavator serializer: "+serializer);
        h.succeed();
    }

    @GameTest(template="empty") public static void copperCrushingKeepsGoldAndAddsMolybdenum(GameTestHelper h){
        var found=CrusherRecipe.findRecipe(h.getLevel(),stack("minecraft","copper_ore",1));
        h.assertTrue(found!=null&&found.id().equals(id("immersiveengineering","crusher/ore_copper")),"copper ore must still crush through the IE recipe");
        boolean gold=false,molybdenum=false;
        for(StackWithChance secondary:found.value().secondaryOutputs){
            ItemStack output=secondary.stack().get();
            if(output.is(item("immersiveengineering","dust_gold")))gold=true;
            if(output.is(item(ImmersiveAeronautics.MOD_ID,"dust_molybdenum"))){molybdenum=true;h.assertTrue(secondary.chance()==0.1f,"molybdenum chance");}
        }
        h.assertTrue(gold,"original gold secondary must stay");
        h.assertTrue(molybdenum,"copper crushing must add molybdenum secondary");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void vanadiumDropsWithRawUranium(GameTestHelper h) {
        var level = h.getLevel();
        var rawUranium = item("immersiveengineering", "raw_uranium");
        var vanadium = item(ImmersiveAeronautics.MOD_ID, "dust_vanadium");
        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        var silkPickaxe = pickaxe.copy();
        silkPickaxe.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        var random = RandomSource.create(17);

        for (var path : new String[]{"ore_uranium", "deepslate_ore_uranium"}) {
            var block = BuiltInRegistries.BLOCK.get(id("immersiveengineering", path));
            var table = level.getServer().reloadableRegistries().getLootTable(block.getLootTable());
            var normal = oreLootParams(level, block, pickaxe);
            var silk = oreLootParams(level, block, silkPickaxe);

            int successfulDrops = 0;
            for (int attempt = 0; attempt < 64; attempt++) {
                var drops = table.getRandomItems(normal, random);
                h.assertTrue(drops.stream().anyMatch(stack -> stack.is(rawUranium)), path + " must drop raw uranium");
                int dust = drops.stream().filter(stack -> stack.is(vanadium)).mapToInt(ItemStack::getCount).sum();
                h.assertTrue(dust <= 1, path + " must drop at most one vanadium dust");
                successfulDrops += dust;

                var silkDrops = table.getRandomItems(silk, random);
                h.assertTrue(silkDrops.size() == 1 && silkDrops.getFirst().is(block.asItem()),
                        path + " must drop only the ore block with Silk Touch");
            }
            h.assertTrue(successfulDrops > 0 && successfulDrops < 64, path + " must sometimes drop vanadium dust");
        }
        h.succeed();
    }

    private static LootParams oreLootParams(ServerLevel level, Block block, ItemStack tool) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.BLOCK_STATE, block.defaultBlockState())
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, tool)
                .create(LootContextParamSets.BLOCK);
    }

    @GameTest(template="empty") public static void ilmeniteWorldgenFeaturesLoad(GameTestHelper h){
        var access=h.getLevel().registryAccess();
        h.assertTrue(access.registryOrThrow(Registries.CONFIGURED_FEATURE).containsKey(id(ImmersiveAeronautics.MOD_ID,"ilmenite_ore")),"configured feature must load");
        h.assertTrue(access.registryOrThrow(Registries.PLACED_FEATURE).containsKey(id(ImmersiveAeronautics.MOD_ID,"ilmenite_ore")),"placed feature must load");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void chromiumSupplyUsesExistingOre(GameTestHelper h){
        var chromium=stack("immersivetechnology","ore_chromium",1);
        var recipe=ArcFurnaceRecipe.findRecipe(h.getLevel(),chromium,NonNullList.withSize(1,ItemStack.EMPTY));
        h.assertTrue(recipe!=null,"IT chromium ore has a loaded arc furnace recipe");
        var output=recipe.value().output.get().getFirst();
        h.assertTrue(output.getCount()==2 && output.is(item("immersivetechnology","ingot_chromium")),"two chromium ingots per ore block");
        h.succeed();
    }
}
