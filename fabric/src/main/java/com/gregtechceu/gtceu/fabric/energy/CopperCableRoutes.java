package com.gregtechceu.gtceu.fabric.energy;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;

/** Synchronous loaded-world traversal for the single copper-cable rating. No network cache or FE exposure. */
final class CopperCableRoutes {

    private static final long MAX_VOLTAGE = 128;
    private static final long LOSS_PER_CABLE = 2;
    private static final int MAX_VISITED_CABLES = 1024;

    private CopperCableRoutes() {}

    static long insert(ServerLevel level, CopperCableBlockEntity cable, Direction ingress, long voltage, long amperage,
                       TransactionContext transaction) {
        long tick = level.getGameTime();
        if (voltage <= LOSS_PER_CABLE || voltage > MAX_VOLTAGE || amperage <= 0 || !cable.hasAmp(tick)) return 0;

        var queue = new ArrayDeque<Hop>();
        var visited = new HashSet<BlockPos>();
        BlockPos source = cable.getBlockPos().relative(ingress);
        queue.add(new Hop(cable, voltage - LOSS_PER_CABLE, null));
        visited.add(cable.getBlockPos());
        while (!queue.isEmpty()) {
            var hop = queue.remove();
            for (Direction side : Direction.values()) {
                if (!hop.cable.isOpen(side)) continue;
                BlockPos adjacent = hop.cable.getBlockPos().relative(side);
                if (adjacent.equals(source) || !level.hasChunkAt(adjacent)) continue;
                Direction facing = side.getOpposite();
                // Never bridge cable faces, including closed faces or blocks whose BE is not loaded yet.
                if (level.getBlockState(adjacent).is(hop.cable.getBlockState().getBlock())) {
                    if (hop.voltage > LOSS_PER_CABLE && visited.size() < MAX_VISITED_CABLES &&
                            !visited.contains(adjacent) &&
                            level.getBlockEntity(adjacent) instanceof CopperCableBlockEntity next &&
                            next.isOpen(facing) && next.hasAmp(tick)) {
                        visited.add(adjacent);
                        queue.add(new Hop(next, hop.voltage - LOSS_PER_CABLE, hop));
                    }
                } else {
                    var target = FabricEnergyCompat.findEuInput(level, adjacent, facing);
                    if (target != null && offer(hop, target, tick, transaction)) return 1;
                }
            }
        }
        return 0;
    }

    private static boolean offer(Hop hop, FabricEuStorage target, long tick, TransactionContext parent) {
        try (var transfer = parent.openNested()) {
            for (Hop step = hop; step != null; step = step.previous) {
                if (!step.cable.hasAmp(tick)) return false;
                step.cable.reserveAmp(tick, transfer);
            }
            // Reserve before entering an endpoint: a callback cannot recursively traverse the same cable.
            if (target.insert(hop.voltage, 1, transfer) != 1) return false;
            transfer.commit();
            return true;
        }
    }

    private record Hop(CopperCableBlockEntity cable, long voltage, @Nullable Hop previous) {}
}
