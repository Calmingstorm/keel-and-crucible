package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.transfer.AdjacentTransfer;
import com.gregtechceu.gtceu.fabric.transfer.TransferLookups;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

public final class TransferLookupsGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void sidedAdjacencyAndReplacement(GameTestHelper helper) {
        var level = helper.getLevel();
        var target = helper.absolutePos(new BlockPos(1, 1, 1));
        var origin = target.west();
        var neighbor = new TransferLookups.Neighbor(level, origin, Direction.EAST);
        helper.assertTrue(neighbor.items() == null && neighbor.fluids() == null, "Unexpected initial provider");
        level.setBlockAndUpdate(target, LookupFixtures.block.defaultBlockState());
        var original = (LookupFixtures.FixtureEntity) level.getBlockEntity(target);
        helper.assertTrue(neighbor.items() == original.items && neighbor.fluids() == original.fluids,
                "Cached miss survived block placement or queried the wrong face");
        helper.assertTrue(TransferLookups.blockItems(level, target, Direction.EAST) == null &&
                TransferLookups.blockFluids(level, target, null) == null, "Provider escaped its side policy");

        var home = new SimpleContainer(new ItemStack(Items.STICK, 10), new ItemStack(Items.BRICK, 3));
        var source = InventoryStorage.of(home, null);
        var stick = ItemVariant.of(Items.STICK);
        helper.assertValueEqual(AdjacentTransfer.pushItems(level, origin, Direction.EAST, source, stick::equals, 6),
                6L, "filtered exact push");
        helper.assertValueEqual(AdjacentTransfer.pullItems(neighbor, source, stick::equals, 2),
                2L, "filtered exact pull");
        helper.assertValueEqual(home.getItem(0).getCount(), 6, "remaining sticks");
        helper.assertValueEqual(home.getItem(1).getCount(), 3, "filter protected bricks");

        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
        helper.assertTrue(neighbor.items() == null && neighbor.fluids() == null, "Removed endpoint was still visible");
        level.setBlockAndUpdate(target, LookupFixtures.block.defaultBlockState());
        var replacement = (LookupFixtures.FixtureEntity) level.getBlockEntity(target);
        helper.assertTrue(replacement != original && neighbor.items() == replacement.items &&
                neighbor.fluids() == replacement.fluids, "Cached lookup retained replaced block entity");
        helper.assertValueEqual(AdjacentTransfer.pullItems(neighbor, source, stick::equals, 64),
                0L, "did not extract from the removed inventory");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void entityAndItemLookup(GameTestHelper helper) {
        var armor = helper.spawn(EntityType.ARMOR_STAND, 1, 1, 1);
        armor.addTag("kcfluid");
        helper.assertTrue(TransferLookups.entityFluids(armor, Direction.UP) != null &&
                TransferLookups.entityFluids(armor, Direction.DOWN) == null &&
                TransferLookups.entityItems(armor, null) == null, "Entity lookup ignored context or provider absence");
        armor.discard();
        helper.assertTrue(TransferLookups.entityFluids(armor, Direction.UP) == null, "Removed entity still exposed its API");

        var cart = helper.spawn(EntityType.CHEST_MINECART, 1, 1, 1);
        var cartItems = TransferLookups.entityItems(cart, null);
        helper.assertTrue(cartItems != null, "Container entity did not expose item storage");
        var stick = ItemVariant.of(Items.STICK);
        try (var tx = Transaction.openOuter()) {
            helper.assertValueEqual(cartItems.insert(stick, 2, tx), 2L, "cart insert");
            tx.commit();
        }
        helper.assertValueEqual(cart.getItem(0).getCount(), 2, "cart inventory after commit");

        var inventory = new SimpleContainer(new ItemStack(Items.BUCKET), new ItemStack(Items.SHULKER_BOX));
        var slots = InventoryStorage.of(inventory, null);
        var bucket = ContainerItemContext.ofSingleSlot(slots.getSlot(0));
        var shulker = ContainerItemContext.ofSingleSlot(slots.getSlot(1));
        helper.assertTrue(TransferLookups.itemItems(bucket) == null && TransferLookups.itemFluids(shulker) == null,
                "Unregistered item storage should be absent");
        try (var tx = Transaction.openOuter()) {
            var fluids = TransferLookups.itemFluids(bucket);
            var items = TransferLookups.itemItems(shulker);
            helper.assertTrue(fluids != null && items != null, "Fabric item providers not visible");
            helper.assertValueEqual(fluids.insert(FluidVariant.of(Fluids.WATER), FluidConstants.BUCKET, tx),
                    FluidConstants.BUCKET, "filled bucket");
            helper.assertValueEqual(items.insert(stick, 4, tx), 4L, "inserted into shulker");
            tx.commit();
        }
        helper.assertTrue(inventory.getItem(0).is(Items.WATER_BUCKET) &&
                TransferLookups.itemItems(shulker).nonEmptyViews().iterator().next().getAmount() == 4,
                "Item context did not retain remainder/components");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 500)
    public void chunkLookupRefresh(GameTestHelper helper) {
        var level = helper.getLevel();
        // Far outside the GameTest chunk's region tickets. Hold only a temporary force-load ticket.
        var target = new BlockPos(8192, 80, 8192);
        int x = target.getX() >> 4, z = target.getZ() >> 4;
        var chunks = level.getChunkSource();
        var neighbor = new TransferLookups.Neighbor(level, target.west(), Direction.EAST);
        helper.assertTrue(chunks.getChunkNow(x, z) == null && neighbor.items() == null && neighbor.fluids() == null,
                "Lookup loaded an unserviced chunk");
        level.setChunkForced(x, z, true);
        LookupFixtures.FixtureEntity first;
        try {
            level.getChunk(x, z);
            level.setBlockAndUpdate(target, LookupFixtures.block.defaultBlockState());
            first = (LookupFixtures.FixtureEntity) level.getBlockEntity(target);
            helper.assertTrue(first != null && neighbor.items() == first.items && neighbor.fluids() == first.fluids,
                    "Initially loaded chunk did not expose fixture");
        } finally {
            level.setChunkForced(x, z, false);
        }
        helper.startSequence()
                // getChunkNow can go null while the old chunk is still pending unload and can be revived.
                .thenWaitUntil(() -> helper.assertTrue(chunks.getChunkNow(x, z) == null && first.isRemoved(),
                        "Waiting for chunk and block entity unload"))
                .thenExecute(() -> {
                    helper.assertTrue(neighbor.items() == null && neighbor.fluids() == null,
                            "Cache reported storage after chunk unload");
                    level.setChunkForced(x, z, true);
                    try {
                        level.getChunk(x, z);
                        var replacement = (LookupFixtures.FixtureEntity) level.getBlockEntity(target);
                        helper.assertTrue(replacement != null && replacement != first,
                                "Fixture block entity was not re-created on reload");
                        helper.assertTrue(neighbor.items() == replacement.items && neighbor.fluids() == replacement.fluids,
                                "Cache did not resolve reloaded block entity");
                    } finally {
                        level.setChunkForced(x, z, false);
                    }
                }).thenSucceed();
    }
}
