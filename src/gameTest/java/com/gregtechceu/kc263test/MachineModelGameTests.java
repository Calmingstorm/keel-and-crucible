package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.common.block.ElectricFurnaceBlock;
import com.gregtechceu.gtceu.common.block.ElectricFurnaceBlock.Status;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = PortGameTests.MOD_ID)
public final class MachineModelGameTests {

    private MachineModelGameTests() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "machine_model"),
                () -> MachineModelGameTests::machineModel);
    }

    private static void machineModel(GameTestHelper test) {
        Block block = BuiltInRegistries.BLOCK.getValueOrThrow(ResourceKey.create(Registries.BLOCK, ElectricFurnaceBlock.ID));
        var item = BuiltInRegistries.ITEM.getValueOrThrow(ResourceKey.create(Registries.ITEM, ElectricFurnaceBlock.ID));
        test.assertTrue(block instanceof ElectricFurnaceBlock && item instanceof BlockItem machineItem
                && machineItem.getBlock() == block, "Expected the LV furnace block/item at its original registry ID");
        BlockState defaults = block.defaultBlockState();
        test.assertTrue(defaults.getValue(ElectricFurnaceBlock.FACING) == Direction.NORTH
                && defaults.getValue(ElectricFurnaceBlock.RECIPE_LOGIC_STATUS) == Status.IDLE,
                "Default preview is north-facing and idle");
        test.assertTrue(block.getStateDefinition().getPossibleStates().size() == 16,
                "Expected four facings and all four GT recipe presentation states");

        BlockPos furnace = test.absolutePos(new BlockPos(4, 2, 4));
        var level = test.getLevel();
        BlockState leverOff = Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR);
        BlockState leverOn = leverOff.setValue(BlockStateProperties.POWERED, true);
        for (Direction front : Direction.Plane.HORIZONTAL) {
            BlockPos rear = furnace.relative(front.getOpposite());
            BlockPos side = furnace.relative(front.getClockWise());
            level.setBlock(rear.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(side.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(rear, leverOff, Block.UPDATE_ALL);
            level.setBlock(side, leverOn, Block.UPDATE_ALL);
            for (Status status : Status.values()) {
                BlockState state = defaults.setValue(ElectricFurnaceBlock.FACING, front)
                        .setValue(ElectricFurnaceBlock.RECIPE_LOGIC_STATUS, status);
                test.assertTrue(state.rotate(Rotation.CLOCKWISE_90).getValue(ElectricFurnaceBlock.FACING)
                        == front.getClockWise(), "Machine rotation must follow the front");
                level.setBlock(furnace, state, Block.UPDATE_ALL);
                test.assertTrue(ElectricFurnaceBlock.showsWorkingOverlay(level, furnace, state)
                        == (status == Status.WORKING || status == Status.WAITING),
                        "Stock active statuses should ignore the powered lever on a non-rear side");
                level.setBlock(rear, leverOn, Block.UPDATE_ALL);
                test.assertTrue(level.getBlockState(furnace) == state && level.getBlockState(rear) == leverOn,
                        "Toggling the same rear lever must not change the furnace state");
                test.assertFalse(ElectricFurnaceBlock.showsWorkingOverlay(level, furnace, state),
                        "A powered rear lever inhibits the overlay");
                level.setBlock(rear, leverOff, Block.UPDATE_ALL);
                test.assertTrue(level.getBlockState(furnace) == state && level.getBlockState(rear) == leverOff,
                        "Restoring the lever leaves the furnace state intact");
                test.assertTrue(ElectricFurnaceBlock.showsWorkingOverlay(level, furnace, state)
                        == (status == Status.WORKING || status == Status.WAITING), "Restored overlay selection");
            }
            level.setBlock(rear, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(side, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        test.succeed();
    }
}
