package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.BossAttack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Shadow Echo (spec §2.4; decision G): his next three attacks each leave a shadow, part of the attack (R2). Each test
 * flies the giant over its template with his AI on, so each opens the sky over it (skyAccess): the giant, 9 high, hovers
 * above the template's ceiling at 11.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ShadowEchoTests {
    static final String SHADOW = "b3b_shadow";
    static final int START = AscendantKitTests.START;

    /**
     * Shadow Echo charges three: the next gale strikes the target 24 and its shadow 24 more 40 ticks later; the next dive
     * 26 (its shadowed number) and its shadow 26; the third gale 24 + 24; the fourth gale, no charge left, 24 alone. Each
     * attack plus its shadow within R2. Each shadow strikes inside its dark warning, standing on its hit tick, and is a
     * blow as its attack is. Once a shadowed attack has ended, no charge is held for the next. He casts no Shadow Echo
     * while a charge is left. The sky open over the test (skyAccess): the giant hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHADOW, timeoutTicks = 420, skyAccess = true)
    public static void shadowEchoChargesHisNextThreeAttacks(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, target);
        int echo = START, gale = echo + 34, dive = gale + 60, gale2 = dive + 80, gale3 = gale2 + 60; // each after the last ends (the dive's recovery and his drift back up)
        // A shadow strikes 40 ticks after its hit, from the server tick's end (Scheduler): the tracker sees it a tick
        // later, so each shadow is read 5 ticks after (VoidRealmTests waits as long).
        int shadow = VoidRealm.SHADOW_DELAY;
        // Each forced move holds his own picks again first (AiRuleTests.idle): a forced move's cooldown starts at its end
        // (the gale's 100 would run out at gale + 137, before gale2), and his own gale would take a charge.
        h.runAfterDelay(echo, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("shadow_echo", target);
        });
        h.runAfterDelay(gale - 1, () -> {
            CoreTests.eq(h, AscendedMoves.ECHO_CHARGES, k.finale().shadowCharges(), "three charges");
            BossAttack echoAttack = k.attack("shadow_echo");
            k.setCooldown(echoAttack, 0);
            h.assertFalse(k.canStart(echoAttack, target), "no Shadow Echo while a charge is left");
            k.setCooldown(echoAttack, 100_000); // held again (AiRuleTests.idle): only what the test forces runs
        });
        h.runAfterDelay(gale, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("wing_gale", target);
        });
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + 2, () -> {
            CoreTests.eq(h, 2, k.finale().shadowCharges(), "the gale took one as it started");
            AscendantKitTests.near(h, AscendantDamage.GALE, dealt[0], "the gale");
        });
        // Forced at gale, his attack's tick 0 comes on gale + 1: the impact on gale + 1 + GALE_WINDUP, its shadow 40 later.
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + shadow,
                () -> AscendantKitTests.standsOnTheHit(h, target.position(), VoidRealm.SHADOW_COLOUR, "the gale's shadow over the target"));
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + shadow + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.GALE, dealt[0], "and its shadow");
            AscendedMoveTests.struckBy(h, target, false, "the gale's shadow");
        });
        h.runAfterDelay(dive - 1, () -> h.assertFalse(k.finale().shadowedRun(), "the gale ended: no charge held for what comes next"));
        h.runAfterDelay(dive, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("crown_dive", target);
        });
        h.runAfterDelay(dive + AscendedMoves.DIVE_WINDUP + shadow,
                () -> AscendantKitTests.standsOnTheHit(h, target.position(), VoidRealm.SHADOW_COLOUR, "the dive's shadow over the target"));
        h.runAfterDelay(dive + AscendedMoves.DIVE_WINDUP + shadow + 5, () -> {
            float sum = 2 * AscendantDamage.GALE + 2 * AscendantDamage.DIVE_SHADOWED;
            AscendantKitTests.near(h, sum, dealt[0], "the dive's shadowed 26 and its shadow 26");
            AscendedMoveTests.struckBy(h, target, false, "the dive's shadow");
            h.assertTrue(2 * AscendantDamage.DIVE_SHADOWED <= 2.5f * AscendantDamage.TYPICAL, "the dive and its shadow within R2");
        });
        h.runAfterDelay(gale2, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("wing_gale", target);
        });
        h.runAfterDelay(gale2 + AscendedMoves.GALE_WINDUP + shadow + 5, () -> {
            CoreTests.eq(h, 0, k.finale().shadowCharges(), "the three charges spent");
            AscendantKitTests.near(h, 4 * AscendantDamage.GALE + 2 * AscendantDamage.DIVE_SHADOWED, dealt[0], "the third attack's shadow too");
        });
        h.runAfterDelay(gale3, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("wing_gale", target);
        });
        h.runAfterDelay(gale3 + AscendedMoves.GALE_WINDUP + shadow + 5, () -> {
            AscendantKitTests.near(h, 5 * AscendantDamage.GALE + 2 * AscendantDamage.DIVE_SHADOWED, dealt[0], "the fourth: no shadow");
            h.succeed();
        });
    }

    /**
     * A shadowed dive's shadow strikes a flier 5 above its circle (by its column), as the dive did; then a shadowed gale's
     * shadow strikes it too, up its cone's column to his head as the gale did. Each shadow's dark warning stands under the
     * flier on its hit tick. The sky open over the test (skyAccess): the giant rises above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHADOW, timeoutTicks = 320, skyAccess = true)
    public static void aShadowReachesAFlierByItsColumn(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(9.5, 7, 13.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        h.runAfterDelay(START, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("shadow_echo", target);
        });
        h.runAfterDelay(START + 34, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("crown_dive", target);
        });
        h.runAfterDelay(START + 34 + AscendedMoves.DIVE_WINDUP + VoidRealm.SHADOW_DELAY,
                () -> AscendantKitTests.standsOnTheHit(h, under(flier, target), VoidRealm.SHADOW_COLOUR, "the dive's shadow under the flier"));
        h.runAfterDelay(START + 34 + AscendedMoves.DIVE_WINDUP + VoidRealm.SHADOW_DELAY + 5,
                () -> AscendantKitTests.near(h, 2 * AscendantDamage.DIVE_SHADOWED, onFlier[0], "the flier: the dive and its shadow"));
        int gale = START + 34 + 80; // after the dive's recovery and his drift back up
        h.runAfterDelay(gale, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("wing_gale", target);
        });
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + VoidRealm.SHADOW_DELAY,
                () -> AscendantKitTests.standsOnTheHit(h, under(flier, target), VoidRealm.SHADOW_COLOUR, "the gale's shadow under the flier"));
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + VoidRealm.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.DIVE_SHADOWED + 2 * AscendantDamage.GALE, onFlier[0], "the flier: the gale and its shadow, by its column");
            h.succeed();
        });
    }

    /** The floor under a flier, at the grounded target's height: where a stage-5 warning under it is drawn. */
    private static Vec3 under(ServerPlayer flier, ServerPlayer target) {
        return new Vec3(flier.getX(), target.getY(), flier.getZ());
    }

    /**
     * His charges are saved (ShadowCharges) and come back with a load. The sky open over the test (skyAccess): the giant
     * hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHADOW, timeoutTicks = 150, skyAccess = true)
    public static void theChargesAreSaved(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        h.runAfterDelay(START, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("shadow_echo", target);
        });
        h.runAfterDelay(START + 34, () -> {
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            CoreTests.eq(h, AscendedMoves.ECHO_CHARGES, tag.getInt("ShadowCharges"), "saved");
            FirstAscendant back = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
            TrialTestKit.afterTest(h, back::discard);
            back.load(tag);
            CoreTests.eq(h, AscendedMoves.ECHO_CHARGES, back.finale().shadowCharges(), "loaded back");
            h.succeed();
        });
    }
}
