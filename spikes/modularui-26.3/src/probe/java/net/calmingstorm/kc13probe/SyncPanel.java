package net.calmingstorm.kc13probe;

import brachy.modularui.api.IUIHolder;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.GuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.ModularScreen;
import brachy.modularui.screen.UISettings;
import brachy.modularui.utils.Alignment;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.SyncHandlers;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.ItemDisplayWidget;
import brachy.modularui.widgets.ListWidget;
import brachy.modularui.widgets.SlotGroupWidget;
import brachy.modularui.widgets.TextWidget;
import brachy.modularui.widgets.slot.FluidSlot;
import brachy.modularui.widgets.slot.ItemSlot;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import java.util.concurrent.atomic.AtomicInteger;

final class SyncPanel implements IUIHolder<GuiData> {
    @Override
    public ModularScreen createScreen(GuiData data, ModularPanel<?> panel) {
        return new ModularScreen(ProbeMod.ID, panel);
    }

    @Override
    public ModularPanel<?> buildUI(GuiData data, PanelSyncManager manager, UISettings settings) {
        var items = new ItemStacksResourceHandler(3) {
            @Override
            protected void onContentsChanged(int i, ItemStack oldStack) {
                if (!data.isClient()) {
                    LogUtils.getLogger().info("K13 slot {} resource {} amount {}", i, getResource(i), getAmountAsLong(i));
                }
            }
        };
        var tank = new FluidStacksResourceHandler(1, 4000) {
            @Override
            protected void onContentsChanged(int i, FluidStack oldStack) {
                if (!data.isClient()) {
                    LogUtils.getLogger().info("K13 tank {} resource {} amount {}", i, getResource(i), getAmountAsLong(i));
                }
            }
        };
        var actions = new AtomicInteger();
        if (!data.isClient()) {
            items.set(0, ItemResource.of(Items.COBBLESTONE), 12);
            tank.set(0, FluidResource.of(Fluids.WATER), 2000);
        }
        manager.bindPlayerInventory(data.getPlayer());
        manager.registerSlotGroup("machine", 3);
        manager.registerSyncedAction("fill", false, true, ignored -> {
            int count = actions.incrementAndGet();
            int amount = (count % 3 + 2) * 1000;
            tank.set(0, FluidResource.of(Fluids.WATER), amount);
            LogUtils.getLogger().info("K13 action fill count {} amount {}", count, amount);
        });

        ModularPanel<?> panel = ModularPanel.defaultPanel("kc13_synced_panel", 176, 160);
        panel.child(new TextWidget<>("K&C / ModularUI N05").left(8).top(7).size(158, 10));
        for (int i = 0; i < 3; i++) {
            panel.child(new ItemSlot().slot(SyncHandlers.itemSlot(items, i).slotGroup("machine"))
                    .left(8 + 18 * i).top(24));
        }
        panel.child(new FluidSlot().syncHandler(tank).left(75).top(24).size(18, 36));
        panel.child(new ButtonWidget<>().left(105).top(24).size(60, 18)
                .child(new TextWidget<>("Fill tank").size(56, 14).left(3).top(2))
                .onMousePressed((ctx, button) -> {
                    if (button != InputConstants.MOUSE_BUTTON_LEFT || !data.isClient()) return false;
                    manager.callSyncedAction("fill");
                    return true;
                }));
        panel.child(new ProbeList().left(8).top(51).size(61, 20)
                .crossAxisAlignment(Alignment.CrossAxis.START).showScrollShadows(false)
                .child(new TextWidget<>("Scroll clip").size(52, 12))
                .child(new ItemDisplayWidget().item(new ItemStack(Items.DIAMOND)))
                .child(new TextWidget<>("After scroll").size(52, 12)));
        panel.child(SlotGroupWidget.playerInventory(false).left(7).top(80));
        return panel;
    }

    private static final class ProbeList extends ListWidget<IWidget, ProbeList> {}
}
