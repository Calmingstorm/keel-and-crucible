package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.recipe.type.EquipmentFoundryRecipe;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import com.google.gson.JsonObject;

import java.util.LinkedHashSet;

/**
 * Keel & Crucible: the Forge 1.20.1 recipe snapshot has no codec for most recipe classes, so it records each class's
 * defining state itself. These tests make sure a change in that state changes the snapshot.
 */
@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
public class RecipeSnapshotTest {

    @GameTest(template = "empty")
    public static void foundryModuleChangesTheSnapshot(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var foundry = level.getRecipeManager().getAllRecipesFor(GTRecipeTypes.EQUIPMENT_FOUNDRY_RECIPES.get());
        helper.assertTrue(!foundry.isEmpty(), "No equipment foundry recipes to snapshot");
        var modules = new LinkedHashSet<String>();
        for (var recipe : foundry) {
            for (var entry : recipe.getEntries()) modules.add(entry.moduleForTier().getId().toString());
        }
        helper.assertTrue(modules.size() >= 2, "Expected at least two distinct foundry modules, got " + modules);

        var recipe = foundry.get(0);
        var json = new JsonObject();
        EquipmentFoundryRecipe.Serializer.toJson(json, recipe);
        var tier = json.getAsJsonArray("entries").get(0).getAsJsonObject();
        var current = tier.get("module").getAsString();
        var other = modules.stream().filter(module -> !module.equals(current)).findFirst().orElseThrow();
        tier.addProperty("module", other);
        var changed = new EquipmentFoundryRecipe.Serializer().fromJson(recipe.getId(), json);

        helper.assertTrue(RecipeSnapshot.payload(recipe, registries).equals(RecipeSnapshot.payload(recipe, registries)),
                "The snapshot of one recipe is not stable");
        helper.assertFalse(
                RecipeSnapshot.payload(recipe, registries).equals(RecipeSnapshot.payload(changed, registries)),
                "Changing a tier's module (" + current + " -> " + other + ") left the snapshot the same");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void smithingSnapshotCarriesItsInputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var smithing = level.getRecipeManager().getAllRecipesFor(RecipeType.SMITHING).stream()
                .filter(recipe -> recipe instanceof SmithingTransformRecipe &&
                        GTCEu.MOD_ID.equals(recipe.getId().getNamespace()))
                .findFirst();
        helper.assertTrue(smithing.isPresent(), "No GregTech smithing transform recipe to snapshot");
        Recipe<?> recipe = smithing.get();
        var payload = RecipeSnapshot.payload(recipe, level.registryAccess());
        for (var field : new String[] { "template", "base", "addition" }) {
            helper.assertTrue(payload.has(field) && !payload.get(field).isJsonNull(),
                    "The snapshot of " + recipe.getId() + " lacks its " + field);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cookingCategoryChangesTheSnapshot(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var smelting = level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING).stream()
                .filter(recipe -> GTCEu.MOD_ID.equals(recipe.getId().getNamespace()))
                .findFirst();
        helper.assertTrue(smelting.isPresent(), "No GregTech smelting recipe to snapshot");
        var recipe = smelting.get();
        var other = recipe.category() == CookingBookCategory.MISC ? CookingBookCategory.BLOCKS :
                CookingBookCategory.MISC;
        var changed = new SmeltingRecipe(recipe.getId(), recipe.getGroup(), other, recipe.getIngredients().get(0),
                recipe.getResultItem(registries), recipe.getExperience(), recipe.getCookingTime());
        helper.assertFalse(
                RecipeSnapshot.payload(recipe, registries).equals(RecipeSnapshot.payload(changed, registries)),
                "Changing only the recipe-book category (" + recipe.category() + " -> " + other +
                        ") left the snapshot the same");
        helper.succeed();
    }
}
