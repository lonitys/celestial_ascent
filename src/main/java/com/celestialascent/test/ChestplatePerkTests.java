package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.weapons.BossCounters;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The chestplate's perks (spec §3.2; decisions E, B.8, P3), each on its own: on a zombie, and on a boss where the perk
 * reaches one (inside bossHit; lifesteal under its cap).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ChestplatePerkTests {
    private ChestplatePerkTests() {}

    static final String CHEST = "c2_chest";

    /** An Imperial chestplate at {@code stage} with these perks chosen. */
    private static ItemStack chest(int stage, PerkId... perks) {
        return BuildTestKit.piece(Empire.CHESTPLATE.get(), stage, perks);
    }

    /**
     * Battle Lust (decision B.8): a kill gives +15 % on the melee hits of the next 5 s (none for magic); against a boss
     * inside bossHit; a respawn forgets it (BuildStamps through Build.onForget); 5 s after a kill, nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST, timeoutTicks = 200)
    public static void battleLustAfterAKill(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie victim = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4)), target = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 6));
        Zombie again = ArmorPerkKit.zombie(h, new BlockPos(8, 2, 4));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(11, 2, 11));
        Runnable cleanUp = () -> {
            victim.discard();
            target.discard();
            again.discard();
            CoreTests.cleanUp(h, boss, p);
        };
        DamageSource melee = p.damageSources().playerAttack(p);
        try {
            BuildTestKit.wear(p, chest(2, PerkId.BATTLE_LUST));
            GearScoreTests.near(h, 0, Build.percent(p, target, melee), 1e-9, "no kill yet: nothing");
            ArmorPerkKit.kill(p, victim);
            h.assertTrue(victim.isDeadOrDying(), "the zombie is killed");
            GearScoreTests.near(h, PerkValues.BATTLE_LUST, Build.percent(p, target, melee), 1e-6, "after a kill: +15 %");
            float before = target.getHealth();
            target.hurt(p.damageSources().indirectMagic(p, p), 4);
            GearScoreTests.near(h, 4, before - target.getHealth(), 1e-4, "magic: as it is (melee hits only)");
            GearScoreTests.near(h, 1 + PerkValues.BATTLE_LUST, BossCounters.bossHit(boss, melee), 1e-6, "against a boss too, inside bossHit");
            boss.discard(); // no boss stays beside the batch's other players for the 5 s the test waits
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p, false));
            GearScoreTests.near(h, 0, Build.percent(p, target, melee), 1e-9, "a respawn forgets the kill");
            ArmorPerkKit.kill(p, again); // a kill again: the window the check 5 s on sees end
            GearScoreTests.near(h, PerkValues.BATTLE_LUST, Build.percent(p, target, melee), 1e-6, "a new kill: +15 % again");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(PerkValues.BATTLE_LUST_TICKS, () -> {
            try {
                GearScoreTests.near(h, 0, Build.percent(p, target, melee), 1e-9, "5 s on: over");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Padding (decision C.9): +2 max health from the table's item modifier on the chest alone (no behaviour of its own);
     * the gear score leaves it out; it goes with the perk.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST)
    public static void paddingAddsTwoMaxHealth(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            BuildTestKit.wear(p, chest(2));
            BuildTestKit.apply(p);
            float plain = p.getMaxHealth();
            double score = GearScore.maxHealth(p);
            ItemStack padded = chest(2, PerkId.PADDING);
            BuildTestKit.wear(p, padded);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, plain + PerkValues.PADDING_HEALTH, p.getMaxHealth(), 1e-6, "+2 max health");
            List<AttributeModifier> mods = new ArrayList<>();
            padded.forEachModifier(EquipmentSlot.CHEST, (attr, m) -> {
                if (m.id().equals(Build.modifierId("padding_health"))) mods.add(m);
            });
            CoreTests.eq(h, 1, mods.size(), "the table's item modifier on the chest");
            h.assertFalse(Parts.hasBehaviour(PerkId.PADDING), "data alone: no behaviour");
            GearScoreTests.near(h, score, GearScore.maxHealth(p), 0, "the gear score leaves it out");
            BuildTestKit.wear(p, chest(2));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, plain, p.getMaxHealth(), 1e-6, "a chest without it: the health as before");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Lifesteal (decisions E, P3, G.2): 3 % of a melee hit's damage heals, a sweep victim's hit too, magic never. On a
     * boss 3 % of the health it lost, under the 5 % cap.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST)
    public static void lifestealHealsFromEveryMeleeHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie a = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4)), b = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 6));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(11, 2, 11));
        try {
            BuildTestKit.wear(p, chest(3, PerkId.LIFESTEAL));
            p.setHealth(10);
            ArmorPerkKit.struck(p, a, 10);
            GearScoreTests.near(h, 10 + 10 * PerkValues.LIFESTEAL, p.getHealth(), 1e-4, "a melee hit: 3 % of its damage heals");
            float before = p.getHealth();
            b.invulnerableTime = 0;
            b.hurt(p.damageSources().indirectMagic(p, p), 5);
            GearScoreTests.near(h, before, p.getHealth(), 1e-6, "magic: no healing");
            BuildTestKit.swing(p, a);
            before = p.getHealth();
            ArmorPerkKit.struck(p, b, 5);
            GearScoreTests.near(h, before + 5 * PerkValues.LIFESTEAL, p.getHealth(), 1e-4, "a sweep victim's hit heals too");
            before = p.getHealth();
            float bossBefore = boss.getHealth();
            BuildTestKit.meleeHit(p, boss, 10);
            float dealt = bossBefore - boss.getHealth();
            h.assertTrue(dealt > 0, "the boss is hurt: " + dealt);
            GearScoreTests.near(h, before + dealt * PerkValues.LIFESTEAL, p.getHealth(), 1e-4, "a boss's health lost: 3 % (under the 5 % cap)");
        } finally {
            a.discard();
            b.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Bulwark (decision E): a boss's knockback a quarter less (BossKnockback's safe velocity from the cut strength: once,
     * 0.75, not 0.5625), anything else's as it is; a boss's push factor 0.75 (SafePush.of reads it); without the perk 1.
     * The same chest at the same stage, so the knockback resistance is the same.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST)
    public static void bulwarkTakesAQuarterOffBossKnockback(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        try {
            ItemStack bulwark = chest(3, PerkId.BULWARK), plain = chest(3, PerkId.LIFESTEAL);
            BuildTestKit.wear(p, plain);
            BuildTestKit.apply(p);
            double plainBoss = ArmorPerkKit.bossKnock(p), plainOther = ArmorPerkKit.knock(p);
            h.assertTrue(plainBoss > 0 && plainOther > 0, "both knock back: " + plainBoss + ", " + plainOther);
            GearScoreTests.near(h, 1, Build.pushFactor(p), 1e-9, "without Bulwark: a boss's push as it is");
            BuildTestKit.wear(p, bulwark);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, (1 - PerkValues.BULWARK) * plainBoss, ArmorPerkKit.bossKnock(p), 1e-6, "a boss's knockback: a quarter less, once");
            GearScoreTests.near(h, plainOther, ArmorPerkKit.knock(p), 1e-6, "anything else's: as it is");
            GearScoreTests.near(h, 1 - PerkValues.BULWARK, Build.pushFactor(p), 1e-6, "a boss's push: a quarter less (SafePush's factor)");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Bloodrush (decision E): +5 % for each kill of the last 10 s, at most 3 (a fourth changes nothing); a respawn forgets
     * them (Build.onForget); 10 s after a kill, nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST, timeoutTicks = 300)
    public static void bloodrushCountsTheLastKills(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie target = ArmorPerkKit.zombie(h, new BlockPos(4, 2, 8));
        List<Zombie> victims = new ArrayList<>();
        for (int i = 0; i < 5; i++) victims.add(ArmorPerkKit.zombie(h, new BlockPos(6 + 2 * i, 2, 4)));
        Runnable cleanUp = () -> {
            target.discard();
            victims.forEach(Zombie::discard);
            CoreTests.removePlayers(h, p);
        };
        DamageSource melee = p.damageSources().playerAttack(p);
        try {
            BuildTestKit.wear(p, chest(4, PerkId.PADDING, PerkId.BULWARK, PerkId.BLOODRUSH));
            GearScoreTests.near(h, 0, Build.percent(p, target, melee), 1e-9, "no kill: nothing");
            ArmorPerkKit.kill(p, victims.get(0));
            GearScoreTests.near(h, PerkValues.BLOODRUSH, Build.percent(p, target, melee), 1e-6, "one kill: +5 %");
            ArmorPerkKit.kill(p, victims.get(1));
            ArmorPerkKit.kill(p, victims.get(2));
            GearScoreTests.near(h, 3 * PerkValues.BLOODRUSH, Build.percent(p, target, melee), 1e-6, "three kills: +15 %");
            ArmorPerkKit.kill(p, victims.get(3));
            GearScoreTests.near(h, PerkValues.BLOODRUSH_MAX * PerkValues.BLOODRUSH, Build.percent(p, target, melee), 1e-6, "at most 3");
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p, false));
            GearScoreTests.near(h, 0, Build.percent(p, target, melee), 1e-9, "a respawn forgets the kills");
            ArmorPerkKit.kill(p, victims.get(4)); // a kill again: the one the check 10 s on sees run out
            GearScoreTests.near(h, PerkValues.BLOODRUSH, Build.percent(p, target, melee), 1e-6, "a new kill: +5 %");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(PerkValues.BLOODRUSH_TICKS, () -> {
            try {
                GearScoreTests.near(h, 0, Build.percent(p, target, melee), 1e-9, "10 s on: no kill counts");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Second Skin (decisions E, P5): a player-level +4 max absorption under the build's player id. The barrier comes on
     * the first tick with that room and then every 20 s; a part's tick before the room (here the build's tick alone; a
     * real tick syncs the room first) gives none and spends nothing; a spent one waits; a higher absorption (Absorption
     * II's) is never lowered. The chest off, the room goes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST)
    public static void secondSkinKeepsABarrier(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            BuildTestKit.wear(p, chest(4, PerkId.PADDING, PerkId.BULWARK, PerkId.SECOND_SKIN));
            Build.tick(p);
            GearScoreTests.near(h, 0, p.getAbsorptionAmount(), 1e-9, "no room yet: no barrier");
            BuildTestKit.tick(p);
            GearScoreTests.near(h, PerkValues.SECOND_SKIN, p.getMaxAbsorption(), 1e-6, "room for the barrier: +4 max absorption");
            h.assertTrue(p.getAttribute(Attributes.MAX_ABSORPTION).getModifier(Build.playerModifierId("second_skin_absorption")) != null,
                    "under the build's player id");
            GearScoreTests.near(h, PerkValues.SECOND_SKIN, p.getAbsorptionAmount(), 1e-6, "the barrier: 4 absorption");
            p.setAbsorptionAmount(1);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 1, p.getAbsorptionAmount(), 1e-6, "spent: not again within 20 s");
            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() - PerkValues.SECOND_SKIN_EVERY);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, PerkValues.SECOND_SKIN, p.getAbsorptionAmount(), 1e-6, "20 s on: back to 4");
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1)); // room for 8 more
            p.setAbsorptionAmount(6);
            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() - PerkValues.SECOND_SKIN_EVERY);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 6, p.getAbsorptionAmount(), 1e-6, "a barrier due over 6 absorption: 6 stays, never lowered to 4");
            p.removeEffect(MobEffects.ABSORPTION);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0, p.getMaxAbsorption(), 1e-9, "the chest off: no room left");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Titan Heart (decision E): +10 % while the wearer has more than 80 % of its health (at 79 % nothing, at 81 % again),
     * melee hits only, against a boss inside bossHit.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST)
    public static void titanHeartWhileAboveEightyPercent(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie z = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(11, 2, 11));
        try {
            BuildTestKit.wear(p, chest(5, PerkId.TITAN_HEART));
            DamageSource melee = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, PerkValues.TITAN_HEART, Build.percent(p, z, melee), 1e-6, "full health: +10 %");
            GearScoreTests.near(h, 1 + PerkValues.TITAN_HEART, BossCounters.bossHit(boss, melee), 1e-6, "against a boss, inside bossHit");
            float before = z.getHealth();
            z.hurt(p.damageSources().indirectMagic(p, p), 4);
            GearScoreTests.near(h, 4, before - z.getHealth(), 1e-4, "magic: as it is (melee hits only)");
            p.setHealth(p.getMaxHealth() * 0.79f);
            GearScoreTests.near(h, 0, Build.percent(p, z, melee), 1e-9, "at 79 %: nothing");
            p.setHealth(p.getMaxHealth() * 0.81f);
            GearScoreTests.near(h, PerkValues.TITAN_HEART, Build.percent(p, z, melee), 1e-6, "at 81 %: again");
        } finally {
            z.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Unbending (decision E): +4 max health. A hit that takes more than 30 % of the max health after armour deals 15 %
     * less; a lighter one deals what it did; a fixed cost passes. The same stage, so the stage ward is the same.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CHEST)
    public static void unbendingCutsAHeavyHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        try {
            DamageSource magic = p.damageSources().magic();
            BuildTestKit.wear(p, chest(5, PerkId.TITAN_HEART));
            BuildTestKit.apply(p);
            float plainMax = p.getMaxHealth();
            float plainHeavy = ArmorPerkKit.lost(p, magic, 12), plainLight = ArmorPerkKit.lost(p, magic, 6);
            BuildTestKit.wear(p, chest(5, PerkId.UNBENDING));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, plainMax + PerkValues.UNBENDING_HEALTH, p.getMaxHealth(), 1e-6, "+4 max health");
            GearScoreTests.near(h, (1 - PerkValues.UNBENDING) * plainHeavy, ArmorPerkKit.lost(p, magic, 12), 1e-3,
                    "a hit over 30 % of the max health: 15 % less");
            GearScoreTests.near(h, plainLight, ArmorPerkKit.lost(p, magic, 6), 1e-4, "a lighter one: as it is");
            GearScoreTests.near(h, 12, ArmorPerkKit.lost(p, p.damageSources().starve(), 12), 1e-4, "a fixed cost passes");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}
