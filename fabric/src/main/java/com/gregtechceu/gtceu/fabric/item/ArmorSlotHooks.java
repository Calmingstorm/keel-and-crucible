package com.gregtechceu.gtceu.fabric.item;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class ArmorSlotHooks {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };

    private ArmorSlotHooks() {}

    public static void tickServer(Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.level().isClientSide()) return;
        for (var slot : ARMOR_SLOTS) {
            var stack = living.getItemBySlot(slot);
            if (stack.getItem() instanceof ArmorSlotItem item) item.tickArmorSlot(stack, living, slot);
        }
    }

    public static void tickClient(LivingEntity living) {
        if (!living.level().isClientSide() || !(living instanceof Player player) || !player.isLocalPlayer()) return;
        for (var slot : ARMOR_SLOTS) {
            var stack = player.getItemBySlot(slot);
            if (stack.getItem() instanceof ArmorSlotItem item) item.tickLocalArmorSlot(stack, player, slot);
        }
    }

    public static void beforeArmorWear(LivingEntity living, float incomingDamage) {
        if (living.level().isClientSide()) return;
        // Match the legacy LivingEntityMixin calculation, including one point for low damage.
        int amount = (int) Math.max(1.0F, incomingDamage / 4.0F);
        for (var slot : ARMOR_SLOTS) {
            var stack = living.getItemBySlot(slot);
            if (stack.getItem() instanceof ArmorSlotItem item) item.onArmorSlotDamage(stack, living, slot, amount);
        }
    }
}
