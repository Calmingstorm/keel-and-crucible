package com.gregtechceu.gtceu.api.recipe.content;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ContentModifier(double multiplier, double addition) {

    public static final ContentModifier IDENTITY = new ContentModifier(1, 0);

    public static ContentModifier multiplier(double multiplier) {
        return multiplier == 1 ? IDENTITY : new ContentModifier(multiplier, 0);
    }

    public static ContentModifier addition(double addition) {
        return addition == 0 ? IDENTITY : new ContentModifier(1, addition);
    }

    public int apply(int number) {
        return (int) (number * multiplier + addition);
    }

    public long apply(long number) {
        return (long) (number * multiplier + addition);
    }

    public float apply(float number) {
        return (float) (number * multiplier + addition);
    }

    public double apply(double number) {
        return number * multiplier + addition;
    }

    public Map<RecipeCapability<?>, List<Content>> applyContents(Map<RecipeCapability<?>, List<Content>> contents) {
        Map<RecipeCapability<?>, List<Content>> copy = new LinkedHashMap<>();
        contents.forEach((capability, entries) -> {
            if (!entries.isEmpty()) {
                copy.put(capability, entries.stream().map(content -> content.copy(capability, this)).toList());
            }
        });
        return copy;
    }
}
