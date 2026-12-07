package brachy.modularui.fabric.storage;

import java.util.Objects;
import java.util.function.Predicate;

/** In-memory single tank. Simulation returns the same result without changing contents. */
public class FluidTank implements IFluidHandler, IFluidTank {

    private final int capacity;
    private final Predicate<FluidStack> validator;
    private FluidStack fluid = FluidStack.EMPTY;

    public FluidTank(int capacity) {
        this(capacity, stack -> true);
    }

    public FluidTank(int capacity, Predicate<FluidStack> validator) {
        if (capacity < 0) throw new IllegalArgumentException("Negative tank capacity: " + capacity);
        this.capacity = capacity;
        this.validator = Objects.requireNonNull(validator);
    }

    @Override
    public FluidStack getFluid() {
        return fluid.copy();
    }

    @Override
    public int getFluidAmount() {
        return fluid.getAmount();
    }

    @Override
    public int getCapacity() {
        return capacity;
    }

    @Override
    public boolean isFluidValid(FluidStack stack) {
        return validator.test(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !isFluidValid(resource)) return 0;
        if (!fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid, resource)) return 0;
        int filled = Math.min(capacity - fluid.getAmount(), resource.getAmount());
        if (filled > 0 && action.execute()) {
            fluid = resource.copyWithAmount(fluid.getAmount() + filled);
            onContentsChanged();
        }
        return filled;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !FluidStack.isSameFluidSameComponents(resource, fluid)) return FluidStack.EMPTY;
        return drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        int drained = Math.min(maxDrain, fluid.getAmount());
        if (drained <= 0) return FluidStack.EMPTY;
        FluidStack result = fluid.copyWithAmount(drained);
        if (action.execute()) {
            fluid = fluid.copyWithAmount(fluid.getAmount() - drained);
            onContentsChanged();
        }
        return result;
    }

    protected void onContentsChanged() {}

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        Objects.checkIndex(tank, getTanks());
        return getFluid();
    }

    @Override
    public int getTankCapacity(int tank) {
        Objects.checkIndex(tank, getTanks());
        return getCapacity();
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        Objects.checkIndex(tank, getTanks());
        return isFluidValid(stack);
    }
}
