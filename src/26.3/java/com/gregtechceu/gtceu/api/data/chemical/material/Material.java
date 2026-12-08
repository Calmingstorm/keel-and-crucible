package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.FormulaFormatting;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlag;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.DustProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.IMaterialProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.MaterialProperties;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.DeferredMaterialStack;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.ToLongFunction;

/** Registered chemical material. Property families outside the active 26.3 closure are not exposed here. */
@SuppressWarnings("unused")
public final class Material {

    @Getter
    private final MaterialInfo materialInfo;
    @Getter
    private final MaterialProperties properties;
    @Getter
    private final MaterialFlags flags;
    @Getter
    private final List<TagKey<Item>> itemTags = new ArrayList<>();
    private @Nullable String chemicalFormula;
    private boolean inheritedPropertiesResolved;

    public Material(MaterialInfo materialInfo, MaterialProperties properties, MaterialFlags flags) {
        this.materialInfo = materialInfo;
        this.properties = properties;
        this.flags = flags;
        this.properties.setMaterial(this);
    }

    public Identifier getResourceLocation() {
        return materialInfo.resourceLocation;
    }

    public ResourceKey<Material> getKey() {
        return ResourceKey.create(GTRegistries.Keys.MATERIAL, getResourceLocation());
    }

    public Holder<Material> getRegistryHolder() {
        return GTRegistries.MATERIALS.getOrThrow(getKey());
    }

    public String getName() {
        return getResourceLocation().getPath();
    }

    public String getModid() {
        return getResourceLocation().getNamespace();
    }

    public String getUnlocalizedName() {
        return getResourceLocation().toLanguageKey("material");
    }

    public MutableComponent getLocalizedName() {
        return Component.translatable(getUnlocalizedName());
    }

    public String getChemicalFormula() {
        if (chemicalFormula == null) chemicalFormula = calculateChemicalFormula();
        return chemicalFormula;
    }

    private String calculateChemicalFormula() {
        Element element = getElement();
        if (element != null) {
            String[] parts = element.symbol().split("-");
            return parts.length > 1 ? parts[0] + FormulaFormatting.superscript(parts[1]) : element.symbol();
        }
        StringBuilder components = new StringBuilder();
        for (MaterialStack component : getMaterialComponents()) components.append(component);
        return components.toString();
    }

    public Material setFormula(String formula) {
        return setFormula(formula, true);
    }

    public Material setFormula(String formula, boolean withFormatting) {
        this.chemicalFormula = withFormatting ? FormulaFormatting.subscript(formula) : formula;
        return this;
    }

    public ImmutableList<MaterialStack> getMaterialComponents() {
        return materialInfo.getComponentList();
    }

    public boolean isElement() {
        return materialInfo.element != null;
    }

    public @Nullable Element getElement() {
        return materialInfo.element == null ? null : materialInfo.element.value();
    }

    public boolean isRadioactive() {
        Element element = getElement();
        if (element != null) return element.halfLifeSeconds() >= 0;
        for (MaterialStack component : getMaterialComponents()) {
            if (component.material().isRadioactive()) return true;
        }
        return false;
    }

    public long getProtons() {
        return atomicValue(Element::protons, Material::getProtons, 43);
    }

    public long getNeutrons() {
        return atomicValue(Element::neutrons, Material::getNeutrons, 55);
    }

    public long getMass() {
        return atomicValue(Element::mass, Material::getMass, 98);
    }

    private long atomicValue(ToLongFunction<Element> fromElement, ToLongFunction<Material> fromMaterial, long fallback) {
        Element element = getElement();
        if (element != null) return fromElement.applyAsLong(element);
        if (getMaterialComponents().isEmpty()) return fallback;
        long total = 0, amount = 0;
        for (MaterialStack component : getMaterialComponents()) {
            if (component.isEmpty()) continue;
            amount += component.amount();
            total += component.amount() * fromMaterial.applyAsLong(component.material());
        }
        return amount == 0 ? 0 : total / amount;
    }

    public void addFlags(MaterialFlag... flags) {
        if (GTRegistries.MATERIALS.isFrozen()) {
            throw new IllegalStateException("Cannot add flag to material when registry is frozen!");
        }
        this.flags.addFlags(flags);
    }

    public boolean hasFlag(MaterialFlag flag) {
        return flags.hasFlag(flag);
    }

    public boolean hasFlags(MaterialFlag... flags) {
        return Arrays.stream(flags).allMatch(this::hasFlag);
    }

    public boolean hasAnyOfFlags(MaterialFlag... flags) {
        return Arrays.stream(flags).anyMatch(this::hasFlag);
    }

    @Contract(pure = true)
    public boolean hasProperty(PropertyKey<?> key) {
        return properties.hasProperty(key);
    }

    @Contract(pure = true)
    public <T extends IMaterialProperty> @Nullable T getProperty(PropertyKey<T> key) {
        return properties.getProperty(key);
    }

    @Contract(pure = true)
    public <T extends IMaterialProperty> T getPropertyOrThrow(PropertyKey<T> key) {
        return properties.getPropertyOrThrow(key);
    }

    public <T extends IMaterialProperty> void removeProperty(PropertyKey<T> key) {
        properties.removeProperty(key);
    }

    public <T extends IMaterialProperty> void setProperty(PropertyKey<T> key, T property) {
        if (GTRegistries.MATERIALS.isFrozen()) {
            throw new IllegalStateException("Cannot add properties to a Material when registry is frozen!");
        }
        properties.setProperty(key, property);
    }

    public boolean hasFluid() {
        return hasProperty(PropertyKey.FLUID);
    }

    public @Nullable Fluid getFluid() {
        FluidProperty property = getProperty(PropertyKey.FLUID);
        return property == null ? null : property.get(property.getPrimaryKey());
    }

    public @Nullable Fluid getFluid(FluidStorageKey key) {
        FluidProperty property = getProperty(PropertyKey.FLUID);
        return property == null ? null : property.get(key);
    }

    public boolean isSolid() {
        return hasProperty(PropertyKey.INGOT) || hasProperty(PropertyKey.GEM);
    }

    public int getBlockHarvestLevel() {
        DustProperty dustProperty = getProperty(PropertyKey.DUST);
        if (dustProperty == null) {
            throw new IllegalArgumentException("Material " + getResourceLocation() + " does not have a harvest level!");
        }
        int harvestLevel = dustProperty.getHarvestLevel();
        return harvestLevel > 0 ? harvestLevel - 1 : harvestLevel;
    }

    public void setMaterialARGB(int materialRGB) {
        materialInfo.colors.set(0, materialRGB);
    }

    public void setMaterialSecondaryARGB(int materialRGB) {
        materialInfo.colors.set(1, materialRGB);
    }

    public int getLayerARGB(int layerIndex) {
        // Emissive tint indices use -(layer + 101).
        if (layerIndex < -100) layerIndex = -layerIndex - 101;
        if (layerIndex >= materialInfo.colors.size() || layerIndex < 0) return -1;
        int layerColor = getMaterialARGB(layerIndex);
        return layerColor != -1 || layerIndex == 0 ? layerColor : getMaterialARGB();
    }

    public int getMaterialARGB() {
        return getMaterialARGB(0);
    }

    public int getMaterialSecondaryARGB() {
        return getMaterialARGB(1);
    }

    public int getMaterialARGB(int index) {
        return getMaterialRGB(index) | 0xff000000;
    }

    public int getMaterialRGB() {
        return getMaterialRGB(0);
    }

    public int getMaterialRGB(int index) {
        return materialInfo.colors.getInt(index);
    }

    public int getMaterialSecondaryRGB() {
        return getMaterialRGB(1);
    }

    public boolean hasFluidColor() {
        return materialInfo.hasFluidColor;
    }

    public MaterialIconSet getMaterialIconSet() {
        return materialInfo.iconSet.value();
    }

    private void calculateDecompositionType() {
        if (!getMaterialComponents().isEmpty() &&
                !hasAnyOfFlags(MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING,
                        MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING, MaterialFlags.DISABLE_DECOMPOSITION)) {
            boolean allMetals = true;
            for (MaterialStack component : getMaterialComponents()) {
                allMetals &= component.material().hasProperty(PropertyKey.INGOT);
            }
            flags.addFlags(allMetals ? MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING :
                    MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING);
        }
    }

    private void resolveInheritedProperties() {
        if (inheritedPropertiesResolved) return;
        if (getMaterialRGB() == -1) {
            if (!materialInfo.useAverageRGB || getMaterialComponents().isEmpty()) {
                setMaterialARGB(0xffffff);
            } else {
                long color = 0, amount = 0;
                for (MaterialStack component : getMaterialComponents()) {
                    Material material = component.material();
                    material.resolveInheritedProperties();
                    color += material.getMaterialARGB() * component.amount();
                    amount += component.amount();
                }
                setMaterialARGB(Math.clamp(color / amount, Integer.MIN_VALUE, Integer.MAX_VALUE));
            }
        }
        inheritedPropertiesResolved = true;
    }

    /** Validate declaration-time properties and flags before the material modification event. */
    @ApiStatus.Internal
    public void verifyMaterialInitial() {
        properties.verify();
        flags.verify(this);
        calculateDecompositionType();
    }

    /** Revalidate event mutations and resolve inherited data before NeoForge's registry freeze. */
    @ApiStatus.Internal
    public void verifyMaterialFinal() {
        properties.verify();
        flags.verify(this);
        resolveInheritedProperties();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Material material && Objects.equals(getResourceLocation(), material.getResourceLocation());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(getResourceLocation());
    }

    @Override
    public String toString() {
        return getResourceLocation().toString();
    }

    @Accessors(chain = true)
    public static class MaterialInfo {

        private final Identifier resourceLocation;
        @Getter
        @Setter
        private IntList colors = IntArrayList.of(-1, -1);
        @Getter
        @Setter
        private boolean hasFluidColor = true;
        @Getter
        @Setter
        private Holder<MaterialIconSet> iconSet = MaterialIconSet.DULL;
        @Getter
        @Setter
        private @Nullable Holder<Element> element;
        @Getter
        @Setter
        private boolean useAverageRGB;
        private @Nullable ImmutableList<MaterialStack> resolvedComponentList;
        private ImmutableList<DeferredMaterialStack> unresolvedComponentList = ImmutableList.of();

        public MaterialInfo(Identifier resourceLocation) {
            this.resourceLocation = resourceLocation;
        }

        public void verifyInfo(MaterialProperties properties) {
            if (iconSet != MaterialIconSet.DULL) return;
            if (properties.hasProperty(PropertyKey.GEM)) {
                iconSet = MaterialIconSet.GEM_VERTICAL;
            } else if (!properties.hasProperty(PropertyKey.DUST) && !properties.hasProperty(PropertyKey.INGOT)
                    && !properties.hasProperty(PropertyKey.POLYMER) && properties.hasProperty(PropertyKey.FLUID)) {
                iconSet = MaterialIconSet.FLUID;
            }
        }

        public ImmutableList<MaterialStack> getComponentList() {
            if (resolvedComponentList == null) {
                resolvedComponentList = unresolvedComponentList.stream().map(DeferredMaterialStack::toMatStack)
                        .collect(ImmutableList.toImmutableList());
            }
            return resolvedComponentList;
        }

        public MaterialInfo setComponents(List<DeferredMaterialStack> components) {
            this.unresolvedComponentList = ImmutableList.copyOf(components);
            this.resolvedComponentList = null;
            return this;
        }
    }
}
