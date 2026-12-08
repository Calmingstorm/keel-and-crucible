package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

public class AdjacentBlockCondition extends RecipeCondition<AdjacentBlockCondition> {

    public static final MapCodec<AdjacentBlockCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(
                    AdjacentConditionSupport.resolveAfterTagsLoad(RegistryCodecs.homogeneousList(Registries.BLOCK))
                            .listOf().fieldOf("blocks").forGetter(condition -> condition.blocks))
                    .apply(instance, AdjacentBlockCondition::new));

    private final List<Supplier<HolderSet<Block>>> blocks;

    public AdjacentBlockCondition() {
        this(false, List.<Supplier<HolderSet<Block>>>of());
    }

    private AdjacentBlockCondition(boolean isReverse, List<Supplier<HolderSet<Block>>> blocks) {
        super(isReverse);
        this.blocks = List.copyOf(blocks);
    }

    public AdjacentBlockCondition(Collection<HolderSet<Block>> blocks) {
        this(false, blocks);
    }

    public AdjacentBlockCondition(boolean isReverse, Collection<HolderSet<Block>> blocks) {
        this(isReverse, blocks.stream().<Supplier<HolderSet<Block>>>map(set -> () -> set).toList());
    }

    public static AdjacentBlockCondition fromBlocks(Collection<Block> blocks) {
        return new AdjacentBlockCondition(blocks.stream().map(Block::builtInRegistryHolder)
                .<HolderSet<Block>>map(HolderSet::direct).toList());
    }

    public static AdjacentBlockCondition fromBlocks(Block... blocks) {
        return fromBlocks(Arrays.asList(blocks));
    }

    public static AdjacentBlockCondition fromTags(Collection<TagKey<Block>> tags) {
        return new AdjacentBlockCondition(false, tags.stream()
                .<Supplier<HolderSet<Block>>>map(tag -> () -> BuiltInRegistries.BLOCK.getOrCreateTag(tag)).toList());
    }

    @SafeVarargs
    public static AdjacentBlockCondition fromTags(TagKey<Block>... tags) {
        return fromTags(Arrays.asList(tags));
    }

    @Override
    public RecipeConditionType<AdjacentBlockCondition> getType() {
        return GTRecipeConditions.ADJACENT_BLOCK.get();
    }

    @Override
    public Component getTooltips() {
        return Component.translatable("recipe.condition.adjacent_block.tooltip");
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return AdjacentConditionSupport.matches(context, getOrInitBlocks(recipe),
                (pos, selector) -> context.level().getBlockState(pos).is(selector));
    }

    public List<HolderSet<Block>> getOrInitBlocks(@Nullable GTRecipe recipe) {
        return AdjacentConditionSupport.resolve(blocks, recipe, "blockA", "blockB", BuiltInRegistries.BLOCK,
                block -> !block.defaultBlockState().isAir());
    }

    @Override
    public AdjacentBlockCondition createTemplate() {
        return new AdjacentBlockCondition();
    }
}
