package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;
import com.gregtechceu.gtceu.common.item.LaserPipeBlockItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

/** Fabric port of the native 6/16-wide, straight-axis laser pipe. */
public final class LaserPipeBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {

    public static final TagKey<Item> WIRE_CUTTERS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "tools/wire_cutter"));
    private static final BooleanProperty[] SIDES = new BooleanProperty[Direction.values().length];
    private static final VoxelShape[] SHAPES = new VoxelShape[1 << Direction.values().length];

    static {
        for (Direction side : Direction.values()) {
            SIDES[side.ordinal()] = BooleanProperty.create(side.getName());
        }
        for (int mask = 0; mask < SHAPES.length; mask++) {
            VoxelShape shape = box(5, 5, 5, 11, 11, 11);
            for (Direction side : Direction.values()) {
                if ((mask & bit(side)) != 0) {
                    shape = Shapes.or(shape, switch (side) {
                        case DOWN -> box(5, 0, 5, 11, 5, 11);
                        case UP -> box(5, 11, 5, 11, 16, 11);
                        case NORTH -> box(5, 5, 0, 11, 11, 5);
                        case SOUTH -> box(5, 5, 11, 11, 11, 16);
                        case WEST -> box(0, 5, 5, 5, 11, 11);
                        case EAST -> box(11, 5, 5, 16, 11, 11);
                    });
                }
            }
            SHAPES[mask] = shape.optimize();
        }
    }

    public LaserPipeBlock(Properties properties) {
        super(properties);
        registerDefaultState(withConnections(stateDefinition.any(), 0)
                .setValue(BlockStateProperties.WATERLOGGED, false).setValue(GTBlockStateProperties.ACTIVE, false));
    }

    public static int bit(Direction side) {
        return 1 << side.ordinal();
    }

    public static BlockState withConnections(BlockState state, int connections) {
        for (Direction side : Direction.values()) {
            state = state.setValue(SIDES[side.ordinal()], (connections & bit(side)) != 0);
        }
        return state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.WATERLOGGED, GTBlockStateProperties.ACTIVE).add(SIDES);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,
                context.getLevel().getFluidState(context.getClickedPos()).is(Fluids.WATER));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(BlockStateProperties.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, side, neighborState, level, pos, neighborPos);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LaserPipeBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                           BlockEntityType<T> type) {
        return level.isClientSide ? null : (world, pos, pipeState, entity) -> {
            if (entity instanceof LaserPipeBlockEntity pipe) pipe.serverTick();
        };
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
                                   boolean moved) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof LaserPipeBlockEntity pipe) {
            Direction side = Direction.fromDelta(from.getX() - pos.getX(), from.getY() - pos.getY(), from.getZ() - pos.getZ());
            if (side != null) pipe.neighborChanged(side);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moved) {
        if (!state.is(replacement.getBlock()) && level.getBlockEntity(pos) instanceof LaserPipeBlockEntity pipe) {
            pipe.removeFromNetwork();
        }
        super.onRemove(state, level, pos, replacement, moved);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(WIRE_CUTTERS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof LaserPipeBlockEntity pipe) {
            Direction side = gridSide(hit);
            if (pipe.setConnection(side, !pipe.isConnected(side)) && !player.isCreative()) {
                stack.hurtAndBreak(1, player, Player.getSlotForHand(hand));
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Native wrenching grid: center = hit face, corners = opposite, edges = adjacent faces. */
    public static Direction gridSide(BlockHitResult hit) {
        var pos = hit.getBlockPos();
        var local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        Direction face = hit.getDirection();
        Direction x = gridEdge(local.x, Direction.WEST, Direction.EAST);
        Direction y = gridEdge(local.y, Direction.DOWN, Direction.UP);
        Direction z = gridEdge(local.z, Direction.NORTH, Direction.SOUTH);
        Direction first = face.getAxis() == Direction.Axis.X ? z : x;
        Direction second = face.getAxis() == Direction.Axis.Y ? z : y;
        return first == null ? (second == null ? face : second) : (second == null ? first : face.getOpposite());
    }

    private static @Nullable Direction gridEdge(double coordinate, Direction low, Direction high) {
        return coordinate < 0.25 ? low : coordinate > 0.75 ? high : null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player) {
            ItemStack stack = player.getMainHandItem();
            if (stack.is(WIRE_CUTTERS) || stack.getItem() instanceof LaserPipeBlockItem) return Shapes.block();
        }
        return SHAPES[mask(state, world, pos)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[mask(state, world, pos)];
    }

    private static int mask(BlockState state, BlockGetter world, BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof LaserPipeBlockEntity pipe) return pipe.getConnections();
        int mask = 0;
        for (Direction side : Direction.values()) {
            if (state.getValue(SIDES[side.ordinal()])) mask |= bit(side);
        }
        return mask;
    }
}
