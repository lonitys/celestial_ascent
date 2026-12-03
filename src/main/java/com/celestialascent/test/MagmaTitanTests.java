package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.MagmaBrood;
import com.celestialascent.titans.MagmaHotFloor;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
 * The Magma Titan on the 2.0 framework: every attack runs to its end on a real titan and lands on a survival player in
 * its zone, holding still through its recovery; the combo; every designed hit lands (meteor volleys, the breath, the
 * pools, the rain); the charge and its crack line (never onto lava); the fire geyser on fliers (nobody under them hurt);
 * the obsidian shell (half the health lost, broken it staggers, it crumbles with its time, it survives a reload); the
 * geysers; the cataclysm's two sets; the persisting moves outlive their target; the stage-2 cracks and the stage-3 lava
 * streams (no burn during the scene, saved over a reload); the fallback without arena edits; its magma burning on the
 * burn clock instead of as a hot floor, and every burn at once under the cap (B1); the heat; the hiding answer;
 * the Magma Brood; and a real fight whose arena is restored and in which nothing was set alight.
 *
 * <p>As in {@link StormTitanTests}: the titan stands in the test floor (stone at y 1) or on it (y 2, without AI until
 * the forced attack); players stand on it at y 2; each titan's only target is its test's player; attacks start at
 * {@link #START}, once survival test players can be hurt. Test players have no physics: a throw is read from the
 * velocity, and a "standing" player's velocity is cleared each tick (they keep knockback velocity for ever).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class MagmaTitanTests {
    private MagmaTitanTests() {}

    private static final String ATTACKS = "magma_attacks", MECHANICS = "magma_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11), TITAN_ON = new BlockPos(8, 2, 11);
    private static final BlockPos CENTRE_AT = new BlockPos(8, 1, 8), CENTRE_ON = new BlockPos(8, 2, 8);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);

    /** The damage of a boss hit as a player takes it: the hit times the boss damage multiplier (no armour on test players). */
    private static float scaled(float damage) {
        return (float) (damage * ModConfig.BOSS_DAMAGE_MULT.get());
    }

    // ------------------------------------------------------------------ helpers

    /** A Magma Titan in {@code phase} (loaded so, without a stage change: no cracks, no streams, no minions), no intro. */
    static MagmaTitan titan(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        MagmaTitan boss = Titans.MAGMA_TITAN.get().create(h.getLevel());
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

    /**
     * Each hit the boss landed on a standing {@code p}, as [test tick, health lost], from {@code from} on; the player is
     * healed each tick and its velocity cleared (a throw would leave it moving for ever: test players have no physics).
     */
    private static List<float[]> hitLog(GameTestHelper h, CelestialBoss boss, ServerPlayer p, int from) {
        List<float[]> hits = new ArrayList<>();
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (h.getTick() >= from && lost > 0 && src != null && src.getEntity() == boss) hits.add(new float[]{h.getTick(), lost});
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
        });
        return hits;
    }

    private static String describe(List<float[]> hits) {
        return hits.stream().map(a -> (int) a[0] + ":" + a[1]).toList().toString();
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

    private static void discardMinionsAsTheyCome(GameTestHelper h, CelestialBoss boss) {
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard(); // they would bite the player (its damage cooldown)
        });
    }

    /** Keeps the titan where it stands (sunk in the floor it may blink off it: the anti-cheese rule, the hiding rule). */
    private static void holdInPlace(GameTestHelper h, java.util.function.Supplier<? extends CelestialBoss> boss) {
        Vec3[] stand = {null};
        h.onEachTick(() -> {
            CelestialBoss b = boss.get();
            if (b == null || !b.isAlive()) return;
            if (stand[0] == null) stand[0] = b.position();
            else if (b.position().distanceToSqr(stand[0]) > 1e-4) b.teleportTo(stand[0].x, stand[0].y, stand[0].z);
        });
    }

    /** The middle of a line zone (on its centre line). */
    private static Vec3 middle(Telegraph line) {
        return along(line, line.length() / 2);
    }

    /** The point {@code d} blocks along a line zone's centre line from its start. */
    private static Vec3 along(Telegraph line, double d) {
        double a = Math.toRadians(line.yaw());
        return line.origin().add(new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(d));
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a titan in {@code phase} standing at {@code titanOn} (without AI until then), its target at
     * {@code playerAt}, and runs it to its end: the titan is alive, a damaging attack has hurt the player, and through
     * its whole RECOVERY the titan held still, kept the attack and dealt no ultimate damage. {@code atStart} runs right
     * after the force; the check comes {@code settle} ticks after the attack's end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt, boolean flying,
                                   boolean damages, BiConsumer<MagmaTitan, ServerPlayer> atStart, BiConsumer<MagmaTitan, ServerPlayer> after,
                                   int settle) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        MagmaTitan boss = titan(h, titanOn, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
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
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    private static void attackRuns(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt) {
        attackRuns(h, id, phase, titanOn, playerAt, false, true, null, null, 0);
    }

    // The wide moves (meteor at every player within 32, the pools within 20, the geysers within 24, the rain within 14,
    // the fist's crack line past the floor, the cataclysm's fissures) reach the players of the tests beside them, whose
    // damage cooldown would then swallow their own attack's hit: each runs in a batch of its own.
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_attacks_meteor", skyAccess = true)
    public static void meteorRuns(GameTestHelper h) {
        attackRuns(h, "meteor", 0, TITAN_ON, MID);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void eruptionRuns(GameTestHelper h) {
        attackRuns(h, "eruption", 0, TITAN_ON, NEAR);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void flameBreathRuns(GameTestHelper h) {
        attackRuns(h, "flame_breath", 0, TITAN_ON, MID);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_attacks_fist")
    public static void magmaFistRuns(GameTestHelper h) {
        attackRuns(h, "magma_fist", 0, new BlockPos(8, 2, 14), FAR);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void fireGeyserRuns(GameTestHelper h) {
        attackRuns(h, "fire_geyser", 0, TITAN_ON, new Vec3(8.5, 10, 4.5), true, true, null, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the geyser grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        }, 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_attacks_pool")
    public static void lavaPoolRuns(GameTestHelper h) {
        // The pool burns on the burn clock: its first burn comes within BURN_EVERY ticks of the impact.
        attackRuns(h, "lava_pool", 1, TITAN_ON, MID, false, true, null,
                (b, p) -> h.assertTrue(!b.pools().isEmpty(), "the pool still burns after the attack"), MagmaTitan.BURN_EVERY);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void obsidianShellRuns(GameTestHelper h) {
        attackRuns(h, "obsidian_shell", 1, TITAN_ON, MID, false, false, null, (b, p) -> {
            h.assertTrue(b.shellHolds(), "the shell holds");
            CoreTests.eq(h, MagmaTitan.SHELL_PLATES, b.shellPlates(), "its plates stand");
            h.assertTrue(Math.abs(b.shellHealth() - b.getMaxHealth() * MagmaTitan.SHELL_SHARE) < 0.01, "the shell's health, " + b.shellHealth());
        }, 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_attacks_geysers")
    public static void lavaGeysersRuns(GameTestHelper h) {
        attackRuns(h, "lava_geysers", 1, TITAN_ON, MID);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_attacks_cataclysm")
    public static void cataclysmRuns(GameTestHelper h) {
        // The player on the first set's first fissure, 8 blocks out.
        attackRuns(h, "cataclysm", 2, CENTRE_ON, NEAR, false, true, (b, p) -> placeOnFissure(b, p, b.fissureAngle(), 8),
                (b, p) -> h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the titan"), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_attacks_rain")
    public static void moltenRainRuns(GameTestHelper h) {
        attackRuns(h, "molten_rain", 2, CENTRE_ON, new Vec3(8.5, 2, 2.5));
    }

    private static void placeOnFissure(MagmaTitan b, ServerPlayer p, double angle, double r) {
        p.teleportTo(b.getX() + Math.cos(angle) * r, b.getY(), b.getZ() + Math.sin(angle) * r);
        p.setDeltaMovement(Vec3.ZERO);
    }

    /** Every attack of the titan has a test above (a new attack without one fails here); the moveset, flags and stages. */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        MagmaTitan boss = Titans.MAGMA_TITAN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("cataclysm", "eruption", "fire_geyser", "flame_breath", "lava_geysers", "lava_pool", "magma_fist", "meteor",
                "molten_rain", "obsidian_shell"), ids, "the Magma Titan's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String s1 : List.of("meteor", "eruption", "flame_breath", "magma_fist", "fire_geyser")) {
            h.assertTrue(boss.attack(s1).allowedIn(0), s1 + ": from stage 1");
        }
        for (String s2 : List.of("lava_pool", "obsidian_shell", "lava_geysers")) {
            h.assertTrue(!boss.attack(s2).allowedIn(0) && boss.attack(s2).allowedIn(1), s2 + ": from stage 2");
        }
        for (String s3 : List.of("cataclysm", "molten_rain")) {
            h.assertTrue(!boss.attack(s3).allowedIn(1) && boss.attack(s3).allowedIn(2), s3 + ": stage 3");
        }
        h.assertTrue(boss.attack("magma_fist").isGapCloser(), "magma_fist is the gap closer");
        h.assertTrue(boss.attack("fire_geyser").isAntiAir(), "fire_geyser is the anti-air move");
        h.assertTrue(boss.attack("cataclysm").isUltimate(), "cataclysm is the ultimate");
        for (String p : List.of("meteor", "lava_pool", "lava_geysers", "cataclysm", "molten_rain")) {
            h.assertTrue(boss.attack(p).isPersistent(), p + " persists (a channelled area move)");
        }
        for (String p : List.of("eruption", "flame_breath", "magma_fist", "fire_geyser", "obsidian_shell")) {
            h.assertFalse(boss.attack(p).isPersistent(), p + " ends with its target");
        }
        CoreTests.eq(h, Titans.MAGMA_BROOD.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo

    /** magma_surge runs its chain from stage 2: magma_fist, eruption, lava_geysers, and the player is hurt on the way. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "magma_combo")
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, new BlockPos(8, 2, 14), 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        float[] beforeGeysers = {-1};
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
            if (now.id.equals("lava_geysers")) beforeGeysers[0] = dealt[0];
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceCombo("magma_surge", p);
        });
        int length = boss.attack("magma_fist").duration() + boss.attack("eruption").duration() + boss.attack("lava_geysers").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("magma_fist", "eruption", "lava_geysers"), order, "the chain");
            h.assertTrue(beforeGeysers[0] > 0, "the fist or the eruption hurt the player before the geysers, " + beforeGeysers[0]);
            h.assertTrue(dealt[0] > beforeGeysers[0], "the geysers hurt the player too, " + dealt[0]);
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("lava_geysers")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ every designed hit lands (trap 1)

    /** Runs one attack at {@code p} (the titan without AI until then) and hands its hits on the standing player to {@code check}. */
    private static void hitsOf(GameTestHelper h, String id, int phase, BlockPos titanOn, ServerPlayer p, BiConsumer<MagmaTitan, List<float[]>> check) {
        MagmaTitan boss = titan(h, titanOn, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        List<float[]> hits = hitLog(h, boss, p, START);
        BossAttack a = boss.attack(id);
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            check.accept(boss, hits);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Each meteor volley lands on a player standing still: three hits of its full damage, 12 ticks apart. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_meteor_volleys", skyAccess = true)
    public static void meteorEveryVolleyLands(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        hitsOf(h, "meteor", 0, TITAN_ON, p, (b, hits) -> {
            CoreTests.eq(h, MagmaTitan.METEOR_VOLLEYS, hits.size(), "volleys that hit: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.METEOR_DAMAGE)) < 0.01, "a meteor's full damage: " + describe(hits));
        });
    }

    /** Every hit of the breath lands on a player standing in its cone; a player behind the titan is not touched. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void flameBreathEveryHitLands(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer behind = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 14.5));
        hitsOf(h, "flame_breath", 0, TITAN_ON, p, (b, hits) -> {
            CoreTests.eq(h, MagmaTitan.BREATH_HITS, hits.size(), "breath hits: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.BREATH_DAMAGE)) < 0.01, "the breath's full damage");
            h.assertTrue(behind.getHealth() >= behind.getMaxHealth(), "the player behind the titan is unhurt");
            h.getLevel().getServer().getPlayerList().remove(behind);
        });
    }

    /**
     * Every pulse of a lava pool lands on a player standing in it ({@link MagmaTitan#POOL_PULSES} burns on the burn
     * clock, then the pool is gone), and the pool outlives its attack cut short.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_pool_pulses")
    public static void lavaPoolEveryPulseLandsAndOutlivesItsAttack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<float[]> hits = hitLog(h, boss, p, START);
        BossAttack a = boss.attack("lava_pool");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.impactTick() + 3, () -> {
            CoreTests.eq(h, 1, boss.pools().size(), "the pool under the player");
            boss.abortAttack(); // cut short after its impact: the pool stays
        });
        h.runAfterDelay(START + a.impactTick() + 4 + MagmaTitan.POOL_TICKS, () -> {
            CoreTests.eq(h, MagmaTitan.POOL_PULSES, hits.size(), "pool pulses that hit: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.cappedBurn(MagmaTitan.POOL_DAMAGE))) < 0.01, "a pulse's full damage");
            for (int k = 1; k < hits.size(); k++) CoreTests.eq(h, (float) MagmaTitan.BURN_EVERY, hits.get(k)[0] - hits.get(k - 1)[0], "pulses on the burn clock: " + describe(hits));
            CoreTests.eq(h, List.of(), boss.pools(), "the pool is gone after its last burn");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * One clock for every burn: a player standing in a lava stream, in the heat round the titan and in a lava pool takes
     * ONE hit a pulse, the sum of the three ({@link MagmaTitan#STREAM_DAMAGE} + {@link MagmaTitan#AURA_DAMAGE} +
     * {@link MagmaTitan#POOL_DAMAGE}), cut to {@link MagmaTitan#BURN_CAP}, every {@link MagmaTitan#BURN_EVERY} ticks, and
     * loses none of it (separate clocks fell inside each other's damage cooldown); before and after the pool, the stream
     * and the heat alone. The stream is loaded with the titan (no stage change). In a batch of its own (the pool goes
     * under every player within 20).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "magma_burn_clock")
    public static void burnsShareOneClock(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5)); // 3 from the titan: in its heat
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        MagmaTitan boss = Titans.MAGMA_TITAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", 2);
        tag.putBoolean("IntroDone", true);
        net.minecraft.nbt.ListTag streams = new net.minecraft.nbt.ListTag(), pts = new net.minecraft.nbt.ListTag();
        for (Vec3 q : List.of(h.absoluteVec(new Vec3(3.5, 2, 5.5)), h.absoluteVec(new Vec3(13.5, 2, 5.5)))) {
            pts.add(net.minecraft.nbt.DoubleTag.valueOf(q.x));
            pts.add(net.minecraft.nbt.DoubleTag.valueOf(q.y));
            pts.add(net.minecraft.nbt.DoubleTag.valueOf(q.z));
        }
        streams.add(pts);
        tag.put("Streams", streams); // a stream through the player's spot
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(CENTRE_AT));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        holdInPlace(h, () -> boss);
        List<float[]> hits = hitLog(h, boss, p, START);
        BossAttack a = boss.attack("lava_pool");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        float all = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE + MagmaTitan.POOL_DAMAGE));
        float bare = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE));
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.POOL_TICKS + 2 * MagmaTitan.BURN_EVERY + 4, () -> {
            int summed = 0;
            for (float[] hit : hits) {
                if (Math.abs(hit[1] - all) < 0.01) summed++;
                else h.assertTrue(Math.abs(hit[1] - bare) < 0.01, "every hit is a whole pulse (" + all + " in the pool, " + bare + " out of it): " + describe(hits));
            }
            CoreTests.eq(h, MagmaTitan.POOL_PULSES, summed, "pulses with the pool's burn summed in: " + describe(hits));
            h.assertTrue(hits.size() >= MagmaTitan.POOL_PULSES + 2, "the stream and the heat burned before and after the pool: " + describe(hits));
            for (int k = 1; k < hits.size(); k++) {
                CoreTests.eq(h, (float) MagmaTitan.BURN_EVERY, hits.get(k)[0] - hits.get(k - 1)[0], "one hit every pulse, none lost: " + describe(hits));
            }
            CoreTests.eq(h, List.of(), boss.pools(), "the pool is gone after its last burn");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Its own magma burns on the burn clock, not as vanilla's hot floor (B1 Task 24): on one of its crack edits a player
     * is refused vanilla's {@code hot_floor} damage ({@code MagmaBlock.stepOn}, called as vanilla calls it) and takes
     * {@link MagmaTitan#CRACK_FALLBACK_DAMAGE} on every pulse instead. Natural magma keeps vanilla's hot floor, and the
     * clock does not burn there. Vanilla's ways across stay: a sneaking player, one with Frost Walker, one with Fire
     * Resistance, one in the Ascendant set (it refuses fire) and one not on the ground over a crack take nothing. A
     * stage-2 titan (no heat, no streams), no gear scaling (the Ascendant set would raise its damage). In a batch of its
     * own (seven players, arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_hot_floor")
    public static void itsMagmaBurnsOnTheClockNotAsAHotFloor(GameTestHelper h) {
        BlockPos onCrack = new BlockPos(2, 1, 2), sneakCell = new BlockPos(2, 1, 14), frostCell = new BlockPos(14, 1, 2),
                airCell = new BlockPos(14, 1, 14), naturalCell = new BlockPos(8, 1, 2), fireCell = new BlockPos(2, 1, 8),
                ascendantCell = new BlockPos(14, 1, 8);
        // Off their cells while the cracks are laid: a crack is never placed under a creature.
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 4.5));
        ServerPlayer sneaking = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 12.5));
        ServerPlayer frost = Bosses2Tests.survivalPlayer(h, new Vec3(11.5, 2, 4.5));
        ServerPlayer air = Bosses2Tests.survivalPlayer(h, new Vec3(11.5, 2, 12.5));
        ServerPlayer natural = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer fireResistant = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 8.5));
        ServerPlayer ascendant = Bosses2Tests.survivalPlayer(h, new Vec3(11.5, 2, 8.5));
        fireResistant.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60));
        ascendant.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Abyss.ASC_HELMET.get()));
        ascendant.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Abyss.ASC_CHESTPLATE.get()));
        ascendant.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Abyss.ASC_LEGGINGS.get()));
        ascendant.setItemSlot(EquipmentSlot.FEET, new ItemStack(Abyss.ASC_BOOTS.get()));
        ItemStack boots = new ItemStack(Items.LEATHER_BOOTS);
        boots.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FROST_WALKER), 2);
        frost.setItemSlot(EquipmentSlot.FEET, boots);
        sneaking.setShiftKeyDown(true);
        MagmaTitan boss = titan(h, CENTRE_AT, 1);
        boss.retune(boss.tuning().withGearScaling(0));
        target(h, boss, p);
        AiRuleTests.idle(boss);
        holdInPlace(h, () -> boss);
        h.setBlock(naturalCell, Blocks.MAGMA_BLOCK);
        List<float[]> hits = hitLog(h, boss, p, START), sneakHits = hitLog(h, boss, sneaking, START),
                frostHits = hitLog(h, boss, frost, START), airHits = hitLog(h, boss, air, START),
                naturalHits = hitLog(h, boss, natural, START), fireHits = hitLog(h, boss, fireResistant, START),
                ascendantHits = hitLog(h, boss, ascendant, START);
        h.runAfterDelay(3, () -> {
            for (BlockPos c : List.of(onCrack, sneakCell, frostCell, airCell, fireCell, ascendantCell)) {
                CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(h.absoluteVec(Vec3.atBottomCenterOf(c.above())), MagmaTitan.CRACKS,
                        ArenaEditData.FOREVER), "a crack at " + c);
            }
            Map<ServerPlayer, BlockPos> cells = Map.of(p, onCrack, sneaking, sneakCell, frost, frostCell, air, airCell, natural, naturalCell,
                    fireResistant, fireCell, ascendant, ascendantCell);
            cells.forEach((q, c) -> {
                Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(c.above()));
                q.teleportTo(at.x, at.y, at.z);
            });
        });
        h.onEachTick(() -> {
            for (ServerPlayer q : List.of(p, sneaking, frost, natural, fireResistant, ascendant)) q.setOnGround(true);
            air.setOnGround(false); // over its crack, not on the ground (a jump)
        });
        boolean[] floorChecked = {false};
        h.onEachTick(() -> {
            // Once p's damage cooldown would let a hot floor's 1 through (a pulse's burn may have just landed).
            if (floorChecked[0] || h.getTick() < START || p.invulnerableTime > 10) return;
            floorChecked[0] = true;
            ServerLevel level = h.getLevel();
            DamageSource hot = level.damageSources().hotFloor();
            h.assertTrue(p.isInvulnerableTo(hot), "no hot floor on its crack");
            h.assertFalse(natural.isInvulnerableTo(hot), "natural magma's hot floor");
            float pBefore = p.getHealth(), naturalBefore = natural.getHealth();
            BlockPos pAt = h.absolutePos(onCrack), naturalAt = h.absolutePos(naturalCell);
            level.getBlockState(pAt).getBlock().stepOn(level, pAt, level.getBlockState(pAt), p);
            level.getBlockState(naturalAt).getBlock().stepOn(level, naturalAt, level.getBlockState(naturalAt), natural);
            CoreTests.eq(h, pBefore, p.getHealth(), "vanilla's stepOn on its crack hurts nothing");
            CoreTests.eq(h, naturalBefore - 1, natural.getHealth(), "vanilla's stepOn on natural magma: 1");
        });
        h.runAfterDelay(START + 3 * MagmaTitan.BURN_EVERY + 5, () -> {
            h.assertTrue(floorChecked[0], "the hot floor was checked");
            float crack = scaled(MagmaTitan.cappedBurn(MagmaTitan.CRACK_FALLBACK_DAMAGE));
            h.assertTrue(hits.size() >= 3, "its crack burned the player on the clock: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - crack) < 0.01, "every hit a crack's burn (" + crack + "): " + describe(hits));
            for (int k = 1; k < hits.size(); k++) {
                CoreTests.eq(h, (float) MagmaTitan.BURN_EVERY, hits.get(k)[0] - hits.get(k - 1)[0], "one burn a pulse: " + describe(hits));
            }
            CoreTests.eq(h, 0, sneakHits.size(), "a sneaking player crosses its magma: " + describe(sneakHits));
            CoreTests.eq(h, 0, frostHits.size(), "Frost Walker crosses its magma: " + describe(frostHits));
            CoreTests.eq(h, 0, airHits.size(), "a player not on the ground: " + describe(airHits));
            CoreTests.eq(h, 0, naturalHits.size(), "the clock does not burn natural magma: " + describe(naturalHits));
            CoreTests.eq(h, 0, fireHits.size(), "Fire Resistance crosses its magma: " + describe(fireHits));
            CoreTests.eq(h, 0, ascendantHits.size(), "the Ascendant set crosses its magma: " + describe(ascendantHits));
            done(h, boss, p, sneaking, frost, air, natural, fireResistant, ascendant);
            h.getLevel().setBlock(h.absolutePos(naturalCell), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            CoreTests.eq(h, 0, boss.arena().count(), "its cracks restored");
            h.succeed();
        });
    }

    /**
     * Its magma burns whoever stepped on it since the last pulse (B1 Task 24 review: a sprinter crossing a crack line, a
     * jumper touching down between two pulses). Vanilla's {@code MagmaBlock.stepOn} is called on its crack for a player
     * 5 ticks after a pulse, and for another on a pulse's own game time (after the level's tick, as a player's movement
     * comes); both stand on the stone beside it at the next pulse. Each takes one crack burn on that next pulse and
     * nothing on the one after (the step is used up). A sneaking player's {@code stepOn} keeps no step, and it is not
     * burned. A stage-2 titan (no heat). In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_steps")
    public static void aStepBetweenPulsesBurnsOnTheNextPulseOnly(GameTestHelper h) {
        BlockPos[] cracks = {new BlockPos(2, 1, 2), new BlockPos(2, 1, 8)};
        Vec3[] beside = {new Vec3(4.5, 2, 2.5), new Vec3(4.5, 2, 8.5)}; // the stone two blocks off each crack
        int[] offset = {5, 0}; // game time after a pulse of each player's step
        BlockPos sneakCell = new BlockPos(2, 1, 14);
        ServerPlayer[] steppers = {Bosses2Tests.survivalPlayer(h, beside[0]), Bosses2Tests.survivalPlayer(h, beside[1])};
        ServerPlayer sneaking = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 14.5));
        sneaking.setShiftKeyDown(true);
        MagmaTitan boss = titan(h, CENTRE_AT, 1);
        target(h, boss, steppers[0]);
        AiRuleTests.idle(boss);
        holdInPlace(h, () -> boss);
        List<List<float[]>> hits = List.of(hitLog(h, boss, steppers[0], START), hitLog(h, boss, steppers[1], START));
        List<float[]> sneakHits = hitLog(h, boss, sneaking, START);
        h.runAfterDelay(3, () -> {
            for (BlockPos c : List.of(cracks[0], cracks[1], sneakCell)) {
                CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(h.absoluteVec(Vec3.atBottomCenterOf(c.above())), MagmaTitan.CRACKS,
                        ArenaEditData.FOREVER), "a crack at " + c);
            }
            Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(sneakCell.above()));
            sneaking.teleportTo(at.x, at.y, at.z);
        });
        h.onEachTick(() -> {
            for (ServerPlayer q : steppers) q.setOnGround(true);
            sneaking.setOnGround(true);
        });
        int[] steppedAt = {-1, -1};
        h.onEachTick(() -> {
            if (h.getTick() < START) return;
            ServerLevel level = h.getLevel();
            for (int i = 0; i < 2; i++) {
                if (steppedAt[i] >= 0 || Math.floorMod(level.getGameTime(), (long) MagmaTitan.BURN_EVERY) != offset[i]) continue;
                steppedAt[i] = (int) h.getTick();
                ServerPlayer q = steppers[i];
                BlockPos crack = h.absolutePos(cracks[i]);
                Vec3 on = h.absoluteVec(Vec3.atBottomCenterOf(cracks[i].above())), off = h.absoluteVec(beside[i]);
                q.teleportTo(on.x, on.y, on.z);
                q.setOnGround(true); // finds its supporting block (the crack), as a real move would
                float before = q.getHealth();
                level.getBlockState(crack).getBlock().stepOn(level, crack, level.getBlockState(crack), q);
                CoreTests.eq(h, before, q.getHealth(), "vanilla's stepOn on its crack is refused");
                h.assertTrue(MagmaHotFloor.lastStep(q) != null, "the step is kept");
                q.teleportTo(off.x, off.y, off.z); // off its magma again before the next pulse
                q.setOnGround(true);
                if (i == 0) {
                    BlockPos at = h.absolutePos(sneakCell);
                    level.getBlockState(at).getBlock().stepOn(level, at, level.getBlockState(at), sneaking);
                    CoreTests.eq(h, null, MagmaHotFloor.lastStep(sneaking), "a sneaking player's stepOn keeps no step");
                }
            }
        });
        h.runAfterDelay(START + 3 * MagmaTitan.BURN_EVERY + 5, () -> {
            float crack = scaled(MagmaTitan.cappedBurn(MagmaTitan.CRACK_FALLBACK_DAMAGE));
            for (int i = 0; i < 2; i++) {
                h.assertTrue(steppedAt[i] >= 0, "player " + i + " stepped");
                List<float[]> got = hits.get(i);
                int pulse = steppedAt[i] + MagmaTitan.BURN_EVERY - offset[i];
                CoreTests.eq(h, 1, got.size(), "player " + i + ": one crack burn for its step, none after: " + describe(got));
                CoreTests.eq(h, (float) pulse, got.get(0)[0], "player " + i + ": on the next pulse: " + describe(got));
                h.assertTrue(Math.abs(got.get(0)[1] - crack) < 0.01, "player " + i + ": a crack's burn (" + crack + "): " + describe(got));
                CoreTests.eq(h, null, MagmaHotFloor.lastStep(steppers[i]), "player " + i + ": the step used up");
            }
            CoreTests.eq(h, 0, sneakHits.size(), "the sneaking player: " + describe(sneakHits));
            done(h, boss, steppers[0], steppers[1], sneaking);
            CoreTests.eq(h, 0, boss.arena().count(), "its cracks restored");
            h.succeed();
        });
    }

    /**
     * Each titan's magma burns on its own clock only, and mobs too: a pig (physics, no goals) on a stream-ground edit
     * ({@link MagmaTitan#STREAMS}) of titan A is refused vanilla's hot floor (its own physics steps on the magma: steps
     * are kept) and takes A's crack burn alone, nothing else; a player on titan B's crack is refused the hot floor too (any
     * Magma Titan's magma) and is burned by B, never by A. Two stage-2 titans (no heat). In a batch of its own (two
     * titans, arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_floor_owner")
    public static void eachTitansMagmaBurnsOnItsOwnClockMobsToo(GameTestHelper h) {
        BlockPos pigCell = new BlockPos(13, 1, 13), playerCell = new BlockPos(2, 1, 2);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 2.5)); // off its cell while it cracks
        MagmaTitan a = titan(h, new BlockPos(11, 1, 5), 1), b = titan(h, new BlockPos(5, 1, 11), 1);
        for (MagmaTitan t : List.of(a, b)) {
            target(h, t, p);
            AiRuleTests.idle(t);
            holdInPlace(h, () -> t);
        }
        Pig[] pig = {null};
        h.runAfterDelay(3, () -> {
            Vec3 pigAt = h.absoluteVec(Vec3.atBottomCenterOf(pigCell.above())), pAt = h.absoluteVec(Vec3.atBottomCenterOf(playerCell.above()));
            CoreTests.eq(h, MagmaTitan.Crack.CHANGED, a.crack(pigAt, MagmaTitan.STREAMS, ArenaEditData.FOREVER), "A's stream ground");
            CoreTests.eq(h, MagmaTitan.Crack.CHANGED, b.crack(pAt, MagmaTitan.CRACKS, ArenaEditData.FOREVER), "B's crack");
            pig[0] = h.spawnWithNoFreeWill(EntityType.PIG, pigCell.above());
            p.teleportTo(pAt.x, pAt.y, pAt.z);
        });
        List<float[]> pigHits = new ArrayList<>(), byA = new ArrayList<>(), byB = new ArrayList<>();
        List<String> pigOther = new ArrayList<>();
        boolean[] pigStepped = {false};
        h.onEachTick(() -> {
            p.setOnGround(true);
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (h.getTick() >= START && lost > 0 && src != null) {
                if (src.getEntity() == a) byA.add(new float[]{h.getTick(), lost});
                else if (src.getEntity() == b) byB.add(new float[]{h.getTick(), lost});
            }
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
            Pig q = pig[0];
            if (q == null) return;
            if (MagmaHotFloor.lastStep(q) != null) pigStepped[0] = true;
            float pigLost = q.getMaxHealth() - q.getHealth();
            DamageSource pigSrc = q.getLastDamageSource();
            if (pigLost > 0) {
                if (pigSrc != null && pigSrc.getEntity() == a) pigHits.add(new float[]{h.getTick(), pigLost});
                else pigOther.add(h.getTick() + ":" + pigLost + ":" + pigSrc);
                q.setHealth(q.getMaxHealth());
            }
        });
        h.runAfterDelay(START + 3 * MagmaTitan.BURN_EVERY + 5, () -> {
            float crack = scaled(MagmaTitan.cappedBurn(MagmaTitan.CRACK_FALLBACK_DAMAGE));
            h.assertTrue(pigStepped[0], "the pig's own steps on A's magma were refused the hot floor and kept");
            h.assertTrue(pig[0].onGround(), "the pig stands (physics)");
            CoreTests.eq(h, List.of(), pigOther, "the pig took nothing but A's clock (no hot floor)");
            h.assertTrue(pigHits.size() >= 3, "A's stream ground burned the pig on the clock: " + describe(pigHits));
            for (float[] hit : pigHits) h.assertTrue(Math.abs(hit[1] - crack) < 0.01, "a crack's burn (" + crack + "): " + describe(pigHits));
            for (int k = 1; k < pigHits.size(); k++) {
                CoreTests.eq(h, (float) MagmaTitan.BURN_EVERY, pigHits.get(k)[0] - pigHits.get(k - 1)[0], "one burn a pulse: " + describe(pigHits));
            }
            h.assertTrue(p.isInvulnerableTo(h.getLevel().damageSources().hotFloor()), "no hot floor on B's crack");
            CoreTests.eq(h, 0, byA.size(), "A never burns the player on B's magma: " + describe(byA));
            h.assertTrue(byB.size() >= 3, "B burns it: " + describe(byB));
            for (float[] hit : byB) h.assertTrue(Math.abs(hit[1] - crack) < 0.01, "B's crack burn (" + crack + "): " + describe(byB));
            done(h, a, p);
            done(h, b);
            pig[0].discard();
            CoreTests.eq(h, 0, a.arena().count() + b.arena().count(), "their magma restored");
            h.succeed();
        });
    }

    /**
     * Fire Resistance escapes only its magma's burn (vanilla's hot floor moved onto the clock), not its other burns (a
     * boss hazard, no fire): on its crack in a lava stream, out of its heat, a player with Fire Resistance takes the
     * stream's {@link MagmaTitan#STREAM_DAMAGE} alone on every pulse, a player without it the stream and the crack's
     * {@link MagmaTitan#CRACK_FALLBACK_DAMAGE}. In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fire_escape")
    public static void fireResistanceEscapesItsMagmaNotItsStream(GameTestHelper h) {
        BlockPos fireCell = new BlockPos(5, 1, 2), plainCell = new BlockPos(11, 1, 2); // 6 from the titan: out of its heat
        // Off their cells while the cracks are laid: a crack is never placed under a creature.
        ServerPlayer fireResistant = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 6.5));
        ServerPlayer plain = Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 6.5));
        fireResistant.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 60));
        MagmaTitan boss = withStream(h, fireResistant, new Vec3(3.5, 2, 2.5), new Vec3(13.5, 2, 2.5));
        List<float[]> fireHits = hitLog(h, boss, fireResistant, START), plainHits = hitLog(h, boss, plain, START);
        h.runAfterDelay(3, () -> {
            for (var e : Map.of(fireResistant, fireCell, plain, plainCell).entrySet()) {
                Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(e.getValue().above()));
                CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(at, MagmaTitan.CRACKS, ArenaEditData.FOREVER), "a crack at " + e.getValue());
                e.getKey().teleportTo(at.x, at.y, at.z);
            }
        });
        h.onEachTick(() -> {
            fireResistant.setOnGround(true);
            plain.setOnGround(true);
        });
        h.runAfterDelay(START + 3 * MagmaTitan.BURN_EVERY + 5, () -> {
            float stream = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE));
            float both = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE + MagmaTitan.CRACK_FALLBACK_DAMAGE));
            h.assertTrue(fireHits.size() >= 3, "the stream burned the Fire Resistance player: " + describe(fireHits));
            for (float[] hit : fireHits) h.assertTrue(Math.abs(hit[1] - stream) < 0.01, "the stream alone (" + stream + "): " + describe(fireHits));
            h.assertTrue(plainHits.size() >= 3, "the stream and the crack burned the other player: " + describe(plainHits));
            for (float[] hit : plainHits) h.assertTrue(Math.abs(hit[1] - both) < 0.01, "the stream and the crack (" + both + "): " + describe(plainHits));
            done(h, boss, fireResistant, plain);
            CoreTests.eq(h, 0, boss.arena().count(), "its cracks restored");
            h.succeed();
        });
    }

    /**
     * Every burn at once stays under {@link MagmaTitan#BURN_CAP} (B1 Task 24, rule R3): a player standing on its crack,
     * in a lava stream, in its heat and in a lava pool takes ONE hit a pulse, the sum of the four
     * ({@link MagmaTitan#STREAM_DAMAGE} + {@link MagmaTitan#AURA_DAMAGE} + {@link MagmaTitan#POOL_DAMAGE} +
     * {@link MagmaTitan#CRACK_FALLBACK_DAMAGE}, 11) cut to the cap; before and after the pool the other three, cut alike.
     * In a batch of its own (the pool goes under every player within 20; arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "magma_burn_cap")
    public static void everyBurnAtOnceStaysUnderTheCap(GameTestHelper h) {
        BlockPos cell = new BlockPos(8, 1, 5); // 3 from the titan: in its heat, in the stream
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5)); // off the cell while it cracks
        MagmaTitan boss = withStream(h, p, new Vec3(3.5, 2, 5.5), new Vec3(13.5, 2, 5.5));
        h.runAfterDelay(3, () -> {
            Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(cell.above()));
            CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(at, MagmaTitan.CRACKS, ArenaEditData.FOREVER), "its crack under the spot");
            p.teleportTo(at.x, at.y, at.z);
        });
        h.onEachTick(() -> p.setOnGround(true));
        List<float[]> hits = hitLog(h, boss, p, START);
        BossAttack a = boss.attack("lava_pool");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        float sum = MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE + MagmaTitan.POOL_DAMAGE + MagmaTitan.CRACK_FALLBACK_DAMAGE;
        float all = scaled(MagmaTitan.cappedBurn(sum));
        float bare = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE + MagmaTitan.CRACK_FALLBACK_DAMAGE));
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.POOL_TICKS + 2 * MagmaTitan.BURN_EVERY + 4, () -> {
            h.assertTrue(MagmaTitan.cappedBurn(sum) < sum, "the cap cuts every burn at once (" + sum + ")");
            int capped = 0;
            for (float[] hit : hits) {
                h.assertTrue(hit[1] <= scaled(MagmaTitan.BURN_CAP) + 0.01, "no pulse over the cap: " + describe(hits));
                if (Math.abs(hit[1] - all) < 0.01) capped++;
                else h.assertTrue(Math.abs(hit[1] - bare) < 0.01, "every hit a whole pulse (" + all + " in the pool, " + bare + " out of it): " + describe(hits));
            }
            CoreTests.eq(h, MagmaTitan.POOL_PULSES, capped, "pulses at the cap, the pool's burn in: " + describe(hits));
            h.assertTrue(hits.size() >= MagmaTitan.POOL_PULSES + 2, "the other burns before and after the pool: " + describe(hits));
            for (int k = 1; k < hits.size(); k++) {
                CoreTests.eq(h, (float) MagmaTitan.BURN_EVERY, hits.get(k)[0] - hits.get(k - 1)[0], "one hit every pulse, none lost: " + describe(hits));
            }
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A stage-3 titan at the centre, loaded with a lava stream from {@code from} to {@code to} (relative; no stage
     * change), held in place and idle, targeting {@code p}.
     */
    private static MagmaTitan withStream(GameTestHelper h, ServerPlayer p, Vec3 from, Vec3 to) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        MagmaTitan boss = Titans.MAGMA_TITAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", 2);
        tag.putBoolean("IntroDone", true);
        net.minecraft.nbt.ListTag streams = new net.minecraft.nbt.ListTag(), pts = new net.minecraft.nbt.ListTag();
        for (Vec3 q : List.of(h.absoluteVec(from), h.absoluteVec(to))) {
            pts.add(net.minecraft.nbt.DoubleTag.valueOf(q.x));
            pts.add(net.minecraft.nbt.DoubleTag.valueOf(q.y));
            pts.add(net.minecraft.nbt.DoubleTag.valueOf(q.z));
        }
        streams.add(pts);
        tag.put("Streams", streams);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(CENTRE_AT));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        holdInPlace(h, () -> boss);
        return boss;
    }

    /**
     * Trap 1 against the burn clock: a player stands in a lava stream (a burn every pulse, game time % BURN_EVERY == 0)
     * out of the heat, and a meteor is forced so that its first volley lands {@code offset} ticks after a pulse (the
     * force comes after the titan's tick: its impact BossAttack.impactTick + 1 ticks later). Checks that every meteor
     * hits in full ({@link MagmaTitan#METEOR_VOLLEYS}, {@link MagmaTitan#METEOR_EVERY} apart), that every hit is a whole
     * burn or a whole meteor, and that every pulse's burn lands within the cooldown after it; then hands the first
     * landing's tick, the burns' ticks and the pulses' ticks to {@code check}.
     */
    private static void meteorAgainstTheBurns(GameTestHelper h, int offset, TriConsumer check) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5)); // 6 from the titan: out of its heat
        MagmaTitan boss = withStream(h, p, new Vec3(3.5, 2, 2.5), new Vec3(13.5, 2, 2.5));
        List<float[]> hits = hitLog(h, boss, p, START);
        BossAttack a = boss.attack("meteor");
        int lead = a.impactTick() + 1;
        int[] forcedAt = {-1}, base = {0};
        h.onEachTick(() -> {
            long now = h.getLevel().getGameTime();
            base[0] = (int) Math.floorMod(now - h.getTick(), (long) MagmaTitan.BURN_EVERY);
            if (forcedAt[0] < 0 && h.getTick() >= START && Math.floorMod(now + lead - offset, MagmaTitan.BURN_EVERY) == 0) {
                forcedAt[0] = (int) h.getTick();
                boss.forceAttack(a, p);
            }
        });
        int end = START + MagmaTitan.BURN_EVERY + a.duration() + 2 * MagmaTitan.BURN_EVERY;
        h.runAfterDelay(end, () -> {
            int land = forcedAt[0] + lead;
            float meteor = scaled(MagmaTitan.METEOR_DAMAGE), burn = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE));
            List<Integer> meteors = new ArrayList<>(), burns = new ArrayList<>(), pulses = new ArrayList<>();
            for (float[] hit : hits) {
                if (Math.abs(hit[1] - meteor) < 0.01) meteors.add((int) hit[0]);
                else if (Math.abs(hit[1] - burn) < 0.01) burns.add((int) hit[0]);
                else h.fail("every hit a whole meteor (" + meteor + ") or a whole burn (" + burn + "): " + describe(hits));
            }
            List<Integer> want = new ArrayList<>();
            for (int k = 0; k < MagmaTitan.METEOR_VOLLEYS; k++) want.add(land + k * MagmaTitan.METEOR_EVERY);
            CoreTests.eq(h, want, meteors, "every meteor in full, on its volley: " + describe(hits));
            for (int t = START + MagmaTitan.BURN_EVERY; t < end - MagmaTitan.BURN_EVERY; t++) {
                if (Math.floorMod(t + base[0], MagmaTitan.BURN_EVERY) != 0) continue;
                pulses.add(t);
                int pulse = t;
                long landed = burns.stream().filter(b -> b >= pulse && b <= pulse + 10).count();
                CoreTests.eq(h, 1L, landed, "the burn of the pulse at " + pulse + " landed once within the cooldown: " + describe(hits));
            }
            check.accept(land, burns, pulses);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** What {@link #meteorAgainstTheBurns} hands on: the first landing's tick, the burns' ticks, the pulses' ticks. */
    @FunctionalInterface
    private interface TriConsumer {
        void accept(int land, List<Integer> burns, List<Integer> pulses);
    }

    /**
     * M1: a meteor landing 3 ticks after a burn pulse deals its full damage (the burn's cooldown is cleared for it), and
     * so does every later volley; the pulse 5 ticks after the second meteor is swallowed and retried as its cooldown ends.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "magma_burn_meteor_after", skyAccess = true)
    public static void meteorJustAfterAPulseHitsInFull(GameTestHelper h) {
        meteorAgainstTheBurns(h, 3, (land, burns, pulses) -> {
            h.assertTrue(burns.contains(land - 3), "the pulse 3 ticks before the meteor burned: " + burns + ", landing " + land);
            int second = land + MagmaTitan.METEOR_EVERY;
            // As its cooldown ends: 10 ticks after the meteor (11 if the player ticks after the titan).
            h.assertTrue(burns.contains(second + 10) || burns.contains(second + 11), "the pulse 5 ticks after the second meteor came as its cooldown ended: " + burns);
        });
    }

    /**
     * M1: a burn pulse 9 ticks after a meteor (inside its damage cooldown) is not lost: it is retried as the cooldown
     * ends, one tick later, and lands; the next meteor, 2 ticks after that burn, still hits in full.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "magma_burn_meteor_before", skyAccess = true)
    public static void pulseJustAfterAMeteorIsRetried(GameTestHelper h) {
        meteorAgainstTheBurns(h, MagmaTitan.BURN_EVERY - 9, (land, burns, pulses) -> {
            h.assertTrue(pulses.contains(land + 9), "a pulse 9 ticks after the first meteor: " + pulses + ", landing " + land);
            h.assertTrue(burns.contains(land + 10) || burns.contains(land + 11), "its burn retried as the cooldown ended, and landed: " + burns);
            h.assertTrue(!burns.contains(land + 9), "not on the pulse itself (the cooldown swallowed it): " + burns);
        });
    }

    /**
     * Trap 1's override refused: a designed hit that comes within one of its burns' damage cooldowns clears that cooldown
     * for itself; when the hit is then refused anyway (the target cannot be hurt now), the target keeps its cooldown as it
     * was, and the burn's mark, so a hit right after still lands in full. A player in a stream, out of the heat; checked
     * on the tick its first burn lands (timed by the burn, not by the test's ticks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_burn_refused")
    public static void refusedHitAfterABurnKeepsTheCooldown(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5)); // 6 from the titan: out of its heat
        MagmaTitan boss = withStream(h, p, new Vec3(3.5, 2, 2.5), new Vec3(13.5, 2, 2.5));
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (done[0] || h.getTick() < START) return;
            DamageSource src = p.getLastDamageSource();
            if (p.getHealth() >= p.getMaxHealth() || src == null || src.getEntity() != boss) return;
            done[0] = true;
            h.assertTrue(src.is(com.celestialascent.boss.BossHazardDamage.TYPE), "the burn is a hazard: " + src);
            int cooldown = p.invulnerableTime;
            h.assertTrue(cooldown > 10, "the burn's damage cooldown runs: " + cooldown);
            p.setInvulnerable(true); // the hit is refused: the target cannot be hurt now
            h.assertFalse(boss.strike(p, 5), "the refused hit");
            CoreTests.eq(h, cooldown, p.invulnerableTime, "the cooldown after the refused hit");
            p.setInvulnerable(false);
            p.setHealth(p.getMaxHealth());
            h.assertTrue(boss.strike(p, 5), "a designed hit right after");
            float lost = p.getMaxHealth() - p.getHealth();
            h.assertTrue(Math.abs(lost - scaled(5)) < 0.01, "it lands in full (the burn's mark is kept): " + lost);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Every volley of the molten rain drops a glob on a player standing still: one full hit a volley, 14 ticks apart,
     * until the rain has hit it {@link MagmaTitan#RAIN_HITS} times (B1).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_rain_volleys")
    public static void moltenRainEveryVolleyLands(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        hitsOf(h, "molten_rain", 2, CENTRE_ON, p, (b, hits) -> {
            CoreTests.eq(h, Math.min(MagmaTitan.RAIN_VOLLEYS, MagmaTitan.RAIN_HITS), hits.size(), "globs that hit: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.GLOB_DAMAGE)) < 0.01, "a glob's full damage");
            for (int k = 1; k < hits.size(); k++) CoreTests.eq(h, (float) MagmaTitan.RAIN_EVERY, hits.get(k)[0] - hits.get(k - 1)[0], "a hit every volley: " + describe(hits));
        });
    }

    /**
     * One molten rain hits each creature at most {@link MagmaTitan#RAIN_HITS} times (B1, rule R2), counted per creature,
     * and aims no glob that could no longer hurt: two players standing still in it each take exactly that many full hits,
     * on its first volleys, and none after, and see exactly that many aimed warning circles at their feet, then none (the
     * next volley is aimed before the last one lands, so the aim counts the globs still falling). The next rain counts
     * afresh: cast again right after, it hits each of them that many times again.
     *
     * <p>A glob that lands on a player at the budget passes over it with nothing at all. In the second rain a third
     * player, half a block from the second and creative until then (no enemy of the titan's), turns survival as soon as
     * the second has been hit its budget; the third's aimed glob then lands over both. The second takes no hit and is not
     * even asked to take one: {@code hurt} never runs on it (vanilla's {@code Player.hurt} zeroes {@code noActionTime}
     * right after the invulnerability checks, and nothing counts it up for a player, so a value set after its last hit
     * survives).
     *
     * <p>The players stand {@code side} (2) blocks either side of where the titan stood, out of its body; a stray glob
     * lands at least {@link MagmaTitan#RAIN_STRAY_MIN} from there, so every circle within {@link #AIMED} of their feet is
     * their own aimed glob (the margin is asserted first). A titan in stage 2 (phase 1, the rain forced): no heat round
     * it. In a batch of its own: the rain falls on every player within its reach.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "magma_rain_budget")
    public static void moltenRainHitsEachPlayerAtMostItsBudget(GameTestHelper h) {
        double side = 2;
        h.assertTrue(MagmaTitan.RAIN_STRAY_MIN - side > AIMED, "no stray's circle within " + AIMED + " of the players' feet: RAIN_STRAY_MIN "
                + MagmaTitan.RAIN_STRAY_MIN + ", the players " + side + " from the titan");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5 - side, 2, 8.5)); // west of the titan
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(8.5 + side, 2, 8.5)); // east, 2 × side from p
        ServerPlayer r = Bosses2Tests.survivalPlayer(h, new Vec3(8.5 + side, 2, 9)); // half a block from q
        r.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        MagmaTitan boss = titan(h, CENTRE_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        List<ServerPlayer> players = List.of(p, q, r);
        Map<ServerPlayer, List<float[]>> hits = new HashMap<>();
        for (ServerPlayer e : players) hits.put(e, hitLog(h, boss, e, START));
        Map<ServerPlayer, java.util.TreeSet<Long>> aimed = aimedCircles(h, boss, players);
        int budget = Math.min(MagmaTitan.RAIN_VOLLEYS, MagmaTitan.RAIN_HITS), probe = 12_345;
        boolean[] second = {false};
        long[] joined = {-1};
        h.onEachTick(() -> { // sees the second player's last hit on that tick or the next
            if (!second[0] || joined[0] >= 0 || hits.get(q).size() < budget) return;
            joined[0] = h.getTick();
            q.setNoActionTime(probe);
            r.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        });
        BossAttack a = boss.attack("molten_rain");
        int cast = a.duration() + 4; // its last globs land 2 ticks before its active window ends
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + cast, () -> {
            rainBudgetHeld(h, "the first rain, player 1", hits.get(p), aimed.get(p));
            rainBudgetHeld(h, "the first rain, player 2", hits.get(q), aimed.get(q));
            CoreTests.eq(h, List.of(), hits.get(r), "the creative player, never hit");
            for (ServerPlayer e : players) {
                hits.get(e).clear();
                aimed.get(e).clear();
            }
            second[0] = true;
            boss.forceAttack(a, p); // a new cast, a new budget
        });
        h.runAfterDelay(START + 2 * cast, () -> {
            rainBudgetHeld(h, "the second rain, player 1", hits.get(p), aimed.get(p));
            h.assertTrue(joined[0] >= 0, "the second player was hit its budget: " + describe(hits.get(q)));
            // its own circles came before the third player joined; after that, those near it are the third's
            rainBudgetHeld(h, "the second rain, player 2", hits.get(q), aimed.get(q).headSet(joined[0]));
            h.assertFalse(aimed.get(r).tailSet(joined[0]).isEmpty(), "a glob aimed at the third player, over the second: " + aimed.get(r));
            h.assertFalse(hits.get(r).isEmpty(), "it landed (the third player hit)");
            CoreTests.eq(h, probe, q.getNoActionTime(), "the second player, passed over: hurt never ran on it");
            done(h, boss, p, q, r);
            h.succeed();
        });
    }

    /**
     * One rain on a player standing still: its budget of full hits, a volley apart from the first volley's landing, none
     * after; as many aimed circles at its feet ({@code circles}: the ticks they showed), a volley apart.
     */
    private static void rainBudgetHeld(GameTestHelper h, String who, List<float[]> got, java.util.SortedSet<Long> circles) {
        int budget = Math.min(MagmaTitan.RAIN_VOLLEYS, MagmaTitan.RAIN_HITS);
        CoreTests.eq(h, budget, got.size(), "globs that hit (" + who + "): " + describe(got));
        for (float[] hit : got) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.GLOB_DAMAGE)) < 0.01, "a glob's full damage (" + who + "): " + describe(got));
        for (int k = 1; k < got.size(); k++) CoreTests.eq(h, (float) MagmaTitan.RAIN_EVERY, got.get(k)[0] - got.get(k - 1)[0], "on its first volleys (" + who + "): " + describe(got));
        CoreTests.eq(h, budget, circles.size(), "aimed circles at its feet, then none (" + who + "): " + circles);
        List<Long> c = new ArrayList<>(circles);
        for (int k = 1; k < c.size(); k++) CoreTests.eq(h, (long) MagmaTitan.RAIN_EVERY, c.get(k) - c.get(k - 1), "one aimed circle a volley (" + who + "): " + circles);
        if (!got.isEmpty() && !c.isEmpty()) {
            float first = got.get(0)[0] - c.get(0) - MagmaTitan.RAIN_FALL;
            h.assertTrue(Math.abs(first) <= 1, "the first hit is the first volley's glob landing (" + who + "): " + describe(got) + " " + circles);
        }
    }

    /** Within this of a player's feet a rain glob's circle may be its aimed glob: as far as the aim spreads, and a margin. */
    private static final double AIMED = MagmaTitan.RAIN_AIM_SPREAD + 0.01;

    /**
     * The ticks a new glob circle of the rain first showed within {@link #AIMED} of each player's feet (where it stands
     * then), by player. Only its own aimed glob shows there while it stands nearer than {@link MagmaTitan#RAIN_STRAY_MIN}
     * minus {@link #AIMED} to where the titan stood.
     */
    private static Map<ServerPlayer, java.util.TreeSet<Long>> aimedCircles(GameTestHelper h, CelestialBoss boss, List<ServerPlayer> players) {
        Map<ServerPlayer, java.util.TreeSet<Long>> aimed = new HashMap<>();
        for (ServerPlayer e : players) aimed.put(e, new java.util.TreeSet<>());
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            for (com.celestialascent.boss.WarningZone z : h.getLevel().getEntitiesOfClass(com.celestialascent.boss.WarningZone.class,
                    boss.getBoundingBox().inflate(24), z -> z.shape() == Telegraph.Shape.CIRCLE && Math.abs(z.size() - MagmaTitan.GLOB_RADIUS) < 0.01)) {
                if (!seen.add(z.getUUID())) continue;
                for (ServerPlayer e : players) {
                    if (Math.hypot(z.getX() - e.getX(), z.getZ() - e.getZ()) <= AIMED) aimed.get(e).add(h.getTick());
                }
            }
        });
        return aimed;
    }

    /**
     * A glob a player dodges counts as falling only until it lands, hit or miss (B1): a player standing still in the rain
     * takes {@link MagmaTitan#RAIN_HITS} - 1 hits; the next volley has been aimed at it by then, and it steps out of that
     * glob's circle before it lands. The volley after that aims no glob at it (its hits and that glob still falling come
     * to the budget). The dodged glob lands (a miss), and from the volley after next it is aimed at again, and its last
     * hit lands.
     *
     * <p>Both of its spots are {@code side} (1.4) blocks from where the titan stood: no stray reaches them (a stray
     * lands at least {@link MagmaTitan#RAIN_STRAY_MIN} from there, its circle {@link MagmaTitan#GLOB_RADIUS} wide), so
     * every circle at its feet is its own aimed glob and no stray can use up its budget; and they lie far enough apart
     * that the dodged glob misses the second. The timing needs a glob to land between the next two volleys. These
     * margins are asserted first.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_rain_dodge")
    public static void moltenRainAimsAgainOnceADodgedGlobLands(GameTestHelper h) {
        double side = 1.4;
        int every = MagmaTitan.RAIN_EVERY, budget = MagmaTitan.RAIN_HITS;
        h.assertTrue(MagmaTitan.RAIN_STRAY_MIN - side > MagmaTitan.GLOB_RADIUS, "no stray reaches the player's spots");
        h.assertTrue(2 * side > MagmaTitan.RAIN_AIM_SPREAD + MagmaTitan.GLOB_RADIUS, "the dodged glob misses the second spot");
        h.assertTrue(every < MagmaTitan.RAIN_FALL && MagmaTitan.RAIN_FALL < 2 * every, "a glob lands between the next two volleys");
        h.assertTrue(budget >= 2 && budget + 2 <= MagmaTitan.RAIN_VOLLEYS, "two volleys after the one dodged");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5 - side, 2, 8.5));
        MagmaTitan boss = titan(h, CENTRE_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        List<float[]> hits = hitLog(h, boss, p, START);
        java.util.TreeSet<Long> aimed = aimedCircles(h, boss, List.of(p)).get(p);
        boolean[] dodged = {false};
        h.onEachTick(() -> { // on that hit's tick or the next: the next volley's glob is falling, two ticks from landing
            if (dodged[0] || hits.size() < budget - 1) return;
            dodged[0] = true;
            Vec3 to = h.absoluteVec(new Vec3(8.5 + side, 2, 8.5));
            p.teleportTo(to.x, to.y, to.z);
        });
        BossAttack a = boss.attack("molten_rain");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            List<Long> c = new ArrayList<>(aimed);
            CoreTests.eq(h, budget + 1, c.size(), "aimed circles: one a volley up to the dodged one, then one once it landed: " + c);
            for (int k = 1; k < budget; k++) CoreTests.eq(h, (long) every, c.get(k) - c.get(k - 1), "a volley apart up to the dodged one: " + c);
            CoreTests.eq(h, 2L * every, c.get(budget) - c.get(budget - 1), "none while the dodged glob fell, one from the volley after next: " + c);
            CoreTests.eq(h, budget, hits.size(), "every aimed glob but the dodged one hit: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.GLOB_DAMAGE)) < 0.01, "a glob's full damage: " + describe(hits));
            CoreTests.eq(h, 3f * every, hits.get(budget - 1)[0] - hits.get(budget - 2)[0], "the last hit three volleys after the one before: " + describe(hits));
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ magma_fist

    /**
     * The charge stops {@link MagmaTitan#FIST_STOP} short of its target and the punch hits it; the crack line runs on and
     * hits a player farther along it (once: the punch's victim is spared by the crack); a player beside the line is not
     * hit; the crack's magma stands on the floor, then its timed edits end and the floor is stone again.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "magma_fist_line")
    public static void fistChargesPunchesAndCracksRun(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer target = Bosses2Tests.survivalPlayer(h, FAR);
        ServerPlayer onLine = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 0.5));
        ServerPlayer beside = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 1.0));
        MagmaTitan boss = titan(h, new BlockPos(8, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, target);
        AiRuleTests.idle(boss);
        List<float[]> targetHits = hitLog(h, boss, target, START);
        List<float[]> lineHits = hitLog(h, boss, onLine, START);
        List<float[]> besideHits = hitLog(h, boss, beside, START);
        BossAttack a = boss.attack("magma_fist");
        double[] from = {0};
        int[] cracks = {0};
        h.runAfterDelay(START, () -> {
            from[0] = boss.getZ();
            boss.setNoAi(false);
            boss.forceAttack(a, target);
            CoreTests.eq(h, boss.horizontalDistance(target) - MagmaTitan.FIST_STOP, boss.fistSlide(), "the charge stops short of the target");
        });
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.FIST_SLIDE_TICKS + MagmaTitan.CRACK_LENGTH + 3, () -> {
            h.assertTrue(Math.abs(from[0] - boss.getZ() - boss.fistSlide()) < 0.3, "it charged " + (from[0] - boss.getZ()));
            cracks[0] = boss.arena().positions(MagmaTitan.FIST_CRACKS).size();
            h.assertTrue(cracks[0] >= 2, "magma cracks on the floor, " + cracks[0]);
            for (BlockPos q : boss.arena().positions(MagmaTitan.FIST_CRACKS)) {
                h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.MAGMA_BLOCK), "magma at " + q);
            }
            CoreTests.eq(h, 1, targetHits.size(), "the punch hit its target once");
            h.assertTrue(Math.abs(targetHits.get(0)[1] - scaled(MagmaTitan.FIST_DAMAGE)) < 0.01, "the punch's damage");
            CoreTests.eq(h, 1, lineHits.size(), "the crack line hit the player on it once");
            h.assertTrue(Math.abs(lineHits.get(0)[1] - scaled(MagmaTitan.CRACK_DAMAGE)) < 0.01, "the crack's damage");
            CoreTests.eq(h, 0, besideHits.size(), "the player beside the line");
        });
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.FIST_SLIDE_TICKS + MagmaTitan.CRACK_LENGTH + MagmaTitan.FIST_CRACK_TICKS + 8, () -> {
            CoreTests.eq(h, List.of(), boss.arena().positions(MagmaTitan.FIST_CRACKS), "the cracks' edits ended");
            done(h, boss, target, onLine, beside);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the cracks cooled");
            h.succeed();
        });
    }

    /**
     * The charge never runs onto lava: a lava channel across its way stops it before the lava (its front edge too); a
     * lava shore running alongside its way stops it before either side of it is over the lava.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fist_lava")
    public static void fistChargeStopsBeforeLava(GameTestHelper h) {
        List<BlockPos> lava = new ArrayList<>();
        for (int x = 2; x <= 14; x++) lava.add(new BlockPos(x, 1, 8));
        for (BlockPos q : lava) {
            h.setBlock(q.below(), Blocks.STONE); // below the floor is air: the lava would leak down
            h.setBlock(q, Blocks.LAVA);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        MagmaTitan boss = titan(h, new BlockPos(8, 2, 14), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack("magma_fist", p);
            double toLava = boss.getZ() - h.absoluteVec(new Vec3(0, 0, 9)).z;
            double front = boss.fistSlide() + boss.getBbWidth() / 2;
            h.assertTrue(front <= toLava + 1e-6, "the charge's front (" + front + ") stops before the lava (" + toLava + " away)");
            h.assertTrue(boss.fistSlide() > 3, "it still charges up to the lava, " + boss.fistSlide());
            boss.abortAttack();
            // A lava shore alongside the way, under its right side (x 8.5 + 1.2) from z 11 to 9: only the sides meet it.
            List<BlockPos> shore = List.of(new BlockPos(9, 1, 11), new BlockPos(9, 1, 10), new BlockPos(9, 1, 9));
            for (BlockPos q : shore) {
                h.setBlock(q.below(), Blocks.STONE);
                h.setBlock(q, Blocks.LAVA);
                lava.add(q);
            }
            boss.forceAttack("magma_fist", p);
            double slide = boss.fistSlide();
            Vec3 end = boss.position().add(0, 0, -slide);
            for (double s : new double[]{-boss.getBbWidth() / 2, boss.getBbWidth() / 2}) {
                BlockPos under = BlockPos.containing(end.x + s, end.y - 0.5, end.z);
                h.assertFalse(h.getLevel().getBlockState(under).is(Blocks.LAVA), "a side of the charge's end over lava at " + under + " (slide " + slide + ")");
            }
            h.assertTrue(slide >= 2, "it still charges up to the shore, " + slide);
            h.assertTrue(slide < 4, "the shore stopped it before the channel did, " + slide);
        });
        h.runAfterDelay(START + 40, () -> {
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos q : lava) {
                h.getLevel().setBlock(h.absolutePos(q), Blocks.STONE.defaultBlockState(), quiet);
                h.getLevel().setBlock(h.absolutePos(q.below()), Blocks.AIR.defaultBlockState(), quiet);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ fliers (trap 3, trap 8)

    /**
     * The flying rule with a ground player standing under the flier: the titan answers with its own fire geyser (not the
     * framework's pulse), which grounds the flier and hurts nobody on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void flierMeetsTheFireGeyser(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        ServerPlayer under = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        MagmaTitan boss = titan(h, TITAN_AT, 0);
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
            CoreTests.eq(h, List.of("fire_geyser"), used, "the titan's answer");
            CoreTests.eq(h, 0f, underHurt[0], "damage to the player on the ground under the flier");
            done(h, boss, p, under);
        });
    }

    /** A creative-style flier hovering only 3 blocks up (its flight counts at once) is answered by the geyser and grounded. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void lowHovererMeetsTheFireGeyser(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 5, 4.5));
        MagmaTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boolean[] geyser = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("fire_geyser")) geyser[0] = true;
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(geyser[0], "the titan answered with its fire geyser");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            done(h, boss, p);
        });
    }

    // ------------------------------------------------------------------ the obsidian shell

    /** A shell raised on a titan whose AI is then switched off (no poise stagger, no attacks: only the shell acts). */
    private static MagmaTitan shelled(GameTestHelper h, ServerPlayer p, BlockPos at, int phase) {
        MagmaTitan boss = titan(h, at, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        BossAttack a = boss.attack("obsidian_shell");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.impactTick() + 2, () -> {
            boss.setNoAi(true);
            h.assertTrue(boss.shellHolds(), "the shell holds");
        });
        return boss;
    }

    /** One hit of a player on the boss (its damage cooldown cleared first); the health it lost. */
    private static float playerHit(MagmaTitan boss, ServerPlayer p, float amount) {
        boss.invulnerableTime = 0;
        float before = boss.getHealth();
        boss.hurt(boss.damageSources().playerAttack(p), amount);
        return before - boss.getHealth();
    }

    /**
     * While the shell holds the titan loses half the health a hit takes (after its armour), and the shell takes the
     * whole of it; plates fall off as it weakens; the hit that breaks it makes the titan stagger on its next tick (here
     * without its AI: nothing else could stagger it), and the plates are gone.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void shellHalvesTheLossAndBreakingItStaggers(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_AT, 1);
        float[] bare = {0};
        h.runAfterDelay(START - 4, () -> {
            boss.setNoAi(true);
            bare[0] = playerHit(boss, p, 20);
            h.assertTrue(bare[0] > 0, "a bare hit takes health");
        });
        MagmaTitan shelled = shelledLater(h, boss, p);
        h.runAfterDelay(START + 20, () -> {
            float shellBefore = shelled.shellHealth();
            float lost = playerHit(shelled, p, 20);
            h.assertTrue(Math.abs(lost - bare[0] * (1 - MagmaTitan.SHELL_CUT)) < 0.05, "half the loss: " + lost + " of " + bare[0]);
            h.assertTrue(Math.abs(shellBefore - shelled.shellHealth() - bare[0]) < 0.05, "the shell took the whole hit");
            // Plates fall off as it weakens (how many hits that takes depends on the health scaling: the players near).
            int hits = 0, fewest = shelled.shellPlates();
            while (shelled.shellHolds() && hits < 40) {
                playerHit(shelled, p, 40);
                hits++;
                if (shelled.shellHolds()) fewest = Math.min(fewest, shelled.shellPlates());
            }
            h.assertTrue(hits == 1 || fewest < MagmaTitan.SHELL_PLATES, "plates fell off as it weakened (" + hits + " hits)");
            h.assertFalse(shelled.shellHolds(), "the shell broke");
            h.assertFalse(shelled.isStaggered(), "not inside the hit");
        });
        h.runAfterDelay(START + 22, () -> {
            h.assertTrue(shelled.isStaggered(), "breaking the shell staggered the titan");
            CoreTests.eq(h, 0, shelled.shellPlates(), "no plate left");
            done(h, shelled, p);
            h.succeed();
        });
    }

    /** A hit of {@code amount} that ignores armour (magic: what reaches the shell is the amount, capped as every hit). */
    private static float bareHit(MagmaTitan boss, float amount) {
        boss.invulnerableTime = 0;
        float before = boss.getHealth();
        boss.hurt(boss.damageSources().magic(), amount);
        return before - boss.getHealth();
    }

    /**
     * The hit that breaks the shell: only the part the shell still had is halved, the rest goes through in full. With 5
     * shell health left, a hit of 48 (the 8 % cap of 600) costs the titan 2.5 + 43 = 45.5 (here measured against the same
     * hit on the bare titan, in case the cap is scaled). Legacy tuning, without B1's safety net: within one window the
     * titan loses the bare 8 % hit 24 ticks earlier and about 7.1 % while the shell is worn down (half of the 85 the shell
     * takes), 15.1 %, already more than the Magma Titan's 13.6 % per 100 ticks (100 / 736: 40 % of its target length 1840,
     * plan Task 33), so the net would hold the breaking hit back; even without the bare hit, the wear and the breaking
     * hit (7.6 %) would pass it (14.7 %).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_shell_break")
    public static void shellBreakingHitPassesTheRestInFull(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_AT, 1);
        boss.retune(com.celestialascent.boss.difficulty.BossTuning.legacy());
        float[] bare = {0};
        h.runAfterDelay(START - 4, () -> {
            boss.setNoAi(true);
            bare[0] = bareHit(boss, 48);
            h.assertTrue(bare[0] > 5, "a bare hit of 48 takes " + bare[0]);
        });
        MagmaTitan shelled = shelledLater(h, boss, p);
        h.runAfterDelay(START + 20, () -> {
            // Wear the shell down to 5 with hits under the cap (what lands of a hit is learnt: the damage is divided by
            // the health scaling's damage scale).
            float share = 1;
            for (int k = 0; k < 20 && shelled.shellHealth() > 5.001f; k++) {
                float before = shelled.shellHealth(), ask = Math.min(30, (before - 5) / share);
                bareHit(shelled, ask);
                if (before - shelled.shellHealth() > 0) share = (before - shelled.shellHealth()) / ask;
            }
            h.assertTrue(Math.abs(shelled.shellHealth() - 5) < 0.01, "5 shell health left, " + shelled.shellHealth());
            float lost = bareHit(shelled, 48);
            float want = bare[0] - 5 * MagmaTitan.SHELL_CUT;
            h.assertTrue(Math.abs(lost - want) < 0.05, "the breaking hit cost " + lost + ", want " + want + " (bare " + bare[0] + ")");
            h.assertFalse(shelled.shellHolds(), "the shell broke");
        });
        h.runAfterDelay(START + 22, () -> {
            done(h, shelled, p);
            h.succeed();
        });
    }

    /**
     * The safety net (B1) cuts after the shell, whatever the order of their listeners: the shell takes the whole hit and
     * the titan's half of it is what the window meters. A window of 4 % and a hit of 6 %: the titan loses 3 %, nothing is
     * held back, and the shell lost all 6 % (were the net first, it would cut the hit to 4 % before the shell, shimmer,
     * and the shell would wear down slower than the hits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "b1_net_shell")
    public static void safetyNetCutsAfterTheShell(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = shelled(h, p, TITAN_AT, 1);
        int target = com.celestialascent.boss.difficulty.BossReference.row("magma_titan").targetTicks();
        boss.retune(com.celestialascent.boss.difficulty.BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(2500.0 / target));
        h.runAfterDelay(START + 20, () -> {
            CoreTests.eq(h, 2500, boss.minFightTicks(), "the minimum fight");
            CoreTests.eq(h, 0f, boss.paceLost(), "a fresh window");
            float max = boss.getMaxHealth(), shellBefore = boss.shellHealth();
            h.assertTrue(shellBefore > 0.06f * max, "the shell can take the whole hit: " + shellBefore);
            float lost = bareHit(boss, (float) (0.06 * boss.effectiveMaxHealth()));
            h.assertTrue(Math.abs(shellBefore - boss.shellHealth() - 0.06f * max) < 0.01f * max * 0.06f,
                    "the shell took the whole hit: " + (shellBefore - boss.shellHealth()) / max);
            h.assertTrue(Math.abs(lost / max - 0.06f * (1 - MagmaTitan.SHELL_CUT)) < 0.001f, "the titan lost its half: " + lost / max);
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Under a full safety-net window the shell still breaks on schedule, and the break still staggers the titan on its
     * next tick: the shell takes every whole hit (its cut runs before the window) while the titan loses no more than the
     * window. A window of 2 % and hits of 6 %: the shell's 15 % breaks on the third.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "b1_net_shell")
    public static void shellBreaksAndStaggersUnderAFullWindow(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = shelled(h, p, TITAN_AT, 1);
        int target = com.celestialascent.boss.difficulty.BossReference.row("magma_titan").targetTicks();
        boss.retune(com.celestialascent.boss.difficulty.BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(5000.0 / target));
        h.runAfterDelay(START + 20, () -> {
            float max = boss.getMaxHealth(), start = boss.getHealth();
            int hits = 0;
            while (boss.shellHolds() && hits < 10) {
                bareHit(boss, (float) (0.06 * boss.effectiveMaxHealth()));
                hits++;
            }
            h.assertFalse(boss.shellHolds(), "the shell broke");
            CoreTests.eq(h, 3, hits, "hits to break the shell");
            h.assertTrue((start - boss.getHealth()) / max <= 0.0201f, "the titan lost its window at most: " + (start - boss.getHealth()) / max);
            h.assertTrue(boss.absorbShimmers() >= 1, "the window held the rest back");
            h.assertFalse(boss.isStaggered(), "not inside the hit");
        });
        h.runAfterDelay(START + 22, () -> {
            h.assertTrue(boss.isStaggered(), "the break staggered the titan");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Raises the shell on {@code boss} at {@link #START} (its AI off once it stands). */
    private static MagmaTitan shelledLater(GameTestHelper h, MagmaTitan boss, ServerPlayer p) {
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack("obsidian_shell");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.impactTick() + 2, () -> {
            boss.setNoAi(true);
            h.assertTrue(boss.shellHolds(), "the shell holds");
        });
        return boss;
    }

    /**
     * The shell is saved: after a reload the new titan's shell holds with the health it had, and its plates stand again
     * (the Fx displays are not saved); it crumbles when its time is up, without a stagger.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 560, batch = MECHANICS)
    public static void shellSurvivesAReloadAndCrumblesWithItsTime(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan[] boss = {shelled(h, p, TITAN_AT, 1)};
        float[] hp = {0};
        h.runAfterDelay(START + 25, () -> {
            playerHit(boss[0], p, 30);
            hp[0] = boss[0].shellHealth();
            CompoundTag tag = new CompoundTag();
            boss[0].saveWithoutId(tag);
            boss[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            AiRuleTests.unpin(boss[0]);
            MagmaTitan again = Titans.MAGMA_TITAN.get().create(h.getLevel());
            again.load(tag);
            again.setNoAi(true);
            h.getLevel().addFreshEntity(again);
            boss[0] = again;
            h.assertTrue(again.shellHolds(), "the reloaded titan's shell holds");
            h.assertTrue(Math.abs(again.shellHealth() - hp[0]) < 0.01, "with the health it had");
        });
        h.runAfterDelay(START + 50, () -> h.assertTrue(boss[0].shellPlates() > 0, "its plates stand again"));
        h.runAfterDelay(START + 15 + MagmaTitan.SHELL_TICKS + 4, () -> {
            h.assertFalse(boss[0].shellHolds(), "the shell crumbled with its time");
            h.assertFalse(boss[0].isStaggered(), "no stagger when it crumbles");
            CoreTests.eq(h, 0, boss[0].shellPlates(), "no plate left");
            done(h, boss[0], p);
            h.succeed();
        });
    }

    /** A stage change takes the shell (it crumbles, no stagger). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_shell_stage")
    public static void shellGoesAtAStageChange(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = shelled(h, p, CENTRE_AT, 1);
        h.runAfterDelay(START + 25, () -> {
            boss.setNoAi(false);
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        h.runAfterDelay(START + 30, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change");
            h.assertFalse(boss.shellHolds(), "the shell is gone");
            CoreTests.eq(h, 0, boss.shellPlates(), "no plate left");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ geysers, cataclysm

    /** The geysers erupt under both players: each is hit once and thrown up. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_geysers_players")
    public static void lavaGeysersHitAndThrowUp(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 8.5));
        MagmaTitan boss = titan(h, TITAN_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] pHurt = tracker(h, boss, p), qHurt = tracker(h, boss, q);
        BossAttack a = boss.attack("lava_geysers");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.impactTick() + 2, () -> {
            CoreTests.eq(h, scaled(MagmaTitan.GEYSER_DAMAGE), pHurt[0], "the target's geyser");
            CoreTests.eq(h, scaled(MagmaTitan.GEYSER_DAMAGE), qHurt[0], "the other player's geyser");
            h.assertTrue(p.getDeltaMovement().y > 0.3 && q.getDeltaMovement().y > 0.3, "both thrown up");
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            done(h, boss, p, q);
            h.succeed();
        });
    }

    /**
     * The cataclysm's two sets: a player on a first-set fissure is hit at the impact, then, standing on a second-set
     * fissure, again as that set erupts: two full hits, both ultimate damage.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_cataclysm_sets")
    public static void cataclysmEruptsTwoSets(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        MagmaTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<Boolean> ultimate = new ArrayList<>();
        h.onEachTick(() -> { // before hitLog's, which heals the player
            if (p.getHealth() < p.getMaxHealth()) ultimate.add(boss.dealingUltimate());
        });
        List<float[]> hits = hitLog(h, boss, p, START);
        BossAttack a = boss.attack("cataclysm");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
            // 6 blocks out, on the floor whatever the angle: 8 out (east or south) can be a chunk the test does not force,
            // where a test player does not tick and its damage cooldown swallowed the second set ("[86:14.0]: expected 2").
            placeOnFissure(boss, p, boss.fissureAngle(), 6);
        });
        h.runAfterDelay(START + a.impactTick() + 10, () ->
                placeOnFissure(boss, p, boss.fissureAngle() + Math.PI / MagmaTitan.FISSURES, 6));
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.FISSURE_SECOND + 3, () -> {
            CoreTests.eq(h, 2, hits.size(), "fissure hits: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.FISSURE_DAMAGE)) < 0.01, "a fissure's full damage");
            h.assertTrue(ultimate.stream().allMatch(u -> u), "ultimate damage: " + ultimate);
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ persisting moves (trap 13)

    /**
     * Forces a persisting attack on a pig and kills the pig as it starts: the attack runs on to its end and still hurts
     * the survival player standing in reach ({@code place} puts it where the attack's zones are, if it must).
     */
    private static void outlivesItsTarget(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt,
                                          BiConsumer<MagmaTitan, ServerPlayer> place) {
        outlivesItsTarget(h, id, phase, titanOn, playerAt, place, 0);
    }

    /** As above; the check comes {@code settle} ticks later (a pool's first burn waits for the burn clock). */
    private static void outlivesItsTarget(GameTestHelper h, String id, int phase, BlockPos titanOn, Vec3 playerAt,
                                          BiConsumer<MagmaTitan, ServerPlayer> place, int settle) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 5.5));
        MagmaTitan boss = titan(h, titanOn, phase);
        boss.setNoAi(true);
        AiRuleTests.pin(boss, pig);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        boolean[] ran = {true};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(pig);
            boss.forceAttack(a, pig);
            if (place != null) place.accept(boss, p);
        });
        h.runAfterDelay(START + 3, () -> pig.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        for (int t = START + 5; t < START + a.duration() - 1; t++) {
            h.runAfterDelay(t, () -> {
                if (boss.currentAttack() != a) ran[0] = false;
            });
        }
        h.runAfterDelay(START + a.duration() + 3 + settle, () -> {
            h.assertTrue(ran[0], id + " ran on after its target died");
            h.assertTrue(dealt[0] > 0, id + " still hurt the player in its zone");
            done(h, boss, p);
            pig.discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(8));
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_persist_meteor", skyAccess = true)
    public static void meteorOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "meteor", 0, TITAN_ON, MID, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_persist_pool")
    public static void lavaPoolOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "lava_pool", 1, TITAN_ON, MID, null, MagmaTitan.BURN_EVERY);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "magma_persist_geysers")
    public static void lavaGeysersOutliveTheirTarget(GameTestHelper h) {
        outlivesItsTarget(h, "lava_geysers", 1, TITAN_ON, MID, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "magma_persist_cataclysm")
    public static void cataclysmOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "cataclysm", 2, CENTRE_ON, NEAR, (b, p) -> placeOnFissure(b, p, b.fissureAngle(), 8));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_persist_rain")
    public static void moltenRainOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "molten_rain", 2, CENTRE_ON, new Vec3(8.5, 2, 2.5), null);
    }

    // ------------------------------------------------------------------ the arena

    /**
     * Cracks turn only open natural ground (or the shrine's floor near home) to magma: never under a creature, never
     * under a torch, never a block that is no ground (smooth stone, a build block); the edit is the titan's and is
     * restored when it goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = MECHANICS)
    public static void cracksOnlyIntoOpenGround(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        MagmaTitan boss = titan(h, CENTRE_AT, 0);
        boss.setNoAi(true);
        h.setBlock(new BlockPos(3, 2, 3), Blocks.TORCH);
        h.setBlock(new BlockPos(12, 1, 3), Blocks.SMOOTH_STONE);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2, 12.5));
        ServerPlayer hovering = flyer(h, new Vec3(8.5, 4, 3.5)); // 2 blocks above the ground (a jump, a hover)
        h.runAfterDelay(3, () -> {
            long forever = ArenaEditData.FOREVER;
            CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(h.absoluteVec(new Vec3(12.5, 2, 12.5)), MagmaTitan.CRACKS, forever), "open stone");
            CoreTests.eq(h, MagmaTitan.Crack.NOTHING, boss.crack(h.absoluteVec(new Vec3(3.5, 2, 3.5)), MagmaTitan.CRACKS, forever), "under a torch");
            CoreTests.eq(h, MagmaTitan.Crack.NOTHING, boss.crack(h.absoluteVec(new Vec3(12.5, 2, 3.5)), MagmaTitan.CRACKS, forever), "smooth stone");
            CoreTests.eq(h, MagmaTitan.Crack.NOTHING, boss.crack(h.absoluteVec(new Vec3(3.5, 2, 12.5)), MagmaTitan.CRACKS, forever), "under a pig");
            CoreTests.eq(h, MagmaTitan.Crack.NOTHING, boss.crack(h.absoluteVec(new Vec3(8.5, 2, 3.5)), MagmaTitan.CRACKS, forever), "under a player 2 up");
            h.assertTrue(h.getBlockState(new BlockPos(12, 1, 12)).is(Blocks.MAGMA_BLOCK), "magma in the open");
            h.assertTrue(h.getBlockState(new BlockPos(3, 1, 3)).is(Blocks.STONE), "the torch's ground");
            h.assertTrue(h.getBlockState(new BlockPos(3, 2, 3)).is(Blocks.TORCH), "the torch stands");
            h.assertTrue(h.getBlockState(new BlockPos(3, 1, 12)).is(Blocks.STONE), "the pig's ground");
            h.assertTrue(h.getBlockState(new BlockPos(8, 1, 3)).is(Blocks.STONE), "no magma under the hovering player");
        });
        h.runAfterDelay(6, () -> {
            boss.discard();
            pig.discard();
            h.getLevel().getServer().getPlayerList().remove(hovering);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            h.getLevel().setBlock(h.absolutePos(new BlockPos(3, 2, 3)), Blocks.AIR.defaultBlockState(), quiet);
            h.getLevel().setBlock(h.absolutePos(new BlockPos(12, 1, 3)), Blocks.STONE.defaultBlockState(), quiet);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /**
     * Stage 2: magma cracks run out through the floor during the stage change (fight-long edits, magma with air above);
     * once the titan is gone the floor is as before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_cracks", skyAccess = true)
    public static void stageTwoCracksTheGround(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        MagmaTitan boss = titan(h, CENTRE_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 6, () -> CoreTests.eq(h, List.of(), boss.arena().positions(MagmaTitan.CRACKS), "no crack before the beat"));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            List<BlockPos> cracks = boss.arena().positions(MagmaTitan.CRACKS);
            h.assertTrue(cracks.size() >= MagmaTitan.CRACK_LINES * 3, "magma cracks through the floor, " + cracks.size());
            for (BlockPos q : cracks) {
                h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.MAGMA_BLOCK), "magma at " + q);
                h.assertTrue(h.getLevel().getBlockState(q.above()).isAir(), "air over the magma at " + q);
            }
            CoreTests.eq(h, List.of(), boss.crackHazards(), "no hazard while the magma stands");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /**
     * Stage 3: the lava streams flow on the stage change's beat: their zones show and the ground under them turns to
     * magma, but a player standing in one is not burned while the scene lasts (rule 6); once it is over the stream
     * burns it ({@link MagmaTitan#STREAM_DAMAGE} every {@link MagmaTitan#STREAM_EVERY} ticks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "magma_streams", skyAccess = true)
    public static void stageThreeStreamsBurnAfterTheScene(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5));
        MagmaTitan boss = titan(h, CENTRE_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        List<float[]> hits = hitLog(h, boss, p, START);
        long[] flowedAt = {-1};
        h.onEachTick(() -> {
            if (flowedAt[0] >= 0 || boss.streams().isEmpty()) return;
            // The streams flowed on the beat: the player steps into one at once, in the scene.
            flowedAt[0] = h.getLevel().getGameTime() - boss.sceneStart();
            Vec3 m = middle(boss.streamZones().get(1));
            p.teleportTo(m.x, m.y, m.z);
            hits.clear();
        });
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(START + 3, () -> CoreTests.eq(h, List.of(), boss.streams(), "no stream before the beat"));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "still the scene");
            h.assertTrue(Math.abs(flowedAt[0] - boss.beatTick() - 1) <= 1, "the streams flowed on the beat: " + flowedAt[0] + ", beat " + boss.beatTick());
            CoreTests.eq(h, MagmaTitan.STREAM_COUNT, boss.streams().size(), "the streams");
            CoreTests.eq(h, 0, hits.size(), "no burn in the scene: " + describe(hits));
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + MagmaTitan.STREAM_EVERY + 4, () -> {
            h.assertTrue(!hits.isEmpty(), "the stream burned the player once the scene was over");
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE))) < 0.01, "a stream's burn");
            List<BlockPos> ground = boss.arena().positions(MagmaTitan.STREAMS);
            h.assertTrue(ground.size() >= 10, "magma under the streams, " + ground.size());
            for (BlockPos q : ground) h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.MAGMA_BLOCK), "magma at " + q);
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            h.succeed();
        });
    }

    /** The streams are saved: after a reload the new titan burns a player in one, and shows their zones again. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "magma_streams_reload", skyAccess = true)
    public static void streamsSurviveAReload(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5));
        MagmaTitan[] boss = {titan(h, CENTRE_AT, 1)};
        AiRuleTests.pin(boss[0], p);
        AiRuleTests.idle(boss[0]);
        h.onEachTick(() -> {
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        holdInPlace(h, () -> boss[0]);
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (lost > 0) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        List<List<Vec3>> streams = new ArrayList<>();
        java.util.Set<java.util.UUID> oldZones = new java.util.HashSet<>();
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.3f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            streams.addAll(boss[0].streams());
            // The first titan's stream zones live on for up to 41 ticks: only zones made after the reload count below.
            for (com.celestialascent.boss.WarningZone z : h.getLevel().getEntitiesOfClass(com.celestialascent.boss.WarningZone.class,
                    boss[0].getBoundingBox().inflate(24))) {
                oldZones.add(z.getUUID());
            }
            CompoundTag tag = new CompoundTag();
            boss[0].saveWithoutId(tag);
            boss[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            AiRuleTests.unpin(boss[0]);
            MagmaTitan again = Titans.MAGMA_TITAN.get().create(h.getLevel());
            again.load(tag);
            h.getLevel().addFreshEntity(again);
            AiRuleTests.pin(again, p);
            AiRuleTests.idle(again);
            boss[0] = again;
            CoreTests.eq(h, streams.size(), again.streams().size(), "the streams after the reload");
            for (int k = 0; k < streams.size(); k++) {
                h.assertTrue(streams.get(k).get(0).distanceTo(again.streams().get(k).get(0)) < 1e-6, "stream " + k + " where it was");
            }
            Vec3 m = middle(again.streamZones().get(0));
            p.teleportTo(m.x, m.y, m.z);
            dealt[0] = 0;
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 5 + MagmaTitan.STREAM_EVERY + 3, () -> {
            h.assertTrue(dealt[0] >= scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE)) - 0.01, "the reloaded titan's stream burned the player, " + dealt[0]);
            List<com.celestialascent.boss.WarningZone> zones = h.getLevel().getEntitiesOfClass(com.celestialascent.boss.WarningZone.class,
                    boss[0].getBoundingBox().inflate(24), z -> !z.isRemoved() && z.shape() == Telegraph.Shape.LINE && !oldZones.contains(z.getUUID()));
            h.assertTrue(zones.size() >= MagmaTitan.STREAM_COUNT, "the reloaded titan shows the streams' zones again, " + zones.size());
            done(h, boss[0], p);
            h.succeed();
        });
    }

    /** Saves {@code old}, unloads it (as a chunk unload does) and loads a new titan from the save, pinned to {@code p}. */
    private static MagmaTitan reload(GameTestHelper h, MagmaTitan old, ServerPlayer p) {
        CompoundTag tag = new CompoundTag();
        old.saveWithoutId(tag);
        old.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        AiRuleTests.unpin(old);
        MagmaTitan again = Titans.MAGMA_TITAN.get().create(h.getLevel());
        again.load(tag);
        h.getLevel().addFreshEntity(again);
        AiRuleTests.pin(again, p);
        AiRuleTests.idle(again);
        return again;
    }

    /**
     * Trap 5: a save and reload in the stage-3 scene before its beat loses nothing. The streams were planned as the scene
     * began; the reloaded titan's streams flow on the beat all the same, the magma comes under them, and once the scene
     * is over they burn a player standing in one.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "magma_streams_midscene", skyAccess = true)
    public static void streamsSurviveAReloadInTheScene(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5));
        MagmaTitan[] boss = {titan(h, CENTRE_AT, 1)};
        AiRuleTests.pin(boss[0], p);
        AiRuleTests.idle(boss[0]);
        h.onEachTick(() -> {
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        holdInPlace(h, () -> boss[0]);
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (lost > 0) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        long[] flowedAt = {-1};
        h.onEachTick(() -> {
            if (flowedAt[0] < 0 && !boss[0].streams().isEmpty()) flowedAt[0] = h.getLevel().getGameTime() - boss[0].sceneStart();
        });
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.3f));
        h.runAfterDelay(START + 6, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss[0].scene(), "in the scene");
            CoreTests.eq(h, List.of(), boss[0].streams(), "no stream before the beat");
            h.assertTrue(h.getLevel().getGameTime() - boss[0].sceneStart() + 4 < boss[0].beatTick(), "saved well before the beat");
            boss[0] = reload(h, boss[0], p);
            CoreTests.eq(h, BossScene.TRANSITION, boss[0].scene(), "the reloaded titan goes on with the scene");
            CoreTests.eq(h, List.of(), boss[0].streams(), "no stream before the beat after the reload");
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss[0].scene(), "still the scene");
            CoreTests.eq(h, MagmaTitan.STREAM_COUNT, boss[0].streams().size(), "the reloaded titan's streams");
            h.assertTrue(Math.abs(flowedAt[0] - boss[0].beatTick() - 1) <= 1, "they flowed on the beat: " + flowedAt[0] + ", beat " + boss[0].beatTick());
            List<BlockPos> ground = boss[0].arena().positions(MagmaTitan.STREAMS);
            h.assertTrue(ground.size() >= 10, "magma under the streams, " + ground.size());
            for (BlockPos q : ground) h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.MAGMA_BLOCK), "magma at " + q);
            Vec3 m = middle(boss[0].streamZones().get(0));
            p.teleportTo(m.x, m.y, m.z);
            dealt[0] = 0;
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + MagmaTitan.STREAM_EVERY + 4, () -> {
            CoreTests.eq(h, BossScene.NONE, boss[0].scene(), "the scene is over");
            h.assertTrue(dealt[0] >= scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE)) - 0.01, "the stream burned the player once the scene was over, " + dealt[0]);
            done(h, boss[0], p);
            h.succeed();
        });
    }

    /**
     * Trap 5 for the stage-2 cracks: a save and reload in the scene before its beat, and one while they run, lose none of
     * them: the first crack comes on the beat, and every planned cell on the stone floor is magma in the end (but the
     * one under the player).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "magma_cracks_midscene", skyAccess = true)
    public static void cracksSurviveAReloadInTheScene(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        MagmaTitan[] boss = {titan(h, CENTRE_AT, 0)};
        AiRuleTests.pin(boss[0], p);
        AiRuleTests.idle(boss[0]);
        h.onEachTick(() -> {
            for (BossMinion m : boss[0].minions()) m.discard();
        });
        holdInPlace(h, () -> boss[0]);
        long[] firstAt = {-1};
        h.onEachTick(() -> {
            if (firstAt[0] < 0 && boss[0].scene() == BossScene.TRANSITION && !boss[0].arena().positions(MagmaTitan.CRACKS).isEmpty()) {
                firstAt[0] = h.getLevel().getGameTime() - boss[0].sceneStart();
            }
        });
        int[] beat = {-1};
        List<Vec3> planned = new ArrayList<>();
        h.runAfterDelay(START, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 6, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss[0].scene(), "in the scene");
            CoreTests.eq(h, List.of(), boss[0].arena().positions(MagmaTitan.CRACKS), "no crack before the beat");
            beat[0] = boss[0].beatTick();
            boss[0].crackPlan().forEach(planned::addAll);
            boss[0] = reload(h, boss[0], p);
            CoreTests.eq(h, MagmaTitan.CRACK_LINES, boss[0].crackPlan().size(), "the plan came through the reload");
        });
        // A second reload while the cracks run (a few cells of each line made, the rest still to come).
        h.onEachTick(() -> {
            if (beat[0] < 0 || boss[0].scene() != BossScene.TRANSITION) return;
            if (h.getLevel().getGameTime() - boss[0].sceneStart() == beat[0] + 3) boss[0] = reload(h, boss[0], p);
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            h.assertTrue(Math.abs(firstAt[0] - beat[0] - 1) <= 1, "the first crack on the beat: " + firstAt[0] + ", beat " + beat[0]);
            CoreTests.eq(h, List.of(), boss[0].crackPlan(), "the plan has run");
            int onFloor = 0;
            for (Vec3 cell : planned) {
                Vec3 rel = h.relativeVec(cell);
                // The top of the ground at the cell, as MagmaTitan.crack finds it.
                BlockPos q = BlockPos.containing(cell.x, cell.y + 2, cell.z);
                while (h.getLevel().getBlockState(q).isAir() && q.getY() > cell.y - 4) q = q.below();
                // Never under a creature (MagmaTitan.crack: the titan's own feet, the player): those columns stay.
                AABB over = new AABB(q.above()).inflate(0.1, 0, 0.1).expandTowards(0, 3, 0);
                if (rel.x < 0 || rel.x >= 16 || rel.z < 0 || rel.z >= 16 || over.intersects(boss[0].getBoundingBox()) || over.intersects(p.getBoundingBox())) continue;
                onFloor++;
                h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.MAGMA_BLOCK), "magma at the planned cell " + q + " (relative " + rel
                        + ", index " + planned.indexOf(cell) + "): " + h.getLevel().getBlockState(q));
            }
            h.assertTrue(onFloor >= MagmaTitan.CRACK_LINES * 3, "planned cells on the floor, " + onFloor);
            List<BlockPos> cracks = boss[0].arena().positions(MagmaTitan.CRACKS);
            for (BlockPos q : cracks) h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.MAGMA_BLOCK), "magma at " + q);
            CoreTests.eq(h, List.of(), boss[0].crackHazards(), "no hazard while the magma stands");
            done(h, boss[0], p);
            h.succeed();
        });
    }

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "magma_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes all fight long. Stage 2's cracks become hazards on their
     * lines that burn a player standing on one once the scene is over; stage 3's streams are their zones alone, and
     * burn as with edits.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "magma_arena_off", skyAccess = true)
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5));
        MagmaTitan boss = titan(h, CENTRE_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        float[] dealt = tracker(h, boss, p);
        int stage3 = START + CelestialBoss.TRANSITION_TICKS + 40;
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 2, () -> {
            List<Hazard> hz = boss.crackHazards();
            CoreTests.eq(h, MagmaTitan.CRACK_LINES, hz.size(), "a hazard on every crack line");
            Vec3 m = along(hz.get(0).area(), 2);
            p.teleportTo(m.x, m.y, m.z);
            dealt[0] = 0;
        });
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 25, () ->
                h.assertTrue(dealt[0] >= scaled(MagmaTitan.cappedBurn(MagmaTitan.CRACK_FALLBACK_DAMAGE)) - 0.01, "the crack line's hazard burned the player, " + dealt[0]));
        h.runAfterDelay(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(stage3 + CelestialBoss.TRANSITION_TICKS + 2, () -> {
            CoreTests.eq(h, List.of(), boss.crackHazards(), "the stage change took the crack hazards");
            CoreTests.eq(h, MagmaTitan.STREAM_COUNT, boss.streams().size(), "the streams flow as zones");
            Vec3 m = middle(boss.streamZones().get(MagmaTitan.STREAM_SEGMENTS + 1));
            p.teleportTo(m.x, m.y, m.z);
            dealt[0] = 0;
        });
        h.runAfterDelay(stage3 + CelestialBoss.TRANSITION_TICKS + MagmaTitan.STREAM_EVERY + 4, () -> {
            h.assertTrue(dealt[0] >= scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE)) - 0.01, "the stream burned the player, " + dealt[0]);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the heat, hiding, minions, a real fight

    /** Stage 3's heat burns a player close to the titan (1 a second), shown as a ring round it; a player farther off is spared. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "magma_heat")
    public static void heatScorchesCloseInStageThree(GameTestHelper h) {
        ServerPlayer close = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        MagmaTitan boss = titan(h, CENTRE_AT, 2);
        target(h, boss, close);
        AiRuleTests.idle(boss);
        holdInPlace(h, () -> boss);
        List<float[]> closeHits = hitLog(h, boss, close, START), farHits = hitLog(h, boss, far, START);
        h.runAfterDelay(START + 3 * MagmaTitan.AURA_EVERY + 2, () -> {
            h.assertTrue(closeHits.size() >= 2, "the heat burned the close player: " + describe(closeHits));
            for (float[] hit : closeHits) h.assertTrue(Math.abs(hit[1] - scaled(MagmaTitan.cappedBurn(MagmaTitan.AURA_DAMAGE))) < 0.01, "the heat's burn");
            CoreTests.eq(h, 0, farHits.size(), "the far player");
            h.assertTrue(close.getRemainingFireTicks() <= 0, "nobody set alight");
            done(h, boss, close, far);
            h.succeed();
        });
    }

    /**
     * A staggered titan's heat pauses (its own aura: auraTick), while the lava stream it laid burns on (a hazard placed in
     * the arena: passiveTick): a player in both takes the stream's burn alone on every pulse of the stagger, the summed
     * burn (cut to {@link MagmaTitan#BURN_CAP}) before it, and the summed burn again once the heat has shown round it
     * after the stagger (it burns from its second pulse). The stagger comes from a capped player hit and a topped-up
     * poise.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360, batch = "magma_heat_stagger")
    public static void heatPausesWhileStaggeredTheStreamBurnsOn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5)); // 3 from the titan: in its heat
        MagmaTitan boss = withStream(h, p, new Vec3(3.5, 2, 5.5), new Vec3(13.5, 2, 5.5));
        List<float[]> hits = new ArrayList<>();
        int[] state = {0}; // 0 before the stagger, 1 in it, 2 after it
        List<String> during = new ArrayList<>();
        float bare = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE)), all = scaled(MagmaTitan.cappedBurn(MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE));
        int[] summedBefore = {0}, summedAfter = {0}, streamDuring = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            boolean hit = h.getTick() >= START && lost > 0 && src != null && src.getEntity() == boss;
            if (boss.isStaggered()) state[0] = 1;
            else if (state[0] == 1) state[0] = 2;
            if (hit) {
                if (state[0] == 1) {
                    if (Math.abs(lost - bare) < 0.01) streamDuring[0]++;
                    else during.add(h.getTick() + ":" + lost);
                } else if (Math.abs(lost - all) < 0.01) {
                    if (state[0] == 0) summedBefore[0]++;
                    else summedAfter[0]++;
                }
            }
            // Staggered once the heat burned with the stream twice: a capped hit (8 %) and a topped-up poise break it.
            if (state[0] == 0 && summedBefore[0] >= 2 && !boss.isStaggered()) {
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().playerAttack(p), boss.getMaxHealth());
                boss.addPoise(CelestialBoss.POISE_SHARE);
            }
            p.setHealth(p.getMaxHealth());
            p.setDeltaMovement(Vec3.ZERO);
        });
        h.succeedWhen(() -> {
            h.assertTrue(state[0] == 2, "the stagger came and went");
            CoreTests.eq(h, List.of(), during, "burns other than the stream's alone while staggered");
            h.assertTrue(streamDuring[0] >= 2, "the stream burned on through the stagger: " + streamDuring[0]);
            h.assertTrue(summedAfter[0] >= 1, "the heat burned again after the stagger");
            done(h, boss, p);
        });
    }

    /** A target hiding behind a wall: the titan melts through it (arena edits) and the wall is back once it is gone. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void hidingTargetIsMeltedOut(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(7, y, z), Blocks.STONE_BRICKS);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 8.5));
        MagmaTitan boss = titan(h, new BlockPos(12, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.runAfterDelay(3, () -> h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player"));
        h.runAfterDelay(130, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.arena().count() > 0 || boss.distanceTo(p) < 5, "it melted through the wall (or, refused, came round)");
            h.assertTrue(boss.hasLineOfSight(p), "it sees the player again");
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int z = 5; z <= 11; z++) {
                for (int y = 2; y <= 6; y++) {
                    BlockPos q = h.absolutePos(new BlockPos(7, y, z));
                    h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.STONE_BRICKS), "the wall is back at " + q);
                    h.getLevel().setBlock(q, Blocks.AIR.defaultBlockState(), quiet);
                }
            }
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ at the end");
            h.succeed();
        });
    }

    /**
     * The ranged rule: arrows from 16 blocks away bring magma_fist, the titan's gap closer, not the ward. The titan is
     * kept busy meanwhile (a test attack), so it is the rule that starts the fist when it is free.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "magma_ranged")
    public static void rangedCheeseBringsTheFist(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        MagmaTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack busy = BossAttack.of("test_busy").windup(0).active(30).recovery(0).noAnimation();
        boolean[] fisted = {false};
        int[] hitsAtFist = {-1};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("magma_fist") && !fisted[0]) {
                fisted[0] = true;
                hitsAtFist[0] = boss.ai().projectileHits();
            }
            p.setHealth(p.getMaxHealth());
        });
        h.runAfterDelay(START - 1, () -> {
            boss.setCooldown(boss.attack("magma_fist"), 0);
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
            h.assertTrue(fisted[0], "the titan answered with magma_fist");
            CoreTests.eq(h, 0, hitsAtFist[0], "projectile hits on record as the fist began (the rule forgot them: the rule started it)");
            h.assertFalse(boss.isWarded(), "no ward when the fist could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The Magma Brood's bite: once its spawn is over it walks to a survival player, winds up and hits on its impact tick,
     * for 5 times the boss damage multiplier, and sears the player (Weakness), setting nothing alight. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "magma_minion_combat")
    public static void broodBitesAndSears(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        MagmaTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1};
        float[] lost = {0};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the brood appears");
            m[0] = boss.minions().get(0);
            h.assertTrue(m[0] instanceof MagmaBrood, "a Magma Brood");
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
            h.assertTrue(hitAt[0] > 0, "the brood bit the player");
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the bite");
            float want = (float) (5 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the bite took " + lost[0] + ", expected " + want);
            h.assertTrue(p.hasEffect(MobEffects.WEAKNESS), "the bite sears (Weakness)");
            h.assertTrue(p.getRemainingFireTicks() <= 0, "nothing set alight");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    /** Magma Broods: at most four per titan, all of its kind, its allies, fire immune (magma and lava hurt none); they die with it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = "boss_minions")
    public static void broodsCapAreFireImmuneAndDieWithTheTitan(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        MagmaTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        boss.setNoAi(true);
        List<BossMinion> made = new ArrayList<>();
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.summonMinions(10), "broods made of ten asked for");
            made.addAll(boss.minions());
            for (BossMinion m : made) {
                m.setNoAi(true);
                h.assertTrue(m instanceof MagmaBrood && boss.isAlly(m), "a Magma Brood of the titan's side");
                h.assertTrue(m.fireImmune(), "fire immune");
            }
            BossMinion first = made.get(0);
            h.assertFalse(first.hurt(h.getLevel().damageSources().hotFloor(), 4), "magma does not hurt it");
            h.assertFalse(first.hurt(h.getLevel().damageSources().lava(), 4), "lava does not hurt it");
            CoreTests.eq(h, first.getMaxHealth(), first.getHealth(), "unhurt");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(5, () -> {
            h.assertTrue(made.stream().allMatch(m -> m.isDeadOrDying() || m.isRemoved()), "the broods die with the titan");
            AiRuleTests.unpin(boss);
            boss.discard();
            for (BossMinion m : made) m.discard();
            h.succeed();
        });
    }

    /**
     * A real fight on the titan's own AI through all three stages (its cracks and streams included), then its death:
     * once the death scene is over, the arena is exactly as before; no fire was ever lit and the player never burned.
     * In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "magma_fight", skyAccess = true)
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        MagmaTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        boolean[] cracks = {false}, streams = {false}, alight = {false};
        List<BlockPos> burning = new ArrayList<>();
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                if (p.getRemainingFireTicks() > 0) alight[0] = true;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), p.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (!boss.arena().positions(MagmaTitan.CRACKS).isEmpty()) cracks[0] = true;
                if (!boss.streams().isEmpty()) streams[0] = true;
                if (tick % 20 == 0 && burning.isEmpty()) burning.addAll(fire(h));
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the titan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(cracks[0], "the ground cracked during the fight");
            h.assertTrue(streams[0], "lava streams flowed during the fight");
            CoreTests.eq(h, List.of(), burning, "fire during the fight");
            h.assertFalse(alight[0], "the player was set alight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (MagmaBrood m : h.getLevel().getEntitiesOfClass(MagmaBrood.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24))) m.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the scene effects, in step with the clips

    /** Fx displays (tagged, still there) in {@code around}. */
    private static int fx(GameTestHelper h, AABB around) {
        return h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, around,
                d -> d.getTags().contains(com.celestialascent.core.Fx.TAG) && !d.isRemoved()).size();
    }

    /**
     * The intro's crust of cooled rock ({@link MagmaTitan#onIntro}): as the intro starts the titan crouches under it, Fx
     * displays round it (every piece, tagged); it bursts on {@link MagmaTitan#crustBurst()} (the clip's
     * {@link MagmaTitan#INTRO_BURST}, shown the clip's lag later): the plates go and molten rock is flung out (drawn
     * debris, Fx 2.0), and no piece is left {@link MagmaTitan#CRUST_FLIGHT} ticks after that.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "magma_intro_crust")
    public static void introCrustBurstsAndClears(GameTestHelper h) {
        MagmaTitan boss = h.spawn(Titans.MAGMA_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        AABB around = boss.getBoundingBox().inflate(5);
        CoreTests.eq(h, MagmaTitan.INTRO_BURST + boss.clipLag(), boss.crustBurst(), "the burst: the clip's, shown its lag later");
        int[] before = {-1};
        clock.at(3, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs");
            CoreTests.eq(h, MagmaTitan.CRUST_SLABS + MagmaTitan.CRUST_CAPS, fx(h, around), "pieces of the crust round the titan");
            CoreTests.eq(h, MagmaTitan.CRUST_SLABS + MagmaTitan.CRUST_CAPS, boss.crustPieces(), "the titan keeps them");
        });
        clock.at(boss.crustBurst() - 1, () -> before[0] = fx(h, around));
        clock.at(boss.crustBurst() + 2, () -> h.assertTrue(boss.runningFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.DEBRIS
                && com.celestialascent.core.Fx2Shapes.debrisPiece(f.spec()) == com.celestialascent.core.Fx2.Piece.ROCK), "the crust flew apart as rock"));
        clock.at(boss.crustBurst() + MagmaTitan.CRUST_FLIGHT + 4, () -> {
            CoreTests.eq(h, MagmaTitan.CRUST_SLABS + MagmaTitan.CRUST_CAPS, before[0], "the crust stood until the burst");
            CoreTests.eq(h, 0, fx(h, around), "pieces of the crust left after the burst");
            CoreTests.eq(h, 0, boss.crustPieces(), "the titan keeps none");
            boss.discard();
            h.succeed();
        });
    }

    /** A titan removed mid-intro takes its crust with it at once ({@link MagmaTitan#remove}): nothing stands on. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "magma_intro_crust")
    public static void introCrustGoesWithTheTitan(GameTestHelper h) {
        MagmaTitan boss = h.spawn(Titans.MAGMA_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        AABB around = boss.getBoundingBox().inflate(5);
        int burst = boss.crustBurst();
        clock.at(3, () -> {
            CoreTests.eq(h, MagmaTitan.CRUST_SLABS + MagmaTitan.CRUST_CAPS, fx(h, around), "pieces of the crust round the titan");
            boss.discard();
            CoreTests.eq(h, 0, fx(h, around), "pieces of the crust left once the titan is gone");
        });
        clock.at(burst + 2, () -> {
            CoreTests.eq(h, 0, fx(h, around), "pieces after the burst's time (nothing bursts, nothing comes back)");
            h.succeed();
        });
    }

    /** The cinematic-scenes setting before {@link #deathCrumblesInStepInBothModes} turned it off, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = "magma_plain_death")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    /**
     * The death's effects in step with its clip in both scene modes ({@link MagmaTitan#deathFx}): with cinematic scenes
     * the titan crumbles on the clip's {@link MagmaTitan#DEATH_CRUMBLE}, shown its lag later; without them the 80-tick
     * death plays the 140-tick clip at 1.75 and it crumbles on the tick the faster clip shows that, well before the
     * titan is removed: the pool of lava it sinks into and its flung rock (drawn, Fx 2.0) come on exactly that tick, and
     * once it is gone none of its effects is left. In a batch of its own
     * (the config is global); the config goes back once the death has begun (it keeps the length it began with).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "magma_plain_death")
    public static void deathCrumblesInStepInBothModes(GameTestHelper h) {
        MagmaTitan boss = titan(h, TITAN_AT, 0);
        CoreTests.eq(h, MagmaTitan.DEATH_CRUMBLE + boss.clipLag(), boss.deathCrumbleTick(), "cinematic: the clip's tick, shown its lag later");
        h.assertTrue(boss.deathCrumbleTick() < CelestialBoss.DEATH_TICKS - 20, "cinematic: it crumbles before the end");
        scenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        int[] rocksAt = {-1}, crumble = {-1};
        h.onEachTick(() -> {
            if (rocksAt[0] >= 0 || !boss.isDeadOrDying() || boss.isRemoved()) return;
            boolean pool = false, rock = false;
            for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
                com.celestialascent.core.Fx2.Spec sp = f.spec();
                pool |= sp.kind() == com.celestialascent.core.Fx2.Kind.POOL && sp.width() == (float) MagmaTitan.DEATH_POOL_RADIUS;
                rock |= sp.kind() == com.celestialascent.core.Fx2.Kind.DEBRIS && com.celestialascent.core.Fx2Shapes.debrisPiece(sp) == com.celestialascent.core.Fx2.Piece.ROCK
                        && com.celestialascent.core.Fx2Shapes.debrisCount(sp) >= 10;
            }
            if (pool && rock) rocksAt[0] = boss.deathTime;
        });
        h.runAfterDelay(2, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the plain death");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "synced plain death length");
            crumble[0] = boss.deathCrumbleTick();
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + MagmaTitan.DEATH_CRUMBLE) / 1.75), crumble[0], "the crumble tick");
            h.assertTrue(crumble[0] < CelestialBoss.DEATH_TICKS_PLAIN - 10, "it crumbles well before the end: " + crumble[0]);
            restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the plain death");
            CoreTests.eq(h, crumble[0], rocksAt[0], "the rock flew and its lava spread on the crumble's tick");
            CoreTests.eq(h, List.of(), boss.runningFx(), "no effect left once it is gone");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            h.succeed();
        });
    }

    /**
     * The stage change times its arena to the clip ({@link MagmaTitan#beatTick()}: the clip's {@link MagmaTitan#PHASE_BEAT},
     * where its fists strike the ground): with cinematic scenes the clip's tick shown its lag later, and the cracks'
     * first magma comes on that beat, not before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_cracks_beat", skyAccess = true)
    public static void cracksRunFromTheFistsOnTheBeat(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        MagmaTitan boss = titan(h, CENTRE_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        long[] firstAt = {-1};
        h.onEachTick(() -> {
            if (firstAt[0] < 0 && boss.scene() == BossScene.TRANSITION && !boss.arena().positions(MagmaTitan.CRACKS).isEmpty()) {
                firstAt[0] = h.getLevel().getGameTime() - boss.sceneStart();
            }
        });
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            CoreTests.eq(h, MagmaTitan.PHASE_BEAT + boss.clipLag(), boss.beatTick(), "the beat: the clip's, shown its lag later");
            h.assertTrue(Math.abs(firstAt[0] - boss.beatTick() - 1) <= 1, "the first crack on the beat: " + firstAt[0] + ", beat " + boss.beatTick());
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ its drawn lava (stage c, Fx 2.0)

    /**
     * magma_fist's crack line is a surge of lava ({@link MagmaTitan#crackSurge}) and its hit is the surge's own front
     * ({@code Fx2Hits.waveHits}): the front runs a block a tick (the crack's pace), a point is hit on the tick the front
     * sweeps over it and not before or after, nobody beyond the line's end or beside it is, and the vertical reach is the
     * crest drawn there (a player a block up is hit, one on a 3-block pillar is not: the surge is 1.4 high).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "magma_fx_pure")
    public static void crackSurgeHitsFollowTheSurge(GameTestHelper h) {
        Vec3 o = new Vec3(100.5, 64, 200.5), dir = new Vec3(0, 0, 1);
        Telegraph line = Telegraph.line(o, o.add(dir.scale(MagmaTitan.CRACK_LENGTH)), MagmaTitan.CRACK_HALF_WIDTH);
        com.celestialascent.core.Fx2.Spec surge = MagmaTitan.crackSurge(line, dir).seed(7);
        CoreTests.eq(h, com.celestialascent.core.Fx2.Material.LAVA, surge.material(), "a surge of lava");
        for (int k = 0; k <= MagmaTitan.CRACK_LENGTH; k++) {
            h.assertTrue(Math.abs(com.celestialascent.core.Fx2Hits.waveFront(surge, k) - k) < 1e-9, "a block a tick, at " + k);
        }
        Vec3 at = o.add(0, 0, 4.5);
        h.assertFalse(com.celestialascent.core.Fx2Hits.waveHits(surge, 2, 3, at), "not before the front gets there");
        h.assertTrue(com.celestialascent.core.Fx2Hits.waveHits(surge, 4, 5, at), "hit as the front sweeps over it");
        h.assertFalse(com.celestialascent.core.Fx2Hits.waveHits(surge, 6, 7, at), "not after it has passed");
        h.assertTrue(com.celestialascent.core.Fx2Hits.waveHits(surge, 4, 5, at.add(0, 1, 0)), "a block up: under the crest");
        h.assertFalse(com.celestialascent.core.Fx2Hits.waveHits(surge, 4, 5, at.add(0, 3, 0)), "on a 3-block pillar: over it");
        for (int k = 1; k <= MagmaTitan.CRACK_LENGTH + 20; k++) {
            h.assertFalse(com.celestialascent.core.Fx2Hits.waveHits(surge, k - 1, k, o.add(0, 0, MagmaTitan.CRACK_LENGTH + 1.2)), "beyond its end, " + k);
            h.assertFalse(com.celestialascent.core.Fx2Hits.waveHits(surge, k - 1, k, o.add(1.3, 0, 5)), "beside it, " + k);
        }
        h.succeed();
    }

    /**
     * The lava geysers hit up the whole jet they draw ({@code Fx2Hits.tubeHead}, full on the impact): a flier hovering
     * 0.3 under the jet's head (far above a zone's own reach) is hit; one 0.6 over its head is not.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_geyser_column")
    public static void geyserJetsReachUpTheirColumn(GameTestHelper h) {
        // the jet's head stands GEYSER_HEIGHT over its circle on the impact: a flier 0.3 under it is in it, 0.6 over it not
        ServerPlayer low = flyer(h, new Vec3(8.5, 2 + MagmaTitan.GEYSER_HEIGHT - 0.3, 6.5));
        ServerPlayer high = flyer(h, new Vec3(3.5, 2 + MagmaTitan.GEYSER_HEIGHT + 0.6, 8.5));
        MagmaTitan boss = titan(h, TITAN_ON, 1);
        boss.setNoAi(true);
        target(h, boss, low);
        AiRuleTests.idle(boss);
        List<float[]> lowHits = hitLog(h, boss, low, START), highHits = hitLog(h, boss, high, START);
        BossAttack a = boss.attack("lava_geysers");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, low);
        });
        h.runAfterDelay(START + a.impactTick() - MagmaTitan.GEYSER_LEAD + 1, () -> h.assertTrue(boss.runningFx().stream().anyMatch(f ->
                f.spec().kind() == com.celestialascent.core.Fx2.Kind.TUBE && f.spec().material() == com.celestialascent.core.Fx2.Material.LAVA),
                "the jets shoot up before the impact"));
        h.runAfterDelay(START + a.impactTick() + 2, () -> {
            CoreTests.eq(h, 1, lowHits.size(), "the flier 0.3 under the jet's head, in it: " + describe(lowHits));
            CoreTests.eq(h, 0, highHits.size(), "the flier 0.6 over the jet's head: " + describe(highHits));
            done(h, boss, low, high);
            h.succeed();
        });
    }

    /**
     * The cataclysm's fissures hit up the wall of lava they draw ({@code Fx2Hits.wallHeight}, full as each set erupts): a
     * player hovering 2.7 blocks over a fissure (over a zone's own reach) is hit; one 4 blocks up, over the wall, is not.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_wall_column")
    public static void fissureWallsReachUpTheirWall(GameTestHelper h) {
        ServerPlayer low = flyer(h, NEAR), high = flyer(h, NEAR);
        MagmaTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        target(h, boss, low);
        AiRuleTests.idle(boss);
        List<float[]> lowHits = hitLog(h, boss, low, START), highHits = hitLog(h, boss, high, START);
        BossAttack a = boss.attack("cataclysm");
        h.onEachTick(() -> { // hold the two fliers over the first set's fissure (no physics: they stay where put)
            if (h.getTick() < START) return;
            double ang = boss.fissureAngle(), y = boss.getY();
            low.teleportTo(boss.getX() + Math.cos(ang) * 8, y + 2.7, boss.getZ() + Math.sin(ang) * 8);
            high.teleportTo(boss.getX() + Math.cos(ang) * 10, y + 4, boss.getZ() + Math.sin(ang) * 10);
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, low);
        });
        h.runAfterDelay(START + a.impactTick() + 3, () -> {
            CoreTests.eq(h, 1, lowHits.size(), "2.7 up over a fissure, in its wall: " + describe(lowHits));
            CoreTests.eq(h, 0, highHits.size(), "4 up, over the wall: " + describe(highHits));
            done(h, boss, low, high);
            h.succeed();
        });
    }

    /**
     * The breath's drawn fire stays inside what it hits (its cone: inside the wedge, at most {@link Telegraph#REACH_UP}
     * over the floor), at its stage-1 size: its top is at most REACH_UP + 0.5 over the floor everywhere, by the titan too
     * (both layers leave under the maw, {@code MagmaTitan.BREATH_JAW}: measured, the drawn top 2.36 at stage 1 and 2.70 at
     * stage 3, the bound 2.90; before, the core left from the maw itself and stood up to 3.12 over the floor 1.1 out, which
     * a near-titan allowance let pass), nowhere does it reach more than half a block past the cone's sides, and nothing it
     * draws reaches past the cone's reach (+ 0.5). Checked by the
     * bound (each layer's path, its radius at the most its wobble and lumps reach, {@code Fx2Shapes.tubeSwellMost}, lying
     * flat {@code Fx2Shapes.TUBE_FLAT} of it tall) and by every point it draws through its life, as aimed and for other
     * seeds. So a player standing on a rock the cone misses is never drawn in its fire.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_breath_extent")
    public static void breathFireStaysInItsCone(GameTestHelper h) {
        breathFireExtent(h, 0);
    }

    /** {@link #breathFireStaysInItsCone} at its stage-3 size (its maw higher and further out). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_breath_extent_3")
    public static void breathFireStaysInItsConeAtStageThree(GameTestHelper h) {
        breathFireExtent(h, 2);
    }

    private static void breathFireExtent(GameTestHelper h, int phase) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack breath = boss.attack("flame_breath");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(breath, p);
        });
        h.runAfterDelay(START + breath.impactTick() + 1, () -> {
            Telegraph cone = boss.aimZone();
            List<com.celestialascent.core.Fx2.Spec> fire = boss.attackFx().stream().map(com.celestialascent.core.Fx2.Handle::spec)
                    .filter(s -> s.material() == com.celestialascent.core.Fx2.Material.FIRE).toList();
            CoreTests.eq(h, 2, fire.size(), "the breath's two layers of fire");
            String bad = breathFireOutside(fire, cone);
            h.assertTrue(bad == null, "stage " + (phase + 1) + ", as aimed: " + bad);
            double a = Math.toRadians(cone.yaw());
            // both layers leave under the maw (BREATH_JAW)
            Vec3 dir = new Vec3(-Math.sin(a), 0, Math.cos(a)), mouth = fire.get(1).from().add(0, MagmaTitan.BREATH_JAW, 0);
            CoreTests.eq(h, fire.get(0).from(), fire.get(1).from(), "both layers leave from the same point under the maw");
            for (long seed : new long[]{7, -123456789L, 0x5DEECE66DL}) {
                bad = breathFireOutside(MagmaTitan.breathFire(mouth, cone.origin(), dir, fire.get(0).ticks(), seed), cone);
                h.assertTrue(bad == null, "stage " + (phase + 1) + ", seed " + seed + ": " + bad);
            }
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The breath's smoke (cleanup item 10): a few soft puffs over its far end, never at eye height. An uncut breath gives
     * some and at most 10, each {@link MagmaTitan#BREATH_PUFF_LIFT} to that + 0.6 over the cone's apex floor, from
     * {@link MagmaTitan#BREATH_PUFF_FROM} of its reach to its end along the breath, and inside its width.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_breath_smoke")
    public static void breathSmokeIsAFewPuffsOverItsFarEnd(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack breath = boss.attack("flame_breath");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(breath, p);
        });
        h.runAfterDelay(START + breath.impactTick() + breath.activeTicks() + 4, () -> {
            Telegraph cone = boss.aimZone();
            List<Vec3> puffs = List.copyOf(boss.breathPuffs());
            h.assertTrue(!puffs.isEmpty() && puffs.size() <= 10, "smoke puffs over an uncut breath (1 to 10): " + puffs.size());
            Vec3 o = cone.origin();
            double a = Math.toRadians(cone.yaw()), tan = Math.tan(Math.toRadians(MagmaTitan.BREATH_HALF_ANGLE));
            for (Vec3 q : puffs) {
                double dx = q.x - o.x, dz = q.z - o.z, up = q.y - o.y;
                double ahead = -dx * Math.sin(a) + dz * Math.cos(a), side = Math.abs(dx * Math.cos(a) + dz * Math.sin(a));
                h.assertTrue(up >= MagmaTitan.BREATH_PUFF_LIFT - 1e-6 && up <= MagmaTitan.BREATH_PUFF_LIFT + 0.6 + 1e-6,
                        String.format(java.util.Locale.ROOT, "a puff %.2f over the apex floor (%.1f to %.1f)", up,
                                MagmaTitan.BREATH_PUFF_LIFT, MagmaTitan.BREATH_PUFF_LIFT + 0.6));
                h.assertTrue(ahead >= MagmaTitan.BREATH_PUFF_FROM * MagmaTitan.BREATH_REACH - 1e-6 && ahead <= MagmaTitan.BREATH_REACH + 1e-6,
                        String.format(java.util.Locale.ROOT, "a puff %.2f out along the breath (%.1f to %.1f)", ahead,
                                MagmaTitan.BREATH_PUFF_FROM * MagmaTitan.BREATH_REACH, (double) MagmaTitan.BREATH_REACH));
                h.assertTrue(side <= ahead * tan + 1e-6,
                        String.format(java.util.Locale.ROOT, "a puff %.2f to the side at %.2f out: inside the cone", side, ahead));
            }
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Where the breath's fire reaches out of its cone (as {@link #breathFireStaysInItsCone} reads it), or null. */
    private static String breathFireOutside(List<com.celestialascent.core.Fx2.Spec> fire, Telegraph cone) {
        double[] out = new double[com.celestialascent.core.Fx2Shapes.OUT];
        for (com.celestialascent.core.Fx2.Spec s : fire) {
            String layer = s.has(com.celestialascent.core.Fx2.TURBULENT) ? "the torrent" : "the core";
            double most = com.celestialascent.core.Fx2Shapes.tubeSwellMost(s);
            double flat = s.has(com.celestialascent.core.Fx2.SHALLOW) ? com.celestialascent.core.Fx2Shapes.TUBE_FLAT : 1;
            for (int i = 0; i <= 200; i++) { // the bound: its path, its radius at its lumps' peak, flat
                Vec3 c = com.celestialascent.core.Fx2Hits.tubePoint(s, i / 200.0);
                double r = com.celestialascent.core.Fx2Hits.tubeRadius(s, i / 200.0) * most;
                String bad = fireOutside(cone, c.x, c.y + r * flat, c.z, r, false);
                if (bad != null) return layer + "'s bound " + bad;
            }
            for (double t = 0; t <= s.ticks(); t++) { // every point it draws
                for (int i = 0; i < 32; i++) {
                    for (int j = 0; j <= 48; j++) {
                        com.celestialascent.core.Fx2Shapes.surface(s, 0, t, i / 32.0, j / 48.0, out);
                        String bad = fireOutside(cone, out[0], out[1], out[2], 0, true);
                        if (bad != null) return layer + " drawn at t=" + t + " " + bad;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Whether a point of the breath's fire ({@code r} wide either side of it, level) lies out of its cone as
     * {@link #breathFireStaysInItsCone} reads it ({@code reach}: past the cone's reach too): what is wrong, or null.
     */
    private static String fireOutside(Telegraph cone, double x, double y, double z, double r, boolean reach) {
        Vec3 o = cone.origin();
        double a = Math.toRadians(cone.yaw()), cos = Math.cos(a), sin = Math.sin(a);
        double dx = x - o.x, dz = z - o.z;
        double side = Math.abs(dx * cos + dz * sin) + r, ahead = -dx * sin + dz * cos;
        double past = side - Math.max(0, ahead) * Math.tan(Math.toRadians(cone.size()));
        if (y - o.y > Telegraph.REACH_UP + 0.5 + 1e-6) {
            return String.format("reaches %.2f over the floor %.2f out (at most %.2f)", y - o.y, ahead, Telegraph.REACH_UP + 0.5);
        }
        if (past > 0.5 + 1e-6) return String.format("reaches %.2f past the cone's side %.2f out", past, ahead);
        if (reach && Math.hypot(dx, dz) > cone.length() + 0.5 + 1e-6) return String.format("reaches %.2f out, past the cone's reach", Math.hypot(dx, dz));
        return null;
    }

    /**
     * The drawn effects start and stop with their attack and their hazards: the breath's flames shoot out before its
     * impact and stop when a stagger cuts it; a lava pool's lava is drawn while the pool stands and goes with it at the
     * stage change; and once the titan is dead and gone none of its effects is left.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "magma_fx_lifecycle")
    public static void effectsStartAndStopWithTheirAttacks(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        hitLog(h, boss, p, START);
        BossAttack breath = boss.attack("flame_breath"), pool = boss.attack("lava_pool");
        int t0 = START;
        h.runAfterDelay(t0, () -> {
            boss.setNoAi(false);
            boss.forceAttack(breath, p);
        });
        h.runAfterDelay(t0 + breath.impactTick() + 1, () -> {
            h.assertTrue(boss.attackFx().size() >= 3, "the flames fill the cone on the impact: " + boss.attackFx().size());
            h.assertTrue(boss.attackFx().stream().filter(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.TUBE
                    && f.spec().material() == com.celestialascent.core.Fx2.Material.FIRE).count() == 2,
                    "a torrent of fire: two wide layers of the fire material, its head at the cone's end on the impact");
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p, p), (float) (0.07 * boss.effectiveMaxHealth()));
            boss.addPoise(CelestialBoss.POISE_SHARE);
        });
        h.runAfterDelay(t0 + breath.impactTick() + 3, () -> {
            h.assertTrue(boss.isStaggered(), "staggered");
            CoreTests.eq(h, List.of(), boss.attackFx(), "the stagger stopped the flames");
        });
        int t1 = t0 + breath.impactTick() + 3 + CelestialBoss.STAGGER_TICKS + 4;
        h.runAfterDelay(t1, () -> boss.forceAttack(pool, p));
        h.runAfterDelay(t1 + pool.impactTick() + 2, () -> {
            h.assertTrue(!boss.pools().isEmpty() && boss.poolFx().size() == boss.pools().size(), "each pool's lava drawn: "
                    + boss.poolFx().size() + " of " + boss.pools().size());
            boss.setHealth(boss.getMaxHealth() * 0.3f); // stage 3: the pools go
        });
        h.runAfterDelay(t1 + pool.impactTick() + 5, () -> CoreTests.eq(h, List.of(), boss.poolFx(), "the pools' lava went with them"));
        h.runAfterDelay(t1 + pool.impactTick() + 8, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(t1 + pool.impactTick() + 10 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "dead and gone");
            CoreTests.eq(h, List.of(), boss.runningFx(), "no effect left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The obsidian shell is part of the model ({@link MagmaTitan#SHELL_BONES}, shown by the renderer through
     * {@code CelestialBoss.toggledBones}): hidden without a shell, all eight grown in after it rises (synced: the client
     * reads the same), a plate hidden for each eighth lost, all hidden once it breaks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_shell_parts")
    public static void shellIsPartOfTheModel(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, TITAN_ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        CoreTests.eq(h, MagmaTitan.SHELL_BONES, boss.toggledBones(), "the shell's parts");
        CoreTests.eq(h, MagmaTitan.SHELL_PLATES, MagmaTitan.SHELL_BONES.size(), "a part per plate");
        BossAttack a = boss.attack("obsidian_shell");
        h.runAfterDelay(START, () -> {
            for (String b : MagmaTitan.SHELL_BONES) CoreTests.eq(h, 0f, boss.boneShown(b, 0), b + " hidden without a shell");
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.SHELL_GROW + 2, () -> {
            h.assertTrue(boss.shellHolds(), "the shell holds");
            for (String b : MagmaTitan.SHELL_BONES) CoreTests.eq(h, 1f, boss.boneShown(b, 0), b + " grown in");
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p, p), boss.shellHealth() * 0.5f + 1);
        });
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.SHELL_GROW + 3, () -> {
            int left = boss.shellPlates();
            h.assertTrue(left < MagmaTitan.SHELL_PLATES && left > 0, "plates fell off: " + left);
            for (int k = 0; k < MagmaTitan.SHELL_PLATES; k++) {
                float shown = boss.boneShown(MagmaTitan.SHELL_BONES.get(k), 0);
                h.assertTrue(k < left ? shown > 0 : shown == 0, MagmaTitan.SHELL_BONES.get(k) + " shown " + shown + " with " + left + " left");
            }
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p, p), boss.shellHealth() * 3 + 10);
        });
        h.runAfterDelay(START + a.impactTick() + MagmaTitan.SHELL_GROW + 5, () -> {
            h.assertFalse(boss.shellHolds(), "broken");
            for (String b : MagmaTitan.SHELL_BONES) CoreTests.eq(h, 0f, boss.boneShown(b, 0), b + " gone with the shell");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Its long effects reach a player who starts watching it late, at the point they have reached (BossFx's resend): the
     * stage-3 streams' lava, each segment sent with the ticks it has run.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "magma_fx_late_joiner", skyAccess = true)
    public static void longEffectsReachLateJoiners(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        MagmaTitan boss = titan(h, CENTRE_AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 30, () -> {
            h.assertTrue(!boss.streamFx().isEmpty(), "the streams' lava is drawn");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            List<com.celestialascent.boss.BossFxPayload> got = new ArrayList<>();
            List<com.celestialascent.boss.BossFx.Sent> all = boss.fxSent();
            for (int i = mark; i < all.size(); i++) if (all.get(i).player().equals(late.getUUID())) got.add(all.get(i).payload());
            for (com.celestialascent.core.Fx2.Handle f : boss.streamFx()) {
                h.assertTrue(got.stream().anyMatch(m -> m.op() == com.celestialascent.boss.BossFxPayload.START && m.id() == f.id()
                        && m.elapsed() == f.age() && m.elapsed() > 0), "the late joiner gets stream lava " + f.id() + " at its age " + f.age());
            }
            h.getLevel().getServer().getPlayerList().remove(late);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Its real stage-3 worst case holds the effect budget (StormTitanTests.holdsAtHigh: the client's budget over the
     * effects it runs, each at its distance from its target's eyes, about 7.5 blocks off; at high, medium and low the mix
     * costs no more than that quality's budget, nothing lowered): four players, so four lava pools and four aimed globs a
     * volley; its streams' lava and its heat; the pools standing while the molten rain falls (bombs, splashes), then the
     * cataclysm's seams, walls and rock (a second pool cast first); the pools again, then the meteors (three volleys of
     * four landing 12 ticks apart, their splashes standing together); the pools again, then the flame breath cast with the
     * four pools still standing (the polish review's case: the breath has no stage gate). 17 moments; the most at each quality and the most
     * effects at once (at most StormTitanTests.MIX_MAX_EFFECTS) are logged. Its random draws are seeded: the same numbers
     * every run.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1700, batch = "magma_fx_budget", skyAccess = true)
    public static void stageThreeMixHoldsAtHigh(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 0.5));
        ServerPlayer[] others = {Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 5.5)), Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 5.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 14.5))};
        MagmaTitan boss = titan(h, CENTRE_AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        holdInPlace(h, () -> boss);
        hitLog(h, boss, p, 0);
        for (ServerPlayer o : others) hitLog(h, boss, o, 0);
        long[] worst = {0, 0, 0, 0};
        int[] samples = {0};
        BossAttack pool = boss.attack("lava_pool"), rain = boss.attack("molten_rain"), cata = boss.attack("cataclysm"),
                meteor = boss.attack("meteor");
        // the stage changes seeded too (its cracks and its streams are laid out from its random draws)
        h.runAfterDelay(START, () -> seeded(boss, 7).setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + CelestialBoss.TRANSITION_TICKS + 20, () -> seeded(boss, 8).setHealth(boss.getMaxHealth() * 0.3f));
        int t0 = START + 2 * CelestialBoss.TRANSITION_TICKS + 50;
        // each attack's random draws (strays, offsets, seeds) seeded as it starts: the same numbers every run
        h.runAfterDelay(t0, () -> seeded(boss, 1).forceAttack(pool, p));
        int t1 = t0 + pool.duration() + 1;
        h.runAfterDelay(t1, () -> seeded(boss, 2).forceAttack(rain, p));
        for (int k : new int[]{2, 17, 31, 60}) h.runAfterDelay(t1 + rain.impactTick() + k, () -> StormTitanTests.holdsAtHigh(h, boss, p.getEyePosition(), "the molten rain", worst, samples));
        int tp = t1 + rain.duration() + 2;
        h.runAfterDelay(tp, () -> seeded(boss, 3).forceAttack(pool, p)); // the four players' pools again under the cataclysm
        int t2 = tp + pool.duration() + 1;
        h.runAfterDelay(t2, () -> seeded(boss, 4).forceAttack(cata, p));
        for (int k : new int[]{-6, 1, 14, 31}) h.runAfterDelay(t2 + cata.impactTick() + k, () -> StormTitanTests.holdsAtHigh(h, boss, p.getEyePosition(), "the cataclysm", worst, samples));
        int tq = t2 + cata.duration() + 2;
        h.runAfterDelay(tq, () -> seeded(boss, 5).forceAttack(pool, p)); // the pools again, then the meteors on all four players
        int t3 = tq + pool.duration() + 1;
        h.runAfterDelay(t3, () -> seeded(boss, 6).forceAttack(meteor, p));
        // from the third volley's landing on (k 24) three volleys' splashes stand together
        for (int k : new int[]{24, 26, 28, 31}) h.runAfterDelay(t3 + meteor.impactTick() + k, () -> StormTitanTests.holdsAtHigh(h, boss, p.getEyePosition(), "the meteors", worst, samples));
        // the pools once more, then the flame breath over them while they still stand (the breath has no stage gate)
        BossAttack breath = boss.attack("flame_breath");
        int tr = t3 + meteor.duration() + 2;
        h.runAfterDelay(tr, () -> seeded(boss, 9).forceAttack(pool, p));
        int t4 = tr + pool.duration() + 1;
        h.runAfterDelay(t4, () -> seeded(boss, 10).forceAttack(breath, p));
        long[] breathWorst = {0, 0, 0, 0};
        for (int k : new int[]{-3, 1, 6, 13, 20}) h.runAfterDelay(t4 + breath.impactTick() + k, () -> StormTitanTests.holdsAtHigh(h, boss, p.getEyePosition(), "the flame breath over the pools", breathWorst, samples));
        h.runAfterDelay(t4 + breath.impactTick() + 23, () -> {
            com.mojang.logging.LogUtils.getLogger().info("[MagmaFx] the flame breath over four standing pools cost at most {} at high, {} at medium, {} at low;"
                    + " at most {} effects at once", breathWorst[0], breathWorst[1], breathWorst[2], breathWorst[3]);
            for (int q = 0; q < 4; q++) worst[q] = Math.max(worst[q], breathWorst[q]);
            CoreTests.eq(h, 17, samples[0], "moments looked at");
            h.assertTrue(!boss.streamFx().isEmpty(), "the streams' lava was drawn");
            h.assertTrue(worst[3] <= StormTitanTests.MIX_MAX_EFFECTS, "at most " + StormTitanTests.MIX_MAX_EFFECTS + " effects at once: " + worst[3]);
            com.mojang.logging.LogUtils.getLogger().info("[MagmaFx] the Magma Titan's 4-player stage-3 worst case cost at most {} at high, {} at medium, {} at low;"
                    + " at most {} effects at once", worst[0], worst[1], worst[2], worst[3]);
            done(h, boss, p, others[0], others[1], others[2]);
            h.succeed();
        });
    }

    /** Whether a drawn effect of {@code kind} (and {@code material}, or any for null) still runs. */
    private static boolean drawing(CelestialBoss boss, com.celestialascent.core.Fx2.Kind kind, com.celestialascent.core.Fx2.Material material) {
        return boss.runningFx().stream().anyMatch(f -> f.spec().kind() == kind && (material == null || f.spec().material() == material));
    }

    /**
     * An attack cut short stops what it drew for its hit to come (CelestialBoss.attackEndedEarly in its onEnd): the
     * geysers' bubbling pools and jets, the cataclysm's seams and walls. A finished attack's effects run out on their own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "magma_fx_cuts")
    public static void cutAttacksStopTheirEffects(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        MagmaTitan boss = titan(h, CENTRE_ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        hitLog(h, boss, p, START);
        var LAVA = com.celestialascent.core.Fx2.Material.LAVA;
        BossAttack geysers = boss.attack("lava_geysers"), cata = boss.attack("cataclysm");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(geysers, p);
        });
        h.runAfterDelay(START + geysers.impactTick() - MagmaTitan.GEYSER_LEAD + 2, () -> {
            h.assertTrue(drawing(boss, com.celestialascent.core.Fx2.Kind.TUBE, LAVA), "the jets shoot up");
            h.assertTrue(drawing(boss, com.celestialascent.core.Fx2.Kind.POOL, LAVA), "the ground bubbles");
            boss.abortAttack();
            h.assertFalse(drawing(boss, com.celestialascent.core.Fx2.Kind.TUBE, LAVA), "the cut stopped the jets");
            h.assertFalse(drawing(boss, com.celestialascent.core.Fx2.Kind.POOL, LAVA), "and the bubbling pools");
            CoreTests.eq(h, List.of(), boss.attackFx(), "nothing of it left");
        });
        int t1 = START + geysers.impactTick() + 10;
        h.runAfterDelay(t1, () -> boss.forceAttack(cata, p));
        h.runAfterDelay(t1 + 3, () -> {
            h.assertTrue(drawing(boss, com.celestialascent.core.Fx2.Kind.WALL, LAVA), "the seams glow");
            boss.abortAttack(); // long before the walls would rise: only the seams' own stop takes them away
            h.assertFalse(drawing(boss, com.celestialascent.core.Fx2.Kind.WALL, LAVA), "the cut stopped the seams");
            CoreTests.eq(h, List.of(), boss.attackFx(), "nothing of it left");
        });
        int t2 = t1 + 8;
        h.runAfterDelay(t2, () -> boss.forceAttack(cata, p));
        h.runAfterDelay(t2 + cata.impactTick() - MagmaTitan.FISSURE_RISE + 2, () -> {
            h.assertTrue(drawing(boss, com.celestialascent.core.Fx2.Kind.WALL, LAVA), "the walls rise");
            boss.abortAttack();
            h.assertFalse(drawing(boss, com.celestialascent.core.Fx2.Kind.WALL, LAVA), "the cut stopped the seams and the walls");
        });
        h.runAfterDelay(t2 + cata.impactTick() + 4, () -> {
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The fire geyser cut short stops its jet and the gobs thrown up round it (its attackFx, CelestialBoss.attackEndedEarly). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "magma_fx_cuts_geyser", skyAccess = true)
    public static void cutFireGeyserStopsItsJet(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        MagmaTitan boss = titan(h, TITAN_ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinionsAsTheyCome(h, boss);
        BossAttack geyser = boss.attack("fire_geyser");
        var LAVA = com.celestialascent.core.Fx2.Material.LAVA;
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(geyser, p);
        });
        h.runAfterDelay(START + geyser.impactTick() - MagmaTitan.FIRE_JET_LEAD + 1, () -> {
            h.assertTrue(drawing(boss, com.celestialascent.core.Fx2.Kind.TUBE, LAVA), "the jet climbs");
            h.assertTrue(!boss.attackFx().isEmpty(), "its effects are the attack's");
            boss.abortAttack();
            h.assertFalse(drawing(boss, com.celestialascent.core.Fx2.Kind.TUBE, LAVA), "the cut stopped the jet");
            CoreTests.eq(h, List.of(), boss.attackFx(), "nothing of it left");
        });
        h.runAfterDelay(START + geyser.impactTick() + 4, () -> {
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The boss with its random source seeded for draw {@code k} (a mix test's numbers repeat run to run). */
    static <B extends CelestialBoss> B seeded(B boss, int k) {
        boss.getRandom().setSeed(20261130L + 7919L * k);
        return boss;
    }

    /** The running effect of the boss whose spec is {@code spec} (the one sent), or null. */
    private static com.celestialascent.core.Fx2.Handle sentAs(CelestialBoss boss, com.celestialascent.core.Fx2.Spec spec) {
        return boss.runningFx().stream().filter(f -> f.spec().equals(spec)).findFirst().orElse(null);
    }

    /**
     * Every hit that reads a drawn shape reads it as it was sent ({@code handle.spec()}: BossFx seeds a spec without a
     * seed, and the crest's height varies with the seed): the crack surge, the geysers' jets and the cataclysm's walls
     * are each the spec of an effect the boss runs, seeded.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "magma_fx_sent")
    public static void hitsReadTheSpecsAsSent(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        MagmaTitan boss = titan(h, TITAN_ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        hitLog(h, boss, p, START);
        BossAttack fist = boss.attack("magma_fist"), geysers = boss.attack("lava_geysers"), cata = boss.attack("cataclysm");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(fist, p);
        });
        h.runAfterDelay(START + fist.impactTick() + MagmaTitan.FIST_SLIDE_TICKS + 2, () -> {
            com.celestialascent.core.Fx2.Spec s = boss.surgeHit();
            h.assertTrue(s != null && s.seed() != 0, "the surge's hit spec is seeded: " + s);
            h.assertTrue(sentAs(boss, s) != null, "the surge's hit spec is the one sent");
        });
        int t1 = START + fist.duration() + 4;
        h.runAfterDelay(t1, () -> boss.forceAttack(geysers, p));
        h.runAfterDelay(t1 + geysers.impactTick(), () -> {
            h.assertTrue(!boss.geyserJets().isEmpty(), "jets");
            for (com.celestialascent.core.Fx2.Spec s : boss.geyserJets()) {
                h.assertTrue(s.seed() != 0 && sentAs(boss, s) != null, "a jet's hit spec is the one sent: " + s);
            }
        });
        int t2 = t1 + geysers.duration() + 4;
        h.runAfterDelay(t2, () -> boss.forceAttack(cata, p));
        h.runAfterDelay(t2 + cata.impactTick(), () -> {
            h.assertTrue(!boss.fissureWalls().isEmpty(), "walls");
            for (com.celestialascent.core.Fx2.Spec s : boss.fissureWalls()) {
                h.assertTrue(s.seed() != 0 && sentAs(boss, s) != null, "a wall's hit spec is the one sent: " + s);
            }
        });
        h.runAfterDelay(t2 + cata.impactTick() + 3, () -> {
            done(h, boss, p);
            h.succeed();
        });
    }
}
