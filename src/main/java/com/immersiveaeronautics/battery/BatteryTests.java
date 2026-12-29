package com.immersiveaeronautics.battery;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.habitat.BlowerBlock;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.minecraft.core.Direction.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BatteryTests {
    private static void hammer(GameTestHelper h, BlockPos pos, Direction face, int times) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.relative(face).getCenter());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(
                BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:hammer"))));
        for (int i = 0; i < times; i++) {
            var hit = new BlockHitResult(pos.getCenter(), face, pos, false);
            var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
            h.assertTrue(NeoForge.EVENT_BUS.post(event).isCanceled(), "hammer event");
        }
    }

    private static FluidStack acid(int mb) {
        return new FluidStack(IAFluids.get("battery_electrolyte"), mb);
    }

    @GameTest(template="empty")
    public void batterySurfaceAndBudgets(GameTestHelper h) {
        var w = h.getLevel();
        for (var recipe : new String[]{"crafting/lead_acid_cell", "crafting/battery_case", "crafting/electrode_pack",
                "crafting/battery_separator", "metalpress/lead_grid", "reactor_battery_electrolyte"})
            h.assertTrue(w.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(
                    ImmersiveAeronautics.MOD_ID, recipe)).isPresent(), recipe);
        var a = h.absolutePos(new BlockPos(4,3,4));
        var state = IAContent.BATTERY.get().defaultBlockState();
        for (var pos : BlockPos.betweenClosed(a, a.offset(2,2,2)))
            if (!pos.equals(a.offset(1,1,1))) w.setBlockAndUpdate(pos.immutable(), state);
        var data = BatteryBanks.get(w);
        hammer(h,a,WEST,1);
        h.assertTrue(data.at(a) == null, "reject hollow bank");
        w.setBlockAndUpdate(a.offset(1,1,1), state);
        w.setBlockAndUpdate(a.east(3).south(), state);
        hammer(h,a,WEST,1);
        h.assertTrue(data.at(a) == null, "reject protruding cell");
        w.removeBlock(a.east(3).south(), false);
        hammer(h,a,WEST,1);
        h.assertTrue(data.at(a).size == 27 && data.at(a).ports.isEmpty(), "first hit only forms");
        hammer(h,a,EAST,1);
        h.assertTrue(data.at(a).ports.isEmpty(), "inside face blocked");
        hammer(h,a,WEST,1);
        hammer(h,a,DOWN,3);
        hammer(h,a,NORTH,4);
        var b = a.offset(2,2,2);
        hammer(h,b,UP,1);
        hammer(h,b,EAST,2);
        var in = w.getCapability(Capabilities.EnergyStorage.BLOCK,a,WEST);
        var other = w.getCapability(Capabilities.EnergyStorage.BLOCK,b,UP);
        var out = w.getCapability(Capabilities.EnergyStorage.BLOCK,b,EAST);
        var fill = w.getCapability(Capabilities.FluidHandler.BLOCK,a,DOWN);
        var drain = w.getCapability(Capabilities.FluidHandler.BLOCK,a,NORTH);
        h.assertTrue(in.receiveEnergy(100,false)==0 && fill.fill(new FluidStack(Fluids.WATER,500),EXECUTE)==0,
                "dry cells and water cannot store charge");
        h.assertTrue(fill.fill(acid(60000),SIMULATE)==54000 && in.getMaxEnergyStored()==0, "simulate fluid");
        h.assertTrue(fill.fill(acid(60000),EXECUTE)==54000 && other.getMaxEnergyStored()==54000000, "shared tank");
        h.assertTrue(in.receiveEnergy(5000,true)==4096 && in.receiveEnergy(5000,false)==4096
                && in.receiveEnergy(1,false)==0 && other.receiveEnergy(5000,false)==2816, "port and bank limits");
        h.assertTrue(drain.drain(54000,EXECUTE).getAmount()==53993 && out.getEnergyStored()==6912
                && out.getMaxEnergyStored()==7000 && data.at(a).signal()==15, "drain preserves charge");
        h.assertTrue(out.extractEnergy(2100,true)==2100 && out.getEnergyStored()==6912
                && out.extractEnergy(2100,false)==2100 && in.getEnergyStored()==4812, "shared discharge");
        hammer(h,a,WEST,5);
        h.assertTrue(!in.canReceive() && ((BatteryEntity)w.getBlockEntity(a)).mode(WEST)==1, "stale after cycle");
        var restored = BatteryBanks.load(data.save(new CompoundTag(),w.registryAccess()),w.registryAccess());
        h.assertTrue(restored.at(a)==restored.at(b) && restored.at(b).energy==4812 && restored.at(a).liquid==7
                && restored.at(b).mask(b)==data.at(b).mask(b), "ledger reload");
        w.removeBlock(a.offset(1,1,1),false);
        h.assertTrue(out.extractEnergy(1,false)==0 && fill.fill(acid(1),EXECUTE)==0
                && drain.drain(1,EXECUTE).isEmpty(), "old handlers inert");
        h.succeed();
    }

    @GameTest(template="empty")
    public void batteryResizeAndRecover(GameTestHelper h) {
        var w = h.getLevel();
        var a = h.absolutePos(new BlockPos(4,3,4));
        var block = IAContent.BATTERY.get();
        w.setBlockAndUpdate(a,block.defaultBlockState());
        hammer(h,a,WEST,2);
        hammer(h,a,EAST,2);
        hammer(h,a,UP,3);
        var cell = (BatteryEntity)w.getBlockEntity(a);
        var data = BatteryBanks.get(w);
        h.assertTrue(cell.fluidPort(UP).fill(acid(1801),EXECUTE)==1801
                && cell.energyPort(WEST).receiveEnergy(500,false)==256, "single cell");
        var old = cell.energyPort(EAST);
        var b = a.east();
        w.setBlockAndUpdate(b,block.defaultBlockState());
        hammer(h,b,UP,1);
        h.assertTrue(data.at(a).size==2 && cell.mode(EAST)==0 && !old.canExtract()
                && cell.energyPort(WEST).getEnergyStored()==256 && cell.fluidPort(UP).getTankCapacity(0)==4000,
                "expansion preserves exterior ports and contents");
        var state = w.getBlockState(a);
        var before = Block.getDrops(state,w,a,cell);
        w.removeBlock(a,false);
        var drops = Block.getDrops(state,w,a,cell);
        h.assertTrue(drops.size()==1 && ItemStack.matches(before.getFirst(),drops.getFirst())
                && !data.at(b).formed && data.at(b).energy==128 && data.at(b).liquid==900, "mine and split");
        w.setBlockAndUpdate(a,block.defaultBlockState());
        block.setPlacedBy(w,a,w.getBlockState(a),null,drops.getFirst());
        hammer(h,a,WEST,1);
        h.assertTrue(data.at(b).energy==256 && data.at(b).liquid==1801, "reassembly is lossless");
        h.succeed();
    }

    @GameTest(template="empty")
    public void batteryFeedsBlower(GameTestHelper h) {
        var w = h.getLevel();
        var a = h.absolutePos(new BlockPos(4,3,4));
        w.setBlockAndUpdate(a,IAContent.BATTERY.get().defaultBlockState());
        var fan = IAContent.BLOWER.get();
        var state = fan.defaultBlockState().setValue(BlowerBlock.FACING,NORTH);
        w.setBlockAndUpdate(a.above(),state);
        fan.setPlacedBy(w,a.above(),state,null,new ItemStack(fan));
        hammer(h,a,WEST,2);
        hammer(h,a,EAST,3);
        hammer(h,a,UP,2);
        var cell = (BatteryEntity)w.getBlockEntity(a);
        cell.fluidPort(EAST).fill(acid(2000),EXECUTE);
        cell.energyPort(WEST).receiveEnergy(250,false);
        h.runAfterDelay(4,()->{
            var receiver = w.getCapability(Capabilities.EnergyStorage.BLOCK,a.above(2),UP);
            h.assertTrue(receiver.getEnergyStored()==250 && cell.energyPort(UP).getEnergyStored()==0, "automatic FE output");
            h.succeed();
        });
    }

    @GameTest(template="line_lab", batch="ia_battery")
    public void batteryLargeBank(GameTestHelper h) {
        var w = h.getLevel();
        var a = h.absolutePos(new BlockPos(1,1,1));
        for (var p : BlockPos.betweenClosed(a, a.offset(10,10,10)))
            w.setBlock(p.immutable(), IAContent.BATTERY.get().defaultBlockState(), 2);
        hammer(h,a,WEST,2);
        hammer(h,a,NORTH,3);
        var cell = (BatteryEntity)w.getBlockEntity(a);
        int filled = cell.fluidPort(NORTH).fill(acid(Integer.MAX_VALUE), EXECUTE);
        var bank = BatteryBanks.get(w).at(a);
        h.assertTrue(filled==2662000 && bank.capacity()==2662000000L
                && cell.energyPort(WEST).getMaxEnergyStored()==Integer.MAX_VALUE, "64-bit capacity, clamped FE view");
        h.succeed();
    }
}
