package com.gregtechceu.gtceu.fabric.mixin.f13item;

import com.gregtechceu.gtceu.fabric.item.ArmorSlotHooks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerArmorSlotTickMixin {

    @Inject(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"),
            require = 1, expect = 1, allow = 1)
    private void kc$tickServerArmorSlots(Entity entity, CallbackInfo ci) {
        ArmorSlotHooks.tickServer(entity);
    }
}
