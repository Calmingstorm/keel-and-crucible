package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.Hull;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.VentSide;
import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Bindings;
import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Runtime;
import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.common.block.SteamCompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.CompressorBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.ElectricCompressorBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class CompressorRuntimes {

    public static final Runtime<SteamCompressorBlockEntity> LOW_PRESSURE = new CompressorRuntime<>() {

        @Override
        public boolean supports(Hull hull, int tier, boolean pressure, VentSide vent) {
            return hull == Hull.STEAM && tier == 0 && !pressure && vent == VentSide.BACK;
        }

        @Override
        public Block block(BlockBehaviour.Properties props, RotationState rotation, Bindings<SteamCompressorBlockEntity> bindings) {
            if (rotation != RotationState.ALL) throw new IllegalStateException("LP compressor requires all-axis facing");
            return new SteamCompressorBlock(props, bindings);
        }

        @Override
        public SteamCompressorBlockEntity entity(Bindings<SteamCompressorBlockEntity> bindings, BlockPos pos, BlockState state) {
            return new SteamCompressorBlockEntity(bindings, pos, state);
        }

        @Override
        public void bindLookups(BlockEntityType<SteamCompressorBlockEntity> type) {
            super.bindLookups(type);
            FluidStorage.SIDED.registerForBlockEntity((machine, side) -> machine.steamStorage(), type);
        }
    };

    public static final Runtime<ElectricCompressorBlockEntity> LV = new CompressorRuntime<>() {

        @Override
        public boolean supports(Hull hull, int tier, boolean pressure, VentSide vent) {
            return hull == Hull.TIERED && tier == GTValues.LV && !pressure && vent == null;
        }

        @Override
        public Block block(BlockBehaviour.Properties props, RotationState rotation, Bindings<ElectricCompressorBlockEntity> bindings) {
            if (rotation != RotationState.NON_Y_AXIS) throw new IllegalStateException("LV compressor requires horizontal facing");
            return new CompressorBlock(props, bindings);
        }

        @Override
        public ElectricCompressorBlockEntity entity(Bindings<ElectricCompressorBlockEntity> bindings, BlockPos pos, BlockState state) {
            return new ElectricCompressorBlockEntity(bindings, pos, state);
        }

        @Override
        public void bindLookups(BlockEntityType<ElectricCompressorBlockEntity> type) {
            super.bindLookups(type);
            FabricEuStorage.SIDED.registerForBlockEntity(ElectricCompressorBlockEntity::energyStorage, type);
        }
    };

    private CompressorRuntimes() {}

    private abstract static class CompressorRuntime<E extends CompressorBlockEntity> implements Runtime<E> {

        @Override
        public BooleanProperty activeProperty() { return CompressorBlock.ACTIVE; }

        @Override
        public void bindLookups(BlockEntityType<E> type) {
            ItemStorage.SIDED.registerForBlockEntity(CompressorBlockEntity::itemStorage, type);
        }
    }
}
