package com.gregtechceu.gtceu.fabric.client.mixin;

import com.gregtechceu.gtceu.fabric.GTFabricClient;

import net.minecraft.client.resources.model.ModelManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(ModelManager.class)
abstract class ModelManagerMixin {

    @Inject(method = "reload", at = @At("HEAD"), require = 1, expect = 1, allow = 1)
    private void gtceu$onModelReload(CallbackInfoReturnable<CompletableFuture<Void>> callback) {
        GTFabricClient.onModelsReloading();
    }
}
