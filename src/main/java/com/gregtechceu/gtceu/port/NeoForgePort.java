package com.gregtechceu.gtceu.port;

import com.gregtechceu.gtceu.GTCEu;
import net.minecraft.resources.Identifier;

/** Identity helpers for previously landed slices. GTCEu owns mod initialization. */
public final class NeoForgePort {

    public static final String MOD_ID = GTCEu.MOD_ID;

    private NeoForgePort() {}

    public static Identifier id(String path) {
        return GTCEu.id(path);
    }
}
