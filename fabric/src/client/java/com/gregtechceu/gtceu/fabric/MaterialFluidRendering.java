package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.data.GTMaterialFluids;

import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.RenderType;

final class MaterialFluidRendering {
    private MaterialFluidRendering() {}

    static void register() {
        for (var source : GTMaterialFluids.sources()) {
            var texture = source.getStillTexture();
            FluidRenderHandlerRegistry.INSTANCE.register(source, source.getFlowing(),
                    new SimpleFluidRenderHandler(texture, texture, source.getTintColor()));
            BlockRenderLayerMap.INSTANCE.putFluids(RenderType.translucent(), source, source.getFlowing());
            ColorProviderRegistry.ITEM.register((stack, layer) -> layer == 1 ? source.getTintColor() : -1,
                    source.getBucket());
        }
    }
}
