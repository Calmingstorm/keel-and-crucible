package com.gregtechceu.gtceu.client.model.runtimegen;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.item.MaterialBlockItem;

import com.tterrag.registrate.providers.generators.RegistrateBlockModelGenerator;
import com.tterrag.registrate.providers.generators.RegistrateItemModelGenerator;

import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.resources.Identifier;

import java.util.List;

import static net.minecraft.client.data.models.BlockModelGenerators.plainVariant;

/** 26.3 world and item models using the original storage block layers. */
public final class MaterialBlockModelGenerator {

    private MaterialBlockModelGenerator() {}

    public static void generateBlock(RegistrateBlockModelGenerator generator, MaterialBlock block) {
        // 26.3 derives quad render layers from sprite transparency.
        generator.blockStateOutput.accept(MultiPartGenerator.multiPart(block)
                .with(plainVariant(model(block.material, "block")))
                .with(plainVariant(model(block.material, "block_secondary"))));
    }

    public static void generateItem(RegistrateItemModelGenerator generator, MaterialBlockItem item) {
        var primary = new TagPrefixItemModelGenerator.MaterialTint(0);
        var secondary = new TagPrefixItemModelGenerator.MaterialTint(1);
        generator.itemModelOutput.accept(item, ItemModelUtils.composite(
                ItemModelUtils.tintedModel(model(item.material, "block"), primary),
                ItemModelUtils.tintedModel(model(item.material, "block_secondary"), primary, secondary)));
    }

    public static List<BlockTintSource> colors(Material material) {
        return List.of(BlockTintSources.constant(material.getLayerARGB(0)),
                BlockTintSources.constant(material.getLayerARGB(1)));
    }

    private static Identifier model(Material material, String path) {
        // Follow the native icon-set inheritance to the nearest ported storage model.
        var icon = material.getMaterialIconSet();
        while (icon.parentIconset != null && icon != MaterialIconSet.SHINY.value()) {
            icon = icon.parentIconset.value();
        }
        return GTCEu.id("block/material_sets/" + (icon == MaterialIconSet.SHINY.value() ? "shiny" : "dull") + "/" + path);
    }
}
