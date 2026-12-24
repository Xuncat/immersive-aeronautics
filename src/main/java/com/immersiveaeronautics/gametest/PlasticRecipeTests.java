package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.*;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlasticRecipeTests {
    @GameTest(template="empty") public static void ethylenePolymerizationMatchesExistingRefinery(GameTestHelper h){
        var found=RefineryRecipe.findRecipe(h.getLevel(),new FluidStack(IAFluids.get("ethylene"),1000),FluidStack.EMPTY,new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:plate_nickel"))));
        h.assertTrue(found!=null&&found.id().getNamespace().equals(ImmersiveAeronautics.MOD_ID),"IE refinery must find new ethylene polymerization");
        h.assertTrue(found.value().output.getFluid()==IAFluids.get("molten_polyethylene")&&found.value().output.getAmount()==1000,"polymerization produces 1000mB molten PE");h.succeed();
    }
    @GameTest(template="empty") public static void allPlasticMoldingRecipesReturnOriginalMold(GameTestHelper h){
        for(String material:new String[]{"polyethylene","ptfe"})for(boolean block:new boolean[]{false,true}){
            String moldId=block?"mold_packing_4":"mold_plate";var mold=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("immersiveengineering",moldId));
            String productId=material.equals("polyethylene")?"engineering_plastic":"ptfe";if(!block)productId="plate_"+productId;
            var product=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,productId));
            var found=BottlingMachineRecipe.findRecipe(h.getLevel(),new FluidStack(IAFluids.get("molten_"+material),block?4000:250),new ItemStack(mold));
            h.assertTrue(found!=null&&found.id().getNamespace().equals(ImmersiveAeronautics.MOD_ID),"bottling recipe must match "+productId);
            int moldCount=0,productCount=0;for(ItemStack output:found.value().output.get()){if(output.is(mold))moldCount+=output.getCount();if(output.is(product))productCount+=output.getCount();}
            h.assertTrue(moldCount==1&&productCount==(block?4:1),"bottling returns one mold and exact product quantity: "+productId+" molds="+moldCount+" products="+productCount+" outputs="+found.value().output.get());
        }h.succeed();
    }

    private static void assertRecipeType(GameTestHelper h,String namespace,String path,String typeNamespace,String typePath){
        var id=ResourceLocation.fromNamespaceAndPath(namespace,path);
        var found=h.getLevel().getRecipeManager().byKey(id);
        h.assertTrue(found.isPresent(),"fresh-world route recipe must load: "+id);
        var serializer=BuiltInRegistries.RECIPE_SERIALIZER.getKey(found.orElseThrow().value().getSerializer());
        h.assertTrue(serializer.equals(ResourceLocation.fromNamespaceAndPath(typeNamespace,typePath)),
                "fresh-world route recipe uses expected serializer: "+id+" -> "+serializer);
    }

    @GameTest(template="empty") public static void ipCrudeOilNaphthaAndWaterRouteLoadsForNewWorldPE(GameTestHelper h){
        assertRecipeType(h,"immersivepetroleum","distillationtower/oil","immersivepetroleum","distillation");
        assertRecipeType(h,"immersivepetroleum","hydrotreater/naphtha_cracking","immersivepetroleum","hydrotreater");
        assertRecipeType(h,ImmersiveAeronautics.MOD_ID,"ethylene_from_petroleum_gas","immersivepetroleum","distillation");
        h.succeed();
    }
}
