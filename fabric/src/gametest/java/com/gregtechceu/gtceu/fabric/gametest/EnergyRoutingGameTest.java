package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;
import com.gregtechceu.gtceu.fabric.registry.FabricEnergyRouting;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

public final class EnergyRoutingGameTest implements FabricGameTest, ModInitializer {

    private static final ResourceLocation FIXTURE_ID =
            ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "routing_energy_endpoint");
    private static EndpointBlock endpoint;
    private static BlockEntityType<Endpoint> type;

    @Override
    public void onInitialize() {
        endpoint = Registry.register(BuiltInRegistries.BLOCK, FIXTURE_ID, new EndpointBlock());
        type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, FIXTURE_ID,
                BlockEntityType.Builder.of(Endpoint::new, endpoint).build(null));
        FabricEuStorage.SIDED.registerForBlockEntity((be, side) -> side == be.face && be.nativeEu ? be.eu : null, type);
        EnergyStorage.SIDED.registerForBlockEntity((be, side) -> side == be.face && be.exposeFe ? be.fe : null, type);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void copperCableConservesPacketsAndRollsBackBudgets(GameTestHelper test) {
        var level = test.getLevel();
        var start = cable(test, 1, 0);
        var middle = cable(test, 2, 0);
        var tip = cable(test, 2, 1);
        var source = putEndpoint(level, start.west(), Direction.EAST);
        var sink = putEndpoint(level, tip.south(), Direction.NORTH);
        var sideSource = putEndpoint(level, middle.east(), Direction.WEST);
        source.eu.stored = 256;
        source.eu.allowInsert = false;
        sideSource.eu.stored = 128;
        sideSource.eu.allowInsert = false;
        var port = findPort(test, start, Direction.WEST);
        var competingPort = findPort(test, middle, Direction.EAST);
        test.assertTrue(port.getCapacityEu() == 0 && port.getStoredEu() == 0, "A cable is not a battery");
        try (var tx = Transaction.openOuter()) {
            test.assertTrue(port.extract(128, 1, tx) == 0, "A cable port never exports buffered energy");
            test.assertTrue(port.insert(129, 1, tx) == 0 && port.insert(6, 1, tx) == 0 &&
                    port.insert(32, 0, tx) == 0 && port.insert(-1, 1, tx) == 0,
                    "Reject overvoltage, fully dissipated, zero-amp, and invalid packets");
        }

        test.assertTrue(move(source.eu, port, 128, Long.MAX_VALUE, false) == 1 &&
                        source.eu.stored == 256 && sink.eu.stored == 0,
                "Aborting the outer transaction restores source, destination and each cable reservation");
        test.assertTrue(move(source.eu, port, 128, Long.MAX_VALUE, true) == 1 &&
                        source.eu.stored == 128 && sink.eu.stored == 122,
                "One 128 EU packet over three cables delivers 122 EU; the difference is six EU of cable loss");
        test.assertTrue(move(sideSource.eu, competingPort, 128, 1, true) == 0 && sideSource.eu.stored == 128,
                "A different ingress cannot exceed the amp budget of the shared path in the same tick");
        test.runAfterDelay(2, () -> {
            test.assertTrue(move(sideSource.eu, competingPort, 128, 1, true) == 1 &&
                            sideSource.eu.stored == 0 && sink.eu.stored == 246,
                    "Next tick restores the budget; two remaining cables dissipate four EU");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void shutterUpdatesCachedIngressAndSurvivesBlockStateRoundTrip(GameTestHelper test) {
        var level = test.getLevel();
        var start = cable(test, 1, 0);
        var sink = putEndpoint(level, start.east(), Direction.WEST);
        var cached = findPort(test, start, Direction.WEST);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        mount(test, player, start, Direction.WEST);
        test.assertTrue(FabricEuStorage.SIDED.find(level, start, Direction.WEST) == null &&
                        FabricEuStorage.SIDED.find(level, start, Direction.EAST) != null,
                "A closed shutter hides only the mounted EU face from fresh lookups");
        test.assertTrue(offer(cached, 32, true) == 0 && sink.eu.stored == 0,
                "Cached ingress cannot bypass a shutter mounted after lookup");

        operate(test, player, start, Direction.WEST, false);
        test.assertTrue(findPort(test, start, Direction.WEST) == cached && offer(cached, 32, false) == 1,
                "Opening the same shutter re-enables the original port object");
        operate(test, player, start, Direction.WEST, false);
        test.assertTrue(offer(cached, 32, true) == 0, "Closing again affects the cached port immediately");
        // A state saved by the normal block-state codec retains the shutter and its mode independently of the BE.
        var closed = level.getBlockState(start);
        var encoded = net.minecraft.nbt.NbtUtils.writeBlockState(closed);
        var decoded = net.minecraft.nbt.NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), encoded);
        test.assertTrue(decoded == closed, "Native block-state codec round trips the mounted, closed shutter");

        operate(test, player, start, Direction.WEST, true);
        test.assertTrue(offer(cached, 32, true) == 1 && sink.eu.stored == 30,
                "Removing the shutter opens the old port and only cable loss is incurred");
        level.setBlockAndUpdate(start, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(start, FabricEnergyRouting.CABLE.get().defaultBlockState());
        test.assertTrue(offer(cached, 32, true) == 0 && findPort(test, start, Direction.WEST) != cached &&
                        offer(findPort(test, start, Direction.WEST), 32, true) == 1 && sink.eu.stored == 60,
                "Replacing a cable invalidates the old port, even at the same position and same block type");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void shutterStopsBothInternalHopsAndTerminalTransfer(GameTestHelper test) {
        var level = test.getLevel();
        var start = cable(test, 1, 0);
        var tip = cable(test, 2, 0);
        var sink = putEndpoint(level, tip.east(), Direction.WEST);
        var cached = findPort(test, start, Direction.WEST);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        mount(test, player, tip, Direction.WEST);
        test.assertTrue(offer(cached, 32, true) == 0, "Closed receiving cable face stops the internal hop");
        operate(test, player, tip, Direction.WEST, true);
        mount(test, player, start, Direction.EAST);
        test.assertTrue(offer(cached, 32, true) == 0, "Closed sending cable face stops the internal hop");
        operate(test, player, start, Direction.EAST, true);
        mount(test, player, tip, Direction.EAST);
        test.assertTrue(offer(cached, 32, true) == 0 && sink.eu.stored == 0,
                "Closed terminal shutter stops forwarding and failed routes do not consume the amp budget");
        operate(test, player, tip, Direction.EAST, false);
        sink.face = Direction.EAST;
        test.assertTrue(offer(cached, 32, true) == 0, "EU endpoint must accept the actual face toward the cable");
        sink.face = Direction.WEST;
        test.assertTrue(offer(cached, 32, true) == 1 && sink.eu.stored == 28,
                "Cached ingress finds the just-unblocked route and pays the loss of both cables");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void cablesHaveNoFePortAndOnlyGatedTerminalConversion(GameTestHelper test) {
        var level = test.getLevel();
        var start = cable(test, 1, 0);
        var sink = putEndpoint(level, start.east(), Direction.WEST);
        sink.nativeEu = false;
        sink.exposeFe = true;
        var cached = findPort(test, start, Direction.WEST);
        var settings = ConfigHolder.INSTANCE.compat.energy;
        boolean previousBridge = settings.nativeEUToFE;
        int previousRatio = settings.euToFeRatio;
        try {
            settings.euToFeRatio = 3;
            settings.nativeEUToFE = false;
            test.assertTrue(FabricEuStorage.SIDED.find(level, start.east(), Direction.WEST) == null &&
                            offer(cached, 32, true) == 0 && sink.fe.amount == 0,
                    "Raw EU lookup never finds an FE-only target, and the cable does not convert with bridge off");
            settings.nativeEUToFE = true;
            for (var side : Direction.values()) {
                test.assertTrue(EnergyStorage.SIDED.find(level, start, side) == null,
                        "Bridge on still exposes no Team Reborn port on the cable");
            }
            var player = test.makeMockPlayer(GameType.SURVIVAL);
            mount(test, player, start, Direction.EAST);
            test.assertTrue(offer(cached, 32, true) == 0 && sink.fe.amount == 0,
                    "The compatibility helper cannot bypass a closed output shutter");
            operate(test, player, start, Direction.EAST, false);
            test.assertTrue(offer(cached, 32, false) == 1 && sink.fe.amount == 0,
                    "Gated terminal FE conversion rolls back with the native cable transfer");
            settings.nativeEUToFE = false;
            test.assertTrue(offer(cached, 32, true) == 0 && sink.fe.amount == 0,
                    "Turning the bridge off again takes effect for a cached cable port");
            settings.nativeEUToFE = true;
            sink.nativeEu = true;
            test.assertTrue(offer(cached, 32, false) == 1 && sink.eu.stored == 0 && sink.fe.amount == 0,
                    "A dual-protocol endpoint routes transactionally using its native EU input");
            sink.eu.stored = sink.eu.getCapacityEu();
            test.assertTrue(offer(cached, 32, true) == 0 && sink.fe.amount == 0,
                    "A full native port takes precedence; no conversion retry through that endpoint's FE port");
            sink.nativeEu = false;
            test.assertTrue(offer(cached, 32, true) == 1 && sink.fe.amount == 90,
                    "Bridge on delivers one (32 minus 2) EU packet at three FE/EU");
        } finally {
            settings.nativeEUToFE = previousBridge;
            settings.euToFeRatio = previousRatio;
        }
        test.succeed();
    }

    private static BlockPos cable(GameTestHelper test, int x, int z) {
        var pos = test.absolutePos(new BlockPos(x, 1, z));
        test.getLevel().setBlockAndUpdate(pos, FabricEnergyRouting.CABLE.get().defaultBlockState());
        return pos;
    }

    private static Endpoint putEndpoint(ServerLevel level, BlockPos pos, Direction face) {
        level.setBlockAndUpdate(pos, endpoint.defaultBlockState());
        var entity = (Endpoint) level.getBlockEntity(pos);
        entity.face = face;
        return entity;
    }

    private static FabricEuStorage findPort(GameTestHelper test, BlockPos pos, Direction face) {
        var port = FabricEuStorage.SIDED.find(test.getLevel(), pos, face);
        test.assertTrue(port != null, "Expected production copper-cable port at " + pos + " on " + face);
        return port;
    }

    private static void mount(GameTestHelper test, Player player, BlockPos pos, Direction face) {
        var stack = new ItemStack(FabricEnergyRouting.SHUTTER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var level = test.getLevel();
        test.assertTrue(level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND,
                hit(pos, face)).consumesAction() && stack.isEmpty(), "Survival mounting consumes a real shutter module");
    }

    private static void operate(GameTestHelper test, Player player, BlockPos pos, Direction face, boolean remove) {
        var level = test.getLevel();
        player.setShiftKeyDown(remove);
        test.assertTrue(level.getBlockState(pos).useWithoutItem(level, player, hit(pos, face)).consumesAction(),
                "Empty-hand interaction must operate the mounted shutter");
        player.setShiftKeyDown(false);
    }

    private static BlockHitResult hit(BlockPos pos, Direction face) {
        return new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
    }

    private static long offer(FabricEuStorage target, long voltage, boolean commit) {
        try (var tx = Transaction.openOuter()) {
            long accepted = target.insert(voltage, 1, tx);
            if (commit) tx.commit();
            return accepted;
        }
    }

    private static long move(FabricEuStorage source, FabricEuStorage cable, long voltage, long maxAmps, boolean commit) {
        try (var tx = Transaction.openOuter()) {
            long accepted = cable.insert(voltage, Math.min(maxAmps, source.getStoredEu() / voltage), tx);
            if (accepted > 0 && source.extract(voltage, accepted, tx) != accepted) return 0;
            if (commit) tx.commit();
            return accepted;
        }
    }

    private static final class EndpointBlock extends Block implements EntityBlock {

        EndpointBlock() {
            super(Properties.of().noLootTable());
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Endpoint(pos, state);
        }
    }

    private static final class Endpoint extends BlockEntity {

        private final EuFixture eu = new EuFixture();
        private final SimpleEnergyStorage fe = new SimpleEnergyStorage(512, 512, 0);
        private Direction face;
        private boolean nativeEu = true;
        private boolean exposeFe;

        Endpoint(BlockPos pos, BlockState state) {
            super(type, pos, state);
        }
    }

    private static final class EuFixture extends SnapshotParticipant<Long> implements FabricEuStorage {

        private long stored;
        private boolean allowInsert = true;

        @Override
        public long insert(long voltage, long amperage, TransactionContext tx) {
            if (!allowInsert || voltage <= 0 || amperage <= 0) return 0;
            long accepted = Math.min(amperage, (getCapacityEu() - stored) / voltage);
            if (accepted == 0) return 0;
            updateSnapshots(tx);
            stored += voltage * accepted;
            return accepted;
        }

        @Override
        public long extract(long voltage, long amperage, TransactionContext tx) {
            if (voltage <= 0 || amperage <= 0) return 0;
            long accepted = Math.min(amperage, stored / voltage);
            if (accepted == 0) return 0;
            updateSnapshots(tx);
            stored -= voltage * accepted;
            return accepted;
        }

        @Override
        public long getStoredEu() {
            return stored;
        }

        @Override
        public long getCapacityEu() {
            return 512;
        }

        @Override
        protected Long createSnapshot() {
            return stored;
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            stored = snapshot;
        }
    }
}
