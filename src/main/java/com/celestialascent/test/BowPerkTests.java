package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.Fx2;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.BuildEvents;
import com.celestialascent.evolution.perk.BootsPerks;
import com.celestialascent.evolution.perk.BowPerks;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.ranged.ArrowMotion;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * The bow's eight perks on real shots, with what each leaves alone; Skyhunter's fall on a client's own; and the true motion
 * of an arrow that is too fast for vanilla's packets.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BowPerkTests {
    private BowPerkTests() {}

    private static final String BOW = "d1_bow", BOSS = "d1_bow_boss";
    private static final Vec3 AT = new Vec3(7.5, 2, 7.5), FLIES = new Vec3(0, 0, 3);

    private static ItemStack with(ItemStack s, PerkId... perks) {
        for (PerkId id : perks) Perks.set(s, id.stage, id.option);
        return s;
    }

    /** A Titan bow at stage V without an element, so without an ability of its own, with these perks. */
    private static ItemStack bow(PerkId... perks) {
        return with(ShotTests.weapon(SetId.TITAN, WeaponKind.BOW, 5), perks);
    }

    /** What a full shot of {@link #bow} deals without a perk. */
    private static float plain() {
        return RangedValues.damage(SetId.TITAN, WeaponKind.BOW, 5);
    }

    private static List<AbstractArrow> shoot(GameTestHelper h, ServerPlayer p, ItemStack s, InteractionHand hand, int held) {
        return ShotTestKit.shoot(h, p, s, hand, held, new ItemStack(Items.ARROW));
    }

    private static AbstractArrow shoot(GameTestHelper h, ServerPlayer p, ItemStack s) {
        return ShotTestKit.shoot(h, p, s);
    }

    private static AbstractArrow offHand(GameTestHelper h, ServerPlayer p, ItemStack s) {
        AbstractArrow a = shoot(h, p, s, InteractionHand.OFF_HAND, 20).get(0);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        return a;
    }

    /** The same arrow as one Volley shoots beside its own. */
    private static AbstractArrow extra(AbstractArrow a) {
        Shot.of(a).volley().put(a);
        return a;
    }

    /** Another item in the main hand: the player's own ticks see what was there, then that it is gone. */
    private static void take(ServerPlayer p, ItemStack s) {
        p.doTick();
        BuildTestKit.hold(p, s);
        p.doTick();
    }

    private static void putAway(ServerPlayer p) {
        take(p, new ItemStack(Items.STICK));
    }

    // ------------------------------------------------------------------ II: Taut String, Light Step

    /** Taut String: +5 % on every arrow of the bow, half drawn too, whatever its shooter holds when it lands; none from the off hand. */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void tautStringOnEveryArrow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            ItemStack s = ShotTestKit.enchant(h, bow(PerkId.TAUT_STRING), Enchantments.MULTISHOT, 1);
            List<AbstractArrow> arrows = shoot(h, p, s, InteractionHand.MAIN_HAND, 20);
            CoreTests.eq(h, 3, arrows.size(), "a shot and two extra arrows");
            putAway(p);
            for (AbstractArrow a : arrows) GearScoreTests.near(h, 1.05 * plain(), ShotTestKit.damage(a, target), 1e-3, "each: +5 %");
            float half = ShotTestKit.damage(shoot(h, p, bow(), InteractionHand.MAIN_HAND, 10).get(0), target);
            GearScoreTests.near(h, 1.05 * half, ShotTestKit.damage(shoot(h, p, bow(PerkId.TAUT_STRING), InteractionHand.MAIN_HAND, 10).get(0), target), 1e-3, "a half draw: +5 %");
            GearScoreTests.near(h, plain(), ShotTestKit.damage(offHand(h, p, bow(PerkId.TAUT_STRING)), target), 1e-3, "from the off hand: none");
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Light Step: drawing the bow in the main hand leaves the whole walking speed in every direction (vanilla takes 0.2 of the
     * input, and shortens one longer than 1 only after that); a rider's input stays; in the off hand, and with a pick for a
     * stage not reached yet, 60 % as without it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void lightStepWalksAtFullSpeed(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        try {
            p.getInventory().setItem(9, new ItemStack(Items.ARROW, 5));
            for (InteractionHand hand : InteractionHand.values()) for (boolean reached : new boolean[]{true, false}) {
                ItemStack s = reached ? bow(PerkId.LIGHT_STEP) : with(ShotTests.weapon(SetId.TITAN, WeaponKind.BOW, 1), PerkId.LIGHT_STEP);
                p.setItemInHand(hand, s);
                CoreTests.eq(h, 1f, RangedValues.walkFactor(p, 0, 1), "only held in " + hand);
                s.use(h.getLevel(), p, hand);
                h.assertTrue(p.isUsingItem(), "drawing in " + hand);
                double left = reached && hand == InteractionHand.MAIN_HAND ? 1 : 0.6;
                for (float[] keys : new float[][]{{1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {0.3f, 0.3f}}) { // the last: sneaking
                    double length = Math.hypot(keys[0], keys[1]);
                    GearScoreTests.near(h, left * Math.min(1, length), length * RangedValues.walkFactor(p, keys[0], keys[1]) * 0.2, 1e-6,
                            hand + (reached ? "" : ", the stage not reached") + ", the input " + keys[0] + ", " + keys[1]);
                }
                p.stopUsingItem();
                p.setItemInHand(hand, ItemStack.EMPTY);
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ III: Eagle Eye, Swift Escape

    /**
     * Eagle Eye: +1 % for each whole block from where the arrow left the bow to the nearest point of the target, at most 15 %;
     * wherever the shooter has gone since, on an extra arrow too. An Ender Arrow comes out right before its target and counts
     * from the shooter all the same.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW, skyAccess = true)
    public static void eagleEyeCountsBlocks(GameTestHelper h) {
        for (int x : new int[]{0, 15}) for (int z : new int[]{0, 15}) { // an Ender Arrow goes nowhere it would hang still
            BlockPos corner = h.absolutePos(new BlockPos(x, 2, z));
            CoreTests.untilTheyTick(h.getLevel(), corner.getX() >> 4, corner.getZ() >> 4, 0);
        }
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        Vec3 stands = p.position(), top = new Vec3(target.getX(), target.getBoundingBox().maxY, target.getZ());
        double[] blocks = {0.98, 1.02, 2.5, 14.98, 15.02, 40};
        int[] percent = {0, 1, 2, 14, 15, 15};
        try {
            for (int i = 0; i < blocks.length; i++) for (boolean extra : new boolean[]{false, true}) {
                p.moveTo(top.x, top.y + blocks[i] + 0.1 - p.getEyeHeight(), top.z); // an arrow leaves 0.1 below the eyes
                AbstractArrow a = shoot(h, p, bow(PerkId.EAGLE_EYE));
                GearScoreTests.near(h, blocks[i], Shot.of(a).from().distanceTo(top), 1e-3, "straight above the target");
                if (extra) extra(a);
                p.moveTo(stands);
                float whole = extra ? Math.round(plain() * RangedValues.VOLLEY) : plain();
                GearScoreTests.near(h, whole * (1 + 0.01 * percent[i]), ShotTestKit.damage(a, target), 1e-3, blocks[i] + " blocks" + (extra ? ", an extra arrow" : ""));
            }
            target.moveTo(h.absoluteVec(new Vec3(7.5, 2, 13.7)));
            p.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
            ShotTestKit.forget(p);
            AbstractArrow jumps = shoot(h, p, with(ShotTests.weapon(SetId.IMPERIAL, WeaponKind.BOW, 5), PerkId.EAGLE_EYE));
            h.assertTrue(jumps.position().distanceTo(p.position()) > 8, "an Ender Arrow: it comes out far ahead");
            target.setHealth(1000);
            target.invulnerableTime = 0;
            ShotTestKit.tick(jumps);
            GearScoreTests.near(h, 1.11 * RangedValues.damage(SetId.IMPERIAL, WeaponKind.BOW, 5), 1000 - target.getHealth(), 1e-3, "11.9 blocks from the shooter");
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    private static AttributeModifier swift(ServerPlayer p) {
        return p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Build.playerModifierId(PerkId.SWIFT_ESCAPE.key() + "_speed"));
    }

    /**
     * Swift Escape: a main hit, of a half draw too, gives +15 % speed for 2 s; the next starts them again and adds nothing. An
     * extra arrow gives none. Putting the bow away ends it, and an arrow that lands after that gives none, nor when the bow is
     * back in the hand.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void swiftEscapeAfterAMainHit(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        ItemStack s = bow(PerkId.SWIFT_ESCAPE);
        TrialTestKit.afterTest(h, () -> {
            target.discard();
            ShotTestKit.done(h, p);
        });
        ShotTestKit.damage(extra(shoot(h, p, s)), target);
        BuildTestKit.tick(p);
        h.assertTrue(swift(p) == null, "an extra arrow: none");
        ShotTestKit.damage(shoot(h, p, s, InteractionHand.MAIN_HAND, 10).get(0), target);
        h.assertTrue(swift(p) != null && swift(p).amount() == 0.15 && swift(p).operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                "a main hit: +15 % at once: " + swift(p));
        h.startSequence()
                .thenExecuteAfter(30, () -> {
                    ShotTestKit.damage(shoot(h, p, s), target);
                    BuildTestKit.tick(p);
                    CoreTests.eq(h, 0.15, swift(p).amount(), "a second hit adds nothing");
                })
                .thenExecuteAfter(39, () -> {
                    BuildTestKit.tick(p);
                    h.assertTrue(swift(p) != null, "but starts the 2 s again");
                })
                .thenExecuteAfter(1, () -> {
                    BuildTestKit.tick(p);
                    h.assertTrue(swift(p) == null, "over");
                    AbstractArrow late = shoot(h, p, s);
                    ShotTestKit.damage(shoot(h, p, s), target);
                    h.assertTrue(swift(p) != null, "a new hit");
                    putAway(p);
                    h.assertTrue(swift(p) == null, "the bow put away: it ends");
                    ShotTestKit.damage(late, target);
                    BuildTestKit.tick(p);
                    h.assertTrue(swift(p) == null, "an arrow that lands after that: none");
                    take(p, s);
                    BuildTestKit.tick(p);
                    h.assertTrue(swift(p) == null, "nor with the bow in the hand again");
                })
                .thenSucceed();
    }

    // ------------------------------------------------------------------ IV: Volley, Gale Arrow

    private static double yaw(AbstractArrow a) {
        return Mth.atan2(a.getDeltaMovement().x, a.getDeltaMovement().z) * Mth.RAD_TO_DEG;
    }

    /** One shot of {@code s} after {@code held} ticks: how many arrows it sent. */
    private static int count(GameTestHelper h, ServerPlayer p, ItemStack s, int held) {
        List<AbstractArrow> arrows = shoot(h, p, s, InteractionHand.MAIN_HAND, held);
        arrows.forEach(Entity::discard);
        return arrows.size();
    }

    /**
     * Volley: every 4th full shot sends two more arrows, 10 degrees to the left and to the right, as fast as its own, with
     * half its damage, its effects and its flame, for one arrow and one use, and nobody can pick them up. A half draw neither
     * counts nor starts the count again.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void volleyEveryFourthShot(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            ItemStack s = ShotTestKit.enchant(h, bow(PerkId.VOLLEY), Enchantments.FLAME, 1);
            for (int round = 0; round < 2; round++) {
                List<Integer> sent = new ArrayList<>();
                for (int held : new int[]{20, 20, 10, 19, 20}) sent.add(count(h, p, s, held));
                CoreTests.eq(h, List.of(1, 1, 1, 1, 1), sent, "three full shots and two half draws");
                int worn = s.getDamageValue();
                p.moveTo(p.getX(), p.getY(), p.getZ(), 30, -20);
                ItemStack tipped = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.SLOWNESS);
                List<AbstractArrow> arrows = ShotTestKit.shoot(h, p, s, InteractionHand.MAIN_HAND, 20, tipped);
                CoreTests.eq(h, 3, arrows.size(), "the 4th full shot");
                CoreTests.eq(h, worn + 1, s.getDamageValue(), "one use of the bow");
                CoreTests.eq(h, 63, p.getInventory().getItem(9).getCount(), "one arrow");
                AbstractArrow own = arrows.get(0);
                List<AbstractArrow> two = arrows.subList(1, 3);
                h.assertTrue(!Shot.of(own).extra() && own.pickup == AbstractArrow.Pickup.ALLOWED, "its own arrow as ever");
                Set<Long> sides = new HashSet<>();
                for (AbstractArrow a : two) {
                    sides.add(Math.round(Mth.wrapDegrees(yaw(a) - yaw(own)) * 10));
                    GearScoreTests.near(h, own.getDeltaMovement().length(), a.getDeltaMovement().length(), 1e-4, "as fast");
                    GearScoreTests.near(h, own.getDeltaMovement().y, a.getDeltaMovement().y, 1e-4, "as steep");
                    GearScoreTests.near(h, 0, a.position().distanceTo(Shot.of(own).from()), 1e-3, "from the bow");
                    CoreTests.eq(h, Shot.of(own).volley(), Shot.of(a), "an extra arrow of the same shot");
                    h.assertTrue(Shot.stack(a) == s && ItemStack.matches(Shot.weapon(own), Shot.weapon(a)), "of the same bow");
                    h.assertTrue(a.pickup == AbstractArrow.Pickup.CREATIVE_ONLY && a.isAddedToLevel(), "in the world, and nobody can pick it up");
                    h.assertTrue(own.isCritArrow() && !a.isCritArrow(), "only its own arrow trails crit stars");
                }
                CoreTests.eq(h, Set.of(-100L, 100L), sides, "10 degrees to the left and the right");
                for (AbstractArrow a : arrows) {
                    target.removeAllEffects();
                    target.clearFire();
                    CoreTests.eq(h, a == own ? plain() : (float) Math.floor(plain() * 0.5 + 0.5), ShotTestKit.damage(a, target), "half the damage each");
                    h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.isOnFire(), "the arrow's effect and the bow's flame");
                }
                p.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0);
            }
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Volley's limits: none from the off hand, which counts nothing either; each player has a count of their own; it starts
     * again when the bow leaves the main hand and at a logout or a respawn. Multishot's arrows are no volleys. Where the shot's
     * own arrow is an Ender Arrow, Volley's two leave from the bow.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void volleysCount(GameTestHelper h) {
        for (int x : new int[]{0, 15}) for (int z : new int[]{0, 15}) {
            BlockPos corner = h.absolutePos(new BlockPos(x, 2, z));
            CoreTests.untilTheyTick(h.getLevel(), corner.getX() >> 4, corner.getZ() >> 4, 0);
        }
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 1.5));
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 13.5));
        try {
            ItemStack s = bow(PerkId.VOLLEY);
            for (int i = 0; i < 4; i++) {
                List<AbstractArrow> arrows = shoot(h, p, s, InteractionHand.OFF_HAND, 20);
                CoreTests.eq(h, 1, arrows.size(), "from the off hand: shot " + (i + 1));
                arrows.forEach(Entity::discard);
            }
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (int i = 0; i < 3; i++) CoreTests.eq(h, 1, count(h, p, s, 20), "from the main hand after that: shot " + (i + 1));
            CoreTests.eq(h, 1, count(h, q, bow(PerkId.VOLLEY), 20), "another player's first shot");
            putAway(p);
            for (int i = 0; i < 3; i++) CoreTests.eq(h, 1, count(h, p, s, 20), "the bow in the hand again: shot " + (i + 1));
            Build.forget(p.getUUID());
            for (int i = 0; i < 3; i++) CoreTests.eq(h, 1, count(h, p, s, 20), "after a respawn: shot " + (i + 1));
            CoreTests.eq(h, 3, count(h, p, s, 20), "the 4th");
            ItemStack many = ShotTestKit.enchant(h, bow(PerkId.VOLLEY), Enchantments.MULTISHOT, 1);
            CoreTests.eq(h, List.of(3, 3, 3, 5), List.of(count(h, p, many, 20), count(h, p, many, 20), count(h, p, many, 20), count(h, p, many, 20)), "with Multishot");

            ItemStack ender = with(ShotTests.weapon(SetId.IMPERIAL, WeaponKind.BOW, 5), PerkId.VOLLEY);
            for (int i = 0; i < 3; i++) count(h, p, ender, 20);
            p.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
            ShotTestKit.forget(p);
            List<AbstractArrow> arrows = shoot(h, p, ender, InteractionHand.MAIN_HAND, 20);
            CoreTests.eq(h, 3, arrows.size(), "an Ender Arrow's volley");
            h.assertTrue(arrows.get(0).position().distanceTo(p.getEyePosition()) > 8, "its own arrow has jumped");
            for (AbstractArrow a : arrows.subList(1, 3)) {
                GearScoreTests.near(h, 0.1, a.position().distanceTo(p.getEyePosition()), 1e-3, "the two others leave the bow");
                GearScoreTests.near(h, 10, Math.abs(Mth.wrapDegrees(yaw(a) - yaw(arrows.get(0)))), 0.02, "to its sides");
            }
        } finally {
            target.discard();
            ShotTestKit.done(h, p, q);
        }
        h.succeed();
    }

    /**
     * Volley is for a group. On a single target its two arrows add nothing: they meet it in the hurt cooldown of the shot's own,
     * where vanilla refuses a hit that is no stronger, and bounce off. Beside it each deals half of the shot to whom it meets.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void volleyAddsNothingOnASingleTarget(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity near = ShotTestKit.dummy(h, new Vec3(7.5, 2, 4.5)), far = ShotTestKit.dummy(h, new Vec3(7.5, 2, 9.5));
        double beside = 8 * Math.tan(Math.toRadians(10));
        LivingEntity left = ShotTestKit.dummy(h, new Vec3(7.5 + beside, 2, 9.5)), right = ShotTestKit.dummy(h, new Vec3(7.5 - beside, 2, 9.5));
        try {
            ItemStack s = bow(PerkId.VOLLEY);
            for (int i = 0; i < 3; i++) count(h, p, s, 20);
            List<AbstractArrow> arrows = flown(h, p, s);
            CoreTests.eq(h, plain(), lost(near), "a single target loses what the shot's own arrow deals");
            h.assertTrue(arrows.get(0).isRemoved() && arrows.stream().skip(1).allMatch(a -> Shot.of(a) == null), "all three met it, the other two bounced off");
            CoreTests.eq(h, List.of(0f, 0f, 0f), List.of(lost(far), lost(left), lost(right)), "and nobody else");
            near.discard();
            for (int i = 0; i < 3; i++) count(h, p, s, 20);
            flown(h, p, s);
            float half = Math.round(plain() * RangedValues.VOLLEY);
            CoreTests.eq(h, List.of(plain(), half, half), List.of(lost(far), lost(left), lost(right)), "a target and one on each side of it");
        } finally {
            List.of(near, far, left, right).forEach(Entity::discard);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A volley, five ticks after it was shot. */
    private static List<AbstractArrow> flown(GameTestHelper h, ServerPlayer p, ItemStack s) {
        List<AbstractArrow> arrows = shoot(h, p, s, InteractionHand.MAIN_HAND, 20);
        CoreTests.eq(h, 3, arrows.size(), "a volley");
        for (int i = 0; i < 5; i++) for (AbstractArrow a : arrows) if (!a.isRemoved()) ShotTestKit.tick(a);
        return arrows;
    }

    private static int gained(ItemStack s) {
        return Stages.resonance(s);
    }

    /**
     * What Volley's arrows kill feeds the bow that shot them, not its equal in the hand by then: while the two are equal, and
     * once the kill of the shot's own arrow has made them differ.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void volleysKillsFeedTheirBow(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        List<LivingEntity> weak = new ArrayList<>();
        try {
            for (boolean ownFirst : new boolean[]{false, true}) {
                ItemStack shot = with(ShotTests.weapon(SetId.TITAN, WeaponKind.BOW, 4), PerkId.VOLLEY);
                shot.set(Titans.ELEMENT.get(), Element.FROST);
                for (int i = 0; i < 3; i++) count(h, p, shot, 20);
                List<AbstractArrow> arrows = shoot(h, p, shot, InteractionHand.MAIN_HAND, 20);
                CoreTests.eq(h, 3, arrows.size(), "a volley");
                ItemStack twin = shot.copy();
                BuildTestKit.hold(p, twin);
                p.getInventory().setItem(20, shot);
                for (int i = 0; i < 3; i++) {
                    LivingEntity k = h.spawnWithNoFreeWill(EntityType.HUSK, AT);
                    weak.add(k);
                    k.setHealth(1);
                    ShotTestKit.hit(arrows.get(ownFirst ? i : 2 - i), k, FLIES);
                    h.assertTrue(k.isDeadOrDying(), "it kills");
                    CoreTests.eq(h, List.of(7 * (i + 1), 0), List.of(gained(shot), gained(twin)), (ownFirst ? "its own arrow first" : "Volley's arrows first") + ", kill " + (i + 1)
                            + ": what the bow that shot and its twin have");
                    k.discard();
                }
            }
        } finally {
            weak.forEach(Entity::discard);
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Gale Arrow: every arrow flies half again as fast, a half draw's, Multishot's and Volley's too, on top of the Ender
     * Colossus's splitters: 5.85 blocks a tick with three. The damage stays the weapon's number, with Power V as well. Not from
     * the off hand, and no other bow's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void galeArrowsFlyHalfAgainAsFast(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (int n : new int[]{0, 3}) {
                ItemStack s = bow(PerkId.GALE_ARROW);
                if (n > 0) BuildTestKit.sockets(s, "ender_colossus", "ender_colossus", "ender_colossus");
                ShotTestKit.enchant(h, ShotTestKit.enchant(h, s, Enchantments.MULTISHOT, 1), Enchantments.POWER, 5);
                List<AbstractArrow> arrows = shoot(h, p, s, InteractionHand.MAIN_HAND, 20);
                CoreTests.eq(h, 3, arrows.size(), "a shot and two extra arrows");
                for (AbstractArrow a : arrows) {
                    GearScoreTests.near(h, 4.5 * (1 + 0.1 * n), a.getDeltaMovement().length(), 0.15, n + " splitters: the speed of each"); // vanilla's spread
                    CoreTests.eq(h, plain() + 5, ShotTestKit.damage(a, target), n + " splitters: the damage at that speed");
                }
            }
            GearScoreTests.near(h, 1.5 * shoot(h, p, bow(), InteractionHand.MAIN_HAND, 10).get(0).getDeltaMovement().length(),
                    shoot(h, p, bow(PerkId.GALE_ARROW), InteractionHand.MAIN_HAND, 10).get(0).getDeltaMovement().length(), 0.1, "a half draw");
            GearScoreTests.near(h, 3, offHand(h, p, bow(PerkId.GALE_ARROW)).getDeltaMovement().length(), 0.1, "from the off hand");
            BuildTestKit.hold(p, bow(PerkId.GALE_ARROW));
            GearScoreTests.near(h, 3, offHand(h, p, bow()).getDeltaMovement().length(), 0.1, "one without it in the off hand, one with it in the main hand");
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ V: Comet Arrow

    /** Full main hits of {@code s} on {@code target}, one after the other. */
    private static void hits(GameTestHelper h, ServerPlayer p, ItemStack s, LivingEntity target, int n) {
        for (int i = 0; i < n; i++) ShotTestKit.damage(shoot(h, p, s), target);
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    /**
     * Comet Arrow: every 5th full main hit, on whichever targets, bursts: the other monsters within 3 blocks of the target
     * take 60 % of the shot's damage, bosses' or not; not the target itself, one farther off, a villager, a pet, a player or a
     * realm seal. It sets nothing on fire and breaks nothing. A half draw's hit and an extra arrow's do not count.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void cometBurstsAtTheFifthHit(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), q = Bosses2Tests.survivalPlayer(h, AT.add(-1.5, 0, 0));
        Bosses2Tests.hurtable(q);
        q.setHealth(q.getMaxHealth());
        LivingEntity target = ShotTestKit.dummy(h, AT), near = ShotTestKit.dummy(h, AT.add(2.5, 0, 0)), edge = ShotTestKit.dummy(h, AT.add(0, 0, 3.2)),
                far = ShotTestKit.dummy(h, AT.add(0, 0, 4.2)), other = ShotTestKit.dummy(h, new Vec3(1.5, 2, 13.5));
        LivingEntity villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, AT.add(1.5, 0, 1.5));
        Wolf pet = h.spawnWithNoFreeWill(EntityType.WOLF, AT.add(-1.5, 0, 1.5));
        pet.tame(p);
        RealmSeal seal = Ascendant.REALM_SEAL.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(AT.add(0, 0, -2));
        seal.moveTo(at.x, at.y, at.z);
        seal.setNoGravity(true);
        h.getLevel().addFreshEntity(seal);
        float sealed = seal.getHealth();
        h.setBlock(new BlockPos(7, 2, 9), Blocks.TORCH);
        List<LivingEntity> spared = List.of(far, villager, pet, q, other);
        try {
            ItemStack s = bow(PerkId.COMET_ARROW);
            for (int round = 0; round < 2; round++) {
                hits(h, p, s, target, 2);
                ShotTestKit.damage(shoot(h, p, s, InteractionHand.MAIN_HAND, 10).get(0), target);
                ShotTestKit.damage(extra(shoot(h, p, s)), target);
                hits(h, p, s, other, 1);
                other.setHealth(1000);
                hits(h, p, s, target, 1);
                h.assertTrue(lost(near) == 0 && lost(edge) == 0, "four full main hits, a half draw's and an extra arrow's: no burst");
                int fx = PlayerFx.sentBy(p).size();
                near.invulnerableTime = 20; // it comes through the hurt cooldown
                CoreTests.eq(h, plain(), ShotTestKit.damage(shoot(h, p, s), target), "the target of the 5th: the arrow alone");
                for (LivingEntity e : List.of(near, edge)) {
                    GearScoreTests.near(h, 0.60 * plain(), lost(e), 1e-3, "60 % of it to a monster within 3 blocks");
                    h.assertFalse(e.isOnFire(), "no fire");
                    e.setHealth(1000);
                }
                for (LivingEntity e : spared) CoreTests.eq(h, 0f, lost(e), "spared: " + e.getType());
                CoreTests.eq(h, sealed, seal.getHealth(), "a realm seal");
                h.assertBlockPresent(Blocks.TORCH, new BlockPos(7, 2, 9));
                List<PlayerFx.Sent> sent = PlayerFx.sentBy(p).subList(fx, PlayerFx.sentBy(p).size());
                CoreTests.eq(h, List.of(Fx2.Kind.DOME, Fx2.Kind.DEBRIS), sent.stream().map(e -> e.spec().kind()).toList(), "a bubble and splinters");
            }
        } finally {
            for (Entity e : List.of(target, near, edge, far, other, villager, pet, seal)) e.discard();
            h.setBlock(new BlockPos(7, 2, 9), Blocks.AIR);
            ShotTestKit.done(h, p, q);
        }
        h.succeed();
    }

    /**
     * The comet's count is the bow's in the hand: it is gone once the bow is put away, at a logout and at a respawn; an arrow
     * that lands while the bow is away does not count, nor does it burst as the 5th. Another bow with the perk goes on with it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void cometCountsForTheBowInTheHand(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT), near = ShotTestKit.dummy(h, AT.add(2, 0, 0));
        try {
            ItemStack s = bow(PerkId.COMET_ARROW);
            hits(h, p, s, target, 4);
            AbstractArrow fifth = shoot(h, p, s);
            putAway(p);
            ShotTestKit.damage(fifth, target);
            CoreTests.eq(h, 0f, lost(near), "the 5th lands after the bow was put away: no burst");
            take(p, s);
            hits(h, p, s, target, 4);
            CoreTests.eq(h, 0f, lost(near), "and it was no first one of a new count");
            Build.forget(p.getUUID());
            hits(h, p, s, target, 4);
            CoreTests.eq(h, 0f, lost(near), "a respawn forgets the count");
            AbstractArrow flies = shoot(h, p, s);
            take(p, with(ShotTests.weapon(SetId.VOID, WeaponKind.BOW, 5), PerkId.COMET_ARROW));
            ShotTestKit.damage(flies, target);
            GearScoreTests.near(h, 0.60 * plain(), lost(near), 1e-3, "another bow with the perk in the hand: the 5th bursts, with the damage of the bow that shot it");
        } finally {
            target.discard();
            near.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A comet at a boss bursts for the monsters beside it, and one at a monster for the boss beside it: a hit of its own, under its 8 % cap. */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void cometReachesABoss(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(9, 2, 9));
        boss.setNoAi(true);
        boss.skipIntro();
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(6.5, 2, 9.5));
        try {
            ItemStack s = bow(PerkId.COMET_ARROW);
            hits(h, p, s, target, 4);
            float before = boss.getHealth();
            hits(h, p, s, target, 1);
            float took = before - boss.getHealth();
            h.assertTrue(took > 0 && took <= 0.6f * plain() + 1e-3, "the boss beside the target: " + took);
            hits(h, p, s, target, 4);
            target.setHealth(1000);
            boss.invulnerableTime = 0;
            ShotTestKit.hit(shoot(h, p, s), boss, FLIES);
            GearScoreTests.near(h, 0.6 * plain(), lost(target), 1e-3, "at a boss: 60 % of the shot's damage before its armour");
        } finally {
            target.discard();
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ V: Skyhunter

    private static final double GRAVITY = 0.08;

    private static boolean glides(ServerPlayer p) {
        double g = p.getAttributeValue(Attributes.GRAVITY);
        boolean on = Math.abs(g - GRAVITY * 0.2) < 1e-6;
        if (!on && Math.abs(g - GRAVITY) > 1e-6) throw new IllegalStateException("neither a glide's gravity nor a whole one: " + g);
        if (on != BowPerks.glides(p)) throw new IllegalStateException("glides() says " + BowPerks.glides(p) + " at gravity " + g);
        return on;
    }

    /** One server tick of a player who is in the air and falls (or rises), or stands. */
    private static boolean tick(ServerPlayer p, boolean ground, double fallen) {
        p.setOnGround(ground);
        p.fallDistance = (float) fallen;
        Build.syncPlayer(p);
        BuildEvents.onTick(new PlayerTickEvent.Post(p));
        return glides(p);
    }

    private static void draw(GameTestHelper h, ServerPlayer p, ItemStack s, InteractionHand hand) {
        p.stopUsingItem();
        if (hand == InteractionHand.MAIN_HAND) take(p, s);
        else p.setItemInHand(hand, s);
        p.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
        s.use(h.getLevel(), p, hand);
        h.assertTrue(p.isUsingItem(), "it draws " + s);
    }

    /** Back to where it started: the player's own ticks let it sink to the floor, and that is a landing. */
    private static void up(GameTestHelper h, ServerPlayer p) {
        p.moveTo(h.absoluteVec(new Vec3(7.5, 7, 7.5)));
        p.setDeltaMovement(Vec3.ZERO);
    }

    /** A landing, and a new fall with the bow drawn. */
    private static boolean fallsAgain(GameTestHelper h, ServerPlayer p, ItemStack s) {
        h.assertFalse(tick(p, true, 0), "on the ground: none");
        draw(h, p, s, InteractionHand.MAIN_HAND);
        return tick(p, false, 0.5);
    }

    /**
     * Skyhunter: who draws the bow in the main hand and falls has a fifth of the gravity, for 40 ticks between two landings;
     * the ticks run only while they do. Not while they stand, rise, only hold the bow, draw one without the perk, in the off
     * hand or a crossbow, nor Grounded or under a bound sky.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void skyhunterGlidesWhileDrawing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 7, 7.5));
        ItemStack s = bow(PerkId.SKYHUNTER);
        try {
            take(p, s);
            h.assertFalse(tick(p, false, 1), "only held: none");
            draw(h, p, s, InteractionHand.MAIN_HAND);
            h.assertFalse(tick(p, true, 0), "drawn on the ground: none");
            p.setDeltaMovement(0, 0.42, 0);
            h.assertFalse(tick(p, false, 0), "jumping off it: none");
            p.setDeltaMovement(Vec3.ZERO);
            int glided = 0;
            for (int i = 0; i < 10; i++) if (tick(p, false, 1 + i)) glided++;
            CoreTests.eq(h, 10, glided, "drawing and falling: from the first tick on");
            CoreTests.eq(h, GRAVITY, SafePush.gravity(p), "a push is judged by the whole gravity");
            p.stopUsingItem();
            for (int i = 0; i < 20; i++) h.assertFalse(tick(p, false, 12 + i), "the string let go: none");
            draw(h, p, s, InteractionHand.MAIN_HAND);
            for (int i = 0; i < 50; i++) if (tick(p, false, 40 + i)) glided++;
            CoreTests.eq(h, 40, glided, "drawn again: 40 ticks in all");
            h.assertFalse(tick(p, false, 100), "then no more in this fall");
            h.assertTrue(fallsAgain(h, p, s), "a landing gives them back");

            for (ItemStack none : List.of(bow(), ShotTests.weapon(SetId.TITAN, WeaponKind.CROSSBOW, 5))) h.assertFalse(fallsAgain(h, p, none), "drawing " + none + ": none");
            h.assertFalse(tick(p, true, 0), "on the ground: none");
            take(p, bow(PerkId.SKYHUNTER));
            draw(h, p, bow(PerkId.SKYHUNTER), InteractionHand.OFF_HAND);
            h.assertFalse(tick(p, false, 1), "the one in the off hand drawn: none");
            p.stopUsingItem();
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

            h.assertTrue(fallsAgain(h, p, s), "a new fall");
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 100));
            h.assertFalse(tick(p, false, 2), "Grounded: it stops");
            p.removeEffect(GroundedEffect.GROUNDED);
            h.assertTrue(fallsAgain(h, p, s), "free again");
            SkyBinding.BOUND_FOR_TESTS.add(p.getUUID());
            h.assertFalse(tick(p, false, 2), "under a bound sky: it stops");
        } finally {
            SkyBinding.BOUND_FOR_TESTS.remove(p.getUUID());
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * What takes Skyhunter's gravity off at once: the bow out of the hand, a push, a knockback, a death, another dimension.
     * None of them gives it back before the next landing; the holder's own Double Jump does not end it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void skyhuntersGlideEnds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 7, 7.5));
        ItemStack s = bow(PerkId.SKYHUNTER);
        ServerLevel here = h.getLevel(), nether = here.getServer().getLevel(Level.NETHER);
        try {
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.BOOTS.get(), 5, PerkId.DOUBLE_JUMP));
            h.assertTrue(fallsAgain(h, p, s), "a fall");
            putAway(p);
            h.assertFalse(glides(p), "the bow out of the hand: over in the tick that notices it");
            draw(h, p, s, InteractionHand.MAIN_HAND);
            for (int i = 1; i < 4; i++) h.assertFalse(tick(p, false, i), "taken up again in the same fall: none");
            putAway(p);
            for (int i = 4; i < 7; i++) tick(p, false, i);
            draw(h, p, s, InteractionHand.MAIN_HAND);
            h.assertFalse(tick(p, false, 7), "nor after a while with something else in the hand");
            up(h, p);
            h.assertTrue(fallsAgain(h, p, s), "after a landing");
            putAway(p);
            tick(p, true, 0);
            up(h, p);
            for (int i = 1; i < 7; i++) tick(p, false, i);
            draw(h, p, s, InteractionHand.MAIN_HAND);
            h.assertTrue(tick(p, false, 7), "a landing with something else in the hand, then deep in the next fall: it starts");

            p.hurtMarked = true;
            h.assertFalse(tick(p, false, 1), "a push: over");
            p.hurtMarked = false;
            h.assertFalse(tick(p, false, 2), "until the next landing");
            h.assertTrue(fallsAgain(h, p, s), "after it");
            p.knockback(0.4, 1, 0);
            h.assertFalse(glides(p), "a knockback: over at once");
            p.hurtMarked = false;
            p.setDeltaMovement(Vec3.ZERO);
            h.assertFalse(tick(p, false, 2), "until the next landing");

            h.assertTrue(fallsAgain(h, p, s), "after it");
            p.setDeltaMovement(Vec3.ZERO);
            h.assertTrue(BootsPerks.doubleJump(p), "a Double Jump");
            h.assertFalse(tick(p, false, 0), "rising: none");
            p.hurtMarked = false;
            p.setDeltaMovement(Vec3.ZERO);
            h.assertTrue(tick(p, false, 0.5), "and down again: it goes on");

            p.setServerLevel(nether);
            try {
                h.assertFalse(tick(p, false, 2), "another dimension: over");
            } finally {
                p.setServerLevel(here);
            }
            h.assertTrue(fallsAgain(h, p, s), "after a landing");
            p.setHealth(0);
            h.assertFalse(tick(p, false, 2), "dead: over");
            p.setHealth(20);
            Build.forget(p.getUUID());
            BuildTestKit.tick(p);
            h.assertTrue(fallsAgain(h, p, s), "after a respawn");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Skyhunter on a client's own fall, two ticks from its server: from a standstill high up, 40 ticks of it fall about 15
     * blocks where a plain fall is at 50; after them it falls as ever. The server counts every block it fell, as without the
     * perk: a landing hurts by the blocks, and a glide takes none off.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW, skyAccess = true, timeoutTicks = 200)
    public static void skyhuntersFall(GameTestHelper h) {
        MovingClient[] pair = new MovingClient[2]; // with the perk, without it
        double[] at40 = new double[2];
        float[] fallen = new float[2];
        TrialTestKit.afterTest(h, () -> {
            for (MovingClient c : pair) if (c != null) CoreTests.removePlayers(h, c.p);
        });
        for (int i = 0; i < 2; i++) {
            MovingClient c = pair[i] = new MovingClient(h, new Vec3(4.5 + 6 * i, 2, 7.5), Blocks.STONE, 2, false);
            c.walks = false;
            ItemStack s = i == 0 ? bow(PerkId.SKYHUNTER) : bow();
            c.server = k -> {
                if (k.t == 5) k.teleport(new Vec3(4.5 + 6 * (k == pair[0] ? 0 : 1), 90, 7.5));
                if (k.t == 4) draw(h, k.p, s, InteractionHand.MAIN_HAND);
            };
        }
        h.onEachTick(() -> {
            for (int i = 0; i < 2; i++) {
                MovingClient c = pair[i];
                if (c.t > 60) continue;
                c.tick();
                if (c.t == 47) {
                    at40[i] = 88 - c.height();
                    fallen[i] = c.p.fallDistance;
                }
            }
            if (pair[0].t <= 60) return;
            h.assertTrue(at40[0] > 13 && at40[0] < 17, "40 ticks with it: about 15 blocks: " + at40[0]);
            h.assertTrue(at40[1] > 45, "without it: " + at40[1]);
            for (int i = 0; i < 2; i++) GearScoreTests.near(h, at40[i], fallen[i], 1, "the server counts the blocks fallen");
            h.assertFalse(glides(pair[0].p), "after them its gravity is whole");
            h.assertTrue(88 - pair[0].height() > at40[0] + 8, "and it falls faster: " + (88 - pair[0].height()));
            h.succeed();
        });
    }

    /**
     * A push that comes before the glide rules it out as one that ends it, until the next landing: a knockback or a push while
     * the player still rises, or between two shots of one fall. Their own Double Jump before it is none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void noGlideAfterAPush(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 7, 7.5));
        ItemStack s = bow(PerkId.SKYHUNTER);
        Runnable knockback = () -> p.knockback(0.4, 1, 0), push = () -> p.hurtMarked = true;
        try {
            BuildTestKit.wear(p, BuildTestKit.piece(Empire.BOOTS.get(), 5, PerkId.DOUBLE_JUMP));
            for (Runnable pushed : List.of(knockback, push)) {
                up(h, p);
                String what = pushed == push ? "a push " : "a knockback ";
                h.assertFalse(tick(p, true, 0), "on the ground: none");
                draw(h, p, s, InteractionHand.MAIN_HAND);
                h.assertFalse(tick(p, false, 0), "rising: none");
                pushed.run();
                h.assertFalse(tick(p, false, 0), what + "while rising: none");
                calm(p);
                for (int i = 1; i < 4; i++) h.assertFalse(tick(p, false, i), what + "while rising: none in the fall after it");

                h.assertTrue(fallsAgain(h, p, s), "after a landing");
                p.stopUsingItem();
                h.assertFalse(tick(p, false, 1), "shot");
                pushed.run();
                h.assertFalse(tick(p, false, 2), what + "between two shots: none");
                calm(p);
                draw(h, p, s, InteractionHand.MAIN_HAND);
                for (int i = 3; i < 6; i++) h.assertFalse(tick(p, false, i), what + "between two shots: none in the rest of the fall");
            }
            h.assertFalse(tick(p, true, 0), "on the ground: none");
            draw(h, p, s, InteractionHand.MAIN_HAND);
            tick(p, false, 0);
            h.assertTrue(BootsPerks.doubleJump(p), "a Double Jump");
            h.assertFalse(tick(p, false, 0), "rising: none");
            calm(p);
            h.assertTrue(tick(p, false, 0.5), "and down again: it starts");
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Skyhunter and Air Step in one fall, on clients two ticks from their server that walk off an edge with the bow drawn: Air
     * Step holds them once, and then they glide for 40 ticks, as neither the motion its hover sends nor its end is a push. A
     * real push while it holds them ends both, until the next landing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW, skyAccess = true, timeoutTicks = 200)
    public static void airStepIsNoPush(GameTestHelper h) {
        MovingClient[] pair = new MovingClient[2]; // left alone, pushed in the hover's third tick
        int[] glided = new int[2], hovered = new int[2];
        TrialTestKit.afterTest(h, () -> {
            for (MovingClient c : pair) if (c != null) CoreTests.removePlayers(h, c.p);
            for (int i = 0; i < 2; i++) for (int x = 11; x <= 15; x++) h.setBlock(new BlockPos(x, 60, 4 + 6 * i), Blocks.AIR);
        });
        for (int i = 0; i < 2; i++) {
            int lane = i;
            for (int x = 11; x <= 15; x++) h.setBlock(new BlockPos(x, 60, 4 + 6 * i), Blocks.STONE);
            MovingClient c = pair[i] = new MovingClient(h, new Vec3(13.5, 61, 4.5 + 6 * i), Blocks.STONE, 2, false);
            BuildTestKit.wear(c.p, BuildTestKit.piece(Empire.BOOTS.get(), 5, PerkId.AIR_STEP));
            c.server = k -> {
                if (k.t == 2) draw(h, k.p, bow(PerkId.SKYHUNTER), InteractionHand.MAIN_HAND);
                if (BowPerks.glides(k.p)) glided[lane]++;
                if (!BootsPerks.hovers(k.p) || ++hovered[lane] != 3 || lane == 0) return;
                k.p.setDeltaMovement(-0.6, 0, 0);
                k.p.hasImpulse = k.p.hurtMarked = true;
            };
        }
        h.onEachTick(() -> {
            boolean falls = false;
            for (MovingClient c : pair) {
                if (c.height() <= -30) continue;
                c.tick();
                falls = true;
            }
            if (falls) return;
            CoreTests.eq(h, List.of(1, 10, 40), List.of(pair[0].hovers, hovered[0], glided[0]), "hovers, ticks of it, ticks glided after it");
            CoreTests.eq(h, List.of(1, 3, 0), List.of(pair[1].hovers, hovered[1], glided[1]), "pushed in its third tick");
            h.succeed();
        });
    }

    /** The push has gone out to the client. */
    private static void calm(ServerPlayer p) {
        p.hurtMarked = false;
        p.setDeltaMovement(Vec3.ZERO);
    }

    // ------------------------------------------------------------------ the caps

    /**
     * With Taut String's 5 % and Eagle Eye's 15 %, three First Ascendant splitters come to +35 %: all of it on a monster, +30 %
     * on a boss and on another player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOSS)
    public static void theCapCoversTheBowsPerks(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), struck = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 4.5));
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), new BlockPos(10, 2, 9));
        boss.setNoAi(true);
        boss.skipIntro();
        LivingEntity target = ShotTestKit.dummy(h, AT);
        Vec3 stands = p.position();
        float[] lost = {0, 0};
        try {
            boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024); // no arrow here meets its 8 % cap
            boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
            boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
            for (int i = 0; i < 2; i++) {
                ItemStack s = i == 0 ? bow() : BuildTestKit.sockets(bow(PerkId.TAUT_STRING, PerkId.EAGLE_EYE), "first_ascendant", "first_ascendant", "first_ascendant");
                AbstractArrow[] a = new AbstractArrow[3];
                for (int k = 0; k < 3; k++) {
                    p.moveTo(stands.x, stands.y + 30, stands.z);
                    a[k] = shoot(h, p, s);
                    p.moveTo(stands);
                }
                GearScoreTests.near(h, plain() * (i == 0 ? 1 : 1.35), ShotTestKit.damage(a[0], target), 1e-3, "a monster: the whole sum");
                boss.setHealth(1000);
                boss.invulnerableTime = 0;
                ShotTestKit.hit(a[1], boss, FLIES);
                float took = 1000 - boss.getHealth();
                if (i == 1) GearScoreTests.near(h, 1.30, took / lost[0], 2e-3, "a boss: +30 %");
                lost[0] = took;
                WeaponPowerTests.ready(h, struck, new Vec3(3.5, 2, 4.5));
                AbstractArrow at = a[2];
                ShotTestKit.withPvp(h, () -> ShotTestKit.hit(at, struck, FLIES));
                GearScoreTests.near(h, plain() * (i == 0 ? 1 : 1.30), 100 - struck.getHealth(), 1e-3, "a player: +30 %");
            }
            GearScoreTests.near(h, 0.15, 3 * PowerValues.ASCENDANT_DAMAGE, 1e-6, "the splitters' share");
        } finally {
            target.discard();
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.removePlayers(h, struck);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the arrow's way on the client

    /** The arrow's tracker, as the server makes it when the arrow comes into the world. */
    private static ServerEntity tracker(GameTestHelper h, AbstractArrow a) {
        return new ServerEntity(h.getLevel(), a, EntityType.ARROW.updateInterval(), true, packet -> {});
    }

    /** What {@code watcher}'s client is told of {@code a} by its tracker: its copy of the arrow, as those packets make it. */
    private static AbstractArrow told(GameTestHelper h, ServerPlayer watcher, AbstractArrow a, ServerEntity tracker, List<ArrowMotion> motions) {
        watcher.connection.resumeFlushing(); // the server holds a tick's packets back until its end
        Queue<Object> out = ((EmbeddedChannel) watcher.connection.getConnection().channel()).outboundMessages();
        out.clear();
        tracker.addPairing(watcher);
        AbstractArrow copy = new Arrow(EntityType.ARROW, h.getLevel());
        for (Object o : out) for (Object each : o instanceof ClientboundBundlePacket b ? b.subPackets() : List.of(o)) {
            if (each instanceof ClientboundAddEntityPacket add) copy.recreateFromPacket(add);
            if (each instanceof ClientboundSetEntityMotionPacket m) copy.lerpMotion(m.getXa(), m.getYa(), m.getZa());
            if (each instanceof ClientboundCustomPayloadPacket c && c.payload() instanceof ArrowMotion m) {
                motions.add(m);
                m.apply(copy);
            }
        }
        for (AbstractArrow each : List.of(a, copy)) each.setNoPhysics(true); // through the walls of the test
        return copy;
    }

    /** The arrow on both sides for {@code ticks}; the client hears of its motion from vanilla again before tick {@code repeat}. How far apart they are. */
    private static double apart(AbstractArrow a, AbstractArrow copy, int ticks, int repeat) {
        for (int i = 0; i < ticks; i++) {
            if (i == repeat) {
                ClientboundSetEntityMotionPacket m = new ClientboundSetEntityMotionPacket(a);
                copy.lerpMotion(m.getXa(), m.getYa(), m.getZa());
            }
            a.setOldPosAndRot();
            a.tick();
            ArrowMotion.uncut(copy);
            copy.setOldPosAndRot();
            copy.tick();
            ArrowMotion.remember(copy);
        }
        return a.position().distanceTo(copy.position());
    }

    /**
     * An arrow faster than vanilla's packets say (3.9 blocks a tick on an axis) flies on a watcher's client as on the server,
     * in whichever direction, also after vanilla sends its motion again. Only such an arrow of ours sends more than vanilla: not
     * one that is slower or turned so that no axis is too fast, not a vanilla bow's, and nothing to a client without the mod.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void aFastArrowsWayOnTheClient(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), watcher = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 1.5)), other = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 1.5));
        NetworkRegistry.onMinecraftRegister(watcher.connection.getConnection(), Set.of(ArrowMotion.TYPE.id()));
        ItemStack gale = bow(PerkId.GALE_ARROW), fastest = BuildTestKit.sockets(bow(PerkId.GALE_ARROW), "ender_colossus", "ender_colossus", "ender_colossus");
        try {
            for (ItemStack s : List.of(gale, fastest)) for (float yaw : new float[]{0, 22.5f, 45}) for (int repeat : new int[]{-1, 3}) {
                String what = (s == gale ? "a Gale Arrow, yaw " : "one with three splitters, yaw ") + yaw + ", again at " + repeat;
                p.moveTo(p.getX(), p.getY(), p.getZ(), yaw, 0);
                AbstractArrow a = shoot(h, p, s);
                boolean cut = new ClientboundSetEntityMotionPacket(a).getZa() < a.getDeltaMovement().z - 0.001;
                h.assertTrue(cut || yaw == 45, what + ": vanilla cuts it");
                List<ArrowMotion> motions = new ArrayList<>();
                AbstractArrow copy = told(h, watcher, a, tracker(h, a), motions);
                CoreTests.eq(h, cut ? 1 : 0, motions.size(), what + ": its true motion is sent if vanilla cuts it");
                double after5 = apart(a, copy, 5, repeat), after10 = apart(a, copy, 5, -1);
                h.assertTrue(after5 < 0.05 && after10 < 0.05, what + ": as on the server after 5 and 10 ticks: " + after5 + ", " + after10);
                a.discard();
            }
            p.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0);
            AbstractArrow plain = shoot(h, p, bow()), vanilla = shoot(h, p, new ItemStack(Items.BOW)), foreign = shoot(h, p, gale);
            vanilla.setDeltaMovement(0, 0, 5);
            List<ArrowMotion> none = new ArrayList<>();
            told(h, watcher, plain, tracker(h, plain), none);
            told(h, watcher, vanilla, tracker(h, vanilla), none);
            told(h, other, foreign, tracker(h, foreign), none);
            CoreTests.eq(h, List.of(), none, "a slower one, a vanilla bow's, and a client without the mod: nothing");
        } finally {
            ShotTestKit.done(h, p, watcher, other);
        }
        h.succeed();
    }

    /**
     * Whoever begins to track a fast arrow later, towards whom it flies, sees it where it is and not where vanilla last said it
     * was, up to 20 ticks ago.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BOW)
    public static void aLateWatcherSeesTheArrowInItsPlace(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h), watcher = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 1.5));
        NetworkRegistry.onMinecraftRegister(watcher.connection.getConnection(), Set.of(ArrowMotion.TYPE.id()));
        try {
            for (int late : new int[]{1, 5, 9, 15}) {
                // 4.5 blocks a tick, or 5.85 with splitters: after 15 ticks still faster than vanilla says
                AbstractArrow a = shoot(h, p, late < 15 ? bow(PerkId.GALE_ARROW) : BuildTestKit.sockets(bow(PerkId.GALE_ARROW), "ender_colossus", "ender_colossus", "ender_colossus"));
                ServerEntity tracker = tracker(h, a);
                a.setNoPhysics(true); // through the walls of the test
                for (int i = 0; i < late; i++) a.tick();
                List<ArrowMotion> motions = new ArrayList<>();
                AbstractArrow copy = told(h, watcher, a, tracker, motions);
                CoreTests.eq(h, 1, motions.size(), "tracked from tick " + late + " on: its true motion is sent");
                GearScoreTests.near(h, 0, a.position().distanceTo(copy.position()), 0.05, "tracked from tick " + late + " on: where it appears");
                GearScoreTests.near(h, 0, apart(a, copy, 5, -1), 0.05, "tracked from tick " + late + " on: five ticks later");
                a.discard();
            }
        } finally {
            ShotTestKit.done(h, p, watcher);
        }
        h.succeed();
    }
}
