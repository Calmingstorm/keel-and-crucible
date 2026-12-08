package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.GTFluidType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.client.model.MaterialFluidModels;
import com.gregtechceu.gtceu.common.block.MaterialFluidBlock;
import com.gregtechceu.gtceu.common.item.GTBucketItem;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.transfer.fluid.BucketResourceHandler;

import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public final class GTMaterialFluids {

    private static final TagKey<Fluid> LIQUIDS = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", "liquid"));

    private GTMaterialFluids() {}

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // NeoForge's automatic registration covers exact BucketItem instances, not GT subclasses.
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof GTBucketItem) {
                event.registerItem(Capabilities.Fluid.ITEM, (stack, access) -> new BucketResourceHandler(access), item);
            }
        }
    }

    public static void generateMaterialFluids() {
        REGISTRATE.addRawLang("gtceu.fluid.gas_generic", "%s Gas");
        REGISTRATE.addRawLang("gtceu.fluid.gas_vapor", "%s Vapor");
        REGISTRATE.addRawLang("gtceu.fluid.generic", "%s");
        REGISTRATE.addRawLang("gtceu.fluid.liquid_generic", "Liquid %s");
        REGISTRATE.addRawLang("item.gtceu.bucket", "%s Bucket");
        for (Material material : GTRegistries.MATERIALS) {
            FluidProperty property = material.getProperty(PropertyKey.FLUID);
            if (property == null) continue;
            if (!GTCEu.MOD_ID.equals(material.getModid())) {
                throw new IllegalStateException("26.3 has no addon fluid registration for " + material.getResourceLocation());
            }
            registerFluid(material, property);
        }
    }

    private static void registerFluid(Material material, FluidProperty property) {
        String name = material.getName();
        var settings = property.settings();
        var key = property.getPrimaryKey();
        boolean gas = settings.state() == FluidState.GAS;
        boolean dust = material.hasProperty(PropertyKey.DUST);
        int temperature = settings.temperature() > 0 ? settings.temperature() : !gas && dust ? 1200 : 293;
        int viscosity = gas ? 200 : material.hasFlag(MaterialFlags.STICKY) ? 2000 : 1000;
        int light = material.hasFlag(MaterialFlags.PHOSPHORESCENT) ? 15 : !gas && dust ? 10 : 0;
        int tint = !settings.colorEnabled() ? 0xFFFFFFFF : settings.color() == 0xFFFFFFFF ?
                0xFF000000 | material.getMaterialRGB() : settings.color();
        String translation = settings.translation();
        if (translation == null) {
            translation = gas ? (dust ? "gtceu.fluid.gas_vapor" : material.isElement() ? "gtceu.fluid.gas_generic" :
                    "gtceu.fluid.generic") : dust ? "gtceu.fluid.liquid_generic" : "gtceu.fluid.generic";
        }
        String template = translation;
        // These are the only phase sprites in the pinned icon sets; other sets inherit dull.
        String icon = !gas && material.getMaterialIconSet().getName().equals("fluid") ? "fluid" : "dull";
        Identifier texture = GTCEu.id(settings.customStill() ? "block/fluids/fluid." + name :
                "block/material_sets/" + icon + "/" + (gas ? "gas" : "liquid"));
        ResourceKey<Fluid> sourceKey = ResourceKey.create(Registries.FLUID, material.getResourceLocation());
        TagKey<Fluid> commonTag = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", name));
        var builder = REGISTRATE.fluid(name, texture, texture,
                properties -> new GTFluidType(properties, material, template),
                p -> new GTFluid.Flowing(p, key, settings.state(), settings.burnTime()))
                .model(() -> () -> MaterialFluidModels.create(texture, tint))
                .source(p -> new GTFluid.Source(p, key, settings.state(), settings.burnTime()))
                .properties(properties -> properties.temperature(temperature).density(gas ? -100 : 1000)
                        .viscosity(viscosity).lightLevel(light)
                        .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                        .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)
                        .sound(SoundActions.FLUID_VAPORIZE, SoundEvents.FIRE_EXTINGUISH))
                // The pinned GTFluid overrides the builder's calculated rate for both states.
                .fluidProperties(properties -> properties.tickRate(5).explosionResistance(10))
                .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                // Main's material tag loader contributes the storage source, not its flowing sibling.
                .setData(ProviderType.FLUID_TAGS, (context, provider) -> {
                    provider.tag(commonTag).add(sourceKey);
                    provider.tag(gas ? Tags.Fluids.GASEOUS : LIQUIDS).add(sourceKey);
                });
        if (settings.hasFluidBlock()) {
            builder.block(MaterialFluidBlock::new)
                    // Block states are constructed before NeoForge binds the fluid-type registry.
                    .properties(p -> p.lightLevel(state -> light).overrideDescription(material.getUnlocalizedName())
                            .mapColor(nearestMapColor(material.getMaterialRGB())))
                    .blockstate(() -> (ctx, provider) -> MaterialFluidModels.block(ctx.get(), provider, texture))
                    .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                    .register();
        } else {
            builder.noBlock();
        }
        var bucket = builder.bucket(GTBucketItem::new)
                .properties(properties -> properties.craftRemainder(Items.BUCKET).stacksTo(1))
                .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                .model(() -> (context, provider) -> provider.bucketItem(context, gas, false));
        if (settings.burnTime() > 0) {
            bucket.properties(p -> p.component(DataComponents.COOKING_FUEL, new CookingFuel(
                    new ResolvableInt.Constant(settings.burnTime()),
                    ResolvableFloat.fromKey(ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER))));
        }
        bucket.register();
        property.bindSource(builder.register()::getSource);
    }

    private static MapColor nearestMapColor(int rgb) {
        MapColor nearest = MapColor.NONE;
        int best = Integer.MAX_VALUE;
        for (int id = 1; id <= MapColor.GLOW_LICHEN.id; id++) {
            MapColor candidate = MapColor.byId(id);
            int color = candidate.calculateARGBColor(MapColor.Brightness.NORMAL);
            int r = (rgb >> 16 & 255) - (color >> 16 & 255);
            int g = (rgb >> 8 & 255) - (color >> 8 & 255);
            int b = (rgb & 255) - (color & 255);
            int distance = r * r + g * g + b * b;
            if (distance < best) {
                nearest = candidate;
                best = distance;
            }
        }
        return nearest;
    }
}
