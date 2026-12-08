package com.gregtechceu.gtceu.fabric.gameplay;

import com.gregtechceu.gtceu.config.ConfigHolder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

public final class FabricMachineGameplay {

    private FabricMachineGameplay() {}

    public static boolean attack(Player player, Level level, BlockPos pos, @Nullable Direction face) {
        var machine = machineAt(level, pos);
        return machine != null && machine.onLeftClick(player, InteractionHand.MAIN_HAND, face);
    }

    public static @Nullable FabricMachineBlockEntity machineAt(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof FabricMachineBlockEntity machine ?
                machine : null;
    }

    public static boolean canBreak(Player player, @Nullable BlockEntity blockEntity) {
        return !ConfigHolder.INSTANCE.machines.onlyOwnerBreak || !isRestricted(player, blockEntity);
    }

    /** For machine menu openers, not a general restriction on use, tool actions or storage. */
    public static boolean canOpen(Player player, @Nullable BlockEntity blockEntity) {
        return !ConfigHolder.INSTANCE.machines.onlyOwnerGUI || !isRestricted(player, blockEntity);
    }

    private static boolean isRestricted(Player player, @Nullable BlockEntity blockEntity) {
        return blockEntity instanceof FabricMachineBlockEntity machine && machine.getOwnerUUID() != null &&
                !machine.getOwnerUUID().equals(player.getUUID()) &&
                !player.hasPermissions(ConfigHolder.INSTANCE.machines.ownerOPBypass);
    }
}
