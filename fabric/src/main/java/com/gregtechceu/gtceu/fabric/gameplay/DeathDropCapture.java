package com.gregtechceu.gtceu.fabric.gameplay;

import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/** Captures real death drops, not table previews or unrelated entity spawns. */
public final class DeathDropCapture {

    private record Capture(LivingEntity victim, List<ItemEntity> drops) {}

    private static final ThreadLocal<Capture> DEATH = new ThreadLocal<>();

    private DeathDropCapture() {}

    public static void dropLoot(LivingEntity victim, ServerLevel level, DamageSource source, Runnable produceLoot) {
        var outer = DEATH.get();
        // Native attribution uses the damage source's causing entity, including an indirect projectile kill.
        Player player = source.getEntity() instanceof Player cause ? cause : null;
        // Leave the spawn timing alone when no K&C behavior was active at entry.
        var capture = player != null && canRelocate(player) ? new Capture(victim, new ArrayList<>()) : null;
        if (capture == null && outer == null) {
            produceLoot.run();
            return;
        }

        if (capture == null) DEATH.remove();
        else DEATH.set(capture);
        try {
            produceLoot.run();
        } finally {
            if (outer == null) DEATH.remove();
            else DEATH.set(outer);
        }

        if (capture != null) {
            // Like LivingDropsEvent, check the live main hand once after vanilla has generated the drops.
            boolean relocate = canRelocate(player);
            for (var drop : capture.drops()) {
                var stack = drop.getItem();
                // Vanilla addItem mutates the stack and also returns true on partial acceptance.
                // Discard only an empty remainder, not every drop for which addItem succeeded.
                if (relocate) player.addItem(stack);
                if (!stack.isEmpty()) level.addFreshEntity(drop);
            }
        }
    }

    private static boolean canRelocate(Player player) {
        return player.getMainHandItem().has(GTDataComponents.RELOCATE_MOB_DROPS.get());
    }

    public static boolean capture(Entity origin, ItemEntity drop) {
        var capture = DEATH.get();
        if (capture == null || capture.victim() != origin) return false;
        capture.drops().add(drop);
        return true;
    }
}
