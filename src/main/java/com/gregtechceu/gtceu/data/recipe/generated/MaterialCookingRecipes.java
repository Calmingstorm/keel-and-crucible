package com.gregtechceu.gtceu.data.recipe.generated;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import com.tterrag.registrate.util.entry.ItemProviderEntry;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;

final class MaterialCookingRecipes {

    private MaterialCookingRecipes() {}

    // Unlike machine recipes, a furnace caches its last match. Use registrations, not tag members or a
    // preferred unification stack. In particular, each ore block must match its own stone prefix.
    // GregTech registers an addon material's items under the addon's namespace, so the lookup itself is the
    // boundary: every entry in these tables is an item GregTech generated, whatever its namespace.
    private static Ingredient ownInput(TagPrefix prefix, Material material) {
        return Ingredient.of(Stream.of(GTMaterialItems.MATERIAL_ITEMS.get(prefix, material),
                GTMaterialBlocks.MATERIAL_BLOCKS.get(prefix, material))
                .filter(Objects::nonNull)
                .map(ItemProviderEntry::asItem).toArray(Item[]::new));
    }

    static void addSmelting(Consumer<FinishedRecipe> provider, String name, TagPrefix prefix, Material material,
                            ItemStack result) {
        Ingredient input = ownInput(prefix, material);
        if (!input.isEmpty()) VanillaRecipeHelper.addSmeltingRecipe(provider, name, input, result, 0.0f);
    }

    static void addSmeltingAndBlasting(Consumer<FinishedRecipe> provider, String name, TagPrefix prefix,
                                       Material material,
                                       ItemStack result, float xp) {
        Ingredient input = ownInput(prefix, material);
        if (input.isEmpty()) return;
        VanillaRecipeHelper.addSmeltingRecipe(provider, name, input, result, xp);
        VanillaRecipeHelper.addBlastingRecipe(provider, name, input, result, xp);
    }
}
