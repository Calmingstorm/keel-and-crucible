package com.gregtechceu.gtceu.fabric.menu;

import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineGameplay;
import com.gregtechceu.gtceu.fabric.network.GTFabricNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import brachy.modularui.factory.AbstractUIFactory;
import brachy.modularui.factory.GuiManager;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import io.netty.handler.codec.DecoderException;

/** Server-initiated ModularUI menus for live block entities at a position. */
public final class FabricBlockMenuFactory extends AbstractUIFactory<PosGuiData> {

    public static final FabricBlockMenuFactory INSTANCE = new FabricBlockMenuFactory();

    private FabricBlockMenuFactory() {
        super(ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, "machine"));
    }

    public boolean open(ServerPlayer player, BlockEntity target) {
        if (!(target instanceof FabricBlockMenuHost)) return false;
        // tryOpen checks canInteractWith before constructing or sending the menu.
        return GuiManager.tryOpen(this, new BlockMenuData(player, target), player);
    }

    @Override
    public FabricBlockMenuHost getGuiHolder(PosGuiData data) {
        return (FabricBlockMenuHost) ((BlockMenuData) data).target;
    }

    @Override
    public ModularPanel<?> createPanel(PosGuiData data, PanelSyncManager syncManager, UISettings settings) {
        var panel = super.createPanel(data, syncManager, settings);
        if (data.getPlayer() instanceof ServerPlayer) {
            // A panel cannot replace the bound target/access rule with a weaker validity check.
            settings.defaultCanInteractWith(this, data);
        }
        return panel;
    }

    @Override
    public boolean canInteractWith(Player player, PosGuiData guiData) {
        if (!(guiData instanceof BlockMenuData data) || player != data.getPlayer() || player.isSpectator()
                || !player.isAlive() || player.level() != data.getLevel()) return false;
        ServerPlayer serverPlayer = player instanceof ServerPlayer server ? server : null;
        if (serverPlayer != null && !GTFabricNetwork.isReady(serverPlayer)) return false;
        return data.getSquaredDistance(player) <= UISettings.DEFAULT_INTERACT_RANGE * UISettings.DEFAULT_INTERACT_RANGE
                && !data.target.isRemoved() && data.target.getLevel() == data.getLevel()
                && data.getLevel().hasChunkAt(data.getBlockPos()) && data.getBlockEntity() == data.target
                && (serverPlayer == null || FabricMachineGameplay.canOpen(serverPlayer, data.target)
                        && getGuiHolder(data).canUseMenu(serverPlayer));
    }

    @Override
    public void writeGuiData(PosGuiData data, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(data.getBlockPos());
    }

    @Override
    public PosGuiData readGuiData(Player player, RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        Level level = player.level();
        // Only the client reconstructs this context from the wire. Server interaction binds the trusted live target.
        if (!level.isClientSide || !level.hasChunkAt(pos)) {
            throw new DecoderException("No live GT menu host at " + pos);
        }
        BlockEntity target = level.getBlockEntity(pos);
        if (!(target instanceof FabricBlockMenuHost) || target.isRemoved()) {
            throw new DecoderException("No live GT menu host at " + pos);
        }
        return new BlockMenuData(player, target);
    }

    private static final class BlockMenuData extends PosGuiData {

        private final Level level;
        private final BlockEntity target;

        private BlockMenuData(Player player, BlockEntity target) {
            super(player, target.getBlockPos());
            this.level = player.level();
            this.target = target;
        }

        @Override
        public Level getLevel() {
            return level;
        }
    }
}
