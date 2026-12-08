package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Test mod common entrypoint: GameTest methods themselves run too late to register entries. */
public final class RegistrationFixtures implements ModInitializer {

    static final String NAMESPACE = "gtceu_fabric_gametest";
    static final String PATH = "f06_registry_probe";
    static final FabricRegistrations REGISTRATIONS = new FabricRegistrations(NAMESPACE);
    static final FabricRegistrations.Entry<Block, Block> BLOCK = REGISTRATIONS.defer(
            BuiltInRegistries.BLOCK, PATH, () -> new Block(BlockBehaviour.Properties.of()));
    static final FabricRegistrations.Entry<Item, BlockItem> ITEM = REGISTRATIONS.defer(
            BuiltInRegistries.ITEM, PATH, () -> new BlockItem(BLOCK.get(), new Item.Properties()));

    @Override
    public void onInitialize() {
        REGISTRATIONS.registerAll();
    }
}
