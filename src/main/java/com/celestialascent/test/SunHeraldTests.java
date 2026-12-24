package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.stars.EmberAcolyte;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunFireBlock;
import com.celestialascent.stars.SunFireDamage;
import com.celestialascent.stars.SunHerald;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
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
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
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
     * A hit's own knockback never carries anyone off the island (the framework's {@link com.celestialascent.boss.BossKnockback}, which replaced the herald's own EdgeGuard): the herald's hit on a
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
     * beside it and the herald's own Ember Acolyte in it are not. Nothing is set alight. The burn is its own damage type
     * ({@link SunFireDamage}), the herald's: it knocks nobody back (the players in it never move), a raised shield does
     * not block it, and a potion of Fire Resistance does not erase it (it is no fire damage).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fire_burn")
    public static void sunFireBurnsWhoStandsInIt(GameTestHelper h) {
        ServerPlayer in = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer beside = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer shielded = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 5.5));
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.pin(boss, beside);
        AiRuleTests.idle(boss);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 6.5));
        float[] burnt = tracker(h, boss, in), spared = tracker(h, boss, beside), blocked = tracker(h, boss, shielded);
        in.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 400));
        EmberAcolyte[] acolyte = {null};
        int[] lit = {0};
        h.runAfterDelay(START - 5, () -> {
            boss.setNoAi(false);
            lit[0] = boss.ignite(h.absoluteVec(new Vec3(4.5, 2, 5.5)), 1.5, 200);
            CoreTests.eq(h, 1, boss.summonMinions(1), "an acolyte");
            acolyte[0] = (EmberAcolyte) boss.minions().get(0);
            acolyte[0].setNoAi(true);
            raiseShield(h, shielded, boss);
        });
        Vec3 inAt = h.absoluteVec(new Vec3(4.5, 2, 4.5)), shieldAt = h.absoluteVec(new Vec3(3.5, 2, 5.5));
        Vec3 acolyteAt = h.absoluteVec(new Vec3(5.5, 2, 5.5));
        List<String> pushed = new ArrayList<>();
        h.onEachTick(() -> {
            // Test players keep any velocity for good: a burn that knocked them back shows here until it is cleared.
            for (ServerPlayer p : List.of(in, shielded)) {
                if (p.getDeltaMovement().lengthSqr() > 1e-9 && pushed.size() < 4) pushed.add(p.getScoreboardName() + " at " + h.getTick() + ": " + p.getDeltaMovement());
                p.setDeltaMovement(Vec3.ZERO);
            }
            in.teleportTo(inAt.x, inAt.y, inAt.z);
            shielded.teleportTo(shieldAt.x, shieldAt.y, shieldAt.z);
            if (acolyte[0] != null) acolyte[0].teleportTo(acolyteAt.x, acolyteAt.y, acolyteAt.z);
        });
        float pigBefore = pig.getMaxHealth();
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 9, lit[0], "cells lit (a 3x3 patch)");
            h.assertTrue(h.getLevel().getBlockState(BlockPos.containing(inAt)).is(Stars.SUN_FIRE.get()), "the player stands in sun fire");
            h.assertTrue(shielded.isBlocking(), "the shield is raised");
            burnt[0] = 0;
            spared[0] = 0;
            blocked[0] = 0;
            pushed.clear();
        });
        h.runAfterDelay(START + 2 * SunHerald.SUN_FIRE_EVERY + 1, () -> {
            float pulse = (float) (SunHerald.SUN_FIRE_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(burnt[0] >= 2 * pulse - 0.05f && burnt[0] <= 3 * pulse + 0.05f, "two or three pulses burnt the player: " + burnt[0]);
            CoreTests.eq(h, 0f, spared[0], "damage to the player beside it");
            h.assertTrue(pig.getHealth() < pigBefore, "the pig in it burnt");
            CoreTests.eq(h, acolyte[0].getMaxHealth(), acolyte[0].getHealth(), "the herald's acolyte's health");
            h.assertFalse(in.isOnFire() || pig.isOnFire(), "nothing set alight");
            DamageSource src = in.getLastDamageSource();
            h.assertTrue(src != null && src.is(SunFireDamage.TYPE) && src.getEntity() == boss, "the herald's sun-fire burn: " + src);
            h.assertFalse(src.is(DamageTypeTags.IS_FIRE), "no fire damage (Fire Resistance does not erase it)");
            CoreTests.eq(h, List.of(), pushed, "players the burn knocked back");
            h.assertTrue(blocked[0] >= 2 * pulse - 0.05f, "the raised shield did not block the burn: " + blocked[0]);
            CoreTests.eq(h, 0, shielded.getOffhandItem().getDamageValue(), "the shield took nothing");
            AiRuleTests.unpin(boss);
            pig.discard();
            done(h, boss, in, beside, shielded);
            clearMinions(h);
            h.succeed();
        });
    }

    /**
     * Raises a shield in a test player's off hand, facing that entity, until it blocks (after 5 ticks of use). The test
     * player's connection is never ticked, so this ticks its use (as {@code Bosses2Tests} does).
     */
    private static void raiseShield(GameTestHelper h, ServerPlayer p, net.minecraft.world.entity.Entity facing) {
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        p.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < 5; i++) p.doTick();
        p.lookAt(EntityAnchorArgument.Anchor.FEET, facing.position());
        h.assertTrue(p.isBlocking(), "the player blocks with its shield");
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
     * tick (not before), for {@link EmberAcolyte#DAMAGE} times the boss damage multiplier; it sets nothing alight (the
     * herald's side never lights an entity: its burn is in the hit). In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_minion_combat")
    public static void emberAcolyteSears(GameTestHelper h) {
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
            CoreTests.eq(h, 7f, EmberAcolyte.DAMAGE, "the acolyte's hit (5, and half of the 1.x burn folded in)");
            float want = (float) (EmberAcolyte.DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            h.assertFalse(p.getRemainingFireTicks() > 0 || p.isOnFire(), "the touch sets nothing alight");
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

    // ------------------------------------------------------------------ the supernova reaches up, retries only who was hit

    /**
     * The supernova reaches up: a player on a pillar 4 blocks high, in the open, burns (its zone lies on the floor, but it
     * hits everyone in its reach whom its core sees), and one behind a block on the same pillar is spared. A batch of
     * its own (reach 40).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_nova_pillar")
    public static void supernovaReachesAPillarTop(GameTestHelper h) {
        for (int x = 6; x <= 10; x++) {
            for (int z = 5; z <= 6; z++) {
                for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
            }
        }
        for (int y = 6; y <= 7; y++) h.setBlock(new BlockPos(10, y, 6), Blocks.STONE_BRICKS); // cover on the pillar top
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 6, 5.5));
        ServerPlayer hidden = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 6, 5.5));
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, open);
        AiRuleTests.idle(boss);
        float[] openDealt = tracker(h, boss, open), coverDealt = tracker(h, boss, hidden);
        BossAttack nova = boss.attack("supernova");
        h.runAfterDelay(START, () -> {
            openDealt[0] = 0;
            coverDealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(nova, open);
        });
        h.runAfterDelay(START + nova.duration() + 3, () -> {
            float scaled = (float) (SunHerald.NOVA_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(openDealt[0] - scaled) < 0.05f, "the player on the pillar in the open burned: " + openDealt[0]);
            CoreTests.eq(h, 0f, coverDealt[0], "damage behind the block on the pillar");
            done(h, boss, open, hidden);
            h.succeed();
        });
    }

    /**
     * Only who the burst reached at its impact is tried again: a player behind cover as the supernova bursts, who steps
     * into the open on the next tick, is never burnt (the burst is over), while the player in the open was. A batch of
     * its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_nova_late")
    public static void supernovaSparesALateArrival(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE_BRICKS);
        }
        ServerPlayer late = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 4.5));
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5));
        lateArrival(h, "supernova", 2, open, late, new Vec3(10.5, 2, 4.5), SunHerald.NOVA_DAMAGE);
    }

    /** The same for the sunburst: a player who steps into its circle the tick after the blast is not hurt. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_burst_late")
    public static void sunburstSparesALateArrival(GameTestHelper h) {
        ServerPlayer late = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer in = Bosses2Tests.survivalPlayer(h, NEAR);
        lateArrival(h, "sunburst", 0, in, late, new Vec3(6.5, 2, 10.5), SunHerald.SUNBURST_DAMAGE);
    }

    /**
     * Forces {@code id} on {@code hit}, who stands in its reach; {@code late} stands out of it until the impact, then at
     * {@code stepTo} (in its reach) for the rest of the attack. {@code hit} takes {@code want} (before the multiplier),
     * {@code late} nothing.
     */
    private static void lateArrival(GameTestHelper h, String id, int phase, ServerPlayer hit, ServerPlayer late, Vec3 stepTo, float want) {
        SunHerald boss = herald(h, ON, phase);
        boss.setNoAi(true);
        target(h, boss, hit);
        AiRuleTests.idle(boss);
        float[] hitDealt = tracker(h, boss, hit), lateDealt = tracker(h, boss, late);
        Vec3 hitAt = hit.position(), lateFrom = late.position(), lateTo = h.absoluteVec(stepTo);
        boolean[] stepped = {false};
        h.onEachTick(() -> {
            hit.setDeltaMovement(Vec3.ZERO);
            hit.teleportTo(hitAt.x, hitAt.y, hitAt.z);
            late.setDeltaMovement(Vec3.ZERO);
            Vec3 at = stepped[0] ? lateTo : lateFrom;
            late.teleportTo(at.x, at.y, at.z);
        });
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            hitDealt[0] = 0;
            lateDealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, hit);
        });
        h.runAfterDelay(START + 1 + a.impactTick(), () -> {
            // The impact has come (this tick's level tick ran first): the player in reach is hurt or was already counted.
            h.assertTrue(hitDealt[0] > 0 || hit.getHealth() < hit.getMaxHealth(), id + ": the impact came before the late player steps in");
            stepped[0] = true;
            late.teleportTo(lateTo.x, lateTo.y, lateTo.z);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            float scaled = (float) (want * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(hitDealt[0] - scaled) < 0.05f, id + ": the player in reach at the impact: " + hitDealt[0]);
            CoreTests.eq(h, 0f, lateDealt[0], id + ": damage to the player who stepped in after the impact");
            done(h, boss, hit, late);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ zones under a roof, the landing's way

    /**
     * A low hut round the player (inside x0+1..x0+3, z0+1..z0+3, two blocks high, roofed at helper y 4); the positions
     * placed, to take it away again. With {@code wide}, the inside is 5 by 5 (x0+1..x0+5).
     */
    private static List<BlockPos> lowHut(GameTestHelper h, int x0, int z0, boolean wide) {
        int n = wide ? 6 : 4;
        List<BlockPos> out = new ArrayList<>();
        for (int x = x0; x <= x0 + n; x++) {
            for (int z = z0; z <= z0 + n; z++) {
                for (int y = 2; y <= 4; y++) {
                    boolean wall = x == x0 || x == x0 + n || z == z0 || z == z0 + n || y == 4;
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

    /** Zones of that shape and size whose origin lies within {@code r} blocks (horizontally) of {@code e}. */
    private static List<WarningZone> zonesNear(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, double size, net.minecraft.world.entity.Entity e, double r) {
        return zones(h, boss, shape, size, false).stream()
                .filter(z -> Math.hypot(z.getX() - e.getX(), z.getZ() - e.getZ()) <= r).toList();
    }

    /**
     * The ground its zones under a creature use, looked for from the feet: the floor in the open; a 1-high step (room over
     * it) is ground; inside a low hut the floor, never the roof over it; a column inside a wall (2 high, roofed) is no
     * ground at all, so no zone or fire lands in it or on the roof over it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = MECHANICS)
    public static void groundUnderTheFeetHasRoom(GameTestHelper h) {
        List<BlockPos> hut = lowHut(h, 1, 1, false);
        h.setBlock(new BlockPos(10, 2, 4), Blocks.STONE_BRICKS); // a step
        SunHerald boss = herald(h, new BlockPos(12, 2, 12), 1);
        boss.setNoAi(true);
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        h.runAfterDelay(2, () -> {
            Vec3 open = h.absoluteVec(new Vec3(8.5, 2, 8.5)), step = h.absoluteVec(new Vec3(10.5, 2, 4.5));
            Vec3 inHut = h.absoluteVec(new Vec3(3.5, 2, 3.5)), wall = h.absoluteVec(new Vec3(1.5, 2, 3.5));
            Vec3 g = boss.groundAt(open.x, open.z, floor);
            h.assertTrue(g != null && Math.abs(g.y - floor) < 1e-6, "the open floor: " + g);
            g = boss.groundAt(step.x, step.z, floor);
            h.assertTrue(g != null && Math.abs(g.y - (floor + 1)) < 1e-6, "on the step: " + g);
            g = boss.groundAt(inHut.x, inHut.z, floor);
            h.assertTrue(g != null && Math.abs(g.y - floor) < 1e-6, "the hut's floor, not its roof: " + g);
            CoreTests.eq(h, null, boss.groundAt(wall.x, wall.z, floor), "ground in the hut's wall");
            done(h, boss);
            clearHut(h, hut);
            h.setBlock(new BlockPos(10, 2, 4), Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * The eclipse's circle under a player in a low hut lies on the hut's floor, where the player is, not on its roof:
     * the ground is looked for from the player's feet. The strike hurts the player inside. A batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_hut_eclipse")
    public static void eclipseCircleLiesUnderARoof(GameTestHelper h) {
        List<BlockPos> hut = lowHut(h, 1, 1, false);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        BossAttack eclipse = boss.attack("eclipse");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(eclipse, p);
        });
        h.runAfterDelay(START + 1 + eclipse.impactTick() - 4, () -> {
            List<WarningZone> under = zonesNear(h, boss, Telegraph.Shape.CIRCLE, SunHerald.ECLIPSE_RADIUS, p, 1);
            h.assertFalse(under.isEmpty(), "the first strike's circle under the player shows");
            for (WarningZone z : under) h.assertTrue(Math.abs(z.getY() - floor) < 0.05, "the circle lies on the hut's floor: " + (z.getY() - floor));
        });
        h.runAfterDelay(START + eclipse.duration() + 3, () -> {
            h.assertTrue(dealt[0] > 0, "the strikes hurt the player in the hut");
            done(h, boss, p);
            clearHut(h, hut);
            h.succeed();
        });
    }

    /**
     * The rise over a player in a low hut: its rain's circles lie on the hut's floor and its sun fire burns there, never
     * on the roof; its landing (beside the player, inside the hut) is out of its way through the roof, so it comes
     * straight down where it rose, its circle on the floor outside. A batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "herald_hut_rise", skyAccess = true)
    public static void riseRainsUnderARoof(GameTestHelper h) {
        List<BlockPos> hut = lowHut(h, 0, 0, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 2.5));
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        sturdy(p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        Vec3 start = h.absoluteVec(Vec3.atBottomCenterOf(ON));
        BossAttack rise = boss.attack("heliacal_rise");
        int impact = START + 1 + rise.impactTick();
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(rise, p);
        });
        h.runAfterDelay(impact + 4, () -> {
            List<WarningZone> globs = zonesNear(h, boss, Telegraph.Shape.CIRCLE, SunHerald.RAIN_RADIUS, p, 1.5);
            h.assertFalse(globs.isEmpty(), "the glob aimed at the player shows");
            for (WarningZone z : globs) h.assertTrue(Math.abs(z.getY() - floor) < 0.05, "the glob's circle lies on the hut's floor: " + (z.getY() - floor));
        });
        h.runAfterDelay(impact + SunHerald.RAIN_FALL + 3, () -> {
            List<BlockPos> cells = boss.sunFireCells();
            long inside = cells.stream().filter(c -> Math.hypot(c.getX() + 0.5 - p.getX(), c.getZ() + 0.5 - p.getZ()) <= 2).count();
            h.assertTrue(inside > 0, "sun fire burns where the glob landed, in the hut: " + cells);
            for (BlockPos c : cells) h.assertTrue(c.getY() < floor + 2, "no sun fire on the roof: " + c + " (floor " + floor + ")");
        });
        h.runAfterDelay(impact + SunHerald.LAND_ZONE_AT + 2, () -> {
            List<WarningZone> landing = zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.LAND_RADIUS, false);
            CoreTests.eq(h, 1, landing.size(), "the landing's circle");
            WarningZone z = landing.get(0);
            h.assertTrue(Math.abs(z.getY() - floor) < 0.05, "the landing's circle lies on the floor: " + (z.getY() - floor));
            h.assertTrue(Math.hypot(z.getX() - start.x, z.getZ() - start.z) < 0.5, "straight down where it rose (the roof is in the way)");
        });
        h.runAfterDelay(START + rise.duration() + 3, () -> {
            h.assertTrue(Math.hypot(boss.getX() - start.x, boss.getZ() - start.z) < 0.5 && Math.abs(boss.getY() - start.y) < 0.05,
                    "it came down where it rose: " + boss.position().subtract(start));
            done(h, boss, p);
            clearHut(h, hut);
            h.succeed();
        });
    }

    /**
     * A wall in the way of the landing's glide (3 high, 3 thick, between the herald and its target): it comes straight
     * down where it rose, on the floor, never onto or against the wall. A batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "herald_rise_wall", skyAccess = true)
    public static void riseLandsStraightDownWhenAWallIsInTheWay(GameTestHelper h) {
        for (int x = 4; x <= 12; x++) {
            for (int z = 8; z <= 10; z++) {
                for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        sturdy(p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        Vec3 start = h.absoluteVec(Vec3.atBottomCenterOf(ON));
        BossAttack rise = boss.attack("heliacal_rise");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(rise, p);
        });
        h.runAfterDelay(START + rise.duration() + 3, () -> {
            Vec3 off = boss.position().subtract(start);
            h.assertTrue(Math.hypot(off.x, off.z) < 0.5, "it came straight down where it rose: " + off);
            h.assertTrue(Math.abs(off.y) < 0.05, "on the floor, not on the wall: " + off);
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ thin blocks at the feet

    /** The thin stands (helper x, z of the block a player stands in, 4 apart): an open door, a closed door, a ladder, an open trapdoor. */
    private static final int[][] THIN = {{2, 4}, {6, 4}, {10, 4}, {14, 4}};
    private static final String[] THIN_NAMES = {"in an open door", "in a closed door", "on a ladder", "in an open trapdoor"};

    /**
     * Builds the {@link #THIN} stands on the floor: an open and a closed door (both halves), a ladder 3 high on a wall of
     * stone bricks north of it, an open trapdoor. Each collides only along one side of its block, the full block high,
     * never at the block's middle. The positions placed (absolute), to take them away again.
     */
    private static List<BlockPos> thinStands(GameTestHelper h) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        List<BlockPos> out = new ArrayList<>();
        BiConsumer<BlockPos, BlockState> put = (rel, s) -> {
            BlockPos at = h.absolutePos(rel);
            h.getLevel().setBlock(at, s, quiet);
            out.add(at);
        };
        for (int k = 0; k < 2; k++) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.OPEN, k == 0);
            put.accept(new BlockPos(THIN[k][0], 2, THIN[k][1]), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            put.accept(new BlockPos(THIN[k][0], 3, THIN[k][1]), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
        for (int y = 2; y <= 4; y++) {
            put.accept(new BlockPos(THIN[2][0], y, THIN[2][1] - 1), Blocks.STONE_BRICKS.defaultBlockState());
            put.accept(new BlockPos(THIN[2][0], y, THIN[2][1]), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        }
        put.accept(new BlockPos(THIN[3][0], 2, THIN[3][1]),
                Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH).setValue(TrapDoorBlock.OPEN, true));
        return out;
    }

    /**
     * The ground the herald's zones under a creature use at helper {@code x, z}, from feet {@code feet} over the floor:
     * {@code want} over the floor, or none for null.
     */
    private static void groundCase(GameTestHelper h, SunHerald boss, double floor, String what, double x, double z, double feet, Double want) {
        Vec3 v = h.absoluteVec(new Vec3(x, 0, z));
        Vec3 g = boss.groundAt(v.x, v.z, floor + feet);
        if (want == null) CoreTests.eq(h, null, g, what);
        else h.assertTrue(g != null && Math.abs(g.y - (floor + want)) < 1e-6, what + ": " + (g == null ? "none" : g.y - floor) + ", not " + want);
    }

    /** A survival player standing in the middle of each {@link #THIN} stand, on the floor, not moving. */
    private static List<ServerPlayer> thinPlayers(GameTestHelper h) {
        List<ServerPlayer> out = new ArrayList<>();
        for (int[] s : THIN) out.add(Bosses2Tests.survivalPlayer(h, new Vec3(s[0] + 0.5, 2, s[1] + 0.5)));
        return out;
    }

    /**
     * The ground under a point is judged at that point: a door (open or closed), a ladder and an open trapdoor collide
     * only along one side of their block, the full block high, so a player standing in one (at the block's middle) has
     * the floor under it, and so has one climbing the ladder 2 up; a point inside a door's side is in a wall. What held
     * before still holds: a bottom slab (half a block up), a top slab (a block up), a carpet, snow (one layer lies on the
     * floor; three show their drawn top), a fence and a wall at the feet (the ground under them), a 1-thick floor with a
     * ceiling 2 up (the floor).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = MECHANICS)
    public static void groundUnderThePointInThinBlocks(GameTestHelper h) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        List<BlockPos> placed = thinStands(h);
        BiConsumer<BlockPos, BlockState> put = (rel, s) -> {
            BlockPos at = h.absolutePos(rel);
            h.getLevel().setBlock(at, s, quiet);
            placed.add(at);
        };
        put.accept(new BlockPos(2, 2, 8), Blocks.STONE_BRICK_SLAB.defaultBlockState());
        put.accept(new BlockPos(5, 2, 8), Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        put.accept(new BlockPos(8, 2, 8), Blocks.WHITE_CARPET.defaultBlockState());
        put.accept(new BlockPos(11, 2, 8), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
        put.accept(new BlockPos(14, 2, 8), Blocks.SNOW.defaultBlockState());
        put.accept(new BlockPos(2, 2, 12), Blocks.OAK_FENCE.defaultBlockState());
        put.accept(new BlockPos(5, 2, 12), Blocks.COBBLESTONE_WALL.defaultBlockState());
        put.accept(new BlockPos(8, 4, 12), Blocks.STONE_BRICKS.defaultBlockState()); // a ceiling 2 up
        SunHerald boss = herald(h, new BlockPos(12, 2, 13), 1);
        boss.setNoAi(true);
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        h.runAfterDelay(2, () -> {
            for (int k = 0; k < THIN.length; k++) groundCase(h, boss, floor, THIN_NAMES[k], THIN[k][0] + 0.5, THIN[k][1] + 0.5, 0, 0.0);
            groundCase(h, boss, floor, "climbing the ladder 2 up", THIN[2][0] + 0.5, THIN[2][1] + 0.5, 2, 0.0);
            groundCase(h, boss, floor, "inside the closed door's side", THIN[1][0] + 0.5, THIN[1][1] + 0.95, 0, null);
            groundCase(h, boss, floor, "on a bottom slab", 2.5, 8.5, 0.5, 0.5);
            groundCase(h, boss, floor, "on a top slab", 5.5, 8.5, 1, 1.0);
            groundCase(h, boss, floor, "on a carpet", 8.5, 8.5, 1 / 16.0, 1 / 16.0);
            groundCase(h, boss, floor, "on three snow layers", 11.5, 8.5, 0.25, 0.375);
            groundCase(h, boss, floor, "in one snow layer", 14.5, 8.5, 0, 0.125);
            groundCase(h, boss, floor, "a fence at the feet", 2.5, 12.5, 0, 0.0);
            groundCase(h, boss, floor, "a wall at the feet", 5.5, 12.5, 0, 0.0);
            groundCase(h, boss, floor, "under a ceiling 2 up", 8.5, 12.5, 0, 0.0);
            done(h, boss);
            for (BlockPos p : placed) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * A player standing in an open door, a closed door, a ladder or an open trapdoor gets the eclipse's circle on the
     * floor under it (not none, as when the door's or the ladder's full-height side read as a wall at the feet; not at
     * head height, on the open trapdoor's side) and is struck. A batch of its own (four players).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_thin_eclipse")
    public static void eclipseStrikesInDoorsAndOnLadders(GameTestHelper h) {
        List<BlockPos> stands = thinStands(h);
        List<ServerPlayer> players = thinPlayers(h);
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        target(h, boss, players.get(0));
        AiRuleTests.idle(boss);
        List<float[]> dealt = new ArrayList<>();
        for (ServerPlayer p : players) dealt.add(tracker(h, boss, p));
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        BossAttack eclipse = boss.attack("eclipse");
        h.runAfterDelay(START, () -> {
            for (float[] d : dealt) d[0] = 0;
            for (ServerPlayer p : players) stand(p);
            boss.setNoAi(false);
            boss.forceAttack(eclipse, players.get(0));
        });
        h.runAfterDelay(START + 1 + eclipse.impactTick() - 4, () -> {
            for (int k = 0; k < players.size(); k++) {
                List<WarningZone> under = zonesNear(h, boss, Telegraph.Shape.CIRCLE, SunHerald.ECLIPSE_RADIUS, players.get(k), 1);
                h.assertFalse(under.isEmpty(), THIN_NAMES[k] + ": the first strike's circle under the player shows");
                for (WarningZone z : under) {
                    h.assertTrue(Math.abs(z.getY() - floor) < 0.05, THIN_NAMES[k] + ": the circle lies on the floor: " + (z.getY() - floor));
                }
            }
        });
        h.runAfterDelay(START + eclipse.duration() + 3, () -> {
            for (int k = 0; k < players.size(); k++) h.assertTrue(dealt.get(k)[0] > 0, THIN_NAMES[k] + ": the strikes hurt the player");
            done(h, boss, players.toArray(ServerPlayer[]::new));
            clearHut(h, stands);
            h.succeed();
        });
    }

    /**
     * The rain's first wave aims a glob at each player standing in an open door, a closed door, a ladder or an open
     * trapdoor: its circle lies on the floor under the player and the glob strikes. Where the glob's lead and jitter
     * fall into a wall or a door's side, it comes under the player's feet instead. A batch of its own (the rise).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_thin_rise", skyAccess = true)
    public static void riseRainsIntoDoorsAndOntoLadders(GameTestHelper h) {
        List<BlockPos> stands = thinStands(h);
        List<ServerPlayer> players = thinPlayers(h);
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, players.get(0));
        AiRuleTests.idle(boss);
        List<float[]> dealt = new ArrayList<>();
        for (ServerPlayer p : players) dealt.add(tracker(h, boss, p));
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        BossAttack rise = boss.attack("heliacal_rise");
        int impact = START + 1 + rise.impactTick();
        h.runAfterDelay(START, () -> {
            for (float[] d : dealt) d[0] = 0;
            for (ServerPlayer p : players) stand(p);
            boss.setNoAi(false);
            boss.forceAttack(rise, players.get(0));
        });
        h.runAfterDelay(impact + 4, () -> {
            for (int k = 0; k < players.size(); k++) {
                ServerPlayer p = players.get(k);
                List<WarningZone> globs = zonesNear(h, boss, Telegraph.Shape.CIRCLE, SunHerald.RAIN_RADIUS, p, 1.5);
                h.assertFalse(globs.isEmpty(), THIN_NAMES[k] + ": the glob aimed at the player shows");
                // The aimed glob lies on the floor (rainSpot, pinned by rainAimedIntoAWallComesUnderTheFeet); a stray
                // round its home may land on top of a stand nearby, which is fine.
                h.assertTrue(globs.stream().anyMatch(z -> Math.abs(z.getY() - floor) < 0.05),
                        THIN_NAMES[k] + ": the glob's circle lies on the floor: " + globs.stream().map(z -> z.getY() - floor).toList());
            }
        });
        h.runAfterDelay(impact + SunHerald.RAIN_FALL + 3, () -> {
            for (int k = 0; k < players.size(); k++) h.assertTrue(dealt.get(k)[0] > 0, THIN_NAMES[k] + ": the glob struck the player");
            done(h, boss, players.toArray(ServerPlayer[]::new));
            clearHut(h, stands);
            h.succeed();
        });
    }

    /**
     * Where a glob comes down, for a given aim point ({@link SunHerald#rainSpot}; the rain aims its lead plus a random
     * jitter): aimed into the stone bricks behind a player on a ladder, into the side of the closed door a player stands
     * in, or onto the top of the side of the open trapdoor a player stands in (a block up: no step for the player), under
     * the player's feet; aimed at open floor beside a player, at that point on the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = MECHANICS)
    public static void rainAimedIntoAWallComesUnderTheFeet(GameTestHelper h) {
        List<BlockPos> stands = thinStands(h);
        List<ServerPlayer> players = thinPlayers(h);
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        ServerPlayer ladder = players.get(2), closed = players.get(1), open = players.get(0), trap = players.get(3);
        // the middle of the stone bricks behind the ladder, at the player's feet
        Vec3 wall = h.absoluteVec(new Vec3(THIN[2][0] + 0.5, 2, THIN[2][1] - 0.5));
        // the closed door's side (a north-facing door collides along the south of its block)
        Vec3 side = new Vec3(closed.getX(), closed.getY(), h.absoluteVec(new Vec3(0, 2, THIN[1][1] + 0.95)).z);
        // the open trapdoor's side (open, facing north: along the south of its block), a block high with air over it
        Vec3 edge = new Vec3(trap.getX(), trap.getY(), h.absoluteVec(new Vec3(0, 2, THIN[3][1] + 0.95)).z);
        CoreTests.eq(h, null, boss.groundAt(wall.x, wall.z, ladder.getY()), "the aim point is in the wall");
        Vec3 ledge = boss.groundAt(edge.x, edge.z, trap.getY());
        h.assertTrue(ledge != null && Math.abs(ledge.y - floor - 1) < 0.05, "the trapdoor's side is ground a block up: " + ledge);
        for (Object[] c : new Object[][]{{ladder, wall, "into the ladder's wall"}, {closed, side, "into the closed door's side"},
                {trap, edge, "onto the open trapdoor's side"}}) {
            ServerPlayer p = (ServerPlayer) c[0];
            Vec3 aim = (Vec3) c[1];
            Vec3 at = boss.rainSpot(p, aim);
            h.assertTrue(at != null, c[2] + ": a spot");
            h.assertTrue(Math.abs(at.x - p.getX()) < 1e-6 && Math.abs(at.z - p.getZ()) < 1e-6, c[2] + ": under the feet, not " + at);
            h.assertTrue(Math.abs(at.y - floor) < 0.05, c[2] + ": on the floor: " + (at.y - floor));
        }
        Vec3 aside = open.position().add(0.3, 0, 1.6);
        Vec3 at = boss.rainSpot(open, aside);
        h.assertTrue(at != null && Math.abs(at.x - aside.x) < 1e-6 && Math.abs(at.z - aside.z) < 1e-6, "open floor: at the aim point, not " + at);
        h.assertTrue(Math.abs(at.y - floor) < 0.05, "open floor: on the floor");
        done(h, boss, players.toArray(ServerPlayer[]::new));
        clearHut(h, stands);
        h.succeed();
    }

    /**
     * The rain leads a player by its own move, not its delta movement: the server never sees a player's walking there,
     * and a test player keeps its last knockback in it forever. A mock player sends no moves, so its lead is where it
     * stands whatever its delta movement; given a move (as a client's would set it), the lead is {@code RAIN_LEAD} (10)
     * of them ahead, level. Anything else is led by its delta movement.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = MECHANICS)
    public static void rainLeadsAPlayerByItsOwnMove(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 2);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 6.5));
        p.setDeltaMovement(0.8, 0.1, 0); // a knockback the test player keeps
        Vec3 lead = boss.rainLead(p);
        h.assertTrue(lead.distanceTo(p.position()) < 1e-9, "no move sent: led to where it stands, not by its delta movement: " + lead.subtract(p.position()));
        p.setKnownMovement(new Vec3(0.12, 0.3, -0.05));
        lead = boss.rainLead(p);
        h.assertTrue(lead.distanceTo(p.position().add(1.2, 0, -0.5)) < 1e-9, "led 10 of its moves ahead, level: " + lead.subtract(p.position()));
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(12, 2, 6));
        pig.setNoAi(true);
        pig.setDeltaMovement(0.05, 0, 0.02);
        lead = boss.rainLead(pig);
        h.assertTrue(lead.distanceTo(pig.position().add(0.5, 0, 0.2)) < 1e-9, "a mob: by its delta movement: " + lead.subtract(pig.position()));
        pig.discard();
        done(h, boss, p);
        h.succeed();
    }

    // ------------------------------------------------------------------ its kindling

    /**
     * A herald saved with its next kindling due and loaded again kindles it from {@code passiveTick} (the time is saved:
     * a kindling far ahead survives an unload or a restart); its death drops the time, so its save has none.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "herald_kindle_reload")
    public static void nextKindleSurvivesAReload(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5)); // an enemy in its arena
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        SunHerald boss = herald(h, ON, 1);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        SunHerald[] back = {null};
        long[] due = {0};
        clock.at(5, () -> {
            due[0] = h.getLevel().getGameTime() - 10; // overdue
            boss.kindleAt(due[0]);
            CompoundTag saved = boss.saveWithoutId(new CompoundTag());
            CoreTests.eq(h, due[0], saved.getLong("NextKindle"), "the saved next kindling");
            boss.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
            SunHerald b = Stars.HERALD.get().create(h.getLevel());
            b.load(saved);
            h.getLevel().addFreshEntity(b);
            AiRuleTests.idle(b);
            CoreTests.eq(h, due[0], b.nextKindle(), "the loaded next kindling");
            CoreTests.eq(h, List.of(), b.sunFireCells(), "no sun fire yet");
            b.setNoAi(false); // passiveTick runs only with its AI
            back[0] = b;
        });
        clock.at(5 + 4, () -> {
            h.assertTrue(back[0].nextKindle() > due[0], "the overdue kindling came: next " + back[0].nextKindle());
            h.assertFalse(zones(h, back[0], Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true).isEmpty(), "its warnings show");
        });
        clock.at(5 + 4 + SunHerald.KINDLE_WARN + 4, () -> {
            SunHerald b = back[0];
            h.assertFalse(b.sunFireCells().isEmpty(), "its fire came");
            b.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(b.isDeadOrDying(), "it died");
            CompoundTag dead = b.saveWithoutId(new CompoundTag());
            h.assertFalse(dead.contains("NextKindle"), "a dead herald saves no next kindling");
            b.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            clearMinions(h);
            h.succeed();
        });
    }

    /** The {@code hint.<key>} action-bar messages a test player was sent (its connection keeps every packet). */
    private static int hintsReceived(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return -1;
        int n = 0;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals("message.celestialascent.hint." + key)) n++;
        }
        return n;
    }

    /**
     * A kindling due while the herald is staggered waits as long as the stagger lasted: it comes {@code STAGGER_TICKS}
     * after its time, not on the first tick after the stagger (its kindling is its own ambient attack, paused while it
     * reels, and must not catch up). Staggered by a player's hits (poise), timed by the herald's own clock.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "herald_kindle_stagger")
    public static void staggerDelaysTheKindling(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5)); // an enemy in its arena
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        SunHerald boss = herald(h, ON, 1);
        BossClock clock = BossClock.of(h, boss);
        AiRuleTests.idle(boss);
        long[] due = {0};
        clock.at(5, () -> {
            due[0] = h.getLevel().getGameTime() + 15; // falls in the stagger to come
            boss.kindleAt(due[0]);
            for (int i = 0; i < 2; i++) {
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().indirectMagic(p, p), (float) (0.05 * boss.effectiveMaxHealth()));
            }
        });
        clock.at(7, () -> h.assertTrue(boss.isStaggered(), "the hits staggered it"));
        clock.at(5 + 1 + CelestialBoss.STAGGER_TICKS + 4, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            CoreTests.eq(h, due[0] + CelestialBoss.STAGGER_TICKS, boss.nextKindle(), "the kindling waits as long as the stagger lasted");
        });
        clock.at(5 + 15 + CelestialBoss.STAGGER_TICKS + 4, () -> {
            h.assertTrue(boss.nextKindle() > due[0] + CelestialBoss.STAGGER_TICKS, "it kindled at its moved time: next " + boss.nextKindle());
        });
        clock.at(5 + 15 + CelestialBoss.STAGGER_TICKS + 8 + SunHerald.KINDLE_WARN, () -> {
            done(h, boss, p);
            clearMinions(h);
            h.succeed();
        });
    }

    /**
     * An idle herald kindles nothing: in stage 2 with its kindling due, no target and no player in its arena, no patch
     * kindles; once a player comes it kindles. Its sun-fire hint comes once a stage: a second kindling sends none.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_kindle_idle")
    public static void idleHeraldKindlesNothing(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 1);
        AiRuleTests.idle(boss);
        ServerPlayer[] p = {null};
        h.runAfterDelay(5, () -> boss.kindleAt(h.getLevel().getGameTime() - 1));
        h.runAfterDelay(35, () -> {
            CoreTests.eq(h, List.of(), boss.sunFireCells(), "sun fire kindled by an idle herald");
            CoreTests.eq(h, 0, zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true).size(), "kindling warnings of an idle herald");
            h.assertTrue(boss.nextKindle() <= h.getLevel().getGameTime(), "the kindling still waits");
            p[0] = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        });
        h.runAfterDelay(41, () -> {
            h.assertFalse(zones(h, boss, Telegraph.Shape.CIRCLE, SunHerald.PATCH_RADIUS, true).isEmpty(), "a player in its arena: it kindles");
            p[0].setHealth(p[0].getMaxHealth());
            boss.kindleAt(h.getLevel().getGameTime());
        });
        h.runAfterDelay(47, () -> {
            h.assertTrue(boss.nextKindle() > h.getLevel().getGameTime(), "the second kindling came");
            CoreTests.eq(h, 1, hintsReceived(p[0], "sun_fire"), "sun-fire hints in one stage");
        });
        h.runAfterDelay(47 + SunHerald.KINDLE_WARN + 4, () -> {
            done(h, boss, p[0]);
            clearMinions(h);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ its sun fire: patches, breaches

    /**
     * A fallback patch burns wherever it lies: one beyond the arena's reach (its home 40 blocks away, so its cells are
     * refused and it burns as a steady zone) still burns the player standing in it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_fire_far")
    public static void fallbackPatchBurnsBeyondTheArena(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        h.onEachTick(() -> {
            p.setDeltaMovement(Vec3.ZERO);
            p.teleportTo(at.x, at.y, at.z);
        });
        h.runAfterDelay(START - 5, () -> {
            boss.setHome(h.absolutePos(new BlockPos(8, 2, 8)).offset(ArenaEdits.RADIUS + 8, 0, 0));
            boss.setNoAi(false);
            CoreTests.eq(h, 0, boss.ignite(at, 1.5, 200), "no cell lit beyond the arena's reach");
            CoreTests.eq(h, 1, boss.fallbackPatches().size(), "a fallback patch instead");
        });
        h.runAfterDelay(START, () -> dealt[0] = 0);
        h.runAfterDelay(START + 2 * SunHerald.SUN_FIRE_EVERY + 1, () -> {
            float pulse = (float) (SunHerald.SUN_FIRE_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(dealt[0] >= 2 * pulse - 0.05f, "the fallback patch burnt the player: " + dealt[0]);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A patch over cells already burning lights only the others (they keep their own time: lighting them again would
     * change nothing and count them twice); stage patches keep off burning cells altogether, so a new patch has no holes
     * where an older one goes out.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "herald_fire_overlap")
    public static void patchSkipsCellsAlreadyBurning(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 5, boss.ignite(h.absoluteVec(new Vec3(4.5, 2, 4.5)), 1.0, 40), "the first patch");
            CoreTests.eq(h, 3, boss.ignite(h.absoluteVec(new Vec3(5.5, 2, 4.5)), 1.0, 200), "the second, over two burning cells");
            CoreTests.eq(h, 8, boss.sunFireCells().size(), "cells burning");
            boss.ignite(h.absoluteVec(new Vec3(8.5, 2, 6.5)), 3.5, 200);
            List<BlockPos> cells = boss.sunFireCells();
            List<Vec3> spots = boss.patchSpots(8);
            h.assertFalse(spots.isEmpty(), "room for stage patches");
            for (Vec3 s : spots) {
                for (BlockPos c : cells) {
                    h.assertTrue(Math.hypot(c.getX() + 0.5 - s.x, c.getZ() + 0.5 - s.z) > SunHerald.PATCH_RADIUS,
                            "a stage patch at " + s + " over the burning cell " + c);
                }
            }
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Sun fire never burns on a pillar or a wall: a patch over a pillar exactly 2 high lights the floor round it, never
     * the pillar's top; a 1-high step in it burns on its top (one steps onto it).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "herald_fire_pillar")
    public static void patchSparesAPillarTop(GameTestHelper h) {
        h.setBlock(new BlockPos(8, 2, 6), Blocks.STONE_BRICKS);
        h.setBlock(new BlockPos(8, 3, 6), Blocks.STONE_BRICKS); // a pillar 2 high
        h.setBlock(new BlockPos(10, 2, 6), Blocks.STONE_BRICKS); // a step
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        h.runAfterDelay(5, () -> {
            boss.ignite(h.absoluteVec(new Vec3(9.0, 2, 6.5)), 2.5, 200);
            List<BlockPos> cells = boss.sunFireCells();
            BlockPos top = h.absolutePos(new BlockPos(8, 4, 6)), step = h.absolutePos(new BlockPos(10, 3, 6));
            h.assertFalse(cells.contains(top), "no sun fire on the pillar's top: " + cells);
            h.assertTrue(cells.contains(step), "sun fire on the step: " + cells);
            h.assertTrue(cells.stream().anyMatch(c -> c.getY() == top.getY() - 2), "sun fire on the floor round the pillar: " + cells);
            boss.discard();
            for (BlockPos p : List.of(new BlockPos(8, 2, 6), new BlockPos(8, 3, 6), new BlockPos(10, 2, 6))) h.setBlock(p, Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * What players do to sun fire, each followed by the patch's expiry: a block put over a cell stays (a player's block
     * wins), water poured into a cell washes it (and the source is taken away with the record: the framework restores
     * the original wherever the boss's block or something replaceable stands), a blast puts a cell out. After its time
     * no sun fire and no edit are left, and the water dries up. Sun fire is no safe ground for a push ({@link SafePush}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "herald_fire_breach")
    public static void sunFireBreachedThenExpires(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        BlockPos block = new BlockPos(6, 2, 8), water = new BlockPos(8, 2, 8), blast = new BlockPos(13, 2, 2);
        int life = 60;
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, 5, boss.ignite(h.absoluteVec(new Vec3(7.5, 2, 8.5)), 1.0, life), "a patch of five cells");
            CoreTests.eq(h, 1, boss.ignite(h.absoluteVec(Vec3.atBottomCenterOf(blast)), 0.5, life), "one cell");
            Vec3 over = h.absoluteVec(new Vec3(7.5, 2, 8.5)), beside = h.absoluteVec(new Vec3(3.5, 2, 12.5));
            h.assertFalse(SafePush.safeGround(h.getLevel(), over.x, over.z, over.y), "sun fire is no safe ground to land on");
            h.assertTrue(SafePush.safeGround(h.getLevel(), beside.x, beside.z, beside.y), "the floor beside it is");
        });
        h.runAfterDelay(10, () -> {
            h.setBlock(block, Blocks.STONE);   // a player smothers a cell with a block
            h.setBlock(water, Blocks.WATER);   // and pours water into another
            Vec3 b = h.absoluteVec(Vec3.atCenterOf(blast));
            h.getLevel().explode(null, b.x, b.y, b.z, 1.0f, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(blast)).isAir(), "the blast put its cell out");
            h.assertTrue(h.getLevel().getFluidState(h.absolutePos(water)).isSource(), "the poured water stands in the cell");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(block)).is(Blocks.STONE), "the player's block stands in the cell");
        });
        h.runAfterDelay(5 + life + 3, () -> {
            CoreTests.eq(h, List.of(), boss.sunFireCells(), "sun fire after its time");
            CoreTests.eq(h, 0, boss.arena().count(), "edits left");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(block)).is(Blocks.STONE), "the player's block stays");
            h.assertFalse(h.getLevel().getFluidState(h.absolutePos(water)).isSource(), "the poured water source went with the record");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(blast)).isAir(), "the blasted cell is air");
        });
        h.runAfterDelay(5 + life + 3 + 80, () -> {
            int wet = 0;
            for (BlockPos q : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 2, 0)), h.absolutePos(new BlockPos(15, 2, 15)))) {
                if (!h.getLevel().getFluidState(q).isEmpty()) wet++;
            }
            CoreTests.eq(h, 0, wet, "water left on the floor");
            h.setBlock(block, Blocks.AIR);
            boss.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ stage b: the intro, the stage change, the death

    /**
     * The intro: the dawn (its moon sliding off its sun) on the clip's {@link SunHerald#INTRO_DAWN} and its staff striking
     * the ground on {@link SunHerald#INTRO_PLANT}, each shown {@link CelestialBoss#clipLag} ticks behind the scene and
     * both before the veterans' 40-tick intro would end; in the long intro its proclamation on
     * {@link SunHerald#INTRO_PROCLAIM}, once each.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_intro", skyAccess = true)
    public static void introDawnsAndStrikesOnTheClip(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        SunHerald boss = h.spawn(Stars.HERALD.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        CoreTests.eq(h, SunHerald.INTRO_DAWN + boss.clipLag(), boss.introDawn(), "the dawn: the clip's, shown its lag later");
        CoreTests.eq(h, SunHerald.INTRO_PLANT + boss.clipLag(), boss.introPlant(), "the staff strike: the clip's, shown its lag later");
        h.assertTrue(boss.introPlant() < CelestialBoss.INTRO_TICKS_SEEN, "the staff strikes before the veterans' intro ends: " + boss.introPlant());
        long[] dawnAt = {-1}, plantAt = {-1}, proclaimAt = {-1};
        h.onEachTick(() -> {
            // The effects come from scheduled tasks (ServerTickEvent.Post), after this test's tick callbacks.
            long now = h.getLevel().getGameTime() - boss.sceneStart() - 1;
            if (boss.dawns() > 0 && dawnAt[0] < 0) dawnAt[0] = now;
            if (boss.plants() > 0 && plantAt[0] < 0) plantAt[0] = now;
            if (boss.proclaims() > 0 && proclaimAt[0] < 0) proclaimAt[0] = now;
        });
        clock.at(4, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS, boss.sceneLength(), "the long intro (no player has defeated it)");
        });
        clock.at(CelestialBoss.INTRO_TICKS + 4, () -> {
            CoreTests.eq(h, (long) boss.introDawn(), dawnAt[0], "the dawn on its scene tick");
            CoreTests.eq(h, (long) boss.introPlant(), plantAt[0], "the staff strike on its scene tick");
            CoreTests.eq(h, (long) boss.introProclaim(), proclaimAt[0], "the proclamation on its scene tick");
            CoreTests.eq(h, List.of(1, 1, 1), List.of(boss.dawns(), boss.plants(), boss.proclaims()), "each once");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The veterans' 40-tick intro (every player around has defeated it before): the dawn and the staff strike on their
     * scene ticks, both before the intro ends; no proclamation, neither during it nor after it. Every player within 80
     * blocks counts, also mock players earlier tests left here: they are veterans until the herald has decided, then put
     * back. A batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "herald_intro_veteran", skyAccess = true)
    public static void veteransIntroStrikesButDoesNotProclaim(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(8, 2, 3)));
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald");
        Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        Map<ServerPlayer, com.celestialascent.progress.Progress> before = new HashMap<>();
        for (ServerPlayer other : h.getLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(80))) {
            com.celestialascent.progress.Progress old = com.celestialascent.progress.Progress.get(other);
            before.put(other, old);
            List<net.minecraft.resources.ResourceLocation> kills = new ArrayList<>(old.kills());
            if (!kills.contains(id)) kills.add(id);
            other.setData(com.celestialascent.progress.Progress.TYPE, new com.celestialascent.progress.Progress(kills));
        }
        SunHerald boss = h.spawn(Stars.HERALD.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        long[] dawnAt = {-1}, plantAt = {-1};
        h.onEachTick(() -> {
            long now = h.getLevel().getGameTime() - boss.sceneStart() - 1;
            if (boss.dawns() > 0 && dawnAt[0] < 0) dawnAt[0] = now;
            if (boss.plants() > 0 && plantAt[0] < 0) plantAt[0] = now;
        });
        clock.at(3, () -> {
            before.forEach((pl, old) -> {
                if (pl != p) pl.setData(com.celestialascent.progress.Progress.TYPE, old);
            });
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "veterans still see an intro");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, boss.sceneLength(), "the veterans' intro");
        });
        clock.at(CelestialBoss.INTRO_TICKS_SEEN + 4, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the veterans' intro is over");
            h.assertTrue(plantAt[0] >= 0 && plantAt[0] < CelestialBoss.INTRO_TICKS_SEEN, "the staff struck within the veterans' intro: " + plantAt[0]);
            CoreTests.eq(h, (long) boss.introDawn(), dawnAt[0], "the dawn on its scene tick");
            CoreTests.eq(h, (long) boss.introPlant(), plantAt[0], "the staff strike on its scene tick");
            CoreTests.eq(h, 0, boss.proclaims(), "no proclamation in the veterans' intro");
        });
        clock.at(boss.introProclaim() + 10, () -> {
            CoreTests.eq(h, List.of(1, 1, 0), List.of(boss.dawns(), boss.plants(), boss.proclaims()), "dawn and strike once, no proclamation later either");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A herald killed early in its long intro shows none of the intro's effects over its death: no dawn, no staff strike,
     * no proclamation (its beacon would boom over its burning out). A batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "herald_intro_killed", skyAccess = true)
    public static void introKilledMidwayShowsNoMoreOfIt(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        SunHerald boss = h.spawn(Stars.HERALD.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        clock.at(4, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS, boss.sceneLength(), "the long intro");
            h.assertTrue(boss.introDawn() > 6, "killed before its dawn");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the death");
        });
        clock.at(4 + boss.introProclaim() + 6, () -> {
            CoreTests.eq(h, List.of(0, 0, 0), List.of(boss.dawns(), boss.plants(), boss.proclaims()), "no dawn, strike or proclamation over its death");
        });
        clock.at(4 + CelestialBoss.DEATH_TICKS + 4, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the death");
            CoreTests.eq(h, SunHerald.DEATH_BURNOUT.size(), boss.embers(), "its own death played: every part's embers");
            CoreTests.eq(h, List.of(0, 0, 0), List.of(boss.dawns(), boss.plants(), boss.proclaims()), "still none of the intro");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The stage change: it bursts open once, on {@link SunHerald#phaseBurst} (the clip's {@link SunHerald#PHASE_BURST} at
     * the stage change's speed, shown its lag later), during the scene. A batch of its own (the stage's sun fire).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "herald_burst")
    public static void stageChangeBurstsOnTheClip(GameTestHelper h) {
        SunHerald boss = herald(h, ON, 0); // with its AI: a stage change starts in its AI step
        boolean[] hurt = {false};
        long[] burstAt = {-1};
        h.onEachTick(() -> {
            if (!hurt[0] && boss.tickCount >= 4) {
                hurt[0] = true;
                boss.setHealth(boss.getMaxHealth() * 0.6f);
            }
            if (boss.bursts() > 0 && burstAt[0] < 0) burstAt[0] = h.getLevel().getGameTime() - boss.sceneStart() - 1;
        });
        h.succeedWhen(() -> {
            h.assertTrue(hurt[0] && boss.phase() == 1 && !boss.inScene(), "the stage change is over");
            CoreTests.eq(h, 1 + boss.mainBlendTicks() + SunHerald.PHASE_BURST, boss.phaseBurst(), "the burst tick");
            CoreTests.eq(h, 1, boss.bursts(), "one burst");
            CoreTests.eq(h, (long) boss.phaseBurst(), burstAt[0], "the burst on its scene tick");
            boss.discard();
        });
    }

    /**
     * The death: each part's embers come on their own scene tick ({@link SunHerald#deathBurnoutTicks}: the clip's burnout
     * beats + 1, shown its lag later), halo first, body last, and it is removed at the end of the scene.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_death")
    public static void deathBurnsOutOnTheClip(GameTestHelper h) {
        SunHerald boss = herald(h, new BlockPos(8, 2, 8), 0);
        boss.setNoAi(true);
        List<Integer> embers = new ArrayList<>();
        watchEmbers(h, boss, embers);
        h.runAfterDelay(2, () -> {
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the death");
            CoreTests.eq(h, SunHerald.DEATH_BURNOUT.get(0) + 1 + boss.clipLag(), boss.deathBurnoutTicks()[0], "the first embers: the clip's, shown its lag later");
        });
        h.runAfterDelay(2 + CelestialBoss.DEATH_TICKS - 10, () -> {
            CoreTests.eq(h, java.util.Arrays.stream(boss.deathBurnoutTicks()).boxed().toList(), embers, "each part's embers on its tick");
        });
        h.runAfterDelay(2 + CelestialBoss.DEATH_TICKS + 4, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the death");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /** Records the death tick of each burst of embers. */
    private static void watchEmbers(GameTestHelper h, SunHerald boss, List<Integer> embers) {
        int[] seen = {0};
        h.onEachTick(() -> {
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            while (boss.embers() > seen[0]) {
                seen[0]++;
                embers.add(boss.deathTime);
            }
        });
    }

    /** The cinematic-scenes setting before the plain-scenes test turned it off, or null. */
    private static Boolean plainScenesBefore;

    @AfterBatch(batch = "herald_plain_scenes")
    public static void afterPlainScenes(ServerLevel level) {
        if (plainScenesBefore != null) ModConfig.CINEMATIC_SCENES.set(plainScenesBefore);
        plainScenesBefore = null;
    }

    /**
     * {@code fights.cinematicScenes=false}: no intro (so no dawn); the plain 30-tick stage change plays the 70-tick clip
     * at 2 and its burst keeps up with it; the 80-tick death plays the 140-tick clip at 1.75 and each part's embers come
     * on their scene tick, the last well before it is removed. In a batch of its own, since the config is global; it is
     * put back once the death has begun (a scene keeps the length it began with), and after the batch whatever happened.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_plain_scenes")
    public static void plainScenesFitTheirClips(GameTestHelper h) {
        plainScenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        SunHerald boss = h.spawn(Stars.HERALD.get(), new BlockPos(8, 2, 8)); // a fresh one: no intro without scenes
        boolean[] hurt = {false}, killed = {false};
        long[] burstAt = {-1};
        List<Integer> want = new ArrayList<>(), embers = new ArrayList<>();
        watchEmbers(h, boss, embers);
        h.onEachTick(() -> {
            if (!hurt[0] && boss.tickCount >= 4) {
                CoreTests.eq(h, BossScene.NONE, boss.scene(), "no intro without cinematic scenes");
                CoreTests.eq(h, 0, boss.dawns(), "no dawn either");
                hurt[0] = true;
                boss.setHealth(boss.getMaxHealth() * 0.6f);
            }
            if (boss.bursts() > 0 && burstAt[0] < 0) burstAt[0] = h.getLevel().getGameTime() - boss.sceneStart() - 1;
            if (hurt[0] && !killed[0] && boss.phase() == 1 && !boss.inScene()) {
                killed[0] = true;
                CoreTests.eq(h, 2.0, boss.sceneSpeed(BossScene.TRANSITION), "the 70-tick clip into the 30-tick stage change");
                CoreTests.eq(h, (long) boss.phaseBurst(), burstAt[0], "the burst on its scene tick");
                h.assertTrue(boss.phaseBurst() < CelestialBoss.TRANSITION_TICKS_PLAIN, "the burst within the plain stage change");
                boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
                CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "the plain death's length");
                CoreTests.eq(h, 1.75, boss.sceneSpeed(BossScene.DEATH), "the 140-tick clip into the 80-tick death");
                int[] ticks = boss.deathBurnoutTicks();
                for (int t : ticks) want.add(t);
                CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + SunHerald.DEATH_BURNOUT.get(0) + 1) / 1.75), ticks[0], "the first embers' tick");
                h.assertTrue(ticks[ticks.length - 1] < CelestialBoss.DEATH_TICKS_PLAIN - 10, "the last embers well before the end");
                afterPlainScenes(h.getLevel()); // the death keeps the length it began with
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(killed[0] && boss.isRemoved(), "the plain death is over");
            CoreTests.eq(h, want, embers, "each part's embers on its tick (the plain death's)");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
        });
    }

    /**
     * The eclipse's pillar comes down from the darkened sky through the whole column over its circle: a player climbing a
     * ladder 5 blocks up (higher than a zone's usual reach over its ground) has its circle put on the floor under it, and
     * the pillar still strikes it. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "herald_eclipse_ladder", skyAccess = true)
    public static void eclipseStrikesAPlayerUpALadder(GameTestHelper h) {
        BlockPos col = new BlockPos(4, 2, 5);
        List<BlockPos> built = new ArrayList<>();
        for (int y = 2; y <= 9; y++) {
            BlockPos wall = new BlockPos(col.getX() - 1, y, col.getZ()), ladder = new BlockPos(col.getX(), y, col.getZ());
            h.setBlock(wall, Blocks.STONE_BRICKS);
            h.setBlock(ladder, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
            built.add(wall);
            built.add(ladder);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(col.getX() + 0.5, 7, col.getZ() + 0.5));
        SunHerald boss = herald(h, ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack eclipse = boss.attack("eclipse");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(eclipse, p);
        });
        h.runAfterDelay(START + 1 + eclipse.impactTick() + 2, () -> {
            h.assertTrue(dealt[0] > 0, "the pillar struck the player 5 blocks up the ladder over its circle");
            done(h, boss, p);
            for (BlockPos b : built) h.setBlock(b, Blocks.AIR);
            h.succeed();
        });
    }
}
