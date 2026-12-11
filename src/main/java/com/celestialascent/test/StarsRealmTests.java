package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.Constellation;
import com.celestialascent.ascendant.Constellation.Edge;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.StarsSky;
import com.celestialascent.ascendant.realm.StarsRealm;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** B3a Task 13: the Stars realm (spec §2.2 phase 3; decisions E7, E8), and its amendment. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StarsRealmTests {
    static final String STARS = "b3a_stars";
    private static final int START = AscendantKitTests.START;

    /** A sturdy survival player standing still at C + (dx, 0, dz), on the throne's floor; removed when the test ends. */
    private static ServerPlayer onThrone(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + dx, c.getY(), c.getZ() + dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    /**
     * On a placed throne the floor within 26 turns to star glass, spreading out from C (complete after REALM_SPREAD_TICKS),
     * with a lantern in the brick layer under every eleventh column; the Stars lamp lights and the constellation's hint
     * reaches a player near. The glass and its lanterns are fixed edits (TAG_STARS), the throne holds with C's own floor
     * block under glass, and the fall rescue still lands on C. While he is in the Stars realm the sky's rule darkens it
     * (coordinator's answer 11). Let go at CONSTELLATION_FIRST, he draws the first constellation on his clock (6 stars, 6
     * lines). At the next stage change everything is restored, no edit of his is left, the constellation's warnings go with
     * the realm though its hit is still to come, the lamp goes dark and the stars come back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void starGlassMadeAndRestored(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_STARS);
        BlockPos top = c.offset(3, -1, 10), star = c.offset(0, -2, 0), dark = c.offset(1, -2, 0), edge = c.offset(0, -1, 26), out = c.offset(0, -1, 28);
        BlockState[] before = {level.getBlockState(top), level.getBlockState(star), level.getBlockState(edge), level.getBlockState(out), level.getBlockState(dark)};
        ServerPlayer p = onThrone(h, c, 6.5, 8.5);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 2);
        int risen = 5 + FirstAscendant.REALM_SPREAD_TICKS; // his first tick sets the realm up; the spread done, with a margin
        h.runAfterDelay(risen, () -> {
            CoreTests.eq(h, 2, k.realmUp(), "the Stars realm stands");
            h.assertTrue(level.getBlockState(top).is(Blocks.BLACK_STAINED_GLASS), "star glass, not " + level.getBlockState(top));
            h.assertTrue(level.getBlockState(c.below()).is(Blocks.BLACK_STAINED_GLASS), "glass over the centre too");
            h.assertTrue(level.getBlockState(edge).is(Blocks.BLACK_STAINED_GLASS), "the edge at 26 too: the spread is complete, not " + level.getBlockState(edge));
            h.assertTrue(level.getBlockState(star).is(Blocks.SEA_LANTERN), "a star under the glass at (0, 0): 0 * 7 + 0 * 13 is a multiple of 11");
            CoreTests.eq(h, before[4], level.getBlockState(dark), "no star under (1, 0): 7 is no multiple of 11");
            CoreTests.eq(h, before[3], level.getBlockState(out), "beyond 26 the floor stays");
            h.assertTrue(level.getBlockState(c.offset(ZenithArena.lamp(Realm.STARS))).getValue(ZenithLampBlock.LIT), "the Stars lamp is lit");
            h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.stars_constellation"), "the constellation's hint reached the player");
            // The amendment: fixed edits (no target of the fight), the throne held, the rescue on the glass.
            CoreTests.eq(h, FirstAscendant.TAG_STARS, k.arena().standingTag(top), "the glass's tag");
            CoreTests.eq(h, FirstAscendant.TAG_STARS, k.arena().standingTag(star), "the lantern's tag");
            h.assertTrue(ArenaEdits.isFixed(FirstAscendant.TAG_STARS), "the star glass is a fixed edit");
            h.assertFalse(p.gameMode.destroyBlock(top), "the survival player breaks no star glass");
            h.assertTrue(level.getBlockState(top).is(Blocks.BLACK_STAINED_GLASS), "the glass still stands");
            CoreTests.eq(h, c, k.throne(), "the throne holds for the whole realm, C's floor block under glass");
            CoreTests.eq(h, Vec3.atBottomCenterOf(c), ZenithArena.safeFloor(level, c), "the rescue still lands on C, on the star glass");
            // The dark sky (coordinator's answer 11): the rule the client steps each tick, from his synced phase.
            h.assertTrue(StarsSky.takesTheStars(k), "in the Stars realm he takes the stars from the sky");
            float f = 1f;
            for (int i = 0; i < StarsSky.FADE_TICKS; i++) f = StarsSky.approach(f, true);
            h.assertTrue(Math.abs(f - StarsSky.DIM) < 1e-4, "the sky dims to DIM in FADE_TICKS ticks, not " + f);
            f = StarsSky.approach(f, true);
            h.assertTrue(Math.abs(f - StarsSky.DIM) < 1e-4, "and stays at DIM, not " + f);
            for (int i = 0; i < StarsSky.FADE_TICKS; i++) f = StarsSky.approach(f, false);
            h.assertTrue(Math.abs(f - 1f) < 1e-4, "and comes back to full in FADE_TICKS ticks, not " + f);
        });
        int draw = risen + 4; // the clock at CONSTELLATION_FIRST - 1 a tick before: his AI step then reads CONSTELLATION_FIRST
        h.runAfterDelay(draw - 1, () -> {
            k.realmClock(StarsRealm.CONSTELLATION_FIRST - 1);
            k.quiet(false);
        });
        h.runAfterDelay(draw + 2, () -> {
            List<WarningZone> zones = level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c));
            CoreTests.eq(h, 12, zones.size(), "the first constellation on his clock: 6 lines and 6 stars warned");
            k.quiet(true);
            k.setHealth(k.getMaxHealth() * 0.50f); // its hit still 50-odd ticks away
        });
        h.runAfterDelay(draw + 6, () -> {
            CoreTests.eq(h, 3, k.phase(), "stage 4 began");
            CoreTests.eq(h, -1, k.realmUp(), "torn down at the TRANSITION's start");
            h.assertFalse(StarsSky.takesTheStars(k), "out of the Stars realm the stars come back");
            CoreTests.eq(h, before[0], level.getBlockState(top), "the glass restored");
            CoreTests.eq(h, before[1], level.getBlockState(star), "the lantern restored");
            CoreTests.eq(h, before[2], level.getBlockState(edge), "the edge restored");
            CoreTests.eq(h, 0, k.arena().count(), "no edit of his left behind");
            CoreTests.eq(h, List.of(), level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c)),
                    "no zone of his realm left: the constellation's warnings went with it");
            h.assertFalse(level.getBlockState(c.offset(ZenithArena.lamp(Realm.STARS))).getValue(ZenithLampBlock.LIT), "the Stars lamp went dark");
            h.succeed();
        });
    }

    /**
     * Pure: the n-th constellation has 6, 7, then 8 stars on the ring 6 to 22, at least 6 apart, 6 + n lines, warned 60, 55,
     * 50, 45, then 40 and never less; and most of the platform lies in its gaps: under 35 % of the platform within 26
     * (the star glass), sampled every block, is under a line or a star, for the first seven and for the 23rd, whose 28
     * lines join all 8 stars (the most a constellation has: some 30 % covered here, 6 to 15 % for the first seven). A
     * constellation is a value: drawn again from its seed it is equal, and its lists cannot be changed. The realm's moves
     * only in its phase. What the realm places never changes in place (TrialEvents.editGuarded's rule: no tool's change,
     * no wax).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS)
    public static void constellationsGrowAndShortenTheirWarning(GameTestHelper h) {
        int[] ns = {0, 1, 2, 3, 4, 5, 6, 22};
        int[] warn = {60, 55, 50, 45, 40, 40, 40, 40};
        for (int i = 0; i < ns.length; i++) {
            int n = ns[i];
            CoreTests.eq(h, warn[i], StarsRealm.constellationWarning(n), "warning of constellation " + n);
            Constellation k = Constellation.draw(1234L + n, n);
            CoreTests.eq(h, Constellation.draw(1234L + n, n), k, "constellation " + n + " drawn again from its seed: equal by value");
            try {
                k.lines().add(new Edge(0, 1));
                h.fail("the lines of constellation " + n + " can be changed");
            } catch (UnsupportedOperationException expected) {
                // unmodifiable, as it should be
            }
            CoreTests.eq(h, 6 + Math.min(2, n), k.stars().size(), "stars of constellation " + n);
            CoreTests.eq(h, 6 + n, k.lines().size(), "one line more each time, constellation " + n);
            for (int a = 0; a < k.stars().size(); a++) {
                Vec3 s = k.stars().get(a);
                double r = s.horizontalDistance();
                h.assertTrue(r >= 6 - 1e-6 && r <= StarsRealm.CONSTELLATION_REACH + 1e-6, "a star on the ring: " + r);
                for (int b = a + 1; b < k.stars().size(); b++) {
                    h.assertTrue(s.distanceTo(k.stars().get(b)) >= StarsRealm.STAR_SPACING - 1e-6, "stars apart");
                }
            }
            List<Telegraph> zones = k.zones(Vec3.ZERO);
            int in = 0, all = 0, r = (int) StarsRealm.STARS_RADIUS;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (x * x + z * z > r * r) continue;
                    all++;
                    Vec3 p = new Vec3(x, 0, z);
                    for (Telegraph t : zones) if (t.contains(p)) { in++; break; }
                }
            }
            h.assertTrue(in * 100 < all * 35, "gaps to stand in, constellation " + n + ": " + in + " of " + all + " sample points under a line or a star");
        }
        FirstAscendant knight = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : StarsRealm.STARS_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 2, knight.attack(id).allowedIn(p), id + " in phase " + p);
        }
        knight.discard();
        for (BlockState s : List.of(StarsRealm.STAR_GLASS, StarsRealm.STAR_LANTERN)) {
            ElementsRealmTests.assertNoChangeInPlace(h, s, "the Stars realm's " + s.getBlock());
        }
        h.succeed();
    }

    /**
     * A constellation ignites after its warning: 22 once to a player under two of its lines, nothing to one in a gap. A
     * second one drawn the same way, its realm torn down by a stage change before it ignites, never hits (the realm's
     * epoch). The constellation drawn last is his to read while the Stars realm stands, and none once it is torn down.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void constellationHitsTheLinesOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 2);
        ServerPlayer under = AscendantKitTests.victim(h, AscendantKitTests.FRONT);   // (0, -2) from his home's middle
        ServerPlayer gap = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));        // (0, -6)
        float[] onUnder = TrialArenaMechanicsTests.tracker(h, k, under);
        float[] onGap = TrialArenaMechanicsTests.tracker(h, k, gap);
        Constellation two = new Constellation(
                List.of(new Vec3(-6, 0, -2), new Vec3(6, 0, -2), new Vec3(-4, 0, -6), new Vec3(4, 0, 2)),
                List.of(new Edge(0, 1), new Edge(2, 3)));
        h.runAfterDelay(START, () -> k.constellation(two, 40));
        h.runAfterDelay(START + 38, () -> AscendantKitTests.near(h, 0, onUnder[0], "nothing during the warning"));
        int again = START + 44;
        h.runAfterDelay(again, () -> {
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onUnder[0], "under two lines: once");
            AscendantKitTests.near(h, 0, onGap[0], "in a gap: nothing");
            k.constellation(two, 40); // a second one, over the same player
        });
        h.runAfterDelay(again + 10, () -> {
            CoreTests.eq(h, two, k.lastConstellation(), "the constellation drawn last, while the Stars realm stands");
            k.setHealth(k.getMaxHealth() * 0.50f); // stage 4: the Stars realm torn down
        });
        h.runAfterDelay(again + 14, () -> {
            CoreTests.eq(h, 3, k.phase(), "stage 4 began");
            CoreTests.eq(h, -1, k.realmUp(), "the Stars realm is torn down at the TRANSITION's start");
            CoreTests.eq(h, null, k.lastConstellation(), "no constellation once the Stars realm is torn down");
        });
        h.runAfterDelay(again + 40 + 6, () -> {
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onUnder[0], "the second one never ignites: it went with its realm");
            h.succeed();
        });
    }

    /**
     * Starfall: three waves of falling stars, each following every player near, each wave's circles marked where the players
     * stood as the wave before it fell. A player standing still takes each wave once (17 x 3); one who steps away after the
     * first wave escapes the second, marked where they stood, and the third follows them (17 x 2). Every later wave's
     * warning holds to it: on the tick before the second and the third wave a filling circle in the Stars colour stands
     * over each player it falls on. On a far throne of its own (K_REALM_STARFALL): its stars fall on every player within
     * 32 of him, so in the test area they would fall on a neighbouring test's players too (AstralSeraphTests' lances are
     * kept apart the same way).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void starfallFollowsEachPlayer(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_STARFALL);
        ServerPlayer a = onThrone(h, c, 0.5, 6.5);  // 6 south of him
        ServerPlayer b = onThrone(h, c, -4.5, 3.5); // 5 west and 3 south
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 2);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("starfall", a));
        // Half way between the first wave (at the impact) and the second: b steps 7 blocks north, out of its circle.
        h.runAfterDelay(START + StarsRealm.STARFALL_WINDUP + StarsRealm.STARFALL_EVERY / 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.STARFALL, onB[0], "the first wave on b");
            b.moveTo(c.getX() - 4.5, c.getY(), c.getZ() - 3.5);
        });
        // Forced at START, his attack's tick 0 comes on START + 1: wave w falls on START + 1 + STARFALL_WINDUP + w x STARFALL_EVERY.
        int stars = Realm.STARS.colour();
        h.runAfterDelay(START + StarsRealm.STARFALL_WINDUP + StarsRealm.STARFALL_EVERY,
                () -> AscendantKitTests.standsOnTheHit(h, a.position(), stars, "the second wave's warning over a"));
        h.runAfterDelay(START + StarsRealm.STARFALL_WINDUP + 2 * StarsRealm.STARFALL_EVERY, () -> {
            AscendantKitTests.standsOnTheHit(h, a.position(), stars, "the third wave's warning over a");
            AscendantKitTests.standsOnTheHit(h, b.position(), stars, "the third wave's warning over b, where b stepped");
        });
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL, onA[0], "three waves on his target, standing still");
            AscendantKitTests.near(h, 2 * AscendantDamage.STARFALL, onB[0], "b: the first and the third wave, which followed b; the second fell where b stood");
            h.succeed();
        });
    }

    /**
     * Light Crescent: it sweeps its 18-block line out (2.25 blocks a tick from the impact, at the tip 8 ticks in) and back
     * (home 16 ticks in), and strikes each player once a pass only as it reaches them. Near is 4 blocks out on the line:
     * struck 2 ticks after the impact on the way out (not 1) and 15 ticks after it on the way back (not 14), 40 in all,
     * and on the tick before the return reaches them the line's warning still stands over them, filling, in the Stars
     * colour. Far is 14.5 out, near the tip: struck 7 ticks in (not 6) and, once the test lifts the damage immunity that
     * out-hit gave them, 10 ticks in on the way back (not 9). In a fight vanilla's 10-tick damage immunity swallows that
     * return. The crescent crosses a player 10 ticks apart or more only up to some 6.5 blocks out; from some 7 to 13.5
     * blocks both hits still land, as hit() tries the return again once the immunity ends, at most 6 ticks after it
     * passed and never later than k = 16; beyond 13.5 blocks, where far stands, only the hit on the way out lands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void crescentGoesOutAndBack(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 1, 15), 2); // facing north along the test area
        ServerPlayer near = AscendantKitTests.victim(h, new Vec3(8.5, 2, 11.5));
        ServerPlayer far = AscendantKitTests.victim(h, new Vec3(8.5, 2, 1.0));
        AscendantKitTests.target(h, k, far);
        List<Integer> onNear = new ArrayList<>(), onFar = new ArrayList<>();
        long[] impact = {Long.MAX_VALUE};
        h.runAfterDelay(START, () -> {
            k.forceAttack("star_crescent", far);
            impact[0] = h.getLevel().getGameTime() + 1 + StarsRealm.CRESCENT_WINDUP; // his attack's tick 0 comes next tick
        });
        // One callback for the hits and the warning: each hit is noted with the tick after the impact it landed on.
        h.onEachTick(() -> {
            long t = h.getLevel().getGameTime() - impact[0];
            for (ServerPlayer q : List.of(near, far)) {
                DamageSource src = q.getLastDamageSource();
                if (q.getHealth() < q.getMaxHealth() && src != null && src.getEntity() == k) {
                    (q == near ? onNear : onFar).add((int) t);
                    if (q == far && onFar.size() == 1) q.invulnerableTime = 0; // to see the return reach the tip
                }
                q.setHealth(q.getMaxHealth());
            }
            if (t == 14) AscendantKitTests.standsOnTheHit(h, near.position(), Realm.STARS.colour(), "the line's warning as the return reaches near");
        });
        h.runAfterDelay(START + 60, () -> {
            CoreTests.eq(h, List.of(2, 15), onNear, "near: struck as the crescent reached them, out and back");
            CoreTests.eq(h, List.of(7, 10), onFar, "far: struck as the crescent reached them, out and back");
            h.succeed();
        });
    }

    /**
     * His hazards pass a shield and knock nobody back; his blows do not (LANE-GUIDE's strikeHazard row, PHASE3.md "Hazards
     * and blows"). A survival player standing still 6 blocks from him on his throne, a shield raised toward him, takes one
     * after another Starfall's three waves (17 each: stars falling from the sky), a constellation's line (22: lines that
     * ignite over the platform, aimed at no one), Fourfold Cascade's first circle (24: its element erupting from the floor,
     * the circle's frost with it) and Imperial Lance's first ring (16: pulsing from the spear in the floor). Each is his
     * hazard damage, the shield takes nothing, and none of them moves the player. Then the Light Crescent, his slash thrown
     * along a line, is a blow: the shield blocks both its passes, the player loses nothing, the shield takes them. On a
     * far throne of its own (K_ASCENDANT_HAZARDS): Starfall falls on every player within 32 of him.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 420)
    public static void hisHazardsPassAShieldHisBlowsDoNot(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ASCENDANT_HAZARDS);
        ServerPlayer p = onThrone(h, c, 0.5, 6.5); // 6 south of him
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 2);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, p);
        Map<String, Float> hazards = new LinkedHashMap<>();
        List<String> blows = new ArrayList<>(), pushed = new ArrayList<>();
        String[] now = {""}; // the move under way; empty before the shield is up
        h.onEachTick(() -> {
            if (now[0].isEmpty()) return;
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == k) {
                if (src.is(BossHazardDamage.TYPE)) hazards.merge(now[0], lost, Float::sum);
                else blows.add(now[0] + ": " + src.getMsgId() + " " + lost);
            }
            // Test players have no physics: a knockback shows as the velocity it left. Vanilla pushes a blocker on a
            // blocked blow, so the crescent's passes are left out.
            Vec3 v = p.getDeltaMovement();
            if (!now[0].equals("crescent") && v.lengthSqr() > 1e-9 && pushed.size() < 4) pushed.add(now[0] + ": " + v);
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
        });
        int starfall = START, constellation = starfall + 62, cascade = constellation + 48, lance = cascade + 62, crescent = lance + 60;
        h.runAfterDelay(starfall, () -> {
            Bosses2Tests.raiseShield(h, p, k);
            p.setDeltaMovement(Vec3.ZERO); // raising it ticked the player
            now[0] = "starfall";
            k.forceAttack("starfall", p);
        });
        h.runAfterDelay(constellation, () -> {
            now[0] = "constellation";
            Vec3 off = p.position().subtract(Vec3.atBottomCenterOf(c)); // (0, 0, 6) from his home's middle
            k.constellation(new Constellation(List.of(off.add(-6, 0, 0), off.add(6, 0, 0)), List.of(new Edge(0, 1))), 40);
        });
        h.runAfterDelay(cascade, () -> {
            now[0] = "cascade";
            k.forceAttack("elemental_cascade", p); // its first circle, frost, on the player; the others 5 blocks off
        });
        h.runAfterDelay(lance, () -> {
            h.assertTrue(p.getEffect(MobEffects.MOVEMENT_SLOWDOWN) != null, "the cascade circle's frost came with its hit, through the shield");
            now[0] = "lance";
            k.forceAttack("imperial_lance", p); // its first ring on the player; the next two beyond
        });
        int[] shield = {0};
        h.runAfterDelay(crescent, () -> {
            Map<String, Float> want = new LinkedHashMap<>();
            want.put("starfall", 3 * AscendantDamage.STARFALL);
            want.put("constellation", AscendantDamage.CONSTELLATION);
            want.put("cascade", AscendantDamage.CASCADE);
            want.put("lance", AscendantDamage.LANCE);
            CoreTests.eq(h, want.keySet(), hazards.keySet(), "the moves whose hazard damage passed the raised shield: " + hazards);
            for (Map.Entry<String, Float> w : want.entrySet()) {
                AscendantKitTests.near(h, w.getValue(), hazards.get(w.getKey()), w.getKey() + ": his hazard damage past the raised shield");
            }
            CoreTests.eq(h, List.of(), blows, "hits of his that were no hazard");
            CoreTests.eq(h, List.of(), pushed, "the player knocked about by a hazard");
            CoreTests.eq(h, 0, p.getOffhandItem().getDamageValue(), "the shield took no hazard");
            h.assertTrue(p.isBlocking(), "the shield is still raised toward him");
            now[0] = "crescent";
            shield[0] = p.getOffhandItem().getDamageValue();
            k.forceAttack("star_crescent", p);
        });
        h.runAfterDelay(crescent + 50, () -> {
            CoreTests.eq(h, List.of(), blows, "the crescent through the shield");
            h.assertFalse(hazards.containsKey("crescent"), "the crescent is no hazard");
            h.assertTrue(p.getOffhandItem().getDamageValue() > shield[0], "the shield blocked the crescent");
            h.succeed();
        });
    }
}
