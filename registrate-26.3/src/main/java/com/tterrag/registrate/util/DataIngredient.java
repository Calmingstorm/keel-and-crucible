package com.tterrag.registrate.util;

import com.tterrag.registrate.providers.generators.RegistrateRecipeProvider;
import com.tterrag.registrate.util.nullness.NonNullSupplier;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.Arrays;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Datagen-only metadata for a real recipe {@link Ingredient}, with a stable name
 * and a recipe unlock criterion. Pass {@link #toVanilla()} to vanilla builders.
 */
public final class DataIngredient {

    private final Ingredient parent;
    private final Identifier id;
    private final Function<RegistrateRecipeProvider, Criterion<InventoryChangeTrigger.TriggerInstance>> criteriaFactory;

    private DataIngredient(Ingredient parent, ItemLike item) {
        this.parent = parent;
        this.id = BuiltInRegistries.ITEM.getKey(item.asItem());
        this.criteriaFactory = prov -> prov.has(item);
    }
    
    private DataIngredient(Ingredient parent, TagKey<Item> tag) {
        this.parent = parent;
        this.id = tag.location();
        this.criteriaFactory = prov -> prov.has(tag);
    }
    
    private DataIngredient(Ingredient parent, Identifier id, ItemPredicate... predicates) {
        this.parent = parent;
        this.id = id;
        this.criteriaFactory = prov -> RegistrateRecipeProvider.inventoryTrigger(predicates);
    }

    public Criterion<InventoryChangeTrigger.TriggerInstance> getCriterion(RegistrateRecipeProvider prov) {
        return criteriaFactory.apply(prov);
    }

    public Identifier getId() {
        return id;
    }

    @SafeVarargs
    public static <T extends ItemLike> DataIngredient items(NonNullSupplier<? extends T> first, NonNullSupplier<? extends T>... others) {
        T primary = first.get();
        return ingredient(Ingredient.of(Stream.concat(Stream.of(primary), Arrays.stream(others).map(NonNullSupplier::get))), primary);
    }

    @SafeVarargs
    public static <T extends ItemLike> DataIngredient items(T first, T... others) {
        return ingredient(Ingredient.of(Stream.concat(Stream.of(first), Arrays.stream(others))), first);
    }

    public static DataIngredient tag(HolderSet.Named<Item> tag) {
        return ingredient(Ingredient.of(tag), tag.key());
    }

    /** Resolves the tag through the active recipe bootstrap, not the runtime registry. */
    public static DataIngredient tag(RegistrateRecipeProvider provider, TagKey<Item> tag) {
        return ingredient(provider.tag(tag), tag);
    }
    
    public static DataIngredient ingredient(Ingredient parent, ItemLike required) {
        return new DataIngredient(parent, required);
    }
    
    public static DataIngredient ingredient(Ingredient parent, TagKey<Item> required) {
        return new DataIngredient(parent, required);
    }
    
    public static DataIngredient ingredient(Ingredient parent, Identifier id, ItemPredicate... criteria) {
        return new DataIngredient(parent, id, criteria);
    }

    public Ingredient toVanilla() {
        return parent;
    }
}
