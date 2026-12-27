package com.celestialascent.evolution.build;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A number a perk's or a power's text shows, and how the source of a text writes it: English "10%%", "0.5"; German
 * "10 %%", "0,5" (a percent sign is written %% in the language files and the Codex). The drift tests check that each text
 * shows its entry's numbers.
 */
public record Shown(double value, boolean percent) {
    /** A share as a percentage: 0.1 shows 10, 0.0125 shows 1.25. */
    public static Shown pct(double share) {
        return new Shown(BigDecimal.valueOf(share * 100).setScale(2, RoundingMode.HALF_UP).doubleValue(), true);
    }

    public static Shown num(double value) {
        return new Shown(value, false);
    }

    /** Ticks shown as seconds. */
    public static Shown secs(int ticks) {
        return new Shown(ticks / 20.0, false);
    }

    /** As an English source writes it. */
    public String en() {
        return plain() + (percent ? "%%" : "");
    }

    /** As a German source writes it: a decimal comma, a space before %. */
    public String de() {
        return plain().replace('.', ',') + (percent ? " %%" : "");
    }

    private String plain() {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
