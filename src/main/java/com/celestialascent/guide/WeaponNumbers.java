package com.celestialascent.guide;

import com.celestialascent.armor.SetId;
import com.celestialascent.core.Units;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.BuildTexts;
import com.celestialascent.evolution.build.Shown;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.ranged.RangedAbilities;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.ShotDamage;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The weapons' numbers in the Codex and on JEI's pages. A text names one in braces, "{load}", and gets it from the code, as
 * its language writes it ("1.5", German "1,5"): when a value changes, no text needs an edit, only a new run of the datagen.
 */
public final class WeaponNumbers {
    private WeaponNumbers() {}

    private static final Pattern NAME = Pattern.compile("\\{(\\w+)}");
    /** The sets in the tables, English and German, in SetId's order. */
    private static final String[][] SETS = {{"Titan", "Imperial", "Stellar", "Void", "Ascendant"}, {"Titan", "Imperial", "Stellar", "Leere", "Aufstieg"}};

    /** Each number's name in the texts, and how a language (BuildTexts.EN or DE) writes it. A share is a percentage without its sign. */
    private static final Map<String, Function<Integer, String>> NUMBERS = Map.ofEntries(
            Map.entry("damage", lang -> table(lang, set -> Arrays.stream(WeaponKind.values()).filter(k -> !k.ranged()).map(k -> number(WeaponTier.of(set).damage(k), lang)).collect(Collectors.joining(" / ")))),
            Map.entry("bow_damage", lang -> table(lang, set -> together(stages(st -> RangedValues.damage(set, WeaponKind.BOW, st), lang)))),
            Map.entry("crossbow_damage", lang -> table(lang, set -> together(stages(st -> RangedValues.damage(set, WeaponKind.CROSSBOW, st), lang)))),
            Map.entry("draw", lang -> number(RangedValues.DRAW / 20.0, lang)),
            Map.entry("load", lang -> number(RangedValues.LOAD / 20.0, lang)),
            Map.entry("gap", lang -> number(RangedValues.BOLT_GAP / 20.0, lang)),
            Map.entry("walk", lang -> share(RangedValues.DRAW_WALK, lang)),
            Map.entry("vanilla_walk", lang -> share(RangedValues.USE_WALK, lang)),
            Map.entry("player_bolt", lang -> share(RangedValues.PLAYER_BOLT, lang)),
            Map.entry("power", lang -> number(ShotDamage.POWER, lang)),
            Map.entry("bane", lang -> number(Enchants.BANE_DAMAGE, lang)),
            Map.entry("bane_bow", lang -> tenths(Enchants.BANE_DAMAGE * RangedValues.factor(WeaponKind.BOW), lang)),
            Map.entry("bane_crossbow", lang -> tenths(Enchants.BANE_DAMAGE * RangedValues.factor(WeaponKind.CROSSBOW), lang)),
            Map.entry("ender_range", lang -> stages(RangedAbilities::enderRange, lang)),
            Map.entry("ender_cooldown", lang -> stages(st -> WeaponAbilities.enderCooldown(st) / 20.0, lang)),
            Map.entry("ranged_void_heal", lang -> stages(st -> 100 * RangedAbilities.voidHeal(st), lang)));

    public static String en(String text) {
        return fill(text, BuildTexts.EN);
    }

    public static String de(String text) {
        return fill(text, BuildTexts.DE);
    }

    private static String fill(String text, int lang) {
        return NAME.matcher(text).replaceAll(m -> {
            Function<Integer, String> number = NUMBERS.get(m.group(1));
            if (number == null) throw new IllegalStateException("no number " + m.group() + " for: " + text);
            return Matcher.quoteReplacement(number.apply(lang));
        });
    }

    /** The values on one line: a page has no room for them beside a set's name, so they all go to the line under it. */
    private static String together(String values) {
        return values.replace(' ', Units.NO_BREAK);
    }

    /** A line a set: its name and {@code row}. */
    private static String table(int lang, Function<SetId, String> row) {
        return Arrays.stream(SetId.values()).map(set -> SETS[lang][set.ordinal()] + " " + row.apply(set)).collect(Collectors.joining("\n"));
    }

    /** "24 / 32 / 40 / 48 / 56": the values at stages I to V. */
    private static String stages(IntToDoubleFunction value, int lang) {
        return IntStream.rangeClosed(1, Stages.MAX_STAGE).mapToObj(st -> number(value.applyAsDouble(st), lang)).collect(Collectors.joining(" / "));
    }

    private static String share(double share, int lang) {
        return number(100 * share, lang);
    }

    /** To one decimal. */
    private static String tenths(double value, int lang) {
        return number(Math.round(value * 10) / 10.0, lang);
    }

    private static String number(double value, int lang) {
        Shown shown = Shown.num(value);
        return lang == BuildTexts.DE ? shown.de() : shown.en();
    }
}
