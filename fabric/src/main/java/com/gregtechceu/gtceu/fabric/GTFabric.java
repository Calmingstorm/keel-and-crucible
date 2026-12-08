package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.gameplay.FabricGameplayLifecycle;
import com.gregtechceu.gtceu.fabric.menu.FabricBlockMenuFactory;
import com.gregtechceu.gtceu.fabric.network.GTFabricNetwork;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.api.ModInitializer;

import brachy.modularui.factory.GuiManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicInteger;

public final class GTFabric implements ModInitializer {

    public static final String MOD_ID = "gtceu";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final AtomicInteger RESOURCE_LOADS = new AtomicInteger();
    private static volatile boolean initialized;

    @Override
    public void onInitialize() {
        GuiManager.registerFactory(FabricBlockMenuFactory.INSTANCE);
        ConfigHolder.init();
        FabricRegistryBootstrap.initialize();
        FabricGameplayLifecycle.initialize();
        GTFabricNetwork.register();
        LOGGER.info("Keel & Crucible Fabric common bootstrap ({}, {})",
                GTBlockStateProperties.ACTIVE.getName(), GTBlockStateProperties.NATURAL.getName());
        initialized = true;
    }

    public static boolean isInitialized() {
        return initialized;
    }

    /** F05 marker, not a replacement for the NeoForge recipe/loot reload behavior. */
    public static void onServerResourcesLoading() {
        if (RESOURCE_LOADS.getAndIncrement() == 0) {
            LOGGER.info("Keel & Crucible Fabric server resource hook applied");
        }
    }

    public static int resourceLoads() {
        return RESOURCE_LOADS.get();
    }
}
