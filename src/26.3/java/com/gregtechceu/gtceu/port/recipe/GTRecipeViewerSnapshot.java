package com.gregtechceu.gtceu.port.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplay;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A display-only projection. Never holds a native recipe, runtime index, or mutable stack. */
public record GTRecipeViewerSnapshot(List<Entry> entries) {

    public static final GTRecipeViewerSnapshot EMPTY = new GTRecipeViewerSnapshot(List.of());

    public GTRecipeViewerSnapshot {
        entries = List.copyOf(entries);
    }

    public static GTRecipeViewerSnapshot from(Set<RecipeType<?>> sentTypes, RecipeMap recipes) {
        var entries = new ArrayList<Entry>();
        for (var holder : recipes.values()) {
            if (holder.value() instanceof GTRecipe recipe && sentTypes.contains(recipe.getType()) &&
                    GTRecipeViewerSync.TYPES.contains(recipe.getType())) {
                entries.add(new Entry(holder.id().identifier(), recipe.getType().id, recipe.recipeCategory.id,
                        recipe.duration, slots(recipe.inputs), slots(recipe.outputs),
                        slots(recipe.tickInputs), slots(recipe.tickOutputs), recipe.getInputEUt(), recipe.getOutputEUt()));
            }
        }
        entries.sort(Comparator.comparing((Entry entry) -> entry.type().toString())
                .thenComparing(entry -> entry.id().toString()));
        return entries.isEmpty() ? EMPTY : new GTRecipeViewerSnapshot(entries);
    }

    private static List<Slot> slots(Map<RecipeCapability<?>, List<Content>> side) {
        var slots = new ArrayList<Slot>();
        for (var content : side.getOrDefault(ItemRecipeCapability.CAP, List.of())) {
            var sized = ItemRecipeCapability.CAP.of(content.content());
            slots.add(new Slot(ItemRecipeCapability.CAP.id, sized.ingredient().display(), sized.count(),
                    content.chance(), content.maxChance()));
        }
        for (var content : side.getOrDefault(FluidRecipeCapability.CAP, List.of())) {
            var sized = FluidRecipeCapability.CAP.of(content.content());
            slots.add(new Slot(FluidRecipeCapability.CAP.id, sized.ingredient().display(), sized.amount(),
                    content.chance(), content.maxChance()));
        }
        return List.copyOf(slots);
    }

    public record Entry(Identifier id, Identifier type, Identifier category, int duration,
                        List<Slot> inputs, List<Slot> outputs, List<Slot> tickInputs, List<Slot> tickOutputs,
                        EnergyStack inputEUt, EnergyStack outputEUt) {

        public Entry {
            inputs = List.copyOf(inputs);
            outputs = List.copyOf(outputs);
            tickInputs = List.copyOf(tickInputs);
            tickOutputs = List.copyOf(tickOutputs);
        }
    }

    /** The loader's slot display, an item count or fluid amount in mB, and raw chance fields. */
    public record Slot(Identifier capability, SlotDisplay display, int amount, int chance, int maxChance) {}
}
