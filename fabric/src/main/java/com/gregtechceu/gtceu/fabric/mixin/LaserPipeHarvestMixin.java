package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class LaserPipeHarvestMixin {

    @ModifyReturnValue(method = "hasCorrectToolForDrops", at = @At("RETURN"), require = 1, expect = 1, allow = 1)
    private boolean gtceu$allowWireCutterHarvest(boolean vanilla, BlockState state) {
        return vanilla || (state.getBlock() instanceof LaserPipeBlock &&
                ((Player) (Object) this).getMainHandItem().is(LaserPipeBlock.WIRE_CUTTERS));
    }
}
