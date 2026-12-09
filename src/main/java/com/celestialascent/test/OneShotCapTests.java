package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.weapons.Consumables;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** The one-shot cap (B2a spec §1): the math here; every boss's hits in the boss part below (Task 6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class OneShotCapTests {
    private OneShotCapTests() {}

    /** The cap of every row takes exactly 16 after its gear; a hit 1 % above takes more. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void capTakesSixteenAfterTheReferenceArmor(GameTestHelper h) {
        CoreTests.eq(h, 0.8, OneShotCap.SHARE, "80 % of a full health");
        for (BossReference.Row row : BossReference.ROWS) {
            double cap = OneShotCap.preArmorCap(row);
            DifficultyWiringTests.near(h, 16, OneShotCap.limit(row), 1e-9, row.boss() + " limit");
            DifficultyWiringTests.near(h, 16, OneShotCap.afterReferenceArmor(row, cap), 1e-6, row.boss() + " at its cap");
            h.assertTrue(OneShotCap.afterReferenceArmor(row, cap * 1.01) > 16, row.boss() + " above its cap takes more than 16");
            DifficultyWiringTests.near(h, cap, OneShotCap.capOf(row), 1e-9, row.boss() + " cached");
        }
        h.succeed();
    }

    /** The numbers BALANCE.md records (rows of 72a74324); a changed row moves them, and BALANCE.md with them. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void capsOfTheTenRows(GameTestHelper h) {
        Map<String, Double> want = Map.ofEntries(Map.entry("frost_titan", 63.08), Map.entry("tide_titan", 63.08),
                Map.entry("storm_titan", 63.08), Map.entry("magma_titan", 66.59), Map.entry("sentinel_construct", 78.70),
                Map.entry("ender_colossus", 78.70), Map.entry("astral_seraph", 91.76), Map.entry("nebula_leviathan", 91.76),
                Map.entry("sun_herald", 91.76), Map.entry("void_sovereign", 99.31),
                // B3a: armor 30 (the Ascendant set's 33, capped by the attribute's range), toughness 20, Protection IV, limit 16.
                Map.entry("first_ascendant", 107.41));
        for (BossReference.Row row : BossReference.ROWS) {
            DifficultyWiringTests.near(h, want.get(row.boss()), OneShotCap.preArmorCap(row), 0.01, row.boss() + " cap");
        }
        h.succeed();
    }

    /** R1 to R3 still hold at tier I: every single hit R1 allows (at most 2 x the typical hit) stays under the cap on Hard. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierOneHitsStayUnderTheCap(GameTestHelper h) {
        for (BossReference.Row row : BossReference.ROWS) {
            double r1 = Math.floor(2 * row.typicalHit() * 2) / 2, hard = r1 * 1.5;
            h.assertTrue(hard < OneShotCap.preArmorCap(row), row.boss() + ": R1's largest hit on Hard " + hard
                    + " must stay under the cap " + OneShotCap.preArmorCap(row));
        }
        h.succeed();
    }

    // ---- the boss part: every damage path at tier V, worst case ----------------------------------------

    static final String CAP = "b2a_cap";
    static final String CAP_HARD = "b2a_cap_hard";
    private static final Vec3 VICTIM = new Vec3(8.5, 2, 4.5);

    /** Tier V's worst case: Finale with the gear scaling's top damage (x2.5), no safety net: x7.5 with the tier's x2. */
    static BossTuning worst() {
        return BossTuning.forPreset(Preset.FINALE).withGearScaling(0).withMinFightShare(0)
                .withDamage(Preset.FINALE.damage * GearScaling.MAX_DAMAGE);
    }

    /** A boss without AI at tier V under {@code tuning}. */
    private static <T extends CelestialBoss> T tierFive(GameTestHelper h, EntityType<T> type, BossTuning tuning) {
        T boss = h.spawn(type, DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        boss.retune(tuning);
        boss.setAscensionTier(AscensionTier.V);
        return boss;
    }

    /** A boss without AI at tier V under {@code tuning}, and a victim in its reference gear at full health. */
    private static <T extends CelestialBoss> void fight(GameTestHelper h, EntityType<T> type, BossTuning tuning,
                                                        java.util.function.BiConsumer<T, ServerPlayer> hit, String what) {
        T boss = tierFive(h, type, tuning);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        BossReference.Row row = BossReference.row(boss.bossId().getPath());
        BenchGear.equip(victim, row);
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            float before = victim.getHealth(), taken;
            try {
                hit.accept(boss, victim);
                taken = before - victim.getHealth();
            } finally {
                for (BossMinion m : boss.minions()) m.discard();
                CoreTests.cleanUp(h, boss, victim);
            }
            DifficultyWiringTests.near(h, 20, before, 1e-3, what + ": the victim was whole");
            if (Math.abs(taken - OneShotCap.limit(row)) > 0.05) {
                h.fail(what + ": took " + taken + " after the reference armor, the cap allows " + OneShotCap.limit(row));
            }
            h.succeed();
        });
    }

    /** The boss's hardest hit at tier V, worst case: well above its cap before it, exactly 16 taken after the armor. */
    private static <T extends CelestialBoss> void hardest(GameTestHelper h, EntityType<T> type, float base, boolean hazard) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, type, worst(), (boss, victim) -> {
            double dealt = base * boss.damageFactor();
            h.assertTrue(dealt > OneShotCap.capOf(BossReference.row(boss.bossId().getPath())), "the hit " + dealt + " is above the cap");
            boss.strike(victim, base, hazard);
        }, boss(type));
    }

    private static String boss(EntityType<?> type) {
        return EntityType.getKey(type).getPath();
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void frostSlamIsCapped(GameTestHelper h) {
        hardest(h, Titans.FROST_TITAN.get(), FrostTitan.SLAM_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void tideTsunamiIsCapped(GameTestHelper h) {
        hardest(h, Titans.TIDE_TITAN.get(), TideTitan.TSUNAMI_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void stormLightningIsCapped(GameTestHelper h) {
        hardest(h, Titans.STORM_TITAN.get(), StormTitan.LIGHTNING_DAMAGE, true);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void magmaEruptionIsCapped(GameTestHelper h) {
        hardest(h, Titans.MAGMA_TITAN.get(), MagmaTitan.ERUPTION_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void sentinelChargeIsCapped(GameTestHelper h) {
        hardest(h, Empire.SENTINEL.get(), SentinelConstruct.CHARGE_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void colossusWellIsCapped(GameTestHelper h) {
        hardest(h, Empire.COLOSSUS.get(), EnderColossus.WELL_DAMAGE, true);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void seraphDiveIsCapped(GameTestHelper h) {
        hardest(h, Stars.SERAPH.get(), AstralSeraph.DIVE_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void leviathanDevourIsCapped(GameTestHelper h) {
        hardest(h, Stars.LEVIATHAN.get(), NebulaLeviathan.DEVOUR_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void heraldSupernovaIsCapped(GameTestHelper h) {
        hardest(h, Stars.HERALD.get(), SunHerald.NOVA_DAMAGE, true);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void sovereignCleaveIsCapped(GameTestHelper h) {
        hardest(h, Abyss.VOID_SOVEREIGN.get(), VoidSovereign.CLEAVE_DAMAGE, false);
    }

    /** A helper's damage factor far above anything real, so even a small hit (a bullet's 4, sun fire's 2) passes the cap. */
    private static BossTuning huge() {
        return worst().withDamage(50);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void minionHitIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Titans.FROST_TITAN.get(), huge(), (boss, victim) -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            boss.minions().get(0).hitTarget(victim, 5);
        }, "a minion's hit");
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void colossusBulletIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Empire.COLOSSUS.get(), huge(), (boss, victim) -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            boss.bulletHit(bullet, victim);
        }, "a bullet");
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void heraldSunFireIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Stars.HERALD.get(), huge(), (boss, victim) -> boss.burn(victim), "sun fire");
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void wraithHitIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Abyss.VOID_SOVEREIGN.get(), huge(), (boss, victim) -> {
            VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
            w.moveTo(victim.getX() + 1, victim.getY(), victim.getZ());
            w.setNoAi(true);
            h.getLevel().addFreshEntity(w);
            w.setSovereign(boss);
            w.doHurtTarget(victim);
            w.discard();
        }, "a Sovereign's wraith");
    }

    /** A minion's swing ({@link BossMinion#doHurtTarget}: its attack damage times its boss's factor). */
    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void minionSwingIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Titans.FROST_TITAN.get(), huge(), (boss, victim) -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            h.assertTrue(boss.minions().get(0).doHurtTarget(victim), "the swing lands");
        }, "a minion's swing");
    }

    /**
     * A minion whose boss is not loaded (its record read back with a boss UUID that resolves to nothing) still belongs to
     * its boss's type ({@link BossMinion#bossType}): capped by that row. Its hit (its type's tuning, no tier) is made large.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void minionOfAGoneBossIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Titans.FROST_TITAN.get(), huge(), (boss, victim) -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            BossMinion m = boss.minions().get(0);
            try {
                CompoundTag tag = m.saveWithoutId(new CompoundTag());
                tag.putUUID("Boss", java.util.UUID.randomUUID());
                m.load(tag);
                h.assertTrue(m.bossId() != null && m.boss() == null, "its boss is not loaded");
                CoreTests.eq(h, "frost_titan", m.bossType(), "its boss's type");
                m.hitTarget(victim, 200);
            } finally {
                m.discard();
            }
        }, "a minion of a gone boss");
    }

    /** A Tide Titan's trident as vanilla's hit deals it (8, the titan its owner), through the titan's factor first. */
    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void tideTridentIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Titans.TIDE_TITAN.get(), huge(), (boss, victim) -> {
            ThrownTrident t = new ThrownTrident(h.getLevel(), boss, new ItemStack(Items.TRIDENT));
            TideTitan.markTrident(t);
            try {
                victim.hurt(victim.damageSources().trident(t, boss), 8);
            } finally {
                t.discard();
            }
        }, "the titan's trident");
    }

    /**
     * A Tide Titan's trident whose titan is gone: vanilla makes the trident itself the attacker, and its hit still goes
     * through the Tide Titan type's tuning, so it is capped by that row too. Its hit is made large.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void tideTridentOfAGoneTitanIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Titans.TIDE_TITAN.get(), huge(), (boss, victim) -> {
            ThrownTrident t = new ThrownTrident(h.getLevel(), boss, new ItemStack(Items.TRIDENT));
            TideTitan.markTrident(t);
            try {
                boss.discard();
                h.assertTrue(t.getOwner() == null, "its titan is gone");
                victim.hurt(victim.damageSources().trident(t, t), 200);
            } finally {
                t.discard();
            }
        }, "a trident of a gone titan");
    }

    /**
     * Damage that bypasses invulnerability (the void, /kill) is never capped, even with a boss named as its cause (as
     * {@code /damage ... by} makes it): a victim with 200 health and no gear takes the whole 150 of each, not the cap.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void invulnerabilityBypassIsNotCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        CelestialBoss boss = tierFive(h, Titans.FROST_TITAN.get(), worst());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        double cap = OneShotCap.capOf(BossReference.row(boss.bossId().getPath()));
        h.assertTrue(150 > cap, "150 is above the cap " + cap);
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            java.util.List<ResourceKey<DamageType>> types = java.util.List.of(DamageTypes.FELL_OUT_OF_WORLD, DamageTypes.GENERIC_KILL);
            float[] taken = new float[types.size()];
            try {
                for (int i = 0; i < types.size(); i++) {
                    victim.setHealth(200);
                    victim.invulnerableTime = 0;
                    DamageSource src = new DamageSource(h.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                            .getHolderOrThrow(types.get(i)), boss);
                    victim.hurt(src, 150);
                    taken[i] = 200 - victim.getHealth();
                }
            } finally {
                CoreTests.cleanUp(h, boss, victim);
            }
            for (int i = 0; i < types.size(); i++) {
                DifficultyWiringTests.near(h, 150, taken[i], 1e-3, types.get(i).location() + " by the boss is uncapped");
            }
            h.succeed();
        });
    }

    // ---- the cap's place among the hit's changes ---------------------------------------------------------

    /** The hit that reached each watched victim's armor: its amount at the last listener (LOWEST), by UUID (NaN: none yet). */
    private static final Map<UUID, Float> REACHED = new ConcurrentHashMap<>();
    /** The listener that fills {@link #REACHED}: one instance, so the bus can unregister it ({@link #unwatchArmor}). */
    private static final Consumer<LivingIncomingDamageEvent> ARMOR_WATCH = e -> {
        if (REACHED.containsKey(e.getEntity().getUUID())) REACHED.put(e.getEntity().getUUID(), e.getAmount());
    };
    private static boolean watching;

    /** From now on, records the hit that reaches {@code p}'s armor in {@link #REACHED} (until {@link #unwatchArmor}). */
    private static void watchArmor(ServerPlayer p) {
        if (!watching) {
            watching = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingIncomingDamageEvent.class, ARMOR_WATCH);
        }
        REACHED.put(p.getUUID(), Float.NaN);
    }

    /** Stops watching {@code p}; the listener leaves the bus once no one is watched. */
    private static void unwatchArmor(ServerPlayer p) {
        REACHED.remove(p.getUUID());
        if (watching && REACHED.isEmpty()) {
            NeoForge.EVENT_BUS.unregister(ARMOR_WATCH);
            watching = false;
        }
    }

    /**
     * The cap comes first (priority HIGH), so the player's defences cut the capped hit: a Void Sovereign's cleave during
     * its ultimate (the Unmaking), tier V worst case (26 x 7.5 = 195), on a victim in its reference gear under Steadfast
     * (-40 % on an ultimate, {@link Consumables#steadfast}) reaches the armor at 0.6 x the cap (59.6). Were the cap after
     * Steadfast, it would wipe the potion out: 195 x 0.6 = 117, capped to 99.3.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void steadfastCutsTheCappedHit(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        CelestialBoss boss = tierFive(h, Abyss.VOID_SOVEREIGN.get(), worst());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        BossReference.Row row = BossReference.row(boss.bossId().getPath());
        BenchGear.equip(victim, row);
        double cap = OneShotCap.capOf(row), cut = (1 - Consumables.STEADFAST_REDUCTION) * cap;
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            float before = victim.getHealth(), taken, reached;
            double dealt;
            boolean ultimate;
            try {
                victim.addEffect(new MobEffectInstance(Consumables.STEADFAST, 600));
                boss.forceAttack("unmaking", victim);
                ultimate = boss.dealingUltimate();
                dealt = VoidSovereign.CLEAVE_DAMAGE * boss.damageFactor();
                watchArmor(victim);
                boss.strike(victim, VoidSovereign.CLEAVE_DAMAGE, false);
                taken = before - victim.getHealth();
                reached = REACHED.get(victim.getUUID());
            } finally {
                unwatchArmor(victim);
                CoreTests.cleanUp(h, boss, victim); // the forced ultimate would keep running
            }
            h.assertTrue(ultimate, "the Unmaking runs: the hit counts as its ultimate's");
            h.assertTrue(dealt * (1 - Consumables.STEADFAST_REDUCTION) > cap,
                    "the hit " + dealt + " stays above the cap " + cap + " even after Steadfast");
            DifficultyWiringTests.near(h, 20, before, 1e-3, "the victim was whole");
            DifficultyWiringTests.near(h, cut, reached, 0.05, "the hit reaching the armor (0.6 x the cap " + cap + ")");
            DifficultyWiringTests.near(h, OneShotCap.afterReferenceArmor(row, cut), taken, 0.05, "the health it took");
            h.succeed();
        });
    }

    /** A boss's hit on {@code victim} as the listeners get it: {@code amount} before any of them. */
    private static LivingIncomingDamageEvent hitEvent(LivingEntity victim, CelestialBoss by, float amount) {
        return new LivingIncomingDamageEvent(victim, new DamageContainer(by.damageSources().mobAttack(by), amount));
    }

    /**
     * The backstop (priority LOWEST) caps again a hit another mod raised after the cap: above the cap it is clamped to
     * it, below the cap it is left alone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAP)
    public static void backstopCapsARaisedHit(GameTestHelper h) {
        CelestialBoss boss = tierFive(h, Abyss.VOID_SOVEREIGN.get(), worst());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        float cap = (float) OneShotCap.capOf(BossReference.row(boss.bossId().getPath()));
        LivingIncomingDamageEvent above = hitEvent(victim, boss, 2 * cap), below = hitEvent(victim, boss, cap / 2);
        try {
            OneShotCap.capBackstop(above);
            OneShotCap.capBackstop(below);
        } finally {
            CoreTests.cleanUp(h, boss, victim);
        }
        DifficultyWiringTests.near(h, cap, above.getAmount(), 1e-4, "a hit raised above the cap");
        DifficultyWiringTests.near(h, cap / 2, below.getAmount(), 1e-4, "a hit under the cap");
        h.succeed();
    }

    /**
     * A boss as the victim is never capped: a Frost Titan hit by a Void Sovereign three times the Sovereign's cap keeps the
     * whole hit, through the cap and the backstop.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAP)
    public static void bossVictimIsNotCapped(GameTestHelper h) {
        CelestialBoss by = tierFive(h, Abyss.VOID_SOVEREIGN.get(), worst());
        CelestialBoss victim = h.spawn(Titans.FROST_TITAN.get(), VICTIM);
        victim.setNoAi(true);
        victim.skipIntro();
        float hit = 3 * (float) OneShotCap.capOf(BossReference.row(by.bossId().getPath()));
        LivingIncomingDamageEvent e = hitEvent(victim, by, hit);
        try {
            h.assertTrue(OneShotCap.rowOf(e.getSource()) != null, "the hit is a boss's");
            OneShotCap.cap(e);
            OneShotCap.capBackstop(e);
        } finally {
            by.discard();
            victim.discard();
        }
        DifficultyWiringTests.near(h, hit, e.getAmount(), 1e-4, "a boss's hit on a boss");
        h.succeed();
    }

    /** On Hard the hit grows x1.5 before the cap, which still holds it to 16 after the armor (its own batch: the difficulty). */
    @GameTest(template = CoreTests.FLOOR, batch = CAP_HARD, timeoutTicks = 200)
    public static void capHoldsOnHard(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.HARD, true);
        fight(h, Abyss.VOID_SOVEREIGN.get(), worst(), (boss, victim) -> {
            try {
                boss.strike(victim, VoidSovereign.CLEAVE_DAMAGE, false);
            } finally {
                h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
            }
        }, "a cleave on Hard");
    }

    @AfterBatch(batch = CAP_HARD)
    public static void normalAgain(ServerLevel level) {
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
    }
}
