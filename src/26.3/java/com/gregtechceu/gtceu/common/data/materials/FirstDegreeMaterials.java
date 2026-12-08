package com.gregtechceu.gtceu.common.data.materials;

import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlag;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;

import java.util.List;

import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.*;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet.LIGNITE;
import static com.gregtechceu.gtceu.common.data.materials.ElementMaterials.*;
import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** Complete first-degree solid declarations admitted on 26.3. */
public final class FirstDegreeMaterials {

    public static final List<MaterialFlag> STD_METAL = List.of(GENERATE_PLATE);
    public static MaterialRegistryEntry Coke;
    public static MaterialRegistryEntry IndiumGalliumPhosphide;

    private FirstDegreeMaterials() {}

    public static void register() {
        Coke = REGISTRATE.material("coke", builder -> builder
                .gem(2, 3200) // 2x burn time of coal
                .color(0x575e5b).secondaryColor(0x1f1f29).iconSet(LIGNITE)
                .flags(FLAMMABLE, NO_SMELTING, NO_SMASHING, MORTAR_GRINDABLE)
                .components(Carbon, 1));

        IndiumGalliumPhosphide = REGISTRATE.material("indium_gallium_phosphide", builder -> builder
                .ingot(1)
                .liquid(new FluidBuilder().temperature(350))
                .color(0xa77bd7).secondaryColor(0x4e546b)
                .appendFlags(STD_METAL, DECOMPOSITION_BY_CENTRIFUGING)
                .components(Indium, 1, Gallium, 1, Phosphorus, 1));
    }
}
