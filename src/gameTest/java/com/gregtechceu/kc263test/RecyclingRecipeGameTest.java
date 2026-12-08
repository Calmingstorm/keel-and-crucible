package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;
import java.util.Map;

final class RecyclingRecipeGameTest {

    private RecyclingRecipeGameTest() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(GTCEu.id("kc263test:recycling"), RecyclingRecipeGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        // Main RecyclingRecipeTest pins guaranteed outputs and duration, not just snapshot equality.
        assertGrinding(test, "bismuth_block", "bismuth_dust", 9, 1872, GTRecipeTypes.MACERATOR_RECYCLING);
        assertGrinding(test, "molybdenum_block", "molybdenum_dust", 9, 855, GTRecipeTypes.MACERATOR_RECYCLING);
        var grinding = assertGrinding(test, "molybdenum_ingot", "molybdenum_dust", 1, 95,
                GTRecipeTypes.MACERATOR_RECIPES.getCategory());
        assertGrinding(test, "bismuth_ingot", "bismuth_dust", 1, 208, GTRecipeTypes.MACERATOR_RECIPES.getCategory());

        assertRemelting(test, "bismuth_block", "bismuth", "c:storage_blocks/bismuth", 1296, 1872);
        assertRemelting(test, "molybdenum_block", "molybdenum", "c:storage_blocks/molybdenum", 1296, 855);
        assertRemelting(test, "bismuth_ingot", "bismuth", "c:ingots/bismuth", 144, 208);
        var remelting = assertRemelting(test, "molybdenum_ingot", "molybdenum", "c:ingots/molybdenum", 144, 95);
        assertRemelting(test, "bismuth_dust", "bismuth", "c:dusts/bismuth", 144, 208);
        assertRemelting(test, "molybdenum_dust", "molybdenum", "c:dusts/molybdenum", 144, 95);
        assertRemelting(test, "carbon_dust", "carbon", "c:dusts/carbon", 144, 12);

        // The existing furnace witness's test-addon ingot joins only the specific common tag.
        // A tagged extractor must accept it; the exact macerator input must not.
        var alias = new ItemStack(BuiltInRegistries.ITEM.getValue(GTCEu.id("kc263test:molybdenum_ingot")));
        test.assertTrue(!alias.isEmpty() && remelting.test(alias) && !grinding.test(alias),
                "The test-only alternate ingot must unify for remelting but not exact grinding");

        for (String absent : List.of("macerator/macerate_molybdenum_dust", "extractor/extract_raw_molybdenum",
                "extractor/extract_small_molybdenum_dust", "extractor/extract_tiny_bismuth_dust",
                "extractor/extract_boron_dust", "macerator/kc263test/macerate_molybdenum_ingot")) {
            test.assertTrue(test.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE,
                    GTCEu.id(absent))).isEmpty(), "Out-of-scope recycling recipe loaded: " + absent);
        }
        test.succeed();
    }

    private static SizedIngredient assertGrinding(GameTestHelper test, String inputId, String outputId, int count,
                                                   int duration, GTRecipeCategory category) {
        var recipe = recipe(test, "macerator/macerate_" + inputId, category, duration, 2);
        var input = only(test, recipe.inputs, ItemRecipeCapability.CAP);
        var output = only(test, recipe.outputs, ItemRecipeCapability.CAP);
        var expected = item(outputId, count);
        test.assertTrue(input.count() == 1 && input.ingredient().getSingleItem().isPresent()
                && input.test(item(inputId, 1)) && output.count() == count
                && output.ingredient().getSingleItem().isPresent() && !expected.isEmpty() && output.test(expected),
                "Wrong exact grinding input or guaranteed dust output for " + inputId);
        return input;
    }

    private static SizedIngredient assertRemelting(GameTestHelper test, String inputId, String fluidId, String tagId,
                                                    int volume, int duration) {
        var recipe = recipe(test, "extractor/extract_" + inputId, GTRecipeTypes.EXTRACTOR_RECYCLING, duration, 30);
        var input = only(test, recipe.inputs, ItemRecipeCapability.CAP);
        var output = only(test, recipe.outputs, FluidRecipeCapability.CAP);
        var fluid = BuiltInRegistries.FLUID.getValue(GTCEu.id(fluidId));
        var expected = new FluidStack(fluid, volume);
        test.assertTrue(input.count() == 1 && input.test(item(inputId, 1)) && !input.test(new ItemStack(Items.STICK))
                && input.ingredient().getValues().unwrapKey().orElseThrow().location().toString().equals(tagId)
                && output.amount() == volume && !expected.isEmpty() && output.test(expected),
                "Wrong unification ingredient or guaranteed fluid output for " + inputId);
        return input;
    }

    private static GTRecipe recipe(GameTestHelper test, String path, GTRecipeCategory category, int duration, int eut) {
        var key = ResourceKey.create(Registries.RECIPE, GTCEu.id(path));
        var recipe = (GTRecipe) test.getLevel().recipeAccess().byKey(key).orElseThrow().value();
        test.assertTrue(recipe.duration == duration && recipe.getInputEUt().equals(new EnergyStack(eut, 1))
                && recipe.getType() == category.getRecipeType() && recipe.recipeCategory == category
                && recipe.tickOutputs.isEmpty() && recipe.conditions.isEmpty(), "Wrong recycling payload for " + path);
        return recipe;
    }

    private static <T> T only(GameTestHelper test, Map<RecipeCapability<?>, List<Content>> io,
                               RecipeCapability<T> capability) {
        var contents = io.getOrDefault(capability, List.of());
        test.assertTrue(io.size() == 1 && contents.size() == 1, "Expected exactly one recycling " + capability + " entry");
        var content = contents.getFirst();
        test.assertTrue(content.chance() == ChanceLogic.getMaxChancedValue() && content.chance() == content.maxChance(),
                "Expected guaranteed recycling content");
        return capability.of(content.content());
    }

    private static ItemStack item(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(GTCEu.id(id)), count);
    }
}
