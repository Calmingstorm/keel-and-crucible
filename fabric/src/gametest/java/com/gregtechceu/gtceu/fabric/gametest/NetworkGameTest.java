package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.network.FabricWorldId;
import com.gregtechceu.gtceu.fabric.network.GTFabricNetwork;
import com.gregtechceu.gtceu.fabric.network.GTPayloads;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.impl.networking.PayloadTypeRegistryImpl;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;

public final class NetworkGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void payloadSidesAndPhases(GameTestHelper helper) {
        onlyIn(helper, GTPayloads.Hello.TYPE, PayloadTypeRegistryImpl.CONFIGURATION_S2C);
        onlyIn(helper, GTPayloads.HelloReply.TYPE, PayloadTypeRegistryImpl.CONFIGURATION_C2S);
        onlyIn(helper, GTPayloads.WorldId.TYPE, PayloadTypeRegistryImpl.PLAY_S2C);
        helper.succeed();
    }

    private static void onlyIn(GameTestHelper helper, CustomPacketPayload.Type<?> type,
                               PayloadTypeRegistryImpl<?> expected) {
        ResourceLocation id = type.id();
        // The API is write-only; inspect the pinned Fabric implementation from this test mod only.
        for (PayloadTypeRegistryImpl<?> registry : new PayloadTypeRegistryImpl<?>[] {
                PayloadTypeRegistryImpl.CONFIGURATION_S2C, PayloadTypeRegistryImpl.CONFIGURATION_C2S,
                PayloadTypeRegistryImpl.PLAY_S2C, PayloadTypeRegistryImpl.PLAY_C2S }) {
            helper.assertTrue((registry.get(id) != null) == (registry == expected), "Incorrect registry for " + id);
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void helloRoundTripAndBounds(GameTestHelper helper) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var hello = new GTPayloads.Hello(GTPayloads.VERSION, Integer.MIN_VALUE);
            GTPayloads.Hello.CODEC.encode(buf, hello);
            helper.assertTrue(buf.readableBytes() == 8 && GTPayloads.Hello.CODEC.decode(buf).equals(hello),
                    "Hello did not round-trip the fixed-size message");

            var reply = new GTPayloads.HelloReply(GTPayloads.VERSION, hello.challenge());
            GTPayloads.HelloReply.CODEC.encode(buf.clear(), reply);
            helper.assertTrue(buf.readableBytes() == 8 && GTPayloads.HelloReply.CODEC.decode(buf).equals(reply),
                    "Reply did not round-trip the fixed-size message");

            buf.clear().writeZero(7);
            rejects(helper, GTPayloads.Hello.CODEC, buf, "truncated hello");
            rejects(helper, GTPayloads.HelloReply.CODEC, buf, "truncated reply");
            buf.clear().writeZero(9);
            rejects(helper, GTPayloads.Hello.CODEC, buf, "trailing hello byte");
            rejects(helper, GTPayloads.HelloReply.CODEC, buf, "trailing reply byte");
        } finally {
            buf.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void worldIdRoundTripAndBounds(GameTestHelper helper) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            var snapshot = new GTPayloads.WorldId("é".repeat(256));
            GTPayloads.WorldId.CODEC.encode(buf, snapshot);
            helper.assertTrue(GTPayloads.WorldId.CODEC.decode(buf).equals(snapshot) && !buf.isReadable(),
                    "World ID failed a bounded UTF-8 round trip");
            buf.clear().writeUtf("a".repeat(257));
            rejects(helper, GTPayloads.WorldId.CODEC, buf, "overlong world ID");
            buf.clear().writeUtf(" ");
            rejects(helper, GTPayloads.WorldId.CODEC, buf, "blank world ID");
            buf.clear().writeUtf("control\n");
            rejects(helper, GTPayloads.WorldId.CODEC, buf, "control character in world ID");
            buf.clear().writeUtf("valid").writeByte(0);
            rejects(helper, GTPayloads.WorldId.CODEC, buf, "trailing world ID byte");
        } finally {
            buf.release();
        }
        helper.succeed();
    }

    private static <B> void rejects(GameTestHelper helper, StreamDecoder<B, ?> decoder, B buf, String scenario) {
        try {
            decoder.decode(buf);
        } catch (DecoderException expected) {
            return;
        }
        helper.fail("Decoder accepted " + scenario);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    @SuppressWarnings("removal")
    public void worldIdPersistence(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        var storage = server.overworld().getDataStorage();
        String id = FabricWorldId.get(server);
        helper.assertTrue(FabricWorldId.get(server).equals(id), "World identity changed within a loaded world");
        storage.save();
        var stored = storage.readTagFromDisk("gtceu_world_id", null,
                SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        helper.assertTrue(stored.getCompound("data").getString("id").equals(id),
                "Missing native world ID save key or field");
        helper.assertTrue(!GTFabricNetwork.isReady(helper.makeMockServerPlayerInLevel()),
                "A mock without a negotiated connection was incorrectly eligible for play synchronization");
        helper.succeed();
    }
}
