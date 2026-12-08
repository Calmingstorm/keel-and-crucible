package com.gregtechceu.gtceu.fabric.transfer.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Objects;

/** Mutable whole-mB compatibility envelope. Tanks never expose an owned envelope. */
public final class FluidStack {
    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, DataComponentPatch.EMPTY, 0);
    static final Codec<FluidStack> CODEC = RecordCodecBuilder.create(fields -> fields.group(
            BuiltInRegistries.FLUID.byNameCodec().fieldOf("id").forGetter(s -> s.fluid),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(s -> s.components),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("amount").forGetter(FluidStack::getAmount)
    ).apply(fields, FluidStack::new));

    private final Fluid fluid;
    private DataComponentPatch components;
    private int amount;

    public FluidStack(Fluid fluid, DataComponentPatch components, int amount) {
        this.fluid = Objects.requireNonNull(fluid);
        this.components = Objects.requireNonNull(components);
        setAmount(amount);
    }

    public FluidStack(FluidVariant variant, int amount) { this(variant.getFluid(), variant.getComponents(), amount); }
    public FluidStack(Fluid fluid, int amount) { this(fluid, DataComponentPatch.EMPTY, amount); }

    public boolean isEmpty() { return fluid == Fluids.EMPTY || amount == 0; }
    public int getAmount() { return isEmpty() ? 0 : amount; }
    public Fluid getFluid() { return isEmpty() ? Fluids.EMPTY : fluid; }

    public FluidVariant variant() {
        if (isEmpty()) return FluidVariant.blank();
        FluidVariant variant = FluidVariant.of(fluid, components);
        if (variant.getFluid() != fluid) throw new IllegalStateException("non-canonical fluid has no exact Fabric variant");
        return variant;
    }

    public void setAmount(int value) { this.amount = fluid == Fluids.EMPTY ? 0 : Math.max(0, value); }
    public void setComponents(DataComponentPatch value) {
        if (fluid != Fluids.EMPTY) this.components = Objects.requireNonNull(value);
    }

    public void shrink(int delta) { setAmount(Math.subtractExact(amount, delta)); }
    public void grow(int delta) { setAmount(Math.addExact(amount, delta)); }

    public FluidStack copy() { return copyWithAmount(getAmount()); }
    public FluidStack copyWithAmount(int newAmount) {
        // Exhausted requests retain their identity for canonical drainInternal's result calculation.
        return fluid == Fluids.EMPTY ? EMPTY : new FluidStack(fluid, components, newAmount);
    }

    public static boolean isSameFluidSameComponents(FluidStack a, FluidStack b) {
        return a.fluid == b.fluid && a.components.equals(b.components);
    }
}
