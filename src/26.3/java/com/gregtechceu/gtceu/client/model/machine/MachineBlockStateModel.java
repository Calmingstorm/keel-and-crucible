package com.gregtechceu.gtceu.client.model.machine;

import com.gregtechceu.gtceu.api.machine.MachineRecipeStatus;
import com.gregtechceu.gtceu.common.block.ElectricFurnaceBlock;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Native positional dispatch. The only baked state is immutable and owned by the model reload. */
final class MachineBlockStateModel implements DynamicBlockStateModel {

    private final Map<Direction, UnbakedMachineModel.Parts> byFacing;
    private final int materialFlags;

    private MachineBlockStateModel(Map<Direction, UnbakedMachineModel.Parts> byFacing) {
        this.byFacing = Map.copyOf(byFacing);
        int flags = 0;
        for (UnbakedMachineModel.Parts parts : byFacing.values()) {
            flags |= parts.casing().materialFlags() | parts.idle().materialFlags() | parts.working().materialFlags();
        }
        this.materialFlags = flags;
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
                             List<BlockStateModelPart> output) {
        boolean isFurnace = state.getBlock() instanceof ElectricFurnaceBlock;
        Direction front = state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(Direction.NORTH);
        UnbakedMachineModel.Parts parts = byFacing.get(front);
        boolean active = isFurnace ? ElectricFurnaceBlock.showsWorkingOverlay(level, pos, state) :
                state.getOptionalValue(MachineRecipeStatus.PROPERTY).orElse(MachineRecipeStatus.IDLE).isActive();
        output.add(parts.casing());
        output.add(active ? parts.working() : parts.idle());
    }

    // No geometry key: position-dependent output must be re-extracted on a section rebuild.
    @Override
    public Material.Baked particleMaterial() {
        return byFacing.get(Direction.NORTH).casing().particleMaterial();
    }

    @Override
    public int materialFlags() {
        return materialFlags;
    }

    record Unbaked(Identifier model) implements CustomUnbakedBlockStateModel {

        static final MapCodec<Unbaked> CODEC = Identifier.CODEC.fieldOf("model").xmap(Unbaked::new, Unbaked::model);

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(model);
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            if (!(baker.getModel(model).wrapped() instanceof UnbakedMachineModel machine)) {
                throw new IllegalArgumentException("Expected a gtceu:machine geometry model at " + model);
            }
            Map<Direction, UnbakedMachineModel.Parts> parts = new EnumMap<>(Direction.class);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                parts.put(facing, machine.bakeParts(baker, facing));
            }
            return new MachineBlockStateModel(parts);
        }

        @Override
        public BlockStateModel.UnbakedRoot asRoot() {
            return new BlockStateModel.SimpleCachedUnbakedRoot(this) {

                @Override
                public Object visualEqualityGroup(BlockState state) {
                    // Sharing the baked model is safe; merging its states would hide facing/work changes.
                    return state;
                }
            };
        }
    }
}
