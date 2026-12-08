package com.gregtechceu.gtceu.common.item;

import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import brachy.modularui.api.IUIHolder;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.ItemDrawable;
import brachy.modularui.factory.PlayerInventoryGuiData;
import brachy.modularui.factory.PlayerInventoryUIFactory;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.ModularScreen;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.BoolValue;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widgets.Dialog;
import brachy.modularui.widgets.ToggleButton;
import brachy.modularui.widgets.layout.Flow;
import brachy.modularui.widgets.layout.Grid;

import java.util.List;

/** The native circuit's stack data and inventory selector, independent of machine ghost slots. */
public final class ProgrammedCircuitItem extends Item implements IUIHolder<PlayerInventoryGuiData<?>> {

    public static final int MAX_CONFIGURATION = 32;
    public static final FabricRegistrations.Entry<Item, ProgrammedCircuitItem> ENTRY =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.ITEM, "programmed_circuit",
                    ProgrammedCircuitItem::new);

    private ProgrammedCircuitItem() {
        super(new Properties());
    }

    public static void init() {}

    public static boolean isConfigurationValid(int configuration) {
        return 0 <= configuration && configuration <= MAX_CONFIGURATION;
    }

    public static int configuration(ItemStack stack) {
        return stack.getOrDefault(GTDataComponents.CIRCUIT_CONFIG.get(), 0);
    }

    public static ItemStack stack(int configuration) {
        if (!isConfigurationValid(configuration)) {
            throw new IllegalArgumentException("Circuit configuration out of range: " + configuration);
        }
        ItemStack stack = new ItemStack(ENTRY.get());
        stack.set(GTDataComponents.CIRCUIT_CONFIG.get(), configuration);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable("metaitem.int_circuit.configuration", configuration(stack)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide) PlayerInventoryUIFactory.INSTANCE.openFromHand(player, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        return use(context.getLevel(), player, context.getHand()).getResult();
    }

    @Override
    public ModularScreen createScreen(PlayerInventoryGuiData<?> data, ModularPanel<?> panel) {
        return new ModularScreen(GTFabric.MOD_ID, panel);
    }

    @Override
    public ModularPanel<?> buildUI(PlayerInventoryGuiData<?> data, PanelSyncManager sync, UISettings settings) {
        IntSyncValue selected = new IntSyncValue(() -> configuration(data.getUsedItemStack()), value -> {
            ItemStack held = data.getUsedItemStack();
            // Validate incoming changes and never mutate or replace another item in the original slot.
            if (!held.is(this) || !isConfigurationValid(value)) return;
            ItemStack copy = held.copy();
            copy.set(GTDataComponents.CIRCUIT_CONFIG.get(), value);
            data.setUsedItemStack(copy);
        }).allowC2S();
        sync.syncValue("circuit_slot", selected);
        // The widget tree carries client sound/render classes and has no synced widgets.
        // Both sides still build the same named panel and register the same selection handler.
        if (!sync.isClient()) return new ModularPanel<>("circuit_panel");
        return buildClientPanel(selected);
    }

    private static ModularPanel<?> buildClientPanel(IntSyncValue selected) {
        Grid buttons = new Grid().coverChildren().gridOfSizeWidth(MAX_CONFIGURATION, 8, (x, y, i) -> new ToggleButton()
                .size(18).padding(1).overlay(new ItemDrawable().item(stack(i + 1)))
                .value(new BoolValue.Dynamic(() -> selected.getIntValue() == i + 1,
                        enabled -> selected.setValue(enabled ? i + 1 : 0))));
        return new Dialog<>("circuit_panel").disablePanelsBelow(false).draggable(true)
                .closeOnOutOfBoundsClick(true).height(105)
                .child(Flow.col().padding(2).fullHeight().coverChildren().childPadding(7).top(3).leftRel(0.5f)
                        .child(Text.lang("item.gtceu.circuit.integrated.gui").asWidget()).child(buttons));
    }
}
