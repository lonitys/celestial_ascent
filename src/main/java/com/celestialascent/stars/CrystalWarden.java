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
 * Crystal Warden: the Astral Seraph's minion, a floating crystal of the seraph's own star-glass in a gold setting,
 * wearing a small radiant mask like its mistress's, three shards drifting round it. About 1.4 blocks tall, 30 health; it
 * rams with the point of its crystal (6), and the blow saps strength (Weakness I, 3 s). It hovers a hand over the
 * ground: it never takes fall damage and makes no steps. It moves on the ground's paths like any minion (no flight
 * AI): "floats" is its look and its fall, its move loop is "fly".
 */
public class CrystalWarden extends BossMinion {
    /** Ticks of the Weakness its hit gives. */
    public static final int WEAKNESS_TICKS = 60;

    public CrystalWarden(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(30, 6, 0.26, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4)
                .add(Attributes.ATTACK_KNOCKBACK, 0.6);
    }

    @Override
    protected void onHit(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAKNESS_TICKS, 0), this);
    }

    /** It hovers: its move loop is "fly". */
    @Override
    protected String moveAnimation() {
        return "fly";
    }

    /** A floating crystal takes no fall damage. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.AMETHYST_BLOCK_RESONATE;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
    }

    /** It floats: no footsteps. */
    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }
}
