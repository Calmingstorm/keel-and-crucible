package brachy.modularui.fabric.storage;

import java.util.Objects;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Local item storage. The stored stack is live so vanilla menu operations can edit its count. */
public class ItemStackHandler implements IItemHandlerModifiable {
    protected NonNullList<ItemStack> stacks;

    public ItemStackHandler() {
        this(1);
    }

    public ItemStackHandler(int size) {
        this(NonNullList.withSize(size, ItemStack.EMPTY));
    }

    public ItemStackHandler(NonNullList<ItemStack> stacks) {
        this.stacks = Objects.requireNonNull(stacks);
    }

    public void setSize(int size) {
        this.stacks = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    @Override
    public int getSlots() {
        return stacks.size();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        validateSlotIndex(slot);
        return stacks.get(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        validateSlotIndex(slot);
        stacks.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
        onContentsChanged(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack stored = getStackInSlot(slot);
        if (stack.isEmpty() || !isItemValid(slot, stack)) return stack;
        if (!stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, stack)) return stack;

        int room = getStackLimit(slot, stack) - stored.getCount();
        if (room <= 0) return stack;
        int inserted = Math.min(room, stack.getCount());
        if (!simulate) {
            setStackInSlot(slot, stack.copyWithCount(stored.getCount() + inserted));
        }
        return inserted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - inserted);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack stack = getStackInSlot(slot);
        if (amount <= 0 || stack.isEmpty()) return ItemStack.EMPTY;
        int taken = Math.min(amount, stack.getCount());
        ItemStack result = stack.copyWithCount(taken);
        if (!simulate) {
            setStackInSlot(slot, taken == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - taken));
        }
        return result;
    }

    @Override
    public int getSlotLimit(int slot) {
        validateSlotIndex(slot);
        return 64;
    }

    protected int getStackLimit(int slot, ItemStack stack) {
        return Math.min(getSlotLimit(slot), stack.getMaxStackSize());
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        validateSlotIndex(slot);
        return true;
    }

    @Override
    public void onSlotChanged(int slot) {
        validateSlotIndex(slot);
        onContentsChanged(slot);
    }

    protected void validateSlotIndex(int slot) {
        Objects.checkIndex(slot, stacks.size());
    }

    protected void onContentsChanged(int slot) {}

    protected void onLoad() {}

    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        ListTag items = new ListTag();
        for (int slot = 0; slot < stacks.size(); slot++) {
            ItemStack stack = stacks.get(slot);
            if (stack.isEmpty()) continue;
            CompoundTag item = new CompoundTag();
            item.putInt("Slot", slot);
            items.add(stack.save(registries, item));
        }
        CompoundTag result = new CompoundTag();
        result.putInt("Size", stacks.size());
        result.put("Items", items);
        return result;
    }

    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        int size = tag.contains("Size", Tag.TAG_INT) ? tag.getInt("Size") : getSlots();
        setSize(size);
        ListTag items = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag item = items.getCompound(i);
            if (!item.contains("Slot", Tag.TAG_ANY_NUMERIC)) continue;
            int slot = item.getInt("Slot");
            if (slot >= 0 && slot < size) {
                stacks.set(slot, ItemStack.parse(registries, item).orElse(ItemStack.EMPTY));
            }
        }
        onLoad();
    }
}
