package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

public class AdjacentFluidCondition extends RecipeCondition<AdjacentFluidCondition> {

    public static final MapCodec<AdjacentFluidCondition> CODEC = RecordCodecBuilder.mapCodec(instance ->
            RecipeCondition.isReverse(instance).and(
                    AdjacentConditionSupport.resolveAfterTagsLoad(RegistryCodecs.homogeneousList(Registries.FLUID))
                            .listOf().fieldOf("fluids").forGetter(condition -> condition.fluids))
                    .apply(instance, AdjacentFluidCondition::new));

    private final List<Supplier<HolderSet<Fluid>>> fluids;

    public AdjacentFluidCondition() {
        this(false, List.<Supplier<HolderSet<Fluid>>>of());
    }

    private AdjacentFluidCondition(boolean isReverse, List<Supplier<HolderSet<Fluid>>> fluids) {
        super(isReverse);
        this.fluids = List.copyOf(fluids);
    }

    public AdjacentFluidCondition(Collection<HolderSet<Fluid>> fluids) {
        this(false, fluids);
    }

    public AdjacentFluidCondition(boolean isReverse, Collection<HolderSet<Fluid>> fluids) {
        this(isReverse, fluids.stream().<Supplier<HolderSet<Fluid>>>map(set -> () -> set).toList());
    }

    public static AdjacentFluidCondition fromFluids(Collection<Fluid> fluids) {
        return new AdjacentFluidCondition(fluids.stream().map(Fluid::builtInRegistryHolder)
                .<HolderSet<Fluid>>map(HolderSet::direct).toList());
    }

    public static AdjacentFluidCondition fromFluids(Fluid... fluids) {
        return fromFluids(Arrays.asList(fluids));
    }

    public static AdjacentFluidCondition fromTags(Collection<TagKey<Fluid>> tags) {
        return new AdjacentFluidCondition(false, tags.stream()
                .<Supplier<HolderSet<Fluid>>>map(tag -> () -> BuiltInRegistries.FLUID.getOrCreateTag(tag)).toList());
    }

    @SafeVarargs
    public static AdjacentFluidCondition fromTags(TagKey<Fluid>... tags) {
        return fromTags(Arrays.asList(tags));
    }

    @Override
    public RecipeConditionType<AdjacentFluidCondition> getType() {
        return GTRecipeConditions.ADJACENT_FLUID.get();
    }

    @Override
    public Component getTooltips() {
        var text = Component.translatable("recipe.condition.adjacent_fluid.tooltip");
        for (var supplier : fluids) {
            var set = supplier.get();
            if (set.size() != 0) text.append(" ").append(FluidVariantAttributes.getName(FluidVariant.of(set.get(0).value())));
        }
        return text;
    }

    @Override
    public boolean testCondition(@Nullable GTRecipe recipe, Context context) {
        return AdjacentConditionSupport.matches(context, getOrInitFluids(recipe), (pos, selector) -> {
            var fluid = context.level().getFluidState(pos);
            return fluid.isSource() && fluid.is(selector);
        });
    }

    public List<HolderSet<Fluid>> getOrInitFluids(@Nullable GTRecipe recipe) {
        return AdjacentConditionSupport.resolve(fluids, recipe, "fluidA", "fluidB", BuiltInRegistries.FLUID,
                fluid -> !fluid.defaultFluidState().isEmpty());
    }

    @Override
    public AdjacentFluidCondition createTemplate() {
        return new AdjacentFluidCondition();
    }
}
