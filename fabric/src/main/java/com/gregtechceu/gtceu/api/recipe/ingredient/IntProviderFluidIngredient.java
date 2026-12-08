package com.gregtechceu.gtceu.api.recipe.ingredient;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.stream.Stream;

/** Native gtceu:int_provider fluid predicate. Roll on a per-operation copy, never on a recipe template. */
public final class IntProviderFluidIngredient implements FluidIngredient {

    public static final MapCodec<IntProviderFluidIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            FluidIngredient.CODEC.fieldOf("inner").forGetter(IntProviderFluidIngredient::inner),
            IntProvider.CODEC.fieldOf("count_provider").forGetter(IntProviderFluidIngredient::countProvider),
            Codec.INT.optionalFieldOf("sampled_count", -1).forGetter(IntProviderFluidIngredient::sampledCount)
    ).apply(instance, IntProviderFluidIngredient::new));

    private final FluidIngredient inner;
    private final IntProvider countProvider;
    private int sampledCount;

    public IntProviderFluidIngredient(FluidIngredient inner, IntProvider countProvider, int sampledCount) {
        this.inner = inner;
        this.countProvider = countProvider;
        this.sampledCount = sampledCount;
    }

    public FluidIngredient inner() {
        return inner;
    }

    public IntProvider countProvider() {
        return countProvider;
    }

    public int sampledCount() {
        return sampledCount;
    }

    public int rollSampledCount(RandomSource random) {
        if (sampledCount == -1) sampledCount = countProvider.sample(random);
        return sampledCount;
    }

    public void reset() {
        sampledCount = -1;
    }

    public SizedFluidIngredient collapse(RandomSource random) {
        return new SizedFluidIngredient(inner, rollSampledCount(random));
    }

    @Override
    public IntProviderFluidIngredient copy() {
        return new IntProviderFluidIngredient(inner.copy(), countProvider, sampledCount);
    }

    @Override
    public boolean test(FluidVariant variant) {
        return inner.test(variant);
    }

    @Override
    public Stream<FluidVariant> variants() {
        // Representatives only. Querying them does not roll a recipe or mutate its template.
        return inner.variants();
    }
}
