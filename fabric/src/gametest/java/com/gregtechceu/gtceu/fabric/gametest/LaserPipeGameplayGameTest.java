package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;
import com.gregtechceu.gtceu.common.pipelike.laser.LevelLaserPipeNet;
import com.gregtechceu.gtceu.fabric.registry.FabricLaserPipes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;

public final class LaserPipeGameplayGameTest implements FabricGameTest, ModInitializer {

    private static final Map<ServerPlayer, Action> ACTIONS = new IdentityHashMap<>();

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            Action action = ACTIONS.get(player);
            if (action == null || !action.pos.equals(hit.getBlockPos())) return InteractionResult.PASS;
            action.uses++;
            action.connectionsAtUse = action.pipe.getConnections();
            return action.deny ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> {
            Action action = ACTIONS.get(player);
            if (action == null || !action.pos.equals(pos)) return true;
            action.before++;
            action.beforeSawPipe = world.getBlockEntity(pos) == action.pipe && !action.pipe.isRemoved();
            return !action.deny;
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
            Action action = ACTIONS.get(player);
            if (action == null || !action.pos.equals(pos)) return;
            action.after++;
            action.afterSawRemoval = world.getBlockEntity(pos) == null && action.pipe.isRemoved();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sneakingPipeUseKeepsVanillaOrder(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(0, 2, 0));
        level.setBlockAndUpdate(pos, FabricLaserPipes.BLOCK.get().defaultBlockState());
        var pipe = (LaserPipeBlockEntity) level.getBlockEntity(pos);
        var player = BlockDropGameTest.survivalPlayer(test);
        var action = new Action(pos, pipe);
        ACTIONS.put(player, action);
        try {
            player.setShiftKeyDown(true);
            var cutters = new ItemStack(Items.SHEARS);
            player.setItemInHand(InteractionHand.MAIN_HAND, cutters);
            test.assertTrue(cutters.is(LaserPipeBlock.WIRE_CUTTERS) && player.isSecondaryUseActive(),
                    "Test requires the cutter tag and the real sneak-use branch");
            var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0.5, 0, 0), Direction.EAST, pos, false);

            action.deny = true;
            test.assertTrue(player.gameMode.useItemOn(player, level, cutters, InteractionHand.MAIN_HAND, hit) ==
                            InteractionResult.FAIL && action.uses == 1 && !pipe.isConnected(Direction.EAST) &&
                            cutters.getDamageValue() == 0,
                    "Fabric's veto must run before the pipe changes a face or damages the tool");

            action.deny = false;
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STICK));
            test.assertTrue(player.gameMode.useItemOn(player, level, cutters, InteractionHand.MAIN_HAND, hit) ==
                            InteractionResult.PASS && action.uses == 2 && !pipe.isConnected(Direction.EAST),
                    "The other non-bypassing hand must still suppress block use while sneaking");

            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            long tick = level.getGameTime();
            var accepted = player.gameMode.useItemOn(player, level, cutters, InteractionHand.MAIN_HAND, hit);
            test.assertTrue(accepted.consumesAction() && action.uses == 3 && action.connectionsAtUse == 0 &&
                            pipe.isConnected(Direction.EAST) && cutters.getDamageValue() == 1,
                    "Expected one toggle/charge after callback: result=" + accepted + ", calls=" + action.uses +
                            ", before=" + action.connectionsAtUse + ", after=" + pipe.getConnections() +
                            ", damage=" + cutters.getDamageValue());
            test.assertTrue(player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.OFF_HAND, hit) ==
                            InteractionResult.PASS && action.uses == 4 && pipe.isConnected(Direction.EAST) &&
                            cutters.getDamageValue() == 1 && tick == level.getGameTime(),
                    "Same-tick empty offhand fallback must not replay the main-hand action");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, cutters);
            test.assertTrue(player.gameMode.useItemOn(player, level, cutters, InteractionHand.OFF_HAND, hit)
                            .consumesAction() && action.uses == 5 && !pipe.isConnected(Direction.EAST) &&
                            cutters.getDamageValue() == 2 && tick == level.getGameTime(),
                    "A separate valid cutter use in the same tick must still toggle, with the correct hand");
            test.succeed();
        } finally {
            ACTIONS.remove(player);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void approvedCutterHarvestDropsPipeOnce(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(0, 2, 0));
        level.setBlockAndUpdate(pos, FabricLaserPipes.BLOCK.get().defaultBlockState());
        var pipe = (LaserPipeBlockEntity) level.getBlockEntity(pos);
        test.runAfterDelay(4, () -> verifyHarvest(test, pos, pipe));
    }

    private static void verifyHarvest(GameTestHelper test, BlockPos pos, LaserPipeBlockEntity pipe) {
        var level = test.getLevel();
        var graph = LevelLaserPipeNet.getOrCreate(level);
        test.assertTrue(graph.getNetFromPos(pos) != null, "Test requires an initialized live pipe node");
        var player = BlockDropGameTest.survivalPlayer(test);
        var action = new Action(pos, pipe);
        ACTIONS.put(player, action);
        try {
            var cutters = new ItemStack(Items.SHEARS);
            player.setItemInHand(InteractionHand.MAIN_HAND, cutters);
            var state = level.getBlockState(pos);
            test.assertTrue(state.requiresCorrectToolForDrops() && !cutters.isCorrectToolForDrops(state),
                    "Cutter harvest must exercise the pipe-specific exception, not vanilla shears harvest");
            action.deny = true;
            test.assertTrue(!player.gameMode.destroyBlock(pos) && action.before == 1 && action.beforeSawPipe &&
                            action.after == 0 && level.getBlockEntity(pos) == pipe && cutters.getDamageValue() == 0 &&
                            graph.getNetFromPos(pos) != null,
                    "A veto must leave the original pipe, graph and tool intact");
            action.deny = false;
            test.assertTrue(player.gameMode.destroyBlock(pos) && action.before == 2 && action.after == 1 &&
                            action.afterSawRemoval && level.getBlockState(pos).isAir() &&
                            graph.getNetFromPos(pos) == null,
                    "Permitted player break must remove the block and graph node before AFTER");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos),
                    e -> e.getItem().is(FabricLaserPipes.ITEM.get()));
            test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
                    "The production loot table must drop the harvested pipe exactly once");
            drops.forEach(Entity::discard);
            test.succeed();
        } finally {
            ACTIONS.remove(player);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    private static final class Action {
        private final BlockPos pos;
        private final LaserPipeBlockEntity pipe;
        private boolean deny;
        private int uses, connectionsAtUse, before, after;
        private boolean beforeSawPipe, afterSawRemoval;

        private Action(BlockPos pos, LaserPipeBlockEntity pipe) {
            this.pos = pos;
            this.pipe = pipe;
        }
    }
}
