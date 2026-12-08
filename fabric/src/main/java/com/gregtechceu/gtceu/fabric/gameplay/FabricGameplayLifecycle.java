package com.gregtechceu.gtceu.fabric.gameplay;

import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;

public final class FabricGameplayLifecycle {

    private static final TagKey<Block> VERY_FAST = walkingTag("very_fast_walkable_blocks");
    private static final TagKey<Block> FAST = walkingTag("fast_walkable_blocks");
    private static final TagKey<Block> SLOW = walkingTag("slow_walkable_blocks");
    private static final ResourceLocation BLOCK_SPEED = ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID,
            "block_speed_boost");

    private FabricGameplayLifecycle() {}

    /** Called once during common mod initialization. */
    public static void initialize() {
        // JOIN follows play listener setup, but precedes the first player tick. The modifier is transient.
        // F14 owns world-ID storage and its login packet; do not send that here as well.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> updateBlockSpeed(handler.player));
    }

    /** Called from Player.tick HEAD on the logical server and once upon joining play. */
    public static void updateBlockSpeed(ServerPlayer player) {
        var movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement == null) return;

        float boost = 0;
        if (player.onGround() && !player.isInWater() && !player.isCrouching()) {
            var state = player.level().getBlockState(player.getOnPos());
            if (state.is(VERY_FAST)) boost = 0.6f;
            else if (state.is(FAST)) boost = 0.25f;
            else if (state.is(SLOW)) boost = -0.20f;
        }

        var current = movement.getModifier(BLOCK_SPEED);
        if (current != null && current.amount() == boost) return;
        if (boost == 0) {
            if (current != null) movement.removeModifier(BLOCK_SPEED);
        } else {
            movement.addOrUpdateTransientModifier(new AttributeModifier(BLOCK_SPEED, boost,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    private static TagKey<Block> walkingTag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", path));
    }
}
