package brachy.modularui.fabric.storage;

import net.minecraft.world.item.ItemStack;

/** The indexed item storage operations used by the projected ModularUI sources. */
public interface IItemHandler {
    int getSlots();

    /** Callers other than the owning menu must not mutate the returned stack. */
    ItemStack getStackInSlot(int slot);

    /** Returns the remainder without mutating the supplied stack. */
    ItemStack insertItem(int slot, ItemStack stack, boolean simulate);

    ItemStack extractItem(int slot, int amount, boolean simulate);

    int getSlotLimit(int slot);

    /** Tests the slot's item filter, not its currently available space. */
    boolean isItemValid(int slot, ItemStack stack);

    /** Called when the menu changes the count of an existing stack in place. */
    default void onSlotChanged(int slot) {}
}
