package com.gregtechceu.gtceu.api.registry.registrate;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.tterrag.registrate.AbstractRegistrate;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public class GTRegistrate extends AbstractRegistrate<GTRegistrate> {

    private static final Map<String, GTRegistrate> INSTANCES = new HashMap<>();

    protected GTRegistrate(String modId) {
        super(modId);
    }

    public static GTRegistrate create(String modId) {
        return create(modId, true);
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
