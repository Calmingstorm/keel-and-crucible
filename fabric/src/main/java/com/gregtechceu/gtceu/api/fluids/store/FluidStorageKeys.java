package com.gregtechceu.gtceu.api.fluids.store;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.fluids.FluidState;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

public final class FluidStorageKeys {
    public static final FluidStorageKey LIQUID = new FluidStorageKey(id("liquid"), null, "liquid",
            FluidStorageKeys::liquidName,
            material -> material.getDustProperty() == null ? "gtceu.fluid.generic" : "gtceu.fluid.liquid_generic",
            FluidState.LIQUID, 0);
    public static final FluidStorageKey GAS = new FluidStorageKey(id("gas"), null, "gas",
            FluidStorageKeys::gasName,
            material -> material.getDustProperty() != null ? "gtceu.fluid.gas_vapor" :
                    material.getElement() != null ? "gtceu.fluid.gas_generic" : "gtceu.fluid.generic",
            FluidState.GAS, 0);
    public static final FluidStorageKey PLASMA = new FluidStorageKey(id("plasma"), null, "plasma",
            material -> material.getName() + "_plasma", material -> "gtceu.fluid.plasma", FluidState.PLASMA, -1);

    /** Deprecated compatibility key. Looks up the liquid when not explicitly declared. */
    @Deprecated
    public static final FluidStorageKey MOLTEN = new FluidStorageKey(id("molten"),
            TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", "molten")), "molten",
            material -> "molten_" + material.getName(), material -> "gtceu.fluid.molten", FluidState.LIQUID, -1);

    private FluidStorageKeys() {}

    static void init() {}

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("gtceu", path); }

    private static boolean isPrimary(Material material, FluidStorageKey key) {
        var property = material.getFluidProperty();
        return property == null || property.getPrimaryKey() == key;
    }

    private static String liquidName(Material material) {
        return isPrimary(material, LIQUID) ? material.getName() : "liquid_" + material.getName();
    }

    private static String gasName(Material material) {
        return isPrimary(material, GAS) ? material.getName() : material.getName() + "_gas";
    }
}
