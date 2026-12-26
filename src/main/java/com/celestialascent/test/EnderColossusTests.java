package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.HealingCrystal;
import com.celestialascent.empire.Riftling;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.progress.Progress;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Ender Colossus on the 2.0 framework: every attack runs to its end on a real Colossus and lands on a survival
 * player, holding still through its recovery; the combo; the ender beam's zone and cover; the rifts it steps through
 * (behind its target, never over a drop, checked again as it steps); the grab and the throw toward home, onto ground;
 * its bullets' gap, their projectile hit and those left without an owner; the inversion and the well (whose pull a
 * walker escapes, trap 10's model); the rift storm across a reload; the healing crystals, their pillars and their
 * stand-ins without arena edits, across an unload, a cut attack and a cancelled death, and no dragon's; the guards and
 * Riftlings of its stage changes (the guards hold through the scene and die with it, dropping nothing, also across
 * unloads); the hiding answer and the AI rules with its own moves; and a real fight whose arena is restored.
 *
 * <p>The Colossus stands in the test floor (stone at y 1) where it must not move, and on it (y 2) where it must. Each
 * Colossus's only target is its test's player ({@link AiRuleTests#pin}). Survival test players cannot be hurt for their
 * first 60 ticks, so attacks start at {@link #START}. Moves that reach other tests' players (a 16-block inversion, the
 * well's pull, bullets aimed at every player around, the ambush of the farthest player), arena edits past the floor and
 * stage changes (guards and Riftlings) have batches of their own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EnderColossusTests {
    private EnderColossusTests() {}

    private static final String ATTACKS = "colossus_attacks", MECHANICS = "colossus_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the Colossus stands: in the floor (it cannot walk there), and on it (it can move, without AI). */
    private static final BlockPos AT = new BlockPos(8, 1, 11), ON = new BlockPos(8, 2, 11);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 7.5), MID = new Vec3(8.5, 2, 5.5), FAR = new Vec3(8.5, 2, 3.5);

    // ------------------------------------------------------------------ helpers

    /** An Ender Colossus in {@code phase} (loaded so, without a stage change: no scene, pillars, guards or Riftlings), no intro. */
    static EnderColossus colossus(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        EnderColossus boss = Empire.COLOSSUS.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        boss.moveTo(pos.x, pos.y, pos.z, 180, 0);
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

    /** Damage the boss deals to a player, summed: the player is healed back to full every tick. */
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
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /**
     * Forces the chunks within {@code radius} chunks of the test's middle that are not forced yet, so what stands there
     * ticks (crystals on pillars 10 blocks out): the GameTest grid starts anywhere, so a chunk beside a test's floor may be
     * loaded without ticking, and an entity there never acts. Returns what puts them back.
     */
    static Runnable tickArea(GameTestHelper h, int radius) {
        ServerLevel level = h.getLevel();
        net.minecraft.world.level.ChunkPos mid = new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(8, 1, 8)));
        // Its ground while it runs, too: what stands there stays this test's (FailedTestCleanup).
        FailedTestCleanup.holdGround(h, new AABB((mid.x - radius) << 4, h.getBounds().minY - 32, (mid.z - radius) << 4,
                (mid.x + radius + 1) << 4, h.getBounds().maxY + 32, (mid.z + radius + 1) << 4));
        List<net.minecraft.world.level.ChunkPos> forced = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                net.minecraft.world.level.ChunkPos c = new net.minecraft.world.level.ChunkPos(mid.x + dx, mid.z + dz);
                if (level.getForcedChunks().contains(c.toLong())) continue;
                level.setChunkForced(c.x, c.z, true);
                forced.add(c);
            }
        }
        // Forced is not ticking yet: a crystal there stayed "ticking false age 0" and never left. They tick first.
        CoreTests.untilTheyTick(level, mid.x, mid.z, radius);
        return () -> {
            for (net.minecraft.world.level.ChunkPos c : forced) level.setChunkForced(c.x, c.z, false);
        };
    }

    /** Takes away its guards (minor Sentinel Constructs) and its Riftlings every tick: they would fight the test players. */
    private static void noAdds(GameTestHelper h, CelestialBoss boss) {
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard();
            for (SentinelConstruct g : guards(h, boss)) g.discard();
        });
    }

    private static List<SentinelConstruct> guards(GameTestHelper h, CelestialBoss boss) {
        return h.getLevel().getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(32), CelestialBoss::minorBoss);
    }

    /** The block states of the floor and the six layers above it, and a ring of 13 blocks beyond it, by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = -12; x < 28; x++) {
            for (int z = -12; z < 28; z++) {
                for (int y = 1; y <= 7; y++) {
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

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a Colossus in {@code phase} standing on the floor, its target at {@code playerAt}, after
     * {@code setup}, and runs it to its end: the Colossus is alive, a damaging attack has hurt the player, and through its
     * whole RECOVERY it held still, kept the attack as its current one and dealt no ultimate damage. {@code after} adds
     * checks {@code extra} ticks after the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, Vec3 playerAt, boolean flying, boolean damages, int extra,
                                   Consumer<EnderColossus> setup, BiConsumer<EnderColossus, ServerPlayer> after) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        EnderColossus boss = colossus(h, ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the Colossus has " + id);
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
            if (setup != null) setup.accept(boss);
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
            running[0] = true;
        });
        h.runAfterDelay(START + a.duration() + 4 + extra, () -> {
            h.assertTrue(boss.isAlive(), id + ": the Colossus survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player" + bulletsLeft(h));
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The shulker bullets still about, where, and whether their chunk ticks (a message for a failed bullet test). */
    private static String bulletsLeft(GameTestHelper h) {
        List<String> out = new ArrayList<>();
        for (ShulkerBullet b : h.getLevel().getEntitiesOfClass(ShulkerBullet.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(48))) {
            out.add(h.relativeVec(b.position()) + (h.getLevel().isPositionEntityTicking(b.blockPosition()) ? "" : " (not ticking)"));
        }
        BulletLog log = BULLET_LOGS.get(h);
        return (out.isEmpty() ? "" : "; bullets left: " + out) + (log == null ? "" : "; where each bullet was last seen: " + log.trail().values());
    }

    /**
     * What {@link #trackBullets} saw: each shulker bullet's last place (relative) by UUID, and the bullets of the watched
     * Colossus (its own, marked as its) by UUID.
     */
    private record BulletLog(Map<java.util.UUID, String> trail, Set<java.util.UUID> fired) {}

    private static final Map<GameTestHelper, BulletLog> BULLET_LOGS = new WeakHashMap<>();

    /**
     * Watches the shulker bullets around the test every tick: where each was last seen (for {@link #bulletsLeft}), and
     * which the Colossus {@code boss} (the one now: a reload makes a new one) fired, marked as its.
     */
    private static BulletLog trackBullets(GameTestHelper h, java.util.function.Supplier<? extends Entity> boss, ServerPlayer p) {
        BulletLog log = new BulletLog(new java.util.LinkedHashMap<>(), new java.util.HashSet<>());
        BULLET_LOGS.put(h, log);
        h.onEachTick(() -> {
            Entity b0 = boss.get();
            for (ShulkerBullet b : h.getLevel().getEntitiesOfClass(ShulkerBullet.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(48))) {
                Vec3 at = h.relativeVec(b.position());
                log.trail().put(b.getUUID(), String.format("(%.1f %.1f %.1f) to player %.1f, in the Colossus %b", at.x, at.y, at.z,
                        b.distanceTo(p), b0.getBoundingBox().inflate(0.3).contains(b.position())));
                if (b.getOwner() == b0 && EnderColossus.isColossusBullet(b)) log.fired().add(b.getUUID());
            }
        });
        return log;
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void voidSlamRuns(GameTestHelper h) {
        attackRuns(h, "void_slam", 0, NEAR, false, true, 0, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void enderBeamRuns(GameTestHelper h) {
        attackRuns(h, "ender_beam", 0, MID, false, true, 0, null, null);
    }

    /** rift_blink: it steps through its rift to behind the player (it faces the Colossus, so between them now) and slams. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void riftBlinkRuns(GameTestHelper h) {
        attackRuns(h, "rift_blink", 0, FAR, false, true, 0, null, (b, p) ->
                h.assertTrue(b.position().distanceTo(p.position()) < 5, "it stepped out next to its target: " + b.position().distanceTo(p.position())));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void skyInversionRuns(GameTestHelper h) {
        attackRuns(h, "sky_inversion", 0, new Vec3(8.5, 10, 4.5), true, true, 0, null, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the flier is grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    /** portal_ambush: out behind the (farthest, here the only) player, it grabs it, holds it and throws it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_ambush")
    public static void portalAmbushRuns(GameTestHelper h) {
        attackRuns(h, "portal_ambush", 0, FAR, false, true, 0, null, (b, p) ->
                h.assertTrue(b.ambushHeld() == null, "it let go"));
    }

    /**
     * shulker_barrage: it fires its bullets, the Colossus's own (marked), three of its five shots at a lone player (every
     * second shot, BULLET_GAP apart). Whether a homing bullet then reaches a player standing still is vanilla's chance:
     * a bullet keeps the axis it chose for 10 to 50 ticks, and one heading down beside the player bursts on the floor
     * (it happened in about a fifth of the runs), so the hit is tested on its own ({@link #bulletReachingAPlayerHits}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_barrage")
    public static void shulkerBarrageRuns(GameTestHelper h) {
        BulletLog[] log = {null};
        attackRuns(h, "shulker_barrage", 1, MID, false, false, 2, b -> log[0] = trackBullets(h, () -> b, (ServerPlayer) b.getTarget()),
                (b, p) -> CoreTests.eq(h, 3, log[0].fired().size(), "bullets it fired at the lone player"));
    }

    /**
     * A bullet of the Colossus that reaches a player hits through the Colossus, on the real impact path (vanilla's
     * ProjectileImpactEvent, Bullets): set off just beside the player's chest and moving into it, so it cannot miss (a hit
     * is its move clipped against the target's box: one that starts inside the box never enters it), it bursts and the
     * player takes the Colossus's projectile hit and floats.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void bulletReachingAPlayerHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, AT, 1);
        boss.setNoAi(true);
        float[] dealt = tracker(h, boss, p);
        ShulkerBullet[] b = {null};
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            b[0] = new ShulkerBullet(h.getLevel(), boss, p, Direction.Axis.Y);
            b[0].setPos(p.getX() + 0.8, p.getY() + 1, p.getZ());
            b[0].setDeltaMovement(-0.3, 0, 0);
            EnderColossus.markBullet(b[0]);
            h.getLevel().addFreshEntity(b[0]);
        });
        h.runAfterDelay(START + 3, () -> {
            h.assertTrue(b[0].isRemoved(), "the bullet burst on the player");
            h.assertTrue(dealt[0] > 0, "the player was hit by the Colossus");
            h.assertTrue(p.hasEffect(MobEffects.LEVITATION), "and floats");
            p.removeAllEffects();
            done(h, boss, p);
            h.succeed();
        });
    }

    /** healing_crystals: a crystal on each pillar it could raise; it mends. In a batch of its own (pillars past the floor). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_crystals_run")
    public static void healingCrystalsRuns(GameTestHelper h) {
        float[] before = {0};
        attackRuns(h, "healing_crystals", 1, MID, false, false, 30, b -> {
            b.setHealth(b.getMaxHealth() * 0.5f);
            before[0] = b.getHealth() / b.getMaxHealth();
        }, (b, p) -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, b.healingCrystals().size(), "crystals standing");
            h.assertTrue(b.getHealth() / b.getMaxHealth() > before[0] + 0.5f * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL, "the crystals mend it");
            h.assertTrue(b.arena().count() > 0, "its pillars stand");
        });
    }

    /** inversion: the player floats, then is slammed down (hurt and grounded). In a batch of its own (16 blocks round it). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "colossus_inversion")
    public static void inversionRuns(GameTestHelper h) {
        boolean[] floated = {false};
        ServerPlayer[] who = {null};
        h.onEachTick(() -> {
            if (who[0] != null && who[0].hasEffect(MobEffects.LEVITATION)) floated[0] = true;
        });
        attackRuns(h, "inversion", 1, MID, false, true, 0, b -> who[0] = (ServerPlayer) b.getTarget(), (b, p) -> {
            h.assertTrue(floated[0], "the player floated");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "and was slammed down, grounded");
            h.assertFalse(p.hasEffect(MobEffects.LEVITATION), "no longer floating");
        });
    }

    /** The ultimate: the player is pulled in, lifted and crushed; a stagger follows. In a batch of its own (the pull). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "colossus_well")
    public static void gravityWellRuns(GameTestHelper h) {
        attackRuns(h, "gravity_well", 2, NEAR, false, true, 0, null, (b, p) ->
                h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the Colossus"));
    }

    /**
     * rift_storm: four rifts open and fire the Colossus's bullets while the Colossus is free again. A rift fires only at
     * an enemy it sees: here the two behind it stand past the test's barrier wall (7 blocks out from a Colossus 4.5
     * blocks from the edge), so the two in front fire, at 0, 16, 64 and 80 ticks after the impact: at least three bullets
     * in the 83 ticks watched. The hit itself: {@link #bulletReachingAPlayerHits}.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "colossus_storm")
    public static void riftStormRuns(GameTestHelper h) {
        BulletLog[] log = {null};
        attackRuns(h, "rift_storm", 2, MID, false, false, 60, b -> log[0] = trackBullets(h, () -> b, (ServerPlayer) b.getTarget()), (b, p) -> {
            CoreTests.eq(h, EnderColossus.RIFTS, b.riftSpots().size(), "rifts open");
            h.assertTrue(log[0].fired().size() >= 3, "the rifts that see the player fired: " + log[0].fired().size() + bulletsLeft(h));
        });
    }

    /**
     * A channelled area move outlives its target (LANE-GUIDE rule 20): gravity_well forced on a pig that dies mid-pull
     * (before the lift and the crush) runs to its normal end, and a second player standing in its crush circle is still
     * crushed and the completed ultimate exhausts the Colossus. In a batch of its own (the pull reaches 16 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "colossus_well_persists")
    public static void gravityWellOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        EnderColossus boss = colossus(h, ON, 2);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 2, 8.5));
        pig.setNoAi(true);
        float[] dealt = tracker(h, boss, p);
        BossAttack well = boss.attack("gravity_well");
        h.assertTrue(well.isPersistent(), "gravity_well persists");
        int kill = START + 20;
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(pig);
            boss.forceAttack(well, pig);
        });
        h.runAfterDelay(kill, () -> {
            h.assertTrue(boss.currentAttack() == well, "pulling when its target dies");
            pig.kill();
        });
        h.runAfterDelay(kill + 10, () -> h.assertTrue(boss.currentAttack() == well, "it still runs after its target died"));
        h.runAfterDelay(START + well.duration() + 4, () -> {
            h.assertTrue(boss.currentAttack() != well, "it ran to its end");
            h.assertTrue(dealt[0] > 0, "the second player in its circle was crushed");
            h.assertTrue(boss.isStaggered(), "the completed ultimate exhausts the Colossus");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * inversion outlives its target (rule 20): forced on a pig that dies while everyone floats, it runs to its normal end,
     * and its slam (a delayed hit of the attack's own, {@code later}) still lands on a second player it lifted: hurt,
     * grounded, no longer floating. In a batch of its own (its circle reaches 16 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "colossus_inversion_persists")
    public static void inversionOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, ON, 1);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(5.5, 2, 8.5));
        pig.setNoAi(true);
        float[] dealt = tracker(h, boss, p);
        BossAttack inversion = boss.attack("inversion");
        h.assertTrue(inversion.isPersistent(), "inversion persists");
        int impact = START + inversion.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(pig);
            boss.forceAttack(inversion, pig);
        });
        h.runAfterDelay(impact + 10, () -> {
            h.assertTrue(boss.currentAttack() == inversion, "holding them up when its target dies");
            h.assertTrue(p.hasEffect(MobEffects.LEVITATION), "the player floats");
            pig.kill();
        });
        h.runAfterDelay(impact + 14, () -> h.assertTrue(boss.currentAttack() == inversion, "it still runs after its target died"));
        h.runAfterDelay(START + inversion.duration() + 4, () -> {
            h.assertTrue(boss.currentAttack() != inversion, "it ran to its end");
            h.assertTrue(dealt[0] > 0, "the slam still landed on the second player");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "and grounded it");
            h.assertFalse(p.hasEffect(MobEffects.LEVITATION), "no longer floating");
            p.removeAllEffects();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * rift_storm outlives its target (rule 20): forced on a pig that dies in its windup, it runs on, its rifts still tear
     * open on the impact and fire the Colossus's bullets at a second player they see. In a batch of its own (its bullets
     * aim at every enemy around).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_storm_persists")
    public static void riftStormOutlivesItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, ON, 2);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(6.5, 2, 6.5));
        pig.setNoAi(true);
        BulletLog log = trackBullets(h, () -> boss, p);
        BossAttack storm = boss.attack("rift_storm");
        h.assertTrue(storm.isPersistent(), "rift_storm persists");
        int impact = START + storm.impactTick();
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(pig);
            boss.forceAttack(storm, pig);
        });
        h.runAfterDelay(START + 10, () -> {
            h.assertTrue(boss.currentAttack() == storm && boss.riftSpots().isEmpty(), "in its windup when its target dies");
            pig.kill();
        });
        h.runAfterDelay(START + 14, () -> h.assertTrue(boss.currentAttack() == storm, "it still runs after its target died"));
        h.runAfterDelay(impact + 24, () -> {
            CoreTests.eq(h, EnderColossus.RIFTS, boss.riftSpots().size(), "rifts open");
            h.assertTrue(!log.fired().isEmpty(), "the rifts fired at the second player" + bulletsLeft(h));
            for (ShulkerBullet b : h.getLevel().getEntitiesOfClass(ShulkerBullet.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(48))) b.discard();
            p.removeAllEffects();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Every attack of the Colossus has a test above, with its flags and stages. */
    @GameTest(template = CoreTests.FLOOR, batch = ATTACKS)
    public static void everyAttackIsTested(GameTestHelper h) {
        EnderColossus boss = Empire.COLOSSUS.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("ender_beam", "gravity_well", "healing_crystals", "inversion", "portal_ambush", "rift_blink",
                "rift_storm", "shulker_barrage", "sky_inversion", "void_slam"), ids, "the Ender Colossus's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String id : List.of("void_slam", "ender_beam", "rift_blink", "portal_ambush", "sky_inversion")) {
            h.assertTrue(boss.attack(id).allowedIn(0), id + ": from stage 1");
        }
        for (String id : List.of("shulker_barrage", "healing_crystals", "inversion")) {
            h.assertTrue(boss.attack(id).allowedIn(1) && !boss.attack(id).allowedIn(0), id + ": from stage 2");
        }
        for (String id : List.of("gravity_well", "rift_storm")) {
            h.assertTrue(boss.attack(id).allowedIn(2) && !boss.attack(id).allowedIn(1), id + ": stage 3 only");
        }
        h.assertTrue(boss.attack("rift_blink").isGapCloser(), "rift_blink is the gap closer");
        h.assertTrue(boss.attack("sky_inversion").isAntiAir(), "sky_inversion is the anti-air move");
        h.assertTrue(boss.attack("gravity_well").isUltimate(), "gravity_well is the ultimate");
        // Its channelled area moves outlive a lost target (rule 20); its targeted moves end with it.
        List<String> persist = boss.moveset().stream().filter(BossAttack::isPersistent).map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("gravity_well", "inversion", "rift_storm"), persist, "the attacks that outlive their target");
        CoreTests.eq(h, Empire.RIFTLING.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo, beam, rifts, bullets

    /** rift_ambush runs its chain in stage 2: rift_blink, portal_ambush, void_slam; it hurts. In a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "colossus_combo")
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        EnderColossus boss = colossus(h, ON, 1);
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
            boss.setNoAi(false);
            boss.setTarget(p);
            dealt[0] = 0;
            boss.forceCombo("rift_ambush", p);
        });
        int length = boss.attack("rift_blink").duration() + boss.attack("portal_ambush").duration() + boss.attack("void_slam").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("rift_blink", "portal_ambush", "void_slam"), order, "the chain");
            h.assertTrue(dealt[0] > 0, "the combo hurt the player");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("void_slam")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * ender_beam: the player in the open is hit; one behind a wall (cover) is not, though inside its wedge; nor is one
     * beside the Colossus just outside the wedge (what is shown is what hits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void enderBeamStopsAtCoverAndItsWedge(GameTestHelper h) {
        for (int x = 3; x <= 6; x++) for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.STONE_BRICKS);
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer covered = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 5.5));
        ServerPlayer beside = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 9.5)); // about 70 degrees off its aim
        EnderColossus boss = colossus(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, open);
        AiRuleTests.idle(boss);
        float[] hitOpen = tracker(h, boss, open), hitCovered = tracker(h, boss, covered), hitBeside = tracker(h, boss, beside);
        BossAttack beam = boss.attack("ender_beam");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(beam, open);
        });
        h.runAfterDelay(START + beam.duration() + 3, () -> {
            h.assertTrue(hitOpen[0] > 0, "the player in the open was hit");
            CoreTests.eq(h, 0f, hitCovered[0], "damage to the player behind the wall");
            CoreTests.eq(h, 0f, hitBeside[0], "damage to the player beside it, outside the wedge shown");
            done(h, boss, open, covered, beside);
            for (int x = 3; x <= 6; x++) for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 7), Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * Its rifts need ground: a target on a lone pillar high over the floor (nothing to stand on within reach around it,
     * as at the edge of an End island) gets no rift_blink and no ambush; on the floor it does.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS, skyAccess = true)
    public static void riftsNeedGround(GameTestHelper h) {
        for (int y = 2; y <= 9; y++) h.setBlock(new BlockPos(3, y, 3), Blocks.STONE_BRICKS);
        ServerPlayer up = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 10, 3.5));
        ServerPlayer down = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 3.5));
        EnderColossus boss = colossus(h, AT, 0);
        boss.setNoAi(true);
        h.runAfterDelay(3, () -> {
            h.assertFalse(boss.canStart(boss.attack("rift_blink"), up), "no rift behind a target with no ground round it");
            h.assertTrue(boss.canStart(boss.attack("rift_blink"), down), "a rift behind a target on the floor");
            done(h, boss, up, down);
            for (int y = 2; y <= 9; y++) h.setBlock(new BlockPos(3, y, 3), Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * Its bullets: a creature takes at most one every {@link EnderColossus#BULLET_GAP} ticks, each in full and with its
     * levitation; a bullet that reaches it sooner bursts without effect. The player's own damage immunity is left alone.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void bulletsLandAtMostOneEveryGap(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, AT, 1);
        boss.setNoAi(true);
        // Three bullets reach the player: on START, 5 ticks later (within the gap) and past the gap after the first.
        int[] at = {START, START + 5, START + EnderColossus.BULLET_GAP + 1};
        float[] lost = new float[at.length];
        for (int k = 0; k < at.length; k++) {
            int n = k;
            h.runAfterDelay(at[k], () -> {
                p.setHealth(p.getMaxHealth());
                ShulkerBullet b = new ShulkerBullet(h.getLevel(), boss, p, Direction.Axis.Y);
                b.setPos(p.getX(), p.getY() + 1, p.getZ());
                h.getLevel().addFreshEntity(b);
                boss.bulletHit(b, p);
                lost[n] = p.getMaxHealth() - p.getHealth();
                h.assertTrue(b.isRemoved(), "the bullet burst");
                if (n == 0) h.assertTrue(p.hasEffect(MobEffects.LEVITATION), "the bullet lifts the player");
            });
        }
        h.runAfterDelay(START + EnderColossus.BULLET_GAP + 3, () -> {
            h.assertTrue(lost[0] > 0, "the first bullet landed");
            CoreTests.eq(h, 0f, lost[1], "damage of the bullet within the gap");
            h.assertTrue(lost[2] > 0, "the bullet past the gap landed");
            p.removeAllEffects();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * portal_ambush throws its victim toward the Colossus's home (into its arena, never out over the void): the victim
     * moves toward home once let go. In a batch of its own (it ambushes the farthest player around: another test's
     * player in the same batch would be it).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_ambush_throw")
    public static void ambushThrowsTowardHome(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        EnderColossus boss = colossus(h, ON, 0);
        boss.setNoAi(true);
        boss.setHome(h.absolutePos(new BlockPos(8, 2, 14)));
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack("portal_ambush");
        boolean[] heldSeen = {false};
        Vec3[] thrown = {null};
        h.onEachTick(() -> {
            if (boss.ambushHeld() == p) heldSeen[0] = true;
            if (heldSeen[0] && boss.ambushHeld() == null && thrown[0] == null && p.getDeltaMovement().horizontalDistance() > 0.2) {
                thrown[0] = p.getDeltaMovement();
            }
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.windupTicks() + EnderColossus.AMBUSH_HOLD + 4, () -> {
            h.assertTrue(heldSeen[0], "it grabbed the player");
            h.assertTrue(thrown[0] != null, "and threw it");
            Vec3 home = Vec3.atBottomCenterOf(boss.home());
            Vec3 toHome = new Vec3(home.x - p.getX(), 0, home.z - p.getZ()).normalize();
            h.assertTrue(new Vec3(thrown[0].x, 0, thrown[0].z).normalize().dot(toHome) > 0.7, "toward its home: " + thrown[0]);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The clip flings the victim to the Colossus's right, so the Colossus turns over the end of its hold until its right
     * side faces home, carrying the victim round in its fist: with home behind it as it steps out (the player looks away
     * from home, so the rift opens on home's side of it), the victim flies off to its right, toward home and away from
     * its body, never back through it. In a batch of its own (it ambushes the farthest player around).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_ambush_fling")
    public static void ambushFlingsToItsRightTowardHome(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        p.setYRot(180); // it looks north, away from home: the rift opens south of it, home behind the Colossus
        p.setYHeadRot(180);
        EnderColossus boss = colossus(h, ON, 0);
        boss.setNoAi(true);
        boss.setHome(h.absolutePos(new BlockPos(8, 2, 14)));
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack("portal_ambush");
        boolean[] heldSeen = {false};
        Vec3[] thrown = {null}, offset = {null}, right = {null};
        double[] homeAhead = {Double.NaN}; // as it grabbed: home's direction along where it faced (-1: right behind it)
        h.onEachTick(() -> {
            if (boss.ambushHeld() == p && !heldSeen[0]) {
                heldSeen[0] = true;
                Vec3 toHome = Vec3.atBottomCenterOf(boss.home()).subtract(boss.position()).multiply(1, 0, 1).normalize();
                homeAhead[0] = toHome.dot(Vec3.directionFromRotation(0, boss.yBodyRot));
            }
            if (heldSeen[0] && boss.ambushHeld() == null && thrown[0] == null && p.getDeltaMovement().horizontalDistance() > 0.2) {
                thrown[0] = p.getDeltaMovement().multiply(1, 0, 1).normalize();
                offset[0] = p.position().subtract(boss.position()).multiply(1, 0, 1);
                float yaw = boss.yBodyRot * Mth.DEG_TO_RAD;
                right[0] = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)); // as modelPoint: -x of the model is its right
            }
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.windupTicks() + EnderColossus.AMBUSH_HOLD + 4, () -> {
            h.assertTrue(heldSeen[0], "it grabbed the player");
            h.assertTrue(homeAhead[0] < -0.5, "home lay behind it as it grabbed (the case under test): " + homeAhead[0]);
            h.assertTrue(thrown[0] != null, "and threw it");
            h.assertTrue(right[0].dot(thrown[0]) > 0.7, "flung to its right, as the clip shows: " + thrown[0] + ", its right " + right[0]);
            h.assertTrue(offset[0].dot(thrown[0]) > 0, "away from its body, not back through it: from " + offset[0] + " along " + thrown[0]);
            Vec3 home = Vec3.atBottomCenterOf(boss.home());
            h.assertTrue(thrown[0].dot(new Vec3(home.x - p.getX(), 0, home.z - p.getZ()).normalize()) > 0.7, "toward its home");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the rift storm across a reload

    /**
     * rift_storm's rifts are the Colossus's own record (8 s, more than a chunk unload may keep a delayed task): saved
     * and reloaded, the new Colossus still has them and they still fire, its own bullets, at the player. In a batch of its
     * own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "colossus_storm_reload")
    public static void riftsSurviveAReload(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, ON, 2);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack("rift_storm");
        EnderColossus[] now = {boss};
        BulletLog log = trackBullets(h, () -> now[0], p);
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == now[0]) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
            if (now[0].isAlive()) now[0].setTarget(p);
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.windupTicks() + 4, () -> {
            CoreTests.eq(h, EnderColossus.RIFTS, boss.riftSpots().size(), "rifts open");
            CompoundTag saved = boss.saveWithoutId(new CompoundTag());
            AiRuleTests.unpin(boss);
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            EnderColossus again = Empire.COLOSSUS.get().create(h.getLevel());
            again.load(saved);
            h.getLevel().addFreshEntity(again);
            AiRuleTests.pin(again, p);
            AiRuleTests.idle(again);
            now[0] = again;
            dealt[0] = 0;
            log.fired().clear();
            CoreTests.eq(h, EnderColossus.RIFTS, again.riftSpots().size(), "rifts after the reload");
        });
        h.runAfterDelay(START + a.windupTicks() + 4 + 120, () -> {
            h.assertTrue(log.fired().size() >= 2, "the reloaded rifts fired the reloaded Colossus's bullets: " + log.fired().size() + bulletsLeft(h));
            done(h, now[0], p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ crystals and pillars

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "colossus_crystals_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * Healing crystals: each standing crystal mends {@link EnderColossus#CRYSTAL_HEAL} of its health without the
     * per-player bonus a second, {@link CelestialBoss#healBase()}; a player breaks one (no blast: the blocks round it
     * stay), it is gone and its pillar sinks; the others go on mending. Discarded, the Colossus gives every block back. In
     * a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "colossus_crystals")
    public static void crystalsMendUntilBroken(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        float[] share = {0};
        BlockPos[] sunk = {null};
        h.runAfterDelay(START, () -> {
            boss.setHealth(boss.getMaxHealth() * 0.5f);
            boss.forceAttack("healing_crystals", p);
        });
        int up = START + boss.attack("healing_crystals").windupTicks() + 12;
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals standing");
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT * EnderColossus.PILLAR_HEIGHT, boss.arena().positions(EnderColossus.PILLARS).size(),
                    "pillar blocks standing");
            share[0] = boss.getHealth() / boss.getMaxHealth();
        });
        h.runAfterDelay(up + 40, () -> {
            float mended = boss.getHealth() / boss.getMaxHealth() - share[0];
            float base = boss.healBase() / boss.getMaxHealth(); // shares: the heal counts its health without the per-player bonus
            float want = 2 * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL * base;
            h.assertTrue(Math.abs(mended - want) < 0.5f * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL * base,
                    "mended in 2 s: " + mended + " (about " + want + ")");
            HealingCrystal c = boss.healingCrystals().get(0);
            sunk[0] = BlockPos.containing(c.position()).below();
            c.hurt(h.getLevel().damageSources().playerAttack(p), 1f);
            h.assertTrue(c.isRemoved(), "a hit breaks the crystal");
            h.assertTrue(h.getLevel().getBlockState(sunk[0]).is(Blocks.OBSIDIAN), "no blast: its pillar's top still stands");
        });
        h.runAfterDelay(up + 40 + 3 * EnderColossus.PILLAR_ROW_DELAY + 6, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT - 1, boss.healingCrystals().size(), "crystals left");
            h.assertFalse(h.getLevel().getBlockState(sunk[0]).is(Blocks.OBSIDIAN), "its pillar sank");
            CoreTests.eq(h, (EnderColossus.PILLAR_COUNT - 1) * EnderColossus.PILLAR_HEIGHT, boss.arena().positions(EnderColossus.PILLARS).size(),
                    "pillar blocks left");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once it is gone");
            h.succeed();
        });
    }

    /**
     * Healing crystals with 4 players round the Colossus: each standing crystal mends
     * {@link EnderColossus#CRYSTAL_HEAL} of its health without the per-player bonus a second ({@link CelestialBoss#healBase()},
     * its max health / (1 + perPlayer x 3)), not that share of its max health. In a batch of its own: its players count for
     * its health.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_crystals_4p")
    public static void crystalsMendWithoutThePerPlayerBonus(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        ServerPlayer[] more = {Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 13.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 13.5)), Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 14.5))};
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        float[] share = {0}, base = {0};
        h.runAfterDelay(START, () -> {
            boss.rescaleNow();
            CoreTests.eq(h, 4, boss.participants().size(), "players round it");
            base[0] = boss.healBase() / boss.getMaxHealth();
            double want = 1 / (1 + boss.tuning().perPlayer() * 3);
            h.assertTrue(Math.abs(base[0] - want) < 1e-4, "healBase / max health with 4 players: " + base[0] + ", expected " + want);
            boss.setHealth(boss.getMaxHealth() * 0.5f);
            boss.forceAttack("healing_crystals", p);
        });
        int up = START + boss.attack("healing_crystals").windupTicks() + 12;
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals standing");
            share[0] = boss.getHealth() / boss.getMaxHealth();
        });
        h.runAfterDelay(up + 40, () -> {
            CoreTests.eq(h, 4, boss.participants().size(), "players round it");
            float mended = boss.getHealth() / boss.getMaxHealth() - share[0];
            float want = 2 * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL * base[0];
            h.assertTrue(Math.abs(mended - want) < 0.5f * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL * base[0],
                    "mended in 2 s: " + mended + " of its max health (about " + want + "; a share of its max health would be "
                            + 2 * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL + ")");
            done(h, boss, p, more[0], more[1], more[2]);
            h.succeed();
        });
    }

    /** The gap before the next crystals counts from the moment the last one is broken: the cooldown is a full life again. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "colossus_crystals_gap_a")
    public static void brokenCrystalsStartTheGap(GameTestHelper h) {
        crystalsGap(h, false);
    }

    /** ... and from the moment unbroken ones expire (not from the end of the attack that raised them). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = EnderColossus.CRYSTAL_LIFE + 200, batch = "colossus_crystals_gap_b")
    public static void expiredCrystalsStartTheGap(GameTestHelper h) {
        crystalsGap(h, true);
    }

    private static void crystalsGap(GameTestHelper h, boolean expire) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        var attack = boss.attack("healing_crystals");
        h.runAfterDelay(START, () -> boss.forceAttack("healing_crystals", p));
        int up = START + attack.windupTicks() + 12;
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals standing");
        });
        if (!expire) h.runAfterDelay(up + 100, () -> {
            for (HealingCrystal c : List.copyOf(boss.healingCrystals())) c.hurt(h.getLevel().damageSources().playerAttack(p), 1f);
        });
        int gone = expire ? up + EnderColossus.CRYSTAL_LIFE + 5 : up + 110;
        h.runAfterDelay(gone, () -> {
            CoreTests.eq(h, 0, boss.healingCrystals().size(), "crystals left");
            int left = boss.cooldownLeft(attack);
            h.assertTrue(left >= EnderColossus.CRYSTAL_LIFE - 30 && left <= EnderColossus.CRYSTAL_LIFE, "no new crystals for a full life from the moment they were gone: " + left);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes. The pillars become marked spots (a steady circle each), the
     * crystals float over them within a sword's reach and mend the same way. In a batch of its own (the config is
     * global; it is put back as soon as the test no longer needs it, and after the batch).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "colossus_crystals_off")
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int sceneEnd = 5 + CelestialBoss.TRANSITION_TICKS + 6;
        float[] share = {0};
        h.runAfterDelay(sceneEnd, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.markedPillars().size(), "marked spots");
            boss.setHealth(boss.getMaxHealth() * 0.4f);
            boss.forceAttack("healing_crystals", p);
        });
        int up = sceneEnd + boss.attack("healing_crystals").windupTicks() + 4;
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals over the marked spots");
            for (HealingCrystal c : boss.healingCrystals()) {
                boolean over = boss.markedPillars().stream().anyMatch(b -> Math.abs(c.getX() - (b.getX() + 0.5)) < 0.01
                        && Math.abs(c.getZ() - (b.getZ() + 0.5)) < 0.01 && Math.abs(c.getY() - b.getY() - EnderColossus.MARKED_CRYSTAL_Y) < 0.01);
                h.assertTrue(over, "a crystal floats in reach over its marked spot: " + c.position());
            }
            long steady = h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20),
                    z -> z.isSteady() && z.shape() == Telegraph.Shape.CIRCLE).size();
            h.assertTrue(steady >= EnderColossus.PILLAR_COUNT, "a steady circle on each spot: " + steady);
            share[0] = boss.getHealth() / boss.getMaxHealth();
        });
        h.runAfterDelay(up + 30, () -> {
            h.assertTrue(boss.getHealth() / boss.getMaxHealth() > share[0] + 0.5f * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL, "the floating crystals mend it");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ stage changes: pillars, guards, Riftlings

    /**
     * As stage 2 begins: three pillars rise (all standing by the end of the scene); two guards (minor Sentinel
     * Constructs, no scenes) step out on the ground; two Riftlings arrive. As stage 3 begins: three more guards, the
     * Riftlings (none new: five guards leave one place under EnderColossus.ADD_CAP, the youngest of stage 2's goes). It dies: the Riftlings and the guards die with it. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "colossus_stages")
    public static void stageChangesBringPillarsGuardsAndRiftlings(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        // The guards fight on their own: keep them still, so they do not hurt or move what the test watches.
        h.onEachTick(() -> {
            for (SentinelConstruct g : guards(h, boss)) g.setNoAi(true);
            for (BossMinion m : boss.minions()) m.setNoAi(true);
        });
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(8, () -> CoreTests.eq(h, 2, boss.minionCount(), "Riftlings at stage 2"));
        h.runAfterDelay(5 + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "still in its stage change");
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT * EnderColossus.PILLAR_HEIGHT, boss.arena().positions(EnderColossus.PILLARS).size(),
                    "pillar blocks standing");
            List<SentinelConstruct> g = guards(h, boss);
            CoreTests.eq(h, 2, g.size(), "guards at stage 2");
            for (SentinelConstruct s : g) {
                h.assertTrue(s.onGround() || h.getLevel().getBlockState(s.blockPosition().below()).isSolid(), "a guard stands on ground");
                CoreTests.eq(h, BossScene.NONE, s.scene(), "a guard plays no scene");
            }
        });
        int stage3 = 5 + CelestialBoss.TRANSITION_TICKS + 5;
        h.runAfterDelay(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(stage3 + 45, () -> {
            // B1 balance: stage 3 adds no Riftling, and its fifth guard sends the youngest of stage 2's two back into its rift.
            CoreTests.eq(h, EnderColossus.ADD_CAP - 5, boss.minionCount(), "Riftlings at stage 3: five guards leave one place under the add cap");
            CoreTests.eq(h, 5, guards(h, boss).size(), "guards after stage 3 began");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(stage3 + 48, () -> {
            List<Riftling> rs = h.getLevel().getEntitiesOfClass(Riftling.class, boss.getBoundingBox().inflate(48));
            h.assertTrue(rs.stream().allMatch(r -> r.isDeadOrDying() || r.isRemoved()), "every Riftling died with it");
            h.assertTrue(guards(h, boss).stream().allMatch(g -> g.isDeadOrDying() || g.isRemoved()), "every guard died with it");
            for (SentinelConstruct g : guards(h, boss)) g.discard();
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    /**
     * A Riftling blinks behind a target 8 blocks away (onto the floor), and claws it. A guard's hit (another boss) does
     * not hurt it. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "colossus_riftling")
    public static void riftlingBlinksAndClaws(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus boss = colossus(h, new BlockPos(13, 1, 13), 0);
        boss.setNoAi(true);
        SentinelConstruct guard = Empire.SENTINEL.get().create(h.getLevel());
        guard.setMinorBoss(true);
        Vec3 g = h.absoluteVec(new Vec3(2.5, 1, 13.5));
        guard.moveTo(g.x, g.y, g.z, 0, 0);
        guard.setNoAi(true);
        h.getLevel().addFreshEntity(guard);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 3.5));
        Riftling[] m = {null};
        boolean[] hit = {false};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the Riftling appears");
            m[0] = (Riftling) boss.minions().get(0);
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 11.5));
            m[0].moveTo(at.x, at.y, at.z, 180, 0);
            m[0].setTarget(p);
        });
        h.runAfterDelay(62 + BossMinion.SPAWN_TICKS + 4, () -> {
            float before = m[0].getHealth();
            m[0].invulnerableTime = 0;
            m[0].hurt(h.getLevel().damageSources().mobAttack(guard), 6f);
            CoreTests.eq(h, before, m[0].getHealth(), "a guard's hit on the Riftling");
        });
        h.onEachTick(() -> {
            if (m[0] == null || hit[0]) return;
            DamageSource src = p.getLastDamageSource();
            if (p.getHealth() < p.getMaxHealth() && src != null && src.getEntity() == m[0]) hit[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(m[0] != null && m[0].blinks() >= 1, "the Riftling blinked");
            h.assertTrue(hit[0], "the Riftling clawed the player");
            guard.discard();
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    // ------------------------------------------------------------------ AI rules, hiding and a real fight

    /**
     * The ranged rule: arrows from 15 blocks away bring rift_blink, its gap closer, not the ward. The arrows come before
     * the Colossus's own first pick (its global cooldown, 40 ticks), so rift_blink is the rule's answer.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void rangedCheeseBringsTheRiftBlink(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(12, 1, 13), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("rift_blink"), 0);
        boolean[] blinked = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("rift_blink")) blinked[0] = true;
        });
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(5 + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(38, () -> {
            h.assertTrue(blinked[0], "the Colossus answered with rift_blink");
            h.assertFalse(boss.isWarded(), "no ward when the gap closer could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The flying rule: a player hovering in creative-style flight 8 blocks up is grounded by the Colossus's own
     * sky_inversion, not by the framework's pulse.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void hoveringFlierMeetsTheSkyInversion(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        EnderColossus boss = colossus(h, AT, 0);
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
            CoreTests.eq(h, List.of("sky_inversion"), used, "the Colossus's answer");
            done(h, boss, p);
        });
    }

    /**
     * A target hiding behind a wall: the hiding rule calls the Colossus's answer, which steps it through a rift to the
     * target's side (rift_blink when it can start; here it is on cooldown, so the plain rift), and breaks no block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void hidingTargetIsFoundThroughARift(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 3; z <= 13; z++) {
            for (int y = 2; y <= 8; y++) {
                BlockPos at = new BlockPos(6, y, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        EnderColossus boss = colossus(h, new BlockPos(11, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss); // rift_blink too: the plain rift answers (with rift_blink free the Colossus picks it itself)
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(3, () -> h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player"));
        h.runAfterDelay(140, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.position().distanceTo(p.position()) < 6, "the Colossus came through a rift to the player");
            for (BlockPos w : wall) h.assertTrue(h.getLevel().getBlockState(w).is(Blocks.STONE_BRICKS), "the wall stands at " + w);
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * A real fight on the Colossus's own AI through all three stages (its pillars, crystals, rifts and Riftlings
     * included; its guards taken away, they fight on their own), then its death: once the death scene is over, the arena
     * is exactly as before. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 780, batch = "colossus_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 9), 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        int[] guardsSeen = {0};
        int fightEnd = 540;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                for (SentinelConstruct g : guards(h, boss)) {
                    guardsSeen[0]++;
                    g.discard();
                }
                if (p.distanceTo(boss) > 14) p.teleportTo(boss.getX(), boss.getY(), boss.getZ() - 7);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 320) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the Colossus survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(guardsSeen[0] > 0, "its guards stepped out");
            h.assertTrue(boss.arena().count() > 0, "the arena changed during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            h.assertTrue(h.getLevel().getEntitiesOfClass(HealingCrystal.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32)).isEmpty(),
                    "no crystal left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            for (ShulkerBullet b : h.getLevel().getEntitiesOfClass(ShulkerBullet.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40))) b.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ gravity_well: the pull can be walked out of

    /**
     * Per-tick horizontal drag on land (block friction 0.6 times 0.91): the server works a player's velocity out from a
     * push and this drag alone (trap 10).
     */
    private static final double LAND_DRAG = 0.546;
    /**
     * A walking player's own push per tick on land: speed 0.1 times the forward input 0.98 (on friction 0.6 the friction
     * factor 0.216 / 0.6^3 is 1). Test players have no physics: to be confirmed by hand in a real client.
     */
    private static final double WALK_PUSH = 0.098;

    /**
     * gravity_well's pull, modelled as trap 10 says ({@link PullMedia}): each tick the server's velocity for a player is
     * its pull plus the velocity before, times its medium's drag, and it replaces the player's own; the player adds one
     * tick of its own push there. On land a player walking out from 2 blocks inside the crush circle gets out before the
     * lift and is not crushed; one standing still 0.5 blocks outside it is drawn in and crushed; the settled server
     * velocity is below a walker's push. Away from land the pull is {@code SafePush.walkablePull} of it, per victim: a
     * player walking out on packed ice and one in the air (a sprint-jump's flight, held), each 7.6 blocks off (just
     * outside the crush circle), are never drawn in, lifted or crushed (the land pull as it was settles at 0.25 a tick on
     * ice and 0.30 in the air, against their own 0.023 and 0.020); a pig in a pool of water settles below a swimmer's
     * push. In a batch of its own (the pull reaches 16 blocks). To be confirmed by hand in a real client.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_well_escape")
    public static void gravityWellCanBeWalkedOut(GameTestHelper h) {
        PullMedia media = new PullMedia(h);
        PullMedia.Walker walker = media.landWalker(new Vec3(3.5, 2, 11.5), WALK_PUSH);   // 5 blocks west of it
        PullMedia.Walker stander = media.landWalker(new Vec3(8.5, 2, 4.0), 0);          // 7.5 blocks north of it
        PullMedia.Walker onIce = media.iceWalker(new Vec3(13.9, 2, 6.1), 13, 15, 5, 7);  // 7.6 off it, on packed ice
        PullMedia.Walker inAir = media.airWalker(new Vec3(3.1, 3, 6.1));                // 7.6 off it, a jump up
        Pig swimmer = media.waterPig(3, 3);                                               // 9.4 off it, in a pool
        EnderColossus boss = colossus(h, AT, 2);
        boss.setNoAi(true);
        target(h, boss, stander.p);
        AiRuleTests.idle(boss);
        float[] hitWalker = tracker(h, boss, walker.p), hitStander = tracker(h, boss, stander.p), hitIce = tracker(h, boss, onIce.p),
                hitAir = tracker(h, boss, inAir.p);
        BossAttack a = boss.attack("gravity_well");
        double[] settled = {-1}, swum = {-1};
        boolean[] running = {false}, lifted = {false};
        int[] ticks = {0};
        h.onEachTick(() -> {
            if (!running[0]) return;
            ticks[0]++;
            media.tick(boss.position());
            if (ticks[0] == 20) settled[0] = stander.settled;
            if (ticks[0] == 28) swum[0] = swimmer.getDeltaMovement().horizontalDistance();
            for (PullMedia.Walker w : List.of(walker, onIce, inAir)) if (w.p.hasEffect(MobEffects.LEVITATION)) lifted[0] = true;
            if (ticks[0] > a.impactTick() + 2) running[0] = false;
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            for (PullMedia.Walker w : media.walkers) w.p.setDeltaMovement(Vec3.ZERO);
            hitWalker[0] = 0;
            hitStander[0] = 0;
            hitIce[0] = 0;
            hitAir[0] = 0;
            boss.forceAttack(a, stander.p);
            running[0] = true;
        });
        h.runAfterDelay(START + a.impactTick() + 6, () -> {
            double want = EnderColossus.WELL_PULL_SPEED * LAND_DRAG / (1 - LAND_DRAG);
            h.assertTrue(Math.abs(settled[0] - want) < 0.002, "the server's velocity settles at " + want + ": " + settled[0]);
            h.assertTrue(settled[0] < WALK_PUSH, "below a walker's own push: " + settled[0]);
            h.assertFalse(lifted[0], "the walkers were out of the crush circle when it lifted");
            CoreTests.eq(h, 0f, hitWalker[0], "damage to the walker");
            h.assertTrue(hitStander[0] > 0, "the one standing still was drawn in and crushed");
            for (PullMedia.Walker w : List.of(onIce, inAir)) {
                h.assertTrue(w.settled > 0 && w.settled < w.own, w.where + ": the pull settles below its own push " + w.own + ": " + w.settled);
                h.assertTrue(w.closest > EnderColossus.WELL_RADIUS + 0.4, w.where + ": the walker is never drawn into the crush circle: " + w.closest);
            }
            CoreTests.eq(h, 0f, hitIce[0], "damage to the walker on ice");
            CoreTests.eq(h, 0f, hitAir[0], "damage to the walker in the air");
            h.assertTrue(swum[0] > 0.005 && swum[0] < PullMedia.WATER_PUSH, "in water: the pig is pulled, below a swimmer's push "
                    + PullMedia.WATER_PUSH + ": " + swum[0]);
            AiRuleTests.unpin(boss);
            boss.discard();
            media.cleanUp();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ portal_ambush: the throw lands on ground

    /**
     * portal_ambush's throw lands on ground: thrown toward a home beyond a gap with nothing under it (a drop deeper than
     * its ground check, as off an End island), the victim lands on the near side, not in the gap. A pig with physics.
     * A player whose build cuts a boss's push (the coordinator's ruling B.17), held over the gap with home 5 blocks off
     * across it: the throw that would reach home's ground, cut to 0.675 (Bulwark and Firm Stance) or to half (Roots,
     * sneaking), would come down in the gap, so the ground is checked at the cut reach, finds none on the way, and the
     * player is let go at the Colossus's feet. A sneaking Roots wearer held over the platform's far side, where the cut
     * reach finds ground, is thrown half the reach toward home, 3 blocks, not the whole 6. Test players
     * have no physics: where each lands is followed from the velocity it was given, and all three are gone in the tick
     * they were thrown (no other test's boss sees them).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS, skyAccess = true)
    public static void ambushThrowLandsOnGround(GameTestHelper h) {
        List<BlockPos> platform = new ArrayList<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (z >= 1 && z <= 7) continue; // the gap: an unchecked throw (8.4 blocks from its fist) lands in it
                BlockPos at = new BlockPos(x, 9, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                platform.add(at);
            }
        }
        EnderColossus boss = colossus(h, new BlockPos(8, 10, 13), 0);
        boss.setNoAi(true);
        boss.setHome(h.absolutePos(new BlockPos(8, 10, 0)));
        Pig[] pig = {null};
        double[] startZ = {0};
        h.runAfterDelay(2, () -> {
            boss.setYBodyRot(180);
            pig[0] = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 10, 10.5));
            Vec3 fist = boss.ambushPin(pig[0]);
            pig[0].teleportTo(fist.x, fist.y, fist.z);
            startZ[0] = pig[0].getZ();
            boss.throwVictimNow(pig[0]);
            ServerPlayer braced = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 13, 5.5));
            ServerPlayer rooted = Bosses2Tests.survivalPlayer(h, new Vec3(9.5, 13, 5.5));
            ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 13, 14.5));
            try {
                BuildTestKit.wear(braced, BuildTestKit.piece(Empire.LEGGINGS.get(), 2, PerkId.FIRM_STANCE),
                        BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.BULWARK));
                BuildTestKit.wear(rooted, BuildTestKit.piece(Empire.LEGGINGS.get(), 5, PerkId.ROOTS));
                rooted.setShiftKeyDown(true);
                // Held over the platform's far side, 14 from home: the reach 6 halved finds ground 3 blocks on (z 11.5),
                // and uncut the whole 6 (z 8.5) would too; a throw at the speed of the uncut reach would come down there,
                // on ground SafePush.pull keeps (none of its shares is the half).
                BuildTestKit.wear(near, BuildTestKit.piece(Empire.LEGGINGS.get(), 5, PerkId.ROOTS));
                near.setShiftKeyDown(true);
                CoreTests.eq(h, 0.5, com.celestialascent.evolution.build.Build.pushFactor(near), "a sneaking Roots wearer: half a boss's push");
                double nearZ = near.getZ();
                boss.throwVictimNow(near);
                Vec3 nearLands = throwLanding(near, h.absoluteVec(new Vec3(0, 10, 0)).y);
                h.assertTrue(h.getLevel().getBlockState(BlockPos.containing(nearLands.x, h.absoluteVec(new Vec3(0, 9.5, 0)).y, nearLands.z))
                        .is(Blocks.STONE_BRICKS), "a sneaking Roots wearer over ground lands on the platform: " + h.relativeVec(nearLands));
                h.assertTrue(Math.abs(nearZ - nearLands.z - 3) <= 0.4,
                        "thrown the cut reach toward home, 3 blocks (uncut: 6): " + (nearZ - nearLands.z));
                for (ServerPlayer v : List.of(braced, rooted)) {
                    String who = v == braced ? "a Bulwark and Firm Stance wearer" : "a sneaking Roots wearer";
                    h.assertTrue(com.celestialascent.evolution.build.Build.pushFactor(v) < 0.7, who + ": its build cuts a boss's push");
                    boss.throwVictimNow(v);
                    Vec3 lands = throwLanding(v, h.absoluteVec(new Vec3(0, 10, 0)).y);
                    BlockPos under = BlockPos.containing(lands.x, h.absoluteVec(new Vec3(0, 9.5, 0)).y, lands.z);
                    h.assertTrue(h.getLevel().getBlockState(under).is(Blocks.STONE_BRICKS),
                            who + " lands on the platform, never in the gap: " + h.relativeVec(lands));
                }
            } finally {
                rooted.setShiftKeyDown(false);
                near.setShiftKeyDown(false);
                CoreTests.removePlayers(h, braced, rooted, near);
            }
        });
        h.runAfterDelay(60, () -> {
            Pig p = pig[0];
            double top = h.absoluteVec(new Vec3(0, 10, 0)).y;
            h.assertTrue(p.onGround() && p.getY() > top - 0.01, "the pig landed on the platform, not in the gap: " + p.position());
            h.assertTrue(startZ[0] - p.getZ() > 1.5, "it was thrown toward home: " + (startZ[0] - p.getZ()));
            p.discard();
            boss.discard();
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos b : platform) h.getLevel().setBlock(h.absolutePos(b), Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * Where a thrown test player (no physics) comes down to the height {@code top}: its flight from where it is with the
     * velocity it was given, a tick at a time as vanilla's (it moves, then gravity 0.08 and drag: 0.98 up, 0.91 across),
     * until it falls through {@code top}.
     */
    private static Vec3 throwLanding(ServerPlayer p, double top) {
        double x = p.getX(), y = p.getY(), z = p.getZ();
        Vec3 v = p.getDeltaMovement();
        double vx = v.x, vy = v.y, vz = v.z;
        for (int t = 0; t < 200; t++) {
            x += vx;
            y += vy;
            z += vz;
            vy = (vy - 0.08) * 0.98;
            vx *= 0.91;
            vz *= 0.91;
            if (vy < 0 && y <= top) break;
        }
        return new Vec3(x, y, z);
    }

    /**
     * portal_ambush cut short during its hold (here aborted in the turn, as a stagger, a stage change or its death would)
     * never drops its victim into the void: on a platform 28 blocks over the floor, with the ground under the victim in its
     * fist broken away, the victim is let go at the Colossus's feet and comes to rest on the platform. A pig that cannot
     * die of the grab; in a batch of its own (the ambush takes the farthest player around before its target).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_ambush_cut", skyAccess = true)
    public static void ambushCutOverTheVoidDropsAtItsFeet(GameTestHelper h) {
        List<BlockPos> platform = new ArrayList<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                BlockPos at = new BlockPos(x, 29, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                platform.add(at);
            }
        }
        EnderColossus boss = colossus(h, new BlockPos(8, 30, 12), 0);
        boss.setNoAi(true);
        boss.setHome(h.absolutePos(new BlockPos(8, 30, 12)));
        AiRuleTests.idle(boss);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 30, 6.5));
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        pig.setHealth(200);
        pig.setYRot(0); // it looks south, toward the Colossus: the rift opens north of it
        pig.setYHeadRot(0);
        BossAttack a = boss.attack("portal_ambush");
        int[] grabbed = {-1};
        BlockPos[] broken = {null};
        Vec3[] dropped = {null};
        h.runAfterDelay(5, () -> {
            boss.setNoAi(false);
            boss.setTarget(pig);
            boss.forceAttack(a, pig);
        });
        h.onEachTick(() -> {
            long now = h.getTick();
            if (grabbed[0] < 0 && boss.ambushHeld() == pig) grabbed[0] = (int) now;
            if (grabbed[0] >= 0 && broken[0] == null && now == grabbed[0] + EnderColossus.AMBUSH_HOLD - EnderColossus.AMBUSH_TURN + 4) {
                // the ground under the victim in its fist breaks away, then the hold is cut
                BlockPos under = new BlockPos(pig.getBlockX(), h.absolutePos(new BlockPos(0, 29, 0)).getY(), pig.getBlockZ());
                h.getLevel().setBlock(under, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                broken[0] = under;
                boss.abortAttack();
                dropped[0] = pig.position();
            }
        });
        h.runAfterDelay(5 + 1 + a.windupTicks() + EnderColossus.AMBUSH_HOLD + 30, () -> {
            h.assertTrue(grabbed[0] >= 0, "it grabbed the pig");
            h.assertTrue(broken[0] != null, "the hold was cut over the gap");
            h.assertTrue(boss.ambushHeld() == null, "and let go");
            double fromFeet = Math.hypot(dropped[0].x - boss.getX(), dropped[0].z - boss.getZ());
            h.assertTrue(fromFeet < 0.5, "let go at the Colossus's feet: " + fromFeet + " blocks from them");
            double top = h.absoluteVec(new Vec3(0, 30, 0)).y;
            h.assertTrue(pig.onGround() && pig.getY() > top - 0.01, "the pig rests on the platform: " + h.relativeVec(pig.position()));
            pig.discard();
            boss.discard();
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos b : platform) h.getLevel().setBlock(h.absolutePos(b), Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * void_slam's knockback never throws anyone off an island's edge (SafePush): on a platform 28 blocks over the floor
     * (above every neighbouring test's barrier ceiling, which counts as ground), a player and an (invulnerable) pig in
     * its circle, the void 1.5 blocks behind them, get a push shorter than the full one that lands on the platform; the
     * pig, with physics, does land on it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS, skyAccess = true)
    public static void voidSlamNeverKnocksIntoTheVoid(GameTestHelper h) {
        List<BlockPos> platform = new ArrayList<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 6; z < 16; z++) {
                BlockPos at = new BlockPos(x, 29, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                platform.add(at);
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 30, 7.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 30, 12), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(5.5, 30, 7.5));
        pig.setInvulnerable(true);
        BossAttack a = boss.attack("void_slam");
        Vec3[] pushed = {null};
        h.runAfterDelay(START, () -> {
            p.setDeltaMovement(Vec3.ZERO);
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.impactTick() + 3, () -> {
            pushed[0] = p.getDeltaMovement();
            h.assertTrue(pushed[0].y > 0.3, "the player was knocked up: " + pushed[0]);
            h.assertTrue(pushed[0].horizontalDistance() < 1.5 - 1e-3, "a shorter push than the full 1.5: " + pushed[0]);
            h.assertTrue(com.celestialascent.boss.SafePush.landsOnGround(h.getLevel(), p.position(), pushed[0]),
                    "that lands on the platform: " + com.celestialascent.boss.SafePush.landing(p.position(), pushed[0]));
        });
        h.runAfterDelay(START + a.impactTick() + 50, () -> {
            double top = h.absoluteVec(new Vec3(0, 30, 0)).y;
            h.assertTrue(pig.onGround() && pig.getY() > top - 0.01, "the pig landed on the platform: " + h.relativeVec(pig.position()));
            pig.discard();
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos b : platform) h.getLevel().setBlock(h.absolutePos(b), Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ rifts: the spot is checked again on the step

    /**
     * rift_blink checks its rift spot again as it steps through: a block put into the spot after the windup began makes
     * it give the move up (it stays where it was, the attack ends, nothing is hit).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void riftBlinkGivesUpABlockedSpot(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        EnderColossus boss = colossus(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack("rift_blink");
        Vec3[] from = {null};
        BlockPos[] block = {null};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            from[0] = boss.position();
            dealt[0] = 0;
            boss.forceAttack(a, p);
            Vec3 spot = boss.riftSpot();
            h.assertTrue(boss.currentAttack() == a && spot != null, "rift_blink started with a spot");
            block[0] = BlockPos.containing(spot.add(0, 2, 0));
            h.getLevel().setBlockAndUpdate(block[0], Blocks.STONE.defaultBlockState());
        });
        h.runAfterDelay(START + EnderColossus.BLINK_AT + 4, () -> {
            h.assertTrue(boss.currentAttack() != a, "it gave the blink up");
            h.assertTrue(boss.position().distanceTo(from[0]) < 1, "it stayed where it was: " + boss.position());
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            CoreTests.eq(h, 0f, dealt[0], "damage");
            h.getLevel().setBlockAndUpdate(block[0], Blocks.AIR.defaultBlockState());
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ bullets: a projectile's hit, and without an owner

    /**
     * A bullet's hit is a projectile's (a shield blocks it by where the bullet is, Projectile Protection counts), from
     * the bullet and by the Colossus. One swallowed by the player's damage immunity lifts nothing.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void bulletHitIsAProjectileHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, AT, 1);
        boss.setNoAi(true);
        h.runAfterDelay(START, () -> {
            ShulkerBullet b = new ShulkerBullet(h.getLevel(), boss, p, Direction.Axis.Y);
            b.setPos(p.getX(), p.getY() + 1, p.getZ());
            h.getLevel().addFreshEntity(b);
            boss.bulletHit(b, p);
            DamageSource src = p.getLastDamageSource();
            h.assertTrue(src != null && src.is(DamageTypeTags.IS_PROJECTILE), "a projectile's hit: " + src);
            h.assertTrue(src.getDirectEntity() == b && src.getEntity() == boss, "from the bullet, by the Colossus");
            h.assertTrue(p.hasEffect(MobEffects.LEVITATION), "a bullet that lands lifts");
            p.removeAllEffects();
        });
        h.runAfterDelay(START + 2 * EnderColossus.BULLET_GAP, () -> {
            p.setHealth(p.getMaxHealth());
            p.hurt(h.getLevel().damageSources().generic(), 10f); // a stronger hit: the bullet comes within its immunity
            float health = p.getHealth();
            ShulkerBullet b = new ShulkerBullet(h.getLevel(), boss, p, Direction.Axis.Y);
            b.setPos(p.getX(), p.getY() + 1, p.getZ());
            h.getLevel().addFreshEntity(b);
            boss.bulletHit(b, p);
            CoreTests.eq(h, health, p.getHealth(), "health after a swallowed bullet");
            h.assertFalse(p.hasEffect(MobEffects.LEVITATION), "a swallowed bullet lifts nothing");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A bullet of the Colossus whose owner does not resolve (it was unloaded, or the server restarted) bursts without
     * effect, never as a vanilla bullet (10 s of levitation).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void ownerlessBulletBurstsHarmlessly(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = colossus(h, AT, 1);
        boss.setNoAi(true);
        h.runAfterDelay(START, () -> {
            ShulkerBullet b = new ShulkerBullet(h.getLevel(), boss, p, Direction.Axis.Y);
            b.setPos(p.getX(), p.getY() + 1, p.getZ());
            EnderColossus.markBullet(b);
            h.getLevel().addFreshEntity(b);
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // its Colossus unloaded with its chunk
            h.assertTrue(b.getOwner() == null, "the bullet's owner does not resolve");
            p.setHealth(p.getMaxHealth());
            ProjectileImpactEvent e = new ProjectileImpactEvent(b, new EntityHitResult(p));
            NeoForge.EVENT_BUS.post(e);
            h.assertTrue(e.isCanceled(), "vanilla's hit is cancelled");
            h.assertTrue(b.isRemoved(), "the bullet burst");
            h.assertFalse(p.hasEffect(MobEffects.LEVITATION), "no levitation");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "the player's health");
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ crystals: owner, reload, a cut attack, a cancelled death

    private static List<HealingCrystal> crystalsAround(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(HealingCrystal.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40));
    }

    /**
     * The crystals across an unload of the Colossus (its chunk unloads, theirs stays loaded; an unload never calls its
     * remove()): reloaded at once, it puts its crystals back without doubling them; left unloaded, its crystals leave
     * on their own (their owner is gone), and it puts them back once it loads again. Discarded, it gives every block
     * back. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "colossus_crystals_reload")
    public static void crystalsFollowTheirColossusAcrossAnUnload(GameTestHelper h) {
        // The crystals tick wherever their pillars stand: one in a chunk that does not tick never checks its owner (it
        // does once the chunk ticks again, and a Colossus that loads again clears its pillars' columns anyway).
        Runnable untick = tickArea(h, 2);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        EnderColossus[] now = {boss};
        CompoundTag[] saved = {null};
        h.runAfterDelay(START, () -> boss.forceAttack("healing_crystals", p));
        int up = START + boss.attack("healing_crystals").windupTicks() + 12;
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, crystalsAround(h).size(), "crystals standing");
            saved[0] = boss.saveWithoutId(new CompoundTag());
            AiRuleTests.unpin(boss);
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, crystalsAround(h).size(), "crystals left behind by the unload");
        });
        h.runAfterDelay(up + 1, () -> now[0] = reload(h, saved[0], p));
        h.runAfterDelay(up + 6, () -> CoreTests.eq(h, EnderColossus.PILLAR_COUNT, crystalsAround(h).size(), "crystals after a reload at once"));
        h.runAfterDelay(up + 30, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, crystalsAround(h).size(), "crystals a second later");
            saved[0] = now[0].saveWithoutId(new CompoundTag());
            AiRuleTests.unpin(now[0]);
            now[0].setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        });
        h.runAfterDelay(up + 30 + 25, () -> {
            CoreTests.eq(h, List.of(), crystalsAround(h).stream().map(c -> c.position() + " ticking " + h.getLevel().isPositionEntityTicking(c.blockPosition())
                    + " age " + c.tickCount).toList(), "crystals left without their Colossus");
            now[0] = reload(h, saved[0], p);
        });
        h.runAfterDelay(up + 30 + 30, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, crystalsAround(h).size(), "crystals put back as it loads again");
            done(h, now[0], p);
            untick.run();
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once it is gone");
            h.succeed();
        });
    }

    /** A Colossus loaded from {@code saved} (as its chunk loads again), its only target {@code p}. */
    private static EnderColossus reload(GameTestHelper h, CompoundTag saved, ServerPlayer p) {
        EnderColossus again = Empire.COLOSSUS.get().create(h.getLevel());
        again.load(saved);
        h.getLevel().addFreshEntity(again);
        AiRuleTests.pin(again, p);
        AiRuleTests.idle(again);
        return again;
    }

    /**
     * healing_crystals cut right after its impact (a stagger): the pillars it raised stand whole, so no crystal floats
     * over a stump. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_crystals_cut")
    public static void cutCrystalsLeaveNoFloatingCrystal(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        boolean[] cut = {false};
        h.runAfterDelay(START, () -> boss.forceAttack("healing_crystals", p));
        h.onEachTick(() -> {
            if (cut[0] || boss.healingCrystals().isEmpty()) return;
            cut[0] = true;
            boss.invulnerableTime = 0;
            boss.hurt(h.getLevel().damageSources().playerAttack(p), 1000f);
            boss.addPoise(CelestialBoss.POISE_SHARE); // breaks its poise: a stagger on its next AI tick
        });
        h.runAfterDelay(START + boss.attack("healing_crystals").windupTicks() + 16, () -> {
            h.assertTrue(cut[0] && boss.isStaggered(), "staggered right after the impact");
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals standing");
            for (HealingCrystal c : boss.healingCrystals()) {
                BlockPos under = BlockPos.containing(c.position()).below();
                h.assertTrue(h.getLevel().getBlockState(under).is(Blocks.OBSIDIAN), "a crystal stands on its pillar's top: " + c.position());
            }
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once it is gone");
            h.succeed();
        });
    }

    /** Entities whose death the test cancels ({@link #spare}), as a mod that saves a dying creature would. */
    private static final Set<Entity> SPARED = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean spareHooked;

    private static void spare(Entity e) {
        if (!spareHooked) {
            spareHooked = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDeathEvent.class, ev -> {
                if (SPARED.contains(ev.getEntity())) ev.setCanceled(true);
            });
        }
        SPARED.add(e);
    }

    /**
     * A death that an event cancels leaves the Colossus as it was: its crystals still stand (its cleanup comes only once
     * it has really died). In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_crystals_death")
    public static void cancelledDeathKeepsItsCrystals(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        h.runAfterDelay(START, () -> boss.forceAttack("healing_crystals", p));
        int up = START + boss.attack("healing_crystals").windupTicks() + 12;
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals standing");
            spare(boss);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            boss.setHealth(boss.getMaxHealth() * 0.5f); // as the mod that saved it would
            SPARED.remove(boss);
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals after a cancelled death");
        });
        h.runAfterDelay(up + 5, () -> {
            h.assertTrue(boss.isAlive(), "the Colossus lives on");
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT, boss.healingCrystals().size(), "crystals a little later");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once it is gone");
            h.succeed();
        });
    }

    /**
     * A living ender dragon cannot draw on the healing crystals: they are no end crystals, so its search for end
     * crystals (within 32 blocks, the one it heals from) never finds one.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = MECHANICS)
    public static void dragonCannotDrawOnHealingCrystals(GameTestHelper h) {
        HealingCrystal c = Empire.HEALING_CRYSTAL.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(8.5, 3, 8.5));
        c.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(c);
        h.runAfterDelay(2, () -> {
            AABB around = c.getBoundingBox().inflate(32);
            h.assertTrue(h.getLevel().getEntitiesOfClass(HealingCrystal.class, around).contains(c), "the healing crystal stands");
            h.assertFalse(h.getLevel().getEntitiesOfClass(EndCrystal.class, around).contains(c), "an end crystal search finds it");
            c.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ guards: they die with the Colossus

    /** A guard of {@code boss} (a minor Sentinel Construct, without AI) at a position relative to the test. */
    private static SentinelConstruct guard(GameTestHelper h, EnderColossus boss, Vec3 relative) {
        SentinelConstruct g = Empire.SENTINEL.get().create(h.getLevel());
        g.setMinorBoss(true);
        g.setGuardOf(boss);
        Vec3 at = h.absoluteVec(relative);
        g.moveTo(at.x, at.y, at.z, 0, 0);
        g.setNoAi(true);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    /**
     * The guards its stage change calls know it, and die with it: their plain death plays, and they drop no items and no
     * XP, give no resonance to the armour around (only the Colossus's own death does) and count as nobody's kill (no
     * kill record, no kill stat), though a player had dealt each enough for its loot and hit it just before. In a batch
     * of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "colossus_guards")
    public static void guardsDieWithTheColossusAndDropNothing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(Empire.HELMET.get()));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            for (SentinelConstruct g : guards(h, boss)) if (g.isAlive()) g.setNoAi(true);
            for (BossMinion m : boss.minions()) m.discard();
        });
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        List<SentinelConstruct> gs = new ArrayList<>();
        int[] resonance = {0}, kills = {0}, mobKills = {0};
        int sceneEnd = 5 + CelestialBoss.TRANSITION_TICKS + 4;
        net.minecraft.stats.Stat<?> guardKills = net.minecraft.stats.Stats.ENTITY_KILLED.get(Empire.SENTINEL.get());
        // A kill credited through getKillCredit (who hit it last) awards MOB_KILLS, the score and the
        // player_killed_entity trigger (awardKillScore); ENTITY_KILLED comes only from the damage source's own entity.
        net.minecraft.stats.Stat<?> anyKills = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.MOB_KILLS);
        h.runAfterDelay(sceneEnd, () -> {
            gs.addAll(guards(h, boss));
            CoreTests.eq(h, 2, gs.size(), "guards at stage 2");
            for (SentinelConstruct g : gs) {
                CoreTests.eq(h, boss.getUUID(), g.guardOf(), "a guard knows its Colossus");
                g.creditDamage(p, g.getMaxHealth()); // enough for its loot and its kill
                g.invulnerableTime = 0;
                g.hurt(h.getLevel().damageSources().playerAttack(p), 1f); // and hit by a player just now: its XP, its kill credit
            }
            // The worn helmet resonates with the Colossus's own death only: that alone stays below what it can hold.
            net.minecraft.world.item.ItemStack helmet = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
            resonance[0] = com.celestialascent.armor.ArmorStages.resonance(helmet) + com.celestialascent.armor.ArmorStages.worth(boss);
            h.assertTrue(resonance[0] < com.celestialascent.armor.ArmorStages.required(helmet), "the Colossus's own resonance fits the helmet");
            kills[0] = p.getStats().getValue(guardKills);
            mobKills[0] = p.getStats().getValue(anyKills);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(sceneEnd + 1, () -> {
            for (SentinelConstruct g : gs) {
                h.assertTrue(g.isDeadOrDying(), "a guard dies with it");
                h.assertTrue(g.diesWithParent(), "as its guard");
            }
            CoreTests.eq(h, resonance[0], com.celestialascent.armor.ArmorStages.resonance(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)),
                    "the helmet's resonance: the Colossus's death only, none for its guards");
            CoreTests.eq(h, kills[0], p.getStats().getValue(guardKills), "the player's Sentinel Construct kills");
            CoreTests.eq(h, mobKills[0], p.getStats().getValue(anyKills), "the player's mob kills (no kill credit for a guard)");
        });
        h.runAfterDelay(sceneEnd + 2 + CelestialBoss.DEATH_TICKS_PLAIN + 4, () -> {
            for (SentinelConstruct g : gs) h.assertTrue(g.isRemoved(), "its plain death is over");
            AABB area = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32);
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, area).size(), "items dropped");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ExperienceOrb.class, area).size(), "XP orbs dropped");
            h.assertFalse(Progress.has(p, gs.get(0).bossId()), "a kill record for a guard");
            done(h, boss, p);
            clearDrops(h, area);
            h.succeed();
        });
    }

    /**
     * Discarding the Colossus takes its living guards with it, quietly; a guard saved before that (unloaded with its
     * chunk) and loaded again once its Colossus is gone for good leaves on its own checks, quietly too. Waited for, not
     * timed: its checks count its own ticks ({@code BOSS_CHECK_TICKS}), and the fresh guard can start ticking late.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void orphanedGuardLeavesAfterAReload(GameTestHelper h) {
        EnderColossus boss = colossus(h, AT, 1);
        boss.setNoAi(true);
        SentinelConstruct stays = guard(h, boss, new Vec3(3.5, 2, 3.5));
        SentinelConstruct unloads = guard(h, boss, new Vec3(13.5, 2, 3.5));
        SentinelConstruct[] again = {null};
        h.runAfterDelay(25, () -> {
            h.assertTrue(stays.isAlive() && unloads.isAlive(), "its guards stay while it lives");
            CompoundTag saved = unloads.saveWithoutId(new CompoundTag());
            unloads.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            boss.discard();
            h.assertTrue(stays.isRemoved() && !stays.isDeadOrDying(), "a guard goes with its discarded Colossus, quietly");
            again[0] = Empire.SENTINEL.get().create(h.getLevel());
            again[0].load(saved);
            h.getLevel().addFreshEntity(again[0]);
            CoreTests.eq(h, boss.getUUID(), again[0].guardOf(), "the reloaded guard knows its Colossus");
        });
        h.runAfterDelay(26, () -> h.succeedWhen(() -> {
            h.assertTrue(again[0].isRemoved(), "the reloaded guard left without its Colossus (its ticks " + again[0].tickCount + ")");
            h.assertFalse(again[0].isDeadOrDying(), "quietly, with no death");
        }));
    }

    /**
     * An unload never kills a guard: the Colossus and its guard both unload (saved); the guard loads first and waits,
     * its Colossus loads again before the guard's check, and the two are still linked (the guard dies with it).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void guardsOutliveAnUnloadAndStayLinked(GameTestHelper h) {
        EnderColossus boss = colossus(h, AT, 1);
        BossClock clock = BossClock.of(h, boss);
        boss.setNoAi(true);
        SentinelConstruct g = guard(h, boss, new Vec3(3.5, 2, 3.5));
        CompoundTag[] tags = {null, null};
        EnderColossus[] b2 = {null};
        SentinelConstruct[] g2 = {null};
        clock.at(25, () -> {
            tags[0] = boss.saveWithoutId(new CompoundTag());
            tags[1] = g.saveWithoutId(new CompoundTag());
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            h.assertTrue(g.isAlive(), "its Colossus's unload killed no guard");
            g.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            g2[0] = Empire.SENTINEL.get().create(h.getLevel());
            g2[0].load(tags[1]);
            h.getLevel().addFreshEntity(g2[0]);
        });
        clock.at(30, () -> {
            b2[0] = Empire.COLOSSUS.get().create(h.getLevel());
            b2[0].load(tags[0]);
            h.getLevel().addFreshEntity(b2[0]);
        });
        clock.at(30 + 45, () -> {
            h.assertTrue(g2[0].isAlive() && !g2[0].isRemoved(), "the guard waited for its Colossus");
            b2[0].hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(30 + 47, () -> {
            h.assertTrue(g2[0].isDeadOrDying() && g2[0].diesWithParent(), "still linked: it died with its Colossus");
            b2[0].discard();
            g2[0].discard();
            h.succeed();
        });
    }

    /**
     * A guard that finds its Colossus dying on its check (it was out of reach as the Colossus died, or the Colossus was
     * loaded mid-death) dies with it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = MECHANICS)
    public static void guardSeesItsColossusDyingOnItsCheck(GameTestHelper h) {
        EnderColossus boss = colossus(h, AT, 1);
        boss.setNoAi(true);
        SentinelConstruct[] g = {null};
        h.runAfterDelay(3, () -> {
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            g[0] = guard(h, boss, new Vec3(3.5, 2, 3.5));
        });
        h.runAfterDelay(3 + 24, () -> {
            h.assertTrue(g[0].isDeadOrDying() && g[0].diesWithParent(), "the guard died with its dying Colossus");
            boss.discard();
            g[0].discard();
            h.succeed();
        });
    }

    /**
     * The guards step out during its stage-change scene and start no attack before the scene is over (their target set
     * from the start, so their own global cooldown would run out within it); once it is over they fight. As stage 3
     * begins, the stage-2 guards fighting by then (their cooldowns cleared) start no attack in that scene either, nor do
     * the new ones; an attack already running when it began plays out. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360, batch = "colossus_guards_hold")
    public static void guardsHoldTheirAttacksThroughTheStageChange(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        EnderColossus boss = colossus(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<String> early = new ArrayList<>();
        boolean[] after = {false};
        Set<java.util.UUID> attacking = new java.util.HashSet<>();
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            for (BossMinion m : boss.minions()) m.discard();
            for (SentinelConstruct g : guards(h, boss)) {
                if (!g.isAlive()) continue;
                g.setTarget(p);
                if (g.currentAttack() == null) {
                    attacking.remove(g.getUUID());
                    continue;
                }
                if (!attacking.add(g.getUUID())) continue; // the same attack still running
                if (boss.inTransition()) early.add(g.currentAttack().id + " at " + h.getTick() + " in stage " + (boss.phase() + 1));
                else after[0] = true;
            }
        });
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(8, () -> h.assertTrue(boss.inTransition(), "its stage change runs"));
        int stage3 = 5 + CelestialBoss.TRANSITION_TICKS + 60;
        h.runAfterDelay(stage3, () -> {
            h.assertTrue(after[0], "the guards fight once it is over");
            for (SentinelConstruct g : guards(h, boss)) {
                for (BossAttack a : g.moveset()) g.setCooldown(a, 0); // ready to attack within the next scene
            }
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        h.runAfterDelay(stage3 + 3, () -> h.assertTrue(boss.inTransition() && boss.phase() == 2, "its stage change to 3 runs"));
        h.runAfterDelay(stage3 + CelestialBoss.TRANSITION_TICKS + 40, () -> {
            CoreTests.eq(h, List.of(), early, "guard attacks started during its stage changes");
            for (SentinelConstruct g : guards(h, boss)) g.discard();
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ intro, stage change and death effects

    /** The Fx displays (portal pieces, fragments) within {@code r} blocks of a point. */
    private static List<Display.BlockDisplay> fxNear(GameTestHelper h, Vec3 at, double r) {
        return h.getLevel().getEntitiesOfClass(Display.BlockDisplay.class, new AABB(at, at).inflate(r), d -> d.getTags().contains(Fx.TAG));
    }

    /** Every packet sent to a test player since the last call (its connection keeps every packet; taken out). */
    private static List<Object> packetsSent(ServerPlayer p) {
        List<Object> out = new ArrayList<>();
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return out;
        for (Object o = channel.readOutbound(); o != null; o = channel.readOutbound()) out.add(o);
        return out;
    }

    /** The particles of that type in those packets. */
    private static int particles(List<Object> sent, ParticleType<?> type) {
        int n = 0;
        for (Object o : sent) {
            if (o instanceof ClientboundLevelParticlesPacket pk && pk.getParticle().getType() == type) n += Math.max(1, pk.getCount());
        }
        return n;
    }

    /**
     * Every new ring of void (an Fx 2.0 ring pool of void) the boss started, by the scene tick it showed up on (a scheduled
     * effect runs at the end of the server tick, after the tests' look: it shows in the next one), with its radius.
     */
    private static void newRings(GameTestHelper h, CelestialBoss boss, long sceneStart, java.util.Set<Integer> seen, Map<Integer, Double> out) {
        for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
            com.celestialascent.core.Fx2.Spec sp = f.spec();
            // (a blast's ring racing out at its foot, SPREAD, is not one: EmpireFx.blast)
            if (sp.kind() != com.celestialascent.core.Fx2.Kind.POOL || sp.material() != com.celestialascent.core.Fx2.Material.VOID
                    || sp.inner() <= 0 || sp.has(com.celestialascent.core.Fx2.SPREAD) || !seen.add(f.id())) continue;
            out.put((int) (h.getLevel().getGameTime() - 1 - sceneStart), (double) sp.width());
        }
    }

    /** The sounds of that event in those packets. */
    private static int sounds(List<Object> sent, net.minecraft.sounds.SoundEvent sound) {
        int n = 0;
        for (Object o : sent) {
            if (o instanceof net.minecraft.network.protocol.game.ClientboundSoundPacket pk && pk.getSound().value() == sound) n++;
        }
        return n;
    }

    /**
     * The intro follows its clip ({@link EnderColossus#INTRO_GRIP}, shown {@code clipLag} ticks behind the scene, INTRO
     * always at speed 1), in the full intro and in the veterans' short one: the End portal stands under it from the
     * start (its pool, its rim and twelve frames), turned with its body so its fists land on the glowing rim (between the
     * pool's edge and the rim's, clear of the frames), the puff of end stone at its fists reaches a watching player on
     * exactly the grip's INTRO tick and on no other, and the portal is gone once it has closed (no display left behind).
     * The roar (a ring of void and the growl) comes on its tick in the full intro; the veterans' 40-tick intro ends
     * before it, and neither follows that scene (the clip it belongs to was cut). The player stands off the Colossus's
     * axes, so a portal square to the world would not do. Each in a batch of its own: no other test's effects near the
     * player, and for the veterans every player around must have defeated the Colossus.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "colossus_intro")
    public static void introFollowsTheClipInTheFullIntro(GameTestHelper h) {
        introFollowsTheClip(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "colossus_intro_veteran")
    public static void introFollowsTheClipInTheVeteransIntro(GameTestHelper h) {
        introFollowsTheClip(h, true);
    }

    private static void introFollowsTheClip(GameTestHelper h, boolean veteran) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 3.5)); // it turns to face it: about 27 degrees off the axes
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(ON));
        Map<ServerPlayer, Progress> before = new HashMap<>();
        if (veteran) {
            // Every player within the scene's reach (other tests' players too) a veteran until the boss has decided.
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ender_colossus");
            for (ServerPlayer other : h.getLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(80))) {
                Progress old = Progress.get(other);
                before.put(other, old);
                List<net.minecraft.resources.ResourceLocation> kills = new ArrayList<>(old.kills());
                if (!kills.contains(id)) kills.add(id);
                other.setData(Progress.TYPE, new Progress(kills));
            }
        }
        EnderColossus boss = h.spawn(Empire.COLOSSUS.get(), ON); // no IntroDone: its first AI tick starts the intro
        BossClock clock = BossClock.of(h, boss);
        long[] start = {-1};
        int[] pieces = {-1};
        // INTRO tick -> end stone particles and growls the player was sent, rings of void the Colossus started
        Map<Integer, Integer> dust = new HashMap<>(), growl = new HashMap<>();
        Map<Integer, Double> ring = new HashMap<>();
        java.util.Set<Integer> seenRings = new java.util.HashSet<>();
        boolean[] rift = {false};
        h.onEachTick(() -> {
            if (start[0] < 0 && boss.scene() == BossScene.INTRO) start[0] = boss.sceneStart();
            List<Object> sent = packetsSent(p);
            if (start[0] < 0) return;
            if (!boss.portalEffects().isEmpty()) rift[0] = true;
            // A scheduled effect runs at the end of the server tick, after the tests' look: its packets show in the next one.
            int tick = (int) (h.getLevel().getGameTime() - 1 - start[0]);
            int n = particles(sent, ParticleTypes.BLOCK), g = sounds(sent, SoundEvents.ENDER_DRAGON_GROWL);
            if (n > 0) dust.merge(tick, n, Integer::sum);
            if (g > 0) growl.merge(tick, g, Integer::sum);
            newRings(h, boss, start[0], seenRings, ring);
        });
        clock.at(3, () -> {
            before.forEach((pl, old) -> {
                if (pl != p) pl.setData(Progress.TYPE, old);
            });
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "its intro");
            CoreTests.eq(h, veteran ? CelestialBoss.INTRO_TICKS_SEEN : CelestialBoss.INTRO_TICKS, boss.sceneLength(), "the intro's length");
            pieces[0] = boss.portalDisplays().size();
            CoreTests.eq(h, 1, boss.portalEffects().size(), "the rift turning under it (a whirlpool of void)");
            // Its fists come down on the rift's lip: past its bowl, inside its edge, clear of the frames round it.
            for (Vec3 grip : List.of(EnderColossus.INTRO_GRIP_RIGHT, EnderColossus.INTRO_GRIP_LEFT)) {
                Vec3 fist = boss.modelPoint(grip);
                double d = Math.hypot(fist.x - boss.getX(), fist.z - boss.getZ());
                double[] edge = boss.portalEdgesToward(fist);
                h.assertTrue(edge[0] < d && d < edge[1], String.format("a fist on the rim: %.2f out, the pool's edge %.2f, the rim's %.2f", d, edge[0], edge[1]));
                h.assertTrue(d + 0.3 < EnderColossus.PORTAL_FRAMES - 0.4, String.format("a fist clear of the frames: %.2f out", d));
            }
            AiRuleTests.idle(boss); // nothing of its own after the veterans' short intro: what follows that scene is the intro's
        });
        int close = 1 + 5 + EnderColossus.INTRO_CLOSE;
        clock.at(close + EnderColossus.PORTAL_SHUT + 8, () -> {
            CoreTests.eq(h, 0, boss.portalDisplays().size(), "portal pieces left once it has closed");
            CoreTests.eq(h, 0, boss.portalEffects().size(), "the rift closed");
            CoreTests.eq(h, 0, fxNear(h, at, 6).size(), "Fx displays left round it");
        });
        clock.at(1 + 5 + EnderColossus.INTRO_ROAR + 8, () -> {
            CoreTests.eq(h, 12, pieces[0], "the portal's frames as the intro begins");
            h.assertTrue(rift[0], "a rift of void under it");
            CoreTests.eq(h, 1 + boss.mainBlendTicks() + EnderColossus.INTRO_GRIP, boss.introGripTick(), "the grip's tick");
            CoreTests.eq(h, List.of(boss.introGripTick()), new ArrayList<>(dust.keySet()), "INTRO ticks with end stone dust");
            h.assertTrue(dust.get(boss.introGripTick()) >= 20, "a puff at each fist: " + dust.get(boss.introGripTick()) + " particles");
            if (veteran) {
                h.assertTrue(boss.introRoarTick() >= CelestialBoss.INTRO_TICKS_SEEN, "the roar comes after the veterans' intro");
                CoreTests.eq(h, Map.of(), ring, "rings of void during or after the veterans' intro (INTRO tick -> radius)");
                CoreTests.eq(h, Map.of(), growl, "growls during or after the veterans' intro (INTRO tick -> growls)");
            } else {
                CoreTests.eq(h, 1 + boss.mainBlendTicks() + EnderColossus.INTRO_ROAR, boss.introRoarTick(), "the roar's tick");
                CoreTests.eq(h, java.util.Set.of(boss.introRoarTick()), ring.keySet(), "the ring of void of the roar (INTRO tick -> radius): " + ring);
                h.assertTrue(ring.get(boss.introRoarTick()) > boss.getBbWidth() / 2, "round its feet, outside its body");
                CoreTests.eq(h, Map.of(boss.introRoarTick(), 1), growl, "the roar's growl (INTRO tick -> growls)");
            }
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A Colossus killed mid-intro (a /kill: nothing else hurts it in a scene) closes its portal still, but its fists
     * grip no rim and it roars no more after it has died: no end stone dust on the grip's tick and no growl, though its
     * death runs on through the intro's ticks. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "colossus_intro_killed")
    public static void colossusKilledMidIntroNeitherGripsNorRoars(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = h.spawn(Empire.COLOSSUS.get(), ON); // no IntroDone: its first AI tick starts the intro
        BossClock clock = BossClock.of(h, boss);
        long[] start = {-1};
        Map<Integer, Integer> dust = new HashMap<>(), growl = new HashMap<>();
        h.onEachTick(() -> {
            if (start[0] < 0 && boss.scene() == BossScene.INTRO) start[0] = boss.sceneStart();
            List<Object> sent = packetsSent(p);
            if (start[0] < 0) return;
            int tick = (int) (h.getLevel().getGameTime() - 1 - start[0]);
            int n = particles(sent, ParticleTypes.BLOCK), g = sounds(sent, SoundEvents.ENDER_DRAGON_GROWL);
            if (n > 0) dust.merge(tick, n, Integer::sum);
            if (g > 0) growl.merge(tick, g, Integer::sum);
        });
        clock.at(8, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "its intro");
            h.assertTrue(boss.introGripTick() > 8 && boss.introRoarTick() > 8, "killed before the grip and the roar");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(1 + 5 + EnderColossus.INTRO_CLOSE + EnderColossus.PORTAL_SHUT + 8, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "dying");
            CoreTests.eq(h, 0, boss.portalDisplays().size(), "the intro's portal closed all the same");
        });
        clock.at(1 + 5 + EnderColossus.INTRO_ROAR + 8, () -> {
            h.assertFalse(dust.containsKey(boss.introGripTick()), "end stone dust on the grip's tick: " + dust);
            CoreTests.eq(h, Map.of(), growl, "growls after it died (INTRO tick -> growls)");
            boss.discard();
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    /** A Colossus discarded mid-intro takes its portal with it at once (rule 4.17, trap 11). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "colossus_intro_removed")
    public static void portalGoesWithTheColossus(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(ON));
        EnderColossus boss = h.spawn(Empire.COLOSSUS.get(), ON);
        h.runAfterDelay(8, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "its intro");
            h.assertTrue(fxNear(h, at, 6).size() >= 12, "its portal's frames stand");
            CoreTests.eq(h, 1, boss.portalEffects().size(), "its rift turns");
            boss.discard();
        });
        h.runAfterDelay(10, () -> {
            CoreTests.eq(h, 0, fxNear(h, at, 6).size(), "Fx displays left round it");
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects left");
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    /**
     * The stage change's surge follows its clip: a real stage change to stage 2, and the ring of void round its feet (28
     * points 2.6 blocks out, at its feet) reaches a watching player on exactly the TRANSITION tick on which phase2 shows
     * its surge (the plain 30-tick stage change plays the 70-tick clip at 2), and on no other; the guards' rifts (their own
     * bursts of void) are no ring. In a batch of its own (its pillars, guards and Riftlings).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "colossus_surge")
    public static void surgeFollowsTheClip(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        EnderColossus boss = colossus(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noAdds(h, boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        boolean scenes = ModConfig.CINEMATIC_SCENES.get();
        double speed = scenes ? 1.0 : 2.0;
        CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + EnderColossus.PHASE2_SURGE) / speed), boss.surgeTick(1), "phase2's surge");
        long[] start = {-1};
        Map<Integer, Double> ring = new HashMap<>(); // TRANSITION tick -> the radius of each ring of void it started
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            if (start[0] < 0 && boss.scene() == BossScene.TRANSITION) start[0] = boss.sceneStart();
            if (start[0] < 0) return;
            newRings(h, boss, start[0], seen, ring);
        });
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(5 + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            h.assertTrue(start[0] >= 0, "its stage change ran");
            CoreTests.eq(h, 1, boss.phase(), "in stage 2");
            CoreTests.eq(h, Map.of(boss.surgeTick(1), (double) (float) EnderColossus.SURGE_RING), ring, "the surge's ring (TRANSITION tick -> radius)");
            for (SentinelConstruct g : guards(h, boss)) g.discard();
            done(h, boss, p);
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    /**
     * The death follows its clip in both scene modes: the end stone fragments fly on {@link
     * EnderColossus#deathCollapseTick()}, in the cinematic 140-tick death on the clip's tick plus the lag, in the plain
     * 80-tick one (the clip at 1.75) well before the Colossus is removed; the void it sinks into stands from its tick on
     * and nothing of it is left once the Colossus is gone. The plain one in a batch of its own (the config is global; it
     * is put back as soon as the death has begun, and after the batch).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_death")
    public static void deathCollapseFollowsTheClip(GameTestHelper h) {
        deathCollapse(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "colossus_death_plain")
    public static void plainDeathCollapseFollowsTheClip(GameTestHelper h) {
        deathCollapse(h, true);
    }

    /** The config before plainDeathCollapseFollowsTheClip changed it, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = "colossus_death_plain")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    private static void deathCollapse(GameTestHelper h, boolean plain) {
        if (plain) {
            scenesBefore = ModConfig.CINEMATIC_SCENES.get();
            ModConfig.CINEMATIC_SCENES.set(false);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        EnderColossus boss = colossus(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3 at = boss.position();
        int[] flewAt = {-1}, voidAt = {-1};
        h.onEachTick(() -> {
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            if (voidAt[0] < 0 && !boss.portalEffects().isEmpty()) voidAt[0] = boss.deathTime;
            if (flewAt[0] < 0 && boss.runningFx().stream().anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.DEBRIS
                    && com.celestialascent.core.Fx2Shapes.debrisPiece(f.spec()) == com.celestialascent.core.Fx2.Piece.END_STONE
                    && com.celestialascent.core.Fx2Shapes.debrisCount(f.spec()) >= 12)) flewAt[0] = boss.deathTime;
        });
        h.runAfterDelay(5, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(7, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "dying");
            int length = plain ? CelestialBoss.DEATH_TICKS_PLAIN : CelestialBoss.DEATH_TICKS;
            CoreTests.eq(h, length, boss.sceneLength(), "the death's length");
            double speed = plain ? 1.75 : 1.0;
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + EnderColossus.DEATH_COLLAPSE + 1) / speed),
                    boss.deathCollapseTick(), "the collapse's tick");
            h.assertTrue(boss.deathCollapseTick() < length - 10, "the collapse well before the end: " + boss.deathCollapseTick());
            if (plain) restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(5 + (plain ? CelestialBoss.DEATH_TICKS_PLAIN : CelestialBoss.DEATH_TICKS) + 10, () -> {
            h.assertTrue(boss.isRemoved(), "removed after its death");
            double speed = plain ? 1.75 : 1.0;
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + EnderColossus.DEATH_VOID) / speed), voidAt[0], "the void opened on its tick");
            CoreTests.eq(h, boss.deathCollapseTick(), flewAt[0], "the fragments flew on the collapse's tick");
            CoreTests.eq(h, 0, fxNear(h, at, 6).size(), "Fx displays left once it is gone");
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects left once it is gone");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }
}
