package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.common.block.SteamCompressorBlock;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTDamageTypes;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricSteamCompressor;
import com.gregtechceu.gtceu.fabric.transfer.TraitStorage;
import com.gregtechceu.gtceu.fabric.transfer.compat.IFluidHandler.FluidAction;
import com.gregtechceu.gtceu.fabric.transfer.item.TransactionalItemStorage;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The LP SimpleSteamMachine rules for a one-input, one-output deterministic compressor. */
public final class SteamCompressorBlockEntity extends BlockEntity {

    private static final int TANK_CAPACITY_MB = 16_000;
    private static final int MAX_RECIPE_VOLTAGE = 32;
    private static final TagKey<net.minecraft.world.level.material.Fluid> STEAM = TagKey.create(Registries.FLUID,
            ResourceLocation.fromNamespaceAndPath("c", "steam"));

    private final TransactionalItemStorage inputs = itemSlot(TransactionalItemStorage.SideAccess.INPUT);
    private final TransactionalItemStorage outputs = itemSlot(TransactionalItemStorage.SideAccess.OUTPUT);
    private final Storage<ItemVariant> itemPort = new CombinedStorage<>(List.of(inputs.storageFor(null), outputs.storageFor(null)));
    private final CustomFluidTank steam = new CustomFluidTank(TANK_CAPACITY_MB);
    private final NotifiableFluidTank steamTrait = new NotifiableFluidTank(List.of(steam), IO.IN);
    private final TraitStorage steamPort = new TraitStorage(steamTrait);

    private @Nullable Job job;
    private int progress;
    private int failedSteamChecks;
    private int retryDelay;
    private boolean needsVenting;

    public SteamCompressorBlockEntity(BlockPos pos, BlockState state) {
        super(FabricSteamCompressor.TYPE.get(), pos, state);
        steamTrait.setFilter(stack -> stack.getFluid().is(STEAM));
        steamTrait.addChangedListener(this::setChanged);
    }

    private TransactionalItemStorage itemSlot(TransactionalItemStorage.SideAccess access) {
        return new TransactionalItemStorage(1, slot -> 64, (slot, stack) -> true,
                side -> access, this::setChanged);
    }

    /** Like native: every face exposes the import and export slots, with opposite IO policies. */
    public Storage<ItemVariant> itemStorage(@Nullable Direction side) { return itemPort; }

    public Storage<FluidVariant> steamStorage() { return steamPort; }

    public int getProgress() { return progress; }

    public boolean needsVenting() { return needsVenting; }

    public List<ItemStack> heldItems() { return List.of(inputs.getStackInSlot(0), outputs.getStackInSlot(0)); }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return;
        if (job != null) {
            work();
            if (progress >= job.duration() && insertOutput(job.output(), true)) {
                job = null;
                progress = failedSteamChecks = retryDelay = 0;
                needsVenting = true;
                setChanged();
                checkVenting(server, pos, state);
            }
        } else if ((server.getGameTime() + pos.asLong()) % 5 == 0 && checkVenting(server, pos, state)) {
            start(server);
        }
        if (state.getValue(SteamCompressorBlock.ACTIVE) != (job != null)) {
            server.setBlock(pos, state.setValue(SteamCompressorBlock.ACTIVE, job != null), Block.UPDATE_CLIENTS);
        }
    }

    private void start(ServerLevel level) {
        ItemStack input = inputs.getStackInSlot(0);
        if (input.isEmpty() || steam.getFluidAmount() == 0) return;
        // Read the current RecipeManager: no stale list to invalidate on datapack reload.
        for (var holder : level.getRecipeManager().getAllRecipesFor(GTRecipeTypes.COMPRESSOR_RECIPES.get())) {
            Match match = Match.of(holder.value(), input);
            if (match == null || !hasSteam(match.job().steamPerTick()) || !insertOutput(match.job().output(), false)) {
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

    private boolean hasSteam(int amount) {
        var stack = steam.getFluid();
        return stack.getAmount() >= amount && stack.getFluid().is(STEAM);
    }

    private void work() {
        if (progress >= job.duration()) return; // Completed processing; no more steam while output is blocked.
        if (retryDelay > 0) {
            retryDelay--;
            return;
        }
        int cost = job.steamPerTick();
        if (!hasSteam(cost)) {
            failedSteamChecks = Math.min(5, failedSteamChecks + 1);
            retryDelay = failedSteamChecks * 60;
            if (progress > 0) progress = 1; // SimpleSteamMachine's native waiting regression.
        } else {
            steam.drain(cost, FluidAction.EXECUTE);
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

    private boolean checkVenting(ServerLevel level, BlockPos pos, BlockState state) {
        if (!needsVenting) return true;
        Direction vent = state.getValue(SteamCompressorBlock.FACING).getOpposite();
        BlockPos exhaust = pos.relative(vent);
        BlockState obstacle = level.getBlockState(exhaust);
        if (obstacle.canOcclude() || Shapes.blockOccudes(obstacle.getCollisionShape(level, exhaust), Shapes.block(),
                vent.getOpposite())) {
            if (obstacle.is(Blocks.SNOW_BLOCK)) {
                level.setBlock(exhaust, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 7),
                        Block.UPDATE_ALL_IMMEDIATE);
            } else if (obstacle.is(Blocks.SNOW)) {
                int layers = obstacle.getValue(SnowLayerBlock.LAYERS);
                if (layers == 1) level.destroyBlock(exhaust, false);
                else level.setBlock(exhaust, obstacle.setValue(SnowLayerBlock.LAYERS, layers - 1), Block.UPDATE_ALL_IMMEDIATE);
            } else {
                return false;
            }
        }
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(exhaust),
                e -> !(e instanceof Player player) || !player.isSpectator() && !player.isCreative())) {
            entity.hurt(level.damageSources().source(GTDamageTypes.HEAT), 6);
        }
        double x = pos.getX() + 0.5 + vent.getStepX() * 0.6;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5 + vent.getStepZ() * 0.6;
        level.sendParticles(ParticleTypes.CLOUD, x, y, z, 7 + level.random.nextInt(3),
                vent.getStepX() / 2.0, 0, vent.getStepZ() / 2.0, 0.1);
        if (ConfigHolder.INSTANCE.machines.machineSounds) {
            level.playSound(null, x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
        }
        needsVenting = false;
        setChanged();
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("ImportItems", inputs.serializeNBT(registries));
        tag.put("ExportItems", outputs.serializeNBT(registries));
        tag.put("SteamTank", steam.serializeNBT(registries));
        tag.putBoolean("NeedsVenting", needsVenting);
        if (job != null) {
            CompoundTag saved = new CompoundTag();
            saved.put("Output", job.output().save(registries));
            saved.putInt("Duration", job.duration());
            saved.putInt("SteamPerTick", job.steamPerTick());
            saved.putInt("Progress", progress);
            saved.putInt("FailedSteamChecks", failedSteamChecks);
            saved.putInt("RetryDelay", retryDelay);
            tag.put("Job", saved);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inputs.deserializeNBT(registries, tag.getCompound("ImportItems"));
        outputs.deserializeNBT(registries, tag.getCompound("ExportItems"));
        steam.deserializeNBT(registries, tag.getCompound("SteamTank"));
        needsVenting = tag.getBoolean("NeedsVenting");
        job = null;
        progress = failedSteamChecks = retryDelay = 0;
        CompoundTag saved = tag.getCompound("Job");
        ItemStack output = ItemStack.parseOptional(registries, saved.getCompound("Output"));
        int duration = saved.getInt("Duration");
        int rate = saved.getInt("SteamPerTick");
        if (!output.isEmpty() && output.getCount() <= output.getMaxStackSize() && duration > 0 &&
                rate > 0 && rate <= TANK_CAPACITY_MB) {
            job = new Job(output, duration, rate);
            progress = Math.clamp(saved.getInt("Progress"), 0, duration);
            failedSteamChecks = Math.clamp(saved.getInt("FailedSteamChecks"), 0, 5);
            retryDelay = Math.clamp(saved.getInt("RetryDelay"), 0, 300);
        }
    }

    private record Job(ItemStack output, int duration, int steamPerTick) {}

    /** Fail closed on recipe features outside this slice instead of silently skipping costs or predicates. */
    private record Match(int inputCount, Job job) {

        private static boolean guaranteed(List<Content> contents) {
            return contents.size() == 1 && contents.getFirst().chance() > 0 &&
                    contents.getFirst().chance() >= contents.getFirst().maxChance();
        }

        static @Nullable Match of(GTRecipe recipe, ItemStack input) {
            var item = FabricRecipeRegistries.ITEM.get();
            var energy = FabricRecipeRegistries.EU.get();
            var in = recipe.getInputContents(item);
            var out = recipe.getOutputContents(item);
            var tick = recipe.getTickInputContents(energy);
            if (recipe.inputs.size() != 1 || recipe.outputs.size() != 1 || recipe.tickInputs.size() != 1 ||
                    !recipe.tickOutputs.isEmpty() || !recipe.conditions.isEmpty() ||
                    recipe.parallels != 1 || recipe.subtickParallels != 1 || recipe.batchParallels != 1 ||
                    !guaranteed(in) || !guaranteed(out) || !guaranteed(tick) ||
                    recipe.duration <= 0 || recipe.duration > Integer.MAX_VALUE / 2) return null;
            var ingredient = item.of(in.getFirst().content());
            if (!ingredient.test(input)) return null;
            SizedItemIngredient result = item.of(out.getFirst().content());
            ItemStack[] stacks = result.getItems();
            if (stacks.length != 1 || stacks[0].isEmpty() || stacks[0].getCount() > stacks[0].getMaxStackSize()) return null;
            EnergyStack cost = energy.of(tick.getFirst().content());
            // LP converts one mB per recipe EU. EU is recipe data here, not a machine capability.
            if (cost.voltage() < 1 || cost.voltage() > MAX_RECIPE_VOLTAGE || cost.amperage() < 1 ||
                    cost.amperage() > TANK_CAPACITY_MB / cost.voltage()) return null;
            return new Match(ingredient.count(), new Job(stacks[0], recipe.duration * 2, (int) cost.getTotalEU()));
        }
    }
}
