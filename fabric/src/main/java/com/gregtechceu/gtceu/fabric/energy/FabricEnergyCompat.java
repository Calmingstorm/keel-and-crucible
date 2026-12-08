package com.gregtechceu.gtceu.fabric.energy;

import com.gregtechceu.gtceu.config.ConfigHolder;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/** GT callers may opt into the one-way native bridge. A raw EU lookup never finds FE equipment. */
public final class FabricEnergyCompat {

    private FabricEnergyCompat() {}

    public static boolean convertersEnabled() {
        return ConfigHolder.INSTANCE.compat.energy.enableFEConverters;
    }

    private static boolean nativeBridgeEnabled() {
        return ConfigHolder.INSTANCE.compat.energy.nativeEUToFE;
    }

    public static int ratio(boolean feToEu) {
        var energy = ConfigHolder.INSTANCE.compat.energy;
        return Math.max(1, feToEu ? energy.feToEuRatio : energy.euToFeRatio);
    }

    @Nullable
    public static FabricEuStorage findEuInput(Level level, BlockPos pos, Direction side) {
        if (side == null || !level.hasChunkAt(pos)) return null;
        var nativePort = FabricEuStorage.SIDED.find(level, pos, side);
        if (nativePort != null) return nativePort;
        // Do not bypass the explicit converter mode or the native side policy.
        if (!nativeBridgeEnabled() || level.getBlockEntity(pos) instanceof EnergyConverterBlockEntity) return null;
        var storage = EnergyStorage.SIDED.find(level, pos, side);
        if (storage == null || !storage.supportsInsertion()) return null;
        var at = pos.immutable();
        var block = level.getBlockState(at).getBlock();
        var entity = level.getBlockEntity(at);
        return (voltage, amps, tx) -> {
            // This object can outlive the setting or block it was looked up for.
            if (!nativeBridgeEnabled() || voltage <= 0 || amps <= 0 || !level.hasChunkAt(at) ||
                    level.getBlockState(at).getBlock() != block || level.getBlockEntity(at) != entity ||
                    (entity != null && entity.isRemoved()) ||
                    FabricEuStorage.SIDED.find(level, at, side) != null) return 0;
            var current = EnergyStorage.SIDED.find(level, at, side);
            if (current == null) return 0;
            int ratio = ratio(false);
            if (voltage > Long.MAX_VALUE / ratio) return 0;
            return insertQuanta(current, voltage * ratio, amps, tx);
        };
    }

    /** Negotiate whole quanta without committing the probe or losing a partial packet. */
    static long insertQuanta(EnergyStorage target, long quantum, long count, TransactionContext outer) {
        if (quantum <= 0 || count <= 0 || !target.supportsInsertion()) return 0;
        long limit = Math.min(count, Long.MAX_VALUE / quantum) * quantum;
        long accepted;
        try (var probe = outer.openNested()) {
            accepted = target.insert(limit, probe);
        }
        if (accepted < quantum || accepted > limit) return 0;
        long whole = accepted - accepted % quantum;
        try (var transfer = outer.openNested()) {
            if (target.insert(whole, transfer) != whole) return 0;
            transfer.commit();
        }
        return whole / quantum;
    }
}
