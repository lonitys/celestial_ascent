package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The tier on the boss (B2a spec §1, "Layering"; §4 "Saves"): health, damage, the save, what stays B1's. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionWiringTests {
    private AscensionWiringTests() {}

    static final String TIER = "b2a_tier";
    static final String CONFIG = "b2a_config_boss";
    /** Its players count for the boss's health: a batch of its own. */
    static final String GROUP = "b2a_tier_group";

    /** B1's tuning without the gear scaling, the safety net and the health per player: the tier alone moves the numbers. */
    static BossTuning plain() {
        return BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(0).withPerPlayer(0);
    }

    /** Each tier multiplies the boss's health and its damage factor; a tier change keeps its health fraction. */
    @GameTest(template = CoreTests.FLOOR, batch = TIER)
    public static void tierScalesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(plain());
        for (AscensionTier t : AscensionTier.values()) {
            boss.setAscensionTier(t);
            CoreTests.eq(h, t, boss.ascensionTier(), "set");
            CoreTests.eq(h, t, boss.activeTier(), "active");
            DifficultyWiringTests.near(h, boss.baseMaxHealth() * t.health(), boss.effectiveMaxHealth(), 0.05, t + " health");
            DifficultyWiringTests.near(h, t.damage(), boss.damageFactor(), 1e-9, t + " damage factor");
        }
        boss.setHealth(boss.getMaxHealth() / 2);
        boss.setAscensionTier(AscensionTier.II);
        DifficultyWiringTests.near(h, 0.5, boss.getHealth() / boss.getMaxHealth(), 1e-3, "a tier change keeps the fraction");
        boss.discard();
        h.succeed();
    }

    /**
     * A tier reaches the boss's cached tuning at once (B2a Task 5 amendment): set before it joins the level (its summoning
     * block) or loaded with it, the next read already carries it, though a read at tier I came first, so no hit of its
     * first {@link CelestialBoss#SCALING_EVERY} ticks is dealt at tier I. Its first AI step then gives it the tier's health.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = TIER)
    public static void tierReachesTheTuningAtOnce(GameTestHelper h) {
        AscensionTier iv = AscensionTier.IV;
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        BossTuning before = boss.tuning(); // read (and cached) at tier I, before the tier is set
        boss.setAscensionTier(iv);
        DifficultyWiringTests.near(h, before.damage() * iv.damage(), boss.tuning().damage(), 1e-9, "its damage at once");
        DifficultyWiringTests.near(h, before.health() * iv.health(), boss.tuning().health(), 1e-9, "its health factor at once");
        DifficultyWiringTests.near(h, before.damage() * iv.damage(), boss.damageFactor(), 1e-9, "every damage path at once");

        FrostTitan loaded = Titans.FROST_TITAN.get().create(h.getLevel());
        loaded.tuning(); // cached at tier I too
        loaded.load(boss.saveWithoutId(new CompoundTag()));
        DifficultyWiringTests.near(h, before.damage() * iv.damage(), loaded.damageFactor(), 1e-9, "a loaded boss's damage at once");
        loaded.discard();

        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 2, 11)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.skipIntro();
        h.getLevel().addFreshEntity(boss);
        h.succeedWhen(() -> {
            h.assertTrue(boss.tickCount > 0, "it has had its first AI step");
            h.assertTrue(boss.tickCount < CelestialBoss.SCALING_EVERY, "before its first regular scaling update, at " + boss.tickCount);
            DifficultyWiringTests.near(h, boss.baseMaxHealth() * before.health() * iv.health() * boss.gearMultipliers().health(),
                    boss.healBase(), 0.05, "its health at the tier from its first AI step");
            boss.discard();
        });
    }

    /** The boss saves its tier; a save without one (1.1.0, B1) loads at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = TIER)
    public static void tierSurvivesASave(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.setAscensionTier(AscensionTier.IV);
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        CoreTests.eq(h, 4, tag.getInt("AscensionTier"), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(tag);
        CoreTests.eq(h, AscensionTier.IV, back.ascensionTier(), "loaded");
        CompoundTag old = tag.copy();
        old.remove("AscensionTier");
        FrostTitan before = Titans.FROST_TITAN.get().create(h.getLevel());
        before.load(old);
        CoreTests.eq(h, AscensionTier.I, before.ascensionTier(), "an old save is tier I");
        FrostTitan plainOne = DifficultyWiringTests.frost(h);
        h.assertFalse(plainOne.saveWithoutId(new CompoundTag()).contains("AscensionTier"), "tier I writes nothing");
        boss.discard();
        plainOne.discard();
        h.succeed();
    }

    /** The heal base keeps the tier's health; the safety net's length and the loot share are untouched by it. */
    @GameTest(template = CoreTests.FLOOR, batch = TIER)
    public static void tierKeepsHealBaseNetAndLootShare(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.DEFAULT.withGearScaling(0).withPerPlayer(0));
        int net = boss.minFightTicks();
        h.assertTrue(net > 0, "Standard has a safety net");
        boss.setAscensionTier(AscensionTier.V);
        DifficultyWiringTests.near(h, boss.baseMaxHealth() * AscensionTier.V.health(), boss.healBase(), 0.05,
                "the heal base counts the tier's health (as it counts the preset's)");
        CoreTests.eq(h, net, boss.minFightTicks(), "the minimum fight length is the same at every tier");
        UUID player = UUID.randomUUID();
        boss.creditDamage(player, boss.getMaxHealth() * 0.1f);
        DifficultyWiringTests.near(h, 0.1, boss.lootShare(player), 1e-6, "a share of max health at its tier");
        boss.discard();
        h.succeed();
    }

    /**
     * With two players round it, the tier's health is in the heal base and the health per player is not ({@link
     * CelestialBoss#healBase()}): the tier leaves the health per player B1's, so a self-heal costs a group no more of its
     * fight at tier V than at tier I.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GROUP)
    public static void tierHealBaseLeavesOutThePerPlayerBonus(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 3.5));
        ServerPlayer b = Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 3.5));
        FrostTitan boss = DifficultyWiringTests.frost(h);
        try {
            BossTuning b1 = BossTuning.DEFAULT.withGearScaling(0);
            boss.retune(b1);
            boss.setAscensionTier(AscensionTier.V);
            CoreTests.eq(h, 2, boss.participants().size(), "players round it");
            h.assertTrue(b1.perPlayer() > 0, "Standard has a health per player");
            DifficultyWiringTests.near(h, b1.perPlayer(), boss.tuning().perPlayer(), 1e-12, "the tier keeps the health per player");
            double tiered = boss.baseMaxHealth() * b1.health() * AscensionTier.V.health();
            DifficultyWiringTests.near(h, tiered * (1 + b1.perPlayer()), boss.getMaxHealth(), 0.05, "max health: tier and second player");
            DifficultyWiringTests.near(h, tiered, boss.healBase(), 0.05, "heal base: the tier in, the per-player bonus out");
        } finally {
            boss.discard();
            CoreTests.removePlayers(h, a, b); // also after a failed check: no player left in the list for a later batch
        }
        h.succeed();
    }

    /** The config's tier values reach the boss at its next scaling; tiers switched off fight at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG)
    public static void configTierReachesTheBoss(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        try {
            boss.retune(plain());
            boss.setAscensionTier(AscensionTier.III);
            ModConfig.ASCENSION_HEALTH.set(List.of(1.5, 2.0, 2.5, 3.0));
            boss.rescaleNow();
            DifficultyWiringTests.near(h, boss.baseMaxHealth() * 2.0, boss.effectiveMaxHealth(), 0.05, "III's health from the config");
            ModConfig.ASCENSION_ENABLED.set(false);
            boss.rescaleNow();
            CoreTests.eq(h, AscensionTier.III, boss.ascensionTier(), "its tier is kept");
            CoreTests.eq(h, AscensionTier.I, boss.activeTier(), "but it fights at tier I");
            DifficultyWiringTests.near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "tier I's health");
        } finally {
            restoreConfig(h.getLevel());
            boss.discard();
        }
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.ASCENSION_ENABLED.set(true);
        ModConfig.ASCENSION_HEALTH.set(AscensionTier.DEFAULT_HEALTH);
        ModConfig.ASCENSION_DAMAGE.set(AscensionTier.DEFAULT_DAMAGE);
    }
}
