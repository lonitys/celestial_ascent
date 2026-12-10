package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.FirstAscendant.Element;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;

/** B3a Task 11: the Elements realm (spec §2.2 phase 1; decisions E7, E8). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ElementsRealmTests {
    static final String ELEMENTS = "b3a_elements";
    private static final int START = AscendantKitTests.START;

    private static boolean lit(ServerLevel level, BlockPos c, Realm r) {
        BlockState s = level.getBlockState(c.offset(ZenithArena.lamp(r)));
        return s.hasProperty(ZenithLampBlock.LIT) && s.getValue(ZenithLampBlock.LIT);
    }

    /**
     * On a placed throne the four quarters within 26 turn to ice (south), prismarine (east), oxidized copper (north) and
     * cracked blackstone (west), the Elements lamp lights; beyond 26 nothing changes, and the throne holds while C's own
     * floor block is ice. At the stage change all of it is restored at once, and after the TRANSITION the Ender lamp lights.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void quartersMadeAndRestored(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_ELEMENTS);
        BlockPos s = c.offset(0, -1, 14), e = c.offset(14, -1, 0), n = c.offset(0, -1, -14), w = c.offset(-14, -1, 0), out = c.offset(0, -1, 28);
        BlockState[] before = {level.getBlockState(s), level.getBlockState(e), level.getBlockState(n), level.getBlockState(w), level.getBlockState(out)};
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            h.assertTrue(level.getBlockState(s).is(Blocks.PACKED_ICE), "south: ice, not " + level.getBlockState(s));
            h.assertTrue(level.getBlockState(e).is(Blocks.PRISMARINE), "east: the tide's stone, not " + level.getBlockState(e));
            h.assertTrue(level.getBlockState(n).is(Blocks.OXIDIZED_COPPER), "north: storm stone, not " + level.getBlockState(n));
            h.assertTrue(level.getBlockState(w).is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), "west: magma cracks, not " + level.getBlockState(w));
            CoreTests.eq(h, before[4], level.getBlockState(out), "beyond 26 the floor stays");
            h.assertTrue(lit(level, c, Realm.ELEMENTS), "the Elements lamp is lit");
            h.assertTrue(level.getBlockState(c.below()).is(Blocks.PACKED_ICE), "C's own floor block is frost's quarter now");
            CoreTests.eq(h, c, k.throne(), "the throne holds for the whole realm, C's floor block reskinned");
            k.setHealth(k.getMaxHealth() * 0.80f);
        });
        h.runAfterDelay(9, () -> {
            CoreTests.eq(h, 1, k.phase(), "stage 2 began");
            CoreTests.eq(h, -1, k.realmUp(), "torn down at the TRANSITION's start");
            CoreTests.eq(h, before[0], level.getBlockState(s), "south restored");
            CoreTests.eq(h, before[1], level.getBlockState(e), "east restored");
            CoreTests.eq(h, before[2], level.getBlockState(n), "north restored");
            CoreTests.eq(h, before[3], level.getBlockState(w), "west restored");
            h.assertFalse(lit(level, c, Realm.ELEMENTS), "the Elements lamp went dark");
        });
        h.runAfterDelay(9 + 80, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "after the TRANSITION the Ender realm stands");
            h.assertTrue(lit(level, c, Realm.ENDER), "the Ender lamp is lit");
            CoreTests.eq(h, c, k.throne(), "the Ender realm found the throne again at its setup");
            h.succeed();
        });
    }

    /** The blade's order and rhythm (decision E7): frost, tide, storm, magma, 240 ticks each, from frost at the setup. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS)
    public static void bladeTurnsEvery240Ticks(GameTestHelper h) {
        CoreTests.eq(h, 240, FirstAscendant.ELEMENT_TICKS, "12 seconds an element");
        CoreTests.eq(h, Element.FROST, FirstAscendant.elementAt(0), "frost first");
        CoreTests.eq(h, Element.FROST, FirstAscendant.elementAt(239), "frost for 240 ticks");
        CoreTests.eq(h, Element.TIDE, FirstAscendant.elementAt(240), "then tide");
        CoreTests.eq(h, Element.STORM, FirstAscendant.elementAt(480), "then storm");
        CoreTests.eq(h, Element.MAGMA, FirstAscendant.elementAt(720), "then magma");
        CoreTests.eq(h, Element.FROST, FirstAscendant.elementAt(960), "and round again");
        CoreTests.eq(h, Element.FROST, Element.quarter(0, 10), "south is frost's quarter");
        CoreTests.eq(h, Element.TIDE, Element.quarter(10, 0), "east is the tide's");
        CoreTests.eq(h, Element.STORM, Element.quarter(0, -10), "north is the storm's");
        CoreTests.eq(h, Element.MAGMA, Element.quarter(-10, 0), "west is magma's");
        h.succeed();
    }

    /** Frost slows (Slowness II, 3 s); tide throws the player back, away from him. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void frostSlowsAndTideThrowsBack(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        h.runAfterDelay(START, () -> {
            k.forceElement(Element.FROST);
            k.freshStrikes();
            h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, new HashSet<>()), "the frost hit lands");
            MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1 && slow.getDuration() <= FirstAscendant.FROST_TICKS, "Slowness II for 3 s: " + slow);
        });
        h.runAfterDelay(START + 25, () -> {
            p.removeAllEffects();
            p.setDeltaMovement(Vec3.ZERO);
            k.forceElement(Element.TIDE);
            k.freshStrikes();
            h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, new HashSet<>()), "the tide hit lands");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.horizontalDistance() > 0.5, "thrown back hard: " + v);
            h.assertTrue(v.z < 0, "away from him (he stands south of the player): " + v);
            h.assertTrue(p.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null, "tide does not slow");
            h.succeed();
        });
    }

    /**
     * Storm: the hit jumps once per attack to the nearest other player within 6 blocks at half damage (never under 11),
     * never to one the attack already hit; a farther player gets nothing. A later hit of the same attack does not jump
     * again, even with a player it has not hit beside its victim (d, 2 blocks from c).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void stormJumpsToTheNearestOtherPlayerOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer a = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(10.5, 2, 10.5));
        ServerPlayer c = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer d = AscendantKitTests.victim(h, new Vec3(6.5, 2, 6.5));
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float[] onC = TrialArenaMechanicsTests.tracker(h, k, c);
        float[] onD = TrialArenaMechanicsTests.tracker(h, k, d);
        h.runAfterDelay(START, () -> {
            k.forceElement(Element.STORM);
            k.freshStrikes();
            k.hit(a, AscendantDamage.VERDICT_SLAM, new HashSet<>());
        });
        h.runAfterDelay(START + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "a: the hit");
            AscendantKitTests.near(h, AscendantDamage.stormJump(AscendantDamage.VERDICT_SLAM), onB[0], "b, 2 blocks off: the jump at half");
            AscendantKitTests.near(h, 0, onC[0], "c, 4 blocks off: no second jump target");
            AscendantKitTests.near(h, 0, onD[0], "d, 4.5 blocks off: no second jump target");
            k.hit(c, AscendantDamage.CROWN_2, new HashSet<>()); // the same attack run: its jump is spent
        });
        h.runAfterDelay(START + 6, () -> {
            AscendantKitTests.near(h, AscendantDamage.CROWN_2, onC[0], "c: only its own hit");
            AscendantKitTests.near(h, 0, onD[0], "d, 2 blocks from c: no second jump in the same attack");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "a: no jump back");
            AscendantKitTests.near(h, AscendantDamage.stormJump(AscendantDamage.VERDICT_SLAM), onB[0], "b: one jump an attack");
            h.succeed();
        });
    }

    /** Magma: a burning 3 x 3 patch for 6 s on the one clock: 8 a pulse, one a second. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void magmaLeavesABurningPatch(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 120, k.magmaTicks(), "6 s at tier I");
            k.forceElement(Element.MAGMA);
            k.freshStrikes();
            k.hit(p, AscendantDamage.CROWN_1, new HashSet<>());
        });
        h.runAfterDelay(START + 45, () -> {
            AscendantKitTests.near(h, AscendantDamage.CROWN_1 + 2 * AscendantDamage.MAGMA_PULSE, dealt[0], "the hit and two pulses in 45 ticks");
            h.succeed();
        });
    }

    /**
     * The realm's moves only in its phase; Fourfold Cascade hits a player in one of its four circles once (24) and Elemental
     * Wave in its cone (26).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void cascadeAndWaveHitOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        for (String id : FirstAscendant.ELEMENTS_MOVES) {
            h.assertTrue(k.attack(id).allowedIn(0), id + " in the Elements realm");
            for (int p = 1; p <= 4; p++) h.assertFalse(k.attack(id).allowedIn(p), id + " only there, not in phase " + p);
        }
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("elemental_cascade", p));
        h.runAfterDelay(START + 75, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE, dealt[0], "one circle, once");
            k.forceAttack("elemental_wave", p);
        });
        h.runAfterDelay(START + 130, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE + AscendantDamage.WAVE, dealt[0], "and the wave");
            h.succeed();
        });
    }
}
