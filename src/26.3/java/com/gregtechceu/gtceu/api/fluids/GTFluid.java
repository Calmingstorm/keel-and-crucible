package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;

import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

/** Native GT source and flowing forms, backed by NeoForge's fluid family. */
public abstract class GTFluid extends BaseFlowingFluid {

    private final FluidStorageKey storageKey;

    private GTFluid(Properties properties, FluidStorageKey storageKey) {
        super(properties);
        this.storageKey = storageKey;
    }

    public FluidStorageKey getStorageKey() {
        return storageKey;
    }

    public static final class Source extends GTFluid {

        public Source(Properties properties, FluidStorageKey storageKey) {
            super(properties, storageKey);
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

        public Flowing(Properties properties, FluidStorageKey storageKey) {
            super(properties, storageKey);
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
