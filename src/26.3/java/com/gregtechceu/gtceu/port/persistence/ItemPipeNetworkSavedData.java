package com.gregtechceu.gtceu.port.persistence;

import com.gregtechceu.gtceu.port.NeoForgePort;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The persisted topology from LevelItemPipeNet, not a live routing or transfer engine. */
public final class ItemPipeNetworkSavedData extends SavedData {

    public static final Codec<ItemPipeNetworkSavedData> CODEC = CompoundTag.CODEC.comapFlatMap(
            ItemPipeNetworkSavedData::decode, ItemPipeNetworkSavedData::legacyPayload);
    public static final SavedDataType<ItemPipeNetworkSavedData> TYPE = new SavedDataType<>(
            NeoForgePort.id("item_pipe_net"), ItemPipeNetworkSavedData::empty, CODEC);

    private final CompoundTag payload;
    private final List<Network> networks;

    private ItemPipeNetworkSavedData(CompoundTag payload, List<Network> networks) {
        this.payload = payload.copy();
        this.networks = List.copyOf(networks);
    }

    private static ItemPipeNetworkSavedData empty() {
        CompoundTag payload = new CompoundTag();
        payload.put("PipeNets", new ListTag());
        return new ItemPipeNetworkSavedData(payload, List.of());
    }

    /** Ordered as written by the legacy serializer; index references are local to each network. */
    public List<Network> networks() {
        return networks;
    }

    /** Known fields are validated; unknown payload fields are retained without interpreting them. */
    public CompoundTag legacyPayload() {
        return payload.copy();
    }

    public record Network(List<Node> nodes, List<Properties> properties) {

        public Network {
            nodes = List.copyOf(nodes);
            properties = List.copyOf(properties);
        }
    }

    public record Node(BlockPos pos, int propertyIndex, int openConnections, int mark, boolean active) {}

    public record Properties(int index, int resistance, float rate) {}

    static DataResult<ItemPipeNetworkSavedData> decode(CompoundTag payload) {
        try {
            List<Network> networks = new ArrayList<>();
            Set<BlockPos> allPositions = new HashSet<>();
            ListTag pipeNets = list(payload, "PipeNets");
            for (int i = 0; i < pipeNets.size(); i++) {
                try {
                    networks.add(readNetwork(compound(pipeNets.get(i), "PipeNets entry"), allPositions));
                } catch (IllegalArgumentException e) {
                    String reason = "PipeNets[" + i + "]: " + e.getMessage();
                    return DataResult.error(() -> reason);
                }
            }
            return DataResult.success(new ItemPipeNetworkSavedData(payload, networks));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static Network readNetwork(CompoundTag network, Set<BlockPos> allPositions) {
        CompoundTag topology = compound(network.get("Nodes"), "Nodes");
        List<Properties> properties = new ArrayList<>();
        ListTag wireProperties = list(topology, "WireProperties");
        Set<Integer> indices = new HashSet<>();
        for (Tag tag : wireProperties) {
            CompoundTag row = compound(tag, "WireProperties entry");
            int index = integer(row, "index");
            if (index < 0 || !indices.add(index)) {
                throw new IllegalArgumentException("negative or duplicate property index " + index);
            }
            if (!(row.get("Rate") instanceof FloatTag rate) || !Float.isFinite(rate.value()) || rate.value() < 0) {
                throw new IllegalArgumentException("Rate must be a finite nonnegative float");
            }
            properties.add(new Properties(index, integer(row, "Resistance"), rate.value()));
        }

        List<Node> nodes = new ArrayList<>();
        for (Tag tag : list(topology, "NodeIndexes")) {
            CompoundTag row = compound(tag, "NodeIndexes entry");
            BlockPos pos = new BlockPos(integer(row, "x"), integer(row, "y"), integer(row, "z"));
            if (!allPositions.add(pos)) {
                throw new IllegalArgumentException("duplicate pipe position " + pos);
            }
            int index = integer(row, "index");
            if (!indices.contains(index)) {
                throw new IllegalArgumentException("unknown property index " + index + " at " + pos);
            }
            int open = row.contains("open") ? integer(row, "open") : 0;
            if ((open & ~0x3f) != 0) {
                throw new IllegalArgumentException("invalid six-direction open mask at " + pos);
            }
            int mark = row.contains("mark") ? integer(row, "mark") : 0;
            boolean active = false;
            if (row.contains("active")) {
                if (!(row.get("active") instanceof ByteTag flag) || (flag.value() != 0 && flag.value() != 1)) {
                    throw new IllegalArgumentException("active must be a boolean byte at " + pos);
                }
                active = flag.value() != 0;
            }
            nodes.add(new Node(pos, index, open, mark, active));
        }
        return new Network(nodes, properties);
    }

    private static CompoundTag compound(Tag tag, String field) {
        if (tag instanceof CompoundTag result) {
            return result;
        }
        throw new IllegalArgumentException(field + " must be a compound");
    }

    private static ListTag list(CompoundTag tag, String name) {
        if (tag.get(name) instanceof ListTag result) {
            return result;
        }
        throw new IllegalArgumentException(name + " must be a list");
    }

    private static int integer(CompoundTag tag, String name) {
        if (tag.get(name) instanceof IntTag result) {
            return result.value();
        }
        throw new IllegalArgumentException(name + " must be an int");
    }
}
