package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.RecipeContentType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.ExDataComponentIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntCircuitIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.item.ProgrammedCircuitItem;
import com.gregtechceu.gtceu.common.recipe.condition.DimensionCondition;
import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;

import brachy.modularui.factory.PlayerInventoryGuiData;
import brachy.modularui.factory.inventory.InventoryTypes;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.ModularSyncManager;
import brachy.modularui.value.sync.PanelSyncManager;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class RecipeRegistrationGameTest implements FabricGameTest {

    private static final ResourceLocation SANDSTONE = FabricRegistryBootstrap.id("compressor/sandstone");

    @GameTest(template = EMPTY_STRUCTURE)
    public void compressorDatapackLookupAndReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var live = assertSandstone(helper, level.getRecipeManager());

        // Exercise the real resource reload listener without replacing the running test server's datapacks.
        var reloaded = new RecipeManager(level.registryAccess());
        var barrier = new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T prepared) {
                return CompletableFuture.completedFuture(prepared);
            }
        };
        var profiler = InactiveProfiler.INSTANCE;
        reloaded.reload(barrier, level.getServer().getResourceManager(), profiler, profiler,
                Runnable::run, Runnable::run).join();
        var fresh = assertSandstone(helper, reloaded);
        helper.assertTrue(fresh.value() != live.value(), "RecipeManager reload reused the live sandstone recipe");
        helper.succeed();
    }

    private static RecipeHolder<GTRecipe> assertSandstone(GameTestHelper helper, RecipeManager manager) {
        var type = GTRecipeTypes.COMPRESSOR_RECIPES;
        var serializer = GTRecipeSerializers.COMPRESSOR;
        helper.assertTrue(BuiltInRegistries.RECIPE_TYPE.getHolderOrThrow(type.key()) == type.holder()
                        && BuiltInRegistries.RECIPE_SERIALIZER.getHolderOrThrow(serializer.key()) == serializer.holder(),
                "Compressor type and serializer must be registered with vanilla");
        var category = type.get().getCategory();
        helper.assertTrue(category.isDefault() && category.isXEIVisible()
                        && FabricRecipeRegistries.RECIPE_CATEGORIES.getHolderOrThrow(
                                net.minecraft.resources.ResourceKey.create(FabricRecipeRegistries.RECIPE_CATEGORY,
                                        category.getId())).value() == category
                        && type.get().group.equals("electric") && type.get().getDefaultDuration() == 200
                        && type.get().getDefaultEUt().equals(new EnergyStack(2))
                        && type.get().getMaxInputs(FabricRecipeRegistries.ITEM.get()) == 1
                        && type.get().getMaxOutputs(FabricRecipeRegistries.ITEM.get()) == 1
                        && type.get().getMaxInputs(FabricRecipeRegistries.EU.get()) == 1
                        && type.get().getMaxOutputs(FabricRecipeRegistries.EU.get()) == 0
                        && type.get().getSound() == GTSoundEntries.COMPRESSOR.holder(),
                "Compressor lost its native category, slot limits, builder presets or sound");
        var holder = manager.getAllRecipesFor(type.get()).stream().filter(recipe -> recipe.id().equals(SANDSTONE))
                .findFirst().orElseThrow(() -> new AssertionError("Compressor index omitted " + SANDSTONE));
        var recipe = holder.value();
        helper.assertTrue(manager.byKey(SANDSTONE).orElseThrow() == holder && SANDSTONE.equals(recipe.getId())
                        && recipe.getType() == type.get() && recipe.getSerializer() == serializer.get()
                        && recipe.recipeCategory == type.get().getCategory()
                        && recipe.recipeCategory.getRecipes(manager).stream().anyMatch(entry -> entry == holder),
                "Compressor lookup by ID, type or category did not return the same registered recipe");
        assertSandstoneItems(helper, recipe);
        var tickInput = recipe.tickInputs.get(FabricRecipeRegistries.EU.get());
        helper.assertTrue(recipe.duration == 300 && recipe.conditions.isEmpty()
                        && recipe.tickInputs.size() == 1 && tickInput != null && tickInput.size() == 1
                        && new EnergyStack(2).equals(tickInput.getFirst().content())
                        && tickInput.getFirst().chance() == 10000 && tickInput.getFirst().maxChance() == 10000
                        && recipe.getInputEUt().equals(new EnergyStack(2)) && recipe.tickOutputs.isEmpty()
                        && recipe.getOutputEUt().isEmpty(),
                "Production sandstone must take exactly 300 ticks at 2 EU/t");
        var output = recipe.outputs.get(FabricRecipeRegistries.ITEM.get()).getFirst();
        helper.assertTrue(recipe.inputChanceLogics.isEmpty() && recipe.outputChanceLogics.isEmpty()
                        && recipe.tickInputChanceLogics.isEmpty() && recipe.tickOutputChanceLogics.isEmpty()
                        && output.chance() == 10000 && output.maxChance() == 10000,
                "Production sandstone must have guaranteed output and default chance logic");
        return holder;
    }

    private static void assertSandstoneItems(GameTestHelper helper, GTRecipe recipe) {
        var item = FabricRecipeRegistries.ITEM.get();
        var inputs = recipe.inputs.get(item);
        var outputs = recipe.outputs.get(item);
        helper.assertTrue(recipe.inputs.size() == 1 && inputs != null && inputs.size() == 1
                        && recipe.outputs.size() == 1 && outputs != null && outputs.size() == 1,
                "Sandstone must use one input and one output in the registered item capability");
        var sand = RecipeContentType.ITEM.of(inputs.getFirst().content());
        var sandstone = RecipeContentType.ITEM.of(outputs.getFirst().content());
        helper.assertTrue(sand.count() == 4 && sand.test(new ItemStack(Items.SAND, 4))
                        && !sand.test(new ItemStack(Items.SAND, 3)) && !sand.test(new ItemStack(Items.RED_SAND, 4))
                        && sandstone.count() == 1 && sandstone.test(new ItemStack(Items.SANDSTONE)),
                "Sandstone payload must consume four sand and produce one sandstone");
    }

    private static JsonObject compressorCodecFixture() {
        return JsonParser.parseString("""
                {"type":"gtceu:compressor","duration":45,"category":"gtceu:compressor",
                  "inputs":{"gtceu:item":[{"content":{"ingredient":{"item":"minecraft:sand"},"count":4}}]},
                  "outputs":{"gtceu:item":[{"content":{"ingredient":{"item":"minecraft:sandstone"}},
                                              "chance":250,"maxChance":500}]},
                  "tickInputs":{"gtceu:eu":[{"content":{"voltage":16,"amperage":2}}]},
                  "recipeConditions":[{"type":"gtceu:dimension","dimension":"minecraft:overworld"}],
                  "outputChanceLogics":{"gtceu:item":"gtceu:and"},
                  "data":{"test_marker":"retained"},"groupColor":123,"keepSpoilingProgress":false,
                  "all_parallels":{"parallels":2,"subtickParallels":3,"batchParallels":4}}
                """).getAsJsonObject();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void compressorJsonAndWireDispatch(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var type = GTRecipeTypes.COMPRESSOR_RECIPES.get();
        var serializer = GTRecipeSerializers.COMPRESSOR.get();
        var json = compressorCodecFixture();
        var id = FabricRegistryBootstrap.id("compressor/codec_fixture");
        var recipe = (GTRecipe) Recipe.CODEC.parse(ops, json).getOrThrow();
        var holder = new RecipeHolder<>(id, recipe);
        var encoded = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        var fromJson = (GTRecipe) Recipe.CODEC.parse(ops, encoded).getOrThrow();
        helper.assertTrue(id.equals(recipe.getId()) && encoded.get("type").equals(json.get("type"))
                        && !encoded.has("id") && fromJson.getId() == null,
                "Compressor JSON must retain the dispatch ID, not serialize the recipe holder ID");

        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            RecipeHolder.STREAM_CODEC.encode(packet, holder);
            var fromWire = RecipeHolder.STREAM_CODEC.decode(packet);
            var synced = (GTRecipe) fromWire.value();
            helper.assertTrue(!packet.isReadable() && id.equals(fromWire.id()) && id.equals(synced.getId()),
                    "Vanilla recipe-holder sync lost the compressor ID or left unread bytes");
            for (var candidate : List.of(recipe, fromJson, synced)) {
                assertSandstoneItems(helper, candidate);
                var item = FabricRecipeRegistries.ITEM.get();
                var output = candidate.outputs.get(item).getFirst();
                helper.assertTrue(candidate.getType() == type && candidate.getSerializer() == serializer
                                && candidate.recipeCategory == type.getCategory() && candidate.duration == 45
                                && candidate.getInputEUt().equals(new EnergyStack(16, 2))
                                && candidate.outputChanceLogics.get(item) == ChanceLogic.AND.get()
                                && output.chance() == 250 && output.maxChance() == 500
                                && candidate.conditions.size() == 1
                                && candidate.conditions.getFirst() instanceof DimensionCondition dimension
                                && dimension.getDimension() == helper.getLevel().dimension() && !dimension.isReverse()
                                && candidate.data.getString("test_marker").equals("retained")
                                && candidate.groupColor == 123 && !candidate.keepSpoilingProgress
                                && candidate.parallels == 2 && candidate.subtickParallels == 3
                                && candidate.batchParallels == 4,
                        "Compressor recipe codec lost recipe metadata, energy or chance settings");
                helper.assertTrue(Recipe.CODEC.encodeStart(ops, candidate).getOrThrow().equals(encoded),
                        "Compressor JSON changed after decoding or syncing");
            }

            packet.clear();
            serializer.streamCodec().encode(packet, recipe);
            helper.assertTrue(packet.readResourceLocation().equals(type.getId()) && packet.readResourceLocation().equals(id),
                    "Native recipe payload must start with the recipe type and recipe ID");
        } finally {
            packet.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void compressorRejectsInvalidPayloads(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var serializer = GTRecipeSerializers.COMPRESSOR.get();
        var json = compressorCodecFixture();
        var unknownSerializer = json.deepCopy();
        unknownSerializer.addProperty("type", "gtceu:missing_compressor");
        var unknownCapability = json.deepCopy();
        var inputs = unknownCapability.getAsJsonObject("inputs");
        inputs.add("gtceu:missing_capability", inputs.remove("gtceu:item"));
        var unknownLogic = json.deepCopy();
        unknownLogic.getAsJsonObject("outputChanceLogics").addProperty("gtceu:item", "gtceu:missing_logic");
        var zeroCount = json.deepCopy();
        zeroCount.getAsJsonObject("inputs").getAsJsonArray("gtceu:item").get(0).getAsJsonObject()
                .getAsJsonObject("content").addProperty("count", 0);
        var negativeDuration = json.deepCopy();
        negativeDuration.addProperty("duration", -1);
        var unknownCategory = json.deepCopy();
        unknownCategory.addProperty("category", "gtceu:missing_category");
        var unknownCondition = json.deepCopy();
        unknownCondition.getAsJsonArray("recipeConditions").get(0).getAsJsonObject()
                .addProperty("type", "gtceu:missing_condition");
        for (var invalid : List.of(unknownSerializer, unknownCapability, unknownLogic, zeroCount, negativeDuration,
                unknownCategory, unknownCondition)) {
            helper.assertTrue(Recipe.CODEC.parse(ops, invalid).error().isPresent(),
                    "Compressor codec accepted invalid content: " + invalid);
        }
        var wrongType = json.deepCopy();
        wrongType.addProperty("type", "minecraft:crafting");
        helper.assertTrue(serializer.codec().codec().parse(ops, wrongType).error().isPresent(),
                "Compressor serializer accepted a vanilla recipe type");

        var recipe = (GTRecipe) Recipe.CODEC.parse(ops, json).getOrThrow();
        var holder = new RecipeHolder<>(FabricRegistryBootstrap.id("compressor/invalid_wire_fixture"), recipe);
        var validPacket = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        var invalidPacket = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            serializer.streamCodec().encode(validPacket, holder.value());
            validPacket.readResourceLocation();
            invalidPacket.writeResourceLocation(ResourceLocation.withDefaultNamespace("crafting"));
            invalidPacket.writeBytes(validPacket);
            try {
                serializer.streamCodec().decode(invalidPacket);
                helper.fail("Compressor payload accepted a vanilla recipe type on wire");
            } catch (DecoderException expected) {
                helper.assertTrue(expected.getMessage().contains("minecraft:crafting"),
                        "Compressor payload was rejected for a reason other than the substituted recipe type");
            }
        } finally {
            invalidPacket.release();
            validPacket.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    @SuppressWarnings("deprecation") // FIRST is deprecated but still a production registry entry.
    public void chanceLogicRegistryCodecs(GameTestHelper helper) {
        var registry = FabricRecipeRegistries.CHANCE_LOGICS;
        var access = helper.getLevel().registryAccess();
        var entries = List.of(ChanceLogic.OR, ChanceLogic.AND, ChanceLogic.FIRST, ChanceLogic.XOR, ChanceLogic.NONE);
        var paths = List.of("or", "and", "first", "xor", "none");
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.get(i);
                var id = FabricRegistryBootstrap.id(paths.get(i));
                var encoded = new JsonPrimitive(id.toString());
                var value = entry.get();
                helper.assertTrue(registry.getId(value) == i && entry.key().location().equals(id)
                                && entry.holder().isBound() && access.registryOrThrow(FabricRecipeRegistries.CHANCE_LOGIC)
                                .getHolderOrThrow(entry.key()) == entry.holder(),
                        "Chance logic is not bound in native order: " + id);
                helper.assertTrue(FabricRecipeRegistries.CHANCE_LOGIC_CODEC.parse(JsonOps.INSTANCE, encoded)
                                .getOrThrow() == value && FabricRecipeRegistries.CHANCE_LOGIC_CODEC
                                .encodeStart(JsonOps.INSTANCE, value).getOrThrow().equals(encoded),
                        "Chance logic name did not round-trip: " + id);

                FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC.encode(packet, value);
                helper.assertTrue(packet.readResourceLocation().equals(id) && !packet.isReadable(),
                        "Chance packet must carry the native resource key, not a numeric stand-in");
                packet.clear();
                packet.writeResourceLocation(id);
                helper.assertTrue(FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC.decode(packet) == value
                                && !packet.isReadable(), "Chance packet did not resolve the live registered instance");
                packet.clear();
            }
            var missing = ResourceLocation.fromNamespaceAndPath("gtceu", "missing_chance_test");
            helper.assertTrue(FabricRecipeRegistries.CHANCE_LOGIC_CODEC
                            .parse(JsonOps.INSTANCE, new JsonPrimitive(missing.toString())).error().isPresent(),
                    "An unknown chance logic must not silently decode to OR");
            packet.writeResourceLocation(missing);
            try {
                FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC.decode(packet);
                helper.fail("An unknown packet key must not silently resolve");
            } catch (IllegalStateException expected) {
                helper.assertTrue(expected.getMessage().contains(missing.toString()), "Unrelated packet error");
            }
        } finally {
            packet.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void machineRecipeContentCodecs(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var item = RecipeContentType.ITEM;
        var itemData = JsonParser.parseString("""
                {"content":{"ingredient":{"item":"minecraft:packed_mud"},"count":3},"chance":250,"maxChance":500}
                """);
        var packedMud = item.codec().parse(ops, itemData).getOrThrow();
        var sized = item.of(packedMud.content());
        helper.assertTrue(sized.count() == 3 && sized.test(new ItemStack(Items.PACKED_MUD, 3))
                        && !sized.test(new ItemStack(Items.PACKED_MUD, 2))
                        && !sized.test(new ItemStack(Items.MUD_BRICKS, 3))
                        && sized.getItems()[0].getCount() == 3 && packedMud.isChanced(),
                "Sized item payload did not check the count and item predicate");
        helper.assertTrue(item.codec().encodeStart(ops, packedMud).getOrThrow().equals(itemData)
                        && item.codec().parse(ops, JsonParser.parseString("""
                                {"content":{"ingredient":{"item":"minecraft:packed_mud"},"count":0}}
                                """)).error().isPresent(), "Item content shape or count validation differs");
        var defaultItem = item.codec().parse(ops, JsonParser.parseString("""
                {"content":{"ingredient":{"item":"minecraft:mud_bricks"}}}
                """)).getOrThrow();
        helper.assertTrue(item.of(defaultItem.content()).count() == 1 && !defaultItem.isChanced()
                        && defaultItem.chance() == 10000 && defaultItem.maxChance() == 10000
                        && item.codec().encodeStart(ops, defaultItem).getOrThrow().getAsJsonObject()
                                .getAsJsonObject("content").get("count").getAsInt() == 1,
                "Default payload counts and chance values are not native");

        var eu = RecipeContentType.EU;
        var fourEUt = eu.codec().parse(ops, JsonParser.parseString("{\"content\":4}")).getOrThrow();
        var multiAmp = eu.codec().parse(ops, JsonParser.parseString("""
                {"content":{"voltage":4294967296,"amperage":4},"chance":1234,"maxChance":4321}
                """)).getOrThrow();
        var modified = multiAmp.copyChanced(eu, ContentModifier.multiplier(2));
        helper.assertTrue(fourEUt.content().equals(new EnergyStack(4))
                        && eu.codec().encodeStart(ops, fourEUt).getOrThrow().getAsJsonObject().get("content").getAsLong() == 4
                        && eu.of(multiAmp.content()).getTotalEU() == 17179869184L
                        && modified.content().equals(new EnergyStack(8589934592L, 4))
                        && multiAmp.copy(eu, ContentModifier.multiplier(2)).equals(multiAmp)
                        && eu.codec().parse(ops, JsonParser.parseString("{\"content\":-1}")).error().isPresent()
                        && eu.codec().parse(ops, JsonParser.parseString("{\"content\":4,\"chance\":-1}")).error().isPresent(),
                "Energy payload lost scalar/full forms, chance validation, or voltage-only scaling");

        var ranged = IntProviderIngredient.of(new ItemStack(Items.MUD_BRICKS), UniformInt.of(2, 4));
        var rolledCount = ranged.rollSampledCount(RandomSource.create(77));
        var rangedContent = new Content(new SizedItemIngredient(ranged.toVanilla(), 1), 1000, 10000);
        var copied = (IntProviderIngredient) item.of(rangedContent.copy(item).content()).ingredient().getCustomIngredient();
        var parallel = item.of(rangedContent.copyChanced(item, ContentModifier.multiplier(3)).content());
        var scaled = (IntProviderIngredient) parallel.ingredient().getCustomIngredient();
        helper.assertTrue(copied != ranged && copied.getSampledCount() == rolledCount && parallel.count() == 1
                        && scaled.getCountProvider().getMinValue() == 6 && scaled.getCountProvider().getMaxValue() == 12
                        && scaled.getSampledCount() == -1,
                "Copy and parallel scaling lost ranged-ingredient state or scaled the wrong count");

        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            item.streamCodec().encode(packet, packedMud);
            eu.streamCodec().encode(packet, multiAmp);
            item.streamCodec().encode(packet, rangedContent);
            var networkItem = item.streamCodec().decode(packet);
            var networkEnergy = eu.streamCodec().decode(packet);
            var networkRanged = item.streamCodec().decode(packet);
            helper.assertTrue(networkItem.chance() == 250 && networkItem.maxChance() == 500
                            && item.of(networkItem.content()).test(new ItemStack(Items.PACKED_MUD, 3))
                            && item.of(networkItem.content()).count() == 3 && networkEnergy.equals(multiAmp)
                            && item.of(networkRanged.content()).ingredient().getCustomIngredient()
                            instanceof IntProviderIngredient synced && synced.getSampledCount() == rolledCount
                            && !packet.isReadable(), "Content stream lost typed values, sampling, or chance fields");
        } finally {
            packet.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    @SuppressWarnings("deprecation")
    public void chanceLogicRolls(GameTestHelper helper) {
        var type = RecipeContentType.ITEM;
        var mud = SizedItemIngredient.of(Items.PACKED_MUD, 3);
        var bricks = SizedItemIngredient.of(Items.MUD_BRICKS, 2);
        var a = new Content(mud, 25, 100);
        var b = new Content(bricks, 7500, 10000);
        var inputs = List.of(a, b);
        var cache = new Object2IntOpenHashMap<SizedItemIngredient>();

        cache.put(mud, 0);
        var batch = ChanceLogic.OR.get().roll(type, List.of(a), cache, 8);
        helper.assertTrue(batch.size() == 1 && type.of(batch.getFirst().content()).count() == 6 && cache.getInt(mud) == 0,
                "OR must batch guaranteed content by scaling its real item count");
        for (int i = 0; i < 7; i++) {
            helper.assertTrue(ChanceLogic.OR.get().roll(type, List.of(a), cache, 1).isEmpty(),
                    "OR emitted before reaching its cached chance threshold");
        }
        helper.assertTrue(ChanceLogic.OR.get().roll(type, List.of(a), cache, 1).equals(List.of(a))
                        && cache.getInt(mud) == 47, "OR did not carry the native remainder after a successful roll");

        cache.put(mud, 75);
        cache.put(bricks, 0);
        helper.assertTrue(ChanceLogic.AND.get().roll(type, inputs, cache, 1).isEmpty()
                        && cache.getInt(mud) == 38 && cache.getInt(bricks) == 3750,
                "AND produced partial output or discarded cached progress");
        cache.put(mud, 75);
        cache.put(bricks, 2500);
        helper.assertTrue(ChanceLogic.AND.get().roll(type, inputs, cache, 1).equals(inputs),
                "AND did not emit all entries when all succeeded");
        cache.put(mud, 75);
        cache.put(bricks, 2500);
        helper.assertTrue(ChanceLogic.FIRST.get().roll(type, inputs, cache, 1).equals(List.of(a))
                        && cache.getInt(bricks) == 2500, "FIRST must stop before touching a later success");
        cache.put(mud, 0);
        cache.put(bricks, 2500);
        helper.assertTrue(ChanceLogic.FIRST.get().roll(type, inputs, cache, 1).equals(List.of(b)),
                "FIRST did not advance after the first miss");

        var weighted = ChanceLogic.XOR.get().roll(type, inputs, cache, 4);
        helper.assertTrue(weighted.size() == 2 && weighted.get(0).chance() == 2500 && weighted.get(0).maxChance() == 10000
                        && weighted.get(0).content().equals(mud) && weighted.get(1).chance() == 7500
                        && type.of(weighted.get(1).content()).count() == 6,
                "XOR must normalize different chance scales and produce only its weighted share");
        cache.put(mud, 7500);
        cache.put(bricks, 2500);
        var single = ChanceLogic.XOR.get().roll(type, inputs, cache, 1);
        helper.assertTrue(single.size() == 1 && single.getFirst().content().equals(mud) && cache.getInt(bricks) == 2500,
                "XOR must stop after its single selected result");
        var beforeNone = cache.clone();
        helper.assertTrue(ChanceLogic.NONE.get().roll(type, inputs, cache, 4).isEmpty() && cache.equals(beforeNone),
                "NONE should emit nothing and leave the cache untouched");
        helper.succeed();
    }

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

    @GameTest(template = EMPTY_STRUCTURE)
    public void programmedCircuitDispatchAndSize(GameTestHelper helper) {
        var entry = ProgrammedCircuitItem.ENTRY;
        var serializer = GTIngredientTypes.INT_CIRCUIT_INGREDIENT;
        var zero = new ItemStack(entry.get());
        var tuned = ProgrammedCircuitItem.stack(32);
        tuned.set(DataComponents.CUSTOM_NAME, Component.literal("Marked"));
        helper.assertTrue(BuiltInRegistries.ITEM.getHolderOrThrow(entry.key()) == entry.holder()
                        && zero.is(TagKey.create(Registries.ITEM, ResourceLocation.parse("gtceu:skip_item_detector")))
                        && CustomIngredientSerializer.get(ResourceLocation.parse("gtceu:circuit")) == serializer,
                "Native circuit item, tag, or serializer is not live");
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (int configuration : List.of(0, 1, 32)) {
            String json = """
                    {"fabric:type":"gtceu:circuit","configuration":%d}
                    """.formatted(configuration);
            var input = decodeIngredient(helper, json);
            var wrongItem = new ItemStack(Items.STICK);
            wrongItem.set(GTDataComponents.CIRCUIT_CONFIG.get(), configuration);
            for (var ingredient : List.of(input, syncIngredient(helper, input), IntCircuitIngredient.circuit(configuration))) {
                helper.assertTrue(ingredient.requiresTesting() && ingredient.test(ProgrammedCircuitItem.stack(configuration))
                                && !ingredient.test(ItemStack.EMPTY) && !ingredient.test(wrongItem)
                                && ingredient.test(zero) == (configuration == 0)
                                && ingredient.test(tuned) == (configuration == 32)
                                && ingredient.getItems().length == 1
                                && ProgrammedCircuitItem.configuration(ingredient.getItems()[0]) == configuration,
                        "Circuit dispatch lost item/config matching, the zero default, or display stack");
                helper.assertTrue(Ingredient.CODEC_NONEMPTY.encodeStart(ops, ingredient).getOrThrow().equals(JsonParser.parseString(json)),
                        "Circuit JSON lost its configuration");
            }
        }
        for (String invalid : List.of("-1", "33", "[]")) {
            helper.assertTrue(Ingredient.CODEC_NONEMPTY.parse(ops, JsonParser.parseString("""
                    {"fabric:type":"gtceu:circuit","configuration":%s}
                    """.formatted(invalid))).error().isPresent(), "Invalid circuit JSON accepted: " + invalid);
        }
        var sized = SizedItemIngredient.NESTED_CODEC.parse(ops, JsonParser.parseString("""
                {"ingredient":{"fabric:type":"gtceu:circuit","configuration":32},"count":2}
                """)).getOrThrow();
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            SizedItemIngredient.STREAM_CODEC.encode(packet, sized);
            var synced = SizedItemIngredient.STREAM_CODEC.decode(packet);
            helper.assertTrue(!packet.isReadable() && synced.count() == 2 && synced.test(tuned.copyWithCount(3))
                            && !synced.test(tuned) && !synced.test(zero.copyWithCount(2))
                            && synced.getItems()[0].getCount() == 2 && synced.ingredient().getItems()[0].getCount() == 1,
                    "Sized circuit packet lost custom predicate, minimum count, or display isolation");
        } finally {
            packet.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void programmedCircuitMenuSync(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var data = PlayerInventoryGuiData.of(player, InventoryTypes.PLAYER, null, 0);
        var initial = ProgrammedCircuitItem.stack(5).copyWithCount(3);
        initial.set(DataComponents.CUSTOM_NAME, Component.literal("Keep me"));
        data.setUsedItemStack(initial);
        var sync = new PanelSyncManager(new ModularSyncManager(false), true);
        ProgrammedCircuitItem.ENTRY.get().buildUI(data, sync, null);
        var slot = (IntSyncValue) sync.findSyncHandlerNullable("circuit_slot", 0);
        helper.assertTrue(slot != null && slot.getIntValue() == 5, "Native selector did not bind the original slot");
        slot.setIntValue(32, true, false);
        var adjusted = data.getUsedItemStack();
        helper.assertTrue(ProgrammedCircuitItem.configuration(adjusted) == 32 && adjusted.getCount() == 3
                        && adjusted.get(DataComponents.CUSTOM_NAME).equals(initial.get(DataComponents.CUSTOM_NAME))
                        && ProgrammedCircuitItem.configuration(initial) == 5,
                "Selector failed to update the inventory independently of name and count");
        slot.setIntValue(33, true, false);
        helper.assertTrue(data.getUsedItemStack() == adjusted, "Selector accepted an out-of-range setting");
        var replacement = new ItemStack(Items.STICK);
        data.setUsedItemStack(replacement);
        slot.setIntValue(1, true, false);
        helper.assertTrue(data.getUsedItemStack() == replacement, "Selector mutated a replacement item");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void craftingResourceConditionsAndReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var live = assertConditionalCircuitRecipe(helper, level.getRecipeManager());
        // Re-run Fabric's actual RecipeManager reload without changing other GameTests' data.
        var fresh = new RecipeManager(level.registryAccess());
        var barrier = new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T prepared) {
                return CompletableFuture.completedFuture(prepared);
            }
        };
        var profiler = InactiveProfiler.INSTANCE;
        fresh.reload(barrier, level.getServer().getResourceManager(), profiler, profiler, Runnable::run, Runnable::run).join();
        helper.assertTrue(live != assertConditionalCircuitRecipe(helper, fresh), "Resource reload did not re-decode the recipe");
        helper.succeed();
    }

    private static StrictShapedRecipe assertConditionalCircuitRecipe(GameTestHelper helper, RecipeManager manager) {
        var trueId = ResourceLocation.parse("gtceu_fabric_gametest:condition_circuit_true");
        var falseId = ResourceLocation.parse("gtceu_fabric_gametest:condition_circuit_false");
        var resourceManager = helper.getLevel().getServer().getResourceManager();
        helper.assertTrue(resourceManager.getResource(falseId.withPath(path -> "recipe/" + path + ".json")).isPresent()
                        && manager.byKey(falseId).isEmpty(), "False-conditioned file was missing or incorrectly loaded");
        var recipe = (StrictShapedRecipe) manager.byKey(trueId).orElseThrow().value();
        var first = ProgrammedCircuitItem.stack(32);
        first.set(DataComponents.CUSTOM_NAME, Component.literal("Subset"));
        var second = ProgrammedCircuitItem.stack(1);
        var extra = second.copy();
        extra.set(DataComponents.CUSTOM_NAME, Component.literal("Not exact"));
        var input = CraftingInput.of(2, 1, List.of(first, second));
        helper.assertTrue(recipe.matches(input, helper.getLevel())
                        && !recipe.matches(CraftingInput.of(2, 1, List.of(second, first)), helper.getLevel())
                        && !recipe.matches(CraftingInput.of(2, 1, List.of(first, extra)), helper.getLevel())
                        && ProgrammedCircuitItem.configuration(recipe.assemble(input, helper.getLevel().registryAccess())) == 7,
                "True-conditioned crafting did not preserve asymmetric, subset, exact, or result component semantics");
        return recipe;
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
