package brachy.modularui.fabric.storage;

import net.minecraft.world.entity.player.Inventory;

public class PlayerMainInvWrapper extends InvWrapper {
    public PlayerMainInvWrapper(Inventory inventory) {
        super(inventory, 0, Inventory.INVENTORY_SIZE);
    }

    public Inventory getInventoryPlayer() {
        return (Inventory) getInv();
    }
}
