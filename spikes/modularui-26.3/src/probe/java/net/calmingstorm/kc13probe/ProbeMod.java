package net.calmingstorm.kc13probe;

import brachy.modularui.api.IUIHolder;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.GuiData;
import brachy.modularui.factory.SimpleUIFactory;
import brachy.modularui.factory.UIFactories;
import brachy.modularui.core.extensions.IRegistryFriendlyByteBufExtension;
import brachy.modularui.network.ModularNetwork;
import brachy.modularui.network.packets.SyncHandlerPacket;
import brachy.modularui.screen.ModularContainerMenu;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.ModularScreen;
import brachy.modularui.screen.UISettings;
import brachy.modularui.utils.Alignment;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widgets.ItemDisplayWidget;
import brachy.modularui.widgets.ListWidget;
import brachy.modularui.widgets.TextWidget;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod(ProbeMod.ID)
public final class ProbeMod {
    public static final String ID = "kc13probe";

    private final SimpleUIFactory factory = UIFactories.createSimple(
            Identifier.fromNamespaceAndPath(ID, "clipped_panel"), new ClippedPanel());
    private final SimpleUIFactory syncFactory = UIFactories.createSimple(
            Identifier.fromNamespaceAndPath(ID, "sync_panel"), new SyncPanel());
    // Disposable, server-side fixture only. Never shipped in the ModularUI library.
    private final Map<UUID, Long> markedSessions = new HashMap<>();

    public ProbeMod() {
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("kc13panel")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> {
                    factory.open(context.getSource().getPlayerOrException());
                    return 1;
                }));
        event.getDispatcher().register(Commands.literal("kc13sync")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> {
                    syncFactory.open(context.getSource().getPlayerOrException());
                    return 1;
                }));
        event.getDispatcher().register(Commands.literal("kc13session")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("mark").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    long id = activeSession(player);
                    if (id == 0) return 0;
                    markedSessions.put(player.getUUID(), id);
                    LogUtils.getLogger().info("K13 session marked {}", id);
                    return 1;
                }))
                .then(Commands.literal("check").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    long current = activeSession(player);
                    Long prior = markedSessions.remove(player.getUUID());
                    if (prior == null || current == 0 || prior == current) return 0;
                    LogUtils.getLogger().info("K13 dispatch prior {}", prior);
                    dispatchFill(player, prior);
                    LogUtils.getLogger().info("K13 dispatch current {}", current);
                    dispatchFill(player, current);
                    LogUtils.getLogger().info("K13 dispatch complete");
                    return 1;
                })));
    }

    private static long activeSession(ServerPlayer player) {
        return player.containerMenu instanceof ModularContainerMenu menu
                ? ModularNetwork.SERVER.sessionId(menu.getSyncManager()) : 0;
    }

    private static void dispatchFill(ServerPlayer player, long id) {
        var buffer = IRegistryFriendlyByteBufExtension.createEmpty(player.registryAccess());
        try {
            ModularNetwork.SERVER.receivePacket(player,
                    new SyncHandlerPacket(id, "kc13_synced_panel", "fill", true, buffer));
        } finally {
            buffer.release();
        }
    }

    private static final class ClippedPanel implements IUIHolder<GuiData> {
        @Override
        public ModularScreen createScreen(GuiData data, ModularPanel<?> panel) {
            return new ModularScreen(ID, panel);
        }

        @Override
        public ModularPanel<?> buildUI(GuiData data, PanelSyncManager manager, UISettings settings) {
            ModularPanel<?> panel = ModularPanel.defaultPanel("kc13_clipped_panel", 176, 94);
            panel.child(new TextWidget<>(Component.literal("K&C / ModularUI N01"))
                    .left(8).top(7).size(158, 10));
            // The first 12 px of the diamond render at zero scroll. The remaining
            // 6 px, and the following label, must not bleed into the footer.
            panel.child(new ProbeList()
                    .left(8).top(23).size(144, 24)
                    .crossAxisAlignment(Alignment.CrossAxis.START)
                    .showScrollShadows(false)
                    .child(new TextWidget<>(Component.literal("Clipped viewport")).size(125, 12))
                    .child(new ItemDisplayWidget().item(new ItemStack(Items.DIAMOND)))
                    .child(new TextWidget<>(Component.literal("Only after scroll")).size(125, 12)));
            panel.child(new TextWidget<>(Component.literal("Outside scissor"))
                    .left(8).top(58).size(158, 13));
            panel.child(new ItemDisplayWidget().item(new ItemStack(Items.EMERALD)).left(126).top(57));
            return panel;
        }
    }

    private static final class ProbeList extends ListWidget<IWidget, ProbeList> {}
}
