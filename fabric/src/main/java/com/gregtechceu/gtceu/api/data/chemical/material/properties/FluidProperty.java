package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttribute;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

import java.util.Collection;
import java.util.List;

/** Primary-fluid subset of the native property; actual fluids are bound after the material registry. */
public final class FluidProperty {
    public enum Phase {
        LIQUID("liquid", 1000), GAS("gaseous", -100);

        private final TagKey<Fluid> tag;
        private final int density;

        Phase(String tag, int density) {
            this.tag = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", tag));
            this.density = density;
        }

        public TagKey<Fluid> tag() { return tag; }
        public int density() { return density; }
    }

    private final Phase phase;
    private final boolean block;
    private final boolean customStill;
    private final int temperature;
    private final int burnTime;
    private final List<FluidAttribute> attributes;
    private GTFluid source;

    public FluidProperty(Phase phase, boolean block, boolean customStill, int temperature, int burnTime,
                         Collection<FluidAttribute> attributes) {
        this.phase = phase;
        this.block = block;
        this.customStill = customStill;
        this.temperature = temperature;
        this.burnTime = burnTime;
        this.attributes = List.copyOf(attributes);
    }
    public Phase getPrimaryPhase() { return phase; }
    public boolean hasBlock() { return block; }
    public boolean hasCustomStill() { return customStill; }
    public int getTemperature() { return temperature; }
    public int getBurnTime() { return burnTime; }
    public List<FluidAttribute> getAttributes() { return attributes; }

    public GTFluid get() {
        if (source == null) throw new IllegalStateException("Material fluid is not registered yet");
        return source;
    }

    public void bind(GTFluid fluid) {
        if (source != null || !fluid.defaultFluidState().isSource() || fluid.getPhase() != phase) {
            throw new IllegalStateException("Invalid GT material fluid binding");
        }
        source = fluid;
    }
}
