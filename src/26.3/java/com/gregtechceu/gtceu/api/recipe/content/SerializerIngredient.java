package com.gregtechceu.gtceu.api.recipe.content;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import com.mojang.serialization.Codec;

public final class SerializerIngredient implements IContentSerializer<SizedIngredient> {

    public static final SerializerIngredient INSTANCE = new SerializerIngredient();

    private SerializerIngredient() {}

    @Override
    public Codec<SizedIngredient> codec() {
        return SizedIngredient.NESTED_CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, SizedIngredient> streamCodec() {
        return SizedIngredient.STREAM_CODEC;
    }

    @Override
    public Class<SizedIngredient> contentClass() {
        return SizedIngredient.class;
    }

    @Override
    public SizedIngredient of(Object value) {
        if (value instanceof SizedIngredient sized) return sized;
        if (value instanceof Ingredient ingredient) return new SizedIngredient(ingredient, 1);
        if (value instanceof ItemStack stack && !stack.isEmpty()) {
            var ingredient = stack.getComponentsPatch().isEmpty() ? Ingredient.of(stack.getItem()) :
                    DataComponentIngredient.of(true, stack);
            return new SizedIngredient(ingredient, stack.getCount());
        }
        if (value instanceof ItemLike item) return SizedIngredient.of(item, 1);
        if (value instanceof TagKey<?> tag) {
            var itemTag = tag.cast(Registries.ITEM).orElseThrow(() ->
                    new IllegalArgumentException("Not an item tag: " + tag));
            return new SizedIngredient(Ingredient.of(BuiltInRegistries.ITEM.getOrThrow(itemTag)), 1);
        }
        throw new IllegalArgumentException("Not an item payload: " + value);
    }
}
