package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Every boss's arena mechanics in the Trial's colosseum (B2b decisions A and K): the boss at the centre C with home C, its
 * edits forced with the hooks of its own test class, then removed: the edits happened, and are restored. One batch per
 * boss (the arena reaches far past the test's floor; each test has its own far origin, TrialTestKit.grid).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialArenaMechanicsTests {
    private TrialArenaMechanicsTests() {}

    /** When a test starts what it forces (the boss ticks by then: the arena's chunks tick entities, TrialTestKit.arena). */
    static final int START = 20;

    /**
     * A boss loaded straight into stage {@code phase} at C (its feet on the floor, {@code lift} higher for a flier), home
     * C: the boss test classes' spawners at an absolute place. Unpinned when the test ends (the arena's cleanup discards it).
     */
    static <T extends CelestialBoss> T bossAt(GameTestHelper h, EntityType<T> type, BlockPos c, int phase, float yaw, double lift) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        T boss = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        boss.moveTo(c.getX() + 0.5, c.getY() + lift, c.getZ() + 0.5, yaw, 0);
        boss.setHome(c);
        h.getLevel().addFreshEntity(boss);
        TrialTestKit.afterTest(h, () -> {
            AiRuleTests.unpin(boss);
            CoreTests.clearWeather(h.getLevel()); // the Storm Titan's stage change starts a thunderstorm
        });
        return boss;
    }

    /** A survival player at C + {@code offset}, kept at full health, removed when the test ends. */
    static ServerPlayer playerAt(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + 0.5 + dx, c.getY(), c.getZ() + 0.5 + dz));
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        return p;
    }

    /** The boss keeps this player as its target (FrostTitanTests.target). */
    static void pin(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    /** Its minions leave as they come (StormTitanTests.discardMinionsAsTheyCome): they would take a rod's or a pylon's spot. */
    static void discardMinions(GameTestHelper h, CelestialBoss boss) {
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard();
        });
    }

    /** The boss stays where it stood (StormTitanTests.holdInPlace). */
    static void holdInPlace(GameTestHelper h, Supplier<? extends CelestialBoss> boss) {
        Vec3[] stand = {null};
        h.onEachTick(() -> {
            CelestialBoss b = boss.get();
            if (b == null || !b.isAlive()) return;
            if (stand[0] == null) stand[0] = b.position();
            else if (b.position().distanceToSqr(stand[0]) > 1e-4) b.teleportTo(stand[0].x, stand[0].y, stand[0].z);
        });
    }

    /** Damage the boss dealt the player, the player healed each tick (StormTitanTests.tracker). */
    static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    /** A sturdier test player (SunHeraldTests.sturdy): 100 health. */
    static void sturdy(ServerPlayer p) {
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        p.setHealth(p.getMaxHealth());
    }

    /**
     * A test player standing still on the ground (NebulaLeviathanTests.stand without its heal, as Task 7's ring test: a
     * tick's callbacks run in no fixed order, and a heal before the {@link #tracker}'s would erase the hit it counts; the
     * tracker heals the player itself).
     */
    static void stand(ServerPlayer p) {
        p.setOnGround(true);
        p.setDeltaMovement(Vec3.ZERO);
    }

    /** The boss's warning zones of this shape and size (SunHeraldTests.zones). */
    static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, double size, boolean steadyOnly) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(40),
                z -> z.shape() == shape && Math.abs(z.size() - size) < 0.01 && (!steadyOnly || z.isSteady()));
    }

    /** The floor's top and the 3 blocks over it within {@code r} of C's column: what a boss's edits change. */
    static Map<BlockPos, BlockState> snapshot(ServerLevel level, BlockPos c, int r) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                for (int dy = -1; dy <= 3; dy++) {
                    BlockPos p = c.offset(dx, dy, dz);
                    out.put(p, level.getBlockState(p));
                }
            }
        }
        return out;
    }

    /** Up to 8 positions whose state differs from the snapshot. */
    static List<String> changes(ServerLevel level, Map<BlockPos, BlockState> before) {
        List<String> out = new ArrayList<>();
        before.forEach((p, s) -> {
            BlockState now = level.getBlockState(p);
            if (now != s && out.size() < 8) out.add(p + ": " + s + " -> " + now);
        });
        return out;
    }

    /** The boss removed: no edit left, the floor as before. */
    static void restored(GameTestHelper h, CelestialBoss boss, Map<BlockPos, BlockState> before) {
        boss.discard();
        CoreTests.eq(h, 0, boss.arena().count(), "every edit restored");
        CoreTests.eq(h, List.of(), changes(h.getLevel(), before), "the floor as before");
    }

    /** Frost Titan: the stage change freezes the trial stone (natural ground); its glacier walls rise; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_frost", timeoutTicks = 400)
    public static void frostTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_FROST);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 8);
        FrostTitan boss = bossAt(h, Titans.FROST_TITAN.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack wall = boss.attack("glacier_wall");
        int stage2 = 2, wallAt = stage2 + CelestialBoss.TRANSITION_TICKS + 8, impact = wallAt + 1 + wall.impactTick();
        clock.at(stage2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(stage2 + FrostTitan.FREEZE_RADIUS[1] * FrostTitan.FREEZE_STEP + 6, () -> {
            int frozen = 0;
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    if (dx * dx + dz * dz <= 64 && level.getBlockState(c.offset(dx, -1, dz)).is(Blocks.PACKED_ICE)) frozen++;
                }
            }
            h.assertTrue(frozen >= 150, "the stage change froze the trial stone within 8: " + frozen + " tops");
        });
        clock.at(wallAt, () -> boss.forceAttack(wall, p));
        clock.at(wallAt + wall.duration() + 3, () -> AiRuleTests.idle(boss)); // its end set its own cooldown
        // Three walls of about 43 blocks each (129 in a run, Task 11): at least 90, so one wall alone (a partial regression) fails.
        clock.at(impact + 8, () -> h.assertTrue(boss.arena().positions(FrostTitan.FROST).size() >= 90,
                "three glacier walls rose: " + boss.arena().positions(FrostTitan.FROST).size() + " frost blocks"));
        clock.at(impact + 12, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Tide Titan: its tide floods the floor as water and reef edits (the test overworld's plains: A4's warm biome is Task 8's JSON test); all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_tide", timeoutTicks = 300)
    public static void tideTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_TIDE);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 14);
        TideTitan boss = bossAt(h, Titans.TIDE_TITAN.get(), c, 1, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack tide = boss.attack("rising_tide");
        int impact = START + 1 + tide.impactTick();
        clock.at(START, () -> boss.forceAttack(tide, p));
        clock.at(impact + TideTitan.TIDE_LAYER_DELAY + 12, () -> {
            h.assertTrue(boss.hasTide(), "the tide stands");
            h.assertTrue(boss.arena().count() > 100, "as arena edits: " + boss.arena().count());
            h.assertTrue(level.getFluidState(c.offset(0, 0, 5)).isSource(), "a water source on the floor 5 out");
        });
        clock.at(impact + TideTitan.TIDE_LAYER_DELAY + 14, () -> {
            restored(h, boss, before);
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -12; dz <= 12; dz++) {
                    for (int dy = 0; dy <= 1; dy++) h.assertTrue(level.getFluidState(c.offset(dx, dy, dz)).isEmpty(), "no water left at " + dx + ", " + dz);
                }
            }
            h.succeed();
        });
    }

    /** Storm Titan: its stage change grows lightning rods round it (two edits each); all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_storm", timeoutTicks = 300)
    public static void stormTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_STORM);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 14);
        StormTitan boss = bossAt(h, Titans.STORM_TITAN.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setSkyCalm(true);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss);
        holdInPlace(h, () -> boss);
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + 45, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            h.assertTrue(boss.rodTips().size() >= StormRuinTests.MIN_RODS, "rods grew: " + boss.rodTips().size());
            CoreTests.eq(h, boss.rodTips().size() * 2, boss.arena().count(), "two edits per rod");
            for (BlockPos tip : boss.rodTips()) {
                h.assertTrue(level.getBlockState(tip).is(Blocks.LIGHTNING_ROD) && level.getBlockState(tip.below()).is(Blocks.LIGHTNING_ROD),
                        "a rod of two lightning rods at " + tip);
            }
        });
        clock.at(START + 47, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Magma Titan: the trial stone cracks (natural ground) and its stage change runs magma cracks through it; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_magma", timeoutTicks = 300)
    public static void magmaTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_MAGMA);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 18);
        MagmaTitan boss = bossAt(h, Titans.MAGMA_TITAN.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss);
        holdInPlace(h, () -> boss);
        BlockPos own = c.offset(10, -1, 10); // the test's own crack, in the floor's top
        clock.at(5, () -> {
            CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(Vec3.atBottomCenterOf(c.offset(10, 0, 10)), MagmaTitan.CRACKS, ArenaEditData.FOREVER),
                    "the trial stone cracks");
            h.assertTrue(level.getBlockState(own).is(Blocks.MAGMA_BLOCK), "magma in the floor's top");
        });
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            List<BlockPos> cracks = boss.arena().positions(MagmaTitan.CRACKS);
            long stage = cracks.stream().filter(q -> !q.equals(own)).count(); // the stage's alone (Task 11 fix)
            h.assertTrue(stage >= MagmaTitan.CRACK_LINES * 3, "the stage change's magma cracks through the floor, the test's own left out: " + stage);
            for (BlockPos q : cracks) {
                h.assertTrue(level.getBlockState(q).is(Blocks.MAGMA_BLOCK) && level.getBlockState(q.above()).isAir(), "magma with air over it at " + q);
            }
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + 6, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Sentinel Construct: its stage change raises four pylons round C; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_sentinel", timeoutTicks = 300)
    public static void sentinelInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_SENTINEL);
        Map<BlockPos, BlockState> before = snapshot(h.getLevel(), c, 32);
        ServerPlayer p = playerAt(h, c, 0, 16);
        SentinelConstruct boss = bossAt(h, Empire.SENTINEL.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss); // SentinelConstructTests.noDrones
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int risen = START + SentinelConstruct.PYLON_HEIGHT * SentinelConstruct.PYLON_ROW_DELAY + 4;
        clock.at(risen, () -> {
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT * SentinelConstruct.PYLON_HEIGHT, boss.arena().positions(SentinelConstruct.PYLONS).size(),
                    "every pylon block stands");
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, boss.livePylons().size(), "four live pylons");
        });
        clock.at(risen + 2, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Ender Colossus: its stage change raises three crystal pillars and calls two guards onto the floor; all restored, the guards gone. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_colossus", timeoutTicks = 300)
    public static void colossusInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_COLOSSUS);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, -12);
        EnderColossus boss = bossAt(h, Empire.COLOSSUS.get(), c, 0, 180, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        Supplier<List<SentinelConstruct>> guards = () -> level.getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(32),
                CelestialBoss::minorBoss);
        h.onEachTick(() -> { // EnderColossusTests: the guards and Riftlings held still, so they move nothing the test watches
            for (SentinelConstruct g : guards.get()) g.setNoAi(true);
            for (BossMinion m : boss.minions()) m.setNoAi(true);
        });
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(5 + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT * EnderColossus.PILLAR_HEIGHT, boss.arena().positions(EnderColossus.PILLARS).size(),
                    "every pillar block stands");
            List<SentinelConstruct> g = guards.get();
            CoreTests.eq(h, 2, g.size(), "two guards at stage 2");
            for (SentinelConstruct s : g) {
                h.assertTrue(s.onGround() || level.getBlockState(s.blockPosition().below()).isSolid(), "a guard stands on the floor");
            }
        });
        clock.at(5 + CelestialBoss.TRANSITION_TICKS, () -> {
            List<SentinelConstruct> g = guards.get();
            restored(h, boss, before);
            h.assertTrue(g.stream().allMatch(SentinelConstruct::isRemoved), "its guards went with it");
            h.succeed();
        });
    }

    /** Void Sovereign: a collapse pit one block deep under its target, back after the hold; its throne crumbles the outer ring; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_void", timeoutTicks = 520)
    public static void voidSovereignInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_VOID);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer inner = playerAt(h, c, 0, 3);
        VoidSovereign boss = bossAt(h, Abyss.VOID_SOVEREIGN.get(), c, 2, 180, 0);
        boss.setNoAi(true);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, inner);
        AiRuleTests.idle(boss);
        BossAttack collapse = boss.attack("collapse"), throne = boss.attack("abyssal_throne");
        int impact = START + 1 + collapse.impactTick();
        clock.at(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(collapse, inner);
        });
        clock.at(impact + 1, () -> {
            h.assertTrue(level.getBlockState(c.offset(0, -1, 3)).isAir(), "the floor under the player caved in");
            h.assertTrue(level.getBlockState(c.offset(0, -2, 3)).is(TrialItems.TRIAL_BRICKS.get()), "one block deep: the bricks under it stay");
            h.assertFalse(boss.arena().positions(VoidSovereign.COLLAPSE_TAG).isEmpty(), "the pit is an arena edit");
        });
        int back = impact + VoidSovereign.COLLAPSE_HOLD + 3;
        clock.at(back, () -> {
            h.assertTrue(level.getBlockState(c.offset(0, -1, 3)).is(TrialItems.TRIAL_STONE.get()), "the floor came back after the hold");
            h.assertTrue(boss.arena().positions(VoidSovereign.COLLAPSE_TAG).isEmpty(), "no collapse edit left");
        });
        int throneAt = back + 2, crumble0 = throneAt + 1 + throne.impactTick() + VoidSovereign.THRONE_WARN;
        clock.at(throneAt, () -> {
            AiRuleTests.idle(boss);
            boss.forceAttack(throne, inner);
        });
        clock.at(crumble0 + 2, () -> {
            h.assertTrue(boss.throneRunning(), "the throne runs");
            h.assertTrue(level.getBlockState(c.offset(17, -1, 0)).isAir(), "its outer ring (16 to 18) crumbled");
            h.assertTrue(level.getBlockState(c.offset(17, -2, 0)).is(TrialItems.TRIAL_BRICKS.get()), "one block deep");
            h.assertTrue(level.getBlockState(c.offset(0, -1, 3)).is(TrialItems.TRIAL_STONE.get()), "the floor within 6 stands");
            h.assertFalse(boss.arena().positions(VoidSovereign.THRONE_TAG).isEmpty(), "the ring is an arena edit");
        });
        clock.at(crumble0 + 4, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /**
     * Astral Seraph: its stage change raises three crystal pillars round it, on the floor's top about 8 out (it stands at
     * C, the ground under it is the floor); all restored.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_seraph", timeoutTicks = 300)
    public static void seraphInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_SERAPH);
        Map<BlockPos, BlockState> before = snapshot(h.getLevel(), c, 32);
        AstralSeraph boss = bossAt(h, Stars.SERAPH.get(), c, 0, 0, 0); // no player: no target, it stays put (AstralSeraphTests)
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int after = 5 + CelestialBoss.TRANSITION_TICKS + 4;
        clock.at(after, () -> {
            for (int k = 0; k < AstralSeraph.PILLARS; k++) {
                h.assertTrue(boss.pillarStands(k), "pillar " + k + " stands with its crystal");
                List<BlockPos> blocks = boss.arena().positions(AstralSeraph.PILLAR + k);
                CoreTests.eq(h, AstralSeraph.PILLAR_HEIGHT, blocks.size(), "pillar " + k + "'s blocks");
                BlockPos bottom = blocks.stream().min(java.util.Comparator.comparingInt(BlockPos::getY)).orElseThrow();
                double d = Math.hypot(bottom.getX() - c.getX(), bottom.getZ() - c.getZ());
                h.assertTrue(bottom.getY() == c.getY() && Math.abs(d - AstralSeraph.PILLAR_RADIUS) <= 2.5,
                        "pillar " + k + " stands on the floor's top about 8 out: " + bottom.subtract(c) + ", " + d + " out");
            }
            CoreTests.eq(h, AstralSeraph.PILLARS * AstralSeraph.PILLAR_HEIGHT, boss.arena().count(), "each pillar's blocks are arena edits");
        });
        clock.at(after + 2, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /**
     * Nebula Leviathan: no rim in the colosseum (the floor's edge is 40 out, past its rim scan); its rifts open on the ring
     * of the floor (Task 7), with the ring's own hint, and strike a player standing in one once the stage change is over;
     * no block changes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_leviathan", timeoutTicks = 300)
    public static void leviathanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_LEVIATHAN);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 6.5));
        NebulaLeviathan boss = bossAt(h, Stars.LEVIATHAN.get(), c, 0, 0, 1);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        h.onEachTick(() -> stand(p));
        Vec3[] rift = {null};
        boolean[] hazardHit = {false}; // what struck it was a hazard of the leviathan's (the rift), not one of its attacks
        h.onEachTick(() -> {
            DamageSource src = p.getLastDamageSource();
            if (rift[0] != null && src != null && src.getEntity() == boss && src.is(com.celestialascent.boss.BossHazardDamage.TYPE)) hazardHit[0] = true;
        });
        clock.at(START, () -> {
            h.assertTrue(boss.rimColumns().isEmpty(), "the floor's edge is out of reach: no rim");
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, boss.riftRing().size(), "a ring spot per stretch of the rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(START + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            List<BlockPos> spots = boss.riftSpots();
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, spots.size(), "its rifts opened");
            for (BlockPos s : spots) {
                double d = Math.hypot(s.getX() - c.getX(), s.getZ() - c.getZ());
                h.assertTrue(s.getY() == c.getY() - 1 && d >= NebulaLeviathan.RIFT_RING_MIN - 1 && d <= NebulaLeviathan.RIFT_RING_MAX + 1,
                        "a rift on the floor's top, " + d + " out");
                h.assertTrue(level.getBlockState(s).is(TrialItems.TRIAL_STONE.get()) && level.getBlockState(s.above()).isAir(),
                        "a rift on the trial stone at C + " + s.subtract(c));
            }
            CoreTests.eq(h, spots.size(), zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(), "a zone on each rift");
            CoreTests.eq(h, 0, boss.arena().count(), "no arena edit");
            h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.hint.nebula_rifts"), "the ring's own hint (coordinator answer 2)");
            rift[0] = Vec3.atBottomCenterOf(spots.get(0).above());
            dealt[0] = 0; // only what comes after this counts
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no strike during the stage change");
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "a rift struck the player standing in it");
            h.assertTrue(hazardHit[0], "the strike was a hazard's (the rift's)");
            restored(h, boss, before);
            CoreTests.eq(h, 0, zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(), "the rifts closed with it");
            h.succeed();
        });
    }

    /**
     * Sun Herald: a cover pillar hides a player from its core, the open floor does not (the clip its supernova burns by);
     * its stage change kindles sun fire on the floor's top, 5 to 11 out; it rises its full height under the open sky; all
     * restored.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_herald", timeoutTicks = 460)
    public static void heraldInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_HERALD);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 8);
        sturdy(p);
        double a = Math.toRadians(22.5); // pillar 0's angle (TrialArena.pillars)
        ServerPlayer hidden = playerAt(h, c, 27 * Math.cos(a), 27 * Math.sin(a)); // healed every tick: the rise's rain aims at them too
        ServerPlayer open = playerAt(h, c, 27, 0); // between pillars 7 and 0
        SunHerald boss = bossAt(h, Stars.HERALD.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss); // SunHeraldTests.clearMinions
        double[] highest = {0};
        h.onEachTick(() -> highest[0] = Math.max(highest[0], boss.getY() - c.getY()));
        clock.at(3, () -> {
            Vec3 core = boss.position().add(0, boss.getBbHeight() / 2, 0);
            CoreTests.eq(h, HitResult.Type.BLOCK, boss.coverBetween(core, hidden).getType(), "a cover pillar hides the player behind it");
            CoreTests.eq(h, HitResult.Type.MISS, boss.coverBetween(core, open).getType(), "the open floor hides nobody");
        });
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + SunHerald.PATCH_DELAY + 4, () -> {
            List<BlockPos> cells = boss.sunFireCells();
            h.assertTrue(cells.size() >= SunHerald.STAGE_PATCHES[1], "patches kindled: " + cells.size() + " cells");
            for (BlockPos cell : cells) {
                double d = Math.hypot(cell.getX() - c.getX(), cell.getZ() - c.getZ());
                h.assertTrue(cell.getY() == c.getY() && level.getBlockState(cell).is(Stars.SUN_FIRE.get()), "sun fire on the floor's top at " + cell);
                h.assertTrue(d >= SunHerald.PATCH_MIN - SunHerald.PATCH_RADIUS - 1 && d <= SunHerald.PATCH_MAX + SunHerald.PATCH_RADIUS + 1,
                        "a patch 5 to 11 out (and its radius): " + d);
            }
        });
        int stage3 = START + CelestialBoss.TRANSITION_TICKS + 5;
        clock.at(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        BossAttack rise = boss.attack("heliacal_rise");
        int riseAt = stage3 + CelestialBoss.TRANSITION_TICKS + 5;
        clock.at(riseAt, () -> {
            AiRuleTests.idle(boss);
            highest[0] = 0;
            boss.forceAttack(rise, p);
        });
        clock.at(riseAt + rise.duration() + 4, () -> {
            h.assertTrue(highest[0] > SunHerald.RISE_HEIGHT - 0.5, "it rose its full height under the open sky: " + highest[0]);
            restored(h, boss, before);
            for (int dx = -TrialArena.PILLAR_RADIUS; dx <= TrialArena.PILLAR_RADIUS; dx++) {
                for (int dz = -TrialArena.PILLAR_RADIUS; dz <= TrialArena.PILLAR_RADIUS; dz++) {
                    h.assertFalse(level.getBlockState(c.offset(dx, 0, dz)).is(Stars.SUN_FIRE.get()), "no sun fire left at " + dx + ", " + dz);
                }
            }
            h.succeed();
        });
    }
}
