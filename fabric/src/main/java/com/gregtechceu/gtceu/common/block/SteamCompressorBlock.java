package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.fabric.registry.FabricSteamCompressor;

public final class SteamCompressorBlock extends CompressorBlock {

    public SteamCompressorBlock(Properties properties) {
        super(properties, FabricSteamCompressor.TYPE::get);
    }
}
