package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class MaterialProperties {
    private final Map<PropertyKey<?>, IMaterialProperty> properties = new LinkedHashMap<>();
    private boolean frozen;

    public MaterialProperties takeSnapshot() {
        var snapshot = new MaterialProperties();
        snapshot.properties.putAll(properties);
        return snapshot;
    }

    public void replaceDust(DustProperty dust) {
        if (frozen) throw new IllegalStateException("Material properties already finalized");
        properties.put(PropertyKey.DUST, Objects.requireNonNull(dust));
        properties.remove(PropertyKey.EMPTY);
    }

    public <T extends IMaterialProperty> T getProperty(PropertyKey<T> key) { return key.cast(properties.get(key)); }
    public boolean hasProperty(PropertyKey<?> key) { return properties.containsKey(key); }

    public <T extends IMaterialProperty> void setProperty(PropertyKey<T> key, T value) {
        if (frozen) throw new IllegalStateException("Material properties already finalized");
        if (key == PropertyKey.EMPTY) throw new IllegalArgumentException("Empty is a verification result");
        if (properties.putIfAbsent(key, key.cast(Objects.requireNonNull(value))) != null) {
            throw new IllegalArgumentException("Duplicate material property: " + key);
        }
        properties.remove(PropertyKey.EMPTY);
    }

    public <T extends IMaterialProperty> T ensureSet(PropertyKey<T> key) {
        T property = getProperty(key);
        if (property == null) {
            property = key.constructDefault();
            setProperty(key, property);
        }
        return property;
    }

    public void verify() {
        List<IMaterialProperty> pass;
        do {
            pass = List.copyOf(properties.values());
            pass.forEach(property -> property.verifyProperty(this));
        } while (pass.size() != properties.size());
        if (properties.isEmpty()) properties.put(PropertyKey.EMPTY, PropertyKey.EMPTY.constructDefault());
        if (List.of(PropertyKey.EMPTY, PropertyKey.DUST, PropertyKey.FLUID, PropertyKey.INGOT, PropertyKey.GEM)
                .stream().noneMatch(this::hasProperty)) {
            throw new IllegalStateException("Material has no base property: " + properties.keySet());
        }
    }

    public void freeze() {
        var fluid = getProperty(PropertyKey.FLUID);
        if (fluid != null) fluid.freezeDefinition();
        frozen = true;
    }
}
