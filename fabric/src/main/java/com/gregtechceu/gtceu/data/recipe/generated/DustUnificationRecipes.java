package com.gregtechceu.gtceu.data.recipe.generated;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Native handcrafting dust-size conversions for the registered GT materials. */
public final class DustUnificationRecipes {

    private DustUnificationRecipes() {}

    public static List<RecipeHolder<?>> generate() {
        var recipes = new ArrayList<RecipeHolder<?>>();
        FabricRegistryBootstrap.MATERIALS.stream().filter(material -> "gtceu".equals(material.getModid()))
                .filter(material -> !material.hasFlag(Material.Flag.DISABLE_MATERIAL_RECIPES))
                .sorted(Comparator.comparing(Material::getResourceLocation)).forEach(material -> {
                    var dustPrefix = GTTagPrefixes.dust.get();
                    GTMaterialItems.getItem(dustPrefix, material).ifPresent(dust -> {
                        add(recipes, material, dustPrefix, dust.value().getDefaultInstance(), GTTagPrefixes.dustSmall.get(),
                                "small", 4, List.of(" X", "  "), List.of(" X ", "   ", "   "), List.of("XX", "XX"));
                        add(recipes, material, dustPrefix, dust.value().getDefaultInstance(), GTTagPrefixes.dustTiny.get(),
                                "tiny", 9, List.of("X ", "  "), List.of("X  ", "   ", "   "), List.of("XXX", "XXX", "XXX"));
                    });
                });
        return List.copyOf(recipes);
    }

    private static void add(List<RecipeHolder<?>> recipes, Material material, TagPrefix dustPrefix, ItemStack dust,
                            TagPrefix partPrefix, String size, int count,
                            List<String> split2, List<String> split3, List<String> join) {
        var part = GTMaterialItems.getItem(partPrefix, material);
        if (part.isEmpty()) return;
        var dustKey = Map.of('X', Ingredient.of(dustPrefix.getItemTags(material).getFirst()));
        var partKey = Map.of('X', Ingredient.of(partPrefix.getItemTags(material).getFirst()));
        var name = size + "_dust_";
        var id = material.getName();
        var result = new ItemStack(part.orElseThrow().value(), count);
        recipes.add(new RecipeHolder<>(FabricRegistryBootstrap.id("shaped/" + name + "disassembling_" + id),
                new StrictShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(dustKey, split2), result, false)));
        recipes.add(new RecipeHolder<>(FabricRegistryBootstrap.id("shaped/" + name + "disassembling_3x3_" + id),
                new StrictShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(dustKey, split3), result.copy(), false)));
        recipes.add(new RecipeHolder<>(FabricRegistryBootstrap.id("shaped/" + name + "assembling_" + id),
                new ShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(partKey, join), dust, false)));
    }

}
