package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.MagnetToss;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PlayerTossMixin {

    @WrapOperation(method = "drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"),
                   require = 1, expect = 1, allow = 1)
    private ItemEntity gtceu$inventoryToss(Player player, ItemStack stack, boolean spread, boolean includeThrower,
                                           Operation<ItemEntity> original) {
        return MagnetToss.toss(player, () -> original.call(player, stack, spread, includeThrower));
    }
}
