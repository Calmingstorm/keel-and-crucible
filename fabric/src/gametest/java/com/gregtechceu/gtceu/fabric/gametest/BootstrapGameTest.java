package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;

import java.util.List;
import java.util.Set;

public final class BootstrapGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void commonInit(GameTestHelper helper) {
        helper.assertTrue(FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER,
                "Expected a dedicated server");
        helper.assertTrue(GTFabric.isInitialized(), "Common mod initializer did not execute");
        helper.assertTrue("active".equals(GTBlockStateProperties.ACTIVE.getName()) &&
                "natural".equals(GTBlockStateProperties.NATURAL.getName()) &&
                Set.copyOf(GTBlockStateProperties.VERTICAL_FACING.getPossibleValues())
                        .equals(Set.of(Direction.UP, Direction.DOWN)), "Projected block properties changed");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void requiredResourceInjection(GameTestHelper helper) {
        helper.assertTrue(GTFabric.resourceLoads() > 0, "Required server resource hook did not execute");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void widenedCraftingInput(GameTestHelper helper) {
        var input = new CraftingInput(1, 1, List.of(new ItemStack(Items.STICK)));
        helper.assertTrue(input.getItem(0).is(Items.STICK), "Widened vanilla constructor did not work");
        helper.succeed();
    }
}
