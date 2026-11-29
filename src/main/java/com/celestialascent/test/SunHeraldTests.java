package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.stars.EmberAcolyte;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunFireBlock;
import com.celestialascent.stars.SunHerald;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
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
 * The Sun Herald on the 2.0 framework: every attack runs to its end on a real herald and lands on a survival player in
 * its zone, holding still through its recovery; the combo; every designed hit landing with real immunity frames, and a
 * swallowed hit tried again; the beam that follows its target and stops at walls, the ring that is jumped, the cover
 * the supernova spares, the solar wind's throw, the rise that comes back down; its channelled moves outliving a dead
 * target; nothing of it throwing anyone off an island; its sun fire (it burns who stands in it, harms nothing else,
 * never outlives the record, expires and is restored), kindled as each stage begins and again later, and its stand-in
 * without arena edits; its Ember Acolytes; the anti-air, ranged and hiding answers; and a real fight over an island whose
 * arena is restored.
 *
 * <p>The herald stands on the test floor (helper y 2) without AI until the forced attack. Survival test players cannot
 * be hurt for their first 60 ticks, so attacks start at {@link #START}. Test players have no physics (they keep a push's
 * velocity for good): throws are checked on the velocity, and on {@link SafePush}'s flight model. Tests whose zones,
 * edits, minions or throws reach past the 16x16 floor have a batch of their own; the island tests build a floating
 * island 30 blocks over the floor and take it away again.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SunHeraldTests {
    private SunHeraldTests() {}

    private static final String ATTACKS = "herald_attacks", MECHANICS = "herald_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the herald stands for most tests: on the floor, near its south edge. */
    private static final BlockPos ON = new BlockPos(8, 2, 13);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 10.5), MID = new Vec3(8.5, 2, 7.5), FAR = new Vec3(8.5, 2, 4.5);
    /** The island tests' island: its top's helper y and centre (stone bricks, 3 blocks thick). */
    private static final int ISLAND_TOP = 31;
    private static final double ISLAND_X = 8.5, ISLAND_Z = 8.5;

    // ------------------------------------------------------------------ helpers

    /** A Sun Herald in {@code phase} (loaded so, without a stage change: no sun fire, no minions), no intro. */
    static SunHerald herald(GameTestHelper h, BlockPos at, int phase) {
        return herald(h, Vec3.atBottomCenterOf(at), phase);
    }

    static SunHerald herald(GameTestHelper h, Vec3 at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        SunHerald boss = Stars.HERALD.get().create(h.getLevel());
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
     * left as they are, so a test sees what a player takes.
     */
    private static float[] tracker(GameTestHelper h, java.util.function.Supplier<? extends CelestialBoss> boss, ServerPlayer p) {
        sturdy(p);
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

    /** 100 health, so no designed hit (the supernova's 34) kills the player and hides what it took. */
    private static void sturdy(ServerPlayer p) {
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        p.setHealth(p.getMaxHealth());
    }

    /** A survival player flying in creative style ({@code abilities.flying}, as modpacks grant), at {@code relative}. */
    private static ServerPlayer flier(GameTestHelper h, Vec3 relative) {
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
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    private static void clearMinions(GameTestHelper h) {
        AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(48);
        for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
    }

    /** Warning zones of that shape and size within 40 blocks of the boss (steady ones only, if asked). */
    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, double size, boolean steadyOnly) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(40),
                z -> z.shape() == shape && Math.abs(z.size() - size) < 0.01 && (!steadyOnly || z.isSteady()));
    }

    /**
     * A floating island of stone bricks: columns whose middle lies within {@code r} of the island centre, from helper y
     * {@code ISLAND_TOP - 2} to {@code ISLAND_TOP}. The positions placed (absolute), to take it away again.
     */
    private static List<BlockPos> island(GameTestHelper h, double r) {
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
        return out;
    }

    /** The island and the layer of air over it (where sun fire burns), so a test sees every change. */
    private static List<BlockPos> withAirOver(List<BlockPos> island) {
        List<BlockPos> out = new ArrayList<>(island);
        for (BlockPos p : island) out.add(p.above());
        return out;
    }

    private static void clearIsland(GameTestHelper h, List<BlockPos> island) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos p : island) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
    }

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

    /** A point over the island (helper coordinates): standing on its top. */
    private static Vec3 onIsland(double x, double z) {
        return new Vec3(x, ISLAND_TOP + 1, z);
    }

    /** Chunks the island tests forced, to let go of after their batch however they ended. */
    private static final List<long[]> FORCED = new ArrayList<>();

    /** Forces the chunks within 2 chunks of the floor, so entities off the floor keep ticking ({@link #unforce}). */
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

    private static void unforce(ServerLevel level) {
        synchronized (FORCED) {
            for (long[] c : FORCED) level.setChunkForced((int) c[0], (int) c[1], false);
            FORCED.clear();
        }
    }

    @AfterBatch(batch = "herald_fight")
    public static void afterFight(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "herald_stage_fire")
    public static void afterStageFire(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "herald_edge_wind")
    public static void afterEdgeWind(ServerLevel level) {
        unforce(level);
    }

    @AfterBatch(batch = "herald_edge_guard")
    public static void afterEdgeGuard(ServerLevel level) {
        unforce(level);
    }

    /** A test player stands: on the ground (test players are never on it unless told), not moving. */
    private static void stand(ServerPlayer p) {
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(true);
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a herald in {@code phase} standing at {@code at}, its target at {@code playerAt} (flying in
     * creative style if {@code flying}), and runs it to its end: the herald is alive, a damaging attack has hurt the
     * player, and through its whole RECOVERY it held still, kept the attack as its current one and dealt no ultimate
     * damage. {@code after} adds checks at the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos at, Vec3 playerAt, boolean flying, boolean damages,
                                   BiConsumer<SunHerald, ServerPlayer> after) {
        ServerPlayer p = flying ? flier(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        SunHerald boss = herald(h, at, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the herald has " + id);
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
            h.assertTrue(boss.isAlive(), id + ": the herald survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            clearMinions(h);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void solarFlareRuns(GameTestHelper h) {
        attackRuns(h, "solar_flare", 0, ON, MID, false, true, null);
    }

    /** The sunburst throws the player away from the herald (north): over the floor, the full throw. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void sunburstRuns(GameTestHelper h) {
        attackRuns(h, "sunburst", 0, ON, NEAR, false, true, (b, p) ->
                h.assertTrue(p.getDeltaMovement().z < -0.5, "the sunburst threw the player away: " + p.getDeltaMovement()));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void dawnBladeRuns(GameTestHelper h) {
        attackRuns(h, "dawn_blade", 0, ON, NEAR, false, true, null);
    }

    /** corona_ring races out to 24 blocks: a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_corona_run")
    public static void coronaRingRuns(GameTestHelper h) {
        attackRuns(h, "corona_ring", 0, ON, MID, false, true, null);
    }

    /** The anti-air: the sunspears ground a player flying 8 blocks up. A batch of its own (the flier). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_sky_run", skyAccess = true)
    public static void skywardSpearsRuns(GameTestHelper h) {
        attackRuns(h, "skyward_spears", 0, ON, new Vec3(8.5, 10, 7.5), true, true, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the spears grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    /** eclipse darkens every player within 40 blocks and strikes under them: a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_eclipse_run")
    public static void eclipseRuns(GameTestHelper h) {
        attackRuns(h, "eclipse", 1, ON, MID, false, true, (b, p) -> h.assertTrue(p.hasEffect(MobEffects.DARKNESS), "the eclipse darkens"));
    }

    /** sunspear_volley's lines reach 18 blocks: a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_spears_run")
    public static void sunspearVolleyRuns(GameTestHelper h) {
        attackRuns(h, "sunspear_volley", 1, ON, MID, false, true, null);
    }

    /**
     * solar_wind hurts nobody: it throws the player about 8 blocks straight away from the herald (its velocity, followed
     * by {@link SafePush}'s flight model from the ground, lands 6.5 to 9.5 blocks away). A batch of its own (the throw).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_wind_run")
    public static void solarWindRuns(GameTestHelper h) {
        attackRuns(h, "solar_wind", 1, ON, NEAR, false, false, (b, p) -> {
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.z < -1.0 && Math.abs(v.x) < 0.2, "thrown straight away from the herald: " + v);
            p.setOnGround(true);
            double d = SafePush.nearLanding(p, v).subtract(p.position()).horizontalDistance();
            h.assertTrue(d > 6.5 && d < 9.5, "about 8 blocks: " + d);
        });
    }

    /** supernova (the ultimate) burns a player in the open; the completed ultimate exhausts it. A batch of its own (reach 40). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_nova_run")
    public static void supernovaRuns(GameTestHelper h) {
        attackRuns(h, "supernova", 2, ON, MID, false, true, (b, p) -> h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the herald"));
    }

    /**
     * heliacal_rise: it rises, its rain hurts the player and leaves sun fire, and it comes down beside its target, on the
     * ground, gravity back. A batch of its own (its rain and fire reach past the floor).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "herald_rise_run", skyAccess = true)
    public static void heliacalRiseRuns(GameTestHelper h) {
        double[] highest = {0};
        int[] fire = {0};
        SunHerald[] seen = {null};
        h.onEachTick(() -> {
            if (seen[0] == null) return;
            highest[0] = Math.max(highest[0], seen[0].getY() - h.absoluteVec(Vec3.atBottomCenterOf(ON)).y);
            fire[0] = Math.max(fire[0], seen[0].sunFireCells().size());
        });
        attackRuns(h, "heliacal_rise", 2, ON, MID, false, true, (b, p) -> {
            h.assertTrue(highest[0] > SunHerald.RISE_HEIGHT - 0.5, "it rose " + highest[0]);
            h.assertTrue(fire[0] > 0, "its rain left sun fire");
            h.assertFalse(b.isNoGravity(), "gravity back");
            h.assertTrue(b.onGround() || Math.abs(b.getY() - h.absoluteVec(Vec3.atBottomCenterOf(ON)).y) < 0.05, "it came down: " + b.getY());
            h.assertTrue(b.horizontalDistance(p) < SunHerald.LAND_SHORT + 0.75, "beside its target: " + b.horizontalDistance(p));
        });
        h.runAfterDelay(1, () -> {
            for (SunHerald s : h.getLevel().getEntitiesOfClass(SunHerald.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(20))) seen[0] = s;
        });
    }

    /** Every attack of the herald has a test above (a new attack without one fails here), with its flags and windows. */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        SunHerald boss = Stars.HERALD.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("corona_ring", "dawn_blade", "eclipse", "heliacal_rise", "skyward_spears", "solar_flare", "solar_wind",
                "sunburst", "sunspear_volley", "supernova"), ids, "the Sun Herald's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String id : List.of("solar_flare", "sunburst", "corona_ring", "dawn_blade", "skyward_spears")) h.assertTrue(boss.attack(id).allowedIn(0), id + ": stage 1");
        for (String id : List.of("eclipse", "sunspear_volley", "solar_wind")) {
            h.assertTrue(boss.attack(id).allowedIn(1) && !boss.attack(id).allowedIn(0), id + ": from stage 2");
        }
        for (String id : List.of("supernova", "heliacal_rise")) {
            h.assertTrue(boss.attack(id).allowedIn(2) && !boss.attack(id).allowedIn(1), id + ": stage 3");
        }
        h.assertTrue(boss.attack("heliacal_rise").isGapCloser(), "heliacal_rise is the gap closer");
        h.assertTrue(boss.attack("skyward_spears").isAntiAir(), "skyward_spears is the anti-air move");
        h.assertTrue(boss.attack("supernova").isUltimate(), "supernova is the ultimate");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.isGapCloser() == a.id.equals("heliacal_rise"), a.id + ": only the rise closes gaps");
            h.assertTrue(a.isAntiAir() == a.id.equals("skyward_spears"), a.id + ": only the spears are anti-air");
            boolean area = PERSISTING.contains(a.id);
            h.assertTrue(a.isPersistent() == area, a.id + (area ? " persists (a channelled area move)" : " ends with its target (a targeted move)"));
        }
        CoreTests.eq(h, Stars.EMBER_ACOLYTE.get(), boss.shownMinion(), "its minion");
        // Every hit of one run on one victim comes at least HIT_GAP ticks after the last (immunity frames).
        for (int gap : new int[]{SunHerald.DAWN_GAP, SunHerald.ECLIPSE_STEP, SunHerald.RAIN_GAP, SunHerald.LAND_FALL}) {
            h.assertTrue(gap >= SunHerald.HIT_GAP, "a gap of " + gap + " ticks between hits on one victim");
        }
        // The landing comes after the last glob has landed.
        CoreTests.eq(h, (SunHerald.RAIN_WAVES - 1) * SunHerald.RAIN_GAP + SunHerald.RAIN_FALL, SunHerald.LAND_ZONE_AT, "the landing's circle as the last glob lands");
        boss.discard();
        h.succeed();
    }

    /** The herald's channelled area moves, which {@link BossAttack#persists() persist} past a lost target. */
    private static final List<String> PERSISTING = List.of("sunburst", "corona_ring", "eclipse", "sunspear_volley", "solar_wind",
            "supernova", "heliacal_rise");

    // ------------------------------------------------------------------ persisting moves

    /**
     * A channelled area move whose target dies mid-move: its target is a pig, a second, survival player stands in its
     * zone, and the pig is killed {@code killAt} ticks into the attack. The attack runs on to its normal end and goes on
     * hurting the second player after the pig died. Each in a batch of its own.
     */
    private static void outlivesItsTarget(GameTestHelper h, String id, int phase, Vec3 pigAt, Vec3 playerAt, int killAt) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        sturdy(p);
        SunHerald boss = herald(h, ON, phase);
        boss.setNoAi(true);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, pigAt);
        AiRuleTests.pin(boss, pig);
        boss.setTarget(pig);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack(id);
        float[] after = {0};
        boolean[] dead = {false};
        Vec3 stand = h.absoluteVec(playerAt);
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (dead[0] && lost > 0) after[0] += lost;
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(stand.x, stand.y, stand.z); // standing still in the zone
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
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_persist_burst")
    public static void sunburstOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "sunburst", 0, new Vec3(6.5, 2, 11.5), NEAR, 8);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_persist_corona")
    public static void coronaOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "corona_ring", 0, new Vec3(6.5, 2, 11.5), MID, 10);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_persist_eclipse")
    public static void eclipseOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "eclipse", 1, new Vec3(6.5, 2, 11.5), MID, 8);
    }

    /** The lines are aimed at the pig; the player stands in the middle one, between the herald and the pig. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_persist_spears")
    public static void spearsOutliveTheirTarget(GameTestHelper h) {
        outlivesItsTarget(h, "sunspear_volley", 1, FAR, MID, 8);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_persist_nova")
    public static void supernovaOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "supernova", 2, new Vec3(6.5, 2, 11.5), MID, 20);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "herald_persist_rise", skyAccess = true)
    public static void riseOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "heliacal_rise", 2, new Vec3(6.5, 2, 11.5), MID, 30);
    }

    /** The solar wind (no damage) still throws a player in its circle after its target died. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_persist_wind")
    public static void windOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(6.5, 2, 11.5));
        AiRuleTests.pin(boss, pig);
        boss.setTarget(pig);
        AiRuleTests.idle(boss);
        BossAttack wind = boss.attack("solar_wind");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(wind, pig);
        });
        h.runAfterDelay(START + 6, () -> {
            pig.kill();
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(START + 2 + wind.impactTick() + 1, () -> {
            h.assertTrue(boss.currentAttack() == wind, "the wind runs on");
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 1.0, "the player was thrown after the target died: " + p.getDeltaMovement());
            AiRuleTests.unpin(boss);
            pig.discard();
            CoreTests.cleanUp(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ every hit lands

    /**
     * Every designed hit of {@code id} ({@code want} in all, before the boss damage multiplier) lands on a player who
     * stands still at {@code playerAt} through the whole attack, with its immunity frames as they are.
     */
    private static void everyHitLands(GameTestHelper h, String id, int phase, Vec3 playerAt, float want) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        SunHerald boss = herald(h, ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        Vec3 stand = h.absoluteVec(playerAt);
        h.onEachTick(() -> {
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(stand.x, stand.y, stand.z);
        });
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

    /** The beam's three pulses, 12 ticks apart, all land on a player standing in it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_flare_pulses")
    public static void everyFlarePulseLands(GameTestHelper h) {
        everyHitLands(h, "solar_flare", 0, MID, SunHerald.FLARE_PULSES * SunHerald.FLARE_DAMAGE);
    }

    /** The three sweeps, 13 ticks apart, all land. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_dawn_sweeps")
    public static void everySweepLands(GameTestHelper h) {
        everyHitLands(h, "dawn_blade", 0, NEAR, SunHerald.DAWN_DAMAGE[0] + SunHerald.DAWN_DAMAGE[1] + SunHerald.DAWN_DAMAGE[2]);
    }

    /** The eclipse's four strikes, 15 ticks apart, all land on a player who stands still. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_eclipse_strikes")
    public static void everyEclipseStrikeLands(GameTestHelper h) {
        everyHitLands(h, "eclipse", 1, MID, SunHerald.ECLIPSE_STRIKES * SunHerald.ECLIPSE_DAMAGE);
    }

    /** Players whose next hit from a herald is cancelled whole (as a mod or immunity frames would swallow it). */
    private static final java.util.Set<java.util.UUID> SWALLOW_NEXT = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static boolean swallowListening;

    private static void swallowNextHit(ServerPlayer p) {
        if (!swallowListening) {
            swallowListening = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, LivingIncomingDamageEvent.class, e -> {
                if (e.getSource().getEntity() instanceof SunHerald && SWALLOW_NEXT.remove(e.getEntity().getUUID())) e.setCanceled(true);
            });
        }
        SWALLOW_NEXT.add(p.getUUID());
    }

    /**
     * A move that hits each target once marks it struck only when the hit landed: the player's first hit from {@code id}
     * is swallowed whole, and the move tries again while the player is still in its reach, so the player takes
     * {@code want} (before the boss damage multiplier) all the same.
     */
    private static void swallowedHitIsTriedAgain(GameTestHelper h, String id, int phase, Vec3 playerAt, float want) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        SunHerald boss = herald(h, ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        Vec3 stand = h.absoluteVec(playerAt);
        h.onEachTick(() -> {
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(stand.x, stand.y, stand.z);
        });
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

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_swallowed_burst")
    public static void sunburstTriesASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "sunburst", 0, NEAR, SunHerald.SUNBURST_DAMAGE);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_swallowed_spears")
    public static void spearsTryASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "sunspear_volley", 1, MID, SunHerald.SPEAR_DAMAGE);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_swallowed_corona")
    public static void coronaTriesASwallowedHitAgain(GameTestHelper h) {
        swallowedHitIsTriedAgain(h, "corona_ring", 0, MID, SunHerald.CORONA_DAMAGE);
    }

    // ------------------------------------------------------------------ the combo

    /** high_noon runs its chain in stage 2: dawn_blade, sunburst, sunspear_volley, and hurts the player. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "herald_combo")
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        Vec3 stand = h.absoluteVec(NEAR);
        h.onEachTick(() -> {
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(stand.x, stand.y, stand.z);
        });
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
            boss.forceCombo("high_noon", p);
        });
        int length = boss.attack("dawn_blade").duration() + boss.attack("sunburst").duration() + boss.attack("sunspear_volley").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("dawn_blade", "sunburst", "sunspear_volley"), order, "the chain");
            h.assertTrue(dealt[0] > 0, "the combo hurt the player");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("sunspear_volley")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the moves

    /**
     * The beam follows its target, at most {@link SunHerald#FLARE_TURN} degrees a tick: its target steps 6 blocks aside as
     * the beam fires, and the beam turns toward it every tick, never faster.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_flare_turn")
    public static void flareFollowsItsTargetSlowly(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SunHerald boss = herald(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack flare = boss.attack("solar_flare");
        int impact = START + 1 + flare.impactTick();
        List<Float> yaws = new ArrayList<>();
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            if (boss.currentAttack() == flare && boss.currentWindow() == BossAttack.Window.ACTIVE) yaws.add(boss.flareYaw());
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(flare, p);
        });
        h.runAfterDelay(impact, () -> {
            Vec3 aside = h.absoluteVec(new Vec3(2.5, 2, 7.5));
            p.teleportTo(aside.x, aside.y, aside.z);
        });
        h.runAfterDelay(impact + flare.activeTicks() + 2, () -> {
            h.assertTrue(yaws.size() >= flare.activeTicks() - 2, "beam ticks seen: " + yaws.size());
            float turned = 0;
            for (int i = 1; i < yaws.size(); i++) {
                float step = Math.abs(net.minecraft.util.Mth.wrapDegrees(yaws.get(i) - yaws.get(i - 1)));
                h.assertTrue(step <= SunHerald.FLARE_TURN + 1e-3, "turned " + step + " degrees in a tick");
                turned += step;
            }
            h.assertTrue(turned > 10, "the beam followed its target: " + turned + " degrees");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A wall across the beam's way stops it: the player behind the wall is not hurt (its line ends at the wall). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_flare_wall")
    public static void flareStopsAtAWall(GameTestHelper h) {
        for (int x = 6; x <= 11; x++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 9), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        SunHerald boss = herald(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack flare = boss.attack("solar_flare");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(flare, p);
        });
        h.runAfterDelay(START + flare.duration() + 3, () -> {
            CoreTests.eq(h, 0f, dealt[0], "damage behind the wall");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The corona ring is jumped: a player 1.2 blocks over the ground as the ring crosses it is not hurt; one on it is. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_corona_jump")
    public static void coronaRingIsJumped(GameTestHelper h) {
        ServerPlayer jumper = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 3.2, 10.5));
        ServerPlayer walker = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 10.5));
        SunHerald boss = herald(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, walker);
        AiRuleTests.idle(boss);
        float[] jumped = tracker(h, boss, jumper), walked = tracker(h, boss, walker);
        Vec3 up = h.absoluteVec(new Vec3(4.5, 3.2, 10.5));
        h.onEachTick(() -> {
            jumper.setDeltaMovement(Vec3.ZERO);
            jumper.teleportTo(up.x, up.y, up.z); // in the air over the ring's way
        });
        BossAttack ring = boss.attack("corona_ring");
        h.runAfterDelay(START, () -> {
            jumped[0] = 0;
            walked[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(ring, walker);
        });
        h.runAfterDelay(START + ring.duration() + 3, () -> {
            CoreTests.eq(h, 0f, jumped[0], "damage to the player over the ring");
            h.assertTrue(walked[0] > 0, "the ring hurt the player on the ground");
            done(h, boss, jumper, walker);
            h.succeed();
        });
    }

    /** The supernova spares cover: a player behind a wall 3 high is not hurt, one in the open is. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_nova_cover")
    public static void supernovaSparesCover(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE_BRICKS);
        }
        ServerPlayer hidden = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 4.5));
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5));
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, open);
        AiRuleTests.idle(boss);
        float[] coverDealt = tracker(h, boss, hidden), openDealt = tracker(h, boss, open);
        BossAttack nova = boss.attack("supernova");
        h.runAfterDelay(START, () -> {
            coverDealt[0] = 0;
            openDealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(nova, open);
        });
        h.runAfterDelay(START + nova.duration() + 3, () -> {
            CoreTests.eq(h, 0f, coverDealt[0], "damage behind cover");
            float scaled = (float) (SunHerald.NOVA_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(openDealt[0] - scaled) < 0.05f, "the player in the open burned: " + openDealt[0]);
            done(h, boss, hidden, open);
            h.succeed();
        });
    }

    /** A rise cut short in the air (a stagger, the death) gives gravity back at once: it falls, it never hovers. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_rise_cut", skyAccess = true)
    public static void riseCutShortComesDown(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        double floor = h.absoluteVec(Vec3.atBottomCenterOf(ON)).y;
        BossAttack rise = boss.attack("heliacal_rise");
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(rise, p);
        });
        h.runAfterDelay(START + 1 + rise.impactTick() + 10, () -> {
            h.assertTrue(boss.rising() && boss.getY() > floor + SunHerald.RISE_HEIGHT - 0.5, "up in its rise: " + (boss.getY() - floor));
            boss.abortAttack();
            h.assertFalse(boss.isNoGravity(), "gravity back as it is cut short");
        });
        h.runAfterDelay(START + 1 + rise.impactTick() + 50, () -> {
            h.assertTrue(boss.getY() - floor < 0.05, "it fell back to the floor: " + (boss.getY() - floor));
            // A save taken mid-rise (gravity off) loads without it.
            boss.setNoGravity(true);
            CompoundTag saved = boss.saveWithoutId(new CompoundTag());
            SunHerald back = Stars.HERALD.get().create(h.getLevel());
            back.load(saved);
            h.assertFalse(back.isNoGravity(), "a herald saved in its rise loads with gravity");
            back.discard();
            boss.setNoGravity(false);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The rise lands beside its target only within the home leash: a target farther away gets no rise at all. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void riseStaysWithinTheLeash(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        h.runAfterDelay(5, () -> {
            BossAttack rise = boss.attack("heliacal_rise");
            boss.setCooldown(rise, 0);
            boss.setHome(h.absolutePos(new BlockPos(8, 2, 8)));
            h.assertTrue(boss.canStart(rise, p), "a target near home: the rise can start");
            boss.setHome(h.absolutePos(new BlockPos(8, 2, 8)).offset(CelestialBoss.HOME_LEASH + 4, 0, 0));
            h.assertFalse(boss.canStart(rise, p), "a target out of the leash: no rise");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ never off the island

    private static Boolean minionsBefore;

    /**
     * The solar wind never throws anyone off an island: a player at the edge, the herald inland, gets a throw that comes
     * down on the island ({@link SafePush}), not the full 8 blocks into the void.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_edge_wind", skyAccess = true)
    public static void windNeverThrowsOffTheIsland(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 6.5);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 4.5));
        SunHerald boss = herald(h, onIsland(8.5, 8.5), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3 stand = h.absoluteVec(onIsland(8.5, 4.5));
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack wind = boss.attack("solar_wind");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(wind, p);
        });
        h.runAfterDelay(START + wind.impactTick() - 1, () -> {
            p.teleportTo(stand.x, stand.y, stand.z);
            stand(p);
        });
        h.runAfterDelay(START + 2 + wind.impactTick(), () -> {
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.y > 0.3, "thrown up: " + v);
            h.assertTrue(v.horizontalDistance() < SunHerald.WIND_SPEED - 0.1, "shortened at the edge: " + v);
            h.assertTrue(SafePush.landsOnGround(p, v), "it comes down on the island: " + v);
            done(h, boss, p);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }

    /**
     * A hit's own knockback never carries anyone off the island ({@link SunHerald.EdgeGuard}): the herald's hit on a
     * player at the edge, its knockback toward the void, is shortened so it lands on the island; inland it is vanilla's
     * 0.4; a zombie's hit at the edge is left alone.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "herald_edge_guard", skyAccess = true)
    public static void knockbackNeverThrowsOffTheIsland(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 6.5);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 2.6));
        SunHerald boss = herald(h, onIsland(8.5, 8.5), 0);
        boss.setNoAi(true);
        Vec3 edge = h.absoluteVec(onIsland(8.5, 2.6)), inland = h.absoluteVec(onIsland(8.5, 6.0));
        h.runAfterDelay(START, () -> {
            p.teleportTo(edge.x, edge.y, edge.z);
            stand(p);
            p.invulnerableTime = 0;
            h.assertTrue(boss.strike(p, 2), "the hit landed");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.horizontalDistance() < 0.4 - 1e-3, "shortened at the edge: " + v);
            h.assertTrue(SafePush.landsOnGround(p, v), "lands on the island: " + v);
            p.teleportTo(inland.x, inland.y, inland.z);
            stand(p);
            p.invulnerableTime = 0;
            h.assertTrue(boss.strike(p, 2), "the inland hit landed");
            h.assertTrue(Math.abs(p.getDeltaMovement().horizontalDistance() - 0.4) < 1e-6, "inland vanilla's knockback: " + p.getDeltaMovement());
            net.minecraft.world.entity.monster.Zombie z = new net.minecraft.world.entity.monster.Zombie(h.getLevel());
            z.moveTo(inland.x, inland.y, inland.z);
            h.getLevel().addFreshEntity(z);
            p.teleportTo(edge.x, edge.y, edge.z);
            stand(p);
            p.invulnerableTime = 0;
            h.assertTrue(p.hurt(h.getLevel().damageSources().mobAttack(z), 2), "the zombie's hit landed");
            h.assertTrue(Math.abs(p.getDeltaMovement().horizontalDistance() - 0.4) < 1e-6, "another mob's knockback is left alone: " + p.getDeltaMovement());
            z.discard();
            done(h, boss, p);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ sun fire

    /**
     * Sun fire burns whoever stands in it, through its herald: a player in a cell takes {@link SunHerald#SUN_FIRE_DAMAGE}
     * every {@link SunHerald#SUN_FIRE_EVERY} ticks (each pulse lands: they are 20 apart), a pig in it is burnt too, a player
     * beside it and the herald's own Ember Acolyte in it are not. Nothing is set alight.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fire_burn")
    public static void sunFireBurnsWhoStandsInIt(GameTestHelper h) {
        ServerPlayer in = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer beside = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.pin(boss, beside);
        AiRuleTests.idle(boss);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 6.5));
        float[] burnt = tracker(h, boss, in), spared = tracker(h, boss, beside);
        EmberAcolyte[] acolyte = {null};
        int[] lit = {0};
        h.runAfterDelay(START - 5, () -> {
            boss.setNoAi(false);
            lit[0] = boss.ignite(h.absoluteVec(new Vec3(4.5, 2, 5.5)), 1.5, 200);
            CoreTests.eq(h, 1, boss.summonMinions(1), "an acolyte");
            acolyte[0] = (EmberAcolyte) boss.minions().get(0);
            acolyte[0].setNoAi(true);
        });
        Vec3 inAt = h.absoluteVec(new Vec3(4.5, 2, 4.5)), acolyteAt = h.absoluteVec(new Vec3(5.5, 2, 5.5));
        h.onEachTick(() -> {
            in.setDeltaMovement(Vec3.ZERO);
            in.teleportTo(inAt.x, inAt.y, inAt.z);
            if (acolyte[0] != null) acolyte[0].teleportTo(acolyteAt.x, acolyteAt.y, acolyteAt.z);
        });
        float pigBefore = pig.getMaxHealth();
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 9, lit[0], "cells lit (a 3x3 patch)");
            h.assertTrue(h.getLevel().getBlockState(BlockPos.containing(inAt)).is(Stars.SUN_FIRE.get()), "the player stands in sun fire");
            burnt[0] = 0;
            spared[0] = 0;
        });
        h.runAfterDelay(START + 2 * SunHerald.SUN_FIRE_EVERY + 1, () -> {
            float pulse = (float) (SunHerald.SUN_FIRE_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(burnt[0] >= 2 * pulse - 0.05f && burnt[0] <= 3 * pulse + 0.05f, "two or three pulses burnt the player: " + burnt[0]);
            CoreTests.eq(h, 0f, spared[0], "damage to the player beside it");
            h.assertTrue(pig.getHealth() < pigBefore, "the pig in it burnt");
            CoreTests.eq(h, acolyte[0].getMaxHealth(), acolyte[0].getHealth(), "the herald's acolyte's health");
            h.assertFalse(in.isOnFire() || pig.isOnFire(), "nothing set alight");
            AiRuleTests.unpin(boss);
            pig.discard();
            done(h, boss, in, beside);
            clearMinions(h);
            h.succeed();
        });
    }

    /**
     * Sun fire harms nothing of the world: it is no fire to vanilla (not in {@code #minecraft:fire}, no fire block),
     * has no item and no loot, no collision, is replaceable and never held by endermen; its light leaves ice and snow
     * next to it unmelted; random ticks never spread it, never burn the planks beside it, never touch the item lying in
     * it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "herald_fire_world")
    public static void sunFireIsHarmlessToTheWorld(GameTestHelper h) {
        Block fire = Stars.SUN_FIRE.get();
        BlockState state = fire.defaultBlockState();
        h.assertFalse(state.is(BlockTags.FIRE), "not in #minecraft:fire");
        h.assertFalse(fire instanceof net.minecraft.world.level.block.BaseFireBlock, "no vanilla fire");
        h.assertFalse(state.is(BlockTags.ENDERMAN_HOLDABLE), "endermen never carry it out of the record");
        CoreTests.eq(h, Items.AIR, fire.asItem(), "no item");
        CoreTests.eq(h, BuiltInLootTables.EMPTY, fire.getLootTable(), "no loot");
        h.assertTrue(state.getCollisionShape(h.getLevel(), BlockPos.ZERO).isEmpty(), "no collision");
        h.assertTrue(state.canBeReplaced(), "replaceable");
        h.assertTrue(state.getLightEmission() <= 11, "light of at most 11 (ice and snow melt above 11): " + state.getLightEmission());
        CoreTests.eq(h, SunFireBlock.LIGHT, state.getLightEmission(), "its light");
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        BlockPos ice = new BlockPos(3, 2, 3), planks = new BlockPos(5, 2, 3);
        h.runAfterDelay(5, () -> {
            h.setBlock(ice, Blocks.ICE);
            h.setBlock(planks, Blocks.OAK_PLANKS);
            boss.setNoAi(false);
            CoreTests.eq(h, 1, boss.ignite(h.absoluteVec(new Vec3(4.5, 2, 3.5)), 0.5, 200), "one cell lit between the ice and the planks");
            ItemEntity item = new ItemEntity(h.getLevel(), 0, 0, 0, new ItemStack(Items.STICK));
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2.05, 3.5));
            item.moveTo(at.x, at.y, at.z);
            item.setDeltaMovement(Vec3.ZERO);
            h.getLevel().addFreshEntity(item);
        });
        h.runAfterDelay(30, () -> {
            BlockPos cell = h.absolutePos(new BlockPos(4, 2, 3));
            h.assertTrue(h.getLevel().getBlockState(cell).is(fire), "it burns");
            for (int k = 0; k < 400; k++) {
                h.getLevel().getBlockState(cell).randomTick(h.getLevel(), cell, h.getLevel().random);
                h.getLevel().getBlockState(h.absolutePos(ice)).randomTick(h.getLevel(), h.absolutePos(ice), h.getLevel().random);
            }
            int iceLight = h.getLevel().getBrightness(LightLayer.BLOCK, h.absolutePos(ice));
            h.assertTrue(iceLight <= 10, "block light in the ice beside it: " + iceLight);
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(ice)).is(Blocks.ICE), "the ice beside it did not melt");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(planks)).is(Blocks.OAK_PLANKS), "the planks beside it did not burn");
            int fireAround = 0;
            for (BlockPos q : BlockPos.betweenClosed(cell.offset(-3, -1, -3), cell.offset(3, 2, 3))) {
                BlockState s = h.getLevel().getBlockState(q);
                if (s.is(fire) || s.is(BlockTags.FIRE)) fireAround++;
            }
            CoreTests.eq(h, 1, fireAround, "fire blocks round it (it never spreads)");
            List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(cell).inflate(1));
            h.assertTrue(items.size() == 1 && items.get(0).isAlive(), "the item lying in it is still there");
            items.forEach(ItemEntity::discard);
            h.setBlock(ice, Blocks.AIR);
            h.setBlock(planks, Blocks.AIR);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Sun fire never outlives the record: one set outside it (a command, a copy) goes out within its check, while the
     * herald's own (recorded) stands past it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fire_record")
    public static void sunFireOutsideTheRecordGoesOut(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        BlockPos loose = new BlockPos(2, 2, 2);
        BlockPos recorded = h.absolutePos(new BlockPos(6, 2, 4));
        h.runAfterDelay(5, () -> {
            h.setBlock(loose, Stars.SUN_FIRE.get());
            boss.setNoAi(false);
            CoreTests.eq(h, 1, boss.ignite(Vec3.atBottomCenterOf(recorded), 0.5, 1000), "a recorded cell");
            h.assertFalse(SunFireBlock.recorded(h.getLevel(), h.absolutePos(loose), Stars.SUN_FIRE.get().defaultBlockState()), "the loose one is no edit");
            h.assertTrue(SunFireBlock.recorded(h.getLevel(), recorded, Stars.SUN_FIRE.get().defaultBlockState()), "the herald's is");
        });
        h.runAfterDelay(5 + SunFireBlock.CHECK_TICKS + 3, () -> {
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(loose)).isAir(), "the loose sun fire went out");
            h.assertTrue(h.getLevel().getBlockState(recorded).is(Stars.SUN_FIRE.get()), "the herald's stands");
            boss.discard();
            h.assertTrue(h.getLevel().getBlockState(recorded).isAir(), "the herald gone, its sun fire is restored away");
            h.succeed();
        });
    }

    /**
     * A patch burns out on time and gives back what was there: short grass under the fire comes back, the air too, and
     * no edit is left.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fire_expiry")
    public static void sunFirePatchExpiresAndIsRestored(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        BlockPos grass = new BlockPos(4, 2, 4);
        h.setBlock(new BlockPos(4, 1, 4), Blocks.GRASS_BLOCK);
        h.setBlock(grass, Blocks.SHORT_GRASS);
        int[] lit = {0};
        h.runAfterDelay(5, () -> {
            boss.setNoAi(false);
            lit[0] = boss.ignite(h.absoluteVec(new Vec3(4.5, 2, 4.5)), 1.0, 40);
            h.assertTrue(lit[0] >= 4, "cells lit: " + lit[0]);
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(grass)).is(Stars.SUN_FIRE.get()), "the grass is burning");
        });
        h.runAfterDelay(5 + 42, () -> {
            CoreTests.eq(h, List.of(), boss.sunFireCells(), "sun fire left after its time");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(grass)).is(Blocks.SHORT_GRASS), "the grass is back");
            CoreTests.eq(h, 0, boss.arena().count(), "edits left");
            h.setBlock(grass, Blocks.AIR);
            h.setBlock(new BlockPos(4, 1, 4), Blocks.STONE);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Stage 2 begins on an island: its patches kindle once the shockwave's throw is over, sparing where the player stands;
     * they burn nobody during the stage change and burn a player standing in one after it. Then a kindling with its
     * warning: steady zones first, which outlive an attack cut short (they belong to no attack), then the fire. In a
     * batch of its own: the island and the patches reach past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "herald_stage_fire", skyAccess = true)
    public static void stageChangeKindlesSunFire(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 12.5);
        Map<BlockPos, BlockState> before = snapshot(h, withAirOver(island));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 4.5));
        SunHerald boss = herald(h, onIsland(8.5, 8.5), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        h.onEachTick(() -> clearMinions(h));
        int change = START;
        Vec3[] cell = {null};
        int[] firstCells = {0};
        h.runAfterDelay(change, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(change + SunHerald.PATCH_DELAY + 4, () -> {
            h.assertTrue(boss.inTransition(), "still in the stage change");
            List<BlockPos> cells = boss.sunFireCells();
            firstCells[0] = cells.size();
            h.assertTrue(cells.size() >= SunHerald.STAGE_PATCHES[1], "patches kindled: " + cells.size() + " cells");
            for (BlockPos c : cells) h.assertFalse(c.equals(p.blockPosition()), "a cell where the player stands");
            cell[0] = Vec3.atBottomCenterOf(cells.get(0));
            p.teleportTo(cell[0].x, cell[0].y, cell[0].z);
            dealt[0] = 0;
        });
        h.runAfterDelay(change + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no burn during the stage change");
            p.teleportTo(cell[0].x, cell[0].y, cell[0].z);
        });
        h.runAfterDelay(change + CelestialBoss.TRANSITION_TICKS + SunHerald.SUN_FIRE_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the sun fire burnt the player after the stage change");
            Vec3 away = h.absoluteVec(onIsland(8.5, 6.5));
            p.teleportTo(away.x, away.y, away.z);
            boss.kindleAt(h.getLevel().getGameTime());
        });
        int warned = change + CelestialBoss.TRANSITION_TICKS + SunHerald.SUN_FIRE_EVERY + 7;
        int[] zonesSeen = {0};
        h.runAfterDelay(warned, () -> {
            zonesSeen[0] = zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true).size();
            h.assertTrue(zonesSeen[0] >= 1, "the kindling's warnings show");
            boss.forceAttack("sunburst", p);
        });
        h.runAfterDelay(warned + 2, () -> {
            boss.abortAttack();
            CoreTests.eq(h, zonesSeen[0], zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true).size(),
                    "the warnings outlived the attack cut short");
        });
        h.runAfterDelay(warned + SunHerald.KINDLE_WARN + 4, () -> {
            h.assertTrue(boss.sunFireCells().size() > firstCells[0], "the kindling's fire came: " + boss.sunFireCells().size());
            h.assertTrue(boss.nextKindle() > h.getLevel().getGameTime(), "the next kindling is due");
            done(h, boss, p);
            clearMinions(h);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the herald is gone");
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }

    private static Boolean arenaBefore;

    @AfterBatch(batch = "herald_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
        unforce(level);
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes. Stage 2's patches become steady zones that burn nobody during
     * the stage change but burn a player standing in one after it, outlive an attack cut short, and a rain patch is a
     * steady zone too. In a batch of its own: the config is global.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "herald_arena_off", skyAccess = true)
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        forceAround(h);
        List<BlockPos> island = island(h, 12.5);
        Map<BlockPos, BlockState> before = snapshot(h, withAirOver(island));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 4.5));
        SunHerald boss = herald(h, onIsland(8.5, 8.5), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        h.onEachTick(() -> clearMinions(h));
        Vec3[] zone = {null};
        int[] count = {0};
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + SunHerald.PATCH_DELAY + 4, () -> {
            List<WarningZone> zones = zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true);
            CoreTests.eq(h, SunHerald.STAGE_PATCHES[1], zones.size(), "a steady zone per patch");
            CoreTests.eq(h, SunHerald.STAGE_PATCHES[1], boss.fallbackPatches().size(), "fallback patches");
            count[0] = zones.size();
            zone[0] = zones.get(0).position();
            p.teleportTo(zone[0].x, zone[0].y, zone[0].z);
            dealt[0] = 0;
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no burn during the stage change");
            p.teleportTo(zone[0].x, zone[0].y, zone[0].z);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + SunHerald.SUN_FIRE_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the fallback patch burnt the player after the stage change");
            Vec3 away = h.absoluteVec(onIsland(8.5, 6.5));
            p.teleportTo(away.x, away.y, away.z);
            boss.forceAttack("sunburst", p);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + SunHerald.SUN_FIRE_EVERY + 7, () -> {
            boss.abortAttack();
            CoreTests.eq(h, count[0], zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true).size(),
                    "the patches' zones outlived the attack cut short");
            CoreTests.eq(h, 0, boss.ignite(h.absoluteVec(onIsland(4.5, 8.5)), SunHerald.RAIN_FIRE_RADIUS, 100), "no cell lit");
            CoreTests.eq(h, 1, zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.RAIN_FIRE_RADIUS, true).size(), "a rain patch's steady zone");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
            clearMinions(h);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the minion

    /**
     * Never more than four of the herald's minions alive (ten asked for: four); they are Ember Acolytes and die with
     * the herald. In a batch of its own: minions.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "herald_minions")
    public static void acolytesKeepTheCapAndDieWithTheHerald(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        SunHerald boss = herald(h, new BlockPos(8, 2, 8), 1);
        boss.setNoAi(true);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.summonMinions(10), "minions made of ten asked for");
            for (BossMinion m : boss.minions()) h.assertTrue(m instanceof EmberAcolyte, "an Ember Acolyte");
            CoreTests.eq(h, 0, boss.summonMinions(1), "none past the cap");
            boss.setNoAi(false);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(10, () -> {
            long alive = h.getLevel().getEntitiesOfClass(EmberAcolyte.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24), EmberAcolyte::isAlive).size();
            CoreTests.eq(h, 0L, alive, "acolytes alive once the herald died");
            h.getLevel().getServer().getPlayerList().remove(p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The Ember Acolyte's touch: once its spawn is over it moves to a survival player, winds up and hits on its impact
     * tick (not before), for 5 times the boss damage multiplier, and sets the player alight. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_minion_combat")
    public static void emberAcolyteSearsAndBurns(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        SunHerald boss = herald(h, new BlockPos(13, 2, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1}, emergedAt = {-1};
        float[] lost = {0};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the acolyte appears");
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
            h.assertTrue(hitAt[0] > 0, "the acolyte hit the player");
            h.assertTrue(swungAt[0] >= emergedAt[0] && emergedAt[0] >= 62 + BossMinion.SPAWN_TICKS,
                    "no hit during its spawn: emerged at " + emergedAt[0] + ", swung at " + swungAt[0]);
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the hit");
            float want = (float) (5 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            h.assertTrue(p.getRemainingFireTicks() > 0, "the touch set the player alight");
            h.assertTrue(p.getLastDamageSource() != null && p.getLastDamageSource().getEntity() == m[0], "the acolyte dealt it");
            h.assertTrue(m[0].fireImmune(), "a fire spirit: fire immune");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    // ------------------------------------------------------------------ AI rules

    /**
     * A player hovering in creative-style flight: the flying rule brings the skyward spears, which ground it; a player on
     * the floor under it is never hit (the spears fly at their target only). A batch of its own (the flier).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_air_rule", skyAccess = true)
    public static void flierMeetsTheSkywardSpears(GameTestHelper h) {
        ServerPlayer p = flier(h, new Vec3(8.5, 10, 6.5));
        ServerPlayer under = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        SunHerald boss = herald(h, ON, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] underDealt = tracker(h, boss, under);
        List<String> used = new ArrayList<>();
        Vec3 up = h.absoluteVec(new Vec3(8.5, 10, 6.5));
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (a != null && (used.isEmpty() || !used.get(used.size() - 1).equals(a.id))) used.add(a.id);
            p.setHealth(p.getMaxHealth());
            if (!p.hasEffect(GroundedEffect.GROUNDED)) {
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(up.x, up.y, up.z); // hovering
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            CoreTests.eq(h, List.of("skyward_spears"), used, "the herald's answer");
            CoreTests.eq(h, 0f, underDealt[0], "damage to the player under the flier");
            done(h, boss, p, under);
        });
    }

    /** Five arrows from about 20 blocks away at the herald in {@code phase}; {@code check} after 30 ticks. */
    private static void rangedCheese(GameTestHelper h, int phase, BiConsumer<SunHerald, boolean[]> check) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(0.5, 2, 0.5));
        SunHerald boss = herald(h, new BlockPos(15, 2, 15), phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("heliacal_rise"), 0);
        boss.setHome(h.absolutePos(new BlockPos(8, 2, 8)));
        boolean[] rose = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("heliacal_rise")) rose[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.runAfterDelay(START - 1, () -> boss.setNoAi(false));
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(START + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new ItemStack(Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(START + 30, () -> {
            check.accept(boss, rose);
            if (boss.currentAttack() != null) boss.abortAttack();
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The ranged rule in stage 3: arrows from about 20 blocks away bring the heliacal rise, its gap closer, not the ward. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "herald_ranged", skyAccess = true)
    public static void rangedCheeseBringsTheRise(GameTestHelper h) {
        rangedCheese(h, 2, (boss, rose) -> {
            h.assertTrue(rose[0], "the herald answered with its rise");
            h.assertFalse(boss.isWarded(), "no ward when the rise could answer");
        });
    }

    /** Before stage 3 it has no gap closer (the spec makes the rise stage 3's): the ranged rule raises the ward. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "herald_ranged_ward")
    public static void rangedCheeseRaisesTheWardBeforeStageThree(GameTestHelper h) {
        rangedCheese(h, 1, (boss, rose) -> {
            h.assertFalse(rose[0], "no rise before stage 3");
            h.assertTrue(boss.isWarded(), "the ward is up");
        });
    }

    /** A stone hut round the player (7x7 inside, 4 high, roofed), so no boss outside can see it. */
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

    /**
     * The hiding answer: it steps out of the light next to the hidden player, inside the hut, and swings its staff; no
     * wall broken (its supernova asks players to find cover, so it never takes cover away).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "herald_hiding")
    public static void hidingTargetIsBlinkedTo(GameTestHelper h) {
        List<BlockPos> hut = hut(h, 1, 1);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 5.5));
        SunHerald boss = herald(h, new BlockPos(13, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("dawn_blade"), 0);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(5, () -> {
            h.assertFalse(boss.hasLineOfSight(p), "the hut hides the player");
            h.assertTrue(boss.answerHidden(p), "the herald answered");
            h.assertTrue(boss.distanceTo(p) < 4, "it stepped next to the player: " + boss.distanceTo(p));
            CoreTests.eq(h, boss.attack("dawn_blade"), boss.currentAttack(), "its staff swings");
            CoreTests.eq(h, 0, boss.arena().count(), "no wall broken");
            boss.abortAttack();
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : hut) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ a real fight

    /**
     * A real fight on the herald's own AI over a floating island, through all three stages (its sun fire, its acolytes
     * and its rise included), then its death: once the death scene is over, the island and the air over it are exactly as
     * before. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 800, batch = "herald_fight", skyAccess = true)
    public static void realFightRestoresTheArena(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 12.5);
        Map<BlockPos, BlockState> before = snapshot(h, withAirOver(island));
        Vec3 stand = h.absoluteVec(onIsland(8.5, 3.5));
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 3.5));
        SunHerald boss = herald(h, onIsland(8.5, 9.5), 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        boolean[] burnt = {false};
        int fightEnd = 560;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.clearFire();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(stand.x, stand.y, stand.z);
                p.setOnGround(true);
                if (!boss.sunFireCells().isEmpty()) burnt[0] = true;
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 320) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the herald survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(burnt[0], "sun fire burnt during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "island blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(48);
            clearDrops(h, around);
            clearMinions(h);
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            clearIsland(h, island);
            unforce(h.getLevel());
            h.succeed();
        });
    }
}
