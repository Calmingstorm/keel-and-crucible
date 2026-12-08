package com.gregtechceu.gtceu.port.recipe;

import com.gregtechceu.gtceu.port.NeoForgePort;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** A per-load GT data pack: generated files below user packs, explicit removals above them. */
public final class GTRecipePack implements PackResources {

    private static final FileToIdConverter RECIPES = FileToIdConverter.registry(Registries.RECIPE);
    public static final Identifier RUBBER_SIGN = NeoForgePort.id("shaped/rubber_sign_stick");
    // Default-true rule from RecipeRemoval.generalRemovals; the old config is not ported yet.
    private static final Identifier REMOVED_TNT = Identifier.withDefaultNamespace("tnt");

    private final PackLocationInfo location;
    private final Map<Identifier, byte[]> files;
    private final Set<String> namespaces;
    private final @Nullable ResourceFilterSection filter;

    private GTRecipePack(String id, Map<Identifier, byte[]> files, @Nullable ResourceFilterSection filter) {
        this.location = new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty());
        this.files = Map.copyOf(files);
        this.namespaces = files.keySet().stream().map(Identifier::getNamespace).collect(Collectors.toUnmodifiableSet());
        this.filter = filter;
    }

    public static ResourceManager layer(ResourceManager original, List<HolderLookup.RegistryLookup<?>> lookups,
                                        List<Registry.PendingTags<?>> tags) {
        var registries = HolderLookup.Provider.create(lookups.stream());
        var files = new HashMap<Identifier, byte[]>();
        var generation = new Generate(registries, tags, files);
        try {
            GTRecipeGeneration.generate(generation);
            NeoForge.EVENT_BUS.post(generation);
        } finally {
            generation.state = null;
        }
        var generated = new GTRecipePack("gtceu:dynamic_data", files, null);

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

    /**
     * Synchronous game-bus event for each attempted data load. Use the incoming registry/tag view,
     * not currently bound tags. Only contribute registered recipe types; do not publish caches or
     * retain this event. Ordinary datapacks can replace/filter the generated files.
     */
    public static final class Generate extends Event {

        private final Thread owner = Thread.currentThread();
        private @Nullable WriteState state;

        private Generate(HolderLookup.Provider registries, List<Registry.PendingTags<?>> tags,
                         Map<Identifier, byte[]> files) {
            this.state = new WriteState(registries, tags, registries.createSerializationContext(JsonOps.INSTANCE), files);
        }

        public HolderLookup.Provider registries() {
            return checkOpen().registries();
        }

        /** Checks incoming item membership; a Named holder from the lookup may still have old contents. */
        public boolean hasItems(TagKey<Item> tag) {
            var write = checkOpen();
            for (var pending : write.tags()) {
                if (pending.key().equals(Registries.ITEM)) {
                    var contents = pending.contents().get(tag);
                    return contents != null && !contents.isEmpty();
                }
            }
            return write.registries().lookupOrThrow(Registries.ITEM).get(tag).filter(set -> set.size() > 0).isPresent();
        }

        public void add(Identifier id, Recipe<?> recipe) {
            var write = checkOpen();
            var target = write.files();
            var file = RECIPES.idToFile(id);
            if (target.containsKey(file)) throw new IllegalStateException("Duplicate generated recipe " + id);
            var json = Recipe.DIRECT_CODEC.encodeStart(write.ops(), recipe).getOrThrow(
                    error -> new IllegalStateException("Could not encode generated recipe " + id + ": " + error));
            target.put(file, json.toString().getBytes(StandardCharsets.UTF_8));
        }

        private WriteState checkOpen() {
            if (Thread.currentThread() != owner || state == null) {
                throw new IllegalStateException("Recipe generation is only available during synchronous dispatch");
            }
            return state;
        }

        private record WriteState(HolderLookup.Provider registries, List<Registry.PendingTags<?>> tags,
                                  RegistryOps<JsonElement> ops,
                                  Map<Identifier, byte[]> files) {}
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
        return type == PackType.SERVER_DATA ? namespaces : Set.of();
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
