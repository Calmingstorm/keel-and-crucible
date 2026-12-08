package com.gregtechceu.kc263test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jspecify.annotations.Nullable;

final class RedstoneExtensionGameTest {

    private static final Identifier TEST_ID = Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "redstone_extension_native");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PortGameTests.MOD_ID);
    private static final DeferredBlock<ConnectorBlock> FIXTURE = BLOCKS.registerBlock("redstone_connector", ConnectorBlock::new);

    private RedstoneExtensionGameTest() {}

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(TEST_ID, RedstoneExtensionGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        var wire = new BlockPos(2, 2, 2);
        var connector = wire.east();
        var repeater = wire.north();
        test.setBlock(wire.below(), Blocks.STONE);
        test.setBlock(repeater.below(), Blocks.STONE);
        // Keep a real perpendicular arm so vanilla's line/cross fallback cannot fake the east arm.
        test.setBlock(repeater, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, test.getAbsoluteDirection(Direction.NORTH)));
        var fixture = FIXTURE.get().defaultBlockState();
        var east = test.getAbsoluteDirection(Direction.EAST);
        var connectorProperty = RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(east);
        var controlProperty = RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(test.getAbsoluteDirection(Direction.NORTH));
        test.assertFalse(fixture.isSignalSource(), "fixture must not connect through vanilla's default signal-source rule");

        test.setBlock(connector, fixture.setValue(BlockStateProperties.HORIZONTAL_FACING, east.getOpposite()));
        test.placeBlock(wire, Blocks.REDSTONE_WIRE, Direction.UP);
        test.assertBlockPresent(Blocks.REDSTONE_WIRE, wire);
        test.assertTrue(test.getBlockState(wire).getValue(connectorProperty) == RedstoneSide.SIDE,
                "wire did not connect to the fixture's face pointing back at it");

        test.setBlock(connector, fixture.setValue(BlockStateProperties.HORIZONTAL_FACING, east));
        test.assertTrue(test.getBlockState(wire).getValue(connectorProperty) == RedstoneSide.NONE,
                "wire kept its arm after the fixture turned away");
        test.assertTrue(test.getBlockState(wire).getValue(controlProperty) == RedstoneSide.SIDE,
                "the perpendicular vanilla connection was lost");

        test.setBlock(connector, fixture.setValue(BlockStateProperties.HORIZONTAL_FACING, east.getOpposite()));
        test.assertTrue(test.getBlockState(wire).getValue(connectorProperty) == RedstoneSide.SIDE,
                "wire did not reconnect after the neighbor state changed back");
        test.succeed();
    }

    private static final class ConnectorBlock extends Block {

        private ConnectorBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING);
        }

        @Override
        protected boolean shouldRedstoneWireConnectTo(BlockState state, BlockGetter level, BlockPos pos,
                                                     @Nullable Direction fromWire) {
            // Vanilla passes the offset from the wire. The receiver exposes the opposite face.
            return fromWire != null && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == fromWire.getOpposite();
        }
    }
}
