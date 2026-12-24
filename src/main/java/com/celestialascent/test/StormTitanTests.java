package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.StormWeather;
import com.celestialascent.titans.StormWisp;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The Storm Titan on the 2.0 framework: every attack runs to its end on a real titan and lands on a survival player in
 * its zone, holding still through its recovery; the combo; the visual lightning that changes nothing; the gust that never
 * throws into the void; the dash; the chain's leaps (and its relay through a Storm Wisp); the static field's pulses; the
 * tempest's gaps; the eye of the storm (its calm eye, its wall, its pull, never into the void); the sky bolt on fliers;
 * the sky's strikes; the lightning rods (they grow, strike, fall when broken, survive a reload, draw no real lightning,
 * and their stand-in without arena edits); the hiding answer; the Storm Wisp; and a real fight whose arena is restored.
 *
 * <p>As in {@link TideTitanTests}: the titan stands in the test floor (stone at y 1) or on it (y 2, without AI until the
 * forced attack); players stand on it at y 2; each titan's only target is its test's player; attacks start at
 * {@link #START}, once survival test players can be hurt. From stage 2 the sky strikes at random near the players: tests
 * that count hits calm it ({@link StormTitan#setSkyCalm}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StormTitanTests {
    private StormTitanTests() {}

    private static final String ATTACKS = "storm_attacks", MECHANICS = "storm_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11), TITAN_ON = new BlockPos(8, 2, 11);
    private static final BlockPos CENTRE_AT = new BlockPos(8, 1, 8), CENTRE_ON = new BlockPos(8, 2, 8);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);
    /** A player's own push per tick (blocks): walking on land; and the friction kept per tick on land (0.6 x 0.91). */
    private static final double WALK = 0.098, LAND_FRICTION = 0.546;

    // ------------------------------------------------------------------ helpers

    /** A Storm Titan in {@code phase} (loaded so, without a stage change: no rods, no minions), no intro. */
    static StormTitan titan(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        StormTitan boss = Titans.STORM_TITAN.get().create(h.getLevel());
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

    /** Damage the boss dealt to {@code p} since the test began (reset by the test as it likes); the player is healed each tick. */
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
        for (BossMinion m : boss.minions()) m.discard();
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        CoreTests.clearWeather(h.getLevel());
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The damage of a boss hit as a player takes it: the hit times the boss damage multiplier (no armour on test players). */
    private static float scaled(float damage) {
        return (float) (damage * ModConfig.BOSS_DAMAGE_MULT.get());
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

    /** Fire blocks in the test's area and 4 blocks round it, helper y 0 to 8. */
    private static List<BlockPos> fire(GameTestHelper h) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -4; x < 20; x++) {
            for (int z = -4; z < 20; z++) {
                for (int y = 0; y <= 8; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    if (h.getLevel().getBlockState(p).is(BlockTags.FIRE)) out.add(p);
                }
            }
        }
        return out;
    }

    /** Warning zones of that shape and size within 24 blocks of the boss. */
    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, double size) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(24),
                z -> !z.isRemoved() && z.shape() == shape && Math.abs(z.size() - size) < 0.01);
    }

    /** A player at {@code r} blocks from an absolute centre, at angle {@code a} (radians, from +x toward +z), at y. */
    private static void placeAt(ServerPlayer p, Vec3 centre, double r, double a, double y) {
        p.teleportTo(centre.x + Math.cos(a) * r, y, centre.z + Math.sin(a) * r);
        p.setDeltaMovement(Vec3.ZERO);
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a titan in {@code phase} standing at {@code titanOn} (without AI until then), its target at
     * {@code playerAt}, and runs it to its end: the titan is alive, a damaging attack has hurt the player, and through
     * its whole RECOVERY the titan held still, kept the attack and dealt no ultimate damage. {@code atStart} runs right
     * after the force (the attack's onStart has run); the check comes {@code settle} ticks after the attack's end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt, boolean flying,
                                   boolean damages, BiConsumer<StormTitan, ServerPlayer> atStart, BiConsumer<StormTitan, ServerPlayer> after,
                                   int settle) {
        attackRuns(h, id, phase, titanOn, playerAt, flying, damages, atStart, after, settle, null);
    }

    /** As above; {@code diag} adds what it tells to the message when the attack did not hurt the player. */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt, boolean flying,
                                   boolean damages, BiConsumer<StormTitan, ServerPlayer> atStart, BiConsumer<StormTitan, ServerPlayer> after,
                                   int settle, java.util.function.BiFunction<StormTitan, ServerPlayer, String> diag) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        StormTitan boss = titan(h, titanOn, phase);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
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
            if (atStart != null) atStart.accept(boss, p);
        });
        h.runAfterDelay(START + a.duration() + 4 + settle, () -> {
            h.assertTrue(boss.isAlive(), id + ": the titan survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone" + (diag == null ? "" : " (" + diag.apply(boss, p) + ")"));
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt) {
        attackRuns(h, id, phase, titanOn, playerAt, false, true, null, null, 0);
    }

    // The wide moves (lightning_call's circles under every player within 30, chain_lightning's leaps, static_field's
    // circles under every player within 24, the tempest's ring and the eye's storm) reach the players of the tests beside
    // them, whose damage cooldown would then swallow their own attack's hit: each runs in a batch of its own.
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_attacks_call", skyAccess = true)
    public static void lightningCallRuns(GameTestHelper h) {
        attackRuns(h, "lightning_call", 0, TITAN_ON, MID);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void windGustRuns(GameTestHelper h) {
        attackRuns(h, "wind_gust", 0, TITAN_ON, NEAR);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void thunderClapRuns(GameTestHelper h) {
        attackRuns(h, "thunder_clap", 0, TITAN_ON, NEAR, false, true, null,
                (b, p) -> h.assertTrue(p.hasEffect(MobEffects.CONFUSION), "the clap dizzies"), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void thunderSpearRuns(GameTestHelper h) {
        attackRuns(h, "thunder_spear", 0, TITAN_ON, FAR);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void skyBoltRuns(GameTestHelper h) {
        attackRuns(h, "sky_bolt", 0, TITAN_ON, new Vec3(8.5, 10, 4.5), true, true, null, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the sky bolt grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        }, 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void stormDashRuns(GameTestHelper h) {
        // From the floor's south edge north over the player: the dash ends on the floor. Seen once without its hit: the
        // message tells how far the dash meant to go and went, and where the player stood.
        Vec3[] from = {null};
        attackRuns(h, "storm_dash", 1, new BlockPos(8, 2, 14), MID, false, true, (b, p) -> from[0] = b.position(), null, 0,
                (b, p) -> String.format("dash length %.2f, travelled %.2f, titan %s, player %s", b.dashLength(),
                        from[0] == null ? -1 : Math.hypot(b.getX() - from[0].x, b.getZ() - from[0].z), h.relativeVec(b.position()),
                        h.relativeVec(p.position())));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_attacks_chain", skyAccess = true)
    public static void chainLightningRuns(GameTestHelper h) {
        attackRuns(h, "chain_lightning", 1, TITAN_ON, MID);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "storm_attacks_static")
    public static void staticFieldRuns(GameTestHelper h) {
        // The first pulse comes 20 ticks after the impact, after the attack's own end.
        attackRuns(h, "static_field", 1, TITAN_ON, MID, false, true, null,
                (b, p) -> CoreTests.eq(h, StormTitan.STATIC_FIELDS, b.staticFields().size(), "static fields standing"), 6);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "storm_attacks_tempest", skyAccess = true)
    public static void tempestRuns(GameTestHelper h) {
        // The player 6 blocks out, half way between the gaps when the ring reaches it (12 ticks after the impact).
        attackRuns(h, "tempest", 2, CENTRE_ON, NEAR, false, true, (b, p) -> {
            double a = b.tempestAngle() + StormTitan.TEMPEST_DRIFT * 13 + Math.PI / 2;
            placeAt(p, b.position(), 6, a, b.getY());
        }, (b, p) -> h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the titan"), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "storm_attacks_eye", skyAccess = true)
    public static void eyeOfStormRuns(GameTestHelper h) {
        // 7 blocks out, standing still (test players have no physics: the pull moves nobody here): the wall reaches it.
        attackRuns(h, "eye_of_storm", 2, CENTRE_ON, new Vec3(8.5, 2, 1.5));
    }

    /** Every attack of the titan has a test above (a new attack without one fails here). */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        StormTitan boss = Titans.STORM_TITAN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("chain_lightning", "eye_of_storm", "lightning_call", "sky_bolt", "static_field", "storm_dash", "tempest",
                "thunder_clap", "thunder_spear", "wind_gust"), ids, "the Storm Titan's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String s1 : List.of("lightning_call", "wind_gust", "thunder_clap", "thunder_spear", "sky_bolt")) {
            h.assertTrue(boss.attack(s1).allowedIn(0), s1 + ": from stage 1");
        }
        for (String s2 : List.of("storm_dash", "chain_lightning", "static_field")) {
            h.assertTrue(!boss.attack(s2).allowedIn(0) && boss.attack(s2).allowedIn(1), s2 + ": from stage 2");
        }
        for (String s3 : List.of("tempest", "eye_of_storm")) {
            h.assertTrue(!boss.attack(s3).allowedIn(1) && boss.attack(s3).allowedIn(2), s3 + ": stage 3");
        }
        h.assertTrue(boss.attack("storm_dash").isGapCloser(), "storm_dash is the gap closer");
        h.assertTrue(boss.attack("sky_bolt").isAntiAir(), "sky_bolt is the anti-air move");
        h.assertTrue(boss.attack("tempest").isUltimate(), "tempest is the ultimate");
        CoreTests.eq(h, Titans.STORM_WISP.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo

    /** storm_surge runs its chain from stage 2: storm_dash, thunder_clap, chain_lightning, and the player is hurt on the way. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = MECHANICS, skyAccess = true)
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        float[] beforeChain = {-1};
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
            if (now.id.equals("chain_lightning")) beforeChain[0] = dealt[0];
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceCombo("storm_surge", p);
        });
        int length = boss.attack("storm_dash").duration() + boss.attack("thunder_clap").duration() + boss.attack("chain_lightning").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("storm_dash", "thunder_clap", "chain_lightning"), order, "the chain");
            h.assertTrue(beforeChain[0] > 0, "the dash or the clap hurt the player before the chain, " + beforeChain[0]);
            h.assertTrue(dealt[0] > beforeChain[0], "the chain hurt the player too, " + dealt[0]);
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("chain_lightning")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the lightning itself

    /**
     * The titan's lightning is visual only and changes nothing: bolts on a creeper and a pig neither charge nor turn them,
     * no fire starts (difficulty normal, where a real bolt sets fire); a bolt on oxidized copper strikes just above it
     * (the air over it) and leaves the copper weathered; a bolt on a player's lightning rod strikes just above it and
     * leaves it unpowered.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = MECHANICS, skyAccess = true)
    public static void lightningChangesNothing(GameTestHelper h) {
        StormTitan boss = titan(h, TITAN_AT, 0);
        boss.setNoAi(true);
        h.setBlock(new BlockPos(3, 1, 3), Blocks.OXIDIZED_COPPER);
        h.setBlock(new BlockPos(12, 2, 3), Blocks.LIGHTNING_ROD);
        Creeper creeper = h.spawnWithNoFreeWill(EntityType.CREEPER, new Vec3(4.5, 2, 9.5));
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(12.5, 2, 9.5));
        h.runAfterDelay(3, () -> {
            List<com.celestialascent.core.Fx2.Handle> drawn = new ArrayList<>();
            drawn.add(boss.lightningAt(creeper.position()));
            drawn.add(boss.lightningAt(pig.position()));
            drawn.add(boss.lightningAt(h.absoluteVec(new Vec3(3.5, 2, 3.5))));
            drawn.add(boss.lightningAt(h.absoluteVec(new Vec3(12.5, 3, 3.5))));
            for (com.celestialascent.core.Fx2.Handle b : drawn) {
                h.assertTrue(b.running() && b.spec().kind() == com.celestialascent.core.Fx2.Kind.BOLT, "a drawn bolt: " + b.spec());
                CoreTests.eq(h, StormTitan.BOLT_COLOR, b.spec().color(), "white-blue");
                h.assertTrue(b.spec().has(com.celestialascent.core.Fx2.FLASH), "it lights the sky");
            }
            CoreTests.eq(h, List.of(), h.getLevel().getEntitiesOfClass(LightningBolt.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(20)),
                    "no bolt entity at all (its lightning is drawn)");
        });
        h.runAfterDelay(30, () -> {
            h.assertFalse(creeper.isPowered(), "the creeper is not charged");
            h.assertTrue(pig.isAlive() && !pig.isRemoved(), "the pig is still a pig");
            CoreTests.eq(h, List.of(), fire(h), "fire");
            h.assertTrue(h.getBlockState(new BlockPos(3, 1, 3)).is(Blocks.OXIDIZED_COPPER), "the copper is still oxidized");
            h.assertFalse(h.getBlockState(new BlockPos(12, 2, 3)).getValue(LightningRodBlock.POWERED), "the player's rod is not powered");
            creeper.discard();
            pig.discard();
            boss.discard();
            h.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
            h.setBlock(new BlockPos(12, 2, 3), Blocks.AIR);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the gust, the dash

    /** The void test's platform height (players stand one higher), and its block. */
    private static final int PLATFORM_Y = 20;
    private static final Block PLATFORM = Blocks.SMOOTH_STONE;

    /** Where a push of {@code v} from {@code from} comes back to its launch height in vanilla's air (as Bosses2Tests). */
    private static Vec3 flightLanding(Vec3 from, Vec3 v) {
        Vec3 at = from;
        for (int t = 0; t < 20; t++) {
            at = at.add(v);
            if (at.y <= from.y) break;
            v = new Vec3(v.x * 0.91, (v.y - 0.08) * 0.98, v.z * 0.91);
        }
        return at;
    }

    private static void platform(GameTestHelper h, int x0, int x1, int z0, int z1, Block b) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, PLATFORM_Y, z), b);
        }
    }

    /**
     * On a platform over the void (20 blocks up), the gust's throw (2.6 blocks a tick, about 24 blocks of flight) is
     * shortened so the player still lands on the platform, and still away from the titan.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "storm_gust_void", skyAccess = true)
    public static void windGustNeverThrowsIntoTheVoid(GameTestHelper h) {
        platform(h, 0, 12, 3, 13, PLATFORM);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, PLATFORM_Y + 1, 8.5));
        StormTitan boss = titan(h, new BlockPos(4, PLATFORM_Y + 1, 8), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack gust = boss.attack("wind_gust");
        Vec3[] thrown = {null};
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(gust, p);
        });
        h.runAfterDelay(START + 2 + gust.impactTick(), () -> {
            thrown[0] = p.getDeltaMovement();
            from[0] = p.position();
        });
        h.runAfterDelay(START + 4 + gust.impactTick(), () -> {
            Vec3 full = new Vec3(StormTitan.GUST_PUSH, StormTitan.GUST_LIFT, 0);
            h.assertFalse(SafePush.landsOnGround(h.getLevel(), from[0], full), "the full throw would land over the void");
            Vec3 v = thrown[0];
            h.assertTrue(v.x > 0.1 && v.horizontalDistance() < StormTitan.GUST_PUSH - 0.01, "thrown away from the titan, but less than in full: " + v);
            Vec3 lands = flightLanding(from[0], v);
            Vec3 rel = h.relativeVec(lands);
            h.assertTrue(h.getBlockState(new BlockPos((int) Math.floor(rel.x), PLATFORM_Y, (int) Math.floor(rel.z))).is(PLATFORM),
                    "it lands on the platform, at " + rel);
            done(h, boss, p);
            platform(h, 0, 12, 3, 13, Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * storm_dash on a player 4 blocks ahead: the titan dashes to it and {@link StormTitan#DASH_OVERSHOOT} past it along
     * the floor, hits it once (13 before the scaling) and flings it aside.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void dashGoesPastItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 10.5));
        StormTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack dash = boss.attack("storm_dash");
        Vec3[] from = {null};
        Vec3[] flung = {Vec3.ZERO};
        h.onEachTick(() -> {
            if (p.getDeltaMovement().horizontalDistance() > flung[0].horizontalDistance()) flung[0] = p.getDeltaMovement();
        });
        h.runAfterDelay(START, () -> {
            from[0] = boss.position();
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(dash, p);
        });
        h.runAfterDelay(START + dash.duration() + 2, () -> {
            double went = boss.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(went - (4 + StormTitan.DASH_OVERSHOOT)) < 0.6, "dashed to the player and 2 past it, " + went);
            CoreTests.eq(h, scaled(StormTitan.DASH_DAMAGE), dealt[0], "the player was hit once");
            h.assertTrue(Math.abs(flung[0].x) > 0.3, "flung aside, " + flung[0]);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * storm_dash is a slide, not a blink: it moves the titan up to 3 blocks a tick, which its clients hear of in steps of
     * three ticks (9 blocks), and it never announces a blink ({@code blinkCount} stays 0), so the clients glide it as
     * vanilla does ({@code CelestialBoss.snapsOnLerp}): a distance rule snapped such a step and drew the dash as hops.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void dashGlidesWithoutABlink(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        StormTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack dash = boss.attack("storm_dash");
        Vec3[] from = {null}, last = {null};
        double[] fastest = {0};
        boolean[] running = {false};
        h.onEachTick(() -> {
            if (!running[0]) return;
            if (last[0] != null) fastest[0] = Math.max(fastest[0], boss.position().subtract(last[0]).horizontalDistance());
            last[0] = boss.position();
        });
        h.runAfterDelay(START, () -> {
            from[0] = boss.position();
            boss.setNoAi(false);
            boss.forceAttack(dash, p);
            running[0] = true;
        });
        h.runAfterDelay(START + dash.duration() + 2, () -> {
            double went = boss.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(went > 8, "it dashed across the floor, " + went);
            h.assertTrue(fastest[0] * 3 > 4, "a step of three ticks longer than 4 blocks, "
                    + fastest[0] + " a tick");
            CoreTests.eq(h, 0, boss.blinkCount(), "blinks the dash announced");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A wall across its way: the dash stops before it, and the player behind it is not hit. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void dashStopsAtAWall(GameTestHelper h) {
        for (int x = 3; x <= 13; x++) {
            for (int y = 2; y <= 7; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        StormTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack dash = boss.attack("storm_dash");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(dash, p);
        });
        h.runAfterDelay(START + dash.duration() + 2, () -> {
            double z = h.relativeVec(boss.position()).z;
            h.assertTrue(z >= 8 + boss.getBbWidth() / 2 - 0.01, "stopped before the wall, at z " + z);
            CoreTests.eq(h, 0f, dealt[0], "damage to the player behind the wall");
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int x = 3; x <= 13; x++) {
                for (int y = 2; y <= 7; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, 7)), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the chain

    /** Players at fixed spots, each with its own damage tracker; the titan pinned to the first. */
    private static StormTitan chainSetup(GameTestHelper h, List<ServerPlayer> players, List<float[]> dealt, Vec3... at) {
        for (Vec3 v : at) players.add(Bosses2Tests.survivalPlayer(h, v));
        StormTitan boss = titan(h, TITAN_AT, 1);
        boss.setSkyCalm(true);
        target(h, boss, players.get(0));
        AiRuleTests.idle(boss);
        for (ServerPlayer p : players) dealt.add(tracker(h, boss, p));
        return boss;
    }

    /**
     * chain_lightning leaps from its target to a player 6 blocks away (each hit once, 10 before the scaling), and no
     * farther: a third player 9.5 blocks from the second is not reached.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_chain", skyAccess = true)
    public static void chainLeapsBetweenPlayersInReach(GameTestHelper h) {
        List<ServerPlayer> ps = new ArrayList<>();
        List<float[]> dealt = new ArrayList<>();
        StormTitan boss = chainSetup(h, ps, dealt, new Vec3(4.5, 2, 6.5), new Vec3(10.5, 2, 6.5), new Vec3(13.5, 2, 15.5));
        BossAttack chain = boss.attack("chain_lightning");
        h.runAfterDelay(START, () -> {
            for (float[] d : dealt) d[0] = 0;
            boss.forceAttack(chain, ps.get(0));
        });
        h.runAfterDelay(START + chain.duration() + 3, () -> {
            CoreTests.eq(h, scaled(StormTitan.CHAIN_DAMAGE), dealt.get(0)[0], "the target's hit");
            CoreTests.eq(h, scaled(StormTitan.CHAIN_DAMAGE), dealt.get(1)[0], "the second player's hit (6 blocks on)");
            CoreTests.eq(h, 0f, dealt.get(2)[0], "the third player, out of reach");
            done(h, boss, ps.toArray(new ServerPlayer[0]));
            h.succeed();
        });
    }

    /** The next link's circle shows as the bolt leaves the last: a player who steps out of it before the leap is not hit. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_chain", skyAccess = true)
    public static void chainMissesAPlayerWhoStepsOut(GameTestHelper h) {
        List<ServerPlayer> ps = new ArrayList<>();
        List<float[]> dealt = new ArrayList<>();
        StormTitan boss = chainSetup(h, ps, dealt, new Vec3(4.5, 2, 6.5), new Vec3(10.5, 2, 6.5));
        BossAttack chain = boss.attack("chain_lightning");
        int impact = START + 1 + chain.impactTick();
        h.runAfterDelay(START, () -> {
            for (float[] d : dealt) d[0] = 0;
            boss.forceAttack(chain, ps.get(0));
        });
        h.runAfterDelay(impact + 2, () -> {
            h.assertTrue(!zones(h, boss, Telegraph.Shape.CIRCLE, StormTitan.CHAIN_ZONE).isEmpty(), "the second link's circle shows");
            ps.get(1).teleportTo(ps.get(1).getX() + 3, ps.get(1).getY(), ps.get(1).getZ() + 3); // out of its circle
        });
        h.runAfterDelay(START + chain.duration() + 3, () -> {
            h.assertTrue(dealt.get(0)[0] > 0, "the target was hit");
            CoreTests.eq(h, 0f, dealt.get(1)[0], "the player who stepped out of its circle");
            done(h, boss, ps.toArray(new ServerPlayer[0]));
            h.succeed();
        });
    }

    /**
     * The chain goes on when its first link kills its target (the framework then ends the attack, as its target is
     * lost): a pig, the titan's target, dies to the first link, and the player 6 blocks beyond it is still hit. The
     * titan is pinned to the pig: its target selector would otherwise take the survival player as its new target in
     * the AI tick the pig dies in (it runs before the attack's own step), and the attack would go on against the player
     * instead of ending (the old flake, about 1 run in 3).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_chain", skyAccess = true)
    public static void chainGoesOnWhenItsTargetDies(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 7.5));
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 2, 7.5));
        pig.setHealth(1);
        StormTitan boss = titan(h, TITAN_AT, 1);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, pig); // its only target, also once dead: the attack sees its target lost
        boss.setTarget(pig);
        h.onEachTick(() -> {
            if (boss.isAlive() && pig.isAlive()) boss.setTarget(pig);
        });
        float[] dealt = tracker(h, boss, p);
        BossAttack chain = boss.attack("chain_lightning");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setTarget(pig);
            boss.forceAttack(chain, pig);
        });
        h.runAfterDelay(START + 1 + chain.impactTick() + 3, () -> {
            h.assertTrue(pig.isDeadOrDying(), "the first link killed its target");
            h.assertTrue(boss.currentAttack() != chain, "the attack ended with its target");
        });
        h.runAfterDelay(START + chain.duration() + 3, () -> {
            CoreTests.eq(h, scaled(StormTitan.CHAIN_DAMAGE), dealt[0], "the player beyond the dead target, hit by the chain");
            pig.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The chain carries on through the titan's own Storm Wisp: from its target (12 blocks from the other player) it
     * leaps to the wisp 6 blocks away (not hurt), and from the wisp to the player 6 blocks beyond.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_chain", skyAccess = true)
    public static void chainRelaysThroughAWisp(GameTestHelper h) {
        List<ServerPlayer> ps = new ArrayList<>();
        List<float[]> dealt = new ArrayList<>();
        StormTitan boss = chainSetup(h, ps, dealt, new Vec3(2.5, 2, 4.5), new Vec3(14.5, 2, 4.5));
        StormWisp wisp = Titans.STORM_WISP.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(8.5, 2.5, 4.5));
        wisp.moveTo(at.x, at.y, at.z, 0, 0);
        wisp.setNoAi(true);
        wisp.setNoGravity(true);
        wisp.setBoss(boss);
        h.getLevel().addFreshEntity(wisp);
        BossAttack chain = boss.attack("chain_lightning");
        h.runAfterDelay(START, () -> {
            for (float[] d : dealt) d[0] = 0;
            boss.forceAttack(chain, ps.get(0));
        });
        h.runAfterDelay(START + chain.duration() + 3, () -> {
            h.assertTrue(dealt.get(0)[0] > 0, "the target was hit");
            CoreTests.eq(h, scaled(StormTitan.CHAIN_DAMAGE), dealt.get(1)[0], "the player beyond the wisp");
            CoreTests.eq(h, wisp.getMaxHealth(), wisp.getHealth(), "the wisp's health (the chain does not hurt it)");
            wisp.discard();
            done(h, boss, ps.toArray(new ServerPlayer[0]));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the static field

    /**
     * Every pulse of the static field lands on a player standing in it: 9 pulses in its 10 s (one every 20 ticks, none in
     * the damage cooldown, which nothing here resets), and the field outlives its attack cut short just after the impact.
     * In a batch of its own: its circles go under every player within 24 blocks, the tests' beside it too (a pulse gave
     * {@code dashGoesPastItsTarget}'s player a damage cooldown that took 3 off the dash's hit, phase 3 step B).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360, batch = "storm_static_pulses")
    public static void staticFieldEveryPulseLandsAndOutlivesItsAttack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, TITAN_AT, 1);
        boss.setSkyCalm(true);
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
        BossAttack field = boss.attack("static_field");
        int impact = START + 1 + field.impactTick();
        h.runAfterDelay(START, () -> {
            counting[0] = true;
            boss.forceAttack(field, p);
        });
        h.runAfterDelay(impact + 1, () -> {
            h.assertTrue(boss.currentAttack() == field, "static_field still runs");
            boss.abortAttack();
        });
        h.runAfterDelay(impact + 5, () -> CoreTests.eq(h, StormTitan.STATIC_FIELDS, boss.staticFields().size(), "fields standing after the cut"));
        h.runAfterDelay(impact + StormTitan.STATIC_TICKS + 5, () -> {
            CoreTests.eq(h, StormTitan.STATIC_TICKS / StormTitan.STATIC_EVERY - 1, hits[0], "pulses that landed on the player standing in a field");
            CoreTests.eq(h, 0, boss.staticFields().size(), "fields after their time");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The tempest and the eye of the storm wait while a static field stands (trap 7: a field in one of the tempest's
     * gaps or in the calm eye would take its safety away); once the fields are gone either may start. In a batch of its
     * own: the fields go under the players of the tests beside it too.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "storm_static_wait")
    public static void stormMovesWaitForTheStaticFields(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, TITAN_AT, 2);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack field = boss.attack("static_field"), tempest = boss.attack("tempest"), eye = boss.attack("eye_of_storm");
        h.runAfterDelay(START, () -> boss.forceAttack(field, p));
        h.runAfterDelay(START + 1 + field.impactTick() + 2, () -> {
            h.assertTrue(boss.staticFieldStands(), "the static fields stand");
            boss.setCooldown(tempest, 0);
            boss.setCooldown(eye, 0);
            h.assertFalse(boss.canStart(tempest, p), "the tempest waits for the static fields");
            h.assertFalse(boss.canStart(eye, p), "the eye of the storm waits for the static fields");
            for (Hazard z : boss.staticFields()) z.discard();
            h.assertTrue(boss.canStart(tempest, p), "the tempest may start once the fields are gone");
            h.assertTrue(boss.canStart(eye, p), "the eye may start once the fields are gone");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the tempest

    /** Two players on the tempest's ring: the one in a gap is not hit, the one between the gaps is, once. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "storm_tempest_gap", skyAccess = true)
    public static void tempestGapIsSafe(GameTestHelper h) {
        ServerPlayer inGap = Bosses2Tests.survivalPlayer(h, NEAR), between = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, CENTRE_AT, 2);
        boss.setSkyCalm(true);
        target(h, boss, between);
        AiRuleTests.idle(boss);
        float[] gapHurt = tracker(h, boss, inGap), betweenHurt = tracker(h, boss, between);
        BossAttack tempest = boss.attack("tempest");
        h.runAfterDelay(START, () -> {
            gapHurt[0] = betweenHurt[0] = 0;
            boss.forceAttack(tempest, between);
            // The ring reaches 6 blocks 12 ticks after the impact; the gaps have drifted 13 steps by then.
            double gap = boss.tempestAngle() + StormTitan.TEMPEST_DRIFT * 13;
            placeAt(inGap, boss.position(), 6, gap, inGap.getY());
            placeAt(between, boss.position(), 6, gap + Math.PI / 2, between.getY());
        });
        h.runAfterDelay(START + 1 + tempest.impactTick() + 30, () -> {
            CoreTests.eq(h, 0f, gapHurt[0], "damage to the player in a gap");
            CoreTests.eq(h, scaled(StormTitan.TEMPEST_DAMAGE), betweenHurt[0], "the player between the gaps, hit once");
            h.assertTrue(between.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "and slowed");
            done(h, boss, inGap, between);
            h.succeed();
        });
    }

    /**
     * The tempest persists (a channelled area move, trap 13): its target, a pig in the middle, dies just after the
     * impact, and the ring sweeps on and hits a second player standing between the gaps 7 blocks out. The titan is
     * pinned to the pig, so it gets no new target: the attack runs on without one.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "storm_tempest_persists", skyAccess = true)
    public static void tempestOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.0, 2, 8.5)); // inside the ring's start: never on it
        StormTitan boss = titan(h, CENTRE_AT, 2);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, pig);
        boss.setTarget(pig);
        h.onEachTick(() -> {
            if (boss.isAlive() && pig.isAlive()) boss.setTarget(pig);
        });
        float[] dealt = tracker(h, boss, p);
        BossAttack tempest = boss.attack("tempest");
        int impact = START + 1 + tempest.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.forceAttack(tempest, pig);
            // The ring reaches 7 blocks 16 ticks after the impact; the gaps have drifted 17 steps by then.
            double between = boss.tempestAngle() + StormTitan.TEMPEST_DRIFT * 17 + Math.PI / 2;
            placeAt(p, boss.position(), 7, between, p.getY());
        });
        h.runAfterDelay(impact + 2, pig::kill);
        h.runAfterDelay(impact + 6, () -> {
            h.assertTrue(pig.isDeadOrDying(), "the target died");
            h.assertTrue(boss.currentAttack() == tempest, "the tempest runs on without its target");
        });
        h.runAfterDelay(impact + 30, () -> {
            CoreTests.eq(h, scaled(StormTitan.TEMPEST_DAMAGE), dealt[0], "the second player, hit by the ring once its target was dead");
            pig.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the eye of the storm

    /**
     * One tick of a player in a pull, as the game moves it (test players have no physics): the server's velocity, this
     * tick's pull in it, loses its friction, and the player moves by it plus one tick of its own push toward
     * {@code centre} ({@code ownPush} negative: away). As TideTitanTests.pulledTick; confirm by hand in a real client.
     */
    private static void pulledTick(ServerPlayer q, Vec3 centre, double ownPush, double friction) {
        Vec3 v = q.getDeltaMovement().multiply(friction, 0, friction);
        Vec3 in = new Vec3(centre.x - q.getX(), 0, centre.z - q.getZ());
        Vec3 dir = in.lengthSqr() < 1e-6 ? Vec3.ZERO : in.normalize();
        q.setPos(q.getX() + v.x + dir.x * ownPush, q.getY(), q.getZ() + v.z + dir.z * ownPush);
        q.setDeltaMovement(v.x, 0, v.z);
    }

    /**
     * The eye of the storm on players moved each tick as the game would move them under its pull: from 10 blocks out
     * the one walking in reaches the calm eye ahead of the wall and is never hit, the one standing still is drawn in too
     * slowly (0.084 a tick, settled) and the wall reaches it; from 7 blocks the pull alone carries one standing still
     * into the eye in time (and a block inside its rim, out of the wall's last stretch). One standing in the eye is
     * neither hit nor pulled.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "storm_eye", skyAccess = true)
    public static void eyeIsCalmAndOnlyItsWallHits(GameTestHelper h) {
        ServerPlayer walker = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 2.5));
        ServerPlayer stander = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 12.5));
        ServerPlayer calm = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 3.5));
        ServerPlayer drifter = Bosses2Tests.survivalPlayer(h, new Vec3(2.5 + 7 * Math.sqrt(0.5), 2, 2.5 + 7 * Math.sqrt(0.5)));
        StormTitan boss = titan(h, new BlockPos(2, 1, 2), 2);
        boss.setSkyCalm(true);
        target(h, boss, walker);
        AiRuleTests.idle(boss);
        float[] walkerHurt = tracker(h, boss, walker), standerHurt = tracker(h, boss, stander), calmHurt = tracker(h, boss, calm);
        float[] drifterHurt = tracker(h, boss, drifter);
        BossAttack eye = boss.attack("eye_of_storm");
        int impact = START + 1 + eye.impactTick();
        double[] calmPull = {0};
        h.runAfterDelay(START, () -> {
            walkerHurt[0] = standerHurt[0] = calmHurt[0] = drifterHurt[0] = 0;
            for (ServerPlayer q : List.of(walker, stander, calm, drifter)) {
                q.setDeltaMovement(Vec3.ZERO);
                q.setOnGround(true); // on the floor: walkablePull reads where they stand
            }
            boss.forceAttack(eye, walker);
        });
        for (int t = impact; t < impact + StormTitan.EYE_TICKS; t++) {
            h.runAfterDelay(t, () -> {
                Vec3 c = boss.position();
                if (walker.position().subtract(c).horizontalDistance() > 2) pulledTick(walker, c, WALK, LAND_FRICTION);
                pulledTick(stander, c, 0, LAND_FRICTION);
                pulledTick(drifter, c, 0, LAND_FRICTION);
                calmPull[0] = Math.max(calmPull[0], calm.getDeltaMovement().horizontalDistance());
            });
        }
        h.runAfterDelay(impact + StormTitan.EYE_TICKS + 4, () -> {
            CoreTests.eq(h, 0f, walkerHurt[0], "damage to the player who walked into the eye");
            CoreTests.eq(h, scaled(StormTitan.WALL_DAMAGE), standerHurt[0], "the player standing 10 blocks out, hit once by the wall");
            CoreTests.eq(h, 0f, calmHurt[0], "damage to the player in the eye");
            CoreTests.eq(h, 0f, drifterHurt[0], "damage to the player the pull carried into the eye from 7 blocks");
            double drifted = drifter.position().subtract(boss.position()).horizontalDistance();
            h.assertTrue(drifted < StormTitan.EYE_RADIUS, "the pull carried it inside the eye, " + drifted);
            h.assertTrue(calmPull[0] < 1e-6, "the eye is calm: no pull on the player in it, " + calmPull[0]);
            done(h, boss, walker, stander, calm, drifter);
            h.succeed();
        });
    }

    /**
     * Away from plain land the eye's pull is {@code SafePush.walkablePull} of it, per victim (trap 10, modelled as
     * {@link PullMedia} does): a player walking out on packed ice and one in the air (a sprint-jump's flight, held), 9
     * blocks off the eye, are never drawn closer; on a pig in a pool of water the pull settles below a swimmer's push.
     * Before, the 0.07 land pull settled at 0.58 on ice and 0.71 in the air against their own 0.023 and 0.020. In a batch
     * of its own (the storm reaches 16 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "storm_eye_media", skyAccess = true)
    public static void eyePullCanBeWalkedOutOffLand(GameTestHelper h) {
        PullMedia media = new PullMedia(h);
        PullMedia.Walker onIce = media.iceWalker(new Vec3(11.5, 2, 2.5), 10, 13, 1, 4);  // 9 east of the titan, on ice
        PullMedia.Walker inAir = media.airWalker(new Vec3(2.5, 3, 11.5));                // 9 south of it, a jump up
        net.minecraft.world.entity.animal.Pig swimmer = media.waterPig(9, 9);            // 9.9 south-east of it, in a pool
        StormTitan boss = titan(h, new BlockPos(2, 1, 2), 2);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        net.minecraft.world.entity.animal.Pig pig = h.spawn(EntityType.PIG, new Vec3(2.5, 2, 4.5));
        pig.setNoAi(true);
        pig.setInvulnerable(true);
        BossAttack eye = boss.attack("eye_of_storm");
        double[] inward = {0};
        boolean[] running = {false};
        int[] ticks = {0};
        Vec3[] centre = {null};
        h.onEachTick(() -> {
            for (PullMedia.Walker w : media.walkers) w.p.setHealth(w.p.getMaxHealth()); // the wall passes them
            if (!running[0]) return;
            ticks[0]++;
            media.tick(centre[0]);
            if (ticks[0] > eye.impactTick() + 10 && ticks[0] < eye.impactTick() + StormTitan.EYE_TICKS) {
                Vec3 v = swimmer.getDeltaMovement(), in = new Vec3(centre[0].x - swimmer.getX(), 0, centre[0].z - swimmer.getZ()).normalize();
                inward[0] = Math.max(inward[0], v.x * in.x + v.z * in.z);
            }
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            for (PullMedia.Walker w : media.walkers) w.p.setDeltaMovement(Vec3.ZERO);
            centre[0] = boss.position();
            boss.setTarget(pig);
            boss.forceAttack(eye, pig);
            running[0] = true;
        });
        h.runAfterDelay(START + eye.duration() + 2, () -> {
            for (PullMedia.Walker w : List.of(onIce, inAir)) {
                h.assertTrue(w.closest > 8.95, w.where + ": the walker is never drawn closer than it began (9): " + w.closest);
            }
            // Read after the titan's push of the tick (the pig ticks first): its settled pull is that less the water's drag.
            double settled = inward[0] * PullMedia.WATER;
            h.assertTrue(settled > 0.001 && settled < PullMedia.WATER_PUSH, "in water: the pig's pull settles below a swimmer's push "
                    + PullMedia.WATER_PUSH + ": " + settled);
            pig.discard();
            AiRuleTests.unpin(boss);
            boss.discard();
            media.cleanUp();
            h.succeed();
        });
    }

    /**
     * On a platform over the void: the storm draws a player on the platform toward its eye, but not a player on a pillar
     * across a gap from it (no ground a block ahead toward the eye: never into the void).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "storm_eye_void", skyAccess = true)
    public static void eyePullNeverDragsIntoTheVoid(GameTestHelper h) {
        platform(h, 0, 9, 3, 13, PLATFORM);
        h.setBlock(new BlockPos(13, PLATFORM_Y, 8), PLATFORM);
        ServerPlayer onPillar = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, PLATFORM_Y + 1, 8.5));
        ServerPlayer onPlatform = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, PLATFORM_Y + 1, 13.5));
        StormTitan boss = titan(h, new BlockPos(4, PLATFORM_Y + 1, 8), 2);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, onPlatform);
        AiRuleTests.idle(boss);
        tracker(h, boss, onPillar);
        tracker(h, boss, onPlatform);
        BossAttack eye = boss.attack("eye_of_storm");
        int impact = START + 1 + eye.impactTick();
        h.runAfterDelay(START, () -> {
            for (ServerPlayer q : List.of(onPillar, onPlatform)) {
                q.setDeltaMovement(Vec3.ZERO);
                q.setOnGround(true); // on the platform and the pillar: walkablePull reads where they stand
            }
            boss.setNoAi(false);
            boss.forceAttack(eye, onPlatform);
        });
        h.runAfterDelay(impact + 6, () -> {
            Vec3 c = boss.position();
            Vec3 in = new Vec3(c.x - onPlatform.getX(), 0, c.z - onPlatform.getZ()).normalize();
            h.assertTrue(onPlatform.getDeltaMovement().dot(in) > 0.05, "the player on the platform is drawn in, " + onPlatform.getDeltaMovement());
            h.assertTrue(onPillar.getDeltaMovement().horizontalDistance() < 1e-6, "the player across the gap is not, " + onPillar.getDeltaMovement());
            done(h, boss, onPillar, onPlatform);
            platform(h, 0, 9, 3, 13, Blocks.AIR);
            h.setBlock(new BlockPos(13, PLATFORM_Y, 8), Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * The eye's closing wall shows as a moving sweep (full strength from its first tick to its last: a steady zone of 3
     * ticks never got past its fades): a moving ring zone re-made every {@link StormTitan#WALL_ZONE_TICKS} ticks with a
     * life one tick longer, so on every tick of the sweep exactly one step is drawn (the older one handed over), never
     * none and never two. In a batch of its own (its zones are counted within 24 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_eye_zone")
    public static void eyeWallShowsAsAMovingSweep(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID); // in the calm eye
        StormTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack eye = boss.attack("eye_of_storm");
        int impact = START + 1 + eye.impactTick();
        List<String> problems = new ArrayList<>();
        int[] checked = {0};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(eye, p);
        });
        h.onEachTick(() -> {
            long t = h.getTick();
            if (t < impact + 1 || t > impact + StormTitan.EYE_TICKS - 1) return;
            List<WarningZone> moving = h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(24),
                    z -> !z.isRemoved() && z.shape() == Telegraph.Shape.RING && z.isMoving());
            long drawn = moving.stream().filter(z -> !z.handedOver()).count();
            if (drawn != 1 && problems.size() < 6) problems.add((t - impact) + " ticks in: " + drawn + " steps drawn of " + moving.size());
            for (WarningZone z : moving) {
                if (z.life() != StormTitan.WALL_ZONE_TICKS + 1 && problems.size() < 6) problems.add("a step living " + z.life() + " ticks");
            }
            checked[0]++;
        });
        h.runAfterDelay(impact + StormTitan.EYE_TICKS + 2, () -> {
            CoreTests.eq(h, StormTitan.EYE_TICKS - 1, checked[0], "ticks of the sweep checked");
            CoreTests.eq(h, List.of(), problems, "the wall's zone on each tick of its sweep");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ fliers

    /**
     * The flying rule with a ground player standing under the flier: the titan answers with its own sky bolt (not the
     * framework's pulse), which grounds the flier and hurts nobody on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void flierMeetsTheSkyBolt(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        ServerPlayer under = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        StormTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] underHurt = tracker(h, boss, under);
        tracker(h, boss, p);
        List<String> used = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (a != null && (used.isEmpty() || !used.get(used.size() - 1).equals(a.id))) used.add(a.id);
        });
        h.succeedWhen(() -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            CoreTests.eq(h, List.of("sky_bolt"), used, "the titan's answer");
            CoreTests.eq(h, 0f, underHurt[0], "damage to the player on the ground under the flier");
            done(h, boss, p, under);
        });
    }

    /**
     * A creative-style flier hovering only 3 blocks up (below the flying rule's 6-block height; its flight counts at once)
     * is answered by the sky bolt and grounded, though no zone on the ground reaches it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void lowHovererMeetsTheSkyBolt(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 5, 4.5));
        StormTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boolean[] bolted = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("sky_bolt")) bolted[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(bolted[0], "the titan answered with its sky bolt");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            done(h, boss, p);
        });
    }

    /**
     * A flier that obeys the sky bolt's warning (it stops flying and lands before the impact) is not hit, but is
     * grounded all the same (it cannot take off again at once).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void skyBoltSparesAFlierThatLanded(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        StormTitan boss = titan(h, TITAN_ON, 0);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack bolt = boss.attack("sky_bolt");
        int impact = START + 1 + bolt.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(bolt, p);
        });
        h.runAfterDelay(impact - 6, () -> {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            Vec3 down = h.absoluteVec(new Vec3(8.5, 2, 4.5));
            p.teleportTo(down.x, down.y, down.z);
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(impact + 4, () -> {
            h.assertTrue(boss.currentAttack() == bolt || boss.cooldownLeft(bolt) > 0, "the sky bolt ran to its impact");
            CoreTests.eq(h, 0f, dealt[0], "damage to the flier that landed as told");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded all the same");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the sky's strikes

    /**
     * From stage 2 the sky strikes near the player: a steady warning circle first, then the hit inside it, 20 ticks
     * later. The circle belongs to no attack: an attack forced and cut short meanwhile does not take it away.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_sky", skyAccess = true)
    public static void skyStrikeWarnsThenHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, TITAN_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        WarningZone[] seen = {null};
        int[] seenAt = {-1};
        h.onEachTick(() -> {
            if (seen[0] != null || h.getTick() < START) return;
            List<WarningZone> z = zones(h, boss, Telegraph.Shape.CIRCLE, StormTitan.SKY_STRIKE_RADIUS);
            if (z.isEmpty()) return;
            seen[0] = z.get(0);
            seenAt[0] = (int) h.getTick();
            dealt[0] = 0;
            Vec3 c = seen[0].position();
            p.teleportTo(c.x, p.getY(), c.z); // into the circle
            boss.forceAttack(boss.attack("thunder_clap"), p);
            boss.abortAttack();
        });
        h.succeedWhen(() -> {
            h.assertTrue(seenAt[0] > 0 && h.getTick() >= seenAt[0] + StormTitan.SKY_STRIKE_WARN + 2, "a strike was warned, and its time is up");
            h.assertTrue(dealt[0] >= scaled(StormTitan.SKY_STRIKE_DAMAGE) - 0.01, "the strike hit the player in its circle, " + dealt[0]);
            done(h, boss, p);
        });
    }

    /**
     * A sky strike warned just before a storm move starts does not strike while the move runs (trap 7: it would take
     * the calm eye's and the tempest gaps' safety away): the player stands in the strike's circle and in the calm eye of
     * an eye of the storm forced meanwhile, and is not hit. In a batch of its own (the only player the sky strikes near).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "storm_sky_busy", skyAccess = true)
    public static void skyStrikeHoldsDuringTheEye(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, CENTRE_AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        int[] seenAt = {-1};
        h.onEachTick(() -> {
            if (seenAt[0] >= 0 || h.getTick() < START) return;
            List<WarningZone> z = zones(h, boss, Telegraph.Shape.CIRCLE, StormTitan.SKY_STRIKE_RADIUS);
            if (z.isEmpty()) return;
            seenAt[0] = (int) h.getTick();
            dealt[0] = 0;
            boss.setSkyCalm(true); // no later strikes
            Vec3 c = z.get(0).position();
            p.teleportTo(c.x, p.getY(), c.z); // into the circle
            Vec3 middle = h.absoluteVec(new Vec3(8.5, 1, 8.5));
            Vec3 in = new Vec3(middle.x - c.x, 0, middle.z - c.z);
            in = in.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : in.normalize();
            boss.teleportTo(c.x + in.x * 2, boss.getY(), c.z + in.z * 2); // the player in its calm eye
            boss.forceAttack(boss.attack("eye_of_storm"), p);
        });
        h.succeedWhen(() -> {
            h.assertTrue(seenAt[0] > 0 && h.getTick() >= seenAt[0] + StormTitan.SKY_STRIKE_WARN + 3, "a strike was warned, and its time is up");
            CoreTests.eq(h, 0f, dealt[0], "damage to the player in the calm eye, under a strike warned before the eye began");
            done(h, boss, p);
        });
    }

    // ------------------------------------------------------------------ the lightning rods

    /** The rods' tests change the stage and reach the floor's edges: each in a batch of its own. */
    private static void discardMinionsAsTheyCome(GameTestHelper h, CelestialBoss boss) {
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard(); // they would bite the player (its damage cooldown) and block rod spots
        });
    }

    /**
     * Keeps the titan where it stands. A test that sends its player next to a rod, 5 to 10 blocks from the titan sunk in
     * the floor, leaves the titan unable to reach it (the anti-cheese rule blinks it next to the player after 8 s) and
     * sometimes without a line of sight past a rod (the hiding rule teleports it there): either can put it up to 2
     * blocks off the floor's edge, in a chunk that may not tick, where its passive tick (and the rods' cycle) stops.
     */
    private static void holdInPlace(GameTestHelper h, java.util.function.Supplier<? extends CelestialBoss> boss) {
        Vec3[] stand = {null};
        h.onEachTick(() -> {
            CelestialBoss b = boss.get();
            if (b == null || !b.isAlive()) return;
            if (stand[0] == null) stand[0] = b.position();
            else if (b.position().distanceToSqr(stand[0]) > 1e-4) b.teleportTo(stand[0].x, stand[0].y, stand[0].z);
        });
    }

    /**
     * Stage 2: rods grow in a ring (two lightning rods each, arena edits), strike every 6 s after a warning circle, and
     * hit a player within 3 blocks of a rod (9 before the scaling), not one in the middle. A rod with a block broken falls
     * (its other block goes) and strikes no more. A natural bolt drawn to a rod is visual only: the pig beside it stays
     * a pig. Once the titan is gone, the arena is as it was.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "storm_rods", skyAccess = true)
    public static void stageTwoGrowsRodsThatStrike(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        ServerPlayer middle = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 7.5));
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        target(h, boss, near);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        float[] nearHurt = tracker(h, boss, near), middleHurt = tracker(h, boss, middle);
        BlockPos[] rod = {null}, broken = {null};
        Pig[] pig = {null};
        long[] strike = {0};
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 45, () -> { // the rods (or storm points) have grown: from the clip's call, 3 ticks apart
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            h.assertTrue(boss.rodTips().size() >= 4, "rods grew, " + boss.rodTips().size());
            CoreTests.eq(h, boss.rodTips().size() * 2, boss.arena().count(), "two blocks of edits per rod");
            for (BlockPos tip : boss.rodTips()) {
                h.assertTrue(h.getLevel().getBlockState(tip).is(Blocks.LIGHTNING_ROD) && h.getLevel().getBlockState(tip.below()).is(Blocks.LIGHTNING_ROD),
                        "a rod is two lightning rods, at " + h.relativePos(tip));
            }
            List<BlockPos> tips = new ArrayList<>(boss.rodTips());
            rod[0] = tips.get(0);
            broken[0] = tips.get(1);
            Vec3 by = Vec3.atBottomCenterOf(rod[0].below()).add(1.2, 0, 0);
            near.teleportTo(by.x, by.y, by.z);
            strike[0] = boss.rodNextStrike();
            h.assertTrue(strike[0] > h.getLevel().getGameTime(), "a strike is due");
        });
        int[] stage = {0};
        long[] stageAt = {0};
        h.onEachTick(() -> {
            if (stage[0] != 0 || strike[0] <= 0 || h.getLevel().getGameTime() < strike[0] + 2) return;
            CoreTests.eq(h, scaled(StormTitan.ROD_DAMAGE), nearHurt[0], "the player by a rod, hit once (game time "
                    + h.getLevel().getGameTime() + ", strike " + strike[0] + ", next strike " + boss.rodNextStrike() + ", titan at "
                    + h.relativeVec(boss.position()) + ", player at " + h.relativeVec(near.position()) + ", rod " + h.relativePos(rod[0]) + ")");
            CoreTests.eq(h, 0f, middleHurt[0], "the player in the middle");
            // A player breaks a rod's upper block; a real bolt of the thunderstorm strikes another rod, a pig beside it.
            h.getLevel().setBlock(broken[0], Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            Pig pg = EntityType.PIG.create(h.getLevel());
            Vec3 at = Vec3.atBottomCenterOf(rod[0].below()).add(0, 0, 1.2);
            pg.moveTo(at.x, at.y, at.z, 0, 0);
            pg.setNoAi(true);
            h.getLevel().addFreshEntity(pg);
            pig[0] = pg;
            LightningBolt real = EntityType.LIGHTNING_BOLT.create(h.getLevel());
            Vec3 top = Vec3.atBottomCenterOf(rod[0].above());
            real.moveTo(top.x, top.y, top.z);
            h.getLevel().addFreshEntity(real);
            stage[0] = 1;
            stageAt[0] = h.getLevel().getGameTime();
        });
        h.succeedWhen(() -> {
            h.assertTrue(stage[0] == 1 && h.getLevel().getGameTime() >= stageAt[0] + 20, "time for the rod to fall and the bolt to pass");
            h.assertTrue(h.getLevel().getBlockState(broken[0].below()).isAir(), "the broken rod's other block went with it");
            h.assertFalse(boss.rodTips().contains(broken[0]), "the broken rod is no rod");
            h.assertTrue(pig[0].isAlive() && !pig[0].isRemoved(), "the pig by the rod the real bolt struck is still a pig");
            CoreTests.eq(h, List.of(), fire(h), "fire");
            pig[0].discard();
            done(h, boss, near, middle);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
        });
    }

    /** The rods' cycle is saved: after a reload the new titan knows the next strike and strikes on time. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "storm_rods_reload", skyAccess = true)
    public static void rodStrikesSurviveAReload(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        StormTitan[] boss = {titan(h, CENTRE_AT, 0)};
        boss[0].setSkyCalm(true);
        AiRuleTests.pin(boss[0], p);
        h.onEachTick(() -> {
            if (boss[0].isAlive()) boss[0].setTarget(p);
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        AiRuleTests.idle(boss[0]);
        holdInPlace(h, () -> boss[0]);
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (lost > 0) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        long[] strike = {0};
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.6f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            h.assertTrue(!boss[0].rodTips().isEmpty(), "rods grew");
            strike[0] = boss[0].rodNextStrike();
            CompoundTag tag = new CompoundTag();
            boss[0].saveWithoutId(tag);
            boss[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            AiRuleTests.unpin(boss[0]);
            StormTitan again = Titans.STORM_TITAN.get().create(h.getLevel());
            again.load(tag);
            h.getLevel().addFreshEntity(again);
            again.setSkyCalm(true);
            AiRuleTests.pin(again, p);
            AiRuleTests.idle(again);
            boss[0] = again;
            CoreTests.eq(h, strike[0], again.rodNextStrike(), "the next strike after the reload");
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 20, () -> {
            h.assertTrue(!boss[0].rodTips().isEmpty(), "the reloaded titan found its rods");
            BlockPos tip = boss[0].rodTips().iterator().next();
            Vec3 by = Vec3.atBottomCenterOf(tip.below()).add(1.2, 0, 0);
            p.teleportTo(by.x, by.y, by.z);
            dealt[0] = 0;
        });
        h.succeedWhen(() -> {
            h.assertTrue(strike[0] > 0 && h.getLevel().getGameTime() >= strike[0] + 2, "the strike's time is up");
            CoreTests.eq(h, scaled(StormTitan.ROD_DAMAGE), dealt[0], "the player by a rod, hit by the reloaded titan's rods");
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
        });
    }

    /**
     * A reload inside a rod warning (the circles shown, then lost with the old titan: they are not saved) would leave the
     * new titan only the rest of it to warn: that cycle strikes nothing, the player by a rod is not hit, and the next
     * cycle ({@link StormTitan#ROD_EVERY} later) warns in full and strikes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 480, batch = "storm_rods_late", skyAccess = true)
    public static void lateRodWarningAfterAReloadSkipsTheCycle(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        StormTitan[] boss = {titan(h, CENTRE_AT, 0)};
        BossClock clock = new BossClock(h, () -> boss[0]);
        boss[0].setSkyCalm(true);
        AiRuleTests.pin(boss[0], p);
        h.onEachTick(() -> {
            if (boss[0].isAlive()) boss[0].setTarget(p);
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        AiRuleTests.idle(boss[0]);
        holdInPlace(h, () -> boss[0]);
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (lost > 0) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        long[] strike = {0};
        int t0 = START + CelestialBoss.TRANSITION_TICKS + 5, reload = t0 + StormTitan.ROD_WARN / 2 + 5;
        clock.at(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.6f));
        clock.at(t0, () -> {
            h.assertTrue(!boss[0].rodTips().isEmpty(), "rods grew");
            boss[0].strikeRodsIn(StormTitan.ROD_WARN + 10); // warned 10 ticks from now
            strike[0] = boss[0].rodNextStrike();
        });
        clock.at(reload, () -> {
            long now = h.getLevel().getGameTime();
            h.assertTrue(now > strike[0] - StormTitan.ROD_WARN + StormTitan.ROD_WARN_LATE && now < strike[0], "the reload falls in the warning");
            CompoundTag tag = new CompoundTag();
            boss[0].saveWithoutId(tag);
            boss[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            AiRuleTests.unpin(boss[0]);
            StormTitan again = Titans.STORM_TITAN.get().create(h.getLevel());
            again.load(tag);
            h.getLevel().addFreshEntity(again);
            again.setSkyCalm(true);
            AiRuleTests.pin(again, p);
            AiRuleTests.idle(again);
            boss[0] = again;
            CoreTests.eq(h, strike[0], again.rodNextStrike(), "the strike time is saved");
        });
        clock.at(reload + 12, () -> {
            h.assertTrue(!boss[0].rodTips().isEmpty(), "the reloaded titan found its rods");
            CoreTests.eq(h, strike[0] + StormTitan.ROD_EVERY, boss[0].rodNextStrike(), "the late cycle skipped: the next strike");
            BlockPos tip = boss[0].rodTips().iterator().next();
            Vec3 by = Vec3.atBottomCenterOf(tip.below()).add(1.2, 0, 0);
            p.teleportTo(by.x, by.y, by.z);
            dealt[0] = 0;
        });
        h.onEachTick(() -> {
            if (strike[0] > 0 && h.getLevel().getGameTime() == strike[0] + 3) CoreTests.eq(h, 0f, dealt[0], "no strike without a whole warning");
        });
        h.succeedWhen(() -> {
            h.assertTrue(strike[0] > 0 && h.getLevel().getGameTime() >= strike[0] + StormTitan.ROD_EVERY + 2, "the next strike's time is up");
            CoreTests.eq(h, scaled(StormTitan.ROD_DAMAGE), dealt[0], "the player by a rod, hit by the next cycle's strike");
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
        });
    }

    /** Whether a rod with this tip has a horizontal neighbour free for a lamp, and that neighbour (or null). */
    private static BlockPos freeSide(GameTestHelper h, BlockPos tip) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (h.getLevel().getBlockState(tip.relative(d)).isAir()) return tip.relative(d);
        }
        return null;
    }

    /**
     * The rods' strikes power nothing: a redstone lamp a player put beside a rod's tip stays dark through the titan's
     * strike on that rod and through a real bolt of the thunderstorm drawn to it (both strike just above the tip,
     * where nothing is powered or cleaned), and the rod is never powered. A rod whose upper block a player breaks 2
     * ticks before the strike (its warning shown, the rods not yet looked at again) strikes nothing: the player beside
     * it is not hit.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "storm_rods_power", skyAccess = true)
    public static void rodStrikesPowerNothingAndSkipABrokenRod(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer byBroken = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        target(h, boss, byBroken);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        float[] hurt = tracker(h, boss, byBroken);
        BlockPos[] lit = {null}, broken = {null}, lamp = {null};
        long[] strike = {0};
        List<String> powered = new ArrayList<>();
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            List<BlockPos> tips = new ArrayList<>(boss.rodTips());
            h.assertTrue(tips.size() >= 3, "rods grew, " + tips.size());
            // The broken rod: one whose inner side (toward the titan) is out of every other rod's reach.
            Vec3 middle = boss.position();
            for (BlockPos t : tips) {
                Vec3 base = Vec3.atBottomCenterOf(t.below());
                Vec3 in = new Vec3(middle.x - base.x, 0, middle.z - base.z).normalize().scale(1.2);
                Vec3 spot = base.add(in);
                boolean alone = true;
                for (BlockPos o : tips) {
                    if (o != t && Vec3.atBottomCenterOf(o.below()).distanceTo(spot) < StormTitan.ROD_REACH + 0.3) alone = false;
                }
                if (alone && broken[0] == null) {
                    broken[0] = t;
                    byBroken.teleportTo(spot.x, spot.y, spot.z);
                    byBroken.setDeltaMovement(Vec3.ZERO);
                }
            }
            h.assertTrue(broken[0] != null, "a rod with room beside it");
            for (BlockPos t : tips) {
                if (t != broken[0] && lit[0] == null && freeSide(h, t) != null) lit[0] = t;
            }
            h.assertTrue(lit[0] != null, "a rod with a free side");
            lamp[0] = freeSide(h, lit[0]);
            h.getLevel().setBlock(lamp[0], Blocks.REDSTONE_LAMP.defaultBlockState(), Block.UPDATE_ALL);
            // strikeRodsIn is clamped: a strike sooner than its warning would come late (and the cycle would skip it).
            boss.strikeRodsIn(5);
            long soon = boss.rodNextStrike() - h.getLevel().getGameTime();
            h.assertTrue(soon >= StormTitan.ROD_WARN, "strikeRodsIn(5) waits at least the warning: " + soon + " ticks");
            boss.strikeRodsIn(StormTitan.ROD_WARN + 2);
            strike[0] = boss.rodNextStrike();
            hurt[0] = 0;
        });
        long[] boltAt = {0};
        h.onEachTick(() -> {
            if (lamp[0] == null) return;
            long now = h.getLevel().getGameTime();
            if (h.getLevel().getBlockState(lamp[0]).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT)) {
                if (powered.size() < 4) powered.add("the lamp lit at " + (now - strike[0]) + " ticks from the strike");
            }
            BlockState tipNow = h.getLevel().getBlockState(lit[0]);
            if (tipNow.is(Blocks.LIGHTNING_ROD) && tipNow.getValue(LightningRodBlock.POWERED) && powered.size() < 4) {
                powered.add("the rod powered at " + (now - strike[0]) + " ticks from the strike");
            }
            if (now == strike[0] - 2) h.getLevel().setBlock(broken[0], Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            if (now == strike[0] + 4) {
                // A real bolt of the thunderstorm, drawn to the lamp's rod (vanilla puts it on the tip's top).
                LightningBolt real = EntityType.LIGHTNING_BOLT.create(h.getLevel());
                Vec3 top = Vec3.atBottomCenterOf(lit[0].above());
                real.moveTo(top.x, top.y, top.z);
                h.getLevel().addFreshEntity(real);
                h.assertTrue(real.getY() > top.y + 1e-3, "the real bolt was moved just above the tip, " + real.getY());
                boltAt[0] = now;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(boltAt[0] > 0 && h.getLevel().getGameTime() >= boltAt[0] + 12, "the strike and the real bolt have passed");
            CoreTests.eq(h, List.of(), powered, "redstone power from the rods");
            CoreTests.eq(h, 0f, hurt[0], "damage to the player beside the rod broken just before the strike");
            h.assertTrue(h.getLevel().getBlockState(lit[0]).is(Blocks.LIGHTNING_ROD), "the lamp's rod still stands");
            h.getLevel().setBlock(lamp[0], Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            done(h, boss, byBroken);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
        });
    }

    /**
     * A rod warning shown just before a stage change strikes nothing once the scene is over (its circles are long
     * gone, and no passive tick ran in the scene): the rods strike next a whole cycle after the scene, with a fresh
     * warning, and only then is the player beside a rod hit.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "storm_rods_scene", skyAccess = true)
    public static void rodWarningBeforeAStageChangeStrikesNothing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        float[] hurt = tracker(h, boss, p);
        boolean[] armed = {false};
        long[] changedAt = {0}, lastWarn = {0}, firstWarn = {0}, sceneEnd = {0};
        List<String> problems = new ArrayList<>();
        float[] seen = {0};
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            h.assertTrue(!boss.inScene() && !boss.rodTips().isEmpty(), "rods stand, the scene is over");
            BlockPos tip = boss.rodTips().iterator().next();
            Vec3 by = Vec3.atBottomCenterOf(tip.below()).add(1.2, 0, 0);
            p.teleportTo(by.x, by.y, by.z);
            p.setDeltaMovement(Vec3.ZERO);
            boss.strikeRodsIn(StormTitan.ROD_WARN); // warned on its next tick
            hurt[0] = 0;
            armed[0] = true;
        });
        h.onEachTick(() -> {
            if (!armed[0]) return;
            long now = h.getLevel().getGameTime();
            boolean warning = !zones(h, boss, Telegraph.Shape.CIRCLE, StormTitan.ROD_REACH).isEmpty();
            if (warning) {
                if (lastWarn[0] < now - 1) firstWarn[0] = now;
                lastWarn[0] = now;
            }
            if (warning && changedAt[0] == 0) {
                // The warning shows: the stage changes now (stage 3), before the strike.
                boss.setHealth(boss.getMaxHealth() * 0.3f);
                changedAt[0] = now;
            }
            if (changedAt[0] > 0 && sceneEnd[0] == 0 && boss.phase() == 2 && !boss.inScene()) {
                sceneEnd[0] = now;
                long next = boss.rodNextStrike();
                if (next - now < StormTitan.ROD_EVERY - 2) problems.add("the rods strike next " + (next - now) + " ticks after the scene");
            }
            if (hurt[0] > seen[0]) {
                seen[0] = hurt[0];
                boolean fresh = lastWarn[0] >= now - 2 && lastWarn[0] - firstWarn[0] >= StormTitan.ROD_WARN - 3;
                if (!fresh) problems.add("a rod hit " + (now - changedAt[0]) + " ticks after the stage change without its warning");
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(sceneEnd[0] > 0, "the stage change's scene is over");
            CoreTests.eq(h, List.of(), problems, "rod hits without a fresh warning");
            CoreTests.eq(h, scaled(StormTitan.ROD_DAMAGE), hurt[0], "the player by the rod, hit once by the next strike, after its warning");
            done(h, boss, p);
        });
    }

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "storm_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes all fight long. Stage 2's rods become storm points that strike
     * as rods would (a player on one is hit), for {@link StormTitan#ROD_FALLBACK_STRIKES} strikes, then fade.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1060, batch = "storm_arena_off", skyAccess = true)
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        StormTitan boss = titan(h, CENTRE_AT, 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        float[] dealt = tracker(h, boss, p);
        // Held where it stands: sunk in the floor it cannot reach the player by a storm point, and after 8 s of that the
        // anti-cheese rule blinked it next to the player, off the floor into a chunk that did not tick (this test's flake).
        holdInPlace(h, () -> boss);
        long[] firstStrike = {0};
        int[] strikesSeen = {0};
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + 45, () -> { // the rods (or storm points) have grown: from the clip's call, 3 ticks apart
            h.assertTrue(boss.stormPoints().size() >= 4, "storm points stand in for the rods, " + boss.stormPoints().size());
            h.assertTrue(boss.rodTips().isEmpty(), "no rods");
            BlockPos point = boss.stormPoints().get(0);
            Vec3 on = Vec3.atBottomCenterOf(point).add(1.0, 0, 0);
            p.teleportTo(on.x, on.y, on.z);
            // Read after the stage change set it: the checks below follow the titan's own cycle, not ticks of our own.
            firstStrike[0] = boss.rodNextStrike();
            h.assertTrue(firstStrike[0] > h.getLevel().getGameTime(), "a strike is due");
            dealt[0] = 0;
        });
        long[] lastNext = {0};
        h.onEachTick(() -> {
            if (firstStrike[0] <= 0) return;
            long now = h.getLevel().getGameTime();
            if (boss.rodNextStrike() != lastNext[0]) {
                if (lastNext[0] > 0) strikesSeen[0]++;
                lastNext[0] = boss.rodNextStrike();
            }
            if (now == firstStrike[0] + 3) CoreTests.eq(h, scaled(StormTitan.ROD_DAMAGE), dealt[0], "the player on a storm point, hit by its strike");
        });
        h.succeedWhen(() -> {
            long now = h.getLevel().getGameTime();
            String state = " (game time " + now + ", first strike " + firstStrike[0] + ", next strike " + boss.rodNextStrike()
                    + ", cycles seen " + strikesSeen[0] + ", storm points " + boss.stormPoints().size() + ", titan at "
                    + h.relativeVec(boss.position()) + (boss.isAlive() ? "" : ", dead") + (boss.inScene() ? ", in a scene" : "") + ")";
            h.assertTrue(firstStrike[0] > 0 && now > firstStrike[0] + 3, "the first strike's time is up" + state);
            CoreTests.eq(h, List.of(), boss.stormPoints(), "the storm points after their " + StormTitan.ROD_FALLBACK_STRIKES + " strikes" + state);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
        });
    }

    // ------------------------------------------------------------------ hiding, minions, a real fight

    /** A target hiding behind a wall: the titan rides the lightning to it (it teleports next to it) and no block changes. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void hidingTargetIsReachedByLightning(GameTestHelper h) {
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 8.5));
        // Sunk into the floor (it cannot walk round the wall, so no other rule moves it first).
        StormTitan boss = titan(h, new BlockPos(12, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.runAfterDelay(3, () -> h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player"));
        h.runAfterDelay(130, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.distanceTo(p) < 5, "the titan is next to the player, " + boss.distanceTo(p));
            CoreTests.eq(h, 0, boss.arena().count(), "no block changed");
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int z = 5; z <= 11; z++) {
                for (int y = 2; y <= 6; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(7, y, z)), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    /**
     * The Storm Wisp's zap: once its spawn is over it flies to a survival player, winds up and hits on its impact tick,
     * for 4 times the boss damage multiplier, and numbs the player (Mining Fatigue). In a batch of its own: the survival
     * player would draw the other tests' minions and bosses.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "storm_minion_combat", skyAccess = true)
    public static void wispZapsAndNumbs(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        StormTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1};
        float[] lost = {0};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the wisp appears");
            m[0] = boss.minions().get(0);
            h.assertTrue(m[0] instanceof StormWisp, "a Storm Wisp");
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
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(hitAt[0] > 0, "the wisp hit the player");
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the hit");
            float want = (float) (4 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            h.assertTrue(p.hasEffect(MobEffects.DIG_SLOWDOWN), "the zap numbs (Mining Fatigue)");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    /** Storm Wisps: at most four per titan, all of its kind, fliers, its allies; they die with it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "boss_minions")
    public static void wispsCapAndDieWithTheTitan(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        StormTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        boss.setNoAi(true);
        List<BossMinion> made = new ArrayList<>();
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.summonMinions(10), "wisps made of ten asked for");
            made.addAll(boss.minions());
            for (BossMinion m : made) {
                m.setNoAi(true);
                h.assertTrue(m instanceof StormWisp && boss.isAlly(m), "a Storm Wisp of the titan's side");
                h.assertTrue(m.getNavigation() instanceof FlyingPathNavigation, "a wisp flies");
            }
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(5, () -> {
            h.assertTrue(made.stream().allMatch(m -> m.isDeadOrDying() || m.isRemoved()), "the wisps die with the titan");
            AiRuleTests.unpin(boss);
            boss.discard();
            for (BossMinion m : made) m.discard();
            h.succeed();
        });
    }

    /**
     * The ranged rule: arrows from 16 blocks away bring storm_dash, the titan's gap closer (from stage 2), not the ward.
     * The titan is kept busy meanwhile (a test attack), so it is the rule that starts the dash when it is free.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void rangedCheeseBringsTheDash(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        StormTitan boss = titan(h, new BlockPos(13, 1, 13), 1);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack busy = BossAttack.of("test_busy").windup(0).active(30).recovery(0).noAnimation();
        boolean[] dashed = {false};
        int[] hitsAtDash = {-1};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("storm_dash") && !dashed[0]) {
                dashed[0] = true;
                hitsAtDash[0] = boss.ai().projectileHits();
            }
            p.setHealth(p.getMaxHealth());
        });
        h.runAfterDelay(START - 1, () -> {
            boss.setCooldown(boss.attack("storm_dash"), 0);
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
            h.assertTrue(dashed[0], "the titan answered with storm_dash");
            CoreTests.eq(h, 0, hitsAtDash[0], "projectile hits on record as the dash began (the rule forgot them: the rule started it)");
            h.assertFalse(boss.isWarded(), "no ward when the dash could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the weather

    /** The doWeatherCycle rule before a weather test changed it, or null. */
    private static Boolean weatherCycleBefore;

    private static GameRules.BooleanValue weatherCycle(ServerLevel level) {
        return level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
    }

    private static void setWeatherCycle(ServerLevel level, boolean on) {
        if (weatherCycleBefore == null) weatherCycleBefore = weatherCycle(level).get();
        weatherCycle(level).set(on, level.getServer());
    }

    private static void restoreWeatherCycle(ServerLevel level) {
        if (weatherCycleBefore != null) weatherCycle(level).set(weatherCycleBefore, level.getServer());
        weatherCycleBefore = null;
        CoreTests.clearWeather(level);
    }

    @AfterBatch(batch = "storm_weather_off")
    public static void afterWeatherOff(ServerLevel level) {
        restoreWeatherCycle(level);
    }

    @AfterBatch(batch = "storm_weather_on")
    public static void afterWeatherOn(ServerLevel level) {
        restoreWeatherCycle(level);
    }

    /**
     * Without a weather cycle (doWeatherCycle false: a storm would never end) the stage change leaves the weather as it
     * was. In a batch of its own (the weather is the level's).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_weather_off", skyAccess = true)
    public static void noStormWithoutAWeatherCycle(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setWeatherCycle(level, false);
        CoreTests.clearWeather(level);
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        int clear = data.getClearWeatherTime();
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 10, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            h.assertFalse(data.isRaining() || data.isThundering(), "no rain and no thunder");
            CoreTests.eq(h, clear, data.getClearWeatherTime(), "the clear weather's time");
            done(h, boss);
            restoreWeatherCycle(level);
            h.succeed();
        });
    }

    /**
     * With the weather cycle on, the first stage change starts a thunderstorm and the weather before it comes back when
     * the fight ends: here a rain without thunder, with its times. A reload mid-fight (the chunk unloads, the fight goes
     * on) keeps the storm, and the weather before it is kept in the save; the stage-3 change does not take the storm for
     * the weather before. The titan's death brings the rain back, and its removal at the end of the scene changes
     * nothing more. In a batch of its own (the weather is the level's).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "storm_weather_on", skyAccess = true)
    public static void weatherComesBackAfterTheFight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        setWeatherCycle(level, true);
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        data.setClearWeatherTime(0);
        data.setRainTime(30_000);
        data.setThunderTime(40_000);
        data.setRaining(true);
        data.setThundering(false);
        StormTitan[] boss = {titan(h, CENTRE_AT, 0)};
        boss[0].setSkyCalm(true);
        AiRuleTests.idle(boss[0]);
        h.onEachTick(() -> {
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        int stage3 = START + 15, kill = stage3 + CelestialBoss.TRANSITION_TICKS + 8;
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 10, () -> {
            CoreTests.eq(h, 1, boss[0].phase(), "stage 2");
            h.assertTrue(data.isRaining() && data.isThundering(), "a thunderstorm");
            CompoundTag tag = new CompoundTag();
            boss[0].saveWithoutId(tag);
            boss[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            StormTitan again = Titans.STORM_TITAN.get().create(h.getLevel());
            again.load(tag);
            h.getLevel().addFreshEntity(again);
            again.setSkyCalm(true);
            AiRuleTests.idle(again);
            boss[0] = again;
            h.assertTrue(data.isRaining() && data.isThundering(), "the thunderstorm goes on after the unload");
        });
        h.runAfterDelay(stage3, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.3f));
        h.runAfterDelay(stage3 + 5, () -> {
            CoreTests.eq(h, 2, boss[0].phase(), "stage 3");
            h.assertTrue(data.isThundering(), "still a thunderstorm");
        });
        h.runAfterDelay(kill, () -> {
            h.assertFalse(boss[0].inScene(), "the stage change's scene is over");
            boss[0].hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(kill + 3, () -> {
            h.assertTrue(boss[0].isDeadOrDying(), "the titan died");
            h.assertTrue(data.isRaining() && !data.isThundering(), "the rain before the fight is back, without thunder");
            h.assertTrue(data.getRainTime() > 29_000 && data.getRainTime() <= 30_000, "its rain time is back, " + data.getRainTime());
            h.assertTrue(data.getThunderTime() > 39_000 && data.getThunderTime() <= 40_000, "its thunder time is back, " + data.getThunderTime());
        });
        h.runAfterDelay(kill + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss[0].isRemoved(), "the death scene is over");
            h.assertTrue(data.isRaining() && !data.isThundering(), "still the rain, without thunder");
            h.assertTrue(data.getRainTime() > 28_000, "its rain time, " + data.getRainTime());
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            AiRuleTests.unpin(boss[0]);
            restoreWeatherCycle(level);
            h.succeed();
        });
    }

    @AfterBatch(batch = "storm_weather_stale")
    public static void afterWeatherStale(ServerLevel level) {
        restoreWeatherCycle(level);
    }

    @AfterBatch(batch = "storm_weather_changed")
    public static void afterWeatherChanged(ServerLevel level) {
        restoreWeatherCycle(level);
    }

    /** A rain without thunder, with long times: the weather before a fight in the weather tests. */
    private static ServerLevelData rainBefore(ServerLevel level) {
        setWeatherCycle(level, true);
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        data.setClearWeatherTime(0);
        data.setRainTime(30_000);
        data.setThunderTime(40_000);
        data.setRaining(true);
        data.setThundering(false);
        return data;
    }

    /**
     * A thunderstorm older than its {@link StormTitan#STORM_TICKS} when the fight ends (here: a titan saved as its storm
     * began, loaded again that long after) is the world's weather by then: the titan's death leaves it alone and drops the
     * weather saved before it, whose times are stale. In a batch of its own (the weather is the level's).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_weather_stale", skyAccess = true)
    public static void staleWeatherIsNotRestored(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevelData data = rainBefore(level);
        StormTitan[] boss = {titan(h, CENTRE_AT, 0)};
        boss[0].setSkyCalm(true);
        AiRuleTests.idle(boss[0]);
        h.onEachTick(() -> {
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        int kill = START + CelestialBoss.TRANSITION_TICKS + 8;
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 10, () -> {
            h.assertTrue(data.isRaining() && data.isThundering(), "a thunderstorm");
            StormWeather weather = StormWeather.get(level);
            h.assertTrue(weather.saved() && weather.holds(boss[0].getUUID()), "the level keeps the weather before, the titan holds the storm");
            weather.backdate(level.getGameTime() - StormTitan.STORM_TICKS - 1); // as if loaded again much later
            CompoundTag tag = new CompoundTag();
            boss[0].saveWithoutId(tag);
            boss[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            StormTitan again = Titans.STORM_TITAN.get().create(level);
            again.load(tag);
            level.addFreshEntity(again);
            again.setSkyCalm(true);
            AiRuleTests.idle(again);
            boss[0] = again;
        });
        h.runAfterDelay(kill, () -> boss[0].hurt(level.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(kill + 3, () -> {
            h.assertTrue(boss[0].isDeadOrDying(), "the titan died");
            h.assertTrue(data.isThundering(), "the storm is left alone (no stale rain put back)");
            h.assertTrue(data.getRainTime() <= StormTitan.STORM_TICKS, "the storm's rain time, not the saved one, " + data.getRainTime());
            h.assertFalse(StormWeather.get(level).saved(), "the stale weather before is dropped");
            boss[0].discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            CoreTests.clearWeather(level);
            restoreWeatherCycle(level);
            h.succeed();
        });
    }

    @AfterBatch(batch = "storm_weather_cycle_off")
    public static void afterWeatherCycleOff(ServerLevel level) {
        restoreWeatherCycle(level);
    }

    /**
     * The weather cycle turned off mid-fight ({@code doWeatherCycle} false): the storm can no longer end by itself, so its
     * age says nothing. The titan's death puts the weather before back even with the storm older than its
     * {@link StormTitan#STORM_TICKS} (here backdated so), as long as it still thunders: the rain before the fight, with
     * its times. Without that the thunderstorm would have stayed for ever. In a batch of its own (the weather is the
     * level's).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_weather_cycle_off", skyAccess = true)
    public static void weatherComesBackWithTheCycleTurnedOff(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevelData data = rainBefore(level);
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        int kill = START + CelestialBoss.TRANSITION_TICKS + 8;
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 10, () -> {
            h.assertTrue(data.isRaining() && data.isThundering(), "a thunderstorm");
            StormWeather weather = StormWeather.get(level);
            h.assertTrue(weather.saved() && weather.holds(boss.getUUID()), "the level keeps the weather before, the titan holds the storm");
            setWeatherCycle(level, false); // mid-fight
            weather.backdate(level.getGameTime() - StormTitan.STORM_TICKS - 1); // older than its time: it would count as stale
        });
        h.runAfterDelay(kill, () -> boss.hurt(level.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(kill + 3, () -> {
            h.assertTrue(boss.isDeadOrDying(), "the titan died");
            h.assertTrue(data.isRaining() && !data.isThundering(), "the rain before the fight is back, without thunder");
            h.assertTrue(data.getRainTime() > 29_000 && data.getRainTime() <= 30_000, "its rain time is back, " + data.getRainTime());
            h.assertFalse(StormWeather.get(level).saved(), "nothing saved any more");
            boss.discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            CoreTests.clearWeather(level);
            restoreWeatherCycle(level);
            h.succeed();
        });
    }

    @AfterBatch(batch = "storm_weather_two")
    public static void afterWeatherTwo(ServerLevel level) {
        restoreWeatherCycle(level);
    }

    /**
     * Two Storm Titans fighting in one level share one storm: the first one's stage change saves the weather before it
     * (a rain), the second one's keeps that save (it never takes the first one's storm for the weather before). The
     * first one's death leaves the storm to the second (it still fights); the second one's brings the rain back, with
     * its times. In a batch of its own (the weather is the level's).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "storm_weather_two", skyAccess = true)
    public static void twoTitansShareOneStorm(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevelData data = rainBefore(level);
        StormTitan first = titan(h, new BlockPos(3, 1, 3), 0), second = titan(h, new BlockPos(13, 1, 13), 0);
        for (StormTitan t : List.of(first, second)) {
            t.setSkyCalm(true);
            AiRuleTests.idle(t);
            discardMinionsAsTheyCome(h, t);
        }
        int kill = START + 12 + CelestialBoss.TRANSITION_TICKS + 8;
        h.runAfterDelay(START, () -> first.setHealth(first.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 8, () -> h.assertTrue(data.isRaining() && data.isThundering(), "the first titan's thunderstorm"));
        h.runAfterDelay(START + 12, () -> second.setHealth(second.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 20, () -> {
            CoreTests.eq(h, 1, second.phase(), "the second titan in stage 2");
            StormWeather w = StormWeather.get(level);
            h.assertTrue(w.holds(first.getUUID()) && w.holds(second.getUUID()), "both titans hold the storm");
        });
        h.runAfterDelay(kill, () -> first.hurt(level.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(kill + 3, () -> {
            h.assertTrue(first.isDeadOrDying(), "the first titan died");
            h.assertTrue(data.isThundering(), "the storm goes on: the second titan still fights");
        });
        h.runAfterDelay(kill + 6, () -> second.hurt(level.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(kill + 9, () -> {
            h.assertTrue(second.isDeadOrDying(), "the second titan died");
            h.assertTrue(data.isRaining() && !data.isThundering(), "the rain before both fights is back, without thunder");
            h.assertTrue(data.getRainTime() > 29_000 && data.getRainTime() <= 30_000, "its rain time is back, " + data.getRainTime());
            h.assertFalse(StormWeather.get(level).saved(), "nothing saved any more");
            first.discard();
            second.discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            CoreTests.clearWeather(level);
            restoreWeatherCycle(level);
            h.succeed();
        });
    }

    /**
     * A strike from the sky that would fall within the 10 ticks of a player's damage cooldown of the rods' strike waits
     * until it is over (its warning lasts longer), so both land: a player standing by a rod and in the sky strike's
     * circle is hit by both. The sky strike called 10 ticks before the rods strike would have fallen 10 ticks before them
     * (and swallowed their hit); one called long before falls on its own time ({@link StormTitan#skyStrikeWarn}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "storm_strikes_apart", skyAccess = true)
    public static void skyAndRodStrikesBothLand(GameTestHelper h) {
        CoreTests.eq(h, StormTitan.SKY_STRIKE_WARN, StormTitan.skyStrikeWarn(1000, 1000 + StormTitan.SKY_STRIKE_WARN + 11), "a strike 11 ticks before the rods' keeps its warning");
        CoreTests.eq(h, StormTitan.SKY_STRIKE_WARN, StormTitan.skyStrikeWarn(1000, 0), "no rods: its own warning");
        CoreTests.eq(h, 30 + StormTitan.STRIKE_GAP, StormTitan.skyStrikeWarn(1000, 1030), "a strike that would fall 10 ticks before the rods' falls after them");
        CoreTests.eq(h, 20 + StormTitan.STRIKE_GAP, StormTitan.skyStrikeWarn(1000, 1020), "one that would fall with them, too");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        float[] hurt = tracker(h, boss, p);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        long[] rodsAt = {0};
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            h.assertTrue(!boss.inScene() && !boss.rodTips().isEmpty(), "rods stand, the scene is over");
            // The westernmost rod: the spot east of it is on the floor. A test player has no chunk ticket of its own, so in a
            // chunk the test does not force (by a rod past the floor's edge) it does not tick, its damage cooldown never runs
            // down, and the second strike was swallowed ("expected 18.0 but was 9.0").
            BlockPos tip = boss.rodTips().stream().min(java.util.Comparator.comparingInt(BlockPos::getX)).orElseThrow();
            Vec3 by = Vec3.atBottomCenterOf(tip.below()).add(1.2, 0, 0);
            p.teleportTo(by.x, by.y, by.z);
            p.setDeltaMovement(Vec3.ZERO);
            h.assertTrue(h.getLevel().isPositionEntityTicking(p.blockPosition()), "the player by the rod ticks: " + h.relativeVec(by));
            boss.strikeRodsIn(StormTitan.SKY_STRIKE_WARN + 10);
            rodsAt[0] = boss.rodNextStrike();
            boss.skyStrikeAt(p.position()); // would fall 10 ticks before the rods
            hurt[0] = 0;
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5 + StormTitan.SKY_STRIKE_WARN + 10 + StormTitan.STRIKE_GAP + 6, () -> {
            CoreTests.eq(h, 2 * scaled(StormTitan.ROD_DAMAGE), hurt[0], "both strikes hit the player (the rods' and the sky's, 9 each)");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Weather changed during the fight (a /weather clear: no more thunder) is the world's weather: the titan's death
     * leaves the clear sky and does not bring back the rain saved before its storm. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_weather_changed", skyAccess = true)
    public static void changedWeatherIsKept(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevelData data = rainBefore(level);
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        int kill = START + CelestialBoss.TRANSITION_TICKS + 8;
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 10, () -> {
            h.assertTrue(data.isRaining() && data.isThundering(), "a thunderstorm");
            level.setWeatherParameters(12_000, 0, false, false); // /weather clear
        });
        h.runAfterDelay(kill, () -> boss.hurt(level.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(kill + 3, () -> {
            h.assertTrue(boss.isDeadOrDying(), "the titan died");
            h.assertFalse(data.isRaining() || data.isThundering(), "still clear: the rain before the fight is not put back");
            h.assertTrue(data.getClearWeatherTime() > 11_000, "the clear weather's time, " + data.getClearWeatherTime());
            boss.discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            CoreTests.clearWeather(level);
            restoreWeatherCycle(level);
            h.succeed();
        });
    }

    /**
     * A real fight on the titan's own AI through all three stages (its rods included), then its death: once the death
     * scene is over, the arena is exactly as before, and no fire was ever lit. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "storm_fight", skyAccess = true)
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        StormTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        boolean[] rods = {false};
        List<BlockPos> burning = new ArrayList<>();
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), p.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (!boss.rodTips().isEmpty()) rods[0] = true;
                if (tick % 20 == 0 && burning.isEmpty()) burning.addAll(fire(h));
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the titan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(rods[0], "rods grew during the fight");
            CoreTests.eq(h, List.of(), burning, "fire during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (StormWisp m : h.getLevel().getEntitiesOfClass(StormWisp.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24))) m.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            CoreTests.clearWeather(h.getLevel());
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ animations, the intro and the death (stage b)

    /**
     * The boss's drawn effects of {@code kind} started since the last call (each counted once, by its id, in
     * {@code known}): every effect it draws lives a few ticks, so a call every tick sees each.
     */
    static int newFx(CelestialBoss boss, java.util.Set<Integer> known, com.celestialascent.core.Fx2.Kind kind) {
        int n = 0;
        for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
            if (f.spec().kind() == kind && known.add(f.id())) n++;
        }
        return n;
    }

    /**
     * The spinning parts are the renderer's (StormTitan.spinningBones, client.HeadLookModel), each about its own y axis,
     * and "main" blends 5 ticks (its stage postures), so a scene clip shows 6 ticks behind the server. That no clip keys
     * their rotation is checked for every boss with spinning bones (AnimationTests.spinningBonesAreNeverKeyed).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void spinningPartsSpinOnTheirOwn(GameTestHelper h) {
        StormTitan boss = Titans.STORM_TITAN.get().create(h.getLevel());
        h.assertTrue(boss.fullAnimationSet(), "the full 2.0 set");
        CoreTests.eq(h, 6, boss.clipLag(), "the scene lag of a 5-tick blend");
        List<String> spinning = boss.spinningBones().stream().map(CelestialBoss.SpinningBone::bone).toList();
        CoreTests.eq(h, List.of("vortex_ring1", "vortex_ring2", "vortex_ring3", "vortex_ring4", "shard_right", "shard_left"), spinning,
                "the spinning parts");
        for (CelestialBoss.SpinningBone b : boss.spinningBones()) {
            CoreTests.eq(h, net.minecraft.core.Direction.Axis.Y, b.axis(), b.bone() + " spins about its y axis");
        }
        boss.discard();
        h.succeed();
    }

    /**
     * The intro's effects in step with its clip (StormTitan#onIntro): lightning strikes the knot it sleeps in on the
     * clip's {@link StormTitan#INTRO_STRIKE} (shown its lag later), the knot of storm round it (a whirl of its cloud,
     * from the start) bursts on
     * {@link StormTitan#INTRO_WAKE}, and in the full intro four bolts strike round it on the clap
     * ({@link StormTitan#INTRO_CLAP}). A scheduled effect shows to the test a tick late; a tick of slack either way.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_intro")
    public static void introStrikesWakesAndClapsOnTheClip(GameTestHelper h) {
        StormTitan boss = h.spawn(Titans.STORM_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        Vec3 at = boss.position();
        AABB around = boss.getBoundingBox().inflate(8);
        CoreTests.eq(h, StormTitan.INTRO_STRIKE + boss.clipLag(), boss.introStrikeTick(), "the strike: the clip's, shown its lag later");
        CoreTests.eq(h, StormTitan.INTRO_WAKE + boss.clipLag(), boss.introWakeTick(), "the wake");
        CoreTests.eq(h, StormTitan.INTRO_CLAP + boss.clipLag(), boss.introClapTick(), "the clap");
        List<int[]> seen = new ArrayList<>(), funnels = new ArrayList<>(); // [scene tick, new bolts / funnels]
        java.util.Set<Integer> knownBolts = new java.util.HashSet<>(), knownFunnels = new java.util.HashSet<>(), knownPools = new java.util.HashSet<>();
        int[] puffAt = {-1};
        h.onEachTick(() -> {
            if (boss.scene() != com.celestialascent.boss.BossScene.INTRO) return;
            int tick = (int) (h.getLevel().getGameTime() - boss.sceneStart());
            int n = newFx(boss, knownBolts, com.celestialascent.core.Fx2.Kind.BOLT);
            if (n > 0) seen.add(new int[]{tick, n});
            int f = newFx(boss, knownFunnels, com.celestialascent.core.Fx2.Kind.FUNNEL);
            if (f > 0) funnels.add(new int[]{tick, f});
            if (puffAt[0] < 0 && newFx(boss, knownPools, com.celestialascent.core.Fx2.Kind.POOL) > 0) puffAt[0] = tick;
        });
        clock.at(3, () -> CoreTests.eq(h, com.celestialascent.boss.BossScene.INTRO, boss.scene(), "the intro runs"));
        clock.at(CelestialBoss.INTRO_TICKS + 4, () -> {
            h.assertTrue(seen.size() >= 2, "bolts seen: " + describe(seen));
            int strike = seen.get(0)[0], clap = seen.get(seen.size() - 1)[0];
            h.assertTrue(Math.abs(strike - boss.introStrikeTick() - 1) <= 1, "the strike's bolt on its tick: " + describe(seen));
            CoreTests.eq(h, 1, seen.get(0)[1], "one bolt strikes the titan");
            h.assertTrue(Math.abs(clap - boss.introClapTick() - 1) <= 1, "the clap's bolts on its tick: " + describe(seen));
            CoreTests.eq(h, 4, seen.get(seen.size() - 1)[1], "four bolts round it on the clap");
            h.assertTrue(!funnels.isEmpty() && funnels.get(0)[0] <= 2, "the knot of storm round it from the start: " + describe(funnels));
            h.assertTrue(Math.abs(puffAt[0] - boss.introWakeTick() - 1) <= 1, "the knot bursts on the wake (its ring): " + puffAt[0]);
            boss.discard();
            h.succeed();
        });
    }

    private static String describe(List<int[]> seen) {
        return seen.stream().map(a -> a[0] + "+" + a[1]).toList().toString();
    }

    /** The cinematic-scenes setting before a scene-mode test changed it, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = "storm_plain_death")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    @AfterBatch(batch = "storm_cinematic_death")
    public static void restoreScenesAfterCinematicDeath(ServerLevel level) {
        restoreScenes(level);
    }

    @AfterBatch(batch = "storm_plain_rods")
    public static void restoreScenesAfterPlainRods(ServerLevel level) {
        restoreScenes(level);
    }

    @AfterBatch(batch = "storm_plain_bolts")
    public static void restoreScenesAfterPlainBolts(ServerLevel level) {
        restoreScenes(level);
    }

    /** Sets the cinematic-scenes config for a scene-mode test, keeping the setting before for {@link #restoreScenes}. */
    private static void scenes(boolean on) {
        if (scenesBefore == null) scenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(on);
    }

    /**
     * The death's effects in step with its clip in both scene modes (StormTitan#deathFx): with cinematic scenes its
     * beats come on the clip's ticks, shown its lag later; without them the 80-tick death plays the 140-tick clip at 1.75
     * and the effects fire on the ticks the faster clip shows the beats: lightning arcs out of it into the ground
     * (three arcs), the last bolt strikes it, and its vortex blows apart (a burst of its cloud, arcs flung out), each on
     * exactly that tick, well
     * before the titan is removed. In a batch of its own (the config is global); the config goes back once the death
     * has begun (it keeps the length it began with). Its twin with cinematic scenes is
     * {@link #deathStrikesInStepCinematic}.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "storm_plain_death", skyAccess = true)
    public static void deathStrikesInStepPlain(GameTestHelper h) {
        StormTitan boss = titan(h, TITAN_AT, 0);
        boss.setSkyCalm(true);
        CoreTests.eq(h, StormTitan.DEATH_LAST + boss.clipLag(), boss.deathLastTick(), "cinematic: the last bolt on the clip's tick, its lag later");
        CoreTests.eq(h, StormTitan.DEATH_BURST + boss.clipLag(), boss.deathBurstTick(), "cinematic: the burst");
        h.assertTrue(boss.deathBurstTick() < CelestialBoss.DEATH_TICKS - 20, "cinematic: it blows apart before the end");
        scenes(false);
        Vec3 at = boss.position();
        AABB around = boss.getBoundingBox().inflate(8);
        List<int[]> seen = new ArrayList<>(), arcs = new ArrayList<>(); // [deathTime, new bolts / arcs]
        java.util.Set<Integer> knownBolts = new java.util.HashSet<>(), knownArcs = new java.util.HashSet<>(), knownFunnels = new java.util.HashSet<>();
        int[] puffAt = {-1}, ticks = {0, 0, 0};
        h.onEachTick(() -> {
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            int n = newFx(boss, knownBolts, com.celestialascent.core.Fx2.Kind.BOLT);
            if (n > 0) seen.add(new int[]{boss.deathTime, n});
            int a = newFx(boss, knownArcs, com.celestialascent.core.Fx2.Kind.ARC);
            if (a > 0) arcs.add(new int[]{boss.deathTime, a});
            if (puffAt[0] < 0 && newFx(boss, knownFunnels, com.celestialascent.core.Fx2.Kind.POOL) > 0) puffAt[0] = boss.deathTime;
        });
        h.runAfterDelay(2, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, com.celestialascent.boss.BossScene.DEATH, boss.scene(), "the plain death");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "synced plain death length");
            ticks[0] = boss.deathArcsTick();
            ticks[1] = boss.deathLastTick();
            ticks[2] = boss.deathBurstTick();
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + StormTitan.DEATH_LAST) / 1.75), ticks[1], "the last bolt's tick");
            h.assertTrue(ticks[2] < CelestialBoss.DEATH_TICKS_PLAIN - 10, "it blows apart well before the end: " + ticks[2]);
            restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the plain death");
            CoreTests.eq(h, 1, seen.size(), "bolts seen (deathTime+new): " + describe(seen));
            CoreTests.eq(h, ticks[1], seen.get(0)[0], "the last bolt on its tick");
            CoreTests.eq(h, 1, seen.get(0)[1], "one last bolt");
            h.assertTrue(arcs.size() >= 2, "arcs seen (deathTime+new): " + describe(arcs));
            CoreTests.eq(h, ticks[0], arcs.get(0)[0], "the arcs on their tick");
            CoreTests.eq(h, 3, arcs.get(0)[1], "three arcs into the ground");
            CoreTests.eq(h, ticks[2], arcs.get(arcs.size() - 1)[0], "the burst's arcs on its tick: " + describe(arcs));
            CoreTests.eq(h, ticks[2], puffAt[0], "the vortex blew apart on the burst's tick");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            CoreTests.clearWeather(h.getLevel());
            h.succeed();
        });
    }

    /**
     * Stage 2's rods rise on the stage-change clip's call ({@link StormTitan#PHASE_CALL}, shown its lag later): none
     * before it, the first one then, the next ones {@link StormTitan#ROD_GROW_EVERY} ticks apart.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_rods_call", skyAccess = true)
    public static void rodsRiseOnTheCall(GameTestHelper h) {
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        CoreTests.eq(h, StormTitan.PHASE_CALL + boss.clipLag(), boss.callTick(), "the call: the clip's, shown its lag later");
        int[] first = {-1}, count = {0};
        List<Integer> grew = new ArrayList<>();
        h.onEachTick(() -> {
            if (boss.scene() != com.celestialascent.boss.BossScene.TRANSITION) return;
            int tick = (int) (h.getLevel().getGameTime() - boss.sceneStart());
            int n = boss.rodTips().size();
            if (n > count[0]) grew.add(tick);
            count[0] = n;
        });
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 50, () -> {
            h.assertTrue(grew.size() >= 4, "rods grew on ticks " + grew);
            first[0] = grew.get(0);
            h.assertTrue(Math.abs(first[0] - boss.callTick() - 1) <= 1, "the first rod on the call: " + grew + ", call " + boss.callTick());
            CoreTests.eq(h, StormTitan.ROD_GROW_EVERY, grew.get(1) - grew.get(0), "the next rod, " + grew);
            done(h, boss);
            h.succeed();
        });
    }

    /**
     * {@link #deathStrikesInStepPlain}'s twin with cinematic scenes on: the 140-tick death plays its clip at speed 1, and
     * the effects fire on the clip's beats, shown its lag later: the three bolts arcing into the ground, the last bolt,
     * the burst of its vortex blowing apart, each on exactly that tick, well before the titan is removed. The config is
     * set on (whatever an earlier batch left) and goes back once the death has begun.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_cinematic_death", skyAccess = true)
    public static void deathStrikesInStepCinematic(GameTestHelper h) {
        StormTitan boss = titan(h, TITAN_AT, 0);
        boss.setSkyCalm(true);
        scenes(true);
        Vec3 at = boss.position();
        AABB around = boss.getBoundingBox().inflate(8);
        List<int[]> seen = new ArrayList<>(), arcs = new ArrayList<>(); // [deathTime, new bolts / arcs]
        java.util.Set<Integer> knownBolts = new java.util.HashSet<>(), knownArcs = new java.util.HashSet<>(), knownFunnels = new java.util.HashSet<>();
        int[] puffAt = {-1}, ticks = {0, 0, 0};
        h.onEachTick(() -> {
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            int n = newFx(boss, knownBolts, com.celestialascent.core.Fx2.Kind.BOLT);
            if (n > 0) seen.add(new int[]{boss.deathTime, n});
            int a = newFx(boss, knownArcs, com.celestialascent.core.Fx2.Kind.ARC);
            if (a > 0) arcs.add(new int[]{boss.deathTime, a});
            if (puffAt[0] < 0 && newFx(boss, knownFunnels, com.celestialascent.core.Fx2.Kind.POOL) > 0) puffAt[0] = boss.deathTime;
        });
        h.runAfterDelay(2, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, com.celestialascent.boss.BossScene.DEATH, boss.scene(), "the cinematic death");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS, boss.sceneLength(), "synced cinematic death length");
            ticks[0] = boss.deathArcsTick();
            ticks[1] = boss.deathLastTick();
            ticks[2] = boss.deathBurstTick();
            CoreTests.eq(h, StormTitan.DEATH_ARCS + boss.clipLag(), ticks[0], "the arcs on the clip's tick, its lag later");
            CoreTests.eq(h, StormTitan.DEATH_LAST + boss.clipLag(), ticks[1], "the last bolt");
            CoreTests.eq(h, StormTitan.DEATH_BURST + boss.clipLag(), ticks[2], "the burst");
            h.assertTrue(ticks[2] < CelestialBoss.DEATH_TICKS - 20, "it blows apart well before the end: " + ticks[2]);
            restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(CelestialBoss.DEATH_TICKS + 20, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the cinematic death");
            CoreTests.eq(h, 1, seen.size(), "bolts seen (deathTime+new): " + describe(seen));
            CoreTests.eq(h, ticks[1], seen.get(0)[0], "the last bolt on its tick");
            CoreTests.eq(h, 1, seen.get(0)[1], "one last bolt");
            h.assertTrue(arcs.size() >= 2, "arcs seen (deathTime+new): " + describe(arcs));
            CoreTests.eq(h, ticks[0], arcs.get(0)[0], "the arcs on their tick");
            CoreTests.eq(h, 3, arcs.get(0)[1], "three arcs into the ground");
            CoreTests.eq(h, ticks[2], arcs.get(arcs.size() - 1)[0], "the burst's arcs on its tick: " + describe(arcs));
            CoreTests.eq(h, ticks[2], puffAt[0], "the vortex blew apart on the burst's tick");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            CoreTests.clearWeather(h.getLevel());
            h.succeed();
        });
    }

    /**
     * {@link #rodsRiseOnTheCall}'s twin without cinematic scenes: the 30-tick stage change plays the clip faster, so
     * the call comes earlier ({@link StormTitan#callTick()} is the plain scene's), the first rod rises on it, the next
     * ones {@link StormTitan#ROD_GROW_EVERY} ticks apart, and all of them before the scene ends.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_plain_rods", skyAccess = true)
    public static void rodsRiseOnTheCallPlain(GameTestHelper h) {
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        scenes(false);
        int[] count = {0}, call = {-1}, length = {-1};
        List<Integer> grew = new ArrayList<>();
        h.onEachTick(() -> {
            if (boss.scene() != com.celestialascent.boss.BossScene.TRANSITION) return;
            int tick = (int) (h.getLevel().getGameTime() - boss.sceneStart());
            if (call[0] < 0) {
                call[0] = boss.callTick();
                length[0] = boss.sceneLength();
            }
            int n = boss.rodTips().size();
            if (n > count[0]) grew.add(tick);
            count[0] = n;
        });
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 2, () -> restoreScenes(h.getLevel())); // the scene keeps the length it began with
        h.runAfterDelay(START + 50, () -> {
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, length[0], "the plain stage change");
            h.assertTrue(call[0] < StormTitan.PHASE_CALL + boss.clipLag(), "the plain call comes before the cinematic one: " + call[0]);
            h.assertTrue(grew.size() >= 4, "rods grew on ticks " + grew);
            h.assertTrue(Math.abs(grew.get(0) - call[0] - 1) <= 1, "the first rod on the call: " + grew + ", call " + call[0]);
            CoreTests.eq(h, StormTitan.ROD_GROW_EVERY, grew.get(1) - grew.get(0), "the next rod, " + grew);
            h.assertTrue(grew.get(grew.size() - 1) < length[0], "every rod within the scene: " + grew + " of " + length[0]);
            done(h, boss);
            h.succeed();
        });
    }

    /**
     * The stage-3 change's ring of {@link StormTitan#STAGE3_BOLTS} harmless bolts fits the plain 30-tick scene: from the
     * call on, closer together where 3 ticks apart would run past its end (on tick 32), so every bolt strikes before the
     * scene ends. With cinematic scenes they keep {@link StormTitan#ROD_GROW_EVERY}.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "storm_plain_bolts", skyAccess = true)
    public static void stageThreeBoltsFitThePlainScene(GameTestHelper h) {
        StormTitan boss = titan(h, CENTRE_AT, 1);
        boss.setSkyCalm(true);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        scenes(false);
        Vec3 at = boss.position();
        int[] length = {-1}, every = {-1};
        List<int[]> seen = new ArrayList<>();
        java.util.Set<Integer> knownBolts = new java.util.HashSet<>();
        h.onEachTick(() -> {
            if (boss.scene() != com.celestialascent.boss.BossScene.TRANSITION) return;
            int tick = (int) (h.getLevel().getGameTime() - boss.sceneStart());
            if (length[0] < 0) {
                length[0] = boss.sceneLength();
                every[0] = boss.growEvery(StormTitan.STAGE3_BOLTS);
            }
            // Each bolt once (they overlap at 2 ticks apart: a count would miss one born as another goes); the stage
            // burst's bolts on its first tick are not the call's
            int fresh = newFx(boss, knownBolts, com.celestialascent.core.Fx2.Kind.BOLT);
            if (fresh > 0 && tick > 2) seen.add(new int[]{tick, fresh});
        });
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(START + 2, () -> restoreScenes(h.getLevel()));
        h.runAfterDelay(START + 45, () -> {
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, length[0], "the plain stage change");
            h.assertTrue(every[0] < StormTitan.ROD_GROW_EVERY, "closer together in the plain scene: " + every[0]);
            int total = seen.stream().mapToInt(a -> a[1]).sum();
            CoreTests.eq(h, StormTitan.STAGE3_BOLTS, total, "every bolt struck: " + describe(seen));
            h.assertTrue(seen.get(seen.size() - 1)[0] < length[0], "the last bolt within the scene: " + describe(seen));
            done(h, boss);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ its drawn lightning (stage c, Fx 2.0)

    /**
     * The eye's wall is drawn as a closing funnel of storm cloud ({@link StormTitan#eyeWallSpec}, {@code Fx2.CLOSING}) and
     * its hit reads the funnel's own radius ({@code Fx2Hits.funnelRadius} at its foot): that foot stands on the storm's
     * edge on the impact and is {@link StormTitan#wallRadius} on every tick after, down to the eye's rim at its end; it
     * stands from its first tick (no opening), and a whirlpool or plain funnel is unchanged by the flag's code.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "storm_fx_pure")
    public static void eyeWallIsTheDrawnFunnel(GameTestHelper h) {
        Vec3 c = new Vec3(100.5, 64, 200.5);
        com.celestialascent.core.Fx2.Spec wall = StormTitan.eyeWallSpec(c).seed(4711); // a seed, as the sent one has
        h.assertTrue(wall.has(com.celestialascent.core.Fx2.CLOSING), "a closing funnel");
        CoreTests.eq(h, null, wall.problem(), "it can be drawn");
        for (int k = 0; k <= StormTitan.EYE_TICKS; k++) {
            double drawn = com.celestialascent.core.Fx2Hits.funnelRadius(wall, k, 0);
            h.assertTrue(Math.abs(drawn - StormTitan.wallRadius(k)) < 1e-6, "the foot at " + k + ": " + drawn + " vs " + StormTitan.wallRadius(k));
        }
        h.assertTrue(Math.abs(com.celestialascent.core.Fx2Hits.funnelRadius(wall, StormTitan.EYE_TICKS, 0) - StormTitan.EYE_RADIUS) < 1e-6,
                "it ends on the eye's rim");
        CoreTests.eq(h, 1.0, com.celestialascent.core.Fx2Hits.funnelScale(wall, 0), "standing from its first tick");
        com.celestialascent.core.Fx2.Spec plain = com.celestialascent.core.Fx2.funnel(c, 6, 8, 60);
        CoreTests.eq(h, 0.0, com.celestialascent.core.Fx2Hits.funnelScale(plain, 0), "a plain funnel still opens");
        CoreTests.eq(h, 1.0, com.celestialascent.core.Fx2Hits.funnelEnd(plain), "and never closes in");
        com.celestialascent.core.Fx2.Spec sane = wall.sanitized();
        CoreTests.eq(h, wall.flags() & com.celestialascent.core.Fx2.CLOSING, sane.flags() & com.celestialascent.core.Fx2.CLOSING, "the flag survives the client's check");
        h.succeed();
    }

    /**
     * The drawn effects start and stop with their attack: the eye's gathering wall stands through its windup, the closing
     * wall replaces it on the impact and a stagger stops it; a spear cut in flight stops its lance; the tempest's downpour
     * and ring of arcs run with it and stop when its death cuts it; and once the titan is dead and gone none of its effects
     * is left.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 500, batch = "storm_fx_lifecycle", skyAccess = true)
    public static void effectsStartAndStopWithTheirAttacks(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        StormTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        BossAttack eye = boss.attack("eye_of_storm"), tempest = boss.attack("tempest");
        int t0 = START;
        h.runAfterDelay(t0, () -> {
            boss.setNoAi(false);
            boss.forceAttack(eye, p);
        });
        h.runAfterDelay(t0 + 4, () -> h.assertTrue(boss.attackFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.FUNNEL
                && !f.spec().has(com.celestialascent.core.Fx2.CLOSING)), "the wall gathers at the storm's edge in the windup"));
        h.runAfterDelay(t0 + eye.impactTick() + 8, () -> {
            h.assertTrue(boss.attackFx().stream().anyMatch(f -> f.spec().has(com.celestialascent.core.Fx2.CLOSING)), "the closing wall runs");
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p, p), (float) (0.07 * boss.effectiveMaxHealth()));
            boss.addPoise(CelestialBoss.POISE_SHARE);
        });
        h.runAfterDelay(t0 + eye.impactTick() + 10, () -> {
            h.assertTrue(boss.isStaggered(), "staggered");
            CoreTests.eq(h, List.of(), boss.attackFx(), "the stagger stopped the wall");
        });
        BossAttack spear = boss.attack("thunder_spear");
        int ts = t0 + eye.impactTick() + 10 + CelestialBoss.STAGGER_TICKS + 30;
        h.runAfterDelay(ts, () -> boss.forceAttack(spear, p));
        h.runAfterDelay(ts + spear.impactTick() + StormTitan.SPEAR_FLIGHT - StormTitan.SPEAR_REACH + 2, () -> {
            h.assertTrue(boss.runningFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.BEAM), "the lance flies");
            boss.abortAttack();
            h.assertFalse(boss.runningFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.BEAM),
                    "the cut stopped the lance (its burst will not come)");
        });
        int t1 = ts + spear.duration() + 10;
        h.runAfterDelay(t1, () -> boss.forceAttack(tempest, p));
        java.util.Set<Integer> ringArcs = new java.util.HashSet<>();
        h.onEachTick(() -> {
            long since = h.getTick() - (t1 + tempest.impactTick());
            if (since >= 0 && since <= 10) newFx(boss, ringArcs, com.celestialascent.core.Fx2.Kind.ARC);
        });
        h.runAfterDelay(t1 + tempest.impactTick() + 10, () -> {
            h.assertTrue(boss.attackFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.VOLUME), "the downpour runs");
            h.assertTrue(ringArcs.size() >= 8, "the ring of arcs runs, re-made as it spreads: " + ringArcs.size() + " arcs in 10 ticks");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE); // (a second stagger waits out its lockout)
        });
        h.runAfterDelay(t1 + tempest.impactTick() + 12, () -> {
            h.assertTrue(boss.isDeadOrDying(), "dying");
            CoreTests.eq(h, List.of(), boss.attackFx(), "the death stopped the downpour");
        });
        h.runAfterDelay(t1 + tempest.impactTick() + 14 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "dead and gone");
            CoreTests.eq(h, List.of(), boss.runningFx(), "no effect left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            CoreTests.clearWeather(h.getLevel());
            h.succeed();
        });
    }

    /**
     * From stage 2 its storm hangs over the arena, drawn (rain) without any weather cycle: it
     * starts with the stage change, reaches a player who starts watching it late at the point it has reached, comes back
     * when it is gone (a reload drops every effect), and the static fields' charged discs and arcs go with the fields at
     * a stage change.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "storm_fx_storm", skyAccess = true)
    public static void stormOverTheArenaReachesLateJoiners(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        StormTitan boss = titan(h, CENTRE_AT, 0);
        boss.setSkyCalm(true);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, List.of(), boss.stormFx(), "no storm in stage 1");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 20, () -> {
            CoreTests.eq(h, 1, boss.stormFx().size(), "rain over the arena");
            for (com.celestialascent.core.Fx2.Handle f : boss.stormFx()) h.assertTrue(f.spec().life() > com.celestialascent.boss.BossFx.LONG, "long: resent");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            List<com.celestialascent.boss.BossFx.Sent> all = boss.fxSent();
            for (com.celestialascent.core.Fx2.Handle f : boss.stormFx()) {
                boolean got = false;
                for (int i = mark; i < all.size(); i++) {
                    var m = all.get(i);
                    got |= m.player().equals(late.getUUID()) && m.payload().op() == com.celestialascent.boss.BossFxPayload.START
                            && m.payload().id() == f.id() && m.payload().elapsed() == f.age() && f.age() > 0;
                }
                h.assertTrue(got, "the late joiner gets " + f.spec().kind() + " at its age " + f.age());
            }
            h.getLevel().getServer().getPlayerList().remove(late);
            for (com.celestialascent.core.Fx2.Handle f : boss.stormFx()) f.stop(); // as if reloaded: gone
            boss.setNoAi(false);
            boss.forceAttack("static_field", p);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 50, () -> CoreTests.eq(h, 1, boss.stormFx().size(), "the storm is made again"));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 20 + boss.attack("static_field").impactTick() + 4, () -> {
            h.assertTrue(!boss.staticFields().isEmpty() && boss.staticFieldFx().size() >= boss.staticFields().size() * (1 + StormTitan.STATIC_ARCS),
                    "each field's disc and arcs drawn: " + boss.staticFieldFx().size());
            boss.setHealth(boss.getMaxHealth() * 0.3f); // stage 3: the fields go
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 20 + boss.attack("static_field").impactTick() + 7, () -> {
            CoreTests.eq(h, List.of(), boss.staticFields(), "the fields went");
            CoreTests.eq(h, List.of(), boss.staticFieldFx(), "their drawn charge went with them");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Its real stage-3 mix holds the effect budget (client.fx.FxBudget, the estimates FxPainters makes, which are true
     * upper bounds; {@link #holdsAtHigh}) with four players in the arena, its storm over it: the lightning call (a circle
     * under each of the four and seven round its target, their ground crackling, then the bolts) with a strike from the
     * sky falling on each player at its impact; the chain lightning leaping across all four; the tempest (its downpour,
     * its rings of arcs, its bolts) and the eye's closing wall (its arcs and bolts), each begun with a strike from the sky
     * warned over every player (the sky's own strikes, one per player, stop while those two run). 16 moments, seen from
     * its target's eyes; at each the mix costs no more than the budget at high, medium and low, and nothing is lowered.
     * The most it cost at each and the most effects at once (at most {@link #MIX_MAX_EFFECTS}) are logged. Its random
     * draws are seeded: the same numbers every run.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 900, batch = "storm_fx_budget", skyAccess = true)
    public static void stageThreeMixHoldsAtHigh(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer[] all = {p, Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 6.5)), Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 6.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 14.5))};
        Vec3[] spots = new Vec3[all.length];
        for (int k = 0; k < all.length; k++) spots[k] = all[k].position();
        h.onEachTick(() -> { // the four stand still and stay healthy (strikes would push and kill them)
            for (int k = 0; k < all.length; k++) {
                all[k].teleportTo(spots[k].x, spots[k].y, spots[k].z);
                all[k].setDeltaMovement(Vec3.ZERO);
                all[k].setHealth(all[k].getMaxHealth());
                all[k].clearFire();
            }
        });
        StormTitan boss = titan(h, CENTRE_AT, 1);
        boss.setSkyCalm(true); // the sky's strikes come where the test calls them, one per player
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        long[] worst = {0, 0, 0, 0};
        int[] samples = {0};
        Runnable skyOnAll = () -> {
            for (ServerPlayer q : all) boss.skyStrikeAt(q.position());
        };
        BossAttack call = boss.attack("lightning_call"), chain = boss.attack("chain_lightning"), tempest = boss.attack("tempest"),
                eye = boss.attack("eye_of_storm");
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        int tc = START + CelestialBoss.TRANSITION_TICKS + 10;
        h.runAfterDelay(tc, () -> MagmaTitanTests.seeded(boss, 13).forceAttack(call, p));
        h.runAfterDelay(tc + call.impactTick() - StormTitan.SKY_STRIKE_WARN, skyOnAll); // they fall with the call's bolts
        for (int k : new int[]{-StormTitan.CALL_CRACKLE + 2, 0, 2, 5}) {
            h.runAfterDelay(tc + call.impactTick() + k, () -> holdsAtHigh(h, boss, p.getEyePosition(), "the lightning call", worst, samples));
        }
        int tl = tc + call.duration() + 20;
        h.runAfterDelay(tl, () -> MagmaTitanTests.seeded(boss, 14).forceAttack(chain, p));
        for (int k : new int[]{1, 1 + StormTitan.CHAIN_HOP, 1 + 2 * StormTitan.CHAIN_HOP, 1 + 3 * StormTitan.CHAIN_HOP}) {
            h.runAfterDelay(tl + chain.impactTick() + k, () -> holdsAtHigh(h, boss, p.getEyePosition(), "the chain lightning", worst, samples));
        }
        int t0 = tl + chain.duration() + 20;
        h.runAfterDelay(t0, () -> {
            MagmaTitanTests.seeded(boss, 11); // each attack's random draws seeded as it starts: the same numbers every run
            skyOnAll.run(); // the sky's strikes warned over everyone as it begins
            boss.forceAttack(tempest, p);
        });
        for (int k : new int[]{20, 40, 60, 75}) h.runAfterDelay(t0 + tempest.impactTick() + k, () -> holdsAtHigh(h, boss, p.getEyePosition(), "the tempest", worst, samples));
        int t1 = t0 + tempest.duration() + 20;
        h.runAfterDelay(t1, () -> {
            skyOnAll.run();
            MagmaTitanTests.seeded(boss, 12).forceAttack(eye, p);
        });
        for (int k : new int[]{1, 12, 30, 45}) h.runAfterDelay(t1 + eye.impactTick() + k, () -> holdsAtHigh(h, boss, p.getEyePosition(), "the eye", worst, samples));
        h.runAfterDelay(t1 + eye.duration() + 4, () -> {
            CoreTests.eq(h, 16, samples[0], "moments looked at");
            h.assertTrue(worst[0] > 0, "it cost something");
            h.assertTrue(worst[3] <= MIX_MAX_EFFECTS, "at most " + MIX_MAX_EFFECTS + " effects at once: " + worst[3]);
            com.mojang.logging.LogUtils.getLogger().info("[StormFx] the Storm Titan's 4-player stage-3 mix cost at most {} at high, {} at medium, {} at low;"
                    + " at most {} effects at once", worst[0], worst[1], worst[2], worst[3]);
            done(h, boss, all);
            h.succeed();
        });
    }

    /** The most effects a boss's real mix may run at once: FxStore.MAX_PER_ENTITY less a margin of 8. */
    static final int MIX_MAX_EFFECTS = com.celestialascent.core.FxStore.MAX_PER_ENTITY - 8;

    /** The qualities a boss's real mix is checked at ({@link #holdsAtHigh}), in the order of {@code worst}'s slots. */
    static final com.celestialascent.client.fx.FxQuality[] MIX_QUALITIES = {com.celestialascent.client.fx.FxQuality.HIGH,
            com.celestialascent.client.fx.FxQuality.MEDIUM, com.celestialascent.client.fx.FxQuality.LOW};

    /**
     * The boss's effects running now, each at its distance from {@code cam} (to its box), decided as the client's budget
     * would (three ticks) at high, at medium and at low: at each, every effect must stay at that quality and whole, and the
     * whole mix must cost no more than that quality's budget (70k, 56k, 40k: not merely under the 10 % the budget lets
     * pass before it lowers), and the boss may run no more effects than a client keeps of it (FxStore.MAX_PER_ENTITY: past
     * that one is evicted). Keeps the most the mix cost at each in {@code worst} (high, medium, low) and, where it has a
     * fourth slot, the most effects it ran at once.
     */
    static void holdsAtHigh(GameTestHelper h, CelestialBoss boss, Vec3 cam, String what, long[] worst, int[] samples) {
        com.celestialascent.client.fx.FxPainters painters = new com.celestialascent.client.fx.FxPainters();
        samples[0]++;
        int running = boss.runningFx().size();
        if (worst.length > MIX_QUALITIES.length) worst[MIX_QUALITIES.length] = Math.max(worst[MIX_QUALITIES.length], running);
        h.assertTrue(running <= com.celestialascent.core.FxStore.MAX_PER_ENTITY, what + ": " + running + " effects running, over the "
                + com.celestialascent.core.FxStore.MAX_PER_ENTITY + " a client keeps of one boss");
        for (int qi = 0; qi < MIX_QUALITIES.length; qi++) {
            com.celestialascent.client.fx.FxQuality q = MIX_QUALITIES[qi];
            com.celestialascent.client.fx.FxBudget budget = new com.celestialascent.client.fx.FxBudget();
            List<com.celestialascent.client.fx.FxBudget.Item> items = new ArrayList<>();
            for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
                com.celestialascent.client.fx.FxBudget.Item it = new com.celestialascent.client.fx.FxBudget.Item(f.spec());
                AABB b = com.celestialascent.core.Fx2Shapes.bounds(f.spec());
                double dx = Math.max(0, Math.max(b.minX - cam.x, cam.x - b.maxX)), dy = Math.max(0, Math.max(b.minY - cam.y, cam.y - b.maxY)),
                        dz = Math.max(0, Math.max(b.minZ - cam.z, cam.z - b.maxZ));
                it.distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                items.add(it);
            }
            for (int t = 0; t < 3; t++) budget.decide(items, q, painters::estimate);
            worst[qi] = Math.max(worst[qi], budget.total());
            StringBuilder costs = new StringBuilder();
            for (com.celestialascent.client.fx.FxBudget.Item it : items) {
                costs.append(' ').append(it.spec.kind()).append('/').append(it.spec.material()).append('=')
                        .append(painters.estimate(it.spec, q, com.celestialascent.client.fx.FxForm.FULL));
            }
            for (com.celestialascent.client.fx.FxBudget.Item it : items) {
                h.assertTrue(it.quality() == q && !it.silhouette(), what + " at " + q + ": " + it.spec.kind() + " " + it.spec.material() + " at "
                        + it.quality() + (it.silhouette() ? " (silhouette)" : "") + ", " + items.size() + " effects cost " + budget.total()
                        + " of " + q.budget + ":" + costs);
            }
            h.assertTrue(budget.total() <= q.budget, what + " at " + q + ": " + items.size() + " effects cost " + budget.total() + ", over its "
                    + q.budget + ":" + costs);
            if (qi == 0 && budget.total() == worst[0]) {
                com.mojang.logging.LogUtils.getLogger().info("[BossFxMix] {} of {}: {} effects, {} vertices:{}", what, boss.bossId().getPath(),
                        items.size(), budget.total(), costs);
            }
        }
    }

    /**
     * The tempest's drawn ring is its hit ring (a golden check): at every radius it spreads through and every gap angle,
     * every angle the ring hits ({@link StormTitan#inTempestGap} false) lies on a drawn arc and no angle in a gap does;
     * no arc is longer than {@link StormTitan#TEMPEST_ARC_MAX} blocks.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "storm_fx_pure")
    public static void tempestArcsAreItsHitRing(GameTestHelper h) {
        for (double gap : new double[]{0, 0.7, 2.1, 3.3, 5.9}) {
            for (double r : new double[]{StormTitan.TEMPEST_START, 8, 14, StormTitan.TEMPEST_START + (StormTitan.TEMPEST_TICKS - 1) * StormTitan.TEMPEST_SPEED}) {
                List<double[]> arcs = StormTitan.tempestArcs(gap, r);
                for (double[] a : arcs) {
                    h.assertTrue((a[1] - a[0]) * r <= StormTitan.TEMPEST_ARC_MAX + 1e-9, "an arc " + (a[1] - a[0]) * r + " long at r " + r);
                }
                for (int k = 0; k < 3600; k++) {
                    double ang = Math.PI * 2 * k / 3600;
                    boolean drawn = false;
                    for (double[] a : arcs) {
                        double rel = ang - a[0];
                        rel -= Math.floor(rel / (Math.PI * 2)) * Math.PI * 2; // into [0, 2 pi)
                        drawn |= rel <= a[1] - a[0] + 1e-9;
                    }
                    boolean hits = !StormTitan.inTempestGap(gap, ang);
                    // the gap's exact edge: both sides agree to a hair (the hit's test is strict)
                    double edge = Math.min(Math.abs(Math.IEEEremainder(ang - gap, Math.PI)) - StormTitan.TEMPEST_GAP, 1);
                    if (Math.abs(edge) < 1e-6) continue;
                    CoreTests.eq(h, hits, drawn, "at " + Math.toDegrees(ang) + " degrees, gap " + gap + ", r " + r);
                }
            }
        }
        h.succeed();
    }

    /** The eye's wall's hits read the wall as it was sent ({@code handle.spec()}, seeded), the spec of the effect it runs. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "storm_fx_sent", skyAccess = true)
    public static void eyeWallHitsReadTheSpecAsSent(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        StormTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        BossAttack eye = boss.attack("eye_of_storm");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(eye, p);
        });
        h.runAfterDelay(START + eye.impactTick() + 4, () -> {
            com.celestialascent.core.Fx2.Spec s = boss.eyeWallHit();
            h.assertTrue(s != null && s.seed() != 0, "the wall's hit spec is seeded: " + s);
            h.assertTrue(boss.runningFx().stream().anyMatch(f -> f.spec().equals(s)), "the wall's hit spec is the one sent");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The tempest's ring is drawn where its hit's gaps are (the wiring: tempestRing reads tempestAngle): on every tick it
     * draws its ring, each arc it sends ends exactly on the edges {@link StormTitan#tempestArcs} gives for the gaps'
     * angle in the middle of the arcs' life ({@link StormTitan#tempestAngle} now plus 1.5 ticks' drift, so at most 3
     * degrees off the hit's gaps over that life), at the ring's radius; each set lives two ticks past the next draw.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "storm_fx_tempest_wiring", skyAccess = true)
    public static void tempestRingIsDrawnAtItsGaps(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        StormTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        boss.setSkyCalm(true);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        AiRuleTests.idle(boss);
        BossAttack tempest = boss.attack("tempest");
        double mid = StormTitan.TEMPEST_DRIFT * (StormTitan.TEMPEST_ARC_TICKS - 1) / 2.0;
        h.assertTrue(Math.toDegrees(mid) < 3.01, "the drawn gaps at most 3 degrees off the hit's: " + Math.toDegrees(mid));
        CoreTests.eq(h, StormTitan.TEMPEST_RING_EVERY + 2, StormTitan.TEMPEST_ARC_TICKS, "each set lives two ticks past the next");
        int[] rings = {0}, arcs = {0};
        List<String> off = new ArrayList<>();
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(tempest, p);
        });
        for (int d = 1; d <= 16; d++) {
            h.runAfterDelay(START + tempest.impactTick() + d, () -> {
                List<com.celestialascent.core.Fx2.Spec> sent = boss.runningFx().stream()
                        .filter(f -> f.age() == 0 && f.spec().kind() == com.celestialascent.core.Fx2.Kind.ARC).map(com.celestialascent.core.Fx2.Handle::spec).toList();
                if (sent.isEmpty()) return;
                rings[0]++;
                Vec3 c = boss.tempestCentre();
                double gap = boss.tempestAngle() + mid;
                for (com.celestialascent.core.Fx2.Spec s : sent) {
                    arcs[0]++;
                    CoreTests.eq(h, StormTitan.TEMPEST_ARC_TICKS, s.ticks(), "an arc's life");
                    double r = Math.hypot(s.from().x - c.x, s.from().z - c.z);
                    List<double[]> want = StormTitan.tempestArcs(gap, r);
                    for (Vec3 end : new Vec3[]{s.from(), s.to()}) {
                        double a = Math.atan2(end.z - c.z, end.x - c.x);
                        boolean on = false;
                        for (double[] w : want) {
                            for (double e : w) on |= Math.abs(Math.IEEEremainder(a - e, Math.PI * 2)) < 2e-3;
                        }
                        if (!on) off.add(String.format("arc end at %.4f rad, r %.2f, gaps at %.4f", a, r, gap));
                    }
                }
            });
        }
        h.runAfterDelay(START + tempest.impactTick() + 18, () -> {
            h.assertTrue(rings[0] >= 6, "rings drawn: " + rings[0]);
            h.assertTrue(arcs[0] >= rings[0] * 4, "arcs drawn: " + arcs[0]);
            CoreTests.eq(h, List.of(), off, "every arc ends on a gap's edge as tempestArcs gives it for tempestAngle");
            done(h, boss, p);
            h.succeed();
        });
    }
}
