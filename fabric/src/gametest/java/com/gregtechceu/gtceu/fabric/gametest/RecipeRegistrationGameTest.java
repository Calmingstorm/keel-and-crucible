package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.ExDataComponentIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;

public final class RecipeRegistrationGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void strictShapedDispatch(GameTestHelper helper) {
        var entry = GTRecipeSerializers.CRAFTING_SHAPED_STRICT;
        helper.assertTrue(BuiltInRegistries.RECIPE_SERIALIZER.getHolderOrThrow(entry.key()) == entry.holder()
                        && entry.holder().isBound() && entry.holder().value() == entry.get(),
                "Strict shaped serializer must be a real bound vanilla registry holder");

        var json = JsonParser.parseString("""
                {"type":"gtceu:crafting_shaped_strict","group":"strict_test","category":"equipment",
                  "pattern":["ds"],"key":{"d":{"item":"minecraft:dirt"},"s":{"item":"minecraft:stick"}},
                  "result":{"id":"minecraft:wooden_shovel"},"show_notification":false}
                """);
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var recipe = Recipe.CODEC.parse(ops, json).getOrThrow();
        helper.assertTrue(recipe instanceof StrictShapedRecipe && recipe.getSerializer() == entry.get()
                        && recipe.getType() == RecipeType.CRAFTING,
                "Vanilla recipe dispatch returned the wrong serializer, class or type");
        var original = (StrictShapedRecipe) recipe;
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            Recipe.STREAM_CODEC.encode(packet, recipe);
            var decoded = (StrictShapedRecipe) Recipe.STREAM_CODEC.decode(packet);
            helper.assertTrue(!packet.isReadable() && decoded.getSerializer() == entry.get(),
                    "Recipe packet dispatch did not consume the strict recipe payload");
            for (var shaped : List.of(original, decoded)) {
                helper.assertTrue(shaped.matches(CraftingInput.of(2, 1,
                        List.of(new ItemStack(Items.DIRT), new ItemStack(Items.STICK))), helper.getLevel()),
                        "Strict recipe rejected its forward pattern");
                helper.assertTrue(!shaped.matches(CraftingInput.of(2, 1,
                        List.of(new ItemStack(Items.STICK), new ItemStack(Items.DIRT))), helper.getLevel()),
                        "Strict recipe accepted a mirror");
                helper.assertTrue(shaped.getGroup().equals("strict_test") && !shaped.showNotification()
                                && shaped.getResultItem(helper.getLevel().registryAccess()).is(Items.WOODEN_SHOVEL),
                        "Strict recipe lost metadata or result");
            }
        } finally {
            packet.release();
        }
        var encoded = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        helper.assertTrue(encoded.get("type").getAsString().equals("gtceu:crafting_shaped_strict")
                        && encoded.get("pattern").equals(json.getAsJsonObject().get("pattern"))
                        && encoded.get("key").equals(json.getAsJsonObject().get("key"))
                        && Recipe.CODEC.parse(ops, encoded).getOrThrow() instanceof StrictShapedRecipe,
                "Strict recipe JSON did not preserve dispatch and shape: " + encoded);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void componentIngredientDispatch(GameTestHelper helper) {
        var serializer = GTIngredientTypes.DATA_COMPONENT_INGREDIENT;
        helper.assertTrue(CustomIngredientSerializer.get(FabricRegistryBootstrap.id("components")) == serializer,
                "Fabric did not register the GT component ingredient serializer");
        var exact = new ItemStack(Items.STICK);
        exact.set(DataComponents.CUSTOM_NAME, Component.literal("Tuned"));
        var extra = exact.copy();
        extra.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);

        for (boolean strict : List.of(true, false)) {
            var predicate = decodeIngredient(helper, """
                    {"fabric:type":"gtceu:components","items":"minecraft:stick",
                     "components":{"minecraft:custom_name":"Tuned"},"strict":%s}
                    """.formatted(strict));
            var decoded = syncIngredient(helper, predicate);
            for (var ingredient : List.of(predicate, decoded)) {
                helper.assertTrue(ingredient.getCustomIngredient() instanceof ExDataComponentIngredient components
                                && components.getSerializer() == serializer && components.isStrict() == strict,
                        "Incorrect component predicate or serializer after dispatch");
                helper.assertTrue(ingredient.requiresTesting() && ingredient.test(exact)
                                && ingredient.test(extra) != strict && !ingredient.test(new ItemStack(Items.STICK)),
                        "Component ingredient changed strict or partial matching");
                helper.assertTrue(ingredient.getItems().length == 1
                                && ItemStack.isSameItemSameComponents(exact, ingredient.getItems()[0]),
                        "Component display stack did not carry the expected components");
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rangedIngredientDispatch(GameTestHelper helper) {
        var serializer = GTIngredientTypes.INT_PROVIDER_INGREDIENT;
        helper.assertTrue(CustomIngredientSerializer.get(FabricRegistryBootstrap.id("int_provider")) == serializer,
                "Fabric did not register the GT ranged ingredient serializer");
        var predicate = decodeIngredient(helper, """
                {"fabric:type":"gtceu:int_provider","inner":{"item":"minecraft:apple"},
                 "count_provider":{"type":"minecraft:uniform","min_inclusive":2,"max_inclusive":4}}
                """);
        var ranged = (IntProviderIngredient) predicate.getCustomIngredient();
        helper.assertTrue(ranged.getSerializer() == serializer && ranged.getSampledCount() == -1
                        && ranged.getMaxSizeStack().getCount() == 4 && predicate.getItems().length == 1
                        && predicate.getItems()[0].getCount() == 1 && ranged.getSampledCount() == -1,
                "Ranged ingredient changed dispatcher, range or unrolled display behavior");
        int roll = ranged.rollSampledCount(RandomSource.create(19L));
        helper.assertTrue(roll >= 2 && roll <= 4 && roll == ranged.rollSampledCount(RandomSource.create(42L)),
                "Ranged ingredient did not retain its first sampled count");
        var decoded = syncIngredient(helper, predicate);
        var synced = (IntProviderIngredient) decoded.getCustomIngredient();
        helper.assertTrue(synced.getSampledCount() == roll && synced.getSerializer() == serializer
                        && synced.getCountProvider().getMinValue() == 2 && synced.getCountProvider().getMaxValue() == 4
                        && decoded.test(new ItemStack(Items.APPLE)) && !decoded.test(new ItemStack(Items.STICK)),
                "Ranged ingredient lost state or its underlying predicate in transit");
        synced.reset();
        helper.assertTrue(synced.getSampledCount() == -1 && ranged.getSampledCount() == roll,
                "Resetting the decoded ingredient mutated the original");
        helper.succeed();
    }

    private static Ingredient decodeIngredient(GameTestHelper helper, String json) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var ingredient = Ingredient.CODEC_NONEMPTY.parse(ops, JsonParser.parseString(json)).getOrThrow();
        var encoded = Ingredient.CODEC_NONEMPTY.encodeStart(ops, ingredient).getOrThrow().getAsJsonObject();
        helper.assertTrue(encoded.get("fabric:type").getAsString()
                        .equals(ingredient.getCustomIngredient().getSerializer().getIdentifier().toString()),
                "Ingredient data round trip lost custom dispatch");
        return ingredient;
    }

    private static Ingredient syncIngredient(GameTestHelper helper, Ingredient ingredient) {
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            Ingredient.CONTENTS_STREAM_CODEC.encode(packet, ingredient);
            var result = Ingredient.CONTENTS_STREAM_CODEC.decode(packet);
            helper.assertTrue(!packet.isReadable(), "Ingredient packet was not consumed");
            return result;
        } finally {
            packet.release();
        }
    }
}
