package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.port.transfer.ExternalTransfer;
import com.gregtechceu.gtceu.port.transfer.ExternalTransfer.Endpoint;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

final class ExternalTransferGameTests {

    private ExternalTransferGameTests() {}

    static void register(IEventBus bus) {
        ExternalTransferFixture.register(bus);
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "external_transfer"),
                ExternalTransferGameTests::externalTransfer)));
    }

    private static void externalTransfer(GameTestHelper test) {
        var from = new BlockPos(1, 2, 1);
        var to = from.east();
        var tank = to.south();
        var cache = from.south();
        test.setBlock(from, ExternalTransferFixture.BLOCK.get());
        test.setBlock(to, ExternalTransferFixture.BLOCK.get());
        test.setBlock(tank, TransferTankBlock.BLOCK.get());
        test.setBlock(cache, Blocks.AIR);
        checkMoves(test, test.absolutePos(from), test.absolutePos(to), test.absolutePos(tank));
        checkCache(test, cache);
        test.succeed();
    }

    private record Ports(Endpoint<ResourceHandler<ItemResource>> items,
                         Endpoint<ResourceHandler<FluidResource>> fluids, Endpoint<EnergyHandler> energy) {

        private static Ports at(GameTestHelper test, BlockPos pos, Direction face) {
            var level = test.getLevel();
            return new Ports(ExternalTransfer.items(level, pos, face, () -> true),
                    ExternalTransfer.fluids(level, pos, face, () -> true),
                    ExternalTransfer.energy(level, pos, face, () -> true));
        }
    }

    private static ExternalTransferFixture.Storage fixture(GameTestHelper test, BlockPos pos) {
        var be = test.getLevel().getBlockEntity(pos);
        test.assertTrue(be instanceof ExternalTransferFixture.Storage, "native test fixture missing at " + pos);
        return (ExternalTransferFixture.Storage) be;
    }

    private static void checkMoves(GameTestHelper test, BlockPos fromPos, BlockPos toPos, BlockPos tankPos) {
        var level = test.getLevel();
        var from = fixture(test, fromPos);
        var to = fixture(test, toPos);
        // Opposite faces on adjacent endpoints: both contexts are relative to the receiving block.
        to.face(Direction.WEST);
        var source = Ports.at(test, fromPos, Direction.EAST);
        var target = Ports.at(test, toPos, Direction.WEST);
        var wrongTarget = Ports.at(test, toPos, Direction.EAST);
        var wrongSource = Ports.at(test, fromPos, Direction.WEST);
        var stick = ItemResource.of(Items.STICK);
        var water = FluidResource.of(Fluids.WATER);
        test.assertTrue(source.items.get() == from.items && source.fluids.get() == from.fluids &&
                source.energy.get() == from.energy && target.items.get() == to.items &&
                target.fluids.get() == to.fluids && target.energy.get() == to.energy, "sided native fixture identities");

        try (var root = Transaction.openRoot()) {
            assertMoved(test, source, target, root, 0, 0, 0, "empty source");
            test.assertTrue(from.items.insert(stick, 16, root) == 16 && from.fluids.insert(water, 600, root) == 600 &&
                    from.energy.insert(60, root) == 60, "seed source");
            test.assertTrue(to.items.insert(stick, 64, root) == 64 && to.fluids.insert(water, 1000, root) == 1000 &&
                    to.energy.insert(100, root) == 100, "seed full target");
            root.commit();
        }
        try (var root = Transaction.openRoot()) {
            assertMoved(test, source, target, root, 0, 0, 0, "full target");
            test.assertTrue(to.items.extract(stick, 5, root) == 5 && to.fluids.extract(water, 200, root) == 200 &&
                    to.energy.extract(15, root) == 15, "make limited room in target");
            test.assertTrue(level.getCapability(Capabilities.Item.BLOCK, toPos, null) == to.items &&
                    level.getCapability(Capabilities.Fluid.BLOCK, toPos, null) == to.fluids &&
                    level.getCapability(Capabilities.Energy.BLOCK, toPos, null) == to.energy, "unsided trap active");
            test.assertTrue(wrongTarget.items.get() == null && wrongTarget.fluids.get() == null &&
                    wrongTarget.energy.get() == null,
                    "wrong face must not fall back to unsided capability");
            assertMoved(test, source, wrongTarget, root, 0, 0, 0, "wrong target face with room");
            assertMoved(test, wrongSource, target, root, 0, 0, 0, "wrong source face with contents");
            root.commit();
        }
        assertAmounts(test, from, 16, 600, 60, "source after no-op attempts");
        assertAmounts(test, to, 59, 800, 85, "target after no-op attempts");

        try (var root = Transaction.openRoot()) {
            try (var child = Transaction.open(root)) {
                assertMoved(test, source, target, child, 5, 200, 15, "child staged move (target limits)");
                assertAmounts(test, from, 11, 400, 45, "staged source");
                assertAmounts(test, to, 64, 1000, 100, "staged target");
            }
            assertAmounts(test, from, 16, 600, 60, "child cancel restores source");
            assertAmounts(test, to, 59, 800, 85, "child cancel restores target");
            try (var child = Transaction.open(root)) {
                assertMoved(test, source, target, child, 5, 200, 15, "retry after child cancel");
                child.commit();
            }
            assertAmounts(test, from, 11, 400, 45, "child commit visible to parent (source)");
            assertAmounts(test, to, 64, 1000, 100, "child commit visible to parent (target)");
        }
        assertAmounts(test, from, 16, 600, 60, "outer abort restores source");
        assertAmounts(test, to, 59, 800, 85, "outer abort restores target");

        checkAliases(test, source, from, tankPos, water);
        try (var root = Transaction.openRoot()) {
            assertMoved(test, source, target, 2, 50, 7, root, 2, 50, 7, "requested bounds");
            root.commit();
        }
        assertAmounts(test, from, 14, 550, 53, "committed source");
        assertAmounts(test, to, 61, 850, 92, "committed target");
        test.assertTrue(to.items.getResource(0).equals(stick) && to.fluids.getResource(0).equals(water),
                "moves preserve resource identity");
        checkConverter(test, source, target, from, to);
    }

    private static void checkAliases(GameTestHelper test, Ports source, ExternalTransferFixture.Storage from,
                                     BlockPos tankPos, FluidResource water) {
        // Different storage keys resolve to the identical native handler: test the reference guard too.
        var alias = new Ports(new Endpoint<>(new Object(), () -> from.items),
                new Endpoint<>(new Object(), () -> from.fluids), new Endpoint<>(new Object(), () -> from.energy));
        var level = test.getLevel();
        var inlet = ExternalTransfer.fluids(level, tankPos, Direction.UP, () -> true);
        var outlet = ExternalTransfer.fluids(level, tankPos, Direction.DOWN, () -> true);
        var in = Objects.requireNonNull(inlet.get());
        var out = Objects.requireNonNull(outlet.get());
        test.assertTrue(in != out, "same-position tank exposes different handler objects");
        try (var root = Transaction.openRoot()) {
            assertMoved(test, source, source, root, 0, 0, 0, "same endpoint");
            assertMoved(test, source, alias, root, 0, 0, 0, "native handler reference alias");
            test.assertTrue(in.insert(water, 400, root) == 400 &&
                    ExternalTransfer.move(outlet, inlet, 100, root) == 0 && out.getAmountAsInt(0) == 400,
                    "different faces are aliases of one block storage");
            root.commit();
        }
        assertAmounts(test, from, 16, 600, 60, "alias attempts cannot change storage");
    }

    private static void checkConverter(GameTestHelper test, Ports source, Ports target,
                                       ExternalTransferFixture.Storage from, ExternalTransferFixture.Storage to) {
        var retainedNormal = target.energy.get();
        to.useConverter();
        var retained = Objects.requireNonNull(target.energy.get());
        test.assertTrue(retained != retainedNormal && retained.getAmountAsInt() == 92 &&
                retained.getCapacityAsInt() == 100, "enabled converter exposes guarded storage");
        to.convertersEnabled(false);
        test.assertTrue(target.energy.get() == null, "disabled converter is absent from capability lookup");
        test.assertTrue(retained.getAmountAsLong() == 0 && retained.getCapacityAsLong() == 0,
                "previously issued FE handle hides its contents and capacity once disabled");
        try (var root = Transaction.openRoot()) {
            test.assertTrue(retained.insert(5, root) == 0 && retained.extract(5, root) == 0 &&
                    ExternalTransfer.moveEnergy(source.energy, target.energy, 5, root) == 0,
                    "disabled converter refuses both retained-handle and endpoint transfers");
            test.assertTrue(ExternalTransfer.move(source.items, target.items, 1, root) == 1 &&
                    ExternalTransfer.move(source.fluids, target.fluids, 1, root) == 1 &&
                    source.energy.get() == from.energy && from.energy.extract(1, root) == 1,
                    "switch does not disable item/fluid or ordinary FE");
            root.commit();
        }
        assertAmounts(test, from, 13, 549, 52, "ordinary source still operational");
        assertAmounts(test, to, 62, 851, 92, "disabled converter backing amount unchanged");
        to.convertersEnabled(true);
        test.assertTrue(target.energy.get() == retained, "cache refreshes after converter is re-enabled");
        try (var root = Transaction.openRoot()) {
            test.assertTrue(ExternalTransfer.moveEnergy(source.energy, target.energy, 5, root) == 5,
                    "re-enabled converter transfers FE");
            root.commit();
        }
        assertAmounts(test, from, 13, 549, 47, "source after converter transfer");
        assertAmounts(test, to, 62, 851, 97, "converter receives FE once re-enabled");
    }

    private static void checkCache(GameTestHelper test, BlockPos relative) {
        var level = test.getLevel();
        var pos = test.absolutePos(relative);
        var ownerValid = new AtomicBoolean(true);
        var east = ExternalTransfer.items(level, pos, Direction.EAST, ownerValid::get);
        var west = ExternalTransfer.items(level, pos, Direction.WEST, ownerValid::get);
        test.assertTrue(east.get() == null, "empty position produces a cache miss");

        test.setBlock(relative, ExternalTransferFixture.BLOCK.get());
        var original = fixture(test, pos);
        test.assertTrue(east.get() == original.items && west.get() == null, "placement invalidates cached miss");
        int queried = original.itemLookups;
        test.assertTrue(east.get() == original.items && west.get() == null && original.itemLookups == queried,
                "both presence and absence are genuinely cached");

        original.face(Direction.WEST);
        test.assertTrue(east.get() == null && west.get() == original.items,
                "direction change invalidates old hit and old miss");
        original.face(Direction.EAST);
        test.assertTrue(east.get() == original.items, "prime hit on the same face the replacement will expose");
        test.setBlock(relative, Blocks.AIR);
        test.assertTrue(east.get() == null, "removal invalidates old hit");
        test.setBlock(relative, ExternalTransferFixture.BLOCK.get());
        var replacement = fixture(test, pos);
        test.assertTrue(replacement != original && west.get() == null && east.get() == replacement.items &&
                east.get() != original.items, "same-position replacement returns new handler identity");
        ownerValid.set(false);
        level.invalidateCapabilities(pos);
        test.assertTrue(east.get() == null && west.get() == null, "invalid cache owner cannot keep using an old handle");
    }

    private static void assertMoved(GameTestHelper test, Ports source, Ports target, TransactionContext parent,
                                    int items, int fluid, int energy, String phase) {
        assertMoved(test, source, target, 64, 1000, 100, parent, items, fluid, energy, phase);
    }

    private static void assertMoved(GameTestHelper test, Ports source, Ports target, int maxItems, int maxFluid,
                                    int maxEnergy, TransactionContext parent, int items, int fluid, int energy,
                                    String phase) {
        test.assertTrue(ExternalTransfer.move(source.items, target.items, maxItems, parent) == items, phase + ": items");
        test.assertTrue(ExternalTransfer.move(source.fluids, target.fluids, maxFluid, parent) == fluid, phase + ": fluid");
        test.assertTrue(ExternalTransfer.moveEnergy(source.energy, target.energy, maxEnergy, parent) == energy,
                phase + ": FE");
    }

    private static void assertAmounts(GameTestHelper test, ExternalTransferFixture.Storage fixture, int items,
                                      int fluid, int energy, String phase) {
        test.assertTrue(fixture.items.getAmountAsInt(0) == items, phase + ": items");
        test.assertTrue(fixture.fluids.getAmountAsInt(0) == fluid, phase + ": fluid");
        test.assertTrue(fixture.energy.getAmountAsInt() == energy, phase + ": FE");
    }
}
