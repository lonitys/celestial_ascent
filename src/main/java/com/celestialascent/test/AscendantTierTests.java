package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm;
import com.celestialascent.ascendant.realm.EnderRealm;
import com.celestialascent.ascendant.realm.StarsRealm;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * B3a: the First Ascendant's tier rules (spec §3.4; decisions E4, E7, E10): tier III's union of his realm's moves and the
 * next realm's, through his own phaseFor; tier IV's longer hazards and his fourth echo.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantTierTests {
    static final String TIERS = "b3a_tiers";
    private static final int START = AscendantKitTests.START;

    private static final List<List<String>> REALMS = List.of(ElementsRealm.ELEMENTS_MOVES, EnderRealm.ENDER_MOVES,
            StarsRealm.STARS_MOVES, VoidRealm.VOID_MOVES);

    /** A knight made (not added to the level) in realm phase {@code phase} at {@code tier}, as a save would load him. */
    private static FirstAscendant at(GameTestHelper h, int phase, AscensionTier tier) {
        return (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), phase, tier);
    }

    /** The moves he may draw: those allowed in the stage phaseFor answers for them. */
    private static Set<String> drawable(FirstAscendant k) {
        Set<String> out = new HashSet<>();
        for (BossAttack a : k.moveset()) if (a.allowedIn(k.phaseFor(a))) out.add(a.id);
        return out;
    }

    private static Set<String> expected(int phase, boolean union) {
        Set<String> out = new HashSet<>(FirstAscendant.BASE_KIT);
        out.addAll(REALMS.get(phase));
        if (union && phase < 3) out.addAll(REALMS.get(phase + 1));
        return out;
    }

    /**
     * Tier III: realm n's list plus the next realm's two moves (n below 4); the base kit always; nothing two realms off.
     * Each move answers the stage it is drawn in: the next realm's n + 1, every other his phase. A defence with a cooldown
     * floor keeps his phase, as CelestialBoss's rule keeps it: one of the next realm's is not drawn early.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void tierThreeAddsTheNextRealmsPair(GameTestHelper h) {
        for (int p = 0; p <= 2; p++) {
            FirstAscendant k = at(h, p, AscensionTier.III);
            CoreTests.eq(h, expected(p, true), drawable(k), "tier III, phase " + p);
            for (BossAttack a : k.moveset()) {
                CoreTests.eq(h, REALMS.get(p + 1).contains(a.id) ? p + 1 : p, k.phaseFor(a), a.id + " answers at tier III in phase " + p);
            }
            k.discard();
        }
        FirstAscendant k = at(h, 0, AscensionTier.III);
        BossAttack ward = BossAttack.of("tier_ward").phases(1, 1).range(0, 10).windup(2).active(2).cooldown(600)
                .cooldownNeverShortened().noAnimation();
        k.addAttack(ward);
        CoreTests.eq(h, 0, k.phaseFor(ward), "a floored defence of the next realm keeps his phase");
        h.assertFalse(drawable(k).contains(ward.id), "and is not drawn early");
        k.discard();
        h.succeed();
    }

    /** Phase index 3 (the Void realm) gets nothing extra at tier III; combos keep his phase; tier V as tier III. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void theVoidRealmGetsNothingExtraAndCombosStay(GameTestHelper h) {
        for (AscensionTier t : new AscensionTier[]{AscensionTier.III, AscensionTier.V}) {
            FirstAscendant k = at(h, 3, t);
            CoreTests.eq(h, expected(3, true), drawable(k), "phase 3 at " + t);
            CoreTests.eq(h, 3, k.phaseFor(k.combo(FirstAscendant.COMBO)), "the combo keeps his phase at " + t);
            k.discard();
            FirstAscendant first = at(h, 0, t);
            CoreTests.eq(h, 0, first.phaseFor(first.combo(FirstAscendant.COMBO)), "phase 0's combo at " + t);
            first.discard();
        }
        h.succeed();
    }

    /**
     * A borrowed blow carries the standing realm's signature (spec §2.2 and §3.4): at tier III in the Elements realm the
     * Ender realm's Blink Chain is his to draw, and its first cut that lands carries the blade's element, frost's
     * Slowness II, as every hit he lands in the Elements realm does.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 200)
    public static void aBorrowedBlowCarriesTheStandingRealmsSignature(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        k.setAscensionTier(AscensionTier.III);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his blinks move him
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        AscendantKitTests.target(h, k, p);
        BossAttack blink = k.attack("blink_chain");
        h.assertTrue(blink.allowedIn(k.phaseFor(blink)), "at tier III Blink Chain is his to draw in the Elements realm");
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            k.forceElement(ElementsRealm.Element.FROST);
            CoreTests.eq(h, ElementsRealm.Element.FROST, k.element(), "his blade is frost");
            p.removeAllEffects();
            k.forceAttack("blink_chain", p);
        });
        // Forced at START, his attack's tick 0 comes on START + 1; the first cut lands on its impact.
        h.runAfterDelay(START + 1 + EnderRealm.BLINK_WINDUP + 2, () -> {
            h.assertTrue(dealt[1] > 0, "the first cut landed on the player at its point");
            MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1, "frost's Slowness II rides on the borrowed cut: " + slow);
            h.succeed();
        });
    }

    /** Tiers I and II: his own realm's moves and the base kit only. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void tiersOneAndTwoKeepTheirRealm(GameTestHelper h) {
        List<String> seen = new ArrayList<>();
        for (AscensionTier t : new AscensionTier[]{AscensionTier.I, AscensionTier.II}) {
            for (int p = 0; p <= 3; p++) {
                FirstAscendant k = at(h, p, t);
                CoreTests.eq(h, expected(p, false), drawable(k), t + ", phase " + p);
                for (BossAttack a : k.moveset()) CoreTests.eq(h, p, k.phaseFor(a), a.id + " answers his phase at " + t);
                seen.add(t + "/" + p);
                k.discard();
            }
        }
        CoreTests.eq(h, 8, seen.size(), "every phase at both tiers");
        h.succeed();
    }

    /** Tier IV: the lingering hazards x1.5 (patches 180, afterglow 60, holes 180) and 4 echoes; tier I: 120, 40, 120, 3. */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS)
    public static void tierFourLengthensTheLingering(GameTestHelper h) {
        FirstAscendant one = at(h, 0, AscensionTier.I);
        CoreTests.eq(h, 120, one.magmaTicks(), "patches at tier I");
        CoreTests.eq(h, 40, one.afterglowTicks(), "afterglow at tier I");
        CoreTests.eq(h, 120, one.holeOpenTicks(), "holes at tier I");
        CoreTests.eq(h, 3, one.echoCap(), "echoes at tier I");
        FirstAscendant four = at(h, 0, AscensionTier.IV);
        CoreTests.eq(h, 180, four.magmaTicks(), "patches at tier IV");
        CoreTests.eq(h, 60, four.afterglowTicks(), "afterglow at tier IV");
        CoreTests.eq(h, 180, four.holeOpenTicks(), "holes at tier IV");
        CoreTests.eq(h, 4, four.echoCap(), "echoes at tier IV");
        one.discard();
        four.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ on a placed throne

    /** A sturdy survival player standing still at C + (dx, 0, dz), on the throne's floor; removed when the test ends. */
    private static ServerPlayer onThrone(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + dx, c.getY(), c.getZ() + dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    private static boolean open(ServerLevel level, BlockPos column) {
        return level.getBlockState(column.below()).isAir();
    }

    /** The floor's three layers from {@code from} to {@code to} (relative to C) as they stand. */
    private static Map<BlockPos, BlockState> floorBlocks(ServerLevel level, BlockPos c, BlockPos from, BlockPos to) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(from), c.offset(to))) out.put(q.immutable(), level.getBlockState(q));
        return out;
    }

    /** The blocks of {@code before} that changed since (relative to C). */
    private static List<BlockPos> changed(ServerLevel level, BlockPos c, Map<BlockPos, BlockState> before) {
        List<BlockPos> out = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) out.add(e.getKey().subtract(c));
        return out;
    }

    /**
     * Tier IV on a placed throne (decision E7: the lingering hazards x1.5). A pattern's hole, warned its 40 ticks as at
     * every tier, stays open 180 ticks, not 120, and its edge burns a player beside it nine times, once a second, and no
     * tenth (KnightRealm.pulsedFor); the rift's line of holes stays open 180 ticks too. Then both close by themselves.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 320)
    public static void tierFourHolesStayOpenLonger(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_TIER_FOUR_HOLES);
        BlockPos hole = c.offset(-25, 0, 0);
        ServerPlayer edge = onThrone(h, c, -22.5, 0.5); // beside the hole, 2 from its middle: on its burning edge
        ServerPlayer p = onThrone(h, c, 0.5, 17.5);     // his rift's aim, past its line's end: no hole under the player
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.setAscensionTier(AscensionTier.IV);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, p);
        float[] onEdge = TrialArenaMechanicsTests.tracker(h, k, edge);
        int warned = 5 + FirstAscendant.REALM_SPREAD_TICKS; // his first tick sets the realm up; the spread done, with a margin
        h.runAfterDelay(warned, () -> {
            CoreTests.eq(h, 3, k.realmUp(), "the Void realm stands");
            CoreTests.eq(h, 180, k.holeOpenTicks(), "open 9 s at tier IV");
            k.openHoles(List.of(hole));
        });
        int opens = warned + VoidRealm.HOLE_WARNING; // in this tick's end, after the zones' own tick
        h.runAfterDelay(opens - 2, () -> h.assertFalse(open(level, hole), "still warned its 40 ticks, not open"));
        h.runAfterDelay(opens + 3, () -> h.assertTrue(open(level, hole), "the hole opened"));
        h.runAfterDelay(START, () -> k.forceAttack("void_rift", p));
        int impact = START + 1 + VoidRealm.RIFT_WINDUP; // his attack's tick 0 comes on START + 1
        // The rift's holes: its line from C south, at his target, as VoidRealm opens them (2 to 15 out).
        List<BlockPos> rift = VoidRealm.riftColumns(new FirstAscendant.Line(Vec3.atBottomCenterOf(c), new Vec3(0, 0, 1),
                VoidRealm.RIFT_LENGTH, VoidRealm.RIFT_HALF_WIDTH), c.getY());
        CoreTests.eq(h, (int) VoidRealm.RIFT_LENGTH - VoidRealm.RIFT_FIRST_HOLE, rift.size(), "a column for each block 2 to 15 out");
        h.runAfterDelay(impact + 3, () -> {
            for (BlockPos q : rift) h.assertTrue(open(level, q), "the rift's hole " + q.subtract(c) + " opened");
        });
        int closes = opens + 180;
        h.runAfterDelay(opens + VoidRealm.HOLE_OPEN + 5, () -> h.assertTrue(open(level, hole), "still open past tier I's 120 ticks"));
        h.runAfterDelay(closes - 3, () -> h.assertTrue(open(level, hole), "still open 180 ticks after it opened"));
        h.runAfterDelay(closes + 3, () -> {
            CoreTests.eq(h, 9, (int) onEdge[1], "nine pulses of the edge while it was open, one a second");
            AscendantKitTests.near(h, 9 * AscendantDamage.HOLE_EDGE * (float) k.damageFactor(), onEdge[0], "each the edge's 6 at his tier's damage");
        });
        h.runAfterDelay(closes + 5, () -> {
            h.assertFalse(open(level, hole), "closed again after its 180 ticks");
            CoreTests.eq(h, 9, (int) onEdge[1], "no tenth pulse once it closed");
        });
        int riftCloses = impact + 180;
        h.runAfterDelay(impact + VoidRealm.HOLE_OPEN + 5, () -> h.assertTrue(open(level, c.offset(0, 0, 8)), "the rift's holes still open past tier I's 120 ticks"));
        h.runAfterDelay(riftCloses - 3, () -> {
            for (BlockPos q : rift) h.assertTrue(open(level, q), "the rift's hole " + q.subtract(c) + " still open after 177 ticks");
        });
        h.runAfterDelay(riftCloses + 3, () -> {
            for (BlockPos q : rift) h.assertFalse(open(level, q), "the rift's hole " + q.subtract(c) + " closed after its 180 ticks");
            h.succeed();
        });
    }

    /**
     * Tier III's union on a placed throne (decision E4; spec §3.4: signature mechanics and arena changes stay in their own
     * phase). In the Stars realm Rift of the Void is his to draw, and it runs there as a move only: its line still caves in
     * on a player under it (a hazard, 20 at his tier), but no floor opens, neither over the star glass nor on what a hole
     * could take there (the arrival pad's bricks, the floor beyond the glass's 26 blocks), and no shadow follows it, nor
     * the shadow's line: the holes and the shadow are the Void realm's own. He stands 12 south of C, so his line runs over
     * the pad to 28 out.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 200)
    public static void theRiftInTheStarsRealmLeavesTheFloorWhole(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_TIER_RIFT_IN_STARS);
        ServerPlayer p = onThrone(h, c, 0.5, 16.5); // on his line, over the star glass
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.STARS);
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 12.5, 0, 0); // before his first tick; home stays C
        k.setAscensionTier(AscensionTier.III);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds his spot
        AscendantKitTests.target(h, k, p);
        BossAttack rift = k.attack("void_rift");
        h.assertTrue(rift.allowedIn(k.phaseFor(rift)), "at tier III the rift is his to draw in the Stars realm");
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        Map<BlockPos, BlockState> before = new HashMap<>();
        h.runAfterDelay(5 + FirstAscendant.REALM_SPREAD_TICKS, () -> { // the realm set up, its glass spread
            CoreTests.eq(h, FirstAscendant.STARS, k.realmUp(), "the Stars realm stands");
            h.assertTrue(level.getBlockState(c.offset(0, -1, 16)).is(StarsRealm.STAR_GLASS.getBlock()), "star glass under his line");
            h.assertTrue(level.getBlockState(c.offset(0, -1, 20)).is(ZenithBlocks.ZENITH_BRICKS.get()), "the arrival pad's bricks under it, a block a hole takes");
            h.assertTrue(FirstAscendant.zenithFloor(level.getBlockState(c.offset(0, -1, 27))), "the floor beyond the glass under it, a block a hole takes");
            before.putAll(floorBlocks(level, c, new BlockPos(-2, -ZenithArena.FLOOR_THICK, 10), new BlockPos(2, -1, 30)));
        });
        h.runAfterDelay(START, () -> k.forceAttack("void_rift", p));
        int impact = START + 1 + VoidRealm.RIFT_WINDUP; // his attack's tick 0 comes on START + 1
        h.runAfterDelay(impact + 3, () -> {
            CoreTests.eq(h, List.of(), changed(level, c, before), "no floor opened along the rift in the Stars realm");
            AscendantKitTests.near(h, AscendantDamage.RIFT * (float) k.damageFactor(), onP[0], "the line caves in on the player under it: the rift's hit stays");
        });
        h.runAfterDelay(impact + VoidRealm.SHADOW_DELAY - 1, () -> h.assertTrue(level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                z -> !z.isRemoved() && z.color() == (VoidRealm.SHADOW_COLOUR & 0xFFFFFF)).isEmpty(), "no shadow's warning outside the Void realm"));
        h.runAfterDelay(impact + VoidRealm.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, AscendantDamage.RIFT * (float) k.damageFactor(), onP[0], "no shadow struck again outside the Void realm");
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, "message.celestialascent.hint.void_shadow", true),
                    "no shadow's line outside the Void realm: no shadow comes, and the fight's line is not spent");
            CoreTests.eq(h, List.of(), changed(level, c, before), "the floor still whole");
            h.succeed();
        });
    }
}
