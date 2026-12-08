package com.gregtechceu.gtceu.api.sync_system.managed;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import org.slf4j.Logger;

import java.util.Set;

/** 26.3 managed persistence and sync slice, not the generic 1.21.1 transformer system. */
public abstract class ManagedSyncBlockEntity extends BlockEntity {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final MapCodec<CompoundTag> ROOT_NBT = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);
    // These keys belong to the chunk, BlockEntity or NeoForge, not to the GT managed state.
    private static final Set<String> PLATFORM_KEYS = Set.of("id", "x", "y", "z", "keepPacked", "components",
            "NeoForgeData", AttachmentHolder.ATTACHMENTS_NBT_KEY);

    private CompoundTag retained = new CompoundTag();

    protected ManagedSyncBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected final void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        // ValueInput's typed fields cannot enumerate and losslessly retain the legacy flat entries.
        // Read the raw NBT map only at the serialization boundary; CompoundTag.CODEC supplies a copy.
        retained = input.read(ROOT_NBT).orElseGet(CompoundTag::new);
        PLATFORM_KEYS.forEach(retained::remove);
        loadManagedFields(retained);
    }

    @Override
    protected final void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        CompoundTag data = new CompoundTag();
        saveManagedFields(data);
        // Unported and malformed fields take precedence over any typed fallback defaults.
        retained.entrySet().forEach(entry -> data.put(entry.getKey(), entry.getValue().copy()));
        output.store(data);
    }

    protected abstract void loadManagedFields(CompoundTag source);

    protected abstract void saveManagedFields(CompoundTag target);

    /** Read a managed field strictly, keeping a malformed tag intact for recovery. */
    protected final int takeManagedInt(CompoundTag source, String key, int defaultValue) {
        Tag value = source.get(key);
        if (value instanceof IntTag intTag) {
            source.remove(key);
            return intTag.value();
        }
        if (value != null) {
            LOGGER.warn("Keeping unexpected NBT value for managed field {} at {}: {}", key, getBlockPos(),
                    value.getType().getName());
        }
        return defaultValue;
    }

    /** Replace a retained malformed value only when the caller explicitly sets this field. */
    protected final void managedFieldChanged(String key) {
        retained.remove(key);
        setChanged();
        if (getLevel() instanceof ServerLevel level) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public final CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag();
        saveManagedFields(data);
        return data;
    }

    @Override
    public final Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public final void handleUpdateTag(ValueInput input) {
        // Only the supported client state travels over the wire. It is not a world-load operation.
        loadSyncedFields(input);
        requestModelDataUpdate();
    }

    @Override
    public final void onDataPacket(Connection connection, ValueInput input) {
        handleUpdateTag(input);
    }

    protected abstract void loadSyncedFields(ValueInput input);
}
