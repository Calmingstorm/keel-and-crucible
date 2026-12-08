package com.gregtechceu.gtceu.fabric.mixin.f13item;

import com.gregtechceu.gtceu.fabric.item.ShieldDisableItem;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Player.class)
abstract class PlayerShieldDisableMixin {

    @WrapOperation(method = "blockUsingShield(Lnet/minecraft/world/entity/LivingEntity;)V",
                   at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;canDisableShield()Z"),
                   require = 1, expect = 1, allow = 1)
    private boolean gtceu$dispatchShieldDisable(LivingEntity attacker, Operation<Boolean> original) {
        var weapon = attacker.getMainHandItem();
        if (weapon.getItem() instanceof ShieldDisableItem item) {
            // Use the real hit context. The native argument forwarding aliases the weapon and shield;
            // DisableShieldBehavior's constant-true implementation does not observe that difference.
            var defender = (Player) (Object) this;
            return item.canDisableShield(weapon, defender.getUseItem(), defender, attacker);
        }
        return original.call(attacker);
    }

    @ModifyArg(method = "disableShield()V",
               at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemCooldowns;addCooldown(Lnet/minecraft/world/item/Item;I)V"),
               index = 0, require = 1, expect = 1, allow = 1)
    private Item gtceu$coolDownUsedShield(Item vanillaShield) {
        var shield = ((Player) (Object) this).getUseItem();
        return shield.isEmpty() ? vanillaShield : shield.getItem();
    }
}
