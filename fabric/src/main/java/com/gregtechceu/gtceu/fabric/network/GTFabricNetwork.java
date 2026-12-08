package com.gregtechceu.gtceu.fabric.network;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Require K&C on the peer before allowing Fabric to transition this connection to play. */
public final class GTFabricNetwork {

    private static final ConfigurationTask.Type HELLO_TASK = new ConfigurationTask.Type("gtceu:hello");
    private static final long HELLO_TIMEOUT = TimeUnit.SECONDS.toNanos(30);
    // A configuration task can start on Netty; completion and game state belong to the server thread.
    private static final Map<ServerConfigurationPacketListenerImpl, PendingHello> PENDING = new ConcurrentHashMap<>();

    private GTFabricNetwork() {}

    public static void register() {
        GTPayloads.register();
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register(GTFabricNetwork::configure);
        ServerConfigurationConnectionEvents.DISCONNECT.register((handler, server) -> PENDING.remove(handler));
        ServerConfigurationNetworking.registerGlobalReceiver(GTPayloads.HelloReply.TYPE, (reply, context) ->
                context.server().execute(() -> verify(context.networkHandler(), reply)));
        ServerTickEvents.END_SERVER_TICK.register(GTFabricNetwork::expire);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!isReady(handler.player)) {
                handler.disconnect(Component.literal("Keel & Crucible requires the world ID play channel."));
                return;
            }
            sender.sendPacket(new GTPayloads.WorldId(FabricWorldId.get(server)));
        });
    }

    private static void configure(ServerConfigurationPacketListenerImpl handler, MinecraftServer server) {
        handler.addTask(new ConfigurationTask() {

            @Override
            public void start(Consumer<Packet<?>> send) {
                if (!ServerConfigurationNetworking.canSend(handler, GTPayloads.Hello.TYPE)) {
                    server.execute(() -> handler.disconnect(
                            Component.literal("This server requires Keel & Crucible for Fabric.")));
                    return;
                }
                int challenge = ThreadLocalRandom.current().nextInt();
                PENDING.put(handler, new PendingHello(server, challenge, System.nanoTime()));
                send.accept(ServerConfigurationNetworking.createS2CPacket(new GTPayloads.Hello(GTPayloads.VERSION,
                        challenge)));
            }

            @Override
            public Type type() {
                return HELLO_TASK;
            }
        });
    }

    private static void verify(ServerConfigurationPacketListenerImpl handler, GTPayloads.HelloReply reply) {
        if (!handler.isAcceptingMessages()) return;
        PendingHello hello = PENDING.remove(handler);
        if (hello == null || reply.challenge() != hello.challenge()) {
            handler.disconnect(Component.literal("Invalid Keel & Crucible configuration reply."));
        } else if (reply.version() != GTPayloads.VERSION) {
            handler.disconnect(Component.literal("Keel & Crucible protocol mismatch: server " + GTPayloads.VERSION
                    + ", client " + reply.version() + "."));
        } else {
            handler.completeTask(HELLO_TASK);
        }
    }

    private static void expire(MinecraftServer server) {
        long now = System.nanoTime();
        PENDING.forEach((handler, hello) -> {
            if (hello.server() == server && now - hello.started() >= HELLO_TIMEOUT && PENDING.remove(handler, hello)) {
                handler.disconnect(Component.literal("Timed out waiting for the Keel & Crucible configuration reply."));
            }
        });
    }

    /** Server thread only. A live play connection has completed configuration on this listener's connection. */
    public static boolean isReady(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        return server != null && server.isSameThread() && player.connection != null &&
                player.connection.isAcceptingMessages() && ServerPlayNetworking.canSend(player, GTPayloads.WorldId.TYPE);
    }

    private record PendingHello(MinecraftServer server, int challenge, long started) {}
}
