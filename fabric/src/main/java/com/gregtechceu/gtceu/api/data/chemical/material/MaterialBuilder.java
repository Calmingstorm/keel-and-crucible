package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.DustProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.MaterialProperties;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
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
    private final MaterialProperties properties = new MaterialProperties();
    private int color = -1;
    private int secondaryColor = -1;
    private boolean averageColor;
    private boolean hasFluidColor = true;
    private final List<Material.ComponentRef> components = new ArrayList<>();
    private final EnumSet<Material.Flag> flags = EnumSet.noneOf(Material.Flag.class);
    private String formula;
    private boolean built;

    public MaterialBuilder(ResourceLocation id) {
        this.id = id;
        this.iconSet = MaterialIconSet.DULL.holder();
    }

    public MaterialBuilder dust() { properties.ensureSet(PropertyKey.DUST); return this; }
    public MaterialBuilder dust(int harvestLevel) { return dust(harvestLevel, 0); }
    public MaterialBuilder dust(int harvestLevel, int burnTime) {
        properties.setProperty(PropertyKey.DUST, new DustProperty(harvestLevel, burnTime));
        return this;
    }
    public MaterialBuilder ingot() { properties.ensureSet(PropertyKey.INGOT); return this; }
    public MaterialBuilder ingot(int level) { return ingot(level, 0); }
    public MaterialBuilder ingot(int level, int burn) { solidDust(level, burn); return ingot(); }
    public MaterialBuilder gem() { properties.ensureSet(PropertyKey.GEM); return this; }
    public MaterialBuilder gem(int level) { return gem(level, 0); }
    public MaterialBuilder gem(int level, int burn) { solidDust(level, burn); return gem(); }
    private void solidDust(int level, int burn) {
        var old = properties.getProperty(PropertyKey.DUST);
        properties.replaceDust(old == null ? new DustProperty(level, burn) : new DustProperty(
                old.harvestLevel() == 2 ? level : old.harvestLevel(), old.burnTime() == 0 ? burn : old.burnTime()));
    }
    public MaterialBuilder rawOre() {
        properties.setProperty(PropertyKey.RAW_ORE_COOKING, new PropertyKey.RawOreCooking());
        return this;
    }
    public MaterialBuilder color(int rgb) { return color(rgb, true); }
    public MaterialBuilder color(int rgb, boolean hasFluidColor) {
        this.color = rgb;
        this.hasFluidColor = hasFluidColor;
        return this;
    }
    public MaterialBuilder colorAverage() { averageColor = true; return this; }
    public MaterialBuilder fluid() { return liquid(); }
    public MaterialBuilder liquid() { return liquid(new FluidBuilder()); }
    public MaterialBuilder gas() { return gas(new FluidBuilder()); }
    public MaterialBuilder plasma() { return plasma(new FluidBuilder()); }
    public MaterialBuilder liquid(int temperature) { return liquid(new FluidBuilder().temperature(temperature)); }
    public MaterialBuilder gas(int temperature) { return gas(new FluidBuilder().temperature(temperature)); }
    public MaterialBuilder plasma(int temperature) { return plasma(new FluidBuilder().temperature(temperature)); }
    public MaterialBuilder liquid(FluidBuilder builder) { return fluid(FluidStorageKeys.LIQUID, builder); }
    public MaterialBuilder gas(FluidBuilder builder) { return fluid(FluidStorageKeys.GAS, builder); }
    public MaterialBuilder plasma(FluidBuilder builder) { return fluid(FluidStorageKeys.PLASMA, builder); }
    public MaterialBuilder fluid(FluidStorageKey key, FluidBuilder builder) {
        ensureOpen();
        properties.ensureSet(PropertyKey.FLUID).enqueueRegistration(key, builder);
        return this;
    }
    public MaterialBuilder primaryFluidKey(FluidStorageKey key) {
        ensureOpen();
        properties.ensureSet(PropertyKey.FLUID).setPrimaryKey(key);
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
    public MaterialBuilder components(Object... pairs) {
        if (pairs.length % 2 != 0) throw new IllegalArgumentException("Expected material/quantity pairs for " + id);
        for (int i = 0; i < pairs.length; i += 2) {
            if (!(pairs[i] instanceof FabricRegistrations.Entry<?, ?> entry)
                    || !(pairs[i + 1] instanceof Integer || pairs[i + 1] instanceof Long)) {
                throw new IllegalArgumentException("Expected a material entry and integer quantity for " + id);
            }
            long amount = ((Number) pairs[i + 1]).longValue();
            if (amount <= 0) throw new IllegalArgumentException("Non-positive component quantity for " + id);
            components.add(new Material.ComponentRef(() -> {
                if (!(entry.get() instanceof Material material)) {
                    throw new IllegalStateException("Not a material entry in " + id + ": " + entry.key());
                }
                return material;
            }, amount));
        }
        return this;
    }
    public MaterialBuilder flags(Material.Flag... flags) {
        Collections.addAll(this.flags, flags);
        return this;
    }

    public MaterialBuilder appendFlags(List<Material.Flag> base, Material.Flag... extra) {
        this.flags.addAll(base);
        return flags(extra);
    }
    public MaterialBuilder formula(String value) { return formula(value, true); }
    public MaterialBuilder formula(String value, boolean format) {
        formula = format ? Material.smallNumbers(value, '₀') : value;
        return this;
    }
    private void ensureOpen() {
        if (built) throw new IllegalStateException("Material declaration already built: " + id);
    }

    public Material createMaterial() {
        ensureOpen();
        if (element != null && !components.isEmpty()) throw new IllegalStateException("Element and compound: " + id);
        built = true;
        var resolvedIconSet = iconSet;
        if (iconSet == MaterialIconSet.DULL.holder()) {
            if (properties.hasProperty(PropertyKey.GEM)) resolvedIconSet = MaterialIconSet.GEM_VERTICAL.holder();
            else if (properties.hasProperty(PropertyKey.FLUID) && !properties.hasProperty(PropertyKey.DUST)
                    && !properties.hasProperty(PropertyKey.INGOT)) resolvedIconSet = MaterialIconSet.FLUID.holder();
        }
        return new Material(id, resolvedIconSet, color, secondaryColor, averageColor, hasFluidColor, element, components,
                properties.takeSnapshot(), flags, formula);
    }
}
