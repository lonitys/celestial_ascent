package com.celestialascent.evolution;

/** The Roman numerals I to V: evolution stages, and the Ascension tiers (boss.ascension.AscensionTier delegates here). */
public final class Numerals {
    private Numerals() {}

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /** The numeral of {@code n}, clamped to I..V (0, a stack or save without a number, reads I). */
    public static String roman(int n) {
        return ROMAN[Math.max(1, Math.min(ROMAN.length, n)) - 1];
    }
}
