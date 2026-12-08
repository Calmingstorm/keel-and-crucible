package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class GemProjectionGameTest implements FabricGameTest {

    private record Grade(String prefix, String itemPattern, String tags, String icon, long amount, int stackSize,
                         int cokeFuel, boolean lowQuality) {}

    // Expected values are independent of the projected tables and come from native TagPrefix/TagPrefixItem.
    private static final List<Grade> GRADES = List.of(
            new Grade("gem", "%s_gem", "gems", "gem", 3628800L, 64, 3200, false),
            new Grade("chipped_gem", "chipped_%s_gem", "chipped_gems", "gem_chipped", 907200L, 64, 800, true),
            new Grade("flawed_gem", "flawed_%s_gem", "flawed_gems", "gem_flawed", 1814400L, 64, 1600, true),
            new Grade("flawless_gem", "flawless_%s_gem", "flawless_gems", "gem_flawless", 7257600L, 32, 6400, false),
            new Grade("exquisite_gem", "exquisite_%s_gem", "exquisite_gems", "gem_exquisite", 14515200L, 16, 12800, false));

    @GameTest(template = EMPTY_STRUCTURE)
    public void gemGradeMatrix(GameTestHelper helper) {
        boolean lowQuality = Boolean.getBoolean("kc.gametest.expectLowQualityGems");
        helper.assertTrue(ConfigHolder.INSTANCE.recipes.generateLowQualityGems == lowQuality,
                "The startup config does not match the GameTest's independent gem profile expectation");
        var sugar = GTMaterials.Sugar.get();
        var coke = GTMaterials.Coke.get();
        var charcoal = GTMaterials.Charcoal.get();
        var wax = GTMaterials.Wax.get();
        var materials = List.of(sugar, coke, charcoal, wax);
        for (var material : materials) {
            material.requireFinalized();
            helper.assertTrue(material.hasGemProperty() && material.getRegistryHolder().isBound(),
                    "Missing finalized GemProperty: " + material);
            int harvestLevel = material == sugar || material == charcoal ? 1 : 2;
            int burnTime = material == coke ? 3200 : material == charcoal ? 1600 : 0;
            var dust = material.getDustProperty();
            helper.assertTrue(dust != null && dust.harvestLevel() == harvestLevel && dust.burnTime() == burnTime,
                    "Wrong native dust property after GemProperty finalization: " + material);
        }
        for (var grade : GRADES) {
            var prefixId = FabricRegistryBootstrap.id(grade.prefix);
            var prefixHolder = FabricRegistryBootstrap.TAG_PREFIXES.getHolder(prefixId).orElseThrow();
            var prefix = prefixHolder.value();
            helper.assertTrue(prefixHolder.isBound() && prefix.getRegistryHolder() == prefixHolder
                    && prefix.doGenerateItem() && !prefix.doGenerateBlock() && prefix.unificationEnabled()
                    && prefix.generateRecycling() && prefix.maxStackSize() == grade.stackSize
                    && prefix.materialIconType().equals(grade.icon), "Wrong native prefix metadata: " + prefixId);
            for (var material : materials) {
                String name = material.getName();
                var id = FabricRegistryBootstrap.id(grade.itemPattern.formatted(name));
                var member = itemTag(grade.tags + "/" + name);
                var parent = itemTag(grade.tags);
                boolean normal = grade.prefix.equals("gem");
                boolean ignored = material == charcoal || material == wax
                        || (material == sugar && !normal && !grade.lowQuality);
                Item alias = normal && material == charcoal ? Items.CHARCOAL
                        : normal && material == wax ? Items.HONEYCOMB : null;
                boolean generated = !ignored && (!grade.lowQuality || lowQuality);
                helper.assertTrue(prefix.getMaterialAmount(material) == grade.amount
                        && prefix.getItemTags(material).equals(List.of(member)) && prefix.getItemParentTags().equals(List.of(parent))
                        && prefix.isIgnored(material) == ignored && prefix.doGenerateItem(material) == generated
                        && prefix.getIgnoredItems(material).equals(alias == null ? List.of() : List.of(alias)),
                        "Wrong amount, tag IDs or ignore/generation state for " + id);
                var holder = GTMaterialItems.getItem(prefix, material);
                if (generated) {
                    var registered = BuiltInRegistries.ITEM.getHolder(id).orElseThrow();
                    helper.assertTrue(holder.orElseThrow() == registered && registered.value() instanceof TagPrefixItem,
                            "Missing generated item or wrong holder for " + id);
                    var item = (TagPrefixItem) registered.value();
                    int fuel = material == coke ? grade.cokeFuel : 0;
                    helper.assertTrue(item.material == material && item.tagPrefix == prefix
                            && item.getDefaultMaxStackSize() == grade.stackSize && item.getItemBurnTime() == fuel,
                            "Wrong item binding, stack size, or fuel for " + id);
                    assertFuel(helper, item, fuel);
                    assertItemBinding(helper, registered, material, prefix, grade.amount, member, parent);
                } else {
                    helper.assertTrue(!BuiltInRegistries.ITEM.containsKey(id), "Generated a suppressed or aliased item: " + id);
                    if (alias != null) {
                        var vanilla = alias.builtInRegistryHolder();
                        helper.assertTrue(holder.orElseThrow() == vanilla, "Alias did not resolve to its vanilla holder: " + id);
                        assertFuel(helper, alias, material == charcoal ? 1600 : 0);
                        assertItemBinding(helper, vanilla, material, prefix, grade.amount, member, parent);
                    } else {
                        helper.assertTrue(holder.isEmpty() && BuiltInRegistries.ITEM.getTag(member).isEmpty(),
                                "A suppressed form came back as a replacement or a material tag: " + id);
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gemSideForms(GameTestHelper helper) {
        var sugar = GTMaterials.Sugar.get();
        var coke = GTMaterials.Coke.get();
        var charcoal = GTMaterials.Charcoal.get();
        var wax = GTMaterials.Wax.get();
        var dust = GTTagPrefixes.dust.get();
        var block = GTTagPrefixes.block.get();
        helper.assertTrue(dust.isIgnored(sugar) && !BuiltInRegistries.ITEM.containsKey(FabricRegistryBootstrap.id("sugar_dust"))
                && GTMaterialItems.getItem(dust, sugar).orElseThrow().value() == Items.SUGAR,
                "Vanilla sugar replaces dust, not the regular Sugar gem");
        assertItemBinding(helper, Items.SUGAR.builtInRegistryHolder(), sugar, dust, 3628800L,
                itemTag("dusts/sugar"), itemTag("dusts"));
        for (var material : List.of(sugar, coke, charcoal, wax)) {
            String name = material.getName();
            var id = FabricRegistryBootstrap.id(name + "_block");
            var registered = GTMaterialBlocks.getBlock(block, material).orElseThrow();
            long amount = material == wax ? 14515200L : 32659200L;
            if (material == wax) {
                helper.assertTrue(registered == Blocks.HONEYCOMB_BLOCK.builtInRegistryHolder() && block.isIgnored(wax)
                        && !BuiltInRegistries.BLOCK.containsKey(id) && !BuiltInRegistries.ITEM.containsKey(id),
                        "Wax storage must bind the vanilla Honeycomb Block without a duplicate");
            } else {
                helper.assertTrue(registered == BuiltInRegistries.BLOCK.getHolder(id).orElseThrow()
                        && block.doGenerateBlock(material), "Missing native storage block: " + id);
            }
            var item = registered.value().asItem();
            helper.assertTrue(GTMaterialItems.getItem(block, material).orElseThrow() == item.builtInRegistryHolder()
                    && registered.is(TagKey.create(Registries.BLOCK,
                            ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/" + name))),
                    "Storage block holder or block tag is missing: " + id);
            assertItemBinding(helper, item.builtInRegistryHolder(), material, block, amount,
                    itemTag("storage_blocks/" + name), itemTag("storage_blocks"));
            assertFuel(helper, item, material == coke ? 28800 : material == charcoal ? 14400 : 0);
        }
        var fluidId = FabricRegistryBootstrap.id("wax");
        helper.assertTrue(wax.getFluid() instanceof GTFluid, "Wax lost its native fluid property");
        var fluid = (GTFluid) wax.getFluid();
        helper.assertTrue(BuiltInRegistries.FLUID.getHolder(fluidId).orElseThrow().value() == fluid
                && BuiltInRegistries.FLUID.getHolder(fluidId.withPrefix("flowing_")).orElseThrow().value() == fluid.getFlowing()
                && BuiltInRegistries.ITEM.getHolder(fluidId.withSuffix("_bucket")).orElseThrow().value() == fluid.getBucket(),
                "Wax fluid, flowing fluid or bucket is not bound at the native ID");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gemTagPackOrder(GameTestHelper helper) throws IOException {
        var root = Files.createTempDirectory("kc-gem-tag-");
        try {
            var cokeTag = itemTag("gems/coke").location();
            var waxTag = itemTag("gems/wax").location();
            var suppressedTag = itemTag("flawless_gems/sugar").location();
            var coke = FabricRegistryBootstrap.id("coke_gem");
            var honeycomb = ResourceLocation.withDefaultNamespace("honeycomb");
            var stick = ResourceLocation.withDefaultNamespace("stick");
            writeTag(root, cokeTag, "gtceu:coke_gem");
            writeTag(root, waxTag, "minecraft:honeycomb");
            writeTag(root, suppressedTag, null);
            var loader = new TagLoader<>(id -> BuiltInRegistries.ITEM.getHolder(id).map(holder -> holder.key().location()),
                    "tags/item");
            try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                    List.of(new PathPackResources(packInfo("kc-gem-tag"), root)))) {
                var loaded = loader.loadAndBuild(resources);
                helper.assertTrue(List.copyOf(loaded.get(cokeTag)).equals(List.of(stick, coke))
                        && List.copyOf(loaded.get(waxTag)).equals(List.of(stick, honeycomb))
                        && List.copyOf(loaded.get(suppressedTag)).equals(List.of(stick)),
                        "GT gem tags must append generated items and aliases after pack removals, never suppressions");
            }
            try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of())) {
                var restored = loader.loadAndBuild(resources);
                helper.assertTrue(List.copyOf(restored.get(cokeTag)).equals(List.of(coke))
                        && List.copyOf(restored.get(waxTag)).equals(List.of(honeycomb)) && !restored.containsKey(suppressedTag),
                        "Rebuilding without the pack leaked its members into the gem tags");
            }
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gemModelResources(GameTestHelper helper) throws IOException {
        // Validate the packaged client resources using the pack reader without loading client-only classes on the server.
        var mod = FabricLoader.getInstance().getModContainer("gtceu").orElseThrow();
        for (String model : List.of("dull/gem", "lignite/gem", "dull/gem_chipped", "dull/gem_flawed",
                "dull/gem_flawless", "dull/gem_exquisite")) {
            String path = "item/material_sets/" + model;
            var modelId = FabricRegistryBootstrap.id("models/" + path + ".json");
            String entryPath = "assets/gtceu/" + modelId.getPath();
            Path root = mod.getRootPaths().stream().filter(candidate -> Files.isRegularFile(candidate.resolve(entryPath)))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Missing packaged model: " + modelId));
            try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                    List.of(new PathPackResources(packInfo("kc-gem-assets"), root)));
                    var reader = resources.getResourceOrThrow(modelId).openAsReader()) {
                var definition = GsonHelper.parse(reader);
                var parent = ResourceLocation.parse(GsonHelper.getAsString(definition, "parent"));
                var textures = GsonHelper.getAsJsonObject(definition, "textures");
                var suffixes = model.equals("lignite/gem")
                        ? List.of("", "_secondary") : List.of("", "_secondary", "_overlay");
                helper.assertTrue(parent.equals(ResourceLocation.withDefaultNamespace("item/generated"))
                        && textures.size() == suffixes.size(), "Wrong parent or layer count for " + modelId);
                for (int i = 0; i < suffixes.size(); i++) {
                    String sprite = path + suffixes.get(i);
                    helper.assertTrue(GsonHelper.getAsString(textures, "layer" + i).equals("gtceu:" + sprite)
                            && resources.getResource(FabricRegistryBootstrap.id("textures/" + sprite + ".png")).isPresent(),
                            "Missing native gem sprite or model layer: " + sprite);
                }
            }
        }
        helper.succeed();
    }

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }

    private static PackLocationInfo packInfo(String id) {
        return new PackLocationInfo(id, Component.literal(id), PackSource.DEFAULT, Optional.empty());
    }

    private static void writeTag(Path root, ResourceLocation tag, String removed) throws IOException {
        var file = root.resolve("data/" + tag.getNamespace() + "/tags/item/" + tag.getPath() + ".json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"replace\":true,\"values\":[\"minecraft:stick\"]"
                + (removed == null ? "" : ",\"remove\":[\"" + removed + "\"]") + "}");
    }

    private static void assertItemBinding(GameTestHelper helper, Holder.Reference<Item> holder, Material material,
                                          TagPrefix prefix, long amount, TagKey<Item> member, TagKey<Item> parent) {
        var entry = GTMaterialItems.getMaterialEntry(holder.value()).orElseThrow();
        var boundTag = BuiltInRegistries.ITEM.getTag(member).orElseThrow();
        helper.assertTrue(holder.isBound() && holder.is(parent) && boundTag.size() == 1 && boundTag.get(0) == holder
                && entry.tagPrefix() == prefix && entry.material() == material && entry.getMaterialAmount() == amount,
                "Wrong reverse lookup, amount or bound tag for " + holder.key().location());
    }

    private static void assertFuel(GameTestHelper helper, Item item, int expected) {
        int actual = Optional.ofNullable(FuelRegistry.INSTANCE.get(item)).orElse(0);
        helper.assertTrue(actual == expected, "Wrong furnace fuel for " + BuiltInRegistries.ITEM.getKey(item)
                + ": expected " + expected + ", got " + actual);
    }
}
