package com.gregtechceu.gtceu.api.pipenet.longdistance;

import com.gregtechceu.gtceu.api.capability.recipe.IO;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface ILDEndpoint extends ILDNetworkPart {

    /**
     * @return the current type of this endpoint (input, output or none)
     */
    @NotNull
    IO getIoType();

    /**
     * @param ioType new active type
     */
    void setIoType(IO ioType);

    /**
     * @return true if this endpoint is considered a network input
     */
    default boolean isInput() {
        return getIoType() == IO.IN;
    }

    /**
     * @return true if this endpoint is considered a network output
     */
    default boolean isOutput() {
        return getIoType() == IO.OUT;
    }

    /**
     * @return the currently linked endpoint or null
     */
    @Nullable
    ILDEndpoint getLink();

    // isRemoved, getBlockPos and getLevel also exist on BlockEntity, which every endpoint is, and endpoints inherit
    // them from it. Forge 1.20.1's release jar renames BlockEntity's methods (isRemoved becomes m_58901_) but not this
    // interface's, so a call through this interface found no implementation and crashed the server when an endpoint
    // was placed. These defaults forward to the block entity's method; in development the inherited method takes
    // precedence. tools/check-reobf.py checks that each default forwards to the right method.
    default boolean isRemoved() {
        return ((BlockEntity) this).isRemoved();
    }

    /**
     * removes the linked endpoint if there is any
     */
    void invalidateLink();

    /**
     * @return the front facing, usually the input face
     */
    @NotNull
    Direction getFrontFacing();

    /**
     * @return the output facing
     */
    @NotNull
    Direction getOutputFacing();

    /**
     * @return the ld pipe type for this endpoint
     */
    @Override
    @NotNull
    LongDistancePipeType getPipeType();

    /**
     * @return pos in world
     */
    default BlockPos getBlockPos() {
        return ((BlockEntity) this).getBlockPos();
    }

    /**
     * @return the level the endpoint is in
     */
    default Level getLevel() {
        return ((BlockEntity) this).getLevel();
    }

    @Nullable
    static ILDEndpoint tryGet(LevelAccessor world, BlockPos pos) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be instanceof ILDEndpoint endpoint) {
            return endpoint;
        }
        return null;
    }
}
