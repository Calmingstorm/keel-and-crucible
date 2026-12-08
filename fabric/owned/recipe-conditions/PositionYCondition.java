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

public class PositionYCondition extends RecipeCondition<PositionYCondition> {

    public static final MapCodec<PositionYCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(instance.group(
                    Codec.INT.fieldOf("min").forGetter(PositionYCondition::getMin),
                    Codec.INT.fieldOf("max").forGetter(PositionYCondition::getMax)))
                    .apply(instance, PositionYCondition::new));

    private final int min;
    private final int max;

    public PositionYCondition() {
        this(0, 0);
    }

    public PositionYCondition(int min, int max) {
        this(false, min, max);
    }

    public PositionYCondition(boolean isReverse, int min, int max) {
        super(isReverse);
        this.min = min;
        this.max = max;
    }

    public int getMin() {
        return min;
    }

    public int getMax() {
        return max;
    }

    @Override
    public RecipeConditionType<PositionYCondition> getType() {
        return GTRecipeConditions.POSITION_Y.get();
    }

    @Override
    public Component getTooltips() {
        return Component.translatable("recipe.condition.pos_y.tooltip", min, max);
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        int y = context.pos().getY();
        return y >= min && y <= max;
    }

    @Override
    public PositionYCondition createTemplate() {
        return new PositionYCondition();
    }
}
