package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.ascendant.realm.EnderRealm;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** B3a Task 11: the Elements realm (spec §2.2 phase 1; decisions E7, E8), and its fix. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ElementsRealmTests {
    static final String ELEMENTS = "b3a_elements";
    private static final int START = AscendantKitTests.START;

    private static boolean lit(ServerLevel level, BlockPos c, Realm r) {
        BlockState s = level.getBlockState(c.offset(ZenithArena.lamp(r)));
        return s.hasProperty(ZenithLampBlock.LIT) && s.getValue(ZenithLampBlock.LIT);
    }

    private static boolean zenithFloor(BlockState s) {
        return s.is(ZenithBlocks.ZENITH_STONE.get()) || s.is(ZenithBlocks.ZENITH_SEAM_STONE.get());
    }

    /**
     * On a placed throne the four quarters within 26 turn to ice (south), prismarine (east), chiseled tuff bricks (north,
     * the storm's stone) and cracked blackstone (west), spreading out from C, complete after REALM_SPREAD_TICKS; the
     * Elements lamp lights; beyond 26 nothing changes, and the throne holds while C's own floor block is ice. At the stage
     * change all of it is restored at once, and after the TRANSITION the Ender lamp lights.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void quartersMadeAndRestored(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_ELEMENTS);
        BlockPos s = c.offset(0, -1, 14), e = c.offset(14, -1, 0), n = c.offset(0, -1, -14), w = c.offset(-14, -1, 0), out = c.offset(0, -1, 28);
        BlockPos edge = c.offset(0, -1, 26);
        BlockState[] before = {level.getBlockState(s), level.getBlockState(e), level.getBlockState(n), level.getBlockState(w), level.getBlockState(out)};
        h.assertTrue(zenithFloor(level.getBlockState(edge)), "the floor 26 south of C is Zenith floor: " + level.getBlockState(edge));
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        int risen = 5 + FirstAscendant.REALM_SPREAD_TICKS; // his first tick sets the realm up; the spread done, with a margin
        h.runAfterDelay(risen, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            h.assertTrue(level.getBlockState(s).is(Blocks.PACKED_ICE), "south: ice, not " + level.getBlockState(s));
            h.assertTrue(level.getBlockState(e).is(Blocks.PRISMARINE), "east: the tide's stone, not " + level.getBlockState(e));
            h.assertTrue(level.getBlockState(n).is(Blocks.CHISELED_TUFF_BRICKS), "north: storm stone, not " + level.getBlockState(n));
            h.assertTrue(level.getBlockState(w).is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), "west: magma cracks, not " + level.getBlockState(w));
            h.assertTrue(level.getBlockState(edge).is(Blocks.PACKED_ICE), "the edge at 26 too: the spread is complete, not " + level.getBlockState(edge));
            CoreTests.eq(h, before[4], level.getBlockState(out), "beyond 26 the floor stays");
            h.assertTrue(lit(level, c, Realm.ELEMENTS), "the Elements lamp is lit");
            h.assertTrue(level.getBlockState(c.below()).is(Blocks.PACKED_ICE), "C's own floor block is frost's quarter now");
            CoreTests.eq(h, c, k.throne(), "the throne holds for the whole realm, C's floor block reskinned");
            // Task 12: the fall rescue skips only blocks he raised; a reskinned floor block is still the arena's floor.
            CoreTests.eq(h, Vec3.atBottomCenterOf(c), ZenithArena.safeFloor(level, c), "the rescue still lands on C, its floor reskinned");
            k.setHealth(k.getMaxHealth() * 0.80f);
        });
        h.runAfterDelay(risen + 4, () -> {
            CoreTests.eq(h, 1, k.phase(), "stage 2 began");
            CoreTests.eq(h, -1, k.realmUp(), "torn down at the TRANSITION's start");
            CoreTests.eq(h, before[0], level.getBlockState(s), "south restored");
            CoreTests.eq(h, before[1], level.getBlockState(e), "east restored");
            CoreTests.eq(h, before[2], level.getBlockState(n), "north restored");
            CoreTests.eq(h, before[3], level.getBlockState(w), "west restored");
            h.assertFalse(lit(level, c, Realm.ELEMENTS), "the Elements lamp went dark");
        });
        h.runAfterDelay(risen + 4 + 80, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "after the TRANSITION the Ender realm stands");
            h.assertTrue(lit(level, c, Realm.ENDER), "the Ender lamp is lit");
            CoreTests.eq(h, c, k.throne(), "the Ender realm found the throne again at its setup");
            h.succeed();
        });
    }

    /**
     * Task 11 fix: the realm rises in rings. At the tick the realm is set up the rings round C stand and the edge does not;
     * half way through the spread the inner rings stand, the outer not yet. A stage change then tears the realm down at
     * once: the rings placed so far are restored, the rest never comes, and no edit of his is left behind.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void theRealmRisesInRingsAndAStageChangeStopsIt(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_SPREAD);
        BlockPos near = c.offset(0, -1, 3), far = c.offset(0, -1, 25);
        BlockState nearBefore = level.getBlockState(near), farBefore = level.getBlockState(far);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        long[] setUp = {-1};
        int half = FirstAscendant.REALM_SPREAD_TICKS / 2;
        h.onEachTick(() -> {
            long now = h.getTick();
            if (setUp[0] < 0) {
                if (k.realmUp() != 0) return;
                setUp[0] = now; // the realm stood up in this tick's AI step, its first rings with it
                h.assertTrue(level.getBlockState(c.below()).is(Blocks.PACKED_ICE), "the rings round C rise at once");
                CoreTests.eq(h, farBefore, level.getBlockState(far), "the edge does not rise at once");
            } else if (now == setUp[0] + half) {
                h.assertTrue(level.getBlockState(near).is(Blocks.PACKED_ICE), "half way: an inner ring stands, not " + level.getBlockState(near));
                CoreTests.eq(h, farBefore, level.getBlockState(far), "half way: the outer rings not yet");
                k.setHealth(k.getMaxHealth() * 0.80f); // the next stage: the realm torn down at the TRANSITION's start
            } else if (now == setUp[0] + FirstAscendant.REALM_SPREAD_TICKS + 8) {
                CoreTests.eq(h, 1, k.phase(), "stage 2 began");
                CoreTests.eq(h, -1, k.realmUp(), "the realm is torn down");
                CoreTests.eq(h, 0, k.arena().count(), "no edit of his left behind: the rest of the spread never came");
                CoreTests.eq(h, nearBefore, level.getBlockState(near), "the inner ring restored");
                CoreTests.eq(h, farBefore, level.getBlockState(far), "the outer ring never changed");
                h.succeed();
            }
        });
    }

    /**
     * The Task 11 fix review's carry-over (Task 12): a ring spread that starts away from C (Task 14's cracked ring, 20 to 26
     * out) rises from its inner edge over the whole REALM_SPREAD_TICKS. Its inner ring (20) is handed over at once, in the
     * call itself, and no other ring then; its outer edge (26) exactly REALM_SPREAD_TICKS later. On a throne in the Ender
     * realm, which leaves the floor its own; the spread here only hands the blocks to the test, which changes none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 100)
    public static void aRingSpreadRisesFromItsInnerEdge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_RING_SPREAD);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        Map<Integer, Long> firstAt = new TreeMap<>(); // ring -> the game time its first block came
        long[] called = {-1};
        int at = 5 + EnderRealm.ENDER_RISE_TICKS;
        h.runAfterDelay(at, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands");
            called[0] = level.getGameTime();
            k.spreadOverFloor(c, 20, 26, pos -> {
                int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
                firstAt.putIfAbsent((int) Math.sqrt(dx * dx + dz * dz), level.getGameTime());
            });
            CoreTests.eq(h, Set.of(20), firstAt.keySet(), "at once: the inner ring (20), and no other");
        });
        h.runAfterDelay(at + FirstAscendant.REALM_SPREAD_TICKS + 2, () -> {
            CoreTests.eq(h, List.of(20, 21, 22, 23, 24, 25, 26), List.copyOf(firstAt.keySet()), "every ring from 20 to 26 came");
            CoreTests.eq(h, called[0] + FirstAscendant.REALM_SPREAD_TICKS, firstAt.get(26), "the outer edge (26) after the whole spread");
            h.succeed();
        });
    }

    /** The blade's order and rhythm (decision E7): frost, tide, storm, magma, 240 ticks each, from frost at the setup. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS)
    public static void bladeTurnsEvery240Ticks(GameTestHelper h) {
        CoreTests.eq(h, 240, ElementsRealm.ELEMENT_TICKS, "12 seconds an element");
        CoreTests.eq(h, Element.FROST, ElementsRealm.elementAt(0), "frost first");
        CoreTests.eq(h, Element.FROST, ElementsRealm.elementAt(239), "frost for 240 ticks");
        CoreTests.eq(h, Element.TIDE, ElementsRealm.elementAt(240), "then tide");
        CoreTests.eq(h, Element.STORM, ElementsRealm.elementAt(480), "then storm");
        CoreTests.eq(h, Element.MAGMA, ElementsRealm.elementAt(720), "then magma");
        CoreTests.eq(h, Element.FROST, ElementsRealm.elementAt(960), "and round again");
        CoreTests.eq(h, Element.FROST, Element.quarter(0, 10), "south is frost's quarter");
        CoreTests.eq(h, Element.TIDE, Element.quarter(10, 0), "east is the tide's");
        CoreTests.eq(h, Element.STORM, Element.quarter(0, -10), "north is the storm's");
        CoreTests.eq(h, Element.MAGMA, Element.quarter(-10, 0), "west is magma's");
        h.succeed();
    }

    /**
     * Pure (Task 11 fix): no quarter block changes in place, so the restore at the realm's end always finds the block it put
     * there. None is weathering copper, none has a waxed form (vanilla's list and NeoForge's data map), and no tool's item
     * ability (an axe, a shovel, a hoe, shears, flint and steel, a brush) turns it into another block.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS)
    public static void noQuarterBlockChangesInPlace(GameTestHelper h) {
        for (Element el : Element.values()) assertNoChangeInPlace(h, el.floor(), el.toString());
        h.succeed();
    }

    /**
     * A block a boss places never changes in place (TrialEvents.editGuarded's rule): {@code s} is no weathering copper, has
     * no waxed form (vanilla's list and NeoForge's data map), and no tool's item ability (an axe, a shovel, a hoe, shears,
     * flint and steel, a brush) turns it into another block. Task 12's Ender blocks are held to it too.
     */
    static void assertNoChangeInPlace(GameTestHelper h, BlockState s, String what) {
        BlockPos at = h.absolutePos(new BlockPos(8, 1, 8));
        BlockHitResult top = new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false);
        List<ItemStack> tools = List.of(new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.NETHERITE_SHOVEL), new ItemStack(Items.NETHERITE_HOE),
                new ItemStack(Items.SHEARS), new ItemStack(Items.FLINT_AND_STEEL), new ItemStack(Items.BRUSH));
        h.assertFalse(s.getBlock() instanceof WeatheringCopper, what + ": " + s + " weathers");
        h.assertFalse(HoneycombItem.WAXABLES.get().containsKey(s.getBlock()), what + ": " + s + " takes wax (vanilla's list)");
        h.assertTrue(HoneycombItem.getWaxed(s).isEmpty(), what + ": " + s + " takes wax (the data map)");
        for (ItemStack tool : tools) {
            UseOnContext use = new UseOnContext(h.getLevel(), null, InteractionHand.MAIN_HAND, tool, top);
            for (ItemAbility a : ItemAbility.getActions()) {
                BlockState to = s.getToolModifiedState(use, a, true);
                h.assertTrue(to == null || to == s, what + ": " + tool.getItem() + " (" + a.name() + ") turns " + s + " into " + to);
            }
        }
    }

    /** Frost slows (Slowness II, 3 s: 60 ticks); tide throws the player back, away from him. */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void frostSlowsAndTideThrowsBack(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 60, ElementsRealm.FROST_TICKS, "frost's Slowness lasts 3 s");
            k.forceElement(Element.FROST);
            k.freshStrikes();
            h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, new HashSet<>()), "the frost hit lands");
            MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1 && slow.getDuration() <= 60 && slow.getDuration() > 50, "Slowness II for 3 s: " + slow);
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
     * Task 11 fix: a shield stops the riders with the hit (spec §2.2: every hit he lands carries the element, and a blocked
     * one has not landed). A player blocking with a raised shield, hit once in each element, still counts as struck for
     * the hit's pattern (CelestialBoss.strike), but is not slowed, not thrown (no push marked for their screen, nothing past
     * vanilla's push on a blocked hit, where the tide throws 1.8), the storm jumps from them to no teammate in reach, and no
     * magma patch burns under them (no pulse in 45 ticks, though a patch's pulses pass shields). The riposte's counter on
     * that blocker reaches the shield, and its knockback throws them no more than vanilla's push either.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void aShieldStopsTheRiders(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        ServerPlayer mate = AscendantKitTests.victim(h, new Vec3(10.5, 2, 10.5)); // 2 blocks from p: in the storm's reach
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] onMate = TrialArenaMechanicsTests.tracker(h, k, mate);
        double pushed = 0.55; // vanilla's push on a blocked hit is half a block a tick
        h.runAfterDelay(START, () -> {
            Bosses2Tests.raiseShield(h, p, k);
            for (Element el : Element.values()) {
                k.forceElement(el);
                k.freshStrikes();
                p.setDeltaMovement(Vec3.ZERO);
                p.hurtMarked = false;
                Set<UUID> pattern = new HashSet<>();
                h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, pattern) && pattern.contains(p.getUUID()), el + ": the blocked hit counts as struck");
                h.assertTrue(p.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null, el + ": no Slowness through the shield");
                h.assertFalse(p.hurtMarked, el + ": no push marked for the blocker's screen");
                Vec3 v = p.getDeltaMovement();
                h.assertTrue(v.horizontalDistance() < pushed, el + ": not thrown past vanilla's push on a blocked hit: " + v);
            }
            h.assertTrue(p.getOffhandItem().getDamageValue() > 0, "the shield took the hits");
        });
        int riposte = START + 50;
        int open = riposte + FirstAscendant.RIPOSTE_WINDUP + 2;
        int[] shield = {0};
        h.runAfterDelay(START + 45, () -> {
            AscendantKitTests.near(h, 0, onP[0], "the blocker took nothing: no magma patch burns under them");
            AscendantKitTests.near(h, 0, onMate[0], "no storm jumped from the blocker to the teammate 2 blocks off");
        });
        h.runAfterDelay(riposte, () -> {
            k.forceElement(Element.FROST);
            k.forceAttack("riposte_stance", p);
        });
        h.runAfterDelay(open, () -> {
            h.assertTrue(k.riposteOpen(), "the window is open");
            h.assertTrue(p.isBlocking(), "the shield is still raised");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(p.damageSources().playerAttack(p), 10), "the blocker's blow is refused, the blocker recorded");
            p.setDeltaMovement(Vec3.ZERO);
            shield[0] = p.getOffhandItem().getDamageValue();
        });
        h.runAfterDelay(riposte + FirstAscendant.RIPOSTE_WINDUP + FirstAscendant.RIPOSTE_WINDOW + 6, () -> {
            h.assertFalse(k.riposteOpen(), "the window closed with the counter");
            h.assertTrue(p.getOffhandItem().getDamageValue() > shield[0], "the counter reached the shield");
            AscendantKitTests.near(h, 0, onP[0], "the blocked counter took nothing");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.horizontalDistance() < pushed, "no counter knockback through the shield: " + v);
            h.assertTrue(p.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null, "nor the counter's frost");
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

    /**
     * Task 11 fix: the storm's reach is 6 blocks. With the only other player 7 blocks off, a storm hit jumps nowhere; moved
     * to 6 blocks off, the next attack's storm hit jumps to them.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void stormReachesSixBlocksNotSeven(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer a = AscendantKitTests.victim(h, AscendantKitTests.FRONT); // (8.5, 2, 10.5)
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(1.5, 2, 10.5)); // 7 blocks west of a
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> {
            k.forceElement(Element.STORM);
            k.freshStrikes();
            h.assertTrue(k.hit(a, AscendantDamage.VERDICT_SLAM, new HashSet<>()), "the storm hit on a lands");
        });
        h.runAfterDelay(START + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "a: the hit");
            AscendantKitTests.near(h, 0, onB[0], "b, 7 blocks off: beyond the storm's reach");
            b.moveTo(h.absoluteVec(new Vec3(2.5, 2, 10.5))); // 6 blocks off
        });
        h.runAfterDelay(START + 15, () -> { // a's damage immunity is over
            k.freshStrikes();
            h.assertTrue(k.hit(a, AscendantDamage.VERDICT_SLAM, new HashSet<>()), "the next attack's storm hit on a lands");
        });
        h.runAfterDelay(START + 18, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.VERDICT_SLAM, onA[0], "a: both hits");
            AscendantKitTests.near(h, AscendantDamage.stormJump(AscendantDamage.VERDICT_SLAM), onB[0], "b, 6 blocks off: in reach, the jump");
            h.succeed();
        });
    }

    /**
     * Magma: a burning 3 x 3 patch for 6 s on the one clock: 8 a pulse, one a second. A second magma hit, on a teammate a
     * block away 14 ticks later, lays a second patch over the first; p stands in both and still takes one pulse a second
     * (DotGate), not one per patch: the second patch's first pulse (at 34) comes 14 ticks after the first's (at 20), past
     * vanilla's damage immunity, so only the shared clock holds it back; the first patch's next (at 40) lands. In its 6 s
     * the first patch pulses six times at tier I (20 to 120, decision E5's one a second), and the second's last (at 134)
     * is held back too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 240)
    public static void magmaLeavesABurningPatch(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = AscendantKitTests.victim(h, new Vec3(5.5, 2, 4.5)); // its patch covers p too
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 120, k.magmaTicks(), "6 s at tier I");
            k.forceElement(Element.MAGMA);
            k.freshStrikes();
            h.assertTrue(k.hit(p, AscendantDamage.CROWN_1, new HashSet<>()), "the magma hit on p lands: a patch, pulsing at 20 and 40");
        });
        h.runAfterDelay(START + 14, () -> {
            k.freshStrikes();
            h.assertTrue(k.hit(q, AscendantDamage.CROWN_1, new HashSet<>()), "the magma hit on q lands: a second patch over p, pulsing at 34");
        });
        h.runAfterDelay(START + 37, () -> AscendantKitTests.near(h, AscendantDamage.CROWN_1 + AscendantDamage.MAGMA_PULSE, dealt[0],
                "the hit and the first patch's pulse at 20; the second patch's at 34 held back by the one clock"));
        h.runAfterDelay(START + 45, () -> AscendantKitTests.near(h, AscendantDamage.CROWN_1 + 2 * AscendantDamage.MAGMA_PULSE, dealt[0],
                "the hit and two pulses in 45 ticks: one clock for both patches"));
        int gate = AscendantDamage.DOT_GATE;
        h.runAfterDelay(START + 6 * gate + 5, () -> AscendantKitTests.near(h, AscendantDamage.CROWN_1 + 6 * AscendantDamage.MAGMA_PULSE, dealt[0],
                "the hit and six pulses in the patch's 6 s, the last at 120"));
        h.runAfterDelay(START + 7 * gate, () -> {
            AscendantKitTests.near(h, AscendantDamage.CROWN_1 + 6 * AscendantDamage.MAGMA_PULSE, dealt[0],
                    "no seventh: the first patch is out, the second's last pulse (at 134) held back by the one clock");
            h.succeed();
        });
    }

    /**
     * The realm's moves only in its phase. Fourfold Cascade is one pattern over its four circles, each circle's element the
     * rider of the hits it lands: p in circle 0 alone takes 24 once; m, in the lens where circles 0 and 2 overlap (struck
     * 16 ticks apart, past vanilla's damage immunity), takes 24 once over both; l, in the lens of circles 0 and 1, takes 24
     * once with circle 0's frost and never circle 1's tide (a rider comes with a hit, not with a circle); t in circle 1
     * alone is thrown out of that circle by its tide (a cascade circle is a hazard: its push is its own, not one away from
     * him). Every circle's warning, drawn in its element's colour as the attack starts, stands, filling, on the tick
     * before its circle strikes. Elemental Wave hits in its cone (26): p, m and l, not t.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void cascadeAndWaveHitOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        for (String id : ElementsRealm.ELEMENTS_MOVES) {
            h.assertTrue(k.attack(id).allowedIn(0), id + " in the Elements realm");
            for (int p = 1; p <= 4; p++) h.assertFalse(k.attack(id).allowedIn(p), id + " only there, not in phase " + p);
        }
        // He faces north from (8.5, 12.5): circle 0 on p, circle 1 five blocks west of it, 2 back by him, 3 five blocks east.
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer m = AscendantKitTests.victim(h, new Vec3(8.5, 2, 9.0)); // 2.5 from circle 0's centre and from circle 2's
        ServerPlayer l = AscendantKitTests.victim(h, new Vec3(6.0, 2, 6.5)); // 2.5 from circle 0's centre and from circle 1's
        ServerPlayer t = AscendantKitTests.victim(h, new Vec3(1.0, 2, 6.5)); // 2.5 from circle 1's centre, 7.5 from circle 0's
        AscendantKitTests.target(h, k, p);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] onM = TrialArenaMechanicsTests.tracker(h, k, m);
        float[] onL = TrialArenaMechanicsTests.tracker(h, k, l);
        float[] onT = TrialArenaMechanicsTests.tracker(h, k, t);
        h.runAfterDelay(START, () -> k.forceAttack("elemental_cascade", p));
        // Forced at START, his attack's tick 0 comes on START + 1: circle n strikes on START + 1 + CASCADE_WINDUP + n x CASCADE_EVERY.
        Vec3[] centres = {new Vec3(8.5, 2, 6.5), new Vec3(3.5, 2, 6.5), new Vec3(8.5, 2, 11.5), new Vec3(13.5, 2, 6.5)};
        for (int n = 0; n < 4; n++) {
            int circle = n;
            h.runAfterDelay(START + ElementsRealm.CASCADE_WINDUP + n * ElementsRealm.CASCADE_EVERY, () -> AscendantKitTests.standsOnTheHit(h,
                    h.absoluteVec(centres[circle]), Element.values()[circle].colour, "circle " + circle + "'s warning"));
        }
        h.runAfterDelay(START + ElementsRealm.CASCADE_WINDUP + ElementsRealm.CASCADE_EVERY + 4, () -> { // circles 0 and 1 have struck
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onP[0], "p in circle 0: once");
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onL[0], "l in the lens of circles 0 and 1: once over both");
            h.assertTrue(l.getEffect(MobEffects.MOVEMENT_SLOWDOWN) != null, "l carries circle 0's frost");
            Vec3 vl = l.getDeltaMovement();
            h.assertTrue(vl.horizontalDistance() < 0.5, "and not circle 1's tide, which did not strike l again: " + vl);
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onT[0], "t in circle 1 alone: once");
            Vec3 vt = t.getDeltaMovement();
            // Circle 1's centre is 2.5 east of t and he is south-east of it: its tide throws t out of the circle, due west.
            h.assertTrue(vt.x < -0.5 && Math.abs(vt.z) < 0.05, "t thrown out of circle 1 by its tide, not away from him: " + vt);
            h.assertTrue(t.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null, "t: no frost, circle 0 never struck it");
        });
        h.runAfterDelay(START + 75, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onP[0], "one circle, once");
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onM[0], "m in the lens of circles 0 and 2: once over both");
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onL[0], "l: still once after all four circles");
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onT[0], "t: still once after all four circles");
            k.forceAttack("elemental_wave", p);
        });
        h.runAfterDelay(START + 130, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE + AscendantDamage.WAVE, onP[0], "and the wave");
            AscendantKitTests.near(h, AscendantDamage.CASCADE + AscendantDamage.WAVE, onM[0], "m in the wave's cone too");
            AscendantKitTests.near(h, AscendantDamage.CASCADE + AscendantDamage.WAVE, onL[0], "l in the wave's cone too");
            AscendantKitTests.near(h, AscendantDamage.CASCADE, onT[0], "t outside the wave's cone");
            h.succeed();
        });
    }

    /**
     * Task 11 fix: the blade's hint comes with its element's change (decision E7, every 240 ticks), once the test lets his
     * realm go. Held (the kit's knights, FirstAscendant.quiet) no hint comes and the clock stands still, the blade frost;
     * let go 3 ticks before the change to tide, the hint for tide reaches a player near on the action bar at the change,
     * and not before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 100)
    public static void theBladesHintComesWithTheChange(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        String frost = "message.celestialascent.hint.blade_frost", tide = "message.celestialascent.hint.blade_tide";
        long before = ElementsRealm.ELEMENT_TICKS - 3;
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            h.assertFalse(ZenithTestKit.receivedOnActionBar(p, frost), "held: no hint at the realm's setup");
            k.realmClock(before);
        });
        h.runAfterDelay(8, () -> {
            CoreTests.eq(h, before, k.realmTicks(), "held: the realm's clock stands still");
            CoreTests.eq(h, Element.FROST, k.element(), "and the blade stays frost");
            k.quiet(false); // its clock runs on: 238, 239, then the change at 240
        });
        h.runAfterDelay(10, () -> h.assertFalse(ZenithTestKit.receivedOnActionBar(p, tide), "no hint before the change"));
        h.runAfterDelay(12, () -> {
            h.assertTrue(ZenithTestKit.receivedOnActionBar(p, tide), "the hint for tide at the change");
            CoreTests.eq(h, Element.TIDE, k.element(), "the blade is tide now");
            k.quiet(true);
            h.succeed();
        });
    }

    /**
     * Task 11 fix (the framework, TrialEvents): a boss's block is never changed in place by a player who is not creative.
     * Through the real use (ServerPlayerGameMode.useItemOn) an axe leaves his oxidized copper edit as it is, while it
     * scrapes the same block the test put down; honeycomb leaves the edit unwaxed and is kept, while it waxes the other.
     * The tool's event is refused when only asked (simulated) too; for a creative player it is not.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 100)
    public static void noPlayerChangesABossEditInPlace(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        BlockPos edit = h.absolutePos(new BlockPos(6, 2, 4)), plain = h.absolutePos(new BlockPos(10, 2, 4));
        h.runAfterDelay(5, () -> {
            h.assertTrue(k.arena().set(edit, Blocks.OXIDIZED_COPPER.defaultBlockState()), "his edit: oxidized copper");
            h.setBlock(new BlockPos(10, 2, 4), Blocks.OXIDIZED_COPPER);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            use(p, edit);
            h.assertTrue(level.getBlockState(edit).is(Blocks.OXIDIZED_COPPER), "the axe does not scrape his edit: " + level.getBlockState(edit));
            use(p, plain);
            h.assertTrue(level.getBlockState(plain).is(Blocks.WEATHERED_COPPER), "the axe scrapes the block no boss placed: " + level.getBlockState(plain));
            UseOnContext ask = new UseOnContext(p, InteractionHand.MAIN_HAND, top(edit));
            h.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.BlockToolModificationEvent(level.getBlockState(edit), ask, ItemAbilities.AXE_SCRAPE, true))
                    .isCanceled(), "asked only (simulated), the scrape is refused too");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB, 2));
            use(p, edit);
            h.assertTrue(level.getBlockState(edit).is(Blocks.OXIDIZED_COPPER), "honeycomb does not wax his edit: " + level.getBlockState(edit));
            CoreTests.eq(h, 2, p.getMainHandItem().getCount(), "the honeycomb is kept");
            use(p, plain);
            h.assertTrue(level.getBlockState(plain).is(Blocks.WAXED_WEATHERED_COPPER), "honeycomb waxes the other: " + level.getBlockState(plain));
            CoreTests.eq(h, 1, k.arena().count(), "his edit is still recorded: restored when he goes");
            p.setGameMode(GameType.CREATIVE);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            UseOnContext creative = new UseOnContext(p, InteractionHand.MAIN_HAND, top(edit));
            h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BlockToolModificationEvent(level.getBlockState(edit), creative, ItemAbilities.AXE_SCRAPE, true))
                    .isCanceled(), "a creative player's scrape is not refused");
            h.succeed();
        });
    }

    /** A click on the top of the block at {@code pos}. */
    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
    }

    /** The player's right click with their main hand's item on the top of the block at {@code pos}, as the server takes it. */
    private static void use(ServerPlayer p, BlockPos pos) {
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, top(pos));
    }

    /**
     * Task 11 fix: the realm's floor and its lit lamp are fixed edits (ArenaEdits.fixed). In a running Zenith arena a
     * survival player breaks neither (no target of the fight), nor the arena's own floor beyond the quarters (the
     * no-building rule); a block of his with a rod's tag (Task 12's end rods, made by hand here) is let through, as
     * decision D9's final fix lets a player break the bosses' rods and crystals. A creative player may break the floor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 200)
    public static void theRealmsFloorAndLampAreFixedHisRodsAreNot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_FIXED);
        TrialTimings noKnight = new TrialTimings(1000, 10, 20, TrialTimings.ZENITH_FAST.giveUpWindow()); // the flow brings none
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_REALM_FIXED, altar, AscensionTier.I, noKnight, List.of(), p);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        BlockPos quarter = c.offset(0, -1, 14), lamp = c.offset(ZenithArena.lamp(Realm.ELEMENTS)), ground = c.offset(19, -1, 19), rod = c.offset(6, 0, 6);
        h.runAfterDelay(5 + FirstAscendant.REALM_SPREAD_TICKS, () -> {
            h.assertTrue(TrialRuns.get(level.getServer()).arenaAt(level, c) && run.isActive(p.getUUID()), "the arena runs, the player in it");
            h.assertTrue(level.getBlockState(quarter).is(Blocks.PACKED_ICE) && lit(level, c, Realm.ELEMENTS), "the quarters stand, the lamp is lit");
            h.assertTrue(ArenaEdits.isFixed(k.arena().standingTag(quarter)) && ArenaEdits.isFixed(k.arena().standingTag(lamp)),
                    "both are fixed edits: " + k.arena().standingTag(quarter) + ", " + k.arena().standingTag(lamp));
            h.assertFalse(p.gameMode.destroyBlock(quarter), "the survival player breaks no quarter block");
            h.assertFalse(p.gameMode.destroyBlock(lamp), "nor the lit lamp");
            h.assertTrue(level.getBlockState(quarter).is(Blocks.PACKED_ICE) && lit(level, c, Realm.ELEMENTS), "both still stand");
            h.assertTrue(zenithFloor(level.getBlockState(ground)), "the arena's own floor beyond 26: " + level.getBlockState(ground));
            h.assertFalse(p.gameMode.destroyBlock(ground), "nor the arena's own floor (the no-building rule)");
            h.assertTrue(k.arena().set(rod, Blocks.END_ROD.defaultBlockState(), FirstAscendant.rodTag(0), ArenaEditData.FOREVER), "a rod of his, by hand");
            h.assertFalse(ArenaEdits.isFixed(k.arena().standingTag(rod)), "a rod's tag is not fixed");
            h.assertTrue(p.gameMode.destroyBlock(rod), "the survival player breaks his rod: let through");
            h.assertTrue(level.getBlockState(rod).isAir(), "the rod is gone");
            p.setGameMode(GameType.CREATIVE);
            h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, quarter, level.getBlockState(quarter), p)).isCanceled(),
                    "a creative player may break a quarter block");
            h.succeed();
        });
    }

    /**
     * The element's dust runs along his blade, off his chest: every point of the blade, from its root to its point, lies at
     * least 0.7 to his right and lower than his chest, and none comes within 0.9 of his chest star (0.3 ahead of him, 1.94
     * up), whichever way he faces. Facing south (yaw 0) his right is the west and the point lies behind him, near the
     * floor (as his rest grip holds it in the game: his sword on the west side); facing west (yaw 90) his right is the
     * north and the point lies east of him.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS)
    public static void theDustRunsAlongHisBladeOffHisChest(GameTestHelper h) {
        Vec3 feet = new Vec3(100.5, 64, -20.5);
        for (float yaw : new float[]{0, 90, 180, -90, 37}) {
            double rad = Math.toRadians(yaw);
            Vec3 right = new Vec3(-Math.cos(rad), 0, -Math.sin(rad)), ahead = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
            Vec3 chest = feet.add(ahead.scale(0.3)).add(0, 1.94, 0);
            for (int i = 0; i <= 10; i++) {
                Vec3 at = ElementsRealm.bladeAt(feet, yaw, i / 10.0);
                String where = "yaw " + yaw + ", " + i / 10.0 + " of the blade: " + at.subtract(feet);
                h.assertTrue(at.subtract(feet).dot(right) >= 0.7, "on his right, " + where);
                h.assertTrue(at.y - feet.y <= 1.1, "below his chest, " + where);
                h.assertTrue(at.distanceTo(chest) >= 0.9, "off his chest star, " + where);
            }
        }
        Vec3 south = ElementsRealm.bladeAt(feet, 0, 1).subtract(feet), west = ElementsRealm.bladeAt(feet, 90, 1).subtract(feet);
        h.assertTrue(south.x < -1.5 && south.z < -0.5 && south.y < 0.3, "facing south: the point west of him, behind him, near the floor: " + south);
        h.assertTrue(west.z < -1.5 && west.x > 0.5 && west.y < 0.3, "facing west: the point north of him, behind him (east): " + west);
        h.succeed();
    }

    /**
     * The realm's tick sends the element's dust along his blade, as a player near sees it (the particle packets): every
     * mote of an element's colour within 3 blocks of him lies on his blade's line, whichever way he faces (at its height
     * between the root's and the point's, at the blade's distance from his feet there), some two every 5 ticks while he is
     * free. None while an attack of his runs (a Crown Strike, forced), none while he reels from a stagger, and again once
     * he is free. The chest puff of old (0.8 before him, 1.8 up) lies on no point of the blade. A look counts as "in the
     * attack" or "in the stagger" when the two looks before found him so: his realm's tick comes first in his step, before
     * the attack ends or the stagger begins, and a step's packets may reach the player only at the next look (the server
     * flushes them as its tick ends). Rooted and on the floor, he stands where his dust is measured from.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ELEMENTS, timeoutTicks = 300)
    public static void theDustFliesOnlyWhileHeIsFree(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 12), 0); // on the floor: in it he would sink
        // Rooted, so his dust is measured from where he stood as it flew: he would walk after his target.
        k.getAttribute(Attributes.MOVEMENT_SPEED).addTransientModifier(new AttributeModifier(
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "test_rooted"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5)); // 7.5 before him: out of his reach, in the dust's
        AscendantKitTests.target(h, k, p); // a forced attack without a target would end at once
        EmbeddedChannel channel = (EmbeddedChannel) p.connection.getConnection().channel();
        int[] step = {-1}, looks = {0}, motes = {0}, waited = {0};
        boolean[] was = {false, false}; // the last look, and the one before, found him in the attack (step 1) or the stagger (step 2)
        Vec3[] stood = {null};
        h.onEachTick(() -> {
            if (step[0] == 4) return;
            List<Vec3> seen = dustNear(channel, k);
            switch (step[0]) {
                case -1 -> { // his first tick set the realm up, held (no echoes); now its tick runs
                    if (k.realmUp() != 0) return;
                    k.quiet(false);
                    stood[0] = k.position();
                    step[0] = 0;
                }
                case 0, 3 -> {
                    if (step[0] == 3 && looks[0] == 0) stood[0] = k.position();
                    h.assertTrue(k.position().distanceTo(stood[0]) < 1e-6, "he stands where he stood: " + h.relativeVec(k.position()));
                    onTheBlade(h, k, seen, step[0] == 0 ? "free" : "free again");
                    motes[0] += seen.size();
                    if (++looks[0] < 20) return;
                    h.assertTrue(motes[0] >= 6, "the dust flies while he is free, two motes every 5 ticks: " + motes[0] + " in 20 ticks");
                    if (step[0] == 3) {
                        step[0] = 4;
                        h.succeed();
                        return;
                    }
                    k.forceAttack("crown_combo", p);
                    was[0] = true;
                    was[1] = false;
                    looks[0] = 0;
                    step[0] = 1;
                }
                case 1 -> {
                    if (was[0] && was[1]) h.assertTrue(seen.isEmpty(), "no dust while his Crown Strike runs: " + seen);
                    boolean now = k.currentAttack() != null;
                    was[1] = was[0];
                    was[0] = now;
                    if (now) {
                        looks[0]++;
                        return;
                    }
                    h.assertTrue(looks[0] >= FirstAscendant.CROWN_WINDUP, "the Crown Strike ran: " + looks[0] + " looks");
                    k.addPoise(CelestialBoss.POISE_SHARE * 2);
                    looks[0] = 0;
                    step[0] = 2;
                }
                case 2 -> {
                    if (was[0] && was[1]) h.assertTrue(seen.isEmpty(), "no dust while he reels from the stagger: " + seen);
                    boolean now = k.isStaggered(), over = !now && was[0];
                    was[1] = was[0];
                    was[0] = now;
                    if (now) {
                        looks[0]++;
                        return;
                    }
                    if (!over) { // his next step staggers him (his realm's tick still free before it)
                        if (++waited[0] > 5) h.fail("the poise broken did not stagger him");
                        return;
                    }
                    h.assertTrue(looks[0] >= CelestialBoss.STAGGER_TICKS / 2, "the stagger ran: " + looks[0] + " looks");
                    was[0] = was[1] = false;
                    looks[0] = 0;
                    motes[0] = 0;
                    step[0] = 3;
                }
                default -> { }
            }
        });
    }

    /**
     * The dust of an element's colour the player was sent since the last look, within 3 blocks of the knight (other tests'
     * knights are farther): where each mote came from. Everything else the player was sent goes.
     */
    private static List<Vec3> dustNear(EmbeddedChannel channel, FirstAscendant k) {
        List<Vec3> out = new ArrayList<>();
        for (Object o; (o = channel.readOutbound()) != null; ) {
            if (!(o instanceof ClientboundLevelParticlesPacket packet) || !(packet.getParticle() instanceof DustParticleOptions dust)) continue;
            if (Math.hypot(packet.getX() - k.getX(), packet.getZ() - k.getZ()) > 3 || Math.abs(packet.getY() - k.getY()) > 3) continue;
            for (Element el : Element.values()) {
                Vector3f c = dust.getColor();
                if (Math.abs(c.x() - ((el.colour >> 16) & 255) / 255f) < 1e-3 && Math.abs(c.y() - ((el.colour >> 8) & 255) / 255f) < 1e-3
                        && Math.abs(c.z() - (el.colour & 255) / 255f) < 1e-3) {
                    out.add(new Vec3(packet.getX(), packet.getY(), packet.getZ()));
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Fails unless every mote lies on his blade's line ({@link ElementsRealm#bladeAt}) for some way he faces: its height over
     * his feet between the point's and the root's, and its distance from his feet (flat) the blade's at that height.
     */
    private static void onTheBlade(GameTestHelper h, FirstAscendant k, List<Vec3> motes, String when) {
        Vec3 root = ElementsRealm.BLADE_ROOT, point = ElementsRealm.BLADE_POINT;
        for (Vec3 q : motes) {
            Vec3 rel = q.subtract(k.position());
            double f = (root.y - rel.y) / (root.y - point.y);
            Vec3 b = root.lerp(point, f);
            boolean on = f >= -1e-3 && f <= 1 + 1e-3 && Math.abs(Math.hypot(rel.x, rel.z) - Math.hypot(b.x, b.z)) <= 1e-3;
            h.assertTrue(on, when + ": a mote off his blade, at " + rel + " from his feet");
        }
    }
}
