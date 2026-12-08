package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.block.SteamCompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.fabric.transfer.TransferLookups;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;

public final class SteamCompressorGameTest implements FabricGameTest {

    private static final ResourceLocation COMPRESSOR = id("lp_steam_compressor");
    private static final ResourceLocation STEAM = id("steam");
    private static final ResourceLocation SANDSTONE_RECIPE = id("compressor/sandstone");
    private static final ItemVariant SAND = ItemVariant.of(Items.SAND);
    private static final ItemVariant SANDSTONE = ItemVariant.of(Items.SANDSTONE);
    private static final long MB = FluidConstants.BUCKET / 1_000;
    private static final int WORK_TICKS = 600;
    private static final int STEAM_PER_TICK = 2;
    private static final int STEAM_COST = WORK_TICKS * STEAM_PER_TICK;

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 700)
    public void sandstoneRunsAtLowPressure(GameTestHelper test) {
        var machine = new Machine(test);
        var recipe = test.getLevel().getRecipeManager().byKey(SANDSTONE_RECIPE).orElseThrow();
        test.assertTrue(recipe.value().getType() == GTRecipeTypes.COMPRESSOR_RECIPES.get(),
                "Expected the live F08 compressor/sandstone recipe");

        for (var face : Direction.values()) {
            var items = machine.items(face);
            var fluids = machine.fluids(face);
            // Same adjacent API that a pipe uses. Aborting must leave nothing for a later server tick.
            try (var tx = Transaction.openOuter()) {
                test.assertValueEqual(items.insert(SAND, 4, tx), 4L, "item import from " + face);
                test.assertValueEqual(items.extract(SAND, 4, tx), 0L, "input cannot be pulled from " + face);
                test.assertValueEqual(fluids.insert(FluidVariant.of(Fluids.WATER), MB, tx), 0L,
                        "non-steam rejected from " + face);
                test.assertValueEqual(fluids.insert(machine.steam, 17 * FluidConstants.BUCKET, tx),
                        16 * FluidConstants.BUCKET, "steam tank limit from " + face);
                test.assertValueEqual(fluids.extract(machine.steam, MB, tx), 0L, "tank cannot drain from " + face);
            }
        }
        machine.expectStock(0, 0, 0);
        machine.feed(5, STEAM_COST + 37);

        test.startSequence()
                .thenWaitUntil(() -> test.assertValueEqual(machine.entity().getProgress(), 1, "first paid tick"))
                .thenExecute(() -> {
                    test.assertTrue(machine.active(), "Working machine must set its active block state");
                    machine.expectStock(1, 0, STEAM_COST + 37 - STEAM_PER_TICK);
                })
                // Use the first paid tick as the clock, independent of idle recipe-search cadence.
                .thenExecuteAfter(WORK_TICKS - 2, () -> {
                    test.assertValueEqual(machine.entity().getProgress(), WORK_TICKS - 1,
                            "LP progress one tick before completion");
                    machine.expectStock(1, 0, 37 + STEAM_PER_TICK);
                })
                .thenExecuteAfter(1, () -> {
                    machine.expectStock(1, 1, 37);
                    test.assertTrue(!machine.entity().needsVenting(), "Unobstructed rear must vent on completion");
                    for (var face : Direction.values()) {
                        try (var tx = Transaction.openOuter()) {
                            var items = machine.items(face);
                            // The leftover sand occupies import, so only export could accept this sandstone.
                            test.assertValueEqual(items.insert(SANDSTONE, 1, tx), 0L,
                                    "cannot insert into export from " + face);
                            test.assertValueEqual(items.extract(SANDSTONE, 1, tx), 1L,
                                    "can pull sandstone from " + face);
                        }
                    }
                    machine.extractSandstone(1);
                })
                .thenExecuteAfter(10, () -> machine.expectUnstarted(1, 0, 37))
                .thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 850)
    public void starvationPreservesTheRecipe(GameTestHelper test) {
        var machine = new Machine(test);
        machine.feed(4, 0);
        // 6 mB initially pays for three ticks; regression loses two, so the run costs 1,204 mB in all.
        int remainingCost = (WORK_TICKS - 1) * STEAM_PER_TICK;

        test.startSequence()
                .thenExecuteAfter(20, () -> {
                    machine.expectUnstarted(4, 0, 0);
                    machine.feed(0, 1);
                })
                .thenExecuteAfter(20, () -> {
                    machine.expectUnstarted(4, 0, 1);
                    machine.feed(0, 5);
                })
                .thenWaitUntil(() -> {
                    test.assertValueEqual(machine.entity().getProgress(), 3, "three paid processing ticks");
                    machine.expectStock(0, 0, 0);
                })
                .thenExecuteAfter(1, () -> {
                    machine.expectStock(0, 0, 0);
                    test.assertValueEqual(machine.entity().getProgress(), 1, "native starvation regression to one");
                    test.assertTrue(machine.active(), "Starved machine must wait with the recipe still in flight");
                })
                .thenExecuteAfter(30, () -> {
                    machine.expectStock(0, 0, 0);
                    test.assertValueEqual(machine.entity().getProgress(), 1, "progress stalled without fuel");
                    machine.feed(0, remainingCost);
                })
                .thenExecuteAfter(30, () -> {
                    machine.expectStock(0, 0, remainingCost);
                    test.assertValueEqual(machine.entity().getProgress(), 1, "no steam spent during 60-tick backoff");
                })
                .thenExecuteAfter(1, () -> {
                    machine.expectStock(0, 0, remainingCost - STEAM_PER_TICK);
                    test.assertValueEqual(machine.entity().getProgress(), 2, "first paid retry at +61 ticks");
                })
                .thenWaitUntil(() -> {
                    machine.expectStock(0, 1, 0);
                    test.assertTrue(!machine.active(), "Recovered run must finish without consuming another input");
                }).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 700)
    public void fullOutputPreventsStarting(GameTestHelper test) {
        var machine = new Machine(test);
        // Automation cannot insert into the export slot. Seed a full saved export, not a test-only storage provider.
        var saved = machine.save();
        var entry = new CompoundTag();
        entry.putInt("Slot", 0);
        var stacks = new ListTag();
        stacks.add(new ItemStack(Items.SANDSTONE, 64).save(test.getLevel().registryAccess(), entry));
        var export = new CompoundTag();
        export.putInt("Size", 1);
        export.put("Items", stacks);
        saved.put("ExportItems", export);
        machine.reload(saved);
        machine.feed(4, STEAM_COST);

        test.startSequence()
                .thenExecuteAfter(20, () -> {
                    machine.expectUnstarted(4, 64, STEAM_COST);
                    machine.extractSandstone(1);
                })
                .thenWaitUntil(() -> {
                    // The input and steam are gone: exactly one craft filled the freed space.
                    machine.expectStock(0, 64, 0);
                    test.assertTrue(!machine.active(), "Machine must finish once the output has room");
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1350)
    public void ventAndRecipeStateSurviveReload(GameTestHelper test) {
        var machine = new Machine(test);
        var level = test.getLevel();
        var front = level.getBlockState(machine.pos).getValue(SteamCompressorBlock.FACING);
        var rear = machine.pos.relative(front.getOpposite());
        level.setBlockAndUpdate(rear, Blocks.STONE.defaultBlockState());
        machine.feed(8, 2 * STEAM_COST + 13);

        test.startSequence()
                .thenWaitUntil(() -> machine.expectStock(4, 1, STEAM_COST + 13))
                .thenExecute(() -> {
                    test.assertTrue(machine.entity().needsVenting(), "Obstruction must leave the first vent pending");
                    machine.reload(machine.save());
                    test.assertTrue(machine.entity().needsVenting(), "Loading the BE lost its pending vent");
                })
                .thenExecuteAfter(25, () -> {
                    machine.expectUnstarted(4, 1, STEAM_COST + 13);
                    test.assertTrue(machine.entity().needsVenting(), "Blocked vent must prevent a second cycle");
                    // Leave the front obstructed to catch a machine checking the wrong side.
                    level.setBlockAndUpdate(machine.pos.relative(front), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(rear, Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> test.assertTrue(machine.entity().getProgress() >= 5,
                        "Second cycle must start when the rear vent clears"))
                .thenExecute(() -> {
                    test.assertTrue(machine.active() && !machine.entity().needsVenting(),
                            "Second cycle must run with the vent cleared");
                    int paid = machine.entity().getProgress();
                    int remainingSteam = STEAM_COST + 13 - paid * STEAM_PER_TICK;
                    machine.reload(machine.save());
                    test.assertValueEqual(machine.entity().getProgress(), paid, "loaded in-flight progress");
                    machine.expectStock(0, 1, remainingSteam);
                })
                .thenWaitUntil(() -> {
                    machine.expectStock(0, 2, 13);
                    test.assertTrue(!machine.active() && !machine.entity().needsVenting(),
                            "Reloaded cycle must finish once and vent to the unblocked rear");
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 700)
    public void verticalFrontExhaustsIntoItsActualRear(GameTestHelper test) {
        var machine = new Machine(test);
        var level = test.getLevel();
        var state = level.getBlockState(machine.pos);
        level.setBlockAndUpdate(machine.pos, state.setValue(SteamCompressorBlock.FACING, Direction.UP));
        level.setBlockAndUpdate(machine.pos.below(), Blocks.STONE.defaultBlockState());
        machine.feed(8, 2 * STEAM_COST);
        test.startSequence()
                .thenWaitUntil(() -> machine.expectStock(4, 1, STEAM_COST))
                .thenExecute(() -> test.assertTrue(machine.entity().needsVenting(), "UP front vents down into stone"))
                .thenExecuteAfter(10, () -> {
                    machine.expectUnstarted(4, 1, STEAM_COST);
                    level.setBlockAndUpdate(machine.pos.above(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(machine.pos.below(), Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> test.assertTrue(machine.active() && !machine.entity().needsVenting(),
                        "Clearing the lower face must allow the next cycle even with the upper face blocked"))
                .thenSucceed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gtceu", path);
    }

    private static <T extends TransferVariant<?>> long amount(Storage<T> storage, T resource) {
        long count = 0;
        for (var view : storage.nonEmptyViews()) {
            if (view.getResource().equals(resource)) count += view.getAmount();
        }
        return count;
    }

    private static final class Machine {

        private final GameTestHelper test;
        private final BlockPos pos;
        private final FluidVariant steam;

        private Machine(GameTestHelper test) {
            this.test = test;
            this.pos = test.absolutePos(new BlockPos(1, 2, 1));
            var level = test.getLevel();
            var block = BuiltInRegistries.BLOCK.get(COMPRESSOR);
            var fluid = BuiltInRegistries.FLUID.get(STEAM);
            test.assertTrue(block instanceof SteamCompressorBlock && block.asItem() != Items.AIR &&
                    BuiltInRegistries.ITEM.get(COMPRESSOR) == block.asItem() && fluid != Fluids.EMPTY,
                    "LP compressor block with its matching item and steam fluid must be registered");
            this.steam = FluidVariant.of(fluid);
            var state = block.defaultBlockState().setValue(SteamCompressorBlock.FACING, Direction.EAST);
            level.setBlockAndUpdate(pos, state);
            test.assertTrue(entity().getType() == BuiltInRegistries.BLOCK_ENTITY_TYPE.get(COMPRESSOR) &&
                    entity().getType().isValid(state), "Placed BE must have the registered LP type");
        }

        private SteamCompressorBlockEntity entity() {
            var live = test.getLevel().getBlockEntity(pos);
            test.assertTrue(live instanceof SteamCompressorBlockEntity && !live.isRemoved(),
                    "Expected live registered LP steam compressor BE");
            return (SteamCompressorBlockEntity) live;
        }

        private boolean active() {
            return test.getLevel().getBlockState(pos).getValue(SteamCompressorBlock.ACTIVE);
        }

        private Storage<ItemVariant> items(Direction side) {
            var storage = TransferLookups.blockItems(test.getLevel(), pos, side);
            test.assertTrue(storage != null, "F09 item lookup missing on " + side);
            return storage;
        }

        private Storage<FluidVariant> fluids(Direction side) {
            var storage = TransferLookups.blockFluids(test.getLevel(), pos, side);
            test.assertTrue(storage != null, "F09 fluid lookup missing on " + side);
            return storage;
        }

        private void feed(int sand, int mb) {
            try (var tx = Transaction.openOuter()) {
                if (sand > 0) {
                    test.assertValueEqual(items(Direction.DOWN).insert(SAND, sand, tx), (long) sand, "sand in");
                }
                if (mb > 0) {
                    test.assertValueEqual(fluids(Direction.UP).insert(steam, mb * MB, tx), mb * MB, "steam in");
                }
                tx.commit();
            }
        }

        private void extractSandstone(int count) {
            try (var tx = Transaction.openOuter()) {
                long extracted = items(Direction.NORTH).extract(SANDSTONE, count, tx);
                test.assertValueEqual(extracted, (long) count, "sandstone out");
                tx.commit();
            }
        }

        private void expectStock(int sand, int sandstone, int mb) {
            var items = items(Direction.NORTH);
            test.assertValueEqual(amount(items, SAND), (long) sand, "sand in import slot");
            test.assertValueEqual(amount(items, SANDSTONE), (long) sandstone, "sandstone in export slot");
            test.assertValueEqual(amount(fluids(Direction.UP), steam), mb * MB, "steam in tank (droplets)");
        }

        private void expectUnstarted(int sand, int sandstone, int mb) {
            expectStock(sand, sandstone, mb);
            test.assertTrue(!active() && entity().getProgress() == 0, "Machine must not start a blocked recipe");
        }

        private CompoundTag save() {
            return entity().saveWithFullMetadata(test.getLevel().registryAccess());
        }

        private void reload(CompoundTag saved) {
            var level = test.getLevel();
            var original = entity();
            var loaded = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
            test.assertTrue(loaded instanceof SteamCompressorBlockEntity && loaded != original,
                    "Saved metadata must create a fresh registered compressor through vanilla NBT loading");
            level.removeBlockEntity(pos);
            level.setBlockEntity(loaded);
            test.assertTrue(original.isRemoved() && entity() == loaded, "Level must tick the restored compressor BE");
        }
    }
}
