package com.gregtechceu.gtceu.fabric.transfer;

import com.gregtechceu.gtceu.fabric.transfer.item.TransactionalItemStorage;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import java.util.Objects;
import java.util.function.Predicate;

/** K&C-owned replacement for pushing/pulling through legacy adjacent handlers. Server-thread only. */
public final class AdjacentTransfer {

    private static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1_000;

    private AdjacentTransfer() {}

    public static long pushFluid(ServerLevel level, BlockPos pos, Direction facing, Storage<FluidVariant> own,
                                 Predicate<FluidVariant> filter, long maxMb) {
        return moveFluid(own, TransferLookups.blockFluids(level, pos.relative(facing), facing.getOpposite()),
                filter, maxMb);
    }

    public static long pullFluid(ServerLevel level, BlockPos pos, Direction facing, Storage<FluidVariant> own,
                                 Predicate<FluidVariant> filter, long maxMb) {
        return moveFluid(TransferLookups.blockFluids(level, pos.relative(facing), facing.getOpposite()), own,
                filter, maxMb);
    }

    public static long pushItems(ServerLevel level, BlockPos pos, Direction facing, Storage<ItemVariant> own,
                                 Predicate<ItemVariant> filter, long limit) {
        return moveItems(own, TransferLookups.blockItems(level, pos.relative(facing), facing.getOpposite()),
                filter, limit);
    }

    public static long pullItems(ServerLevel level, BlockPos pos, Direction facing, Storage<ItemVariant> own,
                                 Predicate<ItemVariant> filter, long limit) {
        return moveItems(TransferLookups.blockItems(level, pos.relative(facing), facing.getOpposite()), own,
                filter, limit);
    }

    public static long pushFluid(TransferLookups.Neighbor neighbor, Storage<FluidVariant> own,
                                 Predicate<FluidVariant> filter, long maxMb) {
        return moveFluid(own, neighbor.fluids(), filter, maxMb);
    }

    public static long pullFluid(TransferLookups.Neighbor neighbor, Storage<FluidVariant> own,
                                 Predicate<FluidVariant> filter, long maxMb) {
        return moveFluid(neighbor.fluids(), own, filter, maxMb);
    }

    public static long pushItems(TransferLookups.Neighbor neighbor, Storage<ItemVariant> own,
                                 Predicate<ItemVariant> filter, long limit) {
        return moveItems(own, neighbor.items(), filter, limit);
    }

    public static long pullItems(TransferLookups.Neighbor neighbor, Storage<ItemVariant> own,
                                 Predicate<ItemVariant> filter, long limit) {
        return moveItems(neighbor.items(), own, filter, limit);
    }

    /** Returns whole mB moved. Endpoints must not share backing state. Never round up a Fabric remainder. */
    public static long moveFluid(Storage<FluidVariant> from, Storage<FluidVariant> to,
                                 Predicate<FluidVariant> filter, long maxMb) {
        StoragePreconditions.notNegative(maxMb);
        Objects.requireNonNull(filter, "fluid filter");
        if (from == null || to == null || from == to || maxMb == 0) return 0;
        long limit = Math.min(maxMb, Long.MAX_VALUE / DROPLETS_PER_MB) * DROPLETS_PER_MB;
        try (var tx = Transaction.openOuter()) {
            long moved = WholeMbMove.move(from, to, filter, limit, tx);
            tx.commit();
            return moved / DROPLETS_PER_MB;
        }
    }

    /** Returns items moved. Discovery and transfer must happen in the same server-thread operation. */
    public static long moveItems(Storage<ItemVariant> from, Storage<ItemVariant> to, Predicate<ItemVariant> filter,
                                 long limit) {
        StoragePreconditions.notNegative(limit);
        Objects.requireNonNull(filter, "item filter");
        if (from == null || to == null || TransactionalItemStorage.sharesBacking(from, to) || limit == 0) return 0;
        try (var tx = Transaction.openOuter()) {
            long moved = StorageUtil.move(from, to, filter, limit, tx);
            tx.commit();
            return moved;
        }
    }
}
