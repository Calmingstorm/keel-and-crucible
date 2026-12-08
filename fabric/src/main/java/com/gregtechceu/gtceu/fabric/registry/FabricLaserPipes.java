package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;
import com.gregtechceu.gtceu.common.item.LaserPipeBlockItem;
import com.gregtechceu.gtceu.fabric.capability.FabricLaserLookup;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Registers only the native laser variant, not the other pipe or machine types. */
public final class FabricLaserPipes {

    public static final FabricRegistrations.Entry<Block, LaserPipeBlock> BLOCK =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK, "normal_laser_pipe",
                    () -> new LaserPipeBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                            .dynamicShape().noOcclusion().forceSolidOn()));
    public static final FabricRegistrations.Entry<Item, LaserPipeBlockItem> ITEM =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, "normal_laser_pipe",
                    () -> new LaserPipeBlockItem(BLOCK.get(), new Item.Properties()));
    public static final FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<LaserPipeBlockEntity>> TYPE =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.BLOCK_ENTITY_TYPE, "laser_pipe",
                    () -> BlockEntityType.Builder.of(LaserPipeBlockEntity::new, BLOCK.get()).build(null));

    private FabricLaserPipes() {}

    static void init() {}

    static void bindLookup() {
        FabricLaserLookup.BLOCK.registerForBlockEntity(LaserPipeBlockEntity::getLaserContainer, TYPE.get());
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof LaserPipeBlockEntity pipe) {
                var net = pipe.getLaserPipeNet();
                if (net != null) net.onNeighbourUpdate(pipe.getBlockPos());
            }
        });
    }
}
