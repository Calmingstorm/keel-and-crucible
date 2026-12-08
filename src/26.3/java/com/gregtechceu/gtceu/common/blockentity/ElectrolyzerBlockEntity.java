package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.common.block.ElectrolyzerBlock;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Placed LV machine with a native, battery-fed recipe EU buffer. */
public final class ElectrolyzerBlockEntity extends BlockEntity {

    // Pinned main's WorkableTieredMachine LV receiver: one 32 EU packet and 64 packets of storage.
    public static final long EU_CAPACITY = 64 * LvSodiumBatteryItem.VOLTAGE;

    private ItemStack battery = ItemStack.EMPTY;
    private long storedEu;

    public ElectrolyzerBlockEntity(BlockPos pos, BlockState state) {
        super(GTMachines.LV_ELECTROLYZER_ENTITY.get(), pos, state);
    }

    public MachineDefinition getDefinition() {
        return ((ElectrolyzerBlock) getBlockState().getBlock()).getDefinition();
    }

    public long getStoredEu() {
        return storedEu;
    }

    public ItemStack getBattery() {
        return battery.copy();
    }

    /** Takes the held stack, even in creative, so one charged stack remains one charged stack. */
    public boolean installBattery(ItemStack held) {
        if (!isLiveOnServer() || !battery.isEmpty() || !LvSodiumBatteryItem.isBattery(held)) return false;
        battery = held.split(1);
        setChanged();
        return true;
    }

    public ItemStack removeBattery() {
        if (!isLiveOnServer() || battery.isEmpty()) return ItemStack.EMPTY;
        ItemStack removed = battery;
        battery = ItemStack.EMPTY;
        setChanged();
        return removed;
    }

    /** Recipe-facing, server-only debit. Never pays a partial tick. */
    public boolean consumeEu(long amount) {
        if (!isLiveOnServer() || amount <= 0 || amount > storedEu) return false;
        storedEu -= amount;
        setChanged();
        return true;
    }

    private boolean isLiveOnServer() {
        return level instanceof ServerLevel && !isRemoved();
    }

    public static void serverTicker(Level level, BlockPos pos, BlockState state, ElectrolyzerBlockEntity machine) {
        if (!machine.isLiveOnServer()) return;
        // Main BatterySlotTrait discharges at <= 33%, not on every tick with spare room.
        if (machine.storedEu * 100 > EU_CAPACITY * 33) return;
        long transferred = LvSodiumBatteryItem.discharge(machine.battery, EU_CAPACITY - machine.storedEu, false);
        if (transferred > 0) {
            machine.storedEu += transferred;
            machine.setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!battery.isEmpty()) output.store("battery", ItemStack.CODEC, battery);
        output.putLong("stored_eu", storedEu);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ItemStack loaded = input.read("battery", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        battery = LvSodiumBatteryItem.isBattery(loaded) ? loaded : ItemStack.EMPTY;
        storedEu = Math.clamp(input.getLongOr("stored_eu", 0), 0, EU_CAPACITY);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel server && !battery.isEmpty()) {
            ItemStack dropped = battery;
            battery = ItemStack.EMPTY;
            Containers.dropItemStack(server, pos.getX(), pos.getY(), pos.getZ(), dropped);
        }
    }
}
