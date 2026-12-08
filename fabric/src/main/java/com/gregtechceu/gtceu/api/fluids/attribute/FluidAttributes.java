package com.gregtechceu.gtceu.api.fluids.attribute;

import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;
import net.minecraft.network.chat.Component;

public final class FluidAttributes {
    public static final FluidAttribute ACID = new FluidAttribute(FabricRegistryBootstrap.id("acid"),
            list -> list.accept(Component.translatable("gtceu.fluid.type_acid.tooltip")),
            list -> list.accept(Component.translatable("gtceu.fluid_pipe.acid_proof")));

    private FluidAttributes() {}
}
