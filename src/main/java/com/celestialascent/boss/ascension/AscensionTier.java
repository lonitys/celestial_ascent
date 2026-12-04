package com.celestialascent.boss.ascension;

import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * The Ascension tiers (B2a spec §1, §2): a boss fought again at tier II to V. Each tier multiplies its health and damage on
 * top of the preset and its own section ({@link #apply}: B1's resolver, then the tier), keeps what the tiers below add, and
 * adds its reinforcement through the boss's existing systems:
 * <ul>
 *   <li>III: the attacks and combos of the boss's next stage one stage early ({@link #earlierMoves}, {@link #attackPhase});
 *       a boss whose attacks no stage gates gets its combo cooldowns at {@link #FALLBACK_COMBO_PACE} instead;</li>
 *   <li>IV: every add cap ({@link #cap}) and every lingering hazard's duration ({@link #longer}) x{@link #REINFORCED},
 *       rounded down;</li>
 *   <li>V: a rage the first time its health drops below {@link #RAGE_SHARE}: threats at {@link #RAGE_PACE}
 *       ({@link #threatPace}, {@link #cooldownAfter}), defensive cooldowns at their value (B1 decision 25).</li>
 * </ul>
 * Health and damage of tiers II to V come from the config ({@code ascension.healthPerTier}, {@code damagePerTier}),
 * validated by {@link #table}. Server side, as B1's tuning: nothing a player sees may depend on the config's values (the
 * texts quote {@link #DEFAULT_HEALTH} and {@link #DEFAULT_DAMAGE}).
 */
public enum AscensionTier {
    I(1), II(2), III(3), IV(4), V(5);

    public static final int MAX = 5;
    /** Health and damage of tiers II to V when the config holds no valid list: the spec's table (§1). */
    public static final List<Double> DEFAULT_HEALTH = List.of(1.2, 1.4, 1.6, 1.8), DEFAULT_DAMAGE = List.of(1.25, 1.5, 1.75, 2.0);
    /** Tier IV's factor on every add cap and on every lingering hazard's duration (both rounded down). */
    public static final double REINFORCED = 1.5;
    /** Tier V: the rage starts the first time its health drops below this share of its max health. */
    public static final float RAGE_SHARE = 0.25f;
    /** Tier V in rage: the attack pace on threats (attack cooldowns without a floor, combo cooldowns, the gap after an attack). */
    public static final double RAGE_PACE = 0.8;
    /** Tier III for a boss whose attacks no stage gates: its combo cooldowns at this pace instead of earlier moves. */
    public static final double FALLBACK_COMBO_PACE = 0.8;
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /** 1 to 5. */
    public final int number;

    AscensionTier(int number) {
        this.number = number;
    }

    /** The tier with this number, clamped to I..V (0, a save without a tier, is I). */
    public static AscensionTier of(int number) {
        return values()[Math.max(1, Math.min(MAX, number)) - 1];
    }

    /** The Roman numeral of a tier number, clamped to I..V (the boss bar on the client has only the number). */
    public static String roman(int number) {
        return ROMAN[Math.max(1, Math.min(MAX, number)) - 1];
    }

    public String roman() {
        return roman(number);
    }

    /** Its name's key: Empowered, Unbound, Besieging, Relentless (tier I has none). */
    public String nameKey() {
        return "ascension.celestialascent.tier." + number;
    }

    /** "Tier IV · Besieging" ("Stufe IV · Bedrängend"); tier I, without a name: "Tier I". */
    public MutableComponent title() {
        return this == I ? Component.translatable("ascension.celestialascent.tier_plain", roman())
                : Component.translatable("ascension.celestialascent.tier_line", roman(), Component.translatable(nameKey()));
    }

    /** Ascension Seals a summon at this tier costs on top of the summoning item. */
    public int seals() {
        return this == I ? 0 : 1;
    }

    /** Splitters of the boss a summon at this tier costs (III 1, IV 2, V 3). */
    public int splitters() {
        return Math.max(0, number - 2);
    }

    /** Splitters of the boss a win at this tier pays each player who meets the loot share (one less than the tier). */
    public int splitterReward() {
        return Math.max(0, number - 1);
    }

    /** Whether a first win at this tier gives a trophy (II to V). */
    public boolean hasTrophy() {
        return number >= 2;
    }

    public boolean earlierMoves() {
        return number >= 3;
    }

    public boolean moreAdds() {
        return number >= 4;
    }

    public boolean longerHazards() {
        return number >= 4;
    }

    public boolean rage() {
        return number >= 5;
    }

    /** An add cap at this tier: x{@link #REINFORCED} from IV on, rounded down. */
    public int cap(int base) {
        return moreAdds() ? (int) Math.floor(base * REINFORCED) : base;
    }

    /** A lingering hazard's duration (or its pulse count) at this tier: x{@link #REINFORCED} from IV on, rounded down. */
    public int longer(int ticks) {
        return longerHazards() ? (int) Math.floor(ticks * REINFORCED) : ticks;
    }

    /**
     * The stage whose attack and combo lists a boss in stage {@code phase} draws from: from III on the next one, never past
     * its last ({@code lastPhase}, the number of its stage thresholds).
     */
    public static int attackPhase(int phase, int lastPhase, AscensionTier t) {
        return t.earlierMoves() ? Math.min(phase + 1, lastPhase) : phase;
    }

    /** The pace of a boss's threats: its tuning's, x{@link #RAGE_PACE} in rage. */
    public static double threatPace(double pace, boolean rage) {
        return rage ? pace * RAGE_PACE : pace;
    }

    /**
     * The cooldown an attack starts as it ends: a threat's at the threat pace, a defence's ({@link BossAttack#hasCooldownFloor})
     * at the tuning's pace, so a rage never shortens a heal, a shield or an immunity (B1 decision 25).
     */
    public static int cooldownAfter(BossAttack a, double pace, boolean rage) {
        return a.hasCooldownFloor() ? a.cooldownAt(pace) : a.cooldownAt(threatPace(pace, rage));
    }

    /** Its health multiplier (I: 1): the config's {@code healthPerTier}, validated ({@link #table}). */
    public double health() {
        return this == I ? 1 : table(config(true), DEFAULT_HEALTH)[number - 2];
    }

    /** Its damage multiplier (I: 1): the config's {@code damagePerTier}, validated ({@link #table}). */
    public double damage() {
        return this == I ? 1 : table(config(false), DEFAULT_DAMAGE)[number - 2];
    }

    /** B1's tuning at this tier: its health and damage multiplied, everything else (pace, gear scaling, net) as it is. */
    public BossTuning apply(BossTuning t) {
        if (this == I) return t;
        return t.withHealth(t.health() * health()).withDamage(t.damage() * damage());
    }

    /** Whether tiers are on ({@code ascension.enabled}); on before the config has loaded. */
    public static boolean enabled() {
        return !ModConfig.SPEC.isLoaded() || ModConfig.ASCENSION_ENABLED.get();
    }

    /**
     * Tiers II to V from a config list: exactly four numbers, each finite and at least 1; any other list (missing, too
     * short or long, a value below 1, NaN, not a number) gives {@code fallback} whole.
     */
    public static double[] table(List<?> raw, List<Double> fallback) {
        double[] out = new double[MAX - 1];
        if (raw != null && raw.size() == MAX - 1) {
            boolean ok = true;
            for (int i = 0; i < out.length && ok; i++) {
                ok = raw.get(i) instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= 1;
                if (ok) out[i] = ((Number) raw.get(i)).doubleValue();
            }
            if (ok) return out;
        }
        for (int i = 0; i < out.length; i++) out[i] = fallback.get(i);
        return out;
    }

    private static List<?> config(boolean health) {
        if (!ModConfig.SPEC.isLoaded()) return null;
        return health ? ModConfig.ASCENSION_HEALTH.get() : ModConfig.ASCENSION_DAMAGE.get();
    }

    /** What a summon at this tier costs on top of the summoning item: "1 seal, 2 splitters"; tier I "no extra cost". */
    public MutableComponent costText() {
        if (this == I) return Component.translatable("ascension.celestialascent.cost.none");
        MutableComponent out = Component.translatable("ascension.celestialascent.cost.seal");
        int k = splitters();
        if (k == 1) out.append(", ").append(Component.translatable("ascension.celestialascent.cost.splitter"));
        else if (k > 1) out.append(", ").append(Component.translatable("ascension.celestialascent.cost.splitters", k));
        return out;
    }
}
