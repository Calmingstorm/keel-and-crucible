package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.sound.SoundEntry;

import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/** The GT sound entry registry is local; the corresponding sound events are vanilla entries. */
public final class FabricSounds {

    public static final ResourceKey<Registry<SoundEntry>> KEY = ResourceKey.createRegistryKey(
            FabricRegistryBootstrap.id("sound"));
    public static final Registry<SoundEntry> REGISTRY = FabricRegistryBuilder.createSimple(KEY).buildAndRegister();

    private FabricSounds() {}

    public static FabricSoundEntryBuilder sound(String name) {
        return new FabricSoundEntryBuilder(FabricRegistryBootstrap.REGISTRATIONS, name);
    }
}
