package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.core.Fx2;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.SocketPower;
import com.celestialascent.progress.Constellations;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.Consumables;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTooltip;
import com.celestialascent.weapons.ranged.RangedAbilities;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What a bow's or crossbow's arrow brings along besides its damage: the boss counters, the set's ability, the Ender Arrow,
 * the resonance of its kills, and what the weapon is worth to the gear score.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RangedAbilityTests {
    private RangedAbilityTests() {}

    private static final String ABILITIES = "d1_abilities", BOSS = "d1_abilities_boss", ALLIES = "d1_abilities_allies";
    private static final List<WeaponKind> RANGED = RangedItemTests.RANGED;
    private static final Vec3 AT = new Vec3(7.5, 2, 7.5);

    private static ItemStack weapon(SetId set, WeaponKind kind, int stage) {
        return ShotTests.weapon(set, kind, stage);
    }

    private static ItemStack titan(WeaponKind kind, Element el, int stage) {
        ItemStack s = weapon(SetId.TITAN, kind, stage);
        s.set(Titans.ELEMENT.get(), el);
        return s;
    }

    private static AbstractArrow offHand(GameTestHelper h, ServerPlayer p, ItemStack s) {
        return ShotTestKit.shoot(h, p, s, InteractionHand.OFF_HAND, ShotTestKit.fullTicks(p, s), new ItemStack(Items.ARROW)).get(0);
    }

    // ------------------------------------------------------------------ the weapon a hit counts for

    /**
     * The hit counts for the weapon the arrow came from, off hand or main hand, whatever its shooter holds by then; for none
     * when it is a vanilla bow's arrow, an arrow of ours without its weapon or another projectile. A player's own swing
     * counts for the weapon in the main hand; a punch with a bow counts for none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void theHitCountsForTheArrowsWeapon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ItemStack sword = weapon(SetId.ASCENDANT, WeaponKind.SWORD, 5);
        try {
            for (WeaponKind kind : RANGED) for (boolean off : new boolean[]{false, true}) {
                ItemStack s = titan(kind, Element.MAGMA, 2);
                AbstractArrow a = off ? offHand(h, p, s) : ShotTestKit.shoot(h, p, s);
                DamageSource hit = p.damageSources().arrow(a, p);
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                BuildTestKit.hold(p, sword);
                ItemStack of = BossCounters.weapon(hit);
                h.assertTrue(of.is(s.getItem()) && CelestialWeapon.element(of) == Element.MAGMA && Stages.stage(of) == 2, kind.key + ", a sword in hand by then: " + of);
                Shot.forget(a);
                h.assertTrue(BossCounters.weapon(hit).isEmpty(), kind.key + ": an arrow that is no shot any more");
                a.discard();
            }
            AbstractArrow plain = ShotTestKit.shoot(h, p, new ItemStack(Items.BOW));
            BuildTestKit.hold(p, sword);
            h.assertTrue(BossCounters.weapon(p.damageSources().arrow(plain, p)).isEmpty(), "a vanilla bow's arrow");
            AbstractArrow bare = EntityType.ARROW.create(h.getLevel());
            bare.setOwner(p);
            new Shot(1, true, false, true, false, Vec3.ZERO, Optional.empty()).put(bare);
            h.assertTrue(BossCounters.weapon(p.damageSources().arrow(bare, p)).isEmpty(), "an arrow without its weapon");
            ThrownTrident trident = new ThrownTrident(h.getLevel(), p, new ItemStack(Items.TRIDENT));
            h.assertTrue(BossCounters.weapon(p.damageSources().trident(trident, p)).isEmpty(), "a trident");
            h.assertTrue(BossCounters.weapon(p.damageSources().indirectMagic(p, p)).isEmpty(), "magic");
            CoreTests.eq(h, sword, BossCounters.weapon(p.damageSources().playerAttack(p)), "a swing: the sword");
            for (WeaponKind kind : RANGED) {
                BuildTestKit.hold(p, weapon(SetId.ASCENDANT, kind, 5));
                h.assertTrue(BossCounters.weapon(p.damageSources().playerAttack(p)).isEmpty(), "a punch with a " + kind.key);
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Weakness, resistance, the Ascendant bonus and oil scale an arrow's hit on a boss by the arrow's own weapon, whatever
     * its shooter holds when it lands; the 8 % cap stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void bossCountersByTheArrowsWeapon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 11));
        boss.skipIntro();
        boss.setNoAi(true);
        try {
            for (WeaponKind kind : RANGED) {
                float full = RangedValues.damage(SetId.TITAN, kind, 1);
                onBoss(h, p, boss, titan(kind, Element.MAGMA, 1), full * 1.5f, "its weakness");
                onBoss(h, p, boss, titan(kind, Element.FROST, 1), full * 0.5f, "it resists");
                onBoss(h, p, boss, titan(kind, Element.STORM, 1), full, "neutral");
                onBoss(h, p, boss, weapon(SetId.ASCENDANT, kind, 1), RangedValues.damage(SetId.ASCENDANT, kind, 1) * 1.25f, "Ascendant");
                ItemStack oiled = titan(kind, Element.STORM, 1);
                Consumables.applyOil(oiled, h.getLevel().getGameTime());
                onBoss(h, p, boss, oiled, full * 1.25f, "oiled");
                onBoss(h, p, boss, ShotTestKit.enchant(h, titan(kind, Element.MAGMA, 5), Enchantments.POWER, 5), 1000,
                        "the cap after the weakness");
            }
        } finally {
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /** Stage Breaker counts on an arrow's hit too, by the arrow's own weapon. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360, batch = BOSS)
    public static void stageBreakerByTheArrowsWeapon(GameTestHelper h) {
        CoreTests.clearWeather(h.getLevel());
        ServerPlayer p = ShotTestKit.archer(h);
        // With AI: the stage change happens in the boss's own tick. No shot before it: a boss shot at raises its ward.
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 11));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        clock.at(1, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        // The window opens when the stage change's 70-tick transition scene ends.
        clock.at(80, () -> {
            try {
                CoreTests.eq(h, 1, boss.phase(), "the boss changed stage");
                for (WeaponKind kind : RANGED) {
                    onBoss(h, p, boss, ShotTestKit.enchant(h, titan(kind, Element.STORM, 1), Enchants.STAGE_BREAKER, 3), RangedValues.damage(SetId.TITAN, kind, 1) * 1.5f,
                            "Stage Breaker III after a stage change");
                }
            } finally {
                ShotTestKit.arrows(h, p).forEach(Entity::discard);
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    /** One arrow of {@code s}, shot from either hand, hits the boss while its shooter holds something else: what bossHit makes of its damage, at most the cap. */
    private static void onBoss(GameTestHelper h, ServerPlayer p, CelestialBoss boss, ItemStack s, float want, String what) {
        for (boolean off : new boolean[]{false, true}) {
            AbstractArrow a = off ? offHand(h, p, s.copy()) : ShotTestKit.shoot(h, p, s.copy());
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            BuildTestKit.hold(p, titan(WeaponKind.SWORD, Element.TIDE, 1));
            float[] dealt = {-1};
            Consumer<LivingIncomingDamageEvent> read = e -> {
                if (e.getEntity() == boss) dealt[0] = e.getAmount();
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, read);
            try {
                boss.invulnerableTime = 0;
                ShotTestKit.hit(a, boss, new Vec3(0, 0, 3));
            } finally {
                NeoForge.EVENT_BUS.unregister(read);
            }
            GearScoreTests.near(h, Math.min(want, boss.getMaxHealth() * CelestialBoss.HIT_CAP), dealt[0], 1e-3, s.getItem() + (off ? " from the off hand: " : ": ") + what);
        }
    }

    /** On the Wither (as on the Ender Dragon) the Ascendant bonus and oil count for the arrow's weapon too. */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void otherBossesByTheArrowsWeapon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity wither = ShotTestKit.dummy(EntityType.WITHER.create(h.getLevel()));
        try {
            for (WeaponKind kind : RANGED) {
                ItemStack bow = weapon(SetId.ASCENDANT, kind, 1);
                float full = RangedValues.damage(SetId.ASCENDANT, kind, 1);
                for (boolean oil : new boolean[]{false, true}) {
                    if (oil) Consumables.applyOil(bow, h.getLevel().getGameTime());
                    AbstractArrow a = ShotTestKit.shoot(h, p, bow);
                    BuildTestKit.hold(p, new ItemStack(Items.STICK));
                    wither.setHealth(1000);
                    wither.invulnerableTime = 0;
                    wither.hurt(p.damageSources().arrow(a, p), full);
                    GearScoreTests.near(h, full * 1.25 * (oil ? 1.25 : 1), 1000 - wither.getHealth(), 1e-2, kind.key + (oil ? ", oiled" : ""));
                    a.discard();
                }
            }
        } finally {
            wither.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the titans' elements

    /** Every hit slows (Frost) or burns (Magma) for as long as the sword's at its stage: any draw, either hand, an extra arrow, after a switch. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void frostAndMagmaOnArrows(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        int[] slow = {60, 80, 100, 120, 140}, burn = {80, 120, 160, 200, 240};
        try {
            for (WeaponKind kind : RANGED) for (int stage = 1; stage <= 5; stage++) for (Element el : new Element[]{Element.FROST, Element.MAGMA}) {
                String what = kind.key + " of " + el.key + " at stage " + stage;
                boolean frost = el == Element.FROST;
                LivingEntity target = ShotTestKit.dummy(h, AT);
                AbstractArrow a = stage % 2 == 0 ? offHand(h, p, titan(kind, el, stage)) : ShotTestKit.shoot(h, p, titan(kind, el, stage));
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                if (stage == 3) Shot.of(a).volley().put(a);
                BuildTestKit.hold(p, titan(WeaponKind.SWORD, Element.STORM, 1));
                ShotTestKit.damage(a, target);
                MobEffectInstance effect = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                CoreTests.eq(h, frost ? List.of(slow[stage - 1], 1) : List.of(), effect == null ? List.of() : List.of(effect.getDuration(), effect.getAmplifier()), what + ": Slowness II");
                CoreTests.eq(h, frost ? 0 : burn[stage - 1], Math.max(0, target.getRemainingFireTicks()), what + ": burning");
                target.discard();
            }
            LivingEntity target = ShotTestKit.dummy(h, AT);
            ItemStack bow = titan(WeaponKind.BOW, Element.FROST, 1);
            ShotTestKit.damage(ShotTestKit.shoot(h, p, bow, InteractionHand.MAIN_HAND, 8, new ItemStack(Items.ARROW)).get(0), target);
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "a half draw slows too");
            LivingEntity other = ShotTestKit.dummy(h, new Vec3(3.5, 2, 7.5));
            ShotTestKit.damage(ShotTestKit.shoot(h, p, weapon(SetId.ASCENDANT, WeaponKind.BOW, 1)), other);
            h.assertTrue(other.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && other.getRemainingFireTicks() == 80, "an Ascendant arrow slows and burns");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Tide: 2 more damage to a wet target; the arrow throws it back, away from the shooter, exactly as far as the set's sword at its stage. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void tideOnArrows(GameTestHelper h) {
        CoreTests.clearWeather(h.getLevel());
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 3.5));
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        BlockPos feet = new BlockPos(7, 2, 3);
        try {
            double dry = 0;
            for (int stage = 1; stage <= 5; stage++) {
                BuildTestKit.hold(p, titan(WeaponKind.SWORD, Element.TIDE, stage));
                BuildTestKit.apply(p);
                BuildTestKit.charge(p);
                Vec3 sword = thrown(target, () -> p.attack(target));
                h.assertTrue(sword.z > 0.5, "the sword throws it back: " + sword);
                for (WeaponKind kind : RANGED) {
                    AbstractArrow a = ShotTestKit.shoot(h, p, titan(kind, Element.TIDE, stage));
                    Vec3 arrow = thrown(target, () -> ShotTestKit.hit(a, target, new Vec3(0, 0, 3)));
                    GearScoreTests.near(h, sword.z, arrow.z, 1e-3, kind.key + " at stage " + stage + ": thrown as by the sword");
                    GearScoreTests.near(h, sword.y, arrow.y, 1e-3, kind.key + " at stage " + stage + ": and as high");
                }
                h.assertTrue(sword.z > dry, "farther with every stage");
                dry = sword.z;
            }
            AbstractArrow frost = ShotTestKit.shoot(h, p, titan(WeaponKind.BOW, Element.FROST, 1));
            GearScoreTests.near(h, 0.4, thrown(target, () -> ShotTestKit.hit(frost, target, new Vec3(0, 0, 3))).z, 1e-3, "without Tide: vanilla's knockback alone");
            for (WeaponKind kind : RANGED) {
                CoreTests.eq(h, (float) RangedValues.damage(SetId.TITAN, kind, 1), ShotTestKit.damage(ShotTestKit.shoot(h, p, titan(kind, Element.TIDE, 1)), target), kind.key + " on a dry target");
            }
            h.setBlock(feet, Blocks.WATER);
            target.baseTick();
            h.assertTrue(target.isInWaterOrRain(), "it stands in water");
            for (WeaponKind kind : RANGED) {
                CoreTests.eq(h, RangedValues.damage(SetId.TITAN, kind, 1) + 2f, ShotTestKit.damage(ShotTestKit.shoot(h, p, titan(kind, Element.TIDE, 1)), target), kind.key + " on a wet target");
            }
        } finally {
            h.setBlock(feet, Blocks.AIR);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A raised shield holds Tide's push off with the damage, as it does a sword's: vanilla's knockback alone is left. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void aShieldHoldsTidesPushOff(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), other = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 7.5));
        Bosses2Tests.hurtable(other);
        try {
            ShotTestKit.withPvp(h, () -> {
                for (WeaponKind kind : RANGED) for (boolean shield : new boolean[]{false, true}) {
                    if (shield) Bosses2Tests.raiseShield(h, other, p);
                    else other.stopUsingItem();
                    AbstractArrow a = ShotTestKit.shoot(h, p, titan(kind, Element.TIDE, 5));
                    double z = thrown(other, () -> ShotTestKit.hit(a, other, new Vec3(0, 0, 3))).z;
                    GearScoreTests.near(h, shield ? 0.4 : 1.7, z, 1e-3, kind.key + (shield ? " on a shield" : " without a shield"));
                }
            });
        } finally {
            ShotTestKit.done(h, p, other);
        }
        h.succeed();
    }

    /**
     * A target in its hurt cooldown is thrown by nothing, and Tide's push does not wait for the next one the bolt meets: here
     * its own shooter, whom none of the set's abilities touch.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void tidesPushIsForItsOwnTarget(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        p.moveTo(h.absoluteVec(new Vec3(3.5, 2, 9))); // room for the bolt before it
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 9));
        Bosses2Tests.hurtable(p);
        try {
            ShotTestKit.withPvp(h, () -> {
                for (boolean cooled : new boolean[]{false, true}) {
                    AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, titan(WeaponKind.CROSSBOW, Element.TIDE, 5), Enchantments.PIERCING, 4));
                    target.setHealth(1000);
                    target.invulnerableTime = 0;
                    if (cooled) target.hurt(p.damageSources().generic(), 1);
                    ShotTestKit.hit(a, target, new Vec3(0, 0, 3));
                    h.assertTrue(target.getHealth() < 990 && !a.isRemoved(), "the bolt hurts it and flies on");
                    GearScoreTests.near(h, 0.4, thrown(p, () -> ShotTestKit.hit(a, p, new Vec3(0, 0, 3))).z, 1e-3, "its shooter, behind a target " + (cooled ? "in its hurt cooldown" : "it threw"));
                    a.discard();
                }
            });
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** The velocity {@code hit} leaves on a target that stood still. */
    private static Vec3 thrown(LivingEntity target, Runnable hit) {
        target.setDeltaMovement(Vec3.ZERO);
        target.setOnGround(true);
        target.invulnerableTime = 0;
        target.setHealth(target.getMaxHealth());
        hit.run();
        return target.getDeltaMovement();
    }

    /**
     * Storm arcs from the target to the nearest monsters around it, for the sword's share of the arrow's damage; what the arc
     * hurts is hit by no arrow, so it arcs no further.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void stormOnArrows(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        List<LivingEntity> near = List.of(ShotTestKit.dummy(h, new Vec3(9.5, 2, 7.5)), ShotTestKit.dummy(h, new Vec3(7.5, 2, 10.5)), ShotTestKit.dummy(h, new Vec3(3.5, 2, 7.5)));
        try {
            WeaponAbilities.alwaysArc = true;
            for (WeaponKind kind : RANGED) {
                float full = RangedValues.damage(SetId.TITAN, kind, 1);
                for (LivingEntity e : near) e.invulnerableTime = 0;
                for (LivingEntity e : near) e.setHealth(1000);
                CoreTests.eq(h, full, ShotTestKit.damage(ShotTestKit.shoot(h, p, titan(kind, Element.STORM, 1)), target), kind.key + ": the target");
                List<Integer> lost = near.stream().map(e -> Math.round((1000 - e.getHealth()) * 10)).toList();
                CoreTests.eq(h, List.of(Math.round(full * 3), Math.round(full * 3), 0), lost, kind.key + ": 30 % to the two nearest, in tenths");
            }
        } finally {
            WeaponAbilities.alwaysArc = false;
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ Void

    /** Void: the sword's share of the hit ignores armour, and half of what the sword heals; an extra arrow pierces and heals nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void voidOnArrows(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        target.getAttribute(Attributes.ARMOR).setBaseValue(20);
        float[] pierce = {0.2f, 0.3f, 0.4f, 0.45f, 0.5f}, sword = {0.05f, 0.08f, 0.12f, 0.14f, 0.16f};
        try {
            for (SetId set : new SetId[]{SetId.VOID, SetId.ASCENDANT}) for (WeaponKind kind : RANGED) for (int stage = 1; stage <= 5; stage++) {
                String what = set.key + " " + kind.key + " at stage " + stage;
                float full = RangedValues.damage(set, kind, stage);
                AbstractArrow a = stage % 2 == 0 ? offHand(h, p, weapon(set, kind, stage)) : ShotTestKit.shoot(h, p, weapon(set, kind, stage));
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                BuildTestKit.hold(p, new ItemStack(Items.STICK));
                float kept = CombatRules.getDamageAfterAbsorb(target, full, p.damageSources().arrow(a, p), 20, 0);
                p.setHealth(5);
                float dealt = ShotTestKit.damage(a, target);
                GearScoreTests.near(h, full - (full - kept) * (1 - pierce[stage - 1]), dealt, 1e-3, what + ": through armour");
                GearScoreTests.near(h, 5 + dealt * sword[stage - 1] / 2, p.getHealth(), 1e-3, what + ": heals half of the sword's");
                a = ShotTestKit.shoot(h, p, weapon(set, kind, stage));
                Shot.of(a).volley().put(a);
                p.setHealth(5);
                h.assertTrue(ShotTestKit.damage(a, target) > 0, what + ": an extra arrow hits");
                CoreTests.eq(h, 5f, p.getHealth(), what + ": an extra arrow heals nothing");
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the falling star

    private static final long NIGHT = 18000, DAY = 6000;

    /**
     * A full shot's hit calls a falling star: the Stellar one at night, the Ascendant one at any time. No half draw does, no
     * extra arrow, and no jump-punch with the bow.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void aFullShotCallsAStar(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        List<Runnable> after = new ArrayList<>();
        long before = h.getLevel().getDayTime();
        try {
            star(h, p, after, new Vec3(2.5, 2, 5.5), NIGHT, SetId.STELLAR, WeaponKind.BOW, 20, false, 4, "a full shot at night");
            star(h, p, after, new Vec3(7.5, 2, 5.5), NIGHT, SetId.STELLAR, WeaponKind.CROSSBOW, 30, false, 4, "a bolt at night");
            star(h, p, after, new Vec3(12.5, 2, 5.5), NIGHT, SetId.STELLAR, WeaponKind.BOW, 19, false, 0, "a bow drawn for 19 ticks");
            star(h, p, after, new Vec3(2.5, 2, 10), NIGHT, SetId.STELLAR, WeaponKind.BOW, 20, true, 0, "an extra arrow");
            star(h, p, after, new Vec3(7.5, 2, 10), DAY, SetId.STELLAR, WeaponKind.BOW, 20, false, 0, "a full shot by day");
            star(h, p, after, new Vec3(12.5, 2, 10), DAY, SetId.ASCENDANT, WeaponKind.CROSSBOW, 30, false, 4, "an Ascendant one by day");
            LivingEntity punched = ShotTestKit.dummy(h, new Vec3(7.5, 2, 14.5));
            BuildTestKit.hold(p, weapon(SetId.ASCENDANT, WeaponKind.BOW, 1));
            ShotTestKit.forget(p);
            BuildTestKit.crit(p, punched);
            after.add(() -> CoreTests.eq(h, 1000f, punched.getHealth(), "a jump-punch with the bow: no star"));
        } finally {
            h.getLevel().setDayTime(before);
        }
        h.runAfterDelay(13, () -> {
            try {
                after.forEach(Runnable::run);
            } finally {
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /** One hit at {@code time}; later its target has lost {@code star} more than the hit's own damage. */
    private static void star(GameTestHelper h, ServerPlayer p, List<Runnable> after, Vec3 at, long time, SetId set, WeaponKind kind, int held, boolean extra, float star, String what) {
        LivingEntity target = ShotTestKit.dummy(h, at);
        target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200)); // an Ascendant arrow burns too
        ShotTestKit.forget(p);
        h.getLevel().setDayTime(time);
        AbstractArrow a = ShotTestKit.shoot(h, p, weapon(set, kind, 1), InteractionHand.MAIN_HAND, held, new ItemStack(Items.ARROW)).get(0);
        if (extra) Shot.of(a).volley().put(a);
        float dealt = ShotTestKit.damage(a, target);
        after.add(() -> CoreTests.eq(h, star, 1000 - dealt - target.getHealth(), what));
    }

    /** At most one star a player in 60 ticks, whichever weapon, hand or way calls it: an arrow, a bolt, the sword's crit. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void theStarsShareTheirGap(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ServerLevel level = h.getLevel();
        LivingEntity target = ShotTestKit.dummy(h, AT);
        target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200));
        Vec3 on = target.position();
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 1), crossbow = weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 1);
        try {
            long now = level.getGameTime();
            // Loaded and shot before any star: shooting a crossbow in these tests clears the player's stamps.
            AbstractArrow bolt = ShotTestKit.shoot(h, p, crossbow);
            AbstractArrow off = offHand(h, p, bow.copy());
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            List<AbstractArrow> arrows = new ArrayList<>();
            for (int i = 0; i < 4; i++) arrows.add(ShotTestKit.shoot(h, p, bow));
            ShotTestKit.forget(p);
            CoreTests.eq(h, 1, stars(h, on, () -> ShotTestKit.damage(arrows.get(0), target)), "the first arrow");
            CoreTests.eq(h, 0, stars(h, on, () -> ShotTestKit.damage(arrows.get(1), target)), "the next one");
            CoreTests.eq(h, 0, stars(h, on, () -> ShotTestKit.damage(bolt, target)), "a bolt after it");
            CoreTests.eq(h, 0, stars(h, on, () -> ShotTestKit.damage(off, target)), "one from the off hand");
            BuildTestKit.hold(p, weapon(SetId.ASCENDANT, WeaponKind.SWORD, 1));
            CoreTests.eq(h, 0, stars(h, on, () -> BuildTestKit.crit(p, target)), "the sword's crit after it");
            PlayerStamps.stampEverywhere(p, now - 59);
            CoreTests.eq(h, 0, stars(h, on, () -> ShotTestKit.damage(arrows.get(2), target)), "after 59 ticks");
            PlayerStamps.stampEverywhere(p, now - 60);
            CoreTests.eq(h, 1, stars(h, on, () -> ShotTestKit.damage(arrows.get(3), target)), "after 60 ticks");
            ShotTestKit.forget(p);
            CoreTests.eq(h, 1, stars(h, on, () -> BuildTestKit.crit(p, target)), "the sword's crit");
            CoreTests.eq(h, 0, stars(h, on, () -> ShotTestKit.damage(ShotTestKit.shoot(h, p, bow), target)), "an arrow after it");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** The star crystals that start to fall onto {@code at} while {@code r} runs. */
    private static int stars(GameTestHelper h, Vec3 at, Runnable r) {
        int before = falling(h, at);
        r.run();
        return falling(h, at) - before;
    }

    private static int falling(GameTestHelper h, Vec3 at) {
        return h.getLevel().getEntities(EntityType.BLOCK_DISPLAY, new AABB(at, at).inflate(1), e -> true).size();
    }

    // ------------------------------------------------------------------ the Ender Arrow

    /** An archer whose whole floor ticks entities by now: an Ender Arrow goes nowhere it would hang still. */
    private static ServerPlayer enderArcher(GameTestHelper h) {
        for (int x : new int[]{0, 15}) for (int z : new int[]{0, 15}) {
            BlockPos corner = h.absolutePos(new BlockPos(x, 2, z));
            CoreTests.untilTheyTick(h.getLevel(), corner.getX() >> 4, corner.getZ() >> 4, 0);
        }
        return ShotTestKit.archer(h);
    }

    /** Turns {@code p} to look at {@code at}, head and body. */
    private static void look(ServerPlayer p, Vec3 at) {
        p.lookAt(EntityAnchorArgument.Anchor.EYES, at);
        p.setYHeadRot(p.getYRot());
    }

    private static void look(ServerPlayer p, Entity at) {
        look(p, at.getBoundingBox().getCenter());
    }

    /** Whether a shot's arrow left the bow far behind before its first tick. */
    private static boolean jumped(ServerPlayer p, AbstractArrow a) {
        return a.position().distanceTo(p.getEyePosition()) > 0.2;
    }

    /** One full shot at the start of a fresh timer: whether it jumped. The timer runs on. */
    private static boolean jumps(GameTestHelper h, ServerPlayer p, ItemStack s) {
        ShotTestKit.forget(p);
        AbstractArrow a = ShotTestKit.shoot(h, p, s);
        a.discard();
        return jumped(p, a);
    }

    /**
     * How far it reaches by stage: 24 to 56 blocks to the target, straight up, so that nothing else is near. Open to the sky:
     * the floor's barrier ceiling would end the look.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES, skyAccess = true)
    public static void enderArrowReachByStage(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        target.setNoGravity(true);
        int[] reach = {24, 32, 40, 48, 56};
        try {
            p.moveTo(p.getX(), p.getY(), p.getZ(), 0, -90);
            Vec3 eye = p.getEyePosition();
            for (SetId set : new SetId[]{SetId.IMPERIAL, SetId.ASCENDANT}) for (WeaponKind kind : RANGED) for (int stage = 1; stage <= 5; stage++) {
                String what = set.key + " " + kind.key + " at stage " + stage;
                for (double off : new double[]{-0.2, 0.2}) {
                    target.setPos(eye.x, eye.y + reach[stage - 1] + off + 0.3, eye.z); // an arrow meets a box 0.3 wider all around
                    ShotTestKit.forget(p);
                    AbstractArrow a = ShotTestKit.shoot(h, p, weapon(set, kind, stage));
                    CoreTests.eq(h, off < 0, jumped(p, a), what + ", " + (reach[stage - 1] + off) + " blocks away");
                    if (off < 0) {
                        GearScoreTests.near(h, reach[stage - 1] + off - 1.5, a.getY() - eye.y, 1e-2, what + ": 1.5 blocks before it");
                        CoreTests.eq(h, (float) RangedValues.damage(set, kind, stage), lost(a, target), what + ": hits in its first tick");
                    }
                    a.discard();
                }
            }
            for (SetId set : new SetId[]{SetId.TITAN, SetId.STELLAR, SetId.VOID}) for (WeaponKind kind : RANGED) {
                target.setPos(eye.x, eye.y + 10, eye.z);
                h.assertFalse(jumps(h, p, weapon(set, kind, 5)), set.key + " " + kind.key + ": none");
            }
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** What {@code target} loses in the arrow's next tick, as the world runs it. */
    private static float lost(AbstractArrow a, LivingEntity target) {
        target.invulnerableTime = 0;
        target.setHealth(target.getMaxHealth());
        ShotTestKit.tick(a);
        return target.getMaxHealth() - target.getHealth();
    }

    /**
     * Its timer by stage: 8, 7, 6, 5 and 4.25 s, one for both weapons. The bow shoots on meanwhile, and its item is on no
     * cooldown; a death or a logout ends the timer.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowTimer(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        int[] cooldown = {160, 140, 120, 100, 85};
        try {
            look(p, target);
            for (int stage = 1; stage <= 5; stage++) {
                ItemStack s = weapon(SetId.IMPERIAL, WeaponKind.BOW, stage);
                h.assertTrue(jumps(h, p, s), "stage " + stage + ": the first shot");
                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                h.assertFalse(jumped(p, a), "stage " + stage + ": the next one is a plain shot");
                CoreTests.eq(h, (float) RangedValues.damage(SetId.IMPERIAL, WeaponKind.BOW, stage), ShotTestKit.damage(a, target), "stage " + stage + ": with its full damage");
                h.assertFalse(p.getCooldowns().isOnCooldown(s.getItem()), "the bow is on no cooldown");
                long now = h.getLevel().getGameTime();
                PlayerStamps.stampEverywhere(p, now - cooldown[stage - 1] + 1);
                h.assertFalse(jumped(p, ShotTestKit.shoot(h, p, s)), "stage " + stage + ": a tick too early");
                PlayerStamps.stampEverywhere(p, now - cooldown[stage - 1]);
                h.assertTrue(jumped(p, ShotTestKit.shoot(h, p, s)), "stage " + stage + ": in time");
            }
            ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 1);
            h.assertTrue(jumps(h, p, weapon(SetId.IMPERIAL, WeaponKind.CROSSBOW, 1)), "a bolt");
            h.assertFalse(jumped(p, ShotTestKit.shoot(h, p, bow)), "an arrow right after it");
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(p, false));
            h.assertTrue(jumped(p, ShotTestKit.shoot(h, p, bow)), "after a respawn");
            h.assertFalse(jumped(p, ShotTestKit.shoot(h, p, bow)), "which starts it again");
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(p));
            h.assertTrue(jumped(p, ShotTestKit.shoot(h, p, bow)), "after a logout");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * It is the shot's own arrow: its damage, weapon, pickup, speed and the place it was shot from are a plain shot's, it
     * flies along the look and hits in its first tick. Of a Multishot only the middle bolt jumps.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowIsTheShotsOwn(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(10.5, 2, 12.5));
        try {
            for (WeaponKind kind : RANGED) for (boolean off : new boolean[]{false, true}) {
                ItemStack s = ShotTestKit.enchant(h, weapon(SetId.IMPERIAL, kind, 3), Enchantments.PUNCH, 1);
                look(p, p.getEyePosition().add(0, 5, -5)); // away from it
                ShotTestKit.forget(p);
                AbstractArrow plain = off ? offHand(h, p, s.copy()) : ShotTestKit.shoot(h, p, s.copy());
                h.assertFalse(jumped(p, plain), kind.key + " with nothing in sight");
                look(p, target);
                ShotTestKit.forget(p);
                AbstractArrow a = off ? offHand(h, p, s.copy()) : ShotTestKit.shoot(h, p, s.copy());
                h.assertTrue(jumped(p, a), kind.key + " at the target");
                CoreTests.eq(h, Shot.of(plain), Shot.of(a), kind.key + ": the same shot, from the shooter's place");
                CoreTests.eq(h, List.of(plain.pickup, Shot.weapon(plain).getItem(), plain.getPierceLevel(), plain.isCritArrow()),
                        List.of(a.pickup, Shot.weapon(a).getItem(), a.getPierceLevel(), a.isCritArrow()), kind.key + ": pickup, weapon, piercing");
                GearScoreTests.near(h, kind == WeaponKind.BOW ? 3 : 3.15, a.getDeltaMovement().length(), 0.1, kind.key + ": at full speed");
                h.assertTrue(a.getDeltaMovement().normalize().dot(p.getViewVector(1)) > 0.9999, kind.key + ": along the look");
                GearScoreTests.near(h, 0, a.position().subtract(p.getEyePosition()).cross(p.getViewVector(1)).length(), 1e-3, kind.key + ": on the line of sight");
                h.assertTrue(a.isAddedToLevel() && a.getOwner() == p, kind.key + ": in the world, its shooter's");
                CoreTests.eq(h, (float) RangedValues.damage(SetId.IMPERIAL, kind, 3), lost(a, target), kind.key + ": its damage in the first tick");
                h.assertTrue(a.isRemoved(), kind.key + ": and it ends there");
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                plain.discard();
            }
            ItemStack multishot = ShotTestKit.enchant(h, weapon(SetId.IMPERIAL, WeaponKind.CROSSBOW, 1), Enchantments.MULTISHOT, 1);
            ShotTestKit.forget(p);
            List<AbstractArrow> bolts = ShotTestKit.shoot(h, p, multishot, InteractionHand.MAIN_HAND, ShotTestKit.fullTicks(p, multishot), new ItemStack(Items.ARROW));
            CoreTests.eq(h, List.of(true, false, false), bolts.stream().map(b -> jumped(p, b)).toList(), "Multishot: the middle bolt alone");
            // An extra arrow never jumps, also with the timer run out; the same arrow as the shot's own does.
            look(p, p.getEyePosition().add(0, 5, -5));
            AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.IMPERIAL, WeaponKind.BOW, 1));
            Shot own = Shot.of(a);
            look(p, target);
            ShotTestKit.forget(p);
            own.volley().put(a);
            RangedAbilities.enderArrow(p, a);
            h.assertFalse(jumped(p, a), "an extra arrow");
            own.put(a);
            RangedAbilities.enderArrow(p, a);
            h.assertTrue(jumped(p, a), "the shot's own");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * A plain shot, and the timer does not start: no target, a wall or a pane in the line of sight, a half draw, a target
     * nearer than 1.5 blocks, an ally, the shooter's own pet, a creative player, a spectator, a player where nobody may
     * fight, a target nothing can hurt, a dead one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowNeedsATarget(GameTestHelper h) {
        ServerPlayer p = enderArcher(h), other = ShotTestKit.dummy(Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 9.5)));
        LivingEntity target = ShotTestKit.dummy(h, AT);
        Wolf wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new Vec3(12.5, 2, 9.5));
        Scoreboard board = h.getLevel().getScoreboard();
        PlayerTeam team = board.getPlayerTeam("d1_mates") != null ? board.getPlayerTeam("d1_mates") : board.addPlayerTeam("d1_mates");
        ItemStack bow = weapon(SetId.IMPERIAL, WeaponKind.BOW, 1);
        try {
            look(p, p.getEyePosition().add(0, 5, -5));
            refused(h, p, target, bow, 20, "nothing in sight");
            look(p, target);
            for (var block : new Block[]{Blocks.STONE, Blocks.GLASS}) {
                h.setBlock(new BlockPos(7, 3, 4), block);
                refused(h, p, target, bow, 20, "behind " + block);
                h.setBlock(new BlockPos(7, 3, 4), Blocks.AIR);
            }
            refused(h, p, target, bow, 19, "19 ticks of a draw");
            target.moveTo(h.absoluteVec(new Vec3(7.5, 2, 3.5)));
            refused(h, p, target, bow, 20, "1.4 blocks away");
            target.moveTo(h.absoluteVec(AT));
            target.setInvulnerable(true);
            refused(h, p, target, bow, 20, "nothing can hurt it");
            target.setInvulnerable(false);
            target.setHealth(0);
            refused(h, p, target, bow, 20, "it is dead");
            target.setHealth(1000);

            look(p, wolf);
            h.assertTrue(jumps(h, p, bow), "a wild wolf is a target");
            wolf.setTame(true, false);
            wolf.setOwnerUUID(p.getUUID());
            refused(h, p, target, bow, 20, "the shooter's own wolf");

            look(p, other);
            ShotTestKit.withPvp(h, () -> {
                h.assertTrue(jumps(h, p, bow), "a player one may fight is a target");
                board.addPlayerToTeam(p.getScoreboardName(), team);
                board.addPlayerToTeam(other.getScoreboardName(), team);
                refused(h, p, target, bow, 20, "an ally");
                board.removePlayerFromTeam(other.getScoreboardName(), team);
                look(p, other);
                for (GameType mode : new GameType[]{GameType.CREATIVE, GameType.SPECTATOR}) {
                    other.setGameMode(mode);
                    refused(h, p, target, bow, 20, mode + " player");
                }
                other.setGameMode(GameType.SURVIVAL);
                h.assertTrue(jumps(h, p, bow), "in survival again");
            });
            refused(h, p, target, bow, 20, "a player while nobody may fight");
        } finally {
            board.removePlayerTeam(team);
            ShotTestKit.done(h, p, other);
        }
        h.succeed();
    }

    /**
     * It hits what is aimed at: with anything an arrow can hit in the line of sight before the target (a healing crystal of
     * the Ender Colossus, an end crystal, a boat, an armour stand) it is a plain shot that hits that, and the timer does not
     * start. Behind the target or beside the line such a thing changes nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowHitsWhatIsAimedAt(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 12));
        ItemStack bow = weapon(SetId.IMPERIAL, WeaponKind.BOW, 1);
        try {
            look(p, target);
            for (EntityType<?> type : List.of(Empire.HEALING_CRYSTAL.get(), EntityType.END_CRYSTAL, EntityType.BOAT, EntityType.ARMOR_STAND)) {
                Entity thing = type.create(h.getLevel());
                onLine(p, thing, 5, 0);
                h.getLevel().addFreshEntity(thing);
                refused(h, p, target, bow, 20, "aimed at " + type);
                if (type == Empire.HEALING_CRYSTAL.get() || type == EntityType.BOAT) {
                    ShotTestKit.forget(p);
                    AbstractArrow a = ShotTestKit.shoot(h, p, bow);
                    for (int i = 0; i < 4 && !a.isRemoved(); i++) ShotTestKit.tick(a);
                    h.assertTrue(a.isRemoved() && target.getHealth() == 1000, "the shot at " + type + " ends there");
                    h.assertTrue(thing instanceof Boat boat ? boat.getDamage() > 0 : thing.isRemoved(), "it hits " + type);
                }
                if (thing.isRemoved()) {
                    thing = type.create(h.getLevel());
                    h.getLevel().addFreshEntity(thing);
                }
                onLine(p, thing, 12.5, 0);
                h.assertTrue(jumps(h, p, bow), type + " behind the target");
                onLine(p, thing, 5, 2.5);
                h.assertTrue(jumps(h, p, bow), type + " beside the line");
                thing.discard();
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Puts {@code e} with its middle on the look of {@code p}, {@code far} blocks along it and {@code side} blocks beside it. */
    private static void onLine(ServerPlayer p, Entity e, double far, double side) {
        Vec3 at = p.getEyePosition().add(p.getViewVector(1).scale(far)).add(side, 0, 0);
        e.moveTo(at.x, at.y - e.getBbHeight() / 2, at.z, 0, 0);
    }

    /**
     * It passes over a player whom the shooter may not harm, as an arrow does, and jumps to the monster behind; the sword's
     * Ender Strike still sees that player. One they may fight is the target, one in creative stops the shot as they stop an
     * arrow. An Enderman, which no arrow hits, is no target.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowPassesAFellow(GameTestHelper h) {
        ServerPlayer p = enderArcher(h), fellow = ShotTestKit.dummy(Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 6.5)));
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 11.5));
        Bosses2Tests.hurtable(fellow);
        ItemStack bow = weapon(SetId.IMPERIAL, WeaponKind.BOW, 1);
        float full = RangedValues.damage(SetId.IMPERIAL, WeaponKind.BOW, 1);
        try {
            look(p, target);
            h.assertTrue(WeaponAbilities.lookTarget(p, 24) == fellow, "the sword's look ends at the fellow");
            AbstractArrow a = ShotTestKit.shoot(h, p, bow);
            h.assertTrue(jumped(p, a) && a.getZ() > fellow.getZ() + 1, "without PvP it comes out behind the fellow: " + a.position());
            CoreTests.eq(h, full, lost(a, target), "and hits the monster");
            CoreTests.eq(h, 1000f, fellow.getHealth(), "not the fellow");
            ShotTestKit.withPvp(h, () -> {
                ShotTestKit.forget(p);
                AbstractArrow b = ShotTestKit.shoot(h, p, bow);
                h.assertTrue(jumped(p, b) && b.getZ() < fellow.getZ(), "with PvP it comes out before the player");
                CoreTests.eq(h, full, lost(b, fellow), "and hits them");
                fellow.setGameMode(GameType.CREATIVE);
                refused(h, p, target, bow, 20, "with PvP, a player in creative before a monster");
                fellow.setGameMode(GameType.SURVIVAL);
            });
            fellow.setPos(fellow.position().add(5, 0, 0));
            LivingEntity enderman = ShotTestKit.dummy(h.spawnWithNoFreeWill(EntityType.ENDERMAN, new Vec3(7.5, 2, 8.5)));
            refused(h, p, target, bow, 20, "an Enderman, a monster behind it");
            target.setPos(target.position().add(5, 0, 0));
            look(p, enderman);
            refused(h, p, target, bow, 20, "an Enderman alone");
        } finally {
            ShotTestKit.done(h, p, fellow);
        }
        h.succeed();
    }

    /** The shot as the player looks now is a plain one, and one at {@code open} right after it jumps: no timer had started. */
    private static void refused(GameTestHelper h, ServerPlayer p, LivingEntity open, ItemStack bow, int held, String what) {
        float yaw = p.getYRot(), pitch = p.getXRot();
        ShotTestKit.forget(p);
        AbstractArrow a = ShotTestKit.shoot(h, p, bow, InteractionHand.MAIN_HAND, held, new ItemStack(Items.ARROW)).get(0);
        h.assertFalse(jumped(p, a), what + ": a plain shot, not from " + a.position().subtract(p.getEyePosition()));
        a.discard();
        LivingEntity free = ShotTestKit.dummy(h, new Vec3(1.5, 2, 1.5));
        look(p, free);
        a = ShotTestKit.shoot(h, p, bow);
        h.assertTrue(jumped(p, a), what + ": the timer had not started");
        a.discard();
        free.discard();
        p.moveTo(p.getX(), p.getY(), p.getZ(), yaw, pitch);
        p.setYHeadRot(yaw);
    }

    /** Past the world border it never goes, and a look into chunks that are not loaded finds nothing and loads none. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowStaysInTheWorld(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        ServerLevel level = h.getLevel();
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 13.5));
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 5);
        WorldBorder border = level.getWorldBorder();
        double centreX = border.getCenterX(), centreZ = border.getCenterZ(), size = border.getSize();
        Vec3 stood = p.position();
        try {
            look(p, target);
            border.setCenter(p.getX(), p.getZ() - 4); // 20 across: its south edge 6 blocks south of the archer
            border.setSize(20);
            h.assertFalse(jumps(h, p, bow), "a target past the border");
            target.moveTo(h.absoluteVec(new Vec3(7.5, 2, 6)));
            look(p, target);
            h.assertTrue(jumps(h, p, bow), "one inside it");
        } finally {
            border.setCenter(centreX, centreZ);
            border.setSize(size);
        }
        try {
            int cz = SectionPos.blockToSectionCoord(p.getBlockZ()), x = p.getBlockX(), cx = SectionPos.blockToSectionCoord(x);
            while (level.hasChunk(cx, cz + 1)) cz++;
            // From the outermost chunk that ticks, 34 blocks before the edge: the last two may still load and hide an arrow.
            CoreTests.untilTheyTick(level, cx, cz - 2, 0);
            p.moveTo(x, p.getY() + 40, SectionPos.sectionToBlockCoord(cz - 2, 14), 0, 0);
            p.setYHeadRot(0);
            h.assertFalse(jumps(h, p, bow), "a look out of the loaded world");
            h.assertFalse(level.hasChunk(cx, cz + 1), "the chunk it looks into is still not loaded");
        } finally {
            p.moveTo(stood);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * What is seen and heard of it: one thin violet line from beside the shooter's eyes (the hand that shot) to the target,
     * gone within half a second, and the Ender sound, quiet, at both ends. Nothing on a plain shot.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void enderArrowsTrail(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 14.5));
        List<Vec3> heard = new ArrayList<>();
        Consumer<PlayLevelSoundEvent.AtPosition> listen = e -> {
            if (e.getSound() != null && e.getSound().value() == SoundEvents.ENDERMAN_TELEPORT) {
                heard.add(e.getPosition());
                h.assertTrue(e.getNewVolume() <= 0.5f, "quiet: " + e.getNewVolume());
            }
        };
        NeoForge.EVENT_BUS.addListener(listen);
        try {
            look(p, target);
            for (boolean off : new boolean[]{false, true}) {
                heard.clear();
                ShotTestKit.forget(p);
                int before = PlayerFx.sentBy(p).size();
                ItemStack s = weapon(SetId.IMPERIAL, WeaponKind.BOW, 5);
                AbstractArrow a = off ? offHand(h, p, s) : ShotTestKit.shoot(h, p, s);
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                List<PlayerFx.Sent> sent = PlayerFx.sentBy(p).subList(before, PlayerFx.sentBy(p).size());
                CoreTests.eq(h, 1, sent.size(), "one effect");
                Fx2.Spec trail = sent.get(0).spec();
                h.assertTrue(sent.get(0).to().contains(p.getUUID()) && trail.kind() == Fx2.Kind.BEAM && trail.width() <= 0.2 && trail.ticks() <= 10, "a thin, short line: " + trail);
                h.assertTrue((trail.color() & 0xFF) > (trail.color() >> 8 & 0xFF) && (trail.color() >> 16 & 0xFF) > (trail.color() >> 8 & 0xFF), "violet: " + Integer.toHexString(trail.color()));
                CoreTests.eq(h, Fx2.Material.VOID, trail.material(), "violet inside too, a ray of light is white there");
                Vec3 hand = trail.from().subtract(p.getEyePosition());
                h.assertTrue(hand.length() < 1.2 && (off ? hand.x > 0.1 : hand.x < -0.1) && hand.y < 0, "from the hand that shot (it looks south): " + hand);
                h.assertTrue(target.getBoundingBox().inflate(0.31).contains(trail.to()), "to the target: " + trail.to());
                CoreTests.eq(h, 2, heard.size(), "heard twice");
                h.assertTrue(heard.get(0).distanceTo(p.position()) < 2 && heard.get(1).distanceTo(target.position()) < 2.5, "at the shooter and at the target: " + heard);
                a.discard();
            }
            int before = PlayerFx.sentBy(p).size();
            heard.clear();
            h.assertFalse(jumped(p, ShotTestKit.shoot(h, p, weapon(SetId.IMPERIAL, WeaponKind.BOW, 5))), "within the timer");
            h.assertTrue(PlayerFx.sentBy(p).size() == before && heard.isEmpty(), "a plain shot has neither");
        } finally {
            NeoForge.EVENT_BUS.unregister(listen);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** On arrival it is an arrow like any other: a boss's raised ward sends it back. A boss in a scene, which nothing can hurt, is no target. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BOSS)
    public static void aWardReflectsTheEnderArrow(GameTestHelper h) {
        ServerPlayer p = enderArcher(h);
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 11));
        look(p, boss);
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 5);
        BossClock clock = BossClock.of(h, boss);
        clock.at(3, () -> {
            h.assertTrue(boss.inScene(), "its intro runs");
            h.assertFalse(jumps(h, p, bow), "in its intro it is no target");
            boss.skipIntro();
            boss.setNoAi(true);
        });
        clock.at(6, () -> {
            try {
                look(p, boss);
                h.assertTrue(boss.ai().raiseWard(), "the ward rises");
                float health = boss.getHealth();
                ShotTestKit.forget(p);
                AbstractArrow a = ShotTestKit.shoot(h, p, bow);
                h.assertTrue(jumped(p, a), "it jumps to a warded boss");
                Vec3 way = a.getDeltaMovement();
                ShotTestKit.tick(a);
                h.assertTrue(a.getOwner() == boss && Shot.of(a) == null && a.getDeltaMovement().dot(way) < 0, "the ward sends it back as the boss's own");
                CoreTests.eq(h, health, boss.getHealth(), "the boss's health");
                a.discard();
            } finally {
                ShotTestKit.arrows(h, p).forEach(Entity::discard);
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ players

    /**
     * Between two players it is as with the sword: one they may fight is slowed, burned and thrown; an ally is hit by no
     * element, no star and no Ender Arrow: the arrow flies through. The star and Storm's arc hurt no player at all. A batch of its
     * own: all test players have one name, so its team would make allies of another test's for as long as it runs.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ALLIES)
    public static void alliesAreSpared(GameTestHelper h) {
        ServerPlayer p = enderArcher(h), other = ShotTestKit.dummy(Bosses2Tests.survivalPlayer(h, AT));
        LivingEntity husk = ShotTestKit.dummy(h, new Vec3(7.5, 2, 9));
        Bosses2Tests.hurtable(p);
        Bosses2Tests.hurtable(other);
        Scoreboard board = h.getLevel().getScoreboard();
        PlayerTeam team = board.getPlayerTeam("d1_allies") != null ? board.getPlayerTeam("d1_allies") : board.addPlayerTeam("d1_allies");
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 1);
        float[] mate = {0};
        try {
            team.setAllowFriendlyFire(false);
            ShotTestKit.withPvp(h, () -> {
                look(p, other);
                AbstractArrow a = ShotTestKit.shoot(h, p, bow);
                h.assertTrue(jumped(p, a), "an enemy player is a target");
                h.assertTrue(lost(a, other) > 0 && other.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && other.getRemainingFireTicks() > 0, "and is slowed and burned");
                other.removeAllEffects();
                other.clearFire();
                other.setHealth(1000);
                board.addPlayerToTeam(p.getScoreboardName(), team);
                board.addPlayerToTeam(other.getScoreboardName(), team);
                husk.setPos(husk.position().add(5, 0, 0)); // out of the way: nothing but the ally in sight
                ShotTestKit.forget(p);
                a = ShotTestKit.shoot(h, p, bow);
                h.assertFalse(jumped(p, a), "an ally is no target");
                ShotTestKit.hit(a, other, new Vec3(0, 0, 3));
                h.assertTrue(other.getHealth() == 1000 && !other.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && other.getRemainingFireTicks() <= 0 && Shot.of(a).struck().isEmpty(),
                        "the arrow flies through an ally: " + other.getHealth());
                a.discard();
                // A star and an arc right beside the ally: called by a monster they stand next to.
                husk.setPos(other.position().add(0, 0, 1));
                WeaponAbilities.alwaysArc = true;
                try {
                    ShotTestKit.forget(p);
                    CoreTests.eq(h, 1, stars(h, husk.position(), () -> ShotTestKit.damage(ShotTestKit.shoot(h, p, bow), husk)), "a star beside the ally");
                    ShotTestKit.damage(ShotTestKit.shoot(h, p, titan(WeaponKind.BOW, Element.STORM, 5)), husk);
                } finally {
                    WeaponAbilities.alwaysArc = false;
                }
                CoreTests.eq(h, 1000f, other.getHealth(), "no arc on the ally");
                mate[0] = husk.getHealth();
                husk.invulnerableTime = 0;
                husk.clearFire();
            });
        } catch (RuntimeException | Error e) {
            board.removePlayerTeam(team);
            ShotTestKit.done(h, p, other);
            throw e;
        }
        h.runAfterDelay(13, () -> {
            try {
                h.assertTrue(husk.getHealth() < mate[0], "the star landed on the monster");
                CoreTests.eq(h, 1000f, other.getHealth(), "and not on the ally beside it");
            } finally {
                board.removePlayerTeam(team);
                ShotTestKit.done(h, p, other);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ resonance

    /** What each of these stacks has gained in resonance since it was made. */
    private static List<Integer> gained(ItemStack... stacks) {
        return Arrays.stream(stacks).map(Stages::resonance).toList();
    }

    private static void kill(GameTestHelper h, AbstractArrow a) {
        LivingEntity victim = h.spawnWithNoFreeWill(EntityType.HUSK, AT); // 20 health: 7 resonance
        victim.setHealth(1);
        ShotTestKit.hit(a, victim, new Vec3(0, 0, 3));
        h.assertTrue(victim.isDeadOrDying(), "the arrow kills");
        victim.discard();
    }

    /**
     * An arrow's kill feeds the weapon it came from, in the main hand, the off hand or the inventory, and never the sword
     * held by then; none when it is gone. A swing's kill feeds the held sword, a vanilla bow's arrow nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void anArrowsKillFeedsItsWeapon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            for (WeaponKind kind : RANGED) {
                ItemStack bow = titan(kind, Element.FROST, 1), sword = titan(WeaponKind.SWORD, Element.FROST, 1);
                kill(h, ShotTestKit.shoot(h, p, bow));
                CoreTests.eq(h, 7, Stages.resonance(bow), kind.key + " in the main hand");

                AbstractArrow a = offHand(h, p, bow);
                BuildTestKit.hold(p, sword);
                kill(h, a);
                CoreTests.eq(h, List.of(14, 0), gained(bow, sword), kind.key + " in the off hand, a sword in the main hand");

                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                a = ShotTestKit.shoot(h, p, bow);
                AbstractArrow late = ShotTestKit.shoot(h, p, bow);
                BuildTestKit.hold(p, sword);
                p.getInventory().setItem(20, bow);
                kill(h, a);
                CoreTests.eq(h, List.of(21, 0), gained(bow, sword), kind.key + " in the inventory");

                p.getInventory().setItem(20, ItemStack.EMPTY);
                kill(h, late);
                CoreTests.eq(h, List.of(21, 0), gained(bow, sword), kind.key + " gone: nothing is fed");
            }
            ItemStack sword = titan(WeaponKind.SWORD, Element.FROST, 1), bow = titan(WeaponKind.BOW, Element.FROST, 1);
            AbstractArrow plain = ShotTestKit.shoot(h, p, new ItemStack(Items.BOW));
            BuildTestKit.hold(p, bow);
            kill(h, plain);
            CoreTests.eq(h, 0, Stages.resonance(bow), "a vanilla bow's arrow feeds nothing");
            BuildTestKit.hold(p, sword);
            LivingEntity victim = h.spawnWithNoFreeWill(EntityType.HUSK, AT);
            victim.setHealth(1);
            BuildTestKit.meleeHit(p, victim, 10);
            CoreTests.eq(h, 7, Stages.resonance(sword), "a swing's kill feeds the sword");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Of several alike only the one that shot is fed: the very stack, however much the others hold and however many one bolt
     * or one Multishot kills. Never two for one kill.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void onlyTheBowThatShotIsFed(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            ItemStack shot = titan(WeaponKind.CROSSBOW, Element.FROST, 1);
            ShotTestKit.enchant(h, shot, Enchantments.PIERCING, 4);
            ItemStack twin = shot.copy(), third = shot.copy(), full = shot.copy();
            full.set(Stages.RESONANCE.get(), 300);
            AbstractArrow a = ShotTestKit.shoot(h, p, shot), b = ShotTestKit.shoot(h, p, shot);
            p.setItemInHand(InteractionHand.OFF_HAND, twin);
            p.getInventory().setItem(20, third);
            kill(h, a);
            kill(h, a);
            CoreTests.eq(h, List.of(14, 0, 0), gained(shot, twin, third), "two kills of one bolt, two like it in the off hand and the inventory");
            BuildTestKit.hold(p, full);
            p.getInventory().setItem(21, shot);
            kill(h, b);
            CoreTests.eq(h, List.of(21, 0, 0, 300), gained(shot, twin, third, full), "put away for a fuller one before the next bolt landed");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * A click in the inventory makes another stack of the bow: then the one like the arrow's copy that has the least
     * resonance not below it, of equal ones the first in the order main hand, off hand, inventory. Never one of another
     * element, stage, set, kind or enchantment, nor one with less resonance.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void aMovedBowIsFedOnce(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            ItemStack shot = titan(WeaponKind.BOW, Element.FROST, 1);
            AbstractArrow a = ShotTestKit.shoot(h, p, shot), b = ShotTestKit.shoot(h, p, shot), c = ShotTestKit.shoot(h, p, shot);
            ItemStack main = shot.copy(), off = shot.copy(), bag = shot.copy();
            BuildTestKit.hold(p, main);
            p.setItemInHand(InteractionHand.OFF_HAND, off);
            p.getInventory().setItem(20, bag);
            kill(h, a);
            CoreTests.eq(h, List.of(7, 0, 0, 0), gained(main, off, bag, shot), "three equal ones: the main hand's");
            BuildTestKit.hold(p, new ItemStack(Items.STICK));
            kill(h, b);
            CoreTests.eq(h, List.of(7, 7, 0, 0), gained(main, off, bag, shot), "two equal ones: the off hand's");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            kill(h, c);
            CoreTests.eq(h, List.of(7, 7, 7, 0), gained(main, off, bag, shot), "one: the inventory's");

            p.getInventory().clearContent();
            shot = titan(WeaponKind.BOW, Element.FROST, 1);
            shot.set(Stages.RESONANCE.get(), 100);
            a = ShotTestKit.shoot(h, p, shot);
            ItemStack moved = shot.copy(), full = shot.copy(), less = shot.copy();
            full.set(Stages.RESONANCE.get(), 300);
            less.set(Stages.RESONANCE.get(), 99);
            moved.setDamageValue(moved.getDamageValue() + 5);
            BuildTestKit.hold(p, full);
            p.setItemInHand(InteractionHand.OFF_HAND, less);
            p.getInventory().setItem(20, moved);
            kill(h, a);
            CoreTests.eq(h, List.of(107, 300, 99), gained(moved, full, less), "the one with the arrow's resonance, more worn by now");

            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.getInventory().clearContent();
            a = ShotTestKit.shoot(h, p, titan(WeaponKind.BOW, Element.FROST, 1));
            List<ItemStack> others = List.of(titan(WeaponKind.BOW, Element.MAGMA, 1), titan(WeaponKind.BOW, Element.FROST, 2), titan(WeaponKind.CROSSBOW, Element.FROST, 1),
                    weapon(SetId.IMPERIAL, WeaponKind.BOW, 1), ShotTestKit.enchant(h, titan(WeaponKind.BOW, Element.FROST, 1), Enchantments.POWER, 1), new ItemStack(Items.BOW));
            for (int i = 0; i < others.size(); i++) p.getInventory().setItem(i, others.get(i));
            kill(h, a);
            CoreTests.eq(h, List.of(0, 0, 0, 0, 0, 0), gained(others.toArray(ItemStack[]::new)), "only others left: nothing is fed");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** What an arrow's falling star or arc kills feeds the arrow's bow too, not the sword held by then. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void anAbilitysKillFeedsTheBow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 1), storm = titan(WeaponKind.BOW, Element.STORM, 1), sword = weapon(SetId.VOID, WeaponKind.SWORD, 1);
        LivingEntity target = ShotTestKit.dummy(h, AT), beside = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(8.7, 2, 7.5));
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, storm);
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(20, storm);
            LivingEntity struck = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(7.5, 2, 9.5));
            struck.setHealth(1);
            beside.setHealth(1);
            WeaponAbilities.alwaysArc = true;
            try {
                ShotTestKit.damage(a, target);
            } finally {
                WeaponAbilities.alwaysArc = false;
            }
            h.assertTrue(struck.isDeadOrDying() && beside.isDeadOrDying(), "the arc kills both");
            CoreTests.eq(h, List.of(14, 0), gained(storm, sword), "the arc's kills");
            beside.discard();

            a = ShotTestKit.shoot(h, p, bow);
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(20, bow);
            ShotTestKit.forget(p);
            ShotTestKit.damage(a, target);
        } catch (RuntimeException | Error e) {
            ShotTestKit.done(h, p);
            throw e;
        }
        LivingEntity under = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(8.7, 2, 7.5));
        under.setHealth(1);
        h.runAfterDelay(13, () -> {
            try {
                h.assertTrue(under.isDeadOrDying(), "the star kills the one beside the target");
                CoreTests.eq(h, List.of(7, 0), gained(bow, sword), "the star's kill");
            } finally {
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /**
     * Whatever an arrow sets off feeds its bow, whichever way it hurts: a side hit, magic or a blow. Without an arrow a side hit
     * feeds the weapon in the hand.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void whatAnArrowSetsOffFeedsTheBow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ItemStack bow = titan(WeaponKind.BOW, Element.FROST, 1), sword = titan(WeaponKind.SWORD, Element.FROST, 1);
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, bow);
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(20, bow);
            Resonance.byArrow(a, () -> SideHits.hit(p, weak(h, AT), 50));
            CoreTests.eq(h, List.of(7, 0), gained(bow, sword), "a side hit");
            Resonance.byArrow(a, () -> weak(h, AT).hurt(p.damageSources().indirectMagic(p, p), 50));
            CoreTests.eq(h, List.of(14, 0), gained(bow, sword), "magic");
            Resonance.byArrow(a, () -> weak(h, AT).hurt(p.damageSources().playerAttack(p), 50));
            CoreTests.eq(h, List.of(21, 0), gained(bow, sword), "a blow");
            SideHits.hit(p, weak(h, AT), 50);
            CoreTests.eq(h, List.of(21, 7), gained(bow, sword), "a side hit of no arrow");
            Resonance.byArrow(a, () -> Resonance.byArrow(null, () -> SideHits.hit(p, weak(h, AT), 50)));
            CoreTests.eq(h, List.of(21, 14), gained(bow, sword), "one of the player's own inside");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** What the held weapon's own parts kill on a kill feeds that weapon, also when an arrow's side hit did the kill. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void whatTheHeldWeaponsPartKillsFeedsIt(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        ItemStack bow = titan(WeaponKind.BOW, Element.FROST, 1), sword = BuildTestKit.sockets(titan(WeaponKind.SWORD, Element.FROST, 1), "frost_titan");
        LivingEntity[] next = {null};
        SocketPower burst = new SocketPower() {
            @Override
            public void kill(ServerPlayer by, LivingEntity victim, int n) {
                LivingEntity beside = next[0];
                next[0] = null;
                if (beside != null) SideHits.hit(by, beside, 50);
            }
        };
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, bow);
            BuildTestKit.hold(p, sword);
            p.getInventory().setItem(20, bow);
            BuildTestKit.withPower(PowerId.FROST_TITAN_WEAPON, burst, () -> {
                LivingEntity beside = next[0] = weak(h, new Vec3(9.5, 2, 7.5));
                Resonance.byArrow(a, () -> SideHits.hit(p, weak(h, AT), 50));
                h.assertTrue(beside.isDeadOrDying(), "the sword's part kills too");
                CoreTests.eq(h, List.of(7, 7), gained(bow, sword), "the arrow's kill to the bow, the one of the sword's part to the sword");
                next[0] = weak(h, new Vec3(9.5, 2, 7.5));
                BuildTestKit.meleeHit(p, weak(h, AT), 50);
                CoreTests.eq(h, List.of(7, 21), gained(bow, sword), "a swing's kill and its part's");
            });
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A husk with 1 health left: a kill is worth 7 resonance. */
    private static LivingEntity weak(GameTestHelper h, Vec3 at) {
        LivingEntity e = h.spawnWithNoFreeWill(EntityType.HUSK, at);
        e.setHealth(1);
        return e;
    }

    /** A boss's death feeds the weapon in everyone's main hand, whoever's arrow killed it, as before. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BOSS)
    public static void aBossFeedsTheHeldWeapon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 11));
        boss.skipIntro();
        boss.setNoAi(true);
        BossClock.of(h, boss).at(2, () -> {
            try {
                ItemStack bow = titan(WeaponKind.BOW, Element.FROST, 1), sword = weapon(SetId.STELLAR, WeaponKind.SWORD, 1);
                AbstractArrow a = ShotTestKit.shoot(h, p, bow);
                BuildTestKit.hold(p, sword);
                p.getInventory().setItem(20, bow);
                boss.setHealth(0.5f);
                ShotTestKit.hit(a, boss, new Vec3(0, 0, 3));
                h.assertTrue(boss.isDeadOrDying(), "the arrow kills the boss");
                h.assertTrue(Stages.resonance(sword) > 0, "the sword in the hand: " + Stages.resonance(sword));
                CoreTests.eq(h, 0, Stages.resonance(bow), "the bow in the inventory");
            } finally {
                ShotTestKit.arrows(h, p).forEach(Entity::discard);
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the gear score

    private static double offense(GameTestHelper h, ServerPlayer p, CelestialBoss boss, ItemStack... hotbar) {
        p.getInventory().clearContent();
        for (int i = 0; i < hotbar.length; i++) p.getInventory().setItem(8 - i, hotbar[i]);
        p.getInventory().selected = 0;
        return GearScore.offense(p, boss);
    }

    /**
     * A bow or crossbow on the hotbar counts with what it deals a second at stage I: its full shot, one every 22 ticks for a
     * bow and every 33 for a crossbow. In the off hand, where it shoots as well, it counts the same; a sword there does not.
     * Beside the set's sword it changes nothing, in any set, wherever it is.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void theGearScoreCountsBows(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, AT);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        int[] arrow = {13, 15, 16, 17, 20}, bolt = {18, 20, 22, 24, 28}, swords = {9, 10, 11, 12, 14};
        try {
            for (SetId set : SetId.values()) {
                int i = set.ordinal();
                ItemStack bow = weapon(set, WeaponKind.BOW, 1), crossbow = weapon(set, WeaponKind.CROSSBOW, 1), sword = weapon(set, WeaponKind.SWORD, 1);
                GearScoreTests.near(h, arrow[i] * 20 / 22.0, offense(h, p, boss, bow), 1e-3, set.key + " bow alone");
                GearScoreTests.near(h, bolt[i] * 20 / 33.0, offense(h, p, boss, crossbow), 1e-3, set.key + " crossbow alone");
                GearScoreTests.near(h, swords[i] * 1.6, offense(h, p, boss, sword), 1e-3, set.key + " sword alone");
                GearScoreTests.near(h, swords[i] * 1.6, offense(h, p, boss, sword, bow, crossbow), 1e-3, set.key + " sword beside both");
                p.getInventory().clearContent();
                p.setItemInHand(InteractionHand.OFF_HAND, sword);
                GearScoreTests.near(h, 2, GearScore.offense(p, boss), 1e-3, set.key + " sword in the off hand: not on the hotbar");
                for (ItemStack s : new ItemStack[]{bow, crossbow}) {
                    double want = s == bow ? arrow[i] * 20 / 22.0 : bolt[i] * 20 / 33.0;
                    p.getInventory().clearContent();
                    p.setItemInHand(InteractionHand.OFF_HAND, s);
                    BuildTestKit.apply(p);
                    GearScoreTests.near(h, want, GearScore.offense(p, boss), 1e-3, s + " in the off hand: as on the hotbar");
                    p.getInventory().setItem(3, sword);
                    GearScoreTests.near(h, Math.max(want, swords[i] * 1.6), GearScore.offense(p, boss), 1e-3, s + " in the off hand, the set's sword on the hotbar");
                    h.assertTrue(swords[i] * 1.6 > want, set.key + ": the sword is worth more");
                }
                p.getInventory().clearContent();
                BuildTestKit.apply(p);
                ItemStack evolved = BuildTestKit.sockets(BuildTestKit.at(bow.getItem(), 5), "first_ascendant", "sun_herald");
                GearScoreTests.near(h, arrow[i] * 20 / 22.0, offense(h, p, boss, evolved), 1e-3, set.key + " bow at stage V with sockets: as at stage I");
                if (set == SetId.TITAN) evolved.set(Titans.ELEMENT.get(), Element.MAGMA);
                Consumables.applyOil(evolved, h.getLevel().getGameTime());
                GearScoreTests.near(h, arrow[i] * 20 / 22.0, offense(h, p, boss, evolved), 1e-3, set.key + " bow oiled, of the boss's weakness: as without");
            }
            GearScoreTests.near(h, 2, offense(h, p, boss, new ItemStack(Items.BOW)), 1e-3, "a vanilla bow: the fist, as before");
        } finally {
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Enchantments count at their worth on an arrow, Celestial Bane once; so do Quick Charge and an armour set's own bonuses,
     * as with a sword; constellations and Strength do not.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void theGearScoreOfAnEnchantedBow(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, AT);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        try {
            for (int lvl : new int[]{1, 5}) {
                double bane = 2.5 * lvl;
                GearScoreTests.near(h, (13 + bane * 1.45) * 20 / 22.0, offense(h, p, boss, ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.BOW, 1), Enchants.CELESTIAL_BANE, lvl)),
                        1e-3, "a bow with Bane " + lvl);
                GearScoreTests.near(h, (18 + bane * 2) * 20 / 33.0, offense(h, p, boss, ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.CROSSBOW, 1), Enchants.CELESTIAL_BANE, lvl)),
                        1e-3, "a crossbow with Bane " + lvl);
            }
            GearScoreTests.near(h, 18 * 20 / 22.0, offense(h, p, boss, ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.BOW, 1), Enchantments.POWER, 5)), 1e-3, "a bow with Power V");
            GearScoreTests.near(h, 18 * 20 / 25.0, offense(h, p, boss, ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.CROSSBOW, 1), Enchantments.QUICK_CHARGE, 3)), 1e-3,
                    "a crossbow with Quick Charge III");

            ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 1), crossbow = weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 1);
            ShotTests.ascend(p);
            GearScoreTests.near(h, (20 + 6 * 1.45) * 20 / 18.0, offense(h, p, boss, bow), 1e-3, "a bow in Ascendant armour: +6 in sword hits, drawn in 16 ticks");
            GearScoreTests.near(h, (28 + 6 * 2) * 20 / 27.0, offense(h, p, boss, crossbow), 1e-3, "a crossbow there: loaded in 24");
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.OFF_HAND, bow);
            GearScoreTests.near(h, (20 + 6 * 1.45) * 20 / 18.0, GearScore.offense(p, boss), 1e-3, "the bow in the off hand there");
            double sword = offense(h, p, boss, weapon(SetId.ASCENDANT, WeaponKind.SWORD, 1));
            GearScoreTests.near(h, sword, offense(h, p, boss, weapon(SetId.ASCENDANT, WeaponKind.SWORD, 1), bow, crossbow), 1e-3, "there too the sword is worth more");
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) p.setItemSlot(slot, ItemStack.EMPTY);
            BuildTestKit.apply(p);

            Constellations.Entry c = Constellations.ALL.stream().filter(x -> x.attribute().is(Attributes.ATTACK_DAMAGE)).findFirst().orElseThrow();
            p.getAttribute(Attributes.ATTACK_DAMAGE).addTransientModifier(new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "constellation_" + c.key()), c.amount(), c.op()));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 1));
            GearScoreTests.near(h, 20 * 20 / 22.0, offense(h, p, boss, bow), 1e-3, "a constellation and Strength count for no bow");
        } finally {
            boss.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the tooltip

    private static List<String> lines(ItemStack s) {
        List<Component> lines = new ArrayList<>();
        WeaponTooltip.append(s, lines, TooltipFlag.NORMAL);
        List<String> keys = new ArrayList<>();
        for (Component line : lines) for (Component part : line.getSiblings()) {
            if (part.getContents() instanceof TranslatableContents t && t.getKey().startsWith("tooltip.celestialascent.ability.")) {
                keys.add(t.getKey().substring("tooltip.celestialascent.ability.".length()) + Arrays.stream(t.getArgs()).map(RangedAbilityTests::shown).toList());
            }
        }
        return keys;
    }

    private static String shown(Object arg) {
        return arg instanceof Component c && c.getContents() instanceof TranslatableContents t ? t.getArgs()[0] + "." + t.getArgs()[1] : String.valueOf(arg);
    }

    /** The tooltip says what the ability does on arrows, with its own numbers: the Ender Arrow's reach, a full shot's star, half the healing. */
    @GameTest(template = CoreTests.FLOOR, batch = ABILITIES)
    public static void theTooltipOfABow(GameTestHelper h) {
        for (WeaponKind kind : RANGED) {
            CoreTests.eq(h, List.of("frost[3]"), lines(titan(kind, Element.FROST, 1)), kind.key + " of Frost");
            CoreTests.eq(h, List.of("tide[1, 2]"), lines(titan(kind, Element.TIDE, 1)), kind.key + " of Tide");
            CoreTests.eq(h, List.of("storm[20, 2, 30]"), lines(titan(kind, Element.STORM, 1)), kind.key + " of Storm");
            CoreTests.eq(h, List.of("magma[4]"), lines(titan(kind, Element.MAGMA, 1)), kind.key + " of Magma");
            CoreTests.eq(h, List.of("ender_arrow[24, 8]"), lines(weapon(SetId.IMPERIAL, kind, 1)), "the Imperial " + kind.key);
            CoreTests.eq(h, List.of("falling_star_shot[4, 3]"), lines(weapon(SetId.STELLAR, kind, 1)), "the Stellar " + kind.key);
            CoreTests.eq(h, List.of("void[20, 2.5]"), lines(weapon(SetId.VOID, kind, 1)), "the Void " + kind.key);
            CoreTests.eq(h, List.of("frost[3]", "magma[4]", "ender_arrow[24, 8]", "falling_star_shot_any[4, 3]", "void[20, 2.5]"), lines(weapon(SetId.ASCENDANT, kind, 1)),
                    "the Ascendant " + kind.key);
        }
        CoreTests.eq(h, List.of("ender_strike[6, 8]"), lines(weapon(SetId.IMPERIAL, WeaponKind.SWORD, 1)), "the sword's stays");
        CoreTests.eq(h, List.of("void[20, 5]"), lines(weapon(SetId.VOID, WeaponKind.SWORD, 1)), "the Void sword's too");
        h.succeed();
    }
}
