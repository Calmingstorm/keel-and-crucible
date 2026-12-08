package com.gregtechceu.gtceu.fabric.client.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricBlockUse;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class LaserPipeUseClientMixin {

    // Keep vanilla prediction's packet even when the item preempts local block use.
    @Inject(method = "performUseItemOn",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"),
            cancellable = true, require = 1, expect = 1, allow = 1)
    private void gtceu$useFirst(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                CallbackInfoReturnable<InteractionResult> cir) {
        var result = FabricBlockUse.useFirst(player, player.getItemInHand(hand), hand, hit);
        if (result != InteractionResult.PASS) cir.setReturnValue(result);
    }

    @ModifyExpressionValue(method = "performUseItemOn",
                           at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSecondaryUseActive()Z"),
                           require = 1, expect = 1, allow = 1)
    private boolean gtceu$pipeSneakUse(boolean secondaryUse, LocalPlayer player, InteractionHand hand, BlockHitResult hit) {
        return FabricBlockUse.suppressBlockUse(secondaryUse, player, hit.getBlockPos());
    }
}
