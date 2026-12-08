package com.gregtechceu.gtceu.fabric.network;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Preserve the native overworld SavedData name and field without sharing state between servers. */
public final class FabricWorldId extends SavedData {

    private static final String FILE = "gtceu_world_id";
    private final String id;

    private FabricWorldId(String id) {
        this.id = id;
    }

    public static String get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(
                () -> create(server), (tag, registries) -> read(server, tag), null), FILE).id;
    }

    private static FabricWorldId read(MinecraftServer server, CompoundTag tag) {
        String id = tag.getString("id");
        return GTPayloads.isWorldId(id) ? new FabricWorldId(id) : create(server);
    }

    private static FabricWorldId create(MinecraftServer server) {
        String uuid = UUID.randomUUID().toString();
        String named = server.getWorldData().getLevelName() + "_" + uuid;
        FabricWorldId data = new FabricWorldId(GTPayloads.isWorldId(named) ? named : uuid);
        data.setDirty();
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("id", id);
        return tag;
    }
}
