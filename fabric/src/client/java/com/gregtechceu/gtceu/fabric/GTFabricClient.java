package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.fabric.client.model.GTModelLoading;

import net.fabricmc.api.ClientModInitializer;

import java.util.concurrent.atomic.AtomicBoolean;

public final class GTFabricClient implements ClientModInitializer {

    private static final AtomicBoolean MODEL_RELOAD_SEEN = new AtomicBoolean();

    @Override
    public void onInitializeClient() {
        GTModelLoading.register();
        GTFabric.LOGGER.info("Keel & Crucible Fabric client bootstrap");
    }

    /** F05 injection marker; GTModelLoading owns the per-reload model and atlas lifecycle. */
    public static void onModelsReloading() {
        if (MODEL_RELOAD_SEEN.compareAndSet(false, true)) {
            GTFabric.LOGGER.info("Keel & Crucible Fabric client model reload hook applied");
        }
    }
}
