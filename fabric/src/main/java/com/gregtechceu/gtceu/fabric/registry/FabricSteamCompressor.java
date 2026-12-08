package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.common.block.SteamCompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Native low-pressure compressor only. High-pressure and electric variants have their own definitions. */
public final class FabricSteamCompressor {

    public static final String ID = "lp_steam_compressor";
    public static final FabricRegistrations.Entry<Block, SteamCompressorBlock> BLOCK =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK, ID,
                    () -> new SteamCompressorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.DISPENSER)));
    public static final FabricRegistrations.Entry<Item, BlockItem> ITEM =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, ID,
                    () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<SteamCompressorBlockEntity>> TYPE =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID,
                    () -> BlockEntityType.Builder.of(SteamCompressorBlockEntity::new, BLOCK.get()).build(null));

    private FabricSteamCompressor() {}

    static void init() {}

    static void bindLookups() {
        ItemStorage.SIDED.registerForBlockEntity(SteamCompressorBlockEntity::itemStorage, TYPE.get());
        FluidStorage.SIDED.registerForBlockEntity((machine, side) -> machine.steamStorage(), TYPE.get());
    }
}
