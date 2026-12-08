package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.DeathDropCapture;
import com.gregtechceu.gtceu.fabric.gameplay.MagnetToss;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerDropMixin {

    @WrapOperation(method = "drop(Z)Z",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"),
                   require = 1, expect = 1, allow = 1)
    private ItemEntity gtceu$selectedToss(ServerPlayer player, ItemStack stack, boolean spread, boolean includeThrower,
                                          Operation<ItemEntity> original) {
        return MagnetToss.toss(player, () -> original.call(player, stack, spread, includeThrower));
    }

    @WrapOperation(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
                   require = 1, expect = 1, allow = 1)
    private boolean gtceu$beforeSpawningPlayerDrop(Level level, Entity entity, Operation<Boolean> original) {
        var player = (ServerPlayer) (Object) this;
        var drop = (ItemEntity) entity;
        MagnetToss.beforeSpawning(player, drop);
        // Inventory.dropAll uses this spawn sink rather than Entity.spawnAtLocation.
        return DeathDropCapture.capture(player, drop) || original.call(level, entity);
    }
}
