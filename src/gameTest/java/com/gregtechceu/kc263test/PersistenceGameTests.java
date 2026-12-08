package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.common.blockentity.ItemPipeBlockEntity;
import com.gregtechceu.gtceu.port.persistence.ItemPipeRegistration;
import com.gregtechceu.gtceu.port.persistence.ItemPipeNetworkSavedData;
import com.gregtechceu.gtceu.port.persistence.LegacyItemPipeNetworkMigration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;
import java.util.Set;

import static com.gregtechceu.gtceu.port.persistence.LegacyItemPipeNetworkMigration.Result.*;

final class PersistenceGameTests {
    private PersistenceGameTests() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "persistence"), PersistenceGameTests::persistence)));
    }

    static InputStream fixture(String file) {
        return Objects.requireNonNull(PersistenceGameTests.class.getResourceAsStream("/k19/" + file), file);
    }

    private static void persistence(GameTestHelper test) {
        try {
            checkPipe(test, "tin-small-item-pipe.nbt.gz", ItemPipeRegistration.TIN_SMALL_ITEM_PIPE.get(), 8, 32);
            checkPipe(test, "tin-normal-item-pipe.nbt.gz", ItemPipeRegistration.TIN_NORMAL_ITEM_PIPE.get(), 9, 16);
            checkNetwork(test);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        test.succeed();
    }

    private static void checkNetwork(GameTestHelper test) throws IOException {
        Path root = Files.createTempDirectory("kc263-item-pipe-");
        try {
            Path source = LegacyItemPipeNetworkMigration.legacyFile(root, Level.OVERWORLD);
            Path target = LegacyItemPipeNetworkMigration.targetFile(root, Level.OVERWORLD);
            test.assertTrue(source.equals(root.resolve("data/gtceu_item_pipe_net.dat"))
                            && target.equals(root.resolve("dimensions/minecraft/overworld/data/gtceu/item_pipe_net.dat")),
                    "wrong historical overworld root or namespaced target");
            test.assertTrue(LegacyItemPipeNetworkMigration.legacyFile(root, Level.NETHER).equals(root.resolve("DIM-1/data/gtceu_item_pipe_net.dat"))
                            && LegacyItemPipeNetworkMigration.legacyFile(root, Level.END).equals(root.resolve("DIM1/data/gtceu_item_pipe_net.dat")),
                    "built-in dimensions would accidentally read the overworld's flat file");
            test.assertTrue(LegacyItemPipeNetworkMigration.importLegacy(source, target) == NO_SOURCE && !Files.exists(target),
                    "absent legacy data created a shadow target");
            Files.createDirectories(source.getParent());
            try (var in = fixture("gtceu_item_pipe_net.dat")) {
                Files.copy(in, source);
            }
            byte[] original = Files.readAllBytes(source);
            CompoundTag expected = NbtIo.readCompressed(source, NbtAccounter.create(1 << 20)).getCompound("data").orElseThrow();
            test.assertTrue(LegacyItemPipeNetworkMigration.importLegacy(source, target) == IMPORTED && Arrays.equals(original, Files.readAllBytes(source)),
                    "did not import or modified the original flat file");

            // Exercise the actual SavedDataStorage codec load, dirty flush and new cache, not just a file copy.
            var dataFolder = target.getParent().getParent();
            var level = test.getLevel();
            for (int pass = 0; pass < 2; pass++) {
                try (var storage = new SavedDataStorage(level, dataFolder, DataFixers.getDataFixer(), level.registryAccess())) {
                    var data = storage.get(ItemPipeNetworkSavedData.TYPE);
                    test.assertTrue(data != null && data.legacyPayload().equals(expected) && data.networks().size() == 1,
                            "could not decode the complete released network on pass " + pass);
                    var net = data.networks().getFirst();
                    test.assertTrue(net.nodes().size() == 2 && net.properties().size() == 1, "missing or duplicate node/property");
                    var property = net.properties().getFirst();
                    test.assertTrue(property.index() == 0 && property.resistance() == 4096 && property.rate() == 0.5f,
                            "property index did not resolve to released Resistance/Rate");
                    for (int i = 0; i < 2; i++) {
                        var node = net.nodes().get(i);
                        test.assertTrue(node.pos().equals(new BlockPos(8 + i, -59, 8)) && node.active() && node.mark() == 0
                                        && node.openConnections() == (i == 0 ? 32 : 16) && node.propertyIndex() == property.index(),
                                "released node coordinates, state or index changed");
                    }
                    if (pass == 0) {
                        data.setDirty();
                        storage.saveAndJoin();
                    }
                }
            }
            byte[] authoritative = Files.readAllBytes(target);
            test.assertTrue(LegacyItemPipeNetworkMigration.importLegacy(source, target) == TARGET_PRESENT
                            && Arrays.equals(authoritative, Files.readAllBytes(target)), "repeat import modified the saved target");
            // A structurally valid but *different* newer save wins; equality with the legacy backup is not required.
            var alternate = NbtIo.readCompressed(target, NbtAccounter.create(1 << 20));
            alternate.getCompound("data").orElseThrow().putString("newerField", "keep me");
            NbtIo.writeCompressed(alternate, target);
            byte[] newer = Files.readAllBytes(target);
            test.assertTrue(LegacyItemPipeNetworkMigration.importLegacy(source, target) == TARGET_PRESENT
                            && Arrays.equals(newer, Files.readAllBytes(target)), "older source replaced a divergent newer save");
            Files.write(target, new byte[]{3, 4, 5});
            test.assertTrue(LegacyItemPipeNetworkMigration.importLegacy(source, target) == REJECTED
                            && Arrays.equals(new byte[]{3, 4, 5}, Files.readAllBytes(target)), "corrupt target was replaced");
            Files.delete(target);
            Files.write(source, new byte[]{3, 4, 5});
            test.assertTrue(LegacyItemPipeNetworkMigration.importLegacy(source, target) == REJECTED && !Files.exists(target),
                    "corrupt input created a usable-looking target");
        } finally {
            try (var paths = Files.walk(root)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void checkPipe(GameTestHelper test, String file, Block block, int x, int mask) throws IOException {
        CompoundTag disk;
        try (var in = fixture(file)) {
            disk = NbtIo.readCompressed(in, NbtAccounter.create(1 << 20));
        }
        var registries = test.getLevel().registryAccess();
        var state = block.defaultBlockState();
        var pos = new BlockPos(x, -59, 8);
        var entity = BlockEntity.loadStatic(pos, state, disk, registries);
        test.assertTrue(entity instanceof ItemPipeBlockEntity && entity.getType() == ItemPipeRegistration.ITEM_PIPE.get()
                        && entity.getType().isValid(state), "released item pipe no longer binds to its block and BE type");
        var pipe = (ItemPipeBlockEntity) entity;
        test.assertTrue(pipe.getConnections() == mask && pipe.getBlockedConnections() == 0 && pipe.getPaintingColor() == -1,
                "managed values differ from released " + file);
        var expected = disk.copy();
        expected.remove("keepPacked"); // chunk metadata, written by the chunk serializer rather than the BE
        expected.put("components", new CompoundTag()); // 26.3 writes this even when empty
        test.assertTrue(expected.equals(pipe.saveWithFullMetadata(registries)), "released flat NBT did not round-trip: " + file);

        pipe.setBlockedConnections(4);
        pipe.setPaintingColor(0x336699);
        var changed = (ItemPipeBlockEntity) BlockEntity.loadStatic(pos, state, pipe.saveWithFullMetadata(registries), registries);
        test.assertTrue(changed != null && changed.getBlockedConnections() == 4 && changed.getPaintingColor() == 0x336699
                        && changed.getConnections() == mask, "new managed values reverted on reload");
        test.assertTrue(pipe.getUpdateTag(registries).keySet().equals(Set.of("connections", "blockedConnections", "paintingColor")),
                "opaque or platform-owned world NBT leaked into the client update");

        // Unlike the released fixture above, this is an intentional future-schema / wrong-type regression case.
        expected.putString("paintingColor", "future paint format");
        expected.putIntArray("unported", new int[]{5, 3});
        var opaque = (ItemPipeBlockEntity) BlockEntity.loadStatic(pos, state, expected, registries);
        test.assertTrue(opaque != null && opaque.getPaintingColor() == -1 && expected.equals(opaque.saveWithFullMetadata(registries)),
                "an unsupported field was silently coerced or discarded");
        opaque.handleUpdateTag(TagValueInput.create(ProblemReporter.DISCARDING, registries, pipe.getUpdateTag(registries)));
        test.assertTrue(opaque.getPaintingColor() == 0x336699 && opaque.getBlockedConnections() == 4
                        && opaque.saveWithFullMetadata(registries).getIntArray("unported").isPresent(),
                "sync did not update the client fields or replaced opaque disk data");
    }
}
