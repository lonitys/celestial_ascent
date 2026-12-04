package com.celestialascent.stars;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.FlyingBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Astral Seraph (1,550 HP), a six-winged celestial that flies: it circles its target at a hover height and steers
 * directly ({@link FlyingBoss}). Converted to the 2.0 framework: mechanics, minion and texts, and the full 2.0
 * animation set ({@link #fullAnimationSet}): a hover and a glide loop per stage, the intro (it unfolds from a cocoon of
 * its own wings, {@link #onIntro}), both stage changes, the stagger, the death (it fails in the air, falls and dissolves
 * into light, {@link #deathFx}) and one clip per attack (tools/art/bosses/astral_seraph_anims.py).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: light_lances, wing_gust, dive (the gap closer), halo_disc (its halo thrown along a line, coming back
 *       like a boomerang);</li>
 *   <li>stage 2 adds radiant_nova, feather_storm (a cone of blade feathers in three volleys) and crystal_wardens (two
 *       Crystal Wardens, its minion); the combo falling_light chains dive, wing_gust and light_lances;</li>
 *   <li>stage 3 adds crystal_choir (the ultimate: crystals that heal it until broken, and burst) and judgement_beam (a
 *       beam from the sky that strikes where its target stood a moment before, a warning circle each time).</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on the first tick, {@code onImpact}) and
 * RECOVERY (the player's opening: it hovers in place). No attack is {@code mobile()}: the dive moves the seraph itself,
 * tick by tick, so its swoop and skim are exactly where its zone said.
 *
 * <p>Its arena: as stage 2 begins, {@link #PILLARS} crystal pillars rise around it (saved arena edits, one tag each,
 * {@link #PILLAR}); while one of them still has its crystal, the seraph takes {@link #PILLAR_WARD} of the damage.
 * Players break the crystal on top, and the rest of that pillar crumbles. The choir's crystals are arena edits too
 * ({@link #CHOIR}). Without arena edits (config, mob griefing, claims) a refused pillar becomes a radiant well (a
 * {@link Hazard}: a steady zone that strikes whoever stands in it) and a refused choir crystal a well that bursts with
 * the others; neither shields nor heals it.
 *
 * <p>A flier: it has no anti-air move (the flying rule never asks a flying boss) and chases a flying target instead,
 * faster and level with it ({@link #chasingFlier()}). Its moves aim at a flier where it flies ({@link #aimGround}):
 * zones at its height, the sky's lances and beam hit in a column, the dive skims at its height, the gust's and the
 * feathers' cones lie at its height and hit there (never a teammate on the ground under them). A target hiding behind
 * cover sees it blink next to it and blow it out with its wing gust.
 *
 * <p>Every designed hit lands: a player ignores a hit no stronger than the last for 10 ticks after it, so hits on one
 * victim within a run come {@link #HIT_GAP} ticks apart (lance waves, feather volleys, beam strikes), and
 * the halo disc clears its own outward hit's immunity before its return hit (per victim, per run). A move that hits each
 * victim once (the dive, the disc each way, the nova, the choir's burst) marks it struck only when its hit landed
 * ({@link #strike}): a hit swallowed whole is tried again while the victim is still in reach.
 */
public class AstralSeraph extends FlyingBoss {
    /** A star crystal standing up (its default facing), and its shards; read when needed, after the registries. */
    private static BlockState crystal() {
        return Stars.STAR_CRYSTAL.get().defaultBlockState();
    }

    private static BlockParticleOption crystalBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, crystal());
    }

    // ---- arena ----
    /** Tag prefix of the crystal pillars' arena edits: {@code PILLAR + k}, one tag per pillar. */
    public static final String PILLAR = "seraph_pillar_";
    /** Pillars that rise as stage 2 begins, this far from the seraph's ground (blocks), each this many blocks high. */
    public static final int PILLARS = 3, PILLAR_HEIGHT = 4;
    public static final double PILLAR_RADIUS = 8;
    /** Share of the damage the seraph takes while a pillar still has its crystal (30 % less). */
    public static final float PILLAR_WARD = 0.7f;
    /** Ticks between the rows of a rising pillar. */
    public static final int PILLAR_ROW_DELAY = 3;
    /** A refused pillar's radiant well: its radius, how long it lasts, how often it strikes and how hard. */
    public static final double WELL_RADIUS = 2.5;
    public static final int WELL_TICKS = 400, WELL_EVERY = 40;
    public static final float WELL_DAMAGE = 9;
    /** Tag of the choir's crystals (arena edits). */
    public static final String CHOIR = "choir";

    /** A player ignores a hit no stronger than the last for this many ticks after it (vanilla). */
    public static final int IMMUNE_TICKS = 10;
    /**
     * Ticks between the hits of one run on one victim (lance waves, feather volleys, beam strikes): more than
     * {@link #IMMUNE_TICKS}, with a margin for the order a player and the scheduler tick in (exactly 10 apart, a hit can
     * still meet 11 ticks of immunity).
     */
    public static final int HIT_GAP = IMMUNE_TICKS + 2;

    // ---- light_lances ----
    /** Ticks a lance falls (its zone fills meanwhile), the ticks between waves, the waves, the zone's radius. */
    public static final int LANCE_FALL = 14, LANCE_STEP = HIT_GAP, LANCE_WAVES = 3;
    public static final double LANCE_RADIUS = 1.8;
    /** Most a lance lands off where it aims, along each axis (well inside its circle), and how high it falls from. */
    private static final double LANCE_JITTER = 0.6;
    public static final double LANCE_HEIGHT = 18;
    /** A lance aims where its player will be this many ticks on, at the speed it moves now. */
    private static final double LANCE_LEAD = 10;
    public static final float LANCE_DAMAGE = 16;

    // ---- wing_gust ----
    public static final double GUST_REACH = 16, GUST_HALF_ANGLE = 32;
    public static final float GUST_DAMAGE = 9;
    private static final double GUST_PUSH = 2.2, GUST_LIFT = 0.6;

    // ---- dive ----
    /** The dive's windup, and the windup tick its swoop begins (it rears up and aims before). */
    public static final int DIVE_WINDUP = 16, DIVE_SWOOP_FROM = 6;
    /** Segments of the skim along the ground, one per tick, each this long; the strip's half width. */
    public static final int DIVE_SEGMENTS = 8;
    public static final double DIVE_SPACING = 1.25, DIVE_HALF_WIDTH = 1.4;
    /** The strip starts this many blocks short of where its target stood. */
    public static final double DIVE_BEFORE = 2;
    public static final float DIVE_DAMAGE = 18;

    // ---- halo_disc ----
    /** The disc's lane: how long, how wide, how far from the seraph it starts. */
    public static final double DISC_REACH = 16, DISC_HALF_WIDTH = 1.3, DISC_FROM = 2;
    /** Ticks out, hanging at the far end, back. */
    public static final int DISC_OUT = 8, DISC_HANG = 3, DISC_BACK = 8;
    /** Radius around the disc that it hits, and its height over the lane. */
    private static final double DISC_HIT = 1.6, DISC_HEIGHT = 1.0;
    public static final float DISC_DAMAGE = 11;

    // ---- radiant_nova ----
    /** The ring's last radius and its speed (blocks a tick); its band's half width; higher than this above the ground it misses. */
    public static final double NOVA_RADIUS = 24, NOVA_SPEED = 0.9, NOVA_BAND = 0.9, NOVA_JUMP = 1.0;
    public static final int NOVA_TICKS = (int) Math.ceil(NOVA_RADIUS / NOVA_SPEED);
    public static final float NOVA_DAMAGE = 14;

    // ---- feather_storm ----
    public static final double FEATHER_REACH = 14, FEATHER_HALF_ANGLE = 28;
    public static final int FEATHER_VOLLEYS = 3, FEATHER_GAP = HIT_GAP;
    public static final float FEATHER_DAMAGE = 9;

    // ---- crystal_wardens ----
    public static final int WARDENS_SUMMONED = 2;

    // ---- judgement_beam ----
    /** Ticks each strike's circle shows before it lands (where its target stood then), the ticks between strikes, the strikes. */
    public static final int BEAM_DELAY = 16, BEAM_STEP = HIT_GAP, BEAM_STRIKES = 4;
    public static final double BEAM_RADIUS = 1.6, BEAM_HEIGHT = 22;
    public static final float BEAM_DAMAGE = 12;

    // ---- crystal_choir ----
    /** Crystals that rise, this far from the seraph's ground; how long they heal before the unbroken ones burst. */
    public static final int CHOIR_CRYSTALS = 3, CHOIR_TICKS = 300;
    public static final double CHOIR_RADIUS = 9;
    /**
     * Share of its max health without the per-player bonus ({@link CelestialBoss#healBase()}) each standing crystal heals
     * per second. B1 balance: the choir, never broken, mends at most a quarter of its health without the per-player bonus
     * (BALANCE.md).
     */
    public static final float CHOIR_HEAL = 0.0055f;
    /** The burst's reach around a crystal, its damage (ultimate), and how long before it its zone shows. */
    public static final double CHOIR_BURST_REACH = 4;
    public static final float CHOIR_BURST_DAMAGE = 12;
    public static final int CHOIR_WARN = 40;
    /**
     * Ticks a burst warning outlives the burst's time, taken away by the burst itself: a steady zone fades out over its
     * last ticks, which a warning must not do before its hit.
     */
    private static final int CHOIR_WARN_SPARE = 8;

    // ---- the chase ----
    // ---- real effects (Fx 2.0, stage c) ----
    /**
     * The seraph's gold: its light, beams and feathers; a paler gold for the thin light that aims; and a hot white-gold for
     * the nova's ring (a deep gold over the void reads brown).
     */
    public static final int GOLD = 0xFFD36B, PALE_GOLD = 0xFFEBB8, NOVA_GOLD = 0xFFF0C4;
    /**
     * Life of a pillar of light from the sky (a lance, a judgement strike), and how many ticks before its hit it starts:
     * it shoots down over {@code Fx2Hits.beamReach} (a sixth of its life: 2 ticks) and stands whole and full on its hit.
     * Its hit is the column over its circle (as the circle shows it); the circle-sized impact is the pool of light it
     * lands in ({@link #shatter}).
     */
    public static final int PILLAR_TICKS = 12, PILLAR_LEAD = 2;
    /**
     * A pillar's glow and core radius (a lance's; a judgement strike's a little bigger): a modest beam, the renderer's own
     * size for it, never a slab as wide as the circle.
     */
    public static final double PILLAR_WIDTH = 1.0, PILLAR_CORE = 0.45, JUDGEMENT_WIDTH = 1.2, JUDGEMENT_CORE = 0.55;
    /** Life of the nova's ring of light: it starts a tick before the impact and races out a tick past the last step. */
    public static final int NOVA_FX_TICKS = NOVA_TICKS + 2;
    /** Clip ticks of the stage changes' bursts (phase2 bursts open on 16, phase3's great beat on 20). */
    public static final int PHASE2_BURST = 16, PHASE3_BEAT = 20;
    /** Sprays of feathers the intro's opening cocoon, a stage change's burst and the death's dissolve throw off. */
    public static final int UNFURL_SPRAYS = 4, DISSOLVE_SPRAYS = 5;

    /** Flying, hover height and orbit while chasing a flying target. */
    public static final double CHASE_SPEED = 0.9, CHASE_HOVER = 1.5, CHASE_ORBIT = 4;
    /**
     * The chase starts at once for a target that glides or flies, and for one merely high above the ground once it has
     * been so for {@link BossAi#HIGH_TICKS} ticks (the flying rule's wait); it ends once the target has been down for
     * this many ticks (a drop off a ledge does not flip it).
     */
    public static final int CHASE_OFF_TICKS = 20;

    public AstralSeraph(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 2000;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1550).add(Attributes.ATTACK_DAMAGE, 18)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FLYING_SPEED, 0.6).add(Attributes.ARMOR, 18).add(Attributes.ARMOR_TOUGHNESS, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "astral_seraph"); }
    /** 1200 until the balance pass: its Standard fight within ±20 % of 1.1.0's (BALANCE.md, plan Task 33). */
    @Override public double baseMaxHealth() { return 1550; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.WHITE; }
    @Override protected String moveAnimation() { return "fly"; }
    /**
     * "main" blends 5 ticks, as every boss's: its halo and inner ring spin on their own ({@link #spinningBones()}), so no
     * clip keys them and no blend can turn them back the long way (stage b keyed them in whole symmetry steps per clip,
     * which is why it had no blend). With the blend the stages have postures of their own.
     */
    @Override protected int animTransition() { return 5; }

    /** The golden halo (12-fold) and the inner ring (8-fold) against it, each about its own z (they face forward). */
    private static final List<SpinningBone> SPINNING = List.of(new SpinningBone("halo", 0.75f, net.minecraft.core.Direction.Axis.Z),
            new SpinningBone("halo_inner", -1.1f, net.minecraft.core.Direction.Axis.Z));

    @Override
    public List<SpinningBone> spinningBones() {
        return SPINNING;
    }

    /**
     * Serene in stage 1, racing in stage 3; quicker in flight and in an attack, spinning up through a stage change,
     * sputtering while it is exhausted, and slowing as it dies (the halo dims and falls with it).
     */
    @Override
    public float spinSpeed(boolean moving) {
        if (scene() == BossScene.DEATH) return 0.2f;
        if (isStaggered()) return 0.3f;
        if (scene() == BossScene.TRANSITION) return 4.5f;
        if (scene() == BossScene.INTRO) return 2f;
        return (1 + 0.9f * Mth.clamp(phase(), 0, 2)) * (moving ? 1.3f : 1f) * (isAttacking() ? 1.8f : 1f);
    }
    @Override protected EntityType<? extends BossMinion> minionType() { return Stars.CRYSTAL_WARDEN.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    private Vec3 aimDir;
    private Telegraph aimZone;
    /** dive: where the skim starts and ends (the seraph's feet), and the strip. */
    private Vec3 diveStart, diveEnd;
    /** halo_disc: the lane's ends, and the disc while it flies. */
    private Vec3 discFrom, discTo;
    private List<Fx2.Handle> disc = List.of();
    /** radiant_nova: the ring's centre. */
    private Vec3 novaCentre;
    /** crystal_choir: where its crystals will rise. */
    private final List<BlockPos> choirSpots = new ArrayList<>();
    /** Game time the choir's wells (no arena edits) are over; the choir does not start again before. */
    private long choirUntil;
    /** Game time the pillars are still rising: they are not checked for broken crystals before. */
    private long pillarsRising;
    /** Whether the seraph chases a flying target now ({@link #chasingFlier()}), and for how long its target is up, or down. */
    private boolean chasing;
    private int aloftTicks, downTicks;
    private UUID chased;
    /** The choir's burst: its game time (saved, so a reload keeps it), whether its warning shows, the wells it bursts too. */
    private long choirBurstAt = -1;
    private boolean choirWarned;
    private final List<Vec3> choirWells = new ArrayList<>();
    private final List<WarningZone> choirWarnings = new ArrayList<>();
    /** The nova's ring of light while its attack runs (it starts a tick before the impact), as it was sent, or null. */
    private Fx2.Spec novaRing;

    /** The nova's ring as it was sent (what its steps strike with), or null outside the nova: a GameTest hook. */
    public Fx2.Spec novaRing() {
        return novaRing;
    }
    /** The choir's glow round each of its crystals, stopped as the crystal breaks or bursts; its wells' glows (no crystal). */
    private final java.util.Map<BlockPos, Fx2.Handle> choirGlow = new java.util.HashMap<>();
    private final List<Fx2.Handle> wellGlow = new ArrayList<>();

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 2: it dives through its target, blows it away and rains lances where it lands.
        combos.add(BossCombo.of("falling_light", "dive", "wing_gust", "light_lances").phase(1).weight(9).cooldown(400).range(4, 30));
    }

    private void registerStageOne() {
        // Star crystals fall where each player is going: three waves, a circle under each lance as it falls.
        attacks.add(BossAttack.of("light_lances").range(0, 40).cooldown(80).weight(13)
                .windup(LANCE_FALL + 2).active((LANCE_WAVES - 1) * LANCE_STEP + 2).recovery(16)
                .onTick((b, t, i) -> {
                    // Wave k lands k * LANCE_STEP ticks after the impact, so it starts falling LANCE_FALL ticks before.
                    int k = i - (b.currentAttack().impactTick() - LANCE_FALL);
                    if (k < 0 || k % LANCE_STEP != 0 || k / LANCE_STEP >= LANCE_WAVES) return;
                    for (LivingEntity e : lanceTargets(t)) lanceAt(e);
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 1.6f);
                }));

        // A gust of its wings down a cone toward its target: it hurts and blows everyone in it away.
        attacks.add(BossAttack.of("wing_gust").range(0, GUST_REACH).cooldown(70).weight(11)
                .windup(14).active(4).recovery(14)
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(aimGround(position(), t), aimDir, GUST_HALF_ANGLE, GUST_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(position().add(aimDir));
                })
                .onImpact((b, t, i) -> gust(aimZone, aimDir)));

        // Gap closer: rears up, swoops down to its target's spot and skims through it along the strip.
        attacks.add(BossAttack.of("dive").gapCloser().range(4, 30).cooldown(90).weight(11)
                .windup(DIVE_WINDUP).active(DIVE_SEGMENTS + 2).recovery(16)
                .when((b, t) -> isEnemy(t)) // never dives at a target it could not hit (creative)
                .onStart((b, t, i) -> {
                    planDive(t);
                    telegraph(aimZone);
                    playSound(SoundEvents.PHANTOM_SWOOP, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (i < DIVE_SWOOP_FROM) {
                        holdFacing(diveStart.add(aimDir.scale(4)));
                        return;
                    }
                    holdFacing(position().add(aimDir));
                    if (i < DIVE_WINDUP) moveToward(diveStart, DIVE_WINDUP - i);           // the swoop: there on the impact
                    else if (i < DIVE_WINDUP + DIVE_SEGMENTS) moveToward(diveEnd, DIVE_WINDUP + DIVE_SEGMENTS - i); // the skim
                })
                .onImpact((b, t, i) -> diveSkim()));

        // Its halo, thrown low along a line toward its target: it hangs at the end and comes back the same way.
        attacks.add(BossAttack.of("halo_disc").range(4, 20).cooldown(100).weight(11)
                .windup(14).active(DISC_OUT + DISC_HANG + DISC_BACK + 1).recovery(14)
                .onStart((b, t, i) -> {
                    hint("halo_disc");
                    aimDir = flatDirTo(t);
                    discFrom = aimGround(position().add(aimDir.scale(DISC_FROM)), t);
                    discTo = discFrom.add(aimDir.scale(DISC_REACH));
                    aimZone = Telegraph.line(discFrom, discTo, DISC_HALF_WIDTH);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_POWER_SELECT, 1.5f, 1.8f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(position().add(aimDir));
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    throwDisc();
                })
                .onEnd((b, t, i) -> {
                    for (Fx2.Handle d : disc) d.stop(); // a cut throw's disc goes with it (attackFx stops it too)
                    disc = List.of();
                }));
    }

    private void registerStageTwo() {
        // A ring of light races out from under it over the whole arena: jump over it.
        attacks.add(BossAttack.of("radiant_nova").phase(1).range(0, NOVA_RADIUS).cooldown(160).weight(10)
                .windup(20).active(NOVA_TICKS + 1).recovery(16)
                .onStart((b, t, i) -> {
                    hint("radiant_nova");
                    novaCentre = lowGround(position(), t.getY());
                    aimZone = Telegraph.circle(novaCentre, NOVA_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.4f);
                })
                .onTick((b, t, i) -> {
                    int impact = b.currentAttack().impactTick();
                    // Light gathering on the ground under it as it curls into its wings; its ring starts a tick before the
                    // impact, so on the impact it covers what the first step strikes (nova).
                    if (i == 0) attackFx(Fx2.pool(novaCentre, 2.4, impact + 3).material(Fx2.Material.LIGHT).color(GOLD));
                    if (i == impact - 1) {
                        Fx2.Spec ring = novaSpec(novaCentre);
                        novaRing = StarFx.drawn(attackFx(ring), ring); // as sent (its seed filled in): what its steps strike with
                    }
                })
                .onImpact((b, t, i) -> nova())
                .onEnd((b, t, i) -> {
                    novaRing = null;
                }));

        // Blade feathers sweep down a cone toward its target, in three volleys.
        attacks.add(BossAttack.of("feather_storm").phase(1).range(0, FEATHER_REACH + 2).cooldown(110).weight(10)
                .windup(14).active((FEATHER_VOLLEYS - 1) * FEATHER_GAP + 2).recovery(16)
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(aimGround(position(), t), aimDir, FEATHER_HALF_ANGLE, FEATHER_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5f, 0.9f);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aimDir)))
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    featherVolleys(aimZone, aimDir);
                }));

        // Two Crystal Wardens appear around it (at most its cap of minions alive: 4, at tier IV 6).
        attacks.add(BossAttack.of("crystal_wardens").phase(1).range(0, 40).cooldown(600).weight(6)
                .windup(16).active(4).recovery(14)
                .when((b, t) -> minionsEnabled() && minionCount() < maxMinions() - 1)
                .onStart((b, t, i) -> playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.5f, 0.6f))
                .onImpact((b, t, i) -> {
                    summonMinions(WARDENS_SUMMONED);
                    // Star shards flung out low to its sides from its hands, where the wardens appear; a few glints.
                    Vec3 c = chest();
                    float face = yBodyRot * Mth.DEG_TO_RAD;
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3 out = new Vec3(Math.cos(face + side * Math.PI / 2), 0, Math.sin(face + side * Math.PI / 2));
                        fx(Fx2.debris(c, lowGround(c.add(out.scale(3.5)), getY()), 1.6, Fx2.Piece.STAR, 24).count(6).height(0.8));
                    }
                    sl().sendParticles(ParticleTypes.GLOW, getX(), getY() + getBbHeight() / 2, getZ(), 6, 1.2, 1.2, 1.2, 0.05);
                    playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 0.5f);
                }));
    }

    private void registerStageThree() {
        // Ultimate: three star crystals rise round it and heal it while they stand; the unbroken ones burst.
        // The cooldown is a heal limit: a faster attack pace never shortens it (cooldownNeverShortened, spec §1).
        attacks.add(BossAttack.of("crystal_choir").ultimate().phase(2).range(0, 30).cooldown(600).cooldownNeverShortened().weight(9)
                .windup(18).active(6).recovery(14)
                .when((b, t) -> level().getGameTime() >= choirUntil && choirCrystals().isEmpty())
                .onStart((b, t, i) -> {
                    hint("crystal_choir");
                    planChoir(t);
                    for (BlockPos p : choirSpots) telegraph(Telegraph.circle(Vec3.atBottomCenterOf(p), 1.2));
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> raiseChoir()));

        // A beam from the sky strikes where its target stood a moment ago, four times: keep moving.
        attacks.add(BossAttack.of("judgement_beam").phase(2).range(0, 32).cooldown(140).weight(10)
                .windup(BEAM_DELAY + 2).active((BEAM_STRIKES - 1) * BEAM_STEP + 2).recovery(16)
                .onStart((b, t, i) -> {
                    hint("judgement_beam");
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2.5f, 0.6f);
                    // Strike k lands k * BEAM_STEP ticks after the impact; its circle shows BEAM_DELAY ticks before, where the
                    // target stands then (onStart runs a tick before onTick(0)).
                    int impact = b.currentAttack().impactTick();
                    for (int k = 0; k < BEAM_STRIKES; k++) later(1 + impact - BEAM_DELAY + k * BEAM_STEP, () -> beamMark(t));
                }));
    }

    // ------------------------------------------------------------------ attack parts

    /**
     * Its ambient accent in place of vanilla's particles round it: every {@link StarFx#AMBIENT_EVERY} ticks (never in its
     * intro: its cocoon throws its own feathers as it opens) a single feather of light drifts off one of its wings (in
     * turn), down and away (one-piece feather debris, too short to be stored for late joiners).
     */
    @Override
    public void tick() {
        super.tick();
        if (!StarFx.ambientDue(this)) return;
        double side = (tickCount / StarFx.AMBIENT_EVERY) % 2 == 0 ? 1 : -1;
        Vec3 wing = modelPoint(new Vec3(17 * side, 40, 10));
        Vec3 away = wing.subtract(position()).multiply(1, 0, 1).normalize();
        fx(Fx2.debris(wing, wing.add(away.scale(1.6)).add(0, -3, 0), 0.6, Fx2.Piece.FEATHER, 36).count(1).height(0.3)
                .inner(FEATHER_SIZE * 0.75).color(GOLD));
    }

    /** The direction to a target, flat (along the ground); the way the seraph faces when it stands on top of it. */
    private Vec3 flatDirTo(LivingEntity target) {
        Vec3 d = target.position().subtract(position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : flat.normalize();
    }

    /**
     * The ground under a point, looked for from {@code refY} (the height of whom the attack aims at: the seraph flies high
     * above the ground it strikes). Its no-ground answer (rule 4.8): {@code refY} itself, the height of the creature it
     * aims at, so a zone over the void still lies where that creature is.
     */
    public Vec3 lowGround(Vec3 p, double refY) {
        double y = ZoneGround.groundY(level(), Mth.floor(p.x), Mth.floor(p.z), refY, 16);
        return new Vec3(p.x, Double.isNaN(y) ? refY : y, p.z);
    }

    /**
     * Where a move aimed at {@code t} lies at the point {@code p}: for a target in the air ({@link #aloft}) at its height,
     * so a flier is inside the zone it is shown (as with no ground under it, the target's height is the answer); else on
     * the ground ({@link #lowGround}).
     */
    public Vec3 aimGround(Vec3 p, LivingEntity t) {
        if (aloft(t)) return new Vec3(p.x, t.getY(), p.z);
        // From its feet down at the point (ZoneGround.groundUnder): never on a roof over it; none there, lowGround's answer.
        Vec3 g = groundAtFeet(p.x, p.z, t.getY());
        return g != null ? g : lowGround(p, t.getY());
    }

    /**
     * Whether a creature is in the air for the seraph's aim and its chase: gliding, flying ({@code abilities.flying}: a
     * creative-style flight a modpack grants in survival), or more than {@link BossAi#FLY_HEIGHT} blocks above the ground.
     */
    public static boolean aloft(LivingEntity t) {
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || BossAi.heightAboveGround(t) > BossAi.FLY_HEIGHT;
    }

    /** The seraph's chest, where its gust starts. */
    private Vec3 chest() {
        return position().add(0, getBbHeight() * 0.55, 0);
    }

    /**
     * Where a lance aimed at {@code e} leads it to: {@link #LANCE_LEAD} ticks ahead, going by how it moves now, level. A
     * player's walking never shows in its delta movement on the server (the server only sets that from pushes, and a test
     * player keeps its last knockback in it for ever), so a player's is its last move as its client sent it
     * ({@code getKnownMovement}: zero for a mock player, which sends none); anything else's is its delta movement (the
     * Sun Herald's rain leads the same way). A GameTest hook.
     */
    public Vec3 lanceLead(LivingEntity e) {
        return e.position().add(e.getKnownMovement().multiply(LANCE_LEAD, 0, LANCE_LEAD));
    }

    /** The lances' targets: the attack's target and every other enemy player within 40 blocks. */
    private Set<LivingEntity> lanceTargets(LivingEntity t) {
        Set<LivingEntity> out = new LinkedHashSet<>();
        if (t != null && isEnemy(t)) out.add(t);
        for (LivingEntity e : enemiesIn(position(), 40)) if (e instanceof Player) out.add(e);
        return out;
    }

    /**
     * One lance at where {@code e} will be (on the ground, or where a flier flies): its circle fills while a thin, pale
     * light aims at it from the sky; then the lance, a pillar of golden light, shoots down onto the circle
     * ({@link #lanceSpec}) and, as it lands, strikes the column over the circle (what the circle shows) and lights the
     * whole circle (a pool of light as big as it, {@link #shatter}), shattering into star shards there.
     */
    private void lanceAt(LivingEntity e) {
        Vec3 lead = lanceLead(e);
        double jx = Mth.clamp(random.nextGaussian() * 0.5, -LANCE_JITTER, LANCE_JITTER), jz = Mth.clamp(random.nextGaussian() * 0.5, -LANCE_JITTER, LANCE_JITTER);
        Vec3 at = aimGround(new Vec3(lead.x + jx, 0, lead.z + jz), e);
        Telegraph zone = Telegraph.circle(at, LANCE_RADIUS);
        telegraph(zone, stageColor(), LANCE_FALL);
        Fx2.Spec pillar = lanceSpec(at);
        attackFx(guideSpec(at, LANCE_HEIGHT, LANCE_FALL));
        later(LANCE_FALL - PILLAR_LEAD, () -> attackFx(pillar));
        later(LANCE_FALL, () -> {
            shatter(at, LANCE_RADIUS, 10);
            for (LivingEntity hit : enemiesInColumn(zone, LANCE_HEIGHT)) strikeHazard(hit, LANCE_DAMAGE);
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2f, 0.8f);
        });
    }

    /**
     * A lance falling harmlessly (the stage change's, during its scene: no zone and no hit, spec 1.6): its aim, its
     * pillar of light and its shatter, unless the seraph is dead (laterUnlessDead: an effect of the stage change, not of
     * an attack).
     */
    private void harmlessLance(Vec3 at) {
        fx(guideSpec(at, LANCE_HEIGHT, LANCE_FALL));
        laterUnlessDead(LANCE_FALL - PILLAR_LEAD, () -> fx(lanceSpec(at)));
        laterUnlessDead(LANCE_FALL, () -> {
            shatter(at, LANCE_RADIUS, 6);
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5f, 0.8f);
        });
    }

    /** A lance's pillar of light: from {@link #LANCE_HEIGHT} up straight down onto {@code at} ({@link #pillarSpec}). */
    public static Fx2.Spec lanceSpec(Vec3 at) {
        return pillarSpec(at, LANCE_HEIGHT, PILLAR_WIDTH, PILLAR_CORE);
    }

    /** A judgement strike's pillar of light: from {@link #BEAM_HEIGHT} up onto {@code at}, pulsing ({@link #pillarSpec}). */
    public static Fx2.Spec judgementSpec(Vec3 at) {
        return pillarSpec(at, BEAM_HEIGHT, JUDGEMENT_WIDTH, JUDGEMENT_CORE).with(Fx2.PULSE);
    }

    /** A pillar of golden light from {@code height} blocks up onto {@code at}, {@link #PILLAR_TICKS} long. */
    static Fx2.Spec pillarSpec(Vec3 at, double height, double width, double core) {
        return Fx2.beam(at.add(0, height, 0), at, width, PILLAR_TICKS).inner(core).color(GOLD);
    }

    /** The thin, pale, flickering light that aims a strike from the sky at its circle while it fills (looks only). */
    public static Fx2.Spec guideSpec(Vec3 at, double height, int ticks) {
        return Fx2.beam(at.add(0, height, 0), at, 0.16, ticks).inner(0.05).color(PALE_GOLD).with(Fx2.PULSE);
    }

    /**
     * Where a pillar of light lands: the whole circle lights up (a pool of light exactly the circle's size: what it strikes
     * is what lights), star shards burst over it.
     */
    private void shatter(Vec3 at, double radius, int shards) {
        fx(Fx2.debris(at.add(0, 0.4, 0), at, radius + 0.4, Fx2.Piece.STAR, 26).count(shards).height(1.4).inner(0.27));
        fx(impactSpec(at, radius));
    }

    /** The pool of light a pillar of light lands in: as big as its circle, a moment long. A GameTest hook too. */
    public static Fx2.Spec impactSpec(Vec3 at, double radius) {
        return Fx2.pool(at, radius, 14).height(0.2).material(Fx2.Material.LIGHT).color(NOVA_GOLD);
    }

    /** Crystal chips where a crystal appears or shatters (an accent). */
    private void shatterBurst(Vec3 at, int bits) {
        sl().sendParticles(crystalBits(), at.x, at.y + 0.5, at.z, bits, 0.6, 0.6, 0.6, 0.2);
    }

    /** The running attack's effects still running: a GameTest hook. */
    public List<Fx2.Handle> runFx() {
        return attackFx();
    }

    /**
     * A fan of rays of light from {@code o} down over a cone zone, for a moment: the cone a blow sweeps, drawn the instant
     * it lands.
     */
    private void rays(Vec3 o, Telegraph zone, Vec3 dir, double halfAngle, double reach, int n) {
        for (int k = 0; k < n; k++) {
            double a = Math.toRadians(-halfAngle * 0.9 + 1.8 * halfAngle * k / (n - 1));
            Vec3 end = zone.origin().add(dir.yRot((float) a).scale(reach * 0.95)).add(0, 0.15, 0);
            fx(Fx2.beam(o, end, 0.2, 7).inner(0.06).color(GOLD));
        }
    }

    /**
     * A spray of golden feathers of light ({@code Fx2.Piece.FEATHER}, tinted: they glow) from {@code from}, swinging down
     * on the air toward {@code to} (within {@code spread} of it), fading after {@code ticks}.
     */
    private void feathers(Vec3 from, Vec3 to, double spread, int count, int ticks) {
        fx(Fx2.debris(from, to, spread, Fx2.Piece.FEATHER, ticks).count(count).height(0.6).inner(FEATHER_SIZE).color(GOLD));
    }

    /** How big its feathers of light are (blocks): a blade feather, twice a plain feather's size, to read in a fight. */
    public static final double FEATHER_SIZE = 0.55;
    /**
     * Where a cone's feathers are thrown from (blocks over the cone's apex, along it), and how long they fly: low over
     * the cone, so they sweep out over it (a feather falls slowly: thrown from the chest they would drift at its height).
     */
    public static final double CONE_FEATHERS_UP = 2.2, CONE_FEATHERS_OUT = 1.5;
    public static final int CONE_FEATHERS_TICKS = 30;

    /**
     * Three sprays of golden feathers of light sweeping out over a cone zone (low over it, to its far half), {@code count}
     * a spray: the blow's feathers flying over what it strikes.
     */
    private void coneFeathers(Telegraph zone, Vec3 dir, double halfAngle, double reach, int count) {
        Vec3 from = zone.origin().add(dir.scale(CONE_FEATHERS_OUT)).add(0, CONE_FEATHERS_UP, 0);
        for (int n = -1; n <= 1; n++) {
            Vec3 d = dir.yRot((float) Math.toRadians(n * halfAngle * 0.55));
            fx(Fx2.debris(from, zone.origin().add(d.scale(reach * 0.7)), 2.4, Fx2.Piece.FEATHER, CONE_FEATHERS_TICKS).count(count)
                    .height(0.25).inner(FEATHER_SIZE).color(GOLD));
        }
    }

    /**
     * The wing gust's hit: everyone in the zone it showed (on the ground, or at a flier's height: then only who flies
     * there, never a teammate on the ground under it), hurt and blown along it. Its clouds blow from the chest into the
     * zone's middle.
     */
    private void gust(Telegraph zone, Vec3 dir) {
        Vec3 o = chest();
        Vec3 down = zone.origin().add(dir.scale(GUST_REACH * 0.6)).subtract(o).normalize();
        // Its wings beat light down the whole cone (a fan of rays, for a moment), golden feathers torn off and blown down
        // it, a few clouds of the air it moved.
        rays(o, zone, dir, GUST_HALF_ANGLE, GUST_REACH, 7);
        coneFeathers(zone, dir, GUST_HALF_ANGLE, GUST_REACH, 7);
        for (LivingEntity e : enemiesIn(zone)) {
            hitTarget(e, GUST_DAMAGE);
            e.push(dir.x * GUST_PUSH, GUST_LIFT, dir.z * GUST_PUSH);
            e.hurtMarked = true;
        }
        playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 1.3f);
    }

    /**
     * The dive's plan, as it starts: the strip from {@link #DIVE_BEFORE} short of where its target stands to
     * {@link #DIVE_SEGMENTS} segments on, along the ground (cut short so it ends within the home leash, where the
     * anti-cheese would pull it back), and the skim's ends at the seraph's feet over it.
     */
    private void planDive(LivingEntity t) {
        aimDir = flatDirTo(t);
        Vec3 start = aimGround(t.position().subtract(aimDir.scale(DIVE_BEFORE)), t); // a flier: at its height
        double length = DIVE_SEGMENTS * DIVE_SPACING;
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4;
        while (length > DIVE_SPACING) {
            Vec3 end = start.add(aimDir.scale(length));
            if (Math.hypot(end.x - home.x, end.z - home.z) <= max) break;
            length -= DIVE_SPACING;
        }
        Vec3 end = start.add(aimDir.scale(length));
        diveStart = start.add(0, 0.2, 0);
        diveEnd = new Vec3(end.x, diveStart.y, end.z);
        aimZone = Telegraph.line(start, end, DIVE_HALF_WIDTH);
    }

    /** One step of a scripted flight: the rest of the way to {@code to}, shared out over the ticks left (blocked by walls). */
    private void moveToward(Vec3 to, int ticksLeft) {
        Vec3 rest = to.subtract(position());
        move(MoverType.SELF, rest.scale(1.0 / Math.max(1, ticksLeft)));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    /**
     * The skim's hits: segment k of the strip k ticks after the impact (segment 0 now), as the seraph passes it; each
     * enemy once. The later ones come through later(), so a cut dive stops hitting, and a zone over the segments still to
     * come fills with the seraph's front.
     */
    private void diveSkim() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir, from = aimZone.origin();
        double length = aimZone.length();
        int segments = Math.max(1, (int) Math.round(length / DIVE_SPACING));
        if (segments > 1) {
            Vec3 second = from.add(dir.scale(DIVE_SPACING));
            telegraph(Telegraph.line(second, from.add(dir.scale(length)), DIVE_HALF_WIDTH), stageColor(), segments - 1);
        }
        attackFx(diveTrail(from, dir, length, segments));
        playSound(SoundEvents.PHANTOM_BITE, 2f, 0.6f);
        for (int k = 0; k < segments; k++) {
            Vec3 a = from.add(dir.scale(k * DIVE_SPACING)), z = from.add(dir.scale((k + 1) * DIVE_SPACING));
            Runnable pass = () -> {
                for (LivingEntity e : enemiesIn(Telegraph.line(a, z, DIVE_HALF_WIDTH))) {
                    if (hit.contains(e.getUUID()) || !strike(e, DIVE_DAMAGE)) continue; // swallowed: tried again further on
                    hit.add(e.getUUID());
                    e.push(dir.x * 0.6, 0.6, dir.z * 0.6);
                    e.hurtMarked = true;
                }
            };
            if (k == 0) pass.run();
            else later(k, pass);
        }
    }

    /**
     * The dive's streak of light: at its chest's height along the strip, its head with the seraph (one segment a tick:
     * a tube's head comes in a quarter of its life), thin where it began, broad where it ends, fading back to front after.
     */
    private Fx2.Spec diveTrail(Vec3 from, Vec3 dir, double length, int segments) {
        double h = 0.2 + getBbHeight() * 0.55;
        return Fx2.tube(from.add(0, h, 0), from.add(dir.scale(length)).add(0, h, 0), 0.16, 4 * segments).inner(0.5)
                .material(Fx2.Material.LIGHT).color(GOLD);
    }

    /**
     * The halo leaves its hand: a spinning golden sun disc of light (two flat spinning cones of light back to back, a lens
     * with a bright rim: {@link #discSheet}, re-aimed onto the disc every tick, {@code Fx2.Handle.aim}) that flies along the
     * lane ({@link #DISC_OUT} ticks), hangs at its end,
     * spinning ({@link #DISC_HANG}; its last tick there is the turn, so the far end gets its return hit too), and flies
     * back ({@link #DISC_BACK}). Each tick it hits whoever is within reach of it on the lane, once on the way out and once
     * on the way back; a victim of its outward hit loses that hit's immunity before the return hit, which may come
     * within 10 ticks of it near the far end (this run's own victims only). Every step after the first comes through
     * later(): a cut throw stops where it is (onEnd takes the disc away).
     */
    private void throwDisc() {
        Vec3 from = discFrom, to = discTo;
        Telegraph lane = aimZone;
        Set<UUID> out = new HashSet<>(), back = new HashSet<>();
        int total = DISC_OUT + DISC_HANG + DISC_BACK;
        Vec3 c0 = from.add(0, DISC_HEIGHT, 0);
        // the disc: a sheet of light re-aimed every tick, already open as it leaves the hand (started in its past)
        List<Fx2.Handle> sheets = List.of(attackFx(fxStartedAgo(discSheet(c0, 1, total), DISC_OPEN)),
                attackFx(fxStartedAgo(discSheet(c0, -1, total), DISC_OPEN)));
        disc = sheets;
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 1.4f);
        // Its light: a streak behind it on its way out (a tube's head comes in a quarter of its life: with the disc), a
        // ring of light where it hangs, and a streak back with it; each goes as the disc turns or is caught.
        Vec3 lift = new Vec3(0, DISC_HEIGHT, 0);
        Fx2.Handle[] trail = {attackFx(discTrail(from.add(lift), to.add(lift), DISC_OUT))};
        for (int k = 0; k <= total; k++) {
            int step = k;
            Runnable fly = () -> {
                if (step == DISC_OUT) attackFx(Fx2.pool(to.add(lift).add(0, -0.08, 0), 1.15, DISC_HANG + 7).inner(0.72)
                        .material(Fx2.Material.LIGHT).color(GOLD));
                if (step == DISC_OUT + DISC_HANG - 1) trail[0].stop();
                if (step == DISC_OUT + DISC_HANG) trail[0] = attackFx(discTrail(to.add(lift), from.add(lift), DISC_BACK));
                if (step == total) trail[0].stop();
                boolean outward = step < DISC_OUT + DISC_HANG;
                Vec3 at = discAt(from, to, step);
                // the drawn disc is aimed where the disc will be two ticks on (a re-aim reaches the screen two ticks
                // after it is sent), so it is drawn where it hits
                Vec3 shown = discAt(from, to, Math.min(total, step + DISC_LEAD)).add(0, DISC_HEIGHT, 0);
                for (int n = 0; n < sheets.size(); n++) sheets.get(n).aim(shown.add(0, n == 0 ? DISC_LENS : -DISC_LENS, 0), shown);
                Set<UUID> seen = outward ? out : back;
                for (LivingEntity e : enemiesIn(Telegraph.circle(at, DISC_HIT))) {
                    if (!lane.contains(e.position()) || seen.contains(e.getUUID())) continue;
                    if (!outward && out.contains(e.getUUID())) e.invulnerableTime = 0; // its own outward hit's immunity
                    if (!strike(e, DISC_DAMAGE)) continue; // swallowed whole: tried again while the disc reaches it
                    seen.add(e.getUUID());
                    playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 1.4f);
                }
                if (step == total) sheets.forEach(Fx2.Handle::stop);
            };
            if (step == 0) fly.run();
            else later(step, fly);
        }
    }

    /** The disc's streak of light from {@code a} to {@code b}, its head with the disc ({@code ticks} on the way). */
    private static Fx2.Spec discTrail(Vec3 a, Vec3 b, int ticks) {
        return Fx2.tube(a, b, 0.2, 4 * ticks).material(Fx2.Material.LIGHT).color(GOLD);
    }

    /** Where the disc is (on the ground of its lane) {@code step} ticks into its throw: out, hanging, back. */
    private static Vec3 discAt(Vec3 from, Vec3 to, int step) {
        boolean outward = step < DISC_OUT + DISC_HANG;
        double u = step <= DISC_OUT ? step / (double) DISC_OUT
                : outward ? 1 : 1 - (step - DISC_OUT - DISC_HANG) / (double) DISC_BACK;
        return from.add(to.subtract(from).scale(u));
    }

    /** The disc's radius, and how far each of its two cones of light stands off its middle (a lens, thicker at its hub). */
    public static final double DISC_RADIUS = 0.85, DISC_LENS = 0.16;
    /** The disc's gold: deeper than the seraph's own (a light sheet pales toward white where it is seen edge-on). */
    public static final int DISC_GOLD = 0xFFB52E;
    /** Ticks into its own life a disc sheet starts (it is open as it leaves the hand); ticks its re-aims lead the disc. */
    private static final int DISC_OPEN = 10, DISC_LEAD = 2;

    /**
     * One half of the thrown disc at {@code centre}: a flat spinning cone of golden light, its narrow hub
     * {@link #DISC_LENS} above ({@code side} 1) or below (-1) the middle and its wide rim in the middle plane, so the two
     * make a spinning lens of light with a bright rim (a funnel's band), re-aimed onto the disc every tick. Looks only:
     * the disc's hit is the circle round it.
     */
    static Fx2.Spec discSheet(Vec3 centre, int side, int total) {
        return Fx2.funnelAlong(centre.add(0, side * DISC_LENS, 0), centre, DISC_RADIUS, DISC_OPEN + total + 4).inner(0.02)
                .material(Fx2.Material.LIGHT).color(DISC_GOLD);
    }

    /**
     * The nova's ring of light ({@link #novaSpec}): it started a tick before the impact under the seraph and races out
     * {@link #NOVA_SPEED} blocks a tick past {@link #NOVA_RADIUS}; each tick it hits whoever its band crosses now, read
     * from the ring drawn ({@code Fx2Hits.poolRadius} and {@code poolInner}: step k is the ring k + 1 ticks into it, its
     * middle at k times the speed, {@link #NOVA_BAND} each side of it), on the ground (jumping clears it), once. A zone
     * the size of the nova fills with the ring's front. The steps come through later(), so a cut nova stops (and its
     * ring with it).
     */
    private void nova() {
        Vec3 c = novaCentre;
        Fx2.Spec ringFx = novaRing != null ? novaRing : novaSpec(c);
        Set<UUID> hit = new HashSet<>();
        telegraph(Telegraph.circle(c, NOVA_RADIUS), stageColor(), NOVA_TICKS);
        playSound(SoundEvents.BEACON_DEACTIVATE, 3f, 1.6f);
        for (int k = 0; k <= NOVA_TICKS; k++) {
            int step = k;
            Runnable ring = () -> {
                Telegraph band = novaBand(ringFx, step);
                for (LivingEntity e : enemiesIn(band)) {
                    if (e.getY() - c.y > NOVA_JUMP || hit.contains(e.getUUID())) continue;
                    if (strikeHazard(e, NOVA_DAMAGE)) hit.add(e.getUUID()); // swallowed: tried again while the band crosses it
                }
            };
            if (step == 0) ring.run();
            else later(step, ring);
        }
    }

    /**
     * The nova's ring of light: a ring pool on the ground at {@code c} spreading at constant speed ({@code Fx2.SPREAD}),
     * {@link #NOVA_SPEED} blocks a tick over {@link #NOVA_FX_TICKS}, its band {@code 2 NOVA_BAND} wide.
     */
    public static Fx2.Spec novaSpec(Vec3 c) {
        double r = NOVA_SPEED * NOVA_FX_TICKS;
        return Fx2.pool(c, r, NOVA_FX_TICKS).inner(r - 2 * NOVA_BAND).height(0.3).material(Fx2.Material.LIGHT).color(NOVA_GOLD)
                .with(Fx2.SPREAD);
    }

    /** What the nova's step {@code k} strikes: the band of its ring drawn now, k + 1 ticks into it. A GameTest hook too. */
    public static Telegraph novaBand(Fx2.Spec ring, int k) {
        return Telegraph.ring(ring.from(), Fx2Hits.poolInner(ring, k + 1), Fx2Hits.poolRadius(ring, k + 1));
    }

    /**
     * The feather storm's volleys: now, then every {@link #FEATHER_GAP} ticks (each lands on a player still in the cone);
     * each hits everyone in the zone it showed once (on the ground, or at a flier's height). Each volley throws three
     * sprays of golden feathers of light down the cone, fanning out over it.
     */
    private void featherVolleys(Telegraph zone, Vec3 dir) {
        for (int k = 0; k < FEATHER_VOLLEYS; k++) {
            Runnable volley = () -> {
                Vec3 from = position().add(0, getBbHeight() * 0.6, 0);
                rays(from, zone, dir, FEATHER_HALF_ANGLE, FEATHER_REACH, 5); // the volley lands: light down the cone
                coneFeathers(zone, dir, FEATHER_HALF_ANGLE, FEATHER_REACH, 10);
                for (LivingEntity e : enemiesIn(zone)) hitTarget(e, FEATHER_DAMAGE);
                playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 1.8f);
            };
            if (k == 0) volley.run();
            else later(k * FEATHER_GAP, volley);
        }
    }

    /**
     * One judgement strike's warning: a circle where its target is now (on the ground, or at a flier's height), full in
     * {@link #BEAM_DELAY} ticks, a thin light aiming at it from the sky meanwhile; then the beam, a pulsing pillar of warm
     * golden light, shoots down there ({@link #judgementSpec}), lights the whole circle and strikes its column (the whole
     * column under the sky). Nothing for a target gone or no longer an enemy.
     */
    private void beamMark(LivingEntity t) {
        if (t == null || !t.isAlive() || t.level() != level() || !isEnemy(t)) return;
        Vec3 at = aimGround(t.position(), t);
        Telegraph zone = Telegraph.circle(at, BEAM_RADIUS);
        telegraph(zone, stageColor(), BEAM_DELAY);
        Fx2.Spec pillar = judgementSpec(at);
        attackFx(guideSpec(at, BEAM_HEIGHT, BEAM_DELAY));
        later(BEAM_DELAY - PILLAR_LEAD, () -> attackFx(pillar));
        later(BEAM_DELAY, () -> {
            shatter(at, BEAM_RADIUS, 7);
            for (LivingEntity e : enemiesInColumn(zone, BEAM_HEIGHT)) strikeHazard(e, BEAM_DAMAGE);
            playSound(SoundEvents.BEACON_DEACTIVATE, 2f, 0.8f);
        });
    }

    // ------------------------------------------------------------------ the choir

    /** The choir's crystals standing now (read from the saved arena record: also after a reload). */
    public List<BlockPos> choirCrystals() {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : arena().positions(CHOIR)) if (level().getBlockState(p).is(Stars.STAR_CRYSTAL.get())) out.add(p);
        return out;
    }

    /**
     * Where the choir's crystals will rise: {@link #CHOIR_CRYSTALS} spots {@link #CHOIR_RADIUS} blocks round the ground
     * under the seraph, 120 degrees apart, each with two blocks of free space over sturdy ground (a pedestal and its
     * crystal). A spot with no such place near it is left out.
     */
    private void planChoir(LivingEntity t) {
        choirSpots.clear();
        Vec3 c = lowGround(position(), t.getY());
        double base = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < CHOIR_CRYSTALS; k++) {
            BlockPos spot = freeSpot(c, base + k * Math.PI * 2 / CHOIR_CRYSTALS, CHOIR_RADIUS, 2);
            if (spot != null) choirSpots.add(spot);
        }
    }

    /**
     * The crystals rise, each on a pedestal of starlit starstone: timed arena edits tagged {@link #CHOIR}, which end by
     * themselves after {@link #CHOIR_TICKS} (also
     * with the seraph unloaded or after a restart). While they stand they heal it ({@link #passiveTick}); the unbroken
     * ones burst after {@link #CHOIR_TICKS} (ultimate damage), their zones showing {@link #CHOIR_WARN} ticks before. The
     * burst's time is saved and the burst comes from {@link #passiveTick}, so a reload keeps it. A crystal the arena
     * refuses becomes a well (a steady zone, no healing) that bursts with the others (wells do not survive a reload).
     */
    private void raiseChoir() {
        long now = level().getGameTime();
        List<Vec3> wells = new ArrayList<>();
        ArenaEdits.Group choir = arena().group(CHOIR, now + CHOIR_TICKS + 2);
        for (BlockPos p : choirSpots) {
            // A crystal on a pedestal of starlit starstone (so it stands out in the fight); refused either way, a well.
            boolean base = choir.set(p, Stars.STARLIT_STARSTONE.get().defaultBlockState());
            if (base && choir.set(p.above(), crystal())) {
                shatterBurst(Vec3.atBottomCenterOf(p.above()), 6);
                // A column of light shoots up from it as it lights, and it glows on the ground round its pedestal while
                // it stands (choirGlow: gone as it breaks).
                Vec3 top = Vec3.atCenterOf(p.above());
                fx(Fx2.beam(top, top.add(0, 9, 0), 0.7, 20).inner(0.22).color(GOLD));
                choirGlow.put(p.above(), fx(choirGlowSpec(Vec3.atBottomCenterOf(p))));
            } else {
                if (base) arena().restore(List.of(p));
                Vec3 at = Vec3.atBottomCenterOf(p);
                wells.add(at);
                wellGlow.add(fx(choirGlowSpec(at))); // no crystal to break: kept until the burst
                Hazard.start(this, Telegraph.circle(at, 1.2), CHOIR_TICKS, 20,
                        e -> e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0), this));
            }
        }
        if (!wells.isEmpty()) choirUntil = now + CHOIR_TICKS;
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 0.6f);
        choirBurstAt = now + CHOIR_TICKS;
        choirWarned = false;
        choirWells.clear();
        choirWells.addAll(wells);
    }

    /** Ends the choir's glows (its burst, or nothing left to burst). */
    private void endChoirGlow() {
        choirGlow.values().forEach(Fx2.Handle::stop);
        choirGlow.clear();
        wellGlow.forEach(Fx2.Handle::stop);
        wellGlow.clear();
    }

    /** The glow of light on the ground round a choir crystal's pedestal (or on its well) for the choir's whole time. */
    public static Fx2.Spec choirGlowSpec(Vec3 at) {
        return Fx2.pool(at, 1.6, CHOIR_TICKS).inner(0.4).material(Fx2.Material.LIGHT).color(GOLD);
    }

    /** The choir's burst time (game time), or -1: a GameTest hook. */
    public long choirBurstAt() {
        return choirBurstAt;
    }

    /**
     * The choir's warning and burst, from {@link #passiveTick} (so they belong to no attack and survive a reload): the
     * burst zones show {@link #CHOIR_WARN} ticks before it (or for what is left of that after a reload), as steady zones,
     * which no attack's early end takes away, full until the burst takes them away; then the burst.
     */
    private void tickChoir() {
        if (choirBurstAt < 0) return;
        long now = level().getGameTime();
        if (!choirWarned && now >= choirBurstAt - CHOIR_WARN) {
            choirWarned = true;
            int ticks = (int) Math.max(1, choirBurstAt - now) + CHOIR_WARN_SPARE;
            List<Vec3> at = new ArrayList<>(choirWells);
            for (BlockPos p : choirCrystals()) at.add(Vec3.atBottomCenterOf(p.below()));
            for (Vec3 c : at) {
                WarningZone z = telegraph(Telegraph.circle(c, CHOIR_BURST_REACH).steady(), stageColor(), ticks);
                if (z != null) choirWarnings.add(z);
            }
        }
        if (now >= choirBurstAt) {
            choirBurstAt = -1;
            choirWarnings.forEach(WarningZone::discard);
            choirWarnings.clear();
            List<Vec3> wells = new ArrayList<>(choirWells);
            choirWells.clear();
            choirBurst(wells);
        }
    }

    /** The unbroken crystals (and the wells) burst: everyone within {@link #CHOIR_BURST_REACH} of one, once, as ultimate damage. */
    private void choirBurst(List<Vec3> wells) {
        List<Vec3> at = new ArrayList<>(wells);
        for (BlockPos p : choirCrystals()) at.add(Vec3.atBottomCenterOf(p.below())); // on the ground, at its pedestal
        if (at.isEmpty()) {
            endChoirGlow();
            return;
        }
        Set<UUID> hit = new HashSet<>();
        endChoirGlow();
        asUltimate(() -> {
            for (Vec3 c : at) {
                // A shell of light bursting out over the circle the burst strikes (its overshoot ends at the circle's
                // edge), star shards flung over it, glints.
                fx(Fx2.dome(c, CHOIR_BURST_REACH / StarFx.SHELL_SWELL, 14).height(2.8).material(Fx2.Material.LIGHT).color(NOVA_GOLD)
                        .with(Fx2.RIM));
                fx(Fx2.debris(c.add(0, 1, 0), c, CHOIR_BURST_REACH - 0.4, Fx2.Piece.STAR, 30).count(10).height(1.6).inner(0.18));
                shatterBurst(c.add(0, 1, 0), 10);
                for (LivingEntity e : enemiesIn(Telegraph.circle(c, CHOIR_BURST_REACH))) {
                    // Once, from the first crystal whose burst lands on it (a swallowed one leaves it to the next).
                    if (!hit.contains(e.getUUID()) && strikeHazard(e, CHOIR_BURST_DAMAGE)) hit.add(e.getUUID());
                }
            }
        });
        arena().expire(CHOIR);
        playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 3f, 0.5f);
    }

    // ------------------------------------------------------------------ the pillars (stage 2)

    /**
     * Whether a crystal pillar still has its crystal: while one does, the seraph takes {@link #PILLAR_WARD} of the damage.
     * Read from the saved arena record (also after a reload).
     */
    public boolean shielded() {
        for (int k = 0; k < PILLARS; k++) if (pillarStands(k)) return true;
        return false;
    }

    /** Whether pillar {@code k} still has its crystal on top. */
    public boolean pillarStands(int k) {
        for (BlockPos p : arena().positions(PILLAR + k)) if (level().getBlockState(p).is(Stars.STAR_CRYSTAL.get())) return true;
        return false;
    }

    /** Where pillar {@code k}'s crystal stands, or null. */
    public BlockPos pillarCrystal(int k) {
        for (BlockPos p : arena().positions(PILLAR + k)) if (level().getBlockState(p).is(Stars.STAR_CRYSTAL.get())) return p;
        return null;
    }

    /** Whether the pillars' ward cuts this hit now: while a pillar shields it, every damage but what bypasses invulnerability. */
    private boolean wards(DamageSource src) {
        return !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && shielded();
    }

    /**
     * The pillars' ward: while one stands ({@link #shielded}) the seraph loses {@link #PILLAR_WARD} of the health a hit
     * would take, 30 % less. It cuts at the final damage ({@link CelestialBoss#finalDamage}, in
     * {@code LivingDamageEvent.Pre} at the lowest priority), after armour, enchantments and effects, which no reduction
     * modifier touches: a weapon that pierces armour (it scales NeoForge's ARMOR reduction, as the Void weapons do)
     * pierces the armour, never the ward. After the 8 % cap, so a capped hit is less too; a magic hit (past armour) the
     * same. It cuts what other listeners leave, and the safety net's window meters what it leaves in turn. The loot
     * share is credited from the health lost ({@code CelestialBoss.actuallyHurt}), so from the cut hit; the poise
     * counts the health lost plus what the net held back ({@link CelestialBoss#hurt}), both after the ward.
     */
    @Override
    protected float reduceFinalDamage(DamageSource src, float damage) {
        return wards(src) ? damage * PILLAR_WARD : damage;
    }

    /**
     * The pillars rise round the ground under the seraph, {@link #PILLAR_RADIUS} blocks out, 120 degrees apart, row by row
     * ({@link #PILLAR_ROW_DELAY} ticks apart, done within the stage change): two rows of starstone bricks, a row of
     * starlit starstone, a star crystal on top. Each pillar is a group of arena edits with its own tag, standing with the
     * fight. A pillar the arena refuses (any row) becomes a radiant well instead.
     */
    private void raisePillars() {
        LivingEntity t = getTarget();
        Vec3 c = lowGround(position(), t != null ? t.getY() : getY());
        double base = random.nextDouble() * Math.PI * 2;
        int rising = 0;
        for (int k = 0; k < PILLARS; k++) {
            BlockPos bottom = freeSpot(c, base + k * Math.PI * 2 / PILLARS, PILLAR_RADIUS, PILLAR_HEIGHT);
            if (bottom == null) continue;
            if (!arena().allowed()) {
                radiantWell(bottom);
                continue;
            }
            rising++;
            ArenaEdits.Group group = arena().group(PILLAR + k, ArenaEditData.FOREVER);
            String tag = PILLAR + k;
            for (int row = 0; row < PILLAR_HEIGHT; row++) {
                int r = row;
                Runnable place = () -> {
                    BlockPos at = bottom.above(r);
                    // A pillar that lost a row (refused, or someone stands there now) stops and becomes a well.
                    if (r > 0 && arena().positions(tag).size() < r) return;
                    boolean free = level().getEntities((net.minecraft.world.entity.Entity) null, new AABB(at), e -> e instanceof LivingEntity && e.isAlive()).isEmpty();
                    if (!free || !group.set(at, pillarRow(r))) {
                        arena().expire(tag);
                        radiantWell(bottom);
                        return;
                    }
                    if (r == PILLAR_HEIGHT - 1) {
                        shatterBurst(Vec3.atBottomCenterOf(at), 6);
                        Vec3 top = Vec3.atCenterOf(at);
                        fx(Fx2.beam(top, top.add(0, 8, 0), 0.6, 18).inner(0.2).color(GOLD));
                    }
                    playSound(SoundEvents.AMETHYST_BLOCK_PLACE, 1.5f, 0.6f + 0.15f * r);
                };
                if (r == 0) place.run();
                else laterUnlessDead(r * PILLAR_ROW_DELAY, place);
            }
        }
        pillarsRising = level().getGameTime() + (long) PILLAR_HEIGHT * PILLAR_ROW_DELAY + 2;
        if (rising > 0) hint("crystal_pillars");
    }

    private static BlockState pillarRow(int row) {
        if (row == PILLAR_HEIGHT - 1) return crystal();
        if (row == PILLAR_HEIGHT - 2) return Stars.STARLIT_STARSTONE.get().defaultBlockState();
        return Stars.STARSTONE_BRICKS.get().defaultBlockState();
    }

    /**
     * A refused pillar's stand-in: a radiant well over its spot, a steady zone that strikes ({@link #WELL_DAMAGE}) whoever
     * stands in it every {@link #WELL_EVERY} ticks for {@link #wellTicks()}, never during the stage change's scene (it
     * deals no damage, spec 1.6). It does not shield the seraph: there is nothing to break.
     */
    private void radiantWell(BlockPos bottom) {
        Vec3 at = Vec3.atBottomCenterOf(bottom);
        int ticks = wellTicks();
        fx(wellSpec(at, ticks)); // a pool of light over the well's circle for its whole time (a late joiner gets it too)
        Hazard.start(this, Telegraph.circle(at, WELL_RADIUS), ticks, WELL_EVERY, e -> {
            if (inScene()) return;
            strikeHazard(e, WELL_DAMAGE);
            fx(Fx2.beam(e.position().add(0, 6, 0), e.position(), 0.5, 8).inner(0.16).color(GOLD)); // a shaft of its light comes down on whom it burns
        });
    }

    /** Ticks a radiant well lasts ({@link #WELL_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int wellTicks() {
        return hazardTicks(WELL_TICKS);
    }

    /** A radiant well's pool of light: over its circle, for its whole time at tier I. */
    public static Fx2.Spec wellSpec(Vec3 at) {
        return wellSpec(at, WELL_TICKS);
    }

    /** A radiant well's pool of light over its circle for {@code ticks}. */
    public static Fx2.Spec wellSpec(Vec3 at, int ticks) {
        return Fx2.pool(at, WELL_RADIUS, ticks).material(Fx2.Material.LIGHT).color(GOLD);
    }

    /**
     * A free spot {@code radius} out from {@code c} at angle {@code a} (tried a little round it): the block above sturdy
     * ground there, with {@code height} blocks of free space (air or a replaceable plant, no fluid) and no creature in
     * them. Null if none.
     */
    private BlockPos freeSpot(Vec3 c, double a, double radius, int height) {
        double[] turns = {0, 0.25, -0.25, 0.5, -0.5};
        double[] radii = {radius, radius - 1.5, radius + 1.5};
        for (double r : radii) {
            for (double da : turns) {
                double x = c.x + Math.cos(a + da) * r, z = c.z + Math.sin(a + da) * r;
                double y = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), c.y, 8);
                if (Double.isNaN(y)) continue;
                BlockPos bottom = BlockPos.containing(x, Math.ceil(y - 1e-3), z);
                if (!columnFree(bottom, height)) continue;
                if (!level().getBlockState(bottom.below()).isFaceSturdy(level(), bottom.below(), net.minecraft.core.Direction.UP)) continue;
                return bottom;
            }
        }
        return null;
    }

    private boolean columnFree(BlockPos bottom, int height) {
        for (int i = 0; i < height; i++) {
            BlockPos p = bottom.above(i);
            BlockState s = level().getBlockState(p);
            if (!(s.isAir() || s.canBeReplaced()) || !s.getFluidState().isEmpty()) return false;
        }
        AABB box = new AABB(bottom).expandTowards(0, height - 1, 0);
        return level().getEntities((net.minecraft.world.entity.Entity) null, box, e -> e instanceof LivingEntity && e.isAlive()).isEmpty();
    }

    // ------------------------------------------------------------------ passive: pillars and choir

    /**
     * The choir's warning and burst ({@link #tickChoir}). Every second each standing choir crystal heals the seraph
     * ({@link #CHOIR_HEAL} of its max health without the per-player bonus, {@link #healBase()}), a thread of light from it
     * to the seraph. Every half second a pillar that lost its crystal crumbles (the rest of its edits end), and
     * each standing pillar's crystal sends a thread of light to it.
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        super.passiveTick(target);
        if (!(level() instanceof ServerLevel s)) return;
        tickChoir();
        Vec3 chest = position().add(0, getBbHeight() / 2, 0);
        if (tickCount % 20 == 0) {
            List<BlockPos> choir = choirCrystals();
            for (BlockPos p : choir) {
                heal(healBase() * CHOIR_HEAL);
                // each heal a pulse of light from the crystal into it (short: it flies on)
                fx(Fx2.beam(Vec3.atCenterOf(p), chest, 0.32, 8).inner(0.11).color(GOLD).with(Fx2.PULSE));
            }
            if (!choir.isEmpty()) playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 1.4f);
        }
        if (tickCount % 10 == 0 && !choirGlow.isEmpty()) { // a crystal broken: its glow goes with it
            List<BlockPos> standing = choirCrystals();
            choirGlow.entrySet().removeIf(en -> {
                if (standing.contains(en.getKey())) return false;
                en.getValue().stop();
                return true;
            });
        }
        if (tickCount % 10 == 0 && level().getGameTime() >= pillarsRising) {
            for (int k = 0; k < PILLARS; k++) {
                List<BlockPos> blocks = arena().positions(PILLAR + k);
                if (blocks.isEmpty()) continue;
                BlockPos crystal = pillarCrystal(k);
                if (crystal == null) {
                    crumble(PILLAR + k, blocks);
                } else if (tickCount % 20 == 0) {
                    fx(Fx2.beam(Vec3.atCenterOf(crystal), chest, 0.14, 8).inner(0.05).color(PALE_GOLD)); // its ward's thread
                }
            }
        }
    }

    /** A pillar without its crystal crumbles: the rest of it ends as its expiry would, with a puff of stone. */
    private void crumble(String tag, List<BlockPos> blocks) {
        for (BlockPos p : blocks) {
            sl().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level().getBlockState(p)), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5,
                    10, 0.3, 0.3, 0.3, 0.1);
        }
        arena().expire(tag);
        playSound(SoundEvents.DEEPSLATE_BREAK, 2f, 0.7f);
    }

    // ------------------------------------------------------------------ stage changes

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. As its clip bursts open (stage 2) or beats down
     * (stage 3), a shell of light swells off it and golden feathers fly off to its sides and behind it
     * ({@link #stageFeathers}); lances of light fall harmlessly round each player (no zone, no hit), and as stage 2
     * begins the crystal pillars rise ({@link #raisePillars}).
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel)) return;
        laterUnlessDead(sceneTickOf(BossScene.TRANSITION, phase == 1 ? PHASE2_BURST : PHASE3_BEAT), this::stageFeathers);
        for (Player p : playersNear(40)) harmlessLance(lowGround(p.position(), p.getY()));
        if (phase == 1) raisePillars();
    }

    /**
     * The seraph's own burst as a stage change begins, in place of the framework's ground ring: a ring of golden light
     * racing out over the ground under it ({@code Fx2.SPREAD}) as far as the shockwave pushes, low under it so it never
     * hides the seraph above the title card.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        fx(StarFx.stageRing(lowGround(position(), getY()), SHOCKWAVE_RADIUS + getBbWidth() / 2, 1.6, Fx2.Material.LIGHT, GOLD));
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.7f); // the framework's boom, kept
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.5f, 0.5f);
    }

    /** The stage change's burst on its clip's beat: a shell of light swelling off it, feathers flying off its wings. */
    private void stageFeathers() {
        Vec3 c = modelPoint(new Vec3(0, 34, 4)); // the wing roots
        double r = 4.5;
        fx(StarFx.bubble(c, r, 12, NOVA_GOLD).with(Fx2.SPREAD));
        wingSprays(c, UNFURL_SPRAYS, 4.5, 5, 28);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 0.7f);
    }

    /**
     * Sprays of golden feathers from {@code c} out to the seraph's sides and behind it (70 to 290 degrees from where it
     * faces): never at the players watching it, nor across a title card under it.
     */
    private void wingSprays(Vec3 c, int sprays, double reach, int count, int ticks) {
        float face = yBodyRot * Mth.DEG_TO_RAD;
        for (int k = 0; k < sprays; k++) {
            double a = face + Math.PI / 2 + Math.toRadians(70 + 220.0 * k / (sprays - 1)) + (random.nextDouble() - 0.5) * 0.2;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            feathers(c.add(out.scale(1.3)), c.add(out.scale(reach)).add(0, -1.5, 0), 1.2, count, ticks);
        }
    }

    // ------------------------------------------------------------------ animations, the intro and the death

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /** A point on the model (model pixels, Bedrock axes: -z is its front, -x its right) in the world, as drawn now. */
    public Vec3 modelPoint(Vec3 px) {
        double s = stageSize() / 16.0;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);      // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);     // its right
        double forward = -px.z * s, right = -px.x * s;
        return position().add(fx * forward + rx * right, px.y * s, fz * forward + rz * right);
    }

    /**
     * Tick of the "intro" clip (astral_seraph_anims.py reads it from the timings export) on which the cocoon of its six
     * wings bursts open.
     */
    public static final int INTRO_UNFURL = 15;

    /** Intro tick on which the cocoon opens: the clip's {@link #INTRO_UNFURL}, shown {@link #clipLag()} ticks behind the scene. */
    public int introUnfurl() {
        return sceneTickOf(BossScene.INTRO, INTRO_UNFURL);
    }

    /**
     * The intro: the seraph wakes wrapped in its six wings and spreads them on {@link #introUnfurl()}, in step with the
     * clip ({@link #sceneTickOf}): a ring of golden feathers flies off it, out to its sides and behind it (nothing flies
     * at the players watching, nor across the title card under it). The veterans' short intro opens the same way, well
     * before its 40 ticks end. laterUnlessRemoved: a seraph killed mid-intro still opens its wings; the feathers are Fx
     * displays with lifetimes of their own.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel)) return;
        laterUnlessRemoved(introUnfurl(), this::unfurl);
    }

    /**
     * The opening cocoon: sprays of golden feathers of light fly off it to its sides and behind it
     * ({@link #UNFURL_SPRAYS}), a few glints, its chime.
     */
    private void unfurl() {
        Vec3 c = modelPoint(new Vec3(0, 34, 4)); // the wing roots, behind its chest
        wingSprays(c, UNFURL_SPRAYS, 4.2, 4, FEATHER_LIFE);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 0.8f);
        playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 1.2f);
    }

    /** Ticks a scene's feathers drift (the intro's, the stage changes', the death's) before they are gone. */
    public static final int FEATHER_LIFE = 26;

    /**
     * Ticks of the "death" clip (astral_seraph_anims.py reads them from the timings export): the blow, each wing pair
     * failing in turn (upper, middle, lower: a spasm, and the pair hangs limp), the fall, and the dissolve into light
     * (gone 16 ticks later).
     */
    public static final int DEATH_BLOW = 2;
    public static final List<Integer> DEATH_WINGS = List.of(32, 44, 56);
    public static final int DEATH_FALL = 72, DEATH_DISSOLVE = 96;
    /**
     * Where its chest is as it dissolves (model pixels): it has fallen from where it hovered. The clip puts its chest there
     * (a point of the timings export); the burst of light comes from there.
     */
    public static final Vec3 DEATH_CORE = new Vec3(0, 0, -4);
    /**
     * Room the fall needs under it (blocks): a seraph dying lower is thrown up by the blow first, {@link #DEATH_RISE}
     * blocks a tick, until it has this much air under it (or the fall begins).
     */
    public static final double DEATH_ROOM = 3, DEATH_RISE = 0.25;
    /** Where each wing pair fails on the hovering seraph (model pixels, its right side; the left mirrored). */
    private static final List<Vec3> DEATH_WING_AT = List.of(new Vec3(-17, 44, 9), new Vec3(-19, 33, 10), new Vec3(-15, 23, 10));

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body), each effect on the tick the
     * clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too: a glint of light as the blow lands;
     * as each wing pair fails, a few of its feathers fall from both wings; a rush of air as it falls; and as it dissolves,
     * a ring of feathers and a burst of starlight from where its chest has fallen to. Until the fall it keeps
     * {@link #DEATH_ROOM} of air under it (a seraph killed near the ground rises as the blow throws it up), so its fall
     * never sinks into the ground.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // The beats' scene ticks, worked out once as the death begins (also for a seraph loaded mid-death): the scene's
        // speed is fixed for the whole scene, so they never change.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        boolean rise = deathTime < beats.fall() && BossAi.heightAboveGround(this) < DEATH_ROOM;
        setDeltaMovement(0, rise ? DEATH_RISE : 0, 0);
        if (deathTime == beats.blow()) {
            Vec3 c = modelPoint(new Vec3(0, 31, -5));
            fx(StarFx.bubble(c, 0.9, 8, NOVA_GOLD)); // a glint
            playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 2f, 0.6f);
        }
        for (int k = 0; k < beats.wings().length; k++) {
            if (deathTime != beats.wings()[k]) continue;
            Vec3 right = DEATH_WING_AT.get(k);
            for (Vec3 px : List.of(right, new Vec3(-right.x, right.y, right.z))) {
                Vec3 p = modelPoint(px.add(0, 0, 4)); // behind the wing's plane, clear of the body
                feathers(p, p.add(0, -2.6, 0), 0.8, 3, FEATHER_LIFE);
            }
            playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.6f, 1.2f - 0.15f * k);
        }
        if (deathTime == beats.fall()) playSound(SoundEvents.PHANTOM_FLAP, 2f, 0.5f);
        if (deathTime == beats.dissolve()) {
            // It dissolves into light: a burst of light from where its chest has fallen to, a ring of feathers, starlight
            // falling.
            Vec3 c = modelPoint(DEATH_CORE);
            fx(StarFx.bubble(c, 2.2, 16, NOVA_GOLD));
            for (int k = 0; k < DISSOLVE_SPRAYS; k++) {
                double a = Math.PI * 2 * k / DISSOLVE_SPRAYS + random.nextDouble() * 0.4;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                feathers(c.add(out.scale(0.9)), c.add(out.scale(4.2)).add(0, -1.5, 0), 1.0, 3, FEATHER_LIFE);
            }
            fx(Fx2.debris(c, lowGround(c, c.y), 3.5, Fx2.Piece.STAR, 40).count(12).height(1.2).inner(0.15));
            sl.sendParticles(ParticleTypes.GLOW, c.x, c.y, c.z, 8, 0.8, 0.8, 0.8, 0.15);
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 3f, 0.6f);
            playSound(SoundEvents.BEACON_DEACTIVATE, 2.5f, 1.2f);
        }
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow, each wing pair failing, the fall,
     * and the dissolve (the clip's {@link #DEATH_DISSOLVE} + 1, {@link #deathDissolveTick()}).
     */
    private record DeathBeats(int blow, int[] wings, int fall, int dissolve) {
        static DeathBeats of(AstralSeraph s) {
            int[] wings = new int[DEATH_WINGS.size()];
            for (int k = 0; k < wings.length; k++) wings[k] = s.sceneTickOf(BossScene.DEATH, DEATH_WINGS.get(k));
            return new DeathBeats(s.sceneTickOf(BossScene.DEATH, DEATH_BLOW), wings, s.sceneTickOf(BossScene.DEATH, DEATH_FALL),
                    s.deathDissolveTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The DEATH scene tick of the dissolve's burst (the clip's {@link #DEATH_DISSOLVE} + 1), in either mode. */
    public int deathDissolveTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_DISSOLVE + 1);
    }

    /**
     * The timings the clips are made to beyond each attack's windows (astral_seraph_anims.py reads them): the lance
     * waves, the dive's swoop and the end of its skim, the halo's throw, turn and catch (the halo is gone from its head
     * in between), the end of the nova's ring, the feather volleys, the beam's strikes; the moments of the intro and the
     * death that the server times its effects to ({@link #onIntro}, {@link #deathFx}), and where the death's chest falls
     * to.
     */
    @Override
    protected void exportTimings(BossTimings.Extras x) {
        x.point("death_core", DEATH_CORE);
        int lances = attack("light_lances").impactTick();
        int[] waves = new int[LANCE_WAVES];
        for (int k = 0; k < LANCE_WAVES; k++) waves[k] = lances + k * LANCE_STEP;
        x.beat("attack.light_lances", "waves", waves);
        x.beat("attack.dive", "swoop", DIVE_SWOOP_FROM);
        x.beat("attack.dive", "skim_end", DIVE_WINDUP + DIVE_SEGMENTS - 1);
        int disc = attack("halo_disc").impactTick();
        x.beat("attack.halo_disc", "throw", disc);
        x.beat("attack.halo_disc", "turn", disc + DISC_OUT + DISC_HANG - 1);
        x.beat("attack.halo_disc", "catch", disc + DISC_OUT + DISC_HANG + DISC_BACK);
        x.beat("attack.radiant_nova", "ring_end", attack("radiant_nova").impactTick() + NOVA_TICKS);
        int feathers = attack("feather_storm").impactTick();
        int[] volleys = new int[FEATHER_VOLLEYS];
        for (int k = 0; k < FEATHER_VOLLEYS; k++) volleys[k] = feathers + k * FEATHER_GAP;
        x.beat("attack.feather_storm", "volleys", volleys);
        int beam = attack("judgement_beam").impactTick();
        int[] strikes = new int[BEAM_STRIKES];
        for (int k = 0; k < BEAM_STRIKES; k++) strikes[k] = beam + k * BEAM_STEP;
        x.beat("attack.judgement_beam", "strikes", strikes);
        x.beat("intro", "unfurl", INTRO_UNFURL);
        x.beat("death", "blow", DEATH_BLOW);
        x.beat("death", "wings", DEATH_WINGS.stream().mapToInt(Integer::intValue).toArray());
        x.beat("death", "fall", DEATH_FALL);
        x.beat("death", "dissolve", DEATH_DISSOLVE);
    }

    // ------------------------------------------------------------------ AI: the chase and hiding

    /** Whether it chases a flying target now: gliding, flying, or high above the ground (the flying rule's test). */
    public boolean chasingFlier() {
        return chasing;
    }

    /**
     * The chase, with a lag both ways: on at once for a target that glides or flies, after {@link BossAi#HIGH_TICKS}
     * ticks for one only high above the ground (not while it levitates), off once the target has been down for
     * {@link #CHASE_OFF_TICKS}. A new or lost target starts afresh.
     */
    private void updateChase(LivingEntity t) {
        if (t == null || !t.isAlive() || !isEnemy(t)) {
            chasing = false;
            chased = null;
            aloftTicks = downTicks = 0;
            return;
        }
        if (!t.getUUID().equals(chased)) {
            chased = t.getUUID();
            chasing = false;
            aloftTicks = downTicks = 0;
        }
        boolean flies = t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying);
        boolean high = !t.hasEffect(MobEffects.LEVITATION) && BossAi.heightAboveGround(t) > BossAi.FLY_HEIGHT;
        if (flies || high) {
            aloftTicks++;
            downTicks = 0;
        } else {
            downTicks++;
            aloftTicks = 0;
        }
        if (!chasing && (flies || aloftTicks >= BossAi.HIGH_TICKS)) chasing = true;
        else if (chasing && downTicks >= CHASE_OFF_TICKS) chasing = false;
    }

    @Override
    protected void customServerAiStep() {
        updateChase(getTarget());
        super.customServerAiStep();
    }

    /** Level with a flying target, close and fast: it chases fliers instead of grounding them (spec 2, "Air"). */
    @Override protected double hoverHeight() { return chasing ? CHASE_HOVER : super.hoverHeight(); }
    @Override protected double orbitRadius() { return chasing ? CHASE_ORBIT : super.orbitRadius(); }
    @Override protected double flySpeed() { return chasing ? CHASE_SPEED : super.flySpeed(); }

    /**
     * A target hiding behind cover: the seraph blinks next to it (no arena edit: it does not smash, it blinks) and, if it
     * can, blows it out of hiding with its wing gust.
     */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        if (!teleportNear(target)) return false;
        BossAttack gust = attack("wing_gust");
        if (gust != null && canStart(gust, target)) startAttackInternal(gust, target);
        return true;
    }

    /**
     * Its death ends the choir: no burst is left to come (nor saved), and its warning goes ({@code CelestialBoss.die}
     * takes every zone of the seraph away as well). A death an event cancelled leaves it as it was.
     */
    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (level().isClientSide || !dead) return;
        choirWarnings.forEach(WarningZone::discard);
        choirWarnings.clear();
        choirWells.clear();
        choirBurstAt = -1;
        choirGlow.clear(); // its effects all ended with the death (CelestialBoss.die)
        wellGlow.clear();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (choirBurstAt >= 0) tag.putLong("ChoirBurstAt", choirBurstAt);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        choirBurstAt = tag.contains("ChoirBurstAt") ? tag.getLong("ChoirBurstAt") : -1;
        choirWarned = false;
    }

    /** {@link #onTargetHidden}, as the hiding rule calls it: a GameTest hook. */
    public boolean answerHidden(LivingEntity target) {
        return onTargetHidden(target);
    }
}
