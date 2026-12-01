package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Fx2;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/**
 * The Tide Titan's water bubble (bubble_prison): it holds one creature still, a little off the ground, for its time
 * ({@link TideTitan#BUBBLE_TICKS}); meanwhile the creature has no air (its breath runs out by the end) and the bubble
 * stings it every {@link TideTitan#BUBBLE_PULSE} ticks (the titan's damage). Hitting the bubble pops it at once: a
 * player's blow (the trapped player's too: a blow from inside lands on the bubble around it) or a projectile shot from
 * outside it. A projectile shot from inside never pops it (a projectile's hit test finds only boxes it enters, and it
 * starts inside this one). The titan's and its minions' projectiles fly through it as through air. It pops as well
 * when its time is up, when its creature dies, leaves or is suddenly far away (an ender pearl, /tp), and when its titan
 * dies, is removed or changes stage. Its creature keeps its hands free (using an item on the bubble passes through:
 * eating, drinking, blocking) and is taken out of any vehicle.
 *
 * <p>An interaction entity: it has the hitbox that takes the blows and draws nothing itself; its look is a bubble of
 * water (its titan's Fx 2.0 sphere) round the creature, stopped as it pops. Never saved (its type is {@code noSave}), so
 * after a reload no bubble is left.
 */
public class TideBubble extends Interaction {
    /** How far the bubble lifts its creature off the ground, and how far it reaches round it (blocks). */
    public static final double LIFT = 0.4, MARGIN = 0.3;
    /** A creature farther than this from where the bubble holds it got away (a pearl, /tp): the bubble pops. */
    public static final double LET_GO = 4;

    private TideTitan owner;
    private LivingEntity victim;
    private Vec3 hold;
    private int life, age, startAir;
    /** The bubble's look (the titan's effect): stopped when it pops before its time. */
    private Fx2.Handle dome = Fx2.Handle.NONE;
    private boolean popped;
    /** How far the drawn bubble stands out round its box (blocks): a box's corner stays inside it. */
    public static final float SKIN = 0.28f;

    public TideBubble(EntityType<? extends TideBubble> type, Level level) {
        super(type, level);
    }

    /**
     * Traps {@code victim} in a new bubble of {@code owner}'s for {@code life} ticks (server).
     *
     * @return the bubble, or null if it could not be made
     */
    public static TideBubble trap(TideTitan owner, LivingEntity victim, int life) {
        if (!(owner.level() instanceof ServerLevel sl)) return null;
        TideBubble b = Titans.TIDE_BUBBLE.get().create(sl);
        if (b == null) return null;
        victim.stopRiding(); // a vehicle would carry it off and seat it again
        Vec3 at = victim.position();
        Vec3 lifted = at.add(0, LIFT, 0);
        if (sl.noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(lifted))) at = lifted;
        float w = (float) (victim.getBbWidth() + 2 * MARGIN), h = (float) (victim.getBbHeight() + 2 * MARGIN);
        CompoundTag size = new CompoundTag();
        size.putFloat("width", w);
        size.putFloat("height", h);
        b.readAdditionalSaveData(size);
        b.moveTo(at.x, at.y - MARGIN, at.z, 0, 0);
        b.owner = owner;
        b.victim = victim;
        b.hold = at;
        b.life = life;
        b.startAir = victim.getAirSupply();
        sl.addFreshEntity(b);
        // Its look: a bubble of water (a whole sphere, Fx 2.0) round the box that holds the creature, popping at its end.
        b.dome = owner.fx(Fx2.dome(b.position(), w / 2 + SKIN, life + 2).height(h / 2 + SKIN * 0.5).with(Fx2.SPHERE));
        sl.sendParticles(ParticleTypes.SPLASH, at.x, at.y + h / 2, at.z, 14, w * 0.4, h * 0.3, w * 0.4, 0.2);
        sl.playSound(null, at.x, at.y, at.z, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, SoundSource.HOSTILE, 1.5f, 0.8f);
        b.pin();
        return b;
    }

    /** The creature it holds (server), or null once it has popped. */
    public LivingEntity victim() {
        return popped ? null : victim;
    }

    public boolean popped() {
        return popped;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || popped) return;
        age++;
        if (owner == null || owner.isRemoved() || !owner.isAlive() || victim == null || !victim.isAlive() || victim.isRemoved()
                || victim.level() != level() || !owner.isEnemy(victim) || age >= life
                || victim.position().distanceToSqr(hold) > LET_GO * LET_GO) {
            pop();
            return;
        }
        pin();
        // No breathing: its breath runs out over the bubble's time, whatever it does meanwhile.
        int air = Math.max(0, startAir - startAir * age / life);
        if (victim.getAirSupply() > air) victim.setAirSupply(air);
        if (age % TideTitan.BUBBLE_PULSE == 0) owner.strikeHazard(victim, TideTitan.BUBBLE_DAMAGE);
        if (age % 4 == 0 && level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.BUBBLE, hold.x, hold.y + 0.3, hold.z, 3, getBbWidth() * 0.25, 0.2, getBbWidth() * 0.25, 0.05);
        }
    }

    /** Holds the creature where the bubble is, still (out of any vehicle it got into). */
    private void pin() {
        if (victim.isPassenger()) victim.stopRiding();
        if (level().noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(hold))
                && victim.position().distanceToSqr(hold) > 1e-6) {
            victim.teleportTo(hold.x, hold.y, hold.z);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /** The bubble bursts: its creature is free, its water and hitbox go. */
    public void pop() {
        if (popped) return;
        popped = true;
        if (level() instanceof ServerLevel sl) {
            Vec3 c = position().add(0, getBbHeight() / 2, 0);
            sl.sendParticles(ParticleTypes.SPLASH, c.x, c.y, c.z, 30, getBbWidth() * 0.4, getBbHeight() * 0.3, getBbWidth() * 0.4, 0.3);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y, c.z, 16, getBbWidth() * 0.3, getBbHeight() * 0.3, getBbWidth() * 0.3, 0.1);
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.HOSTILE, 2f, 0.6f);
        }
        dome.stop();
        discard();
    }

    /** A player's blow on the bubble (from outside, or from the creature inside it) pops it. */
    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (!level().isClientSide && attacker instanceof Player) pop();
        return true;
    }

    /**
     * Using an item on the bubble passes through to the item: the trapped player may eat, drink or raise a shield (an
     * interaction entity takes every use by default, CONSUME).
     */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }

    /**
     * Projectiles hit it, so a shot from outside pops it too; the titan's own and its minions' are let through
     * ({@link Events#onImpact}).
     */
    @Override
    public boolean canBeHitByProjectile() {
        return true;
    }

    /** Whether a projectile flies through this bubble as through air: its titan's or its minions'. */
    boolean letsThrough(Projectile p) {
        return owner != null && owner.isAlly(p);
    }

    /**
     * The titan's side's projectiles fly through its bubbles: their impact on a bubble is cancelled (it would stop a
     * trident dead, as the bubble takes no harm from them). On the next tick the projectile starts inside the bubble,
     * where its hit test no longer finds it, and flies on to what lies behind.
     *
     * <p>The cancelled impact also drops the block the projectile would have hit this tick (the bubble's hit had
     * replaced it), and the projectile then moves its whole step (a trident about 2.4 blocks), through a wall right behind
     * the bubble. So a block on this tick's step stops it: it is moved to just inside the block's face (its tick adds the
     * step after this), and on its next tick, inside the block, it sticks there as on any hit.
     */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void onImpact(ProjectileImpactEvent e) {
            Projectile p = e.getProjectile();
            if (p.level().isClientSide() || !(e.getRayTraceResult() instanceof EntityHitResult hit)
                    || !(hit.getEntity() instanceof TideBubble b) || !b.letsThrough(p)) return;
            e.setCanceled(true);
            Vec3 from = p.position(), step = p.getDeltaMovement();
            if (step.lengthSqr() < 1e-8) return;
            BlockHitResult wall = p.level().clip(new ClipContext(from, from.add(step), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (wall.getType() == HitResult.Type.MISS) return;
            Vec3 stop = wall.getLocation().add(step.normalize().scale(0.05));
            p.setPos(stop.subtract(step));
        }
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide || popped) return false;
        Entity by = src.getEntity();
        if (by == null || (owner != null && owner.isAlly(by))) return false;
        pop();
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) dome.stop();
        super.remove(reason);
    }
}
