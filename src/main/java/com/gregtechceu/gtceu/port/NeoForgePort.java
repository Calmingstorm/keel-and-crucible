package com.gregtechceu.gtceu.port;

import com.gregtechceu.gtceu.port.persistence.ItemPipeRegistration;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;
import com.gregtechceu.gtceu.port.registrate.RubberWood;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlock;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** Loader entry point for the explicit 26.3 integration slice, not the full GT bootstrap. */
@Mod(NeoForgePort.MOD_ID)
public final class NeoForgePort {

    public static final String MOD_ID = "gtceu";
    private static final Logger LOGGER = LogUtils.getLogger();

    public NeoForgePort(IEventBus modBus) {
        RubberWood.register(modBus);
        ItemPipeRegistration.register(modBus);
        TransferTankBlock.register(modBus);
        GTRecipeSnapshot.register(NeoForge.EVENT_BUS);
        modBus.addListener(NeoForgePort::setup);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private static void setup(FMLCommonSetupEvent event) {
        LOGGER.info("K&C 26.3 port bootstrap: {}", id("bootstrap"));
    }
}
