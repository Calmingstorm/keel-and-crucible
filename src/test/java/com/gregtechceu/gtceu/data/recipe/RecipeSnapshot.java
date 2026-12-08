package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ShapedEnergyTransferRecipe;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.common.recipe.type.EquipmentFoundryRecipe;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.StringTagVisitor;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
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
        var registries = server.registryAccess();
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
                    row.add("recipe", payload(recipe, registries));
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

    /**
     * The snapshot form of a live recipe, with registry names rather than this session's numeric IDs and tags by
     * name. GT recipes use their codec. 1.20.1's other recipes have no codec, so each class that occurs records
     * everything that defines it; an unknown class fails the snapshot rather than being compared by half its state.
     */
    static JsonObject payload(Recipe<?> recipe, RegistryAccess registries) {
        var serializer = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        if (serializer == null) throw new IllegalStateException("Unregistered recipe serializer");
        JsonObject json;
        if (recipe instanceof GTRecipe gtRecipe) {
            var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
            var encoded = GTRecipeSerializer.CODEC.encodeStart(ops, gtRecipe).getOrThrow(false, message -> {});
            if (!(encoded instanceof JsonObject object)) {
                throw new IllegalStateException("GT recipe codec did not emit an object");
            }
            json = object;
        } else {
            json = otherPayload(recipe, registries);
        }
        if (!json.has("type")) json.addProperty("type", serializer.toString());
        return (JsonObject) canonicalize(json);
    }

    private static final Set<String> KNOWN_CLASSES = Set.of(
            "net.minecraft.world.item.crafting.ShapedRecipe",
            "net.minecraft.world.item.crafting.ShapelessRecipe",
            "net.minecraft.world.item.crafting.SmeltingRecipe",
            "net.minecraft.world.item.crafting.BlastingRecipe",
            "net.minecraft.world.item.crafting.SmokingRecipe",
            "net.minecraft.world.item.crafting.CampfireCookingRecipe",
            "net.minecraft.world.item.crafting.SmithingTransformRecipe",
            "com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe",
            "com.gregtechceu.gtceu.api.recipe.ShapedEnergyTransferRecipe",
            "com.gregtechceu.gtceu.api.recipe.ShapedFluidContainerRecipe",
            "com.gregtechceu.gtceu.api.recipe.FacadeCoverRecipe",
            "com.gregtechceu.gtceu.api.recipe.ToolHeadReplaceRecipe",
            "com.gregtechceu.gtceu.common.recipe.type.EquipmentFoundryRecipe");

    private static JsonObject otherPayload(Recipe<?> recipe, RegistryAccess registries) {
        var className = recipe.getClass().getName();
        if (!KNOWN_CLASSES.contains(className)) {
            throw new IllegalStateException("No snapshot form for recipe class " + className);
        }
        var json = new JsonObject();
        json.addProperty("class", className);
        if (recipe instanceof EquipmentFoundryRecipe foundry) {
            // The equipment predicate and each tier's ingredient and module.
            EquipmentFoundryRecipe.Serializer.toJson(json, foundry);
            return json;
        }
        json.addProperty("group", recipe.getGroup());
        var ingredients = new JsonArray();
        for (Ingredient ingredient : recipe.getIngredients()) {
            ingredients.add(ingredient.isEmpty() ? JsonNull.INSTANCE : ingredient.toJson());
        }
        json.add("ingredients", ingredients);
        json.add("result", stack(recipe.getResultItem(registries)));
        if (recipe instanceof CraftingRecipe crafting) json.addProperty("category", crafting.category().name());
        if (recipe instanceof ShapedRecipe shaped) {
            json.addProperty("width", shaped.getWidth());
            json.addProperty("height", shaped.getHeight());
            json.addProperty("showNotification", shaped.showNotification());
        }
        if (recipe instanceof StrictShapedRecipe strict) json.addProperty("matchSize", strict.isMatchSize());
        if (recipe instanceof ShapedEnergyTransferRecipe transfer) {
            json.add("chargeIngredient", transfer.getChargeIngredient().toJson());
            json.addProperty("transferMaxCharge", transfer.isTransferMaxCharge());
            json.addProperty("overrideCharge", transfer.isOverrideCharge());
        }
        if (recipe instanceof AbstractCookingRecipe cooking) {
            json.addProperty("category", cooking.category().name());
            json.addProperty("cookingTime", cooking.getCookingTime());
            json.addProperty("experience", cooking.getExperience());
        }
        if (recipe instanceof SmithingTransformRecipe smithing) {
            // 1.20.1 keeps these three package-private and out of getIngredients().
            for (var field : new String[] { "template", "base", "addition" }) {
                json.add(field, ((Ingredient) readField(smithing, field)).toJson());
            }
        }
        return json;
    }

    private static Object readField(Object owner, String name) {
        try {
            var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read " + owner.getClass().getName() + "#" + name, e);
        }
    }

    private static JsonObject stack(ItemStack stack) {
        var json = new JsonObject();
        json.addProperty("item", String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem())));
        json.addProperty("count", stack.getCount());
        if (stack.getTag() != null) json.addProperty("nbt", new StringTagVisitor().visit(stack.getTag()));
        return json;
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
