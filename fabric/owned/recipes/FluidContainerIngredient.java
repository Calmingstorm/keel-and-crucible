// Fabric adaptation of the GT fluid-container ingredient. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.recipe.ingredient;

import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;

import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleItemStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public record FluidContainerIngredient(SizedFluid fluid) implements CustomIngredient {

    public static final MapCodec<FluidContainerIngredient> CODEC = SizedFluid.CODEC.fieldOf("fluid")
            .xmap(FluidContainerIngredient::new, FluidContainerIngredient::fluid);
    public static final StreamCodec<RegistryFriendlyByteBuf, FluidContainerIngredient> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(SizedFluid.CODEC)
                    .map(FluidContainerIngredient::new, FluidContainerIngredient::fluid);

    private static final int MILLIBUCKETS_PER_BUCKET = 1000;

    public FluidContainerIngredient(TagKey<Fluid> tag, int amount) {
        this(new SizedFluid(List.of(new FluidChoice(Optional.empty(), Optional.of(tag))), amount));
    }

    @Override
    public boolean test(ItemStack stack) {
        return extract(stack, false) != null;
    }

    @Override
    public List<ItemStack> getMatchingStacks() {
        return fluid.choices.stream().flatMap(FluidChoice::fluids).distinct()
                .map(holder -> holder.value().getBucket().getDefaultInstance())
                .filter(this::test).toList();
    }

    @Override
    public boolean requiresTesting() {
        return true;
    }

    @Override
    public CustomIngredientSerializer<?> getSerializer() {
        return GTIngredientTypes.FLUID_CONTAINER_INGREDIENT;
    }

    /** Null means no exact transfer was possible; EMPTY is a successful, consumed container. */
    public @Nullable ItemStack getExtractedStack(ItemStack input) {
        return extract(input, true);
    }

    private @Nullable ItemStack extract(ItemStack stack, boolean remainder) {
        if (stack.isEmpty()) return null;
        // Supply a writable, isolated slot. Never mutate or drain the crafting input itself.
        var slot = new SingleItemStorage() {
            @Override
            protected long getCapacity(ItemVariant variant) {
                return 1;
            }
        };
        slot.variant = ItemVariant.of(stack.copyWithCount(1));
        slot.amount = 1;
        var storage = ContainerItemContext.ofSingleSlot(slot).find(FluidStorage.ITEM);
        if (storage == null || !storage.supportsExtraction()) return null;

        // Neo uses mB; Fabric uses droplets. Widen first to avoid overflow on large recipes.
        long amount = fluid.amount * (FluidConstants.BUCKET / MILLIBUCKETS_PER_BUCKET);
        for (var view : storage.nonEmptyViews()) {
            FluidVariant variant = view.getResource();
            if (view.getAmount() < amount || !fluid.test(variant)) continue;
            try (var transaction = Transaction.openOuter()) {
                if (storage.extract(variant, amount, transaction) != amount) continue;
                // Read the tentative resulting item, then roll back even this local transaction.
                // Providers cannot publish commit callbacks during a matcher or remainder query.
                return remainder && !slot.variant.isBlank() ? slot.variant.toStack() : ItemStack.EMPTY;
            }
        }
        return null;
    }

    // Sized crafting predicate in native nested form. The stock crafting declarations use tags.
    // This admits fluid, tag and nonempty unions; typed GT machine predicates are not implemented here.
    public record SizedFluid(List<FluidChoice> choices, int amount) {
        private static final Codec<List<FluidChoice>> CHOICES = Codec.either(FluidChoice.CODEC,
                FluidChoice.CODEC.listOf().validate(list -> list.isEmpty()
                        ? DataResult.error(() -> "Fluid ingredient cannot be empty") : DataResult.success(list)))
                .xmap(value -> value.map(List::of, list -> list),
                        choices -> choices.size() == 1 ? Either.left(choices.getFirst()) : Either.right(choices));

        private static final Codec<SizedFluid> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                CHOICES.fieldOf("ingredient").forGetter(SizedFluid::choices),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("amount")
                        .xmap(amount -> amount.orElse(MILLIBUCKETS_PER_BUCKET), Optional::of).forGetter(SizedFluid::amount)
        ).apply(instance, SizedFluid::new));

        public SizedFluid {
            choices = List.copyOf(choices);
            if (choices.isEmpty() || amount <= 0) throw new IllegalArgumentException("Empty or unsized fluid ingredient");
        }

        boolean test(FluidVariant variant) {
            return !variant.isBlank() && choices.stream().anyMatch(choice -> choice.test(variant.getFluid()));
        }
    }

    public record FluidChoice(Optional<Holder<Fluid>> fluid, Optional<TagKey<Fluid>> tag) {
        private static final Codec<FluidChoice> CODEC = RecordCodecBuilder.<FluidChoice>create(instance -> instance.group(
                BuiltInRegistries.FLUID.holderByNameCodec().optionalFieldOf("fluid").forGetter(FluidChoice::fluid),
                TagKey.codec(Registries.FLUID).optionalFieldOf("tag").forGetter(FluidChoice::tag),
                ResourceLocation.CODEC.optionalFieldOf("type").flatXmap(type -> type.isPresent()
                        ? DataResult.error(() -> "Unsupported typed fluid ingredient: " + type.get())
                        : DataResult.success(type), DataResult::success).forGetter(choice -> Optional.empty())
        ).apply(instance, (fluid, tag, ignored) -> new FluidChoice(fluid, tag))).validate(choice -> {
            if (choice.fluid.isPresent() == choice.tag.isPresent() || choice.fluid.filter(h -> h.value() == Fluids.EMPTY).isPresent()) {
                return DataResult.error(() -> "Expected a nonempty fluid or a fluid tag");
            }
            return DataResult.success(choice);
        });

        boolean test(Fluid candidate) {
            return fluid.map(holder -> holder.value() == candidate)
                    .orElseGet(() -> candidate.builtInRegistryHolder().is(tag.orElseThrow()));
        }

        Stream<Holder<Fluid>> fluids() {
            return tag.isPresent() ? BuiltInRegistries.FLUID.getTag(tag.get()).stream().flatMap(HolderSet::stream)
                    : fluid.stream();
        }
    }
}
