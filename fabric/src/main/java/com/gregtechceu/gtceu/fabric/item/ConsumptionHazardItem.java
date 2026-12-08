package com.gregtechceu.gtceu.fabric.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Opt-in for items that own their non-food consumption hazard behavior. */
public interface ConsumptionHazardItem {

    /** Called once after validated use finishes. The snapshot predates any consumption or replacement. */
    void onHazardConsumed(ItemStack originalStack, ServerPlayer player);
}
