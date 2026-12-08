package brachy.modularui.factory.inventory;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.StacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A {@link InventoryType} implementation for a mutable NeoForge item resource handler.
 */
public abstract class ItemHandler extends InventoryType<Void> {

    public ItemHandler(String id) {
        super(id);
    }

    public abstract StacksResourceHandler<ItemStack, ItemResource> getInventory(Player player);

    @Override
    public ItemStack getStackInSlot(Player player, Void context, int index) {
        var inventory = getInventory(player);
        return inventory.getResource(index).toStack(inventory.getAmountAsInt(index));
    }

    @Override
    public void setStackInSlot(Player player, Void context, int index, ItemStack stack) {
        getInventory(player).set(index, ItemResource.of(stack), stack.getCount());
    }

    public int getSlotCount(Player player) {
        return getInventory(player).size();
    }

    /**
     * Visits all slots in the inventory with the given visitor function.
     *
     * @param player  player of which inventory to visit
     * @param visitor visit function
     * @return if the visitor function returned true on a slot
     */
    @Override
    public boolean visitAll(Player player, InventoryVisitor<Void> visitor) {
        for (int i = 0, n = getSlotCount(player); i < n; ++i) {
            ItemStack stackInSlot = getStackInSlot(player, null, i);
            if (visitor.visit(this, null, i, stackInSlot)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void writeContext(FriendlyByteBuf byteBuf, Void context) {}

    @Override
    public Void readContext(FriendlyByteBuf byteBuf) {
        return null;
    }
}
