package com.gregtechceu.gtceu.fabric.menu;

import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.fabric.registry.FabricSteamCompressor;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.UITexture;
import brachy.modularui.drawable.progress.ProgressDrawable;
import brachy.modularui.fabric.storage.IItemHandlerModifiable;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.value.sync.DoubleSyncValue;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.ItemSlotSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widgets.ProgressWidget;
import brachy.modularui.widgets.SlotGroupWidget;
import brachy.modularui.widgets.TextWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.SlotGroup;

/** A bronze singleblock panel bound to the compressor's authoritative inventory and recipe state. */
public final class SteamCompressorPanel {

    private static final UITexture BACKGROUND = UITexture.builder()
            .location(GTFabric.MOD_ID, "textures/gui/base/background_bronze.png")
            .imageSize(16, 16).adaptable(4).build();
    private static final UITexture SLOT = UITexture.builder()
            .location(GTFabric.MOD_ID, "textures/gui/base/slot_bronze.png")
            .imageSize(18, 18).adaptable(1).build();
    private static final UITexture INPUT_OVERLAY = texture("overlay/compressor_overlay_bronze.png");
    private static final UITexture OUTPUT_OVERLAY = texture("overlay/out_slot_overlay_bronze.png");
    private static final UITexture PROGRESS = texture("progress_bar/progress_bar_compress_bronze.png");

    private SteamCompressorPanel() {}

    public static ModularPanel<?> build(PanelSyncManager sync, IItemHandlerModifiable input,
                                        IItemHandlerModifiable output, DoubleSyncValue progress, IntSyncValue steam,
                                        int steamCapacity) {
        sync.syncValue("progress", 0, progress);
        sync.syncValue("steamTank", 0, steam);
        var panel = ModularPanel.defaultPanel(FabricSteamCompressor.ID, 176, 166);
        panel.background(BACKGROUND);
        panel.child(Text.of(FabricSteamCompressor.BLOCK.get().getName()).asWidget().left(8).top(8));
        panel.child(slot(sync, "import", input, true, INPUT_OVERLAY).pos(53, 35));
        panel.child(new ProgressWidget().value(progress).size(20, 20)
                .texture(PROGRESS, ProgressDrawable.Direction.RIGHT).pos(78, 34));
        panel.child(slot(sync, "export", output, false, OUTPUT_OVERLAY).pos(105, 35));
        panel.child(new TextWidget<>(() -> Component.translatable("gtceu.multiblock.steam.steam_stored",
                steam.getIntValue(), steamCapacity)).left(8).top(62));
        panel.child(Text.lang("container.inventory").asWidget().left(8).top(73));
        panel.child(SlotGroupWidget.playerInventory(7, true, (i, slot) -> slot.background(SLOT)));
        return panel;
    }

    private static ItemSlot slot(PanelSyncManager sync, String name, IItemHandlerModifiable inventory, boolean accepts,
                                 UITexture overlay) {
        var group = new SlotGroup(name, 1, accepts);
        sync.registerSlotGroup(group);
        var slot = new ModularSlot(inventory, 0).slotGroup(group).accessibility(accepts, true).canDragInto(accepts);
        sync.syncValue(name, 0, new ItemSlotSyncHandler(slot));
        return new ItemSlot().syncHandler(name, 0).background(SLOT, overlay);
    }

    private static UITexture texture(String path) {
        return UITexture.fullImage(ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, "textures/gui/" + path));
    }
}
