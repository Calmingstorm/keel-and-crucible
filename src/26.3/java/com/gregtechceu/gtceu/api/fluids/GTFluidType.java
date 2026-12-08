package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

public final class GTFluidType extends FluidType {

    private final Material material;

    public GTFluidType(Properties properties, Material material) {
        super(properties.descriptionId("gtceu.fluid.gas_generic"));
        this.material = material;
    }

    @Override
    public String getDescriptionId() {
        return material.getUnlocalizedName();
    }

    @Override
    public Component getDescription() {
        return Component.translatable(super.getDescriptionId(), material.getLocalizedName());
    }

    @Override
    public Component getDescription(FluidStack stack) {
        return getDescription();
    }
}
