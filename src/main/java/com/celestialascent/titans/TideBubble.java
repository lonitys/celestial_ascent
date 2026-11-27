package com.celestialascent.titans;

import com.celestialascent.core.Fx;
import com.mojang.math.Transformation;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Tide Titan's water bubble (bubble_prison): it holds one creature still, a little off the ground, for its time
 * ({@link TideTitan#BUBBLE_TICKS}); meanwhile the creature has no air (its breath runs out by the end) and the bubble
 * stings it every {@link TideTitan#BUBBLE_PULSE} ticks (the titan's damage). Hitting the bubble pops it at once: a
 * player's blow (the one inside it too: a blow from inside lands on the bubble around it) or anyone's projectile, but
 * not the titan's or its minions'. It pops as well when its time is up, when its creature dies or leaves, and when its
 * titan dies, is removed or changes stage.
 *
 * <p>An interaction entity: it has the hitbox that takes the blows and draws nothing itself; its look is an Fx display
 * of blue glass round the creature. Never saved (its type is {@code noSave}), so after a reload no bubble is left.
 */
public class TideBubble extends Interaction {
    /** How far the bubble lifts its creature off the ground, and how far it reaches round it (blocks). */
    public static final double LIFT = 0.4, MARGIN = 0.3;

    private TideTitan owner;
    private LivingEntity victim;
    private Vec3 hold;
    private int life, age, startAir;
    private Display.BlockDisplay shell;
    private boolean popped;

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
        Transformation shape = new Transformation(new Vector3f(-w / 2f, 0, -w / 2f), new Quaternionf(), new Vector3f(w, h, w), new Quaternionf());
        b.shell = Fx.block(sl, b.position(), Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), shape, life + 2);
        sl.sendParticles(ParticleTypes.SPLASH, at.x, at.y + h / 2, at.z, 24, w * 0.4, h * 0.3, w * 0.4, 0.2);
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
                || victim.level() != level() || !owner.isEnemy(victim) || age >= life) {
            pop();
            return;
        }
        pin();
        // No breathing: its breath runs out over the bubble's time, whatever it does meanwhile.
        int air = Math.max(0, startAir - startAir * age / life);
        if (victim.getAirSupply() > air) victim.setAirSupply(air);
        if (age % TideTitan.BUBBLE_PULSE == 0) owner.hitTarget(victim, TideTitan.BUBBLE_DAMAGE);
        if (age % 4 == 0 && level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.BUBBLE, hold.x, hold.y + 0.3, hold.z, 3, getBbWidth() * 0.25, 0.2, getBbWidth() * 0.25, 0.05);
        }
    }

    /** Holds the creature where the bubble is, still. */
    private void pin() {
        if (level().noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(hold))
                && victim.position().distanceToSqr(hold) > 1e-6) {
            victim.teleportTo(hold.x, hold.y, hold.z);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /** The bubble bursts: its creature is free, its glass and hitbox go. */
    public void pop() {
        if (popped) return;
        popped = true;
        if (level() instanceof ServerLevel sl) {
            Vec3 c = position().add(0, getBbHeight() / 2, 0);
            sl.sendParticles(ParticleTypes.SPLASH, c.x, c.y, c.z, 30, getBbWidth() * 0.4, getBbHeight() * 0.3, getBbWidth() * 0.4, 0.3);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y, c.z, 16, getBbWidth() * 0.3, getBbHeight() * 0.3, getBbWidth() * 0.3, 0.1);
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.HOSTILE, 2f, 0.6f);
        }
        if (shell != null) shell.discard();
        discard();
    }

    /** A player's blow on the bubble (from outside, or from the creature inside it) pops it. */
    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (!level().isClientSide && attacker instanceof Player) pop();
        return true;
    }

    /** Projectiles hit it, so a shot pops it too (not the titan's own, nor its minions'). */
    @Override
    public boolean canBeHitByProjectile() {
        return true;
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
        if (!level().isClientSide && shell != null) shell.discard();
        super.remove(reason);
    }
}
