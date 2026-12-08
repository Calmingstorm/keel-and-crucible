package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.fabric.client.model.GTModelLoading;
import com.gregtechceu.gtceu.fabric.client.model.StorageMaterialModels;
import com.gregtechceu.gtceu.fabric.client.render.ber.GTBlockEntityRenderers;
import com.gregtechceu.gtceu.fabric.client.render.bloom.GTBloom;
import com.gregtechceu.gtceu.fabric.client.render.item.GTItemModels;
import com.gregtechceu.gtceu.fabric.registry.FabricElectricCompressor;
import com.gregtechceu.gtceu.fabric.registry.FabricSteamCompressor;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.RenderType;

import java.util.concurrent.atomic.AtomicBoolean;

public final class GTFabricClient implements ClientModInitializer {

    private static final AtomicBoolean MODEL_RELOAD_SEEN = new AtomicBoolean();

    @Override
    public void onInitializeClient() {
        GTModelLoading.register();
        StorageMaterialModels.register();
        for (var entry : GTMaterialItems.entries()) {
            var item = entry.get();
            ColorProviderRegistry.ITEM.register((stack, layer) -> item.material.getLayerARGB(layer), item);
            GTModelLoading.addGeneratedMaterialItem(entry.key().location(), item.material.getMaterialIconSet(),
                    item.tagPrefix.materialIconType());
        }
        PotionFluidRendering.register();
        MaterialFluidRendering.register();
        LaserPipeRendering.register();
        GTBlockEntityRenderers.install();
        GTBloom.install();
        GTItemModels.register();
        // The native steam vent is a cutout decal on the back face.
        BlockRenderLayerMap.INSTANCE.putBlock(FabricSteamCompressor.BLOCK.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(FabricElectricCompressor.BLOCK.get(), RenderType.cutout());
        GTFabric.LOGGER.info("Keel & Crucible Fabric client bootstrap");
    }

    /** F05 injection marker; GTModelLoading owns the per-reload model and atlas lifecycle. */
    public static void onModelsReloading() {
        if (MODEL_RELOAD_SEEN.compareAndSet(false, true)) {
            GTFabric.LOGGER.info("Keel & Crucible Fabric client model reload hook applied");
        }
    }
}
