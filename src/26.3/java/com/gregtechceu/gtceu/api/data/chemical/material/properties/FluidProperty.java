package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;

import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

/** 26.3 storage binds one declared GAS or LIQUID source. */
public final class FluidProperty implements IMaterialProperty {

    private final FluidStorageKey primaryKey;
    private final FluidBuilder.Settings settings;
    private @Nullable Supplier<? extends Fluid> source;

    public FluidProperty(FluidStorageKey primaryKey, FluidBuilder.Settings settings) {
        this.primaryKey = Objects.requireNonNull(primaryKey);
        this.settings = Objects.requireNonNull(settings);
    }

    public FluidBuilder.Settings settings() {
        return settings;
    }

    public FluidStorageKey getPrimaryKey() {
        return primaryKey;
    }

    public @Nullable Fluid get(FluidStorageKey key) {
        return primaryKey.equals(key) && source != null ? source.get() : null;
    }

    @ApiStatus.Internal
    public void bindSource(Supplier<? extends Fluid> source) {
        if (this.source != null) throw new IllegalStateException("Material fluid is already bound");
        this.source = Objects.requireNonNull(source);
    }

    @Override
    public void verifyProperty(MaterialProperties properties) {
        var expected = switch (settings.state()) {
            case GAS -> FluidStorageKeys.GAS;
            case LIQUID -> FluidStorageKeys.LIQUID;
        };
        if (!expected.equals(primaryKey)) {
            throw new IllegalStateException("Unsupported storage key " + primaryKey.id() + " for " + settings.state());
        }
    }
}
