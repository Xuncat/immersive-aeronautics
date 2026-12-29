package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.*;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.immersiveaeronautics.excavator.RareEarth.*;
import static com.immersiveaeronautics.registry.IADataComponents.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FilterTests {
    private static MachineBlockEntity reactor(GameTestHelper h){
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.REACTOR).defaultBlockState());
        m.setLevel(h.getLevel());
        m.setFormed(true,true);
        for(int i=0;i<32;i++)m.energyPort().receiveEnergy(8192,false);
        return m;
    }
    private static void tick(MachineBlockEntity m,int n){for(int i=0;i<n;i++)m.tickServer();}
    private static ItemStack fresh(){return new ItemStack(IAContent.FILTER.get());}
    private static final RareEarthComposition ORE=new RareEarthComposition(Map.of(PR,25000,ND,55000));

    @GameTest(template="empty")
    public static void wetFilterRepairAndRemoval(GameTestHelper h){
        var level=h.getLevel();
        var plate=new ItemStack(IAContent.PLATE_PTFE.get());
        var parts=CraftingInput.of(2,2,List.of(plate,plate,
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:component_steel"))),
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersive_aeronautics:steel_mesh")))));
        var recipes=level.getRecipeManager();
        var filter=recipes.getRecipeFor(RecipeType.CRAFTING,parts,level).orElseThrow().value().assemble(parts,level.registryAccess());
        h.assertTrue(FilterItem.clean(filter) && filter.getMaxStackSize()==1 && !filter.isDamageableItem(),"craft single filter without durability");
        var m=reactor(h);
        var inv=m.inventory();
        filter.set(FILTER_RESIDUE,50000);
        inv.setStackInSlot(3,filter);
        FilterBatch.plan(inv,ORE,false).settle(inv,0);
        tick(m,2);
        h.assertTrue(m.canTakeItem(3) && m.status().equals("filter_broken"),"broken mount waits for clean spare");
        var restored=reactor(h);
        restored.loadWithComponents(m.saveWithFullMetadata(level.registryAccess()),level.registryAccess());
        var dropped=restored.takeItemsForRemoval();
        h.assertTrue(dropped.size()==1 && restored.takeItemsForRemoval().isEmpty(),"one drop across reload and teardown");
        var broken=dropped.getFirst();
        h.assertTrue(broken.is(IAContent.BROKEN_FILTER.get()),"spent housing");
        var grid=CraftingInput.of(2,1,List.of(plate,broken));
        var repair=recipes.getRecipeFor(RecipeType.CRAFTING,grid,level).orElseThrow().value();
        var repaired=repair.assemble(grid,level.registryAccess());
        h.assertTrue(repaired.is(IAContent.FILTER.get()) && ORE.equals(repaired.get(RARE_EARTHS))
                && repaired.get(FILTER_RESIDUE)==50000 && broken.is(IAContent.BROKEN_FILTER.get()),"repair preserves both fractions");
        h.assertTrue(!repair.matches(CraftingInput.of(3,1,List.of(plate,broken,broken)),level),"never merge two spent cartridges");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void failureThresholdAndSpare(GameTestHelper h){
        var m=reactor(h);
        var inv=m.inventory();
        var inlet=m.itemPort("input");
        for(int i=0;i<30 && !m.recipeLock().endsWith(":reactor_kreep");i++)m.cycleRecipeLock();
        h.assertTrue(m.recipeLock().endsWith(":reactor_kreep"),"select leach");
        h.assertTrue(inlet.insertItem(0,fresh(),false).isEmpty(),"install filter with lock");
        var dust=new ItemStack(IAContent.KREEP_DUST.get());
        dust.set(RARE_EARTHS,ORE);
        h.assertTrue(!inlet.insertItem(2,dust,false).isEmpty(),"dust cannot fill the spare slot");
        var dirty=fresh();
        dirty.set(RARE_EARTHS,ORE);
        inv.setStackInSlot(3,dirty);
        h.assertTrue(!inlet.insertItem(2,dirty.copy(),false).isEmpty(),"never overwrite a loaded spare");
        h.assertTrue(inlet.insertItem(2,fresh(),true).isEmpty() && inv.getStackInSlot(2).isEmpty(),"simulate spare");
        h.assertTrue(inlet.insertItem(2,fresh(),false).isEmpty() && FilterItem.clean(inv.getStackInSlot(2)),"stage spare");
        var plan=FilterBatch.plan(inv,ORE,true);
        h.assertTrue(!inv.getStackInSlot(3).has(FILTER_RESIDUE),"simulation has no side effects");
        plan.settle(inv,1);
        h.assertTrue(inv.getStackInSlot(2).isEmpty() && inv.getStackInSlot(3).is(IAContent.FILTER.get())
                && inv.getStackInSlot(3).get(FILTER_RESIDUE)==920000 && ORE.equals(inv.getStackInSlot(3).get(RARE_EARTHS)),"instant replacement");
        h.assertTrue(inv.getStackInSlot(6).is(IAContent.BROKEN_FILTER.get()) && !inv.getStackInSlot(6).has(RARE_EARTHS)
                && !inv.getStackInSlot(6).has(FILTER_RESIDUE),"spent cartridge is empty");
        FilterBatch.plan(inv,ORE,true).settle(inv,2);
        h.assertTrue(inv.getStackInSlot(3).is(IAContent.FILTER.get()) && inv.getStackInSlot(4).is(IAContent.LEACH_RESIDUE.get()),"roll 2 survives leaching");
        inlet.insertItem(2,fresh(),false);
        FilterBatch.plan(inv,ORE,false).settle(inv,1);
        h.assertTrue(inv.getStackInSlot(3).is(IAContent.FILTER.get()),"roll 1 survives precipitation");
        FilterBatch.plan(inv,ORE,false).settle(inv,0);
        tick(m,3);
        h.assertTrue(m.status().equals("filter_blocked") && FilterItem.clean(inv.getStackInSlot(2))
                && inv.getStackInSlot(3).is(IAContent.BROKEN_FILTER.get()),"cannot lose spare to blocked outlet");
        m.itemPort("output").extractItem(2,1,false);
        tick(m,1);
        h.assertTrue(inv.getStackInSlot(3).is(IAContent.FILTER.get()) && inv.getStackInSlot(3).get(FILTER_RESIDUE)==840000
                && inv.getStackInSlot(3).get(RARE_EARTHS).totalPpm()==40000,"clearing outlet resumes and preserves solids");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void mixedTraceBalance(GameTestHelper h){
        var inv=reactor(h).inventory();
        inv.setStackInSlot(3,fresh());
        var balance=new EnumMap<RareEarth,Integer>(RareEarth.class);
        for(int i=0;i<300;i++){
            var mix=RareEarthComposition.roll(i);
            mix.ppm().forEach((e,n)->balance.merge(e,n,Integer::sum));
            FilterBatch.plan(inv,mix,false).settle(inv,999);
            for(int slot=4;slot<=5;slot++){
                var cake=inv.extractItem(slot,64,false);
                if(cake.isEmpty())continue;
                var assay=cake.get(RARE_EARTHS);
                h.assertTrue(assay.totalPpm()==FilterItem.CAKE,"standard mass");
                assay.ppm().forEach((e,n)->balance.merge(e,-n*cake.getCount(),Integer::sum));
            }
            var left=inv.getStackInSlot(3).get(RARE_EARTHS);
            h.assertTrue(left==null || left.totalPpm()<FilterItem.CAKE,"no complete cake left");
            for(var e:values())h.assertTrue(balance.getOrDefault(e,0).intValue()==(left==null?0:left.ppm().getOrDefault(e,0)),"trace conservation "+e);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void diluteLotsAcrossReload(GameTestHelper h){
        var m=reactor(h);
        var inlet=m.itemPort("input");
        inlet.insertItem(3,fresh(),false);
        inlet.insertItem(2,fresh(),false);
        var liquid=Separation.liquor(ORE);
        liquid.setAmount(2000);
        h.assertTrue(m.fluidPort("input").fill(liquid,EXECUTE)==2000
                && m.fluidPort("input").fill(new FluidStack(IAFluids.get("ammonia"),200),EXECUTE)==200,"two lots");
        tick(m,80);
        h.assertTrue(ORE.equals(m.inventory().getStackInSlot(3).get(RARE_EARTHS))
                && m.inventory().getStackInSlot(4).isEmpty(),"80 g cannot produce a full cake");
        tick(m,40);
        var restored=reactor(h);
        var lookup=h.getLevel().registryAccess();
        restored.loadWithComponents(m.saveWithFullMetadata(lookup),lookup);
        tick(restored,40);
        var inv=restored.inventory();
        var product=inv.getStackInSlot(4);
        h.assertTrue(product.is(IAContent.PRECIPITATE.get()) && product.getCount()==1
                && product.get(RARE_EARTHS).ppm().equals(Map.of(ND,68750,PR,31250))
                && inv.getStackInSlot(3).get(RARE_EARTHS).ppm().equals(Map.of(ND,41250,PR,18750))
                && restored.inputTank(0).isEmpty() && restored.inputTank(1).isEmpty(),"one cake plus exactly 60 g after reload");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void blockedLastTickAndLeach(GameTestHelper h){
        var m=reactor(h);
        var inv=m.inventory();
        var dust=new ItemStack(IAContent.KREEP_DUST.get());
        dust.set(RARE_EARTHS,ORE);
        m.itemPort("input").insertItem(0,dust,false);
        m.fluidPort("input").fill(new FluidStack(Fluids.WATER,750),EXECUTE);
        m.fluidPort("input").fill(new FluidStack(IAFluids.get("immersivetechnology:sulfuric_acid"),250),EXECUTE);
        tick(m,125);
        h.assertTrue(m.progress()==0 && m.outputTank(0).isEmpty(),"filter required");
        var cartridge=fresh();
        cartridge.set(FILTER_RESIDUE,80000);
        inv.setStackInSlot(3,cartridge);
        tick(m,119);
        for(int slot=4;slot<=5;slot++)inv.setStackInSlot(slot,new ItemStack(Items.STONE,64));
        tick(m,8);
        h.assertTrue(m.progress()==119 && inv.getStackInSlot(3).get(FILTER_RESIDUE)==80000
                && !inv.getStackInSlot(0).isEmpty() && m.outputTank(0).isEmpty(),"no partial settlement");
        inv.setStackInSlot(5,ItemStack.EMPTY);
        tick(m,1);
        h.assertTrue(inv.getStackInSlot(5).is(IAContent.LEACH_RESIDUE.get()) && !inv.getStackInSlot(3).has(FILTER_RESIDUE)
                && m.outputTank(0).getFluidAmount()==1000 && inv.getStackInSlot(0).isEmpty(),"settle exactly once");
        h.succeed();
    }
}
