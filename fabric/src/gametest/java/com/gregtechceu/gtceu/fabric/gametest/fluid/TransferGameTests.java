package com.gregtechceu.gtceu.fabric.gametest.fluid;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.TraitStorage;
import com.gregtechceu.gtceu.fabric.transfer.WholeMbMove;
import com.gregtechceu.gtceu.fabric.transfer.compat.FluidStack;
import com.gregtechceu.gtceu.fabric.transfer.compat.IFluidHandler.FluidAction;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

public final class TransferGameTests implements FabricGameTest {
    private static final long MB = 81;
    private static final long CAPACITY = FluidTestFixtures.NATIVE_CAPACITY;
    private static final FluidVariant WATER = FluidVariant.of(Fluids.WATER);
    private static final FluidVariant MARKED = FluidVariant.of(Fluids.WATER, DataComponentPatch.builder()
            .set(DataComponents.CUSTOM_NAME, Component.literal("F02 sample")).build());

    private record Pair(FluidTestFixtures.FixtureEntity entity, FluidTestFixtures.FixtureEntity neighbor,
                        Storage<FluidVariant> projected, Storage<FluidVariant> nativeStorage) {
        NotifiableFluidTank tank() { return entity.trait; }
    }

    private static Pair pair(GameTestHelper t) {
        var pos = new BlockPos(1, 1, 1);
        var adjacent = pos.east();
        t.setBlock(pos, FluidTestFixtures.block);
        t.setBlock(adjacent, FluidTestFixtures.block);
        var entity = (FluidTestFixtures.FixtureEntity) t.getBlockEntity(pos);
        var neighbor = (FluidTestFixtures.FixtureEntity) t.getBlockEntity(adjacent);
        var projected = FluidStorage.SIDED.find(t.getLevel(), t.absolutePos(pos), Direction.EAST);
        var nativeStorage = FluidStorage.SIDED.find(t.getLevel(), t.absolutePos(adjacent), Direction.WEST);
        t.assertTrue(projected == entity.projected && nativeStorage == neighbor.nativeTank,
                "opposite face lookups resolve independent adjacent block entities");
        return new Pair(entity, neighbor, projected, nativeStorage);
    }

    private static void qty(GameTestHelper t, long actual, long expected, String label) {
        t.assertTrue(actual == expected, label + ": expected " + expected + ", got " + actual);
    }

    private static void state(GameTestHelper t, NotifiableFluidTank tank, int... expected) {
        qty(t, tank.getTanks(), expected.length, "tank count");
        long total = 0;
        for (int slot = 0; slot < expected.length; slot++) {
            qty(t, tank.getFluidInTank(slot).getAmount(), expected[slot], "slot " + slot);
            total += expected[slot];
        }
        qty(t, (long) tank.getTotalContentAmount(), total, "trait total mB");
        t.assertTrue(tank.isEmpty() == (total == 0), "empty cache agrees with tank contents");
    }

    private static void effects(GameTestHelper t, Pair p, int trait, int nativeCount) {
        qty(t, p.entity.notifications, trait, "trait listener calls");
        qty(t, p.entity.dirtyCalls, trait, "block-entity dirty calls");
        qty(t, p.entity.syncRequests, trait, "fixture sync requests");
        qty(t, p.neighbor.nativeCommits, nativeCount, "native final commits");
    }

    private static void nativeState(GameTestHelper t, Pair p, long amount) {
        qty(t, p.neighbor.nativeTank.getAmount(), amount, "native droplets");
        t.assertTrue(p.neighbor.nativeTank.getResource().equals(MARKED), "exact native components");
    }

    private static void seed(GameTestHelper t, Pair p, long nativeDrops, long projectedDrops) {
        try (var tx = Transaction.openOuter()) {
            if (nativeDrops > 0) qty(t, p.nativeStorage.insert(MARKED, nativeDrops, tx), nativeDrops, "seed native");
            if (projectedDrops > 0) qty(t, p.projected.insert(MARKED, projectedDrops, tx), projectedDrops, "seed projected");
            tx.commit();
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void nestedCrossStorageRollback(GameTestHelper t) {
        var p = pair(t);
        seed(t, p, CAPACITY, 0);
        state(t, p.tank(), 0, 0, 0);
        try (var outer = Transaction.openOuter()) {
            try (var child = outer.openNested()) {
                qty(t, StorageUtil.move(p.nativeStorage, p.projected, MARKED::equals, Long.MAX_VALUE, child), 10 * MB, "forward");
                state(t, p.tank(), 4, 4, 2);
                nativeState(t, p, 80);
                effects(t, p, 0, 1);
                child.commit();
            }
            try (var child = outer.openNested()) {
                qty(t, StorageUtil.move(p.projected, p.nativeStorage, MARKED::equals, 5 * MB + 1, child), 5 * MB, "back across two views");
                state(t, p.tank(), 0, 3, 2);
                nativeState(t, p, 5 * MB + 80);
                effects(t, p, 0, 1);
            }
            state(t, p.tank(), 4, 4, 2);
            nativeState(t, p, 80);
        }
        state(t, p.tank(), 0, 0, 0);
        nativeState(t, p, CAPACITY);
        effects(t, p, 0, 1);
        t.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void finalCommitAndRemainders(GameTestHelper t) {
        var p = pair(t);
        seed(t, p, CAPACITY, 0);
        p.tank().addChangedListener(() -> {
            t.assertTrue(Transaction.getLifecycle() == Transaction.Lifecycle.OUTER_CLOSING, "listener runs at final commit");
            qty(t, p.neighbor.nativeTank.getAmount() + (long) p.tank().getTotalContentAmount() * MB,
                    CAPACITY, "listener sees both endpoints conserved");
        });
        try (var outer = Transaction.openOuter()) {
            try (var child = outer.openNested()) {
                qty(t, StorageUtil.move(p.nativeStorage, p.projected, MARKED::equals, Long.MAX_VALUE, child), 10 * MB, "forward");
                child.commit();
            }
            effects(t, p, 0, 1);
            outer.commit();
        }
        state(t, p.tank(), 4, 4, 2);
        nativeState(t, p, 80);
        for (var view : p.projected) t.assertTrue(view.getResource().equals(MARKED), "exact components in every slot");
        try (var tx = Transaction.openOuter()) {
            for (long limit : new long[] { 0, 1, 80 }) {
                qty(t, p.projected.insert(MARKED, limit, tx), 0, "no sub-mB insertion");
                qty(t, p.projected.extract(MARKED, limit, tx), 0, "no sub-mB extraction");
            }
            qty(t, StorageUtil.move(p.nativeStorage, p.projected, MARKED::equals, MB, tx), 0, "native remainder unclaimed");
            qty(t, StorageUtil.move(p.projected, p.nativeStorage, MARKED::equals, MB, tx), MB, "exactly 1 mB");
            qty(t, StorageUtil.move(p.projected, p.nativeStorage, MARKED::equals, 2 * MB + 80, tx), 2 * MB, "round fractional limit down");
            effects(t, p, 1, 2);
            tx.commit();
        }
        effects(t, p, 2, 3);
        state(t, p.tank(), 1, 4, 2);
        nativeState(t, p, 3 * MB + 80);
        t.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void partialCapacityBothDirections(GameTestHelper t) {
        var p = pair(t);
        seed(t, p, CAPACITY, 11 * MB);
        try (var tx = Transaction.openOuter()) {
            qty(t, StorageUtil.move(p.nativeStorage, p.projected, MARKED::equals, Long.MAX_VALUE, tx), MB, "only 1 mB fits the trait");
            qty(t, p.nativeStorage.extract(MARKED, 160, tx), 160, "make 241 droplets of native headroom");
            tx.commit();
        }
        long preRound = CAPACITY - 2 * MB - 79;
        try (var tx = Transaction.openOuter()) {
            qty(t, StorageUtil.move(p.projected, p.nativeStorage, MARKED::equals, Long.MAX_VALUE, tx), 0, "stock mover safely stalls");
            state(t, p.tank(), 4, 4, 4);
            nativeState(t, p, preRound);
            qty(t, WholeMbMove.move(p.projected, p.nativeStorage, MARKED::equals, Long.MAX_VALUE, tx), 2 * MB, "rounded mover succeeds");
            state(t, p.tank(), 2, 4, 4);
            nativeState(t, p, CAPACITY - 79);
            effects(t, p, 2, 2);
        }
        state(t, p.tank(), 4, 4, 4);
        nativeState(t, p, preRound);
        try (var tx = Transaction.openOuter()) {
            qty(t, WholeMbMove.move(p.projected, p.nativeStorage, MARKED::equals, Long.MAX_VALUE, tx), 2 * MB, "rounded commit");
            qty(t, WholeMbMove.move(p.projected, p.nativeStorage, MARKED::equals, Long.MAX_VALUE, tx), 0, "no rounding up");
            tx.commit();
        }
        state(t, p.tank(), 2, 4, 4);
        nativeState(t, p, CAPACITY - 79);
        effects(t, p, 3, 3);
        t.succeed();
    }

    private static void mutate(FluidStack stack) {
        stack.setAmount(0);
        stack.setComponents(DataComponentPatch.EMPTY);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void aliasesComponentsAndViews(GameTestHelper t) {
        var p = pair(t);
        var tank = p.tank();
        var input = new FluidStack(MARKED, 4);
        tank.setFluidInTank(1, input);
        mutate(input);
        mutate(tank.getFluidInTank(1));
        mutate((FluidStack) tank.getContents().getFirst());
        state(t, tank, 0, 4, 0);
        tank.setFilter(s -> {
            boolean accepted = s.variant().equals(MARKED);
            mutate(s);
            return accepted;
        });
        try (var outer = Transaction.openOuter()) {
            qty(t, p.projected.insert(WATER, MB, outer), 0, "filter checks exact components");
            qty(t, p.projected.extract(WATER, MB, outer), 0, "no extracting unmarked variant");
            qty(t, p.projected.insert(MARKED, 2 * MB, outer), 2 * MB, "validator cannot mutate insertion");
            try (var child = outer.openNested()) {
                qty(t, p.projected.extract(MARKED, 3 * MB, child), 3 * MB, "aggregate spans slots");
                state(t, tank, 0, 3, 0);
            }
            var views = p.projected.iterator();
            qty(t, views.next().extract(MARKED, Long.MAX_VALUE, outer), 2 * MB, "first view does not drain slot 2");
            qty(t, views.next().getAmount(), 4 * MB, "second view unchanged");
            try (var child = outer.openNested()) {
                var alternate = new TraitStorage(tank);
                qty(t, WholeMbMove.move(p.projected, alternate, MARKED::equals, MB, child), 0, "known aliases cannot move to themselves");
                qty(t, alternate.extract(MARKED, 4 * MB, child), 4 * MB, "independent adapter");
                child.commit();
            }
            state(t, tank, 0, 0, 0);
            effects(t, p, 1, 0);
        }
        state(t, tank, 0, 4, 0);
        qty(t, tank.drain(new FluidStack(MARKED, 2), FluidAction.SIMULATE).getAmount(), 2, "canonical simulated drain");
        mutate(tank.drain(new FluidStack(MARKED, 2), FluidAction.SIMULATE));
        state(t, tank, 0, 4, 0);
        mutate(tank.drain(new FluidStack(MARKED, 2), FluidAction.EXECUTE));
        state(t, tank, 0, 2, 0);
        t.assertTrue(tank.getFluidInTank(1).variant().equals(MARKED), "mutations to detached envelopes did not lose components");
        effects(t, p, 2, 0);
        t.succeed();
    }

    private static void rejected(GameTestHelper t, Class<? extends RuntimeException> type, Runnable op) {
        try {
            op.run();
        } catch (RuntimeException ex) {
            if (!type.isInstance(ex)) throw ex;
            return;
        }
        t.fail("expected " + type.getSimpleName());
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void boundsAndCapabilityPolicy(GameTestHelper t) {
        var in = new NotifiableFluidTank(2, 4, IO.NONE, IO.IN);
        var out = new NotifiableFluidTank(2, 4, IO.IN, IO.OUT);
        var input = new TraitStorage(in);
        var output = new TraitStorage(out);
        var none = new TraitStorage(new NotifiableFluidTank(1, 4, IO.NONE));
        out.setFluidInTank(0, new FluidStack(MARKED, 4));
        t.assertTrue(input.supportsInsertion() && !input.supportsExtraction(), "input direction");
        t.assertTrue(!output.supportsInsertion() && output.supportsExtraction(), "output direction");
        t.assertTrue(!none.supportsInsertion() && !none.supportsExtraction(), "disabled direction");
        try (var tx = Transaction.openOuter()) {
            qty(t, input.insert(MARKED, 6 * MB, tx), 4 * MB, "indexed trait uses one slot per exact variant");
            qty(t, input.insert(MARKED, MB, tx), 0, "same variant cannot spill");
            qty(t, input.insert(WATER, MB, tx), MB, "different components can occupy another slot");
            qty(t, input.extract(MARKED, MB, tx), 0, "input-only aggregate cannot drain");
            qty(t, input.iterator().next().extract(MARKED, MB, tx), 0, "input-only view cannot drain");
            qty(t, output.insert(WATER, MB, tx), 0, "output-only cannot insert");
            qty(t, output.extract(MARKED, MB, tx), MB, "output-only can drain");
            qty(t, none.insert(WATER, MB, tx), 0, "disabled cannot insert");
            rejected(t, IllegalArgumentException.class, () -> output.extract(MARKED, -1, tx));
            rejected(t, IllegalArgumentException.class, () -> input.insert(FluidVariant.blank(), 0, tx));
            rejected(t, IllegalStateException.class, () -> in.setFluidInTank(0, new FluidStack(WATER, 1)));
            rejected(t, IllegalStateException.class, () -> in.fill(new FluidStack(WATER, 1), FluidAction.EXECUTE));
            try (var child = tx.openNested()) {
                rejected(t, IllegalStateException.class, () -> input.insert(WATER, MB, tx));
            }
            tx.commit();
        }
        state(t, in, 4, 1);
        state(t, out, 3, 0);
        var leaf = new CustomFluidTank(4);
        rejected(t, IllegalArgumentException.class, () -> new NotifiableFluidTank(List.of(leaf, leaf), IO.IN));
        new NotifiableFluidTank(List.of(leaf), IO.IN);
        rejected(t, IllegalArgumentException.class, () -> new NotifiableFluidTank(List.of(leaf), IO.IN));
        var huge = new NotifiableFluidTank(2, Integer.MAX_VALUE, IO.BOTH);
        var storage = new TraitStorage(huge);
        long max = (long) Integer.MAX_VALUE * MB;
        var nativeTank = SingleFluidStorage.withFixedCapacity(max + 80, () -> {});
        try (var tx = Transaction.openOuter()) {
            qty(t, nativeTank.insert(MARKED, Long.MAX_VALUE, tx), max + 80, "native long amount");
            qty(t, StorageUtil.move(nativeTank, storage, MARKED::equals, Long.MAX_VALUE, tx), max, "max-int amount");
            qty(t, nativeTank.getAmount(), 80, "remainder survives huge move");
            qty(t, storage.insert(WATER, Long.MAX_VALUE, tx), max, "second max-int slot");
            qty(t, storage.extract(MARKED, Long.MAX_VALUE, tx), max, "large aggregate is exact and does not overflow");
            qty(t, storage.iterator().next().getCapacity(), max, "capacity uses long");
            state(t, huge, 0, Integer.MAX_VALUE);
        }
        state(t, huge, 0, 0);
        qty(t, nativeTank.getAmount(), 0, "large native rollback");
        t.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void adjacentTraitBridge(GameTestHelper t) {
        var p = pair(t);
        var tank = p.tank();
        var level = t.getLevel();
        var pos = p.entity.getBlockPos();
        long initialNative = CAPACITY - 2 * MB - 79;
        seed(t, p, initialNative, 6 * MB);
        qty(t, tank.exportToNearby(level, pos, Direction.EAST, WATER::equals, Long.MAX_VALUE), 0, "face push filter rejects patch");
        qty(t, tank.importFromNearby(level, pos, Direction.EAST, WATER::equals, Long.MAX_VALUE), 0, "face pull filter rejects patch");
        qty(t, tank.exportToNearby(level, pos, Direction.NORTH, MARKED::equals, Long.MAX_VALUE), 0, "no storage facing north");
        effects(t, p, 1, 1);
        qty(t, tank.exportToNearby(level, pos, Direction.EAST, MARKED::equals, Long.MAX_VALUE), 2, "push reports whole mB");
        state(t, tank, 2, 2, 0);
        nativeState(t, p, CAPACITY - 79);
        qty(t, tank.exportToNearby(level, pos, Direction.EAST, MARKED::equals, 1), 0, "79 droplets cannot fit 1 mB");
        effects(t, p, 2, 2);
        qty(t, tank.importFromNearby(level, pos, Direction.EAST, MARKED::equals, 3), 3, "pull respects mB limit");
        state(t, tank, 4, 3, 0);
        nativeState(t, p, initialNative - MB);
        effects(t, p, 3, 3);
        t.succeed();
    }
}
