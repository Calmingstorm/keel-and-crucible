package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty.Phase;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttribute;
import com.gregtechceu.gtceu.common.block.MaterialFluidBlock;
import com.gregtechceu.gtceu.common.item.GTBucketItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import java.util.List;
import java.util.Optional;

/** The world fluid pair for one admitted material, retaining native GT flow behavior. */
public abstract class GTFluid extends FlowingFluid {
    public static final class Family {
        public final Material material;
        private final FluidProperty property;
        public final GTFluid source;
        public final GTFluid flowing;
        private MaterialFluidBlock block;
        private GTBucketItem bucket;

        public Family(Material material, FluidProperty property) {
            this.material = material;
            this.property = property;
            this.source = new Source(this);
            this.flowing = new Flowing(this);
        }

        public void bindBlock(MaterialFluidBlock block) {
            if (!property.hasBlock() || this.block != null) {
                throw new IllegalStateException("Unexpected fluid block binding: " + material);
            }
            this.block = block;
        }

        public void bindBucket(GTBucketItem bucket) {
            if (this.bucket != null) throw new IllegalStateException("Fluid bucket already bound: " + material);
            this.bucket = bucket;
        }
    }

    private final Family family;

    private GTFluid(Family family) { this.family = family; }

    public Material getMaterial() { return family.material; }
    public Phase getPhase() { return family.property.getPrimaryPhase(); }
    public int getDensity() { return getPhase().density(); }
    public int getTemperature() { return family.property.getTemperature(); }
    public int getBurnTime() { return family.property.getBurnTime(); }
    public List<FluidAttribute> getAttributes() { return family.property.getAttributes(); }
    public boolean hasBlock() { return family.property.hasBlock(); }
    public int getTintColor() {
        return family.property.hasCustomStill() ? -1 : 0xff000000 | getMaterial().getMaterialRGB();
    }
    public ResourceLocation getStillTexture() {
        var id = getMaterial().getResourceLocation();
        if (family.property.hasCustomStill()) return id.withPrefix("block/fluids/fluid.");
        // Native FLUID has a liquid sprite but inherits its gas sprite from DULL.
        return id.withPath(getPhase() == Phase.GAS ? "block/material_sets/dull/gas" : "block/material_sets/fluid/liquid");
    }
    public int getViscosity() {
        if (getPhase() == Phase.GAS) return 200;
        return getMaterial().hasFlag(Material.Flag.STICKY) ? 2000 : 1000;
    }

    public String getDescriptionId() { return getMaterial().getResourceLocation().toLanguageKey("material"); }
    public Component getDescription() {
        return Component.translatable("gtceu.fluid.generic", getMaterial().getLocalizedName());
    }

    @Override public GTFluid getSource() { return family.source; }
    @Override public GTFluid getFlowing() { return family.flowing; }
    @Override public GTBucketItem getBucket() { return family.bucket; }
    @Override public boolean isSame(Fluid fluid) { return fluid == getSource() || fluid == getFlowing(); }
    @Override public Optional<SoundEvent> getPickupSound() { return Optional.of(SoundEvents.BUCKET_FILL); }
    @Override public int getTickDelay(LevelReader level) { return 5; }
    @Override protected boolean canConvertToSource(Level level) { return false; }
    @Override protected int getSlopeFindDistance(LevelReader level) { return 4; }
    @Override protected int getDropOff(LevelReader level) { return 1; }
    @Override protected float getExplosionResistance() { return 10; }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid fluid,
                                        Direction direction) {
        return direction == Direction.DOWN && !isSame(fluid);
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        if (!hasBlock()) return Blocks.AIR.defaultBlockState();
        return family.block.defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }

    private static final class Source extends GTFluid {
        private Source(Family family) { super(family); }
        @Override public int getAmount(FluidState state) { return 8; }
        @Override public boolean isSource(FluidState state) { return true; }
    }

    private static final class Flowing extends GTFluid {
        private Flowing(Family family) {
            super(family);
            registerDefaultState(getStateDefinition().any().setValue(LEVEL, 7));
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override public int getAmount(FluidState state) { return state.getValue(LEVEL); }
        @Override public boolean isSource(FluidState state) { return false; }
    }
}
