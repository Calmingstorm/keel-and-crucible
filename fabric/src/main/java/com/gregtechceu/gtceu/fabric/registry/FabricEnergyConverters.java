package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlock;
import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlockEntity;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import team.reborn.energy.api.EnergyStorage;

public final class FabricEnergyConverters {

    private static final String NAME = "lv_1a_energy_converter";
    public static final FabricRegistrations.Entry<Block, EnergyConverterBlock> BLOCK =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK, NAME,
                    () -> new EnergyConverterBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)));
    public static final FabricRegistrations.Entry<Item, BlockItem> ITEM =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, NAME,
                    () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<EnergyConverterBlockEntity>> TYPE =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK_ENTITY_TYPE, NAME,
                    () -> BlockEntityType.Builder.of(EnergyConverterBlockEntity::new, BLOCK.get()).build(null));

    private FabricEnergyConverters() {}

    public static void init() {}

    public static void bindLookup() {
        FabricEuStorage.SIDED.registerForBlockEntity(EnergyConverterBlockEntity::euPort, TYPE.get());
        EnergyStorage.SIDED.registerForBlockEntity(EnergyConverterBlockEntity::fePort, TYPE.get());
    }
}
