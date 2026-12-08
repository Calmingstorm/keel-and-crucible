package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/** F06 registration with post-binding Fabric lookup callbacks. */
public final class FabricMachineRegistrate {

    private final FabricRegistrations registrations;
    private final Registry<MachineDefinition> definitions;
    private final List<Runnable> lookups = new ArrayList<>();

    FabricMachineRegistrate(FabricRegistrations registrations, Registry<MachineDefinition> definitions) {
        this.registrations = registrations;
        this.definitions = definitions;
    }

    public <E extends BlockEntity> MachineBuilder<E> machine(String name, MachineBuilder.Runtime<E> runtime) {
        return new MachineBuilder<>(registrations, definitions, name, runtime, lookups::add);
    }

    public ResourceLocation makeResourceLocation(String path) { return FabricRegistryBootstrap.id(path); }

    void bindLookups() {
        lookups.forEach(Runnable::run);
        lookups.clear();
    }
}
