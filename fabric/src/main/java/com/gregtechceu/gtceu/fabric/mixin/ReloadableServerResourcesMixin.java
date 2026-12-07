package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.fabric.GTFabric;

import net.minecraft.server.ReloadableServerResources;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(value = ReloadableServerResources.class, priority = 2000)
abstract class ReloadableServerResourcesMixin {

    @Inject(method = "loadResources", at = @At("HEAD"), require = 1, expect = 1, allow = 1)
    private static void gtceu$onLoadResources(CallbackInfoReturnable<CompletableFuture<ReloadableServerResources>> callback) {
        GTFabric.onServerResourcesLoading();
    }
}
