package brachy.modularui.fabric.storage;

import net.minecraft.world.item.ItemStack;

public interface IItemHandlerModifiable extends IItemHandler {
    /** Direct replacement, including synchronization and crafting output, not an insertion attempt. */
    void setStackInSlot(int slot, ItemStack stack);
}
