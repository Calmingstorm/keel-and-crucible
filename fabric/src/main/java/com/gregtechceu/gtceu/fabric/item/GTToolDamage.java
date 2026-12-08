package com.gregtechceu.gtceu.fabric.item;

import com.gregtechceu.gtceu.fabric.mixin.f13item.LivingToolBreakInvoker;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import org.jetbrains.annotations.Nullable;

/** Mechanical GT tool wear, not a replacement for vanilla ItemStack.hurtAndBreak. */
public final class GTToolDamage {

    private GTToolDamage() {}

    /** Apply the native GT wear rule to a damageable GT tool. Null users have no enchantment context. */
    public static void damage(ItemStack stack, @Nullable LivingEntity user, int amount) {
        if (stack.isEmpty() || stack.has(DataComponents.UNBREAKABLE) || amount <= 0 ||
                user instanceof Player player && player.hasInfiniteMaterials()) {
            return;
        }

        if (user != null && user.level() instanceof ServerLevel level) {
            amount = EnchantmentHelper.processDurabilityChange(level, stack, amount);
            if (amount <= 0) return;
        }

        // Vanilla clamps setDamageValue to MAX_DAMAGE. Compare the requested damage, not the clamped component.
        long newDamage = (long) stack.getDamageValue() + amount;
        int storedDamage = (int) Math.min(Integer.MAX_VALUE, newDamage);
        if (user instanceof ServerPlayer player) {
            CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(player, stack, storedDamage);
        }
        stack.setDamageValue(storedDamage);
        if (newDamage > stack.getMaxDamage()) {
            // Vanilla ServerPlayer awards ITEM_BROKEN from onEquippedItemBroken; NeoForge removes that award.
            if (user instanceof Player player && !(player instanceof ServerPlayer)) {
                player.awardStat(Stats.ITEM_BROKEN.get(stack.getItem()));
            }
            if (user != null) {
                ((LivingToolBreakInvoker) user).gtceu$breakTool(stack);
                var hand = user.isUsingItem() ? user.getUsedItemHand() : InteractionHand.MAIN_HAND;
                user.onEquippedItemBroken(stack.getItem(), LivingEntity.getSlotForHand(hand));
            }
            stack.shrink(1);
        }
    }
}
