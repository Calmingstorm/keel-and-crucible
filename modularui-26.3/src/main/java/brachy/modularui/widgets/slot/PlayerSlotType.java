package brachy.modularui.widgets.slot;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public enum PlayerSlotType {

    HOTBAR,
    MAIN_INVENTORY,
    OFFHAND,
    ARMOR;

    public static PlayerSlotType getPlayerSlotType(Slot slot) {
        int index = slot.getSlotIndex();
        if (!(slot.container instanceof Inventory) || index < 0 || index > Inventory.SLOT_OFFHAND) return null;
        if (Inventory.isHotbarSlot(index)) return HOTBAR;
        if (index < Inventory.INVENTORY_SIZE) return MAIN_INVENTORY;
        if (index < Inventory.SLOT_OFFHAND) return ARMOR;
        return OFFHAND;
    }
}
