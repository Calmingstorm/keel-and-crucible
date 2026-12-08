package com.gregtechceu.gtceu.fabric.gameplay;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

import java.util.function.Supplier;

public final class MagnetToss {

    private static final ThreadLocal<Player> TOSSER = new ThreadLocal<>();

    private MagnetToss() {}

    /** Only the vanilla entry points equivalent to the patched toss event open this scope. */
    public static ItemEntity toss(Player player, Supplier<ItemEntity> drop) {
        if (!(player instanceof ServerPlayer)) return drop.get();

        var outer = TOSSER.get();
        TOSSER.set(player);
        try {
            return drop.get();
        } finally {
            if (outer == null) TOSSER.remove();
            else TOSSER.set(outer);
        }
    }

    public static void beforeSpawning(ServerPlayer player, ItemEntity drop) {
        if (TOSSER.get() != player) return;
        // Consume this before spawning, so a nested non-toss drop is not classified as a toss.
        TOSSER.remove();
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof InventoryMagnet magnet && magnet.isMagnetActive(stack)) {
                drop.setPickUpDelay(60);
                return;
            }
        }
    }
}
