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

public class RainingCondition extends RecipeCondition<RainingCondition> {

    public static final MapCodec<RainingCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(Codec.FLOAT.fieldOf("level").forGetter(RainingCondition::getLevel))
                    .apply(instance, RainingCondition::new));

    private final float level;

    public RainingCondition() {
        this(0);
    }

    public RainingCondition(float level) {
        this(false, level);
    }

    public RainingCondition(boolean isReverse, float level) {
        super(isReverse);
        this.level = level;
    }

    public float getLevel() {
        return level;
    }

    @Override
    public RecipeConditionType<RainingCondition> getType() {
        return GTRecipeConditions.RAINING.get();
    }

    @Override
    public Component getTooltips() {
        return Component.translatable("recipe.condition.rain.tooltip", level);
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return context.level().getRainLevel(1) >= level;
    }

    @Override
    public RainingCondition createTemplate() {
        return new RainingCondition();
    }
}
