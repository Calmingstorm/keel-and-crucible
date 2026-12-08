package com.gregtechceu.gtceu.api.fluids.store;

import net.minecraft.resources.Identifier;

/** Identity of a material fluid phase, independent of its fluid registry name. */
public record FluidStorageKey(Identifier id) {}
