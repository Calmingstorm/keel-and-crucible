package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

public final class F13BucketGameTest implements FabricGameTest, ModInitializer {

    private static final BooleanProperty FILLED = BooleanProperty.create("filled");
    private static final BooleanProperty REFUSE = BooleanProperty.create("refuse");
    private static Block container;

    @Override
    public void onInitialize() {
        container = Registry.register(BuiltInRegistries.BLOCK,
                ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "oil_container"),
                new OilContainer());
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void bucketUsesTheHitContainer(GameTestHelper helper) {
        var level = helper.getLevel();
        var target = helper.absolutePos(new BlockPos(2, 2, 3));
        var adjacent = target.north();
        var oilBucket = oil().getBucket();
        var player = GameTestPlayers.makeMockSurvivalServerPlayer(helper);
        player.setPos(target.getX() + 0.5, target.getY() + 0.5 - player.getEyeHeight(), target.getZ() - 2.5);
        player.setXRot(0);
        player.setYRot(0);

        // Both filled buckets see the same actual raycast and clicked face. A vanilla
        // bucket must not invoke the GT-only routing or overwrite the fixture.
        level.setBlockAndUpdate(target, container.defaultBlockState());
        helper.assertTrue(useBucket(player, Items.WATER_BUCKET).consumesAction()
                        && player.getMainHandItem().is(Items.BUCKET)
                        && level.getBlockState(target).is(container)
                        && !level.getBlockState(target).getValue(FILLED)
                        && level.getBlockState(adjacent).is(Blocks.WATER),
                "Vanilla water did not use the original adjacent path");
        level.setBlockAndUpdate(adjacent, Blocks.AIR.defaultBlockState());

        level.setBlockAndUpdate(target, container.defaultBlockState().setValue(REFUSE, true));
        helper.assertTrue(useBucket(player, oilBucket) == InteractionResult.FAIL
                        && player.getMainHandItem().is(oilBucket) && level.isEmptyBlock(adjacent)
                        && !level.getBlockState(target).getValue(FILLED),
                "Container refusal placed fluid or consumed the bucket");

        level.setBlockAndUpdate(target, container.defaultBlockState());
        helper.assertTrue(useBucket(player, oilBucket).consumesAction()
                        && player.getMainHandItem().is(Items.BUCKET) && level.isEmptyBlock(adjacent)
                        && level.getBlockState(target).is(container) && level.getBlockState(target).getValue(FILLED),
                "GT oil did not place through the real container hook on the clicked block");
        helper.succeed();
    }

    private static InteractionResult useBucket(net.minecraft.server.level.ServerPlayer player, Item item) {
        var stack = item.getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player.gameMode.useItem(player, player.level(), stack, InteractionHand.MAIN_HAND);
    }

    private static GTFluid oil() { return (GTFluid) GTMaterials.Oil.get().getFluid(); }

    private static final class OilContainer extends Block implements LiquidBlockContainer {

        private OilContainer() {
            super(Properties.of());
            registerDefaultState(stateDefinition.any().setValue(FILLED, false).setValue(REFUSE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FILLED, REFUSE);
        }

        @Override
        public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state,
                                      Fluid fluid) {
            return fluid == oil() && !state.getValue(FILLED);
        }

        @Override
        public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
            if (state.getValue(REFUSE) || fluid.getType() != oil() || !fluid.isSource()) return false;
            return level.setBlock(pos, state.setValue(FILLED, true), Block.UPDATE_ALL);
        }
    }
}
