package com.gregtechceu.gtceu.port.assemblyline;

import com.gregtechceu.gtceu.common.block.AssemblyLineBlock;
import com.gregtechceu.gtceu.common.blockentity.AssemblyLineBlockEntity;
import com.gregtechceu.gtceu.port.NeoForgePort;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Early 26.3 integration of the assembly-line controller and its visual projection. */
@Mod(NeoForgePort.MOD_ID)
public final class AssemblyLineRegistration {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NeoForgePort.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NeoForgePort.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, NeoForgePort.MOD_ID);

    public static final DeferredBlock<AssemblyLineBlock> CONTROLLER = BLOCKS.registerBlock("assembly_line",
            AssemblyLineBlock::new, () -> Block.Properties.of().strength(5.0f, 6.0f));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AssemblyLineBlockEntity>> CONTROLLER_ENTITY =
            BLOCK_ENTITIES.register("assembly_line", () -> new BlockEntityType<>(AssemblyLineBlockEntity::new,
                    CONTROLLER.get()));

    public AssemblyLineRegistration(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(CONTROLLER);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }
}
