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
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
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
import org.jetbrains.annotations.Nullable;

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
 * <p>As the Ender Colossus's guard (a minor boss it calls in its stage changes, {@link #setGuardOf}) it raises no pylons
 * and calls no drones, starts no attack before its Colossus's stage-change scene is over ({@link #holdAttacks}), hits at
 * its Colossus's Ascension tier with its own tier I health ({@link #damageFactor}), and dies with its Colossus
 * ({@link #dieWithParent}: no loot, no XP, nobody's kill); every {@link BossMinion#BOSS_CHECK_TICKS} ticks it looks for
 * its Colossus as a minion looks for its boss ({@link #checkParent}).
 *
 * <p>Its legs hang from "body": the flinch tilts the torso. Every effect spares its own drones (the framework's
 * {@code enemiesIn}). It has the full 2.0 animation set (tools/art/bosses/sentinel_construct_anims.py, made to the
 * timings it exports): its intro and death effects follow their clips ({@link #onIntro}, {@link #deathFx}).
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
    /**
     * The sight line of the laser and the tracking laser in their windup: a thin beam ({@link #SIGHT_GLOW}), then over the
     * last {@link #SIGHT_FLARE} windup ticks a wider one swelling along it ({@link #FLARE_GLOW}), so the one it is aimed at
     * (who sees it end-on, as little more than a dot) sees the shot coming.
     */
    public static final int SIGHT_FLARE = 4;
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
    /**
     * How high the stomp's and a shell's blasts rise (blocks): tall enough to read as shells of light, not flat lenses
     * (no rim: a rim of light seen from a player's eyes is edge-on nearly all over and read as a white bubble).
     */
    public static final double STOMP_SHELL = 2.6, SHELL_BLAST = 2.1;
    public static final float SHELL_DAMAGE = 10;

    // ---- charge ----
    /** charge: blocks per tick of the dash, its longest dash, how far past the target it runs, its damage. */
    public static final double CHARGE_STEP = 1.4, CHARGE_MAX = 19, CHARGE_PAST = 1.5;
    public static final float CHARGE_DAMAGE = 12;

    // ---- shield and repair ----
    /** Drones shield_drones calls, and the most ticks the shield lasts even if they live (a drone stuck out of reach). */
    public static final int SHIELD_DRONES = 2, SHIELD_MAX = 600;
    /**
     * self_repair heals {@code REPAIR_SHARE} of its max health without the per-player bonus ({@link CelestialBoss#healBase()})
     * over its ACTIVE ticks; {@code REPAIR_BREAK} of that same health in damage meanwhile breaks it
     * ({@link #repairBreakShare()}). Its threshold to start (below 90 % of max health) stays on max health.
     */
    public static final float REPAIR_SHARE = 0.10f, REPAIR_BREAK = 0.15f;
    /**
     * self_repair's pose (model pixels, as {@link #modelPoint} takes them; sentinel_construct_anims.py holds the clip on
     * them through the channel, read from the timings export): its shoulder plates float off and hover in front of its
     * chest, their rune circles on these points, and beam into its core.
     */
    public static final Vec3 REPAIR_RIGHT = new Vec3(-9, 25, -16), REPAIR_LEFT = new Vec3(9, 25, -16), REPAIR_CORE = new Vec3(0, 22.5, -4.8);

    // ---- scenes: the clip ticks the server times its effects to (sentinel_construct_anims.py reads them) ----
    /**
     * "intro": it stands powered down, its visor shut; power surges through it on {@link #INTRO_SURGE_1} and
     * {@link #INTRO_SURGE_2}, and on {@link #INTRO_ONLINE} it comes online (the visor opens, the eye lights, the shoulder
     * plates rise onto their rune circles). Well inside the veterans' 40-tick intro.
     */
    public static final int INTRO_SURGE_1 = 8, INTRO_SURGE_2 = 14, INTRO_ONLINE = 20;
    /**
     * "death": a short circuit at each of these clip ticks breaks a part loose (the left shoulder plate, the right one, the
     * masts, the head), and at {@link #DEATH_OVERLOAD} its core overloads: it flies apart (gone 16 ticks later).
     */
    public static final List<Integer> DEATH_SHORTS = List.of(12, 24, 40, 56);
    public static final int DEATH_OVERLOAD = 96;
    /**
     * Where each short circuit flashes (model pixels): just outside the part it breaks loose (under the left plate, under
     * the right one, behind the masts' foot, under the chin), where the clip shows that part as it flashes, 2 ticks after
     * its beat, the Construct sinking onto its knees (it has knelt, about 8 pixels lower, by the masts' and the head's).
     * Exported as points: sentinel_construct_anims.py measures the death clip on them.
     */
    private static final List<Vec3> DEATH_SHORT_AT = List.of(new Vec3(15.5, 36, -5), new Vec3(-15.5, 31, -7.5),
            new Vec3(2, 29.5, 5.5), new Vec3(0, 22, -15.5));
    /** The parts of {@link #DEATH_SHORT_AT}, in order, as the timings export names their points ({@code death_short_<part>}). */
    private static final List<String> DEATH_SHORT_PARTS = List.of("left_plate", "right_plate", "masts", "head");

    // ---- windows that later() and the timings share ----
    private static final int LASER_WINDUP = 12, LASER_ACTIVE = LASER_EVERY * (LASER_HITS - 1) + 1, SWEEP_WINDUP = 16, SWEEP_ACTIVE = 20, MORTAR_WINDUP = 14;
    private static final int OVERLOAD_WINDUP = 20, OVERLOAD_ACTIVE = 60, REPAIR_WINDUP = 10, REPAIR_ACTIVE = 80;
    private static final int CHARGE_WINDUP = 10, CHARGE_ACTIVE = 14, TRACK_WINDUP = 12, TRACK_ACTIVE = 6;

    // ---- real effects (Fx 2.0, stage c) ----
    /** Its violet light: every beam's glow, its arcs, its shock shells (the guide's Sentinel colour). */
    public static final int VIOLET = 0xB06BFF;
    /** The mending beams' paler, colder violet, so they never read as an attack. */
    public static final int MEND = 0xC9B8FF;
    /** The shell fragments' tint (crying obsidian) and the death's armour tints (purpur, obsidian, crying obsidian). */
    private static final int SHELL_TINT = 0x5A2A8C, PURPUR_TINT = 0xB58CC0, OBSIDIAN_TINT = 0x2C2440;
    /**
     * The beams' sizes (glow radius and core radius; the hit radius is the core and half the glow,
     * {@code Fx2Hits.beamRadius}): the sight line, its flare, the firing laser (0.2: the 1.x laser's), the tracking strike,
     * the low beams (0.2 round the beam's height: jump it), the mending beams.
     */
    public static final double SIGHT_GLOW = 0.07, SIGHT_CORE = 0.025, FLARE_GLOW = 0.26, FLARE_CORE = 0.06;
    public static final double LASER_GLOW = 0.34, LASER_CORE = 0.06, TRACK_GLOW = 0.46, TRACK_CORE = 0.1;
    public static final double LOW_GLOW = 0.34, LOW_CORE = 0.06, MEND_GLOW = 0.16, MEND_CORE = 0.05;
    /**
     * Ticks an instant beam is started in the past ({@link #instant}): past its shoot-out (at most 6 ticks,
     * {@code Fx2Hits.beamReach}) and its swell (2), so a laser stands at its full reach and width on its first tick, as its
     * hit does.
     */
    public static final int INSTANT = EmpireFx.INSTANT;
    /** How far out the low beam's drop from the eye meets the ground beam (blocks, grown with its stage). */
    private static final double LOW_KNEE = 2.2;
    /**
     * mortar_salvo's shells as drawn: a ball of its violet light (radius) riding an arc out of its back onto the circle,
     * {@code SHELL_ARC} blocks over the straight line (more for a far one, {@code SHELL_ARC_GAIN} a block), a dark violet
     * trail behind it ({@code SHELL_TAIL} ticks of its path, its glow and core).
     */
    public static final double SHELL_BODY = 0.32, SHELL_ARC = 6, SHELL_ARC_GAIN = 0.25, SHELL_TRAIL_GLOW = 0.17, SHELL_TRAIL_CORE = 0.05;
    public static final int SHELL_TAIL = 4;
    /** The shells' trail and their bursts: a darker violet (overlapping bursts of the bright one added up to white). */
    public static final int SHELL_TRAIL = 0x6A30B8, SHELL_FLASH = 0x7A44C4;
    /** charge: the streak of its light behind it (its height up its body as a share of its size, glow, core, most length). */
    public static final double STREAK_HEIGHT = 1.5, STREAK_GLOW = 0.55, STREAK_CORE = 0.1, STREAK_LENGTH = 7;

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
    /** No vanilla ambient particles (portal squares): a crackle of its own light now and then instead ({@link #crackle}). */
    @Override protected ParticleOptions ambientParticle() { return null; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Empire.SHIELD_DRONE.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    /** Where the running attack aims (flat, unit), its zone, and its beam's yaw and pitch (degrees). */
    private Vec3 aimDir;
    private Telegraph aimZone;
    private float beamYaw, beamPitch;
    /** charge: the streak of its light behind it (re-aimed as it rams), and where the ram began. */
    private Fx2.Handle streak = Fx2.Handle.NONE;
    private Vec3 streakFrom;
    /** The laser's and the tracking laser's sight line, its flare and the firing beam (re-aimed every tick). */
    private Fx2.Handle sight = Fx2.Handle.NONE, flare = Fx2.Handle.NONE, firing = Fx2.Handle.NONE;
    /**
     * The low beam (sweep_laser, overload): along the ground from its pivot (what hits) and the drop from its eye down to
     * it (looks only), re-aimed every tick; and the ground beam as it was aimed the tick before (its hits check what it
     * swept between the two, {@code Fx2Hits.beamSweepHits}).
     */
    private Fx2.Handle lowGround = Fx2.Handle.NONE, lowDrop = Fx2.Handle.NONE;
    private Fx2.Spec lowBefore;
    /** self_repair's two mending beams (re-aimed onto the plates and the core as it turns). */
    private final List<Fx2.Handle> mending = new ArrayList<>();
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
    /** self_repair: what the safety net had held back as it began ({@link CelestialBoss#netHeld()}, shares of max health). */
    private double repairNetHeld;

    // ---- arena and shield state (saved) ----
    /** The pylons' feet, planned as stage 2 began; and of those, the ones the arena refused (marked spots instead). */
    private final List<BlockPos> pylonBases = new ArrayList<>();
    private final Set<BlockPos> markedPylons = new HashSet<>();
    /** Game time the shield fails by itself even if its drones live. */
    private long shieldUntil;
    /** Ticks counted toward the pylons' next zap (outside scenes). */
    private int pylonClock;
    /** The pylons' warning circles out now: a stage change takes them away, and their zaps with them. */
    private final List<ZapWarning> zapWarnings = new ArrayList<>();
    private long lastDeflect;

    // ---- as the Ender Colossus's guard (saved) ----
    /** The boss it guards ("GuardOf"), or null; where that boss was last seen ("GuardOfPos"); checks in a row that missed it. */
    @Nullable
    private UUID guardOf;
    @Nullable
    private BlockPos guardOfPos;
    private int parentMissed;
    /** Game time before which it starts no attack: its parent's stage-change scene ({@link #holdAttacks}). */
    private long attacksFrom;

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
                    startSight(LASER_REACH, b.currentAttack().impactTick());
                    playSound(SoundEvents.BEACON_POWER_SELECT, 1.5f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    boolean active = b.currentWindow() == BossAttack.Window.ACTIVE;
                    aimAt(chest(t), active ? LASER_TURN : 360); // the sight follows freely, the firing beam lags
                    holdFacing(position().add(flat(beamYaw)));
                    Vec3 eye = eye(), end = beamEnd(eye, LASER_REACH);
                    int impact = b.currentAttack().impactTick();
                    if (!active) {
                        sightTick(i, impact, eye, end);
                        return;
                    }
                    int k = i - impact;
                    if (k == 0) {
                        sight.stop();
                        firing = attackFx(EmpireFx.instant(this, beamSpec(eye, end, LASER_GLOW, LASER_CORE, b.currentAttack().activeTicks() + 10).with(Fx2.PULSE)));
                    } else {
                        firing.aim(eye, end);
                    }
                    if (k % LASER_EVERY == 0) {
                        // What it strikes is the beam as drawn now (Fx2Hits.beamHits): stopped at the first block.
                        for (LivingEntity e : enemiesIn(new AABB(eye, end).inflate(1))) {
                            if (EmpireFx.touches(firing, e)) strike(e, LASER_DAMAGE);
                        }
                        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 4, 0.1, 0.1, 0.1, 0.06);
                    }
                    if (k == b.currentAttack().activeTicks() - 1) firing.stop(); // its window is over: it dies down, never frozen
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
                    stompFx(floor(c));
                    playSound(SoundEvents.IRON_GOLEM_ATTACK, 2f, 0.5f);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.8f);
                }));

        // An ankle-high beam turns through the half circle in front of it: jump it, or be behind cover.
        attacks.add(BossAttack.of("sweep_laser").range(0, SWEEP_REACH - 1).cooldown(140).weight(9)
                .windup(SWEEP_WINDUP).active(SWEEP_ACTIVE).recovery(14)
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
                    float to = sweepYaw(k);
                    lowBeam(to, SWEEP_REACH, b.currentAttack().activeTicks());
                    lowBeamHits(aimZone, to, SWEEP_DAMAGE, 0.6);
                    if (k == b.currentAttack().activeTicks() - 1) endLowBeam(); // its sweep is over: it dies down
                    if (k % 5 == 0) playSound(SoundEvents.BEACON_AMBIENT, 2f, 2f);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.6f);
                })
                .onEnd((b, t, i) -> dropBeams()));

        // Six shells lobbed from its back, one every few ticks, at its target and around it: each lands on its circle.
        attacks.add(BossAttack.of("mortar_salvo").range(5, 24).cooldown(160).weight(9)
                .windup(MORTAR_WINDUP).active(SHELL_GAP * (SHELLS - 1) + SHELL_FLIGHT + 1).recovery(12)
                .onStart((b, t, i) -> {
                    hint("mortar_salvo");
                    playSound(SoundEvents.PISTON_EXTEND, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> salvo(t))
                .onEnd((b, t, i) -> dropBeams())); // cut short: the shells in flight go with it

        // Anti-air: the eye locks on to a flier (its sight follows), then the beam strikes and pulls it down.
        attacks.add(BossAttack.of("tracking_laser").antiAir().range(0, TRACK_RANGE).cooldown(120).weight(10)
                .windup(TRACK_WINDUP).active(TRACK_ACTIVE).recovery(12)
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    trackStruck = false;
                    aimAt(chest(t), 360);
                    startSight(TRACK_RANGE, b.currentAttack().impactTick());
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2.5f, 1.9f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.tracking_laser").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    aimAt(chest(t), 360);
                    holdFacing(position().add(flat(beamYaw)));
                    Vec3 eye = eye(), end = beamEnd(eye, TRACK_RANGE);
                    int impact = b.currentAttack().impactTick();
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) {
                        sightTick(i, impact, eye, end);
                        return;
                    }
                    if (i == impact) {
                        sight.stop();
                        firing = attackFx(EmpireFx.instant(this, beamSpec(eye, end, TRACK_GLOW, TRACK_CORE, b.currentAttack().activeTicks() + 6).with(Fx2.PULSE)));
                    } else {
                        firing.aim(eye, end);
                    }
                    if (i == impact + b.currentAttack().activeTicks() - 1) firing.stop(); // its window is over: it dies down
                    // It strikes on the first ACTIVE tick that finds the flier in reach and in sight (it may duck behind
                    // something for the impact tick, not for all of them), once: the beam as drawn on it (stopped at the
                    // first block). The grounding is the move's point: it holds even when the flier's damage immunity
                    // swallows the damage.
                    if (trackStruck || !t.isAlive() || !isEnemy(t) || distanceTo(t) > TRACK_RANGE || !hasLineOfSight(t) || !EmpireFx.touches(firing, t)) return;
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
                    chargeFx(i - b.currentAttack().impactTick(), b.currentAttack().activeTicks());
                    for (LivingEntity e : enemiesIn(getBoundingBox().inflate(0.6, 0.2, 0.6))) {
                        // Only on the line it showed (sliding along a wall can carry it off), each enemy once it lands.
                        if (struck.contains(e.getUUID()) || !aimZone.contains(e.position())) continue;
                        if (!strike(e, CHARGE_DAMAGE)) continue;
                        struck.add(e.getUUID());
                        Vec3 side = e.position().subtract(position());
                        Vec3 push = new Vec3(side.x, 0, side.z).normalize().add(aimDir).normalize();
                        // On the velocity the hit's knockback left, made safe as a whole (never off the edge into the void).
                        e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(push.x * 1.4, 0.5, push.z * 1.4)));
                        e.hasImpulse = true;
                        e.hurtMarked = true;
                        playSound(SoundEvents.IRON_GOLEM_DAMAGE, 1.5f, 0.6f);
                    }
                })
                .onImpact((b, t, i) -> playSound(SoundEvents.RAVAGER_STEP, 2f, 0.6f))
                // Plants its feet: no momentum into the recovery, however it ends.
                .onEnd((b, t, i) -> {
                    setDeltaMovement(0, getDeltaMovement().y, 0);
                    dropBeams();
                }));

        // Two drones rise from its back and tether to it: while one lives it is immune. The cooldown caps a defensive
        // effect: a faster attack pace never shortens it (cooldownNeverShortened, spec §1).
        attacks.add(BossAttack.of("shield_drones").phase(1).range(0, 24).cooldown(700).cooldownNeverShortened().weight(8)
                .windup(16).active(6).recovery(12)
                .when((b, t) -> minionsEnabled() && !minorBoss() && minionCount() < maxMinions() && !shielded())
                .onStart((b, t, i) -> playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.8f))
                .onImpact((b, t, i) -> raiseShield()));
    }

    private void registerStageThree() {
        // Ultimate: it plants itself and sweeps the low beam once all the way round. Jump it (or be behind cover).
        attacks.add(BossAttack.of("overload").ultimate().phase(2).range(0, OVERLOAD_REACH).cooldown(320).weight(9)
                .windup(OVERLOAD_WINDUP).active(OVERLOAD_ACTIVE).recovery(16)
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
                        overloadGather(i, b.currentAttack().impactTick());
                        if (i % 5 == 0) playSound(SoundEvents.BEACON_POWER_SELECT, 1.5f, 1.5f + i * 0.02f);
                        return;
                    }
                    int k = i - b.currentAttack().impactTick();
                    float step = 360f / OVERLOAD_ACTIVE;
                    float to = beamYaw + step * k;
                    holdFacing(position().add(flat(to)));
                    lowBeam(to, OVERLOAD_REACH, b.currentAttack().activeTicks());
                    lowBeamHits(aimZone, to, OVERLOAD_DAMAGE, 0.8);
                    if (k == b.currentAttack().activeTicks() - 1) endLowBeam();
                    if (k % 10 == 0) playSound(SoundEvents.BEACON_AMBIENT, 2f, 2f);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    // It bursts open: a low shell of its light swells round its feet as the beam starts its turn.
                    EmpireFx.blast(this, floor(position()), 3.2 * stageSize(), 1.3, 12, Fx2.Material.LIGHT, VIOLET, false);
                })
                .onEnd((b, t, i) -> dropBeams()));

        // It kneels and mends itself: its shoulder plates float in front of it and beam into its core. Enough damage
        // meanwhile breaks the repair off and staggers it. The cooldown is a heal limit: a faster attack pace never
        // shortens it (cooldownNeverShortened, spec §1).
        attacks.add(BossAttack.of("self_repair").phase(2).range(0, 24).cooldown(600).cooldownNeverShortened().weight(7)
                .windup(REPAIR_WINDUP).active(REPAIR_ACTIVE).recovery(14)
                // Never behind its shield: the repair must stay breakable (its counterplay).
                .when((b, t) -> getHealth() < getMaxHealth() * (1 - REPAIR_SHARE) && !shielded())
                .onStart((b, t, i) -> {
                    hint("self_repair");
                    repairStart = getHealth() / getMaxHealth();
                    repairHealed = 0;
                    repairNetHeld = netHeld();
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> {
                    // The mending beams, from the plates' rune circles into the core, for the whole channel (gone as
                    // the plates go back: the ACTIVE ticks, from this first one).
                    int life = b.currentAttack().activeTicks();
                    mending.clear();
                    for (Vec3 plate : new Vec3[]{REPAIR_RIGHT, REPAIR_LEFT}) {
                        Fx2.Handle h = fx(Fx2.beam(modelPoint(plate), modelPoint(REPAIR_CORE), MEND_GLOW, life).inner(MEND_CORE)
                                .color(MEND).with(Fx2.PULSE));
                        attackFx(h);
                        mending.add(h);
                    }
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.8f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.ACTIVE) {
                        float before = getHealth();
                        heal(healBase() * REPAIR_SHARE / b.currentAttack().activeTicks());
                        repairHealed += (getHealth() - before) / getMaxHealth();
                        mendingBeams(i);
                        if (i % 20 == 0) playSound(SoundEvents.BEACON_AMBIENT, 1.5f, 1.2f);
                        if (i == b.currentAttack().impactTick() + b.currentAttack().activeTicks() - 1) {
                            playSound(SoundEvents.BEACON_ACTIVATE, 1.5f, 1.4f); // mended
                        }
                    }
                    if (repairTaken() >= repairBreakShare()) breakRepair();
                })
                .onEnd((b, t, i) -> dropBeams()));
    }

    // ------------------------------------------------------------------ attack parts

    /** A beam of its violet light: {@code glow} its glow's radius, {@code core} its hot core's. */
    public static Fx2.Spec beamSpec(Vec3 from, Vec3 to, double glow, double core, int ticks) {
        return Fx2.beam(from, to, glow, ticks).inner(core).color(VIOLET);
    }

    /**
     * The laser's and the tracking laser's sight line: a thin beam from the eye that shoots out along the aim as the
     * windup begins and follows it freely ({@link #sightTick}), until the impact.
     */
    private void startSight(double reach, int impact) {
        Vec3 eye = eye();
        sight = attackFx(beamSpec(eye, beamEnd(eye, reach), SIGHT_GLOW, SIGHT_CORE, impact + 1));
        flare = Fx2.Handle.NONE;
        firing = Fx2.Handle.NONE;
    }

    /**
     * One windup tick of the sight line (tick {@code i} of an attack that fires on {@code impact}): re-aimed; over the last
     * {@link #SIGHT_FLARE} ticks a wider beam swells along it (the flare: the one it is aimed at, who sees it end-on as
     * little more than a dot, sees the shot coming) as the thin line fades.
     */
    private void sightTick(int i, int impact, Vec3 eye, Vec3 end) {
        sight.aim(eye, end);
        if (impact - i == SIGHT_FLARE) {
            flare = attackFx(beamSpec(eye, end, FLARE_GLOW, FLARE_CORE, SIGHT_FLARE + 2));
            playSound(SoundEvents.BEACON_POWER_SELECT, 1.5f, 2f);
        } else {
            flare.aim(eye, end);
        }
    }

    /**
     * The charge on its {@code k}-th ACTIVE tick (of {@code active}): a streak of its violet light trailing it at chest
     * height, from where the ram began (at most {@link #STREAK_LENGTH} behind), re-aimed as it goes and dying down as the
     * ram ends; its feet scrape the ground every other tick, chunks of it and sparks kicked out behind.
     */
    private void chargeFx(int k, int active) {
        Vec3 chest = position().add(0, STREAK_HEIGHT * stageSize(), 0);
        if (!streak.running()) {
            streakFrom = chest;
            streak = attackFx(EmpireFx.instant(this, beamSpec(chest.subtract(aimDir.scale(0.2)), chest, STREAK_GLOW, STREAK_CORE, active + 4).with(Fx2.PULSE)));
        } else {
            double back = Math.max(0.2, Math.min(STREAK_LENGTH, Math.hypot(chest.x - streakFrom.x, chest.z - streakFrom.z)));
            streak.aim(chest.subtract(aimDir.scale(back)), chest);
        }
        if (k == active - 1) streak.stop();
        if (k % 2 == 0) {
            Vec3 feet = floor(position());
            attackFx(Fx2.debris(feet.add(0, 0.2, 0), feet.subtract(aimDir.scale(1.8 * stageSize())), 1.0 * stageSize(), Fx2.Piece.ROCK, 18)
                    .count(4).height(0.6).inner(0.2));
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, feet.x, feet.y + 0.2, feet.z, 4, 0.5, 0.05, 0.5, 0.1);
        }
    }

    /**
     * self_repair's two mending beams, re-aimed onto the plates and the core as the Construct turns (tick {@code i}); a
     * few sparks where they meet the core.
     */
    private void mendingBeams(int i) {
        Vec3 core = modelPoint(REPAIR_CORE);
        if (mending.size() > 0) mending.get(0).aim(modelPoint(REPAIR_RIGHT), core);
        if (mending.size() > 1) mending.get(1).aim(modelPoint(REPAIR_LEFT), core);
        if (i % 4 == 0) sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, core.x, core.y, core.z, 2, 0.12, 0.12, 0.12, 0.04);
    }

    /**
     * The stomp's shock: a low shell of its violet light swelling over the circle it hit and popping, a ring of its light
     * along the circle's edge, chunks of the ground thrown out round its foot, a crackle of sparks.
     */
    private void stompFx(Vec3 c) {
        // a tall shell of its violet light over the circle (not a flat lens) and its ring racing out at its foot; no rim: a
        // rim of light seen from a player's eyes was a white bubble
        EmpireFx.blast(this, c, 4.5, STOMP_SHELL, 11, Fx2.Material.LIGHT, VIOLET, false);
        fx(Fx2.debris(c.add(0, 0.2, 0), c, 4.0, Fx2.Piece.ROCK, 30).count(18).height(1.7).inner(0.3));
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y + 0.3, c.z, 10, 1.2, 0.1, 1.2, 0.1);
    }

    /**
     * The overload's windup (tick {@code i} of {@code impact}): energy gathering into its core, arcs crackling up from the
     * ground round its feet into its chest, more of them and from farther out as the burst comes.
     */
    private void overloadGather(int i, int impact) {
        int every = i < impact / 2 ? 4 : 2;
        if (i % every != 0) return;
        Vec3 core = modelPoint(REPAIR_CORE);
        double a = random.nextDouble() * Math.PI * 2, r = (1.4 + 2.2 * i / (double) impact) * stageSize();
        Vec3 foot = floor(position()).add(Math.cos(a) * r, 0.1, Math.sin(a) * r);
        fx(Fx2.arc(foot, core, 4).color(VIOLET));
    }

    /**
     * Where a point of the model ({@code px}, model pixels: -z is its front, -x its right) is in the world now: turned with
     * its body ({@code yBodyRot}, which the client draws with) and grown with its stage. The pose is the clip's business.
     */
    public Vec3 modelPoint(Vec3 px) {
        double s = stageSize() / 16.0;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);      // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);     // its right
        double forward = -px.z * s, right = -px.x * s;
        return position().add(fx * forward + rx * right, px.y * s, fz * forward + rz * right);
    }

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
        Vec3 end = clipBlocks(from, from.add(beamDir().scale(reach)));
        return end.distanceToSqr(from) < 0.01 ? from.add(beamDir().scale(0.1)) : end; // its eye against a wall: a stub
    }

    /** The first block between two points (where a beam stops), else {@code to}. */
    private Vec3 clipBlocks(Vec3 from, Vec3 to) {
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
    }

    /**
     * The running attack ends: it lets go of its beams' handles (its effects, {@code attackFx}, stop at once when it is
     * cut short, fading on the clients, and run out on their own when it finishes).
     */
    private void dropBeams() {
        mending.clear();
        sight = flare = firing = lowGround = lowDrop = streak = Fx2.Handle.NONE;
        lowBefore = null;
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
     * Shows the low beam at {@code yaw}: along the ground from its pivot (the Construct's centre at {@link #BEAM_HEIGHT})
     * to its reach or the first block, and a drop from its eye down onto it {@link #LOW_KNEE} blocks out (looks only:
     * above the heads it passes). Made on the first ACTIVE tick as instant beams living through the ACTIVE window
     * ({@code life}), re-aimed after: every client eases them round between two ticks, and {@link #lowBefore} keeps the
     * ground beam as it was aimed the tick before for the hits.
     */
    private void lowBeam(float yaw, double reach, int life) {
        double s = stageSize() / 16.0;
        Vec3 dir = flat(yaw), pivot = lowPivot();
        Vec3 end = clipBlocks(pivot, pivot.add(dir.scale(reach)));
        if (end.distanceToSqr(pivot) < 0.01) end = pivot.add(dir.scale(0.1)); // a block right at it: a stub, never no beam
        Vec3 knee = pivot.add(dir.scale(Math.max(0.1, Math.min(LOW_KNEE * stageSize(), end.distanceTo(pivot)))));
        Vec3 eye = position().add(0, 41 * s, 0).add(dir.scale(9.5 * s));
        if (!lowGround.running()) {
            lowGround = attackFx(EmpireFx.instant(this, beamSpec(pivot, end, LOW_GLOW, LOW_CORE, life + 10).with(Fx2.PULSE)));
            lowDrop = attackFx(EmpireFx.instant(this, beamSpec(eye, knee, LOW_GLOW * 0.8, LOW_CORE * 0.8, life + 10)));
            lowBefore = lowGround.spec();
            return;
        }
        lowBefore = lowGround.spec();
        lowGround.aim(pivot, end);
        lowDrop.aim(eye, knee);
    }

    /** The ground beam's spec the last low-beam hits read (a GameTest hook: it must be the handle's, as drawn). */
    private Fx2.Spec lowHitSpec;

    /** The ground beam's spec the last low-beam hits read (a GameTest hook), or null. */
    public Fx2.Spec lowHitSpec() {
        return lowHitSpec;
    }

    /** The low beam's turn is over: it dies down (fading out on the clients) and hits no more. */
    private void endLowBeam() {
        lowGround.stop();
        lowDrop.stop();
    }

    /**
     * A low beam's hits as it turns on to {@code yaw} (its sweeps always turn toward higher yaws): every enemy inside the
     * zone the attack showed ({@code zone}) that the ground beam touched on its way since the last tick as it is drawn
     * ({@code Fx2Hits.beamSweepHits}: one whose feet are above it jumped it), with no block between the beam's pivot and it
     * (cover), pushed along the sweep. Each is hit once per run ({@link #struck}), counted once the hit has landed: one
     * swallowed by its damage immunity (another hit just before) is tried again while the beam is still on it.
     */
    private void lowBeamHits(Telegraph zone, float yaw, float damage, double push) {
        if (!lowGround.running() || lowBefore == null) return;
        // The spec as it was sent and aimed (the handle's, its seed filled in): what every client draws.
        Fx2.Spec now = lowGround.spec();
        lowHitSpec = now;
        Vec3 pivot = lowPivot();
        double y = pivot.y, reach = now.from().distanceTo(now.to()) + 1;
        for (LivingEntity e : enemiesIn(new AABB(pivot, pivot).inflate(reach + 1, 3, reach + 1))) {
            if (struck.contains(e.getUUID()) || !zone.contains(e.position())) continue;
            if (!Fx2Hits.beamSweepHits(lowBefore, now, lowGround.age(), e.getBoundingBox())) continue;
            double dx = e.getX() - pivot.x, dz = e.getZ() - pivot.z;
            if (clipBlocks(pivot, new Vec3(e.getX(), y, e.getZ())).distanceToSqr(pivot) < dx * dx + dz * dz - 0.01) continue; // cover
            if (!strike(e, damage)) continue;
            struck.add(e.getUUID());
            Vec3 along = flat(yaw + 90).scale(push);
            e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(along.x, 0.4, along.z)));
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
    }

    /**
     * The framework's {@link CelestialBoss#strike} (whether the hit landed: moves that hit each creature once count a hit
     * only when it landed, so a swallowed one is tried again), counting the hits that did not land for the tests.
     */
    @Override
    public boolean strike(LivingEntity e, float damage, boolean hazard) {
        boolean landed = super.strike(e, damage, hazard);
        if (!landed) swallowed++;
        return landed;
    }

    /** Its {@link #strike}s and hazards (and so its hitTarget hits) that did not land (damage immunity, a shield, an ally): a GameTest hook. */
    public int swallowedStrikes() {
        return swallowed;
    }

    private int swallowed;

    /**
     * Pushes a creature straight away from {@code c} (or where the Construct faces, for one right on it), on the velocity
     * it has (a hit's knockback), made safe as a whole ({@link SafePush#of}: never off solid ground into the void).
     */
    private void pushAway(LivingEntity e, Vec3 c, double strength, double lift) {
        Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
        away = away.lengthSqr() < 1e-6 ? flat(getYRot()) : away.normalize();
        e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(away.x * strength, lift, away.z * strength)));
        e.hasImpulse = true;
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
        double gy = ZoneGround.groundUnder(level(), x, z, at.getY(), 8);
        Vec3 spot = new Vec3(x, Double.isNaN(gy) ? at.getY() : gy, z);
        Telegraph circle = Telegraph.circle(spot, SHELL_RADIUS);
        telegraph(circle, stageColor(), SHELL_FLIGHT);
        double s = stageSize() / 16.0;
        Vec3 from = position().add(0, 44 * s, 0).add(flat(getYRot()).scale(-6 * s));
        EmpireFx.Shot shot = shell(from, spot);
        for (int k = 1; k < SHELL_FLIGHT; k++) {
            int n = k;
            later(k, () -> {
                shot.tick(n);
                if (n % 3 == 0) {
                    Vec3 p = shot.at(n);
                    sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.02);
                }
            });
        }
        later(SHELL_FLIGHT, () -> {
            shot.land();
            long now = level().getGameTime();
            for (LivingEntity e : enemiesIn(circle)) {
                long[] c = caught.computeIfAbsent(e.getUUID(), u -> new long[]{0, Long.MIN_VALUE / 2});
                if (c[0] >= SHELL_HITS_MAX || now - c[1] < SHELL_HIT_GAP) continue; // its share of this salvo, or too soon
                if (!strikeHazard(e, SHELL_DAMAGE)) continue;
                c[0]++;
                c[1] = now;
                pushAway(e, spot, 0.5, 0.35);
            }
            shellBurst(spot);
            level().playSound(null, spot.x, spot.y, spot.z, SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 1.2f, 1.3f);
        });
        playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.5f, 0.6f);
    }

    /**
     * A shell in flight, from {@code from} (its back) onto {@code spot}: a ball of its violet light on an arc
     * ({@link #shellPath}) with a dark violet trail behind it, re-aimed every tick of its flight by the salvo's later()s
     * (a cut salvo's shells go with its effects) and landing on {@link #SHELL_FLIGHT}.
     */
    private EmpireFx.Shot shell(Vec3 from, Vec3 spot) {
        return new EmpireFx.Shot(this, n -> shellPath(from, spot, n), SHELL_FLIGHT, SHELL_TAIL, SHELL_BODY,
                EmpireFx.sphere(from, SHELL_BODY, SHELL_FLIGHT).material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND),
                Fx2.beam(from, spot, SHELL_TRAIL_GLOW, SHELL_FLIGHT).inner(SHELL_TRAIL_CORE).color(SHELL_TRAIL));
    }

    /**
     * Where a shell launched from {@code from} onto {@code spot} is on tick {@code n} of its flight: on a mortar's arc,
     * across at a steady pace, {@link #SHELL_ARC} (plus {@link #SHELL_ARC_GAIN} a block across) over the straight line at
     * its top, landing on the spot on {@link #SHELL_FLIGHT}.
     */
    public static Vec3 shellPath(Vec3 from, Vec3 spot, int n) {
        double u = Mth.clamp(n / (double) SHELL_FLIGHT, 0, 1);
        double across = Math.hypot(spot.x - from.x, spot.z - from.z);
        return from.lerp(spot, u).add(0, (SHELL_ARC + SHELL_ARC_GAIN * across) * 4 * u * (1 - u), 0);
    }

    /**
     * A shell lands: a low shell of violet light swells over exactly the circle it hits and pops (where it hurt), chunks of
     * the ground and shards of the shell burst out, a crackle of sparks.
     */
    private void shellBurst(Vec3 spot) {
        EmpireFx.blast(this, spot, SHELL_RADIUS, SHELL_BLAST, 8, Fx2.Material.LIGHT, SHELL_FLASH, false);
        fx(Fx2.debris(spot.add(0, 0.3, 0), spot, SHELL_RADIUS * 0.9, Fx2.Piece.ROCK, 28).count(9).height(1.6).inner(0.22));
        fx(Fx2.debris(spot.add(0, 0.4, 0), spot, SHELL_RADIUS * 1.2, Fx2.Piece.ARMOR, 24).count(5).height(2.0).inner(0.2).color(SHELL_TINT));
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, spot.x, spot.y + 0.4, spot.z, 8, 0.6, 0.2, 0.6, 0.12);
    }

    /** A target the tracking laser answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    // ------------------------------------------------------------------ the shield

    /**
     * shield_drones' impact: up to {@link #SHIELD_DRONES} drones (the minion cap and config allowing), linked to the
     * shield, each starting on its orbit where it spawned ({@link ShieldDrone#startPhases}). The shield holds while one
     * lives, at most {@link #SHIELD_MAX} ticks.
     */
    private void raiseShield() {
        Set<UUID> before = new HashSet<>();
        for (BossMinion m : minions()) before.add(m.getUUID());
        summonMinions(SHIELD_DRONES);
        List<ShieldDrone> linked = new ArrayList<>();
        for (BossMinion m : minions()) {
            if (!before.contains(m.getUUID()) && m instanceof ShieldDrone d) linked.add(d);
        }
        int n = linked.size();
        float[] phases = ShieldDrone.startPhases(this, linked);
        for (int i = 0; i < n; i++) linked.get(i).linkShield(true, phases[i]);
        if (n == 0) return;
        shieldUntil = level().getGameTime() + SHIELD_MAX;
        shieldFlash(14);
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
        shieldFlash(7);
        playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 0.7f);
    }

    /** Its shield shown for {@code ticks}: a bubble of violet light round it, swelling in and popping (not over its head's card). */
    private void shieldFlash(int ticks) {
        double r = 0.5 * Math.max(getBbWidth(), getBbHeight()) + 0.4;
        fx(Fx2.dome(position().add(0, getBbHeight() / 2 - r, 0), r, ticks).with(Fx2.SPHERE).height(r)
                .material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND));
    }

    // ------------------------------------------------------------------ self repair

    /**
     * Share of its max health self_repair has taken in damage since it began: the health lost (what it healed meanwhile
     * counted back) plus what the safety net held back meanwhile ({@link CelestialBoss#netHeld()}), as the poise counts
     * it (B1 final review, BALANCE.md decisions 5 and 18). Without that, a burst just before the repair could spend the
     * net's window and leave the repair unbreakable under a tight net.
     */
    private float repairTaken() {
        return (float) (repairStart + repairHealed - getHealth() / getMaxHealth() + (netHeld() - repairNetHeld));
    }

    /**
     * The damage that breaks self_repair off, as a share of its max health (the unit of {@link #repairTaken()}):
     * {@link #REPAIR_BREAK} of its health without the per-player bonus ({@link CelestialBoss#healBase()}). B1 balance
     * (Task 28b, BALANCE.md): the counterplay counts the same health as the repair. On max health a group would have to
     * deal x(1 + perPlayer x (n - 1)) the solo damage within the channel, while its damage grows only about x1.2 (the
     * boss's hurt immunity). With one player it is {@link #REPAIR_BREAK}. Server side.
     */
    public float repairBreakShare() {
        return REPAIR_BREAK * healBase() / getMaxHealth();
    }

    /** Enough damage broke the repair off: it ends, and the Construct staggers (also within the poise lockout). */
    private void breakRepair() {
        playSound(SoundEvents.ANVIL_LAND, 1.5f, 0.6f);
        // the mending breaks off: a flash of its light bursting from its core, arcs flung out of it, sparks
        Vec3 c = modelPoint(REPAIR_CORE);
        fx(EmpireFx.sphere(c, 1.1 * stageSize(), 7).material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND));
        for (int k = 0; k < 4; k++) {
            double a = Math.PI * 2 * k / 4 + random.nextDouble();
            fx(Fx2.arc(c, c.add(Math.cos(a) * 2.6 * stageSize(), (random.nextDouble() - 0.6) * 2, Math.sin(a) * 2.6 * stageSize()), 6).color(VIOLET));
        }
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 10, 0.4, 0.4, 0.4, 0.12);
        abortAttack();
        staggerNow();
    }

    // ------------------------------------------------------------------ the pylons (stage changes)

    /**
     * The stage change's burst (instead of the framework's ground ring), low round its feet so it stands clear above the
     * title card: a shell of its violet light swells over the ground and pops, chunks of the ground are thrown out low,
     * arcs crackle over its body (shoulders to core, core to the ground).
     */
    @Override
    protected void stageBurst(ServerLevel s) {
        Vec3 feet = floor(position()), core = modelPoint(REPAIR_CORE);
        double r = getBbWidth() / 2 + 2.6;
        EmpireFx.blast(this, feet, r, 1.1, 14, Fx2.Material.LIGHT, VIOLET, false); // low, round its feet (the card is under its body)
        fx(Fx2.debris(feet.add(0, 0.2, 0), feet, r + 0.6, Fx2.Piece.ROCK, 34).count(14).height(0.9).inner(0.26));
        fx(Fx2.arc(modelPoint(new Vec3(14, 34, 0)), core, 10).color(VIOLET));
        fx(Fx2.arc(modelPoint(new Vec3(-14, 34, 0)), core, 10).color(VIOLET));
        for (int k = 0; k < 3; k++) {
            double a = Math.PI * 2 * k / 3 + random.nextDouble();
            fx(Fx2.arc(core, feet.add(Math.cos(a) * r * 0.7, 0.1, Math.sin(a) * r * 0.7), 8).color(VIOLET));
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.7f);
        playSound(SoundEvents.BEACON_POWER_SELECT, 1.6f, 0.6f);
    }

    /**
     * A stage change, in its TRANSITION scene (no damage, no push): as stage 2 begins (or 3, for one that skips it) four
     * pylons rise around it, row by row; as stage 3 begins, pylons whose end rods were broken rise again. A minor boss
     * (the Ender Colossus's guard) raises none: the arena is its master's.
     */
    @Override
    protected void onPhaseChange(int phase) {
        // A zap shown just before the change would fill during the scene, and nothing zaps in a scene: its warning goes,
        // and so does its zap, however long the scene lasts.
        for (ZapWarning w : zapWarnings) w.cancel();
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
     *
     * <p>The same rule as {@code LineWall.base} (private there), which raises the column from the foot it finds: keep the
     * two in step, or a pylon is planned on one block and raised on another.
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
        if (pylon.refused()) {
            markedPylons.add(base);
            return;
        }
        level().playSound(null, base, SoundEvents.BEACON_ACTIVATE, getSoundSource(), 1.5f, 0.8f);
        powerUp(base, PYLON_HEIGHT * PYLON_ROW_DELAY + 1);
    }

    /** A pylon comes alive {@code delay} ticks from now (as its end rod stands): an arc from the Construct's core to its rod. */
    private void powerUp(BlockPos base, int delay) {
        laterUnlessDead(delay, () -> {
            if (!pylonStands(base)) return;
            Vec3 top = Vec3.atCenterOf(emitter(base)).add(0, 0.4, 0);
            fx(Fx2.arc(modelPoint(REPAIR_CORE), top, 12).color(VIOLET).width(0.4).inner(0.07));
        });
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
        powerUp(base, 2);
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
        zapWarnings.removeIf(w -> w.zone == null || w.zone.isRemoved());
        List<ZapWarning> cycle = new ArrayList<>();
        for (BlockPos base : livePylons()) {
            Vec3 foot = Vec3.atBottomCenterOf(base);
            ZapWarning w = new ZapWarning(base, Telegraph.circle(foot, ZAP_RADIUS));
            w.zone = arenaZone(w.area, stageColor(), ZAP_WARN);
            if (!markedPylons.contains(base)) { // its end rod charges: a crackle over it while the warning fills
                Vec3 top = Vec3.atCenterOf(emitter(base)).add(0, 0.4, 0);
                fx(Fx2.arc(top, top.add(0.25, 0.9, -0.2), ZAP_WARN).color(VIOLET).width(0.22).inner(0.04));
            }
            cycle.add(w);
            zapWarnings.add(w);
            if (markedPylons.contains(base)) arenaZone(Telegraph.circle(foot, 0.8).steady(), stageColor(), ZAP_EVERY);
        }
        if (!cycle.isEmpty()) laterUnlessDead(ZAP_WARN, () -> zap(cycle));
    }

    /** One pylon's warning circle in a zap cycle: its zap goes only where the warning was shown and not taken away. */
    private static final class ZapWarning {
        final BlockPos base;
        final Telegraph area;
        WarningZone zone;
        boolean cancelled;

        ZapWarning(BlockPos base, Telegraph area) {
            this.base = base;
            this.area = area;
        }

        /** A stage change takes the warning away, and the zap with it. */
        void cancel() {
            cancelled = true;
            if (zone != null) zone.discard();
        }
    }

    /**
     * The zap: from each pylon still live (a broken end rod no longer zaps) to every enemy in its circle, where its
     * warning was shown and not taken away by a stage change since ({@link #onPhaseChange}: so no zap lands in a stage
     * change's scene, however short the scene; a dead Construct zaps no more, {@link #laterUnlessDead}).
     */
    private void zap(List<ZapWarning> cycle) {
        List<BlockPos> live = livePylons();
        for (ZapWarning w : cycle) {
            if (w.cancelled || w.zone == null || !live.contains(w.base)) continue;
            Vec3 top = Vec3.atCenterOf(emitter(w.base)).add(0, 0.4, 0);
            boolean any = false;
            for (LivingEntity e : enemiesIn(w.area)) {
                strikeHazard(e, ZAP_DAMAGE);
                fx(Fx2.arc(top, chest(e), 6).color(VIOLET).width(0.4).inner(0.08));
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
        if (holding()) return false;
        beamYaw = Telegraph.yawOf(target.position().subtract(position()));
        if (Float.isNaN(beamYaw)) beamYaw = getYRot();
        Vec3 eye = eye(), cover = clipBlocks(eye, chest(target));
        EmpireFx.instant(this, beamSpec(eye, cover, LASER_GLOW * 1.2, LASER_CORE * 1.2, 8));
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, cover.x, cover.y, cover.z, 8, 0.2, 0.2, 0.2, 0.1);
        playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.8f);
        return breakCover(target);
    }

    // ------------------------------------------------------------------ the Ender Colossus's guard

    /**
     * Makes it the guard of {@code parent} (the Ender Colossus calls it in its stage changes): it remembers the parent
     * and where it is (saved, "GuardOf" and "GuardOfPos") and dies with it.
     */
    public void setGuardOf(CelestialBoss parent) {
        guardOf = parent.getUUID();
        seenParentAt(parent.blockPosition());
    }

    /** The boss it guards, or null. */
    @Nullable
    public UUID guardOf() {
        return guardOf;
    }

    /**
     * The boss it guards if that is alive and loaded in this level, else null (always null on a client): a minion's rule
     * for its boss ({@link BossMinion#boss}). Its hits read it ({@link #damageFactor}).
     */
    @Nullable
    public CelestialBoss parent() {
        if (guardOf == null || !(level() instanceof ServerLevel s)) return null;
        return s.getEntity(guardOf) instanceof CelestialBoss p && p.isAlive() && !p.isRemoved() ? p : null;
    }

    /**
     * Its hits' multiplier: its own ({@link CelestialBoss#damageFactor}: the sentinel_construct section's tuning at its own
     * tier, I for a guard, and as a minor boss no gear scaling), times, as a guard, its Colossus's tier's damage
     * ({@link com.celestialascent.boss.ascension.AscensionTier#damage}; B2a, the coordinator's decision on Task 23). A guard
     * is an add: like a minion ({@link BossMinion#damageFactor}) it hits at its boss's tier, and like every add it takes
     * neither the tier's health nor its reinforcements. The tier is read from the Colossus at each hit and never kept on the
     * guard: its own tier stays I, so it records no win, pays nothing and shows no numeral on its bar. Its Colossus not
     * loaded (unloaded, or gone before its next check, {@link #checkParent}): tier I, as a minion falls back to its boss's
     * type. Every hit of its own goes through here ({@link #strike}); the one-shot cap takes it by the Sentinel's row.
     * Server side, as damage is.
     */
    @Override
    public double damageFactor() {
        CelestialBoss p = parent();
        return p == null ? super.damageFactor() : super.damageFactor() * p.activeTier().damage();
    }

    /**
     * Starts no attack (and answers no hidden target) for the next {@code ticks} ticks: its parent's stage-change scene,
     * during which the parent is untouchable and does nothing. Saved.
     */
    public void holdAttacks(int ticks) {
        attacksFrom = Math.max(attacksFrom, level().getGameTime() + ticks);
    }

    private boolean holding() {
        return level().getGameTime() < attacksFrom;
    }

    /** No attack can start while it holds its attacks ({@link #holdAttacks}): the AI's picks and its rules all ask here. */
    @Override
    public boolean canStart(BossAttack a, LivingEntity target) {
        return !holding() && super.canStart(a, target);
    }

    private void seenParentAt(BlockPos pos) {
        guardOfPos = pos.immutable();
        parentMissed = 0;
    }

    /**
     * Every {@link BossMinion#BOSS_CHECK_TICKS} ticks, as a minion checks its boss: its parent alive and loaded keeps it
     * (and where the parent stands is remembered); a parent there but dead or dying (it was out of reach as the parent
     * died, or the parent was loaded mid-death) makes it die with it; a parent not found makes it leave quietly
     * (discarded) at once if the 3x3 chunks around where the parent was have their entities loaded (the parent is gone
     * for good), else (after a restart, the parent's chunk not loaded yet) on the {@link BossMinion#MAX_MISSED_CHECKS}th
     * miss in a row. A chunk unload never kills it: both are saved, and whichever loads first waits.
     */
    private void checkParent() {
        if (!(level() instanceof ServerLevel s)) return;
        Entity e = s.getEntity(guardOf);
        if (e instanceof CelestialBoss parent && !parent.isRemoved()) {
            if (parent.isDeadOrDying()) dieWithParent();
            else seenParentAt(parent.blockPosition());
            return;
        }
        if (guardOfPos == null || EnderColossus.entitiesLoadedAround(s, guardOfPos) || ++parentMissed >= BossMinion.MAX_MISSED_CHECKS) {
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved() || isDeadOrDying()) return;
        if (tickCount % CRACKLE_EVERY == 0 && !inScene()) crackle();
        if (guardOf != null && tickCount % BossMinion.BOSS_CHECK_TICKS == 0) checkParent();
    }

    /** Ticks between two of its idle crackles ({@link #crackle}). */
    private static final int CRACKLE_EVERY = 37;
    /** Points on its frame an idle crackle may jump between (model pixels: shoulders, masts, chest, core). */
    private static final Vec3[] CRACKLE_AT = {new Vec3(13, 34, -2), new Vec3(-13, 34, -2), new Vec3(5, 42, 6), new Vec3(-5, 42, 6),
            new Vec3(0, 30, -8), new Vec3(0, 22.5, -4.8)};

    /** Its ambient: now and then a short violet arc jumps across its frame (instead of vanilla's portal squares). */
    private void crackle() {
        int a = random.nextInt(CRACKLE_AT.length), b = (a + 1 + random.nextInt(CRACKLE_AT.length - 1)) % CRACKLE_AT.length;
        fx(Fx2.arc(modelPoint(CRACKLE_AT[a]), modelPoint(CRACKLE_AT[b]), 4).color(VIOLET).width(0.2).inner(0.04));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("PylonBases", new LongArrayTag(pylonBases.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.put("MarkedPylons", new LongArrayTag(markedPylons.stream().mapToLong(BlockPos::asLong).toArray()));
        if (shieldUntil > 0) tag.putLong("ShieldUntil", shieldUntil);
        if (guardOf != null) {
            tag.putUUID("GuardOf", guardOf);
            if (level() instanceof ServerLevel s && s.getEntity(guardOf) instanceof CelestialBoss parent && parent.isAlive()) {
                seenParentAt(parent.blockPosition()); // where it is now, not at the last check
            }
            if (guardOfPos != null) tag.put("GuardOfPos", NbtUtils.writeBlockPos(guardOfPos));
        }
        if (attacksFrom > 0) tag.putLong("AttacksFrom", attacksFrom);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        pylonBases.clear();
        markedPylons.clear();
        for (long p : tag.getLongArray("PylonBases")) pylonBases.add(BlockPos.of(p));
        for (long p : tag.getLongArray("MarkedPylons")) markedPylons.add(BlockPos.of(p));
        shieldUntil = tag.getLong("ShieldUntil");
        guardOf = tag.hasUUID("GuardOf") ? tag.getUUID("GuardOf") : null;
        guardOfPos = null;
        parentMissed = 0;
        NbtUtils.readBlockPos(tag, "GuardOfPos").ifPresent(this::seenParentAt);
        attacksFrom = tag.getLong("AttacksFrom");
    }

    /**
     * The timings its clips are made to beyond each attack's windows (sentinel_construct_anims.py reads them): the
     * sight lines' flare, the sweep's and the overload's turns, the mortar's launches and landings, the charge's dash, the
     * repair's channel and its pose, the moments of the intro and death clips the server times its effects to
     * ({@link #onIntro}, {@link #deathFx}) and where the death's short circuits flash.
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        exportWalk(x);
        x.point("repair_right", REPAIR_RIGHT);
        x.point("repair_left", REPAIR_LEFT);
        x.point("repair_core", REPAIR_CORE);
        for (int k = 0; k < DEATH_SHORT_AT.size(); k++) x.point("death_short_" + DEATH_SHORT_PARTS.get(k), DEATH_SHORT_AT.get(k));
        x.beat("attack.laser", "flare", attack("laser").impactTick() - SIGHT_FLARE);
        x.beat("attack.tracking_laser", "flare", attack("tracking_laser").impactTick() - SIGHT_FLARE);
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
        x.beat("intro", "surges", INTRO_SURGE_1, INTRO_SURGE_2);
        x.beat("intro", "online", INTRO_ONLINE);
        x.beat("death", "shorts", DEATH_SHORTS.stream().mapToInt(Integer::intValue).toArray());
        x.beat("death", "overload", DEATH_OVERLOAD);
    }

    // ------------------------------------------------------------------ animations, intro and death

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * The intro, in step with its clip ({@link #sceneTickOf}): it stands powered down; a crackle of sparks at its chest on
     * each power surge, and as it comes online a ring of light round its feet. Scheduled to run unless it was removed, so
     * one killed mid-intro still comes online; the veterans' short intro gets the same, well before it ends.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        playSound(SoundEvents.BEACON_DEACTIVATE, 1.5f, 0.6f);
        for (int surge : new int[]{INTRO_SURGE_1, INTRO_SURGE_2}) {
            laterUnlessRemoved(sceneTickOf(com.celestialascent.boss.BossScene.INTRO, surge), () -> {
                // A surge crackles across its chest, shoulder to shoulder, through its core.
                Vec3 c = modelPoint(new Vec3(0, 30, -8));
                fx(Fx2.arc(modelPoint(new Vec3(11, 33, -6)), c, 5).color(VIOLET));
                fx(Fx2.arc(c, modelPoint(new Vec3(-11, 33, -6)), 5).color(VIOLET));
                s.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 6, 0.3, 0.3, 0.2, 0.08);
                playSound(SoundEvents.BEACON_POWER_SELECT, 1.2f, 0.6f);
            });
        }
        laterUnlessRemoved(introOnlineTick(), () -> {
            // Online: a ring of its light runs out round its feet and a shell of it swells low and pops.
            Vec3 feet = floor(position());
            fx(Fx2.pool(feet, 2.6 * stageSize(), 18).inner(1.7 * stageSize()).material(Fx2.Material.LIGHT).color(VIOLET));
            fx(Fx2.dome(feet, 2.0 * stageSize(), 10).height(0.9).material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND));
            playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.0f);
        });
    }

    /** The INTRO tick on which it comes online: the clip's {@link #INTRO_ONLINE}, shown {@link #clipLag()} ticks behind. */
    public int introOnlineTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_ONLINE);
    }

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body): sparks as the blow lands, a
     * short circuit at each part that breaks loose (a crackle of sparks and a wisp of smoke just outside the body), and
     * as its core overloads a burst of violet light with pieces of its armour flying off ({@link #deathOverloadTick()}).
     * Each on the tick the clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // Worked out once as the death begins (the scene's speed is fixed for the whole scene).
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 c = modelPoint(new Vec3(0, 32, -9));
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 8, 0.3, 0.3, 0.3, 0.1);
            playSound(SoundEvents.IRON_GOLEM_DAMAGE, 1.5f, 0.6f);
        }
        for (int k = 0; k < beats.shorts().length; k++) {
            if (deathTime != beats.shorts()[k]) continue;
            Vec3 p = modelPoint(DEATH_SHORT_AT.get(k));
            // The short: an arc crackling from the part that breaks loose down into the body.
            fx(Fx2.arc(p, modelPoint(REPAIR_CORE), 6).color(VIOLET));
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 10, 0.2, 0.2, 0.2, 0.12);
            playSound(SoundEvents.FIRE_EXTINGUISH, 0.8f, 1.4f + 0.1f * k);
            playSound(SoundEvents.BEACON_DEACTIVATE, 0.8f, 1.6f - 0.15f * k);
        }
        if (deathTime == beats.overload()) {
            // Its core overloads: a bubble of violet light bursts from it, its armour plates (purpur, obsidian, crying
            // obsidian) fly off on arcs and clatter down round it, sparks.
            Vec3 mid = position().add(0, 1.2, 0), feet = floor(position());
            fx(Fx2.dome(mid.subtract(0, 1.6, 0), 1.6, 12).with(Fx2.SPHERE).height(1.6).material(Fx2.Material.LIGHT).color(VIOLET)
                    .with(Fx2.NO_BAND));
            int[] tints = {PURPUR_TINT, OBSIDIAN_TINT, SHELL_TINT};
            for (int k = 0; k < tints.length; k++) {
                fx(Fx2.debris(mid, feet, 4.2, Fx2.Piece.ARMOR, 70).count(5).height(2.2).inner(0.42).color(tints[k]).seed(31L * (k + 1)));
            }
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, mid.x, mid.y, mid.z, 16, 0.6, 0.6, 0.6, 0.25);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.2f);
            playSound(SoundEvents.BEACON_DEACTIVATE, 2f, 0.5f);
        }
    }

    /** The DEATH tick of the core's overload (the clip's {@link #DEATH_OVERLOAD} + 1), in either mode. */
    public int deathOverloadTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.DEATH, DEATH_OVERLOAD + 1);
    }

    /** The DEATH ticks of the death clip's beats: the blow (clip tick 2), each short circuit (2 after its tick), the overload. */
    private record DeathBeats(int blow, int[] shorts, int overload) {
        static DeathBeats of(SentinelConstruct c) {
            int[] shorts = new int[DEATH_SHORTS.size()];
            for (int k = 0; k < shorts.length; k++) shorts[k] = c.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, DEATH_SHORTS.get(k) + 2);
            return new DeathBeats(c.sceneTickOf(com.celestialascent.boss.BossScene.DEATH, 2), shorts, c.deathOverloadTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;
}
