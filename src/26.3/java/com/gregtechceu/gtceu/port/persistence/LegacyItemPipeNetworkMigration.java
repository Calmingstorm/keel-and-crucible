package com.gregtechceu.gtceu.port.persistence;

import com.gregtechceu.gtceu.port.NeoForgePort;
import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.zip.GZIPInputStream;

/** Imports exactly the 1.21.1 LevelItemPipeNet flat stem, once per dimension. */
@EventBusSubscriber(modid = NeoForgePort.MOD_ID)
public final class LegacyItemPipeNetworkMigration {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String LEGACY_FILENAME = "gtceu_item_pipe_net.dat";
    private static final long MAX_FILE_BYTES = 32L * 1024 * 1024;
    private static final long MAX_NBT_BYTES = 64L * 1024 * 1024;
    private static final int MAX_DEPTH = 64;

    private LegacyItemPipeNetworkMigration() {}

    public enum Result {
        IMPORTED, NO_SOURCE, TARGET_PRESENT, REJECTED
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            Path worldRoot = level.getServer().getWorldPath(LevelResource.ROOT);
            importLegacy(legacyFile(worldRoot, level.dimension()), targetFile(worldRoot, level.dimension()));
        }
    }

    public static Path legacyFile(Path worldRoot, ResourceKey<Level> dimension) {
        Path dimensionRoot;
        if (dimension.equals(Level.OVERWORLD)) {
            dimensionRoot = worldRoot;
        } else if (dimension.equals(Level.NETHER)) {
            dimensionRoot = worldRoot.resolve("DIM-1");
        } else if (dimension.equals(Level.END)) {
            dimensionRoot = worldRoot.resolve("DIM1");
        } else {
            dimensionRoot = dimension.identifier().resolveAgainst(worldRoot.resolve("dimensions"));
        }
        return dimensionRoot.resolve("data").resolve(LEGACY_FILENAME);
    }

    public static Path targetFile(Path worldRoot, ResourceKey<Level> dimension) {
        Path dataDirectory = DimensionType.getStorageFolder(dimension, worldRoot).resolve("data");
        return ItemPipeNetworkSavedData.TYPE.id().withSuffix(".dat").resolveAgainst(dataDirectory);
    }

    public static Result importLegacy(Path legacyFile, Path targetFile) {
        try {
            if (attributes(legacyFile) == null) {
                return Result.NO_SOURCE;
            }
            if (attributes(targetFile) != null) {
                return acceptExisting(targetFile);
            }

            ItemPipeNetworkSavedData imported = readData(legacyFile);
            // Same outer envelope as SavedDataStorage, with no vanilla data fixer assigned to this type.
            CompoundTag envelope = new CompoundTag();
            envelope.put("data", ItemPipeNetworkSavedData.CODEC.encodeStart(NbtOps.INSTANCE, imported).getOrThrow());
            NbtUtils.addCurrentDataVersion(envelope);

            Path directory = targetFile.toAbsolutePath().getParent();
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, "item_pipe_net-", ".dat.tmp");
            try {
                NbtIo.writeCompressed(envelope, temp);
                try {
                    // One atomic, no-replace publication. ATOMIC_MOVE does not promise no replacement.
                    // If this filesystem cannot create a hard link, leave both saves alone and report failure.
                    Files.createLink(targetFile, temp);
                } catch (FileAlreadyExistsException e) {
                    return acceptExisting(targetFile);
                }
            } finally {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException e) {
                    LOGGER.warn("Could not remove temporary K&C item pipe network file {}", temp, e);
                }
            }
            logCounts("Imported", targetFile, imported);
            return Result.IMPORTED;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Rejected K&C item pipe network migration from {} to {}: {}",
                    legacyFile, targetFile, e.getMessage());
            return Result.REJECTED;
        }
    }

    private static Result acceptExisting(Path targetFile) {
        try {
            logCounts("Kept existing", targetFile, readData(targetFile));
            return Result.TARGET_PRESENT;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Rejected existing K&C item pipe network target {}; left it and the legacy file untouched: {}",
                    targetFile, e.getMessage());
            return Result.REJECTED;
        }
    }

    private static BasicFileAttributes attributes(Path path) throws IOException {
        try {
            return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        } catch (NoSuchFileException e) {
            return null;
        }
    }

    private static ItemPipeNetworkSavedData readData(Path path) throws IOException {
        BasicFileAttributes info = attributes(path);
        if (info == null || !info.isRegularFile() || info.size() > MAX_FILE_BYTES) {
            throw new IOException("Expected a regular .dat file of at most " + MAX_FILE_BYTES + " bytes: " + path);
        }
        try (var input = new BufferedInputStream(Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))) {
            input.mark(2);
            boolean gzip = input.read() == 0x1f && input.read() == 0x8b;
            input.reset();
            try (var data = new DataInputStream(gzip ? new GZIPInputStream(input) : input)) {
                CompoundTag root = NbtIo.read(data, new NbtAccounter(MAX_NBT_BYTES, MAX_DEPTH));
                if (data.read() != -1) {
                    throw new IOException("Unexpected bytes after the SavedData NBT root: " + path);
                }
                if (!(root.get("data") instanceof CompoundTag payload)) {
                    throw new IOException("Expected SavedData 'data' compound: " + path);
                }
                return ItemPipeNetworkSavedData.decode(payload).getOrThrow();
            }
        }
    }

    private static void logCounts(String action, Path target, ItemPipeNetworkSavedData data) {
        long nodeCount = data.networks().stream().mapToLong(network -> network.nodes().size()).sum();
        long propertyCount = data.networks().stream().mapToLong(network -> network.properties().size()).sum();
        LOGGER.info("{} K&C item pipe network data at {} (networks={}, nodes={}, properties={})",
                action, target, data.networks().size(), nodeCount, propertyCount);
    }
}
