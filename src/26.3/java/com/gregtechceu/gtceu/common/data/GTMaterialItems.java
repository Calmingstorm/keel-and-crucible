package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.client.model.runtimegen.TagPrefixItemModelGenerator;
import com.google.common.collect.ImmutableTable;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import org.jetbrains.annotations.Nullable;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** Queues the admitted material forms on their actual Registrate during the item register event. */
public final class GTMaterialItems {

    private static ImmutableTable<TagPrefix, Material, ItemEntry<TagPrefixItem>> materialItems = ImmutableTable.of();

    private GTMaterialItems() {}

    public static void generateMaterialItems() {
        var items = ImmutableTable.<TagPrefix, Material, ItemEntry<TagPrefixItem>>builder();
        for (TagPrefix prefix : GTRegistries.TAG_PREFIXES) {
            if (!prefix.doGenerateItem()) continue;
            for (Material material : GTRegistries.MATERIALS) {
                // Addon materials are registered, but their item forms and owning asset packs are not ported yet.
                if (!REGISTRATE.getModid().equals(material.getModid()) || !prefix.doGenerateItem(material)) continue;
                items.put(prefix, material, generateMaterialItem(prefix, material));
            }
        }
        materialItems = items.build();
    }

    public static @Nullable ItemEntry<TagPrefixItem> getItem(TagPrefix prefix, Material material) {
        return materialItems.get(prefix, material);
    }

    private static ItemEntry<TagPrefixItem> generateMaterialItem(TagPrefix prefix, Material material) {
        var builder = REGISTRATE.item(prefix.idPattern().formatted(material.getName()),
                        properties -> new TagPrefixItem(properties, prefix, material))
                .properties(properties -> {
                    properties.stacksTo(prefix.maxStackSize());
                    return material.hasFlag(MaterialFlags.FIRE_RESISTANT) ? properties.fireResistant() : properties;
                })
                .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                .model(() -> (context, generator) -> TagPrefixItemModelGenerator.generate(generator, context.get()));
        // Dev datagen includes these forms; their common tags must also load on default production servers.
        if (prefix == TagPrefix.gemChipped.value() || prefix == TagPrefix.gemFlawed.value()) builder.asOptional();
        for (TagKey<Item> tag : prefix.getAllItemTags(material)) {
            builder.tag(tag);
        }
        for (TagKey<Item> tag : material.getItemTags()) {
            builder.tag(tag);
        }

        int burnTime = prefix.getBurnTime(material);
        if (burnTime > 0) builder.burnTime(burnTime);
        return builder.register();
    }
}
