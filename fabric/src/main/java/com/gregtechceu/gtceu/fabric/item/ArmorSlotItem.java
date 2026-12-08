package com.gregtechceu.gtceu.fabric.item;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Opt-in for GT armor behavior; ordinary armor retains vanilla ticking and wear. */
public interface ArmorSlotItem {

    default void tickArmorSlot(ItemStack stack, LivingEntity wearer, EquipmentSlot slot) {}

    default void tickLocalArmorSlot(ItemStack stack, Player wearer, EquipmentSlot slot) {}

    /** Legacy armor-logic notification on the server, before vanilla applies its own armor wear. */
    default void onArmorSlotDamage(ItemStack stack, LivingEntity wearer, EquipmentSlot slot, int amount) {}
}
