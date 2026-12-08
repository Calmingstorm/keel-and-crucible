package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttribute;

import java.util.LinkedHashSet;
import java.util.Set;

/** Builder for the admitted native primary liquid and gas declarations. */
public final class FluidBuilder {
    private boolean block;
    private boolean customStill;
    private int temperature = 293;
    private int burnTime;
    private final Set<FluidAttribute> attributes = new LinkedHashSet<>();

    public FluidBuilder block() { block = true; return this; }
    public FluidBuilder customStill() { customStill = true; return this; }
    public FluidBuilder temperature(int kelvin) {
        if (kelvin <= 0) throw new IllegalArgumentException("temperature must be > 0");
        temperature = kelvin;
        return this;
    }
    public FluidBuilder burnTime(int ticks) { burnTime = ticks; return this; }
    public FluidBuilder attribute(FluidAttribute attribute) { attributes.add(attribute); return this; }

    public FluidProperty build(FluidProperty.Phase phase) {
        return new FluidProperty(phase, block, customStill, temperature, burnTime, attributes);
    }
}
