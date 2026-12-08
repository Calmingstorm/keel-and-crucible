package com.gregtechceu.gtceu.common;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.port.persistence.ItemPipeRegistration;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;
import com.gregtechceu.gtceu.port.registrate.RubberWood;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.NewRegistryEvent;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public final class CommonProxy {

    private CommonProxy() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(CommonProxy::registerRegistries);
        REGISTRATE.registerEventListeners(modBus);
        GTRegistries.init();
        GTElements.init();
        MaterialIconSet.init();

        // Keep the accepted slices active until their original owners migrate.
        RubberWood.register(modBus);
        ItemPipeRegistration.register(modBus);
        TransferTankBlock.register(modBus);
        GTRecipeSnapshot.register(NeoForge.EVENT_BUS);
        modBus.addListener(CommonProxy::commonSetup);
    }

    private static void registerRegistries(NewRegistryEvent event) {
        GTRegistries.getRegistries().forEach(event::register);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        GTCEu.LOGGER.info("K&C 26.3 port bootstrap: {}", GTCEu.id("bootstrap"));
    }
}
