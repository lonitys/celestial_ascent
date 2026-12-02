package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.core.ModConfig;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.FrostShardling;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

/**
 * Every boss damage path goes through BossTuning (B1 spec §1): with the damage doubled, each hit doubles. A path that
 * skipped the boss's damage factor would take the plain hit (the global multiplier, 1 by default) and fail.
 * <p>
 * The fallbacks (a minion of no boss or of a boss that is gone, a Sovereign's wraith whose Sovereign is gone, a wild
 * wraith, a Tide Titan's trident whose titan is gone) run at the Finale preset in a batch of their own
 * ({@link #CONFIG}): at the default Standard the fallback and the old global multiplier are the same number, and a test
 * there could not tell them apart.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DamageRoutingTests {
    private DamageRoutingTests() {}

    static final String BATCH = "b1_routing";
    /** The fallback tests: they set the preset (and the Sovereign's section) for the one tick of their hit. */
    static final String CONFIG = "b1_routing_config";
    private static final Vec3 VICTIM = new Vec3(8.5, 2, 4.5);
    /** The Sovereign's and the Tide Titan's own sections' damage in the fallback tests: not Finale's, not 1, not 2. */
    private static final double SOVEREIGN_SECTION = 1.8, TIDE_SECTION = 1.7;

    private static BossTuning doubled() {
        return BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(0).withDamage(2.0);
    }

    private static <T extends CelestialBoss> T boss(GameTestHelper h, EntityType<T> type) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        T boss = h.spawn(type, DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        boss.retune(doubled());
        return boss;
    }

    /**
     * Once the victim can be hurt: the hit, then the health it lost must be {@code want} (read after the hit). The cleanup
     * runs whatever happens.
     */
    private static void expectLoss(GameTestHelper h, ServerPlayer victim, DoubleSupplier want, Runnable hit, Runnable cleanup, String what) {
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            float lost;
            double wanted;
            try {
                float before = victim.getHealth();
                hit.run();
                lost = before - victim.getHealth();
                wanted = want.getAsDouble();
            } finally {
                cleanup.run();
            }
            if (Math.abs(lost - wanted) > 0.01f) h.fail(what + ": took " + lost + ", expected " + wanted);
            h.succeed();
        });
    }

    private static void expectLoss(GameTestHelper h, ServerPlayer victim, double want, Runnable hit, Runnable cleanup, String what) {
        expectLoss(h, victim, () -> want, hit, cleanup, what);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void bossBlowGoesThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 6, () -> boss.strike(victim, 3), () -> CoreTests.cleanUp(h, boss, victim), "a blow");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void bossHazardGoesThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 6, () -> boss.strikeHazard(victim, 3), () -> CoreTests.cleanUp(h, boss, victim), "a hazard");
    }

    /** A minion's own attack (an area, a projectile's impact): {@link BossMinion#hitTarget}. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void minionHitsGoThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 10, () -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            boss.minions().get(0).hitTarget(victim, 5);
        }, () -> {
            for (BossMinion m : boss.minions()) m.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a minion's hit");
    }

    /** A minion's swing: {@link BossMinion#doHurtTarget}, its attack damage (the shardling's 5). */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void minionSwingGoesThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        double[] base = {Double.NaN};
        expectLoss(h, victim, () -> 2 * base[0], () -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            BossMinion m = boss.minions().get(0);
            base[0] = m.getAttributeValue(Attributes.ATTACK_DAMAGE);
            h.assertTrue(m.doHurtTarget(victim), "the swing lands");
        }, () -> {
            for (BossMinion m : boss.minions()) m.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a minion's swing");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void colossusBulletsGoThroughTheTuning(GameTestHelper h) {
        EnderColossus boss = boss(h, Empire.COLOSSUS.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 2 * EnderColossus.BULLET_DAMAGE, () -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            boss.bulletHit(bullet, victim);
        }, () -> CoreTests.cleanUp(h, boss, victim), "a bullet");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void heraldSunFireGoesThroughTheTuning(GameTestHelper h) {
        SunHerald boss = boss(h, Stars.HERALD.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 2 * SunHerald.SUN_FIRE_DAMAGE, () -> boss.burn(victim), () -> CoreTests.cleanUp(h, boss, victim), "sun fire");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void wraithHitsGoThroughTheTuning(GameTestHelper h) {
        VoidSovereign boss = boss(h, Abyss.VOID_SOVEREIGN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        VoidWraith w = wraith(h, victim);
        w.setSovereign(boss);
        float base = (float) w.getAttributeValue(Attributes.ATTACK_DAMAGE);
        expectLoss(h, victim, 2 * base, () -> w.doHurtTarget(victim), () -> {
            w.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a Sovereign's wraith");
    }

    /** Vanilla's thrown trident hit (ThrownTrident.onHitEntity) with a plain trident. */
    private static final float VANILLA_TRIDENT = 8;

    /**
     * For a hit that lands on a later tick (a projectile in flight): once the victim can be hurt, {@code start}; the
     * first health it loses after that must be {@code want}, and {@code check} looks at the hit's source. The cleanup
     * runs whatever happens.
     */
    private static void expectLaterLoss(GameTestHelper h, ServerPlayer victim, float want, Runnable start,
                                        Consumer<DamageSource> check, Runnable cleanup, String what) {
        float[] before = {-1};
        boolean[] done = {false};
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            before[0] = victim.getHealth();
            try {
                start.run();
            } catch (RuntimeException e) {
                done[0] = true;
                cleanup.run();
                throw e;
            }
        });
        h.onEachTick(() -> {
            if (before[0] < 0 || done[0] || victim.getHealth() >= before[0]) return;
            done[0] = true;
            float lost = before[0] - victim.getHealth();
            try {
                check.accept(victim.getLastDamageSource());
            } finally {
                cleanup.run();
            }
            if (Math.abs(lost - want) > 0.01f) h.fail(what + ": took " + lost + ", expected " + want);
            h.succeed();
        });
    }

    /** The Tide Titan's trident_throw as it plays: its trident is marked and hits for vanilla's hit times its factor. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void tideTridentGoesThroughTheTuning(GameTestHelper h) {
        TideTitan boss = boss(h, Titans.TIDE_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        AiRuleTests.pin(boss, victim); // the batch's other players stand near: it throws at this one
        AiRuleTests.idle(boss);
        expectLaterLoss(h, victim, 2 * VANILLA_TRIDENT, () -> {
            boss.setNoAi(false);
            boss.setTarget(victim);
            boss.forceAttack("trident_throw", victim);
        }, src -> {
            h.assertTrue(src != null && src.getDirectEntity() instanceof ThrownTrident, "a trident hit, by " + src);
            h.assertTrue(TideTitan.isTitanTrident(src.getDirectEntity()), "the titan's trident is marked");
            h.assertTrue(src.getEntity() == boss, "the titan threw it");
        }, () -> {
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, victim); // its tridents go with it
        }, "the titan's trident");
    }

    /**
     * A player's trident a warded boss sends back belongs to the boss on its way, but it is no trident of a Tide
     * Titan's (unmarked): it hits as the player threw it, whatever the boss's factor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void reflectedPlayerTridentIsNotScaled(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        ThrownTrident[] trident = {null};
        expectLaterLoss(h, victim, VANILLA_TRIDENT, () -> {
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            ThrownTrident t = new ThrownTrident(h.getLevel(), victim, new ItemStack(Items.TRIDENT));
            t.setNoGravity(true); // straight there and straight back, at the victim's chest
            t.setPos(victim.getX(), victim.getY() + 1.0, victim.getZ() + 1.5);
            t.shoot(0, 0, 1, 1.2f, 0);
            h.getLevel().addFreshEntity(t);
            trident[0] = t;
        }, src -> {
            h.assertTrue(src != null && src.getDirectEntity() == trident[0], "the trident hit, by " + src);
            h.assertTrue(src.getEntity() == boss, "on its way back it is the boss's, attacker " + src.getEntity());
            h.assertFalse(TideTitan.isTitanTrident(trident[0]), "no trident of a Tide Titan's");
        }, () -> {
            if (trident[0] != null) trident[0].discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a reflected player's trident");
    }

    // ---- fallbacks, at the Finale preset ------------------------------------------------------------

    /** A wraith beside the victim, without AI, not yet any Sovereign's. */
    private static VoidWraith wraith(GameTestHelper h, ServerPlayer victim) {
        VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
        w.moveTo(victim.getX() + 1, victim.getY() + 1, victim.getZ());
        w.setNoAi(true);
        h.getLevel().addFreshEntity(w);
        return w;
    }

    /**
     * Runs {@code hit} at the Finale preset, the Void Sovereign's section at {@link #SOVEREIGN_SECTION} and the Tide
     * Titan's at {@link #TIDE_SECTION}; all three are put back right after (and in {@link #restoreConfig}).
     */
    private static void atFinale(Runnable hit) {
        ModConfigSpec.DoubleValue sovereign = ModConfig.BOSS_SECTIONS.get("void_sovereign").damage();
        ModConfigSpec.DoubleValue tide = ModConfig.BOSS_SECTIONS.get("tide_titan").damage();
        String preset = ModConfig.BOSS_PRESET.get();
        double sovereignWas = sovereign.get(), tideWas = tide.get();
        try {
            ModConfig.BOSS_PRESET.set(Preset.FINALE.id);
            sovereign.set(SOVEREIGN_SECTION);
            tide.set(TIDE_SECTION);
            hit.run();
        } finally {
            ModConfig.BOSS_PRESET.set(preset);
            sovereign.set(sovereignWas);
            tide.set(tideWas);
        }
    }

    /** The Finale preset's damage with the global option: what a minion of no boss in particular hits with there. */
    private static double finale() {
        return Preset.FINALE.damage * ModConfig.BOSS_DAMAGE_MULT.get();
    }

    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 200)
    public static void minionWithoutItsBossUsesTheGlobalTuning(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        FrostShardling m = h.spawn(Titans.FROST_SHARDLING.get(), new net.minecraft.core.BlockPos(8, 2, 8));
        m.setNoAi(true);
        m.setGuardian(true); // a ruin's guardian: a minion of no boss (any other bossless minion leaves on its first check)
        expectLoss(h, victim, () -> 5 * finale(), () -> atFinale(() -> m.hitTarget(victim, 5)), () -> {
            m.discard();
            h.getLevel().getServer().getPlayerList().remove(victim);
        }, "a minion without a boss");
    }

    /** Its boss gone (dead, unloaded) before the minion's next check: the preset and the global options, not the boss's. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 200)
    public static void minionOfAGoneBossUsesTheGlobalTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        BossMinion[] m = {null};
        expectLoss(h, victim, () -> 5 * finale(), () -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            m[0] = boss.minions().get(0);
            boss.discard();
            h.assertTrue(m[0].boss() == null, "its boss is gone");
            atFinale(() -> m[0].hitTarget(victim, 5));
        }, () -> {
            if (m[0] != null) m[0].discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a minion of a gone boss");
    }

    /** A Sovereign's wraith whose Sovereign is gone: the Sovereign type's tuning (its own section), no gear scaling. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 200)
    public static void wraithOfAGoneSovereignUsesItsTypeTuning(GameTestHelper h) {
        VoidSovereign boss = boss(h, Abyss.VOID_SOVEREIGN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        VoidWraith w = wraith(h, victim);
        w.setSovereign(boss);
        float base = (float) w.getAttributeValue(Attributes.ATTACK_DAMAGE);
        expectLoss(h, victim, () -> base * SOVEREIGN_SECTION * ModConfig.BOSS_DAMAGE_MULT.get(), () -> {
            boss.discard();
            atFinale(() -> w.doHurtTarget(victim));
        }, () -> {
            w.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a wraith of a gone Sovereign");
    }

    /**
     * A Tide Titan's trident whose titan is gone (unloaded, dead, a restart): the Tide Titan type's tuning (its own
     * section), no gear scaling. Its hit as vanilla deals it without its owner: the trident itself is the attacker.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 200)
    public static void tideTridentOfAGoneTitanUsesItsTypeTuning(GameTestHelper h) {
        TideTitan boss = boss(h, Titans.TIDE_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        ThrownTrident t = new ThrownTrident(h.getLevel(), boss, new ItemStack(Items.TRIDENT));
        TideTitan.markTrident(t);
        expectLoss(h, victim, () -> VANILLA_TRIDENT * TIDE_SECTION * ModConfig.BOSS_DAMAGE_MULT.get(), () -> {
            boss.discard();
            h.assertTrue(t.getOwner() == null, "its titan is gone");
            atFinale(() -> victim.hurt(victim.damageSources().trident(t, t), VANILLA_TRIDENT));
        }, () -> {
            t.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a trident of a gone titan");
    }

    /** A wild wraith of the Abyss hits as vanilla, whatever the preset. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 200)
    public static void wildWraithHitsAsVanilla(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        VoidWraith w = wraith(h, victim);
        float base = (float) w.getAttributeValue(Attributes.ATTACK_DAMAGE);
        expectLoss(h, victim, base, () -> atFinale(() -> w.doHurtTarget(victim)), () -> {
            w.discard();
            h.getLevel().getServer().getPlayerList().remove(victim);
        }, "a wild wraith");
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        TuningTests.restoreConfig(level);
    }
}
