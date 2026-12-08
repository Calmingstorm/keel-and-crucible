package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.ElectricCompressorBlockEntity;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlock;
import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlockEntity;
import com.gregtechceu.gtceu.fabric.energy.FabricEnergyCompat;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;
import com.gregtechceu.gtceu.fabric.registry.FabricEnergyConverters;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import team.reborn.energy.api.EnergyStorage;

public final class ElectricCompressorGameTest implements FabricGameTest {

    private static final ResourceLocation LV = id("lv_compressor");
    private static final Direction FRONT = Direction.EAST;
    private static final Direction REAR = FRONT.getOpposite();
    private static final ItemVariant SAND = ItemVariant.of(Items.SAND);
    private static final ItemVariant SANDSTONE = ItemVariant.of(Items.SANDSTONE);

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 95)
    public void nativePacketLimitsAndRollback(GameTestHelper test) {
        var machine = new Machine(test);
        for (var side : Direction.values()) {
            test.assertValueEqual(machine.eu(side).getCapacityEu(), 2048L, "native LV capacity on " + side);
            test.assertTrue(FluidStorage.SIDED.find(test.getLevel(), machine.pos, side) == null, "LV has no steam port");
        }
        var front = machine.eu(FRONT);
        var unsided = machine.eu(null);
        try (var outer = Transaction.openOuter()) {
            test.assertValueEqual(front.insert(-1, 1, outer), 0L, "negative voltage");
            test.assertValueEqual(front.insert(1, 0, outer), 0L, "zero amps");
            test.assertValueEqual(front.insert(Long.MAX_VALUE, Long.MAX_VALUE, outer), 0L, "overvoltage");
            try (var nested = outer.openNested()) {
                test.assertValueEqual(front.insert(32, Long.MAX_VALUE, nested), 1L, "whole amps, no overflow");
                test.assertValueEqual(machine.eu(REAR).insert(1, 1, nested), 0L, "amp budget shared by both sides");
            }
            test.assertValueEqual(front.getStoredEu(), 0L, "nested abort restores EU");
            try (var nested = outer.openNested()) {
                test.assertValueEqual(unsided.insert(32, 1, nested), 1L, "nested abort restores unsided amp budget");
                test.assertValueEqual(machine.eu(REAR).insert(1, 1, nested), 0L, "unsided packet shares sided budget");
                nested.commit();
            }
            test.assertValueEqual(front.getStoredEu(), 32L, "nested commit participates in outer transaction");
        }
        test.assertValueEqual(front.getStoredEu(), 0L, "outer abort restores nested EU");
        machine.charge(32, 1);
        machine.charge(32, 0);
        for (int tick = 1; tick <= 62; tick++) test.runAtTickTime(tick, () -> machine.charge(32, 1));
        test.startSequence().thenWaitUntil(() -> test.assertValueEqual(front.getStoredEu(), 2016L, "63 packets"))
                .thenExecuteAfter(1, () -> machine.charge(31, 1))
                .thenExecuteAfter(1, () -> {
                    machine.charge(2, 0);
                    machine.charge(1, 1);
                    test.assertValueEqual(front.getStoredEu(), 2048L, "only whole packets fit");
                    try (var tx = Transaction.openOuter()) {
                        test.assertValueEqual(front.extract(1, 1, tx), 0L, "receiver must not emit");
                    }
                })
                .thenExecuteAfter(1, () -> {
                    machine.charge(1, 0);
                    test.getLevel().setBlockAndUpdate(machine.pos, Blocks.AIR.defaultBlockState());
                    try (var tx = Transaction.openOuter()) {
                        test.assertValueEqual(front.insert(1, 1, tx), 0L, "cached removed port must not accept");
                    }
                }).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 365)
    public void sandstoneSidedAndExactEnergy(GameTestHelper test) {
        var machine = new Machine(test);
        var recipe = test.getLevel().getRecipeManager().byKey(id("compressor/sandstone")).orElseThrow();
        test.assertTrue(recipe.value().getType() == GTRecipeTypes.COMPRESSOR_RECIPES.get(), "live sandstone recipe");
        try (var tx = Transaction.openOuter()) {
            test.assertTrue(!machine.items(REAR).supportsInsertion(), "rear must be output-only");
            test.assertValueEqual(machine.items(REAR).insert(SAND, 4, tx), 0L, "rear does not import");
            test.assertValueEqual(machine.items(FRONT).insert(SAND, 4, tx), 4L, "front imports");
            test.assertValueEqual(machine.items(FRONT).extract(SAND, 4, tx), 0L, "cannot take the import externally");
            tx.commit();
        }
        test.startSequence().thenExecuteAfter(10, () -> {
            test.assertTrue(!machine.active(), "machine cannot start without EU");
            machine.expectStock(4, 0, 0);
        }).thenWaitUntil(() -> test.assertValueEqual(machine.entity().getProgress(), 1, "first paid tick"))
                .thenExecuteAfter(298, () -> {
                    test.assertValueEqual(machine.entity().getProgress(), 299, "native working duration");
                    test.assertTrue(machine.active(), "render state is active while working");
                    machine.expectStock(0, 0, 640 - 598);
                }).thenExecuteAfter(1, () -> {
                    machine.expectStock(0, 1, 640 - 600);
                    test.assertTrue(!machine.active(), "idle after work");
                    try (var tx = Transaction.openOuter()) {
                        test.assertValueEqual(machine.items(REAR).extract(SANDSTONE, 1, tx), 1L, "rear exports");
                        tx.commit();
                    }
                }).thenSucceed();
        for (int tick = 11; tick <= 30; tick++) test.runAtTickTime(tick, () -> machine.charge(32, 1));
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 400)
    public void starvationAndInFlightPersistence(GameTestHelper test) {
        var machine = new Machine(test);
        machine.feed(4);
        machine.charge(6, 1);
        test.startSequence().thenWaitUntil(() -> test.assertValueEqual(machine.entity().getProgress(), 3, "three paid ticks"))
                .thenExecuteAfter(1, () -> {
                    test.assertValueEqual(machine.entity().getProgress(), 1, "native waiting regression");
                    test.assertTrue(machine.active(), "waiting uses the active state");
                    machine.expectStock(0, 0, 0);
                    machine.reload(machine.save());
                    test.assertValueEqual(machine.entity().getProgress(), 1, "restored waiting job and progress");
                }).thenExecuteAfter(60, () -> {
                    test.assertValueEqual(machine.entity().getProgress(), 1, "backoff survives block entity reload");
                    machine.expectStock(0, 0, 608);
                }).thenExecuteAfter(1, () -> {
                    test.assertValueEqual(machine.entity().getProgress(), 2, "native first retry at +61 ticks");
                    var saved = machine.save();
                    var stale = machine.eu(FRONT);
                    machine.reload(saved);
                    machine.expectStock(0, 0, 606);
                    test.assertValueEqual(machine.entity().getProgress(), 2, "restored paying job progress");
                    try (var tx = Transaction.openOuter()) {
                        test.assertValueEqual(stale.insert(1, 1, tx), 0L, "replaced BE port is inert with free capacity");
                    }
                }).thenWaitUntil(() -> machine.expectStock(0, 1, 10)).thenSucceed();
        for (int tick = 20; tick <= 38; tick++) test.runAtTickTime(tick, () -> machine.charge(32, 1));
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 45)
    public void fullOutputDoesNotConsumeInputsOrEu(GameTestHelper test) {
        var machine = new Machine(test);
        machine.feed(4);
        machine.charge(32, 1);
        var saved = machine.save();
        var export = saved.getCompound("ExportItems");
        var stacks = new net.minecraft.nbt.ListTag();
        var stack = Items.SANDSTONE.getDefaultInstance().copyWithCount(64);
        var slot = (CompoundTag) stack.save(test.getLevel().registryAccess());
        slot.putInt("Slot", 0);
        stacks.add(slot);
        export.put("Items", stacks);
        machine.reload(saved);
        test.startSequence().thenExecuteAfter(15, () -> {
            machine.expectStock(4, 64, 32);
            test.assertTrue(!machine.active(), "blocked output must prevent starting");
            try (var tx = Transaction.openOuter()) {
                test.assertValueEqual(machine.items(REAR).extract(SANDSTONE, 1, tx), 1L, "clear one output space");
                tx.commit();
            }
        }).thenWaitUntil(() -> test.assertValueEqual(machine.entity().getProgress(), 1, "starts after output clears"))
                .thenExecute(() -> machine.expectStock(0, 63, 30)).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 45)
    public void explicitConverterPowersRealCompressor(GameTestHelper test) {
        var machine = new Machine(test);
        var level = test.getLevel();
        var from = machine.pos.relative(REAR);
        level.setBlockAndUpdate(from, FabricEnergyConverters.BLOCK.get().defaultBlockState()
                .setValue(EnergyConverterBlock.FACING, FRONT).setValue(EnergyConverterBlock.FE_TO_EU, true));
        var converter = (EnergyConverterBlockEntity) level.getBlockEntity(from);
        test.assertTrue(converter != null, "real F10 LV converter");
        var settings = ConfigHolder.INSTANCE.compat.energy;
        boolean original = settings.enableFEConverters;
        try {
            settings.enableFEConverters = true;
            for (var side : Direction.values()) {
                test.assertTrue(EnergyStorage.SIDED.find(level, machine.pos, side) == null, "no direct FE port on " + side);
            }
            test.assertTrue(EnergyStorage.SIDED.find(level, machine.pos, null) == null, "no direct unsided FE port");
            var fe = EnergyStorage.SIDED.find(level, from, REAR);
            test.assertTrue(fe != null, "converter accepts FE on its rear");
            long packetFe = 32L * FabricEnergyCompat.ratio(true);
            try (var tx = Transaction.openOuter()) {
                test.assertValueEqual(fe.insert(packetFe, tx), packetFe, "one LV packet worth of FE");
                tx.commit();
            }
            settings.enableFEConverters = false;
            converter.serverTick();
            test.assertValueEqual(converter.storedEu(), 32L, "disabled converter retains its buffer");
            machine.expectStock(0, 0, 0);
            settings.enableFEConverters = true;
            converter.serverTick();
            test.assertValueEqual(converter.storedEu(), 0L, "enabled converter paid a full packet");
            machine.expectStock(0, 0, 32);
        } finally {
            settings.enableFEConverters = original;
        }
        machine.feed(4);
        test.startSequence().thenWaitUntil(() -> test.assertValueEqual(machine.entity().getProgress(), 16, "16 paid ticks"))
                .thenExecute(() -> machine.expectStock(0, 0, 0)).thenSucceed();
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("gtceu", path); }

    private static final class Machine {

        private final GameTestHelper test;
        private final BlockPos pos;

        Machine(GameTestHelper test) {
            this.test = test;
            pos = test.absolutePos(new BlockPos(1, 2, 1));
            var block = BuiltInRegistries.BLOCK.get(LV);
            test.assertTrue(block instanceof CompressorBlock && block.asItem() != Items.AIR &&
                    BuiltInRegistries.ITEM.get(LV) == block.asItem(), "canonical LV compressor registration");
            test.getLevel().setBlockAndUpdate(pos, block.defaultBlockState().setValue(CompressorBlock.FACING, FRONT));
            test.assertTrue(entity().getType() == BuiltInRegistries.BLOCK_ENTITY_TYPE.get(LV), "canonical BE type");
        }

        ElectricCompressorBlockEntity entity() {
            var entity = test.getLevel().getBlockEntity(pos);
            test.assertTrue(entity instanceof ElectricCompressorBlockEntity && !entity.isRemoved(), "live LV compressor");
            return (ElectricCompressorBlockEntity) entity;
        }

        FabricEuStorage eu(Direction side) {
            var port = FabricEuStorage.SIDED.find(test.getLevel(), pos, side);
            test.assertTrue(port != null, "sided native EU port on " + side);
            return port;
        }

        Storage<ItemVariant> items(Direction side) {
            var port = ItemStorage.SIDED.find(test.getLevel(), pos, side);
            test.assertTrue(port != null, "sided item port on " + side);
            return port;
        }

        void charge(long voltage, long accepted) {
            try (var tx = Transaction.openOuter()) {
                test.assertValueEqual(eu(REAR).insert(voltage, 4, tx), accepted, "accepted EU amps");
                tx.commit();
            }
        }

        void feed(long count) {
            try (var tx = Transaction.openOuter()) {
                test.assertValueEqual(items(Direction.DOWN).insert(SAND, count, tx), count, "insert sand");
                tx.commit();
            }
        }

        void expectStock(long sand, long sandstone, long energy) {
            long in = 0, out = 0;
            for (var view : items(FRONT).nonEmptyViews()) {
                if (view.getResource().equals(SAND)) in += view.getAmount();
                if (view.getResource().equals(SANDSTONE)) out += view.getAmount();
            }
            test.assertValueEqual(in, sand, "sand remaining");
            test.assertValueEqual(out, sandstone, "sandstone produced");
            test.assertValueEqual(eu(FRONT).getStoredEu(), energy, "EU remaining");
        }

        boolean active() { return test.getLevel().getBlockState(pos).getValue(CompressorBlock.ACTIVE); }

        CompoundTag save() { return entity().saveWithFullMetadata(test.getLevel().registryAccess()); }

        void reload(CompoundTag tag) {
            var level = test.getLevel();
            var original = entity();
            var restored = BlockEntity.loadStatic(pos, level.getBlockState(pos), tag, level.registryAccess());
            test.assertTrue(restored instanceof ElectricCompressorBlockEntity && restored != original, "deserialize LV BE");
            level.removeBlockEntity(pos);
            level.setBlockEntity(restored);
            test.assertTrue(original.isRemoved() && entity() == restored, "installed restored LV BE");
        }
    }
}
