package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.transfer.TransferLookups;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.serialization.MapCodec;

public final class LookupFixtures implements ModInitializer {

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "lookup_fixture");
    static FixtureBlock block;
    static BlockEntityType<FixtureEntity> type;

    @Override
    public void onInitialize() {
        block = Registry.register(BuiltInRegistries.BLOCK, ID, new FixtureBlock(FixtureBlock.Properties.of()));
        type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID,
                FabricBlockEntityTypeBuilder.create(FixtureEntity::new, block).build());
        ItemStorage.SIDED.registerForBlockEntity((be, side) -> side == Direction.WEST ? be.items : null, type);
        FluidStorage.SIDED.registerForBlockEntity((be, side) -> side == Direction.WEST ? be.fluids : null, type);
        TransferLookups.ENTITY_FLUIDS.registerForType((entity, side) -> {
            if (!entity.getTags().contains("kcfluid") || side != Direction.UP) return null;
            return SingleFluidStorage.withFixedCapacity(FluidConstants.BUCKET, () -> {});
        }, EntityType.ARMOR_STAND);
    }

    static final class FixtureBlock extends BaseEntityBlock {

        FixtureBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<? extends BaseEntityBlock> codec() {
            return simpleCodec(FixtureBlock::new);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new FixtureEntity(pos, state);
        }
    }

    static final class FixtureEntity extends BlockEntity {

        private final SimpleContainer inventory = new SimpleContainer(2);
        final InventoryStorage items = InventoryStorage.of(inventory, null);
        final SingleFluidStorage fluids = SingleFluidStorage.withFixedCapacity(FluidConstants.BUCKET, this::setChanged);

        FixtureEntity(BlockPos pos, BlockState state) {
            super(type, pos, state);
            inventory.addListener(ignored -> setChanged());
        }
    }
}
