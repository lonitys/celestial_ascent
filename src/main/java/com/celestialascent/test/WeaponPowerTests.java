package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.evolution.socket.WeaponPowers;
import com.celestialascent.stars.StellarAbilities;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The weapon socket powers (spec §3.3, §4.1-§4.3; decisions F, B.4, B.5, B.12, B.14, C.4, G.1, G.2): each from the main
 * hand only, its values times its copies; the damage powers on melee hits, inside +30 % against a boss or a player (B.30);
 * the on-hit powers on the main target, never a slow, a blind or a push on a boss; lifesteal at most 5 % of the damage a
 * boss or a player takes. Husks and vexes, not zombies, wherever a mob's health, fire or speed is read (the test floor lets the sun through).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponPowerTests {
    private WeaponPowerTests() {}

    static final String POWERS = "c2_weapon_powers";
    /** The two caps, end to end, on a boss and on another player: a boss and players of their own (decision L.2). */
    static final String CAPS = "c2_caps";

    /** Frost Titan (decisions F, B.5, B.12): a hit slows its target for 2 s a copy (two: 4 s of Slowness I); never a boss; magic is no hit of the weapon, and a hit the absorption took whole does nothing (every on-hit power); a real swing's sweep hurts the husk beside its target and slows only the target. */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void frostWeaponSlowsButNoBoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4), other = husk(h, 6, 7), guarded = husk(h, 3, 7), struck = tough(husk(h, 6, 1)), beside = tough(husk(h, 6, 2));
        guarded.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
        guarded.setAbsorptionAmount(20);
        SentinelConstruct boss = boss(h, 11, 11);
        try {
            BuildTestKit.hold(p, sword("frost_titan", "frost_titan"));
            BuildTestKit.meleeHit(p, husk, 1);
            MobEffectInstance slow = husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null, "the husk hit is slowed");
            CoreTests.eq(h, 2 * PowerValues.FROST_WEAPON_TICKS, slow.getDuration(), "two copies: 4 s");
            CoreTests.eq(h, 0, slow.getAmplifier(), "Slowness I");
            BuildTestKit.meleeHit(p, boss, 1);
            h.assertFalse(boss.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "never a boss");
            other.hurt(p.damageSources().indirectMagic(p, p), 1);
            h.assertFalse(other.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "magic is no hit of the weapon");
            BuildTestKit.meleeHit(p, guarded, 4);
            h.assertTrue(guarded.getAbsorptionAmount() < 20, "the absorption took the hit whole");
            h.assertFalse(guarded.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a hit that dealt no damage slows nothing");
            BuildTestKit.apply(p);
            BuildTestKit.charge(p);
            Vec3 at = h.absoluteVec(new Vec3(5.0, 2, 1.5));
            p.moveTo(at.x, at.y, at.z, -90, 0);
            h.assertTrue(p.onGround() && p.getAttackStrengthScale(0.5f) > Build.CHARGED_SCALE, "on the ground and fully charged, as a sweep needs");
            p.attack(struck);
            h.assertTrue(struck.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a real swing: its target is slowed");
            h.assertTrue(beside.getHealth() < beside.getMaxHealth(), "its sweep hurts the husk beside it");
            h.assertFalse(beside.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "which no on-hit power touches");
        } finally {
            struck.discard();
            beside.discard();
            husk.discard();
            other.discard();
            guarded.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Tide Titan (decisions F, B.5, B.12): a hit pushes its target 0.3 a copy (two: 0.6), horizontal, away from the
     * attacker, the tick after the hit (inside it, vanilla's knockback would halve it), with a small water wave; a boss
     * and a realm seal get neither. Measured against the same hit of a sword without splitters (NoAi mobs keep their
     * speed, 0.98 of it a tick). The push never makes the hit weaker (ruling B.20): a Vex high over the ground takes it
     * whole, a husk at a ledge keeps the plain knockback and gains nothing, one with less room gains the share that fits.
     * Judged where the target comes to rest, not where it first touches the ground: a husk hit in the air slides on, on ice
     * far, and none slides over an edge ({@link #slidesStaySafe} with Slow Falling and a step down); and followed as it really
     * moves, so none falls into a gap before a wall, or off what bounces, brakes or carries it ({@link #ROWS}).
     * On a player the push comes in the hit's own knockback: one motion packet, the plain one's or stronger, and none after
     * it; at a ledge the plain one. A sprint hit's second knockback carries it whole ({@link #tideSprints}). The on-hit
     * powers act on a player as on a monster.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS, timeoutTicks = 140)
    public static void tideWeaponPushesWithAWave(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 10.5));
        Husk pushed = husk(h, 5, 4), plain = husk(h, 5, 10), ledge = husk(h, 8, 4), ledgePlain = husk(h, 8, 10), narrow = husk(h, 12, 1);
        Vex high = still(h.spawn(EntityType.VEX, new BlockPos(5, 20, 4))), highPlain = still(h.spawn(EntityType.VEX, new BlockPos(5, 20, 10)));
        SentinelConstruct boss = boss(h, 11, 7);
        ServerPlayer[] by = new ServerPlayer[4], struck = new ServerPlayer[4];
        ServerPlayer r = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 7, 2.5));
        Husk slides = walker(h, 6, 2), onIce = walker(h, 5, 12), far = walker(h, 3, 12);
        Runnable cleanUp = () -> {
            for (LivingEntity e : List.of(pushed, plain, ledge, ledgePlain, narrow, high, highPlain, slides, onIce, far)) e.discard();
            CoreTests.removePlayers(h, r);
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, q);
            for (int i = 0; i < 4; i++) for (ServerPlayer x : new ServerPlayer[]{by[i], struck[i]}) if (x != null) CoreTests.removePlayers(h, x);
        };
        List<List<Vec3>> sent = new ArrayList<>();
        List<Mob> onRows = rows(h);
        try {
            // 7 up: under the test's barrier roof, the floor too far below to land on
            for (int z : new int[]{4, 10}) h.setBlock(new BlockPos(8, 6, z), Blocks.STONE);
            strip(h, 10, 12, 1, Blocks.STONE);
            Vec3 edge = h.absoluteVec(new Vec3(8.9, 7, 4.5)), edgePlain = h.absoluteVec(new Vec3(8.9, 7, 10.5)), strip = h.absoluteVec(new Vec3(10, 7, 1.5));
            ledge.moveTo(edge.x, edge.y, edge.z);
            ledgePlain.moveTo(edgePlain.x, edgePlain.y, edgePlain.z);
            narrow.moveTo(strip.x, strip.y, strip.z);
            narrow.setDeltaMovement(0.4, -0.0784, 0); // as one that stands: with no fall speed the ground would not brake its second tick
            narrow.setOnGround(true);
            GearScoreTests.near(h, 0.4 + 0.75 * 1.2, SafePush.onTop(narrow, new Vec3(1.2, 0, 0)).x, 1e-9, "room for part of it: the strongest share that comes to rest safe, on top of its motion");
            slidesStaySafe(h, onIce);
            strip(h, 0, 12, 12, Blocks.ICE);
            strip(h, 2, 9, 2, Blocks.STONE);
            BuildTestKit.hold(r, sword("tide_titan", "tide_titan", "tide_titan"));
            struckInTheAir(h, r, slides, new Vec3(6, 7.57, 2.5));
            struckInTheAir(h, r, onIce, new Vec3(5, 7.57, 12.5));
            struckInTheAir(h, r, far, new Vec3(3, 2.57, 12.5));
            BuildTestKit.hold(p, sword("tide_titan", "tide_titan"));
            BuildTestKit.hold(q, plainSword());
            int fx = PlayerFx.sentBy(p).size();
            BuildTestKit.meleeHit(p, pushed, 1);
            BuildTestKit.meleeHit(q, plain, 1);
            GearScoreTests.near(h, plain.getDeltaMovement().x, pushed.getDeltaMovement().x, 1e-9, "inside the hit: the knockback alone");
            h.assertTrue(PlayerFx.sentBy(p).stream().skip(fx).anyMatch(s -> s.spec().kind() == Fx2.Kind.WAVE && s.spec().material() == Fx2.Material.WATER),
                    "the push's look: a water wave");
            int bossFx = PlayerFx.sentBy(p).size();
            BuildTestKit.meleeHit(p, boss, 1);
            RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel()); // never added to the level
            DamageSource src = p.damageSources().playerAttack(p);
            Parts.power(PowerId.TIDE_TITAN_WEAPON).afterHit(p, seal, new LivingDamageEvent.Post(seal, new DamageContainer(src, 4)), Build.hitOf(p, seal, src), 2);
            CoreTests.eq(h, bossFx, PlayerFx.sentBy(p).size(), "no wave on a boss, nor on a realm seal");
            BuildTestKit.meleeHit(p, ledge, 1);
            BuildTestKit.meleeHit(q, ledgePlain, 1);
            h.assertFalse(SafePush.landsOnGround(high, new Vec3(1, 0, 0)), "over the test's barrier roof: no landing in the Vex's reach");
            BuildTestKit.meleeHit(p, high, 1);
            BuildTestKit.meleeHit(q, highPlain, 1);
            h.setBlock(new BlockPos(11, 6, 14), Blocks.STONE);
            Vec3[] at = {new Vec3(2.5, 1, 1.5), new Vec3(2.5, 1, 7.5), new Vec3(2.5, 1, 13.5), new Vec3(11.9, 7, 14.5)};
            ItemStack[] with = {plainSword(), sword("tide_titan", "frost_titan", "nebula_leviathan"), sword("tide_titan", "tide_titan", "tide_titan"),
                    sword("tide_titan", "tide_titan", "tide_titan")};
            for (int i = 0; i < 4; i++) {
                by[i] = Bosses2Tests.survivalPlayer(h, at[i].add(-1.5, 0, 0));
                struck[i] = Bosses2Tests.survivalPlayer(h, at[i]);
                duel(h, by[i], struck[i], at[i], with[i]);
                sent.add(motions(struck[i]));
                CoreTests.eq(h, 1, sent.get(i).size(), "a player struck: one motion packet, " + sent.get(i));
            }
            GearScoreTests.near(h, 0.4, sent.get(0).get(0).x, 1e-3, "a plain sword: vanilla's knockback");
            GearScoreTests.near(h, 0.4 + 0.3, sent.get(1).get(0).x, 1e-3, "one copy: 0.3 more in the same knockback");
            GearScoreTests.near(h, 0.4 + 0.9, sent.get(2).get(0).x, 1e-3, "three copies: 0.9 more");
            h.assertTrue(sent.get(1).get(0).y >= sent.get(0).get(0).y, "no less lift");
            CoreTests.eq(h, sent.get(0).get(0), sent.get(3).get(0), "at a ledge: the plain knockback, nothing more");
            h.assertTrue(struck[1].hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && struck[1].hasEffect(MobEffects.BLINDNESS), "the other on-hit powers act on a player too");
            tideSprints(h);
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        h.runAfterDelay(3, () -> {
            try {
                double extra = pushed.getDeltaMovement().x - plain.getDeltaMovement().x;
                h.assertTrue(extra >= 0.55 && extra <= 0.61, "the next tick: two copies push 0.6 more, away from the attacker: " + extra);
                GearScoreTests.near(h, plain.getDeltaMovement().z, pushed.getDeltaMovement().z, 1e-9, "straight away from it");
                h.assertTrue(boss.getDeltaMovement().horizontalDistance() < 0.01, "a boss is never pushed: " + boss.getDeltaMovement());
                double flown = high.getDeltaMovement().x - highPlain.getDeltaMovement().x;
                h.assertTrue(highPlain.getDeltaMovement().x > 0.3 && flown >= 0.55 && flown <= 0.61, "a Vex high over the ground: the plain knockback and the whole push: " + flown);
                h.assertTrue(ledgePlain.getDeltaMovement().x > 0.3, "a plain hit at the ledge: " + ledgePlain.getDeltaMovement());
                GearScoreTests.near(h, ledgePlain.getDeltaMovement().x, ledge.getDeltaMovement().x, 1e-9, "a husk at a ledge: the plain knockback, and nothing gained");
                for (int i = 0; i < 4; i++) CoreTests.eq(h, sent.get(i), motions(struck[i]), "no motion packet after the hit's own");
            } catch (RuntimeException e) {
                cleanUp.run();
                throw e;
            }
        });
        h.runAfterDelay(ROWS_STRUCK, () -> strikeRows(h, r, onRows));
        h.runAfterDelay(60, () -> {
            try {
                Vec3 stone = h.relativeVec(slides.position()), ice = h.relativeVec(onIce.position()), free = h.relativeVec(far.position());
                h.assertTrue(stone.y >= 7 && stone.x < 10.3, "three copies on a husk in the air, 4 blocks from an edge: it stays on: " + stone);
                h.assertTrue(stone.x > 6 + 2.6, "and is still pushed farther than the plain hit's 2.2: " + stone);
                h.assertTrue(ice.y >= 7 && ice.x < 13.3, "8 blocks from an edge, on ice: it stays on: " + ice);
                h.assertTrue(ice.x > 5 + 4.5, "and is still pushed farther than the plain hit's 4: " + ice);
                h.assertTrue(free.x > 3 + 6.5, "far from any edge: the full push, landing and slide: " + free);
            } finally {
                cleanUp.run();
            }
        });
        h.runAfterDelay(ROWS_STRUCK + 60, () -> {
            for (int i = 0; i < ROWS.size(); i++) {
                Row row = ROWS.get(i);
                Mob k = onRows.get(i);
                Vec3 at = h.relativeVec(k.position());
                double lowest = rowY(i) + top(row.floor) - (row.shape == Shape.LEDGE ? 1 : 0);
                h.assertTrue(k.isAlive() && !k.isOnFire() && at.y > lowest - 1e-3, row.what + ": it stays on: " + at.subtract(0, rowY(i), 0));
            }
            h.succeed();
        });
    }

    /**
     * What a {@link Row} has besides its floor and its gap: more of the floor behind it, a wall 4 high there, or stone one
     * block higher; a roof 2 blocks over all of it; a slab on its last block before the gap; its last two blocks one lower; a
     * spring on its last block, which runs into the gap.
     */
    private enum Shape { FLOOR, WALL, STEP, ROOF, SLAB, LEDGE, SPRING }

    /**
     * A floor in the row's direction that ends at x 7, {@code wide} blocks of nothing (or {@code in} it, one block deep) and what
     * is behind it; a husk (or {@code who} else) {@code from} blocks before the edge, {@code up} over the floor, is struck with
     * {@code copies} Tide splitters (0: it gets the velocity a player got there from three), {@code water}: with a block of
     * water on the floor. In each the plain hit leaves it on, and the push takes it into the gap if it is judged by points
     * instead of its body, or by its body without what the row names.
     */
    private record Row(String what, double from, double up, int copies, Block floor, boolean water, int wide, Block in, Shape shape, EntityType<? extends Mob> who) {
        Row(String what, double from, double up, int copies, Block floor, boolean water, int wide, Block in, Shape shape) {
            this(what, from, up, copies, floor, water, wide, in, shape, EntityType.HUSK);
        }

        Row(String what, double from, double up, int copies, Block floor, int wide, Shape shape) {
            this(what, from, up, copies, floor, false, wide, Blocks.AIR, shape);
        }

        /** Whether it holds a fluid, which must run nowhere else. */
        boolean fluid() {
            return water || in != Blocks.AIR || shape == Shape.SPRING;
        }
    }

    /** Wider than any push: a cliff. */
    private static final int CLIFF = 7;
    /** Ticks until the rows' husks are struck: the water has run into its gaps by then. */
    private static final int ROWS_STRUCK = 35;
    /** The rows with water come first: the lowest ones, with nothing for it to run onto. */
    private static final List<Row> ROWS = List.of(
            new Row("shallow water running over the edge: the current takes on what comes to rest in it", 4.5, 0, 3, Blocks.STONE, true, 2, Blocks.AIR, Shape.WALL),
            new Row("shallow water: it glides farther than on the ground", 5, 1.5, 3, Blocks.STONE, true, 2, Blocks.AIR, Shape.FLOOR),
            new Row("a spring on the last block: its current takes on what stands in it with its edge only", 3.8, 0, 1, Blocks.STONE, false, 2, Blocks.AIR, Shape.SPRING),
            new Row("a gap 2 wide before a wall", 2.5, 0, 3, Blocks.STONE, 2, Shape.WALL),
            new Row("lava 2 wide before a wall", 2.5, 0, 3, Blocks.STONE, false, 2, Blocks.LAVA, Shape.WALL),
            new Row("soul sand before lava: it stops with its middle on the sand and its edge in the lava", 3.15, 0, 2, Blocks.SOUL_SAND, false, 2, Blocks.LAVA, Shape.WALL),
            new Row("a gap 1 wide before a wall", 2.5, 0, 3, Blocks.STONE, 1, Shape.WALL),
            new Row("a gap 3 wide before a wall", 2.5, 0, 3, Blocks.STONE, 3, Shape.WALL),
            new Row("a gap 2 wide before a wall, with the velocity a player struck there is sent", 2.5, 0, 0, Blocks.STONE, 2, Shape.WALL),
            new Row("a gap 1 wide before a wall, from farther: it stops at the wall, not a stride before it", 4, 1.5, 3, Blocks.STONE, 1, Shape.WALL),
            new Row("a gap before a floor one block higher", 2, 0.57, 3, Blocks.STONE, 1, Shape.STEP),
            new Row("a gap it would land right behind", 2.5, 0.57, 2, Blocks.STONE, 1, Shape.FLOOR),
            new Row("a cliff under a roof: the roof is no ground", 2, 0, 3, Blocks.STONE, CLIFF, Shape.ROOF),
            new Row("a slab on the last block before a cliff: it steps up on it, no wall", 4, 0.57, 3, Blocks.STONE, CLIFF, Shape.SLAB),
            new Row("slime before a cliff: it bounces on", 4, 0.57, 2, Blocks.SLIME_BLOCK, CLIFF, Shape.FLOOR),
            new Row("beds before a cliff: they bounce too", 4, 0.57, 2, Blocks.WHITE_BED, CLIFF, Shape.FLOOR),
            new Row("ice one block lower before a cliff: past the step the ice it left carries it on", 5, 0.57, 2, Blocks.ICE, CLIFF, Shape.LEDGE),
            new Row("a chicken before a cliff: it falls slower and flies farther", 4.25, 0.35, 2, Blocks.GRASS_BLOCK, false, CLIFF, Blocks.AIR, Shape.FLOOR, EntityType.CHICKEN),
            new Row("honey before a gap: it brakes, so it falls short of the far side", 2, 0.57, 3, Blocks.HONEY_BLOCK, 1, Shape.FLOOR));

    /** The height of a row's floor blocks: seven rows a storey, high over the test's roof. */
    private static int rowY(int i) {
        return 28 + 12 * (i / 7);
    }

    private static int rowZ(int i) {
        return 1 + 2 * (i % 7);
    }

    /** How high a block carries what stands on it, 0 to 1. */
    private static double top(Block floor) {
        return floor.defaultBlockState().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).max(Direction.Axis.Y);
    }

    /** Where a row's husk is struck (relative). */
    private static Vec3 rowSpot(int i) {
        Row row = ROWS.get(i);
        return new Vec3(7 - row.from, rowY(i) + top(row.floor) + row.up, rowZ(i) + 0.5);
    }

    /** Builds the {@link #ROWS}, each with its target standing where it is to be struck; all gone after the test. */
    private static List<Mob> rows(GameTestHelper h) {
        List<Mob> targets = new ArrayList<>();
        TrialTestKit.afterTest(h, () -> {
            targets.forEach(LivingEntity::discard);
            for (BlockPos p : BlockPos.betweenClosed(0, rowY(0) - 5, 0, 13, rowY(ROWS.size() - 1) + 5, 14)) {
                if (!h.getBlockState(p).isAir()) h.getLevel().setBlock(h.absolutePos(p), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        });
        for (int i = 0; i < ROWS.size(); i++) {
            Row row = ROWS.get(i);
            build(h, row, new BlockPos(0, rowY(i), rowZ(i)));
            Mob k = walker(h, row.who, 2, 7);
            Vec3 to = h.absoluteVec(rowSpot(i).subtract(0, row.up, 0));
            k.moveTo(to.x, to.y, to.z);
            targets.add(k);
        }
        return targets;
    }

    /** A row's blocks, from {@code start} on. */
    private static void build(GameTestHelper h, Row row, BlockPos start) {
        int far = 7 + row.wide;
        for (int x = 0; x <= 13; x++) {
            BlockPos at = start.east(x);
            boolean gap = x >= 7 && x < far, wall = row.shape == Shape.WALL && x >= far, low = row.shape == Shape.LEDGE && (x == 5 || x == 6);
            if (row.fluid()) for (int y = gap ? -4 : 0; y <= 1; y++) { // held in: the gap is a pit then
                h.setBlock(at.offset(0, y, -1), Blocks.STONE);
                h.setBlock(at.offset(0, y, 1), Blocks.STONE);
            }
            if (row.fluid() && gap) h.setBlock(at.below(row.in == Blocks.AIR ? 5 : 1), Blocks.STONE);
            if (row.fluid()) for (int y = 1; y <= 4; y++) if (x == 6 || x == far) h.setBlock(at.below(y), Blocks.STONE);
            h.setBlock(low ? at.below() : at, gap ? row.in : wall ? Blocks.STONE : row.floor);
            if (wall) for (int y = 1; y <= 4; y++) h.setBlock(at.above(y), Blocks.STONE);
            if (row.shape == Shape.STEP && x >= far) h.setBlock(at.above(), Blocks.STONE);
            if (row.shape == Shape.ROOF) h.setBlock(at.above(3), Blocks.STONE);
            if (row.shape == Shape.SLAB && x == 6) h.setBlock(at.above(), Blocks.STONE_SLAB);
            if (row.shape == Shape.SPRING && x == 6) h.setBlock(at.above(), Blocks.WATER);
            if (row.water && !gap && !wall) h.setBlock(at.above(), x == 0 || x == 13 ? Blocks.STONE : Blocks.WATER);
        }
    }

    /** Strikes every row's target from the west with its Tide splitters; the one without gets the velocity a player gets there. */
    private static void strikeRows(GameTestHelper h, ServerPlayer r, List<Mob> targets) {
        for (int i = 0; i < ROWS.size(); i++) {
            Row row = ROWS.get(i);
            Mob k = targets.get(i);
            BuildTestKit.hold(r, sword(Collections.nCopies(row.copies == 0 ? 3 : row.copies, "tide_titan").toArray(String[]::new)));
            if (row.up > 0) {
                struckInTheAir(h, r, k, rowSpot(i));
            } else if (row.copies > 0) {
                k.setDeltaMovement(Vec3.ZERO);
                r.moveTo(k.getX() - 1.5, k.getY(), k.getZ(), -90, 0);
                BuildTestKit.meleeHit(r, k, 1);
            } else {
                ServerPlayer by = Bosses2Tests.survivalPlayer(h, rowSpot(i)), struck = Bosses2Tests.survivalPlayer(h, rowSpot(i));
                try {
                    duel(h, by, struck, rowSpot(i), r.getMainHandItem().copy());
                    k.setDeltaMovement(motions(struck).get(0));
                } finally {
                    CoreTests.removePlayers(h, by, struck);
                }
            }
        }
    }

    /**
     * The share of a strong push that is safe for a husk in the air, asked without a flight: Slow Falling carries it far
     * enough to slide over the edge, and a step down on the way is a fall to the lower ground, not a slide over it; slime
     * throws it up but not while it sneaks, and honey brakes it but not with full movement efficiency. The strip at the
     * height 6 and the lower ground are built for it in the row 12 and cleared of what the flights do not use.
     */
    private static void slidesStaySafe(GameTestHelper h, Husk k) {
        Vec3 push = new Vec3(0.9, 0, 0);
        k.setDeltaMovement(0.4, 0, 0);
        k.setOnGround(false);
        strip(h, 0, 12, 12, Blocks.SLIME_BLOCK);
        Vec3 at = h.absoluteVec(new Vec3(4.25, 7.57, 12.5));
        k.moveTo(at.x, at.y, at.z);
        GearScoreTests.near(h, 0.4 + 0.5 * 0.9, SafePush.onTop(k, push).x, 1e-9, "on slime: it would bounce over the edge");
        k.setShiftKeyDown(true);
        GearScoreTests.near(h, 1.3, SafePush.onTop(k, push).x, 1e-9, "sneaking: slime does not throw it up");
        k.setShiftKeyDown(false);
        strip(h, 0, 12, 12, Blocks.HONEY_BLOCK);
        at = h.absoluteVec(new Vec3(6.5, 7.57, 12.5));
        k.moveTo(at.x, at.y, at.z);
        GearScoreTests.near(h, 1.3, SafePush.onTop(k, push).x, 1e-9, "on honey: it brakes before the edge");
        AttributeInstance soulSpeed = k.getAttribute(Attributes.MOVEMENT_EFFICIENCY);
        soulSpeed.setBaseValue(1);
        GearScoreTests.near(h, 0.4 + 0.75 * 0.9, SafePush.onTop(k, push).x, 1e-9, "with Soul Speed's movement efficiency: no brake, so less of the push");
        soulSpeed.setBaseValue(0);
        strip(h, 0, 12, 12, Blocks.STONE);
        at = h.absoluteVec(new Vec3(2.7, 7.57, 12.5));
        k.moveTo(at.x, at.y, at.z);
        GearScoreTests.near(h, 1.3, SafePush.onTop(k, push).x, 1e-9, "10.3 blocks from the edge: the whole push");
        k.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200));
        GearScoreTests.near(h, 0.4 + 0.75 * 0.9, SafePush.onTop(k, push).x, 1e-9, "with Slow Falling: it would land before the edge and slide over it");
        k.removeEffect(MobEffects.SLOW_FALLING);
        strip(h, 8, 12, 12, Blocks.AIR);
        for (int x = 8; x <= 9; x++) h.setBlock(new BlockPos(x, 5, 12), Blocks.STONE);
        at = h.absoluteVec(new Vec3(1.8, 7.57, 12.5));
        k.moveTo(at.x, at.y, at.z);
        GearScoreTests.near(h, 1.3, SafePush.onTop(k, push).x, 1e-9, "a step down 2 blocks before the edge: it slides down it and comes to rest on the lower ground");
        at = h.absoluteVec(new Vec3(2.6, 7.57, 12.5));
        k.moveTo(at.x, at.y, at.z);
        GearScoreTests.near(h, 0.4 + 0.75 * 0.9, SafePush.onTop(k, push).x, 1e-9, "a little nearer: it would fly off the step, over the lower ground");
        for (int x = 8; x <= 9; x++) h.setBlock(new BlockPos(x, 5, 12), Blocks.AIR);
    }

    /**
     * Sprint hits with the Tide splitters on a player: the second knockback, which halves the first, carries the whole push,
     * so a copy adds its 0.3 to the plain sprint hit's speed; 5.5 blocks from an edge, where the plain velocity still lands
     * safe and no share of the push does, the plain one to the bit; and a Tide hit without a knockback (the target's hurt cooldown)
     * leaves nothing to another attacker's in the same tick.
     */
    private static void tideSprints(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(7, 2, 1.5)), b = Bosses2Tests.survivalPlayer(h, new Vec3(12, 2, 1.5));
        ServerPlayer struck = Bosses2Tests.survivalPlayer(h, new Vec3(9.5, 2, 1.5));
        try {
            Vec3 free = new Vec3(7.5, 2, 1.5), edge = new Vec3(4.5, 7, 2.5);
            ItemStack one = sword("tide_titan"), three = sword("tide_titan", "tide_titan", "tide_titan");
            Vec3 plain = sprinted(h, a, struck, free, plainSword());
            GearScoreTests.near(h, 0.4 / 2 + 0.5, plain.x, 1e-3, "a plain sprint hit: two knockbacks, the second halves the first");
            GearScoreTests.near(h, plain.x + 0.3, sprinted(h, a, struck, free, one).x, 1e-3, "one copy: 0.3 more, on a sprint hit too");
            GearScoreTests.near(h, plain.x + 0.9, sprinted(h, a, struck, free, three).x, 1e-3, "three copies: 0.9 more");
            CoreTests.eq(h, sprinted(h, a, struck, edge, plainSword()), sprinted(h, a, struck, edge, three),
                    "5.5 blocks from an edge: the velocity the swing ends with is judged, and is the plain one");
            ready(h, struck, free);
            struck.hurt(h.getLevel().damageSources().generic(), 1);
            struck.setDeltaMovement(Vec3.ZERO);
            struck.hurtMarked = false; // no packet of that hurt: the server's velocity stays what the swings make it
            swing(h, a, struck, -1.5, three, false);
            CoreTests.eq(h, Vec3.ZERO, struck.getDeltaMovement(), "a hit inside the hurt cooldown brings no knockback");
            b.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(30);
            swing(h, b, struck, 1.5, plainSword(), true);
            GearScoreTests.near(h, -0.5, struck.getDeltaMovement().x, 1e-3, "another attacker's knockback in the same tick is its own");
        } finally {
            CoreTests.removePlayers(h, a, b, struck);
        }
    }

    /**
     * Storm Titan (decisions F, B.5; spec §4.3; the coordinator's ruling on the double death): a hit calls a bolt at 10 % a
     * copy, from the attacker's random (10000 rolls: about 10 % for one copy, 30 % for three); with the roll forced
     * (alwaysStorm, the showcase's switch) the bolt strikes the tick after the hit, never inside it, for 2 damage as a side
     * hit (its last hurt as the hit left it) with its look, a bolt; a boss is struck too. A target the main hit kills dies
     * once (no bolt on the dead), and one the bolt kills dies once too: exactly one LivingDeathEvent each (inside the hit,
     * the bolt's kill would fire a second, as vanilla's hurt dies again after the hit). A bolt on a player sends no motion
     * packet: the hit's knockback is the only one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void stormWeaponCallsABolt(GameTestHelper h) {
        RandomSource random = RandomSource.create(41);
        int one = 0, three = 0;
        for (int i = 0; i < 10_000; i++) if (WeaponPowers.storms(random, 1)) one++;
        for (int i = 0; i < 10_000; i++) if (WeaponPowers.storms(random, 3)) three++;
        h.assertTrue(one >= 900 && one <= 1100, "one copy: about 10 % of 10000 rolls: " + one);
        h.assertTrue(three >= 2850 && three <= 3150, "three copies: about 30 %: " + three);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer by = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 1, 1.5)), struck = Bosses2Tests.survivalPlayer(h, new Vec3(4, 1, 1.5));
        Husk husk = bare(husk(h, 6, 4)), killed = bare(husk(h, 6, 7)), bolted = bare(husk(h, 3, 7));
        SentinelConstruct boss = boss(h, 11, 11);
        int[] deaths = {0, 0};
        boolean pvp = h.getLevel().getServer().isPvpAllowed();
        Consumer<LivingDeathEvent> count = e -> {
            if (e.getEntity() == killed) deaths[0]++;
            if (e.getEntity() == bolted) deaths[1]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, count);
        TrialTestKit.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(count);
            WeaponPowers.alwaysStorm = false;
            for (Husk k : List.of(husk, killed, bolted)) k.discard();
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, by, struck);
            h.getLevel().getServer().setPvpAllowed(pvp);
        });
        h.getLevel().getServer().setPvpAllowed(true); // the bolt a tick after the swing needs it too
        float[] seen = new float[2];
        int[] fx = new int[1];
        BuildTestKit.hold(p, sword("storm_titan", "storm_titan"));
        WeaponPowers.alwaysStorm = true;
        fx[0] = PlayerFx.sentBy(p).size();
        float before = husk.getHealth();
        BuildTestKit.meleeHit(p, husk, 4);
        seen[0] = husk.getHealth();
        GearScoreTests.near(h, before - 4, seen[0], 1e-4, "this tick: the hit alone");
        CoreTests.eq(h, fx[0], PlayerFx.sentBy(p).size(), "no bolt inside the hit");
        BuildTestKit.meleeHit(p, boss, 2);
        seen[1] = boss.getHealth();
        killed.setHealth(3);
        BuildTestKit.meleeHit(p, killed, 4);
        h.assertFalse(killed.isAlive(), "the main hit kills one husk");
        bolted.setHealth(5);
        BuildTestKit.meleeHit(p, bolted, 4);
        GearScoreTests.near(h, 1, bolted.getHealth(), 1e-4, "and leaves another at 1, for the bolt");
        duel(h, by, struck, new Vec3(4, 1, 1.5), sword("storm_titan"));
        List<Vec3> knocked = motions(struck);
        CoreTests.eq(h, 1, knocked.size(), "a player struck: the hit's knockback, one motion packet");
        float left = struck.getHealth();
        h.runAfterDelay(3, () -> { // the bolt at 1, a packet it marked sent at 2 and flushed to the channel by 3
            h.assertTrue(struck.getHealth() < left, "the bolt strikes the player");
            CoreTests.eq(h, knocked, motions(struck), "and sends no motion of its own");
            CoreTests.eq(h, 1, deaths[0], "the main hit's kill: exactly one death event");
            CoreTests.eq(h, 1, deaths[1], "the bolt's kill: exactly one death event");
            GearScoreTests.near(h, seen[0] - PowerValues.STORM_DAMAGE, husk.getHealth(), 1e-4, "the next tick: the bolt's 2 damage, a side hit");
            GearScoreTests.near(h, 4, husk.lastHurt, 1e-6, "its last hurt as the hit left it");
            h.assertTrue(PlayerFx.sentBy(p).stream().skip(fx[0]).filter(s -> s.spec().kind() == Fx2.Kind.BOLT
                    && s.spec().color() == WeaponPowers.STORM_COLOR).count() == 3, "its look: a bolt on each living target (the husk, the boss, the last husk)");
            h.assertTrue(boss.getHealth() < seen[1], "a boss is struck too (through its hurt and its cap)");
            h.assertFalse(bolted.isAlive(), "the bolt killed the husk it found at 1");
            h.succeed();
        });
    }

    /** Magma Titan (decisions F, B.5; spec §4.3): a hit burns its target for 3 s a copy (two: 6 s), a boss too; a longer burn is kept. */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void magmaWeaponSetsTargetsOnFire(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4), burning = husk(h, 6, 7);
        SentinelConstruct boss = boss(h, 11, 11);
        try {
            BuildTestKit.hold(p, sword("magma_titan", "magma_titan"));
            BuildTestKit.meleeHit(p, husk, 1);
            CoreTests.eq(h, 2 * PowerValues.MAGMA_WEAPON_SECONDS * 20, husk.getRemainingFireTicks(), "two copies: 6 s of fire");
            burning.setRemainingFireTicks(300);
            BuildTestKit.meleeHit(p, burning, 1);
            CoreTests.eq(h, 300, burning.getRemainingFireTicks(), "a longer burn is kept");
            BuildTestKit.meleeHit(p, boss, 1);
            CoreTests.eq(h, 2 * PowerValues.MAGMA_WEAPON_SECONDS * 20, boss.getRemainingFireTicks(), "fire reaches a boss");
        } finally {
            husk.discard();
            burning.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Sentinel Construct (decisions F, B.5, B.14): 5 % armour pierce a copy (three: armour 20 takes 15 % less of a hit than
     * against the same sword without splitters); against a boss it is +15 % damage inside the sum, on anything else none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void sentinelWeaponPiercesArmor(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        Husk a = armored(husk(h, 6, 4)), b = armored(husk(h, 6, 10));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            BuildTestKit.hold(p, sword("sentinel_construct", "sentinel_construct", "sentinel_construct"));
            BuildTestKit.hold(q, plainSword());
            BuildTestKit.meleeHit(p, a, 10);
            BuildTestKit.meleeHit(q, b, 10);
            float keptP = 10 - (20 - a.getHealth()), keptQ = 10 - (20 - b.getHealth());
            GearScoreTests.near(h, 1 - 3 * PowerValues.SENTINEL_PIERCE, keptP / keptQ, 1e-4, "three copies: the armour takes 15 % less");
            DamageSource src = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, 3 * PowerValues.SENTINEL_PIERCE, Build.percent(p, boss, src), 1e-6, "on a boss: +15 % damage instead (B.14)");
            GearScoreTests.near(h, 0, Build.percent(p, a, src), 1e-9, "on a husk no percentage: the pierce alone");
        } finally {
            boss.discard();
            a.discard();
            b.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Ender Colossus (decisions F, B.4, B.5): +0.5 attack reach a copy as the main hand's item modifier, one for
     * all its copies (an item-kind id), three: +1.5, one taken out: +1; nothing from the off hand; on armour its splitter is the dodge and no reach. Ten
     * weapon powers have hooks; the Colossus's is the table's modifier.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void colossusWeaponAddsReach(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            double base = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
            ItemStack sword = sword("ender_colossus", "ender_colossus", "ender_colossus");
            BuildTestKit.hold(p, sword);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base + 3 * PowerValues.COLOSSUS_REACH, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "three copies: +1.5");
            List<ResourceLocation> ids = new ArrayList<>();
            double[] sum = {0};
            sword.forEachModifier(EquipmentSlot.MAINHAND, (attribute, m) -> {
                if (!m.id().getPath().contains("ender_colossus")) return;
                ids.add(m.id());
                sum[0] += m.amount();
            });
            CoreTests.eq(h, List.of(Build.modifierId("ender_colossus_weapon_reach")), ids, "one item modifier for the three copies");
            GearScoreTests.near(h, 3 * PowerValues.COLOSSUS_REACH, sum[0], 1e-9, "with their sum");
            h.assertTrue(ids.stream().noneMatch(Build::isPlayerModifier), "an item-kind id");
            Sockets.remove(sword, 1);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base + 2 * PowerValues.COLOSSUS_REACH, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9,
                    "one taken out: the same modifier with the two left");
            p.getInventory().setItem(0, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.OFFHAND, sword);
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "in the off hand: no reach");
            p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            BuildTestKit.wear(p, BuildTestKit.sockets(BuildTestKit.at(Empire.HELMET.get(), 5), "ender_colossus", "ender_colossus", "ender_colossus"));
            BuildTestKit.apply(p);
            GearScoreTests.near(h, base, p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), 1e-9, "on armour: the dodge, no reach");
            CoreTests.eq(h, 3, Build.of(p).copies(PowerId.ENDER_COLOSSUS_ARMOR), "the armour power");
            CoreTests.eq(h, 0, Build.of(p).copies(PowerId.ENDER_COLOSSUS_WEAPON), "not the weapon power");
            Set<PowerId> hooked = EnumSet.noneOf(PowerId.class);
            for (PowerId id : PowerId.of(PowerId.Side.WEAPON)) if (Parts.hasBehaviour(id)) hooked.add(id);
            Set<PowerId> all = EnumSet.copyOf(PowerId.of(PowerId.Side.WEAPON));
            all.remove(PowerId.ENDER_COLOSSUS_WEAPON);
            CoreTests.eq(h, all, hooked, "every weapon power but the Colossus's has hooks");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Astral Seraph (decisions F, B.5): +10 % a copy against a flying monster (two: +20 %): a FlyingMob (Phantom, Ghast), a
     * Vex, a Blaze, one a FlyingMoveControl moves (the storm wisps), one without gravity (the shield drones), a flying boss
     * (the Wither, the Astral Seraph); none against a husk, a bat or a parrot (no monsters), or the First Ascendant on the
     * ground; end to end on a vex, x1.20.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void seraphWeaponHitsFliersHarder(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        var level = h.getLevel();
        List<LivingEntity> fliers = List.of(EntityType.PHANTOM.create(level), EntityType.GHAST.create(level), EntityType.VEX.create(level),
                EntityType.BLAZE.create(level), Titans.STORM_WISP.get().create(level), Empire.SHIELD_DRONE.get().create(level),
                EntityType.WITHER.create(level), Stars.SERAPH.get().create(level));
        List<LivingEntity> grounded = List.of(EntityType.HUSK.create(level), EntityType.BAT.create(level), EntityType.PARROT.create(level),
                Ascendant.FIRST_ASCENDANT.get().create(level));
        Vex a = still(h.spawn(EntityType.VEX, new BlockPos(6, 2, 4))), b = still(h.spawn(EntityType.VEX, new BlockPos(6, 2, 10)));
        try {
            BuildTestKit.hold(p, sword("astral_seraph", "astral_seraph"));
            BuildTestKit.hold(q, plainSword());
            DamageSource src = p.damageSources().playerAttack(p);
            for (LivingEntity f : fliers) {
                h.assertTrue(WeaponPowers.flying(f), "a flier: " + f.getType());
                GearScoreTests.near(h, 2 * PowerValues.SERAPH_FLYING, Build.percent(p, f, src), 1e-6, "+20 % on " + f.getType());
                if (f instanceof CelestialBoss boss) h.assertTrue(boss.flies(), "a flying boss says so itself: " + f.getType());
            }
            for (LivingEntity g : grounded) {
                h.assertFalse(WeaponPowers.flying(g), "no flying monster: " + g.getType());
                GearScoreTests.near(h, 0, Build.percent(p, g, src), 1e-9, "nothing on " + g.getType());
            }
            float va = a.getHealth(), vb = b.getHealth();
            BuildTestKit.meleeHit(p, a, 5);
            BuildTestKit.meleeHit(q, b, 5);
            GearScoreTests.near(h, 1 + 2 * PowerValues.SERAPH_FLYING, (va - a.getHealth()) / (vb - b.getHealth()), 1e-4, "end to end: x1.20");
        } finally {
            for (LivingEntity e : fliers) e.discard();
            for (LivingEntity e : grounded) e.discard();
            a.discard();
            b.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Nebula Leviathan (decisions F, B.5, B.12, ruling B.21): a hit blinds its target for 1 s a copy (two: 2 s) as the
     * Supernova does (Blindness, its target dropped, no new one taken while it lasts); never a boss. The same target at most
     * once every 5 s, whoever hits it, counted from the last blind it gave: a hit in between leaves the blind as it is, and
     * when it ends the monster takes its target again. A Supernova in between blinds all the same. A shorter blind never
     * cuts a longer one that holds (StellarAbilities.blindFor).
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS, timeoutTicks = 200)
    public static void nebulaWeaponBlindsButNoBoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5)), q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 6.5));
        Husk husk = tough(husk(h, 6, 4)), held = husk(h, 1, 13);
        SentinelConstruct boss = boss(h, 11, 11);
        TrialTestKit.afterTest(h, () -> {
            husk.discard();
            held.discard();
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, q);
        });
        BuildTestKit.hold(p, sword("nebula_leviathan", "nebula_leviathan"));
        BuildTestKit.hold(q, sword("nebula_leviathan"));
        husk.setTarget(p);
        BuildTestKit.meleeHit(p, husk, 1);
        MobEffectInstance blind = husk.getEffect(MobEffects.BLINDNESS);
        h.assertTrue(blind != null, "the husk hit is blinded");
        int ticks = 2 * PowerValues.NEBULA_BLIND_TICKS;
        CoreTests.eq(h, ticks, blind.getDuration(), "two copies: 2 s");
        h.assertTrue(husk.getTarget() == null, "its target dropped");
        husk.setTarget(p);
        h.assertTrue(husk.getTarget() == null, "no new target while it is blind");
        BuildTestKit.meleeHit(p, boss, 1);
        h.assertFalse(boss.hasEffect(MobEffects.BLINDNESS), "never a boss");
        StellarAbilities.blindFor(p, held, 30);
        StellarAbilities.blindFor(p, held, 5);
        h.runAfterDelay(20, () -> {
            held.setTarget(p);
            h.assertTrue(held.getTarget() == null, "a blind of 5 ticks leaves one of 30 its end");
            for (ServerPlayer x : List.of(p, q)) hitAgain(x, husk);
            h.assertTrue(husk.getEffect(MobEffects.BLINDNESS).getDuration() <= ticks - 19, "hit again 1 s on, by either: the blind is not renewed");
        });
        h.runAfterDelay(ticks + 2, () -> {
            h.assertFalse(husk.hasEffect(MobEffects.BLINDNESS), "2 s on it sees again");
            hitAgain(p, husk);
            h.assertFalse(husk.hasEffect(MobEffects.BLINDNESS), "and the next hit does not blind it");
            husk.setTarget(p);
            CoreTests.eq(h, p, husk.getTarget(), "it takes its target again");
            StellarStageTests.wearStellar(q, 5);
            ArmorSets.onKey(q, 0);
            h.assertTrue(husk.hasEffect(MobEffects.BLINDNESS) && husk.getTarget() == null, "a Supernova in between blinds it all the same");
        });
        h.runAfterDelay(PowerValues.NEBULA_BLIND_EVERY + 2, () -> husk.removeEffect(MobEffects.BLINDNESS)); // the Supernova's own 3 s
        h.runAfterDelay(PowerValues.NEBULA_BLIND_EVERY + 3, () -> {
            hitAgain(p, husk);
            h.assertTrue(husk.hasEffect(MobEffects.BLINDNESS), "5 s after the first blind (a refused hit starts no new gap, nor does the Supernova): blind again");
            CoreTests.eq(h, ticks, husk.getEffect(MobEffects.BLINDNESS).getDuration(), "2 s once more");
            h.succeed();
        });
    }

    /**
     * Sun Herald (decisions F, B.5): +10 % a copy against the undead (`#minecraft:undead`; three: +30 %): a husk, a
     * skeleton, the Wither; none against a vex; end to end on a husk, x1.30.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void sunHeraldWeaponHitsUndeadHarder(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        var level = h.getLevel();
        LivingEntity skeleton = EntityType.SKELETON.create(level), wither = EntityType.WITHER.create(level), vex = EntityType.VEX.create(level);
        Husk a = bare(husk(h, 6, 4)), b = bare(husk(h, 6, 10));
        try {
            BuildTestKit.hold(p, sword("sun_herald", "sun_herald", "sun_herald"));
            BuildTestKit.hold(q, plainSword());
            DamageSource src = p.damageSources().playerAttack(p);
            for (LivingEntity u : List.of(a, skeleton, wither)) {
                h.assertTrue(WeaponPowers.undead(u), "undead: " + u.getType());
                GearScoreTests.near(h, 3 * PowerValues.HERALD_UNDEAD, Build.percent(p, u, src), 1e-6, "+30 % on " + u.getType());
            }
            h.assertFalse(WeaponPowers.undead(vex), "a vex is no undead");
            GearScoreTests.near(h, 0, Build.percent(p, vex, src), 1e-9, "nothing on a vex");
            BuildTestKit.meleeHit(p, a, 5);
            BuildTestKit.meleeHit(q, b, 5);
            GearScoreTests.near(h, 1 + 3 * PowerValues.HERALD_UNDEAD, (20 - a.getHealth()) / (20 - b.getHealth()), 1e-4, "end to end: x1.30");
        } finally {
            skeleton.discard();
            wither.discard();
            vex.discard();
            a.discard();
            b.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /** Void Sovereign (decisions F, B.5, G.2): 2 % lifesteal a copy (three: 6 % of a husk's lost health); magic heals nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void voidWeaponStealsLife(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = bare(husk(h, 6, 4)), other = bare(husk(h, 6, 7));
        try {
            BuildTestKit.hold(p, sword("void_sovereign", "void_sovereign", "void_sovereign"));
            p.setHealth(10);
            BuildTestKit.meleeHit(p, husk, 10);
            GearScoreTests.near(h, 10, 20 - husk.getHealth(), 1e-4, "the husk lost 10");
            GearScoreTests.near(h, 10 + 3 * PowerValues.VOID_LIFESTEAL * 10, p.getHealth(), 1e-4, "three copies heal 6 % of it");
            p.setHealth(10);
            other.hurt(p.damageSources().indirectMagic(p, p), 5);
            GearScoreTests.near(h, 10, p.getHealth(), 1e-6, "magic is no melee hit: no lifesteal");
        } finally {
            husk.discard();
            other.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** First Ascendant (decisions F, B.5): +5 % damage a copy (three: x1.15 end to end on a husk; +15 % in a boss's sum). */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void firstAscendantWeaponAddsDamage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        Husk a = bare(husk(h, 6, 4)), b = bare(husk(h, 6, 10));
        SentinelConstruct boss = Empire.SENTINEL.get().create(h.getLevel());
        try {
            BuildTestKit.hold(p, sword("first_ascendant", "first_ascendant", "first_ascendant"));
            BuildTestKit.hold(q, plainSword());
            BuildTestKit.meleeHit(p, a, 4);
            BuildTestKit.meleeHit(q, b, 4);
            GearScoreTests.near(h, 1 + 3 * PowerValues.ASCENDANT_DAMAGE, (20 - a.getHealth()) / (20 - b.getHealth()), 1e-4, "three copies: x1.15");
            GearScoreTests.near(h, 3 * PowerValues.ASCENDANT_DAMAGE, Build.percent(p, boss, p.damageSources().playerAttack(p)), 1e-6, "+15 % in a boss's sum");
        } finally {
            boss.discard();
            a.discard();
            b.discard();
            CoreTests.removePlayers(h, p, q);
        }
        h.succeed();
    }

    /**
     * Spec §3.3, decision G.1: a build's percentages add up, at most +30 % against a boss: Edge (5), Titan Heart (10, the
     * wearer above 80 %), Weak Spot (10, the target under 30 %), Execution (a boss under 25 %: 10) and three First Ascendant
     * weapon splitters (15) are +50 %, so x1.30, none of it in bossHit (as the same sword without them), measured as the health
     * a Sentinel without armour loses from the same 10-point hit with and without the build, at most 8 % with it too; a
     * tagged boss (the Wither) x1.30 too, and a First Ascendant realm seal loses x1.30 of a perk-free player's hit; a husk under 25 % takes it all with Execution's 20 %: x1.60, end to end.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAPS)
    public static void aBuildAddsAtMostThirtyPercentOnABoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        SentinelConstruct boss = boss(h, 11, 11);
        WitherBoss wither = EntityType.WITHER.create(h.getLevel());
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel()); // no knight; never added to the level
        Husk husk = tough(husk(h, 7, 4)), plain = tough(husk(h, 7, 10));
        try {
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.HELMET.get(), 4, PerkId.WEAK_SPOT), BuildTestKit.piece(Empire.CHESTPLATE.get(), 5, PerkId.TITAN_HEART));
            BuildTestKit.hold(p, BuildTestKit.sockets(BuildTestKit.piece(imperialSword(), 5, PerkId.EDGE, PerkId.EXECUTION),
                    "first_ascendant", "first_ascendant", "first_ascendant"));
            BuildTestKit.hold(q, plainSword());
            for (LivingEntity t : List.of(boss, wither, husk, plain)) t.setHealth(t.getMaxHealth() * 0.2f);
            DamageSource ps = p.damageSources().playerAttack(p), qs = q.damageSources().playerAttack(q);
            // Measured on the boss: no armour (the hit's loss is then linear in it), one hit each, far below the 8 % cap.
            boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
            boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
            float b0 = boss.getHealth();
            BuildTestKit.meleeHit(q, boss, 10);
            float lostQ = b0 - boss.getHealth();
            boss.invulnerableTime = 0;
            float b1 = boss.getHealth();
            BuildTestKit.meleeHit(p, boss, 10);
            float lostP = b1 - boss.getHealth();
            h.assertTrue(lostQ > 0 && lostP < boss.getMaxHealth() * 0.08f, "two hits below the 8 % cap: " + lostQ + ", " + lostP);
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, lostP / lostQ, 1e-3, "measured: the boss loses x1.30 of the same hit without the build");
            boss.invulnerableTime = 0;
            float onBoss = PerkValues.EDGE + PerkValues.TITAN_HEART + PerkValues.WEAK_SPOT + PerkValues.EXECUTION_BOSS + 3 * PowerValues.ASCENDANT_DAMAGE;
            GearScoreTests.near(h, onBoss, Build.percent(p, boss, ps), 1e-5, "the build's sum on a boss: +50 %");
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, Build.bossFactor(boss, ps), 1e-5, "capped: x1.30");
            GearScoreTests.near(h, BossCounters.bossHit(boss, qs), BossCounters.bossHit(boss, ps), 1e-9,
                    "not in bossHit: the same as with the same sword without the build");
            float before = boss.getHealth();
            boss.hurt(ps, 100_000);
            h.assertTrue(before - boss.getHealth() <= boss.getMaxHealth() * 0.08f + 1e-2, "and at most 8 %: " + (before - boss.getHealth()));
            h.assertTrue(AbilityTargets.boss(wither), "the Wither is a boss");
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, Build.bossFactor(wither, ps), 1e-5, "a tagged boss: x1.30 as well");
            float[] sealLost = new float[2];
            for (int i = 0; i < 2; i++) {
                seal.setHealth(seal.getMaxHealth() * 0.2f);
                seal.invulnerableTime = 0;
                float s0 = seal.getHealth();
                BuildTestKit.meleeHit(i == 0 ? p : q, seal, 3);
                sealLost[i] = s0 - seal.getHealth();
            }
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, sealLost[0] / sealLost[1], 1e-4, "a realm seal: x1.30 of the same hit without the build");
            float onHusk = PerkValues.EDGE + PerkValues.TITAN_HEART + PerkValues.WEAK_SPOT + PerkValues.EXECUTION + 3 * PowerValues.ASCENDANT_DAMAGE;
            GearScoreTests.near(h, onHusk, Build.percent(p, husk, ps), 1e-5, "on a husk: +60 % (Execution's 20 %)");
            float ha = husk.getHealth(), hb = plain.getHealth();
            BuildTestKit.meleeHit(p, husk, 5);
            BuildTestKit.meleeHit(q, plain, 5);
            GearScoreTests.near(h, 1 + onHusk, (ha - husk.getHealth()) / (hb - plain.getHealth()), 1e-4, "end to end: x1.60, no cap");
        } finally {
            wither.discard();
            seal.discard();
            husk.discard();
            plain.discard();
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, q);
        }
        h.succeed();
    }

    /**
     * Spec §3.3, decision G.2: lifesteal adds up, at most 5 % of the damage dealt to a boss: the Lifesteal perk (3 %) and
     * three Void Sovereign weapon splitters (6 %) heal 9 % of a husk's lost health and 5 % of a boss's; the Void sword's
     * own heal stays apart, outside the cap (with the perk alone: its 5 % at stage I beside the perk's 3 %).
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAPS)
    public static void lifestealHealsAtMostFivePercentOfABossesDamage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        SentinelConstruct boss = boss(h, 11, 11);
        Husk husk = tough(husk(h, 7, 4));
        try {
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.LIFESTEAL));
            BuildTestKit.hold(p, sword("void_sovereign", "void_sovereign", "void_sovereign"));
            float sum = PerkValues.LIFESTEAL + 3 * PowerValues.VOID_LIFESTEAL;
            p.setHealth(10);
            float before = husk.getHealth();
            BuildTestKit.meleeHit(p, husk, 10);
            GearScoreTests.near(h, 10 + sum * (before - husk.getHealth()), p.getHealth(), 1e-3, "on a husk: all 9 %");
            p.setHealth(10);
            before = boss.getHealth();
            BuildTestKit.meleeHit(p, boss, 10);
            float lost = before - boss.getHealth();
            h.assertTrue(lost > 0, "the boss lost health");
            GearScoreTests.near(h, 10 + Build.BOSS_LIFESTEAL_CAP * lost, p.getHealth(), 1e-3, "on a boss: 5 % of what it lost");
            BuildTestKit.hold(p, new ItemStack(Weapons.get(SetId.VOID, WeaponKind.SWORD).get()));
            p.setHealth(10);
            boss.invulnerableTime = 0;
            before = boss.getHealth();
            BuildTestKit.meleeHit(p, boss, 10);
            lost = before - boss.getHealth();
            GearScoreTests.near(h, 10 + (WeaponAbilities.voidHeal(1) + PerkValues.LIFESTEAL) * lost, p.getHealth(), 1e-3,
                    "the Void sword's own 5 % beside the perk's 3 %, outside the cap");
        } finally {
            husk.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Ruling B.30: a build meets the damage cap on another player as on a boss. Real swings, PvP on, at a player in netherite
     * with Protection IV who has 24 of 100 health left: the build of {@link #aBuildAddsAtMostThirtyPercentOnABoss} is +60 %
     * there (Execution at its 20 %: a player is no boss), and the player loses what 1.30 times the swing costs through that
     * armour, no more. A build under the cap counts in full, and a husk still takes the whole sum of the same swing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAPS)
    public static void aBuildAddsAtMostThirtyPercentOnAPlayer(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 10.5));
        ServerPlayer struck = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        Husk husk = tough(husk(h, 7, 11)), plain = tough(husk(h, 11, 11));
        Vec3 at = new Vec3(10.5, 1, 4.5);
        float left = 24;
        try {
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.HELMET.get(), 4, PerkId.WEAK_SPOT), BuildTestKit.piece(Empire.CHESTPLATE.get(), 5, PerkId.TITAN_HEART));
            ItemStack over = BuildTestKit.sockets(BuildTestKit.piece(imperialSword(), 5, PerkId.EDGE, PerkId.EXECUTION),
                    "first_ascendant", "first_ascendant", "first_ascendant");
            float sum = PerkValues.EDGE + PerkValues.TITAN_HEART + PerkValues.WEAK_SPOT + PerkValues.EXECUTION + 3 * PowerValues.ASCENDANT_DAMAGE;
            inNetherite(h, struck);
            float with = swingTakes(h, p, struck, at, left, over);
            GearScoreTests.near(h, sum, Build.percent(p, struck, p.damageSources().playerAttack(p)), 1e-5, "the build's sum on a player: +60 %");
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, Build.bossFactor(struck, p.damageSources().playerAttack(p)), 1e-5, "whoever asks for the hit's factor reads x1.30");
            float raw = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            for (LivingEntity t : List.of(husk, plain)) {
                t.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300); // outlives the swing
                t.setHealth(72);
            }
            swing(h, p, husk, -1.5, over, false);
            swing(h, q, plain, -1.5, plainSword(), false);
            GearScoreTests.near(h, 1 + sum, (72 - husk.getHealth()) / (72 - plain.getHealth()), 1e-3, "a husk takes the same swing's whole +60 %");
            float without = hurtTakes(h, q, struck, at, left, raw), atCap = hurtTakes(h, q, struck, at, left, raw * (1 + Build.BOSS_PERCENT_CAP));
            GearScoreTests.near(h, without, swingTakes(h, q, struck, at, left, plainSword()), 1e-3, "a swing without the build takes what the same bare hit takes");
            h.assertTrue(without > 0 && atCap > without + 0.5f, "that armour lets both through: " + without + ", " + atCap);
            GearScoreTests.near(h, atCap, with, 1e-3, "a player in netherite loses what x1.30 of the swing costs (without the build " + without + ")");
            float under = 3 * PowerValues.ASCENDANT_DAMAGE;
            GearScoreTests.near(h, hurtTakes(h, q, struck, at, 100, raw * (1 + under)),
                    swingTakes(h, q, struck, at, 100, sword("first_ascendant", "first_ascendant", "first_ascendant")), 1e-3, "a build of +15 % counts in full");
        } finally {
            husk.discard();
            plain.discard();
            CoreTests.removePlayers(h, p, q, struck);
        }
        h.succeed();
    }

    /**
     * Ruling B.30, the other number: lifesteal heals at most 5 % of what a player loses too. The Lifesteal perk (3 %) and three
     * Void Sovereign weapon splitters (6 %) on a real swing at a player in netherite with Protection IV: 5 % of the health it
     * took; the perk alone heals its 3 %; a husk still gives all 9 %.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAPS)
    public static void lifestealHealsAtMostFivePercentOfAPlayersDamage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer struck = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        Husk husk = tough(husk(h, 7, 11));
        Vec3 at = new Vec3(10.5, 1, 4.5);
        try {
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.CHESTPLATE.get(), 3, PerkId.LIFESTEAL));
            p.getFoodData().setFoodLevel(10); // the swing's charge ticks it: no healing from food
            inNetherite(h, struck);
            float sum = PerkValues.LIFESTEAL + 3 * PowerValues.VOID_LIFESTEAL;
            ItemStack three = sword("void_sovereign", "void_sovereign", "void_sovereign");
            p.setHealth(10);
            float took = swingTakes(h, p, struck, at, 100, three);
            h.assertTrue(took > 1, "the swing takes health: " + took);
            GearScoreTests.near(h, 10 + Build.BOSS_LIFESTEAL_CAP * took, p.getHealth(), 1e-3, "from a player: 5 % of what it lost, not 9 %");
            p.setHealth(10);
            took = swingTakes(h, p, struck, at, 100, plainSword());
            GearScoreTests.near(h, 10 + PerkValues.LIFESTEAL * took, p.getHealth(), 1e-3, "the perk alone: its 3 %");
            p.setHealth(10);
            swing(h, p, husk, -1.5, three, false);
            GearScoreTests.near(h, 10 + sum * (100 - husk.getHealth()), p.getHealth(), 1e-3, "from a husk: all 9 %");
        } finally {
            husk.discard();
            CoreTests.removePlayers(h, p, struck);
        }
        h.succeed();
    }

    /**
     * Ruling B.30's limit: a player meets the two caps and is no boss otherwise. Frost, Tide and Nebula splitters slow, push and
     * blind a player, Concussion slows it; Cleaver and three Sentinel splitters stay a share of the armour's reduction (25 % of
     * netherite's, before Protection IV) and add nothing to the sum.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CAPS)
    public static void aPlayerIsNoBossBeyondTheCaps(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer struck = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        Vec3 at = new Vec3(6.5, 1, 4.5);
        Item axe = Weapons.get(SetId.IMPERIAL, WeaponKind.BATTLEAXE).get();
        try {
            DamageSource src = p.damageSources().playerAttack(p);
            h.assertFalse(Build.hitOf(p, struck, src).boss(), "a hit on a player is no hit on a boss");
            duel(h, p, struck, at, sword("frost_titan", "tide_titan", "nebula_leviathan"));
            h.assertTrue(struck.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Frost slows a player");
            h.assertTrue(struck.hasEffect(MobEffects.BLINDNESS), "Nebula blinds it");
            GearScoreTests.near(h, 0.4 + PowerValues.TIDE_PUSH, motions(struck).get(0).x, 1e-3, "Tide pushes it: 0.3 more in the knockback");
            struck.removeAllEffects();
            duel(h, p, struck, at, BuildTestKit.piece(axe, 3, PerkId.CONCUSSION));
            h.assertTrue(struck.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Concussion slows it");
            struck.removeAllEffects();
            inNetherite(h, struck);
            float took = swingTakes(h, p, struck, at, 100,
                    BuildTestKit.sockets(BuildTestKit.piece(axe, 5, PerkId.CLEAVER), "sentinel_construct", "sentinel_construct", "sentinel_construct"));
            GearScoreTests.near(h, 0, Build.percent(p, struck, src), 1e-9, "a pierce adds nothing to the sum on a player");
            float raw = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
            float past = CombatRules.getDamageAfterAbsorb(struck, raw, src, struck.getArmorValue(), (float) struck.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
            float keep = 1 - PerkValues.CLEAVER - 3 * PowerValues.SENTINEL_PIERCE;
            GearScoreTests.near(h, (raw - (raw - past) * keep) * (1 - 16 / 25f), took, 1e-2, "it takes a quarter off the armour's reduction");
        } finally {
            CoreTests.removePlayers(h, p, struck);
        }
        h.succeed();
    }

    // ---- helpers

    /** Full netherite, each piece with Protection IV, applied. */
    private static void inNetherite(GameTestHelper h, ServerPlayer p) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            BuildTestKit.wear(p, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_" + piece, Enchantments.PROTECTION, 4));
        }
        BuildTestKit.apply(p);
    }

    /** What a real, fully charged swing of {@code by} with {@code weapon} takes of another player with {@code health} of 100 left. */
    private static float swingTakes(GameTestHelper h, ServerPlayer by, ServerPlayer struck, Vec3 at, float health, ItemStack weapon) {
        ready(h, struck, at);
        struck.setHealth(health);
        swing(h, by, struck, -1.5, weapon, false);
        return health - struck.getHealth();
    }

    /** What a bare melee hit of {@code amount} takes there, {@code by} without a build. */
    private static float hurtTakes(GameTestHelper h, ServerPlayer by, ServerPlayer struck, Vec3 at, float health, float amount) {
        ready(h, struck, at);
        struck.setHealth(health);
        BuildTestKit.hold(by, plainSword());
        pvp(h, () -> BuildTestKit.meleeHit(by, struck, amount));
        return health - struck.getHealth();
    }

    /** The held weapon's hit again, the target's hurt cooldown over. */
    private static void hitAgain(ServerPlayer p, LivingEntity target) {
        target.invulnerableTime = 0;
        BuildTestKit.meleeHit(p, target, 1);
    }

    /**
     * A real, fully charged swing of {@code by} with {@code weapon}, from the west, at another player who stands at
     * {@code at} (relative) and has 100 health, PvP on for it. What the struck player was sent before is dropped, so
     * {@link #motions} has this swing's packets alone.
     */
    private static void duel(GameTestHelper h, ServerPlayer by, ServerPlayer struck, Vec3 at, ItemStack weapon) {
        ready(h, struck, at);
        swing(h, by, struck, -1.5, weapon, false);
        h.assertTrue(struck.getHealth() < 100, "the swing lands");
    }

    /** {@link #duel} with a sprint hit; returns the one motion the struck player was sent. */
    private static Vec3 sprinted(GameTestHelper h, ServerPlayer by, ServerPlayer struck, Vec3 at, ItemStack weapon) {
        ready(h, struck, at);
        swing(h, by, struck, -1.5, weapon, true);
        CoreTests.eq(h, 1, motions(struck).size(), "a sprint hit: one motion packet, " + motions(struck));
        return motions(struck).get(0);
    }

    /** The player to be struck, on the ground at {@code at} (relative) with 100 health, no hurt cooldown and no packet kept. */
    private static void ready(GameTestHelper h, ServerPlayer struck, Vec3 at) {
        Bosses2Tests.hurtable(struck);
        struck.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        struck.setHealth(100);
        struck.invulnerableTime = 0;
        Vec3 to = h.absoluteVec(at);
        struck.moveTo(to.x, to.y, to.z, 0, 0);
        struck.setDeltaMovement(0, -0.0784, 0); // what the server keeps of a player on the ground
        struck.setOnGround(true);
        sentTo(struck).clear();
    }

    /** A real, fully charged swing of {@code by}, {@code dx} blocks beside its target along x, sprinting or not, PvP on for it. */
    private static void swing(GameTestHelper h, ServerPlayer by, LivingEntity struck, double dx, ItemStack weapon, boolean sprint) {
        beside(by, struck, dx); // the charge ticks it: not touching the other, or it would push it
        BuildTestKit.hold(by, weapon);
        BuildTestKit.apply(by);
        BuildTestKit.charge(by);
        beside(by, struck, dx);
        by.setSprinting(sprint);
        pvp(h, () -> by.attack(struck));
    }

    /** Runs a hit with PvP on (the test server has it off). */
    static void pvp(GameTestHelper h, Runnable hit) {
        var server = h.getLevel().getServer();
        boolean pvp = server.isPvpAllowed();
        server.setPvpAllowed(true);
        try {
            hit.run();
        } finally {
            server.setPvpAllowed(pvp);
        }
    }

    private static void beside(ServerPlayer by, LivingEntity struck, double dx) {
        by.moveTo(struck.getX() + dx, struck.getY(), struck.getZ(), dx < 0 ? -90 : 90, 0);
    }

    /** Every packet the player was sent since the last clear. */
    private static Queue<Object> sentTo(ServerPlayer p) {
        return ((EmbeddedChannel) p.connection.getConnection().channel()).outboundMessages();
    }

    /** The motions of itself the player was sent (its connection keeps every packet): what its own game flies on. */
    private static List<Vec3> motions(ServerPlayer p) {
        List<Vec3> out = new ArrayList<>();
        for (Object o : sentTo(p)) {
            if (o instanceof ClientboundSetEntityMotionPacket m && m.getId() == p.getId()) out.add(new Vec3(m.getXa(), m.getYa(), m.getZa()));
        }
        return out;
    }

    /** A husk that stands still (a husk, not a zombie: the sun never burns it). */
    private static Husk husk(GameTestHelper h, int x, int z) {
        Husk k = h.spawn(EntityType.HUSK, new BlockPos(x, 2, z));
        k.setNoAi(true);
        return k;
    }

    /** A husk that wants nothing but moves as a living one does (a NoAi one keeps its velocity and stays where it is). */
    private static Husk walker(GameTestHelper h, int x, int z) {
        return walker(h, EntityType.HUSK, x, z);
    }

    private static <T extends Mob> T walker(GameTestHelper h, EntityType<T> who, int x, int z) {
        T k = h.spawn(who, new BlockPos(x, 2, z));
        k.goalSelector.removeAllGoals(g -> true);
        k.targetSelector.removeAllGoals(g -> true);
        return k;
    }

    /** {@code r}'s weapon hits {@code k}, in the air at {@code at} (relative), from the west: {@code k} flies east. */
    private static void struckInTheAir(GameTestHelper h, ServerPlayer r, Mob k, Vec3 at) {
        Vec3 to = h.absoluteVec(at);
        k.moveTo(to.x, to.y, to.z);
        k.setDeltaMovement(Vec3.ZERO);
        k.setOnGround(false);
        r.moveTo(to.x - 1.5, to.y, to.z, -90, 0);
        BuildTestKit.meleeHit(r, k, 1);
    }

    /** A strip of blocks at the height 6, one wide, from {@code x0} to {@code x1} in the row {@code z}. */
    private static void strip(GameTestHelper h, int x0, int x1, int z, Block block) {
        for (int x = x0; x <= x1; x++) h.setBlock(new BlockPos(x, 6, z), block);
    }

    /** No armour: a hit's damage is what it took. */
    private static Husk bare(Husk k) {
        k.getAttribute(Attributes.ARMOR).setBaseValue(0);
        return k;
    }

    /** Armour 20, no toughness: a 10-point hit keeps 4 after it. */
    private static Husk armored(Husk k) {
        k.getAttribute(Attributes.ARMOR).setBaseValue(20);
        return k;
    }

    /** No armour and 100 health. */
    private static Husk tough(Husk k) {
        bare(k).getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        k.setHealth(100);
        return k;
    }

    private static Vex still(Vex v) {
        v.setNoAi(true);
        return v;
    }

    private static SentinelConstruct boss(GameTestHelper h, int x, int z) {
        SentinelConstruct b = h.spawn(Empire.SENTINEL.get(), new BlockPos(x, 2, z));
        b.setNoAi(true);
        b.skipIntro();
        return b;
    }

    private static Item imperialSword() {
        return Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get();
    }

    /** An Imperial sword at stage V (its only ability, Ender Strike, is on use: nothing on a hit) with these splitters. */
    private static ItemStack sword(String... bosses) {
        return BuildTestKit.sockets(BuildTestKit.at(imperialSword(), 5), bosses);
    }

    /** The same sword without splitters: the reference hit. */
    private static ItemStack plainSword() {
        return BuildTestKit.at(imperialSword(), 5);
    }
}
