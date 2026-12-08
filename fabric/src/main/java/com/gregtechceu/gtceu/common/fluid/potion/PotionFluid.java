package com.gregtechceu.gtceu.common.fluid.potion;

import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** The independent native GT potion family. Effects live on transferred variants, not in world states. */
public final class PotionFluid extends FlowingFluid {

    public static final TagKey<Fluid> TAG = TagKey.create(Registries.FLUID,
            ResourceLocation.fromNamespaceAndPath("c", "potion"));
    private static final String DESCRIPTION = "fluid.gtceu.potion";

    // Native registry order is source then flowing; the convention tag has its own order.
    public static final FabricRegistrations.Entry<Fluid, PotionFluid> SOURCE = FabricRegistryBootstrap.REGISTRATIONS
            .defer(BuiltInRegistries.FLUID, "potion", PotionFluid::new);
    public static final FabricRegistrations.Entry<Fluid, PotionFluid> FLOWING = FabricRegistryBootstrap.REGISTRATIONS
            .defer(BuiltInRegistries.FLUID, "flowing_potion", PotionFluid::new);

    private PotionFluid() {
        registerDefaultState(getStateDefinition().any().setValue(LEVEL, 7));
    }

    public static void init() {}

    public static void registerTransfer() {
        FluidVariantAttributeHandler attributes = new FluidVariantAttributeHandler() {
            @Override
            public Component getName(FluidVariant variant) {
                var potion = contents(variant).potion();
                return potion.isEmpty() ? Component.translatable(DESCRIPTION)
                        : Component.translatableWithFallback(Potion.getName(potion, DESCRIPTION + ".effect."), "Potion");
            }
        };
        FluidVariantAttributes.register(SOURCE.get(), attributes);
        FluidVariantAttributes.register(FLOWING.get(), attributes);
        PotionBottleTransfer.register();
    }

    public static FluidVariant of(Holder<Potion> potion) {
        return of(new PotionContents(potion));
    }

    public static FluidVariant of(PotionContents contents) {
        return FluidVariant.of(SOURCE.get(), DataComponentPatch.builder()
                .set(DataComponents.POTION_CONTENTS, contents).build());
    }

    public static PotionContents contents(FluidVariant variant) {
        return variant.getComponentMap().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
    }

    @Override
    protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
        super.createFluidStateDefinition(builder);
        builder.add(LEVEL);
    }

    @Override
    public PotionFluid getSource() { return SOURCE.get(); }

    @Override
    public PotionFluid getFlowing() { return FLOWING.get(); }

    @Override
    public boolean isSource(FluidState state) { return this == getSource(); }

    @Override
    public boolean isSame(Fluid other) { return other == getSource() || other == getFlowing(); }

    @Override
    public int getAmount(FluidState state) { return state.getValue(LEVEL); }

    @Override
    public Item getBucket() { return Items.AIR; }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        // Native uses water as a legacy fallback, but declares no block. Never project potion into vanilla water.
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    protected boolean canConvertToSource(Level level) { return false; }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other,
            Direction direction) { return direction == Direction.DOWN && !isSame(other); }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        // This family is not placeable and never spreads into world blocks.
    }

    @Override
    public void tick(Level level, BlockPos pos, FluidState state) {}

    @Override
    protected int getSlopeFindDistance(LevelReader level) { return 4; }

    @Override
    protected int getDropOff(LevelReader level) { return 1; }

    @Override
    public int getTickDelay(LevelReader level) { return 5; }

    @Override
    protected float getExplosionResistance() { return 1; }
}
