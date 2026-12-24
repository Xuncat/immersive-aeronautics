package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.fluid.ThermalFluidTank;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Capability adapter; simulation crosses exactly the same validation as execution. */
class TankPort implements IFluidHandler {
    private final ThermalFluidTank[] tanks;
    private final BooleanSupplier fillAllowed, drainAllowed;
    private final Predicate<FluidStack> filter;
    TankPort(ThermalFluidTank[] tanks, BooleanSupplier fillAllowed, BooleanSupplier drainAllowed, Predicate<FluidStack> filter) {
        this.tanks=tanks; this.fillAllowed=fillAllowed; this.drainAllowed=drainAllowed; this.filter=filter;
    }
    @Override public int getTanks() { return tanks.length; }
    @Override public FluidStack getFluidInTank(int tank) { return tanks[tank].getFluid(); }
    @Override public int getTankCapacity(int tank) { return tanks[tank].getTankCapacity(0); }
    @Override public boolean isFluidValid(int tank, FluidStack stack) { return fillAllowed.getAsBoolean() && filter.test(stack) && tanks[tank].isFluidValid(0,stack); }
    @Override public int fill(FluidStack stack, FluidAction action) {
        if (stack.isEmpty() || !fillAllowed.getAsBoolean() || !filter.test(stack)) return 0;
        // Prefer the existing fluid, so unrelated empty slots remain available.
        for (ThermalFluidTank tank:tanks) if (!tank.getFluid().isEmpty()) {
            int filled=tank.fill(stack,action); if(filled>0) return filled;
        }
        for (ThermalFluidTank tank:tanks) if(tank.getFluid().isEmpty()) {
            int filled=tank.fill(stack,action); if(filled>0) return filled;
        }
        return 0;
    }
    @Override public FluidStack drain(FluidStack stack, FluidAction action) {
        if (!drainAllowed.getAsBoolean()) return FluidStack.EMPTY;
        for(ThermalFluidTank tank:tanks) { FluidStack got=tank.drain(stack,action); if(!got.isEmpty()) return got; }
        return FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int amount, FluidAction action) {
        if (!drainAllowed.getAsBoolean()) return FluidStack.EMPTY;
        for(ThermalFluidTank tank:tanks) { FluidStack got=tank.drain(amount,action); if(!got.isEmpty()) return got; }
        return FluidStack.EMPTY;
    }
}
