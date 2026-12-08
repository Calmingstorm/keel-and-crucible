package com.gregtechceu.gtceu.fabric.transfer;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.Objects;
import java.util.function.Predicate;

/** K&C-owned adjacency bridge arithmetic, not a global Fabric hook. */
public final class WholeMbMove {
    private WholeMbMove() {}

    private static long floorMb(long droplets) { return droplets - droplets % TraitStorage.DROPLETS_PER_MB; }

    /** Returns droplets, always a whole mB. Distinct wrappers around state must not overlap. */
    public static long move(Storage<FluidVariant> from, Storage<FluidVariant> to, Predicate<FluidVariant> filter,
                            long maxAmount, TransactionContext tx) {
        Objects.requireNonNull(from);
        Objects.requireNonNull(to);
        Objects.requireNonNull(filter);
        Objects.requireNonNull(tx);
        if (maxAmount < 0) throw new IllegalArgumentException("negative move limit");
        long limit = floorMb(maxAmount);
        if (limit == 0 || from == to || TraitStorage.sameTrait(from, to)
                || !from.supportsExtraction() || !to.supportsInsertion()) return 0;
        long moved = 0;
        try (var iteration = tx.openNested()) {
            for (var view : from.nonEmptyViews()) {
                FluidVariant variant = view.getResource();
                if (variant.isBlank() || !filter.test(variant)) continue;
                long available = floorMb(StorageUtil.simulateExtract(view, variant, limit - moved, iteration));
                if (available == 0) continue;
                long accepted = floorMb(StorageUtil.simulateInsert(to, variant, available, iteration));
                if (accepted == 0) continue;
                // A non-prefix-accepting destination may refuse the rounded amount on the recheck.
                try (var exact = iteration.openNested()) {
                    if (to.insert(variant, accepted, exact) == accepted
                            && view.extract(variant, accepted, exact) == accepted) {
                        exact.commit();
                        moved = Math.addExact(moved, accepted);
                    }
                }
                if (moved == limit) break;
            }
            iteration.commit();
        }
        return moved;
    }
}
