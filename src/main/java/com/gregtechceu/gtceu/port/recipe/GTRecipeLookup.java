package com.gregtechceu.gtceu.port.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Native GT holders grouped by their parent recipe type for one committed server generation. */
public final class GTRecipeLookup {

    private final Map<GTRecipeType, List<RecipeHolder<GTRecipe>>> byType;

    GTRecipeLookup(Collection<RecipeHolder<?>> registered) {
        var groups = new IdentityHashMap<GTRecipeType, List<RecipeHolder<GTRecipe>>>();
        for (var holder : registered) {
            if (!(holder.value() instanceof GTRecipe recipe)) continue;
            // As on main, the manager's holder is the source of the GT recipe's ID.
            recipe.setId(holder.id().identifier());
            groups.computeIfAbsent(recipe.getType(), ignored -> new ArrayList<>()).add(asGT(holder));
        }
        groups.replaceAll((type, recipes) -> List.copyOf(recipes));
        byType = groups;
    }

    // The value was checked above. Keep the original holder, not a reframed copy.
    @SuppressWarnings("unchecked")
    private static RecipeHolder<GTRecipe> asGT(RecipeHolder<?> holder) {
        return (RecipeHolder<GTRecipe>) holder;
    }

    /** Parent-type recipes in native registration order, including ones this matcher cannot handle. */
    public List<RecipeHolder<GTRecipe>> registered(GTRecipeType type) {
        return byType.getOrDefault(type, List.of());
    }

    /**
     * Matches the bounded single-item ordinary input of the first Compressor/Extractor recipes.
     * The native sized ingredient handles both stack identity and amount. Tick inputs are not
     * ordinary inputs; any energy or other tick requirements, duration, conditions and outputs
     * remain on the returned recipe. This is candidate lookup, not a machine start check.
     */
    public List<RecipeHolder<GTRecipe>> matchingItemInput(GTRecipeType type, ItemStack stack) {
        if (stack.isEmpty()) return List.of();
        return registered(type).stream().filter(holder -> {
            var inputs = holder.value().inputs;
            var items = inputs.get(ItemRecipeCapability.CAP);
            return inputs.size() == 1 && items != null && items.size() == 1
                    && ItemRecipeCapability.CAP.of(items.getFirst().content()).test(stack);
        }).toList();
    }
}
