package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/** The transient furnace-fuel recipe factory, independent of boiler machine execution and recipe reload. */
public final class BoilerFuelProxy {

    private BoilerFuelProxy() {}

    /**
     * Resolve the current 26.3 cooking-fuel component, as a furnace does. The caller supplies a live processing
     * context carrying its block, container, and the input as {@code neoforge:queried_stack}, not a fabricated
     * furnace context.
     * Results are not cached: providers can depend on the stack, level, random state, or current datapack.
     */
    public static @Nullable GTRecipe createRecipe(GTRecipeType type, ItemStack input, LootContext context) {
        boolean large = type == GTRecipeTypes.LARGE_BOILER_RECIPES;
        if (!large && type != GTRecipeTypes.STEAM_BOILER_RECIPES) {
            throw new IllegalArgumentException("Not a boiler recipe type: " + type);
        }
        if (input.isEmpty() || !FluidUtil.getFirstStackContained(input).isEmpty()) return null;

        int burnTime = ResolvableInt.getFromItem(input, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
        if (burnTime <= 0) return null;

        var single = input.copyWithCount(1);
        var ingredient = single.isComponentsPatchEmpty() ? Ingredient.of(single.getItem()) :
                DataComponentIngredient.of(true, single);
        int certainty = ChanceLogic.getMaxChancedValue();
        var io = new RecipeIO(Map.of(ItemRecipeCapability.CAP,
                List.of(new Content(new SizedIngredient(ingredient, 1), certainty, certainty))),
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var recipe = new GTRecipe(type, io, List.of(), new CompoundTag(), large ? burnTime / 4 : burnTime,
                new GTRecipeSerializer.RecipeParallels(1, 1, 1), type.getCategory(), -1, true);
        var itemId = BuiltInRegistries.ITEM.getKey(single.getItem());
        // As on main, the leading slash distinguishes a transient fuel recipe from pack entries.
        recipe.setId(GTCEu.id("/" + type.id.getPath() + "/" + itemId.toDebugFileName()));
        return recipe;
    }
}
