package com.celestialascent.empire;

import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ZoneGround;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Riftling: the Ender Colossus's minion, a knee-high imp of the End in the Colossus's own cracked purpur over obsidian,
 * one teal ender eye, gold claws and a crest of end-crystal shards. About 1 block tall, 24 health; it claws for 4.
 *
 * <p>It blinks: every {@link #BLINK_EVERY} ticks at most, a target {@link #BLINK_MIN} to {@link #BLINK_MAX} blocks away
 * in sight makes it slip through a rift to just behind that target (on ground it can stand on, never over the void or
 * into a wall: without such a spot it walks). Its master's guards (minor bosses) and their hits pass it by: no boss's or
 * minion's damage reaches it.
 */
public class Riftling extends BossMinion {
    /** Fewest ticks between two blinks, and the target distances (blocks) that make it blink. */
    public static final int BLINK_EVERY = 100;
    public static final double BLINK_MIN = 5, BLINK_MAX = 14;
    /** How far behind its target it lands (blocks). */
    public static final double BLINK_BEHIND = 1.8;

    /** Game time of its last blink (server). */
    private long lastBlink;
    private int blinks;

    public Riftling(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(24, 4, 0.3, 2)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2)
                .add(Attributes.ATTACK_KNOCKBACK, 0.3);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved() || isDeadOrDying() || isEmerging() || swingTick() >= 0) return;
        if (level().getGameTime() - lastBlink < BLINK_EVERY || tickCount % 10 != 0) return;
        LivingEntity t = getTarget();
        if (t == null || !t.isAlive()) return;
        double d = distanceTo(t);
        if (d < BLINK_MIN || d > BLINK_MAX || !hasLineOfSight(t)) return;
        Vec3 to = blinkSpot(t);
        if (to != null) blinkTo(to, t);
    }

    /**
     * Where it lands behind {@code t}: {@link #BLINK_BEHIND} blocks behind it (its back to where it looks), else beside
     * it; on ground from 2 blocks above to 2 below its feet, with room for its body and nothing in the way; null without one.
     */
    @Nullable
    private Vec3 blinkSpot(LivingEntity t) {
        Vec3 back = Vec3.directionFromRotation(0, t.getYRot()).scale(-1);
        for (double turn : new double[]{0, 50, -50, 100, -100}) {
            Vec3 dir = back.yRot((float) Math.toRadians(turn));
            double x = t.getX() + dir.x * BLINK_BEHIND, z = t.getZ() + dir.z * BLINK_BEHIND;
            double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), t.getY(), 5);
            if (Double.isNaN(gy)) continue; // the void or a deep drop
            Vec3 at = new Vec3(x, gy, z);
            AABB box = getDimensions(getPose()).makeBoundingBox(at);
            if (level().noCollision(this, box)) return at;
        }
        return null;
    }

    private void blinkTo(Vec3 to, LivingEntity t) {
        ServerLevel sl = (ServerLevel) level();
        rift(position(), t);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 0.5, getZ(), 6, 0.25, 0.4, 0.25, 0.04);
        teleportTo(to.x, to.y, to.z);
        getNavigation().stop();
        lookAt(t, 360, 360);
        rift(to, t);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, to.x, to.y + 0.5, to.z, 6, 0.25, 0.4, 0.25, 0.04);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.6f);
        lastBlink = level().getGameTime();
        blinks++;
    }

    /** A small rift where it blinks (its Colossus's effect: an upright swirling disc of void at its feet), facing {@code t}. */
    private void rift(Vec3 feet, LivingEntity t) {
        if (!(boss() instanceof EnderColossus c)) return;
        Vec3 look = new Vec3(t.getX() - feet.x, 0, t.getZ() - feet.z);
        c.fx(EnderColossus.riftSheet(feet.add(0, 0.6, 0), look, 0.65, 14));
    }

    /** How often it has blinked (a GameTest hook). */
    public int blinks() {
        return blinks;
    }

    /**
     * No boss's or boss minion's damage reaches it (its own master's never did): the Colossus's guards are bosses of
     * their own, and their beams and shells would otherwise cut down their master's Riftlings.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        Entity by = src.getEntity() instanceof Projectile p && p.getOwner() != null ? p.getOwner() : src.getEntity();
        if (by instanceof CelestialBoss || by instanceof BossMinion) return false;
        return super.hurt(src, amount);
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.ENDERMAN_TELEPORT;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.ENDERMITE_AMBIENT;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENDERMITE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.ENDERMITE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENDERMITE_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ENDERMITE_STEP, 0.4f, 0.9f + random.nextFloat() * 0.2f);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }
}
