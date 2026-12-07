package brachy.modularui.fabric.storage;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Local armor indices 0-3 map to vanilla feet, legs, chest, head. */
public class PlayerArmorInvWrapper extends InvWrapper {
    public PlayerArmorInvWrapper(Inventory inventory) {
        super(inventory, Inventory.INVENTORY_SIZE, Inventory.SLOT_OFFHAND - Inventory.INVENTORY_SIZE);
    }

    public Inventory getInventoryPlayer() {
        return (Inventory) getInv();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return super.isItemValid(slot, stack) && PlayerInvWrapper.canEquip(getInventoryPlayer(), stack,
                PlayerInvWrapper.armorSlot(toContainerSlot(slot)));
    }

    @Override
    public int getSlotLimit(int slot) {
        toContainerSlot(slot);
        return 1;
    }
}
