package com.gregtechceu.gtceu.fabric.gametest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.storage.LevelResource;

import org.slf4j.Logger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/** Opt-in live evidence collector; never on the production classpath. */
public final class RegistrySnapshotEvidence implements ModInitializer {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String OWNER = "gtceu";
    private static final String PROBE_DIR = "kc-f08-reload-probe";
    private static final String PROBE_PACK = "file/" + PROBE_DIR;
    private static final ResourceLocation BLOCK_REGISTRY = ResourceLocation.parse("minecraft:block");
    private static final ResourceLocation ELEVATOR_TAG = ResourceLocation.parse("elevatorid:elevators");
    private static final List<String> PHASES = List.of("cold", "reload", "restored");

    private final String runId = UUID.randomUUID().toString();
    private Path output;
    private Map<ResourceLocation, Set<ResourceLocation>> tagScope;
    private Map<ResourceLocation, Set<ResourceLocation>> entryScope;
    private boolean pendingReload;

    @Override
    public void onInitialize() {
        String directory = System.getProperty("kc.f08.snapshotDir");
        if (directory == null) return;
        output = absolutePath(directory);
        try {
            tagScope = readScope("kc.f08.tagScope", "tag");
            entryScope = readScope("kc.f08.entryScope", "id");
            Files.createDirectories(output);
            for (String phase : PHASES) {
                if (Files.exists(output.resolve(phase + ".json")) ||
                        Files.exists(output.resolve(phase + "-bound-entries.tsv"))) {
                    throw new IllegalStateException("F08 evidence directory already contains a snapshot: " + output);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot initialize F08 snapshot evidence", e);
        }
        ServerLifecycleEvents.SERVER_STARTED.register(this::captureCold);
        ServerTickEvents.START_SERVER_TICK.register(this::reloadOnFirstTick);
    }

    private static Path absolutePath(String input) {
        Path path = Path.of(input);
        if (!path.isAbsolute()) throw new IllegalArgumentException("Expected an absolute F08 path: " + input);
        return path;
    }

    private static Map<ResourceLocation, Set<ResourceLocation>> readScope(String property, String column) throws IOException {
        String input = System.getProperty(property);
        if (input == null) return Map.of();
        Path source = absolutePath(input);
        List<String> lines = Files.readAllLines(source);
        if (lines.isEmpty() || !lines.getFirst().equals("registry\t" + column)) {
            throw new IllegalArgumentException("Missing F08 registry<TAB>" + column + " header: " + source);
        }
        Map<ResourceLocation, Set<ResourceLocation>> scope = new HashMap<>();
        for (int i = 1; i < lines.size(); i++) {
            String[] columns = lines.get(i).split("\t", -1);
            if (columns.length != 2 || !columns[0].contains(":") || !columns[1].contains(":")) {
                throw new IllegalArgumentException("Malformed F08 scope row: " + source + ":" + (i + 1));
            }
            ResourceLocation registry = ResourceLocation.parse(columns[0]);
            ResourceLocation tag = ResourceLocation.parse(columns[1]);
            if (!scope.computeIfAbsent(registry, ignored -> new HashSet<>()).add(tag)) {
                throw new IllegalArgumentException("Duplicate F08 scope row: " + source + ":" + (i + 1));
            }
        }
        return scope;
    }

    private void captureCold(MinecraftServer server) {
        if (!(server instanceof GameTestServer)) {
            throw new IllegalStateException("F08 evidence is only supported in a disposable GameTest world");
        }
        writeSnapshot(server, 0);
        pendingReload = true;
    }

    private void reloadOnFirstTick(MinecraftServer server) {
        if (!pendingReload) return;
        pendingReload = false;
        List<String> original = List.copyOf(server.getPackRepository().getSelectedIds());
        Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PROBE_DIR);
        try {
            // Never overwrite an existing datapack. The probe is staged only after cold capture.
            Files.createDirectories(pack.getParent());
            Files.createDirectory(pack);
            int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"pack_format":%d,"description":"F08 reload evidence"}}
                    """.formatted(format), StandardOpenOption.CREATE_NEW);
            writeProbeTag(pack, "gtceu/tags/item/f08_reload_probe.json", "minecraft:stick");
            writeProbeTag(pack, "elevatorid/tags/block/elevators.json", "minecraft:stone");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot stage the F08 probe pack", e);
        }
        server.getPackRepository().reload();
        if (!server.getPackRepository().isAvailable(PROBE_PACK) || original.contains(PROBE_PACK)) {
            throw new IllegalStateException("Could not discover a new F08 probe pack: " + PROBE_PACK);
        }
        List<String> enabled = new ArrayList<>(original);
        enabled.add(PROBE_PACK);
        reloadAndCapture(server, enabled, 1);
        reloadAndCapture(server, original, 2);
        // The probe was created by this run. Remove only its known files and now-empty directories.
        try {
            Files.delete(pack.resolve("data/gtceu/tags/item/f08_reload_probe.json"));
            Files.delete(pack.resolve("data/elevatorid/tags/block/elevators.json"));
            for (String path : List.of("data/gtceu/tags/item", "data/gtceu/tags", "data/gtceu",
                    "data/elevatorid/tags/block", "data/elevatorid/tags", "data/elevatorid", "data", "pack.mcmeta")) {
                Files.delete(pack.resolve(path));
            }
            Files.delete(pack);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot remove the disposable F08 probe pack", e);
        }
    }

    private static void writeProbeTag(Path pack, String path, String value) throws IOException {
        Path tag = pack.resolve("data").resolve(path);
        Files.createDirectories(tag.getParent());
        Files.writeString(tag, """
                {"replace":true,"values":["%s"]}
                """.formatted(value), StandardOpenOption.CREATE_NEW);
    }

    private void reloadAndCapture(MinecraftServer server, List<String> packs, int phase) {
        // On the server thread reloadResources pumps pending tasks while waiting. Its successful
        // future covers apply, resource replacement and tag binding, not just resource discovery.
        LOGGER.info("F08 {} starting real resource reload {}", runId, phase);
        server.reloadResources(packs).join();
        writeSnapshot(server, phase);
    }

    private void writeSnapshot(MinecraftServer server, int reloadCount) {
        if (!server.isSameThread()) throw new IllegalStateException("F08 snapshot is off the server thread");
        Map<ResourceLocation, Registry<?>> live = new TreeMap<>();
        BuiltInRegistries.REGISTRY.forEach(registry -> live.put(registry.key().location(), registry));
        server.registryAccess().registries().forEach(entry -> live.put(entry.key().location(), entry.value()));
        server.reloadableRegistries().get().registries().forEach(entry -> live.put(entry.key().location(), entry.value()));

        Map<String, RegistryView> registries = new TreeMap<>();
        Set<String> boundRows = new TreeSet<>();
        live.forEach((id, registry) -> {
            boolean owned = isOwned(id);
            Set<ResourceLocation> scope = tagScope.getOrDefault(id, Set.of());
            if (BLOCK_REGISTRY.equals(id)) {
                scope = new HashSet<>(scope);
                scope.add(ELEVATOR_TAG);
            }
            RegistryView view = readRegistry(registry, owned, scope, entryScope.getOrDefault(id, Set.of()), boundRows);
            if (owned || !view.entries().isEmpty() || !view.tags().isEmpty()) registries.put(id.toString(), view);
        });
        List<String> mods = FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> mod.getMetadata().getId()).sorted().toList();
        String phase = PHASES.get(reloadCount);
        List<String> enabledFeatures = FeatureFlags.REGISTRY.toNames(server.getWorldData().enabledFeatures()).stream()
                .map(ResourceLocation::toString).sorted().toList();
        Snapshot snapshot = new Snapshot(1, "fabric", phase, runId, reloadCount, mods,
                List.copyOf(server.getPackRepository().getSelectedIds()), enabledFeatures, registries);
        try {
            writeAtomically(phase + "-bound-entries.tsv", "registry\tid\n" + String.join("", boundRows));
            Path target = writeAtomically(phase + ".json", JSON.toJson(snapshot) + "\n");
            LOGGER.info("F08 {} captured {} snapshot with {} registries: {}", runId, phase, registries.size(), target);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write F08 " + phase + " snapshot", e);
        }
    }

    private Path writeAtomically(String name, String content) throws IOException {
        Path temporary = Files.createTempFile(output, name, ".tmp");
        try {
            Files.writeString(temporary, content);
            return Files.move(temporary, output.resolve(name), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static <T> RegistryView readRegistry(Registry<T> registry, boolean owned, Set<ResourceLocation> scope,
                                                 Set<ResourceLocation> entryScope, Set<String> boundRows) {
        List<EntryView> entries = new ArrayList<>();
        for (T value : registry) {
            ResourceLocation id = registry.getKey(value);
            if (id == null) throw new IllegalStateException("Live registry entry without a name: " + registry.key());
            if (!owned && !isOwned(id) && !entryScope.contains(id)) continue;
            ResourceKey<T> expected = ResourceKey.create(registry.key(), id);
            boolean bound = registry.getHolder(id).filter(holder -> holder.isBound() && holder.is(expected) &&
                    holder.value() == value && holder.canSerializeIn(registry.holderOwner())).isPresent();
            if (bound) addBoundRow(registry, id, boundRows);
            entries.add(new EntryView(id.toString(), registry.getId(value), bound));
        }

        Map<String, List<String>> tags = new TreeMap<>();
        registry.getTags().forEach(pair -> {
            ResourceLocation id = pair.getFirst().location();
            var members = pair.getSecond().stream().map(Holder::unwrapKey).map(key -> key.orElseThrow(
                    () -> new IllegalStateException("Unkeyed tag member: " + registry.key() + " / " + id)))
                    .map(ResourceKey::location).toList();
            if (owned || isOwned(id) || scope.contains(id) || members.stream().anyMatch(RegistrySnapshotEvidence::isOwned)) {
                tags.put(id.toString(), members.stream().map(ResourceLocation::toString).toList());
                if (scope.contains(id)) {
                    pair.getSecond().stream().filter(holder -> holder.isBound() &&
                            holder.canSerializeIn(registry.holderOwner())).forEach(holder -> {
                                ResourceKey<T> key = holder.unwrapKey().orElseThrow();
                                if (registry.getHolder(key).filter(actual -> actual == holder).isPresent()) {
                                    addBoundRow(registry, key.location(), boundRows);
                                }
                            });
                }
            }
        });
        return new RegistryView(entries, tags);
    }

    private static void addBoundRow(Registry<?> registry, ResourceLocation id, Set<String> boundRows) {
        boundRows.add(registry.key().location() + "\t" + id + "\n");
    }

    private static boolean isOwned(ResourceLocation id) {
        return OWNER.equals(id.getNamespace());
    }

    private record EntryView(String id, int raw_id, boolean bound) {}

    private record RegistryView(List<EntryView> entries, Map<String, List<String>> tags) {}

    private record Snapshot(int schema, String loader, String phase, String run_id, int reload_count,
                            List<String> loaded_mods, List<String> enabled_packs, List<String> enabled_features,
                            Map<String, RegistryView> registries) {}
}
