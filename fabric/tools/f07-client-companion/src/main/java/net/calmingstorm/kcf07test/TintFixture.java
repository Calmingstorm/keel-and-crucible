package net.calmingstorm.kcf07test;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** Common entrypoint for the disposable Fabric tint probes. */
public final class TintFixture implements ModInitializer {
    static Item materialItem;
    static Item wireItem;
    static Block materialBlock;
    static Block wireBlock;
    static FluidPair fixed;
    static FluidPair variant;

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("kc_f07_test", path);
    }

    @Override
    public void onInitialize() {
        materialItem = Registry.register(BuiltInRegistries.ITEM, id("tint_material"), new Item(new Item.Properties()));
        wireItem = Registry.register(BuiltInRegistries.ITEM, id("tint_wire"), new Item(new Item.Properties()));
        materialBlock = probeBlock("tint_material_probe");
        wireBlock = probeBlock("tint_wire_probe");
        fixed = new FluidPair("tint_fluid");
        variant = new FluidPair("tint_fluid_variant");
    }

    private static Block probeBlock(String path) {
        return Registry.register(BuiltInRegistries.BLOCK, id(path), new Block(BlockBehaviour.Properties.of().noLootTable()));
    }

    static final class FluidPair {
        final FlowingFluid source;
        final FlowingFluid flowing;
        final LiquidBlock block;
        final Item bucket;

        FluidPair(String path) {
            source = Registry.register(BuiltInRegistries.FLUID, id(path), new Source(this));
            flowing = Registry.register(BuiltInRegistries.FLUID, id(path + "_flowing"), new Flowing(this));
            block = Registry.register(BuiltInRegistries.BLOCK, id(path), new FixtureLiquidBlock(source));
            bucket = Registry.register(BuiltInRegistries.ITEM, id(path + "_bucket"),
                    new BucketItem(source, new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
        }
    }

    private static final class FixtureLiquidBlock extends LiquidBlock {
        FixtureLiquidBlock(FlowingFluid fluid) {
            super(fluid, BlockBehaviour.Properties.of().noCollission().strength(100.0F).noLootTable().liquid());
        }
    }

    private abstract static class FixtureFluid extends FlowingFluid {
        private final FluidPair pair;

        FixtureFluid(FluidPair pair) {
            this.pair = pair;
        }

        @Override
        public Fluid getSource() {
            return pair.source;
        }

        @Override
        public Fluid getFlowing() {
            return pair.flowing;
        }

        @Override
        public Item getBucket() {
            return pair.bucket;
        }

        @Override
        public boolean isSame(Fluid fluid) {
            return fluid == pair.source || fluid == pair.flowing;
        }

        @Override
        protected boolean canConvertToSource(Level level) {
            return false;
        }

        @Override
        protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
            Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
        }

        @Override
        protected int getSlopeFindDistance(LevelReader level) {
            return 2;
        }

        @Override
        protected int getDropOff(LevelReader level) {
            return 1;
        }

        @Override
        public int getTickDelay(LevelReader level) {
            return 5;
        }

        @Override
        protected float getExplosionResistance() {
            return 100.0F;
        }

        @Override
        protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos,
                                             Fluid incoming, Direction direction) {
            return false;
        }

        @Override
        protected BlockState createLegacyBlock(FluidState state) {
            return pair.block.defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
        }
    }

    private static final class Source extends FixtureFluid {
        Source(FluidPair pair) {
            super(pair);
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }
    }

    private static final class Flowing extends FixtureFluid {
        Flowing(FluidPair pair) {
            super(pair);
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }
    }
}
