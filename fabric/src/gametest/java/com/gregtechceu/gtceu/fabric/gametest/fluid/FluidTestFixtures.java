package com.gregtechceu.gtceu.fabric.gametest.fluid;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.TraitStorage;
import com.mojang.serialization.MapCodec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public final class FluidTestFixtures implements ModInitializer {
    static final long NATIVE_CAPACITY = 10 * 81L + 80;
    static FixtureBlock block;
    static BlockEntityType<FixtureEntity> type;

    @Override
    public void onInitialize() {
        var id = ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "fluid_fixture");
        block = Registry.register(BuiltInRegistries.BLOCK, id, new FixtureBlock(FixtureBlock.Properties.of()));
        type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id,
                FabricBlockEntityTypeBuilder.create(FixtureEntity::new, block).build());
        FluidStorage.SIDED.registerForBlockEntity((entity, side) -> {
            if (side == Direction.EAST) return entity.projected;
            if (side == Direction.WEST) return entity.nativeTank;
            return null;
        }, type);
    }

    static final class FixtureBlock extends BaseEntityBlock {
        FixtureBlock(Properties properties) { super(properties); }
        @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(FixtureBlock::new); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FixtureEntity(pos, state); }
    }

    static final class FixtureEntity extends BlockEntity {
        final NotifiableFluidTank trait = new NotifiableFluidTank(
                List.of(new CustomFluidTank(4), new CustomFluidTank(4), new CustomFluidTank(4)), IO.IN, IO.BOTH);
        final TraitStorage projected = new TraitStorage(trait);
        final SingleFluidStorage nativeTank = SingleFluidStorage.withFixedCapacity(NATIVE_CAPACITY, this::onNativeCommit);
        int notifications, dirtyCalls, syncRequests, nativeCommits;

        FixtureEntity(BlockPos pos, BlockState state) {
            super(type, pos, state);
            trait.addChangedListener(() -> notifications++);
            trait.addChangedListener(() -> { dirtyCalls++; setChanged(); });
            trait.addChangedListener(() -> syncRequests++);
        }

        void onNativeCommit() { nativeCommits++; setChanged(); }
    }
}
