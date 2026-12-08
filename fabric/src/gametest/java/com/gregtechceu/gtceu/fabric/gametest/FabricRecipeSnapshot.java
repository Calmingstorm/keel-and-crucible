package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.StringTagVisitor;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.Map;

/** Live schema-1 capture of the Fabric slice, before any test can alter packs or the world. */
public final class FabricRecipeSnapshot implements ModInitializer {

    @Override
    public void onInitialize() {
        var output = System.getProperty("kc.fabricRecipeSnapshotFile");
        if (output == null) return;
        RecipeSnapshotLifecycle.register(server -> {
            if (!(server instanceof GameTestServer testServer)) {
                throw new IllegalStateException("Recipe snapshots require the GameTest server");
            }
            try {
                write(testServer, Path.of(output));
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot write live Fabric recipe snapshot", e);
            }
        });
    }

    private static void write(GameTestServer server, Path output) throws IOException {
        var ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
        // Fabric currently has no GT proxy-recipe collection to enumerate. Do not infer recipes from data files.
        var entries = server.getRecipeManager().getRecipes().stream()
                .filter(holder -> holder.value() instanceof GTRecipe || GTFabric.MOD_ID.equals(holder.id().getNamespace()))
                .map(Entry::new).sorted(Comparator.comparing(Entry::type).thenComparing(e -> e.holder.id().toString()))
                .toList();
        if (entries.isEmpty()) throw new IllegalStateException("No live Fabric GT recipes found");
        var partial = output.resolveSibling(output.getFileName() + ".partial");
        if (Files.exists(output)) throw new IOException("Snapshot already exists: " + output);
        try (var writer = Files.newBufferedWriter(partial, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            for (var entry : entries) {
                var holder = entry.holder;
                var recipe = holder.value();
                var row = new JsonObject();
                row.addProperty("origin", "registered");
                row.addProperty("type", entry.type);
                row.addProperty("id", holder.id().toString());
                try {
                    var payload = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow();
                    if (!(payload instanceof JsonObject object) || !object.has("type")) {
                        throw new IllegalStateException("Recipe codec did not emit a typed object");
                    }
                    if (recipe instanceof GTRecipe gt) {
                        if (!holder.id().equals(gt.getId())) {
                            throw new IllegalStateException("Holder ID differs from GT recipe ID " + gt.getId());
                        }
                        row.addProperty("duration", gt.duration);
                        row.add("inputEUt", energy(gt.getInputEUt()));
                        row.add("outputEUt", energy(gt.getOutputEUt()));
                        // This slice loads definitions only; runtime overclock state starts at the native default.
                        row.addProperty("ocLevel", 0);
                        row.addProperty("dataSnbt", new StringTagVisitor().visit(gt.data));
                    }
                    row.add("recipe", canonicalize(payload));
                } catch (RuntimeException e) {
                    throw new IllegalStateException("Cannot serialize live Fabric recipe " + holder.id(), e);
                }
                writer.write(row.toString());
                writer.write('\n');
            }
            writer.write("{\"schema\":1,\"count\":" + entries.size() + "}\n");
        }
        Files.move(partial, output, StandardCopyOption.ATOMIC_MOVE);
    }

    private static JsonElement canonicalize(JsonElement value) {
        if (value instanceof JsonObject object) {
            var sorted = new JsonObject();
            object.entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> sorted.add(entry.getKey(), canonicalize(entry.getValue())));
            return sorted;
        }
        if (value instanceof JsonArray array) {
            var result = new JsonArray(array.size());
            array.forEach(element -> result.add(canonicalize(element)));
            return result;
        }
        return value;
    }

    private static JsonObject energy(EnergyStack stack) {
        var result = new JsonObject();
        result.addProperty("voltage", stack.voltage());
        result.addProperty("amperage", stack.amperage());
        return result;
    }

    private record Entry(RecipeHolder<?> holder, String type) {

        Entry(RecipeHolder<?> holder) {
            this(holder, registeredType(holder));
        }

        private static String registeredType(RecipeHolder<?> holder) {
            var type = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            if (type == null) throw new IllegalStateException("Unregistered recipe type for " + holder.id());
            return type.toString();
        }
    }
}
