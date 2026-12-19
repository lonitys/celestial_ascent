package com.celestialascent.ascendant;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Every damage number of the First Ascendant (B3a decision E5): tier-I constants at his typical hit m = 24, so R1 is
 * [12, 48], R2 60 an attack, R3 12 a second. Damage goes through CelestialBoss.strike, so presets, gear and tiers scale it
 * as every boss's. AscendantDamageTests checks every row. "Once" = each player at most once per hit pattern of one attack
 * run; the shadow (the Void realm, phase index 3) repeats the attack's last hit pattern 40 ticks later with that hit's
 * damage and counts as part of the attack, so phase 4's hits are lowered where attack plus shadow would pass R2. His
 * ascended form's numbers are the list {@link #FINALE}: each attack's hits, and the lower ones it deals when it leaves a
 * shadow (Shadow Echo's charge), so attack and shadow keep R2 as phase 4's do.
 */
public final class AscendantDamage {
    private AscendantDamage() {}

    /** m: his typical hit, the attack survey's median of his single hits (BossReference's row, B3b decision M). */
    public static final float TYPICAL = 24f;
    /** The one damage-over-time clock (decision E4e): at most one pulse a victim every this many ticks. */
    public static final int DOT_GATE = 20;

    // the base kit (phases 1 to 4)
    public static final float CROWN_1 = 14f, CROWN_2 = 14f, CROWN_3 = 18f;
    public static final float CROWN_1_P4 = 12f, CROWN_2_P4 = 12f, CROWN_3_P4 = 16f;
    public static final float LUNGE = 24f;
    public static final float VERDICT_SLAM = 30f, VERDICT_RING = 22f;
    public static final float RIPOSTE = 36f;
    // the Elements realm
    public static final float STORM_MIN = 12f;
    public static final float MAGMA_PULSE = 8f;
    public static final float CASCADE = 24f, WAVE = 26f;
    // the Ender realm
    public static final float BEAM = 20f, AFTERGLOW = 8f;
    /**
     * The beam's afterglow at tier I, pulsing once a second: twice, so 20 + 2 x 8 = 36 with its beam. Tier IV's lingering
     * x1.5 (CelestialBoss.hazardTicks) makes 60: three pulses, 44.
     */
    public static final int AFTERGLOW_TICKS = 40;
    public static final float BLINK = 18f, LANCE = 16f;
    // the Stars realm
    public static final float CONSTELLATION = 22f, STARFALL = 17f, CRESCENT = 20f;
    // the Void realm
    public static final float GRASP = 26f, RIFT = 20f, HOLE_EDGE = 6f;
    // the ascended form (stage 5); an attack that leaves a shadow (a Shadow Echo charge) deals its shadowed numbers
    public static final float GALE = 24f;
    public static final float DIVE = 30f, DIVE_SHADOWED = 26f;
    public static final float REALM_BEAM = 22f;
    public static final float CASCADE_GIANT = 24f, CASCADE_GIANT_SHADOWED = 20f;
    public static final float STARFALL_GIANT = 17f, STARFALL_GIANT_SHADOWED = 13f;
    public static final float BLINK_GIANT = 18f, BLINK_GIANT_SHADOWED = 13f;
    public static final float GRASP_GIANT = 28f, GRASP_GIANT_SHADOWED = 26f;
    /**
     * The Last Ascension's wave with every seal intact: half of an ultimate's limit (spec §2.4, §3.2: R2's 3.5 m), so its
     * two waves reach that limit, 42 a wave at m = 24.
     */
    public static final float BLAST = 3.5f * TYPICAL / 2;

    /** A wave with {@code intact} seals of four left: BLAST x intact / 4, rounded to a tenth (decision G); none with none. */
    public static float blast(int intact) {
        int n = Math.max(0, Math.min(4, intact));
        return Math.round(BLAST * n / 4f * 10f) / 10f;
    }

    /**
     * One attack's numbers: its hits on one player in phases 1 to 3 (each pattern once), its hits in phase 4 (empty: not a
     * phase 4 attack) and its shadow's hit (0: none). Immutable: the arrays are copied in and handed out as copies, so no
     * caller can change the table, and two rows with the same numbers are equal.
     */
    public record Attack(String id, float[] hits, float[] phase4, float shadow) {
        public Attack {
            hits = hits.clone();
            phase4 = phase4.clone();
        }

        /** Its hits in phases 1 to 3: a copy. */
        @Override
        public float[] hits() {
            return hits.clone();
        }

        /** Its hits in phase 4: a copy (empty: not a phase 4 attack). */
        @Override
        public float[] phase4() {
            return phase4.clone();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Attack a && id.equals(a.id) && Arrays.equals(hits, a.hits) && Arrays.equals(phase4, a.phase4)
                    && Float.compare(shadow, a.shadow) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, Arrays.hashCode(hits), Arrays.hashCode(phase4), shadow);
        }

        @Override
        public String toString() {
            return "Attack[" + id + ", hits=" + Arrays.toString(hits) + ", phase4=" + Arrays.toString(phase4) + ", shadow=" + shadow + "]";
        }

        public float total() {
            float t = 0;
            for (float x : hits) t += x;
            return t;
        }

        public float phase4Total() {
            float t = 0;
            for (float x : phase4) t += x;
            return t;
        }
    }

    /**
     * One stage-5 attack's numbers (BALANCE B3b): its hits on one player (each pattern once), its hits when it leaves a
     * shadow (a Shadow Echo charge: empty for an attack that never does), the shadow's hit (0: none), and whether it is an
     * ultimate (R2 then 3.5 m). Immutable as {@link Attack}.
     */
    public record FinaleAttack(String id, float[] hits, float[] shadowed, float shadow, boolean ultimate) {
        public FinaleAttack {
            hits = hits.clone();
            shadowed = shadowed.clone();
        }

        @Override
        public float[] hits() {
            return hits.clone();
        }

        @Override
        public float[] shadowed() {
            return shadowed.clone();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof FinaleAttack a && id.equals(a.id) && Arrays.equals(hits, a.hits) && Arrays.equals(shadowed, a.shadowed)
                    && Float.compare(shadow, a.shadow) == 0 && ultimate == a.ultimate;
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, Arrays.hashCode(hits), Arrays.hashCode(shadowed), shadow, ultimate);
        }

        @Override
        public String toString() {
            return "FinaleAttack[" + id + ", hits=" + Arrays.toString(hits) + ", shadowed=" + Arrays.toString(shadowed) + ", shadow=" + shadow
                    + (ultimate ? ", ultimate" : "") + "]";
        }

        public float total() {
            float t = 0;
            for (float x : hits) t += x;
            return t;
        }

        public float shadowedTotal() {
            float t = 0;
            for (float x : shadowed) t += x;
            return t;
        }
    }

    private static final float[] NONE = {};

    public static final List<Attack> ATTACKS = List.of(
            new Attack("crown_combo", new float[]{CROWN_1, CROWN_2, CROWN_3}, new float[]{CROWN_1_P4, CROWN_2_P4, CROWN_3_P4}, CROWN_3_P4),
            new Attack("ascendant_lunge", new float[]{LUNGE}, new float[]{LUNGE}, LUNGE),
            // slam or ring, once: the worst of the two; the shadow repeats the ring wave only
            new Attack("verdict", new float[]{VERDICT_SLAM}, new float[]{VERDICT_SLAM}, VERDICT_RING),
            // no area to repeat: no shadow
            new Attack("riposte_stance", new float[]{RIPOSTE}, new float[]{RIPOSTE}, 0f),
            new Attack("elemental_cascade", new float[]{CASCADE}, NONE, 0f),
            new Attack("elemental_wave", new float[]{WAVE}, NONE, 0f),
            new Attack("blink_chain", new float[]{BLINK, BLINK, BLINK}, NONE, 0f),
            new Attack("imperial_lance", new float[]{LANCE, LANCE, LANCE}, NONE, 0f),
            new Attack("starfall", new float[]{STARFALL, STARFALL, STARFALL}, NONE, 0f),
            new Attack("star_crescent", new float[]{CRESCENT, CRESCENT}, NONE, 0f),
            new Attack("void_grasp", new float[]{GRASP}, new float[]{GRASP}, GRASP),
            new Attack("void_rift", new float[]{RIFT}, new float[]{RIFT}, RIFT));

    public static @Nullable Attack row(String id) {
        for (Attack a : ATTACKS) if (a.id().equals(id)) return a;
        return null;
    }

    /** The ascended form's attacks (stage 5), in his registration's order. */
    public static final List<FinaleAttack> FINALE = List.of(
            new FinaleAttack("wing_gale", new float[]{GALE}, new float[]{GALE}, GALE, false),
            new FinaleAttack("crown_dive", new float[]{DIVE}, new float[]{DIVE_SHADOWED}, DIVE_SHADOWED, false),
            // no damage: his next three attacks leave shadows
            new FinaleAttack("shadow_echo", NONE, NONE, 0f, false),
            new FinaleAttack("four_realm_beam", new float[]{REALM_BEAM}, new float[]{REALM_BEAM}, REALM_BEAM, false),
            // each player once over the four circles; a storm circle's jump 12, shadowed too (R1's floor), within R2 with a later circle and the shadow
            new FinaleAttack("elemental_cascade_giant", new float[]{CASCADE_GIANT}, new float[]{CASCADE_GIANT_SHADOWED}, CASCADE_GIANT_SHADOWED, false),
            new FinaleAttack("starfall_giant", new float[]{STARFALL_GIANT, STARFALL_GIANT, STARFALL_GIANT},
                    new float[]{STARFALL_GIANT_SHADOWED, STARFALL_GIANT_SHADOWED, STARFALL_GIANT_SHADOWED}, STARFALL_GIANT_SHADOWED, false),
            new FinaleAttack("blink_chain_giant", new float[]{BLINK_GIANT, BLINK_GIANT, BLINK_GIANT},
                    new float[]{BLINK_GIANT_SHADOWED, BLINK_GIANT_SHADOWED, BLINK_GIANT_SHADOWED}, BLINK_GIANT_SHADOWED, false),
            // the pull deals nothing: the slash
            new FinaleAttack("void_grasp_giant", new float[]{GRASP_GIANT}, new float[]{GRASP_GIANT_SHADOWED}, GRASP_GIANT_SHADOWED, false),
            // two waves, a hazard (aimed at no one: no shield answers them, the seals do); each broken seal takes a
            // quarter off (blast); its scaled waves below R1's floor are the reward
            new FinaleAttack("final_ascension", new float[]{BLAST, BLAST}, NONE, 0f, true));

    public static @Nullable FinaleAttack finale(String id) {
        for (FinaleAttack a : FINALE) if (a.id().equals(id)) return a;
        return null;
    }

    /** The storm blade's jump (spec §2.2): half the hit, to 0.5 down, never under R1's 12. */
    public static float stormJump(float hit) {
        return Math.max(STORM_MIN, (float) Math.floor(hit) / 2f);
    }
}
