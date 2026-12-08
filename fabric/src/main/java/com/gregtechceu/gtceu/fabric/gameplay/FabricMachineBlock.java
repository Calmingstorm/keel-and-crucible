package com.gregtechceu.gtceu.fabric.gameplay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

public abstract class FabricMachineBlock extends Block implements EntityBlock {

    protected FabricMachineBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer player &&
                level.getBlockEntity(pos) instanceof FabricMachineBlockEntity machine) {
            machine.setOwnerUUID(player.getUUID());
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof FabricMachineBlockEntity machine)) return ItemInteractionResult.FAIL;
        if (player instanceof ServerPlayer && machine.getOwnerUUID() == null) machine.setOwnerUUID(player.getUUID());
        // Claim only on actual block interaction, not pre-use, skipped secondary-use or a veto.
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
}
