package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.DeathDropCapture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntity.class)
abstract class LivingDeathDropMixin {

    @WrapMethod(method = "dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V")
    private void gtceu$collectDeathDrops(ServerLevel level, DamageSource source, Operation<Void> original) {
        DeathDropCapture.dropLoot((LivingEntity) (Object) this, level, source, () -> original.call(level, source));
    }
}
