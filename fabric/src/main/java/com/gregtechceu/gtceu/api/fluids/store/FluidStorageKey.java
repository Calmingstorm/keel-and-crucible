package com.gregtechceu.gtceu.api.fluids.store;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.fluids.FluidState;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

public final class FluidStorageKey {
    // Match the pinned key map's iteration order, including for dynamic fluid tag additions.
    private static final Map<ResourceLocation, FluidStorageKey> KEYS = new Object2ObjectOpenHashMap<>();

    private final ResourceLocation id;
    private final @Nullable TagKey<Fluid> extraTag;
    private final String iconType;
    private final Function<Material, String> registryName;
    private final Function<Material, String> translation;
    private final FluidState defaultState;
    private final int priority;

    public FluidStorageKey(ResourceLocation id, @Nullable TagKey<Fluid> extraTag, String iconType,
                           Function<Material, String> registryName, Function<Material, String> translation,
                           FluidState defaultState, int priority) {
        this.id = Objects.requireNonNull(id);
        this.extraTag = extraTag;
        this.iconType = Objects.requireNonNull(iconType);
        this.registryName = Objects.requireNonNull(registryName);
        this.translation = Objects.requireNonNull(translation);
        this.defaultState = Objects.requireNonNull(defaultState);
        this.priority = priority;
        if (KEYS.putIfAbsent(id, this) != null) throw new IllegalArgumentException("Duplicate fluid storage key: " + id);
    }

    public static @Nullable FluidStorageKey getByName(ResourceLocation id) {
        FluidStorageKeys.init();
        return KEYS.get(id);
    }

    public static Collection<FluidStorageKey> allKeys() {
        FluidStorageKeys.init();
        return List.copyOf(KEYS.values());
    }

    public ResourceLocation getResourceLocation() { return id; }
    public @Nullable TagKey<Fluid> getExtraTag() { return extraTag; }
    public String getIconType() { return iconType; }
    public FluidState getDefaultFluidState() { return defaultState; }
    public int getRegistrationPriority() { return priority; }
    public String getRegistryNameFor(Material material) { return registryName.apply(material); }
    public String getTranslationKeyFor(Material material) { return translation.apply(material); }

    @Override public int hashCode() { return id.hashCode(); }
    @Override public boolean equals(Object other) { return other instanceof FluidStorageKey key && id.equals(key.id); }
    @Override public String toString() { return id.toString(); }
}
