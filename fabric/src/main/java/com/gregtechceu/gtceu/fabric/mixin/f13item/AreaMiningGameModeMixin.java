package com.gregtechceu.gtceu.fabric.mixin.f13item;

import com.gregtechceu.gtceu.fabric.item.AreaMining;
import com.gregtechceu.gtceu.fabric.item.AreaMiningTool;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.item.ItemStack;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerPlayerGameMode.class)
abstract class AreaMiningGameModeMixin {

    @Shadow @Final protected ServerPlayer player;
    @Shadow public abstract boolean destroyBlock(BlockPos pos);

    @Unique private boolean gtceu$areaMining;

    @WrapMethod(method = "destroyBlock")
    private boolean gtceu$mineArea(BlockPos pos, Operation<Boolean> original) {
        ItemStack tool = player.getMainHandItem();
        if (gtceu$areaMining || player.isShiftKeyDown() || !(tool.getItem() instanceof AreaMiningTool miningTool)) {
            return original.call(pos);
        }
        var area = miningTool.miningArea(tool);
        if (area.equals(AreaMiningTool.MiningArea.ZERO)) return original.call(pos);

        var level = player.serverLevel();
        var center = level.getBlockState(pos);
        float hardness = center.getDestroySpeed(level, pos);
        if (hardness <= 0 || !tool.isCorrectToolForDrops(center)) return original.call(pos);
        var face = AreaMining.hitFace(player, pos);
        if (face == null) return original.call(pos);

        gtceu$areaMining = true;
        try {
            // Do not expand a rejected or ineffective primary break. In particular, ownership and Fabric's
            // BEFORE veto run inside the wrapped method, before we attempt any secondary block.
            boolean result = original.call(pos);
            if (result && level.getBlockState(pos) != center) {
                AreaMining.mineNeighbors(player, tool, pos, face, area, hardness, this::destroyBlock);
            }
            return result;
        } finally {
            gtceu$areaMining = false;
        }
    }
}
