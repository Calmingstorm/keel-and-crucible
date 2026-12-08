package com.gregtechceu.gtceu.client.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.port.recipe.GTRecipeViewerSnapshot;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

@EventBusSubscriber(modid = GTCEu.MOD_ID, value = Dist.CLIENT)
public final class ClientGTRecipeViewer {

    private static volatile GTRecipeViewerSnapshot current = GTRecipeViewerSnapshot.EMPTY;

    private ClientGTRecipeViewer() {}

    /** The latest full replacement for this client; consumers should reacquire after recipe sync. */
    public static GTRecipeViewerSnapshot current() {
        return current;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void receive(RecipesReceivedEvent event) {
        current = GTRecipeViewerSnapshot.from(event.getRecipeTypes(), event.getRecipeMap());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        current = GTRecipeViewerSnapshot.EMPTY;
    }
}
