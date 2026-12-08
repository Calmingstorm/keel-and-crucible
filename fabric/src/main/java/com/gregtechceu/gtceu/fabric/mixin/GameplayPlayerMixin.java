package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricGameplayLifecycle;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class GameplayPlayerMixin {

    @Inject(method = "tick", at = @At("HEAD"), require = 1, expect = 1, allow = 1)
    private void kc$applyBlockSpeed(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) {
            FabricGameplayLifecycle.updateBlockSpeed(player);
        }
    }
}
