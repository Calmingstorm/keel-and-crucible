package com.gregtechceu.gtceu.api.fluids.attribute;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

/** Native attribute identity and its fluid/container tooltip callbacks. */
public final class FluidAttribute {
    private final ResourceLocation id;
    private final Consumer<Consumer<Component>> fluidTooltip;
    private final Consumer<Consumer<Component>> containerTooltip;

    public FluidAttribute(ResourceLocation id, Consumer<Consumer<Component>> fluidTooltip,
                          Consumer<Consumer<Component>> containerTooltip) {
        this.id = id;
        this.fluidTooltip = fluidTooltip;
        this.containerTooltip = containerTooltip;
    }

    public ResourceLocation getResourceLocation() { return id; }
    public void appendFluidTooltips(Consumer<Component> tooltip) { fluidTooltip.accept(tooltip); }
    public void appendContainerTooltips(Consumer<Component> tooltip) { containerTooltip.accept(tooltip); }

    @Override public boolean equals(Object other) {
        return other instanceof FluidAttribute attribute && id.equals(attribute.id);
    }
    @Override public int hashCode() { return id.hashCode(); }
}
