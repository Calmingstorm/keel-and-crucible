package com.gregtechceu.gtceu.api.fluids;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

/** Physical state, independent of a material's storage key. */
public enum FluidState {
    LIQUID("liquid", "liquid", 1000, 1000),
    GAS("gas", "gaseous", -100, 200),
    PLASMA("plasma", "plasmatic", -100000, 10);

    private final String translationKey;
    private final TagKey<Fluid> tagKey;
    private final int density;
    private final int viscosity;

    FluidState(String name, String tag, int density, int viscosity) {
        translationKey = "gtceu.fluid.state_" + name;
        tagKey = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", tag));
        this.density = density;
        this.viscosity = viscosity;
    }

    public String getTranslationKey() { return translationKey; }
    public TagKey<Fluid> getTagKey() { return tagKey; }
    public int getDefaultDensity() { return density; }
    public int getDefaultViscosity() { return viscosity; }
}
