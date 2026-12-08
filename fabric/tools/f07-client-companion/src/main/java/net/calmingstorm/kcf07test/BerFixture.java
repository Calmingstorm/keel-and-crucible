package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;
import com.gregtechceu.gtceu.fabric.render.RenderSnapshotBlockEntity;
import com.gregtechceu.gtceu.fabric.render.ber.BoilerPartVisual;
import com.gregtechceu.gtceu.fabric.render.ber.CentralMonitorProjection;
import com.gregtechceu.gtceu.fabric.render.ber.FluidAreaRenderState;
import com.gregtechceu.gtceu.fabric.render.ber.FusionRingProjection;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot;
import com.gregtechceu.gtceu.fabric.render.ber.RotorHolderVisualState;
import com.gregtechceu.gtceu.fabric.render.ber.TankRenderState;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Disposable integrated-world fixture. Never registered by the production mod. */
public final class BerFixture {

    private static final BlockPos TANK_POS = new BlockPos(5, 100, 0);
    private static final BlockPos CHEST_POS = new BlockPos(7, 100, 0);
    private static final BlockPos SUPER_POS = new BlockPos(3, 100, 0);
    private static final BlockPos DRUM_POS = new BlockPos(9, 100, 0);
    private static final BlockPos ROTOR_POS = new BlockPos(19, 102, 0);
    private static final BlockPos BOILER_POS = new BlockPos(24, 101, 0);
    private static final BlockPos MONITOR_POS = new BlockPos(29, 100, 0);
    private static final BlockPos FUSION_POS = new BlockPos(35, 100, 0);
    private static final BlockPos AREA_POS = new BlockPos(53, 100, 0);

    static final Block TANK = fixture("ber_tank");
    static final Block SUPER = fixture("ber_super_tank");
    static final Block CHEST = fixture("ber_chest");
    static final Block ROTOR = fixture("ber_rotor");
    static final Block MONITOR = fixture("ber_monitor");
    static final Block FUSION = fixture("ber_fusion");
    static final Block AREA = fixture("ber_area");
    static final Block DRUM = fixture("ber_drum");
    private static final Block BOILER_CASING = plain("ber_boiler_casing");
    private static final Block BOILER_IDLE = plain("ber_boiler_idle");
    private static final Block BOILER_ACTIVE = plain("ber_boiler_active");

    static final BlockEntityType<Entity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Scene.id("ber_fixture"), BlockEntityType.Builder.of(Entity::new,
                    TANK, SUPER, CHEST, DRUM, ROTOR, MONITOR, FUSION, AREA).build(null));

    static Consumer<Entity> onClientSnapshot = entity -> {};

    private BerFixture() {}

    private static Block fixture(String name) {
        return Registry.register(BuiltInRegistries.BLOCK, Scene.id(name), new FixtureBlock(BlockBehaviour.Properties.of().noOcclusion()));
    }

    private static Block plain(String name) {
        return Registry.register(BuiltInRegistries.BLOCK, Scene.id(name), new Block(BlockBehaviour.Properties.of().noOcclusion()));
    }

    public static void install() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            var root = Commands.literal("k11ber").requires(s -> s.hasPermission(2));
            root.then(Commands.literal("setup").executes(c -> setup(c.getSource())));
            mode(root, "tank", TANK_POS, Set.of("empty", "partial", "full", "lava", "locked"));
            mode(root, "super", SUPER_POS, Set.of("empty", "partial", "full", "lava", "locked"));
            mode(root, "chest", CHEST_POS, Set.of("empty", "diamond", "locked"));
            mode(root, "drum", DRUM_POS, Set.of("empty", "partial"));
            mode(root, "rotor", ROTOR_POS, Set.of("empty", "idle", "working", "emissive"));
            mode(root, "monitor", MONITOR_POS, Set.of("idle", "working"));
            mode(root, "fusion", FUSION_POS, Set.of("idle", "working"));
            mode(root, "area", AREA_POS, Set.of("idle", "working"));
            root.then(Commands.literal("boiler")
                    .then(Commands.literal("idle").executes(c -> boiler(c.getSource(), false)))
                    .then(Commands.literal("working").executes(c -> boiler(c.getSource(), true))));
            dispatcher.register(root);
        });
    }

    private static void mode(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> root,
                             String command, BlockPos pos, Set<String> modes) {
        root.then(Commands.literal(command).then(Commands.argument("mode", StringArgumentType.word()).executes(c -> {
            String value = StringArgumentType.getString(c, "mode");
            if (!modes.contains(value)) {
                c.getSource().sendFailure(Component.literal("Expected " + modes));
                return 0;
            }
            if (!(c.getSource().getLevel().getBlockEntity(pos) instanceof Entity entity)) {
                c.getSource().sendFailure(Component.literal("Run /k11ber setup first"));
                return 0;
            }
            entity.setMode(value);
            return done(c.getSource(), command + " " + value);
        })));
    }

    public static int setup(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        for (int x = 13; x <= 61; x++) for (int z = -16; z <= 11; z++) {
            level.setBlock(new BlockPos(x, 99, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 100; y <= 106; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        place(level, TANK_POS, TANK, "empty");
        place(level, CHEST_POS, CHEST, "empty");
        place(level, SUPER_POS, SUPER, "empty");
        place(level, DRUM_POS, DRUM, "empty");
        place(level, ROTOR_POS, ROTOR, "empty");
        place(level, MONITOR_POS, MONITOR, "idle");
        // Dark background behind the monitor modules, not a synthetic screen texture.
        for (int x = 1; x <= 3; x++) for (int y = 0; y <= 1; y++) {
            level.setBlockAndUpdate(MONITOR_POS.offset(-x, y, 0), Blocks.BLACK_CONCRETE.defaultBlockState());
        }
        place(level, FUSION_POS, FUSION, "idle");
        place(level, AREA_POS, AREA, "idle");
        boiler(source, false);
        return done(source, "setup");
    }

    private static void place(ServerLevel level, BlockPos pos, Block block, String mode) {
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof Entity entity) entity.setMode(mode);
    }

    private static int boiler(CommandSourceStack source, boolean active) {
        var projection = new BoilerPartVisual(BOILER_CASING.defaultBlockState(),
                BOILER_IDLE.defaultBlockState(), BOILER_ACTIVE.defaultBlockState());
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int z = 0; z < 2; z++) {
            var pos = BOILER_POS.offset(dx, dy, z);
            source.getLevel().setBlockAndUpdate(pos, projection.stateFor(BOILER_POS, pos, Direction.DOWN, active));
        }
        return done(source, "boiler " + (active ? "working" : "idle"));
    }

    private static int done(CommandSourceStack source, String line) {
        source.sendSuccess(() -> Component.literal("K11 BER " + line), false);
        return 1;
    }

    static final class Entity extends BlockEntity implements RenderSnapshotBlockEntity,
            CentralMonitorProjection.Provider, FusionRingProjection.Provider {
        private String mode = "empty";
        private volatile BlockRenderSnapshot snapshot = BlockRenderSnapshot.EMPTY;

        Entity(BlockPos pos, BlockState state) { super(ENTITY, pos, state); }

        String mode() { return mode; }

        TankRenderState tank() {
            if (!getBlockState().is(TANK) && !getBlockState().is(SUPER)) return null;
            long capacity = (getBlockState().is(SUPER) ? 4_000L : 64_000L) * FluidConstants.BUCKET;
            long amount = switch (mode) {
                case "partial", "lava" -> capacity / 8 * 3;
                case "full" -> capacity;
                default -> 0L;
            };
            var stored = amount == 0 ? FluidVariant.blank() : FluidVariant.of(mode.equals("lava") ? Fluids.LAVA : Fluids.WATER);
            var locked = mode.equals("locked") ? FluidVariant.of(Fluids.WATER) : FluidVariant.blank();
            return new TankRenderState(Direction.NORTH, Direction.UP, stored, amount, capacity, locked, false, false);
        }

        MachineDetailSnapshot detail() {
            if (!getBlockState().is(CHEST)) return null;
            return new MachineDetailSnapshot.QuantumChest(Direction.NORTH, Direction.UP,
                    mode.equals("diamond") ? new ItemStack(Items.DIAMOND) : ItemStack.EMPTY,
                    mode.equals("diamond") ? 32 : 0,
                    mode.equals("locked") ? new ItemStack(Items.DIAMOND) : ItemStack.EMPTY, false);
        }

        @Override public CentralMonitorProjection centralMonitorProjection() {
            if (!getBlockState().is(MONITOR)) return new CentralMonitorProjection(false, false, Direction.NORTH,
                    0, 0, List.of(), List.of());
            return new CentralMonitorProjection(true, mode.equals("working"), Direction.NORTH, 0, 1,
                    List.of(MONITOR_POS.offset(-3, 0, 0), MONITOR_POS.offset(-1, 1, 0)),
                    List.of(new CentralMonitorProjection.Group(List.of(new BlockPos(1, 0, 0), new BlockPos(2, 0, 0),
                            new BlockPos(3, 0, 0), new BlockPos(1, 1, 0), new BlockPos(2, 1, 0), new BlockPos(3, 1, 0)),
                            List.of(new CentralMonitorProjection.Text(1, List.of(Component.literal("Keel & Crucible"),
                                    Component.literal("K11  |  Online")))))));
        }

        @Override public FusionRingProjection fusionRingProjection() {
            return new FusionRingProjection(getBlockState().is(FUSION) && mode.equals("working"),
                    0xff47a9fb, getLevel() == null ? 0 : getLevel().getGameTime(), Direction.SOUTH, Direction.Axis.Y);
        }

        FluidAreaRenderState area() {
            if (!getBlockState().is(AREA)) return null;
            return FluidAreaRenderState.project(true, mode.equals("working"),
                    List.of(new BlockPos(-4, 0, 0), new BlockPos(-3, 0, 0), new BlockPos(-2, 0, 0),
                            new BlockPos(-4, 0, 1), new BlockPos(-3, 0, 1), new BlockPos(-2, 0, 1)),
                    Direction.NORTH, Direction.UP, false, List.of(), FluidVariant.blank(),
                    FluidVariant.of(Fluids.WATER), FluidAreaRenderState.PlaneStyle.STOCK);
        }

        @Override public BlockRenderSnapshot getRenderData() { return snapshot; }

        private void setMode(String value) {
            publish(value);
            setChanged();
            if (getLevel() instanceof ServerLevel level) level.getChunkSource().blockChanged(getBlockPos());
        }

        private void publish(String value) {
            mode = value;
            var base = new BlockRenderSnapshot(Map.of("recipe_logic_status", mode.equals("working") ? "working" : "idle"),
                    getBlockState().is(DRUM) ? 0xffc370 : -1, 0, 0, Map.of(), null);
            snapshot = getBlockState().is(ROTOR) ? RotorHolderVisualState.project(true, !mode.equals("empty"),
                    mode.equals("working") || mode.equals("emissive") ? 1 : 0, mode.equals("emissive")).applyTo(base) : base;
            onClientSnapshot.accept(this);
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putString("mode", mode);
            // Negative control: synchronize/persist contents but deliberately do not bind a renderer.
            if (getBlockState().is(DRUM) && mode.equals("partial")) {
                tag.putString("fixture_fluid", "minecraft:water");
                tag.putLong("fixture_droplets", 16 * FluidConstants.BUCKET);
            }
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            publish(tag.getString("mode"));
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveWithoutMetadata(registries);
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    private static final class FixtureBlock extends BaseEntityBlock {
        private static final MapCodec<FixtureBlock> CODEC = simpleCodec(FixtureBlock::new);
        FixtureBlock(Properties properties) { super(properties); }
        @Override protected MapCodec<FixtureBlock> codec() { return CODEC; }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }
    }
}
