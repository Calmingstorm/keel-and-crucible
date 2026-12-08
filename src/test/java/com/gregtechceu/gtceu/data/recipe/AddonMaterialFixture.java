package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Keel & Crucible test fixture: a material owned by another namespace, registered the way a GregTech addon registers
 * one. GregTech then generates its items under that namespace. Test source set only; never in a release jar.
 */
@EventBusSubscriber(modid = GTCEu.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class AddonMaterialFixture {

    public static final String NAMESPACE = "kc_gametest";
    public static final MaterialRegistryEntry ADDON_METAL;
    // Shares GregTech's Red Alloy's name in another namespace.
    public static final MaterialRegistryEntry RED_ALLOY_TWIN;

    static {
        // Created when this subscriber class loads during mod construction, before the material registry fills.
        // The namespace isn't a loaded mod, so its registrate listens on GregTech's own mod event bus (FML has no
        // active container while it injects subscribers, so GTRegistrate can't fall back to one by itself).
        var registrate = GTRegistrate.create(NAMESPACE, false);
        registrate.registerEventListeners(ModList.get().getModContainerById(GTCEu.MOD_ID).orElseThrow().getEventBus());
        ADDON_METAL = registrate.material("addon_metal", builder -> builder.ingot().color(0x8a5c2e));
        RED_ALLOY_TWIN = registrate.material("red_alloy", builder -> builder.ingot().color(0x5a1e1e));
    }

    private AddonMaterialFixture() {}

    @SubscribeEvent
    public static void commonSetup(FMLCommonSetupEvent event) {
        // A subscriber class needs one listener; the material above is created when the class loads.
    }
}
