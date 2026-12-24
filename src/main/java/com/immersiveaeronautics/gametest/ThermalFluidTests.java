package com.immersiveaeronautics.gametest;

import static com.immersiveaeronautics.ImmersiveAeronautics.MOD_ID;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.fluid.ThermalFluidTank;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IAFluids;
import io.netty.buffer.Unpooled;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Exercises public tank and component behavior against the running game's registries. */
@GameTestHolder(MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThermalFluidTests {
	private ThermalFluidTests() {}

	private static FluidStack ammonia(int amount, TemperatureTier tier) {
		return TemperatureTier.apply(new FluidStack(IAFluids.get("ammonia"), amount), tier);
	}

	private static FluidStack withBatch(FluidStack stack, String batch) {
		FluidStack result = stack.copy();
		CompoundTag data = new CompoundTag();
		data.putString("batch", batch);
		result.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
		return result;
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void cryogenic_transfer_conserves_real_amount(GameTestHelper helper) {
		ThermalFluidTank source = new ThermalFluidTank(300, () -> {});
		FluidStack input = ammonia(300, TemperatureTier.CRYOGENIC);
		helper.assertTrue(source.fill(input, EXECUTE) == 300, "300 mB must accept 300 mB cryogenic gas");
		helper.assertTrue(input.getAmount() == 300, "Filling must not consume the caller's stack");
		helper.assertTrue(source.getFluidAmount() == 300,
				"300 cryogenic mB must remain 300 mB");
		helper.assertTrue(source.getTankCapacity(0) == 300, "Capability capacity must be expressed in real mB");
		input.setAmount(1);
		source.getFluid().setAmount(2);
		source.getFluidInTank(0).remove(IADataComponents.TEMPERATURE_TIER.get());
		helper.assertTrue(source.getFluidAmount() == 300
				&& TemperatureTier.of(source.getFluid()) == TemperatureTier.CRYOGENIC,
				"Caller stacks and returned stacks must not mutate stored contents");
		ThermalFluidTank destination = new ThermalFluidTank(300, () -> {});
		FluidStack transferred = source.drain(300, EXECUTE);
		helper.assertTrue(destination.fill(transferred, EXECUTE) == 300, "Transfer must move 300 real mB");
		helper.assertTrue(source.isEmpty() && destination.getFluidAmount() == 300
				&& TemperatureTier.of(destination.getFluid()) == TemperatureTier.CRYOGENIC, "Transfer must conserve amount and temperature");
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void fixed_capacity_for_every_tier(GameTestHelper helper) {
		for (TemperatureTier tier : TemperatureTier.values()) {
			ThermalFluidTank tank = new ThermalFluidTank(301, () -> {});
			helper.assertTrue(tank.fill(ammonia(300, tier), EXECUTE) == 300, "Initial fill");
			helper.assertTrue(tank.getTankCapacity(0) == 301, "Temperature must not alter capacity");
			helper.assertTrue(tank.fill(ammonia(4, tier), SIMULATE) == 1 && tank.fill(ammonia(4, tier), EXECUTE) == 1,
					"Only the remaining 1 mB may be filled");
			helper.assertTrue(tank.fill(ammonia(1, tier), EXECUTE) == 0, "Full tank must reject additional fluid");
			tank.drain(1, EXECUTE);
			helper.assertTrue(tank.fill(ammonia(2, tier), EXECUTE) == 1 && tank.getFluidAmount() == 301,
					"Split fills and drains must use actual mB");
		}
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void different_temperature_or_components_are_rejected(GameTestHelper helper) {
		ThermalFluidTank tank = new ThermalFluidTank(1000, () -> {});
		FluidStack original = withBatch(ammonia(100, TemperatureTier.COOL), "a");
		tank.fill(original, EXECUTE);
		helper.assertTrue(tank.fill(withBatch(ammonia(10, TemperatureTier.AMBIENT), "a"), EXECUTE) == 0,
				"Ambient fluid must not merge into a cool slot");
		helper.assertTrue(tank.fill(withBatch(ammonia(10, TemperatureTier.CRYOGENIC), "a"), EXECUTE) == 0,
				"Cryogenic fluid must not merge into a cool slot");
		FluidStack otherBatch = withBatch(ammonia(10, TemperatureTier.COOL), "b");
		helper.assertTrue(tank.fill(otherBatch, EXECUTE) == 0 && tank.drain(otherBatch, EXECUTE).isEmpty(),
				"Other component differences must reject both resource fill and resource drain");
		helper.assertTrue(tank.fill(ammonia(10, TemperatureTier.COOL), EXECUTE) == 0,
				"A missing non-temperature component must not silently merge");
		FluidStack otherFluid = TemperatureTier.apply(new FluidStack(IAFluids.get("nitrogen"), 10), TemperatureTier.COOL);
		helper.assertTrue(tank.fill(withBatch(otherFluid, "a"), EXECUTE) == 0, "Different fluid IDs must not merge");
		helper.assertTrue(tank.getFluidAmount() == 100, "All rejected operations must leave quantity unchanged");
		helper.assertTrue(tank.fill(original.copyWithAmount(10), EXECUTE) == 10,
				"Identical fluid, temperature and custom data must merge");
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void explicit_and_missing_ambient_are_equivalent(GameTestHelper helper) {
		FluidStack absent = new FluidStack(IAFluids.get("ammonia"), 100);
		FluidStack explicit = absent.copy();
		explicit.set(IADataComponents.TEMPERATURE_TIER.get(), TemperatureTier.AMBIENT);
		helper.assertTrue(TemperatureTier.of(absent) == TemperatureTier.AMBIENT, "Absent temperature must default to ambient");
		ThermalFluidTank firstAbsent = new ThermalFluidTank(300, () -> {});
		firstAbsent.fill(absent, EXECUTE);
		helper.assertTrue(firstAbsent.fill(explicit, EXECUTE) == 100, "Explicit ambient must merge with default ambient");
		ThermalFluidTank firstExplicit = new ThermalFluidTank(300, () -> {});
		firstExplicit.fill(explicit, EXECUTE);
		helper.assertTrue(firstExplicit.fill(absent, EXECUTE) == 100, "Default ambient must merge after explicit ambient");
		FluidStack normalized = TemperatureTier.apply(explicit, TemperatureTier.AMBIENT);
		helper.assertTrue(!normalized.has(IADataComponents.TEMPERATURE_TIER.get())
				&& explicit.has(IADataComponents.TEMPERATURE_TIER.get()), "Applying ambient must remove only the copied component");
		helper.assertTrue(firstAbsent.getFluidAmount() == 200 && firstExplicit.getFluidAmount() == 200,
				"Ambient fills must add up");
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void liquids_use_fixed_capacity(GameTestHelper helper) {
		for (String path : new String[] {"liquid_air", "molten_polyethylene", "molten_ptfe"}) {
			ThermalFluidTank tank = new ThermalFluidTank(100, () -> {});
			FluidStack liquid = TemperatureTier.apply(new FluidStack(IAFluids.get(path), 300), TemperatureTier.CRYOGENIC);
			helper.assertTrue(!IAFluids.isGas(liquid), path + " must be classified as a liquid");
			helper.assertTrue(tank.fill(liquid, EXECUTE) == 100, path + " must accept only its physical capacity");
			helper.assertTrue(tank.getFluidAmount() == 100 && tank.getTankCapacity(0) == 100,
					path + " must use real mB for stored amount and capacity");
			helper.assertTrue(tank.fill(liquid, EXECUTE) == 0, path + " must reject filling beyond physical capacity");
		}
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void simulations_do_not_change_contents_or_callbacks(GameTestHelper helper) {
		AtomicInteger changes = new AtomicInteger();
		ThermalFluidTank tank = new ThermalFluidTank(300, changes::incrementAndGet);
		FluidStack input = ammonia(300, TemperatureTier.CRYOGENIC);
		helper.assertTrue(tank.fill(input, SIMULATE) == 300 && tank.isEmpty() && changes.get() == 0,
				"Simulated fill of an empty tank must report acceptance without side effects");
		tank.fill(input, EXECUTE);
		helper.assertTrue(changes.get() == 1, "Executed fill must notify once");
		helper.assertTrue(tank.drain(100, SIMULATE).getAmount() == 100, "Simulated amount drain must report real mB");
		FluidStack simulated = tank.drain(input.copyWithAmount(100), SIMULATE);
		helper.assertTrue(simulated.getAmount() == 100, "Simulated resource drain must report real mB");
		simulated.setAmount(1);
		helper.assertTrue(tank.fill(input, SIMULATE) == 0, "Simulation must observe a full tank");
		helper.assertTrue(tank.getFluidAmount() == 300 && changes.get() == 1,
				"Simulated operations and their returned stacks must not change tank or callbacks");
		tank.drain(100, EXECUTE);
		helper.assertTrue(tank.getFluidAmount() == 200 && changes.get() == 2, "Executed drain must notify once");
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void registry_aware_save_and_network_preserve_components(GameTestHelper helper) {
		for (String id : new String[] {"ammonia", "immersivetechnology:hydrogen", "immersivetechnology:carbon_dioxide"}) {
			FluidStack expected = withBatch(TemperatureTier.apply(new FluidStack(IAFluids.get(id), 301),
					TemperatureTier.CRYOGENIC), "persisted");
			helper.assertTrue(IAFluids.isGas(expected), id + " must receive the gas classification");
			ThermalFluidTank original = new ThermalFluidTank(100, () -> {});
			original.setFluid(expected);
			CompoundTag saved = original.save(helper.getLevel().registryAccess());
			AtomicInteger changes = new AtomicInteger();
			ThermalFluidTank restored = new ThermalFluidTank(100, changes::incrementAndGet);
			restored.load(saved, helper.getLevel().registryAccess());
			helper.assertTrue(restored.getFluidAmount() == 301
					&& FluidStack.isSameFluidSameComponents(expected, restored.getFluid()),
					id + " NBT round trip must preserve ID, real amount and all components");
			helper.assertTrue(restored.getTankCapacity(0) == 100 && changes.get() == 0,
					"Loading must preserve fixed capacity without firing gameplay callbacks");
			RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
			try {
				FluidStack.STREAM_CODEC.encode(buffer, restored.getFluid());
				FluidStack decoded = FluidStack.STREAM_CODEC.decode(buffer);
				helper.assertTrue(decoded.getAmount() == 301 && FluidStack.isSameFluidSameComponents(expected, decoded),
						id + " network round trip must preserve the registered temperature and custom data");
			} finally {
				buffer.release();
			}
		}
		helper.succeed();
	}

	@GameTest(template = "empty", templateNamespace = MOD_ID)
	public static void overfull_load_and_integer_limits_do_not_lose_fluid(GameTestHelper helper) {
		ThermalFluidTank original = new ThermalFluidTank(400, () -> {});
		original.setFluid(ammonia(301, TemperatureTier.CRYOGENIC));
		ThermalFluidTank reduced = new ThermalFluidTank(100, () -> {});
		reduced.load(original.save(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
		helper.assertTrue(reduced.getFluidAmount() == 301,
				"Loading into a reduced capacity must preserve all overfull fluid");
		helper.assertTrue(reduced.fill(ammonia(10, TemperatureTier.CRYOGENIC), EXECUTE) == 0,
				"An overfull tank must reject more fluid");
		helper.assertTrue(reduced.drain(202, EXECUTE).getAmount() == 202
				&& reduced.fill(ammonia(10, TemperatureTier.CRYOGENIC), EXECUTE) == 1,
				"An overfull tank must drain normally and resume filling only when space exists");
		ThermalFluidTank large = new ThermalFluidTank(Integer.MAX_VALUE, () -> {});
		helper.assertTrue(large.fill(ammonia(Integer.MAX_VALUE - 1, TemperatureTier.CRYOGENIC), EXECUTE)
				== Integer.MAX_VALUE - 1, "Large fill must fit");
		helper.assertTrue(large.getCapacity() == Integer.MAX_VALUE && large.getTankCapacity(0) == Integer.MAX_VALUE,
				"Capacity must match the configured limit");
		helper.assertTrue(large.fill(ammonia(10, TemperatureTier.CRYOGENIC), EXECUTE) == 1
				&& large.getFluidAmount() == Integer.MAX_VALUE, "Merged amount must not overflow int");
		helper.assertTrue(large.fill(ammonia(1, TemperatureTier.CRYOGENIC), EXECUTE) == 0,
				"A representationally full tank must reject additional fluid");
		helper.assertTrue(large.drain(Integer.MAX_VALUE, EXECUTE).getAmount() == Integer.MAX_VALUE && large.isEmpty(),
				"Draining at the integer limit must conserve all fluid");
		helper.succeed();
	}
}
