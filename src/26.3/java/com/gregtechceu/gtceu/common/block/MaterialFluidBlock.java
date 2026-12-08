package com.gregtechceu.gtceu.common.block;

import com.gregtechceu.gtceu.api.fluids.GTFluid;

import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.LiquidBlock;

public final class MaterialFluidBlock extends LiquidBlock {

    public MaterialFluidBlock(GTFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    public MutableComponent getName() {
        return fluid.getFluidType().getDescription().copy();
    }
}
