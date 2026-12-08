package com.gregtechceu.gtceu.fabric.client.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineGameplay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MachineAttackClientMixin {

    @Shadow @Final private Minecraft minecraft;

    // Both START prediction paths (survival and creative). Replace only local work, not the packet.
    @WrapOperation(method = "startDestroyBlock",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;startPrediction(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/multiplayer/prediction/PredictiveAction;)V"),
                   require = 2, expect = 2, allow = 2)
    private void gtceu$startAttack(MultiPlayerGameMode mode, ClientLevel level, PredictiveAction action,
                                  Operation<Void> original, BlockPos pos, Direction face) {
        original.call(mode, level, gtceu$attackPrediction(level, action, pos, face));
    }

    // The first continuation prediction is creative START; the second is survival STOP.
    @WrapOperation(method = "continueDestroyBlock",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;startPrediction(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/multiplayer/prediction/PredictiveAction;)V", ordinal = 0),
                   require = 1, expect = 1, allow = 1)
    private void gtceu$continueCreativeAttack(MultiPlayerGameMode mode, ClientLevel level, PredictiveAction action,
                                             Operation<Void> original, BlockPos pos, Direction face) {
        original.call(mode, level, gtceu$attackPrediction(level, action, pos, face));
    }

    @Unique
    private PredictiveAction gtceu$attackPrediction(ClientLevel level, PredictiveAction vanilla, BlockPos pos,
                                                   Direction face) {
        if (!FabricMachineGameplay.attack(minecraft.player, level, pos, face)) return vanilla;
        return sequence -> new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                pos, face, sequence);
    }

    // Survival hold: after progress tracking, before vanilla emits STOP and predicts block removal.
    @Inject(method = "continueDestroyBlock",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/tutorial/Tutorial;onDestroyBlock(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;F)V", ordinal = 1, shift = At.Shift.AFTER),
            cancellable = true, require = 1, expect = 1, allow = 1)
    private void gtceu$holdAttack(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (FabricMachineGameplay.attack(minecraft.player, minecraft.level, pos, face)) cir.setReturnValue(true);
    }
}
