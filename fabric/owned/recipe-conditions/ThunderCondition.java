package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.network.chat.Component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

public class ThunderCondition extends RecipeCondition<ThunderCondition> {

    public static final MapCodec<ThunderCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(Codec.FLOAT.fieldOf("level").forGetter(ThunderCondition::getLevel))
                    .apply(instance, ThunderCondition::new));

    private final float level;

    public ThunderCondition() {
        this(0);
    }

    public ThunderCondition(float level) {
        this(false, level);
    }

    public ThunderCondition(boolean isReverse, float level) {
        super(isReverse);
        this.level = level;
    }

    public float getLevel() {
        return level;
    }

    @Override
    public RecipeConditionType<ThunderCondition> getType() {
        return GTRecipeConditions.THUNDER.get();
    }

    @Override
    public Component getTooltips() {
        return Component.translatable("recipe.condition.thunder.tooltip", level);
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return context.level().getThunderLevel(1) >= level;
    }

    @Override
    public ThunderCondition createTemplate() {
        return new ThunderCondition();
    }
}
