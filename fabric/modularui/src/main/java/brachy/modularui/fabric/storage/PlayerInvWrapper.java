package brachy.modularui.fabric.storage;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Full vanilla player inventory: main/hotbar 0-35, armor 36-39, offhand 40. */
public class PlayerInvWrapper extends InvWrapper {
    public PlayerInvWrapper(Inventory inventory) {
        super(inventory);
    }

    public Inventory getInventoryPlayer() {
        return (Inventory) getInv();
    }

    static EquipmentSlot armorSlot(int containerSlot) {
        return switch (containerSlot) {
            case 36 -> EquipmentSlot.FEET;
            case 37 -> EquipmentSlot.LEGS;
            case 38 -> EquipmentSlot.CHEST;
            case 39 -> EquipmentSlot.HEAD;
            default -> null;
        };
    }

    static boolean canEquip(Inventory inventory, ItemStack stack, EquipmentSlot armorSlot) {
        return armorSlot == null || !stack.isEmpty() && inventory.player.getEquipmentSlotForItem(stack) == armorSlot;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return super.isItemValid(slot, stack) && canEquip(getInventoryPlayer(), stack, armorSlot(toContainerSlot(slot)));
    }

    @Override
    public int getSlotLimit(int slot) {
        return armorSlot(toContainerSlot(slot)) != null ? 1 : super.getSlotLimit(slot);
    }
}
