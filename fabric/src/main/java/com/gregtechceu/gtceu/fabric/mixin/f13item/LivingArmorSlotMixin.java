package com.gregtechceu.gtceu.fabric.mixin.f13item;

import com.gregtechceu.gtceu.fabric.item.ArmorSlotHooks;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingArmorSlotMixin {

    @Inject(method = "tick", at = @At("HEAD"), require = 1, expect = 1, allow = 1)
    private void kc$tickLocalArmorSlots(CallbackInfo ci) {
        ArmorSlotHooks.tickClient((LivingEntity) (Object) this);
    }

    @Inject(method = "getDamageAfterArmorAbsorb",
            at = @At(value = "INVOKE",
                     target = "Lnet/minecraft/world/entity/LivingEntity;hurtArmor(Lnet/minecraft/world/damagesource/DamageSource;F)V"),
            require = 1, expect = 1, allow = 1)
    private void kc$damageArmorSlots(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        ArmorSlotHooks.beforeArmorWear((LivingEntity) (Object) this, amount);
    }
}
