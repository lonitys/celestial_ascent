package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.projectile.windcharge.WindCharge;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Vanilla's knockback from a boss's or a boss minion's hit is made safe ({@code BossKnockback}, {@link SafePush#knockback}):
 * it never carries anyone into lava or over the void, it stays vanilla's where it lands on ground, and nobody else's
 * knockback is touched. Mock survival players (no physics: the knockback is read from the velocity right after the hit
 * and followed with vanilla's flight, {@link SafePushTests#flight}, both with and without the first tick's ground
 * friction), attackers without AI.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BossKnockbackTests {
    private BossKnockbackTests() {}

    /** These tests build their own ground (and lava) above the floor: a batch of their own. */
    private static final String BATCH = "boss_knockback";
    /** Height of the ground blocks the tests build; the players stand one higher. */
    private static final int Y = 20;
    private static final double TOP = Y + 1;
    private static final Block GROUND = Blocks.SMOOTH_STONE;
    /** Survival players cannot be hurt for their first 60 ticks: the hits come after. */
    private static final int HIT_AT = 61;
    /** Vanilla's knockback from a hit ({@code LivingEntity.hurt}): its strength (a float, as vanilla hands it on). */
    private static final double HIT = 0.4F;
    /** Vanilla's lift from the ground: at most 0.4 (a double), however strong the knockback. */
    private static final double LIFT = 0.4;
    /** A Frost Shardling's own knockback on top of its bite (its attack knockback 0.5, halved as vanilla's melee does). */
    private static final double BITE = 0.25;

    /**
     * A boss's hit ({@link CelestialBoss#strike}) on a player standing one block from a lava pool, the boss on the far
     * side: vanilla's knockback (0.4 away, 0.4 up) would carry it 1.9 to 2.9 blocks, into the lava. It comes shorter,
     * with its lift, and lands on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void bossHitNeverLandsInLava(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        rig.lavaPool(6, 10, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 5.5));
                rig.ready(p, Vec3.ZERO);
                rig.assertUnsafe(p, new Vec3(HIT, LIFT, 0), "lava");
                h.assertTrue(boss.strike(p, 1), "the hit lands");
                rig.assertShortened(p, HIT, "a boss's hit by the lava");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /** The same by the void: one block from the edge of ground with nothing under it beyond, the boss on the far side. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void bossHitNeverLandsOverTheVoid(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 5.5));
                rig.ready(p, Vec3.ZERO);
                rig.assertUnsafe(p, new Vec3(HIT, LIFT, 0), "the void");
                h.assertTrue(boss.strike(p, 1), "the hit lands");
                rig.assertShortened(p, HIT, "a boss's hit by the void");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * Over ground a boss's knockback is exactly vanilla's. Two players on wide ground, already moving a little, one hit
     * by the boss, the other by a zombie standing at the same offset (diagonally behind it): the same velocity, and it is
     * vanilla's formula (half their velocity, plus 0.4 away from the attacker, 0.4 up). A third player one block from the
     * ground's edge, hit by the same boss toward it, gets a shorter one: the boss's knockback is the framework's, which
     * leaves it vanilla's where it lands on ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void bossKnockbackOverGroundIsVanillas(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 15, 0, 15);
        ServerPlayer byBoss = rig.player(new Vec3(8.0, TOP, 4.5));
        ServerPlayer byZombie = rig.player(new Vec3(8.0, TOP, 11.5));
        ServerPlayer atEdge = rig.player(new Vec3(15.0, TOP, 1.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(5.0, TOP, 1.5)); // 3 back, 3 to the side of the first
                Zombie zombie = rig.zombie(new Vec3(5.0, TOP, 8.5)); // the same offset from the second
                Vec3 moving = new Vec3(0.06, 0, -0.03);
                rig.ready(byBoss, moving);
                rig.ready(byZombie, moving);
                h.assertTrue(boss.strike(byBoss, 1), "the boss's hit lands");
                h.assertTrue(zombie.doHurtTarget(byZombie), "the zombie's hit lands");
                Vec3 away = new Vec3(3, 0, 3).normalize().scale(HIT);
                Vec3 vanilla = new Vec3(moving.x / 2 + away.x, Math.min(LIFT, moving.y / 2 + HIT), moving.z / 2 + away.z);
                Vec3 boss1 = byBoss.getDeltaMovement(), zombie1 = byZombie.getDeltaMovement();
                h.assertTrue(boss1.distanceTo(vanilla) < 1e-9, "the boss's knockback is vanilla's formula, " + boss1 + " vs " + vanilla);
                h.assertTrue(boss1.distanceTo(zombie1) < 1e-9, "and the zombie's, " + boss1 + " vs " + zombie1);

                rig.ready(atEdge, Vec3.ZERO);
                h.assertTrue(boss.strike(atEdge, 1), "the hit at the edge lands");
                rig.assertShortened(atEdge, HIT, "the boss's hit at the edge");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A vanilla zombie's hit by the lava is left alone: two players one block from a lava pool, one hit by a zombie, the
     * other by a boss, each from the far side. The zombie's knockback is vanilla's in full and would carry its player
     * into the lava; the boss's comes shorter and lands on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void vanillaZombieHitIsLeftAlone(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 1, 11);
        rig.lavaPool(6, 10, 1, 11);
        ServerPlayer byZombie = rig.player(new Vec3(5.0, TOP, 2.5));
        ServerPlayer byBoss = rig.player(new Vec3(5.0, TOP, 8.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                Zombie zombie = rig.zombie(new Vec3(2.5, TOP, 2.5));
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 8.5));
                rig.ready(byZombie, Vec3.ZERO);
                rig.ready(byBoss, Vec3.ZERO);
                h.assertTrue(zombie.doHurtTarget(byZombie), "the zombie's hit lands");
                Vec3 v = byZombie.getDeltaMovement();
                h.assertTrue(v.distanceTo(new Vec3(HIT, LIFT, 0)) < 1e-9, "the zombie's knockback is vanilla's in full, " + v);
                rig.assertUnsafe(byZombie, v, "lava");
                h.assertTrue(boss.strike(byBoss, 1), "the boss's hit lands");
                rig.assertShortened(byBoss, HIT, "the boss's hit by the lava");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A boss minion's bite by the void: a Frost Shardling bites a player one block from the edge, from the far side and
     * facing it. Vanilla knocks the player back twice, the hit's own 0.4 and the shardling's own 0.25 on top
     * ({@code BossMinion.doHurtTarget}): 0.45 away, 0.4 up, over the edge. Both are made safe: it lands on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void minionBiteNeverLandsOverTheVoid(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 12.5)); // the shardling's boss, out of the way
                BossMinion shardling = rig.minion(boss, new Vec3(3.5, TOP, 5.5), -90); // faces +x, toward the player
                rig.ready(p, Vec3.ZERO);
                double vanilla = HIT / 2 + BITE;
                rig.assertUnsafe(p, new Vec3(vanilla, LIFT, 0), "the void");
                h.assertTrue(shardling.doHurtTarget(p), "the bite lands");
                rig.assertShortened(p, vanilla, "a minion's bite by the void");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A projectile of a boss's (a Tide Titan's trident, a reflected arrow) by the void: a hit whose attacker is the boss
     * and whose direct cause is its trident, flying toward the edge, on a player one block from it. Vanilla knocks the
     * player 0.4 along the trident's flight, over the edge; it comes shorter and lands on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void bossProjectileNeverLandsOverTheVoid(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 5.5));
                ThrownTrident trident = new ThrownTrident(h.getLevel(), boss, new ItemStack(Items.TRIDENT));
                trident.setDeltaMovement(1.5, -0.1, 0);
                rig.ready(p, Vec3.ZERO);
                rig.assertUnsafe(p, new Vec3(HIT, LIFT, 0), "the void");
                h.assertTrue(p.hurt(p.damageSources().trident(trident, boss), 1), "the trident's hit lands");
                rig.assertShortened(p, HIT, "a boss's trident by the void");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A boss's area hit ({@link CelestialBoss#hitArea}: the hit, then a push away from its centre with 0.35 of it up) on
     * a player one block from a lava pool, the boss and the centre on the far side, with the strongest push a boss uses
     * (1.6): added raw to the hit's knockback it would throw the player 10 to 15 blocks, into the lava. The combined
     * velocity is made safe: it lands on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void hitAreaNeverThrowsIntoLava(GameTestHelper h) {
        hitAreaByAnEdge(h, true);
    }

    /** The same by the void. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void hitAreaNeverThrowsOverTheVoid(GameTestHelper h) {
        hitAreaByAnEdge(h, false);
    }

    private static void hitAreaByAnEdge(GameTestHelper h, boolean lava) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        if (lava) rig.lavaPool(6, 10, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 5.5));
                rig.ready(p, Vec3.ZERO);
                Vec3 center = h.absoluteVec(new Vec3(2.5, TOP, 5.5));
                double push = 1.6;
                rig.assertOffGround(p, new Vec3(push, LIFT + 0.35 * push, 0)); // in the lava, or past it
                boss.hitArea(center, 4, 1, push);
                Vec3 v = p.getDeltaMovement();
                String what = "an area hit by " + (lava ? "the lava" : "the void");
                h.assertTrue(v.y > LIFT + 0.35 * push - 1e-6, what + ": the push's lift kept, " + v);
                h.assertTrue(v.x >= 0 && v.x < push && Math.abs(v.z) < 1e-9, what + ": not thrown in full, " + v);
                h.assertTrue(p.hurtMarked && p.hasImpulse, what + ": the player's client gets it");
                rig.assertLandsOnGround(p, what);
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * An arrow the ward reflects belongs to the boss and keeps no bow: its shooter's Punch (a raw push in vanilla's arrow
     * hit, no knockback event) is gone. A player's Punch II arrow hits the warded boss ({@code BossAi.onImpact}, as
     * NeoForge calls it), flies back and hits a player one block from the void: only the hit's own knockback, made safe,
     * and it lands on the ground. With the bow kept, the Punch would add 1.2 a tick toward the edge.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void reflectedArrowLosesItsPunch(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        ServerPlayer archer = rig.player(new Vec3(5.0, TOP, 12.5));
        Arrow[] arrow = {null};
        h.runAfterDelay(HIT_AT, () -> {
            CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 12.5));
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            ItemStack bow = new ItemStack(Items.BOW);
            bow.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PUNCH), 2);
            Arrow a = new Arrow(h.getLevel(), archer, new ItemStack(Items.ARROW), bow);
            a.setDeltaMovement(-2, 0, 0);
            BossAi.onImpact(new ProjectileImpactEvent(a, new EntityHitResult(boss)));
            h.assertTrue(a.getOwner() == boss, "the reflected arrow is the boss's");
            h.assertTrue(a.getWeaponItem() == null, "and keeps no bow");
            h.assertTrue(a.getDeltaMovement().x > 1.9, "flying back, " + a.getDeltaMovement());
            a.moveTo(h.absoluteVec(new Vec3(3.4, TOP + 1, 5.5)));
            rig.ready(p, Vec3.ZERO);
            h.getLevel().addFreshEntity(a);
            arrow[0] = a;
        });
        h.runAfterDelay(HIT_AT + 4, () -> {
            try {
                h.assertTrue(arrow[0] != null && arrow[0].isRemoved(), "the arrow hit the player");
                h.assertTrue(p.getDeltaMovement().x > 0 && p.getDeltaMovement().x < HIT, "only the hit's knockback, made safe, " + p.getDeltaMovement());
                rig.assertLandsOnGround(p, "a reflected Punch arrow by the void");
            } finally {
                if (arrow[0] != null) arrow[0].discard();
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * An explosion whose source a boss owns (a wind charge or a fireball the ward reflected) knocks back safely: two players
     * one block from the void, each next to an explosion on the far side, one from a boss's wind charge, the other from a
     * wind charge of nobody's. Its knockback would carry either over the edge: the boss's comes shorter and lands on the
     * ground, the other is left as it is.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void bossExplosionKnockbackIsMadeSafe(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 1, 14);
        ServerPlayer byBoss = rig.player(new Vec3(5.0, TOP, 3.5));
        ServerPlayer byNobody = rig.player(new Vec3(5.0, TOP, 12.5));
        h.runAfterDelay(1, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 8.0));
                WindCharge owned = new WindCharge(EntityType.WIND_CHARGE, h.getLevel()), stray = new WindCharge(EntityType.WIND_CHARGE, h.getLevel());
                owned.setOwner(boss);
                rig.ready(byBoss, Vec3.ZERO);
                rig.ready(byNobody, Vec3.ZERO);
                Vec3 a = h.absoluteVec(new Vec3(3.5, TOP, 3.5)), b = h.absoluteVec(new Vec3(3.5, TOP, 12.5));
                h.getLevel().explode(owned, a.x, a.y, a.z, 2.0F, Level.ExplosionInteraction.NONE);
                h.getLevel().explode(stray, b.x, b.y, b.z, 2.0F, Level.ExplosionInteraction.NONE);
                rig.assertOffGround(byNobody, byNobody.getDeltaMovement());
                h.assertTrue(byBoss.getDeltaMovement().x >= 0, "the boss's still pushes away (or only lifts), " + byBoss.getDeltaMovement());
                rig.assertLandsOnGround(byBoss, "a boss's explosion by the void");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * The Void set's dash refuses damage without leaving it on NeoForge's damage stack (a cancelled incoming-damage event
     * would: NeoForge 21.1 pushes the damage, then returns without popping it, and a stale boss damage could claim a
     * later knockback). A player in the full set dashes: a zombie's hit does nothing, the stack stays empty; falling out
     * of the world still hurts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void voidDashLeavesNoStaleDamage(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer p = rig.player(new Vec3(5.5, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Abyss.VOID_HELMET.get()));
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Abyss.VOID_CHESTPLATE.get()));
                p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Abyss.VOID_LEGGINGS.get()));
                p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Abyss.VOID_BOOTS.get()));
                ArmorSets.onKey(p, 0); // the dash
                Zombie zombie = rig.zombie(new Vec3(3.5, TOP, 5.5));
                float health = p.getHealth();
                h.assertFalse(p.hurt(p.damageSources().mobAttack(zombie), 4), "the dash shrugs the hit off");
                CoreTests.eq(h, health, p.getHealth(), "health after the refused hit");
                h.assertTrue(p.damageContainers.isEmpty(), "no damage left on the stack, " + p.damageContainers.size());
                h.assertTrue(p.hurt(p.damageSources().fellOutOfWorld(), 1), "falling out of the world still hurts");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A stale boss damage on the victim's stack claims no knockback: a boss's hit whose incoming-damage event a listener
     * cancels (NeoForge 21.1 leaves its damage on the stack then), and in the same tick another mod's shove toward the
     * void, outside any hurt. The shove is vanilla's in full: the boss is not the victim's last attacker.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void staleBossDamageClaimsNoKnockback(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 5.5));
                rig.ready(p, Vec3.ZERO);
                CancelDamage.victim = p;
                h.assertFalse(boss.strike(p, 1), "the cancelled hit does not land");
                CancelDamage.victim = null;
                h.assertTrue(p.damageContainers.size() == 1 && p.damageContainers.peek().getSource().getEntity() == boss,
                        "the boss's damage stays on the stack, " + p.damageContainers.size());
                p.knockback(HIT, -1, 0); // another mod's shove toward the void
                Vec3 v = p.getDeltaMovement();
                h.assertTrue(v.distanceTo(new Vec3(HIT, LIFT, 0)) < 1e-9, "the shove is vanilla's in full, " + v);
            } finally {
                CancelDamage.victim = null;
                p.damageContainers.clear();
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A shove right after a boss's hit, in the same tick but outside its hurt, is not the boss's: the boss is the
     * victim's last attacker this tick, but no boss damage is under way. Vanilla's knockback on top of the hit's safe
     * one, in full, toward the void.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void sameTickShoveAfterABossHitIsLeftAlone(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 2, 8);
        ServerPlayer p = rig.player(new Vec3(5.0, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 5.5));
                rig.ready(p, Vec3.ZERO);
                h.assertTrue(boss.strike(p, 1), "the hit lands");
                h.assertTrue(p.getLastHurtByMob() == boss && p.getLastHurtByMobTimestamp() == p.tickCount, "the boss is the last attacker, this tick");
                Vec3 hit = p.getDeltaMovement();
                h.assertTrue(hit.x < HIT - 1e-6, "the hit's knockback was made safe, " + hit);
                p.knockback(HIT, -1, 0);
                Vec3 v = p.getDeltaMovement(), vanilla = new Vec3(hit.x / 2 + HIT, Math.min(LIFT, hit.y / 2 + HIT), 0);
                h.assertTrue(v.distanceTo(vanilla) < 1e-9, "the shove is vanilla's in full, " + v + " vs " + vanilla);
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * Knockback resistance counts as in vanilla: at 0.5 a boss's hit half a block from the void knocks back half as hard
     * (0.2 away, 0.2 up) and that is still made safe; at 1 it does nothing at all, the velocity untouched.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void knockbackResistanceIsHonoured(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 5, 1, 11);
        ServerPlayer half = rig.player(new Vec3(5.5, TOP, 3.5)), full = rig.player(new Vec3(5.0, TOP, 9.5));
        half.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        full.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        h.runAfterDelay(HIT_AT, () -> {
            try {
                CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 3.5));
                rig.ready(half, Vec3.ZERO);
                rig.ready(full, Vec3.ZERO);
                double reduced = HIT * 0.5;
                rig.assertUnsafe(half, new Vec3(reduced, reduced, 0), "the void");
                h.assertTrue(boss.strike(half, 1), "the hit on the half resistant player lands");
                Vec3 v = half.getDeltaMovement();
                h.assertTrue(v.x > 0.02 && v.x < reduced - 1e-6 && Math.abs(v.y - reduced) < 1e-9, "half as hard, made safe, " + v);
                rig.assertLandsOnGround(half, "half resistant by the void");
                boss.moveTo(h.absoluteVec(new Vec3(1.5, TOP, 9.5)));
                h.assertTrue(boss.strike(full, 1), "the hit on the fully resistant player lands");
                h.assertTrue(full.getDeltaMovement().equals(Vec3.ZERO) && !full.hasImpulse, "fully resistant: no knockback, " + full.getDeltaMovement());
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /** Cancels the incoming damage of one victim (a test's), as a mod's damage immunity might. */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class CancelDamage {
        private CancelDamage() {}

        static LivingEntity victim;

        @SubscribeEvent
        public static void incoming(LivingIncomingDamageEvent e) {
            if (victim != null && e.getEntity() == victim) e.setCanceled(true);
        }
    }

    /**
     * The dash refuses damage as vanilla's invulnerability does, not more: {@code /kill} (generic_kill, which bypasses
     * invulnerability) kills a player in the full Void set during a dash, and the dash does not refuse a creative player's
     * hit (asked of the invulnerability check: the GameTest server has PvP off); a zombie's hit still does nothing.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void voidDashYieldsToKill(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer p = rig.player(new Vec3(5.5, TOP, 5.5));
        ServerPlayer admin = rig.player(new Vec3(9.5, TOP, 9.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                rig.wear(p, Abyss.VOID_HELMET.get(), Abyss.VOID_CHESTPLATE.get(), Abyss.VOID_LEGGINGS.get(), Abyss.VOID_BOOTS.get());
                ArmorSets.onKey(p, 0); // the dash
                Zombie zombie = rig.zombie(new Vec3(3.5, TOP, 5.5));
                h.assertFalse(p.hurt(p.damageSources().mobAttack(zombie), 4), "the dash shrugs a zombie's hit off");
                admin.setGameMode(GameType.CREATIVE);
                h.assertFalse(p.isInvulnerableTo(p.damageSources().playerAttack(admin)), "the dash does not refuse a creative player's hit");
                var server = h.getLevel().getServer();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "kill " + p.getStringUUID());
                h.assertTrue(p.isDeadOrDying(), "/kill kills during the dash");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * The Ascendant set's immunities (lava and fire, falls, drowning, freezing, suffocation, the void, starving, wither)
     * refuse damage through the invulnerability check, so nothing is left on NeoForge's damage stack: a wearer wading in
     * lava for a second (vanilla's {@code lavaHurt}, which hurts every tick) keeps an empty stack and all its health, and
     * so does each other immunity. Other damage still hurts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void ascendantImmunitiesLeaveNoStaleDamage(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer p = rig.player(new Vec3(5.5, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                rig.wear(p, Abyss.ASC_HELMET.get(), Abyss.ASC_CHESTPLATE.get(), Abyss.ASC_LEGGINGS.get(), Abyss.ASC_BOOTS.get());
                float health = p.getHealth();
                for (int i = 0; i < 20; i++) p.lavaHurt();
                h.assertTrue(p.damageContainers.isEmpty(), "a second in lava leaves no damage on the stack, " + p.damageContainers.size());
                var src = p.damageSources();
                for (DamageSource s : List.of(src.lava(), src.inFire(), src.onFire(), src.fall(), src.drown(), src.freeze(), src.inWall(),
                        src.fellOutOfWorld(), src.starve(), src.wither())) {
                    h.assertFalse(p.hurt(s, 4), s.getMsgId() + " is refused");
                }
                h.assertTrue(p.damageContainers.isEmpty(), "the immunities leave no damage on the stack, " + p.damageContainers.size());
                CoreTests.eq(h, health, p.getHealth(), "health after them");
                h.assertTrue(p.hurt(src.generic(), 1), "other damage still hurts");
            } finally {
                p.clearFire();
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * The Ascendant set's void rescue still works now that the void's damage is refused before it is taken. Below the
     * world the void's hit is refused, leaving the stack empty, and asking moves no one (the invulnerability check may be
     * asked more than once: it has no side effects); the set's own tick brings the wearer back to its last footing.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void ascendantVoidRescueStillWorks(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer p = rig.player(new Vec3(5.5, TOP, 5.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                rig.wear(p, Abyss.ASC_HELMET.get(), Abyss.ASC_CHESTPLATE.get(), Abyss.ASC_LEGGINGS.get(), Abyss.ASC_BOOTS.get());
                p.setOnGround(true);
                ArmorSets.onTick(new PlayerTickEvent.Post(p)); // the set's tick notes the footing
                BlockPos footing = p.blockPosition();
                p.setOnGround(false);
                int bottom = h.getLevel().getMinBuildHeight();
                p.moveTo(p.getX(), bottom - 70, p.getZ());
                h.assertFalse(p.hurt(p.damageSources().fellOutOfWorld(), 4), "the void's hit is refused");
                h.assertTrue(p.damageContainers.isEmpty(), "and leaves no damage on the stack, " + p.damageContainers.size());
                h.assertTrue(p.getY() < bottom, "asking moves no one, at " + p.getY());
                ArmorSets.onTick(new PlayerTickEvent.Post(p)); // the set's tick: the rescue
                CoreTests.eq(h, footing.above(), p.blockPosition(), "back at its last footing");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * The Titan set's frost refuses freezing through the invulnerability check too, leaving nothing on the damage stack:
     * a wearer with a frost piece takes no freezing damage; one in a Titan set without frost does.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH, skyAccess = true)
    public static void titanFrostRefusesFreezingWithoutStaleDamage(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer frost = rig.player(new Vec3(5.5, TOP, 5.5));
        ServerPlayer plain = rig.player(new Vec3(9.5, TOP, 9.5));
        h.runAfterDelay(HIT_AT, () -> {
            try {
                for (ServerPlayer p : List.of(frost, plain)) rig.wear(p, Titans.HELMET.get(), Titans.CHESTPLATE.get(), Titans.LEGGINGS.get(), Titans.BOOTS.get());
                frost.getItemBySlot(EquipmentSlot.HEAD).set(Titans.ELEMENT.get(), Element.FROST);
                float health = frost.getHealth();
                h.assertFalse(frost.hurt(frost.damageSources().freeze(), 2), "a frost piece refuses freezing");
                h.assertTrue(frost.damageContainers.isEmpty(), "and leaves no damage on the stack, " + frost.damageContainers.size());
                CoreTests.eq(h, health, frost.getHealth(), "health after the refused freezing");
                h.assertTrue(plain.hurt(plain.damageSources().freeze(), 2), "without frost, freezing hurts");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /** The ground, lava, players and attackers of one test, all taken away again by {@link #cleanUp}. */
    private static final class Rig {
        private final GameTestHelper h;
        private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
        private final List<Entity> entities = new ArrayList<>();
        private final List<ServerPlayer> players = new ArrayList<>();

        Rig(GameTestHelper h) {
            this.h = h;
            h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful cancels mob damage to players
        }

        private void set(BlockPos rel, BlockState state) {
            before.putIfAbsent(rel, h.getBlockState(rel));
            h.setBlock(rel, state);
        }

        /** Ground blocks at {@link #Y} from x0 to x1 and z0 to z1. */
        void ground(int x0, int x1, int z0, int z1) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) set(new BlockPos(x, Y, z), GROUND.defaultBlockState());
            }
        }

        /** Lava sources at {@link #Y} from x0 to x1 and z0 to z1, in a basin of ground blocks (under it, a rim round the far sides). */
        void lavaPool(int x0, int x1, int z0, int z1) {
            for (int x = x0; x <= x1 + 1; x++) {
                for (int z = z0 - 1; z <= z1 + 1; z++) {
                    set(new BlockPos(x, Y - 1, z), GROUND.defaultBlockState());
                    if (x > x1 || z < z0 || z > z1) set(new BlockPos(x, Y, z), GROUND.defaultBlockState());
                }
            }
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) set(new BlockPos(x, Y, z), Blocks.LAVA.defaultBlockState());
            }
        }

        ServerPlayer player(Vec3 rel) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
            players.add(p);
            return p;
        }

        /** Puts a full set on {@code p}: helmet, chestplate, leggings, boots. */
        void wear(ServerPlayer p, Item helmet, Item chest, Item legs, Item boots) {
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(helmet));
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(chest));
            p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(legs));
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(boots));
        }

        /** A Frost Titan without AI (it neither moves nor attacks; the test's hits are its only ones). */
        CelestialBoss boss(Vec3 rel) {
            CelestialBoss b = h.spawn(Titans.FROST_TITAN.get(), rel);
            b.setNoAi(true);
            b.skipIntro();
            entities.add(b);
            return b;
        }

        Zombie zombie(Vec3 rel) {
            Zombie z = h.spawn(EntityType.ZOMBIE, rel);
            z.setNoAi(true);
            entities.add(z);
            return z;
        }

        /** A Frost Shardling of {@code boss}'s, without AI, facing {@code yaw}. */
        BossMinion minion(CelestialBoss boss, Vec3 rel, float yaw) {
            BossMinion m = h.spawn(Titans.FROST_SHARDLING.get(), rel);
            m.setNoAi(true);
            m.setBoss(boss);
            m.setYRot(yaw);
            m.setYHeadRot(yaw);
            m.setYBodyRot(yaw);
            entities.add(m);
            return m;
        }

        /** Readies a player for its hit: on the ground, moving at {@code v} (mock players have no physics of their own). */
        void ready(ServerPlayer p, Vec3 v) {
            p.setOnGround(true);
            p.setDeltaMovement(v);
            p.hurtMarked = false;
            p.hasImpulse = false;
        }

        /** The absolute height of the ground's top. */
        double top() {
            return h.absoluteVec(new Vec3(0, TOP, 0)).y;
        }

        /** The block under an absolute position, at the ground's height. */
        BlockState under(Vec3 abs) {
            Vec3 rel = h.relativeVec(abs);
            return h.getBlockState(new BlockPos(Mth.floor(rel.x), Y, Mth.floor(rel.z)));
        }

        /** {@code v} (vanilla's knockback, say) would carry {@code p} off the ground: into {@code what}. */
        void assertUnsafe(ServerPlayer p, Vec3 v, String what) {
            for (double first : new double[]{0.91, 0.546}) {
                Vec3 lands = SafePushTests.flight(p.position(), v, top(), 0.08, false, first);
                BlockState there = under(lands);
                boolean lava = there.getFluidState().is(FluidTags.LAVA);
                h.assertTrue(what.equals("lava") ? lava : there.isAir(),
                        "the full knockback " + v + " comes down in " + what + " (first tick " + first + "), at " + h.relativeVec(lands));
            }
        }

        /** {@code v} would carry {@code p} off the ground, both with and without the first tick's ground friction. */
        void assertOffGround(ServerPlayer p, Vec3 v) {
            for (double first : new double[]{0.91, 0.546}) {
                Vec3 lands = SafePushTests.flight(p.position(), v, top(), 0.08, false, first);
                h.assertFalse(under(lands).is(GROUND), "the full push " + v + " comes down off the ground (first tick " + first + "), at " + h.relativeVec(lands));
            }
        }

        /**
         * {@code p}'s velocity is a knockback away from its attacker (+x), shorter than vanilla's {@code vanillaX}, with
         * vanilla's lift (0.4 from the ground), that its client gets and that lands on the ground both with and without
         * the first tick's ground friction.
         */
        void assertShortened(ServerPlayer p, double vanillaX, String what) {
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.x > 0.05 && v.x < vanillaX - 1e-6 && Math.abs(v.z) < 1e-9, what + ": a shorter knockback away, " + v);
            h.assertTrue(Math.abs(v.y - LIFT) < 1e-9, what + ": with vanilla's lift, " + v);
            h.assertTrue(p.hurtMarked && p.hasImpulse, what + ": the player's client gets it");
            assertLandsOnGround(p, what);
        }

        /** {@code p}'s velocity comes down on the ground, both with and without the first tick's ground friction. */
        void assertLandsOnGround(ServerPlayer p, String what) {
            Vec3 v = p.getDeltaMovement();
            for (double first : new double[]{0.91, 0.546}) {
                Vec3 lands = SafePushTests.flight(p.position(), v, top(), 0.08, false, first);
                h.assertTrue(under(lands).is(GROUND), what + ": it comes down on the ground (first tick " + first + "), at " + h.relativeVec(lands));
            }
        }

        void cleanUp() {
            entities.forEach(Entity::discard);
            for (ServerPlayer p : players) { // what a player who died dropped goes too
                if (p.isDeadOrDying()) h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6)).forEach(Entity::discard);
            }
            players.forEach(p -> h.getLevel().getServer().getPlayerList().remove(p));
            List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(before.entrySet());
            for (int i = blocks.size() - 1; i >= 0; i--) h.setBlock(blocks.get(i).getKey(), blocks.get(i).getValue()); // the lava first
        }
    }
}
