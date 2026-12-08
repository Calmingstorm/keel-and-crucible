package com.gregtechceu.gtceu.fabric.transfer;

import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.fabric.transfer.compat.FluidStack;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

/** Native Fabric edge. Snapshots belong to the leaf tanks, not the adapter. */
public final class TraitStorage implements Storage<FluidVariant> {
    public static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;
    private final NotifiableFluidTank trait;
    private final List<StorageView<FluidVariant>> views;

    public TraitStorage(NotifiableFluidTank trait) {
        this.trait = Objects.requireNonNull(trait);
        trait.requireFabricTransactionalStorage();
        var slots = new ArrayList<StorageView<FluidVariant>>(trait.getTanks());
        for (int i = 0; i < trait.getTanks(); i++) slots.add(new TankView(i));
        views = List.copyOf(slots);
    }

    static boolean sameTrait(Storage<FluidVariant> a, Storage<FluidVariant> b) {
        return a instanceof TraitStorage left && b instanceof TraitStorage right && left.trait == right.trait;
    }

    private static int wholeMb(FluidVariant resource, long droplets) {
        StoragePreconditions.notBlankNotNegative(resource, droplets);
        return (int) Math.min(Integer.MAX_VALUE, droplets / DROPLETS_PER_MB);
    }

    private static long droplets(int mb) { return (long) mb * DROPLETS_PER_MB; }

    @Override public boolean supportsInsertion() { return trait.canFabricInsert(); }
    @Override public boolean supportsExtraction() { return trait.canFabricExtract(); }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext tx) {
        int mb = wholeMb(resource, maxAmount);
        return mb == 0 ? 0 : droplets(trait.fabricInsert(new FluidStack(resource, mb), tx));
    }

    @Override
    public long extract(FluidVariant resource, long maxAmount, TransactionContext tx) {
        int mb = wholeMb(resource, maxAmount);
        return mb == 0 ? 0 : droplets(trait.fabricExtract(new FluidStack(resource, mb), tx).getAmount());
    }

    @Override public Iterator<StorageView<FluidVariant>> iterator() { return views.iterator(); }

    private final class TankView implements StorageView<FluidVariant> {
        private final int slot;

        private TankView(int slot) { this.slot = slot; }

        @Override public boolean isResourceBlank() { return trait.getFluidInTank(slot).isEmpty(); }
        @Override public FluidVariant getResource() { return trait.getFluidInTank(slot).variant(); }
        @Override public long getAmount() { return droplets(trait.getFluidInTank(slot).getAmount()); }
        @Override public long getCapacity() { return droplets(trait.getTankCapacity(slot)); }

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext tx) {
            int mb = wholeMb(resource, maxAmount);
            return mb == 0 ? 0 : droplets(trait.fabricDrainSlot(slot, new FluidStack(resource, mb), tx).getAmount());
        }
    }
}
