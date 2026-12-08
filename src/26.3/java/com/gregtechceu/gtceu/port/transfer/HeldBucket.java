package com.gregtechceu.gtceu.port.transfer;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemStackResourceHandler;
import org.jspecify.annotations.Nullable;

/**
 * Stages one unstacked bucket in the captured hand slot for one synchronous interaction.
 * A live player ItemAccess can write the inventory speculatively even though it can roll those writes back.
 * Use one instance per hand and do not otherwise mutate the slot while the transaction is open.
 */
public final class HeldBucket {
    private final Inventory inventory;
    private final int slot;
    private final boolean creative;
    private ItemStack staged;
    private final ItemStackResourceHandler stagingSlot = new ItemStackResourceHandler() {
        @Override
        protected ItemStack getStack() {
            return staged;
        }

        @Override
        protected void setStack(ItemStack stack) {
            staged = stack;
        }

        @Override
        protected void onRootCommit(ItemStack original) {
            if (!ItemStack.matches(original, staged)) {
                inventory.setItem(slot, staged.copy());
                inventory.setChanged();
            }
        }
    };

    public HeldBucket(Player player, InteractionHand hand) {
        this.inventory = player.getInventory();
        this.slot = hand == InteractionHand.MAIN_HAND ? inventory.getSelectedSlot() : Inventory.SLOT_OFFHAND;
        this.creative = player.hasInfiniteMaterials();
        this.staged = inventory.getItem(slot).copy();
    }

    private @Nullable ResourceHandler<FluidResource> fluid() {
        if (creative || !staged.is(Items.BUCKET) || staged.getCount() != 1) return null;
        return ItemAccess.forHandlerIndexStrict(stagingSlot, 0).getCapability(Capabilities.Fluid.ITEM);
    }

    ExternalTransfer.Endpoint<ResourceHandler<FluidResource>> endpoint() {
        return new ExternalTransfer.Endpoint<>(new Slot(inventory, slot), this::fluid);
    }

    private record Slot(Inventory inventory, int index) {}
}
