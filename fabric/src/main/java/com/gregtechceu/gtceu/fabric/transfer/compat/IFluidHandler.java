package com.gregtechceu.gtceu.fabric.transfer.compat;

/** Legacy-shaped contract used only by the projected K&C methods. */
public interface IFluidHandler {
    enum FluidAction {
        EXECUTE, SIMULATE;

        public boolean execute() { return this == EXECUTE; }
    }

    int getTanks();
    FluidStack getFluidInTank(int tank);
    int getTankCapacity(int tank);
    boolean isFluidValid(int tank, FluidStack stack);
    int fill(FluidStack stack, FluidAction action);
    FluidStack drain(FluidStack stack, FluidAction action);
    FluidStack drain(int maxDrain, FluidAction action);
}
