package brachy.modularui.fabric.storage;

import java.util.Objects;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** An indexed view of a vanilla container. It does not copy or mirror the inventory. */
public class InvWrapper implements IItemHandlerModifiable {
    private final Container inventory;
    private final int firstSlot;
    private final int slots;

    public InvWrapper(Container inventory) {
        this(inventory, 0, inventory.getContainerSize());
    }

    protected InvWrapper(Container inventory, int firstSlot, int slots) {
        this.inventory = Objects.requireNonNull(inventory);
        Objects.checkFromIndexSize(firstSlot, slots, inventory.getContainerSize());
        this.firstSlot = firstSlot;
        this.slots = slots;
    }

    public Container getInv() {
        return inventory;
    }

    /** Converts a handler-local index into the slot index vanilla uses in the backing container. */
    public int toContainerSlot(int slot) {
        return firstSlot + Objects.checkIndex(slot, slots);
    }

    @Override
    public int getSlots() {
        return slots;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return inventory.getItem(toContainerSlot(slot));
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        inventory.setItem(toContainerSlot(slot), stack.isEmpty() ? ItemStack.EMPTY : stack);
        inventory.setChanged();
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack stored = getStackInSlot(slot);
        if (stack.isEmpty() || !isItemValid(slot, stack)) return stack;
        if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, stack)) return stack;

        int room = Math.min(getSlotLimit(slot), inventory.getMaxStackSize(stack)) - stored.getCount();
        if (room <= 0) return stack;
        int inserted = Math.min(room, stack.getCount());
        if (!simulate) {
            setStackInSlot(slot, stack.copyWithCount(stored.getCount() + inserted));
        }
        return inserted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - inserted);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        int containerSlot = toContainerSlot(slot);
        if (amount <= 0) return ItemStack.EMPTY;
        ItemStack stack = inventory.getItem(containerSlot);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (simulate) return stack.copyWithCount(Math.min(amount, stack.getCount()));

        ItemStack removed = inventory.removeItem(containerSlot, amount);
        if (!removed.isEmpty()) inventory.setChanged();
        return removed;
    }

    @Override
    public int getSlotLimit(int slot) {
        toContainerSlot(slot);
        return inventory.getMaxStackSize();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return inventory.canPlaceItem(toContainerSlot(slot), stack);
    }

    @Override
    public void onSlotChanged(int slot) {
        toContainerSlot(slot);
        inventory.setChanged();
    }
}
