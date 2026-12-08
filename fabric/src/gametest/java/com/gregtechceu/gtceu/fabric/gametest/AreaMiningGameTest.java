package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.GTCasingBlocks;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.fabric.item.AreaMiningTool;
import com.gregtechceu.gtceu.fabric.item.GTToolDamage;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class AreaMiningGameTest implements FabricGameTest, ModInitializer {

    private static final BlockPos CENTER = new BlockPos(1, 1, 2);
    private static final BlockPos FIRST = CENTER.west();
    private static final BlockPos LAST = CENTER.east();
    private static Item pick;
    private static ServerPlayer vetoPlayer;
    private static BlockPos vetoPos;

    @Override
    public void onInitialize() {
        pick = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "area_pick"), new TestPick());
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                player != vetoPlayer || !pos.equals(vetoPos));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void minesRegisteredCasingsThroughVanillaAndRelocatesEachDrop(GameTestHelper test) {
        var player = player(test);
        var tool = player.getMainHandItem();
        // Registered F12 component: both primary and secondary drops must use the actual spawn path.
        tool.set(GTDataComponents.RELOCATE_MINED_BLOCKS.get(), Unit.INSTANCE);
        row(test);
        test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(CENTER)), "Primary casing did not break");
        assertAir(test, CENTER, FIRST, LAST);
        test.assertTrue(tool.getDamageValue() == 3, "Fixture should take one damage for each casing");
        test.assertTrue(player.getInventory().countItem(GTCasingBlocks.CASING_COKE_BRICKS.item().get()) == 3,
                "Loot ran more or less than once for each casing");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void primaryAndSecondaryVetoesDoNotBypassFabric(GameTestHelper test) {
        var player = player(test);
        var tool = player.getMainHandItem();
        row(test);
        vetoPlayer = player;
        try {
            vetoPos = test.absolutePos(CENTER);
            test.assertTrue(!player.gameMode.destroyBlock(vetoPos), "Fabric rejected the primary casing");
            assertCasings(test, CENTER, FIRST, LAST);
            test.assertTrue(tool.getDamageValue() == 0, "Rejected primary wore the tool");

            vetoPos = test.absolutePos(FIRST);
            test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(CENTER)), "Approved primary break failed");
            assertAir(test, CENTER);
            assertCasings(test, FIRST, LAST);
            test.assertTrue(tool.getDamageValue() == 1, "Sweep must stop at the first rejected secondary");
        } finally {
            vetoPlayer = null;
            vetoPos = null;
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sneakingAndBrokenToolDoNotSweep(GameTestHelper test) {
        var player = player(test);
        var tool = player.getMainHandItem();
        row(test);
        player.setShiftKeyDown(true);
        test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(CENTER)), "Sneak primary break failed");
        assertAir(test, CENTER);
        assertCasings(test, FIRST, LAST);

        row(test);
        player.setShiftKeyDown(false);
        tool.setDamageValue(tool.getMaxDamage() - 1);
        test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(CENTER)), "Final primary break failed");
        test.assertTrue(tool.isEmpty(), "Fixture should break on the first secondary");
        assertAir(test, CENTER, FIRST);
        assertCasings(test, LAST);
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void filtersIneligibleBlocksAndDoesNotUseAnUnrelatedHit(GameTestHelper test) {
        var player = player(test);
        var center = test.absolutePos(CENTER);
        row(test);
        test.setBlock(FIRST, Blocks.OBSIDIAN);
        test.setBlock(LAST, Blocks.OAK_PLANKS);
        test.assertTrue(player.gameMode.destroyBlock(center), "Primary break failed");
        test.assertBlockPresent(Blocks.OBSIDIAN, FIRST);
        test.assertBlockPresent(Blocks.OAK_PLANKS, LAST);

        row(test);
        // Aim at a different block and move the center outside the player's ray range. Invoking
        // the final game-mode operation directly still breaks that center; the sweep must not.
        player.setPos(player.getX(), player.getY(), player.getZ() - 12);
        test.assertTrue(player.gameMode.destroyBlock(center), "Primary without a matching hit failed");
        assertCasings(test, FIRST, LAST);
        test.succeed();
    }

    private static ServerPlayer player(GameTestHelper test) {
        var player = BlockDropGameTest.survivalPlayer(test);
        var center = test.absolutePos(CENTER);
        player.setPos(center.getX() + 0.5, center.getY() + 0.5 - player.getEyeHeight(), center.getZ() - 1.5);
        player.setYRot(0);
        player.setXRot(0);
        player.getInventory().setItem(0, new ItemStack(pick));
        return player;
    }

    private static void row(GameTestHelper test) {
        var block = GTCasingBlocks.CASING_COKE_BRICKS.block().get();
        for (var pos : new BlockPos[] { CENTER, FIRST, LAST }) test.setBlock(pos, block);
    }

    private static void assertCasings(GameTestHelper test, BlockPos... positions) {
        for (var pos : positions) test.assertBlockPresent(GTCasingBlocks.CASING_COKE_BRICKS.block().get(), pos);
    }

    private static void assertAir(GameTestHelper test, BlockPos... positions) {
        for (var pos : positions) test.assertBlockPresent(Blocks.AIR, pos);
    }

    /** Test-only pick using the vanilla Tool component and the F13 mechanical GT wear rule. */
    private static final class TestPick extends PickaxeItem implements AreaMiningTool {

        private TestPick() {
            super(Tiers.DIAMOND, new Item.Properties());
        }

        @Override
        public MiningArea miningArea(ItemStack stack) {
            return new MiningArea(1, 0, 0);
        }

        @Override
        public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
            if (!level.isClientSide() && state.getDestroySpeed(level, pos) != 0) {
                GTToolDamage.damage(stack, miner, 1);
            }
            return true;
        }
    }
}
