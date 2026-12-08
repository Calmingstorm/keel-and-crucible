package com.gregtechceu.gtceu.common.pipelike.laser;

import com.gregtechceu.gtceu.api.pipenet.PipeTraversalNode;

/** Live laser-pipe hooks needed by routing, independent of the pipe's cover, sync and render implementation. */
public interface LaserPipeAccess extends PipeTraversalNode {

    void setActive(boolean active, int duration);
}
