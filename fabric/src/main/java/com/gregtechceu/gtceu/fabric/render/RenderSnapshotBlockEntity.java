package com.gregtechceu.gtceu.fabric.render;

import net.fabricmc.fabric.api.blockview.v2.RenderDataBlockEntity;

/** Implement on a block entity with a safely published, immutable snapshot (for example, a volatile field). */
public interface RenderSnapshotBlockEntity extends RenderDataBlockEntity {

    /**
     * Implement on the concrete block entity. Fabric's legacy render-attachment compatibility mixin adds a concrete
     * Object-returning method to BlockEntity, which would silently shadow an interface default at runtime.
     */
    @Override
    BlockRenderSnapshot getRenderData();
}
