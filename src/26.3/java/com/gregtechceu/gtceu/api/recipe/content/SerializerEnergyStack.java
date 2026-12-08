package com.gregtechceu.gtceu.api.recipe.content;

import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import com.mojang.serialization.Codec;

public final class SerializerEnergyStack implements IContentSerializer<EnergyStack> {

    public static final SerializerEnergyStack INSTANCE = new SerializerEnergyStack();

    private SerializerEnergyStack() {}

    @Override
    public Codec<EnergyStack> codec() {
        return EnergyStack.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, EnergyStack> streamCodec() {
        return EnergyStack.STREAM_CODEC.cast();
    }

    @Override
    public Class<EnergyStack> contentClass() {
        return EnergyStack.class;
    }

    @Override
    public EnergyStack of(Object value) {
        if (value instanceof EnergyStack stack) return stack;
        if (value instanceof Number number) return new EnergyStack(number.longValue());
        if (value instanceof CharSequence text) return new EnergyStack(Long.parseLong(text.toString()));
        throw new IllegalArgumentException("Not an EU payload: " + value);
    }
}
