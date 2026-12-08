package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class MaterialProperties {

    private static final Set<PropertyKey<?>> baseTypes = new HashSet<>(List.of(
            PropertyKey.DUST, PropertyKey.INGOT, PropertyKey.GEM, PropertyKey.FLUID, PropertyKey.EMPTY));

    public static void addBaseType(PropertyKey<?> baseTypeKey) {
        baseTypes.add(baseTypeKey);
    }

    private final Map<PropertyKey<?>, IMaterialProperty> propertyMap = new HashMap<>();
    @Getter
    @Setter
    private Material material;

    public boolean isEmpty() {
        return propertyMap.isEmpty();
    }

    @Contract(pure = true)
    public <T extends IMaterialProperty> @Nullable T getProperty(PropertyKey<T> key) {
        return key.cast(propertyMap.get(key));
    }

    @Contract(pure = true)
    public <T extends IMaterialProperty> T getPropertyOrThrow(PropertyKey<T> key) {
        return Objects.requireNonNull(getProperty(key), "Material missing %s property".formatted(key));
    }

    @Contract(pure = true)
    public boolean hasProperty(PropertyKey<?> key) {
        return propertyMap.containsKey(key);
    }

    public <T extends IMaterialProperty> void setProperty(PropertyKey<T> key, T value) {
        if (value == null) throw new IllegalArgumentException("Material Property must not be null!");
        if (!key.getType().isInstance(value)) {
            throw new IllegalArgumentException("Material Property must be of the same type as the property key!");
        }
        if (hasProperty(key)) throw new IllegalArgumentException("Material Property " + key + " already registered!");
        propertyMap.put(key, value);
        if (!PropertyKey.EMPTY.equals(key)) propertyMap.remove(PropertyKey.EMPTY);
    }

    public <T extends IMaterialProperty> void removeProperty(PropertyKey<T> key) {
        if (propertyMap.remove(key) == null) {
            throw new IllegalArgumentException("Material Property " + key + " not present!");
        }
        if (propertyMap.isEmpty()) propertyMap.put(PropertyKey.EMPTY, PropertyKey.EMPTY.constructDefault());
    }

    public <T extends IMaterialProperty> T ensureSet(PropertyKey<T> key, boolean verify) {
        // As on main, verification runs through the phase-wide fixed point, not from this call.
        return ensureSet(key);
    }

    public <T extends IMaterialProperty> T ensureSet(PropertyKey<T> key) {
        if (!hasProperty(key)) setProperty(key, key.constructDefault());
        return getPropertyOrThrow(key);
    }

    public void verify() {
        List<IMaterialProperty> previous;
        do {
            previous = new ArrayList<>(propertyMap.values());
            previous.forEach(property -> property.verifyProperty(this));
        } while (previous.size() != propertyMap.size());

        if (propertyMap.keySet().stream().noneMatch(baseTypes::contains)) {
            if (!propertyMap.isEmpty()) {
                throw new IllegalArgumentException("Material must have at least one of: " + baseTypes + " specified!");
            }
            GTCEu.LOGGER.debug("Creating empty placeholder Material {}", material);
            propertyMap.put(PropertyKey.EMPTY, PropertyKey.EMPTY.constructDefault());
        }
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        propertyMap.keySet().forEach(key -> text.append(key).append('\n'));
        return text.toString();
    }
}
