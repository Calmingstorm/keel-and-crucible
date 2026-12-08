package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.DustProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

/** Builder for the supported native declaration vocabulary; it cannot silently discard unsupported properties. */
public final class MaterialBuilder {
    private final ResourceLocation id;
    private Holder<MaterialIconSet> iconSet;
    private Holder<Element> element;
    private DustProperty dust;
    private FluidProperty fluid;
    private int color = 0xffffff;
    private int secondaryColor = -1;
    private final List<MaterialStack> components = new ArrayList<>();
    private final EnumSet<Material.Flag> flags = EnumSet.noneOf(Material.Flag.class);

    public MaterialBuilder(ResourceLocation id) {
        this.id = id;
        this.iconSet = MaterialIconSet.DULL.holder();
    }

    public MaterialBuilder dust() { return dust(2, 0); }
    public MaterialBuilder dust(int harvestLevel) { return dust(harvestLevel, 0); }
    public MaterialBuilder dust(int harvestLevel, int burnTime) {
        if (dust != null) throw new IllegalStateException("Duplicate dust property: " + id);
        dust = new DustProperty(harvestLevel, burnTime);
        return this;
    }
    public MaterialBuilder color(int rgb) { this.color = rgb; return this; }
    public MaterialBuilder fluid() { return liquid(new FluidBuilder()); }
    public MaterialBuilder gas() { return gas(new FluidBuilder()); }
    public MaterialBuilder liquid(FluidBuilder builder) { return fluid(builder, FluidProperty.Phase.LIQUID); }
    public MaterialBuilder gas(FluidBuilder builder) { return fluid(builder, FluidProperty.Phase.GAS); }

    private MaterialBuilder fluid(FluidBuilder builder, FluidProperty.Phase phase) {
        if (fluid != null) throw new IllegalStateException("Multiple material fluid phases are not supported: " + id);
        fluid = builder.build(phase);
        return this;
    }
    public MaterialBuilder secondaryColor(int rgb) { this.secondaryColor = rgb; return this; }
    public MaterialBuilder iconSet(FabricRegistrations.Entry<MaterialIconSet, MaterialIconSet> iconSet) {
        this.iconSet = iconSet.holder();
        return this;
    }
    public MaterialBuilder element(FabricRegistrations.Entry<Element, Element> element) {
        this.element = element.holder();
        return this;
    }
    public MaterialBuilder components(FabricRegistrations.Entry<Material, Material> first, long firstAmount,
                                      FabricRegistrations.Entry<Material, Material> second, long secondAmount) {
        components.add(new MaterialStack(first.get(), firstAmount));
        components.add(new MaterialStack(second.get(), secondAmount));
        return this;
    }
    public MaterialBuilder flags(Material.Flag... flags) {
        Collections.addAll(this.flags, flags);
        return this;
    }

    public Material createMaterial() {
        if (element != null && !components.isEmpty()) throw new IllegalStateException("Element and compound: " + id);
        if (dust == null && fluid == null) throw new IllegalStateException("Missing material property: " + id);
        if (fluid != null && (dust != null || element != null || !components.isEmpty())) {
            throw new IllegalStateException("Only fluid-only materials are supported by this fluid builder: " + id);
        }
        var finalIconSet = fluid != null && iconSet == MaterialIconSet.DULL.holder()
                ? MaterialIconSet.FLUID.holder() : iconSet;
        return new Material(id, finalIconSet, color, secondaryColor, element, components, dust, fluid, flags);
    }
}
