package com.immersiveaeronautics.gametest;

import static com.immersiveaeronautics.ImmersiveAeronautics.MOD_ID;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryCoolingTests {
	private FactoryCoolingTests() {}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void thermalInputMatchesVisibleGauge(GameTestHelper h) {
		for(var kind:java.util.List.of(MachineKind.COMPRESSOR,MachineKind.HEAT_EXCHANGER)) {
			var machine=machine(h,kind);
			var port=machine.fluidPort("input");
			var air=fluid("air",8000,TemperatureTier.AMBIENT);
			var oxygen=fluid("oxygen",500,TemperatureTier.COOL);
			h.assertTrue(port.fill(air,EXECUTE)==8000,"fill visible tank");
			h.assertTrue(port.fill(oxygen,IFluidHandler.FluidAction.SIMULATE)==0 &&
					port.fill(air,EXECUTE)==0,"no hidden overflow "+kind);
			h.assertTrue(port.getTanks()==1 && machine.manualPort("input").getTanks()==1,"one gauge");
			machine.inputTank(1).setFluid(oxygen);
			machine.inputTank(2).setFluid(air.copyWithAmount(350));
			machine.invertRedstone();
			var manual=machine.manualPort("input");
			h.assertTrue(manual.drain(8000,EXECUTE).getAmount()==8000,"recover first tank");
			h.assertTrue(port.fill(air,EXECUTE)==0,"legacy contents take priority over a pipe refill");
			tick(machine,1);
			var recovered=manual.drain(8000,EXECUTE);
			h.assertTrue(recovered.getAmount()==500 && recovered.getFluid()==oxygen.getFluid() &&
					TemperatureTier.of(recovered)==TemperatureTier.COOL,"recover legacy coolant tier");
			tick(machine,1);
			h.assertTrue(manual.drain(8000,EXECUTE).getAmount()==350 && !machine.hasStoredFluids(),"recover last tank once");
		}
		h.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void pausedCompressorNeedsItsChargeToResume(GameTestHelper helper) {
		var press=machine(helper,MachineKind.COMPRESSOR);
		press.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);
		press.inputTank(0).fill(fluid("air",700,TemperatureTier.AMBIENT),EXECUTE);
		tick(press,11);
		press.invertRedstone();
		var charge=press.manualPort("coolant_recovery").drain(300,EXECUTE);
		press.invertRedstone();
		int energy=press.energyPort().getEnergyStored();
		tick(press,20);
		helper.assertTrue(press.progress()==11 && press.outputTank(0).isEmpty() && press.energyPort().getEnergyStored()==energy,"paused without refrigerant");
		press.fluidPort("coolant").fill(charge,EXECUTE);
		tick(press,9);
		helper.assertTrue(press.outputTank(0).getFluidAmount()==700 && press.coolantTank().getFluidAmount()==300,"single settlement");
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void comparatorsTrackStorageAndWork(GameTestHelper helper) {
		var tank=machine(helper,MachineKind.TANK);
		helper.assertTrue(tank.signal()==0,"empty");
		tank.inputTank(0).fill(fluid("air",6000,TemperatureTier.AMBIENT),EXECUTE);
		helper.assertTrue(tank.signal()==8,"half full");
		tank.inputTank(0).fill(fluid("air",6000,TemperatureTier.AMBIENT),EXECUTE);
		helper.assertTrue(tank.signal()==15,"full");
		var press=machine(helper,MachineKind.COMPRESSOR);
		press.coolantTank().fill(fluid("ammonia",300,TemperatureTier.AMBIENT),EXECUTE);
		press.inputTank(0).fill(fluid("air",1000,TemperatureTier.AMBIENT),EXECUTE);
		tick(press,10);
		helper.assertTrue(press.signal()==8,"half way");
		press.invertRedstone();
		helper.assertTrue(press.signal()==0,"disabled");
		press.invertRedstone();
		tick(press,10);
		helper.assertTrue(press.signal()==0 && press.outputTank(0).getFluidAmount()==1000,"completed");
		helper.succeed();
	}

	private static MachineBlockEntity machine(GameTestHelper helper, MachineKind kind) {
		MachineBlockEntity machine = new MachineBlockEntity(helper.absolutePos(new BlockPos(1, 1, 1)),
				IAContent.machineBlock(kind).defaultBlockState());
		machine.setLevel(helper.getLevel());
		machine.setFormed(true, false);
		if (kind.industrial()) for (int i = 0; i < 32; i++)
			machine.energyPort().receiveEnergy(8192, false);
		return machine;
	}

	private static FluidStack fluid(String id, int amount, TemperatureTier tier) {
		return TemperatureTier.apply(new FluidStack(IAFluids.get(id), amount), tier);
	}

	private static FluidStack tagged(FluidStack stack) {
		CompoundTag data = new CompoundTag();
		data.putString("batch", "cooling-regression");
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
		return stack;
	}

	private static void tick(MachineBlockEntity machine, int count) {
		for (int i = 0; i < count; i++)
			machine.tickServer();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void exchanger_cools_generic_gas_and_liquid_without_changing_amount(GameTestHelper helper) {
		for (String id : new String[] {"nitrogen", "methanol"}) {
			MachineBlockEntity machine = machine(helper, MachineKind.HEAT_EXCHANGER);
			machine.coolantTank().fill(fluid("ammonia", 1000, TemperatureTier.CRYOGENIC), EXECUTE);
			FluidStack original = tagged(fluid(id, 301, TemperatureTier.AMBIENT));
			machine.inputTank(0).fill(original, EXECUTE);
			tick(machine, 20);
			FluidStack cooled = machine.outputTank(0).drain(301, EXECUTE);
			helper.assertTrue(cooled.getAmount() == 301
					&& FluidStack.isSameFluidSameComponents(TemperatureTier.apply(original, TemperatureTier.COOL), cooled),
					id + " first-stage cooling must preserve real amount, fluid ID and unrelated components");
			machine.inputTank(0).fill(cooled, EXECUTE);
			tick(machine, 20);
			FluidStack cryogenic = machine.outputTank(0).getFluid();
			helper.assertTrue(cryogenic.getAmount() == 301
					&& FluidStack.isSameFluidSameComponents(TemperatureTier.apply(original, TemperatureTier.CRYOGENIC), cryogenic),
					id + " second-stage cooling must preserve amount and unrelated components");
			helper.assertTrue(machine.outputTank(0).getCapacity() == 8000,
					id + " must keep the same tank capacity after cooling");
			helper.assertTrue(machine.returnTank().getFluidAmount() == 200 && machine.coolantTank().getFluidAmount() == 800,
					"Two cooling batches must account for 200 mB of coolant separately from feed");
			tick(machine, 20);
			helper.assertTrue(machine.outputTank(0).getFluidAmount() == 301, "Completed batches must not replay");
		}
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void exchanger_keeps_completed_outputs_without_cold(GameTestHelper helper) {
		MachineBlockEntity machine = machine(helper, MachineKind.HEAT_EXCHANGER);
		machine.coolantTank().fill(fluid("ammonia", 100, TemperatureTier.CRYOGENIC), EXECUTE);
		machine.inputTank(0).fill(fluid("nitrogen", 1100, TemperatureTier.AMBIENT), EXECUTE);
		tick(machine, 20);
		helper.assertTrue(machine.duration() == 0 && machine.coolantTank().isEmpty(), "The batch used its last 100 mB of coolant");
		tick(machine, 20);
		helper.assertTrue(machine.outputTank(0).getFluidAmount() == 1000 && machine.returnTank().getFluidAmount() == 100,
				"Completed outputs and ambient return remain available without cold supply");
		helper.assertTrue(machine.inputTank(0).getFluidAmount() == 100, "Feed waiting for its first tick has no cold loss");
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void exchanger_accepts_only_cryogenic_ammonia_and_compound_refrigerant(GameTestHelper helper) {
		MachineBlockEntity machine = machine(helper, MachineKind.HEAT_EXCHANGER);
		IFluidHandler coolantPort = machine.fluidPort("coolant");
		FluidStack water = fluid("minecraft:water", 100, TemperatureTier.CRYOGENIC);
		for (FluidStack rejected : new FluidStack[] {water, fluid("ammonia", 100, TemperatureTier.COOL),
				fluid("compound_refrigerant", 100, TemperatureTier.AMBIENT)}) {
			helper.assertTrue(!coolantPort.isFluidValid(0, rejected)
					&& coolantPort.fill(rejected, IFluidHandler.FluidAction.SIMULATE) == 0
					&& coolantPort.fill(rejected, EXECUTE) == 0, "Reject the wrong material or temperature from the coolant port");
		}
		machine.coolantTank().setFluid(water);
		machine = reload(helper, machine, machine.saveWithoutMetadata(helper.getLevel().registryAccess()));
		machine.inputTank(0).fill(fluid("air", 1000, TemperatureTier.CRYOGENIC), EXECUTE);
		tick(machine, 20);
		helper.assertTrue(machine.inputTank(0).getFluidAmount() == 1000 && machine.coolantTank().getFluidAmount() == 100,
				"Unsupported coolant in a legacy save is retained for manual recovery and cannot start a batch");
		machine.invertRedstone();
		helper.assertTrue(machine.manualPort("coolant").drain(water, EXECUTE).getAmount() == 100,
				"The legacy coolant can still be removed by hand from the stopped machine's coolant inlet");
		machine.invertRedstone();
		coolantPort = machine.fluidPort("coolant");
		for (String id : new String[] {"ammonia", "compound_refrigerant"}) {
			helper.assertTrue(coolantPort.fill(fluid(id, 100, TemperatureTier.CRYOGENIC), EXECUTE) == 100,
					"Accept both supported refrigerants at the cryogenic tier");
			tick(machine, 20);
			FluidStack returned = machine.returnTank().drain(100, EXECUTE);
			helper.assertTrue(returned.getAmount() == 100 && returned.getFluid() == IAFluids.get(id)
					&& TemperatureTier.of(returned) == TemperatureTier.AMBIENT, "Each refrigerant returns at ambient temperature");
			machine.inputTank(0).fill(fluid("air", 1000, TemperatureTier.CRYOGENIC), EXECUTE);
		}
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void exchanger_accounts_for_component_bearing_phase_change_feed_across_reload(GameTestHelper helper) {
		MachineBlockEntity machine = machine(helper, MachineKind.HEAT_EXCHANGER);
		machine.fluidPort("coolant").fill(fluid("ammonia", 200, TemperatureTier.CRYOGENIC), EXECUTE);
		int[] expected = {1000, 750};
		String[] feeds = {"air", "liquid_air"};
		for (int i = 0; i < feeds.length; i++) {
			FluidStack original = tagged(fluid(feeds[i], 1200, TemperatureTier.CRYOGENIC));
			machine.fluidPort("input").fill(original, EXECUTE);
			tick(machine, 19);
			helper.assertTrue(machine.inputTank(0).getFluidAmount() == 1200, "All tagged feed must remain until the last tick");
			CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
			CompoundTag missing = saved.copy();
			missing.getList("inputs", Tag.TAG_COMPOUND).set(0, new CompoundTag());
			MachineBlockEntity invalid = reload(helper, machine, missing);
			tick(invalid, 1);
			helper.assertTrue(invalid.outputTank(0).isEmpty() && invalid.returnTank().getFluidAmount() == 100 * i,
					"A batch missing its feed cannot settle on the next tick");
			machine = reload(helper, machine, saved);
			tick(machine, 1);
			helper.assertTrue(machine.outputTank(0).getFluidAmount() == expected[i] && machine.inputTank(0).getFluidAmount() == 200,
					"A valid batch settles once and consumes exactly 1000 mB");
			for (int slot = 0; slot < 4; slot++) machine.outputTank(slot).drain(1000, EXECUTE);
			machine.inputTank(0).drain(200, EXECUTE);
		}
		helper.succeed();
	}

	private static MachineBlockEntity reload(GameTestHelper helper, MachineBlockEntity source, CompoundTag tag) {
		var restored = new MachineBlockEntity(source.getBlockPos(), source.getBlockState());
		restored.setLevel(helper.getLevel());
		restored.loadWithComponents(tag, helper.getLevel().registryAccess());
		return restored;
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void stopped_input_can_be_emptied_without_duplicating_or_finishing(GameTestHelper helper) {
		MachineBlockEntity machine = machine(helper, MachineKind.COMPRESSOR);
		machine.coolantTank().fill(fluid("ammonia", 300, TemperatureTier.AMBIENT), EXECUTE);
		FluidStack original = tagged(fluid("ammonia", 300, TemperatureTier.AMBIENT));
		machine.inputTank(0).fill(original, EXECUTE);
		tick(machine, 1);
		helper.assertTrue(machine.inputTank(0).getFluidAmount() == 300 && machine.progress() == 1,
				"All input remains visible");
		machine.invertRedstone();
		IFluidHandler port = machine.manualPort("input");
		FluidStack removed = port.drain(original, EXECUTE);
		helper.assertTrue(removed.getAmount() == 300 && FluidStack.isSameFluidSameComponents(original, removed),
				"Stopped inlet returns the original tagged fluid");
		tick(machine, 1);
		helper.assertTrue(machine.progress() == 0 && machine.activeRecipe() == null && port.drain(original, EXECUTE).isEmpty(),
				"No hidden batch after withdrawal");
		machine.invertRedstone();
		tick(machine, 20);
		helper.assertTrue(machine.outputTank(0).isEmpty(), "Withdrawn input cannot yield a product");
		helper.succeed();
	}
}
