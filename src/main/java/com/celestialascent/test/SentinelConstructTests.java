package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
import com.celestialascent.progress.Progress;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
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
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Sentinel Construct on the 2.0 framework: every attack runs to its end on a real Construct and lands on a survival
 * player, holding still through its recovery; the combo; the low beams' jump and cover; the cut salvo; the shield and its
 * drones; the repair and what breaks it; the pylons, their zaps and their stand-ins without arena edits; the drones
 * arriving with the stages up to the cap and dying with it; the hiding answer and the AI rules with its own moves; and a
 * real fight whose arena is restored.
 *
 * <p>The Construct stands in the test floor (stone at y 1) where it must not move, and on it (y 2) where it must (the
 * charge) or where its low beams must clear the floor. Each Construct's only target is its test's player
 * ({@link AiRuleTests#pin}). Survival test players cannot be hurt for their first 60 ticks, so attacks start at
 * {@link #START}. Tests whose arena edits or drones reach past the floor have a batch of their own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SentinelConstructTests {
    private SentinelConstructTests() {}

    private static final String ATTACKS = "sentinel_attacks", MECHANICS = "sentinel_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the Construct stands: in the floor (it cannot walk there), and on it (it can move, without AI). */
    private static final BlockPos AT = new BlockPos(8, 1, 11), ON = new BlockPos(8, 2, 11);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);

    // ------------------------------------------------------------------ helpers

    /** A Sentinel Construct in {@code phase} (loaded so, without a stage change: no scene, no pylons, no drones), no intro. */
    static SentinelConstruct construct(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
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

    /**
     * The game ticks on which a hit of the boss landed on the player, and the damage of the last one: the player is
     * healed back to full every tick, but its damage immunity (10 ticks after a hit) is left alone, as in a real fight.
     */
    private static List<Long> landedHits(GameTestHelper h, CelestialBoss boss, ServerPlayer p, float[] last) {
        List<Long> out = new ArrayList<>();
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) {
                out.add(h.getTick());
                last[0] = lost;
            }
            p.setHealth(p.getMaxHealth());
        });
        return out;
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

    /** A survival player's hit on the boss: magic (past its armour), {@code share} of its max health. */
    private static void hit(GameTestHelper h, CelestialBoss boss, double share) {
        ServerPlayer hitter = h.makeMockServerPlayerInLevel();
        boss.invulnerableTime = 0;
        boss.hurt(boss.damageSources().indirectMagic(hitter, hitter), (float) (share * boss.effectiveMaxHealth()));
        h.getLevel().getServer().getPlayerList().remove(hitter);
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The block states of the floor and the five layers above it (helper y 1 to 6, the pylons' height), by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 1; y <= 6; y++) {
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

    /** Its mending beams running now (Fx 2.0 beams in the mending colour). */
    static long mendingBeams(CelestialBoss boss) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.BEAM
                && f.spec().color() == SentinelConstruct.MEND).count();
    }

    /** Its effects running now of a kind (and, for debris, a piece; null: any). */
    static long running(CelestialBoss boss, com.celestialascent.core.Fx2.Kind kind, com.celestialascent.core.Fx2.Piece piece) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == kind
                && (piece == null || com.celestialascent.core.Fx2Shapes.debrisPiece(f.spec()) == piece)).count();
    }

    /** Warning zones of that shape within 20 blocks of the boss ({@code steady}: only steady ones, else only filling ones). */
    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, boolean steady) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20),
                z -> z.isSteady() == steady && z.shape() == shape);
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a Construct in {@code phase} standing on the floor, its target at {@code playerAt}, after
     * {@code setup}, and runs it to its end: the Construct is alive, a damaging attack has hurt the player, and through
     * its whole RECOVERY it held still, kept the attack as its current one and dealt no ultimate damage. {@code after}
     * adds checks at the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, Vec3 playerAt, boolean flying, boolean damages,
                                   Consumer<SentinelConstruct> setup, BiConsumer<SentinelConstruct, ServerPlayer> after) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        SentinelConstruct boss = construct(h, ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the Construct has " + id);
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
        h.runAfterDelay(START + a.duration() + 4, () -> {
            h.assertTrue(boss.isAlive(), id + ": the Construct survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void laserRuns(GameTestHelper h) {
        attackRuns(h, "laser", 0, MID, false, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void stompRuns(GameTestHelper h) {
        attackRuns(h, "stomp", 0, NEAR, false, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void sweepLaserRuns(GameTestHelper h) {
        attackRuns(h, "sweep_laser", 0, MID, false, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void mortarSalvoRuns(GameTestHelper h) {
        attackRuns(h, "mortar_salvo", 0, FAR, false, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void trackingLaserRuns(GameTestHelper h) {
        attackRuns(h, "tracking_laser", 0, new Vec3(8.5, 10, 4.5), true, true, null, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the laser grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    /**
     * The charge rams its target. Its target wears three Nebula splitters, every roll of the dodge forced to come up: the
     * line's zone goes at the impact, the ram arrives at least 3 ticks later and still lands at its first try, with no mist
     * (ruling B.19: a dodge never works against what a warning zone announced). The zone bars the dodge into the
     * recovery's third tick (its first and the 2 ticks of grace); on the next one a blow nothing announced is dodged again.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void chargeRuns(GameTestHelper h) {
        SentinelConstruct[] boss = {null};
        int[] missed = {0};
        long[] hitAt = {-1}, over = {-1};
        h.onEachTick(() -> {
            if (boss[0] == null || !(boss[0].getTarget() instanceof ServerPlayer p)) return;
            ArmorPowerTests.forceDodge(p);
            if (hitAt[0] < 0 && p.getLastDamageSource() != null && p.getLastDamageSource().getEntity() == boss[0]) hitAt[0] = h.getTick();
            if (over[0] < 0 && boss[0].inRecovery()) { // seen on the last active tick: the recovery's first comes next
                over[0] = h.getTick();
                long arrived = hitAt[0] - (START + 1 + boss[0].attack("charge").impactTick());
                h.assertTrue(hitAt[0] > 0 && arrived >= 3, "the ram hit its target 3 ticks or more after its zone went: " + arrived);
                CoreTests.eq(h, missed[0], boss[0].swallowedStrikes(), "at its first try, the dodge's roll forced");
                CoreTests.eq(h, 0, ArmorPowerTests.mists(p), "with no mist");
            }
            long since = over[0] < 0 ? -1 : h.getTick() - over[0];
            if (since == 3) {
                p.invulnerableTime = 0;
                h.assertTrue(boss[0].strike(p, 1), "the recovery's third tick, the grace's last: still barred");
            } else if (since == 4) {
                p.invulnerableTime = 0;
                ArmorPowerTests.forceDodge(p);
                h.assertFalse(boss[0].strike(p, 1), "past the grace: a blow nothing announced is dodged");
                CoreTests.eq(h, 1, ArmorPowerTests.mists(p), "in the mist");
            }
        });
        attackRuns(h, "charge", 1, FAR, false, true, b -> {
            ArmorPowerTests.wearNebula((ServerPlayer) b.getTarget());
            missed[0] = b.swallowedStrikes();
            boss[0] = b;
        }, (b, p) -> {
            h.assertTrue(b.getZ() < h.absoluteVec(Vec3.atBottomCenterOf(ON)).z - 5, "it rammed toward its target, at z " + b.getZ());
            CoreTests.eq(h, 1, ArmorPowerTests.mists(p), "one dodge, after the ram");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void shieldDronesRuns(GameTestHelper h) {
        attackRuns(h, "shield_drones", 1, MID, false, false, null, (b, p) -> {
            CoreTests.eq(h, SentinelConstruct.SHIELD_DRONES, b.shieldDrones().size(), "linked drones");
            h.assertTrue(b.shielded(), "the shield is up");
        });
    }

    /** The ultimate: the low beam all the way round, so the player behind it is hit too; a stagger follows. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = ATTACKS)
    public static void overloadRuns(GameTestHelper h) {
        attackRuns(h, "overload", 2, new Vec3(8.5, 2, 14.5), false, true, null, (b, p) ->
                h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the Construct"));
    }

    /**
     * self_repair at half health, undisturbed: about a tenth of its health without the per-player bonus back
     * ({@link CelestialBoss#healBase()}); its mending beams shine through the channel and go as it ends (the plates go
     * back then). In a batch of its own: the other tests' players would count for its health.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sentinel_repair")
    public static void selfRepairRuns(GameTestHelper h) {
        float[] before = {0};
        SentinelConstruct[] held = {null};
        int[] lastActive = {-1}, inRecovery = {0};
        h.onEachTick(() -> {
            SentinelConstruct b = held[0];
            if (b == null || b.currentAttack() == null || !b.currentAttack().id.equals("self_repair")) return;
            int beams = (int) mendingBeams(b);
            if (b.currentWindow() == BossAttack.Window.ACTIVE) lastActive[0] = beams;
            // This look comes after the Construct's tick has moved its attack on to the next tick: beams that live through
            // the channel's ACTIVE ticks are gone on the first recovery look, beams that outlive it show on more.
            else if (b.inRecovery() && beams > 0) inRecovery[0]++;
        });
        attackRuns(h, "self_repair", 2, MID, false, false, b -> {
            held[0] = b;
            b.setHealth(b.getMaxHealth() * 0.5f);
            before[0] = b.getHealth() / b.getMaxHealth(); // shares: max health follows the players around
        }, (b, p) -> {
            float healed = b.getHealth() / b.getMaxHealth() - before[0];
            float want = SentinelConstruct.REPAIR_SHARE * b.healBase() / b.getMaxHealth();
            h.assertTrue(Math.abs(healed - want) < 0.01f, "it healed " + healed + " of its health, expected " + want);
            h.assertFalse(b.isStaggered(), "an undisturbed repair does not stagger it");
            CoreTests.eq(h, 2, lastActive[0], "its two mending beams on the channel's last tick");
            h.assertTrue(inRecovery[0] <= 1, "the beams go with the channel: seen on " + inRecovery[0] + " recovery looks");
        });
    }

    /** Where the three extra players of the 4-player repair tests stand: on the floor, clear of the Construct. */
    private static final Vec3[] THREE_MORE = {new Vec3(2.5, 2, 3.5), new Vec3(14.5, 2, 3.5), new Vec3(8.5, 2, 1.5)};

    /** Three more survival players at {@link #THREE_MORE}: with the test's own, four round the Construct. */
    private static ServerPlayer[] threeMore(GameTestHelper h) {
        ServerPlayer[] more = new ServerPlayer[THREE_MORE.length];
        for (int k = 0; k < more.length; k++) more[k] = Bosses2Tests.survivalPlayer(h, THREE_MORE[k]);
        return more;
    }

    /**
     * Its health without the per-player bonus, as a share of its max health, with 4 players: 1 / (1 + perPlayer x 3) at its
     * tuning ({@link CelestialBoss#healBase()}). Checks that its scaling counted the 4 and returns the share.
     */
    private static float fourPlayerBase(GameTestHelper h, SentinelConstruct b) {
        CoreTests.eq(h, 4, b.participants().size(), "players round it");
        float base = b.healBase() / b.getMaxHealth();
        double want = 1 / (1 + b.tuning().perPlayer() * 3);
        h.assertTrue(Math.abs(base - want) < 1e-4, "healBase / max health with 4 players: " + base + ", expected " + want);
        return base;
    }

    /**
     * self_repair with 4 players round the Construct: it heals {@link SentinelConstruct#REPAIR_SHARE} of its
     * health without the per-player bonus ({@link CelestialBoss#healBase()}), not of its max health. In a batch of its own:
     * its players count for its health.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sentinel_repair_4p")
    public static void selfRepairHealsWithoutThePerPlayerBonus(GameTestHelper h) {
        ServerPlayer[] more = threeMore(h);
        float[] before = {0};
        attackRuns(h, "self_repair", 2, MID, false, false, b -> {
            b.rescaleNow();
            b.setHealth(b.getMaxHealth() * 0.5f);
            before[0] = b.getHealth() / b.getMaxHealth();
        }, (b, p) -> {
            float base = fourPlayerBase(h, b);
            float healed = b.getHealth() / b.getMaxHealth() - before[0];
            float want = SentinelConstruct.REPAIR_SHARE * base;
            h.assertTrue(Math.abs(healed - want) < 0.01f, "it healed " + healed + " of its max health, expected " + want
                    + " (" + SentinelConstruct.REPAIR_SHARE + " would be a share of its max health)");
            h.assertFalse(b.isStaggered(), "an undisturbed repair does not stagger it");
            for (ServerPlayer x : more) h.getLevel().getServer().getPlayerList().remove(x);
        });
    }

    /** Every attack of the Construct has a test above, with its flags and stages. */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("charge", "laser", "mortar_salvo", "overload", "self_repair", "shield_drones", "stomp", "sweep_laser",
                "tracking_laser"), ids, "the Sentinel Construct's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String id : List.of("laser", "stomp", "sweep_laser", "mortar_salvo", "tracking_laser")) {
            h.assertTrue(boss.attack(id).allowedIn(0), id + ": from stage 1");
        }
        for (String id : List.of("charge", "shield_drones")) {
            h.assertTrue(boss.attack(id).allowedIn(1) && !boss.attack(id).allowedIn(0), id + ": from stage 2");
        }
        for (String id : List.of("overload", "self_repair")) {
            h.assertTrue(boss.attack(id).allowedIn(2) && !boss.attack(id).allowedIn(1), id + ": stage 3 only");
        }
        h.assertTrue(boss.attack("charge").isGapCloser(), "charge is the gap closer");
        h.assertTrue(boss.attack("tracking_laser").isAntiAir(), "tracking_laser is the anti-air move");
        h.assertTrue(boss.attack("overload").isUltimate(), "overload is the ultimate");
        CoreTests.eq(h, Empire.SHIELD_DRONE.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo and beams

    /** siege_protocol runs its chain in stage 2: charge, stomp, sweep_laser; it hurts. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = MECHANICS)
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        SentinelConstruct boss = construct(h, ON, 1);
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
            boss.forceCombo("siege_protocol", p);
        });
        int length = boss.attack("charge").duration() + boss.attack("stomp").duration() + boss.attack("sweep_laser").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("charge", "stomp", "sweep_laser"), order, "the chain");
            h.assertTrue(dealt[0] > 0, "the combo hurt the player");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("sweep_laser")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * sweep_laser's low beam: the player in the open is hit; one whose feet are above the beam (a jump) and one behind a
     * wall (cover) are not, though both stand inside its half circle; nor is one beside the Construct just outside the
     * half circle (what is shown is what hits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void sweepIsJumpedOrBlocked(GameTestHelper h) {
        for (int z = 7; z <= 10; z++) h.setBlock(new BlockPos(6, 2, z), Blocks.STONE_BRICKS);
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer jumping = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 3, 8.5));
        ServerPlayer covered = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 7.5));
        // Beside it, a little behind the line the half circle ends on: within the beam's widened slice, outside the zone.
        ServerPlayer beside = Bosses2Tests.survivalPlayer(h, new Vec3(10.0, 2, 11.8));
        SentinelConstruct boss = construct(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, open);
        AiRuleTests.idle(boss);
        float[] hitOpen = tracker(h, boss, open), hitJumping = tracker(h, boss, jumping), hitCovered = tracker(h, boss, covered);
        float[] hitBeside = tracker(h, boss, beside);
        BossAttack sweep = boss.attack("sweep_laser");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(sweep, open);
        });
        h.runAfterDelay(START + sweep.duration() + 3, () -> {
            h.assertTrue(hitOpen[0] > 0, "the player in the open was hit");
            CoreTests.eq(h, 0f, hitJumping[0], "damage to the player above the beam");
            CoreTests.eq(h, 0f, hitCovered[0], "damage to the player behind the wall");
            CoreTests.eq(h, 0f, hitBeside[0], "damage to the player beside it, outside the zone shown");
            done(h, boss, open, jumping, covered, beside);
            for (int z = 7; z <= 10; z++) h.setBlock(new BlockPos(6, 2, z), Blocks.AIR);
            h.succeed();
        });
    }

    /** The laser stops at blocks: a player behind a wall takes nothing, the beam ends on the wall. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void laserStopsAtCover(GameTestHelper h) {
        for (int x = 6; x <= 10; x++) for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(x, y, 8), Blocks.STONE_BRICKS);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack laser = boss.attack("laser");
        h.runAfterDelay(START, () -> boss.forceAttack(laser, p));
        h.runAfterDelay(START + laser.duration() + 3, () -> {
            CoreTests.eq(h, 0f, dealt[0], "damage through the wall");
            done(h, boss, p);
            for (int x = 6; x <= 10; x++) for (int y = 2; y <= 6; y++) h.setBlock(new BlockPos(x, y, 8), Blocks.AIR);
            h.succeed();
        });
    }

    /**
     * A salvo cut short (here: aborted after two launches) fires no more shells: their circles go at once and nothing lands
     * after the cut. In a batch of its own: a salvo aims at up to three enemies in reach, the neighbouring tests' players
     * too.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_salvo_cut")
    public static void cutSalvoFiresNoMore(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        SentinelConstruct boss = construct(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack salvo = boss.attack("mortar_salvo");
        int cut = START + 1 + salvo.impactTick() + SentinelConstruct.SHELL_GAP + 2;
        h.runAfterDelay(START, () -> boss.forceAttack(salvo, p));
        h.runAfterDelay(cut, () -> {
            h.assertTrue(zones(h, boss, Telegraph.Shape.CIRCLE, false).size() >= 2, "two shells in flight");
            boss.abortAttack();
            dealt[0] = 0;
            CoreTests.eq(h, 0, zones(h, boss, Telegraph.Shape.CIRCLE, false).size(), "shell circles left after the cut");
        });
        h.runAfterDelay(cut + SentinelConstruct.SHELL_FLIGHT * 2, () -> {
            CoreTests.eq(h, 0f, dealt[0], "damage after the cut");
            CoreTests.eq(h, 0, zones(h, boss, Telegraph.Shape.CIRCLE, false).size(), "shell circles after the cut");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Every laser hit lands, against the player's real damage immunity (a hit within 10 ticks of one as strong does
     * nothing): {@link SentinelConstruct#LASER_HITS} hits of {@link SentinelConstruct#LASER_DAMAGE},
     * {@link SentinelConstruct#LASER_EVERY} ticks apart.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void everyLaserHitLands(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] last = {0};
        List<Long> hits = landedHits(h, boss, p, last);
        BossAttack laser = boss.attack("laser");
        h.runAfterDelay(START, () -> boss.forceAttack(laser, p));
        h.runAfterDelay(START + laser.duration() + 3, () -> {
            CoreTests.eq(h, SentinelConstruct.LASER_HITS, hits.size(), "laser hits that landed, at ticks " + hits);
            for (int k = 1; k < hits.size(); k++) {
                CoreTests.eq(h, (long) SentinelConstruct.LASER_EVERY, hits.get(k) - hits.get(k - 1), "ticks between hits " + k + " and " + (k + 1));
            }
            float want = (float) (SentinelConstruct.LASER_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(last[0] - want) < 0.01f, "each hit in full: " + last[0] + ", expected " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A spread salvo catches one player at most {@link SentinelConstruct#SHELL_HITS_MAX} times, at least
     * {@link SentinelConstruct#SHELL_HIT_GAP} ticks apart, each shell in full (its first lands right on the player). In a
     * batch of its own, so every shell is aimed at this player.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sentinel_salvo_cap")
    public static void salvoCatchesAPlayerAtMostTwice(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        SentinelConstruct boss = construct(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] last = {0};
        List<Long> hits = landedHits(h, boss, p, last);
        BossAttack salvo = boss.attack("mortar_salvo");
        h.runAfterDelay(START, () -> boss.forceAttack(salvo, p));
        h.runAfterDelay(START + salvo.duration() + 3, () -> {
            h.assertTrue(hits.size() >= 1 && hits.size() <= SentinelConstruct.SHELL_HITS_MAX, "shells that landed on the player: " + hits);
            for (int k = 1; k < hits.size(); k++) {
                h.assertTrue(hits.get(k) - hits.get(k - 1) >= SentinelConstruct.SHELL_HIT_GAP, "shells far enough apart: " + hits);
            }
            float want = (float) (SentinelConstruct.SHELL_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(last[0] - want) < 0.01f, "each shell in full: " + last[0] + ", expected " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A sweep hit swallowed by the damage immunity of another hit just before (a strong hit from elsewhere) is tried
     * again while the beam is still on the player, and lands in full: it is counted only once it landed.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void sweepHitLandsAfterAnotherHitsImmunity(GameTestHelper h) {
        // 1.3 blocks in front of its centre: the beam is on the player for 5 ticks (ACTIVE ticks 8 to 12).
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 10.2));
        SentinelConstruct boss = construct(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack sweep = boss.attack("sweep_laser");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(sweep, p);
        });
        // A hit of 15 on the impact leaves the player immune to anything up to 15 for 10 ticks: the beam's first ticks on
        // it are swallowed, its last ones are past the immunity (a tick or two either way still leaves both).
        h.runAfterDelay(START + 1 + sweep.impactTick(), () -> p.hurt(p.damageSources().magic(), 15f));
        h.runAfterDelay(START + sweep.duration() + 3, () -> {
            h.assertTrue(boss.swallowedStrikes() > 0, "a sweep hit was swallowed by the immunity and tried again");
            float want = (float) (SentinelConstruct.SWEEP_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(dealt[0] - want) < 0.01f, "the sweep landed once, in full: " + dealt[0] + ", expected " + want);
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ shield and repair

    /** self_repair never starts behind the shield (it could not be broken there); with the drones down it can. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = MECHANICS)
    public static void noRepairBehindTheShield(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack shield = boss.attack("shield_drones"), repair = boss.attack("self_repair");
        h.runAfterDelay(START, () -> boss.forceAttack(shield, p));
        h.runAfterDelay(START + shield.duration() + 3, () -> {
            boss.setHealth(boss.getMaxHealth() * 0.6f);
            boss.setCooldown(repair, 0);
            h.assertTrue(boss.shielded(), "the shield is up");
            h.assertFalse(boss.canStart(repair, p), "no repair behind the shield");
            for (ShieldDrone d : boss.shieldDrones()) d.kill();
            h.assertTrue(boss.canStart(repair, p), "with the drones down the repair can start");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * shield_drones: two linked drones circle the Construct, and while one lives a hit does nothing; with one destroyed
     * the shield holds, with both destroyed hits land again.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MECHANICS)
    public static void shieldHoldsUntilTheDronesFall(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack shield = boss.attack("shield_drones");
        int up = START + 1 + shield.impactTick() + 2;
        h.runAfterDelay(START, () -> boss.forceAttack(shield, p));
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, 2, boss.shieldDrones().size(), "linked drones");
            float before = boss.getHealth();
            hit(h, boss, 0.05);
            CoreTests.eq(h, before, boss.getHealth(), "health after a hit on the shield");
        });
        // After their spawn they fly to their spots on the orbit (each where it spawned) and keep up with them.
        Map<ShieldDrone, Integer> onSpot = new HashMap<>();
        h.onEachTick(() -> {
            if (h.getTick() < up) return;
            for (ShieldDrone d : boss.shieldDrones()) {
                if (!d.isEmerging() && d.position().distanceTo(d.orbitSpot(boss)) < 0.5) onSpot.putIfAbsent(d, (int) h.getTick());
            }
        });
        h.runAfterDelay(up + BossMinion.SPAWN_TICKS + 30, () -> {
            for (ShieldDrone d : boss.shieldDrones()) {
                h.assertTrue(onSpot.containsKey(d), "a linked drone reached its orbit spot after its spawn");
                double off = d.position().distanceTo(d.orbitSpot(boss));
                h.assertTrue(off < 0.5, "and keeps up with it: " + off + " blocks behind");
                double r = Math.hypot(d.getX() - boss.getX(), d.getZ() - boss.getZ());
                h.assertTrue(Math.abs(r - ShieldDrone.ORBIT_RADIUS) < 0.5, "a linked drone circles the Construct, " + r + " blocks out");
            }
            List<ShieldDrone> two = boss.shieldDrones();
            double a0 = Math.atan2(two.get(0).getZ() - boss.getZ(), two.get(0).getX() - boss.getX());
            double a1 = Math.atan2(two.get(1).getZ() - boss.getZ(), two.get(1).getX() - boss.getX());
            double gap = Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(a1 - a0)));
            h.assertTrue(gap > ShieldDrone.MIN_GAP - 10, "the two drones keep apart on their orbit: " + gap + " degrees");
            boss.shieldDrones().get(0).kill();
            h.assertTrue(boss.shielded(), "one drone left: the shield holds");
            float before = boss.getHealth();
            hit(h, boss, 0.05);
            CoreTests.eq(h, before, boss.getHealth(), "health after a hit with one drone left");
            boss.shieldDrones().get(0).kill();
            h.assertFalse(boss.shielded(), "both drones down: the shield is gone");
            hit(h, boss, 0.05);
            h.assertTrue(boss.getHealth() < before, "a hit lands again");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The shield and the minion cap: three minions alive leave room for one linked drone; with four it cannot start. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = MECHANICS)
    public static void shieldKeepsTheMinionCap(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack shield = boss.attack("shield_drones");
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 3, boss.summonMinions(3), "three drones called");
            boss.forceAttack(shield, p);
        });
        h.runAfterDelay(START + 1 + shield.impactTick() + 2, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "minions alive: the cap");
            CoreTests.eq(h, 1, boss.shieldDrones().size(), "linked drones: the room left");
            boss.setCooldown(shield, 0);
            boss.shieldDrones().get(0).kill();
            boss.summonMinions(1);
            h.assertFalse(boss.canStart(shield, p), "four minions alive: shield_drones cannot start");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The shield fails by itself after {@link SentinelConstruct#SHIELD_MAX} ticks: the drones stay, unlinked, and fight. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "sentinel_shield_time")
    public static void shieldFailsAfterItsTime(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack shield = boss.attack("shield_drones");
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(START, () -> boss.forceAttack(shield, p));
        int up = START + 1 + shield.impactTick() + 2;
        h.runAfterDelay(up + SentinelConstruct.SHIELD_MAX - 20, () -> h.assertTrue(boss.shielded(), "the shield still holds"));
        h.runAfterDelay(up + SentinelConstruct.SHIELD_MAX + 5, () -> {
            h.assertFalse(boss.shielded(), "the shield has failed");
            CoreTests.eq(h, 2, boss.minionCount(), "its drones are still there");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * self_repair broken: with the poise locked out (a stagger just before), 14 % of its health in damage leaves the repair
     * going, two more points break it off (15 %), and it staggers within the lockout. In a batch of its own: with one
     * player the break is {@link SentinelConstruct#REPAIR_BREAK} of its max health ({@link SentinelConstruct#repairBreakShare()};
     * other tests' players would count for its health).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_repair_break")
    public static void repairBreaksAndStaggers(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack repair = boss.attack("self_repair");
        h.runAfterDelay(START, () -> {
            h.assertTrue(Math.abs(boss.repairBreakShare() - SentinelConstruct.REPAIR_BREAK) < 1e-6,
                    "one player: the break is REPAIR_BREAK of its max health, got " + boss.repairBreakShare());
            boss.setHealth(boss.getMaxHealth() * 0.6f);
            hit(h, boss, 0.07);
            boss.addPoise(CelestialBoss.POISE_SHARE); // poise broken: it staggers on its next AI tick, and the lockout starts
        });
        h.runAfterDelay(START + 3, () -> h.assertTrue(boss.isStaggered(), "staggered by its poise"));
        int at = START + 3 + CelestialBoss.STAGGER_TICKS + 2;
        h.runAfterDelay(at, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            boss.forceAttack(repair, p);
        });
        int active = at + 1 + repair.impactTick() + 5;
        h.runAfterDelay(active, () -> {
            hit(h, boss, 0.07);
            hit(h, boss, 0.07);
        });
        h.runAfterDelay(active + 2, () -> {
            CoreTests.eq(h, repair, boss.currentAttack(), "14 % of damage: the repair goes on");
            CoreTests.eq(h, 2L, mendingBeams(boss), "its two mending beams while it mends");
            hit(h, boss, 0.02);
        });
        h.runAfterDelay(active + 4, () -> {
            h.assertTrue(boss.currentAttack() != repair, "15 %: the repair is broken off");
            h.assertTrue(boss.isStaggered(), "and the Construct staggers, within the poise lockout");
            CoreTests.eq(h, 0L, mendingBeams(boss), "mending beams left once it is broken off");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * self_repair broken with 4 players round the Construct: the counterplay counts the same health as the
     * repair, {@link SentinelConstruct#REPAIR_BREAK} of its health without the per-player bonus
     * ({@link SentinelConstruct#repairBreakShare()}), not of its max health. With the poise locked out as above, half a
     * point under that share leaves the repair going and a point more breaks it off (far under REPAIR_BREAK of its max
     * health), and it staggers. In a batch of its own: its players count for its health.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_repair_break_4p")
    public static void repairBreaksAtItsHealthWithoutThePerPlayerBonus(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer[] more = threeMore(h);
        SentinelConstruct boss = construct(h, AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack repair = boss.attack("self_repair");
        float[] cut = {0};
        h.runAfterDelay(START, () -> {
            boss.rescaleNow();
            float base = fourPlayerBase(h, boss);
            cut[0] = boss.repairBreakShare();
            h.assertTrue(Math.abs(cut[0] - SentinelConstruct.REPAIR_BREAK * base) < 1e-5, "the break with 4 players: " + cut[0]
                    + " of its max health, expected REPAIR_BREAK x " + base);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
            hit(h, boss, 0.07);
            boss.addPoise(CelestialBoss.POISE_SHARE); // poise broken: it staggers on its next AI tick, and the lockout starts
        });
        h.runAfterDelay(START + 3, () -> h.assertTrue(boss.isStaggered(), "staggered by its poise"));
        int at = START + 3 + CelestialBoss.STAGGER_TICKS + 2;
        h.runAfterDelay(at, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            boss.forceAttack(repair, p);
        });
        int active = at + 1 + repair.impactTick() + 5;
        h.runAfterDelay(active, () -> {
            // In hits under the 8 % per-hit cap: at +20 % per extra player the break is 0.094 of its max health
            // (0.06 at the old +50 %), more than one hit may take.
            double under = cut[0] - 0.005;
            int hits = (int) Math.ceil(under / 0.075);
            for (int i = 0; i < hits; i++) hit(h, boss, under / hits);
        });
        h.runAfterDelay(active + 2, () -> {
            CoreTests.eq(h, repair, boss.currentAttack(), "half a point under its break (" + cut[0] + "): the repair goes on");
            hit(h, boss, 0.01);
        });
        h.runAfterDelay(active + 4, () -> {
            h.assertTrue(boss.currentAttack() != repair, "half a point over its break (" + cut[0] + " of its max health; REPAIR_BREAK "
                    + SentinelConstruct.REPAIR_BREAK + " of its max health would not be reached): the repair is broken off");
            h.assertTrue(boss.isStaggered(), "and the Construct staggers, within the poise lockout");
            done(h, boss, p, more[0], more[1], more[2]);
            h.succeed();
        });
    }

    /** The minimum fight share that forces the safety net tight: about 0.7 % of its max health a window (740 x 20 ticks). */
    private static final double TIGHT_NET = 20;

    /**
     * self_repair broken by damage the safety net holds back (B1 final review): the break counts it as the poise does
     * (BALANCE.md decisions 5 and 18). With the net forced tight ({@link #TIGHT_NET}) and its window spent by the hit that
     * breaks the poise, the repair's hits are held back almost whole, yet 14 % leaves the repair going and two more points
     * break it off, as in {@link #repairBreaksAndStaggers}. In a batch of its own: with one player the break is
     * {@link SentinelConstruct#REPAIR_BREAK} of its max health (other tests' players would count for its health).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_repair_net")
    public static void repairBreaksOnWhatTheNetHoldsBack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = construct(h, AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack repair = boss.attack("self_repair");
        double[] heldBefore = {0};
        h.runAfterDelay(START, () -> {
            boss.retune(BossTuning.forPreset(Preset.STANDARD).withGearScaling(0).withMinFightShare(TIGHT_NET));
            h.assertTrue(boss.paceWindowShare() < 0.01, "the net is tight: " + boss.paceWindowShare() + " of its max health a window");
            h.assertTrue(Math.abs(boss.repairBreakShare() - SentinelConstruct.REPAIR_BREAK) < 1e-6,
                    "one player: the break is REPAIR_BREAK of its max health, got " + boss.repairBreakShare());
            boss.setHealth(boss.getMaxHealth() * 0.6f);
            hit(h, boss, 0.07); // spends the net's window
            boss.addPoise(CelestialBoss.POISE_SHARE); // poise broken: it staggers on its next AI tick, and the lockout starts
        });
        h.runAfterDelay(START + 3, () -> h.assertTrue(boss.isStaggered(), "staggered by its poise"));
        int at = START + 3 + CelestialBoss.STAGGER_TICKS + 2;
        h.runAfterDelay(at, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            boss.forceAttack(repair, p);
        });
        int active = at + 1 + repair.impactTick() + 5;
        h.runAfterDelay(active, () -> {
            heldBefore[0] = boss.netHeld();
            hit(h, boss, 0.07);
            hit(h, boss, 0.07);
        });
        h.runAfterDelay(active + 2, () -> {
            CoreTests.eq(h, repair, boss.currentAttack(), "14 % of damage, held back by the net: the repair goes on");
            hit(h, boss, 0.02);
        });
        h.runAfterDelay(active + 4, () -> {
            double held = boss.netHeld() - heldBefore[0];
            h.assertTrue(held > 0.15, "the net held back nearly all of the 16 % of damage: " + held);
            h.assertTrue(boss.currentAttack() != repair, "16 %, held back by the net: the repair is broken off");
            h.assertTrue(boss.isStaggered(), "and the Construct staggers, within the poise lockout");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ intro and death effects

    /**
     * The intro comes online on the clip's beat ({@link SentinelConstruct#INTRO_ONLINE}, shown {@code clipLag} ticks behind
     * the scene, INTRO always at speed 1): the ring of light round its feet (an Fx 2.0 ring of light) starts on exactly
     * that INTRO tick and on no other, in the full intro and in the veterans' short one. Each in a batch of its own: no other
     * test's effects near the player, and for the veterans every player around must have defeated the Construct.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "sentinel_intro")
    public static void introComesOnlineInTheFullIntro(GameTestHelper h) {
        introComesOnline(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "sentinel_intro_veteran")
    public static void introComesOnlineInTheVeteransIntro(GameTestHelper h) {
        introComesOnline(h, true);
    }

    private static void introComesOnline(GameTestHelper h, boolean veteran) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(AT));
        Map<ServerPlayer, Progress> before = new HashMap<>();
        if (veteran) {
            // Every player within the scene's reach (other tests' players too) a veteran until the boss has decided.
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct");
            for (ServerPlayer other : h.getLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(80))) {
                Progress old = Progress.get(other);
                before.put(other, old);
                List<ResourceLocation> kills = new ArrayList<>(old.kills());
                if (!kills.contains(id)) kills.add(id);
                other.setData(Progress.TYPE, new Progress(kills));
            }
        }
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), AT); // no IntroDone: its first AI tick starts the intro
        BossClock clock = BossClock.of(h, boss);
        long[] start = {-1};
        Map<Integer, Integer> rings = new HashMap<>(); // INTRO tick -> rings of light started
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        double[] ring = {0, 0};
        h.onEachTick(() -> {
            if (start[0] < 0 && boss.scene() == BossScene.INTRO) start[0] = boss.sceneStart();
            for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
                if (f.spec().kind() != com.celestialascent.core.Fx2.Kind.POOL || f.spec().material() != com.celestialascent.core.Fx2.Material.LIGHT
                        || !seen.add(f.id())) continue;
                ring[0] = f.spec().width();
                ring[1] = f.spec().inner();
                // A scheduled effect runs at the end of the server tick, after the tests' look: it shows in the next one.
                if (start[0] >= 0) rings.merge((int) (h.getLevel().getGameTime() - 1 - start[0]), 1, Integer::sum);
            }
        });
        clock.at(3, () -> {
            before.forEach((pl, old) -> {
                if (pl != p) pl.setData(Progress.TYPE, old);
            });
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "its intro");
            CoreTests.eq(h, veteran ? CelestialBoss.INTRO_TICKS_SEEN : CelestialBoss.INTRO_TICKS, boss.sceneLength(), "the intro's length");
        });
        clock.at(CelestialBoss.INTRO_TICKS_SEEN + 4, () -> {
            CoreTests.eq(h, 1 + boss.mainBlendTicks() + SentinelConstruct.INTRO_ONLINE, boss.introOnlineTick(), "the online tick");
            h.assertTrue(boss.introOnlineTick() < CelestialBoss.INTRO_TICKS_SEEN - 10, "online well before the veterans' intro ends");
            CoreTests.eq(h, List.of(boss.introOnlineTick()), new ArrayList<>(rings.keySet()), "INTRO ticks with the ring of light");
            h.assertTrue(ring[1] > 0 && ring[0] > ring[1] && ring[0] > boss.getBbWidth() / 2, "a ring round its feet: " + ring[0] + " / " + ring[1]);
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The death's overload follows the clip in both scene modes: the armour pieces fly on {@link
     * SentinelConstruct#deathOverloadTick()}, in the cinematic 140-tick death on the clip's tick plus the lag, in the
     * plain 80-tick one (the clip at 1.75) well before the Construct is removed. Two tests, the plain one in a batch of
     * its own (the config is global; it is put back as soon as the death has begun, and after the batch).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = MECHANICS)
    public static void deathOverloadFollowsTheClip(GameTestHelper h) {
        deathOverload(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "sentinel_death_plain")
    public static void plainDeathOverloadFollowsTheClip(GameTestHelper h) {
        deathOverload(h, true);
    }

    /** The config before plainDeathOverloadFollowsTheClip changed it, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = "sentinel_death_plain")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    private static void deathOverload(GameTestHelper h, boolean plain) {
        if (plain) {
            scenesBefore = ModConfig.CINEMATIC_SCENES.get();
            ModConfig.CINEMATIC_SCENES.set(false);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        SentinelConstruct boss = construct(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        int[] flewAt = {-1};
        h.onEachTick(() -> {
            if (flewAt[0] < 0 && boss.isDeadOrDying() && !boss.isRemoved()
                    && running(boss, com.celestialascent.core.Fx2.Kind.DEBRIS, com.celestialascent.core.Fx2.Piece.ARMOR) >= 3) {
                flewAt[0] = boss.deathTime;
            }
        });
        h.runAfterDelay(5, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(7, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "dying");
            int length = plain ? CelestialBoss.DEATH_TICKS_PLAIN : CelestialBoss.DEATH_TICKS;
            CoreTests.eq(h, length, boss.sceneLength(), "the death's length");
            double speed = plain ? 1.75 : 1.0;
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + SentinelConstruct.DEATH_OVERLOAD + 1) / speed),
                    boss.deathOverloadTick(), "the overload's tick");
            h.assertTrue(boss.deathOverloadTick() < length - 10, "the overload well before the end: " + boss.deathOverloadTick());
            if (plain) restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(5 + (plain ? CelestialBoss.DEATH_TICKS_PLAIN : CelestialBoss.DEATH_TICKS) + 10, () -> {
            h.assertTrue(boss.isRemoved(), "removed after its death");
            CoreTests.eq(h, boss.deathOverloadTick(), flewAt[0], "the armour flew on the overload's tick");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(16));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ pylons

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "sentinel_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /** Takes away the boss's drones every tick (pylon tests: drones would hurt the players and draw their hits). */
    private static void noDrones(GameTestHelper h, CelestialBoss boss) {
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard();
        });
    }

    /**
     * The pylons: as stage 2 begins four pylons rise around the Construct (three purpur pillars under an end rod, arena
     * edits), all standing by the end of the scene; after it, a player at a pylon's foot is zapped (an arc to it), one far
     * from all of them is not. Once it has died and its death scene is over, every block is as before. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 460, batch = "sentinel_pylons")
    public static void pylonsRiseZapAndGo(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 13.5));
        ServerPlayer far = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        SentinelConstruct boss = construct(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, far);
        AiRuleTests.idle(boss);
        noDrones(h, boss);
        float[] zappedNear = tracker(h, boss, near), zappedFar = tracker(h, boss, far);
        boolean[] arcToNear = {false};
        h.onEachTick(() -> { // the zap is drawn as a violet arc to the one it strikes (Fx 2.0)
            Vec3 chest = near.position().add(0, near.getBbHeight() * 0.6, 0);
            for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
                if (f.spec().kind() == com.celestialascent.core.Fx2.Kind.ARC && f.spec().to().distanceTo(chest) < 0.6) arcToNear[0] = true;
            }
        });
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + SentinelConstruct.PYLON_HEIGHT * SentinelConstruct.PYLON_ROW_DELAY + 4, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "still in its stage change");
            List<BlockPos> blocks = boss.arena().positions(SentinelConstruct.PYLONS);
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT * SentinelConstruct.PYLON_HEIGHT, blocks.size(), "pylon blocks standing");
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, (int) blocks.stream().filter(b -> h.getLevel().getBlockState(b).is(Blocks.END_ROD)).count(),
                    "end rods on top");
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, boss.livePylons().size(), "live pylons");
            CoreTests.eq(h, 0f, zappedNear[0] + zappedFar[0], "no zap in the scene");
        });
        int sceneEnd = START + CelestialBoss.TRANSITION_TICKS + 1;
        h.runAfterDelay(sceneEnd + SentinelConstruct.ZAP_EVERY + 12, () -> {
            h.assertTrue(zappedNear[0] > 0, "the player at a pylon's foot was zapped");
            h.assertTrue(arcToNear[0], "by a violet arc from the pylon's end rod");
            CoreTests.eq(h, 0f, zappedFar[0], "damage to the player far from the pylons");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(sceneEnd + SentinelConstruct.ZAP_EVERY + 17 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(near);
            h.getLevel().getServer().getPlayerList().remove(far);
            h.succeed();
        });
    }

    /**
     * A stage change takes the pylons' warning circles away, and their zaps with them: a player standing at a pylon's foot
     * is not zapped when the warning's time is up (in the scene, which itself deals no damage: the zap skips a warning
     * that was taken away, so it does not depend on the scene outlasting the warning). In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_pylons_warn")
    public static void zapWarningsGoWithAStageChange(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 13.5)); // in a pylon's circle
        SentinelConstruct boss = construct(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noDrones(h, boss);
        float[] zapped = tracker(h, boss, near);
        java.util.function.IntSupplier warnings = () -> (int) zones(h, boss, Telegraph.Shape.CIRCLE, false).stream()
                .filter(z -> Math.abs(z.size() - SentinelConstruct.ZAP_RADIUS) < 0.01).count();
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int warn = 5 + CelestialBoss.TRANSITION_TICKS + 1 + SentinelConstruct.ZAP_EVERY - SentinelConstruct.ZAP_WARN + 8;
        h.runAfterDelay(warn, () -> {
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, warnings.getAsInt(), "warning circles out");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        h.runAfterDelay(warn + 3, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change runs");
            CoreTests.eq(h, 0, warnings.getAsInt(), "warning circles left in its scene");
        });
        h.runAfterDelay(warn + SentinelConstruct.ZAP_WARN + 4, () -> {
            CoreTests.eq(h, 0f, zapped[0], "zap damage at the pylon's foot after its warning was taken away");
            done(h, boss, p, near);
            h.succeed();
        });
    }

    /**
     * A pylon whose end rod was broken no longer zaps; as stage 3 begins it rises again (the rest of its column was still
     * there). Discarded, the Construct gives back every block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_pylons_broken")
    public static void brokenPylonRisesAgain(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        SentinelConstruct boss = construct(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        noDrones(h, boss);
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int stage2 = 5 + CelestialBoss.TRANSITION_TICKS + 3;
        h.runAfterDelay(stage2, () -> {
            BlockPos rod = boss.arena().positions(SentinelConstruct.PYLONS).stream()
                    .filter(b -> h.getLevel().getBlockState(b).is(Blocks.END_ROD)).findFirst().orElseThrow();
            h.getLevel().setBlock(rod, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); // a player breaks it
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT - 1, boss.livePylons().size(), "live pylons after one end rod is broken");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        h.runAfterDelay(stage2 + 3, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, boss.livePylons().size(), "live pylons: the broken one rose again");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once it is gone");
            h.succeed();
        });
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes. The pylons become marked spots (a steady circle each) that zap
     * the same way: a player on one is hurt after the scene. In a batch of its own, since the config is global.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "sentinel_arena_off")
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer near = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 13.5));
        SentinelConstruct boss = construct(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, near);
        AiRuleTests.idle(boss);
        noDrones(h, boss);
        float[] zapped = tracker(h, boss, near);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 3, () -> CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, boss.markedPylons().size(), "marked spots"));
        int sceneEnd = START + CelestialBoss.TRANSITION_TICKS + 1;
        h.runAfterDelay(sceneEnd + SentinelConstruct.ZAP_EVERY - SentinelConstruct.ZAP_WARN + 6, () ->
                h.assertTrue(zones(h, boss, Telegraph.Shape.CIRCLE, true).size() >= SentinelConstruct.PYLON_COUNT, "a steady circle on each spot"));
        h.runAfterDelay(sceneEnd + SentinelConstruct.ZAP_EVERY + 12, () -> {
            h.assertTrue(zapped[0] > 0, "the player on a marked spot was zapped");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, near);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ drones

    /**
     * Its Shield Drones arrive with the stage changes like every boss minion: two at stage 2, then three more at stage 3,
     * of which only two fit under the cap of four. They are not linked (only shield_drones links), and they die with it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_drones")
    public static void dronesArriveUpToTheCapAndDieWithIt(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        SentinelConstruct boss = construct(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(8, () -> {
            CoreTests.eq(h, 2, boss.minionCount(), "drones at stage 2");
            h.assertTrue(boss.minions().stream().allMatch(m -> m instanceof ShieldDrone d && !d.shieldLinked()), "plain Shield Drones");
        });
        int stage3 = 5 + CelestialBoss.TRANSITION_TICKS + 5;
        h.runAfterDelay(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(stage3 + 3, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "drones at stage 3: the cap");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(stage3 + 6, () -> {
            List<ShieldDrone> drones = h.getLevel().getEntitiesOfClass(ShieldDrone.class, boss.getBoundingBox().inflate(48));
            h.assertTrue(drones.stream().allMatch(d -> d.isDeadOrDying() || d.isRemoved()), "every drone died with it");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A Shield Drone flies (no gravity), comes to a survival player once its spawn is over and zaps it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sentinel_drone_combat")
    public static void droneFliesAndZaps(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        SentinelConstruct boss = construct(h, new BlockPos(13, 1, 13), 0);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        boolean[] hit = {false};
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the drone appears");
            m[0] = boss.minions().get(0);
            Vec3 at = h.absoluteVec(new Vec3(4.5, 3.5, 8.5));
            m[0].moveTo(at.x, at.y, at.z, 180, 0);
            m[0].setTarget(p);
            h.assertTrue(m[0].isNoGravity(), "it flies");
        });
        h.onEachTick(() -> {
            if (m[0] == null || hit[0]) return;
            DamageSource src = p.getLastDamageSource();
            if (p.getHealth() < p.getMaxHealth() && src != null && src.getEntity() == m[0]) hit[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(hit[0], "the drone zapped the player");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }

    // ------------------------------------------------------------------ AI rules, hiding and a real fight

    /**
     * The ranged rule: arrows from 16 blocks away bring the charge, its gap closer (stage 2), not the ward. The arrows come
     * before the Construct's own first pick (its global cooldown, 40 ticks), so the charge is the rule's answer.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void rangedCheeseBringsTheCharge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        SentinelConstruct boss = construct(h, new BlockPos(13, 1, 13), 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("charge"), 0);
        boolean[] charged = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("charge")) charged[0] = true;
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
            h.assertTrue(charged[0], "the Construct answered with its charge");
            h.assertFalse(boss.isWarded(), "no ward when the charge could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The flying rule: a flier 8 blocks up is grounded by the Construct's own tracking laser, not by the framework's pulse. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void flierMeetsTheTrackingLaser(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        SentinelConstruct boss = construct(h, AT, 0);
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
            CoreTests.eq(h, List.of("tracking_laser"), used, "the Construct's answer");
            done(h, boss, p);
        });
    }

    /**
     * A target hiding behind a wall: the hiding rule calls the Construct's answer, which burns through the wall (arena
     * edits) instead of teleporting. Discarded, it restores the wall.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void hidingTargetLosesItsCover(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 7; y++) {
                BlockPos at = new BlockPos(7, y, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        SentinelConstruct boss = construct(h, new BlockPos(12, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3[] at = {null};
        h.runAfterDelay(3, () -> {
            at[0] = boss.position();
            h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player");
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.hasLineOfSight(p), "the cover is burnt open");
            h.assertTrue(boss.position().subtract(at[0]).horizontalDistance() < 0.5, "the Construct did not teleport");
            long open = wall.stream().filter(w -> h.getLevel().getBlockState(w).isAir()).count();
            h.assertTrue(open >= 1, "wall blocks opened");
            done(h, boss, p);
            for (BlockPos w : wall) h.assertTrue(h.getLevel().getBlockState(w).is(Blocks.STONE_BRICKS), "the wall is back at " + w);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * A real fight on the Construct's own AI through all three stages (its pylons, shield and drones included), then its
     * death: once the death scene is over, the arena is exactly as before. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "sentinel_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        SentinelConstruct boss = construct(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), p.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the Construct survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(boss.arena().count() > 0, "the arena changed during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }
}
