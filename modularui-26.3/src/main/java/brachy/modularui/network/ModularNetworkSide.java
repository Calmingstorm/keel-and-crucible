package brachy.modularui.network;

import brachy.modularui.ModularUI;
import brachy.modularui.network.packets.CloseAllGuisPacket;
import brachy.modularui.network.packets.CloseGuiPacket;
import brachy.modularui.network.packets.ReopenGuiPacket;
import brachy.modularui.network.packets.SyncHandlerPacket;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.value.sync.ModularSyncManager;
import brachy.modularui.value.sync.SyncHandler;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;

import org.jetbrains.annotations.ApiStatus;

public abstract class ModularNetworkSide {

    private final MenuSessions<ModularSyncManager> sessions = new MenuSessions<>();

    public abstract boolean isClient();

    abstract void sendPacket(CustomPacketPayload packet, Player player);

    void activateInternal(long networkId, ModularSyncManager manager) {
        sessions.bind(networkId, manager);
    }

    /** Returns the actual wire session ID for a registered manager, or zero when not registered. */
    @ApiStatus.Internal
    public long sessionId(ModularSyncManager manager) {
        return sessions.idOf(manager);
    }

    public void onPlayerLeave(Player player) {
        for (var manager : sessions.clear()) {
            if (manager.isOpen()) manager.onClose();
            if (manager.isClosed()) manager.dispose();
        }
    }

    public void closeAll(Player player) {
        closeAll(player, true);
    }

    @ApiStatus.Internal
    public void closeAll(Player player, boolean sync) {
        long id = sessions.latest();
        if (player == null || !sessions.permitsCloseAll(id)) return;
        boolean closeCurrent = player.containerMenu instanceof ModularContainerMenu mc && !mc.isClientOnly() &&
                sessionId(mc.getSyncManager()) != MenuSessions.NONE;
        // Clear mappings before dispatching any close callbacks.
        var previous = sessions.clear();
        if (closeCurrent) closeContainer(player);
        for (var msm : previous) {
            if (msm.isOpen()) msm.onClose();
            if (msm.isClosed()) msm.dispose();
        }
        if (sync) sendPacket(new CloseAllGuisPacket(id), player);
    }

    @ApiStatus.Internal
    public void receiveCloseAll(Player player, long id) {
        if (sessions.permitsCloseAll(id)) closeAll(player, false);
    }

    @ApiStatus.Internal
    public void receivePacket(Player player, SyncHandlerPacket packet) {
        ModularSyncManager msm = sessions.resolveUpdate(packet.networkId(), manager ->
                manager.getPlayer() == player && manager.isOpen() && manager.getMenu() == player.containerMenu &&
                        (isClient() || (player instanceof ServerPlayer && manager.getMenu().stillValid(player))));
        if (msm == null) return;
        try {
            int id = packet.action() ? 0 : packet.packet().readVarInt();
            msm.receiveWidgetUpdate(packet.panel(), packet.key(), packet.action(), id, packet.packet());
        } catch (IndexOutOfBoundsException e) {
            ModularUI.LOGGER.error("Failed to read packet for sync handler {} in panel {}", packet.key(),
                    packet.panel());
            ModularUI.LOGGER.catching(e);
        }
    }

    @ApiStatus.Internal
    public void sendSyncHandlerPacket(String panel, SyncHandler<?> syncHandler, RegistryFriendlyByteBuf packet,
                                      Player player) {
        ModularSyncManager msm = syncHandler.getSyncManager().getModularSyncManager();
        long id = sessionId(msm);
        if (id == MenuSessions.NONE) return;
        sendPacket(new SyncHandlerPacket(id, panel, syncHandler.getKey(), false, packet), player);
    }

    @ApiStatus.Internal
    public void sendActionPacket(ModularSyncManager msm, String panel, String key, RegistryFriendlyByteBuf packet,
                                 Player player) {
        long id = sessionId(msm);
        if (id == MenuSessions.NONE) return;
        sendPacket(new SyncHandlerPacket(id, panel, key, true, packet), player);
    }

    @ApiStatus.Internal
    public void closeContainer(long networkId, boolean dispose, Player player, boolean sync) {
        ModularSyncManager msm = sessions.find(networkId);
        if (msm == null || msm.getPlayer() != player) return;
        if (dispose) sessions.remove(networkId);
        if (player.containerMenu == msm.getMenu()) closeContainer(player);
        if (msm.isOpen()) msm.onClose();
        if (dispose && msm.isClosed()) msm.dispose();
        if (sync) sendPacket(new CloseGuiPacket(networkId, dispose), player);
    }

    abstract void closeContainer(Player player);

    void closeForReopen(Player player) {
        closeContainer(player);
    }

    @ApiStatus.Internal
    public void reopen(Player player, ModularSyncManager msm, boolean sync) {
        if (msm == null || msm.getPlayer() != player || msm.isDisposed()) return;
        long id = sessionId(msm);
        if (id == MenuSessions.NONE || (!isClient() && !msm.getMenu().stillValid(player))) return;
        if (player.containerMenu != msm.getMenu()) {
            if (player.containerMenu != player.inventoryMenu &&
                    (!(player.containerMenu instanceof ModularContainerMenu mc) || mc.isClientOnly() ||
                            sessionId(mc.getSyncManager()) == MenuSessions.NONE)) return;
            if (player.containerMenu != player.inventoryMenu) closeForReopen(player);
            player.containerMenu = msm.getMenu();
            msm.onOpen();
            NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, msm.getMenu()));
        }
        if (sync) sendPacket(new ReopenGuiPacket(id), player);
    }

    @ApiStatus.Internal
    public void reopen(Player player, long networkId, boolean sync) {
        reopen(player, sessions.find(networkId), sync);
    }
}
