package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;

import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Phase declarations seal with the material; registered sources are bound separately after finalization. */
@SuppressWarnings("deprecation") // Native MOLTEN compatibility lookup.
public final class FluidProperty implements IMaterialProperty {
    public enum Phase {
        LIQUID(FluidStorageKeys.LIQUID), GAS(FluidStorageKeys.GAS), PLASMA(FluidStorageKeys.PLASMA);

        private final FluidStorageKey key;

        Phase(FluidStorageKey key) { this.key = key; }
        public FluidStorageKey key() { return key; }
        public TagKey<Fluid> tag() { return key.getDefaultFluidState().getTagKey(); }
        public int density() { return key.getDefaultFluidState().getDefaultDensity(); }
        public static Phase of(FluidState state) { return valueOf(state.name()); }
    }

    // Native uses fastutil map iteration as the stable tie-break for equal registration priorities.
    private final Map<FluidStorageKey, FluidBuilder.Definition> definitions = new Object2ObjectOpenHashMap<>();
    private final Map<FluidStorageKey, Fluid> sources = new HashMap<>();
    private @Nullable FluidStorageKey primaryKey;
    private @Nullable List<FluidStorageKey> registrationOrder;

    public void enqueueRegistration(FluidStorageKey key, FluidBuilder builder) {
        checkMutable();
        Objects.requireNonNull(key);
        if (definitions.putIfAbsent(key, builder.snapshot()) != null) {
            throw new IllegalArgumentException("Fluid storage key already queued: " + key);
        }
        if (primaryKey == null) primaryKey = key;
    }

    public void setPrimaryKey(FluidStorageKey key) {
        checkMutable();
        if (getDefinition(Objects.requireNonNull(key)) == null) {
            throw new IllegalArgumentException("Cannot select undeclared primary fluid storage key: " + key);
        }
        primaryKey = key;
    }

    public FluidStorageKey getPrimaryKey() {
        if (primaryKey == null) throw new IllegalStateException("No primary material fluid");
        return primaryKey;
    }

    public Phase getPrimaryPhase() { return Phase.of(getDeclaredState(getPrimaryKey())); }

    public @Nullable FluidBuilder.Definition getDefinition(FluidStorageKey key) {
        return definitions.get(resolveKey(key));
    }

    public FluidState getDeclaredState(FluidStorageKey key) {
        var definition = getDefinition(key);
        if (definition == null) throw new IllegalArgumentException("Undeclared fluid storage key: " + key);
        return definition.state() == null ? resolveKey(key).getDefaultFluidState() : definition.state();
    }

    @Override
    public void verifyProperty(MaterialProperties properties) { verifyDefinition(); }

    public void freezeDefinition() {
        checkMutable();
        verifyDefinition();
        registrationOrder = definitions.keySet().stream()
                .sorted(Comparator.comparingInt(FluidStorageKey::getRegistrationPriority).reversed())
                .toList();
    }

    public List<FluidStorageKey> registrationOrder() {
        if (registrationOrder == null) throw new IllegalStateException("Fluid definition is not finalized");
        return registrationOrder;
    }

    public Fluid get() {
        var source = get(getPrimaryKey());
        if (source == null) throw new IllegalStateException("Primary material fluid is not registered yet");
        return source;
    }

    public @Nullable Fluid get(FluidStorageKey key) { return sources.get(resolveKey(key)); }

    public void bind(FluidStorageKey key, Fluid fluid) {
        if (!registrationOrder().contains(key) || !fluid.defaultFluidState().isSource()
                || !fluid.builtInRegistryHolder().isBound()
                || fluid instanceof GTFluid gt && (gt.getStorageKey() != key || gt.getMaterial().getFluidProperty() != this
                        || gt.getState() != getDeclaredState(key))
                || sources.putIfAbsent(key, fluid) != null) {
            throw new IllegalStateException("Invalid GT material fluid binding: " + key);
        }
    }

    private FluidStorageKey resolveKey(FluidStorageKey key) {
        return key == FluidStorageKeys.MOLTEN && !definitions.containsKey(key) ? FluidStorageKeys.LIQUID : key;
    }

    private void checkMutable() {
        if (registrationOrder != null) throw new IllegalStateException("Fluid definition is already finalized");
    }

    private void verifyDefinition() {
        if (primaryKey == null || getDefinition(primaryKey) == null) {
            throw new IllegalStateException("Fluid property must declare a primary fluid");
        }
    }
}
