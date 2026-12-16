package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.google.gson.JsonObject;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** His ascended look (spec §2.3, §4.3; decisions H, I): the plates go, the wings and the halo grow, the riposte's glow. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedLookTests {
    static final String ART = "b3b_art";

    /**
     * The look by the break's progress (cinematic ticks; -1 before it, 140 after): the plates whole to 10, half gone at 25,
     * gone at 40; the wings and the halo nothing to 40, half grown at 70 (as his scale), whole at 100. The halo spins about
     * its own z (its plane faces front), slowly; nothing else of his spins.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void formShownFollowsTheBreak(GameTestHelper h) {
        String plate = FirstAscendant.PLATES.get(0), wing = FirstAscendant.B3B_BONES.get(0);
        double[] at = {-1, 0, Finale.PLATES_FROM, 25, Finale.PLATES_TO, 70, Finale.GROW_TO, FirstAscendant.BREAK_TICKS};
        float[] plates = {1, 1, 1, 0.5f, 0, 0, 0, 0};
        float[] wings = {0, 0, 0, 0, 0, 0.5f, 1, 1};
        for (int i = 0; i < at.length; i++) {
            DifficultyWiringTests.near(h, plates[i], FirstAscendant.formShown(plate, at[i]), 1e-6, "the plates at " + at[i]);
            DifficultyWiringTests.near(h, wings[i], FirstAscendant.formShown(wing, at[i]), 1e-6, "the wings at " + at[i]);
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, FirstAscendant.formShown(plate, at[i]), FirstAscendant.formShown(b, at[i]), b);
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, FirstAscendant.formShown(wing, at[i]), FirstAscendant.formShown(b, at[i]), b);
        }
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 0, AscensionTier.I);
        List<CelestialBoss.SpinningBone> spins = k.spinningBones();
        k.discard();
        CoreTests.eq(h, 1, spins.size(), "one spinning bone");
        CoreTests.eq(h, "b3b_halo", spins.get(0).bone(), "the halo");
        CoreTests.eq(h, Direction.Axis.Z, spins.get(0).axis(), "about its own z: it turns in its plane");
        h.assertTrue(spins.get(0).degreesPerTick() > 0 && spins.get(0).degreesPerTick() <= 2, "slowly: " + spins.get(0).degreesPerTick());
        h.succeed();
    }

    /**
     * His real break off a throne: on every tick of its scene the look follows its progress (the scene's own tick at the
     * cinematic 140), the wings as far grown as he is halfway through his growth; after it his plates are gone, the wings
     * and the halo whole, no gem lit. The riposte's glow stays hidden throughout: it shows only in the riposte's window.
     * With sky access: he grows to the giant (9 blocks) and lifts, which the template's barrier ceiling (11 up) would not
     * leave room for.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART, timeoutTicks = 260, skyAccess = true)
    public static void hisLookFollowsHisBreak(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        boolean[] seen = new boolean[3];
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            long t = BreakTests.breakTick(k);
            if (t < 0) return;
            double p = k.breakProgress(0f);
            DifficultyWiringTests.near(h, t, p, 1e-6, "cinematic: the progress is the scene's tick");
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, FirstAscendant.formShown(b, p), k.boneShown(b, 0f), b + " at " + t);
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, FirstAscendant.formShown(b, p), k.boneShown(b, 0f), b + " at " + t);
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "no riposte glow in the break, at " + t);
            if (t == 0) {
                seen[0] = true;
                CoreTests.eq(h, 1f, k.boneShown("plate_chest", 0f), "his plates whole as it begins");
            } else if (t == (Finale.GROW_FROM + Finale.GROW_TO) / 2) {
                seen[1] = true;
                DifficultyWiringTests.near(h, 1 + (FirstAscendant.GIANT_SCALE - 1) * k.boneShown("b3b_halo", 0f), k.formScale(), 1e-3,
                        "the wings and the halo grow with him");
            } else if (t == Finale.GROW_TO) {
                seen[2] = true;
                CoreTests.eq(h, 1f, k.boneShown("b3b_wing_left", 0f), "whole at 100");
            }
        });
        h.runAfterDelay(3 + 2 + 140 + 10, () -> {
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertFalse(k.inScene(), "the break over");
            CoreTests.eq(h, (double) FirstAscendant.BREAK_TICKS, k.breakProgress(0f), "after it: the whole break");
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, 0f, k.boneShown(b, 0f), b + " gone in stage 5");
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, 1f, k.boneShown(b, 0f), b + " whole in stage 5");
            for (String g : FirstAscendant.GEMS) CoreTests.eq(h, 0f, k.boneShown(g, 0f), g + " dark in stage 5");
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "no riposte glow in stage 5");
            h.succeed();
        });
    }

    /**
     * The riposte's tell (final review M2): from its window's first tick to its close his blade glows white (the glow
     * bone shown, the synced blade reading no element, so no colour over it), never in the windup, gone after; in the
     * Elements realm the element's colour comes back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART, timeoutTicks = 200)
    public static void theRiposteLightsHisBlade(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer a = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, a);
        int start = AscendantKitTests.START;
        h.runAfterDelay(start, () -> {
            h.assertFalse(k.riposteGlows(), "no glow before the stance");
            h.assertTrue(k.bladeElement() != null, "the Elements realm colours his blade");
            k.forceAttack("riposte_stance", a);
        });
        h.runAfterDelay(start + FirstAscendant.RIPOSTE_WINDUP - 2, () -> {
            h.assertFalse(k.riposteGlows(), "not in the windup");
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "the glow hidden in the windup");
        });
        h.runAfterDelay(start + FirstAscendant.RIPOSTE_WINDUP + 2, () -> {
            h.assertTrue(k.riposteOpen() && k.riposteGlows(), "the window open: his blade glows");
            CoreTests.eq(h, 1f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "the glow shown");
            h.assertTrue(k.bladeElement() == null, "no element while it glows");
            CoreTests.eq(h, -1, k.boneTint(FirstAscendant.BLADE), "no colour over the glow");
            CoreTests.eq(h, -1, k.boneTint(FirstAscendant.BLADE_GLOW), "none on the glow itself");
        });
        h.runAfterDelay(start + FirstAscendant.RIPOSTE_WINDUP + FirstAscendant.RIPOSTE_WINDOW + 3, () -> {
            h.assertFalse(k.riposteOpen() || k.riposteGlows(), "the window closed: the glow gone");
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "the glow hidden");
            h.assertTrue(k.bladeElement() != null, "the element's colour back");
            h.succeed();
        });
    }

    /** His timings say how many looks he has (lookStages); the ten have three and write nothing, so their files stay. */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void onlyHisTimingsCarryLookStages(GameTestHelper h) {
        int ten = 0;
        for (String id : BossReference.BOSSES) {
            CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
            JsonObject t = BossTimings.of(b);
            int looks = b.lookStages();
            b.discard();
            if (id.equals("first_ascendant")) {
                h.assertTrue(t.has("lookStages") && t.get("lookStages").getAsInt() == looks, "his timings: his " + looks + " looks, " + t.get("lookStages"));
            } else {
                h.assertFalse(t.has("lookStages"), id + ": three looks, nothing written");
                CoreTests.eq(h, 3, looks, id + ": three looks");
                ten++;
            }
        }
        CoreTests.eq(h, 10, ten, "the ten");
        h.succeed();
    }
}
