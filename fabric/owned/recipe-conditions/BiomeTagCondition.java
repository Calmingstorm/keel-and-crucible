package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

public class BiomeTagCondition extends RecipeCondition<BiomeTagCondition> {

    public static final MapCodec<BiomeTagCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(
                    TagKey.codec(Registries.BIOME).fieldOf("biome_tag").forGetter(BiomeTagCondition::getBiome))
                    .apply(instance, BiomeTagCondition::new));

    public static final BiomeTagCondition INSTANCE = new BiomeTagCondition();

    private final TagKey<Biome> biome;

    public BiomeTagCondition() {
        this(BiomeTags.IS_OVERWORLD);
    }

    public BiomeTagCondition(TagKey<Biome> biome) {
        this(false, biome);
    }

    public BiomeTagCondition(boolean isReverse, TagKey<Biome> biome) {
        super(isReverse);
        this.biome = biome;
    }

    public TagKey<Biome> getBiome() {
        return biome;
    }

    @Override
    public RecipeConditionType<BiomeTagCondition> getType() {
        return GTRecipeConditions.BIOME_TAG.get();
    }

    @Override
    public boolean isOr() {
        return true;
    }

    @Override
    public Component getTooltips() {
        return Component.translatable("recipe.condition.biome.tooltip",
                Component.translatableWithFallback(biome.location().toLanguageKey("biome"), biome.location().toString()));
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return context.level().getBiome(context.pos()).is(biome);
    }

    @Override
    public BiomeTagCondition createTemplate() {
        return new BiomeTagCondition();
    }
}
