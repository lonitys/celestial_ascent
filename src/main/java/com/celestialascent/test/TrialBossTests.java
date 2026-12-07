package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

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
        TrialTestKit.addHeld(h.getLevel(), b); // its run holds it as it joins: no stale rush boss (Task 17)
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
