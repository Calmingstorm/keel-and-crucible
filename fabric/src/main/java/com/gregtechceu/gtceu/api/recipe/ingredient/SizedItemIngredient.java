package com.gregtechceu.gtceu.api.recipe.ingredient;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/** A Fabric ingredient plus the required count, using the native GT nested JSON content shape. */
public record SizedItemIngredient(Ingredient ingredient, int count) {

    public static final Codec<SizedItemIngredient> NESTED_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(SizedItemIngredient::ingredient),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("count")
                    .xmap(count -> count.orElse(1), Optional::of).forGetter(SizedItemIngredient::count)
    ).apply(instance, SizedItemIngredient::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SizedItemIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, SizedItemIngredient::ingredient,
            ByteBufCodecs.VAR_INT, SizedItemIngredient::count,
            SizedItemIngredient::new);

    public SizedItemIngredient {
        Objects.requireNonNull(ingredient, "ingredient");
        if (count <= 0) throw new IllegalArgumentException("Size must be positive");
    }

    public static SizedItemIngredient of(ItemLike item, int count) {
        return new SizedItemIngredient(Ingredient.of(item), count);
    }

    public static SizedItemIngredient of(TagKey<Item> tag, int count) {
        return new SizedItemIngredient(Ingredient.of(tag), count);
    }

    public boolean test(ItemStack stack) {
        return ingredient.test(stack) && stack.getCount() >= count;
    }

    public ItemStack[] getItems() {
        return Arrays.stream(ingredient.getItems()).map(stack -> stack.copyWithCount(count)).toArray(ItemStack[]::new);
    }
}
