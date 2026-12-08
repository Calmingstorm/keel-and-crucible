package com.gregtechceu.gtceu.api.item;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The real generated item for the supported plain-dust prefixes. */
public final class TagPrefixItem extends Item {
    public final TagPrefix tagPrefix;
    public final Material material;

    public TagPrefixItem(Properties properties, TagPrefix tagPrefix, Material material) {
        super(properties);
        this.tagPrefix = tagPrefix;
        this.material = material;
    }

    @Override
    public String getDescriptionId() { return tagPrefix.getUnlocalizedName(material); }
    @Override
    public Component getDescription() { return tagPrefix.getLocalizedName(material); }
    @Override
    public Component getName(ItemStack stack) { return getDescription(); }

    public int getItemBurnTime() {
        return (int) (material.getDustProperty().burnTime() * tagPrefix.getMaterialAmount(material) / GTTagPrefixes.M);
    }
}
