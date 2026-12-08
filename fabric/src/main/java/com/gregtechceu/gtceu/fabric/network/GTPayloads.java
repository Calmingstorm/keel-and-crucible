package com.gregtechceu.gtceu.fabric.network;

import com.gregtechceu.gtceu.fabric.GTFabric;

import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

public final class GTPayloads {

    // This is the Fabric wire version, not the incompatible NeoForge registrar version.
    public static final int VERSION = 2;
    static final int MAX_WORLD_ID = 256;

    private GTPayloads() {}

    static void register() {
        PayloadTypeRegistry.configurationS2C().register(Hello.TYPE, Hello.CODEC);
        PayloadTypeRegistry.configurationC2S().register(HelloReply.TYPE, HelloReply.CODEC);
        PayloadTypeRegistry.playS2C().register(WorldId.TYPE, WorldId.CODEC);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, path));
    }

    private static <T> StreamCodec<FriendlyByteBuf, T> helloCodec(BiFunction<Integer, Integer, T> create,
                                                                  ToIntFunction<T> version,
                                                                  ToIntFunction<T> challenge) {
        return StreamCodec.of((buf, message) -> {
            buf.writeInt(version.applyAsInt(message));
            buf.writeInt(challenge.applyAsInt(message));
        }, buf -> {
            if (buf.readableBytes() != 2 * Integer.BYTES) throw new DecoderException("Invalid K&C hello length");
            return create.apply(buf.readInt(), buf.readInt());
        });
    }

    public record Hello(int version, int challenge) implements CustomPacketPayload {

        public static final Type<Hello> TYPE = GTPayloads.type("hello");
        public static final StreamCodec<FriendlyByteBuf, Hello> CODEC = helloCodec(Hello::new, Hello::version,
                Hello::challenge);

        @Override
        public Type<Hello> type() {
            return TYPE;
        }
    }

    public record HelloReply(int version, int challenge) implements CustomPacketPayload {

        public static final Type<HelloReply> TYPE = GTPayloads.type("hello_reply");
        public static final StreamCodec<FriendlyByteBuf, HelloReply> CODEC = helloCodec(HelloReply::new,
                HelloReply::version, HelloReply::challenge);

        @Override
        public Type<HelloReply> type() {
            return TYPE;
        }
    }

    static boolean isWorldId(String id) {
        return !id.isBlank() && id.length() <= MAX_WORLD_ID && id.chars().noneMatch(Character::isISOControl);
    }

    public record WorldId(String id) implements CustomPacketPayload {

        public static final Type<WorldId> TYPE = GTPayloads.type("send_world_id");
        public static final StreamCodec<RegistryFriendlyByteBuf, WorldId> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeUtf(packet.id, MAX_WORLD_ID), buf -> {
                    String id = buf.readUtf(MAX_WORLD_ID);
                    if (buf.isReadable() || !isWorldId(id)) throw new DecoderException("Invalid K&C world ID");
                    return new WorldId(id);
                });

        public WorldId {
            if (!isWorldId(id)) throw new IllegalArgumentException("Invalid K&C world ID");
        }

        @Override
        public Type<WorldId> type() {
            return TYPE;
        }
    }
}
