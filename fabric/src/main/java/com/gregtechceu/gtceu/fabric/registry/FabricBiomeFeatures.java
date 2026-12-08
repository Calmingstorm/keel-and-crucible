package com.gregtechceu.gtceu.fabric.registry;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Fabric equivalent of the pinned native raw oil sprout biome modifier. */
public final class FabricBiomeFeatures {

    public static final ResourceKey<PlacedFeature> RAW_OIL_SPROUT = ResourceKey.create(
            Registries.PLACED_FEATURE, FabricRegistryBootstrap.id("raw_oil_sprout"));

    private FabricBiomeFeatures() {}

    public static void initialize() {
        BiomeModifications.create(RAW_OIL_SPROUT.location()).add(ModificationPhase.ADDITIONS,
                context -> context.hasTag(BiomeTags.IS_OVERWORLD) && !context.hasPlacedFeature(RAW_OIL_SPROUT),
                context -> context.getGenerationSettings().addFeature(GenerationStep.Decoration.FLUID_SPRINGS,
                        RAW_OIL_SPROUT));
    }
}
