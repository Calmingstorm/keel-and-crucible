// Fabric port of GT's ranged item ingredient. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.recipe.ingredient;

import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class IntProviderIngredient implements CustomIngredient {

    public static final MapCodec<IntProviderIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Ingredient.CODEC.fieldOf("inner").forGetter(IntProviderIngredient::getInner),
            IntProvider.CODEC.fieldOf("count_provider").forGetter(IntProviderIngredient::getCountProvider),
            Codec.INT.optionalFieldOf("sampled_count", -1).forGetter(IntProviderIngredient::getSampledCount)
    ).apply(instance, IntProviderIngredient::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, IntProviderIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, IntProviderIngredient::getInner,
            ByteBufCodecs.fromCodecWithRegistries(IntProvider.CODEC), IntProviderIngredient::getCountProvider,
            ByteBufCodecs.VAR_INT, IntProviderIngredient::getSampledCount,
            IntProviderIngredient::new);

    private final Ingredient inner;
    private final IntProvider countProvider;
    private int sampledCount;

    private IntProviderIngredient(Ingredient inner, IntProvider countProvider, int sampledCount) {
        this.inner = inner;
        this.countProvider = countProvider;
        this.sampledCount = sampledCount;
    }

    public static IntProviderIngredient of(Ingredient inner, IntProvider countProvider) {
        if (countProvider.getMinValue() < 0) {
            throw new IllegalArgumentException("IntProviderIngredient must have a min value of at least 0.");
        }
        return new IntProviderIngredient(inner, countProvider, -1);
    }

    public static IntProviderIngredient of(ItemStack stack, IntProvider countProvider) {
        return of(Ingredient.of(stack), countProvider);
    }

    public Ingredient getInner() {
        return inner;
    }

    public IntProvider getCountProvider() {
        return countProvider;
    }

    public int getSampledCount() {
        return sampledCount;
    }

    public int rollSampledCount(RandomSource random) {
        if (sampledCount == -1) sampledCount = countProvider.sample(random);
        return sampledCount;
    }

    public void reset() {
        sampledCount = -1;
    }

    public IntProviderIngredient copy() {
        return new IntProviderIngredient(inner, countProvider, sampledCount);
    }

    public ItemStack getMaxSizeStack() {
        ItemStack[] stacks = inner.getItems();
        return stacks.length == 0 ? ItemStack.EMPTY : stacks[0].copyWithCount(countProvider.getMaxValue());
    }

    @Override
    public boolean test(ItemStack stack) {
        return inner.test(stack);
    }

    @Override
    public List<ItemStack> getMatchingStacks() {
        // Fabric treats an empty list as an empty ingredient. Supply unrolled representatives for display,
        // never sample here; count application belongs to the consuming GT recipe, not the predicate.
        return Arrays.stream(inner.getItems()).map(stack -> stack.copyWithCount(1)).toList();
    }

    @Override
    public boolean requiresTesting() {
        return true;
    }

    @Override
    public CustomIngredientSerializer<IntProviderIngredient> getSerializer() {
        return GTIngredientTypes.INT_PROVIDER_INGREDIENT;
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof IntProviderIngredient other && inner.equals(other.inner)
                && countProvider.getType() == other.countProvider.getType()
                && countProvider.getMinValue() == other.countProvider.getMinValue()
                && countProvider.getMaxValue() == other.countProvider.getMaxValue();
    }

    @Override
    public int hashCode() {
        return Objects.hash(countProvider.getType(), countProvider.getMinValue(), countProvider.getMaxValue());
    }
}
