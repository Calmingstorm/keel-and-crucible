package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.worldgen.GTFeatures;
import com.gregtechceu.gtceu.common.worldgen.feature.configurations.FluidSproutConfiguration;
import com.gregtechceu.gtceu.common.worldgen.feature.configurations.StoneBlobConfiguration;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.material.Fluids;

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
}
