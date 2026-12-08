package brachy.modularui.widgets.slot;

import brachy.modularui.value.sync.ItemSlotSyncHandler;

import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.IndexModifier;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.StacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The base class for slots in a modular ui.
 * It represents an interface between a player (via gui) and a slot in a {@link ResourceHandler} that exists
 * on server and client.
 */
public class ModularSlot extends Slot {

    private static final Container NON_VANILLA_CONTAINER = new SimpleContainer(0);

    public static final Comparator<ModularSlot> SHIFT_CLICK_PRIORITY = Comparator.comparingInt(
            slot -> Objects.requireNonNull(slot.getSlotGroup()).getShiftClickPriority());

    @Getter
    @Setter(onMethod_ = { @ApiStatus.Internal })
    private boolean enabled = true;
    @Getter
    private boolean canTake = true, canPut = true, canDragInto = true;
    @Getter
    private Predicate<ItemStack> filter = stack -> true;
    private IOnSlotChanged changeListener = IOnSlotChanged.DEFAULT;
    @Getter
    private boolean ignoreMaxStackSize = false;
    @Getter
    private @Nullable String slotGroupName = null;
    @Getter
    private @Nullable SlotGroup slotGroup = null;
    @Getter
    private boolean phantom = false;

    private ItemSlotSyncHandler syncHandler = null;
    @Getter
    private final ResourceHandler<ItemResource> itemHandler;
    private final IndexModifier<ItemResource> modifier;
    private @Nullable ItemStack returnedStack;
    private @Nullable ItemStack originalStack;

    public static ModularSlot playerSlot(Player player, int index) {
        Inventory inventory = player.getInventory();
        return new ModularSlot(PlayerInventoryWrapper.of(inventory),
                (slot, resource, amount) -> inventory.setItem(slot, resource.toStack(amount)), index, inventory);
    }

    public static ModularSlot playerOffhandSlot(Player player) {
        return playerSlot(player, Inventory.SLOT_OFFHAND);
    }

    /**
     * Creates a ModularSlot
     *
     * @param itemHandler item handler of the slot
     * @param index       slot index in the item handler
     */
    public ModularSlot(StacksResourceHandler<ItemStack, ItemResource> itemHandler, int index) {
        this(itemHandler, itemHandler::set, index);
    }

    public ModularSlot(ResourceHandler<ItemResource> itemHandler, IndexModifier<ItemResource> modifier, int index) {
        this(itemHandler, modifier, index, NON_VANILLA_CONTAINER);
    }

    private ModularSlot(ResourceHandler<ItemResource> itemHandler, IndexModifier<ItemResource> modifier, int index,
                        Container container) {
        super(container, index, Integer.MIN_VALUE, Integer.MIN_VALUE);
        if (index < 0 || index >= itemHandler.size()) {
            throw new IllegalArgumentException("Invalid slot " + index + " for handler of size " + itemHandler.size());
        }
        this.itemHandler = itemHandler;
        this.modifier = modifier;
    }

    @ApiStatus.Internal
    public void initialize(ItemSlotSyncHandler syncManager, boolean phantom) {
        this.syncHandler = syncManager;
        this.phantom = phantom;
    }

    @ApiStatus.Internal
    public void dispose() {
        this.syncHandler = null;
        this.phantom = false;
    }

    public boolean isInitialized() {
        return this.syncHandler != null;
    }

    @Override
    public @NotNull ItemStack getItem() {
        int index = getSlotIndex();
        this.returnedStack = this.itemHandler.getResource(index).toStack(this.itemHandler.getAmountAsInt(index));
        this.originalStack = this.returnedStack.copy();
        return this.returnedStack;
    }

    @Override
    public void set(@NotNull ItemStack stack) {
        this.returnedStack = this.originalStack = null;
        this.modifier.set(getSlotIndex(), ItemResource.of(stack), stack.getCount());
        setChanged();
    }

    @Override
    public @NotNull ItemStack remove(int amount) {
        if (amount <= 0) return ItemStack.EMPTY;
        int index = getSlotIndex();
        ItemResource resource = this.itemHandler.getResource(index);
        if (resource.isEmpty()) return ItemStack.EMPTY;
        int removed;
        try (var tx = Transaction.openRoot()) {
            removed = this.itemHandler.extract(index, resource, amount, tx);
            if (removed > 0) tx.commit();
        }
        this.returnedStack = this.originalStack = null;
        if (removed > 0) setChanged();
        return resource.toStack(removed);
    }

    @Override
    public boolean mayPlace(@NotNull ItemStack stack) {
        return this.canPut && !stack.isEmpty() && this.filter.test(stack) &&
                this.itemHandler.isValid(getSlotIndex(), ItemResource.of(stack));
    }

    @Override
    public boolean mayPickup(Player playerIn) {
        if (!this.canTake) return false;
        int index = getSlotIndex();
        ItemResource resource = this.itemHandler.getResource(index);
        if (resource.isEmpty()) return true;
        try (var tx = Transaction.openRoot()) {
            return this.itemHandler.extract(index, resource, 1, tx) == 1;
        }
    }

    public boolean canDragIntoSlot() {
        return this.canDragInto;
    }

    @Override
    public int getMaxStackSize() {
        return this.itemHandler.getCapacityAsInt(getSlotIndex(), ItemResource.EMPTY);
    }

    @Override
    public int getMaxStackSize(@NotNull ItemStack stack) {
        return this.ignoreMaxStackSize ? getMaxStackSize() :
                Math.min(stack.getMaxStackSize(), this.itemHandler.getCapacityAsInt(getSlotIndex(), ItemResource.of(stack)));
    }

    @Override
    public void setChanged() {
        // Vanilla can mutate the stack returned by getItem() before calling setChanged().
        if (this.returnedStack != null && !ItemStack.matches(this.returnedStack, this.originalStack)) {
            ItemStack stack = this.returnedStack;
            this.returnedStack = this.originalStack = null;
            this.modifier.set(getSlotIndex(), ItemResource.of(stack), stack.getCount());
        }
        if (this.container instanceof Inventory) this.container.setChanged();
        if (this.syncHandler != null) {
            this.syncHandler.checkUpdate();
        }
    }

    public void onSlotChangedReal(ItemStack oldStack, ItemStack newStack, boolean client, boolean init) {
        if (this.slotGroup != null) {
            this.slotGroup.slotChanged(this);
        }
        this.changeListener.onChange(oldStack, newStack, client, init);
        if (!init && isInitialized()) {
            getSyncHandler().getSyncManager().getContainer().onSlotChanged(this, oldStack, newStack);
        }
    }

    public void onCraftShiftClick(Player playerIn, ItemStack itemStack) {}

    @Override
    public @Nullable Identifier getNoItemIcon() {
        return null;
    }

    @Override
    public boolean isActive() {
        return this.isEnabled();
    }

    public @NotNull ItemSlotSyncHandler getSyncHandler() {
        if (this.syncHandler == null) {
            throw new IllegalStateException("ModularSlot is not yet initialized");
        }
        return this.syncHandler;
    }

    protected Player getPlayer() {
        return getSyncHandler().getSyncManager().getPlayer();
    }

    @Override
    public boolean isSameInventory(@NotNull Slot other) {
        if (this.container instanceof Inventory && other.container == this.container) return true;
        return other instanceof ModularSlot slot && slot.itemHandler == this.itemHandler ||
                other instanceof ResourceHandlerSlot handlerSlot && handlerSlot.getResourceHandler() == this.itemHandler;
    }

    /**
     * Sets a filter. The predicate is called every time someone tries to insert something via the gui.
     *
     * @param filter the predicate to test on every item
     */
    public ModularSlot filter(Predicate<ItemStack> filter) {
        this.filter = filter != null ? filter : stack -> true;
        return this;
    }

    /**
     * Sets a change listener that is called every time the item in this slot changes, with the new item as argument.
     * ! It is not guaranteed that the new item is different from the old one.
     *
     * @param changeListener change listener that should be called on a change
     */
    public ModularSlot changeListener(IOnSlotChanged changeListener) {
        this.changeListener = changeListener != null ? changeListener : IOnSlotChanged.DEFAULT;
        return this;
    }

    /**
     * Sets if items can be taken or put into this slot via the gui.
     * ! It does NOT affect transfers via pipes and the likes!
     *
     * @param canPut  if items can be put into the slot via the gui
     * @param canTake if items can be taken from the slot via the gui
     */
    public ModularSlot accessibility(boolean canPut, boolean canTake) {
        this.canPut = canPut;
        this.canTake = canTake;
        return this;
    }

    public ModularSlot canPut(boolean canPut) {
        this.canPut = canPut;
        return this;
    }

    public ModularSlot canTake(boolean canTake) {
        this.canTake = canTake;
        return this;
    }

    /**
     * Sets if this slots accepts items which are dragged across the screen.
     * This is useful to disable when the filter depends on the items in the other slots.
     * When dragging, the item in the slot is not real and its only updated once the dragging is completed.
     * This method is by default called from {@link brachy.modularui.screen.ModularContainerMenu#canDragTo(Slot)},
     * which can be overridden for other custom behavior.
     *
     * @param canDragInto if items can be dragged into this slot
     * @return this
     */
    public ModularSlot canDragInto(boolean canDragInto) {
        this.canDragInto = canDragInto;
        return this;
    }

    /**
     * Sets if the max stack size of items should be ignored. Only item handler slot limit matters if true.
     *
     * @param ignoreMaxStackSize if max stack size should be ignored
     */
    @ApiStatus.Experimental
    public ModularSlot ignoreMaxStackSize(boolean ignoreMaxStackSize) {
        this.ignoreMaxStackSize = ignoreMaxStackSize;
        return this;
    }

    /**
     * Sets a slot group for this slot by a name. The slot group must be registered.
     * The real slot group is later automatically set.
     *
     * @param slotGroup slot group id
     */
    public ModularSlot slotGroup(String slotGroup) {
        this.slotGroupName = slotGroup;
        return this;
    }

    /**
     * Sets a slot group for this slot. The slot group must be registered if it's not a singleton.
     *
     * @param slotGroup slot group
     */
    public ModularSlot slotGroup(SlotGroup slotGroup) {
        if (this.slotGroup == slotGroup) return this;
        if (this.slotGroup != null) {
            this.slotGroup.removeSlot(this);
        }
        this.slotGroup = slotGroup;
        if (this.slotGroup != null) {
            this.slotGroup.addSlot(this);
        }
        return this;
    }

    /**
     * Creates and sets a singleton slot group simply for the purpose of shift clicking into slots that don't belong to
     * a group.
     *
     * @param shiftClickPriority determines in which group a shift clicked item should be inserted first
     */
    public ModularSlot singletonSlotGroup(int shiftClickPriority) {
        this.slotGroupName = null;
        return slotGroup(SlotGroup.singleton(toString(), shiftClickPriority));
    }

    /**
     * Creates and sets a singleton slot group simply for the purpose of shift clicking into slots that don't belong to
     * a group.
     */
    public ModularSlot singletonSlotGroup() {
        return singletonSlotGroup(SlotGroup.STORAGE_SLOT_PRIO);
    }

    public static boolean isPlayerSlot(Slot slot) {
        return slot.container instanceof Inventory;
    }

    public static Player getPlayerFromInventorySlot(Slot slot) {
        return slot.container instanceof Inventory inv ? inv.player : null;
    }

    public static boolean onlyAmountChanged(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b) && a.getCount() != b.getCount();
    }
}
