package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.data.recipe.generated.MaterialCookingRecipes;
import com.gregtechceu.gtceu.data.recipe.generated.DustUnificationRecipes;

import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Mixin(RecipeManager.class)
abstract class RecipeManagerMixin {

    @Shadow
    private boolean hasErrors;

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
    private void gtceu$loadGeneratedMaterialRecipes(CallbackInfo callback) {
        var manager = (RecipeManager) (Object) this;
        var merged = manager.getRecipes().stream().collect(Collectors.toMap(
                RecipeHolder::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        // Like native K&C, an explicitly supplied pack recipe wins its ID.
        for (var generated : MaterialCookingRecipes.generate()) merged.putIfAbsent(generated.id(), generated);
        for (var generated : DustUnificationRecipes.generate()) merged.putIfAbsent(generated.id(), generated);
        boolean hadErrors = hasErrors;
        manager.replaceRecipes(merged.values());
        hasErrors = hadErrors;
    }
}
