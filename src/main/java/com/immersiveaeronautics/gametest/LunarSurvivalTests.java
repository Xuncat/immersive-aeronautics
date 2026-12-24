package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.SqueezerRecipe;
import blusunrize.immersiveengineering.api.tool.assembler.AssemblerHandler;
import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.BucketInteraction;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.item.SpaceGearItem;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LunarSurvivalTests {
    @GameTest(template="empty")
    public static void lunarFallsFollowGravity(GameTestHelper h) {
        // GameTestServer has only the test dimension. Use the same transient marker as lunar walking.
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var key=com.immersiveaeronautics.flight.LunarRoutes.MOON.location();
        var gravity=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
        gravity.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(key,
                IAConfig.GRAVITY.get()-1,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        var drop=net.neoforged.neoforge.common.CommonHooks.onLivingFall(p,24,.5f);
        h.assertTrue(drop!=null && Math.abs(drop[0]-24*IAConfig.GRAVITY.get())<.001 && drop[1]==.5f,
                "scale the effective fall distance once, preserve landing surface multiplier");
        gravity.removeModifier(key);
        var cabin=net.neoforged.neoforge.common.CommonHooks.onLivingFall(p,24,1);
        var earth=net.neoforged.neoforge.common.CommonHooks.onLivingFall(h.makeMockPlayer(GameType.SURVIVAL),24,1);
        h.assertTrue(cabin[0]==24 && earth[0]==24,"normal gravity uses vanilla falls");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void overworldRespectsSourceGameRule(GameTestHelper h) {
        var level = h.getLevel();
        h.assertTrue(Fluids.WATER.defaultFluidState().canConvertToSource(level, h.absolutePos(BlockPos.ZERO))
                == level.getGameRules().getBoolean(GameRules.RULE_WATER_SOURCE_CONVERSION), "overworld water rule");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void fillAndReloadOxygen(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var bottle = new ItemStack(IAContent.OXYGEN_TANK.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, bottle);
        var port = bottle.getCapability(Capabilities.FluidHandler.ITEM);
        var oxygen = new FluidStack(IAFluids.get("oxygen"), 1250);
        h.assertTrue(port != null && port.fill(oxygen,SIMULATE)==1000 && OxygenTankItem.amount(bottle)==0,
                "single bottle capacity, simulation leaves it empty");
        h.assertTrue(port.fill(new FluidStack(IAFluids.get("nitrogen"),500), EXECUTE)==0 &&
                port.fill(TemperatureTier.apply(oxygen, TemperatureTier.CRYOGENIC), EXECUTE)==0, "ambient oxygen only");
        var tank = new MachineBlockEntity(h.absolutePos(BlockPos.ZERO), IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
        tank.setLevel(level);
        var supply = tank.directFluidPort(null);
        supply.fill(oxygen.copyWithAmount(450), EXECUTE);
        BucketInteraction.interact(level, player, InteractionHand.MAIN_HAND, bottle, supply);
        h.assertTrue(OxygenTankItem.amount(bottle)==450 && supply.getFluidInTank(0).isEmpty(), "partial charge from storage");
        supply.fill(oxygen, EXECUTE);
        for (int i=0; i<2; i++) BucketInteraction.interact(level, player, InteractionHand.MAIN_HAND, bottle, supply);
        h.assertTrue(OxygenTankItem.amount(bottle)==1000 && supply.getFluidInTank(0).getAmount()==700, "no reverse transfer on second click");
        var saved = ItemStack.parse(level.registryAccess(), bottle.save(level.registryAccess())).orElseThrow();
        h.assertTrue(OxygenTankItem.amount(saved)==1000, "save round trip");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void suitSwitchesBottlesAndStopsWhenEmpty(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var first = OxygenTankItem.full();
        var second = OxygenTankItem.full();
        for (var bottle : List.of(first, second)) new OxygenTankItem.Handler(bottle).drain(999,EXECUTE);
        player.setItemInHand(InteractionHand.MAIN_HAND,first);
        player.setItemInHand(InteractionHand.OFF_HAND,second);
        for (var part : List.of(IAContent.SPACE_HELMET, IAContent.SPACE_SUIT, IAContent.SPACE_LEGGINGS, IAContent.SPACE_BOOTS)) {
            h.assertTrue(!OxygenTankItem.breathe(player), "partial suit leaks");
            var armor = part.get();
            var recipe = h.getLevel().getRecipeManager().byKey(part.getId().withPrefix("crafting/")).orElseThrow();
            var stack = recipe.value().getResultItem(h.getLevel().registryAccess());
            h.assertTrue(stack.is(armor) && player.getEquipmentSlotForItem(stack)==armor.getEquipmentSlot(), "wearable recipe output");
            player.setItemSlot(armor.getEquipmentSlot(),stack.copy());
        }
        h.assertTrue(SpaceGearItem.sealed(player) && OxygenTankItem.reserve(player)==2, "full suit seals");
        int interval = IAConfig.BREATH_INTERVAL.get();
        for (int i=0; i<interval*2; i++) {
            h.assertTrue(OxygenTankItem.breathe(player), "supply tick "+i);
            if (i==interval-1) h.assertTrue(OxygenTankItem.amount(first)==0 && OxygenTankItem.amount(second)==1, "next bottle on standby");
        }
        h.assertTrue(!OxygenTankItem.breathe(player) && first.getCount()==1 && second.getCount()==1, "both empty bottles remain");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void chestAssemblyRejectsOxygenAndAcceptsDrainedCylinder(GameTestHelper h) {
        var level = h.getLevel();
        var bottle = OxygenTankItem.full();
        var panel = IAContent.COMPOSITE_PLATING.get().getDefaultInstance();
        var liner = IAContent.SUIT_LINER.get().getDefaultInstance();
        var input = CraftingInput.of(3,2,List.of(ItemStack.EMPTY,bottle,ItemStack.EMPTY,panel,liner,panel.copy()));
        var recipes = level.getRecipeManager();
        h.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING,input,level).isEmpty(),"full cylinder must not be consumed");
        var port = new OxygenTankItem.Handler(bottle);
        port.drain(999,EXECUTE);
        h.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING,input,level).isEmpty(),"retain the last mB");
        port.drain(1,EXECUTE);
        var recipe = recipes.getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow().value();
        var chest = recipe.assemble(input,level.registryAccess());
        h.assertTrue(chest.is(IAContent.SPACE_SUIT.get()) && OxygenTankItem.amount(chest)==0
                && recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty),"one empty tank built in");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void assemblerDistinguishesEmptyAndChargedCylinders(GameTestHelper h) {
        var level = h.getLevel();
        var slots = NonNullList.withSize(9, ItemStack.EMPTY);
        slots.set(1,new ItemStack(IAContent.OXYGEN_TANK.get()));
        slots.set(3,new ItemStack(IAContent.COMPOSITE_PLATING.get()));
        slots.set(4,new ItemStack(IAContent.SUIT_LINER.get()));
        slots.set(5,new ItemStack(IAContent.COMPOSITE_PLATING.get()));
        var input = CraftingInput.of(3,3,slots);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow().value();
        var queries = AssemblerHandler.findAdapter(recipe).getQueriedInputs(recipe,slots,level);
        h.assertTrue(queries.size()==4 && queries.stream().filter(q->q.matchesIgnoringSize(slots.get(1))).count()==1
                && queries.stream().noneMatch(q->q.matchesIgnoringSize(OxygenTankItem.full())),
                "assembler requires exactly one empty cylinder among four parts");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void fillWornChestAndReloadWithoutLosingDurability(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2,1,2));
        var state = IAContent.machineBlock(MachineKind.TANK).defaultBlockState();
        level.setBlockAndUpdate(pos,state);
        var source = ((MachineBlockEntity)level.getBlockEntity(pos)).directFluidPort(null);
        var oxygen = new FluidStack(IAFluids.get("oxygen"),450);
        source.fill(oxygen.copy(),EXECUTE);
        var chest = new ItemStack(IAContent.SPACE_SUIT.get());
        chest.setDamageValue(13);
        var port = chest.getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(port!=null && port.fill(new FluidStack(IAFluids.get("nitrogen"),50),EXECUTE)==0
                && port.fill(TemperatureTier.apply(oxygen.copy(),TemperatureTier.CRYOGENIC),EXECUTE)==0,"ambient O2 only");
        player.setItemInHand(InteractionHand.MAIN_HAND,chest);
        var hit = new BlockHitResult(pos.getCenter(),Direction.NORTH,pos,false);
        state.useItemOn(chest,level,player,InteractionHand.MAIN_HAND,hit);
        h.assertTrue(OxygenTankItem.amount(chest)==450 && source.getFluidInTank(0).isEmpty(),"held chest partial refill");
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST,chest);
        source.fill(oxygen.copyWithAmount(600),EXECUTE);
        state.useWithoutItem(level,player,hit);
        h.assertTrue(OxygenTankItem.primary(player)==450,"normal inspection does not fill chest");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.OFF_HAND,OxygenTankItem.full());
        state.useWithoutItem(level,player,hit);
        h.assertTrue(OxygenTankItem.primary(player)==450,"offhand blocks worn refill");
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        for(int i=0;i<2;i++) state.useWithoutItem(level,player,hit);
        var saved = ItemStack.parse(level.registryAccess(),chest.save(level.registryAccess())).orElseThrow();
        h.assertTrue(saved.getDamageValue()==13 && OxygenTankItem.amount(saved)==1000
                && source.getFluidInTank(0).getAmount()==50,"worn refill stops at capacity and persists");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void wornChestBeforeSparesIgnoresPackedArmor(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var chest = new ItemStack(IAContent.SPACE_SUIT.get());
        var oxygen = new FluidStack(IAFluids.get("oxygen"),1);
        new OxygenTankItem.Handler(chest).fill(oxygen,EXECUTE);
        player.getInventory().setItem(0,chest.copy());
        var spare = OxygenTankItem.full();
        player.setItemInHand(InteractionHand.OFF_HAND,spare);
        player.setItemSlot(EquipmentSlot.CHEST,chest);
        player.setItemSlot(EquipmentSlot.LEGS,new ItemStack(IAContent.SPACE_LEGGINGS.get()));
        player.setItemSlot(EquipmentSlot.FEET,new ItemStack(IAContent.SPACE_BOOTS.get()));
        h.assertTrue(!OxygenTankItem.breathe(player) && OxygenTankItem.reserve(player)==1001,"no helmet, no drain");
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(IAContent.SPACE_HELMET.get()));
        int interval = IAConfig.BREATH_INTERVAL.get();
        for (int i=0;i<interval*2;i++) {
            h.assertTrue(OxygenTankItem.breathe(player),"no gap on switchover");
            if (i==interval-1) h.assertTrue(OxygenTankItem.primary(player)==0 && OxygenTankItem.spare(player)==1000,
                    "chest used first");
        }
        h.assertTrue(OxygenTankItem.reserve(player)==999 && OxygenTankItem.amount(player.getMainHandItem())==1,
                "offhand spare used instead of packed chest");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void waterIceRecovery(GameTestHelper h) {
        var level = h.getLevel();
        var state = IAContent.WATER_ICE.get().defaultBlockState();
        var pick = new ItemStack(Items.IRON_PICKAXE);
        h.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.getFluidState().isEmpty(), "mineable solid ice");
        var drops = Block.getDrops(state,level,h.absolutePos(new BlockPos(1,1,1)),null,null,pick);
        h.assertTrue(drops.size()==1 && drops.getFirst().is(IAContent.WATER_ICE.get().asItem()), "mine without Silk Touch");
        var input = CraftingInput.of(2,1,List.of(drops.getFirst(), new ItemStack(Items.BUCKET)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow().value();
        h.assertTrue(recipe.assemble(input,level.registryAccess()).is(Items.WATER_BUCKET)
                && recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "one filled bucket, no duplicates");
        var squeeze = SqueezerRecipe.findRecipe(level,drops.getFirst());
        h.assertTrue(squeeze!=null && squeeze.value().fluidOutput.getFluid()==Fluids.WATER
                && squeeze.value().fluidOutput.getAmount()==1000, "one bucket through the IE squeezer");
        h.succeed();
    }
}
