package com.gregtechceu.gtceu.fabric.gameplay;

import net.minecraft.world.item.ItemStack;

/** Opt-in for an item that carries the inventory magnet behavior. */
public interface InventoryMagnet {

    /** The stack's enabled state, independent of charge, filter, and crouching. */
    boolean isMagnetActive(ItemStack stack);
}
