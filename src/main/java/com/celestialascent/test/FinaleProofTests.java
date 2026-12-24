package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.FinaleEdge;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** His finale's arena proofs in the placed Zenith, each with a player answering its mechanic (spec §4.4; decision N). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleProofTests {
    static final String PROOFS = "b3b_proofs";
    static final int START = AscendantKitTests.START;
    /**
     * The round trip of the client the edge proof plays (ticks: 800 ms): the edge's push reaches it this long after the
     * gale's, so the gale carries it on unopposed, past the hold and, but for the hold, out of the box's 46.
     */
    static final int EDGE_LAG = 16;
    /** The round trip of the client the grasp proof plays (ticks: 150 ms), as the grasp's whole-velocity check is made for. */
    static final int GRASP_LAG = 3;
    /** The seals proof's sword blows: one each 13 ticks, past the 12.5 a diamond sword takes to its full attack strength. */
    static final int SWING = 13;

    /** A point {@code (dx, dy, dz)} from the throne's C, its floor at dy 0. */
    private static Vec3 at(BlockPos c, double dx, double dy, double dz) {
        return Vec3.atBottomCenterOf(c).add(dx, dy, dz);
    }

    /** A sturdy player standing at an absolute point (AscendantKitTests.victim takes the test's coordinates). */
    private static ServerPlayer player(GameTestHelper h, Vec3 abs) {
        return AscendantKitTests.victim(h, h.relativeVec(abs));
    }

    /**
     * The player flying (survival, its abilities' flight on), off the ground: a test player never works out for itself
     * that it left the ground, and vanilla's first tick of a push would take a grounded player's friction.
     */
    private static void fly(ServerPlayer p) {
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.setOnGround(false);
    }

    /** {@link #player}, flying ({@link #fly}). */
    private static ServerPlayer flier(GameTestHelper h, Vec3 abs) {
        ServerPlayer p = player(h, abs);
        fly(p);
        return p;
    }

    /**
     * Holds him at {@code at}, still, from test tick {@code from} through {@code until} (his flight would take him to his
     * hover spot). A tick's callbacks run in no fixed order, and an attack's onStart runs as it is forced: a test holds
     * him there in the forcing callback too ({@link #hold}), or the attack may start where his drift took him that tick.
     */
    private static void holdAt(GameTestHelper h, FirstAscendant k, Vec3 at, int from, int until) {
        h.onEachTick(() -> {
            if (h.getTick() < from || h.getTick() > until) return;
            hold(k, at);
        });
    }

    private static void hold(FirstAscendant k, Vec3 at) {
        k.teleportTo(at.x, at.y, at.z);
        k.setDeltaMovement(Vec3.ZERO);
    }

    /** His seals alive now, in their realms' order. */
    private static List<RealmSeal> seals(GameTestHelper h, FirstAscendant k) {
        List<RealmSeal> out = new ArrayList<>();
        for (UUID id : k.finale().seals()) if (h.getLevel().getEntity(id) instanceof RealmSeal s && s.isAlive()) out.add(s);
        out.sort(Comparator.comparing(RealmSeal::realm)); // Realm's order: Elements, Ender, Stars, Void
        return out;
    }

    /** Flat distance from C's column centre. */
    private static double fromC(BlockPos c, Vec3 p) {
        return Math.hypot(p.x - (c.getX() + 0.5), p.z - (c.getZ() + 0.5));
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** Whether a player's box at {@code at} (its feet, 0.6 wide) stands over the throne's floor: a floor block under one of its corners. */
    private static boolean onTheFloor(ServerLevel level, BlockPos c, Vec3 at) {
        for (double dx : new double[]{-0.3, 0.3}) {
            for (double dz : new double[]{-0.3, 0.3}) {
                if (FirstAscendant.zenithFloor(level.getBlockState(BlockPos.containing(at.x + dx, c.getY() - 1, at.z + dz)))) return true;
            }
        }
        return false;
    }

    /**
     * The seals answered (decision N): through the Last Ascension's charge a flier flies up to the first seal and strikes
     * it to pieces with a diamond sword's blows (Player.attack, at full strength, each landing in full through the seal's
     * hurt immunity); an archer on the central island shoots the second
     * down (arrows loosed from 2.5 blocks off, each its owner's). Both die, each to its player. The two waves then strike
     * every player in the arena at the share of the two seals left (AscendantDamage.blast(2) each), a hazard: the archer
     * on the floor and the flier up at the seals alike.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 320)
    public static void theSealsBreakToBlowsAndArrows(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_SEALS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer archer = player(h, at(c, 3, 0, 3));
        ServerPlayer flier = flier(h, at(c, -3, 6, -3));
        flier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
        AscendantKitTests.target(h, k, archer);
        float[] onArcher = TrialArenaMechanicsTests.tracker(h, k, archer);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        RealmSeal[] pair = new RealmSeal[2];
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, archer));
        h.runAfterDelay(START + LastAscension.RISE + 5, () -> {
            List<RealmSeal> up = seals(h, k);
            CoreTests.eq(h, LastAscension.SEALS, up.size(), "four seals circle him");
            pair[0] = up.get(0);
            pair[1] = up.get(1);
        });
        // The flier: up beside the first seal, a sword blow every SWING ticks until it breaks, through Player.attack (the
        // melee path the server runs for a client's attack), its seal's hurt immunity left alone. The server ticks a real
        // player every tick (doTick), a test player never: the sword's attack damage comes with its first tick (an item
        // newly in hand also starts its attack strength over), and its strength builds over the SWING ticks to each blow.
        // Each blow takes the sword's full damage off the seal (the last what was left).
        int firstSwing = START + LastAscension.RISE + 10;
        List<Float> blows = new ArrayList<>();
        h.onEachTick(() -> {
            long t = h.getTick();
            RealmSeal s = pair[0];
            if (t < firstSwing - SWING || (t > firstSwing && (s == null || !s.isAlive()))) return;
            flier.doTick();
            if (t < firstSwing || (t - firstSwing) % SWING != 0 || s == null || !s.isAlive()) return;
            Vec3 next = s.position().add(1.5, 0, 0);
            flier.teleportTo(level, next.x, next.y, next.z, 90f, 0f); // east of it, facing west
            h.assertTrue(flier.canInteractWithEntity(s, 0), "the seal within the flier's reach");
            h.assertTrue(flier.getAttackStrengthScale(0.5f) >= 1f, "a full-strength blow: " + flier.getAttackStrengthScale(0.5f));
            float damage = (float) flier.getAttributeValue(Attributes.ATTACK_DAMAGE), before = s.getHealth();
            h.assertTrue(damage > 1, "the sword in hand: " + damage);
            flier.attack(s);
            AscendantKitTests.near(h, Math.min(damage, before), before - s.getHealth(), "blow " + (blows.size() + 1) + " landed in full");
            blows.add(before - s.getHealth());
        });
        // The archer: an arrow at the second seal every 11 ticks (past a hit's 10 ticks of immunity: each lands) until it breaks.
        for (int t = START + LastAscension.RISE + 10; t < START + LastAscension.RISE + 90; t += 11) {
            h.runAfterDelay(t, () -> {
                RealmSeal s = pair[1];
                if (s == null || !s.isAlive()) return;
                Vec3 aim = s.position().add(0, s.getBbHeight() / 2, 0);
                Arrow a = new Arrow(level, archer, new ItemStack(Items.ARROW), null);
                a.setPos(aim.add(-2.5, 0, 0));
                a.shoot(1, 0, 0, 3.0f, 0);
                a.setBaseDamage(4.0);
                level.addFreshEntity(a);
                TrialTestKit.afterTest(h, a::discard);
            });
        }
        DamageSource[] killedBy = new DamageSource[2];
        h.onEachTick(() -> {
            for (int i = 0; i < 2; i++) {
                if (pair[i] != null && killedBy[i] == null && pair[i].isDeadOrDying()) killedBy[i] = pair[i].getLastDamageSource();
            }
        });
        h.runAfterDelay(START + LastAscension.WINDUP - 2, () -> {
            h.assertTrue(killedBy[0] != null && killedBy[0].getEntity() == flier && killedBy[0].getDirectEntity() == flier
                    && killedBy[0].is(DamageTypes.PLAYER_ATTACK), "the first seal broken by the flier's blows: " + killedBy[0] + " after " + blows);
            h.assertTrue(killedBy[1] != null && killedBy[1].getEntity() == archer && killedBy[1].getDirectEntity() instanceof Arrow,
                    "the second shot down by the archer's arrows: " + killedBy[1]);
            CoreTests.eq(h, 2, seals(h, k).size(), "two seals left");
            AscendantKitTests.near(h, 0, onArcher[0], "nothing before the waves");
            AscendantKitTests.near(h, 0, onFlier[0], "nothing on the flier before the waves");
        });
        h.runAfterDelay(START + LastAscension.WINDUP + LastAscension.WAVE_GAP + 4, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onArcher[0], "two waves at the share of two seals left");
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onFlier[0], "on the flier up at the seals too");
            AscendedMoveTests.struckBy(h, archer, true, "the waves: no shield answers them, the seals do");
            h.assertTrue(flier.isAlive() && archer.isAlive(), "both standing");
            h.succeed();
        });
    }

    /**
     * Wing Gale on a flier (decision N), in a Zenith run on its throne. First he is held west of C, a flier east of him in
     * the cone's column 4 above the floor, inside the soft edge's 40 all along (so the edge adds nothing to the push
     * measured): struck once (24), thrown at least 6 blocks farther from him (a flier's push, in full), still flying,
     * alive and over the arena (inside its box, above the rescue line).
     * <p>Then he is held 27.5 west of C, near his flight's rim, and the gale throws a flier 39.5 out (flat) straight
     * outward. That flier plays a client a round trip of {@link #EDGE_LAG} ticks behind (test players never move by
     * themselves): the gale's push it takes, but the edge's pushes reach it only after that round trip, so the gale carries
     * it on unopposed past the edge's 40 and its 42 (a lagging flier's overshoot). The server holds
     * it on the 42 circle (FinaleEdge's hold) after each of his ticks and takes no move of its client until the teleport is
     * taken; then it flies by vanilla's own physics with what the server sent. Struck once, it was held, never past 42
     * after his tick, and it stays in the run: never told it left the arena, nor sent to the altar, still out at the edge,
     * alive, flying. But for the hold it would come to some 47 out, past the box, and the run would drop it.
     * <p>His intro skipped, every move cooled, raw damage (no per-player scaling): only the forced gales strike. The two
     * fliers wait out their spawn immunity on the central island, in the throne's ticking chunks, before they are moved.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void theGaleThrowsAFlierBackAlive(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer flier = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer rim = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_GALE_AIR);
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_PROOF_GALE_AIR, altar, AscensionTier.I, TrialTimings.ZENITH_FAST, List.of(), flier, rim);
        double[] spotX = {3, -3};
        ServerPlayer[] both = {flier, rim};
        for (int i = 0; i < 2; i++) {
            TrialArenaMechanicsTests.sturdy(both[i]);
            both[i].teleportTo(level, c.getX() + 0.5 + spotX[i], c.getY(), c.getZ() + 6.5, 180f, 0f); // the central island
            TrialArenaMechanicsTests.stand(both[i]);
        }
        Vec3 hisFirst = at(c, -4, 5, 0.5), flown = at(c, 2, 4, 0.5);
        Vec3 hisSecond = at(c, -27.5, 5, 0.5), outward = at(c, -39.5, 4, 0.5);
        // Forced at START, his attack's tick 0 comes on START + 1: the gale's hit on START + 1 + GALE_WINDUP.
        int hit = START + 1 + AscendedMoves.GALE_WINDUP, check = hit + 20; // its 20 ticks of flight, then the check
        int second = START + 50, secondHit = second + 1 + AscendedMoves.GALE_WINDUP, taken = secondHit + EDGE_LAG, end = taken + 10;
        boolean[] seen = {false}, held = {false};
        float[] onFlier = {0}, onRim = {0};
        double[] before = {0}, widest = {0};
        Vec3[] left = {null}, sent = {null};
        h.onEachTick(() -> {
            long t = h.getTick();
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) {
                if (t >= START) h.fail("no knight in the arena at test tick " + t);
                return;
            }
            if (!seen[0]) {
                seen[0] = true;
                k.skipIntro();
                k.retune(BossTuning.legacy().withPerPlayer(0));
                ZenithTestKit.ascended(k); // his form complete: the giant, the sky free, the seams broken on his next step
            }
            AiRuleTests.idle(k);
            // What he dealt each, the players healed after it (here alone: no other heal can come first and erase a hit).
            float[][] dealt = {onFlier, onRim};
            for (int i = 0; i < 2; i++) {
                ServerPlayer q = both[i];
                float lost = q.getMaxHealth() - q.getHealth();
                if (lost > 0 && q.getLastDamageSource() != null && q.getLastDamageSource().getEntity() == k) dealt[i][0] += lost;
                if (q.isAlive()) q.setHealth(q.getMaxHealth());
            }
            k.setTarget(t < second ? flier : rim);
            if (t >= START - 2 && t <= check) hold(k, hisFirst);
            else if (t > check) hold(k, hisSecond);
            if (t == START - 2) {
                fly(flier);
                flier.teleportTo(level, flown.x, flown.y, flown.z, 90f, 0f);
                flier.setDeltaMovement(Vec3.ZERO);
            } else if (t == START) {
                before[0] = horizontal(flier.position(), hisFirst);
                k.forceAttack("wing_gale", flier);
            } else if (t >= hit && t < hit + 20) {
                flier.doTick(); // its client's tick: vanilla's own flight, with the speed the server set
                widest[0] = Math.max(widest[0], fromC(c, flier.position()));
            } else if (t == check) {
                AscendantKitTests.near(h, AscendantDamage.GALE, onFlier[0], "struck once");
                double after = horizontal(flier.position(), hisFirst);
                h.assertTrue(after >= before[0] + 6, "thrown back: " + before[0] + " to " + after);
                h.assertTrue(widest[0] < ZenithArena.SOFT_EDGE, "inside the soft edge all along, so the push measured is the gale's alone: " + widest[0]);
                h.assertTrue(flier.isAlive() && flier.getAbilities().flying, "alive and still flying");
                h.assertTrue(ZenithArena.box(c).contains(flier.position()) && flier.getY() > c.getY() - ZenithArena.RESCUE_BELOW, "over the arena: " + flier.position());
            } else if (t == second - 2) {
                fly(rim);
                rim.teleportTo(level, outward.x, outward.y, outward.z, 90f, 0f);
                rim.setDeltaMovement(Vec3.ZERO);
                left[0] = rim.position();
            } else if (t == second) {
                k.forceAttack("wing_gale", rim);
            }
            if (t >= secondHit && t < end) {
                double d = fromC(c, rim.position());
                h.assertTrue(d <= FinaleEdge.EDGE_HOLD + 1e-6, "held within 42 after his tick " + (t - secondHit) + " of the throw: " + d);
                h.assertTrue(run.isActive(rim.getUUID()), "still in the run at tick " + (t - secondHit) + " of the throw");
                if (t == secondHit) {
                    sent[0] = rim.getDeltaMovement(); // the gale's push, which its client takes at once
                    h.assertTrue(-sent[0].x > AscendedMoves.GALE_PUSH_AIR - 0.05, "thrown straight outward in full: " + sent[0]);
                }
                if (t < taken) {
                    // The server moved it (the hold) where its client did not: from then on it takes no move of the
                    // client's until the teleport is taken.
                    if (!held[0] && rim.position().distanceTo(left[0]) > 1e-6) held[0] = true;
                    if (!held[0]) {
                        Vec3 next = rim.position().add(sent[0].x, 0, sent[0].z);
                        rim.setPos(next.x, next.y, next.z); // its client flies on, the edge's push not with it yet
                        sent[0] = new Vec3(sent[0].x * SafePush.AIR_DRAG, 0, sent[0].z * SafePush.AIR_DRAG);
                    }
                    left[0] = rim.position();
                } else {
                    rim.doTick(); // the round trip over: its client flies by what the server sent
                }
            }
            if (t == end) {
                AscendantKitTests.near(h, AscendantDamage.GALE, onRim[0], "the flier at the edge struck once");
                h.assertTrue(held[0], "the gale carried it past 42 before its client heard of the edge, and the hold took it");
                double d = fromC(c, rim.position());
                h.assertTrue(d <= FinaleEdge.EDGE_HOLD + 1e-6 && d > ZenithArena.FLOOR_RADIUS, "within 42, still out past the floor's rim: " + d);
                for (ServerPlayer q : both) {
                    h.assertTrue(run.isActive(q.getUUID()), q.getGameProfile().getName() + " in the run");
                    h.assertFalse(Bosses2Tests.received(q, "zenith.celestialascent.left_arena"), "not told it left the arena");
                    h.assertTrue(ZenithArena.inside(c, q.position()), "not sent to the altar: " + q.position());
                }
                h.assertTrue(rim.isAlive() && rim.getAbilities().flying, "alive and still flying at the edge");
                h.succeed();
            }
        });
    }

    /**
     * A grounded player kept on the central island (decision N), first by Wing Gale toward a broken seam, then by the
     * giant Void Grasp pulling toward one.
     * <p>The gale: the player stands on the island's row 3 (its edge at column 8, the seam beyond it gone), 2.5 east of
     * C's column, he 8.5 west of them; the gale's whole throw (1.35 a tick: some 7 blocks from the ground) would bring
     * them down over the gap, so SafePush keeps the first share that lands on ground (half of it). Struck once (24), the
     * player is thrown by that share itself, the gale's own push (not the blow's knockback, some 2 blocks), at least 0.75
     * of the way SafePush plans it from the ground, and stands on the central island's floor afterwards, short of the gap.
     * One doTick a tick moves them by vanilla's own physics, as their client would.
     * <p>The grasp: he hovers over the seam between islands 2 and 3; its centre is island 2's floor nearest that point
     * (never the seam), so its pull runs from the player across the gap beside the island's straight edge (column 8, rows
     * 1 to 4). The test plays their client through the whole pull as LANE-GUIDE trap 10 models it (test players never
     * move): each tick the speed the server set keeps 0.546 of itself and moves them, and the server judges where they
     * stood {@link #GRASP_LAG} ticks before (a round trip of 150 ms). The pull draws them toward the gap, up to the
     * island's edge, and they stay on it: the floor under their box all along.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 260)
    public static void theGaleAndTheGraspKeepAGroundedPlayerOnTheIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_GALE_GROUND);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        Vec3 him = at(c, -6, 5, 3), from = at(c, 2.5, 0, 3);
        ServerPlayer p = player(h, from);
        AscendantKitTests.target(h, k, p);
        float[] on = TrialArenaMechanicsTests.tracker(h, k, p);
        int hit = START + 1 + AscendedMoves.GALE_WINDUP, check = hit + 20; // its 20 ticks of flight, then the check
        holdAt(h, k, him, 0, check);
        Vec3 throw_ = new Vec3(AscendedMoves.GALE_PUSH_GROUND, AscendedMoves.GALE_LIFT, 0); // straight east, away from him
        Vec3[] kept = {null}, struck = {null};
        double[] planned = {0};
        h.runAfterDelay(START, () -> {
            h.assertTrue(level.getBlockState(BlockPos.containing(at(c, 8.5, -0.5, 3))).isAir(), "the seam east of the island's row 3 is gone");
            Vec3 near = SafePush.nearLanding(p, throw_); // where a throw from the ground comes down
            h.assertTrue(level.getBlockState(BlockPos.containing(near.x, c.getY() - 0.5, near.z)).isAir(),
                    "the gale's whole throw would bring them down over the gap: " + near.subtract(Vec3.atBottomCenterOf(c)));
            h.assertFalse(SafePush.landsOnGround(p, throw_), "so SafePush does not keep it whole");
            kept[0] = SafePush.of(p, throw_);
            h.assertTrue(kept[0].x < throw_.x, "SafePush shortens it: " + kept[0]);
            planned[0] = SafePush.nearLanding(p, kept[0]).x - p.getX();
            hold(k, him); // where the gale starts (its onStart, run as it is forced): not where his drift took him this tick
            k.forceAttack("wing_gale", p);
        });
        h.onEachTick(() -> {
            if (h.getTick() == hit) struck[0] = p.getDeltaMovement(); // as the gale left it, before the player's first tick
            if (h.getTick() >= hit && h.getTick() < hit + 20) p.doTick();
        });
        h.runAfterDelay(check, () -> {
            AscendantKitTests.near(h, AscendantDamage.GALE, on[0], "struck once");
            double dx = p.getX() - (c.getX() + 0.5), dz = p.getZ() - (c.getZ() + 0.5);
            CoreTests.eq(h, 0, ZenithArena.islandOf(dx, dz), "still on the central island");
            h.assertTrue(p.onGround() && Math.abs(p.getY() - c.getY()) < 0.01 && onTheFloor(level, c, p.position()), "standing on its floor: " + p.position());
            h.assertTrue(struck[0] != null && struck[0].distanceTo(kept[0]) < 1e-6,
                    "thrown by the gale's own push, SafePush's share of it, not by the blow's knockback: " + struck[0] + " for " + kept[0]);
            double moved = p.getX() - from.x;
            h.assertTrue(moved >= 0.75 * planned[0], "thrown at least 0.75 of the way SafePush plans (" + planned[0] + "): " + moved);
            TrialArenaMechanicsTests.stand(p);
        });
        // The grasp, from over the seam between islands 2 and 3 (a touch toward island 2).
        Vec3 over = at(c, ZenithArena.islandCentre(2).x, FinaleMotion.HOVER_HEIGHT, 0.5);
        Vec3 centre = at(c, ZenithArena.islandCentre(2).x, 0, ZenithArena.islandCentre(2).z - (ZenithArena.OUTER_RADIUS - 1));
        int graspAt = check + 4;
        holdAt(h, k, over, check + 1, graspAt + GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL + 2);
        h.runAfterDelay(graspAt, () -> {
            hold(k, over);
            k.forceAttack("void_grasp_giant", p);
        });
        // Its attack tick j comes on the test's tick graspAt + 1 + j: its pull on j 14 to 73.
        int setUp = GiantMoves.GRASP_WINDUP, last = GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL;
        double f = SafePush.LAND_FRICTION;
        List<Vec3> client = new ArrayList<>();
        h.onEachTick(() -> {
            long t = h.getTick() - graspAt;
            if (t < setUp || t > last + 1) return;
            if (t == setUp) {
                CoreTests.eq(h, "void_grasp_giant", k.currentAttack() == null ? null : k.currentAttack().id, "the grasp runs");
                List<WarningZone> ring = level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                        z -> !z.isRemoved() && z.shape() == Telegraph.Shape.RING && z.color() == (Realm.VOID.colour() & 0xFFFFFF));
                CoreTests.eq(h, 1, ring.size(), "the grasp's ring");
                Vec3 o = ring.get(0).telegraph().origin();
                h.assertTrue(Math.hypot(o.x - centre.x, o.z - centre.z) < 0.01, "its centre on island 2's floor nearest the seam under him, across the gap: "
                        + o.subtract(Vec3.atBottomCenterOf(c)) + " from C");
                client.add(p.position());
                TrialArenaMechanicsTests.stand(p);
                return;
            }
            if (t == last + 1) {
                Vec3 first = client.get(0), now = client.get(client.size() - 1);
                h.assertTrue(now.x - first.x > 1.5, "drawn toward the gap, up to the island's edge: " + first.subtract(Vec3.atBottomCenterOf(c))
                        + " to " + now.subtract(Vec3.atBottomCenterOf(c)));
                h.succeed();
                return;
            }
            Vec3 v = p.getDeltaMovement(), u = new Vec3(v.x * f, 0, v.z * f); // the drag of its tick, which a test player never takes
            p.setDeltaMovement(u);
            Vec3 now = client.get(client.size() - 1).add(u); // its client moves by what it was sent
            client.add(now);
            Vec3 judged = client.get(Math.max(0, client.size() - 1 - GRASP_LAG)); // the server sees it a round trip late
            p.setPos(judged.x, judged.y, judged.z);
            if (!onTheFloor(level, c, now)) h.fail("pulled off the island at the grasp's tick " + t + ", at " + now.subtract(Vec3.atBottomCenterOf(c)) + " from C");
        });
    }

    /**
     * Crown Dive dodged (decision N): the player stands on the south island (island 1); the dive's circle stands on that
     * island's floor, nearest the player; during the windup the player leaps to the central island; the impact strikes a
     * second player who stayed on island 1, inside the circle, once (so the dive does strike), and not the leaper.
     * <p>Its check (the dive is not picked for a spot his bounds keep him from): on the throne it accepts every island's
     * spots (its middle, a block inside its edge, just over its edge), on the floor and 10 over it. Off a throne (a knight
     * on the test's floor, his AI off, his flight's centre his home) it accepts a target on his home's floor and 3 below
     * home (his flight's floor 5 over the spot, his impact's reach 6), and refuses one 5 below home (7 over it), one 34
     * (flat) from home (beyond his 28) and one 32 above home (his ceiling, home + 24, under the spot).
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 220)
    public static void aDiveIsDodgedByLeapingToAnotherIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_DIVE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        Vec3 south = at(c, 0, 0, 19);
        ServerPlayer p = player(h, south);
        AscendantKitTests.target(h, k, p);
        float[] on = TrialArenaMechanicsTests.tracker(h, k, p);
        // The control: a player who stays on island 1, 2 east of the leaper's spot (inside the circle, off the leap's line).
        ServerPlayer stays = player(h, at(c, 2, 0, 19));
        float[] onStays = TrialArenaMechanicsTests.tracker(h, k, stays);
        ServerPlayer probe = AscendantKitTests.victim(h, new Vec3(2.5, 2, 2.5));
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        FirstAscendant offThrone = AscendantKitTests.standing(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        CoreTests.eq(h, 1, ZenithArena.islandOf(0, 19), "island 1 south of C");
        Vec3[] spot = {null};
        h.runAfterDelay(START, () -> {
            BossAttack dive = k.attack("crown_dive");
            int n = 0;
            for (int i = 0; i < ZenithArena.ISLANDS; i++) {
                Vec3 o = ZenithArena.islandCentre(i);
                for (int a = 0; a < 360; a += 15) {
                    for (double r : new double[]{0, ZenithArena.islandRadius(i) - 1, ZenithArena.islandRadius(i) + 0.4}) {
                        for (double up : new double[]{0, 10}) {
                            Vec3 to = at(c, o.x + Math.sin(Math.toRadians(a)) * r, up, o.z + Math.cos(Math.toRadians(a)) * r);
                            probe.teleportTo(level, to.x, to.y, to.z, 0, 0);
                            k.setCooldown(dive, 0);
                            boolean ok = k.canStart(dive, probe);
                            k.setCooldown(dive, 100_000);
                            h.assertTrue(ok, "on the throne the dive is never refused: refused at " + to.subtract(Vec3.atBottomCenterOf(c)) + " (island " + i + ")");
                            n++;
                        }
                    }
                }
            }
            CoreTests.eq(h, ZenithArena.ISLANDS * 24 * 3 * 2, n, "every island's spots tried");
            CoreTests.removePlayers(h, probe);
            BossAttack away = offThrone.attack("crown_dive");
            Object[][] cases = {
                    {new BlockPos(8, 2, 8), true, "a target on his home's floor"},
                    {new BlockPos(8, 5, 8), true, "a target 3 below home: his flight's floor 5 over the spot"},
                    {new BlockPos(8, 7, 8), false, "a target 5 below home: his flight's floor 7 over the spot, past the impact's 6"},
                    {new BlockPos(8, 2, -22), false, "a target 34 (flat) from home: beyond his 28"},
                    {new BlockPos(8, -30, 8), false, "a target 32 above home: his ceiling 8 under the spot"},
            };
            for (Object[] cs : cases) {
                offThrone.setHome(h.absolutePos((BlockPos) cs[0]));
                offThrone.setCooldown(away, 0);
                boolean ok = offThrone.canStart(away, target);
                offThrone.setCooldown(away, 100_000);
                CoreTests.eq(h, cs[1], ok, "off a throne, " + cs[2] + ": " + (ok ? "accepted" : "refused"));
            }
            spot[0] = k.finale().islandSpot(1, p.position()); // the dive's spot: island 1's floor nearest the player
            k.forceAttack("crown_dive", p);
        });
        h.runAfterDelay(START + 6, () -> {
            Vec3 leap = at(c, 0, 0, 4);
            p.teleportTo(level, leap.x, leap.y, leap.z, p.getYRot(), p.getXRot()); // the leap, onto the central island
        });
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP, () -> {
            AscendantKitTests.standsOnTheHit(h, spot[0], FirstAscendant.GOLD, "the circle on island 1, where the player stood");
            AscendantKitTests.standsOnTheHit(h, stays.position(), FirstAscendant.GOLD, "the circle under the player who stays");
        });
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP + AscendedMoves.DIVE_ACTIVE + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.DIVE, onStays[0], "the dive struck: the player who stayed on island 1 took it");
            CoreTests.eq(h, 1, (int) onStays[1], "struck once");
            AscendantKitTests.near(h, 0, on[0], "no hit on the leaper: the dive struck island 1, not the island it leapt to");
            CoreTests.eq(h, 0, ZenithArena.islandOf(p.getX() - (c.getX() + 0.5), p.getZ() - (c.getZ() + 0.5)), "on the central island");
            h.succeed();
        });
    }
}
