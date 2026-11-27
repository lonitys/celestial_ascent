package com.celestialascent.empire;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.LineWall;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sentinel Construct (300 HP), the war machine guarding each Imperial Pylon, on the 2.0 framework.
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: laser (a tracking beam), stomp, sweep_laser (an ankle-high beam turning through 180 degrees: jump it or
 *       take cover), mortar_salvo (six shells, each with its warning circle), tracking_laser (anti-air: a beam that
 *       locks on to a flier and grounds it);</li>
 *   <li>stage 2 adds charge (the gap closer) and shield_drones (two Shield Drones that make it immune until they are
 *       destroyed); the combo siege_protocol chains charge, stomp and sweep_laser;</li>
 *   <li>stage 3 adds overload (the ultimate: the low beam all the way round) and self_repair (it channels 4 s to heal
 *       10 %; 15 % of its health in damage meanwhile breaks it off and staggers it).</li>
 * </ul>
 * Its arena: as stage 2 begins four energy pylons rise around it (purpur pillars under an end rod, saved arena edits
 * tagged {@link #PYLONS}, restored after the fight); every {@link #ZAP_EVERY} ticks each pylon whose end rod still
 * stands zaps whoever stands near it, after a warning circle. Stage 3 raises the pylons whose end rods were broken again.
 * A pylon the arena refuses (arena changes off, mob griefing, claims) stands in as a marked spot that zaps the same way.
 * A hidden target's cover is burnt open by the laser (an arena edit), or the Construct teleports.
 *
 * <p>Its legs hang from "body": the flinch tilts the torso. Every effect spares its own drones (the framework's
 * {@code enemiesIn}). Until its 2.0 clips exist (stage b), new attacks borrow its 1.x clips ({@code .animation(...)}).
 */
public class SentinelConstruct extends CelestialBoss {
    // ---- arena: energy pylons ----
    /** The arena-edit tag of the pylons. */
    public static final String PYLONS = "pylons";
    /** Pylons that rise as stage 2 begins, how far from the Construct, and how many blocks each stands. */
    public static final int PYLON_COUNT = 4;
    public static final double PYLON_RADIUS = 9;
    public static final int PYLON_HEIGHT = 4;
    /** Ticks between the rows of a rising pylon. */
    public static final int PYLON_ROW_DELAY = 3;
    /** Every this many ticks each pylon zaps; its warning circle fills for {@link #ZAP_WARN} ticks before. */
    public static final int ZAP_EVERY = 80, ZAP_WARN = 20;
    /** Radius of a pylon's zap around its foot, and its damage. */
    public static final double ZAP_RADIUS = 3.5;
    public static final float ZAP_DAMAGE = 4;
    private static final BlockState PILLAR = Blocks.PURPUR_PILLAR.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
    private static final BlockState ROD = Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP);

    // ---- beams ----
    /**
     * The laser's reach (blocks), how far it turns toward its target per tick while it fires, and its damage: a hit every
     * {@link #LASER_EVERY} ticks of its ACTIVE window, from the first on. 11 ticks apart, each hit outlasts the 10 ticks
     * of damage immunity a hit gives, so every one lands: {@link #LASER_HITS} hits.
     */
    public static final double LASER_REACH = 24;
    public static final float LASER_TURN = 2.5f, LASER_DAMAGE = 5;
    public static final int LASER_EVERY = 11, LASER_HITS = 3;
    /** Height of the low sweeping beams above the Construct's feet (sweep_laser, overload): jump it. */
    public static final double BEAM_HEIGHT = 0.7;
    /** Half the thickness of a low beam: a creature whose feet are higher than its top is missed. */
    public static final double BEAM_HALF = 0.15;
    /** sweep_laser: its reach, its arc (degrees) and its damage. */
    public static final double SWEEP_REACH = 13;
    public static final float SWEEP_ARC = 180, SWEEP_DAMAGE = 10;
    /** overload: its reach, the degrees its beam turns per tick (a full turn over its ACTIVE ticks) and its damage. */
    public static final double OVERLOAD_REACH = 12;
    public static final float OVERLOAD_DAMAGE = 9;
    /** tracking_laser: its reach (height included) and its damage. */
    public static final double TRACK_RANGE = 40;
    public static final float TRACK_DAMAGE = 9;

    // ---- mortar ----
    /**
     * mortar_salvo: shells, ticks between two launches, a shell's flight, its circle's radius, how far shells scatter. A
     * spread salvo: it covers ground, and one creature is caught by at most {@link #SHELL_HITS_MAX} shells of a salvo, at
     * least {@link #SHELL_HIT_GAP} ticks apart (past the damage immunity of the first, so both land in full).
     */
    public static final int SHELLS = 6, SHELL_GAP = 4, SHELL_FLIGHT = 20, SHELL_HITS_MAX = 2, SHELL_HIT_GAP = 11;
    public static final double SHELL_RADIUS = 2.5, SHELL_SCATTER = 3.5;
    public static final float SHELL_DAMAGE = 10;
    /** The last ticks of a shell's flight, in which it is seen falling onto its circle. */
    private static final int SHELL_FALL = 10;

    // ---- charge ----
    /** charge: blocks per tick of the dash, its longest dash, how far past the target it runs, its damage. */
    public static final double CHARGE_STEP = 1.4, CHARGE_MAX = 19, CHARGE_PAST = 1.5;
    public static final float CHARGE_DAMAGE = 12;

    // ---- shield and repair ----
    /** Drones shield_drones calls, and the most ticks the shield lasts even if they live (a drone stuck out of reach). */
    public static final int SHIELD_DRONES = 2, SHIELD_MAX = 600;
    /** self_repair heals this share of max health over its ACTIVE ticks; this share in damage meanwhile breaks it. */
    public static final float REPAIR_SHARE = 0.10f, REPAIR_BREAK = 0.15f;

    // ---- windows that later() and the timings share ----
    private static final int LASER_WINDUP = 12, LASER_ACTIVE = LASER_EVERY * (LASER_HITS - 1) + 1, SWEEP_WINDUP = 16, SWEEP_ACTIVE = 20, MORTAR_WINDUP = 14;
    private static final int OVERLOAD_WINDUP = 20, OVERLOAD_ACTIVE = 60, REPAIR_WINDUP = 10, REPAIR_ACTIVE = 80;
    private static final int CHARGE_WINDUP = 10, CHARGE_ACTIVE = 14, TRACK_WINDUP = 12, TRACK_ACTIVE = 6;

    private static final BlockState BEAM_CORE = Blocks.MAGENTA_CONCRETE.defaultBlockState();
    private static final BlockState BEAM_GLOW = Blocks.PURPLE_STAINED_GLASS.defaultBlockState();
    private static final BlockState SHELL = Blocks.CRYING_OBSIDIAN.defaultBlockState();

    public SentinelConstruct(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 150;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 300).add(Attributes.ATTACK_DAMAGE, 12)
                .add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.ARMOR, 16).add(Attributes.ARMOR_TOUGHNESS, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.2);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct"); }
    /** Its legs hang from "body": the flinch tilts the torso, so the feet stay planted. */
    @Override public List<String> flinchBones() { return List.of("torso", "head"); }
    @Override public double baseMaxHealth() { return 300; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.PURPLE; }
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.PORTAL; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Empire.SHIELD_DRONE.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    /** Where the running attack aims (flat, unit), its zone, and its beam's yaw and pitch (degrees). */
    private Vec3 aimDir;
    private Telegraph aimZone;
    private float beamYaw, beamPitch;
    /** The running attack's beam (one or two segments), discarded on every end path (onEnd) and with the Construct. */
    private final List<Beam> beams = new ArrayList<>();
    /** Who the running sweep, overload or charge has hit already (set in onStart; only its onTick reads it). */
    private final Set<UUID> struck = new HashSet<>();
    /** charge: where the dash ends. */
    private Vec3 chargeTo;
    /** tracking_laser: whether its strike has landed in this run. */
    private boolean trackStruck;
    /**
     * self_repair: its health as it began and what it has healed since, as shares of its max health (which changes when
     * players come or go: the shares do not).
     */
    private float repairStart, repairHealed;

    // ---- arena and shield state (saved) ----
    /** The pylons' feet, planned as stage 2 began; and of those, the ones the arena refused (marked spots instead). */
    private final List<BlockPos> pylonBases = new ArrayList<>();
    private final Set<BlockPos> markedPylons = new HashSet<>();
    /** Game time the shield fails by itself even if its drones live. */
    private long shieldUntil;
    /** Ticks counted toward the pylons' next zap (outside scenes). */
    private int pylonClock;
    /** The pylons' warning circles out now: a stage change takes them away (no zap lands in its scene). */
    private final List<WarningZone> zapWarnings = new ArrayList<>();
    private long lastDeflect;

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 2 on: it rams in, stamps, then sweeps the low beam over whoever it knocked down.
        combos.add(BossCombo.of("siege_protocol", "charge", "stomp", "sweep_laser").phase(1).weight(10).cooldown(400).range(5, 18));
    }

    private void registerStageOne() {
        // A beam from its eye that follows its target, slower than a running player: break line of sight or keep moving.
        attacks.add(BossAttack.of("laser").range(3, LASER_REACH).cooldown(70).weight(12)
                .windup(LASER_WINDUP).active(LASER_ACTIVE).recovery(12)
                .onStart((b, t, i) -> {
                    aimAt(chest(t), 360);
                    beams.add(Beam.of(sl(), eye(), beamEnd(eye(), LASER_REACH), 0.05f, b.currentAttack().duration() + 2));
                    playSound(SoundEvents.BEACON_POWER_SELECT, 1.5f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    boolean firing = b.currentWindow() == BossAttack.Window.ACTIVE;
                    aimAt(chest(t), firing ? LASER_TURN : 360); // the sight follows freely, the firing beam lags
                    holdFacing(position().add(flat(beamYaw)));
                    Vec3 eye = eye(), end = beamEnd(eye, LASER_REACH);
                    aimBeams(eye, end, firing ? 0.35f : 0.05f);
                    if (!firing) return;
                    int k = i - b.currentAttack().impactTick();
                    if (k % LASER_EVERY == 0) {
                        for (LivingEntity e : enemiesOnBeam(eye, end, 0.2)) strike(e, LASER_DAMAGE);
                        sl().sendParticles(ParticleTypes.WITCH, end.x, end.y, end.z, 3, 0.1, 0.1, 0.1, 0.02);
                    }
                    if (k % 8 == 0) playSound(SoundEvents.BEACON_AMBIENT, 1.5f, 1.8f);
                })
                .onEnd((b, t, i) -> dropBeams()));

        // It rears on one leg and stamps: a shockwave around it.
        attacks.add(BossAttack.of("stomp").range(0, 4.5).cooldown(60).weight(12)
                .windup(16).active(4).recovery(12)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), 4.5);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> {
                    Vec3 c = position();
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        hitTarget(e, 12);
                        pushAway(e, c, 1.3, 0.45);
                    }
                    Fx.ring(sl(), ParticleTypes.REVERSE_PORTAL, c.add(0, 0.2, 0), 4, 20, 0);
                    playSound(SoundEvents.IRON_GOLEM_ATTACK, 2f, 0.5f);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.8f);
                }));

        // An ankle-high beam turns through the half circle in front of it: jump it, or be behind cover.
        attacks.add(BossAttack.of("sweep_laser").range(0, SWEEP_REACH - 1).cooldown(140).weight(9)
                .windup(SWEEP_WINDUP).active(SWEEP_ACTIVE).recovery(14).animation("attack.laser")
                .onStart((b, t, i) -> {
                    hint("sweep_laser");
                    aimDir = flatDirTo(t);
                    beamYaw = Telegraph.yawOf(aimDir);
                    struck.clear();
                    aimZone = Telegraph.cone(floor(position()), aimDir, SWEEP_ARC / 2, SWEEP_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        holdFacing(position().add(aimDir));
                        return;
                    }
                    int k = i - b.currentAttack().impactTick();
                    float from = sweepYaw(k - 1), to = sweepYaw(k);
                    lowBeam(to, SWEEP_REACH, b.currentAttack().activeTicks() - k + 2);
                    lowBeamHits(aimZone, k == 0 ? to : from, to, SWEEP_REACH, SWEEP_DAMAGE, 0.6);
                    if (k % 5 == 0) playSound(SoundEvents.BEACON_AMBIENT, 2f, 2f);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.6f);
                })
                .onEnd((b, t, i) -> dropBeams()));

        // Six shells lobbed from its back, one every few ticks, at its target and around it: each lands on its circle.
        attacks.add(BossAttack.of("mortar_salvo").range(5, 24).cooldown(160).weight(9)
                .windup(MORTAR_WINDUP).active(SHELL_GAP * (SHELLS - 1) + SHELL_FLIGHT + 1).recovery(12).animation("attack.stomp")
                .onStart((b, t, i) -> {
                    hint("mortar_salvo");
                    playSound(SoundEvents.PISTON_EXTEND, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> salvo(t)));

        // Anti-air: the eye locks on to a flier (its sight follows), then the beam strikes and pulls it down.
        attacks.add(BossAttack.of("tracking_laser").antiAir().range(0, TRACK_RANGE).cooldown(120).weight(10)
                .windup(TRACK_WINDUP).active(TRACK_ACTIVE).recovery(12).animation("attack.laser")
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    trackStruck = false;
                    aimAt(chest(t), 360);
                    beams.add(Beam.of(sl(), eye(), beamEnd(eye(), TRACK_RANGE), 0.05f, b.currentAttack().duration() + 2));
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2.5f, 1.9f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.tracking_laser").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    aimAt(chest(t), 360);
                    holdFacing(position().add(flat(beamYaw)));
                    Vec3 eye = eye();
                    boolean firing = b.currentWindow() == BossAttack.Window.ACTIVE;
                    aimBeams(eye, beamEnd(eye, TRACK_RANGE), firing ? 0.4f : 0.05f);
                    // It strikes on the first ACTIVE tick that finds the flier in reach and in sight (it may duck behind
                    // something for the impact tick, not for all of them), once. The grounding is the move's point: it
                    // holds even when the flier's damage immunity swallows the damage.
                    if (!firing || trackStruck || !t.isAlive() || !isEnemy(t) || distanceTo(t) > TRACK_RANGE || !hasLineOfSight(t)) return;
                    trackStruck = true;
                    strike(t, TRACK_DAMAGE);
                    BossAi.groundTarget(this, t);
                })
                .onImpact((b, t, i) -> playSound(SoundEvents.BEACON_ACTIVATE, 2.5f, 2f))
                .onEnd((b, t, i) -> dropBeams()));
    }

    private void registerStageTwo() {
        // Gap closer: it lowers its shoulder and rams along the line it showed, through whoever stands on it.
        attacks.add(BossAttack.of("charge").gapCloser().phase(1).range(5, 22).cooldown(80).weight(10)
                .windup(CHARGE_WINDUP).active(CHARGE_ACTIVE).recovery(14)
                .when((b, t) -> isEnemy(t))
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    double len = chargeLength(horizontalDistance(t) + CHARGE_PAST);
                    chargeTo = position().add(aimDir.scale(len));
                    struck.clear();
                    Vec3 from = floor(position());
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(len + 1)), getBbWidth() / 2 + 0.6);
                    telegraph(aimZone);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    holdFacing(position().add(aimDir));
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    Vec3 left = chargeTo.subtract(position());
                    double go = Math.min(CHARGE_STEP, Math.sqrt(left.x * left.x + left.z * left.z));
                    if (go > 1e-3) move(MoverType.SELF, aimDir.scale(go));
                    for (LivingEntity e : enemiesIn(getBoundingBox().inflate(0.6, 0.2, 0.6))) {
                        // Only on the line it showed (sliding along a wall can carry it off), each enemy once it lands.
                        if (struck.contains(e.getUUID()) || !aimZone.contains(e.position())) continue;
                        if (!strike(e, CHARGE_DAMAGE)) continue;
                        struck.add(e.getUUID());
                        Vec3 side = e.position().subtract(position());
                        Vec3 push = new Vec3(side.x, 0, side.z).normalize().add(aimDir).normalize();
                        e.push(push.x * 1.4, 0.5, push.z * 1.4);
                        e.hurtMarked = true;
                        playSound(SoundEvents.IRON_GOLEM_DAMAGE, 1.5f, 0.6f);
                    }
                })
                .onImpact((b, t, i) -> playSound(SoundEvents.RAVAGER_STEP, 2f, 0.6f))
                // Plants its feet: no momentum into the recovery, however it ends.
                .onEnd((b, t, i) -> setDeltaMovement(0, getDeltaMovement().y, 0)));

        // Two drones rise from its back and tether to it: while one lives it is immune.
        attacks.add(BossAttack.of("shield_drones").phase(1).range(0, 24).cooldown(700).weight(8)
                .windup(16).active(6).recovery(12).animation("attack.stomp")
                .when((b, t) -> minionsEnabled() && !minorBoss() && minionCount() < MAX_MINIONS && !shielded())
                .onStart((b, t, i) -> playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.8f))
                .onImpact((b, t, i) -> raiseShield()));
    }

    private void registerStageThree() {
        // Ultimate: it plants itself and sweeps the low beam once all the way round. Jump it (or be behind cover).
        attacks.add(BossAttack.of("overload").ultimate().phase(2).range(0, OVERLOAD_REACH).cooldown(320).weight(9)
                .windup(OVERLOAD_WINDUP).active(OVERLOAD_ACTIVE).recovery(16).animation("attack.laser")
                .onStart((b, t, i) -> {
                    hint("overload");
                    beamYaw = getYRot();
                    struck.clear();
                    aimZone = Telegraph.circle(floor(position()), OVERLOAD_REACH + 0.5);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        holdFacing(position().add(flat(beamYaw)));
                        if (i % 2 == 0) Fx.ring(sl(), ParticleTypes.WITCH, position().add(0, 0.4, 0), 1.5 + i * 0.08, 12, 0);
                        if (i % 5 == 0) playSound(SoundEvents.BEACON_POWER_SELECT, 1.5f, 1.5f + i * 0.02f);
                        return;
                    }
                    int k = i - b.currentAttack().impactTick();
                    float step = 360f / OVERLOAD_ACTIVE;
                    float from = beamYaw + step * (k - 1), to = beamYaw + step * k;
                    holdFacing(position().add(flat(to)));
                    lowBeam(to, OVERLOAD_REACH, b.currentAttack().activeTicks() - k + 2);
                    lowBeamHits(aimZone, k == 0 ? to : from, to, OVERLOAD_REACH, OVERLOAD_DAMAGE, 0.8);
                    if (k % 10 == 0) playSound(SoundEvents.BEACON_AMBIENT, 2f, 2f);
                })
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks()))
                .onEnd((b, t, i) -> dropBeams()));

        // It stands still and mends itself; enough damage meanwhile breaks the repair off and staggers it.
        attacks.add(BossAttack.of("self_repair").phase(2).range(0, 24).cooldown(600).weight(7)
                .windup(REPAIR_WINDUP).active(REPAIR_ACTIVE).recovery(14).animation("attack.stomp")
                // Never behind its shield: the repair must stay breakable (its counterplay).
                .when((b, t) -> getHealth() < getMaxHealth() * (1 - REPAIR_SHARE) && !shielded())
                .onStart((b, t, i) -> {
                    hint("self_repair");
                    repairStart = getHealth() / getMaxHealth();
                    repairHealed = 0;
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 0.7f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.ACTIVE) {
                        float before = getHealth();
                        heal(getMaxHealth() * REPAIR_SHARE / b.currentAttack().activeTicks());
                        repairHealed += (getHealth() - before) / getMaxHealth();
                        if (i % 5 == 0) {
                            Vec3 c = position().add(0, 2.0 * stageSize(), 0);
                            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 4, 0.7, 0.6, 0.7, 0.05);
                        }
                        if (i % 20 == 0) playSound(SoundEvents.BEACON_AMBIENT, 1.5f, 1.2f);
                    }
                    if (repairTaken() >= REPAIR_BREAK) breakRepair();
                }));
    }

    // ------------------------------------------------------------------ attack parts

    /** Where its beams leave it: the eye-lens, turned with the beam (model pixels: 41 up, 9.5 in front), grown with its stage. */
    private Vec3 eye() {
        double s = stageSize() / 16.0;
        return position().add(0, 41 * s, 0).add(flat(beamYaw).scale(9.5 * s));
    }

    /** Where a beam aims at a creature: its chest. */
    private static Vec3 chest(LivingEntity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    /** The horizontal unit direction of a yaw (degrees, as an entity's). */
    private static Vec3 flat(float yawDeg) {
        return Vec3.directionFromRotation(0, yawDeg);
    }

    /** The beam direction from its yaw and pitch. */
    private Vec3 beamDir() {
        return Vec3.directionFromRotation(beamPitch, beamYaw);
    }

    /** The flat direction toward a target (or where it faces, for one straight above or below). */
    private Vec3 flatDirTo(LivingEntity t) {
        Vec3 d = new Vec3(t.getX() - getX(), 0, t.getZ() - getZ());
        return d.lengthSqr() < 1e-6 ? flat(getYRot()) : d.normalize();
    }

    /** Turns the beam toward a point by at most {@code maxDeg} degrees in yaw and in pitch. */
    private void aimAt(Vec3 p, float maxDeg) {
        Vec3 d = p.subtract(eye());
        float yaw = Telegraph.yawOf(d);
        if (Float.isNaN(yaw)) yaw = beamYaw;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        beamYaw += Mth.clamp(Mth.wrapDegrees(yaw - beamYaw), -maxDeg, maxDeg);
        beamPitch += Mth.clamp(pitch - beamPitch, -maxDeg, maxDeg);
    }

    /** Where the beam from {@code from} along its direction stops: the first block, else its reach. */
    private Vec3 beamEnd(Vec3 from, double reach) {
        return clipBlocks(from, from.add(beamDir().scale(reach)));
    }

    /** The first block between two points (where a beam stops), else {@code to}. */
    private Vec3 clipBlocks(Vec3 from, Vec3 to) {
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
    }

    /** The enemies a beam from {@code from} to {@code to} touches ({@code radius}: half its thickness). */
    private List<LivingEntity> enemiesOnBeam(Vec3 from, Vec3 to, double radius) {
        List<LivingEntity> out = enemiesIn(new AABB(from, to).inflate(radius + 1));
        out.removeIf(e -> {
            AABB box = e.getBoundingBox().inflate(radius);
            return !box.contains(from) && box.clip(from, to).isEmpty();
        });
        return out;
    }

    /** Re-aims the running attack's single beam. */
    private void aimBeams(Vec3 from, Vec3 to, float width) {
        if (!beams.isEmpty()) beams.get(0).aim(from, to, width);
    }

    private void dropBeams() {
        for (Beam b : beams) b.discard();
        beams.clear();
    }

    /** The yaw of sweep_laser's beam on its k-th ACTIVE tick: from one end of its arc (k = 0) to the other. */
    private float sweepYaw(int k) {
        float t = Mth.clamp(k / (float) (SWEEP_ACTIVE - 1), 0, 1);
        return beamYaw - SWEEP_ARC / 2 + SWEEP_ARC * t;
    }

    /** Where a low beam turns: the Construct's centre at {@link #BEAM_HEIGHT}. */
    private Vec3 lowPivot() {
        return position().add(0, BEAM_HEIGHT, 0);
    }

    /**
     * Shows the low beam at {@code yaw}: from the eye down to ankle height in front of it, then along the ground to its
     * reach or the first block. Two segments, made on the first call of the running attack, re-aimed after.
     */
    private void lowBeam(float yaw, double reach, int life) {
        Vec3 dir = flat(yaw), pivot = lowPivot();
        Vec3 knee = pivot.add(dir.scale(2.2)), end = clipBlocks(pivot, pivot.add(dir.scale(reach)));
        if (end.distanceToSqr(pivot) < knee.distanceToSqr(pivot)) knee = end;
        Vec3 eye = position().add(0, 41 * stageSize() / 16.0, 0).add(dir.scale(9.5 * stageSize() / 16.0));
        if (beams.isEmpty()) {
            beams.add(Beam.of(sl(), eye, knee, 0.3f, life));
            beams.add(Beam.of(sl(), knee, end, 0.3f, life));
        } else {
            beams.get(0).aim(eye, knee, 0.3f);
            if (beams.size() > 1) beams.get(1).aim(knee, end, 0.3f);
        }
    }

    /**
     * A low beam's hits as it turns from {@code yawFrom} to {@code yawTo}: every enemy inside the zone the attack showed
     * ({@code zone}: what is shown is what hits) whose body is at the beam's height (one whose feet are above it jumped
     * it), in the slice it swept (widened by the creature's width), with no block between the beam's pivot and it
     * (cover), pushed along the sweep. Each is hit once per run ({@link #struck}), counted once the hit has landed: one
     * swallowed by its damage immunity (another hit just before) is tried again while the beam is still on it.
     */
    private void lowBeamHits(Telegraph zone, float yawFrom, float yawTo, double reach, float damage, double push) {
        Vec3 pivot = lowPivot();
        double y = pivot.y;
        for (LivingEntity e : enemiesIn(new AABB(pivot, pivot).inflate(reach + 1, 3, reach + 1))) {
            if (struck.contains(e.getUUID()) || !zone.contains(e.position())) continue;
            double dx = e.getX() - pivot.x, dz = e.getZ() - pivot.z, d = Math.sqrt(dx * dx + dz * dz);
            if (d > reach + e.getBbWidth() / 2) continue;
            AABB box = e.getBoundingBox();
            if (box.minY > y + BEAM_HALF || box.maxY < y - BEAM_HALF) continue; // over it (a jump) or under it
            float a = Telegraph.yawOf(new Vec3(dx, 0, dz));
            float margin = (float) Math.toDegrees(Math.atan2(e.getBbWidth() / 2 + BEAM_HALF, Math.max(d, 0.5)));
            if (!Float.isNaN(a) && !swept(a, yawFrom, yawTo, margin)) continue;
            if (clipBlocks(pivot, new Vec3(e.getX(), y, e.getZ())).distanceToSqr(pivot) < dx * dx + dz * dz - 0.01) continue; // cover
            if (!strike(e, damage)) continue;
            struck.add(e.getUUID());
            Vec3 along = flat(yawTo + (yawTo >= yawFrom ? 90 : -90)).scale(push);
            e.push(along.x, 0.4, along.z);
            e.hurtMarked = true;
        }
    }

    /** Whether yaw {@code a} lies in the slice a beam swept from {@code from} to {@code to}, give or take {@code margin}. */
    static boolean swept(float a, float from, float to, float margin) {
        float span = to - from;
        float rel = Mth.wrapDegrees(a - from);
        if (span < 0) {
            span = -span;
            rel = -rel;
        }
        return rel >= -margin && rel <= span + margin;
    }

    /**
     * {@link #hitTarget}, telling whether the hit landed: false when the target's damage immunity swallowed it (a hit of
     * at least this much in the last 10 ticks), a shield blocked it, or it is an ally. Moves that hit each creature once
     * count a hit only when it landed, so a swallowed one is tried again.
     */
    private boolean strike(LivingEntity e, float damage) {
        if (isAlly(e)) return false;
        return e.hurt(damageSources().mobAttack(this), (float) (damage * com.celestialascent.core.ModConfig.BOSS_DAMAGE_MULT.get()));
    }

    /** Pushes a creature straight away from {@code c} (or where the Construct faces, for one right on it). */
    private void pushAway(LivingEntity e, Vec3 c, double strength, double lift) {
        Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
        away = away.lengthSqr() < 1e-6 ? flat(getYRot()) : away.normalize();
        e.push(away.x * strength, lift, away.z * strength);
        e.hurtMarked = true;
    }

    /**
     * How far the charge runs for a target {@code wanted} blocks ahead: at most {@link #CHARGE_MAX}, and never past
     * {@link CelestialBoss#HOME_LEASH} (less a margin) from home, where the anti-cheese would pull it back.
     */
    private double chargeLength(double wanted) {
        double len = Mth.clamp(wanted, 2, CHARGE_MAX);
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4;
        while (len > 0) {
            Vec3 to = position().add(aimDir.scale(len));
            if (Math.hypot(to.x - home.x, to.z - home.z) <= max) break;
            len = Math.max(0, len - 0.5);
        }
        return len;
    }

    /**
     * mortar_salvo's shells: one now and one every {@link #SHELL_GAP} ticks (later(): a cut salvo fires no more), each at
     * one of up to three creatures in reach in turn (the target first, then other players, then creatures fighting it: a
     * mob after it or a tamed animal; never a passing cow), the first at each right on it, the others scattered around
     * it. Each shell flies up out of its back, falls onto its circle, and lands {@link #SHELL_FLIGHT} ticks after its
     * launch. A spread salvo: one creature takes at most {@link #SHELL_HITS_MAX} shells of it, at least
     * {@link #SHELL_HIT_GAP} ticks apart (the salvo's own record, per run), so each one it takes lands in full.
     */
    private void salvo(LivingEntity target) {
        List<LivingEntity> aims = new ArrayList<>();
        aims.add(target);
        List<LivingEntity> near = enemiesIn(position(), 24);
        for (LivingEntity e : near) {
            if (e != target && e instanceof Player && aims.size() < 3) aims.add(e);
        }
        for (LivingEntity e : near) {
            if (e != target && !(e instanceof Player) && fightsIt(e) && aims.size() < 3) aims.add(e);
        }
        java.util.Map<UUID, long[]> caught = new java.util.HashMap<>(); // per creature: shells taken, game time of the last
        for (int k = 0; k < SHELLS; k++) {
            int n = k;
            Runnable launch = () -> {
                LivingEntity at = aims.get(n % aims.size());
                if (!at.isAlive()) at = target;
                launchShell(at, n < aims.size() ? 0 : SHELL_SCATTER, caught);
            };
            if (k == 0) launch.run();
            else later(k * SHELL_GAP, launch);
        }
    }

    /** Whether a creature other than a player fights the Construct: a mob after it, or a tamed animal. */
    private boolean fightsIt(LivingEntity e) {
        if (e instanceof net.minecraft.world.entity.Mob m && m.getTarget() == this) return true;
        return e instanceof net.minecraft.world.entity.OwnableEntity o && o.getOwnerUUID() != null;
    }

    /** One shell at a creature, landing up to {@code scatter} blocks from where it stands now; {@code caught}: the salvo's record. */
    private void launchShell(LivingEntity at, double scatter, java.util.Map<UUID, long[]> caught) {
        double a = random.nextDouble() * Math.PI * 2, r = scatter <= 0 ? 0 : 1.2 + random.nextDouble() * (scatter - 1.2);
        double x = at.getX() + Math.cos(a) * r, z = at.getZ() + Math.sin(a) * r;
        // No ground under the spot (a pit, the void): it lands at the height of the one it was aimed at.
        double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), at.getY() + 1, 8);
        Vec3 spot = new Vec3(x, Double.isNaN(gy) ? at.getY() : gy, z);
        Telegraph circle = Telegraph.circle(spot, SHELL_RADIUS);
        telegraph(circle, stageColor(), SHELL_FLIGHT);
        double s = stageSize() / 16.0;
        Vec3 from = position().add(0, 44 * s, 0).add(flat(getYRot()).scale(-6 * s));
        Fx.fly(sl(), from, from.add(0, 9, 0), SHELL, 0.4f, 0.7f, SHELL_FLIGHT - SHELL_FALL);
        later(SHELL_FLIGHT - SHELL_FALL, () -> Fx.fall(sl(), spot, SHELL, 0.45f, 11f, SHELL_FALL));
        later(SHELL_FLIGHT, () -> {
            long now = level().getGameTime();
            for (LivingEntity e : enemiesIn(circle)) {
                long[] c = caught.computeIfAbsent(e.getUUID(), u -> new long[]{0, Long.MIN_VALUE / 2});
                if (c[0] >= SHELL_HITS_MAX || now - c[1] < SHELL_HIT_GAP) continue; // its share of this salvo, or too soon
                if (!strike(e, SHELL_DAMAGE)) continue;
                c[0]++;
                c[1] = now;
                pushAway(e, spot, 0.5, 0.35);
            }
            sl().sendParticles(ParticleTypes.EXPLOSION, spot.x, spot.y + 0.3, spot.z, 1, 0, 0, 0, 0);
            sl().sendParticles(ParticleTypes.REVERSE_PORTAL, spot.x, spot.y + 0.3, spot.z, 10, 0.8, 0.2, 0.8, 0.05);
            level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 1.2f, 1.3f);
        });
        playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.5f, 0.6f);
    }

    /** A target the tracking laser answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    // ------------------------------------------------------------------ the shield

    /**
     * shield_drones' impact: up to {@link #SHIELD_DRONES} drones (the minion cap and config allowing), linked to the
     * shield, opposite each other on their orbit. The shield holds while one lives, at most {@link #SHIELD_MAX} ticks.
     */
    private void raiseShield() {
        Set<UUID> before = new HashSet<>();
        for (BossMinion m : minions()) before.add(m.getUUID());
        summonMinions(SHIELD_DRONES);
        int n = 0;
        for (BossMinion m : minions()) {
            if (before.contains(m.getUUID()) || !(m instanceof ShieldDrone d)) continue;
            d.linkShield(true, 180f * n++);
        }
        if (n == 0) return;
        shieldUntil = level().getGameTime() + SHIELD_MAX;
        hint("shield_drones");
        playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.2f);
    }

    /** Its drones that hold up its shield now (server; none on the client). */
    public List<ShieldDrone> shieldDrones() {
        List<ShieldDrone> out = new ArrayList<>();
        for (BossMinion m : minions()) {
            if (m instanceof ShieldDrone d && d.shieldLinked()) out.add(d);
        }
        return out;
    }

    /** Whether its shield is up: one of its linked drones lives (server). */
    public boolean shielded() {
        return !level().isClientSide && !shieldDrones().isEmpty();
    }

    /**
     * While its shield is up it takes no damage that does not bypass invulnerability: the hit glances off with a clang
     * (and adds no poise and no ranged evidence). Otherwise as every boss.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (!level().isClientSide && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !inScene() && !isDeadOrDying() && shielded()) {
            Entity attacker = src.getEntity();
            if (attacker == null || attacker == this || !isAlly(attacker)) deflect(src);
            return false;
        }
        return super.hurt(src, amount);
    }

    /** A hit glancing off the shield: a few sparks where it came from, a clang (at most every 5 ticks). */
    private void deflect(DamageSource src) {
        long now = level().getGameTime();
        if (now - lastDeflect < 5) return;
        lastDeflect = now;
        Vec3 from = src.getSourcePosition() != null ? src.getSourcePosition() : position().add(flat(getYRot()).scale(2));
        Vec3 c = position().add(0, 1.8 * stageSize(), 0);
        Vec3 at = c.add(from.subtract(c).normalize().scale(1.3));
        sl().sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.2);
        playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 0.7f);
    }

    // ------------------------------------------------------------------ self repair

    /** Share of its max health self_repair has lost to damage since it began (what it healed meanwhile counted back). */
    private float repairTaken() {
        return repairStart + repairHealed - getHealth() / getMaxHealth();
    }

    /** Enough damage broke the repair off: it ends, and the Construct staggers (also within the poise lockout). */
    private void breakRepair() {
        playSound(SoundEvents.ANVIL_LAND, 1.5f, 0.6f);
        Vec3 c = position().add(0, 2.0 * stageSize(), 0);
        sl().sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 12, 0.6, 0.6, 0.6, 0.05);
        abortAttack();
        staggerNow();
    }

    // ------------------------------------------------------------------ the pylons (stage changes)

    /**
     * A stage change, in its TRANSITION scene (no damage, no push): as stage 2 begins (or 3, for one that skips it) four
     * pylons rise around it, row by row; as stage 3 begins, pylons whose end rods were broken rise again. A minor boss
     * (the Ender Colossus's guard) raises none: the arena is its master's.
     */
    @Override
    protected void onPhaseChange(int phase) {
        // A zap shown just before the change would fill during the scene, and nothing zaps in a scene: its warning goes.
        for (WarningZone z : zapWarnings) z.discard();
        zapWarnings.clear();
        if (!(level() instanceof ServerLevel) || minorBoss() || phase < 1) return;
        if (pylonBases.isEmpty()) {
            planPylons();
            for (BlockPos base : pylonBases) raisePylon(base);
        } else {
            for (BlockPos base : pylonBases) {
                if (!markedPylons.contains(base) && !pylonStands(base)) rebuildPylon(base);
            }
        }
        if (!pylonBases.isEmpty()) hint("pylons");
    }

    /**
     * The pylons' feet: {@link #PYLON_COUNT} spots {@link #PYLON_RADIUS} blocks out on the diagonals, each on the ground
     * (a cover on it replaced) where its whole column is free; one without such a spot nearby is left out. Around the
     * Construct, or around its home when it stands so far from home that pylons around it would fall outside the
     * arena's reach ({@link ArenaEdits#RADIUS} from home, which would refuse them).
     */
    private void planPylons() {
        pylonBases.clear();
        markedPylons.clear();
        Vec3 centre = position();
        Vec3 home = Vec3.atBottomCenterOf(home());
        if (Math.hypot(centre.x - home.x, centre.z - home.z) > ArenaEdits.RADIUS - PYLON_RADIUS - 1) centre = home;
        for (int k = 0; k < PYLON_COUNT; k++) {
            double a = Math.toRadians(45 + 360.0 * k / PYLON_COUNT);
            BlockPos base = null;
            for (double r = PYLON_RADIUS; r >= PYLON_RADIUS - 3 && base == null; r -= 1) {
                BlockPos at = pylonFoot(Mth.floor(centre.x + Math.cos(a) * r), Mth.floor(centre.z + Math.sin(a) * r), centre.y);
                if (at != null && columnFree(at)) base = at;
            }
            if (base != null) pylonBases.add(base);
        }
    }

    /**
     * The foot of a pylon at column (x, z): the first free block on the ground within 8 blocks below {@code fromY} + 3,
     * a cover on the ground (a snow layer, grass) replaced; null without ground there.
     */
    private BlockPos pylonFoot(int x, int z, double fromY) {
        double top = ZoneGround.groundY(level(), x, z, fromY, 8);
        if (Double.isNaN(top)) return null;
        int y = Mth.ceil(top - 1e-3);
        BlockState below = level().getBlockState(new BlockPos(x, y - 1, z));
        if (below.canBeReplaced() && below.getFluidState().isEmpty() && !below.isAir()) y--;
        return new BlockPos(x, y, z);
    }

    private boolean columnFree(BlockPos base) {
        for (int y = 0; y < PYLON_HEIGHT; y++) {
            if (!LineWall.free(level(), base.above(y))) return false;
        }
        return true;
    }

    /** Raises one pylon (timed with the fight: restored at its end); a pylon the arena refuses becomes a marked spot. */
    private void raisePylon(BlockPos base) {
        ArenaEdits.Group group = arena().group(PYLONS, ArenaEditData.FOREVER);
        LineWall pylon = LineWall.raise(this, List.of(base), PYLON_HEIGHT, r -> r == PYLON_HEIGHT - 1 ? ROD : PILLAR, PYLON_ROW_DELAY, group);
        if (pylon.refused()) markedPylons.add(base);
        else level().playSound(null, base, SoundEvents.BEACON_ACTIVATE, getSoundSource(), 1.5f, 0.8f);
    }

    /**
     * Raises a pylon whose end rod was broken again: every block of its column that is missing, where the column is free
     * (a creature or a player's block leaves it as it is). Refused by the arena, it becomes a marked spot.
     */
    private void rebuildPylon(BlockPos base) {
        ArenaEdits.Group group = arena().group(PYLONS, ArenaEditData.FOREVER);
        for (int r = 0; r < PYLON_HEIGHT; r++) {
            BlockPos p = base.above(r);
            BlockState want = r == PYLON_HEIGHT - 1 ? ROD : PILLAR;
            if (level().getBlockState(p) == want) continue;
            if (!LineWall.free(level(), p)) return;
            if (!group.set(p, want)) {
                markedPylons.add(base);
                return;
            }
        }
        level().playSound(null, base, SoundEvents.BEACON_ACTIVATE, getSoundSource(), 1.5f, 0.8f);
    }

    /** The emitter of a pylon: its end rod on top. */
    private static BlockPos emitter(BlockPos base) {
        return base.above(PYLON_HEIGHT - 1);
    }

    /** Whether a pylon's end rod stands (its own edit, not broken). */
    private boolean pylonStands(BlockPos base) {
        return arena().positions(PYLONS).contains(emitter(base));
    }

    /** The pylons that zap now: those whose end rods stand, and the marked spots of refused ones. Server. */
    public List<BlockPos> livePylons() {
        List<BlockPos> out = new ArrayList<>();
        List<BlockPos> standing = arena().positions(PYLONS);
        for (BlockPos base : pylonBases) {
            if (markedPylons.contains(base) || standing.contains(emitter(base))) out.add(base);
        }
        return out;
    }

    /** The refused pylons' marked spots (a GameTest hook). */
    public Set<BlockPos> markedPylons() {
        return Set.copyOf(markedPylons);
    }

    /**
     * The pylons' clock, outside scenes: every {@link #ZAP_EVERY} ticks each live pylon shows its warning circle (a refused
     * one also its spot), and {@link #ZAP_WARN} ticks later zaps every enemy still inside it (never during a scene). The
     * shield's time runs out here too.
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        if (shieldUntil > 0 && level().getGameTime() >= shieldUntil) {
            shieldUntil = 0;
            for (ShieldDrone d : shieldDrones()) d.linkShield(false, 0);
        }
        if (pylonBases.isEmpty() || phase() < 1) return;
        if (++pylonClock % ZAP_EVERY != ZAP_EVERY - ZAP_WARN) return;
        List<BlockPos> live = livePylons();
        List<Telegraph> zones = new ArrayList<>();
        for (BlockPos base : live) {
            Vec3 foot = Vec3.atBottomCenterOf(base);
            Telegraph zone = Telegraph.circle(foot, ZAP_RADIUS);
            zones.add(zone);
            WarningZone shown = arenaZone(zone, stageColor(), ZAP_WARN);
            if (shown != null) zapWarnings.add(shown);
            if (markedPylons.contains(base)) arenaZone(Telegraph.circle(foot, 0.8).steady(), stageColor(), ZAP_EVERY);
        }
        if (!live.isEmpty()) laterUnlessDead(ZAP_WARN, () -> zap(live, zones));
        zapWarnings.removeIf(z -> z.isRemoved());
    }

    /** The zap: from each pylon still live (a broken end rod no longer zaps) to every enemy in its circle. */
    private void zap(List<BlockPos> bases, List<Telegraph> zones) {
        if (inScene()) return; // a stage change began meanwhile: the scene deals no damage
        List<BlockPos> live = livePylons();
        for (int k = 0; k < bases.size(); k++) {
            BlockPos base = bases.get(k);
            if (!live.contains(base)) continue;
            Vec3 top = Vec3.atCenterOf(emitter(base)).add(0, 0.4, 0);
            boolean any = false;
            for (LivingEntity e : enemiesIn(zones.get(k))) {
                hitTarget(e, ZAP_DAMAGE);
                Fx.beam(sl(), top, chest(e), BEAM_CORE, 0.08f, 5);
                any = true;
            }
            level().playSound(null, top.x, top.y, top.z, any ? SoundEvents.SHULKER_BULLET_HIT : SoundEvents.BEACON_DEACTIVATE,
                    getSoundSource(), 1.2f, 1.6f);
        }
    }

    // ------------------------------------------------------------------ AI rules and lifecycle

    /** A target hiding behind cover: the eye burns through it (an arena edit, restored), or it teleports if it cannot. */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        beamYaw = Telegraph.yawOf(target.position().subtract(position()));
        if (Float.isNaN(beamYaw)) beamYaw = getYRot();
        Vec3 eye = eye();
        Fx.beam(sl(), eye, clipBlocks(eye, chest(target)), BEAM_CORE, 0.3f, 6);
        playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.8f);
        return breakCover(target);
    }

    /** Its beams go with it at once (they would go with their lifetime anyway). */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) dropBeams();
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("PylonBases", new LongArrayTag(pylonBases.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.put("MarkedPylons", new LongArrayTag(markedPylons.stream().mapToLong(BlockPos::asLong).toArray()));
        if (shieldUntil > 0) tag.putLong("ShieldUntil", shieldUntil);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        pylonBases.clear();
        markedPylons.clear();
        for (long p : tag.getLongArray("PylonBases")) pylonBases.add(BlockPos.of(p));
        for (long p : tag.getLongArray("MarkedPylons")) markedPylons.add(BlockPos.of(p));
        shieldUntil = tag.getLong("ShieldUntil");
    }

    /**
     * The timings its clips will be made to beyond each attack's windows (stage b reads them): the sweep's and the
     * overload's turns, the mortar's launches and landings, the charge's dash, the repair's channel.
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        int sweepAt = attack("sweep_laser").impactTick();
        x.beat("attack.sweep_laser", "sweep_end", sweepAt + SWEEP_ACTIVE - 1);
        int mortarAt = attack("mortar_salvo").impactTick();
        int[] launches = new int[SHELLS], landings = new int[SHELLS];
        for (int k = 0; k < SHELLS; k++) {
            launches[k] = mortarAt + k * SHELL_GAP;
            landings[k] = launches[k] + SHELL_FLIGHT;
        }
        x.beat("attack.mortar_salvo", "launches", launches);
        x.beat("attack.mortar_salvo", "landings", landings);
        int chargeAt = attack("charge").impactTick();
        x.beat("attack.charge", "dash_end", chargeAt + CHARGE_ACTIVE - 1);
        int overloadAt = attack("overload").impactTick();
        x.beat("attack.overload", "turn_end", overloadAt + OVERLOAD_ACTIVE - 1);
        int repairAt = attack("self_repair").impactTick();
        x.beat("attack.self_repair", "repair_end", repairAt + REPAIR_ACTIVE - 1);
        int laserAt = attack("laser").impactTick();
        x.beat("attack.laser", "fire_end", laserAt + attack("laser").activeTicks() - 1);
    }

    // ------------------------------------------------------------------ beams

    /** A beam: a bright core in a translucent glow, two displays aimed together. */
    private record Beam(Display.BlockDisplay core, Display.BlockDisplay glow) {
        static Beam of(ServerLevel sl, Vec3 from, Vec3 to, float width, int life) {
            return new Beam(Fx.beam(sl, from, to, BEAM_CORE, width * 0.4f, life), Fx.beam(sl, from, to, BEAM_GLOW, width, life));
        }

        void aim(Vec3 from, Vec3 to, float width) {
            Fx.aimBeam(core, from, to, width * 0.4f, 1);
            Fx.aimBeam(glow, from, to, width, 1);
        }

        void discard() {
            core.discard();
            glow.discard();
        }
    }
}
