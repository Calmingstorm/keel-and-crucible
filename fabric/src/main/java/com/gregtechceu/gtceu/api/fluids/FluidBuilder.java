package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;

/** The admitted native builder vocabulary: primary fluids with a block, custom still sprite and default bucket. */
public final class FluidBuilder {
    private boolean block;
    private boolean customStill;

    public FluidBuilder block() { block = true; return this; }
    public FluidBuilder customStill() { customStill = true; return this; }

    public FluidProperty build(FluidProperty.Phase phase) {
        if (!block || !customStill) throw new IllegalStateException("Missing block or custom still texture");
        return new FluidProperty(phase);
    }
}
