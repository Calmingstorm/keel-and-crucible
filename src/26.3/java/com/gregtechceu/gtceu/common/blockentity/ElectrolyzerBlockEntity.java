package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.common.block.ElectrolyzerBlock;
import com.gregtechceu.gtceu.common.data.GTMachines;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Placed machine identity. Recipe logic and storage handlers are intentionally not installed yet. */
public final class ElectrolyzerBlockEntity extends BlockEntity {

    public ElectrolyzerBlockEntity(BlockPos pos, BlockState state) {
        super(GTMachines.LV_ELECTROLYZER_ENTITY.get(), pos, state);
    }

    public MachineDefinition getDefinition() {
        return ((ElectrolyzerBlock) getBlockState().getBlock()).getDefinition();
    }
}
