package com.celestialascent.empire;

import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Shield Drone: the Sentinel Construct's minion, a floating purpur-and-obsidian sphere with a violet lens, held up by a
 * rune circle. About 0.75 blocks across, 20 health; it flies (no gravity, {@code fly} for its move loop) up to a player
 * and zaps it for 4.
 *
 * <p>Two of them arrive with the Construct's stage changes like every boss minion and fight on their own. Drones its
 * {@code shield_drones} attack calls are <em>linked</em> ({@link #linkShield}): they orbit the Construct at its chest
 * height ({@link #ORBIT_RADIUS}), a tether from each to it, and while one of them lives the Construct is immune
 * ({@link SentinelConstruct#shielded()}). Destroy them to break the shield. The link is saved, so a reload keeps it.
 */
public class ShieldDrone extends BossMinion {
    private static final EntityDataAccessor<Boolean> LINKED = SynchedEntityData.defineId(ShieldDrone.class, EntityDataSerializers.BOOLEAN);

    /** Radius (blocks) of a linked drone's orbit around the Construct, and its height above the Construct's feet. */
    public static final double ORBIT_RADIUS = 3.4, ORBIT_HEIGHT = 2.1;
    /**
     * Degrees a linked drone's spot moves along its orbit per tick: 0.12 blocks a tick at {@link #ORBIT_RADIUS}. The
     * drone is moved to its spot directly ({@link GuardGoal}), at most {@link #GUARD_STEP} a tick, so it keeps up (its
     * flying move control tops out at about 0.11 blocks a tick: at 3 degrees a tick it trailed on an inner circle).
     */
    public static final int ORBIT_SPEED = 2;
    /** Most a linked drone moves toward its orbit spot in a tick (blocks): it catches up after its spawn. */
    public static final double GUARD_STEP = 0.4;
    /** Least angle (degrees) between two linked drones' spots: each starts at its own spawn angle, pushed apart to this. */
    public static final float MIN_GAP = 120f;
    /** The tether's glow and core (blocks): a crackling violet arc (Fx 2.0) from the drone to the Construct's chest. */
    private static final double TETHER_GLOW = 0.26, TETHER_CORE = 0.05;

    /** Where on its orbit a linked drone stands at game time 0 (degrees); saved with the link. */
    private float orbitPhase;
    /**
     * Its tether to the Construct while linked (server): an arc that is its Construct's effect (it goes with the Construct
     * too), re-aimed every tick as the drone orbits; {@link Fx2.Handle#NONE} while there is none.
     */
    private Fx2.Handle tether = Fx2.Handle.NONE;

    public ShieldDrone(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(20, 4, 0.3, 2)
                .add(Attributes.FLYING_SPEED, 0.55)
                .add(Attributes.ATTACK_KNOCKBACK, 0.4);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(true);
        return nav;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LINKED, false);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        // Before the swing (both move and look): a linked drone guards its Construct instead of chasing players.
        goalSelector.addGoal(1, new GuardGoal(this));
        // Idle, it wanders in the air: the walker's stroll would take it down to the ground.
        goalSelector.removeAllGoals(g -> g.getClass() == net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal.class);
        goalSelector.addGoal(6, new net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal(this, 0.8));
    }

    // ---- the shield ----------------------------------------------------------------------------

    /**
     * Where linked drones start on their orbit ({@link #linkShield}): each at the angle where it spawned, so none flies
     * across the Construct to a spot on the far side, its spot there as its spawn ends ({@link BossMinion#SPAWN_TICKS});
     * two closer than {@link #MIN_GAP} are pushed apart evenly (along the circle, never through the middle).
     */
    public static float[] startPhases(CelestialBoss boss, java.util.List<ShieldDrone> drones) {
        float[] out = new float[drones.size()];
        float now = orbitAngle(boss.level().getGameTime() + SPAWN_TICKS);
        for (int i = 0; i < out.length; i++) {
            ShieldDrone d = drones.get(i);
            float at = (float) Math.toDegrees(Math.atan2(d.getZ() - boss.getZ(), d.getX() - boss.getX()));
            out[i] = net.minecraft.util.Mth.wrapDegrees(at - now);
        }
        if (out.length == 2) {
            float gap = net.minecraft.util.Mth.wrapDegrees(out[1] - out[0]);
            if (Math.abs(gap) < MIN_GAP) {
                float push = (MIN_GAP - Math.abs(gap)) / 2, sign = gap < 0 ? -1 : 1;
                out[0] = net.minecraft.util.Mth.wrapDegrees(out[0] - sign * push);
                out[1] = net.minecraft.util.Mth.wrapDegrees(out[1] + sign * push);
            }
        }
        return out;
    }

    /** How far round its orbit (degrees) a linked drone's spot has turned at {@code gameTime}, from its phase. */
    static float orbitAngle(long gameTime) {
        return Math.floorMod(ORBIT_SPEED * gameTime, 360L);
    }

    /** Links it to its Construct's shield (or unlinks it): it orbits from {@code phaseDeg} on its circle. */
    public void linkShield(boolean linked, float phaseDeg) {
        entityData.set(LINKED, linked);
        orbitPhase = phaseDeg;
        if (!linked) dropTether();
    }

    /** Whether it holds up its Construct's shield. Synced. */
    public boolean shieldLinked() {
        return entityData.get(LINKED);
    }

    /** Where a linked drone wants to be now: on its orbit around the Construct, at the Construct's chest height. */
    public Vec3 orbitSpot(CelestialBoss boss) {
        double a = Math.toRadians(orbitPhase + orbitAngle(level().getGameTime()));
        return boss.position().add(Math.cos(a) * ORBIT_RADIUS, ORBIT_HEIGHT * boss.stageSize(), Math.sin(a) * ORBIT_RADIUS);
    }

    /** Where the tether meets the Construct: its chest. */
    private static Vec3 chest(CelestialBoss boss) {
        return boss.position().add(0, 2.05 * boss.stageSize(), 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) return;
        CelestialBoss b = boss();
        if (!shieldLinked() || isDeadOrDying() || b == null) {
            dropTether();
            return;
        }
        Vec3 from = position().add(0, getBbHeight() / 2, 0), to = chest(b);
        if (!tether.running()) {
            tether = b.fx(Fx2.arc(from, to, SentinelConstruct.SHIELD_MAX + 40).color(SentinelConstruct.VIOLET).width(TETHER_GLOW)
                    .inner(TETHER_CORE));
        } else {
            tether.aim(from, to);
        }
    }

    /** Its tether, while it holds one (a GameTest hook). */
    public Fx2.Handle tether() {
        return tether;
    }

    private void dropTether() {
        tether.stop();
        tether = Fx2.Handle.NONE;
    }

    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (level().isClientSide) return;
        dropTether();
        setNoGravity(false); // its wreck drops while it breaks apart
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) dropTether();
        super.remove(reason);
    }

    // ---- flight --------------------------------------------------------------------------------

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource src) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, net.minecraft.core.BlockPos pos) {}

    @Override
    protected String moveAnimation() {
        return "fly";
    }

    @Override
    protected float sizeVariation() {
        return 0.04f;
    }

    /**
     * A linked drone circles its Construct ({@link #orbitSpot}) and looks at it; it neither chases nor swings meanwhile.
     * Its circling is scripted: it is moved toward its spot directly, at most {@link #GUARD_STEP} a tick (blocks stop it
     * as any move), not through its move control, which could not keep up.
     */
    static final class GuardGoal extends Goal {
        private final ShieldDrone d;

        GuardGoal(ShieldDrone d) {
            this.d = d;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return d.shieldLinked() && !d.isEmerging() && d.boss() != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            CelestialBoss b = d.boss();
            if (b == null) return;
            Vec3 at = d.orbitSpot(b);
            d.getNavigation().stop();
            Vec3 step = at.subtract(d.position());
            double len = step.length();
            d.setDeltaMovement(len > GUARD_STEP ? step.scale(GUARD_STEP / len) : step);
            Vec3 c = chest(b);
            d.getLookControl().setLookAt(c.x, c.y, c.z, 30f, 30f);
        }
    }

    // ---- sounds and save -----------------------------------------------------------------------

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.BEACON_ACTIVATE;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.BEACON_POWER_SELECT;
    }

    @Override
    protected void onHit(LivingEntity target) {
        playSound(SoundEvents.SHULKER_BULLET_HIT, 1f, 1.4f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BEACON_AMBIENT;
    }

    @Override
    protected float getSoundVolume() {
        return 0.5f;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.SHULKER_HURT_CLOSED;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEACON_DEACTIVATE;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (shieldLinked()) {
            tag.putBoolean("ShieldLink", true);
            tag.putFloat("OrbitPhase", orbitPhase);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        linkShield(tag.getBoolean("ShieldLink"), tag.getFloat("OrbitPhase"));
    }
}
