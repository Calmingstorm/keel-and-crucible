package com.gregtechceu.gtceu.fabric.mixin;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeHolder.class)
public abstract class RecipeHolderMixin {

    // JSON has no recipe ID. Use the enclosing datapack/packet holder, also on reload and client sync.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void gtceu$bindMachineRecipeId(ResourceLocation id, Recipe<?> recipe, CallbackInfo ci) {
        if (recipe instanceof GTRecipe gtRecipe) gtRecipe.setId(id);
    }
}
