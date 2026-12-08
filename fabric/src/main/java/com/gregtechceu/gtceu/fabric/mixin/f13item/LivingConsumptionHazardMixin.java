package com.gregtechceu.gtceu.fabric.mixin.f13item;

import com.gregtechceu.gtceu.fabric.item.ConsumptionHazardItem;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class LivingConsumptionHazardMixin {

    @WrapOperation(method = "completeUsingItem",
                   at = @At(value = "INVOKE",
                            target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"),
                   require = 1, expect = 1, allow = 1)
    private ItemStack kc$consumeHazard(ItemStack stack, Level level, LivingEntity user, Operation<ItemStack> original) {
        // Match native's non-food finish listener; FOOD is Fabric 1.21.1's stack-level food property.
        if (level.isClientSide() || !(user instanceof ServerPlayer player) || stack.has(DataComponents.FOOD)
                || !(stack.getItem() instanceof ConsumptionHazardItem hazard)) {
            return original.call(stack, level, user);
        }

        var snapshot = stack.copy();
        var result = original.call(stack, level, user);
        hazard.onHazardConsumed(snapshot, player);
        return result;
    }
}
