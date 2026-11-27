package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.BrineCrawler;
import com.celestialascent.titans.TideBubble;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The Tide Titan on the 2.0 framework: every attack runs to its end on a real titan and lands on a survival player in
 * its zone, holding still through its recovery; the combo; the lunge, the bubble, the undertow and the tsunami's jump;
 * the tide (water only into air, held in by its reef wall, gone with a gap in the wall, raised at the stage changes,
 * drained on time also after a reload, its stand-in without arena edits); the hiding answer; the Brine Crawler; and a
 * real fight whose arena is restored.
 *
 * <p>As in {@link FrostTitanTests}: the titan stands in the test floor (stone at y 1) or on it (y 2, without AI until
 * the forced attack, when the attack moves it); players stand on it at y 2; each titan's only target is its test's
 * player; attacks start at {@link #START}, once survival test players can be hurt. The tide reaches past the floor, so
 * every test that raises it has a batch of its own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TideTitanTests {
    private TideTitanTests() {}

    private static final String ATTACKS = "tide_attacks", MECHANICS = "tide_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11), TITAN_ON = new BlockPos(8, 2, 11);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);

    // ------------------------------------------------------------------ helpers

    /** A Tide Titan in {@code phase} (loaded so, without a stage change: no transition, no tide, no minions), no intro. */
    static TideTitan titan(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = Titans.TIDE_TITAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    private static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    private static void target(GameTestHelper h, TideTitan[] holder, ServerPlayer p) {
        AiRuleTests.pin(holder[0], p);
        holder[0].setTarget(p);
        h.onEachTick(() -> {
            if (holder[0].isAlive()) holder[0].setTarget(p);
        });
    }

    private static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    private static ServerPlayer flyer(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        CoreTests.clearWeather(h.getLevel());
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The blocks of the test's area and 4 blocks round it, helper y 0 to 5, by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = -4; x < 20; x++) {
            for (int z = -4; z < 20; z++) {
                for (int y = 0; y <= 5; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    out.put(p, h.getLevel().getBlockState(p));
                }
            }
        }
        return out;
    }

    private static List<String> changes(GameTestHelper h, Map<BlockPos, BlockState> before) {
        List<String> out = new ArrayList<>();
        before.forEach((p, s) -> {
            BlockState now = h.getLevel().getBlockState(p);
            if (now != s && out.size() < 8) out.add(p + ": " + s + " -> " + now);
        });
        return out;
    }

    /** Water (sources and flowing) in the test's area and 12 blocks round it, helper y -4 to 6. */
    private static List<BlockPos> water(GameTestHelper h, boolean flowingOnly) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -12; x < 28; x++) {
            for (int z = -12; z < 28; z++) {
                for (int y = -4; y <= 6; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    var f = h.getLevel().getFluidState(p);
                    if (!f.isEmpty() && (!flowingOnly || !f.isSource())) out.add(p);
                }
            }
        }
        return out;
    }

    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20), z -> z.isSteady() && z.shape() == shape);
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a titan in {@code phase} standing on the floor at {@code titanOn} (without AI until then),
     * its target at {@code playerAt}, and runs it to its end: the titan is alive, a damaging attack has hurt the
     * player, and through its whole RECOVERY the titan held still, kept the attack and dealt no ultimate damage.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt, boolean flying,
                                   boolean damages, BiConsumer<TideTitan, ServerPlayer> after) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        TideTitan boss = titan(h, titanOn, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the titan has " + id);
        List<String> problems = new ArrayList<>();
        Vec3[] still = {null};
        int[] recovery = {0};
        boolean[] running = {false};
        h.onEachTick(() -> {
            if (!running[0]) return;
            if (boss.currentAttack() != a) {
                if (recovery[0] > 0) running[0] = false;
                return;
            }
            if (!boss.inRecovery()) return;
            recovery[0]++;
            if (still[0] == null) still[0] = boss.position();
            else if (boss.position().distanceTo(still[0]) > 1e-4) problems.add("moved in its recovery at " + h.getTick() + ": " + boss.position());
            if (boss.dealingUltimate()) problems.add("ultimate damage in its recovery at " + h.getTick());
        });
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
            running[0] = true;
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            h.assertTrue(boss.isAlive(), id + ": the titan survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void tridentThrowRuns(GameTestHelper h) {
        attackRuns(h, "trident_throw", 0, TITAN_ON, MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void tidalWaveRuns(GameTestHelper h) {
        attackRuns(h, "tidal_wave", 0, TITAN_ON, FAR, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void whirlpoolRuns(GameTestHelper h) {
        attackRuns(h, "whirlpool", 0, TITAN_ON, NEAR, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void riptideLungeRuns(GameTestHelper h) {
        // From the floor's south edge north over the player: the lunge ends on the floor.
        attackRuns(h, "riptide_lunge", 0, new BlockPos(8, 2, 14), MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void tridentVolleyRuns(GameTestHelper h) {
        attackRuns(h, "trident_volley", 0, TITAN_ON, new Vec3(8.5, 10, 4.5), true, true, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the volley grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void waterJetRuns(GameTestHelper h) {
        attackRuns(h, "water_jet", 1, TITAN_ON, MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void bubblePrisonRuns(GameTestHelper h) {
        attackRuns(h, "bubble_prison", 1, TITAN_ON, MID, false, true, (b, p) -> {
            List<TideBubble> bubbles = b.bubbles();
            CoreTests.eq(h, 1, bubbles.size(), "bubbles at the attack's end (it holds longer)");
            h.assertTrue(bubbles.get(0).victim() == p, "the player is in it");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_rising_run")
    public static void risingTideRuns(GameTestHelper h) {
        attackRuns(h, "rising_tide", 1, TITAN_ON, FAR, false, false, (b, p) -> {
            h.assertTrue(b.hasTide(), "the tide stands");
            h.assertTrue(b.arena().count() > 100, "as arena edits, " + b.arena().count());
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void tsunamiRuns(GameTestHelper h) {
        attackRuns(h, "tsunami", 2, TITAN_ON, FAR, false, true, (b, p) ->
                h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the titan"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void undertowRuns(GameTestHelper h) {
        attackRuns(h, "undertow", 2, TITAN_ON, NEAR, false, true, null);
    }

    /**
     * Every designed hit of the repeating moves lands on a player who stands still: the whirlpool's eye stings on each of
     * its {@link TideTitan#WHIRL_EVERY}-tick beats, the jet hits on each of its {@link TideTitan#JET_EVERY}-tick beats
     * (none falls in the vanilla damage cooldown, which nothing here resets).
     */
    private static void everyHitLands(GameTestHelper h, String id, int phase, Vec3 playerAt, int every) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        TideTitan boss = titan(h, TITAN_AT, phase);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        int[] hits = {0};
        boolean[] counting = {false};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (counting[0] && lost > 0 && src != null && src.getEntity() == boss) hits[0]++;
            p.setHealth(p.getMaxHealth());
        });
        BossAttack a = boss.attack(id);
        int designed = (a.activeTicks() - 1) / every + 1;
        h.runAfterDelay(START, () -> {
            counting[0] = true;
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            CoreTests.eq(h, designed, hits[0], id + ": hits that landed on the player standing in it");
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void whirlpoolEveryStingLands(GameTestHelper h) {
        everyHitLands(h, "whirlpool", 0, NEAR, TideTitan.WHIRL_EVERY);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void waterJetEveryHitLands(GameTestHelper h) {
        everyHitLands(h, "water_jet", 1, MID, TideTitan.JET_EVERY);
    }

    /**
     * A creative-style flier hovering only 3 blocks up (below the flying rule's 6-block height; its flight counts at once)
     * is answered by the trident volley and grounded, though no zone on the ground reaches it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void lowHovererMeetsTheVolley(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 5, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boolean[] volleyed = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("trident_volley")) volleyed[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(volleyed[0], "the titan answered with its volley");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            done(h, boss, p);
        });
    }

    /** Every attack of the titan has a test above (a new attack without one fails here). */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        TideTitan boss = Titans.TIDE_TITAN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("bubble_prison", "riptide_lunge", "rising_tide", "tidal_wave", "trident_throw", "trident_volley", "tsunami",
                "undertow", "water_jet", "whirlpool"), ids, "the Tide Titan's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String s1 : List.of("trident_throw", "tidal_wave", "whirlpool", "riptide_lunge", "trident_volley")) {
            h.assertTrue(boss.attack(s1).allowedIn(0), s1 + ": from stage 1");
        }
        for (String s2 : List.of("water_jet", "bubble_prison", "rising_tide")) {
            h.assertTrue(!boss.attack(s2).allowedIn(0) && boss.attack(s2).allowedIn(1), s2 + ": from stage 2");
        }
        for (String s3 : List.of("tsunami", "undertow")) {
            h.assertTrue(!boss.attack(s3).allowedIn(1) && boss.attack(s3).allowedIn(2), s3 + ": stage 3");
        }
        h.assertTrue(boss.attack("riptide_lunge").isGapCloser(), "riptide_lunge is the gap closer");
        h.assertTrue(boss.attack("trident_volley").isAntiAir(), "trident_volley is the anti-air move");
        h.assertTrue(boss.attack("tsunami").isUltimate(), "tsunami is the ultimate");
        CoreTests.eq(h, Titans.BRINE_CRAWLER.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo

    /** riptide_rush runs its chain from stage 2: trident_throw, riptide_lunge, whirlpool, and the lunge hits. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 280, batch = MECHANICS)
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        float[] beforeWhirl = {-1};
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
            if (now.id.equals("whirlpool")) beforeWhirl[0] = dealt[0];
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceCombo("riptide_rush", p);
        });
        int length = boss.attack("trident_throw").duration() + boss.attack("riptide_lunge").duration() + boss.attack("whirlpool").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("trident_throw", "riptide_lunge", "whirlpool"), order, "the chain");
            h.assertTrue(beforeWhirl[0] > 0, "the throw or the lunge hurt the player before the whirlpool, " + beforeWhirl[0]);
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("whirlpool")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the lunge

    /**
     * riptide_lunge on a player 5.5 blocks ahead: the titan spears forward its full 12 blocks along the floor (through
     * the player), hits it once (10 before the scaling) and flings it aside.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void lungeSpearsTwelveBlocks(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        TideTitan boss = titan(h, new BlockPos(8, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack lunge = boss.attack("riptide_lunge");
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = boss.position();
            boss.setNoAi(false);
            boss.forceAttack(lunge, p);
        });
        h.runAfterDelay(START + 1 + lunge.impactTick() + TideTitan.LUNGE_TICKS + 2, () -> {
            double moved = boss.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(moved - TideTitan.LUNGE_DISTANCE) < 0.6, "the titan speared 12 blocks, " + moved);
            h.assertTrue(boss.getZ() < from[0].z - 11, "toward the player (north), at z " + boss.getZ());
            h.assertTrue(dealt[0] >= 9, "the lunge hurt the player once, " + dealt[0]);
            h.assertTrue(dealt[0] < 25, "and only once, " + dealt[0]);
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.5, "the player was flung aside, " + p.getDeltaMovement());
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A wall across the lunge's line stops it short (it never moves into the wall); its zone ends there too. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void lungeStopsAtAWall(GameTestHelper h) {
        for (int x = 3; x <= 13; x++) {
            for (int y = 2; y <= 7; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        TideTitan boss = titan(h, new BlockPos(8, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack lunge = boss.attack("riptide_lunge");
        double[] fromZ = {0};
        h.runAfterDelay(START, () -> {
            fromZ[0] = boss.getZ();
            boss.setNoAi(false);
            boss.forceAttack(lunge, p);
        });
        h.runAfterDelay(START + 2, () -> {
            List<WarningZone> lines = h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20),
                    z -> z.shape() == Telegraph.Shape.LINE);
            h.assertTrue(!lines.isEmpty() && lines.stream().allMatch(z -> z.length() < 8), "the zone ends before the wall");
        });
        h.runAfterDelay(START + 1 + lunge.impactTick() + TideTitan.LUNGE_TICKS + 2, () -> {
            double moved = fromZ[0] - boss.getZ();
            h.assertTrue(moved > 2 && moved < 6, "stopped before the wall, moved " + moved);
            h.assertTrue(boss.getZ() - boss.getBbWidth() / 2 >= h.absoluteVec(new Vec3(0, 0, 8)).z - 0.01, "not into the wall, at z " + boss.getZ());
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int x = 3; x <= 13; x++) {
                for (int y = 2; y <= 7; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, 7)), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    /**
     * The ranged rule: arrows from 16 blocks away bring riptide_lunge, the titan's gap closer, not the ward. The titan is
     * kept busy meanwhile (a test attack), so it is the rule that starts the lunge when it is free, not the titan's own
     * pick (the rule forgets the ranged damage as it does).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void rangedCheeseBringsTheLunge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        TideTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack busy = BossAttack.of("test_busy").windup(0).active(30).recovery(0).noAnimation();
        boolean[] lunged = {false};
        int[] hitsAtLunge = {-1};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("riptide_lunge") && !lunged[0]) {
                lunged[0] = true;
                hitsAtLunge[0] = boss.ai().projectileHits();
            }
        });
        h.runAfterDelay(START - 1, () -> {
            boss.setCooldown(boss.attack("riptide_lunge"), 0);
            boss.forceAttack(busy, p);
        });
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(START + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(START + 50, () -> {
            h.assertTrue(lunged[0], "the titan answered with riptide_lunge");
            CoreTests.eq(h, 0, hitsAtLunge[0], "projectile hits on record as the lunge began (the rule forgot them: the rule started it)");
            h.assertFalse(boss.isWarded(), "no ward when the lunge could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The flying rule: a flier 8 blocks up is grounded by the titan's own trident volley, not by the framework's pulse. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void flierMeetsTheVolley(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<String> used = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (a != null && (used.isEmpty() || !used.get(used.size() - 1).equals(a.id))) used.add(a.id);
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            CoreTests.eq(h, List.of("trident_volley"), used, "the titan's answer");
            done(h, boss, p);
        });
    }

    // ------------------------------------------------------------------ the bubble

    /**
     * bubble_prison holds the player in a bubble: it stays where the bubble caught it, its breath runs down, the bubble
     * stings; another player's blow on the bubble pops it at once, and the player is free.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void bubbleHoldsUntilItIsHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer friend = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 6.5));
        TideTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack bubble = boss.attack("bubble_prison");
        int impact = START + 1 + bubble.impactTick();
        Vec3[] held = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(bubble, p));
        h.runAfterDelay(impact + 2, () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "a bubble");
            h.assertTrue(boss.bubbles().get(0).victim() == p, "round the player");
            held[0] = p.position();
            h.assertTrue(p.getY() > h.absoluteVec(MID).y + 0.2, "lifted off the ground, at " + p.getY());
            p.setDeltaMovement(1, 0, 0); // tries to move away
        });
        h.runAfterDelay(impact + TideTitan.BUBBLE_PULSE + 3, () -> {
            h.assertTrue(p.position().distanceTo(held[0]) < 0.01, "held where it was caught");
            h.assertTrue(p.getAirSupply() < p.getMaxAirSupply() * 0.75, "its breath runs down, " + p.getAirSupply());
            h.assertTrue(dealt[0] > 0, "the bubble stings");
            TideBubble b = boss.bubbles().get(0);
            friend.attack(b);
            h.assertTrue(b.isRemoved() && b.popped(), "the friend's blow popped the bubble");
        });
        h.runAfterDelay(impact + TideTitan.BUBBLE_PULSE + 5, () -> {
            CoreTests.eq(h, List.of(), boss.bubbles(), "bubbles left");
            int air = p.getAirSupply();
            h.assertTrue(air > 0, "the player kept some breath, " + air);
            done(h, boss, p, friend);
            h.succeed();
        });
    }

    /** Left alone, the bubble pops by itself after {@link TideTitan#BUBBLE_TICKS}, the player's breath gone by then. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void bubblePopsOnItsOwn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack bubble = boss.attack("bubble_prison");
        int impact = START + 1 + bubble.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(bubble, p));
        h.runAfterDelay(impact + TideTitan.BUBBLE_TICKS - 3, () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "the bubble still holds");
            h.assertTrue(p.getAirSupply() <= p.getMaxAirSupply() / 10, "the breath nearly gone, " + p.getAirSupply());
        });
        h.runAfterDelay(impact + TideTitan.BUBBLE_TICKS + 2, () -> {
            CoreTests.eq(h, List.of(), boss.bubbles(), "bubbles after its time");
            h.assertTrue(h.getLevel().getEntitiesOfClass(TideBubble.class, boss.getBoundingBox().inflate(20)).isEmpty(), "no bubble entity left");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The bubble's creature dying, or its titan going, pops it at once. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void bubblePopsWithItsVictimOrTitan(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 6.5));
        TideTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack bubble = boss.attack("bubble_prison");
        int impact = START + 1 + bubble.impactTick();
        TideBubble[] second = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(bubble, p));
        h.runAfterDelay(impact + 2, () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "a bubble round the player");
            p.kill();
        });
        h.runAfterDelay(impact + 4, () -> {
            CoreTests.eq(h, List.of(), boss.bubbles(), "the bubble of a dead player");
            second[0] = TideBubble.trap(boss, q, TideTitan.BUBBLE_TICKS);
            h.assertTrue(second[0] != null && !second[0].isRemoved(), "a bubble round the second player");
            AiRuleTests.unpin(boss);
            boss.discard();
        });
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(second[0].isRemoved(), "the bubble went with its titan");
            for (ServerPlayer s : List.of(p, q)) h.getLevel().getServer().getPlayerList().remove(s);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ undertow and tsunami

    /**
     * undertow: a player 8 blocks away is dragged toward the titan (its velocity points at it, growing), and at the end
     * the water crashes round the titan: a player within its circle is hurt.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void undertowDragsAndCrashes(GameTestHelper h) {
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, NEAR);
        TideTitan boss = titan(h, TITAN_AT, 2);
        target(h, boss, far);
        AiRuleTests.idle(boss);
        float[] nearHurt = tracker(h, boss, near);
        tracker(h, boss, far);
        BossAttack undertow = boss.attack("undertow");
        int impact = START + 1 + undertow.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(undertow, far));
        h.runAfterDelay(impact + 6, () -> {
            Vec3 v = far.getDeltaMovement();
            h.assertTrue(v.z > 0.3 && Math.abs(v.x) < 0.2, "dragged south toward the titan, velocity " + v);
            nearHurt[0] = 0;
        });
        h.runAfterDelay(impact + TideTitan.UNDERTOW_PULL + 2, () -> {
            h.assertTrue(nearHurt[0] > 0, "the crash hurt the player beside the titan");
            done(h, boss, far, near);
            h.succeed();
        });
    }

    /** The tsunami's wall of water: a player on the ground in its band is hit, one flying over it is not. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS, skyAccess = true)
    public static void tsunamiOnlyAJumpClears(GameTestHelper h) {
        ServerPlayer ground = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer high = flyer(h, new Vec3(10.5, 5, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 2);
        target(h, boss, ground);
        AiRuleTests.idle(boss);
        float[] groundHurt = tracker(h, boss, ground), highHurt = tracker(h, boss, high);
        BossAttack tsunami = boss.attack("tsunami");
        h.runAfterDelay(START, () -> {
            groundHurt[0] = 0;
            highHurt[0] = 0;
            boss.forceAttack(tsunami, ground);
        });
        h.runAfterDelay(START + tsunami.duration() + 2, () -> {
            h.assertTrue(groundHurt[0] > 0, "the player on the ground was hit");
            CoreTests.eq(h, 0f, highHurt[0], "damage to the player above the wave");
            done(h, boss, ground, high);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the tide

    /** The titan saved and loaded again (a chunk unload and load): a new entity with the same UUID and saved data. */
    private static TideTitan reload(GameTestHelper h, TideTitan boss, ServerPlayer target) {
        CompoundTag saved = boss.saveWithoutId(new CompoundTag());
        AiRuleTests.unpin(boss);
        boss.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
        TideTitan back = Titans.TIDE_TITAN.get().create(h.getLevel());
        back.load(saved);
        h.getLevel().addFreshEntity(back);
        AiRuleTests.pin(back, target);
        back.setTarget(target);
        AiRuleTests.idle(back);
        return back;
    }

    /**
     * rising_tide over the floor, through a reload: water sources go only into the air over the floor, held in by the
     * reef wall (every water block an edit tagged tide, no flowing water anywhere, a natural water source sunk in the
     * floor left as it is), stage 3 adds the second layer. Halfway, the titan is saved and loaded again: it finds its
     * reef wall by the tag, and the tide drains on time, after {@link TideTitan#TIDE_TICKS}: no water left, flowing or
     * not, and every block as before. In a batch of its own: the reef reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 820, batch = "tide_flood")
    public static void tideFloodsHeldInAndDrains(GameTestHelper h) {
        // A natural water source sunk into the floor (stone under it: below the test floor there is air).
        BlockPos naturalRel = new BlockPos(3, 1, 8), underRel = naturalRel.below();
        BlockState under = h.getBlockState(underRel);
        h.setBlock(underRel, Blocks.STONE);
        h.setBlock(naturalRel, Blocks.WATER);
        BlockPos natural = h.absolutePos(naturalRel);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 2)};
        target(h, boss, p);
        AiRuleTests.idle(boss[0]);
        BossAttack tide = boss[0].attack("rising_tide");
        int impact = START + 1 + tide.impactTick();
        h.runAfterDelay(START, () -> boss[0].forceAttack(tide, p));
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 12, () -> {
            CoreTests.eq(h, List.of(), water(h, true), "flowing water (the fluids have ticked)");
            List<BlockPos> all = water(h, false);
            all.remove(natural);
            Set<BlockPos> edits = new HashSet<>(boss[0].arena().positions(TideTitan.TIDE));
            edits.addAll(boss[0].arena().positions(TideTitan.TIDE_HIGH));
            h.assertTrue(all.size() > 150, "the tide stands, " + all.size() + " water blocks");
            List<BlockPos> stray = all.stream().filter(q -> !edits.contains(q)).limit(5).toList();
            CoreTests.eq(h, List.of(), stray, "water that is no tide edit");
            BlockPos low = h.absolutePos(new BlockPos(8, 2, 4)), high = low.above();
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(high).isSource(), "two layers in stage 3");
            h.assertTrue(h.getLevel().getFluidState(natural).isSource() && !edits.contains(natural), "the natural water is left as it was");
            h.assertTrue(h.getLevel().getBlockState(natural.above()).is(TideTitan.REEF.getBlock()), "the reef wall closes over the natural water");
            h.assertTrue(!boss[0].tideReef().isEmpty() && boss[0].tideReef().stream().allMatch(q -> h.getLevel().getBlockState(q).is(TideTitan.REEF.getBlock())),
                    "the reef wall stands");
        });
        h.runAfterDelay(impact + TideTitan.TIDE_TICKS / 2, () -> {
            boss[0] = reload(h, boss[0], p);
            h.assertTrue(boss[0].hasTide(), "after the reload the titan finds its tide by the tag");
        });
        h.runAfterDelay(impact + TideTitan.TIDE_TICKS + 12, () -> {
            CoreTests.eq(h, List.of(natural), water(h, false), "water left after the tide drained (the natural source only)");
            h.assertFalse(boss[0].hasTide(), "no tide");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the tide");
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.setBlock(naturalRel, Blocks.STONE);
            h.setBlock(underRel, under);
            h.succeed();
        });
    }

    /**
     * A gap in the reef wall (a player breaks a block of it) drains the whole tide on the next tick, before any water
     * could flow out: then no water anywhere, also after the fluids have ticked.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_gap")
    public static void reefGapDrainsTheTide(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack tide = boss.attack("rising_tide");
        int impact = START + 1 + tide.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(tide, p));
        h.runAfterDelay(impact + 8, () -> {
            h.assertTrue(boss.hasTide(), "the tide stands");
            BlockPos gap = boss.tideReef().get(0);
            h.getLevel().destroyBlock(gap, false); // as a player breaks it: neighbours woken
        });
        h.runAfterDelay(impact + 10, () -> {
            h.assertFalse(boss.hasTide(), "the gap drained the tide");
            CoreTests.eq(h, List.of(), water(h, false), "water right after");
        });
        h.runAfterDelay(impact + 25, () -> {
            CoreTests.eq(h, List.of(), water(h, false), "water once the fluids have ticked");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /**
     * Stage changes raise the tide: at stage 2 two Brine Crawlers come out on dry ground, then the tide rises one block
     * (none above it); at stage 3 the old tide drains as the change begins, more crawlers come (at most four alive), and
     * the tide rises two blocks. Once the titan has died and its death scene is over, every block is as before and its
     * crawlers are dead. In a batch of its own: the reef reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "tide_stages")
    public static void stageChangesRaiseTheTide(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 0); // in the floor: it cannot walk; no target: it does not attack
        BlockPos low = h.absolutePos(new BlockPos(5, 2, 8)), high = low.above();
        int stage2 = 2, stage3 = 2 + CelestialBoss.TRANSITION_TICKS + 8;
        int rise = CelestialBoss.TRANSITION_TICKS * 2 / 7;
        boolean[] dryCrawlers = {false};
        h.runAfterDelay(stage2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(stage2 + 3, () -> {
            CoreTests.eq(h, 2, boss.minionCount(), "crawlers at stage 2");
            h.assertTrue(boss.minions().stream().allMatch(m -> m instanceof BrineCrawler && !m.isInWater()), "on dry ground");
            h.assertFalse(boss.hasTide(), "no tide yet");
            for (BossMinion m : boss.minions()) m.setNoAi(true);
            dryCrawlers[0] = true;
        });
        h.runAfterDelay(stage2 + rise + 4, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "still in the stage change");
            h.assertTrue(boss.hasTide(), "the tide rose in the stage change");
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(high).isEmpty(), "one block high");
        });
        h.runAfterDelay(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(stage3 + 1, () -> {
            h.assertFalse(boss.hasTide(), "the old tide drained as the change began");
            h.assertTrue(h.getLevel().getFluidState(low).isEmpty(), "no water left");
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "crawlers at stage 3 (the cap)");
            for (BossMinion m : boss.minions()) m.setNoAi(true);
        });
        h.runAfterDelay(stage3 + rise + TideTitan.TIDE_LAYER_DELAY + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            h.assertTrue(h.getLevel().getFluidState(low).isSource() && h.getLevel().getFluidState(high).isSource(), "two blocks high");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(stage3 + rise + TideTitan.TIDE_LAYER_DELAY + 8 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(dryCrawlers[0], "the crawlers were checked");
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24),
                    m -> m.isAlive()).size(), "crawlers alive after the titan's death");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (BrineCrawler m : h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24))) m.discard();
            h.succeed();
        });
    }

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "tide_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes all fight long. The stage change's tide becomes a steady tide
     * field that slows only (no damage at a stage change); rising_tide's becomes one that slows and stings, and stays
     * when the attack is cut short right after its impact.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_arena_off")
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] hurt = tracker(h, boss, p);
        int rise = CelestialBoss.TRANSITION_TICKS * 2 / 7;
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        // The crawlers the stage change brings would bite the player: their hit's damage cooldown would swallow the
        // field's smaller sting (and their bites are not the titan's). They go at once.
        h.runAfterDelay(START + 3, () -> {
            for (BossMinion m : boss.minions()) m.discard();
        });
        h.runAfterDelay(START + rise + 3, () -> {
            List<WarningZone> fields = zones(h, boss, Telegraph.Shape.CIRCLE);
            h.assertTrue(fields.stream().anyMatch(z -> Math.abs(z.size() - TideTitan.TIDE_RADIUS) < 0.01), "a tide field the size of the tide");
            h.assertFalse(boss.hasTide(), "no tide");
        });
        h.runAfterDelay(START + rise + 30, () -> {
            h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the stage change's field slows");
            CoreTests.eq(h, 0f, hurt[0], "damage at the stage change");
        });
        int tideAt = START + CelestialBoss.TRANSITION_TICKS + 5;
        BossAttack tide = boss.attack("rising_tide");
        h.runAfterDelay(tideAt, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            hurt[0] = 0;
            p.removeAllEffects();
            boss.forceAttack(tide, p);
        });
        // The attack cut short just after its impact (in ACTIVE): its field is a steady zone and stays, stinging on.
        h.runAfterDelay(tideAt + 1 + tide.impactTick() + 2, () -> {
            h.assertTrue(boss.currentAttack() == tide, "rising_tide still runs");
            boss.abortAttack();
        });
        h.runAfterDelay(tideAt + 1 + tide.impactTick() + 45, () -> {
            h.assertTrue(zones(h, boss, Telegraph.Shape.CIRCLE).stream().anyMatch(z -> Math.abs(z.size() - TideTitan.TIDE_RADIUS) < 0.01),
                    "the attack's field outlived the attack cut short");
            h.assertTrue(hurt[0] > 0, "the attack's tide field stings");
            h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "and slows");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ hiding, minions, a real fight

    /**
     * A target hiding behind a wall: the hiding rule calls the titan's answer, a water spout that throws the target up and
     * toward the titan (out over its cover); the titan stays where it stood and no block changes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void hidingTargetIsDraggedOut(GameTestHelper h) {
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 8.5));
        TideTitan boss = titan(h, new BlockPos(12, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3[] at = {null};
        h.runAfterDelay(3, () -> {
            at[0] = boss.position();
            h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player");
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.y > 0.9 && v.x > 0.3, "thrown up and toward the titan (east), velocity " + v);
            h.assertTrue(boss.position().subtract(at[0]).horizontalDistance() < 0.5, "the titan did not teleport");
            CoreTests.eq(h, 0, boss.arena().count(), "no block changed");
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int z = 5; z <= 11; z++) {
                for (int y = 2; y <= 4; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(7, y, z)), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    /**
     * The Brine Crawler's snap: once its spawn is over it walks to a survival player, winds up and hits on its impact
     * tick, for 5 times the boss damage multiplier, and drives the breath out of the player. In a batch of its own: the
     * survival player would draw the other tests' minions and bosses.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_minion_combat")
    public static void crawlerSnapsAndTakesBreath(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1};
        float[] lost = {0};
        int[] airAfter = {-1};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the crawler appears");
            m[0] = boss.minions().get(0);
            h.assertTrue(m[0] instanceof BrineCrawler, "a Brine Crawler");
            Vec3 pos = h.absoluteVec(new Vec3(4.5, 2, 7.5));
            m[0].moveTo(pos.x, pos.y, pos.z, 180, 0);
            m[0].setTarget(p);
        });
        h.onEachTick(() -> {
            if (m[0] == null) return;
            if (swungAt[0] < 0 && m[0].swingTick() >= 0) swungAt[0] = h.getTick();
            if (hitAt[0] < 0 && p.getHealth() < p.getMaxHealth()) {
                hitAt[0] = h.getTick();
                lost[0] = p.getMaxHealth() - p.getHealth();
                airAfter[0] = p.getAirSupply();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(hitAt[0] > 0, "the crawler hit the player");
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the hit");
            float want = (float) (5 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            CoreTests.eq(h, p.getMaxAirSupply() - BrineCrawler.BREATH_DRAIN, airAfter[0], "the player's breath after the snap");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    /** Brine Crawlers: at most four per titan, all of its kind, its allies; they die with it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "boss_minions")
    public static void crawlersCapAndDieWithTheTitan(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        boss.setNoAi(true);
        List<BossMinion> made = new ArrayList<>();
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.summonMinions(10), "crawlers made of ten asked for");
            made.addAll(boss.minions());
            for (BossMinion m : made) {
                m.setNoAi(true);
                h.assertTrue(m instanceof BrineCrawler && boss.isAlly(m), "a Brine Crawler of the titan's side");
            }
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(5, () -> {
            h.assertTrue(made.stream().allMatch(m -> m.isDeadOrDying() || m.isRemoved()), "the crawlers die with the titan");
            AiRuleTests.unpin(boss);
            boss.discard();
            for (BossMinion m : made) m.discard();
            h.succeed();
        });
    }

    /**
     * A real fight on the titan's own AI through all three stages (its tides included), then its death: once the death
     * scene is over, the arena is exactly as before. In a batch of its own: its arena reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "tide_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        boolean[] flooded = {false};
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.setAirSupply(p.getMaxAirSupply());
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), p.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (boss.hasTide()) flooded[0] = true;
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the titan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(flooded[0], "the tide rose during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, List.of(), water(h, false), "water left after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (BrineCrawler m : h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24))) m.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }
}
