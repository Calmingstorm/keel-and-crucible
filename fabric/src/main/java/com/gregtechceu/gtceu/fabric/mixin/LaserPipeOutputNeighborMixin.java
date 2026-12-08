package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.gameplay.FabricPipeGameplay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
public abstract class LaserPipeOutputNeighborMixin {

    @WrapOperation(method = "updateNeighbourForOutputSignal",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", ordinal = 0),
                   require = 1, expect = 1, allow = 1)
    private BlockState gtceu$notifyHorizontalPipe(Level level, BlockPos pos, Operation<BlockState> original,
                                                   BlockPos source, Block changedBlock) {
        BlockState state = original.call(level, pos);
        if (level instanceof ServerLevel server) FabricPipeGameplay.onOutputNeighborChange(server, state, pos, source);
        return state;
    }

    @Inject(method = "updateNeighbourForOutputSignal", at = @At("TAIL"), require = 1, expect = 1, allow = 1)
    private void gtceu$notifyVerticalPipes(BlockPos source, Block changedBlock, CallbackInfo ci) {
        // NeoForge notified adjacent extension consumers on all six sides. Preserve the vanilla
        // horizontal comparator pass instead of replacing it or adding fake vertical comparator updates.
        if ((Object) this instanceof ServerLevel level) {
            gtceu$notifyVertical(level, source.above(), source);
            gtceu$notifyVertical(level, source.below(), source);
        }
    }

    @Unique
    private static void gtceu$notifyVertical(ServerLevel level, BlockPos pos, BlockPos source) {
        if (level.hasChunkAt(pos)) FabricPipeGameplay.onOutputNeighborChange(level, level.getBlockState(pos), pos, source);
    }
}
