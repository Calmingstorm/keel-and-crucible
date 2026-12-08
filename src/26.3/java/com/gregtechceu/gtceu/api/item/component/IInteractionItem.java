package com.gregtechceu.gtceu.api.item.component;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

import org.jetbrains.annotations.Nullable;

public interface IInteractionItem extends IItemComponent {

    default InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return InteractionResult.PASS;
    }

    default InteractionResult useOn(UseOnContext context) {
        return InteractionResult.PASS;
    }

    default InteractionResult use(ItemStack stack, Level level, Player player, InteractionHand usedHand) {
        // Vanilla handles starting consumption via the stack's CONSUMABLE data component.
        return InteractionResult.PASS;
    }

    default ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        // ComponentItem already applies vanilla on-consume effects before these hooks.
        return stack;
    }

    /** Return null to leave the animation to another component or to vanilla. */
    default @Nullable ItemUseAnimation getUseAnimation(ItemStack stack) {
        return null;
    }

    default void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {}

    default InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
                                                  InteractionHand usedHand) {
        return InteractionResult.PASS;
    }

    default boolean sneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        return false;
    }

    default boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        return false;
    }
}
