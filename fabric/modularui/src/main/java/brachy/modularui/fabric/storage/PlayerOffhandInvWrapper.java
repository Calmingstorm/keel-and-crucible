package brachy.modularui.fabric.storage;

import net.minecraft.world.entity.player.Inventory;

public class PlayerOffhandInvWrapper extends InvWrapper {
    public PlayerOffhandInvWrapper(Inventory inventory) {
        super(inventory, Inventory.SLOT_OFFHAND, 1);
    }

    public Inventory getInventoryPlayer() {
        return (Inventory) getInv();
    }
}
