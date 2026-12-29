package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.AbyssalStoneBlock;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SpreadingRings;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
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
 * The Void Sovereign on the 2.0 framework: every attack runs to its end on a real Sovereign and lands on a survival
 * player, holding still through its recovery; the combo; the moves that outlive their target; its meteors' gap; the
 * black hole one can walk out of (trap 10's model); the shadow step behind its target (checked again, never over a
 * drop); the snare that grounds a hovering flier; the chains that yank a stray back; the collapse's pits and the
 * abyssal throne's rings (outside in, back inside out, never a drop into a cave nor two deep from a hole, across a
 * reload one ring at a time, and without arena edits); its Void Wraiths (capped, spared, gone with it); the hiding answer, the ranged rule and a real fight whose
 * arena is restored.
 *
 * <p>The Sovereign stands in the test floor (stone at y 1) where it must not move, and on it (y 2) where it must. The
 * floor is one block thick over air, so the tests of crumbling floor lay a second layer under it first
 * ({@link #thickFloor}): the floor crumbles only where the drop is one block. Moves that reach other tests' players
 * (meteors, the pull, the collapse, the chains, the Unmaking, the throne) have batches of their own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidSovereignTests {
    private VoidSovereignTests() {}

    private static final String ATTACKS = "sovereign_attacks", MECHANICS = "sovereign_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the Sovereign stands: in the floor (it cannot walk there), and on it (it can move). */
    private static final BlockPos AT = new BlockPos(8, 1, 12), ON = new BlockPos(8, 2, 12);
    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 5.5), FAR = new Vec3(8.5, 2, 2.5);

    // ------------------------------------------------------------------ helpers

    /** A Void Sovereign in {@code phase} (loaded so, without a stage change), no intro. */
    static VoidSovereign sovereign(GameTestHelper h, BlockPos at, int phase) {
        return sovereign(h, at, phase, new CompoundTag());
    }

    static VoidSovereign sovereign(GameTestHelper h, BlockPos at, int phase, CompoundTag tag) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        VoidSovereign boss = Abyss.VOID_SOVEREIGN.get().create(h.getLevel());
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        boss.moveTo(pos.x, pos.y, pos.z, 180, 0);
        boss.setHome(h.absolutePos(at));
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

    /** The test ticks on which the boss's hits on a player landed (healed back each tick). */
    private static List<Long> hitTicks(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        List<Long> out = new ArrayList<>();
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) out.add(h.getTick());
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

    private static void clearAround(GameTestHelper h, double radius) {
        AABB around = new AABB(h.absolutePos(new BlockPos(8, 2, 8))).inflate(radius);
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
        for (VoidWraith w : h.getLevel().getEntitiesOfClass(VoidWraith.class, around)) w.discard();
    }

    /**
     * Lays stone under the test floor (y 0, the 16x16; block entities left alone), so its floor is two blocks thick and
     * can crumble (the drop is one block). Returns what puts the old blocks back.
     */
    private static Runnable thickFloor(GameTestHelper h) {
        Map<BlockPos, BlockState> old = new HashMap<>();
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                BlockPos p = h.absolutePos(new BlockPos(x, 0, z));
                if (h.getLevel().getBlockEntity(p) != null) continue;
                old.put(p, h.getLevel().getBlockState(p));
                h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), quiet);
            }
        }
        return () -> old.forEach((p, s) -> h.getLevel().setBlock(p, s, quiet));
    }

    /** The floor block (y 1) of a column, relative. */
    private static BlockState floorAt(GameTestHelper h, int x, int z) {
        return h.getLevel().getBlockState(h.absolutePos(new BlockPos(x, 1, z)));
    }

    /** The block states of the floor and the seven layers above it, and a ring of 12 blocks beyond it, by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = -12; x < 28; x++) {
            for (int z = -12; z < 28; z++) {
                for (int y = 0; y <= 8; y++) {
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
            if (now != s && out.size() < 8) out.add(h.relativePos(p) + ": " + s + " -> " + now);
        });
        return out;
    }

    /**
     * NBT for a Sovereign whose abyssal throne began {@code ago} ticks before now, round the ground at {@code centre}
     * (relative), with the rings in {@code crumbled} (bit k: ring k, 0 the outermost) crumbled before: as a reload finds it.
     * It never builds a start before game time 0, which the Sovereign reads as no throne: a test with {@code ago > 0}
     * has {@code setupTicks} of at least {@code ago}, so the game time has reached it when the test begins (the first
     * test of a narrow {@code -PtestOnly} run begins near game time 0), and fails here if it has not.
     */
    static CompoundTag throneTag(GameTestHelper h, BlockPos centre, long ago, int crumbled) {
        long now = h.getLevel().getGameTime();
        h.assertTrue(now >= ago, "a throne begun " + ago + " ticks before game time " + now
                + " would count as none: give the test setupTicks of at least " + ago);
        CompoundTag tag = new CompoundTag();
        tag.putLong("ThroneStart", now - ago);
        tag.put("ThroneCentre", NbtUtils.writeBlockPos(h.absolutePos(centre)));
        tag.putInt("ThroneRings", crumbled);
        return tag;
    }

    /** Rings 0 to 4 (all but the innermost) crumbled before the load. */
    private static final int OUTER_FIVE = 0b11111;

    /**
     * The columns of the test floor (relative x, z), but {@code skip}, whose floor block (y 1) and the block under it (y 0)
     * are both gone: a drop two deep.
     */
    private static List<String> deepCells(GameTestHelper h, BlockPos skip) {
        List<String> out = new ArrayList<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (x == skip.getX() && z == skip.getZ()) continue;
                if (floorAt(h, x, z).isAir() && h.getLevel().getBlockState(h.absolutePos(new BlockPos(x, 0, z))).isAir()) out.add(x + ", " + z);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack on a Sovereign in {@code phase} standing on the floor, its target at {@code playerAt}, after
     * {@code setup}, and runs it to its end: the Sovereign is alive, a damaging attack has hurt the player, and through
     * its whole RECOVERY it held still, kept the attack as its current one and dealt no ultimate damage. {@code after}
     * adds checks {@code extra} ticks after the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, Vec3 playerAt, boolean flying, boolean damages, int extra,
                                   Consumer<VoidSovereign> setup, BiConsumer<VoidSovereign, ServerPlayer> after) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        VoidSovereign boss = sovereign(h, ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the Sovereign has " + id);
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
            h.assertTrue(boss.isAlive(), id + ": the Sovereign survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            clearAround(h, 48);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void voidCleaveRuns(GameTestHelper h) {
        attackRuns(h, "void_cleave", 0, NEAR, false, true, 0, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void abyssalRendRuns(GameTestHelper h) {
        attackRuns(h, "abyssal_rend", 0, MID, false, true, 0, null, null);
    }

    /** shadow_step: it steps out of the shadows next to its far-off target and cleaves it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void shadowStepRuns(GameTestHelper h) {
        attackRuns(h, "shadow_step", 0, FAR, false, true, 0, null, (b, p) ->
                h.assertTrue(b.position().distanceTo(p.position()) < 5, "it stepped out next to its target: " + b.position().distanceTo(p.position())));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void voidSnareRuns(GameTestHelper h) {
        attackRuns(h, "void_snare", 0, new Vec3(8.5, 10, 4.5), true, true, 0, null, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the flier is grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_meteors")
    public static void voidMeteorsRuns(GameTestHelper h) {
        attackRuns(h, "void_meteors", 0, MID, false, true, 0, null, null);
    }

    /** black_hole: it opens on its target (the player stands in its core) and the core hurts. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sovereign_hole")
    public static void blackHoleRuns(GameTestHelper h) {
        attackRuns(h, "black_hole", 0, MID, false, true, 0, null, (b, p) ->
                h.assertTrue(b.holeGround() != null, "the vortex stood on ground"));
    }

    /** wraith_call: its Void Wraiths come out of the dark (stage 2: three), its own, which its attacks spare. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_wraiths_call")
    public static void wraithCallRuns(GameTestHelper h) {
        attackRuns(h, "wraith_call", 1, MID, false, false, 0, null, (b, p) -> {
            List<VoidWraith> w = b.wraiths();
            CoreTests.eq(h, 3, w.size(), "wraiths called in stage 2");
            for (VoidWraith x : w) h.assertTrue(b.isAlly(x) && !b.isEnemy(x), "its own wraith is its ally");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_collapse")
    public static void collapseRuns(GameTestHelper h) {
        attackRuns(h, "collapse", 1, MID, false, true, 0, null, null);
    }

    /** void_chains: chained, the player is taken 12 blocks off after the chains lock: yanked back and hurt. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_chains")
    public static void voidChainsRuns(GameTestHelper h) {
        attackRuns(h, "void_chains", 1, NEAR, false, true, 0, boss -> boss.later(boss.attack("void_chains").impactTick() + 6, () -> {
            for (var e : boss.chained()) e.teleportTo(e.getX(), e.getY(), boss.getZ() - 12);
        }), null);
    }

    /** The Unmaking: it blinks onto its target and blasts; the completed ultimate exhausts it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_unmaking")
    public static void unmakingRuns(GameTestHelper h) {
        attackRuns(h, "unmaking", 2, MID, false, true, 0, null, (b, p) -> h.assertTrue(b.isStaggered(), "the ultimate exhausts it"));
    }

    /** abyssal_throne: the attack ends, the throne runs on round where it stood (its rings come after the attack). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_throne")
    public static void abyssalThroneRuns(GameTestHelper h) {
        attackRuns(h, "abyssal_throne", 2, MID, false, false, 0, null, (b, p) -> {
            h.assertTrue(b.throneRunning(), "the throne runs on after its attack");
            CoreTests.eq(h, b.blockPosition(), b.throneCentre(), "round where it stood");
        });
    }

    /** The moveset, its stages, flags and windows. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = MECHANICS)
    public static void everyAttackIsTested(GameTestHelper h) {
        VoidSovereign boss = Abyss.VOID_SOVEREIGN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("abyssal_rend", "abyssal_throne", "black_hole", "collapse", "shadow_step", "unmaking", "void_chains",
                "void_cleave", "void_meteors", "void_snare", "wraith_call"), ids, "the Void Sovereign's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        for (String id : List.of("void_cleave", "void_meteors", "black_hole", "abyssal_rend", "shadow_step", "void_snare")) {
            h.assertTrue(boss.attack(id).allowedIn(0), id + ": from stage 1");
        }
        for (String id : List.of("wraith_call", "collapse", "void_chains")) {
            h.assertTrue(boss.attack(id).allowedIn(1) && !boss.attack(id).allowedIn(0), id + ": from stage 2");
        }
        for (String id : List.of("unmaking", "abyssal_throne")) {
            h.assertTrue(boss.attack(id).allowedIn(2) && !boss.attack(id).allowedIn(1), id + ": stage 3 only");
        }
        h.assertTrue(boss.attack("shadow_step").isGapCloser(), "shadow_step is the gap closer");
        h.assertTrue(boss.attack("void_snare").isAntiAir(), "void_snare is the anti-air move");
        h.assertTrue(boss.attack("unmaking").isUltimate(), "unmaking is the ultimate");
        List<String> persist = boss.moveset().stream().filter(BossAttack::isPersistent).map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("abyssal_throne", "black_hole", "collapse", "unmaking", "void_chains", "void_meteors"), persist,
                "the attacks that outlive their target");
        CoreTests.eq(h, Abyss.VOID_WRAITH.get(), boss.shownMinion(), "its minion");
        CoreTests.eq(h, null, boss.ownMinionType(), "no boss minions");
        boss.discard();
        h.succeed();
    }

    /** shadow_rend runs its chain in stage 2: shadow_step, void_cleave, abyssal_rend; it hurts. In a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sovereign_combo")
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        VoidSovereign boss = sovereign(h, ON, 1);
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
            boss.forceCombo("shadow_rend", p);
        });
        int length = boss.attack("shadow_step").duration() + boss.attack("void_cleave").duration() + boss.attack("abyssal_rend").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("shadow_step", "void_cleave", "abyssal_rend"), order, "the chain");
            h.assertTrue(dealt[0] > 0, "the combo hurt the player");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("abyssal_rend")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the moves that outlive their target (rule 20)

    /**
     * Forces {@code id} on a pig (no AI) that is killed {@code killAfter} ticks in; the attack runs on to its normal end,
     * and a second (survival) player at {@code playerAt} is still hurt by it when {@code hurts}; {@code after} adds checks.
     */
    private static void outlivesItsTarget(GameTestHelper h, String id, int phase, Vec3 pigAt, Vec3 playerAt, int killAfter, boolean hurts,
                                          Consumer<VoidSovereign> during, BiConsumer<VoidSovereign, ServerPlayer> after) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, playerAt);
        VoidSovereign boss = sovereign(h, ON, phase);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        Pig pig = h.spawn(EntityType.PIG, pigAt);
        pig.setNoAi(true);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a.isPersistent(), id + " persists");
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(pig);
            boss.forceAttack(a, pig);
        });
        h.runAfterDelay(START + killAfter, () -> {
            h.assertTrue(boss.currentAttack() == a, id + " runs when its target dies");
            pig.kill();
        });
        h.runAfterDelay(START + killAfter + 3, () -> {
            h.assertTrue(boss.currentAttack() == a, id + " still runs after its target died");
            if (during != null) during.accept(boss);
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            h.assertTrue(boss.currentAttack() != a, id + " ran to its end");
            if (hurts) h.assertTrue(dealt[0] > 0, id + ": the second player was still hurt");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            clearAround(h, 48);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sovereign_meteors_persist")
    public static void meteorsOutliveTheirTarget(GameTestHelper h) {
        outlivesItsTarget(h, "void_meteors", 0, new Vec3(3.5, 2, 6.5), MID, 14, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_hole_persist")
    public static void blackHoleOutlivesItsTarget(GameTestHelper h) {
        // The player stands in the core, which opens on the pig.
        outlivesItsTarget(h, "black_hole", 0, new Vec3(8.5, 2, 5.5), new Vec3(9.5, 2, 5.5), 20, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sovereign_collapse_persist")
    public static void collapseOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "collapse", 1, new Vec3(3.5, 2, 6.5), MID, 10, true, null, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_chains_persist")
    public static void chainsOutliveTheirTarget(GameTestHelper h) {
        // The pig dies once the chains have locked; the player, still chained, is taken 12 blocks off: yanked back, hurt.
        outlivesItsTarget(h, "void_chains", 1, new Vec3(5.5, 2, 9.5), NEAR, 20, true, boss -> {
            CoreTests.eq(h, 1, boss.chained().size(), "the player is still chained");
            for (var e : boss.chained()) e.teleportTo(e.getX(), e.getY(), boss.getZ() - 12);
        }, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_unmaking_persist")
    public static void unmakingOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "unmaking", 2, new Vec3(3.5, 2, 4.5), MID, 22, true, null, (b, p) ->
                h.assertTrue(b.isStaggered(), "the completed ultimate exhausts it"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_throne_persist")
    public static void throneOutlivesItsTarget(GameTestHelper h) {
        outlivesItsTarget(h, "abyssal_throne", 2, new Vec3(3.5, 2, 6.5), MID, 10, false, null, (b, p) ->
                h.assertTrue(b.throneRunning(), "the throne began although its target died in the windup"));
    }

    // ------------------------------------------------------------------ the Unmaking's budget (B1, rule R2)

    /** Within this of a player's feet an Unmaking circle may be aimed at it: the farthest a blink's spot lies, and a margin. */
    private static final double BLINK_REACH = 3.01;
    /** A test player whose velocity is longer than this was thrown (a blast's push lifts 0.45; a body's nudge is far less). */
    private static final double THROWN = 0.3;

    /** A survival player with 1000 health: a blast (22) takes more than a test player's 20. */
    private static ServerPlayer sturdyPlayer(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    /**
     * A Sovereign in stage 3 standing on the floor, its target {@code p}, starting nothing on its own, at legacy tuning:
     * no gear scaling, so a blast deals its base damage times the plain damage factor (a 1000-health player's defense
     * would raise it through the gear scaling).
     */
    private static VoidSovereign unmaker(GameTestHelper h, ServerPlayer p) {
        VoidSovereign boss = sovereign(h, ON, 2);
        boss.setNoAi(true);
        boss.retune(com.celestialascent.boss.difficulty.BossTuning.legacy());
        target(h, boss, p);
        AiRuleTests.idle(boss);
        return boss;
    }

    /** What one player went through: the boss's hits on it as {tick, damage}, and the ticks it was {@link #THROWN}. */
    private record Blasted(List<float[]> hits, List<Long> thrown) {}

    /**
     * Each tick, for each player: the boss's hits on it and whether it was thrown, then healed back and still again (test
     * players have no physics: a push or a knockback only sets a velocity, which nothing else changes).
     */
    private static Map<ServerPlayer, Blasted> blasted(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        Map<ServerPlayer, Blasted> out = new HashMap<>();
        for (ServerPlayer p : players) out.put(p, new Blasted(new ArrayList<>(), new ArrayList<>()));
        h.onEachTick(() -> {
            for (ServerPlayer p : players) {
                Blasted b = out.get(p);
                float lost = p.getMaxHealth() - p.getHealth();
                DamageSource src = p.getLastDamageSource();
                if (lost > 0 && src != null && src.getEntity() == boss) b.hits().add(new float[]{h.getTick(), lost});
                if (p.getDeltaMovement().length() > THROWN) b.thrown().add(h.getTick());
                p.setHealth(p.getMaxHealth());
                p.setDeltaMovement(Vec3.ZERO);
            }
        });
        return out;
    }

    /** The Unmaking's circles as they first show, in order: {tick, x, z} (absolute). */
    private static List<double[]> unmakingCircles(GameTestHelper h) {
        List<double[]> out = new ArrayList<>();
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        AABB around = new AABB(h.absolutePos(new BlockPos(8, 2, 8))).inflate(40);
        h.onEachTick(() -> {
            for (WarningZone z : h.getLevel().getEntitiesOfClass(WarningZone.class, around,
                    z -> z.shape() == com.celestialascent.boss.Telegraph.Shape.CIRCLE && Math.abs(z.size() - VoidSovereign.UNMAKING_RADIUS) < 0.01)) {
                if (seen.add(z.getUUID())) out.add(new double[]{h.getTick(), z.getX(), z.getZ()});
            }
        });
        return out;
    }

    /** The ticks of the circles that showed from {@code from} up to before {@code to} within {@link #BLINK_REACH} of {@code p}. */
    private static List<Long> aimedAt(List<double[]> circles, ServerPlayer p, long from, long to) {
        List<Long> out = new ArrayList<>();
        for (double[] c : circles) {
            if (c[0] >= from && c[0] < to && Math.hypot(c[1] - p.getX(), c[2] - p.getZ()) <= BLINK_REACH) out.add((long) c[0]);
        }
        return out;
    }

    private static List<Long> circleTicks(List<double[]> circles, long from, long to) {
        List<Long> out = new ArrayList<>();
        for (double[] c : circles) if (c[0] >= from && c[0] < to) out.add((long) c[0]);
        return out;
    }

    private static List<float[]> hitsFrom(List<float[]> hits, long from) {
        return hits.stream().filter(x -> x[0] >= from).toList();
    }

    private static String describe(List<float[]> hits) {
        return hits.stream().map(a -> (int) a[0] + ":" + a[1]).toList().toString();
    }

    /** The hits after tick {@code after}, described. */
    private static List<String> describeAfter(List<float[]> hits, long after) {
        return hits.stream().filter(x -> x[0] > after).map(x -> (int) x[0] + ":" + x[1]).toList();
    }

    /**
     * One cast on a player standing still: {@code count} whole blasts ({@code full}), {@code every} ticks apart, the first
     * on its first circle's blast; as many circles aimed at it ({@code circles}: the ticks they showed), as far apart.
     */
    private static void blastsHeld(GameTestHelper h, String who, List<float[]> hits, List<Long> circles, int count, int every, float full) {
        CoreTests.eq(h, count, hits.size(), "blasts that hit (" + who + "): " + describe(hits));
        for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - full) < 0.01, "whole blasts of " + full + " (" + who + "): " + describe(hits));
        for (int k = 1; k < hits.size(); k++) CoreTests.eq(h, (float) every, hits.get(k)[0] - hits.get(k - 1)[0], "blasts " + every + " ticks apart (" + who + "): " + describe(hits));
        CoreTests.eq(h, count, circles.size(), "circles aimed at it (" + who + "): " + circles);
        for (int k = 1; k < circles.size(); k++) CoreTests.eq(h, (long) every, circles.get(k) - circles.get(k - 1), "circles " + every + " ticks apart (" + who + "): " + circles);
        if (!hits.isEmpty() && !circles.isEmpty()) {
            float off = hits.get(0)[0] - circles.get(0) - VoidSovereign.UNMAKING_BLAST;
            h.assertTrue(Math.abs(off) <= 1, "the first blast is its first circle's (" + who + "): " + describe(hits) + " " + circles);
        }
    }

    /**
     * B1, rule R2 for an ultimate: one Unmaking hurts a lone player who stands still exactly
     * {@link VoidSovereign#UNMAKING_HITS} times, with whole blasts a blink apart, and shows only that many circles: no
     * blink is aimed at a player it can no longer hurt, so the blinks after its budget do not come. Cast again right after,
     * it counts afresh and does the same.
     *
     * <p>In that second cast a creature at its budget inside another's circle is passed over. A second player, half a block
     * from the first and creative until then (no enemy), turns survival as soon as the first has taken its budget; the next
     * blink then comes, aimed at the second, and its circle takes in the first. The first takes no hit and is not even
     * asked to take one: {@code hurt} never runs on it (vanilla's {@code Player.hurt} zeroes {@code noActionTime}, and
     * nothing counts it up for a test player, so a value set after its last hit survives). Its blast still throws the
     * first out (a push's lift). The second takes whole blasts. In a batch of its own: the Unmaking aims at every player
     * within 40 blocks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 340, batch = "sovereign_unmaking_budget")
    public static void unmakingHurtsALonePlayerAtMostItsBudget(GameTestHelper h) {
        int blinks = VoidSovereign.UNMAKING_BLINKS, budget = VoidSovereign.UNMAKING_HITS;
        h.assertTrue(budget >= 1 && budget < blinks, "the budget binds for a lone player: " + budget + " of " + blinks + " blinks");
        ServerPlayer p = sturdyPlayer(h, MID);
        ServerPlayer q = sturdyPlayer(h, MID.add(0.5, 0, 0));
        q.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        VoidSovereign boss = unmaker(h, p);
        Map<ServerPlayer, Blasted> got = blasted(h, boss, p, q);
        List<double[]> circles = unmakingCircles(h);
        BossAttack a = boss.attack("unmaking");
        int cast = a.duration() + 4, probe = 12_345;
        long second = START + cast;
        long[] joined = {-1};
        h.onEachTick(() -> { // on the first player's last hit of the second cast or the tick after: before the next blink
            if (h.getTick() < second || joined[0] >= 0 || hitsFrom(got.get(p).hits(), second).size() < budget) return;
            joined[0] = h.getTick();
            p.setNoActionTime(probe);
            q.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(second, () -> {
            float full = (float) (VoidSovereign.UNMAKING_DAMAGE * boss.damageFactor());
            blastsHeld(h, "the first cast", got.get(p).hits(), aimedAt(circles, p, START, second), budget, VoidSovereign.UNMAKING_EVERY, full);
            CoreTests.eq(h, budget, circleTicks(circles, START, second).size(), "circles in the first cast: none after its budget");
            CoreTests.eq(h, List.of(), got.get(q).hits(), "the creative player, never hit");
            boss.forceAttack(a, p); // a new cast, a new count
        });
        h.runAfterDelay(second + cast, () -> {
            float full = (float) (VoidSovereign.UNMAKING_DAMAGE * boss.damageFactor());
            h.assertTrue(joined[0] >= 0, "the first player took its budget in the second cast: " + describe(hitsFrom(got.get(p).hits(), second)));
            long at = joined[0];
            blastsHeld(h, "the second cast", hitsFrom(got.get(p).hits(), second), aimedAt(circles, p, second, at), budget, VoidSovereign.UNMAKING_EVERY, full);
            // after that, the blinks left go to the second player, up to its own budget
            int late = Math.min(blinks - budget, budget);
            List<float[]> theirs = got.get(q).hits();
            blastsHeld(h, "the second player", theirs, aimedAt(circles, q, at, Long.MAX_VALUE), late, VoidSovereign.UNMAKING_EVERY, full);
            CoreTests.eq(h, budget + late, circleTicks(circles, second, Long.MAX_VALUE).size(), "circles in the second cast");
            CoreTests.eq(h, List.of(), describeAfter(got.get(p).hits(), at), "the first player's hits after its budget");
            CoreTests.eq(h, probe, p.getNoActionTime(), "the first player, passed over: hurt never ran on it");
            for (float[] hit : theirs) {
                long blast = (long) hit[0];
                h.assertTrue(got.get(p).thrown().stream().anyMatch(t -> Math.abs(t - blast) <= 1),
                        "the blast at " + blast + " still threw the first player out: thrown at " + got.get(p).thrown());
            }
            done(h, boss, p, q);
            clearAround(h, 48);
            h.succeed();
        });
    }

    /**
     * B1: the Unmaking's budget is each creature's own, and only blasts that landed count. Two players standing still 10
     * blocks apart (no circle takes in both: a blink's spot lies at most 3 from its player and its circle reaches 5 round
     * it) share its blinks in turn, its target first: each takes whole blasts two blinks apart, as many as it is aimed at,
     * and all the blinks come. Cast again with the second player creative (no enemy) and the first refusing the first blast
     * (invulnerable until it is past): that blast is no hit, so the first player is aimed at once more than it would be
     * otherwise and takes its budget from the blinks after. In a batch of its own: the Unmaking aims at every player
     * within 40 blocks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 340, batch = "sovereign_unmaking_pair")
    public static void unmakingCountsEachCreaturesLandedBlasts(GameTestHelper h) {
        int blinks = VoidSovereign.UNMAKING_BLINKS, budget = VoidSovereign.UNMAKING_HITS, every = VoidSovereign.UNMAKING_EVERY;
        h.assertTrue(blinks % 2 == 0 && blinks / 2 <= budget, "two players each take half the blinks within the budget: " + blinks + ", " + budget);
        Vec3 west = new Vec3(3.5, 2, 6.5), east = new Vec3(13.5, 2, 6.5);
        h.assertTrue(west.distanceTo(east) > BLINK_REACH + VoidSovereign.UNMAKING_RADIUS, "no circle takes in both players");
        ServerPlayer p = sturdyPlayer(h, west);
        ServerPlayer q = sturdyPlayer(h, east);
        VoidSovereign boss = unmaker(h, p);
        Map<ServerPlayer, Blasted> got = blasted(h, boss, p, q);
        List<double[]> circles = unmakingCircles(h);
        BossAttack a = boss.attack("unmaking");
        int cast = a.duration() + 4;
        long second = START + cast;
        boolean[] refused = {false};
        h.onEachTick(() -> { // the first player refuses the second cast's first blast, and only that one
            if (refused[0] || h.getTick() < second) return;
            List<Long> shown = circleTicks(circles, second, Long.MAX_VALUE);
            if (shown.isEmpty() || h.getTick() < shown.get(0) + VoidSovereign.UNMAKING_BLAST + 2) return;
            refused[0] = true;
            p.setInvulnerable(false);
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(second, () -> {
            float full = (float) (VoidSovereign.UNMAKING_DAMAGE * boss.damageFactor());
            List<Long> mine = aimedAt(circles, p, START, second), theirs = aimedAt(circles, q, START, second);
            blastsHeld(h, "the first player", got.get(p).hits(), mine, blinks / 2, 2 * every, full);
            blastsHeld(h, "the second player", got.get(q).hits(), theirs, blinks / 2, 2 * every, full);
            CoreTests.eq(h, blinks, circleTicks(circles, START, second).size(), "all the blinks came");
            if (!mine.isEmpty() && !theirs.isEmpty()) CoreTests.eq(h, (long) every, theirs.get(0) - mine.get(0), "in turn, its target first: " + mine + " " + theirs);
            q.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            p.setInvulnerable(true);
            boss.forceAttack(a, p); // a new cast, a new count
        });
        h.runAfterDelay(second + cast, () -> {
            float full = (float) (VoidSovereign.UNMAKING_DAMAGE * boss.damageFactor());
            h.assertTrue(refused[0], "the first blast of the second cast was refused");
            List<Long> mine = aimedAt(circles, p, second, Long.MAX_VALUE);
            List<float[]> hits = hitsFrom(got.get(p).hits(), second);
            int landed = Math.min(blinks - 1, budget);
            CoreTests.eq(h, Math.min(blinks, budget + 1), mine.size(), "circles aimed at it: the refused blast is no hit: " + mine);
            CoreTests.eq(h, landed, hits.size(), "blasts that hit after the refused one: " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - full) < 0.01, "whole blasts: " + describe(hits));
            if (mine.size() > 1 && !hits.isEmpty()) {
                h.assertTrue(Math.abs(hits.get(0)[0] - mine.get(1) - VoidSovereign.UNMAKING_BLAST) <= 1, "the first hit is the second circle's: " + describe(hits) + " " + mine);
            }
            done(h, boss, p, q);
            clearAround(h, 48);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ its damage over time (B1, rule R3)

    /**
     * The damage-over-time tests' throne begins on the load, rings 0 to 3 already marked crumbled (ring 3 lies 10 to 12
     * blocks from its middle), so its band stands over ring 3 from the Sovereign's first tick on, however late that comes,
     * and pulses from {@code THRONE_WARN + THRONE_PULSE} (60) ticks on. It begins on the load, not before: early in a test
     * run the game time is small, and a throne begun before game time 0 counts as none. Ring 3 comes back
     * {@link #RING3_OUT} ticks after the load.
     */
    private static final long RING3_OUT = VoidSovereign.THRONE_WARN + (VoidSovereign.THRONE_RINGS - 1L) * VoidSovereign.THRONE_STEP
            + VoidSovereign.THRONE_HOLD + (VoidSovereign.THRONE_RINGS - 1L - 3) * VoidSovereign.THRONE_RESTORE_EVERY;
    /** Where the band's player stands: the floor's corner, 11.3 blocks from the throne's middle (8.5, 8.5): ring 3. */
    private static final Vec3 CORNER = new Vec3(0.5, 2, 0.5);

    /**
     * A Sovereign in stage 3 in the floor (it cannot walk), its target {@code p}, starting nothing on its own, with a
     * throne round (8, 8) begun on the load, rings 0 to 3 crumbled ({@link #RING3_OUT}). The floor is one block
     * thick over air, so no ring crumbles a block; the band's zone stands over them all the same.
     */
    private static VoidSovereign throned(GameTestHelper h, ServerPlayer p) {
        VoidSovereign boss = sovereign(h, AT, 2, throneTag(h, new BlockPos(8, 1, 8), 0, 0b1111));
        target(h, boss, p);
        AiRuleTests.idle(boss);
        return boss;
    }

    private static List<float[]> hitsIn(List<float[]> hits, long from, long to) {
        return hits.stream().filter(x -> x[0] >= from && x[0] < to).toList();
    }

    /** Whether {@code p} stands in the black hole's core (it opened on the ground under its target). */
    private static boolean inCore(VoidSovereign boss, ServerPlayer p) {
        Vec3 g = boss.holeGround();
        return g != null && Math.hypot(g.x - p.getX(), g.z - p.getZ()) < VoidSovereign.HOLE_CORE;
    }

    /**
     * B1, rule R3: a player standing in the black hole's core is hurt at most once every {@link VoidSovereign#DOT_GATE}
     * ticks. The core pulses every {@link VoidSovereign#HOLE_EVERY} ticks (vanilla's damage immunity, 10 ticks, would let
     * every one through); the gate lets in its pulses at least a gate after the last that hurt: three whole pulses over
     * its 60 active ticks (0, 24 and 48). In a batch of its own: the core opens on the player.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sovereign_dot_core")
    public static void blackHoleCoreHurtsOnceAGate(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = sovereign(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<float[]> hits = blasted(h, boss, p).get(p).hits();
        BossAttack a = boss.attack("black_hole");
        List<Integer> expect = new ArrayList<>(); // its pulses that may hurt, from its impact
        for (int k = 0; k < a.activeTicks(); k += VoidSovereign.HOLE_EVERY) {
            if (expect.isEmpty() || k - expect.get(expect.size() - 1) >= VoidSovereign.DOT_GATE) expect.add(k);
        }
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            float full = (float) (VoidSovereign.HOLE_DAMAGE * boss.damageFactor());
            h.assertTrue(inCore(boss, p), "the player stood in the core: " + boss.holeGround());
            CoreTests.eq(h, expect.size(), hits.size(), "pulses that hurt (the gate lets in " + expect + "): " + describe(hits));
            for (float[] hit : hits) h.assertTrue(Math.abs(hit[1] - full) < 0.01, "whole pulses of " + full + ": " + describe(hits));
            for (int k = 1; k < hits.size() && k < expect.size(); k++) {
                CoreTests.eq(h, (float) (expect.get(k) - expect.get(k - 1)), hits.get(k)[0] - hits.get(k - 1)[0], "pulses " + expect + ": " + describe(hits));
            }
            done(h, boss, p);
            clearAround(h, 48);
            h.succeed();
        });
    }

    /**
     * B1, rule R3: a player standing in the throne's band and in the black hole's core at once is hurt by its damage over
     * time once every {@link VoidSovereign#DOT_GATE} ticks, not twice: every hit a gate or more after the last, each a
     * whole pulse. (Without the gate, the core's pulses would land between the band's: vanilla's damage immunity swallows
     * only hits less than 10 ticks apart.) The band and the core are both 8, so the test asks that the player stood in
     * both, and times the hits. In a batch of its own: the core opens on the player.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_dot_both")
    public static void throneBandAndCoreHurtOnceAGate(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, CORNER);
        VoidSovereign boss = throned(h, p);
        List<float[]> hits = blasted(h, boss, p).get(p).hits();
        BossAttack a = boss.attack("black_hole");
        int end = START + a.duration() + 30;
        h.assertTrue(end < RING3_OUT, "the band takes in the corner until " + RING3_OUT + ", past " + end);
        boolean[] both = {false};
        h.onEachTick(() -> {
            Telegraph band = boss.throneZone();
            if (boss.currentAttack() == a && boss.currentWindow() == BossAttack.Window.ACTIVE && inCore(boss, p) && band != null && band.contains(p.position())) both[0] = true;
        });
        h.runAfterDelay(START, () -> {
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(end, () -> {
            float full = (float) (VoidSovereign.HOLE_DAMAGE * boss.damageFactor());
            CoreTests.eq(h, VoidSovereign.HOLE_DAMAGE, VoidSovereign.THRONE_DAMAGE, "the band's pulse and the core's");
            h.assertTrue(both[0], "the player stood in the band and the core together");
            List<float[]> seen = hitsIn(hits, START, end);
            h.assertTrue(seen.size() >= 3, "its damage over time kept hurting: " + describe(seen));
            for (float[] hit : seen) h.assertTrue(Math.abs(hit[1] - full) < 0.01, "whole pulses of " + full + ": " + describe(seen));
            for (int k = 1; k < seen.size(); k++) {
                h.assertTrue(seen.get(k)[0] - seen.get(k - 1)[0] >= VoidSovereign.DOT_GATE, "one pulse a gate, not two: " + describe(seen));
            }
            done(h, boss, p);
            clearAround(h, 48);
            h.succeed();
        });
    }

    /**
     * B1, rule R3: the throne's band alone hurts as before, a whole pulse every {@link VoidSovereign#THRONE_PULSE} ticks
     * (the gate lets each one in). In a batch of its own: the band takes in every player round the throne.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_dot_band")
    public static void throneBandAloneHurtsEveryPulse(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, CORNER);
        VoidSovereign boss = throned(h, p);
        List<float[]> hits = blasted(h, boss, p).get(p).hits();
        int pulses = 5, end = START + pulses * VoidSovereign.THRONE_PULSE;
        h.assertTrue(end < RING3_OUT, "the band takes in the corner until " + RING3_OUT + ", past " + end);
        long[] out = {-1};
        h.onEachTick(() -> {
            Telegraph band = boss.throneZone();
            if (out[0] < 0 && h.getTick() >= START && h.getTick() < end && (band == null || !band.contains(p.position()))) out[0] = h.getTick();
        });
        h.runAfterDelay(end + 1, () -> {
            float full = (float) (VoidSovereign.THRONE_DAMAGE * boss.damageFactor());
            h.assertTrue(out[0] < 0, "the player stood in the band throughout, not at " + out[0] + ": " + boss.throneZone());
            List<float[]> seen = hitsIn(hits, START, end);
            CoreTests.eq(h, pulses, seen.size(), "pulses that hurt in " + (end - START) + " ticks: " + describe(seen));
            for (float[] hit : seen) h.assertTrue(Math.abs(hit[1] - full) < 0.01, "whole pulses of " + full + ": " + describe(seen));
            for (int k = 1; k < seen.size(); k++) {
                CoreTests.eq(h, (float) VoidSovereign.THRONE_PULSE, seen.get(k)[0] - seen.get(k - 1)[0], "a pulse every THRONE_PULSE ticks: " + describe(seen));
            }
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ meteors and the black hole

    /**
     * Its meteors land on a lone player standing still at most once every {@link VoidSovereign#METEOR_GAP} ticks: each
     * one that lands lands in full (damage immunity takes none), and several land. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sovereign_meteors_gap")
    public static void meteorsLandAtMostOneEveryGap(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = sovereign(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        List<Long> hits = hitTicks(h, boss, p);
        BossAttack a = boss.attack("void_meteors");
        h.runAfterDelay(START, () -> {
            hits.clear();
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 4, () -> {
            h.assertTrue(hits.size() >= 2, "several meteors landed: " + hits);
            h.assertTrue(hits.size() <= 4, "at most every second one of seven (6 ticks apart): " + hits);
            for (int k = 1; k < hits.size(); k++) {
                h.assertTrue(hits.get(k) - hits.get(k - 1) >= VoidSovereign.METEOR_GAP, "meteor hits at least 12 ticks apart: " + hits);
            }
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Per-tick horizontal drag on land (block friction 0.6 times 0.91): the server works a player's velocity out from a
     * push and this drag alone (trap 10).
     */
    private static final double LAND_DRAG = 0.546;
    /**
     * A walking player's own push per tick on land: speed 0.1 times the forward input 0.98. Test players have no physics:
     * to be confirmed by hand in a real client.
     */
    private static final double WALK_PUSH = 0.098;

    /**
     * black_hole's pull, modelled as trap 10 says ({@link PullMedia}): each tick the server's velocity for a player is its
     * pull plus the velocity before, times its medium's drag, and it replaces the player's own; the player adds one tick
     * of its own push there. On land a player walking out from 3.5 blocks off its middle never reaches its core and gets
     * away; one standing still 3.5 blocks off is drawn into the core and hurt; the settled velocity is below a walker's
     * push. Away from land the pull is {@code SafePush.walkablePull} of it, per victim: a player walking out on packed
     * ice, and one in the air (a sprint-jump's flight, held), also 3.5 blocks off, are never drawn closer (the land pull
     * as it was, 0.06 a tick 3.5 blocks out, settles at 0.51 on ice and 0.62 in the air, against their own 0.023 and 0.020); a pig in a pool of
     * water settles below a swimmer's push. In a batch of its own (the pull reaches 14 blocks). To be confirmed by hand.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sovereign_hole_escape")
    public static void blackHoleCanBeWalkedOut(GameTestHelper h) {
        PullMedia media = new PullMedia(h);
        PullMedia.Walker walker = media.landWalker(new Vec3(5.0, 2, 6.5), WALK_PUSH);   // 3.5 blocks west of the pig
        PullMedia.Walker stander = media.landWalker(new Vec3(12.0, 2, 6.5), 0);         // 3.5 blocks east of it
        PullMedia.Walker onIce = media.iceWalker(new Vec3(8.5, 2, 3.0), 7, 9, 0, 4);    // 3.5 north of it, on packed ice
        PullMedia.Walker inAir = media.airWalker(new Vec3(8.5, 3, 10.0));               // 3.5 south of it, a jump up
        Pig swimmer = media.waterPig(3, 12);                                              // 7.8 off it, in a pool
        VoidSovereign boss = sovereign(h, AT, 0);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        Pig pig = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 6.5));
        pig.setNoAi(true);
        pig.setInvulnerable(true);
        float[] hitWalker = tracker(h, boss, walker.p), hitStander = tracker(h, boss, stander.p), hitIce = tracker(h, boss, onIce.p);
        BossAttack a = boss.attack("black_hole");
        double[] settled = {-1}, swum = {-1};
        boolean[] running = {false};
        int[] ticks = {0};
        h.onEachTick(() -> {
            if (!running[0]) return;
            ticks[0]++;
            Vec3 c = boss.holeGround();
            if (c == null) return;
            media.tick(c);
            if (ticks[0] == a.impactTick() + 16) settled[0] = stander.settled;
            if (ticks[0] == a.impactTick() + 30) swum[0] = swimmer.getDeltaMovement().horizontalDistance();
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            for (PullMedia.Walker w : media.walkers) w.p.setDeltaMovement(Vec3.ZERO);
            hitWalker[0] = 0;
            hitStander[0] = 0;
            hitIce[0] = 0;
            boss.setTarget(pig);
            boss.forceAttack(a, pig);
            running[0] = true;
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            h.assertTrue(settled[0] > 0 && settled[0] < WALK_PUSH, "the pull's settled velocity stays below a walker's push: " + settled[0]);
            h.assertTrue(walker.closest > VoidSovereign.HOLE_CORE, "the walker never reached the core: " + walker.closest);
            CoreTests.eq(h, 0f, hitWalker[0], "damage to the walker");
            h.assertTrue(hitStander[0] > 0, "the one standing still was drawn into the core and hurt");
            for (PullMedia.Walker w : List.of(onIce, inAir)) {
                h.assertTrue(w.settled > 0 && w.settled < w.own, w.where + ": the pull settles below its own push " + w.own + ": " + w.settled);
                h.assertTrue(w.closest > 3.4, w.where + ": the walker is never drawn closer than it began (3.5): " + w.closest);
            }
            CoreTests.eq(h, 0f, hitIce[0], "damage to the walker on ice");
            h.assertTrue(swum[0] > 0.005 && swum[0] < PullMedia.WATER_PUSH, "in water: the pig is pulled, below a swimmer's push "
                    + PullMedia.WATER_PUSH + ": " + swum[0]);
            pig.discard();
            AiRuleTests.unpin(boss);
            boss.discard();
            media.cleanUp();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ shadow_step

    /**
     * shadow_step steps out behind its target (opposite where it looks) and cleaves it: the player looks north, toward
     * the Sovereign; it comes out south of the player, its cleave toward the player.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void shadowStepComesOutBehindItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        p.setYRot(180); // looking north (-z)
        p.setYHeadRot(180);
        VoidSovereign boss = sovereign(h, new BlockPos(8, 2, 2), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack("shadow_step");
        Vec3[] spot = {null};
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, p);
            spot[0] = boss.stepSpot();
        });
        int[] blinks = {0};
        h.runAfterDelay(START - 1, () -> blinks[0] = boss.blinkCount());
        h.runAfterDelay(START + 1 + VoidSovereign.STEP_AT + 1, () -> {
            h.assertTrue(spot[0] != null, "a spot was planned");
            h.assertTrue(boss.position().distanceTo(spot[0]) < 0.6, "it stepped out on its spot: " + boss.position() + " for " + spot[0]);
            CoreTests.eq(h, blinks[0] + 1, boss.blinkCount(), "the step was announced as a blink (its clients snap it)");
            h.assertTrue(boss.getZ() > p.getZ() + 1.5, "behind the player (south of it): " + h.relativeVec(boss.position()));
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            h.assertTrue(dealt[0] > 0, "its cleave hurt the player");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** shadow_step checks its spot again as it steps: a block put there after its start makes it give the move up. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void shadowStepGivesUpABlockedSpot(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        VoidSovereign boss = sovereign(h, ON, 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack("shadow_step");
        Vec3[] from = {null};
        List<BlockPos> placed = new ArrayList<>();
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
            from[0] = boss.position();
            Vec3 s = boss.stepSpot();
            BlockPos b = BlockPos.containing(s.x, s.y + 1, s.z);
            for (int y = 0; y < 3; y++) {
                h.getLevel().setBlock(b.above(y), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                placed.add(b.above(y));
            }
        });
        h.runAfterDelay(START + 1 + VoidSovereign.STEP_AT + 2, () -> {
            h.assertTrue(boss.currentAttack() != a, "it gave the move up");
            h.assertTrue(boss.position().distanceTo(from[0]) < 0.5, "it stayed where it was");
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no cleave");
            for (BlockPos b : placed) h.getLevel().setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * shadow_step never steps out over a drop: on a platform 28 blocks over the floor, the player at its edge with the
     * void behind it, the Sovereign comes out on the platform (beside the player), never behind it over the void.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void shadowStepNeverOverADrop(GameTestHelper h) {
        List<BlockPos> platform = new ArrayList<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 6; z < 16; z++) {
                BlockPos at = new BlockPos(x, 29, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                platform.add(at);
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 30, 7.5));
        p.setYRot(0); // looking south, onto the platform: behind it (north) is the void
        p.setYHeadRot(0);
        VoidSovereign boss = sovereign(h, new BlockPos(8, 30, 15), 0);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3[] spot = {null};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack("shadow_step", p);
            spot[0] = boss.stepSpot();
        });
        h.runAfterDelay(START + 3, () -> {
            h.assertTrue(spot[0] != null, "a spot on the platform was found");
            double top = h.absoluteVec(new Vec3(0, 30, 0)).y;
            h.assertTrue(Math.abs(spot[0].y - top) < 0.01, "on the platform: " + h.relativeVec(spot[0]));
            h.assertTrue(h.relativeVec(spot[0]).z > 6, "not over the void behind the player: " + h.relativeVec(spot[0]));
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos b : platform) h.getLevel().setBlock(h.absolutePos(b), Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ fliers (traps 3 and 8)

    /**
     * The flying rule: a player hovering in creative-style flight 8 blocks up is grounded by the Sovereign's own
     * void_snare, not the framework's pulse; a player on the ground right under it is not touched (the snare is a chain
     * to the flier, no zone).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void hoveringFlierMeetsTheVoidSnare(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        ServerPlayer under = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        VoidSovereign boss = sovereign(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] underHit = tracker(h, boss, under);
        List<String> used = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (a != null && (used.isEmpty() || !used.get(used.size() - 1).equals(a.id))) used.add(a.id);
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            CoreTests.eq(h, List.of("void_snare"), used, "the Sovereign's answer");
            CoreTests.eq(h, 0f, underHit[0], "damage to the player under the flier");
            done(h, boss, p, under);
        });
    }

    /** void_chains drags a chained flier down at once as the chains lock: grounded, no longer flying. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_chains_flier", skyAccess = true)
    public static void chainsDragAFlierDown(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 7, 6.5));
        VoidSovereign boss = sovereign(h, ON, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack("void_chains");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 2, () -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the chained flier is grounded");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * void_chains: a chained player more than 8 blocks off is yanked back toward the Sovereign and hurt, at most once
     * every 20 ticks; a chained player who stays within 8 blocks is not hurt. The chains' ring announced the yank, though
     * it strikes outside it: a wearer of three Nebula splitters, every roll forced, never dodges one (no mist). In a batch
     * of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sovereign_chains_yank")
    public static void chainsYankAStrayBack(GameTestHelper h) {
        ServerPlayer stray = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer close = Bosses2Tests.survivalPlayer(h, new Vec3(5.5, 2, 9.5));
        ArmorPowerTests.wearNebula(stray);
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        target(h, boss, stray);
        AiRuleTests.idle(boss);
        List<Long> strayHits = hitTicks(h, boss, stray);
        float[] closeHit = tracker(h, boss, close);
        BossAttack a = boss.attack("void_chains");
        Vec3[] yank = {null};
        h.onEachTick(() -> ArmorPowerTests.forceDodge(stray)); // for the next tick's blow
        int locked = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> {
            strayHits.clear();
            closeHit[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, stray);
        });
        h.runAfterDelay(locked + 2, () -> {
            CoreTests.eq(h, 2, boss.chained().size(), "both chained");
            stray.teleportTo(boss.getX(), stray.getY(), boss.getZ() - 12); // 12 blocks north of it
            stray.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(locked + 3, () -> yank[0] = stray.getDeltaMovement());
        // Kept out there: the next yank only after the gap.
        for (int t = locked + 4; t < locked + 4 + VoidSovereign.CHAIN_GAP + 4; t++) {
            h.runAfterDelay(t, () -> {
                stray.teleportTo(boss.getX(), stray.getY(), boss.getZ() - 12);
                stray.setDeltaMovement(Vec3.ZERO);
            });
        }
        h.runAfterDelay(locked + 4 + VoidSovereign.CHAIN_GAP + 6, () -> {
            h.assertTrue(yank[0] != null && yank[0].z > 0.3, "yanked back toward the Sovereign (south): " + yank[0]);
            h.assertTrue(strayHits.size() >= 2, "hurt by the yanks: " + strayHits);
            for (int k = 1; k < strayHits.size(); k++) {
                h.assertTrue(strayHits.get(k) - strayHits.get(k - 1) >= VoidSovereign.CHAIN_GAP, "yanks at least 20 ticks apart: " + strayHits);
            }
            CoreTests.eq(h, 0f, closeHit[0], "damage to the one who stayed close");
            stray.invulnerableTime = 0;
            ArmorPowerTests.forceDodge(stray);
            h.assertTrue(stray.isInvulnerableTo(boss.damageSources().mobAttack(boss)) && ArmorPowerTests.mists(stray) == 1,
                    "every yank was announced, so none was dodged; a plain blow there is, with the first mist: " + ArmorPowerTests.mists(stray));
            done(h, boss, stray, close);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ crumbling floor: collapse and the throne

    /**
     * The floor crumbles only where the drop is one block and nothing stands on it: a column over solid ground crumbles
     * (and comes back with the edit), one over air (a cave under it) and one with a candle on it do not.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "sovereign_crumble")
    public static void crumbleNeverOpensADrop(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        VoidSovereign boss = sovereign(h, AT, 0);
        boss.setNoAi(true);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos hole = h.absolutePos(new BlockPos(4, 0, 4)), candle = h.absolutePos(new BlockPos(6, 2, 4));
        h.getLevel().setBlock(hole, Blocks.AIR.defaultBlockState(), quiet);
        h.getLevel().setBlock(candle, Blocks.CANDLE.defaultBlockState(), quiet);
        h.runAfterDelay(2, () -> {
            double y = h.absoluteVec(new Vec3(0, 2, 0)).y;
            long until = h.getLevel().getGameTime() + 400;
            BlockPos solid = h.absolutePos(new BlockPos(2, 1, 4));
            CoreTests.eq(h, SpreadingRings.Result.CHANGED, boss.crumble(solid.getX(), solid.getZ(), y, "test", until), "over solid ground");
            h.assertTrue(h.getLevel().getBlockState(solid).isAir(), "that floor block is gone");
            CoreTests.eq(h, SpreadingRings.Result.NOTHING, boss.crumble(hole.getX(), hole.getZ(), y, "test", until), "over a drop");
            CoreTests.eq(h, SpreadingRings.Result.NOTHING, boss.crumble(candle.getX(), candle.getZ(), y, "test", until), "a candle on it");
            h.assertTrue(floorAt(h, 4, 4).is(Blocks.STONE) && floorAt(h, 6, 4).is(Blocks.STONE), "those floor blocks stand");
            boss.discard(); // its edits are restored
            h.assertTrue(h.getLevel().getBlockState(solid).is(Blocks.STONE), "the crumbled block is back");
            h.getLevel().setBlock(candle, Blocks.AIR.defaultBlockState(), quiet);
            undo.run();
            h.succeed();
        });
    }

    /**
     * collapse caves the ground in under the player (a block deep, the block under it left) and puts it back after
     * {@link VoidSovereign#COLLAPSE_HOLD} ticks. In a batch of its own (it reaches 30 blocks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "sovereign_collapse_pits")
    public static void collapseCavesInAndComesBack(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack("collapse");
        int impact = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(impact + 1, () -> {
            h.assertTrue(dealt[0] > 0, "the player was hurt");
            h.assertTrue(floorAt(h, 8, 4).isAir(), "the floor under the player caved in");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 0, 4))).is(Blocks.STONE), "a block deep only");
            h.assertTrue(floorAt(h, 8, 9).is(Blocks.STONE), "the floor away from it stands");
        });
        h.runAfterDelay(impact + VoidSovereign.COLLAPSE_HOLD + 3, () -> {
            h.assertTrue(floorAt(h, 8, 4).is(Blocks.STONE), "the floor is back");
            CoreTests.eq(h, 0, boss.arena().positions(VoidSovereign.COLLAPSE_TAG).size(), "no collapse edit left");
            done(h, boss, p);
            undo.run();
            h.succeed();
        });
    }

    /**
     * One raised block in a collapse circle (a block a player put down, a chest, a step) no longer calls the whole cave-in
     * off: the circle is measured from the most common ground over its columns, not the highest, so the floor round the
     * block caves in under the player as on open ground. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sovereign_collapse_block")
    public static void collapseIgnoresOneRaisedBlock(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos raised = h.absolutePos(new BlockPos(9, 2, 4)); // beside the player, in its circle
        h.getLevel().setBlock(raised, Blocks.COBBLESTONE.defaultBlockState(), quiet);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossClock clock = BossClock.of(h, boss);
        BossAttack a = boss.attack("collapse");
        int impact = START + 1 + a.impactTick();
        clock.at(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        clock.at(impact + 1, () -> {
            h.assertTrue(floorAt(h, 8, 4).isAir(), "the floor under the player caved in");
            h.assertTrue(floorAt(h, 7, 4).isAir() && floorAt(h, 8, 5).isAir() && floorAt(h, 8, 3).isAir(), "the floor round it caved in");
            h.assertTrue(boss.arena().positions(VoidSovereign.COLLAPSE_TAG).size() >= 9, "most of the circle caved in: "
                    + boss.arena().positions(VoidSovereign.COLLAPSE_TAG).size() + " columns");
            CoreTests.eq(h, List.of(), deepCells(h, new BlockPos(-1, 0, -1)), "columns two deep");
            done(h, boss, p);
            h.getLevel().setBlock(raised, Blocks.AIR.defaultBlockState(), quiet);
            undo.run();
            h.succeed();
        });
    }

    /**
     * collapse on a player standing in a natural hole a block deep (the Abyss's stone cracks away under anyone who stands
     * still) is measured from the floor round the hole, not from the hole's floor: the floor round it caves in, the hole's
     * floor stands, so the hole stays one deep (it used to cave in too: a drop of two). In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_collapse_hole")
    public static void collapseLeavesAHoleOneDeep(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos hole = h.absolutePos(new BlockPos(8, 1, 4));
        h.getLevel().setBlock(hole, Blocks.AIR.defaultBlockState(), quiet);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 1, 4.5)); // on the hole's floor
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack("collapse");
        int impact = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(impact + 1, () -> {
            h.assertTrue(dealt[0] > 0, "the player in the hole was hurt");
            h.assertTrue(h.getLevel().getBlockState(hole.below()).is(Blocks.STONE), "the hole's floor stands: the hole is still one deep");
            h.assertTrue(floorAt(h, 8, 5).isAir() && floorAt(h, 9, 4).isAir() && floorAt(h, 7, 4).isAir(), "the floor round the hole caved in");
            CoreTests.eq(h, List.of(), deepCells(h, new BlockPos(-1, 0, -1)), "columns two deep");
            done(h, boss, p);
            h.getLevel().setBlock(hole, Blocks.STONE.defaultBlockState(), quiet);
            undo.run();
            h.succeed();
        });
    }

    /**
     * abyssal_throne: the rings crumble from the outside in, each on its tick (here rings 4 and 5, which lie on the test
     * floor), the floor within its inner radius stays; standing where it crumbled hurts, standing on what remains does
     * not; the rings come back the innermost first, and when the throne is over every block is back. In a batch of its
     * own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 720, batch = "sovereign_throne_rings")
    public static void throneCrumblesOutsideInAndComesBack(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer inner = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));   // 3 blocks off its middle
        ServerPlayer ring = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));    // 7 off: ring 5
        VoidSovereign boss = sovereign(h, new BlockPos(8, 1, 8), 2);
        target(h, boss, inner);
        AiRuleTests.idle(boss);
        float[] innerHit = tracker(h, boss, inner), ringHit = tracker(h, boss, ring);
        BossAttack a = boss.attack("abyssal_throne");
        long[] start = {-1};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, inner);
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 1, () -> {
            h.assertTrue(boss.throneRunning(), "the throne began");
            start[0] = boss.ringCrumbleAt(0) - VoidSovereign.THRONE_WARN;
            innerHit[0] = 0;
            ringHit[0] = 0;
        });
        // Ring 4 (8 to 10 blocks: the floor's corner at 6, 6 off) and ring 5 (6 to 8: 7 blocks south of the middle).
        int crumble4 = START + 1 + a.impactTick() + VoidSovereign.THRONE_WARN + 4 * VoidSovereign.THRONE_STEP;
        int crumble5 = crumble4 + VoidSovereign.THRONE_STEP;
        int back5 = crumble5 + VoidSovereign.THRONE_HOLD, back4 = back5 + VoidSovereign.THRONE_RESTORE_EVERY;
        h.runAfterDelay(crumble4 - 2, () -> h.assertTrue(floorAt(h, 14, 14).is(Blocks.STONE), "ring 4 stands before its tick"));
        h.runAfterDelay(crumble4 + 1, () -> {
            // The zone over the floor that is gone takes in ring 4 on the tick it crumbles: every one shown is from 8 out
            // (it used to wait for its next 5-tick step, 2 ticks here).
            Vec3 mid = h.absoluteVec(new Vec3(8.5, 2, 8.5));
            List<WarningZone> shown = h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(mid, mid).inflate(4, 3, 4),
                    z -> z.isMoving() && !z.handedOver());
            h.assertTrue(!shown.isEmpty(), "the zone over the crumbled floor shows");
            for (WarningZone z : shown) {
                CoreTests.eq(h, (float) VoidSovereign.ringRadii(4)[0], z.length(), "the shown zone's inner edge as ring 4 goes");
            }
        });
        h.runAfterDelay(crumble4 + 2, () -> {
            h.assertTrue(floorAt(h, 14, 14).isAir(), "ring 4 crumbled on its tick");
            h.assertTrue(floorAt(h, 8, 1).is(Blocks.STONE), "ring 5 not yet");
        });
        h.runAfterDelay(crumble5 + 2, () -> {
            h.assertTrue(floorAt(h, 8, 1).isAir(), "ring 5 crumbled after ring 4");
            for (int[] c : new int[][]{{8, 8}, {8, 5}, {11, 8}, {5, 5}}) {
                h.assertTrue(floorAt(h, c[0], c[1]).is(Blocks.STONE), "the floor within 6 blocks stands at " + c[0] + ", " + c[1]);
            }
        });
        h.runAfterDelay(back5 - 2, () -> {
            h.assertTrue(ringHit[0] > 0, "standing where the floor crumbled hurts");
            CoreTests.eq(h, 0f, innerHit[0], "damage to the player on what remains");
        });
        h.runAfterDelay(back5 + 2, () -> {
            h.assertTrue(floorAt(h, 8, 1).is(Blocks.STONE), "ring 5 came back first");
            h.assertTrue(floorAt(h, 14, 14).isAir(), "ring 4 still gone");
        });
        h.runAfterDelay(back4 + 2, () -> h.assertTrue(floorAt(h, 14, 14).is(Blocks.STONE), "ring 4 came back after ring 5"));
        h.runAfterDelay(back4 + 4 * VoidSovereign.THRONE_RESTORE_EVERY + 4, () -> {
            h.assertFalse(boss.throneRunning(), "the throne is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the throne");
            done(h, boss, inner, ring);
            undo.run();
            h.succeed();
        });
    }

    /** Whether ring {@code k}'s warning shows round the throne's middle {@code mid} now. */
    private static boolean ringWarned(GameTestHelper h, Vec3 mid, int k) {
        double inner = VoidSovereign.ringRadii(k)[0];
        return !h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(mid, mid).inflate(4, 3, 4),
                z -> !z.isMoving() && Math.abs(z.length() - inner) < 1e-3).isEmpty();
    }

    /**
     * Ticks before the load the throne of {@link #throneSurvivesAReload} began (ring 4 due 5 ticks before the load); the
     * test's setupTicks ({@link #throneTag}).
     */
    private static final long RELOAD_AGO = VoidSovereign.THRONE_WARN + 4L * VoidSovereign.THRONE_STEP + 5;

    /**
     * The throne outlives a reload (trap 5), and no ring crumbles unwarned after one, nor out of turn, nor for a moment:
     * a Sovereign loaded with a throne begun 333 ticks before, rings 0 to 3 crumbled (as a restart finds it: ring 4 was
     * due 5 ticks ago, unwarned, ring 5 is due in 67) shows ring 4's warning at once and crumbles it a whole warning
     * ({@link VoidSovereign#THRONE_WARN}) later. Ring 5 would come {@link VoidSovereign#THRONE_STEP} after it, past its
     * own restore: it does not crumble at all (it used to crumble 27 ticks after ring 4, both inside one warning).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_throne_reload", setupTicks = RELOAD_AGO)
    public static void throneSurvivesAReload(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        long ago = RELOAD_AGO;
        VoidSovereign boss = sovereign(h, new BlockPos(8, 1, 8), 2, throneTag(h, new BlockPos(8, 1, 8), ago, 0b1111));
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3 mid = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        clock.at(3, () -> {
            h.assertTrue(boss.throneRunning(), "the throne runs after the load");
            h.assertTrue(floorAt(h, 14, 14).is(Blocks.STONE), "ring 4, due while it was away, waits for a fresh warning");
            h.assertTrue(ringWarned(h, mid, 4), "ring 4's warning shows after the load");
            CoreTests.eq(h, -1L, boss.ringDueAt(5), "ring 5's time (skipped)");
        });
        int crumbles = 1 + VoidSovereign.THRONE_WARN;
        clock.at(crumbles - 3, () -> h.assertTrue(floorAt(h, 14, 14).is(Blocks.STONE), "ring 4 stands through its warning"));
        clock.at(crumbles + 3, () -> {
            h.assertTrue(floorAt(h, 14, 14).isAir(), "ring 4 crumbled after its warning");
            h.assertTrue(floorAt(h, 8, 1).is(Blocks.STONE), "ring 5 not with it");
        });
        // Ring 5's old time was 67 ticks after the load, until 107; THRONE_STEP after ring 4 would be 113.
        for (int at : new int[]{60, 75, 90, 105}) {
            clock.at(at, () -> {
                h.assertTrue(floorAt(h, 8, 1).is(Blocks.STONE), "ring 5 never crumbles (" + clock.tick() + ")");
                h.assertFalse(ringWarned(h, mid, 5), "ring 5 is never warned (" + clock.tick() + ")");
            });
        }
        clock.at(110, () -> {
            done(h, boss, p);
            h.assertTrue(floorAt(h, 8, 1).is(Blocks.STONE) && floorAt(h, 14, 14).is(Blocks.STONE), "all back once it is gone");
            undo.run();
            h.succeed();
        });
    }

    /**
     * Ticks before the load the throne of {@link #ringsDueAfterALoadComeOneAtATime} began (rings 0 to 2 due while the
     * Sovereign was away); the test's setupTicks ({@link #throneTag}).
     */
    private static final long RINGS_AGO = VoidSovereign.THRONE_WARN + 2L * VoidSovereign.THRONE_STEP + 5;

    /**
     * Rings that came due while the Sovereign was away come one at a time after a load: in ring order,
     * {@link VoidSovereign#THRONE_STEP} apart, each after its own whole warning; a ring that would then be open for less
     * than {@link VoidSovereign#THRONE_MIN_OPEN} ticks before it comes back is skipped. A throne begun 189 ticks before,
     * none crumbled (rings 0 to 2 due while it was away): rings 0, 1 and 2 at 40, 112 and 184 ticks after the load; ring
     * 3 would come at 256 and be back at 291, so it, and the inner two after it, are skipped. Only ring 0's warning shows
     * at first (they all used to warn and crumble on one tick: a band 6 blocks wide). In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = "sovereign_throne_reload_rings", setupTicks = RINGS_AGO)
    public static void ringsDueAfterALoadComeOneAtATime(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        long ago = RINGS_AGO;
        long loaded = h.getLevel().getGameTime();
        VoidSovereign boss = sovereign(h, new BlockPos(8, 1, 8), 2, throneTag(h, new BlockPos(8, 1, 8), ago, 0));
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Vec3 mid = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        clock.at(3, () -> {
            h.assertTrue(boss.throneRunning(), "the throne runs after the load");
            long d0 = boss.ringDueAt(0);
            h.assertTrue(d0 - loaded >= VoidSovereign.THRONE_WARN && d0 - loaded <= VoidSovereign.THRONE_WARN + 2,
                    "ring 0 a whole warning after the load: " + (d0 - loaded));
            CoreTests.eq(h, (long) VoidSovereign.THRONE_STEP, boss.ringDueAt(1) - d0, "ring 1 after ring 0");
            CoreTests.eq(h, (long) VoidSovereign.THRONE_STEP, boss.ringDueAt(2) - boss.ringDueAt(1), "ring 2 after ring 1");
            for (int k = 0; k < 3; k++) {
                h.assertTrue(boss.ringRestoreAt(k) - boss.ringDueAt(k) >= VoidSovereign.THRONE_MIN_OPEN,
                        "ring " + k + " is open long enough");
            }
            for (int k = 3; k < VoidSovereign.THRONE_RINGS; k++) CoreTests.eq(h, -1L, boss.ringDueAt(k), "ring " + k + "'s time (skipped)");
            h.assertTrue(ringWarned(h, mid, 0), "ring 0's warning shows");
            h.assertFalse(ringWarned(h, mid, 1) || ringWarned(h, mid, 2), "rings 1 and 2 not warned yet");
        });
        clock.at(3 + VoidSovereign.THRONE_STEP, () -> {
            h.assertTrue(ringWarned(h, mid, 1), "ring 1's warning shows a step later");
            h.assertFalse(ringWarned(h, mid, 2), "ring 2 not warned yet");
        });
        clock.at(3 + VoidSovereign.THRONE_STEP + 2, () -> {
            done(h, boss, p);
            undo.run();
            h.succeed();
        });
    }

    /**
     * Ticks before the load the throne of {@link #throneLeavesAnOpenPitOneDeep} began (ring 5 due 50 ticks after the
     * load); the test's setupTicks ({@link #throneTag}).
     */
    private static final long PIT_AGO = VoidSovereign.THRONE_WARN + (long) (VoidSovereign.THRONE_RINGS - 1) * VoidSovereign.THRONE_STEP - 50;

    /**
     * A throne ring over a pit that is open already (a collapse pit, a natural hole) never deepens it: the floor one
     * block down stays, though a whole block under it (the superflat ground) would have let it crumble. In a batch of
     * its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "sovereign_throne_pit", setupTicks = PIT_AGO)
    public static void throneLeavesAnOpenPitOneDeep(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        // Ring 5 (6 to 8 blocks off the middle) is due 50 ticks after the load, with its whole warning; the outer five
        // crumbled before.
        long ago = PIT_AGO;
        VoidSovereign boss = sovereign(h, new BlockPos(8, 1, 8), 2, throneTag(h, new BlockPos(8, 1, 8), ago, OUTER_FIVE));
        target(h, boss, p);
        AiRuleTests.idle(boss);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        BlockPos pitFloor = h.absolutePos(new BlockPos(8, 0, 1)), holeFloor = h.absolutePos(new BlockPos(1, 0, 8));
        h.runAfterDelay(2, () -> {
            for (BlockPos f : new BlockPos[]{pitFloor, holeFloor}) {
                h.assertTrue(h.getLevel().getBlockState(f.below()).isCollisionShapeFullBlock(h.getLevel(), f.below()),
                        "a whole block under " + h.relativePos(f) + " (the old rule would have crumbled it)");
            }
            // A collapse pit 7 blocks south of the middle (ring 5), and a natural hole 7 blocks west of it.
            BlockPos pit = pitFloor.above();
            CoreTests.eq(h, SpreadingRings.Result.CHANGED, boss.crumble(pit.getX(), pit.getZ(), pit.getY() + 1, VoidSovereign.COLLAPSE_TAG,
                    h.getLevel().getGameTime() + 400), "the collapse pit");
            h.getLevel().setBlock(holeFloor.above(), Blocks.AIR.defaultBlockState(), quiet);
        });
        h.runAfterDelay(2 + 50 + 4, () -> {
            h.assertTrue(floorAt(h, 7, 1).isAir() && floorAt(h, 9, 1).isAir(), "ring 5 crumbled round the pit");
            h.assertTrue(h.getLevel().getBlockState(pitFloor).is(Blocks.STONE), "the collapse pit is still one deep");
            h.assertTrue(h.getLevel().getBlockState(holeFloor).is(Blocks.STONE), "the natural hole is still one deep");
            done(h, boss, p);
            h.assertTrue(floorAt(h, 8, 1).is(Blocks.STONE) && floorAt(h, 7, 1).is(Blocks.STONE), "the pit and the ring are back once it is gone");
            h.getLevel().setBlock(holeFloor.above(), Blocks.STONE.defaultBlockState(), quiet);
            undo.run();
            h.succeed();
        });
    }

    /**
     * The throne measures its ground once, as it starts (saved): its middle column sinking afterwards changes nothing.
     * A real throne on the floor with natural holes a block deep in rings 4 and 5; after the start its middle column sinks
     * a block (before ring 4), then a second (before ring 5). Each ring still crumbles its floor, leaves its holes one
     * deep, and no column ends up two deep. (Measured from the middle each tick, a middle one lower crumbled the holes'
     * floors too; two lower crumbled no floor but the holes': shafts two deep in the hurting zone.) In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 560, batch = "sovereign_throne_sunk")
    public static void throneSunkMiddleMakesNoDeepCell(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        BlockPos middle = new BlockPos(8, 1, 8);
        VoidSovereign boss = sovereign(h, middle, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack a = boss.attack("abyssal_throne");
        // Natural holes a block deep: two in ring 4 (8.5 blocks off the middle), two in ring 5 (7 off).
        BlockPos[] holes4 = {new BlockPos(14, 1, 14), new BlockPos(2, 1, 2)}, holes5 = {new BlockPos(8, 1, 1), new BlockPos(1, 1, 8)};
        for (BlockPos hp : List.of(holes4[0], holes4[1], holes5[0], holes5[1])) h.getLevel().setBlock(h.absolutePos(hp), Blocks.AIR.defaultBlockState(), quiet);
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        int started = START + 1 + a.impactTick();
        int crumble4 = started + VoidSovereign.THRONE_WARN + 4 * VoidSovereign.THRONE_STEP, crumble5 = crumble4 + VoidSovereign.THRONE_STEP;
        h.runAfterDelay(started + 2, () -> {
            h.assertTrue(boss.throneRunning(), "the throne began");
            h.getLevel().setBlock(h.absolutePos(middle), Blocks.AIR.defaultBlockState(), quiet); // the middle sinks a block
        });
        h.runAfterDelay(crumble4 + 2, () -> {
            h.assertTrue(floorAt(h, 2, 14).isAir() && floorAt(h, 14, 2).isAir() && floorAt(h, 0, 8).isAir(), "ring 4 crumbled its floor");
            for (BlockPos hp : holes4) {
                h.assertTrue(h.getLevel().getBlockState(h.absolutePos(hp.below())).is(Blocks.STONE), "ring 4's hole at " + hp + " is still one deep");
            }
            CoreTests.eq(h, List.of(), deepCells(h, middle), "columns two deep after ring 4");
            h.getLevel().setBlock(h.absolutePos(middle.below()), Blocks.AIR.defaultBlockState(), quiet); // and a second
        });
        h.runAfterDelay(crumble5 + 2, () -> {
            h.assertTrue(floorAt(h, 8, 15).isAir() && floorAt(h, 15, 8).isAir() && floorAt(h, 7, 1).isAir(), "ring 5 crumbled its floor");
            for (BlockPos hp : holes5) {
                h.assertTrue(h.getLevel().getBlockState(h.absolutePos(hp.below())).is(Blocks.STONE), "ring 5's hole at " + hp + " is still one deep");
            }
            CoreTests.eq(h, List.of(), deepCells(h, middle), "columns two deep after ring 5");
            done(h, boss, p);
            for (BlockPos hp : List.of(holes4[0], holes4[1], holes5[0], holes5[1], middle)) {
                h.getLevel().setBlock(h.absolutePos(hp), Blocks.STONE.defaultBlockState(), quiet);
            }
            undo.run(); // y 0 under the middle too
            h.succeed();
        });
    }

    /**
     * Abyssal stone and the crumbling floor: a block that has begun to crack is left (it crumbles on its own; the record
     * would bring it back cracked for good), a whole one crumbles and comes back whole; the abyssal stone under a pit,
     * and under a natural hole beside one, does not crack while the pit is open, and cracks as ever once it is back.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "sovereign_crumble")
    public static void abyssalStoneAndThePits(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        VoidSovereign boss = sovereign(h, AT, 0);
        boss.setNoAi(true);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        AbyssalStoneBlock stone = Abyss.ABYSSAL_STONE.get();
        BlockState whole = stone.defaultBlockState(), cracked = whole.setValue(AbyssalStoneBlock.CRACK, 2);
        BlockPos crackedFloor = h.absolutePos(new BlockPos(2, 1, 4)), wholeFloor = h.absolutePos(new BlockPos(4, 1, 4));
        BlockPos pitFloor = h.absolutePos(new BlockPos(6, 0, 4)), holeFloor = h.absolutePos(new BlockPos(7, 0, 4));
        h.getLevel().setBlock(crackedFloor, cracked, quiet);
        h.getLevel().setBlock(wholeFloor, whole, quiet);
        h.getLevel().setBlock(pitFloor, whole, quiet);
        h.getLevel().setBlock(holeFloor, whole, quiet);
        h.runAfterDelay(2, () -> {
            double y = h.absoluteVec(new Vec3(0, 2, 0)).y;
            long until = h.getLevel().getGameTime() + 400;
            CoreTests.eq(h, SpreadingRings.Result.NOTHING, boss.crumble(crackedFloor.getX(), crackedFloor.getZ(), y, "test", until),
                    "abyssal stone cracking already");
            h.assertTrue(h.getLevel().getBlockState(crackedFloor) == cracked, "it is left as it was");
            CoreTests.eq(h, SpreadingRings.Result.CHANGED, boss.crumble(wholeFloor.getX(), wholeFloor.getZ(), y, "test", until), "whole abyssal stone");
            CoreTests.eq(h, SpreadingRings.Result.CHANGED, boss.crumble(pitFloor.getX(), pitFloor.getZ(), y, "test", until), "the floor over abyssal stone");
            h.getLevel().setBlock(holeFloor.above(), Blocks.AIR.defaultBlockState(), quiet); // a natural hole beside the pit
            for (BlockPos f : new BlockPos[]{pitFloor, holeFloor}) {
                stone.stepOn(h.getLevel(), f, h.getLevel().getBlockState(f), p);
                h.assertFalse(h.getLevel().getBlockTicks().hasScheduledTick(f, stone), "abyssal stone at " + h.relativePos(f) + " cracks while the pit is open");
            }
            boss.discard(); // its edits are restored
            h.assertTrue(h.getLevel().getBlockState(wholeFloor) == whole, "the crumbled abyssal stone came back whole: " + h.getLevel().getBlockState(wholeFloor));
            h.getLevel().setBlock(pitFloor.above(), Blocks.AIR.defaultBlockState(), quiet); // a natural hole now
            stone.stepOn(h.getLevel(), pitFloor, whole, p);
            h.assertTrue(h.getLevel().getBlockTicks().hasScheduledTick(pitFloor, stone), "once the pit is gone it cracks as ever");
            for (BlockPos f : new BlockPos[]{crackedFloor, wholeFloor, pitFloor.above(), holeFloor.above()}) {
                h.getLevel().setBlock(f, Blocks.STONE.defaultBlockState(), quiet);
            }
            h.getLevel().getServer().getPlayerList().remove(p);
            undo.run(); // the stone under the floor goes back too: the scheduled crack finds no abyssal stone
            h.succeed();
        });
    }

    /** The config before throneWithoutArenaChanges changed it, or null. */
    private static Boolean arenaBefore;

    @AfterBatch(batch = "sovereign_throne_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * Ticks before the load the throne of {@link #throneWithoutArenaChanges} began (ring 5 due {@code START + 10} ticks
     * after the load); the test's setupTicks ({@link #throneTag}).
     */
    private static final long OFF_AGO = VoidSovereign.THRONE_WARN + (long) (VoidSovereign.THRONE_RINGS - 1) * VoidSovereign.THRONE_STEP - (START + 10);

    /**
     * With arena changes off the throne crumbles nothing, but its zone stands over the rings that would have gone and
     * hurts whoever stands there; the floor within its inner radius is safe as ever. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "sovereign_throne_off", setupTicks = OFF_AGO)
    public static void throneWithoutArenaChanges(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Runnable undo = thickFloor(h);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer inner = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer ring = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        // Ring 5 (where the second player stands) goes on START + 10, once the test players can be hurt, back 40 later.
        long ago = OFF_AGO;
        VoidSovereign boss = sovereign(h, new BlockPos(8, 1, 8), 2, throneTag(h, new BlockPos(8, 1, 8), ago, OUTER_FIVE));
        target(h, boss, inner);
        AiRuleTests.idle(boss);
        float[] innerHit = tracker(h, boss, inner), ringHit = tracker(h, boss, ring);
        h.runAfterDelay(START, () -> {
            innerHit[0] = 0;
            ringHit[0] = 0;
        });
        h.runAfterDelay(START + 10 + VoidSovereign.THRONE_HOLD - 2, () -> {
            h.assertTrue(boss.throneRunning(), "the throne runs");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            var zone = boss.throneZone();
            h.assertTrue(ringHit[0] > 0, "its zone hurts where the floor would have gone: zone " + zone + ", contains the player "
                    + (zone != null && zone.contains(ring.position())) + ", enemy " + boss.isEnemy(ring) + ", player at " + h.relativeVec(ring.position()));
            CoreTests.eq(h, 0f, innerHit[0], "damage within its inner radius");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, inner, ring);
            undo.run();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ its Void Wraiths

    /**
     * Its Void Wraiths: at most {@link VoidSovereign#WRAITH_CAP} alive (two calls in stage 3 bring four, not eight); its
     * attacks spare them; as it dies, they die with it and drop nothing. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_wraiths")
    public static void wraithsAreCappedAndDieWithIt(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        VoidSovereign boss = sovereign(h, AT, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth())); // its wraiths go for the player
        BossAttack call = boss.attack("wraith_call");
        h.runAfterDelay(START, () -> boss.forceAttack(call, p));
        h.runAfterDelay(START + call.duration() + 2, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraiths().size(), "the first call (stage 3: four)");
            h.assertFalse(boss.canStart(call, p), "no call with the cap reached");
            boss.forceAttack(call, p);
        });
        h.runAfterDelay(START + 2 * call.duration() + 4, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraiths().size(), "still four after a second call");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(START + 2 * call.duration() + 30, () -> {
            AABB around = new AABB(h.absolutePos(new BlockPos(8, 2, 8))).inflate(40);
            h.assertTrue(h.getLevel().getEntitiesOfClass(VoidWraith.class, around, Entity::isAlive).isEmpty(), "its wraiths died with it");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).isEmpty(), "they dropped no XP (its own comes at the end)");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, around).isEmpty(), "nor loot");
            h.getLevel().getServer().getPlayerList().remove(p);
            AiRuleTests.unpin(boss);
            boss.discard();
            clearAround(h, 48);
            h.succeed();
        });
    }

    /**
     * A wraith whose Sovereign is gone without dying (its chunk unloaded: no {@code remove()}, trap 11) leaves on its
     * next check, the chunks round where the Sovereign was being loaded; a wraith of the Abyss's own stays. While one of
     * those chunks still loads its entities, a wraith waits for its Sovereign as after a restart, up to
     * {@link VoidWraith#MAX_MISSED} checks. The GameTest grid loads them in wall-clock time, so the Sovereign goes only once
     * they are there; a third wraith, whose Sovereign was last seen far off, shows the waiting.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 600, batch = MECHANICS)
    public static void wraithLeavesWithoutItsSovereign(GameTestHelper h) {
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        VoidWraith own = h.spawn(Abyss.VOID_WRAITH.get(), new Vec3(4.5, 4, 4.5));
        VoidWraith wild = h.spawn(Abyss.VOID_WRAITH.get(), new Vec3(12.5, 4, 4.5));
        VoidWraith waits = h.spawn(Abyss.VOID_WRAITH.get(), new Vec3(8.5, 4, 4.5));
        for (VoidWraith w : List.of(own, wild, waits)) w.setNoAi(true);
        own.setSovereign(boss);
        waits.setSovereign(boss);
        ServerLevel level = h.getLevel();
        BlockPos far = BlockPos.containing(h.absoluteVec(new Vec3(8, 2, 3000)));
        h.startSequence()
                .thenIdle(3)
                .thenWaitUntil(() -> h.assertTrue(ChunkPos.rangeClosed(boss.chunkPosition(), 1).allMatch(c -> level.areEntitiesLoaded(c.toLong())),
                        "the chunks round the Sovereign are loaded"))
                .thenExecute(() -> {
                    boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                    CompoundTag tag = waits.saveWithoutId(new CompoundTag());
                    tag.put("SovereignPos", NbtUtils.writeBlockPos(far));
                    waits.load(tag);
                    h.assertFalse(level.areEntitiesLoaded(ChunkPos.asLong(far)), "nothing is loaded far off");
                })
                .thenExecuteAfter(VoidWraith.CHECK_TICKS + 3, () -> {
                    h.assertTrue(own.isRemoved(), "its wraith left");
                    h.assertFalse(wild.isRemoved(), "a wild wraith stays");
                    h.assertFalse(waits.isRemoved(), "a wraith waits while its Sovereign's chunk is not loaded");
                    wild.discard();
                    waits.discard();
                })
                .thenSucceed();
    }

    /**
     * void_chains during a throne only from the safe disk: its leash (8 round it) then takes in floor that never
     * crumbles. A Sovereign 12 blocks off its throne's middle does not chain; one standing on the disk does.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = MECHANICS)
    public static void chainsDuringAThroneOnlyFromTheSafeDisk(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        VoidSovereign on = sovereign(h, new BlockPos(8, 1, 10), 2, throneTag(h, new BlockPos(8, 1, 12), 0, 0));
        VoidSovereign off = sovereign(h, new BlockPos(8, 1, 10), 2, throneTag(h, new BlockPos(8, 1, -2), 0, 0));
        VoidSovereign none = sovereign(h, new BlockPos(8, 1, 10), 2);
        for (VoidSovereign b : List.of(on, off, none)) {
            b.setNoAi(true);
            AiRuleTests.idle(b);
            b.setCooldown(b.attack("void_chains"), 0);
        }
        h.runAfterDelay(3, () -> {
            h.assertTrue(on.throneRunning() && off.throneRunning(), "both thrones run");
            h.assertTrue(on.canStart(on.attack("void_chains"), p), "chains from the safe disk");
            h.assertFalse(off.canStart(off.attack("void_chains"), p), "no chains 12 blocks off the throne's middle");
            h.assertTrue(none.canStart(none.attack("void_chains"), p), "chains with no throne");
            for (VoidSovereign b : List.of(on, off, none)) b.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    /** void_snare is not wasted through a wall: a flier behind one is no target for it, one in sight is. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = MECHANICS, skyAccess = true)
    public static void voidSnareNeedsSight(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int x = 0; x <= 5; x++) {
            for (int y = 2; y <= 10; y++) {
                BlockPos at = new BlockPos(x, y, 8);
                h.setBlock(at, Blocks.STONE_BRICKS);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer hidden = flyer(h, new Vec3(3.5, 6, 4.5)), seen = flyer(h, new Vec3(13.5, 6, 4.5));
        VoidSovereign boss = sovereign(h, new BlockPos(3, 1, 12), 0);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("void_snare"), 0);
        h.runAfterDelay(3, () -> {
            h.assertFalse(boss.hasLineOfSight(hidden), "the wall hides the first flier");
            h.assertFalse(boss.canStart(boss.attack("void_snare"), hidden), "no snare through the wall");
            h.assertTrue(boss.canStart(boss.attack("void_snare"), seen), "a snare at the flier in sight");
            done(h, boss, hidden, seen);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * The wraith cap counts its own wraiths wherever they roam: one 70 blocks above it (out of any 64-block box round
     * it) still counts, so with four alive it calls no more.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = MECHANICS)
    public static void wraithCapCountsFarWraiths(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        VoidSovereign boss = sovereign(h, AT, 2);
        boss.setNoAi(true);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("wraith_call"), 0);
        List<VoidWraith> ws = new ArrayList<>();
        for (Vec3 at : List.of(new Vec3(4.5, 4, 4.5), new Vec3(12.5, 4, 4.5), new Vec3(4.5, 4, 12.5), new Vec3(8.5, 72, 12.5))) {
            VoidWraith w = h.spawn(Abyss.VOID_WRAITH.get(), at);
            w.setNoAi(true);
            w.setNoGravity(true);
            w.setSovereign(boss);
            ws.add(w);
        }
        h.runAfterDelay(3, () -> {
            h.assertTrue(ws.get(3).distanceTo(boss) > 64, "the far wraith is more than 64 blocks off");
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraiths().size(), "its wraiths, the far one too");
            h.assertFalse(boss.canStart(boss.attack("wraith_call"), p), "no call with four alive");
            ws.get(3).discard();
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 1, boss.wraiths().size(), "one gone");
            h.assertTrue(boss.canStart(boss.attack("wraith_call"), p), "room for a call again");
            for (VoidWraith w : ws) w.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A wraith that dies with its Sovereign credits no one with its kill, even one a player hit just before: the
     * player's mob kills stay as they were. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = "sovereign_wraith_credit")
    public static void wraithDyingWithItsSovereignCreditsNoKill(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        VoidWraith w = h.spawn(Abyss.VOID_WRAITH.get(), new Vec3(8.5, 4, 4.5));
        w.setNoAi(true);
        w.setSovereign(boss);
        net.minecraft.stats.Stat<?> mobKills = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.MOB_KILLS);
        int[] before = {0};
        h.runAfterDelay(5, () -> {
            w.invulnerableTime = 0;
            w.hurt(h.getLevel().damageSources().playerAttack(p), 1f); // hit by a player just now: its kill credit
            h.assertTrue(w.getKillCredit() == p, "the player would get the wraith's kill");
            before[0] = p.getStats().getValue(mobKills);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(7, () -> {
            h.assertTrue(w.isDeadOrDying(), "the wraith died with its Sovereign");
            h.assertTrue(w.getKillCredit() == null, "no one is credited with it");
            CoreTests.eq(h, before[0], p.getStats().getValue(mobKills), "the player's mob kills");
        });
        h.runAfterDelay(10, () -> {
            AiRuleTests.unpin(boss);
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
            clearAround(h, 48);
            h.succeed();
        });
    }

    /**
     * A Void Wraith's hit by the void: a player one block from the edge of a ledge of ground 20 blocks up, the wraith on
     * the far side. Vanilla knocks it 0.4 away (and 0.4 up), over the edge. A Sovereign's wraith fights on its side
     * ({@code BossKnockback.Ally}): its knockback comes shorter and lands on the ledge. A wild wraith of the Abyss's own
     * knocks back as vanilla. In a batch of its own (it builds above the floor).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "sovereign_wraith_knockback", skyAccess = true)
    public static void wraithHitByTheVoidIsMadeSafe(GameTestHelper h) {
        int y = 20;
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        List<BlockPos> ledge = new ArrayList<>();
        for (int x = 0; x <= 5; x++) {
            for (int z = 2; z <= 8; z++) {
                BlockPos at = h.absolutePos(new BlockPos(x, y, z));
                h.getLevel().setBlock(at, Blocks.SMOOTH_STONE.defaultBlockState(), quiet);
                ledge.add(at);
            }
        }
        double top = h.absoluteVec(new Vec3(0, y + 1, 0)).y;
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(5.0, y + 1, 5.5));
        VoidSovereign boss = sovereign(h, AT, 1);
        boss.setNoAi(true);
        VoidWraith own = h.spawn(Abyss.VOID_WRAITH.get(), new Vec3(3.5, y + 1, 5.5));
        VoidWraith wild = h.spawn(Abyss.VOID_WRAITH.get(), new Vec3(3.5, y + 1, 3.5));
        for (VoidWraith w : List.of(own, wild)) {
            w.setNoAi(true);
            w.setNoGravity(true);
            w.setYRot(-90); // facing +x, toward the player and the edge
            w.setYHeadRot(-90);
        }
        own.setSovereign(boss);
        java.util.function.Function<Vec3, Boolean> onLedge = v -> {
            for (double first : new double[]{0.91, 0.546}) {
                Vec3 lands = SafePushTests.flight(p.position(), v, top, 0.08, false, first);
                Vec3 rel = h.relativeVec(lands);
                if (!h.getLevel().getBlockState(h.absolutePos(new BlockPos(Mth.floor(rel.x), y, Mth.floor(rel.z)))).is(Blocks.SMOOTH_STONE)) return false;
            }
            return true;
        };
        Runnable ready = () -> {
            p.teleportTo(h.absoluteVec(new Vec3(5.0, y + 1, 5.5)).x, top, h.absoluteVec(new Vec3(5.0, y + 1, 5.5)).z);
            p.setOnGround(true);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = false;
            p.hasImpulse = false;
            p.invulnerableTime = 0;
            p.setHealth(p.getMaxHealth());
        };
        h.runAfterDelay(START, () -> {
            h.assertFalse(onLedge.apply(new Vec3(0.4, 0.4, 0)), "vanilla's knockback (0.4 away) comes down over the void");
            ready.run();
            h.assertTrue(own.doHurtTarget(p), "the Sovereign's wraith's hit lands");
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.x > 0.05 && v.x < 0.4 - 1e-6 && Math.abs(v.z) < 1e-6, "a shorter knockback away from the wraith: " + v);
            h.assertTrue(Math.abs(v.y - 0.4) < 1e-9, "with vanilla's lift: " + v);
            h.assertTrue(p.hurtMarked && p.hasImpulse, "the player's client gets it");
            h.assertTrue(onLedge.apply(v), "it comes down on the ledge: " + v);
            ready.run();
            wild.setYRot(-90);
            h.assertTrue(wild.doHurtTarget(p), "the wild wraith's hit lands");
            Vec3 w = p.getDeltaMovement();
            h.assertTrue(Math.abs(Math.hypot(w.x, w.z) - 0.4) < 1e-3 && Math.abs(w.y - 0.4) < 1e-9, "a wild wraith knocks back as vanilla (0.4 away): " + w);
            own.discard();
            wild.discard();
            done(h, boss, p);
            for (BlockPos at : ledge) h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the scene clips' effects (stage b)

    /** Every packet sent to a test player since the last call (its connection keeps every packet; taken out). */
    private static List<Object> packetsSent(ServerPlayer p) {
        List<Object> out = new ArrayList<>();
        if (!(p.connection.getConnection().channel() instanceof io.netty.channel.embedded.EmbeddedChannel channel)) return out;
        for (Object o = channel.readOutbound(); o != null; o = channel.readOutbound()) out.add(o);
        return out;
    }

    /**
     * The sounds of that event in those packets played within 4 blocks of {@code boss}. Batches run one after another;
     * another boss's sounds came from a failed test's boss left ticking (before {@link FailedTestCleanup}), and the
     * filter stays against any other boss about.
     */
    private static int sounds(List<Object> sent, net.minecraft.sounds.SoundEvent sound, net.minecraft.world.entity.Entity boss) {
        int n = 0;
        for (Object o : sent) {
            if (o instanceof net.minecraft.network.protocol.game.ClientboundSoundPacket pk && pk.getSound().value() == sound
                    && Math.hypot(pk.getX() - boss.getX(), pk.getZ() - boss.getZ()) < 4) n++;
        }
        return n;
    }

    /**
     * The rings of void (Fx 2.0 ring pools of void round its feet) the boss started that the look has not seen yet: their
     * radii (as floats), each once.
     */
    private static List<Double> newRings(CelestialBoss boss, java.util.Set<Integer> seen) {
        List<Double> out = new ArrayList<>();
        for (com.celestialascent.core.Fx2.Handle f : boss.runningFx()) {
            com.celestialascent.core.Fx2.Spec sp = f.spec();
            if (sp.kind() != com.celestialascent.core.Fx2.Kind.POOL || sp.material() != com.celestialascent.core.Fx2.Material.VOID
                    || sp.inner() <= 0 || sp.has(com.celestialascent.core.Fx2.SPREAD) || Math.hypot(sp.from().x - boss.getX(), sp.from().z - boss.getZ()) > 0.5 || !seen.add(f.id())) continue;
            out.add((double) sp.width());
        }
        return out;
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_intro")
    public static void introFollowsTheClipInTheFullIntro(GameTestHelper h) {
        introFollowsTheClip(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_intro_veteran")
    public static void introFollowsTheClipInTheVeteransIntro(GameTestHelper h) {
        introFollowsTheClip(h, true);
    }

    /**
     * The intro follows its clip ({@link VoidSovereign#INTRO_IGNITE}, {@link VoidSovereign#INTRO_ROAR}, shown
     * {@code clipLag} ticks behind the scene, INTRO always at speed 1), in the full intro and in the veterans' short one:
     * the star's kindling (its beacon sound) reaches a watching player on exactly the ignite's INTRO tick and no other;
     * the roar (its ring of void round its feet and its roar) on its tick in the full intro, and never in or after the
     * veterans' 40-tick intro, whose cut clip ends before it. Each in a batch of its own: for the veterans every player
     * around must have defeated it.
     */
    private static void introFollowsTheClip(GameTestHelper h, boolean veteran) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(ON));
        Map<ServerPlayer, com.celestialascent.progress.Progress> before = new HashMap<>();
        if (veteran) {
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
            for (ServerPlayer other : h.getLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(at, at).inflate(80))) {
                var old = com.celestialascent.progress.Progress.get(other);
                before.put(other, old);
                List<net.minecraft.resources.ResourceLocation> kills = new ArrayList<>(old.kills());
                if (!kills.contains(id)) kills.add(id);
                other.setData(com.celestialascent.progress.Progress.TYPE, new com.celestialascent.progress.Progress(kills));
            }
        }
        VoidSovereign boss = h.spawn(Abyss.VOID_SOVEREIGN.get(), ON); // no IntroDone: its first AI tick starts the intro
        BossClock clock = BossClock.of(h, boss);
        long[] start = {-1};
        Map<Integer, Integer> ignite = new HashMap<>(), roar = new HashMap<>();
        Map<Integer, Double> ring = new HashMap<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            if (start[0] < 0 && boss.scene() == com.celestialascent.boss.BossScene.INTRO) start[0] = boss.sceneStart();
            List<Object> sent = packetsSent(p);
            if (start[0] < 0) return;
            // A scheduled effect runs at the end of the server tick, after the tests' look: its packets show in the next one.
            int tick = (int) (h.getLevel().getGameTime() - 1 - start[0]);
            int i = sounds(sent, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, boss), r = sounds(sent, net.minecraft.sounds.SoundEvents.WARDEN_ROAR, boss);
            if (i > 0) ignite.merge(tick, i, Integer::sum);
            if (r > 0) roar.merge(tick, r, Integer::sum);
            for (double g : newRings(boss, seen)) ring.put(tick, g);
        });
        clock.at(3, () -> {
            before.forEach((pl, old) -> {
                if (pl != p) pl.setData(com.celestialascent.progress.Progress.TYPE, old);
            });
            CoreTests.eq(h, com.celestialascent.boss.BossScene.INTRO, boss.scene(), "its intro");
            CoreTests.eq(h, veteran ? CelestialBoss.INTRO_TICKS_SEEN : CelestialBoss.INTRO_TICKS, boss.sceneLength(), "the intro's length");
            AiRuleTests.idle(boss); // nothing of its own after the veterans' short intro
        });
        clock.at(1 + VoidSovereign.INTRO_ROAR + 12, () -> {
            CoreTests.eq(h, 1 + boss.mainBlendTicks() + VoidSovereign.INTRO_IGNITE, boss.introIgniteTick(), "the ignite's tick");
            int stand = boss.sceneTickOf(com.celestialascent.boss.BossScene.INTRO, VoidSovereign.INTRO_STAND);
            h.assertTrue(stand < CelestialBoss.INTRO_TICKS_SEEN, "it shows standing on INTRO tick " + stand
                    + ", after the veterans' intro (" + CelestialBoss.INTRO_TICKS_SEEN + " ticks) is cut");
            CoreTests.eq(h, Map.of(boss.introIgniteTick(), 1), ignite, "the star's kindling (INTRO tick -> sounds)");
            if (veteran) {
                h.assertTrue(boss.introRoarTick() >= CelestialBoss.INTRO_TICKS_SEEN, "the roar comes after the veterans' intro");
                CoreTests.eq(h, Map.of(), roar, "roars during or after the veterans' intro (INTRO tick -> roars)");
                CoreTests.eq(h, Map.of(), ring, "rings of void during or after the veterans' intro (INTRO tick -> radius)");
            } else {
                CoreTests.eq(h, 1 + boss.mainBlendTicks() + VoidSovereign.INTRO_ROAR, boss.introRoarTick(), "the roar's tick");
                CoreTests.eq(h, Map.of(boss.introRoarTick(), 1), roar, "the roar (INTRO tick -> roars)");
                CoreTests.eq(h, Map.of(boss.introRoarTick(), (double) (float) VoidSovereign.ROAR_RING), ring, "the roar's ring of void (INTRO tick -> radius)");
            }
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "sovereign_surge")
    public static void surgeFollowsTheClip(GameTestHelper h) {
        surgeFollows(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "sovereign_surge_plain")
    public static void plainSurgeFollowsTheClip(GameTestHelper h) {
        surgeFollows(h, true);
    }

    @AfterBatch(batch = "sovereign_surge")
    public static void restoreScenesAfterSurge(ServerLevel level) {
        restoreScenes(level);
    }

    @AfterBatch(batch = "sovereign_surge_plain")
    public static void restoreScenesAfterPlainSurge(ServerLevel level) {
        restoreScenes(level);
    }

    /**
     * The stage change's surge follows its clip in both scene modes (each set for the test, whatever the config says): a
     * real stage change to stage 2, and the ring of void round its feet (30 points 3 blocks out) reaches a watching player
     * on exactly the TRANSITION tick on which phase2 shows its surge (the cinematic 70-tick stage change plays the 70-tick
     * clip at 1, the plain 30-tick one at 2), and on no other. Each in a batch of its own (the config is global; it is put
     * back as soon as the stage change has begun, and after the batch).
     */
    private static void surgeFollows(GameTestHelper h, boolean plain) {
        scenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(!plain);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        VoidSovereign boss = sovereign(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        double speed = plain ? 2.0 : 1.0;
        int surgeAt = (int) Math.round(1 + (boss.mainBlendTicks() + VoidSovereign.PHASE2_SURGE) / speed);
        CoreTests.eq(h, surgeAt, boss.surgeTick(1), "phase2's surge");
        long[] start = {-1};
        int[] length = {-1};
        Map<Integer, Double> ring = new HashMap<>(); // TRANSITION tick -> the ring of void round its feet it started
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            if (start[0] < 0 && boss.scene() == com.celestialascent.boss.BossScene.TRANSITION) {
                start[0] = boss.sceneStart();
                length[0] = boss.sceneLength();
                restoreScenes(h.getLevel()); // the stage change keeps the length it began with
            }
            if (start[0] < 0) return;
            // A scheduled effect runs at the end of the server tick, after the tests' look: it shows in the next one.
            for (double g : newRings(boss, seen)) ring.put((int) (h.getLevel().getGameTime() - 1 - start[0]), g);
        });
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(5 + CelestialBoss.TRANSITION_TICKS + 5, () -> {
            h.assertTrue(start[0] >= 0, "its stage change ran");
            CoreTests.eq(h, plain ? CelestialBoss.TRANSITION_TICKS_PLAIN : CelestialBoss.TRANSITION_TICKS, length[0], "the stage change's length");
            CoreTests.eq(h, 1, boss.phase(), "in stage 2");
            CoreTests.eq(h, Map.of(surgeAt, (double) (float) VoidSovereign.SURGE_RING), ring, "the surge's ring (TRANSITION tick -> radius)");
            done(h, boss, p);
            clearAround(h, 32);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sovereign_death")
    public static void deathFollowsTheClip(GameTestHelper h) {
        deathFollows(h, false);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "sovereign_death_plain")
    public static void plainDeathFollowsTheClip(GameTestHelper h) {
        deathFollows(h, true);
    }

    /** The config before plainDeathFollowsTheClip changed it, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = "sovereign_death_plain")
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    /**
     * The death follows its clip in both scene modes: the halo's shatter (a glass break) on the DEATH tick the clip shows
     * {@link VoidSovereign#DEATH_HALO}, the star's implosion (its ring of void round its feet and the wither's death
     * sound) on {@link VoidSovereign#deathCollapseTick()}, each once; in the cinematic 140-tick death on the clip's tick
     * plus the lag, in the plain 80-tick one (the clip at 1.75) well before it is removed. The plain one in a batch of
     * its own (the config is global; it is put back as soon as the death has begun, and after the batch).
     */
    private static void deathFollows(GameTestHelper h, boolean plain) {
        if (plain) {
            scenesBefore = ModConfig.CINEMATIC_SCENES.get();
            ModConfig.CINEMATIC_SCENES.set(false);
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        VoidSovereign boss = sovereign(h, AT, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        Map<Integer, Integer> halo = new HashMap<>(), collapse = new HashMap<>();
        Map<Integer, Double> ring = new HashMap<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            List<Object> sent = packetsSent(p);
            if (!boss.isDeadOrDying() || boss.isRemoved()) return;
            // A deathFx effect runs in the boss's own tick; its packets reach the test player's connection a tick later,
            // its effects are there in this look already.
            int t = boss.deathTime - 1;
            int g = sounds(sent, net.minecraft.sounds.SoundEvents.GLASS_BREAK, boss), w = sounds(sent, net.minecraft.sounds.SoundEvents.WITHER_DEATH, boss);
            if (g > 0) halo.merge(t, g, Integer::sum);
            if (w > 0) collapse.merge(t, w, Integer::sum);
            for (double r : newRings(boss, seen)) ring.put(boss.deathTime, r);
        });
        h.runAfterDelay(5, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(7, () -> {
            CoreTests.eq(h, com.celestialascent.boss.BossScene.DEATH, boss.scene(), "dying");
            int length = plain ? CelestialBoss.DEATH_TICKS_PLAIN : CelestialBoss.DEATH_TICKS;
            CoreTests.eq(h, length, boss.sceneLength(), "the death's length");
            double speed = plain ? 1.75 : 1.0;
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + VoidSovereign.DEATH_COLLAPSE) / speed), boss.deathCollapseTick(),
                    "the implosion's tick");
            h.assertTrue(boss.deathCollapseTick() < length - 10, "the implosion well before the end: " + boss.deathCollapseTick());
            if (plain) restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        h.runAfterDelay(5 + (plain ? CelestialBoss.DEATH_TICKS_PLAIN : CelestialBoss.DEATH_TICKS) + 10, () -> {
            h.assertTrue(boss.isRemoved(), "removed after its death");
            double speed = plain ? 1.75 : 1.0;
            int haloAt = (int) Math.round(1 + (boss.mainBlendTicks() + VoidSovereign.DEATH_HALO) / speed);
            CoreTests.eq(h, Map.of(haloAt, 1), halo, "the halo's shatter (DEATH tick -> sounds)");
            CoreTests.eq(h, Map.of(boss.deathCollapseTick(), 1), collapse, "the implosion (DEATH tick -> sounds)");
            CoreTests.eq(h, Map.of(boss.deathCollapseTick(), (double) (float) VoidSovereign.DEATH_RING), ring, "the implosion's ring of void (DEATH tick -> radius)");
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects left once it is gone");
            clearAround(h, 16);
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ AI rules, hiding and a real fight

    /**
     * The ranged rule: arrows from 15 blocks away bring shadow_step, its gap closer, not the ward. The arrows come before
     * the Sovereign's own first pick (its global cooldown, 40 ticks).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void rangedCheeseBringsTheShadowStep(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 2.5));
        VoidSovereign boss = sovereign(h, new BlockPos(12, 1, 13), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        boss.setCooldown(boss.attack("shadow_step"), 0);
        boolean[] stepped = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("shadow_step")) stepped[0] = true;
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
            h.assertTrue(stepped[0], "the Sovereign answered with shadow_step");
            h.assertFalse(boss.isWarded(), "no ward when the gap closer could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A target hiding behind a wall: the hiding rule calls the Sovereign's answer, which steps it out of the shadows by
     * the target (shadow_step is on cooldown: the plain step), and breaks no block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void hidingTargetIsFoundFromTheShadows(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 1; z <= 15; z++) {
            for (int y = 2; y <= 8; y++) {
                BlockPos at = new BlockPos(6, y, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        VoidSovereign boss = sovereign(h, new BlockPos(11, 1, 8), 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        h.runAfterDelay(3, () -> h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player"));
        h.runAfterDelay(140, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.position().distanceTo(p.position()) < 6, "the Sovereign stepped out of the shadows by the player");
            for (BlockPos w : wall) h.assertTrue(h.getLevel().getBlockState(w).is(Blocks.STONE_BRICKS), "the wall stands at " + w);
            done(h, boss, p);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * A real fight on the Sovereign's own AI through all three stages (its wraiths and meteors included), with a collapse
     * and the abyssal throne forced on the way so the floor crumbles, then its death mid-throne: once the death scene
     * is over, the arena is exactly as before. In a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 800, batch = "sovereign_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Runnable undo = thickFloor(h);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        // A cleave or a blast takes more than a mock player's 20 health in one hit: with it dead the fight would stall.
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        VoidSovereign boss = sovereign(h, new BlockPos(8, 1, 9), 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        // Whether the floor changed at some point (a pit's edits may have ended by the fight's end: the forced collapse
        // can find the floor under the player open already, from one of the Sovereign's own, and leaves a pit one deep).
        boolean[] changed = {false};
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                if (boss.arena().count() > 0) changed[0] = true;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), boss.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300 && !boss.inScene()) boss.forceAttack("collapse", p);
                if (tick == 340) boss.setHealth(boss.getMaxHealth() * 0.3f);
                if (tick == 440 && !boss.inScene()) boss.forceAttack("abyssal_throne", p);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the Sovereign survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(boss.throneRunning(), "its throne runs");
            h.assertTrue(changed[0], "the floor changed during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            clearAround(h, 48);
            undo.run();
            h.succeed();
        });
    }

    /**
     * The Abyss's own cracking stone holds under a standing player inside a live Void Sovereign's arena (one fighting a
     * player): its floor is spared ({@code AbyssalStoneBlock.stepOn} schedules no crack), so the arena never changes
     * outside its record. Outside the arena's reach it is not; an idle Sovereign (one that never had a player as its
     * target, or without AI) spares nothing (two tests' Sovereigns a grid step apart must not spare each other's floor).
     * A short gap mid-fight without an enemy player as its target (here its player turns creative) keeps the spare for
     * {@link VoidSovereign#ARENA_GRACE} ticks, and only that long. Once the Sovereign is gone the stone cracks under a
     * player as ever. Test players have no physics: the step is called as an entity's move calls it. Timed by the
     * Sovereign's own ticks (it can start ticking late). In a batch of its own: a point beyond its arena's reach lies
     * within another test's, whose Sovereign may be fighting (it failed once so in phase 3 step B).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "sovereign_stone_arena")
    public static void abyssalStoneHoldsInALiveArena(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        VoidSovereign boss = sovereign(h, AT, 0);
        boss.setNoAi(true);
        BlockPos rel = new BlockPos(4, 1, 4);
        h.setBlock(rel, com.celestialascent.abyss.Abyss.ABYSSAL_STONE.get());
        BlockPos at = h.absolutePos(rel);
        net.minecraft.world.level.block.state.BlockState stone = h.getLevel().getBlockState(at);
        BlockPos far = at.offset(com.celestialascent.boss.ArenaEdits.RADIUS + 8, 0, 0);
        int[] step = {0}, mark = {0};
        long[] gapFrom = {0};
        h.onEachTick(() -> {
            ServerLevel level = h.getLevel();
            switch (step[0]) {
                case 0 -> { // it fights p (its AI on, p its target), but has not ticked so yet
                    if (h.getTick() < 2) return;
                    AiRuleTests.idle(boss); // it fights, but starts nothing in these ticks
                    boss.setNoAi(false);
                    boss.setTarget(p);
                    stone.getBlock().stepOn(level, at, stone, p);
                    h.assertFalse(level.getBlockTicks().hasScheduledTick(at, stone.getBlock()), "the arena's stone holds under the player");
                    h.assertTrue(AbyssalStoneBlock.sparedByAnArena(level, at), "spared inside the live arena");
                    h.assertFalse(AbyssalStoneBlock.sparedByAnArena(level, far), "not beyond its reach");
                    boss.setTarget(null);
                    h.assertFalse(AbyssalStoneBlock.sparedByAnArena(level, at), "an idle Sovereign (never a player as its target) spares nothing");
                    boss.setTarget(p);
                    boss.setNoAi(true);
                    h.assertFalse(AbyssalStoneBlock.sparedByAnArena(level, at), "nor one without AI");
                    boss.setNoAi(false);
                    mark[0] = boss.tickCount;
                    step[0] = 1;
                }
                case 1 -> { // a few of its ticks fighting p; then p turns creative: no enemy player as its target
                    if (boss.tickCount < mark[0] + 3) {
                        if (h.getTick() > 200) h.fail("the Sovereign never ticked");
                        return;
                    }
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    gapFrom[0] = level.getGameTime();
                    h.assertTrue(AbyssalStoneBlock.sparedByAnArena(level, at), "a gap without an enemy player mid-fight keeps the spare");
                    step[0] = 2;
                }
                case 2 -> { // well inside the grace, still spared
                    if (level.getGameTime() - gapFrom[0] < VoidSovereign.ARENA_GRACE - 10) return;
                    h.assertFalse(boss.getTarget() instanceof net.minecraft.world.entity.player.Player t && boss.isEnemy(t), "no enemy player as its target");
                    h.assertTrue(AbyssalStoneBlock.sparedByAnArena(level, at), (VoidSovereign.ARENA_GRACE - 10) + " ticks into the gap: still spared");
                    step[0] = 3;
                }
                case 3 -> { // the grace is over: no fight any more, nothing spared
                    if (level.getGameTime() - gapFrom[0] < VoidSovereign.ARENA_GRACE + 2) return;
                    h.assertFalse(AbyssalStoneBlock.sparedByAnArena(level, at), "past the grace the arena spares nothing");
                    done(h, boss);
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    stone.getBlock().stepOn(level, at, stone, p);
                    h.assertTrue(level.getBlockTicks().hasScheduledTick(at, stone.getBlock()), "without the Sovereign it cracks as ever");
                    level.getServer().getPlayerList().remove(p);
                    h.setBlock(rel, Blocks.STONE);
                    level.getBlockTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(at));
                    step[0] = 4;
                    h.succeed();
                }
                default -> {}
            }
        });
    }
}
