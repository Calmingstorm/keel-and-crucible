package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Bindings;
import com.gregtechceu.gtceu.common.blockentity.CompressorBlockEntity;
import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

import org.jetbrains.annotations.Nullable;

public class CompressorBlock extends FabricMachineBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = GTBlockStateProperties.ACTIVE;

    private final Bindings<? extends CompressorBlockEntity> bindings;

    public CompressorBlock(Properties properties, Bindings<? extends CompressorBlockEntity> bindings) {
        super(properties);
        this.bindings = bindings;
        registerDefaultState(defaultBlockState().setValue(facingProperty(), Direction.NORTH).setValue(ACTIVE, false));
    }

    public final MachineDefinition definition() { return bindings.definition(); }

    protected DirectionProperty facingProperty() { return FACING; }

    public final Direction front(BlockState state) { return state.getValue(facingProperty()); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(facingProperty(), ACTIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext placement) {
        var player = placement.getPlayer();
        if (player == null) return defaultBlockState();
        var front = player.getDirection().getOpposite();
        var pos = placement.getClickedPos();
        if (definition().rotationState() == RotationState.ALL && Math.abs(player.getX() - pos.getX() - 0.5) < 2 &&
                Math.abs(player.getZ() - pos.getZ() - 0.5) < 2) {
            double eye = player.getEyeY() - pos.getY();
            if (eye > 2) front = Direction.UP;
            else if (eye < 0) front = Direction.DOWN;
        }
        return defaultBlockState().setValue(facingProperty(), front);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(facingProperty(), rotation.rotate(front(state)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(front(state)));
    }

    @Override
    public @Nullable CompressorBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return bindings.entityType().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                            BlockEntityType<T> type) {
        if (level.isClientSide || type != bindings.entityType()) return null;
        return (world, pos, current, entity) -> ((CompressorBlockEntity) entity).serverTick(world, pos, current);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (!level.isClientSide && !state.is(replacement.getBlock()) &&
                level.getBlockEntity(pos) instanceof CompressorBlockEntity machine) {
            for (var stack : machine.heldItems()) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
        super.onRemove(state, level, pos, replacement, moved);
    }
}
