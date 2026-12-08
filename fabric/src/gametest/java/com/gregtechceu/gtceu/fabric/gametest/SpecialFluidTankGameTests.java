package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.LockableFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.ReservoirFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.TraitStorage;
import com.gregtechceu.gtceu.fabric.transfer.compat.CommitNotification;
import com.gregtechceu.gtceu.fabric.transfer.compat.FluidStack;
import com.gregtechceu.gtceu.fabric.transfer.compat.IFluidHandler.FluidAction;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class SpecialFluidTankGameTests implements FabricGameTest {

    private static final long MB = FluidConstants.BUCKET / 1000;
    private static final FluidVariant WATER = FluidVariant.of(Fluids.WATER);
    private static final FluidVariant MARKED_WATER = FluidVariant.of(Fluids.WATER, DataComponentPatch.builder()
            .set(DataComponents.CUSTOM_NAME, Component.literal("Locked water")).build());
    private static final FluidVariant LAVA = FluidVariant.of(Fluids.LAVA);

    @GameTest(template = EMPTY_STRUCTURE)
    public void lockedVariantAndNotifications(GameTestHelper helper) {
        var tank = new LockableFluidTank(2, 4, IO.BOTH);
        var effects = new AtomicInteger();
        var observedMarker = new AtomicReference<>(FluidStack.EMPTY);
        tank.addChangedListener(() -> {
            effects.incrementAndGet();
            observedMarker.set(tank.getLockedFluid());
        });
        var storage = new TraitStorage(tank);

        tank.setLocked(true);
        amount(helper, effects.get(), 0, "cannot toggle an empty tank into a lock without a variant");
        tank.setFluidInTank(1, new FluidStack(WATER, 3));
        effects.set(0);
        var marker = new FluidStack(MARKED_WATER, 999);
        tank.setLocked(true, marker);
        helper.assertTrue(!tank.isLocked(), "conflicting components in another slot must reject the lock");
        amount(helper, effects.get(), 0, "rejected lock must not publish");
        tank.setFluidInTank(1, FluidStack.EMPTY);
        effects.set(0);

        tank.setLocked(true, marker);
        amount(helper, effects.get(), 1, "lock change publishes once");
        amount(helper, observedMarker.get().getAmount(), 1, "listener sees the normalized marker immediately");
        marker.setComponents(DataComponentPatch.EMPTY);
        tank.getLockedFluid().setAmount(0);
        amount(helper, tank.getLockedFluid().getAmount(), 1, "lock marker is normalized and detached");
        helper.assertTrue(tank.getLockedFluid().variant().equals(MARKED_WATER), "marker keeps its components");
        tank.setLocked(true, new FluidStack(LAVA, 4));
        amount(helper, effects.get(), 1, "an unchanged toggle publishes nothing");

        try (var outer = Transaction.openOuter()) {
            amount(helper, storage.insert(WATER, 2 * MB, outer), 0, "plain water rejected by component lock");
            amount(helper, storage.insert(LAVA, 2 * MB, outer), 0, "different fluid rejected by lock");
            try (var inner = outer.openNested()) {
                amount(helper, storage.insert(MARKED_WATER, 2 * MB, inner), 2 * MB, "matching fluid inserted");
                inner.commit();
            }
            rejectsLegacyWrite(helper, () -> tank.setLocked(false), "lock edit during transfer");
            amount(helper, effects.get(), 1, "child commit must not notify");
        }
        helper.assertTrue(tank.isLocked() && tank.isEmpty(), "outer abort restores contents, not the preexisting lock");
        amount(helper, effects.get(), 1, "outer abort must not notify");
        try (var outer = Transaction.openOuter()) {
            amount(helper, storage.insert(MARKED_WATER, 2 * MB, outer), 2 * MB, "matching fluid accepted again");
            amount(helper, storage.insert(MARKED_WATER, MB, outer), MB, "second write in same tank accepted");
            outer.commit();
        }
        amount(helper, effects.get(), 2, "multiple committed changes publish once");
        tank.setLocked(false);
        amount(helper, effects.get(), 3, "unlock publishes once");
        try (var outer = Transaction.openOuter()) {
            amount(helper, storage.insert(LAVA, MB, outer), MB, "unlock restores acceptance in the empty second slot");
        }
        amount(helper, effects.get(), 3, "aborted insertion after unlock does not publish");
        tank.setLocked(true);
        helper.assertTrue(tank.isLocked(), "toggle uses the actual first-slot fluid");
        tank.setLockedFluid(new FluidStack(WATER, 1000));
        helper.assertTrue(!tank.isLocked(), "incompatible phantom edit clears the old lock");
        amount(helper, effects.get(), 5, "each effective phantom edit publishes once");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void reservoirTransactionAndRefill(GameTestHelper helper) {
        int full = ReservoirFluidTank.FLUID_AMOUNT;
        var water = new ReservoirFluidTank(full);
        var trait = water.trait();
        var storage = new TraitStorage(trait);
        var effects = new AtomicInteger();
        trait.addChangedListener(effects::incrementAndGet);
        var view = storage.iterator().next();
        helper.assertTrue(!storage.supportsInsertion() && storage.supportsExtraction(),
                "reservoir advertises drain-only despite the trait's BOTH capability direction");
        amount(helper, view.getAmount(), full * MB, "reservoir starts full; droplets do not narrow to int");

        try (var outer = Transaction.openOuter()) {
            amount(helper, storage.extract(WATER, 3 * MB, outer), 3 * MB, "drain the reservoir");
            try (var inner = outer.openNested()) {
                amount(helper, view.extract(WATER, 2 * MB, inner), 2 * MB, "same leaf via slot view");
            }
            amount(helper, view.getAmount(), (full - 3) * MB, "nested abort restores tentative amount");
            amount(helper, storage.insert(WATER, 3 * MB, outer), 0, "even water cannot be inserted into a partial reservoir");
            amount(helper, storage.extract(MARKED_WATER, MB, outer), 0, "wrong component variant cannot be extracted");
            rejectsLegacyWrite(helper, water::refillWater, "refill during transfer");
            amount(helper, effects.get(), 0, "reservoir defers notifications");
        }
        amount(helper, view.getAmount(), full * MB, "outer abort restores full reservoir");
        try (var outer = Transaction.openOuter()) {
            amount(helper, storage.extract(WATER, 3 * MB, outer), 3 * MB, "commit a drain");
            outer.commit();
        }
        amount(helper, effects.get(), 1, "committed drain notifies once");
        amount(helper, water.fill(new FluidStack(WATER, 3), FluidAction.EXECUTE), 0, "legacy external fill is also blocked");
        amount(helper, water.getFluidAmount(), full - 3, "drain actually reduces the buffer until refill");
        var registries = helper.getLevel().registryAccess();
        helper.assertTrue(water.serializeNBT(registries).isEmpty(), "transient contents are not saved");
        water.deserializeNBT(registries, new CustomFluidTank(new FluidStack(LAVA, 1)).serializeNBT(registries));
        amount(helper, water.getFluidAmount(), full - 3, "loading ignores transient contents");
        water.refillWater();
        water.refillWater();
        amount(helper, water.getFluidAmount(), full, "refill restores full buffer");
        amount(helper, effects.get(), 2, "refill only notifies when it changes the buffer");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void unsupportedLeafRejected(GameTestHelper helper) {
        // Stand-in for an unreviewed subclass. Real AE2 classes must never load in this profile.
        var unknown = new CustomFluidTank(10) {};
        var trait = new NotifiableFluidTank(List.of(unknown), IO.BOTH);
        helper.assertTrue(!unknown.supportsFabricTransactions(), "unreviewed leaf does not inherit opt-in");
        rejectsStorageBinding(helper, trait, "unknown leaf");
        rejectsStorageBinding(helper, new NotifiableFluidTank(1, 10, IO.BOTH) {}, "unknown trait override");
        var resource = new FluidStack(WATER, 1);
        var effects = new AtomicInteger();
        var listener = new CommitNotification(effects::incrementAndGet);
        try (var outer = Transaction.openOuter()) {
            rejectsLegacyWrite(helper, () -> unknown.fill(resource, FluidAction.EXECUTE, outer, listener),
                    "direct explicit dispatch on the unreviewed leaf");
            outer.commit();
        }
        amount(helper, unknown.getFluidAmount(), 0, "rejected leaf remains unchanged");
        amount(helper, effects.get(), 0, "rejected leaf triggers no listeners");
        helper.succeed();
    }

    private static void rejectsStorageBinding(GameTestHelper helper, NotifiableFluidTank trait, String label) {
        boolean rejected = false;
        try {
            new TraitStorage(trait);
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        helper.assertTrue(rejected, label + " must not be published as ordinary transactional fluid storage");
    }

    private static void rejectsLegacyWrite(GameTestHelper helper, Runnable mutation, String label) {
        boolean rejected = false;
        try {
            mutation.run();
        } catch (IllegalStateException expected) {
            rejected = true;
        }
        helper.assertTrue(rejected, label + " must be rejected");
    }

    private static void amount(GameTestHelper helper, long actual, long expected, String label) {
        helper.assertTrue(actual == expected, label + ": expected " + expected + ", got " + actual);
    }
}
