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
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.HealingCrystal;
import com.celestialascent.empire.Riftling;
import com.celestialascent.empire.SentinelConstruct;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ShulkerBullet;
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
 * The Ender Colossus on the 2.0 framework: every attack runs to its end on a real Colossus and lands on a survival
 * player, holding still through its recovery; the combo; the ender beam's zone and cover; the rifts it steps through
 * (behind its target, never over a drop); the grab and the throw toward home; its bullets' gap; the inversion and the
 * well; the rift storm across a reload; the healing crystals, their pillars and their stand-ins without arena edits;
 * the guards and Riftlings of its stage changes; the hiding answer and the AI rules with its own moves; and a real fight
 * whose arena is restored.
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
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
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

    /** shulker_barrage: its homing bullets reach the player (they are slow: the test waits for them). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "colossus_barrage")
    public static void shulkerBarrageRuns(GameTestHelper h) {
        attackRuns(h, "shulker_barrage", 1, MID, false, true, 100, null, null);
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
            h.assertTrue(b.getHealth() / b.getMaxHealth() > before[0] + 0.02f, "the crystals mend it");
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

    /** rift_storm: four rifts open and their bullets reach the player while the Colossus is free again. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "colossus_storm")
    public static void riftStormRuns(GameTestHelper h) {
        int[] rifts = {0};
        attackRuns(h, "rift_storm", 2, MID, false, true, 90, b -> {}, (b, p) -> {
            rifts[0] = b.riftSpots().size();
            CoreTests.eq(h, EnderColossus.RIFTS, rifts[0], "rifts open");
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

    // ------------------------------------------------------------------ the rift storm across a reload

    /**
     * rift_storm's rifts are the Colossus's own record (8 s, more than a chunk unload may keep a delayed task): saved
     * and reloaded, the new Colossus still has them and they still fire at the player. In a batch of its own.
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
            CoreTests.eq(h, EnderColossus.RIFTS, again.riftSpots().size(), "rifts after the reload");
        });
        h.runAfterDelay(START + a.windupTicks() + 4 + 120, () -> {
            h.assertTrue(dealt[0] > 0, "the reloaded rifts' bullets reached the player");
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
     * Healing crystals: each standing crystal mends {@link EnderColossus#CRYSTAL_HEAL} a second; a player breaks one (no
     * blast: the blocks round it stay), it is gone and its pillar sinks; the others go on mending. Discarded, the
     * Colossus gives every block back. In a batch of its own.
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
            float want = 2 * EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL;
            h.assertTrue(Math.abs(mended - want) < 0.011f, "mended in 2 s: " + mended + " (about " + want + ")");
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
            h.assertTrue(boss.getHealth() / boss.getMaxHealth() > share[0] + 0.02f, "the floating crystals mend it");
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
     * Riftlings up to the cap of four. It dies: the Riftlings die with it. In a batch of its own.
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
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "Riftlings at stage 3: the cap");
            CoreTests.eq(h, 5, guards(h, boss).size(), "guards after stage 3 began");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(stage3 + 48, () -> {
            List<Riftling> rs = h.getLevel().getEntitiesOfClass(Riftling.class, boss.getBoundingBox().inflate(48));
            h.assertTrue(rs.stream().allMatch(r -> r.isDeadOrDying() || r.isRemoved()), "every Riftling died with it");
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
}
