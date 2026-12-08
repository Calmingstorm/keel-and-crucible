package brachy.modularui.factory;

import brachy.modularui.api.IMuiScreen;
import brachy.modularui.api.MCHelper;
import brachy.modularui.api.UIFactory;
import brachy.modularui.core.extensions.IRegistryFriendlyByteBufExtension;
import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.packets.OpenGuiPacket;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.ModularScreen;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.ModularSyncManager;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.WidgetTree;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Physical-client operations kept apart from the common GUI factory and payload dispatch. */
final class ClientGuiManager {

    private ClientGuiManager() {}

    static <T extends GuiData> void open(int windowId, long networkId, UIFactory<T> factory,
                                         RegistryFriendlyByteBuf data, Player player) {
        T guiData = factory.readGuiData(player, data);
        UISettings settings = new UISettings();
        settings.defaultCanInteractWith(factory, guiData);
        ModularSyncManager msm = new ModularSyncManager(true);
        PanelSyncManager syncManager = new PanelSyncManager(msm, true);
        ModularPanel<?> panel = factory.createPanel(guiData, syncManager, settings);
        WidgetTree.collectSyncValues(syncManager, panel);
        guiData.addSyncHandlers(syncManager);
        ModularScreen screen = factory.createScreen(guiData, panel);
        screen.getContext().setSettings(settings);
        ModularContainerMenu container = settings.hasCustomContainer() ? settings.createContainer(windowId) :
                factory.createContainer(windowId);
        container.construct(player, msm, settings, panel.getName(), guiData);
        IMuiScreen wrapper = settings.hasCustomGui() ? settings.createGui(container, screen) :
                factory.createScreenWrapper(container, screen);
        if (!(wrapper.wrappedScreen() instanceof AbstractContainerScreen<?> guiContainer)) {
            throw new IllegalStateException("The wrapping screen must be a GuiContainer for synced GUIs!");
        }
        if (guiContainer.getMenu() != container) {
            throw new IllegalStateException("Custom Containers are not yet allowed!");
        }
        ModularNetwork.CLIENT.activate(networkId, msm);
        MCHelper.setScreen(wrapper.wrappedScreen());
        player.containerMenu = guiContainer.getMenu();
        msm.onOpen();
    }

    static <T extends GuiData> void requestOpen(UIFactory<T> factory, T guiData) {
        // The server will send the actual open message back to the client.
        RegistryFriendlyByteBuf buffer = IRegistryFriendlyByteBufExtension
                .createEmpty(MCHelper.getMc().getConnection().registryAccess());
        factory.writeGuiData(guiData, buffer);
        ClientPacketDistributor.sendToServer(new OpenGuiPacket<>(0, 0, factory, buffer));
    }
}
