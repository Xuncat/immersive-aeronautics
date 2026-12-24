package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.FermenterRecipe;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import java.util.List;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryMachineTests {
    private static MachineBlockEntity machine(GameTestHelper h,MachineKind kind){
        MachineBlockEntity m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(kind).defaultBlockState());
        m.setLevel(h.getLevel());m.setFormed(true,false);return m;
    }
    private static FluidStack fluid(String id,int amount,TemperatureTier tier){return TemperatureTier.apply(new FluidStack(IAFluids.get(id),amount),tier);}
    private static void tick(MachineBlockEntity m,int count){for(int i=0;i<count;i++)m.tickServer();}
    private static void power(MachineBlockEntity m){for(int i=0;i<32;i++)m.energyPort().receiveEnergy(8192,false);}
    private static MachineBlockEntity reload(GameTestHelper h,MachineBlockEntity m){CompoundTag saved=m.saveWithFullMetadata(h.getLevel().registryAccess());MachineBlockEntity next=machine(h,m.kind());next.loadWithComponents(saved,h.getLevel().registryAccess());return next;}
    @GameTest(template="empty") public static void compressorConservesAcrossReload(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);power(m);m.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(0).fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);
        tick(m,7);h.assertTrue(m.inputTank(0).getFluidAmount()==300 && m.progress()==7,"inlet holds all feed until completion");m=reload(h,m);tick(m,13);
        h.assertTrue(m.outputTank(0).getFluidAmount()==300,"reload must not duplicate or lose 300 mB");h.assertTrue(TemperatureTier.of(m.outputTank(0).getFluid())==TemperatureTier.COOL,"first stage produces COOL");
        tick(m,20);h.assertTrue(m.outputTank(0).getFluidAmount()==300,"completed batch must not replay");h.assertTrue(m.coolantTank().getFluidAmount()==300,"sealed refrigerant remains installed");h.succeed();
    }
    @GameTest(template="empty") public static void outageDoesNotConsumeInput(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);m.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(0).fill(fluid("air",1000,TemperatureTier.AMBIENT),EXECUTE);
        tick(m,10);h.assertTrue(m.inputTank(0).getFluidAmount()==1000,"no energy means no batch admission");m.energyPort().receiveEnergy(128,false);tick(m,1);int progress=m.progress();tick(m,10);
        h.assertTrue(m.progress()==progress,"outage pauses progress");h.assertTrue(m.outputTank(0).isEmpty(),"outage produces nothing");m=reload(h,m);power(m);tick(m,19);h.assertTrue(m.outputTank(0).getFluidAmount()==1000,"power recovery completes once");h.succeed();
    }
    @GameTest(template="empty") public static void blockedOutputDoesNotConsume(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);power(m);m.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(0).fill(fluid("air",1000,TemperatureTier.AMBIENT),EXECUTE);m.outputTank(0).fill(fluid("nitrogen",8000,TemperatureTier.AMBIENT),EXECUTE);
        tick(m,25);h.assertTrue(m.inputTank(0).getFluidAmount()==1000,"incompatible output must not consume input");m.outputTank(0).drain(8000,EXECUTE);tick(m,20);h.assertTrue(m.outputTank(0).getFluidAmount()==1000,"clearing output resumes");h.succeed();
    }
    @GameTest(template="empty") public static void redstonePauseKeepsInputsAndLastTickChecksOutputs(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);
        power(m);
        m.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);
        m.inputTank(0).fill(fluid("air",300,TemperatureTier.AMBIENT),EXECUTE);
        tick(m,19);
        m.invertRedstone();
        int energy=m.energyPort().getEnergyStored();
        tick(m,20);
        h.assertTrue(m.progress()==19 && m.inputTank(0).getFluidAmount()==300,"stop keeps full batch visible");
        m.outputTank(0).fill(fluid("nitrogen",8000,TemperatureTier.AMBIENT),EXECUTE);
        m.invertRedstone();
        tick(m,20);
        h.assertTrue(m.progress()==19 && m.inputTank(0).getFluidAmount()==300
                && m.energyPort().getEnergyStored()==energy,"blocked final tick pauses without charging");
        m.outputTank(0).drain(8000,EXECUTE);
        tick(m,1);
        h.assertTrue(m.inputTank(0).isEmpty() && m.outputTank(0).getFluidAmount()==300,"one tick settles exactly once");
        h.succeed();
    }
    @GameTest(template="empty") public static void twoCoolingStagesPreserveQuantity(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);power(m);m.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(0).fill(fluid("air",1000,TemperatureTier.COOL),EXECUTE);tick(m,20);
        h.assertTrue(m.outputTank(0).getFluidAmount()==1000,"second stage preserves quantity");h.assertTrue(TemperatureTier.of(m.outputTank(0).getFluid())==TemperatureTier.CRYOGENIC,"second stage reaches cryogenic");h.succeed();
    }
    @GameTest(template="empty") public static void liquefactionAndAirSeparation(GameTestHelper h){
        var m=machine(h,MachineKind.HEAT_EXCHANGER);power(m);m.coolantTank().fill(fluid("ammonia",1000,TemperatureTier.CRYOGENIC),EXECUTE);m.inputTank(0).fill(fluid("air",1000,TemperatureTier.CRYOGENIC),EXECUTE);tick(m,20);
        h.assertTrue(m.outputTank(0).getFluidAmount()==1000,"liquefaction preserves mB");FluidStack liquid=m.outputTank(0).drain(1000,EXECUTE);
        m.inputTank(0).fill(liquid.copyWithAmount(999),EXECUTE);tick(m,20);
        h.assertTrue(m.inputTank(0).getFluidAmount()==999&&m.outputTank(0).isEmpty(),"incomplete liquid air batch must wait");
        m.inputTank(0).fill(liquid.copyWithAmount(1),EXECUTE);tick(m,20);
        int[] expected={750,200,10,40};int total=0;for(int i=0;i<4;i++){int got=m.outputTank(i).getFluidAmount();h.assertTrue(got==expected[i],"air separation output "+i+" got="+got+" status="+m.status()+" feed="+m.inputTank(0).getFluid()+" progress="+m.progress());total+=got;}
        h.assertTrue(total==1000,"gas output total");h.assertTrue(m.returnTank().getFluidAmount()==200&&m.coolantTank().getFluidAmount()==800,"coolant loop accounted separately per batch");h.succeed();
    }
    @GameTest(template="empty") public static void anyAirOutputBlocksWholeBatch(GameTestHelper h){
        var m=machine(h,MachineKind.HEAT_EXCHANGER);power(m);m.coolantTank().fill(fluid("ammonia",1000,TemperatureTier.CRYOGENIC),EXECUTE);m.inputTank(0).fill(fluid("liquid_air",1000,TemperatureTier.CRYOGENIC),EXECUTE);m.outputTank(3).fill(fluid("immersivetechnology:carbon_dioxide",8000,TemperatureTier.AMBIENT),EXECUTE);
        tick(m,5);h.assertTrue(m.inputTank(0).getFluidAmount()==1000,"blocked minor component reserves whole batch");h.assertTrue(m.outputTank(0).isEmpty(),"cannot extract only preferred component");m.outputTank(3).drain(8000,EXECUTE);tick(m,20);h.assertTrue(m.outputTank(0).getFluidAmount()==750,"all four outputs resume together");h.succeed();
    }
    @GameTest(template="empty") public static void airSeparationRespects8000mBOutputCapacityAcrossBatches(GameTestHelper h){
        var m=machine(h,MachineKind.HEAT_EXCHANGER);power(m);m.coolantTank().fill(fluid("ammonia",1000,TemperatureTier.CRYOGENIC),EXECUTE);
        for(int batch=0;batch<10;batch++){
            h.assertTrue(m.inputTank(0).fill(fluid("liquid_air",1000,TemperatureTier.CRYOGENIC),EXECUTE)==1000,"accept exact liquid-air batch "+batch);
            tick(m,20);
            h.assertTrue(m.inputTank(0).isEmpty(),"complete accepted air batch "+batch);
        }
        int[] tenBatchTotals={7500,2000,100,400};int total=0;
        for(int tank=0;tank<4;tank++){int actual=m.outputTank(tank).getFluidAmount();h.assertTrue(actual==tenBatchTotals[tank],"ten batches preserve fixed-mB output "+tank+" got="+actual);total+=actual;}
        h.assertTrue(total==10000,"ten air batches produce exactly 10000mB gas");
        h.assertTrue(m.coolantTank().fill(fluid("ammonia",100,TemperatureTier.CRYOGENIC),EXECUTE)==100,"provide coolant for blocked eleventh batch");
        h.assertTrue(m.inputTank(0).fill(fluid("liquid_air",1000,TemperatureTier.CRYOGENIC),EXECUTE)==1000,"queue eleventh exact air batch");
        tick(m,5);
        h.assertTrue(m.inputTank(0).getFluidAmount()==1000,"8000mB nitrogen slot blocks the entire eleventh batch");
        h.assertTrue(m.outputTank(0).getFluidAmount()==7500&&m.outputTank(1).getFluidAmount()==2000&&m.outputTank(2).getFluidAmount()==100&&m.outputTank(3).getFluidAmount()==400,"blocked batch leaves all four outputs unchanged");
        h.assertTrue(m.coolantTank().getFluidAmount()==100,"blocked batch does not consume cold source");
        h.assertTrue(m.outputTank(0).drain(7500,EXECUTE).getAmount()==7500,"free the limiting nitrogen output");tick(m,20);
        h.assertTrue(m.inputTank(0).isEmpty(),"eleventh batch resumes after nitrogen space returns");
        int[] resumedTotals={750,2200,110,440};
        for(int tank=0;tank<4;tank++)h.assertTrue(m.outputTank(tank).getFluidAmount()==resumedTotals[tank],"all four outputs resume together after drain "+tank+" got="+m.outputTank(tank).getFluidAmount());
        h.assertTrue(m.coolantTank().isEmpty()&&m.returnTank().getFluidAmount()==1100,"coolant accounts separately from four air outputs");h.succeed();
    }
    @GameTest(template="empty") public static void coldOutagePausesUntilSupplyReturns(GameTestHelper h){
        var m=machine(h,MachineKind.HEAT_EXCHANGER);
        power(m);
        var cold=fluid("ammonia",100,TemperatureTier.CRYOGENIC);
        m.coolantTank().fill(cold,EXECUTE);
        m.inputTank(0).fill(fluid("liquid_air",1000,TemperatureTier.CRYOGENIC),EXECUTE);
        tick(m,19);
        m.coolantTank().drain(100,EXECUTE);
        int energy=m.energyPort().getEnergyStored();
        tick(m,20);
        m=reload(h,m);
        h.assertTrue(m.outputTank(0).isEmpty() && m.inputTank(0).getFluidAmount()==1000 && m.progress()==19
                && m.energyPort().getEnergyStored()==energy,"no loss or progress without cooling");
        m.coolantTank().fill(cold,EXECUTE);
        tick(m,1);
        h.assertTrue(m.inputTank(0).isEmpty() && m.outputTank(0).getFluidAmount()==750 && m.returnTank().getFluidAmount()==100,
                "return and all products settle on the last tick");
        h.succeed();
    }
    @GameTest(template="empty") public static void catalystWithdrawalCancelsUnfinishedReaction(GameTestHelper h){
        var m=machine(h,MachineKind.REACTOR);
        power(m);
        m.inputTank(0).fill(fluid("nitrogen",100,TemperatureTier.AMBIENT),EXECUTE);
        m.inputTank(1).fill(fluid("immersivetechnology:hydrogen",300,TemperatureTier.AMBIENT),EXECUTE);
        m.inventory().setStackInSlot(3,new ItemStack(IAContent.IRON_CATALYST.get()));
        tick(m,19);
        m.invertRedstone();
        h.assertTrue(m.canTakeItem(3) && m.inputTank(1).getFluidAmount()==300 && m.progress()==19,"stopped catalyst removable");
        var catalyst=m.inventory().extractItem(3,1,false);
        tick(m,1);
        h.assertTrue(m.progress()==0 && m.activeRecipe()==null && m.outputTank(0).isEmpty(),"cannot finish without catalyst");
        m.inventory().setStackInSlot(3,catalyst);
        m.invertRedstone();
        tick(m,1);
        h.assertTrue(m.progress()==1 && m.inputTank(0).getFluidAmount()==100,"new batch starts from zero");
        h.succeed();
    }
    @GameTest(template="empty") public static void returnBlockagePausesWithoutConsumption(GameTestHelper h){
        var m=machine(h,MachineKind.HEAT_EXCHANGER);power(m);m.coolantTank().fill(fluid("ammonia",1000,TemperatureTier.CRYOGENIC),EXECUTE);m.returnTank().fill(fluid("ammonia",8000,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(0).fill(fluid("liquid_air",1000,TemperatureTier.CRYOGENIC),EXECUTE);tick(m,20);
        h.assertTrue(m.inputTank(0).getFluidAmount()==1000&&m.coolantTank().getFluidAmount()==1000,"return blockage consumes neither feed nor coolant");m.returnTank().drain(8000,EXECUTE);tick(m,20);h.assertTrue(m.outputTank(0).getFluidAmount()==750,"unblocking return resumes");h.succeed();
    }
    @GameTest(template="empty") public static void reactorCatalystAndReload(GameTestHelper h){
        var m=machine(h,MachineKind.REACTOR);power(m);m.inputTank(0).fill(fluid("nitrogen",100,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(1).fill(fluid("immersivetechnology:hydrogen",300,TemperatureTier.AMBIENT),EXECUTE);tick(m,5);h.assertTrue(m.inputTank(0).getFluidAmount()==100,"missing catalyst must not consume feed");m.inventory().setStackInSlot(3,new ItemStack(IAContent.IRON_CATALYST.get()));tick(m,7);m=reload(h,m);tick(m,13);
        h.assertTrue(m.outputTank(0).getFluidAmount()==200,"ammonia reaction amount");h.assertTrue(m.inventory().getStackInSlot(3).getCount()==1,"catalyst nonconsumable");h.assertTrue(m.itemPort("output").extractItem(0,64,false).isEmpty(),"output cannot steal catalyst");h.succeed();
    }
    @GameTest(template="empty") public static void compressorPreservesCustomComponents(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);power(m);m.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);
        var tagged=fluid("air",1000,TemperatureTier.AMBIENT);var data=new CompoundTag();data.putString("test","keep");tagged.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(data));m.inputTank(0).fill(tagged,EXECUTE);tick(m,7);m=reload(h,m);tick(m,13);
        h.assertTrue(m.outputTank(0).getFluid().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).equals(tagged.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA)),"compressor preserves unrelated components across reload");h.succeed();
    }
    @GameTest(template="empty") public static void catalystAutomationUsesDedicatedSlot(GameTestHelper h){
        var m=machine(h,MachineKind.REACTOR);ItemStack remainder=m.itemPort("input").insertItem(0,new ItemStack(IAContent.IRON_CATALYST.get()),false);
        h.assertTrue(remainder.isEmpty()&&m.inventory().getStackInSlot(3).is(IAContent.IRON_CATALYST.get()),"automated catalyst enters dedicated slot before any recipe is selected");h.assertTrue(m.inventory().getStackInSlot(0).isEmpty(),"catalyst cannot become consumable feed");h.succeed();
    }
    @GameTest(template="empty") public static void catalystAccessFollowsRedstone(GameTestHelper h){
        var m=machine(h,MachineKind.REACTOR);power(m);m.inputTank(0).fill(fluid("nitrogen",100,TemperatureTier.AMBIENT),EXECUTE);m.inputTank(1).fill(fluid("immersivetechnology:hydrogen",300,TemperatureTier.AMBIENT),EXECUTE);m.inventory().setStackInSlot(3,new ItemStack(IAContent.IRON_CATALYST.get()));tick(m,1);
        h.assertTrue(!m.canTakeItem(3) && m.itemPort("input").extractItem(3,1,false).isEmpty(),"running catalyst protected");
        m.invertRedstone();
        h.assertTrue(m.canTakeItem(3) && m.itemPort("input").extractItem(3,1,false).isEmpty(),
                "redstone stop permits manual removal only");
        h.succeed();
    }
    @GameTest(template="empty") public static void polyethyleneNamesKeepLegacyRegistryPaths(GameTestHelper h){
        var block=IAContent.ENGINEERING_PLASTIC.get();var plate=IAContent.PLATE_PLASTIC.get();
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"engineering_plastic")),"PE block retains its world-save registry ID");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(plate).equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"plate_engineering_plastic")),"PE sheet retains its world-save registry ID");
        h.succeed();
    }
    @GameTest(template="empty") public static void onlyTheStorageTankIsAStandaloneMachine(GameTestHelper h){
        for (var kind : MachineKind.values()) {
            var id=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,kind.id());
            boolean tank=kind==MachineKind.TANK;
            h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id),"block id retained "+kind);
            h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)==tank,"block item "+kind);
            h.assertTrue(h.getLevel().getRecipeManager().byKey(id).isPresent()==tank,"standalone recipe "+kind);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void ownRecipesMustAllLoad(GameTestHelper h){
        for(String id:List.of("ammonia_from_meat","ethylene_from_petroleum_gas","molten_polyethylene_from_ethylene","insulated_tank","engineering_plastic_from_plates","engineering_plastic_plates_from_block","ptfe_from_plates"))
            h.assertTrue(h.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,id)).isPresent(),"recipe silently skipped: "+id);
        h.succeed();
    }
    @GameTest(template="empty") public static void meatFermentationRetainsOriginalRecipes(GameTestHelper h){
        for(Item item:List.of(Items.PORKCHOP,Items.COOKED_BEEF,Items.COD,Items.ROTTEN_FLESH)){
            var holder=FermenterRecipe.findRecipe(h.getLevel(),new ItemStack(item));h.assertTrue(holder!=null,"meat recipe must match "+item);FermenterRecipe r=holder.value();
            h.assertTrue(r.fluidOutput.getAmount()==300&&r.fluidOutput.getFluid()==IAFluids.get("ammonia"),"meat yields 300 mB ambient ammonia");
        }
        var apple=FermenterRecipe.findRecipe(h.getLevel(),new ItemStack(Items.APPLE));h.assertTrue(apple!=null&&apple.value().fluidOutput.getFluid()!=IAFluids.get("ammonia"),"original ethanol remains available");h.succeed();
    }
    @GameTest(template="empty")
    public static void compoundChargeLocksAndDeepChills(GameTestHelper h){
        var m=machine(h,MachineKind.COMPRESSOR);
        power(m);
        int initial=m.energyPort().getEnergyStored();
        var charge=fluid("compound_refrigerant",300,TemperatureTier.AMBIENT);
        h.assertTrue(m.fluidPort("coolant").fill(charge,EXECUTE)==300,"accept new charge");
        m.inputTank(0).fill(fluid("air",700,TemperatureTier.AMBIENT),EXECUTE);
        tick(m,6);
        m=reload(h,m);
        m.invertRedstone();
        h.assertTrue(m.manualPort("coolant_recovery").drain(300,EXECUTE).getAmount()==300,"remove charge");
        h.assertTrue(m.fluidPort("coolant").fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE)==0,"no downgrade exploit");
        m.invertRedstone();
        tick(m,10);
        h.assertTrue(m.progress()==6,"wait for correct charge");
        m.fluidPort("coolant").fill(charge,EXECUTE);
        tick(m,14);
        h.assertTrue(m.outputTank(0).getFluidAmount()==700 && TemperatureTier.of(m.outputTank(0).getFluid())==TemperatureTier.CRYOGENIC,"one pass");
        h.assertTrue(m.coolantTank().getFluidAmount()==300 && initial-m.energyPort().getEnergyStored()==3840,"closed charge and cost");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void hintsReportOnlyMissingAmounts(GameTestHelper h){
        var m=machine(h,MachineKind.REACTOR);
        var n=fluid("nitrogen",60,TemperatureTier.AMBIENT);
        m.inputTank(0).setFluid(n);
        m.inputTank(1).setFluid(n.copyWithAmount(20));
        m.inputTank(2).setFluid(fluid("immersivetechnology:hydrogen",280,TemperatureTier.AMBIENT));
        m.tickServer();
        var suggestion=m.reactionSuggestion();
        var gaps=suggestion.hints();
        h.assertTrue(suggestion.recipe()!=null && suggestion.recipe().acceptsCatalyst(new ItemStack(IAContent.IRON_CATALYST.get()))
                && m.inventory().getStackInSlot(3).isEmpty(),"the preview shows the suggested catalyst without inserting it");
        h.assertTrue(gaps.size()==4 && gaps.getFirst().toString().contains("missing_catalyst"),"two missing feeds and one catalyst");
        for(int i=1;i<=2;i++){
            var msg=(net.minecraft.network.chat.contents.TranslatableContents)gaps.get(i).getContents();
            h.assertTrue(msg.getArgs()[1].equals(20),"report deficit after summing split stacks");
        }
        m.inventory().setStackInSlot(3,new ItemStack(IAContent.IRON_CATALYST.get()));
        m.inputTank(0).setFluid(fluid("nitrogen",80,TemperatureTier.COOL));
        h.assertTrue(m.reactionHint().getFirst().toString().contains("wrong_temp"),"identify wrong temperature");
        m.inputTank(0).setFluid(n.copyWithAmount(80));
        m.inputTank(2).fill(fluid("immersivetechnology:hydrogen",20,TemperatureTier.AMBIENT),EXECUTE);
        m.tickServer();
        h.assertTrue(m.statusMessage().toString().contains("energy_gap"),"power deficit after feeds satisfied");
        h.assertTrue(m.inputTank(1).getFluidAmount()==20 && m.duration()==0,"hints never claim feed");
        h.succeed();
    }
}
