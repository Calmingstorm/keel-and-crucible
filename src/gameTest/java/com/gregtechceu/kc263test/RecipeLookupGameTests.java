package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

final class RecipeLookupGameTests {

    private static final ResourceKey<Recipe<?>> SANDSTONE = key("compressor/sandstone");
    private static final ResourceKey<Recipe<?>> SNOWBALL = key("extractor/snowball_extraction");
    private static final ResourceKey<Recipe<?>> EARLIER = key("compressor/aaa_n15_order_probe");
    private static final String PACK = "n15-lookup-probe";

    private RecipeLookupGameTests() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "recipe_lookup"), test -> {
                    try {
                        testLookup(test);
                    } catch (IOException e) {
                        throw new UncheckedIOException("Could not stage the disposable lookup test pack", e);
                    }
                })));
    }

    private static void testLookup(GameTestHelper test) throws IOException {
        var server = test.getLevel().getServer();
        var compressor = GTRecipeTypes.COMPRESSOR_RECIPES;
        var extractor = GTRecipeTypes.EXTRACTOR_RECIPES;
        test.assertTrue(BuiltInRegistries.RECIPE_TYPE.getValue(compressor.id) == compressor
                && BuiltInRegistries.RECIPE_TYPE.getValue(extractor.id) == extractor
                && BuiltInRegistries.RECIPE_TYPE.getId(compressor) < BuiltInRegistries.RECIPE_TYPE.getId(extractor),
                "Canonical parent types were not registered in Compressor/Extractor order");

        var initial = generation(test, 1);
        var sandstone = checkSandstone(test, initial, 4, 300, 2);
        checkSnowball(test, initial);
        checkInputs(test, initial, 4);

        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
        var recipeDir = pack.resolve("data/gtceu/recipe/compressor");
        var overridden = recipeDir.resolve("sandstone.json");
        var earlier = recipeDir.resolve("aaa_n15_order_probe.json");
        Files.createDirectories(recipeDir);
        Files.writeString(pack.resolve("pack.mcmeta"), """
                {"pack":{"description":"N15 lookup reload probe","min_format":[121,0],"max_format":[121,0]}}
                """);
        // Only the disposable test pack supplies overrides/duplicates. Both are decoded through
        // the same native serializer and committed by the server, never injected into the lookup.
        var override = """
                {"type":"gtceu:compressor","duration":73,
                 "inputs":{"gtceu:item":[{"content":{"ingredient":"minecraft:sand","count":5}}]},
                 "outputs":{"gtceu:item":[{"content":{"ingredient":"minecraft:sandstone","count":1}}]},
                 "tickInputs":{"gtceu:eu":[{"content":7}]}}
                """;
        Files.writeString(overridden, override);
        Files.writeString(earlier, override);
        var enabled = new ArrayList<>(server.getPackRepository().getSelectedIds());
        var packId = "file/" + PACK;
        server.getPackRepository().reload();
        test.assertTrue(server.getPackRepository().isAvailable(packId), "Disposable datapack not found");
        enabled.add(packId);
        server.reloadResources(enabled).join();

        var reloaded = generation(test, 2);
        var newSandstone = checkSandstone(test, reloaded, 5, 73, 7);
        var earlierHolder = live(test, reloaded, EARLIER);
        var matching = reloaded.lookup().matchingItemInput(compressor, new ItemStack(Items.SAND, 5));
        test.assertTrue(matching.size() == 2 && matching.getFirst() == earlierHolder && matching.getLast() == newSandstone,
                "Same-parent, same-input candidates did not follow canonical registration order");
        checkSnowball(test, reloaded);
        checkInputs(test, reloaded, 5);
        test.assertTrue(reloaded != initial && newSandstone != sandstone
                && initial.lookup().matchingItemInput(compressor, new ItemStack(Items.SAND, 4)).getFirst() == sandstone
                && ((GTRecipe) sandstone.value()).duration == 300,
                "Reload reused a holder or changed a retained generation");

        Files.delete(overridden);
        Files.delete(earlier);
        server.reloadResources(enabled).join();
        var restored = generation(test, 3);
        checkSandstone(test, restored, 4, 300, 2);
        checkSnowball(test, restored);
        checkInputs(test, restored, 4);
        test.assertTrue(!restored.byId().containsKey(EARLIER.identifier())
                && restored.lookup().registered(compressor).stream().noneMatch(holder -> holder.id().equals(EARLIER))
                && restored.byId().keySet().equals(initial.byId().keySet()),
                "Removed recipe leaked into the restored generation");
        test.succeed();
    }

    private static GTRecipeSnapshot generation(GameTestHelper test, long expected) {
        var server = test.getLevel().getServer();
        var snapshot = GTRecipeSnapshot.current(server).orElseThrow();
        var nativeOrder = server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE).listElements()
                .map(holder -> holder.key().identifier()).toList();
        test.assertTrue(snapshot.generation() == expected && List.copyOf(snapshot.byId().keySet()).equals(nativeOrder),
                "Snapshot did not preserve the frozen recipe registry registration sequence");
        test.assertTrue(nativeOrder.indexOf(SANDSTONE.identifier()) < nativeOrder.indexOf(SNOWBALL.identifier()),
                "Canonical sandstone/snowball order changed");
        return snapshot;
    }

    private static RecipeHolder<?> checkSandstone(GameTestHelper test, GTRecipeSnapshot snapshot, int sandCount,
                                                   int ticks, int eut) {
        var live = live(test, snapshot, SANDSTONE);
        var lookup = snapshot.lookup();
        var compressor = GTRecipeTypes.COMPRESSOR_RECIPES;
        test.assertTrue(lookup.matchingItemInput(compressor, new ItemStack(Items.SAND, sandCount)).stream()
                .anyMatch(holder -> holder == live), "Sand did not resolve to the live Compressor recipe");
        var recipe = (GTRecipe) live.value();
        var sandstone = ItemRecipeCapability.CAP.of(recipe.outputs.get(ItemRecipeCapability.CAP).getFirst().content());
        test.assertTrue(recipe.getType() == compressor && recipe.recipeCategory.getRecipeType() == compressor
                && sandstone.count() == 1 && sandstone.test(new ItemStack(Items.SANDSTONE))
                && recipe.duration == ticks && recipe.getInputEUt().equals(new EnergyStack(eut))
                && recipe.tickOutputs.isEmpty(), "Wrong Compressor parent, output, duration, or tick I/O");
        return live;
    }

    private static void checkSnowball(GameTestHelper test, GTRecipeSnapshot snapshot) {
        var live = live(test, snapshot, SNOWBALL);
        var extractor = GTRecipeTypes.EXTRACTOR_RECIPES;
        var matching = snapshot.lookup().matchingItemInput(extractor, new ItemStack(Items.SNOWBALL));
        test.assertTrue(matching.size() == 1 && matching.getFirst() == live,
                "Snowball did not resolve to the live Extractor recipe");
        var recipe = (GTRecipe) live.value();
        var water = FluidRecipeCapability.CAP.of(recipe.outputs.get(FluidRecipeCapability.CAP).getFirst().content());
        test.assertTrue(recipe.getType() == extractor && recipe.recipeCategory.getRecipeType() == extractor
                && water.amount() == 250 && water.test(new FluidStack(Fluids.WATER, 250))
                && recipe.duration == 32 && recipe.getInputEUt().equals(new EnergyStack(4))
                && recipe.tickOutputs.isEmpty(), "Wrong Extractor parent, output, duration, or tick I/O");
    }

    private static void checkInputs(GameTestHelper test, GTRecipeSnapshot snapshot, int sandCount) {
        var lookup = snapshot.lookup();
        var compressor = GTRecipeTypes.COMPRESSOR_RECIPES;
        var extractor = GTRecipeTypes.EXTRACTOR_RECIPES;
        test.assertTrue(lookup.matchingItemInput(compressor, new ItemStack(Items.SAND, sandCount - 1)).isEmpty()
                && lookup.matchingItemInput(compressor, new ItemStack(Items.RED_SAND, sandCount)).isEmpty()
                && lookup.matchingItemInput(compressor, new ItemStack(Items.SNOWBALL)).isEmpty()
                && lookup.matchingItemInput(extractor, new ItemStack(Items.SAND, sandCount)).isEmpty()
                && lookup.matchingItemInput(extractor, ItemStack.EMPTY).isEmpty(),
                "Lookup ignored size, item identity, or parent type boundaries");
    }

    private static RecipeHolder<?> live(GameTestHelper test, GTRecipeSnapshot snapshot, ResourceKey<Recipe<?>> key) {
        var server = test.getLevel().getServer();
        var holder = server.getRecipeManager().byKey(key).orElseThrow();
        var nativeEntry = server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE).getOrThrow(key);
        test.assertTrue(snapshot.byId().get(key.identifier()) == holder && nativeEntry.value() == holder.value()
                && holder.value() instanceof GTRecipe recipe && key.identifier().equals(recipe.getId()),
                "Lookup did not use the native GT value and final manager holder: " + key.identifier());
        return holder;
    }

    private static ResourceKey<Recipe<?>> key(String path) {
        return ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("gtceu", path));
    }
}
