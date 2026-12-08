package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlag;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.*;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.DeferredMaterialStack;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.registry.registrate.builder.RegistrateMaterialBuilderWrapper;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/** The material declaration API for the property families active on 26.3. */
@SuppressWarnings({ "UnusedReturnValue", "unused" })
public class MaterialBuilder {

    private final Identifier resourceLocation;
    private final Material.MaterialInfo materialInfo;
    private final MaterialProperties properties = new MaterialProperties();
    private final MaterialFlags flags = new MaterialFlags();
    private final @Nullable RegistrateMaterialBuilderWrapper registrateBuilder;
    private final List<TagKey<Item>> itemTags = new ArrayList<>();
    private @Nullable String formula;
    private boolean formatFormula = true;
    private List<DeferredMaterialStack> compositionSupplier = new ArrayList<>();

    public MaterialBuilder(Identifier id, @Nullable RegistrateMaterialBuilderWrapper registrateBuilder) {
        this.resourceLocation = id;
        this.registrateBuilder = registrateBuilder;
        if (id.getPath().endsWith("_")) {
            throw new IllegalArgumentException("Material name cannot end with a '_'!");
        }
        materialInfo = new Material.MaterialInfo(id);
    }

    public MaterialBuilder(Identifier id) {
        this(id, null);
    }

    public MaterialBuilder lang(String name) {
        if (registrateBuilder == null) {
            GTCEu.LOGGER.warn("Cannot set lang value for material if builder is not attached to registrate builder");
            return this;
        }
        registrateBuilder.lang(Material::getUnlocalizedName, name);
        return this;
    }

    public <T extends IMaterialProperty> MaterialBuilder property(PropertyKey<T> key, T value) {
        properties.setProperty(key, value);
        return this;
    }

    public <T extends IMaterialProperty> MaterialBuilder property(PropertyKey<T> key) {
        properties.ensureSet(key);
        return this;
    }

    public MaterialBuilder gas() {
        return gas(new FluidBuilder());
    }

    public MaterialBuilder gas(FluidBuilder builder) {
        return fluid(FluidStorageKeys.GAS, builder.state(FluidState.GAS));
    }

    public MaterialBuilder gas(int temperature) {
        return gas(new FluidBuilder().temperature(temperature));
    }

    public MaterialBuilder liquid() {
        return liquid(new FluidBuilder());
    }

    public MaterialBuilder liquid(FluidBuilder builder) {
        return fluid(FluidStorageKeys.LIQUID, builder.state(FluidState.LIQUID));
    }

    public MaterialBuilder liquid(int temperature) {
        return liquid(new FluidBuilder().temperature(temperature));
    }

    public MaterialBuilder fluid() {
        return liquid();
    }

    public MaterialBuilder fluid(FluidStorageKey key, FluidState state) {
        return fluid(key, new FluidBuilder().state(state));
    }

    public MaterialBuilder fluid(FluidStorageKey key, FluidBuilder builder) {
        return property(PropertyKey.FLUID, new FluidProperty(key, builder.settings()));
    }

    public MaterialBuilder ore() {
        properties.ensureSet(PropertyKey.ORE);
        return this;
    }

    @SafeVarargs
    public final MaterialBuilder oreByproducts(Holder<Material>... byproducts) {
        properties.ensureSet(PropertyKey.ORE).setOreByProducts(byproducts);
        return this;
    }

    public MaterialBuilder dust() {
        return property(PropertyKey.DUST);
    }

    public MaterialBuilder dust(int harvestLevel) {
        return dust(harvestLevel, 0);
    }

    public MaterialBuilder dust(int harvestLevel, int burnTime) {
        return property(PropertyKey.DUST, new DustProperty(harvestLevel, burnTime));
    }

    public MaterialBuilder wood() {
        return wood(0, 300);
    }

    public MaterialBuilder wood(int harvestLevel) {
        return wood(harvestLevel, 300);
    }

    public MaterialBuilder wood(int harvestLevel, int burnTime) {
        return dust(harvestLevel, burnTime).property(PropertyKey.WOOD);
    }

    public MaterialBuilder ingot() {
        return property(PropertyKey.INGOT);
    }

    public MaterialBuilder ingot(int harvestLevel) {
        return ingot(harvestLevel, 0);
    }

    public MaterialBuilder ingot(int harvestLevel, int burnTime) {
        solidDust(harvestLevel, burnTime);
        return ingot();
    }

    public MaterialBuilder gem() {
        return property(PropertyKey.GEM);
    }

    public MaterialBuilder gem(int harvestLevel) {
        return gem(harvestLevel, 0);
    }

    public MaterialBuilder gem(int harvestLevel, int burnTime) {
        solidDust(harvestLevel, burnTime);
        return gem();
    }

    private void solidDust(int harvestLevel, int burnTime) {
        DustProperty prop = properties.getProperty(PropertyKey.DUST);
        if (prop == null) dust(harvestLevel, burnTime);
        else {
            if (prop.getHarvestLevel() == 2) prop.setHarvestLevel(harvestLevel);
            if (prop.getBurnTime() == 0) prop.setBurnTime(burnTime);
        }
    }

    public MaterialBuilder polymer() {
        return property(PropertyKey.POLYMER);
    }

    public MaterialBuilder polymer(int harvestLevel) {
        return polymer(harvestLevel, 0);
    }

    public MaterialBuilder polymer(int harvestLevel, int burnTime) {
        DustProperty prop = properties.getProperty(PropertyKey.DUST);
        if (prop == null) dust(harvestLevel, burnTime);
        else if (prop.getHarvestLevel() == 2) prop.setHarvestLevel(harvestLevel);
        return polymer();
    }

    public MaterialBuilder burnTime(int burnTime) {
        properties.ensureSet(PropertyKey.DUST).setBurnTime(burnTime);
        return this;
    }

    public MaterialBuilder color(int color) {
        return color(color, true);
    }

    public MaterialBuilder color(int color, boolean hasFluidColor) {
        materialInfo.getColors().set(0, color);
        materialInfo.setHasFluidColor(hasFluidColor);
        return this;
    }

    public MaterialBuilder secondaryColor(int color) {
        materialInfo.getColors().set(1, color);
        return this;
    }

    public MaterialBuilder colorAverage() {
        materialInfo.setUseAverageRGB(true);
        return this;
    }

    public MaterialBuilder iconSet(Holder<MaterialIconSet> iconSet) {
        materialInfo.setIconSet(iconSet);
        return this;
    }

    public MaterialBuilder components(Object... components) {
        Preconditions.checkArgument(components.length % 2 == 0, "Material Components list malformed!");
        Validate.noNullElements(components,
                "Material components array for %s had null element".formatted(resourceLocation.getPath()));
        for (int i = 0; i < components.length; i += 2) {
            @SuppressWarnings("unchecked")
            Holder<Material> component = (Holder<Material>) components[i];
            compositionSupplier.add(new DeferredMaterialStack(component::value, ((Number) components[i + 1]).longValue()));
        }
        return this;
    }

    public MaterialBuilder componentStacks(DeferredMaterialStack... components) {
        compositionSupplier = new ArrayList<>(Arrays.asList(components));
        return this;
    }

    public MaterialBuilder componentStacks(ImmutableList<DeferredMaterialStack> components) {
        compositionSupplier = new ArrayList<>(components);
        return this;
    }

    public MaterialBuilder flags(MaterialFlag... flags) {
        this.flags.addFlags(flags);
        return this;
    }

    public MaterialBuilder appendFlags(Collection<MaterialFlag> base, MaterialFlag... additional) {
        this.flags.addFlags(base.toArray(MaterialFlag[]::new));
        return flags(additional);
    }

    public MaterialBuilder customTags(TagKey<Item> key) {
        itemTags.add(key);
        return this;
    }

    public MaterialBuilder element(Holder<Element> element) {
        materialInfo.setElement(element);
        return this;
    }

    public MaterialBuilder formula(String formula) {
        this.formula = formula;
        return this;
    }

    public MaterialBuilder formula(String formula, boolean withFormatting) {
        this.formula = formula;
        this.formatFormula = withFormatting;
        return this;
    }

    public MaterialBuilder rotorStats(int power, int efficiency, float damage, int durability) {
        return property(PropertyKey.ROTOR, new RotorProperty(power, efficiency, damage, durability));
    }

    public MaterialBuilder arcSmeltInto(Holder<Material> material) {
        properties.ensureSet(PropertyKey.INGOT).setArcSmeltingInto(material);
        return this;
    }

    public MaterialBuilder macerateInto(Holder<Material> material) {
        properties.ensureSet(PropertyKey.INGOT).setMacerateInto(material);
        return this;
    }

    public MaterialBuilder ingotSmeltInto(Holder<Material> material) {
        properties.ensureSet(PropertyKey.INGOT).setSmeltingInto(material);
        return this;
    }

    public MaterialBuilder magneticMaterial(Holder<Material> material) {
        properties.ensureSet(PropertyKey.INGOT).setMagneticMaterial(material);
        return this;
    }

    public Material createMaterial() {
        materialInfo.setComponents(compositionSupplier);
        var material = new Material(materialInfo, properties, flags);
        material.getItemTags().addAll(itemTags);
        if (formula != null) material.setFormula(formula, formatFormula);
        materialInfo.verifyInfo(properties);
        return material;
    }
}
