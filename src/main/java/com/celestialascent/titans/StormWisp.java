package com.celestialascent.titans;

import com.celestialascent.boss.BossMinion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Storm Wisp: the Storm Titan's minion, a flying spark. A knot of the titan's storm cloud round a crackling core, two
 * small claws of slate and a wisp of vortex for a tail; about 0.9 blocks tall, 20 health. It flies (vanilla's flying
 * movement, as the allay's) to its target and zaps it from close by: 4, and the shock numbs the hands (Mining Fatigue I
 * for {@link #NUMB_TICKS} ticks), which slows a player breaking the titan's lightning rods. Lightning does not hurt it,
 * and it takes no fall damage.
 */
public class StormWisp extends BossMinion {
    /** Ticks of the Mining Fatigue its zap gives. */
    public static final int NUMB_TICKS = 60;

    public StormWisp(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
    }

    public static AttributeSupplier.Builder attributes() {
        // Its flight (as the allay's: the speed is fed in twice, through the move input and the travel speed) settles
        // near 0.15 x 0.15 / 0.09: about 0.25 blocks a tick, a running player's pace.
        return minionAttributes(20, 4, 0.15, 0)
                .add(Attributes.FLYING_SPEED, 0.15)
                .add(Attributes.ATTACK_KNOCKBACK, 0.2);
    }

    /** It flies: paths through the air, never opens doors. */
    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    /** The minion's goals, with a flier's wander instead of a walk. */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g -> g instanceof WaterAvoidingRandomStrollGoal);
        goalSelector.addGoal(6, new WaterAvoidingRandomFlyingGoal(this, 0.8));
    }

    /** Flying movement at its own speed (the default flying speed of a mob is a crawl), with air drag, as the allay's. */
    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance()) {
            if (isInWater() || isInLava()) {
                moveRelative(0.02f, input);
                move(MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(isInWater() ? 0.8 : 0.5));
            } else {
                moveRelative(getSpeed(), input);
                move(MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(0.91));
            }
        }
        calculateEntityAnimation(false);
    }

    @Override
    protected String moveAnimation() {
        return "fly";
    }

    @Override
    protected void onHit(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, NUMB_TICKS, 0), this);
    }

    /** A spark of the storm: lightning does not hurt or burn it. */
    @Override
    public void thunderHit(ServerLevel level, LightningBolt bolt) {
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource src) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.TRIDENT_THUNDER.value();
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.BEACON_POWER_SELECT;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BEEHIVE_WORK;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.SHULKER_BULLET_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.FIREWORK_ROCKET_TWINKLE;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }
}
