package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty.Phase;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.common.block.MaterialFluidBlock;
import com.gregtechceu.gtceu.common.item.GTBucketItem;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class GTMaterialFluids {
    private static final FluidVariantAttributeHandler ATTRIBUTES = new FluidVariantAttributeHandler() {
        private GTFluid fluid(FluidVariant variant) { return (GTFluid) variant.getFluid(); }
        @Override public Component getName(FluidVariant variant) { return fluid(variant).getDescription(); }
        @Override public Optional<SoundEvent> getFillSound(FluidVariant variant) { return fluid(variant).getPickupSound(); }
        @Override public Optional<SoundEvent> getEmptySound(FluidVariant variant) { return Optional.of(SoundEvents.BUCKET_EMPTY); }
        @Override public int getTemperature(FluidVariant variant) { return fluid(variant).getTemperature(); }
        @Override public int getViscosity(FluidVariant variant, @Nullable Level level) { return fluid(variant).getViscosity(); }
        @Override public boolean isLighterThanAir(FluidVariant variant) { return fluid(variant).getDensity() < 0; }
    };
    private static List<GTFluid> sources = List.of();

    private GTMaterialFluids() {}

    public static void registerMaterialFluids() {
        var registered = new ArrayList<GTFluid>();
        for (var material : FabricRegistryBootstrap.MATERIALS) {
            var property = material.getFluidProperty();
            if (property == null) continue;

            var id = material.getResourceLocation();
            var family = new GTFluid.Family(material, property);
            Registry.register(BuiltInRegistries.FLUID, id, family.source);
            Registry.register(BuiltInRegistries.FLUID, id.withPrefix("flowing_"), family.flowing);
            if (property.hasBlock()) {
                var block = new MaterialFluidBlock(family.source, BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)
                        .noLootTable().mapColor(closestMapColor(material.getMaterialRGB())));
                family.bindBlock(Registry.register(BuiltInRegistries.BLOCK, id, block));
            }
            var bucket = new GTBucketItem(family.source, new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1));
            family.bindBucket(Registry.register(BuiltInRegistries.ITEM, id.withSuffix("_bucket"), bucket));
            if (property.getBurnTime() > 0) FuelRegistry.INSTANCE.add(bucket, property.getBurnTime());
            property.bind(family.source);
            FluidVariantAttributes.register(family.source, ATTRIBUTES);
            FluidVariantAttributes.register(family.flowing, ATTRIBUTES);
            registered.add(family.source);
        }
        sources = List.copyOf(registered);
    }

    public static List<GTFluid> sources() { return sources; }

    /** Appended after datapack replacement/removal, as in the native fluid-tag hook. */
    public static void appendFluidTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        for (GTFluid source : sources) {
            var id = source.builtInRegistryHolder().key().location();
            var entry = new TagLoader.EntryWithSource(TagEntry.element(id), "GTCEu Custom Tags");
            append(tags, ResourceLocation.fromNamespaceAndPath("c", id.getPath()), entry);
            append(tags, source.getPhase().tag().location(), entry);
            // The native deprecated MOLTEN storage key aliases LIQUID and appends this extra tag.
            if (source.getPhase() == Phase.LIQUID) append(tags, ResourceLocation.fromNamespaceAndPath("c", "molten"), entry);
        }
    }

    private static void append(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags, ResourceLocation key,
                               TagLoader.EntryWithSource entry) {
        tags.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
    }

    private static MapColor closestMapColor(int rgb) {
        MapColor closest = MapColor.NONE;
        int distance = Integer.MAX_VALUE;
        for (int i = 1; i <= MapColor.GLOW_LICHEN.id; i++) {
            var candidate = MapColor.byId(i);
            int color = candidate.calculateRGBColor(MapColor.Brightness.NORMAL);
            int r = ((rgb >>> 16) & 255) - ((color >>> 16) & 255);
            int g = ((rgb >>> 8) & 255) - ((color >>> 8) & 255);
            int b = (rgb & 255) - (color & 255);
            int squared = r * r + g * g + b * b;
            if (squared < distance) {
                closest = candidate;
                distance = squared;
            }
        }
        return closest;
    }
}
