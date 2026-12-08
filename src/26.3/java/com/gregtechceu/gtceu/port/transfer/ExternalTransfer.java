package com.gregtechceu.gtceu.port.transfer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Native 26.3 capability lookup and conservative, transactional external moves. Server thread only. */
public final class ExternalTransfer {
    private ExternalTransfer() {}

    /** Requery for each action; do not retain the resolved capability after invalidation or an item swap. */
    public record Endpoint<H>(Object storageIdentity, Supplier<@Nullable H> lookup) {
        public Endpoint {
            Objects.requireNonNull(storageIdentity);
            Objects.requireNonNull(lookup);
        }

        public @Nullable H get() { return lookup.get(); }
    }

    // The face is deliberately not in the identity: two faces of one block cannot transfer to each other.
    private record Position(ServerLevel level, BlockPos pos) {}

    public static Endpoint<ResourceHandler<ItemResource>> items(ServerLevel level, BlockPos target,
                                                               Direction receivingFace, BooleanSupplier ownerValid) {
        return cached(Capabilities.Item.BLOCK, level, target, receivingFace, ownerValid);
    }

    public static Endpoint<ResourceHandler<FluidResource>> fluids(ServerLevel level, BlockPos target,
                                                                 Direction receivingFace, BooleanSupplier ownerValid) {
        return cached(Capabilities.Fluid.BLOCK, level, target, receivingFace, ownerValid);
    }

    public static Endpoint<EnergyHandler> energy(ServerLevel level, BlockPos target, Direction receivingFace,
                                                  BooleanSupplier ownerValid) {
        return cached(Capabilities.Energy.BLOCK, level, target, receivingFace, ownerValid);
    }

    private static <H> Endpoint<H> cached(BlockCapability<H, @Nullable Direction> capability, ServerLevel level,
                                          BlockPos target, Direction receivingFace, BooleanSupplier ownerValid) {
        BlockPos pos = target.immutable();
        var cache = BlockCapabilityCache.create(capability, level, pos, Objects.requireNonNull(receivingFace),
                ownerValid, () -> {});
        // The NeoForge cache never forces a chunk load. Providers changing their sided exposure
        // or handler identity must call Level.invalidateCapabilities at that position.
        return new Endpoint<>(new Position(level, pos), () -> ownerValid.getAsBoolean() ? cache.getCapability() : null);
    }

    public static <R extends Resource> int move(Endpoint<ResourceHandler<R>> source, Endpoint<ResourceHandler<R>> target,
                                                int max, TransactionContext parent) {
        TransferPreconditions.checkNonNegative(max);
        if (max == 0 || source.storageIdentity().equals(target.storageIdentity())) return 0;
        var from = source.get();
        var to = target.get();
        if (from == null || to == null || from == to) return 0;
        return ResourceHandlerUtil.move(from, to, resource -> true, max, parent);
    }

    public static int moveEnergy(Endpoint<EnergyHandler> source, Endpoint<EnergyHandler> target, int max,
                                 TransactionContext parent) {
        TransferPreconditions.checkNonNegative(max);
        if (max == 0 || source.storageIdentity().equals(target.storageIdentity())) return 0;
        var from = source.get();
        var to = target.get();
        if (from == null || to == null || from == to) return 0;
        return EnergyHandlerUtil.move(from, to, max, parent);
    }

    /** Expose no converter capability while disabled, even when the backing storage still exists. */
    public static @Nullable EnergyHandler converterEnergy(EnergyHandler guarded, BooleanSupplier enabled) {
        return enabled.getAsBoolean() ? guarded : null;
    }

    /** Fence a handle already issued to another mod; ordinary FE handlers must not use this converter switch. */
    public static EnergyHandler guardedEnergy(EnergyHandler delegate, BooleanSupplier enabled) {
        return new EnergyHandler() {
            @Override
            public long getAmountAsLong() { return enabled.getAsBoolean() ? delegate.getAmountAsLong() : 0; }

            @Override
            public long getCapacityAsLong() { return enabled.getAsBoolean() ? delegate.getCapacityAsLong() : 0; }

            @Override
            public int insert(int amount, TransactionContext transaction) {
                TransferPreconditions.checkNonNegative(amount);
                return enabled.getAsBoolean() ? delegate.insert(amount, transaction) : 0;
            }

            @Override
            public int extract(int amount, TransactionContext transaction) {
                TransferPreconditions.checkNonNegative(amount);
                return enabled.getAsBoolean() ? delegate.extract(amount, transaction) : 0;
            }
        };
    }
}
