package com.gregtechceu.gtceu.common.recipe.condition;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;

import com.google.common.base.Suppliers;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class AdjacentConditionSupport {

    // The same 18 face/edge offsets as the native GTUtil.NON_CORNER_NEIGHBOURS.
    private static final List<BlockPos> OFFSETS = BlockPos.betweenClosedStream(-1, -1, -1, 1, 1, 1)
            .filter(pos -> (pos.getX() == 0 || pos.getY() == 0 || pos.getZ() == 0) && !pos.equals(BlockPos.ZERO))
            .map(BlockPos::immutable).toList();

    private AdjacentConditionSupport() {}

    static <T> Codec<Supplier<T>> resolveAfterTagsLoad(Codec<T> codec) {
        return new Codec<>() {

            @Override
            public <D> DataResult<Pair<Supplier<T>, D>> decode(DynamicOps<D> ops, D input) {
                // Recipe loading can precede registry tag binding. Retain RegistryOps for later resolution.
                return DataResult.success(Pair.of(Suppliers.memoize(() -> codec.parse(ops, input).getOrThrow()), input));
            }

            @Override
            public <D> DataResult<D> encode(Supplier<T> input, DynamicOps<D> ops, D prefix) {
                return codec.encode(input.get(), ops, prefix);
            }
        };
    }

    static <T> boolean matches(RecipeCondition.Context context, List<HolderSet<T>> selectors,
                               BiPredicate<BlockPos, HolderSet<T>> predicate) {
        var remaining = new LinkedHashSet<>(selectors);
        if (remaining.isEmpty()) return true;
        for (var offset : OFFSETS) {
            var pos = context.pos().offset(offset);
            for (var it = remaining.iterator(); it.hasNext();) {
                if (predicate.test(pos, it.next())) {
                    it.remove();
                    break; // Each neighbor supplies at most one selector.
                }
            }
            if (remaining.isEmpty()) return true;
        }
        return false;
    }

    static <T> List<HolderSet<T>> resolve(List<Supplier<HolderSet<T>>> selectors, @Nullable GTRecipe recipe,
                                          String firstKey, String secondKey, Registry<T> registry, Predicate<T> valid) {
        if (!selectors.isEmpty()) return selectors.stream().map(Supplier::get).toList();
        if (recipe == null || !recipe.data.contains(firstKey) || !recipe.data.contains(secondKey)) return List.of();

        // Legacy recipe NBT belongs to this recipe, not the shared condition template.
        List<HolderSet<T>> result = new ArrayList<>(2);
        for (String key : List.of(firstKey, secondKey)) {
            T value = registry.get(ResourceLocation.parse(recipe.data.getString(key)));
            if (value != null && valid.test(value)) result.add(HolderSet.direct(registry.wrapAsHolder(value)));
        }
        return result;
    }
}
