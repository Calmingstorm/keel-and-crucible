#!/usr/bin/env python3
"""Project the pinned brachy ModularUI network and lifecycle onto Fabric 1.21.1."""

import argparse
from pathlib import Path
import re


def port(java: Path) -> None:
    root = java / 'brachy/modularui'
    pending: dict[Path, str] = {}

    def read(name: str) -> str:
        path = root / (name + '.java')
        return pending[path] if path in pending else path.read_text(encoding='utf-8')

    def write(name: str, source: str) -> None:
        path = root / (name + '.java')
        if not path.is_file():
            raise ValueError(f'expected vendored source {path}')
        pending[path] = source

    def add(name: str, source: str) -> None:
        path = root / (name + '.java')
        if path.exists() or path in pending:
            raise ValueError(f'new generated source would overwrite {path}')
        pending[path] = source

    def replace(name: str, old: str, new: str, count: int = 1) -> None:
        source = read(name)
        hits = source.count(old)
        if hits != count:
            raise ValueError(f'{name}: expected {count} occurrences of {old!r}, found {hits}')
        write(name, source.replace(old, new))

    def region(name: str, start: str, end: str, new: str) -> None:
        source = read(name)
        if source.count(start) != 1 or source.count(end) != 1:
            raise ValueError(f'{name}: unexpected snapshot around {start!r} / {end!r}')
        lo = source.index(start)
        hi = source.index(end, lo)
        write(name, source[:lo] + new + source[hi:])

    def strip_neo_imports(name: str) -> None:
        write(name, re.sub(r'^import net\.neoforged\..*;\n', '', read(name), flags=re.M))

    write('ModularUIMenuTypes', '''package brachy.modularui;

import brachy.modularui.screen.ModularContainerMenu;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

public final class ModularUIMenuTypes {
    public static final MenuType<ModularContainerMenu> MODULAR_CONTAINER = Registry.register(
            BuiltInRegistries.MENU, ModularUI.id("modular"),
            new MenuType<>((id, inventory) -> new ModularContainerMenu(id, inventory, null), FeatureFlags.DEFAULT_FLAGS));

    private ModularUIMenuTypes() {}

    public static void register() {
        // Trigger registration during common initialization, before registries freeze.
    }
}
''')

    # Keep the snapshot's utility methods, mod identifiers, and external side API.
    common = 'ModularUI'
    region(common, 'import brachy.modularui.api.drawable.Text;', 'import org.apache.logging.log4j.LogManager;', '''import brachy.modularui.factory.GuiManager;
import brachy.modularui.factory.UIFactories;
import brachy.modularui.factory.inventory.InventoryTypes;
import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.NetworkHandler;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.utils.RegistryAccessContainer;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

''')
    replace(common, '@Mod(ModularUI.MOD_ID)\npublic class ModularUI {', 'public class ModularUI implements ModInitializer {')
    region(common, '    public ModularUI(IEventBus', '    public static ResourceLocation id', '''    private static volatile MinecraftServer currentServer;

    @Override
    public void onInitialize() {
        UIFactories.init();
        InventoryTypes.init();
        ModularUIMenuTypes.register();
        NetworkHandler.registerPayloads();

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            currentServer = server;
            RegistryAccessContainer.update(server.registryAccess(), null);
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) RegistryAccessContainer.update(server.registryAccess(), null);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            GuiManager.endServerTick();
            currentServer = null;
            RegistryAccessContainer.update(RegistryAccessContainer.BUILTIN, null);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                ModularNetwork.SERVER.onPlayerLeave(handler.player));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            try {
                for (var player : server.getPlayerList().getPlayers()) {
                    if (player.containerMenu instanceof ModularContainerMenu menu) menu.onUpdate();
                }
            } finally {
                GuiManager.endServerTick();
            }
        });
    }

''')
    replace(common, 'FMLLoader.isProduction()', '!FabricLoader.getInstance().isDevelopmentEnvironment()')
    replace(common, 'DatagenModLoader.isRunningDataGen()', 'Boolean.getBoolean("fabric-api.datagen")')
    replace(common, 'ServerLifecycleHooks.getCurrentServer()', 'currentServer')
    replace(common, 'isClientSide() && EffectiveSide.get().isClient()', 'isClientSide() && ClientAccess.isGameThread()')
    replace(common, 'FMLEnvironment.dist.isClient()', 'FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT')
    replace(common, 'Minecraft.getInstance().level != null', 'ClientAccess.hasLevel()')
    replace(common, 'FMLPaths.GAMEDIR.get()', 'FabricLoader.getInstance().getGameDir()')
    replace(common, 'ModList.get().getModContainerById(this.id)', 'FabricLoader.getInstance().getModContainer(this.id)')
    region(common, '    private void onTick(', '    public enum Mods', '''    private static final class ClientAccess {
        static boolean isGameThread() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc != null && mc.isSameThread();
        }

        static boolean hasLevel() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc != null && mc.level != null;
        }
    }

''')
    # RegistryFriendlyByteBuf is vanilla here. Copy inbound bodies before the Fabric
    # network callback moves them from the Netty decoder to the game executor.
    write('network/NetworkHandler', '''package brachy.modularui.network;

import brachy.modularui.network.packets.CloseAllGuisPacket;
import brachy.modularui.network.packets.CloseGuiPacket;
import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.network.packets.ReopenGuiPacket;
import brachy.modularui.network.packets.SyncHandlerPacket;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class NetworkHandler {
    public static final String NETWORK_VERSION = "1.0.0";

    private NetworkHandler() {}

    public static void registerPayloads() {
        register(OpenGuiPacket.TYPE, OpenGuiPacket.CODEC);
        register(SyncHandlerPacket.TYPE, SyncHandlerPacket.CODEC);
        register(CloseAllGuisPacket.TYPE, CloseAllGuisPacket.CODEC);
        register(CloseGuiPacket.TYPE, CloseGuiPacket.CODEC);
        register(ReopenGuiPacket.TYPE, ReopenGuiPacket.CODEC);

        // Fabric invokes these play receivers on the server game thread.
        ServerPlayNetworking.registerGlobalReceiver(OpenGuiPacket.TYPE, (packet, ctx) -> packet.executeServer(ctx.player()));
        ServerPlayNetworking.registerGlobalReceiver(SyncHandlerPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), false));
        ServerPlayNetworking.registerGlobalReceiver(CloseAllGuisPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), false));
        ServerPlayNetworking.registerGlobalReceiver(CloseGuiPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), false));
        ServerPlayNetworking.registerGlobalReceiver(ReopenGuiPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), false));
    }

    private static <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type,
                                                                StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        PayloadTypeRegistry.playS2C().register(type, codec);
    }

    public static RegistryFriendlyByteBuf readBody(RegistryFriendlyByteBuf source) {
        int length = source.readVarInt();
        if (length < 0 || length > source.readableBytes()) throw new DecoderException("Invalid ModularUI payload body length");
        byte[] body = new byte[length];
        source.readBytes(body);
        return new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(body), source.registryAccess());
    }

    public static void writeBody(RegistryFriendlyByteBuf destination, RegistryFriendlyByteBuf body) {
        int length = body.writerIndex();
        destination.writeVarInt(length);
        destination.writeBytes(body, 0, length);
    }
}
''')

    for packet in ('OpenGui', 'SyncHandler', 'CloseGui', 'CloseAllGuis', 'ReopenGui'):
        name = f'network/packets/{packet}Packet'
        replace(name, 'import net.neoforged.neoforge.network.handling.IPayloadContext;',
                'import net.minecraft.world.entity.player.Player;')
        replace(name, 'execute(IPayloadContext context)', 'execute(Player player, boolean clientbound)')
        replace(name, 'context.player()', 'player', 2 if packet == 'OpenGui' else 1)
        if packet != 'OpenGui':
            replace(name, 'context.flow().isClientbound()', 'clientbound')
        if packet in ('OpenGui', 'SyncHandler'):
            replace(name, 'import brachy.modularui.ModularUI;', 'import brachy.modularui.ModularUI;\nimport brachy.modularui.network.NetworkHandler;')
            replace(name, 'buf.mui$wrapByteBuf(NetworkUtils.readByteBuf(buf))', 'NetworkHandler.readBody(buf)')
            replace(name, 'NetworkUtils.writeByteBuf(buf, ', 'NetworkHandler.writeBody(buf, ')

    open_packet = 'network/packets/OpenGuiPacket'
    replace(open_packet, 'import brachy.modularui.utils.NetworkUtils;\n', '')
    replace(open_packet, 'import net.minecraft.network.protocol.PacketFlow;\n', '')
    replace(open_packet, 'import net.minecraft.world.entity.player.Player;\n', '')
    replace(open_packet, 'import net.minecraft.server.level.ServerPlayer;',
            'import net.minecraft.server.level.ServerPlayer;\nimport io.netty.handler.codec.DecoderException;')
    replace(open_packet, '''        // noinspection unchecked
        UIFactory<T> factory = (UIFactory<T>) GuiManager.getFactory(ResourceLocation.STREAM_CODEC.decode(buf));''', '''        ResourceLocation factoryId = ResourceLocation.STREAM_CODEC.decode(buf);
        if (!GuiManager.hasFactory(factoryId)) throw new DecoderException("Unknown ModularUI factory " + factoryId);
        // noinspection unchecked
        UIFactory<T> factory = (UIFactory<T>) GuiManager.getFactory(factoryId);''')
    region(open_packet, '    public void execute(Player player, boolean clientbound)', '    @Override\n    public Type<', '''    public void executeServer(ServerPlayer player) {
        if (this.windowId == 0 && this.networkId == 0) {
            GuiManager.receiveOpenRequest(this.factory, this.data, player);
        }
    }

''')

    name = 'network/ModularNetwork'
    strip_neo_imports(name)
    replace(name, 'import net.minecraft.client.Minecraft;', '''import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;''')
    replace(name, 'get(Dist side) {\n        return side.isClient() ? CLIENT : SERVER;',
            'get(EnvType side) {\n        return get(side == EnvType.CLIENT);')
    replace(name, '    public static final Client CLIENT = new Client();', '''    private static ModularNetworkSide clientNetwork;

    public static void registerClient(ModularNetworkSide clientSide) {
        if (!clientSide.isClient() || clientNetwork != null) throw new IllegalStateException("Invalid ModularUI client network registration");
        clientNetwork = clientSide;
    }''')
    replace(name, 'return client ? CLIENT : SERVER;', '''return client ? java.util.Objects.requireNonNull(clientNetwork, "ModularUI client network not initialized") : SERVER;''')
    replace(name, 'PacketDistributor.sendToServer(packet);', '''if (ClientPlayNetworking.canSend(packet.type())) ClientPlayNetworking.send(packet);''')
    replace(name, 'PacketDistributor.sendToPlayer((ServerPlayer) player, packet);', '''if (player instanceof ServerPlayer serverPlayer && ServerPlayNetworking.canSend(serverPlayer, packet.type())) {
                ServerPlayNetworking.send(serverPlayer, packet);
            }''')
    replace(name, '            player.closeContainer();',
            '            if (player instanceof ServerPlayer serverPlayer) serverPlayer.closeContainer();')
    replace(name, '''            get(player).onPlayerLeave(player);
            this.playerHandlers.remove(player.getUUID());''', '''            Server state = this.playerHandlers.remove(player.getUUID());
            if (state != null) state.onPlayerLeave(player);''')
    replace(name, '            closeAll(Minecraft.getInstance().player);', '''            Player player = Minecraft.getInstance().player;
            if (player != null) closeAll(player);''')
    replace(name, '    public static final class Client extends ModularNetworkSide {',
            '''    /** Initialized only on the physical client, including clients of an integrated server. */
    @Environment(EnvType.CLIENT)
    public static final class Client extends ModularNetworkSide {
        public static final Client INSTANCE = new Client();

        private Client() {}''')
    for caller in ('api/MCHelper', 'screen/ClientScreenHandler'):
        replace(caller, 'ModularNetwork.CLIENT.', 'ModularNetwork.Client.INSTANCE.')
    replace('value/sync/SyncHandler', 'send(ModularNetwork.CLIENT, panel, packet, syncHandler)',
            'send(ModularNetwork.get(true), panel, packet, syncHandler)')

    name = 'network/ModularNetworkSide'
    strip_neo_imports(name)
    replace(name, 'import brachy.modularui.api.IPacketWriter;\n', '')
    replace(name, 'import brachy.modularui.utils.sides.SidedAccessHelper;\n', '')
    replace(name, 'import io.netty.buffer.Unpooled;\n', '')
    replace(name, 'import net.minecraft.network.RegistryFriendlyByteBuf;', '''import brachy.modularui.core.mixins.common.ServerPlayerAccessor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;''')
    replace(name, '''    public void onPlayerLeave(Player player) {
        this.activeScreens.clear();
        this.inverseActiveScreens.clear();
    }''', '''    public void onPlayerLeave(Player player) {
        // No packets on disconnect. The client may already have cleared its player.
        var managers = new ArrayList<>(this.activeScreens.values());
        this.activeScreens.clear();
        this.inverseActiveScreens.clear();
        for (var manager : managers) finish(manager, true);
    }

    private static void finish(ModularSyncManager manager, boolean dispose) {
        if (manager.isOpen()) manager.onClose();
        if (dispose && manager.isClosed()) manager.dispose();
    }''')
    region(name, '        int currentContainer = -1;', '        if (sync) sendPacket(new CloseAllGuisPacket()', '''        boolean closeCurrent = player.containerMenu instanceof ModularContainerMenu menu && !menu.isClientOnly()
                && this.inverseActiveScreens.containsKey(menu.getSyncManager());
        var managers = new ArrayList<>(this.activeScreens.values());
        this.activeScreens.clear();
        this.inverseActiveScreens.clear();
        if (closeCurrent) closeContainer(player);
        for (var manager : managers) finish(manager, true);
''')
    replace(name, '        if (msm == null) return; // silently discard packets for inactive screens', '''        if (msm == null || !msm.isOpen() || packet.panel() == null || packet.key() == null) return;
        if (!isClient() && (player.containerMenu != msm.getMenu() || !msm.getMenu().stillValid(player))) return;''')
    replace(name, '''        closeContainer(player);
        deactivate(networkId, dispose);''', '''        ModularSyncManager manager = activeScreens.get(networkId);
        if (manager == null) return;
        if (player.containerMenu == manager.getMenu()) closeContainer(player);
        deactivate(networkId, dispose);''')
    replace(name, '''        if (!msm.isClosed()) msm.onClose();
        if (dispose) {
            activeScreens.remove(networkId);
            inverseActiveScreens.removeInt(msm);
            msm.dispose();
        }''', '''        if (dispose) {
            activeScreens.remove(networkId);
            inverseActiveScreens.removeInt(msm);
        }
        finish(msm, dispose);''')
    replace(name, '''        if (player.containerMenu != msm.getMenu()) {
            closeContainer(player);
            player.containerMenu = msm.getMenu();
            msm.onOpen();
            NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, msm.getMenu()));
        }
        if (sync) sendPacket(new ReopenGuiPacket(inverseActiveScreens.getInt(msm)), player);''', '''        if (msm == null || !inverseActiveScreens.containsKey(msm) || msm.isDisposed()) return;
        if (!isClient() && !msm.getMenu().stillValid(player)) return;
        boolean changed = player.containerMenu != msm.getMenu();
        if (changed) {
            if (player instanceof ServerPlayer serverPlayer && player.containerMenu instanceof ModularContainerMenu) {
                // A temporary switch must not send a vanilla close that destroys the client's parent stack.
                serverPlayer.doCloseContainer();
            } else {
                closeContainer(player);
            }
            player.containerMenu = msm.getMenu();
        }
        if (sync) sendPacket(new ReopenGuiPacket(inverseActiveScreens.getInt(msm)), player);
        if (changed && player instanceof ServerPlayer serverPlayer) {
            ((ServerPlayerAccessor) serverPlayer).invokeInitMenu(msm.getMenu());
        }
        msm.onOpen();''')

    name = 'factory/GuiManager'
    strip_neo_imports(name)
    replace(name, 'import brachy.modularui.core.extensions.IRegistryFriendlyByteBufExtension;\n', '')
    replace(name, 'import net.minecraft.client.gui.screens.Screen;', '''import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.gui.screens.Screen;''')
    replace(name, '@EventBusSubscriber(modid = ModularUI.MOD_ID)\n', '')
    replace(name, '    @OnlyIn(Dist.CLIENT)\n', '', 3)
    replace(name, '''        if (player instanceof FakePlayer || openedContainers.contains(player)) return;''', '''        if (player instanceof FakePlayer || openedContainers.contains(player)
                || !ServerPlayNetworking.canSend(player, OpenGuiPacket.TYPE)) return;''')
    replace(name, '''            player.closeContainer();''', '''            if (player.containerMenu instanceof ModularContainerMenu) player.doCloseContainer();
            else player.closeContainer();''')
    replace(name, 'IRegistryFriendlyByteBufExtension.createEmpty(player.registryAccess())',
            'new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess())')
    replace(name, '''        PacketDistributor.sendToPlayer(player, new OpenGuiPacket<>(windowId, nid, factory, buffer));
        // open the menu // this mimics forge behaviour
        ((ServerPlayerAccessor) player).invokeInitMenu(menu);
        player.containerMenu = menu;
        // init mui syncer
        msm.onOpen();
        // finally invoke event
        NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, menu));''', '''        // Open must be on the wire before vanilla initial slot contents or custom widget sync.
        ServerPlayNetworking.send(player, new OpenGuiPacket<>(windowId, nid, factory, buffer));
        player.containerMenu = menu;
        ((ServerPlayerAccessor) player).invokeInitMenu(menu);
        msm.onOpen();''')
    replace(name, '''        MCHelper.setScreen(wrapper.wrappedScreen());
        player.containerMenu = guiContainer.getMenu();''', '''        player.containerMenu = guiContainer.getMenu();
        MCHelper.setScreen(wrapper.wrappedScreen());''')
    replace(name, '''        RegistryFriendlyByteBuf buffer = IRegistryFriendlyByteBufExtension.createEmpty(MCHelper.getMc().getConnection().registryAccess());
        factory.writeGuiData(guiData, buffer);
        PacketDistributor.sendToServer(new OpenGuiPacket<>(0, 0, factory, buffer));''', '''        var connection = MCHelper.getMc().getConnection();
        if (connection == null || !ClientPlayNetworking.canSend(OpenGuiPacket.TYPE)) return;
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), connection.registryAccess());
        factory.writeGuiData(guiData, buffer);
        ClientPlayNetworking.send(new OpenGuiPacket<>(0, 0, factory, buffer));''')
    replace(name, '''    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {''', '''    public static void endServerTick() {''')
    replace(name, '    public static void endServerTick() {', '''    /** Decode a client request using the authoritative player and the registered common factory. */
    public static <T extends GuiData> void receiveOpenRequest(UIFactory<T> factory, RegistryFriendlyByteBuf buffer,
                                                             ServerPlayer player) {
        T data;
        try {
            data = factory.readGuiData(player, buffer);
            if (buffer.isReadable() || data.getPlayer() != player) return;
            if (data instanceof PosGuiData pos && (pos.getSquaredDistance(player) > 64
                    || !player.level().hasChunkAt(pos.getBlockPos()))) return;
            if (!factory.canInteractWith(player, data)) return;
            if (factory instanceof AbstractUIFactory<T> abstractFactory && abstractFactory.getGuiHolder(data) == null) return;
        } catch (DecoderException | IndexOutOfBoundsException | IllegalArgumentException | NullPointerException ex) {
            ModularUI.LOGGER.debug("Ignoring invalid GUI open request for {}", factory.getFactoryName());
            return;
        }
        open(factory, data, player);
    }

    public static void endServerTick() {''')

    # JVM verification of GuiManager can resolve ScreenWrapper -> Screen before
    # the first factory registration, even when the method is never called.
    client_methods_start = '    @ApiStatus.Internal\n    public static <T extends GuiData> void openFromClient('
    client_methods_end = '    /** Decode a client request using the authoritative player'
    source = read(name)
    if source.count(client_methods_start) != 1 or source.count(client_methods_end) != 1:
        raise ValueError(f'{name}: unexpected client GUI section')
    client_methods = source[source.index(client_methods_start):source.index(client_methods_end)]
    client_imports = ('brachy.modularui.api.IMuiScreen', 'brachy.modularui.api.MCHelper',
                      'brachy.modularui.screen.ContainerScreenWrapper', 'brachy.modularui.screen.ModularScreen',
                      'brachy.modularui.screen.ScreenWrapper',
                      'net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking',
                      'net.minecraft.client.gui.screens.Screen', 'net.minecraft.client.gui.screens.inventory.AbstractContainerScreen',
                      'org.jetbrains.annotations.ApiStatus')
    region(name, client_methods_start, client_methods_end, '')
    for imp in client_imports:
        replace(name, f'import {imp};\n', '')
    add('factory/ClientGuiManager', '''package brachy.modularui.factory;

import brachy.modularui.api.UIFactory;
import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.ModularSyncManager;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.WidgetTree;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
''' + ''.join(f'import {imp};\n' for imp in client_imports) + '''
@Environment(EnvType.CLIENT)
public final class ClientGuiManager {

    private ClientGuiManager() {}

    public static <T extends GuiData> void receiveOpen(OpenGuiPacket<T> packet, Player player) {
        openFromClient(packet.windowId(), packet.networkId(), packet.factory(), packet.data(), player);
    }

''' + client_methods.replace('ModularNetwork.CLIENT.activate', 'ModularNetwork.Client.INSTANCE.activate') + '}\n')

    replace('factory/ClientGUI', 'GuiManager.openScreen(', 'ClientGuiManager.openScreen(', 4)
    for factory, count in (('BlockEntity', 2), ('SidedBlockEntity', 2), ('Simple', 1)):
        replace(f'factory/{factory}UIFactory', 'GuiManager.openFromClient(', 'ClientGuiManager.openFromClient(', count)

    for name in ('factory/BlockEntityUIFactory', 'factory/SidedBlockEntityUIFactory'):
        source = read(name)
        line = 'verifyBlockEntity(MCHelper.getPlayer(), blockEntity);'
        if source.count(line) != 2:
            raise ValueError(f'{name}: expected server and client block-entity verification')
        write(name, source.replace(line, 'verifyBlockEntity(player, blockEntity);', 1))
        replace(name, '(ServerPlayer) player', 'verifyServerSide(player)', 2)
        replace(name, 'import net.minecraft.server.level.ServerPlayer;\n', '')
    name = 'factory/PlayerInventoryUIFactory'
    region(name, '    public void openFromCurios(', '    public <T> void open(Player', '')
    region(name, '    @OnlyIn(Dist.CLIENT)\n    public void openFromCuriosClient(', '    @OnlyIn(Dist.CLIENT)\n    public <T> void openClient(', '')
    replace(name, 'GuiManager.openFromClient(', 'ClientGuiManager.openFromClient(', 2)

    name = 'screen/ModularContainerMenu'
    replace(name, 'ModularUIMenuTypes.MODULAR_CONTAINER.get()', 'ModularUIMenuTypes.MODULAR_CONTAINER')
    replace(name, 'Do not open the modular container the forge way. Use an UIFactory!',
            'Do not open a ModularUI menu with the vanilla menu packet. Use an UIFactory.')
    replace(name, 'return this.settings.canPlayerInteractWithUI(playerIn);',
            'return this.settings == null ? this.player == playerIn : this.settings.canPlayerInteractWithUI(playerIn);')
    replace(name, 'slot.getSlotIndex()', 'slot.getContainerSlot()', 2)
    replace(name, '        if (player == this.player || Objects.equals(player.getEncodeId(), this.player.getEncodeId())) {',
            '        if (player == this.player || player.getUUID().equals(this.player.getUUID())) {')
    replace(name, '                    (player == slotPlayer || Objects.equals(player.getEncodeId(), this.player.getEncodeId())) &&',
            '                    (player == slotPlayer || player.getUUID().equals(slotPlayer.getUUID())) &&')

    write('client/ModularUIClient', '''package brachy.modularui.client;

import brachy.modularui.ModularUI;
import brachy.modularui.ModularUIMenuTypes;
import brachy.modularui.api.drawable.IIcon;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.DrawableTooltipComponent;
import brachy.modularui.drawable.GuiSpriteManager;
import brachy.modularui.drawable.TooltipComponentIcon;
import brachy.modularui.factory.ClientGuiManager;
import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.packets.CloseAllGuisPacket;
import brachy.modularui.network.packets.CloseGuiPacket;
import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.network.packets.ReopenGuiPacket;
import brachy.modularui.network.packets.SyncHandlerPacket;
import brachy.modularui.screen.ClientScreenHandler;
import brachy.modularui.screen.ContainerScreenWrapper;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.theme.ThemeManager;
import brachy.modularui.utils.CursorHandler;
import brachy.modularui.utils.RegistryAccessContainer;

import com.mojang.brigadier.Command;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import lombok.Getter;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

public class ModularUIClient implements ClientModInitializer {
    @Getter
    private static final DeltaTracker.Timer timer60Fps = new DeltaTracker.Timer(60f, 0, FloatUnaryOperator.identity());

    @Override
    @SuppressWarnings("deprecation")
    public void onInitializeClient() {
        ModularNetwork.registerClient(ModularNetwork.Client.INSTANCE);
        MenuScreens.<ModularContainerMenu, ContainerScreenWrapper>register(
                ModularUIMenuTypes.MODULAR_CONTAINER, ContainerScreenWrapper::new);
        ClientScreenHandler.init();
        TooltipComponentCallback.EVENT.register(data -> {
            if (data instanceof TooltipComponentIcon icon) return icon.clientComponent();
            if (data instanceof IIcon icon) return new DrawableTooltipComponent(icon);
            return null;
        });

        if (!ModularUI.isDataGen()) {
            ClientLifecycleEvents.CLIENT_STARTED.register(client -> CursorHandler.init());
        }
        // Client entrypoints run before Minecraft creates the TextureManager; resolve the atlas on first reload.
        var resources = ResourceManagerHelper.get(PackType.CLIENT_RESOURCES);
        resources.registerReloadListener(listener("themes", () -> ThemeManager.INSTANCE));
        resources.registerReloadListener(listener("gui_sprites", () -> new GuiSpriteManager(Minecraft.getInstance().getTextureManager())));

        // Fabric's play receiver callbacks are already on the client game thread.
        ClientPlayNetworking.registerGlobalReceiver(OpenGuiPacket.TYPE, (packet, ctx) -> ClientGuiManager.receiveOpen(packet, ctx.player()));
        ClientPlayNetworking.registerGlobalReceiver(SyncHandlerPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), true));
        ClientPlayNetworking.registerGlobalReceiver(CloseAllGuisPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), true));
        ClientPlayNetworking.registerGlobalReceiver(CloseGuiPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), true));
        ClientPlayNetworking.registerGlobalReceiver(ReopenGuiPacket.TYPE, (packet, ctx) -> packet.execute(ctx.player(), true));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                RegistryAccessContainer.update(handler.registryAccess(), null));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ModularNetwork.Client.INSTANCE.onPlayerLeave(client.player);
            var server = ModularUI.getMinecraftServer();
            RegistryAccessContainer.update(server != null ? server.registryAccess() : RegistryAccessContainer.BUILTIN, null);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused() && client.player != null && client.player.containerMenu instanceof ModularContainerMenu menu) {
                menu.onUpdate();
            }
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommandManager.literal("mui").then(ClientCommandManager.literal("reload_themes").executes(ctx -> {
                    ThemeManager.reload();
                    ctx.getSource().sendFeedback(Component.literal("ModularUI Themes reloaded").withStyle(Text.GREEN));
                    return Command.SINGLE_SUCCESS;
                }))));
    }

    private static IdentifiableResourceReloadListener listener(String id, Supplier<PreparableReloadListener> factory) {
        return new IdentifiableResourceReloadListener() {
            private PreparableReloadListener delegate;

            @Override
            public ResourceLocation getFabricId() {
                return ModularUI.id(id);
            }

            @Override
            public synchronized CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager,
                                                               ProfilerFiller prepareProfiler, ProfilerFiller applyProfiler,
                                                               Executor prepareExecutor, Executor applyExecutor) {
                if (delegate == null) delegate = factory.get();
                return delegate.reload(barrier, manager, prepareProfiler, applyProfiler, prepareExecutor, applyExecutor);
            }
        };
    }
}
''')

    for path, source in pending.items():
        path.write_text(source, encoding='utf-8')
    print(f'Fabric protocol projection: {len(pending)} snapshot Java sources patched')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('java_tree', type=Path)
    port(parser.parse_args().java_tree)
