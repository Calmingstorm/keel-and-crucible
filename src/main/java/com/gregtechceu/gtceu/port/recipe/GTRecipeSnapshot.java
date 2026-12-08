package com.gregtechceu.gtceu.port.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Immutable, per-server generation built from the committed manager, never from raw pack files. */
public final class GTRecipeSnapshot {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<MinecraftServer, GTRecipeSnapshot> ACTIVE = new IdentityHashMap<>();

    private final long generation;
    private final Map<Identifier, RecipeHolder<?>> byId;
    private final GTRecipeLookup lookup;

    private GTRecipeSnapshot(long generation, Map<Identifier, RecipeHolder<?>> registered) {
        this.generation = generation;
        this.byId = Collections.unmodifiableMap(new LinkedHashMap<>(registered));
        this.lookup = new GTRecipeLookup(byId.values());
    }

    public long generation() {
        return generation;
    }

    /** Final manager holders in native registration order. */
    public Map<Identifier, RecipeHolder<?>> byId() {
        return byId;
    }

    public GTRecipeLookup lookup() {
        return lookup;
    }

    public static void register(IEventBus bus) {
        bus.addListener((ServerStartedEvent event) -> publish(event.getServer()));
        bus.addListener((OnDatapackSyncEvent event) -> {
            // Reload broadcasts this after the new manager is installed and finalized, even
            // with zero players. A single player's login must not advance the generation.
            if (event.getPlayer() == null) publish(event.getPlayerList().getServer());
        });
        bus.addListener((ServerStoppedEvent event) -> {
            synchronized (ACTIVE) {
                ACTIVE.remove(event.getServer());
            }
        });
    }

    public static Optional<GTRecipeSnapshot> current(MinecraftServer server) {
        synchronized (ACTIVE) {
            return Optional.ofNullable(ACTIVE.get(server));
        }
    }

    private static void publish(MinecraftServer server) {
        // The native manager enumerates by recipe registry registration ID. Do not hash-sort
        // that sequence, or substitute recipe-book order / NeoForge's vanilla match priorities.
        var recipes = new LinkedHashMap<Identifier, RecipeHolder<?>>();
        for (var holder : server.getRecipeManager().getRecipes()) {
            var id = holder.id().identifier();
            if (recipes.putIfAbsent(id, holder) != null) throw new IllegalStateException("Duplicate recipe " + id);
        }
        GTRecipeSnapshot next;
        synchronized (ACTIVE) {
            var previous = ACTIVE.get(server);
            next = new GTRecipeSnapshot(previous == null ? 1 : previous.generation + 1, recipes);
            ACTIVE.put(server, next);
        }
        var dumpDirectory = System.getProperty("gtceu.recipeSnapshotDir");
        if (dumpDirectory != null) {
            try {
                next.dump(server, Path.of(dumpDirectory));
            } catch (IOException | RuntimeException e) {
                LOGGER.error("Could not write K&C recipe snapshot generation {}", next.generation, e);
            }
        }
    }

    private void dump(MinecraftServer server, Path directory) throws IOException {
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "recipes-", ".tmp");
        try {
            // Keep main's JSONL reference shape; 26.3 serializers own the inner payload.
            var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            var rows = new ArrayList<JsonObject>();
            for (var holder : byId.values()) {
                var row = new JsonObject();
                row.addProperty("origin", "registered");
                row.addProperty("type", BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType()).toString());
                row.addProperty("id", holder.id().identifier().toString());
                row.add("recipe", canonical(Recipe.DIRECT_CODEC.encodeStart(ops, holder.value()).getOrThrow()));
                rows.add(row);
            }
            rows.sort(java.util.Comparator.comparing((JsonObject r) -> r.get("type").getAsString())
                    .thenComparing(r -> r.get("id").getAsString()));
            List<String> lines = new ArrayList<>(rows.stream().map(JsonObject::toString).toList());
            lines.add("{\"schema\":1,\"count\":" + rows.size() + "}");
            Files.write(temp, lines);
            Files.move(temp, directory.resolve("recipes-" + generation + ".jsonl"),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static JsonElement canonical(JsonElement value) {
        if (value instanceof JsonObject object) {
            var sorted = new JsonObject();
            object.keySet().stream().sorted().forEach(key -> sorted.add(key, canonical(object.get(key))));
            return sorted;
        }
        if (value instanceof JsonArray array) {
            var sorted = new JsonArray();
            array.forEach(element -> sorted.add(canonical(element)));
            return sorted;
        }
        return value;
    }
}
