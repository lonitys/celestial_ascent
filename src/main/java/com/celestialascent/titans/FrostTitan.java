package com.celestialascent.titans;

import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.LineWall;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.SpreadingRings;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx;
import com.mojang.math.Transformation;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
 * and glacier walls stand for {@link #WALL_TICKS} ticks, as saved, timed arena edits. Without arena edits (config, mob
 * griefing, claims) the same moments become steady hazards that slow (and on a wall's line hurt). Its frost (walls,
 * stage-3 spikes, frost lines) is kept under the artifact tag {@link #FROST}, which shatter bursts. A hidden target's
 * cover is broken.
 *
 * <p>It has the full 2.0 animation set ({@link #fullAnimationSet}): a stand and a walk loop per stage, the intro (it
 * breaks out of an ice shell, {@link #onIntro}), both stage changes, the stagger, the death, and one clip per attack,
 * each as long as its attack, its hardest pose on the impact tick (tools/art/titans/frost_titan_anims.py).
 */
public class FrostTitan extends TitanBoss {
    private static final BlockParticleOption ICE_BITS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState());
    private static final BlockState PACKED_ICE = Blocks.PACKED_ICE.defaultBlockState();
    private static final BlockState BLUE_ICE = Blocks.BLUE_ICE.defaultBlockState();
    private static final BlockState SNOW = Blocks.SNOW.defaultBlockState();

    /** The artifact and arena-edit tag of the titan's frost: what shatter bursts. */
    public static final String FROST = "frost";

    // ---- arena ----
    /** Radius (blocks) of the ground that freezes as each stage begins; index: the new phase (stage 2, stage 3). */
    public static final int[] FREEZE_RADIUS = {0, 8, 16};
    /** Ticks the frost takes per block outward, so it spreads during the stage change (faster when the scene is short). */
    public static final int FREEZE_STEP = 2;
    /** The freeze counts as refused when fewer than this share of the ground it should change could change. */
    public static final double FREEZE_MIN_SHARE = 0.25;
    /** Ticks the frost field of a refused freeze (no arena edits) lasts. */
    public static final int FREEZE_FALLBACK_TICKS = 100;
    /** Ticks a glacier wall stands before it melts (its timed edits end), unless shatter bursts it first. */
    public static final int WALL_TICKS = 600;
    /** Ticks the frost line of a refused glacier wall lasts. */
    public static final int WALL_FALLBACK_TICKS = 300;
    /** Each glacier wall runs from this far from the titan to that far, and is this many blocks high. */
    public static final double WALL_FROM = 3, WALL_TO = 14;
    public static final int WALL_HEIGHT = 3;
    /** Shatter hurts everything within about this many blocks of the titan's frost. */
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
    /**
     * The grasp's hand, in model pixels (Bedrock axes: +x the model's left, +y up, -z its front): the point of the right
     * fist the "attack.frozen_grasp" clip holds still through the hold. The clip (tools/art/titans/frost_titan_anims.py)
     * reads this very line, so the victim and the hand cannot drift apart.
     */
    public static final Vec3 GRASP_GRIP = new Vec3(-4, 33, -25);
    /** The share of the victim's height that sits in the hand (its chest, for a player). */
    public static final double GRASP_HELD_AT = 0.6;
    private static final int GRASP_WINDUP = 18, GRASP_SLIDE_FROM = 8;
    /** Horizontal and upward speed of the throw: about {@link #GRASP_THROW} blocks through the air and a short slide. */
    private static final double THROW_SPEED = 1.12, THROW_LIFT = 0.5;

    // ---- other timings shared by onStart, onTick and later() ----
    private static final int SPIKE_STEP = 2, SPIKE_SEGMENTS = 12;
    private static final double SPIKE_SPACING = 1.4, SPIKE_HALF_WIDTH = 1.2;
    private static final int TRIPLE_GAP = 13;
    private static final int AVALANCHE_FALL = 8;
    private static final double AVALANCHE_LENGTH = 20, AVALANCHE_HALF_WIDTH = 1.5;
    private static final int BLIZZARD_SPIKE = 14, BLIZZARD_SPIKES_MAX = 8;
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

    private void chill(LivingEntity e, int freezeTicks, int slowAmp) {
        e.setTicksFrozen(Math.min(e.getTicksFrozen() + freezeTicks, 400));
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, slowAmp), this);
    }

    // ---- per-run state, set in each attack's onStart ----
    private Vec3 graspFrom, graspTo, graspAim;
    private Telegraph graspZone;
    private LivingEntity held;
    /** Where the running attack was aimed from and toward (flat), and the zone it showed. */
    private Vec3 aimFrom, aimDir;
    private Telegraph aimZone;
    private final List<WallPlan> wallPlans = new ArrayList<>();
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

        // A freezing cone, aimed as it starts: step out of it. While it breathes, the cone is a channel: it goes with the
        // breath however the breath ends (its target lost or dead, a stagger, a scene).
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
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks())));

        // Gap closer: skates to its target, grabs whoever is in reach, swings round and hurls them into the arena.
        attacks.add(BossAttack.of("frozen_grasp").gapCloser().range(0, 20).cooldown(200).weight(8)
                .windup(GRASP_WINDUP).active(GRASP_HOLD + 2).recovery(18)
                .when((b, t) -> isEnemy(t)) // never skates after a target it could not grab (creative)
                .onStart((b, t, i) -> {
                    hint("frozen_grasp");
                    aimDir = flatDirTo(t);
                    graspFrom = position();
                    graspTo = position().add(aimDir.scale(graspSlide(horizontalDistance(t))));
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
                    holdFacing(position().add(facing)); // turns the body too: the hand goes round with it
                    if (held != null) pin(held);
                })
                .onImpact((b, t, i) -> {
                    setDeltaMovement(0, getDeltaMovement().y, 0); // plants its feet
                    held = graspVictim();
                    if (held == null) {
                        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 0.5f);
                        return;
                    }
                    LivingEntity victim = held;
                    victim.stopRiding(); // out of a boat or off a horse: the titan holds the rider alone
                    hitTarget(victim, 8);
                    victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), victim.getTicksRequiredToFreeze() + 2 * GRASP_HOLD));
                    playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.4f);
                    Vec3 back = aimDir.scale(-1); // where it faces once it has turned half round: into the arena it came from
                    later(GRASP_HOLD, () -> throwVictim(victim, back));
                })
                // Cut short (a stagger, a stage change, its target lost): the victim is let go, not thrown.
                .onEnd((b, t, i) -> held = null));

        // Anti-air: icicles flung at a flying or perched target, which they pull down (grounded).
        attacks.add(BossAttack.of("icicle_volley").antiAir().range(0, VOLLEY_RANGE).cooldown(120).weight(10)
                .windup(12).active(VOLLEY_FLIGHT + 1).recovery(14)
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
        // A storm around it, its reach a channel while it lasts: snow that chills and stings within it, and ice spikes
        // under every creature in it.
        attacks.add(BossAttack.of("blizzard").phase(1).range(0, 22).cooldown(200).weight(9).persists()
                .windup(16).active(60).recovery(20)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), BLIZZARD_RADIUS);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks()))
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    Vec3 c = position();
                    for (int n = 0; n < 4; n++) {
                        double a = random.nextDouble() * Math.PI * 2, r = random.nextDouble() * BLIZZARD_RADIUS;
                        sl().sendParticles(ParticleTypes.SNOWFLAKE, c.x + Math.cos(a) * r, c.y + 4 + random.nextDouble() * 4, c.z + Math.sin(a) * r, 2, 0.5, 0.5, 0.5, 0.05);
                    }
                    // The storm stings within the radius it shows.
                    if (k % 5 == 0) {
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            strikeHazard(e, 2);
                            chill(e, 12, 1);
                        }
                    }
                    // A spike under each creature every 12 ticks (at most 8); the last ones land before the storm ends.
                    if (k % 12 == 6 && k + BLIZZARD_SPIKE < b.currentAttack().activeTicks()) {
                        int n = 0;
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not armour stands
                            if (n++ >= BLIZZARD_SPIKES_MAX) break;
                            blizzardSpike(e);
                        }
                    }
                    if (k % 20 == 0) playSound(SoundEvents.ELYTRA_FLYING, 1.5f, 0.6f);
                }));

        // Three walls of ice rise from it through the arena and split it; they melt after WALL_TICKS.
        attacks.add(BossAttack.of("glacier_wall").phase(1).range(0, 24).cooldown(500).weight(7)
                .windup(20).active(6).recovery(18)
                .onStart((b, t, i) -> {
                    hint("glacier_wall");
                    planWalls(t);
                    for (WallPlan w : wallPlans) telegraph(w.zone());
                    playSound(SoundEvents.GLASS_PLACE, 2f, 0.4f);
                })
                .onImpact((b, t, i) -> raiseWalls()));

        // A wide line of icicles falling from the sky, toward and past the target.
        attacks.add(BossAttack.of("avalanche").phase(1).range(4, 22).cooldown(110).weight(10)
                .windup(20).active(4).recovery(18)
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
                        strikeHazard(e, 10);
                        chill(e, 80, 1);
                    }
                    playSound(SoundEvents.GLASS_BREAK, 2f, 0.6f);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.4f);
                }));
    }

    private void registerStageThree() {
        // The slam's stage-3 form: three waves, in, out, in. The last raises frost spikes around it.
        attacks.add(BossAttack.of("slam_triple").variantOf("slam").phase(2).range(0, 6).cooldown(90).weight(14)
                .windup(16).active(2 * TRIPLE_GAP + 4).recovery(18)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), 4.5);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> tripleSlam()));

        // Ultimate: whoever stands still freezes solid. Each player's circle shows where not to stay.
        attacks.add(BossAttack.of("absolute_zero").ultimate().phase(2).range(0, ZERO_RADIUS).cooldown(400).weight(9).persists()
                .windup(ZERO_STEP).active(ZERO_STEP * (ZERO_CHECKS - 1) + 10).recovery(10)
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

        // Every bit of frost the titan left standing bursts. Zones for the frost there as it starts; the hit, for the
        // frost still there at the impact.
        attacks.add(BossAttack.of("shatter").phase(2).range(0, 24).cooldown(160).weight(10)
                .windup(20).active(4).recovery(20)
                .when((b, t) -> hasFrost())
                .onStart((b, t, i) -> {
                    hint("shatter");
                    for (Telegraph z : artifacts().zones(FROST, SHATTER_REACH)) telegraph(z);
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> shatter()));
    }

    // ------------------------------------------------------------------ attack parts

    /** A slam's hit: every enemy in its zone, pushed away from the titan (with the hit's knockback, made safe), and chilled. */
    private void slamHit(Telegraph zone, float damage, double knockback) {
        if (zone == null) return;
        Vec3 c = position();
        for (LivingEntity e : enemiesIn(zone)) {
            hitTarget(e, damage);
            chill(e, 80, 1);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(away.x * knockback, 0.35 * knockback, away.z * knockback)));
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
        sl().sendParticles(ICE_BITS, c.x, c.y + 0.2, c.z, 24, 2.5, 0.2, 2.5, 0.3);
        playSound(SoundEvents.GLASS_BREAK, 2f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
    }

    /**
     * A ring of {@code count} small ice spikes around a point, standing {@code life} ticks. As {@code frost} they stay
     * {@link #SPIKE_LINGER} ticks instead, as frost that shatter can burst (everything within its reach of them).
     */
    private void spikeRing(Vec3 c, double radius, int count, int life, boolean frost) {
        List<Display.BlockDisplay> spikes = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            double a = Math.PI * 2 * k / count + random.nextDouble() * 0.2;
            Vec3 at = ground(c.x + Math.cos(a) * radius, c.z + Math.sin(a) * radius, c.y);
            spikes.add(Fx.spike(sl(), at, BLUE_ICE, 0.6f, 1.6f + random.nextFloat(), 25, 3, frost ? SPIKE_LINGER : life, false));
        }
        if (frost) artifacts().spikes(FROST, spikes, Telegraph.circle(c, radius).grown(SHATTER_REACH), level().getGameTime() + SPIKE_LINGER);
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
     * the wave's front. Each enemy is hit once. In stage 3 the spikes stay as frost (the list grows as they rise).
     */
    private void spikeWave() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir;
        Vec3 origin = aimFrom;
        boolean frost = phase() >= 2;
        List<Display.BlockDisplay> spikes = new ArrayList<>();
        if (frost) {
            Telegraph row = Telegraph.line(spikeLine(0, SPIKE_SEGMENTS).origin(), spikeLine(0, SPIKE_SEGMENTS).origin()
                    .add(dir.scale(SPIKE_SPACING * SPIKE_SEGMENTS)), 0.45);
            artifacts().spikes(FROST, spikes, row.grown(SHATTER_REACH), level().getGameTime() + SPIKE_LINGER);
        }
        telegraph(spikeLine(1, SPIKE_SEGMENTS), stageColor(), SPIKE_STEP * (SPIKE_SEGMENTS - 1));
        playSound(SoundEvents.GLASS_BREAK, 2f, 0.7f);
        for (int k = 0; k < SPIKE_SEGMENTS; k++) {
            int seg = k;
            Runnable burst = () -> {
                Vec3 a = ground(origin.x + dir.x * (SPIKE_SPACING * seg + 0.7), origin.z + dir.z * (SPIKE_SPACING * seg + 0.7), origin.y);
                Vec3 p = a.add(dir.scale(SPIKE_SPACING / 2));
                spikes.add(Fx.spike(sl(), p, (seg % 2 == 0 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE).defaultBlockState(),
                        0.9f, 2.2f + random.nextFloat() * 1.3f, 18, 3, frost ? SPIKE_LINGER : 34, false));
                for (LivingEntity e : enemiesIn(Telegraph.line(a, a.add(dir.scale(SPIKE_SPACING)), SPIKE_HALF_WIDTH))) {
                    if (!hit.add(e.getUUID())) continue;
                    hitTarget(e, 11);
                    chill(e, 120, 2);
                    // The lift stretches the hit's knockback's flight: the two together are made safe.
                    e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(0, 0.6, 0)));
                    e.hasImpulse = true;
                    e.hurtMarked = true;
                }
                playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.2f, 0.6f);
            };
            if (seg == 0) burst.run();
            else later(seg * SPIKE_STEP, burst);
        }
    }

    /**
     * The three waves of slam_triple: in (now), out, in, each with its own zone filling up to it. The waves after the
     * first are nested later() calls: they belong to this attack, so a stagger stops the rest of them.
     */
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

    /** One blizzard spike under a creature: its zone fills for BLIZZARD_SPIKE ticks, then the spike. */
    private void blizzardSpike(LivingEntity e) {
        Vec3 at = ground(e.getX() + random.nextGaussian() * 1.2, e.getZ() + random.nextGaussian() * 1.2, e.getY());
        Telegraph zone = Telegraph.circle(at, 1.6);
        telegraph(zone, stageColor(), BLIZZARD_SPIKE);
        later(BLIZZARD_SPIKE, () -> {
            Fx.spike(sl(), at, BLUE_ICE, 1.0f, 3.2f, 10, 3, 30, false);
            for (LivingEntity hit : enemiesIn(zone)) {
                strikeHazard(hit, 10);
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

    /**
     * How far the grasp skates toward a target {@code distance} away: up to {@link #GRASP_STOP} short of it, at most
     * {@link #GRASP_SLIDE}, and never past {@link CelestialBoss#HOME_LEASH} (less a margin) from home, where the
     * anti-cheese would pull it back.
     */
    private double graspSlide(double distance) {
        double slide = Mth.clamp(distance - GRASP_STOP, 0, GRASP_SLIDE);
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4;
        while (slide > 0) {
            Vec3 to = position().add(aimDir.scale(slide));
            if (Math.hypot(to.x - home.x, to.z - home.z) <= max) break;
            slide = Math.max(0, slide - 0.5);
        }
        return slide;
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

    /**
     * Where a point of the model ({@code px}, model pixels as {@link #GRASP_GRIP}) is in the world now: turned with the
     * body ({@code yBodyRot}, which the client draws with: {@link CelestialBoss#tickHeadTurn} keeps it on the head while
     * attacking) and grown with the stage ({@link #stageSize}). The model's own pose is the clip's business.
     */
    public Vec3 modelPoint(Vec3 px) {
        double s = stageSize() / 16.0;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);      // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);     // the titan's right
        double forward = -px.z * s, right = -px.x * s;     // Bedrock: -z is the front, -x the model's right
        return position().add(fx * forward + rx * right, px.y * s, fz * forward + rz * right);
    }

    /** Where the grasp's victim stands while held: its {@link #GRASP_HELD_AT} share in the hand ({@link #GRASP_GRIP}). */
    public Vec3 graspPin(LivingEntity victim) {
        return modelPoint(GRASP_GRIP).subtract(0, victim.getBbHeight() * GRASP_HELD_AT, 0);
    }

    /** Holds the grasp's victim in the titan's hand, off the ground and frozen; lets go of one gone or out of reach. */
    private void pin(LivingEntity victim) {
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level() || !isEnemy(victim)) {
            held = null;
            return;
        }
        Vec3 at = graspPin(victim);
        if (level().noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(at))) {
            victim.teleportTo(at.x, at.y, at.z);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /**
     * The end of the hold: the victim flies about {@link #GRASP_THROW} blocks along {@code dir} (flat, unit), shorter
     * where that would land it in the void, lava or fire ({@link SafePush#of}).
     */
    private void throwVictim(LivingEntity victim, Vec3 dir) {
        held = null;
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level() || !isEnemy(victim)) return;
        victim.resetFallDistance();
        victim.setDeltaMovement(SafePush.of(victim, new Vec3(dir.x * THROW_SPEED, THROW_LIFT, dir.z * THROW_SPEED)));
        victim.hasImpulse = true;
        victim.hurtMarked = true; // a player's client gets the throw
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
    }

    /** The grasp's victim right now (held in its grip), or null: a GameTest hook. */
    public LivingEntity graspHeld() {
        return held;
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
     * Then, with checks left, new circles where they stand now and the next check {@link #ZERO_STEP} ticks later (a
     * nested later(), so a cut ultimate checks no more).
     */
    private void freezeCheck(int left) {
        asUltimate(() -> {
            for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS + 4)) {
                Telegraph z = stillZones.get(e.getUUID());
                if (z == null) continue;
                if (z.contains(e.position())) {
                    e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 160, e.getTicksFrozen() + 120));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3), this);
                    strikeHazard(e, 7);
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

    // ------------------------------------------------------------------ frost and shatter

    /**
     * Whether any frost stands: glacier walls (found through the saved arena record, also after a reload), stage-3
     * spikes or frost lines (in memory). What shatter needs.
     */
    public boolean hasFrost() {
        return artifacts().any(FROST);
    }

    /**
     * Shatter's hit, for the frost still standing at the impact: every enemy within reach of it, once; then all of it
     * bursts (walls end as if they melted, spikes break, frost lines go).
     */
    private void shatter() {
        Set<UUID> hit = new HashSet<>();
        for (Telegraph zone : artifacts().zones(FROST, SHATTER_REACH)) {
            for (LivingEntity e : enemiesIn(zone)) {
                if (!hit.add(e.getUUID())) continue;
                strikeHazard(e, 12);
                chill(e, 60, 1);
            }
        }
        artifacts().burst(FROST);
        playSound(SoundEvents.GLASS_BREAK, 3f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.5f, 1.2f);
    }

    // ------------------------------------------------------------------ glacier walls

    /** One glacier wall, planned as its windup starts: its line, its zone and the block columns along it (bottom block). */
    private record WallPlan(Vec3 from, Vec3 to, Telegraph zone, List<BlockPos> columns) {}

    /**
     * Three walls 120 degrees apart from the titan, turned so the target stands between two of them, not on one. Thick
     * columns: a diagonal wall has no corner gaps.
     */
    private void planWalls(LivingEntity target) {
        wallPlans.clear();
        Vec3 c = position();
        Vec3 toTarget = flatDirTo(target);
        for (int k = 0; k < 3; k++) {
            Vec3 dir = toTarget.yRot((60 + 120 * k) * Mth.DEG_TO_RAD);
            Vec3 from = floor(c.add(dir.scale(WALL_FROM))), to = floor(c.add(dir.scale(WALL_TO)));
            wallPlans.add(new WallPlan(from, to, Telegraph.line(from, to, 0.6), LineWall.columns(this, from, to, true)));
        }
    }

    /**
     * The walls rise, a row every 2 ticks from the impact: timed arena edits tagged {@link #FROST}, saved, which end by
     * themselves after {@link #WALL_TICKS} (also with the titan unloaded or after a restart) and give back what was
     * under them, frozen ground too. A wall the arena refuses outright becomes a frost line instead: a hazard that hurts
     * and slows, frost too.
     */
    private void raiseWalls() {
        ArenaEdits.Group frost = arena().group(FROST, level().getGameTime() + WALL_TICKS);
        for (WallPlan w : wallPlans) {
            LineWall wall = LineWall.raise(this, w.columns(), WALL_HEIGHT, r -> r == WALL_HEIGHT - 1 ? BLUE_ICE : PACKED_ICE, WALL_ROW_DELAY, frost);
            if (wall.refused()) frostLine(w);
        }
        playSound(SoundEvents.GLASS_PLACE, 2.5f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.6f);
    }

    /** The stand-in for a refused glacier wall: a frost line for {@link #WALL_FALLBACK_TICKS} that hurts (2) and slows. */
    private void frostLine(WallPlan w) {
        Hazard line = Hazard.start(this, Telegraph.line(w.from(), w.to(), 0.75), WALL_FALLBACK_TICKS, 20, e -> {
            strikeHazard(e, 2);
            chill(e, 30, 1);
        });
        artifacts().hazard(FROST, line, SHATTER_REACH);
    }

    // ------------------------------------------------------------------ the frozen ground (stage changes)

    /**
     * A stage change, in its TRANSITION scene: no damage and no push (the scene's shockwave is the only one). The ground
     * around the titan freezes outward to {@link #FREEZE_RADIUS} blocks, finishing within the scene: natural soil and
     * snow get a snow layer on top, bare rock and sand turn to packed ice, all through arena edits restored after the
     * fight. A ring of small spikes rises where the frost stops, well away from the titan, so its silhouette stays free
     * during the stage card. If the arena refuses the freeze (as a whole), a frost field slows players for a while.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        int radius = FREEZE_RADIUS[Math.min(phase, FREEZE_RADIUS.length - 1)];
        if (radius > 0) {
            Vec3 centre = floor(position());
            int step = SpreadingRings.step(radius, sceneTicksLeft(), FREEZE_STEP);
            SpreadingRings.spread(this, BlockPos.containing(getX(), getY(), getZ()), radius, step, FREEZE_MIN_SHARE, this::freezeColumn,
                    // No arena edits: a frost field that slows (no damage: the frozen ground it stands for does not hurt).
                    () -> Hazard.start(this, Telegraph.circle(centre, radius), FREEZE_FALLBACK_TICKS, 20, e -> chill(e, 30, 0)),
                    () -> spikeRing(centre, radius + 1.5, 12 + radius, 50, false));
        }
        Vec3 c = position();
        s.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 2, c.z, 40, 3, 2, 3, 0.15);
    }

    /**
     * Freezes the top of one column if it is natural ground ({@link ArenaEdits#NATURAL_GROUND}) open to the sky: soil and
     * snow get a snow layer on top (where one can lie), rock, sand and the rest turn to packed ice. Grass and snow
     * layers on top are looked through; anything else on it (a flower, a build, water) leaves the column as it is.
     */
    private SpreadingRings.Result freezeColumn(int x, int z, int fromY) {
        Level level = level();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, fromY + 3, z);
        for (int i = 0; i < 10; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty())) continue;
            if (!s.is(ArenaEdits.NATURAL_GROUND)) return SpreadingRings.Result.NOTHING;
            BlockPos top = p.immutable(), up = top.above();
            BlockState above = level.getBlockState(up);
            if (above.is(Blocks.SNOW) || !above.getFluidState().isEmpty()) return SpreadingRings.Result.NOTHING; // snowy already, or under water
            boolean done;
            if (s.is(BlockTags.DIRT) || s.is(Blocks.SNOW_BLOCK)) {
                if (!SNOW.canSurvive(level, up)) return SpreadingRings.Result.NOTHING;
                done = arena().set(up, SNOW);
            } else {
                done = arena().set(top, PACKED_ICE);
            }
            return done ? SpreadingRings.Result.CHANGED : SpreadingRings.Result.REFUSED;
        }
        return SpreadingRings.Result.NOTHING;
    }

    // ------------------------------------------------------------------ animations and the intro

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * Ticks of the "intro" clip (tools/art/titans/frost_titan_anims.py reads them from the timings export): the two
     * strains inside the shell, where the shell cracks, and where the titan bursts out of it.
     */
    public static final int INTRO_STRAIN_1 = 7, INTRO_STRAIN_2 = 11, INTRO_BURST = 15;

    /** Intro tick on which the shell bursts: the clip's {@link #INTRO_BURST}, shown {@link #clipLag()} ticks behind the scene. */
    public int shellBurst() {
        return sceneTickOf(BossScene.INTRO, INTRO_BURST);
    }
    /** Ticks the shell's pieces take to fly apart and melt away after the burst. */
    public static final int SHELL_FLIGHT = 14;
    /** Pieces of the shell: slabs standing round it, plates over its top. */
    public static final int SHELL_SLABS = 9, SHELL_CAPS = 3;
    /** Radius of the shell (blocks), and how far its centre sits in front of the titan's (it crouches forward in it). */
    private static final double SHELL_RADIUS = 1.55, SHELL_FORWARD = 0.4;

    /** The intro shell's pieces while they stand or fly (server): discarded with the titan. */
    private List<ShellPiece> shell = List.of();

    /** One piece of the shell: its display, the way it flies, its shape. */
    private record ShellPiece(Display.BlockDisplay display, Vec3 out, Vector3f offset, Quaternionf rot, Vector3f size, boolean cap) {}

    /**
     * The intro: the titan wakes curled up inside a shell of ice (Fx displays round it), which cracks as it strains and
     * bursts on {@link #shellBurst()}, in step with the animation ({@link #sceneTickOf}): the pieces fly outward, turned away from the side it
     * faces (the players, and the title card under it), tumble, fall and melt away within {@link #SHELL_FLIGHT} ticks.
     * The veterans' short intro gets the same shell, which bursts well before it ends. A titan removed mid-intro takes
     * its pieces with it ({@link #remove}); every piece also has its own lifetime, and Fx displays never survive a reload.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        List<ShellPiece> pieces = buildShell(s);
        shell = pieces;
        playSound(SoundEvents.GLASS_PLACE, 2f, 0.5f);
        // laterUnlessRemoved, not laterUnlessDead: a titan killed mid-intro still bursts out of its shell. Gone
        // (discarded), it took the pieces with it (remove).
        int burst = shellBurst();
        laterUnlessRemoved(sceneTickOf(BossScene.INTRO, INTRO_STRAIN_1), () -> crackShell(pieces, 1));
        laterUnlessRemoved(sceneTickOf(BossScene.INTRO, INTRO_STRAIN_2), () -> crackShell(pieces, -1));
        laterUnlessRemoved(burst, () -> burstShell(s, pieces));
        laterUnlessRemoved(burst + SHELL_FLIGHT + 2, () -> {
            if (shell == pieces) shell = List.of();
        });
    }

    private List<ShellPiece> buildShell(ServerLevel s) {
        List<ShellPiece> out = new ArrayList<>();
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        Vec3 c = position().add(front.scale(SHELL_FORWARD));
        int life = shellBurst() + SHELL_FLIGHT + 2;
        for (int k = 0; k < SHELL_SLABS + SHELL_CAPS; k++) {
            boolean cap = k >= SHELL_SLABS;
            double a = cap ? Math.PI * 2 * (k - SHELL_SLABS) / SHELL_CAPS + 0.5 : Math.PI * 2 * k / SHELL_SLABS + random.nextDouble() * 0.3;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            float yaw = (float) Math.atan2(dir.x, dir.z);
            Quaternionf rot;
            Vector3f size, offset;
            if (cap) { // plates leaning out over its top: a dome
                size = new Vector3f(1.5f + random.nextFloat() * 0.3f, 0.45f, 1.4f);
                rot = new Quaternionf().rotateY(yaw).rotateX(0.35f + random.nextFloat() * 0.15f);
                offset = new Vector3f((float) dir.x * 0.55f, 2.55f + random.nextFloat() * 0.25f, (float) dir.z * 0.55f);
            } else { // slabs standing round it, their tops leaning in
                float r = (float) (SHELL_RADIUS + random.nextDouble() * 0.15);
                size = new Vector3f(1.25f + random.nextFloat() * 0.35f, 2.4f + random.nextFloat() * 0.7f, 0.42f);
                rot = new Quaternionf().rotateY(yaw).rotateX(-(0.2f + random.nextFloat() * 0.12f));
                offset = new Vector3f((float) dir.x * r, 0, (float) dir.z * r);
            }
            BlockState state = k % 3 == 0 ? BLUE_ICE : k % 3 == 1 ? PACKED_ICE : Blocks.ICE.defaultBlockState();
            Display.BlockDisplay d = Fx.block(s, c, state, shellShape(offset, rot, size), life);
            out.add(new ShellPiece(d, dir, offset, rot, size, cap));
        }
        return out;
    }

    /** A shell piece's shape: the block scaled to {@code size}, centred on its base, turned, moved to {@code offset}. */
    private static Transformation shellShape(Vector3f offset, Quaternionf rot, Vector3f size) {
        Vector3f t = new Vector3f(-size.x / 2f, 0, -size.z / 2f).rotate(rot).add(offset);
        return new Transformation(t, rot, size, new Quaternionf());
    }

    /** A crack as the titan strains inside: every piece jolts a little ({@code sign}: which way). */
    private void crackShell(List<ShellPiece> shell, int sign) {
        for (ShellPiece p : shell) {
            Quaternionf r = new Quaternionf(p.rot()).rotateZ(sign * 0.05f * (random.nextFloat() + 0.5f));
            Vector3f o = new Vector3f(p.offset()).add((float) p.out().x * 0.06f, 0, (float) p.out().z * 0.06f);
            Fx.reshape(p.display(), shellShape(o, r, p.size()), 2);
        }
        playSound(SoundEvents.GLASS_HIT, 2f, 0.5f);
        Vec3 c = position();
        sl().sendParticles(ICE_BITS, c.x, c.y + 1.5, c.z, 6, 1.0, 1.0, 1.0, 0.05);
    }

    /**
     * The burst: each piece flies out and up, tumbling, then falls and shrinks away. Pieces on the side the titan faces
     * fly out sideways and a little back instead, so nothing flies at the players watching or across the title card
     * under the titan.
     */
    private void burstShell(ServerLevel s, List<ShellPiece> shell) {
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        Vec3 side = new Vec3(-front.z, 0, front.x);
        for (ShellPiece p : shell) {
            Vec3 dir = p.out();
            if (dir.dot(front) > 0) { // out to the nearer side and a little back instead: clear of the card below it
                double toSide = dir.dot(side) >= 0 ? 1 : -1;
                dir = side.scale(toSide).add(front.scale(-0.35)).normalize();
            }
            float fly = p.cap() ? 1.6f + random.nextFloat() * 0.8f : 2.2f + random.nextFloat() * 1.0f;
            float up = p.cap() ? 1.8f + random.nextFloat() * 0.6f : 1.1f + random.nextFloat() * 0.6f;
            Vector3f mid = new Vector3f(p.offset()).add((float) dir.x * fly, up, (float) dir.z * fly);
            Quaternionf spin = new Quaternionf(p.rot()).rotateX(0.9f + random.nextFloat() * 0.6f).rotateZ((random.nextFloat() - 0.5f) * 0.8f);
            Fx.reshape(p.display(), shellShape(mid, spin, new Vector3f(p.size()).mul(0.85f)), 6);
            Display.BlockDisplay d = p.display();
            Vector3f end = new Vector3f(mid).add((float) dir.x * 0.9f, 0, (float) dir.z * 0.9f);
            end.y = 0;
            Quaternionf land = new Quaternionf(spin).rotateX(0.7f);
            Vector3f gone = new Vector3f(p.size()).mul(0.05f);
            laterUnlessDead(6, () -> Fx.reshape(d, shellShape(end, land, gone), SHELL_FLIGHT - 7));
        }
        Vec3 c = position();
        s.sendParticles(ICE_BITS, c.x, c.y + 1.5, c.z, 30, 1.4, 1.2, 1.4, 0.25);
        s.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 1.5, c.z, 16, 1.5, 1.2, 1.5, 0.12);
        playSound(SoundEvents.GLASS_BREAK, 3f, 0.45f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.3f);
    }

    /** The intro shell goes with the titan (discarded or killed mid-intro); an unloaded one's pieces unload with it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            for (ShellPiece p : shell) p.display().discard();
            shell = List.of();
        }
        super.remove(reason);
    }

    /**
     * Ticks of the "death" clip (frost_titan_anims.py reads them from the timings export): where pieces of its armour
     * crack off (the clip's spasms peak 2 ticks after these) and where it shatters (gone 16 ticks later).
     */
    public static final List<Integer> DEATH_CRACKS = List.of(34, 44, 52, 58, 64);
    public static final int DEATH_SHATTER = 96;
    /** Where each piece comes off on the kneeling titan (model pixels): right shoulder, left shoulder, head, chest, arm. */
    private static final List<Vec3> DEATH_CRACK_AT = List.of(new Vec3(-22, 34, -6), new Vec3(22, 34, -6), new Vec3(0, 40, -16),
            new Vec3(0, 28, -14), new Vec3(-20, 22, -12));
    private static final BlockParticleOption PACKED_BITS = new BlockParticleOption(ParticleTypes.BLOCK, PACKED_ICE);

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body): a puff of snow as the blow
     * rocks it, a crack of ice at each spasm where a piece of armour breaks loose (the shoulders, the head, the chest, in
     * turn, just outside the body), and at the shatter a burst of ice shards flying out from where it lay. Each fires on
     * the tick the clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // The beats' scene ticks, worked out once as the death begins (also for a titan loaded mid-death): the scene's
        // speed is fixed for the whole scene, so they never change, and no tick asks sceneTickOf again.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        Vec3 c = position();
        if (deathTime == beats.blow()) sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 2.6, c.z, 10, 0.9, 0.6, 0.9, 0.04);
        for (int k = 0; k < beats.cracks().length; k++) {
            if (deathTime != beats.cracks()[k]) continue;
            Vec3 p = modelPoint(DEATH_CRACK_AT.get(k));
            sl.sendParticles(PACKED_BITS, p.x, p.y, p.z, 14, 0.25, 0.25, 0.25, 0.15);
            sl.sendParticles(ICE_BITS, p.x, p.y, p.z, 6, 0.2, 0.2, 0.2, 0.2);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 4, 0.2, 0.2, 0.2, 0.05);
            playSound(SoundEvents.GLASS_BREAK, 1.2f, 0.7f + 0.1f * k);
        }
        if (deathTime == beats.shatter()) {
            Vec3 mid = c.add(0, 1.0, 0);
            for (int k = 0; k < 10; k++) {
                double a = Math.PI * 2 * k / 10 + random.nextDouble() * 0.4;
                Vec3 out = new Vec3(Math.cos(a), 0.35 + random.nextDouble() * 0.5, Math.sin(a)).normalize();
                Fx.fly(sl, mid, mid.add(out.scale(3.5 + random.nextDouble() * 1.5)).subtract(0, 1.2, 0), k % 2 == 0 ? BLUE_ICE : PACKED_ICE,
                        0.3f, 0.7f, 8);
            }
            sl.sendParticles(PACKED_BITS, mid.x, mid.y, mid.z, 50, 1.0, 0.6, 1.0, 0.25);
            sl.sendParticles(ICE_BITS, mid.x, mid.y, mid.z, 30, 1.0, 0.6, 1.0, 0.3);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, mid.x, mid.y + 0.5, mid.z, 24, 1.4, 0.8, 1.4, 0.1);
            playSound(SoundEvents.GLASS_BREAK, 3f, 0.4f);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.5f);
        }
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow (clip tick 2), each crack (2 after
     * its {@link #DEATH_CRACKS} tick, where the spasm peaks) and the shatter ({@link #deathShatterTick()}). Lanes: work your
     * death's beats out like this, once, in your own {@code deathFx}.
     */
    private record DeathBeats(int blow, int[] cracks, int shatter) {
        static DeathBeats of(FrostTitan t) {
            int[] cracks = new int[DEATH_CRACKS.size()];
            for (int k = 0; k < cracks.length; k++) cracks[k] = t.sceneTickOf(BossScene.DEATH, DEATH_CRACKS.get(k) + 2);
            return new DeathBeats(t.sceneTickOf(BossScene.DEATH, 2), cracks, t.deathShatterTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** Rows of a glacier wall rise this many ticks apart. */
    private static final int WALL_ROW_DELAY = 2;

    /**
     * The timings the clips are made to beyond each attack's windows (frost_titan_anims.py reads them): the grasp's hand,
     * the impacts, the throw and the checks inside an attack, and the moments of the intro and death clips that the
     * server times its effects to ({@link #onIntro}, {@link #deathFx}).
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        x.point("grasp_grip", GRASP_GRIP);
        int tripleAt = attack("slam_triple").impactTick();
        x.beat("attack.slam_triple", "impacts", tripleAt, tripleAt + TRIPLE_GAP, tripleAt + 2 * TRIPLE_GAP);
        int spikesAt = attack("ice_spikes").impactTick();
        x.beat("attack.ice_spikes", "wave_end", spikesAt + SPIKE_STEP * (SPIKE_SEGMENTS - 1));
        BossAttack breath = attack("frost_breath");
        x.beat("attack.frost_breath", "breath_end", breath.impactTick() + breath.activeTicks() - 1);
        x.beat("attack.frozen_grasp", "grab", GRASP_WINDUP);
        x.beat("attack.frozen_grasp", "throw", GRASP_WINDUP + GRASP_HOLD);
        int volleyAt = attack("icicle_volley").impactTick();
        x.beat("attack.icicle_volley", "arrive", volleyAt + VOLLEY_FLIGHT);
        BossAttack storm = attack("blizzard");
        x.beat("attack.blizzard", "storm_end", storm.impactTick() + storm.activeTicks() - 1);
        int wallAt = attack("glacier_wall").impactTick();
        int[] rows = new int[WALL_HEIGHT];
        for (int r = 0; r < WALL_HEIGHT; r++) rows[r] = wallAt + r * WALL_ROW_DELAY;
        x.beat("attack.glacier_wall", "rows", rows);
        int avalancheAt = attack("avalanche").impactTick();
        x.beat("attack.avalanche", "fall_start", avalancheAt - AVALANCHE_FALL);
        int zeroAt = attack("absolute_zero").impactTick();
        int[] checks = new int[ZERO_CHECKS];
        for (int k = 0; k < ZERO_CHECKS; k++) checks[k] = zeroAt + k * ZERO_STEP;
        x.beat("attack.absolute_zero", "checks", checks);
        x.beat("intro", "strains", INTRO_STRAIN_1, INTRO_STRAIN_2);
        x.beat("intro", "burst", INTRO_BURST);
        x.beat("death", "cracks", DEATH_CRACKS.stream().mapToInt(Integer::intValue).toArray());
        x.beat("death", "shatter", DEATH_SHATTER);
    }

    /** The DEATH scene tick of the shatter's burst (the clip's {@link #DEATH_SHATTER} + 1), in either mode. */
    public int deathShatterTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_SHATTER + 1);
    }

    // ------------------------------------------------------------------ AI rules

    /** A target hiding behind cover: the titan smashes through it (restored after the fight), or teleports if it cannot. */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        return breakCover(target);
    }
}
