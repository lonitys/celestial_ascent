package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Boss minions (boss overhaul): the cap of {@link CelestialBoss#MAX_MINIONS} per boss, where they appear, the stage
 * hooks, the config switch, allies, death with the boss and despawning without it, and the Frost Shardling's swing.
 * The test floor's stone is at y 1: bosses stand in it (they cannot path there), minions on it at y 2. Most minions here
 * have no AI, so they stay where they are; the tests with a survival target run in their own batch, since minions and
 * bosses turn to the nearest survival player, which could be another test's.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class MinionTests {
    private MinionTests() {}

    private static final String BATCH = "boss_minions";

    /** A frost titan without an intro, standing in the floor at x, z. Not peaceful: minions despawn there, as monsters do. */
    private static CelestialBoss titan(GameTestHelper h, int x, int z) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(x, 1, z));
        boss.skipIntro();
        return boss;
    }

    /** Summons n minions of the boss and takes their AI away, so they stay put. */
    private static List<BossMinion> still(CelestialBoss boss, int n) {
        boss.summonMinions(n);
        List<BossMinion> out = boss.minions();
        for (BossMinion m : out) m.setNoAi(true);
        return out;
    }

    /** Height of the floor's top (the stone at y 1) in level coordinates. */
    private static double floorY(GameTestHelper h) {
        return h.absoluteVec(new Vec3(0, 2, 0)).y;
    }

    /** XP in the orbs within the box, merged orbs counted in full. */
    private static int xpIn(GameTestHelper h, AABB box) {
        int xp = 0;
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, box)) {
            CompoundTag tag = o.saveWithoutId(new CompoundTag());
            xp += o.getValue() * Math.max(1, tag.getInt("Count"));
        }
        return xp;
    }

    private static void clearDrops(GameTestHelper h, AABB box) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, box)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, box)) o.discard();
    }

    /** The test's own area, a little beyond its floor. */
    private static AABB area(GameTestHelper h) {
        return new AABB(h.absoluteVec(new Vec3(-1, 0, -1)), h.absoluteVec(new Vec3(17, 12, 17)));
    }

    // ------------------------------------------------------------------ summoning

    /**
     * At most four minions per boss: asking for ten makes four, asking again makes none, and a death makes room for one.
     * They stand on the floor 3 to 6 blocks from the boss, not inside blocks, belong to it, and play their spawn. A minor
     * boss never summons.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void minionCapHolds(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8);
        boss.setNoAi(true);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.summonMinions(10), "minions made of ten asked for");
            CoreTests.eq(h, 4, boss.minionCount(), "minions alive");
            CoreTests.eq(h, 0, boss.summonMinions(3), "minions made at the cap");
            for (BossMinion m : boss.minions()) {
                m.setNoAi(true);
                double d = boss.horizontalDistance(m);
                h.assertTrue(d >= CelestialBoss.MINION_MIN_DIST - 1e-6 && d <= CelestialBoss.MINION_MAX_DIST + 1e-6,
                        "a minion 3 to 6 blocks from the boss, was " + d);
                h.assertTrue(Math.abs(m.getY() - floorY(h)) < 1e-6, "a minion stands on the floor, at " + m.getY());
                h.assertTrue(h.getLevel().noCollision(m), "a minion is not inside blocks");
                h.assertTrue(boss.getUUID().equals(m.bossId()), "a minion knows its boss");
                h.assertTrue(m.isEmerging(), "a fresh minion plays its spawn");
                h.assertTrue(boss.isAlly(m), "a minion is its boss's ally");
                h.assertTrue(m.hasRestriction() && m.getRestrictCenter().equals(boss.blockPosition())
                        && m.getRestrictRadius() == BossMinion.LEASH, "a minion is leashed to its boss, not its altar");
            }
            boss.minions().get(0).kill();
        });
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, 3, boss.minionCount(), "minions alive after one died");
            CoreTests.eq(h, 1, boss.summonMinions(5), "minions made with room for one");
            CoreTests.eq(h, 4, boss.minionCount(), "minions alive");
            for (BossMinion m : boss.minions()) m.setNoAi(true);
            CelestialBoss minor = titan(h, 3, 3);
            minor.setNoAi(true);
            minor.setMinorBoss(true);
            CoreTests.eq(h, 0, minor.summonMinions(2), "minions a minor boss makes");
            minor.discard();
        });
        h.runAfterDelay(6, () -> {
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Minions only appear on safe ground: with every spot 3 to 6 blocks away inside solid stone none appear, and a boss
     * high above the floor (nothing to stand on within reach below) makes none either.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30, batch = BATCH)
    public static void minionsNeverInBlocksOrOverTheVoid(GameTestHelper h) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (Math.abs(x - 8) <= 1 && Math.abs(z - 8) <= 1) continue;
                for (int y = 2; y < 10; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
        CelestialBoss walled = titan(h, 8, 8);
        walled.setNoAi(true);
        CelestialBoss high = h.spawn(Titans.FROST_TITAN.get(), new Vec3(8.5, 30, 8.5));
        high.skipIntro();
        high.setNoAi(true);
        high.setNoGravity(true);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, 0, walled.summonMinions(4), "minions made with every spot inside stone");
            CoreTests.eq(h, 0, high.summonMinions(4), "minions made with no ground below");
            walled.discard();
            high.discard();
            h.succeed();
        });
    }

    /**
     * The stage hooks: at the start of the stage change to stage 2 the boss calls two minions, at the start of the one
     * to stage 3 three more, still at most four alive. A minor boss calls none.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = BATCH)
    public static void minionsArriveOnStageChange(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8);
        BossClock clock = BossClock.of(h, boss);
        CelestialBoss minor = titan(h, 2, 2);
        minor.setMinorBoss(true);
        clock.at(2, () -> {
            boss.setHealth(boss.getMaxHealth() * 0.6f);
            minor.setHealth(minor.getMaxHealth() * 0.6f);
        });
        clock.at(4, () -> {
            h.assertTrue(boss.inTransition(), "the boss changes stage");
            CoreTests.eq(h, 2, boss.minionCount(), "minions at the start of stage 2");
            for (BossMinion m : boss.minions()) m.setNoAi(true);
            h.assertTrue(minor.inTransition(), "the minor boss changes stage");
            CoreTests.eq(h, 0, minor.minionCount(), "minions of a minor boss");
        });
        clock.at(4 + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the first stage change is over");
            CoreTests.eq(h, 2, boss.minionCount(), "minions before stage 3");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(4 + CelestialBoss.TRANSITION_TICKS + 7, () -> {
            h.assertTrue(boss.inTransition() && boss.phase() == 2, "the boss changes to stage 3");
            CoreTests.eq(h, CelestialBoss.MAX_MINIONS, boss.minionCount(), "minions at the start of stage 3 (2 + 3, capped)");
            boss.discard();
            minor.discard();
            h.succeed();
        });
    }

    /**
     * A boss removed for good (discarded) takes its minions at once; one unloaded with its chunk leaves them, and they
     * leave on their own within a second, since their boss is not loaded. A minion whose boss is nowhere goes too.
     * "Within a second" holds where the chunks round the boss have their entities loaded; where one of them is still
     * loading (the GameTest grid loads entities in wall-clock time), the minion waits for its boss as after a restart, up
     * to {@link BossMinion#MAX_MISSED_CHECKS} checks: the test gives it that long (it failed once on a fixed second).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 180, batch = BATCH)
    public static void minionsDespawnWithoutBoss(GameTestHelper h) {
        CelestialBoss discarded = titan(h, 5, 5), unloaded = titan(h, 11, 11);
        discarded.setNoAi(true);
        unloaded.setNoAi(true);
        List<BossMinion> first = new ArrayList<>(), second = new ArrayList<>();
        BossMinion[] orphan = {null};
        h.runAfterDelay(2, () -> {
            first.addAll(still(discarded, 2));
            second.addAll(still(unloaded, 2));
            CoreTests.eq(h, 2, first.size(), "minions of the discarded boss");
            CoreTests.eq(h, 2, second.size(), "minions of the unloaded boss");
            BossMinion o = Titans.FROST_SHARDLING.get().create(h.getLevel());
            Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 2.5));
            o.moveTo(at.x, at.y, at.z, 0, 0);
            o.setBoss(UUID.randomUUID());
            o.setNoAi(true);
            h.getLevel().addFreshEntity(o);
            orphan[0] = o;
        });
        h.runAfterDelay(4, () -> {
            discarded.discard();
            for (BossMinion m : first) {
                h.assertTrue(m.isRemoved() && m.getRemovalReason() == Entity.RemovalReason.DISCARDED,
                        "a minion is discarded with its boss, " + m.getRemovalReason());
            }
            unloaded.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            for (BossMinion m : second) h.assertFalse(m.isRemoved(), "a chunk unload of the boss does not discard its minions");
        });
        h.succeedWhen(() -> {
            h.assertTrue(h.getTick() > 4 && !second.isEmpty() && orphan[0] != null, "the bosses are gone");
            for (BossMinion m : second) h.assertTrue(m.isRemoved(), "a minion whose boss is not loaded leaves");
            h.assertTrue(orphan[0].isRemoved(), "a minion whose boss is nowhere leaves");
            h.assertTrue(h.getTick() <= 4 + (BossMinion.MAX_MISSED_CHECKS + 1) * BossMinion.BOSS_CHECK_TICKS + 2, "within its checks, at " + h.getTick());
        });
    }

    /**
     * A saved minion loaded before its boss (a restart: its chunk loads first) waits for it while the boss's chunk is not
     * loaded: it remembers where its boss was and is leashed there at once, and stays through several checks; when its
     * boss appears it keeps it and its leash moves to the boss. A minion whose boss never comes back leaves after
     * {@link BossMinion#MAX_MISSED_CHECKS} checks in a row.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = BATCH)
    public static void minionWaitsForItsBossAfterALoad(GameTestHelper h) {
        UUID bossId = UUID.randomUUID();
        // Where the bosses were when the minions were saved: a chunk far away, not loaded.
        BlockPos far = BlockPos.containing(h.absoluteVec(new Vec3(8, 2, 3000)));
        BossMinion waits = loadedMinion(h, bossId, far, new Vec3(4.5, 2, 4.5));
        BossMinion lost = loadedMinion(h, UUID.randomUUID(), far, new Vec3(12.5, 2, 4.5));
        h.assertTrue(waits.hasRestriction() && waits.getRestrictCenter().equals(far) && waits.getRestrictRadius() == BossMinion.LEASH,
                "a loaded minion is leashed where its boss was, " + waits.getRestrictCenter());
        h.assertFalse(h.getLevel().areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(far)), "the boss's chunk is not loaded");
        CelestialBoss[] boss = {null};
        int arrives = 3 * BossMinion.BOSS_CHECK_TICKS + 5;
        h.runAfterDelay(arrives, () -> {
            h.assertFalse(waits.isRemoved(), "a minion waits for its boss while the boss's chunk is not loaded");
            h.assertFalse(lost.isRemoved(), "so does the other one, for now");
            CelestialBoss b = Titans.FROST_TITAN.get().create(h.getLevel());
            b.setUUID(bossId);
            Vec3 at = h.absoluteVec(new Vec3(8.5, 1, 11.5));
            b.moveTo(at.x, at.y, at.z, 0, 0);
            b.skipIntro();
            b.setNoAi(true);
            h.getLevel().addFreshEntity(b);
            boss[0] = b;
        });
        h.runAfterDelay(arrives + BossMinion.BOSS_CHECK_TICKS + 2, () -> {
            h.assertFalse(waits.isRemoved(), "the minion keeps the boss that came back");
            CoreTests.eq(h, boss[0].blockPosition(), waits.getRestrictCenter(), "the leash follows the boss");
        });
        int gone = BossMinion.MAX_MISSED_CHECKS * BossMinion.BOSS_CHECK_TICKS;
        h.runAfterDelay(gone - 8, () -> h.assertFalse(lost.isRemoved(), "a minion is not given up before its last check"));
        h.runAfterDelay(gone + 3, () -> {
            h.assertTrue(lost.isRemoved(), "a minion whose boss never came back leaves after " + BossMinion.MAX_MISSED_CHECKS + " checks");
            h.assertFalse(waits.isRemoved(), "the minion with its boss stays");
            boss[0].discard();
            h.assertTrue(waits.isRemoved(), "and goes with it");
            h.succeed();
        });
    }

    /** A Frost Shardling as it comes out of a save: of the boss with that UUID, last seen at {@code bossPos}; no AI. */
    private static BossMinion loadedMinion(GameTestHelper h, UUID bossId, BlockPos bossPos, Vec3 relative) {
        BossMinion m = Titans.FROST_SHARDLING.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(relative);
        m.moveTo(at.x, at.y, at.z, 0, 0);
        CompoundTag tag = m.saveWithoutId(new CompoundTag());
        tag.putUUID("Boss", bossId);
        tag.put("BossPos", net.minecraft.nbt.NbtUtils.writeBlockPos(bossPos));
        tag.putBoolean("NoAI", true);
        m.load(tag);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /**
     * Minions only appear where the boss can see: walled in by a ring of stone higher than its eyes, a boss calls none
     * (every spot beyond the wall is free ground), and with the wall gone it calls them.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30, batch = BATCH)
    public static void minionsNeedLineOfSight(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int x = 6; x <= 10; x++) {
            for (int z = 6; z <= 10; z++) {
                if (x != 6 && x != 10 && z != 6 && z != 10) continue;
                for (int y = 2; y <= 7; y++) wall.add(new BlockPos(x, y, z));
            }
        }
        for (BlockPos p : wall) h.setBlock(p, Blocks.STONE);
        CelestialBoss boss = titan(h, 8, 8);
        boss.setNoAi(true);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, 0, boss.summonMinions(4), "minions made behind a wall");
            for (BlockPos p : wall) h.setBlock(p, Blocks.AIR);
            CoreTests.eq(h, 2, boss.summonMinions(2), "minions made with the wall gone");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The stage change's shockwave pushes everyone around the boss back, but not its own minions: a pig is pushed, the
     * minions stay put.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void shockwaveSparesMinions(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8);
        BossClock clock = BossClock.of(h, boss);
        List<BossMinion> mine = new ArrayList<>();
        net.minecraft.world.entity.animal.Pig pig = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 3.5));
        pig.setNoAi(true);
        clock.at(2, () -> {
            for (var a : boss.moveset()) boss.setCooldown(a, 10_000);
            mine.addAll(still(boss, 2));
            CoreTests.eq(h, 2, mine.size(), "minions before the stage change");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(4, () -> {
            h.assertTrue(boss.inTransition(), "the boss changes stage");
            h.assertTrue(pig.getDeltaMovement().horizontalDistanceSqr() > 0.5, "the shockwave pushes the pig, " + pig.getDeltaMovement());
            for (BossMinion m : mine) h.assertTrue(m.getDeltaMovement().lengthSqr() < 1e-9, "the shockwave spares a minion, " + m.getDeltaMovement());
            boss.discard();
            pig.discard();
            h.succeed();
        });
    }

    /**
     * The boss's helper for attacks that push, freeze or debuff directly ({@link CelestialBoss#enemiesIn}): a survival
     * player and a pig are in it; the boss, its minions, another boss, a creative player and a spectator are not. The
     * radius form leaves out what is in the box but beyond the radius. In a batch of its own (real players).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30, batch = "boss_minion_enemies")
    public static void enemiesInLeavesOutAllies(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8), other = titan(h, 13, 13);
        boss.setNoAi(true);
        other.setNoAi(true);
        ServerPlayer survival = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 8.5));
        ServerPlayer spectator = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 8.5));
        spectator.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        ServerPlayer creative = h.makeMockServerPlayerInLevel();
        creative.moveTo(h.absoluteVec(new Vec3(8.5, 2, 4.5)));
        net.minecraft.world.entity.animal.Pig near = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 12.5));
        net.minecraft.world.entity.animal.Pig corner = h.spawn(EntityType.PIG, new Vec3(14.5, 2, 2.5));
        near.setNoAi(true);
        corner.setNoAi(true);
        h.runAfterDelay(2, () -> {
            List<BossMinion> mine = still(boss, 2);
            AABB box = new AABB(boss.position(), boss.position()).inflate(7);
            List<net.minecraft.world.entity.LivingEntity> in = boss.enemiesIn(box);
            h.assertTrue(in.contains(survival) && in.contains(near) && in.contains(corner), "a survival player and the pigs are enemies, " + in);
            h.assertFalse(in.contains(boss) || in.contains(other) || in.contains(creative) || in.contains(spectator),
                    "no bosses, creative players or spectators, " + in);
            for (BossMinion m : mine) h.assertFalse(in.contains(m), "no minion of its own");
            List<net.minecraft.world.entity.LivingEntity> round = boss.enemiesIn(boss.position(), 6);
            h.assertTrue(round.contains(near) && round.contains(survival), "the near pig and the player are within 6, " + round);
            h.assertFalse(round.contains(corner), "the corner pig is in the box but not within 6");
            boss.discard();
            other.discard();
            near.discard();
            corner.discard();
            h.getLevel().getServer().getPlayerList().remove(survival);
            h.getLevel().getServer().getPlayerList().remove(spectator);
            h.getLevel().getServer().getPlayerList().remove(creative);
            h.succeed();
        });
    }

    /**
     * The boss dies, so do its minions: at once, dying (their death plays), gone a second later, dropping no loot and no
     * XP, even one a player hit just before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void minionsDieWithBoss(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8);
        boss.setNoAi(true);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        List<BossMinion> minions = new ArrayList<>();
        h.runAfterDelay(2, () -> {
            minions.addAll(still(boss, 3));
            CoreTests.eq(h, 3, minions.size(), "minions summoned");
            clearDrops(h, area(h));
            minions.get(0).hurt(minions.get(0).damageSources().playerAttack(p), 1);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(boss.isDeadOrDying(), "the boss is dying");
            for (BossMinion m : minions) {
                h.assertTrue(m.isDeadOrDying() && !m.isRemoved(), "a minion dies with its boss and plays its death");
            }
            CoreTests.eq(h, 0, boss.minionCount(), "minions alive after the boss died");
            CoreTests.eq(h, 0, xpIn(h, area(h)), "XP as minions die with their boss");
        });
        h.runAfterDelay(2 + 25, () -> {
            for (BossMinion m : minions) h.assertTrue(m.isRemoved(), "a dead minion is gone after its death");
            CoreTests.eq(h, 0, xpIn(h, area(h)), "XP from minions that died with their boss");
            CoreTests.eq(h, List.of(), h.getLevel().getEntitiesOfClass(ItemEntity.class, area(h)), "drops from minions that died with their boss");
            boss.discard(); // before its own loot at the end of its death scene
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    /** A minion a player kills gives 5 XP and drops nothing. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void minionGivesXpNoLoot(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8);
        boss.setNoAi(true);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        BossMinion[] m = {null};
        h.runAfterDelay(2, () -> {
            m[0] = still(boss, 1).get(0);
            clearDrops(h, area(h));
            m[0].hurt(m[0].damageSources().playerAttack(p), 1000);
            h.assertTrue(m[0].isDeadOrDying(), "the minion dies");
            // Counted at once: the player would draw the orbs in and take them.
            CoreTests.eq(h, BossMinion.XP, xpIn(h, area(h)), "XP from a minion a player killed");
            CoreTests.eq(h, 5, BossMinion.XP, "a minion's XP");
            CoreTests.eq(h, List.of(), h.getLevel().getEntitiesOfClass(ItemEntity.class, area(h)), "drops from a minion");
        });
        h.runAfterDelay(4 + 22, () -> {
            h.assertTrue(m[0].isRemoved(), "the dead minion is gone");
            clearDrops(h, area(h));
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ allies

    /**
     * Allies never hurt each other, in both directions: the boss's area hit and single hit leave its minions alone (no
     * damage, no push, no harmful effect), a minion's hit and its arrow leave its boss alone (no damage, no poise, no
     * ranged evidence), and minions do not hurt each other. A minion of another boss is no ally, and the boss hurts it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30, batch = BATCH)
    public static void alliesDontHurtEachOther(GameTestHelper h) {
        CelestialBoss boss = titan(h, 8, 8), other = titan(h, 2, 13);
        boss.setNoAi(true);
        other.setNoAi(true);
        h.runAfterDelay(2, () -> {
            List<BossMinion> mine = still(boss, 2);
            BossMinion a = mine.get(0), b = mine.get(1), foreign = still(other, 1).get(0);
            h.assertTrue(boss.isAlly(a) && boss.isAlly(b) && !boss.isAlly(foreign), "the boss's allies are its own minions");
            h.assertTrue(a.isAlly(boss) && a.isAlly(b) && !a.isAlly(foreign) && !a.isAlly(other), "a minion's allies are its boss and its siblings");
            float foreignHealth = foreign.getHealth();

            float health = a.getHealth();
            boss.hitArea(a.position(), 3, 20, 1.5);
            boss.hitTarget(a, 20);
            CoreTests.eq(h, health, a.getHealth(), "a minion's health after its boss's hits");
            h.assertTrue(a.getDeltaMovement().lengthSqr() < 1e-9, "no push from its boss's area hit, " + a.getDeltaMovement());
            a.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), boss);
            h.assertFalse(a.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "its boss's chill does not slow a minion");

            float bossHealth = boss.getHealth();
            boss.invulnerableTime = 0;
            h.assertFalse(boss.hurt(boss.damageSources().mobAttack(a), 10), "a minion's hit on its boss is ignored");
            h.assertFalse(a.doHurtTarget(boss), "a minion does not attack its boss");
            Arrow arrow = new Arrow(h.getLevel(), a, new ItemStack(Items.ARROW), null);
            h.assertFalse(boss.hurt(boss.damageSources().arrow(arrow, a), 10), "a minion's arrow on its boss is ignored");
            arrow.discard();
            CoreTests.eq(h, bossHealth, boss.getHealth(), "the boss's health after its minions' hits");
            CoreTests.eq(h, 0f, boss.poise(), "poise from minions");
            CoreTests.eq(h, 0, boss.ai().projectileHits(), "ranged evidence from minions");

            float sibling = b.getHealth();
            h.assertFalse(a.hitTarget(b, 10), "a minion does not hit its sibling");
            h.assertFalse(b.hurt(b.damageSources().mobAttack(a), 10), "a sibling's hit is ignored");
            CoreTests.eq(h, sibling, b.getHealth(), "a minion's health after its sibling's hits");

            foreign.invulnerableTime = 0;
            boss.hitTarget(foreign, 4);
            h.assertTrue(foreign.getHealth() < foreignHealth, "the boss hurts another boss's minion");
            boss.discard();
            other.discard();
            h.succeed();
        });
    }

    /**
     * A minion's projectile is an ally's (the Frost Shardling has none of its own, so an arrow it owns): the ward lets it
     * through instead of sending it back, it stays the minion's, and it neither hurts the boss nor adds poise or ranged
     * evidence.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void minionProjectilesNotReflected(GameTestHelper h) {
        CelestialBoss boss = titan(h, 12, 8);
        boss.setNoAi(true);
        BossMinion[] m = {null};
        Arrow[] arrow = {null};
        float[] health = {0};
        h.runAfterDelay(2, () -> {
            m[0] = still(boss, 1).get(0);
            Vec3 aside = h.absoluteVec(new Vec3(3.5, 2, 2.5)); // out of the arrow's way
            m[0].moveTo(aside.x, aside.y, aside.z, 0, 0);
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            health[0] = boss.getHealth();
            Arrow a = new Arrow(h.getLevel(), m[0], new ItemStack(Items.ARROW), null);
            a.setPos(h.absoluteVec(new Vec3(6.5, 3.5, 8.5)));
            a.shoot(1, 0, 0, 2.0f, 0);
            h.getLevel().addFreshEntity(a);
            arrow[0] = a;
            h.assertTrue(boss.isAlly(a), "a minion's arrow is an ally");
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(arrow[0].getOwner() == m[0], "the ward did not take the minion's arrow, owner " + arrow[0].getOwner());
            CoreTests.eq(h, health[0], boss.getHealth(), "the boss's health after its minion's arrow");
            CoreTests.eq(h, 0f, boss.poise(), "poise from a minion's arrow");
            CoreTests.eq(h, 0, boss.ai().projectileHits(), "ranged evidence from a minion's arrow");
            arrow[0].discard();
            boss.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ config

    /** The config before minionsOffInConfig changed it, or null. */
    private static Boolean minionsBefore;

    /** After the minions-off batch, however its test ended (a timeout too): the config is back as it was. */
    @AfterBatch(batch = "boss_minions_off")
    public static void restoreMinions(ServerLevel level) {
        if (minionsBefore != null) ModConfig.BOSS_MINIONS.set(minionsBefore);
        minionsBefore = null;
    }

    /** {@code fights.bossMinions=false}: no minions, neither asked for nor at a stage change. In a batch of its own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "boss_minions_off")
    public static void minionsOffInConfig(GameTestHelper h) {
        boolean before = ModConfig.BOSS_MINIONS.get();
        minionsBefore = before;
        Runnable restore = () -> ModConfig.BOSS_MINIONS.set(before);
        ModConfig.BOSS_MINIONS.set(false);
        CelestialBoss boss = titan(h, 8, 8);
        BossClock clock = BossClock.of(h, boss);
        clock.at(2, () -> restoring(restore, () -> {
            h.assertFalse(CelestialBoss.minionsEnabled(), "minions are off");
            CoreTests.eq(h, 0, boss.summonMinions(3), "minions made with minions off");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        }));
        clock.at(5, () -> {
            restore.run();
            h.assertTrue(boss.inTransition(), "the boss changes stage");
            CoreTests.eq(h, 0, boss.minionCount(), "minions at a stage change with minions off");
            boss.discard();
            h.succeed();
        });
    }

    /** Runs a check of a test that changed the config, putting the config back if the check fails. */
    private static void restoring(Runnable restore, Runnable check) {
        try {
            check.run();
        } catch (RuntimeException e) {
            restore.run();
            throw e;
        }
    }

    // ------------------------------------------------------------------ the Frost Shardling in a fight

    /**
     * The Frost Shardling's swing: once its spawn is over it walks to a survival player, winds up and hits on its impact
     * tick (not before), for 5 times the boss damage multiplier, and slows the player. In a batch of its own: the
     * survival player would draw the other tests' minions and bosses.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "boss_minion_combat")
    public static void shardlingSwingsAndSlows(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        CelestialBoss boss = titan(h, 13, 13);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        BossMinion[] m = {null};
        long[] swungAt = {-1}, hitAt = {-1}, emergedAt = {-1};
        float[] lost = {0};
        // A new player cannot be hurt for its first 60 ticks: the minion comes after that.
        h.runAfterDelay(62, () -> {
            CoreTests.eq(h, 1, boss.summonMinions(1), "the minion appears");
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
            h.assertTrue(hitAt[0] > 0, "the shardling hit the player");
            h.assertTrue(swungAt[0] >= emergedAt[0] && emergedAt[0] >= 62 + BossMinion.SPAWN_TICKS,
                    "no swing during its spawn: emerged at " + emergedAt[0] + ", swung at " + swungAt[0]);
            CoreTests.eq(h, (long) m[0].attackImpactTick(), hitAt[0] - swungAt[0], "ticks from the swing to the hit");
            float want = (float) (5 * ModConfig.BOSS_DAMAGE_MULT.get());
            h.assertTrue(Math.abs(lost[0] - want) < 0.01f, "the hit took " + lost[0] + ", expected " + want);
            h.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the hit slows the player");
            h.assertTrue(p.getLastDamageSource() != null && p.getLastDamageSource().getEntity() == m[0], "the shardling dealt it");
            boss.discard();
            h.getLevel().getServer().getPlayerList().remove(p);
        });
    }
}
