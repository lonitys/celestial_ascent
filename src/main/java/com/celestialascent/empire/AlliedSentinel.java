package com.celestialascent.empire;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerAlly;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
 * its owner's side for {@link #LIFE} ticks of game time (a chunk that stops ticking keeps none for later). It follows its
 * owner, coming over to a free spot beside it when far off ({@link #comeOver}), and attacks what threatens the owner
 * ({@link #threat}); it never targets a player, refuses every player's damage, takes no lead, drops no loot and no XP, and
 * is never saved (it goes on unload, on its owner's logout or death, and at the end of its life). It is no {@code Enemy},
 * so the players' abilities pass over it, and no player, so no boss counts it at its fight; bosses never target it
 * (boss.CelestialBoss), though their zone attacks hit it. It wears the Sentinel Construct's model at {@link #HEIGHT}
 * blocks (client.AlliedSentinelRenderer).
 */
public class AlliedSentinel extends PathfinderMob implements GeoEntity, PlayerAlly {
    /** Its life in ticks: 20 s. */
    public static final int LIFE = 400;
    public static final float HEIGHT = 1.2f, HEALTH = 30, DAMAGE = 4;
    /** How far off its owner it comes over instead of walking (blocks). */
    public static final double CATCH_UP = 24;
    /** How often it paths to its owner, or looks for a spot beside it, at most (ticks), as vanilla's FollowOwnerGoal does. */
    public static final int REPATH = 10;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            STOMP = RawAnimation.begin().thenPlay("attack.stomp");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private @Nullable UUID owner;
    /** The game time it ends at. */
    private long expires;

    public AlliedSentinel(EntityType<? extends AlliedSentinel> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ATTACK_DAMAGE, DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ARMOR, 4).add(Attributes.FOLLOW_RANGE, 24);
    }

    /** Its owner, and its life from now. */
    public void setUp(ServerPlayer owner) {
        this.owner = owner.getUUID();
        this.expires = owner.level().getGameTime() + LIFE;
    }

    @Override
    public @Nullable UUID allyOwner() {
        return owner;
    }

    private @Nullable ServerPlayer ownerPlayer() {
        return owner == null || !(level() instanceof ServerLevel sl) || !(sl.getPlayerByUUID(owner) instanceof ServerPlayer p) ? null : p;
    }

    /** Tests: its life shortened, to {@code ticks} from now. */
    public void setLifeLeft(int ticks) {
        expires = level().getGameTime() + ticks;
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
        if (o == null || !o.isAlive() || level().getGameTime() >= expires) discard();
    }

    /**
     * Who threatens its owner: the last monster that hurt the owner, else the nearest monster within 12 blocks that targets
     * the owner or one of the owner's decoys (a monster its Afterimage lured is still after the owner). Monsters only
     * ({@link AbilityTargets#monster}): never a player, another player's wolf, a neutral mob that leaves the owner alone, or
     * the owner's team mate.
     */
    public @Nullable LivingEntity threat() {
        ServerPlayer o = ownerPlayer();
        if (o == null) return null;
        LivingEntity by = o.getLastHurtByMob();
        if (AbilityTargets.monster(o, by) && by.distanceToSqr(this) < 24 * 24) return by;
        return level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12), m -> AbilityTargets.monster(o, m) && after(o, m.getTarget()))
                .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    /** Whether {@code target} is {@code o} or one of its decoys. */
    private static boolean after(ServerPlayer o, @Nullable LivingEntity target) {
        return target == o || AbilityTargets.decoy(target) && o.getUUID().equals(((PlayerAlly) target).allyOwner());
    }

    /**
     * Comes over to its owner as a tamed wolf does (TamableAnimal.teleportToAroundBlockPos): up to 10 random columns 2 to 3
     * blocks off the owner's, each tried at the owner's height, one up and one down. A spot is taken if it is walkable (a
     * solid floor, no fluid, fire or other harm: WalkNodeEvaluator's WALKABLE; no leaves underfoot) and the sentinel's box
     * there is free of blocks and of the other sentinels, so each comes to a spot of its own. Returns whether it found one;
     * with none it stays where it is. Public for the tests.
     */
    public boolean comeOver(ServerPlayer o) {
        BlockPos at = o.blockPosition();
        for (int i = 0; i < 10; i++) {
            int dx = random.nextIntBetweenInclusive(-3, 3), dz = random.nextIntBetweenInclusive(-3, 3);
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
            for (int dy : new int[]{0, 1, -1}) {
                BlockPos pos = at.offset(dx, dy, dz);
                if (WalkNodeEvaluator.getPathTypeStatic(this, pos) != PathType.WALKABLE
                        || level().getBlockState(pos.below()).getBlock() instanceof LeavesBlock) continue;
                Vec3 spot = Vec3.atBottomCenterOf(pos);
                AABB box = getBoundingBox().move(spot.subtract(position()));
                if (!level().noCollision(this, box) || !level().getEntitiesOfClass(AlliedSentinel.class, box, s -> s != this).isEmpty()) continue;
                moveTo(spot.x, spot.y, spot.z, getYRot(), getXRot());
                getNavigation().stop();
                return true;
            }
        }
        return false;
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

    /** No lead holds it away from its owner (and none would drop when it goes). */
    @Override
    public boolean canBeLeashed() {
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

    /**
     * Back to its owner, only without a target: walks when more than 3 blocks off; more than {@link #CATCH_UP} off, comes
     * over to a free spot beside it ({@link #comeOver}), or walks if there is none. It paths, or looks for a spot, at most
     * every {@link #REPATH} ticks.
     */
    static final class FollowOwner extends Goal {
        private final AlliedSentinel s;
        /** The game time of its next path or spot search. */
        private long next;

        FollowOwner(AlliedSentinel s) {
            this.s = s;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            ServerPlayer o = s.ownerPlayer();
            return s.getTarget() == null && o != null && s.distanceToSqr(o) > 9;
        }

        /** On while walking, and while far off: the search for a spot beside the owner goes on until one is free. */
        @Override
        public boolean canContinueToUse() {
            return canUse() && (s.distanceToSqr(s.ownerPlayer()) > CATCH_UP * CATCH_UP || !s.getNavigation().isDone());
        }

        @Override
        public void stop() {
            s.getNavigation().stop();
        }

        @Override
        public void tick() {
            ServerPlayer o = s.ownerPlayer();
            if (o == null) return;
            long now = s.level().getGameTime();
            if (now < next) return;
            next = now + REPATH;
            if (s.distanceToSqr(o) > CATCH_UP * CATCH_UP && s.comeOver(o)) return;
            s.getNavigation().moveTo(o, 1.1);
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
