// Fabric port of GT's data component ingredient. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.recipe.ingredient;

import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.HolderSetCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record ExDataComponentIngredient(HolderSet<Item> items, DataComponentPredicate components, boolean isStrict)
        implements CustomIngredient {

    public static final MapCodec<ExDataComponentIngredient> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            HolderSetCodec.create(Registries.ITEM, BuiltInRegistries.ITEM.holderByNameCodec(), false)
                    .fieldOf("items").forGetter(ExDataComponentIngredient::items),
            DataComponentPredicate.CODEC.fieldOf("components").forGetter(ExDataComponentIngredient::components),
            Codec.BOOL.optionalFieldOf("strict", false).forGetter(ExDataComponentIngredient::isStrict)
    ).apply(builder, ExDataComponentIngredient::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ExDataComponentIngredient> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.holderSet(Registries.ITEM), ExDataComponentIngredient::items,
            DataComponentPredicate.STREAM_CODEC, ExDataComponentIngredient::components,
            ByteBufCodecs.BOOL, ExDataComponentIngredient::isStrict,
            ExDataComponentIngredient::new);

    @Override
    public boolean test(ItemStack stack) {
        if (stack.isEmpty() || !items.contains(stack.getItemHolder())) return false;
        if (!isStrict) return components.test(stack);
        // Recreate the stack with this item's defaults and the predicate's patch. Extra components fail.
        return ItemStack.isSameItemSameComponents(stack, new ItemStack(stack.getItemHolder(), 1, components.asPatch()));
    }

    @Override
    public List<ItemStack> getMatchingStacks() {
        // Read the live holder set, never keep a second cache in the predicate.
        var patch = components.asPatch();
        return items.stream().map(item -> new ItemStack(item, 1, patch)).toList();
    }

    @Override
    public boolean requiresTesting() {
        return true;
    }

    @Override
    public CustomIngredientSerializer<ExDataComponentIngredient> getSerializer() {
        return GTIngredientTypes.DATA_COMPONENT_INGREDIENT;
    }

    public static Ingredient of(boolean strict, DataComponentMap map, HolderSet<Item> items) {
        return of(strict, DataComponentPredicate.allOf(map), items);
    }

    public static Ingredient of(boolean strict, DataComponentPredicate predicate, TagKey<Item> tag) {
        return of(strict, predicate, BuiltInRegistries.ITEM.getOrCreateTag(tag));
    }

    public static Ingredient of(boolean strict, DataComponentPredicate predicate, HolderSet<Item> items) {
        return new ExDataComponentIngredient(items, predicate, strict).toVanilla();
    }
}
