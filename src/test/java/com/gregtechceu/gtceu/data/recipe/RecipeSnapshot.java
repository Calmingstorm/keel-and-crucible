package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.StringTagVisitor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.google.gson.JsonObject;
import io.netty.buffer.Unpooled;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Captures live recipe data before any GameTest can modify server state. */
@Mod.EventBusSubscriber(modid = GTCEu.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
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
        List<Entry> entries = new ArrayList<>();
        for (Recipe<?> recipe : server.getRecipeManager().getRecipes()) {
            if (recipe instanceof GTRecipe || GTCEu.MOD_ID.equals(recipe.getId().getNamespace())) {
                entries.add(new Entry("registered", recipe));
            }
        }
        // These GT machine conversions are kept outside the RecipeManager's holder collection.
        for (var type : BuiltInRegistries.RECIPE_TYPE) {
            if (type instanceof GTRecipeType gtType) {
                gtType.getProxyRecipes().forEach((source, recipes) -> {
                    var sourceId = BuiltInRegistries.RECIPE_TYPE.getKey(source);
                    if (sourceId == null) throw new IllegalStateException("Unregistered proxy recipe type: " + source);
                    for (var recipe : recipes) entries.add(new Entry("proxy/" + sourceId, recipe));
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
                var recipe = entry.recipe();
                var row = new JsonObject();
                row.addProperty("origin", entry.origin());
                row.addProperty("type", entry.type());
                row.addProperty("id", recipe.getId().toString());
                try {
                    // 1.20.1 recipes have no codec. Record the serializer and the exact bytes it sends to clients,
                    // which carry every ingredient (tags expanded), result and GT recipe field.
                    var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
                    if (serializer == null) throw new IllegalStateException("Unregistered recipe serializer");
                    row.addProperty("serializer", serializer.toString());
                    row.addProperty("network", networkBytes(recipe));
                    if (recipe instanceof GTRecipe gtRecipe) {
                        if (entry.origin().equals("registered")) registeredGtTypes.add(entry.type());
                        row.addProperty("duration", gtRecipe.duration);
                        row.add("inputEUt", energy(gtRecipe.getInputEUt()));
                        row.add("outputEUt", energy(gtRecipe.getOutputEUt()));
                        row.addProperty("ocLevel", gtRecipe.ocLevel);
                        // JsonOps erases some NBT distinctions (for example byte vs int).
                        row.addProperty("dataSnbt", new StringTagVisitor().visit(gtRecipe.data));
                    } else {
                        registeredOther++;
                    }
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

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static String networkBytes(Recipe<?> recipe) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ((RecipeSerializer) recipe.getSerializer()).toNetwork(buf, recipe);
            var bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return Base64.getEncoder().encodeToString(bytes);
        } finally {
            buf.release();
        }
    }

    private static JsonObject energy(EnergyStack stack) {
        var json = new JsonObject();
        json.addProperty("voltage", stack.voltage());
        json.addProperty("amperage", stack.amperage());
        return json;
    }

    private record Entry(String origin, Recipe<?> recipe) {

        String type() {
            var id = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
            if (id == null) throw new IllegalStateException("Unregistered recipe type for " + recipe.getId());
            return id.toString();
        }

        String key() {
            return origin + " " + type() + " " + recipe.getId();
        }
    }
}
