package com.gregtechceu.gtceu.fabric.mixin.f13item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Scoped equivalent of the native access rule for LivingEntity.breakItem. */
@Mixin(LivingEntity.class)
public interface LivingToolBreakInvoker {

    @Invoker("breakItem")
    void gtceu$breakTool(ItemStack stack);
}
