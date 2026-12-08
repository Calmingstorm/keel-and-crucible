package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.registry.FuelRegistry;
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
    private static Map<MaterialEntry, Holder.Reference<Item>> items = Map.of();
    private static Map<Item, MaterialEntry> materials = Map.of();
    private static List<Map.Entry<MaterialEntry, Holder.Reference<Item>>> taggedItems = List.of();
    private static List<FabricRegistrations.Entry<Item, TagPrefixItem>> orderedItems = List.of();
    private static boolean initialized;

    private GTMaterialItems() {}

    public static void generateMaterialItems() {
        if (initialized) throw new IllegalStateException("Material items already registered");
        var bindings = new LinkedHashMap<MaterialEntry, Holder.Reference<Item>>();
        var entries = new ArrayList<FabricRegistrations.Entry<Item, TagPrefixItem>>();
        var tags = new ArrayList<Map.Entry<MaterialEntry, Holder.Reference<Item>>>();
        var reverse = new LinkedHashMap<Item, MaterialEntry>();
        for (TagPrefix prefix : FabricRegistryBootstrap.TAG_PREFIXES) {
            if (!prefix.doGenerateItem()) continue;
            for (Material material : FabricRegistryBootstrap.MATERIALS) {
                material.requireFinalized();
                var key = new MaterialEntry(prefix, material);
                for (Item replacement : prefix.getIgnoredItems(material)) {
                    var holder = BuiltInRegistries.ITEM.wrapAsHolder(replacement);
                    if (!(holder instanceof Holder.Reference<Item> reference) || !reference.isBound()) {
                        throw new IllegalStateException("Unbound ignored item for " + key);
                    }
                    bindings.putIfAbsent(key, reference);
                    tags.add(Map.entry(key, reference));
                    reverse.putIfAbsent(replacement, key);
                }
                if (!prefix.doGenerateItem(material)) continue;
                var registration = new FabricRegistrations(material.getModid());
                var entry = registration.defer(BuiltInRegistries.ITEM, prefix.idPattern().formatted(material.getName()),
                        () -> new TagPrefixItem(new Item.Properties().stacksTo(prefix.maxStackSize()), prefix, material));
                registration.registerAll();
                int burnTime = entry.get().getItemBurnTime();
                if (burnTime > 0) FuelRegistry.INSTANCE.add(entry.get(), burnTime);
                entries.add(entry);
                bindings.put(key, entry.holder());
                tags.add(Map.entry(key, entry.holder()));
                reverse.put(entry.get(), key);
            }
        }
        orderedItems = List.copyOf(entries);
        taggedItems = List.copyOf(tags);
        items = Map.copyOf(bindings);
        materials = Map.copyOf(reverse);
        initialized = true;
    }

    public static List<FabricRegistrations.Entry<Item, TagPrefixItem>> entries() { return orderedItems; }

    public static Optional<Holder.Reference<Item>> getItem(TagPrefix prefix, Material material) {
        if (prefix.doGenerateBlock()) return GTMaterialBlocks.getItem(prefix, material);
        return Optional.ofNullable(items.get(new MaterialEntry(prefix, material)));
    }

    public static Optional<MaterialEntry> getMaterialEntry(Item item) {
        return Optional.ofNullable(materials.get(item)).or(() -> GTMaterialBlocks.getMaterialEntry(item));
    }

    /** Native material item tags are appended after all pack definitions on every load. */
    public static void appendItemTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        for (var entry : taggedItems) {
            var key = entry.getKey();
            var addition = new TagLoader.EntryWithSource(TagEntry.element(entry.getValue().key().location()), "GTCEu Custom Tags");
            for (var tag : key.tagPrefix().getAllItemTags(key.material())) {
                tags.computeIfAbsent(tag.location(), ignored -> new ArrayList<>()).add(addition);
            }
        }
    }
}
