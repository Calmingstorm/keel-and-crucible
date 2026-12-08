package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Bindings;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;
import com.gregtechceu.gtceu.fabric.menu.FabricBlockMenuFactory;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class SteamCompressorBlock extends CompressorBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public SteamCompressorBlock(Properties properties, Bindings<SteamCompressorBlockEntity> bindings) {
        super(properties, bindings);
    }

    @Override
    protected DirectionProperty facingProperty() { return FACING; }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player.isSpectator()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof SteamCompressorBlockEntity compressor
                && FabricBlockMenuFactory.INSTANCE.open(serverPlayer, compressor)) {
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
