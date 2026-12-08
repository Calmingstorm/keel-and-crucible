package com.gregtechceu.gtceu.fabric.menu;

import com.gregtechceu.gtceu.fabric.transfer.item.TransactionalItemStorage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.item.ItemStack;

import brachy.modularui.fabric.storage.IItemHandlerModifiable;

/** Bridges one machine slot into ModularUI without exposing the Transfer snapshot's mutable stack. */
public final class TransactionalMenuSlot implements IItemHandlerModifiable {

    private final TransactionalItemStorage inventory;
    private final SingleSlotStorage<ItemVariant> storage;
    private final int index;
    private final boolean insertAllowed;
    private long viewedVersion = -1;
    private ItemStack viewedStack = ItemStack.EMPTY;

    public TransactionalMenuSlot(TransactionalItemStorage inventory, int index, boolean insertAllowed) {
        this.inventory = inventory;
        this.storage = inventory.getSlot(index);
        this.index = index;
        this.insertAllowed = insertAllowed;
    }

    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        checkSlot(slot);
        refreshView();
        return viewedStack;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!isItemValid(slot, stack)) return stack;
        try (var tx = Transaction.openOuter()) {
            int inserted = (int) storage.insert(ItemVariant.of(stack), stack.getCount(), tx);
            if (!simulate) tx.commit();
            return stack.copyWithCount(stack.getCount() - inserted);
        }
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        checkSlot(slot);
        if (amount <= 0 || storage.isResourceBlank()) return ItemStack.EMPTY;
        try (var tx = Transaction.openOuter()) {
            ItemVariant resource = storage.getResource();
            int extracted = (int) storage.extract(resource, amount, tx);
            if (!simulate) tx.commit();
            return extracted == 0 ? ItemStack.EMPTY : resource.toStack(extracted);
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        checkSlot(slot);
        return inventory.getSlotLimit(index);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        checkSlot(slot);
        return insertAllowed && !stack.isEmpty();
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        checkSlot(slot);
        try (var tx = Transaction.openOuter()) {
            inventory.replaceStackInSlot(index, stack, tx);
            tx.commit();
        }
        viewedVersion = -1;
    }

    @Override
    public void onSlotChanged(int slot) {
        // Some vanilla clicks adjust the viewed stack in place, then call setChanged(). Do not write back
        // that view if a machine or another viewer has committed since it was read.
        checkSlot(slot);
        if (viewedVersion == inventory.getVersion()) setStackInSlot(slot, viewedStack);
    }

    private void refreshView() {
        long currentVersion = inventory.getVersion();
        if (viewedVersion != currentVersion) {
            viewedStack = inventory.getStackInSlot(index);
            viewedVersion = currentVersion;
        }
    }

    private static void checkSlot(int slot) {
        if (slot != 0) throw new IndexOutOfBoundsException(slot);
    }
}
