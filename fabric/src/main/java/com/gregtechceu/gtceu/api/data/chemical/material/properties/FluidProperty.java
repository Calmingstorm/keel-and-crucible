package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import com.gregtechceu.gtceu.api.fluids.GTFluid;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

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
    private GTFluid source;

    public FluidProperty(Phase phase) { this.phase = phase; }
    public Phase getPrimaryPhase() { return phase; }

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
