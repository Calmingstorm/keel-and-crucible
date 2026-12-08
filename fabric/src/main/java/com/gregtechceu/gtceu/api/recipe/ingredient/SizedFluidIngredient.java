package com.gregtechceu.gtceu.api.recipe.ingredient;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/** Serialized amounts are native millibuckets; storage boundaries take Fabric Transfer droplets. */
public record SizedFluidIngredient(FluidIngredient ingredient, int amount) {

    private static final int MILLIBUCKETS_PER_BUCKET = 1000;

    public static final Codec<SizedFluidIngredient> NESTED_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FluidIngredient.CODEC.fieldOf("ingredient").forGetter(SizedFluidIngredient::ingredient),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("amount")
                    .xmap(amount -> amount.orElse(MILLIBUCKETS_PER_BUCKET), Optional::of).forGetter(SizedFluidIngredient::amount)
    ).apply(instance, SizedFluidIngredient::new));

    // Both Fabric peers use the same codec including tag identity, not NeoForge's fluid-ingredient packet registry.
    public static final StreamCodec<RegistryFriendlyByteBuf, SizedFluidIngredient> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(NESTED_CODEC);

    public SizedFluidIngredient {
        Objects.requireNonNull(ingredient, "ingredient");
        if (amount <= 0) throw new IllegalArgumentException("Fluid amount must be positive");
    }

    public long droplets() {
        return amount * (FluidConstants.BUCKET / MILLIBUCKETS_PER_BUCKET);
    }

    public boolean test(FluidVariant variant, long availableDroplets) {
        return availableDroplets >= droplets() && ingredient.test(variant);
    }

    public SizedFluidIngredient copy() {
        return new SizedFluidIngredient(ingredient.copy(), amount);
    }
}
