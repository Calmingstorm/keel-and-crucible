package com.gregtechceu.gtceu.core.mixins.neoforge;

import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.GameData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedHashSet;

@Mixin(value = GameData.class, remap = false)
abstract class GameDataMixin {

    @ModifyExpressionValue(method = "getRegistrationOrder()Ljava/util/Set;",
            at = @At(value = "NEW", target = "java/util/LinkedHashSet"), require = 1, allow = 1)
    private static LinkedHashSet<Identifier> gtceu$injectGTRegistriesFirst(LinkedHashSet<Identifier> ordered) {
        ordered.addAll(GTRegistries.getRegistryOrder());
        return ordered;
    }
}
