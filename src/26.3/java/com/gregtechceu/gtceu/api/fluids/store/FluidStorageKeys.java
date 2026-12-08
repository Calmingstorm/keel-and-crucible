package com.gregtechceu.gtceu.api.fluids.store;

import com.gregtechceu.gtceu.GTCEu;

public final class FluidStorageKeys {

    public static final FluidStorageKey GAS = new FluidStorageKey(GTCEu.id("gas"));
    public static final FluidStorageKey LIQUID = new FluidStorageKey(GTCEu.id("liquid"));

    private FluidStorageKeys() {}
}
