package com.celestialascent.titans;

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
 * Frost Shardling: the Frost Titan's minion, a knee-high ice golem broken off the titan, a crystal shard for an arm.
 * About 1.2 blocks tall, 24 health; its overhead shard slam hits for 5 and slows (Slowness I, 3 s). Ice does not freeze.
 */
public class FrostShardling extends BossMinion {
    /** Ticks of the Slowness its hit gives. */
    public static final int SLOW_TICKS = 60;

    public FrostShardling(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(24, 5, 0.27, 4)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.25)
                .add(Attributes.ATTACK_KNOCKBACK, 0.5);
    }

    @Override
    protected void onHit(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 0), this);
    }

    /** A creature of ice: powder snow and the titan's frost do not freeze it. */
    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.AMETHYST_BLOCK_RESONATE;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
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
        return SoundEvents.GLASS_BREAK;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.AMETHYST_CLUSTER_STEP, 0.4f, 0.8f + random.nextFloat() * 0.3f);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }
}
