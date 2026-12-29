package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.*;
import blusunrize.immersiveengineering.api.excavator.MineralMix;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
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
        for(String path:new String[]{"ilmenite_ore","deepslate_ilmenite_ore","ingot_titanium","raw_vanadium","dust_vanadium","dust_molybdenum","ingot_aerospace_alloy","plate_aerospace_alloy","ingot_heat_resistant_alloy"})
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

    @GameTest(template="empty")
    public static void apatiteReplacesOnlyCalcite(GameTestHelper h) {
        var apatite = ia("apatite", 1);
        h.assertTrue(apatite.is(ItemTags.create(id("c","gems/apatite"))), "apatite gem tag");
        var center = new net.minecraft.server.level.ColumnPos(230,90);
        var seabed = new MineralVein(center, id("immersiveengineering","mineral/ancient_seabed"),32).getMineral(h.getLevel());
        h.assertTrue(seabed.weight == 15 && seabed.failChance == 0.05f && seabed.outputs.size() == 4, "ancient seabed properties");
        checkShare(h, seabed, 0.10f, s -> s.is(apatite.getItem()), "seabed apatite");
        checkShare(h, seabed, 0.55f, s -> s.is(Items.CALCITE), "seabed calcite");
        checkShare(h, seabed, 0.30f, s -> s.is(Items.DRIPSTONE_BLOCK), "seabed dripstone");
        checkShare(h, seabed, 0.05f, s -> s.is(Items.BONE_BLOCK), "seabed bone");

        var dolomite = new MineralVein(center, id("immersivetechnology","mineral/dolomite"),32).getMineral(h.getLevel());
        h.assertTrue(dolomite.weight == 5 && dolomite.failChance == 0.2f && dolomite.outputs.size() == 5, "dolomite properties");
        checkShare(h, dolomite, 0.05f, s -> s.is(apatite.getItem()), "dolomite apatite");
        checkShare(h, dolomite, 0.55f, s -> s.is(Items.CALCITE), "dolomite calcite");
        checkShare(h, dolomite, 0.20f, s -> s.is(Items.DRIPSTONE_BLOCK), "dolomite dripstone");
        checkShare(h, dolomite, 0.10f, s -> s.is(ItemTags.create(id("c","ores/magnesium"))), "dolomite magnesium");
        checkShare(h, dolomite, 0.10f, s -> s.is(ItemTags.create(id("c","ores/chromium"))), "dolomite chromium");
        h.succeed();
    }

    private static void checkShare(GameTestHelper h, MineralMix mix, float share,
                                   java.util.function.Predicate<ItemStack> matches, String label) {
        h.assertTrue(mix.outputs.stream().anyMatch(o -> matches.test(o.stack().get())
                && Math.abs(o.chance() - share) < 1e-6f), label + " share must be " + share);
    }

    @GameTest(template="empty")
    public static void crusherMakesApatiteDust(GameTestHelper h) {
        var recipe = CrusherRecipe.findRecipe(h.getLevel(),ia("apatite",1));
        h.assertTrue(recipe != null, "crusher accepts apatite");
        var dust = recipe.value().output.get();
        h.assertTrue(dust.is(item(ImmersiveAeronautics.MOD_ID,"dust_apatite")) && dust.getCount() == 1, "one apatite dust");
        h.assertTrue(dust.is(ItemTags.create(id("c","dusts/apatite"))) && dust.is(ItemTags.create(id("c","dusts")))
                && !dust.is(ItemTags.create(id("c","dusts/phosphorus"))), "apatite dust is not phosphorus");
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
        var miner = h.makeMockPlayer(GameType.SURVIVAL);
        var rawUranium = item("immersiveengineering", "raw_uranium");
        var rawVanadium = item(ImmersiveAeronautics.MOD_ID, "raw_vanadium");
        var dust = item(ImmersiveAeronautics.MOD_ID, "dust_vanadium");
        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        var silkPickaxe = pickaxe.copy();
        var fortunePickaxe = pickaxe.copy();
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        silkPickaxe.enchant(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        fortunePickaxe.enchant(enchantments.getHolderOrThrow(Enchantments.FORTUNE), 3);
        var random = RandomSource.create(17);

        for (var path : new String[]{"ore_uranium", "deepslate_ore_uranium"}) {
            var block = BuiltInRegistries.BLOCK.get(id("immersiveengineering", path));
            var table = level.getServer().reloadableRegistries().getLootTable(block.getLootTable());
            for (var tool : new ItemStack[]{pickaxe, fortunePickaxe}) {
                var params = oreLootParams(level, block, tool, miner);
                int hits = 0;
                for (int attempt = 0; attempt < 2048; attempt++) {
                    var drops = table.getRandomItems(params, random);
                    h.assertTrue(drops.stream().anyMatch(stack -> stack.is(rawUranium)), path + " must drop raw uranium");
                    h.assertTrue(drops.stream().noneMatch(stack -> stack.is(dust)), "mining never drops vanadium dust");
                    int raw = drops.stream().filter(stack -> stack.is(rawVanadium)).mapToInt(ItemStack::getCount).sum();
                    h.assertTrue(raw <= 1, "at most one raw vanadium even with Fortune");
                    hits += raw;
                }
                h.assertTrue(hits >= 330 && hits <= 490, path + " expected about 20% raw vanadium, got " + hits + "/2048");
            }
            var silk = oreLootParams(level, block, silkPickaxe, miner);
            var unattended = oreLootParams(level, block, pickaxe, null);
            for (int i = 0; i < 64; i++) {
                var drops = table.getRandomItems(silk, random);
                h.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), "Silk Touch retains only the ore");
                h.assertTrue(table.getRandomItems(unattended, random).stream().noneMatch(stack -> stack.is(rawVanadium)),
                        "no player mining bonus for unattended drops");
            }
        }
        h.succeed();
    }

    private static LootParams oreLootParams(ServerLevel level, Block block, ItemStack tool, Player miner) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.BLOCK_STATE, block.defaultBlockState())
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, tool)
                .withOptionalParameter(LootContextParams.THIS_ENTITY, miner)
                .create(LootContextParamSets.BLOCK);
    }

    @GameTest(template="empty")
    public static void crusherVanadiumRoutes(GameTestHelper h) {
        var level = h.getLevel();
        var dust = item(ImmersiveAeronautics.MOD_ID,"dust_vanadium");
        for (var path : new String[]{"ore_uranium","deepslate_ore_uranium"}) {
            var found = CrusherRecipe.findRecipe(level, stack("immersiveengineering",path,1));
            h.assertTrue(found != null && found.id().equals(id("immersiveengineering","crusher/ore_uranium")),
                    "replace the original ore recipe without a competing recipe");
            var recipe = found.value();
            var output = recipe.output.get();
            h.assertTrue(output.is(item("immersiveengineering","dust_uranium")) && output.getCount()==2, "two uranium dust");
            h.assertTrue(recipe.secondaryOutputs.size()==2, "two independent secondaries");
            h.assertTrue(recipe.secondaryOutputs.stream().anyMatch(s -> s.chance()==0.1f
                    && s.stack().get().is(item("immersiveengineering","dust_lead"))), "retain 10% lead");
            h.assertTrue(recipe.secondaryOutputs.stream().anyMatch(s -> s.chance()==0.2f
                    && s.stack().get().is(dust) && s.stack().get().getCount()==1), "20% chance for one vanadium dust");
        }
        var raw = ia("raw_vanadium",1);
        h.assertTrue(raw.is(net.minecraft.tags.ItemTags.create(id("c","raw_materials/vanadium")))
                && raw.is(net.minecraft.tags.ItemTags.create(id("c","raw_materials"))), "raw vanadium tags");
        var crush = CrusherRecipe.findRecipe(level,raw);
        h.assertTrue(crush != null && crush.value().output.get().is(dust) && crush.value().output.get().getCount()==1
                && crush.value().secondaryOutputs.isEmpty(), "one raw vanadium to exactly one dust");
        for (var path : new String[]{"raw_uranium","raw_block_uranium"}) {
            var recipe = CrusherRecipe.findRecipe(level,stack("immersiveengineering",path,1));
            h.assertTrue(recipe != null && recipe.value().secondaryOutputs.stream().noneMatch(s -> s.stack().get().is(dust)),
                    "no second vanadium roll from " + path);
        }
        h.succeed();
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
