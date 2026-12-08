package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MachineRecipeStatus;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.block.ElectrolyzerBlock;
import com.gregtechceu.gtceu.common.blockentity.ElectrolyzerRecipe.Plan;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/** Placed LV machine with a battery-fed, single-item execution preview. */
public final class ElectrolyzerBlockEntity extends BlockEntity {

    // Pinned main's WorkableTieredMachine LV receiver: one 32 EU packet and 64 packets of storage.
    public static final long EU_CAPACITY = 64 * LvSodiumBatteryItem.VOLTAGE;
    private static final int INPUT = 0;
    private static final int OUTPUT = 1;
    private static final int MAX_POWER_RETRIES = 5;
    private static final int POWER_RETRY_TICKS = 60;

    private ItemStack battery = ItemStack.EMPTY;
    private long storedEu;
    private final RecipeItems items = new RecipeItems();
    private final ResourceHandler<ItemResource> itemAccess = new RecipeItemAccess();

    private @Nullable Plan job;
    private int progress;
    private int powerRetries;
    private int retryDelay;
    private @Nullable RecipeHolder<GTRecipe> lastRecipe;
    private long lastGeneration;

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

    /** One insert-only slot and one extract-only slot. The battery is not exposed here. */
    public @Nullable ResourceHandler<ItemResource> recipeItems(@Nullable Direction side) {
        return isLiveOnServer() ? itemAccess : null;
    }

    public boolean hasRecipe() {
        return job != null;
    }

    public int getProgress() {
        return progress;
    }

    /** Aborts uncompleted work without returning the consumed setup ingredient or spent EU. */
    public void interruptRecipe() {
        if (!isLiveOnServer() || job == null || progress >= job.duration()) return;
        clearJob();
        setChanged();
        setStatus(MachineRecipeStatus.IDLE);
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
        if (!isLiveOnServer() || !debitEu(amount)) return false;
        setChanged();
        return true;
    }

    private boolean debitEu(long amount) {
        if (amount <= 0 || amount > storedEu) return false;
        storedEu -= amount;
        return true;
    }

    private boolean isLiveOnServer() {
        return level instanceof ServerLevel && !isRemoved();
    }

    public static void serverTicker(Level level, BlockPos pos, BlockState state, ElectrolyzerBlockEntity machine) {
        if (!(level instanceof ServerLevel server) || !machine.isLiveOnServer()) return;
        machine.chargeBuffer();
        machine.tickRecipe(server);
    }

    private void chargeBuffer() {
        // Main BatterySlotTrait discharges at <= 33%, not on every tick with spare room.
        if (storedEu * 100 > EU_CAPACITY * 33) return;
        long transferred = LvSodiumBatteryItem.discharge(battery, EU_CAPACITY - storedEu, false);
        if (transferred > 0) {
            storedEu += transferred;
            setChanged();
        }
    }

    private void tickRecipe(ServerLevel server) {
        if (job == null) {
            if (!items.stack(INPUT).isEmpty() && storedEu > 0) {
                GTRecipeSnapshot.current(server.getServer()).ifPresent(this::findRecipe);
            }
            if (job == null) setStatus(MachineRecipeStatus.IDLE);
            return;
        }
        if (retryDelay > 0) {
            retryDelay--;
            setChanged();
            setStatus(MachineRecipeStatus.WAITING);
            return;
        }
        if (progress < job.duration()) {
            if (!debitEu(job.euPerTick())) {
                powerRetries = Math.min(powerRetries + 1, MAX_POWER_RETRIES);
                retryDelay = powerRetries * POWER_RETRY_TICKS;
                // Main's single-block defaults: regress to one, never auto-suspend.
                if (progress > 0) progress = 1;
                setChanged();
                setStatus(MachineRecipeStatus.WAITING);
                return;
            }
            progress++;
        }
        if (progress == job.duration()) {
            var result = job.output();
            if (!canFitOutput(result)) {
                // Fully paid. Keep the complete result until there is room; don't debit again.
                setChanged();
                setStatus(MachineRecipeStatus.WAITING);
                return;
            }
            items.put(OUTPUT, result.copyWithCount(items.stack(OUTPUT).getCount() + result.getCount()));
            clearJob();
            // Main rechecks the same recipe at completion, without paying its first work tick yet.
            if (lastRecipe != null) {
                GTRecipeSnapshot.current(server.getServer()).filter(snapshot -> snapshot.generation() == lastGeneration)
                        .ifPresent(snapshot -> tryStart(lastRecipe, snapshot.generation()));
            }
        }
        setChanged();
        setStatus(job != null ? MachineRecipeStatus.WORKING : MachineRecipeStatus.IDLE);
    }

    private void findRecipe(GTRecipeSnapshot snapshot) {
        if (lastGeneration != snapshot.generation()) lastRecipe = null;
        if (lastRecipe != null && tryStart(lastRecipe, snapshot.generation())) return;
        for (var candidate : snapshot.lookup().registered(getDefinition().recipeType())) {
            if (candidate != lastRecipe && tryStart(candidate, snapshot.generation())) return;
        }
    }

    private boolean tryStart(RecipeHolder<GTRecipe> holder, long generation) {
        var recipe = ElectrolyzerRecipe.from(holder.id().identifier(), holder.value());
        if (recipe == null || storedEu < recipe.plan().euPerTick() || !recipe.input().test(items.stack(INPUT))
                || !canFitOutput(recipe.plan().output())) return false;
        ItemStack input = items.stack(INPUT);
        items.put(INPUT, input.copyWithCount(input.getCount() - recipe.input().count()));
        job = recipe.plan();
        lastRecipe = holder;
        lastGeneration = generation;
        setStatus(MachineRecipeStatus.WORKING);
        setChanged();
        return true;
    }

    private boolean canFitOutput(ItemStack result) {
        var output = items.stack(OUTPUT);
        return (output.isEmpty() || ItemStack.isSameItemSameComponents(output, result))
                && output.getCount() <= result.getMaxStackSize() - result.getCount();
    }

    private void clearJob() {
        job = null;
        progress = powerRetries = retryDelay = 0;
    }

    private void setStatus(MachineRecipeStatus status) {
        var state = getBlockState();
        if (level != null && state.getValue(MachineRecipeStatus.PROPERTY) != status) {
            level.setBlock(worldPosition, state.setValue(MachineRecipeStatus.PROPERTY, status), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!battery.isEmpty()) output.store("battery", ItemStack.CODEC, battery);
        output.putLong("stored_eu", storedEu);
        if (!items.stack(INPUT).isEmpty()) output.store("recipe_input", ItemStack.CODEC, items.stack(INPUT));
        if (!items.stack(OUTPUT).isEmpty()) output.store("recipe_output", ItemStack.CODEC, items.stack(OUTPUT));
        if (job != null) {
            var saved = output.child("recipe_job");
            saved.store("plan", Plan.CODEC, job);
            saved.putInt("progress", progress);
            saved.putInt("power_retries", powerRetries);
            saved.putInt("retry_delay", retryDelay);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ItemStack loaded = input.read("battery", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        battery = LvSodiumBatteryItem.isBattery(loaded) ? loaded : ItemStack.EMPTY;
        storedEu = Math.clamp(input.getLongOr("stored_eu", 0), 0, EU_CAPACITY);
        items.put(INPUT, input.read("recipe_input", ItemStack.CODEC).orElse(ItemStack.EMPTY));
        items.put(OUTPUT, input.read("recipe_output", ItemStack.CODEC).orElse(ItemStack.EMPTY));
        var saved = input.childOrEmpty("recipe_job");
        job = saved.read("plan", Plan.CODEC).orElse(null);
        progress = saved.getIntOr("progress", -1);
        if (job == null || progress < 0 || progress > job.duration()) {
            job = null;
            progress = 0;
        }
        powerRetries = job == null ? 0 : Math.clamp(saved.getIntOr("power_retries", 0), 0, MAX_POWER_RETRIES);
        retryDelay = job == null || progress == job.duration() ? 0 :
                Math.clamp(saved.getIntOr("retry_delay", 0), 0, powerRetries * POWER_RETRY_TICKS);
        lastRecipe = null;
        lastGeneration = 0;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel server) {
            ItemStack dropped = battery;
            battery = ItemStack.EMPTY;
            var input = items.take(INPUT);
            var output = items.take(OUTPUT);
            var pending = job != null && progress == job.duration() ? job.output() : ItemStack.EMPTY;
            clearJob();
            for (var stack : new ItemStack[] { dropped, input, output, pending }) {
                if (!stack.isEmpty()) Containers.dropItemStack(server, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
    }

    private final class RecipeItems extends ItemStacksResourceHandler {

        private RecipeItems() {
            super(2);
        }

        private ItemStack stack(int index) {
            return stacks.get(index);
        }

        private void put(int index, ItemStack stack) {
            stacks.set(index, stack);
        }

        private ItemStack take(int index) {
            return stacks.set(index, ItemStack.EMPTY);
        }

        @Override
        protected void onContentsChanged(int index, ItemStack previousContents) {
            setChanged();
        }
    }

    /** Do not expose the backing handler's direct mutation methods as a capability. */
    private final class RecipeItemAccess implements ResourceHandler<ItemResource> {

        @Override
        public int size() {
            return items.size();
        }

        @Override
        public ItemResource getResource(int index) {
            return items.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            return items.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            return items.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            Objects.checkIndex(index, size());
            return index == INPUT && items.isValid(index, resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, size());
            return index == INPUT && isLiveOnServer() ? items.insert(index, resource, amount, transaction) : 0;
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, size());
            return index == OUTPUT && isLiveOnServer() ? items.extract(index, resource, amount, transaction) : 0;
        }
    }
}
