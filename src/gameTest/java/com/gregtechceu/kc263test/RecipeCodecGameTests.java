package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.RecipeIO;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.data.materials.ElementMaterials;
import com.gregtechceu.gtceu.common.recipe.condition.RainingCondition;
import com.gregtechceu.gtceu.utils.ResearchManager.ResearchItem;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.RegisterEvent;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class RecipeCodecGameTests {

    private static final ResourceKey<Recipe<?>> SANDSTONE = recipeKey("gtceu:compressor/sandstone");
    private static final ResourceKey<Recipe<?>> SNOWBALL = recipeKey("gtceu:extractor/snowball_extraction");
    private static final ResourceKey<Recipe<?>> RICH_COMPRESSOR = recipeKey("kc263test:strict_compressor");

    private RecipeCodecGameTests() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(GTCEu.id("kc263test:recipe_codecs"), RecipeCodecGameTests::test)));
    }

    private static void test(GameTestHelper test) {
        var access = test.getLevel().getServer().registryAccess();
        var compressor = GTRecipeTypes.COMPRESSOR_RECIPES;
        var extractor = GTRecipeTypes.EXTRACTOR_RECIPES;

        var sandstone = loadedRecipe(test, SANDSTONE);
        assertRoundTrips(test, access, sandstone, compressor, recipe -> {
            assertCanonical(test, recipe, 300, 2);
            var sand = (SizedIngredient) only(test, recipe.inputs, ItemRecipeCapability.CAP).content();
            var stone = (SizedIngredient) only(test, recipe.outputs, ItemRecipeCapability.CAP).content();
            test.assertTrue(sand.count() == 4 && sand.test(new ItemStack(Items.SAND, 4))
                    && !sand.test(new ItemStack(Items.SAND, 3)) && !sand.test(new ItemStack(Items.RED_SAND, 4))
                    && stone.count() == 1 && stone.test(new ItemStack(Items.SANDSTONE)),
                    "Canonical compressor must consume four sand and produce one sandstone");
        });

        var snowball = loadedRecipe(test, SNOWBALL);
        assertRoundTrips(test, access, snowball, extractor, recipe -> {
            assertCanonical(test, recipe, 32, 4);
            var snow = (SizedIngredient) only(test, recipe.inputs, ItemRecipeCapability.CAP).content();
            var water = (SizedFluidIngredient) only(test, recipe.outputs, FluidRecipeCapability.CAP).content();
            test.assertTrue(snow.count() == 1 && snow.test(new ItemStack(Items.SNOWBALL))
                    && water.amount() == 250 && water.test(new FluidStack(Fluids.WATER, 250))
                    && !water.test(new FluidStack(Fluids.WATER, 249)) && !water.test(new FluidStack(Fluids.LAVA, 250)),
                    "Canonical extractor must consume one snowball and produce 250 mB of water");
        });
        assertInvalidCategoryAndType(test, access, sandstone, (GTRecipe) snowball.value(), compressor);

        var matching = new ItemStack(Items.SAND, 4);
        matching.set(GTDataComponents.ITEM_MATERIAL.get(), ElementMaterials.Sodium.value());
        var extra = matching.copy();
        extra.set(DataComponents.CUSTOM_NAME, Component.literal("Not an exact match"));
        var rich = new RecipeHolder<>(RICH_COMPRESSOR, strictCompressor(compressor, matching));
        assertRoundTrips(test, access, rich, compressor, recipe -> {
            var ingredient = (SizedIngredient) only(test, recipe.inputs, ItemRecipeCapability.CAP).content();
            test.assertTrue(ingredient.ingredient().getCustomIngredient() instanceof DataComponentIngredient strict
                    && strict.componentsExhaustive() && ingredient.count() == 4 && ingredient.test(matching)
                    && !ingredient.test(new ItemStack(Items.SAND, 4)) && !ingredient.test(extra),
                    "Strict NeoForge ingredient lost its matching semantics or gtceu:item_material");
            var output = only(test, recipe.outputs, ItemRecipeCapability.CAP);
            test.assertTrue(output.chance() == 1700 && output.maxChance() == 7500
                    && recipe.outputChanceLogics.equals(Map.of(ItemRecipeCapability.CAP, ChanceLogic.AND.value())),
                    "Chanced output lost its custom chance, maximum, or canonical AND logic");
            test.assertTrue(recipe.conditions.size() == 1
                    && recipe.conditions.getFirst() instanceof RainingCondition rain && rain.isReverse()
                    && rain.getLevel() == 0.625F
                    && rain.getType() == GTRegistries.RECIPE_CONDITIONS.getValue(GTCEu.id("rain")),
                    "Rain condition lost its registered type, inversion or threshold");
            test.assertTrue(recipe.duration == 81 && recipe.parallels == 2 && recipe.subtickParallels == 3
                    && recipe.batchParallels == 4 && recipe.groupColor == 0x123456 && !recipe.keepSpoilingProgress
                    && recipe.getInputEUt().equals(new EnergyStack(7, 3))
                    && recipe.data.getStringOr("probe", "").equals("rich"), "Rich payload fields did not survive decoding");
        });

        assertResearchComponent(test, access, compressor);
        test.succeed();
    }

    private static GTRecipe strictCompressor(GTRecipeType type, ItemStack matching) {
        var strict = new SizedIngredient(DataComponentIngredient.of(true, matching), matching.getCount());
        int guaranteed = ChanceLogic.getMaxChancedValue();
        var io = new RecipeIO(Map.of(ItemRecipeCapability.CAP, List.of(new Content(strict, guaranteed, guaranteed))),
                Map.of(ItemRecipeCapability.CAP, List.of(new Content(SizedIngredient.of(Items.SANDSTONE, 1), 1700, 7500))),
                Map.of(EURecipeCapability.CAP, List.of(new Content(new EnergyStack(7, 3), guaranteed, guaranteed))),
                Map.of(), Map.of(), Map.of(ItemRecipeCapability.CAP, ChanceLogic.AND.value()), Map.of(), Map.of());
        var data = new CompoundTag();
        data.putString("probe", "rich");
        return new GTRecipe(type, io, List.of(new RainingCondition(true, 0.625F)), data,
                81, new GTRecipeSerializer.RecipeParallels(2, 3, 4), type.getCategory(), 0x123456, false);
    }

    private static RecipeHolder<?> loadedRecipe(GameTestHelper test, ResourceKey<Recipe<?>> key) {
        var server = test.getLevel().getServer();
        var fromRegistry = server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE).getOrThrow(key);
        var holder = server.getRecipeManager().byKey(key).orElseThrow();
        test.assertTrue(holder.id().equals(key) && holder.value() == fromRegistry.value(),
                "Typed vanilla holder does not point to the loaded datapack entry " + key.identifier());
        return holder;
    }

    private static void assertRoundTrips(GameTestHelper test, RegistryAccess access, RecipeHolder<?> holder,
                                         GTRecipeType expected, Consumer<GTRecipe> assertPayload) {
        var original = assertNative(test, holder.value(), expected);
        assertPayload.accept(original);

        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        var encoded = Recipe.DIRECT_CODEC.encodeStart(ops, holder.value()).getOrThrow();
        var json = encoded.getAsJsonObject();
        test.assertTrue(json.get("type").getAsString().equals(expected.id.toString()) && !json.has("id"),
                "Native JSON must dispatch by the real serializer, leaving ID to the holder");
        var disk = assertNative(test, Recipe.DIRECT_CODEC.parse(ops, encoded).getOrThrow(), expected);
        test.assertTrue(disk.getId() == null, "Native disk decode must not bind a recipe ID");
        assertPayload.accept(disk);

        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            RecipeHolder.STREAM_CODEC.encode(buffer, holder);
            var decoded = RecipeHolder.STREAM_CODEC.decode(buffer);
            var stream = assertNative(test, decoded.value(), expected);
            test.assertTrue(decoded.id().equals(holder.id()) && stream.getId() == null && !buffer.isReadable(),
                    "Recipe holder stream must retain the typed ID and consume exactly its own frame");
            assertPayload.accept(stream);

            // Standalone GT transport takes type and ID from the payload, unlike the native holder.
            var standaloneCodec = GTRecipeSerializer.CODEC.codec();
            var standaloneJson = standaloneCodec.encodeStart(ops, original).getOrThrow();
            var copy = assertNative(test, standaloneCodec.parse(ops, standaloneJson).getOrThrow(), expected);
            test.assertTrue(standaloneJson.equals(encoded) && copy.getId() == null,
                    "Standalone disk must preserve the native typed JSON shape, without a recipe ID");
            assertPayload.accept(copy);
            copy.setId(holder.id().identifier());
            buffer.clear();
            GTRecipeSerializer.STREAM_CODEC.encode(buffer, copy);
            test.assertTrue(buffer.readIdentifier().equals(expected.id) && buffer.readIdentifier().equals(holder.id().identifier()),
                    "Standalone stream must frame the named type first and the holder-origin ID second");
            buffer.readerIndex(0);
            var standalone = assertNative(test, GTRecipeSerializer.STREAM_CODEC.decode(buffer), expected);
            test.assertTrue(holder.id().identifier().equals(standalone.getId()) && !buffer.isReadable(),
                    "Standalone stream did not restore the bound ID or consume its frame");
            assertPayload.accept(standalone);
        } finally {
            buffer.release();
        }
    }

    private static void assertInvalidCategoryAndType(GameTestHelper test, RegistryAccess access,
                                                     RecipeHolder<?> sandstone, GTRecipe snowball, GTRecipeType compressor) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        var mismatch = Recipe.DIRECT_CODEC.encodeStart(ops, sandstone.value()).getOrThrow().getAsJsonObject();
        mismatch.addProperty("category", snowball.recipeCategory.id.toString());
        test.assertTrue(Recipe.DIRECT_CODEC.parse(ops, mismatch).error().isPresent(),
                "Compressor serializer accepted an extractor category");
        test.assertTrue(compressor.getSerializer().codec().codec().encodeStart(ops, snowball).error().isPresent(),
                "Compressor serializer accepted an extractor payload on encode");
    }

    private static GTRecipe assertNative(GameTestHelper test, Recipe<?> value, GTRecipeType expected) {
        test.assertTrue(value instanceof GTRecipe, "Native registry did not provide a GT machine recipe");
        var recipe = (GTRecipe) value;
        test.assertTrue(recipe.getType() == expected && BuiltInRegistries.RECIPE_TYPE.getValue(expected.id) == expected
                && recipe.getSerializer() == expected.getSerializer()
                && BuiltInRegistries.RECIPE_SERIALIZER.getValue(expected.id) == recipe.getSerializer()
                && recipe.recipeCategory == expected.getCategory() && recipe.recipeCategory.getRecipeType() == expected
                && GTRegistries.RECIPE_CATEGORIES.getValue(expected.id) == recipe.recipeCategory,
                "Wrong registered GT machine type, serializer or default category for " + expected.id);
        test.assertTrue(recipe.isSpecial() && recipe.placementInfo() == PlacementInfo.NOT_PLACEABLE
                && recipe.display().isEmpty(), "Machine recipe leaked into the vanilla recipe book");
        return recipe;
    }

    private static void assertCanonical(GameTestHelper test, GTRecipe recipe, int duration, int voltage) {
        var energy = only(test, recipe.tickInputs, EURecipeCapability.CAP);
        var packet = new EnergyStack(voltage, 1);
        test.assertTrue(recipe.duration == duration && packet.equals(energy.content())
                && packet.equals(recipe.getInputEUt()) && recipe.tickOutputs.isEmpty() && recipe.conditions.isEmpty()
                && recipe.inputChanceLogics.isEmpty() && recipe.outputChanceLogics.isEmpty()
                && recipe.tickInputChanceLogics.isEmpty() && recipe.tickOutputChanceLogics.isEmpty(),
                "Canonical recipe duration, power or I/O defaults changed");
    }

    private static Content only(GameTestHelper test, Map<RecipeCapability<?>, List<Content>> side,
                                RecipeCapability<?> capability) {
        var entries = side.get(capability);
        test.assertTrue(side.size() == 1 && entries != null && entries.size() == 1,
                "Expected one entry for registered capability " + capability);
        return entries.getFirst();
    }

    private static void assertResearchComponent(GameTestHelper test, RegistryAccess access, GTRecipeType compressor) {
        // A component codec witness only: no scanner, Assembly Line or research index population.
        var type = GTDataComponents.RESEARCH_ITEM.get();
        var id = "kc263test:codec_probe";
        var research = new ResearchItem(id, compressor);
        var stick = new ItemStack(Items.STICK);
        stick.set(type, research);

        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        var disk = ItemStack.CODEC.encodeStart(ops, stick).getOrThrow();
        var expected = new JsonObject();
        expected.addProperty("research_id", id);
        expected.addProperty("research_type", "gtceu:compressor");
        test.assertTrue(expected.equals(disk.getAsJsonObject().getAsJsonObject("components").get("gtceu:research_item"))
                && research.equals(ItemStack.CODEC.parse(ops, disk).getOrThrow().get(type)),
                "Research stack must persist its legacy fields and resolve the canonical GT type");
        var invalid = expected.deepCopy();
        invalid.addProperty("research_type", "minecraft:crafting");
        test.assertTrue(type.codecOrThrow().parse(ops, invalid).error().isPresent(),
                "Research component accepted a non-GT recipe type");

        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            type.streamCodec().encode(buffer, research);
            test.assertTrue(buffer.readUtf().equals(id) && buffer.readIdentifier().equals(compressor.id)
                    && !buffer.isReadable(), "Research stream must retain legacy UTF-8 ID plus named type framing");
            buffer.clear();
            ItemStack.STREAM_CODEC.encode(buffer, stick);
            var decoded = ItemStack.STREAM_CODEC.decode(buffer);
            test.assertTrue(decoded.is(Items.STICK) && research.equals(decoded.get(type)) && !buffer.isReadable(),
                    "Research stack stream did not preserve the exact GT recipe type");
        } finally {
            buffer.release();
        }
    }

    private static ResourceKey<Recipe<?>> recipeKey(String id) {
        return ResourceKey.create(Registries.RECIPE, GTCEu.id(id));
    }
}
