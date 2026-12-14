package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.progress.Constellations;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** B3a Task 6: the First Ascendant's identity, his stages, the temporary end at 40 %, his run link and The Crown. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FirstAscendantTests {
    private FirstAscendantTests() {}

    static final String SKELETON = "b3a_skeleton";
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");

    /** Great-circle distance in degrees between two stars given as {azimuth, altitude} in degrees. */
    static double angle(float[] a, float[] b) {
        double az1 = Math.toRadians(a[0]), al1 = Math.toRadians(a[1]), az2 = Math.toRadians(b[0]), al2 = Math.toRadians(b[1]);
        double cos = Math.sin(al1) * Math.sin(al2) + Math.cos(al1) * Math.cos(al2) * Math.cos(az1 - az2);
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
    }

    /** He is the ladder's last boss with his provisional row, his drops, his summon, his tag, his colour and The Crown; the Great Rush leaves him out in B3a. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON)
    public static void heJoinsTheLadder(GameTestHelper h) {
        List<String> ladder = BossReference.BOSSES;
        CoreTests.eq(h, ladder.size() - 1, ladder.indexOf("first_ascendant"), "the last of the ladder");
        CoreTests.eq(h, ladder.size() - 2, ladder.indexOf("void_sovereign"), "right after the Void Sovereign");
        BossReference.Row row = BossReference.row("first_ascendant");
        h.assertTrue(row != null, "his reference row");
        DifficultyWiringTests.near(h, 22, row.typicalHit(), 1e-9, "typical hit 22 (decision E5)");
        CoreTests.eq(h, 12000, row.targetTicks(), "target length 12 000 ticks, provisional (decision E12)");
        CoreTests.eq(h, "celestialascent:ascendant_chestplate", row.armor().get(1).id(), "the Ascendant set");
        CoreTests.eq(h, "celestialascent:stellar_sword", row.weapons().get(0).id(), "Stellar weapons");

        BossDrops.Entry drops = BossDrops.of(Ascendant.FIRST_ASCENDANT.get()).orElseThrow();
        CoreTests.eq(h, Ascendant.SPARK_OF_THE_FIRST.get(), drops.drops().get(0).item().get().asItem(), "the Spark of the First");
        CoreTests.eq(h, 1, drops.drops().get(0).min(), "one Spark");
        CoreTests.eq(h, 1, drops.drops().get(0).max(), "always one Spark");
        CoreTests.eq(h, Economy.coin(CoinTier.VOID), drops.drops().get(1).item().get().asItem(), "Void Asters");
        CoreTests.eq(h, 2, drops.drops().get(1).min(), "two to three Void Asters");
        CoreTests.eq(h, 3, drops.drops().get(1).max(), "two to three Void Asters");
        h.assertTrue(drops.book() != null, "a book chance as every boss has");

        BossSummons.Summon summon = BossSummons.all().stream().filter(s -> s.type().get() == Ascendant.FIRST_ASCENDANT.get())
                .findFirst().orElseThrow();
        CoreTests.eq(h, List.of(Abyss.ASCENSION_ALTAR.get().asItem(), Ascendant.ZENITH_SIGIL.get()),
                summon.inputs().stream().map(s -> s.get().getItem()).toList(), "the Ascension Altar and a Zenith Sigil");
        CoreTests.eq(h, "jei.celestialascent.where.zenith", summon.whereKey(), "in the Zenith");

        h.assertTrue(Ascendant.FIRST_ASCENDANT.get().is(Weapons.BOSSES), "in the boss tag (Celestial Bane; run runData?)");
        CoreTests.eq(h, 0xF2D58A, CelestialBoss.accentColor("first_ascendant"), "pale gold (decision E4d)");
        CoreTests.eq(h, 0x963CFF, CelestialBoss.accentColor("void_sovereign"), "the ten keep their colours");
        CoreTests.eq(h, 0x7FE6F5, CelestialBoss.accentColor("frost_titan"), "the ten keep their colours");
        h.assertFalse(Rush.GREAT.bosses().contains(ID), "the Great Rush leaves him out in B3a (B3b builds his act)");

        Constellations.Entry crown = Constellations.ALL.stream().filter(c -> c.boss().equals(ID)).findFirst().orElseThrow();
        CoreTests.eq(h, "crown", crown.key(), "The Crown");
        CoreTests.eq(h, Attributes.MAX_HEALTH, crown.attribute(), "maximum health");
        DifficultyWiringTests.near(h, 4, crown.amount(), 1e-9, "+4, two hearts");
        CoreTests.eq(h, AttributeModifier.Operation.ADD_VALUE, crown.op(), "added");
        CoreTests.eq(h, 0xF2D58A, crown.color(), "gold");
        for (Constellations.Entry other : Constellations.ALL) {
            if (other == crown) continue;
            for (float[] a : crown.stars()) {
                for (float[] b : other.stars()) {
                    double d = angle(a, b);
                    h.assertTrue(d >= 5, "The Crown's star " + Arrays.toString(a) + " is " + d + " degrees from " + other.key()
                            + "'s " + Arrays.toString(b) + " (at least 5)");
                }
            }
        }
        h.succeed();
    }

    /** Four thresholds, five stages, his body and colour; the ten keep their two thresholds. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON)
    public static void hisStagesAndBar(GameTestHelper h) {
        float[] his = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 4, his.length, "four thresholds, five stages");
        float[] want = {0.85f, 0.70f, 0.55f, 0.40f};
        for (int i = 0; i < 4; i++) DifficultyWiringTests.near(h, want[i], his[i], 1e-6, "threshold " + i);
        h.assertTrue(Arrays.equals(CelestialBoss.STAGES, CelestialBoss.stagesOf("frost_titan")), "the ten keep 66 % and 33 %");
        his[0] = 0.5f;
        DifficultyWiringTests.near(h, 0.85, CelestialBoss.stagesOf("first_ascendant")[0], 1e-6, "a copy: callers cannot change his stages");
        float[] t = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 0, CelestialBoss.phaseFor(0.86f, t), "the Elements above 85 %");
        CoreTests.eq(h, 1, CelestialBoss.phaseFor(0.80f, t), "the Ender below 85 %");
        CoreTests.eq(h, 2, CelestialBoss.phaseFor(0.60f, t), "the Stars below 70 %");
        CoreTests.eq(h, 3, CelestialBoss.phaseFor(0.45f, t), "the Void below 55 %");
        CoreTests.eq(h, 4, CelestialBoss.phaseFor(0.40f, t), "the break at 40 %");
        // The stage banner's and the TRANSITION card's numeral: the client's BossBarOverlay.roman delegates to
        // AscensionTier.roman, so his five stages read I to V (the Void realm's card IV, not III again).
        String[] numerals = {"I", "II", "III", "IV", "V"};
        CoreTests.eq(h, numerals.length, t.length + 1, "a numeral for each of his stages");
        for (int n = 1; n <= t.length + 1; n++) CoreTests.eq(h, numerals[n - 1], AscensionTier.roman(n), "stage " + n + "'s numeral");

        FirstAscendant k = (FirstAscendant) h.spawn(Ascendant.FIRST_ASCENDANT.get(), new BlockPos(8, 2, 8));
        try {
            k.setNoAi(true);
            DifficultyWiringTests.near(h, 4000, k.getAttributeBaseValue(Attributes.MAX_HEALTH), 1e-9, "base health 4000");
            DifficultyWiringTests.near(h, 4000, k.baseMaxHealth(), 1e-9, "base health 4000");
            DifficultyWiringTests.near(h, 0.9, k.getBbWidth(), 1e-6, "0.9 wide");
            DifficultyWiringTests.near(h, 3.0, k.getBbHeight(), 1e-6, "3 high");
            CoreTests.eq(h, 0xF2D58A, k.stageColor(), "his bar, banner and zones in pale gold");
            CoreTests.eq(h, null, k.ownMinionType(), "no boss minions: his echoes are his own (Task 15)");
            DifficultyWiringTests.near(h, 1, k.stageSize(), 1e-9, "no stage growth (decision E4h): the knight's scale, 1");
            DifficultyWiringTests.near(h, 1, k.stageScale(0), 1e-9, "no stage growth (decision E4h): the knight's scale, 1");
        } finally {
            k.discard();
        }
        h.succeed();
    }

    /** B3a's temporary end: a hit that takes him to 40 % or below kills him with the DEATH scene, credited to its dealer. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void theBreakEndsTheFight(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 3, new BlockPos(8, 2, 8));
        try {
            k.retune(BossTuning.legacy().withPerPlayer(0)); // no safety net to hold the blow back
            k.setHealth(k.getMaxHealth() * 0.60f);
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f); // the 8 % cap: 60 % to above 50 %
            h.assertFalse(k.isDeadOrDying(), "a hit that stays above 40 % is a hit");
            k.setHealth(k.getMaxHealth() * 0.43f);
            k.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20); // absorption hearts must not keep him up after the blow
            k.setAbsorptionAmount(20);
            DifficultyWiringTests.near(h, 20, k.getAbsorptionAmount(), 1e-6, "20 absorption before the blow");
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f); // the 8 % cap: 43 % to below 40 %
            h.assertTrue(k.isDeadOrDying(), "a hit past 40 % kills him (B3a's temporary end), his absorption too; health share "
                    + k.getHealth() / k.getMaxHealth() + ", absorption " + k.getAbsorptionAmount());
            CoreTests.eq(h, BossScene.DEATH, k.scene(), "with the normal DEATH scene");
            CoreTests.eq(h, 3, k.phase(), "no stage 5: no TRANSITION began");
            CoreTests.eq(h, p, k.getKillCredit(), "credited to the player who dealt the blow");
        } finally {
            k.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Health set below 40 % some other way (a command) ends the fight at his next AI step, without stage 5. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void aHealthSetBelowTheBreakEndsHimToo(GameTestHelper h) {
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 3, new BlockPos(8, 2, 8));
        TrialTestKit.afterTest(h, k::discard);
        k.setHealth(k.getMaxHealth() * 0.3f);
        k.setNoAi(false);
        h.runAfterDelay(3, () -> {
            h.assertTrue(k.isDeadOrDying(), "his next AI step ends the fight");
            CoreTests.eq(h, BossScene.DEATH, k.scene(), "the DEATH scene, not a TRANSITION");
            CoreTests.eq(h, 3, k.phase(), "never stage 5 (index 4) in B3a");
            h.succeed();
        });
    }

    /** His run link is his own saved field, not rushRun; a knight whose run is gone is discarded as he joins (decision E9). */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void runIdIsSavedAndAStaleKnightIsDiscarded(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, k::discard);
        CoreTests.eq(h, null, k.runId(), "a summoned knight has no run");
        CoreTests.eq(h, null, TrialRuns.runLink(k), "and no link");
        k.setRunId(id);
        CoreTests.eq(h, id, TrialRuns.runLink(k), "his own link");
        CoreTests.eq(h, null, k.rushRun(), "not a rush boss: rushRun stays empty");
        h.assertFalse(k.inRush(), "so he keeps his loot and records");
        CompoundTag tag = k.saveWithoutId(new CompoundTag());
        FirstAscendant loaded = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, loaded::discard);
        loaded.load(tag);
        CoreTests.eq(h, id, loaded.runId(), "saved as RunId");

        FirstAscendant stale = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, stale::discard);
        stale.setRunId(UUID.randomUUID());
        FirstAscendant free = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, free::discard);
        for (FirstAscendant f : List.of(stale, free)) {
            Vec3 at = h.absoluteVec(new Vec3(f == stale ? 5.5 : 11.5, 2, 8.5));
            f.moveTo(at.x, at.y, at.z, 0, 0);
            f.setNoAi(true);
            h.getLevel().addFreshEntity(f);
        }
        h.runAfterDelay(3, () -> {
            h.assertTrue(stale.isRemoved(), "a knight whose run is gone is discarded on join");
            h.assertFalse(free.isRemoved(), "a summoned knight fights anywhere");
            h.succeed();
        });
    }
}
