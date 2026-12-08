package com.gregtechceu.gtceu.core.mixins;

import com.gregtechceu.gtceu.port.recipe.GTRecipePack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(ReloadableServerRegistries.class)
abstract class ReloadableRecipeRegistryMixin {

    @WrapOperation(method = "reload", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/resources/RegistryDataLoader;load(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Ljava/util/List;Ljava/util/concurrent/Executor;Ljava/util/List;)Ljava/util/concurrent/CompletableFuture;"), require = 1, allow = 1)
    private static CompletableFuture<RegistryAccess.Frozen> gtceu$layerRecipes(
            ResourceManager manager, List<HolderLookup.RegistryLookup<?>> context,
            List<RegistryDataLoader.RegistryData<?>> registries, Executor executor, List<Registry.PendingTags<?>> tags,
            Operation<CompletableFuture<RegistryAccess.Frozen>> load) {
        ResourceManager layered;
        try {
            layered = GTRecipePack.layer(manager, context, tags);
        } catch (RuntimeException failure) {
            // Join the native failure path so the attempted pack manager is closed. A synchronous
            // exception here would escape before Minecraft installs its reload cleanup handler.
            return CompletableFuture.failedFuture(failure);
        }
        return load.call(layered, context, registries, executor, tags);
    }
}
