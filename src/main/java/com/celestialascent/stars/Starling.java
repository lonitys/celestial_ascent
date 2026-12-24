package com.celestialascent.stars;

import com.celestialascent.boss.BossMinion;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Starling: the Nebula Leviathan's minion, a small star serpent of its own nebula scales: a horned head with a glowing
 * maw, a short tapering body and a forked tail fan, swimming through the air a hand over the ground. About 2 blocks long
 * (its hitbox covers the head and the front of the body), 24 health; it darts in and bites (5), and the bite withers
 * like its parent's (Wither I, 3 s). It never takes fall damage and makes no steps. It moves on the ground's paths like
 * any minion (no flight AI): "swims through the air" is its look and its fall, its move loop is "fly".
 */
public class Starling extends BossMinion {
    /** Ticks of the Wither its bite gives. */
    public static final int WITHER_TICKS = 60;

    public Starling(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(24, 5, 0.28, 4)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2)
                .add(Attributes.ATTACK_KNOCKBACK, 0.3);
    }

    @Override
    protected void onHit(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.WITHER, WITHER_TICKS, 0), this);
    }

    /** It swims through the air: its move loop is "fly". */
    @Override
    protected String moveAnimation() {
        return "fly";
    }

    /** A creature of the void between the stars takes no fall damage. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.ENDERMAN_TELEPORT;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.PHANTOM_BITE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PHANTOM_DEATH;
    }

    /** A small one: its voice is higher than its parent's. */
    @Override
    public float getVoicePitch() {
        return 1.5f + (random.nextFloat() - 0.5f) * 0.2f;
    }

    /** It swims: no footsteps. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }
}
