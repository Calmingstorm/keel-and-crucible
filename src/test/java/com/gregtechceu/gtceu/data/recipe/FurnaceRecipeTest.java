package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.tag.TagUtil;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
public class FurnaceRecipeTest {

    private static final int INPUT_SLOT = 0;
    private static final int FUEL_SLOT = 1;
    private static final int OUTPUT_SLOT = 2;

    @GameTest(template = "empty_5x5", timeoutTicks = 500)
    public static void furnaceCacheDoesNotCaptureOtherRawOre(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getRecipeManager();
        var rawLeadTag = TagUtil.createItemTag("raw_materials/lead");
        var rawLead = BuiltInRegistries.ITEM.getOptional(GTCEu.id("raw_lead"))
                .orElseThrow(() -> new GameTestAssertException("Missing gtceu:raw_lead"))
                .getDefaultInstance();
        var flint = new ItemStack(Items.FLINT);
        var flintResult = new ItemStack(Items.PRISMARINE_SHARD);
        helper.assertTrue(rawLead.is(rawLeadTag) && flint.is(rawLeadTag),
                "Expected both gtceu:raw_lead and minecraft:flint in #forge:raw_materials/lead");

        // Only the GT recipe may match raw lead, so priming the cache cannot depend on recipe order.
        var rawLeadRecipeId = GTCEu.id("smelting/smelt_raw_lead_ore_to_ingot");
        var rawLeadMatches = recipes.getRecipesFor(RecipeType.SMELTING, new SimpleContainer(rawLead), level);
        helper.assertTrue(rawLeadMatches.size() == 1 && rawLeadMatches.get(0).getId().equals(rawLeadRecipeId),
                "Expected only " + rawLeadRecipeId + " to match raw lead; got " +
                        rawLeadMatches.stream().map(Recipe::getId).toList());
        var leadResult = rawLeadMatches.get(0).getResultItem(level.registryAccess());
        helper.assertTrue(leadResult.is(TagUtil.createItemTag("ingots/lead")), "Expected raw lead to cook into lead");

        var flintRecipeId = ResourceLocation.fromNamespaceAndPath("kc_gametest", "flint_to_prismarine_shard");
        var flintMatches = recipes.getRecipesFor(RecipeType.SMELTING, new SimpleContainer(flint), level);
        helper.assertTrue(flintMatches.stream().anyMatch(recipe -> recipe.getId().equals(flintRecipeId) &&
                ItemStack.matches(recipe.getResultItem(level.registryAccess()), flintResult)),
                "Missing flint smelting fixture or its expected result: " + flintRecipeId);

        var pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, Blocks.FURNACE);
        FurnaceBlockEntity furnace = (FurnaceBlockEntity) helper.getBlockEntity(pos);
        furnace.setItem(FUEL_SLOT, new ItemStack(Items.COAL));
        furnace.setItem(INPUT_SLOT, rawLead);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(furnace.getItem(OUTPUT_SLOT).isEmpty(),
                        "The furnace never produced an output for raw lead"))
                .thenExecute(() -> {
                    var cooked = furnace.removeItem(OUTPUT_SLOT, furnace.getMaxStackSize());
                    helper.assertTrue(ItemStack.matches(cooked, leadResult),
                            "Expected the GT recipe to prime the furnace cache; got " + cooked);
                    // Keep the same furnace (and its cached recipe), but clear the output slot before swapping inputs.
                    furnace.setItem(INPUT_SLOT, flint);
                })
                .thenWaitUntil(() -> helper.assertFalse(furnace.getItem(OUTPUT_SLOT).isEmpty(),
                        "The primed furnace never produced an output for flint"))
                .thenExecute(() -> {
                    var cooked = furnace.getItem(OUTPUT_SLOT);
                    helper.assertTrue(ItemStack.matches(cooked, flintResult),
                            "Expected flint's own smelting result after raw lead, got " + cooked);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void gtIngotAndDustCookingIngredientsHaveNoTags(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var ingots = TagUtil.createItemTag("ingots");
        var dusts = TagUtil.createItemTag("dusts");
        List<String> taggedRecipes = new ArrayList<>();
        int smeltingChecked = 0;
        int blastingChecked = 0;

        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            var type = recipe.getType();
            if (!GTCEu.MOD_ID.equals(recipe.getId().getNamespace()) ||
                    (type != RecipeType.SMELTING && type != RecipeType.BLASTING))
                continue;
            var result = recipe.getResultItem(registries);
            if (!result.is(ingots) && !result.is(dusts)) continue;

            if (type == RecipeType.SMELTING) smeltingChecked++;
            else blastingChecked++;
            // 1.20.1 recipes have no codec; an ingredient serializes itself, with "tag" for each tag value.
            var ingredients = recipe.getIngredients();
            helper.assertTrue(!ingredients.isEmpty(), "No ingredient for " + recipe.getId());
            if (ingredients.stream().map(Ingredient::toJson).anyMatch(FurnaceRecipeTest::containsTag))
                taggedRecipes.add(recipe.getId().toString());
        }

        taggedRecipes.sort(String::compareTo);
        helper.assertTrue(taggedRecipes.isEmpty(),
                taggedRecipes.size() + " gtceu ingot/dust cooking recipes serialize ingredient tags, e.g. " +
                        taggedRecipes.stream().limit(12).toList());
        helper.assertTrue(smeltingChecked > 0 && blastingChecked > 0,
                "Expected gtceu ingot/dust recipes of both types; checked " + smeltingChecked + " smelting and " +
                        blastingChecked + " blasting recipes");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void addonMaterialDustSmeltsToItsOwnIngot(GameTestHelper helper) {
        // GregTech registers an addon material's items under the addon's namespace. The furnace fix limits inputs
        // to GregTech's own registrations, not to the gtceu namespace, so the addon's dust must still smelt.
        var level = helper.getLevel();
        var material = AddonMaterialFixture.ADDON_METAL;
        helper.assertTrue(material != null, "The addon material fixture was not registered");
        var dust = ChemicalHelper.get(TagPrefix.dust, material);
        var ingot = ChemicalHelper.get(TagPrefix.ingot, material);
        helper.assertTrue(!dust.isEmpty() && !ingot.isEmpty(), "No generated dust or ingot for the addon material");
        var dustId = BuiltInRegistries.ITEM.getKey(dust.getItem());
        helper.assertTrue(AddonMaterialFixture.NAMESPACE.equals(dustId.getNamespace()),
                "Expected the addon dust under " + AddonMaterialFixture.NAMESPACE + ", got " + dustId);
        var matches = level.getRecipeManager().getRecipesFor(RecipeType.SMELTING, new SimpleContainer(dust), level);
        helper.assertTrue(matches.stream().anyMatch(recipe -> GTCEu.MOD_ID.equals(recipe.getId().getNamespace()) &&
                ItemStack.isSameItem(recipe.getResultItem(level.registryAccess()), ingot)),
                "No GregTech smelting recipe turns " + dustId + " into its ingot; got " +
                        matches.stream().map(Recipe::getId).toList());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sameNamedAddonMaterialKeepsBothFurnaceRecipes(GameTestHelper helper) {
        // Furnace recipe ids are built from the material's name: an addon's red_alloy must not replace GregTech's.
        var level = helper.getLevel();
        for (var material : List.of(GTMaterials.RedAlloy, AddonMaterialFixture.RED_ALLOY_TWIN)) {
            var dust = ChemicalHelper.get(TagPrefix.dust, material);
            var ingot = ChemicalHelper.get(TagPrefix.ingot, material);
            var dustId = BuiltInRegistries.ITEM.getKey(dust.getItem());
            var matches = level.getRecipeManager().getRecipesFor(RecipeType.SMELTING, new SimpleContainer(dust), level);
            helper.assertTrue(matches.stream().anyMatch(recipe -> GTCEu.MOD_ID.equals(recipe.getId().getNamespace()) &&
                    ItemStack.isSameItem(recipe.getResultItem(level.registryAccess()), ingot)),
                    "No GregTech smelting recipe turns " + dustId + " into its own ingot; got " +
                            matches.stream().map(Recipe::getId).toList());
        }
        helper.succeed();
    }

    private static boolean containsTag(JsonElement json) {
        if (json instanceof JsonObject object) {
            return object.has("tag") || object.asMap().values().stream().anyMatch(FurnaceRecipeTest::containsTag);
        }
        if (json instanceof JsonArray array) {
            return array.asList().stream().anyMatch(FurnaceRecipeTest::containsTag);
        }
        return false;
    }
}
