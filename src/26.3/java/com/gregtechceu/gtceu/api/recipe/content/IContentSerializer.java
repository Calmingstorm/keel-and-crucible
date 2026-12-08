package com.gregtechceu.gtceu.api.recipe.content;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

public interface IContentSerializer<T> {

    Codec<T> codec();

    StreamCodec<RegistryFriendlyByteBuf, T> streamCodec();

    Class<T> contentClass();

    T of(Object value);

    default void toNetwork(RegistryFriendlyByteBuf buf, T content) {
        streamCodec().encode(buf, content);
    }

    default T fromNetwork(RegistryFriendlyByteBuf buf) {
        return streamCodec().decode(buf);
    }

    default T fromJson(JsonElement json, HolderLookup.Provider registries) {
        return codec().parse(registries.createSerializationContext(JsonOps.INSTANCE), json).getOrThrow();
    }

    default JsonElement toJson(T content, HolderLookup.Provider registries) {
        return codec().encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), content).getOrThrow();
    }

    default T fromNbt(Tag tag, HolderLookup.Provider registries) {
        return codec().parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).getOrThrow();
    }

    default Tag toNbt(T content, HolderLookup.Provider registries) {
        return codec().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), content).getOrThrow();
    }
}
