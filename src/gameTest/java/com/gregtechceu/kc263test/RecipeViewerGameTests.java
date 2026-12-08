package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;
import com.gregtechceu.gtceu.port.recipe.GTRecipeViewerSnapshot;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.fluids.crafting.display.FluidStackContentsFactory;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.payload.RecipeContentPayload;
import net.neoforged.neoforge.registries.RegisterEvent;

import io.netty.buffer.Unpooled;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;

final class RecipeViewerGameTests {

    private static final String PACK = "n16-viewer";
    private static final ResourceKey<Recipe<?>> ELECTROLYSIS = ResourceKey.create(Registries.RECIPE,
            GTCEu.id("electrolyzer/bone_meal_electrolysis"));
    private static final Set<RecipeType<?>> SCOPE = Set.of(GTRecipeTypes.COMPRESSOR_RECIPES,
            GTRecipeTypes.ELECTROLYZER_RECIPES, GTRecipeTypes.EXTRACTOR_RECIPES);

    private RecipeViewerGameTests() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(GTCEu.id("kc263test:recipe_viewer_sync"), RecipeViewerGameTests::test)));
    }

    private static void test(GameTestHelper test) {
        var server = test.getLevel().getServer();
        test.assertTrue(FMLEnvironment.getDist() == Dist.DEDICATED_SERVER && server.getPlayerList().getPlayers().isEmpty(),
                "This is a physically dedicated, no-client witness");
        var publications = new ArrayList<GTRecipeViewerSnapshot>();
        Consumer<OnDatapackSyncEvent> capture = event -> {
            if (event.getPlayerList().getServer() == server && event.getPlayer() == null) {
                test.assertTrue(event.getRecipeTypesToSend().equals(SCOPE), "Wrong loader sync scope");
                publications.add(roundTrip(test, event));
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, capture);
        try {
            var baseline = List.copyOf(server.getPackRepository().getSelectedIds());
            server.reloadResources(baseline).join();
            var original = publications.getFirst();
            assertCanonical(test, original);

            var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
            var mask = pack.resolve("data/gtceu/recipe/extractor/snowball_extraction.json");
            var addon = pack.resolve("data/kc263test/recipe/addon_compressor.json");
            Files.createDirectories(mask.getParent());
            Files.createDirectories(addon.getParent());
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"description":"N16 viewer probe","min_format":[121,0],"max_format":[121,0]}}
                    """);
            var recipeFiles = FileToIdConverter.registry(Registries.RECIPE);
            var resources = server.getResourceManager();
            try (var reader = resources.openAsReader(recipeFiles.idToFile(GTCEu.id("extractor/snowball_extraction")))) {
                var json = JsonParser.parseReader(reader).getAsJsonObject();
                var conditions = new JsonArray();
                var never = new JsonObject();
                never.addProperty("type", "neoforge:never");
                conditions.add(never);
                json.add("neoforge:conditions", conditions);
                Files.writeString(mask, json.toString());
            }
            try (var source = resources.open(recipeFiles.idToFile(GTCEu.id("compressor/sandstone")))) {
                Files.copy(source, addon);
            }
            server.getPackRepository().reload();
            var enabled = new ArrayList<>(baseline);
            enabled.add("file/" + PACK);
            server.reloadResources(enabled).join();

            var changed = publications.get(1);
            var changedIds = changed.entries().stream().map(GTRecipeViewerSnapshot.Entry::id).toList();
            test.assertTrue(changedIds.equals(
                    List.of(GTCEu.id("gtceu:compressor/sandstone"), GTCEu.id("kc263test:addon_compressor"),
                            ELECTROLYSIS.identifier())),
                    "Replacement must remove masked recipes and retain addon IDs of a scoped type: " + changedIds);
            test.assertTrue(changed.entries().getFirst().equals(original.entries().getFirst()),
                    "Extractor removal and addon sync must not alter the canonical Compressor row");
            assertCanonical(test, original);

            Files.writeString(addon, "{\"type\":\"kc263test:missing_serializer\"}");
            boolean failed = false;
            try {
                server.reloadResources(enabled).join();
            } catch (CompletionException expected) {
                failed = true;
            }
            test.assertTrue(failed && publications.size() == 2, "Failed reload published a new recipe snapshot");

            server.reloadResources(baseline).join();
            test.assertTrue(publications.size() == 3, "Expected one publication for each completed reload");
            assertCanonical(test, publications.getLast());
            test.succeed();
        } catch (IOException e) {
            throw new IllegalStateException("Could not stage N16 reload pack", e);
        } finally {
            NeoForge.EVENT_BUS.unregister(capture);
        }
    }

    @SuppressWarnings("UnstableApiUsage") // Exercise the exact NeoForge payload without opening a socket.
    private static GTRecipeViewerSnapshot roundTrip(GameTestHelper test, OnDatapackSyncEvent event) {
        var server = event.getPlayerList().getServer();
        var manager = server.getRecipeManager();
        var sign = ResourceKey.create(Registries.RECIPE, GTCEu.id("shaped/rubber_sign_stick"));
        test.assertTrue(manager.byKey(sign).isPresent(), "Missing out-of-scope crafting recipe witness");

        var payload = RecipeContentPayload.create(event.getRecipeTypesToSend(), manager.recipeMap());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess(), ConnectionType.NEOFORGE);
        try {
            RecipeContentPayload.STREAM_CODEC.encode(buffer, payload);
            var decoded = RecipeContentPayload.STREAM_CODEC.decode(buffer);
            test.assertTrue(!buffer.isReadable() && decoded.recipeTypes().equals(SCOPE)
                    && decoded.recipes().stream().allMatch(holder -> holder.value() instanceof GTRecipe recipe
                        && recipe.getId() == null && SCOPE.contains(recipe.getType())),
                    "Expected a fully decoded, scoped native payload without mutating GT recipe IDs");
            var recipes = RecipeMap.createClient(decoded.recipes());
            test.assertTrue(recipes.byKey(sign) == null && GTRecipeViewerSnapshot.from(Set.of(), recipes).entries().isEmpty(),
                    "Vanilla crafting or an unrequested type leaked into the viewer slice");
            var nativeHolder = manager.byKey(ELECTROLYSIS).orElseThrow();
            var published = GTRecipeSnapshot.current(server).orElseThrow();
            test.assertTrue(published.byId().get(ELECTROLYSIS.identifier()) == nativeHolder
                    && nativeHolder.value() instanceof GTRecipe recipe && ELECTROLYSIS.identifier().equals(recipe.getId())
                    && recipe.getType() == GTRecipeTypes.ELECTROLYZER_RECIPES,
                    "Sync must source the Electrolyzer recipe from the committed native generation");
            var synced = GTRecipeViewerSnapshot.from(decoded.recipeTypes(), recipes);
            var electrolyzer = synced.entries().stream().filter(entry -> entry.id().equals(ELECTROLYSIS.identifier()))
                    .findFirst().orElseThrow();
            var nativeView = GTRecipeViewerSnapshot.from(event.getRecipeTypesToSend(),
                    RecipeMap.createClient(List.of(nativeHolder))).entries().getFirst();
            test.assertTrue(electrolyzer.equals(nativeView), "Native Electrolyzer row changed across the reload payload codec");
            assertElectrolysis(test, electrolyzer);
            return synced;
        } finally {
            buffer.release();
        }
    }

    private static void assertCanonical(GameTestHelper test, GTRecipeViewerSnapshot snapshot) {
        var entries = snapshot.entries();
        test.assertTrue(entries.size() == 3 && entries.get(1).id().equals(ELECTROLYSIS.identifier()),
                "Expected Compressor, Electrolyzer and Extractor in type order");
        var compressor = entries.getFirst();
        var extractor = entries.getLast();
        var context = SlotDisplayContext.fromLevel(test.getLevel());
        var sand = compressor.inputs().getFirst();
        var sandstone = compressor.outputs().getFirst();
        test.assertTrue(compressor.id().equals(GTCEu.id("compressor/sandstone"))
                && compressor.type().equals(GTCEu.id("compressor")) && compressor.category().equals(compressor.type())
                && compressor.duration() == 300 && compressor.inputEUt().equals(new EnergyStack(2, 1))
                && sand.capability().equals(ItemRecipeCapability.CAP.id) && sand.amount() == 4
                && sand.display().resolveForFirstStack(context).is(Items.SAND)
                && sandstone.amount() == 1 && sandstone.display().resolveForFirstStack(context).is(Items.SANDSTONE),
                "Compressor viewer fields lost or incorrect");
        var snowball = extractor.inputs().getFirst();
        var water = extractor.outputs().getFirst();
        test.assertTrue(extractor.id().equals(GTCEu.id("extractor/snowball_extraction"))
                && extractor.type().equals(GTCEu.id("extractor")) && extractor.category().equals(extractor.type())
                && extractor.duration() == 32 && extractor.inputEUt().equals(new EnergyStack(4, 1))
                && snowball.amount() == 1 && snowball.display().resolveForFirstStack(context).is(Items.SNOWBALL)
                && water.capability().equals(FluidRecipeCapability.CAP.id) && water.amount() == 250
                && water.display().resolve(context, FluidStackContentsFactory.INSTANCE)
                        .anyMatch(stack -> stack.getFluid() == Fluids.WATER),
                "Extractor viewer fields lost or incorrect");
    }

    private static void assertElectrolysis(GameTestHelper test, GTRecipeViewerSnapshot.Entry entry) {
        test.assertTrue(entry.id().equals(ELECTROLYSIS.identifier()) && entry.type().equals(GTCEu.id("electrolyzer"))
                && entry.category().equals(entry.type()) && entry.duration() == 96
                && entry.inputs().size() == 1 && entry.outputs().size() == 1
                && entry.tickInputs().isEmpty() && entry.tickOutputs().isEmpty()
                && entry.inputEUt().equals(new EnergyStack(26, 1)) && entry.outputEUt().equals(EnergyStack.EMPTY),
                "Incorrect native bone meal electrolysis viewer fields: " + entry);
        var context = SlotDisplayContext.fromLevel(test.getLevel());
        var maxChance = ChanceLogic.getMaxChancedValue();
        var input = entry.inputs().getFirst();
        var output = entry.outputs().getFirst();
        var calciumDust = BuiltInRegistries.ITEM.get(GTCEu.id("calcium_dust")).orElseThrow().value();
        test.assertTrue(input.capability().equals(ItemRecipeCapability.CAP.id) && input.amount() == 3
                && input.display().resolveForFirstStack(context).is(Items.BONE_MEAL)
                && input.chance() == maxChance && input.maxChance() == maxChance
                && output.capability().equals(ItemRecipeCapability.CAP.id) && output.amount() == 1
                && output.display().resolveForFirstStack(context).is(calciumDust)
                && output.chance() == maxChance && output.maxChance() == maxChance,
                "Electrolyzer item slots lost or incorrect: " + entry);
    }
}
