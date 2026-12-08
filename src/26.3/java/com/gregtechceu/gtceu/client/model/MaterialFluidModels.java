package com.gregtechceu.gtceu.client.model;

import com.gregtechceu.gtceu.GTCEu;

import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.neoforged.neoforge.client.fluid.FluidTintSources;

public final class MaterialFluidModels {

    private MaterialFluidModels() {}

    public static FluidModel.Unbaked gas(int materialRgb) {
        var gas = new Material(GTCEu.id("block/material_sets/dull/gas"));
        // NeoForge's dynamic bucket samples the baked fluid model's tint source.
        return new FluidModel.Unbaked(gas, gas, null, FluidTintSources.constant(0xFF000000 | materialRgb));
    }
}
