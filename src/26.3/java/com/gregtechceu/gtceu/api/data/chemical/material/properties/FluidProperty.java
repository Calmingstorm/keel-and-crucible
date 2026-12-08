package com.gregtechceu.gtceu.api.data.chemical.material.properties;

import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;

import net.minecraft.world.level.material.Fluid;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

/** Active 26.3 storage supports the primary, default GAS declaration. */
public final class FluidProperty implements IMaterialProperty {

    private final FluidStorageKey primaryKey;
    private @Nullable Supplier<? extends Fluid> source;

    public FluidProperty(FluidStorageKey primaryKey) {
        this.primaryKey = Objects.requireNonNull(primaryKey);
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
        if (!FluidStorageKeys.GAS.equals(primaryKey)) {
            throw new IllegalStateException("Unsupported 26.3 material fluid phase: " + primaryKey.id());
        }
    }
}
