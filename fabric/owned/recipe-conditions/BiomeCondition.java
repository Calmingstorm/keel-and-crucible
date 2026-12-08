package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

public class BiomeCondition extends RecipeCondition<BiomeCondition> {

    public static final MapCodec<BiomeCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(
                    ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(BiomeCondition::getBiome))
                    .apply(instance, BiomeCondition::new));

    private final ResourceKey<Biome> biome;

    public BiomeCondition() {
        this(Biomes.PLAINS);
    }

    public BiomeCondition(ResourceKey<Biome> biome) {
        this(false, biome);
    }

    public BiomeCondition(boolean isReverse, ResourceKey<Biome> biome) {
        super(isReverse);
        this.biome = biome;
    }

    public ResourceKey<Biome> getBiome() {
        return biome;
    }

    @Override
    public RecipeConditionType<BiomeCondition> getType() {
        return GTRecipeConditions.BIOME.get();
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
    public BiomeCondition createTemplate() {
        return new BiomeCondition();
    }
}
