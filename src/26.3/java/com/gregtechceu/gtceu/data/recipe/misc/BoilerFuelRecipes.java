package com.gregtechceu.gtceu.data.recipe.misc;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer.RecipeParallels;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.RecipeIO;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.materials.SimpleCompoundFluids;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.gregtechceu.gtceu.common.data.GTRecipeTypes.LARGE_BOILER_RECIPES;
import static com.gregtechceu.gtceu.common.data.GTRecipeTypes.STEAM_BOILER_RECIPES;

/** Native datapack recipes for boiler fluid fuels. Furnace fuels are not fluid recipes. */
public final class BoilerFuelRecipes {

    private static final RecipeParallels DEFAULT_PARALLELS = new RecipeParallels(1, 1, 1);

    private BoilerFuelRecipes() {}

    public static void generate(RecipeOutput output) {
        HolderGetter<Fluid> fluids = output.lookup(Registries.FLUID);
        Map<ResourceKey<Recipe<?>>, GTRecipe> recipes = new LinkedHashMap<>();
        var creosote = ingredient(fluids, SimpleCompoundFluids.Creosote, 250);
        addSmall(recipes, "minecraft_lava", ingredient(fluids, Fluids.LAVA, 100), 900);
        addSmall(recipes, "gtceu_creosote", creosote, 350);

        // On 35b1af9b5 the dynamic pack replaces the earlier 87-tick child at this same ID.
        // Resolve that overwrite before passing the final, unique keys to the native provider.
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_creosote", creosote, 35);
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_biomass", ingredient(fluids, SimpleCompoundFluids.Biomass, 40), 85);
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_oil", ingredient(fluids, SimpleCompoundFluids.Oil, 200), 50);
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_heavy_oil", ingredient(fluids, SimpleCompoundFluids.HeavyOil, 32), 50);
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_sulfuric_heavy_fuel",
                ingredient(fluids, SimpleCompoundFluids.SulfuricHeavyFuel, 32), 50);
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_heavy_fuel", ingredient(fluids, SimpleCompoundFluids.HeavyFuel, 16), 90);
        add(recipes, LARGE_BOILER_RECIPES, "gtceu_fish_oil", ingredient(fluids, SimpleCompoundFluids.FishOil, 160), 50);

        recipes.forEach((id, recipe) -> output.accept(id, recipe, null));
    }

    private static void addSmall(Map<ResourceKey<Recipe<?>>, GTRecipe> recipes, String name, SizedFluidIngredient fuel,
                                 int duration) {
        int childDuration = duration / 4;
        if (childDuration > 0) {
            add(recipes, LARGE_BOILER_RECIPES, name, fuel, childDuration);
        }
        add(recipes, STEAM_BOILER_RECIPES, name, fuel, duration);
    }

    private static void add(Map<ResourceKey<Recipe<?>>, GTRecipe> recipes, GTRecipeType type, String name,
                            SizedFluidIngredient fuel, int duration) {
        int guaranteed = ChanceLogic.getMaxChancedValue();
        var input = new Content(fuel, guaranteed, guaranteed);
        var io = new RecipeIO(Map.of(FluidRecipeCapability.CAP, List.of(input)), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of(), Map.of());
        var key = ResourceKey.create(Registries.RECIPE, GTCEu.id(type.id.getPath() + "/" + name));
        recipes.put(key, new GTRecipe(type, io, List.of(), new CompoundTag(), duration, DEFAULT_PARALLELS,
                type.getCategory(), -1, true));
    }

    private static SizedFluidIngredient ingredient(HolderGetter<Fluid> fluids, MaterialRegistryEntry material, int amount) {
        Fluid fluid = Objects.requireNonNull(material.get().getFluid(),
                () -> "Missing boiler fuel fluid for " + material.getId());
        return ingredient(fluids, fluid, amount);
    }

    private static SizedFluidIngredient ingredient(HolderGetter<Fluid> fluids, Fluid fluid, int amount) {
        // Pinned inputFluids(FluidStack) matches the common fluid tag, not just the source fluid.
        var fluidId = BuiltInRegistries.FLUID.getKey(fluid);
        TagKey<Fluid> fuelTag = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", fluidId.getPath()));
        return new SizedFluidIngredient(FluidIngredient.of(fluids.getOrThrow(fuelTag)), amount);
    }
}
