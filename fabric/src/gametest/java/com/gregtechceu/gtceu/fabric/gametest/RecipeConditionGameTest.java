package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;
import com.gregtechceu.gtceu.common.recipe.condition.AdjacentBlockCondition;
import com.gregtechceu.gtceu.common.recipe.condition.AdjacentFluidCondition;
import com.gregtechceu.gtceu.common.recipe.condition.DimensionCondition;
import com.gregtechceu.gtceu.common.recipe.condition.PositionYCondition;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;

public final class RecipeConditionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void nativeConditionDispatch(GameTestHelper helper) {
        var level = helper.getLevel();
        var context = new RecipeCondition.Context(level, helper.absolutePos(new BlockPos(1, 2, 1)));
        var access = level.registryAccess();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var dimensionJson = JsonParser.parseString("""
                {"type":"gtceu:dimension","dimension":"minecraft:overworld"}
                """).getAsJsonObject();
        var decoded = RecipeCondition.deserialize(access, dimensionJson);
        helper.assertTrue(decoded instanceof DimensionCondition dimension
                        && dimension.getDimension().equals(Level.OVERWORLD) && dimension.isOr()
                        && dimension.getType() == GTRecipeConditions.DIMENSION.get()
                        && GTRecipeConditions.REGISTRY.getHolderOrThrow(GTRecipeConditions.DIMENSION.key())
                                == GTRecipeConditions.DIMENSION.holder()
                        && dimension.check(context) && dimension.serialize(access).equals(dimensionJson),
                "Native dimension dispatch lost its registry holder, key, or real predicate");

        int y = context.pos().getY();
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            RecipeCondition.STREAM_CODEC.encode(packet, new PositionYCondition(true, y, y + 1));
            var fromNetwork = RecipeCondition.STREAM_CODEC.decode(packet);
            helper.assertTrue(fromNetwork instanceof PositionYCondition position && position.getMin() == y
                            && position.getMax() == y + 1 && position.isReverse() && !position.check(context)
                            && position.check(new RecipeCondition.Context(level, context.pos().below()))
                            && !packet.isReadable(),
                    "Packet round trip lost the native bounds or reverse predicate");
        } finally {
            packet.release();
        }
        helper.assertTrue(RecipeCondition.CODEC.parse(ops, JsonParser.parseString("""
                        {"type":"gtceu:steam_vent"}
                        """)).error().isPresent(), "Unported steam vent must not decode as a placeholder");
        helper.assertTrue(RecipeCondition.CODEC.parse(ops, JsonParser.parseString("""
                        {"type":"gtceu:pos_y","min":0}
                        """)).error().isPresent(), "A position condition missing max must fail decoding");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void nativeAdjacentConditionPredicates(GameTestHelper helper) {
        var level = helper.getLevel();
        var access = level.registryAccess();
        var center = new BlockPos(1, 2, 1);
        var context = new RecipeCondition.Context(level, helper.absolutePos(center));
        var blockJson = JsonParser.parseString("""
                {"type":"gtceu:adjacent_block","blocks":[["minecraft:diamond_block"],["minecraft:emerald_block"]]}
                """).getAsJsonObject();
        var fluidJson = JsonParser.parseString("""
                {"type":"gtceu:adjacent_fluid","fluids":["#minecraft:water"]}
                """).getAsJsonObject();
        var block = RecipeCondition.deserialize(access, blockJson);
        var fluid = RecipeCondition.deserialize(access, fluidJson);
        helper.assertTrue(block instanceof AdjacentBlockCondition && fluid instanceof AdjacentFluidCondition,
                "Adjacency did not dispatch to registered native condition classes");
        helper.setBlock(center.east(), Blocks.DIAMOND_BLOCK);
        helper.setBlock(center.offset(1, 1, 1), Blocks.EMERALD_BLOCK);
        helper.assertTrue(!block.check(context), "A corner must not satisfy a required block selector");
        helper.setBlock(center.offset(1, 0, 1), Blocks.EMERALD_BLOCK);
        helper.assertTrue(block.check(context), "A face and an edge must satisfy these two block selectors");

        helper.setBlock(center.west(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
        helper.assertTrue(!fluid.check(context), "Flowing water must not satisfy a source-fluid selector");
        helper.setBlock(center.west(), Blocks.WATER);
        helper.assertTrue(fluid.check(context) && fluid.serialize(access).equals(fluidJson),
                "A water source must satisfy the live water tag and preserve its named selector");
        helper.succeed();
    }
}
