package com.gregtechceu.gtceu.fabric.transfer;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.compat.FluidStack;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

/** Fabric storage counterpart of the native hatch's phantom lock. Machine/UI binding lives outside this adapter. */
public final class LockableFluidTank extends NotifiableFluidTank {

    private FluidStack lockedFluid = FluidStack.EMPTY;

    public LockableFluidTank(int slots, int capacity, IO io) {
        super(slots, capacity, io);
    }

    @Override
    protected boolean supportsFabricTransactions() {
        return true;
    }

    public boolean isLocked() {
        return !lockedFluid.isEmpty();
    }

    public FluidStack getLockedFluid() {
        return lockedFluid.copy();
    }

    public void setLocked(boolean locked) {
        setLocked(locked, getFluidInTank(0));
    }

    public void setLocked(boolean locked, FluidStack fluid) {
        if (isLocked() != locked) setLockedFluid(locked ? fluid : FluidStack.EMPTY);
    }

    /** Explicit phantom-slot write. An incompatible choice clears the lock rather than stranding tank contents. */
    public void setLockedFluid(FluidStack fluid) {
        if (Transaction.isOpen()) throw new IllegalStateException("Cannot edit the fluid lock during transfer");
        if (!fluid.isEmpty()) {
            for (int i = 0; i < getTanks(); i++) {
                var stored = getFluidInTank(i);
                if (!stored.isEmpty() && !FluidStack.isSameFluidSameComponents(stored, fluid)) {
                    fluid = FluidStack.EMPTY;
                    break;
                }
            }
        }

        // Write the normalized marker once. Do not mutate a tank getter or publish a transient/invalid lock.
        var marker = fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(1);
        if (FluidStack.isSameFluidSameComponents(lockedFluid, marker)) return;
        setFilter(stack -> marker.isEmpty() || FluidStack.isSameFluidSameComponents(stack, marker));
        lockedFluid = marker;
        onContentsChanged();
    }
}
