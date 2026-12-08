package com.gregtechceu.gtceu.common.pipelike.laser;

import com.gregtechceu.gtceu.api.pipenet.PipeTraversalNode;

import org.jetbrains.annotations.Nullable;

/** Live laser-pipe hooks needed by routing, independent of the pipe's cover, sync and render implementation. */
public interface LaserPipeAccess extends PipeTraversalNode {

    void setActive(boolean active, int duration);

    /** An already handed-out handler must use the pipe's current graph after merges or splits. */
    default @Nullable LaserPipeNet resolveNet(@Nullable LaserPipeNet previous) {
        return previous;
    }
}
