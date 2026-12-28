package com.celestialascent.test;

import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.weapons.ranged.CelestialBowItem;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Comparator;
import java.util.List;

/** The shared helpers of the bows' and crossbows' tests: real shots through the item, and real impacts of their arrows. */
final class ShotTestKit {
    private ShotTestKit() {}

    /** A survival player at one end of the floor, looking along it (+z). */
    static ServerPlayer archer(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 1.5));
        p.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0);
        p.setYHeadRot(0); // what a crossbow aims by; a new entity's is up to 6 degrees off
        return p;
    }

    /** A husk that stands where it is put, with 1000 health, no armour and no give, so what it loses is the hit's damage. */
    static LivingEntity dummy(GameTestHelper h, Vec3 at) {
        return dummy(h.spawnWithNoFreeWill(EntityType.HUSK, at));
    }

    /** Makes a mob such a target. */
    static <T extends LivingEntity> T dummy(T e) {
        e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        e.getAttribute(Attributes.ARMOR).setBaseValue(0);
        e.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        e.setHealth(1000);
        return e;
    }

    static ItemStack enchant(GameTestHelper h, ItemStack s, ResourceKey<Enchantment> key, int level) {
        s.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key), level);
        return s;
    }

    /** The ticks of a full draw or load, asked as the game asks. */
    static int fullTicks(ServerPlayer p, ItemStack weapon) {
        return weapon.getItem() instanceof CrossbowItem ? CrossbowItem.getChargeDuration(weapon, p)
                : weapon.getItem() instanceof CelestialBowItem ? RangedValues.drawTicks(p) : 20;
    }

    /**
     * One shot of {@code weapon}, put into {@code hand}, after {@code held} ticks of drawing or loading, with 64 of
     * {@code ammo} in the inventory: everything it sent into the world, the shot's own arrow first.
     */
    static List<AbstractArrow> shoot(GameTestHelper h, ServerPlayer p, ItemStack weapon, InteractionHand hand, int held, ItemStack ammo) {
        List<AbstractArrow> before = arrows(h, p);
        if (hand == InteractionHand.MAIN_HAND) BuildTestKit.hold(p, weapon);
        else p.setItemInHand(hand, weapon);
        BuildTestKit.apply(p); // the tick that notices the new item takes the old one's modifiers off
        p.getInventory().setItem(9, ammo.copyWithCount(64));
        h.assertTrue(weapon.use(h.getLevel(), p, hand).getResult().consumesAction() && p.isUsingItem(), weapon + ": the right-click draws or loads");
        weapon.releaseUsing(h.getLevel(), p, weapon.getUseDuration(p) - held);
        p.stopUsingItem();
        if (weapon.getItem() instanceof CrossbowItem) {
            h.assertTrue(CrossbowItem.isCharged(weapon), weapon + ": loaded after " + held + " ticks");
            forget(p);
            weapon.use(h.getLevel(), p, hand);
            h.assertFalse(CrossbowItem.isCharged(weapon) || p.isUsingItem(), weapon + ": the next right-click shoots");
        }
        List<AbstractArrow> arrows = arrows(h, p).stream().filter(a -> !before.contains(a)).toList();
        h.assertFalse(arrows.isEmpty(), weapon + ": it shot");
        return arrows;
    }

    /** One full shot from the main hand with a plain arrow. */
    static AbstractArrow shoot(GameTestHelper h, ServerPlayer p, ItemStack weapon) {
        return shoot(h, p, weapon, InteractionHand.MAIN_HAND, fullTicks(p, weapon), new ItemStack(Items.ARROW)).get(0);
    }

    /** The player's arrows in the world, the shot's own first, and never one that is in the world no more. */
    static List<AbstractArrow> arrows(GameTestHelper h, ServerPlayer p) {
        return h.getLevel().getEntitiesOfClass(AbstractArrow.class, p.getBoundingBox().inflate(20), a -> a.getOwner() == p && !a.isRemoved()).stream()
                .sorted(Comparator.comparing(a -> Shot.of(a) != null && Shot.of(a).extra())).toList();
    }

    /** The gap after the player's last bolt is over (PlayerStamps' logout clears every stamp). */
    static void forget(ServerPlayer p) {
        PlayerStamps.onLogout(new PlayerEvent.PlayerLoggedOutEvent(p));
    }

    /** An arrow's velocity after {@code blocks} blocks of flight through air (AbstractArrow.tick: the drag, then gravity). */
    static Vec3 after(Vec3 v, double blocks) {
        for (double way = 0; way < blocks; way += v.length()) v = v.scale(0.99f).subtract(0, 0.05, 0);
        return v;
    }

    /** Puts the arrow right in front of {@code target}, flying into it at {@code v} (along z, or straight down): it hits in its next tick. */
    static void aim(AbstractArrow a, Entity target, Vec3 v) {
        AABB box = target.getBoundingBox().inflate(0.3); // the margin of ProjectileUtil.getEntityHitResult
        Vec3 c = box.getCenter();
        Vec3 face = v.z > 0 ? new Vec3(c.x, c.y, box.minZ) : v.z < 0 ? new Vec3(c.x, c.y, box.maxZ) : new Vec3(c.x, box.maxY, c.z);
        a.setPos(face.subtract(v.scale(Math.min(0.5, 1 / v.length()))));
        a.setDeltaMovement(v);
    }

    /** {@link #aim}, and the tick in which it hits: vanilla's own search, impact event and hit. */
    static void hit(AbstractArrow a, Entity target, Vec3 v) {
        aim(a, target, v);
        tick(a);
    }

    /** One tick of the arrow, as the server runs it (ServerLevel.tickNonPassenger). */
    static void tick(AbstractArrow a) {
        a.setOldPosAndRot();
        a.tick();
        EventHooks.fireEntityTickPost(a);
    }

    /** What {@code target} loses to the arrow flying into it at {@code v}, with no hurt cooldown left. */
    static float damage(AbstractArrow a, LivingEntity target, Vec3 v) {
        target.invulnerableTime = 0;
        target.setHealth(target.getMaxHealth());
        hit(a, target, v);
        return target.getMaxHealth() - target.getHealth();
    }

    /** {@link #damage} at the speed the arrow has now. */
    static float damage(AbstractArrow a, LivingEntity target) {
        return damage(a, target, new Vec3(0, 0, a.getDeltaMovement().length()));
    }

    /** Runs {@code r} with players allowed to hurt each other and themselves (a GameTest server forbids it). */
    static void withPvp(GameTestHelper h, Runnable r) {
        var server = h.getLevel().getServer();
        boolean was = server.isPvpAllowed();
        server.setPvpAllowed(true);
        try {
            r.run();
        } finally {
            server.setPvpAllowed(was);
        }
    }

    /** The end of a test: the player's arrows go, then the players. */
    static void done(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) arrows(h, p).forEach(Entity::discard);
        CoreTests.removePlayers(h, players);
    }
}
