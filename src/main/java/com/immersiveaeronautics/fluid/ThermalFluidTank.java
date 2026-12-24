package com.immersiveaeronautics.fluid;

import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One fluid and one temperature per tank. Capacity is fixed in mB for every tier. */
public final class ThermalFluidTank implements IFluidHandler {
	private final int capacity;
	private final Runnable onChanged;
	private FluidStack fluid = FluidStack.EMPTY;

	public ThermalFluidTank(int capacity, Runnable onChanged) {
		if (capacity < 0)
			throw new IllegalArgumentException("Negative capacity");
		this.capacity = capacity;
		this.onChanged = Objects.requireNonNull(onChanged, "onChanged");
	}

	public FluidStack getFluid() {
		return fluid.copy();
	}

	public int getFluidAmount() {
		return fluid.getAmount();
	}

	public boolean isEmpty() {
		return fluid.isEmpty();
	}

	public int getCapacity() {
		return capacity;
	}

	/** Missing and explicit ambient components are equivalent; every other component must match. */
	public boolean canMerge(FluidStack resource) {
		if (resource.isEmpty())
			return false;
		if (fluid.isEmpty())
			return true;
		TemperatureTier tier = TemperatureTier.of(fluid);
		if (tier != TemperatureTier.of(resource))
			return false;
		if (tier == TemperatureTier.AMBIENT)
			return FluidStack.isSameFluidSameComponents(
					TemperatureTier.apply(fluid, tier), TemperatureTier.apply(resource, tier));
		return FluidStack.isSameFluidSameComponents(fluid, resource);
	}

	/**
	 * Replaces contents without truncation and takes ownership of a copy. Over-capacity
	 * contents (e.g. after a config change) may drain but cannot accept additional mB.
	 */
	public void setFluid(FluidStack stack) {
		Objects.requireNonNull(stack, "stack");
		FluidStack replacement = TemperatureTier.apply(stack, TemperatureTier.of(stack));
		if (fluid.getAmount() == replacement.getAmount()
				&& FluidStack.isSameFluidSameComponents(fluid, replacement))
			return;
		fluid = replacement;
		onChanged.run();
	}

	@Override
	public int getTanks() {
		return 1;
	}

	private static void checkTank(int tank) {
		if (tank != 0)
			throw new IndexOutOfBoundsException("Tank index: " + tank);
	}

	@Override
	public FluidStack getFluidInTank(int tank) {
		checkTank(tank);
		return getFluid();
	}

	@Override
	public int getTankCapacity(int tank) {
		checkTank(tank);
		return getCapacity();
	}

	@Override
	public boolean isFluidValid(int tank, FluidStack stack) {
		return tank == 0 && !stack.isEmpty();
	}

	@Override
	public int fill(FluidStack resource, FluidAction action) {
		if (!canMerge(resource))
			return 0;
		long available = (long) capacity - fluid.getAmount();
		int accepted = (int) Math.min(resource.getAmount(), Math.max(0L, available));
		if (accepted > 0 && action.execute()) {
			if (fluid.isEmpty())
				fluid = TemperatureTier.apply(resource.copyWithAmount(accepted), TemperatureTier.of(resource));
			else
				fluid.grow(accepted);
			onChanged.run();
		}
		return accepted;
	}

	@Override
	public FluidStack drain(FluidStack resource, FluidAction action) {
		if (fluid.isEmpty() || !canMerge(resource))
			return FluidStack.EMPTY;
		return drain(resource.getAmount(), action);
	}

	@Override
	public FluidStack drain(int maxDrain, FluidAction action) {
		if (maxDrain <= 0 || fluid.isEmpty())
			return FluidStack.EMPTY;
		int amount = Math.min(maxDrain, fluid.getAmount());
		FluidStack result = fluid.copyWithAmount(amount);
		if (action.execute()) {
			fluid.shrink(amount);
			if (fluid.isEmpty())
				fluid = FluidStack.EMPTY;
			onChanged.run();
		}
		return result;
	}

	public CompoundTag save(HolderLookup.Provider provider) {
		CompoundTag tag = new CompoundTag();
		tag.put("fluid", fluid.saveOptional(provider));
		return tag;
	}

	/** Restores exact quantity and components without firing the gameplay change callback. */
	public void load(CompoundTag tag, HolderLookup.Provider provider) {
		FluidStack loaded = FluidStack.parseOptional(provider, tag.getCompound("fluid"));
		fluid = TemperatureTier.apply(loaded, TemperatureTier.of(loaded));
	}
}
