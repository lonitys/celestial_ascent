package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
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
 * The Nebula Leviathan on the 2.0 framework: every attack runs to its end on a real leviathan and lands on a
 * survival player inside its zone, holding still through its recovery; the combo; the bite, the coil's squeezes, the
 * tail's blind spot, the burrow under the ground and back out (also cut short and after a reload), the devour's inhale
 * and the tide's waves (never stronger than a player's own walk), every designed hit landing with real immunity frames;
 * fliers hit at their height and nobody on the ground under them; the island's rim breaking away and its stand-in
 * rifts without arena edits; its Starlings; the chase of a flier, the ranged and hiding answers; a real fight over an
 * island whose arena is restored; its channelled moves outliving a dead target; a shield-blocked hit left unpushed; and
 * its scene effects on their clip's beats (the intro's rift, the stage change's flare, the death's rise and stardust),
 * with cinematic scenes on and off.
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
        // Its ground while it runs, too: what leaves the floor stays this test's (FailedTestCleanup).
        FailedTestCleanup.holdGround(h, new AABB((cx - 2) << 4, h.getBounds().minY - 32, (cz - 2) << 4,
                (cx + 3) << 4, h.getBounds().maxY + 64, (cz + 3) << 4));
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                if (level.getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(x, z))) continue;
                level.setChunkForced(x, z, true);
                synchronized (FORCED) {
                    FORCED.add(new long[]{x, z});
                }
            }
        }
        // Forced is not ticking yet: the leviathan circling off the floor froze in such a chunk, with no stage change
        // ("stage 3 has begun: 0", "the rim became rifts": stopped at its tick 29, 43 or 54). They tick before the test does.
        CoreTests.untilTheyTick(level, cx, cz, 2);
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

    /** The throw (0.8) on top of the hit's own knockback (0.4): on the floor there is ground where it lands. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void tailWhipRuns(GameTestHelper h) {
        attackRuns(h, "tail_whip", 0, LEV_ON, MID, false, true, (b, p) ->
                h.assertTrue(p.getDeltaMovement().z < -0.9, "the tail threw the player away from it: " + p.getDeltaMovement()));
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
        // Its channelled area moves outlive their target (lane guide rule 20); its targeted ones end with it.
        for (BossAttack a : boss.moveset()) {
            boolean area = PERSISTING.contains(a.id);
            h.assertTrue(a.isPersistent() == area, a.id + (area ? " persists (a channelled area move)" : " ends with its target (a targeted move)"));
        }
        boss.discard();
        h.succeed();
    }

    /** The leviathan's channelled area moves, which {@link BossAttack#persists() persist} past a lost target. */
    private static final List<String> PERSISTING = List.of("nebula_breath", "coil", "star_rain", "devour", "gravity_tide");

    /**
     * A channelled area move whose target dies mid-move ({@link BossAttack#persists()}): its target is a pig, a second,
     * survival player stands in its zone, and the pig is killed {@code killAt} ticks into the attack. The attack runs on
     * to its normal end, and goes on hurting the second player after the pig died (in the first player death of a group
     * fight, the others are not let off). Each in a batch of its own: the zones and stars reach past the floor.
     */
    private static void outlivesItsTarget(GameTestHelper h, String id, int phase, Vec3 pigAt, Vec3 playerAt, int killAt) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        NebulaLeviathan boss = leviathan(h, LEV_ON, phase);
        boss.setNoAi(true); // no flying off to circle the pig before the attack
        net.minecraft.world.entity.animal.Pig pig = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, pigAt);
        AiRuleTests.pin(boss, pig);
        boss.setTarget(pig);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack(id);
        float[] after = {0};
        boolean[] dead = {false};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (dead[0] && lost > 0) after[0] += lost;
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO); // standing still in the zone (test players keep a push's velocity for good)
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, pig);
        });
        h.runAfterDelay(START + 1 + killAt, () -> {
            h.assertTrue(boss.currentAttack() == a, id + " runs when its target dies");
            pig.kill();
            dead[0] = true;
        });
        h.runAfterDelay(START + 1 + killAt + 4, () -> h.assertTrue(boss.currentAttack() == a, id + " runs on after its target died"));
        h.runAfterDelay(START + 1 + a.duration() + 3, () -> {
            h.assertTrue(boss.currentAttack() != a, id + " has ended");
            h.assertTrue(after[0] > 0, id + " still hurt the player in its zone after its target died");
            AiRuleTests.unpin(boss);
            pig.discard();
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_persist_breath")
    public static void breathOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "nebula_breath", 0, FAR, new Vec3(8.5, 2, 10.5), 8);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "leviathan_persist_coil")
    public static void coilOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "coil", 0, MID, new Vec3(9.5, 2, 9.0), 8);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "leviathan_persist_stars")
    public static void starRainOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "star_rain", 1, MID, new Vec3(11.5, 2, 9.5), 8);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "leviathan_persist_devour")
    public static void devourOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "devour", 2, FAR, new Vec3(8.5, 2, 10.5), 20);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_persist_tide")
    public static void gravityTideOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "gravity_tide", 2, MID, new Vec3(8.5, 2, 12.5), 20);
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
        airMoveSparesTheGround(h, id, phase, new BlockPos(8, 9, 14), new Vec3(8.5, 8, 10.5), belowAt, false);
    }

    /**
     * {@link #airMoveSparesTheGround(GameTestHelper, String, int, Vec3)} with the leviathan and the flier where asked;
     * with {@code drags}, a move that pulls or pushes: the ground player is not moved either (test players keep any
     * velocity given).
     */
    private static void airMoveSparesTheGround(GameTestHelper h, String id, int phase, BlockPos bossAt, Vec3 flierAt, Vec3 belowAt,
                                               boolean drags) {
        ServerPlayer flier = flier(h, flierAt);
        ServerPlayer below = Bosses2Tests.survivalPlayer(h, belowAt);
        NebulaLeviathan boss = leviathan(h, bossAt, phase);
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
            if (drags) h.assertTrue(below.getDeltaMovement().lengthSqr() < 1e-12, id + ": the ground player under it was dragged: " + below.getDeltaMovement());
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

    /**
     * The devour at a flier: its circle and its reach at the flier's height, so the swallow hits the flier and the inhale
     * never draws the ground player under it. Its own batch: its reach is 20.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_air_devour", skyAccess = true)
    public static void devourAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "devour", 2, new BlockPos(8, 9, 14), new Vec3(8.5, 8, 10.5), new Vec3(8.5, 2, 11.5), true);
    }

    /**
     * The tide at a flier: its reach and core at the flier's height (the flier 2 blocks from it, in the core, crushed), so
     * the ground player right under the flier is neither crushed nor pulled or pushed. Its own batch: its reach is 16.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_air_tide", skyAccess = true)
    public static void tideAtAFlierSparesTheGround(GameTestHelper h) {
        airMoveSparesTheGround(h, "gravity_tide", 2, new BlockPos(8, 9, 14), new Vec3(8.5, 8, 12.5), new Vec3(8.5, 2, 12.5), true);
    }

    /**
     * The stars at a flier spare whoever is on the ground under it: the flier's stars hit the column over their circles
     * at its height (from 3 below them), never 6 blocks lower. A pig stands under the flier: the stars aim at every
     * player, so a player there would get stars of its own, and a hit from the flier's star on the same tick would be
     * swallowed by the immunity of its own. In a batch of its own (stars fall on every player within 40 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_air_stars_ground", skyAccess = true)
    public static void starsAtAFlierSpareTheGround(GameTestHelper h) {
        ServerPlayer flier = flier(h, new Vec3(8.5, 8, 8.5));
        net.minecraft.world.entity.animal.Pig pig = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new Vec3(8.5, 2, 8.5));
        NebulaLeviathan boss = leviathan(h, new BlockPos(8, 9, 14), 1);
        boss.setNoAi(true);
        target(h, boss, flier);
        AiRuleTests.idle(boss);
        float[] up = tracker(h, boss, flier);
        BossAttack rain = boss.attack("star_rain");
        h.runAfterDelay(START, () -> {
            up[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(rain, flier);
        });
        h.runAfterDelay(START + rain.duration() + 3, () -> {
            h.assertTrue(up[0] > 0, "the stars hit the flier");
            h.assertTrue(pig.isAlive() && pig.getHealth() == pig.getMaxHealth() && pig.getLastDamageSource() == null,
                    "the pig on the ground under the flier was not hit: " + pig.getHealth() + ", " + pig.getLastDamageSource());
            pig.discard();
            done(h, boss, flier);
            h.succeed();
        });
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

    /**
     * The tail's sweep through real damage immunity (test players count it down): the player standing in its cone was
     * hit harder 8 ticks before the sweep's impact, so its immunity swallows the sweep on the impact tick; the whip tries
     * again on its next active ticks and lands once the immunity is over (10 ticks after that hit), once, for its damage.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_tail_immunity")
    public static void tailWhipLandsThroughImmunity(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100); // the earlier hit never kills
        p.setHealth(p.getMaxHealth());
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack whip = boss.attack("tail_whip");
        int impact = START + 1 + whip.impactTick();
        float tail = (float) (NebulaLeviathan.TAIL_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(whip, p);
        });
        h.runAfterDelay(impact - 8, () -> h.assertTrue(p.hurt(p.damageSources().generic(), tail + 1), "the earlier, harder hit landed"));
        h.runAfterDelay(impact, () -> {
            h.assertTrue(p.invulnerableTime > 10, "the sweep's impact came within the immunity: " + p.invulnerableTime);
            CoreTests.eq(h, 0f, dealt[0], "the immunity swallowed the sweep on its impact");
        });
        h.runAfterDelay(START + whip.duration() + 3, () -> {
            h.assertTrue(Math.abs(dealt[0] - tail) < 0.05f, "the sweep was tried again and landed once: " + dealt[0] + ", expected " + tail);
            done(h, boss, p);
            h.succeed();
        });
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

    /**
     * The burrow's burst throws its victims up and out of its circle, never straight up onto the leviathan rising there
     * (a hazard has no knockback of its own): the player it aimed at (on the circle's middle) and one beside the middle
     * both come down outside {@link NebulaLeviathan#BURROW_RADIUS}, the one beside it away from the middle. Test players
     * have no physics: where each lands is followed from the velocity the burst left ({@code SafePush.landing}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_burrow_throw")
    public static void burrowThrowsVictimsOutOfItsCircle(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer beside = Bosses2Tests.survivalPlayer(h, FAR.add(1.2, 0, 0));
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        tracker(h, boss, beside);
        BossAttack burrow = boss.attack("burrow_dive");
        Vec3[] centre = {null};
        h.runAfterDelay(START, () -> {
            for (ServerPlayer q : List.of(p, beside)) q.setDeltaMovement(Vec3.ZERO);
            boss.setNoAi(false);
            boss.forceAttack(burrow, p);
        });
        h.runAfterDelay(START + 1 + burrow.impactTick() + NebulaLeviathan.BURROW_ACTIVE + 1, () -> {
            centre[0] = p.position(); // the circle is under the player it aimed at (test players do not move)
            for (ServerPlayer q : List.of(p, beside)) {
                Vec3 v = q.getDeltaMovement();
                h.assertTrue(v.y > 0.5, "thrown up: " + v);
                Vec3 land = com.celestialascent.boss.SafePush.landing(q, v);
                double out = Math.hypot(land.x - centre[0].x, land.z - centre[0].z);
                h.assertTrue(out > NebulaLeviathan.BURROW_RADIUS + 0.5, (q == p ? "the target" : "the one beside it")
                        + " lands outside the burrow's circle: " + out + " from its middle, velocity " + v);
            }
            h.assertTrue(beside.getDeltaMovement().x > 0.1, "the one beside the middle is thrown away from it: " + beside.getDeltaMovement());
            done(h, boss, p, beside);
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

    /**
     * Left deep in blocks (loaded surfacing inside a stone shaft 45 blocks high, as after a reload mid-burrow under a
     * mountain), the leviathan never stops inside them: when its rise gives up ({@link NebulaLeviathan#SURFACE_LIMIT}
     * ticks, 40 blocks) it is set down on the ground at its home, free of blocks. No AI: nothing else moves it. Its own
     * batch: the shaft rises high over the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_surface_limit")
    public static void surfacingNeverEndsInBlocks(GameTestHelper h) {
        List<BlockPos> shaft = new ArrayList<>();
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int x = 6; x <= 10; x++) {
            for (int z = 2; z <= 6; z++) {
                for (int y = 2; y <= 46; y++) {
                    BlockPos at = h.absolutePos(new BlockPos(x, y, z));
                    h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), quiet);
                    shaft.add(at);
                }
            }
        }
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        NebulaLeviathan boss = Stars.LEVIATHAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", 1);
        tag.putBoolean("IntroDone", true);
        tag.put("Home", net.minecraft.nbt.NbtUtils.writeBlockPos(h.absolutePos(LEV_ON)));
        tag.putDouble("SurfaceTo", floorY(h) + 1);
        boss.load(tag);
        Vec3 in = h.absoluteVec(new Vec3(8.5, 3, 4.5));
        boss.moveTo(in.x, in.y, in.z, 0, 0);
        boss.setNoAi(true);
        h.getLevel().addFreshEntity(boss);
        h.runAfterDelay(3, () -> h.assertTrue(boss.surfacing() && !h.getLevel().noCollision(boss), "it surfaces inside the shaft"));
        h.runAfterDelay(NebulaLeviathan.SURFACE_LIMIT + 10, () -> {
            h.assertFalse(boss.surfacing(), "its rise is over");
            h.assertTrue(h.getLevel().noCollision(boss), "free of blocks: " + boss.position());
            Vec3 home = Vec3.atBottomCenterOf(boss.home());
            h.assertTrue(Math.hypot(boss.getX() - home.x, boss.getZ() - home.z) < 1e-6, "set down at its home: " + boss.position() + ", home " + home);
            h.assertTrue(Math.abs(boss.getY() - floorY(h)) < 1e-6, "on the ground there: " + (boss.getY() - floorY(h)));
            boss.discard();
            int q = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos p : shaft) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), q);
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
     * around a player standing on it; its rock tumbles down within the clients' cap of effects a boss (at most three a
     * batch). Once the leviathan has died, the island is exactly as before. In a batch of its own: the island reaches past
     * the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "leviathan_rim", skyAccess = true)
    public static void rimBreaksAwayAndIsRestored(GameTestHelper h) {
        forceAround(h);
        double r = 7.5;
        List<BlockPos> island = island(h, r, true);
        Map<BlockPos, BlockState> before = snapshot(h, island);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        ServerPlayer onRim = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 15.3));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> {
            stand(p);
            stand(onRim);
        });
        BlockPos rimTop = h.absolutePos(new BlockPos(1, ISLAND_TOP, 8));        // the west edge, 7 from the middle
        BlockPos inner = h.absolutePos(new BlockPos(8, ISLAND_TOP, 8));
        BlockPos bridge = h.absolutePos(new BlockPos(18, ISLAND_TOP, 8));
        BlockPos spared = h.absolutePos(new BlockPos(8, ISLAND_TOP, 15));       // under the player on the rim
        clock.at(START, () -> {
            h.assertFalse(boss.rimColumns().isEmpty(), "the island has a rim");
            h.assertTrue(boss.rimColumns().contains(rimTop), "its west edge is rim");
            h.assertTrue(boss.rimColumns().contains(spared), "the column under the player on the rim is rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        // The stage change begins on the leviathan's next tick; the rim waits for whom its shockwave threw to come down.
        clock.at(START + NebulaLeviathan.RIM_START - 1, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3 has begun");
            h.assertFalse(h.getLevel().getBlockState(rimTop).isAir(), "the rim still stands while the shockwave's throw lasts");
        });
        boolean[] ringSeen = {false};
        h.onEachTick(() -> { // the stage change begins in its AI step, a tick or two after the hit
            double ring = CelestialBoss.SHOCKWAVE_RADIUS + boss.getBbWidth() / 2;
            if (boss.runningFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.POOL
                    && f.spec().has(com.celestialascent.core.Fx2.SPREAD) && Math.abs(f.spec().width() - ring) < 1e-4
                    && f.spec().material() == com.celestialascent.core.Fx2.Material.NEBULA)) ringSeen[0] = true;
        });
        int[] most = {0, 0}; // the most effects it ran at once as its rim broke, and of them the rim's falling rock
        h.onEachTick(() -> {
            most[0] = Math.max(most[0], boss.runningFx().size());
            most[1] = Math.max(most[1], (int) boss.runningFx().stream().filter(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.DEBRIS
                    && com.celestialascent.core.Fx2Shapes.debrisPiece(f.spec()) == com.celestialascent.core.Fx2.Piece.ROCK).count());
        });
        clock.at(START + NebulaLeviathan.RIM_START, () -> h.assertTrue(ringSeen[0],
                "its own ring of nebula raced out as the stage change began (no framework ground ring)"));
        clock.at(START + NebulaLeviathan.RIM_START + 3, () -> h.assertTrue(boss.runningFx().stream().anyMatch(f ->
                        f.spec().kind() == com.celestialascent.core.Fx2.Kind.DEBRIS
                        && com.celestialascent.core.Fx2Shapes.debrisPiece(f.spec()) == com.celestialascent.core.Fx2.Piece.ROCK
                        && Math.abs(f.spec().from().y - f.spec().to().y - 0.5 - NebulaLeviathan.RIM_FALL) < 1e-6),
                "rock breaks off the rim and tumbles down into the void"));
        clock.at(START + 2 + rimDone(), () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            for (int y = 0; y < 3; y++) h.assertTrue(h.getLevel().getBlockState(rimTop.below(y)).isAir(), "the rim column broke away, block " + y);
            h.assertFalse(h.getLevel().getBlockState(inner).isAir(), "the island inside stays");
            h.assertFalse(h.getLevel().getBlockState(bridge).isAir(), "the thin bridge stays");
            h.assertFalse(h.getLevel().getBlockState(spared).isAir(), "the rim under the player on it stays");
            h.assertTrue(boss.arena().count() > 0, "the rim's edits are recorded");
            h.assertTrue(boss.riftSpots().isEmpty(), "no rifts: the arena took every column");
            h.assertTrue(most[1] <= NebulaLeviathan.RIM_ROCK_GROUPS * NebulaLeviathan.RIM_BATCHES && most[0] < com.celestialascent.core.FxStore.MAX_PER_ENTITY,
                    "its rim's rock within the clients' cap of effects a boss: " + most[1] + " rock of " + most[0] + " effects at once");
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + 10, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        clock.at(START + CelestialBoss.TRANSITION_TICKS + 14 + CelestialBoss.DEATH_TICKS, () -> {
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

    /** Ticks from the stage change to the rim's last batch, and one more. */
    private static int rimDone() {
        return NebulaLeviathan.RIM_START + (NebulaLeviathan.RIM_BATCHES - 1) * NebulaLeviathan.RIM_BATCH_GAP + 1;
    }

    /**
     * A test player standing (test players have no physics): on the ground, still (a push's velocity cleared), healed.
     * Standing, it is no creature in the air the rim's batches would keep a landing spot for.
     */
    private static void stand(ServerPlayer p) {
        p.setOnGround(true);
        p.setDeltaMovement(Vec3.ZERO);
        p.setHealth(p.getMaxHealth());
    }

    /** The island tests' end, however their island test ended: the leviathan (its arena restored), players, island, drops, chunks. */
    private static void islandDone(GameTestHelper h, NebulaLeviathan boss, List<BlockPos> island, ServerPlayer... players) {
        done(h, boss, players);
        AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
        clearDrops(h, around);
        for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
        clearIsland(h, island);
        unforce(h.getLevel());
    }

    @AfterBatch(batch = "leviathan_rim_landing")
    public static void afterRimLanding(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "leviathan_rim_hanging")
    public static void afterRimHanging(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "leviathan_edge_tide")
    public static void afterEdgeTide(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "leviathan_edge_devour")
    public static void afterEdgeDevour(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "leviathan_edge_whip")
    public static void afterEdgeWhip(ServerLevel level) {
        unforce(level);
    }

    /**
     * The rim waits for the stage change's shockwave to set down whom it threw (thrown {@link CelestialBoss#SHOCKWAVE_KNOCKBACK}
     * away and 0.35 of that up, a player comes back down to its level after the ticks worked out here), then breaks in
     * batches that all fall within the stage change in both scene modes: the cinematic 70 ticks and the plain 30. A scene
     * of n ticks takes the AI ticks 0 to n - 1 from its start, and a {@code later(n)} runs after AI tick n, when the
     * leviathan acts again: the last batch comes at n - 1 at the latest.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MECHANICS)
    public static void rimBatchesFitTheStageChange(GameTestHelper h) {
        double y = 0, vy = 0.35 * CelestialBoss.SHOCKWAVE_KNOCKBACK;
        int flight = 0;
        do {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            flight++;
        } while (y > 0 && flight < 200);
        int first = NebulaLeviathan.RIM_START, last = rimDone() - 1;
        h.assertTrue(first > flight, "the first batch (" + first + ") comes after the shockwave's throw has come down (" + flight + ")");
        h.assertTrue(last <= CelestialBoss.TRANSITION_TICKS_PLAIN - 1, "the last batch (" + last + ") within the plain stage change");
        h.assertTrue(last <= CelestialBoss.TRANSITION_TICKS - 1, "the last batch (" + last + ") within the cinematic stage change");
        h.succeed();
    }

    /** The config before rimBreaksWithinThePlainStageChange changed it, or null. */
    private static Boolean rimScenesBefore;

    @AfterBatch(batch = "leviathan_rim_plain")
    public static void afterRimPlain(ServerLevel level) {
        if (rimScenesBefore != null) ModConfig.CINEMATIC_SCENES.set(rimScenesBefore);
        rimScenesBefore = null;
        unforce(level);
    }

    /**
     * With cinematic scenes off (the plain 30-tick stage change), the whole rim has broken away by the first tick the
     * leviathan is out of its stage change. In a batch of its own: the config is global, and the island.
     * <p>Everything is timed by the leviathan's own ticks, and the timeout leaves room for a late start: the GameTest
     * server ticks as fast as it can, while the entity sections of a far, freshly loaded spot of the grid load
     * asynchronously in wall-clock time (most likely the cause), so the boss may start ticking a hundred and more test
     * ticks late (seen after the phase-3 merge: 54 boss ticks in 200 test ticks, the health never set).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 500, batch = "leviathan_rim_plain", skyAccess = true)
    public static void rimBreaksWithinThePlainStageChange(GameTestHelper h) {
        rimScenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BlockPos west = h.absolutePos(new BlockPos(1, ISLAND_TOP, 8)), east = h.absolutePos(new BlockPos(15, ISLAND_TOP, 8));
        boolean[] began = {false}, hurt = {false};
        int[] transition = {0};
        List<String> after = new ArrayList<>();
        h.onEachTick(() -> {
            stand(p);
            // Brought to stage 3 only once it has really ticked (its first AI ticks done): a far, freshly loaded spot of the
            // GameTest grid may start its entities late.
            if (!hurt[0] && boss.tickCount >= START) {
                hurt[0] = true;
                boss.setHealth(boss.getMaxHealth() * 0.3f);
            }
            if (boss.inTransition()) {
                began[0] = true;
                transition[0]++;
            } else if (began[0] && after.isEmpty()) {
                after.add("west " + (h.getLevel().getBlockState(west).isAir() ? "gone" : "standing"));
                after.add("east " + (h.getLevel().getBlockState(east).isAir() ? "gone" : "standing"));
            }
        });
        h.succeedWhen(() -> {
            h.assertFalse(after.isEmpty(), "the plain stage change is over (ticks " + boss.tickCount + ", stage " + boss.phase()
                    + ", health " + boss.getHealth() / boss.getMaxHealth() + ", scene " + boss.scene() + ", transition ticks " + transition[0] + ")");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, transition[0], "ticks of the plain stage change");
            CoreTests.eq(h, List.of("west gone", "east gone"), after, "the rim the first tick after the plain stage change");
            if (rimScenesBefore != null) ModConfig.CINEMATIC_SCENES.set(rimScenesBefore);
            rimScenesBefore = null;
            islandDone(h, boss, island, p);
        });
    }

    /**
     * A player in the air (thrown, jumping) is followed to where it will come down: a rim column within
     * {@link NebulaLeviathan#RIM_LAND_SPARE} of that spot is spared, though the player is far from it now (8 blocks over
     * the island, beyond the reach of the "somebody near" check). Test players have no physics: it is held in mid-flight,
     * drifting west, so each batch sees it there. The rim on the far side breaks as ever, also where a bee and a phantom
     * hovering in the same way would "come down": fliers do not fall, and keep no rim standing. In a batch of its own:
     * the island.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_rim_landing", skyAccess = true)
    public static void rimSparesWhereAFlungPlayerWillLand(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        Vec3 flungRel = new Vec3(4.5, ISLAND_TOP + 9, 8.5), flungAt = h.absoluteVec(flungRel), drift = new Vec3(-0.25, 0, 0);
        ServerPlayer flung = Bosses2Tests.survivalPlayer(h, flungRel);
        // Fliers held the same way over the east and north edges, drifting out: their "landing" lies on the rim there.
        Vec3 beeRel = new Vec3(12.5, ISLAND_TOP + 9, 8.5), beeAt = h.absoluteVec(beeRel), beeDrift = new Vec3(0.25, 0, 0);
        Vec3 phantomRel = new Vec3(8.5, ISLAND_TOP + 9, 4.5), phantomAt = h.absoluteVec(phantomRel), phantomDrift = new Vec3(0, 0, -0.25);
        net.minecraft.world.entity.animal.Bee bee = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.BEE, beeRel);
        net.minecraft.world.entity.monster.Phantom phantom = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PHANTOM, phantomRel);
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> {
            stand(p);
            flung.teleportTo(flungAt.x, flungAt.y, flungAt.z);
            flung.setDeltaMovement(drift);
            flung.setOnGround(false);
            flung.setHealth(flung.getMaxHealth());
            bee.teleportTo(beeAt.x, beeAt.y, beeAt.z);
            bee.setDeltaMovement(beeDrift);
            bee.setNoGravity(false);
            phantom.teleportTo(phantomAt.x, phantomAt.y, phantomAt.z);
            phantom.setDeltaMovement(phantomDrift);
            phantom.setNoGravity(false);
            phantom.clearFire();
        });
        BlockPos west = h.absolutePos(new BlockPos(1, ISLAND_TOP, 8)), east = h.absolutePos(new BlockPos(15, ISLAND_TOP, 8));
        BlockPos north = h.absolutePos(new BlockPos(8, ISLAND_TOP, 1));
        clock.at(START, () -> {
            Vec3 land = NebulaLeviathan.landing(flung, west.getY() + 1);
            h.assertTrue(land != null && Math.hypot(land.x - west.getX() - 0.5, land.z - west.getZ() - 0.5) < 1.5,
                    "the flung player comes down on the west rim: " + land + ", rim at " + west);
            h.assertTrue(boss.rimColumns().contains(west) && boss.rimColumns().contains(east) && boss.rimColumns().contains(north),
                    "the west, east and north edges are rim");
            for (net.minecraft.world.entity.Mob m : List.of(bee, phantom)) {
                Vec3 fall = NebulaLeviathan.landing(m, west.getY() + 1);
                BlockPos under = m == bee ? east : north;
                h.assertTrue(fall != null && Math.hypot(fall.x - under.getX() - 0.5, fall.z - under.getZ() - 0.5) < NebulaLeviathan.RIM_LAND_SPARE,
                        m.getType().getDescriptionId() + " would \"come down\" by the rim at " + under + ": " + fall);
            }
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(START + 2 + rimDone(), () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            for (int y = 0; y < 3; y++) h.assertFalse(h.getLevel().getBlockState(west.below(y)).isAir(), "the rim where it will land stays, block " + y);
            h.assertTrue(h.getLevel().getBlockState(east).isAir(), "the rim under the hovering bee broke away");
            h.assertTrue(h.getLevel().getBlockState(north).isAir(), "the rim under the hovering phantom broke away");
            bee.discard();
            phantom.discard();
            islandDone(h, boss, island, p, flung);
            h.succeed();
        });
    }

    /**
     * A rim column something hangs on (an item frame on its outer face) is spared, so the frame and its item do not drop
     * into the void; the rim on the far side breaks as ever. In a batch of its own: the island.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_rim_hanging", skyAccess = true)
    public static void rimSparesWhatHangsOnIt(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> stand(p));
        BlockPos west = h.absolutePos(new BlockPos(1, ISLAND_TOP, 8)), east = h.absolutePos(new BlockPos(15, ISLAND_TOP, 8));
        // On the west face of the edge column, a block under its top, over the void.
        net.minecraft.world.entity.decoration.ItemFrame frame = new net.minecraft.world.entity.decoration.ItemFrame(h.getLevel(),
                west.below().west(), net.minecraft.core.Direction.WEST);
        frame.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        h.getLevel().addFreshEntity(frame);
        clock.at(START, () -> {
            h.assertTrue(frame.survives(), "the frame hangs on the rim");
            h.assertTrue(boss.rimColumns().contains(west) && boss.rimColumns().contains(east), "the west and east edges are rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(START + 2 + rimDone(), () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            for (int y = 0; y < 3; y++) h.assertFalse(h.getLevel().getBlockState(west.below(y)).isAir(), "the column the frame hangs on stays, block " + y);
            h.assertTrue(frame.isAlive() && frame.survives() && frame.getItem().is(net.minecraft.world.item.Items.DIAMOND), "the frame and its item are still there");
            h.assertTrue(h.getLevel().getBlockState(east).isAir(), "the rim on the far side broke away");
            frame.discard();
            islandDone(h, boss, island, p);
            h.succeed();
        });
    }

    /**
     * No pull carries a player off the island (the coordinator's rule: nothing of the leviathan's moves a player off solid
     * ground into the void). The leviathan hovers over the void 5 blocks past the island's east edge, a player stands on
     * that edge: the tide's pull waves (toward the ground under it, over the void) leave the player where it is, there
     * being no ground a step ahead; its push waves (toward the island's middle) push as ever. In a batch of its own. The
     * leviathan stands off the floor, in a chunk forced for the test: its entities can start ticking long after the test
     * began (the clock waits for it; the timeout has room for that).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 660, batch = "leviathan_edge_tide", skyAccess = true)
    public static void tidePullStopsAtTheEdge(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(15.5, 8.5));
        NebulaLeviathan boss = leviathan(h, onIsland(20.5, 8.5).add(0, 1, 0), 2);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack tide = boss.attack("gravity_tide");
        int impact = START + 1 + tide.impactTick();
        Map<Integer, Vec3> seen = new HashMap<>();
        h.onEachTick(() -> {
            seen.put((int) (clock.tick() - impact), p.getDeltaMovement());
            stand(p);
        });
        clock.at(START, () -> {
            h.assertTrue(Double.isNaN(ZoneGround.groundY(h.getLevel(), (int) Math.floor(p.getX() + 1), (int) Math.floor(p.getZ()), p.getY(), 16)),
                    "the void a step east of the player");
            boss.setNoAi(false);
            boss.forceAttack(tide, p);
        });
        clock.at(impact + 3 * NebulaLeviathan.TIDE_WAVE, () -> {
            int w = NebulaLeviathan.TIDE_WAVE;
            for (int k = 0; k < 3; k++) {
                Vec3 v = seen.get(k * w + w / 2);
                h.assertTrue(v != null, "wave " + k + " seen");
                if (NebulaLeviathan.tidePulls(k)) h.assertTrue(v.horizontalDistanceSqr() < 1e-12, "wave " + k + " pulled the player toward the void: " + v);
                else h.assertTrue(v.x < -0.05, "wave " + k + " pushed the player toward the island's middle: " + v);
            }
            boss.abortAttack();
            islandDone(h, boss, island, p);
            h.succeed();
        });
    }

    /**
     * The devour's circle (and so its inhale's pull) stays on the island when the leviathan hovers past its edge: its maw
     * reaches out over the void, and the circle is drawn back toward its target until there is ground under it. In a
     * batch of its own. The leviathan stands off the floor, in a chunk forced for the test: its entities can start ticking
     * long after the test began (flake run 4 of phase 3 step B: no tick within 260; the clock waits, the timeout has
     * room for that).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 600, batch = "leviathan_edge_devour", skyAccess = true)
    public static void devourCircleStaysOnTheIsland(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(12.5, 8.5));
        NebulaLeviathan boss = leviathan(h, onIsland(21.5, 8.5).add(0, 2, 0), 2);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> stand(p));
        BossAttack devour = boss.attack("devour");
        double top = h.absoluteVec(onIsland(0, 0)).y;
        clock.at(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(devour, p);
        });
        clock.at(START + 4, () -> {
            List<WarningZone> circle = zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.DEVOUR_RADIUS, false);
            CoreTests.eq(h, 1, circle.size(), "the swallowed circle shows");
            Vec3 c = circle.get(0).position();
            h.assertFalse(Double.isNaN(ZoneGround.groundY(h.getLevel(), (int) Math.floor(c.x), (int) Math.floor(c.z), c.y, 4)),
                    "the circle's centre is on the island: " + c);
            h.assertTrue(Math.abs(c.y - top) < 1e-6, "at the island's level: " + c.y + " vs " + top);
            boss.abortAttack();
            islandDone(h, boss, island, p);
            h.succeed();
        });
    }

    /**
     * No push carries a player off the island: a player on its east edge, swept by the tail from the island's middle
     * (thrown east, over the void), keeps its footing: the hit's own knockback (vanilla's, 0.4) and the throw (0.8) are
     * shortened until it comes down on the island ({@link SafePush}, on the velocity read the tick after: test players
     * have no physics); the hit lands and the throw's lift stays. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_edge_whip", skyAccess = true)
    public static void tailNeverThrowsOffTheIsland(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(14.5, 8.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        h.onEachTick(() -> p.setOnGround(true)); // standing: a hit's knockback lifts it (0.4); its velocity is kept to be read
        BossAttack whip = boss.attack("tail_whip");
        clock.at(START, () -> {
            dealt[0] = 0;
            p.setDeltaMovement(Vec3.ZERO);
            boss.setNoAi(false);
            boss.forceAttack(whip, p);
        });
        clock.at(START + whip.duration() + 3, () -> {
            h.assertTrue(dealt[0] > 0, "the tail hit the player");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(SafePush.landsOnGround(p, v), "it comes down on the island: " + v + " from " + p.position());
            h.assertTrue(v.horizontalDistance() < 0.5, "the throw and the knockback were shortened (in full 1.2): " + v);
            h.assertTrue(v.y > 0.25, "the throw's lift stays: " + v);
            islandDone(h, boss, island, p);
            h.succeed();
        });
    }

    @AfterBatch(batch = "leviathan_edge_guard")
    public static void afterEdgeGuard(ServerLevel level) {
        unforce(level);
    }

    /**
     * A hit's own knockback (vanilla's 0.4 out and 0.4 up from the ground), on the velocity it sets (test players have no
     * physics), by the framework's {@code BossKnockback} (which replaced the leviathan's own EdgeGuard):
     * <ul>
     *   <li>a plain hit of the leviathan, from the island's middle, on a player at the east edge: shortened, so it comes
     *       down on the island;</li>
     *   <li>the same hit on a player well inside the island: vanilla's 0.4, unchanged;</li>
     *   <li>a zombie's hit on a player at the west edge, toward the void: unchanged (not the leviathan's);</li>
     *   <li>a hit from right over a player at the south edge (as its burst comes up under its victim), which vanilla
     *       gives a random direction: 16 times, it always comes down on the island.</li>
     * </ul>
     * In a batch of its own: the island.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "leviathan_edge_guard", skyAccess = true)
    public static void knockbackNeverThrowsOffTheIsland(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        ServerPlayer east = Bosses2Tests.survivalPlayer(h, onIsland(14.5, 8.5));
        ServerPlayer inside = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 5.5));
        ServerPlayer west = Bosses2Tests.survivalPlayer(h, onIsland(2.5, 8.5));
        ServerPlayer south = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 14.5));
        ServerPlayer[] all = {east, inside, west, south};
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        net.minecraft.world.entity.monster.Zombie zombie = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, onIsland(5.5, 8.5));
        zombie.setNoAi(true);
        h.onEachTick(() -> {
            for (ServerPlayer p : all) p.setOnGround(true);
        });
        clock.at(START, () -> {
            for (ServerPlayer p : all) p.setDeltaMovement(Vec3.ZERO);
            boss.hitTarget(east, 1);
            Vec3 v = east.getDeltaMovement();
            h.assertTrue(SafePush.landsOnGround(east, v), "the edge player comes down on the island: " + v);
            h.assertTrue(v.x > 0 && v.horizontalDistance() < 0.4 - 1e-6, "its knockback shortened, away from the leviathan: " + v);

            boss.hitTarget(inside, 1);
            v = inside.getDeltaMovement();
            h.assertTrue(Math.abs(v.horizontalDistance() - 0.4) < 1e-6 && v.z < 0 && Math.abs(v.y - 0.4) < 1e-6, "over ground vanilla's knockback: " + v);

            west.hurt(h.getLevel().damageSources().mobAttack(zombie), 1);
            v = west.getDeltaMovement();
            h.assertTrue(Math.abs(v.horizontalDistance() - 0.4) < 1e-6 && v.x < 0, "a zombie's knockback is not the leviathan's to change: " + v);

            Vec3 over = south.position().add(0, 3, 0);
            boss.setPos(over.x, over.y, over.z);
            for (int k = 0; k < 16; k++) {
                south.setDeltaMovement(Vec3.ZERO);
                south.invulnerableTime = 0; // a fresh hit each time: one probe of vanilla's random direction per hit
                south.setHealth(south.getMaxHealth());
                boss.hitTarget(south, 1);
                v = south.getDeltaMovement();
                h.assertTrue(SafePush.landsOnGround(south, v), "a hit from right over it, try " + k + ": " + v);
            }
            zombie.discard();
            islandDone(h, boss, island, all);
            h.succeed();
        });
    }

    @AfterBatch(batch = "leviathan_edge_airborne")
    public static void afterEdgeAirborne(ServerLevel level) {
        unforce(level);
    }

    /**
     * Where a test player (no physics of its own) moving off with {@code v} from {@code from} comes down to the level
     * {@code y}, followed as vanilla moves a player in the air: it moves by its velocity, then loses 0.08 of its vertical
     * speed and keeps 0.98 of it and 0.91 of its horizontal speed. Null if it never comes down within 200 ticks.
     */
    private static Vec3 comeDown(Vec3 from, Vec3 v, double y) {
        double px = from.x, py = from.y, pz = from.z, vx = v.x, vy = v.y, vz = v.z;
        for (int t = 0; t < 200; t++) {
            px += vx;
            py += vy;
            pz += vz;
            if (py <= y) return new Vec3(px, y, pz);
            vy = (vy - 0.08) * 0.98;
            vx *= 0.91;
            vz *= 0.91;
        }
        return null;
    }

    /**
     * A victim in the air at the edge (mid-jump: not on the ground, 1.2 blocks up, falling at 0.3) is followed down to
     * the island's level, not judged at its height: hit by a plain hit of the leviathan from the island's middle (the
     * west edge) and swept by its tail (the east edge), its velocity, followed down to the island's level, comes down on
     * the island. Their full knockback (and throw) would land past the edge. In a batch of its own: the island.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_edge_airborne", skyAccess = true)
    public static void airborneVictimsAtTheEdgeComeDownOnTheIsland(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        double level = h.absoluteVec(onIsland(0, 0)).y;
        Vec3 westAt = h.absoluteVec(onIsland(1.8, 8.5).add(0, 1.2, 0)), eastAt = h.absoluteVec(onIsland(15.2, 8.5).add(0, 1.2, 0));
        Vec3 falling = new Vec3(0, -0.3, 0);
        ServerPlayer west = Bosses2Tests.survivalPlayer(h, onIsland(1.8, 8.5).add(0, 1.2, 0));
        ServerPlayer east = Bosses2Tests.survivalPlayer(h, onIsland(15.2, 8.5).add(0, 1.2, 0));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        target(h, boss, east);
        AiRuleTests.idle(boss);
        float[] eastDealt = tracker(h, boss, east);
        boolean[] eastHit = {false};
        h.onEachTick(() -> {
            // Held mid-jump until the tail's sweep lands on it; then its velocity is left to be read.
            if (eastDealt[0] > 0) eastHit[0] = true;
            if (eastHit[0]) return;
            east.teleportTo(eastAt.x, eastAt.y, eastAt.z);
            east.setDeltaMovement(falling);
            east.setOnGround(false);
        });
        BossAttack whip = boss.attack("tail_whip");
        clock.at(START, () -> {
            h.assertTrue(Double.isNaN(ZoneGround.groundY(h.getLevel(), (int) Math.floor(westAt.x - 1.4), (int) Math.floor(westAt.z), level, 4))
                    && Double.isNaN(ZoneGround.groundY(h.getLevel(), (int) Math.floor(eastAt.x + 1.4), (int) Math.floor(eastAt.z), level, 4)),
                    "a full knockback (1.4 blocks out from 1.2 up) would land over the void on both sides");
            west.teleportTo(westAt.x, westAt.y, westAt.z);
            west.setDeltaMovement(falling);
            west.setOnGround(false);
            boss.hitTarget(west, 1);
            Vec3 v = west.getDeltaMovement();
            Vec3 down = comeDown(west.position(), v, level);
            h.assertTrue(west.getHealth() < west.getMaxHealth(), "the plain hit landed");
            h.assertTrue(down != null && !Double.isNaN(ZoneGround.groundY(h.getLevel(), (int) Math.floor(down.x), (int) Math.floor(down.z), level, 4)),
                    "the plain hit's knockback comes down on the island: " + v + " -> " + down);
            west.setHealth(west.getMaxHealth());
            eastDealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(whip, east);
        });
        clock.at(START + whip.duration() + 3, () -> {
            h.assertTrue(eastHit[0], "the tail swept the player in the air");
            Vec3 v = east.getDeltaMovement();
            Vec3 down = comeDown(east.position(), v, level);
            h.assertTrue(down != null && !Double.isNaN(ZoneGround.groundY(h.getLevel(), (int) Math.floor(down.x), (int) Math.floor(down.z), level, 4)),
                    "the tail's throw and knockback come down on the island: " + v + " from " + east.position() + " -> " + down);
            islandDone(h, boss, island, west, east);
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
     * B2b (decision A2): on ground with no void edge within reach (a disc of radius 27.5: no rim), stage 3 opens the
     * rifts on a ring of the ground round home, one per stretch of the rim, 14 to 20 blocks out on the floor's top; they
     * are hazards, no arena edit, and strike whoever stands in one after the stage change.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "leviathan_rift_ring", skyAccess = true)
    public static void flatGroundOpensRiftsOnARing(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 27.5, false);
        TrialTestKit.afterTest(h, () -> { // pass or fail: a floating island left behind would give the next test ground
            clearIsland(h, island);
            unforce(h.getLevel());
        });
        Map<BlockPos, BlockState> before = snapshot(h, island);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        // Standing still as stand() does, but without its healing: a tick's callbacks run in no fixed order, and a heal
        // before the tracker's would erase the hit it has to count (the tracker heals the player itself).
        h.onEachTick(() -> {
            p.setOnGround(true);
            p.setDeltaMovement(Vec3.ZERO);
        });
        Vec3[] rift = {null};
        boolean[] hazardHit = {false}; // what struck it was a hazard of the leviathan's (the rift), not one of its attacks
        h.onEachTick(() -> {
            DamageSource src = p.getLastDamageSource();
            if (rift[0] != null && src != null && src.getEntity() == boss && src.is(com.celestialascent.boss.BossHazardDamage.TYPE)) hazardHit[0] = true;
        });
        clock.at(START, () -> {
            h.assertTrue(boss.rimColumns().isEmpty(), "no void edge within reach: no rim");
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, boss.riftRing().size(), "a ring spot per stretch of the rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(START + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3 has begun");
            List<BlockPos> spots = boss.riftSpots();
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, spots.size(), "the ring's rifts opened");
            BlockPos home = boss.home();
            for (BlockPos s : spots) {
                double d = Math.hypot(s.getX() - home.getX(), s.getZ() - home.getZ());
                h.assertTrue(d >= NebulaLeviathan.RIFT_RING_MIN - 1 && d <= NebulaLeviathan.RIFT_RING_MAX + 1, "a rift " + d + " out");
                h.assertTrue(h.getLevel().getBlockState(s).is(Blocks.STONE_BRICKS) && h.getLevel().getBlockState(s.above()).isAir(),
                        "a rift on the floor's top at " + h.relativePos(s));
            }
            CoreTests.eq(h, spots.size(), zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(), "a steady zone on each rift");
            CoreTests.eq(h, 0, boss.arena().count(), "rifts are no arena edit");
            h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.hint.nebula_rifts"), "the ring's own hint (coordinator answer 2)");
            rift[0] = Vec3.atBottomCenterOf(spots.get(0).above());
            dealt[0] = 0; // as arenaChangesOffFallsBack: only what comes after this counts
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no strike during the stage change");
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the rift struck the player standing in it");
            h.assertTrue(hazardHit[0], "the strike was a hazard's (the rift's)");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "island blocks that differ");
            AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
            for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
            h.succeed(); // the island goes with the test's end (afterTest above)
        });
    }

    /** B2b: over nothing (no ground within reach of home) stage 3 still opens no rift. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_rift_ring_void")
    public static void noGroundOpensNoRifts(GameTestHelper h) {
        NebulaLeviathan boss = leviathan(h, new Vec3(8.5, 40, 8.5), 0); // 39 above the test floor
        BossClock clock = BossClock.of(h, boss);
        AiRuleTests.idle(boss);
        clock.at(5, () -> {
            h.assertTrue(boss.riftRing().isEmpty(), "no ground: no ring");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(10, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3 has begun");
            CoreTests.eq(h, List.of(), boss.riftSpots(), "no rifts");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * B2b (Task 7 fix): a ray stops at a step or a gap, so the ring never lands on ground beyond one (a neighbouring floor,
     * a wall's top). On the ring test's island one stretch's ray meets a step 2 blocks up from 10 blocks out (beyond the
     * tolerance of {@link NebulaLeviathan#RIFT_RING_STEP}), another's a gap 2 blocks wide 10 and 11 blocks out with the
     * island going on behind it: neither stretch gets a spot, every other one gets one, on the island's top. Its own
     * batch: the island reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "leviathan_rift_ring_stop", skyAccess = true)
    public static void aStepOrAGapStopsARingRay(GameTestHelper h) {
        List<BlockPos> island = island(h, 27.5, false);
        List<BlockPos> step = new ArrayList<>();
        NebulaLeviathan[] boss = {null};
        TrialTestKit.afterTest(h, () -> { // pass or fail: the island, its step and the boss go with the test
            if (boss[0] != null) boss[0].discard();
            clearIsland(h, step);
            clearIsland(h, island);
        });
        int stepStretch = 7, gapStretch = 1; // the rays at 45 and -135 degrees
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos top = new BlockPos((int) Math.floor(ISLAND_X), ISLAND_TOP, (int) Math.floor(ISLAND_Z)); // the top under home
        for (int dx = -28; dx <= 28; dx++) {
            for (int dz = -28; dz <= 28; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 27.5) continue; // off the island
                if (offStretch(dx, dz, stepStretch) <= 10 && d >= 9.5) {
                    for (int up = 1; up <= 2; up++) {
                        BlockPos p = h.absolutePos(top.offset(dx, up, dz));
                        h.getLevel().setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), quiet);
                        step.add(p);
                    }
                }
                if (offStretch(dx, dz, gapStretch) <= 10 && d >= 9.5 && d < 11.5) {
                    for (int down = 0; down <= 2; down++) h.getLevel().setBlock(h.absolutePos(top.offset(dx, -down, dz)), Blocks.AIR.defaultBlockState(), quiet);
                }
            }
        }
        boss[0] = leviathan(h, onIsland(ISLAND_X, ISLAND_Z).add(0, 1, 0), 0);
        BlockPos home = boss[0].home();
        List<BlockPos> ring = boss[0].riftRing();
        boss[0].discard();
        CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX - 2, ring.size(), "a spot on every stretch but the two whose ray a step or a gap stops");
        for (int k = 0; k < NebulaLeviathan.RIFTS_MAX; k++) {
            int stretch = k;
            long on = ring.stream().filter(s -> offStretch(s.getX() - home.getX(), s.getZ() - home.getZ(), stretch) < 15).count();
            CoreTests.eq(h, k == stepStretch || k == gapStretch ? 0L : 1L, on, "spots on stretch " + k);
        }
        int y = h.absolutePos(top).getY();
        for (BlockPos s : ring) {
            double d = Math.hypot(s.getX() - home.getX(), s.getZ() - home.getZ());
            h.assertTrue(s.getY() == y && d >= NebulaLeviathan.RIFT_RING_MIN - 1 && d <= NebulaLeviathan.RIFT_RING_MAX + 1,
                    "a spot on the island's top, " + d + " out, at " + h.relativePos(s));
        }
        h.succeed();
    }

    /** How many degrees the column {@code (dx, dz)} from home lies off the middle of the rim's stretch {@code k} (setRifts'). */
    private static double offStretch(int dx, int dz, int k) {
        double mid = -180 + (k + 0.5) * 360.0 / NebulaLeviathan.RIFTS_MAX;
        return Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - mid));
    }

    @AfterBatch(batch = "leviathan_rift_ring")
    public static void unforceRiftRing(ServerLevel level) {
        unforce(level);
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes. Stage 3's rim becomes nebula rifts (steady zones on it) that
     * never strike during the stage change but strike a player standing in one after it; a rift's zone outlives an attack
     * cut short (it belongs to no attack); and a reload keeps the rifts (their spots are saved and shown again). In a
     * batch of its own: the config is global.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "leviathan_arena_off", skyAccess = true)
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        forceAround(h);
        List<BlockPos> island = island(h, 7.5, false);
        Map<BlockPos, BlockState> before = snapshot(h, island);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        NebulaLeviathan[] boss = {leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0)};
        BossClock clock = new BossClock(h, () -> boss[0]);
        target(h, boss[0], p);
        AiRuleTests.idle(boss[0]);
        float[] dealt = tracker(h, () -> boss[0], p);
        Vec3[] rift = {null};
        int[] rifts = {0};
        clock.at(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.3f));
        clock.at(START + 4, () -> {
            List<WarningZone> zones = zones(h, boss[0], Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true);
            // What it was doing, should this fail again (it failed once in phase 3 step B, cause unknown).
            h.assertFalse(boss[0].riftSpots().isEmpty(), "the rim became rifts (phase " + boss[0].phase() + ", scene "
                    + boss[0].scene() + ", health " + boss[0].getHealth() + "/" + boss[0].getMaxHealth() + ", tick "
                    + boss[0].tickCount + ", lag " + clock.lag() + ", test tick " + h.getTick() + ", rim columns "
                    + boss[0].rimColumns().size() + ", home " + h.relativePos(boss[0].home()) + ", at "
                    + h.relativeVec(boss[0].position()) + ")");
            CoreTests.eq(h, boss[0].riftSpots().size(), zones.size(), "a steady zone on each rift");
            List<com.celestialascent.core.Fx2.Handle> swirls = boss[0].runningFx().stream().filter(f -> f.spec().has(com.celestialascent.core.Fx2.VORTEX)
                    && f.spec().ticks() == NebulaLeviathan.RIFT_TICKS).toList();
            CoreTests.eq(h, zones.size(), swirls.size(), "a swirl of nebula on each rift, for its whole time");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss[0].fxSent().size();
            boss[0].startSeenByPlayer(late);
            long got = boss[0].fxSent().subList(mark, boss[0].fxSent().size()).stream().filter(s -> s.player().equals(late.getUUID())
                    && s.payload().op() == com.celestialascent.boss.BossFxPayload.START && swirls.stream().anyMatch(f -> f.id() == s.payload().id())).count();
            CoreTests.eq(h, (long) swirls.size(), got, "a player who comes along later gets the rifts' swirls");
            h.getLevel().getServer().getPlayerList().remove(late);
            rifts[0] = zones.size();
            rift[0] = zones.get(0).position();
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
            dealt[0] = 0;
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no strike during the stage change");
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the rift struck the player standing in it after the stage change");
            Vec3 away = h.absoluteVec(onIsland(8.5, 8.5));
            p.teleportTo(away.x, away.y, away.z);
            boss[0].forceAttack("void_bite", p);
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 7, () -> {
            boss[0].abortAttack();
            CoreTests.eq(h, rifts[0], zones(h, boss[0], Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(),
                    "the rifts' zones outlived the attack cut short");
            List<BlockPos> spots = boss[0].riftSpots();
            boss[0] = reload(h, boss[0], p);
            CoreTests.eq(h, spots, boss[0].riftSpots(), "the rifts' spots after a reload");
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 35, () -> {
            // The old leviathan's zones stay on (a chunk unload calls no remove()): the reloaded one replaces them, once each.
            List<WarningZone> shown = zones(h, boss[0], Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true);
            CoreTests.eq(h, rifts[0], shown.size(), "the reloaded leviathan's rifts, one zone each (never doubled)");
            for (WarningZone z : shown) h.assertTrue(z.age() < 30, "a rift shown again by the reloaded leviathan (age " + z.age() + ")");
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 860, batch = "leviathan_fight", skyAccess = true)
    public static void realFightRestoresTheArena(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 10.5, false);
        Map<BlockPos, BlockState> before = snapshot(h, island);
        Vec3 stand = h.absoluteVec(onIsland(8.5, 8.5));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 8.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 12.5).add(0, 2, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        int fightEnd = 560;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            clock.at(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(stand.x, stand.y, stand.z); // the player stays in the middle; the leviathan circles it
                p.setOnGround(true);                     // standing there (test players have no physics)
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 320) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        clock.at(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the leviathan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(boss.arena().count() > 0, "the arena changed during the fight (the rim)");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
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

    // ------------------------------------------------------------------ stage b: the shield, the intro, the flare, the death

    /**
     * A hit a shield blocks whole: its knockback never reaches the blocker's screen. Vanilla's {@code hurt} marks the
     * victim (so the server sends it its new velocity) only for a hit that is not blocked whole; {@link
     * com.celestialascent.boss.BossKnockback} (which replaced the leviathan's EdgeGuard), which gives every leviathan hit's knockback its safe form, must not mark it either (it
     * did: a fully blocking player was pushed back 0.4 on screen). An open hit is marked and knocked back as vanilla's.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "leviathan_shield")
    public static void blockedHitIsNotPushedOnScreen(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0);
        boss.setNoAi(true);
        h.runAfterDelay(START, () -> {
            raiseShield(h, p, boss);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = false;
            h.assertTrue(boss.strike(p, NebulaLeviathan.BITE_DAMAGE), "a hit the shield blocks counts as landed");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "health after the blocked hit");
            h.assertTrue(p.getOffhandItem().getDamageValue() > 0, "the shield took the hit");
            h.assertFalse(p.hurtMarked, "a hit blocked whole: nothing sent to the blocker's screen (vanilla's way)");
            p.stopUsingItem();
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            p.invulnerableTime = 0;
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = false;
            h.assertTrue(boss.strike(p, 2), "an open hit");
            h.assertTrue(p.hurtMarked, "an open hit's knockback is sent to the player's screen");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(Math.abs(v.horizontalDistance() - 0.4) < 1e-6, "over ground vanilla's knockback: " + v);
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Raises a shield in the test player's off hand, facing that entity, until it blocks (as {@code Bosses2Tests}'s): a
     * raised shield blocks after 5 ticks of use, and the test player's connection, which would tick that use, never ticks.
     */
    private static void raiseShield(GameTestHelper h, ServerPlayer p, net.minecraft.world.entity.Entity facing) {
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
        p.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
        for (int i = 0; i < 5; i++) p.doTick();
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.FEET, facing.position());
        h.assertTrue(p.isBlocking(), "the player blocks with its shield");
    }

    /**
     * The intro: the rift opens behind it as the intro begins (a vortex of nebula, upright, behind it, facing the way it
     * faces), it uncoils on the clip's {@link NebulaLeviathan#INTRO_UNCOIL} shown {@link CelestialBoss#clipLag} ticks
     * behind the scene, and the rift closes from {@link NebulaLeviathan#introClose} and is gone (its effect over) before
     * the veterans' 40-tick intro would end, so it fits both intros.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "leviathan_intro", skyAccess = true)
    public static void introRiftOpensAndClosesOnTheClip(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        NebulaLeviathan boss = h.spawn(Stars.LEVIATHAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        CoreTests.eq(h, NebulaLeviathan.INTRO_UNCOIL + boss.clipLag(), boss.introUncoil(), "the uncoil: the clip's, shown its lag later");
        CoreTests.eq(h, NebulaLeviathan.INTRO_CLOSE + boss.clipLag(), boss.introClose(), "the rift closing: the clip's, shown its lag later");
        h.assertTrue(boss.introClose() + NebulaLeviathan.RIFT_SHUT < CelestialBoss.INTRO_TICKS_SEEN,
                "the rift is gone before the veterans' intro ends: " + (boss.introClose() + NebulaLeviathan.RIFT_SHUT));
        com.celestialascent.core.Fx2.Handle[] rift = {null};
        clock.at(3, () -> {
            CoreTests.eq(h, com.celestialascent.boss.BossScene.INTRO, boss.scene(), "the intro runs");
            rift[0] = boss.rift();
            h.assertTrue(rift[0].running(), "the rift opened");
            com.celestialascent.core.Fx2.Spec s = rift[0].spec();
            CoreTests.eq(h, com.celestialascent.core.Fx2.Kind.FUNNEL, s.kind(), "a vortex");
            CoreTests.eq(h, com.celestialascent.core.Fx2.Material.NEBULA, s.material(), "of nebula");
            Vec3 face = Vec3.directionFromRotation(0, boss.yBodyRot), mid = s.from().lerp(s.to(), 0.5);
            h.assertTrue(mid.subtract(boss.position()).dot(face.reverse()) > NebulaLeviathan.RIFT_BACK - 0.5, "behind it: " + mid);
            h.assertTrue(s.to().subtract(s.from()).normalize().dot(face) > 0.99, "upright, facing the way it faces");
        });
        clock.at(boss.introClose() - 1, () -> h.assertTrue(rift[0].running(), "the rift stands until it closes"));
        clock.at(boss.introClose() + NebulaLeviathan.RIFT_SHUT + 3, () -> {
            h.assertTrue(!rift[0].running(), "the rift is gone once it closed");
            h.assertTrue(!boss.rift().running(), "no rift left");
            boss.discard();
            h.succeed();
        });
    }

    /** A leviathan discarded mid-intro takes its rift with it (its effects end with it). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "leviathan_intro_cut", skyAccess = true)
    public static void riftGoesWithTheLeviathan(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        NebulaLeviathan boss = h.spawn(Stars.LEVIATHAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        clock.at(4, () -> {
            com.celestialascent.core.Fx2.Handle rift = boss.rift();
            h.assertTrue(rift.running(), "the rift is open");
            boss.discard();
            h.assertTrue(!rift.running(), "the rift went with it");
            h.succeed();
        });
    }

    /**
     * The stage change: its scales flare once, on {@link NebulaLeviathan#phaseFlare} (the clip's
     * {@link NebulaLeviathan#PHASE_FLARE} at the stage change's speed, shown its lag later), during the scene.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_flare")
    public static void stageChangeFlaresOnTheClip(GameTestHelper h) {
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0); // with its AI: a stage change starts in its AI step
        watchFlare(h, boss, CelestialBoss.TRANSITION_TICKS, 1.0);
    }

    /**
     * Watches a stage change that the test starts once the leviathan really ticks: one flare, on the scene tick
     * {@link NebulaLeviathan#phaseFlare} says, which is the clip's beat at {@code speed}.
     */
    private static void watchFlare(GameTestHelper h, NebulaLeviathan boss, int length, double speed) {
        boolean[] hurt = {false};
        long[] flaredAt = {-1};
        int[] flaresSeen = {0};
        h.onEachTick(() -> {
            if (!hurt[0] && boss.tickCount >= 4) {
                hurt[0] = true;
                boss.setHealth(boss.getMaxHealth() * 0.6f);
            }
            if (boss.flares() > flaresSeen[0]) {
                flaresSeen[0] = boss.flares();
                // The flare comes from a scheduled task (ServerTickEvent.Post), after this test's tick callbacks.
                if (flaredAt[0] < 0) flaredAt[0] = h.getLevel().getGameTime() - boss.sceneStart() - 1;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(hurt[0] && boss.phase() == 1 && !boss.inScene(), "the stage change is over");
            CoreTests.eq(h, length, boss.sceneLengthFor(com.celestialascent.boss.BossScene.TRANSITION), "the stage change's length");
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + NebulaLeviathan.PHASE_FLARE) / speed), boss.phaseFlare(), "the flare tick");
            CoreTests.eq(h, 1, flaresSeen[0], "one flare");
            CoreTests.eq(h, (long) boss.phaseFlare(), flaredAt[0], "the flare on its scene tick");
            boss.discard();
        });
    }

    /**
     * The death: a leviathan killed on the floor rises as the blow throws it up until it has
     * {@link NebulaLeviathan#DEATH_ROOM} of air under it before it goes slack (its body sags, never into the ground), then
     * stays there; each part's stardust comes on its own scene tick ({@link NebulaLeviathan#deathUnravelTicks}: the clip's
     * unravel beats, shown its lag later), tail first, and it is removed at the end of the scene.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_death", skyAccess = true)
    public static void deathRisesAndUnravelsOnTheClip(GameTestHelper h) {
        NebulaLeviathan boss = leviathan(h, new BlockPos(8, 2, 8), 0);
        double floor = boss.getY();
        List<Integer> dust = new ArrayList<>();
        double[] atSlack = {-1};
        watchDeath(h, boss, dust, atSlack);
        h.runAfterDelay(2, () -> {
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, com.celestialascent.boss.BossScene.DEATH, boss.scene(), "the death");
            CoreTests.eq(h, NebulaLeviathan.DEATH_UNRAVEL.get(0) + 1 + boss.clipLag(), boss.deathUnravelTicks()[0], "the first stardust: the clip's, shown its lag later");
        });
        h.runAfterDelay(2 + CelestialBoss.DEATH_TICKS - 10, () -> {
            double room = atSlack[0] - floor;
            h.assertTrue(room >= NebulaLeviathan.DEATH_ROOM && room < NebulaLeviathan.DEATH_ROOM + NebulaLeviathan.DEATH_RISE + 1e-6,
                    "room under it as it goes slack: " + room + " blocks over the floor");
            CoreTests.eq(h, atSlack[0], boss.getY(), "it stays at that height once slack");
            CoreTests.eq(h, java.util.Arrays.stream(boss.deathUnravelTicks()).boxed().toList(), dust, "each part's stardust on its tick");
        });
        h.runAfterDelay(2 + CelestialBoss.DEATH_TICKS + 4, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the death");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /** Records the death tick of each burst of stardust, and the height as it goes slack. */
    private static void watchDeath(GameTestHelper h, NebulaLeviathan boss, List<Integer> dust, double[] atSlack) {
        int[] seen = {0};
        h.onEachTick(() -> {
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            if (boss.deathTime == boss.deathSlackTick()) atSlack[0] = boss.getY();
            while (boss.dustBursts() > seen[0]) {
                seen[0]++;
                dust.add(boss.deathTime);
            }
        });
    }

    /** The cinematic-scenes setting before the plain-scenes test turned it off, or null. */
    private static Boolean plainScenesBefore;

    @AfterBatch(batch = "leviathan_plain_scenes")
    public static void afterPlainScenes(ServerLevel level) {
        if (plainScenesBefore != null) ModConfig.CINEMATIC_SCENES.set(plainScenesBefore);
        plainScenesBefore = null;
    }

    /**
     * {@code fights.cinematicScenes=false}: no intro (so no rift); the plain 30-tick stage change plays the 70-tick clip
     * at 2 and its flare keeps up with it; the 80-tick death plays the 140-tick clip at 1.75 and each part's stardust
     * comes on its scene tick, the last well before it is removed. In a batch of its own, since the config is global; it
     * is put back once the death has begun (a scene keeps the length it began with), and after the batch whatever
     * happened.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_plain_scenes", skyAccess = true)
    public static void plainScenesFitTheirClips(GameTestHelper h) {
        plainScenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        NebulaLeviathan boss = h.spawn(Stars.LEVIATHAN.get(), new BlockPos(8, 2, 8)); // a fresh one: no intro without scenes
        boolean[] hurt = {false}, killed = {false};
        List<Integer> want = new ArrayList<>();
        long[] flaredAt = {-1};
        List<Integer> dust = new ArrayList<>();
        double[] atSlack = {-1};
        watchDeath(h, boss, dust, atSlack);
        h.onEachTick(() -> {
            if (!hurt[0] && boss.tickCount >= 4) {
                CoreTests.eq(h, com.celestialascent.boss.BossScene.NONE, boss.scene(), "no intro without cinematic scenes");
                h.assertTrue(!boss.rift().running(), "no rift either");
                hurt[0] = true;
                boss.setHealth(boss.getMaxHealth() * 0.6f);
            }
            if (boss.flares() > 0 && flaredAt[0] < 0) flaredAt[0] = h.getLevel().getGameTime() - boss.sceneStart() - 1;
            if (hurt[0] && !killed[0] && boss.phase() == 1 && !boss.inScene()) {
                killed[0] = true;
                CoreTests.eq(h, 2.0, boss.sceneSpeed(com.celestialascent.boss.BossScene.TRANSITION), "the 70-tick clip into the 30-tick stage change");
                CoreTests.eq(h, (long) boss.phaseFlare(), flaredAt[0], "the flare on its scene tick");
                h.assertTrue(boss.phaseFlare() < CelestialBoss.TRANSITION_TICKS_PLAIN, "the flare within the plain stage change");
                boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
                CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "the plain death's length");
                CoreTests.eq(h, 1.75, boss.sceneSpeed(com.celestialascent.boss.BossScene.DEATH), "the 140-tick clip into the 80-tick death");
                int[] ticks = boss.deathUnravelTicks();
                for (int t : ticks) want.add(t);
                CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + NebulaLeviathan.DEATH_UNRAVEL.get(0) + 1) / 1.75), ticks[0], "the first stardust tick");
                h.assertTrue(ticks[ticks.length - 1] < CelestialBoss.DEATH_TICKS_PLAIN - 10, "the last stardust well before the end");
                afterPlainScenes(h.getLevel()); // the death keeps the length it began with
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(killed[0] && boss.isRemoved(), "the plain death is over");
            CoreTests.eq(h, want, dust, "each part's stardust on its tick (the plain death's)");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
        });
    }

    /**
     * The leviathan's aimed stars lead a player by its own walking, as the Sun Herald's rain does: a player's walking never shows in its
     * delta movement on the server (a test player keeps its last knockback there for ever), so a player is led by
     * {@code getKnownMovement} (zero for a player that sent no move), 10 of its moves ahead, level; a mob by its delta
     * movement.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = MECHANICS)
    public static void starsLeadAPlayerByItsOwnMove(GameTestHelper h) {
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 6.5));
        p.setDeltaMovement(0.8, 0.1, 0); // a knockback the test player keeps
        Vec3 lead = boss.starLead(p);
        h.assertTrue(lead.distanceTo(p.position()) < 1e-9, "no move sent: led to where it stands, not by its delta movement: " + lead.subtract(p.position()));
        p.setKnownMovement(new Vec3(0.12, 0.3, -0.05));
        lead = boss.starLead(p);
        h.assertTrue(lead.distanceTo(p.position().add(1.2, 0, -0.5)) < 1e-9, "led 10 of its moves ahead, level: " + lead.subtract(p.position()));
        net.minecraft.world.entity.animal.Pig pig = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(12, 2, 6));
        pig.setNoAi(true);
        pig.setDeltaMovement(0.05, 0, 0.02);
        lead = boss.starLead(pig);
        h.assertTrue(lead.distanceTo(pig.position().add(0.5, 0, 0.2)) < 1e-9, "a mob: by its delta movement: " + lead.subtract(pig.position()));
        pig.discard();
        done(h, boss, p);
        h.succeed();
    }
}
