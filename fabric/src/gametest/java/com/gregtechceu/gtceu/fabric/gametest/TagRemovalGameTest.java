package com.gregtechceu.gtceu.fabric.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class TagRemovalGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void projectedCharcoalWalls(GameTestHelper helper) {
        var registry = helper.getLevel().registryAccess().registryOrThrow(Registries.BLOCK);
        var key = TagKey.create(Registries.BLOCK, ResourceLocation.parse("gtceu:charcoal_pile_igniter_walls"));
        var tag = registry.getTag(key).orElseThrow(() -> new IllegalStateException("Missing projected tag " + key));
        var actual = tag.stream().map(holder -> {
            var entryKey = holder.unwrapKey().orElseThrow();
            helper.assertTrue(holder.isBound() && registry.getHolder(entryKey).orElseThrow() == holder,
                    "Tag does not use the bound block holder: " + entryKey);
            return entryKey.location();
        }).toList();
        // Observed NeoForge 21.1.248 order with optional integrations absent.
        var expected = defaultIds("dirt", "grass_block", "podzol", "coarse_dirt", "mycelium", "rooted_dirt",
                "dirt_path", "sand", "red_sand", "suspicious_sand", "terracotta", "white_terracotta",
                "orange_terracotta", "magenta_terracotta", "light_blue_terracotta", "yellow_terracotta",
                "lime_terracotta", "pink_terracotta", "gray_terracotta", "light_gray_terracotta", "cyan_terracotta",
                "purple_terracotta", "blue_terracotta", "brown_terracotta", "green_terracotta", "red_terracotta",
                "black_terracotta");
        helper.assertTrue(expected.equals(actual), key.location() + " expected " + expected + ", got " + actual);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void orderedPackRemovals(GameTestHelper helper) throws IOException {
        Path root = Files.createTempDirectory("kc-tag-removal-");
        try {
            Path base = root.resolve("base");
            Path middle = root.resolve("middle");
            Path top = root.resolve("top");
            write(base, "operations", """
                    {"values": ["stone", "dirt", "sand", "gravel", "moss_block"],
                     "remove": ["dirt", "kc_tag_test:absent_block"]}
                    """);
            write(middle, "operations", """
                    {"values": ["dirt", "clay", "sand"],
                     "remove": ["#kc_tag_test:z_removed", "stone", "clay", "#kc_tag_test:absent_tag"],
                     "fabric:remove": ["moss_block"]}
                    """);
            write(top, "operations", """
                    {"values": ["stone", "clay", "sand", "basalt", "dirt"]}
                    """);
            write(base, "z_removed", """
                    {"values": ["sand"]}
                    """);
            write(top, "z_removed", """
                    {"values": ["gravel"]}
                    """);
            write(base, "replacement", """
                    {"values": ["stone", "dirt"], "remove": ["sand"], "fabric:remove": ["gravel"]}
                    """);
            write(top, "replacement", """
                    {"replace": true, "values": ["sand", "gravel", "dirt"], "remove": [{"id": "dirt"}]}
                    """);
            write(base, "empty", """
                    {"values": ["stone"], "remove": ["stone"]}
                    """);
            write(top, "dependent", """
                    {"values": ["#kc_tag_test:operations", "#kc_tag_test:empty", "obsidian"]}
                    """);

            var registry = BuiltInRegistries.BLOCK;
            var loader = new TagLoader<>(id -> registry.getHolder(id).map(holder -> holder.key().location()), "tags/block");
            // Pack ordering must come from the actual stack, not grouping by source ID.
            try (var resources = resourceStack(base, middle, top)) {
                var tags = loader.loadAndBuild(resources);
                assertTag(helper, tags, "operations", "dirt", "stone", "clay", "sand", "basalt");
                assertTag(helper, tags, "replacement", "sand", "gravel");
                assertTag(helper, tags, "empty");
                assertTag(helper, tags, "dependent", "dirt", "stone", "clay", "sand", "basalt", "obsidian");
            }
            // Rebuild with only the lower definitions and the same loader. No removal state
            // or resolved nested tag data from the earlier stack may survive.
            try (var resources = resourceStack(base, middle)) {
                var tags = loader.loadAndBuild(resources);
                assertTag(helper, tags, "operations", "gravel", "dirt");
                assertTag(helper, tags, "replacement", "stone", "dirt");
                helper.assertTrue(!tags.containsKey(id("dependent")), "Removed pack's tag survived rebuild");
            }
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        helper.succeed();
    }

    private static MultiPackResourceManager resourceStack(Path... roots) {
        var sameSource = new PackLocationInfo("kc-tag-test", Component.literal("KC tag test"), PackSource.DEFAULT,
                Optional.empty());
        List<PackResources> packs = Arrays.stream(roots)
                .<PackResources>map(root -> new PathPackResources(sameSource, root)).toList();
        return new MultiPackResourceManager(PackType.SERVER_DATA, packs);
    }

    private static void write(Path pack, String name, String json) throws IOException {
        Path file = pack.resolve("data/kc_tag_test/tags/block/" + name + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("kc_tag_test", name);
    }

    private static void assertTag(GameTestHelper helper, Map<ResourceLocation, Collection<ResourceLocation>> tags,
                                  String name, String... expectedPaths) {
        var actual = tags.get(id(name));
        var expected = defaultIds(expectedPaths);
        helper.assertTrue(actual != null && expected.equals(List.copyOf(actual)),
                id(name) + " expected " + expected + ", got " + actual);
    }

    private static List<ResourceLocation> defaultIds(String... paths) {
        return Arrays.stream(paths).map(ResourceLocation::withDefaultNamespace).toList();
    }
}
