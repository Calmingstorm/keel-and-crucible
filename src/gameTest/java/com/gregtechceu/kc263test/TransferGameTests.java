package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.port.transfer.HeldBucket;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlock;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

final class TransferGameTests {
    private TransferGameTests() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "transactions"), TransferGameTests::transactions)));
    }

    private static void transactions(GameTestHelper test) {
        var tankPos = new BlockPos(2, 2, 2);
        var comparatorPos = tankPos.west();
        test.setBlock(tankPos, TransferTankBlock.BLOCK.get());
        test.setBlock(comparatorPos.below(), Blocks.STONE);
        test.setBlock(comparatorPos, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.EAST));
        test.runAfterDelay(4, () -> checkTransactions(test, test.absolutePos(tankPos), test.absolutePos(comparatorPos)));
    }

    private static void checkTransactions(GameTestHelper test, BlockPos pos, BlockPos comparator) {
        var level = test.getLevel();
        var tank = (TransferTankBlockEntity) level.getBlockEntity(pos);
        var input = level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.UP);
        var output = level.getCapability(Capabilities.Fluid.BLOCK, pos, Direction.DOWN);
        var power = level.getCapability(Capabilities.Energy.BLOCK, pos, Direction.EAST);
        test.assertTrue(tank != null && input != null && output != null && power != null, "native sided lookups");
        for (var side : Direction.Plane.HORIZONTAL) {
            test.assertTrue(level.getCapability(Capabilities.Fluid.BLOCK, pos, side) == null, "horizontal fluid lookup");
        }
        test.assertTrue(level.getCapability(Capabilities.Fluid.BLOCK, pos, null) == null, "unsided fluid lookup");
        test.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, pos, Direction.UP) == null, "vertical FE lookup");
        test.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, pos, null) == null, "unsided FE lookup");

        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var hand = InteractionHand.OFF_HAND;
        var initialBucket = new ItemStack(Items.BUCKET);
        player.getInventory().setItem(Inventory.SLOT_OFFHAND, initialBucket);
        var chunk = level.getChunkAt(pos);
        int volume = FluidType.BUCKET_VOLUME;
        var water = FluidResource.of(Fluids.WATER);
        var lava = FluidResource.of(Fluids.LAVA);
        try (var root = Transaction.openRoot()) {
            test.assertTrue(input.insert(water, 3 * volume, root) == 3 * volume, "seed three buckets");
            test.assertTrue(power.insert(200, root) == 200, "seed energy");
            root.commit();
        }
        test.runAfterDelay(4, () -> {
            var signal = (ComparatorBlockEntity) level.getBlockEntity(comparator);
            test.assertTrue(signal != null && signal.getOutputSignal() == 11, "fixture comparator settled at 11");
            test.assertTrue(!level.getBlockTicks().hasScheduledTick(comparator, Blocks.COMPARATOR), "no pending comparator tick");
            chunk.tryMarkSaved();
            int changesBefore = player.getInventory().getTimesChanged();
            var before = tank.saveWithoutMetadata(level.registryAccess());
            Runnable assertUnpublished = () -> {
                test.assertTrue(player.getItemInHand(hand) == initialBucket && initialBucket.getCount() == 1,
                        "hand stack must not be mutated or replaced before root commit");
                test.assertTrue(player.getInventory().getTimesChanged() == changesBefore, "no inventory dirtying");
                test.assertTrue(before.equals(tank.saveWithoutMetadata(level.registryAccess())), "no published fluid or FE debit");
                test.assertTrue(!chunk.isUnsaved(), "no block entity dirtying");
                test.assertTrue(!level.getBlockTicks().hasScheduledTick(comparator, Blocks.COMPARATOR), "no neighbor callback");
            };
            try {
                try (var root = Transaction.openRoot()) {
                    test.assertTrue(output.insert(water, volume, root) == 0, "cannot fill from the outlet");
                    test.assertTrue(input.extract(water, volume, root) == 0, "cannot drain from the inlet");
                    test.assertTrue(input.insert(lava, volume, root) == 0, "no mixed fluids");
                    test.assertTrue(output.extract(lava, volume, root) == 0, "exact resource required");
                    var held = new HeldBucket(player, hand);
                    try (var child = Transaction.open(root)) {
                        test.assertTrue(tank.fillBucket(held, child), "stage nested exchange");
                        test.assertTrue(input.getAmountAsInt(0) == 2 * volume && power.getAmountAsInt() == 120,
                                "speculative changes readable across capability views");
                        assertUnpublished.run();
                    }
                    test.assertTrue(output.getAmountAsInt(0) == 3 * volume && power.getAmountAsInt() == 200,
                            "nested abort restores fluid and energy");
                    // The same hand wrapper must have restored the empty bucket too.
                    try (var child = Transaction.open(root)) {
                        test.assertTrue(tank.fillBucket(held, child), "retry the same hand after nested abort");
                        child.commit();
                    }
                    test.assertTrue(output.getAmountAsInt(0) == 2 * volume && power.getAmountAsInt() == 120,
                            "successful child becomes visible to parent");
                    assertUnpublished.run();
                }
                test.assertTrue(output.getAmountAsInt(0) == 3 * volume && power.getAmountAsInt() == 200,
                        "outer abort after child success restores both counters");
                assertUnpublished.run();

                try (var root = Transaction.openRoot()) {
                    try (var child = Transaction.open(root)) {
                        test.assertTrue(tank.fillBucket(new HeldBucket(player, hand), child), "nested abort on committing parent");
                    }
                    // Force failure after the bucket and fluid have both staged: no partial replacement or loss.
                    try (var poor = Transaction.open(root)) {
                        test.assertTrue(power.extract(160, poor) == 160, "leave only 40 FE");
                        test.assertFalse(tank.fillBucket(new HeldBucket(player, hand), poor), "insufficient power");
                        test.assertTrue(output.getAmountAsInt(0) == 3 * volume && power.getAmountAsInt() == 40,
                                "failed exchange rolls back its partial fluid and energy changes");
                    }
                    root.commit();
                }
                assertUnpublished.run();

                try (var root = Transaction.openRoot()) {
                    // Enlist the tank journal before the hand, to cover that root callback order too.
                    test.assertTrue(power.insert(10, root) == 10, "root FE adjustment");
                    test.assertTrue(tank.fillBucket(new HeldBucket(player, hand), root), "stage root exchange");
                    assertUnpublished.run();
                    root.commit();
                }
                test.assertTrue(player.getItemInHand(hand).is(Items.WATER_BUCKET), "root publishes the replacement");
                test.assertTrue(player.getInventory().getTimesChanged() == changesBefore + 1, "one inventory change");
                test.assertTrue(output.getAmountAsInt(0) == 2 * volume && power.getAmountAsInt() == 130, "root debits");
                test.assertTrue(chunk.isUnsaved(), "dirty at root commit");
                test.assertTrue(level.getBlockTicks().hasScheduledTick(comparator, Blocks.COMPARATOR), "real neighbor notification");
                var saved = tank.saveWithoutMetadata(level.registryAccess());
                test.assertTrue(saved.getIntOr("amount", -1) == 2 * volume && saved.getIntOr("energy", -1) == 130,
                        "root publishes saved state too");

                // Exercise the actual block interaction, not just the transaction entrypoint.
                player.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.BUCKET));
                var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.DOWN, pos, false);
                var state = level.getBlockState(pos);
                test.assertTrue(state.useItemOn(player.getItemInHand(hand), level, player, hand, hit).consumesAction(),
                        "bottom face block interaction");
                test.assertTrue(player.getItemInHand(hand).is(Items.WATER_BUCKET) &&
                        output.getAmountAsInt(0) == volume && power.getAmountAsInt() == 50, "interaction commits all three");
                test.runAfterDelay(4, () -> {
                    test.assertTrue(signal.getOutputSignal() == 4, "comparator observes published tank contents");
                    test.succeed();
                });
            } finally {
                chunk.markUnsaved();
            }
        });
    }
}
