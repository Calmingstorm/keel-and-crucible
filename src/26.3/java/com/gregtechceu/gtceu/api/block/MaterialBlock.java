package com.gregtechceu.gtceu.api.block;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;

/** Native full-cube material block. Ore and frame behaviours are not admitted here. */
public final class MaterialBlock extends Block {

    public final TagPrefix tagPrefix;
    public final Material material;

    public MaterialBlock(Properties properties, TagPrefix tagPrefix, Material material) {
        super(properties);
        this.tagPrefix = tagPrefix;
        this.material = material;
    }

    @Override
    public MutableComponent getName() {
        return tagPrefix.getLocalizedName(material);
    }
}
