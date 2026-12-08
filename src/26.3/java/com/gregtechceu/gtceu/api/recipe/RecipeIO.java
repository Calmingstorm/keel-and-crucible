package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The four GT recipe IO sections and their per-capability chance policies. */
public record RecipeIO(Map<RecipeCapability<?>, List<Content>> inputs,
                       Map<RecipeCapability<?>, List<Content>> outputs,
                       Map<RecipeCapability<?>, List<Content>> tickInputs,
                       Map<RecipeCapability<?>, List<Content>> tickOutputs,
                       Map<RecipeCapability<?>, ChanceLogic> inputChanceLogics,
                       Map<RecipeCapability<?>, ChanceLogic> outputChanceLogics,
                       Map<RecipeCapability<?>, ChanceLogic> tickInputChanceLogics,
                       Map<RecipeCapability<?>, ChanceLogic> tickOutputChanceLogics) {

    private static final int MAX_CAPABILITIES = 256;
    private static final int MAX_CONTENTS = 4096;

    public static final Codec<Map<RecipeCapability<?>, List<Content>>> CONTENT_MAP_CODEC =
            boundedMap(Codec.dispatchedMap(GTRegistries.RECIPE_CAPABILITIES.byNameCodec(),
                    capability -> Content.codec(capability).listOf(0, MAX_CONTENTS)));

    public static final Codec<Map<RecipeCapability<?>, ChanceLogic>> CHANCE_LOGIC_MAP_CODEC =
            boundedMap(Codec.unboundedMap(GTRegistries.RECIPE_CAPABILITIES.byNameCodec(),
                    GTRegistries.CHANCE_LOGICS.byNameCodec()));

    public static final MapCodec<RecipeIO> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CONTENT_MAP_CODEC.optionalFieldOf("inputs", Map.of()).forGetter(RecipeIO::inputs),
            CONTENT_MAP_CODEC.optionalFieldOf("outputs", Map.of()).forGetter(RecipeIO::outputs),
            CONTENT_MAP_CODEC.optionalFieldOf("tickInputs", Map.of()).forGetter(RecipeIO::tickInputs),
            CONTENT_MAP_CODEC.optionalFieldOf("tickOutputs", Map.of()).forGetter(RecipeIO::tickOutputs),
            CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("inputChanceLogics", Map.of()).forGetter(RecipeIO::inputChanceLogics),
            CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("outputChanceLogics", Map.of()).forGetter(RecipeIO::outputChanceLogics),
            CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("tickInputChanceLogics", Map.of()).forGetter(RecipeIO::tickInputChanceLogics),
            CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("tickOutputChanceLogics", Map.of()).forGetter(RecipeIO::tickOutputChanceLogics)
    ).apply(instance, RecipeIO::new));

    private static final StreamCodec<RegistryFriendlyByteBuf, RecipeCapability<?>> CAPABILITY_STREAM_CODEC =
            byName(GTRegistries.RECIPE_CAPABILITIES);
    private static final StreamCodec<RegistryFriendlyByteBuf, ChanceLogic> CHANCE_LOGIC_STREAM_CODEC =
            byName(GTRegistries.CHANCE_LOGICS);

    public static final StreamCodec<RegistryFriendlyByteBuf, Map<RecipeCapability<?>, List<Content>>>
            CONTENT_MAP_STREAM_CODEC = mapStreamCodec(capability -> contentListStreamCodec(capability.contentStreamCodec()));

    public static final StreamCodec<RegistryFriendlyByteBuf, Map<RecipeCapability<?>, ChanceLogic>>
            CHANCE_LOGIC_MAP_STREAM_CODEC = mapStreamCodec(capability -> CHANCE_LOGIC_STREAM_CODEC);

    public static final StreamCodec<RegistryFriendlyByteBuf, RecipeIO> STREAM_CODEC = StreamCodec.composite(
            CONTENT_MAP_STREAM_CODEC, RecipeIO::inputs,
            CONTENT_MAP_STREAM_CODEC, RecipeIO::outputs,
            CONTENT_MAP_STREAM_CODEC, RecipeIO::tickInputs,
            CONTENT_MAP_STREAM_CODEC, RecipeIO::tickOutputs,
            CHANCE_LOGIC_MAP_STREAM_CODEC, RecipeIO::inputChanceLogics,
            CHANCE_LOGIC_MAP_STREAM_CODEC, RecipeIO::outputChanceLogics,
            CHANCE_LOGIC_MAP_STREAM_CODEC, RecipeIO::tickInputChanceLogics,
            CHANCE_LOGIC_MAP_STREAM_CODEC, RecipeIO::tickOutputChanceLogics,
            RecipeIO::new);

    private static <T> Codec<Map<RecipeCapability<?>, T>> boundedMap(Codec<Map<RecipeCapability<?>, T>> codec) {
        return codec.validate(map -> map.size() <= MAX_CAPABILITIES ? DataResult.success(map) :
                DataResult.error(() -> "Too many recipe capabilities: " + map.size()));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> byName(Registry<T> registry) {
        return StreamCodec.of((buf, value) -> {
            Identifier name = registry.getKey(value);
            if (name == null) throw new EncoderException("Unregistered " + registry.key().identifier() + ": " + value);
            Identifier.STREAM_CODEC.encode(buf, name);
        }, buf -> {
            Identifier name = Identifier.STREAM_CODEC.decode(buf);
            T value = registry.getValue(name);
            if (value == null) throw new DecoderException("Unknown " + registry.key().identifier() + ": " + name);
            return value;
        });
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, Map<RecipeCapability<?>, T>> mapStreamCodec(
            Function<RecipeCapability<?>, StreamCodec<RegistryFriendlyByteBuf, T>> valueCodec) {
        return StreamCodec.of((buf, map) -> {
            writeCount(buf, map.size(), MAX_CAPABILITIES);
            for (var entry : map.entrySet()) {
                var capability = entry.getKey();
                CAPABILITY_STREAM_CODEC.encode(buf, capability);
                valueCodec.apply(capability).encode(buf, entry.getValue());
            }
        }, buf -> {
            int size = readCount(buf, MAX_CAPABILITIES);
            Map<RecipeCapability<?>, T> result = new LinkedHashMap<>();
            for (int i = 0; i < size; i++) {
                var capability = CAPABILITY_STREAM_CODEC.decode(buf);
                if (result.containsKey(capability)) throw new DecoderException("Duplicate recipe capability: " + capability);
                result.put(capability, valueCodec.apply(capability).decode(buf));
            }
            return Collections.unmodifiableMap(result);
        });
    }

    private static StreamCodec<RegistryFriendlyByteBuf, List<Content>> contentListStreamCodec(
            StreamCodec<RegistryFriendlyByteBuf, Content> contentCodec) {
        return StreamCodec.of((buf, contents) -> {
            writeCount(buf, contents.size(), MAX_CONTENTS);
            for (Content content : contents) contentCodec.encode(buf, content);
        }, buf -> {
            int size = readCount(buf, MAX_CONTENTS);
            List<Content> contents = new ArrayList<>(size);
            for (int i = 0; i < size; i++) contents.add(contentCodec.decode(buf));
            return List.copyOf(contents);
        });
    }

    private static int readCount(RegistryFriendlyByteBuf buf, int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) throw new DecoderException("Invalid GT recipe collection size: " + count);
        return count;
    }

    private static void writeCount(RegistryFriendlyByteBuf buf, int count, int max) {
        if (count > max) throw new EncoderException("Invalid GT recipe collection size: " + count);
        buf.writeVarInt(count);
    }
}
