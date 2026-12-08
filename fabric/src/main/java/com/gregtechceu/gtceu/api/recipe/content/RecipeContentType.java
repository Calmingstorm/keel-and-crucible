package com.gregtechceu.gtceu.api.recipe.content;

import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderFluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedFluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.common.valueprovider.ModifiedIntProvider;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import com.mojang.serialization.Codec;

import java.util.function.BiFunction;
import java.util.function.UnaryOperator;

/** The serialized and copyable payload of a recipe capability, independent of machine handlers. */
public final class RecipeContentType<T> {

    public static final RecipeContentType<SizedItemIngredient> ITEM = new RecipeContentType<>(
            SerializerIngredient.INSTANCE,
            value -> value.ingredient().getCustomIngredient() instanceof IntProviderIngredient ranged
                    ? new SizedItemIngredient(ranged.copy().toVanilla(), value.count()) : value,
            (value, modifier) -> value.ingredient().getCustomIngredient() instanceof IntProviderIngredient ranged
                    ? new SizedItemIngredient(IntProviderIngredient.of(ranged.getInner(),
                            ModifiedIntProvider.of(ranged.getCountProvider(), modifier)).toVanilla(), value.count())
                    : new SizedItemIngredient(value.ingredient(), modifier.apply(value.count())));

    public static final RecipeContentType<EnergyStack> EU = new RecipeContentType<>(SerializerEnergyStack.INSTANCE,
            UnaryOperator.identity(), (value, modifier) -> value.withVoltage(modifier.apply(value.voltage())));

    public static final RecipeContentType<SizedFluidIngredient> FLUID = new RecipeContentType<>(
            SerializerFluidIngredient.INSTANCE, SizedFluidIngredient::copy, (value, modifier) -> {
                if (value.ingredient() instanceof IntProviderFluidIngredient ranged) {
                    var provider = ModifiedIntProvider.of(ranged.countProvider(), modifier);
                    return new SizedFluidIngredient(new IntProviderFluidIngredient(ranged.inner().copy(), provider, -1),
                            provider.getMaxValue());
                }
                return new SizedFluidIngredient(value.ingredient().copy(), modifier.apply(value.amount()));
            });

    private final IContentSerializer<T> serializer;
    private final UnaryOperator<T> copier;
    private final BiFunction<T, ContentModifier, T> modifier;

    public RecipeContentType(IContentSerializer<T> serializer, UnaryOperator<T> copier,
                             BiFunction<T, ContentModifier, T> modifier) {
        this.serializer = serializer;
        this.copier = copier;
        this.modifier = modifier;
    }

    public Codec<T> ingredientCodec() {
        return serializer.codec();
    }

    public Codec<Content> codec() {
        return Content.codec(this);
    }

    public StreamCodec<RegistryFriendlyByteBuf, Content> streamCodec() {
        return StreamCodec.of(serializer::toNetworkContent, serializer::fromNetworkContent);
    }

    public T of(Object value) {
        return serializer.of(value);
    }

    public T copyContent(Object value) {
        return copier.apply(serializer.contentClass().cast(value));
    }

    public T copyContent(Object value, ContentModifier change) {
        return modifier.apply(serializer.contentClass().cast(value), change);
    }
}
