package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The admitted prefix/material cross product, backed by actual registered items. */
public final class GTMaterialItems {
    private static Map<MaterialEntry, FabricRegistrations.Entry<Item, TagPrefixItem>> items = Map.of();
    private static Map<Item, MaterialEntry> materials = Map.of();
    private static List<FabricRegistrations.Entry<Item, TagPrefixItem>> orderedItems = List.of();
    private static boolean initialized;

    private GTMaterialItems() {}

    public static void generateMaterialItems() {
        if (initialized) throw new IllegalStateException("Material items already registered");
        var registration = new FabricRegistrations("gtceu");
        var entries = new LinkedHashMap<MaterialEntry, FabricRegistrations.Entry<Item, TagPrefixItem>>();
        for (TagPrefix prefix : FabricRegistryBootstrap.TAG_PREFIXES) {
            if (!prefix.doGenerateItem()) continue;
            for (Material material : FabricRegistryBootstrap.MATERIALS) {
                if (!prefix.doGenerateItem(material)) continue;
                var key = new MaterialEntry(prefix, material);
                entries.put(key, registration.defer(BuiltInRegistries.ITEM, prefix.idPattern().formatted(material.getName()),
                        () -> new TagPrefixItem(new Item.Properties().stacksTo(prefix.maxStackSize()), prefix, material)));
            }
        }
        registration.registerAll();
        var reverse = new LinkedHashMap<Item, MaterialEntry>();
        entries.forEach((material, entry) -> reverse.put(entry.get(), material));
        orderedItems = List.copyOf(entries.values());
        items = Map.copyOf(entries);
        materials = Map.copyOf(reverse);
        initialized = true;
    }

    public static List<FabricRegistrations.Entry<Item, TagPrefixItem>> entries() { return orderedItems; }

    public static Optional<Holder.Reference<Item>> getItem(TagPrefix prefix, Material material) {
        var entry = items.get(new MaterialEntry(prefix, material));
        return entry == null ? Optional.empty() : Optional.of(entry.holder());
    }

    public static Optional<MaterialEntry> getMaterialEntry(Item item) {
        return Optional.ofNullable(materials.get(item));
    }

    /** Native material item tags are appended after all pack definitions on every load. */
    public static void appendItemTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        for (var entry : orderedItems) {
            var item = entry.get();
            var addition = new TagLoader.EntryWithSource(TagEntry.element(entry.key().location()), "GTCEu Custom Tags");
            for (var tag : item.tagPrefix.getAllItemTags(item.material)) {
                tags.computeIfAbsent(tag.location(), ignored -> new ArrayList<>()).add(addition);
            }
        }
    }
}
