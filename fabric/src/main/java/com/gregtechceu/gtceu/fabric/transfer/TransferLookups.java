package com.gregtechceu.gtceu.fabric.transfer;

import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.lookup.v1.entity.EntityApiLookup;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** Fabric storage discovery. Block and container-item providers use the public Fabric Transfer endpoints. */
public final class TransferLookups {

    /** Fabric Transfer has no shared entity storage endpoint in 1.21.1. These are K&C's entity extensions. */
    public static final EntityApiLookup<Storage<ItemVariant>, Direction> ENTITY_ITEMS = EntityApiLookup.get(
            ResourceLocation.fromNamespaceAndPath("gtceu", "entity_items"), Storage.asClass(), Direction.class);
    public static final EntityApiLookup<Storage<FluidVariant>, Direction> ENTITY_FLUIDS = EntityApiLookup.get(
            ResourceLocation.fromNamespaceAndPath("gtceu", "entity_fluids"), Storage.asClass(), Direction.class);

    private TransferLookups() {}

    public static @Nullable Storage<ItemVariant> blockItems(ServerLevel level, BlockPos pos, @Nullable Direction side) {
        return loaded(level, pos) ? ItemStorage.SIDED.find(level, pos, side) : null;
    }

    public static @Nullable Storage<FluidVariant> blockFluids(ServerLevel level, BlockPos pos,
                                                              @Nullable Direction side) {
        return loaded(level, pos) ? FluidStorage.SIDED.find(level, pos, side) : null;
    }

    public static @Nullable Storage<ItemVariant> itemItems(ContainerItemContext context) {
        return context.find(ItemStorage.ITEM);
    }

    public static @Nullable Storage<FluidVariant> itemFluids(ContainerItemContext context) {
        return context.find(FluidStorage.ITEM);
    }

    public static @Nullable Storage<ItemVariant> entityItems(Entity entity, @Nullable Direction side) {
        if (entity.isRemoved()) return null;
        var registered = ENTITY_ITEMS.find(entity, side);
        if (registered != null) return registered;
        if (entity instanceof Player player) return InventoryStorage.of(player.getInventory(), side);
        return entity instanceof Container inventory ? InventoryStorage.of(inventory, side) : null;
    }

    public static @Nullable Storage<FluidVariant> entityFluids(Entity entity, @Nullable Direction side) {
        return entity.isRemoved() ? null : ENTITY_FLUIDS.find(entity, side);
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) &&
                level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    /** Caller-owned, world/position-bound cache. Keeps the lookup, never its returned storage. */
    public static final class Neighbor {

        private final ServerLevel level;
        private final BlockPos target;
        private final Direction side;
        private final BlockApiCache<Storage<ItemVariant>, Direction> items;
        private final BlockApiCache<Storage<FluidVariant>, Direction> fluids;

        public Neighbor(ServerLevel level, BlockPos origin, Direction facing) {
            this.level = Objects.requireNonNull(level);
            this.target = origin.relative(facing);
            this.side = facing.getOpposite();
            this.items = BlockApiCache.create(ItemStorage.SIDED, level, target);
            this.fluids = BlockApiCache.create(FluidStorage.SIDED, level, target);
        }

        public @Nullable Storage<ItemVariant> items() {
            return loaded(level, target) ? items.find(side) : null;
        }

        public @Nullable Storage<FluidVariant> fluids() {
            return loaded(level, target) ? fluids.find(side) : null;
        }
    }
}
