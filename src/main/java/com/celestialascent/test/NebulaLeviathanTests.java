package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Starling;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The Nebula Leviathan on the 2.0 framework (stage a): every attack runs to its end on a real leviathan and lands on a
 * survival player inside its zone, holding still through its recovery; the combo; the bite, the coil's squeezes, the
 * tail's blind spot, the burrow under the ground and back out (also cut short and after a reload), the devour's inhale
 * and the tide's waves (never stronger than a player's own walk), every designed hit landing with real immunity frames;
 * fliers hit at their height and nobody on the ground under them; the island's rim breaking away and its stand-in
 * rifts without arena edits; its Starlings; the chase of a flier, the ranged and hiding answers; and a real fight over an
 * island whose arena is restored.
 *
 * <p>The leviathan flies (no gravity): it stands on the test floor (helper y 2) without AI until the forced attack, so it
 * does not fly off to circle its target first. Each leviathan's only target is its test's player ({@link AiRuleTests#pin}).
 * Survival test players cannot be hurt for their first 60 ticks, so attacks start at {@link #START}. Test players have
 * no physics (they keep any velocity a push gives them, never tick their effects): the pulls are checked on the velocity
 * one tick gives, and their escape against the model of the brief's trap 10 (to be confirmed by hand in game). Tests
 * whose arena edits, minions, pulls or zones reach past the 16x16 floor have a batch of their own; the island tests
 * build a floating island 30 blocks over the floor and take it away again.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class NebulaLeviathanTests {
    private NebulaLeviathanTests() {}

    private static final String ATTACKS = "leviathan_attacks", MECHANICS = "leviathan_mechanics", AIR = "leviathan_air";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the leviathan stands for most tests: on the floor, near its south edge. */
    private static final BlockPos LEV_ON = new BlockPos(8, 2, 14);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 11.5), MID = new Vec3(8.5, 2, 8.5), FAR = new Vec3(8.5, 2, 5.5);
    /** Hovering 8 blocks up (creative-style flight). */
    private static final Vec3 ALOFT = new Vec3(8.5, 10, 8.5);
    /** The island tests' island: its top's helper y, centre and radius, 3 blocks thick. */
    private static final int ISLAND_TOP = 31;
    private static final double ISLAND_X = 8.5, ISLAND_Z = 8.5;

    // ------------------------------------------------------------------ helpers

    /** A Nebula Leviathan in {@code phase} (loaded so, without a stage change: no rim, no minions), no intro. */
    static NebulaLeviathan leviathan(GameTestHelper h, BlockPos at, int phase) {
        return leviathan(h, Vec3.atBottomCenterOf(at), phase);
    }

    static NebulaLeviathan leviathan(GameTestHelper h, Vec3 at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        NebulaLeviathan boss = Stars.LEVIATHAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(at);
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** Pins the boss on the player and keeps it so each tick. */
    private static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    /**
     * Damage the boss deals to a player, summed: the player is healed back to full every tick. Its immunity frames are
     * left as they are (a hit no stronger than the last within 10 ticks is ignored), so a test sees what a player takes.
     */
    private static float[] tracker(GameTestHelper h, java.util.function.Supplier<? extends CelestialBoss> boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss.get()) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    private static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        return tracker(h, () -> boss, p);
    }

    /** A survival player flying in creative style ({@code abilities.flying}, as modpacks grant), at {@code relative}. */
    private static ServerPlayer flier(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    /**
     * The leviathan saved and loaded again, as a chunk unload and load would do: a new entity with the same UUID and saved
     * data (its in-memory state gone), pinned on {@code target} and idle like the old one. Adds no tick callbacks.
     */
    private static NebulaLeviathan reload(GameTestHelper h, NebulaLeviathan boss, ServerPlayer target) {
        CompoundTag saved = boss.saveWithoutId(new CompoundTag());
        AiRuleTests.unpin(boss);
        boss.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK); // remove() is not called
        NebulaLeviathan back = Stars.LEVIATHAN.get().create(h.getLevel());
        back.load(saved);
        h.getLevel().addFreshEntity(back);
        AiRuleTests.pin(back, target);
        back.setTarget(target);
        AiRuleTests.idle(back);
        return back;
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The absolute y of the floor's top (where players stand). */
    private static double floorY(GameTestHelper h) {
        return h.absoluteVec(new Vec3(0, 2, 0)).y;
    }

    /** Warning zones of that shape and size within 32 blocks of the boss (steady ones only, if asked). */
    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, double size, boolean steadyOnly) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(32),
                z -> z.shape() == shape && Math.abs(z.size() - size) < 0.01 && (!steadyOnly || z.isSteady()));
    }

    /**
     * A floating island of stone bricks round the island centre: columns whose middle lies within {@code r}, from helper
     * y {@code ISLAND_TOP - 2} to {@code ISLAND_TOP}; with {@code bridge}, a bridge one block thick from its east edge 5
     * blocks out. The positions placed (absolute), so a test can take it away again.
     */
    private static List<BlockPos> island(GameTestHelper h, double r, boolean bridge) {
        List<BlockPos> out = new ArrayList<>();
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int x = (int) Math.floor(ISLAND_X - r - 1); x <= ISLAND_X + r + 1; x++) {
            for (int z = (int) Math.floor(ISLAND_Z - r - 1); z <= ISLAND_Z + r + 1; z++) {
                if (Math.hypot(x + 0.5 - ISLAND_X, z + 0.5 - ISLAND_Z) > r) continue;
                for (int y = ISLAND_TOP - 2; y <= ISLAND_TOP; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    h.getLevel().setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), quiet);
                    out.add(p);
                }
            }
        }
        if (bridge) {
            int x0 = (int) Math.floor(ISLAND_X + r);
            for (int x = x0; x <= x0 + 5; x++) {
                BlockPos p = h.absolutePos(new BlockPos(x, ISLAND_TOP, (int) Math.floor(ISLAND_Z)));
                if (!h.getLevel().getBlockState(p).isAir()) continue;
                h.getLevel().setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), quiet);
                out.add(p);
            }
        }
        return out;
    }

    private static void clearIsland(GameTestHelper h, List<BlockPos> island) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos p : island) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
    }

    /** The states at the positions, by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h, List<BlockPos> at) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (BlockPos p : at) out.put(p, h.getLevel().getBlockState(p));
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

    /** Chunks the island tests forced, to let go of after their batch however they ended. */
    private static final List<long[]> FORCED = new ArrayList<>();

    /**
     * Forces the chunks within 2 chunks of the floor, so they tick entities: a GameTest forces only its structure's
     * chunks, and the leviathan circling 12 blocks round its target (or a Starling walking off the island) would freeze in
     * the next chunk. Only chunks not forced already; {@link #unforce} lets them go.
     */
    private static void forceAround(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = h.absolutePos(new BlockPos(8, 0, 8));
        int cx = c.getX() >> 4, cz = c.getZ() >> 4;
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                if (level.getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(x, z))) continue;
                level.setChunkForced(x, z, true);
                synchronized (FORCED) {
                    FORCED.add(new long[]{x, z});
                }
            }
        }
    }

    /** Lets go of the chunks {@link #forceAround} forced. */
    private static void unforce(ServerLevel level) {
        synchronized (FORCED) {
            for (long[] c : FORCED) level.setChunkForced((int) c[0], (int) c[1], false);
            FORCED.clear();
        }
    }

    @AfterBatch(batch = "leviathan_rim")
    public static void afterRim(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "leviathan_fight")
    public static void afterFight(ServerLevel level) {
        unforce(level);
    }

    /** A point over the island (helper coordinates): standing on its top. */
    private static Vec3 onIsland(double x, double z) {
        return new Vec3(x, ISLAND_TOP + 1, z);
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a leviathan in {@code phase} standing at {@code at}, its target at {@code playerAt} (flying in
     * creative style if {@code flying}), and runs it to its end: the leviathan is alive, a damaging attack has hurt the
     * player, and through its whole RECOVERY it held still, kept the attack as its current one and dealt no ultimate
     * damage. {@code after} adds checks at the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos at, Vec3 playerAt, boolean flying, boolean damages,
                                   BiConsumer<NebulaLeviathan, ServerPlayer> after) {
        ServerPlayer p = flying ? flier(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        NebulaLeviathan boss = leviathan(h, at, phase);
        boss.setNoAi(true); // no flying off to circle the player before the attack
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the leviathan has " + id);
        List<String> problems = new ArrayList<>();
        Vec3[] still = {null};
        int[] recovery = {0};
        boolean[] running = {false};
        h.onEachTick(() -> {
            if (!running[0]) return;
            if (boss.currentAttack() != a) {
                if (recovery[0] > 0) running[0] = false; // over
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
            h.assertTrue(boss.isAlive(), id + ": the leviathan survived its attack");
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
    public static void voidBiteRuns(GameTestHelper h) {
        attackRuns(h, "void_bite", 0, LEV_ON, MID, false, true, (b, p) ->
                h.assertTrue(p.hasEffect(MobEffects.WITHER), "the bite withers"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void nebulaBreathRuns(GameTestHelper h) {
        attackRuns(h, "nebula_breath", 0, LEV_ON, MID, false, true, (b, p) ->
                h.assertTrue(p.hasEffect(MobEffects.DARKNESS), "the breath darkens"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void coilRuns(GameTestHelper h) {
        attackRuns(h, "coil", 0, LEV_ON, MID, false, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void tailWhipRuns(GameTestHelper h) {
        attackRuns(h, "tail_whip", 0, LEV_ON, MID, false, true, (b, p) ->
                h.assertTrue(p.getDeltaMovement().z < -0.3, "the tail threw the player away from it: " + p.getDeltaMovement()));
    }

    /** star_rain falls on every player within 40 blocks: a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_stars_run")
    public static void starRainRuns(GameTestHelper h) {
        attackRuns(h, "star_rain", 1, LEV_ON, MID, false, true, null);
    }

    /** burrow_dive: it ends over the circle under its target, solid again. A batch of its own (it passes under the floor). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_burrow_run")
    public static void burrowDiveRuns(GameTestHelper h) {
        attackRuns(h, "burrow_dive", 1, LEV_ON, FAR, false, true, (b, p) -> {
            h.assertFalse(b.burrowing() || b.surfacing(), "solid again, not in the ground");
            h.assertTrue(b.horizontalDistance(p) < 1.5, "it came up at its target: " + b.horizontalDistance(p));
            h.assertTrue(h.getLevel().noCollision(b), "not inside blocks");
        });
    }

    /** starspawn hurts nobody itself: two Starlings of the leviathan's appear. In a batch of its own (minions). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_starspawn_run")
    public static void starspawnRuns(GameTestHelper h) {
        attackRuns(h, "starspawn", 1, new BlockPos(8, 2, 8), FAR, false, false, (b, p) -> {
            CoreTests.eq(h, NebulaLeviathan.STARLINGS_SUMMONED, b.minionCount(), "starlings summoned");
            for (BossMinion m : b.minions()) h.assertTrue(m instanceof Starling, "a Starling");
        });
    }

    /** devour (the ultimate) bites the player in the circle before its maw; the completed ultimate exhausts it. Its own batch (its pull reaches 20). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_devour_run")
    public static void devourRuns(GameTestHelper h) {
        attackRuns(h, "devour", 2, LEV_ON, NEAR, false, true, (b, p) -> {
            h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the leviathan");
            h.assertTrue(p.hasEffect(MobEffects.WITHER), "the swallow withers");
        });
    }

    /** gravity_tide crushes the player in its core. Its own batch (its waves reach 16). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_tide_run")
    public static void gravityTideRuns(GameTestHelper h) {
        attackRuns(h, "gravity_tide", 2, LEV_ON, NEAR, false, true, null);
    }

    /** Every attack of the leviathan has a test above (a new attack without one fails here), with its flags and windows. */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        NebulaLeviathan boss = Stars.LEVIATHAN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("burrow_dive", "coil", "devour", "gravity_tide", "nebula_breath", "star_rain", "starspawn",
                "tail_whip", "void_bite"), ids, "the Nebula Leviathan's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
            h.assertFalse(a.isAntiAir(), a.id + ": a flier has no anti-air move (it chases)");
        }
        for (String id : List.of("void_bite", "nebula_breath", "coil", "tail_whip")) h.assertTrue(boss.attack(id).allowedIn(0), id + ": stage 1");
        for (String id : List.of("star_rain", "burrow_dive", "starspawn")) {
            h.assertTrue(boss.attack(id).allowedIn(1) && !boss.attack(id).allowedIn(0), id + ": from stage 2");
        }
        for (String id : List.of("devour", "gravity_tide")) {
            h.assertTrue(boss.attack(id).allowedIn(2) && !boss.attack(id).allowedIn(1), id + ": stage 3");
        }
        h.assertTrue(boss.attack("burrow_dive").isGapCloser(), "burrow_dive is the gap closer");
        h.assertTrue(boss.attack("devour").isUltimate(), "devour is the ultimate");
        CoreTests.eq(h, Stars.STARLING.get(), boss.shownMinion(), "its minion");
        // The coil's grip lets go before the coil ends: its last squeeze's slow is over by the end of its recovery.
        BossAttack coil = boss.attack("coil");
        int lastSqueeze = coil.impactTick() + (NebulaLeviathan.COIL_SQUEEZES - 1) * NebulaLeviathan.COIL_GAP;
        h.assertTrue(lastSqueeze + NebulaLeviathan.COIL_SLOW_TICKS <= coil.duration(),
                "the coil's slow ends with it: " + (lastSqueeze + NebulaLeviathan.COIL_SLOW_TICKS) + " > " + coil.duration());
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ fliers

    /** The bite at a flier: its circle at the flier's height, the leviathan lunging up there. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = AIR, skyAccess = true)
    public static void flierIsBitten(GameTestHelper h) {
        attackRuns(h, "void_bite", 0, LEV_ON, ALOFT, true, true, (b, p) ->
                h.assertTrue(b.getY() > p.getY() - 1.5, "it lunged up to the flier's height: " + b.getY() + " vs " + p.getY()));
    }

    /**
     * A move at a flier, with a teammate on the ground under its way: the leviathan hovers 1 block above the flier and 4
     * out (as it does chasing), the flier 6 blocks above the floor, and a ground player under it. What is shown is what
     * hits: the flier is hit, the ground player (6 blocks under the zone at the flier's height) is not.
     */
    private static void airMoveSparesTheGround(GameTestHelper h, String id, int phase, Vec3 belowAt) {
        ServerPlayer flier = flier(h, new Vec3(8.5, 8, 10.5));
        ServerPlayer below = Bosses2Tests.survivalPlayer(h, belowAt);
        NebulaLeviathan boss = leviathan(h, new BlockPos(8, 9, 14), phase);
        boss.setNoAi(true);
        target(h, boss, flier);
        AiRuleTests.idle(boss);
        float[] up = tracker(h, boss, flier), down = tracker(h, boss, below);
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            up[0] = 0;
            down[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, flier);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            h.assertTrue(up[0] > 0, id + " hit the flier inside its zone");
            CoreTests.eq(h, 0f, down[0], id + ": damage to the ground player under its way (shown no zone)");
            done(h, boss, flier, below);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_air_breath", skyAccess = true)
    public static void breathAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "nebula_breath", 0, new Vec3(8.5, 2, 6.5));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_air_tail", skyAccess = true)
    public static void tailAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "tail_whip", 0, new Vec3(8.5, 2, 9.5));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_air_coil", skyAccess = true)
    public static void coilAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "coil", 0, new Vec3(8.5, 2, 10.5));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_air_bite", skyAccess = true)
    public static void biteAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "void_bite", 0, new Vec3(8.5, 2, 10.5));
    }

    /** The burrow at a flier: it bursts up through a circle at the flier's height; the player on the floor right under it is spared. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_air_burrow", skyAccess = true)
    public static void burrowAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "burrow_dive", 1, new Vec3(8.5, 2, 10.5));
    }

    /** The stars fall on a flier where it flies: their circle at its height, their hit the column they fall through. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_air_stars", skyAccess = true)
    public static void flierIsHitByTheStars(GameTestHelper h) {
        attackRuns(h, "star_rain", 1, LEV_ON, ALOFT, true, true, null);
    }

    // ------------------------------------------------------------------ hits with real immunity frames

    /**
     * {@code want} (before the boss damage multiplier) lands on a player who stands still at {@code playerAt} through the
     * whole attack, with its immunity frames as they are (its velocity cleared each tick: a test player keeps a push's
     * velocity for good, and a move that leads its target would follow it). {@code each} checks after every tick.
     */
    private static void everyHitLands(GameTestHelper h, String id, int phase, Vec3 playerAt, float want, Runnable each) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        NebulaLeviathan boss = leviathan(h, LEV_ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        Vec3 stand = h.absoluteVec(playerAt);
        h.onEachTick(() -> {
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(stand.x, stand.y, stand.z); // it stands where it is, whatever pulls it
        });
        if (each != null) h.onEachTick(each);
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            float scaled = (float) (want * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - scaled) < 0.05f, id + ": every designed hit landed: " + dealt[0] + ", expected " + scaled);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Every breath pulse lands on a player standing in the cone: three pulses 12 ticks apart. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_breath_pulses")
    public static void everyBreathPulseLands(GameTestHelper h) {
        everyHitLands(h, "nebula_breath", 0, MID, NebulaLeviathan.BREATH_PULSES * NebulaLeviathan.BREATH_DAMAGE, null);
    }

    /** Every squeeze of the coil lands on a player standing in its ring: four squeezes 12 ticks apart. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_coil_squeezes")
    public static void everySqueezeLands(GameTestHelper h) {
        everyHitLands(h, "coil", 0, MID, NebulaLeviathan.COIL_SQUEEZES * NebulaLeviathan.COIL_DAMAGE, null);
    }

    /**
     * Every aimed star lands on a player who stands still: three waves 12 ticks apart (its stray stars land 3.5 blocks or
     * more from it, outside their circles). In a batch of its own: stars fall on every player within 40 blocks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_star_waves")
    public static void everyStarWaveLands(GameTestHelper h) {
        everyHitLands(h, "star_rain", 1, MID, NebulaLeviathan.STAR_WAVES * NebulaLeviathan.STAR_DAMAGE, null);
    }

    /** Every crush of the tide lands on a player held in its core: three pull waves, 40 ticks apart. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_tide_crushes")
    public static void everyTideCrushLands(GameTestHelper h) {
        everyHitLands(h, "gravity_tide", 2, NEAR, NebulaLeviathan.TIDE_WAVES / 2f * NebulaLeviathan.TIDE_DAMAGE, null);
    }

    /** Players whose next hit from a leviathan is cancelled whole (as a mod or immunity frames would swallow it). */
    private static final java.util.Set<java.util.UUID> SWALLOW_NEXT = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean swallowListening;

    private static void swallowNextHit(ServerPlayer p) {
        if (!swallowListening) {
            swallowListening = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingIncomingDamageEvent.class, e -> {
                if (e.getSource().getEntity() instanceof NebulaLeviathan && SWALLOW_NEXT.remove(e.getEntity().getUUID())) e.setCanceled(true);
            });
        }
        SWALLOW_NEXT.add(p.getUUID());
    }

    /**
     * A move that hits each target once marks it struck only when the hit landed: the player's first hit from {@code id}
     * is swallowed whole, and the move tries again while the player is still in its reach (the next tick), so the player
     * takes {@code want} (before the boss damage multiplier) all the same.
     */
    private static void swallowedHitIsTriedAgain(GameTestHelper h, String id, int phase, Vec3 playerAt, float want) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        NebulaLeviathan boss = leviathan(h, LEV_ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            swallowNextHit(p);
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            h.assertFalse(SWALLOW_NEXT.remove(p.getUUID()), id + ": a hit was swallowed");
            float scaled = (float) (want * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - scaled) < 0.05f, id + ": the swallowed hit was tried again: " + dealt[0] + ", expected " + scaled);
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_swallowed_bite")
    public static void biteTriesASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "void_bite", 0, MID, NebulaLeviathan.BITE_DAMAGE);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_swallowed_burst")
    public static void burstTriesASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "burrow_dive", 1, FAR, NebulaLeviathan.BURROW_DAMAGE);
    }

    // ------------------------------------------------------------------ the combo

    /** constrict runs its chain in stage 2: coil, void_bite, nebula_breath, and hurts the player. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_combo")
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
        });
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceCombo("constrict", p);
        });
        int length = boss.attack("coil").duration() + boss.attack("void_bite").duration() + boss.attack("nebula_breath").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("coil", "void_bite", "nebula_breath"), order, "the chain");
            h.assertTrue(dealt[0] > 0, "the combo hurt the player");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("nebula_breath")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the moves

    /**
     * The coil's grip: each squeeze slows the player only until just after the next one ({@link NebulaLeviathan#COIL_SLOW_TICKS}),
     * so after the last one the slow ends before the coil's recovery does (the next move, such as the combo's bite, sees
     * a player at full speed). Read off the effect each squeeze gives (test players never tick their effects down).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_coil_grip")
    public static void coilGripLetsGoWithTheCoil(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        List<Integer> durations = new ArrayList<>();
        h.onEachTick(() -> {
            MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (slow != null) {
                durations.add(slow.getDuration());
                p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
        });
        BossAttack coil = boss.attack("coil");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(coil, p);
        });
        h.runAfterDelay(START + coil.duration() + 3, () -> {
            CoreTests.eq(h, NebulaLeviathan.COIL_SQUEEZES, durations.size(), "a slow from each squeeze");
            for (int d : durations) CoreTests.eq(h, NebulaLeviathan.COIL_SLOW_TICKS, d, "the slow lasts until just after the next squeeze");
            CoreTests.eq(h, 1, p.getEffect(MobEffects.MOVEMENT_SLOWDOWN) == null ? 1 : 0, "no slow left");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The tail's blind spot: it turns its back on its target and sweeps the cone behind it; a player in front of its head
     * (past the cone's apex, away from the target) is not hit, the target is.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_tail_spot")
    public static void tailWhipSparesTheFrontOfItsHead(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer front = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 13.5));
        NebulaLeviathan boss = leviathan(h, new BlockPos(8, 2, 10), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] behind = tracker(h, boss, p), ahead = tracker(h, boss, front);
        BossAttack whip = boss.attack("tail_whip");
        h.runAfterDelay(START, () -> {
            behind[0] = 0;
            ahead[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(whip, p);
        });
        h.runAfterDelay(START + whip.duration() + 3, () -> {
            h.assertTrue(behind[0] > 0, "the tail hit its target");
            CoreTests.eq(h, 0f, ahead[0], "damage to the player in front of its head");
            done(h, boss, p, front);
            h.succeed();
        });
    }

    /**
     * The burrow: it dives under the floor (it passes through blocks while it burrows), the circle shows under its target,
     * it bursts up through it on the impact (the player hit once, for the burrow's damage, and thrown up) and ends over
     * the circle, solid and free of blocks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_burrow")
    public static void burrowGoesUnderAndBurstsUp(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack burrow = boss.attack("burrow_dive");
        double floor = floorY(h);
        double[] lowest = {Double.MAX_VALUE};
        boolean[] circle = {false};
        h.onEachTick(() -> {
            if (boss.burrowing()) lowest[0] = Math.min(lowest[0], boss.getY());
            if (!zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.BURROW_RADIUS, false).isEmpty()) circle[0] = true;
        });
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(burrow, p);
        });
        h.runAfterDelay(START + 1 + NebulaLeviathan.BURROW_WINDUP - NebulaLeviathan.BURROW_RISE - 1, () -> {
            h.assertTrue(boss.burrowing(), "it burrows");
            h.assertTrue(boss.getY() < floor - 3, "it is under the floor: " + (boss.getY() - floor));
        });
        h.runAfterDelay(START + 1 + burrow.impactTick() + NebulaLeviathan.BURROW_ACTIVE + 1, () -> {
            h.assertTrue(circle[0], "a circle showed under the player");
            float want = (float) (NebulaLeviathan.BURROW_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.05f, "hit once for the burst's damage: " + dealt[0] + ", expected " + want);
            h.assertTrue(p.getDeltaMovement().y > 0.5, "thrown up: " + p.getDeltaMovement());
            h.assertFalse(boss.burrowing() || boss.surfacing(), "solid again");
            h.assertTrue(Math.abs(boss.getY() - floor - NebulaLeviathan.BURROW_HOVER) < 1, "over the circle: " + (boss.getY() - floor));
            h.assertTrue(boss.horizontalDistance(p) < 1.5, "at the player: " + boss.horizontalDistance(p));
            h.assertTrue(h.getLevel().noCollision(boss), "free of blocks");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A burrow cut short under the floor: the leviathan rises back up through it to the level it went under, solid and free. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_burrow_cut")
    public static void burrowCutShortSurfaces(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack burrow = boss.attack("burrow_dive");
        double floor = floorY(h);
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(burrow, p);
        });
        h.runAfterDelay(START + 1 + 20, () -> {
            h.assertTrue(boss.getY() < floor - 3, "under the floor when it is cut short: " + (boss.getY() - floor));
            boss.abortAttack();
            h.assertTrue(boss.surfacing() && !boss.burrowing(), "it surfaces");
        });
        h.runAfterDelay(START + 1 + 20 + 40, () -> {
            h.assertFalse(boss.surfacing(), "it has surfaced");
            h.assertTrue(boss.getY() >= floor + 1 - 1e-6, "back over the floor: " + (boss.getY() - floor));
            h.assertTrue(h.getLevel().noCollision(boss), "free of blocks");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A reload mid-burrow (a chunk unload under the floor): the leviathan loaded again rises back up and out. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_burrow_reload")
    public static void burrowSurfacesAfterAReload(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1);
        boss.setNoAi(true);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack burrow = boss.attack("burrow_dive");
        double floor = floorY(h);
        NebulaLeviathan[] now = {boss};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(burrow, p);
        });
        h.runAfterDelay(START + 1 + 20, () -> {
            h.assertTrue(boss.burrowing() && boss.getY() < floor - 3, "it burrows under the floor");
            now[0] = reload(h, boss, p);
            h.assertTrue(now[0].surfacing(), "loaded again, it surfaces");
        });
        h.runAfterDelay(START + 1 + 20 + 40, () -> {
            h.assertFalse(now[0].surfacing(), "it has surfaced");
            h.assertTrue(now[0].getY() >= floor + 1 - 1e-6, "back over the floor: " + (now[0].getY() - floor));
            h.assertTrue(h.getLevel().noCollision(now[0]), "free of blocks");
            done(h, now[0], p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ pulls and pushes (the brief's trap 10)

    /**
     * The trap-10 model of a dragged player (to be confirmed by hand in game): each tick the server replaces its velocity
     * with its own value, v = (v + p) f, and the player's own push {@code own} counts for that one tick, so it moves
     * v - own toward the drag. Returns where it is after {@code ticks}, from 0 (negative: it got away).
     */
    private static double drift(double p, double f, double own, int ticks) {
        double v = 0, x = 0;
        for (int k = 0; k < ticks; k++) {
            v = (v + p) * f;
            x += v - own;
        }
        return x;
    }

    /**
     * Every pull and push is escapable in every medium (the model above): walking on stone (0.1 speed), slowed to 40 %
     * (Slowness IV), walking on ice, wading, flying in creative style and drifting in the air. The capped drag settles at
     * {@link NebulaLeviathan#ESCAPE_SHARE} of the player's own push at most, and the player walks out against it. On
     * stone the devour and the tide keep their full strength (0.06 settles at 0.072, under walking's 0.098); uncapped, the
     * same pull in water (0.24) would hold a wading player for good.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MECHANICS)
    public static void pullsNeverBeatTheirWalk(GameTestHelper h) {
        double ice = 0.98 * 0.91, iceGrip = 0.21600002 / (0.98 * 0.98 * 0.98);
        double[][] media = {
                {NebulaLeviathan.LAND_FRICTION, 0.1 * 0.98},
                {NebulaLeviathan.LAND_FRICTION, 0.1 * 0.4 * 0.98},
                {ice, 0.1 * 0.98 * iceGrip},
                {NebulaLeviathan.WATER_FRICTION, 0.02 * 0.98},
                {NebulaLeviathan.AIR_FRICTION, 0.05 * 0.98},
                {NebulaLeviathan.AIR_FRICTION, 0.02 * 0.98},
        };
        for (double p : new double[]{NebulaLeviathan.DEVOUR_PULL, NebulaLeviathan.TIDE_PULL}) {
            for (double[] m : media) {
                double s = NebulaLeviathan.capped(p, m[0], m[1]);
                h.assertTrue(NebulaLeviathan.settled(s, m[0]) <= NebulaLeviathan.ESCAPE_SHARE * m[1] + 1e-9,
                        "the drag settles under the player's push: f " + m[0] + ", push " + m[1] + ", drag " + s);
                h.assertTrue(drift(s, m[0], m[1], 200) < 0, "the player walks out of it: f " + m[0] + ", push " + m[1]);
            }
            CoreTests.eq(h, p, NebulaLeviathan.capped(p, NebulaLeviathan.LAND_FRICTION, 0.1 * 0.98), "on stone the drag keeps its strength");
        }
        h.assertTrue(NebulaLeviathan.settled(NebulaLeviathan.DEVOUR_PULL, NebulaLeviathan.WATER_FRICTION) > 0.02 * 0.98,
                "uncapped, the inhale would hold a wading player");
        h.succeed();
    }

    /**
     * The drag a real player gets, by its state: standing on the stone floor the full pull, slowed (Slowness II) less,
     * flying in creative style or in the air hardly any.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MECHANICS)
    public static void dragFollowsThePlayersState(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        double pull = NebulaLeviathan.DEVOUR_PULL;
        p.setOnGround(true);
        CoreTests.eq(h, pull, NebulaLeviathan.dragFor(p, pull), "on the ground");
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 1));
        double slowed = NebulaLeviathan.dragFor(p, pull);
        h.assertTrue(Math.abs(slowed - NebulaLeviathan.capped(pull, NebulaLeviathan.LAND_FRICTION, 0.07 * 0.98)) < 1e-6,
                "slowed: the cap of its slower walk, was " + slowed);
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.setOnGround(false);
        h.assertTrue(NebulaLeviathan.dragFor(p, pull) < 0.002, "in the air hardly any: " + NebulaLeviathan.dragFor(p, pull));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        h.assertTrue(Math.abs(NebulaLeviathan.dragFor(p, pull) - NebulaLeviathan.capped(pull, NebulaLeviathan.AIR_FRICTION, 0.05 * 0.98)) < 1e-6,
                "flying: the cap of its flight");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /**
     * The devour's inhale draws a player in its reach toward the swallowed circle, as hard as {@link NebulaLeviathan#dragFor}
     * allows (on the ground: the full pull); a player outside the reach is not drawn. The velocity is read the tick it is
     * given, then cleared. Its own batch: the pull reaches 20.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_inhale")
    public static void devourDrawsPlayersIn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        NebulaLeviathan boss = leviathan(h, LEV_ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        List<Vec3> seen = new ArrayList<>();
        BossAttack devour = boss.attack("devour");
        int from = START + 1 + NebulaLeviathan.DEVOUR_PULL_FROM + 2, to = START + 1 + devour.impactTick() - 2;
        h.onEachTick(() -> {
            if (h.getTick() > from && h.getTick() < to) seen.add(p.getDeltaMovement());
            p.setDeltaMovement(Vec3.ZERO);
            p.setOnGround(true);
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(devour, p);
        });
        h.runAfterDelay(to + 1, () -> {
            h.assertFalse(seen.isEmpty(), "ticks seen");
            for (Vec3 v : seen) {
                h.assertTrue(Math.abs(v.horizontalDistance() - NebulaLeviathan.DEVOUR_PULL) < 1e-6, "drawn with the full pull: " + v);
                h.assertTrue(v.z > 0.059, "toward the leviathan's maw (south): " + v);
            }
            boss.abortAttack();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The tide's waves take turns: the first pulls a player in its reach toward the ground under the leviathan, the
     * second pushes it away, the third pulls again. Its own batch: the waves reach 16.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_tide_waves")
    public static void gravityTideAlternates(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack tide = boss.attack("gravity_tide");
        int impact = START + 1 + tide.impactTick();
        Map<Integer, Vec3> seen = new HashMap<>();
        h.onEachTick(() -> {
            seen.put((int) (h.getTick() - impact), p.getDeltaMovement());
            p.setDeltaMovement(Vec3.ZERO);
            p.setOnGround(true);
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(tide, p);
        });
        h.runAfterDelay(impact + 3 * NebulaLeviathan.TIDE_WAVE, () -> {
            int w = NebulaLeviathan.TIDE_WAVE;
            for (int k = 0; k < 3; k++) {
                Vec3 v = seen.get(k * w + w / 2);
                h.assertTrue(v != null, "wave " + k + " seen");
                boolean pull = NebulaLeviathan.tidePulls(k);
                h.assertTrue(pull ? v.z > 0.05 : v.z < -0.05, "wave " + k + (pull ? " pulls toward" : " pushes away from") + " the leviathan: " + v);
            }
            boss.abortAttack();
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the rim (stage 3)

    /**
     * As stage 3 begins, the island's rim breaks away: the columns at its edge are air within the stage change, the
     * island inside stays, a bridge one block thick stays (too thin to be the island), and so does the rim under and
     * around a player standing on it. Once the leviathan has died, the island is exactly as before. In a batch of its
     * own: the island reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "leviathan_rim", skyAccess = true)
    public static void rimBreaksAwayAndIsRestored(GameTestHelper h) {
        forceAround(h);
        double r = 7.5;
        List<BlockPos> island = island(h, r, true);
        Map<BlockPos, BlockState> before = snapshot(h, island);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        ServerPlayer onRim = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 15.3));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            onRim.setHealth(onRim.getMaxHealth());
        });
        BlockPos rimTop = h.absolutePos(new BlockPos(1, ISLAND_TOP, 8));        // the west edge, 7 from the middle
        BlockPos inner = h.absolutePos(new BlockPos(8, ISLAND_TOP, 8));
        BlockPos bridge = h.absolutePos(new BlockPos(18, ISLAND_TOP, 8));
        BlockPos spared = h.absolutePos(new BlockPos(8, ISLAND_TOP, 15));       // under the player on the rim
        h.runAfterDelay(START, () -> {
            h.assertFalse(boss.rimColumns().isEmpty(), "the island has a rim");
            h.assertTrue(boss.rimColumns().contains(rimTop), "its west edge is rim");
            h.assertTrue(boss.rimColumns().contains(spared), "the column under the player on the rim is rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        h.runAfterDelay(START + 2 + NebulaLeviathan.RIM_BATCHES * NebulaLeviathan.RIM_BATCH_GAP + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            for (int y = 0; y < 3; y++) h.assertTrue(h.getLevel().getBlockState(rimTop.below(y)).isAir(), "the rim column broke away, block " + y);
            h.assertFalse(h.getLevel().getBlockState(inner).isAir(), "the island inside stays");
            h.assertFalse(h.getLevel().getBlockState(bridge).isAir(), "the thin bridge stays");
            h.assertFalse(h.getLevel().getBlockState(spared).isAir(), "the rim under the player on it stays");
            h.assertTrue(boss.arena().count() > 0, "the rim's edits are recorded");
            h.assertTrue(boss.riftSpots().isEmpty(), "no rifts: the arena took every column");
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 10, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 14 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "island blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
            clearDrops(h, around);
            for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.getLevel().getServer().getPlayerList().remove(onRim);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }

    private static Boolean arenaBefore;

    /** After the arena-off batch, however its test ended: the config is back as it was. */
    @AfterBatch(batch = "leviathan_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
        unforce(level);
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes. Stage 3's rim becomes nebula rifts (steady zones on it) that
     * never strike during the stage change but strike a player standing in one after it; a rift's zone outlives an attack
     * cut short (it belongs to no attack); and a reload keeps the rifts (their spots are saved and shown again). In a
     * batch of its own: the config is global.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360, batch = "leviathan_arena_off", skyAccess = true)
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        Map<BlockPos, BlockState> before = snapshot(h, island);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        NebulaLeviathan[] boss = {leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0)};
        target(h, boss[0], p);
        AiRuleTests.idle(boss[0]);
        float[] dealt = tracker(h, () -> boss[0], p);
        Vec3[] rift = {null};
        int[] rifts = {0};
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.3f));
        h.runAfterDelay(START + 4, () -> {
            List<WarningZone> zones = zones(h, boss[0], Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true);
            h.assertFalse(boss[0].riftSpots().isEmpty(), "the rim became rifts");
            CoreTests.eq(h, boss[0].riftSpots().size(), zones.size(), "a steady zone on each rift");
            rifts[0] = zones.size();
            rift[0] = zones.get(0).position();
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
            dealt[0] = 0;
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no strike during the stage change");
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the rift struck the player standing in it after the stage change");
            Vec3 away = h.absoluteVec(onIsland(8.5, 8.5));
            p.teleportTo(away.x, away.y, away.z);
            boss[0].forceAttack("void_bite", p);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 7, () -> {
            boss[0].abortAttack();
            CoreTests.eq(h, rifts[0], zones(h, boss[0], Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(),
                    "the rifts' zones outlived the attack cut short");
            List<BlockPos> spots = boss[0].riftSpots();
            boss[0] = reload(h, boss[0], p);
            CoreTests.eq(h, spots, boss[0].riftSpots(), "the rifts' spots after a reload");
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 35, () -> {
            h.assertTrue(zones(h, boss[0], Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size() > rifts[0],
                    "the reloaded leviathan shows its rifts again");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss[0].arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
            for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
            done(h, boss[0], p);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the minion

    /**
     * starspawn adds two Starlings, never more than four of the leviathan's minions alive: forced again with two alive it
     * makes two more, and then the attack can no longer start; the Starlings die with the leviathan. In a batch of its
     * own: minions.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_minions")
    public static void starlingsKeepTheCapAndDieWithTheLeviathan(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        NebulaLeviathan boss = leviathan(h, new BlockPos(8, 2, 8), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack spawn = boss.attack("starspawn");
        int run = spawn.duration() + 2;
        h.onEachTick(() -> p.setHealth(p.getMaxHealth())); // the Starlings go for the player
        h.runAfterDelay(5, () -> {
            boss.setNoAi(false);
            boss.forceAttack(spawn, p);
        });
        h.runAfterDelay(5 + run, () -> {
            CoreTests.eq(h, 2, boss.minionCount(), "starlings after the first summons");
            boss.setCooldown(spawn, 0);
            h.assertTrue(boss.canStart(spawn, p), "with two alive it can summon again");
            boss.forceAttack(spawn, p);
        });
        h.runAfterDelay(5 + 2 * run, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "starlings at the cap");
            boss.forceAttack(spawn, p);
        });
        h.runAfterDelay(5 + 3 * run, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "still at the cap after a third summons");
            boss.setCooldown(spawn, 0);
            h.assertFalse(boss.canStart(spawn, p), "at the cap the summons cannot start");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(5 + 3 * run + 3, () -> {
            long alive = h.getLevel().getEntitiesOfClass(Starling.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24), Starling::isAlive).size();
            CoreTests.eq(h, 0L, alive, "starlings alive once the leviathan died");
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The Starling's bite: once its spawn is over it moves to a survival player, winds up and hits on its impact tick
     * (not before), for 5 times the boss damage multiplier, and withers the player. In a batch of its own: the survival
     * player would draw the other tests' minions and bosses.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_minion_combat")
    public static void starlingBitesAndWithers(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        NebulaLeviathan boss = leviathan(h, new BlockPos(13, 2, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1}, emergedAt = {-1};
        float[] lost = {0};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the starling appears");
            m[0] = boss.minions().get(0);
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 7.5));
            m[0].moveTo(at.x, at.y, at.z, 180, 0);
            m[0].setTarget(p);
        });
        h.onEachTick(() -> {
            if (m[0] == null) return;
            if (emergedAt[0] < 0 && !m[0].isEmerging()) emergedAt[0] = h.getTick();
            if (swungAt[0] < 0 && m[0].swingTick() >= 0) swungAt[0] = h.getTick();
            if (hitAt[0] < 0 && p.getHealth() < p.getMaxHealth()) {
                hitAt[0] = h.getTick();
                lost[0] = p.getMaxHealth() - p.getHealth();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(hitAt[0] > 0, "the starling bit the player");
            h.assertTrue(swungAt[0] >= emergedAt[0] && emergedAt[0] >= 62 + BossMinion.SPAWN_TICKS,
                    "no bite during its spawn: emerged at " + emergedAt[0] + ", swung at " + swungAt[0]);
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the bite");
            float want = (float) (5 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the bite took " + lost[0] + ", expected " + want);
            h.assertTrue(p.hasEffect(MobEffects.WITHER), "the bite withers the player");
            h.assertTrue(p.getLastDamageSource() != null && p.getLastDamageSource().getEntity() == m[0], "the starling dealt it");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    // ------------------------------------------------------------------ AI rules

    /**
     * A flier: the leviathan has no anti-air move and never grounds it; it chases instead, level with it (its hover height
     * drops to {@link NebulaLeviathan#CHASE_HOVER}) and closing in.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = MECHANICS, skyAccess = true)
    public static void flierIsChasedNotGrounded(GameTestHelper h) {
        ServerPlayer p = flier(h, new Vec3(8.5, 12, 2.5));
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        double[] startDist = {0};
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(2, () -> startDist[0] = boss.distanceTo(p));
        h.runAfterDelay(100, () -> {
            h.assertTrue(boss.chasingFlier(), "it chases the flier");
            h.assertFalse(p.hasEffect(GroundedEffect.GROUNDED), "the flier is not grounded");
            h.assertTrue(p.getAbilities().flying, "still flying");
            h.assertTrue(boss.distanceTo(p) < startDist[0] - 2, "it closed in: " + startDist[0] + " -> " + boss.distanceTo(p));
            h.assertTrue(Math.abs(boss.getY() - p.getY()) < NebulaLeviathan.CHASE_HOVER + 2,
                    "level with the flier: " + (boss.getY() - p.getY()) + " above it");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Five arrows from about 20 blocks away, at the leviathan in {@code phase}; {@code check} after 30 ticks. */
    private static void rangedCheese(GameTestHelper h, int phase, BiConsumer<NebulaLeviathan, boolean[]> check) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(0.5, 2, 0.5));
        NebulaLeviathan boss = leviathan(h, new BlockPos(15, 2, 15), phase);
        boss.setNoAi(true); // no flying in to circle the player before the arrows
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("burrow_dive"), 0);
        boolean[] burrowed = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("burrow_dive")) burrowed[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.runAfterDelay(START - 1, () -> boss.setNoAi(false));
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(START + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(START + 30, () -> {
            check.accept(boss, burrowed);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The ranged rule from stage 2: arrows from about 20 blocks away bring the burrow, the leviathan's gap closer, not the ward. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "leviathan_ranged")
    public static void rangedCheeseBringsTheBurrow(GameTestHelper h) {
        rangedCheese(h, 1, (boss, burrowed) -> {
            h.assertTrue(burrowed[0], "the leviathan answered with its burrow");
            h.assertFalse(boss.isWarded(), "no ward when the burrow could answer");
        });
    }

    /** In stage 1 it has no gap closer yet (the spec makes the burrow stage 2's): the ranged rule raises the ward. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "leviathan_ranged_ward")
    public static void rangedCheeseRaisesTheWardInStageOne(GameTestHelper h) {
        rangedCheese(h, 0, (boss, burrowed) -> {
            h.assertFalse(burrowed[0], "no burrow in stage 1");
            h.assertTrue(boss.isWarded(), "the ward is up");
        });
    }

    /** A stone hut round the player (7x7 inside, room for the leviathan to blink in; 4 high, roofed), so no boss outside can see it. */
    private static List<BlockPos> hut(GameTestHelper h, int x0, int z0) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = x0; x <= x0 + 8; x++) {
            for (int z = z0; z <= z0 + 8; z++) {
                for (int y = 2; y <= 6; y++) {
                    boolean wall = x == x0 || x == x0 + 8 || z == z0 || z == z0 + 8 || y == 6;
                    if (!wall) continue;
                    BlockPos at = new BlockPos(x, y, z);
                    h.setBlock(at, Blocks.STONE_BRICKS);
                    out.add(h.absolutePos(at));
                }
            }
        }
        return out;
    }

    private static void clearHut(GameTestHelper h, List<BlockPos> hut) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos w : hut) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
    }

    /** The hiding answer from stage 2: it burrows up under the hidden target, through its cover (no arena edit). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "leviathan_hiding")
    public static void hidingTargetIsBurrowedTo(GameTestHelper h) {
        List<BlockPos> hut = hut(h, 1, 1);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 5.5));
        NebulaLeviathan boss = leviathan(h, new BlockPos(12, 2, 13), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("burrow_dive"), 0);
        h.runAfterDelay(5, () -> {
            h.assertFalse(boss.hasLineOfSight(p), "the hut hides the player");
            h.assertTrue(boss.answerHidden(p), "the leviathan answered");
            CoreTests.eq(h, boss.attack("burrow_dive"), boss.currentAttack(), "its burrow started");
            CoreTests.eq(h, 0, boss.arena().count(), "no arena edit (it swims through the ground)");
            boss.abortAttack();
            done(h, boss, p);
            clearHut(h, hut);
            h.succeed();
        });
    }

    /** The hiding answer in stage 1 (no burrow yet): it blinks next to the target, inside the hut, no wall broken. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "leviathan_hiding_blink")
    public static void hidingTargetIsBlinkedToInStageOne(GameTestHelper h) {
        List<BlockPos> hut = hut(h, 1, 1);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 5.5));
        NebulaLeviathan boss = leviathan(h, new BlockPos(12, 2, 13), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.runAfterDelay(5, () -> {
            h.assertFalse(boss.hasLineOfSight(p), "the hut hides the player");
            h.assertTrue(boss.answerHidden(p), "the leviathan answered");
            h.assertTrue(boss.distanceTo(p) < 4, "it blinked next to the player: " + boss.distanceTo(p));
            CoreTests.eq(h, 0, boss.arena().count(), "no arena edit");
            done(h, boss, p);
            clearHut(h, hut);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ a real fight

    /**
     * A real fight on the leviathan's own AI over a floating island, through all three stages (its rim, its Starlings and
     * its burrow included), then its death: once the death scene is over, the island is exactly as before. In a batch of
     * its own: the island and the leviathan's circling reach past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 800, batch = "leviathan_fight", skyAccess = true)
    public static void realFightRestoresTheArena(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 10.5, false);
        Map<BlockPos, BlockState> before = snapshot(h, island);
        Vec3 stand = h.absoluteVec(onIsland(8.5, 8.5));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 8.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 12.5).add(0, 2, 0), 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        int fightEnd = 560;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(stand.x, stand.y, stand.z); // the player stays in the middle; the leviathan circles it
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 320) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the leviathan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(boss.arena().count() > 0, "the arena changed during the fight (the rim)");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "island blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(48);
            clearDrops(h, around);
            for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }
}
