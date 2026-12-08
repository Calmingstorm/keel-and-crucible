package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricPipeGameplay;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
public abstract class LaserPipeUseMixin {

    @ModifyExpressionValue(method = "useItemOn",
                           at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"),
                           require = 1, expect = 1, allow = 1)
    private boolean gtceu$pipeSneakUse(boolean secondaryUse, ServerPlayer player, Level level, ItemStack stack,
                                      InteractionHand hand, BlockHitResult hit) {
        return FabricPipeGameplay.suppressBlockUse(secondaryUse, player, hit.getBlockPos());
    }
}
