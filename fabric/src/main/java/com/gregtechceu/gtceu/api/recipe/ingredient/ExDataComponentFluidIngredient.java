package com.gregtechceu.gtceu.api.recipe.ingredient;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.stream.Stream;

/** Native gtceu:components predicate over a direct fluid list or a live registry tag. */
public record ExDataComponentFluidIngredient(Either<TagKey<Fluid>, List<Holder<Fluid>>> fluids,
                                             DataComponentPredicate components, boolean strict)
        implements FluidIngredient {

    private static final Codec<Either<TagKey<Fluid>, List<Holder<Fluid>>>> FLUIDS = Codec.either(
            TagKey.hashedCodec(Registries.FLUID), NONEMPTY_FLUID.listOf());

    public static final MapCodec<ExDataComponentFluidIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            FLUIDS.fieldOf("fluids").forGetter(ExDataComponentFluidIngredient::fluids),
            DataComponentPredicate.CODEC.fieldOf("components").forGetter(ExDataComponentFluidIngredient::components),
            Codec.BOOL.optionalFieldOf("strict", false).forGetter(ExDataComponentFluidIngredient::strict)
    ).apply(instance, ExDataComponentFluidIngredient::new));

    public ExDataComponentFluidIngredient {
        fluids = fluids.mapRight(List::copyOf);
    }

    @Override
    public boolean test(FluidVariant variant) {
        if (variant.isBlank() || !fluids.map(variant.getRegistryEntry()::is,
                entries -> entries.stream().anyMatch(variant.getRegistryEntry()::is))) return false;
        if (strict) return variant.equals(FluidVariant.of(variant.getFluid(), components.asPatch()));
        return components.test(variant::getComponentMap);
    }

    @Override
    public Stream<FluidVariant> variants() {
        return fluids.map(tag -> BuiltInRegistries.FLUID.getTag(tag).stream().flatMap(set -> set.stream()), List::stream)
                .map(holder -> FluidVariant.of(holder.value(), components.asPatch())).filter(this::test).distinct();
    }

    public static FluidIngredient of(FluidVariant variant) {
        if (!variant.hasComponents()) return new Single(variant.getRegistryEntry());
        DataComponentMap map = variant.getComponentMap();
        return new ExDataComponentFluidIngredient(Either.right(List.of(variant.getRegistryEntry())),
                DataComponentPredicate.allOf(map), true);
    }
}
