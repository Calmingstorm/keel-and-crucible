package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.recipe.condition.AdjacentBlockCondition;
import com.gregtechceu.gtceu.common.recipe.condition.AdjacentFluidCondition;
import com.gregtechceu.gtceu.common.recipe.condition.BiomeCondition;
import com.gregtechceu.gtceu.common.recipe.condition.BiomeTagCondition;
import com.gregtechceu.gtceu.common.recipe.condition.DaytimeCondition;
import com.gregtechceu.gtceu.common.recipe.condition.DimensionCondition;
import com.gregtechceu.gtceu.common.recipe.condition.PositionYCondition;
import com.gregtechceu.gtceu.common.recipe.condition.RainingCondition;
import com.gregtechceu.gtceu.common.recipe.condition.ThunderCondition;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

import com.mojang.serialization.MapCodec;

/** Native IDs for conditions backed by a complete Fabric world predicate. */
public final class GTRecipeConditions {

    public static final ResourceKey<Registry<RecipeConditionType<?>>> KEY =
            ResourceKey.createRegistryKey(FabricRegistryBootstrap.id("recipe_condition"));
    public static final Registry<RecipeConditionType<?>> REGISTRY = FabricRegistryBuilder.createSimple(KEY)
            .attribute(RegistryAttribute.SYNCED).buildAndRegister();

    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<BiomeCondition>> BIOME =
            register("biome", BiomeCondition::new, BiomeCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<DimensionCondition>> DIMENSION =
            register("dimension", DimensionCondition::new, DimensionCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<BiomeTagCondition>> BIOME_TAG =
            register("biome_tag", BiomeTagCondition::new, BiomeTagCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<PositionYCondition>> POSITION_Y =
            register("pos_y", PositionYCondition::new, PositionYCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<RainingCondition>> RAINING =
            register("rain", RainingCondition::new, RainingCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<AdjacentFluidCondition>> ADJACENT_FLUID =
            register("adjacent_fluid", AdjacentFluidCondition::new, AdjacentFluidCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<AdjacentBlockCondition>> ADJACENT_BLOCK =
            register("adjacent_block", AdjacentBlockCondition::new, AdjacentBlockCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<ThunderCondition>> THUNDER =
            register("thunder", ThunderCondition::new, ThunderCondition.CODEC);
    public static final FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<DaytimeCondition>> DAYTIME =
            register("daytime", DaytimeCondition::new, DaytimeCondition.CODEC);

    private GTRecipeConditions() {}

    public static void init() {} // Enqueue the declarations before shared registration seals.

    private static <T extends RecipeCondition<T>> FabricRegistrations.Entry<RecipeConditionType<?>, RecipeConditionType<T>> register(
            String name, RecipeConditionType.ConditionFactory<T> factory, MapCodec<T> codec) {
        return FabricRegistryBootstrap.REGISTRATIONS.defer(REGISTRY, name, () -> new RecipeConditionType<>(factory, codec));
    }
}
