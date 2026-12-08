package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.block.SteamCompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;
import com.gregtechceu.gtceu.config.ConfigHolder;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.value.sync.DoubleSyncValue;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.widgets.slot.ModularSlot;

import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.assertOpen;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.click;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.place;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.playerSlot;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.profile;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.stack;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.use;

import com.gregtechceu.gtceu.fabric.gametest.F15MenuGameTest.DetachedPeer;

public final class F15CompressorMenuGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void realCompressorMenuChecksOwnership(GameTestHelper test) {
        var pos = place(test, new BlockPos(1, 2, 1), BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gtceu", "lp_steam_compressor")));
        var machine = (SteamCompressorBlockEntity) test.getLevel().getBlockEntity(pos);
        var config = ConfigHolder.INSTANCE.machines;
        boolean oldEnabled = config.onlyOwnerGUI;
        int oldBypass = config.ownerOPBypass;
        try (var client = new DetachedPeer(test, profile(), pos, true)) {
            config.onlyOwnerGUI = true;
            config.ownerOPBypass = 4;
            machine.setOwnerUUID(java.util.UUID.randomUUID());
            use(test, pos, client.player);
            test.assertTrue(client.player.containerMenu == client.player.inventoryMenu,
                    "Non-owner opened the restricted live menu");
            machine.setOwnerUUID(client.player.getUUID());
            use(test, pos, client.player);
            assertOpen(test, client, pos);
            test.succeed();
        } finally {
            config.onlyOwnerGUI = oldEnabled;
            config.ownerOPBypass = oldBypass;
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void realCompressorOpens(GameTestHelper test) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gtceu", "lp_steam_compressor"));
        test.assertTrue(block instanceof SteamCompressorBlock, "Expected the registered Bronze Steam Compressor");
        var pos = place(test, new BlockPos(1, 2, 1), block);
        try (var client = new DetachedPeer(test, profile(), pos, false)) {
            use(test, pos, client.player);
            test.assertTrue(client.player.containerMenu == client.player.inventoryMenu,
                    "Compressor opened for a peer without ModularUI channels");
        }
        try (var client = new DetachedPeer(test, profile(), pos, true, false)) {
            use(test, pos, client.player);
            test.assertTrue(client.player.containerMenu == client.player.inventoryMenu,
                    "Compressor opened for a peer that only advertised ModularUI channels");
        }

        var client = new DetachedPeer(test, profile(), pos, true);
        try {
            var player = client.player;
            use(test, pos, player);
            var menu = assertOpen(test, client, pos);
            var compressor = (SteamCompressorBlockEntity) test.getLevel().getBlockEntity(pos);
            test.assertTrue(menu.slots.size() == 38, "Expected compressor import/export plus the player inventory");

            int imports = groupedSlot(menu, "import");
            int exports = groupedSlot(menu, "export");
            int hotbar = playerSlot(menu, player, 0);
            player.getInventory().setItem(0, new ItemStack(Items.SAND, 4));
            click(player, menu, hotbar, ClickType.PICKUP);
            click(player, menu, exports, ClickType.PICKUP);
            test.assertTrue(compressor.heldItems().get(1).isEmpty(), "Compressor export accepted an item");
            stack(test, menu.getCarried(), Items.SAND, 4, "Compressor export changed the cursor");
            // Vanilla left drag crosses both machine slot types and a player slot.
            drag(menu, player, -999, 0);
            drag(menu, player, exports, 1);
            drag(menu, player, imports, 1);
            drag(menu, player, hotbar, 1);
            drag(menu, player, -999, 2);
            test.assertTrue(compressor.heldItems().get(1).isEmpty(), "Drag inserted into compressor export");
            stack(test, compressor.heldItems().get(0), Items.SAND, 2, "Drag did not split into compressor input");
            stack(test, player.getInventory().getItem(0), Items.SAND, 2, "Drag did not split into player hotbar");
            test.assertTrue(menu.getCarried().isEmpty(), "Left drag left items on the cursor");
            click(player, menu, hotbar, ClickType.PICKUP);
            click(player, menu, imports, ClickType.PICKUP);
            stack(test, compressor.heldItems().get(0), Items.SAND, 4, "Menu did not write authoritative compressor input");
            // Same-item swap fills the hotbar first via in-place mutations and setChanged().
            player.getInventory().setItem(0, new ItemStack(Items.SAND, 62));
            click(player, menu, imports, ClickType.SWAP);
            stack(test, compressor.heldItems().get(0), Items.SAND, 2, "Hotbar swap did not write compressor input");
            stack(test, player.getInventory().getItem(0), Items.SAND, 64, "Hotbar swap did not merge prior input");
            click(player, menu, imports, ClickType.QUICK_MOVE);
            test.assertTrue(compressor.heldItems().get(0).isEmpty() && player.getInventory().countItem(Items.SAND) == 66,
                    "Compressor quick move did not conserve authoritative input");

            var fluid = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("gtceu", "steam"));
            try (var tx = Transaction.openOuter()) {
                test.assertTrue(compressor.steamStorage().insert(FluidVariant.of(fluid), FluidConstants.BUCKET, tx) ==
                        FluidConstants.BUCKET, "Compressor rejected steam");
                tx.commit();
            }
            menu.broadcastChanges();
            var steam = menu.getSyncManager().findSyncHandlerNullable("steamTank", 0);
            test.assertTrue(steam instanceof IntSyncValue value && value.getIntValue() == 1_000 && !value.isAllowC2S(),
                    "Open menu did not publish the authoritative, read-only steam amount");
            var progressHandler = menu.getSyncManager().findSyncHandlerNullable("progress", 0);
            test.assertTrue(progressHandler instanceof DoubleSyncValue value && value.getDoubleValue() == 0 &&
                    !value.isAllowC2S(), "Open menu did not publish read-only idle machine progress");

            click(player, menu, hotbar, ClickType.QUICK_MOVE);
            test.runAfterDelay(10, () -> {
                try (client) {
                    test.assertTrue(compressor.getProgress() > 0,
                            "Compressor did not begin processing the sand supplied through its menu");
                    menu.broadcastChanges();
                    var progress = (DoubleSyncValue) progressHandler;
                    test.assertTrue(progress.getDoubleValue() > 0 && progress.getDoubleValue() < 1,
                            "Open menu did not publish working machine progress");
                    test.assertTrue(((IntSyncValue) steam).getIntValue() < 1_000,
                            "Open menu did not publish steam consumption");
                }
                test.succeed();
            });
        } catch (RuntimeException | AssertionError ex) {
            client.close();
            throw ex;
        }
    }

    private static void drag(ModularContainerMenu menu, ServerPlayer player, int slot, int phase) {
        click(player, menu, slot, AbstractContainerMenu.getQuickcraftMask(phase, 0), ClickType.QUICK_CRAFT);
    }

    private static int groupedSlot(ModularContainerMenu menu, String group) {
        for (var slot : menu.slots) {
            if (slot instanceof ModularSlot modular && modular.getSlotGroup() != null &&
                    group.equals(modular.getSlotGroup().getName())) return slot.index;
        }
        throw new AssertionError("Missing slot group " + group);
    }
}
