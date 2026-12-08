package com.gregtechceu.gtceu.common.item;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/** The native Small Sodium Battery, limited to an LV discharge packet per call. */
public final class LvSodiumBatteryItem extends ComponentItem {

    public static final long CAPACITY = 80_000L;
    public static final long VOLTAGE = 32L;

    public LvSodiumBatteryItem(Properties properties) {
        super(properties);
    }

    public static boolean isBattery(ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() == GTItems.BATTERY_LV_SODIUM.get();
    }

    public static long getCharge(ItemStack stack) {
        if (!isBattery(stack)) return 0;
        var content = stack.get(GTDataComponents.ENERGY_CONTENT);
        // The shared component's override/mode flags cannot change this battery's limits.
        return content == null ? 0 : Math.clamp(content.charge(), 0, CAPACITY);
    }

    /**
     * Returns up to one LV packet. Simulations do not mutate the stack. Commit only on the logical server,
     * after the receiver has reserved room or otherwise guaranteed acceptance of the same amount.
     */
    public static long discharge(ItemStack stack, long requestedEu, boolean simulate) {
        if (requestedEu <= 0) return 0;
        long charge = getCharge(stack);
        long transferred = Math.min(charge, Math.min(requestedEu, VOLTAGE));
        if (!simulate && transferred > 0) {
            stack.set(GTDataComponents.ENERGY_CONTENT, new SimpleEnergyContent(CAPACITY, charge - transferred));
        }
        return transferred;
    }

    @Override
    public void fillItemCategory(CreativeModeTab category, NonNullList<ItemStack> items) {
        items.add(new ItemStack(this));
        var charged = new ItemStack(this);
        charged.set(GTDataComponents.ENERGY_CONTENT, new SimpleEnergyContent(CAPACITY, CAPACITY));
        items.add(charged);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        long charge = getCharge(stack);
        long seconds = charge / (20 * VOLTAGE);
        long maxSeconds = CAPACITY / (20 * VOLTAGE);
        boolean minutes = seconds > 60;
        var unit = Component.translatable(minutes ? "item.gtceu.battery.charge_unit.minute" :
                "item.gtceu.battery.charge_unit.second");
        var color = charge > CAPACITY / 2 ? ChatFormatting.GREEN :
                charge > CAPACITY * 3 / 10 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        tooltip.accept(Component.translatable("item.gtceu.battery.charge_detailed", charge, CAPACITY,
                Component.literal("LV").withStyle(ChatFormatting.GRAY),
                minutes ? seconds / 60 : seconds, minutes ? maxSeconds / 60 : maxSeconds, unit).withStyle(color));
        tooltip.accept(Component.translatable("item.gtceu.lv_sodium_battery.tooltip"));
    }
}
