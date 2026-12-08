package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.common.block.AssemblyLineBlock;
import com.gregtechceu.gtceu.common.blockentity.AssemblyLineBlockEntity;
import com.gregtechceu.gtceu.port.NeoForgePort;
import com.gregtechceu.gtceu.port.assemblyline.AssemblyLineLayout;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = PortGameTests.MOD_ID)
public final class AssemblyLineGameTests {

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "assembly_line"), AssemblyLineGameTests::exercise));
    }

    private static void exercise(GameTestHelper test) {
        var id = NeoForgePort.id("assembly_line");
        var block = BuiltInRegistries.BLOCK.getValue(id);
        var pos = new BlockPos(2, 2, 2);
        var power = pos.above();
        var level = test.getLevel();
        var registries = level.registryAccess();
        var state = block.defaultBlockState().setValue(AssemblyLineBlock.FACING, Direction.WEST);
        test.setBlock(pos, state);
        var entity = test.getBlockEntity(pos, AssemblyLineBlockEntity.class);
        test.assertTrue(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).equals(id) &&
                BuiltInRegistries.ITEM.getValue(id) == block.asItem() && !entity.isAnimating() && entity.renderProgress(0.5f) == 0,
                "idle controller did not create the registered assembly-line block, item and silent block entity");

        // Rotated world-space bounds, independent of the renderer and at a non-origin anchor.
        var anchor = new BlockPos(10, 30, 20);
        assertBounds(test, anchor, Direction.NORTH, new AABB(10, 29, 20, 27, 31, 23));
        assertBounds(test, anchor, Direction.EAST, new AABB(8, 29, 20, 11, 31, 37));
        assertBounds(test, anchor, Direction.SOUTH, new AABB(-6, 29, 18, 11, 31, 21));
        assertBounds(test, anchor, Direction.WEST, new AABB(10, 29, 4, 13, 31, 21));

        test.setBlock(power, Blocks.REDSTONE_BLOCK);
        test.runAfterDelay(8, () -> {
            float fullTick = entity.renderProgress(0);
            float subTick = entity.renderProgress(0.5f);
            float expectedDelta = 0.5f * AssemblyLineLayout.PAIRS / AssemblyLineBlockEntity.SWEEP_TICKS;
            test.assertTrue(entity.isAnimating() && fullTick > 0 &&
                    Math.abs(subTick - fullTick - expectedDelta) < 1.0e-5f,
                    "server power did not activate tick-time animation with fractional interpolation");

            var saved = entity.saveWithFullMetadata(registries);
            var loaded = BlockEntity.loadStatic(entity.getBlockPos(), state, saved, registries);
            test.assertTrue(loaded instanceof AssemblyLineBlockEntity && loaded.getType() == entity.getType(),
                    "controller did not round-trip through the block-entity registry");
            var replica = (AssemblyLineBlockEntity) loaded;
            replica.setLevel(level);
            test.assertTrue(replica.isAnimating() && replica.renderProgress(0.5f) == subTick,
                    "save/load did not retain the authoritative start tick");
            var packet = entity.getUpdatePacket();
            test.assertTrue(packet.getType() == entity.getType() && packet.getPos().equals(entity.getBlockPos()),
                    "visual update is not addressed to the registered controller");
            replica.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, packet.getTag()));
            test.assertTrue(replica.renderProgress(0.5f) == subTick, "live update packet did not match the saved clock");
            test.runAfterDelay(AssemblyLineBlockEntity.SWEEP_TICKS, () -> {
                test.assertTrue(entity.renderProgress(0.9f) == AssemblyLineLayout.PAIRS,
                        "animation did not stop at the terminal pair");
                test.setBlock(power, Blocks.AIR);
                test.runAfterDelay(2, () -> {
                    replica.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, entity.getUpdatePacket().getTag()));
                    test.assertTrue(!entity.isAnimating() && !replica.isAnimating() && replica.renderProgress(0.9f) == 0,
                            "idle update left stale projected animation");
                    test.setBlock(power, Blocks.REDSTONE_BLOCK);
                    test.runAfterDelay(4, () -> {
                        test.assertTrue(entity.isAnimating() && entity.renderProgress(0.5f) > 0 &&
                                entity.renderProgress(0.5f) < 1, "re-power must start a new sweep");
                        test.setBlock(pos, Blocks.AIR);
                        test.assertTrue(entity.isRemoved() && level.getBlockEntity(entity.getBlockPos()) == null &&
                                entity.renderProgress(0.5f) == 0, "destroyed controller still projects visuals");
                        test.succeed();
                    });
                });
            });
        });
    }

    private static void assertBounds(GameTestHelper test, BlockPos anchor, Direction front, AABB expected) {
        test.assertTrue(AssemblyLineLayout.bounds(anchor, front).equals(expected), "wrong rotated assembly-line bounds for " + front);
    }
}
