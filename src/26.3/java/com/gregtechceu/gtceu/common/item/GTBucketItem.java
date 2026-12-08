package com.gregtechceu.gtceu.common.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

public final class GTBucketItem extends BucketItem {

    public GTBucketItem(Fluid fluid, Properties properties) {
        super(fluid, properties.overrideDescription("item.gtceu.bucket"));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(), content.getFluidType().getDescription());
    }
}
