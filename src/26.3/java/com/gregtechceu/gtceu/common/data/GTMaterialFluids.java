package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.GTFluidType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.client.model.MaterialFluidModels;
import com.gregtechceu.gtceu.common.item.GTBucketItem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.transfer.fluid.BucketResourceHandler;

import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public final class GTMaterialFluids {

    private static final Identifier GAS_TEXTURE = GTCEu.id("block/material_sets/dull/gas");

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
        REGISTRATE.addRawLang("item.gtceu.bucket", "%s Bucket");
        for (Material material : GTRegistries.MATERIALS) {
            FluidProperty property = material.getProperty(PropertyKey.FLUID);
            if (property == null) continue;
            if (!GTCEu.MOD_ID.equals(material.getModid())) {
                throw new IllegalStateException("26.3 has no addon fluid registration for " + material.getResourceLocation());
            }
            registerGas(material, property);
        }
    }

    private static void registerGas(Material material, FluidProperty property) {
        String name = material.getName();
        ResourceKey<Fluid> sourceKey = ResourceKey.create(Registries.FLUID, material.getResourceLocation());
        TagKey<Fluid> commonTag = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", name));
        var builder = REGISTRATE.fluid(name, GAS_TEXTURE, GAS_TEXTURE,
                properties -> new GTFluidType(properties, material), GTFluid.Flowing::new)
                .model(() -> () -> MaterialFluidModels.gas(material.getMaterialRGB()))
                .source(GTFluid.Source::new)
                .properties(properties -> properties.temperature(293).density(-100).viscosity(200).lightLevel(0)
                        .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                        .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)
                        .sound(SoundActions.FLUID_VAPORIZE, SoundEvents.FIRE_EXTINGUISH))
                .fluidProperties(properties -> properties.tickRate(5).explosionResistance(10))
                .noBlock()
                .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                // Main's material tag loader contributes the storage source, not its flowing sibling.
                .setData(ProviderType.FLUID_TAGS, (context, provider) -> {
                    provider.tag(commonTag).add(sourceKey);
                    provider.tag(Tags.Fluids.GASEOUS).add(sourceKey);
                });
        builder.bucket(GTBucketItem::new)
                .setData(ProviderType.LANG, NonNullBiConsumer.noop())
                .model(() -> (context, provider) -> provider.bucketItem(context, true, false))
                .register();
        property.bindSource(builder.register()::getSource);
    }
}
