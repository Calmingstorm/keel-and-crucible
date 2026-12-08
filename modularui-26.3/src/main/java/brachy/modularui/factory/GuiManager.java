package brachy.modularui.factory;

import brachy.modularui.ModularUI;
import brachy.modularui.api.RecipeViewerSettings;
import brachy.modularui.api.UIFactory;
import brachy.modularui.core.extensions.IRegistryFriendlyByteBufExtension;
import brachy.modularui.core.mixins.common.ServerPlayerAccessor;
import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.ModularSyncManager;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.WidgetTree;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

@EventBusSubscriber(modid = ModularUI.MOD_ID)
public class GuiManager {

    private static final Object2ObjectMap<Identifier, UIFactory<?>> FACTORIES = new Object2ObjectOpenHashMap<>(
            16);

    private static final List<Player> openedContainers = new ArrayList<>(4);

    public static void registerFactory(UIFactory<?> factory) {
        Objects.requireNonNull(factory);
        Identifier name = Objects.requireNonNull(factory.getFactoryName());
        if (FACTORIES.containsKey(name)) {
            throw new IllegalArgumentException("Factory with name '" + name + "' is already registered!");
        }
        FACTORIES.put(name, factory);
    }

    public static @NotNull UIFactory<?> getFactory(Identifier name) {
        UIFactory<?> factory = FACTORIES.get(name);
        if (factory == null) throw new NoSuchElementException("No UI factory for name '" + name + "' found!");
        return factory;
    }

    public static boolean hasFactory(Identifier name) {
        return FACTORIES.containsKey(name);
    }

    public static <T extends GuiData> void open(@NotNull UIFactory<T> factory, @NotNull T guiData,
                                                ServerPlayer player) {
        if (player instanceof FakePlayer || openedContainers.contains(player)) return;
        openedContainers.add(player);
        // create panel, collect sync handlers and create menu
        UISettings settings = new UISettings(RecipeViewerSettings.DUMMY);
        settings.defaultCanInteractWith(factory, guiData);
        ModularSyncManager msm = new ModularSyncManager(false);
        PanelSyncManager syncManager = new PanelSyncManager(msm, true);
        ModularPanel<?> panel = factory.createPanel(guiData, syncManager, settings);
        WidgetTree.collectSyncValues(syncManager, panel);
        guiData.addSyncHandlers(syncManager);

        // create the menu
        ((ServerPlayerAccessor) player).invokeNextContainerCounter();
        if (player.containerMenu != player.inventoryMenu) {
            if (player.containerMenu instanceof ModularContainerMenu previous && !previous.isClientOnly() &&
                    ModularNetwork.SERVER.sessionId(previous.getSyncManager()) != 0) {
                // The following MUI open changes the client screen; a vanilla close would clear its whole stack.
                player.doCloseContainer();
            } else {
                player.closeContainer();
            }
        }
        int windowId = ((ServerPlayerAccessor) player).getContainerCounter();
        ModularContainerMenu menu = settings.hasCustomContainer() ? settings.createContainer(windowId) :
                factory.createContainer(windowId);
        menu.construct(player, msm, settings, panel.getName(), guiData);

        // sync to client
        RegistryFriendlyByteBuf buffer = IRegistryFriendlyByteBufExtension.createEmpty(player.registryAccess());
        factory.writeGuiData(guiData, buffer);
        long nid = ModularNetwork.SERVER.activate(player, msm);
        PacketDistributor.sendToPlayer(player, new OpenGuiPacket<>(windowId, nid, factory, buffer));
        // open the menu // this mimics forge behaviour
        ((ServerPlayerAccessor) player).invokeInitMenu(menu);
        player.containerMenu = menu;
        // init mui syncer
        msm.onOpen();
        // finally invoke event
        NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, menu));
    }

    @ApiStatus.Internal
    public static <T extends GuiData> void openFromClient(int windowId, long networkId, @NotNull UIFactory<T> factory,
                                                          @NotNull RegistryFriendlyByteBuf data,
                                                          @NotNull Player player) {
        ClientGuiManager.open(windowId, networkId, factory, data, player);
    }

    public static <T extends GuiData> void openFromClient(@NotNull UIFactory<T> factory, @NotNull T guiData) {
        ClientGuiManager.requestOpen(factory, guiData);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        openedContainers.clear();
    }
}
