package com.celestialascent.abyss;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.SpreadingRings;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.empire.EmpireFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Void Sovereign (3,000 HP), the final boss, deep in the Abyss, on the 2.0 framework.
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: void_cleave (a sweep before it), void_meteors (crying obsidian falls on circles round everyone near),
 *       black_hole (a vortex that pulls everyone round it in: walk out of it), abyssal_rend (a long wedge of void before
 *       it), shadow_step (the gap closer: it steps out of the shadows behind its target and cleaves), void_snare
 *       (anti-air: a chain of void drags a flier down, grounded);</li>
 *   <li>stage 2 adds wraith_call (its Void Wraiths, at most {@link #wraithCap()}), collapse (the ground caves in under
 *       everyone near) and void_chains (up to three chained to it for 4 s: farther than 8 blocks yanks them back and
 *       hurts); the combo shadow_rend chains shadow_step, void_cleave and abyssal_rend;</li>
 *   <li>stage 3 adds unmaking (the ultimate: it blinks onto four players in turn, a blast each, hurting one at most
 *       {@link #UNMAKING_HITS} times) and abyssal_throne (the floor crumbles into the void in rings from the outside in
 *       for 20 s, then comes back ring by ring: stand near it on what remains).</li>
 * </ul>
 * Its arena is a cave of the Abyss: every spot it steps to and every zone stands on real ground (no-ground fallback: the
 * spot or zone is left out, rule 4.8), and the floor crumbles only where the drop is one block (never into a cave under
 * it). Its legs hang from "body": the flinch tilts the torso. Its minions are its own Void Wraiths (not boss minions:
 * {@link #minionsOnStageChange} false); every effect of its spares them ({@link #isAlly}) and they leave with it. A hidden
 * target is answered with shadow_step, or a plain step out of the shadows next to it.
 */
public class VoidSovereign extends CelestialBoss {

    // ---- real effects (Fx 2.0, stage c) ----
    /** Its violet: the void's glow round its chains and beams, its rims (the guide's Void colour). */
    public static final int VIOLET = 0xB06BFF;
    /** Crying obsidian, for its meteors' shards and its crown's (debris armour pieces tint). */
    private static final int CRYING = 0x4A1C7A;
    /**
     * Its chains of void: a pulsing beam of void (a dark core in a violet glow: glow and core) with a violet arc crackling
     * along it (its glow and core), so a chain reads by day and in the dark Abyss; the snare's flare (glow, core) and its
     * strike (a beam of void: glow and core); the darkness round it in stage 3 (radius, height, density: the fog it wraps a
     * player in stays capped).
     */
    public static final double CHAIN_GLOW = 0.34, CHAIN_CORE = 0.13, CHAIN_ARC = 0.3, CHAIN_ARC_CORE = 0.06;
    public static final double SNARE_FLARE_GLOW = 0.5, SNARE_FLARE_CORE = 0.2, SNARE_GLOW = 0.4, SNARE_CORE = 0.14;
    public static final double DARK_RADIUS = 11, DARK_HEIGHT = 8, DARK_DENSITY = 1.1;
    /** Ticks an instant beam is started in the past (past its shoot-out and swell: {@link EmpireFx#INSTANT}). */
    public static final int INSTANT = EmpireFx.INSTANT;
    /**
     * void_cleave's blade: a beam of void (glow, core) sweeping the cone over {@code BLADE_SWEEP} ticks from its impact,
     * {@code BLADE_HEIGHT} over the ground, the crescent's sheets of void rising behind it as its trail.
     */
    public static final double BLADE_GLOW = 0.42, BLADE_CORE = 0.16, BLADE_HEIGHT = 1.1;
    public static final int BLADE_SWEEP = 4;
    /**
     * void_meteors as drawn: a ball of void (radius) falling on a slant from {@code METEOR_SLANT} blocks off its spot
     * ({@code METEOR_HEIGHT} up), a beam of void behind it ({@code METEOR_TAIL} ticks of its path, glow and core).
     */
    public static final double METEOR_BODY = 0.9, METEOR_HEIGHT = 24, METEOR_SLANT = 7, METEOR_TRAIL_GLOW = 0.6, METEOR_TRAIL_CORE = 0.22;
    public static final int METEOR_TAIL = 4;
    /**
     * The throne's open trenches' rim: a ring of void along their inner edge, a little over the ground, drawn as
     * {@code RIM_SEGMENTS} beams of void (glow, core) re-aimed onto the edge as the rings crumble and come back; a short
     * violet arc crackling over the edge every {@code RIM_CRACKLE} ticks.
     */
    public static final int RIM_SEGMENTS = 12, RIM_CRACKLE = 9;
    public static final double RIM_GLOW = 0.24, RIM_CORE = 0.08;
    /** A rift it steps through (an upright swirling disc of void): radius and ticks; a wraith's is smaller. */
    public static final double RIFT_SHEET = 1.8, WRAITH_RIFT = 0.8;
    public static final int RIFT_SHEET_TICKS = 18;

    // ---- void_cleave ----
    /** void_cleave: the reach and half angle of its sweep before it, and its damage (1.x: 26, Wither II 5 s, a push). */
    public static final double CLEAVE_REACH = 6.5;
    public static final float CLEAVE_HALF_ANGLE = 70, CLEAVE_DAMAGE = 26;
    private static final int CLEAVE_WINDUP = 16;

    // ---- void_meteors ----
    /** void_meteors: each meteor's circle and damage, how many fall, how often they are launched and how long they fall. */
    public static final double METEOR_RADIUS = 3;
    /** How high a meteor's and an Unmaking blast's shells of void rise (blocks): tall enough to read as rims of void. */
    public static final double METEOR_SHELL = 2.5, UNMAKING_SHELL = 3.2;
    public static final float METEOR_DAMAGE = 18;
    public static final int METEOR_COUNT = 7, METEOR_EVERY = 6, METEOR_FALL = 20;
    /** Least ticks between two meteors that land on one creature in a run: each one that lands lands in full (trap 1). */
    public static final int METEOR_GAP = 12;
    private static final int METEOR_WINDUP = 12;

    // ---- black_hole ----
    /** black_hole: how far its pull reaches, its core (the damage circle) and how high over the ground the vortex hangs. */
    public static final double HOLE_PULL_RADIUS = 14, HOLE_CORE = 2.2, HOLE_HEIGHT = 1.5;
    /**
     * Its pull a tick, toward the vortex: {@code HOLE_PULL_MIN + HOLE_PULL_GAIN * (reach - distance)}, 0.03 at its edge
     * to 0.072 at its middle. Trap 10: a player's server velocity settles at p * 0.546 / (1 - 0.546) = 1.2 p, at most
     * 0.087, below a walker's own 0.098: everyone can walk out of it (slowly near the core), no one who stands still can.
     */
    public static final double HOLE_PULL_MIN = 0.03, HOLE_PULL_GAIN = 0.003;
    /**
     * A pulse of its core, damage over time (B1 balance, rule R3, as {@link #THRONE_DAMAGE}): min(8, floorTo(0.5 x 19 - 1,
     * 0.5)) = 8, at most one pulse of its damage over time a victim every {@link #DOT_GATE} ticks.
     */
    public static final float HOLE_DAMAGE = 8;
    /**
     * Ticks between the core's pulses (1.x: every 5, so damage immunity ate every second one). Since B1 a victim takes at
     * most one pulse of its damage over time every {@link #DOT_GATE} ticks ({@link #dotStrike}), so one standing in the
     * core is hurt on its pulses 0, 24 and 48; one who steps in is hurt within 12 ticks.
     */
    public static final int HOLE_EVERY = 12;
    private static final int HOLE_WINDUP = 14, HOLE_ACTIVE = 60;

    // ---- abyssal_rend ----
    public static final double REND_REACH = 15;
    public static final float REND_HALF_ANGLE = 30, REND_DAMAGE = 20;
    private static final int REND_WINDUP = 20;

    // ---- shadow_step ----
    /** shadow_step: how far behind its target it steps out, its cleave there (a cone toward the target) and its damage. */
    public static final double STEP_BEHIND = 2.5, STEP_REACH = 5;
    public static final float STEP_HALF_ANGLE = 60, STEP_DAMAGE = 20;
    /** The windup tick on which it steps out of the shadows (its cleave lands on the impact, STEP_WINDUP). */
    public static final int STEP_AT = 8;
    private static final int STEP_WINDUP = 14;

    // ---- void_snare ----
    public static final double SNARE_RANGE = 40;
    public static final float SNARE_DAMAGE = 12;
    private static final int SNARE_WINDUP = 12, SNARE_ACTIVE = 6;

    // ---- wraith_call ----
    /** Most of its Void Wraiths alive at once (as the framework's cap of boss minions), at tiers I to III. */
    public static final int WRAITH_CAP = 4;
    private static final int WRAITH_WINDUP = 15;
    /**
     * Ticks a wraith of its own that is not loaded (an unload) still counts toward the cap (it reports back within
     * CHECK_TICKS). The clock starts at the first {@code wraiths()} call that misses it, not at the unload, so the grace
     * can run longer than this; that errs toward the cap (never one over it).
     */
    public static final int WRAITH_GRACE = 2 * VoidWraith.CHECK_TICKS;

    /** {@link #WRAITH_CAP} at its tier (x1.5 from tier IV on, B2a): the most of its wraiths at once. */
    public int wraithCap() {
        return scaledCap(WRAITH_CAP);
    }

    // ---- collapse ----
    /** collapse: whom it reaches, the circle under each and its damage; the ground in it caves in for COLLAPSE_HOLD ticks. */
    public static final double COLLAPSE_REACH = 30, COLLAPSE_RADIUS = 2.5;
    public static final float COLLAPSE_DAMAGE = 12;
    public static final int COLLAPSE_MAX = 6, COLLAPSE_HOLD = 200;
    private static final int COLLAPSE_WINDUP = 25;
    public static final String COLLAPSE_TAG = "collapse";
    /**
     * How far below the ground it is measured from a floor may lie and still crumble: less than a block, so a column
     * one lower (an open pit, a natural hole) is left and no drop is ever two deep.
     */
    public static final double CRUMBLE_BELOW = 0.5;

    // ---- void_chains ----
    /** void_chains: how many it chains, from how far, how long; farther than CHAIN_LENGTH yanks a victim back and hurts. */
    public static final int CHAINS_MAX = 3, CHAIN_TICKS = 80;
    public static final double CHAIN_REACH = 16, CHAIN_LENGTH = 8;
    public static final float CHAIN_DAMAGE = 10;
    /** Least ticks between two yanks of one victim (each one's hit lands: trap 1). */
    public static final int CHAIN_GAP = 20;
    private static final int CHAIN_WINDUP = 16;

    // ---- unmaking ----
    /** unmaking: its blast's circle and damage; how many blinks, how often, and when it appears and blasts in each. */
    public static final double UNMAKING_RADIUS = 5;
    /** A blast, a single hit: within half and twice its typical hit (B1, rule R1; docs/bosses2/BALANCE.md). */
    public static final float UNMAKING_DAMAGE = 22;
    public static final int UNMAKING_BLINKS = 4, UNMAKING_EVERY = 18, UNMAKING_APPEAR = 6, UNMAKING_BLAST = 14;
    private static final int UNMAKING_WINDUP = 20;
    /**
     * The most one Unmaking may deal one player, base damage (B1 balance, rule R2 for an ultimate: 3.5 typical hits,
     * floorTo(3.5 x 19, 0.5)); it deals whole blasts only, so {@link #UNMAKING_HITS} of them.
     */
    public static final float UNMAKING_PLAYER_BUDGET = 66.5f;
    /**
     * B1 balance, rule R2 for an ultimate: one Unmaking deals each player at most 3.5 typical hits, in whole blasts (rule
     * R1). It hurts a creature at most this often in one cast (floor(UNMAKING_PLAYER_BUDGET / UNMAKING_DAMAGE): 3), and
     * aims no blink at one it has hurt that often ({@link #unmakingBlink}). At {@link #UNMAKING_BLINKS} or more it never
     * binds.
     */
    public static final int UNMAKING_HITS = (int) Math.floor(UNMAKING_PLAYER_BUDGET / UNMAKING_DAMAGE + 1e-9);

    // ---- abyssal_throne ----
    /**
     * abyssal_throne: the floor from {@code THRONE_INNER} to {@code THRONE_OUTER} blocks round where it stood crumbles in
     * rings of {@code THRONE_RING}, the outermost first, one every {@code THRONE_STEP} ticks after a warning of
     * {@code THRONE_WARN} (the last 400 ticks in: 20 s); {@code THRONE_HOLD} ticks after the last (from tier IV on
     * longer: {@link #throneHold()}), the rings come back
     * one every {@code THRONE_RESTORE_EVERY} ticks, the innermost first. Standing where it crumbled hurts every
     * {@code THRONE_PULSE} ticks.
     */
    public static final int THRONE_OUTER = 18, THRONE_INNER = 6, THRONE_RING = 2;
    public static final int THRONE_RINGS = (THRONE_OUTER - THRONE_INNER) / THRONE_RING;
    public static final int THRONE_WARN = 40, THRONE_STEP = 72, THRONE_HOLD = 40, THRONE_RESTORE_EVERY = 20, THRONE_PULSE = 20;
    /** The throne's whole span at tier I: from its impact to the tick after its outermost ring is back (541). */
    public static final int THRONE_SPAN = THRONE_WARN + (THRONE_RINGS - 1) * THRONE_STEP + THRONE_HOLD
            + (THRONE_RINGS - 1) * THRONE_RESTORE_EVERY + 1;
    /**
     * B1 balance, rule R3: everything it deals one player over time (the throne band, the black hole's core, and Wither
     * II's 1 a second from its meteors and cleave), together at most half its typical hit a second. A pulse is
     * min(8, floorTo(0.5 x 19 - 1, 0.5)) = 8, and its damage over time hurts a victim at most once every
     * {@link #DOT_GATE} ticks: 8 + 1 = 9 a second (docs/bosses2/BALANCE.md).
     */
    public static final float THRONE_DAMAGE = 8;
    private static final int THRONE_WINDUP = 30;
    public static final String THRONE_TAG = "throne";
    /**
     * B1 balance, rule R3: its damage over time (the throne band, the black hole's core) hurts a victim at most once in
     * this many ticks, whichever of them it stands in ({@link #dotStrike}). One second, so with Wither II's 1 a second a
     * victim takes at most 8 + 1 = 9 a second of it, under half its typical hit (9.5).
     */
    public static final int DOT_GATE = 20;
    /** How often the crumbled floor's warning zone is shown again (ticks; each lives one tick longer: Telegraph.moving). */
    private static final int THRONE_ZONE_EVERY = 5;
    /**
     * After a load, the least ticks a ring put back in the schedule must stay open before it comes back (at most its own
     * time in the schedule, so a ring on time always crumbles); one that would be open for less is skipped.
     */
    public static final int THRONE_MIN_OPEN = 60;

    // ---- scene clips (tools/art/bosses/void_sovereign_anims.py reads these through the timings file) ----
    /**
     * "intro" (clip ticks): it kneels as it forms out of the void, the crown's shards lying round it; they rise into its
     * crown from {@code INTRO_RISE}, its chest star kindles on {@code INTRO_IGNITE} (at {@link #INTRO_STAR}), it stands on
     * {@code INTRO_STAND} and roars on {@code INTRO_ROAR}. The clip shows {@link #clipLag} (6) ticks behind the scene, so
     * it shows standing on INTRO tick {@code sceneTickOf(INTRO, INTRO_STAND)} = 39, before the veterans' 40-tick cut.
     */
    public static final int INTRO_RISE = 6, INTRO_IGNITE = 22, INTRO_STAND = 33, INTRO_ROAR = 70;
    /** Where its chest star is as it kindles in the intro (model pixels, on the clip's {@link #INTRO_IGNITE}; measured). */
    public static final Vec3 INTRO_STAR = new Vec3(0.0, 45.9, -10.5);
    /** "phase2" / "phase3" (clip ticks): the void surges through it, its arms flung wide. */
    public static final int PHASE2_SURGE = 16, PHASE3_SURGE = 16;
    /**
     * "death" (clip ticks, 140, held): the blow rocks it; the halo breaks on {@code DEATH_HALO} and the crown's shards fall
     * round it; it is on its knees by {@code DEATH_KNEEL}; its star flares and implodes on {@code DEATH_COLLAPSE} (at
     * {@link #DEATH_STAR}), the body held still under the flash for its first two ticks in either mode (the plain death
     * plays the clip 1.75 times faster), then arched back slowly enough that its star stays inside the flash for as long
     * as the flash lasts ({@link #DEATH_FLASH_TICKS}), in either mode; it fades by {@code DEATH_FADE}.
     */
    public static final int DEATH_HALO = 30, DEATH_KNEEL = 62, DEATH_COLLAPSE = 96, DEATH_FADE = 128;
    /**
     * Where its chest star is as it implodes in the death (model pixels, on the clip's {@link #DEATH_COLLAPSE}; measured, and
     * held there while the flash's first two ticks show, in both modes: void_sovereign_anims.py's star_point_check).
     */
    public static final Vec3 DEATH_STAR = new Vec3(0.6, 43.7, -13.5);

    // ---- per-run state (fields set in onStart, rule 4.16) ----
    private Vec3 aimDir = Vec3.ZERO;
    private Telegraph aimZone;
    private Vec3 stepSpot;
    private Vec3 holeGround;
    private Telegraph holeCore;
    /** void_meteors: the creatures a meteor of this run landed on, and when (made in its onImpact, kept by its later()s). */
    private Map<LivingEntity, Long> meteorHits = new HashMap<>();
    /**
     * The running Unmaking's blasts that landed, per creature ({@link #UNMAKING_HITS}): made anew as each cast starts
     * (its onStart) and kept by that cast's blinks and their later()s.
     */
    private Map<UUID, Integer> unmade = new HashMap<>();
    /**
     * Its damage-over-time clock ({@link #DOT_GATE}, {@link #dotStrike}): a {@link com.celestialascent.boss.DotGate}, as the
     * First Ascendant's (B3a). Server side, pruned as it goes, not saved (after a reload one pulse may come a little early).
     */
    private final com.celestialascent.boss.DotGate dot = new com.celestialascent.boss.DotGate(DOT_GATE);
    private final List<Telegraph> collapseZones = new ArrayList<>();
    private final List<Chain> chains = new ArrayList<>();
    /** void_snare's chain (its beam and its arc), its flare and its strike; black_hole's vortex (its drawn rim is the pull's reach). */
    private Fx2.Handle snare = Fx2.Handle.NONE, snareArc = Fx2.Handle.NONE, snareFlare = Fx2.Handle.NONE, snareStrike = Fx2.Handle.NONE,
            hole = Fx2.Handle.NONE;
    private boolean snareStruck;
    /**
     * The throne's open trenches drawn as void (not saved: drawn again after a load): the void motes rising out of them
     * (their dark fog wraps whoever stands in them) from the innermost open ring out, the ring of void along their inner
     * edge, and the innermost ring they were made for; its stage-3 darkness (one volume, made again where it stands now once
     * it has moved off or runs low).
     */
    private Fx2.Handle trenchMotes = Fx2.Handle.NONE, darkFx = Fx2.Handle.NONE;
    private final List<Fx2.Handle> trenchRim = new ArrayList<>();
    private int trenchFor = -1;

    // ---- abyssal_throne (saved: it outlives the attack, and a reload) ----
    private long throneStart = -1;
    private BlockPos throneCentre;
    /**
     * The ground the rings crumble from, measured once as it starts ({@link #throneGround}): never again from its middle
     * column, which may sink after the start. NaN until measured (a throne saved before this was).
     */
    private double throneY = Double.NaN;
    /** Rings crumbled (bit k: ring k, 0 the outermost), and rings whose warning was shown (not saved). */
    private int throneCrumbled, throneWarned;
    /** The zone over the floor that is gone now (it hurts), or null. */
    @Nullable
    private Telegraph throneZone;
    /**
     * Game time each ring crumbles: its place in the schedule, or later after a load (a ring due while the Sovereign was
     * away gets a fresh warning first: {@link #rescheduleAfterLoad}); {@link #RING_SKIPPED}: not at all.
     */
    private final long[] ringDue = new long[THRONE_RINGS];
    private static final long RING_SKIPPED = Long.MAX_VALUE;
    /** Set by a load: the next throne tick reschedules the rings that were due while it was away. */
    private boolean throneLoaded;
    /** The crumbled floor's warning zone shown now, when it was made, and the innermost ring gone when it was. */
    @Nullable
    private WarningZone throneZoneShown;
    private long throneZoneAt;
    private int throneDeepest = -1;

    // ---- its Void Wraiths (saved: the cap counts them wherever they roam) ----
    private final Set<UUID> wraithIds = new LinkedHashSet<>();
    /** Its wraiths that are not loaded now, with the game time they were first missed ({@link #wraithCount}). Not saved. */
    private final Map<UUID, Long> wraithsMissing = new HashMap<>();

    public VoidSovereign(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 5000;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 3000).add(Attributes.ATTACK_DAMAGE, 24)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 25).add(Attributes.ARMOR_TOUGHNESS, 15)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 2.0);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign"); }
    /** Its legs hang from "body": the flinch tilts the torso, so the feet stay planted. */
    @Override public java.util.List<String> flinchBones() { return java.util.List.of("torso", "head"); }
    @Override public double baseMaxHealth() { return 3000; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.PURPLE; }
    /** No vanilla ambient particles (dust squares): a puff of void motes round it now and then instead ({@link #tick}). */
    @Override protected ParticleOptions ambientParticle() { return null; }
    /**
     * "main" blends 5 ticks, as every boss's: its halo and chest star spin on their own ({@link #spinningBones()}), so no
     * clip keys them and no blend can turn them back the long way (stage b keyed them in whole symmetry steps per clip,
     * which is why it had no blend). With the blend the stages have postures of their own.
     */
    @Override protected int animTransition() { return 5; }

    /** The halo (6-fold) and the chest star (2-fold) the same way round, each about its own z (they face forward). */
    private static final java.util.List<SpinningBone> SPINNING = java.util.List.of(
            new SpinningBone("halo", -0.75f, net.minecraft.core.Direction.Axis.Z),
            new SpinningBone("chest_star", -2.25f, net.minecraft.core.Direction.Axis.Z));

    @Override
    public java.util.List<SpinningBone> spinningBones() {
        return SPINNING;
    }

    /**
     * A slow, sovereign turn in stage 1, quicker with each stage and in an attack; surging through a stage change, held
     * back while it is exhausted, and racing as its star gutters and implodes in the death.
     */
    @Override
    public float spinSpeed(boolean moving) {
        if (scene() == com.celestialascent.boss.BossScene.DEATH) return 2.2f;
        if (isStaggered()) return 0.35f;
        if (scene() == com.celestialascent.boss.BossScene.TRANSITION) return 3.5f;
        if (scene() == com.celestialascent.boss.BossScene.INTRO) return 1.5f;
        return (1 + 0.6f * net.minecraft.util.Mth.clamp(phase(), 0, 2)) * (isAttacking() ? 1.6f : 1f);
    }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ------------------------------------------------------------------ the moveset

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 2 on: out of the shadows behind its target, the sweep, then the wedge of void.
        combos.add(BossCombo.of("shadow_rend", "shadow_step", "void_cleave", "abyssal_rend").phase(1).weight(10).cooldown(400).range(6, 30));
    }

    private void registerStageOne() {
        // It sweeps its blade of void through a wide arc before it.
        attacks.add(BossAttack.of("void_cleave").range(0, CLEAVE_REACH).cooldown(60).weight(14)
                .windup(CLEAVE_WINDUP).active(4).recovery(10)
                .onStart((b, t, i) -> {
                    aimDir = flatDir(position(), t.position());
                    aimZone = Telegraph.cone(floor(position()), aimDir, CLEAVE_HALF_ANGLE, CLEAVE_REACH);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aimDir)))
                .onImpact((b, t, i) -> {
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        if (strike(e, CLEAVE_DAMAGE)) e.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1), this);
                        safePush(e, new Vec3(aimDir.x * 1.2, 0.4, aimDir.z * 1.2));
                    }
                    crescent(floor(position()), aimDir, CLEAVE_HALF_ANGLE, CLEAVE_REACH);
                    playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 2f, 0.5f);
                }));

        // Crying obsidian falls from the dark onto a circle round everyone near, one every few ticks.
        attacks.add(BossAttack.of("void_meteors").range(0, 40).cooldown(110).weight(12)
                .windup(METEOR_WINDUP).active(METEOR_EVERY * (METEOR_COUNT - 1) + 4).recovery(METEOR_FALL).persists()
                .onStart((b, t, i) -> {
                    hint("void_meteors");
                    playSound(SoundEvents.WARDEN_ROAR, 1.5f, 0.6f);
                })
                .onImpact((b, t, i) -> {
                    meteorHits = new HashMap<>(); // this run's own record
                    meteor(t, 0);
                })
                .onTick((b, t, i) -> {
                    int k = i - b.currentAttack().impactTick();
                    if (k > 0 && k % METEOR_EVERY == 0 && k / METEOR_EVERY < METEOR_COUNT) meteor(t, k / METEOR_EVERY);
                })
                .onEnd((b, t, i) -> dropBeams())); // cut short: the meteors still falling go with it

        // A vortex of void opens at its target: it drags everyone round it in, and its core hurts.
        attacks.add(BossAttack.of("black_hole").range(0, 24).cooldown(160).weight(10)
                .windup(HOLE_WINDUP).active(HOLE_ACTIVE).recovery(12).persists()
                .onStart((b, t, i) -> {
                    double gy = ZoneGround.groundUnder(level(), t.getX(), t.getZ(), t.getY(), 6);
                    // On ground under its target; with none there (a drop), on its own ground: a pull centre always
                    // stands on ground (trap 12).
                    holeGround = Double.isNaN(gy) ? floor(position()) : new Vec3(t.getX(), gy, t.getZ());
                    holeCore = Telegraph.circle(holeGround, HOLE_CORE);
                    telegraph(holeCore);
                    // The pull's reach as a line round it (the core alone hurts: a filled disc would read as all of it hurting).
                    telegraphChannel(Telegraph.ring(holeGround, HOLE_PULL_RADIUS - 0.35, HOLE_PULL_RADIUS), HOLE_WINDUP + HOLE_ACTIVE + 1);
                    // The vortex: a whirlpool of void over the pull's reach turning into an eye as wide as its core, open by
                    // the time it pulls (its drawn rim is the pull's reach, holeRadius), closing after; and the hole itself,
                    // a sphere of void hanging over the eye while it pulls.
                    hole = attackFx(holeSpec(holeGround, HOLE_WINDUP + HOLE_ACTIVE + 12));
                    hint("black_hole");
                    playSound(SoundEvents.PORTAL_TRIGGER, 2f, 0.4f);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(holeCore.steady(), HOLE_ACTIVE);
                    attackFx(Fx2.dome(holeGround.add(0, HOLE_HEIGHT - 0.8, 0), 0.8, HOLE_ACTIVE + 2).with(Fx2.SPHERE).height(0.8)
                            .material(Fx2.Material.VOID));
                })
                .onTick((b, t, i) -> {
                    Vec3 c = holeGround.add(0, HOLE_HEIGHT, 0);
                    if (i % 4 == 0) sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 4, 1.2, 0.6, 1.2, 0.3);
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    pullTo(c);
                    if (k % HOLE_EVERY == 0) {
                        for (LivingEntity e : enemiesIn(holeCore)) dotStrike(e, HOLE_DAMAGE); // damage over time (B1, R3)
                    }
                    if (k % 20 == 0) playSound(SoundEvents.PORTAL_AMBIENT, 3f, 0.5f);
                })
                .onEnd((b, t, i) -> dropBeams()));

        // A wedge of void tears through the ground before it.
        attacks.add(BossAttack.of("abyssal_rend").range(0, REND_REACH).cooldown(100).weight(11)
                .windup(REND_WINDUP).active(4).recovery(16)
                .onStart((b, t, i) -> {
                    aimDir = flatDir(position(), t.position());
                    aimZone = Telegraph.cone(floor(position()), aimDir, REND_HALF_ANGLE, REND_REACH);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aimDir)))
                .onImpact((b, t, i) -> {
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        if (strike(e, REND_DAMAGE)) e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0), this);
                    }
                    rend(floor(position()), aimDir);
                    playSound(SoundEvents.WARDEN_SONIC_BOOM, 3f, 0.6f);
                }));

        // The gap closer: it sinks into the shadows and steps out behind its target, cleaving.
        attacks.add(BossAttack.of("shadow_step").gapCloser().range(6, 30).cooldown(90).weight(11)
                .windup(STEP_WINDUP).active(4).recovery(12)
                .when((b, t) -> isEnemy(t) && spotBehind(t, STEP_BEHIND) != null)
                .onStart((b, t, i) -> {
                    stepSpot = spotBehind(t, STEP_BEHIND);
                    if (stepSpot == null) {
                        abortAttack();
                        return;
                    }
                    aimDir = flatDir(stepSpot, t.position());
                    aimZone = Telegraph.cone(stepSpot, aimDir, STEP_HALF_ANGLE, STEP_REACH);
                    telegraph(aimZone);
                    hint("shadow_step");
                    shadowPuff(position());
                    shadowWisp(stepSpot);
                    riftAt(position(), t.position());
                    riftAt(stepSpot, t.position());
                    playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.5f, 0.8f);
                })
                .onTick((b, t, i) -> {
                    if (i == STEP_AT && !stepTo(stepSpot, stepSpot.add(aimDir))) abortAttack(); // checked again
                    else if (i > STEP_AT) holdFacing(position().add(aimDir));
                })
                .onImpact((b, t, i) -> {
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        if (strike(e, STEP_DAMAGE)) e.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), this);
                        safePush(e, new Vec3(aimDir.x * 0.6, 0.3, aimDir.z * 0.6));
                    }
                    crescent(floor(position()), aimDir, STEP_HALF_ANGLE, STEP_REACH);
                    playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 2f, 0.7f);
                }));

        // Anti-air: a chain of void lashes out at a flier and drags it down (grounded).
        attacks.add(BossAttack.of("void_snare").antiAir().range(0, SNARE_RANGE).cooldown(120).weight(10)
                .windup(SNARE_WINDUP).active(SNARE_ACTIVE).recovery(12)
                .when((b, t) -> airborne(t) && hasLineOfSight(t)) // never wasted through a wall
                .onStart((b, t, i) -> {
                    snareStruck = false;
                    snare = attackFx(chainBeam(chest(), middle(t), b.currentAttack().impactTick() + 2));
                    snareArc = attackFx(chainArc(chest(), middle(t), b.currentAttack().impactTick() + 2));
                    snareFlare = Fx2.Handle.NONE;
                    snareStrike = Fx2.Handle.NONE;
                    playSound(SoundEvents.CHAIN_PLACE, 2.5f, 0.5f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.void_snare").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    holdFacing(t.position());
                    Vec3 from = chest(), to = middle(t);
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) {
                        // The chain follows the flier; over the last 5 windup ticks a thicker beam of void swells along it.
                        snare.aim(from, to);
                        snareArc.aim(from, to);
                        if (i == SNARE_WINDUP - 5) snareFlare = attackFx(EmpireFx.voidBeam(from, to, SNARE_FLARE_GLOW, SNARE_FLARE_CORE, 7));
                        else snareFlare.aim(from, to);
                        return;
                    }
                    if (i == b.currentAttack().impactTick()) {
                        snareStrike = attackFx(EmpireFx.instant(this, EmpireFx.voidBeam(from, to, SNARE_GLOW, SNARE_CORE, b.currentAttack().activeTicks() + 6)
                                .with(Fx2.PULSE)));
                    } else {
                        snare.aim(from, to);
                        snareArc.aim(from, to);
                        snareFlare.aim(from, to);
                        snareStrike.aim(from, to);
                    }
                    if (i == b.currentAttack().impactTick() + b.currentAttack().activeTicks() - 1) snareStrike.stop(); // its window is over
                    // It strikes on the first ACTIVE tick that finds the flier in reach and in sight, once: the beam of
                    // void as drawn on it. The grounding is the move's point: it holds even when the flier's damage immunity
                    // swallows the damage.
                    if (snareStruck || !t.isAlive() || !isEnemy(t) || distanceTo(t) > SNARE_RANGE || !hasLineOfSight(t) || !EmpireFx.touches(snareStrike, t)) return;
                    snareStruck = true;
                    strike(t, SNARE_DAMAGE);
                    BossAi.groundTarget(this, t);
                    Vec3 c = t.position();
                    sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1, c.z, 6, 0.3, 1.2, 0.3, 0.3);
                    playSound(SoundEvents.CHAIN_BREAK, 2f, 0.5f);
                })
                .onEnd((b, t, i) -> dropBeams()));
    }

    private void registerStageTwo() {
        // Its Void Wraiths come out of the dark (at most wraithCap() of them at once: 4, at tier IV 6).
        attacks.add(BossAttack.of("wraith_call").phase(1).range(0, 40).cooldown(240).weight(8)
                .windup(WRAITH_WINDUP).active(4).recovery(11)
                .when((b, t) -> minionsEnabled() && wraithCount() < wraithCap())
                .onImpact((b, t, i) -> {
                    callWraiths(Math.min(2 + phase(), wraithCap() - wraithCount()), t);
                    playSound(SoundEvents.VEX_CHARGE, 3f, 0.5f);
                }));

        // The ground cracks under everyone near, then caves in.
        attacks.add(BossAttack.of("collapse").phase(1).range(0, COLLAPSE_REACH).cooldown(180).weight(9)
                .windup(COLLAPSE_WINDUP).active(4).recovery(11).persists()
                .onStart((b, t, i) -> {
                    collapseZones.clear();
                    for (LivingEntity e : collapseVictims(t)) {
                        double gy = collapseGround(e);
                        if (Double.isNaN(gy)) continue; // no ground under it: no zone there (rule 4.8)
                        Telegraph z = Telegraph.circle(new Vec3(e.getX(), gy, e.getZ()), COLLAPSE_RADIUS);
                        collapseZones.add(z);
                        telegraph(z);
                    }
                    hint("collapse");
                    playSound(SoundEvents.DEEPSLATE_BREAK, 3f, 0.4f);
                })
                .onTick((b, t, i) -> {
                    if (i % 5 != 0 || b.currentWindow() != BossAttack.Window.WINDUP) return;
                    for (Telegraph z : collapseZones) crackDust(z.origin(), COLLAPSE_RADIUS * 0.6, 6);
                })
                .onImpact((b, t, i) -> {
                    Set<LivingEntity> tried = new HashSet<>(); // one hit each, even where two circles overlap
                    for (Telegraph z : collapseZones) {
                        for (LivingEntity e : enemiesIn(z)) if (tried.add(e)) strikeHazard(e, COLLAPSE_DAMAGE);
                    }
                    // Its pits would deepen the throne's trenches (a drop of two, no way out): none while it runs.
                    boolean caveIn = !throneRunning();
                    for (Telegraph z : collapseZones) {
                        if (caveIn) caveIn(z.origin());
                        crackDust(z.origin(), COLLAPSE_RADIUS * 0.7, 12);
                        collapseFx(z.origin(), caveIn);
                    }
                    playSound(SoundEvents.DEEPSLATE_BRICKS_BREAK, 3f, 0.5f);
                }));

        // It chains up to three of them to it: whoever strays farther than CHAIN_LENGTH is yanked back and hurt.
        attacks.add(BossAttack.of("void_chains").phase(1).range(0, CHAIN_REACH).cooldown(300).weight(9)
                .windup(CHAIN_WINDUP).active(CHAIN_TICKS).recovery(12).persists()
                .when((b, t) -> isEnemy(t) && chainsLeaveAnAnswer() && !chainVictims(t).isEmpty())
                .onStart((b, t, i) -> {
                    for (Chain c : chains) c.drop();
                    chains.clear();
                    int life = b.currentAttack().duration() + 2;
                    for (LivingEntity e : chainVictims(t)) {
                        chains.add(new Chain(e, fx(chainBeam(chest(), middle(e), life)), fx(chainArc(chest(), middle(e), life))));
                    }
                    telegraphChannel(Telegraph.ring(floor(position()), CHAIN_LENGTH - 0.35, CHAIN_LENGTH), CHAIN_WINDUP + CHAIN_TICKS + 1);
                    hint("void_chains");
                    playSound(SoundEvents.CHAIN_PLACE, 3f, 0.4f);
                })
                .onImpact((b, t, i) -> {
                    // The chains lock; a chained flier is dragged down at once.
                    long now = level().getGameTime();
                    for (Chain c : chains) {
                        if (!chainHolds(c)) continue;
                        if (airborne(c.victim)) yank(c, now);
                    }
                    playSound(SoundEvents.CHAIN_HIT, 3f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    boolean locked = b.currentWindow() == BossAttack.Window.ACTIVE;
                    long now = level().getGameTime();
                    for (Chain c : chains) {
                        if (!chainHolds(c)) {
                            c.drop();
                            continue;
                        }
                        c.beam.aim(chest(), middle(c.victim));
                        c.arc.aim(chest(), middle(c.victim));
                        if (locked && horizontalDistance(c.victim) > CHAIN_LENGTH && now - c.lastYank >= CHAIN_GAP) yank(c, now);
                    }
                })
                .onEnd((b, t, i) -> {
                    for (Chain c : chains) c.drop();
                    chains.clear();
                }));
    }

    private void registerStageThree() {
        // The Unmaking: it blinks onto one of them after another, a blast of void each time; one cast hurts a creature at
        // most UNMAKING_HITS times (B1).
        attacks.add(BossAttack.of("unmaking").ultimate().phase(2).range(0, 40).cooldown(200).weight(10).mobile()
                .windup(UNMAKING_WINDUP).active(UNMAKING_EVERY * (UNMAKING_BLINKS - 1) + UNMAKING_BLAST + 2).recovery(20).persists()
                .onStart((b, t, i) -> {
                    unmade = new HashMap<>(); // the cast's budget: UNMAKING_HITS a creature
                    hint("unmaking");
                    playSound(SoundEvents.WITHER_SPAWN, 2f, 0.6f);
                })
                .onImpact((b, t, i) -> unmakingBlink(t, 0))
                .onTick((b, t, i) -> {
                    int k = i - b.currentAttack().impactTick();
                    if (k > 0 && k % UNMAKING_EVERY == 0 && k / UNMAKING_EVERY < UNMAKING_BLINKS) unmakingBlink(t, k / UNMAKING_EVERY);
                    if (b.currentWindow() == BossAttack.Window.WINDUP && i == 1) {
                        // the dark gathers round it: star dust rushing up through a column about it (it reads by day too)
                        attackFx(Fx2.stardust(floor(position()), 3.5, 6, b.currentAttack().impactTick() + 2).density(2).color(VIOLET).wind(0, 4, 0));
                    }
                    if (b.currentWindow() == BossAttack.Window.WINDUP && i % 3 == 0) {
                        // and violet arcs crackling up out of the ground round it into its chest, closer as the blink comes
                        double a = random.nextDouble() * Math.PI * 2, r = 3.4 - 1.6 * i / (double) b.currentAttack().impactTick();
                        attackFx(Fx2.arc(floor(position()).add(Math.cos(a) * r, 0.1, Math.sin(a) * r), chest(), 4).color(VIOLET));
                    }
                })
                .onEnd((b, t, i) -> dropBeams()));

        // The Abyssal Throne: the floor crumbles into the void in rings from the outside in, and comes back.
        attacks.add(BossAttack.of("abyssal_throne").phase(2).range(0, 24).cooldown(900).weight(8)
                .windup(THRONE_WINDUP).active(6).recovery(14).persists()
                .when((b, t) -> !throneRunning() && !Double.isNaN(ZoneGround.groundY(level(), getBlockX(), getBlockZ(), getY(), 6)))
                .onStart((b, t, i) -> {
                    hint("abyssal_throne");
                    playSound(SoundEvents.WARDEN_EMERGE, 2.5f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP && i % 4 == 0) crackDust(floor(position()), 3, 6);
                    if (b.currentWindow() == BossAttack.Window.WINDUP && i == 1) {
                        // the void wakes under it: a ring of it spreading round its feet as it calls the throne
                        attackFx(voidRing(floor(position()), 3.2, b.currentAttack().impactTick()));
                    }
                })
                .onImpact((b, t, i) -> startThrone())
                .onEnd((b, t, i) -> dropBeams()));
    }

    // ------------------------------------------------------------------ helpers: aim, pushes, fliers

    private Vec3 flatDir(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : d.normalize();
    }

    /** Its chest, where its chains leave it. */
    private Vec3 chest() {
        return position().add(0, getBbHeight() * 0.62, 0);
    }

    private static Vec3 middle(LivingEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.55, 0);
    }

    /**
     * Adds {@code push} to a creature's velocity, made safe as a whole ({@link SafePush#of}: shortened until it lands on
     * ground): the hit just before has set a knockback of its own, which would carry it on.
     */
    private static void safePush(LivingEntity e, Vec3 push) {
        e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(push)));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** A target its snare answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || (t == getTarget() && ai().airTicks() >= BossAi.HIGH_TICKS);
    }

    /**
     * black_hole's pull this tick toward the vortex {@code c}: horizontal, stronger toward its middle (see HOLE_PULL_MIN),
     * tuned on land; each victim gets {@link SafePush#walkablePull} of it, so it stays walkable on ice, in water and in
     * the air (a sprint-jump) too (trap 10).
     */
    private void pullTo(Vec3 c) {
        double reach = holeRadius();
        for (LivingEntity e : enemiesIn(c, reach)) {
            Vec3 to = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            double d = to.length();
            if (d < 0.3 || d > reach) continue;
            double p = SafePush.walkablePull(e, holePull(d));
            e.push(to.x / d * p, 0, to.z / d * p);
            e.hurtMarked = true; // a player's client gets the server's velocity
        }
    }

    /**
     * How far black_hole pulls now: its vortex's drawn rim ({@code Fx2Hits.funnelRadius} at its edge; open by the time it
     * pulls, closing after); its full {@link #HOLE_PULL_RADIUS} with no vortex drawn.
     */
    public double holeRadius() {
        if (!hole.running() || hole.spec() == null) return HOLE_PULL_RADIUS;
        return Fx2Hits.funnelRadius(hole.spec(), hole.age(), 1);
    }

    /** black_hole's vortex: a whirlpool of void on the ground as wide as its pull, its eye as wide as its core. */
    public static Fx2.Spec holeSpec(Vec3 ground, int ticks) {
        return Fx2.whirlpool(ground, HOLE_PULL_RADIUS, ticks).inner(HOLE_CORE).material(Fx2.Material.VOID).with(Fx2.COUNTER_CLOCKWISE)
                .with(Fx2.SHALLOW);
    }

    /** The black hole's pull a tick at {@code d} blocks from its middle (horizontally). */
    public static double holePull(double d) {
        return HOLE_PULL_MIN + HOLE_PULL_GAIN * Math.max(0, HOLE_PULL_RADIUS - d);
    }

    /** Where it sinks into the shadows: a column of void motes rushing up over its body as it goes. */
    private void shadowPuff(Vec3 at) {
        fx(Fx2.motes(at, 1.3, 3.4, 20).density(2).wind(0, 2.6, 0));
    }

    /**
     * Where it comes out of the shadows (and, as a shadow_step starts, where it will): a pool of shadow and a low wisp of
     * void motes round its feet, so its body shows through them at the impact that follows.
     */
    private void shadowWisp(Vec3 at) {
        fx(Fx2.motes(at, 1.8, 0.9, 16).density(1.6).wind(0, 0.5, 0));
        fx(Fx2.pool(at, 2.2, 14).material(Fx2.Material.VOID)); // a pool of shadow round its feet
    }

    private void crackDust(Vec3 at, double spread, int n) {
        BlockState under = level().getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
        if (under.isAir()) under = Blocks.DEEPSLATE.defaultBlockState();
        sl().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x, at.y + 0.1, at.z, n, spread, 0.05, spread, 0.1);
    }

    // ------------------------------------------------------------------ shadow steps (shadow_step, unmaking, hiding)

    /**
     * Where it can step out of the shadows {@code back} blocks behind {@code who} (its back to where it looks), else at
     * one of the spots round it: on ground from 2 blocks above to 3 below {@code who}'s feet (never over a drop),
     * with room for its whole body, within its home leash; null without one.
     */
    @Nullable
    private Vec3 spotBehind(LivingEntity who, double back) {
        Vec3 behind = Vec3.directionFromRotation(0, who.getYRot()).scale(-1);
        for (double turn : new double[]{0, 40, -40, 80, -80, 130, -130, 180}) {
            Vec3 dir = behind.yRot((float) Math.toRadians(turn));
            double r = Math.max(back, getBbWidth() / 2 + who.getBbWidth() / 2 + 0.6); // never inside its victim
            Vec3 at = standSpot(who.getX() + dir.x * r, who.getZ() + dir.z * r, who.getY());
            if (at != null) return at;
        }
        return null;
    }

    /** A spot within 3 blocks of {@code who} (random, a few tries) where it can stand: unmaking's blinks. */
    @Nullable
    private Vec3 spotNear(LivingEntity who) {
        for (int k = 0; k < 8; k++) {
            double a = random.nextDouble() * Math.PI * 2, r = 1.5 + random.nextDouble() * 1.5;
            Vec3 at = standSpot(who.getX() + Math.cos(a) * r, who.getZ() + Math.sin(a) * r, who.getY());
            if (at != null) return at;
        }
        return null;
    }

    /** It can stand at (x, z): ground near {@code nearY} (2 above to 3 below), room for its body, within its leash. */
    @Nullable
    private Vec3 standSpot(double x, double z, double nearY) {
        Vec3 home = Vec3.atBottomCenterOf(home());
        if (Math.hypot(x - home.x, z - home.z) > HOME_LEASH - 4) return null;
        double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), nearY, 6);
        if (Double.isNaN(gy)) return null;
        Vec3 at = new Vec3(x, gy, z);
        AABB box = getDimensions(getPose()).makeBoundingBox(at);
        return level().noCollision(this, box) ? at : null;
    }

    /**
     * Steps out of the shadows at a planned spot, facing {@code look}: smoke where it was, a low wisp where it comes
     * out, the sound. The spot is checked again first (it was planned up to 8 ticks before): ground within a block of the
     * planned height and room for its body. False, and nothing happens, when that is gone.
     */
    private boolean stepTo(Vec3 spot, Vec3 look) {
        if (spot == null) return false;
        double gy = ZoneGround.groundY(level(), Mth.floor(spot.x), Mth.floor(spot.z), spot.y, 5);
        if (Double.isNaN(gy) || Math.abs(gy - spot.y) > 1.01) return false;
        Vec3 to = new Vec3(spot.x, gy, spot.z);
        if (!level().noCollision(this, getDimensions(getPose()).makeBoundingBox(to))) return false;
        shadowPuff(position());
        riftAt(position(), look);
        teleportTo(to.x, to.y, to.z);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        riftAt(to, look);
        float yaw = Telegraph.yawOf(flatDir(to, look));
        if (!Float.isNaN(yaw)) {
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        shadowWisp(to);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 0.4f);
        return true;
    }

    /**
     * Sovereigns added to a level and not removed since (server thread only; weakly held). One that unloads (its chunk
     * stored, {@code UNLOADED_TO_CHUNK}) or is removed for good drops out at the next look ({@link #arenaHolds}).
     */
    private static final Set<VoidSovereign> LIVE = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * Ticks a Sovereign's arena still holds after it last had an enemy player as its target ({@link #arenaHolds}). A
     * fight has short gaps without one: its target died or turned creative and the next one is not picked yet, the
     * target selector between two players, a home teleport that drops the target. The floor must not crack under the
     * players fighting there in such a gap.
     */
    public static final int ARENA_GRACE = 100;
    /** Game time it last had a living enemy player as its target (server; -1 for never). */
    private long lastPlayerFight = -1;

    /**
     * Whether {@code pos} lies in a live Void Sovereign's arena in that level: within {@link ArenaEdits#RADIUS} of the
     * home (horizontally, and 16 blocks up or down) of a Sovereign that is loaded, alive and fighting a player (its AI on,
     * its target a living enemy player now or within the last {@link #ARENA_GRACE} ticks). The Abyss's cracking stone
     * holds there ({@link AbyssalStoneBlock#sparedByAnArena}). An idle Sovereign (no fight lately, or without AI) spares
     * nothing: its throne room cracks as the Abyss does, and two GameTests' Sovereigns a grid step apart (well within
     * each other's radius) do not spare each other's floor.
     */
    public static boolean arenaHolds(ServerLevel level, BlockPos pos) {
        if (LIVE.isEmpty()) return false;
        for (VoidSovereign s : List.copyOf(LIVE)) {
            if (s.isRemoved()) {
                LIVE.remove(s);
                continue;
            }
            if (s.level() != level || !s.fightsAPlayer()) continue;
            BlockPos h = s.home();
            if (Math.abs(pos.getY() - h.getY()) <= 16 && ArenaEdits.withinReach(h, pos)) return true;
        }
        return false;
    }

    /**
     * Whether it fights a player ({@link #arenaHolds}): alive, its AI on, and its target a living enemy player now or
     * within the last {@link #ARENA_GRACE} ticks (a short gap mid-fight).
     */
    private boolean fightsAPlayer() {
        if (!isAlive() || isNoAi()) return false;
        if (getTarget() instanceof Player t && isEnemy(t)) return true;
        return lastPlayerFight >= 0 && level().getGameTime() - lastPlayerFight <= ARENA_GRACE;
    }

    /** Notes each tick it has a living enemy player as its target ({@link #ARENA_GRACE}). */
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (getTarget() instanceof Player t && isEnemy(t)) lastPlayerFight = level().getGameTime();
        // Its ambient: a puff of void motes drifting up round it (they stay where they rose; the next follows it).
        if (tickCount % AMBIENT_EVERY == 0 && !isDeadOrDying() && !isRemoved()) {
            fx(Fx2.motes(position(), getBbWidth() * 0.8 + 0.6, getBbHeight() * 0.9, AMBIENT_EVERY + 20).density(0.6).wind(0, 0.7, 0));
        }
    }

    /** Ticks between two of its ambient puffs of void motes. */
    private static final int AMBIENT_EVERY = 40;

    /** A Sovereign joining a level counts as live there ({@link #arenaHolds}) until it is removed. */
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) LIVE.add(this);
    }

    /** Hiding: shadow_step when it can start (behind the hidden target), else a plain step out of the shadows by it. */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        BossAttack step = attack("shadow_step");
        if (step != null && canStart(step, target) && startAttackInternal(step, target)) return true;
        Vec3 to = spotBehind(target, 1.5);
        return to != null && stepTo(to, target.position());
    }

    // ------------------------------------------------------------------ void_meteors

    /**
     * The {@code n}-th meteor of void_meteors: at the creatures in reach in turn (its target first, then other players,
     * then mobs after it or tamed animals), on a circle round where that one stands (ground under it; with none, the
     * creature's own height), landing {@link #METEOR_FALL} ticks later. A creature takes at most one of this run's
     * meteors every {@link #METEOR_GAP} ticks, so each one that lands lands in full.
     */
    private void meteor(@Nullable LivingEntity target, int n) {
        List<LivingEntity> aims = meteorAims(target);
        if (aims.isEmpty()) return;
        LivingEntity v = aims.get(n % aims.size());
        double x = v.getX() + random.nextGaussian() * 1.5, z = v.getZ() + random.nextGaussian() * 1.5;
        double gy = ZoneGround.groundUnder(level(), x, z, v.getY(), 6);
        Vec3 at = new Vec3(x, Double.isNaN(gy) ? v.getY() : gy, z);
        Telegraph zone = Telegraph.circle(at, METEOR_RADIUS);
        telegraph(zone, stageColor(), METEOR_FALL);
        EmpireFx.Shot shot = meteorShot(at);
        for (int k = 1; k < METEOR_FALL; k++) {
            int f = k;
            later(k, () -> shot.tick(f));
        }
        Map<LivingEntity, Long> hits = meteorHits;
        later(METEOR_FALL, () -> {
            shot.land();
            long now = level().getGameTime();
            for (LivingEntity e : enemiesIn(zone)) {
                Long last = hits.get(e);
                if (last != null && now - last < METEOR_GAP) continue;
                if (strikeHazard(e, METEOR_DAMAGE)) {
                    hits.put(e, now);
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1), this);
                }
            }
            meteorBurst(at);
            level().playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 1.4f, 0.6f);
        });
    }

    /**
     * A meteor falling onto {@code at}: a ball of void ({@link #METEOR_BODY}) falling ever faster on a slant
     * ({@link #meteorPath}) with a beam of void streaking behind it, re-aimed every tick of its fall by the run's later()s
     * (a cut run's meteors go with its effects), landing on {@link #METEOR_FALL}.
     */
    private EmpireFx.Shot meteorShot(Vec3 at) {
        Vec3 from = meteorStart(at);
        return new EmpireFx.Shot(this, n -> meteorPath(from, at, n), METEOR_FALL, METEOR_TAIL, METEOR_BODY,
                EmpireFx.sphere(from, METEOR_BODY, METEOR_FALL).material(Fx2.Material.VOID),
                EmpireFx.voidBeam(from, at, METEOR_TRAIL_GLOW, METEOR_TRAIL_CORE, METEOR_FALL).with(Fx2.PULSE));
    }

    /** Where a meteor falling onto {@code at} starts: {@link #METEOR_HEIGHT} up, {@link #METEOR_SLANT} off it away from the Sovereign. */
    private Vec3 meteorStart(Vec3 at) {
        Vec3 away = new Vec3(at.x - getX(), 0, at.z - getZ());
        away = away.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
        return at.add(away.scale(-METEOR_SLANT)).add(0, METEOR_HEIGHT, 0);
    }

    /** Where a meteor from {@code from} is on tick {@code n} of its fall onto {@code at}: ever faster, landing on {@link #METEOR_FALL}. */
    public static Vec3 meteorPath(Vec3 from, Vec3 at, int n) {
        double f = Mth.clamp(n / (double) METEOR_FALL, 0, 1);
        return from.lerp(at, f * f).add(0, METEOR_BODY, 0);
    }

    /**
     * A meteor lands: a shell of void swells over exactly its circle and pops (where it hurt), shards of crying obsidian
     * and chunks of the ground burst out, a flash of violet light at its heart.
     */
    private void meteorBurst(Vec3 at) {
        // a shell of void racing out over its circle, drawn as a rim (dark edge-on, its silhouette glowing violet), its
        // ring at its foot
        EmpireFx.blast(this, at, METEOR_RADIUS, METEOR_SHELL, 10, Fx2.Material.VOID, 0, true);
        fx(Fx2.debris(at.add(0, 0.4, 0), at, METEOR_RADIUS * 1.1, Fx2.Piece.ARMOR, 30).count(7).height(2.0).inner(0.32).color(CRYING));
        fx(Fx2.debris(at.add(0, 0.3, 0), at, METEOR_RADIUS * 0.9, Fx2.Piece.ROCK, 28).count(8).height(1.5).inner(0.26));
        fx(EmpireFx.sphere(at.add(0, 0.6, 0), 1.0, 6).material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND));
    }

    /** Whom its meteors fall on: its target, other players, then mobs after it or tamed animals, within 40 blocks. */
    private List<LivingEntity> meteorAims(@Nullable LivingEntity target) {
        List<LivingEntity> out = new ArrayList<>();
        if (target != null && isEnemy(target) && target.distanceTo(this) <= 40) out.add(target);
        List<LivingEntity> rest = enemiesIn(position(), 40);
        rest.sort((a, b) -> Double.compare(a.distanceToSqr(this), b.distanceToSqr(this)));
        for (LivingEntity e : rest) if (e instanceof Player && !out.contains(e)) out.add(e);
        for (LivingEntity e : rest) if (!out.contains(e) && foe(e)) out.add(e);
        return out;
    }

    /** A creature (no player) worth aiming at: a mob after it, or a tamed animal; never a passing cow or villager. */
    private boolean foe(LivingEntity e) {
        if (e instanceof Mob m && m.getTarget() == this) return true;
        return e instanceof net.minecraft.world.entity.OwnableEntity o && o.getOwnerUUID() != null;
    }

    // ------------------------------------------------------------------ collapse

    /** Under whom the ground cracks: its target, other players, then mobs after it or tamed animals, within reach. */
    private List<LivingEntity> collapseVictims(@Nullable LivingEntity target) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : meteorAims(target)) {
            if (e.distanceTo(this) <= COLLAPSE_REACH && out.size() < COLLAPSE_MAX) out.add(e);
        }
        return out;
    }

    /**
     * The ground a collapse circle under {@code e} lies on and caves in from: the surface round it ({@link #surface} over
     * the circle's columns, from the ground under its feet), not the ground of its own column, so one standing in a hole a
     * block deep caves in the floor round the hole and leaves the hole one deep (measured from the hole's floor, the hole
     * caved in too: a drop of two). NaN where there is no ground under it.
     */
    private double collapseGround(LivingEntity e) {
        double own = ZoneGround.groundUnder(level(), e.getX(), e.getZ(), e.getY(), 6);
        return Double.isNaN(own) ? own : surface(own, collapseColumns(e.getX(), e.getZ()));
    }

    /** The columns of a collapse circle round (x, z), as {x, z}: those whose middle lies within its radius less half a block. */
    private static List<int[]> collapseColumns(double cx, double cz) {
        List<int[]> out = new ArrayList<>();
        int r = (int) Math.ceil(COLLAPSE_RADIUS);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int x = Mth.floor(cx) + dx, z = Mth.floor(cz) + dz;
                if (Math.hypot(x + 0.5 - cx, z + 0.5 - cz) <= COLLAPSE_RADIUS - 0.5) out.add(new int[]{x, z});
            }
        }
        return out;
    }

    /**
     * The surface a crumbling is measured from: the most common ground over {@code columns} ({@link ZoneGround#groundY}),
     * ties to the higher, among the grounds within 1.5 of {@code ground}, the ground under the one it is measured round
     * (a step up or down counts; a wall or a drop of two or more does not); {@code ground} itself where no column has
     * one. The most common, not the highest: one raised block in the circle (a block a player put down, a chest, a step)
     * would otherwise lift the whole circle a block, and {@link #crumble} refuses every floor block lower than that, so
     * the cave-in was called off over the whole circle. Measured from the floor round a hole, {@link #crumble} still
     * leaves the hole's floor (more than {@link #CRUMBLE_BELOW} below), so no drop it makes is two deep.
     */
    private double surface(double ground, List<int[]> columns) {
        Map<Long, Integer> count = new HashMap<>();
        for (int[] c : columns) {
            double gy = ZoneGround.groundY(level(), c[0], c[1], ground, 6);
            if (Double.isNaN(gy) || Math.abs(gy - ground) > 1.5 + 1e-6) continue;
            count.merge(Math.round(gy * 16), 1, Integer::sum); // to the pixel: one height per kind of top
        }
        long best = Long.MIN_VALUE;
        int most = 0;
        for (Map.Entry<Long, Integer> e : count.entrySet()) {
            if (e.getValue() > most || e.getValue() == most && e.getKey() > best) {
                best = e.getKey();
                most = e.getValue();
            }
        }
        return most == 0 ? ground : best / 16.0;
    }

    /**
     * A collapse circle caves in: the pit it leaves drawn as a fall into the void (a pool of void on its floor, a block
     * down, while it is open), chunks of the ground thrown up; where nothing caved in (a throne runs) a flash of void on
     * the ground instead.
     */
    private void collapseFx(Vec3 c, boolean caved) {
        if (caved) fx(Fx2.pool(c.subtract(0, 0.97, 0), COLLAPSE_RADIUS - 0.3, collapseHold()).height(0.06).material(Fx2.Material.VOID));
        else fx(Fx2.pool(c, COLLAPSE_RADIUS, 14).material(Fx2.Material.VOID));
        fx(Fx2.debris(c.add(0, 0.2, 0), c, COLLAPSE_RADIUS + 0.4, Fx2.Piece.ROCK, 26).count(10).height(1.2).inner(0.26));
    }

    /** The ground in a collapse circle caves in, a block deep, for {@link #collapseHold()} ticks (timed, tagged edits). */
    private void caveIn(Vec3 c) {
        long until = level().getGameTime() + collapseHold();
        for (int[] col : collapseColumns(c.x, c.z)) crumble(col[0], col[1], c.y, COLLAPSE_TAG, until);
    }

    /** Ticks a collapse pit stays open ({@link #COLLAPSE_HOLD}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int collapseHold() {
        return hazardTicks(COLLAPSE_HOLD);
    }

    /**
     * The floor block of the column (x, z) crumbles away (air) until {@code until}, as an arena edit tagged {@code tag}:
     * only a whole block from {@link #CRUMBLE_BELOW} below to 1.5 blocks above {@code fromY} (the ground it is measured
     * from: the throne's ground, measured once as it starts, or the surface round a collapse victim; never a hole's floor)
     * with nothing on it (no snow layer, candle, pot, head, plant or
     * dripstone on top, no item frame or painting hung on it; a slab or a candle as the floor is left), no boss edit over
     * it (the floor of a pit already), and a whole block under it, so the drop is one block, never two and never into a
     * cave (trap 12). Abyssal stone that has begun to crack is left: it crumbles on its own, and the record would bring
     * it back cracked for good.
     * NOTHING where there is no such floor, REFUSED where the arena refuses the edit.
     */
    public SpreadingRings.Result crumble(int x, int z, double fromY, String tag, long until) {
        double gy = ZoneGround.groundY(level(), x, z, fromY, 7);
        // No floor, none near this height (the top of a wall, a ledge far below), or one lower than the ground it is
        // measured from (an open pit, a natural hole): crumbling that would make the drop two deep.
        if (Double.isNaN(gy) || gy < fromY - CRUMBLE_BELOW || gy > fromY + 1.5) return SpreadingRings.Result.NOTHING;
        BlockPos f = new BlockPos(x, Mth.floor(gy - 1e-3), z);
        BlockState floor = level().getBlockState(f);
        if (!floor.isCollisionShapeFullBlock(level(), f)) return SpreadingRings.Result.NOTHING;
        if (floor.getBlock() instanceof AbyssalStoneBlock && floor.getValue(AbyssalStoneBlock.CRACK) > 0) return SpreadingRings.Result.NOTHING;
        BlockState over = level().getBlockState(f.above());
        if (!over.isAir()) return SpreadingRings.Result.NOTHING;
        // The floor of a pit a boss opened (its edit over it: a collapse pit, a throne ring) never crumbles deeper.
        if (ArenaEditData.get(sl()).isBossPlaced(f.above(), over)) return SpreadingRings.Result.NOTHING;
        BlockPos below = f.below();
        if (!level().getBlockState(below).isCollisionShapeFullBlock(level(), below)) return SpreadingRings.Result.NOTHING;
        // An item frame or painting on it would pop off and drop outside the record (trap 12: hanging entities).
        if (!level().getEntitiesOfClass(net.minecraft.world.entity.decoration.HangingEntity.class, new AABB(f).inflate(0.1)).isEmpty()) {
            return SpreadingRings.Result.NOTHING;
        }
        return arena().set(f, Blocks.AIR.defaultBlockState(), tag, until) ? SpreadingRings.Result.CHANGED : SpreadingRings.Result.REFUSED;
    }

    // ------------------------------------------------------------------ void_chains

    /**
     * One chained creature: its chain (a beam of void and the violet arc crackling along it, re-aimed every tick) and the
     * game time it was last yanked.
     */
    private static final class Chain {
        final LivingEntity victim;
        Fx2.Handle beam, arc;
        long lastYank = Long.MIN_VALUE / 2;

        Chain(LivingEntity victim, Fx2.Handle beam, Fx2.Handle arc) {
            this.victim = victim;
            this.beam = beam;
            this.arc = arc;
        }

        void drop() {
            if (beam != null) beam.stop();
            if (arc != null) arc.stop();
            beam = arc = null;
        }
    }

    /** Whom void_chains chains: up to {@link #CHAINS_MAX} in reach and in sight, its target first, then the nearest players, then foes. */
    private List<LivingEntity> chainVictims(LivingEntity target) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : meteorAims(target)) {
            if (out.size() >= CHAINS_MAX) break;
            if (e.distanceTo(this) <= CHAIN_REACH && hasLineOfSight(e)) out.add(e);
        }
        return out;
    }

    /** Whether a chain still holds its victim: alive, about, still an enemy (a chain whose victim is gone just drops). */
    private boolean chainHolds(Chain c) {
        return c.beam != null && c.victim.isAlive() && !c.victim.isRemoved() && c.victim.level() == level() && isEnemy(c.victim);
    }

    /**
     * The chain yanks its victim back toward the Sovereign and hurts it: a flier is dragged down (grounded), one on the
     * ground thrown back toward it, about to {@code CHAIN_LENGTH - 3} blocks from it, never into the void
     * ({@link SafePush}). The chains' ring announced the blow, though it strikes whoever is outside it.
     */
    private void yank(Chain c, long now) {
        LivingEntity e = c.victim;
        c.lastYank = now;
        strikeAnnounced(e, CHAIN_DAMAGE);
        if (airborne(e)) {
            BossAi.groundTarget(this, e);
        } else {
            Vec3 in = new Vec3(getX() - e.getX(), 0, getZ() - e.getZ());
            double d = in.length();
            if (d > 1e-3) {
                double speed = Mth.clamp((d - (CHAIN_LENGTH - 3)) / 6.9, 0.4, 1.4); // about 6.9 times its speed before it lands
                e.setDeltaMovement(SafePush.pull(e, new Vec3(in.x / d * speed, 0.4, in.z / d * speed)));
                e.hasImpulse = true;
                e.hurtMarked = true;
            }
        }
        Vec3 m = middle(e);
        fx(Fx2.dome(m.subtract(0, 0.5, 0), 0.5, 7).with(Fx2.SPHERE).height(0.5).material(Fx2.Material.VOID).with(Fx2.NO_BAND)); // the yank's snap
        sl().sendParticles(ParticleTypes.REVERSE_PORTAL, m.x, m.y, m.z, 6, 0.3, 0.6, 0.3, 0.2);
        playSound(SoundEvents.CHAIN_BREAK, 2f, 0.6f);
    }

    /** The creatures void_chains holds right now (a GameTest hook, server). */
    public List<LivingEntity> chained() {
        List<LivingEntity> out = new ArrayList<>();
        for (Chain c : chains) if (chainHolds(c)) out.add(c.victim);
        return out;
    }

    // ------------------------------------------------------------------ unmaking

    /**
     * Blink {@code n} of the Unmaking: a circle on ground by one of them (in turn, its target first) shows at once; it
     * steps out there {@link #UNMAKING_APPEAR} ticks later and blasts it {@link #UNMAKING_BLAST} ticks after the circle
     * showed (ultimate damage). No spot with ground and room by that one: no blink this time.
     *
     * <p>B1, rule R2 for an ultimate: one cast hurts a creature at most {@link #UNMAKING_HITS} times, with whole blasts
     * only (rule R1). Only those it has hurt fewer times are taken in turn (no circle that cannot hurt); with none left,
     * no blink this time (alone, a player sees UNMAKING_HITS blinks, then none). A blast lands before the next blink
     * ({@link #UNMAKING_BLAST} &lt; {@link #UNMAKING_EVERY}), so the hits that landed are all the aim has to count. A
     * creature at the budget inside another's circle is passed over: no hit at all, but the blast still throws it out.
     * Only landed hits count; a swallowed or refused one is no hit (a shield-blocked blast counts, as {@link #strike}
     * reports it).
     */
    private void unmakingBlink(@Nullable LivingEntity target, int n) {
        Map<UUID, Integer> count = unmade; // this cast's: a later cast starts its own
        List<LivingEntity> aims = meteorAims(target);
        aims.removeIf(e -> count.getOrDefault(e.getUUID(), 0) >= UNMAKING_HITS); // hurt its budget: no circle for it
        if (aims.isEmpty()) return;
        LivingEntity v = aims.get(n % aims.size());
        Vec3 spot = spotNear(v);
        if (spot == null) return;
        Telegraph zone = Telegraph.circle(spot, UNMAKING_RADIUS);
        telegraph(zone, stageColor(), UNMAKING_BLAST);
        Vec3 look = v.position();
        later(UNMAKING_APPEAR, () -> stepTo(spot, look));
        later(UNMAKING_BLAST, () -> asUltimate(() -> {
            for (LivingEntity e : enemiesIn(zone)) {
                UUID id = e.getUUID();
                if (count.getOrDefault(id, 0) < UNMAKING_HITS && strike(e, UNMAKING_DAMAGE)) count.merge(id, 1, Integer::sum);
                Vec3 away = new Vec3(e.getX() - spot.x, 0, e.getZ() - spot.z);
                away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
                safePush(e, new Vec3(away.x * 1.6, 0.45, away.z * 1.6));
            }
            EmpireFx.blast(this, spot, UNMAKING_RADIUS, UNMAKING_SHELL, 12, Fx2.Material.VOID, 0, true);
            fx(Fx2.debris(spot.add(0, 0.3, 0), spot, UNMAKING_RADIUS * 0.9, Fx2.Piece.ROCK, 30).count(14).height(1.8).inner(0.3));
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.4f);
        }));
    }

    // ------------------------------------------------------------------ abyssal_throne

    /** Whether the throne's floor is crumbled or crumbling (from its impact until its last ring is back). */
    public boolean throneRunning() {
        return throneStart >= 0 && level().getGameTime() < throneEnd();
    }

    private long throneEnd() {
        return ringRestoreAt(0) + 1;
    }

    /** Game time ring {@code k} (0 the outermost) crumbles. */
    public long ringCrumbleAt(int k) {
        return throneStart + THRONE_WARN + (long) k * THRONE_STEP;
    }

    /** Game time ring {@code k} comes back (the innermost first, after the hold, {@link #throneHold()}). */
    public long ringRestoreAt(int k) {
        return ringCrumbleAt(THRONE_RINGS - 1) + throneHold() + (long) (THRONE_RINGS - 1 - k) * THRONE_RESTORE_EVERY;
    }

    /**
     * Ticks every ring stays down at its tier: {@link #THRONE_HOLD}, and from tier IV on what makes the whole throne last
     * x1.5 ({@link #hazardTicks} of {@link #THRONE_SPAN}, B2a). The rings crumble and come back on their own beats; only
     * the hold with all of them down grows.
     */
    public int throneHold() {
        return THRONE_HOLD + hazardTicks(THRONE_SPAN) - THRONE_SPAN;
    }

    /**
     * From tier IV on, a throne's respite (from its end to the earliest start of the next) is tier I's at the same pace
     * (B2a), in tier V's rage at the rage's pace. Its cooldown is written as its attack ends and runs down
     * while the throne runs: at tier I a throne's end leaves 378 of it under Standard (198 under Finale), the 811 ticks of
     * tier IV's throne 108 (under Finale none, and only {@code .when(!throneRunning())} would hold the next). So on the
     * tick the throne ends ({@link #throneTick}: from {@link #passiveTick}, before the AI picks an attack on the same
     * tick; not the attack's onEnd, whose cooldown {@code finishAttack} writes right after it) the cooldown is raised to
     * {@link #throneRespite()}, less the ticks that tick came late ({@code late}: a scene or a reload held the throne's
     * tick past its end); never lowered. At tier I the respite is exactly what the cooldown has left anyway, so the tiers
     * below IV are left alone. The cooldowns are not saved: after a reload the throne's is 0 until here, so a throne that
     * ends after a reload still gets its respite.
     */
    private void keepThroneRespite(long late) {
        BossAttack a = attack("abyssal_throne");
        long respite = throneRespite() - late;
        if (respite > cooldownLeft(a)) setCooldown(a, (int) respite);
    }

    /**
     * The throne's respite at tier I: what is left of its cooldown ({@link #throneCooldownAt()}) when a throne of
     * {@link #THRONE_SPAN} ends. The throne starts on the attack's impact tick (attack tick {@code impactTick}); the attack
     * ends after its last tick ({@code duration - 1}), {@code duration - impactTick - 1} (19) game ticks later, where its
     * cooldown is written; from the next tick on it loses one a tick, the end's tick too (before the throne's tick reads
     * it). So the throne's end comes {@code THRONE_SPAN - 19} = 522 cooldown ticks later: 900 - 522 = 378 under Standard,
     * 720 - 522 = 198 under Finale, 576 - 522 = 54 in rage under Finale (pace 0.8 x 0.8).
     */
    private int throneRespite() {
        BossAttack a = attack("abyssal_throne");
        return throneCooldownAt() - (THRONE_SPAN - (a.duration() - a.impactTick() - 1));
    }

    /**
     * abyssal_throne's cooldown as its attack ends: what {@code CelestialBoss.finishAttack} stores for it, through the same
     * {@link #cooldownAfter} (the tuning's pace; in tier V's rage x0.8, the throne being a threat), so the respite follows
     * the rage's pace.
     */
    private int throneCooldownAt() {
        return cooldownAfter(attack("abyssal_throne"));
    }

    /** Ring {@code k}'s radii: {inner, outer}. */
    public static double[] ringRadii(int k) {
        return new double[]{THRONE_OUTER - THRONE_RING * (k + 1), THRONE_OUTER - THRONE_RING * k};
    }

    /** The throne's middle (the ground where it stood), or null when none runs (a GameTest hook, server). */
    @Nullable
    public BlockPos throneCentre() {
        return throneRunning() ? throneCentre : null;
    }

    /** The throne's middle: its centre column at the ground it was measured at as it started ({@link #throneY}). */
    private Vec3 throneMiddle() {
        if (Double.isNaN(throneY)) { // a throne saved before its ground was: measured once now, round its centre
            throneY = throneGround(throneCentre.getX() + 0.5, throneCentre.getZ() + 0.5);
        }
        return new Vec3(throneCentre.getX() + 0.5, throneY, throneCentre.getZ() + 0.5);
    }

    /**
     * The ground the throne crumbles from, measured as it starts: the surface under the Sovereign standing at (x, z)
     * ({@link #surface} over the columns under its body, from the ground of its middle column), so a hole under its middle
     * (a player stood there) does not count, as it does not hold it up either. Its centre's own height where there is no
     * ground.
     */
    private double throneGround(double x, double z) {
        double own = ZoneGround.groundY(level(), throneCentre.getX(), throneCentre.getZ(), throneCentre.getY(), 6);
        if (Double.isNaN(own)) return throneCentre.getY();
        double half = getBbWidth() / 2;
        List<int[]> under = new ArrayList<>();
        for (int bx = Mth.floor(x - half); bx <= Mth.floor(x + half - 1e-6); bx++) {
            for (int bz = Mth.floor(z - half); bz <= Mth.floor(z + half - 1e-6); bz++) under.add(new int[]{bx, bz});
        }
        return surface(own, under);
    }

    /** abyssal_throne's impact: the rings start round the ground it stands on (saved: they go on after a reload). */
    private void startThrone() {
        throneStart = level().getGameTime();
        throneCentre = blockPosition();
        throneY = throneGround(getX(), getZ());
        throneCrumbled = 0;
        throneWarned = 0;
        throneLoaded = false;
        for (int k = 0; k < THRONE_RINGS; k++) ringDue[k] = ringCrumbleAt(k);
        dropThroneZone();
        throneTick();
    }

    /**
     * After a load (a restart, its chunk loaded again): the rings not crumbled yet go in ring order, the outermost first,
     * each at its time in the schedule or, if that came while it was away or so soon that its warning would be cut
     * short, after a fresh warning of {@link #THRONE_WARN} ticks, and at least {@link #THRONE_STEP} after the ring before
     * it: never two at once (several due together used to drop a band up to 12 blocks wide on one tick). A ring that
     * would then be open for less than {@link #THRONE_MIN_OPEN} ticks (or its own time in the schedule, if shorter)
     * before it comes back does not crumble at all (one put back to a tick before its restore used to drop for that
     * tick); nor do the rings inside it, which come back sooner. Rings crumbled before stay as they are (their edits end
     * on time).
     */
    private void rescheduleAfterLoad(long now) {
        throneLoaded = false;
        long next = now + THRONE_WARN; // the soonest the next ring may crumble
        for (int k = 0; k < THRONE_RINGS; k++) {
            if ((throneCrumbled & (1 << k)) != 0) continue;
            long at = ringCrumbleAt(k), back = ringRestoreAt(k), due = Math.max(at, next);
            if (back - due < Math.min(THRONE_MIN_OPEN, back - at)) {
                ringDue[k] = RING_SKIPPED;
                continue;
            }
            ringDue[k] = due;
            next = due + THRONE_STEP;
        }
    }

    /** The crumbled floor's zone shown now goes (a ring changed, the throne ended). */
    private void dropThroneZone() {
        if (throneZoneShown != null && !throneZoneShown.isRemoved()) throneZoneShown.discard();
        throneZoneShown = null;
        throneDeepest = -1;
    }

    /**
     * void_chains leaves a safe answer: no throne runs, or the Sovereign stands on the throne's safe disk (within
     * {@link #THRONE_INNER} of its middle), so its leash takes in floor that never crumbles. Off the disk, the leash
     * (8 round it) could lie wholly over the trenches, and no spot would be both inside it and unhurt.
     */
    private boolean chainsLeaveAnAnswer() {
        if (!throneRunning()) return true;
        Vec3 mid = throneMiddle();
        return Math.hypot(getX() - mid.x, getZ() - mid.z) <= THRONE_INNER;
    }

    /**
     * The throne from {@link #passiveTick} (outside scenes, also while staggered; from the saved start, so a reload
     * picks it up): each ring's warning, its crumbling, and every {@link #THRONE_ZONE_EVERY} ticks the zone over the
     * floor that is gone, which hurts every {@link #THRONE_PULSE} ticks. The rings come back on their own (their edits'
     * expiry), also with the Sovereign unloaded.
     */
    private void throneTick() {
        if (throneStart < 0) return;
        long now = level().getGameTime();
        if (now >= throneEnd()) {
            if (activeTier().longerHazards()) keepThroneRespite(now - throneEnd()); // before the start goes: it needs the end
            throneStart = -1;
            throneZone = null;
            dropTrenches();
            dropThroneZone();
            return;
        }
        if (throneLoaded) rescheduleAfterLoad(now);
        Vec3 mid = throneMiddle();
        int deepest = -1; // the innermost ring crumbled and not back yet
        for (int k = 0; k < THRONE_RINGS; k++) {
            long at = ringDue[k], back = ringRestoreAt(k);
            if (at == RING_SKIPPED) continue;
            if ((throneWarned & (1 << k)) == 0 && now >= at - THRONE_WARN && now < at - 1) {
                throneWarned |= 1 << k;
                double[] r = ringRadii(k);
                arenaZone(Telegraph.ring(mid, r[0], r[1]), stageColor(), (int) (at - now));
            }
            if ((throneCrumbled & (1 << k)) == 0 && now >= at && now < back) {
                throneCrumbled |= 1 << k;
                crumbleRing(k, mid, back);
            }
            if ((throneCrumbled & (1 << k)) != 0 && now < back) deepest = k;
        }
        showTrenches(mid, deepest, now);
        if (deepest >= 0 && now % RIM_CRACKLE == 0) rimCrackle(mid, ringRadii(deepest)[0]);
        if (deepest < 0) {
            throneZone = null;
            dropThroneZone();
            return;
        }
        Telegraph gone = Telegraph.ring(mid, ringRadii(deepest)[0], THRONE_OUTER);
        throneZone = gone;
        // Shown again every THRONE_ZONE_EVERY ticks, and on the tick a ring crumbles or comes back (the old one goes
        // then, so the zone never lags the floor).
        if (deepest != throneDeepest) dropThroneZone();
        if (throneZoneShown == null || throneZoneShown.isRemoved() || now - throneZoneAt >= THRONE_ZONE_EVERY) {
            throneZoneShown = arenaZone(gone.moving(), stageColor(), THRONE_ZONE_EVERY + 1);
            throneZoneAt = now;
        }
        throneDeepest = deepest;
        long since = now - ringCrumbleAt(0);
        if (since > 0 && since % THRONE_PULSE == 0) {
            for (LivingEntity e : enemiesIn(gone)) dotStrike(e, THRONE_DAMAGE); // damage over time (B1, R3)
        }
    }

    /**
     * One pulse of its damage over time (the throne band, the black hole's core) on {@code e}, a hazard
     * ({@link #strikeHazard}). B1, rule R3: passed over, with nothing of strike, when its damage over time hurt {@code e}
     * less than {@link #DOT_GATE} ticks ago, from either source. Only a pulse that landed counts; one swallowed by the
     * victim's damage immunity or refused leaves the gate open. Vanilla's immunity alone would not do: it swallows only
     * hits less than 10 ticks after the last, so two sources (or the core's own 12-tick pulses) would land two a second.
     * The clock itself is {@link com.celestialascent.boss.DotGate} (B3a), shared with the First Ascendant's.
     */
    private boolean dotStrike(LivingEntity e, float damage) {
        return dot.strike(this, e, damage);
    }

    /**
     * The open trenches drawn as a fall into the void: from the innermost open ring ({@code deepest}) out to the throne's
     * edge (the rings crumble from the outside in and come back from the inside out, so that is just what is open), void
     * motes rising out of them (their capped dark fog wraps whoever stands in them), made again (the old ones fading) when
     * that ring changes; and a ring of void along their inner edge, the line between the floor that holds and the fall
     * ({@link #RIM_SEGMENTS} beams, re-aimed onto the new edge), until the throne ends. No pool over them: one ring pool
     * over the whole throne cost 34.5k of the frame's 70k and read as a flat ring.
     */
    private void showTrenches(Vec3 mid, int deepest, long now) {
        if (deepest == trenchFor && trenchMotes.running()) return;
        trenchMotes.stop();
        trenchMotes = Fx2.Handle.NONE;
        trenchFor = deepest;
        if (deepest < 0) {
            for (Fx2.Handle h : trenchRim) h.stop();
            trenchRim.clear();
            return;
        }
        int life = (int) Math.max(1, throneEnd() - now);
        double inner = ringRadii(deepest)[0];
        trenchMotes = fx(Fx2.motes(mid.subtract(0, 1, 0), THRONE_OUTER, 4.5, life).inner(inner).density(0.9).wind(0, 1.4, 0));
        boolean aim = trenchRim.size() == RIM_SEGMENTS && trenchRim.stream().allMatch(Fx2.Handle::running);
        if (!aim) {
            for (Fx2.Handle h : trenchRim) h.stop();
            trenchRim.clear();
        }
        for (int k = 0; k < RIM_SEGMENTS; k++) {
            Vec3 a = rimPoint(mid, inner, k), b = rimPoint(mid, inner, k + 1);
            if (aim) trenchRim.get(k).aim(a, b);
            else trenchRim.add(EmpireFx.instant(this, EmpireFx.voidBeam(a, b, RIM_GLOW, RIM_CORE, life).with(Fx2.PULSE)));
        }
    }

    /** Corner {@code k} of the trenches' rim ring of radius {@code r} round {@code mid}, a little over the ground. */
    private static Vec3 rimPoint(Vec3 mid, double r, int k) {
        double a = Math.PI * 2 * k / RIM_SEGMENTS;
        return new Vec3(mid.x + Math.cos(a) * r, mid.y + 0.15, mid.z + Math.sin(a) * r);
    }

    /** A short violet arc crackling over the trenches' inner edge ({@code r} round {@code mid}), somewhere along it. */
    private void rimCrackle(Vec3 mid, double r) {
        double a = random.nextDouble() * Math.PI * 2, b = a + (0.25 + 0.2 * random.nextDouble()) * (random.nextBoolean() ? 1 : -1);
        Vec3 from = new Vec3(mid.x + Math.cos(a) * r, mid.y + 0.1, mid.z + Math.sin(a) * r);
        Vec3 to = new Vec3(mid.x + Math.cos(b) * (r + 1.6), mid.y - 0.6, mid.z + Math.sin(b) * (r + 1.6));
        fx(Fx2.arc(from, to, 6).color(VIOLET));
    }

    /** The trenches' drawing goes (the throne ended or was put away). */
    private void dropTrenches() {
        trenchMotes.stop();
        trenchMotes = Fx2.Handle.NONE;
        for (Fx2.Handle h : trenchRim) h.stop();
        trenchRim.clear();
        trenchFor = -1;
    }

    /** Ring {@code k} crumbles: every column of its floor that can ({@link #crumble}), back at {@code back}. */
    private void crumbleRing(int k, Vec3 mid, long back) {
        double[] r = ringRadii(k);
        int cx = throneCentre.getX(), cz = throneCentre.getZ(), n = (int) Math.ceil(r[1]);
        for (int dx = -n; dx <= n; dx++) {
            for (int dz = -n; dz <= n; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d < r[0] || d >= r[1]) continue;
                crumble(cx + dx, cz + dz, mid.y, THRONE_TAG, back);
            }
        }
        for (int s = 0; s < 16; s++) {
            double a = Math.PI * 2 * s / 16, rr = (r[0] + r[1]) / 2;
            crackDust(new Vec3(mid.x + Math.cos(a) * rr, mid.y, mid.z + Math.sin(a) * rr), 0.8, 8);
        }
        playSound(SoundEvents.DEEPSLATE_BRICKS_BREAK, 3f, 0.4f);
        playSound(SoundEvents.WARDEN_HEARTBEAT, 3f, 0.6f);
    }

    // ------------------------------------------------------------------ its Void Wraiths

    /**
     * Its own Void Wraiths alive and loaded now, wherever they roam (server): it keeps their UUIDs ({@link #trackWraith},
     * saved), so the cap counts one that flew off after a player too. One whose chunk is not loaded (an unload) is kept
     * for {@link #WRAITH_GRACE} ticks ({@link #wraithCount} counts it meanwhile), then forgotten; it is tracked again
     * once its own check reports it ({@link #reportWraith}). One removed for good (killed, discarded) is untracked at
     * once ({@link #untrackWraith}). The only state it changes is that bookkeeping, and the changes are idempotent
     * (the first time a wraith was missed is kept), so calling it from a condition each tick is safe.
     */
    public List<VoidWraith> wraiths() {
        List<VoidWraith> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel s)) return out;
        long now = s.getGameTime();
        for (java.util.Iterator<UUID> it = wraithIds.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity e = s.getEntity(id);
            if (e instanceof VoidWraith w && w.isAlive() && getUUID().equals(w.sovereignId())) {
                out.add(w);
                wraithsMissing.remove(id);
            } else if (e == null && now - wraithsMissing.computeIfAbsent(id, k -> now) < WRAITH_GRACE) {
                continue; // not loaded (an unload): wraithCount still counts it for a while
            } else {
                it.remove();
                wraithsMissing.remove(id);
            }
        }
        return out;
    }

    /** Its wraiths toward the cap: those alive and loaded, plus those missing for less than {@link #WRAITH_GRACE} ticks. */
    public int wraithCount() {
        int loaded = wraiths().size();
        // wraithsMissing is always a subset of wraithIds: every change to one is made to the other (wraiths, track, untrack)
        return loaded + wraithsMissing.size();
    }

    /** One of its Void Wraiths it just called: it counts toward the cap (the call itself keeps within the cap). */
    void trackWraith(VoidWraith w) {
        if (w.isAlive() && getUUID().equals(w.sovereignId())) {
            wraithIds.add(w.getUUID());
            wraithsMissing.remove(w.getUUID());
        }
    }

    /**
     * One of its Void Wraiths reports in from its own check (it loaded again): a tracked one counts again; one it forgot
     * (a long unload) is taken back only while that keeps within {@link #wraithCap()}, else this returns false and the
     * wraith leaves (a new one took its place meanwhile: never one over the cap).
     */
    boolean reportWraith(VoidWraith w) {
        if (!w.isAlive() || !getUUID().equals(w.sovereignId())) return false;
        if (!wraithIds.contains(w.getUUID()) && wraithCount() >= wraithCap()) return false;
        trackWraith(w);
        return true;
    }

    /** A wraith removed for good (killed, discarded) frees its slot at once; an unload does not call this. */
    void untrackWraith(VoidWraith w) {
        wraithIds.remove(w.getUUID());
        wraithsMissing.remove(w.getUUID());
    }

    /** {@code n} Void Wraiths come out of the dark round it, at its target (or the nearest player). */
    private void callWraiths(int n, @Nullable LivingEntity target) {
        LivingEntity aim = target != null && isEnemy(target) ? target : null;
        if (aim == null) {
            List<LivingEntity> aims = meteorAims(null);
            if (!aims.isEmpty()) aim = aims.get(0);
        }
        for (int k = 0; k < n; k++) {
            VoidWraith w = Abyss.VOID_WRAITH.get().create(sl());
            if (w == null) return;
            Vec3 at = null;
            for (int tries = 0; tries < 6 && at == null; tries++) {
                Vec3 p = position().add(random.nextGaussian() * 3, 3, random.nextGaussian() * 3);
                if (level().noCollision(w, w.getDimensions(w.getPose()).makeBoundingBox(p))) at = p;
            }
            if (at == null) continue;
            w.moveTo(at.x, at.y, at.z, getYRot(), 0);
            w.setSovereign(this);
            if (aim != null) w.setTarget(aim);
            sl().addFreshEntity(w);
            fx(EmpireFx.riftSheet(at.add(0, 0.4, 0), aim != null ? aim.position().subtract(at) : at.subtract(position()), WRAITH_RIFT, 14));
            sl().sendParticles(ParticleTypes.SCULK_SOUL, at.x, at.y + 0.4, at.z, 4, 0.3, 0.3, 0.3, 0.05);
        }
    }

    /** Its own Void Wraiths fight at its side: its zones, pulls and chains spare them, as a boss's minions. */
    @Override
    public boolean isAlly(Entity e) {
        return super.isAlly(e) || (e instanceof VoidWraith w && getUUID().equals(w.sovereignId()));
    }

    /** It keeps its Void Wraiths (its wraith_call): no boss minions at its stage changes. */
    @Override
    protected boolean minionsOnStageChange() {
        return false;
    }

    /** Its Void Wraiths fight at its side (wraith_call), not boss minions. */
    @Override
    public EntityType<?> shownMinion() {
        return Abyss.VOID_WRAITH.get();
    }

    // ------------------------------------------------------------------ passive, scenes, lifecycle

    /** Its darkness (stage 3), its own aura: it pauses while it is staggered. */
    @Override
    protected void auraTick(LivingEntity target) {
        if (phase() >= 2 && tickCount % 40 == 0) {
            for (Player p : playersNear(32)) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), this);
            // The darkness itself round it: void motes and their dark fog (capped, the arena stays readable). One volume,
            // made again where it stands now (the old one fading) once it has moved off its middle or the volume runs low.
            Vec3 at = floor(position());
            boolean off = !darkFx.running() || darkFx.spec() == null || darkFx.age() > DARK_TICKS - 50
                    || Math.hypot(darkFx.spec().from().x - at.x, darkFx.spec().from().z - at.z) > DARK_MOVE;
            if (off) {
                darkFx.stop();
                darkFx = fx(darknessSpec(at));
            }
        }
    }

    /** Ticks a stage-3 darkness volume lasts, and how far it may move off its middle before one is made where it stands. */
    public static final int DARK_TICKS = 240;
    public static final double DARK_MOVE = 4;

    /** Its stage-3 darkness at {@code ground}: a volume of void motes {@link #DARK_RADIUS} wide, wrapping a player in it in dark fog. */
    public static Fx2.Spec darknessSpec(Vec3 ground) {
        return Fx2.motes(ground, DARK_RADIUS, DARK_HEIGHT, DARK_TICKS).density(DARK_DENSITY).wind(0, 0.5, 0);
    }

    /** The throne's floor (placed in the arena): it crumbles and comes back on its own time, also while it is staggered. */
    @Override
    protected void passiveTick(LivingEntity target) {
        throneTick();
    }

    @Override
    protected void onPhaseChange(int phase) {
        // The stage change's scene pushes everyone back and deals no damage (spec 1.6): its effects are only seen.
        if (!(level() instanceof ServerLevel s)) return;
        for (Player p : playersNear(48)) {
            p.sendSystemMessage(Component.translatable("message.celestialascent.sovereign_phase_" + (phase == 1 ? 1 : 3)).withColor(0xB45CFF));
        }
        // The void surges through it as the clip shows (its arms flung wide, the star blazing): a ring of void round its
        // feet and a burst over it, outside the body and clear of the card, in either scene mode.
        laterUnlessDead(surgeTick(phase), () -> {
            fx(voidRing(floor(position()), SURGE_RING, 18));
            fx(Fx2.motes(floor(position()), SURGE_RING + 1, 7, 40).density(1.6).wind(0, 3, 0));
            playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.4f);
            playSound(SoundEvents.WARDEN_ROAR, 1.5f, 0.7f);
        });
    }

    /** How far out the surge's ring of void runs (blocks); the roar's and the death's. */
    public static final double SURGE_RING = 3.6, ROAR_RING = 3.4, DEATH_RING = 3.8;
    /**
     * The implosion's flash in the death: a sphere of light on {@link #DEATH_STAR}, this radius (blocks), this many ticks
     * (it swells over the first three, holds, pops over the last two: Fx2Hits.domeScale). Exported (the point
     * "death_flash": radius, ticks): void_sovereign_anims.py keeps the star inside it on every tick it shows, in both modes.
     */
    public static final double DEATH_FLASH_RADIUS = 1.1;
    public static final int DEATH_FLASH_TICKS = 8;

    /** A ring of void running out round {@code feet} to {@code radius}, under a block wide. */
    public static Fx2.Spec voidRing(Vec3 feet, double radius, int ticks) {
        return Fx2.pool(feet, radius, ticks).inner(radius - 0.9).material(Fx2.Material.VOID);
    }

    /**
     * The stage change's burst (instead of the framework's ground ring), low round its feet so it stands clear above the
     * title card: a shell of void swells over the ground and pops, void motes rise round it.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 feet = floor(position());
        double r = getBbWidth() / 2 + 2.6;
        EmpireFx.blast(this, feet, r, 1.2, 14, Fx2.Material.VOID, 0, false); // low, round its feet (the card is under its body)
        fx(Fx2.debris(feet.add(0, 0.2, 0), feet, r + 0.6, Fx2.Piece.ROCK, 30).count(12).height(0.9).inner(0.26));
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.5f);
    }

    /** The TRANSITION tick on which the void surges through it into {@code phase}: the clip's surge, as it shows. */
    public int surgeTick(int phase) {
        return sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, phase >= 2 ? PHASE3_SURGE : PHASE2_SURGE);
    }

    // ------------------------------------------------------------------ timings, animations, intro and death

    /**
     * The timings its clips are made to beyond each attack's windows (void_sovereign_anims.py reads them): the shadow
     * step's step, the meteors' launches, the Unmaking's steps and blasts, and the moments of its scene clips the server
     * times its effects to ({@link #onIntro}, {@link #onPhaseChange}, {@link #deathFx}), with the points those effects come
     * from.
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        exportWalk(x);
        x.point("intro_star", INTRO_STAR);
        x.point("death_star", DEATH_STAR);
        x.point("death_flash", DEATH_FLASH_RADIUS, DEATH_FLASH_TICKS, 0);
        x.beat("attack.shadow_step", "step", STEP_AT);
        int meteorsAt = attack("void_meteors").impactTick();
        int[] launches = new int[METEOR_COUNT];
        for (int k = 0; k < METEOR_COUNT; k++) launches[k] = meteorsAt + k * METEOR_EVERY;
        x.beat("attack.void_meteors", "launches", launches);
        int unmakingAt = attack("unmaking").impactTick();
        int[] appear = new int[UNMAKING_BLINKS], blast = new int[UNMAKING_BLINKS];
        for (int k = 0; k < UNMAKING_BLINKS; k++) {
            appear[k] = unmakingAt + k * UNMAKING_EVERY + UNMAKING_APPEAR;
            blast[k] = unmakingAt + k * UNMAKING_EVERY + UNMAKING_BLAST;
        }
        x.beat("attack.unmaking", "appear", appear);
        x.beat("attack.unmaking", "blast", blast);
        x.beat("intro", "rise", INTRO_RISE);
        x.beat("intro", "ignite", INTRO_IGNITE);
        x.beat("intro", "stand", INTRO_STAND);
        x.beat("intro", "roar", INTRO_ROAR);
        x.beat("phase2", "surge", PHASE2_SURGE);
        x.beat("phase3", "surge", PHASE3_SURGE);
        x.beat("death", "halo", DEATH_HALO);
        x.beat("death", "kneel", DEATH_KNEEL);
        x.beat("death", "collapse", DEATH_COLLAPSE);
        x.beat("death", "fade", DEATH_FADE);
    }

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * A point of its model (pixels, as the clips are authored: x to its left, z to its back) in the world, as it stands
     * now (its body's yaw, its stage's size).
     */
    public Vec3 modelPoint(Vec3 px) {
        double size = stageSize() / 16.0;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);      // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);     // its right
        double forward = -px.z * size, right = -px.x * size;
        return position().add(fx * forward + rx * right, px.y * size, fz * forward + rz * right);
    }

    /**
     * The intro, in step with its clip ({@link #sceneTickOf}): a mist of void round where it kneels as the scene begins
     * (it forms out of the void), a burst of void at its chest star as the star kindles ({@link #INTRO_IGNITE}), a ring
     * of void round its feet and its roar ({@link #INTRO_ROAR}). Each beat only if the scene ({@code ticks} long) shows
     * it: the veterans' 40-tick intro cuts the clip before the roar, so it has none. The kindling and the roar are its own
     * ({@link #laterUnlessDead}: one killed mid-intro does neither while it dies). Particles and sounds only.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        // It forms out of the void: a rift of void turning on the ground under it, closing once it stands, the dark rising
        // round it as it kneels.
        Vec3 feet = floor(position());
        int stand = Math.min(sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_STAND), ticks);
        fx(Fx2.whirlpool(feet, INTRO_RIFT, Math.max(8, stand)).inner(INTRO_RIFT * 0.25).material(Fx2.Material.VOID));
        fx(Fx2.motes(feet, INTRO_RIFT + 0.6, 6, Math.max(8, stand)).density(1.8).wind(0, 2.5, 0));
        playSound(SoundEvents.PORTAL_TRIGGER, 1.5f, 0.5f);
        if (introIgniteTick() < ticks) laterUnlessDead(introIgniteTick(), () -> {
            Vec3 c = modelPoint(INTRO_STAR);
            fx(Fx2.dome(c.subtract(0, 0.45, 0), 0.45, 9).with(Fx2.SPHERE).height(0.45).material(Fx2.Material.LIGHT).color(VIOLET)
                    .with(Fx2.NO_BAND)); // its star kindles
            s.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 10, 0.15, 0.15, 0.15, 0.3);
            playSound(SoundEvents.BEACON_ACTIVATE, 2f, 0.5f);
        });
        if (introRoarTick() < ticks) laterUnlessDead(introRoarTick(), () -> {
            fx(voidRing(floor(position()), ROAR_RING, 18));
            playSound(SoundEvents.WARDEN_ROAR, 2.5f, 0.6f);
        });
    }

    /** The intro's rift under it (blocks to its edge). */
    public static final double INTRO_RIFT = 2.6;

    /** The INTRO tick on which its chest star kindles: the clip's {@link #INTRO_IGNITE}, as it shows. */
    public int introIgniteTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_IGNITE);
    }

    /** The INTRO tick on which it roars: the clip's {@link #INTRO_ROAR}. */
    public int introRoarTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_ROAR);
    }

    /**
     * The death, in step with its clip (instead of the default explosions, which hid the body): a burst of void at its
     * chest as the blow lands, a shatter of void where its halo breaks, a ring of dust as its knees reach the ground, its
     * star's implosion (void drawn in, then a ring of void flung out at its feet), and a last mist of void as it fades.
     * Each on the tick the clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too. Nothing pushes
     * anyone: particles and sounds only.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // Worked out once as the death begins (the scene's speed is fixed for the whole scene).
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 c = chest();
            fx(Fx2.dome(c.subtract(0, 0.6, 0), 0.6, 8).with(Fx2.SPHERE).height(0.6).material(Fx2.Material.VOID).with(Fx2.NO_BAND));
            playSound(SoundEvents.WITHER_HURT, 2f, 0.4f);
        }
        if (deathTime == beats.halo()) {
            // its halo breaks: shards of crying obsidian fall round it, glinting violet
            Vec3 h = position().add(0, getBbHeight() * 0.96, 0);
            fx(Fx2.debris(h, floor(position()), 2.8, Fx2.Piece.ARMOR, 60).count(8).height(0.8).inner(0.3).color(CRYING).seed(0xA105L));
            fx(Fx2.debris(h, floor(position()), 2.2, Fx2.Piece.STAR, 40).count(6).height(1.0).inner(0.16).seed(0xA106L));
            playSound(SoundEvents.GLASS_BREAK, 2f, 0.4f);
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2f, 0.5f);
        }
        if (deathTime == beats.kneel()) {
            crackDust(position(), 1.4, 12);
            fx(Fx2.debris(floor(position()).add(0, 0.2, 0), floor(position()), 2.2, Fx2.Piece.ROCK, 26).count(8).height(0.6).inner(0.24));
            playSound(SoundEvents.DEEPSLATE_BRICKS_BREAK, 2f, 0.4f);
        }
        if (deathTime == beats.collapseIn()) {
            // the void is drawn into its star: a sphere of void gathering on it
            Vec3 c = modelPoint(DEATH_STAR);
            fx(Fx2.dome(c.subtract(0, 0.9, 0), 0.9, 8).with(Fx2.SPHERE).height(0.9).material(Fx2.Material.VOID));
            playSound(SoundEvents.PORTAL_TRIGGER, 2f, 1.6f);
        }
        if (deathTime == beats.collapse()) {
            // its star implodes: a flash of its violet light, a ring of void flung out round its feet
            Vec3 c = modelPoint(DEATH_STAR);
            fx(Fx2.dome(c.subtract(0, DEATH_FLASH_RADIUS, 0), DEATH_FLASH_RADIUS, DEATH_FLASH_TICKS).with(Fx2.SPHERE).height(DEATH_FLASH_RADIUS)
                    .material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND));
            fx(voidRing(floor(position()), DEATH_RING, 18));
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.5f);
            playSound(SoundEvents.WITHER_DEATH, 0.7f, 1.2f);
        }
        if (deathTime == beats.fade()) {
            fx(Fx2.motes(floor(position()), 2.4, 6, 40).density(2).wind(0, 2.2, 0)); // the last of it drifts up into the dark
            sl.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 1.2, getZ(), 6, 0.8, 0.6, 0.8, 0.02);
        }
    }

    /** The DEATH tick its star implodes (the clip's {@link #DEATH_COLLAPSE}), in either mode. */
    public int deathCollapseTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.DEATH, DEATH_COLLAPSE);
    }

    /**
     * The DEATH ticks of the death clip's beats: the blow (clip tick 2), the halo breaking, the knees reaching the ground,
     * the void drawn into the star (6 clip ticks before the implosion), the implosion, the fade.
     */
    private record DeathBeats(int blow, int halo, int kneel, int collapseIn, int collapse, int fade) {
        static DeathBeats of(VoidSovereign v) {
            com.celestialascent.boss.BossScene d = com.celestialascent.boss.BossScene.DEATH;
            return new DeathBeats(v.sceneTickOf(d, 2), v.sceneTickOf(d, DEATH_HALO), v.sceneTickOf(d, DEATH_KNEEL),
                    v.sceneTickOf(d, DEATH_COLLAPSE - 6), v.deathCollapseTick(), v.sceneTickOf(d, DEATH_FADE - 16));
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /**
     * As it dies: its Void Wraiths die with it (no loot, no XP). Only once it has really died: an event may cancel the
     * death, and a Sovereign that lives on keeps them.
     */
    @Override
    public void die(DamageSource src) {
        boolean wasDead = dead;
        super.die(src);
        if (level().isClientSide || wasDead || !dead) return;
        for (VoidWraith w : wraiths()) w.dieWithSovereign();
        for (Chain c : chains) c.drop();
        chains.clear();
    }

    /** Removed for good (not a chunk unload): its chains go and its Void Wraiths leave with it; then the framework's. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            for (Chain c : chains) c.drop(); // (its effects end with it: the framework's)
            chains.clear();
            if (reason.shouldDestroy() && reason != RemovalReason.UNLOADED_TO_CHUNK) {
                for (VoidWraith w : wraiths()) w.discard();
            }
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (throneRunning() && throneCentre != null) {
            tag.putLong("ThroneStart", throneStart);
            tag.put("ThroneCentre", NbtUtils.writeBlockPos(throneCentre));
            if (!Double.isNaN(throneY)) tag.putDouble("ThroneY", throneY);
            tag.putInt("ThroneRings", throneCrumbled);
        }
        if (!wraithIds.isEmpty()) {
            net.minecraft.nbt.ListTag ids = new net.minecraft.nbt.ListTag();
            for (UUID id : wraithIds) ids.add(NbtUtils.createUUID(id));
            tag.put("Wraiths", ids);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        throneStart = -1;
        if (tag.contains("ThroneStart")) {
            NbtUtils.readBlockPos(tag, "ThroneCentre").ifPresent(p -> {
                throneCentre = p;
                throneY = tag.contains("ThroneY") ? tag.getDouble("ThroneY") : Double.NaN; // NaN: measured at its first use
                throneStart = tag.getLong("ThroneStart");
                throneCrumbled = tag.getInt("ThroneRings");
                throneWarned = throneCrumbled;
                for (int k = 0; k < THRONE_RINGS; k++) ringDue[k] = ringCrumbleAt(k);
                throneLoaded = true; // the first throne tick gives the rings due meanwhile a fresh warning
                trenchFor = -1;      // and draws the open trenches again
            });
        }
        wraithIds.clear();
        for (net.minecraft.nbt.Tag t : tag.getList("Wraiths", net.minecraft.nbt.Tag.TAG_INT_ARRAY)) wraithIds.add(NbtUtils.loadUUID(t));
    }

    // ------------------------------------------------------------------ real effects (Fx 2.0)

    /**
     * The running attack ends: it lets go of its beams' handles (its effects, {@code attackFx}, stop at once when it is
     * cut short, fading on the clients, and run out on their own when it finishes).
     */
    private void dropBeams() {
        snare = snareArc = snareFlare = snareStrike = hole = Fx2.Handle.NONE;
    }

    /**
     * A chain of void from {@code from} to {@code to}: a pulsing beam of void (a dark core in a violet glow) lashing out over
     * its first ticks and thinning out over its last; with its {@link #chainArc}, re-aimed every tick.
     */
    public static Fx2.Spec chainBeam(Vec3 from, Vec3 to, int ticks) {
        return EmpireFx.voidBeam(from, to, CHAIN_GLOW, CHAIN_CORE, ticks).with(Fx2.PULSE);
    }

    /** The violet arc crackling along a chain of void, so it reads by day and in the dark Abyss. */
    public static Fx2.Spec chainArc(Vec3 from, Vec3 to, int ticks) {
        return Fx2.arc(from, to, ticks).color(VIOLET).width(CHAIN_ARC).inner(CHAIN_ARC_CORE);
    }

    /** A rift for its whole body to step through, at its feet {@code feet}, facing {@code look}. */
    private void riftAt(Vec3 feet, Vec3 look) {
        double r = RIFT_SHEET * stageSize();
        fx(EmpireFx.riftSheet(feet.add(0, r * 0.95, 0), flatDir(feet, look), r, RIFT_SHEET_TICKS));
    }

    /**
     * Its blade of void sweeping through a cone ({@code halfAngle} each side of {@code dir}, out to {@code reach}): a beam of
     * void {@link #BLADE_HEIGHT} up sweeps the cone from one side to the other over {@link #BLADE_SWEEP} ticks (re-aimed
     * as the clients ease it, {@link EmpireFx.Shot#LEAD} ticks ahead), and behind it, as it passes, a crescent of void:
     * short sheets of it standing along an arc three quarters out, rising and falling in a flash. Looks only: the cleave
     * struck its cone on the impact.
     */
    private void crescent(Vec3 o, Vec3 dir, double halfAngle, double reach) {
        int n = 6;
        double r = reach * 0.72, base = Math.toDegrees(Math.atan2(dir.z, dir.x));
        Vec3 up = o.add(0, BLADE_HEIGHT, 0);
        java.util.function.IntFunction<Vec3> way = k -> {
            double a = Math.toRadians(base - halfAngle * 0.9 + 1.8 * halfAngle * Mth.clamp(k / (double) BLADE_SWEEP, 0, 1));
            return new Vec3(Math.cos(a), 0, Math.sin(a));
        };
        Fx2.Handle blade = EmpireFx.instant(this, EmpireFx.voidBeam(up.add(way.apply(0).scale(0.8)), up.add(way.apply(0).scale(reach)),
                BLADE_GLOW, BLADE_CORE, BLADE_SWEEP + 3).with(Fx2.PULSE));
        for (int k = 0; k <= BLADE_SWEEP; k++) {
            int at = k;
            Runnable turn = () -> {
                Vec3 d = way.apply(at + EmpireFx.Shot.LEAD);
                blade.aim(up.add(d.scale(0.8)), up.add(d.scale(reach)));
                if (at == BLADE_SWEEP) blade.stop();
            };
            if (k == 0) turn.run();
            else later(k, turn);
        }
        Vec3 prev = null;
        for (int k = 0; k <= n; k++) {
            double a = Math.toRadians(base - halfAngle * 0.9 + 1.8 * halfAngle * k / n);
            Vec3 p = o.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (prev != null) {
                Fx2.Spec wall = Fx2.wall(prev, p, 1.7 - 0.5 * Math.abs(k - n / 2.0) / (n / 2.0), 9).width(0.35).material(Fx2.Material.VOID);
                int when = (int) Math.round(k * BLADE_SWEEP / (double) n) - EmpireFx.Shot.LEAD + 1; // as the drawn blade passes
                if (when <= 0) fx(wall);
                else later(when, () -> fx(wall));
            }
            prev = p;
        }
    }

    /**
     * abyssal_rend: the ground tears open along its wedge, sheets of darkness standing up out of three tears from its feet
     * out to the wedge's reach (its middle and either side), rising and falling.
     */
    private void rend(Vec3 o, Vec3 dir) {
        for (int side = -1; side <= 1; side++) {
            Vec3 d = dir.yRot((float) Math.toRadians(side * REND_HALF_ANGLE * 0.6));
            Vec3 a = o.add(d.scale(1.6)), b = o.add(d.scale(REND_REACH * (side == 0 ? 1 : 0.85)));
            fx(Fx2.wall(a, b, side == 0 ? 1.5 : 1.0, 16).width(0.5).material(Fx2.Material.VOID));
        }
        fx(Fx2.debris(o.add(dir.scale(3)).add(0, 0.2, 0), o.add(dir.scale(REND_REACH * 0.6)), 3.5, Fx2.Piece.ROCK, 30).count(12)
                .height(1.4).inner(0.26));
    }

    // ------------------------------------------------------------------ GameTest hooks

    /** Where the running shadow_step steps out (planned in its onStart), or null. */
    @Nullable
    public Vec3 stepSpot() {
        return stepSpot;
    }

    /** The throne's zone over the floor that is gone now (it hurts), or null. */
    @Nullable
    public Telegraph throneZone() {
        return throneZone;
    }

    /**
     * The game time ring {@code k} of the running throne is to crumble: its place in the schedule, or later after a load;
     * -1 when it is skipped.
     */
    public long ringDueAt(int k) {
        return ringDue[k] == RING_SKIPPED ? -1 : ringDue[k];
    }

    /** Where the running black_hole's vortex stands on the ground, or null. */
    @Nullable
    public Vec3 holeGround() {
        return holeGround;
    }
}
