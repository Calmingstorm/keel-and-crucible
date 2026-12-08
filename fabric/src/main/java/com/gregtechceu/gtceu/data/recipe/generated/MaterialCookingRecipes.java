package com.gregtechceu.gtceu.data.recipe.generated;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmeltingRecipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Dependency-closed part of the native dust and raw-ore vanilla cooking generators. */
public final class MaterialCookingRecipes {

    private MaterialCookingRecipes() {}

    public static List<RecipeHolder<?>> generate() {
        List<RecipeHolder<?>> recipes = new ArrayList<>();
        FabricRegistryBootstrap.MATERIALS.stream().sorted(Comparator.comparing(Material::getResourceLocation))
                .filter(material -> material.hasIngotProperty()
                        && !material.hasFlag(Material.Flag.DISABLE_MATERIAL_RECIPES)
                        && !material.hasFlag(Material.Flag.FLAMMABLE)
                        && !material.hasFlag(Material.Flag.NO_SMELTING)
                        // Known normal-smelting native slice only. Other base materials require explicit rule admission.
                        && (!GTFabric.MOD_ID.equals(material.getModid()) || material.hasRawOreProperty()))
                .forEach(material -> {
                    add(recipes, GTTagPrefixes.dust.get(), material, "smelt_dust_" + material.getName() + "_to_ingot", false, 0);
                    if (material.hasRawOreProperty() && !material.hasFlag(Material.Flag.NO_ORE_SMELTING)) {
                        add(recipes, GTTagPrefixes.rawOre.get(), material,
                                "smelt_raw_" + material.getName() + "_ore_to_ingot", true, 0.7F);
                    }
                });
        return List.copyOf(recipes);
    }

    private static void add(List<RecipeHolder<?>> recipes, TagPrefix prefix, Material material,
                            String name, boolean blasting, float xp) {
        // Do not consult live tags, unification preference, or an input's namespace. These are GT registrations.
        var input = GTMaterialItems.getItem(prefix, material);
        var output = GTMaterialItems.getItem(GTTagPrefixes.ingot.get(), material);
        if (input.isEmpty() || output.isEmpty()) return;
        if (!GTFabric.MOD_ID.equals(material.getModid())) name = material.getModid() + "/" + name;
        var ingredient = Ingredient.of(input.orElseThrow().value());
        var result = output.orElseThrow().value().getDefaultInstance();
        recipes.add(new RecipeHolder<>(id("smelting/", name),
                new SmeltingRecipe("", CookingBookCategory.MISC, ingredient, result, xp, 200)));
        if (blasting) {
            recipes.add(new RecipeHolder<>(id("blasting/", name),
                    new BlastingRecipe("", CookingBookCategory.MISC, ingredient, result.copy(), xp, 200)));
        }
    }

    private static ResourceLocation id(String directory, String name) {
        return FabricRegistryBootstrap.id(directory + name);
    }
}
