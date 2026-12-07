package brachy.modularui.fabric.storage;

import brachy.modularui.fabric.storage.IFluidHandler.FluidAction;

/** Single-tank fluid model; amounts and capacity are in millibuckets. */
public interface IFluidTank {

    /** The returned value must not be mutated; copy before changing it. */
    FluidStack getFluid();

    int getFluidAmount();

    int getCapacity();

    boolean isFluidValid(FluidStack stack);

    int fill(FluidStack resource, FluidAction action);

    FluidStack drain(FluidStack resource, FluidAction action);

    FluidStack drain(int maxDrain, FluidAction action);
}
