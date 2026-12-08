package com.gregtechceu.gtceu.api.data.chemical.material.info;

import org.jetbrains.annotations.ApiStatus;

/** The digit substitution used by GT chemical formulas, without unrelated display/config dependencies. */
@ApiStatus.Internal
public final class FormulaFormatting {

    private static final String SUBSCRIPT = "₀₁₂₃₄₅₆₇₈₉";
    private static final String SUPERSCRIPT = "⁰¹²³⁴⁵⁶⁷⁸⁹";

    private FormulaFormatting() {}

    public static String subscript(String value) {
        return replaceDigits(value, SUBSCRIPT);
    }

    public static String superscript(String value) {
        return replaceDigits(value, SUPERSCRIPT);
    }

    private static String replaceDigits(String value, String digits) {
        char[] chars = value.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] >= '0' && chars[i] <= '9') chars[i] = digits.charAt(chars[i] - '0');
        }
        return new String(chars);
    }
}
