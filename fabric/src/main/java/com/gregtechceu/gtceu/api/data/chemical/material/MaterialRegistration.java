package com.gregtechceu.gtceu.api.data.chemical.material;

import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.core.Registry;

import java.util.function.Consumer;

/** The pre-freeze {@code gtceu:materials} Fabric entrypoint for supported material declarations. */
@FunctionalInterface
public interface MaterialRegistration {
    void registerMaterials(Consumer<Material> registry);

    static void registerAddons() {
        for (var entry : FabricLoader.getInstance().getEntrypointContainers("gtceu:materials", MaterialRegistration.class)) {
            String namespace = entry.getProvider().getMetadata().getId();
            var accepting = new boolean[] { true };
            try {
                entry.getEntrypoint().registerMaterials(material -> {
                    var id = material.getResourceLocation();
                    if (!accepting[0]) throw new IllegalStateException("Material registration callback has expired: " + id);
                    if (!namespace.equals(id.getNamespace()) || FabricRegistryBootstrap.MATERIALS.containsKey(id)) {
                        throw new IllegalArgumentException("Invalid or duplicate material ID " + id + " from " + namespace);
                    }
                    Registry.register(FabricRegistryBootstrap.MATERIALS, id, material);
                });
            } finally {
                accepting[0] = false;
            }
        }
    }
}
