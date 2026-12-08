package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;

import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

/** Native GT source and flowing forms, backed by NeoForge's fluid family. */
public abstract class GTFluid extends BaseFlowingFluid {

    private final FluidStorageKey storageKey;
    private final com.gregtechceu.gtceu.api.fluids.FluidState state;
    private final int burnTime;

    private GTFluid(Properties properties, FluidStorageKey storageKey,
                    com.gregtechceu.gtceu.api.fluids.FluidState state, int burnTime) {
        super(properties);
        this.storageKey = storageKey;
        this.state = state;
        this.burnTime = burnTime;
    }

    public FluidStorageKey getStorageKey() {
        return storageKey;
    }

    public com.gregtechceu.gtceu.api.fluids.FluidState getState() {
        return state;
    }

    public int getBurnTime() {
        return burnTime;
    }

    public static final class Source extends GTFluid {

        public Source(Properties properties, FluidStorageKey storageKey,
                      com.gregtechceu.gtceu.api.fluids.FluidState state, int burnTime) {
            super(properties, storageKey, state, burnTime);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    public static final class Flowing extends GTFluid {

        public Flowing(Properties properties, FluidStorageKey storageKey,
                       com.gregtechceu.gtceu.api.fluids.FluidState state, int burnTime) {
            super(properties, storageKey, state, burnTime);
            registerDefaultState(getStateDefinition().any().setValue(LEVEL, 7));
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }
}
