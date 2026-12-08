package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.capability.ILaserContainer;
import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserNetHandler;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeAccess;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeNet;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeProperties;
import com.gregtechceu.gtceu.common.pipelike.laser.LevelLaserPipeNet;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.capability.FabricLaserLookup;
import com.gregtechceu.gtceu.fabric.registry.FabricLaserPipes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;

/** Live endpoint to the projected native graph, walker and laser packet handler. */
public final class LaserPipeBlockEntity extends BlockEntity implements LaserPipeAccess {

    private static final int MASK = (1 << Direction.values().length) - 1;
    private static final int VISUAL_UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private final EnumMap<Direction, LaserNetHandler> handlers = new EnumMap<>(Direction.class);
    private @Nullable LaserNetHandler unsidedHandler;
    private volatile int connections;
    private volatile int paintingColor = -1;
    // Retain the native payload on save; missing Fabric cover/frame registries cannot execute it.
    private CompoundTag cover = new CompoundTag();
    private @Nullable Tag frameMaterial;
    private long activeUntil;
    private boolean initialized;

    public LaserPipeBlockEntity(BlockPos pos, BlockState state) {
        super(FabricLaserPipes.TYPE.get(), pos, state);
    }

    @Override
    public BlockEntity self() {
        return this;
    }

    public int getConnections() {
        return connections;
    }

    @Override
    public boolean isConnected(Direction side) {
        return (connections & LaserPipeBlock.bit(side)) != 0;
    }

    @Override
    public boolean isBlocked(Direction side) {
        // Lasers do not have a separate blocked-face toggle. Do not bypass an unported cover.
        return cover.contains(side.getName());
    }

    public int getPaintingColor() {
        return paintingColor;
    }

    public void setPaintingColor(int color) {
        if (!(level instanceof ServerLevel) || color == paintingColor || isRemoved()) return;
        paintingColor = color;
        setChanged();
        var state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    public boolean isActive() {
        return getBlockState().getValue(GTBlockStateProperties.ACTIVE);
    }

    @Override
    public void setActive(boolean active, int duration) {
        if (!(level instanceof ServerLevel server) || isRemoved() || active == isActive()) return;
        activeUntil = active ? server.getGameTime() + Math.max(1, duration) : 0;
        updateVisualState(active);
        setChanged();
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        if (!initialized) {
            initialized = true;
            reconcileNode(server);
            for (Direction side : Direction.values()) {
                neighborChanged(side);
            }
        }
        if (isActive() && server.getGameTime() >= activeUntil) {
            setActive(false, 0);
        }
    }

    public @Nullable LaserPipeNet getLaserPipeNet() {
        return !isRemoved() && level instanceof ServerLevel server ?
                LevelLaserPipeNet.getOrCreate(server).getNetFromPos(worldPosition) : null;
    }

    @Override
    public @Nullable LaserPipeNet resolveNet(@Nullable LaserPipeNet previous) {
        return getLaserPipeNet();
    }

    public @Nullable ILaserContainer getLaserContainer(@Nullable Direction side) {
        if (!(level instanceof ServerLevel) || isRemoved()) return null;
        if (side == null) {
            if (unsidedHandler == null) unsidedHandler = new LaserNetHandler(getLaserPipeNet(), this, null);
            return unsidedHandler;
        }
        return handlers.computeIfAbsent(side, face -> new LaserNetHandler(getLaserPipeNet(), this, face));
    }

    public void connectOnPlacement(Direction attachedSide) {
        if (canConnect(attachedSide)) setConnection(attachedSide, true);
        for (Direction side : Direction.values()) {
            if (getNeighbor(side) instanceof LaserPipeBlockEntity other) {
                if (other.isConnected(side.getOpposite())) setConnection(side, true);
            } else if (!ConfigHolder.INSTANCE.machines.gt6StylePipesCables && canConnect(side)) {
                setConnection(side, true);
            }
        }
    }

    public void neighborChanged(Direction side) {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        var net = getLaserPipeNet();
        var otherPos = worldPosition.relative(side);
        if (net != null) net.onNeighbourUpdate(otherPos);
        if (!ConfigHolder.INSTANCE.machines.gt6StylePipesCables && server.isLoaded(otherPos) && !isBlocked(side)) {
            setConnection(side, canConnect(side));
        }
    }

    public void removeFromNetwork() {
        if (level instanceof ServerLevel server) LevelLaserPipeNet.getOrCreate(server).removeNode(worldPosition);
    }

    private boolean canConnect(Direction side) {
        var target = worldPosition.relative(side);
        if (level == null || !level.isLoaded(target) || isBlocked(side) || level.getBlockState(target).isAir()) {
            return false;
        }
        if (getNeighbor(side) instanceof LaserPipeBlockEntity other) return !other.isBlocked(side.getOpposite());
        return FabricLaserLookup.BLOCK.find(level, target, side.getOpposite()) != null;
    }

    /** Update both live faces before updating topology, so a walker never sees half the new edge. */
    public boolean setConnection(Direction side, boolean open) {
        if (!(level instanceof ServerLevel server) || isRemoved()) return false;
        Direction opposite = side.getOpposite();
        var otherPos = worldPosition.relative(side);
        if (!server.isLoaded(otherPos) && LevelLaserPipeNet.getOrCreate(server).getNetFromPos(otherPos) != null) {
            return false;
        }
        var neighbor = getNeighbor(side);
        LaserPipeBlockEntity other = neighbor instanceof LaserPipeBlockEntity pipe ? pipe : null;
        int axis = LaserPipeBlock.bit(side) | LaserPipeBlock.bit(opposite);
        if (open && (isBlocked(side) || (connections & ~axis) != 0 ||
                other != null && (other.isBlocked(opposite) || (other.connections & ~axis) != 0))) return false;
        if (other != null && other.isBlocked(opposite)) return false;

        boolean changed = setFace(side, open);
        boolean otherChanged = other != null && other.setFace(opposite, open);
        if (changed) finishFaceChange(server, side, open);
        if (otherChanged) other.finishFaceChange(server, opposite, open);
        if (changed && other == null && server.isLoaded(otherPos)) {
            server.neighborChanged(otherPos, getBlockState().getBlock(), worldPosition);
        }
        return changed || otherChanged;
    }

    private boolean setFace(Direction side, boolean open) {
        if (isConnected(side) == open) return false;
        int bit = LaserPipeBlock.bit(side);
        connections = open ? connections | bit : connections & ~bit;
        return true;
    }

    private void finishFaceChange(ServerLevel server, Direction side, boolean open) {
        LevelLaserPipeNet.getOrCreate(server).updateBlockedConnections(worldPosition, side, !open || isBlocked(side));
        var net = getLaserPipeNet();
        if (net != null) net.markNodeAsActive(worldPosition, networkConnections() != 0);
        updateVisualState(isActive());
        setChanged();
    }

    private int networkConnections() {
        int open = connections;
        for (Direction side : Direction.values()) {
            if (isBlocked(side)) open &= ~LaserPipeBlock.bit(side);
        }
        return open;
    }

    private void reconcileNode(ServerLevel server) {
        var worldNet = LevelLaserPipeNet.getOrCreate(server);
        var net = worldNet.getNetFromPos(worldPosition);
        int open = networkConnections();
        if (net == null) {
            worldNet.addNode(worldPosition, LaserPipeProperties.INSTANCE, 0, open, open != 0);
        } else {
            for (Direction side : Direction.values()) {
                worldNet.updateBlockedConnections(worldPosition, side, (open & LaserPipeBlock.bit(side)) == 0);
            }
            worldNet.getNetFromPos(worldPosition).markNodeAsActive(worldPosition, open != 0);
        }
        updateVisualState(isActive() && server.getGameTime() < activeUntil);
    }

    private void updateVisualState(boolean active) {
        if (level == null || isRemoved()) return;
        var state = getBlockState();
        if (state.getBlock() != FabricLaserPipes.BLOCK.get() || !level.getBlockState(worldPosition).is(state.getBlock())) {
            return;
        }
        var next = LaserPipeBlock.withConnections(state, connections).setValue(GTBlockStateProperties.ACTIVE, active);
        if (state != next) level.setBlock(worldPosition, next, VISUAL_UPDATE);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int previousColor = paintingColor;
        connections = tag.getInt("connections") & MASK;
        paintingColor = tag.contains("paintingColor", Tag.TAG_INT) ? tag.getInt("paintingColor") : -1;
        cover = tag.getCompound("cover").copy();
        Tag frame = tag.get("frameMaterial");
        frameMaterial = frame == null || "gtceu:null".equals(frame.getAsString()) ? null : frame.copy();
        activeUntil = tag.getLong("kcLaserActiveUntil");
        initialized = false;
        if (previousColor != paintingColor && level != null && level.isClientSide) {
            var state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeVisualTag(tag);
        tag.putInt("blockedConnections", 0);
        tag.put("cover", cover.copy());
        if (frameMaterial != null) tag.put("frameMaterial", frameMaterial.copy());
        if (activeUntil != 0) tag.putLong("kcLaserActiveUntil", activeUntil);
    }

    private void writeVisualTag(CompoundTag tag) {
        tag.putInt("connections", connections);
        tag.putInt("paintingColor", paintingColor);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        writeVisualTag(tag);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
