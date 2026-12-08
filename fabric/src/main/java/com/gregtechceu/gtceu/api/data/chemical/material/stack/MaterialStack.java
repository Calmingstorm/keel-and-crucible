package com.gregtechceu.gtceu.api.data.chemical.material.stack;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;

import java.util.Objects;

/** An amount of material in a chemical composition (not an ItemStack count). */
public record MaterialStack(Material material, long amount) {
    public MaterialStack {
        Objects.requireNonNull(material);
        if (amount < 1) throw new IllegalArgumentException("Non-positive material amount: " + amount);
    }

    @Override
    public String toString() {
        String formula = material.getChemicalFormula();
        if (formula.isEmpty()) formula = "?";
        else if (material.getMaterialComponents().size() > 1) formula = "(" + formula + ")";
        return amount > 1 ? formula + subscript(Long.toString(amount)) : formula;
    }

    private static String subscript(String digits) {
        StringBuilder result = new StringBuilder(digits.length());
        for (int i = 0; i < digits.length(); i++) result.append((char) ('₀' + digits.charAt(i) - '0'));
        return result.toString();
    }
}
