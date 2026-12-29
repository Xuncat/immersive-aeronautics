package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.AlloyRecipe;
import blusunrize.immersiveengineering.api.crafting.CrusherRecipe;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryReactionTests {
    @GameTest(template="empty") public static void allReactionsHaveValidInputsAndComplete(GameTestHelper h){
        var recipes=h.getLevel().getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get()).stream()
                .filter(hdr->hdr.value().machine().equals("reactor")).toList();
        h.assertTrue(recipes.size()==24,"twenty production and four precursor recipes must load");
        var assay=new com.immersiveaeronautics.excavator.RareEarthComposition(java.util.Map.of(com.immersiveaeronautics.excavator.RareEarth.ND,100000));
        var component=com.immersiveaeronautics.registry.IADataComponents.RARE_EARTHS;
        for(var holder:recipes){var recipe=holder.value();var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.REACTOR).defaultBlockState());m.setLevel(h.getLevel());m.setFormed(true,true);
            for(int i=0;i<32;i++)m.energyPort().receiveEnergy(8192,false);
            for(int i=0;i<recipe.inputs().size();i++){var stack=recipe.inputs().get(i).stack();h.assertTrue(!stack.isEmpty(),"unknown recipe input in "+holder.id());m.inputTank(i).fill(stack,EXECUTE);}
            int itemSlot=0;for(var item:recipe.items())m.inventory().setStackInSlot(itemSlot++,item.stack());
            if(holder.id().getPath().equals("reactor_kreep")) m.inventory().getStackInSlot(0).set(component,assay);
            if(holder.id().getPath().equals("reactor_precipitation"))
                m.inputTank(0).setFluid(com.immersiveaeronautics.excavator.Separation.liquor(assay));
            if(!recipe.catalyst().isEmpty()){
                h.assertTrue(!recipe.catalystOptions().isEmpty(),"empty catalyst "+recipe.catalyst());
                m.inventory().setStackInSlot(3,recipe.catalystOptions().getFirst());
            }
            h.assertTrue(m.matchedReaction()==recipe,"automatically match "+holder.id());
            for(int tick=0;tick<recipe.time();tick++)m.tickServer();
            h.assertTrue(m.status().equals("done"),"complete "+holder.id()+" status "+m.status());
            if(recipe.usesFilter() && !recipe.results().isEmpty()){
                h.assertTrue(m.inventory().getStackInSlot(4).isEmpty()
                        && m.inventory().getStackInSlot(3).getOrDefault(IADataComponents.FILTER_RESIDUE,0)==900000,"first leach stores gangue");
            }else for(int i=0;i<recipe.itemResults().size();i++){
                var expected=recipe.itemResults().get(i).stack();
                if(holder.id().getPath().equals("reactor_precipitation"))expected.set(component,assay);
                h.assertTrue(ItemStack.matches(m.inventory().getStackInSlot(i+4),expected),
                        "wrong solid product for "+holder.id());
            }
            if(recipe.usesFilter())
                h.assertTrue(recipe.acceptsCatalyst(m.inventory().getStackInSlot(3)) ||
                        m.inventory().getStackInSlot(3).is(IAContent.BROKEN_FILTER.get()),"completed batch retains filter");
            else if(!recipe.catalyst().isEmpty())
                h.assertTrue(recipe.acceptsCatalyst(m.inventory().getStackInSlot(3)),"catalyst retained for "+holder.id());
            for(int i=0;i<recipe.results().size();i++)h.assertTrue(m.outputTank(i).getFluidAmount()==recipe.results().get(i).amount(),"wrong product for "+holder.id()+" output "+i+" status "+m.status());
        }h.succeed();
    }
    private static ItemStack material(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }

    private static ItemStack crush(GameTestHelper h,ItemStack ingot) {
        var crusher=CrusherRecipe.findRecipe(h.getLevel(),ingot);
        h.assertTrue(crusher!=null,"missing crusher recipe for "+ingot);
        return crusher.value().output.get().copyWithCount(1);
    }

    @GameTest(template="empty")
    public static void catalystsAreObtainableBeforeTheFirstCatalysedBatch(GameTestHelper h) {
        checkCatalyst(h,"iron","minecraft:iron_ingot","reactor_ammonia");
        checkCatalyst(h,"copper","minecraft:copper_ingot","reactor_methanol");
        checkCatalyst(h,"nickel","immersiveengineering:ingot_nickel","reactor_udmh");
        checkCatalyst(h,"chromium","immersivetechnology:ingot_chromium","reactor_nitric_oxide");
        h.succeed();
    }

    private static void checkCatalyst(GameTestHelper h,String metal,String ingotId,String consumer) {
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.REACTOR).defaultBlockState());
        m.setLevel(h.getLevel());
        m.setFormed(true,false);
        for(int i=0;i<2;i++)m.energyPort().receiveEnergy(8192,false);
        var ingot=material(ingotId);
        var dust=crush(h,ingot);
        var binder=metal.equals("nickel")?crush(h,material("immersiveengineering:ingot_aluminum")):new ItemStack(Items.CLAY_BALL);
        var input=m.itemPort("input");
        h.assertTrue(input.insertItem(0,binder,false).isEmpty() && input.insertItem(1,dust.copy(),false).isEmpty(),
                "ordinary feed accepts ingredients for "+metal);
        m.inputTank(0).setFluid(new FluidStack(Fluids.WATER,250));
        var batch=m.matchedReaction();
        h.assertTrue(batch!=null && batch.catalyst().isEmpty() && batch.lining().equals("pe"),"no catalyst or PTFE needed for "+metal);
        for(int tick=1;tick<batch.time();tick++)m.tickServer();
        h.assertTrue(m.inputTank(0).getFluidAmount()==250 && !input.getStackInSlot(0).isEmpty()
                && !input.getStackInSlot(1).isEmpty() && m.outputTank(0).isEmpty(),"no early debit for "+metal);
        m.tickServer();
        var precursor=m.itemPort("output").extractItem(0,64,false);
        h.assertTrue(ItemStack.matches(precursor,material("immersive_aeronautics:"+metal+"_catalyst_precursor"))
                && m.inputTank(0).isEmpty() && input.getStackInSlot(0).isEmpty() && input.getStackInSlot(1).isEmpty(),
                "precursor output and material balance for "+metal);
        var kiln=AlloyRecipe.findRecipe(h.getLevel(),precursor,new ItemStack(Items.BRICK),null);
        h.assertTrue(kiln!=null,"missing alloy kiln recipe for "+metal);
        var catalyst=kiln.getResultItem(h.getLevel().registryAccess());
        h.assertTrue(ItemStack.matches(catalyst,material("immersive_aeronautics:"+metal+"_catalyst")),"kiln result for "+metal);
        var reaction=h.getLevel().getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get()).stream()
                .filter(r->r.id().getPath().equals(consumer)).findFirst().orElseThrow().value();
        h.assertTrue(reaction.acceptsCatalyst(catalyst) && !reaction.acceptsCatalyst(ingot)
                && !reaction.acceptsCatalyst(dust) && !reaction.acceptsCatalyst(precursor),"only activated catalyst for "+consumer);
        m.setFormed(true,true);
        h.assertTrue(input.insertItem(0,catalyst.copy(),false).isEmpty() && ItemStack.matches(input.getStackInSlot(3),catalyst),
                "automated catalyst routing for "+consumer);
    }

    @GameTest(template="empty") public static void peLiningRejectsOxidationRecipe(GameTestHelper h){
        var recipe=h.getLevel().getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get()).stream().filter(r->r.id().getPath().equals("reactor_nitric_oxide")).findFirst().orElseThrow().value();
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.REACTOR).defaultBlockState());m.setLevel(h.getLevel());m.setFormed(true,false);for(int i=0;i<32;i++)m.energyPort().receiveEnergy(8192,false);
        for(int i=0;i<recipe.inputs().size();i++)m.inputTank(i).fill(recipe.inputs().get(i).stack(),EXECUTE);m.inventory().setStackInSlot(3,recipe.catalystOptions().getFirst());for(int i=0;i<recipe.time();i++)m.tickServer();
        h.assertTrue(m.outputTank(0).isEmpty()&&m.inputTank(0).getFluidAmount()==400,"PE must not process corrosive oxidation batch");h.succeed();
    }
    @GameTest(template="empty")
    public static void sharedFeedWaitsForTheRestOfTheMixture(GameTestHelper h) {
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.REACTOR).defaultBlockState());
        m.setLevel(h.getLevel());
        m.setFormed(true,true);
        m.inputTank(0).setFluid(new net.neoforged.neoforge.fluids.FluidStack(IAFluids.get("nitrogen_dioxide"),200));
        h.assertTrue(m.matchedReaction()!=null,"single feed matches");
        m.inputTank(1).setFluid(new net.neoforged.neoforge.fluids.FluidStack(IAFluids.get("dimethylamine"),100));
        h.assertTrue(m.matchedReaction()==null,"partial mix does not trigger a single-feed reaction");
        m.inputTank(2).setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,100));
        h.assertTrue(m.matchedReaction()!=null && m.matchedReaction().inputs().size()==3,"complete mix takes priority");
        var registry=h.getLevel().registryAccess();
        var old=m.saveWithFullMetadata(registry);
        old.remove("inverted");
        old.putBoolean("running",false);
        old.putString("lockedRecipe","immersive_aeronautics:reactor_dinitrogen_tetroxide");
        m.loadWithComponents(old,registry);
        m.tickServer();
        h.assertTrue(!m.isRunning() && m.inverted() && m.matchedReaction().inputs().size()==3,"old stop migrated, recipe lock ignored");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void legacyCatalystAndUpdatedTagsRoundTrip(GameTestHelper h){
        var recipe=h.getLevel().getRecipeManager().getAllRecipesFor(IARecipes.TYPE.get()).stream()
                .filter(r->r.id().getPath().equals("reactor_ammonia")).findFirst().orElseThrow().value();
        var ops=net.minecraft.nbt.NbtOps.INSTANCE;
        var codec=com.immersiveaeronautics.recipe.FactoryRecipe.CODEC.codec();
        var data=(net.minecraft.nbt.CompoundTag)codec.encodeStart(ops,recipe).getOrThrow();
        var iron=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
        h.assertTrue(data.getCompound("catalyst").getString("tag").equals("immersive_aeronautics:ammonia_catalysts")
                && codec.parse(ops,data).getOrThrow().acceptsCatalyst(new ItemStack(IAContent.IRON_CATALYST.get()))
                && !recipe.acceptsCatalyst(iron),"catalyst tag round trip");
        data.getCompound("catalyst").putString("tag","c:ingots/iron");
        h.assertTrue(codec.parse(ops,data).getOrThrow().acceptsCatalyst(iron),"previously reserved batch with iron tag");
        data.putString("catalyst","minecraft:iron_ingot");
        var legacy=codec.parse(ops,data).getOrThrow();
        h.assertTrue(legacy.acceptsCatalyst(iron)
                && !legacy.acceptsCatalyst(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COPPER_INGOT)),"legacy item ID");
        data.putString("catalyst","#immersive_aeronautics:no_such_tag");
        var unavailable=codec.parse(ops,data).getOrThrow();
        h.assertTrue(unavailable.catalystOptions().isEmpty() && !unavailable.acceptsCatalyst(iron),"missing tag fails closed");
        h.succeed();
    }
}
