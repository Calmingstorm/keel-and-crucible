package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.fluid.potion.PotionFluid;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRenderHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;

final class PotionFluidRendering {

    private PotionFluidRendering() {}

    static void register() {
        var source = PotionFluid.SOURCE.get();
        var flowing = PotionFluid.FLOWING.get();
        var texture = FabricRegistryBootstrap.id("block/fluids/fluid.potion");
        FluidRenderHandlerRegistry.INSTANCE.register(source, flowing, new SimpleFluidRenderHandler(texture, texture));
        FluidVariantRenderHandler tint = new FluidVariantRenderHandler() {
            @Override
            public int getColor(FluidVariant variant, BlockAndTintGetter world, BlockPos pos) {
                return PotionFluid.contents(variant).getColor() | 0xff000000;
            }
        };
        FluidVariantRendering.register(source, tint);
        FluidVariantRendering.register(flowing, tint);
    }
}
