package brachy.modularui.factory.inventory;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;

public final class InventoryTypes {

    @ApiStatus.Internal
    public static void init() {
        // Trigger registration of the built-in inventory types by class initialization.
    }

    static final Map<String, InventoryType<?>> inventoryTypes = new Object2ObjectOpenHashMap<>();

    public static final Container PLAYER = new Container("player") {

        @Override
        public net.minecraft.world.Container getInventory(Player player) {
            return player.getInventory();
        }
    };

    public static Collection<InventoryType<?>> getAll() {
        return getAllRegistered();
    }

    public static @Nullable SlotFindResult<?> findFirstStackable(Player player, ItemStack stack, boolean ignoreEmpty) {
        for (InventoryType<?> type : getAll()) {
            int i = type.findFirstStackable(player, stack, ignoreEmpty);
            if (i >= 0) return new SlotFindResult<>(type, null, i);
        }
        return null;
    }

    /**
     * Visits all slots where the item can be stacked with the given item of all inventory types, this includes the
     * player inventory, with
     * hotbar, main inventory, armor slots and the offhand slot.
     *
     * @param player  the player to visit inventory in
     * @param stack   item stack to check stackability for
     * @param visitor visitor function
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void visitAllStackable(Player player, ItemStack stack, InventoryVisitor<?> visitor) {
        for (InventoryType type : getAll()) {
            if (type.visitAllStackable(player, stack, visitor)) {
                return;
            }
        }
    }

    /**
     * Visits all slots of all inventory types, this includes the player inventory, with hotbar, main inventory, armor
     * slots and the offhand slot.
     *
     * @param player  the player to visit inventory in
     * @param visitor visitor function
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void visitAll(Player player, InventoryVisitor<?> visitor) {
        for (InventoryType type : getAll()) {
            if (type.visitAll(player, visitor)) {
                return;
            }
        }
    }

    public static Collection<InventoryType<?>> getAllRegistered() {
        return Collections.unmodifiableCollection(inventoryTypes.values());
    }

    public record SlotFindResult<T>(InventoryType<T> type, T context, int slot) {}
}
