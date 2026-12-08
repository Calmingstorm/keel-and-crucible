package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.DeathDropCapture;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class EntityDropMixin {

    @WrapOperation(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
                   require = 1, expect = 1, allow = 1)
    private boolean gtceu$captureDeathDrop(Level level, Entity entity, Operation<Boolean> original) {
        return DeathDropCapture.capture((Entity) (Object) this, (ItemEntity) entity) || original.call(level, entity);
    }
}
