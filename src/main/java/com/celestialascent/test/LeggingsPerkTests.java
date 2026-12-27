package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.SafePush;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * The leggings' perks (spec §3.2; decisions E, B.6, B.9; answers Q3, Q4), each on its own, and SafePush's victim
 * factor with the pulls that it leaves alone.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LeggingsPerkTests {
    private LeggingsPerkTests() {}

    static final String LEGS = "c2_legs";
    /** Hunting Fever's test places a boss beside its player: a batch of its own, so no other test's player is its participant. */
    static final String HUNTING = "c2_hunting";

    /** Imperial leggings at {@code stage} with these perks chosen. */
    private static ItemStack legs(int stage, PerkId... perks) {
        return BuildTestKit.piece(Empire.LEGGINGS.get(), stage, perks);
    }

    /** A perk's player-level speed modifier on {@code p}, or null. */
    private static @Nullable AttributeModifier speed(ServerPlayer p, PerkId perk) {
        return p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Build.playerModifierId(perk.key() + "_speed"));
    }

    /**
     * Charge (decisions E, P6): +10 % speed (a share of the total) while the server sees a sprint, under the build's
     * player id; it ends with the sprint; the stage's other option gives none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS)
    public static void chargeWhileSprinting(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            BuildTestKit.wear(p, legs(2, PerkId.CHARGE));
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.CHARGE) == null, "walking: no Charge");
            p.setSprinting(true);
            BuildTestKit.tick(p);
            AttributeModifier m = speed(p, PerkId.CHARGE);
            h.assertTrue(m != null && m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "sprinting: a share of the total speed: " + m);
            GearScoreTests.near(h, PerkValues.CHARGE, m.amount(), 1e-9, "+10 %");
            p.setSprinting(false);
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.CHARGE) == null, "it ends with the sprint");
            BuildTestKit.wear(p, legs(2, PerkId.FIRM_STANCE));
            p.setSprinting(true);
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.CHARGE) == null, "the stage's other option: none");
        } finally {
            p.setSprinting(false);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Firm Stance (decisions B.6, B.9; answers Q3, Q4): every knockback a tenth less. A boss's
     * knockback is cut once (its safe velocity is a pull's, no factor again). A boss's push that is no knockback event
     * is cut by SafePush's factor: its horizontal change a tenth less, the lift kept. A pull gets no factor, the giant's
     * grasp (a boss's pull site) among them. With Bulwark the push is x0.9 x0.75. A boss's explosion fires no knockback
     * event: its knockback is cut by the factor alone (BossKnockback.onExplosionKnockback sets SafePush.of's), once. A
     * zombie's push is unchanged.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS)
    public static void firmStanceTakesATenthOffKnockbackAndBossPushes(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Zombie z = ArmorPerkKit.zombie(h, new BlockPos(3, 2, 3));
        try {
            BuildTestKit.wear(p, legs(2, PerkId.CHARGE));
            BuildTestKit.apply(p);
            double plainKnock = ArmorPerkKit.knock(p), plainBoss = ArmorPerkKit.bossKnock(p);
            h.assertTrue(plainKnock > 0 && plainBoss > 0, "both knock back: " + plainKnock + ", " + plainBoss);
            BuildTestKit.wear(p, legs(2, PerkId.FIRM_STANCE));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, (1 - PerkValues.FIRM_STANCE) * plainKnock, ArmorPerkKit.knock(p), 1e-6, "a knockback: a tenth less");
            GearScoreTests.near(h, (1 - PerkValues.FIRM_STANCE) * plainBoss, ArmorPerkKit.bossKnock(p), 1e-6,
                    "a boss's knockback: a tenth less, once");
            GearScoreTests.near(h, 1 - PerkValues.FIRM_STANCE, Build.pushFactor(p), 1e-6, "a boss's push: its factor");
            p.setOnGround(true);
            p.setDeltaMovement(new Vec3(0.1, 0, 0));
            Vec3 pushed = SafePush.of(p, new Vec3(0.4, 0.3, 0));
            GearScoreTests.near(h, 0.1 + 0.3 * (1 - PerkValues.FIRM_STANCE), pushed.x, 1e-6, "a boss's push: its horizontal change a tenth less");
            GearScoreTests.near(h, 0.3, pushed.y, 1e-9, "the lift as it was");
            GearScoreTests.near(h, 0.4, SafePush.pull(p, new Vec3(0.4, 0.3, 0)).x, 1e-9, "a pull: no factor");
            SentinelConstruct bomber = Empire.SENTINEL.get().create(h.getLevel());
            try {
                p.setDeltaMovement(Vec3.ZERO);
                Explosion blast = new Explosion(h.getLevel(), bomber, p.getX() - 2, p.getY(), p.getZ(), 2f, false, Explosion.BlockInteraction.KEEP);
                ExplosionKnockbackEvent knock = new ExplosionKnockbackEvent(h.getLevel(), blast, p, new Vec3(0.4, 0.2, 0));
                BossKnockback.onExplosionKnockback(knock);
                GearScoreTests.near(h, 0.4 * (1 - PerkValues.FIRM_STANCE), knock.getKnockbackVelocity().x, 1e-6,
                        "a boss's explosion: no knockback event, its knockback cut by the factor, once");
                GearScoreTests.near(h, 0.2, knock.getKnockbackVelocity().y, 1e-9, "its lift as it was");
            } finally {
                bomber.discard();
            }
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.BULWARK));
            double both = (1 - PerkValues.FIRM_STANCE) * (1 - PerkValues.BULWARK);
            GearScoreTests.near(h, both, Build.pushFactor(p), 1e-6, "with Bulwark: x0.9 x0.75");
            p.setDeltaMovement(new Vec3(0.1, 0, 0));
            GearScoreTests.near(h, 0.1 + 0.3 * both, SafePush.of(p, new Vec3(0.4, 0.3, 0)).x, 1e-6, "its push: both factors");
            Vec3 ground = p.position().add(6, 0, 0);
            p.setDeltaMovement(Vec3.ZERO);
            Vec3 cut = com.celestialascent.ascendant.finale.GiantMoves.graspPull(p, ground.add(0, 3, 0), ground);
            h.assertTrue(cut.x > 0, "the giant's grasp draws the wearer: " + cut);
            BuildTestKit.wear(p, legs(2, PerkId.CHARGE), BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.LIFESTEAL));
            p.setDeltaMovement(Vec3.ZERO);
            GearScoreTests.near(h, com.celestialascent.ascendant.finale.GiantMoves.graspPull(p, ground.add(0, 3, 0), ground).x, cut.x, 1e-9,
                    "the giant's grasp is a pull: no build's factor");
            GearScoreTests.near(h, 0.4, SafePush.of(z, new Vec3(0.4, 0.3, 0)).x, 1e-9, "a zombie's push: as it is");
        } finally {
            z.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Breakthrough (decision E; R12): while the server sees a sprint, a small monster within 1.5 blocks is pushed
     * sideways, square to the wearer's facing and away from its path, by a safe horizontal push of 0.6. Nothing while
     * walking; a monster wider than a block stays, and so does one beyond 1.5 blocks. At most every 10 ticks. One that
     * flies takes the push whole however high it is (ruling B.20); a walker at a ledge is not pushed off it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS)
    public static void breakthroughPushesSmallMonstersAside(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 6.5));
        Zombie side = ArmorPerkKit.zombie(h, new BlockPos(7, 2, 7));
        Zombie far = ArmorPerkKit.zombie(h, new BlockPos(12, 2, 12));
        Spider big = h.spawn(EntityType.SPIDER, new BlockPos(5, 2, 6));
        big.setNoAi(true);
        Vex vex = h.spawn(EntityType.VEX, new BlockPos(13, 2, 1));
        vex.setNoAi(true);
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 13.5));
        Vec3 sideAt = side.position();
        Runnable cleanUp = () -> {
            side.discard();
            far.discard();
            big.discard();
            vex.discard();
            p.setSprinting(false);
            CoreTests.removePlayers(h, q);
            CoreTests.removePlayers(h, p);
        };
        try {
            p.setYRot(0); // running south (+z): the zombie is ahead and to the east
            BuildTestKit.wear(p, legs(3, PerkId.CHARGE, PerkId.BREAKTHROUGH));
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0, side.getDeltaMovement().horizontalDistance(), 1e-9, "walking: nothing");
            p.setSprinting(true);
            BuildTestKit.tick(p);
            Vec3 v = side.getDeltaMovement();
            GearScoreTests.near(h, PerkValues.BREAKTHROUGH_PUSH, v.x, 1e-6, "sprinting: a small monster pushed aside, east, off the path");
            GearScoreTests.near(h, 0, v.z, 1e-9, "sideways, not ahead");
            GearScoreTests.near(h, 0, big.getDeltaMovement().horizontalDistance(), 1e-9, "a monster wider than a block stays");
            GearScoreTests.near(h, 0, far.getDeltaMovement().horizontalDistance(), 1e-9, "one beyond 1.5 blocks stays");
            side.setDeltaMovement(Vec3.ZERO);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0, side.getDeltaMovement().horizontalDistance(), 1e-9, "at most every 10 ticks");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(PerkValues.BREAKTHROUGH_EVERY, () -> {
            try {
                side.moveTo(sideAt.x, sideAt.y, sideAt.z);
                side.setDeltaMovement(Vec3.ZERO);
                BuildTestKit.tick(p);
                h.assertTrue(side.getDeltaMovement().x > 0, "10 ticks on: again");
                // High over the floor, no landing in reach: a flier takes the push whole (ruling B.20), a walker at a ledge none.
                h.setBlock(new BlockPos(9, 6, 9), Blocks.STONE); // under the test's barrier roof
                Vec3 high = h.absoluteVec(new Vec3(9.95, 7, 9.5)), wearer = h.absoluteVec(new Vec3(9.2, 7, 8.8));
                side.moveTo(high.x, high.y, high.z);
                side.setDeltaMovement(Vec3.ZERO);
                vex.moveTo(high.x, high.y, high.z);
                vex.setDeltaMovement(Vec3.ZERO);
                BuildTestKit.wear(q, legs(3, PerkId.BREAKTHROUGH));
                q.moveTo(wearer.x, wearer.y, wearer.z, 0, 0);
                q.setSprinting(true);
                BuildTestKit.tick(q);
                GearScoreTests.near(h, PerkValues.BREAKTHROUGH_PUSH, vex.getDeltaMovement().x, 1e-6, "a Vex high over the ground: pushed whole");
                GearScoreTests.near(h, 0, side.getDeltaMovement().horizontalDistance(), 1e-9, "a zombie at a ledge: not pushed off it");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Endurance (decision E): a quarter of each tick's rise of the exhaustion level comes back. The first tick only looks.
     * Across vanilla's wrap at 4 (FoodData.tick takes 4 off) the rise is still read right, also a rise of 4 or more in the
     * wrap's tick (the saturation it took tells it), and so is one with no saturation left, where the wrap takes a point of
     * food (the food level tells it). Without the perk, all of it stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS)
    public static void enduranceRefundsAQuarterOfTheExhaustion(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            BuildTestKit.wear(p, legs(3, PerkId.ENDURANCE));
            FoodData food = p.getFoodData();
            food.setExhaustion(3.8f);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 3.8, food.getExhaustionLevel(), 1e-5, "the first tick only looks");
            p.causeFoodExhaustion(0.4f);
            food.tick(p);
            GearScoreTests.near(h, 0.2, food.getExhaustionLevel(), 1e-5, "vanilla took 4 off (a point of saturation)");
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0.2 - 0.4 * PerkValues.ENDURANCE, food.getExhaustionLevel(), 1e-5, "across the wrap: a quarter of the rise back");
            p.causeFoodExhaustion(1.0f);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0.1 + 1.0 * (1 - PerkValues.ENDURANCE), food.getExhaustionLevel(), 1e-5, "a quarter of each rise back");
            p.causeFoodExhaustion(6.0f);
            food.tick(p);
            GearScoreTests.near(h, 0.85 + 6.0 - 4, food.getExhaustionLevel(), 1e-5, "a rise of 6, and vanilla took 4 off");
            BuildTestKit.tick(p);
            GearScoreTests.near(h, 0.85 + 6.0 - 4 - 6.0 * PerkValues.ENDURANCE, food.getExhaustionLevel(), 1e-5,
                    "a rise past 4 across the wrap: a quarter of all of it back");
            food.setSaturation(0);
            Build.forget(p.getUUID()); // a fresh look: the saturation set by hand is no wrap
            BuildTestKit.tick(p);
            float hungry = food.getExhaustionLevel();
            int level = food.getFoodLevel();
            p.causeFoodExhaustion(6.0f);
            food.tick(p);
            CoreTests.eq(h, level - 1, food.getFoodLevel(), "no saturation left: vanilla took 4 off and a point of food");
            BuildTestKit.tick(p);
            GearScoreTests.near(h, hungry + 6.0 - 4 - 6.0 * PerkValues.ENDURANCE, food.getExhaustionLevel(), 1e-5,
                    "a rise past 4 across a wrap that took food: a quarter of all of it back");
            BuildTestKit.wear(p, legs(3, PerkId.BREAKTHROUGH));
            float before = food.getExhaustionLevel();
            p.causeFoodExhaustion(1.0f);
            BuildTestKit.tick(p);
            GearScoreTests.near(h, before + 1.0, food.getExhaustionLevel(), 1e-5, "without Endurance: all of it");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Nimble (decision E): +10 % speed (a share of the total, the build's player id) for 3 s after a hit with an
     * attacker. Untouched, nothing; a fall is no hit; 3 s on, nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS, timeoutTicks = 120)
    public static void nimbleAfterTakingAHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        Zombie z = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4));
        Runnable cleanUp = () -> {
            z.discard();
            CoreTests.removePlayers(h, p);
        };
        try {
            BuildTestKit.wear(p, legs(4, PerkId.NIMBLE));
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.NIMBLE) == null, "untouched: no Nimble");
            ArmorPerkKit.lost(p, p.damageSources().fall(), 2);
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.NIMBLE) == null, "a fall is no hit");
            ArmorPerkKit.lost(p, p.damageSources().mobAttack(z), 2);
            BuildTestKit.tick(p);
            AttributeModifier m = speed(p, PerkId.NIMBLE);
            h.assertTrue(m != null && m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "after a hit: Nimble's speed: " + m);
            GearScoreTests.near(h, PerkValues.NIMBLE, m.amount(), 1e-9, "+10 %");
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(PerkValues.NIMBLE_TICKS, () -> {
            try {
                BuildTestKit.tick(p);
                h.assertTrue(speed(p, PerkId.NIMBLE) == null, "3 s on: over");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Rock (decisions B.6, P2): a 15 % ward while sneaking, none while standing. A whole hit while sneaking takes 15 %
     * less; a fixed cost passes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS)
    public static void rockWardsWhileSneaking(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        try {
            BuildTestKit.wear(p, legs(4, PerkId.ROCK));
            BuildTestKit.apply(p);
            DamageSource magic = p.damageSources().magic();
            GearScoreTests.near(h, 0, Parts.perk(PerkId.ROCK).ward(p, magic, 1), 1e-9, "standing: nothing");
            float standing = ArmorPerkKit.lost(p, magic, 10);
            p.setShiftKeyDown(true);
            GearScoreTests.near(h, PerkValues.ROCK, Parts.perk(PerkId.ROCK).ward(p, magic, 1), 1e-6, "sneaking: 15 %");
            GearScoreTests.near(h, (1 - PerkValues.ROCK) * standing, ArmorPerkKit.lost(p, magic, 10), 1e-4, "a hit while sneaking: 15 % less");
            GearScoreTests.near(h, 4, ArmorPerkKit.lost(p, p.damageSources().starve(), 4), 1e-4, "a fixed cost passes");
        } finally {
            p.setShiftKeyDown(false);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Hunting Fever (decisions E, P6): +15 % speed while the wearer is a participant of a living boss that is outside a
     * scene. No boss near, nothing; a boss in its intro (a loaded scene, no AI), nothing; its intro over, the fever; the
     * boss gone, nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HUNTING)
    public static void huntingFeverWhileABossFightsNear(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        try {
            BuildTestKit.wear(p, legs(5, PerkId.HUNTING_FEVER));
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.HUNTING_FEVER) == null, "no boss near: no fever");
            CompoundTag intro = new CompoundTag();
            intro.putBoolean("IntroDone", true);
            intro.putByte("Scene", (byte) BossScene.INTRO.ordinal());
            intro.putInt("SceneTicks", 100);
            boss.load(intro);
            boss.setNoAi(true);
            Vec3 at = h.absoluteVec(new Vec3(11.5, 1, 11.5));
            boss.moveTo(at.x, at.y, at.z);
            h.getLevel().addFreshEntity(boss);
            h.assertTrue(boss.inScene(), "the boss plays its intro");
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.HUNTING_FEVER) == null, "a boss in a scene: no fever");
            boss.skipIntro();
            h.assertFalse(boss.inScene(), "its intro over");
            BuildTestKit.tick(p);
            AttributeModifier m = speed(p, PerkId.HUNTING_FEVER);
            h.assertTrue(m != null && m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "a boss fights near: the fever: " + m);
            GearScoreTests.near(h, PerkValues.HUNTING_FEVER, m.amount(), 1e-9, "+15 % speed");
            boss.discard();
            BuildTestKit.tick(p);
            h.assertTrue(speed(p, PerkId.HUNTING_FEVER) == null, "the boss gone: no fever");
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Roots (decisions E, B.6; the coordinator's ruling B.17): while sneaking, no knockback (a boss's knockback event
     * neither), a boss's push through SafePush half its horizontal change (its lift kept) and a 2 % ward. Standing, it is
     * knocked back, a boss's push is whole and it gets no ward. With Bulwark and Firm Stance too, sneaking, the factor is
     * the floor's half (0.75 x 0.9 x 0.5 would be 0.3375: a perk weakens a boss's push, never cancels it, spec §3.3).
     */
    @GameTest(template = CoreTests.FLOOR, batch = LEGS)
    public static void rootsHoldsWhileSneaking(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        try {
            BuildTestKit.wear(p, legs(5, PerkId.ROOTS));
            BuildTestKit.apply(p);
            DamageSource magic = p.damageSources().magic();
            p.setShiftKeyDown(true);
            GearScoreTests.near(h, 0, ArmorPerkKit.knock(p), 1e-9, "sneaking: no knockback");
            GearScoreTests.near(h, 0, ArmorPerkKit.bossKnock(p), 1e-9, "a boss's knockback too");
            GearScoreTests.near(h, PerkValues.ROOTS, Parts.perk(PerkId.ROOTS).ward(p, magic, 1), 1e-6, "and 2 % less damage");
            p.setDeltaMovement(Vec3.ZERO);
            Vec3 sneaking = SafePush.of(p, new Vec3(0.3, 0.2, 0));
            GearScoreTests.near(h, 0.3 * PerkValues.ROOTS_PUSH, sneaking.x, 1e-6, "a boss's push: half its horizontal change");
            GearScoreTests.near(h, 0.2, sneaking.y, 1e-9, "its lift kept");
            p.setShiftKeyDown(false);
            h.assertTrue(ArmorPerkKit.knock(p) > 0, "standing: knocked back");
            GearScoreTests.near(h, 0, Parts.perk(PerkId.ROOTS).ward(p, magic, 1), 1e-9, "standing: no ward");
            p.setDeltaMovement(Vec3.ZERO);
            GearScoreTests.near(h, 0.3, SafePush.of(p, new Vec3(0.3, 0.2, 0)).x, 1e-9, "standing: a boss's push whole");
            BuildTestKit.wear(p, legs(5, PerkId.FIRM_STANCE, PerkId.ROOTS), BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.BULWARK));
            GearScoreTests.near(h, (1 - PerkValues.FIRM_STANCE) * (1 - PerkValues.BULWARK), Build.pushFactor(p), 1e-6,
                    "Bulwark and Firm Stance, standing: x0.9 x0.75");
            p.setShiftKeyDown(true);
            GearScoreTests.near(h, Build.PUSH_FACTOR_FLOOR, Build.pushFactor(p), 1e-9, "and Roots, sneaking: the floor's half, exactly");
            p.setDeltaMovement(Vec3.ZERO);
            GearScoreTests.near(h, 0.3 * Build.PUSH_FACTOR_FLOOR, SafePush.of(p, new Vec3(0.3, 0.2, 0)).x, 1e-6, "its push: half, never less");
        } finally {
            p.setShiftKeyDown(false);
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}
