package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.RecipeContentType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.ExDataComponentIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;

public final class RecipeRegistrationGameTest implements FabricGameTest {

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
