package com.gregtechceu.gtceu.common.blockentity;

import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;

import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/** Admission boundary for the LV preview, not a generic GT recipe executor. */
record ElectrolyzerRecipe(SizedIngredient input, Plan plan) {

    static @Nullable ElectrolyzerRecipe from(Identifier id, GTRecipe recipe) {
        if (recipe.duration <= 0 || !recipe.conditions.isEmpty() || !recipe.data.isEmpty()
                || !recipe.tickOutputs.isEmpty() || !recipe.inputChanceLogics.isEmpty()
                || !recipe.outputChanceLogics.isEmpty() || !recipe.tickInputChanceLogics.isEmpty()
                || !recipe.tickOutputChanceLogics.isEmpty() || recipe.parallels != 1
                || recipe.subtickParallels != 1 || recipe.batchParallels != 1) return null;

        var items = ItemRecipeCapability.CAP;
        var eu = EURecipeCapability.CAP;
        var in = guaranteedSingle(recipe.inputs, items);
        var out = guaranteedSingle(recipe.outputs, items);
        var tick = guaranteedSingle(recipe.tickInputs, eu);
        if (in == null || out == null || tick == null) return null;
        var energy = eu.of(tick.content());
        if (energy.amperage() != 1 || energy.voltage() <= 0 || energy.voltage() > LvSodiumBatteryItem.VOLTAGE) {
            return null;
        }

        // Outputs on main instantiate the ingredient's representative stack. Admit a concrete
        // item only, not a tag, alternative list or custom/component ingredient.
        var result = items.of(out.content());
        var ingredient = result.ingredient();
        if (ingredient.isCustom() || !(ingredient.getValues() instanceof HolderSet.Direct<?>)) return null;
        var item = ingredient.getSingleItem().orElse(null);
        if (item == null) return null;
        var output = new ItemStack(item, result.count());
        if (!Plan.validOutput(output)) return null;
        return new ElectrolyzerRecipe(items.of(in.content()), new Plan(id, output, recipe.duration, energy.voltage()));
    }

    private static @Nullable Content guaranteedSingle(Map<RecipeCapability<?>, List<Content>> contents,
                                                       RecipeCapability<?> capability) {
        var entries = contents.get(capability);
        if (contents.size() != 1 || entries == null || entries.size() != 1) return null;
        var entry = entries.getFirst();
        return entry.maxChance() > 0 && entry.chance() == entry.maxChance() ? entry : null;
    }

    /** Freeze the effective terms of a started job; a reload may change only future jobs. */
    record Plan(Identifier id, ItemStack output, int duration, long euPerTick) {

        static final Codec<Plan> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Plan::id),
                ItemStack.CODEC.validate(stack -> validOutput(stack) ?
                        DataResult.success(stack) : DataResult.error(() -> "Invalid Electrolyzer result"))
                        .fieldOf("output").forGetter(Plan::output),
                ExtraCodecs.POSITIVE_INT.fieldOf("duration").forGetter(Plan::duration),
                ExtraCodecs.intRange(1, (int) LvSodiumBatteryItem.VOLTAGE).xmap(Integer::longValue, Long::intValue)
                        .fieldOf("eu_per_tick").forGetter(Plan::euPerTick)
        ).apply(instance, Plan::new));

        private static boolean validOutput(ItemStack output) {
            return !output.isEmpty() && output.getCount() <= output.getMaxStackSize();
        }
    }
}
