package com.celestialascent.titans;

import com.celestialascent.boss.BossMinion;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;

/**
 * Brine Crawler: the Tide Titan's minion, a knee-high crab under a carapace grown over with the titan's coral, one great
 * claw. About 0.7 blocks tall, 28 health; its claw snap hits for 5 and drives the breath out of its target
 * ({@link #BREATH_DRAIN} of the 300 air). A creature of the sea floor: it never drowns and walks along the bottom of the
 * titan's tide instead of swimming.
 */
public class BrineCrawler extends BossMinion {
    /** Air (of 300) its snap takes from its target. */
    public static final int BREATH_DRAIN = 90;

    public BrineCrawler(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0f);
        setPathfindingMalus(PathType.WATER_BORDER, 0f);
    }

    /**
     * Its attributes; it steps up a whole block: in water it cannot jump (it walks the bottom), and the tide's reef wall
     * is a block high, so it would be penned in.
     */
    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(28, 5, 0.28, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4)
                .add(Attributes.ATTACK_KNOCKBACK, 0.3)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void onHit(LivingEntity target) {
        target.setAirSupply(Math.max(0, target.getAirSupply() - BREATH_DRAIN));
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    /** It walks the bottom of its titan's tide as on land (in water it neither swims nor floats up). */
    @Override
    public boolean isAffectedByFluids() {
        return !isInWater();
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.GENERIC_SPLASH;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.SHULKER_CLOSE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.TURTLE_AMBIENT_LAND;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.TURTLE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.TURTLE_SHAMBLE, 0.35f, 1.3f + random.nextFloat() * 0.3f);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }
}
