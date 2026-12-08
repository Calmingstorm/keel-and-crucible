package kc.f14;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.impl.networking.PayloadTypeRegistryImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Peer implements ClientModInitializer {
    private enum Case { HELLO, MISSING, MISMATCH }
    private record Hello(int version, int challenge) {}

    private static final Logger LOG = LoggerFactory.getLogger("K16-F14-PACKAGED");
    private static final ResourceLocation HELLO = id("hello");
    private static final ResourceLocation REPLY = id("hello_reply");
    private static final ResourceLocation WORLD_ID = id("send_world_id");
    private static final int EXPECTED_VERSION = Integer.parseInt(System.getProperty("kc.f14.version", "1"));
    private static final int MISMATCH_VERSION = Math.addExact(EXPECTED_VERSION, 1);
    private static final AtomicReference<Hello> SENT_HELLO = new AtomicReference<>();
    private static final AtomicReference<Hello> SENT_REPLY = new AtomicReference<>();
    private static final AtomicReference<String> SENT_WORLD_ID = new AtomicReference<>();
    private static final AtomicReference<String> DISCONNECT = new AtomicReference<>();
    private static final AtomicReference<Throwable> FAILURE = new AtomicReference<>();
    private static final AtomicInteger CONFIGURATIONS = new AtomicInteger();
    private static final AtomicInteger SERVER_JOINS = new AtomicInteger();
    private static final AtomicInteger CLIENT_JOINS = new AtomicInteger();
    private static volatile Case scenario;
    private static volatile boolean finished;
    private static int outcomeTicks;

    @Override
    public void onInitializeClient() {
        scenario = Case.valueOf(System.getProperty("kc.f14.case"));
        ClientConfigurationConnectionEvents.INIT.register((handler, client) -> guard(() -> {
            requireLocalWorld(client);
            check(ClientConfigurationNetworking.getReceived().contains(HELLO), "missing production client hello receiver");
            if (scenario != Case.HELLO) {
                check(ClientConfigurationNetworking.unregisterReceiver(HELLO) != null, "could not remove production hello receiver");
            }
            if (scenario == Case.MISMATCH) installMismatchReceiver();
            boolean capability = ClientConfigurationNetworking.getReceived().contains(HELLO);
            check(capability == (scenario != Case.MISSING), "unexpected client hello receiver after fixture setup");
            LOG.info("client configuration INIT case={} advertisesHello={}", scenario, capability);
        }));
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register((handler, server) -> guard(() -> {
            check(CONFIGURATIONS.incrementAndGet() == 1, "unexpected extra configuration");
            check(!server.isDedicatedServer(), "fixture only supports integrated server");
            boolean capability = ServerConfigurationNetworking.canSend(handler, HELLO);
            LOG.info("server BEFORE_CONFIGURE advertisesHello={} serverMainThread={}", capability, server.isSameThread());
            check(capability == (scenario != Case.MISSING), "unexpected client hello advertisement at server");
            verifyRegistrations();
        }));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> guard(() -> {
            check(server.isSameThread(), "server JOIN not on server main thread");
            check(scenario == Case.HELLO && SENT_REPLY.get() != null, "server JOIN without matching reply");
            check(SERVER_JOINS.incrementAndGet() == 1, "unexpected extra server JOIN");
            LOG.info("server JOIN on server main thread");
        }));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> guard(() -> {
            check(client.isSameThread(), "client JOIN not on client main thread");
            check(scenario == Case.HELLO, "rejected case reached client JOIN");
            check(CLIENT_JOINS.incrementAndGet() == 1, "unexpected extra client JOIN");
            LOG.info("client JOIN on client main thread");
        }));
        ClientTickEvents.END_CLIENT_TICK.register(Peer::tick);
        LOG.info("start case={} expectedVersion={}", scenario, EXPECTED_VERSION);
    }

    private static void requireLocalWorld(Minecraft client) {
        check(client.hasSingleplayerServer() && !client.getSingleplayerServer().isPublished(),
                "fixture requires a private, unpublished integrated world");
    }

    private static <T extends CustomPacketPayload> void installMismatchReceiver() {
        var hello = PayloadTypeRegistryImpl.CONFIGURATION_S2C.get(new CustomPacketPayload.Type<T>(HELLO));
        check(hello != null, "missing packaged hello codec");
        check(ClientConfigurationNetworking.registerReceiver(hello.type(), (payload, context) -> guard(() -> {
            requireLocalWorld(context.client());
            Hello received = inspectHello(payload, true);
            check(received.version() == EXPECTED_VERSION, "unexpected server version");
            FriendlyByteBuf bytes = new FriendlyByteBuf(Unpooled.buffer());
            try {
                bytes.writeResourceLocation(REPLY);
                bytes.writeInt(MISMATCH_VERSION);
                bytes.writeInt(received.challenge());
                // Use the packaged production reply codec, rather than a separate lookalike DTO.
                var packet = ServerboundCustomPayloadPacket.STREAM_CODEC.decode(bytes);
                check(!bytes.isReadable() && ClientConfigurationNetworking.canSend(REPLY), "packaged reply unavailable");
                context.responseSender().sendPacket(packet);
            } finally {
                bytes.release();
            }
        })), "could not install mismatch receiver");
    }

    public static void observeSend(Packet<?> packet, PacketFlow flow) {
        if (scenario == null) return;
        guard(() -> {
            if (packet instanceof ClientboundCustomPayloadPacket s2c) {
                ResourceLocation id = s2c.payload().type().id();
                if (HELLO.equals(id)) {
                    check(flow == PacketFlow.CLIENTBOUND && scenario != Case.MISSING, "unexpected hello flow or case");
                    Hello sent = inspectHello(s2c.payload(), true);
                    check(sent.version() == EXPECTED_VERSION && SENT_HELLO.compareAndSet(null, sent), "hello count/version");
                    LOG.info("S2C CONFIG hello version={} challenge={}", sent.version(), sent.challenge());
                } else if (WORLD_ID.equals(id)) {
                    check(flow == PacketFlow.CLIENTBOUND && scenario == Case.HELLO && SENT_REPLY.get() != null,
                            "unexpected world id flow or case");
                    String worldId = inspectWorldId(s2c);
                    check(SENT_WORLD_ID.compareAndSet(null, worldId), "extra world id");
                    LOG.info("S2C PLAY send_world_id={}", worldId);
                }
            } else if (packet instanceof ServerboundCustomPayloadPacket c2s && REPLY.equals(c2s.payload().type().id())) {
                check(flow == PacketFlow.SERVERBOUND, "hello reply flow");
                Hello sent = inspectHello(c2s.payload(), false);
                Hello initial = SENT_HELLO.get();
                check(initial != null && initial.challenge() == sent.challenge(), "reply did not echo challenge");
                int expected = scenario == Case.HELLO ? EXPECTED_VERSION : MISMATCH_VERSION;
                check(scenario != Case.MISSING && sent.version() == expected, "reply version");
                check(SENT_REPLY.compareAndSet(null, sent), "extra reply");
                LOG.info("C2S CONFIG hello_reply version={} challenge={}", sent.version(), sent.challenge());
            }
        });
    }

    public static void observeDisconnect(String reason) {
        if (scenario != null && !finished && CONFIGURATIONS.get() != 0 && DISCONNECT.compareAndSet(null, reason)) {
            LOG.info("client disconnect reason={}", reason);
        }
    }

    private static Hello inspectHello(CustomPacketPayload payload, boolean clientbound) {
        FriendlyByteBuf bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            if (clientbound) {
                ClientboundCustomPayloadPacket.CONFIG_STREAM_CODEC.encode(bytes, new ClientboundCustomPayloadPacket(payload));
            } else {
                ServerboundCustomPayloadPacket.STREAM_CODEC.encode(bytes, new ServerboundCustomPayloadPacket(payload));
            }
            LOG.info("native bytes id={} {}", payload.type().id(), HexFormat.of().formatHex(ByteBufUtil.getBytes(bytes)));
            bytes.markReaderIndex();
            check(bytes.readResourceLocation().equals(clientbound ? HELLO : REPLY), "encoded hello id");
            check(bytes.readableBytes() == 8, "hello body does not contain exactly two ints");
            Hello hello = new Hello(bytes.readInt(), bytes.readInt());
            bytes.resetReaderIndex();
            var decoded = clientbound ? ClientboundCustomPayloadPacket.CONFIG_STREAM_CODEC.decode(bytes).payload()
                    : ServerboundCustomPayloadPacket.STREAM_CODEC.decode(bytes).payload();
            check(payload.equals(decoded) && !bytes.isReadable(), "hello native packet roundtrip");
            return hello;
        } finally {
            bytes.release();
        }
    }

    private static String inspectWorldId(ClientboundCustomPayloadPacket packet) {
        RegistryFriendlyByteBuf bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC.encode(bytes, packet);
            LOG.info("native bytes id={} {}", WORLD_ID, HexFormat.of().formatHex(ByteBufUtil.getBytes(bytes)));
            bytes.markReaderIndex();
            check(bytes.readResourceLocation().equals(WORLD_ID), "encoded world id payload type");
            String worldId = bytes.readUtf(256);
            check(!worldId.isEmpty() && !bytes.isReadable(), "encoded world id body");
            bytes.resetReaderIndex();
            check(packet.equals(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC.decode(bytes))
                    && !bytes.isReadable(), "world id native packet roundtrip");
            return worldId;
        } finally {
            bytes.release();
        }
    }

    private static void verifyRegistrations() {
        var confC2s = PayloadTypeRegistryImpl.CONFIGURATION_C2S;
        var confS2c = PayloadTypeRegistryImpl.CONFIGURATION_S2C;
        var playC2s = PayloadTypeRegistryImpl.PLAY_C2S;
        var playS2c = PayloadTypeRegistryImpl.PLAY_S2C;
        check(confS2c.get(HELLO) != null && confC2s.get(REPLY) != null && playS2c.get(WORLD_ID) != null
                && confC2s.get(HELLO) == null && confS2c.get(REPLY) == null && confS2c.get(WORLD_ID) == null
                && confC2s.get(WORLD_ID) == null && playS2c.get(HELLO) == null && playS2c.get(REPLY) == null
                && playC2s.get(HELLO) == null && playC2s.get(REPLY) == null && playC2s.get(WORLD_ID) == null,
                "unexpected phase/flow in packaged payload registries");
        LOG.info("native registries: configuration S2C hello / C2S hello_reply; play S2C send_world_id");
    }

    private static Optional<?> clientWorldId() {
        try {
            // Keep fixture compilation independent of project outputs; exercise the installed production jar here.
            return (Optional<?>) Class.forName("com.gregtechceu.gtceu.fabric.client.network.GTClientNetwork")
                    .getMethod("worldId").invoke(null);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("unable to query packaged client worldId()", failure);
        }
    }

    private static void tick(Minecraft client) {
        if (finished) return;
        guard(() -> {
            if (scenario == Case.HELLO && DISCONNECT.get() != null) {
                throw new AssertionError("hello unexpectedly disconnected: " + DISCONNECT.get());
            }
            if (scenario == Case.HELLO && client.player != null && SERVER_JOINS.get() == 1 && CLIENT_JOINS.get() == 1
                    && SENT_WORLD_ID.get() != null && clientWorldId().isPresent()) {
                requireLocalWorld(client);
                check(clientWorldId().get().equals(SENT_WORLD_ID.get()), "client did not receive the server world ID");
                if (++outcomeTicks >= 10) {
                    LOG.info("packaged client worldId() on client main thread: {}", SENT_WORLD_ID.get());
                    finish(client, true);
                }
            } else if (scenario != Case.HELLO && client.screen instanceof DisconnectedScreen) {
                check(CONFIGURATIONS.get() == 1 && SERVER_JOINS.get() == 0 && CLIENT_JOINS.get() == 0
                        && SENT_WORLD_ID.get() == null && client.player == null && clientWorldId().isEmpty(),
                        "rejection reached play");
                String reason = scenario == Case.MISSING ? "This server requires Keel & Crucible for Fabric."
                        : "Keel & Crucible protocol mismatch: server " + EXPECTED_VERSION + ", client " + MISMATCH_VERSION + ".";
                check(reason.equals(DISCONNECT.get()), "unexpected client disconnect: " + DISCONNECT.get());
                check((scenario == Case.MISMATCH) == (SENT_HELLO.get() != null && SENT_REPLY.get() != null),
                        "unexpected hello/reply during rejection");
                if (++outcomeTicks >= 10) finish(client, true);
            }
        });
        if (!finished && FAILURE.get() != null) finish(client, false);
    }

    private static void finish(Minecraft client, boolean pass) {
        finished = true;
        // Close the private vanilla connection and wait for the integrated server to save/stop.
        // Skip LWJGL's graphical teardown, which SIGABRTs on this Xvfb host after the server saves.
        var server = client.getSingleplayerServer();
        if (server != null || client.getConnection() != null) client.disconnect();
        if (client.getSingleplayerServer() != null || client.getConnection() != null
                || (server != null && !server.isStopped())) {
            LOG.error("Fixture did not stop the integrated world before process exit");
            pass = false;
        }
        LOG.info("F14_RESULT case={} result={} serverJoins={} clientJoins={} reason={}",
                scenario, pass ? "PASS" : "FAIL", SERVER_JOINS.get(), CLIENT_JOINS.get(), DISCONNECT.get());
        Runtime.getRuntime().halt(pass ? 0 : 1);
    }

    private static void guard(Runnable callback) {
        if (finished || FAILURE.get() != null) return;
        try {
            callback.run();
        } catch (RuntimeException | AssertionError e) {
            if (FAILURE.compareAndSet(null, e)) LOG.error("Fixture assertion failed", e);
        }
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("gtceu", path); }
    private static void check(boolean good, String message) { if (!good) throw new AssertionError(message); }
}
