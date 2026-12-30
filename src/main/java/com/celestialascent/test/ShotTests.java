package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.progress.Constellations;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import com.celestialascent.weapons.ranged.ShotDamage;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A shot of the mod's bows and crossbows: its exact damage by set and stage, whatever its speed, distance, arrow or the
 * shooter's hands do; what an arrow remembers of its shot, and when it forgets it; the draw and load times.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ShotTests {
    private ShotTests() {}

    static final String SHOT = "d1_shot", SHOT_BOSS = "d1_shot_boss";
    private static final List<WeaponKind> RANGED = RangedItemTests.RANGED;
    private static final Vec3 AT = new Vec3(7.5, 2, 7.5);

    static ItemStack weapon(SetId set, WeaponKind kind, int stage) {
        return BuildTestKit.at(RangedItemTests.item(set, kind), stage);
    }

    /** The full Ascendant armour, applied. */
    static void ascend(ServerPlayer p) {
        BuildTestKit.wear(p, new ItemStack(Abyss.ASC_HELMET.get()), new ItemStack(Abyss.ASC_CHESTPLATE.get()), new ItemStack(Abyss.ASC_LEGGINGS.get()),
                new ItemStack(Abyss.ASC_BOOTS.get()));
        BuildTestKit.apply(p);
    }

    // ------------------------------------------------------------------ the damage

    /** A full shot deals its table's number to the point, by set and stage, after 5, 20 and 50 blocks of flight. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aFullShotsExactDamage(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        List<String> wrong = new ArrayList<>();
        try {
            for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) for (int stage = 1; stage <= 5; stage++) for (int blocks : new int[]{5, 20, 50}) {
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(set, kind, stage));
                float dealt = ShotTestKit.damage(a, target, ShotTestKit.after(a.getDeltaMovement(), blocks));
                if (dealt != RangedValues.damage(set, kind, stage)) wrong.add(set.key + " " + kind.key + " " + stage + " after " + blocks + " blocks: " + dealt);
                h.assertTrue(a.isRemoved(), "the arrow ends in what it hit");
            }
            CoreTests.eq(h, List.of(), wrong, "shots off their table");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * An arrow from a half-drawn bow deals its share (BowItem.getPowerForTime) of the whole damage, enchantments and set
     * bonuses with it, so weak shots in a row are worth no more than in vanilla; at least 1.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aHalfDrawDealsItsShare(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (SetId set : SetId.values()) for (int held : new int[]{3, 10, 19}) {
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(set, WeaponKind.BOW, 3), InteractionHand.MAIN_HAND, held, new ItemStack(Items.ARROW)).get(0);
                Shot shot = Shot.of(a);
                h.assertTrue(shot != null && !shot.full() && !a.isCritArrow(), "after " + held + " ticks: no full shot");
                GearScoreTests.near(h, BowItem.getPowerForTime(held), shot.power(), 1e-6, "its power after " + held + " ticks");
                float want = Math.round(RangedValues.damage(set, WeaponKind.BOW, 3) * BowItem.getPowerForTime(held));
                CoreTests.eq(h, want, ShotTestKit.damage(a, target), set.key + " bow after " + held + " ticks");
            }
            ascend(p);
            ItemStack s = ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.BOW, 1), Enchantments.POWER, 5);
            AbstractArrow a = ShotTestKit.shoot(h, p, s, InteractionHand.MAIN_HAND, 8, new ItemStack(Items.ARROW)).get(0); // 16 ticks are a full draw here
            CoreTests.eq(h, 11f, ShotTestKit.damage(a, target), "(13 + 5 of Power + 8.7 of the set) x 0.417");
            a = ShotTestKit.shoot(h, p, new ItemStack(Weapons.get(SetId.TITAN, WeaponKind.BOW).get()), InteractionHand.MAIN_HAND, 3, new ItemStack(Items.ARROW)).get(0);
            new Shot(0.001f, false, false, true, false, Vec3.ZERO).put(a);
            CoreTests.eq(h, 1f, ShotTestKit.damage(a, target), "never less than 1");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** The speed decides nothing: three times as fast, or falling onto the target at next to none, the same damage. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void theSpeedChangesNothing(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (WeaponKind kind : RANGED) for (boolean power : new boolean[]{false, true}) {
                ItemStack s = weapon(SetId.TITAN, kind, 1);
                if (power) ShotTestKit.enchant(h, s, Enchantments.POWER, 5);
                float want = RangedValues.damage(SetId.TITAN, kind, 1) + (power ? 5 : 0);
                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                CoreTests.eq(h, want, ShotTestKit.damage(a, target, new Vec3(0, 0, a.getDeltaMovement().length() * (power ? 2 : 3))), kind.key + ", two or three times as fast");
                for (double v : new double[]{1, 0.05, 0.001}) {
                    a = ShotTestKit.shoot(h, p, s);
                    CoreTests.eq(h, want, ShotTestKit.damage(a, target, new Vec3(0, -v, 0)), kind.key + " falling at " + v + " a tick");
                    h.assertTrue(a.getBaseDamage() >= 0 && Double.isFinite(a.getBaseDamage()), kind.key + " at " + v + ": base damage " + a.getBaseDamage());
                }
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A bolt that pierces deals its full number to the second creature too; only the first is its main target. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aPiercedSecondTargetGetsTheFullNumber(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity near = ShotTestKit.dummy(h, new Vec3(7.5, 2, 4.5)), far = ShotTestKit.dummy(h, new Vec3(7.5, 2, 9.5));
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(SetId.STELLAR, WeaponKind.CROSSBOW, 2), Enchantments.PIERCING, 2));
            for (int i = 0; i < 4; i++) a.tick();
            CoreTests.eq(h, List.of(24f, 24f), List.of(1000 - near.getHealth(), 1000 - far.getHealth()), "both lose the bolt's 24");
            Shot shot = Shot.of(a);
            h.assertTrue(shot != null, "it is still the shot's bolt");
            CoreTests.eq(h, Optional.of(near.getUUID()), shot.struck(), "the first creature it hit");
            h.assertTrue(shot.main(near) && !shot.main(far), "the first alone is its main target");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Saved and loaded in flight, before and after it pierced something, an arrow is the same shot and deals the same. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anArrowSurvivesAReload(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity near = ShotTestKit.dummy(h, new Vec3(7.5, 2, 4.5)), far = ShotTestKit.dummy(h, new Vec3(7.5, 2, 9.5));
        try {
            p.setShiftKeyDown(true);
            AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(SetId.VOID, WeaponKind.CROSSBOW, 4), Enchantments.PIERCING, 3));
            Shot shot = Shot.of(a);
            CoreTests.eq(h, new Shot(1, true, false, true, true, a.position()), shot, "what it remembers");
            GearScoreTests.near(h, 0, a.position().distanceTo(p.getEyePosition()), 0.2, "it left the weapon at the shooter's eyes");
            a = reload(h, a);
            CoreTests.eq(h, shot, Shot.of(a), "the same after a reload");
            CoreTests.eq(h, 32f, ShotTestKit.damage(a, near, new Vec3(0, 0, 3)), "its damage after the reload");
            a = reload(h, a);
            h.assertTrue(Shot.of(a).landed(), "after another it knows that its main hit has landed");
            CoreTests.eq(h, Optional.of(near.getUUID()), Shot.of(a).struck(), "and whom it hit");
            CoreTests.eq(h, 32f, ShotTestKit.damage(a, far, new Vec3(0, 0, 1)), "the second target's damage");
            h.assertTrue(Shot.of(a).main(near) && !Shot.of(a).main(far), "its main target stays the first");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    private static AbstractArrow reload(GameTestHelper h, AbstractArrow a) {
        CompoundTag tag = new CompoundTag();
        h.assertTrue(a.save(tag), "the arrow is saved");
        a.discard();
        AbstractArrow b = (AbstractArrow) EntityType.loadEntityRecursive(tag, h.getLevel(), e -> e);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    /** The bow the arrow came from decides, not what the shooter holds when it lands: a sword, or another bow. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void theArrowKeepsItsOwnWeapon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            ItemStack sword = ShotTestKit.enchant(h, weapon(SetId.ASCENDANT, WeaponKind.SWORD, 5), Enchantments.SHARPNESS, 5);
            for (ItemStack then : List.of(sword, weapon(SetId.ASCENDANT, WeaponKind.BOW, 5), ItemStack.EMPTY)) {
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.BOW, 2));
                BuildTestKit.hold(p, then);
                BuildTestKit.apply(p);
                CoreTests.eq(h, 15f, ShotTestKit.damage(a, target), "a titan bow's arrow with " + then + " in hand");
            }
            AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.CROSSBOW, 2));
            CoreTests.removePlayers(h, p);
            CoreTests.eq(h, 20f, ShotTestKit.damage(a, target), "a bolt whose shooter has left the game");
            a.discard();
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Spectral and tipped arrows deal the weapon's damage and keep their own effect. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void spectralAndTippedArrows(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        ItemStack tipped = net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.TIPPED_ARROW, net.minecraft.world.item.alchemy.Potions.SLOWNESS);
        try {
            for (WeaponKind kind : RANGED) for (ItemStack ammo : List.of(new ItemStack(Items.SPECTRAL_ARROW), tipped)) {
                ItemStack s = weapon(SetId.IMPERIAL, kind, 5);
                AbstractArrow a = ShotTestKit.shoot(h, p, s, InteractionHand.MAIN_HAND, ShotTestKit.fullTicks(p, s), ammo).get(0);
                CoreTests.eq(h, (float) RangedValues.damage(SetId.IMPERIAL, kind, 5), ShotTestKit.damage(a, target), kind.key + " with " + ammo);
                h.assertTrue(target.hasEffect(ammo == tipped ? MobEffects.MOVEMENT_SLOWDOWN : MobEffects.GLOWING), kind.key + " with " + ammo + ": its effect");
                target.removeAllEffects();
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Shot from the off hand an arrow deals its own weapon's damage too, and it has its main target. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anOffHandShot(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (WeaponKind kind : RANGED) {
                BuildTestKit.hold(p, ShotTestKit.enchant(h, weapon(SetId.ASCENDANT, WeaponKind.SWORD, 5), Enchantments.SHARPNESS, 5));
                BuildTestKit.apply(p);
                ItemStack s = ShotTestKit.enchant(h, weapon(SetId.VOID, kind, 1), Enchantments.PIERCING, 1);
                AbstractArrow a = ShotTestKit.shoot(h, p, s, InteractionHand.OFF_HAND, ShotTestKit.fullTicks(p, s), new ItemStack(Items.ARROW)).get(0);
                h.assertFalse(Shot.of(a).mainHand(), kind.key + ": from the off hand");
                CoreTests.eq(h, (float) RangedValues.damage(SetId.VOID, kind, 1), ShotTestKit.damage(a, target), kind.key + ": its own damage");
                h.assertTrue(Shot.of(a).main(target), kind.key + ": its main target");
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                a = ShotTestKit.shoot(h, p, s);
                h.assertTrue(Shot.of(a).mainHand(), kind.key + ": from the main hand");
                a.discard();
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A bolt deals three quarters to a player, the shooter included (a half up), an arrow everything. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aBoltOnAPlayer(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), other = ShotTestKit.dummy(Bosses2Tests.survivalPlayer(h, AT));
        Bosses2Tests.hurtable(p);
        Bosses2Tests.hurtable(other);
        ShotTestKit.dummy(p);
        try {
            ShotTestKit.withPvp(h, () -> {
                for (int stage = 1; stage <= 5; stage++) {
                    int bolt = 18 + 2 * (stage - 1);
                    AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.CROSSBOW, stage));
                    CoreTests.eq(h, (float) Math.floor(bolt * 0.75 + 0.5), ShotTestKit.damage(a, other), "a bolt of " + bolt + " on a player");
                }
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.BOW, 1));
                CoreTests.eq(h, 13f, ShotTestKit.damage(a, other), "an arrow on a player");
                a = ShotTestKit.shoot(h, p, weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 5));
                a.setPos(p.position().add(4, 1, 2)); // it has left the shooter behind: before that it could not hit them
                a.tick();
                CoreTests.eq(h, 27f, ShotTestKit.damage(a, p, new Vec3(0, 0, -3)), "a bolt of 36 on its own shooter");
            });
        } finally {
            ShotTestKit.done(h, p, other);
        }
        h.succeed();
    }

    /** Vanilla's own bow and crossbow: no shot of ours, vanilla's damage, its random crit and its crit flag as ever. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void vanillasWeaponsStayAsTheyAre(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            ascend(p);
            for (var item : List.of(Items.BOW, Items.CROSSBOW)) {
                java.util.Set<Float> seen = new java.util.TreeSet<>();
                int low = item == Items.BOW ? 6 : 7;
                for (int i = 0; i < 60; i++) {
                    AbstractArrow a = ShotTestKit.shoot(h, p, new ItemStack(item));
                    h.assertTrue(Shot.of(a) == null && a.isCritArrow() && a.getBaseDamage() == 2, item + ": a plain arrow");
                    seen.add(ShotTestKit.damage(a, target, new Vec3(0, 0, item == Items.BOW ? 3 : 3.15)));
                    h.assertTrue(a.isCritArrow() && a.getBaseDamage() == 2, item + ": still, after its hit");
                }
                h.assertTrue(seen.size() > 2 && seen.stream().allMatch(d -> d >= low && d <= low + low / 2 + 1), item + ": vanilla's random crit, was " + seen);
            }
            AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, new ItemStack(Items.BOW), Enchantments.POWER, 5), InteractionHand.MAIN_HAND, 10, new ItemStack(Items.ARROW)).get(0);
            CoreTests.eq(h, 5f, ShotTestKit.damage(a, target, new Vec3(0, 0, 1)), "a half-drawn Power V bow at 1 block a tick: 2 + 2.5, rounded up");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A mob with one of our weapons shoots vanilla's arrows: a skeleton's bow, a pillager's crossbow. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aMobsArrowIsVanillas(GameTestHelper h) {
        LivingEntity target = ShotTestKit.dummy(h, AT);
        Skeleton skeleton = h.spawnWithNoFreeWill(EntityType.SKELETON, new Vec3(3.5, 2, 2.5));
        Pillager pillager = h.spawnWithNoFreeWill(EntityType.PILLAGER, new Vec3(11.5, 2, 2.5));
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 5), crossbow = weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 5);
        skeleton.setItemInHand(InteractionHand.MAIN_HAND, bow);
        pillager.setItemInHand(InteractionHand.MAIN_HAND, crossbow);
        skeleton.performRangedAttack(target, 1);
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
        pillager.setTarget(target);
        pillager.performRangedAttack(target, 1);
        for (LivingEntity mob : List.of(skeleton, pillager)) {
            List<AbstractArrow> arrows = h.getLevel().getEntitiesOfClass(AbstractArrow.class, mob.getBoundingBox().inflate(3), a -> a.getOwner() == mob);
            CoreTests.eq(h, 1, arrows.size(), mob.getType() + ": one arrow");
            AbstractArrow a = arrows.get(0);
            h.assertTrue(Shot.of(a) == null, mob.getType() + ": no shot of ours");
            float dealt = ShotTestKit.damage(a, target, new Vec3(0, 0, 1.6));
            h.assertTrue(dealt >= 3 && dealt <= 9, mob.getType() + ": a mob's damage, was " + dealt);
            a.discard();
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ what an arrow remembers, and when it forgets

    /** An impact another listener cancels (a ward, a dodge) marks nothing and leaves the arrow as it was. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aCancelledImpactMarksNothing(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity dodger = ShotTestKit.dummy(h, new Vec3(7.5, 2, 4.5)), target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 9.5));
        AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.BOW, 1));
        Consumer<ProjectileImpactEvent> dodge = e -> {
            if (e.getProjectile() == a && e.getRayTraceResult() instanceof EntityHitResult r && r.getEntity() == dodger) e.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, ProjectileImpactEvent.class, dodge);
        try {
            Shot shot = Shot.of(a);
            CoreTests.eq(h, 0f, ShotTestKit.damage(a, dodger, new Vec3(0, 0, 3)), "the dodger is unhurt");
            CoreTests.eq(h, shot, Shot.of(a), "the shot is as it was");
            h.assertTrue(a.isCritArrow() && a.getBaseDamage() == 2, "and so is its arrow");
            CoreTests.eq(h, 13f, ShotTestKit.damage(a, target, new Vec3(0, 0, 3)), "it hits what stands behind");
        } finally {
            NeoForge.EVENT_BUS.unregister(dodge);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A hit on a part of the Ender Dragon is one on the dragon: it is the shot's main target by any part, and a boss for Celestial Bane. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aDragonsPartIsTheDragon(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        EnderDragon dragon = EntityType.ENDER_DRAGON.create(h.getLevel()); // never in the world
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.BOW, 1), Enchants.CELESTIAL_BANE, 5));
            h.assertFalse(EventHooks.onProjectileImpact(a, new EntityHitResult(dragon.getSubEntities()[2])), "the impact goes on");
            CoreTests.eq(h, Optional.of(dragon.getUUID()), Shot.of(a).struck(), "whom it struck");
            h.assertTrue(Shot.of(a).main(dragon) && Shot.of(a).main(dragon.getSubEntities()[0]), "the dragon and each part of it are its main target");
            CoreTests.eq(h, 31f, ShotDamage.total(a, Shot.of(a), Shot.weapon(a), dragon.getSubEntities()[2]), "13 and Celestial Bane V's 18");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * An arrow that bounces off its target (it refused the hit) or that a Breeze turns back is a plain arrow from then on: it
     * would otherwise deal its full damage to whoever it falls on, its shooter first.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anArrowTurnedBackIsPlain(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity stone = ShotTestKit.dummy(h, new Vec3(4.5, 2, 11.5)), next = ShotTestKit.dummy(h, new Vec3(11.5, 2, 4.5));
        stone.setInvulnerable(true);
        Breeze breeze = h.spawnWithNoFreeWill(EntityType.BREEZE, new Vec3(11.5, 2, 11.5));
        breeze.setNoAi(true);
        List<AbstractArrow> turned = new ArrayList<>();
        for (LivingEntity target : List.of(stone, breeze)) for (WeaponKind kind : RANGED) {
            ItemStack s = weapon(SetId.ASCENDANT, kind, 5);
            if (kind == WeaponKind.CROSSBOW) ShotTestKit.enchant(h, s, Enchantments.PIERCING, 4);
            AbstractArrow a = ShotTestKit.shoot(h, p, s);
            ShotTestKit.aim(a, target, new Vec3(0, 0, 3));
            turned.add(a);
        }
        h.runAfterDelay(1, () -> { // the one tick in which the server lets them hit
            try {
                for (AbstractArrow a : turned) {
                    String what = Shot.weapon(a) + " at " + a.position();
                    h.assertTrue(!a.isRemoved() && a.getDeltaMovement().z < 0, what + ": it flies back, " + a.getDeltaMovement());
                    h.assertTrue(Shot.of(a) == null && !a.isCritArrow() && a.getBaseDamage() == 2, what + ": a plain arrow now, " + a.getBaseDamage());
                    CoreTests.eq(h, 3f, ShotTestKit.damage(a, next, new Vec3(0, 0, 1.5)), what + ": vanilla's damage");
                }
            } finally {
                ShotTestKit.done(h, p);
            }
            h.succeed();
        });
    }

    /** A piercing bolt that its first target refuses meets the next one in the same tick, already on its way back: a plain bolt. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aRefusedBoltIsPlainForTheNext(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity stone = ShotTestKit.dummy(h, new Vec3(7.5, 2, 7.5)), next = ShotTestKit.dummy(h, new Vec3(7.5, 2, 7.9));
        try {
            for (boolean refuses : new boolean[]{false, true}) {
                stone.setInvulnerable(refuses);
                next.setHealth(1000);
                AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.CROSSBOW, 1), Enchantments.PIERCING, 4));
                ShotTestKit.aim(a, stone, new Vec3(0, 0, 3));
                a.setPos(a.position().add(0, 0, 0.9)); // turned back it still searches a block around where the tick began
                a.tick();
                CoreTests.eq(h, refuses ? 1f : 18f, 1000 - next.getHealth(), "the second of two in one tick, the first " + (refuses ? "refuses" : "takes") + " the bolt");
                CoreTests.eq(h, refuses, Shot.of(a) == null, "a plain bolt after it");
                stone.invulnerableTime = next.invulnerableTime = 0;
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** An arrow that sticks in a block is a plain one when the block goes: vanilla ends its crit and its piercing there too. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anArrowThatStuckIsPlain(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity near = ShotTestKit.dummy(h, new Vec3(7.5, 2, 4.5));
        try {
            for (boolean pierced : new boolean[]{false, true}) {
                ItemStack s = weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 5);
                if (pierced) ShotTestKit.enchant(h, s, Enchantments.PIERCING, 1);
                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                if (pierced) ShotTestKit.hit(a, near, new Vec3(0, 0, 3));
                h.assertTrue(Shot.of(a) != null, "a shot in flight");
                a.setPos(h.absoluteVec(new Vec3(2.5, 3, 2.5)));
                a.setDeltaMovement(0, -2, 0);
                a.tick();
                h.assertTrue(Shot.of(a) == null && a.getBaseDamage() == 2, "stuck in the floor: a plain arrow, " + a.getBaseDamage());
                a.discard();
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * An arrow whose step ends inside a wall sticks there without an impact: a bolt that pierced something right before the wall,
     * an arrow whose hit another listener cancelled (as a dodge does). Vanilla drops the block both would have hit. In the next
     * tick it is a plain arrow, and falls as one when the wall goes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anArrowInsideAWallIsPlain(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity before = ShotTestKit.dummy(h, AT), below = ShotTestKit.dummy(h, new Vec3(3.5, 2, 4.5));
        Consumer<ProjectileImpactEvent> dodge = e -> {
            if (Shot.of(e.getProjectile()) != null && ((AbstractArrow) e.getProjectile()).getPierceLevel() == 0) e.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, ProjectileImpactEvent.class, dodge);
        try {
            for (WeaponKind kind : RANGED) {
                wall(h, Blocks.STONE);
                ItemStack s = weapon(SetId.ASCENDANT, kind, 5);
                if (kind == WeaponKind.CROSSBOW) ShotTestKit.enchant(h, s, Enchantments.PIERCING, 1);
                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                CoreTests.eq(h, kind == WeaponKind.CROSSBOW ? 36f : 0f, ShotTestKit.damage(a, before, new Vec3(0, 0, 3)), kind.key + ": pierced or dodged");
                h.assertTrue(h.getLevel().getBlockState(a.blockPosition()).is(Blocks.STONE) && Shot.of(a) != null, kind.key + ": its step ends inside the wall, at " + a.position());
                ShotTestKit.tick(a);
                h.assertTrue(Shot.of(a) == null && a.getBaseDamage() == 2 && !a.isCritArrow(), kind.key + ": stuck, a plain arrow, " + a.getBaseDamage());
                wall(h, Blocks.AIR);
                ShotTestKit.tick(a); // it comes loose
                CoreTests.eq(h, 1f, ShotTestKit.damage(a, below, new Vec3(0, -0.5, 0)), kind.key + ": vanilla's damage where it falls");
                a.discard();
            }
        } finally {
            NeoForge.EVENT_BUS.unregister(dodge);
            wall(h, Blocks.AIR);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A wall two blocks thick right behind {@link #AT}. */
    private static void wall(GameTestHelper h, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(6, 2, 8, 8, 4, 9)) h.setBlock(pos, block);
    }

    /** An arrow another creature made its own (a parry) is no player's shot any more: it deals vanilla's damage. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anArrowWithANewOwner(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT), parry = ShotTestKit.dummy(h, new Vec3(3.5, 2, 11.5));
        try {
            for (WeaponKind kind : RANGED) {
                AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.ASCENDANT, kind, 5));
                a.setOwner(parry);
                CoreTests.eq(h, 6f, ShotTestKit.damage(a, target, new Vec3(0, 0, 3)), kind.key + ": the creature's arrow");
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** An Enderman that steps aside is no main target: the arrow flies on, and whom it hits next is the shot's first. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anEndermansDodgeCountsForNoHit(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(11.5, 2, 11.5));
        EnderMan enderman = h.spawnWithNoFreeWill(EntityType.ENDERMAN, new Vec3(7.5, 2, 5.5));
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.BOW, 1));
            CoreTests.eq(h, 0f, ShotTestKit.damage(a, enderman, new Vec3(0, 0, 3)), "the Enderman's loss");
            h.assertTrue(!a.isRemoved() && Shot.of(a) != null, "the arrow flies on");
            h.assertFalse(Shot.of(a).landed(), "its main hit is still to come");
            CoreTests.eq(h, 13f, ShotTestKit.damage(a, target, new Vec3(0, 0, 3)), "the next one's loss");
            h.assertTrue(Shot.of(a).main(target) && !Shot.of(a).main(enderman), "the next one is its main target");
        } finally {
            enderman.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * An arrow or a bolt of ours that a ward sends back flies as fast as vanilla's fastest, a plain crossbow's bolt, at most, so
     * vanilla's packet tells the archer how it comes: a Gale Arrow, and a bolt with three Colossus splitters. A slower one comes
     * back as fast as it was, and one that is not ours as it always did.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = SHOT_BOSS)
    public static void aWardSendsNoShotBackFasterThanVanillas(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 12));
        boss.skipIntro();
        boss.setNoAi(true);
        ItemStack gale = weapon(SetId.TITAN, WeaponKind.BOW, 5);
        Perks.set(gale, PerkId.GALE_ARROW.stage, PerkId.GALE_ARROW.option);
        ItemStack splitters = BuildTestKit.sockets(weapon(SetId.TITAN, WeaponKind.CROSSBOW, 5), "ender_colossus", "ender_colossus", "ender_colossus");
        BossClock.of(h, boss).at(2, () -> {
            try {
                h.assertTrue(boss.ai().raiseWard(), "the ward rises");
                List<ItemStack> shots = List.of(gale, splitters, weapon(SetId.TITAN, WeaponKind.CROSSBOW, 5), weapon(SetId.TITAN, WeaponKind.BOW, 5), new ItemStack(Items.BOW));
                List<Double> there = List.of(4.5, 4.095, 3.15, 3.0, 5.0), back = List.of(3.15, 3.15, 3.15, 3.0, 5.0);
                for (int i = 0; i < shots.size(); i++) {
                    String what = shots.get(i) + ", " + there.get(i) + " a tick";
                    AbstractArrow a = ShotTestKit.shoot(h, p, shots.get(i));
                    if (i < 4) GearScoreTests.near(h, there.get(i), a.getDeltaMovement().length(), 0.1, what + ": so fast it flies");
                    ShotTestKit.hit(a, boss, new Vec3(0, 0, there.get(i)));
                    h.assertTrue(a.getOwner() == boss && a.getDeltaMovement().z < 0, what + ": sent back");
                    GearScoreTests.near(h, back.get(i) * 0.99, a.getDeltaMovement().horizontalDistance(), 1e-3, what + ": its way back, a tick on");
                    a.discard();
                }
            } finally {
                ShotTestKit.arrows(h, p).forEach(AbstractArrow::discard);
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    /**
     * The projectile ward sends an arrow back as the boss's own plain one: vanilla's base damage, no crit, no shot, no bow; so
     * does it with a bolt that pierced an add first and carried its high base damage.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = SHOT_BOSS)
    public static void aReflectedShotIsVanillas(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 12));
        boss.skipIntro();
        boss.setNoAi(true);
        LivingEntity add = ShotTestKit.dummy(h, new Vec3(3.5, 2, 6.5)), other = ShotTestKit.dummy(h, new Vec3(12.5, 2, 4.5));
        BossClock.of(h, boss).at(2, () -> {
            try {
                h.assertTrue(boss.ai().raiseWard(), "the ward rises");
                float health = boss.getHealth();
                for (WeaponKind kind : RANGED) {
                    ItemStack s = weapon(SetId.ASCENDANT, kind, 5);
                    boolean bolt = kind == WeaponKind.CROSSBOW;
                    if (bolt) ShotTestKit.enchant(h, s, Enchantments.PIERCING, 3);
                    AbstractArrow a = ShotTestKit.shoot(h, p, s);
                    double v = a.getDeltaMovement().length();
                    if (bolt) {
                        CoreTests.eq(h, 36f, ShotTestKit.damage(a, add, new Vec3(0, 0, v)), "the bolt pierces an add");
                        h.assertTrue(a.getBaseDamage() > 10, "and carries its high base damage, " + a.getBaseDamage());
                    }
                    ShotTestKit.hit(a, boss, new Vec3(0, 0, 3));
                    h.assertTrue(a.getOwner() == boss && a.getWeaponItem() == null, kind.key + ": the boss's now");
                    h.assertTrue(Shot.of(a) == null && a.getBaseDamage() == 2 && !a.isCritArrow(), kind.key + ": a plain arrow, " + a.getBaseDamage());
                    CoreTests.eq(h, 6f, ShotTestKit.damage(a, other, new Vec3(0, 0, 3)), kind.key + ": vanilla's damage on its way back");
                    a.discard();
                }
                AbstractArrow plain = ShotTestKit.shoot(h, p, new ItemStack(Items.BOW));
                ShotTestKit.hit(plain, boss, new Vec3(0, 0, 3));
                h.assertTrue(plain.getOwner() == boss && plain.isCritArrow() && plain.getBaseDamage() == 2, "a vanilla bow's arrow comes back as it always did");
                plain.discard();
                CoreTests.eq(h, health, boss.getHealth(), "the boss's health");
            } finally {
                ShotTestKit.arrows(h, p).forEach(AbstractArrow::discard);
                CoreTests.cleanUp(h, boss, p);
            }
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the shooter's bonuses, draw and load

    /**
     * The full Ascendant armour gives a shot its +6 damage in sword hits (x1.45 or x2) and its +25 % attack speed as draw and
     * load speed; a constellation's +5 % is on the whole. Strength adds nothing, and nothing a held sword brings counts.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void theShootersBonuses(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        ItemStack bow = weapon(SetId.ASCENDANT, WeaponKind.BOW, 5), crossbow = weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 5);
        try {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 1));
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 200, 1));
            h.assertTrue(p.getAttributeValue(Attributes.ATTACK_DAMAGE) == 7 && p.getAttributeValue(Attributes.ATTACK_SPEED) > 4, "Strength II and Haste II are on");
            CoreTests.eq(h, List.of(20, 30), List.of(RangedValues.drawTicks(p), RangedValues.loadTicks(crossbow, p)), "draw and load under Haste");
            CoreTests.eq(h, 26f, ShotTestKit.damage(ShotTestKit.shoot(h, p, bow), target), "an arrow under Strength");
            CoreTests.eq(h, 36f, ShotTestKit.damage(ShotTestKit.shoot(h, p, crossbow), target), "a bolt under Strength");
            p.removeAllEffects();

            BuildTestKit.hold(p, BuildTestKit.piece(RangedItemTests.item(SetId.VOID, WeaponKind.SWORD), 5, PerkId.FLOW));
            BuildTestKit.apply(p);
            h.assertTrue(p.getAttribute(Attributes.ATTACK_SPEED).getModifiers().stream().anyMatch(m -> m.id().getNamespace().equals(CelestialAscent.MODID)), "the sword's Flow is on");
            CoreTests.eq(h, 20, RangedValues.drawTicks(p), "an off-hand bow's draw beside that sword");

            ascend(p);
            CoreTests.eq(h, List.of(16, 24), List.of(RangedValues.drawTicks(p), RangedValues.loadTicks(crossbow, p)), "draw and load in Ascendant armour");
            AbstractArrow a = ShotTestKit.shoot(h, p, bow, InteractionHand.MAIN_HAND, 15, new ItemStack(Items.ARROW)).get(0);
            h.assertFalse(Shot.of(a).full(), "15 ticks are no full draw");
            a.discard();
            a = ShotTestKit.shoot(h, p, bow, InteractionHand.MAIN_HAND, 16, new ItemStack(Items.ARROW)).get(0);
            h.assertTrue(Shot.of(a).full() && a.isCritArrow(), "16 are");
            GearScoreTests.near(h, 3, a.getDeltaMovement().length(), 0.15, "at vanilla's full speed");
            CoreTests.eq(h, 35f, ShotTestKit.damage(a, target), "26 + 6 x 1.45");
            CoreTests.eq(h, 48f, ShotTestKit.damage(ShotTestKit.shoot(h, p, crossbow), target), "36 + 6 x 2");

            var sovereign = Constellations.ALL.stream().filter(c -> c.attribute().is(Attributes.ATTACK_DAMAGE)).toList();
            CoreTests.eq(h, 1, sovereign.size(), "one constellation gives attack damage");
            p.getAttribute(Attributes.ATTACK_DAMAGE).addTransientModifier(new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "constellation_" + sovereign.get(0).key()), sovereign.get(0).amount(), sovereign.get(0).op()));
            CoreTests.eq(h, 36f, ShotTestKit.damage(ShotTestKit.shoot(h, p, bow), target), "(26 + 8.7) x 1.05");
            CoreTests.eq(h, 50f, ShotTestKit.damage(ShotTestKit.shoot(h, p, crossbow), target), "(36 + 12) x 1.05");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Volley's extra arrow: half of the shot it flies beside, and never a main target, whatever it hits. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void anExtraArrowOfVolley(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            AbstractArrow a = ShotTestKit.shoot(h, p, weapon(SetId.TITAN, WeaponKind.BOW, 1));
            Shot main = Shot.of(a), volley = main.volley();
            CoreTests.eq(h, new Shot(0.5f, true, true, true, false, main.from()), volley, "what it remembers");
            volley.put(a);
            CoreTests.eq(h, 7f, ShotTestKit.damage(a, target), "half of 13, a half up");
            CoreTests.eq(h, Optional.empty(), Shot.of(a).struck(), "an extra arrow marks no target");
            h.assertFalse(Shot.of(a).main(target), "and has none");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Nine loaded crossbows, swapped through as fast as the game allows: a bolt every 15 ticks, not nine at once. The gap
     * holds up nothing else: the crossbow that shot loads again at once, a bow and a vanilla crossbow shoot, and so does
     * another player.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = SHOT)
    public static void loadedCrossbowsShareAGap(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), other = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 1.5));
        List<ItemStack> loaded = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack s = weapon(SetId.values()[i % 5], WeaponKind.CROSSBOW, 1);
            s.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
            loaded.add(s);
            p.getInventory().setItem(i, s);
        }
        p.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
        List<Long> shots = new ArrayList<>();
        long start = h.getLevel().getGameTime();
        h.onEachTick(() -> {
            if (h.getTick() > 50) return;
            for (int i = 0; i < 9; i++) {
                ItemStack s = loaded.get(i);
                if (!CrossbowItem.isCharged(s)) continue;
                p.getInventory().selected = i;
                InteractionResult result = s.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult();
                if (CrossbowItem.isCharged(s)) {
                    h.assertTrue(!result.consumesAction() && !p.isUsingItem(), "a bolt held back: nothing happens, was " + result);
                    continue;
                }
                shots.add(h.getLevel().getGameTime() - start);
                if (shots.size() > 1) continue;
                h.assertTrue(s.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult().consumesAction() && p.isUsingItem(), "the crossbow that shot loads again at once");
                p.stopUsingItem();
                for (ItemStack free : List.of(new ItemStack(Items.CROSSBOW), loaded.get(8).copy())) {
                    free.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(Items.ARROW)));
                    ServerPlayer who = free.is(Items.CROSSBOW) ? p : other;
                    ItemStack was = who.getMainHandItem();
                    who.setItemInHand(InteractionHand.MAIN_HAND, free);
                    free.use(h.getLevel(), who, InteractionHand.MAIN_HAND);
                    h.assertFalse(CrossbowItem.isCharged(free), free + " shoots within the gap");
                    who.setItemInHand(InteractionHand.MAIN_HAND, was);
                }
            }
        });
        h.runAfterDelay(52, () -> {
            try {
                h.assertTrue(shots.size() == 4, "four bolts in 50 ticks, at " + shots);
                for (int i = 1; i < shots.size(); i++) CoreTests.eq(h, 15L, shots.get(i) - shots.get(i - 1), "ticks between two bolts, at " + shots);
                CoreTests.eq(h, 15, RangedValues.BOLT_GAP, "the gap's constant");
                h.assertTrue(RangedValues.loadTicks(loaded.get(0), null) > RangedValues.BOLT_GAP, "loading takes longer than the gap");
            } finally {
                ShotTestKit.done(h, p, other);
            }
            h.succeed();
        });
    }

    /** Vanilla's advancements for a kill with a crossbow (Who's the Pillager Now?) count a bolt of ours, and no arrow of a bow. */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void aBoltsKillIsACrossbows(GameTestHelper h) {
        AdvancementHolder earned = h.getLevel().getServer().getAdvancements().get(ResourceLocation.withDefaultNamespace("adventure/whos_the_pillager_now"));
        for (SetId set : SetId.values()) for (WeaponKind kind : List.of(WeaponKind.CROSSBOW, WeaponKind.BOW)) {
            ServerPlayer p = ShotTestKit.archer(h);
            Pillager pillager = h.spawnWithNoFreeWill(EntityType.PILLAGER, new Vec3(7.5, 2, 8.5));
            pillager.setHealth(1);
            try {
                AbstractArrow arrow = ShotTestKit.shoot(h, p, weapon(set, kind, 1));
                CoreTests.eq(h, kind == WeaponKind.CROSSBOW, arrow.shotFromCrossbow(), set + " " + kind + ": shot from a crossbow");
                ShotTestKit.hit(arrow, pillager, new Vec3(0, 0, 3));
                h.assertFalse(pillager.isAlive(), set + " " + kind + ": the pillager is dead");
                CoreTests.eq(h, kind == WeaponKind.CROSSBOW, p.getAdvancements().getOrStartProgress(earned).isDone(), set + " " + kind + ": Who's the Pillager Now?");
            } finally {
                pillager.discard();
                ShotTestKit.done(h, p);
            }
        }
        h.succeed();
    }

    /**
     * What the walking input is multiplied by while a bow of ours is drawn (RangedClient): 3, so that vanilla's 0.2 for
     * anyone who uses an item leaves 60 %, in every direction: vanilla cuts an input longer than 1 (two keys at once) only
     * after that. Nothing for a rider (vanilla slows none, and the input drives the horse), a
     * vanilla bow, our crossbow, or a bow only held.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHOT)
    public static void walkingWhileDrawing(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            p.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
            for (InteractionHand hand : InteractionHand.values()) for (ItemStack s : List.of(weapon(SetId.TITAN, WeaponKind.BOW, 1), new ItemStack(Items.BOW), weapon(SetId.TITAN, WeaponKind.CROSSBOW, 1))) {
                p.setItemInHand(hand, s);
                CoreTests.eq(h, 1f, RangedValues.walkFactor(p, 0, 1), s + " only held in " + hand);
                s.use(h.getLevel(), p, hand);
                h.assertTrue(p.isUsingItem(), s + " in use in " + hand);
                boolean ours = s.is(RangedItemTests.item(SetId.TITAN, WeaponKind.BOW));
                CoreTests.eq(h, ours ? 3f : 1f, RangedValues.walkFactor(p, 0, 1), s + " in use in " + hand);
                for (float[] keys : new float[][]{{1, 0}, {0, -1}, {1, 1}, {-1, 1}, {0.3f, 0.3f}, {0, 0}}) { // the fifth: sneaking
                    double length = Math.hypot(keys[0], keys[1]), left = length * RangedValues.walkFactor(p, keys[0], keys[1]) * 0.2;
                    GearScoreTests.near(h, ours ? 0.6 * Math.min(1, length) : 0.2 * length, left, 1e-6, s + ", the input " + keys[0] + ", " + keys[1]);
                }
                if (ours) {
                    Horse horse = h.spawnWithNoFreeWill(EntityType.HORSE, new Vec3(3.5, 2, 1.5));
                    p.startRiding(horse, true);
                    h.assertTrue(p.isUsingItem() && p.isPassenger(), "drawing on horseback");
                    CoreTests.eq(h, 1f, RangedValues.walkFactor(p, 1, 1), "a rider's input");
                    p.stopRiding();
                    horse.discard();
                }
                p.stopUsingItem();
                p.setItemInHand(hand, ItemStack.EMPTY);
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }
}
