#!/usr/bin/env python3
"""Project Fabric menu lifetime and authoritative widget routing after the F01 port."""

import argparse
from pathlib import Path


def port(java: Path) -> None:
    root = java / 'brachy/modularui'
    pending = {}

    def read(name):
        path = root / (name + '.java')
        return pending[path] if path in pending else path.read_text(encoding='utf-8')

    def write(name, source):
        pending[root / (name + '.java')] = source

    def replace(name, old, new, count=1):
        source = read(name)
        actual = source.count(old)
        if actual != count:
            raise ValueError(f'{name}: expected {count} occurrences of {old!r}, found {actual}')
        write(name, source.replace(old, new))

    def region(name, start, end, content):
        source = read(name)
        if source.count(start) != 1 or source.count(end) != 1:
            raise ValueError(f'{name}: unexpected snapshot around {start!r} / {end!r}')
        lo, hi = source.index(start), source.index(end, source.index(start))
        write(name, source[:lo] + content + source[hi:])

    # Top-level opens are server-issued. Retain brachy panels and vanilla slot sync.
    name = 'factory/GuiManager'
    replace(name, 'import io.netty.handler.codec.DecoderException;\n', '')
    replace(name, '''        if (player instanceof FakePlayer || openedContainers.contains(player)
                || !ServerPlayNetworking.canSend(player, OpenGuiPacket.TYPE)) return;''', '''        tryOpen(factory, guiData, player);
    }

    public static <T extends GuiData> boolean tryOpen(UIFactory<T> factory, T guiData, ServerPlayer player) {
        if (!player.server.isSameThread() || player instanceof FakePlayer || player.connection == null
                || openedContainers.contains(player) || guiData.getPlayer() != player
                || !player.isAlive() || player.isSpectator() || FACTORIES.get(factory.getFactoryName()) != factory
                || !factory.canInteractWith(player, guiData) || !ServerPlayNetworking.canSend(player, OpenGuiPacket.TYPE)
                || !ServerPlayNetworking.canSend(player, SyncHandlerPacket.TYPE)) return false;''')
    replace(name, 'import brachy.modularui.network.packets.OpenGuiPacket;', '''import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.network.packets.SyncHandlerPacket;''')
    replace(name, '''        if (player.containerMenu != player.inventoryMenu) {
            if (player.containerMenu instanceof ModularContainerMenu) player.doCloseContainer();
            else player.closeContainer();
        }
''', '')
    replace(name, '''        factory.writeGuiData(guiData, buffer);
        int nid = ModularNetwork.SERVER.activate(player, msm);''', '''        factory.writeGuiData(guiData, buffer);
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        int nid = ModularNetwork.SERVER.activate(player, msm);''')
    replace(name, 'new OpenGuiPacket<>(windowId, nid, factory, buffer)',
            'new OpenGuiPacket<>(windowId, nid, menu.getSessionId(), factory, buffer)')
    replace(name, '        msm.onOpen();', '        msm.onOpen();\n        return true;')
    region(name, '    /** Decode a client request', '    public static void endServerTick()', '')

    name = 'factory/ClientGuiManager'
    replace(name, 'import io.netty.buffer.Unpooled;', 'import java.util.UUID;')
    replace(name, 'import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;\n', '')
    replace(name, 'import java.util.UUID;', '''import java.util.UUID;

import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import brachy.modularui.network.packets.CloseAllGuisPacket;''')
    replace(name, '        openFromClient(packet.windowId(), packet.networkId(), packet.factory(), packet.data(), player);', '''        try {
            openFromClient(packet.windowId(), packet.networkId(), packet.sessionId(), packet.factory(), packet.data(), player);
        } catch (DecoderException | IndexOutOfBoundsException ex) {
            // The host may have left the client's tracking range before the open arrived.
            if (ClientPlayNetworking.canSend(CloseAllGuisPacket.TYPE)) {
                ClientPlayNetworking.send(new CloseAllGuisPacket(packet.sessionId()));
            }
        }
''')
    replace(name, 'int windowId, int networkId, @NotNull UIFactory<T> factory',
            'int windowId, int networkId, UUID sessionId, @NotNull UIFactory<T> factory')
    replace(name, '        T guiData = factory.readGuiData(player, data);', '''        T guiData = factory.readGuiData(player, data);
        if (data.isReadable() || guiData.getPlayer() != player) throw new DecoderException("Invalid ModularUI factory data");''')
    replace(name, '        ModularNetwork.Client.INSTANCE.activate(networkId, msm);', '''        container.bindSession(networkId, sessionId);
        ModularNetwork.Client.INSTANCE.activate(networkId, msm);''')
    region(name, '        // notify server to open the gui', '    static void openScreen', '''        throw new UnsupportedOperationException("Fabric synced GUI opens must be initiated by the server");
    }

''')

    name = 'network/NetworkHandler'
    replace(name, 'import net.minecraft.network.protocol.common.custom.CustomPacketPayload;\n', '')
    replace(name, 'public static final String NETWORK_VERSION = "1.0.0";', '''public static final String NETWORK_VERSION = "2.0.0";
    public static final int MAX_C2S_SYNC_BODY = 32 * 1024;''')
    region(name, '        register(OpenGuiPacket.TYPE', '    public static RegistryFriendlyByteBuf readBody', '''        PayloadTypeRegistry.playS2C().register(OpenGuiPacket.TYPE, OpenGuiPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SyncHandlerPacket.TYPE, SyncHandlerPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(SyncHandlerPacket.TYPE,
                StreamCodec.ofMember(SyncHandlerPacket::encode, SyncHandlerPacket::decodeC2S));
        PayloadTypeRegistry.playC2S().register(CloseAllGuisPacket.TYPE, CloseAllGuisPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CloseAllGuisPacket.TYPE, CloseAllGuisPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(CloseGuiPacket.TYPE, CloseGuiPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(ReopenGuiPacket.TYPE, ReopenGuiPacket.CODEC);

        // Fabric supplies the play connection's player on the server game thread.
        ServerPlayNetworking.registerGlobalReceiver(SyncHandlerPacket.TYPE,
                (packet, ctx) -> ModularNetwork.SERVER.receiveSync(ctx.player(), packet));
        ServerPlayNetworking.registerGlobalReceiver(CloseAllGuisPacket.TYPE,
                (packet, ctx) -> ModularNetwork.SERVER.receiveClose(ctx.player(), packet.sessionId()));
    }

''')
    replace(name, '''    public static RegistryFriendlyByteBuf readBody(RegistryFriendlyByteBuf source) {
        int length = source.readVarInt();
        if (length < 0 || length > source.readableBytes()) throw new DecoderException("Invalid ModularUI payload body length");''', '''    public static RegistryFriendlyByteBuf readBody(RegistryFriendlyByteBuf source, int maxLength) {
        int length = source.readVarInt();
        if (length < 0 || length > maxLength || length != source.readableBytes()) {
            throw new DecoderException("Invalid ModularUI payload body length");
        }''')

    name = 'network/packets/OpenGuiPacket'
    replace(name, 'ModularUI.id("open_gui")', 'ModularUI.id("open_gui_v2")')
    replace(name, 'import net.minecraft.server.level.ServerPlayer;\n', 'import java.util.UUID;\n')
    replace(name, 'int windowId, int networkId, UIFactory<T>', 'int windowId, int networkId, UUID sessionId, UIFactory<T>')
    replace(name, '        int networkId = VarInt.read(buf);', '''        int networkId = VarInt.read(buf);
        UUID sessionId = buf.readUUID();
        if (windowId < 1 || windowId > 100 || networkId < 1) throw new DecoderException("Invalid ModularUI open route");''')
    replace(name, 'NetworkHandler.readBody(buf)', 'NetworkHandler.readBody(buf, 4096)')
    replace(name, 'new OpenGuiPacket<>(windowId, networkId, factory, data)',
            'new OpenGuiPacket<>(windowId, networkId, sessionId, factory, data)')
    replace(name, '        VarInt.write(buf, this.networkId);', '        VarInt.write(buf, this.networkId);\n        buf.writeUUID(this.sessionId);')
    region(name, '    public void executeServer(', '    @Override\n    public Type<', '')

    name = 'network/packets/SyncHandlerPacket'
    replace(name, 'ModularUI.id("sync_message")', 'ModularUI.id("sync_message_v2")')
    replace(name, 'import brachy.modularui.utils.NetworkUtils;', 'import java.util.UUID;\n\nimport io.netty.handler.codec.DecoderException;')
    replace(name, 'int networkId, String panel', 'int networkId, UUID sessionId, String panel')
    region(name, '        int networkId = buf.readVarInt();', '    public void execute(', '''        return decode(buf, 1024 * 1024);
    }

    public static SyncHandlerPacket decodeC2S(RegistryFriendlyByteBuf buf) {
        return decode(buf, NetworkHandler.MAX_C2S_SYNC_BODY);
    }

    private static SyncHandlerPacket decode(RegistryFriendlyByteBuf buf, int maxBody) {
        int networkId = buf.readVarInt();
        UUID sessionId = buf.readUUID();
        String panel = buf.readUtf(128);
        String key = buf.readUtf(128);
        int action = buf.readUnsignedByte();
        if (networkId < 1 || panel.isEmpty() || key.isEmpty() || action > 1) {
            throw new DecoderException("Invalid ModularUI sync route");
        }
        return new SyncHandlerPacket(networkId, sessionId, panel, key, action != 0, NetworkHandler.readBody(buf, maxBody));
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(this.networkId);
        buf.writeUUID(this.sessionId);
        buf.writeUtf(this.panel, 128);
        buf.writeUtf(this.key, 128);
        buf.writeBoolean(this.action);
        NetworkHandler.writeBody(buf, this.packet);
    }

''')

    name = 'network/packets/CloseAllGuisPacket'
    replace(name, 'ModularUI.id("close_all_guis")', 'ModularUI.id("close_all_guis_v2")')
    replace(name, 'import brachy.modularui.ModularUI;', 'import java.util.UUID;\n\nimport brachy.modularui.ModularUI;')
    replace(name, 'record CloseAllGuisPacket()', 'record CloseAllGuisPacket(UUID sessionId)')
    replace(name, '    public static final CloseAllGuisPacket INSTANCE = new CloseAllGuisPacket();\n', '')
    region(name, '    public static final StreamCodec', '    public void execute(', '''    public static final StreamCodec<ByteBuf, CloseAllGuisPacket> CODEC =
            StreamCodec.composite(net.minecraft.core.UUIDUtil.STREAM_CODEC, CloseAllGuisPacket::sessionId, CloseAllGuisPacket::new);

''')
    replace(name, '.closeAll(player, false);', '.receiveClientboundClose(player, this.sessionId);')
    replace(name, '        ModularNetwork.get(clientbound)', '        if (!clientbound) return;\n        ModularNetwork.get(true)')

    # A route must name the currently installed menu, not just a menu in history.
    name = 'network/ModularNetworkSide'
    replace(name, 'import java.util.ArrayList;', '''import java.util.ArrayList;
import java.util.UUID;

import io.netty.handler.codec.DecoderException;''')
    replace(name, "    // TODO: contextual syncer stack: in game containers shouldn't be closed in closeAll",
            '    private UUID latestSession;')
    replace(name, '        inverseActiveScreens.put(manager, networkId);', '''        inverseActiveScreens.put(manager, networkId);
        latestSession = manager.getMenu().getSessionId();''')
    replace(name, '        this.inverseActiveScreens.clear();', '        this.inverseActiveScreens.clear();\n        this.latestSession = null;', 2)
    replace(name, '        if (activeScreens.isEmpty()) return;', '''        if (player == null || activeScreens.isEmpty()) return;
        UUID session = latestSession;''')
    replace(name, 'new CloseAllGuisPacket()', 'new CloseAllGuisPacket(session)')
    region(name, '    @ApiStatus.Internal\n    public void receivePacket', '    @ApiStatus.Internal\n    public void sendSyncHandlerPacket', '''    @ApiStatus.Internal
    public void receiveClientboundClose(Player player, UUID session) {
        if (isClient() && session.equals(latestSession)) closeAll(player, false);
    }

    boolean receiveCurrent(Player player, SyncHandlerPacket packet) {
        ModularSyncManager msm = activeScreens.get(packet.networkId());
        if (msm == null || !msm.isOpen() || msm.getPlayer() != player || player.containerMenu != msm.getMenu()
                || !msm.getMenu().getSessionId().equals(packet.sessionId())
                || (!isClient() && !msm.getMenu().stillValid(player))) return false;
        if (packet.panel() == null || packet.key() == null || packet.panel().isEmpty() || packet.key().isEmpty()
                || packet.panel().length() > 128 || packet.key().length() > 128 || !msm.isOpen(packet.panel())) return false;
        try {
            int id = packet.action() ? 0 : packet.packet().readVarInt();
            return msm.getPanelSyncManager(packet.panel()).receiveAuthorizedUpdate(packet.key(), packet.action(), id, packet.packet());
        } catch (DecoderException | IndexOutOfBoundsException | IllegalArgumentException ex) {
            ModularUI.LOGGER.debug("Discarding malformed ModularUI widget message for panel {}", packet.panel());
            return false;
        }
    }

    @ApiStatus.Internal
    public void receivePacket(Player player, SyncHandlerPacket packet) {
        if (isClient()) receiveCurrent(player, packet);
    }

''')
    replace(name, 'new SyncHandlerPacket(id, panel,', 'new SyncHandlerPacket(id, msm.getMenu().getSessionId(), panel,', 2)
    replace(name, '        if (!inverseActiveScreens.containsKey(msm)) return;', '''        if (msm.getPlayer() != player || player.containerMenu != msm.getMenu() || !inverseActiveScreens.containsKey(msm)) return;''', 2)
    replace(name, '        if (manager == null) return;\n        if (player.containerMenu',
            '        if (manager == null || manager.getPlayer() != player) return;\n        if (player.containerMenu')

    name = 'network/ModularNetwork'
    replace(name, 'import brachy.modularui.network.packets.SyncHandlerPacket;', '''import brachy.modularui.network.packets.SyncHandlerPacket;
import brachy.modularui.screen.ModularContainerMenu;''')
    region(name, '        private final Map<UUID, Server> playerHandlers', '    @ApiStatus.NonExtendable\n    public static class Server', '''        private record PlayerState(ServerPlayer player, Server network) {}

        private final Map<UUID, PlayerState> playerHandlers = new Object2ObjectOpenHashMap<>();

        private Server state(Player player) {
            PlayerState state = playerHandlers.get(player.getUUID());
            return state != null && state.player() == player ? state.network() : null;
        }

        public int activate(ServerPlayer player, ModularSyncManager msm) {
            Server network = state(player);
            if (network == null) {
                network = new Server();
                PlayerState old = playerHandlers.put(player.getUUID(), new PlayerState(player, network));
                if (old != null) old.network().onPlayerLeave(old.player());
            }
            return network.activate(msm);
        }

        @Override
        public void onPlayerLeave(Player player) {
            Server network = state(player);
            if (network != null) {
                playerHandlers.remove(player.getUUID());
                network.onPlayerLeave(player);
            }
        }

        public void menuRemoved(ServerPlayer player, ModularContainerMenu menu) {
            Server network = state(player);
            if (network != null) network.deactivate(menu.getNetworkId(), true);
        }

        public boolean receiveSync(ServerPlayer player, SyncHandlerPacket packet) {
            if (!player.server.isSameThread() || packet.packet().readableBytes() > NetworkHandler.MAX_C2S_SYNC_BODY) return false;
            Server network = state(player);
            return network != null && network.receiveCurrent(player, packet);
        }

        public void receiveClose(ServerPlayer player, UUID session) {
            if (player.server.isSameThread() && state(player) != null
                    && player.containerMenu instanceof ModularContainerMenu menu && menu.getPlayer() == player
                    && session.equals(menu.getSessionId())) player.closeContainer();
        }

        @Override
        public void closeAll(Player player, boolean sync) {
            Server network = state(player);
            if (network != null) network.closeAll(player, sync);
        }

        @Override
        public void sendSyncHandlerPacket(String panel, SyncHandler<?> syncHandler, RegistryFriendlyByteBuf packet, Player player) {
            Server network = state(player);
            if (network != null) network.sendSyncHandlerPacket(panel, syncHandler, packet, player);
        }

        @Override
        public void sendActionPacket(ModularSyncManager msm, String panel, String key, RegistryFriendlyByteBuf packet, Player player) {
            Server network = state(player);
            if (network != null) network.sendActionPacket(msm, panel, key, packet, player);
        }
    }

''')
    replace(name, 'private int nextId = -1;', 'private int nextId;')
    replace(name, '            if (++nextId > 100_000) nextId = 0;', '''            nextId = Math.incrementExact(nextId);
            msm.getMenu().bindSession(nextId, UUID.randomUUID());''')

    name = 'value/sync/PanelSyncManager'
    replace(name, '    private boolean invokeSyncedAction(', '''    /** Dispatch only to handlers explicitly registered for the receiving logical side. */
    @ApiStatus.Internal
    public boolean receiveAuthorizedUpdate(String key, boolean action, int id, RegistryFriendlyByteBuf buf) {
        if (action) {
            SyncedAction handler = this.syncedActions.get(key);
            if (handler == null || !handler.isExecute(this.client)) return false;
            invokeSyncedAction(key, buf);
            return true;
        }
        SyncHandler<?> handler = this.syncHandlers.get(key);
        if (handler == null || (!this.client && !handler.isAllowC2S())) return false;
        if (!this.client && handler instanceof ItemSlotSyncHandler) {
            if (!(handler instanceof PhantomItemSlotSyncHandler) || (id != PhantomItemSlotSyncHandler.SYNC_CLICK
                    && id != PhantomItemSlotSyncHandler.SYNC_SCROLL && id != PhantomItemSlotSyncHandler.SYNC_ITEM_SIMPLE)) return false;
        }
        if (this.client) handler.readOnClient(id, buf);
        else handler.readOnServer(id, buf);
        return true;
    }

    private boolean invokeSyncedAction(''')
    replace(name, '''            syncedAction.invoke(this.client, buf);
            allowTemporarySyncHandlerRegistration(false);''', '''            try {
                syncedAction.invoke(this.client, buf);
            } finally {
                allowTemporarySyncHandlerRegistration(false);
            }''')

    name = 'screen/ModularContainerMenu'
    replace(name, 'import net.minecraft.client.Minecraft;\n', 'import brachy.modularui.api.MCHelper;\n')
    replace(name, 'this.player = Minecraft.getInstance().player;', 'this.player = MCHelper.getPlayer();')
    replace(name, 'import java.util.Objects;', '''import java.util.Objects;
import java.util.UUID;

import brachy.modularui.network.ModularNetwork;
import net.minecraft.server.level.ServerPlayer;''')
    replace(name, '    private UISettings settings;', '''    private UISettings settings;
    @Getter private UUID sessionId;
    @Getter private int networkId;

    @ApiStatus.Internal
    public void bindSession(int networkId, UUID sessionId) {
        if (networkId <= 0 || this.sessionId != null) throw new IllegalStateException("Invalid ModularUI session bind");
        this.networkId = networkId;
        this.sessionId = Objects.requireNonNull(sessionId);
    }

    @Override
    public void removed(Player player) {
        if (this.player != player) return;
        try {
            super.removed(player);
        } finally {
            if (player instanceof ServerPlayer serverPlayer && sessionId != null) {
                ModularNetwork.SERVER.menuRemoved(serverPlayer, this);
            }
        }
    }

    private boolean canClick(Player player) {
        return this.player == player && player.containerMenu == this
                && (isClient() || (player instanceof ServerPlayer serverPlayer && serverPlayer.server.isSameThread()
                    && sessionId != null && syncManager.isOpen() && stillValid(player)));
    }''')
    replace(name, 'return this.settings == null ? this.player == playerIn : this.settings.canPlayerInteractWithUI(playerIn);',
            '''return this.player == playerIn && (isClient() || (playerIn.isAlive() && !playerIn.isSpectator()))
                && (this.settings == null || this.settings.canPlayerInteractWithUI(playerIn));''')
    replace(name, '        ItemStack returnable = ItemStack.EMPTY;', '''        if (!canClick(player) || slotId >= this.slots.size()
                || (slotId < 0 && slotId != -1 && slotId != SLOT_CLICKED_OUTSIDE)) return;
        if (slotId >= 0 && !getSlot(slotId).isActive()) return;
        if ((clickTypeIn == ClickType.SWAP && (mouseButton < 0 || mouseButton >= 9))
                || ((clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.QUICK_MOVE
                    || clickTypeIn == ClickType.PICKUP_ALL || clickTypeIn == ClickType.THROW)
                    && (mouseButton < 0 || mouseButton > 1))) return;
        ItemStack returnable = ItemStack.EMPTY;''')
    replace(name, 'player == this.player || player.getUUID().equals(this.player.getUUID())', 'player == this.player')
    replace(name, '(player == slotPlayer || player.getUUID().equals(slotPlayer.getUUID()))', 'player == slotPlayer')
    replace(name, '''        ModularSlot slot = getModularSlot(index);
        if (!slot.isPhantom()) {''', '''        if (!canClick(playerIn) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        ModularSlot slot = getModularSlot(index);
        if (!slot.isPhantom() && slot.isActive() && slot.mayPickup(playerIn)) {''')
    replace(name, '                if (ItemStack.matches(remainder, stack)) return ItemStack.EMPTY;', '''                if (ItemStack.matches(remainder, stack)) return ItemStack.EMPTY;
                ItemStack moved = copy.copyWithCount(stack.getCount() - remainder.getCount());''')
    replace(name, '                slot.onQuickCraft(remainder, copy);\n                slot.onTake(playerIn, remainder);',
            '                slot.onQuickCraft(stack, copy);\n                slot.onTake(playerIn, moved);')
    replace(name, '                    fromStack.shrink(moveAmt);\n                    hotbarStack = fromStack.copyWithCount(moveAmt);',
            '                    hotbarStack = fromStack.split(moveAmt);')

    name = 'widgets/slot/ModularSlot'
    replace(name, 'return this.canPut &&', 'return isActive() && this.canPut &&')
    replace(name, 'return this.canTake &&', 'return isActive() && this.canTake &&')
    replace(name, 'return this.canDragInto;', 'return isActive() && this.canDragInto;')

    name = 'value/sync/ItemSlotSyncHandler'
    replace(name, '        allowC2S();\n', '')
    replace(name, '''        if (id == SYNC_ENABLED) {
            setEnabled(buf.readBoolean(), false);
        }
    }

    protected void onSlotUpdate''', '''        // Only the server controls whether an inventory slot is enabled.
    }

    protected void onSlotUpdate''')
    name = 'value/sync/PhantomItemSlotSyncHandler'
    replace(name, '        super(slot);', '        super(slot);\n        allowC2S();')
    region(name, '        super.readOnServer(id, buf);', '    public void updateFromClient', '''        if (!getSlot().isActive()) return;
        if (id == SYNC_CLICK) {
            MouseData mouse = MouseData.readPacket(buf);
            if (buf.isReadable()) throw new IllegalArgumentException("Trailing phantom click data");
            if (mouse.mouseButton() == InputConstants.MOUSE_BUTTON_LEFT || mouse.mouseButton() == InputConstants.MOUSE_BUTTON_RIGHT) {
                phantomClick(mouse);
            }
        } else if (id == SYNC_SCROLL) {
            MouseData mouse = MouseData.readPacket(buf);
            double x = buf.readDouble();
            double y = buf.readDouble();
            if (buf.isReadable() || !Double.isFinite(x) || !Double.isFinite(y) || Math.abs(y) > 64) {
                throw new IllegalArgumentException("Invalid phantom scroll data");
            }
            phantomScroll(mouse, x, y);
        } else if (id == SYNC_ITEM_SIMPLE) {
            ItemStack item = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            if (buf.isReadable()) throw new IllegalArgumentException("Trailing phantom filter data");
            phantomClick(new MouseData(Dist.DEDICATED_SERVER, 0, false, false, false), item);
        }
    }

''')
    replace(name, '                if (mouseData.mouseButton() == InputConstants.MOUSE_BUTTON_RIGHT && !this.lastStoredPhantomItem.isEmpty()) {',
            '                if (mouseData.mouseButton() == InputConstants.MOUSE_BUTTON_RIGHT && isItemValid(this.lastStoredPhantomItem)) {')
    replace(name, 'if (amount > 0 && currentItem.isEmpty() && !this.lastStoredPhantomItem.isEmpty())',
            'if (amount > 0 && currentItem.isEmpty() && isItemValid(this.lastStoredPhantomItem))')
    replace(name, '            stackToPut.setCount(amount);', '            stackToPut.setCount(Math.min(amount, getSlot().getMaxStackSize(stackToPut)));')
    replace(name, '            stack.setCount(amount);', '            stack.setCount(c);')

    # Default-method linkage can verify this interface on the dedicated server
    # while resolving an ItemSlot, before any rendering method is called.
    name = 'api/widget/Interactable'
    replace(name, 'import net.minecraft.client.resources.sounds.SimpleSoundInstance;\n', '')
    replace(name, 'import net.minecraft.sounds.SoundEvents;\n', '')
    replace(name, 'Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));',
            'ClientClickSound.play();')
    write('api/widget/ClientClickSound', '''package brachy.modularui.api.widget;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

@Environment(EnvType.CLIENT)
final class ClientClickSound {

    private ClientClickSound() {}

    static void play() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
''')

    for path, source in pending.items():
        path.write_text(source, encoding='utf-8')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('java', type=Path)
    port(parser.parse_args().java)
