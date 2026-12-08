package com.gregtechceu.gtceu.api.data.chemical.material.properties;

/** The harvest and burn values of a dust material. */
public record DustProperty(int harvestLevel, int burnTime) implements IMaterialProperty {
    public DustProperty() {
        this(2, 0);
    }
}
