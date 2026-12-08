package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.ShapedFluidContainerRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;

public final class FluidContainerRecipeGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void shapedFluidContainerDispatch(GameTestHelper helper) {
        var entry = GTRecipeSerializers.CRAFTING_SHAPED_FLUID_CONTAINER;
        helper.assertTrue(BuiltInRegistries.RECIPE_SERIALIZER.getHolderOrThrow(entry.key()) == entry.holder()
                        && entry.holder().isBound() && entry.holder().value() == entry.get(),
                "Fluid-container recipe must have a bound serializer holder");
        helper.assertTrue(CustomIngredientSerializer.get(FabricRegistryBootstrap.id("fluid_container"))
                        == GTIngredientTypes.FLUID_CONTAINER_INGREDIENT,
                "Fabric did not register the fluid-container custom ingredient");
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var json = JsonParser.parseString("""
                {"type":"gtceu:crafting_shaped_fluid_container","group":"transfer_test","category":"building",
                 "pattern":["WF"],"key":{
                   "W":{"fabric:type":"gtceu:fluid_container","fluid":{"ingredient":{"tag":"minecraft:water"},"amount":1000}},
                   "F":{"item":"minecraft:lava_bucket"}},
                 "result":{"id":"minecraft:obsidian"},"show_notification":false}
                """);
        var recipe = (ShapedFluidContainerRecipe) Recipe.CODEC.parse(ops, json).getOrThrow();
        var encoded = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        helper.assertTrue(encoded.get("type").equals(json.getAsJsonObject().get("type"))
                        && encoded.get("key").equals(json.getAsJsonObject().get("key")),
                "Recipe JSON changed the shaped dispatch or nested sized fluid predicate: " + encoded);
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            Recipe.STREAM_CODEC.encode(packet, recipe);
            var decoded = (ShapedFluidContainerRecipe) Recipe.STREAM_CODEC.decode(packet);
            helper.assertTrue(!packet.isReadable() && decoded.getSerializer() == entry.get()
                            && decoded.getType() == RecipeType.CRAFTING && !decoded.showNotification()
                            && decoded.getGroup().equals("transfer_test"),
                    "Recipe packet dispatch did not preserve the serializer or metadata");
            for (var shaped : List.of(recipe, decoded)) {
                var water = new ItemStack(Items.WATER_BUCKET);
                var lava = new ItemStack(Items.LAVA_BUCKET);
                for (var stacks : List.of(List.of(water, lava), List.of(lava, water))) {
                    var input = CraftingInput.of(2, 1, stacks);
                    helper.assertTrue(shaped.matches(input, helper.getLevel())
                                    && shaped.assemble(input, helper.getLevel().registryAccess()).is(Items.OBSIDIAN),
                            "Fluid recipe did not craft in forward and mirrored orientations");
                    var remaining = shaped.getRemainingItems(input);
                    helper.assertTrue(remaining.get(0).is(Items.BUCKET) && remaining.get(1).is(Items.BUCKET)
                                    && water.is(Items.WATER_BUCKET) && lava.is(Items.LAVA_BUCKET),
                            "Crafting changed its inputs or lost a vanilla/Transfer API remainder");
                }
                helper.assertTrue(!shaped.matches(CraftingInput.of(2, 1, List.of(lava, lava)), helper.getLevel()),
                        "The fluid tag predicate accepted lava");
            }
        } finally {
            packet.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void exactTransferAmounts(GameTestHelper helper) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var ingredient = (FluidContainerIngredient) Ingredient.CODEC_NONEMPTY.parse(ops, JsonParser.parseString("""
                {"fabric:type":"gtceu:fluid_container",
                 "fluid":{"ingredient":[{"fluid":"minecraft:water"},{"fluid":"minecraft:lava"}],"amount":1000}}
                """)).getOrThrow().getCustomIngredient();
        var potion = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        helper.assertTrue(ingredient.test(new ItemStack(Items.LAVA_BUCKET)) && !ingredient.test(potion)
                        && potion.get(DataComponents.POTION_CONTENTS).is(Potions.WATER),
                "The sized union ignored capacity or changed its input");
        var smaller = (FluidContainerIngredient) Ingredient.CODEC_NONEMPTY.parse(ops, JsonParser.parseString("""
                {"fabric:type":"gtceu:fluid_container","fluid":{"ingredient":{"fluid":"minecraft:water"},"amount":500}}
                """)).getOrThrow().getCustomIngredient();
        helper.assertTrue(!smaller.test(new ItemStack(Items.WATER_BUCKET)) && smaller.getExtractedStack(potion) == null,
                "A discrete container was emptied for a mismatched amount");
        helper.assertTrue(Ingredient.CODEC_NONEMPTY.parse(ops, JsonParser.parseString("""
                {"fabric:type":"gtceu:fluid_container",
                 "fluid":{"ingredient":{"type":"gtceu:components","fluid":"minecraft:water"},"amount":1000}}
                """)).error().isPresent(), "A typed fluid predicate was silently treated as a simple fluid");
        helper.succeed();
    }
}
