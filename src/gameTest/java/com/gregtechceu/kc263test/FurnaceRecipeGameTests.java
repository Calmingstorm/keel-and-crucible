package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Comparator;
import java.util.List;

final class FurnaceRecipeGameTests {

    private static final String MATERIAL = "molybdenum";
    private static final String RAW_RECIPE = "smelt_raw_molybdenum_ore_to_ingot";
    private static final String DUST_RECIPE = "smelt_dust_molybdenum_to_ingot";
    private static final int INPUT_SLOT = 0;
    private static final int FUEL_SLOT = 1;
    private static final int OUTPUT_SLOT = 2;

    private FurnaceRecipeGameTests() {}

    static void register(IEventBus bus, GTRegistrate addon) {
        // A same-path material in the separate GameTest addon; both sets of forms and recipes use production code.
        addon.material(MATERIAL, builder -> builder.ingot().color(0x5a1e1e));
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> {
            entries.register(GTCEu.id("kc263test:furnace_capture"), FurnaceRecipeGameTests::furnaceCapture);
            entries.register(GTCEu.id("kc263test:furnace_namespace"), FurnaceRecipeGameTests::furnaceNamespace);
        }));
    }

    private static void furnaceCapture(GameTestHelper helper) {
        var level = helper.getLevel();
        var material = GTRegistries.MATERIALS.getValue(GTCEu.id(MATERIAL));
        var raw = form(TagPrefix.rawOre.value(), material);
        var ingot = form(TagPrefix.ingot.value(), material);
        helper.assertTrue(itemId(raw).equals("gtceu:raw_molybdenum")
                && itemId(ingot).equals("gtceu:molybdenum_ingot")
                && material.getPropertyOrThrow(PropertyKey.ORE).getOreByProduct(0) == material,
                "the canonical forms or the original ore byproduct edge were lost");
        var candidate = new ItemStack(Items.CLAY_BALL);
        var brick = new ItemStack(Items.BRICK);
        var rawTag = TagKey.create(Registries.ITEM, GTCEu.id("c:raw_materials/molybdenum"));
        helper.assertTrue(raw.is(rawTag) && candidate.is(rawTag), "raw ore and vanilla clay ball must share " + rawTag);
        assertRecipe(helper, RecipeType.SMELTING, "gtceu:smelting/" + RAW_RECIPE, raw, ingot, 0.7f);
        assertRecipe(helper, RecipeType.BLASTING, "gtceu:blasting/" + RAW_RECIPE, raw, ingot, 0.7f);
        assertRecipe(helper, RecipeType.SMELTING, "minecraft:brick", candidate, brick, 0.3f);

        var pos = new BlockPos(0, 0, 0);
        helper.setBlock(pos, Blocks.FURNACE);
        var furnace = helper.getBlockEntity(pos, FurnaceBlockEntity.class);
        furnace.setItem(FUEL_SLOT, new ItemStack(Items.COAL));
        furnace.setItem(INPUT_SLOT, raw);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(furnace.getItem(OUTPUT_SLOT).isEmpty(), "raw ore did not cook"))
                .thenExecute(() -> {
                    var cooked = furnace.removeItem(OUTPUT_SLOT, furnace.getMaxStackSize());
                    helper.assertTrue(ItemStack.matches(cooked, ingot), "raw ore must prime the furnace with its ingot");
                    // Keep the very same furnace and its cached recipe; clear only the output before swapping inputs.
                    furnace.setItem(INPUT_SLOT, candidate);
                })
                .thenWaitUntil(() -> helper.assertFalse(furnace.getItem(OUTPUT_SLOT).isEmpty(), "clay did not cook"))
                .thenExecute(() -> helper.assertTrue(ItemStack.matches(furnace.getItem(OUTPUT_SLOT), brick),
                        "clay ball was captured instead of cooking to its vanilla brick"))
                .thenSucceed();
    }

    private static void furnaceNamespace(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var namespace : List.of("gtceu", PortGameTests.MOD_ID)) {
            var material = GTRegistries.MATERIALS.getValue(GTCEu.id(namespace + ":" + MATERIAL));
            var dust = form(TagPrefix.dust.value(), material);
            var ingot = form(TagPrefix.ingot.value(), material);
            helper.assertTrue(itemId(dust).equals(namespace + ":molybdenum_dust")
                    && itemId(ingot).equals(namespace + ":molybdenum_ingot"), "material forms lost their owning namespace");
            var path = namespace.equals("gtceu") ? DUST_RECIPE : namespace + "/" + DUST_RECIPE;
            assertRecipe(helper, RecipeType.SMELTING, "gtceu:smelting/" + path, dust, ingot, 0.0f);
        }

        // Compare the live GT furnace rows in two fresh JVMs, not time-dependent logs or a fixture recipe list.
        level.recipeAccess().getRecipes().stream()
                .filter(holder -> holder.id().identifier().getNamespace().equals("gtceu"))
                .filter(holder -> holder.value() instanceof AbstractCookingRecipe)
                .sorted(Comparator.comparing(holder -> holder.id().identifier()))
                .forEach(holder -> {
                    var recipe = (AbstractCookingRecipe) holder.value();
                    var encoded = encode(level, recipe);
                    var ingredient = encoded.get("ingredient");
                    helper.assertTrue(ingredient.isJsonPrimitive() && ingredient.getAsJsonPrimitive().isString()
                            && !ingredient.getAsString().startsWith("#"),
                            "cooking recipe must serialize one registered item: " + holder.id().identifier());
                    GTCEu.LOGGER.info("N14_COOKING {} {}", holder.id().identifier(), encoded);
                });
        helper.succeed();
    }

    private static void assertRecipe(GameTestHelper helper, RecipeType<?> type, String id, ItemStack input,
                                     ItemStack result, float experience) {
        var level = helper.getLevel();
        var matches = level.recipeAccess().getRecipes().stream()
                .filter(holder -> holder.value().getType() == type)
                .filter(holder -> holder.value() instanceof AbstractCookingRecipe cooking
                        && cooking.matches(new SingleRecipeInput(input), level))
                .map(RecipeHolder::id).toList();
        var key = ResourceKey.create(Registries.RECIPE, GTCEu.id(id));
        helper.assertTrue(matches.equals(List.of(key)), "expected only " + id + " for " + itemId(input) + ", got " + matches);
        var recipe = (AbstractCookingRecipe) level.recipeAccess().byKey(key).orElseThrow().value();
        helper.assertTrue(ItemStack.matches(recipe.assemble(new SingleRecipeInput(input)), result) && recipe.cookingTime() == 200
                && recipe.experience() == experience, "wrong result, duration or XP for " + id);
    }

    private static JsonObject encode(ServerLevel level, AbstractCookingRecipe recipe) {
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        return Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
    }

    private static ItemStack form(TagPrefix prefix, Material material) {
        var form = GTMaterialItems.getItem(prefix, material);
        if (form == null) throw new IllegalStateException("Missing generated " + prefix.id() + " for " + material);
        return form.asStack();
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
