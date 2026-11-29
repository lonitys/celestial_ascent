package com.celestialascent.stars;

import com.celestialascent.boss.BossMinion;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ember Acolyte: the Sun Herald's minion, a small robed fire spirit in its master's colours: a saffron robe with a gold
 * hem over no body at all, a deep ivory hood with an ember for a face, and flames in its sleeves. It glides over the
 * ground (BossMinion's ground paths; its robe hides that it has no feet: no steps, no fall damage), 26 health; it lunges
 * and sears with a flaming hand ({@link #DAMAGE}). It sets nothing alight, as nothing on the Herald's side does: the
 * burn a fire spirit's touch would leave is folded into the hit (5, and half of a 2 s vanilla burn: 2). Fire and the
 * Herald's sun fire never hurt it (fire immune; its master's effects spare its minions anyway).
 */
public class EmberAcolyte extends BossMinion {
    /** Its hit: 5, plus 2 for the burn it no longer leaves. */
    public static final float DAMAGE = 7;

    public EmberAcolyte(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(26, DAMAGE, 0.27, 3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.1)
                .add(Attributes.ATTACK_KNOCKBACK, 0.2);
    }

    /** A spirit without feet: no fall damage. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.BLAZE_SHOOT;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.FIRECHARGE_USE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BLAZE_BURN;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.BLAZE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BLAZE_DEATH;
    }

    /** A small one: a higher voice than a blaze's. */
    @Override
    public float getVoicePitch() {
        return 1.4f + (random.nextFloat() - 0.5f) * 0.2f;
    }

    /** It glides: no footsteps. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }
}
