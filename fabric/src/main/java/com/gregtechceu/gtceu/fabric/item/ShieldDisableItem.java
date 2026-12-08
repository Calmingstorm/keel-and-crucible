package com.gregtechceu.gtceu.fabric.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Stack-sensitive item behavior at the point where a player has blocked a melee hit. */
public interface ShieldDisableItem {

    boolean canDisableShield(ItemStack weapon, ItemStack shield, Player defender, LivingEntity attacker);
}
