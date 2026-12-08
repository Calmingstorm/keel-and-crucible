package com.gregtechceu.gtceu.fabric.capability;

import com.gregtechceu.gtceu.api.capability.ILaserContainer;

import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** Sided GT laser packets, not a generic energy/storage lookup. */
public final class FabricLaserLookup {

    public static final BlockApiLookup<ILaserContainer, Direction> BLOCK = BlockApiLookup.get(
            ResourceLocation.fromNamespaceAndPath("gtceu", "laser_container"), ILaserContainer.class, Direction.class);

    private FabricLaserLookup() {}
}
