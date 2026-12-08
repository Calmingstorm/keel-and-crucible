package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;
import com.gregtechceu.gtceu.fabric.render.RenderSnapshotBlockEntity;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.MapCodec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Source of disposable snapshots, not a port of placement, energy, recipe or pipe gameplay. */
public final class Scene implements ModInitializer {
    static final Logger LOG = LoggerFactory.getLogger("kc-f07-test");
    private static final BlockPos EBF_POS = new BlockPos(0, 100, 0);
    private static final BlockPos PIPE_POS = new BlockPos(9, 100, 1);
    private static final BlockPos CORNER = new BlockPos(-4, 102, 0);
    private static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final Block CASING = plain("casing");
    private static final Block COIL = register("coil", new CoilBlock(BlockBehaviour.Properties.of()));
    private static final Block INPUT = plain("input");
    private static final Block OUTPUT = plain("output");
    private static final Block ENERGY = plain("energy");
    private static final Block MAINTENANCE = plain("maintenance");
    private static final Block MUFFLER = plain("muffler");
    private static final Block EBF = register("ebf", new SnapshotBlock(BlockBehaviour.Properties.of()));
    private static final Block TANK = register("tank", new Block(BlockBehaviour.Properties.of().noOcclusion()));
    private static final Block BLOOM_LAMP = plain("k11_lamp");
    private static final Block BLOOM_LAMP_ON = plain("k11_lamp_on");
    private static final Block BLOOM_LAMP_OFF = plain("k11_lamp_off");
    static final Block PIPE = register("pipe", new SnapshotBlock(BlockBehaviour.Properties.of().noOcclusion()));
    private static final BlockEntityType<SnapshotEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            id("scene_snapshot"), BlockEntityType.Builder.of(SnapshotEntity::new, EBF, PIPE).build(null));
    static final Item EBF_ITEM = registerItem("ebf", new BlockItem(EBF, new Item.Properties()));
    static final Item PIPE_ITEM = registerItem("pipe", new BlockItem(PIPE, new Item.Properties()));
    static final Item FACADE_ITEM = registerItem("facade", new Item(new Item.Properties()));
    static Consumer<SnapshotEntity> onClientSnapshot = entity -> {};

    static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("kc_f07_test", name); }
    private static Block register(String name, Block b) { return Registry.register(BuiltInRegistries.BLOCK, id(name), b); }
    private static Block plain(String name) { return register(name, new Block(BlockBehaviour.Properties.of())); }
    private static Item registerItem(String name, Item item) { return Registry.register(BuiltInRegistries.ITEM, id(name), item); }

    @Override public void onInitialize() {
        BerFixture.install();
        K11ItemFixture.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(
                Commands.literal("f07scene").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("setup").executes(c -> setup(c.getSource())))
                        .then(Commands.literal("machine").then(Commands.argument("mode", StringArgumentType.word())
                                .executes(c -> update(c.getSource(), EBF_POS, StringArgumentType.getString(c, "mode")))))
                        .then(Commands.literal("pipe").then(Commands.argument("mode", StringArgumentType.word())
                                .executes(c -> update(c.getSource(), PIPE_POS, StringArgumentType.getString(c, "mode")))))
                        .then(Commands.literal("corner").then(Commands.argument("mode", StringArgumentType.word())
                                .executes(c -> corner(c.getSource(), StringArgumentType.getString(c, "mode")))))));
    }

    private static int setup(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        for (int x = -12; x <= 12; x++) for (int z = -16; z <= 8; z++) {
            level.setBlock(new BlockPos(x, 99, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 100; y <= 106; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int x = -1; x <= 1; x++) for (int z = 0; z <= 2; z++) {
            place(level, x, 100, z, CASING);
            place(level, x, 103, z, CASING);
            if (x != 0 || z != 1) for (int y = 101; y <= 102; y++) place(level, x, y, z, COIL);
        }
        place(level, -1, 100, 0, INPUT);
        place(level, 1, 100, 0, OUTPUT);
        place(level, 0, 100, 2, ENERGY);
        place(level, -1, 100, 2, MAINTENANCE);
        place(level, 0, 103, 1, MUFFLER);
        place(level, 0, 100, 0, EBF);
        for (int x = -6; x <= -4; x++) for (int y = 100; y <= 102; y++) {
            if (x != -4 || y != 102) place(level, x, y, 0, COIL);
        }
        place(level, 5, 100, 0, TANK);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        level.setDayTime(6000);
        level.setWeatherParameters(24_000, 0, false, false);
        level.setBlockAndUpdate(PIPE_POS, PIPE.defaultBlockState());
        update(source, EBF_POS, "idle");
        update(source, PIPE_POS, "disconnected");
        return done(source, "setup");
    }

    private static void place(ServerLevel level, int x, int y, int z, Block block) {
        level.setBlockAndUpdate(new BlockPos(x, y, z), block.defaultBlockState());
    }

    private static int corner(CommandSourceStack source, String mode) {
        if (!Set.of("on", "off").contains(mode)) return 0;
        source.getLevel().setBlockAndUpdate(CORNER, (mode.equals("on") ? COIL : Blocks.AIR).defaultBlockState());
        return done(source, "corner=" + mode);
    }

    private static int update(CommandSourceStack source, BlockPos pos, String mode) {
        if (!(source.getLevel().getBlockEntity(pos) instanceof SnapshotEntity entity)) return 0;
        if (!entity.valid(mode)) return 0;
        entity.publish(mode);
        // Keep coil states fixed through machine snapshots. The EBF crop then detects the machine change, not coil bloom.
        return done(source, (pos.equals(EBF_POS) ? "machine=" : "pipe=") + mode);
    }

    private static int done(CommandSourceStack source, String label) {
        LOG.info("F07 scene {}", label);
        source.sendSuccess(() -> Component.literal("F07 scene " + label), false);
        return 1;
    }

    private static int side(Direction direction) { return 1 << direction.get3DDataValue(); }

    static final class SnapshotEntity extends BlockEntity implements RenderSnapshotBlockEntity {
        private String mode = "";
        private volatile BlockRenderSnapshot snapshot = BlockRenderSnapshot.EMPTY;

        SnapshotEntity(BlockPos pos, BlockState state) { super(ENTITY, pos, state); }
        BlockRenderSnapshot renderSnapshot() { return snapshot; }
        // Fabric mixes a concrete compatibility method into BlockEntity; it wins over the interface default.
        @Override public BlockRenderSnapshot getRenderData() { return renderSnapshot(); }
        String mode() { return mode; }

        boolean valid(String value) {
            return (getBlockState().is(EBF) ? Set.of("idle", "working", "suspend", "waiting") :
                    Set.of("disconnected", "connected", "blocked", "painted", "cover", "facade")).contains(value);
        }

        private BlockRenderSnapshot decode(String value) {
            if (!valid(value)) return BlockRenderSnapshot.EMPTY;
            if (getBlockState().is(EBF)) {
                return new BlockRenderSnapshot(Map.of("recipe_logic_status", value), -1, 0, 0, Map.of(), null);
            }
            int connections = value.equals("disconnected") ? 0 : side(Direction.NORTH) | side(Direction.EAST) | side(Direction.UP);
            int blocked = value.equals("blocked") || value.equals("painted") ? side(Direction.NORTH) : 0;
            int color = value.equals("painted") ? 0x38d050 : -1;
            var covers = switch (value) {
                case "cover" -> Map.of(Direction.NORTH, new BlockRenderSnapshot.Cover(null, null,
                        ResourceLocation.parse("gtceu:block/cover/shutter"), null, true));
                case "facade" -> Map.of(Direction.NORTH,
                        new BlockRenderSnapshot.Cover(null, Blocks.RED_WOOL.defaultBlockState()));
                default -> Map.<Direction, BlockRenderSnapshot.Cover>of();
            };
            return new BlockRenderSnapshot(Map.of(), color, connections, blocked, covers, null);
        }

        private void publish(String value) {
            mode = value;
            snapshot = decode(value);
            setChanged();
            var level = getLevel();
            if (level == null || level.isClientSide()) throw new IllegalStateException("Not a server fixture");
            LOG.info("F07 server snapshot {} {}", worldPosition.toShortString(), value);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider access) {
            super.saveAdditional(tag, access);
            tag.putString("mode", mode);
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider access) {
            super.loadAdditional(tag, access);
            mode = tag.getString("mode");
            var previous = snapshot;
            snapshot = decode(mode);
            if (!previous.equals(snapshot) && getLevel() != null && getLevel().isClientSide()) onClientSnapshot.accept(this);
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider access) { return saveWithoutMetadata(access); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }

    private static final class CoilBlock extends Block {
        CoilBlock(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(ACTIVE, false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {
            states.add(ACTIVE);
        }
    }

    private static final class SnapshotBlock extends BaseEntityBlock {
        private static final MapCodec<SnapshotBlock> CODEC = simpleCodec(SnapshotBlock::new);
        SnapshotBlock(BlockBehaviour.Properties properties) { super(properties); }
        @Override protected MapCodec<SnapshotBlock> codec() { return CODEC; }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SnapshotEntity(pos, state); }
    }
}
