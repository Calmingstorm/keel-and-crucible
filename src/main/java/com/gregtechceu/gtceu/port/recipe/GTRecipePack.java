package com.gregtechceu.gtceu.port.recipe;

import com.gregtechceu.gtceu.port.NeoForgePort;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceFilterSection;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.IdentifierPattern;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** A per-load GT data pack: generated files below user packs, explicit removals above them. */
public final class GTRecipePack implements PackResources {

    private static final FileToIdConverter RECIPES = FileToIdConverter.registry(Registries.RECIPE);
    public static final Identifier RUBBER_SIGN = NeoForgePort.id("shaped/rubber_sign_stick");
    // Default-true rule from RecipeRemoval.generalRemovals; the old config is not ported yet.
    private static final Identifier REMOVED_TNT = Identifier.withDefaultNamespace("tnt");

    private final PackLocationInfo location;
    private final Map<Identifier, byte[]> files;
    private final @Nullable ResourceFilterSection filter;

    private GTRecipePack(String id, Map<Identifier, byte[]> files, @Nullable ResourceFilterSection filter) {
        this.location = new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty());
        this.files = Map.copyOf(files);
        this.filter = filter;
    }

    public static ResourceManager layer(ResourceManager original, List<HolderLookup.RegistryLookup<?>> lookups) {
        var registries = HolderLookup.Provider.create(lookups.stream());
        // The original WoodMachineRecipes rubber entry -> addShapedRecipe branch. Build it
        // against incoming item tags, not the previous server's still-bound tags on /reload.
        var rods = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "rods/wooden"));
        var items = registries.lookupOrThrow(Registries.ITEM);
        var planks = items.getOrThrow(ResourceKey.create(Registries.ITEM, NeoForgePort.id("rubber_planks")));
        var sign = items.getOrThrow(ResourceKey.create(Registries.ITEM, NeoForgePort.id("rubber_sign")));
        var pattern = ShapedRecipePattern.of(Map.of(
                'P', Ingredient.of(planks.value()), 'S', Ingredient.of(items.getOrThrow(rods))),
                "PPP", "PPP", " S ");
        var recipe = new ShapedRecipe(new Recipe.CommonInfo(false),
                new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, ""), pattern,
                new ItemStackTemplate(sign, 3));
        byte[] json = Recipe.DIRECT_CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), recipe)
                .getOrThrow().toString().getBytes(StandardCharsets.UTF_8);
        var generated = new GTRecipePack("gtceu:dynamic_data", Map.of(RECIPES.idToFile(RUBBER_SIGN), json), null);

        // A negative entry is not a replacement JSON file. Mask the exact recipe even when a
        // high-priority pack defines it, like the old removal from the winning raw file map.
        // In 26.3 recipe_unlocked criteria hold a recipe reference that must bind before
        // the registry freezes. Drop the vanilla recipe-book advancement alongside TNT.
        var unlock = FileToIdConverter.registry(Registries.ADVANCEMENT)
                .idToFile(Identifier.withDefaultNamespace("recipes/redstone/tnt"));
        var filters = new ResourceFilterSection(List.of(exact(RECIPES.idToFile(REMOVED_TNT)), exact(unlock)));
        var removals = new GTRecipePack("gtceu:recipe_removals", Map.of(), filters);

        var packs = new ArrayList<PackResources>();
        packs.add(generated);
        original.listPacks().forEach(packs::add);
        packs.add(removals);
        // Only the open registry load borrows this view. Never close it: the original
        // ResourceManager owns the backing packs, and both in-memory layers hold no handles.
        return new MultiPackResourceManager(PackType.SERVER_DATA, packs);
    }

    private static IdentifierPattern exact(Identifier id) {
        var json = new JsonObject();
        json.addProperty("namespace", "^" + Pattern.quote(id.getNamespace()) + "$");
        json.addProperty("path", "^" + Pattern.quote(id.getPath()) + "$");
        return IdentifierPattern.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        byte[] bytes = type == PackType.SERVER_DATA ? files.get(id) : null;
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
        if (type != PackType.SERVER_DATA) return;
        files.forEach((id, bytes) -> {
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(directory + "/")) {
                output.accept(id, () -> new ByteArrayInputStream(bytes));
            }
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA && !files.isEmpty() ? Set.of(NeoForgePort.MOD_ID) : Set.of();
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> @Nullable T getMetadataSection(MetadataSectionType<T> type) {
        return type == ResourceFilterSection.TYPE ? (T) filter : null;
    }

    @Override
    public PackLocationInfo location() {
        return location;
    }

    @Override
    public void close() {}
}
