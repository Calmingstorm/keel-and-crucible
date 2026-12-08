package com.gregtechceu.gtceu.common.data.materials;

import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTElements;

import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet.METALLIC;
import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** The dependency-closed elemental declarations active on 26.3. */
public final class ElementMaterials {

    public static MaterialRegistryEntry Sodium;

    private ElementMaterials() {}

    public static void register() {
        Sodium = REGISTRATE.material("sodium", builder -> builder
                .dust()
                .color(0x7c80ff).secondaryColor(0x2b30a3).iconSet(METALLIC)
                .element(GTElements.Na));
    }
}
