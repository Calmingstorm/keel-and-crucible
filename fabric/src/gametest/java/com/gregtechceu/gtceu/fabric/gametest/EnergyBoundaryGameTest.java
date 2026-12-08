package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlock;
import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlockEntity;
import com.gregtechceu.gtceu.fabric.energy.FabricEnergyCompat;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;
import com.gregtechceu.gtceu.fabric.registry.FabricEnergyConverters;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

import java.util.Map;
import java.util.WeakHashMap;

/** Fabric ports of main's ConverterSwitchTest and EnergyBoundaryTest. Sources/dynamo/load are test-only. */
public final class EnergyBoundaryGameTest implements FabricGameTest, ModInitializer {

    private static final BlockPos LEFT = new BlockPos(1, 1, 1);
    private static final BlockPos MIDDLE = new BlockPos(2, 1, 1);
    private static final BlockPos RIGHT = new BlockPos(3, 1, 1);
    private static final long LV = EnergyConverterBlockEntity.VOLTAGE;
    private static final Map<BlockEntity, EnergyStorage> FE = new WeakHashMap<>();
    private static final Map<BlockEntity, FabricEuStorage> EU = new WeakHashMap<>();

    @Override
    public void onInitialize() {
        EnergyStorage.SIDED.registerForBlocks((world, pos, state, entity, side) -> FE.get(entity), Blocks.BARREL);
        FabricEuStorage.SIDED.registerForBlocks((world, pos, state, entity, side) -> EU.get(entity), Blocks.BARREL);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabricEnergyBoundary")
    public void switchedOffConverterMovesNoEnergy(GameTestHelper h) {
        withSettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            for (boolean feToEu : new boolean[] {true, false}) {
                settings.enableFEConverters = true;
                var converter = converter(h, feToEu);
                var rear = east(h).getOpposite();
                var eu = FabricEuStorage.SIDED.find(h.getLevel(), h.absolutePos(MIDDLE), feToEu ? east(h) : rear);
                var fe = EnergyStorage.SIDED.find(h.getLevel(), h.absolutePos(MIDDLE), feToEu ? rear : east(h));
                h.assertTrue(eu != null && fe != null, "Enabled converter did not expose its sided ports");
                settings.enableFEConverters = false;
                for (Direction side : Direction.values()) {
                    h.assertTrue(FabricEuStorage.SIDED.find(h.getLevel(), h.absolutePos(MIDDLE), side) == null,
                            "Disabled converter exposes EU on " + side);
                    h.assertTrue(EnergyStorage.SIDED.find(h.getLevel(), h.absolutePos(MIDDLE), side) == null,
                            "Disabled converter exposes FE on " + side);
                }
                try (var tx = Transaction.openOuter()) {
                    eq(h, eu.insert(LV, 1, tx), 0, "Insertion via disabled cached EU view");
                    h.assertFalse(fe.supportsInsertion(), "Disabled cached FE view accepts power");
                    eq(h, fe.insert(1000, tx), 0, "Insertion via disabled cached FE view");
                    tx.commit();
                }
                eq(h, converter.storedEu(), 0, "Disabled converter buffer");
                settings.enableFEConverters = true;
                try (var tx = Transaction.openOuter()) {
                    if (feToEu) eq(h, fe.insert(FabricEnergyCompat.ratio(true), tx),
                            FabricEnergyCompat.ratio(true), "FE admitted after re-enable");
                    else eq(h, eu.insert(LV, 1, tx), 1, "EU admitted after re-enable");
                    // Leave the shared fixture empty for the other mode.
                }
            }
        });
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabricEnergyBoundary")
    public void feSourceCannotPowerLvWithoutConverter(GameTestHelper h) {
        withSettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            long packet = LV * FabricEnergyCompat.ratio(true);
            var source = fe(h, LEFT, packet, 0, packet, packet);
            var directLoad = eu(h, MIDDLE);
            pushFe(h, LEFT, packet);
            eq(h, directLoad.amount, 0, "EU in directly adjacent LV load");
            eq(h, source.amount, packet, "FE retained by adjacent source");

            var load = eu(h, RIGHT);
            var converter = converter(h, true);
            pushFe(h, LEFT, packet);
            converter.serverTick();
            eq(h, converter.storedEu(), 0, "Disabled FE-to-EU converter buffer");
            eq(h, load.amount, 0, "EU behind disabled converter");
            eq(h, source.amount, packet, "FE retained when converter disabled");

            settings.enableFEConverters = true;
            pushFe(h, LEFT, packet);
            converter.serverTick();
            eq(h, source.amount, 0, "FE remaining in successful source");
            eq(h, load.amount, LV, "EU delivered to LV load");
            eq(h, converter.storedEu(), 0, "EU not duplicated in converter");
        });
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabricEnergyBoundary")
    public void gtPowerOnlyFeedsAdjacentFeSinkWithNativeBridge(GameTestHelper h) {
        withSettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var side = east(h).getOpposite();
            long packet = LV * FabricEnergyCompat.ratio(false);
            var sink = fe(h, MIDDLE, packet, packet, 0, 0);
            var pos = h.absolutePos(MIDDLE);
            var source = new EuFixture(LV);
            pushEu(source, FabricEnergyCompat.findEuInput(h.getLevel(), pos, side));
            eq(h, sink.amount, 0, "FE with both settings off");
            eq(h, source.amount, LV, "EU with both settings off");

            settings.nativeEUToFE = true;
            var bridge = FabricEnergyCompat.findEuInput(h.getLevel(), pos, side);
            h.assertTrue(bridge != null, "Enabled native conversion did not expose the bridge");
            h.assertTrue(FabricEuStorage.SIDED.find(h.getLevel(), pos, side) == null,
                    "Raw native lookup exposes a Team Reborn sink");
            settings.nativeEUToFE = false;
            h.assertTrue(FabricEnergyCompat.findEuInput(h.getLevel(), pos, side) == null,
                    "Disabled native conversion exposes the bridge");
            pushEu(source, bridge);
            eq(h, sink.amount, 0, "FE after stale bridge was used");
            eq(h, source.amount, LV, "EU after stale bridge was used");

            settings.nativeEUToFE = true;
            pushEu(source, bridge);
            eq(h, sink.amount, packet, "FE delivered to enabled adjacent sink");
            eq(h, source.amount, 0, "EU remaining after delivery");
            h.setBlock(MIDDLE, Blocks.STONE);
            var replacement = fe(h, MIDDLE, packet, packet, 0, 0);
            pushEu(new EuFixture(LV), bridge);
            eq(h, replacement.amount, 0, "Stale bridge must not move power to replacement");
        });
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabricEnergyBoundary")
    public void explicitConverterCanPowerFeSinkWithoutNativeBridge(GameTestHelper h) {
        withSettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            long packet = LV * FabricEnergyCompat.ratio(false);
            var sink = fe(h, RIGHT, packet, packet, 0, 0);
            var converter = converter(h, false);
            var at = h.absolutePos(MIDDLE);
            var side = east(h).getOpposite();
            settings.enableFEConverters = true;
            var input = FabricEnergyCompat.findEuInput(h.getLevel(), at, side);
            h.assertTrue(input != null, "Enabled converter offers no EU input");
            var source = new EuFixture(LV);
            settings.enableFEConverters = false;
            var regs = h.getLevel().registryAccess();
            var saved = converter.saveWithoutMetadata(regs);
            saved.putLong("Energy", LV);
            converter.loadWithComponents(saved, regs); // Energy saved before disable.
            pushEu(source, FabricEnergyCompat.findEuInput(h.getLevel(), at, side));
            pushEu(source, input);
            converter.serverTick();
            eq(h, sink.amount, 0, "FE behind disabled converter");
            eq(h, converter.storedEu(), LV, "EU in disabled converter");
            eq(h, source.amount, LV, "EU retained by dynamo fixture");

            settings.enableFEConverters = true;
            saved.putLong("Energy", 0);
            converter.loadWithComponents(saved, regs);
            pushEu(source, FabricEnergyCompat.findEuInput(h.getLevel(), at, side));
            eq(h, converter.storedEu(), LV, "EU delivered to enabled converter");
            eq(h, source.amount, 0, "EU consumed from the dynamo fixture");
            converter.serverTick();
            eq(h, sink.amount, packet, "FE delivered from enabled converter");
            eq(h, converter.storedEu(), 0, "EU remaining after enabled converter runs");
        });
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabricEnergyBoundary")
    public void removesNoPartialPacketAndRollsBackBothSides(GameTestHelper h) {
        withSettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            settings.nativeEUToFE = true;
            long packet = LV * FabricEnergyCompat.ratio(false);
            var partial = fe(h, MIDDLE, packet - 1, packet - 1, 0, 0);
            var bridge = FabricEnergyCompat.findEuInput(h.getLevel(), h.absolutePos(MIDDLE), east(h).getOpposite());
            var source = new EuFixture(LV);
            pushEu(source, bridge);
            eq(h, partial.amount, 0, "Bridge did not commit a fractional packet");
            eq(h, source.amount, LV, "Bridge did not consume an unadmitted packet");

            var sink = fe(h, MIDDLE, packet + 1, packet + 1, 0, 0);
            try (var tx = Transaction.openOuter()) {
                eq(h, bridge.insert(Long.MAX_VALUE, 1, tx), 0, "Overflowing EU packet is rejected");
                eq(h, bridge.insert(LV, Long.MAX_VALUE, tx), 1, "Only one amp fits");
                eq(h, sink.amount, packet, "Exactly one packet staged");
            }
            eq(h, sink.amount, 0, "FE restored on outer rollback");

            settings.enableFEConverters = true;
            var converter = converter(h, false);
            var eu = FabricEuStorage.SIDED.find(h.getLevel(), h.absolutePos(MIDDLE), east(h).getOpposite());
            try (var tx = Transaction.openOuter()) {
                eq(h, eu.insert(LV + 1, 1, tx), 0, "Converter rejects overvoltage");
                eq(h, eu.insert(LV, 4, tx), 1, "Converter per-tick amp limit");
                eq(h, eu.insert(LV, 1, tx), 0, "Converter shares input amp budget");
            }
            eq(h, converter.storedEu(), 0, "EU restored on outer rollback");
            try (var tx = Transaction.openOuter()) {
                eq(h, eu.insert(LV, 1, tx), 1, "Amp budget restored on outer rollback");
                tx.commit();
            }
            eq(h, converter.storedEu(), LV, "Committed EU buffer");
            var copy = new EnergyConverterBlockEntity(h.absolutePos(MIDDLE), converter.getBlockState());
            copy.loadWithComponents(converter.saveWithoutMetadata(h.getLevel().registryAccess()),
                    h.getLevel().registryAccess());
            eq(h, copy.storedEu(), LV, "Saved EU buffer");
        });
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fabricEnergyBoundary")
    public void feInputRoundsDownAndCachedModesTrackTheBlock(GameTestHelper h) {
        withSettings(() -> {
            ConfigHolder.INSTANCE.compat.energy.enableFEConverters = true;
            var converter = converter(h, true);
            var side = east(h).getOpposite();
            var pos = h.absolutePos(MIDDLE);
            var fe = EnergyStorage.SIDED.find(h.getLevel(), pos, side);
            int ratio = FabricEnergyCompat.ratio(true);
            try (var tx = Transaction.openOuter()) {
                eq(h, fe.insert(ratio - 1, tx), 0, "Cannot admit less than 1 EU");
                eq(h, fe.insert(2L * ratio - 1, tx), ratio, "FE remainder retained by source");
                eq(h, fe.insert(Long.MAX_VALUE, tx), (EnergyConverterBlockEntity.CAPACITY - 1) * ratio,
                        "FE insertion capped by EU buffer");
                eq(h, fe.insert(ratio, tx), 0, "Full converter rejects insertion");
            }
            eq(h, converter.storedEu(), 0, "Full FE insertion was rolled back");
            converter(h, false);
            try (var tx = Transaction.openOuter()) {
                h.assertFalse(fe.supportsInsertion(), "Cached FE view retains old mode");
                eq(h, fe.insert(ratio, tx), 0, "Cached FE view ignores mode switch");
            }
        });
        h.succeed();
    }

    private static void withSettings(Runnable body) {
        var energy = ConfigHolder.INSTANCE.compat.energy;
        boolean converters = energy.enableFEConverters, bridge = energy.nativeEUToFE;
        int feIn = energy.feToEuRatio, feOut = energy.euToFeRatio;
        try {
            energy.enableFEConverters = false;
            energy.nativeEUToFE = false;
            energy.feToEuRatio = 4;
            energy.euToFeRatio = 5;
            body.run(); // No async work observes the temporary global settings.
        } finally {
            energy.enableFEConverters = converters;
            energy.nativeEUToFE = bridge;
            energy.feToEuRatio = feIn;
            energy.euToFeRatio = feOut;
        }
    }

    private static Direction east(GameTestHelper h) {
        return h.getTestRotation().rotate(Direction.EAST);
    }

    private static void eq(GameTestHelper h, long actual, long expected, String label) {
        h.assertValueEqual(actual, expected, label);
    }

    private static EnergyConverterBlockEntity converter(GameTestHelper h, boolean feToEu) {
        h.setBlock(MIDDLE, FabricEnergyConverters.BLOCK.get().defaultBlockState()
                .setValue(EnergyConverterBlock.FACING, east(h)).setValue(EnergyConverterBlock.FE_TO_EU, feToEu));
        return h.getBlockEntity(MIDDLE);
    }

    private static SimpleEnergyStorage fe(GameTestHelper h, BlockPos p, long capacity, long in, long out, long amount) {
        h.setBlock(p, Blocks.BARREL);
        var fixture = new SimpleEnergyStorage(capacity, in, out);
        fixture.amount = amount;
        FE.put(h.getBlockEntity(p), fixture);
        return fixture;
    }

    private static EuFixture eu(GameTestHelper h, BlockPos p) {
        h.setBlock(p, Blocks.BARREL);
        var fixture = new EuFixture(0);
        EU.put(h.getBlockEntity(p), fixture);
        return fixture;
    }

    private static void pushFe(GameTestHelper h, BlockPos at, long limit) {
        var world = h.getLevel();
        var pos = h.absolutePos(at);
        var side = east(h);
        var source = EnergyStorage.SIDED.find(world, pos, side);
        var sink = EnergyStorage.SIDED.find(world, pos.relative(side), side.getOpposite());
        if (source == null || sink == null) return;
        try (var tx = Transaction.openOuter()) {
            long offered = Math.min(source.getAmount(), limit);
            long inserted = sink.insert(offered, tx);
            if (source.extract(inserted, tx) == inserted) tx.commit();
        }
    }

    private static void pushEu(EuFixture source, FabricEuStorage sink) {
        if (sink == null) return;
        try (var tx = Transaction.openOuter()) {
            if (source.extract(LV, 1, tx) == 1 && sink.insert(LV, 1, tx) == 1) tx.commit();
        }
    }

    private static final class EuFixture extends SnapshotParticipant<Long> implements FabricEuStorage {
        private long amount;

        private EuFixture(long amount) { this.amount = amount; }

        @Override
        public long insert(long voltage, long amps, TransactionContext tx) {
            if (voltage <= 0 || voltage > LV || amps < 1 || amount > 2048 - voltage) return 0;
            updateSnapshots(tx);
            amount += voltage;
            return 1;
        }

        @Override
        public long extract(long voltage, long amps, TransactionContext tx) {
            if (voltage <= 0 || voltage > amount || amps < 1) return 0;
            updateSnapshots(tx);
            amount -= voltage;
            return 1;
        }

        @Override
        protected Long createSnapshot() { return amount; }

        @Override
        protected void readSnapshot(Long snapshot) { amount = snapshot; }
    }
}
