package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.api.fluids.GTFluid;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.LiquidBlock;

public final class MaterialFluidBlock extends LiquidBlock {
    private final GTFluid source;

    public MaterialFluidBlock(GTFluid source, Properties properties) {
        super(source, properties);
        this.source = source;
    }

    @Override public String getDescriptionId() { return source.getDescriptionId(); }
    @Override public MutableComponent getName() { return source.getDescription().copy(); }
}
