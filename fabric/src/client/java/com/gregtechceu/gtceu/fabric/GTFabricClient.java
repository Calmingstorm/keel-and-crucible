package com.gregtechceu.gtceu.fabric;

import net.fabricmc.api.ClientModInitializer;

import java.util.concurrent.atomic.AtomicBoolean;

public final class GTFabricClient implements ClientModInitializer {

    private static final AtomicBoolean MODEL_RELOAD_SEEN = new AtomicBoolean();

    @Override
    public void onInitializeClient() {
        PotionFluidRendering.register();
        GTFabric.LOGGER.info("Keel & Crucible Fabric client bootstrap");
    }

    /** F05 marker. F07 owns the model loader and renderer integration. */
    public static void onModelsReloading() {
        if (MODEL_RELOAD_SEEN.compareAndSet(false, true)) {
            GTFabric.LOGGER.info("Keel & Crucible Fabric client model reload hook applied");
        }
    }
}
