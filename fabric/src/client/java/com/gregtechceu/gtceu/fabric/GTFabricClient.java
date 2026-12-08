package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.fabric.client.model.GTModelLoading;
import com.gregtechceu.gtceu.fabric.client.render.ber.GTBlockEntityRenderers;
import com.gregtechceu.gtceu.fabric.client.render.bloom.GTBloom;
import com.gregtechceu.gtceu.fabric.client.render.item.GTItemModels;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

import java.util.concurrent.atomic.AtomicBoolean;

public final class GTFabricClient implements ClientModInitializer {

    private static final AtomicBoolean MODEL_RELOAD_SEEN = new AtomicBoolean();

    @Override
    public void onInitializeClient() {
        GTModelLoading.register();
        for (var entry : GTMaterialItems.entries()) {
            var item = entry.get();
            ColorProviderRegistry.ITEM.register((stack, layer) -> item.material.getLayerARGB(layer), item);
        }
        PotionFluidRendering.register();
        MaterialFluidRendering.register();
        LaserPipeRendering.register();
        GTBlockEntityRenderers.install();
        GTBloom.install();
        GTItemModels.register();
        GTFabric.LOGGER.info("Keel & Crucible Fabric client bootstrap");
    }

    /** F05 injection marker; GTModelLoading owns the per-reload model and atlas lifecycle. */
    public static void onModelsReloading() {
        if (MODEL_RELOAD_SEEN.compareAndSet(false, true)) {
            GTFabric.LOGGER.info("Keel & Crucible Fabric client model reload hook applied");
        }
    }
}
