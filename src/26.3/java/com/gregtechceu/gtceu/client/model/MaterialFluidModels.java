package com.gregtechceu.gtceu.client.model;

import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.fluid.FluidTintSources;

import com.tterrag.registrate.providers.generators.RegistrateBlockModelGenerator;

public final class MaterialFluidModels {

    private MaterialFluidModels() {}

    public static FluidModel.Unbaked create(Identifier texture, int tint) {
        var sprite = new Material(texture);
        // NeoForge's dynamic bucket samples the baked fluid model's tint source.
        return new FluidModel.Unbaked(sprite, sprite, null, FluidTintSources.constant(tint));
    }

    public static void block(Block block, RegistrateBlockModelGenerator provider, Identifier texture) {
        provider.generateWithTemplate(block, ModelTemplates.PARTICLE_ONLY, TextureMapping.particle(new Material(texture)));
    }
}
