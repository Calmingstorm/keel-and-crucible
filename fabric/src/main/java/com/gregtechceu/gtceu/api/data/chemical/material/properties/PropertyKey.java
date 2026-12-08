package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import java.util.function.Supplier;

/** Typed identity of a supported property, with its native default. */
public final class PropertyKey<T extends IMaterialProperty> {
    public static final PropertyKey<EmptyProperty> EMPTY = new PropertyKey<>("empty", EmptyProperty.class, EmptyProperty::new);
    public static final PropertyKey<DustProperty> DUST = new PropertyKey<>("dust", DustProperty.class, DustProperty::new);
    public static final PropertyKey<IngotProperty> INGOT = new PropertyKey<>("ingot", IngotProperty.class, IngotProperty::new);
    public static final PropertyKey<GemProperty> GEM = new PropertyKey<>("gem", GemProperty.class, GemProperty::new);
    public static final PropertyKey<FluidProperty> FLUID = new PropertyKey<>("fluid", FluidProperty.class, FluidProperty::new);
    // F11 consumes only eligibility for cooking raw ore, not the ore generation property.
    public static final PropertyKey<RawOreCooking> RAW_ORE_COOKING =
            new PropertyKey<>("raw_ore_cooking", RawOreCooking.class, RawOreCooking::new);

    private final String name;
    private final Class<T> type;
    private final Supplier<T> constructor;

    private PropertyKey(String name, Class<T> type, Supplier<T> constructor) {
        this.name = name;
        this.type = type;
        this.constructor = constructor;
    }

    T cast(IMaterialProperty value) { return type.cast(value); }
    T constructDefault() { return constructor.get(); }
    @Override public String toString() { return name; }

    public record EmptyProperty() implements IMaterialProperty {}
    public record IngotProperty() implements IMaterialProperty {
        @Override public void verifyProperty(MaterialProperties properties) {
            properties.ensureSet(DUST);
            if (properties.hasProperty(GEM)) throw new IllegalStateException("Material is both ingot and gem");
        }
    }
    public record GemProperty() implements IMaterialProperty {
        @Override public void verifyProperty(MaterialProperties properties) { properties.ensureSet(DUST); }
    }
    public record RawOreCooking() implements IMaterialProperty {
        @Override public void verifyProperty(MaterialProperties properties) {
            if (!properties.hasProperty(INGOT)) throw new IllegalStateException("Raw ore cooking requires an ingot");
        }
    }
}
