package com.gregtechceu.gtceu.api.item;

import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public final class MaterialBlockItem extends BlockItem {
    public MaterialBlockItem(MaterialBlock block, Properties properties) { super(block, properties); }

    @Override
    public MaterialBlock getBlock() { return (MaterialBlock) super.getBlock(); }

    @Override
    public String getDescriptionId() { return getBlock().getDescriptionId(); }

    @Override
    public Component getDescription() { return getBlock().getName(); }

    @Override
    public Component getName(ItemStack stack) { return getDescription(); }

    public int getItemBurnTime() {
        var block = getBlock();
        var dust = block.material.getDustProperty();
        return dust == null ? 0 : (int) (dust.burnTime() * block.tagPrefix.getMaterialAmount(block.material) / GTTagPrefixes.M);
    }
}
