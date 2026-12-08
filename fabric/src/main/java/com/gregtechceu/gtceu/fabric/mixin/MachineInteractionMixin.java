package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineGameplay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public abstract class MachineInteractionMixin {

    @Shadow @Final protected ServerPlayer player;
    @Shadow protected ServerLevel level;
    @Shadow public abstract GameType getGameModeForPlayer();

    // Fabric's START-only AttackBlockCallback runs first. All three mining packets reach the same trait dispatch.
    @Inject(method = "handleBlockBreakAction",
            at = @At(value = "FIELD", target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;START_DESTROY_BLOCK:Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;"),
            cancellable = true, require = 1, expect = 1, allow = 1)
    private void gtceu$attackMachine(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face,
                                     int height, int sequence, CallbackInfo ci) {
        var machine = FabricMachineGameplay.machineAt(level, pos);
        if (machine == null) return;
        if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK &&
                (!level.mayInteract(player, pos) || player.blockActionRestricted(level, pos, getGameModeForPlayer()))) {
            return;
        }
        if (machine.onLeftClick(player, InteractionHand.MAIN_HAND, face)) {
            player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
            ci.cancel();
        }
    }

    // Ownership precedes Fabric's BEFORE break callback and any GT mining side effects attached to it.
    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true, require = 1, expect = 1, allow = 1)
    private void gtceu$checkMachineOwner(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!FabricMachineGameplay.canBreak(player, FabricMachineGameplay.machineAt(level, pos))) {
            player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
            cir.setReturnValue(false);
        }
    }
}
