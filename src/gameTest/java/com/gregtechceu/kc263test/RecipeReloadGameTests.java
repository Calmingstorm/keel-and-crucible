package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.port.NeoForgePort;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;

final class RecipeReloadGameTests {

    private static final Identifier SIGN = NeoForgePort.id("shaped/rubber_sign_stick");
    private static final Identifier TNT = Identifier.withDefaultNamespace("tnt");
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

        try {
            Files.createDirectories(sign.getParent());
            Files.createDirectories(tnt.getParent());
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"description":"N02 priority probe","min_format":[121,0],"max_format":[121,0]}}
                    """);
            Files.writeString(tnt, """
                    {"type":"minecraft:crafting_shapeless","ingredients":["minecraft:dirt"],
                     "result":{"id":"minecraft:tnt"}}
                    """);
            Files.writeString(sign, SIGN_OVERRIDE);
            server.getPackRepository().reload();
            test.assertTrue(server.getPackRepository().isAvailable(PACK), "file pack was not discovered");
            server.reloadResources(enabled).join();
            var overridden = checkGeneration(test, 2, 7);
            test.assertTrue(server.getResourceManager().getResource(FileToIdConverter.registry(Registries.RECIPE)
                    .idToFile(TNT)).orElseThrow().sourcePackId().equals(PACK), "valid higher TNT fixture was not selected");

            // Keep the pack and its TNT candidate enabled when dropping the sign override.
            Files.delete(sign);
            server.reloadResources(enabled).join();
            var restored = checkGeneration(test, 3, 3);
            test.assertTrue(initial != overridden && overridden != restored, "snapshot object was reused");
            test.assertTrue(restored.byId().keySet().equals(initial.byId().keySet()), "registered IDs drifted on reload");
            test.assertTrue(signCount(initial) == 3 && signCount(overridden) == 7, "old snapshots were mutated");

            Files.writeString(sign, SIGN_OVERRIDE.replaceFirst("\\{", "{\"neoforge:conditions\":[{\"type\":\"neoforge:never\"}],"));
            server.reloadResources(enabled).join();
            var masked = GTRecipeSnapshot.current(server).orElseThrow();
            test.assertTrue(masked.generation() == 4 && !masked.byId().containsKey(SIGN)
                    && server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, SIGN)).isEmpty(),
                    "false top condition incorrectly fell back to the generated recipe");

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
            server.reloadResources(enabled).join();
            checkGeneration(test, 5, 3);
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
        var plank = new ItemStack(BuiltInRegistries.ITEM.getValue(NeoForgePort.id("rubber_planks")));
        var input = CraftingInput.of(3, 3, List.of(plank, plank, plank, plank, plank, plank,
                ItemStack.EMPTY, new ItemStack(Items.STICK), ItemStack.EMPTY));
        test.assertTrue(recipe.matches(input, test.getLevel()), "rubber sign pattern / incoming stick tag did not match");
        var result = recipe.assemble(input);
        test.assertTrue(BuiltInRegistries.ITEM.getKey(result.getItem()).equals(NeoForgePort.id("rubber_sign"))
                && result.getCount() == count, "wrong sign output at generation " + generation);
        return snapshot;
    }

    private static int signCount(GTRecipeSnapshot snapshot) {
        return ((ShapedRecipe) snapshot.byId().get(SIGN).value()).assemble(CraftingInput.EMPTY).getCount();
    }
}
