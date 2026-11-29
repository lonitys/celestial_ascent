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
import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Astral Seraph (1,200 HP), a six-winged celestial that flies: it circles its target at a hover height and steers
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
    /** Share of its max health each standing crystal heals per second. */
    public static final float CHOIR_HEAL = 0.015f;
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
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1200).add(Attributes.ATTACK_DAMAGE, 18)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FLYING_SPEED, 0.6).add(Attributes.ARMOR, 18).add(Attributes.ARMOR_TOUGHNESS, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "astral_seraph"); }
    @Override public double baseMaxHealth() { return 1200; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.WHITE; }
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.WAX_ON; }
    @Override protected String moveAnimation() { return "fly"; }
    @Override protected int animTransition() { return 0; } // spinning halo/crown parts
    @Override protected EntityType<? extends BossMinion> minionType() { return Stars.CRYSTAL_WARDEN.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    private Vec3 aimDir;
    private Telegraph aimZone;
    /** dive: where the skim starts and ends (the seraph's feet), and the strip. */
    private Vec3 diveStart, diveEnd;
    /** halo_disc: the lane's ends, and the disc while it flies. */
    private Vec3 discFrom, discTo;
    private List<Display.BlockDisplay> disc = List.of();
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
                    for (Display.BlockDisplay d : disc) d.discard();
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
                    if (b.currentWindow() == BossAttack.Window.WINDUP && i % 4 == 0) {
                        sl().sendParticles(ParticleTypes.WAX_ON, getX(), getY() + getBbHeight() / 2, getZ(), 6, 1.2, 1.2, 1.2, 0.02);
                    }
                })
                .onImpact((b, t, i) -> nova()));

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

        // Two Crystal Wardens appear around it (at most four of its minions alive).
        attacks.add(BossAttack.of("crystal_wardens").phase(1).range(0, 40).cooldown(600).weight(6)
                .windup(16).active(4).recovery(14)
                .when((b, t) -> minionsEnabled() && minionCount() < MAX_MINIONS - 1)
                .onStart((b, t, i) -> playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.5f, 0.6f))
                .onImpact((b, t, i) -> {
                    summonMinions(WARDENS_SUMMONED);
                    sl().sendParticles(ParticleTypes.GLOW, getX(), getY() + getBbHeight() / 2, getZ(), 16, 1.5, 1.5, 1.5, 0.05);
                    playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 0.5f);
                }));
    }

    private void registerStageThree() {
        // Ultimate: three star crystals rise round it and heal it while they stand; the unbroken ones burst.
        attacks.add(BossAttack.of("crystal_choir").ultimate().phase(2).range(0, 30).cooldown(600).weight(9)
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

    /**
     * The enemies in the column over a zone, up to {@code up} blocks above it (and the zone's usual reach below): what a
     * crystal falling from the sky, or a beam from it, passes through. Measured as the zone measures, by position (the
     * feet): across by its outline, and no lower than {@link Telegraph#HEIGHT_RANGE} below it (the box finds a creature
     * whose head only reaches in, as from a pit beside the circle).
     */
    private List<LivingEntity> enemiesInColumn(Telegraph zone, double up) {
        double[] b = zone.bounds();
        Vec3 o = zone.origin();
        List<LivingEntity> out = enemiesIn(new AABB(b[0], o.y - Telegraph.HEIGHT_RANGE, b[1], b[2], o.y + up, b[3]));
        out.removeIf(e -> e.getY() < o.y - Telegraph.HEIGHT_RANGE || !zone.contains(new Vec3(e.getX(), o.y, e.getZ())));
        return out;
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
     * One lance at where {@code e} will be (on the ground, or where a flier flies): its circle fills while the crystal
     * falls, then it shatters there, hitting everyone in the column it fell through.
     */
    private void lanceAt(LivingEntity e) {
        Vec3 lead = lanceLead(e);
        double jx = Mth.clamp(random.nextGaussian() * 0.5, -LANCE_JITTER, LANCE_JITTER), jz = Mth.clamp(random.nextGaussian() * 0.5, -LANCE_JITTER, LANCE_JITTER);
        Vec3 at = aimGround(new Vec3(lead.x + jx, 0, lead.z + jz), e);
        Telegraph zone = Telegraph.circle(at, LANCE_RADIUS);
        telegraph(zone, stageColor(), LANCE_FALL);
        Fx.fall(sl(), at, crystal(), 1.6f, (float) LANCE_HEIGHT, LANCE_FALL);
        later(LANCE_FALL, () -> {
            shatterBurst(at, 24);
            for (LivingEntity hit : enemiesInColumn(zone, LANCE_HEIGHT)) strikeHazard(hit, LANCE_DAMAGE);
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 2f, 0.8f);
        });
    }

    /**
     * A star crystal falling harmlessly (the stage change's, during its scene: no zone and no hit, spec 1.6). Its shatter
     * runs unless the seraph is dead (laterUnlessDead: an effect of the stage change, not of an attack).
     */
    private void harmlessLance(Vec3 at) {
        Fx.fall(sl(), at, crystal(), 1.6f, 18f, LANCE_FALL);
        laterUnlessDead(LANCE_FALL, () -> {
            shatterBurst(at, 16);
            playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5f, 0.8f);
        });
    }

    /** Crystal shards and a little glitter where a crystal shatters. */
    private void shatterBurst(Vec3 at, int bits) {
        sl().sendParticles(crystalBits(), at.x, at.y + 0.5, at.z, bits, 0.6, 0.6, 0.6, 0.2);
        sl().sendParticles(ParticleTypes.WAX_ON, at.x, at.y + 0.5, at.z, bits / 3, 0.8, 0.6, 0.8, 0.5);
    }

    /**
     * The wing gust's hit: everyone in the zone it showed (on the ground, or at a flier's height: then only who flies
     * there, never a teammate on the ground under it), hurt and blown along it. Its clouds blow from the chest into the
     * zone's middle.
     */
    private void gust(Telegraph zone, Vec3 dir) {
        Vec3 o = chest();
        Vec3 down = zone.origin().add(dir.scale(GUST_REACH * 0.6)).subtract(o).normalize();
        Fx.cone(sl(), ParticleTypes.CLOUD, o, down, GUST_REACH, 4, 28);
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
        playSound(SoundEvents.PHANTOM_BITE, 2f, 0.6f);
        for (int k = 0; k < segments; k++) {
            Vec3 a = from.add(dir.scale(k * DIVE_SPACING)), z = from.add(dir.scale((k + 1) * DIVE_SPACING));
            Runnable pass = () -> {
                sl().sendParticles(ParticleTypes.WAX_ON, a.x, a.y + 0.6, a.z, 4, 0.5, 0.3, 0.5, 0.05);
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
     * The halo leaves its hand: a flat golden sun disc (three thin plates turned 30 degrees apart, a twelve-pointed star
     * with a glowing rim) that flies along the lane ({@link #DISC_OUT} ticks), hangs at its end,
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
        List<Display.BlockDisplay> plates = new ArrayList<>();
        for (int k = 0; k < 3; k++) {
            Display.BlockDisplay d = Fx.block(sl(), from.add(0, DISC_HEIGHT, 0), Blocks.GOLD_BLOCK.defaultBlockState(),
                    discShape(Vec3.ZERO, k * Mth.PI / 6), DISC_OUT + DISC_HANG + DISC_BACK + 4);
            d.setBrightnessOverride(new Brightness(15, 15));
            d.setGlowingTag(true);
            d.setGlowColorOverride(stageColor());
            plates.add(d);
        }
        disc = plates;
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 1.4f);
        int total = DISC_OUT + DISC_HANG + DISC_BACK;
        for (int k = 0; k <= total; k++) {
            int step = k;
            Runnable fly = () -> {
                boolean outward = step < DISC_OUT + DISC_HANG;
                double u = step <= DISC_OUT ? step / (double) DISC_OUT
                        : outward ? 1 : 1 - (step - DISC_OUT - DISC_HANG) / (double) DISC_BACK;
                Vec3 at = from.add(to.subtract(from).scale(u));
                for (int n = 0; n < plates.size(); n++) Fx.reshape(plates.get(n), discShape(at.subtract(from), step * 0.7f + n * Mth.PI / 6), 1);
                Set<UUID> seen = outward ? out : back;
                for (LivingEntity e : enemiesIn(Telegraph.circle(at, DISC_HIT))) {
                    if (!lane.contains(e.position()) || seen.contains(e.getUUID())) continue;
                    if (!outward && out.contains(e.getUUID())) e.invulnerableTime = 0; // its own outward hit's immunity
                    if (!strike(e, DISC_DAMAGE)) continue; // swallowed whole: tried again while the disc reaches it
                    seen.add(e.getUUID());
                    playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 1.4f);
                }
                if (step == total) plates.forEach(Display.BlockDisplay::discard);
            };
            if (step == 0) fly.run();
            else later(step, fly);
        }
    }

    /** One plate of the disc: a flat golden square spun {@code spin} radians, {@code offset} from where it appeared. */
    private static Transformation discShape(Vec3 offset, float spin) {
        Quaternionf rot = new Quaternionf().rotateY(spin);
        float w = 1.3f, h = 0.1f;
        Vector3f t = new Vector3f(-w / 2f, -h / 2f, -w / 2f).rotate(rot).add((float) offset.x, (float) offset.y, (float) offset.z);
        return new Transformation(t, rot, new Vector3f(w, h, w), new Quaternionf());
    }

    /**
     * The nova's ring: it starts at the impact under the seraph and grows {@link #NOVA_SPEED} blocks a tick to
     * {@link #NOVA_RADIUS}; each tick it hits whoever its band crosses (on the ground: jumping clears it), once. A zone the
     * size of the nova fills with the ring's front. The steps come through later(), so a cut nova stops.
     */
    private void nova() {
        Vec3 c = novaCentre;
        Set<UUID> hit = new HashSet<>();
        telegraph(Telegraph.circle(c, NOVA_RADIUS), stageColor(), NOVA_TICKS);
        playSound(SoundEvents.BEACON_DEACTIVATE, 3f, 1.6f);
        for (int k = 0; k <= NOVA_TICKS; k++) {
            int step = k;
            Runnable ring = () -> {
                double r = step * NOVA_SPEED;
                if (step % 2 == 0) Fx.ring(sl(), ParticleTypes.WAX_ON, c, r, 12 + (int) (r * 2), 0.4);
                Telegraph band = Telegraph.ring(c, Math.max(0, r - NOVA_BAND), r + NOVA_BAND);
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
     * The feather storm's volleys: now, then every {@link #FEATHER_GAP} ticks (each lands on a player still in the cone);
     * each hits everyone in the zone it showed once (on the ground, or at a flier's height).
     */
    private void featherVolleys(Telegraph zone, Vec3 dir) {
        for (int k = 0; k < FEATHER_VOLLEYS; k++) {
            Runnable volley = () -> {
                Vec3 from = position().add(0, getBbHeight() * 0.6, 0);
                for (int n = 0; n < 8; n++) {
                    double a = Math.toRadians((random.nextDouble() * 2 - 1) * FEATHER_HALF_ANGLE * 0.9);
                    double r = FEATHER_REACH * (0.45 + random.nextDouble() * 0.5);
                    Vec3 to = zone.origin().add(dir.yRot((float) a).scale(r)).add(0, 0.3, 0);
                    blade(from, to, 6);
                }
                for (LivingEntity e : enemiesIn(zone)) hitTarget(e, FEATHER_DAMAGE);
                playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 1.8f);
            };
            if (k == 0) volley.run();
            else later(k * FEATHER_GAP, volley);
        }
    }

    /** A blade feather: a thin golden blade that flies from {@code from} to {@code to} in {@code ticks}, then goes. */
    private void blade(Vec3 from, Vec3 to, int ticks) {
        Vec3 d = to.subtract(from);
        if (d.lengthSqr() < 1e-4) return;
        Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize())
                .rotateZ(random.nextFloat() * 3f);
        Display.BlockDisplay b = Fx.block(sl(), from, Blocks.GOLD_BLOCK.defaultBlockState(), bladeShape(rot, new Vector3f()), ticks + 2);
        b.setBrightnessOverride(new Brightness(15, 15));
        Vector3f way = new Vector3f((float) d.x, (float) d.y, (float) d.z);
        // The client needs its first state before the flight eases in (Fx.reshape): it starts 2 ticks after it appears.
        later(2, () -> Fx.reshape(b, bladeShape(rot, way), Math.max(1, ticks - 2)));
    }

    private static Transformation bladeShape(Quaternionf rot, Vector3f at) {
        return bladeShape(rot, at, 1f);
    }

    /** A blade feather {@code size} times its full size, centred on {@code at}, its length along rot's +z. */
    private static Transformation bladeShape(Quaternionf rot, Vector3f at, float size) {
        float w = 0.45f * size, h = 0.05f, l = 1.3f * size;
        Vector3f t = new Vector3f(-w / 2f, -h / 2f, -l / 2f).rotate(rot).add(at);
        return new Transformation(t, rot, new Vector3f(w, h, l), new Quaternionf());
    }

    /**
     * One judgement strike's warning: a circle where its target is now (on the ground, or at a flier's height), full in
     * {@link #BEAM_DELAY} ticks, when the beam comes down there and hits the whole column under the sky. Nothing for a
     * target gone or no longer an enemy.
     */
    private void beamMark(LivingEntity t) {
        if (t == null || !t.isAlive() || t.level() != level() || !isEnemy(t)) return;
        Vec3 at = aimGround(t.position(), t);
        Telegraph zone = Telegraph.circle(at, BEAM_RADIUS);
        telegraph(zone, stageColor(), BEAM_DELAY);
        later(BEAM_DELAY, () -> {
            beam(at);
            for (LivingEntity e : enemiesInColumn(zone, BEAM_HEIGHT)) strikeHazard(e, BEAM_DAMAGE);
            playSound(SoundEvents.BEACON_DEACTIVATE, 2f, 0.8f);
        });
    }

    /** The beam: a column of warm light down from the sky onto {@code at}, narrowing away in a few ticks. */
    private void beam(Vec3 at) {
        float height = (float) BEAM_HEIGHT;
        Display.BlockDisplay d = Fx.block(sl(), at, Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), column(1.4f, height), 9);
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setGlowingTag(true);
        d.setGlowColorOverride(stageColor());
        laterUnlessDead(3, () -> Fx.reshape(d, column(0.1f, height), 5));
        sl().sendParticles(ParticleTypes.WAX_ON, at.x, at.y + 0.3, at.z, 10, 0.8, 0.2, 0.8, 0.3);
    }

    private static Transformation column(float width, float height) {
        return new Transformation(new Vector3f(-width / 2f, 0, -width / 2f), new Quaternionf(), new Vector3f(width, height, width), new Quaternionf());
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
                shatterBurst(Vec3.atBottomCenterOf(p.above()), 10);
            } else {
                if (base) arena().restore(List.of(p));
                Vec3 at = Vec3.atBottomCenterOf(p);
                wells.add(at);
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
        if (at.isEmpty()) return;
        Set<UUID> hit = new HashSet<>();
        asUltimate(() -> {
            for (Vec3 c : at) {
                shatterBurst(c.add(0, 1, 0), 30);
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
     * would take, 30 % less. It cuts in {@code LivingDamageEvent.Pre}, after armour, enchantments and effects, which no
     * reduction modifier touches: a weapon that pierces armour (it scales NeoForge's ARMOR reduction, as the Void weapons
     * do) pierces the armour, never the ward. After the 8 % cap, so a capped hit is less too; a magic hit (past armour) the
     * same. Lowest priority: it cuts what other listeners leave. The poise and the loot share count the health lost
     * ({@link CelestialBoss#hurt}), so the cut hit.
     */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class PillarWard {
        private PillarWard() {}

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void ward(LivingDamageEvent.Pre e) {
            if (e.getEntity() instanceof AstralSeraph s && s.wards(e.getSource())) e.setNewDamage(e.getNewDamage() * PILLAR_WARD);
        }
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
                    if (r == PILLAR_HEIGHT - 1) shatterBurst(Vec3.atBottomCenterOf(at), 8);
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
     * stands in it every {@link #WELL_EVERY} ticks for {@link #WELL_TICKS}, never during the stage change's scene (it
     * deals no damage, spec 1.6). It does not shield the seraph: there is nothing to break.
     */
    private void radiantWell(BlockPos bottom) {
        Vec3 at = Vec3.atBottomCenterOf(bottom);
        Hazard.start(this, Telegraph.circle(at, WELL_RADIUS), WELL_TICKS, WELL_EVERY, e -> {
            if (inScene()) return;
            strikeHazard(e, WELL_DAMAGE);
            sl().sendParticles(ParticleTypes.WAX_ON, e.getX(), e.getY() + 0.5, e.getZ(), 6, 0.3, 0.4, 0.3, 0.2);
        });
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
     * ({@link #CHOIR_HEAL} of its max health), a thread of light from it to the seraph. Every half second a pillar that lost its crystal crumbles (the rest of its edits end), and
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
                heal(getMaxHealth() * CHOIR_HEAL);
                Fx.line(s, ParticleTypes.GLOW, Vec3.atCenterOf(p), chest, 1.2);
            }
            if (!choir.isEmpty()) playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 1.4f);
        }
        if (tickCount % 10 == 0 && level().getGameTime() >= pillarsRising) {
            for (int k = 0; k < PILLARS; k++) {
                List<BlockPos> blocks = arena().positions(PILLAR + k);
                if (blocks.isEmpty()) continue;
                BlockPos crystal = pillarCrystal(k);
                if (crystal == null) {
                    crumble(PILLAR + k, blocks);
                } else if (tickCount % 20 == 0) {
                    Fx.line(s, ParticleTypes.WAX_ON, Vec3.atCenterOf(crystal), chest, 1.6);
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
     * A stage change, in its TRANSITION scene: no damage and no push. Star crystals fall harmlessly round each player
     * (no zone, no hit), and as stage 2 begins the crystal pillars rise ({@link #raisePillars}).
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        s.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 1.5, getZ(), 40, 2.5, 2.5, 2.5, 0.15);
        for (Player p : playersNear(40)) harmlessLance(lowGround(p.position(), p.getY()));
        if (phase == 1) raisePillars();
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
    /** Feathers that fly off as the cocoon opens (and as it dissolves in its death), and how many ticks they fly. */
    public static final int UNFURL_FEATHERS = 10, DISSOLVE_FEATHERS = 12, FEATHER_FLIGHT = 10;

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

    /** The feathers of the opening cocoon, and its chime. */
    private void unfurl() {
        Vec3 c = modelPoint(new Vec3(0, 34, 4)); // the wing roots, behind its chest
        float face = yBodyRot * Mth.DEG_TO_RAD;
        for (int k = 0; k < UNFURL_FEATHERS; k++) {
            // From its right side round its back to its left side: 70 to 290 degrees away from where it faces.
            double a = face + Math.PI / 2 + Math.toRadians(70 + 220.0 * k / (UNFURL_FEATHERS - 1)) + (random.nextDouble() - 0.5) * 0.2;
            Vec3 out = new Vec3(Math.cos(a), 0.2 + random.nextDouble() * 0.3, Math.sin(a)).normalize();
            drift(c.add(out.scale(1.4)), c.add(out.scale(4.2 + random.nextDouble())), FEATHER_FLIGHT, 0.8f);
        }
        sl().sendParticles(ParticleTypes.WAX_ON, c.x, c.y, c.z, 12, 1.4, 0.8, 1.4, 0.3);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 0.8f);
        playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 1.2f);
    }

    /**
     * A golden feather of a scene (the intro's, the death's): a thin blade {@code size} times a blade feather's size, from
     * {@code from} to {@code to} in {@code ticks}, shrinking as it goes, then gone. Its flight starts 2 ticks after it
     * appears (the client's first state) and is a scene clip's own effect (laterUnlessRemoved: also while the seraph dies).
     */
    private void drift(Vec3 from, Vec3 to, int ticks, float size) {
        Vec3 d = to.subtract(from);
        if (d.lengthSqr() < 1e-4) return;
        Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), new Vector3f((float) d.x, (float) d.y, (float) d.z).normalize())
                .rotateZ(random.nextFloat() * 3f);
        Display.BlockDisplay b = Fx.block(sl(), from, Blocks.GOLD_BLOCK.defaultBlockState(), bladeShape(rot, new Vector3f(), size), ticks + 2);
        b.setBrightnessOverride(new Brightness(15, 15));
        Vector3f way = new Vector3f((float) d.x, (float) d.y, (float) d.z);
        laterUnlessRemoved(2, () -> Fx.reshape(b, bladeShape(rot, way, 0.3f * size), Math.max(1, ticks - 2)));
    }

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
            sl.sendParticles(ParticleTypes.WAX_ON, c.x, c.y, c.z, 8, 0.4, 0.4, 0.4, 0.2);
            playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 2f, 0.6f);
        }
        for (int k = 0; k < beats.wings().length; k++) {
            if (deathTime != beats.wings()[k]) continue;
            Vec3 right = DEATH_WING_AT.get(k);
            for (Vec3 px : List.of(right, new Vec3(-right.x, right.y, right.z))) {
                Vec3 p = modelPoint(px.add(0, 0, 4)); // behind the wing's plane, clear of the body
                for (int n = 0; n < 2; n++) {
                    Vec3 to = p.add((random.nextDouble() - 0.5) * 1.2, -2.2 - random.nextDouble(), (random.nextDouble() - 0.5) * 1.2);
                    drift(p, to, 12, 0.45f);
                }
                sl.sendParticles(ParticleTypes.WAX_ON, p.x, p.y, p.z, 3, 0.3, 0.3, 0.3, 0.1);
            }
            playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.6f, 1.2f - 0.15f * k);
        }
        if (deathTime == beats.fall()) playSound(SoundEvents.PHANTOM_FLAP, 2f, 0.5f);
        if (deathTime == beats.dissolve()) {
            Vec3 c = modelPoint(DEATH_CORE);
            for (int k = 0; k < DISSOLVE_FEATHERS; k++) {
                double a = Math.PI * 2 * k / DISSOLVE_FEATHERS + random.nextDouble() * 0.4;
                Vec3 out = new Vec3(Math.cos(a), 0.1 + random.nextDouble() * 0.6, Math.sin(a)).normalize();
                drift(c.add(out.scale(0.9)), c.add(out.scale(3.5 + random.nextDouble() * 1.5)), FEATHER_FLIGHT, 0.55f);
            }
            sl.sendParticles(ParticleTypes.GLOW, c.x, c.y, c.z, 24, 0.8, 0.8, 0.8, 0.15);
            sl.sendParticles(ParticleTypes.WAX_ON, c.x, c.y, c.z, 20, 1.0, 1.0, 1.0, 0.3);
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
