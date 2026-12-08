package com.gregtechceu.gtceu.fabric.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

/** Detached simulation players. Only the missing client transport is substituted. */
public final class GameTestPlayers {

    private GameTestPlayers() {}

    public static ServerPlayer makeMockSurvivalServerPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var profile = new GameProfile(UUID.randomUUID(), "test-mock-player");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(server, level, profile, cookie.clientInformation()) {

            @Override
            public void tick() {
                super.tick();
                // The detached player has no live connection ticking doTick().
                doTick();
            }
        };

        // Unlike the vanilla mock GameTest player, this one really is in survival. Install
        // the packet sink before setGameMode(), which sends packets when it changes mode.
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                cookie) {

            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                // No client handshake or network I/O; keep ordinary server-side player behavior.
            }
        };
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }
}
