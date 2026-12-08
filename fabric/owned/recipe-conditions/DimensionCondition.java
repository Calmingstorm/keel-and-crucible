package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

public class DimensionCondition extends RecipeCondition<DimensionCondition> {

    public static final MapCodec<DimensionCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension")
                    .forGetter(DimensionCondition::getDimension)).apply(instance, DimensionCondition::new));

    private final ResourceKey<Level> dimension;

    public DimensionCondition() {
        this(Level.OVERWORLD);
    }

    public DimensionCondition(ResourceKey<Level> dimension) {
        this(false, dimension);
    }

    public DimensionCondition(boolean isReverse, ResourceKey<Level> dimension) {
        super(isReverse);
        this.dimension = dimension;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    @Override
    public RecipeConditionType<DimensionCondition> getType() {
        return GTRecipeConditions.DIMENSION.get();
    }

    @Override
    public boolean isOr() {
        return true;
    }

    @Override
    public Component getTooltips() {
        return Component.translatable("recipe.condition.dimension.tooltip", getDimensionName(dimension));
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return dimension.location().equals(context.level().dimension().location());
    }

    @Override
    public DimensionCondition createTemplate() {
        return new DimensionCondition();
    }

    public static Component getDimensionName(ResourceKey<Level> dimension) {
        return getDimensionName(dimension.location());
    }

    public static Component getDimensionName(ResourceLocation dimension) {
        return Component.translatableWithFallback(dimension.toLanguageKey("dimension"), dimension.toString());
    }
}
