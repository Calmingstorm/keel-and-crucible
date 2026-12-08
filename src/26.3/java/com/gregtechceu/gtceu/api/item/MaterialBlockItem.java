package com.gregtechceu.gtceu.api.item;

import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public final class MaterialBlockItem extends BlockItem {

    public final TagPrefix tagPrefix;
    public final Material material;

    public MaterialBlockItem(MaterialBlock block, Properties properties) {
        super(block, properties);
        this.tagPrefix = block.tagPrefix;
        this.material = block.material;
    }

    @Override
    public Component getName(ItemStack stack) {
        return getBlock().getName();
    }
}
