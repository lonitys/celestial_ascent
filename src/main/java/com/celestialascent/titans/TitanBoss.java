package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Shared base for the four Elemental Titans. */
public abstract class TitanBoss extends CelestialBoss {
    protected TitanBoss(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public abstract Element element();

    @Override
    public ResourceLocation bossId() {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, element().key + "_titan");
    }


    @Override
    protected BossEvent.BossBarColor barColor() {
        return switch (element()) {
            case FROST -> BossEvent.BossBarColor.WHITE;
            case TIDE -> BossEvent.BossBarColor.BLUE;
            case STORM -> BossEvent.BossBarColor.YELLOW;
            case MAGMA -> BossEvent.BossBarColor.RED;
        };
    }

    /** What a walker keeps of its velocity each tick on ordinary ground: the block's friction 0.6 times the air's 0.91. */
    public static final double GROUND_KEEP = 0.6 * 0.91;

    /**
     * The titan's steady walking speed on ordinary ground in a stage (phase 0, 1, 2), blocks a tick. Its move control
     * drives it at full speed ({@code BossChaseGoal}'s modifier 1), so vanilla's travel gives: its input is its speed
     * attribute s ({@code Mob.setSpeed} sets zza to it), times 0.98 ({@code LivingEntity.aiStep}); each tick the input
     * times s is added to its velocity, it moves by that, and {@link #GROUND_KEEP} of it is kept for the next tick. So it
     * settles at moving 0.98 s&sup2; / (1 - k) a tick (k = 0.546: an attribute of 0.24 walks 0.124 blocks a tick, 2.5 a
     * second). The walk clips' planted feet slide back at this speed, scaled by the stage's size (exported as the point
     * {@code walk_speed}; {@code TitanAnimTests} measures it in game).
     */
    public double walkSpeed(int phase) {
        double s = getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * stageSpeed(phase);
        return 0.98 * s * s / (1 - GROUND_KEEP);
    }

    /** How much faster than its base speed the titan moves in a stage (phase 0, 1, 2): 1, unless it speeds up. */
    protected double stageSpeed(int phase) {
        return 1;
    }

    /**
     * The walk's points for the timings file, for a titan that walks: {@code walk_speed}, its steady walking speed in
     * stages 1, 2 and 3 (model pixels a second: {@link #walkSpeed} times 16 times 20), and {@code stage_size}, the
     * render scale of each stage ({@link #stageSize}). The walk clips scale their strides by them, so planted feet stay
     * planted at each stage's size and speed (tools/art/animkit/rig.py, {@code stride}).
     */
    protected void exportWalk(com.celestialascent.boss.BossTimings.Extras x) {
        x.point("walk_speed", walkSpeed(0) * 320, walkSpeed(1) * 320, walkSpeed(2) * 320);
        x.point("stage_size", 1.0, 1.0 + STAGE_GROWTH, 1.0 + 2 * STAGE_GROWTH);
    }

    public static AttributeSupplier.Builder titanAttributes(double health, double damage, double speed, double armor) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, health)
                .add(Attributes.ATTACK_DAMAGE, damage)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.ARMOR, armor)
                .add(Attributes.ARMOR_TOUGHNESS, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.6)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5);
    }

    /** Unit vector from the boss to the target on the horizontal plane. */
    protected Vec3 flatDirTo(LivingEntity target) {
        Vec3 d = target.position().subtract(position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : flat.normalize();
    }

    /** True if e is inside a cone from origin along dir (half-angle in degrees, max length). */
    protected static boolean inCone(LivingEntity e, Vec3 origin, Vec3 dir, double halfAngleDeg, double length) {
        Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(origin);
        double dist = to.length();
        if (dist > length || dist < 0.01) return dist < 0.01;
        double cos = to.normalize().dot(dir.normalize());
        return cos >= Math.cos(Math.toRadians(halfAngleDeg));
    }
}
