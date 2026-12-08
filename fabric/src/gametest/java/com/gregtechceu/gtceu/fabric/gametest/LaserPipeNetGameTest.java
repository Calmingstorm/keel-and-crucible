package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.capability.ILaserContainer;
import com.gregtechceu.gtceu.api.pipenet.Node;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserNetHandler;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeAccess;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeProperties;
import com.gregtechceu.gtceu.common.pipelike.laser.LevelLaserPipeNet;
import com.gregtechceu.gtceu.fabric.capability.FabricLaserLookup;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Objects;

public final class LaserPipeNetGameTest implements FabricGameTest, ModInitializer {

    private static final String DATA_ID = "gtceu_laser_pipe_net";
    private static final int X_MASK = mask(Direction.WEST) | mask(Direction.EAST);
    private static final int Z_MASK = mask(Direction.NORTH) | mask(Direction.SOUTH);

    // These bindings live only in the test mod namespace. No K&C pipe or machine entries are registered here.
    private static final Block PIPE = new FixtureBlock(PipeFixture::new);
    private static final Block SINK = new FixtureBlock(SinkFixture::new);
    private static BlockEntityType<PipeFixture> pipeType;
    private static BlockEntityType<SinkFixture> sinkType;

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, id("laser_walk_fixture"), PIPE);
        Registry.register(BuiltInRegistries.BLOCK, id("laser_sink_fixture"), SINK);
        pipeType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("laser_walk_fixture"),
                BlockEntityType.Builder.of(PipeFixture::new, PIPE).build(null));
        sinkType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("laser_sink_fixture"),
                BlockEntityType.Builder.of(SinkFixture::new, SINK).build(null));
        FabricLaserLookup.BLOCK.registerForBlockEntity((sink, face) -> sink.exposed == face ? sink : null, sinkType);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sidedTransferAndRouteInvalidation(GameTestHelper test) {
        var level = test.getLevel();
        var worldNet = LevelLaserPipeNet.getOrCreate(level);
        var source = test.absolutePos(new BlockPos(0, 1, 0));
        var bridge = source.east();
        var tip = bridge.east();
        var west = source.west();
        var east = tip.east();
        var offAxis = source.north();
        try {
            var sourcePipe = putPipe(test, source, X_MASK | Z_MASK);
            var bridgePipe = putPipe(test, bridge, X_MASK);
            var tipPipe = putPipe(test, tip, X_MASK);
            var left = putSink(test, west, Direction.EAST);
            var right = putSink(test, east, Direction.WEST);
            var wrongAxis = putSink(test, offAxis, Direction.SOUTH);

            for (BlockPos pos : new BlockPos[] { source, bridge, tip }) {
                worldNet.addNode(pos, LaserPipeProperties.INSTANCE, Node.DEFAULT_MARK, X_MASK, true);
            }
            var net = worldNet.getNetFromPos(source);
            test.assertTrue(net == worldNet.getNetFromPos(tip), "Fixture requires a live three-pipe net");
            test.assertTrue(FabricLaserLookup.BLOCK.find(level, east, Direction.WEST) == right
                            && FabricLaserLookup.BLOCK.find(level, east, Direction.EAST) == null,
                    "Endpoint must appear on its inward-facing side only");

            var westRoute = net.getNetData(source, Direction.WEST);
            var eastRoute = net.getNetData(source, Direction.EAST);
            var northRoute = net.getNetData(source, Direction.SOUTH);
            test.assertTrue(westRoute != null && westRoute.getDistance() == 3 && westRoute.getHandler(level) == right
                            && eastRoute != null && eastRoute.getDistance() == 1 && eastRoute.getHandler(level) == left
                            && westRoute == net.getNetData(source, Direction.WEST)
                            && eastRoute == net.getNetData(source, Direction.EAST)
                            && northRoute != null && northRoute.getHandler(level) == wrongAxis,
                    "Routes on a warmed net must be keyed by ingress face with native axis and distance rules");

            var fromWest = new LaserNetHandler(net, sourcePipe, Direction.WEST);
            var fromEast = new LaserNetHandler(net, sourcePipe, Direction.EAST);
            test.assertTrue(fromWest.acceptEnergyFromNetwork(Direction.WEST, 8192, 3) == 3
                            && right.stored == 24576 && left.stored == 0 && wrongAxis.stored == 0
                            && sourcePipe.activeFor == 100 && bridgePipe.activeFor == 100 && tipPipe.activeFor == 100,
                    "Native packet transport must deliver 3 x 8192 EU east and activate the traversed net");
            test.assertTrue(fromEast.acceptEnergyFromNetwork(Direction.EAST, 8192, 1) == 1
                            && left.stored == 8192 && right.stored == 24576,
                    "Reverse ingress must deliver west, not reuse the warm eastbound route");

            level.setBlockAndUpdate(east, Blocks.AIR.defaultBlockState());
            net.onNeighbourUpdate(east);
            test.assertTrue(fromWest.acceptEnergyFromNetwork(Direction.WEST, 8192, 1) == 0 && left.stored == 8192,
                    "Removing the destination must not loop back to the source or fall across axes");
            var replacement = putSink(test, east, Direction.EAST);
            test.assertTrue(fromWest.acceptEnergyFromNetwork(Direction.WEST, 8192, 1) == 0,
                    "A provider on the wrong side must not become a destination");
            replacement.exposed = Direction.WEST;
            test.assertTrue(fromWest.acceptEnergyFromNetwork(Direction.WEST, 8192, 1) == 1
                            && replacement.stored == 8192 && right.stored == 24576,
                    "A failed route must not hide a later sided provider or retain a removed endpoint");

            worldNet.removeNode(bridge);
            level.setBlockAndUpdate(bridge, Blocks.AIR.defaultBlockState());
            test.assertTrue(worldNet.getNetFromPos(tip) != worldNet.getNetFromPos(source)
                            && fromWest.acceptEnergyFromNetwork(Direction.WEST, 8192, 1) == 0,
                    "Removing a node must invalidate a warm route even before its handler is rebound");
            fromWest.updateNetwork(worldNet.getNetFromPos(source));
            test.assertTrue(fromWest.acceptEnergyFromNetwork(Direction.WEST, 8192, 1) == 0
                            && replacement.stored == 8192,
                    "The rebound handler must not transfer across a split");
        } finally {
            worldNet.removeNode(source);
            worldNet.removeNode(bridge);
            worldNet.removeNode(tip);
            for (var pos : new BlockPos[] { source, bridge, tip, west, east, offAxis }) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void nativeWorldSaveAndTopology(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var server = level.getServer();
        var factory = new SavedData.Factory<>(() -> new LevelLaserPipeNet(level),
                (tag, registries) -> new LevelLaserPipeNet(level, tag, registries), null);
        Path saveDir = DimensionType.getStorageFolder(level.dimension(), server.getWorldPath(LevelResource.ROOT))
                .resolve("data");
        // Exact compressed SavedData from the native four-test laser witness; never overwrite a world's data file.
        Path fixtureDir = Files.createTempDirectory(server.getWorldPath(LevelResource.ROOT), "native-laser-");
        Path fixtureFile = fixtureDir.resolve(DATA_ID + ".dat");
        var p = new BlockPos(8461687, -58, -4819798);
        var q = p.east();
        var r = new BlockPos(8461708, -58, -4819798);
        try {
            try (InputStream fixture = Objects.requireNonNull(getClass().getResourceAsStream("/laser-native-save.dat.b64"))) {
                Files.copy(Base64.getMimeDecoder().wrap(fixture), fixtureFile);
            }
            var captured = new DimensionDataStorage(fixtureDir.toFile(), server.getFixerUpper(), level.registryAccess())
                    .get(factory, DATA_ID);
            test.assertTrue(captured != null, "Vanilla disk loading rejected the native SavedData");
            var nativeNet = captured.getNetFromPos(p);
            test.assertTrue(nativeNet != null && nativeNet == captured.getNetFromPos(q)
                            && nativeNet.getAllNodes().size() == 2 && nativeNet.isNodeConnectedTo(p, Direction.EAST)
                            && nativeNet.getNodeAt(q).openConnections == X_MASK && nativeNet.getNodeAt(q).isActive
                            && nativeNet.getNodeAt(q).data == LaserPipeProperties.INSTANCE
                            && captured.getNetFromPos(r) != null && captured.getNetFromPos(r) != nativeNet
                            && captured.getNetFromPos(r).getNodeAt(r).openConnections == 0,
                    "Fabric failed to decode actual native connected/active and disconnected nodes");
        } finally {
            Files.deleteIfExists(fixtureFile);
            Files.delete(fixtureDir);
        }

        // Two adjacent nodes at x=15 and x=0 of consecutive chunks, independent of the witness layout.
        var a = new BlockPos(14, level.getMinBuildHeight(), 8);
        var b = a.east();
        var c = b.east();
        try {
            var live = LevelLaserPipeNet.getOrCreate(level);
            test.assertTrue(live == LevelLaserPipeNet.getOrCreate(level) && live.getWorld() == level,
                    "SavedData must be cached by the real per-level storage");

            for (BlockPos pos : new BlockPos[] { a, c, b }) {
                live.addNode(pos, LaserPipeProperties.INSTANCE, Node.DEFAULT_MARK, X_MASK, false);
            }
            test.assertTrue(live.getNetFromPos(a) == live.getNetFromPos(c), "Bridge did not merge across chunks");
            live.updateBlockedConnections(b, Direction.EAST, true);
            test.assertTrue(live.getNetFromPos(a) != live.getNetFromPos(c), "Closing a side did not split the net");
            live.updateBlockedConnections(b, Direction.EAST, false);
            test.assertTrue(live.getNetFromPos(a) == live.getNetFromPos(c), "Opening a side did not reunite the net");
            live.removeNode(b);
            test.assertTrue(live.getNetFromPos(b) == null && live.getNetFromPos(a) != live.getNetFromPos(c),
                    "Bridge removal did not split the net and release its chunk index");

            level.getDataStorage().save();
            live.updateBlockedConnections(a, Direction.WEST, true); // No neighbor on this side.
            test.assertTrue(live.isDirty(), "Changing an open end must dirty data even with no neighbor");
            level.getDataStorage().save();
            var freshDisk = new DimensionDataStorage(saveDir.toFile(), server.getFixerUpper(), level.registryAccess());
            var restored = freshDisk.get(factory, DATA_ID);
            test.assertTrue(restored != null && restored != live
                            && restored.getNetFromPos(a) != null && restored.getNetFromPos(c) != null
                            && restored.getNetFromPos(a) != restored.getNetFromPos(c)
                            && restored.getNetFromPos(a).getNodeAt(a).isBlocked(Direction.WEST),
                    "A fresh vanilla storage instance must restore the topology and the dirty open-end change from disk");
        } finally {
            // Leave the disposable world clean for subsequent tests and server shutdown.
            var live = LevelLaserPipeNet.getOrCreate(level);
            for (var pos : new BlockPos[] { a, b, c }) live.removeNode(pos);
        }
        test.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", path);
    }

    private static int mask(Direction direction) {
        return 1 << direction.ordinal();
    }

    private static PipeFixture putPipe(GameTestHelper test, BlockPos pos, int connections) {
        test.getLevel().setBlockAndUpdate(pos, PIPE.defaultBlockState());
        var pipe = (PipeFixture) test.getLevel().getBlockEntity(pos);
        pipe.connections = connections;
        return pipe;
    }

    private static SinkFixture putSink(GameTestHelper test, BlockPos pos, Direction face) {
        test.getLevel().setBlockAndUpdate(pos, SINK.defaultBlockState());
        var sink = (SinkFixture) test.getLevel().getBlockEntity(pos);
        sink.exposed = face;
        return sink;
    }

    private static final class FixtureBlock extends Block implements EntityBlock {
        private final BlockEntityType.BlockEntitySupplier<?> factory;

        FixtureBlock(BlockEntityType.BlockEntitySupplier<?> factory) {
            super(Properties.of());
            this.factory = factory;
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return factory.create(pos, state); }
    }

    private static final class PipeFixture extends BlockEntity implements LaserPipeAccess {
        private int connections;
        private int activeFor;

        PipeFixture(BlockPos pos, BlockState state) { super(pipeType, pos, state); }

        @Override public BlockEntity self() { return this; }
        @Override public boolean isConnected(Direction side) { return (connections & mask(side)) != 0; }
        @Override public boolean isBlocked(Direction side) { return false; }
        @Override public void setActive(boolean active, int duration) { activeFor = active ? duration : 0; }
    }

    private static final class SinkFixture extends BlockEntity implements ILaserContainer {
        private Direction exposed;
        private long stored;

        SinkFixture(BlockPos pos, BlockState state) { super(sinkType, pos, state); }

        @Override public long acceptEnergyFromNetwork(Direction side, long voltage, long amperage) {
            if (voltage != getInputVoltage() || amperage > getInputAmperage()) return 0;
            return changeEnergy(voltage * amperage) / voltage;
        }

        @Override public long changeEnergy(long amount) {
            long before = stored;
            stored = Math.clamp(stored + amount, 0, getEnergyCapacity());
            return stored - before;
        }

        @Override public boolean inputsEnergy(Direction side) { return exposed == side; }
        @Override public long getEnergyStored() { return stored; }
        @Override public long getEnergyCapacity() { return 8192L * 256; }
        @Override public long getInputAmperage() { return 256; }
        @Override public long getInputVoltage() { return 8192; }
    }
}
