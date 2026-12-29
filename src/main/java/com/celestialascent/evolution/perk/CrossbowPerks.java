package com.celestialascent.evolution.perk;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Fx2;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.weapons.ranged.CelestialCrossbowItem;
import com.celestialascent.weapons.ranged.RangedValues;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The crossbow's perks. Heavy Bolt, Armor Piercer and Siege Bolt are shares of every bolt's hit; Nail Bolt and Blast Bolt
 * answer to a shot's main one. All five are the bolt's, whatever its shooter holds when it lands (Build.of), and none keeps
 * anything for its holder. Cover is its holder's, while they load the crossbow in the main hand. Quick Crank and Running
 * Reload have no hook: they are in the load's ticks (RangedValues.loadTicks) and in the walking input (RangedValues.walkFactor),
 * which both sides ask.
 */
public final class CrossbowPerks {
    private CrossbowPerks() {}

    /** Blast Bolt's burst comes with every hit: quicker than the comet's, only an outline, and few splinters. */
    private static final BowPerks.Burst BLAST_LOOK = new BowPerks.Burst(6, true, 5, 9);
    /** Slowness VII takes more than the whole walking speed. */
    private static final int NAIL_SLOWNESS = 6;
    /** The violet spot under a nailed one: how far it reaches beyond its body, and how high over the ground it lies. */
    private static final double NAIL_SPOT = 0.5, NAIL_SPOT_UP = 0.04;
    /**
     * On what Nail Bolt nailed: the game time it last did, whoever shot. It goes with its creature; neither saved nor synced.
     */
    private static final Supplier<AttachmentType<Long>> NAILED = CAReg.ATTACHMENTS.register("nailed",
            () -> AttachmentType.builder(() -> 0L).build());

    /** The crossbow's perks, for evolution.build.Parts. */
    public static Map<PerkId, Perk> perks() {
        EnumMap<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.HEAVY_BOLT, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PerkValues.HEAVY_BOLT;
            }
        });
        m.put(PerkId.QUICK_CRANK, new Perk() {}); // the load's ticks (RangedValues.loadTicks)
        m.put(PerkId.ARMOR_PIERCER, new Perk() {
            @Override
            public float pierce(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PerkValues.ARMOR_PIERCER;
            }
        });
        m.put(PerkId.NAIL_BOLT, new Perk() {
            @Override
            public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
                if (e.getNewDamage() > 0 && !hit.boss() && AbilityTargets.monster(p, target)) nail(p, target);
            }
        });
        m.put(PerkId.BLAST_BOLT, new Perk() {
            @Override
            public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
                BowPerks.burst(p, target, e, hit, PerkValues.BLAST_BOLT, PerkValues.BLAST_BOLT_RADIUS, BLAST_LOOK);
            }
        });
        m.put(PerkId.RUNNING_RELOAD, new Perk() {}); // the walking input (RangedValues.walkFactor)
        m.put(PerkId.SIEGE_BOLT, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return hit.shot() != null && hit.shot().sneaking() ? PerkValues.SIEGE_BOLT : 0;
            }
        });
        m.put(PerkId.COVER, new Perk() {
            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return loads(p) ? PerkValues.COVER : 0;
            }
        });
        return m;
    }

    /**
     * Whether the player loads a crossbow of ours in the main hand: until it is wound up. Vanilla lets them hold the button on
     * for as long as they like after that, and only the release puts the bolt in; that is no loading any more.
     */
    private static boolean loads(Player p) {
        return p.isUsingItem() && p.getUsedItemHand() == InteractionHand.MAIN_HAND && p.getUseItem().getItem() instanceof CelestialCrossbowItem
                && p.getTicksUsingItem() < RangedValues.loadTicks(p.getUseItem(), p);
    }

    // ---- Nail Bolt

    /**
     * Nails a monster that is no boss to the ground: Slowness VII and no jump for {@link PerkValues#NAIL_BOLT_TICKS} ticks, at
     * most once every {@link PerkValues#NAIL_BOLT_EVERY} on the same one, whoever shoots it: two archers hold it no longer than
     * one. A violet spot lies under one that stands, for as long. The bolt that nails it does not push it ({@link #nailedNow}),
     * nor does the falling star that bolt calls ({@link #ownStar}), or it would spend half the time in the air. One that swims
     * is only slowed, one that flies at most that, and it is pushed as ever; a leap that is no jump (a spider's) is not held.
     */
    private static void nail(ServerPlayer p, LivingEntity target) {
        long now = p.level().getGameTime();
        Long last = target.getExistingDataOrNull(NAILED);
        if (last != null && now - last < PerkValues.NAIL_BOLT_EVERY) return;
        if (!target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PerkValues.NAIL_BOLT_TICKS, NAIL_SLOWNESS), p)) return;
        target.setData(NAILED, now);
        if (!target.onGround()) return;
        Vec3 ground = target.position().add(0, NAIL_SPOT_UP, 0);
        PlayerFx.send(p, Fx2.pool(ground, target.getBbWidth() / 2 + NAIL_SPOT, PerkValues.NAIL_BOLT_TICKS).material(Fx2.Material.VOID));
    }

    /**
     * Whether a hit has nailed {@code target} to the ground in this very tick: nothing of that hit pushes it, neither its
     * knockback nor what comes with it (WeaponPowers.tidePush). Never one that flies, which no nail holds.
     */
    public static boolean nailedNow(LivingEntity target) {
        return nailedAt(target, target.level().getGameTime());
    }

    private static boolean nailedAt(LivingEntity target, long time) {
        Long at = target.getExistingDataOrNull(NAILED);
        return at != null && at == time && !SafePush.flies(target);
    }

    /** The nailed one that the falling star its own bolt called is hurting ({@link #ownStar}), or null. The server thread only. */
    @Nullable
    private static LivingEntity starred;

    /**
     * The falling star that a shot's hit on {@code target} called at game time {@code called} lands on that target:
     * {@code hurt} hurts it. If that hit nailed it, the star is still the hit's and does not push it. Every other star does,
     * and this one everybody else.
     */
    public static void ownStar(LivingEntity target, long called, Runnable hurt) {
        starred = nailedAt(target, called) ? target : null;
        try {
            hurt.run();
        } finally {
            starred = null;
        }
    }

    /**
     * A creature's knockback (BuildEvents.knockback), which follows the damage in the same hurt: none from the hit that nails it,
     * nor from that hit's own star.
     */
    public static void knockback(LivingKnockBackEvent e) {
        if (e.getEntity() == starred || nailedNow(e.getEntity())) e.setCanceled(true);
    }

    /** A creature jumps from the ground (BuildEvents.jump): one that is nailed there does not get off it. */
    public static void jump(LivingEvent.LivingJumpEvent e) {
        LivingEntity who = e.getEntity();
        Long at = who.getExistingDataOrNull(NAILED);
        if (at == null || who.level().getGameTime() - at >= PerkValues.NAIL_BOLT_TICKS) return;
        Vec3 v = who.getDeltaMovement();
        who.setDeltaMovement(v.x, Math.min(0, v.y), v.z);
    }
}
