package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;

import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

final class LaserPipeRendering {

    private static final ResourceLocation PIPE = ResourceLocation.fromNamespaceAndPath("gtceu", "normal_laser_pipe");
    private static final ResourceLocation ACTIVE_CAP = PIPE.withPrefix("block/pipe/").withSuffix("/cap_active");
    private static final ResourceLocation ACTIVE_ARM = PIPE.withPrefix("block/pipe/").withSuffix("/arm_active");
    private static final int OVERLAY_TINT = 2;

    private LaserPipeRendering() {}

    static void register() {
        var pipe = BuiltInRegistries.BLOCK.getOptional(PIPE).orElseThrow();
        BlockRenderLayerMap.INSTANCE.putBlock(pipe, RenderType.cutoutMipped());
        ColorProviderRegistry.BLOCK.register((state, level, pos, layer) -> {
            if (level != null && pos != null && level.getBlockEntity(pos) instanceof LaserPipeBlockEntity laserPipe) {
                return laserPipe.getPaintingColor();
            }
            return -1;
        }, pipe);

        ModelLoadingPlugin.register(context -> context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE,
                (model, bake) -> {
                    var id = bake.resourceId();
                    if (model == null || (!ACTIVE_CAP.equals(id) && !ACTIVE_ARM.equals(id))) {
                        return model;
                    }

                    var renderer = RendererAccess.INSTANCE.getRenderer();
                    if (renderer == null) {
                        // The JSON still displays the active texture without a Fabric renderer.
                        return model;
                    }
                    var overlay = renderer.materialFinder().emissive(true).ambientOcclusion(TriState.FALSE)
                            .disableDiffuse(true).find();
                    return new EmissiveOverlayModel(model, overlay);
                }));
    }

    private static final class EmissiveOverlayModel extends ForwardingBakedModel implements FabricBakedModel {

        private final RenderMaterial overlay;

        private EmissiveOverlayModel(BakedModel wrapped, RenderMaterial overlay) {
            super(wrapped);
            this.overlay = overlay;
        }

        @Override
        public boolean isVanillaAdapter() {
            return false;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            context.pushTransform(quad -> {
                if (quad.colorIndex() == OVERLAY_TINT) {
                    quad.material(overlay);
                }
                return true;
            });
            try {
                super.emitBlockQuads(level, state, pos, random, context);
            } finally {
                context.popTransform();
            }
        }
    }
}
