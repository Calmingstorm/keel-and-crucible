package com.gregtechceu.gtceu.fabric.render;

import net.fabricmc.fabric.api.blockview.v2.RenderDataBlockEntity;

/** Implement on a block entity with a safely published, immutable snapshot (for example, a volatile field). */
public interface RenderSnapshotBlockEntity extends RenderDataBlockEntity {

    BlockRenderSnapshot renderSnapshot();

    @Override
    default Object getRenderData() {
        return renderSnapshot();
    }
}
