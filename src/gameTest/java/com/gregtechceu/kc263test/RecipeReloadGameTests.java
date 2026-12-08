package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.port.NeoForgePort;
import com.gregtechceu.gtceu.port.recipe.GTRecipePack;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class RecipeReloadGameTests {

    private static final Identifier SIGN = NeoForgePort.id("shaped/rubber_sign_stick");
    private static final Identifier TNT = Identifier.withDefaultNamespace("tnt");
    private static final Identifier COMPRESSOR = NeoForgePort.id("compressor/sandstone");
    private static final Identifier EXTRACTOR = NeoForgePort.id("extractor/snowball_extraction");
    private static final Identifier SMALL_DUST = NeoForgePort.id("shaped/small_dust_assembling_sodium");
    private static final Identifier TINY_DUST = NeoForgePort.id("shaped/tiny_dust_assembling_sodium");
    private static final Identifier ADDON = Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "recipe_generation_probe");
    private static final Identifier OTHER_SIGN = Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "other_sign");
    private static final String PACK = "file/n02-priority";
    private static final String SIGN_OVERRIDE = """
            {"type":"minecraft:crafting_shaped","show_notification":false,
             "pattern":["PPP","PPP"," S "],"key":{"P":"gtceu:rubber_planks","S":"#c:rods/wooden"},
             "result":{"id":"gtceu:rubber_sign","count":7}}
            """;

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "recipe_reload"), RecipeReloadGameTests::testReload)));
    }

    private static void testReload(GameTestHelper test) {
        var server = test.getLevel().getServer();
        var enabled = new ArrayList<>(server.getPackRepository().getSelectedIds());
        enabled.add(PACK);
        var initial = checkGeneration(test, 1, 3);
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("n02-priority");
        var sign = pack.resolve("data/gtceu/recipe/shaped/rubber_sign_stick.json");
        var tnt = pack.resolve("data/minecraft/recipe/tnt.json");
        var machine = pack.resolve("data/gtceu/recipe/compressor/sandstone.json");
        var smallTag = pack.resolve("data/c/tags/item/small_dusts/sodium.json");
        var otherSign = pack.resolve("data/kc263test/recipe/other_sign.json");
        var priority = pack.resolve("data/neoforge/recipe_priorities.json");
        var sandstone = (GTRecipe) initial.byId().get(COMPRESSOR).value();
        var snowball = (GTRecipe) initial.byId().get(EXTRACTOR).value();
        test.assertTrue(sandstone.duration == 300 && snowball.duration == 32, "wrong canonical machine recipes");
        var recipeFiles = FileToIdConverter.registry(Registries.RECIPE);
        test.assertTrue(server.getResourceManager().getResource(recipeFiles.idToFile(COMPRESSOR)).isEmpty()
                && server.getResourceManager().getResource(recipeFiles.idToFile(EXTRACTOR)).isEmpty(),
                "a static copy shadows runtime machine generation");
        assertDust(test, initial, SMALL_DUST, 2, NeoForgePort.id("small_sodium_dust"));
        assertDust(test, initial, TINY_DUST, 3, NeoForgePort.id("tiny_sodium_dust"));
        test.assertTrue(!initial.byId().containsKey(NeoForgePort.id("shaped/small_dust_assembling_actinium")),
                "absent material form acquired a manufactured recipe");

        var duplicate = new AtomicBoolean();
        Consumer<GTRecipePack.Generate> addon = event -> {
            event.add(ADDON, snowball);
            if (duplicate.get()) event.add(COMPRESSOR, sandstone);
        };

        try {
            Files.createDirectories(sign.getParent());
            Files.createDirectories(tnt.getParent());
            Files.createDirectories(machine.getParent());
            Files.createDirectories(smallTag.getParent());
            Files.createDirectories(otherSign.getParent());
            Files.createDirectories(priority.getParent());
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"description":"N02 priority probe","min_format":[121,0],"max_format":[121,0]}}
                    """);
            Files.writeString(tnt, """
                    {"type":"minecraft:crafting_shapeless","ingredients":["minecraft:dirt"],
                     "result":{"id":"minecraft:tnt"}}
                    """);
            Files.writeString(sign, SIGN_OVERRIDE);
            Files.writeString(otherSign, SIGN_OVERRIDE);
            writePriority(priority, OTHER_SIGN);
            var override = Recipe.DIRECT_CODEC.encodeStart(server.registryAccess().createSerializationContext(JsonOps.INSTANCE),
                    sandstone).getOrThrow().getAsJsonObject();
            override.addProperty("duration", 42);
            Files.writeString(machine, override.toString());
            Files.writeString(smallTag, "{\"replace\":true,\"values\":[\"minecraft:sugar\"]}");
            server.getPackRepository().reload();
            test.assertTrue(server.getPackRepository().isAvailable(PACK), "file pack was not discovered");
            NeoForge.EVENT_BUS.addListener(GTRecipePack.Generate.class, addon);
            try {
                server.reloadResources(enabled).join();
            } finally {
                NeoForge.EVENT_BUS.unregister(addon);
            }
            var overridden = checkGeneration(test, 2, 7);
            test.assertTrue(server.getResourceManager().getResource(recipeFiles.idToFile(TNT)).orElseThrow()
                    .sourcePackId().equals(PACK), "valid higher TNT fixture was not selected");
            test.assertTrue(((GTRecipe) overridden.byId().get(COMPRESSOR).value()).duration == 42,
                    "winning machine override did not replace the generated recipe");
            test.assertTrue(((GTRecipe) overridden.byId().get(ADDON).value()).duration == 32,
                    "game-bus generator's separate namespace did not load");
            assertDust(test, overridden, SMALL_DUST, 2, Identifier.withDefaultNamespace("sugar"));
            assertDust(test, overridden, TINY_DUST, 3, NeoForgePort.id("tiny_sodium_dust"));
            assertSignPriority(test, OTHER_SIGN);

            // Keep the pack and its TNT candidate enabled when dropping the sign override.
            Files.delete(sign);
            Files.delete(machine);
            Files.delete(smallTag);
            writePriority(priority, SIGN);
            server.reloadResources(enabled).join();
            var restored = checkGeneration(test, 3, 3);
            test.assertTrue(initial != overridden && overridden != restored, "snapshot object was reused");
            var expectedRestored = new HashSet<>(initial.byId().keySet());
            expectedRestored.add(OTHER_SIGN);
            test.assertTrue(restored.byId().keySet().equals(expectedRestored), "registered IDs drifted on reload");
            test.assertTrue(signCount(initial) == 3 && signCount(overridden) == 7, "old snapshots were mutated");
            test.assertTrue(((GTRecipe) restored.byId().get(COMPRESSOR).value()).duration == 300
                    && restored.byId().get(COMPRESSOR) != initial.byId().get(COMPRESSOR),
                    "generated machine fallback was not rebuilt");
            assertDust(test, restored, SMALL_DUST, 2, NeoForgePort.id("small_sodium_dust"));
            assertSignPriority(test, SIGN);

            Files.delete(otherSign);
            Files.delete(priority);
            Files.writeString(sign, SIGN_OVERRIDE.replaceFirst("\\{", "{\"neoforge:conditions\":[{\"type\":\"neoforge:never\"}],"));
            Files.writeString(smallTag, "{\"replace\":true,\"values\":[]}");
            server.reloadResources(enabled).join();
            var masked = GTRecipeSnapshot.current(server).orElseThrow();
            test.assertTrue(masked.generation() == 4 && !masked.byId().containsKey(SIGN)
                    && server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, SIGN)).isEmpty(),
                    "false top condition incorrectly fell back to the generated recipe");
            test.assertTrue(!masked.byId().containsKey(SMALL_DUST) && masked.byId().containsKey(TINY_DUST),
                    "cleared incoming tag kept its generated recipe or removed the untouched recipe");

            // A malformed winning resource fails the pre-freeze load before commit.
            var manager = server.getRecipeManager();
            Files.writeString(sign, "{\"type\":\"not_a_real_serializer\"}");
            boolean failed = false;
            try {
                server.reloadResources(enabled).join();
            } catch (CompletionException expected) {
                failed = true;
            }
            test.assertTrue(failed && GTRecipeSnapshot.current(server).orElseThrow() == masked
                    && server.getRecipeManager() == manager, "failed load advanced or replaced the active snapshot");

            Files.delete(sign);
            Files.delete(smallTag);
            duplicate.set(true);
            NeoForge.EVENT_BUS.addListener(GTRecipePack.Generate.class, addon);
            boolean rejectedDuplicate = false;
            try {
                server.reloadResources(enabled).join();
            } catch (CompletionException expected) {
                for (Throwable cause = expected; cause != null; cause = cause.getCause()) {
                    if (("Duplicate generated recipe " + COMPRESSOR).equals(cause.getMessage())) rejectedDuplicate = true;
                }
            } finally {
                NeoForge.EVENT_BUS.unregister(addon);
            }
            test.assertTrue(rejectedDuplicate && GTRecipeSnapshot.current(server).orElseThrow() == masked
                    && server.getRecipeManager() == manager, "duplicate generation replaced the committed load");

            server.reloadResources(enabled).join();
            var recovered = checkGeneration(test, 5, 3);
            test.assertTrue(recovered.byId().keySet().equals(initial.byId().keySet()), "recovery leaked or lost recipe IDs");
            assertDust(test, recovered, SMALL_DUST, 2, NeoForgePort.id("small_sodium_dust"));
            test.succeed();
        } catch (IOException e) {
            throw new IllegalStateException("Could not stage the disposable world test pack", e);
        }
    }

    private static GTRecipeSnapshot checkGeneration(GameTestHelper test, long generation, int count) {
        var server = test.getLevel().getServer();
        var manager = server.getRecipeManager();
        var snapshot = GTRecipeSnapshot.current(server).orElseThrow();
        test.assertTrue(snapshot.generation() == generation, "wrong published generation");
        var live = manager.byKey(ResourceKey.create(Registries.RECIPE, SIGN)).orElseThrow();
        test.assertTrue(snapshot.byId().get(SIGN) == live, "snapshot not built from the final manager");
        test.assertTrue(snapshot.byId().size() == manager.getRecipes().size(), "snapshot missed registered recipes");
        test.assertTrue(!snapshot.byId().containsKey(TNT) && manager.byKey(ResourceKey.create(Registries.RECIPE, TNT)).isEmpty(),
                "GT-removal leaked a TNT recipe");
        var recipe = (ShapedRecipe) live.value();
        var input = signInput();
        test.assertTrue(recipe.matches(input, test.getLevel()), "rubber sign pattern / incoming stick tag did not match");
        var result = recipe.assemble(input);
        test.assertTrue(BuiltInRegistries.ITEM.getKey(result.getItem()).equals(NeoForgePort.id("rubber_sign"))
                && result.getCount() == count, "wrong sign output at generation " + generation);
        return snapshot;
    }

    private static int signCount(GTRecipeSnapshot snapshot) {
        return ((ShapedRecipe) snapshot.byId().get(SIGN).value()).assemble(CraftingInput.EMPTY).getCount();
    }

    private static CraftingInput signInput() {
        var plank = new ItemStack(BuiltInRegistries.ITEM.getValue(NeoForgePort.id("rubber_planks")));
        return CraftingInput.of(3, 3, List.of(plank, plank, plank, plank, plank, plank,
                ItemStack.EMPTY, new ItemStack(Items.STICK), ItemStack.EMPTY));
    }

    private static void writePriority(Path file, Identifier recipe) throws IOException {
        Files.writeString(file, "{\"entries\":{\"" + recipe + "\":1000}}");
    }

    private static void assertSignPriority(GameTestHelper test, Identifier expected) {
        var level = test.getLevel();
        var winner = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, signInput(), level).orElseThrow();
        test.assertTrue(winner.id().identifier().equals(expected), "wrong NeoForge recipe priority winner: " + winner.id());
    }

    private static void assertDust(GameTestHelper test, GTRecipeSnapshot snapshot, Identifier id, int size, Identifier input) {
        var holder = snapshot.byId().get(id);
        test.assertTrue(holder != null && holder.value() instanceof ShapedRecipe, "missing native dust recipe " + id);
        var recipe = (ShapedRecipe) holder.value();
        var ingredient = new ItemStack(BuiltInRegistries.ITEM.getOrThrow(ResourceKey.create(Registries.ITEM, input)));
        var slots = Collections.nCopies(size * size, ingredient);
        var crafting = CraftingInput.of(size, size, slots);
        test.assertTrue(recipe.matches(crafting, test.getLevel()), "wrong dust ingredients for " + id + " from " + input);
        var partial = new ArrayList<>(slots);
        partial.set(0, ItemStack.EMPTY);
        test.assertTrue(!recipe.matches(CraftingInput.of(size, size, partial), test.getLevel()),
                "dust recipe matched with too few items: " + id);
        var result = recipe.assemble(crafting);
        test.assertTrue(result.getCount() == 1 && BuiltInRegistries.ITEM.getKey(result.getItem()).equals(NeoForgePort.id("sodium_dust")),
                "wrong dust output for " + id);
    }
}
