package com.gregtechceu.gtceu.api.block;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;

/** The native plain storage-block behavior; frame and ore behaviors are separate. */
public final class MaterialBlock extends Block {
    public final TagPrefix tagPrefix;
    public final Material material;

    public MaterialBlock(Properties properties, TagPrefix tagPrefix, Material material) {
        super(properties);
        this.tagPrefix = tagPrefix;
        this.material = material;
    }

    @Override
    public String getDescriptionId() { return tagPrefix.getUnlocalizedName(material); }

    @Override
    public MutableComponent getName() { return tagPrefix.getLocalizedName(material); }
}
