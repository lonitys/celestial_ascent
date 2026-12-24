package com.celestialascent.boss;

import com.celestialascent.boss.difficulty.BossTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.UUID;

/**
 * A boss's minion (boss overhaul): summoned by its boss ({@link CelestialBoss#summonMinions}), it fights for it and
 * belongs to it. It knows its boss by UUID (saved), and every {@link #BOSS_CHECK_TICKS} ticks it leaves (is discarded)
 * unless that boss is alive and loaded in its level (waiting a little while the boss's chunk is not loaded, see
 * below); it dies with it ({@link #dieWithBoss}). It targets players only,
 * never its boss, other minions or other bosses, and it walks up and swings at them: a telegraphed hit that lands on
 * {@link #attackImpactTick()} if the target is still within reach, for its attack damage times its boss's damage
 * factor ({@link #damageFactor}), like the bosses' own hits. Allies ({@link #isAlly}: its boss, its
 * siblings, their projectiles) never hurt or debuff it, and it never hurts them. It stays with its boss ({@link #LEASH})
 * and never despawns far from players (it leaves with its boss instead). It drops no loot and gives {@link #XP} XP when
 * a player kills it.
 *
 * <p>Animation contract (GeckoLib, models keyed by name, see client.MinionRenderer; {@link #animationNames()}): "idle",
 * "walk" ({@link #moveAnimation()}; "fly" for a flying minion), "attack" (the swing: a wind-up, then the hit at {@link #attackImpactTick()} ticks), "spawn" (as it appears,
 * {@link #SPAWN_TICKS} ticks, during which it neither moves nor attacks) and "death" (it is removed 20 ticks after it
 * dies). Missing ones fall back ({@link BossAnimations}): the move loop and "spawn" to "idle"; without "attack" or "death"
 * nothing plays. The animation GameTest requires all five.
 *
 * <p>After a restart a minion may load before its boss. It remembers where its boss was (saved, "BossPos") and is
 * leashed there again on load; a check that does not find its boss gives it up only once the chunks around the boss's
 * place have their entities loaded (the boss is gone), or after {@link #MAX_MISSED_CHECKS} checks in a row.
 *
 * <p>A boss may make it its echo ({@link #makeEcho}, B3a: the First Ascendant's): tinted, at half health, discarded when
 * its life runs out or its boss dies (no death, no XP), all of it saved. Every other minion is as before.
 */
public abstract class BossMinion extends Monster implements GeoEntity, EchoCapable {
    private static final EntityDataAccessor<Boolean> EMERGING = SynchedEntityData.defineId(BossMinion.class, EntityDataSerializers.BOOLEAN);
    /** A ruin vault's guardian ({@link #isGuardian}): synced, its renderer may show a guardian look. */
    private static final EntityDataAccessor<Boolean> GUARDIAN = SynchedEntityData.defineId(BossMinion.class, EntityDataSerializers.BOOLEAN);
    /** An echo's tint 0xRRGGBB, -1 for no echo ({@link #echoTint}): synced, its renderer draws an echo translucent and tinted. */
    private static final EntityDataAccessor<Integer> ECHO = SynchedEntityData.defineId(BossMinion.class, EntityDataSerializers.INT);

    /** Ticks of the spawn: the minion appears out of the ground and stands still. */
    public static final int SPAWN_TICKS = 20;
    /** Ticks between the checks that its boss is alive and loaded. */
    public static final int BOSS_CHECK_TICKS = 20;
    /** XP a minion gives when a player kills it. */
    public static final int XP = 5;
    /**
     * Its leash to its boss (blocks): it takes as targets only players this close to its boss, and walks back to it
     * when farther without one. The leash follows the boss (renewed with every boss check), not the boss's altar.
     */
    public static final int LEASH = 24;
    /** Slack (blocks) of the hit beyond the reach a swing starts in: a target must step a good way back to dodge it. */
    public static final double HIT_SLACK = 0.45;
    /**
     * A minion leaves on this many checks in a row that miss its boss while the boss's chunk is not loaded (after a
     * restart the minion's chunk may load first): 5 s of waiting.
     */
    public static final int MAX_MISSED_CHECKS = 5;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    /** Its boss, or null (it then leaves on its next check). Saved ("Boss"). */
    @Nullable
    private UUID bossId;
    /** Ticks left of an echo's life ({@link #makeEcho}). Saved ("EchoTicks"). */
    private int echoTicks;
    /** Where its boss was when last seen, or null: its leash's centre, and the chunk a missed check looks at. Saved ("BossPos"). */
    @Nullable
    private BlockPos bossPos;
    /** Its boss's type as last seen ({@link #bossType()}), or null. Saved ("BossType"). */
    @Nullable
    private String bossType;
    /** Checks in a row that missed its boss while the boss's chunk was not loaded. */
    private int missedChecks;
    /** Where a guardian keeps watch (its leash's centre), or null. Saved ("GuardPos"). */
    @Nullable
    private BlockPos guardPos;
    /** Ticks of the spawn left (server). */
    private int emergeTicks;
    /** Set as it dies with its boss: no XP then. */
    private boolean diesWithBoss;
    /** Tick of the running swing (0 on its first), or -1. */
    private int swingTick = -1;
    /** Ticks until it may swing again. */
    private int swingCooldown;

    protected BossMinion(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = XP;
    }

    /** Attributes of a minion: health, attack damage (before its {@link #damageFactor}), speed and armor. */
    public static AttributeSupplier.Builder minionAttributes(double health, double damage, double speed, double armor) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.ARMOR, armor)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    // ---- subclass contract ---------------------------------------------------------------------

    /** Tick of its swing on which the hit lands: the wind-up comes before it. Matches its "attack" animation. */
    public int attackImpactTick() {
        return 9;
    }

    /** Ticks a swing lasts: the "attack" animation's length. */
    protected int attackDuration() {
        return 18;
    }

    /** Ticks from the end of a swing until it may swing again. */
    protected int attackCooldown() {
        return 14;
    }

    /** Called when its swing hits a target (after the damage): an effect of its kind. */
    protected void onHit(LivingEntity target) {}

    /** Played as it appears, at the start of its spawn; null for none. */
    @Nullable
    protected SoundEvent spawnSound() {
        return null;
    }

    /** Played as its swing starts (the wind-up); null for none. */
    @Nullable
    protected SoundEvent swingSound() {
        return null;
    }

    /** Its move loop: "walk" (a flying minion: "fly"). */
    protected String moveAnimation() {
        return "walk";
    }

    /** The animations its file must have, the contract above: "idle", its move loop, "attack", "spawn", "death". */
    public final java.util.List<String> animationNames() {
        return java.util.List.of("idle", moveAnimation(), "attack", "spawn", "death");
    }

    /** How much its model's size varies between individuals (0.06: up to 6% larger or smaller). */
    protected float sizeVariation() {
        return 0.06f;
    }

    // ---- its boss ------------------------------------------------------------------------------

    /** Makes it this boss's minion, leashed to it ({@link #LEASH}). */
    public void setBoss(CelestialBoss boss) {
        setBoss(boss.getUUID());
        seenBoss(boss);
    }

    /**
     * Makes it the minion of the boss with this UUID (GameTest and screenshot hook; null for none). It knows neither
     * the place nor the type of its boss then, so the first check that misses the boss gives it up.
     */
    public void setBoss(@Nullable UUID boss) {
        this.bossId = boss;
        this.bossType = null;
    }

    /** Its boss is alive and loaded here: its type and place are remembered, and the leash moves there. */
    private void seenBoss(CelestialBoss b) {
        bossType = b.bossId().getPath();
        seenBossAt(b.blockPosition());
    }

    /**
     * Its boss's type (the path of its {@link CelestialBoss#bossId}, also its config section), as last seen, or null
     * for a minion that never saw a boss (a ruin's guardian). Saved ("BossType"): its damage falls back to that type's
     * tuning while its boss is not loaded ({@link #damageFactor}).
     */
    @Nullable
    public String bossType() {
        return bossType;
    }

    /** Its boss is at {@code pos}: remembered, and the leash moves there. */
    private void seenBossAt(BlockPos pos) {
        bossPos = pos.immutable();
        missedChecks = 0;
        restrictTo(bossPos, LEASH);
    }

    /**
     * Every {@link #BOSS_CHECK_TICKS} ticks: its boss alive and loaded here keeps it (and moves its leash); otherwise it
     * leaves at once if the 3x3 chunks around where its boss was all have their entities loaded (the boss is gone, not
     * just a chunk over, still loading) or it knows no place of its boss, and else (after a restart, the boss's chunks
     * not loaded yet) only on the {@link #MAX_MISSED_CHECKS}th miss in a row.
     */
    private void checkBoss() {
        if (isGuardian()) {
            if (guardPos == null) guardPos = blockPosition();
            restrictTo(guardPos, GUARD_LEASH);
            return;
        }
        CelestialBoss b = boss();
        if (b != null) {
            seenBoss(b);
            return;
        }
        if (bossPos == null || !(level() instanceof ServerLevel sl) || entitiesLoadedAround(sl, bossPos) || ++missedChecks >= MAX_MISSED_CHECKS) {
            discard();
        }
    }

    /** A guardian stays within this many blocks of where it keeps watch. */
    public static final int GUARD_LEASH = 10;

    /**
     * Whether it is a ruin vault's guardian (ruins: {@code "Guardian": 1b} in the structure NBT): it belongs to no boss,
     * never leaves for want of one and keeps watch where it was placed, within {@link #GUARD_LEASH} blocks. It fights
     * like any minion and is never one of a boss's linked minions.
     */
    public boolean isGuardian() {
        return entityData.get(GUARDIAN);
    }

    public void setGuardian(boolean guardian) {
        entityData.set(GUARDIAN, guardian);
    }

    /** Whether the 3x3 chunks around {@code pos} all have their entities loaded. */
    private static boolean entitiesLoadedAround(ServerLevel sl, BlockPos pos) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!sl.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(cx + dx, cz + dz))) return false;
            }
        }
        return true;
    }

    /** Its boss's UUID, or null. */
    @Nullable
    public UUID bossId() {
        return bossId;
    }

    /** Its boss if that is alive and loaded in this level, else null. Server only: null on the client. */
    @Nullable
    public CelestialBoss boss() {
        if (bossId == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(bossId) instanceof CelestialBoss b && b.isAlive() && !b.isRemoved() ? b : null;
    }

    /**
     * Whether an entity fights on its side: itself, its boss, the boss's other minions, and the projectiles any of them
     * own. It never hurts them, and their hits and harmful effects never reach it.
     */
    public boolean isAlly(@Nullable Entity e) {
        if (e instanceof Projectile p) e = p.getOwner();
        if (e == null) return false;
        if (e == this) return true;
        if (bossId == null) return false;
        if (e instanceof CelestialBoss b) return bossId.equals(b.getUUID());
        return e instanceof BossMinion m && bossId.equals(m.bossId);
    }

    /**
     * Dies because its boss died: its death plays as usual, it drops nothing and gives no XP (also when a player hit it
     * just before). An echo vanishes instead (discarded: no death).
     */
    public void dieWithBoss() {
        if (!isAlive()) return;
        if (isEcho()) {
            discard();
            return;
        }
        diesWithBoss = true;
        kill();
    }

    // ---- an echo (B3a decision E10) --------------------------------------------------------------

    @Override
    public int echoTint() {
        return entityData.get(ECHO);
    }

    @Override
    public void makeEcho(int tint, int lifetime) {
        entityData.set(ECHO, tint & 0xFFFFFF);
        echoTicks = lifetime;
        EchoCapable.halve(this);
    }

    @Override
    public int echoTicksLeft() {
        return isEcho() ? echoTicks : 0;
    }

    @Override
    public void setEchoTicksLeft(int ticks) {
        echoTicks = ticks;
    }

    // ---- spawn ---------------------------------------------------------------------------------

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(EMERGING, false);
        b.define(GUARDIAN, false);
        b.define(ECHO, -1);
    }

    /**
     * Plays its spawn ("spawn", {@link #SPAWN_TICKS} ticks): meanwhile it neither moves nor swings. Called as its boss
     * summons it, before it is added to the level, so every client sees the spawn from its first frame.
     */
    public void startEmerging() {
        emergeTicks = SPAWN_TICKS;
        entityData.set(EMERGING, true);
        getNavigation().stop();
        updateControlFlags();
        SoundEvent s = spawnSound();
        if (s != null) playSound(s, 1.2f, 0.9f + random.nextFloat() * 0.2f);
    }

    /** True while its spawn plays. Synced: the client plays "spawn" meanwhile. */
    public boolean isEmerging() {
        return entityData.get(EMERGING);
    }

    /** While it appears, it neither walks nor turns nor jumps (Mob.tick renews this every 5 ticks). */
    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (isEmerging()) {
            goalSelector.setControlFlag(Goal.Flag.MOVE, false);
            goalSelector.setControlFlag(Goal.Flag.LOOK, false);
            goalSelector.setControlFlag(Goal.Flag.JUMP, false);
        }
    }

    /**
     * Server: the spawn counts down, the swing cooldown too, and every {@link #BOSS_CHECK_TICKS} ticks (from its 20th
     * tick, also with no AI) it checks its boss ({@link #checkBoss}): if the boss is alive and loaded here, its leash
     * moves to where the boss is now; if not, it leaves (at once, or after a few checks while the boss's chunk is not
     * loaded). A dying minion finishes its death. An echo whose life runs out is discarded: no death, no loot.
     */
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) return;
        if (emergeTicks > 0 && --emergeTicks == 0) {
            entityData.set(EMERGING, false);
            updateControlFlags();
        }
        if (swingCooldown > 0) swingCooldown--;
        if (!isDeadOrDying() && tickCount % BOSS_CHECK_TICKS == 0) checkBoss();
        if (isEcho() && !isRemoved() && !isDeadOrDying() && --echoTicks <= 0) discard();
    }

    // ---- targets and allies --------------------------------------------------------------------

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new SwingGoal(this));
        goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12f));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /**
     * It targets players only (vanilla's own rules then leave out creative and spectator players), and a player's decoy
     * (armor.AbilityTargets.decoy: the Imperial set's Afterimage, which a minion, a monster and no boss, falls for).
     */
    @Override
    public boolean canAttack(LivingEntity target) {
        return (target instanceof Player || com.celestialascent.armor.AbilityTargets.decoy(target)) && super.canAttack(target);
    }

    /**
     * Only a player or a player's decoy can be its target: never its boss, other minions, other bosses or a player's allied
     * sentinel. canAttack agrees: vanilla's target goals drop a target canAttack refuses.
     */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && !(target instanceof Player) && !com.celestialascent.armor.AbilityTargets.decoy(target)) return;
        super.setTarget(target);
    }

    /** An ally's damage (its boss's, a sibling's, their projectiles') never reaches it. */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        Entity attacker = src.getEntity();
        if (attacker != null && attacker != this && isAlly(attacker)) return false;
        return super.hurt(src, amount);
    }

    /** Nor does an ally's harmful effect (its boss's chill, say). */
    @Override
    public boolean addEffect(MobEffectInstance effect, @Nullable Entity source) {
        if (source != null && source != this && isAlly(source) && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
            return false;
        }
        return super.addEffect(effect, source);
    }

    // ---- attacks -------------------------------------------------------------------------------

    /**
     * Its damage multiplier: its boss's ({@link CelestialBoss#damageFactor}: preset, config, gear scaling); while its
     * boss is not loaded (unloaded, or gone before its next check) the tuning of its boss's type ({@link #bossType}:
     * the preset, the global options and that boss's section, without gear scaling); for a minion of no boss (a ruin's
     * guardian) the tuning of no boss in particular (the preset and the global options). {@link BossTuning#DEFAULT}
     * before the config loads. Server side, as damage is.
     */
    public double damageFactor() {
        CelestialBoss b = boss();
        return b != null ? b.damageFactor() : BossTuning.forBoss(bossType).damage();
    }

    /**
     * Its melee hit: its attack damage times its damage factor ({@link #damageFactor}, as
     * {@link CelestialBoss#hitTarget}), its knockback (made safe, as the hit's own: {@link BossKnockback}), then
     * {@link #onHit}. Never on an ally.
     */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof LivingEntity living) || isAlly(target)) return false;
        DamageSource src = damageSources().mobAttack(this);
        boolean hit = living.hurt(src, (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * damageFactor()));
        if (hit) {
            float knockback = getKnockback(target, src);
            if (knockback > 0) {
                BossKnockback.knockback(living, knockback * 0.5, Mth.sin(getYRot() * Mth.DEG_TO_RAD), -Mth.cos(getYRot() * Mth.DEG_TO_RAD));
                setDeltaMovement(getDeltaMovement().multiply(0.6, 1, 0.6));
            }
            if (level() instanceof ServerLevel sl) EnchantmentHelper.doPostAttackEffects(sl, target, src);
            setLastHurtMob(target);
            onHit(living);
        }
        return hit;
    }

    /**
     * Scaled damage from one of its own attacks (an area, a projectile's impact), like {@link CelestialBoss#hitTarget}:
     * players only, never an ally, a boss or a minion.
     *
     * @return whether it hurt the target
     */
    public boolean hitTarget(LivingEntity e, float damage) {
        if (isAlly(e) || e instanceof CelestialBoss || e instanceof BossMinion) return false;
        return e.hurt(damageSources().mobAttack(this), (float) (damage * damageFactor()));
    }

    /** Tick of the running swing (0 on its first), or -1 between swings. Server only. */
    public int swingTick() {
        return swingTick;
    }

    /** Starts a swing at its target: the "attack" animation, its sound; the hit lands on {@link #attackImpactTick()}. */
    private void startSwing() {
        swingTick = 0;
        getNavigation().stop();
        triggerAnim("attack", "attack");
        SoundEvent s = swingSound();
        if (s != null) playSound(s, 1f, 0.9f + random.nextFloat() * 0.2f);
    }

    /** The swing is over (or cut short): the cooldown starts. */
    private void endSwing() {
        swingTick = -1;
        swingCooldown = attackCooldown();
    }

    /** Whether the target is within the reach of its hit: vanilla's melee reach plus {@code slack} blocks. */
    private boolean inReach(LivingEntity target, double slack) {
        return getAttackBoundingBox().inflate(slack, 0, slack).intersects(target.getHitbox());
    }

    /**
     * Walks to its target and swings when within reach and sight: it stands still through the swing, facing the target,
     * and the hit lands on {@link #attackImpactTick()} only if the target is still within reach then (stepping back
     * during the wind-up dodges it). A swing once started plays out, even if the target dies meanwhile.
     */
    static final class SwingGoal extends Goal {
        private final BossMinion m;
        private int repath;

        SwingGoal(BossMinion m) {
            this.m = m;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = m.getTarget();
            return t != null && t.isAlive() && !m.isEmerging();
        }

        @Override
        public boolean canContinueToUse() {
            return m.swingTick >= 0 || canUse();
        }

        @Override
        public void start() {
            repath = 0;
            m.setAggressive(true);
        }

        @Override
        public void stop() {
            if (m.swingTick >= 0) m.endSwing();
            m.setAggressive(false);
            m.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity t = m.getTarget();
            if (m.swingTick >= 0) {
                m.swingTick++;
                m.getNavigation().stop();
                if (t != null) m.getLookControl().setLookAt(t, 30f, 30f);
                if (m.swingTick == m.attackImpactTick() && t != null && t.isAlive() && m.inReach(t, HIT_SLACK)) m.doHurtTarget(t);
                if (m.swingTick >= m.attackDuration()) m.endSwing();
                return;
            }
            if (t == null) return;
            m.getLookControl().setLookAt(t, 30f, 30f);
            if (--repath <= 0) {
                repath = 4 + m.getRandom().nextInt(6);
                m.getNavigation().moveTo(t, 1.0);
            }
            if (m.swingCooldown == 0 && m.inReach(t, 0) && m.getSensing().hasLineOfSight(t)) m.startSwing();
        }
    }

    // ---- death and loot ------------------------------------------------------------------------

    /** No loot of any kind. */
    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    /** XP only when it did not die with its boss and is no echo. */
    @Override
    public boolean shouldDropExperience() {
        return !diesWithBoss && !isEcho() && super.shouldDropExperience();
    }

    /** A swing in progress stops: the death animation plays alone. */
    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (level().isClientSide) return;
        swingTick = -1;
        stopTriggeredAnim("attack", null);
    }

    /** Its death animation is the effect: no vanilla puff of smoke as it is removed. */
    @Override
    public void handleEntityEvent(byte id) {
        if (id == 60) return;
        super.handleEntityEvent(id);
    }

    /** Render scale of this individual (client): 1 give or take {@link #sizeVariation()}, fixed by its UUID. */
    public float renderScale() {
        long bits = getUUID().getLeastSignificantBits() ^ getUUID().getMostSignificantBits();
        float f = (float) ((bits >>> 20) % 1000L) / 999f;
        return 1f + sizeVariation() * (2 * f - 1);
    }

    // ---- persistence ---------------------------------------------------------------------------

    /**
     * No despawning far from players: a minion stays as long as its boss (a boss is never despawned) and leaves with it
     * ({@link #tick}). In peaceful it still goes, like every monster.
     */
    @Override
    public boolean removeWhenFarAway(double distanceSq) {
        return false;
    }

    /** It stays in its boss's dimension (a boss never changes dimension either). */
    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (bossId != null) tag.putUUID("Boss", bossId);
        CelestialBoss b = boss();
        if (b != null) seenBoss(b); // where it is now, not at the last check; the leash follows
        if (bossPos != null) tag.put("BossPos", NbtUtils.writeBlockPos(bossPos));
        if (bossType != null) tag.putString("BossType", bossType);
        if (isGuardian()) tag.putBoolean("Guardian", true);
        if (guardPos != null) tag.put("GuardPos", NbtUtils.writeBlockPos(guardPos));
        if (isEcho()) {
            tag.putInt("Echo", echoTint());
            tag.putInt("EchoTicks", echoTicks);
        }
    }

    /** Mob saves no leash: it is set again around where its boss was. */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bossId = tag.hasUUID("Boss") ? tag.getUUID("Boss") : null;
        bossType = tag.contains("BossType", net.minecraft.nbt.Tag.TAG_STRING) ? tag.getString("BossType") : null;
        bossPos = null;
        NbtUtils.readBlockPos(tag, "BossPos").ifPresent(this::seenBossAt);
        setGuardian(tag.getBoolean("Guardian"));
        guardPos = NbtUtils.readBlockPos(tag, "GuardPos").orElse(null);
        // A guardian from a structure template has no post yet: it keeps watch where it was placed (its position is read
        // before this), not where it may have been pushed by the time of its first boss check.
        if (guardPos == null && isGuardian()) guardPos = blockPosition();
        if (guardPos != null) restrictTo(guardPos, GUARD_LEASH);
        entityData.set(ECHO, tag.contains("Echo", net.minecraft.nbt.Tag.TAG_INT) ? tag.getInt("Echo") : -1);
        echoTicks = tag.getInt("EchoTicks");
    }

    // ---- GeckoLib ------------------------------------------------------------------------------

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");

    /**
     * "main" plays the base loop from the synced state: "death" while dying, "spawn" (then "idle") while it appears,
     * else "walk" or "idle". It cuts straight into the spawn (no blend from the rest pose, which would flash the whole
     * model before it rises). "attack" plays the swing the server triggers.
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Resolved here, on the client, where the model's animations are known (BossAnimations).
        String walkName = BossAnimations.resolve(this, moveAnimation(), "idle");
        RawAnimation walk = walkName == null ? IDLE : RawAnimation.begin().thenLoop(walkName);
        String spawnName = BossAnimations.resolve(this, "spawn");
        RawAnimation spawn = spawnName == null ? IDLE : RawAnimation.begin().thenPlay(spawnName).thenLoop("idle");
        boolean hasDeath = BossAnimations.resolve(this, "death") != null;
        controllers.add(new AnimationController<>(this, "main", 4, state -> {
            AnimationController<BossMinion> c = state.getController();
            if (isDeadOrDying()) {
                c.transitionLength(2);
                return hasDeath ? state.setAndContinue(DEATH) : PlayState.STOP;
            }
            if (isEmerging()) {
                c.transitionLength(0);
                return state.setAndContinue(spawn);
            }
            c.transitionLength(4);
            return state.setAndContinue(state.isMoving() ? walk : IDLE);
        }));
        AnimationController<BossMinion> attack = new AnimationController<>(this, "attack", 2, state -> PlayState.STOP);
        String swing = BossAnimations.resolve(this, "attack");
        if (swing != null) attack.triggerableAnim("attack", RawAnimation.begin().thenPlay(swing));
        controllers.add(attack);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
