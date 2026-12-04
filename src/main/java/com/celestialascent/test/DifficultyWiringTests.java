package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * B1 wired into the boss (spec §1, §2): presets applied, gear scaling with its ratchet, a player leaving. Every test that
 * depends on who stands near the boss has a batch of its own: other tests' players would count as its participants.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DifficultyWiringTests {
    private DifficultyWiringTests() {}

    static final BlockPos AT = new BlockPos(8, 1, 11);

    /** A Frost Titan in the floor without AI or intro; difficulty normal (peaceful cancels damage to players). */
    static FrostTitan frost(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), AT);
        boss.setNoAi(true);
        boss.skipIntro();
        return boss;
    }

    /** Runs {@code r} once, on the first test tick the player can be hurt (after its own 60 ticks). Call while setting up. */
    static void whenHurtable(GameTestHelper h, ServerPlayer p, Runnable r) {
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (!done[0] && p.tickCount > 61) {
                done[0] = true;
                r.run();
            }
        });
    }

    static void near(GameTestHelper h, double expected, double actual, double eps, String what) {
        if (Math.abs(expected - actual) > eps) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** Ascendant gear (far above every reference): the sword with Sharpness V on slot 0, and if asked the armor with Protection IV. */
    static void ascendant(GameTestHelper h, ServerPlayer p, boolean armor) {
        p.getInventory().clearContent();
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_sword", Enchantments.SHARPNESS, 5));
        p.getInventory().selected = 0;
        if (!armor) return;
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_" + piece, Enchantments.PROTECTION, 4);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /** Each preset sets the health and the damage factor (no players near: one player's health). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_presets")
    public static void presetScalesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = frost(h);
        for (Preset p : Preset.values()) {
            boss.retune(BossTuning.forPreset(p).withGearScaling(0));
            near(h, boss.baseMaxHealth() * p.health, boss.effectiveMaxHealth(), 0.05, p.id + " health");
            near(h, p.damage, boss.damageFactor(), 1e-9, p.id + " damage factor");
        }
        boss.discard();
        h.succeed();
    }

    /** The preset's factor multiplies the extra health per added player; above 1024 it goes through the damage scale. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_presets_players")
    public static void presetScalesThePerPlayerHealth(GameTestHelper h) {
        FrostTitan boss = frost(h);
        List<ServerPlayer> players = List.of(Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5)), Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5)));
        double perPlayer = BossTuning.Globals.DEFAULT.scalePerPlayer();
        for (Preset p : Preset.values()) {
            boss.retune(BossTuning.forPreset(p).withGearScaling(0));
            near(h, CelestialBoss.scaledHealth(boss.baseMaxHealth() * p.health, 3, perPlayer * p.perPlayerFactor), boss.effectiveMaxHealth(), 0.05,
                    p.id + " with three players");
        }
        // Finale with a global health multiplier of 2: 400 x 2.5 x (1 + 2 x 0.25) = 1500, above the cap. The attribute stops
        // at the cap and the rest goes through the damage scale (effectiveMaxHealth checks the full 1500). Since the health
        // per player became +25 % under Finale, Finale alone with three players (750) stays under the cap.
        BossTuning.Globals twice = new BossTuning.Globals(2.0, 1.0, perPlayer, true);
        boss.retune(BossTuning.resolve(Preset.FINALE, twice, BossTuning.Overrides.NONE).withGearScaling(0));
        double above = CelestialBoss.scaledHealth(boss.baseMaxHealth() * 2 * Preset.FINALE.health, 3, perPlayer * Preset.FINALE.perPlayerFactor);
        h.assertTrue(above > CelestialBoss.ATTRIBUTE_CAP, "finale x2 with three players is above the cap: " + above);
        near(h, above, boss.effectiveMaxHealth(), 0.05, "finale x2 with three players");
        near(h, CelestialBoss.ATTRIBUTE_CAP, boss.getMaxHealth(), 0.5, "finale x2 with three players: the attribute is at the cap");
        boss.discard();
        for (ServerPlayer pl : players) h.getLevel().getServer().getPlayerList().remove(pl);
        h.succeed();
    }

    /** The boss's hits use its damage factor. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_strike", timeoutTicks = 200)
    public static void strikeUsesTheDamageFactor(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        boss.retune(BossTuning.forPreset(Preset.FINALE).withGearScaling(0));
        whenHurtable(h, victim, () -> {
            float before = victim.getHealth();
            h.assertTrue(boss.strike(victim, 4), "the hit landed");
            near(h, 6, before - victim.getHealth(), 1e-3, "4 x finale's 1.5");
            CoreTests.cleanUp(h, boss, victim);
            h.succeed();
        });
    }

    /** Ascendant gear raises the Frost Titan's health and damage as the formulas say (Standard: strength 0.5). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_apply")
    public static void gearScalingRaisesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        BossReference.Row row = BossReference.row("frost_titan");
        double hit = GearScore.difficultyHit(boss, row.typicalHit() * BossTuning.DEFAULT.damage()); // Normal: the hit as it is
        double off = GearScore.offense(p, boss) / row.offense();
        double def = GearScore.defense(p, boss, hit) / GearScore.referenceDefense(row, hit);
        double hm = GearScaling.health(off, 0.5), dm = GearScaling.damage(def, 0.5);
        near(h, hm, boss.gearMultipliers().health(), 1e-6, "health multiplier");
        near(h, dm, boss.gearMultipliers().damage(), 1e-6, "damage multiplier");
        near(h, boss.baseMaxHealth() * hm, boss.effectiveMaxHealth(), 0.05, "max health");
        near(h, dm, boss.damageFactor(), 1e-6, "damage factor");
        h.assertTrue(hm > 1.25 && dm > 1.1, "Ascendant gear is far above netherite: health x" + hm + ", damage x" + dm);
        near(h, off, boss.gearBest(p.getUUID()).offense(), 1e-9, "the ratchet holds the offense ratio");
        // The typical hit is the boss's before any gear scaling: a second update, with the damage factor now raised, gives
        // the same defense ratio (a hit grown with the factor would raise it again: the Ascendant set's toughness stands
        // up better to a bigger hit than netherite's).
        boss.rescaleNow();
        near(h, def, boss.gearBest(p.getUUID()).defense(), 1e-9, "the defense ratio after a second update");
        near(h, dm, boss.gearMultipliers().damage(), 1e-6, "the damage multiplier after a second update");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** Rescaling for gear keeps the health fraction, as a rescale for players arriving does. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_fraction")
    public static void gearScalingKeepsTheHealthFraction(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        p.getInventory().clearContent();
        boss.retune(BossTuning.DEFAULT);
        near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "a bare player: no gear scaling");
        boss.setHealth(boss.getMaxHealth() * 0.5f);
        ascendant(h, p, false);
        boss.rescaleNow();
        h.assertTrue(boss.effectiveMaxHealth() > 1.1 * boss.baseMaxHealth(), "raised: " + boss.effectiveMaxHealth());
        near(h, 0.5, boss.getHealth() / boss.getMaxHealth(), 1e-3, "the health fraction");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** Above the 1024 attribute cap the gear scaling works through the damage scale. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_cap")
    public static void gearScalingPassesTheAttributeCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus boss = h.spawn(Empire.COLOSSUS.get(), AT);
        boss.setNoAi(true);
        boss.skipIntro();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, false);
        boss.retune(BossTuning.forPreset(Preset.FINALE));
        double off = GearScore.offense(p, boss) / BossReference.row("ender_colossus").offense();
        near(h, boss.baseMaxHealth() * 1.25 * GearScaling.health(off, 1.0), boss.effectiveMaxHealth(), 0.1, "finale x gear");
        near(h, CelestialBoss.ATTRIBUTE_CAP, boss.getMaxHealth(), 1e-3, "the attribute at the cap");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** The ratchet: a player who switches back to a weak weapon keeps counting with the strong one. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_ratchet")
    public static void ratchetKeepsTheBestWeapon(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        p.getInventory().clearContent();
        p.getInventory().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        boss.retune(BossTuning.DEFAULT);
        near(h, 1, boss.gearMultipliers().health(), 1e-9, "a wooden sword: no scaling");
        ascendant(h, p, false);
        boss.rescaleNow();
        double raised = boss.gearMultipliers().health();
        h.assertTrue(raised > 1.25, "the Ascendant sword raises it: x" + raised);
        p.getInventory().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        boss.rescaleNow();
        near(h, raised, boss.gearMultipliers().health(), 1e-9, "back to the wooden sword: still raised");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /**
     * A player who leaves drops out of the mean, and the health follows with its fraction (the boss at half health: the
     * removal changes both the player count and the gear multiplier).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_leave")
    public static void leavingPlayerDropsOutOfTheMean(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer strong = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        ServerPlayer medium = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        ascendant(h, strong, false);
        medium.getInventory().clearContent();
        medium.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        boss.retune(BossTuning.DEFAULT);
        BossReference.Row row = BossReference.row("frost_titan");
        double strongRatio = GearScore.offense(strong, boss) / row.offense(), mediumRatio = GearScore.offense(medium, boss) / row.offense();
        double both = GearScaling.health((Math.max(strongRatio, 1) + Math.max(mediumRatio, 1)) / 2, 0.5);
        near(h, both, boss.gearMultipliers().health(), 1e-6, "the mean of both");
        near(h, CelestialBoss.scaledHealth(boss.baseMaxHealth() * both, 2, BossTuning.DEFAULT.perPlayer()), boss.effectiveMaxHealth(), 0.05, "two players");
        boss.setHealth(boss.getMaxHealth() * 0.5f);
        h.getLevel().getServer().getPlayerList().remove(strong);
        boss.rescaleNow();
        near(h, GearScaling.health(Math.max(mediumRatio, 1), 0.5), boss.gearMultipliers().health(), 1e-6, "only the reference-strong player");
        near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "one player at reference gear: x1");
        near(h, 0.5, boss.getHealth() / boss.getMaxHealth(), 1e-3, "the health fraction");
        CoreTests.cleanUp(h, boss, medium);
        h.succeed();
    }

    /** The ratchet is saved with the boss: a reload mid-fight keeps each player's best. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_reload")
    public static void gearRatchetSurvivesAReload(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        GearScaling.Ratios best = boss.gearBest(p.getUUID());
        h.assertTrue(best != null, "the player was seen");
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        FrostTitan copy = Titans.FROST_TITAN.get().create(h.getLevel());
        copy.load(tag);
        CoreTests.eq(h, best, copy.gearBest(p.getUUID()), "the ratchet after a reload");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /**
     * A creative player's gear doesn't count, so a bystander's hotbar never ratchets the score: no ratchet entry, not in
     * the mean. The player still counts as a participant for the health per player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_creative")
    public static void creativeGearDoesNotScale(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer creative = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        ServerPlayer reference = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        ascendant(h, creative, true);
        creative.setGameMode(GameType.CREATIVE);
        reference.getInventory().clearContent();
        reference.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        boss.retune(BossTuning.DEFAULT);
        h.assertTrue(boss.gearBest(creative.getUUID()) == null, "the creative player is not in the ratchet");
        near(h, 1, boss.gearMultipliers().health(), 1e-9, "health multiplier: only the reference-strong player's gear counts");
        near(h, 1, boss.gearMultipliers().damage(), 1e-9, "damage multiplier");
        near(h, CelestialBoss.scaledHealth(boss.baseMaxHealth(), 2, BossTuning.DEFAULT.perPlayer()), boss.effectiveMaxHealth(), 0.05,
                "both count for the health per player");
        creative.setGameMode(GameType.SURVIVAL);
        boss.rescaleNow();
        h.assertTrue(boss.gearMultipliers().health() > 1.1, "in survival the same gear raises it: x" + boss.gearMultipliers().health());
        CoreTests.cleanUp(h, boss, creative);
        h.getLevel().getServer().getPlayerList().remove(reference);
        h.succeed();
    }

    /**
     * A broken reference gear (0, through a hand-made tuning; the config's resolver never gives one) counts as 1: the
     * ratchet's ratios are taken before the reference gear, so nothing divides by it there, and the multipliers are
     * those of reference gear 1.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_broken")
    public static void brokenReferenceGearCountsAsOne(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        GearScaling.Multipliers one = boss.gearMultipliers();
        h.assertTrue(one.health() > 1.25, "Ascendant gear raises it: x" + one.health());
        boss.retune(BossTuning.DEFAULT.withReferenceGear(0));
        GearScaling.Ratios best = boss.gearBest(p.getUUID());
        h.assertTrue(best != null && Double.isFinite(best.offense()) && Double.isFinite(best.defense()), "finite ratios: " + best);
        CoreTests.eq(h, one, boss.gearMultipliers(), "the multipliers of reference gear 1");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /**
     * The defense ratio uses the typical hit as the world's difficulty scales it (vanilla, before armor): the same
     * Ascendant set, whose armor is at vanilla's cap of 20, earns a higher damage multiplier on Hard than on Normal, and on
     * Normal than on Easy (a bigger hit gets past netherite's armor more easily). A fresh boss for each difficulty, so no
     * ratchet carries over. In a batch of its own: it sets the world's difficulty, and puts it back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_difficulty")
    public static void hardWorldsRaiseTheDamageMultiplierMore(GameTestHelper h) {
        var server = h.getLevel().getServer();
        Difficulty before = h.getLevel().getDifficulty();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        BossReference.Row row = BossReference.row("frost_titan");
        List<Difficulty> order = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
        double[] dm = new double[order.size()];
        try {
            for (int i = 0; i < order.size(); i++) {
                server.setDifficulty(order.get(i), true);
                FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), AT);
                boss.setNoAi(true);
                boss.skipIntro();
                boss.retune(BossTuning.DEFAULT);
                double hit = GearScore.difficultyHit(boss, row.typicalHit() * BossTuning.DEFAULT.damage());
                double def = GearScore.defense(p, boss, hit) / GearScore.referenceDefense(row, hit);
                dm[i] = boss.gearMultipliers().damage();
                boss.discard();
                near(h, GearScaling.damage(def, 0.5), dm[i], 1e-6, order.get(i) + ": the damage multiplier");
            }
        } finally {
            server.setDifficulty(before, true);
        }
        h.assertTrue(dm[2] > dm[1] && dm[1] > dm[0],
                "hard above normal above easy: x" + dm[2] + ", x" + dm[1] + ", x" + dm[0]);
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /**
     * The reference gear applies at once (review fix): raising it lowers the multipliers of a player already seen, with
     * no new observation (the player is bare by then, so a new one adds nothing). The ratchet holds the ratios before
     * the reference gear and doesn't change. Both reference gears come from the player's own best, so no balance number
     * can break the test.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_refgear")
    public static void referenceGearAppliesAtOnce(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        GearScaling.Ratios best = boss.gearBest(p.getUUID());
        h.assertTrue(boss.gearMultipliers().health() > 1.25, "Ascendant gear raises it: x" + boss.gearMultipliers().health());
        p.getInventory().clearContent(); // the hotbar and the armor
        double low = Math.min(best.offense(), best.defense()), high = Math.max(best.offense(), best.defense());
        h.assertTrue(low > 1.05, "both ratios above the reference: " + best);
        double partway = (1 + low) / 2; // above 1, below both ratios: both multipliers drop and stay above x1
        boss.retune(BossTuning.DEFAULT.withReferenceGear(partway));
        CoreTests.eq(h, best, boss.gearBest(p.getUUID()), "the ratchet after reference gear " + partway);
        near(h, GearScaling.health(best.offense() / partway, 0.5), boss.gearMultipliers().health(), 1e-9, "health at reference gear " + partway);
        near(h, GearScaling.damage(best.defense() / partway, 0.5), boss.gearMultipliers().damage(), 1e-9, "damage at reference gear " + partway);
        double above = high * 1.01;
        boss.retune(BossTuning.DEFAULT.withReferenceGear(above));
        CoreTests.eq(h, GearScaling.Multipliers.NONE, boss.gearMultipliers(), "at reference gear " + above + " the set is below it");
        near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "the health back at x1");
        CoreTests.eq(h, best, boss.gearBest(p.getUUID()), "the ratchet after reference gear " + above);
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /**
     * Hits the boss with {@code p}'s magic (past its armor) until {@code p} has dealt {@code effective} health, counted in
     * effective health (above the attribute cap too), in steps of 4 % of the effective max: under the 8 % cap of one hit.
     * The boss is healed to full before each hit, so it never reaches a stage change.
     */
    static void deal(CelestialBoss boss, ServerPlayer p, double effective) {
        for (double left = effective; left > 1e-6; ) {
            float step = (float) Math.min(left, 0.04 * boss.effectiveMaxHealth());
            boss.setHealth(boss.getMaxHealth());
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p, p), step);
            left -= step;
        }
    }

    /**
     * The loot share counts shares of the max health (review fix): each hit as its share of the max health when it
     * landed. A player who dealt 1.2 times the share at x1 stays eligible after the max health triples (it would not with
     * the damage compared to the new max); a later player is measured against the new max: the same damage is only
     * 0.4 times the share then.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_loot_share")
    public static void lootShareKeepsItsShareWhenTheHealthRises(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer early = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        ServerPlayer late = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        boss.retune(BossTuning.legacy());
        double need = ModConfig.BOSS_LOOT_SHARE.get(), atOne = boss.effectiveMaxHealth();
        h.assertTrue(need > 0 && need < 0.3, "a loot share this test can deal: " + need);
        deal(boss, early, 1.2 * need * atOne);
        h.assertTrue(boss.eligiblePlayers().contains(early), "1.2 times the share at x1");
        boss.retune(BossTuning.legacy().withHealth(3));
        near(h, 3 * atOne, boss.effectiveMaxHealth(), 0.1, "the max health tripled (above the attribute cap)");
        h.assertTrue(boss.eligiblePlayers().contains(early), "still eligible after the max health tripled");
        deal(boss, late, 1.2 * need * atOne);
        h.assertFalse(boss.eligiblePlayers().contains(late), "the same damage now: 0.4 times the share");
        deal(boss, late, 1.2 * need * 3 * atOne - 1.2 * need * atOne);
        h.assertTrue(boss.eligiblePlayers().contains(late), "1.2 times the share of the new max");
        CoreTests.cleanUp(h, boss, early);
        h.getLevel().getServer().getPlayerList().remove(late);
        h.succeed();
    }

    /**
     * The killing blow counts toward the loot share (review fix; the bug is older than B1): the share is credited where
     * the hit takes the health (actuallyHurt), before LivingEntity.hurt calls die(), which fixes the loot recipients and
     * records the kill for each one online. A hit counts once: just under the share by 3 %, a hit of 2 % leaves the player
     * 1 % short; then the killing blow takes the last 3 % and the player gets the kill.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_loot_kill")
    public static void killingBlowCountsTowardTheLootShare(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        boss.retune(BossTuning.legacy());
        double need = ModConfig.BOSS_LOOT_SHARE.get();
        h.assertTrue(need > 0.03 && need < 0.9, "a loot share this test can deal: " + need);
        h.assertFalse(Progress.has(p, boss.bossId()), "a fresh player has no kill");
        boss.creditDamage(p, (float) ((need - 0.03) * boss.getMaxHealth()));
        boss.hurt(boss.damageSources().indirectMagic(p, p), boss.getMaxHealth() * 0.02f);
        h.assertFalse(boss.eligiblePlayers().contains(p), "a hit counts once: 1 % short of the share");
        boss.setHealth(boss.getMaxHealth() * 0.03f);
        boss.invulnerableTime = 0;
        boss.hurt(boss.damageSources().indirectMagic(p, p), boss.getMaxHealth() * 0.05f); // under the 8 % cap; 3 % are left
        h.assertTrue(boss.isDeadOrDying(), "the killing blow");
        h.assertTrue(Progress.has(p, boss.bossId()), "the killing blow's share counted: the player is a loot recipient");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }
}
