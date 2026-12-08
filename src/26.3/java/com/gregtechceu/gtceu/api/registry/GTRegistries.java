package com.gregtechceu.gtceu.api.registry;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.RegistryBuilder;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.SequencedSet;

public final class GTRegistries {

    private static final LinkedHashMap<Identifier, Registry<?>> REGISTRIES = new LinkedHashMap<>();

    private GTRegistries() {}

    public static final class Keys {
        private Keys() {}
        public static final ResourceKey<Registry<Element>> ELEMENT = ResourceKey.createRegistryKey(GTCEu.id("element"));
        public static final ResourceKey<Registry<MaterialIconSet>> MATERIAL_ICON_SET =
                ResourceKey.createRegistryKey(GTCEu.id("material_icon_set"));
    }

    // Preserve main's relative order. Do not install registries without their real owners.
    public static final Registry<Element> ELEMENTS = makeRegistry(Keys.ELEMENT);
    public static final Registry<MaterialIconSet> MATERIAL_ICON_SETS = makeRegistry(Keys.MATERIAL_ICON_SET);

    private static <T> Registry<T> makeRegistry(ResourceKey<Registry<T>> key) {
        Registry<T> registry = new RegistryBuilder<>(key).sync(true).create();
        if (REGISTRIES.putIfAbsent(key.identifier(), registry) != null) {
            throw new IllegalStateException("Duplicate GT registry: " + key.identifier());
        }
        return registry;
    }

    public static void init() {}

    public static SequencedSet<Identifier> getRegistryOrder() {
        return Collections.unmodifiableSequencedSet(REGISTRIES.sequencedKeySet());
    }

    public static Collection<Registry<?>> getRegistries() {
        return Collections.unmodifiableCollection(REGISTRIES.values());
    }
}
