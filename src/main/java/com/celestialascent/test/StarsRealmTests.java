package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Constellation;
import com.celestialascent.ascendant.StarsSky;
import com.celestialascent.boss.ArenaEdits;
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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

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
            k.realmClock(FirstAscendant.CONSTELLATION_FIRST - 1);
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
     * 50, 45, then 40 and never less; and most of the platform lies in its gaps. The realm's moves only in its phase. What
     * the realm places never changes in place (TrialEvents.editGuarded's rule: no tool's change, no wax).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STARS)
    public static void constellationsGrowAndShortenTheirWarning(GameTestHelper h) {
        int[] warn = {60, 55, 50, 45, 40, 40, 40};
        for (int n = 0; n < warn.length; n++) {
            CoreTests.eq(h, warn[n], FirstAscendant.constellationWarning(n), "warning of constellation " + n);
            Constellation k = Constellation.draw(1234L + n, n);
            CoreTests.eq(h, 6 + Math.min(2, n), k.stars().size(), "stars of constellation " + n);
            CoreTests.eq(h, 6 + n, k.lines().size(), "one line more each time, constellation " + n);
            for (int a = 0; a < k.stars().size(); a++) {
                Vec3 s = k.stars().get(a);
                double r = s.horizontalDistance();
                h.assertTrue(r >= 6 - 1e-6 && r <= FirstAscendant.CONSTELLATION_REACH + 1e-6, "a star on the ring: " + r);
                for (int b = a + 1; b < k.stars().size(); b++) {
                    h.assertTrue(s.distanceTo(k.stars().get(b)) >= FirstAscendant.STAR_SPACING - 1e-6, "stars apart");
                }
            }
            List<Telegraph> zones = k.zones(Vec3.ZERO);
            int in = 0, all = 0;
            for (int x = -24; x <= 24; x += 2) {
                for (int z = -24; z <= 24; z += 2) {
                    if (x * x + z * z > 24 * 24) continue;
                    all++;
                    Vec3 p = new Vec3(x, 0, z);
                    for (Telegraph t : zones) if (t.contains(p)) { in++; break; }
                }
            }
            h.assertTrue(in * 10 < all * 6, "gaps to stand in: " + in + " of " + all + " sample points under a line");
        }
        FirstAscendant knight = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : FirstAscendant.STARS_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 2, knight.attack(id).allowedIn(p), id + " in phase " + p);
        }
        knight.discard();
        for (BlockState s : List.of(FirstAscendant.STAR_GLASS, FirstAscendant.STAR_LANTERN)) {
            ElementsRealmTests.assertNoChangeInPlace(h, s, "the Stars realm's " + s.getBlock());
        }
        h.succeed();
    }

    /**
     * A constellation ignites after its warning: 22 once to a player under two of its lines, nothing to one in a gap. A
     * second one drawn the same way, its realm torn down by a stage change before it ignites, never hits (the realm's
     * epoch).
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
                List.of(new int[]{0, 1}, new int[]{2, 3}));
        h.runAfterDelay(START, () -> k.constellation(two, 40));
        h.runAfterDelay(START + 38, () -> AscendantKitTests.near(h, 0, onUnder[0], "nothing during the warning"));
        int again = START + 44;
        h.runAfterDelay(again, () -> {
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onUnder[0], "under two lines: once");
            AscendantKitTests.near(h, 0, onGap[0], "in a gap: nothing");
            k.constellation(two, 40); // a second one, over the same player
        });
        h.runAfterDelay(again + 10, () -> k.setHealth(k.getMaxHealth() * 0.50f)); // stage 4: the Stars realm torn down
        h.runAfterDelay(again + 14, () -> {
            CoreTests.eq(h, 3, k.phase(), "stage 4 began");
            CoreTests.eq(h, -1, k.realmUp(), "the Stars realm is torn down at the TRANSITION's start");
        });
        h.runAfterDelay(again + 40 + 6, () -> {
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onUnder[0], "the second one never ignites: it went with its realm");
            h.succeed();
        });
    }

    /**
     * Starfall: three waves of falling stars, each following every player near, each wave's circles marked where the players
     * stood as the wave before it fell. A player standing still takes each wave once (17 x 3); one who steps away after the
     * first wave escapes the second, marked where they stood, and the third follows them (17 x 2). On a far throne of its
     * own (K_REALM_STARFALL): its stars fall on every player within 32 of him, so in the test area they would fall on a
     * neighbouring test's players too (AstralSeraphTests' lances are kept apart the same way).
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
        h.runAfterDelay(START + FirstAscendant.STARFALL_WINDUP + FirstAscendant.STARFALL_EVERY / 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.STARFALL, onB[0], "the first wave on b");
            b.moveTo(c.getX() - 4.5, c.getY(), c.getZ() - 3.5);
        });
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL, onA[0], "three waves on his target, standing still");
            AscendantKitTests.near(h, 2 * AscendantDamage.STARFALL, onB[0], "b: the first and the third wave, which followed b; the second fell where b stood");
            h.succeed();
        });
    }

    /** Light Crescent: out along its line and back; a player on it takes 20 twice. */
    @GameTest(template = CoreTests.FLOOR, batch = STARS, timeoutTicks = 200)
    public static void crescentGoesOutAndBack(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 2);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("star_crescent", p));
        h.runAfterDelay(START + FirstAscendant.CRESCENT_WINDUP + 4, () -> AscendantKitTests.near(h, AscendantDamage.CRESCENT, dealt[0], "out"));
        h.runAfterDelay(START + 60, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.CRESCENT, dealt[0], "out and back");
            h.succeed();
        });
    }
}
