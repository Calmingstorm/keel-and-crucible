package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

@Mixin(Block.class)
public abstract class BlockDropMixin {

    // Unlike the native getDrops RETURN hook, relocation has side effects only on the actual drop path.
    // This overload runs on the server, after loot generation and before popResource/spawnAfterBreak.
    @ModifyExpressionValue(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
                           at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"),
                           require = 1, expect = 1, allow = 1)
    private static List<ItemStack> gtceu$relocateMinedDrops(List<ItemStack> drops, BlockState state, Level level,
                                                           BlockPos pos, BlockEntity blockEntity, Entity breaker,
                                                           ItemStack tool) {
        if (drops.isEmpty() || !(breaker instanceof Player player) || player.hasInfiniteMaterials() ||
                !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) || tool.isEmpty() ||
                !tool.has(GTDataComponents.RELOCATE_MINED_BLOCKS.get())) {
            return drops;
        }

        // The bound component is the opt-in. Fabric has no NeoForge pre/post pickup callbacks here:
        // insert directly without making synthetic item entities or invoking normal contact pickup.
        List<ItemStack> remaining = new ArrayList<>(drops.size());
        for (ItemStack drop : drops) {
            ItemStack remainder = drop.copy();
            // addItem mutates its argument. Its boolean can mean that only part of the stack fit.
            player.addItem(remainder);
            if (!remainder.isEmpty()) {
                remaining.add(remainder);
            }
        }
        return remaining;
    }
}
