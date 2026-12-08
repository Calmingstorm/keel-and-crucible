// Fabric API adaption of the native GT custom ingredient serializers. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.api.recipe.ingredient.ExDataComponentIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntCircuitIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import com.mojang.serialization.MapCodec;

public final class GTIngredientTypes {

    public static final CustomIngredientSerializer<IntCircuitIngredient> INT_CIRCUIT_INGREDIENT =
            new Serializer<>("circuit", IntCircuitIngredient.CODEC, IntCircuitIngredient.STREAM_CODEC);
    public static final CustomIngredientSerializer<IntProviderIngredient> INT_PROVIDER_INGREDIENT =
            new Serializer<>("int_provider", IntProviderIngredient.CODEC, IntProviderIngredient.STREAM_CODEC);
    public static final CustomIngredientSerializer<FluidContainerIngredient> FLUID_CONTAINER_INGREDIENT =
            new Serializer<>("fluid_container", FluidContainerIngredient.CODEC, FluidContainerIngredient.STREAM_CODEC);
    public static final CustomIngredientSerializer<ExDataComponentIngredient> DATA_COMPONENT_INGREDIENT =
            new Serializer<>("components", ExDataComponentIngredient.CODEC, ExDataComponentIngredient.STREAM_CODEC);

    private GTIngredientTypes() {}

    public static void init() {
        // Match the native item ingredient family; Fabric dispatches these by ID, not registry holder.
        CustomIngredientSerializer.register(INT_CIRCUIT_INGREDIENT);
        CustomIngredientSerializer.register(INT_PROVIDER_INGREDIENT);
        CustomIngredientSerializer.register(FLUID_CONTAINER_INGREDIENT);
        CustomIngredientSerializer.register(DATA_COMPONENT_INGREDIENT);
    }

    private record Serializer<T extends CustomIngredient>(ResourceLocation getIdentifier, MapCodec<T> codec,
                                                               StreamCodec<RegistryFriendlyByteBuf, T> getPacketCodec)
            implements CustomIngredientSerializer<T> {

        private Serializer(String name, MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> packetCodec) {
            this(ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, name), codec, packetCodec);
        }

        @Override
        public MapCodec<T> getCodec(boolean allowEmpty) {
            return codec;
        }
    }
}
