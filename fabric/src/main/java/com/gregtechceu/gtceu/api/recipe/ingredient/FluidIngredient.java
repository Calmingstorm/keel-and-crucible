package com.gregtechceu.gtceu.api.recipe.ingredient;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** GT fluid recipe predicates over Fabric variants. Selectors resolve against live tags, not cached contents. */
public sealed interface FluidIngredient extends Predicate<FluidVariant> permits FluidIngredient.Single,
        FluidIngredient.Tag, FluidIngredient.AnyOf, ExDataComponentFluidIngredient, IntProviderFluidIngredient {

    ResourceLocation COMPONENTS = ResourceLocation.fromNamespaceAndPath("gtceu", "components");
    ResourceLocation INT_PROVIDER = ResourceLocation.fromNamespaceAndPath("gtceu", "int_provider");
    ResourceLocation SINGLE = ResourceLocation.fromNamespaceAndPath("neoforge", "single");
    ResourceLocation TAG = ResourceLocation.fromNamespaceAndPath("neoforge", "tag");
    ResourceLocation COMPOUND = ResourceLocation.fromNamespaceAndPath("neoforge", "compound");

    Codec<Holder<Fluid>> NONEMPTY_FLUID = BuiltInRegistries.FLUID.holderByNameCodec().validate(fluid ->
            fluid.is(Fluids.EMPTY.builtInRegistryHolder()) ? DataResult.error(() -> "Empty fluid is not an ingredient") :
                    DataResult.success(fluid));

    Codec<FluidIngredient> MAP = Codec.lazyInitialized(FluidIngredient::mapCodec);
    Codec<FluidIngredient> CODEC = Codec.lazyInitialized(() -> Codec.either(AnyOf.CHILDREN, MAP)
            .xmap(value -> value.map(AnyOf::new, Function.identity()), ingredient ->
                    ingredient instanceof AnyOf any ? Either.left(any.children()) : Either.right(ingredient)));

    private static Codec<FluidIngredient> mapCodec() {
        // When a type is supplied, it must be recognized. Never silently reinterpret unknown typed data
        // as a simple fluid even if it also has a `fluid` field.
        Codec<FluidIngredient> typed = ResourceLocation.CODEC.partialDispatch("type", ingredient -> {
            if (ingredient instanceof ExDataComponentFluidIngredient) return DataResult.success(COMPONENTS);
            if (ingredient instanceof IntProviderFluidIngredient) return DataResult.success(INT_PROVIDER);
            if (ingredient instanceof Single) return DataResult.success(SINGLE);
            if (ingredient instanceof Tag) return DataResult.success(TAG);
            return DataResult.success(COMPOUND);
        }, id -> {
            if (id.equals(COMPONENTS)) return DataResult.success(ExDataComponentFluidIngredient.CODEC);
            if (id.equals(INT_PROVIDER)) return DataResult.success(IntProviderFluidIngredient.CODEC);
            if (id.equals(SINGLE)) return DataResult.success(Single.CODEC);
            if (id.equals(TAG)) return DataResult.success(Tag.CODEC);
            if (id.equals(COMPOUND)) return DataResult.success(AnyOf.CODEC);
            return DataResult.error(() -> "Unsupported fluid ingredient type: " + id);
        });
        Codec<Either<Single, Tag>> basic = Codec.xor(Single.CODEC.codec(), Tag.CODEC.codec());
        return new Codec<>() {

            @Override
            public <T> DataResult<T> encode(FluidIngredient input, DynamicOps<T> ops, T prefix) {
                if (input instanceof Single single) return basic.encode(Either.left(single), ops, prefix);
                if (input instanceof Tag tag) return basic.encode(Either.right(tag), ops, prefix);
                return typed.encode(input, ops, prefix);
            }

            @Override
            public <T> DataResult<Pair<FluidIngredient, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getMap(input).flatMap(map -> map.get("type") != null ? typed.decode(ops, input) :
                        basic.decode(ops, input).map(pair -> pair.mapFirst(value -> value.map(s -> s, t -> t))));
            }
        };
    }

    Stream<FluidVariant> variants();

    default FluidIngredient copy() {
        return this;
    }

    record Single(Holder<Fluid> fluid) implements FluidIngredient {

        static final MapCodec<Single> CODEC = NONEMPTY_FLUID.xmap(Single::new, Single::fluid).fieldOf("fluid");

        @Override
        public boolean test(FluidVariant variant) {
            return !variant.isBlank() && variant.isOf(fluid.value());
        }

        @Override
        public Stream<FluidVariant> variants() {
            return Stream.of(FluidVariant.of(fluid.value())).filter(this::test);
        }
    }

    record Tag(TagKey<Fluid> tag) implements FluidIngredient {

        static final MapCodec<Tag> CODEC = TagKey.codec(Registries.FLUID).xmap(Tag::new, Tag::tag).fieldOf("tag");

        @Override
        public boolean test(FluidVariant variant) {
            return !variant.isBlank() && variant.getRegistryEntry().is(tag);
        }

        @Override
        public Stream<FluidVariant> variants() {
            return BuiltInRegistries.FLUID.getTag(tag).stream().flatMap(set -> set.stream())
                    .map(holder -> FluidVariant.of(holder.value())).filter(this::test).distinct();
        }
    }

    record AnyOf(List<FluidIngredient> children) implements FluidIngredient {

        static final Codec<List<FluidIngredient>> CHILDREN = MAP.listOf().validate(children -> children.isEmpty() ?
                DataResult.error(() -> "Empty fluid ingredient list") : DataResult.success(children));
        static final MapCodec<AnyOf> CODEC = CHILDREN.xmap(AnyOf::new, AnyOf::children).fieldOf("ingredients");

        public AnyOf {
            children = List.copyOf(children);
            if (children.isEmpty()) throw new IllegalArgumentException("Empty fluid ingredient list");
        }

        @Override
        public boolean test(FluidVariant variant) {
            return children.stream().anyMatch(child -> child.test(variant));
        }

        @Override
        public Stream<FluidVariant> variants() {
            return children.stream().flatMap(FluidIngredient::variants).distinct();
        }

        @Override
        public FluidIngredient copy() {
            return new AnyOf(children.stream().map(FluidIngredient::copy).toList());
        }
    }
}
