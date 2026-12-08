package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.MaterialBlockItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.client.model.runtimegen.MaterialBlockModelGenerator;

import com.google.common.collect.ImmutableMap;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;

import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** Registers the native compressed block form after finalized material properties are available. */
public final class GTMaterialBlocks {

    // Main's block harvest levels are independent from the ore harvest levels.
    private static final List<TagKey<Block>> TOOL_TIERS = List.of(Tags.Blocks.NEEDS_WOOD_TOOL,
            BlockTags.NEEDS_STONE_TOOL, BlockTags.NEEDS_IRON_TOOL, BlockTags.NEEDS_DIAMOND_TOOL,
            Tags.Blocks.NEEDS_NETHERITE_TOOL, blockTag("needs_duranium_tool"), blockTag("needs_neutronium_tool"));
    private static ImmutableMap<Material, BlockEntry<MaterialBlock>> storageBlocks = ImmutableMap.of();

    private GTMaterialBlocks() {}

    public static void generateMaterialBlocks() {
        TagPrefix prefix = TagPrefix.block.value();
        var blocks = ImmutableMap.<Material, BlockEntry<MaterialBlock>>builder();
        for (Material material : GTRegistries.MATERIALS) {
            // The admitted content and assets belong to the core registrate.
            if (!REGISTRATE.getModid().equals(material.getModid()) || !prefix.doGenerateBlock(material)) continue;
            blocks.put(material, registerStorageBlock(prefix, material));
        }
        storageBlocks = blocks.build();
    }

    public static @Nullable BlockEntry<MaterialBlock> getBlock(TagPrefix prefix, Material material) {
        return prefix == TagPrefix.block.value() ? storageBlocks.get(material) : null;
    }

    private static BlockEntry<MaterialBlock> registerStorageBlock(TagPrefix prefix, Material material) {
        var block = REGISTRATE.block(prefix.idPattern().formatted(material.getName()),
                        properties -> new MaterialBlock(properties, prefix, material))
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                .blockstate(() -> (context, provider) -> MaterialBlockModelGenerator.generateBlock(provider, context.get()))
                .color(() -> () -> MaterialBlockModelGenerator.colors(material));
        for (var tag : prefix.getAllBlockTags(material)) block.tag(tag);
        for (var tag : prefix.miningToolTag()) block.tag(tag);
        block.tag(TOOL_TIERS.get(material.getBlockHarvestLevel()));

        var item = block.item(MaterialBlockItem::new)
                .model(() -> (context, provider) -> MaterialBlockModelGenerator.generateItem(provider, context.get()));
        for (var tag : prefix.getAllItemTags(material)) item.tag(tag);
        var dust = material.getProperty(PropertyKey.DUST);
        if (dust != null && dust.getBurnTime() > 0) {
            item.burnTime((int) (dust.getBurnTime() * prefix.getMaterialAmount(material) /
                    TagPrefix.dust.value().getMaterialAmount(material)));
        }
        return item.build().register();
    }

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, GTCEu.id(path));
    }
}
