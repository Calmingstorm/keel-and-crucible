package com.gregtechceu.gtceu.api.recipe.content;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import com.mojang.serialization.Codec;

public final class SerializerFluidIngredient implements IContentSerializer<SizedFluidIngredient> {

    public static final SerializerFluidIngredient INSTANCE = new SerializerFluidIngredient();

    private SerializerFluidIngredient() {}

    @Override
    public Codec<SizedFluidIngredient> codec() {
        return SizedFluidIngredient.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, SizedFluidIngredient> streamCodec() {
        return SizedFluidIngredient.STREAM_CODEC;
    }

    @Override
    public Class<SizedFluidIngredient> contentClass() {
        return SizedFluidIngredient.class;
    }

    @Override
    public SizedFluidIngredient of(Object value) {
        if (value instanceof SizedFluidIngredient sized) return sized;
        if (value instanceof FluidIngredient ingredient) {
            return new SizedFluidIngredient(ingredient, FluidType.BUCKET_VOLUME);
        }
        if (value instanceof FluidStack stack && !stack.isEmpty()) {
            var ingredient = stack.getComponentsPatch().isEmpty() ? FluidIngredient.of(stack.getFluid()) :
                    DataComponentFluidIngredient.of(true, stack);
            return new SizedFluidIngredient(ingredient, stack.getAmount());
        }
        throw new IllegalArgumentException("Not a fluid payload: " + value);
    }
}
