package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.StringTagVisitor;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Captures live recipe data before any GameTest can modify server state. */
@EventBusSubscriber(modid = GTCEu.MOD_ID)
public final class RecipeSnapshot {

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        var file = System.getProperty("kc.recipeSnapshotFile");
        if (file == null) return;
        if (!(event.getServer() instanceof GameTestServer server)) {
            throw new IllegalStateException("Recipe snapshots require the GameTest server");
        }
        try {
            writeSnapshot(server, Path.of(file));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write live recipe snapshot", e);
        }
    }

    private static void writeSnapshot(GameTestServer server, Path file) throws IOException {
        var ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
        List<Entry> entries = new ArrayList<>();
        for (var holder : server.getRecipeManager().getRecipes()) {
            if (holder.value() instanceof GTRecipe || GTCEu.MOD_ID.equals(holder.id().getNamespace())) {
                entries.add(new Entry("registered", holder));
            }
        }
        // These GT machine conversions are kept outside the RecipeManager's holder collection.
        for (var type : BuiltInRegistries.RECIPE_TYPE) {
            if (type instanceof GTRecipeType gtType) {
                gtType.getProxyRecipes().forEach((source, holders) -> {
                    var sourceId = BuiltInRegistries.RECIPE_TYPE.getKey(source);
                    if (sourceId == null) throw new IllegalStateException("Unregistered proxy recipe type: " + source);
                    for (var holder : holders) entries.add(new Entry("proxy/" + sourceId, holder));
                });
            }
        }
        entries.sort(Comparator.comparing(Entry::key));

        Set<String> registeredGtTypes = new HashSet<>();
        int registeredOther = 0;
        String lastKey = null;
        var partial = file.resolveSibling(file.getFileName() + ".partial");
        try (var writer = Files.newBufferedWriter(partial)) {
            for (var entry : entries) {
                var key = entry.key();
                if (key.equals(lastKey)) throw new IllegalStateException("Duplicate recipe key: " + key);
                lastKey = key;
                var recipe = entry.holder().value();
                var row = new JsonObject();
                row.addProperty("origin", entry.origin());
                row.addProperty("type", entry.type());
                row.addProperty("id", entry.holder().id().toString());
                try {
                    var payload = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow();
                    if (!(payload instanceof JsonObject object) || !object.has("type")) {
                        throw new IllegalStateException("Recipe codec did not emit a typed object");
                    }
                    if (recipe instanceof GTRecipe gtRecipe) {
                        if (entry.origin().equals("registered")) registeredGtTypes.add(entry.type());
                        if (!entry.holder().id().equals(gtRecipe.getId())) {
                            throw new IllegalStateException("Holder ID differs from GT recipe ID " + gtRecipe.getId());
                        }
                        if (!gtRecipe.ingredientActions.isEmpty() && !object.has("kubejs:actions")) {
                            throw new IllegalStateException("Recipe codec omitted ingredient actions");
                        }
                        row.addProperty("duration", gtRecipe.duration);
                        row.add("inputEUt", energy(gtRecipe.getInputEUt()));
                        row.add("outputEUt", energy(gtRecipe.getOutputEUt()));
                        row.addProperty("ocLevel", gtRecipe.ocLevel);
                        // JsonOps erases some NBT distinctions (for example byte vs int).
                        row.addProperty("dataSnbt", new StringTagVisitor().visit(gtRecipe.data));
                    } else {
                        registeredOther++;
                    }
                    row.add("recipe", canonicalize(payload));
                } catch (RuntimeException e) {
                    throw new IllegalStateException("Cannot serialize live recipe " + key, e);
                }
                writer.write(row.toString());
                writer.write('\n');
            }
            if (registeredOther == 0 || !registeredGtTypes.containsAll(Set.of(
                    "gtceu:macerator", "gtceu:arc_furnace", "gtceu:fluid_solidifier"))) {
                throw new IllegalStateException("Missing required live GT recipe types: " + registeredGtTypes +
                        "; other registered recipes: " + registeredOther);
            }
            writer.write("{\"schema\":1,\"count\":" + entries.size() + "}\n");
        }
        Files.move(partial, file, StandardCopyOption.ATOMIC_MOVE);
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
        var json = new JsonObject();
        json.addProperty("voltage", stack.voltage());
        json.addProperty("amperage", stack.amperage());
        return json;
    }

    private record Entry(String origin, RecipeHolder<?> holder) {

        String type() {
            var id = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            if (id == null) throw new IllegalStateException("Unregistered recipe type for " + holder.id());
            return id.toString();
        }

        String key() {
            return origin + " " + type() + " " + holder.id();
        }
    }
}
