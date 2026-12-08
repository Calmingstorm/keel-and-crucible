package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.ElectricCompressorBlockEntity;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** First electric machine slice: the LV compressor only. */
public final class FabricElectricCompressor {

    public static final String ID = "lv_compressor";
    public static final FabricRegistrations.Entry<Block, CompressorBlock> BLOCK =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK, ID,
                    () -> new CompressorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.DISPENSER),
                            FabricElectricCompressor::blockEntityType));
    public static final FabricRegistrations.Entry<Item, BlockItem> ITEM =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, ID,
                    () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<ElectricCompressorBlockEntity>> TYPE =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID,
                    () -> BlockEntityType.Builder.of(ElectricCompressorBlockEntity::new, BLOCK.get()).build(null));

    private FabricElectricCompressor() {}

    private static BlockEntityType<ElectricCompressorBlockEntity> blockEntityType() { return TYPE.get(); }

    static void init() {}

    static void bindLookups() {
        ItemStorage.SIDED.registerForBlockEntity(ElectricCompressorBlockEntity::itemStorage, TYPE.get());
        FabricEuStorage.SIDED.registerForBlockEntity(ElectricCompressorBlockEntity::energyStorage, TYPE.get());
    }
}
