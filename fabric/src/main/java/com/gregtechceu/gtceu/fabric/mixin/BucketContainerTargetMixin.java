package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.common.item.GTBucketItem;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BucketItem.class)
public abstract class BucketContainerTargetMixin {

    // The third BlockPos is the resolved placement position (after vanilla's permission
    // checks). Update it, not just emptyContents' argument, so criteria and extra content
    // use the same target. Empty and non-GT buckets retain their unmodified paths.
    @ModifyVariable(method = "use", at = @At("STORE"), ordinal = 2, require = 1, expect = 1, allow = 1)
    private BlockPos gtceu$targetAcceptingContainer(BlockPos vanillaTarget, Level level, Player player,
                                                     InteractionHand hand, @Local BlockHitResult hit) {
        BlockPos clicked = hit.getBlockPos();
        return (Object) this instanceof GTBucketItem bucket
                && bucket.canEmptyInto(player, level, clicked, level.getBlockState(clicked)) ? clicked : vanillaTarget;
    }
}
