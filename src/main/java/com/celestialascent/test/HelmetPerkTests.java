package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.client.HuntersSight;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Parts;
import com.celestialascent.evolution.perk.Perk;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The helmet's perks (spec §3.2; decision E, Helmet; amendment B.12), each on its own: on a zombie, and on a boss where
 * the perk reaches one (inside bossHit, at most +30 %).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class HelmetPerkTests {
    private HelmetPerkTests() {}

    static final String HELMET = "c2_helmet";

    /** An Imperial helmet at {@code stage} with these perks chosen. */
    private static ItemStack helmet(int stage, PerkId... perks) {
        return BuildTestKit.piece(Empire.HELMET.get(), stage, perks);
    }

    /** An arrow lying at {@code rel}, not shot: a projectile hit's source position. */
    private static Arrow arrow(GameTestHelper h, Vec3 rel) {
        Arrow a = new Arrow(EntityType.ARROW, h.getLevel());
        a.setPos(h.absoluteVec(rel));
        return a;
    }

    /**
     * Hunter's Sight (decision B.12): the client's tracker keeps what the wearer looked at glowing for 5 s from the last
     * look, and a look again renews it. A clock behind the mark (another world) shows nothing, and the tracker forgets what
     * has run out. It takes a living monster within 32 blocks, no other creature, no dead one and never the wearer; a look
     * at a part of a multipart monster marks the monster (the Ender Dragon). The server has no part of it: no behaviour,
     * and the wearer's tick gives a monster in front no glowing flag and no Glowing effect. The wearer's build has the
     * perk, which the client's tick reads.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void huntersSightMarksWhatTheWearerLooksAt(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie near = ArmorPerkKit.zombie(h, new BlockPos(10, 2, 4));
        Zombie far = ArmorPerkKit.zombie(h, new BlockPos(12, 2, 12));
        Zombie dead = ArmorPerkKit.zombie(h, new BlockPos(4, 2, 12));
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(8, 2, 10));
        try {
            int ticks = PerkValues.HUNTERS_SIGHT_TICKS;
            HuntersSight.Tracker t = new HuntersSight.Tracker();
            h.assertTrue(t.isEmpty(), "a fresh tracker marks nothing");
            t.saw(near.getId(), 1000);
            h.assertTrue(t.glows(near.getId(), 1000) && t.glows(near.getId(), 999 + ticks), "a look: it glows for 5 s");
            h.assertFalse(t.glows(near.getId(), 1000 + ticks), "and then no more");
            h.assertFalse(t.glows(far.getId(), 1000), "an entity not looked at does not glow");
            t.saw(near.getId(), 1060);
            h.assertTrue(t.glows(near.getId(), 1059 + ticks), "a look again renews the 5 s");
            h.assertFalse(t.glows(near.getId(), 900), "a clock behind the mark (another world) shows nothing");
            t.prune(1060 + ticks);
            h.assertTrue(t.isEmpty(), "what ran out is forgotten");
            h.assertTrue(HuntersSight.Tracker.candidate(p, near), "a monster within 32 blocks");
            far.moveTo(p.getX() + PerkValues.HUNTERS_SIGHT_RANGE + 1, p.getY(), p.getZ());
            h.assertFalse(HuntersSight.Tracker.candidate(p, far), "a monster beyond 32 blocks: no");
            dead.setHealth(0);
            h.assertFalse(HuntersSight.Tracker.candidate(p, dead), "a dead one: no");
            h.assertFalse(HuntersSight.Tracker.candidate(p, pig), "a pig is no monster");
            h.assertFalse(HuntersSight.Tracker.candidate(p, p), "never the wearer");
            EnderDragon dragon = EntityType.ENDER_DRAGON.create(h.getLevel()); // never added: its parts and their parent are all a look needs
            dragon.moveTo(p.getX() + 8, p.getY(), p.getZ());
            EnderDragonPart part = dragon.getSubEntities()[0];
            h.assertFalse(HuntersSight.Tracker.candidate(p, part), "a dragon's part is no monster of its own");
            h.assertTrue(HuntersSight.Tracker.marks(p, part) == dragon, "a look at a part marks the whole dragon");
            h.assertTrue(HuntersSight.Tracker.marks(p, near) == near && HuntersSight.Tracker.marks(p, pig) == null,
                    "a look at a monster marks it, one at a pig nothing");
            BuildTestKit.wear(p, helmet(2, PerkId.HUNTERS_SIGHT));
            h.assertTrue(Build.of(p).has(PerkId.HUNTERS_SIGHT), "the wearer's build has it: the client's tick reads it");
            h.assertFalse(Parts.hasBehaviour(PerkId.HUNTERS_SIGHT), "the server does nothing");
            p.setYRot(-90);
            p.setYHeadRot(-90);
            p.setXRot(0); // facing east (+x): the near zombie stands in front, 6 blocks off
            BuildTestKit.tick(p);
            h.assertFalse(near.hasGlowingTag() || near.hasEffect(MobEffects.GLOWING) || near.isCurrentlyGlowing(),
                    "the wearer's tick, a monster in front: no glowing flag and no Glowing effect, so no other player sees it");
        } finally {
            near.discard();
            far.discard();
            dead.discard();
            pig.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Clear Head: a fresh Blindness keeps half its duration, and so does a short one. A refresh merges its halved duration
     * into the running one (the longer one stays). The caller's own instance is never written, also when it gives it twice.
     * The caller's addEffect answers false though the halved copy holds (what the effect command and
     * {@code execute store success} read). Nausea is halved too, other effects keep theirs, and an endless one stays
     * endless. Without the perk the whole duration stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void clearHeadHalvesBlindnessAndNausea(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        try {
            BuildTestKit.wear(p, helmet(2, PerkId.CLEAR_HEAD));
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
            CoreTests.eq(h, 50, p.getEffect(MobEffects.BLINDNESS).getDuration(), "a fresh Blindness lasts half");
            p.removeEffect(MobEffects.BLINDNESS);
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 20));
            CoreTests.eq(h, 10, p.getEffect(MobEffects.BLINDNESS).getDuration(), "a short one too");
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
            CoreTests.eq(h, 50, p.getEffect(MobEffects.BLINDNESS).getDuration(), "a refresh merges its halved duration into the running one");
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40));
            CoreTests.eq(h, 50, p.getEffect(MobEffects.BLINDNESS).getDuration(), "a shorter refresh leaves the running one");
            // An instance its caller keeps and gives again, as a stack of tipped arrows shares its custom effect: never written.
            p.removeEffect(MobEffects.BLINDNESS);
            MobEffectInstance held = new MobEffectInstance(MobEffects.BLINDNESS, 100);
            p.addEffect(held);
            p.addEffect(held);
            CoreTests.eq(h, 100, held.getDuration(), "the caller's instance keeps its own duration");
            CoreTests.eq(h, 50, p.getEffect(MobEffects.BLINDNESS).getDuration(), "the wearer's effect is half");
            p.removeEffect(MobEffects.BLINDNESS);
            h.assertFalse(p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100)),
                    "the caller's addEffect answers false (the effect command, execute store success)");
            CoreTests.eq(h, 50, p.getEffect(MobEffects.BLINDNESS).getDuration(), "though the halved copy holds");
            p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80));
            CoreTests.eq(h, 40, p.getEffect(MobEffects.CONFUSION).getDuration(), "Nausea lasts half too");
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100));
            CoreTests.eq(h, 100, p.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getDuration(), "other effects keep theirs");
            p.removeEffect(MobEffects.BLINDNESS);
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, MobEffectInstance.INFINITE_DURATION));
            h.assertTrue(p.getEffect(MobEffects.BLINDNESS).isInfiniteDuration(), "an endless one stays endless");
            p.removeAllEffects();
            BuildTestKit.wear(p, helmet(2, PerkId.HUNTERS_SIGHT));
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
            CoreTests.eq(h, 100, p.getEffect(MobEffects.BLINDNESS).getDuration(), "without Clear Head: the whole duration");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Headhunter (decision C.5): a final crit's hit deals 10 % more (crit perks add to the hit), only on the crit's target
     * and never for magic. On a boss it takes 10 % more health, after its armour.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void headhunterAddsToACriticalHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie a = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4)), b = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 6));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(11, 2, 11));
        try {
            BuildTestKit.wear(p, helmet(3, PerkId.HUNTERS_SIGHT, PerkId.HEADHUNTER));
            DamageSource melee = p.damageSources().playerAttack(p);
            GearScoreTests.near(h, 0, Build.percent(p, a, melee), 1e-9, "no crit: nothing");
            BuildTestKit.crit(p, a);
            GearScoreTests.near(h, PerkValues.HEADHUNTER, Build.percent(p, a, melee), 1e-6, "a crit: +10 %");
            GearScoreTests.near(h, 0, Build.percent(p, b, melee), 1e-9, "only on the crit's target");
            GearScoreTests.near(h, 0, Build.percent(p, a, p.damageSources().indirectMagic(p, p)), 1e-9, "magic is no critical hit");
            GearScoreTests.near(h, 10 * (1 + PerkValues.HEADHUNTER), ArmorPerkKit.struck(p, a, 10), 1e-4, "the critical hit deals 10 % more");
            GearScoreTests.near(h, 10, ArmorPerkKit.struck(p, b, 10), 1e-4, "a hit that is no crit, as it is");
            BuildTestKit.crit(p, boss);
            GearScoreTests.near(h, 1 + PerkValues.HEADHUNTER, ArmorPerkKit.gain(p, boss, 10), 1e-3, "on a boss with armour: 10 % more health");
        } finally {
            a.discard();
            b.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Vigilance (decision E; vanilla's shield rule turned round): an arrow whose source lies behind the wearer's facing
     * takes 25 % off; from the front or the side nothing; a melee blow from behind is no projectile. Through a whole hit
     * (the ward before the armour, both hits in the armour's linear range) the one from behind takes 25 % less health.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void vigilanceWardsProjectilesFromBehind(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        Bosses2Tests.hurtable(p);
        Zombie z = ArmorPerkKit.zombie(h, new BlockPos(8, 2, 6));
        try {
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            p.setYRot(0);
            p.setYHeadRot(0); // facing south (+z): behind is north
            BuildTestKit.wear(p, helmet(3, PerkId.CLEAR_HEAD, PerkId.VIGILANCE));
            BuildTestKit.apply(p);
            Arrow behind = arrow(h, new Vec3(8.5, 3.5, 6)), front = arrow(h, new Vec3(8.5, 3.5, 11)), side = arrow(h, new Vec3(11, 3.5, 8.5));
            Perk vigilance = Parts.perk(PerkId.VIGILANCE);
            GearScoreTests.near(h, PerkValues.VIGILANCE, vigilance.ward(p, p.damageSources().arrow(behind, null), 1), 1e-6,
                    "an arrow from behind: 25 % less");
            GearScoreTests.near(h, 0, vigilance.ward(p, p.damageSources().arrow(front, null), 1), 1e-9, "from the front: nothing");
            GearScoreTests.near(h, 0, vigilance.ward(p, p.damageSources().arrow(side, null), 1), 1e-9, "from the side: nothing");
            GearScoreTests.near(h, 0, vigilance.ward(p, p.damageSources().mobAttack(z), 1), 1e-9, "a blow from behind is no projectile");
            float fromFront = ArmorPerkKit.lost(p, p.damageSources().arrow(front, null), 30);
            float fromBehind = ArmorPerkKit.lost(p, p.damageSources().arrow(behind, null), 30);
            h.assertTrue(fromFront > 0, "the arrow from the front hurts: " + fromFront);
            GearScoreTests.near(h, (1 - PerkValues.VIGILANCE) * fromFront, fromBehind, 1e-3, "the whole hit from behind: 25 % less");
        } finally {
            z.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Weak Spot (decision E): +10 % against a target under 30 % of its health (nothing above, nothing for magic), on the
     * hit itself; bosses included, on the health the hit takes after their armour.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void weakSpotHitsTargetsUnderThirtyPercent(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Zombie z = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(11, 2, 11));
        try {
            BuildTestKit.wear(p, helmet(4, PerkId.HUNTERS_SIGHT, PerkId.VIGILANCE, PerkId.WEAK_SPOT));
            DamageSource melee = p.damageSources().playerAttack(p);
            z.setHealth(z.getMaxHealth() * 0.31f);
            GearScoreTests.near(h, 0, Build.percent(p, z, melee), 1e-9, "over 30 % health: nothing");
            z.setHealth(z.getMaxHealth() * 0.29f);
            GearScoreTests.near(h, PerkValues.WEAK_SPOT, Build.percent(p, z, melee), 1e-6, "under 30 %: +10 %");
            z.invulnerableTime = 0;
            float before = z.getHealth();
            z.hurt(p.damageSources().indirectMagic(p, p), 2);
            GearScoreTests.near(h, 2, before - z.getHealth(), 1e-4, "magic on it: as it is (melee hits only)");
            GearScoreTests.near(h, 2 * (1 + PerkValues.WEAK_SPOT), ArmorPerkKit.struck(p, z, 2), 1e-4, "the hit on it deals 10 % more");
            GearScoreTests.near(h, 1, ArmorPerkKit.gain(p, boss, 10), 1e-3, "a boss at full health: nothing");
            boss.setHealth(boss.getMaxHealth() * 0.29f);
            GearScoreTests.near(h, 1 + PerkValues.WEAK_SPOT, ArmorPerkKit.gain(p, boss, 10), 1e-3, "a boss under 30 %: 10 % more health");
        } finally {
            z.discard();
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * Iron Will (decisions B.6, P2): a 4 % ward while the wearer is under 30 % of its health, none above. A whole hit under
     * 30 % takes 4 % less than the same hit above. A fixed cost passes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void ironWillWardsUnderThirtyPercent(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        try {
            BuildTestKit.wear(p, helmet(4, PerkId.CLEAR_HEAD, PerkId.VIGILANCE, PerkId.IRON_WILL));
            BuildTestKit.apply(p);
            DamageSource magic = p.damageSources().magic();
            Perk ironWill = Parts.perk(PerkId.IRON_WILL);
            float max = p.getMaxHealth();
            p.setHealth(max * 0.35f);
            GearScoreTests.near(h, 0, ironWill.ward(p, magic, 1), 1e-9, "over 30 % health: nothing");
            p.setHealth(max * 0.25f);
            GearScoreTests.near(h, PerkValues.IRON_WILL, ironWill.ward(p, magic, 1), 1e-6, "under 30 %: 4 % less damage");
            float high = ArmorPerkKit.lost(p, max * 0.35f, magic, 2);
            float low = ArmorPerkKit.lost(p, max * 0.25f, magic, 2);
            GearScoreTests.near(h, (1 - PerkValues.IRON_WILL) * high, low, 1e-4, "a hit under 30 %: 4 % less");
            GearScoreTests.near(h, 2, ArmorPerkKit.lost(p, max * 0.25f, p.damageSources().starve(), 2), 1e-4, "a fixed cost passes");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Focus (decision E; HitCounter): every 5th main-target hit on the same target deals 50 % more. A hit on another
     * target starts the count again, and the 6th is plain; taking the helmet off forgets the count. A sweep victim's hit
     * counts nothing. On a boss the 5th hit's +50 % stops at the +30 % cap (spec §3.3).
     *
     * <p>The set abilities' playerAttack hits are no main-target hits either (answer Q6, Build.abilityHits): the Imperial
     * blink's shockwave and the Void dash's tear (set stage III) strike a target four hits into its count, and its 5th
     * still waits. Those two targets are husks: the tear's is read 10 ticks on, and a zombie could burn by day meanwhile.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET, timeoutTicks = 60)
    public static void focusEveryFifthHitOnOneTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer blinker = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5));
        ServerPlayer dasher = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 12.5));
        Zombie a = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 4)), b = ArmorPerkKit.zombie(h, new BlockPos(6, 2, 6));
        Husk blinked = ArmorPerkKit.husk(h, new BlockPos(13, 2, 6)), torn = ArmorPerkKit.husk(h, new BlockPos(4, 2, 12));
        SentinelConstruct boss = ArmorPerkKit.boss(h, new BlockPos(11, 2, 11));
        DamageSource melee = p.damageSources().playerAttack(p);
        Runnable cleanUp = () -> {
            for (Zombie z : List.of(a, b, blinked, torn)) z.discard();
            CoreTests.removePlayers(h, blinker, dasher);
            CoreTests.cleanUp(h, boss, p);
        };
        try {
            BuildTestKit.wear(p, helmet(5, PerkId.HUNTERS_SIGHT, PerkId.HEADHUNTER, PerkId.WEAK_SPOT, PerkId.FOCUS));
            for (int i = 1; i <= 4; i++) {
                GearScoreTests.near(h, 0, Build.percent(p, a, melee), 1e-9, "hit " + i + ": nothing");
                ArmorPerkKit.struck(p, a, 1);
            }
            GearScoreTests.near(h, PerkValues.FOCUS, Build.percent(p, a, melee), 1e-6, "the 5th hit on the same target: +50 %");
            GearScoreTests.near(h, 0, Build.percent(p, b, melee), 1e-9, "another target has no count");
            ArmorPerkKit.struck(p, b, 1);
            GearScoreTests.near(h, 0, Build.percent(p, a, melee), 1e-9, "a hit on another target starts the count again");
            for (int i = 0; i < 4; i++) ArmorPerkKit.struck(p, a, 1);
            GearScoreTests.near(h, 2 * (1 + PerkValues.FOCUS), ArmorPerkKit.struck(p, a, 2), 1e-4, "the 5th hit deals 50 % more");
            GearScoreTests.near(h, 0, Build.percent(p, a, melee), 1e-9, "the 6th: nothing again");
            // Taking the helmet off forgets the count (its unequip): the player's first tick records what it wears, the
            // second sees the helmet go (LivingEquipmentChangeEvent). Two hits before it, four after: the 5th waits.
            ArmorPerkKit.struck(p, b, 1);
            ArmorPerkKit.struck(p, b, 1);
            p.doTick();
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.doTick();
            BuildTestKit.wear(p, helmet(5, PerkId.HUNTERS_SIGHT, PerkId.HEADHUNTER, PerkId.WEAK_SPOT, PerkId.FOCUS));
            for (int i = 0; i < 4; i++) ArmorPerkKit.struck(p, b, 1);
            GearScoreTests.near(h, PerkValues.FOCUS, Build.percent(p, b, melee), 1e-6, "taking the helmet off forgets the count");
            for (int i = 0; i < 4; i++) {
                boss.invulnerableTime = 0;
                BuildTestKit.meleeHit(p, boss, 1);
            }
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, Build.bossFactor(boss, melee), 1e-6, "a boss's 5th hit: +50 % stops at +30 %");
            BuildTestKit.swing(p, boss);
            ArmorPerkKit.struck(p, a, 1);
            GearScoreTests.near(h, 1 + Build.BOSS_PERCENT_CAP, ArmorPerkKit.gain(p, boss, 10), 1e-3,
                    "a sweep victim's hit counts nothing: the boss's 5th still waits, and takes 30 % more health");
            boss.discard(); // no boss stays beside the batch's other players for the ticks the test waits

            // The set abilities' hits: a full set at stage III (its shockwave or its tear; no image, no rift), Focus on its helmet.
            BuildTestKit.wear(blinker, BuildTestKit.piece(Empire.HELMET.get(), 5, PerkId.FOCUS), BuildTestKit.piece(Empire.CHESTPLATE.get(), 3),
                    BuildTestKit.piece(Empire.LEGGINGS.get(), 3), BuildTestKit.piece(Empire.BOOTS.get(), 3));
            BuildTestKit.wear(dasher, BuildTestKit.piece(Abyss.VOID_HELMET.get(), 5, PerkId.FOCUS), BuildTestKit.piece(Abyss.VOID_CHESTPLATE.get(), 3),
                    BuildTestKit.piece(Abyss.VOID_LEGGINGS.get(), 3), BuildTestKit.piece(Abyss.VOID_BOOTS.get(), 3));
            for (int i = 0; i < 4; i++) {
                ArmorPerkKit.struck(blinker, blinked, 1);
                ArmorPerkKit.struck(dasher, torn, 1);
            }
            blinker.setXRot(90); // looking at the floor: the blink lands about where it starts, the husk within its shockwave
            float before = blinked.getHealth();
            ArmorSets.onKey(blinker, 0);
            h.assertTrue(blinked.getHealth() < before, "the blink's shockwave strikes the husk");
            GearScoreTests.near(h, PerkValues.FOCUS, Build.percent(blinker, blinked, blinker.damageSources().playerAttack(blinker)), 1e-6,
                    "the blink's shockwave is no main-target hit: the 5th still waits");
            ArmorSets.onKey(dasher, 0); // the tear strikes what is beside the dasher over the next 8 ticks
        } catch (RuntimeException e) {
            cleanUp.run();
            throw e;
        }
        float tornBefore = torn.getHealth();
        h.runAfterDelay(10, () -> {
            try {
                h.assertTrue(torn.getHealth() < tornBefore, "the dash's tear strikes the husk");
                GearScoreTests.near(h, PerkValues.FOCUS, Build.percent(dasher, torn, dasher.damageSources().playerAttack(dasher)), 1e-6,
                        "the dash's tear is no main-target hit: the 5th still waits");
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /**
     * Presence of Mind (decision E; H.3): a hit that takes more than 20 % of the max health gives Resistance II for 2 s; a
     * lighter one nothing; at most every 30 s; a fixed cost is no heavy hit; 30 s on, a heavy hit gives it again.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HELMET)
    public static void presenceOfMindAfterAHeavyHit(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5));
        Bosses2Tests.hurtable(p);
        try {
            BuildTestKit.wear(p, helmet(5, PerkId.CLEAR_HEAD, PerkId.VIGILANCE, PerkId.IRON_WILL, PerkId.PRESENCE_OF_MIND));
            BuildTestKit.apply(p);
            DamageSource magic = p.damageSources().magic();
            float max = p.getMaxHealth();
            ArmorPerkKit.lost(p, magic, max * 0.15f);
            h.assertFalse(p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "a light hit: nothing");
            ArmorPerkKit.lost(p, magic, max * 0.25f);
            MobEffectInstance r = p.getEffect(MobEffects.DAMAGE_RESISTANCE);
            h.assertTrue(r != null && r.getAmplifier() == PerkValues.PRESENCE_AMPLIFIER && r.getDuration() == PerkValues.PRESENCE_TICKS,
                    "a heavy hit: Resistance II for 2 s: " + r);
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
            ArmorPerkKit.lost(p, magic, max * 0.25f);
            h.assertFalse(p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "at most every 30 s");
            PlayerStamps.stampEverywhere(p, h.getLevel().getGameTime() - PerkValues.PRESENCE_COOLDOWN);
            ArmorPerkKit.lost(p, p.damageSources().starve(), max * 0.25f);
            h.assertFalse(p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "a fixed cost is no heavy hit");
            ArmorPerkKit.lost(p, magic, max * 0.25f);
            h.assertTrue(p.hasEffect(MobEffects.DAMAGE_RESISTANCE), "30 s on, a heavy hit gives it again");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }
}
