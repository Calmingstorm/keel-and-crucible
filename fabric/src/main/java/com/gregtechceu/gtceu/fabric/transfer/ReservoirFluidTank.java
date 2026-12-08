package com.gregtechceu.gtceu.fabric.transfer;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.compat.FluidStack;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

/** The reservoir hatch's drainable, periodically replenished buffer. The machine owns the refill timer. */
public final class ReservoirFluidTank extends CustomFluidTank {

    public static final int FLUID_AMOUNT = 2_000_000_000;

    private final NotifiableFluidTank trait;

    public ReservoirFluidTank(int capacity) {
        super(capacity);
        setFluid(water(capacity));
        trait = new NotifiableFluidTank(List.of(this), IO.IN, IO.BOTH);
    }

    public NotifiableFluidTank trait() {
        return trait;
    }

    private static FluidStack water(int amount) {
        return new FluidStack(FluidVariant.of(Fluids.WATER), amount);
    }

    @Override
    public boolean supportsFabricTransactions() {
        return true;
    }

    @Override
    protected boolean supportsFill() {
        return false;
    }

    public boolean isFull() {
        return getFluidAmount() >= getCapacity();
    }

    public void refillWater() {
        // This path ignores only external fill policy, not validation or the transaction guard.
        fillInternal(water(Integer.MAX_VALUE), FluidAction.EXECUTE);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        return new CompoundTag();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        // As on NeoForge, no transient reservoir contents are loaded.
    }
}
