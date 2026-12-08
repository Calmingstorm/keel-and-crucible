package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.menu.FabricBlockMenuFactory;
import com.gregtechceu.gtceu.fabric.network.GTFabricNetwork;
import com.gregtechceu.gtceu.fabric.network.GTPayloads;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.network.packets.SyncHandlerPacket;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.value.sync.ItemSlotSyncHandler;
import brachy.modularui.widgets.slot.ModularSlot;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.gregtechceu.gtceu.fabric.gametest.F15MenuFixtures.ACTION;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuFixtures.FixtureEntity.INPUT;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuFixtures.FixtureEntity.OUTPUT;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuFixtures.MACHINE_PANEL;
import static com.gregtechceu.gtceu.fabric.gametest.F15MenuFixtures.MULTIBLOCK_PANEL;

public final class F15MenuGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void filteredClicksAndQuickMove(GameTestHelper test) {
        var pos = place(test, new BlockPos(1, 2, 1), F15MenuFixtures.machine);
        var machine = fixture(test, pos);
        try (var client = new DetachedPeer(test, profile(), pos, true)) {
            var player = client.player;
            use(test, pos, player);
            var menu = assertOpen(test, client, pos);
            int input = machineSlot(menu, machine, INPUT);
            int output = machineSlot(menu, machine, OUTPUT);
            int hotbar = playerSlot(menu, player, 0);

            player.getInventory().setItem(0, new ItemStack(Items.DIRT, 3));
            player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId + 1,
                    menu.getStateId(), hotbar, 0, ClickType.PICKUP, ItemStack.EMPTY, Int2ObjectMaps.emptyMap()));
            stack(test, player.getInventory().getItem(0), Items.DIRT, 3, "Click for a different window took items");
            test.assertTrue(menu.getCarried().isEmpty(), "Click for a different window changed the cursor");
            click(player, menu, hotbar, ClickType.PICKUP);
            click(player, menu, input, ClickType.PICKUP);
            stack(test, menu.getCarried(), Items.DIRT, 3, "Rejected input changed the cursor");
            test.assertTrue(machine.items.getStackInSlot(INPUT).isEmpty(), "Input accepted dirt");
            click(player, menu, hotbar, ClickType.PICKUP);
            stack(test, player.getInventory().getItem(0), Items.DIRT, 3, "Dirt could not be returned to the hotbar");

            player.getInventory().setItem(0, new ItemStack(Items.RAW_IRON, 2));
            click(player, menu, hotbar, ClickType.PICKUP);
            click(player, menu, output, ClickType.PICKUP);
            test.assertTrue(machine.items.getStackInSlot(OUTPUT).isEmpty(), "Output accepted insertion");
            stack(test, menu.getCarried(), Items.RAW_IRON, 2, "Rejected output insertion changed the cursor");
            click(player, menu, input, ClickType.PICKUP);
            stack(test, machine.items.getStackInSlot(INPUT), Items.RAW_IRON, 2, "Valid pickup did not deposit");
            test.assertTrue(menu.getCarried().isEmpty(), "Valid pickup left items on the cursor");

            player.getInventory().setItem(0, new ItemStack(Items.DIRT, 4));
            click(player, menu, hotbar, ClickType.QUICK_MOVE);
            stack(test, player.getInventory().getItem(0), Items.DIRT, 4, "Quick move ignored input filter");
            test.assertTrue(machine.items.getStackInSlot(OUTPUT).isEmpty(), "Quick move inserted into output");

            player.getInventory().setItem(0, new ItemStack(Items.RAW_IRON, 5));
            click(player, menu, hotbar, ClickType.QUICK_MOVE);
            stack(test, machine.items.getStackInSlot(INPUT), Items.RAW_IRON, 7, "Quick move did not merge input");
            test.assertTrue(player.getInventory().getItem(0).isEmpty(), "Quick move duplicated input");

            machine.items.setStackInSlot(OUTPUT, new ItemStack(Items.IRON_INGOT, 3));
            click(player, menu, output, ClickType.QUICK_MOVE);
            test.assertTrue(machine.items.getStackInSlot(OUTPUT).isEmpty(), "Quick move did not clear output");
            test.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 3,
                    "Quick move did not conserve output in player inventory");

            var slot = (ModularSlot) menu.getSlot(input);
            var data = body(player);
            try {
                data.writeVarInt(ItemSlotSyncHandler.SYNC_ENABLED).writeBoolean(false);
                test.assertTrue(!ModularNetwork.SERVER.receiveSync(player, new SyncHandlerPacket(menu.getNetworkId(),
                        menu.getSessionId(), MACHINE_PANEL, slot.getSyncHandler().getKey(), false, data)) && slot.isActive(),
                        "Client controlled a regular slot's enabled flag");
            } finally {
                data.release();
            }
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void multiblockRequiresFormationAndLiveHost(GameTestHelper test) {
        var pos = place(test, new BlockPos(1, 2, 1), F15MenuFixtures.controller);
        var controller = fixture(test, pos);
        try (var client = new DetachedPeer(test, profile(), pos, true)) {
            use(test, pos, client.player);
            test.assertTrue(client.player.containerMenu == client.player.inventoryMenu, "Unformed multiblock opened");
            test.getLevel().setBlockAndUpdate(pos.west(), F15MenuFixtures.casing.defaultBlockState());
            test.getLevel().setBlockAndUpdate(pos.east(), F15MenuFixtures.casing.defaultBlockState());
            use(test, pos, client.player);
            var menu = assertOpen(test, client, pos);
            test.assertTrue(action(client.player, menu, MULTIBLOCK_PANEL) && controller.updates == 1,
                    "Formed controller did not receive its action");

            test.getLevel().setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
            test.assertTrue(!menu.stillValid(client.player) && !action(client.player, menu, MULTIBLOCK_PANEL) &&
                    controller.updates == 1, "Broken structure still accepted actions");
            client.player.getInventory().setItem(0, new ItemStack(Items.RAW_IRON));
            click(client.player, menu, playerSlot(menu, client.player, 0), ClickType.QUICK_MOVE);
            test.assertTrue(controller.items.getStackInSlot(INPUT).isEmpty() &&
                    client.player.getInventory().getItem(0).is(Items.RAW_IRON),
                    "Broken structure still accepted vanilla slot clicks");
            test.getLevel().setBlockAndUpdate(pos.east(), F15MenuFixtures.casing.defaultBlockState());

            test.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            test.getLevel().setBlockAndUpdate(pos, F15MenuFixtures.controller.defaultBlockState());
            var replacement = fixture(test, pos);
            test.assertTrue(controller != replacement && replacement.formed(), "Fixture replacement was not formed");
            test.assertTrue(!menu.stillValid(client.player) && !action(client.player, menu, MULTIBLOCK_PANEL) &&
                    controller.updates == 1 && replacement.updates == 0,
                    "Replacement at the same position revived the old menu");
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void staleRoutesAfterCloseAndReconnect(GameTestHelper test) {
        var pos = place(test, new BlockPos(1, 2, 1), F15MenuFixtures.machine);
        var machine = fixture(test, pos);
        var profile = profile();
        int previousWindow;
        MenuRoute priorRoute;
        try (var first = new DetachedPeer(test, profile, pos, true);
                var other = new DetachedPeer(test, profile(), pos, true)) {
            use(test, pos, first.player);
            var prior = assertOpen(test, first, pos);
            previousWindow = prior.containerId;
            priorRoute = MenuRoute.of(prior);
            use(test, pos, other.player);
            var otherMenu = assertOpen(test, other, pos);
            test.assertTrue(action(first.player, prior, MACHINE_PANEL) && machine.updates == 1,
                    "Current route was not delivered");
            test.assertTrue(!prior.stillValid(other.player) && !action(other.player, prior, MACHINE_PANEL) &&
                    action(other.player, otherMenu, MACHINE_PANEL) && machine.updates == 2,
                    "Owner isolation rejected the current route or authorized a foreign route");

            first.player.moveTo(pos.getX() + 20, pos.getY(), pos.getZ(), 0, 0);
            test.assertTrue(!prior.stillValid(first.player) && !action(first.player, prior, MACHINE_PANEL) &&
                    machine.updates == 2, "Out-of-range menu accepted a route");
            first.player.connection.handleContainerClose(new ServerboundContainerClosePacket(prior.containerId));
            test.assertTrue(first.player.containerMenu == first.player.inventoryMenu && prior.getSyncManager().isDisposed() &&
                    !action(first.player, priorRoute, MACHINE_PANEL), "Vanilla close left an active ModularUI route");
        }

        MenuRoute disconnectedRoute;
        try (var reconnected = new DetachedPeer(test, profile, pos, true)) {
            use(test, pos, reconnected.player);
            var current = assertOpen(test, reconnected, pos);
            disconnectedRoute = MenuRoute.of(current);
            test.assertTrue(current.containerId == previousWindow && !disconnectedRoute.session().equals(priorRoute.session()),
                    "Fixture must reuse the vanilla container ID but get a fresh session generation");
            test.assertTrue(!action(reconnected.player, priorRoute, MACHINE_PANEL) && machine.updates == 2,
                    "Prior connection's route mutated the reopened host");
            test.assertTrue(!action(reconnected.player, new MenuRoute(disconnectedRoute.id(), priorRoute.session()),
                    MACHINE_PANEL) && machine.updates == 2, "Current routing ID accepted the previous generation");
            test.assertTrue(!action(reconnected.player, new MenuRoute(disconnectedRoute.id() + 1,
                    disconnectedRoute.session()), MACHINE_PANEL) && machine.updates == 2,
                    "Current generation accepted a mismatched routing ID");
            test.assertTrue(action(reconnected.player, current, MACHINE_PANEL) && machine.updates == 3,
                    "Reconnected owner's current route did not reach the live host");

            ModularNetwork.SERVER.onPlayerLeave(reconnected.player);
            test.assertTrue(current.getSyncManager().isDisposed() &&
                    !action(reconnected.player, disconnectedRoute, MACHINE_PANEL),
                    "Disconnect cleanup left an active ModularUI route");
        }

        try (var reconnected = new DetachedPeer(test, profile, pos, true)) {
            use(test, pos, reconnected.player);
            var current = assertOpen(test, reconnected, pos);
            test.assertTrue(!action(reconnected.player, disconnectedRoute, MACHINE_PANEL) && machine.updates == 3 &&
                    action(reconnected.player, current, MACHINE_PANEL) && machine.updates == 4,
                    "Route from a disconnect with a menu open affected the next connection");
        }
        test.succeed();
    }

    static BlockPos place(GameTestHelper test, BlockPos relative, Block block) {
        var pos = test.absolutePos(relative);
        test.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return pos;
    }

    private static F15MenuFixtures.FixtureEntity fixture(GameTestHelper test, BlockPos pos) {
        var entity = test.getLevel().getBlockEntity(pos);
        test.assertTrue(entity instanceof F15MenuFixtures.FixtureEntity, "Missing fixture block entity");
        return (F15MenuFixtures.FixtureEntity) entity;
    }

    static void use(GameTestHelper test, BlockPos pos, ServerPlayer player) {
        var level = test.getLevel();
        level.getBlockState(pos).useWithoutItem(level, player,
                new BlockHitResult(pos.getCenter(), Direction.NORTH, pos, false));
    }

    static ModularContainerMenu assertOpen(GameTestHelper test, DetachedPeer peer, BlockPos pos) {
        test.assertTrue(peer.player.containerMenu instanceof ModularContainerMenu, "Expected real brachy menu");
        var menu = (ModularContainerMenu) peer.player.containerMenu;
        test.assertTrue(menu.stillValid(peer.player) && menu.getSyncManager().isOpen(), "Menu was never activated");
        int openIndex = -1;
        int contentsIndex = -1;
        for (int i = 0; i < peer.outbound.size(); i++) {
            if (peer.outbound.get(i) instanceof ClientboundCustomPayloadPacket custom &&
                    custom.payload() instanceof OpenGuiPacket<?> open && open.windowId() == menu.containerId) {
                test.assertTrue(open.factory() == FabricBlockMenuFactory.INSTANCE, "Open used the wrong factory");
                test.assertTrue(open.networkId() == menu.getNetworkId() && open.sessionId().equals(menu.getSessionId()),
                        "Advertised menu route did not match the live server route");
                var data = new RegistryFriendlyByteBuf(open.data().duplicate(), peer.player.registryAccess());
                test.assertTrue(data.readBlockPos().equals(pos) && !data.isReadable(),
                        "Open body did not contain exactly the expected block position");
                openIndex = i;
            }
            if (peer.outbound.get(i) instanceof ClientboundContainerSetContentPacket contents &&
                    contents.getContainerId() == menu.containerId && contentsIndex == -1) {
                test.assertTrue(contents.getItems().size() == menu.slots.size(), "Wrong initial slot count");
                contentsIndex = i;
            }
        }
        test.assertTrue(openIndex >= 0 && openIndex < contentsIndex, "Open did not precede initial vanilla slots");
        return menu;
    }

    private static int machineSlot(ModularContainerMenu menu, F15MenuFixtures.FixtureEntity entity, int index) {
        for (var slot : menu.slots) {
            if (slot instanceof ModularSlot modular && modular.getItemHandler() == entity.items &&
                    modular.getContainerSlot() == index) return slot.index;
        }
        throw new AssertionError("Missing machine slot " + index);
    }

    static int playerSlot(ModularContainerMenu menu, ServerPlayer player, int index) {
        for (var slot : menu.slots) {
            if (slot.container == player.getInventory() && slot.getContainerSlot() == index) return slot.index;
        }
        throw new AssertionError("Missing player slot " + index);
    }

    static void click(ServerPlayer player, ModularContainerMenu menu, int slot, ClickType type) {
        click(player, menu, slot, 0, type);
    }

    static void click(ServerPlayer player, ModularContainerMenu menu, int slot, int button, ClickType type) {
        // Empty client-side predictions cannot update the authoritative inventory or cursor.
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(),
                slot, button, type, ItemStack.EMPTY, Int2ObjectMaps.emptyMap()));
    }

    static void stack(GameTestHelper test, ItemStack stack, Item item, int count, String failure) {
        test.assertTrue(stack.is(item) && stack.getCount() == count, failure + ": " + stack);
    }

    private static RegistryFriendlyByteBuf body(ServerPlayer player) {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
    }

    private static boolean action(ServerPlayer player, ModularContainerMenu menu, String panel) {
        return action(player, MenuRoute.of(menu), panel);
    }

    private static boolean action(ServerPlayer player, MenuRoute route, String panel) {
        var data = body(player);
        try {
            return ModularNetwork.SERVER.receiveSync(player,
                    new SyncHandlerPacket(route.id(), route.session(), panel, ACTION, true, data));
        } finally {
            data.release();
        }
    }

    private record MenuRoute(int id, UUID session) {

        private static MenuRoute of(ModularContainerMenu menu) {
            return new MenuRoute(menu.getNetworkId(), menu.getSessionId());
        }
    }

    static GameProfile profile() {
        return new GameProfile(UUID.randomUUID(), "f15_game_test");
    }

    /** A server-side play listener with a packet sink, not a socket, login, or authenticated client. */
    static final class DetachedPeer implements AutoCloseable {

        final ServerPlayer player;
        private final List<Packet<?>> outbound = new ArrayList<>();

        DetachedPeer(GameTestHelper test, GameProfile profile, BlockPos near, boolean modularUi) {
            this(test, profile, near, modularUi, true);
        }

        DetachedPeer(GameTestHelper test, GameProfile profile, BlockPos near, boolean modularUi, boolean gt) {
            var level = test.getLevel();
            var server = level.getServer();
            var cookie = CommonListenerCookie.createInitial(profile, false);
            player = new ServerPlayer(server, level, profile, cookie.clientInformation());
            player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                    cookie) {

                @Override
                public void send(Packet<?> packet, PacketSendListener listener) {
                    outbound.add(packet);
                }

                @Override
                public boolean isAcceptingMessages() {
                    return true;
                }
            };
            player.setGameMode(GameType.SURVIVAL);
            player.moveTo(near.getX() + 0.5, near.getY(), near.getZ() - 1.5, 0, 0);
            if (modularUi) {
                // Feed the pinned Fabric network addon its normal play-channel declaration.
                player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new RegistrationPayload(
                        RegistrationPayload.REGISTER, List.of(OpenGuiPacket.TYPE.id(), SyncHandlerPacket.TYPE.id()))));
                test.assertTrue(ServerPlayNetworking.canSend(player, OpenGuiPacket.TYPE),
                        "Fixture failed to advertise the ModularUI client channel");
            }
            if (gt) {
                player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new RegistrationPayload(
                        RegistrationPayload.REGISTER, List.of(GTPayloads.WorldId.TYPE.id()))));
            }
            test.assertTrue(GTFabricNetwork.isReady(player) == gt, "Fixture failed to set the GT play capability");
        }

        @Override
        public void close() {
            ModularNetwork.SERVER.onPlayerLeave(player);
        }
    }
}
