package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.capability.ILaserContainer;
import com.gregtechceu.gtceu.common.block.LaserPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;
import com.gregtechceu.gtceu.common.item.LaserPipeBlockItem;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeAccess;
import com.gregtechceu.gtceu.common.pipelike.laser.LaserPipeProperties;
import com.gregtechceu.gtceu.common.pipelike.laser.LevelLaserPipeNet;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.capability.FabricLaserLookup;

import com.mojang.serialization.MapCodec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

public final class LaserPipeBlockGameTest implements FabricGameTest, ModInitializer {

    private static final ResourceLocation PIPE_ID = ResourceLocation.fromNamespaceAndPath("gtceu", "normal_laser_pipe");
    private static final ResourceLocation TYPE_ID = ResourceLocation.fromNamespaceAndPath("gtceu", "laser_pipe");
    private static final ResourceLocation ENDPOINT_ID = ResourceLocation.fromNamespaceAndPath(
            "gtceu_fabric_gametest", "laser_endpoint");
    private static final int PAINT = 0x2468AC;
    private static final long VOLTAGE = 8192;
    private static final EndpointBlock ENDPOINT = new EndpointBlock();
    private static BlockEntityType<Endpoint> endpointType;

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, ENDPOINT_ID, ENDPOINT);
        endpointType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ENDPOINT_ID,
                BlockEntityType.Builder.of(Endpoint::new, ENDPOINT).build(null));
        FabricLaserLookup.BLOCK.registerForBlockEntity((endpoint, side) -> side == endpoint.face() ? endpoint : null,
                endpointType);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void registryPlacementDropAndNativeData(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var block = BuiltInRegistries.BLOCK.get(PIPE_ID);
        var item = BuiltInRegistries.ITEM.get(PIPE_ID);
        var type = BuiltInRegistries.BLOCK_ENTITY_TYPE.get(TYPE_ID);
        test.assertTrue(block instanceof LaserPipeBlock && item instanceof LaserPipeBlockItem pipeItem
                        && pipeItem.getBlock() == block && block.asItem() == item,
                "Native laser pipe block/item must be registered and linked under " + PIPE_ID);
        test.assertTrue(type != null && type.isValid(block.defaultBlockState())
                        && !type.isValid(Blocks.STONE.defaultBlockState()),
                "The native laser BE type must support the production pipe, not unrelated blocks");

        // Exact native stripped witness output (run/witness-03), not NBT synthesized by the Fabric writer.
        var nativeTag = TagParser.parseTag("""
                {blockedConnections:0,connections:32,cover:{},id:"gtceu:laser_pipe",paintingColor:2386092,
                x:8461707,y:-58,z:-4819798}
                """);
        var nativePos = new BlockPos(8461707, -58, -4819798);
        var nativePipe = decode(test, nativePos, block.defaultBlockState(), nativeTag);
        test.assertTrue(nativePipe.getPaintingColor() == PAINT && nativePipe.getConnections() == mask(Direction.EAST)
                        && nativePipe.isConnected(Direction.EAST) && !nativePipe.isBlocked(Direction.EAST),
                "Vanilla must decode the native top-level link, blocked-face and paint keys");

        var first = test.absolutePos(new BlockPos(0, 2, 0));
        var second = first.east();
        level.setBlockAndUpdate(first.below(), Blocks.STONE.defaultBlockState());
        withManualMode(true, () -> {
            place(test, first.below(), Direction.UP);
            place(test, first, Direction.EAST);
        });
        var live = pipe(test, first);
        var next = pipe(test, second);
        test.assertTrue(live.getType() == type && !live.isActive() && live.getConnections() == mask(Direction.EAST)
                        && next.getConnections() == mask(Direction.WEST),
                "Item placement against a pipe must open reciprocal faces without activating the texture");
        live.setPaintingColor(PAINT);

        test.runAfterDelay(4, () -> {
            var graph = LevelLaserPipeNet.getOrCreate(level);
            try {
                var net = graph.getNetFromPos(first);
                test.assertTrue(net != null && net == graph.getNetFromPos(second)
                                && net.getNodeAt(first).data == LaserPipeProperties.INSTANCE
                                && net.getNodeAt(first).openConnections == mask(Direction.EAST),
                        "Item placement must produce real joined graph nodes with the native face mask");

                var saved = live.saveWithFullMetadata(level.registryAccess());
                assertNativeTag(test, first, saved);
                var diskTag = saveChunkAndReadPipe(level, first);
                assertNativeTag(test, first, diskTag);
                var decoded = decode(test, first, live.getBlockState(), diskTag);
                test.assertTrue(decoded != live && decoded.getConnections() == live.getConnections()
                                && decoded.getPaintingColor() == PAINT,
                        "The actual world chunk's saved tag must reconstruct a fresh registered laser pipe with its data");

                test.assertTrue(level.destroyBlock(first, true), "Vanilla break rejected the placed production pipe");
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(first), e -> e.getItem().is(item));
                test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
                        "Breaking the production block must drop exactly one registered laser pipe item");
                drops.forEach(Entity::discard);
                test.assertTrue(live.isRemoved() && level.getBlockEntity(first) == null
                                && graph.getNetFromPos(first) == null && graph.getNetFromPos(second) != null,
                        "Break must retire the live BE and remove only its graph node");
            } catch (IOException e) {
                throw new IllegalStateException("Could not read the production pipe from its serialized chunk", e);
            } finally {
                clear(level, first, second, first.below());
            }
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 140)
    public void sidedTransferActivationAndSplit(GameTestHelper test) {
        var level = test.getLevel();
        var left = test.absolutePos(new BlockPos(0, 2, 1));
        var first = left.east();
        var bridge = first.east();
        var last = bridge.east();
        var right = last.east();
        var offAxis = first.north();
        var fromLeft = putEndpoint(level, left, Direction.EAST);
        var fromRight = putEndpoint(level, right, Direction.WEST);
        var offAxisEndpoint = putEndpoint(level, offAxis, Direction.SOUTH);
        withManualMode(true, () -> {
            place(test, left, Direction.EAST);
            place(test, first, Direction.EAST);
            place(test, right, Direction.WEST);
        });
        var a = pipe(test, first);
        var b = pipe(test, bridge);
        var c = pipe(test, last);
        var graph = LevelLaserPipeNet.getOrCreate(level);
        test.runAfterDelay(4, () -> withManualMode(true, () -> {
            var leftNet = graph.getNetFromPos(first);
            var rightNet = graph.getNetFromPos(last);
            test.assertTrue(leftNet != null && leftNet == graph.getNetFromPos(bridge)
                            && rightNet != null && leftNet != rightNet,
                    "Item placement against separate endpoints must leave two distinct real networks");
            test.assertTrue(FabricLaserLookup.BLOCK.find(level, left, Direction.EAST) == fromLeft
                            && FabricLaserLookup.BLOCK.find(level, right, Direction.WEST) == fromRight
                            && FabricLaserLookup.BLOCK.find(level, right, Direction.EAST) == null,
                    "Fixture endpoints must expose their laser capability on the selected face only");
            var ingress = FabricLaserLookup.BLOCK.find(level, first, Direction.WEST);
            test.assertTrue(ingress != null, "Fabric laser lookup must expose the production pipe's west ingress");
            fromLeft.changeEnergy(3 * VOLTAGE);
            test.assertTrue(fromLeft.send() == 0 && fromLeft.getEnergyStored() == 3 * VOLTAGE
                            && fromRight.getEnergyStored() == 0 && !active(level, first),
                    "A disconnected route must not transfer, drain its source, or light the pipe");

            b.setConnection(Direction.EAST, true);
            a.setConnection(Direction.NORTH, true);
            var joined = graph.getNetFromPos(first);
            test.assertTrue(joined != null && joined == graph.getNetFromPos(last) && joined.getAllNodes().size() == 3
                            && b.isConnected(Direction.EAST) && c.isConnected(Direction.WEST)
                            && !a.isConnected(Direction.NORTH),
                    "Opening a straight side must join the real graph reciprocally, without permitting an elbow");
            var wrongIngress = FabricLaserLookup.BLOCK.find(level, first, Direction.NORTH);
            test.assertTrue((wrongIngress == null || wrongIngress.acceptEnergyFromNetwork(Direction.NORTH, VOLTAGE, 1) == 0)
                            && fromRight.getEnergyStored() == 0 && offAxisEndpoint.getEnergyStored() == 0
                            && !active(level, first),
                    "A closed, off-axis ingress must neither transfer nor activate the production pipe");
            test.assertTrue(fromLeft.send() == 3 && fromLeft.getEnergyStored() == 0
                            && fromRight.getEnergyStored() == 3 * VOLTAGE && offAxisEndpoint.getEnergyStored() == 0
                            && active(level, first) && active(level, bridge) && active(level, last),
                    "Three native-voltage packets must reach only the far endpoint and light every production pipe");
            test.assertTrue(fromRight.send(1) == 1 && fromLeft.getEnergyStored() == VOLTAGE
                            && fromRight.getEnergyStored() == 2 * VOLTAGE,
                    "Reverse ingress must route in the opposite direction after the forward route is warm");
        }));

        test.runAfterDelay(90, () -> test.assertTrue(active(level, first) && active(level, bridge) && active(level, last),
                "The transferred laser must still be active before the native 100-tick expiry"));
        test.runAfterDelay(110, () -> {
            try {
                test.assertTrue(!active(level, first) && !active(level, bridge) && !active(level, last),
                        "Every traversed pipe must expire without a further transfer");
                var warm = FabricLaserLookup.BLOCK.find(level, first, Direction.WEST);
                test.assertTrue(warm != null && warm.getEnergyStored() == 2 * VOLTAGE,
                        "The production ingress must have a warm route to the far endpoint before the split");
                level.setBlockAndUpdate(bridge, Blocks.AIR.defaultBlockState());
                var leftNet = graph.getNetFromPos(first);
                var rightNet = graph.getNetFromPos(last);
                test.assertTrue(b.isRemoved() && graph.getNetFromPos(bridge) == null && leftNet != null
                                && rightNet != null && leftNet != rightNet,
                        "Removing the production bridge must split both surviving nodes without graph surgery in the test");
                test.assertTrue(warm.acceptEnergyFromNetwork(Direction.WEST, VOLTAGE, 1) == 0 && fromLeft.send() == 0
                                && fromLeft.getEnergyStored() == VOLTAGE && fromRight.getEnergyStored() == 2 * VOLTAGE
                                && !active(level, first) && !active(level, last),
                        "Neither a held nor newly looked-up ingress may transfer or reactivate after the split");
            } finally {
                clear(level, first, bridge, last, offAxis, left, right);
            }
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void automaticAdjacencyAndWaterlogging(GameTestHelper test) {
        var level = test.getLevel();
        var wet = test.absolutePos(new BlockPos(0, 2, 0));
        var dry = wet.east();
        var target = dry.east();
        level.setBlockAndUpdate(wet.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(dry.below(), Blocks.STONE.defaultBlockState());
        withManualMode(false, () -> {
            level.setBlock(wet, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            place(test, wet.below(), Direction.UP);
            // Click the floor, not the neighboring pipe. This must take the automatic adjacency path.
            place(test, dry.below(), Direction.UP);
        });
        var wetPipe = pipe(test, wet);
        var dryPipe = pipe(test, dry);
        test.assertTrue(level.getBlockState(wet).getValue(BlockStateProperties.WATERLOGGED)
                        && level.getFluidState(wet).is(Fluids.WATER) && level.getFluidState(wet).isSource()
                        && !level.getBlockState(dry).getValue(BlockStateProperties.WATERLOGGED),
                "The placed production pipe must keep the source water only at the wet position");

        test.runAfterDelay(4, () -> withManualMode(false, () -> {
            try {
                var graph = LevelLaserPipeNet.getOrCreate(level);
                var net = graph.getNetFromPos(wet);
                test.assertTrue(net != null && net == graph.getNetFromPos(dry)
                                && wetPipe.isConnected(Direction.EAST) && dryPipe.isConnected(Direction.WEST),
                        "Adjacent item-placed pipes must connect in automatic mode without a side click or direct BE call");

                putEndpoint(level, target, Direction.EAST);
                test.assertTrue(!dryPipe.isConnected(Direction.EAST) && net.getNodeAt(dry).isBlocked(Direction.EAST),
                        "A neighboring provider exposing the wrong face must not open the pipe");
                level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
                putEndpoint(level, target, Direction.WEST);
                test.assertTrue(dryPipe.isConnected(Direction.EAST) && !net.getNodeAt(dry).isBlocked(Direction.EAST),
                        "Adding an inward-facing provider must open the adjacent end through vanilla neighbor updates");
                level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
                test.assertTrue(!dryPipe.isConnected(Direction.EAST) && net.getNodeAt(dry).isBlocked(Direction.EAST),
                        "Vanilla removal of the adjacent provider must close the pipe and its graph face");

                level.destroyBlock(wet, false);
                test.assertTrue(level.getFluidState(wet).is(Fluids.WATER) && level.getFluidState(wet).isSource()
                                && graph.getNetFromPos(wet) == null && !dryPipe.isConnected(Direction.WEST),
                        "Removing a waterlogged pipe must leave source water, remove its node and close the neighbor");
            } finally {
                clear(level, wet, dry, target, wet.below(), dry.below());
            }
            test.succeed();
        }));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void outputNeighborDispatchInvalidatesOnlyAdjacentPipe(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(0, 2, 0));
        var right = pos.east();
        putEndpoint(level, right, Direction.WEST);
        withManualMode(true, () -> place(test, right, Direction.WEST));
        var installed = pipe(test, pos);

        test.runAfterDelay(4, () -> {
            try {
                var net = installed.getLaserPipeNet();
                test.assertTrue(net != null && installed.isConnected(Direction.EAST), "Expected a live output route");
                var warm = net.getNetData(pos, Direction.WEST);
                test.assertTrue(warm != null && warm == net.getNetData(pos, Direction.WEST),
                        "The actual F08 walker must cache its route before output notifications");

                level.updateNeighbourForOutputSignal(right.east(), Blocks.COMPARATOR);
                test.assertTrue(warm == net.getNetData(pos, Direction.WEST),
                        "Comparator updates two blocks away must not dispatch the pipe extension");

                level.updateNeighbourForOutputSignal(right, Blocks.COMPARATOR);
                var horizontal = net.getNetData(pos, Direction.WEST);
                test.assertTrue(horizontal != null && horizontal != warm &&
                                horizontal == net.getNetData(pos, Direction.WEST),
                        "Adjacent output signal must invalidate the cached route without a block replacement");

                level.updateNeighbourForOutputSignal(pos.above(), Blocks.COMPARATOR);
                var vertical = net.getNetData(pos, Direction.WEST);
                test.assertTrue(vertical != null && vertical != horizontal &&
                                vertical == net.getNetData(pos, Direction.WEST),
                        "Vertical output changes must reach the pipe too and allow a fresh route in the same tick");
            } finally {
                clear(level, pos, right);
            }
            test.succeed();
        });
    }

    private static CompoundTag saveChunkAndReadPipe(ServerLevel level, BlockPos pipePos) throws IOException {
        // Use a real loaded LevelChunk and a separate vanilla region file. Do not overwrite the live chunk,
        // force unload or deserialize a duplicate into the live POI/light engines.
        var chunk = level.getChunkAt(pipePos);
        var chunkPos = chunk.getPos();
        var saved = ChunkSerializer.write(level, chunk);
        var dir = Files.createTempDirectory(level.getServer().getWorldPath(LevelResource.ROOT), "laser-pipe-test-");
        var path = dir.resolve("r." + chunkPos.getRegionX() + "." + chunkPos.getRegionZ() + ".mca");
        var info = new RegionStorageInfo("laser-pipe-test", level.dimension(), "chunk");
        try {
            try (var region = new RegionFile(info, path, dir, false);
                    var output = region.getChunkDataOutputStream(chunkPos)) {
                NbtIo.write(saved, output);
            }
            try (var region = new RegionFile(info, path, dir, false);
                    var input = region.getChunkDataInputStream(chunkPos)) {
                if (input == null) throw new IOException("Test region did not retain the chunk");
                var entries = NbtIo.read(input, NbtAccounter.unlimitedHeap()).getList("block_entities", Tag.TAG_COMPOUND);
                for (int i = 0; i < entries.size(); i++) {
                    var entry = entries.getCompound(i);
                    if (entry.getInt("x") == pipePos.getX() && entry.getInt("y") == pipePos.getY()
                            && entry.getInt("z") == pipePos.getZ()) return entry;
                }
                throw new IOException("Serialized world chunk did not contain the pipe at " + pipePos);
            }
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }

    private static void assertNativeTag(GameTestHelper test, BlockPos pos, CompoundTag tag) {
        test.assertTrue(TYPE_ID.toString().equals(tag.getString("id")) && tag.getInt("x") == pos.getX()
                        && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ()
                        && tag.contains("connections", Tag.TAG_INT) && tag.getInt("connections") == mask(Direction.EAST)
                        && tag.contains("blockedConnections", Tag.TAG_INT) && tag.getInt("blockedConnections") == 0
                        && tag.contains("paintingColor", Tag.TAG_INT) && tag.getInt("paintingColor") == PAINT
                        && tag.contains("cover", Tag.TAG_COMPOUND) && tag.getCompound("cover").isEmpty(),
                "Production BE save must match the native ID, coordinates and top-level data keys: " + tag);
    }

    private static LaserPipeBlockEntity decode(GameTestHelper test, BlockPos pos, BlockState state, CompoundTag tag) {
        var decoded = BlockEntity.loadStatic(pos, state, tag, test.getLevel().registryAccess());
        test.assertTrue(decoded instanceof LaserPipeBlockEntity && decoded.getBlockPos().equals(pos)
                        && decoded.getType() == BuiltInRegistries.BLOCK_ENTITY_TYPE.get(TYPE_ID),
                "Vanilla BE decoding must construct the registered production laser pipe at " + pos);
        return (LaserPipeBlockEntity) decoded;
    }

    private static LaserPipeBlockEntity pipe(GameTestHelper test, BlockPos pos) {
        var be = test.getLevel().getBlockEntity(pos);
        test.assertTrue(be instanceof LaserPipeBlockEntity && be instanceof LaserPipeAccess access && access.self() == be
                        && be.getLevel() == test.getLevel() && !be.isRemoved(),
                "Expected a live production laser pipe BE at " + pos);
        return (LaserPipeBlockEntity) be;
    }

    private static boolean active(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(GTBlockStateProperties.ACTIVE);
    }

    private static int mask(Direction side) {
        return 1 << side.ordinal();
    }

    private static void place(GameTestHelper test, BlockPos against, Direction face) {
        var item = (LaserPipeBlockItem) BuiltInRegistries.ITEM.get(PIPE_ID);
        var stack = new ItemStack(item);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(Vec3.atCenterOf(against).relative(face, 0.5), face, against, false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
        test.assertTrue(item.place(context).consumesAction() && stack.isEmpty(),
                "Survival item placement must succeed and consume one pipe against " + against + " on " + face);
        test.assertTrue(test.getLevel().getBlockState(against.relative(face)).is(item.getBlock()),
                "The production block must occupy the clicked face's adjacent position");
    }

    private static void withManualMode(boolean manual, Runnable action) {
        // Never leave a global configuration change across GameTest ticks or failures.
        var machines = ConfigHolder.INSTANCE.machines;
        boolean previous = machines.gt6StylePipesCables;
        machines.gt6StylePipesCables = manual;
        try {
            action.run();
        } finally {
            machines.gt6StylePipesCables = previous;
        }
    }

    private static void clear(ServerLevel level, BlockPos... positions) {
        for (var pos : positions) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }

    private static Endpoint putEndpoint(ServerLevel level, BlockPos pos, Direction face) {
        level.setBlockAndUpdate(pos, ENDPOINT.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, face));
        return (Endpoint) level.getBlockEntity(pos);
    }

    private static final class EndpointBlock extends HorizontalDirectionalBlock implements EntityBlock {

        EndpointBlock() {
            this(Properties.of().noLootTable());
        }

        private EndpointBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MapCodec<EndpointBlock> codec() {
            return simpleCodec(EndpointBlock::new);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Endpoint(pos, state);
        }
    }

    private static final class Endpoint extends BlockEntity implements ILaserContainer {

        private long stored;

        Endpoint(BlockPos pos, BlockState state) {
            super(endpointType, pos, state);
        }

        Direction face() {
            return getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        }

        long send() {
            return send(stored / VOLTAGE);
        }

        long send(long packets) {
            var side = face();
            var ingress = side.getOpposite();
            var route = FabricLaserLookup.BLOCK.find(getLevel(), getBlockPos().relative(side), ingress);
            if (route == null || !route.inputsEnergy(ingress)) return 0;
            var accepted = route.acceptEnergyFromNetwork(ingress, VOLTAGE, Math.min(stored / VOLTAGE, packets));
            stored -= accepted * VOLTAGE;
            return accepted;
        }

        @Override
        public long acceptEnergyFromNetwork(Direction side, long voltage, long amperage) {
            if (!inputsEnergy(side) || voltage != getInputVoltage() || amperage > getInputAmperage()) return 0;
            var accepted = Math.min(amperage, (getEnergyCapacity() - stored) / voltage);
            stored += accepted * voltage;
            return accepted;
        }

        @Override
        public long changeEnergy(long amount) {
            long before = stored;
            stored = Math.clamp(stored + amount, 0, getEnergyCapacity());
            return stored - before;
        }

        @Override public boolean inputsEnergy(Direction side) { return side == face(); }
        @Override public boolean outputsEnergy(Direction side) { return side == face(); }
        @Override public long getEnergyStored() { return stored; }
        @Override public long getEnergyCapacity() { return VOLTAGE * getInputAmperage(); }
        @Override public long getInputAmperage() { return 256; }
        @Override public long getInputVoltage() { return VOLTAGE; }
    }
}
