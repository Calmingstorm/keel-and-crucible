package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.common.block.MaterialFluidBlock;
import com.gregtechceu.gtceu.common.item.GTBucketItem;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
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
    private static List<FluidProperty> properties = List.of();

    private GTMaterialFluids() {}

    public static void registerMaterialFluids() {
        var registered = new ArrayList<GTFluid>();
        var propertiesInOrder = new ArrayList<FluidProperty>();
        for (var material : FabricRegistryBootstrap.MATERIALS) {
            material.requireFinalized();
            var property = material.getFluidProperty();
            if (property == null) continue;

            var plan = new FabricRegistrations(material.getModid());
            var bindings = new ArrayList<Runnable>();
            for (var key : property.registrationOrder()) {
                var definition = property.getDefinition(key);
                var alias = vanillaAlias(material.getResourceLocation(), key);
                if (alias != null) {
                    bindings.add(() -> property.bind(key, alias));
                    continue;
                }
                var path = definition.name() != null ? definition.name() : key.getRegistryNameFor(material);
                var id = material.getResourceLocation().withPath(path);
                // Defer the intrusive holders until the plan has validated every key for this material.
                var family = new GTFluid.Family[1];
                var source = plan.defer(BuiltInRegistries.FLUID, path, () -> {
                    family[0] = new GTFluid.Family(material, key, id);
                    return family[0].source;
                });
                plan.defer(BuiltInRegistries.FLUID, "flowing_" + path, () -> family[0].flowing);
                if (definition.block()) {
                    plan.defer(BuiltInRegistries.BLOCK, path, () -> {
                        var fluid = source.get();
                        var block = new MaterialFluidBlock(fluid, BlockBehaviour.Properties.ofFullCopy(Blocks.WATER)
                                .noLootTable().mapColor(closestMapColor(material.getMaterialRGB()))
                                .lightLevel(state -> fluid.getLuminosity()));
                        family[0].bindBlock(block);
                        return block;
                    });
                }
                var bucket = plan.defer(BuiltInRegistries.ITEM, path + "_bucket", () -> {
                    var item = new GTBucketItem(source.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1));
                    family[0].bindBucket(item);
                    return item;
                });
                bindings.add(() -> {
                    if (definition.burnTime() > 0) FuelRegistry.INSTANCE.add(bucket.get(), definition.burnTime());
                    var fluid = source.get();
                    property.bind(key, fluid);
                    FluidVariantAttributes.register(fluid, ATTRIBUTES);
                    FluidVariantAttributes.register(fluid.getFlowing(), ATTRIBUTES);
                    registered.add(fluid);
                });
            }
            plan.registerAll();
            bindings.forEach(Runnable::run);
            propertiesInOrder.add(property);
        }
        sources = List.copyOf(registered);
        properties = List.copyOf(propertiesInOrder);
    }

    public static List<GTFluid> sources() { return sources; }

    /** Loader equivalent of native GTFluids' post-material associations, without shadow registrations. */
    private static @Nullable Fluid vanillaAlias(ResourceLocation material, FluidStorageKey key) {
        if (key != FluidStorageKeys.LIQUID || !material.getNamespace().equals("gtceu")) return null;
        return switch (material.getPath()) {
            case "water" -> Fluids.WATER;
            case "lava" -> Fluids.LAVA;
            default -> null;
        };
    }

    /** Appended after datapack replacement/removal, as in the native fluid-tag hook. */
    public static void appendFluidTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        var keys = FluidStorageKey.allKeys();
        for (var property : properties) {
            for (var key : keys) {
                var source = property.get(key);
                if (source == null) continue;
                var id = source.builtInRegistryHolder().key().location();
                var entry = new TagLoader.EntryWithSource(TagEntry.element(id), "GTCEu Custom Tags");
                append(tags, ResourceLocation.fromNamespaceAndPath("c", id.getPath()), entry);
                var state = source instanceof GTFluid gt ? gt.getState() : key.getDefaultFluidState();
                append(tags, state.getTagKey().location(), entry);
                var extraTag = key.getExtraTag();
                if (extraTag != null) append(tags, extraTag.location(), entry);
            }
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
