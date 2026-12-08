package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.data.materials.ElementMaterials;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class StrictCraftingGameTests {

    private static final ResourceKey<Recipe<?>> WARNING_SIGN = ResourceKey.create(Registries.RECIPE,
            GTCEu.id("shaped/warning_sign_bio_hazard"));
    private static final ResourceKey<Recipe<?>> COMPONENTS = ResourceKey.create(Registries.RECIPE,
            GTCEu.id("kc263test:strict_components"));

    private StrictCraftingGameTests() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> {
            entries.register(GTCEu.id("kc263test:strict_crafting"), StrictCraftingGameTests::nativeRecipe);
            entries.register(GTCEu.id("kc263test:strict_invalid_layout"), StrictCraftingGameTests::invalidLayouts);
            entries.register(GTCEu.id("kc263test:strict_components"), StrictCraftingGameTests::componentsAndRemainder);
        }));
    }

    private static void nativeRecipe(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getServer().getRecipeManager();
        var recipe = loaded(test, WARNING_SIGN);
        test.assertTrue(recipe.getType() == RecipeType.CRAFTING && !recipe.showNotification()
                && recipe.getSerializer() == GTRecipeSerializers.CRAFTING_SHAPED_STRICT.get()
                && recipe.getSerializer() == BuiltInRegistries.RECIPE_SERIALIZER.getValue(GTCEu.id("crafting_shaped_strict")),
                "Wrong registered recipe serializer or crafting metadata");
        var yellow = Items.DYE.pick(DyeColor.YELLOW).getDefaultInstance();
        var black = Items.DYE.pick(DyeColor.BLACK).getDefaultInstance();
        var casing = GTBlocks.CASING_STEEL_SOLID.asStack();
        var empty = ItemStack.EMPTY;
        // The main pattern trims to Y_/MB, but can still be shifted to bottom right.
        var shifted = CraftingInput.of(3, 3, List.of(empty, empty, empty, empty, yellow, empty, empty, casing, black));
        test.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, shifted, level).orElseThrow().id().equals(WARNING_SIGN),
                "Translated pattern did not resolve through the live crafting index");
        for (var roundTrip : roundTrips(test, recipe)) {
            test.assertTrue(roundTrip.matches(shifted, level) && !roundTrip.showNotification()
                    && ItemStack.matches(roundTrip.assemble(shifted), GTBlocks.BIO_HAZARD_SIGN_BLOCK.asStack()),
                    "Native strict recipe changed through the disk or network codec");
        }

        List<RecipeDisplayEntry> displays = new ArrayList<>();
        manager.listDisplaysForRecipe(WARNING_SIGN, displays::add);
        test.assertTrue(displays.size() == 1 && displays.getFirst().display() instanceof ShapedCraftingRecipeDisplay grid
                && grid.width() == 2 && grid.height() == 2 && grid.ingredients().get(1) == SlotDisplay.Empty.INSTANCE
                && grid.result() instanceof SlotDisplay.ItemStackSlotDisplay result
                && ItemStack.matches(result.stack().create(), GTBlocks.BIO_HAZARD_SIGN_BLOCK.asStack())
                && recipe.placementInfo().slotsToIngredientIndex().equals(List.of(0, -1, 1, 2)),
                "Recipe-book display and placement must retain the hole and correct output");

        var player = test.makeMockServerPlayerInLevel();
        var menu = menu(test, player);
        var holder = manager.byKey(WARNING_SIGN).orElseThrow();
        test.assertTrue(menu.handlePlacement(false, false, holder, level, player.getInventory())
                == RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE, "Missing ingredients did not request a recipe ghost");
        player.getInventory().add(yellow.copy());
        player.getInventory().add(casing.copy());
        player.getInventory().add(black.copy());
        test.assertTrue(menu.handlePlacement(false, false, holder, level, player.getInventory())
                == RecipeBookMenu.PostPlaceAction.NOTHING
                && menu.getInputGridSlots().get(1).getItem().isEmpty()
                && ItemStack.matches(menu.getResultSlot().getItem(), GTBlocks.BIO_HAZARD_SIGN_BLOCK.asStack()),
                "Recipe-book placement failed to arrange the strict recipe around its hole");
        menu.getInputGridSlots().forEach(slot -> slot.set(ItemStack.EMPTY));
        menu.getInputGridSlots().get(4).set(yellow.copy());
        menu.getInputGridSlots().get(7).set(casing.copy());
        menu.getInputGridSlots().get(8).set(black.copy());
        test.assertTrue(ItemStack.matches(menu.getResultSlot().getItem(), GTBlocks.BIO_HAZARD_SIGN_BLOCK.asStack()),
                "Real crafting menu did not offer the strict recipe result");
        test.succeed();
    }

    private static void invalidLayouts(GameTestHelper test) {
        var level = test.getLevel();
        var recipe = loaded(test, WARNING_SIGN);
        var yellow = Items.DYE.pick(DyeColor.YELLOW).getDefaultInstance();
        var black = Items.DYE.pick(DyeColor.BLACK).getDefaultInstance();
        var casing = GTBlocks.CASING_STEEL_SOLID.asStack();
        var wrong = Items.STICK.getDefaultInstance();
        var empty = ItemStack.EMPTY;
        List<CraftingInput> invalid = List.of(
                CraftingInput.of(2, 2, List.of(empty, yellow, black, casing)), // mirrored
                CraftingInput.of(2, 2, List.of(yellow, wrong, casing, black)), // occupied hole
                CraftingInput.of(2, 2, List.of(yellow, empty, casing, wrong)), // wrong ingredient
                CraftingInput.of(3, 2, List.of(yellow, empty, wrong, casing, black, empty))); // outside
        for (var roundTrip : roundTrips(test, recipe)) {
            for (var input : invalid) {
                test.assertTrue(!roundTrip.matches(input, level), "Accepted an invalid layout: " + input.items());
            }
        }
        var ops = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        JsonObject valid = Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        for (String malformed : List.of("[]", "[\"  \",\"  \"]", "[\"Y\",\"MB\"]", "[\"Y?\",\"MB\"]", "[\"Y \",\"M \"]")) {
            var data = valid.deepCopy();
            data.add("pattern", JsonParser.parseString(malformed));
            test.assertTrue(Recipe.DIRECT_CODEC.parse(ops, data).error().isPresent(),
                    "Malformed pattern did not return a codec error: " + malformed);
        }
        test.succeed();
    }

    private static void componentsAndRemainder(GameTestHelper test) {
        var level = test.getLevel();
        var recipe = loaded(test, COMPONENTS);
        var stick = Items.STICK.getDefaultInstance();
        stick.set(GTDataComponents.ITEM_MATERIAL.get(), ElementMaterials.Sodium.value());
        var otherMaterial = stick.copy();
        otherMaterial.set(GTDataComponents.ITEM_MATERIAL.get(), ElementMaterials.Boron.value());
        var extra = stick.copy();
        extra.set(DataComponents.CUSTOM_NAME, Component.literal("Extra component"));
        var milk = Items.MILK_BUCKET.getDefaultInstance();
        for (var roundTrip : roundTrips(test, recipe)) {
            var input = CraftingInput.of(3, 1, List.of(stick, ItemStack.EMPTY, milk));
            test.assertTrue(roundTrip.matches(input, level)
                    && roundTrip.matches(CraftingInput.of(3, 1, List.of(extra, ItemStack.EMPTY, milk)), level),
                    "Native partial ingredient did not match its component or allow extras");
            for (var wrong : List.of(Items.STICK.getDefaultInstance(), otherMaterial)) {
                test.assertTrue(!roundTrip.matches(CraftingInput.of(3, 1, List.of(wrong, ItemStack.EMPTY, milk)), level),
                        "Missing or different components matched the partial ingredient");
            }
            var output = roundTrip.assemble(input);
            test.assertTrue(output.is(Items.PAPER) && output.getCount() == 2
                    && output.get(GTDataComponents.ITEM_MATERIAL.get()) == ElementMaterials.Boron.value(),
                    "Output count or component changed in transport");
            output.remove(GTDataComponents.ITEM_MATERIAL.get());
            test.assertTrue(roundTrip.assemble(input).get(GTDataComponents.ITEM_MATERIAL.get()) == ElementMaterials.Boron.value(),
                    "Assembly leaked a mutable result");
            var remaining = roundTrip.getRemainingItems(input);
            test.assertTrue(remaining.size() == 3 && remaining.get(0).isEmpty() && remaining.get(1).isEmpty()
                    && remaining.get(2).is(Items.BUCKET) && milk.is(Items.MILK_BUCKET),
                    "NeoForge crafting remainder was lost, misplaced or mutated its input");
        }

        // The original builder uses this factory to include the entire prototype, not just the patch.
        var exact = new StrictShapedRecipe(new Recipe.CommonInfo(true),
                new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""),
                ShapedRecipePattern.of(Map.of('S', DataComponentIngredient.of(true, stick),
                        'B', Ingredient.of(Items.MILK_BUCKET)), "S B"),
                new ItemStackTemplate(Items.PAPER));
        for (var roundTrip : roundTrips(test, exact)) {
            test.assertTrue(roundTrip.matches(CraftingInput.of(3, 1, List.of(stick, ItemStack.EMPTY, milk)), level)
                    && !roundTrip.matches(CraftingInput.of(3, 1, List.of(extra, ItemStack.EMPTY, milk)), level),
                    "Strict matching bypassed the native exhaustive component ingredient");
        }

        var player = test.makeMockServerPlayerInLevel();
        var menu = menu(test, player);
        menu.getInputGridSlots().get(6).set(stick.copy());
        menu.getInputGridSlots().get(8).set(milk.copy());
        var crafted = menu.getResultSlot().remove(2);
        test.assertTrue(crafted.is(Items.PAPER) && crafted.getCount() == 2, "Test fixture did not craft through the menu");
        menu.getResultSlot().onTake(player, crafted);
        test.assertTrue(menu.getInputGridSlots().get(6).getItem().isEmpty()
                && menu.getInputGridSlots().get(7).getItem().isEmpty()
                && menu.getInputGridSlots().get(8).getItem().is(Items.BUCKET),
                "Taking the result did not restore the remainder to the original physical slot");
        test.succeed();
    }

    private static CraftingMenu menu(GameTestHelper test, ServerPlayer player) {
        return new CraftingMenu(1, player.getInventory(),
                ContainerLevelAccess.create(test.getLevel(), test.absolutePos(BlockPos.ZERO)));
    }

    private static StrictShapedRecipe loaded(GameTestHelper test, ResourceKey<Recipe<?>> id) {
        var server = test.getLevel().getServer();
        var value = server.getRecipeManager().byKey(id).orElseThrow().value();
        test.assertTrue(value instanceof StrictShapedRecipe && server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE)
                .getOrThrow(id).value() == value, "Strict recipe not shared by its loaded registry and live manager: " + id);
        return (StrictShapedRecipe) value;
    }

    private static List<StrictShapedRecipe> roundTrips(GameTestHelper test, StrictShapedRecipe recipe) {
        var registries = test.getLevel().registryAccess();
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var json = Recipe.DIRECT_CODEC.encodeStart(ops, recipe).getOrThrow();
        var disk = Recipe.DIRECT_CODEC.parse(ops, json).getOrThrow();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            Recipe.STREAM_CODEC.encode(buffer, recipe);
            var network = Recipe.STREAM_CODEC.decode(buffer);
            test.assertTrue(!buffer.isReadable(), "Strict recipe stream left trailing bytes");
            return List.of(recipe, (StrictShapedRecipe) disk, (StrictShapedRecipe) network);
        } finally {
            buffer.release();
        }
    }
}
