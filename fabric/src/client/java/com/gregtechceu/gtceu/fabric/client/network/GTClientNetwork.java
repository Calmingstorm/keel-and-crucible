package com.gregtechceu.gtceu.fabric.client.network;

import com.gregtechceu.gtceu.fabric.network.GTPayloads;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

import java.util.Optional;

public final class GTClientNetwork {

    private static ClientPacketListener owner;
    private static String worldId;

    private GTClientNetwork() {}

    public static void register() {
        ClientConfigurationNetworking.registerGlobalReceiver(GTPayloads.Hello.TYPE, (hello, context) -> {
            if (ClientConfigurationNetworking.canSend(GTPayloads.HelloReply.TYPE)) {
                context.responseSender().sendPacket(new GTPayloads.HelloReply(GTPayloads.VERSION, hello.challenge()));
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (owner == handler) {
                owner = null;
                worldId = null;
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(GTPayloads.WorldId.TYPE, (packet, context) -> {
            ClientPacketListener handler = context.client().getConnection();
            // A queued delivery from the old connection must not update a later one.
            if (handler != null && context.responseSender() == ClientPlayNetworking.getSender()) {
                owner = handler;
                worldId = packet.id();
            }
        });
    }

    /** A snapshot for client integrations, scoped to the current play listener. Call on the client thread. */
    public static Optional<String> worldId() {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) throw new IllegalStateException("Read K&C world identity on the client thread");
        return owner != null && owner == client.getConnection() ? Optional.of(worldId) : Optional.empty();
    }
}
