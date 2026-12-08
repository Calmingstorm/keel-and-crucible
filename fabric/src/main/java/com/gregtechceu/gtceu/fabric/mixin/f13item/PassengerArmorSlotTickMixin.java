package com.gregtechceu.gtceu.fabric.mixin.f13item;

import com.gregtechceu.gtceu.fabric.item.ArmorSlotHooks;

import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class PassengerArmorSlotTickMixin {

    @Inject(method = "rideTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"),
            require = 1, expect = 1, allow = 1)
    private void kc$tickPassengerArmorSlots(CallbackInfo ci) {
        ArmorSlotHooks.tickServer((Entity) (Object) this);
    }
}
