package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.MetalPressRecipe;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.*;
import com.immersiveaeronautics.recipe.FactoryRecipe;
import com.immersiveaeronautics.fluid.TemperatureTier;
import net.minecraft.world.item.crafting.RecipeHolder;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import blusunrize.immersiveengineering.api.IEProperties;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TextileTests {
    static MachineBlockEntity form(GameTestHelper h, IndustrialMultiblock template,int x){
        return form(h,template,new BlockPos(x,1,4));
    }

    static MachineBlockEntity form(GameTestHelper h, IndustrialMultiblock template,BlockPos base){
        var level=h.getLevel();
        var origin=h.absolutePos(base);
        for(var info:template.getStructure(level)) level.setBlockAndUpdate(origin.offset(info.pos()),info.state());
        h.assertTrue(template.createStructure(level,origin.offset(template.getTriggerOffset()),Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)),"form "+template.getUniqueName());
        return (MachineBlockEntity)level.getBlockEntity(origin.offset(template.getMasterFromOriginOffset()));
    }

    private static void supply(GameTestHelper h,MachineBlockEntity loom,ItemStack stack){
        h.assertTrue(ItemHandlerHelper.insertItem(loom.itemPort("input"),stack,false).isEmpty(),"insert "+stack);
    }

    private static FluidStack melt(int amount){
        return new FluidStack(IAFluids.get("molten_polyethylene"),amount);
    }

    @GameTest(template="empty",timeoutTicks=510)
    public static void oneBucketAndOneAlloyIngotWeaveFourFabric(GameTestHelper h){
        var spinner=form(h,IAMultiblocks.SPINNER,2);
        var loom=form(h,IAMultiblocks.LOOM,new BlockPos(7,1,3));
        var mold=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:mold_wire")));
        var press=MetalPressRecipe.findRecipe(mold,new ItemStack(IAContent.INGOT_AEROSPACE_ALLOY.get()),h.getLevel());
        h.assertTrue(press!=null,"IE wire mold accepts the same alloy as the plate mold");
        var wire=press.value().output.get().copy();
        h.assertTrue(wire.is(IAContent.WIRE_AEROSPACE_ALLOY.get()) && wire.getCount()==2,"two wires per ingot");
        h.assertTrue(spinner.itemPort("input")==null && loom.fluidPort("input")==null,"no phantom inputs");
        var feed=spinner.fluidPort("input");
        h.assertTrue(feed.getTanks()==1 && feed.fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==0,"reject water");
        h.assertTrue(feed.fill(melt(1000),SIMULATE)==1000 && feed.fill(melt(1000),EXECUTE)==1000,"one bucket of molten PE");
        for(var m:new MachineBlockEntity[]{spinner,loom})for(int i=0;i<4;i++)m.energyPort().receiveEnergy(8192,false);
        supply(h,loom,new ItemStack(IAContent.GLASS_FIBER.get(),2));
        supply(h,loom,wire);
        h.assertTrue(!loom.needsRecipeChoice() && !spinner.needsRecipeChoice(),"ordinary feeds have no selector");
        h.runAfterDelay(460,()->{
            var fabric=loom.itemPort("output").extractItem(0,64,false);
            h.assertTrue(fabric.is(IAContent.AEROSPACE_FABRIC.get()) && fabric.getCount()==4,"adjacent ports feed two batches");
            h.assertTrue(!spinner.hasReactionFeed() && !loom.hasReactionFeed() && spinner.itemPort("output").getStackInSlot(0).isEmpty(),
                    "all raw materials consumed exactly once");
            h.assertTrue(spinner.energyPort().getEnergyStored()==32768-320*64 && loom.energyPort().getEnergyStored()==32768-240*96,
                    "charge only for productive ticks");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void loomKeepsInputsAcrossOutageAndReload(GameTestHelper h){
        var loom=form(h,IAMultiblocks.LOOM,2);
        var input=loom.itemPort("input");
        h.assertTrue(input.getSlots()==3 && !input.insertItem(0,new ItemStack(Items.DIRT),false).isEmpty(),"reject foreign material");
        supply(h,loom,new ItemStack(IAContent.POLYETHYLENE_YARN.get(),64));
        h.assertTrue(!ItemHandlerHelper.insertItem(input,new ItemStack(IAContent.POLYETHYLENE_YARN.get()),false).isEmpty(),"reserve wire and glass lanes");
        supply(h,loom,new ItemStack(IAContent.WIRE_AEROSPACE_ALLOY.get()));
        loom.energyPort().receiveEnergy(96,false);
        loom.tickServer();
        h.assertTrue(loom.activeRecipe()==null && input.getStackInSlot(0).getCount()==64,"no partial batch");
        supply(h,loom,new ItemStack(IAContent.GLASS_FIBER.get()));
        loom.inventory().setStackInSlot(4,new ItemStack(IAContent.AEROSPACE_FABRIC.get(),63));
        loom.tickServer();
        h.assertTrue(loom.blockedOutputs()==16 && input.getStackInSlot(0).getCount()==64,"two pieces need two free spaces");
        loom.itemPort("output").extractItem(0,63,false);
        loom.tickServer();
        loom.tickServer();
        h.assertTrue(loom.progress()==1 && loom.status().equals("outage") && input.getStackInSlot(0).getCount()==64,"power loss freezes work without consuming yarn");
        var access=h.getLevel().registryAccess();
        h.assertTrue(loom.driveTicks(.75f)==1,"loss of power also freezes the drive");
        loom.loadWithComponents(loom.saveWithFullMetadata(access),access);
        loom.invertRedstone();
        loom.tickServer();
        var user=h.makeMockPlayer(GameType.SURVIVAL);
        user.setPos(loom.getBlockPos().getCenter());
        var menu=new MachineMenu(1,user.getInventory(),loom);
        h.assertTrue(menu.stillValid(user) && !menu.clickMenuButton(user,3),"retired return action rejected even while paused");
        h.assertTrue(loom.progress()==1 && input.getStackInSlot(0).getCount()==64 && input.getStackInSlot(1).getCount()==1
                && input.getStackInSlot(2).getCount()==1 && loom.itemPort("output").getStackInSlot(0).isEmpty(),"inputs stay visible");
        loom.invertRedstone();
        for(int i=0;i<118;i++){
            loom.energyPort().receiveEnergy(96,false);
            loom.tickServer();
        }
        h.assertTrue(loom.progress()==119 && input.getStackInSlot(0).getCount()==64,"stock visible through penultimate tick");
        h.assertTrue(loom.driveTicks(0)==119,"drive resumes from saved phase");
        loom.energyPort().receiveEnergy(96,false);
        loom.tickServer();
        h.assertTrue(loom.driveTicks(0)==120,"settlement keeps the shaft angle");
        h.assertTrue(input.getStackInSlot(0).getCount()==62 && input.getStackInSlot(1).isEmpty()
                && input.getStackInSlot(2).isEmpty() && loom.itemPort("output").getStackInSlot(0).getCount()==2,"one atomic weave");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void textileMenusHaveOnlyUsableSlots(GameTestHelper h){
        var spinner=form(h,IAMultiblocks.SPINNER,2);
        var loom=form(h,IAMultiblocks.LOOM,new BlockPos(8,1,3));
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var bag=p.getInventory();
        var spinMenu=new MachineMenu(1,bag,spinner);
        var weaveMenu=new MachineMenu(2,bag,loom);
        h.assertTrue(spinMenu.slots.size()==37 && weaveMenu.slots.size()==40,"one or four machine slots plus backpack");
        bag.setItem(9,new ItemStack(IAContent.WIRE_AEROSPACE_ALLOY.get()));
        h.assertTrue(spinMenu.quickMoveStack(p,1).isEmpty() && !weaveMenu.quickMoveStack(p,4).isEmpty(),"shift wire into loom only");
        h.assertTrue(weaveMenu.getSlot(1).hasItem() && weaveMenu.quickMoveStack(p,1).isEmpty(),"running input locked");
        loom.invertRedstone();
        h.assertTrue(!weaveMenu.quickMoveStack(p,1).isEmpty(),"stopped input accessible");
        spinner.inventory().setStackInSlot(4,new ItemStack(IAContent.POLYETHYLENE_YARN.get()));
        h.assertTrue(spinMenu.quickMoveStack(p,0).is(IAContent.POLYETHYLENE_YARN.get()),"shift output into backpack");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void spinnerUsesOnlyVisibleFeed(GameTestHelper h){
        var spinner=form(h,IAMultiblocks.SPINNER,2);
        var feed=spinner.manualPort("input");
        feed.fill(melt(8000),EXECUTE);
        spinner.energyPort().receiveEnergy(8192,false);
        spinner.tickServer();
        h.assertTrue(feed.fill(melt(250),EXECUTE)==0 && spinner.inputTank(1).isEmpty(),"full inlet stays full during work");
        spinner.invertRedstone();
        h.assertTrue(feed.drain(8000,EXECUTE).getAmount()==8000,"all melt accessible while stopped");
        spinner.tickServer();
        h.assertTrue(spinner.activeRecipe()==null && !spinner.hasStoredFluids(),"no inaccessible fluid");
        h.succeed();
    }

    private static RecipeHolder<FactoryRecipe> fixture(String name){
        var path=java.nio.file.Path.of(System.getProperty("ia.textileFixtures"),name+".json");
        try {
            var json=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(path));
            return new RecipeHolder<>(ResourceLocation.parse("ia_test:"+name),
                    FactoryRecipe.CODEC.codec().parse(JsonOps.INSTANCE,json).getOrThrow());
        }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
    }

    @GameTest(template="empty")
    public static void textileLockReloadAndTagBatches(GameTestHelper h){
        var spin=form(h,IAMultiblocks.SPINNER,2);
        var loom=form(h,IAMultiblocks.LOOM,new BlockPos(8,1,3));
        var manager=h.getLevel().getRecipeManager();
        var old=List.copyOf(manager.getRecipes());
        var extra=new ArrayList<RecipeHolder<?>>(old);
        extra.add(fixture("spin"));
        extra.add(fixture("weave"));
        var user=h.makeMockPlayer(GameType.SURVIVAL);
        user.setPos(loom.getBlockPos().getCenter());
        var menu=new MachineMenu(1,user.getInventory(),loom);
        var port=spin.fluidPort("input");
        var cold=TemperatureTier.apply(new FluidStack(Fluids.WATER,250),TemperatureTier.COOL);
        try{
            manager.replaceRecipes(extra);
            h.assertTrue(spin.reactions().size()==3 && loom.reactions().size()==5,"both fixture recipes visible");
            h.assertTrue(spin.cycleRecipeLock() && spin.recipeLock().equals("ia_test:spin"),"lock by stable id");
            h.assertTrue(port.fill(melt(250),EXECUTE)==0 && port.fill(new FluidStack(Fluids.WATER,250),EXECUTE)==0,"lock rejects other recipe and wrong temperature");
            h.assertTrue(port.fill(cold,SIMULATE)==250 && port.fill(cold,EXECUTE)==250,"tagged fluid");
            spin.energyPort().receiveEnergy(120,false);
            for(int i=0;i<10;i++)spin.tickServer();
            var thread=spin.itemPort("output").extractItem(0,64,false);
            h.assertTrue(thread.is(Items.STRING) && thread.getCount()==2 && spin.energyPort().getEnergyStored()==0,"custom time, power and yield");
            for(int i=0;i<2;i++)h.assertTrue(menu.clickMenuButton(user,MachineMenu.RECIPE_LOCK),"server validated selector");
            h.assertTrue(loom.recipeLock().equals("ia_test:weave"),"locked weaving");
            var input=loom.itemPort("input");
            h.assertTrue(!ItemHandlerHelper.insertItem(input,new ItemStack(IAContent.GLASS_FIBER.get()),false).isEmpty(),"reject unrelated ingredients");
            supply(h,loom,thread);
            supply(h,loom,new ItemStack(Items.WHITE_WOOL));
            supply(h,loom,new ItemStack(Items.BLACK_WOOL));
            loom.energyPort().receiveEnergy(120,false);
            loom.tickServer();
            h.assertTrue(loom.progress()==1 && loom.hasReactionFeed() && !loom.cycleRecipeLock(),"work freezes selection with inputs visible");
            var access=h.getLevel().registryAccess();
            var legacy=loom.saveWithFullMetadata(access);
            legacy.putString("textileLock",legacy.getString("recipeLock"));
            legacy.remove("recipeLock");
            loom.loadWithComponents(legacy,access);
            manager.replaceRecipes(old);
            loom.tickServer();
            h.assertTrue(loom.status().equals("lostlock") && loom.progress()==0 && loom.hasReactionFeed() && loom.recipeLock().equals("ia_test:weave"),"missing locked recipe resets work only");
            manager.replaceRecipes(extra);
            loom.energyPort().receiveEnergy(12,false);
            for(int i=0;i<10;i++)loom.tickServer();
            var cloth=loom.itemPort("output").extractItem(0,64,false);
            h.assertTrue(cloth.getCount()==1 && BuiltInRegistries.ITEM.getKey(cloth.getItem()).toString().equals("immersiveengineering:hemp_fabric"),"resume exactly once");
            manager.replaceRecipes(old);
            loom.tickServer();
            h.assertTrue(loom.status().equals("lostlock") && loom.cycleRecipeLock() && loom.recipeLock().isEmpty(),"missing lock requires manual reset");
        }finally{manager.replaceRecipes(old);}
        h.succeed();
    }

    @GameTest(template="empty")
    public static void loomOverlappingTagAndExactIngredient(GameTestHelper h){
        var items=List.of(new FactoryRecipe.ItemSpec("#minecraft:wool",1),new FactoryRecipe.ItemSpec("minecraft:white_wool",1));
        var recipe=new FactoryRecipe("industrial_loom",List.of(),List.of(),items,
                List.of(new FactoryRecipe.ItemSpec("minecraft:string",1)),"","pe",10,12);
        var slots=new net.neoforged.neoforge.items.ItemStackHandler(3);
        slots.setStackInSlot(0,new ItemStack(Items.WHITE_WOOL));
        h.assertTrue(!LoomPlan.allocate(recipe,slots).complete(),"one stack cannot pay twice");
        slots.setStackInSlot(1,new ItemStack(Items.BLACK_WOOL));
        var plan=LoomPlan.allocate(recipe,slots);
        h.assertTrue(plan.complete() && plan.take()[0]==1 && plan.take()[1]==1,"broad tag yields to exact demand");
        var reversed=new net.neoforged.neoforge.items.ItemStackHandler(3);
        reversed.setStackInSlot(0,new ItemStack(Items.STRING,2));
        var weave=fixture("weave").value();
        h.assertTrue(LoomPlan.accepts(weave,reversed,1,new ItemStack(Items.RED_WOOL,2)),
                "shared ingredient in a different lane must not strand the second recipe");
        var renamed=new ItemStack(Items.BLACK_WOOL);
        renamed.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("reserved"));
        h.assertTrue(!items.getFirst().accepts(renamed),"tags cannot silently consume customized items");
        var unknown=new FactoryRecipe.ItemSpec("#ia_test:missing",1);
        h.assertTrue(unknown.options().isEmpty() && !unknown.accepts(new ItemStack(Items.WHITE_WOOL)),"empty tag never matches");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void loomSharedInputsRequireDecision(GameTestHelper h){
        var loom=form(h,IAMultiblocks.LOOM,2);
        var manager=h.getLevel().getRecipeManager();
        var old=List.copyOf(manager.getRecipes());
        var extra=new ArrayList<RecipeHolder<?>>(old);
        var full=fixture("weave");
        extra.add(full);
        extra.add(new RecipeHolder<>(ResourceLocation.parse("ia_test:short"),
            new FactoryRecipe("industrial_loom",List.of(),List.of(),List.of(full.value().items().getFirst()),
                List.of(new FactoryRecipe.ItemSpec("minecraft:string",1)),"","pe",10,12)));
        try{
            manager.replaceRecipes(extra);
            supply(h,loom,new ItemStack(Items.WHITE_WOOL,2));
            loom.energyPort().receiveEnergy(120,false);
            loom.tickServer();
            h.assertTrue(loom.needsRecipeChoice() && loom.status().equals("ambiguous") && loom.energyPort().getEnergyStored()==120,"no premature subset consumption");
            supply(h,loom,new ItemStack(Items.STRING,2));
            loom.tickServer();
            h.assertTrue(loom.activeRecipe().equals(full.value()),"additional ingredient disambiguates");
            loom.invertRedstone();
            manager.replaceRecipes(old);
            loom.tickServer();
            h.assertTrue(loom.activeRecipe()==null && loom.inventory().getStackInSlot(0).getCount()==2
                    && loom.inventory().getStackInSlot(1).getCount()==2,"removed recipe cannot consume stock");
        }finally{manager.replaceRecipes(old);}
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=350)
    public static void textilePipeBeltAndHopper(GameTestHelper h){
        var level=h.getLevel();
        var spin=form(h,IAMultiblocks.SPINNER,2);
        var loom=form(h,IAMultiblocks.LOOM,new BlockPos(8,1,3));
        for(int i=0;i<spin.reactions().size() && !spin.recipeLock().equals("immersive_aeronautics:spinning/polyethylene_yarn");i++)
            h.assertTrue(spin.cycleRecipeLock(),"select molten PE");
        h.assertTrue(spin.recipeLock().equals("immersive_aeronautics:spinning/polyethylene_yarn")
                && loom.cycleRecipeLock(),"lock both lines");
        var pipePos=h.absolutePos(new BlockPos(1,1,4));
        var pipe=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        level.setBlockAndUpdate(pipePos,pipe.defaultBlockState());
        level.updateNeighborsAt(pipePos,pipe);
        level.invalidateCapabilities(pipePos);
        var belt=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:conveyor_basic"));
        level.setBlockAndUpdate(h.absolutePos(new BlockPos(7,2,4)),belt.defaultBlockState()
                .setValue(IEProperties.FACING_HORIZONTAL,Direction.EAST));
        var hopper=h.absolutePos(new BlockPos(13,2,4));
        level.setBlockAndUpdate(hopper,Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.ENABLED,false));
        supply(h,loom,new ItemStack(IAContent.WIRE_AEROSPACE_ALLOY.get()));
        supply(h,loom,new ItemStack(IAContent.GLASS_FIBER.get()));
        for(int i=0;i<2;i++){
            spin.energyPort().receiveEnergy(8192,false);
            loom.energyPort().receiveEnergy(8192,false);
        }
        int[] remaining={500};
        for(int t=3;t<23;t++)h.runAfterDelay(t,()->{
            if(remaining[0]==0)return;
            var port=level.getCapability(Capabilities.FluidHandler.BLOCK,pipePos,Direction.WEST);
            h.assertTrue(port!=null,"pipe exposes west inlet");
            remaining[0]-=port.fill(melt(remaining[0]),EXECUTE);
        });
        h.runAfterDelay(24,()->h.assertTrue(remaining[0]==0,"IE pipe remaining "+remaining[0]));
        h.runAfterDelay(335,()->{
            var target=(HopperBlockEntity)level.getBlockEntity(hopper);
            var stack=target.getItem(0);
            h.assertTrue(stack.is(IAContent.AEROSPACE_FABRIC.get()) && stack.getCount()==2
                    && !spin.hasReactionFeed() && !loom.hasReactionFeed(),"pipe → spinner → belt → loom → hopper: "+stack+" "+spin.status()+"/"+loom.status());
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void textileRecipeValidation(GameTestHelper h){
        var valid=fixture("weave").value();
        var codec=FactoryRecipe.CODEC.codec();
        var json=codec.encodeStart(JsonOps.INSTANCE,valid).getOrThrow().getAsJsonObject();
        var item=json.getAsJsonArray("items").get(0).getAsJsonObject();
        h.assertTrue(item.has("tag") && !item.has("item") && codec.parse(JsonOps.INSTANCE,json).getOrThrow().equals(valid),
                "round trip tagged item");
        item.addProperty("count",0);
        h.assertTrue(codec.parse(JsonOps.INSTANCE,json).error().isPresent(),"no zero-count recipe");
        item.addProperty("count",1);
        item.addProperty("item","minecraft:string");
        h.assertTrue(codec.parse(JsonOps.INSTANCE,json).error().isPresent(),"no ingredient with both tag and item");
        var invalid=new FactoryRecipe("industrial_loom",List.of(),List.of(),
                List.of(new FactoryRecipe.ItemSpec("#ia_test:missing",1)),valid.itemResults(),"","pe",10,12);
        h.assertTrue(!invalid.textileAvailable(),"unavailable material hides recipe");
        try{
            new FactoryRecipe("industrial_loom",List.of(),List.of(),
                    java.util.Collections.nCopies(4,valid.items().getFirst()),valid.itemResults(),"","pe",10,12);
            h.fail("fourth input should be rejected");
        }catch(IllegalArgumentException expected){/* three physical slots */}
        h.succeed();
    }

    @GameTest(template="empty")
    public static void textileWireFormatAndRemoval(GameTestHelper h){
        var access=h.getLevel().registryAccess();
        var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),access);
        try{
            var codec=IARecipes.SERIALIZER.get().streamCodec();
            for(var name:List.of("weave","spin")){
                var r=fixture(name).value();
                codec.encode(buf,r);
                h.assertTrue(codec.decode(buf).equals(r) && !buf.isReadable(),"network round trip "+name);
            }
        }finally{buf.release();}
        var loom=form(h,IAMultiblocks.LOOM,2);
        loom.cycleRecipeLock();
        supply(h,loom,new ItemStack(IAContent.POLYETHYLENE_YARN.get(),3));
        supply(h,loom,new ItemStack(IAContent.GLASS_FIBER.get()));
        supply(h,loom,new ItemStack(IAContent.WIRE_AEROSPACE_ALLOY.get()));
        loom.energyPort().receiveEnergy(96,false);
        loom.tickServer();
        h.assertTrue(loom.progress()==1,"live working batch");
        var saved=loom.saveWithFullMetadata(access);
        loom.loadWithComponents(saved,access);
        var drops=loom.takeItemsForRemoval();
        h.assertTrue(drops.stream().mapToInt(ItemStack::getCount).sum()==5 &&
                drops.stream().noneMatch(stack->stack.is(IAContent.AEROSPACE_FABRIC.get())) &&
                loom.takeItemsForRemoval().isEmpty(),"saved inventory returned once");
        h.succeed();
    }
}
