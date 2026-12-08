package com.gregtechceu.gtceu.fabric.energy;

import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.Direction;

/** Native, sided EU packet boundary. The result is a number of whole amps, not EU or FE. */
public interface FabricEuStorage {

    BlockApiLookup<FabricEuStorage, Direction> SIDED = BlockApiLookup.get(
            FabricRegistryBootstrap.id("eu_storage"), FabricEuStorage.class, Direction.class);

    long insert(long voltage, long amperage, TransactionContext tx);

    default long extract(long voltage, long amperage, TransactionContext tx) {
        return 0;
    }

    default long getStoredEu() {
        return 0;
    }

    default long getCapacityEu() {
        return 0;
    }
}
