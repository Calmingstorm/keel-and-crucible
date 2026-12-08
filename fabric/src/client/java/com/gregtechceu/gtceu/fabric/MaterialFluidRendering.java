package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.data.GTMaterialFluids;

import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

final class MaterialFluidRendering {
    private MaterialFluidRendering() {}

    static void register() {
        for (var source : GTMaterialFluids.sources()) {
            var tint = source.getTintColor();
            FluidRenderHandlerRegistry.INSTANCE.register(source, source.getFlowing(),
                    new FluidRenderHandler() {
                        private final TextureAtlasSprite[] sprites = new TextureAtlasSprite[2];

                        @Override
                        public void reloadTextures(TextureAtlas atlas) {
                            var missing = MissingTextureAtlasSprite.getLocation();
                            sprites[0] = atlas.getSprite(source.getStillTexture(id -> !atlas.getSprite(id).contents().name().equals(missing)));
                            sprites[1] = atlas.getSprite(source.getFlowingTexture(id -> !atlas.getSprite(id).contents().name().equals(missing)));
                        }

                        @Override
                        public TextureAtlasSprite[] getFluidSprites(@Nullable BlockAndTintGetter level,
                                                                     @Nullable BlockPos pos, FluidState state) {
                            return sprites;
                        }

                        @Override
                        public int getFluidColor(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, FluidState state) {
                            return tint;
                        }
                    });
            BlockRenderLayerMap.INSTANCE.putFluids(RenderType.translucent(), source, source.getFlowing());
            ColorProviderRegistry.ITEM.register((stack, layer) -> layer == 1 ? source.getTintColor() : -1,
                    source.getBucket());
        }
    }
}
