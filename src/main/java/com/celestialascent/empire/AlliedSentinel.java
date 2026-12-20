package com.celestialascent.empire;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerAlly;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;

/**
 * The Imperial set's allied sentinel construct (Imperial Command, set stage V, spec §2.2): a small construct that fights at
 * its owner's side for {@link #LIFE} ticks. It follows its owner and attacks what attacked the owner or a monster that
 * targets the owner; it never targets a player, refuses every player's damage, drops no loot and no XP, and is never saved
 * (it goes on unload, on its owner's logout or death, and at the end of its life). It is no {@code Enemy}, so the players'
 * abilities pass over it, and no player, so no boss counts it at its fight; bosses never target it (boss.CelestialBoss),
 * though their zone attacks hit it. It wears the Sentinel Construct's model at {@link #HEIGHT} blocks
 * (client.AlliedSentinelRenderer).
 */
public class AlliedSentinel extends PathfinderMob implements GeoEntity, PlayerAlly {
    /** Its life in ticks: 20 s. */
    public static final int LIFE = 400;
    public static final float HEIGHT = 1.2f, HEALTH = 30, DAMAGE = 4;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            STOMP = RawAnimation.begin().thenPlay("attack.stomp");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private @Nullable UUID owner;
    private int life = LIFE;

    public AlliedSentinel(EntityType<? extends AlliedSentinel> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ATTACK_DAMAGE, DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ARMOR, 4).add(Attributes.FOLLOW_RANGE, 24);
    }

    /** Its owner. */
    public void setUp(ServerPlayer owner) {
        this.owner = owner.getUUID();
    }

    @Override
    public @Nullable UUID allyOwner() {
        return owner;
    }

    private @Nullable ServerPlayer ownerPlayer() {
        return owner == null || !(level() instanceof ServerLevel sl) || !(sl.getPlayerByUUID(owner) instanceof ServerPlayer p) ? null : p;
    }

    /** Tests: its life shortened. */
    public void setLifeLeft(int ticks) {
        life = ticks;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(2, new FollowOwner(this));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DefendOwner(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerPlayer o = ownerPlayer();
        if (o == null || !o.isAlive() || --life <= 0) discard();
    }

    /** Who threatens its owner: the last mob that hurt the owner, else the nearest monster within 12 blocks that targets the owner. */
    public @Nullable LivingEntity threat() {
        ServerPlayer o = ownerPlayer();
        if (o == null) return null;
        LivingEntity by = o.getLastHurtByMob();
        if (by != null && by.isAlive() && !(by instanceof Player) && !AbilityTargets.ally(by) && by.distanceToSqr(this) < 24 * 24) return by;
        return level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12), m -> m.isAlive() && m.getTarget() == o && !AbilityTargets.ally(m))
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !(target instanceof Player) && !AbilityTargets.ally(target) && super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target instanceof Player || AbilityTargets.ally(target)) return;
        super.setTarget(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) triggerAnim("main", "stomp");
        return hit;
    }

    /** Every player's damage is refused (no ability, sweep or arrow of anyone's hurts it); what bypasses invulnerability still does. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return (other instanceof Player p && p.getUUID().equals(owner)) || AbilityTargets.ally(other) || super.isAlliedTo(other);
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, state -> state.setAndContinue(state.isMoving() ? WALK : IDLE))
                .triggerableAnim("stomp", STOMP));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** Back to its owner: walks when more than 3 blocks off, comes over when more than 24 off; only without a target. */
    static final class FollowOwner extends Goal {
        private final AlliedSentinel s;

        FollowOwner(AlliedSentinel s) {
            this.s = s;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            ServerPlayer o = s.ownerPlayer();
            return s.getTarget() == null && o != null && s.distanceToSqr(o) > 9;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && !s.getNavigation().isDone();
        }

        @Override
        public void tick() {
            ServerPlayer o = s.ownerPlayer();
            if (o == null) return;
            if (s.distanceToSqr(o) > 24 * 24) s.moveTo(o.getX() + 1, o.getY(), o.getZ() + 1, s.getYRot(), 0);
            else s.getNavigation().moveTo(o, 1.1);
        }
    }

    /** Its target: {@link #threat}. */
    static final class DefendOwner extends TargetGoal {
        private final AlliedSentinel s;
        private @Nullable LivingEntity pick;

        DefendOwner(AlliedSentinel s) {
            super(s, false);
            this.s = s;
            setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            pick = s.threat();
            return pick != null && pick != s.getTarget();
        }

        @Override
        public void start() {
            s.setTarget(pick);
            super.start();
        }
    }
}
