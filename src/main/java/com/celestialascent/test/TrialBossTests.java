package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.progress.Progress;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** The rush boss (B2b decision E): the short intro, no drops and no records at its death, the flag saved. One batch each. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialBossTests {
    private TrialBossTests() {}

    private static FrostTitan frost(GameTestHelper h, UUID run) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan b = Titans.FROST_TITAN.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 11.5));
        b.moveTo(at.x, at.y, at.z, 180, 0);
        b.setRushRun(run);
        b.setNoAi(true);
        TrialTestKit.addHeld(h, b); // its run holds it as it joins: no stale rush boss (Task 17)
        return b;
    }

    /** A rush boss plays the veterans' 40-tick intro, also when a player watching it never defeated it. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_intro", timeoutTicks = 100)
    public static void rushBossPlaysTheShortIntro(GameTestHelper h) {
        ServerPlayer newcomer = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 3.5));
        h.assertFalse(Progress.has(newcomer, AscensionWinTests.FROST), "the player never defeated it");
        FrostTitan b = frost(h, UUID.randomUUID());
        b.setNoAi(false); // its first AI step starts the intro
        h.assertTrue(b.inRush(), "a rush boss");
        h.succeedWhen(() -> {
            CoreTests.eq(h, BossScene.INTRO, b.scene(), "its intro plays");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, b.sceneLength(), "the veterans' short intro");
            b.discard();
        });
    }

    /** A rush boss's death pays nothing and records nothing: no loot, no splitters or trophy, no XP, no tier, no kill, no broadcast. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_death", timeoutTicks = 260)
    public static void rushBossDropsAndRecordsNothing(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        FrostTitan b = frost(h, UUID.randomUUID());
        b.skipIntro();
        b.setAscensionTier(AscensionTier.II);
        b.creditDamage(p, b.getMaxHealth() * 0.5f); // a full loot share, as in AscensionWinTests
        AscensionWinTests.kill(b);
        h.succeedWhen(() -> {
            h.assertTrue(b.isRemoved(), "the death scene is over");
            AABB around = new AABB(b.blockPosition()).inflate(24);
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, around).size(), "no item dropped");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).size(), "no XP dropped");
            CoreTests.eq(h, 0, AscensionWinTests.owned(h, p.getUUID(), s -> s.is(AscensionItems.SPLITTER.get())), "no splitter");
            CoreTests.eq(h, 0, AscensionProgress.highest(p, AscensionWinTests.FROST), "no tier won");
            h.assertFalse(AscensionProgress.hasTrophy(p, AscensionWinTests.FROST, AscensionTier.II), "no trophy claimed");
            h.assertFalse(Progress.has(p, AscensionWinTests.FROST), "no kill recorded");
            h.assertFalse(Bosses2Tests.received(p, "message.celestialascent.boss_defeated"), "no \"defeated\" broadcast");
        });
    }

    /**
     * An Ender Colossus at the test's middle, loaded straight into stage 1 without its intro; a rush boss of {@code run}
     * (held as it joins, {@link TrialTestKit#addHeld}) unless that is null. Discarded when the test ends.
     */
    private static EnderColossus colossus(GameTestHelper h, @Nullable UUID run) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus b = Empire.COLOSSUS.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("IntroDone", true);
        b.load(tag);
        Vec3 at = h.absoluteVec(new Vec3(8.5, 1, 8.5));
        b.moveTo(at.x, at.y, at.z, 180, 0);
        if (run != null) {
            b.setRushRun(run);
            TrialTestKit.addHeld(h, b);
        } else {
            h.getLevel().addFreshEntity(b);
        }
        TrialTestKit.afterTest(h, () -> {
            AiRuleTests.unpin(b);
            b.discard();
        });
        return b;
    }

    /** Every item and XP orb on the test's ground and round it: where a death's drops land. */
    private static AABB dropArea(GameTestHelper h) {
        return new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32);
    }

    /** The drops on the test's ground discarded when the test ends. */
    private static void clearDropsAfter(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> {
            for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, dropArea(h))) d.discard();
            for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, dropArea(h))) o.discard();
        });
    }

    /**
     * Final fix: the guards a rush Colossus calls (minor Sentinel Constructs) share its rush. They are not taken for stale
     * rush bosses as they join (TrialEvents.onJoin skips minor bosses: a guard is never its run's current boss), and one a
     * player kills on its own (not with its Colossus) drops nothing: no loot, no XP.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_guard_rush", timeoutTicks = 300)
    public static void rushColossusGuardDropsNothing(GameTestHelper h) {
        guardKilledByAPlayer(h, true);
    }

    /** Final fix, the other side: a plain Colossus's guard a player kills on its own drops its loot as before. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_guard_plain", timeoutTicks = 300)
    public static void plainColossusGuardDropsItsLoot(GameTestHelper h) {
        guardKilledByAPlayer(h, false);
    }

    /** A Colossus (a rush boss if {@code rush}) calls its guards at its stage change; a player who earned its loot kills one. */
    private static void guardKilledByAPlayer(GameTestHelper h, boolean rush) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 2.5));
        UUID run = rush ? UUID.randomUUID() : null;
        EnderColossus boss = colossus(h, run);
        BossClock clock = BossClock.of(h, boss);
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        clearDropsAfter(h);
        Supplier<List<SentinelConstruct>> guards = () -> level.getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(32),
                CelestialBoss::minorBoss);
        h.onEachTick(() -> { // as EnderColossusTests: the guards held still, its Riftlings taken away, the player kept whole
            p.setHealth(p.getMaxHealth());
            if (boss.isAlive()) boss.setTarget(p);
            for (SentinelConstruct g : guards.get()) if (g.isAlive()) g.setNoAi(true);
            for (BossMinion m : boss.minions()) m.discard();
        });
        SentinelConstruct[] killed = {null};
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(5 + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            List<SentinelConstruct> gs = guards.get();
            h.assertFalse(gs.isEmpty(), "the stage change called its guards, and they stayed");
            for (SentinelConstruct g : gs) CoreTests.eq(h, run, g.rushRun(), rush ? "a guard shares its Colossus's rush" : "a plain Colossus's guard is in no rush");
            SentinelConstruct g = gs.get(0);
            g.creditDamage(p, g.getMaxHealth()); // enough for its loot
            g.invulnerableTime = 0;
            g.hurt(level.damageSources().playerAttack(p), 1f); // a player hit it just now: its XP
            g.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(g.isDeadOrDying() && !g.diesWithParent(), "killed on its own, not with its Colossus");
            killed[0] = g;
        });
        h.succeedWhen(() -> {
            h.assertTrue(killed[0] != null && killed[0].isRemoved(), "the guard's death is over");
            int items = level.getEntitiesOfClass(ItemEntity.class, dropArea(h)).size();
            int orbs = level.getEntitiesOfClass(ExperienceOrb.class, dropArea(h)).size();
            if (rush) {
                CoreTests.eq(h, List.of(0, 0), List.of(items, orbs), "a rush guard drops nothing: items, XP orbs");
            } else {
                h.assertTrue(items > 0, "a plain guard drops its loot: " + items + " items");
            }
        });
    }

    /** Final fix: a Void Wraith of a rush Sovereign a player kills drops nothing: no loot, no XP. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_wraith_rush", timeoutTicks = 100)
    public static void rushSovereignWraithDropsNothing(GameTestHelper h) {
        wraithKilledByAPlayer(h, true);
    }

    /** Final fix, the other side: a plain Sovereign's wraith a player kills drops its XP as before. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_wraith_plain", timeoutTicks = 100)
    public static void plainSovereignWraithDropsItsXp(GameTestHelper h) {
        wraithKilledByAPlayer(h, false);
    }

    /** A Void Sovereign (a rush boss if {@code rush}, without AI) and a wraith of its own, which a player kills at once. */
    private static void wraithKilledByAPlayer(GameTestHelper h, boolean rush) {
        ServerLevel level = h.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 2.5)); // a wraith needs a player near (LANE-GUIDE §6)
        VoidSovereign s = Abyss.VOID_SOVEREIGN.get().create(level);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("IntroDone", true);
        s.load(tag);
        Vec3 at = h.absoluteVec(new Vec3(8.5, 1, 12.5));
        s.moveTo(at.x, at.y, at.z, 180, 0);
        s.setNoAi(true);
        if (rush) {
            s.setRushRun(UUID.randomUUID());
            TrialTestKit.addHeld(h, s);
        } else {
            level.addFreshEntity(s);
        }
        TrialTestKit.afterTest(h, s::discard);
        clearDropsAfter(h);
        VoidWraith w = Abyss.VOID_WRAITH.get().create(level);
        Vec3 wat = h.absoluteVec(new Vec3(4.5, 2, 6.5));
        w.moveTo(wat.x, wat.y, wat.z, 0, 0);
        w.setNoAi(true);
        w.setSovereign(s);
        h.assertTrue(level.addFreshEntity(w), "the Sovereign's wraith joins");
        w.hurt(level.damageSources().playerAttack(p), 1000f);
        h.assertTrue(w.isDeadOrDying(), "the player killed it");
        h.succeedWhen(() -> {
            h.assertTrue(w.isRemoved(), "its death is over");
            int items = level.getEntitiesOfClass(ItemEntity.class, dropArea(h)).size();
            int orbs = level.getEntitiesOfClass(ExperienceOrb.class, dropArea(h)).size();
            if (rush) {
                CoreTests.eq(h, List.of(0, 0), List.of(items, orbs), "a rush wraith drops nothing: items, XP orbs");
            } else {
                h.assertTrue(orbs > 0, "a plain wraith drops its XP: " + orbs + " orbs");
            }
        });
    }

    /** The rush flag is saved (NBT "RushRun"); a boss saved without it is no rush boss. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_save")
    public static void rushFlagIsSaved(GameTestHelper h) {
        UUID run = UUID.randomUUID();
        FrostTitan b = frost(h, run);
        CompoundTag saved = b.saveWithoutId(new CompoundTag());
        CoreTests.eq(h, run, saved.getUUID("RushRun"), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(saved);
        CoreTests.eq(h, run, back.rushRun(), "loaded");
        saved.remove("RushRun");
        FrostTitan plain = Titans.FROST_TITAN.get().create(h.getLevel());
        plain.load(saved);
        h.assertFalse(plain.inRush(), "a save without the flag: no rush boss");
        b.discard();
        h.succeed();
    }
}
