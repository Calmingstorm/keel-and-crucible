package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.DustProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.IMaterialProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.MaterialProperties;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.mojang.serialization.Codec;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

/** A finalized GT material. This port currently admits only declarations whose properties are supported. */
public final class Material {
    public static final Codec<Material> CODEC = FabricRegistryBootstrap.MATERIALS.byNameCodec();
    public static final StreamCodec<RegistryFriendlyByteBuf, Material> STREAM_CODEC =
            ByteBufCodecs.registry(FabricRegistryBootstrap.MATERIAL);

    public enum Flag {
        DISABLE_MATERIAL_RECIPES, DISABLE_DECOMPOSITION, DECOMPOSITION_BY_ELECTROLYZING,
        DECOMPOSITION_BY_CENTRIFUGING, STICKY, FLAMMABLE, EXPLOSIVE, PHOSPHORESCENT, FIRE_RESISTANT,
        GENERATE_PLATE(PropertyKey.DUST), GENERATE_DENSE(PropertyKey.DUST, GENERATE_PLATE),
        GENERATE_ROD(PropertyKey.DUST), GENERATE_BOLT_SCREW(PropertyKey.DUST, GENERATE_ROD),
        GENERATE_FRAME(PropertyKey.DUST, GENERATE_ROD), GENERATE_GEAR(PropertyKey.DUST, GENERATE_PLATE, GENERATE_ROD),
        GENERATE_LONG_ROD(PropertyKey.DUST, GENERATE_ROD), FORCE_GENERATE_BLOCK(PropertyKey.DUST),
        EXCLUDE_BLOCK_CRAFTING_RECIPES(PropertyKey.DUST), EXCLUDE_PLATE_COMPRESSOR_RECIPE(PropertyKey.DUST, GENERATE_PLATE),
        EXCLUDE_BLOCK_CRAFTING_BY_HAND_RECIPES(PropertyKey.DUST), MORTAR_GRINDABLE(PropertyKey.DUST),
        NO_WORKING(PropertyKey.DUST), NO_SMASHING(PropertyKey.DUST), NO_SMELTING(PropertyKey.DUST),
        NO_ORE_SMELTING(PropertyKey.DUST), BLAST_FURNACE_CALCITE_DOUBLE(PropertyKey.DUST),
        BLAST_FURNACE_CALCITE_TRIPLE(PropertyKey.DUST), SOLDER_MATERIAL(PropertyKey.FLUID),
        SOLDER_MATERIAL_BAD(PropertyKey.FLUID), SOLDER_MATERIAL_GOOD(PropertyKey.FLUID),
        GENERATE_FOIL(PropertyKey.INGOT, GENERATE_PLATE), GENERATE_RING(PropertyKey.INGOT, GENERATE_ROD),
        GENERATE_SPRING(PropertyKey.INGOT, GENERATE_LONG_ROD), GENERATE_SPRING_SMALL(PropertyKey.INGOT, GENERATE_ROD),
        GENERATE_SMALL_GEAR(PropertyKey.INGOT, GENERATE_PLATE, GENERATE_ROD),
        GENERATE_FINE_WIRE(PropertyKey.INGOT, GENERATE_FOIL),
        GENERATE_ROTOR(PropertyKey.INGOT, GENERATE_BOLT_SCREW, GENERATE_RING, GENERATE_PLATE),
        GENERATE_ROUND(PropertyKey.INGOT), IS_MAGNETIC(PropertyKey.INGOT),
        CRYSTALLIZABLE(PropertyKey.GEM), GENERATE_LENS(PropertyKey.GEM, GENERATE_PLATE);

        public static final List<Flag> STD_METAL = List.of(GENERATE_PLATE);
        public static final List<Flag> EXT_METAL = List.of(GENERATE_PLATE, GENERATE_ROD);
        public static final List<Flag> EXT2_METAL = List.of(GENERATE_PLATE, GENERATE_ROD, GENERATE_LONG_ROD, GENERATE_BOLT_SCREW);

        private final PropertyKey<?> property;
        private final List<Flag> dependencies;

        Flag() { this(null); }
        Flag(@Nullable PropertyKey<?> property, Flag... dependencies) {
            this.property = property;
            this.dependencies = List.of(dependencies);
        }

        private void verify(Material material) {
            if (property != null && !material.hasProperty(property)) {
                throw new IllegalStateException("Missing property " + property + " for flag " + this + " on " + material);
            }
            for (var dependency : dependencies) {
                material.flags.add(dependency);
                dependency.verify(material);
            }
        }
    }

    record ComponentRef(Supplier<Material> material, long amount) {
        MaterialStack resolve() { return new MaterialStack(material.get(), amount); }
    }

    private enum Stage { DECLARED, VERIFIED, FINALIZING, FINALIZED }

    private final ResourceLocation id;
    private final Holder<MaterialIconSet> iconSet;
    private int color;
    private final int secondaryColor;
    private final Holder<Element> element;
    private final boolean averageColor;
    private final boolean hasFluidColor;
    private List<ComponentRef> unresolvedComponents;
    private List<MaterialStack> components = List.of();
    private final MaterialProperties properties;
    private final EnumSet<Flag> flags;
    private String formula;
    private Stage stage = Stage.DECLARED;

    Material(ResourceLocation id, Holder<MaterialIconSet> iconSet, int color, int secondaryColor,
             boolean averageColor, boolean hasFluidColor,
             @Nullable Holder<Element> element, List<ComponentRef> components, MaterialProperties properties,
             EnumSet<Flag> flags, @Nullable String formula) {
        this.id = id;
        this.iconSet = iconSet;
        this.color = color;
        this.secondaryColor = secondaryColor;
        this.element = element;
        this.averageColor = averageColor;
        this.hasFluidColor = hasFluidColor;
        this.unresolvedComponents = List.copyOf(components);
        this.properties = properties;
        this.flags = flags.clone();
        this.formula = formula;
    }

    void verifyProperties() { properties.verify(); }

    void verifyInitial() {
        if (stage != Stage.DECLARED) throw new IllegalStateException("Already verified: " + id);
        components = unresolvedComponents.stream().map(ComponentRef::resolve).toList();
        unresolvedComponents = List.of();
        verifyFlags();
        if (!components.isEmpty() && !hasFlag(Flag.DISABLE_DECOMPOSITION)
                && !hasFlag(Flag.DECOMPOSITION_BY_ELECTROLYZING) && !hasFlag(Flag.DECOMPOSITION_BY_CENTRIFUGING)) {
            flags.add(components.stream().allMatch(stack -> stack.material().hasIngotProperty())
                    ? Flag.DECOMPOSITION_BY_CENTRIFUGING : Flag.DECOMPOSITION_BY_ELECTROLYZING);
        }
        stage = Stage.VERIFIED;
    }

    private void verifyFlags() { List.copyOf(flags).forEach(flag -> flag.verify(this)); }

    void verifyFinal() {
        if (stage == Stage.FINALIZED) return;
        if (stage != Stage.VERIFIED) throw new IllegalStateException("Unverified or cyclic composition at " + id);
        stage = Stage.FINALIZING;
        verifyFlags();
        components.forEach(component -> component.material().verifyFinal());
        if (color == -1) {
            color = 0xffffff;
            if (averageColor && !components.isEmpty()) {
                long sum = 0, count = 0;
                for (var component : components) {
                    sum = Math.addExact(sum, Math.multiplyExact(component.material().getLayerARGB(0), component.amount()));
                    count = Math.addExact(count, component.amount());
                }
                color = (int) (sum / count);
            }
        }
        if (formula == null) {
            if (element != null) {
                String symbol = element.value().symbol();
                int separator = symbol.indexOf('-');
                formula = separator < 0 ? symbol : symbol.substring(0, separator) + smallNumbers(symbol.substring(separator + 1), '⁰');
            } else {
                var result = new StringBuilder();
                components.forEach(result::append);
                formula = result.toString();
            }
        }
        properties.freeze();
        stage = Stage.FINALIZED;
    }

    static String smallNumbers(String value, char base) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            result.append(c < '0' || c > '9' ? c : base == '⁰' ? "⁰¹²³⁴⁵⁶⁷⁸⁹".charAt(c - '0') : (char) (base + c - '0'));
        }
        return result.toString();
    }

    public void requireFinalized() {
        if (stage != Stage.FINALIZED) throw new IllegalStateException("Material not finalized: " + id);
    }

    public void addFlags(Flag... additions) {
        requirePostEdit();
        java.util.Collections.addAll(flags, additions);
    }
    public Material setFormula(String value) { return setFormula(value, true); }
    public Material setFormula(String value, boolean format) {
        requirePostEdit();
        formula = format ? smallNumbers(value, '₀') : java.util.Objects.requireNonNull(value);
        return this;
    }
    public <T extends IMaterialProperty> void setProperty(PropertyKey<T> key, T value) {
        requirePostEdit();
        properties.setProperty(key, value);
    }
    private void requirePostEdit() {
        if (stage != Stage.VERIFIED) throw new IllegalStateException("Material is outside its post-edit phase: " + id);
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
    public <T extends IMaterialProperty> @Nullable T getProperty(PropertyKey<T> key) { return properties.getProperty(key); }
    public boolean hasProperty(PropertyKey<?> key) { return properties.hasProperty(key); }
    public @Nullable DustProperty getDustProperty() { return getProperty(PropertyKey.DUST); }
    public @Nullable FluidProperty getFluidProperty() { return getProperty(PropertyKey.FLUID); }
    public boolean hasIngotProperty() { return hasProperty(PropertyKey.INGOT); }
    public boolean hasGemProperty() { return hasProperty(PropertyKey.GEM); }
    public boolean hasRawOreProperty() { return hasProperty(PropertyKey.RAW_ORE_COOKING); }
    public boolean hasFluid() { return hasProperty(PropertyKey.FLUID); }
    public @Nullable Fluid getFluid() { var fluid = getFluidProperty(); return fluid == null ? null : fluid.get(); }
    public @Nullable Fluid getFluid(FluidStorageKey key) {
        var fluid = getFluidProperty();
        return fluid == null ? null : fluid.get(key);
    }
    public int getMaterialRGB() { return color; }
    public boolean hasFluidColor() { return hasFluidColor; }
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
