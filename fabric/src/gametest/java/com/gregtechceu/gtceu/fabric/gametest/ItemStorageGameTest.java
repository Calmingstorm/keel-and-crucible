package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.transfer.item.TransactionalItemStorage;
import com.gregtechceu.gtceu.fabric.transfer.item.TransactionalItemStorage.SideAccess;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class ItemStorageGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void sidedPolicies(GameTestHelper helper) {
        var northEnabled = new AtomicBoolean(true);
        var storage = new TransactionalItemStorage(4, slot -> slot == 1 ? 4 : 10,
                (slot, stack) -> {
                    if (slot == 3 || stack.is(Items.DIRT)) return false;
                    stack.setCount(1); // A predicate cannot mutate the quantity accepted.
                    return true;
                }, side -> {
                    if (side == null) return SideAccess.OUTPUT;
                    return switch (side) {
                        case NORTH -> northEnabled.get() ? new SideAccess(true, false,
                                (slot, stack) -> stack.is(Items.IRON_INGOT) || stack.is(Items.DIAMOND_SWORD),
                                (slot, stack) -> true) : null;
                        case SOUTH -> new SideAccess(false, true, (slot, stack) -> true,
                                (slot, stack) -> slot == 1 && stack.is(Items.IRON_INGOT) && stack.getCount() == 2);
                        default -> null;
                    };
                }, () -> {});

        var input = storage.storageFor(Direction.NORTH);
        var output = storage.storageFor(Direction.SOUTH);
        var unsided = storage.storageFor(null);
        var iron = ItemVariant.of(Items.IRON_INGOT);
        var sword = ItemVariant.of(Items.DIAMOND_SWORD);
        var gold = ItemVariant.of(Items.GOLD_INGOT);
        var named = new ItemStack(Items.IRON_INGOT, 3);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Own stack"));
        var namedIron = ItemVariant.of(named);

        helper.assertTrue(input != null && output != null && unsided != null &&
                storage.storageFor(Direction.WEST) == null, "Wrong sided capability visibility");
        helper.assertTrue(input.supportsInsertion() && !input.supportsExtraction() &&
                !output.supportsInsertion() && output.supportsExtraction() && !unsided.supportsInsertion(),
                "Wrong capability IO permissions");
        helper.assertTrue(TransactionalItemStorage.sharesBacking(input, output) &&
                TransactionalItemStorage.sharesBacking(storage, output.getSlot(1)) &&
                !TransactionalItemStorage.sharesBacking(storage, new TransactionalItemStorage(1, () -> {})) &&
                input.getSlot(1).getUnderlyingView() == output.getSlot(1).getUnderlyingView(),
                "Aliases did not identify their shared inventory and physical slot");

        try (var tx = Transaction.openOuter()) {
            storage.replaceStackInSlot(1, named, tx);
            named.setCount(1);
            named.remove(DataComponents.CUSTOM_NAME);
            helper.assertTrue(input.insert(namedIron, 1, tx) == 1 && storage.getStackInSlot(0).isEmpty(),
                    "Matching stack did not take priority over an empty slot");
            helper.assertTrue(input.getSlot(1).insert(iron, 1, tx) == 0,
                    "Different components matched in an occupied slot");
            helper.assertTrue(input.insert(gold, 1, tx) == 0 && storage.insert(ItemVariant.of(Items.DIRT), 1, tx) == 0,
                    "Inventory or cover input filter was bypassed");
            helper.assertTrue(storage.getSlot(3).insert(iron, 1, tx) == 0 &&
                    input.getSlot(0).insert(iron, Long.MAX_VALUE, tx) == 10 &&
                    input.getSlot(2).insert(sword, Long.MAX_VALUE, tx) == 1,
                    "Per-slot filter, slot cap or item stack limit was ignored");
            helper.assertTrue(input.getSlot(2).getCapacity() == 1 && output.getSlot(1).getAmount() == 4,
                    "Slot views report wrong capacity or contents");
            helper.assertTrue(input.getSlot(0).extract(iron, 1, tx) == 0 &&
                    input.iterator().next().extract(iron, 1, tx) == 0 &&
                    output.getSlot(0).extract(iron, 2, tx) == 0 && output.insert(iron, 1, tx) == 0 &&
                    output.getSlot(1).extract(namedIron, 1, tx) == 0 &&
                    output.extract(namedIron, 2, tx) == 2 && output.getSlot(1).getAmount() == 2,
                    "An iterator, direct slot or aggregate call bypassed directional/amount/slot policy");
            helper.assertTrue(unsided.getSlot(0).extract(iron, 1, tx) == 1 &&
                    unsided.getSlot(0).insert(iron, 1, tx) == 0, "Null-side view was not the capability view");
            helper.assertTrue(storage.extract(sword, 1, tx) == 1 && storage.getSlot(2).isResourceBlank(),
                    "An emptied slot retained its item variant");
            northEnabled.set(false);
            helper.assertTrue(storage.storageFor(Direction.NORTH) == null && !input.supportsInsertion() &&
                    input.getSlot(0).insert(iron, 1, tx) == 0,
                    "A retained slot reference bypassed a changed side policy");
            helper.assertTrue(storage.getSlot(0).insert(iron, 1, tx) == 1,
                    "Internal inventory operations were restricted by side policy");
            tx.commit();
        }
        var copy = storage.getStackInSlot(1);
        copy.setCount(1);
        copy.remove(DataComponents.CUSTOM_NAME);
        helper.assertTrue(storage.getStackInSlot(1).getCount() == 2 && namedIron.matches(storage.getStackInSlot(1)),
                "A caller could alter quantity or components through an ItemStack alias");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void transactionNotifications(GameTestHelper helper) {
        var notifications = new AtomicInteger();
        var syncUpdates = new ArrayList<List<Long>>();
        var owner = new ItemOwner(helper.absolutePos(BlockPos.ZERO), Blocks.BARREL.defaultBlockState());
        owner.setLevel(helper.getLevel());
        var storage = new TransactionalItemStorage(2, () -> {
            owner.setChanged();
            notifications.incrementAndGet();
            syncUpdates.add(owner.syncSnapshot());
        });
        owner.storage = storage;
        var east = storage.storageFor(Direction.EAST);
        var west = storage.storageFor(Direction.WEST);
        var iron = ItemVariant.of(Items.IRON_INGOT);
        long version = east.getVersion();

        try (var parent = Transaction.openOuter()) {
            try (var child = parent.openNested()) {
                helper.assertTrue(east.getSlot(0).insert(iron, 4, child) == 4, "Child insert failed");
                child.commit();
            }
            helper.assertTrue(west.getSlot(0).getAmount() == 4, "Side aliases diverged during a transaction");
            helper.assertTrue(notifications.get() == 0 && owner.dirties == 0 && syncUpdates.isEmpty(),
                    "Nested commit leaked durable effects");
        }
        helper.assertTrue(storage.getSlot(0).isResourceBlank() && east.getVersion() == version && owner.dirties == 0,
                "Outer abort did not restore state and suppress publication");

        try (var parent = Transaction.openOuter()) {
            helper.assertTrue(east.getSlot(0).insert(iron, 4, parent) == 4, "Parent insert failed");
            try (var child = parent.openNested()) {
                helper.assertTrue(west.getSlot(0).extract(iron, 3, child) == 3, "Child extract failed");
            }
            helper.assertTrue(east.getSlot(0).getAmount() == 4, "Nested abort lost the parent's state");
            try (var child = parent.openNested()) {
                helper.assertTrue(west.getSlot(1).insert(iron, 3, child) == 3, "Second slot insert failed");
                child.commit();
            }
            helper.assertTrue(notifications.get() == 0 && owner.dirties == 0 && syncUpdates.isEmpty(),
                    "Callbacks escaped before the outer transaction closed");
            parent.commit();
        }
        helper.assertTrue(notifications.get() == 1 && owner.dirties == 1 && syncUpdates.equals(List.of(List.of(4L, 3L))),
                "Multi-slot outer commit should publish once with settled contents");
        long committed = storage.getVersion();
        helper.assertTrue(committed != version && east.getVersion() == committed && west.getVersion() == committed,
                "Slot changes were not visible via the version of each alias");

        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(storage.insert(iron, 0, tx) == 0 &&
                    storage.extract(ItemVariant.of(Items.DIRT), Long.MAX_VALUE, tx) == 0,
                    "A zero or absent transfer reported success");
            storage.replaceStackInSlot(0, storage.getStackInSlot(0), tx);
            tx.commit();
        }
        helper.assertTrue(notifications.get() == 1 && storage.getVersion() == committed,
                "No-op operations published a change");

        var registries = helper.getLevel().registryAccess();
        var persisted = storage.serializeNBT(registries);
        var loaded = new TransactionalItemStorage(1, notifications::incrementAndGet);
        loaded.deserializeNBT(registries, persisted);
        helper.assertTrue(loaded.getSlotCount() == 1 && loaded.getSlot(0).getAmount() == 4 &&
                iron.equals(loaded.getSlot(0).getResource()) && notifications.get() == 1,
                "Canonical NBT round-trip resized the inventory, lost contents or published on load");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void containerRemainder(GameTestHelper helper) {
        var callbacks = new AtomicInteger();
        var storage = new TransactionalItemStorage(1, callbacks::incrementAndGet);
        var full = ItemVariant.of(Items.WATER_BUCKET);
        var empty = ItemVariant.of(Items.BUCKET);
        var water = FluidVariant.of(Fluids.WATER);

        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(storage.insert(full, 1, tx) == 1, "Could not seed the full bucket");
            tx.commit();
        }
        var context = ContainerItemContext.ofSingleSlot(storage.getSlot(0));
        var fullBucket = context.find(FluidStorage.ITEM);
        helper.assertTrue(fullBucket != null, "Vanilla water bucket has no Fabric item lookup");
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(fullBucket.extract(water, FluidConstants.BUCKET, tx) == FluidConstants.BUCKET &&
                    context.getItemVariant().equals(empty) && callbacks.get() == 1,
                    "Bucket extraction did not exchange the item and stage its remainder");
        }
        helper.assertTrue(context.getItemVariant().equals(full) && context.getAmount() == 1 && callbacks.get() == 1,
                "Abort lost the full bucket or published a false change");
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(fullBucket.extract(water, FluidConstants.BUCKET, tx) == FluidConstants.BUCKET,
                    "Could not move fluid for a committed item exchange");
            tx.commit();
        }
        helper.assertTrue(context.getItemVariant().equals(empty) && context.getAmount() == 1 && callbacks.get() == 2,
                "A successful exchange lost or duplicated the remainder");

        var rejecting = new TransactionalItemStorage(1, slot -> 64, (slot, stack) -> stack.is(Items.WATER_BUCKET),
                side -> SideAccess.BOTH, callbacks::incrementAndGet);
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(rejecting.insert(full, 1, tx) == 1, "Could not seed the filtered slot");
            tx.commit();
        }
        var filteredSlot = ContainerItemContext.ofSingleSlot(rejecting.getSlot(0));
        var filteredBucket = filteredSlot.find(FluidStorage.ITEM);
        helper.assertTrue(filteredBucket != null, "Filtered full bucket has no Fabric item lookup");
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(filteredBucket.extract(water, FluidConstants.BUCKET, tx) == 0,
                    "Fluid was extracted despite no room for the empty bucket");
            tx.commit();
        }
        helper.assertTrue(filteredSlot.getItemVariant().equals(full) && filteredSlot.getAmount() == 1 &&
                callbacks.get() == 3, "A rejected remainder lost the source bucket or published a false change");
        helper.succeed();
    }

    /** Real dirty call, instrumented sync observation. F08 will provide the machine sync owner. */
    private static final class ItemOwner extends BarrelBlockEntity {

        private int dirties;
        private TransactionalItemStorage storage;

        private ItemOwner(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            dirties++;
        }

        private List<Long> syncSnapshot() {
            return List.of(storage.getSlot(0).getAmount(), storage.getSlot(1).getAmount());
        }
    }
}
