package com.gregtechceu.gtceu.api.blockentity;

import com.gregtechceu.gtceu.api.sync_system.managed.ManagedSyncBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

/** The original pipe's managed scalar state; covers, frames and network behavior are not active. */
public abstract class PipeBlockEntity extends ManagedSyncBlockEntity {

    private static final String CONNECTIONS = "connections";
    private static final String BLOCKED_CONNECTIONS = "blockedConnections";
    private static final String PAINTING_COLOR = "paintingColor";
    private static final int ALL_CLOSED = 0;
    private static final int NO_PAINT = -1;

    private int connections = ALL_CLOSED;
    private int blockedConnections = ALL_CLOSED;
    private int paintingColor = NO_PAINT;

    protected PipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public final int getConnections() {
        return connections;
    }

    public final void setConnections(int connections) {
        this.connections = connections;
        managedFieldChanged(CONNECTIONS);
    }

    public final int getBlockedConnections() {
        return blockedConnections;
    }

    public final void setBlockedConnections(int blockedConnections) {
        this.blockedConnections = blockedConnections;
        managedFieldChanged(BLOCKED_CONNECTIONS);
    }

    public final int getPaintingColor() {
        return paintingColor;
    }

    public final void setPaintingColor(int paintingColor) {
        this.paintingColor = paintingColor;
        managedFieldChanged(PAINTING_COLOR);
    }

    @Override
    protected final void loadManagedFields(CompoundTag source) {
        connections = takeManagedInt(source, CONNECTIONS, ALL_CLOSED);
        blockedConnections = takeManagedInt(source, BLOCKED_CONNECTIONS, ALL_CLOSED);
        paintingColor = takeManagedInt(source, PAINTING_COLOR, NO_PAINT);
    }

    @Override
    protected final void saveManagedFields(CompoundTag target) {
        target.putInt(CONNECTIONS, connections);
        target.putInt(BLOCKED_CONNECTIONS, blockedConnections);
        target.putInt(PAINTING_COLOR, paintingColor);
    }

    @Override
    protected final void loadSyncedFields(ValueInput input) {
        connections = input.getIntOr(CONNECTIONS, ALL_CLOSED);
        blockedConnections = input.getIntOr(BLOCKED_CONNECTIONS, ALL_CLOSED);
        paintingColor = input.getIntOr(PAINTING_COLOR, NO_PAINT);
    }
}
