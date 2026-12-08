package com.gregtechceu.gtceu.fabric.energy;

import com.gregtechceu.gtceu.fabric.registry.FabricEnergyRouting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Native 4/16-wide copper cable with one physical shutter mount. */
public final class CopperCableBlock extends Block implements EntityBlock {

    private static final EnumProperty<Mount> SHUTTER = EnumProperty.create("shutter", Mount.class);
    private static final BooleanProperty CLOSED = BooleanProperty.create("closed");
    private static final BooleanProperty[] JOINS = new BooleanProperty[Direction.values().length];
    private static final VoxelShape[] CABLE_SHAPES = new VoxelShape[1 << Direction.values().length];
    private static final VoxelShape[] SHUTTER_SHAPES = {
            Shapes.empty(), box(0, 0, 0, 16, 2, 16), box(0, 14, 0, 16, 16, 16),
            box(0, 0, 0, 16, 16, 2), box(0, 0, 14, 16, 16, 16),
            box(0, 0, 0, 2, 16, 16), box(14, 0, 0, 16, 16, 16)
    };

    static {
        for (Direction face : Direction.values()) JOINS[face.ordinal()] = BooleanProperty.create(face.getName());
        for (int mask = 0; mask < CABLE_SHAPES.length; mask++) {
            VoxelShape shape = box(6, 6, 6, 10, 10, 10);
            for (Direction face : Direction.values()) {
                if ((mask & (1 << face.ordinal())) == 0) continue;
                shape = Shapes.or(shape, switch (face) {
                    case DOWN -> box(6, 0, 6, 10, 6, 10);
                    case UP -> box(6, 10, 6, 10, 16, 10);
                    case NORTH -> box(6, 6, 0, 10, 10, 6);
                    case SOUTH -> box(6, 6, 10, 10, 10, 16);
                    case WEST -> box(0, 6, 6, 6, 10, 10);
                    case EAST -> box(10, 6, 6, 16, 10, 10);
                });
            }
            CABLE_SHAPES[mask] = shape.optimize();
        }
    }

    public CopperCableBlock(Properties properties) {
        super(properties);
        var state = stateDefinition.any().setValue(SHUTTER, Mount.NONE).setValue(CLOSED, false);
        for (var property : JOINS) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override
    public String getDescriptionId() {
        return "tag_prefix.gtceu.cable_gt_single";
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable(getDescriptionId(), Component.translatable("material.gtceu.copper"));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SHUTTER, CLOSED).add(JOINS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        for (Direction face : Direction.values()) {
            state = state.setValue(JOINS[face.ordinal()],
                    context.getLevel().getBlockState(context.getClickedPos().relative(face)).hasBlockEntity());
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        // Arms show physical adjacency to cable/BE blocks, not mutable API or converter settings.
        return state.setValue(JOINS[side.ordinal()], neighborState.hasBlockEntity());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction face : Direction.values()) {
            if (state.getValue(JOINS[face.ordinal()])) mask |= 1 << face.ordinal();
        }
        var shutter = state.getValue(SHUTTER);
        return shutter == Mount.NONE ? CABLE_SHAPES[mask] :
                Shapes.or(CABLE_SHAPES[mask], SHUTTER_SHAPES[shutter.ordinal()]);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CopperCableBlockEntity(pos, state);
    }

    static boolean isOpen(BlockState state, Direction face) {
        return !state.getValue(CLOSED) || state.getValue(SHUTTER) != Mount.on(face);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(FabricEnergyRouting.SHUTTER.get())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (state.getValue(SHUTTER) != Mount.NONE) return ItemInteractionResult.FAIL;
        if (!level.isClientSide && level.setBlockAndUpdate(pos,
                state.setValue(SHUTTER, Mount.on(hit.getDirection())).setValue(CLOSED, true)) && !player.isCreative()) {
            stack.shrink(1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || state.getValue(SHUTTER) != Mount.on(hit.getDirection())) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                if (level.setBlockAndUpdate(pos, state.setValue(SHUTTER, Mount.NONE).setValue(CLOSED, false))) {
                    popResource(level, pos, new ItemStack(FabricEnergyRouting.SHUTTER.get()));
                }
            } else {
                level.setBlockAndUpdate(pos, state.cycle(CLOSED));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private enum Mount implements StringRepresentable {

        NONE, DOWN, UP, NORTH, SOUTH, WEST, EAST;

        private static final Mount[] VALUES = values();

        static Mount on(Direction face) {
            return VALUES[1 + face.ordinal()];
        }

        @Override
        public String getSerializedName() {
            return this == NONE ? "none" : Direction.values()[ordinal() - 1].getName();
        }
    }
}
