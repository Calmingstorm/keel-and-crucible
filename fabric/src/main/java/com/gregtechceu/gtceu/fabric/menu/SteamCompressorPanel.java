package com.gregtechceu.gtceu.fabric.menu;

import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.ItemDrawable;
import brachy.modularui.drawable.UITexture;
import brachy.modularui.drawable.progress.ProgressDrawable;
import brachy.modularui.fabric.storage.IItemHandlerModifiable;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.utils.Alignment;
import brachy.modularui.utils.FormattingUtil;
import brachy.modularui.value.sync.DoubleSyncValue;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.ItemSlotSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ProgressWidget;
import brachy.modularui.widgets.SlotGroupWidget;
import brachy.modularui.widgets.layout.Flow;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

import java.util.function.DoubleSupplier;
import java.util.function.Function;

/** A bronze singleblock panel bound to the compressor's authoritative inventory and recipe state. */
public final class SteamCompressorPanel {

    private static final UITexture BACKGROUND = UITexture.builder()
            .location(GTFabric.MOD_ID, "textures/gui/base/background_bronze.png")
            .imageSize(16, 16).adaptable(4).build();
    private static final UITexture SLOT = UITexture.builder()
            .location(GTFabric.MOD_ID, "textures/gui/base/slot_bronze.png")
            .imageSize(18, 18).adaptable(1).build();
    private static final UITexture INPUT_OVERLAY = texture("overlay/compressor_overlay_bronze.png");
    private static final UITexture PROGRESS = texture("progress_bar/progress_bar_compress_bronze.png");
    private static final UITexture STEAM_DIAL = texture("widget/steam_dial_bronze.png");
    private static final UITexture INFO = texture("widget/information.png");
    // The server builds the same panel and sync layout without loading any client rendering classes.
    private static Function<DoubleSupplier, IDrawable> steamNeedle = fraction -> IDrawable.EMPTY;

    private SteamCompressorPanel() {}

    public static void registerClientNeedle(Function<DoubleSupplier, IDrawable> factory) {
        steamNeedle = factory;
    }

    public static ModularPanel<?> build(MachineDefinition machineDefinition, PanelSyncManager sync, IItemHandlerModifiable input,
                                        IItemHandlerModifiable output, DoubleSyncValue progress, IntSyncValue steam,
                                        int steamCapacity) {
        sync.syncValue("progress", 0, progress);
        sync.syncValue("steamTank", 0, steam);
        var panel = ModularPanel.defaultPanel(machineDefinition.id().getPath(), 176, 166);
        panel.background(BACKGROUND);
        ItemStack machine = new ItemStack(machineDefinition.getBlock());
        panel.child(Flow.row().size(154, 24).padding(3).childPadding(2).horizontalCenter().bottomRel(1)
                .crossAxisAlignment(Alignment.CrossAxis.CENTER)
                .background(BACKGROUND.getSubArea(0f, 0f, 1f, 0.75f)).decoration()
                .child(new ItemDrawable(machine).asWidget().size(12))
                .child(Text.of(machine.getHoverName()).asWidget().size(120, 18)));
        panel.child(INFO.asWidget().size(16).pos(179, 3).tooltip(r -> r.addLine(machine.getHoverName())));
        panel.child(slot(sync, "import", input, true, INPUT_OVERLAY).pos(48, 33));
        panel.child(new ProgressWidget().value(progress).size(20, 20)
                .texture(PROGRESS, ProgressDrawable.Direction.RIGHT).pos(78, 32)
                .tooltipAutoUpdate(true).tooltipDynamic(r -> r.addLine(Component.translatableWithFallback(
                        "gtceu.fabric.machine.progress", "Progress: %s%%",
                        Mth.floor(Mth.clamp(progress.getDoubleValue(), 0, 1) * 100)))));
        panel.child(slot(sync, "export", output, false, null).pos(110, 33));
        // Decoration excludes a child from layout sizing, not from hover. Let the whole dial own
        // the tooltip, including the central pixels underneath the needle.
        var needle = new IDrawable.DrawableWidget(steamNeedle.apply(() -> (float) steam.getIntValue() / steamCapacity)) {

            @Override
            public boolean canHover() {
                return false;
            }
        };
        panel.child(new ParentWidget<>().size(32).pos(-32, 8).background(STEAM_DIAL)
                .tooltipAutoUpdate(true)
                .tooltipDynamic(r -> r.addLine(Component.translatable("gtceu.multiblock.steam.steam_stored",
                        FormattingUtil.formatNumbers(steam.getIntValue()), FormattingUtil.formatNumbers(steamCapacity))))
                .child(needle.size(12, 4).pos(16, 16).decoration()));
        panel.child(SlotGroupWidget.playerInventory(7, true, (i, slot) -> slot.background(SLOT)));
        return panel;
    }

    private static ItemSlot slot(PanelSyncManager sync, String name, IItemHandlerModifiable inventory, boolean accepts,
                                 UITexture overlay) {
        var group = new SlotGroup(name, 1, accepts);
        sync.registerSlotGroup(group);
        var slot = new ModularSlot(inventory, 0).slotGroup(group).accessibility(accepts, true).canDragInto(accepts);
        sync.syncValue(name, 0, new ItemSlotSyncHandler(slot));
        var widget = new ItemSlot().syncHandler(name, 0);
        return overlay == null ? widget.background(SLOT) : widget.background(SLOT, overlay);
    }

    private static UITexture texture(String path) {
        return UITexture.fullImage(ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, "textures/gui/" + path));
    }
}
