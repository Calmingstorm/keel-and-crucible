// Fabric implementation of the native GT electric item core. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.item.capability;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public class ElectricItem implements IElectricItem {

    /** Providers must not modify the queried stack during lookup. Non-simulated operations may modify it. */
    public static final ItemApiLookup<IElectricItem, Void> ITEM = ItemApiLookup.get(
            ResourceLocation.fromNamespaceAndPath("gtceu", "electric_item"), IElectricItem.class, Void.class);

    private final ItemStack container;
    private final long maxCharge;
    private final int tier;
    private final boolean chargeable;
    private final boolean canProvideEnergyExternally;

    public ElectricItem(ItemStack container, long maxCharge, int tier, boolean chargeable,
                        boolean canProvideEnergyExternally) {
        this.container = container;
        var content = container.get(GTDataComponents.ENERGY_CONTENT.get());
        this.maxCharge = content != null ? content.maxCharge() : maxCharge;
        this.tier = tier;
        this.chargeable = chargeable;
        this.canProvideEnergyExternally = canProvideEnergyExternally;
    }

    /** Attach native electric stats to the supplied item types, not to every stack carrying the energy component. */
    public static void registerForItems(long maxCharge, int tier, boolean chargeable, boolean dischargeable,
                                        ItemLike... items) {
        ITEM.registerForItems((stack, ignored) -> new ElectricItem(stack, maxCharge, tier, chargeable, dischargeable),
                items);
    }

    private SimpleEnergyContent content() {
        // Fabric lookup requires no eager writes. Absent per-stack stats are read as uncharged item defaults.
        return container.getOrDefault(GTDataComponents.ENERGY_CONTENT.get(), new SimpleEnergyContent(maxCharge, 0));
    }

    public void setCharge(long charge) {
        container.set(GTDataComponents.ENERGY_CONTENT.get(), content().withCharge(charge));
    }

    public void setMaxChargeOverride(long maxCharge) {
        container.set(GTDataComponents.ENERGY_CONTENT.get(), content().withMaxCharge(maxCharge));
    }

    public void setInfiniteCharge(boolean infiniteCharge) {
        container.set(GTDataComponents.ENERGY_CONTENT.get(), content().withInfinite(infiniteCharge));
    }

    @Override
    public boolean canProvideChargeExternally() {
        return canProvideEnergyExternally;
    }

    @Override
    public boolean chargeable() {
        return chargeable;
    }

    @Override
    public boolean isDischargeMode() {
        return content().dischargeMode();
    }

    @Override
    public void setDischargeMode(boolean dischargeMode) {
        container.set(GTDataComponents.ENERGY_CONTENT.get(), content().withDischargeMode(dischargeMode));
    }

    @Override
    public long getTransferLimit() {
        return GTValues.V[getTier()];
    }

    @Override
    public long getMaxCharge() {
        return content().maxCharge();
    }

    @Override
    public long getCharge() {
        return content().charge();
    }

    @Override
    public long charge(long amount, int chargerTier, boolean ignoreTransferLimit, boolean simulate) {
        if (container.getCount() != 1 || (!chargeable && amount != Long.MAX_VALUE) || chargerTier < tier || amount <= 0) {
            return 0;
        }
        long charge = getCharge();
        long charged = Math.min(ignoreTransferLimit ? amount : Math.min(amount, getTransferLimit()),
                getMaxCharge() - charge);
        if (!simulate) setCharge(charge + charged);
        return charged;
    }

    @Override
    public long discharge(long amount, int dischargerTier, boolean ignoreTransferLimit, boolean externally,
                          boolean simulate) {
        if (container.getCount() != 1 || (!canProvideEnergyExternally && externally && amount != Long.MAX_VALUE)
                || dischargerTier < tier || amount <= 0) {
            return 0;
        }
        long charge = getCharge();
        long discharged = Math.min(ignoreTransferLimit ? amount : Math.min(amount, getTransferLimit()), charge);
        if (!simulate) setCharge(charge - discharged);
        return discharged;
    }

    @Override
    public int getTier() {
        return tier;
    }
}
