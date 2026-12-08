package com.gregtechceu.gtceu.api.recipe.content;

import com.gregtechceu.gtceu.api.recipe.ingredient.SizedFluidIngredient;

import net.minecraft.network.RegistryFriendlyByteBuf;

import com.mojang.serialization.Codec;

public final class SerializerFluidIngredient implements IContentSerializer<SizedFluidIngredient> {

    public static final SerializerFluidIngredient INSTANCE = new SerializerFluidIngredient();

    private SerializerFluidIngredient() {}

    @Override
    public void toNetwork(RegistryFriendlyByteBuf buf, SizedFluidIngredient value) {
        SizedFluidIngredient.STREAM_CODEC.encode(buf, value);
    }

    @Override
    public SizedFluidIngredient fromNetwork(RegistryFriendlyByteBuf buf) {
        return SizedFluidIngredient.STREAM_CODEC.decode(buf);
    }

    @Override
    public SizedFluidIngredient of(Object value) {
        return SizedFluidIngredient.class.cast(value).copy();
    }

    @Override
    public SizedFluidIngredient defaultValue() {
        throw new UnsupportedOperationException("A fluid recipe content needs a nonempty ingredient");
    }

    @Override
    public Class<SizedFluidIngredient> contentClass() {
        return SizedFluidIngredient.class;
    }

    @Override
    public Codec<SizedFluidIngredient> codec() {
        return SizedFluidIngredient.NESTED_CODEC;
    }
}
