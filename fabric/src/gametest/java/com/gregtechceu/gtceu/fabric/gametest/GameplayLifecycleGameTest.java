package com.gregtechceu.gtceu.fabric.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

import java.util.UUID;

public final class GameplayLifecycleGameTest implements FabricGameTest {

    private static final ResourceLocation BLOCK_SPEED = ResourceLocation.fromNamespaceAndPath("gtceu",
            "block_speed_boost");

    @GameTest(template = EMPTY_STRUCTURE)
    public void joinThenPlayerTickAppliesAndClearsBlockSpeed(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var pos = new BlockPos(0, 1, 0);
        var floor = test.absolutePos(pos);

        var profile = new GameProfile(UUID.randomUUID(), "k18-lifecycle");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(server, level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        test.setBlock(pos, Blocks.GOLD_BLOCK); // Test pack adds gold to both positive tags.
        player.moveTo(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5, 0, 0);
        player.setOnGround(true);

        try {
            test.assertTrue(modifier(player) == null, "Fixture already has a walking modifier before joining");
            // Vanilla play entry with embedded transport: fires Fabric JOIN without a network socket or client.
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            var joined = assertBoost(test, player, 0.6f);

            player.setOnGround(true);
            player.doTick();
            test.assertTrue(assertBoost(test, player, 0.6f) == joined,
                    "Unchanged state replaced the transient modifier");

            test.setBlock(pos, Blocks.IRON_BLOCK);
            player.setOnGround(true);
            player.doTick();
            assertBoost(test, player, 0.25f);

            test.setBlock(pos, Blocks.COPPER_BLOCK);
            player.setOnGround(true);
            player.doTick();
            assertBoost(test, player, -0.20f);

            player.setOnGround(true);
            player.setShiftKeyDown(true);
            player.setPose(Pose.CROUCHING); // HEAD sees the current pose, not the next pose chosen inside Player.tick.
            player.doTick();
            test.assertTrue(modifier(player) == null, "Crouching did not remove the walking modifier");

            player.setShiftKeyDown(false);
            player.setPose(Pose.STANDING);
            player.setOnGround(true);
            player.doTick();
            assertBoost(test, player, -0.20f);

            player.setOnGround(false);
            player.doTick();
            test.assertTrue(modifier(player) == null, "Leaving the ground did not clear the walking modifier");

            test.setBlock(pos, Blocks.STONE);
            player.setOnGround(true);
            player.doTick();
            test.assertTrue(modifier(player) == null, "Untagged floor modified walking speed");
        } finally {
            try {
                if (server.getPlayerList().getPlayer(profile.getId()) == player) {
                    server.getPlayerList().remove(player);
                }
            } finally {
                channel.finishAndReleaseAll();
            }
        }
        test.succeed();
    }

    private static AttributeModifier assertBoost(GameTestHelper test, ServerPlayer player, float amount) {
        var value = modifier(player);
        test.assertTrue(value != null && value.amount() == amount &&
                value.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                "Expected walking modifier " + amount + ", got " + value);
        return value;
    }

    private static AttributeModifier modifier(ServerPlayer player) {
        return player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(BLOCK_SPEED);
    }
}
