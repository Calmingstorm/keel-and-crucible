package com.gregtechceu.gtceu.fabric.gametest;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Wires the projected canonical exporter into the isolated Fabric GameTest mod. */
public final class RecipeSnapshotLifecycle {

    private RecipeSnapshotLifecycle() {}

    /**
     * Call once from test-mod initialization with {@code RecipeSnapshot::onServerStarted}.
     * SERVER_STARTED runs after world and recipe initialization, but before GameTestServer's
     * first tick starts the batches. A BeforeBatch hook would not provide this ordering.
     */
    public static void register(ServerLifecycleEvents.ServerStarted exporter) {
        ServerLifecycleEvents.SERVER_STARTED.register(exporter);
    }
}
