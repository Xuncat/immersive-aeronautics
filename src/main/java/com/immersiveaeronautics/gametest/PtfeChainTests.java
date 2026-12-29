package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.FermenterRecipe;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.recipe.FactoryRecipe;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PtfeChainTests {
    private static MachineBlockEntity reactor(GameTestHelper h){
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.REACTOR).defaultBlockState());
        m.setLevel(h.getLevel());m.setFormed(true,false);
        for(int i=0;i<32;i++)m.energyPort().receiveEnergy(8192,false);
        return m;
    }
    private static FactoryRecipe recipe(GameTestHelper h,String path){
        var value=h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,path)).orElseThrow().value();
        h.assertTrue(value instanceof FactoryRecipe,"recipe must be a factory recipe: "+path);
        return (FactoryRecipe)value;
    }
    private static void run(GameTestHelper h,MachineBlockEntity m,String path){
        var recipe=recipe(h,path);
        for(int tick=0;tick<recipe.time();tick++)m.tickServer();
    }

    @GameTest(template="empty") public static void seedsFermentIntoBiogasWithoutTouchingEthanol(GameTestHelper h){
        for(String seed:new String[]{"minecraft:wheat_seeds","minecraft:beetroot_seeds","minecraft:melon_seeds","minecraft:pumpkin_seeds","immersiveengineering:seed"}){
            var found=FermenterRecipe.findRecipe(h.getLevel(),new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(seed))));
            h.assertTrue(found!=null&&found.value().fluidOutput.getFluid()==IAFluids.get("biogas")&&found.value().fluidOutput.getAmount()==100,"seed must ferment into 100 mB biogas: "+seed);
        }
        var apple=FermenterRecipe.findRecipe(h.getLevel(),new ItemStack(Items.APPLE));
        h.assertTrue(apple!=null&&apple.value().fluidOutput.getFluid()==BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("immersiveengineering","ethanol")),"apple still ferments into ethanol");
        var beef=FermenterRecipe.findRecipe(h.getLevel(),new ItemStack(Items.BEEF));
        h.assertTrue(beef!=null&&beef.value().fluidOutput.getFluid()==IAFluids.get("ammonia"),"meat still ferments into ammonia");
        h.succeed();
    }

    @GameTest(template="empty") public static void ptfeChainRunsFromGlowstoneToMoltenPtfe(GameTestHelper h){
        var m=reactor(h);
        m.inputTank(0).fill(new FluidStack(IAFluids.get("immersivetechnology:sulfuric_acid"),100),EXECUTE);
        m.inventory().setStackInSlot(0,new ItemStack(Items.GLOWSTONE));
        h.assertTrue(m.matchedReaction()==null,"glowstone block is not dust");
        m.inventory().setStackInSlot(0,new ItemStack(Items.GLOWSTONE_DUST));
        run(h,m,"reactor_hydrofluoric_acid");
        FluidStack acid=m.outputTank(0).drain(100,EXECUTE);
        h.assertTrue(acid.getFluid()==IAFluids.get("hydrofluoric_acid")&&acid.getAmount()==100,"glowstone and sulfuric acid must yield hydrofluoric acid");

        m.inputTank(0).fill(acid,EXECUTE);
        m.inputTank(1).fill(new FluidStack(IAFluids.get("biogas"),100),EXECUTE);
        run(h,m,"reactor_tetrafluoroethylene");
        FluidStack monomer=m.outputTank(0).drain(100,EXECUTE);
        h.assertTrue(monomer.getFluid()==IAFluids.get("tetrafluoroethylene")&&monomer.getAmount()==100,"hydrofluoric acid and biogas must yield tetrafluoroethylene");

        m.inputTank(0).fill(monomer,EXECUTE);
        run(h,m,"reactor_ptfe_polymerization");
        h.assertTrue(m.outputTank(0).getFluid().getFluid()==IAFluids.get("molten_ptfe")&&m.outputTank(0).getFluidAmount()==100,"tetrafluoroethylene must polymerize into molten PTFE");
        h.succeed();
    }

    @GameTest(template="empty") public static void ptfeChainUsesPolyethyleneLiningOnly(GameTestHelper h){
        for(String path:new String[]{"reactor_hydrofluoric_acid","reactor_tetrafluoroethylene","reactor_ptfe_polymerization"})
            h.assertTrue(recipe(h,path).lining().equals("pe"),"startup chain must not require PTFE lining: "+path);
        h.succeed();
    }
}
