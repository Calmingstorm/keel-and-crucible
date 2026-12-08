package com.gregtechceu.gtceu.fabric.client.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricPipeGameplay;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
public abstract class LaserPipeUseClientMixin {

    @ModifyExpressionValue(method = "performUseItemOn",
                           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSecondaryUseActive()Z"),
                           require = 1, expect = 1, allow = 1)
    private boolean gtceu$pipeSneakUse(boolean secondaryUse, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        return FabricPipeGameplay.suppressBlockUse(secondaryUse, player, hit.getBlockPos());
    }
}
