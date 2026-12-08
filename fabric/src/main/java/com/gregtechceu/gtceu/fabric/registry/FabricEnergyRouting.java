package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.fabric.energy.CopperCableBlock;
import com.gregtechceu.gtceu.fabric.energy.CopperCableBlockEntity;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Only the single insulated copper cable and shutter module are admitted by F10. */
public final class FabricEnergyRouting {

    public static final FabricRegistrations.Entry<Block, CopperCableBlock> CABLE =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK, "copper_single_cable",
                    () -> new CopperCableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                            .dynamicShape().noOcclusion().forceSolidOn()));
    public static final FabricRegistrations.Entry<Item, BlockItem> CABLE_ITEM =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, "copper_single_cable",
                    () -> new BlockItem(CABLE.get(), new Item.Properties()) {

                        @Override
                        public Component getName(ItemStack stack) {
                            return getBlock().getName();
                        }
                    });
    public static final FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<CopperCableBlockEntity>> TYPE =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK_ENTITY_TYPE, "cable",
                    () -> BlockEntityType.Builder.of(CopperCableBlockEntity::new, CABLE.get()).build(null));
    public static final FabricRegistrations.Entry<Item, Item> SHUTTER =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, "shutter_module_cover",
                    () -> new Item(new Item.Properties()));

    private FabricEnergyRouting() {}

    static void init() {}

    static void bindLookup() {
        FabricEuStorage.SIDED.registerForBlockEntity(CopperCableBlockEntity::port, TYPE.get());
    }
}
