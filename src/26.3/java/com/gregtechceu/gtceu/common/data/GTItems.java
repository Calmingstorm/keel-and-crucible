package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.client.model.runtimegen.LvSodiumBatteryModelGenerator;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;
import com.gregtechceu.gtceu.common.item.behavior.TapeBehaviour;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;

import com.tterrag.registrate.util.entry.ItemEntry;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public class GTItems {

    public static final ItemEntry<ComponentItem> BASIC_TAPE;
    public static final ItemEntry<LvSodiumBatteryItem> BATTERY_LV_SODIUM;

    static {
        REGISTRATE.creativeModeTab(GTCreativeModeTabs.ITEM);
        try {
            BASIC_TAPE = REGISTRATE.item("basic_tape", ComponentItem::new)
                    .lang("Tape")
                    .onRegister(item -> item.attachComponents(new TapeBehaviour()))
                    .register();
            BATTERY_LV_SODIUM = REGISTRATE.item("lv_sodium_battery", LvSodiumBatteryItem::new)
                    .properties(properties -> properties.stacksTo(1))
                    .lang("Small Sodium Battery")
                    .model(() -> (context, generator) -> LvSodiumBatteryModelGenerator.generate(generator, context.get()))
                    .tag(TagKey.create(Registries.ITEM, GTCEu.id("batteries/lv")))
                    .register();
            REGISTRATE.addRawLang("item.gtceu.battery.charge_detailed", "%s/%s EU§7 - Tier %s §7(%s/%s %s remaining§7)");
            REGISTRATE.addRawLang("item.gtceu.battery.charge_unit.minute", "minutes");
            REGISTRATE.addRawLang("item.gtceu.battery.charge_unit.second", "seconds");
            REGISTRATE.addRawLang("item.gtceu.lv_sodium_battery.tooltip", "§7Reusable Battery");
        } finally {
            REGISTRATE.resetCreativeModeTab();
        }
    }

    public static void init() {}
}
