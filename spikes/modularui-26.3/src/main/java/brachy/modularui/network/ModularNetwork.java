package brachy.modularui.network;

import brachy.modularui.api.IMuiScreen;
import brachy.modularui.network.packets.SyncHandlerPacket;
import brachy.modularui.utils.NetworkUtils;
import brachy.modularui.value.sync.ModularSyncManager;
import brachy.modularui.value.sync.SyncHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.ApiStatus;

import java.util.IdentityHashMap;
import java.util.Map;

@ApiStatus.Internal
public abstract class ModularNetwork {

    // You have to make sure you are choosing the logical side you are currently on otherwise you can mess things up
    // badly,
    // since there is no validation.
    public static final Client CLIENT = FMLEnvironment.getDist().isClient() ? new Client() : null;
    public static final ServerManager SERVER = new ServerManager();

    public static ModularNetworkSide get(boolean client) {
        return client ? CLIENT : SERVER;
    }

    public static ModularNetworkSide get(Dist side) {
        return side.isClient() ? CLIENT : SERVER;
    }

    public static ModularNetworkSide get(Player player) {
        return get(NetworkUtils.isClient(player));
    }

    public static final class Client extends ModularNetworkSide {

        @Override
        public boolean isClient() {
            return true;
        }

        public void activate(long nid, ModularSyncManager msm) {
            activateInternal(nid, msm);
        }

        @Override
        void sendPacket(CustomPacketPayload packet, Player player) {
            ClientPacketDistributor.sendToServer(packet);
        }

        @Override
        void closeContainer(Player player) {
            // mimics LocalPlayer.clientSideCloseContainer() but without closing the screen
            player.containerMenu = player.inventoryMenu;
        }

        public void closeContainer(long networkId, boolean dispose, Player player) {
            closeContainer(networkId, dispose, player, true);
        }

        public void closeAll() {
            closeAll(Minecraft.getInstance().player);
        }

        public void reopenSyncerOf(Screen guiScreen) {
            if (guiScreen instanceof IMuiScreen ms && !ms.screen().isClientOnly()) {
                ModularSyncManager msm = ms.screen().getSyncManager();
                reopen(Minecraft.getInstance().player, msm, true);
            }
        }
    }

    public static final class ServerManager extends Server {

        private final Map<ServerPlayer, Server> playerHandlers = new IdentityHashMap<>();

        private Server existing(Player player) {
            return playerHandlers.get(player);
        }

        public long activate(ServerPlayer player, ModularSyncManager msm) {
            if (msm.getPlayer() != player) throw new IllegalArgumentException("Wrong menu owner");
            return playerHandlers.computeIfAbsent(player, ignored -> new Server()).activate(msm);
        }

        @Override
        public long sessionId(ModularSyncManager manager) {
            Server server = existing(manager.getPlayer());
            return server == null ? MenuSessions.NONE : server.sessionId(manager);
        }

        @Override
        public void onPlayerLeave(Player player) {
            Server server = playerHandlers.remove(player);
            if (server != null) server.onPlayerLeave(player);
        }

        @Override
        public void closeAll(Player player) {
            closeAll(player, true);
        }

        @Override
        public void closeAll(Player player, boolean sync) {
            Server server = existing(player);
            if (server != null) server.closeAll(player, sync);
        }

        @Override
        public void receiveCloseAll(Player player, long id) {
            Server server = existing(player);
            if (server != null) server.receiveCloseAll(player, id);
        }

        @Override
        public void receivePacket(Player player, SyncHandlerPacket packet) {
            Server server = existing(player);
            if (server != null) server.receivePacket(player, packet);
        }

        @Override
        public void sendSyncHandlerPacket(String panel, SyncHandler<?> syncHandler, RegistryFriendlyByteBuf packet,
                                          Player player) {
            Server server = existing(player);
            if (server != null) server.sendSyncHandlerPacket(panel, syncHandler, packet, player);
        }

        @Override
        public void sendActionPacket(ModularSyncManager msm, String panel, String key, RegistryFriendlyByteBuf packet,
                                     Player player) {
            Server server = existing(player);
            if (server != null) server.sendActionPacket(msm, panel, key, packet, player);
        }

        @Override
        public void closeContainer(long networkId, boolean dispose, Player player, boolean sync) {
            Server server = existing(player);
            if (server != null) server.closeContainer(networkId, dispose, player, sync);
        }

        @Override
        public void reopen(Player player, long networkId, boolean sync) {
            Server server = existing(player);
            if (server != null) server.reopen(player, networkId, sync);
        }

        @Override
        public void reopen(Player player, ModularSyncManager msm, boolean sync) {
            Server server = existing(player);
            if (server != null) server.reopen(player, msm, sync);
        }
    }

    @ApiStatus.NonExtendable
    public static class Server extends ModularNetworkSide {

        protected long activate(ModularSyncManager msm) {
            long id = MenuSessions.nextId();
            activateInternal(id, msm);
            return id;
        }

        @Override
        public boolean isClient() {
            return false;
        }

        @Override
        protected void sendPacket(CustomPacketPayload packet, Player player) {
            PacketDistributor.sendToPlayer((ServerPlayer) player, packet);
        }

        @Override
        void closeContainer(Player player) {
            player.closeContainer();
        }

        @Override
        void closeForReopen(Player player) {
            ((ServerPlayer) player).doCloseContainer();
        }

        public void closeContainer(long networkId, boolean dispose, ServerPlayer player) {
            closeContainer(networkId, dispose, player, true);
        }
    }
}
