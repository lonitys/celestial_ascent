package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B3a decision E5: the First Ascendant's damage table, checked from its constants. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantDamageTests {
    static final String KIT = "b3a_kit";
    static final String MOVES = "b3b_moves";

    private static float ceilTo(double v, double step) { return (float) (Math.ceil(v / step - 1e-9) * step); }
    private static float floorTo(double v, double step) { return (float) (Math.floor(v / step + 1e-9) * step); }

    private static float max(float[] xs) {
        float m = 0;
        for (float x : xs) m = Math.max(m, x);
        return m;
    }

    /**
     * Every hit in R1 [12, 48], every attack in R2 (60), phase 4's lowered hits plus the shadow in R2, every damage over
     * time in R3 (12 a second), the storm jump never under 12 and never pushing an attack past R2, the beam with its
     * afterglow (tier IV's longer one too) in R2.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void everyNumberKeepsR1R2R3(GameTestHelper h) {
        double m = BossReference.row("first_ascendant").typicalHit();
        CoreTests.eq(h, (double) AscendantDamage.TYPICAL, m, "the table's m is his row's typical hit");
        float low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5), r2 = (float) (2.5 * m), r3 = (float) (0.5 * m);
        CoreTests.eq(h, 12f, low, "R1's low end at m 24");
        CoreTests.eq(h, 48f, high, "R1's high end at m 24");
        Set<String> ids = new HashSet<>();
        for (AscendantDamage.Attack a : AscendantDamage.ATTACKS) {
            h.assertTrue(ids.add(a.id()), "one row per attack: " + a.id());
            h.assertTrue(a.hits().length > 0, a.id() + " has hits");
            for (float x : a.hits()) h.assertTrue(x >= low && x <= high, a.id() + ": hit " + x + " outside R1");
            h.assertTrue(a.total() <= r2, a.id() + ": " + a.total() + " over R2 " + r2);
            for (int k = 0; k < a.hits().length; k++) {
                float jump = AscendantDamage.stormJump(a.hits()[k]);
                h.assertTrue(jump >= low, a.id() + ": a storm jump of " + jump + " under R1");
                float rest = 0;
                for (int j = k + 1; j < a.hits().length; j++) rest += a.hits()[j];
                h.assertTrue(jump + rest <= r2, a.id() + ": a jump from hit " + k + " and the hits after it: " + (jump + rest) + " over R2");
            }
            if (a.phase4().length > 0) {
                CoreTests.eq(h, a.hits().length, a.phase4().length, a.id() + ": one phase 4 number per hit");
                for (float x : a.phase4()) h.assertTrue(x >= low && x <= high, a.id() + ": phase 4 hit " + x + " outside R1");
                if (a.shadow() > 0) {
                    h.assertTrue(a.shadow() >= low && a.shadow() <= max(a.phase4()), a.id() + ": the shadow repeats one hit, never more");
                }
                h.assertTrue(a.phase4Total() + a.shadow() <= r2, a.id() + ": phase 4 " + a.phase4Total() + " + shadow " + a.shadow() + " over R2");
            } else {
                CoreTests.eq(h, 0f, a.shadow(), a.id() + ": a shadow only in the Void realm");
            }
        }
        CoreTests.eq(h, 12, ids.size(), "the knight's 12 attacks (decision K)");
        for (float dot : new float[]{AscendantDamage.MAGMA_PULSE, AscendantDamage.AFTERGLOW, AscendantDamage.HOLE_EDGE}) {
            h.assertTrue(dot * 20f / AscendantDamage.DOT_GATE <= r3, "a damage over time of " + dot + " per pulse over R3");
        }
        for (float sig : new float[]{AscendantDamage.BEAM, AscendantDamage.CONSTELLATION, AscendantDamage.RIPOSTE}) {
            h.assertTrue(sig >= low && sig <= high, "a signature hit of " + sig + " outside R1");
        }
        for (int glow : new int[]{AscendantDamage.AFTERGLOW_TICKS, AscendantDamage.AFTERGLOW_TICKS * 3 / 2}) {
            float beam = AscendantDamage.BEAM + AscendantDamage.AFTERGLOW * (glow / AscendantDamage.DOT_GATE);
            h.assertTrue(beam <= r2, "beam and afterglow over " + glow + " ticks: " + beam + " over R2");
        }
        CoreTests.eq(h, 12f, AscendantDamage.stormJump(14), "half of 14 is under 12: 12");
        CoreTests.eq(h, 15f, AscendantDamage.stormJump(30), "half of 30");
        CoreTests.eq(h, 12.5f, AscendantDamage.stormJump(25), "half of 25 to 0.5 down");
        // The table cannot be changed through a row: hits() and phase4() hand out copies.
        AscendantDamage.Attack crown = AscendantDamage.row("crown_combo");
        crown.hits()[0] = 99f;
        crown.phase4()[0] = 99f;
        CoreTests.eq(h, AscendantDamage.CROWN_1, crown.hits()[0], "the crown's first hit unchanged through a copy");
        CoreTests.eq(h, AscendantDamage.CROWN_1_P4, crown.phase4()[0], "its phase 4 hit too");
        h.succeed();
    }

    /** Every attack he has has its row (the knight's or the finale's), and every row is an attack of his. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void everyAttackOfHisHasARow(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (BossAttack a : k.moveset()) {
            h.assertTrue(AscendantDamage.row(a.id) != null || AscendantDamage.finale(a.id) != null, a.id + " has no row in AscendantDamage");
        }
        for (AscendantDamage.Attack row : AscendantDamage.ATTACKS) h.assertTrue(k.attack(row.id()) != null, row.id() + " is a row but no attack of his");
        for (AscendantDamage.FinaleAttack row : AscendantDamage.FINALE) h.assertTrue(k.attack(row.id()) != null, row.id() + " is a row but no attack of his");
        k.discard();
        h.succeed();
    }

    /**
     * The ascended form's table (BALANCE B3b): one row per stage-5 attack of his, each allowed only in stage 5; every hit
     * in R1; an attack's total within R2 (an ultimate's within 3.5 m); an attack that leaves a shadow keeps its shadowed
     * hits in R1 and, with its shadow (one of them, never more), within R2; Shadow Echo deals nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES)
    public static void theFinaleKeepsR1R2R3(GameTestHelper h) {
        double m = BossReference.row("first_ascendant").typicalHit();
        float low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5), r2 = (float) (2.5 * m), ultimate = (float) (3.5 * m);
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        Set<String> ids = new HashSet<>();
        for (AscendantDamage.FinaleAttack a : AscendantDamage.FINALE) {
            h.assertTrue(ids.add(a.id()), "one row per attack: " + a.id());
            BossAttack attack = k.attack(a.id());
            h.assertTrue(attack != null, a.id() + " is his");
            for (int p = 0; p <= FirstAscendant.ASCENDED; p++) CoreTests.eq(h, p == FirstAscendant.ASCENDED, attack.allowedIn(p), a.id() + " in stage index " + p);
            CoreTests.eq(h, a.ultimate(), attack.isUltimate(), a.id() + ": an ultimate as its row says");
            if (a.hits().length == 0) {
                CoreTests.eq(h, "shadow_echo", a.id(), "only Shadow Echo deals nothing");
                CoreTests.eq(h, 0, a.shadowed().length, a.id() + ": no shadowed hits");
                continue;
            }
            for (float x : a.hits()) h.assertTrue(x >= low && x <= high, a.id() + ": hit " + x + " outside R1");
            h.assertTrue(a.total() <= (a.ultimate() ? ultimate : r2), a.id() + ": " + a.total() + " over R2");
            if (a.shadowed().length == 0) {
                CoreTests.eq(h, 0f, a.shadow(), a.id() + ": no shadow without shadowed hits");
                continue;
            }
            CoreTests.eq(h, a.hits().length, a.shadowed().length, a.id() + ": one shadowed number per hit");
            float worst = 0;
            for (float x : a.shadowed()) {
                h.assertTrue(x >= low && x <= high, a.id() + ": shadowed hit " + x + " outside R1");
                worst = Math.max(worst, x);
            }
            h.assertTrue(a.shadow() >= low && a.shadow() <= worst, a.id() + ": the shadow repeats one hit, never more");
            h.assertTrue(a.shadowedTotal() + a.shadow() <= r2, a.id() + ": " + a.shadowedTotal() + " + shadow " + a.shadow() + " over R2");
        }
        // The giant cascade's circles carry their element: the storm's jump (half the hit, never under 12) to a player its
        // circle missed, then a later circle and its shadow on that player, all within R2.
        AscendantDamage.FinaleAttack cascade = AscendantDamage.finale("elemental_cascade_giant");
        h.assertTrue(cascade != null, "the giant cascade's row");
        float jump = AscendantDamage.stormJump(cascade.hits()[0]), jumpShadowed = AscendantDamage.stormJump(cascade.shadowed()[0]);
        h.assertTrue(jump >= low && jump + cascade.hits()[0] <= r2, "the cascade's jump and a later circle: " + (jump + cascade.hits()[0]));
        float worstJump = jumpShadowed + cascade.shadowed()[0] + cascade.shadow();
        h.assertTrue(jumpShadowed >= low && worstJump <= r2, "the shadowed cascade's jump, a later circle and its shadow: " + worstJump);
        // The Last Ascension: each of its two waves the full wave x the seals intact / 4, rounded to a tenth (decision G);
        // the full wave half of an ultimate's R2 (3.5 m, spec §3.2), so both reach it, in R1 each; none with no seal left.
        CoreTests.eq(h, ultimate / 2, AscendantDamage.BLAST, "the full wave: half of an ultimate's R2 at his typical hit");
        CoreTests.eq(h, List.of(0f, 10.5f, 21f, 31.5f, 42f),
                List.of(AscendantDamage.blast(0), AscendantDamage.blast(1), AscendantDamage.blast(2), AscendantDamage.blast(3), AscendantDamage.blast(4)),
                "the waves by the seals left");
        h.assertTrue(AscendantDamage.blast(4) <= high && 2 * AscendantDamage.blast(4) <= ultimate, "the full blast: R1 a wave, R2 both");
        List<String> stage5 = new ArrayList<>();
        for (BossAttack a : k.moveset()) if (a.minPhase() == FirstAscendant.ASCENDED) stage5.add(a.id);
        CoreTests.eq(h, stage5.size(), AscendantDamage.FINALE.size(), "a row for each stage-5 attack: " + stage5);
        k.discard();
        h.succeed();
    }
}
