package brachy.modularui.core.mixins.common;

import brachy.modularui.utils.RegistryAccessContainer;

import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * Publishes the loaded registries before server resources load, so codecs that run during the reload can resolve
 * registry entries. World loading became a chain of futures in 26.1, so this hooks the start of the resource load,
 * which receives every registry layer.
 */
@Mixin(ReloadableServerResources.class)
public class WorldLoaderMixin {

    @Inject(method = "loadResources", at = @At("HEAD"))
    private static void mui$captureRegistries(CallbackInfoReturnable<CompletableFuture<ReloadableServerResources>> cir,
                                              @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) LayeredRegistryAccess<RegistryLayer> contextLayers) {
        RegistryAccessContainer.update(contextLayers.compositeAccess(), null);
    }
}
