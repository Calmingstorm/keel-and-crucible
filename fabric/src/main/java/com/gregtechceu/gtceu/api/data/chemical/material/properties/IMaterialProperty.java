package com.gregtechceu.gtceu.api.data.chemical.material.properties;

/** A material property may install its required properties before the graph is sealed. */
public interface IMaterialProperty {
    default void verifyProperty(MaterialProperties properties) {}
}
