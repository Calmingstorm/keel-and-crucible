package com.gregtechceu.gtceu.fabric.menu;

import com.gregtechceu.gtceu.fabric.GTFabric;

import net.minecraft.server.level.ServerPlayer;

import brachy.modularui.api.IUIHolder;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.ModularScreen;

/** A block entity that builds the same ModularUI panel on both logical sides. */
public interface FabricBlockMenuHost extends IUIHolder<PosGuiData> {

    /** Optional additional server-side access rule, checked at open and while the menu is active. */
    default boolean canUseMenu(ServerPlayer player) {
        return true;
    }

    @Override
    default ModularScreen createScreen(PosGuiData data, ModularPanel<?> mainPanel) {
        return new ModularScreen(GTFabric.MOD_ID, mainPanel);
    }
}
