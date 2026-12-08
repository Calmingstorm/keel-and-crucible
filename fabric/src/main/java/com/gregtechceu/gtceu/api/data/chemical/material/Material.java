package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.DustProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.mojang.serialization.Codec;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToLongFunction;

/** A finalized GT material. This port currently admits only declarations whose properties are supported. */
public final class Material {
    public static final Codec<Material> CODEC = FabricRegistryBootstrap.MATERIALS.byNameCodec();
    public static final StreamCodec<RegistryFriendlyByteBuf, Material> STREAM_CODEC =
            ByteBufCodecs.registry(FabricRegistryBootstrap.MATERIAL);

    public enum Flag {
        DISABLE_DECOMPOSITION, DECOMPOSITION_BY_ELECTROLYZING, STICKY, FLAMMABLE, EXPLOSIVE
    }

    private final ResourceLocation id;
    private final Holder<MaterialIconSet> iconSet;
    private final int color;
    private final int secondaryColor;
    private final Holder<Element> element;
    private final List<MaterialStack> components;
    private final DustProperty dust;
    private final FluidProperty fluid;
    private final Set<Flag> flags;
    private final String formula;

    Material(ResourceLocation id, Holder<MaterialIconSet> iconSet, int color, int secondaryColor,
             @Nullable Holder<Element> element, List<MaterialStack> components, @Nullable DustProperty dust,
             @Nullable FluidProperty fluid, Set<Flag> flags) {
        this.id = id;
        this.iconSet = iconSet;
        this.color = color;
        this.secondaryColor = secondaryColor;
        this.element = element;
        this.components = List.copyOf(components);
        this.dust = dust;
        this.fluid = fluid;

        // Native verifyMaterialInitial picks electrolyzing for compounds with at least one non-ingot
        // component, unless decomposition was explicitly chosen or disabled. All admitted components are dusts.
        var verifiedFlags = EnumSet.noneOf(Flag.class);
        verifiedFlags.addAll(flags);
        if (!this.components.isEmpty() && !verifiedFlags.contains(Flag.DISABLE_DECOMPOSITION)) {
            verifiedFlags.add(Flag.DECOMPOSITION_BY_ELECTROLYZING);
        }
        this.flags = Set.copyOf(verifiedFlags);
        this.formula = element != null ? element.value().symbol() : String.join("", components.stream()
                .map(MaterialStack::toString).toList());
    }

    public ResourceLocation getResourceLocation() { return id; }
    public ResourceKey<Material> getKey() { return ResourceKey.create(FabricRegistryBootstrap.MATERIAL, id); }
    public Holder.Reference<Material> getRegistryHolder() {
        return FabricRegistryBootstrap.MATERIALS.getHolderOrThrow(getKey());
    }
    public String getName() { return id.getPath(); }
    public String getModid() { return id.getNamespace(); }
    public Component getLocalizedName() { return Component.translatable(id.toLanguageKey("material")); }
    public MaterialIconSet getMaterialIconSet() { return iconSet.value(); }
    public @Nullable DustProperty getDustProperty() { return dust; }
    public @Nullable FluidProperty getFluidProperty() { return fluid; }
    public boolean hasFluid() { return fluid != null; }
    public @Nullable GTFluid getFluid() { return fluid == null ? null : fluid.get(); }
    public int getMaterialRGB() { return color; }
    public List<MaterialStack> getMaterialComponents() { return components; }
    public boolean hasFlag(Flag flag) { return flags.contains(flag); }
    public String getChemicalFormula() { return formula; }

    public @Nullable Element getElement() { return element == null ? null : element.value(); }
    public boolean isRadioactive() {
        if (element != null) return element.value().halfLifeSeconds() >= 0;
        return components.stream().anyMatch(component -> component.material().isRadioactive());
    }

    public long getProtons() { return atomicValue(Element::protons, Material::getProtons, 43); }
    public long getNeutrons() { return atomicValue(Element::neutrons, Material::getNeutrons, 55); }
    public long getMass() { return atomicValue(Element::mass, Material::getMass, 98); }

    private long atomicValue(ToLongFunction<Element> elementValue, ToLongFunction<Material> materialValue,
                             long unknownCompositionDefault) {
        if (element != null) return elementValue.applyAsLong(element.value());
        if (components.isEmpty()) return unknownCompositionDefault;
        long total = 0;
        long amount = 0;
        for (var component : components) {
            total += component.amount() * materialValue.applyAsLong(component.material());
            amount += component.amount();
        }
        return total / amount;
    }

    public int getLayerARGB(int layer) {
        if (layer < -100) layer = -layer - 101; // Native emissive-layer encoding.
        return switch (layer) {
            case 0 -> color | 0xff000000;
            case 1 -> (secondaryColor == -1 ? color : secondaryColor) | 0xff000000;
            default -> -1;
        };
    }

    @Override
    public boolean equals(Object other) { return other instanceof Material material && id.equals(material.id); }
    @Override
    public int hashCode() { return id.hashCode(); }
    @Override
    public String toString() { return id.toString(); }
}
