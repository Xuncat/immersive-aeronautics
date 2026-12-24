package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.tool.assembler.AssemblerHandler;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AviationMaterialTests {
    private static ResourceLocation id(String namespace, String path) { return ResourceLocation.fromNamespaceAndPath(namespace, path); }
    private static Item item(String path) { return BuiltInRegistries.ITEM.get(id(ImmersiveAeronautics.MOD_ID, path)); }

    private static void assertRecipe(GameTestHelper h, String path, String serializerNamespace, String serializerPath, String resultPath, int count) {
        var recipeId = id(ImmersiveAeronautics.MOD_ID, path);
        var found = h.getLevel().getRecipeManager().byKey(recipeId);
        h.assertTrue(found.isPresent(), "recipe must load: " + recipeId);
        var recipe = found.orElseThrow().value();
        var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        h.assertTrue(serializer.equals(id(serializerNamespace, serializerPath)), "recipe uses expected serializer: " + recipeId + " -> " + serializer);
        if (resultPath != null) {
            h.assertTrue(recipe instanceof CraftingRecipe, "recipe must be a crafting recipe: " + recipeId);
            ItemStack result = ((CraftingRecipe) recipe).getResultItem(h.getLevel().registryAccess());
            h.assertTrue(result.is(item(resultPath)) && result.getCount() == count, "recipe output: " + recipeId + " -> " + result);
        }
    }

    @GameTest(template="empty") public static void aviationBlocksAndSealsAreRegistered(GameTestHelper h){
        for(String path:new String[]{"sheetmetal_aerospace_alloy","cabin_wall","reinforced_aviation_glass","aviation_engineering","aviation_rs_engineering","gasket","chemical_resistant_seal","glass_fiber","insulating_liner"})
            h.assertTrue(item(path)!=Items.AIR,"content must be registered: "+path);
        Block glass=BuiltInRegistries.BLOCK.get(id(ImmersiveAeronautics.MOD_ID,"reinforced_aviation_glass"));
        h.assertTrue(!glass.defaultBlockState().canOcclude(),"aviation glass must not occlude neighbours");
        h.succeed();
    }

    @GameTest(template="empty") public static void aerospaceSheetmetalFollowsIronSheetmetalRecipe(GameTestHelper h){
        assertRecipe(h,"crafting/sheetmetal_aerospace_alloy","minecraft","crafting_shaped","sheetmetal_aerospace_alloy",4);
        h.succeed();
    }

    @GameTest(template="empty") public static void aviationBlocksHaveRecipes(GameTestHelper h){
        assertRecipe(h,"crafting/cabin_wall","minecraft","crafting_shaped","cabin_wall",4);
        var aerospace = item("sheetmetal_aerospace_alloy");
        var aluminum = BuiltInRegistries.ITEM.get(id("immersiveengineering", "sheetmetal_aluminum"));
        craft(h, "cabin_wall", 4, 2, aerospace, aluminum, aluminum, aerospace);
        assertRecipe(h,"alloysmelter/reinforced_aviation_glass","immersiveengineering","alloy",null,0);
        assertRecipe(h,"crafting/aviation_engineering","minecraft","crafting_shaped","aviation_engineering",4);
        assertRecipe(h,"crafting/aviation_rs_engineering","immersiveengineering","turn_and_copy",null,0);
        h.succeed();
    }

    @GameTest(template="empty") public static void sealsAndLinerHaveRecipes(GameTestHelper h){
        assertRecipe(h,"crafting/gasket","minecraft","crafting_shaped","gasket",8);
        assertRecipe(h,"crafting/chemical_resistant_seal","minecraft","crafting_shaped","chemical_resistant_seal",8);
        assertRecipe(h,"crafting/glass_fiber","minecraft","crafting_shaped","glass_fiber",2);
        assertRecipe(h,"crafting/insulating_liner","minecraft","crafting_shapeless","insulating_liner",4);
        h.succeed();
    }

    @GameTest(template="empty") public static void sheetmetalIsTaggedForDownstreamRecipes(GameTestHelper h){
        var tag=net.minecraft.tags.ItemTags.create(id("c","sheetmetals/aerospace_alloy"));
        h.assertTrue(new ItemStack(item("sheetmetal_aerospace_alloy")).is(tag),"sheetmetal must be in c:sheetmetals/aerospace_alloy");
        var plates=net.minecraft.tags.ItemTags.create(id("c","plates/aerospace_alloy"));
        h.assertTrue(new ItemStack(item("plate_aerospace_alloy")).is(plates),"plate must be in c:plates/aerospace_alloy");
        h.succeed();
    }
    private static void craft(GameTestHelper h,String result,int count,int width,Item... slots) {
        craft(h,item(result),count,width,slots);
    }

    static void craft(GameTestHelper h,Item result,int count,int width,Item... slots) {
        var grid=net.minecraft.world.item.crafting.CraftingInput.of(width,slots.length/width,
                java.util.Arrays.stream(slots).map(i->i==null?ItemStack.EMPTY:new ItemStack(i)).toList());
        var level=h.getLevel();
        var recipes=level.getRecipeManager().getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,grid,level);
        h.assertTrue(recipes.size()==1,"expected one match for "+result+", got "+recipes.stream().map(r->r.id()).toList());
        var stack=recipes.getFirst().value().assemble(grid,level.registryAccess());
        h.assertTrue(stack.is(result) && stack.getCount()==count,"wrong output for "+result);
        var pattern = NonNullList.withSize(9,ItemStack.EMPTY);
        for (int i=0;i<slots.length;i++) pattern.set((i/width)*3 + i%width,grid.getItem(i));
        var recipe = recipes.getFirst().value();
        var queries = AssemblerHandler.findAdapter(recipe).getQueriedInputs(recipe,pattern,level);
        h.assertTrue(queries.size()==grid.ingredientCount(),"assembler inputs for "+result);
    }
    @GameTest(template="empty")
    public static void sealsAreDistinctFromPlasticBlocksAndBuckets(GameTestHelper h) {
        var pe=item("plate_engineering_plastic");
        var ptfe=item("plate_ptfe");
        craft(h,"engineering_plastic",1,2,pe,pe,pe,pe);
        craft(h,"ptfe",1,2,ptfe,ptfe,ptfe,ptfe);
        craft(h,"plastic_bucket",1,3,pe,null,pe,pe,null,pe);
        craft(h,"gasket",8,3,null,pe,null,pe,null,pe,null,pe,null);
        craft(h,"chemical_resistant_seal",8,3,null,ptfe,null,ptfe,null,ptfe,null,ptfe,null);
        var steel=BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:sheetmetal_steel"));
        var liner=item("insulating_liner");
        craft(h,"tank_shell",1,3,steel,null,steel,null,item("gasket"),null,steel,null,steel);
        craft(h,"insulated_tank",4,3,null,liner,null,Items.GLASS,item("tank_shell"),Items.GLASS,null,liner,null);
        var heat=item("ingot_heat_resistant_alloy");
        craft(h,"engine_block",1,3,null,heat,null,heat,item("dust_molybdenum"),heat,null,item("chemical_resistant_seal"),null);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void assembleBlowerAndEngineeringBlocks(GameTestHelper h) {
        var steel = BuiltInRegistries.ITEM.get(id("immersiveengineering","sheetmetal_steel"));
        var gear = BuiltInRegistries.ITEM.get(id("immersiveengineering","component_steel"));
        var coil = BuiltInRegistries.ITEM.get(id("immersiveengineering","coil_lv"));
        craft(h,"steel_impeller",1,3,null,steel,null,steel,gear,steel,null,steel,null);
        craft(h,"sealed_vent",1,3,item("gasket"),item("glass_fiber"),item("gasket"));
        craft(h,"sealed_vent",2,3,null,item("glass_fiber"),null,item("gasket"),item("steel_mesh"),item("gasket"));
        craft(h,"blower",1,3,item("sealed_vent"),item("steel_impeller"),coil);
        var sheet = item("sheetmetal_aerospace_alloy");
        craft(h,"aviation_frame",1,3,sheet,null,sheet,null,item("ingot_aerospace_alloy"),null,sheet,null,sheet);
        var frame = item("aviation_frame");
        craft(h,"airlock_door",1,3,null,item("reinforced_aviation_glass"),null,
                item("gasket"),frame,item("gasket"),null,gear,null);
        craft(h,"aviation_engineering",4,3,null,gear,null,gear,frame,gear,null,gear,null);
        var dust = Items.REDSTONE;
        craft(h,"aviation_rs_engineering",4,3,null,dust,null,dust,frame,dust,null,dust,null);
        craft(h,"aviation_rs_engineering",4,3,dust,null,dust,null,frame,null,dust,null,dust);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void assembleFourPiecesFromFourFabricAndSixPlates(GameTestHelper h) {
        var seal = item("chemical_resistant_seal");
        var insulation = item("insulating_liner");
        var ptfe = item("plate_ptfe");
        var plate = item("plate_aerospace_alloy");
        var titanium = item("ingot_titanium");
        for(String fabric:new String[]{"aerospace_fabric","aramid_fabric"})
            craft(h,"suit_liner",1,3,null,item(fabric),null,insulation,ptfe,insulation,null,seal,null);
        craft(h,"composite_plating",2,3,plate,ptfe,plate);
        craft(h,"sealed_visor",1,3,seal,item("reinforced_aviation_glass"),seal);
        craft(h,"oxygen_tank",1,3,null,seal,null,titanium,ptfe,titanium,null,titanium,null);
        var panel = item("composite_plating");
        var liner = item("suit_liner");
        craft(h,"space_helmet",1,1,panel,item("sealed_visor"),liner);
        craft(h,"space_suit",1,3,null,item("oxygen_tank"),null,panel,liner,panel);
        craft(h,"space_leggings",1,3,null,liner,null,panel,null,panel);
        craft(h,"space_boots",1,1,liner,panel);
        h.succeed();
    }
}
