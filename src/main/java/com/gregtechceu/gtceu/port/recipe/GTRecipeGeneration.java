package com.gregtechceu.gtceu.port.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer.RecipeParallels;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.RecipeIO;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.port.NeoForgePort;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import java.util.List;
import java.util.Map;

/** Dependency-closed recipe branches from main, built against the attempted load's registries. */
final class GTRecipeGeneration {

    private GTRecipeGeneration() {}

    static void generate(GTRecipePack.Generate generation) {
        var items = generation.registries().lookupOrThrow(Registries.ITEM);

        // WoodMachineRecipes, rubber entry's normal shaped sign branch.
        var rods = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "rods/wooden"));
        var planks = items.getOrThrow(ResourceKey.create(Registries.ITEM, NeoForgePort.id("rubber_planks")));
        var sign = items.getOrThrow(ResourceKey.create(Registries.ITEM, NeoForgePort.id("rubber_sign")));
        generation.add(GTRecipePack.RUBBER_SIGN, shaped(sign, 3,
                Map.of('P', Ingredient.of(planks.value()), 'S', Ingredient.of(items.getOrThrow(rods))),
                "PPP", "PPP", " S "));

        // MaterialRecipeHandler.processSmallDust / processTinyDust, assembling only.
        for (Material material : GTRegistries.MATERIALS) {
            // Keep main's gtceu IDs for this tranche; addon recipes have their own generation event.
            if (!NeoForgePort.MOD_ID.equals(material.getModid()) || !material.hasProperty(PropertyKey.DUST)
                    || material.hasFlag(MaterialFlags.DISABLE_MATERIAL_RECIPES)) {
                continue;
            }
            var dust = GTMaterialItems.getItem(TagPrefix.dust.get(), material);
            if (dust == null) continue;
            var output = items.getOrThrow(ResourceKey.create(Registries.ITEM, dust.getId()));
            assembleDust(generation, items, material, output, TagPrefix.dustSmall.get(),
                    "small_dust_assembling_", "XX", "XX");
            assembleDust(generation, items, material, output, TagPrefix.dustTiny.get(),
                    "tiny_dust_assembling_", "XXX", "XXX", "XXX");
        }

        // VanillaStandardRecipes and SeparationRecipes. No static copy at a different priority.
        var compressor = GTRecipeTypes.COMPRESSOR_RECIPES;
        var extractor = GTRecipeTypes.EXTRACTOR_RECIPES;
        generation.add(compressor.id.withSuffix("/sandstone"), machineRecipe(compressor, 300, 2,
                SizedIngredient.of(Items.SAND, 4), ItemRecipeCapability.CAP, SizedIngredient.of(Items.SANDSTONE, 1)));
        generation.add(extractor.id.withSuffix("/snowball_extraction"), machineRecipe(extractor, 32, 4,
                SizedIngredient.of(Items.SNOWBALL, 1), FluidRecipeCapability.CAP, SizedFluidIngredient.of(Fluids.WATER, 250)));
    }

    private static void assembleDust(GTRecipePack.Generate generation, HolderLookup.RegistryLookup<Item> items,
                                     Material material, Holder<Item> output, TagPrefix input, String name, String... rows) {
        if (GTMaterialItems.getItem(input, material) == null) return;
        var tag = input.getItemTags(material).getFirst();
        // Do not substitute an item or consult stale bound tags if a pack clears the incoming tag.
        if (!generation.hasItems(tag)) return;
        generation.add(NeoForgePort.id("shaped/" + name + material.getName()),
                shaped(output, 1, Map.of('X', Ingredient.of(items.getOrThrow(tag))), rows));
    }

    private static ShapedRecipe shaped(Holder<Item> output, int count, Map<Character, Ingredient> keys, String... rows) {
        return new ShapedRecipe(new Recipe.CommonInfo(false),
                new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""),
                ShapedRecipePattern.of(keys, rows), new ItemStackTemplate(output, count));
    }

    private static <T> GTRecipe machineRecipe(GTRecipeType type, int duration, long voltage, SizedIngredient input,
                                               RecipeCapability<T> outputCapability, T output) {
        var io = new RecipeIO(Map.of(ItemRecipeCapability.CAP, guaranteed(input)),
                Map.of(outputCapability, guaranteed(output)), Map.of(EURecipeCapability.CAP, guaranteed(new EnergyStack(voltage, 1))),
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        return new GTRecipe(type, io, List.of(), new CompoundTag(), duration, new RecipeParallels(1, 1, 1),
                type.getCategory(), -1, true);
    }

    private static List<Content> guaranteed(Object content) {
        int max = ChanceLogic.getMaxChancedValue();
        return List.of(new Content(content, max, max));
    }
}
