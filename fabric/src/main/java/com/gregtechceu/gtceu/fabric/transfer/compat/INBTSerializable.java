package com.gregtechceu.gtceu.fabric.transfer.compat;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;

public interface INBTSerializable<T extends Tag> {
    T serializeNBT(HolderLookup.Provider registries);
    void deserializeNBT(HolderLookup.Provider registries, T tag);
}
