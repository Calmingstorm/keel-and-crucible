package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.common.item.behavior.TapeBehaviour;

import com.tterrag.registrate.util.entry.ItemEntry;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public class GTItems {

    public static final ItemEntry<ComponentItem> BASIC_TAPE;

    static {
        REGISTRATE.creativeModeTab(GTCreativeModeTabs.ITEM);
        try {
            BASIC_TAPE = REGISTRATE.item("basic_tape", ComponentItem::new)
                    .lang("Tape")
                    .onRegister(item -> item.attachComponents(new TapeBehaviour()))
                    .register();
        } finally {
            REGISTRATE.resetCreativeModeTab();
        }
    }

    public static void init() {}
}
