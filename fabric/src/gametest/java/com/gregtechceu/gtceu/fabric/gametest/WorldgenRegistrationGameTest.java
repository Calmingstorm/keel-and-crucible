package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.worldgen.GTFeatures;
import com.gregtechceu.gtceu.common.data.worldgen.GTPlacementModifiers;
import com.gregtechceu.gtceu.common.worldgen.feature.configurations.FluidSproutConfiguration;
import com.gregtechceu.gtceu.common.worldgen.feature.configurations.StoneBlobConfiguration;
import com.gregtechceu.gtceu.common.worldgen.modifier.RubberTreeChancePlacement;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;
import com.gregtechceu.gtceu.fabric.registry.FabricBiomeFeatures;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.material.Fluids;

import java.util.Optional;

public final class WorldgenRegistrationGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void boundFeatureDispatch(GameTestHelper helper) {
        var stone = GTFeatures.STONE_BLOB;
        var fluid = GTFeatures.FLUID_SPROUT;
        var registry = BuiltInRegistries.FEATURE;
        helper.assertTrue(stone.holder() == registry.getHolderOrThrow(stone.key()) && stone.holder().isBound()
                && fluid.holder() == registry.getHolderOrThrow(fluid.key()) && fluid.holder().isBound()
                && registry.getId(stone.get()) < registry.getId(fluid.get()),
                "Native feature order or registry holder binding changed");

        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var blob = ConfiguredFeature.DIRECT_CODEC.parse(ops, JsonParser.parseString("""
                {"type":"gtceu:stone_blob","config":{"size":4,"state":{
                    "target":{"predicate_type":"minecraft:block_match","block":"minecraft:stone"},
                    "state":{"Name":"minecraft:granite"}}}}
                """)).getOrThrow();
        helper.assertTrue(blob.feature() == stone.get() && blob.config() instanceof StoneBlobConfiguration conf
                && conf.state().state.is(Blocks.GRANITE) && conf.size().getMinValue() == 4,
                "Stone blob did not use the native feature and configuration");

        var sprout = ConfiguredFeature.DIRECT_CODEC.parse(ops, JsonParser.parseString("""
                {"type":"gtceu:fluid_sprout","config":{
                    "fluid":"minecraft:water","size":4,"surface_offset":2,"sprout_chance":0.4}}
                """)).getOrThrow();
        helper.assertTrue(sprout.feature() == fluid.get() && sprout.config() instanceof FluidSproutConfiguration conf
                && conf.fluid() == Fluids.WATER && conf.surfaceOffset().getMaxValue() == 2,
                "Fluid sprout did not use the native feature and configuration");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void nativeRawOilWorldgenData(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var id = FabricRegistryBootstrap.id("raw_oil_sprout");
        var configured = access.registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getHolderOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, id));
        var placed = access.registryOrThrow(Registries.PLACED_FEATURE)
                .getHolderOrThrow(FabricBiomeFeatures.RAW_OIL_SPROUT);
        var rawOil = BuiltInRegistries.FLUID.get(FabricRegistryBootstrap.id("raw_oil"));
        helper.assertTrue(placed.value().feature() == configured && placed.value().placement().size() == 4,
                "Placed raw oil sprout lost its actual configured holder or native modifiers");
        helper.assertTrue(configured.value().feature() == GTFeatures.FLUID_SPROUT.get()
                        && configured.value().config() instanceof FluidSproutConfiguration configuration
                        && configuration.fluid() == rawOil && rawOil != Fluids.EMPTY
                        && configuration.size().getMinValue() == 9 && configuration.size().getMaxValue() == 13
                        && configuration.surfaceOffset().getMinValue() == 6
                        && configuration.surfaceOffset().getMaxValue() == 9 && configuration.sproutChance() == 0.4f,
                "Raw oil sprout did not decode its real native fluid and settings");
        var biomes = access.registryOrThrow(Registries.BIOME);
        var plains = biomes.getHolderOrThrow(Biomes.PLAINS);
        var nether = biomes.getHolderOrThrow(Biomes.NETHER_WASTES);
        int stage = GenerationStep.Decoration.FLUID_SPRINGS.ordinal();
        var stages = plains.value().getGenerationSettings().features();
        helper.assertTrue(plains.is(BiomeTags.IS_OVERWORLD) && stage < stages.size()
                        && stages.get(stage).stream().filter(entry -> entry.is(placed.key())).count() == 1,
                "Raw oil sprout must appear once in the overworld fluid-springs generation step");
        helper.assertTrue(!nether.is(BiomeTags.IS_OVERWORLD)
                        && !nether.value().getGenerationSettings().hasFeature(placed.value()),
                "Raw oil sprout must not be injected into a non-overworld biome");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void boundPlacementDispatch(GameTestHelper helper) {
        var biomeType = GTPlacementModifiers.BIOME_DEPENDENT;
        var rubberType = GTPlacementModifiers.RUBBER_TREE_CHANCE;
        var registry = BuiltInRegistries.PLACEMENT_MODIFIER_TYPE;
        helper.assertTrue(biomeType.holder() == registry.getHolderOrThrow(biomeType.key())
                        && rubberType.holder() == registry.getHolderOrThrow(rubberType.key())
                        && registry.getId(biomeType.get()) < registry.getId(rubberType.get()),
                "Native placement IDs lack bound registry holders or changed relative order");
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var liveBiome = level.getBiome(pos).unwrapKey().orElseThrow().location();
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var modifier = PlacementModifier.CODEC.parse(ops, JsonParser.parseString("""
                {"type":"gtceu:biome_dependent","modifiers":[[
                    {"biomes":"%s","added_weight":0},
                    {"biomes":"%s","added_weight":1}]]}
                """.formatted(liveBiome, liveBiome))).getOrThrow();
        var rubber = PlacementModifier.CODEC.parse(ops,
                JsonParser.parseString("{\"type\":\"gtceu:rubber_tree_chance\"}")).getOrThrow();
        helper.assertTrue(modifier.type() == biomeType.get() && rubber.type() == rubberType.get()
                && rubber == RubberTreeChancePlacement.INSTANCE, "Placement codec used the wrong native type");

        var context = new PlacementContext(level, level.getChunkSource().getGenerator(), Optional.empty());
        var settings = ConfigHolder.INSTANCE.worldgen;
        var original = settings.rubberTreeSpawnChance;
        try {
            settings.rubberTreeSpawnChance = 0;
            helper.assertTrue(rubber.getPositions(context, RandomSource.create(3), pos).count() == 0,
                    "No rubber trees should spawn at probability zero");
            settings.rubberTreeSpawnChance = 1;
            helper.assertTrue(rubber.getPositions(context, RandomSource.create(3), pos).toList().equals(java.util.List.of(pos)),
                    "A guaranteed placement should preserve its position");
        } finally {
            settings.rubberTreeSpawnChance = original;
        }
        var chance = (com.gregtechceu.gtceu.common.worldgen.modifier.BiomeDependentPlacement) modifier;
        var sample = chance.modifiers.getFirst();
        helper.assertTrue(sample.biomes.size() == 1 && sample.biomes.contains(level.getBiome(pos))
                        && sample.applyAsInt(level.getBiome(pos)) == 1,
                "Composite biome weights did not preserve live union and summed weights");
        helper.succeed();
    }
}
