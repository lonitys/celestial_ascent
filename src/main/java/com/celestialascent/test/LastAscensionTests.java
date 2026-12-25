package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.weapons.Consumables;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Last Ascension (spec §2.4; decisions G, B5): the rise, the charge, the seals, the blast, the stagger. Each test
 * stands on a throne of its own: its blast fills the arena's box, which would reach the players of the tests beside it
 * on the test floor. The giant flies over those thrones, at far origins, so the template keeps its ceiling.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LastAscensionTests {
    static final String ULTIMATE = "b3b_ultimate";
    static final int START = AscendantKitTests.START;
    /**
     * The tick before each wave: forced at START, his attack's tick 0 comes on START + 1, so the waves land on FIRST + 1
     * and SECOND + 1. A warning checked here stands as his next tick deals its wave (AscendantKitTests.standsOnTheHit).
     */
    static final int FIRST = START + LastAscension.WINDUP, SECOND = FIRST + LastAscension.WAVE_GAP;
    /** Its length: forced at START, it completes on START + DURATION (its last tick), where the framework staggers him. */
    static final int DURATION = LastAscension.WINDUP + LastAscension.ACTIVE + LastAscension.RECOVERY;

    /** The seals he keeps now, alive or not. */
    static List<RealmSeal> seals(GameTestHelper h, FirstAscendant k) {
        List<RealmSeal> out = new ArrayList<>();
        for (UUID id : k.finale().seals()) if (h.getLevel().getEntity(id) instanceof RealmSeal s) out.add(s);
        return out;
    }

    /** A sturdy survival player standing at C + (dx, dy, dz) of throne {@code c}, removed when the test ends. */
    static ServerPlayer at(GameTestHelper h, BlockPos c, double dx, double dy, double dz) {
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        p.teleportTo(h.getLevel(), c.getX() + 0.5 + dx, c.getY() + dy, c.getZ() + 0.5 + dz, 0, 0);
        return p;
    }

    /** The test ticks on which {@code boss} began to stagger, from now on (a stagger's first tick, each once). */
    static List<Long> staggerStarts(GameTestHelper h, CelestialBoss boss) {
        List<Long> starts = new ArrayList<>();
        boolean[] was = {boss.isStaggered()};
        h.onEachTick(() -> {
            boolean now = boss.isStaggered();
            if (now && !was[0]) starts.add(h.getTick());
            was[0] = now;
        });
        return starts;
    }

    /**
     * He rises to the zenith (C + 20) and raises four seals, each 6 out from him; two broken in the charge, each wave
     * strikes a player on an island and a flier 21 (42 x 2 / 4): 42 in all, a hazard (aimed at no one),
     * as his ultimate's damage (a player under Steadfast takes 40 % less); a player with a shield raised toward him, which
     * would block a blow of his, takes it all the same: the seals answer it, not a shield. A player beyond the box's 46
     * (in its square's corner, so only the round test leaves it out) takes nothing. Each wave stands under its warning,
     * the arena's circle. The player in the corner waits out its spawn immunity (60 ticks) on the test floor first: out
     * there, beyond the throne's forced chunks, it never ticks, and would stay immune.
     * <p>His poise is locked through the whole attack, its recovery too: what it takes in the strike (half his health,
     * put on the tick before the second wave) brings no stagger of its own; the one stagger comes as it completes (the
     * framework's, after an ultimate), so pressing him harder never shortens the opening it gives. None of its warnings is
     * drawn over the gaps (Telegraph.throughGaps: only his deep columns', the gale's and the slash's, are).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 400)
    public static void theBlastScalesWithTheSealsLeft(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_SEALS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer ground = at(h, c, 3, 0, 19);
        ServerPlayer steady = at(h, c, -3, 0, 19);
        ServerPlayer shielded = at(h, c, 0, 0, 23);
        ServerPlayer flier = at(h, c, -10, 12, 0);
        ServerPlayer outside = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5)); // to the box's corner at START
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        steady.addEffect(new MobEffectInstance(Consumables.STEADFAST, 1200));
        AscendantKitTests.target(h, k, ground);
        float[] onGround = TrialArenaMechanicsTests.tracker(h, k, ground);
        float[] onSteady = TrialArenaMechanicsTests.tracker(h, k, steady);
        float[] onShielded = TrialArenaMechanicsTests.tracker(h, k, shielded);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onOutside = TrialArenaMechanicsTests.tracker(h, k, outside);
        List<Long> staggers = staggerStarts(h, k);
        List<WarningZone> made = AscendantKitTests.zonesMadeIn(h, ZenithArena.box(c));
        long[] forced = {-1};
        h.runAfterDelay(START, () -> {
            // 56 flat from C: outside the round box, inside its square
            outside.teleportTo(h.getLevel(), c.getX() + 0.5 + 40, c.getY() + 10, c.getZ() + 0.5 + 40, 0, 0);
            forced[0] = h.getTick();
            k.forceAttack(LastAscension.ID, ground);
        });
        h.runAfterDelay(START + LastAscension.RISE + 2, () -> {
            Vec3 zenith = Vec3.atBottomCenterOf(c).add(0, FinaleMotion.ZENITH_HEIGHT, 0);
            h.assertTrue(k.position().distanceTo(zenith) < 0.2, "at the zenith: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            List<RealmSeal> seals = seals(h, k);
            CoreTests.eq(h, LastAscension.SEALS, seals.size(), "four seals");
            for (RealmSeal s : seals) DifficultyWiringTests.near(h, RealmSeal.ORBIT_RADIUS, Math.hypot(s.getX() - k.getX(), s.getZ() - k.getZ()), 0.1, "orbiting 6 out");
            for (int i = 0; i < 2; i++) {
                seals.get(i).invulnerableTime = 0;
                seals.get(i).hurt(ground.damageSources().playerAttack(ground), 1000f);
            }
            h.assertTrue(k.enemiesIn(ZenithArena.box(c)).contains(outside), "the player in the corner stands in the box's square, his enemy: "
                    + outside.position().subtract(Vec3.atLowerCornerOf(c)));
            h.assertFalse(ZenithArena.inside(c, outside.position()), "but outside its round reach");
            Bosses2Tests.raiseShield(h, shielded, k); // toward him at the zenith, where the waves come from
            h.assertTrue(shielded.isDamageSourceBlocked(k.damageSources().mobAttack(k)), "the shield faces him: it would block a blow of his");
        });
        h.runAfterDelay(FIRST, () -> AscendantKitTests.standsOnTheHit(h, ground.position(), FirstAscendant.GOLD, "the arena-wide warning, to the first wave"));
        h.runAfterDelay(FIRST + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.blast(2), onGround[0], "the first wave, two seals left");
            AscendantKitTests.near(h, AscendantDamage.blast(2), onFlier[0], "the flier too");
            AscendantKitTests.near(h, AscendantDamage.blast(2), onShielded[0], "a raised shield does not answer it");
        });
        h.runAfterDelay(SECOND, () -> {
            AscendantKitTests.standsOnTheHit(h, ground.position(), FirstAscendant.GOLD, "the warning, to the second wave");
            k.addPoise(0.5f); // locked: no stagger before the second wave
        });
        h.runAfterDelay(SECOND + 2, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onGround[0], "both waves");
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onFlier[0], "both on the flier");
            AscendantKitTests.near(h, 0, onOutside[0], "nothing beyond the box");
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2) * (1 - Consumables.STEADFAST_REDUCTION), onSteady[0], "his ultimate's damage: Steadfast takes 40 % off");
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onShielded[0], "both waves through the raised shield");
            h.assertTrue(shielded.isBlocking(), "the shield still raised");
            AscendedMoveTests.struckBy(h, ground, true, "the blast");
            AscendedMoveTests.struckBy(h, shielded, true, "the blast through the shield");
            CoreTests.eq(h, List.of(), staggers, "no stagger while the lock holds");
        });
        h.runAfterDelay(START + 1 + LastAscension.WINDUP + LastAscension.ACTIVE + 2, () -> {
            h.assertTrue(k.poiseLocked(), "locked in its recovery too");
            CoreTests.eq(h, List.of(), staggers, "the poise broken in the strike brings no stagger in the recovery");
        });
        h.runAfterDelay(START + DURATION + 2, () -> {
            CoreTests.eq(h, List.of(forced[0] + DURATION), staggers, "one stagger, as it completed, on its last tick");
            h.assertTrue(k.currentAttack() == null, "it completed");
            h.assertFalse(made.isEmpty(), "its warnings were made");
            CoreTests.eq(h, List.of(), EdgeTests.drawn(made, true), "none of its " + made.size() + " warnings drawn over the gaps");
            h.succeed();
        });
    }

    /**
     * His poise cannot stagger the charge away (it stays locked through the whole attack); once it completes the framework
     * staggers him (an ultimate's rule), the lock is off, and its four seals are gone with him alive (its end lets them go).
     * That stagger starts the lockout afresh (CelestialBoss.STAGGER_LOCKOUT): the poise the charge took (half his health,
     * long out of the poise's window of 60 ticks by then) and half his health again every 50 ticks after the stagger bring
     * no second stagger within it; once it has run, the same poise staggers him at once, so it was the lockout that held.
     * His moves are cooled (the test kit idles him), so nothing else of his runs meanwhile.
     * <p>Its pace: it may not start in his ascended form's first 400 ticks (his form here is set up on his first tick), may
     * from then on, and its cooldown is 900.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 760)
    public static void theChargeIsNotStaggeredAndHeIsAfter(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_STAGGER);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer p = at(h, c, 3, 0, 6);
        AscendantKitTests.target(h, k, p);
        List<RealmSeal> raised = new ArrayList<>();
        List<Long> staggers = staggerStarts(h, k);
        BossAttack ultimate = k.attack(LastAscension.ID);
        long[] forced = {-1};
        h.runAfterDelay(START - 1, () -> {
            long age = k.finale().ascendedTicks();
            h.assertTrue(age > 0 && age < LastAscension.NOT_BEFORE, "his ascended form " + age + " ticks old");
            k.setCooldown(ultimate, 0);
            h.assertFalse(k.canStart(ultimate, p), "not before 400 ticks of his ascended form");
            k.setCooldown(ultimate, 100_000);
        });
        h.runAfterDelay(START, () -> {
            forced[0] = h.getTick();
            k.forceAttack(LastAscension.ID, p);
        });
        h.runAfterDelay(START + 60, () -> {
            h.assertTrue(k.poiseLocked(), "locked while it charges");
            raised.addAll(seals(h, k));
            CoreTests.eq(h, LastAscension.SEALS, raised.size(), "four seals in the charge");
            k.addPoise(0.5f);
        });
        h.runAfterDelay(START + 63, () -> {
            h.assertFalse(k.isStaggered(), "no stagger in the charge");
            CoreTests.eq(h, LastAscension.ID, k.currentAttack() == null ? null : k.currentAttack().id, "the charge goes on");
        });
        h.runAfterDelay(START + 1 + LastAscension.WINDUP + LastAscension.ACTIVE + 2, () -> h.assertTrue(k.poiseLocked(), "locked in its recovery too"));
        int end = START + DURATION, lockout = CelestialBoss.STAGGER_LOCKOUT;
        h.runAfterDelay(end + 2, () -> {
            h.assertTrue(k.isStaggered(), "staggered once it completed");
            CoreTests.eq(h, List.of(forced[0] + DURATION), staggers, "one stagger, on its last tick, as it completed");
            h.assertFalse(k.poiseLocked(), "the lock is off");
            for (RealmSeal s : raised) h.assertTrue(s.isRemoved(), "its seals went at its end (he lives)");
            int cooldown = k.cooldownLeft(ultimate);
            h.assertTrue(cooldown > LastAscension.COOLDOWN - 5 && cooldown <= LastAscension.COOLDOWN, "its cooldown, 900: " + cooldown + " left");
        });
        for (int t = CelestialBoss.STAGGER_TICKS + 1; t < lockout; t += 50) h.runAfterDelay(end + t, () -> k.addPoise(0.5f));
        h.runAfterDelay(end + lockout - 2, () -> {
            CoreTests.eq(h, 1, staggers.size(), "no second stagger within the lockout after it: " + staggers);
            k.addPoise(0.5f);
        });
        h.runAfterDelay(end + lockout + 3, () -> {
            CoreTests.eq(h, 2, staggers.size(), "the lockout run, his poise staggers him again: it was the lockout that held: " + staggers);
            h.assertTrue(k.finale().ascendedTicks() >= LastAscension.NOT_BEFORE, "his ascended form past 400 ticks");
            k.setCooldown(ultimate, 0);
            h.assertTrue(k.canStart(ultimate, p), "from 400 ticks of his ascended form on, off cooldown, it may start");
            k.setCooldown(ultimate, 100_000);
            h.succeed();
        });
    }

    /** Its seals go when it ends, and with him: killed in the charge, every seal is discarded at once, with no death of its own. */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 300)
    public static void theSealsGoWithHim(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_CLEANUP);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer p = at(h, c, 3, 0, 6);
        AscendantKitTests.target(h, k, p);
        List<RealmSeal> raised = new ArrayList<>();
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, p));
        h.runAfterDelay(START + 40, () -> {
            raised.addAll(seals(h, k));
            CoreTests.eq(h, LastAscension.SEALS, raised.size(), "four seals in the charge");
            k.setHealth(1f);
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f);
            h.assertTrue(k.isDeadOrDying(), "he fell in the charge");
        });
        h.runAfterDelay(START + 42, () -> {
            for (RealmSeal s : raised) {
                h.assertTrue(s.isRemoved(), "a seal went with him");
                CoreTests.eq(h, Entity.RemovalReason.DISCARDED, s.getRemovalReason(), "discarded, not killed");
            }
            h.succeed();
        });
    }

    /**
     * With every seal broken, each wave deals nothing: it only pushes away from him, a flier in full, a grounded player
     * made safe. The flier is 8 from C, inside the soft edge's 40, so the push read is the wave's alone. The grounded
     * player stands on island 1's outer edge (26.5 south of C, the void 1.5 beyond), with him over C: the wave's whole
     * push would throw them off into the void, so it is shortened until it lands on the island, its lift kept. Both are
     * still before the second wave (test players do not move by themselves), and it pushes them again the same way. Before
     * the second wave the flier puts on Firm Stance leggings: a flier's push is set without a safety check, but a build's
     * cut still holds there (SafePush.factored, ruling B.17), so it is pushed 0.9 of the way.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 400)
    public static void noSealLeftOnlyPushes(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_PUSH);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer flier = at(h, c, 0, 14, 8);
        ServerPlayer edge = at(h, c, 0, 0, 26);
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, flier);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onEdge = TrialArenaMechanicsTests.tracker(h, k, edge);
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, flier));
        h.runAfterDelay(START + LastAscension.RISE + 2, () -> {
            List<RealmSeal> seals = seals(h, k);
            CoreTests.eq(h, LastAscension.SEALS, seals.size(), "four seals to break");
            for (RealmSeal s : seals) {
                s.invulnerableTime = 0;
                s.hurt(flier.damageSources().playerAttack(flier), 1000f);
            }
            Vec3 whole = new Vec3(0, LastAscension.LIFT, LastAscension.PUSH_GROUND);
            h.assertFalse(SafePush.landsOnGround(edge, whole), "the wave's whole push would throw the player at the edge off island 1");
        });
        for (int wave = 0; wave < 2; wave++) {
            String which = wave == 0 ? "the first wave" : "the second wave";
            int before = wave == 0 ? FIRST : SECOND;
            boolean braced = wave == 1;
            h.runAfterDelay(before, () -> {
                flier.setDeltaMovement(Vec3.ZERO);
                edge.setDeltaMovement(Vec3.ZERO);
                if (braced) BuildTestKit.wear(flier, BuildTestKit.piece(com.celestialascent.empire.Empire.LEGGINGS.get(), 2,
                        com.celestialascent.evolution.perk.PerkId.FIRM_STANCE));
            });
            h.runAfterDelay(before + 1, () -> {
                AscendantKitTests.near(h, 0, onFlier[0], which + ", no seal left: no damage");
                AscendantKitTests.near(h, 0, onEdge[0], which + ", no damage on the ground either");
                double share = braced ? 1 - com.celestialascent.evolution.perk.PerkValues.FIRM_STANCE : 1;
                h.assertTrue(flier.getDeltaMovement().z > share * LastAscension.PUSH_AIR - 0.05, which + ": the flier pushed away from him (south): " + flier.getDeltaMovement());
                DifficultyWiringTests.near(h, share * LastAscension.PUSH_AIR, flier.getDeltaMovement().horizontalDistance(), 1e-6,
                        which + (braced ? ": in Firm Stance leggings the flier's push is cut to 0.9" : ": the flier's push in full"));
                Vec3 v = edge.getDeltaMovement(), away = edge.position().subtract(k.position());
                double across = Math.hypot(v.x, v.z);
                h.assertTrue(across > 0 && v.x * away.x + v.z * away.z > 0.99 * across * Math.hypot(away.x, away.z),
                        which + ": the grounded player pushed away from him: " + v);
                h.assertTrue(across < LastAscension.PUSH_GROUND - 1e-6, which + ": shortened, not the whole push: " + v);
                DifficultyWiringTests.near(h, LastAscension.LIFT, v.y, 1e-6, which + ": its lift kept");
                h.assertTrue(SafePush.landsOnGround(edge, v), which + ": the push lands on the island: " + v);
            });
        }
        h.runAfterDelay(SECOND + 2, h::succeed);
    }
}
