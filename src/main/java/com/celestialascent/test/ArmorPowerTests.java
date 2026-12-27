package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.StageWard;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildEvents;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.socket.ArmorPowers;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithFallDamage;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/**
 * The armour socket powers (spec §4.1-§4.3; decisions F, B.4, B.5, B.6, B.12, B.13, B.15; answer Q1): each from every
 * worn piece, its copies counted at most three times over the build and its values times that count; never a slow on a
 * boss; dodges rolled once per hit, never against a hazard or a fixed cost; the capped health on the player. Husks, not
 * zombies, wherever a mob's health or fire is read: the test floor lets the sun through and a zombie burns by day.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArmorPowerTests {
    private ArmorPowerTests() {}

    static final String POWERS = "c2_armor_powers";

    /**
     * Frost Titan (decisions F, B.5, B.12): the attacker of a blow is slowed for 1 s a copy (two copies: 2 s of Slowness
     * I); a boss's blow lands and slows no boss; an arrow's shooter is no blow's attacker.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void frostArmorSlowsAttackersButNoBoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4), archer = husk(h, 6, 7);
        SentinelConstruct boss = boss(h, 11, 11);
        try {
            Bosses2Tests.hurtable(p);
            BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "frost_titan", "frost_titan"));
            h.assertTrue(p.hurt(p.damageSources().mobAttack(husk), 1), "the husk's blow lands");
            MobEffectInstance slow = husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null, "the husk that struck is slowed");
            CoreTests.eq(h, 2 * PowerValues.FROST_ARMOR_TICKS, slow.getDuration(), "two copies: 2 s");
            CoreTests.eq(h, 0, slow.getAmplifier(), "Slowness I");
            p.invulnerableTime = 0;
            h.assertTrue(boss.strike(p, 1), "the boss's blow lands");
            h.assertFalse(boss.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a boss's blow: the boss is never slowed");
            p.invulnerableTime = 0;
            Arrow arrow = new Arrow(h.getLevel(), archer, new ItemStack(Items.ARROW), null);
            h.assertTrue(p.hurt(p.damageSources().arrow(arrow, archer), 1), "the arrow lands");
            arrow.discard();
            h.assertFalse(archer.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "an arrow is no blow: its shooter is not slowed");
            husk.removeAllEffects();
            p.invulnerableTime = 0;
            Bosses2Tests.raiseShield(h, p, husk);
            float before = p.getHealth();
            p.hurt(p.damageSources().mobAttack(husk), 1);
            CoreTests.eq(h, before, p.getHealth(), "the shield blocked the blow whole");
            h.assertFalse(husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a blocked blow did not land: its attacker is left alone");
            p.stopUsingItem();
            p.invulnerableTime = 0;
            p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(4);
            p.setAbsorptionAmount(4);
            p.hurt(p.damageSources().mobAttack(husk), 1);
            h.assertTrue(p.getHealth() == before && p.getAbsorptionAmount() < 4, "the absorption took the blow whole");
            h.assertTrue(husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a blow the absorption took landed: its attacker is slowed");
        } finally {
            husk.discard();
            archer.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Tide Titan (decisions F, B.5): a hurt wearer in water is healed half a heart a copy (two copies: 2 health), then not
     * again for 10 s; dry ground heals nothing. The player's real tick (doTick) puts it in the water and runs the build's
     * tick; no natural regeneration (food under 18).
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void tideArmorHealsInWaterOrRain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            Bosses2Tests.hurtable(p);
            noRegen(p);
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "tide_titan", "tide_titan"));
            p.setHealth(10);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 10, p.getHealth(), 1e-6, "on dry ground: no healing");
            h.setBlock(new BlockPos(4, 2, 4), Blocks.WATER);
            h.setBlock(new BlockPos(4, 3, 4), Blocks.WATER);
            p.doTick();
            h.assertTrue(p.isInWaterOrRain(), "the player stands in the water");
            GearScoreTests.near(h, 10 + 2 * PowerValues.TIDE_HEAL, p.getHealth(), 1e-6, "in water: half a heart a copy");
            p.doTick();
            GearScoreTests.near(h, 10 + 2 * PowerValues.TIDE_HEAL, p.getHealth(), 1e-6, "the next tick: nothing (every 10 s)");
            PlayerStamps.stampEverywhere(p, p.level().getGameTime() - PowerValues.TIDE_HEAL_EVERY);
            p.doTick();
            GearScoreTests.near(h, 10 + 4 * PowerValues.TIDE_HEAL, p.getHealth(), 1e-6, "10 s later: again");
        } finally {
            h.setBlock(new BlockPos(4, 2, 4), Blocks.AIR);
            h.setBlock(new BlockPos(4, 3, 4), Blocks.AIR);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Storm Titan (decision F, answer Q1): +5 % speed a copy as a player modifier (two copies: x1.10 of the total), at most
     * three copies however many are worn (five: +15 %), gone with its pieces. It has no hooks: the table's modifier is all.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void stormArmorIsSpeedOnThePlayer(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            double base = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            BuildTestKit.wear(p, socketed(Empire.BOOTS.get(), "storm_titan", "storm_titan"));
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 2 * PowerValues.STORM_SPEED, amount(p, Attributes.MOVEMENT_SPEED, "storm_titan_armor_speed"), 1e-9, "two copies: +10 %");
            GearScoreTests.near(h, base * (1 + 2 * PowerValues.STORM_SPEED), p.getAttributeValue(Attributes.MOVEMENT_SPEED), 1e-9, "x1.10 of the total");
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "storm_titan", "storm_titan", "storm_titan"));
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 3 * PowerValues.STORM_SPEED, amount(p, Attributes.MOVEMENT_SPEED, "storm_titan_armor_speed"), 1e-9,
                    "five copies worn: three count");
            p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            BuildTestKit.tick(p);
            h.assertTrue(Double.isNaN(amount(p, Attributes.MOVEMENT_SPEED, "storm_titan_armor_speed")), "the pieces off: the modifier goes");
            GearScoreTests.near(h, base, p.getAttributeValue(Attributes.MOVEMENT_SPEED), 1e-9, "the speed as before");
            h.assertFalse(Parts.hasBehaviour(PowerId.STORM_TITAN_ARMOR), "data only: no hooks");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Magma Titan (decisions F, B.5; spec §4.3): the attacker of a blow burns for 2 s a copy (two copies: 4 s), a boss too;
     * a longer burn it already has is kept (vanilla's fire only grows).
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void magmaArmorBurnsAttackers(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4), burning = husk(h, 6, 7);
        SentinelConstruct boss = boss(h, 11, 11);
        try {
            Bosses2Tests.hurtable(p);
            BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "magma_titan", "magma_titan"));
            p.hurt(p.damageSources().mobAttack(husk), 1);
            CoreTests.eq(h, 2 * PowerValues.MAGMA_ARMOR_SECONDS * 20, husk.getRemainingFireTicks(), "two copies: 4 s of fire");
            burning.setRemainingFireTicks(300);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(burning), 1);
            CoreTests.eq(h, 300, burning.getRemainingFireTicks(), "a longer burn is kept");
            p.invulnerableTime = 0;
            h.assertTrue(boss.strike(p, 1), "the boss's blow lands");
            CoreTests.eq(h, 2 * PowerValues.MAGMA_ARMOR_SECONDS * 20, boss.getRemainingFireTicks(), "fire reaches a boss");
            boss.clearFire();
            husk.clearFire();
            p.invulnerableTime = 0;
            h.assertTrue(boss.strikeHazard(p, 1), "the boss's hazard lands");
            h.assertTrue(boss.getRemainingFireTicks() <= 0, "a hazard is no blow of its boss: it does not burn it");
            p.invulnerableTime = 0;
            Bosses2Tests.raiseShield(h, p, husk);
            p.hurt(p.damageSources().mobAttack(husk), 1);
            h.assertTrue(husk.getRemainingFireTicks() <= 0, "a blocked blow did not land: its attacker is left alone");
        } finally {
            husk.discard();
            burning.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Sentinel Construct (decisions F, B.5, B.6): a ward of 1.25 % a copy (three: a blow takes 3.75 % less than on the same
     * gear without splitters); starvation (it bypasses effects) and damage that bypasses invulnerability pass it whole.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void sentinelArmorIsAWard(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        Husk husk = husk(h, 8, 7);
        try {
            for (ServerPlayer x : List.of(p, q)) Bosses2Tests.hurtable(x);
            BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "sentinel_construct", "sentinel_construct", "sentinel_construct"));
            BuildTestKit.wear(q, BuildTestKit.at(Empire.CHESTPLATE.get(), 5));
            float[] lost = hitBoth(p, q, () -> p.damageSources().mobAttack(husk), 10);
            GearScoreTests.near(h, 1 - 3 * PowerValues.SENTINEL_WARD, lost[0] / lost[1], 1e-4, "three copies: 3.75 % less");
            lost = hitBoth(p, q, () -> p.damageSources().starve(), 4);
            GearScoreTests.near(h, lost[1], lost[0], 1e-6, "starvation passes the ward whole");
            lost = hitBoth(p, q, () -> p.damageSources().genericKill(), 2);
            GearScoreTests.near(h, lost[1], lost[0], 1e-6, "and what bypasses invulnerability");
        } finally {
            husk.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Ender Colossus (decisions F, B.5, B.15): a projectile that reaches the wearer is dodged at 10 % a copy (three: about
     * 30 % of 200; one: about 10 %), rolled once per projectile (its next impact keeps the answer, with no second step); a
     * dodge cancels the impact and steps the wearer 2 blocks sideways, across the flight, with its look (an arc in the
     * Colossus's colour); a dodged homing bullet bursts, an undodged one is left to its hit; with walls on both sides there
     * is no safe step, so no dodge; never through a fence, never into a warning zone (with one on one side always to the
     * other, with one on both none), never for a glider; a refused side never moves the wearer; inside a warning zone no
     * dodge either (B.15), a kept one neither. Under a ceiling two blocks over the feet the step is judged where it lands:
     * onto a safe floor or at most 3 blocks down, never onto magma, into fire or down a deep drop. Where it lands on floors
     * lower than a full block, over what is low and beside what hurts: {@link #stepsLevelFirst}. The wearer's random is
     * seeded.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void colossusArmorDodgesProjectilesWithAStep(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Husk archer = husk(h, 2, 2);
        Vec3 start = p.position();
        try {
            p.getRandom().setSeed(17);
            BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "ender_colossus", "ender_colossus", "ender_colossus"));
            int three = 0;
            for (int i = 0; i < 200; i++) {
                boolean homing = i % 4 == 3;
                Projectile shot = shot(h, archer, start, homing);
                if (impact(shot, p).isCanceled()) {
                    three++;
                    Vec3 moved = p.position().subtract(start);
                    GearScoreTests.near(h, 0, moved.x, 1e-6, "a dodge steps across the flight (east), not along it");
                    GearScoreTests.near(h, ArmorPowers.DODGE_STEP, Math.abs(moved.z), 1e-6, "two blocks sideways");
                    if (three == 1) {
                        h.assertTrue(PlayerFx.sentBy(p).stream().anyMatch(s -> s.spec().kind() == Fx2.Kind.ARC
                                && s.spec().color() == PowerId.ENDER_COLOSSUS_ARMOR.color()), "its look: an arc in the Colossus's colour");
                    }
                    if (homing) h.assertTrue(shot.isRemoved(), "a dodged homing bullet bursts");
                    p.teleportTo(start.x, start.y, start.z);
                    h.assertTrue(impact(shot, p).isCanceled(), "the same projectile again: still dodged");
                    GearScoreTests.near(h, 0, p.position().distanceTo(start), 1e-6, "with no second step");
                } else {
                    GearScoreTests.near(h, 0, p.position().distanceTo(start), 1e-6, "no dodge, no step");
                    if (homing) h.assertFalse(shot.isRemoved(), "an undodged bullet is left to its hit");
                    h.assertFalse(impact(shot, p).isCanceled(), "the same projectile again: not dodged either");
                }
                shot.discard();
            }
            h.assertTrue(three >= 35 && three <= 85, "three copies dodge about 30 % of 200: " + three);
            BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "ender_colossus"));
            int one = 0;
            for (int i = 0; i < 200; i++) {
                Projectile shot = shot(h, archer, start, false);
                if (impact(shot, p).isCanceled()) {
                    one++;
                    p.teleportTo(start.x, start.y, start.z);
                }
                shot.discard();
            }
            h.assertTrue(one >= 7 && one <= 35, "one copy dodges about 10 %: " + one);
            BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "ender_colossus", "ender_colossus", "ender_colossus"));
            for (int y = 2; y <= 3; y++) {
                h.setBlock(new BlockPos(8, y, 6), Blocks.STONE);
                h.setBlock(new BlockPos(8, y, 10), Blocks.STONE);
            }
            int walled = 0;
            for (int i = 0; i < 100; i++) {
                Projectile shot = shot(h, archer, start, false);
                if (impact(shot, p).isCanceled()) walled++;
                shot.discard();
            }
            CoreTests.eq(h, 0, walled, "walls on both sides: no safe step, no dodge");
            GearScoreTests.near(h, 0, p.position().distanceTo(start), 1e-6, "and the wearer stays");
            for (int y = 2; y <= 3; y++) {
                h.setBlock(new BlockPos(8, y, 6), Blocks.AIR);
                h.setBlock(new BlockPos(8, y, 10), Blocks.AIR);
            }
            // a fence on one side (half a block over the ground, under the eyes): never through it
            h.setBlock(new BlockPos(8, 2, 9), Blocks.OAK_FENCE);
            int[] fenced = sides(h, p, archer, start);
            h.assertTrue(fenced[0] > 0 && fenced[1] == 0, "a fence to the south: every step goes north: " + Arrays.toString(fenced));
            h.setBlock(new BlockPos(8, 2, 9), Blocks.AIR);
            // a warning zone on one side, then on both, the wearer in neither
            WarningZone south = Fx.warn(h.getLevel(), Telegraph.circle(start.add(0, 0, ArmorPowers.DODGE_STEP), 1), 40, 0xFFFFFF);
            int[] warned = sides(h, p, archer, start);
            h.assertTrue(warned[0] > 0 && warned[1] == 0, "a warning zone to the south: every step goes north: " + Arrays.toString(warned));
            WarningZone north = Fx.warn(h.getLevel(), Telegraph.circle(start.add(0, 0, -ArmorPowers.DODGE_STEP), 1), 40, 0xFFFFFF);
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, start)), "warning zones on both sides: no dodge");
            GearScoreTests.near(h, 0, p.position().distanceTo(start), 1e-6, "and the wearer has not moved");
            south.discard();
            north.discard();
            // water on both sides: no room to land there, and the refused sides never move the wearer (no position packet)
            h.setBlock(new BlockPos(8, 2, 6), Blocks.WATER);
            h.setBlock(new BlockPos(8, 2, 10), Blocks.WATER);
            int packets = positionPackets(p);
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, start)), "water on both sides: no dodge");
            CoreTests.eq(h, packets, positionPackets(p), "refused sides send the wearer nowhere");
            h.setBlock(new BlockPos(8, 2, 6), Blocks.AIR);
            h.setBlock(new BlockPos(8, 2, 10), Blocks.AIR);
            p.startFallFlying();
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, start)), "a glider: no step, no dodge");
            p.stopFallFlying();
            h.assertTrue(sides(h, p, archer, start)[0] > 0, "on its feet again: it dodges");
            // a ceiling two blocks over the feet on both sides (a tunnel's): the floor under it decides
            Block floor = h.getBlockState(new BlockPos(8, 1, 6)).getBlock();
            bothSides(h, 4, Blocks.STONE);
            int[] tunnel = sides(h, p, archer, start);
            h.assertTrue(tunnel[0] > 0 && tunnel[1] > 0, "a safe floor under a low ceiling: it steps to both sides: " + Arrays.toString(tunnel));
            bothSides(h, 1, Blocks.MAGMA_BLOCK);
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, start)), "magma under a low ceiling: no step");
            bothSides(h, 1, Blocks.NETHERRACK);
            bothSides(h, 2, Blocks.FIRE);
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, start)), "fire under a low ceiling: no step");
            GearScoreTests.near(h, 0, p.position().distanceTo(start), 1e-6, "and the wearer has not moved");
            bothSides(h, 2, Blocks.AIR);
            bothSides(h, 1, floor);
            bothSides(h, 4, Blocks.AIR);
            // a pillar over the test's own ceiling, 18 blocks of air beside it, leaves two blocks over the feet
            Vec3 ledge = start.add(0, 28, 0);
            h.setBlock(new BlockPos(8, 29, 8), Blocks.STONE);
            bothSides(h, 32, Blocks.OAK_LEAVES);
            p.teleportTo(ledge.x, ledge.y, ledge.z);
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, ledge)), "no floor for 18 blocks under the leaves: no step");
            bothSides(h, 25, Blocks.STONE);
            CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, ledge)), "ground 4 blocks lower: no step");
            GearScoreTests.near(h, 0, p.position().distanceTo(ledge), 1e-6, "and the wearer has not moved");
            bothSides(h, 26, Blocks.STONE);
            int[] ledged = sides(h, p, archer, ledge);
            h.assertTrue(ledged[0] > 0 && ledged[1] > 0, "ground 3 blocks lower: it steps down to it: " + Arrays.toString(ledged));
            for (int y : new int[]{25, 26, 32}) bothSides(h, y, Blocks.AIR);
            h.setBlock(new BlockPos(8, 29, 8), Blocks.AIR);
            stepsLevelFirst(h, p, archer);
            p.teleportTo(start.x, start.y, start.z);
            Projectile kept = null;
            for (int i = 0; i < 1000 && kept == null; i++) {
                Projectile shot = shot(h, archer, start, false);
                if (impact(shot, p).isCanceled()) kept = shot;
                else shot.discard();
            }
            h.assertTrue(kept != null, "a dodged projectile");
            p.teleportTo(start.x, start.y, start.z);
            Fx.warn(h.getLevel(), Telegraph.circle(start, 2), 40, 0xFFFFFF);
            h.assertFalse(impact(kept, p).isCanceled(), "a dodge kept from before gives way to a warning zone");
            kept.discard();
            int zoned = 0;
            for (int i = 0; i < 100; i++) {
                Projectile shot = shot(h, archer, start, false);
                if (impact(shot, p).isCanceled()) zoned++;
                shot.discard();
            }
            CoreTests.eq(h, 0, zoned, "inside a warning zone: no dodge (B.15)");
        } finally {
            archer.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Astral Seraph (decisions F, B.5, B.13): a fall's damage multiplier is cut by 15 % a copy (two copies: x0.7, so a
     * 13-block fall's 10 is 7, less the boots' own stage ward), at most three copies (five: x0.55); nothing while Grounded.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void seraphArmorSoftensFallsButNotGrounded(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            Bosses2Tests.hurtable(p);
            BuildTestKit.wear(p, socketed(Empire.BOOTS.get(), "astral_seraph", "astral_seraph"));
            GearScoreTests.near(h, 1 - 2 * PowerValues.SERAPH_FALL, fallMultiplier(p), 1e-6, "two copies: x0.7");
            float before = p.getHealth();
            p.causeFallDamage(13, 1f, p.damageSources().fall());
            GearScoreTests.near(h, 7 * (1 - StageWard.ward(p)), before - p.getHealth(), 1e-4, "a 13-block fall: 7 of its 10, less the stage ward");
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "astral_seraph", "astral_seraph", "astral_seraph"));
            GearScoreTests.near(h, 1 - 3 * PowerValues.SERAPH_FALL, fallMultiplier(p), 1e-6, "five copies worn: three count");
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 200));
            GearScoreTests.near(h, 1, fallMultiplier(p), 1e-6, "Grounded: no cut");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Nebula Leviathan (decisions F, B.5, B.15; api_changes_1 points 4 and 10; the coordinator's ruling on warning zones): a
     * blow is dodged at 5 % a copy, rolled once per hit (asked twice for the same source in the same tick, one answer; the
     * hit after the check agrees with it); one copy about 5 % of 1000 blows, three about 15 %, twelve worn still about
     * 15 % (three count); a boss's blow may be dodged, never its hazard, an arrow, magic or a fixed cost (starvation, the
     * Zenith's fall rescue); a dodge sends the mist; a respawn forgets the roll (the same source is rolled again). Never
     * inside a warning zone, the roll forced to dodge: a boss's zone shown over the wearer bars it, and so does that zone
     * just after its impact (it discards itself on its impact tick: the boss's record keeps it 2 ticks), at any height over
     * it, and past those 2 ticks the forced roll dodges again (SentinelConstructTests.chargeRuns: a real attack's zone
     * until its recovery). A hit inside another hit's listener never makes the outer one roll again. A dodged blow of a
     * boss's move counts for that move's further tries of 10 ticks, with one mist, but never in a zone and never for the
     * next move; two bosses in turn each keep their own answer; a slime, which strikes on every tick it touches, misses
     * about 15 % of its blows ({@link #slimeTouches}). A blow the damage immunity swallows is neither rolled nor dodged; a
     * stronger one, which lands in it for the difference, is dodged as any other ({@link #strongBlows}), stronger by its
     * final amount ({@link #comparedWhenFinal}), with the Four Seals after it ({@link #sealsAfterTheDodge}).
     * An attack cut short takes its filling zones and its channels along, their hits never come and neither bars
     * a dodge any more; a steady zone outlives it, as its hit does, and bars it until 2 ticks past its impact. A hit the
     * worn set refuses anyway (the Void set's dash) is never rolled: no mist. Seeded; the cleanup runs however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS, timeoutTicks = 120)
    public static void nebulaArmorDodgesBlowsOncePerHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4);
        SentinelConstruct boss = boss(h, 11, 11);
        Arrow arrow = new Arrow(h.getLevel(), husk, new ItemStack(Items.ARROW), null);
        TrialTestKit.afterTest(h, () -> {
            arrow.discard();
            husk.discard();
            CoreTests.cleanUp(h, boss, p);
        });
        float three = 3 * PowerValues.NEBULA_DODGE;
        ServerPlayer dasher = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 13.5));
        TrialTestKit.afterTest(h, () -> CoreTests.removePlayers(h, dasher));
        VoidStageTests.wearVoid(dasher, 5);
        BuildTestKit.sockets(dasher.getItemBySlot(EquipmentSlot.HEAD), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan");
        forceDodge(dasher);
        h.assertTrue(Build.of(dasher).copies(PowerId.NEBULA_LEVIATHAN_ARMOR) == 3 && dasher.isInvulnerableTo(dasher.damageSources().mobAttack(husk))
                && mists(dasher) == 1, "three splitters in a Void helmet, the roll forced: a dodge, with its mist");
        Consumer<EntityInvulnerabilityCheckEvent> refuses = e -> {
            if (e.getEntity() == dasher) e.setInvulnerable(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityInvulnerabilityCheckEvent.class, refuses);
        forceDodge(dasher);
        boolean refused = dasher.isInvulnerableTo(dasher.damageSources().mobAttack(husk));
        NeoForge.EVENT_BUS.unregister(refuses);
        h.assertTrue(refused && mists(dasher) == 1 && dasher.getRandom().nextFloat() < three,
                "refused by another listener, one registered after the build's: the build asks last, no roll and no mist");
        ArmorSets.onKey(dasher, 0);
        forceDodge(dasher);
        h.assertTrue(dasher.isInvulnerableTo(dasher.damageSources().mobAttack(husk)), "during the set's dash: refused by the set");
        CoreTests.eq(h, 1, mists(dasher), "so nothing is dodged: no mist");
        h.assertTrue(dasher.getRandom().nextFloat() < three, "and nothing was rolled");
        Bosses2Tests.hurtable(p);
        p.getRandom().setSeed(29);
        BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "nebula_leviathan"));
        int one = dodges(h, p, () -> p.damageSources().mobAttack(husk), 1000);
        h.assertTrue(one >= 25 && one <= 75, "one copy: about 5 % of 1000 blows: " + one);
        BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"));
        slimeTouches(h, p);
        strongBlows(h, p, boss);
        comparedWhenFinal(h);
        sealsAfterTheDodge(h);
        Build.forget(p.getUUID());
        forceDodge(p);
        int hazes = mists(p);
        p.invulnerableTime = 11;
        h.assertFalse(p.isInvulnerableTo(p.damageSources().mobAttack(husk)), "during the damage immunity: vanilla's to refuse, no dodge");
        h.assertTrue(mists(p) == hazes && p.getRandom().nextFloat() < three, "nothing rolled, no mist");
        forceDodge(p);
        p.invulnerableTime = 10;
        h.assertTrue(p.isInvulnerableTo(p.damageSources().mobAttack(husk)), "once it would land: dodged");
        p.invulnerableTime = 0;
        p.getRandom().setSeed(31);
        int thrice = dodges(h, p, () -> p.damageSources().mobAttack(husk), 1000);
        h.assertTrue(thrice >= 110 && thrice <= 190, "three copies: about 15 %: " + thrice);
        BuildTestKit.wear(p, socketed(Empire.CHESTPLATE.get(), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"),
                socketed(Empire.LEGGINGS.get(), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"),
                socketed(Empire.BOOTS.get(), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"));
        int twelve = dodges(h, p, () -> p.damageSources().mobAttack(husk), 1000);
        h.assertTrue(twelve >= 110 && twelve <= 190, "twelve worn: still three count: " + twelve);
        h.assertTrue(dodges(h, p, () -> boss.damageSources().mobAttack(boss), 300) > 0, "a boss's blow may be dodged");
        CoreTests.eq(h, 0, dodges(h, p, () -> BossHazardDamage.of(boss), 300), "never a boss's hazard");
        CoreTests.eq(h, 0, dodges(h, p, () -> p.damageSources().arrow(arrow, husk), 300), "never an arrow");
        CoreTests.eq(h, 0, dodges(h, p, () -> p.damageSources().indirectMagic(husk, husk), 300), "never magic");
        CoreTests.eq(h, 0, dodges(h, p, () -> p.damageSources().starve(), 300), "never a fixed cost");
        CoreTests.eq(h, 0, dodges(h, p, () -> ZenithFallDamage.of(h.getLevel()), 300), "never the fall rescue's cost");
        DamageSource dodged = null;
        for (int i = 0; i < 1000 && dodged == null; i++) {
            DamageSource s = p.damageSources().mobAttack(husk);
            if (p.isInvulnerableTo(s)) dodged = s;
        }
        h.assertTrue(dodged != null, "a dodged blow");
        List<PlayerFx.Sent> sent = PlayerFx.sentBy(p);
        Fx2.Spec gas = sent.get(sent.size() - 1).spec();
        h.assertTrue(gas.kind() == Fx2.Kind.POOL && gas.material() == Fx2.Material.NEBULA && gas.color() == PowerId.NEBULA_LEVIATHAN_ARMOR.color(),
                "the dodge's mist: a pool of nebula gas round the feet, in the Leviathan's colour");
        float before = p.getHealth();
        p.invulnerableTime = 0;
        h.assertFalse(p.hurt(dodged, 4), "the dodged blow itself, the same tick: no hit");
        CoreTests.eq(h, before, p.getHealth(), "and no health lost");
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p, false));
        reseed(p, three, false);
        DamageSource missed = dodged;
        h.assertFalse(p.isInvulnerableTo(missed), "after a respawn the same source is rolled again (and this roll misses)");
        reseed(p, three, true);
        h.assertTrue(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "the roll forced: a boss's blow outside its zones is dodged");
        boss.telegraph(Telegraph.circle(p.position(), 2), boss.stageColor(), 3);
        h.assertTrue(ArmorPowers.inWarningZone(p), "the wearer stands in the boss's warning zone");
        reseed(p, three, true);
        h.assertFalse(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "inside its warning zone: never, the roll forced");
        Vec3 stood = p.position();
        p.teleportTo(stood.x, stood.y + 4, stood.z);
        reseed(p, three, true);
        h.assertFalse(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "4 blocks over it: never either (a blow may strike its column)");
        p.teleportTo(stood.x, stood.y, stood.z);
        CoreTests.eq(h, 0, dodges(h, p, () -> boss.damageSources().mobAttack(boss), 300), "never inside the zone");
        h.assertFalse(p.isInvulnerableTo(missed), "the husk's blow again: it misses (an answer for this tick)");
        h.runAfterDelay(4, () -> {
            h.assertTrue(h.getLevel().getEntitiesOfClass(WarningZone.class, p.getBoundingBox().inflate(4)).isEmpty(), "the zone is gone (its impact came)");
            boss.telegraph(Telegraph.circle(h.absoluteVec(new Vec3(12.5, 2, 2.5)), 1), boss.stageColor(), 10); // a new zone elsewhere: the old record must stay
            reseed(p, three, true);
            h.assertFalse(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "its impact a tick ago (the boss's record): still never");
        });
        h.runAfterDelay(9, () -> {
            reseed(p, three, true);
            h.assertTrue(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "past its impact's 2 ticks: dodged again");
            reseed(p, three, true);
            h.assertTrue(p.isInvulnerableTo(missed), "a source that missed ticks ago is rolled again: no answer is held past its tick");
            // a hit inside another hit: the outer one, missed by its roll, keeps that answer (a second roll would dodge it)
            Build.forget(p.getUUID()); // the husk's dodged blow of this tick
            float[] afterInner = {0};
            Husk other = husk(h, 6, 7);
            DamageSource outer = p.damageSources().mobAttack(husk);
            Consumer<LivingIncomingDamageEvent> nested = e -> {
                if (e.getSource() != outer) return;
                reseed(p, three, false);
                p.hurt(p.damageSources().mobAttack(other), 1);
                afterInner[0] = p.getHealth();
                reseed(p, three, true);
            };
            NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, nested);
            try {
                p.setHealth(p.getMaxHealth());
                p.invulnerableTime = 0;
                reseed(p, three, false);
                h.assertTrue(p.hurt(outer, 8), "the outer hit lands");
            } finally {
                NeoForge.EVENT_BUS.unregister(nested);
                other.discard();
            }
            h.assertTrue(afterInner[0] < p.getMaxHealth() && p.getHealth() < afterInner[0], "both took health: the inner to " + afterInner[0]
                    + ", the outer to " + p.getHealth());
            // one dodge counts for a boss's move and its target: the move reads it as swallowed and strikes again
            p.setHealth(p.getMaxHealth());
            boss.forceAttack(BossAttack.of("test_blows").windup(1).active(20).recovery(5).noAnimation(), p); // it stands still: its run never ends
            PlayerFx.Sent earlier = PlayerFx.sentBy(p).getLast();
            p.invulnerableTime = 0; // before every blow here: one refused is dodged, not swallowed
            reseed(p, three, true);
            h.assertFalse(boss.strike(p, 1), "the move's blow is dodged");
            PlayerFx.Sent mist = PlayerFx.sentBy(p).getLast();
            h.assertTrue(mist != earlier && mist.spec().material() == Fx2.Material.NEBULA, "with its mist");
            for (int i = 0; i < 3; i++) {
                p.invulnerableTime = 0;
                reseed(p, three, false);
                h.assertFalse(boss.strike(p, 1), "tried again: the same dodge");
            }
            h.assertTrue(PlayerFx.sentBy(p).getLast() == mist, "one dodge, one mist");
            // a second boss strikes in between: its blow is rolled for itself, and each boss's tries keep their own answer
            SentinelConstruct second = boss(h, 2, 11);
            try {
                second.forceAttack(BossAttack.of("test_blows").windup(1).active(20).recovery(5).noAnimation(), p);
                reseed(p, three, false);
                h.assertTrue(second.strike(p, 1), "another boss's blow is rolled anew (and this roll misses)");
                p.invulnerableTime = 0;
                reseed(p, three, false);
                h.assertFalse(boss.strike(p, 1), "the first one's again: still its dodge");
                h.assertTrue(PlayerFx.sentBy(p).getLast() == mist, "with no other mist");
                reseed(p, three, true);
                h.assertFalse(second.strike(p, 1), "the second one's next is dodged too");
                PlayerFx.Sent other2 = PlayerFx.sentBy(p).getLast();
                h.assertTrue(other2 != mist, "with a mist of its own");
                for (SentinelConstruct b : List.of(boss, second, boss)) {
                    reseed(p, three, false);
                    h.assertFalse(b.strike(p, 1), "both bosses in turn: each its own dodge");
                }
                h.assertTrue(PlayerFx.sentBy(p).getLast() == other2, "and no further mist");
            } finally {
                second.discard();
            }
            boss.telegraph(Telegraph.circle(p.position(), 2), boss.stageColor(), 3);
            p.invulnerableTime = 0;
            h.assertTrue(boss.strike(p, 1), "never in a zone the move shows, the dodge kept");
            boss.forceAttack(BossAttack.of("test_blows").windup(1).active(20).recovery(5).noAnimation(), p); // the first cut short: its zone bars no more
            p.invulnerableTime = 0;
            reseed(p, three, false);
            h.assertTrue(boss.strike(p, 1), "another move's blow is rolled anew (and this roll misses)");
            p.invulnerableTime = 0;
            reseed(p, three, true);
            h.assertFalse(boss.strike(p, 1), "and may be dodged itself");
        });
        h.runAfterDelay(8 + ArmorPowers.DODGE_HOLDS, () -> {
            p.invulnerableTime = 0;
            reseed(p, three, false);
            h.assertFalse(boss.strike(p, 1), "9 ticks later: still the same dodge");
        });
        h.runAfterDelay(9 + ArmorPowers.DODGE_HOLDS, () -> {
            p.invulnerableTime = 0;
            reseed(p, three, false);
            h.assertTrue(boss.strike(p, 1), "10 ticks later, when a landed hit's immunity is over, it is rolled anew (and this roll misses)");
            boss.telegraph(Telegraph.circle(p.position(), 2), boss.stageColor(), 2);
        });
        // its zone's hit came more than 20 ticks ago, but its attack still runs: the record stays, a newer zone's shown after it
        h.runAfterDelay(36 + ArmorPowers.DODGE_HOLDS, () -> {
            boss.telegraph(Telegraph.circle(h.absoluteVec(new Vec3(12.5, 2, 2.5)), 1), boss.stageColor(), 2);
            p.invulnerableTime = 0;
            reseed(p, three, true);
            h.assertTrue(boss.strike(p, 1), "while its attack runs a zone bars the dodge however long ago its impact came");
            boss.forceAttack(BossAttack.of("test_blows").windup(1).active(20).recovery(5).noAnimation(), p);
            p.invulnerableTime = 0;
            reseed(p, three, true);
            h.assertFalse(boss.strike(p, 1), "that attack cut short: its zone bars nothing any more");
        });
        // zones of 3 ticks whose attack is cut short at once, each asked on its impact tick
        BossAttack blows = BossAttack.of("test_blows").windup(1).active(20).recovery(5).noAnimation();
        int cut = 40 + ArmorPowers.DODGE_HOLDS;
        h.runAfterDelay(cut, () -> {
            boss.telegraph(Telegraph.circle(p.position(), 2), boss.stageColor(), 3);
            boss.telegraphChannel(Telegraph.circle(p.position(), 2), 3);
            boss.forceAttack(blows, p);
        });
        h.runAfterDelay(cut + 3, () -> {
            reseed(p, three, true);
            h.assertTrue(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "a filling zone and a channel, their attack cut short: on their last tick a dodge works");
            boss.telegraph(Telegraph.circle(p.position(), 2).steady(), boss.stageColor(), 3);
            boss.forceAttack(blows, p);
        });
        h.runAfterDelay(cut + 6, () -> {
            boss.telegraph(Telegraph.circle(h.absoluteVec(new Vec3(12.5, 2, 2.5)), 1), boss.stageColor(), 10); // a new zone elsewhere: the old record must stay
            reseed(p, three, true);
            h.assertFalse(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "a steady zone, its attack cut short: on its impact tick, no dodge");
        });
        h.runAfterDelay(cut + 6 + ArmorPowers.ZONE_GRACE, () -> {
            reseed(p, three, true);
            h.assertFalse(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "nor in its 2 ticks after");
        });
        h.runAfterDelay(cut + 7 + ArmorPowers.ZONE_GRACE, () -> {
            reseed(p, three, true);
            h.assertTrue(p.isInvulnerableTo(boss.damageSources().mobAttack(boss)), "past them a dodge works again");
            h.succeed();
        });
    }

    /**
     * Sun Herald (decisions F, B.5): a hurt wearer in daylight under the open sky is healed half a heart a copy (two: 2
     * health), then not again for 8 s; under a roof nothing; by night nothing. Noon and midnight by the clock (the
     * template's barrier ceiling lets the sky through); the roof is read 12 ticks after it is placed (the light engine's update); the time of day is restored however the test ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void sunHeraldArmorHealsInDaylight(GameTestHelper h) {
        long time = h.getLevel().getDayTime();
        h.getLevel().setDayTime(6000);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer roofed = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 12.5));
        TrialTestKit.afterTest(h, () -> {
            CoreTests.removePlayers(h, p, roofed);
            h.getLevel().setDayTime(time);
        });
        // A roof's shade is the light engine's: it shows once the tick's light updates ran (as StellarStageTests waits).
        h.setBlock(new BlockPos(12, 4, 12), Blocks.STONE);
        for (ServerPlayer x : List.of(p, roofed)) {
            noRegen(x);
            BuildTestKit.wear(x, socketed(Empire.HELMET.get(), "sun_herald", "sun_herald"));
            x.setHealth(10);
        }
        h.runAfterDelay(12, () -> {
            h.getLevel().setDayTime(6000);
            h.assertTrue(ArmorPowers.daylight(p) && !ArmorPowers.daylight(roofed), "noon: one under the open sky, one under a roof");
            BuildTestKit.tick(p);
            BuildTestKit.tick(roofed);
            GearScoreTests.near(h, 10 + 2 * PowerValues.HERALD_HEAL, p.getHealth(), 1e-6, "daylight: half a heart a copy");
            GearScoreTests.near(h, 10, roofed.getHealth(), 1e-6, "under a roof: nothing");
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 10 + 2 * PowerValues.HERALD_HEAL, p.getHealth(), 1e-6, "the next tick: nothing (every 8 s)");
            h.getLevel().setDayTime(18000);
            PlayerStamps.stampEverywhere(p, p.level().getGameTime() - PowerValues.HERALD_HEAL_EVERY);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 10 + 2 * PowerValues.HERALD_HEAL, p.getHealth(), 1e-6, "midnight: nothing");
            h.getLevel().setDayTime(6000);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 10 + 4 * PowerValues.HERALD_HEAL, p.getHealth(), 1e-6, "noon again, 8 s on: again");
            h.succeed();
        });
    }

    /**
     * Void Sovereign (decisions F, B.4; answer Q1; R10): +2 health a copy as a player modifier, never an item one, so
     * twelve splitters in four pieces give +6 (three count); the gear score leaves it out; a relog keeps the health above
     * 20 (the first tick sets the build's health before it restores the health logged out with); two copies left: +4.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void voidArmorHealthCountsThreeCopiesOnThePlayer(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            BuildTestKit.wear(p, voids(Empire.HELMET.get()), voids(Empire.CHESTPLATE.get()), voids(Empire.LEGGINGS.get()), voids(Empire.BOOTS.get()));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, 3 * PowerValues.VOID_HEALTH, amount(p, Attributes.MAX_HEALTH, "void_sovereign_armor_health"), 1e-9, "twelve copies: +6");
            GearScoreTests.near(h, 26, p.getMaxHealth(), 1e-6, "on the player: 26");
            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                p.getItemBySlot(slot).forEachModifier(slot, (attribute, m) ->
                        h.assertFalse(m.id().getPath().contains("void_sovereign"), "no item modifier carries it: " + m.id()));
            }
            GearScoreTests.near(h, 20, GearScore.maxHealth(p), 1e-9, "the gear score leaves it out");
            p.setHealth(26);
            ArmorSets.onLogout(new PlayerEvent.PlayerLoggedOutEvent(p));
            ServerPlayer relogged = TwoPieceTests.relogged(h, p);
            GearScoreTests.near(h, 20, relogged.getHealth(), 1e-6, "logged in again: clamped to the max health without the build");
            TwoPieceTests.tick(relogged);
            GearScoreTests.near(h, 26, relogged.getMaxHealth(), 1e-6, "its first tick: the build's health first");
            GearScoreTests.near(h, 26, relogged.getHealth(), 1e-6, "then the health it logged out with (R10)");
            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS)) p.setItemSlot(slot, ItemStack.EMPTY);
            BuildTestKit.sockets(p.getItemBySlot(EquipmentSlot.FEET), "void_sovereign", "void_sovereign");
            Build.syncPlayer(p);
            GearScoreTests.near(h, 2 * PowerValues.VOID_HEALTH, amount(p, Attributes.MAX_HEALTH, "void_sovereign_armor_health"), 1e-9, "two copies left: +4");
            GearScoreTests.near(h, 24, p.getMaxHealth(), 1e-6, "24");
            h.assertFalse(Parts.hasBehaviour(PowerId.VOID_SOVEREIGN_ARMOR), "data only: no hooks");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * First Ascendant (decisions F, B.5, B.6; answer Q1): a little of everything a copy: a 1 % ward (three: a blow takes 3 %
     * less than on the same gear without splitters), +1 health and +3 % speed on the player; five worn count three.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void firstAscendantArmorGivesALittleOfEverything(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        Husk husk = husk(h, 8, 7);
        try {
            for (ServerPlayer x : List.of(p, q)) Bosses2Tests.hurtable(x);
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "first_ascendant", "first_ascendant", "first_ascendant"),
                    socketed(Empire.CHESTPLATE.get(), "first_ascendant", "first_ascendant"));
            BuildTestKit.wear(q, BuildTestKit.at(Empire.HELMET.get(), 5), BuildTestKit.at(Empire.CHESTPLATE.get(), 5));
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 3 * PowerValues.ASCENDANT_HEALTH, amount(p, Attributes.MAX_HEALTH, "first_ascendant_armor_health"), 1e-9,
                    "five worn: +3 health");
            GearScoreTests.near(h, 3 * PowerValues.ASCENDANT_SPEED, amount(p, Attributes.MOVEMENT_SPEED, "first_ascendant_armor_speed"), 1e-9,
                    "and +9 % speed");
            float[] lost = hitBoth(p, q, () -> p.damageSources().mobAttack(husk), 10);
            GearScoreTests.near(h, 1 - 3 * PowerValues.ASCENDANT_WARD, lost[0] / lost[1], 1e-4, "and a 3 % ward");
        } finally {
            husk.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Spec §4.1, decisions B.4 and B.5: copies add up and count at most three times over every worn piece (twelve
     * Sentinel splitters: a 3.75 % ward, not 15 %; five Frost ones: a 3 s slow, not 5 s); a boss's weapon power is a power
     * of its own, counted from the main hand alone (a held sword's three Sentinel splitters beside the armour's three,
     * piercing 15 % of a boss as damage, decision B.14), the multitool's sockets too. Nine armour powers have hooks; the
     * Storm's and the Void's are the table's player modifiers.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void aPowerCountsThreeCopiesAcrossTheGear(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        Husk husk = husk(h, 8, 7);
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            for (ServerPlayer x : List.of(p, q)) Bosses2Tests.hurtable(x);
            String s = "sentinel_construct";
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), s, s, s), socketed(Empire.CHESTPLATE.get(), s, s, s),
                    socketed(Empire.LEGGINGS.get(), s, s, s), socketed(Empire.BOOTS.get(), s, s, s));
            BuildTestKit.wear(q, BuildTestKit.at(Empire.HELMET.get(), 5), BuildTestKit.at(Empire.CHESTPLATE.get(), 5),
                    BuildTestKit.at(Empire.LEGGINGS.get(), 5), BuildTestKit.at(Empire.BOOTS.get(), 5));
            Build b = Build.of(p);
            CoreTests.eq(h, 12, b.rawCopies(PowerId.SENTINEL_CONSTRUCT_ARMOR), "twelve Sentinel splitters worn");
            CoreTests.eq(h, 3, b.copies(PowerId.SENTINEL_CONSTRUCT_ARMOR), "three count");
            float[] lost = hitBoth(p, q, () -> p.damageSources().mobAttack(husk), 10);
            GearScoreTests.near(h, 1 - 3 * PowerValues.SENTINEL_WARD, lost[0] / lost[1], 1e-4, "twelve Sentinel splitters: a 3.75 % ward");
            BuildTestKit.hold(p, BuildTestKit.sockets(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), 5), s, s, s));
            b = Build.of(p);
            CoreTests.eq(h, 3, b.copies(PowerId.SENTINEL_CONSTRUCT_WEAPON), "the held sword's three: the weapon power");
            CoreTests.eq(h, 3, b.copies(PowerId.SENTINEL_CONSTRUCT_ARMOR), "beside the armour's three, which it takes nothing from");
            GearScoreTests.near(h, 3 * PowerValues.SENTINEL_PIERCE, Build.percent(p, boss, p.damageSources().playerAttack(p)), 1e-6,
                    "the sword's pierce: +15 % on a boss");
            BuildTestKit.hold(p, BuildTestKit.sockets(BuildTestKit.at(Weapons.get(SetId.IMPERIAL, WeaponKind.MULTITOOL).get(), 5), s, s, s));
            CoreTests.eq(h, 3, Build.of(p).copies(PowerId.SENTINEL_CONSTRUCT_WEAPON), "a multitool's sockets are weapon powers too");
            for (EquipmentSlot slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) p.setItemSlot(slot, ItemStack.EMPTY);
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "frost_titan", "frost_titan", "frost_titan"), socketed(Empire.CHESTPLATE.get(), "frost_titan", "frost_titan"));
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(husk), 1);
            MobEffectInstance slow = husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null, "the husk is slowed");
            CoreTests.eq(h, 3 * PowerValues.FROST_ARMOR_TICKS, slow.getDuration(), "five Frost splitters: 3 s, not 5 s");
            Set<PowerId> hooked = EnumSet.noneOf(PowerId.class);
            for (PowerId id : PowerId.of(PowerId.Side.ARMOR)) if (Parts.hasBehaviour(id)) hooked.add(id);
            CoreTests.eq(h, EnumSet.of(PowerId.FROST_TITAN_ARMOR, PowerId.TIDE_TITAN_ARMOR, PowerId.MAGMA_TITAN_ARMOR, PowerId.SENTINEL_CONSTRUCT_ARMOR,
                    PowerId.ENDER_COLOSSUS_ARMOR, PowerId.ASTRAL_SERAPH_ARMOR, PowerId.NEBULA_LEVIATHAN_ARMOR, PowerId.SUN_HERALD_ARMOR,
                    PowerId.FIRST_ASCENDANT_ARMOR), hooked, "the armour powers with hooks");
        } finally {
            boss.discard();
            husk.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    // ---- helpers

    /**
     * 2000 ticks of a slime's touch at a wearer of three Nebula splitters: it strikes on every tick, and one blow in 10 ticks
     * would land (vanilla's immunity). About 15 % of those 200 are avoided, each with one mist: never rolled again on the
     * ticks between. All in one server tick, the clock moved on by hand and set back (nothing else ticks meanwhile).
     */
    private static void slimeTouches(GameTestHelper h, ServerPlayer p) {
        ServerLevelData clock = (ServerLevelData) h.getLevel().getLevelData();
        long start = clock.getGameTime();
        Slime slime = h.spawn(EntityType.SLIME, new BlockPos(4, 2, 4));
        slime.setSize(2, true);
        int hits = 0, mists = 0;
        try {
            p.getRandom().setSeed(41);
            PlayerFx.Sent last = PlayerFx.sentBy(p).isEmpty() ? null : PlayerFx.sentBy(p).getLast();
            for (int t = 0; t < 2000; t++) {
                clock.setGameTime(start + t);
                if (p.invulnerableTime > 0) p.invulnerableTime--;
                p.setHealth(p.getMaxHealth());
                slime.playerTouch(p);
                if (p.getHealth() < p.getMaxHealth()) hits++;
                List<PlayerFx.Sent> sent = PlayerFx.sentBy(p);
                if (!sent.isEmpty() && sent.getLast() != last) {
                    last = sent.getLast();
                    mists++;
                }
                ArmorPowers.forgetRolls();
            }
        } finally {
            clock.setGameTime(start);
            slime.discard();
            Build.forget(p.getUUID());
            p.invulnerableTime = 0;
            p.setHealth(p.getMaxHealth());
        }
        CoreTests.eq(h, 200, hits + mists, "a slime's 200 blows in 2000 ticks: each lands (" + hits + ") or is avoided with one mist (" + mists + ")");
        h.assertTrue(mists >= 15 && mists <= 48, "about 15 % of them are avoided: " + mists);
    }

    /**
     * 800 blows of 16, one in every 40 ticks, at a wearer of three Nebula splitters among four husks that each strike for 3
     * every 20 ticks: most come in the hurt cooldown a husk's blow opened and would land for the difference. About 15 % of
     * them are dodged, each with one mist, no health lost, no knockback and the cooldown as it was (ruling B.28); a husk's
     * blow the cooldown swallows is never rolled. A blow announced from outside a zone lands in the cooldown too, the roll
     * forced, and a plain one of the same boss is dodged there. The clock set back after a dodge: that dodge counts no more.
     * In one server tick, as {@link #slimeTouches}.
     */
    private static void strongBlows(GameTestHelper h, ServerPlayer p, SentinelConstruct boss) {
        ServerLevelData clock = (ServerLevelData) h.getLevel().getLevelData();
        long start = clock.getGameTime();
        Husk strong = husk(h, 4, 6);
        List<Husk> others = new ArrayList<>();
        for (int i = 0; i < 4; i++) others.add(husk(h, 6, 5 + i));
        p.getItemBySlot(EquipmentSlot.HEAD).set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        int dodged = 0, cooled = 0, dodgedThere = 0, swallowed = 0;
        try {
            Build.forget(p.getUUID());
            p.invulnerableTime = 0;
            p.getRandom().setSeed(99);
            for (int t = 0; t < 800 * 40; t++) {
                clock.setGameTime(start + t);
                if (p.invulnerableTime > 0) p.invulnerableTime--;
                for (int i = 0; i < 4; i++) {
                    if ((t + i * 7) % 20 != 0) continue;
                    boolean cooling = p.invulnerableTime > AscendantAbilities.HURT_COOLDOWN; // after a blow of 3 or of 16
                    PlayerFx.Sent last = lastSent(p);
                    p.setHealth(p.getMaxHealth());
                    p.hurt(p.damageSources().mobAttack(others.get(i)), 3);
                    if (!cooling) continue;
                    swallowed++;
                    h.assertTrue(p.getHealth() == p.getMaxHealth() && lastSent(p) == last, "a blow no stronger than the last one, in its cooldown: no mist");
                }
                if (t % 40 == t / 40 % 20) { // at every point of the husks' rhythm in turn, 21 ticks apart or more
                    int cooldown = p.invulnerableTime;
                    boolean cooling = cooldown > AscendantAbilities.HURT_COOLDOWN;
                    float held = p.lastHurt;
                    PlayerFx.Sent last = lastSent(p);
                    p.setHealth(p.getMaxHealth());
                    p.setDeltaMovement(Vec3.ZERO);
                    boolean landed = p.hurt(p.damageSources().mobAttack(strong), 16);
                    PlayerFx.Sent sent = lastSent(p);
                    if (cooling) cooled++;
                    h.assertTrue(landed == p.getHealth() < p.getMaxHealth() && landed == (sent == last), "a blow of 16 lands, or it is dodged with a mist: landed "
                            + landed + ", health " + p.getHealth());
                    if (!landed) {
                        dodged++;
                        if (cooling) dodgedThere++;
                        h.assertTrue(sent.spec().material() == Fx2.Material.NEBULA, "the Nebula's mist");
                        h.assertTrue(p.invulnerableTime == cooldown && p.lastHurt == held && p.getDeltaMovement().equals(Vec3.ZERO),
                                "a dodged blow leaves the cooldown as it was and gives no knockback");
                    }
                }
                ArmorPowers.forgetRolls();
            }
            h.assertTrue(p.damageContainers.isEmpty(), "no damage left on the stack, " + p.damageContainers.size());
            h.assertTrue(cooled > 400 && swallowed > 1600, "most of the 800 came in a cooldown (" + cooled + "), and most of the husks' (" + swallowed + ")");
            h.assertTrue(dodged >= 80 && dodged <= 160, "about 15 % of the 800 are dodged: " + dodged);
            h.assertTrue(dodgedThere * 100 >= cooled * 9 && dodgedThere * 100 <= cooled * 21, "in a cooldown too: " + dodgedThere + " of " + cooled);

            clock.setGameTime(start);
            cooldownOf(p, 1);
            forceDodge(p);
            h.assertTrue(boss.strikeAnnounced(p, 8) && p.getHealth() < p.getMaxHealth(), "in a cooldown an announced blow lands, the roll forced");
            cooldownOf(p, 1);
            forceDodge(p);
            h.assertFalse(boss.strike(p, 8), "a plain one is dodged there");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "with no health lost");

            Build.forget(p.getUUID());
            p.invulnerableTime = 0;
            clock.setGameTime(start + 100);
            forceDodge(p);
            h.assertTrue(p.isInvulnerableTo(p.damageSources().mobAttack(strong)), "a dodge");
            reseed(p, 3 * PowerValues.NEBULA_DODGE, false);
            h.assertTrue(p.isInvulnerableTo(p.damageSources().mobAttack(strong)), "its attacker's next try: the same dodge");
            clock.setGameTime(start);
            reseed(p, 3 * PowerValues.NEBULA_DODGE, false);
            h.assertFalse(p.isInvulnerableTo(p.damageSources().mobAttack(strong)), "the clock set back 100 ticks: rolled anew (and this roll misses)");
        } finally {
            clock.setGameTime(start);
            strong.discard();
            for (Husk k : others) k.discard();
            Build.forget(p.getUUID());
            p.invulnerableTime = 0;
            p.setHealth(p.getMaxHealth());
        }
    }

    /**
     * Whether a blow in the hurt cooldown is stronger than the hit it holds is asked of the amount vanilla will compare: one
     * that is stronger only until the stage ward and the build's ward have both cut it is never rolled; one that is stronger
     * only with the Tide weapon's flat damage on a wet target is dodged. So the place that asks (the seals' listener) comes
     * after all three.
     */
    private static void comparedWhenFinal(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 6.5)), by = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 6.5));
        Husk husk = husk(h, 13, 4);
        MinecraftServer server = h.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        BlockPos water = new BlockPos(12, 2, 6);
        float three = 3 * PowerValues.NEBULA_DODGE;
        try {
            EventPriority asked = GuideTests.priority(AscendantAbilities.class, "seals");
            for (EventPriority before : List.of(GuideTests.priority(StageWard.class, "onIncomingDamage"), GuideTests.priority(BuildEvents.class, "victimWard"),
                    GuideTests.priority(WeaponAbilities.class, "incoming"))) {
                h.assertTrue(before.ordinal() < asked.ordinal(), "the wards and the Tide's damage (" + before + ") before the dodge (" + asked + ")");
            }
            Bosses2Tests.hurtable(p);
            BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"),
                    socketed(Empire.CHESTPLATE.get(), "sentinel_construct", "sentinel_construct", "sentinel_construct"));
            h.setBlock(water, Blocks.WATER);
            p.doTick();
            h.assertTrue(p.isInWaterOrRain(), "the wearer stands in the water");
            float held = 4, stage = 1 - (float) StageWard.ward(p), build = 1 - 3 * PowerValues.SENTINEL_WARD;
            float cut = held * 0.999f / (stage * build);
            h.assertTrue(cut * stage > held && cut * build > held, "either ward alone leaves more than the cooldown holds: " + cut);
            int mists = mists(p);
            cooldownOf(p, held);
            forceDodge(p);
            p.hurt(p.damageSources().mobAttack(husk), cut);
            h.assertTrue(mists(p) == mists && p.getRandom().nextFloat() < three, "both wards leave it no stronger: never rolled, no mist");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "vanilla drops it");

            ItemStack tide = new ItemStack(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get());
            tide.set(Titans.ELEMENT.get(), Element.TIDE);
            BuildTestKit.hold(by, tide);
            float dry = held - 1;
            h.assertTrue((dry + WeaponAbilities.TIDE_WET_BONUS) * stage * build > held, "stronger with the Tide's damage, whatever is taken off after it");
            server.setPvpAllowed(true);
            cooldownOf(p, held);
            forceDodge(p);
            h.assertFalse(p.hurt(p.damageSources().playerAttack(by), dry), "a Tide sword's blow on the wet wearer, stronger only with its flat damage: dodged");
            CoreTests.eq(h, mists + 1, mists(p), "with its mist");
            CoreTests.eq(h, p.getMaxHealth(), p.getHealth(), "and no health lost");
            cooldownOf(p, held);
            reseed(p, three, false);
            h.assertTrue(p.hurt(p.damageSources().playerAttack(by), dry) && p.getHealth() < p.getMaxHealth(), "the roll missed: it lands");
        } finally {
            server.setPvpAllowed(pvp);
            h.setBlock(water, Blocks.AIR);
            husk.discard();
            CoreTests.removePlayers(h, p, by);
        }
    }

    /**
     * A full stage V Ascendant set with three Nebula splitters: a stronger blow dodged in the hurt cooldown spends no seal,
     * one that would land there does; and what a seal took counts for the cooldown: a blow no stronger than it is not rolled.
     * (The set's own roll, its bolt at an attacker, comes before the dodge's: {@link #afterTheBolt}.)
     */
    private static void sealsAfterTheDodge(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 6.5));
        Husk one = husk(h, 13, 4), two = husk(h, 13, 8), three = husk(h, 11, 8);
        try {
            Bosses2Tests.hurtable(p);
            TitanStageTests.wearAscendant(p, 5);
            BuildTestKit.sockets(p.getItemBySlot(EquipmentSlot.HEAD), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan");
            ArmorSets.syncBonuses(p);
            AscendantStageTests.tick(p);
            CoreTests.eq(h, 0b1111, AscendantStageTests.seals(p), "four seals ready");
            FallRescue.pay(p); // a fixed cost no seal takes and no dodge avoids opens the cooldown
            float health = p.getHealth();
            h.assertTrue(p.invulnerableTime > AscendantAbilities.HURT_COOLDOWN && health < p.getMaxHealth(), "a cooldown");
            int mists = mists(p);
            afterTheBolt(p, true);
            h.assertFalse(p.hurt(p.damageSources().mobAttack(one), 60), "a stronger blow in it, the roll forced: dodged");
            CoreTests.eq(h, mists + 1, mists(p), "with its mist");
            CoreTests.eq(h, 0b1111, AscendantStageTests.seals(p), "and no seal spent");
            CoreTests.eq(h, health, p.getHealth(), "no health lost");
            afterTheBolt(p, false);
            p.hurt(p.damageSources().mobAttack(two), 60);
            CoreTests.eq(h, 0b1110, AscendantStageTests.seals(p), "one the roll misses spends a seal");
            CoreTests.eq(h, health, p.getHealth(), "which takes it");
            afterTheBolt(p, true);
            p.hurt(p.damageSources().mobAttack(three), 50);
            CoreTests.eq(h, mists + 1, mists(p), "a weaker one after it, though stronger than what vanilla's cooldown holds: no mist");
            h.assertTrue(p.getRandom().nextFloat() < 3 * PowerValues.NEBULA_DODGE, "nor rolled");
            CoreTests.eq(h, 0b1110, AscendantStageTests.seals(p), "and no seal spent");
            CoreTests.eq(h, health, p.getHealth(), "nor health lost");
        } finally {
            CoreTests.removePlayers(h, p);
            for (Husk k : List.of(one, two, three)) k.discard();
        }
    }

    /**
     * Seeds the player's random so that a blow's first roll, the bolt a worn Ascendant set may strike its attacker with (25 %,
     * TitanAbilities.onHurt), misses and the next one dodges ({@code dodge}) or misses against three Nebula splitters.
     */
    private static void afterTheBolt(ServerPlayer p, boolean dodge) {
        for (long seed = 0; ; seed++) {
            p.getRandom().setSeed(seed);
            if (p.getRandom().nextFloat() >= 0.25f && p.getRandom().nextFloat() < 3 * PowerValues.NEBULA_DODGE == dodge) {
                p.getRandom().setSeed(seed);
                return;
            }
        }
    }

    /** At full health in the hurt cooldown of a hit of {@code held}, as vanilla opens it. */
    private static void cooldownOf(ServerPlayer p, float held) {
        Build.forget(p.getUUID());
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 20;
        p.lastHurt = held;
    }

    /** The last effect the player was sent, or null. */
    private static PlayerFx.Sent lastSent(ServerPlayer p) {
        List<PlayerFx.Sent> sent = PlayerFx.sentBy(p);
        return sent.isEmpty() ? null : sent.getLast();
    }

    /** Sets the block at height {@code y} two blocks north and south of the Colossus test's wearer: where its step goes. */
    private static void bothSides(GameTestHelper h, int y, Block block) {
        h.setBlock(new BlockPos(8, y, 6), block);
        h.setBlock(new BlockPos(8, y, 10), block);
    }

    /** Sets a strip of floor at height {@code y} under the wearer of {@link #stepsLevelFirst} and both its steps. */
    private static void strip(GameTestHelper h, int y, Block block) {
        for (int z = 6; z <= 10; z++) h.setBlock(new BlockPos(8, y, z), block);
    }

    /**
     * The Colossus's step on a strip of floor in the open air (over the test's own ceiling), ruling B.27. On floors lower
     * than a full block (bottom slabs, closed trapdoors, soul sand, a dirt path), one block thick over a room 3 or 2 blocks
     * high: always level, never into the room; from a slab onto closed trapdoors: down onto them. Over what is low there (a
     * carpet, two snow layers, a slab, an unlit campfire) it steps up onto it, if there is room over it; over a slab in
     * between it comes down on the floor behind it; a block higher than a step's height refuses it. To the side where the
     * body would touch what hurts or holds it (berries, a cactus, a wither rose, powder snow, a cobweb, an end portal, a lit
     * campfire), or a boat in the way: no step.
     */
    private static void stepsLevelFirst(GameTestHelper h, ServerPlayer p, LivingEntity archer) {
        int y = 24;
        for (int room = 3; room >= 2; room--) {
            strip(h, y - room - 1, Blocks.STONE);
            for (Block low : List.of(Blocks.OAK_SLAB, Blocks.OAK_TRAPDOOR, Blocks.SOUL_SAND, Blocks.DIRT_PATH)) {
                strip(h, y, low);
                steps(h, p, archer, y, 0, "a floor of " + low + " over a room " + room + " high");
            }
            strip(h, y, Blocks.OAK_TRAPDOOR);
            h.setBlock(new BlockPos(8, y, 8), Blocks.OAK_SLAB);
            steps(h, p, archer, y, 3 / 16.0 - 0.5, "from a slab onto trapdoors over a room " + room + " high");
            strip(h, y - room - 1, Blocks.AIR);
        }
        strip(h, y, Blocks.STONE);
        BlockState snow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2);
        BlockState unlit = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false);
        BlockPos north = new BlockPos(8, y + 1, 6), south = new BlockPos(8, y + 1, 10);
        for (BlockState low : List.of(Blocks.WHITE_CARPET.defaultBlockState(), snow, Blocks.OAK_SLAB.defaultBlockState(), unlit)) {
            h.setBlock(north, low);
            h.setBlock(south, low);
            BlockPos at = h.absolutePos(north);
            steps(h, p, archer, y, low.getCollisionShape(h.getLevel(), at).max(Direction.Axis.Y), "from a bare floor up onto " + low);
        }
        bothSides(h, y + 1, Blocks.OAK_SLAB);
        bothSides(h, y + 3, Blocks.STONE);
        Vec3 bare = stand(h, p, y);
        CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, bare)), "a ceiling two blocks over the floor, a slab on it: no room, no step");
        bothSides(h, y + 1, Blocks.WHITE_CARPET);
        steps(h, p, archer, y, 1 / 16.0, "a carpet under that ceiling");
        bothSides(h, y + 3, Blocks.AIR);
        bothSides(h, y + 1, Blocks.STONE);
        CoreTests.eq(h, "[0, 0]", Arrays.toString(sides(h, p, archer, bare)), "a block higher than a step on both sides: no step");
        bothSides(h, y + 1, Blocks.AIR);
        for (int z : new int[]{7, 9}) h.setBlock(new BlockPos(8, y + 1, z), Blocks.OAK_SLAB);
        steps(h, p, archer, y, 0, "over a slab in between onto the floor behind it");
        for (int z : new int[]{7, 9}) h.setBlock(new BlockPos(8, y + 1, z), Blocks.AIR);

        strip(h, y - 1, Blocks.STONE);
        for (Block on : List.of(Blocks.SWEET_BERRY_BUSH, Blocks.WITHER_ROSE, Blocks.COBWEB, Blocks.CAMPFIRE)) onlyNorth(h, p, archer, y, south, on);
        for (Block in : List.of(Blocks.CACTUS, Blocks.POWDER_SNOW, Blocks.END_PORTAL)) onlyNorth(h, p, archer, y, south.below(), in);
        Entity boat = h.spawn(EntityType.BOAT, new Vec3(8.5, y + 1, 10.5));
        int[] past = sides(h, p, archer, bare);
        boat.discard();
        h.assertTrue(past[0] > 0 && past[1] == 0, "a boat to the south: every step goes north: " + Arrays.toString(past));
        strip(h, y, Blocks.AIR);
        strip(h, y - 1, Blocks.AIR);
    }

    /** With {@code block} to the south of the wearer on the strip at {@code y}, there or sunk in it: every step goes north. */
    private static void onlyNorth(GameTestHelper h, ServerPlayer p, LivingEntity archer, int y, BlockPos south, Block block) {
        BlockState was = h.getBlockState(south);
        h.setBlock(south, block);
        int[] n = sides(h, p, archer, stand(h, p, y));
        h.assertTrue(h.getBlockState(south).is(block), block + " still there");
        h.assertTrue(n[0] > 0 && n[1] == 0, block + " to the south: every step goes north: " + Arrays.toString(n));
        h.setBlock(south, was);
    }

    /** The wearer on the strip at {@code y} steps to both sides, each time {@code up} blocks higher, and stands there. */
    private static void steps(GameTestHelper h, ServerPlayer p, LivingEntity archer, int y, double up, String what) {
        Vec3 from = stand(h, p, y);
        int[] n = sides(h, p, archer, from, to -> {
            GearScoreTests.near(h, up, to - from.y, 1e-6, what + ": the step's height");
            h.assertTrue(stands(h, p), what + ": it stands there");
        });
        h.assertTrue(n[0] > 0 && n[1] > 0, what + ": steps to both sides: " + Arrays.toString(n));
    }

    /** Puts the player onto the middle of the strip at {@code y}; where it stands. */
    private static Vec3 stand(GameTestHelper h, ServerPlayer p, int y) {
        BlockPos under = new BlockPos(8, y, 8);
        double top = h.getBlockState(under).getCollisionShape(h.getLevel(), h.absolutePos(under)).max(Direction.Axis.Y);
        Vec3 at = h.absoluteVec(new Vec3(8.5, y + top, 8.5));
        p.teleportTo(at.x, at.y, at.z);
        h.assertTrue(stands(h, p), "the wearer stands on " + h.getBlockState(under));
        return at;
    }

    /** Whether something carries the player where it is, its body in no block. */
    private static boolean stands(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().noCollision(p) && !h.getLevel().noCollision(p, p.getBoundingBox().move(0, -0.01, 0));
    }

    /** A husk that stands still (a husk, not a zombie: the sun never burns it). */
    private static Husk husk(GameTestHelper h, int x, int z) {
        Husk k = h.spawn(EntityType.HUSK, new BlockPos(x, 2, z));
        k.setNoAi(true);
        return k;
    }

    private static SentinelConstruct boss(GameTestHelper h, int x, int z) {
        SentinelConstruct b = h.spawn(Empire.SENTINEL.get(), new BlockPos(x, 2, z));
        b.setNoAi(true);
        b.skipIntro();
        return b;
    }

    /** {@code item} at stage V with these bosses' splitters. */
    private static ItemStack socketed(Item item, String... bosses) {
        return BuildTestKit.sockets(BuildTestKit.at(item, 5), bosses);
    }

    private static ItemStack voids(Item item) {
        return socketed(item, "void_sovereign", "void_sovereign", "void_sovereign");
    }

    /** No natural regeneration (food under 18, no saturation): a heal the test sees is the power's. */
    private static void noRegen(ServerPlayer p) {
        p.getFoodData().setFoodLevel(17);
        p.getFoodData().setSaturation(0);
    }

    /** A build player modifier's amount on the player (a player-kind id), NaN when there is none. */
    private static double amount(ServerPlayer p, Holder<Attribute> attribute, String name) {
        AttributeModifier m = p.getAttribute(attribute).getModifier(Build.playerModifierId(name));
        return m == null ? Double.NaN : m.amount();
    }

    /** The same hit on both players at full health, their hurt cooldowns ended first: the health each lost. */
    private static float[] hitBoth(ServerPlayer p, ServerPlayer q, Supplier<DamageSource> source, float amount) {
        float[] lost = new float[2];
        ServerPlayer[] both = {p, q};
        for (int i = 0; i < 2; i++) {
            ServerPlayer x = both[i];
            x.invulnerableTime = 0;
            x.setHealth(20);
            x.hurt(source.get(), amount);
            lost[i] = 20 - x.getHealth();
        }
        return lost;
    }

    /** The damage multiplier the listeners leave on a 13-block fall of {@code p} (the event as a landing posts it). */
    private static float fallMultiplier(ServerPlayer p) {
        return NeoForge.EVENT_BUS.post(new LivingFallEvent(p, 13, 1)).getDamageMultiplier();
    }

    /**
     * How many of {@code tries} fresh hits of {@code source} the player dodges, each asked twice as a hit asks: one answer.
     * Each is a blow of its own: the dodge before it is forgotten.
     */
    private static int dodges(GameTestHelper h, ServerPlayer p, Supplier<DamageSource> source, int tries) {
        int n = 0;
        for (int i = 0; i < tries; i++) {
            Build.forget(p.getUUID());
            DamageSource s = source.get();
            boolean first = p.isInvulnerableTo(s);
            h.assertTrue(first == p.isInvulnerableTo(s), "asked again for the same hit: the same answer");
            if (first) n++;
        }
        return n;
    }

    /**
     * The dodges among 100 fresh arrows flying east at the wearer on {@code start}: {those with a step north, south}, the
     * wearer put back after each.
     */
    private static int[] sides(GameTestHelper h, ServerPlayer p, LivingEntity archer, Vec3 start) {
        return sides(h, p, archer, start, y -> {});
    }

    /** {@link #sides}, each step's height told to {@code height} while the wearer is there. */
    private static int[] sides(GameTestHelper h, ServerPlayer p, LivingEntity archer, Vec3 start, DoubleConsumer height) {
        int[] n = {0, 0};
        for (int i = 0; i < 100; i++) {
            Projectile shot = shot(h, archer, start, false);
            if (impact(shot, p).isCanceled()) {
                n[p.getZ() < start.z ? 0 : 1]++;
                height.accept(p.getY());
                p.teleportTo(start.x, start.y, start.z);
            }
            shot.discard();
        }
        return n;
    }

    /** How many position packets (a teleport's) the player was sent (its connection keeps every packet). */
    private static int positionPackets(ServerPlayer p) {
        return (int) ((EmbeddedChannel) p.connection.getConnection().channel()).outboundMessages().stream()
                .filter(m -> m instanceof ClientboundPlayerPositionPacket).count();
    }

    /** How many of the Nebula's mists are among the player's last effects (its dodges). */
    static int mists(ServerPlayer p) {
        return (int) PlayerFx.sentBy(p).stream().filter(s -> s.spec().kind() == Fx2.Kind.POOL && s.spec().material() == Fx2.Material.NEBULA).count();
    }

    /** Three Nebula Leviathan splitters worn: its dodge at the cap. */
    static void wearNebula(ServerPlayer p) {
        BuildTestKit.wear(p, socketed(Empire.HELMET.get(), "nebula_leviathan", "nebula_leviathan", "nebula_leviathan"));
    }

    /** {@link #reseed}: the next blow at a wearer of three Nebula splitters is dodged, where a dodge works at all. */
    static void forceDodge(ServerPlayer p) {
        reseed(p, 3 * PowerValues.NEBULA_DODGE, true);
    }

    /** Seeds the player's random so that its next roll against {@code chance} dodges ({@code dodge}) or misses. */
    private static void reseed(ServerPlayer p, float chance, boolean dodge) {
        for (long seed = 0; ; seed++) {
            p.getRandom().setSeed(seed);
            if (p.getRandom().nextFloat() < chance == dodge) {
                p.getRandom().setSeed(seed);
                return;
            }
        }
    }

    /** An arrow (or a homing shulker bullet) three blocks west of {@code at}, flying east at it. */
    private static Projectile shot(GameTestHelper h, LivingEntity archer, Vec3 at, boolean homing) {
        Projectile shot = homing ? new ShulkerBullet(EntityType.SHULKER_BULLET, h.getLevel()) : new Arrow(h.getLevel(), archer, new ItemStack(Items.ARROW), null);
        shot.setPos(at.x - 3, at.y + 1, at.z);
        shot.setDeltaMovement(1, 0, 0);
        return shot;
    }

    /** The projectile's impact on {@code p}, posted as a projectile's tick posts it; the event as the listeners left it. */
    private static ProjectileImpactEvent impact(Projectile shot, ServerPlayer p) {
        return NeoForge.EVENT_BUS.post(new ProjectileImpactEvent(shot, new EntityHitResult(p)));
    }
}
