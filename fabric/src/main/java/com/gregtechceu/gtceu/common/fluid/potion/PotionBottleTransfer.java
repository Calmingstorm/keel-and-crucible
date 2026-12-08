package com.gregtechceu.gtceu.common.fluid.potion;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.ExtractionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.Collections;
import java.util.Iterator;

/** Transfers whole bottles at native GT's quarter-bucket amount, preserving the potion component. */
public final class PotionBottleTransfer {

    public static final long BOTTLE_AMOUNT = FluidConstants.BUCKET / 4;

    private PotionBottleTransfer() {}

    static void register() {
        FluidStorage.GENERAL_COMBINED_PROVIDER.register(context ->
                contents(context) == null ? null : new FilledBottle(context));
        FluidStorage.combinedItemApiProvider(Items.GLASS_BOTTLE).register(EmptyBottle::new);
    }

    private static PotionContents contents(ContainerItemContext context) {
        if (!(context.getItemVariant().getItem() instanceof PotionItem)) return null;
        var contents = context.getItemVariant().getComponentMap().get(DataComponents.POTION_CONTENTS);
        // Leave plain water to Fabric's own bottle provider. No GT fluid holder is an alias for water.
        if (contents == null || contents.equals(PotionContents.EMPTY)
                || (contents.is(Potions.WATER) && contents.customEffects().isEmpty())) return null;
        return contents;
    }

    private static ItemVariant swapped(ContainerItemContext context, Item item, PotionContents contents) {
        // Rebase on the destination defaults; a potion-component removal patch on a glass bottle
        // would be noncanonical and would not match the glass bottle created from that variant.
        ItemStack stack = new ItemStack(item);
        stack.applyComponents(context.getItemVariant().toStack().getComponentsPatch()
                .forget(type -> type == DataComponents.POTION_CONTENTS));
        if (contents != null) {
            stack.set(DataComponents.POTION_CONTENTS, contents);
        }
        return ItemVariant.of(stack);
    }

    private record FilledBottle(ContainerItemContext context)
            implements ExtractionOnlyStorage<FluidVariant>, SingleSlotStorage<FluidVariant> {

        @Override
        public FluidVariant getResource() {
            var contents = contents(context);
            return contents == null ? FluidVariant.blank() : PotionFluid.of(contents);
        }

        @Override
        public boolean isResourceBlank() { return getResource().isBlank(); }

        @Override
        public long getAmount() { return isResourceBlank() ? 0 : BOTTLE_AMOUNT; }

        @Override
        public long getCapacity() { return getAmount(); }

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            if (maxAmount < BOTTLE_AMOUNT || !resource.equals(getResource())) return 0;
            return context.exchange(swapped(context, Items.GLASS_BOTTLE, null), 1, transaction) * BOTTLE_AMOUNT;
        }
    }

    private record EmptyBottle(ContainerItemContext context) implements InsertionOnlyStorage<FluidVariant> {

        @Override
        public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            if (maxAmount < BOTTLE_AMOUNT || !context.getItemVariant().isOf(Items.GLASS_BOTTLE)
                    || !resource.getRegistryEntry().is(PotionFluid.TAG)) return 0;
            return context.exchange(swapped(context, Items.POTION, PotionFluid.contents(resource)), 1, transaction)
                    * BOTTLE_AMOUNT;
        }

        @Override
        public Iterator<StorageView<FluidVariant>> iterator() {
            return Collections.emptyIterator();
        }
    }
}
