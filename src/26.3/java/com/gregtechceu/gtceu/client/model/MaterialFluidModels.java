package com.gregtechceu.gtceu.client.model;

import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.fluid.FluidTintSources;

public final class MaterialFluidModels {

    private MaterialFluidModels() {}

    public static FluidModel.Unbaked create(Identifier texture, int tint) {
        var sprite = new Material(texture);
        // NeoForge's dynamic bucket samples the baked fluid model's tint source.
        return new FluidModel.Unbaked(sprite, sprite, null, FluidTintSources.constant(tint));
    }
}
