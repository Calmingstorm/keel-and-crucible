package com.gregtechceu.gtceu.fabric.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;

/** Harness-only, never a substitute for any of the canonical cases. */
public class ProjectionPilot {
    private static ServerLevel preparedLevel;

    @BeforeBatch(batch = "F17ProjectionPilot")
    public static void prepare(ServerLevel level) {
        preparedLevel = level;
    }

    @GameTest(template = "empty_5x5", batch = "F17ProjectionPilot", timeoutTicks = 35, setupTicks = 2L)
    public void f17BatchAndFurnaceFixtures(GameTestHelper helper) {
        helper.assertTrue(preparedLevel == helper.getLevel(), "Generated batch hook did not run");
        var flint = new ItemStack(Items.FLINT);
        var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:raw_materials/lead"));
        helper.assertTrue(flint.is(tag), "Canonical furnace tag fixture was not loaded");
        var recipeId = ResourceLocation.parse("kc_gametest:flint_to_prismarine_shard");
        helper.assertTrue(helper.getLevel().getRecipeManager()
                .getRecipesFor(RecipeType.SMELTING, new SingleRecipeInput(flint), helper.getLevel()).stream()
                .anyMatch(holder -> holder.id().equals(recipeId)), "Canonical furnace recipe fixture was not loaded");
        helper.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(4, 1, 4));
        helper.succeed();
    }

    @GameTest(template = "empty", required = false)
    public static void f17OptionalIdentity(GameTestHelper helper) {
        helper.assertTrue(helper.getLevel().getServer() instanceof net.minecraft.gametest.framework.GameTestServer,
                "Generated optional test did not run on the test server");
        helper.succeed();
    }
}
