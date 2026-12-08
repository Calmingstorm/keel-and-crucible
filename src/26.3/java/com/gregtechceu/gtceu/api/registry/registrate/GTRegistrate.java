package com.gregtechceu.gtceu.api.registry.registrate;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.registry.registrate.builder.RegistrateMaterialBuilderWrapper;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.tterrag.registrate.AbstractRegistrate;
import com.tterrag.registrate.builders.Builder;
import com.tterrag.registrate.builders.NoConfigBuilder;
import com.tterrag.registrate.util.entry.RegistryEntry;
import com.tterrag.registrate.util.nullness.NonNullFunction;
import com.tterrag.registrate.util.nullness.NonNullSupplier;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

public class GTRegistrate extends AbstractRegistrate<GTRegistrate> {

    private static final Map<String, GTRegistrate> INSTANCES = new HashMap<>();
    private final Map<RegistryEntry<?, ?>, RegistryEntry<CreativeModeTab, ? extends CreativeModeTab>> tabLookup =
            new IdentityHashMap<>();
    private @Nullable RegistryEntry<CreativeModeTab, ? extends CreativeModeTab> currentTab;

    protected GTRegistrate(String modId) {
        super(modId);
    }

    public static GTRegistrate create(String modId) {
        return create(modId, true);
    }

    public static synchronized @Nullable GTRegistrate findBound(String modId) {
        var registrate = INSTANCES.get(modId);
        return registrate != null && registrate.getModEventBus() != null ? registrate : null;
    }

    public static synchronized GTRegistrate create(String modId, boolean registerEvents) {
        var existing = INSTANCES.get(modId);
        if (existing != null) return existing;
        var registrate = new GTRegistrate(modId);
        if (registerEvents) {
            var bus = ModList.get().getModContainerById(modId).map(ModContainer::getEventBus)
                    .orElseThrow(() -> new IllegalArgumentException("No event bus for GTRegistrate namespace " + modId));
            registrate.registerEventListeners(bus);
        }
        INSTANCES.put(modId, registrate);
        return registrate;
    }

    @Override
    public synchronized GTRegistrate registerEventListeners(IEventBus bus) {
        if (getModEventBus() == null) return super.registerEventListeners(bus);
        if (getModEventBus() != bus) throw new IllegalStateException("GTRegistrate is bound to another mod bus");
        return this;
    }

    @Override
    protected EventPriority registerEventPriority() {
        return EventPriority.LOW;
    }

    public Identifier makeResourceLocation(String path) {
        return Identifier.fromNamespaceAndPath(getModid(), path);
    }

    public void creativeModeTab(RegistryEntry<CreativeModeTab, ? extends CreativeModeTab> tab) {
        currentTab = tab;
    }

    public void creativeModeTab(Supplier<@Nullable RegistryEntry<CreativeModeTab, ? extends CreativeModeTab>> tab) {
        currentTab = tab.get();
    }

    public void resetCreativeModeTab() {
        currentTab = null;
    }

    public boolean isInCreativeTab(RegistryEntry<?, ?> entry, RegistryEntry<CreativeModeTab, ? extends CreativeModeTab> tab) {
        return tabLookup.get(entry) == tab;
    }

    @Override
    protected <R, T extends R> RegistryEntry<R, T> accept(String name, ResourceKey<? extends Registry<R>> type,
                                                          Builder<R, T, ?, ?> builder,
                                                          NonNullSupplier<? extends T> creator,
                                                          NonNullFunction<DeferredHolder<R, T>, ? extends RegistryEntry<R, T>> factory) {
        var entry = super.accept(name, type, builder, creator, factory);
        if (currentTab != null) tabLookup.put(entry, currentTab);
        return entry;
    }

    @Override
    public <P> NoConfigBuilder<CreativeModeTab, CreativeModeTab, P> defaultCreativeTab(P parent, String name,
                                                                                      Consumer<CreativeModeTab.Builder> configure) {
        // Unlike the base library, GT's generator owns insertion of the actual creative stacks.
        return generic(parent, name, Registries.CREATIVE_MODE_TAB, () -> {
            var builder = CreativeModeTab.builder();
            configure.accept(builder);
            return builder.build();
        });
    }

    public MaterialRegistryEntry material(String name, UnaryOperator<MaterialBuilder> materialBuilderCallback) {
        return entry(name, callback -> new RegistrateMaterialBuilderWrapper(this, name, callback, materialBuilderCallback))
                .register();
    }

    public RegistryEntry<Element, Element> element(String name, long protons, long neutrons,
                                                   double halfLifeSeconds, @Nullable String decayTo,
                                                   String displayName, String symbol, boolean isIsotope) {
        return simple(name, GTRegistries.Keys.ELEMENT,
                () -> new Element(protons, neutrons, halfLifeSeconds, decayTo, name, symbol, isIsotope));
    }

    public RegistryEntry<Element, Element> element(String name, long protons, long neutrons,
                                                   String displayName, String symbol, boolean isIsotope) {
        return element(name, protons, neutrons, -1, null, displayName, symbol, isIsotope);
    }

    public RegistryEntry<Element, Element> element(String name, long protons, long neutrons, double halfLifeSeconds,
                                                   String displayName, String symbol, boolean isIsotope) {
        return element(name, protons, neutrons, halfLifeSeconds, null, displayName, symbol, isIsotope);
    }

    public RegistryEntry<Element, Element> element(String name, long protons, long neutrons,
                                                   String displayName, String symbol) {
        return element(name, protons, neutrons, -1, null, displayName, symbol, false);
    }

    public RegistryEntry<MaterialIconSet, MaterialIconSet> materialIconSet(String name) {
        return simple(name, GTRegistries.Keys.MATERIAL_ICON_SET, () -> new MaterialIconSet(makeResourceLocation(name)));
    }

    public RegistryEntry<MaterialIconSet, MaterialIconSet> materialIconSet(String name,
                                                                           @Nullable Holder<MaterialIconSet> parent) {
        return simple(name, GTRegistries.Keys.MATERIAL_ICON_SET,
                () -> new MaterialIconSet(makeResourceLocation(name), parent, parent == null));
    }
}
