package brachy.modularui.fabric.storage;

import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** A real vanilla menu slot with storage indexed by a local item handler. */
public class SlotItemHandler extends Slot {
    private final IItemHandler itemHandler;
    private final int handlerSlot;

    public SlotItemHandler(IItemHandler itemHandler, int slot, int x, int y) {
        super(itemHandler instanceof InvWrapper wrapper ? wrapper.getInv() : new HandlerContainer(itemHandler),
                itemHandler instanceof InvWrapper wrapper ? wrapper.toContainerSlot(slot) : slot, x, y);
        this.itemHandler = itemHandler;
        this.handlerSlot = slot;
    }

    public IItemHandler getItemHandler() {
        return itemHandler;
    }

    @Override
    public ItemStack getItem() {
        return itemHandler.getStackInSlot(handlerSlot);
    }

    @Override
    public void set(ItemStack stack) {
        if (!(itemHandler instanceof IItemHandlerModifiable modifiable)) {
            throw new UnsupportedOperationException("Cannot replace a stack in a read-only slot");
        }
        modifiable.setStackInSlot(handlerSlot, stack);
        onSlotMutation();
    }

    @Override
    public ItemStack remove(int amount) {
        ItemStack removed = itemHandler.extractItem(handlerSlot, amount, false);
        if (!removed.isEmpty()) onSlotMutation();
        return removed;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return itemHandler instanceof IItemHandlerModifiable && !stack.isEmpty() && itemHandler.isItemValid(handlerSlot, stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        if (!(itemHandler instanceof IItemHandlerModifiable)) return false;
        ItemStack stack = getItem();
        if (stack.isEmpty()) return true;
        return !(container instanceof Inventory && PlayerInvWrapper.armorSlot(getContainerSlot()) != null &&
                !player.isCreative() && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) &&
                !itemHandler.extractItem(handlerSlot, 1, true).isEmpty();
    }

    @Override
    public void setByPlayer(ItemStack stack, ItemStack previous) {
        if (container instanceof Inventory inventory) {
            EquipmentSlot equipment = getContainerSlot() == Inventory.SLOT_OFFHAND ? EquipmentSlot.OFFHAND :
                    PlayerInvWrapper.armorSlot(getContainerSlot());
            if (equipment != null) inventory.player.onEquipItem(equipment, previous, stack);
        }
        super.setByPlayer(stack, previous);
    }

    @Override
    public int getMaxStackSize() {
        return itemHandler.getSlotLimit(handlerSlot);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return Math.min(getMaxStackSize(), stack.getMaxStackSize());
    }

    @Override
    public void setChanged() {
        itemHandler.onSlotChanged(handlerSlot);
        onSlotMutation();
    }

    /** Called after either a replacement/removal or an in-place vanilla count adjustment. */
    protected void onSlotMutation() {}

    public boolean isSameInventory(Slot other) {
        return container == other.container || other instanceof SlotItemHandler slot && itemHandler == slot.itemHandler;
    }

    /** Container bridge for handler storage, rather than a dummy inventory or a copy. */
    private record HandlerContainer(IItemHandler handler) implements Container {
        @Override
        public int getContainerSize() {
            return handler.getSlots();
        }

        @Override
        public boolean isEmpty() {
            for (int slot = 0; slot < getContainerSize(); slot++) {
                if (!getItem(slot).isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return handler.getStackInSlot(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return handler.extractItem(slot, amount, false);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack stack = getItem(slot);
            return stack.isEmpty() ? ItemStack.EMPTY : removeItem(slot, stack.getCount());
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (handler instanceof IItemHandlerModifiable modifiable) {
                modifiable.setStackInSlot(slot, stack);
                return;
            }
            throw new UnsupportedOperationException("Cannot replace a stack in a read-only slot");
        }

        @Override
        public void setChanged() {
            for (int slot = 0; slot < getContainerSize(); slot++) handler.onSlotChanged(slot);
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return handler.isItemValid(slot, stack);
        }

        @Override
        public void clearContent() {
            for (int slot = 0; slot < getContainerSize(); slot++) setItem(slot, ItemStack.EMPTY);
        }
    }
}
