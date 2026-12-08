package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.Work;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.registry.registrate.builder.MachineBuilder.Bindings;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.common.data.GTDamageTypes;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.menu.FabricBlockMenuHost;
import com.gregtechceu.gtceu.fabric.menu.SteamCompressorPanel;
import com.gregtechceu.gtceu.fabric.menu.TransactionalMenuSlot;
import com.gregtechceu.gtceu.fabric.transfer.TraitStorage;
import com.gregtechceu.gtceu.fabric.transfer.compat.IFluidHandler.FluidAction;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

import brachy.modularui.fabric.storage.IItemHandlerModifiable;
import brachy.modularui.fabric.storage.ItemStackHandler;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.DoubleSyncValue;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** Low-pressure steam power and venting for the shared compressor runtime. */
public final class SteamCompressorBlockEntity extends CompressorBlockEntity implements FabricBlockMenuHost {

    private static final int TANK_CAPACITY_MB = 16_000;
    private static final int MAX_RECIPE_VOLTAGE = 32;
    private static final TagKey<Fluid> STEAM = TagKey.create(Registries.FLUID,
            ResourceLocation.fromNamespaceAndPath("c", "steam"));

    private final CustomFluidTank steam = new CustomFluidTank(TANK_CAPACITY_MB);
    private final NotifiableFluidTank steamTrait = new NotifiableFluidTank(List.of(steam), IO.IN);
    private final TraitStorage steamPort = new TraitStorage(steamTrait);

    private boolean needsVenting;

    public SteamCompressorBlockEntity(Bindings<SteamCompressorBlockEntity> bindings, BlockPos pos, BlockState state) {
        super(bindings.entityType(), pos, state);
        steamTrait.setFilter(stack -> stack.getFluid().is(STEAM));
        steamTrait.addChangedListener(this::setChanged);
    }

    public Storage<FluidVariant> steamStorage() { return steamPort; }

    @Override
    public ModularPanel<?> buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        // Vanilla slot updates and client predictions use menu-local storage, not the client world BE.
        boolean client = data.getLevel().isClientSide;
        IItemHandlerModifiable input = client ? new ItemStackHandler(1) : new TransactionalMenuSlot(inputInventory(), 0, true);
        IItemHandlerModifiable output = client ? new ItemStackHandler(1) : new TransactionalMenuSlot(outputInventory(), 0, false);
        return SteamCompressorPanel.build(definition().id(), getBlockState().getBlock().getName(), syncManager,
                input, output, new DoubleSyncValue(this::progressFraction),
                new IntSyncValue(steam::getFluidAmount), TANK_CAPACITY_MB);
    }

    public boolean needsVenting() { return needsVenting; }

    @Override
    protected boolean hasPower(int amount) {
        var stack = steam.getFluid();
        return stack.getAmount() >= amount && stack.getFluid().is(STEAM);
    }

    @Override
    protected void consumePower(int amount) { steam.drain(amount, FluidAction.EXECUTE); }

    @Override
    protected int maxPowerCost() { return TANK_CAPACITY_MB; }

    public static @Nullable Work recipeModifier(MachineDefinition definition, int duration, EnergyStack cost) {
        // LP converts one mB per recipe EU. EU is recipe data here, not a machine capability.
        if (duration > Integer.MAX_VALUE / 2 || cost.voltage() < 1 || cost.voltage() > MAX_RECIPE_VOLTAGE ||
                cost.amperage() < 1 || cost.amperage() > TANK_CAPACITY_MB / cost.voltage()) return null;
        return new Work(duration * 2, (int) cost.getTotalEU());
    }

    @Override
    protected String powerCostKey() { return "SteamPerTick"; }

    @Override
    protected String failedPowerChecksKey() { return "FailedSteamChecks"; }

    @Override
    protected boolean canStart(ServerLevel level, BlockPos pos, BlockState state) {
        return checkVenting(level, pos, state);
    }

    @Override
    protected void onCompleted(ServerLevel level, BlockPos pos, BlockState state) {
        needsVenting = true;
        checkVenting(level, pos, state);
    }

    private boolean checkVenting(ServerLevel level, BlockPos pos, BlockState state) {
        if (!needsVenting) return true;
        Direction vent = Objects.requireNonNull(definition().render().vent())
                .resolve(((CompressorBlock) state.getBlock()).front(state));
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
        double y = pos.getY() + 0.5 + vent.getStepY() * 0.6;
        double z = pos.getZ() + 0.5 + vent.getStepZ() * 0.6;
        level.sendParticles(ParticleTypes.CLOUD, x, y, z, 7 + level.random.nextInt(3),
                vent.getStepX() / 2.0, vent.getStepY() / 2.0, vent.getStepZ() / 2.0, 0.1);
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
        tag.put("SteamTank", steam.serializeNBT(registries));
        tag.putBoolean("NeedsVenting", needsVenting);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        steam.deserializeNBT(registries, tag.getCompound("SteamTank"));
        needsVenting = tag.getBoolean("NeedsVenting");
    }
}
