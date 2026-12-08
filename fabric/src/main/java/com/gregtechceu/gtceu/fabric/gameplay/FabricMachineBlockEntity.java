package com.gregtechceu.gtceu.fabric.gameplay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Shared interaction state for the currently ported machine entities. */
public abstract class FabricMachineBlockEntity extends BlockEntity {

    private @Nullable UUID ownerUUID;
    private List<OrderedTrait> attackTraits = List.of();

    protected FabricMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public final @Nullable UUID getOwnerUUID() {
        return ownerUUID;
    }

    public final void setOwnerUUID(UUID uuid) {
        ownerUUID = uuid;
        setChanged();
    }

    /** Highest priority first; equal priorities retain attachment order. */
    public final void addAttackTrait(int priority, AttackTrait trait) {
        var next = new ArrayList<>(attackTraits);
        next.add(new OrderedTrait(priority, trait));
        next.sort(Comparator.comparingInt(OrderedTrait::priority).reversed());
        attackTraits = List.copyOf(next);
    }

    public final boolean onLeftClick(Player player, InteractionHand hand, @Nullable Direction face) {
        for (var entry : attackTraits) {
            if (entry.trait().onLeftClick(player, hand, face)) return true;
        }
        return false;
    }

    @FunctionalInterface
    public interface AttackTrait {

        boolean onLeftClick(Player player, InteractionHand hand, @Nullable Direction face);
    }

    private record OrderedTrait(int priority, AttackTrait trait) {}

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (ownerUUID != null) tag.putUUID("ownerUUID", ownerUUID);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ownerUUID = tag.hasUUID("ownerUUID") ? tag.getUUID("ownerUUID") : null;
    }
}
