package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.BlueprintCraftingRecipe;
import blusunrize.immersiveengineering.api.crafting.MetalPressRecipe;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockState;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.AssemblerLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.MetalPressLogic;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorkshopTests {
    private static Item ie(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("immersiveengineering:"+id)).orElseThrow();
    }

    private static IMultiblockState build(GameTestHelper h,String name,BlockPos origin) {
        var level=h.getLevel();
        var template=(TemplateMultiblock)MultiblockHandler.getMultiblocks().stream()
                .filter(m->m.getUniqueName().getNamespace().equals("immersiveengineering")
                        && (m.getUniqueName().getPath().equals(name) || m.getUniqueName().getPath().endsWith("/"+name)))
                .findFirst().orElseThrow();
        for(var part:template.getStructure(level)) {
            var pos=origin.offset(part.pos());
            level.setBlockAndUpdate(pos,part.state());
            if(part.nbt()!=null && level.getBlockEntity(pos)!=null)
                level.getBlockEntity(pos).loadWithComponents(part.nbt(),level.registryAccess());
        }
        h.assertTrue(template.createStructure(level,origin.offset(template.getTriggerOffset()),Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)),"form IE "+name);
        var master=(IMultiblockBE<?>)level.getBlockEntity(origin.offset(template.getMasterFromOriginOffset()));
        var power=level.getCapability(Capabilities.EnergyStorage.BLOCK,
                origin.offset(1,2,name.equals("assembler")?1:0),Direction.UP);
        h.assertTrue(power!=null && power.receiveEnergy(32000,false)>0,"power IE "+name);
        return master.getHelper().getState();
    }

    private static int count(IItemHandler inventory,Item item) {
        int n=0;
        for(int i=0;i<inventory.getSlots();i++) {
            var stack=inventory.getStackInSlot(i);
            if(stack.is(item))n+=stack.getCount();
        }
        return n;
    }

    @GameTest(template="empty",timeoutTicks=470)
    public static void hempBeltToAssemblerSail(GameTestHelper h) {
        var level=h.getLevel();
        var loom=TextileTests.form(h,IAMultiblocks.LOOM,2);
        var origin=h.absolutePos(new BlockPos(7,1,2));
        var assembler=(AssemblerLogic.State)build(h,"assembler",origin);
        var pattern=assembler.patterns[0];
        for(int slot:new int[]{1,2,3,4,5,7})pattern.inv.set(slot,new ItemStack(ie("hemp_fabric")));
        pattern.recalculateOutput(level);
        h.assertTrue(pattern.inv.get(9).is(ie("windmill_sail")),"IE retains its native sail pattern");
        // Feed the south port via a right-angle hopper run. No manual transfer after startup.
        level.setBlockAndUpdate(origin.offset(0,1,3),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.EAST));
        level.setBlockAndUpdate(origin.offset(1,1,3),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.NORTH));
        for(int i=0;i<3;i++)loom.energyPort().receiveEnergy(8192,false);
        h.assertTrue(ItemHandlerHelper.insertItem(loom.itemPort("input"),new ItemStack(ie("hemp_fiber"),36),false).isEmpty(),"36 hemp");
        h.runAfterDelay(440,()->{
            h.assertTrue(count(assembler.inventory,ie("windmill_sail"))==1 && count(assembler.inventory,ie("hemp_fabric"))==0,
                    "six woven rolls enter real assembler: "+assembler.inventory.getSlots()+" slots, fabric "+
                            count(assembler.inventory,ie("hemp_fabric"))+", loom "+loom.status());
            h.assertTrue(loom.energyPort().getEnergyStored()==24576-6*60*48 && !loom.hasReactionFeed(),"six exact batches");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void toughFabricWorksInExistingPatterns(GameTestHelper h) {
        var hemp=ie("hemp_fiber");
        var cloth=ie("hemp_fabric");
        AviationMaterialTests.craft(h,cloth,1,3,hemp,hemp,hemp,hemp,Items.STICK,hemp,hemp,hemp,hemp);
        var rod=ie("stick_aluminum");
        AviationMaterialTests.craft(h,ie("glider"),1,3,null,cloth,null,rod,Items.LEATHER_CHESTPLATE,rod,cloth,rod,cloth);
        for(String name:List.of("wirecoil_copper","wirecoil_electrum")) {
            var wire=ie(name);
            AviationMaterialTests.craft(h,ie(name+"_ins"),4,3,cloth,wire,cloth,wire,cloth,wire,cloth,wire,cloth);
        }
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=100)
    public static void hammerRemainderAndAssembler(GameTestHelper h) {
        var level=h.getLevel();
        var ingot=IAContent.INGOT_AEROSPACE_ALLOY.get();
        var hammer=ie("hammer");
        var grid=CraftingInput.of(2,1,List.of(new ItemStack(hammer),new ItemStack(ingot)));
        var recipes=level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,grid,level);
        h.assertTrue(recipes.size()==1,"one hammer recipe");
        var craft=recipes.getFirst().value();
        var plate=craft.assemble(grid,level.registryAccess());
        h.assertTrue(plate.is(IAContent.PLATE_AEROSPACE_ALLOY.get()) && plate.getCount()==1,"one plate");
        var left=craft.getRemainingItems(grid);
        h.assertTrue(left.get(0).is(hammer) && left.get(0).getDamageValue()==1 && left.get(1).isEmpty(),"one tool use");
        // IE 12.4.2 retains a hammer at max damage and consumes it on the next use.
        // Compare the actual steel pattern at both boundaries, including the remainder.
        var worn=new ItemStack(hammer);
        int limit=worn.getMaxDamage();
        for(int damage=limit-1;damage<=limit;damage++) {
            worn.setDamageValue(damage);
            var steelGrid=CraftingInput.of(2,1,List.of(worn.copy(),new ItemStack(ie("ingot_steel"))));
            var alloyGrid=CraftingInput.of(2,1,List.of(worn.copy(),new ItemStack(ingot)));
            var steel=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,steelGrid,level).orElseThrow().value();
            var reference=steel.getRemainingItems(steelGrid).get(0);
            var actual=craft.getRemainingItems(alloyGrid).get(0);
            h.assertTrue(steel.assemble(steelGrid,level.registryAccess()).is(ie("plate_steel"))
                    && craft.matches(alloyGrid,level) && ItemStack.matches(actual,reference)
                    && (damage==limit?actual.isEmpty():actual.is(hammer) && actual.getDamageValue()==limit),
                    "same tool wear as IE steel at "+damage);
        }
        var origin=h.absolutePos(new BlockPos(4,1,4));
        var assembler=(AssemblerLogic.State)build(h,"assembler",origin);
        var pattern=assembler.patterns[0];
        pattern.inv.set(0,new ItemStack(hammer));
        pattern.inv.set(1,new ItemStack(ingot));
        pattern.recalculateOutput(level);
        var feed=level.getCapability(Capabilities.ItemHandler.BLOCK,origin.offset(1,1,2),Direction.SOUTH);
        h.assertTrue(feed!=null && ItemHandlerHelper.insertItem(feed,new ItemStack(ingot),false).isEmpty()
                && ItemHandlerHelper.insertItem(feed,new ItemStack(hammer),false).isEmpty(),"assembler accepts ingot and hammer");
        h.runAfterDelay(60,()->{
            h.assertTrue(count(assembler.inventory,plate.getItem())==1 && count(assembler.inventory,ingot)==0
                    && count(assembler.inventory,hammer)==1,"assembler returned hammer once");
            for(int i=0;i<assembler.inventory.getSlots();i++){
                var stack=assembler.inventory.getStackInSlot(i);
                if(stack.is(hammer))h.assertTrue(stack.getDamageValue()==1,"assembler tool damage "+stack);
            }
            h.succeed();
        });
    }

    @GameTest(template="empty",timeoutTicks=220)
    public static void blueprintAndBothPressSeals(GameTestHelper h) {
        var level=h.getLevel();
        var mold=IAContent.SEAL_MOLD.get();
        var blueprint=BlueprintCraftingRecipe.findRecipes(level,"molds").stream()
                .filter(b->b.value().output.get().is(mold)).findFirst().orElseThrow().value();
        var parts=NonNullList.of(ItemStack.EMPTY,new ItemStack(ie("plate_steel"),3),new ItemStack(ie("wirecutter")));
        h.assertTrue(blueprint.getMaxCrafted(parts)==1,"one seal die on IE mold blueprint");
        blueprint.consumeInputs(parts,1);
        h.assertTrue(parts.get(0).isEmpty() && parts.get(1).is(ie("wirecutter")) && parts.get(1).getDamageValue()==1,"cutters returned with wear");
        var origin=h.absolutePos(new BlockPos(4,1,4));
        var press=(MetalPressLogic.State)build(h,"metal_press",origin);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND,blueprint.output.get().copy());
        var pos=origin.offset(1,1,0);
        var hit=new BlockHitResult(pos.getCenter(),Direction.SOUTH,pos,false);
        level.getBlockState(pos).useItemOn(player.getMainHandItem(),level,player,InteractionHand.MAIN_HAND,hit);
        h.assertTrue(press.mold.is(mold) && player.getMainHandItem().isEmpty(),"mold installed");
        var out=origin.offset(3,1,0);
        level.setBlockAndUpdate(out,Blocks.BARREL.defaultBlockState());
        var input=level.getCapability(Capabilities.ItemHandler.BLOCK,origin.above(),Direction.WEST);
        h.assertTrue(input!=null,"press feed");
        var pe=new ItemStack(IAContent.PLATE_PLASTIC.get());
        var ptfe=new ItemStack(IAContent.PLATE_PTFE.get());
        h.assertTrue(MetalPressRecipe.findRecipe(new ItemStack(ie("mold_plate")),pe,level)==null,"plate mold cannot cut rings");
        h.assertTrue(ItemHandlerHelper.insertItem(input,pe,false).isEmpty(),"press accepted PE");
        h.runAfterDelay(80,()->h.assertTrue(ItemHandlerHelper.insertItem(input,ptfe,false).isEmpty(),"press accepted PTFE"));
        h.runAfterDelay(170,()->{
            var result=level.getCapability(Capabilities.ItemHandler.BLOCK,out,Direction.WEST);
            h.assertTrue(count(result,IAContent.GASKET.get())==3 && count(result,IAContent.CHEMICAL_RESISTANT_SEAL.get())==3,
                    "one die produced both sets of three");
            player.setShiftKeyDown(true);
            level.getBlockState(pos).useItemOn(ItemStack.EMPTY,level,player,InteractionHand.MAIN_HAND,hit);
            h.assertTrue(press.mold.isEmpty() && player.getMainHandItem().is(mold) && player.getMainHandItem().getCount()==1,"single mold returned");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void steelWireToMeshAndLadder(GameTestHelper h) {
        var level=h.getLevel();
        var loom=TextileTests.form(h,IAMultiblocks.LOOM,2);
        var press=MetalPressRecipe.findRecipe(new ItemStack(ie("mold_wire")),new ItemStack(ie("ingot_steel")),level);
        var wires=press.value().output.get().copy();
        h.assertTrue(wires.is(ie("wire_steel")) && wires.getCount()==2,"steel drawn by IE");
        loom.energyPort().receiveEnergy(5120,false);
        h.assertTrue(ItemHandlerHelper.insertItem(loom.itemPort("input"),wires,false).isEmpty(),"wire accepted");
        for(int i=0;i<80;i++)loom.tickServer();
        var mesh=loom.itemPort("output").extractItem(0,64,false);
        h.assertTrue(mesh.is(IAContent.STEEL_MESH.get()) && mesh.getCount()==1 && loom.energyPort().getEnergyStored()==0,"one mesh");
        var grid=CraftingInput.of(1,2,List.of(mesh,new ItemStack(ie("metal_ladder_none"))));
        var recipes=level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,grid,level);
        h.assertTrue(recipes.size()==1,"one mesh ladder recipe");
        var result=recipes.getFirst().value().assemble(grid,level.registryAccess());
        h.assertTrue(result.is(ie("metal_ladder_steel")) && result.getCount()==3,"three IE guarded ladders");
        h.succeed();
    }
}
