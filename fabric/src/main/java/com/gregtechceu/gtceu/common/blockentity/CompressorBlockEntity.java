package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineBlockEntity;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.transfer.item.TransactionalItemStorage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Shared runtime for the one-input, one-output deterministic compressor recipe subset. */
public abstract class CompressorBlockEntity extends FabricMachineBlockEntity {

    private final TransactionalItemStorage inputs = new TransactionalItemStorage(1, slot -> 64, (slot, stack) -> true,
            side -> allowsItemInput(side) ? TransactionalItemStorage.SideAccess.INPUT :
                    TransactionalItemStorage.SideAccess.NONE, this::setChanged);
    private final TransactionalItemStorage outputs = new TransactionalItemStorage(1, slot -> 64, (slot, stack) -> true,
            side -> TransactionalItemStorage.SideAccess.OUTPUT, this::setChanged);
    private final Map<Direction, Storage<ItemVariant>> itemPorts = new EnumMap<>(Direction.class);
    private final Storage<ItemVariant> unsidedItems = itemPort(null);

    private @Nullable Job job;
    private int progress;
    private int failedPowerChecks;
    private int retryDelay;

    protected CompressorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        for (Direction side : Direction.values()) itemPorts.put(side, itemPort(side));
    }

    private Storage<ItemVariant> itemPort(@Nullable Direction side) {
        return new CombinedStorage<>(List.of(inputs.storageFor(side), outputs.storageFor(side)));
    }

    public Storage<ItemVariant> itemStorage(@Nullable Direction side) {
        return side == null ? unsidedItems : itemPorts.get(side);
    }

    protected boolean allowsItemInput(@Nullable Direction side) { return true; }

    public int getProgress() { return progress; }

    public final MachineDefinition definition() { return ((CompressorBlock) getBlockState().getBlock()).definition(); }

    protected final TransactionalItemStorage inputInventory() { return inputs; }

    protected final TransactionalItemStorage outputInventory() { return outputs; }

    protected final double progressFraction() {
        return job == null ? 0.0 : (double) progress / job.duration();
    }

    public List<ItemStack> heldItems() { return List.of(inputs.getStackInSlot(0), outputs.getStackInSlot(0)); }

    protected abstract boolean hasPower(int amount);

    protected abstract void consumePower(int amount);

    protected abstract int maxPowerCost();

    private @Nullable Job prepareJob(ItemStack output, int duration, EnergyStack cost) {
        var definition = definition();
        var modified = definition.recipeModifier().apply(definition, duration, cost);
        return modified == null ? null : new Job(output, modified.duration(), modified.costPerTick());
    }

    protected abstract String powerCostKey();

    protected abstract String failedPowerChecksKey();

    protected boolean canStart(ServerLevel level, BlockPos pos, BlockState state) { return true; }

    protected void onCompleted(ServerLevel level, BlockPos pos, BlockState state) {}

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        if (job != null) {
            work();
            if (progress >= job.duration() && insertOutput(job.output(), true)) {
                job = null;
                progress = failedPowerChecks = retryDelay = 0;
                setChanged();
                onCompleted(server, pos, state);
            }
        } else if ((server.getGameTime() + pos.asLong()) % 5 == 0 && canStart(server, pos, state)) {
            start(server);
        }
        if (state.getValue(CompressorBlock.ACTIVE) != (job != null)) {
            server.setBlock(pos, state.setValue(CompressorBlock.ACTIVE, job != null), Block.UPDATE_CLIENTS);
        }
    }

    private void start(ServerLevel level) {
        ItemStack input = inputs.getStackInSlot(0);
        if (input.isEmpty() || !hasPower(1)) return;
        // Read the current RecipeManager: no stale list to invalidate on datapack reload.
        for (var holder : level.getRecipeManager().getAllRecipesFor(definition().recipeType())) {
            Match match = match(holder.value(), input);
            if (match == null || !hasPower(match.job().costPerTick()) || !insertOutput(match.job().output(), false)) {
                continue;
            }
            try (Transaction tx = Transaction.openOuter()) {
                if (inputs.extract(ItemVariant.of(input), match.inputCount(), tx) != match.inputCount()) continue;
                tx.commit();
            }
            job = match.job();
            setChanged();
            return;
        }
    }

    private void work() {
        if (progress >= job.duration()) return; // Completed processing; no more power while output is blocked.
        if (retryDelay > 0) {
            retryDelay--;
            setChanged();
            return;
        }
        int cost = job.costPerTick();
        if (!hasPower(cost)) {
            failedPowerChecks = Math.min(5, failedPowerChecks + 1);
            retryDelay = failedPowerChecks * 60;
            if (progress > 0) progress = 1; // Native waiting regression.
        } else {
            consumePower(cost);
            progress++;
        }
        setChanged();
    }

    private boolean insertOutput(ItemStack stack, boolean commit) {
        try (Transaction tx = Transaction.openOuter()) {
            if (outputs.insert(ItemVariant.of(stack), stack.getCount(), tx) != stack.getCount()) return false;
            if (commit) tx.commit();
            return true;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("ImportItems", inputs.serializeNBT(registries));
        tag.put("ExportItems", outputs.serializeNBT(registries));
        if (job != null) {
            CompoundTag saved = new CompoundTag();
            saved.put("Output", job.output().save(registries));
            saved.putInt("Duration", job.duration());
            saved.putInt(powerCostKey(), job.costPerTick());
            saved.putInt("Progress", progress);
            saved.putInt(failedPowerChecksKey(), failedPowerChecks);
            saved.putInt("RetryDelay", retryDelay);
            tag.put("Job", saved);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inputs.deserializeNBT(registries, tag.getCompound("ImportItems"));
        outputs.deserializeNBT(registries, tag.getCompound("ExportItems"));
        job = null;
        progress = failedPowerChecks = retryDelay = 0;
        CompoundTag saved = tag.getCompound("Job");
        ItemStack output = ItemStack.parseOptional(registries, saved.getCompound("Output"));
        int duration = saved.getInt("Duration");
        int rate = saved.getInt(powerCostKey());
        if (!output.isEmpty() && output.getCount() <= output.getMaxStackSize() && duration > 0 &&
                rate > 0 && rate <= maxPowerCost()) {
            job = new Job(output, duration, rate);
            progress = Math.clamp(saved.getInt("Progress"), 0, duration);
            failedPowerChecks = Math.clamp(saved.getInt(failedPowerChecksKey()), 0, 5);
            retryDelay = Math.clamp(saved.getInt("RetryDelay"), 0, 300);
        }
    }

    protected record Job(ItemStack output, int duration, int costPerTick) {}

    private record Match(int inputCount, Job job) {}

    private static boolean guaranteed(List<Content> contents) {
        return contents.size() == 1 && contents.getFirst().chance() > 0 &&
                contents.getFirst().chance() >= contents.getFirst().maxChance();
    }

    /** Fail closed on recipe features outside this slice instead of silently skipping costs or predicates. */
    private @Nullable Match match(GTRecipe recipe, ItemStack input) {
        var item = FabricRecipeRegistries.ITEM.get();
        var energy = FabricRecipeRegistries.EU.get();
        var in = recipe.getInputContents(item);
        var out = recipe.getOutputContents(item);
        var tick = recipe.getTickInputContents(energy);
        if (recipe.inputs.size() != 1 || recipe.outputs.size() != 1 || recipe.tickInputs.size() != 1 ||
                !recipe.tickOutputs.isEmpty() || !recipe.conditions.isEmpty() ||
                recipe.parallels != 1 || recipe.subtickParallels != 1 || recipe.batchParallels != 1 ||
                !guaranteed(in) || !guaranteed(out) || !guaranteed(tick) || recipe.duration <= 0) return null;
        var ingredient = item.of(in.getFirst().content());
        if (!ingredient.test(input)) return null;
        SizedItemIngredient result = item.of(out.getFirst().content());
        ItemStack[] stacks = result.getItems();
        if (stacks.length != 1 || stacks[0].isEmpty() || stacks[0].getCount() > stacks[0].getMaxStackSize()) return null;
        Job prepared = prepareJob(stacks[0], recipe.duration, energy.of(tick.getFirst().content()));
        return prepared == null ? null : new Match(ingredient.count(), prepared);
    }
}
