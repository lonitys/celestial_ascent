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
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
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
 *   <li>stage 2 adds wraith_call (its Void Wraiths, at most {@link #WRAITH_CAP}), collapse (the ground caves in under
 *       everyone near) and void_chains (up to three chained to it for 4 s: farther than 8 blocks yanks them back and
 *       hurts); the combo shadow_rend chains shadow_step, void_cleave and abyssal_rend;</li>
 *   <li>stage 3 adds unmaking (the ultimate: it blinks onto four players in turn, a blast each) and abyssal_throne (the
 *       floor crumbles into the void in rings from the outside in for 20 s, then comes back ring by ring: stand near it
 *       on what remains).</li>
 * </ul>
 * Its arena is a cave of the Abyss: every spot it steps to and every zone stands on real ground (no-ground fallback: the
 * spot or zone is left out, rule 4.8), and the floor crumbles only where the drop is one block (never into a cave under
 * it). Its legs hang from "body": the flinch tilts the torso. Its minions are its own Void Wraiths (not boss minions:
 * {@link #minionsOnStageChange} false); every effect of its spares them ({@link #isAlly}) and they leave with it. A hidden
 * target is answered with shadow_step, or a plain step out of the shadows next to it.
 */
public class VoidSovereign extends CelestialBoss {

    // ---- real effects (Fx 2.0, stage c) ----
    /** Its violet: the void's glow round its tendrils and beams, its rims (the guide's Void colour). */
    public static final int VIOLET = 0xB06BFF;
    /** Crying obsidian, for its meteors' shards and its crown's (debris armour pieces tint). */
    private static final int CRYING = 0x4A1C7A;
    /**
     * Its tendrils of void (tubes: a chain's radius at its root and at the victim, how far it bows up; the violet halo of
     * light round each, so a dark tendril reads in the dark Abyss), the snare's strike
     * (a beam of void: glow and core), the darkness round it in stage 3 (radius, height, density: the fog it wraps a
     * player in stays capped).
     */
    public static final double CHAIN_ROOT = 0.22, CHAIN_TIP = 0.13, CHAIN_BOW = 0, CHAIN_HALO = 0.45, SNARE_GLOW = 0.4, SNARE_CORE = 0.14;
    public static final double DARK_RADIUS = 11, DARK_HEIGHT = 8, DARK_DENSITY = 1.1;
    /** Ticks an instant beam is started in the past (past its shoot-out and swell). */
    public static final int INSTANT = 6;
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
    public static final float HOLE_DAMAGE = 8;
    /** Ticks between the core's hits (1.x: every 5, so damage immunity ate every second one). */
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
    /** Most of its Void Wraiths alive at once (as the framework's cap of boss minions). */
    public static final int WRAITH_CAP = 4;
    private static final int WRAITH_WINDUP = 15;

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
    public static final float UNMAKING_DAMAGE = 22;
    public static final int UNMAKING_BLINKS = 4, UNMAKING_EVERY = 18, UNMAKING_APPEAR = 6, UNMAKING_BLAST = 14;
    private static final int UNMAKING_WINDUP = 20;

    // ---- abyssal_throne ----
    /**
     * abyssal_throne: the floor from {@code THRONE_INNER} to {@code THRONE_OUTER} blocks round where it stood crumbles in
     * rings of {@code THRONE_RING}, the outermost first, one every {@code THRONE_STEP} ticks after a warning of
     * {@code THRONE_WARN} (the last 400 ticks in: 20 s); {@code THRONE_HOLD} ticks after the last, the rings come back
     * one every {@code THRONE_RESTORE_EVERY} ticks, the innermost first. Standing where it crumbled hurts every
     * {@code THRONE_PULSE} ticks.
     */
    public static final int THRONE_OUTER = 18, THRONE_INNER = 6, THRONE_RING = 2;
    public static final int THRONE_RINGS = (THRONE_OUTER - THRONE_INNER) / THRONE_RING;
    public static final int THRONE_WARN = 40, THRONE_STEP = 72, THRONE_HOLD = 40, THRONE_RESTORE_EVERY = 20, THRONE_PULSE = 20;
    public static final float THRONE_DAMAGE = 8;
    private static final int THRONE_WINDUP = 30;
    public static final String THRONE_TAG = "throne";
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
     * crown from {@code INTRO_RISE}, its chest star kindles on {@code INTRO_IGNITE} (at {@link #INTRO_STAR}), it stands by
     * {@code INTRO_STAND} (before the veterans' 40-tick cut) and roars on {@code INTRO_ROAR}.
     */
    public static final int INTRO_RISE = 6, INTRO_IGNITE = 22, INTRO_STAND = 36, INTRO_ROAR = 70;
    /** Where its chest star is as it kindles in the intro (model pixels, on the clip's {@link #INTRO_IGNITE}; measured). */
    public static final Vec3 INTRO_STAR = new Vec3(0.0, 45.7, -10.7);
    /** "phase2" / "phase3" (clip ticks): the void surges through it, its arms flung wide. */
    public static final int PHASE2_SURGE = 16, PHASE3_SURGE = 16;
    /**
     * "death" (clip ticks, 140, held): the blow rocks it; the halo breaks on {@code DEATH_HALO} and the crown's shards fall
     * round it; it is on its knees by {@code DEATH_KNEEL}; its star flares and implodes on {@code DEATH_COLLAPSE} (at
     * {@link #DEATH_STAR}); it fades by {@code DEATH_FADE}.
     */
    public static final int DEATH_HALO = 30, DEATH_KNEEL = 62, DEATH_COLLAPSE = 96, DEATH_FADE = 128;
    /** Where its chest star is as it implodes in the death (model pixels, on the clip's {@link #DEATH_COLLAPSE}; measured). */
    public static final Vec3 DEATH_STAR = new Vec3(0.6, 43.7, -13.5);

    // ---- per-run state (fields set in onStart, rule 4.16) ----
    private Vec3 aimDir = Vec3.ZERO;
    private Telegraph aimZone;
    private Vec3 stepSpot;
    private Vec3 holeGround;
    private Telegraph holeCore;
    /** void_meteors: the creatures a meteor of this run landed on, and when (made in its onImpact, kept by its later()s). */
    private Map<LivingEntity, Long> meteorHits = new HashMap<>();
    private final List<Telegraph> collapseZones = new ArrayList<>();
    private final List<Chain> chains = new ArrayList<>();
    /** The running attack's effects, stopped when it is cut short (a finished attack's run out on their own). */
    private final List<Fx2.Handle> runFx = new ArrayList<>();
    /** void_snare's tendril, its flare and its strike; black_hole's vortex (its drawn rim is the pull's reach). */
    private Fx2.Handle snare = Fx2.Handle.NONE, snareHalo = Fx2.Handle.NONE, snareFlare = Fx2.Handle.NONE, snareStrike = Fx2.Handle.NONE,
            hole = Fx2.Handle.NONE;
    private boolean snareStruck;
    /**
     * The throne's open trenches drawn as void (not saved: drawn again after a load): one ring of void a block down over
     * all of them and the void motes rising out of them, from the innermost open ring out, and the innermost ring they were
     * made for; its stage-3 darkness (one volume, made again where it stands now once it has moved off or runs low).
     */
    private Fx2.Handle trenchVoid = Fx2.Handle.NONE, trenchMotes = Fx2.Handle.NONE, darkFx = Fx2.Handle.NONE;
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
    @Override protected int animTransition() { return 0; } // spinning halo/crown parts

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
                }));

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
                    hole = runFx(holeSpec(holeGround, HOLE_WINDUP + HOLE_ACTIVE + 12));
                    hint("black_hole");
                    playSound(SoundEvents.PORTAL_TRIGGER, 2f, 0.4f);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(holeCore.steady(), HOLE_ACTIVE);
                    runFx(Fx2.dome(holeGround.add(0, HOLE_HEIGHT - 0.8, 0), 0.8, HOLE_ACTIVE + 2).with(Fx2.SPHERE).height(0.8)
                            .material(Fx2.Material.VOID));
                })
                .onTick((b, t, i) -> {
                    Vec3 c = holeGround.add(0, HOLE_HEIGHT, 0);
                    if (i % 4 == 0) sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 4, 1.2, 0.6, 1.2, 0.3);
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    pullTo(c);
                    if (k % HOLE_EVERY == 0) {
                        for (LivingEntity e : enemiesIn(holeCore)) strikeHazard(e, HOLE_DAMAGE);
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
                    snare = runFx(tendril(chest(), middle(t), b.currentAttack().impactTick() + 2));
                    snareHalo = runFx(tendrilHalo(chest(), middle(t), b.currentAttack().impactTick() + 2));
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
                        // The tendril follows the flier; over the last 5 windup ticks a thicker one swells along it.
                        snare.aim(from, to);
                        snareHalo.aim(from, to);
                        if (i == SNARE_WINDUP - 5) snareFlare = runFx(tendril(from, to, 7).width(CHAIN_ROOT * 1.8).inner(CHAIN_TIP * 1.8));
                        else snareFlare.aim(from, to);
                        return;
                    }
                    if (i == b.currentAttack().impactTick()) {
                        snareStrike = instant(Fx2.beam(from, to, SNARE_GLOW, b.currentAttack().activeTicks() + 6).inner(SNARE_CORE)
                                .material(Fx2.Material.VOID).with(Fx2.PULSE));
                    } else {
                        snare.aim(from, to);
                        snareHalo.aim(from, to);
                        snareFlare.aim(from, to);
                        snareStrike.aim(from, to);
                    }
                    // It strikes on the first ACTIVE tick that finds the flier in reach and in sight, once: the beam of
                    // void as drawn on it. The grounding is the move's point: it holds even when the flier's damage immunity
                    // swallows the damage.
                    if (snareStruck || !t.isAlive() || !isEnemy(t) || distanceTo(t) > SNARE_RANGE || !hasLineOfSight(t) || !touches(snareStrike, t)) return;
                    snareStruck = true;
                    strike(t, SNARE_DAMAGE);
                    BossAi.groundTarget(this, t);
                    Vec3 c = t.position();
                    sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1, c.z, 10, 0.3, 1.2, 0.3, 0.3);
                    playSound(SoundEvents.CHAIN_BREAK, 2f, 0.5f);
                })
                .onEnd((b, t, i) -> dropBeams()));
    }

    private void registerStageTwo() {
        // Its Void Wraiths come out of the dark (at most WRAITH_CAP of them at once).
        attacks.add(BossAttack.of("wraith_call").phase(1).range(0, 40).cooldown(240).weight(8)
                .windup(WRAITH_WINDUP).active(4).recovery(11)
                .when((b, t) -> minionsEnabled() && wraiths().size() < WRAITH_CAP)
                .onImpact((b, t, i) -> {
                    callWraiths(Math.min(2 + phase(), WRAITH_CAP - wraiths().size()), t);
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
                        chains.add(new Chain(e, fx(tendril(chest(), middle(e), life)), fx(tendrilHalo(chest(), middle(e), life))));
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
                        c.tendril.aim(chest(), middle(c.victim));
                        c.halo.aim(chest(), middle(c.victim));
                        if (locked && horizontalDistance(c.victim) > CHAIN_LENGTH && now - c.lastYank >= CHAIN_GAP) yank(c, now);
                    }
                })
                .onEnd((b, t, i) -> {
                    for (Chain c : chains) c.drop();
                    chains.clear();
                }));
    }

    private void registerStageThree() {
        // The Unmaking: it blinks onto one of them after another, a blast of void each time.
        attacks.add(BossAttack.of("unmaking").ultimate().phase(2).range(0, 40).cooldown(200).weight(10).mobile()
                .windup(UNMAKING_WINDUP).active(UNMAKING_EVERY * (UNMAKING_BLINKS - 1) + UNMAKING_BLAST + 2).recovery(20).persists()
                .onStart((b, t, i) -> {
                    hint("unmaking");
                    playSound(SoundEvents.WITHER_SPAWN, 2f, 0.6f);
                })
                .onImpact((b, t, i) -> unmakingBlink(t, 0))
                .onTick((b, t, i) -> {
                    int k = i - b.currentAttack().impactTick();
                    if (k > 0 && k % UNMAKING_EVERY == 0 && k / UNMAKING_EVERY < UNMAKING_BLINKS) unmakingBlink(t, k / UNMAKING_EVERY);
                    if (b.currentWindow() == BossAttack.Window.WINDUP && i == 1) {
                        // the dark gathers round it: void motes rushing up through a column about it
                        runFx(Fx2.motes(floor(position()), 3.5, 6, b.currentAttack().impactTick() + 2).density(2).wind(0, 4, 0));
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
                        runFx(voidRing(floor(position()), 3.2, b.currentAttack().impactTick()));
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

    /** Where it sinks into the shadows: a column of smoke and void over its body as it goes. */
    private void shadowPuff(Vec3 at) {
        sl().sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1.5, at.z, 10, 0.8, 1.2, 0.8, 0.02);
    }

    /**
     * Where it comes out of the shadows (and, as a shadow_step starts, where it will): a low wisp of smoke and void round
     * its feet, so its body shows through it at the impact that follows (the column it had hid the body then).
     */
    private void shadowWisp(Vec3 at) {
        sl().sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.2, at.z, 6, 0.9, 0.1, 0.9, 0.01);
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
        Fx.fall(sl(), at, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 1.8f, 24f, METEOR_FALL);
        meteorTrail(at);
        Map<LivingEntity, Long> hits = meteorHits;
        later(METEOR_FALL, () -> {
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
     * A meteor's streak: smoke and sparks of void where the falling crying obsidian is each tick (it falls 24 blocks over
     * {@link #METEOR_FALL} ticks, as {@code Fx.fall} carries it). Dropped with the run ({@link #later}).
     */
    private void meteorTrail(Vec3 at) {
        for (int k = 1; k < METEOR_FALL; k++) {
            int n = k;
            later(k, () -> {
                double f = n / (double) METEOR_FALL;
                Vec3 p = at.add(0, 24 * (1 - f * f) + 0.9, 0);
                sl().sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 2, 0.25, 0.25, 0.25, 0.01);
                if (n % 2 == 0) sl().sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y, p.z, 2, 0.2, 0.2, 0.2, 0.05);
            });
        }
    }

    /**
     * A meteor lands: a shell of void swells over exactly its circle and pops (where it hurt), shards of crying obsidian
     * and chunks of the ground burst out, a flash of fire at its heart.
     */
    private void meteorBurst(Vec3 at) {
        fx(Fx2.dome(at, METEOR_RADIUS, 10).height(1.8).material(Fx2.Material.VOID).with(Fx2.NO_BAND));
        fx(Fx2.debris(at.add(0, 0.4, 0), at, METEOR_RADIUS * 1.1, Fx2.Piece.ARMOR, 30).count(7).height(2.0).inner(0.32).color(CRYING));
        fx(Fx2.debris(at.add(0, 0.3, 0), at, METEOR_RADIUS * 0.9, Fx2.Piece.ROCK, 28).count(8).height(1.5).inner(0.26));
        sl().sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 1, 0.3, 0.2, 0.3, 0);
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
        if (caved) fx(Fx2.pool(c.subtract(0, 0.97, 0), COLLAPSE_RADIUS - 0.3, COLLAPSE_HOLD).height(0.06).material(Fx2.Material.VOID));
        else fx(Fx2.pool(c, COLLAPSE_RADIUS, 14).material(Fx2.Material.VOID));
        fx(Fx2.debris(c.add(0, 0.2, 0), c, COLLAPSE_RADIUS + 0.4, Fx2.Piece.ROCK, 26).count(10).height(1.2).inner(0.26));
    }

    /** The ground in a collapse circle caves in, a block deep, for {@link #COLLAPSE_HOLD} ticks (timed, tagged edits). */
    private void caveIn(Vec3 c) {
        long until = level().getGameTime() + COLLAPSE_HOLD;
        for (int[] col : collapseColumns(c.x, c.z)) crumble(col[0], col[1], c.y, COLLAPSE_TAG, until);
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
     * One chained creature: its chain (a tendril of void and its halo of violet light, re-aimed every tick) and the game
     * time it was last yanked.
     */
    private static final class Chain {
        final LivingEntity victim;
        Fx2.Handle tendril, halo;
        long lastYank = Long.MIN_VALUE / 2;

        Chain(LivingEntity victim, Fx2.Handle tendril, Fx2.Handle halo) {
            this.victim = victim;
            this.tendril = tendril;
            this.halo = halo;
        }

        void drop() {
            if (tendril != null) tendril.stop();
            if (halo != null) halo.stop();
            tendril = halo = null;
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
        return c.tendril != null && c.victim.isAlive() && !c.victim.isRemoved() && c.victim.level() == level() && isEnemy(c.victim);
    }

    /**
     * The chain yanks its victim back toward the Sovereign and hurts it: a flier is dragged down (grounded), one on the
     * ground thrown back toward it, about to {@code CHAIN_LENGTH - 3} blocks from it, never into the void
     * ({@link SafePush}).
     */
    private void yank(Chain c, long now) {
        LivingEntity e = c.victim;
        c.lastYank = now;
        strike(e, CHAIN_DAMAGE);
        if (airborne(e)) {
            BossAi.groundTarget(this, e);
        } else {
            Vec3 in = new Vec3(getX() - e.getX(), 0, getZ() - e.getZ());
            double d = in.length();
            if (d > 1e-3) {
                double speed = Mth.clamp((d - (CHAIN_LENGTH - 3)) / 6.9, 0.4, 1.4); // about 6.9 times its speed before it lands
                e.setDeltaMovement(SafePush.of(e, new Vec3(in.x / d * speed, 0.4, in.z / d * speed)));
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
     */
    private void unmakingBlink(@Nullable LivingEntity target, int n) {
        List<LivingEntity> aims = meteorAims(target);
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
                strike(e, UNMAKING_DAMAGE);
                Vec3 away = new Vec3(e.getX() - spot.x, 0, e.getZ() - spot.z);
                away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
                safePush(e, new Vec3(away.x * 1.6, 0.45, away.z * 1.6));
            }
            fx(Fx2.dome(spot, UNMAKING_RADIUS, 12).height(2.0).material(Fx2.Material.VOID).with(Fx2.NO_BAND));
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

    /** Game time ring {@code k} comes back (the innermost first, after the hold). */
    public long ringRestoreAt(int k) {
        return ringCrumbleAt(THRONE_RINGS - 1) + THRONE_HOLD + (long) (THRONE_RINGS - 1 - k) * THRONE_RESTORE_EVERY;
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
            throneStart = -1;
            throneZone = null;
            trenchVoid.stop();
            trenchMotes.stop();
            trenchVoid = trenchMotes = Fx2.Handle.NONE;
            trenchFor = -1;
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
            for (LivingEntity e : enemiesIn(gone)) strikeHazard(e, THRONE_DAMAGE);
        }
    }

    /**
     * The open trenches drawn as a fall into the starry void: from the innermost open ring ({@code deepest}) out to the
     * throne's edge (the rings crumble from the outside in and come back from the inside out, so that is just what is
     * open), a ring of void a block down over their floor and void motes rising out of them along the zone; made again
     * (the old ones fading) when that ring changes, until the throne ends. One pool, not one a ring: a pool's cost grows
     * with its whole disc (six ring pools cost 115k vertices at high, over the frame's budget).
     */
    private void showTrenches(Vec3 mid, int deepest, long now) {
        if (deepest == trenchFor && trenchVoid.running()) return;
        trenchVoid.stop();
        trenchMotes.stop();
        trenchFor = deepest;
        trenchVoid = trenchMotes = Fx2.Handle.NONE;
        if (deepest < 0) return;
        int life = (int) Math.max(1, throneEnd() - now);
        double inner = ringRadii(deepest)[0];
        trenchVoid = fx(Fx2.pool(mid.subtract(0, 0.97, 0), THRONE_OUTER, life).inner(inner).height(0.06).material(Fx2.Material.VOID));
        trenchMotes = fx(Fx2.motes(mid.subtract(0, 1, 0), THRONE_OUTER, 4.5, life).inner(inner).density(0.9).wind(0, 1.4, 0));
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
     * Its own Void Wraiths alive now, wherever they roam (server): it keeps their UUIDs ({@link #trackWraith}, saved), so
     * the cap counts one that flew off after a player too. A wraith in a chunk that is not loaded is out of the fight and
     * not counted; it counts again within {@link VoidWraith#CHECK_TICKS} ticks of coming back (its own check reports it).
     */
    public List<VoidWraith> wraiths() {
        List<VoidWraith> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel s)) return out;
        for (java.util.Iterator<UUID> it = wraithIds.iterator(); it.hasNext(); ) {
            if (s.getEntity(it.next()) instanceof VoidWraith w && w.isAlive() && getUUID().equals(w.sovereignId())) out.add(w);
            else it.remove();
        }
        return out;
    }

    /** One of its Void Wraiths reports in (called, or found again by its own check): it counts toward the cap. */
    void trackWraith(VoidWraith w) {
        if (w.isAlive() && getUUID().equals(w.sovereignId())) wraithIds.add(w.getUUID());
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
            fx(riftSheet(at.add(0, 0.4, 0), aim != null ? aim.position().subtract(at) : at.subtract(position()), WRAITH_RIFT, 14));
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
        fx(Fx2.dome(feet, r, 14).height(1.2).material(Fx2.Material.VOID).with(Fx2.NO_BAND));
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
        x.point("intro_star", INTRO_STAR);
        x.point("death_star", DEATH_STAR);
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
            fx(Fx2.dome(c.subtract(0, 1.1, 0), 1.1, 8).with(Fx2.SPHERE).height(1.1).material(Fx2.Material.LIGHT).color(VIOLET).with(Fx2.NO_BAND));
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
     * The running attack ends: cut short (a stagger, a scene, its target lost), its effects stop at once (fading on the
     * clients); a finished attack's run out on their own.
     */
    private void dropBeams() {
        if (attackEndedEarly()) for (Fx2.Handle h : runFx) h.stop();
        runFx.clear();
        snare = snareHalo = snareFlare = snareStrike = hole = Fx2.Handle.NONE;
    }

    /** Starts an effect of the running attack: stopped with it when it is cut short ({@link #dropBeams}). */
    private Fx2.Handle runFx(Fx2.Spec spec) {
        Fx2.Handle h = fx(spec);
        runFx.add(h);
        return h;
    }

    /** A beam of the running attack drawn at its full reach and width from its first tick ({@link #INSTANT}). */
    private Fx2.Handle instant(Fx2.Spec spec) {
        Fx2.Handle h = fxStartedAgo(spec.ticks(spec.ticks() + INSTANT), INSTANT);
        runFx.add(h);
        return h;
    }

    /** Whether a creature's box touches a running beam as it is drawn now ({@code Fx2Hits.beamHits}). */
    private static boolean touches(Fx2.Handle beam, LivingEntity e) {
        return beam.running() && beam.spec() != null && Fx2Hits.beamHits(beam.spec(), beam.age(), e.getBoundingBox());
    }

    /**
     * A tendril of void (a chain): a tube from {@code from} to {@code to}, thick at its root and thinner at the victim,
     * bowing up a little; its head lashes out over its first ticks and it draws back over its last. Re-aimed every tick.
     */
    public static Fx2.Spec tendril(Vec3 from, Vec3 to, int ticks) {
        return Fx2.tube(from, to, CHAIN_ROOT, ticks).inner(CHAIN_TIP).height(CHAIN_BOW).material(Fx2.Material.VOID);
    }

    /** The halo round a tendril: a violet beam of light wider than the tendril (its core hidden in it), so its edge glows. */
    public static Fx2.Spec tendrilHalo(Vec3 from, Vec3 to, int ticks) {
        return Fx2.beam(from, to, CHAIN_HALO, ticks).inner(0.04).color(VIOLET);
    }

    /**
     * A rift: an upright, swirling disc of void (a shallow funnel whose axis lies flat), {@code radius} wide, its middle at
     * {@code centre}, facing along {@code facing}.
     */
    public static Fx2.Spec riftSheet(Vec3 centre, Vec3 facing, double radius, int ticks) {
        Vec3 n = new Vec3(facing.x, 0, facing.z);
        n = n.lengthSqr() < 1e-6 ? new Vec3(0, 0, 0.2) : n.normalize().scale(0.2);
        return new Fx2.Spec(Fx2.Kind.FUNNEL, Fx2.Material.VOID, centre.subtract(n), centre.add(n), (float) radius, 0.4f,
                (float) (radius * 0.2), ticks, 0, 0L, Fx2.NO_GAPS, 0);
    }

    /** A rift for its whole body to step through, at its feet {@code feet}, facing {@code look}. */
    private void riftAt(Vec3 feet, Vec3 look) {
        double r = RIFT_SHEET * stageSize();
        fx(riftSheet(feet.add(0, r * 0.95, 0), flatDir(feet, look), r, RIFT_SHEET_TICKS));
    }

    /**
     * Its blade of void sweeping through a cone ({@code halfAngle} each side of {@code dir}, out to {@code reach}): a
     * crescent of void, short sheets of it standing along an arc three quarters out, rising and falling in a flash.
     */
    private void crescent(Vec3 o, Vec3 dir, double halfAngle, double reach) {
        int n = 6;
        double r = reach * 0.72, base = Math.toDegrees(Math.atan2(dir.z, dir.x));
        Vec3 prev = null;
        for (int k = 0; k <= n; k++) {
            double a = Math.toRadians(base - halfAngle * 0.9 + 1.8 * halfAngle * k / n);
            Vec3 p = o.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (prev != null) fx(Fx2.wall(prev, p, 1.7 - 0.5 * Math.abs(k - n / 2.0) / (n / 2.0), 9).width(0.35).material(Fx2.Material.VOID));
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
