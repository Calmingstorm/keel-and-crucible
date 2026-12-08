package com.gregtechceu.gtceu.api.fluids;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty.Phase;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttribute;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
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

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** The world fluid pair for one admitted material, retaining native GT flow behavior. */
public abstract class GTFluid extends FlowingFluid {
    public static final class Family {
        public final Material material;
        private final FluidStorageKey key;
        private final ResourceLocation id;
        private final FluidBuilder.Definition definition;
        private final FluidState state;
        private final int temperature;
        private final int tint;
        private final int density;
        private final int luminosity;
        private final int viscosity;
        private final String translation;
        public final GTFluid source;
        public final GTFluid flowing;
        private MaterialFluidBlock block;
        private GTBucketItem bucket;

        public Family(Material material, FluidStorageKey key, ResourceLocation id) {
            material.requireFinalized();
            this.material = material;
            this.key = key;
            this.id = id;
            var property = material.getFluidProperty();
            if (property == null || !property.registrationOrder().contains(key)) {
                throw new IllegalArgumentException("No fluid declared for " + material.getResourceLocation() + " / " + key);
            }
            this.definition = property.getDefinition(key);
            this.state = property.getDeclaredState(key);
            this.temperature = resolveTemperature(material, property, key);
            this.tint = !definition.colorEnabled() ? -1 : definition.color() != null ? definition.color() :
                    FluidBuilder.toARGB(material.getMaterialRGB());
            this.density = definition.density() != null ? definition.density() : state.getDefaultDensity();
            this.luminosity = definition.luminosity() != null ? definition.luminosity() :
                    state == FluidState.PLASMA || material.hasFlag(Material.Flag.PHOSPHORESCENT) ? 15 :
                            state == FluidState.LIQUID && material.getDustProperty() != null ? 10 : 0;
            this.viscosity = definition.viscosity() != null ? definition.viscosity() :
                    state == FluidState.LIQUID && material.hasFlag(Material.Flag.STICKY) ? 2000 : state.getDefaultViscosity();
            this.translation = definition.translation() != null ? definition.translation() : key.getTranslationKeyFor(material);
            this.source = new Source(this);
            this.flowing = new Flowing(this);
        }

        public void bindBlock(MaterialFluidBlock block) {
            if (!definition.block() || this.block != null) {
                throw new IllegalStateException("Unexpected fluid block binding: " + material);
            }
            this.block = block;
        }

        public void bindBucket(GTBucketItem bucket) {
            if (this.bucket != null) throw new IllegalStateException("Fluid bucket already bound: " + material);
            this.bucket = bucket;
        }

        private static int resolveTemperature(Material material, FluidProperty property, FluidStorageKey key) {
            var definition = property.getDefinition(key);
            if (definition.temperature() != null) return definition.temperature();
            var state = property.getDeclaredState(key);
            if (state == FluidState.PLASMA) {
                var primary = property.getPrimaryKey();
                if (property.getDefinition(primary) != definition) {
                    var primaryDefinition = property.getDefinition(primary);
                    if (primaryDefinition.temperature() != null) return 10000 + primaryDefinition.temperature();
                    // The native builder reads the primary builder's inferred temperature only if built earlier.
                    var order = property.registrationOrder();
                    int primaryIndex = order.indexOf(primary);
                    if (primaryIndex < 0) primaryIndex = order.indexOf(FluidStorageKeys.LIQUID);
                    if (primaryIndex >= 0 && primaryIndex < order.indexOf(key)) {
                        return 10000 + resolveTemperature(material, property, order.get(primaryIndex));
                    }
                    return 9999; // Native inference sentinel on the as-yet unbuilt primary builder.
                }
                return 10000;
            }
            return state == FluidState.LIQUID && material.getDustProperty() != null ? 1200 : 293;
        }
    }

    private final Family family;

    private GTFluid(Family family) { this.family = family; }

    public Material getMaterial() { return family.material; }
    public FluidStorageKey getStorageKey() { return family.key; }
    public FluidState getState() { return family.state; }
    public Phase getPhase() { return Phase.of(getState()); }
    public int getDensity() { return family.density; }
    public int getTemperature() { return family.temperature; }
    public int getLuminosity() { return family.luminosity; }
    public int getViscosity() { return family.viscosity; }
    public int getBurnTime() { return family.definition.burnTime(); }
    public List<FluidAttribute> getAttributes() { return family.definition.attributes(); }
    public boolean hasBlock() { return family.definition.block(); }
    public int getTintColor() { return family.tint; }

    public ResourceLocation getStillTexture() {
        // Without a client atlas, resolve the native built-in sprite inventory.
        return getStillTexture(id -> id.getNamespace().equals("gtceu") && id.getPath().equals("block/material_sets/fluid/liquid"));
    }

    /** Resolve icon inheritance against the actual resource atlas, including addon namespaces and reload changes. */
    public ResourceLocation getStillTexture(Predicate<ResourceLocation> spriteExists) {
        if (family.definition.customStill()) return family.id.withPrefix("block/fluids/fluid.");
        var iconSet = getMaterial().getMaterialIconSet();
        while (true) {
            var id = iconSet.id.withPath("block/material_sets/" + iconSet.getName() + '/' + getStorageKey().getIconType());
            if (iconSet.parentIconset == null || spriteExists.test(id)) return id;
            iconSet = iconSet.parentIconset.value();
        }
    }

    public ResourceLocation getFlowingTexture(Predicate<ResourceLocation> spriteExists) {
        return family.definition.customFlowing() ? family.id.withPrefix("block/fluids/fluid.").withSuffix("_flow") :
                getStillTexture(spriteExists);
    }

    public String getDescriptionId() { return getMaterial().getResourceLocation().toLanguageKey("material"); }
    public String getTranslationKey() { return family.translation; }
    public Component getDescription() {
        return Component.translatable(getTranslationKey(), getMaterial().getLocalizedName());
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
    protected boolean canBeReplacedWith(net.minecraft.world.level.material.FluidState state, BlockGetter level, BlockPos pos, Fluid fluid,
                                        Direction direction) {
        return direction == Direction.DOWN && !isSame(fluid);
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
    }

    @Override
    protected BlockState createLegacyBlock(net.minecraft.world.level.material.FluidState state) {
        if (!hasBlock()) return Blocks.AIR.defaultBlockState();
        return family.block.defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }

    private static final class Source extends GTFluid {
        private Source(Family family) { super(family); }
        @Override public int getAmount(net.minecraft.world.level.material.FluidState state) { return 8; }
        @Override public boolean isSource(net.minecraft.world.level.material.FluidState state) { return true; }
    }

    private static final class Flowing extends GTFluid {
        private Flowing(Family family) {
            super(family);
            registerDefaultState(getStateDefinition().any().setValue(LEVEL, 7));
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, net.minecraft.world.level.material.FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override public int getAmount(net.minecraft.world.level.material.FluidState state) { return state.getValue(LEVEL); }
        @Override public boolean isSource(net.minecraft.world.level.material.FluidState state) { return false; }
    }
}
