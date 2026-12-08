package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.GTCasingBlocks;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.phys.AABB;

import com.mojang.authlib.GameProfile;

import java.util.List;
import java.util.UUID;

public final class BlockDropGameTest implements FabricGameTest {

    private static final BlockPos RELATIVE_POS = new BlockPos(1, 2, 1);

    @GameTest(template = EMPTY_STRUCTURE)
    public void productionLootRelocatesOnlyOnBreak(GameTestHelper test) {
        var level = test.getLevel();
        var casing = GTCasingBlocks.CASING_COKE_BRICKS;
        var block = casing.block().get();
        var item = casing.item().get();
        var pos = test.absolutePos(RELATIVE_POS);
        var player = survivalPlayer(test);

        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        test.setBlock(RELATIVE_POS, block);
        test.assertTrue(player.gameMode.destroyBlock(pos), "Unmarked-tool break failed");
        var original = worldDrops(test, pos, item);
        test.assertTrue(original.size() == 1 && original.getFirst().getItem().getCount() == 1
                        && inventoryCount(player, item) == 0,
                "Unmarked tool must leave the registered casing's vanilla item in the world");
        original.getFirst().discard();

        var tool = equipRelocationTool(player);
        test.setBlock(RELATIVE_POS, block);
        var preview = Block.getDrops(block.defaultBlockState(), level, pos, level.getBlockEntity(pos), player, tool);
        test.assertTrue(preview.size() == 1 && preview.getFirst().is(item) && preview.getFirst().getCount() == 1
                        && inventoryCount(player, item) == 0 && worldDrops(test, pos, item).isEmpty(),
                "Calling getDrops to inspect real loot must not dispense it");

        test.assertTrue(player.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "First casing break failed");
        test.assertTrue(inventoryCount(player, item) == 1 && worldDrops(test, pos, item).isEmpty(),
                "First break must relocate exactly one item without spawning it");

        // A fresh break even at the same position and tick is not a duplicate dispatch. Use the tool's
        // final durability so the second break must use the tool snapshot passed to vanilla loot.
        tool.setDamageValue(tool.getMaxDamage() - 1);
        test.setBlock(RELATIVE_POS, block);
        test.assertTrue(player.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "Second casing break failed");
        test.assertTrue(tool.isEmpty() && inventoryCount(player, item) == 2
                        && worldDrops(test, pos, item).isEmpty(),
                "Second same-tick break must relocate once, even when the live tool breaks before loot");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void partialAndFullInventoryKeepWorldRemainder(GameTestHelper test) {
        var player = survivalPlayer(test);
        var inventory = player.getInventory();
        for (int slot = 1; slot < Inventory.INVENTORY_SIZE; slot++) {
            inventory.setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        inventory.setItem(1, new ItemStack(Items.SEA_PICKLE, 63));
        equipRelocationTool(player);

        // Vanilla's sea pickle loot is one stack of four, allowing a deterministic partial insertion.
        var pos = test.absolutePos(RELATIVE_POS);
        var pickles = Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 4)
                .setValue(SeaPickleBlock.WATERLOGGED, false);
        test.setBlock(RELATIVE_POS.below(), Blocks.STONE);
        test.setBlock(RELATIVE_POS, pickles);
        test.assertTrue(player.gameMode.destroyBlock(pos), "Partial-inventory break failed");
        var partial = worldDrops(test, pos, Items.SEA_PICKLE);
        test.assertTrue(inventoryCount(player, Items.SEA_PICKLE) == 64 && partial.size() == 1
                        && partial.getFirst().getItem().getCount() == 3,
                "The one that fits must go to inventory and the other three must retain vanilla world spawning");
        partial.getFirst().discard();

        test.setBlock(RELATIVE_POS, pickles);
        test.assertTrue(player.gameMode.destroyBlock(pos), "Full-inventory break failed");
        var rejected = worldDrops(test, pos, Items.SEA_PICKLE);
        test.assertTrue(inventoryCount(player, Items.SEA_PICKLE) == 64 && rejected.size() == 1
                        && rejected.getFirst().getItem().getCount() == 4,
                "A full inventory must leave all four items to vanilla spawning");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void canceledAndDropDisabledBreaksDoNotRelocate(GameTestHelper test) {
        var level = test.getLevel();
        var player = survivalPlayer(test);
        var tool = equipRelocationTool(player);
        var casing = GTCasingBlocks.CASING_COKE_BRICKS;
        var block = casing.block().get();
        var item = casing.item().get();
        var pos = test.absolutePos(RELATIVE_POS);
        test.setBlock(RELATIVE_POS, block);

        var veto = new BreakVeto(player, pos);
        BreakVeto.active = veto;
        try {
            test.assertTrue(!player.gameMode.destroyBlock(pos), "Fabric BEFORE veto did not cancel the break");
            test.assertTrue(veto.canceled == 1 && level.getBlockState(pos).is(block) && tool.getDamageValue() == 0
                            && inventoryCount(player, item) == 0 && worldDrops(test, pos, item).isEmpty(),
                    "Canceled break must leave the original block, tool and inventory alone and spawn nothing");
        } finally {
            BreakVeto.active = null;
        }

        var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previous = rule.get();
        rule.set(false, level.getServer());
        try {
            test.assertTrue(player.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos),
                    "Disabling drops must not cancel the break");
            test.assertTrue(inventoryCount(player, item) == 0 && worldDrops(test, pos, item).isEmpty(),
                    "doTileDrops=false must suppress both world drops and inventory relocation");
        } finally {
            rule.set(previous, level.getServer());
        }
        test.succeed();
    }

    private static ItemStack equipRelocationTool(ServerPlayer player) {
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.set(GTDataComponents.RELOCATE_MINED_BLOCKS.get(), Unit.INSTANCE);
        player.getInventory().setItem(0, tool);
        return tool;
    }

    private static int inventoryCount(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static List<ItemEntity> worldDrops(GameTestHelper test, BlockPos pos, Item item) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos), e -> e.getItem().is(item));
    }

    static ServerPlayer survivalPlayer(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var profile = new GameProfile(UUID.randomUUID(), "drop-gametest");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        // Vanilla's GameTest mock is creative. This detached survival player exercises the actual
        // game mode, durability and inventory code; only outbound network traffic is discarded.
        var player = new ServerPlayer(server, level, profile, cookie.clientInformation());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                cookie) {
            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {}
        };
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 0;
        return player;
    }

    private static final class BreakVeto {

        private static BreakVeto active;

        static {
            // Installed once on the game thread, inert outside the single scoped veto in this test.
            PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) ->
                    active == null || player != active.player || !pos.equals(active.pos));
            PlayerBlockBreakEvents.CANCELED.register((world, player, pos, state, entity) -> {
                if (active != null && player == active.player && pos.equals(active.pos)) {
                    active.canceled++;
                }
            });
        }

        private final ServerPlayer player;
        private final BlockPos pos;
        private int canceled;

        private BreakVeto(ServerPlayer player, BlockPos pos) {
            this.player = player;
            this.pos = pos;
        }
    }
}
