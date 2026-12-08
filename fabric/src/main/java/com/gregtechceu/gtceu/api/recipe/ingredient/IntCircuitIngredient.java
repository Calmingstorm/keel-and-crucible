package com.gregtechceu.gtceu.api.recipe.ingredient;

import com.gregtechceu.gtceu.common.item.ProgrammedCircuitItem;
import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import com.mojang.serialization.MapCodec;

import java.util.List;

/** Matches the native programmed circuit by item and configuration, not by count or unrelated components. */
public final class IntCircuitIngredient implements CustomIngredient {

    public static final MapCodec<IntCircuitIngredient> CODEC = ExtraCodecs.intRange(0, ProgrammedCircuitItem.MAX_CONFIGURATION)
            .fieldOf("configuration").xmap(IntCircuitIngredient::new, ingredient -> ingredient.configuration);
    public static final StreamCodec<RegistryFriendlyByteBuf, IntCircuitIngredient> STREAM_CODEC = ByteBufCodecs.VAR_INT
            .map(IntCircuitIngredient::new, ingredient -> ingredient.configuration).cast();

    private final int configuration;

    private IntCircuitIngredient(int configuration) {
        if (!ProgrammedCircuitItem.isConfigurationValid(configuration)) {
            throw new IllegalArgumentException("Circuit configuration out of range: " + configuration);
        }
        this.configuration = configuration;
    }

    public static Ingredient circuit(int configuration) {
        return new IntCircuitIngredient(configuration).toVanilla();
    }

    @Override
    public boolean test(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ProgrammedCircuitItem.ENTRY.get()) &&
                ProgrammedCircuitItem.configuration(stack) == configuration;
    }

    @Override
    public List<ItemStack> getMatchingStacks() {
        return List.of(ProgrammedCircuitItem.stack(configuration));
    }

    @Override
    public boolean requiresTesting() {
        return true;
    }

    @Override
    public CustomIngredientSerializer<?> getSerializer() {
        return GTIngredientTypes.INT_CIRCUIT_INGREDIENT;
    }
}
