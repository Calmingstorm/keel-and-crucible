package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricBlockUse;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public abstract class LaserPipeUseMixin {

    // After Fabric's cancellable callback, feature validation and the spectator branch, before block use.
    @Inject(method = "useItemOn",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"),
            cancellable = true, require = 1, expect = 1, allow = 1)
    private void gtceu$useFirst(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        var result = FabricBlockUse.useFirst(player, stack, hand, hit);
        if (result != InteractionResult.PASS) cir.setReturnValue(result);
    }

    @ModifyExpressionValue(method = "useItemOn",
                           at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"),
                           require = 1, expect = 1, allow = 1)
    private boolean gtceu$pipeSneakUse(boolean secondaryUse, ServerPlayer player, Level level, ItemStack stack,
                                      InteractionHand hand, BlockHitResult hit) {
        return FabricBlockUse.suppressBlockUse(secondaryUse, player, hit.getBlockPos());
    }
}
