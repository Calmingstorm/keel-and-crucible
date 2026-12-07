package com.gregtechceu.gtceu.fabric.registry;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/** A one-shot, ordered plan for static vanilla registries during Fabric common initialization. */
public final class FabricRegistrations {

    private final String namespace;
    private final List<Entry<?, ?>> entries = new ArrayList<>();
    private final Set<ResourceKey<?>> keys = new HashSet<>();
    private boolean sealed;

    public FabricRegistrations(String namespace) {
        // Validate the namespace immediately, even if the plan stays empty.
        this.namespace = ResourceLocation.fromNamespaceAndPath(namespace, "validation").getNamespace();
    }

    /** Declare in dependency order. Neither declaration nor reading the key invokes the factory. */
    public <T, S extends T> Entry<T, S> defer(Registry<T> registry, String path, Supplier<? extends S> factory) {
        if (sealed) {
            throw new IllegalStateException("Registration plan is already sealed: " + namespace);
        }
        Objects.requireNonNull(factory, "factory");
        var key = ResourceKey.create(registry.key(), ResourceLocation.fromNamespaceAndPath(namespace, path));
        if (!keys.add(key)) {
            throw new IllegalArgumentException("Duplicate declaration: " + key);
        }
        var entry = new Entry<T, S>(registry, key, factory);
        entries.add(entry);
        return entry;
    }

    /**
     * Preflight every key, then register in declaration order on the common init thread, before freeze.
     * Minecraft registration is not transactional: a factory or registry failure aborts startup and
     * may leave earlier entries bound. Do not catch the failure and retry this plan.
     */
    public void registerAll() {
        if (sealed) {
            throw new IllegalStateException("Registration plan is already sealed: " + namespace);
        }
        sealed = true;
        for (var entry : entries) {
            if (entry.registry.containsKey(entry.key.location())) {
                throw new IllegalStateException("Registry key is already registered: " + entry.key);
            }
        }
        entries.forEach(Entry::register);
    }

    public static final class Entry<T, S extends T> implements Supplier<S> {

        private final Registry<T> registry;
        private final ResourceKey<T> key;
        private Supplier<? extends S> factory;
        private S value;

        private Entry(Registry<T> registry, ResourceKey<T> key, Supplier<? extends S> factory) {
            this.registry = registry;
            this.key = key;
            this.factory = factory;
        }

        public ResourceKey<T> key() {
            return key;
        }

        @Override
        public S get() {
            if (value == null) {
                throw new IllegalStateException("Registry entry is not bound: " + key);
            }
            return value;
        }

        private void register() {
            try {
                S created = Objects.requireNonNull(factory.get(), "registration factory returned null");
                value = Registry.register(registry, key, created);
                factory = null;
            } catch (RuntimeException exception) {
                throw new IllegalStateException("Could not register " + key, exception);
            }
        }
    }
}
