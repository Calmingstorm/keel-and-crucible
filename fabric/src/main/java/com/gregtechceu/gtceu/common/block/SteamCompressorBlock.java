package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Bindings;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

public final class SteamCompressorBlock extends CompressorBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public SteamCompressorBlock(Properties properties, Bindings<SteamCompressorBlockEntity> bindings) {
        super(properties, bindings);
    }

    @Override
    protected DirectionProperty facingProperty() { return FACING; }
}
