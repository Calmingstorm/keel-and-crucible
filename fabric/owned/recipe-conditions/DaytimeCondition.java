package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.network.chat.Component;

import com.mojang.serialization.MapCodec;
import org.jetbrains.annotations.Nullable;

public class DaytimeCondition extends RecipeCondition<DaytimeCondition> {

    public static final MapCodec<DaytimeCondition> CODEC = RecipeCondition.simpleCodec(DaytimeCondition::new);

    public DaytimeCondition() {}

    public DaytimeCondition(boolean isReverse) {
        super(isReverse);
    }

    @Override
    public RecipeConditionType<DaytimeCondition> getType() {
        return GTRecipeConditions.DAYTIME.get();
    }

    @Override
    public Component getTooltips() {
        return Component.translatable(isReverse ? "recipe.condition.daytime.night.tooltip" :
                "recipe.condition.daytime.day.tooltip");
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return context.level().isDay();
    }

    @Override
    public DaytimeCondition createTemplate() {
        return new DaytimeCondition();
    }
}
