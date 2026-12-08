// Fabric electric item contract derived from the native GT contract. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.capability;

/** Item energy and voltage in GT EU, not generic Fabric energy units. */
public interface IElectricItem {

    boolean canProvideChargeExternally();

    boolean chargeable();

    boolean isDischargeMode();

    void setDischargeMode(boolean dischargeMode);

    /** Returns EU accepted, subject to capacity, charger tier and optional voltage limit. */
    long charge(long amount, int chargerTier, boolean ignoreTransferLimit, boolean simulate);

    /** Returns EU removed. External discharges may be forbidden even when an item can power itself. */
    long discharge(long amount, int dischargerTier, boolean ignoreTransferLimit, boolean externally, boolean simulate);

    long getTransferLimit();

    long getMaxCharge();

    long getCharge();

    default boolean canUse(long amount) {
        return discharge(amount, Integer.MAX_VALUE, true, false, true) == amount;
    }

    int getTier();
}
