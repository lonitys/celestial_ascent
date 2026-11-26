package com.celestialascent.titans;

import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Frost Titan (400 HP), the pilot of the boss overhaul: the first boss on the 2.0 framework and the worked example the
 * other bosses follow (docs/bosses2/FROST-PILOT-NOTES.md has the patterns, the pitfalls and the timing table its
 * animations are made to).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: slam, ice_spikes, frost_breath, frozen_grasp (gap closer), icicle_volley (anti-air);</li>
 *   <li>stage 2 adds blizzard, glacier_wall and avalanche;</li>
 *   <li>stage 3 adds absolute_zero (the ultimate) and shatter, and slam becomes slam_triple (its variant). The combo
 *       glacial_shatter chains slam_triple, ice_spikes and shatter.</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on the first tick, {@code onImpact}) and
 * RECOVERY (the player's opening). Its arena: the ground freezes as each stage begins (radius {@link #FREEZE_RADIUS}),
 * and glacier walls stand for {@link #WALL_TICKS} ticks, all through arena edits. Without arena edits (config, mob
 * griefing, claims) the same moments become steady warning zones that slow and hurt. A hidden target's cover is broken.
 */
public class FrostTitan extends TitanBoss {
    private static final BlockParticleOption ICE_BITS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState());
    private static final BlockState PACKED_ICE = Blocks.PACKED_ICE.defaultBlockState();
    private static final BlockState BLUE_ICE = Blocks.BLUE_ICE.defaultBlockState();
    private static final BlockState SNOW = Blocks.SNOW.defaultBlockState();

    // ---- arena ----
    /** Radius (blocks) of the ground that freezes as each stage begins; index: the new phase (stage 2, stage 3). */
    public static final int[] FREEZE_RADIUS = {0, 8, 16};
    /** Ticks the frost takes per block outward, so it spreads during the stage change. */
    public static final int FREEZE_STEP = 2;
    /** Ticks the frost field of a refused freeze (no arena edits) lasts. */
    public static final int FREEZE_FALLBACK_TICKS = 100;
    /** Ticks a glacier wall stands before it melts (restored), unless shatter bursts it first. */
    public static final int WALL_TICKS = 600;
    /** Ticks the frost line of a refused glacier wall lasts. */
    public static final int WALL_FALLBACK_TICKS = 300;
    /** Each glacier wall runs from this far from the titan to that far, and is this many blocks high. */
    public static final double WALL_FROM = 3, WALL_TO = 14;
    public static final int WALL_HEIGHT = 3;
    /** Shatter hurts everything within this many blocks of the titan's frost. */
    public static final double SHATTER_REACH = 3;
    /** Ticks the titan's ice spikes stand in stage 3, where shatter can burst them. */
    public static final int SPIKE_LINGER = 120;

    // ---- frozen grasp ----
    /** Farthest the titan slides toward its target for the grasp (blocks), and how far short of it it stops. */
    public static final double GRASP_SLIDE = 16, GRASP_STOP = 2.5;
    /** Radius of the grasp around where the titan stops, and how far it throws (blocks). */
    public static final double GRASP_REACH = 4, GRASP_THROW = 10;
    /** Ticks the grasp holds its victim frozen before the throw. */
    public static final int GRASP_HOLD = 20;
    private static final int GRASP_WINDUP = 18, GRASP_SLIDE_FROM = 8;
    /** Horizontal and upward speed of the throw: about {@link #GRASP_THROW} blocks through the air and a short slide. */
    private static final double THROW_SPEED = 1.12, THROW_LIFT = 0.5;

    // ---- other timings shared by onStart, onTick and later() ----
    private static final int SPIKE_STEP = 2, SPIKE_SEGMENTS = 12;
    private static final double SPIKE_SPACING = 1.4, SPIKE_HALF_WIDTH = 1.2;
    private static final int TRIPLE_GAP = 13;
    private static final int AVALANCHE_FALL = 8;
    private static final double AVALANCHE_LENGTH = 20, AVALANCHE_HALF_WIDTH = 1.5;
    private static final int BLIZZARD_SPIKE = 14;
    private static final double BLIZZARD_RADIUS = 14;
    private static final int ZERO_STEP = 20, ZERO_CHECKS = 4;
    private static final double ZERO_RADIUS = 24, ZERO_STILL = 2;
    private static final int VOLLEY_FLIGHT = 5;
    private static final double VOLLEY_RANGE = 40;

    public FrostTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override public Element element() { return Element.FROST; }
    @Override public double baseMaxHealth() { return 400; }
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.SNOWFLAKE; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Titans.FROST_SHARDLING.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    /** The ground under a point, looked for from the titan's height: where a warning zone or a spike stands. */
    private Vec3 floor(Vec3 p) {
        return ground(p.x, p.z, getY());
    }

    private void chill(LivingEntity e, int freezeTicks, int slowAmp) {
        e.setTicksFrozen(Math.min(e.getTicksFrozen() + freezeTicks, 400));
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, slowAmp), this);
    }

    /** Turns the titan to a point and keeps its head there this tick: an attack's aim, which the target no longer moves. */
    private void holdFacing(Vec3 p) {
        faceTowards(p);
        getLookControl().setLookAt(p.x, getEyeY(), p.z, 360f, 90f);
    }

    // ---- per-run state, set in each attack's onStart ----
    private Vec3 graspFrom, graspTo, graspAim;
    private Telegraph graspZone;
    private LivingEntity held;
    /** Where the running attack was aimed from and toward (flat), and the zone it showed. */
    private Vec3 aimFrom, aimDir;
    private Telegraph aimZone;
    private WarningZone breathZone;
    private final List<WallPlan> wallPlans = new ArrayList<>();
    private final List<Frost> shattering = new ArrayList<>();
    /** absolute_zero: each player's circle at the last check; still inside it at the next one, they freeze. */
    private final Map<UUID, Telegraph> stillZones = new HashMap<>();

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 3: the slam's three waves raise frost spikes, the spike line adds more, then all of it bursts.
        combos.add(BossCombo.of("glacial_shatter", "slam_triple", "ice_spikes", "shatter").phase(2).weight(10).cooldown(400).range(0, 6));
    }

    private void registerStageOne() {
        // A two-fisted slam around itself. Stages 1 and 2: stage 3 has slam_triple instead.
        attacks.add(BossAttack.of("slam").phases(0, 1).range(0, 5.5).cooldown(70).weight(14)
                .windup(18).active(4).recovery(16)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), 5);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> {
                    slamHit(aimZone, 14, 1.2);
                    spikeRing(floor(position()), 3.5, 10, 26, false);
                }));

        // A line of spikes races out toward the target. In stage 3 the spikes stay, for shatter.
        attacks.add(BossAttack.of("ice_spikes").range(3, 18).cooldown(80).weight(12)
                .windup(14).active(SPIKE_STEP * SPIKE_SEGMENTS).recovery(14)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    aimZone = spikeLine(0, SPIKE_SEGMENTS);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimFrom.add(aimDir));
                })
                .onImpact((b, t, i) -> spikeWave()));

        // A freezing cone, aimed as it starts: step out of it.
        attacks.add(BossAttack.of("frost_breath").range(0, 9).cooldown(120).weight(10)
                .windup(12).active(36).recovery(16)
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(floor(position().add(aimDir.scale(0.8))), aimDir, 30, 9.5);
                    telegraph(aimZone);
                    playSound(SoundEvents.POWDER_SNOW_STEP, 2f, 0.4f);
                })
                .onTick((b, t, i) -> {
                    holdFacing(position().add(aimDir));
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    Vec3 mouth = front(1.2, 0.82);
                    Fx.cone(sl(), ParticleTypes.SNOWFLAKE, mouth, aimDir.add(0, -0.18, 0).normalize(), 9, 2.0, 6);
                    if (i % 4 == 0) {
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            hitTarget(e, 2.5f);
                            chill(e, 14, 2);
                        }
                    }
                    if (i % 8 == 0) playSound(SoundEvents.POWDER_SNOW_STEP, 2f, 0.5f);
                })
                // The breath's area while it lasts; it goes with the breath, also when the breath is cut short.
                .onImpact((b, t, i) -> breathZone = telegraph(aimZone.steady(), stageColor(), b.currentAttack().activeTicks()))
                .onEnd((b, t, i) -> {
                    if (breathZone != null) breathZone.discard();
                    breathZone = null;
                }));

        // Gap closer: skates to its target, grabs whoever is in reach, swings round and hurls them into the arena.
        attacks.add(BossAttack.of("frozen_grasp").gapCloser().range(0, 20).cooldown(200).weight(8)
                .windup(GRASP_WINDUP).active(GRASP_HOLD + 2).recovery(18).animation("attack.ice_spikes")
                .when((b, t) -> isEnemy(t)) // never skates after a target it could not grab (creative)
                .onStart((b, t, i) -> {
                    hint("frozen_grasp");
                    aimDir = flatDirTo(t);
                    double slide = Mth.clamp(horizontalDistance(t) - GRASP_STOP, 0, GRASP_SLIDE);
                    graspFrom = position();
                    graspTo = position().add(aimDir.scale(slide));
                    graspAim = t.position();
                    graspZone = Telegraph.circle(floor(graspTo), GRASP_REACH);
                    telegraph(graspZone);
                    held = null;
                    playSound(SoundEvents.PLAYER_HURT_FREEZE, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (i < GRASP_WINDUP) {
                        holdFacing(graspAim);
                        // The skate: the same step every tick (blocked by walls, up steps), so it arrives as the windup
                        // ends and keeps no momentum into the hold.
                        if (i >= GRASP_SLIDE_FROM) {
                            Vec3 step = graspTo.subtract(graspFrom).scale(1.0 / (GRASP_WINDUP - GRASP_SLIDE_FROM));
                            move(MoverType.SELF, new Vec3(step.x, 0, step.z));
                        }
                        return;
                    }
                    // The hold: it turns half round, its victim frozen in its grip.
                    float turn = 180f * Math.min(1f, (i - GRASP_WINDUP + 1) / (float) GRASP_HOLD);
                    Vec3 facing = aimDir.yRot(-turn * Mth.DEG_TO_RAD);
                    holdFacing(position().add(facing));
                    if (held != null) pin(held, facing);
                })
                .onImpact((b, t, i) -> {
                    setDeltaMovement(0, getDeltaMovement().y, 0); // plants its feet
                    held = graspVictim();
                    if (held == null) {
                        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 0.5f);
                        return;
                    }
                    LivingEntity victim = held;
                    hitTarget(victim, 8);
                    victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), victim.getTicksRequiredToFreeze() + 2 * GRASP_HOLD));
                    playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.4f);
                    Vec3 back = aimDir.scale(-1); // where it faces once it has turned half round: into the arena it came from
                    later(GRASP_HOLD, () -> throwVictim(victim, back));
                })
                .onEnd((b, t, i) -> held = null));

        // Anti-air: icicles flung at a flying or perched target, which they pull down (grounded).
        attacks.add(BossAttack.of("icicle_volley").antiAir().range(0, VOLLEY_RANGE).cooldown(120).weight(10)
                .windup(12).active(VOLLEY_FLIGHT + 1).recovery(14).animation("attack.ice_spikes")
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.5f, 0.6f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.icicle_volley").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> volley(t)));
    }

    private void registerStageTwo() {
        // A storm around it: snow that chills and stings within its radius, and ice spikes under every player.
        attacks.add(BossAttack.of("blizzard").phase(1).range(0, 22).cooldown(200).weight(9)
                .windup(16).active(60).recovery(20)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), BLIZZARD_RADIUS);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    Vec3 c = position();
                    for (int n = 0; n < 4; n++) {
                        double a = random.nextDouble() * Math.PI * 2, r = random.nextDouble() * BLIZZARD_RADIUS;
                        sl().sendParticles(ParticleTypes.SNOWFLAKE, c.x + Math.cos(a) * r, c.y + 4 + random.nextDouble() * 4, c.z + Math.sin(a) * r, 2, 0.5, 0.5, 0.5, 0.05);
                    }
                    // The storm stings within the radius its windup showed.
                    if (k % 5 == 0) {
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            hitTarget(e, 2);
                            chill(e, 12, 1);
                        }
                    }
                    // A spike under each player every 12 ticks; the last ones land before the storm ends.
                    if (k % 12 == 6 && k + BLIZZARD_SPIKE < b.currentAttack().activeTicks()) {
                        for (LivingEntity e : enemiesIn(c, BLIZZARD_RADIUS + 2)) {
                            if (e instanceof Player) blizzardSpike(e);
                        }
                    }
                    if (k % 20 == 0) playSound(SoundEvents.ELYTRA_FLYING, 1.5f, 0.6f);
                }));

        // Three walls of ice rise from it through the arena and split it; they melt after WALL_TICKS.
        attacks.add(BossAttack.of("glacier_wall").phase(1).range(0, 24).cooldown(500).weight(7)
                .windup(20).active(6).recovery(18).animation("attack.slam")
                .onStart((b, t, i) -> {
                    hint("glacier_wall");
                    planWalls(t);
                    for (WallPlan w : wallPlans) telegraph(w.zone());
                    playSound(SoundEvents.GLASS_PLACE, 2f, 0.4f);
                })
                .onImpact((b, t, i) -> raiseWalls()));

        // A wide line of icicles falling from the sky, toward and past the target.
        attacks.add(BossAttack.of("avalanche").phase(1).range(4, 22).cooldown(110).weight(10)
                .windup(20).active(4).recovery(18).animation("attack.blizzard")
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    Vec3 from = floor(position().add(aimDir.scale(2)));
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(AVALANCHE_LENGTH)), AVALANCHE_HALF_WIDTH);
                    telegraph(aimZone);
                    // The icicles leave the sky so that they land on the impact (onStart runs a tick before onTick(0)).
                    Telegraph zone = aimZone;
                    Vec3 dir = aimDir;
                    later(1 + b.currentAttack().impactTick() - AVALANCHE_FALL, () -> icicleRain(zone, dir));
                    playSound(SoundEvents.ELYTRA_FLYING, 2f, 1.4f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(position().add(aimDir));
                })
                .onImpact((b, t, i) -> {
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        hitTarget(e, 10);
                        chill(e, 80, 1);
                    }
                    playSound(SoundEvents.GLASS_BREAK, 2f, 0.6f);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.4f);
                }));
    }

    private void registerStageThree() {
        // The slam's stage-3 form: three waves, in, out, in. The last raises frost spikes around it.
        attacks.add(BossAttack.of("slam_triple").variantOf("slam").phase(2).range(0, 6).cooldown(90).weight(14)
                .windup(16).active(2 * TRIPLE_GAP + 4).recovery(18).animation("attack.slam")
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), 4.5);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> tripleSlam()));

        // Ultimate: whoever stands still freezes solid. Each player's circle shows where not to stay.
        attacks.add(BossAttack.of("absolute_zero").ultimate().phase(2).range(0, ZERO_RADIUS).cooldown(400).weight(9)
                .windup(ZERO_STEP).active(ZERO_STEP * (ZERO_CHECKS - 1) + 10).recovery(10).animation("attack.blizzard")
                .onStart((b, t, i) -> {
                    hint("absolute_zero");
                    playSound(SoundEvents.GLASS_BREAK, 3f, 0.3f);
                    stillZones.clear();
                    for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS)) {
                        if (!(e instanceof Player)) continue;
                        Telegraph z = Telegraph.circle(floor(e.position()), ZERO_STILL);
                        stillZones.put(e.getUUID(), z);
                        telegraph(z);
                    }
                })
                .onTick((b, t, i) -> {
                    if (i % 2 == 0) {
                        Vec3 c = position();
                        sl().sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 3, c.z, 6, 10, 2, 10, 0.02);
                    }
                })
                .onImpact((b, t, i) -> freezeCheck(ZERO_CHECKS - 1)));

        // Every bit of frost the titan left standing bursts.
        attacks.add(BossAttack.of("shatter").phase(2).range(0, 24).cooldown(160).weight(10)
                .windup(20).active(4).recovery(20).animation("attack.slam")
                .when((b, t) -> hasFrost())
                .onStart((b, t, i) -> {
                    hint("shatter");
                    shattering.clear();
                    if (hasFrost()) shattering.addAll(frost);
                    for (Frost f : shattering) telegraph(f.burst);
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> shatter()));
    }

    // ------------------------------------------------------------------ attack parts

    /** A slam's hit: every enemy in its zone, pushed away from the titan, and chilled. */
    private void slamHit(Telegraph zone, float damage, double knockback) {
        if (zone == null) return;
        Vec3 c = position();
        for (LivingEntity e : enemiesIn(zone)) {
            hitTarget(e, damage);
            chill(e, 80, 1);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            e.push(away.x * knockback, 0.35 * knockback, away.z * knockback);
            e.hurtMarked = true;
        }
        sl().sendParticles(ICE_BITS, c.x, c.y + 0.2, c.z, 24, 2.5, 0.2, 2.5, 0.3);
        playSound(SoundEvents.GLASS_BREAK, 2f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
    }

    /**
     * A ring of {@code count} small ice spikes around a point, standing {@code life} ticks. As {@code frost} they stay
     * {@link #SPIKE_LINGER} ticks instead, and shatter can burst them (everything within {@link #SHATTER_REACH} of them).
     */
    private void spikeRing(Vec3 c, double radius, int count, int life, boolean frost) {
        Frost f = frost ? new Frost(Telegraph.circle(c, radius + SHATTER_REACH), level().getGameTime() + SPIKE_LINGER) : null;
        for (int k = 0; k < count; k++) {
            double a = Math.PI * 2 * k / count + random.nextDouble() * 0.2;
            Vec3 at = ground(c.x + Math.cos(a) * radius, c.z + Math.sin(a) * radius, c.y);
            Display.BlockDisplay spike = Fx.spike(sl(), at, BLUE_ICE, 0.6f, 1.6f + random.nextFloat(), 25, 3, frost ? SPIKE_LINGER : life, false);
            if (f != null) f.spikes.add(spike);
        }
        if (f != null) this.frost.add(f);
    }

    /** The spike line from segment {@code first} to segment {@code last} (exclusive) of the running ice_spikes. */
    private Telegraph spikeLine(int first, int last) {
        Vec3 from = floor(aimFrom.add(aimDir.scale(SPIKE_SPACING * first + 0.7)));
        Vec3 to = from.add(aimDir.scale(SPIKE_SPACING * (last - first)));
        return Telegraph.line(from, to, SPIKE_HALF_WIDTH);
    }

    /**
     * The ice_spikes hit: segment k bursts {@code k * SPIKE_STEP} ticks after the impact, segment 0 now. The later ones
     * come through later(), so a cancelled attack stops its wave, and a zone over the segments still to come fills with
     * the wave's front. Each enemy is hit once. In stage 3 the spikes stay as frost.
     */
    private void spikeWave() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir;
        Vec3 origin = aimFrom;
        boolean frost = phase() >= 2;
        Frost f = frost ? new Frost(lineAround(spikeLine(0, SPIKE_SEGMENTS), 0.45, SHATTER_REACH), level().getGameTime() + SPIKE_LINGER) : null;
        if (f != null) this.frost.add(f);
        telegraph(spikeLine(1, SPIKE_SEGMENTS), stageColor(), SPIKE_STEP * (SPIKE_SEGMENTS - 1));
        playSound(SoundEvents.GLASS_BREAK, 2f, 0.7f);
        for (int k = 0; k < SPIKE_SEGMENTS; k++) {
            int seg = k;
            Runnable burst = () -> {
                Vec3 a = ground(origin.x + dir.x * (SPIKE_SPACING * seg + 0.7), origin.z + dir.z * (SPIKE_SPACING * seg + 0.7), origin.y);
                Vec3 p = a.add(dir.scale(SPIKE_SPACING / 2));
                Display.BlockDisplay spike = Fx.spike(sl(), p, (seg % 2 == 0 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE).defaultBlockState(),
                        0.9f, 2.2f + random.nextFloat() * 1.3f, 18, 3, frost ? SPIKE_LINGER : 34, false);
                if (f != null) f.spikes.add(spike);
                for (LivingEntity e : enemiesIn(Telegraph.line(a, a.add(dir.scale(SPIKE_SPACING)), SPIKE_HALF_WIDTH))) {
                    if (!hit.add(e.getUUID())) continue;
                    hitTarget(e, 11);
                    chill(e, 120, 2);
                    e.push(0, 0.6, 0);
                    e.hurtMarked = true;
                }
                playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.2f, 0.6f);
            };
            if (seg == 0) burst.run();
            else later(seg * SPIKE_STEP, burst);
        }
    }

    /** The three waves of slam_triple: in (now), out, in, each with its own zone filling up to it. */
    private void tripleSlam() {
        Vec3 c = floor(position());
        slamHit(aimZone, 11, 0.9);
        spikeRing(c, 3, 8, 22, false);
        Telegraph out = Telegraph.ring(c, 4.5, 8.5);
        telegraph(out, stageColor(), TRIPLE_GAP);
        later(TRIPLE_GAP, () -> {
            slamHit(out, 11, 0.9);
            spikeRing(c, 6.5, 14, 22, false);
            Telegraph in = Telegraph.circle(c, 4.5);
            telegraph(in, stageColor(), TRIPLE_GAP);
            later(TRIPLE_GAP, () -> {
                slamHit(in, 12, 1.3);
                spikeRing(c, 3.5, 8, 26, phase() >= 2);
            });
        });
    }

    /** One blizzard spike under a player: its zone fills for BLIZZARD_SPIKE ticks, then the spike. */
    private void blizzardSpike(LivingEntity e) {
        Vec3 at = ground(e.getX() + random.nextGaussian() * 1.2, e.getZ() + random.nextGaussian() * 1.2, e.getY());
        Telegraph zone = Telegraph.circle(at, 1.6);
        telegraph(zone, stageColor(), BLIZZARD_SPIKE);
        later(BLIZZARD_SPIKE, () -> {
            Fx.spike(sl(), at, BLUE_ICE, 1.0f, 3.2f, 10, 3, 30, false);
            for (LivingEntity hit : enemiesIn(zone)) {
                hitTarget(hit, 10);
                chill(hit, 100, 2);
            }
            playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.6f);
        });
    }

    /** The avalanche's icicles: they fall along its line for AVALANCHE_FALL ticks and land on the impact. */
    private void icicleRain(Telegraph zone, Vec3 dir) {
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        Vec3 from = zone.origin();
        for (double d = 0.75; d < AVALANCHE_LENGTH; d += 1.5) {
            for (double s : new double[]{-0.75, 0.75}) {
                Vec3 p = from.add(dir.scale(d + random.nextDouble() * 0.6 - 0.3)).add(side.scale(s + random.nextDouble() * 0.5 - 0.25));
                Vec3 at = ground(p.x, p.z, from.y);
                Fx.fall(sl(), at, random.nextBoolean() ? BLUE_ICE : PACKED_ICE, 0.45f, 9f + random.nextFloat() * 2, AVALANCHE_FALL);
            }
        }
    }

    /** The grasp's victim: the nearest player in its zone within reach of the titan, else the nearest other creature. */
    private LivingEntity graspVictim() {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : enemiesIn(graspZone)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            double d = e.distanceTo(this);
            if (d > GRASP_REACH + getBbWidth() / 2 + 0.5) continue; // it was stopped on its way: only what it reaches
            double score = d + (e instanceof Player ? 0 : 100); // a player first
            if (score < bestScore) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    /** Holds the grasp's victim in front of the titan, off the ground and frozen. */
    private void pin(LivingEntity victim, Vec3 facing) {
        if (!victim.isAlive() || victim.level() != level() || !isEnemy(victim)) {
            held = null;
            return;
        }
        double out = getBbWidth() / 2 + victim.getBbWidth() / 2 + 0.4;
        Vec3 at = position().add(facing.scale(out)).add(0, 1.0, 0);
        if (level().noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(at))) {
            victim.teleportTo(at.x, at.y, at.z);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /** The end of the hold: the victim flies about {@link #GRASP_THROW} blocks along {@code dir} (flat, unit). */
    private void throwVictim(LivingEntity victim, Vec3 dir) {
        held = null;
        if (!victim.isAlive() || victim.level() != level() || !isEnemy(victim)) return;
        victim.resetFallDistance();
        victim.setDeltaMovement(dir.x * THROW_SPEED, THROW_LIFT, dir.z * THROW_SPEED);
        victim.hasImpulse = true;
        victim.hurtMarked = true; // a player's client gets the throw
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
    }

    /** A target the volley answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /** The volley: icicles fly to the target and pull it down when they arrive, if it is still in reach and sight. */
    private void volley(LivingEntity t) {
        Vec3 from = front(0.9, 0.85);
        Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0);
        for (int k = 0; k < 5; k++) {
            Vec3 jitter = new Vec3(random.nextGaussian() * 0.5, random.nextGaussian() * 0.3, random.nextGaussian() * 0.5);
            Fx.fly(sl(), from.add(jitter.scale(0.4)), to.add(jitter), k % 2 == 0 ? BLUE_ICE : PACKED_ICE, 0.22f, 1.1f, VOLLEY_FLIGHT);
        }
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.6f);
        later(VOLLEY_FLIGHT, () -> {
            if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > VOLLEY_RANGE || !hasLineOfSight(t)) return;
            hitTarget(t, 8);
            chill(t, 40, 1);
            BossAi.groundTarget(this, t);
            playSound(SoundEvents.GLASS_BREAK, 1.5f, 1.2f);
        });
    }

    /**
     * One absolute_zero check (an ultimate hit): a player still inside its circle freezes solid, the others are chilled.
     * Then, with checks left, new circles where they stand now and the next check {@link #ZERO_STEP} ticks later.
     */
    private void freezeCheck(int left) {
        asUltimate(() -> {
            for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS + 4)) {
                Telegraph z = stillZones.get(e.getUUID());
                if (z == null) continue;
                if (z.contains(e.position())) {
                    e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 160, e.getTicksFrozen() + 120));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3), this);
                    hitTarget(e, 7);
                    Fx.spike(sl(), e.position(), PACKED_ICE, 1.4f, 2.4f, 8, 4, 30, false);
                    playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.5f);
                } else {
                    chill(e, 20, 0);
                }
            }
        });
        stillZones.clear();
        if (left <= 0) return;
        for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS)) {
            if (!(e instanceof Player)) continue;
            Telegraph z = Telegraph.circle(floor(e.position()), ZERO_STILL);
            stillZones.put(e.getUUID(), z);
            telegraph(z, stageColor(), ZERO_STEP);
        }
        later(ZERO_STEP, () -> freezeCheck(left - 1));
    }

    // ------------------------------------------------------------------ frost (what shatter bursts)

    /**
     * Frost the titan leaves standing: a glacier wall (ice it raised through arena edits), ice spikes that stay in stage
     * 3, or the frost line that stands in for a wall the arena refused. Shatter bursts all of it, hurting everything
     * within {@link #SHATTER_REACH} blocks ({@link #burst}). Kept in memory only: after a reload the walls still go
     * with the end of the fight, but they no longer shatter or melt early.
     */
    private static final class Frost {
        /** The zone shatter shows and hits: within SHATTER_REACH of the frost. */
        final Telegraph burst;
        /** Game time by which it is gone by itself (spikes sink, a frost line fades); a wall melts through {@link #melt}. */
        final long until;
        final List<Display.BlockDisplay> spikes = new ArrayList<>();
        /** Ice blocks it raised, arena edits of the titan's. */
        final List<BlockPos> blocks = new ArrayList<>();
        /** The steady zone of a frost line (a refused wall), or null. */
        WarningZone hazard;
        boolean gone;

        Frost(Telegraph burst, long until) {
            this.burst = burst;
            this.until = until;
        }
    }

    /** Frost standing now, oldest first. */
    private final List<Frost> frost = new ArrayList<>();

    /** Whether any frost stands (what shatter needs); forgets frost that is gone. */
    public boolean hasFrost() {
        long now = level().getGameTime();
        frost.removeIf(f -> f.gone || now >= f.until);
        return !frost.isEmpty();
    }

    /**
     * What lies within {@code reach} blocks of a row of frost along {@code line} (only its course is used), the row
     * {@code halfWidth} wide on each side: a line grown by {@code reach} on every side.
     */
    private static Telegraph lineAround(Telegraph line, double halfWidth, double reach) {
        Vec3 dir = Vec3.directionFromRotation(0, line.yaw());
        Vec3 from = line.origin().subtract(dir.scale(reach));
        return Telegraph.line(from, from.add(dir.scale(line.length() + 2 * reach)), halfWidth + reach);
    }

    /** Shatter's hit: every enemy within reach of any frost it showed, once, then all that frost bursts. */
    private void shatter() {
        Set<UUID> hit = new HashSet<>();
        for (Frost f : shattering) {
            for (LivingEntity e : enemiesIn(f.burst)) {
                if (!hit.add(e.getUUID())) continue;
                hitTarget(e, 12);
                chill(e, 60, 1);
            }
        }
        for (Frost f : shattering) burst(f);
        shattering.clear();
        playSound(SoundEvents.GLASS_BREAK, 3f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.5f, 1.2f);
    }

    /** Frost bursts: its spikes break, its ice is restored (with the sight and sound of breaking ice), its zone goes. */
    private void burst(Frost f) {
        if (f.gone) return;
        f.gone = true;
        frost.remove(f);
        for (Display.BlockDisplay spike : f.spikes) {
            if (spike.isRemoved()) continue;
            Vec3 p = spike.position();
            sl().sendParticles(ICE_BITS, p.x, p.y + 0.6, p.z, 8, 0.3, 0.5, 0.3, 0.15);
            spike.discard();
        }
        for (BlockPos p : f.blocks) {
            BlockState s = level().getBlockState(p);
            if (s.is(Blocks.BLUE_ICE)) level().levelEvent(2001, p, Block.getId(s)); // the top of each column: break particles
        }
        arena().restore(f.blocks);
        if (f.hazard != null) f.hazard.discard();
    }

    /** A glacier wall's time is up: its ice is restored, unless it has burst already. */
    private void melt(Frost f) {
        if (f.gone) return;
        f.gone = true;
        frost.remove(f);
        arena().restore(f.blocks);
        playSound(SoundEvents.GLASS_BREAK, 1f, 1.6f);
    }

    // ------------------------------------------------------------------ glacier walls

    /** One glacier wall, planned as its windup starts: its line, its zone and the block columns along it (bottom block). */
    private record WallPlan(Vec3 from, Vec3 to, Telegraph zone, List<BlockPos> columns) {}

    /** Three walls 120 degrees apart from the titan, turned so the target stands between two of them, not on one. */
    private void planWalls(LivingEntity target) {
        wallPlans.clear();
        Vec3 c = position();
        Vec3 toTarget = flatDirTo(target);
        for (int k = 0; k < 3; k++) {
            Vec3 dir = toTarget.yRot((60 + 120 * k) * Mth.DEG_TO_RAD);
            Vec3 from = floor(c.add(dir.scale(WALL_FROM))), to = floor(c.add(dir.scale(WALL_TO)));
            LinkedHashSet<Long> seen = new LinkedHashSet<>();
            List<BlockPos> columns = new ArrayList<>();
            for (double d = WALL_FROM; d <= WALL_TO; d += 0.35) {
                int x = Mth.floor(c.x + dir.x * d), z = Mth.floor(c.z + dir.z * d);
                if (!seen.add(BlockPos.asLong(x, 0, z))) continue;
                BlockPos base = wallBase(x, z);
                if (base != null) columns.add(base);
            }
            wallPlans.add(new WallPlan(from, to, Telegraph.line(from, to, 0.6), columns));
        }
    }

    /** The lowest block of a wall column: the first free block on the ground (a snow layer or grass on it is replaced), or null. */
    private BlockPos wallBase(int x, int z) {
        double top = ZoneGround.groundY(level(), x, z, getY(), 8);
        if (Double.isNaN(top)) return null;
        int y = Mth.ceil(top - 1e-3);
        BlockPos below = new BlockPos(x, y - 1, z);
        if (free(below)) y--; // a cover on the ground: the wall stands in its place
        return new BlockPos(x, y, z);
    }

    /** Free for a wall block: air or something replaceable (grass, a snow layer) without fluid, and no creature in it. */
    private boolean free(BlockPos p) {
        BlockState s = level().getBlockState(p);
        if (!s.isAir() && !(s.canBeReplaced() && s.getFluidState().isEmpty())) return false;
        return level().getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty();
    }

    /**
     * The walls rise, a row every 2 ticks from the impact. A wall the arena refuses outright (no block of it could be
     * placed: arena changes off, mob griefing, a claim) becomes a frost line instead: a steady zone that hurts and slows.
     */
    private void raiseWalls() {
        long now = level().getGameTime();
        for (WallPlan w : wallPlans) {
            Frost f = new Frost(lineAround(w.zone(), 0.5, SHATTER_REACH), now + WALL_TICKS);
            int tried = 0;
            for (BlockPos base : w.columns()) {
                if (!free(base)) continue;
                tried++;
                if (arena().set(base, PACKED_ICE)) f.blocks.add(base);
            }
            if (tried > 0 && f.blocks.isEmpty()) {
                frostLine(w);
                continue;
            }
            if (f.blocks.isEmpty()) continue;
            frost.add(f);
            List<BlockPos> bases = new ArrayList<>(f.blocks);
            for (int row = 1; row < WALL_HEIGHT; row++) {
                int r = row;
                later(2 * row, () -> {
                    if (f.gone) return;
                    for (BlockPos base : bases) {
                        BlockPos p = base.above(r);
                        // On its own row below (still standing, not broken meanwhile), into free space.
                        if (!level().getBlockState(base.above(r - 1)).is(Blocks.PACKED_ICE) || !free(p)) continue;
                        if (arena().set(p, r == WALL_HEIGHT - 1 ? BLUE_ICE : PACKED_ICE)) f.blocks.add(p);
                    }
                });
            }
            laterUnlessDead(WALL_TICKS, () -> melt(f));
        }
        playSound(SoundEvents.GLASS_PLACE, 2.5f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.6f);
    }

    /**
     * The stand-in for a refused glacier wall: a steady frost line for {@link #WALL_FALLBACK_TICKS} ticks that hurts (2)
     * and slows whoever stands on it once a second. Its damage goes through laterUnlessDead, so it lasts as shown even
     * if the attack is cut short; shatter can burst it.
     */
    private void frostLine(WallPlan w) {
        Telegraph line = Telegraph.line(w.from(), w.to(), 0.75).steady();
        Frost f = new Frost(lineAround(line, 0.75, SHATTER_REACH), level().getGameTime() + WALL_FALLBACK_TICKS);
        f.hazard = telegraph(line, stageColor(), WALL_FALLBACK_TICKS);
        frost.add(f);
        for (int k = 20; k < WALL_FALLBACK_TICKS; k += 20) {
            laterUnlessDead(k, () -> {
                if (f.gone) return;
                for (LivingEntity e : enemiesIn(line)) {
                    hitTarget(e, 2);
                    chill(e, 30, 1);
                }
            });
        }
    }

    // ------------------------------------------------------------------ the frozen ground (stage changes)

    /**
     * A stage change, in its TRANSITION scene: no damage and no push (the scene's shockwave is the only one). The ground
     * around the titan freezes outward, {@link #FREEZE_STEP} ticks per block, to {@link #FREEZE_RADIUS} blocks: natural
     * soil and snow get a snow layer on top, bare rock and sand turn to packed ice, all through arena edits and restored
     * after the fight. A ring of small spikes rises where the frost stops, well away from the titan, so its silhouette
     * stays free during the stage card. If the arena refuses the freeze, a steady frost field slows players for a while.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        int radius = FREEZE_RADIUS[Math.min(phase, FREEZE_RADIUS.length - 1)];
        if (radius > 0) freezeGround(radius);
        Vec3 c = position();
        s.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 2, c.z, 40, 3, 2, 3, 0.15);
    }

    /** How a freeze is going: columns tried and frozen, and whether it fell back to a frost field. */
    private static final class Freeze {
        int tried, frozen;
        boolean decided, refused;
    }

    private void freezeGround(int radius) {
        BlockPos c = blockPosition();
        int fromY = Mth.floor(getY());
        List<List<BlockPos>> rings = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int ring = (int) Math.sqrt(dx * dx + dz * dz);
                while (rings.size() <= ring) rings.add(new ArrayList<>());
                rings.get(ring).add(new BlockPos(c.getX() + dx, fromY, c.getZ() + dz));
            }
        }
        Freeze freeze = new Freeze();
        Vec3 centre = floor(position());
        for (int k = 0; k < rings.size(); k++) {
            List<BlockPos> ring = rings.get(k);
            Runnable step = () -> freezeRing(ring, freeze, centre, radius);
            if (k == 0) step.run();
            else laterUnlessDead(k * FREEZE_STEP, step);
        }
        laterUnlessDead(radius * FREEZE_STEP + 1, () -> {
            if (!freeze.refused) spikeRing(centre, radius + 1.5, 12 + radius, 50, false);
        });
    }

    /** One ring of the spreading freeze; the first ring with ground to freeze decides whether the arena allows it. */
    private void freezeRing(List<BlockPos> ring, Freeze freeze, Vec3 centre, int radius) {
        if (freeze.refused) return;
        for (BlockPos col : ring) {
            int result = freezeColumn(col.getX(), col.getZ(), col.getY());
            if (result != 0) freeze.tried++;
            if (result > 0) freeze.frozen++;
        }
        if (freeze.decided || freeze.tried == 0) return;
        freeze.decided = true;
        if (freeze.frozen > 0) return;
        freeze.refused = true;
        // No arena edits: a frost field that slows (no damage: the frozen ground it stands for does not hurt either).
        Telegraph field = Telegraph.circle(centre, radius).steady();
        telegraph(field, stageColor(), FREEZE_FALLBACK_TICKS);
        for (int k = 20; k < FREEZE_FALLBACK_TICKS; k += 20) {
            laterUnlessDead(k, () -> {
                for (LivingEntity e : enemiesIn(field)) chill(e, 30, 0);
            });
        }
    }

    /**
     * Freezes the top of one column if it is natural ground ({@link ArenaEdits#NATURAL_GROUND}) open to the sky: soil and
     * snow get a snow layer on top (where one can lie), rock, sand and the rest turn to packed ice. Grass and snow
     * layers on top are looked through; anything else on it (a flower, a build, water) leaves the column as it is.
     *
     * @return 1 frozen, -1 the arena refused, 0 nothing to freeze here
     */
    private int freezeColumn(int x, int z, int fromY) {
        Level level = level();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, fromY + 3, z);
        for (int i = 0; i < 10; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty())) continue;
            if (!s.is(ArenaEdits.NATURAL_GROUND)) return 0;
            BlockPos top = p.immutable(), up = top.above();
            BlockState above = level.getBlockState(up);
            if (above.is(Blocks.SNOW) || !above.getFluidState().isEmpty()) return 0; // snowy already, or under water
            if (s.is(BlockTags.DIRT) || s.is(Blocks.SNOW_BLOCK)) {
                if (!SNOW.canSurvive(level, up)) return 0;
                return arena().set(up, SNOW) ? 1 : -1;
            }
            return arena().set(top, PACKED_ICE) ? 1 : -1;
        }
        return 0;
    }

    // ------------------------------------------------------------------ AI rules

    /** A target hiding behind cover: the titan smashes through it (restored after the fight), or teleports if it cannot. */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        return breakCover(target);
    }
}
