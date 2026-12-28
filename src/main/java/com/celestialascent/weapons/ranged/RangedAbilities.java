package com.celestialascent.weapons.ranged;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponAbilities.Ability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Set;

/**
 * What the set abilities do on an arrow or bolt of ours where it is not what they do on a sword's hit (that part, the
 * elements and the armour pierce, is {@link WeaponAbilities}'): half of Void's healing, the falling star of a full shot,
 * Tide's push, and the Ender Arrow in the Ender Strike's place. Every value is the sword's of the stage. An extra arrow
 * (Multishot's, Volley's) has the elements and the pierce only.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class RangedAbilities {
    private RangedAbilities() {}

    /** An archer stands in safety: the share of the sword's healing. */
    private static final float HEAL = 0.5f;
    /** The Ender Arrow reaches this many times as far as the Ender Strike. */
    private static final int REACH = 4;
    /** Blocks before the target's box at which an Ender Arrow comes out: near enough to hit within its first tick. */
    private static final double BEFORE = 1.5;
    /** How much wider than a target's box an arrow meets it (ProjectileUtil.getEntityHitResult). */
    private static final double MARGIN = 0.3;

    /** The trail is a thin ray of void: a ray of light has a white core whatever its colour. */
    private static final int VIOLET = 0x6A2CFF, TRAIL_TICKS = 8;
    private static final double TRAIL_WIDTH = 0.035, TRAIL_CORE = 0.03;
    private static final float SOUND = 0.4f;

    /** When each player's last Ender Arrow jumped, from whichever weapon. */
    private static final PlayerStamps LAST_JUMP = new PlayerStamps();

    public static int enderRange(int stage) {
        return REACH * WeaponAbilities.enderRange(stage);
    }

    public static float voidHeal(int stage) {
        return HEAL * WeaponAbilities.voidHeal(stage);
    }

    // ------------------------------------------------------------------ the hit

    /**
     * The arrow that has just hurt someone and whom it hurt (their entity ids): the knockback of that hit takes Tide's push.
     * A target in its hurt cooldown gets none, and what waits for it is not the next target's. No arrow: -1.
     */
    private static int pushing = -1, pushed;

    /** An arrow of ours has hurt {@code target}: called by {@link WeaponAbilities#damaged}, after the elements. */
    public static void hit(ServerPlayer p, LivingEntity target, AbstractArrow arrow, LivingDamageEvent.Post e) {
        ItemStack weapon = Shot.weapon(arrow);
        Set<Ability> abilities = WeaponAbilities.abilities(weapon);
        pushing = abilities.contains(Ability.TIDE) && e.getBlockedDamage() <= 0 ? arrow.getId() : -1; // a shield holds it off, as a sword's
        pushed = target.getId();
        Shot shot = Shot.of(arrow);
        if (shot == null || shot.extra()) return;
        if (abilities.contains(Ability.VOID) && e.getNewDamage() > 0) p.heal(e.getNewDamage() * voidHeal(WeaponAbilities.stage(weapon)));
        if (shot.full()) WeaponAbilities.star(p, target.position(), weapon, arrow);
    }

    /**
     * Tide's push in the knockback of the arrow's own hurt. A sword with Tide gives two: vanilla's 0.4, then half its attack
     * knockback on what is left of the first, which is half. An arrow has the first alone, so it gets what the two come to.
     * Before the victim's own parts (BuildEvents.knockback) and a boss's (BossKnockback), which cut the whole.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void push(LivingKnockBackEvent e) {
        LivingEntity target = e.getEntity();
        if (pushing < 0 || target.getId() != pushed) return;
        // Only inside that very hurt.
        DamageSource src = BossKnockback.taking(target);
        if (src == null || !(src.getDirectEntity() instanceof AbstractArrow arrow) || arrow.getId() != pushing) return;
        pushing = -1;
        e.setStrength((e.getStrength() + (float) WeaponAbilities.tideKnockback(WeaponAbilities.stage(Shot.weapon(arrow)))) / 2);
    }

    // ------------------------------------------------------------------ the Ender Arrow

    /**
     * The Ender Arrow: a full shot at a target the shooter looks at comes out {@value #BEFORE} blocks before it, on the line of
     * sight and at the speed it left the weapon with, and hits it in its first tick; from there it is an arrow like any other
     * (a raised ward sends it back). It hits what is aimed at: what an arrow flies past, a player the shooter may not harm, it
     * passes too, and with anything else an arrow can hit in between it is a plain shot. Called once the arrow has its velocity
     * and before it enters the world. Without a target in reach that such a hit may hurt, with a block in between, on an extra
     * arrow or before the player's timer has run out nothing happens, and the timer does not start.
     */
    public static void enderArrow(LivingEntity shooter, Projectile projectile) {
        if (!(shooter instanceof ServerPlayer p) || !(projectile instanceof AbstractArrow arrow)) return;
        Shot shot = Shot.of(arrow);
        if (shot == null || !shot.full() || shot.extra() || !WeaponAbilities.has(Shot.weapon(arrow), Ability.ENDER_STRIKE)) return;
        int stage = WeaponAbilities.stage(Shot.weapon(arrow));
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (!LAST_JUMP.ready(p, now, WeaponAbilities.enderCooldown(stage))) return;
        Vec3 eye = p.getEyePosition(), look = p.getViewVector(1);
        double reach = loaded(level, eye, look, enderRange(stage));
        LivingEntity target = WeaponAbilities.lookTarget(p, reach, e -> !past(p, e));
        if (target == null || !open(p, target, arrow)) return;
        Vec3 in = target.getBoundingBox().inflate(MARGIN).clip(eye, eye.add(look.scale(reach))).orElse(null);
        if (in == null || in.distanceTo(eye) < BEFORE || covered(p, eye, in, target)) return;
        Vec3 at = in.subtract(look.scale(BEFORE));
        if (!level.getWorldBorder().isWithinBounds(in.x, in.z) || !level.isPositionEntityTicking(BlockPos.containing(at))) return;

        Vec3 v = look.scale(arrow.getDeltaMovement().length());
        arrow.setPos(at);
        arrow.setDeltaMovement(v);
        arrow.setYRot((float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG)); // as Projectile.shoot turns it
        arrow.setXRot((float) (Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG));
        arrow.setOldPosAndRot();
        LAST_JUMP.stamp(p, now);

        PlayerFx.send(p, Fx2.beam(bow(p, shot, eye, look), in, TRAIL_WIDTH, TRAIL_TICKS).inner(TRAIL_CORE).material(Fx2.Material.VOID).color(VIOLET));
        for (Vec3 heard : new Vec3[]{p.position(), in}) {
            level.playSound(null, heard.x, heard.y, heard.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, SOUND, 1.4f);
        }
    }

    /** What does not stop an Ender Arrow of {@code p}: a player they may not harm, whom any arrow flies past, and their allies. */
    private static boolean past(ServerPlayer p, Entity e) {
        return e instanceof Player other && !p.canHarmPlayer(other) || p.isAlliedTo(e) || AbilityTargets.ally(e);
    }

    /** Whether an arrow would hit something else on its way to the target: a crystal, a boat, an armour stand. */
    private static boolean covered(ServerPlayer p, Vec3 eye, Vec3 in, LivingEntity target) {
        return ProjectileUtil.getEntityHitResult(p.level(), p, eye, in, new AABB(eye, in).inflate(1),
                e -> e != target && !e.isSpectator() && e.canBeHitByProjectile() && !e.isPassengerOfSameVehicle(p) && !past(p, e)) != null;
    }

    /** Whether an arrow of {@code p} may hurt what they look at (WeaponAbilities.lookTarget: alive, no ally, no spectator). */
    private static boolean open(ServerPlayer p, LivingEntity target, AbstractArrow arrow) {
        if (target.getType() == EntityType.ENDERMAN) return false; // no arrow hurts one (AbstractArrow.onHitEntity)
        if (target instanceof Player other) return !other.getAbilities().invulnerable && p.canHarmPlayer(other);
        if (target instanceof OwnableEntity pet && p.getUUID().equals(pet.getOwnerUUID())) return false;
        if (target instanceof CelestialBoss boss && boss.inScene()) return false;
        return !target.isInvulnerableTo(p.damageSources().arrow(arrow, p));
    }

    /** How far a look goes before it enters a chunk that is not loaded (it would load it), at most {@code reach}. */
    private static double loaded(ServerLevel level, Vec3 eye, Vec3 look, double reach) {
        int x = SectionPos.posToSectionCoord(eye.x), z = SectionPos.posToSectionCoord(eye.z);
        double at = 0;
        while (level.hasChunk(x, z)) {
            double outX = leaves(x, eye.x, look.x), outZ = leaves(z, eye.z, look.z);
            at = Math.min(outX, outZ);
            if (at >= reach) return reach;
            if (outX < outZ) x += look.x > 0 ? 1 : -1;
            else z += look.z > 0 ? 1 : -1;
        }
        return Math.max(0, at - 0.001); // a clip goes a hair past its end
    }

    /** After how many blocks a look from {@code from}, {@code step} a block on this axis, leaves chunk {@code chunk}. */
    private static double leaves(int chunk, double from, double step) {
        return step == 0 ? Double.POSITIVE_INFINITY : (SectionPos.sectionToBlockCoord(step > 0 ? chunk + 1 : chunk) - from) / step;
    }

    /** About where the shooter sees the drawn weapon: before them, a little below the eyes, on the side of the hand that shot. */
    private static Vec3 bow(ServerPlayer p, Shot shot, Vec3 eye, Vec3 look) {
        boolean right = shot.mainHand() == (p.getMainArm() == HumanoidArm.RIGHT);
        return eye.add(look).add(Vec3.directionFromRotation(0, p.getYRot() + (right ? 90 : -90)).scale(0.45)).add(0, -0.35, 0);
    }

    /** A death ends the timer, as a logout does (PlayerStamps). */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (!e.isEndConquered()) LAST_JUMP.clear(e.getEntity());
    }
}
