package com.gregtechceu.gtceu.api.data.chemical.material.registry;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.core.mixins.MappedRegistryAccessor;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

import java.util.IdentityHashMap;
import java.util.Map;

/** The logical material close precedes NeoForge's physical registry freeze. */
public final class MaterialRegistry extends MappedRegistry<Material> {

    private Map<Material, ResourceKey<Material>> closedEntries;

    public MaterialRegistry(ResourceKey<Registry<Material>> key) {
        super(key, Lifecycle.stable());
    }

    @Override
    public boolean doesSync() {
        return true;
    }

    public boolean isRegistryClosed() {
        return closedEntries != null;
    }

    public boolean isFrozen() {
        return ((MappedRegistryAccessor) (Object) this).gtceu$isFrozen();
    }

    public Material register(Material material) {
        register(ResourceKey.create(key(), material.getResourceLocation()), material, RegistrationInfo.BUILT_IN);
        return material;
    }

    @Override
    public Holder.Reference<Material> register(ResourceKey<Material> key, Material material, RegistrationInfo info) {
        if (isRegistryClosed()) throw closed(key);
        return super.register(key, material, info);
    }

    @Override
    public Holder.Reference<Material> register(int id, ResourceKey<Material> key, Material material, RegistrationInfo info) {
        // 26.3's full snapshot restoration uses this overload after clearing the registry.
        // It may put back the same values, but cannot add or replace a material after close.
        if (isRegistryClosed() && !key.equals(closedEntries.get(material))) throw closed(key);
        if (!key.identifier().equals(material.getResourceLocation())) {
            throw new IllegalArgumentException("Material ID does not match registry key: " + key.identifier());
        }
        return super.register(id, key, material, info);
    }

    public void close() {
        if (isRegistryClosed()) throw new IllegalStateException("Material registry already closed");
        var entries = new IdentityHashMap<Material, ResourceKey<Material>>();
        entrySet().forEach(entry -> entries.put(entry.getValue(), entry.getKey()));
        closedEntries = entries;
    }

    private static IllegalStateException closed(ResourceKey<Material> key) {
        return new IllegalStateException("Materials cannot be registered in PostMaterialEvent or after: " + key.identifier());
    }
}
