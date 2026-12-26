package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.finale.RealmSeal;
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
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The weapon socket powers (spec §3.3, §4.1-§4.3; decisions F, B.4, B.5, B.12, B.14, C.4, G.1, G.2): each from the main
 * hand only, its values times its copies; the damage powers on melee hits, inside +30 % against a boss; the on-hit
 * powers on the main target, never a slow, a blind or a push on a boss; lifesteal at most 5 % of a boss's damage. Husks
 * and vexes, not zombies, wherever a mob's health, fire or speed is read (the test floor lets the sun through).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class WeaponPowerTests {
    private WeaponPowerTests() {}

    static final String POWERS = "c2_weapon_powers";
    /** The two boss caps, end to end: a boss and players of their own (decision L.2). */
    static final String CAPS = "c2_caps";

    /** Frost Titan (decisions F, B.5, B.12): a hit slows its target for 2 s a copy (two: 4 s of Slowness I); never a boss; magic is no hit of the weapon, and a hit the absorption took whole does nothing (every on-hit power). */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void frostWeaponSlowsButNoBoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4), other = husk(h, 6, 7), guarded = husk(h, 3, 7);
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
        } finally {
            husk.discard();
            other.discard();
            guarded.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Tide Titan (decisions F, B.5, B.12): a hit pushes its target 0.3 a copy (two: 0.6), horizontal, away from the
     * attacker, through SafePush, the tick after the hit (inside it, vanilla's knockback would halve it), with a small
     * water wave; a boss gets neither. Measured against the same hit of a sword without splitters (NoAi mobs keep their
     * speed, 0.98 of it a tick).
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void tideWeaponPushesWithAWave(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 4.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 10.5));
        Husk pushed = husk(h, 5, 4), plain = husk(h, 5, 10);
        SentinelConstruct boss = boss(h, 11, 7);
        Runnable cleanUp = () -> {
            pushed.discard();
            plain.discard();
            CoreTests.cleanUp(h, boss, p);
            CoreTests.removePlayers(h, q);
        };
        try {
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
            CoreTests.eq(h, bossFx, PlayerFx.sentBy(p).size(), "no wave on a boss");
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
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Storm Titan (decisions F, B.5; spec §4.3; the coordinator's ruling on the double death): a hit calls a bolt at 10 % a
     * copy, from the attacker's random (10000 rolls: about 10 % for one copy, 30 % for three); with the roll forced
     * (alwaysStorm, the showcase's switch) the bolt strikes the tick after the hit, never inside it, for 2 damage as a side
     * hit (its last hurt as the hit left it) with its look, a bolt; a boss is struck too. A target the main hit kills dies
     * once (no bolt on the dead), and one the bolt kills dies once too: exactly one LivingDeathEvent each (inside the hit,
     * the bolt's kill would fire a second, as vanilla's hurt dies again after the hit).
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
        Husk husk = bare(husk(h, 6, 4)), killed = bare(husk(h, 6, 7)), bolted = bare(husk(h, 3, 7));
        SentinelConstruct boss = boss(h, 11, 11);
        int[] deaths = {0, 0};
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
        });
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
        h.runAfterDelay(2, () -> {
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
     * Nebula Leviathan (decisions F, B.5, B.12): a hit blinds its target for 1 s a copy (two: 2 s) as the Supernova does
     * (Blindness, its target dropped, no new one taken while it lasts); never a boss.
     */
    @GameTest(template = CoreTests.FLOOR, batch = POWERS)
    public static void nebulaWeaponBlindsButNoBoss(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Husk husk = husk(h, 6, 4);
        SentinelConstruct boss = boss(h, 11, 11);
        try {
            BuildTestKit.hold(p, sword("nebula_leviathan", "nebula_leviathan"));
            husk.setTarget(p);
            BuildTestKit.meleeHit(p, husk, 1);
            MobEffectInstance blind = husk.getEffect(MobEffects.BLINDNESS);
            h.assertTrue(blind != null, "the husk hit is blinded");
            CoreTests.eq(h, 2 * PowerValues.NEBULA_BLIND_TICKS, blind.getDuration(), "two copies: 2 s");
            h.assertTrue(husk.getTarget() == null, "its target dropped");
            husk.setTarget(p);
            h.assertTrue(husk.getTarget() == null, "no new target while it is blind");
            BuildTestKit.meleeHit(p, boss, 1);
            h.assertFalse(boss.hasEffect(MobEffects.BLINDNESS), "never a boss");
        } finally {
            husk.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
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
     * weapon splitters (15) are +50 %, so x1.30 inside bossHit (over the same sword without them), measured too as the health
     * a Sentinel without armour loses from the same 10-point hit with and without the build, the 8 % cap still after it; a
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
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, BossCounters.bossHit(boss, ps) / BossCounters.bossHit(boss, qs), 1e-5,
                    "inside bossHit: x1.30 over the same sword without the build");
            float before = boss.getHealth();
            boss.hurt(ps, 100_000);
            h.assertTrue(before - boss.getHealth() <= boss.getMaxHealth() * 0.08f + 1e-2, "and the 8 % cap after it: " + (before - boss.getHealth()));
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

    // ---- helpers

    /** A husk that stands still (a husk, not a zombie: the sun never burns it). */
    private static Husk husk(GameTestHelper h, int x, int z) {
        Husk k = h.spawn(EntityType.HUSK, new BlockPos(x, 2, z));
        k.setNoAi(true);
        return k;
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
