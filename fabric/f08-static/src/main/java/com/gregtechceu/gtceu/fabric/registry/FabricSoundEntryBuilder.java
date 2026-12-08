package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.sound.ConfiguredSoundEvent;
import com.gregtechceu.gtceu.api.sound.CustomSoundEntry;
import com.gregtechceu.gtceu.api.sound.SoundEntry;
import com.gregtechceu.gtceu.api.sound.WrappedSoundEntry;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations.Entry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Fabric counterpart of the native SoundEntryBuilder runtime registration path. */
public final class FabricSoundEntryBuilder {

    private final FabricRegistrations registrations;
    private final ResourceLocation id;
    private final List<ResourceLocation> variants = new ArrayList<>();
    private final List<ConfiguredSoundEvent> wrappedEvents = new ArrayList<>();
    @Nullable
    private String subtitle = "unregistered";
    private SoundSource category = SoundSource.BLOCKS;
    private int attenuationDistance;

    FabricSoundEntryBuilder(FabricRegistrations registrations, String name) {
        this.registrations = registrations;
        this.id = FabricRegistryBootstrap.id(name);
    }

    public FabricSoundEntryBuilder subtitle(String subtitle) {
        this.subtitle = subtitle;
        return this;
    }

    public FabricSoundEntryBuilder noSubtitle() {
        this.subtitle = null;
        return this;
    }

    public FabricSoundEntryBuilder category(SoundSource category) {
        this.category = category;
        return this;
    }

    public FabricSoundEntryBuilder attenuationDistance(int distance) {
        this.attenuationDistance = distance;
        return this;
    }

    public FabricSoundEntryBuilder addVariant(String name) {
        return addVariant(FabricRegistryBootstrap.id(name));
    }

    public FabricSoundEntryBuilder addVariant(ResourceLocation variant) {
        variants.add(variant);
        return this;
    }

    public FabricSoundEntryBuilder playExisting(Supplier<SoundEvent> event, float volume, float pitch) {
        wrappedEvents.add(new ConfiguredSoundEvent(event, volume, pitch));
        return this;
    }

    public FabricSoundEntryBuilder playExisting(SoundEvent event, float volume, float pitch) {
        return playExisting(() -> event, volume, pitch);
    }

    public FabricSoundEntryBuilder playExisting(SoundEvent event) {
        return playExisting(event, 1, 1);
    }

    public Entry<SoundEntry, SoundEntry> register() {
        var files = List.copyOf(variants);
        var wrapped = List.copyOf(wrappedEvents);
        String description = subtitle;
        SoundSource source = category;
        int distance = attenuationDistance;
        return registrations.defer(FabricSounds.REGISTRY, id.getPath(), () -> {
            SoundEntry sound = wrapped.isEmpty() ? new CustomSoundEntry(id, files, description, source, distance) :
                    new WrappedSoundEntry(id, description, wrapped, source, distance);
            sound.prepare();
            sound.register(event -> Registry.register(BuiltInRegistries.SOUND_EVENT, event.getLocation(), event));
            return sound;
        });
    }
}
