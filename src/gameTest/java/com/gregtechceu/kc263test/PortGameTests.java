package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.core.mixins.BlockStateAccessor;
import com.gregtechceu.gtceu.port.NeoForgePort;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(PortGameTests.MOD_ID)
public final class PortGameTests {

    public static final String MOD_ID = "kc263test";

    public PortGameTests(IEventBus bus) {
        RegistrateGameTests.register(bus);
        RecipeReloadGameTests.register(bus);
        PersistenceGameTests.register(bus);
        TransferGameTests.register(bus);
        bus.addListener(PortGameTests::register);
    }

    private static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "bootstrap"), PortGameTests::bootstrap));
    }

    private static void bootstrap(GameTestHelper test) {
        test.assertTrue(NeoForgePort.id("bootstrap").toString().equals("gtceu:bootstrap"),
                "K&C must keep the gtceu registry namespace");
        var state = Blocks.STONE.defaultBlockState();
        test.assertTrue(((BlockStateAccessor) state).gtceu$getDefaultMapColor() == MapColor.STONE,
                "the required K&C accessor did not read the named mapColor field");
        var entity = new ItemEntity(test.getLevel(), 0, 0, 0, new ItemStack(Items.STICK));
        entity.setPickUpDelay(37);
        test.assertTrue(entity.pickupDelay == 37, "the named K&C access transformer was not applied at runtime");
        test.succeed();
    }
}
