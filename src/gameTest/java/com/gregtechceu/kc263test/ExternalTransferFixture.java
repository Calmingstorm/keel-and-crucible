package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.port.transfer.ExternalTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.jspecify.annotations.Nullable;

/** Test-mod-only, native capability provider with independently replaceable block identity. */
final class ExternalTransferFixture extends BaseEntityBlock {

    static final int FLUID_CAPACITY = 1000;
    static final int ENERGY_CAPACITY = 100;
    private static final String ID = "external_transfer_fixture";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PortGameTests.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PortGameTests.MOD_ID);
    static final DeferredBlock<ExternalTransferFixture> BLOCK = BLOCKS.registerBlock(ID, ExternalTransferFixture::new,
            () -> Properties.of().noLootTable());
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Storage>> BLOCK_ENTITY =
            BLOCK_ENTITIES.register(ID, () -> new BlockEntityType<>(Storage::new, BLOCK.get()));

    private ExternalTransferFixture(Properties properties) {
        super(properties);
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(ExternalTransferFixture::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, BLOCK_ENTITY.get(), Storage::items);
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, BLOCK_ENTITY.get(), Storage::fluids);
        event.registerBlockEntity(Capabilities.Energy.BLOCK, BLOCK_ENTITY.get(), Storage::energy);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Storage(pos, state);
    }

    static final class Storage extends BlockEntity {

        final ItemStacksResourceHandler items = new ItemStacksResourceHandler(1);
        final FluidStacksResourceHandler fluids = new FluidStacksResourceHandler(1, FLUID_CAPACITY);
        final SimpleEnergyHandler energy = new SimpleEnergyHandler(ENERGY_CAPACITY);
        private Direction face = Direction.EAST;
        private boolean converter;
        private boolean convertersEnabled = true;
        private final EnergyHandler guarded = ExternalTransfer.guardedEnergy(energy, () -> convertersEnabled);
        int itemLookups;

        private Storage(BlockPos pos, BlockState state) {
            super(BLOCK_ENTITY.get(), pos, state);
        }

        private boolean exposed(@Nullable Direction side) {
            // Deliberately expose unsided access so a wrong-face fallback cannot silently pass the tests.
            return !isRemoved() && (side == face || side == null);
        }

        private @Nullable ResourceHandler<ItemResource> items(@Nullable Direction side) {
            itemLookups++;
            return exposed(side) ? items : null;
        }

        private @Nullable ResourceHandler<FluidResource> fluids(@Nullable Direction side) {
            return exposed(side) ? fluids : null;
        }

        private @Nullable EnergyHandler energy(@Nullable Direction side) {
            if (!exposed(side)) return null;
            return converter ? ExternalTransfer.converterEnergy(guarded, () -> convertersEnabled) : energy;
        }

        void face(Direction side) {
            face = side;
            invalidateCapabilities();
        }

        void useConverter() {
            converter = true;
            invalidateCapabilities();
        }

        void convertersEnabled(boolean enabled) {
            convertersEnabled = enabled;
            invalidateCapabilities();
        }
    }
}
