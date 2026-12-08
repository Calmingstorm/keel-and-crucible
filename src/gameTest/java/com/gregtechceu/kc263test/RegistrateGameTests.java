package com.gregtechceu.kc263test;

import com.tterrag.registrate.Registrate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

final class RegistrateGameTests {
    private static final Identifier FIXTURE_ID = Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "registrate_fixture");
    private static final Identifier SIGN_BE_ID = Identifier.withDefaultNamespace("sign");
    private static final Identifier TEST_ID = Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "registrate");

    private RegistrateGameTests() {}

    static void register(IEventBus bus) {
        // This type exercise is test-only. The real rubber sign must keep the vanilla BE key.
        var registrate = Registrate.create(PortGameTests.MOD_ID);
        var block = registrate.block(FIXTURE_ID.getPath(), FixtureBlock::new).simpleItem().register();
        var type = registrate.blockEntity(FIXTURE_ID.getPath(), FixtureEntity::new).validBlock(block).register();
        bus.addListener((RegisterEvent event) ->
                event.register(Registries.TEST_FUNCTION, entries -> entries.register(TEST_ID, test -> {
                    verifyRubberWood(test);
                    var pos = new BlockPos(3, 1, 2);
                    test.setBlock(pos, block.get());
                    var entity = test.getLevel().getBlockEntity(test.absolutePos(pos));
                    test.assertTrue(entity instanceof FixtureEntity && entity.getType() == type.get(),
                            "Registrate fixture failed to create its registered BE");
                    test.assertTrue(type.get().isValid(block.get().defaultBlockState())
                                    && BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type.get()).equals(FIXTURE_ID)
                                    && BuiltInRegistries.BLOCK.getKey(block.get()).equals(FIXTURE_ID)
                                    && BuiltInRegistries.ITEM.getKey(block.asItem()).equals(FIXTURE_ID),
                            "Registrate fixture block/item/BE IDs or valid-block binding changed");
                    test.succeed();
                })));
    }

    private static void verifyRubberWood(GameTestHelper test) {
        var signId = Identifier.fromNamespaceAndPath("gtceu", "rubber_sign");
        var wallId = Identifier.fromNamespaceAndPath("gtceu", "rubber_wall_sign");
        var planksId = Identifier.fromNamespaceAndPath("gtceu", "rubber_planks");
        var standing = BuiltInRegistries.BLOCK.getValue(signId);
        var wall = BuiltInRegistries.BLOCK.getValue(wallId);
        var planks = BuiltInRegistries.BLOCK.getValue(planksId);
        var item = BuiltInRegistries.ITEM.getValue(signId);
        test.assertTrue(standing instanceof StandingSignBlock && wall instanceof WallSignBlock
                        && item instanceof StandingAndWallBlockItem signItem && signItem.getBlock() == standing
                        && standing.asItem() == item && wall.asItem() == item, "K&C rubber sign keys or block-item mapping changed");
        test.assertTrue(standing.defaultBlockState().is(BlockTags.STANDING_SIGNS)
                        && wall.defaultBlockState().is(BlockTags.WALL_SIGNS)
                        && item.builtInRegistryHolder().is(ItemTags.SIGNS)
                        && planks.defaultBlockState().is(BlockTags.PLANKS), "generated rubber wood tags did not load");
        test.assertTrue(standing.getLootTable().orElseThrow().identifier().equals(signId.withPrefix("blocks/"))
                        && wall.getLootTable().orElseThrow().identifier().equals(wallId.withPrefix("blocks/")),
                "the rubber signs point at the wrong loot tables");
        var floor = new BlockPos(1, 0, 1);
        test.setBlock(floor, Blocks.STONE);
        verifyPlacedSign(test, floor.above(), standing.defaultBlockState());
        var wallSupport = new BlockPos(2, 1, 1);
        test.setBlock(wallSupport, Blocks.STONE);
        verifyPlacedSign(test, wallSupport.south(), wall.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    }

    private static void verifyPlacedSign(GameTestHelper test, BlockPos pos, BlockState state) {
        test.setBlock(pos, state);
        var level = test.getLevel();
        var absolute = test.absolutePos(pos);
        if (!(level.getBlockEntity(absolute) instanceof SignBlockEntity sign)) {
            throw new IllegalStateException("Placed K&C rubber sign did not create a SignBlockEntity: " + state);
        }
        test.assertTrue(sign.getType() == BlockEntityTypes.SIGN && sign.getType().isValid(state),
                "Placed sign has wrong or invalid block entity type");
        var text = Component.literal("K&C rubber sign");
        sign.setText(sign.getText(SignTextSlot.FRONT).asMutable().setLine(0, text).asImmutable(), SignTextSlot.FRONT);
        var registries = level.registryAccess();
        var nbt = sign.saveWithFullMetadata(registries);
        test.assertTrue(nbt.getStringOr("id", "").equals(SIGN_BE_ID.toString()), "saved block entity ID must remain minecraft:sign");
        var loaded = BlockEntity.loadStatic(absolute, state, nbt, registries);
        test.assertTrue(loaded instanceof SignBlockEntity restored
                        && restored.getText(SignTextSlot.FRONT).getMessages(false).getFirst().equals(text),
                "sign text did not survive real BE save/load");
    }

    private static final class FixtureBlock extends BaseEntityBlock {
        private FixtureBlock(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return BuiltInRegistries.BLOCK_ENTITY_TYPE.get(FIXTURE_ID).orElseThrow().value().create(pos, state);
        }
    }

    private static final class FixtureEntity extends BlockEntity {
        private FixtureEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }
    }
}
