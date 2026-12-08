package com.gregtechceu.gtceu.port.persistence;

import com.gregtechceu.gtceu.common.block.ItemPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.port.NeoForgePort;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The 26.3 save-compatible slice of GTMaterialBlocks and GTBlockEntities. */
public final class ItemPipeRegistration {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NeoForgePort.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NeoForgePort.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, NeoForgePort.MOD_ID);

    public static final DeferredBlock<ItemPipeBlock> TIN_SMALL_ITEM_PIPE = registerPipe("tin_small_item_pipe", 0.375);
    public static final DeferredBlock<ItemPipeBlock> TIN_NORMAL_ITEM_PIPE = registerPipe("tin_normal_item_pipe", 0.5);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPipeBlockEntity>> ITEM_PIPE =
            BLOCK_ENTITIES.register("item_pipe", () -> new BlockEntityType<>(ItemPipeBlockEntity::new,
                    TIN_SMALL_ITEM_PIPE.get(), TIN_NORMAL_ITEM_PIPE.get()));

    private ItemPipeRegistration() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }

    private static DeferredBlock<ItemPipeBlock> registerPipe(String name, double thickness) {
        var block = BLOCKS.registerBlock(name, properties -> new ItemPipeBlock(properties, thickness),
                () -> Block.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                        .overrideDescription("block.gtceu." + name).dynamicShape().noOcclusion().noLootTable().forceSolidOn());
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }
}
