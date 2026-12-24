package com.celestialascent.stars;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2.Spec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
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
 * Sun Herald (1,600 HP), the herald of a dying sun with a staff of sunlight. Converted to the 2.0 framework (stage a:
 * mechanics, minion, texts; its 1.x clips stay until stage b).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: solar_flare (a beam along the ground that follows its target), sunburst (a blast round it),
 *       corona_ring (a ring of fire racing out: jump it), dawn_blade (three sweeps of its staff), skyward_spears (its
 *       anti-air: sunspears at a flier, which ground it);</li>
 *   <li>stage 2 adds eclipse (darkness, and strikes from the darkened sky where each player stood), sunspear_volley (five
 *       spears down five warning lines) and solar_wind (its gap breaker: a blast of wind that throws everyone near it
 *       about 8 blocks away); the combo high_noon chains dawn_blade, sunburst and sunspear_volley;</li>
 *   <li>stage 3 adds supernova (the ultimate: everyone in the open burns, cover saves) and heliacal_rise (its gap
 *       closer: it rises 8 blocks, rains fire for 5 s and comes down on its target).</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on the first tick, {@code onImpact}) and
 * RECOVERY (the player's opening). Every designed hit lands: hits of one run on one victim come at least
 * {@link #HIT_GAP} ticks apart (the beam's pulses, the sweeps, the eclipse's strikes, the rain's waves), and a move that
 * hits each victim once marks it struck only when {@link #strike} says the hit landed, so a swallowed hit is tried again
 * on the next few ticks ({@link #strikeOnce}): only for a victim its zone held as it landed, never for one who steps in
 * after. It sets nothing alight: the 1.x burn is folded into its designed hits (half of the burn each hit used to
 * leave) and its sun fire.
 *
 * <p>Its arena: sun fire ({@link SunFireBlock}, the mod's own non-spreading fire), as saved, timed arena edits tagged
 * {@link #SUN_FIRE}. As each stage begins, {@link #STAGE_PATCHES} patches kindle round its home once the stage change's
 * shockwave has thrown everyone (sparing where anyone stands), and every {@link #PATCH_EVERY} ticks after that new ones
 * kindle while it fights (a target, or a player in its arena), shown by a steady zone first; the rain of heliacal_rise
 * leaves small patches where it lands. Whoever stands in its sun fire burns ({@link #SUN_FIRE_DAMAGE} every
 * {@link #SUN_FIRE_EVERY} ticks, its own damage type, {@link SunFireDamage}: no knockback, past shields). Without arena
 * edits (config, mob griefing, claims) a patch is a steady zone that burns the same.
 *
 * <p>A target hiding behind cover sees it step out of the light next to it (the default teleport) and swing its staff:
 * it never breaks cover, which its supernova asks players to find. Its minion is the Ember Acolyte.
 */
public class SunHerald extends CelestialBoss {
    /** Sun fire, read when needed (after the registries). */
    private static BlockState sunFire() {
        return Stars.SUN_FIRE.get().defaultBlockState();
    }

    /** A player ignores a hit no stronger than the last for this many ticks after it (vanilla). */
    public static final int IMMUNE_TICKS = 10;
    /** Ticks between the hits of one run on one victim: more than the immunity, with a margin for tick order. */
    public static final int HIT_GAP = IMMUNE_TICKS + 2;

    // ---- arena: sun fire ----
    /** Tag of every sun-fire arena edit. */
    public static final String SUN_FIRE = "sun_fire";
    /** Patches that kindle as each stage begins, and every {@link #PATCH_EVERY} ticks in it; index: the phase. */
    public static final int[] STAGE_PATCHES = {0, 4, 6};
    /** A stage patch: its radius, how far from home its centre lies, how far from another patch, an enemy or the herald. */
    public static final double PATCH_RADIUS = 1.5, PATCH_MIN = 5, PATCH_MAX = 11, PATCH_SPACING = 4, PATCH_CLEAR = 3;
    /** Ticks a stage patch burns, ticks between kindlings, ticks its steady zone shows first. */
    public static final int PATCH_TICKS = 500, PATCH_EVERY = 600, KINDLE_WARN = 20;
    /** Tick of the stage change on which its patches kindle: once the shockwave's throw is over (about 14 ticks). */
    public static final int PATCH_DELAY = 16;
    /** Sun fire burns whoever stands in it this hard, every this many ticks (outside scenes). */
    public static final int SUN_FIRE_EVERY = 20;
    public static final float SUN_FIRE_DAMAGE = 2;

    // ---- solar_flare ----
    /** The beam: its reach along the ground, half its width, how far it turns toward its target a tick (degrees). */
    public static final double FLARE_REACH = 24, FLARE_HALF = 0.9, FLARE_TURN = 1.5;
    public static final int FLARE_WINDUP = 14, FLARE_PULSES = 3;
    /**
     * 5 (its 1.x pulse) and half of a 4 s burn: 1.x's immunity frames let one 5 land every 12 ticks, as these do.
     * B1 balance, rule R1: within half and twice the herald's typical hit (7 raised to the band's low end).
     */
    public static final float FLARE_DAMAGE = 7.5f;

    // ---- sunburst ----
    public static final double SUNBURST_RADIUS = 7, SUNBURST_PUSH = 0.9, SUNBURST_LIFT = 0.4;
    /** 20 (1.x) and half of its 6 s burn. */
    public static final float SUNBURST_DAMAGE = 23;

    // ---- corona_ring ----
    /** The ring: how far it races out, how fast (blocks a tick), half its band, and how high it still hits (jump it). */
    public static final double CORONA_RADIUS = 24, CORONA_SPEED = 0.6, CORONA_BAND = 0.9, CORONA_JUMP = 1.0;
    public static final int CORONA_TICKS = (int) Math.ceil(CORONA_RADIUS / CORONA_SPEED);
    /** 12 (1.x) and half of its 5 s burn. */
    public static final float CORONA_DAMAGE = 14.5f;

    // ---- dawn_blade ----
    /** Three sweeps, this many ticks apart, each a wedge this long and this wide to each side (degrees). */
    public static final int DAWN_SWEEPS = 3, DAWN_GAP = 13, DAWN_RETRY = 2;
    public static final double DAWN_REACH = 5.5, DAWN_HALF = 70;
    /** Damage of each sweep: the last, a two-handed blow, the hardest. */
    public static final float[] DAWN_DAMAGE = {11, 11, 15};

    // ---- skyward_spears (anti-air) ----
    public static final int SKY_FLIGHT = 6;
    public static final double SKY_RANGE = 40;
    public static final float SKY_DAMAGE = 10;

    // ---- eclipse ----
    /**
     * A strike's circle fills this many ticks before the strike; strikes come this many ticks apart. Its Darkness, from
     * the impact (the first strike), lasts about as long as the eclipse: vanilla fades it out over its last 22 ticks, so
     * its fog is gone soon after the eclipse ends and never darkens the next attack's warning.
     */
    public static final int ECLIPSE_FALL = 15, ECLIPSE_STEP = 15, ECLIPSE_STRIKES = 4, ECLIPSE_DARK = 80;
    public static final double ECLIPSE_RADIUS = 1.5, ECLIPSE_REACH = 32;
    /**
     * How high over its circle the eclipse's pillar strikes (blocks): it comes down from the sky through the whole column,
     * so a player climbing a ladder or a tower over the circle (which lies on the floor under it) is struck too.
     */
    public static final double ECLIPSE_HEIGHT = 24;
    /** 15 a strike, flat (1.x's strike). */
    public static final float ECLIPSE_DAMAGE = 15;

    // ---- sunspear_volley ----
    /** Five spears, fanned this many degrees apart, one landing every this many ticks; each line this long and wide. */
    public static final int SPEARS = 5, SPEAR_GAP = 3, SPEAR_FLIGHT = 4, SPEAR_RETRY = 2;
    public static final double SPEAR_SPREAD = 12, SPEAR_LENGTH = 18, SPEAR_HALF = 0.6, SPEAR_FROM = 1.5;
    public static final float SPEAR_DAMAGE = 14;

    // ---- solar_wind ----
    /** Everyone within this radius is thrown about 8 blocks (this speed and lift from the ground, made safe). */
    public static final double WIND_RADIUS = 9, WIND_SPEED = 1.6, WIND_LIFT = 0.5, WIND_TRIGGER = 5;

    // ---- supernova ----
    public static final int NOVA_CHARGE = 60;
    public static final double NOVA_REACH = 40;
    /**
     * 34 (1.x) and half of its 8 s burn. B1 balance, rule R1: within half and twice the herald's typical hit (38 lowered
     * to the band's high end).
     */
    public static final float NOVA_DAMAGE = 30;

    // ---- heliacal_rise ----
    /** It rises this high, after crouching this many ticks of its windup. */
    public static final double RISE_HEIGHT = 8;
    public static final int RISE_WINDUP = 20, RISE_CROUCH = 6;
    /** The rain (5 s): waves this many ticks apart, each glob's circle filling while it falls this many ticks. */
    public static final int RAIN_WAVES = 5, RAIN_GAP = 22, RAIN_FALL = 14, RAIN_STRAYS = 2, RAIN_FIRE_TICKS = 160;
    public static final double RAIN_RADIUS = 1.6, RAIN_SPREAD = 12, RAIN_FIRE_RADIUS = 1.0, RAIN_HEIGHT = 14;
    public static final float RAIN_DAMAGE = 9;
    /** The landing: its circle fills while it comes down; it lands this far short of its target. */
    public static final int LAND_FALL = 14, LAND_RETRY = 2;
    public static final double LAND_RADIUS = 3.5, LAND_SHORT = 2, LAND_PUSH = 0.6, LAND_LIFT = 0.35;
    public static final float LAND_DAMAGE = 16;
    /** Ticks after the impact: the landing's circle appears (as the last glob lands), and it lands. */
    public static final int LAND_ZONE_AT = (RAIN_WAVES - 1) * RAIN_GAP + RAIN_FALL, LAND_AT = LAND_ZONE_AT + LAND_FALL;
    /** Leads aimed globs: where the target will be this many ticks on, at most this far off along each axis. */
    private static final double RAIN_LEAD = 10, RAIN_JITTER = 0.6;

    // ---- real effects (Fx 2.0, stage c) ----
    /** Its sun fire's light: white-gold (beams, rings, shells), whiter at the heart, deeper gold for its embers' glow. */
    public static final int SUN = 0xFFE9A8, SUN_HOT = 0xFFF6DC, SUN_DEEP = 0xFFC468;
    /**
     * Where its staff's sun is while the flare burns (model pixels, Bedrock axes: the attack.solar_flare clip thrusts the
     * staff forward and down on the impact, its sun 4 blocks out in front, a little to its right, about 1.8 up; the mean
     * of the held pose, ticks 14 to 39, which trembles round it by half a block at most). The flare's beam starts there.
     */
    public static final Vec3 FLARE_SUN = new Vec3(-5.4, 29.8, -64.9);
    /**
     * The flare's two beams: from the staff's sun to the line's end ({@link #FLARE_LOW} over the ground there), and its
     * burning strip along the ground ({@link #FLARE_STRIP} up) from the line's start to its end; the strip's hit radius is
     * the line's half width less a player's half width, so it burns where the line's own test did. Both are drawn whole
     * on the impact and re-aimed onto the line every tick as it turns ({@code Fx2.Handle.aim}; their hits along the ease,
     * {@link #flareSwept}); they live {@link #FLARE_BEAM_TICKS} (stopped as the flare ends).
     */
    public static final double FLARE_LOW = 0.45, FLARE_STRIP = 0.2;
    public static final int FLARE_BEAM_TICKS = 60;
    /** The corona's ring of light: it starts a tick before the impact and races out a tick past its last step. */
    public static final int CORONA_FX_TICKS = CORONA_TICKS + 3;
    /**
     * Life of a pillar of sunlight (the eclipse's), and how many ticks before its strike it starts (it shoots down in 2);
     * its glow and core: a modest beam, the circle-sized impact being the pool of light it lands in. Its hit is its
     * circle's column.
     */
    public static final int PILLAR_TICKS = 12, PILLAR_LEAD = 2;
    public static final double PILLAR_WIDTH = 1.1, PILLAR_CORE = 0.5;
    /** A streak of fire or a spear of light shooting out (a beam of this life reaches its end in a sixth of it). */
    public static final int STREAK_LIFE = 36, STREAK = 6;
    /** The supernova's shell: how many ticks it takes to race out to its reach. */
    public static final int NOVA_SHELL_TICKS = 8;
    /**
     * The supernova's cover tell: over the last {@link #NOVA_TELL} ticks of its charge, a thin aim of its light from its
     * core to each player it will burn (one whose eyes its core sees), none to one in cover, re-aimed every
     * {@link #NOVA_TELL_EVERY} ticks (a player stepping into cover loses its aim).
     */
    public static final int NOVA_TELL = 20, NOVA_TELL_EVERY = 4;

    public SunHerald(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 2600;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1600).add(Attributes.ATTACK_DAMAGE, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 22).add(Attributes.ARMOR_TOUGHNESS, 12)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.5);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald"); }
    /** Its legs hang from "body": the flinch tilts the torso, so the feet stay planted. */
    @Override public List<String> flinchBones() { return List.of("torso", "head"); }
    @Override public double baseMaxHealth() { return 1600; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.YELLOW; }
    /**
     * "main" blends 5 ticks, as every boss's: its flame disc and rays spin on their own ({@link #spinningBones()}), so no
     * clip keys them and no blend can turn them back the long way (stage b keyed them in whole symmetry steps per clip,
     * which is why it had no blend). With the blend the stages have postures of their own.
     */
    @Override protected int animTransition() { return 5; }

    /** The flame disc (24-fold) and its rays (16-fold) the other way round, each about its own z (they face forward). */
    private static final List<SpinningBone> SPINNING = List.of(new SpinningBone("halo", 0.6f, net.minecraft.core.Direction.Axis.Z),
            new SpinningBone("halo_rays", -0.9f, net.minecraft.core.Direction.Axis.Z));

    @Override
    public List<SpinningBone> spinningBones() {
        return SPINNING;
    }

    /**
     * Slow in stage 1, racing in stage 3; quicker as it walks and in an attack, blazing up through a stage change and the
     * intro, guttering while it is exhausted, and dying down as it burns out.
     */
    @Override
    public float spinSpeed(boolean moving) {
        if (scene() == BossScene.DEATH) return 0.3f;
        if (isStaggered()) return 0.25f;
        if (scene() == BossScene.TRANSITION) return 5f;
        if (scene() == BossScene.INTRO) return 2.5f;
        return (1 + 1.2f * Mth.clamp(phase(), 0, 2)) * (moving ? 1.2f : 1f) * (isAttacking() ? 2f : 1f);
    }
    @Override protected EntityType<? extends BossMinion> minionType() { return Stars.EMBER_ACOLYTE.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    private Telegraph aimZone;
    private Vec3 aimDir;
    /** solar_flare: the beam's yaw now (degrees) and when each victim was last struck by this beam. */
    private float flareYaw;
    private final Map<UUID, Long> flareStruck = new HashMap<>();
    /** dawn_blade: the sweep coming next (its zone) and where it is aimed. */
    private Telegraph dawnZone;
    private Vec3 dawnAim;
    /** eclipse and heliacal_rise: the target as the move began (they persist past it). */
    private LivingEntity eclipseTarget, riseTarget;
    /** sunspear_volley: the five lines, in the order the spears land. */
    private List<Telegraph> spearLines = List.of();
    /** heliacal_rise: where it rose from, how high it hovers, and its landing (null until the landing begins). */
    private Vec3 riseTop, landSpot;
    private Telegraph landZone;

    /** solar_flare: its two beams now (stopped as the flare ends). */
    private Fx2.Handle flareBeam = Fx2.Handle.NONE, flareStrip = Fx2.Handle.NONE;
    /** corona_ring: its ring of light while the attack runs (it starts a tick before the impact), as it was sent, or null. */
    private Fx2.Spec coronaRing;

    /** The corona's ring as it was sent (what its steps strike with), or null outside the corona: a GameTest hook. */
    public Spec coronaRing() {
        return coronaRing;
    }
    /** The heat over its arena from stage 2 on: a volume of embers renewed with each kindling. */
    private Fx2.Handle heat = Fx2.Handle.NONE;

    /** Patches that burn as steady zones (refused arena edits); not saved, as a hazard. */
    private final List<FallbackPatch> fallbackPatches = new ArrayList<>();
    /** Game time of the next kindling of stage patches, or -1 (stage 1). Saved: a reload keeps it. */
    private long nextKindle = -1;
    /** The stage whose sun-fire hint was sent (once a stage), or -1. */
    private int sunFireHinted = -1;

    /** A refused patch: its area (steady), until when it burns, its zone. */
    private record FallbackPatch(Telegraph area, long until, WarningZone zone) {}

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 2: three sweeps of the staff, the blast round it, then five spears after whoever got away.
        combos.add(BossCombo.of("high_noon", "dawn_blade", "sunburst", "sunspear_volley").phase(1).weight(9).cooldown(400).range(0, 5));
    }

    private void registerStageOne() {
        // A beam of sunlight burns along the ground toward its target and follows it, a little slower than a running
        // player near it. It ends with its target (a targeted move).
        attacks.add(BossAttack.of("solar_flare").range(3, FLARE_REACH).cooldown(70).weight(13)
                .windup(FLARE_WINDUP).active(2 * HIT_GAP + 2).recovery(16)
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    flareYaw = Telegraph.yawOf(aimDir);
                    flareStruck.clear();
                    aimZone = flareLine(aimDir);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        holdFacing(position().add(aimDir));
                        return;
                    }
                    flareTick(t, i - b.currentAttack().impactTick());
                })
                .onEnd((b, t, i) -> {
                    flareBeam.stop(); // however it ends: the beam goes out with the flare
                    flareStrip.stop();
                    flareBeam = flareStrip = Fx2.Handle.NONE;
                    flareBeamBefore = flareStripBefore = null;
                }));

        // A blast of sunlight round it: everyone in the circle is hurt and thrown back (never off the island).
        attacks.add(BossAttack.of("sunburst").range(0, SUNBURST_RADIUS).cooldown(70).weight(13).persists()
                .windup(18).active(4).recovery(14)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(base(position()), SUNBURST_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.BLAZE_SHOOT, 2f, 0.6f);
                })
                .onImpact((b, t, i) -> sunburst(b.currentAttack().activeTicks())));

        // A ring of fire races out from under it over the arena: jump over it.
        attacks.add(BossAttack.of("corona_ring").range(0, CORONA_RADIUS).cooldown(120).weight(10).persists()
                .windup(16).active(CORONA_TICKS + 1).recovery(14)
                .onStart((b, t, i) -> {
                    hint("corona_ring");
                    aimZone = Telegraph.circle(base(position()), CORONA_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 0.8f);
                })
                .onTick((b, t, i) -> {
                    // its ring of light starts a tick before the impact: on the impact it is where the first step strikes
                    if (i == b.currentAttack().impactTick() - 1) {
                        Spec ring = coronaSpec(aimZone.origin());
                        coronaRing = StarFx.drawn(attackFx(ring), ring); // as sent (its seed filled in): what its steps strike with
                    }
                })
                .onImpact((b, t, i) -> corona(aimZone.origin()))
                .onEnd((b, t, i) -> {
                    coronaRing = null;
                }));

        // Three sweeps of its staff in front of it, each aimed where its target is as the last one lands: back away.
        attacks.add(BossAttack.of("dawn_blade").range(0, DAWN_REACH - 0.5).cooldown(80).weight(12)
                .windup(14).active((DAWN_SWEEPS - 1) * DAWN_GAP + DAWN_RETRY + 1).recovery(16)
                .onStart((b, t, i) -> {
                    hint("dawn_blade");
                    dawnAim = t.position();
                    dawnZone = dawnSweep(dawnAim);
                    telegraph(dawnZone);
                    playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 0.6f);
                })
                .onTick((b, t, i) -> holdFacing(dawnAim))
                .onImpact((b, t, i) -> sweep(0)));

        // Anti-air: sunspears flung at a flying or perched target, which pull it down (grounded).
        attacks.add(BossAttack.of("skyward_spears").antiAir().range(0, SKY_RANGE).cooldown(120).weight(10)
                .windup(12).active(SKY_FLIGHT + 1).recovery(14)
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 2f, 1.4f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.skyward_spears").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> skySpears(t)));
    }

    private void registerStageTwo() {
        // The sky darkens; strikes fall where each player stood a moment before: keep moving.
        attacks.add(BossAttack.of("eclipse").phase(1).range(0, ECLIPSE_REACH).cooldown(200).weight(9).persists()
                .windup(16).active((ECLIPSE_STRIKES - 1) * ECLIPSE_STEP + 1).recovery(16)
                .onStart((b, t, i) -> {
                    hint("eclipse");
                    eclipseTarget = t;
                    eclipseSky(b.currentAttack().duration());
                    playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3f, 0.5f);
                })
                // The sky darkens as the first strike falls, for about as long as the strikes come.
                .onImpact((b, t, i) -> {
                    for (LivingEntity e : enemiesIn(position(), ECLIPSE_REACH + 8)) {
                        if (e instanceof Player p) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ECLIPSE_DARK, 0), this);
                    }
                })
                .onTick((b, t, i) -> {
                    int first = b.currentAttack().impactTick() - ECLIPSE_FALL;
                    int k = i - first;
                    if (k >= 0 && k % ECLIPSE_STEP == 0 && k / ECLIPSE_STEP < ECLIPSE_STRIKES) eclipseMarks();
                }));

        // Five spears thrown down five warning lines fanned toward its target, one after another.
        attacks.add(BossAttack.of("sunspear_volley").phase(1).range(0, SPEAR_LENGTH).cooldown(110).weight(10).persists()
                .windup(18).active((SPEARS - 1) * SPEAR_GAP + SPEAR_RETRY + 1).recovery(16)
                .onStart((b, t, i) -> {
                    hint("sunspear_volley");
                    planSpears(flatDirTo(t), b.currentAttack().impactTick());
                    playSound(SoundEvents.TRIDENT_RIPTIDE_2.value(), 2f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP && !spearLines.isEmpty()) holdFacing(position().add(aimDir));
                })
                .onImpact((b, t, i) -> volley()));

        // Gap breaker: a blast of solar wind throws everyone near it about 8 blocks away (never off the island).
        attacks.add(BossAttack.of("solar_wind").phase(1).range(0, WIND_TRIGGER).cooldown(160).weight(12).persists()
                .windup(16).active(4).recovery(18)
                .onStart((b, t, i) -> {
                    hint("solar_wind");
                    aimZone = Telegraph.circle(base(position()), WIND_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.ELYTRA_FLYING, 2f, 1.4f);
                })
                .onImpact((b, t, i) -> solarWind(aimZone)));
    }

    private void registerStageThree() {
        // Ultimate: it burns white-hot; everyone in the open within its reach burns. Cover saves.
        attacks.add(BossAttack.of("supernova").ultimate().phase(2).range(0, NOVA_REACH).cooldown(320).weight(8).persists()
                .windup(NOVA_CHARGE).active(4).recovery(20)
                .onStart((b, t, i) -> {
                    hint("supernova");
                    aimZone = Telegraph.circle(base(position()), NOVA_REACH);
                    telegraph(aimZone);
                    novaCharge(b.currentAttack().impactTick());
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.WINDUP) return;
                    int tell = b.currentAttack().impactTick() - NOVA_TELL;
                    if (i >= tell && (i - tell) % NOVA_TELL_EVERY == 0) novaTell();
                    if (i % 4 == 0) Fx.ring(sl(), ParticleTypes.FLAME, position().add(0, getBbHeight() / 2, 0), 6 - i * 0.09, 10, 0);
                    if (i % 20 == 0) playSound(SoundEvents.BEACON_POWER_SELECT, 3f, 0.5f + i / 60f);
                })
                .onImpact((b, t, i) -> supernova(aimZone, b.currentAttack().activeTicks())));

        // Gap closer: it rises 8 blocks, rains fire round its target for 5 s, and comes down on it.
        attacks.add(BossAttack.of("heliacal_rise").gapCloser().phase(2).range(0, 30).cooldown(300).weight(8).persists()
                .windup(RISE_WINDUP).active(LAND_AT + LAND_RETRY + 1).recovery(20)
                .when((b, t) -> isEnemy(t) && withinLeash(t.position()))
                .onStart((b, t, i) -> {
                    hint("heliacal_rise");
                    riseTarget = t;
                    riseTop = riseTop();
                    landSpot = null;
                    landZone = null;
                    setNoGravity(true);
                    playSound(SoundEvents.BEACON_ACTIVATE, 2.5f, 1.2f);
                })
                .onTick((b, t, i) -> riseTick(i))
                .onImpact((b, t, i) -> {
                    for (int w = 0; w < RAIN_WAVES; w++) {
                        if (w == 0) rainWave();
                        else later(w * RAIN_GAP, this::rainWave);
                    }
                    later(LAND_ZONE_AT, this::landStart);
                })
                // However it ends (a stagger, its death, cut short in the air): gravity takes it again.
                .onEnd((b, t, i) -> {
                    setNoGravity(false);
                    landSpot = null;
                }));
    }

    /**
     * Its ambient accent in place of vanilla's flames round it: every {@link StarFx#AMBIENT_EVERY} ticks (never in its
     * intro, kneeling in its eclipse) its halo throws off two small sparks of sun fire (glowing debris with ember trails)
     * that fall round its feet (too short to be stored for late joiners).
     */
    @Override
    public void tick() {
        super.tick();
        if (!StarFx.ambientDue(this)) return;
        Vec3 h = modelPoint(HALO_AT);
        fx(Fx2.debris(h, position(), 1.8, Fx2.Piece.LAVA_BOMB, 30).count(2).height(0.8).inner(0.12));
    }

    // ------------------------------------------------------------------ aim and ground

    /** The direction to a target, flat (along the ground); the way it faces when it is over it. */
    private Vec3 flatDirTo(LivingEntity target) {
        Vec3 d = target.position().subtract(position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : flat.normalize();
    }

    /**
     * The ground under a point near it, looked for from its own height (rule 4.8: where its zones lie). Its no-ground
     * answer: its own height, so a zone reaching over the island's edge still lies at the level it fights on.
     */
    private Vec3 base(Vec3 p) {
        double y = ZoneGround.groundY(level(), Mth.floor(p.x), Mth.floor(p.z), getY(), 16);
        return new Vec3(p.x, Double.isNaN(y) ? getY() : y, p.z);
    }

    /**
     * The ground under the point {@code x, z} looked for from the feet height {@code feetY} down, at most {@code depth}
     * blocks ({@link ZoneGround#groundUnder}: judged at the point, with room over it, never from above the feet), or null
     * where there is none, as over the void (no strike lands there).
     */
    private Vec3 groundUnder(double x, double z, double feetY, int depth) {
        double y = ZoneGround.groundUnder(level(), x, z, feetY, depth);
        return Double.isNaN(y) ? null : new Vec3(x, y, z);
    }

    /** Whether a point is within the home leash with room to spare: a gap closer must end where it may stay. */
    private boolean withinLeash(Vec3 p) {
        Vec3 h = Vec3.atBottomCenterOf(home());
        return Math.hypot(p.x - h.x, p.z - h.z) <= CelestialBoss.HOME_LEASH - 4;
    }

    /** One step of a scripted move: the rest of the way to {@code to}, shared out over the ticks left (blocked by blocks). */
    private void moveToward(Vec3 to, int ticksLeft) {
        Vec3 rest = to.subtract(position());
        move(MoverType.SELF, rest.scale(1.0 / Math.max(1, ticksLeft)));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    /**
     * How far a line along the ground reaches from it along {@code dir} before a block stands in its way, at knee height:
     * a wall stops the beam and the spears, and whoever is behind it is not in their zone.
     */
    private double reachAlong(Vec3 dir, double reach) {
        Vec3 from = position().add(0, 0.6, 0);
        Vec3 to = from.add(dir.scale(reach));
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double len = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().subtract(from).horizontalDistance() : reach;
        return Math.max(1.5, len);
    }

    /** A target the anti-air answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /** Players it aims at (each enemy player within {@code reach}) and the move's target, if it is an enemy. */
    private Set<LivingEntity> aimTargets(LivingEntity t, double reach) {
        Set<LivingEntity> out = new LinkedHashSet<>();
        if (t != null && isEnemy(t)) out.add(t);
        for (LivingEntity e : enemiesIn(position(), reach)) if (e instanceof Player) out.add(e);
        return out;
    }

    // ------------------------------------------------------------------ solar_flare

    /** The beam's line along the ground from under it along {@code dir}, as far as nothing stands in its way. */
    private Telegraph flareLine(Vec3 dir) {
        Vec3 from = base(position().add(dir.scale(0.6)));
        return Telegraph.line(from, from.add(dir.scale(reachAlong(dir, FLARE_REACH) - 0.6)), FLARE_HALF);
    }

    /**
     * One tick of the beam ({@code k} ticks after the impact): it turns toward its target by at most
     * {@link #FLARE_TURN} degrees, its line shown where it burns now (a sweep's moving zone, made every tick), and burns
     * whoever stands in it, each victim at most once every {@link #HIT_GAP} ticks (so every pulse lands).
     */
    private void flareTick(LivingEntity t, int k) {
        if (t != null) {
            float want = Telegraph.yawOf(flatDirTo(t));
            flareYaw += Mth.clamp(Mth.wrapDegrees(want - flareYaw), (float) -FLARE_TURN, (float) FLARE_TURN);
        }
        double a = Math.toRadians(flareYaw);
        aimDir = new Vec3(-Math.sin(a), 0, Math.cos(a));
        holdFacing(position().add(aimDir));
        Telegraph line = flareLine(aimDir);
        aimZone = line;
        telegraph(line.moving(), stageColor(), 2);
        flareDraw(line, k);
        Vec3 end = line.origin().add(aimDir.scale(line.length()));
        if (k % 4 == 0) sl().sendParticles(ParticleTypes.SMALL_FLAME, end.x, end.y + 0.2, end.z, 3, 0.3, 0.1, 0.3, 0.02); // sparks where it burns
        if (k % 8 == 0) playSound(SoundEvents.FIRE_AMBIENT, 2f, 0.6f);
        long now = level().getGameTime();
        Spec beam = flareBeam.spec(), strip = flareStrip.spec();
        if (beam == null || strip == null) return;
        // what the beams swept since the last tick, along the ease the clients draw (Fx2Hits.beamSweepHits)
        Spec beam0 = flareBeamBefore != null ? flareBeamBefore : beam, strip0 = flareStripBefore != null ? flareStripBefore : strip;
        for (LivingEntity e : enemiesIn(flareBox(beam0, strip0).minmax(flareBox(beam, strip)))) {
            Long last = flareStruck.get(e.getUUID());
            if (last != null && now - last < HIT_GAP) continue;
            if (!flareSwept(e, beam0, strip0)) continue;
            if (strike(e, FLARE_DAMAGE)) flareStruck.put(e.getUUID(), now);
        }
    }

    /** The flare's beams as they were drawn the tick before (null on the impact): what its sweep starts from. */
    private Spec flareBeamBefore, flareStripBefore;

    /**
     * The flare's beams for its line now: drawn whole on the impact (the beam of sunlight fires at once, as its line
     * burns at once, {@link #wholeBeam}), then re-aimed onto its line every tick as it turns ({@code Fx2.Handle.aim}: the
     * clients ease them round between ticks, so no ghost of an old beam fades behind it), as the Empire bosses' beams.
     */
    private void flareDraw(Telegraph line, int k) {
        Vec3 sun = modelPoint(FLARE_SUN);
        Spec beamNow = flareSpec(sun, line), stripNow = flareStripSpec(line);
        if (k == 0 || !flareBeam.running() || !flareStrip.running()) {
            flareBeam.stop();
            flareStrip.stop();
            flareBeam = wholeBeam(beamNow);
            flareStrip = wholeBeam(stripNow);
            flareBeamBefore = flareStripBefore = null;
        } else {
            flareBeamBefore = flareBeam.spec();
            flareStripBefore = flareStrip.spec();
            flareBeam.aim(beamNow.from(), beamNow.to());
            flareStrip.aim(stripNow.from(), stripNow.to());
        }
        Vec3 dir = Vec3.directionFromRotation(0, line.yaw());
        flareOffset = Math.abs(-dir.z * (sun.x - line.origin().x) + dir.x * (sun.z - line.origin().z));
    }

    /**
     * Whether the flare touched a creature since the last tick: its burning strip along the ease from where it was drawn
     * then to now ({@code Fx2Hits.beamSweepHits}), or its beam along the same ease (steps of at most
     * {@code Fx2Hits.BEAM_SWEEP_STEP} at each end), each step's drawn beam by the exact distance against its hit radius
     * less how far its start lies off the line ({@link #flareOffset}): a turning flare burns whoever it was drawn crossing,
     * and never past its line.
     */
    private boolean flareSwept(LivingEntity e, Spec beam0, Spec strip0) {
        return flareSweptTouches(beam0, flareBeam.spec(), flareBeam.age(), strip0, flareStrip.spec(), flareStrip.age(), flareOffset,
                e.getBoundingBox());
    }

    /**
     * {@link #flareSwept} as a pure function (a GameTest hook): whether the flare drawn from {@code beam0} and
     * {@code strip0} the tick before to {@code beam} and {@code strip} now (at ages {@code beamAge}, {@code stripAge})
     * touched {@code box} along the ease: the strip through {@code Fx2Hits.beamSweepHits}, the beam along the same ease
     * against its radius less {@code offset} (how far its start lies off the line).
     */
    public static boolean flareSweptTouches(Spec beam0, Spec beam, double beamAge, Spec strip0, Spec strip, double stripAge, double offset,
                                            AABB box) {
        if (Fx2Hits.beamSweepHits(strip0, strip, stripAge, box)) return true;
        double move = Math.max(beam0.from().distanceTo(beam.from()), beam0.to().distanceTo(beam.to()));
        int n = Math.max(1, (int) Math.ceil(move / Fx2Hits.BEAM_SWEEP_STEP));
        for (int i = n; i >= 1; i--) {
            double f = (double) i / n;
            Spec s = i == n ? beam : beam.ends(beam0.from().lerp(beam.from(), f), beam0.to().lerp(beam.to(), f));
            double at = Math.max(0, beamAge - 1 + f), r = Fx2Hits.beamRadius(s, at) - offset;
            if (r > 0 && Fx2Hits.segmentBoxDistanceSq(s.from(), Fx2Hits.beamHead(s, at), box) <= r * r) return true;
        }
        return false;
    }

    /**
     * How far the beam's start (the staff's sun) lies off the line's axis (blocks, sideways): its hit radius is narrowed
     * by this, so it never reaches past the line on that side ({@link #flareTouches}).
     */
    private double flareOffset;

    /**
     * The flare's beam: a pulsing beam of white-gold sunlight from the staff's sun ({@link #FLARE_SUN}) to the line's end,
     * {@link #FLARE_LOW} over the ground there (it slants down through anyone standing on the line).
     */
    public static Spec flareSpec(Vec3 sun, Telegraph line) {
        Vec3 end = line.origin().add(Vec3.directionFromRotation(0, line.yaw()).scale(line.length())).add(0, FLARE_LOW, 0);
        return Fx2.beam(sun, end, 0.75, FLARE_BEAM_TICKS).inner(0.26).color(SUN).with(Fx2.PULSE);
    }

    /**
     * The flare's burning strip: a beam lying along the ground ({@link #FLARE_STRIP} up) from the line's start to its end,
     * its hit radius the line's half width less a player's half width ({@code Fx2Hits.beamRadius}).
     */
    public static Spec flareStripSpec(Telegraph line) {
        Vec3 dir = Vec3.directionFromRotation(0, line.yaw());
        Vec3 a = line.origin().add(0, FLARE_STRIP, 0), b = a.add(dir.scale(line.length()));
        double hit = FLARE_HALF - StarFx.PLAYER_HALF, core = 0.25;
        return Fx2.beam(a, b, 2 * hit - core, FLARE_BEAM_TICKS).inner(core).color(SUN_DEEP);
    }

    /**
     * Whether the flare touches a creature now: its burning strip ({@code Fx2Hits.beamHits}: the line's width), or its
     * beam, by the exact distance to the beam drawn ({@code Fx2Hits.segmentBoxDistanceSq}) against its hit radius less how
     * far its start lies off the line ({@link #flareOffset}): within the drawn beam, and never past the line. A GameTest
     * hook too.
     */
    public boolean flareTouches(LivingEntity e) {
        Spec beam = flareBeam.spec(), strip = flareStrip.spec();
        if (beam == null || strip == null) return false;
        AABB box = e.getBoundingBox();
        if (Fx2Hits.beamHits(strip, flareStrip.age(), box)) return true;
        double r = Fx2Hits.beamRadius(beam, flareBeam.age()) - flareOffset;
        return r > 0 && Fx2Hits.segmentBoxDistanceSq(beam.from(), Fx2Hits.beamHead(beam, flareBeam.age()), box) <= r * r;
    }

    /** The box to look for whom the flare's beams may touch. */
    private static AABB flareBox(Spec beam, Spec strip) {
        return new AABB(beam.from(), beam.to()).minmax(new AABB(strip.from(), strip.to())).inflate(beam.width() + 0.5);
    }

    /** A GameTest hook: the flare's beam and burning strip now (NONE outside it). */
    public Fx2.Handle flareBeam() {
        return flareBeam;
    }

    public Fx2.Handle flareStrip() {
        return flareStrip;
    }

    /**
     * A beam already whole: started as if it had shot out already ({@code Fx2Hits.beamExtend}, its glow full after 2
     * ticks: {@code beamScale}), so a turning beam re-drawn at its new angle never shoots out again.
     */
    private Fx2.Handle wholeBeam(Spec beam) {
        return fxStartedAgo(beam, (int) Math.ceil(Math.max(2, Fx2Hits.beamExtend(beam))));
    }

    // ------------------------------------------------------------------ sunburst

    /**
     * The sunburst: everyone in its circle at the impact is hurt and thrown back from it, once each (a swallowed hit
     * tried again on the next active ticks: {@link #strikeOnce}).
     */
    private void sunburst(int ticks) {
        Vec3 c = position();
        // a shell of sunlight bursting out over its circle, the ground flashing white-gold, heat and embers rising
        Vec3 g = aimZone.origin();
        fx(Fx2.dome(g, SUNBURST_RADIUS, 6).height(SUNBURST_RADIUS * 0.5).material(Fx2.Material.LIGHT).color(SUN).with(Fx2.SPREAD));
        fx(Fx2.pool(g, SUNBURST_RADIUS, 14).material(Fx2.Material.LIGHT).color(SUN));
        fx(Fx2.embers(g, 4, 5, 30).density(1.2));
        sl().sendParticles(ParticleTypes.FLAME, c.x, c.y + 1, c.z, 20, 3, 1, 3, 0.2);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.8f);
        strikeOnce(enemiesIn(aimZone), SUNBURST_DAMAGE, ticks - 1, e -> throwFrom(e, c, SUNBURST_PUSH, SUNBURST_LIFT));
    }

    /**
     * A hit that lands once on each of {@code victims}, those its zone held as it landed: each is struck now, and one
     * whose hit was swallowed (immunity frames, a cancelled hit) is tried again on each of the next {@code retries}
     * ticks, while it is still an enemy here. Nobody else: one who steps into the zone after the hit is not hit (the
     * blast is over). {@code landed}, if any, runs once for each victim the hit landed on. The retries come through
     * later(), so a cut attack tries no more. A blow ({@link #strike}).
     */
    private void strikeOnce(List<LivingEntity> victims, float damage, int retries, java.util.function.Consumer<LivingEntity> landed) {
        strikeOnce(victims, damage, retries, landed, false);
    }

    /** {@link #strikeOnce}, a hazard when {@code hazard} ({@link #strikeHazard}: past shields, no knockback). */
    private void strikeOnce(List<LivingEntity> victims, float damage, int retries, java.util.function.Consumer<LivingEntity> landed,
                            boolean hazard) {
        Set<LivingEntity> left = new LinkedHashSet<>(victims);
        for (int k = 0; k <= retries; k++) {
            Runnable hit = () -> {
                for (var it = left.iterator(); it.hasNext(); ) {
                    LivingEntity e = it.next();
                    if (!isEnemy(e) || e.level() != level()) {
                        it.remove();
                    } else if (strike(e, damage, hazard)) {
                        it.remove();
                        if (landed != null) landed.accept(e);
                    }
                }
            };
            if (k == 0) hit.run();
            else later(k, hit);
        }
    }

    /**
     * Throws {@code e} away from {@code from}, flat {@code speed} and at least {@code lift} up: set, not added (the
     * hit's own knockback gives way to it), and through {@link SafePush#of}: a throw that would come down with nothing
     * under it is shortened until it lands on ground, else it only lifts. Never into the void.
     */
    private void throwFrom(LivingEntity e, Vec3 from, double speed, double lift) {
        Vec3 away = new Vec3(e.getX() - from.x, 0, e.getZ() - from.z);
        away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
        e.setDeltaMovement(SafePush.of(e, new Vec3(away.x * speed, Math.max(e.getDeltaMovement().y, lift), away.z * speed)));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    // ------------------------------------------------------------------ corona_ring

    /**
     * The ring: it starts at the impact under the herald and races out {@link #CORONA_SPEED} blocks a tick to
     * {@link #CORONA_RADIUS}. Each tick its band is shown where it is (a moving zone) and hits whoever it crosses on the
     * ground (jumping clears it: no higher than {@link #CORONA_JUMP} above the band), once each; a swallowed hit is tried
     * again while the band still crosses its victim. The steps come through later(), so a cut ring stops.
     */
    private void corona(Vec3 c) {
        Set<UUID> struck = new HashSet<>();
        Spec ringFx = coronaRing != null ? coronaRing : coronaSpec(c);
        playSound(SoundEvents.FIRECHARGE_USE, 3f, 0.6f);
        for (int k = 0; k <= CORONA_TICKS; k++) {
            int step = k;
            Runnable ring = () -> {
                Telegraph band = coronaBand(ringFx, step);
                telegraph(band.moving(), stageColor(), 2);
                if (step % 4 == 0) {
                    double r = Fx2Hits.poolRadius(ringFx, step + 1);
                    Fx.ring(sl(), ParticleTypes.FLAME, c.add(0, 0.2, 0), r, 4 + (int) r, 0.05); // flames on the ring (an accent)
                }
                for (LivingEntity e : enemiesIn(band)) {
                    if (e.getY() - c.y > CORONA_JUMP || struck.contains(e.getUUID())) continue;
                    if (strikeHazard(e, CORONA_DAMAGE)) struck.add(e.getUUID());
                }
            };
            if (step == 0) ring.run();
            else later(step, ring);
        }
    }

    /**
     * The corona's ring of sunlight: a ring pool on the ground at {@code c} spreading at constant speed
     * ({@code Fx2.SPREAD}), {@link #CORONA_SPEED} blocks a tick over {@link #CORONA_FX_TICKS}, its band
     * {@code 2 CORONA_BAND} wide. Step k of the corona is it k + 1 ticks in ({@link #coronaBand}).
     */
    public static Spec coronaSpec(Vec3 c) {
        double r = CORONA_SPEED * CORONA_FX_TICKS;
        return Fx2.pool(c, r, CORONA_FX_TICKS).inner(r - 2 * CORONA_BAND).height(0.25).material(Fx2.Material.LIGHT).color(SUN)
                .with(Fx2.SPREAD);
    }

    /**
     * What the corona's step {@code k} strikes and shows as its moving zone: the band of its ring drawn now, k + 1 ticks
     * into it ({@code Fx2Hits.poolInner} to {@code poolRadius}). A GameTest hook too.
     */
    public static Telegraph coronaBand(Spec ring, int k) {
        return Telegraph.ring(ring.from(), Fx2Hits.poolInner(ring, k + 1), Fx2Hits.poolRadius(ring, k + 1));
    }

    /** The running attack's effects still running: a GameTest hook. */
    public List<Fx2.Handle> runFx() {
        return attackFx();
    }

    /** Rays of sunlight from {@code o} to each of {@code ends}, for a moment ({@code ticks}): a slash, a burst, a dawn. */
    private void sunRays(Vec3 o, List<Vec3> ends, double width, int ticks, int color) {
        for (Vec3 end : ends) fx(Fx2.beam(o, end, width, ticks).inner(width / 3).color(color));
    }

    /**
     * Rays radiating from its halo ({@link #HALO_AT}) in the halo's plane (it faces the way the herald faces), {@code n}
     * of them, each {@code length} long: its sun flaring.
     */
    private void haloRays(int n, double length, double width, int ticks) {
        Vec3 h = modelPoint(HALO_AT);
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw)), up = new Vec3(0, 1, 0);
        List<Vec3> ends = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2 * k / n + Math.PI / n;
            ends.add(h.add(right.scale(Math.cos(a) * length)).add(up.scale(Math.sin(a) * length)));
        }
        sunRays(h, ends, width, ticks, SUN_HOT);
    }

    // ------------------------------------------------------------------ dawn_blade

    /** A sweep's wedge from under it toward {@code at}. */
    private Telegraph dawnSweep(Vec3 at) {
        Vec3 d = new Vec3(at.x - getX(), 0, at.z - getZ());
        Vec3 dir = d.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : d.normalize();
        return Telegraph.cone(base(position()), dir, DAWN_HALF, DAWN_REACH);
    }

    /**
     * Sweep {@code k}: everyone in its wedge as it lands is struck once (a swallowed hit tried again on the next
     * {@link #DAWN_RETRY} ticks: {@link #strikeOnce}); then the next sweep's wedge, aimed where its target is now, fills
     * for {@link #DAWN_GAP} ticks. Nested later() calls: a cut blade sweeps no more.
     */
    private void sweep(int k) {
        Telegraph zone = dawnZone;
        float damage = DAWN_DAMAGE[k];
        Vec3 c = position();
        Vec3 dir = new Vec3(dawnAim.x - c.x, 0, dawnAim.z - c.z).normalize();
        Vec3 tip = c.add(dir.scale(2.5)).add(0, 1.2, 0);
        // the sweep, drawn the instant it lands: a fan of sunlight over its whole wedge (the staff's sun leads it)
        Vec3 o = c.add(0, getBbHeight() * 0.45, 0), g = zone.origin();
        List<Vec3> ends = new ArrayList<>();
        for (int n = 0; n < 9; n++) {
            double a = Math.toRadians(-DAWN_HALF * 0.92 + 1.84 * DAWN_HALF * n / 8);
            ends.add(g.add(dir.yRot((float) a).scale(DAWN_REACH * 0.95)).add(0, 0.25, 0));
        }
        sunRays(o, ends, 0.22, 6, SUN);
        sl().sendParticles(ParticleTypes.FLAME, tip.x, tip.y, tip.z, 8, 1.6, 0.3, 1.6, 0.05);
        sl().sendParticles(ParticleTypes.SWEEP_ATTACK, tip.x, tip.y, tip.z, 2, 1.0, 0.2, 1.0, 0);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2f, k == DAWN_SWEEPS - 1 ? 0.5f : 0.8f);
        strikeOnce(enemiesIn(zone), damage, DAWN_RETRY, null);
        if (k + 1 >= DAWN_SWEEPS) return;
        LivingEntity t = getTarget();
        if (t != null && t.isAlive()) dawnAim = t.position();
        dawnZone = dawnSweep(dawnAim);
        telegraph(dawnZone, stageColor(), DAWN_GAP);
        later(DAWN_GAP, () -> sweep(k + 1));
    }

    // ------------------------------------------------------------------ skyward_spears

    /** Sunspears fly up at the target and pull it down when they arrive, if it is still in reach and sight. */
    private void skySpears(LivingEntity t) {
        Vec3 from = front(0.6, 0.85);
        Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0);
        // three spears of sunlight flung up at it: beams whose heads (the spears) reach it as they strike, light trailing
        List<Fx2.Handle> spears = new ArrayList<>();
        for (int k = 0; k < 3; k++) {
            Vec3 jitter = new Vec3(random.nextGaussian() * 0.5, random.nextGaussian() * 0.3, random.nextGaussian() * 0.5);
            spears.add(attackFx(Fx2.beam(from.add(jitter.scale(0.4)), to.add(jitter), 0.3, 6 * SKY_FLIGHT).inner(0.1).color(SUN)));
        }
        later(SKY_FLIGHT + 3, () -> spears.forEach(Fx2.Handle::stop));
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.8f);
        later(SKY_FLIGHT, () -> {
            if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > SKY_RANGE || !hasLineOfSight(t)) return;
            strike(t, SKY_DAMAGE);
            BossAi.groundTarget(this, t);
            fx(StarFx.bubble(t.position().add(0, 0.9, 0), 0.9, 8, SUN_HOT)); // a flash of light on it
            sl().sendParticles(ParticleTypes.FLAME, t.getX(), t.getY() + 1, t.getZ(), 8, 0.4, 0.6, 0.4, 0.05);
            playSound(SoundEvents.FIRECHARGE_USE, 1.5f, 1.2f);
        });
    }

    // ------------------------------------------------------------------ eclipse

    /**
     * One round of the eclipse's strikes: a circle under each player it aims at ({@link #aimTargets}), filling for
     * {@link #ECLIPSE_FALL} ticks, then a pillar of sunlight there that strikes everyone in the column over the circle
     * ({@link #ECLIPSE_HEIGHT}: a player up a ladder over it too). The strike comes through later(), so a cut eclipse
     * strikes no more.
     */
    private void eclipseMarks() {
        for (LivingEntity e : aimTargets(eclipseTarget, ECLIPSE_REACH)) {
            Vec3 at = groundUnder(e.getX(), e.getZ(), e.getY(), 16);
            if (at == null) continue; // over the void: nothing to strike
            Telegraph zone = Telegraph.circle(at, ECLIPSE_RADIUS);
            telegraph(zone, stageColor(), ECLIPSE_FALL);
            Spec pillar = eclipsePillar(at);
            attackFx(Fx2.beam(at.add(0, ECLIPSE_HEIGHT, 0), at, 0.16, ECLIPSE_FALL).inner(0.05).color(SUN_HOT).with(Fx2.PULSE)); // its aim
            later(ECLIPSE_FALL - PILLAR_LEAD, () -> attackFx(pillar));
            later(ECLIPSE_FALL, () -> {
                // where the pillar of sunlight strikes: its whole circle lights up (what it strikes), embers fly
                fx(eclipseImpact(at));
                fx(eclipseRim(at));
                fx(Fx2.debris(at.add(0, 0.3, 0), at, ECLIPSE_RADIUS + 0.6, Fx2.Piece.LAVA_BOMB, 24).count(5).height(1.4).inner(0.16));
                sl().sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.5, at.z, 6, 0.6, 1.2, 0.6, 0.02);
                for (LivingEntity hit : enemiesInColumn(zone, ECLIPSE_HEIGHT)) strikeHazard(hit, ECLIPSE_DAMAGE);
                playSound(SoundEvents.FIRECHARGE_USE, 1.2f, 0.7f);
            });
        }
    }

    /**
     * The eclipse's sky: its sun eclipsed high over it (a dark disc of void in a shell of light, whose glowing rim is the
     * corona) and the arena darkening (void motes over it: a capped dark fog round whoever stands in it), for the whole
     * eclipse ({@code ticks}).
     */
    private void eclipseSky(int ticks) {
        Vec3 sky = position().add(0, ECLIPSE_SUN_UP, 0);
        attackFx(StarFx.bubble(sky, ECLIPSE_CORONA, ticks, SUN_HOT));
        attackFx(Fx2.dome(sky.subtract(0, ECLIPSE_MOON_R, 0), ECLIPSE_MOON_R, ticks).height(ECLIPSE_MOON_R).with(Fx2.SPHERE)
                .material(Fx2.Material.VOID).color(ECLIPSE_MOON));
        attackFx(Fx2.motes(base(position()).subtract(0, 2, 0), ECLIPSE_DARK_R, ECLIPSE_DARK_H, ticks).density(1.0));
    }

    /**
     * The eclipse's sizes: its corona (a bubble of light, a rim of light round its moon), its moon, and the darkening (void
     * motes over the whole arena, round whoever stands in it: their void-dark fog and tint closes in on a player inside,
     * by day too).
     */
    public static final double ECLIPSE_CORONA = 5.4, ECLIPSE_MOON_R = 4.0, ECLIPSE_DARK_R = 30, ECLIPSE_DARK_H = 20;

    /** How high over it the eclipsed sun stands (blocks), and its moon's tint (the void material darkened to near black). */
    public static final double ECLIPSE_SUN_UP = 22;
    public static final int ECLIPSE_MOON = 0x2A2234;

    /** An eclipse strike's pillar of sunlight: from {@link #ECLIPSE_HEIGHT} up straight down onto {@code at}, pulsing. */
    public static Spec eclipsePillar(Vec3 at) {
        // its end (the beam's flare) sunk into the ground: at night the flare flattened the pool of light round its foot
        return Fx2.beam(at.add(0, ECLIPSE_HEIGHT - PILLAR_SINK, 0), at.add(0, -PILLAR_SINK, 0), PILLAR_WIDTH, PILLAR_TICKS)
                .inner(PILLAR_CORE).color(SUN).with(Fx2.PULSE);
    }

    /** How far an eclipse pillar's end lies under its circle's ground (blocks): the ground hides half its flare. */
    public static final double PILLAR_SINK = 0.7;

    /**
     * The bright rim of an eclipse strike's pool of light: a ring of white-hot light round the circle's edge (on its ring
     * grid: its band's cost), so its circle reads round the pillar's glow at night.
     */
    public static Spec eclipseRim(Vec3 at) {
        return Fx2.pool(at.add(0, 0.03, 0), ECLIPSE_RADIUS, 16).inner(ECLIPSE_RADIUS - 0.55).height(0.1)
                .material(Fx2.Material.LIGHT).color(SUN_HOT).with(Fx2.RING);
    }

    /** Where an eclipse strike lands: a pool of light exactly its circle's size (what it strikes), a moment long. */
    public static Spec eclipseImpact(Vec3 at) {
        return Fx2.pool(at, ECLIPSE_RADIUS, 14).height(0.2).material(Fx2.Material.LIGHT).color(SUN_HOT);
    }

    // ------------------------------------------------------------------ sunspear_volley

    /**
     * The volley's five lines, fanned {@link #SPEAR_SPREAD} degrees apart round {@code dir}, from the outer left to the
     * outer right, each as long as nothing stands in its way; each fills until its spear lands ({@link #SPEAR_GAP} ticks
     * after the one before, the first on the impact), and each spear leaves its hand {@link #SPEAR_FLIGHT} ticks before.
     */
    private void planSpears(Vec3 dir, int impact) {
        aimDir = dir;
        List<Telegraph> lines = new ArrayList<>();
        for (int j = 0; j < SPEARS; j++) {
            double deg = (j - (SPEARS - 1) / 2.0) * SPEAR_SPREAD;
            Vec3 d = dir.yRot((float) Math.toRadians(deg));
            Vec3 from = base(position().add(d.scale(SPEAR_FROM)));
            Telegraph line = Telegraph.line(from, from.add(d.scale(Math.max(1, reachAlong(d, SPEAR_LENGTH + SPEAR_FROM) - SPEAR_FROM))), SPEAR_HALF);
            lines.add(line);
            int toHit = 1 + impact + j * SPEAR_GAP; // onStart runs a tick before onTick(0)
            telegraph(line, stageColor(), toHit);
            Vec3 end = line.origin().add(d.scale(line.length())).add(0, 0.4, 0);
            // a spear of sunlight: a beam whose head (the spear) reaches the line's end as it lands, its light trailing
            Fx2.Handle[] spear = {Fx2.Handle.NONE};
            later(toHit - SPEAR_FLIGHT, () -> spear[0] = attackFx(Fx2.beam(front(0.6, 0.8), end, 0.32, 6 * SPEAR_FLIGHT).inner(0.1).color(SUN)));
            later(toHit + 3, () -> spear[0].stop());
        }
        spearLines = lines;
    }

    /**
     * The spears land, one every {@link #SPEAR_GAP} ticks from the impact: each strikes everyone in its line as it
     * lands, every victim once for the whole volley (a swallowed hit tried again on the next {@link #SPEAR_RETRY} ticks,
     * {@link #strikeOnce}, or by a later spear whose line holds it).
     */
    private void volley() {
        List<Telegraph> lines = spearLines;
        Set<UUID> struck = new HashSet<>();
        for (int j = 0; j < lines.size(); j++) {
            Telegraph line = lines.get(j);
            Runnable land = () -> {
                Vec3 end = line.origin().add(Vec3.directionFromRotation(0, line.yaw()).scale(line.length()));
                fx(Fx2.pool(end, 1.3, 12).material(Fx2.Material.LIGHT).color(SUN)); // it lands: a flash, sparks of sunlight
                fx(Fx2.debris(end.add(0, 0.3, 0), end, 1.4, Fx2.Piece.STAR, 20).count(4).height(1.0));
                sl().sendParticles(ParticleTypes.FLAME, end.x, end.y + 0.3, end.z, 4, 0.3, 0.3, 0.3, 0.05);
                playSound(SoundEvents.TRIDENT_HIT, 1.2f, 0.8f);
                List<LivingEntity> victims = enemiesIn(line);
                victims.removeIf(e -> struck.contains(e.getUUID()));
                strikeOnce(victims, SPEAR_DAMAGE, SPEAR_RETRY, e -> struck.add(e.getUUID()));
            };
            if (j == 0) land.run();
            else later(j * SPEAR_GAP, land);
        }
    }

    // ------------------------------------------------------------------ solar_wind

    /**
     * The solar wind: everyone in its circle is thrown straight away from it, about 8 blocks over ground
     * ({@link #WIND_SPEED} flat and {@link #WIND_LIFT} up: the first tick's ground friction and the air's drag after it),
     * shortened where it would come down with nothing under it ({@link SafePush#of}). No damage: it is a gap breaker.
     */
    private void solarWind(Telegraph zone) {
        Vec3 c = position();
        for (LivingEntity e : enemiesIn(zone)) throwFrom(e, c, WIND_SPEED, WIND_LIFT);
        // a low front of wind and sunlight rolling out over its circle (a spreading shell, a ring under it)
        Vec3 g = zone.origin();
        fx(Fx2.dome(g, WIND_RADIUS, 7).height(2.6).material(Fx2.Material.LIGHT).color(SUN_HOT).with(Fx2.SPREAD));
        fx(Fx2.pool(g, WIND_RADIUS, 7).inner(WIND_RADIUS - 2).material(Fx2.Material.LIGHT).color(SUN).with(Fx2.SPREAD));
        playSound(SoundEvents.WIND_CHARGE_BURST.value(), 2.5f, 0.6f);
    }

    // ------------------------------------------------------------------ supernova

    /**
     * The supernova (an ultimate hit): everyone within its reach of its core and inside its circle seen from above, whom
     * its core sees (no block between the core and their eyes), burns, once each (a swallowed hit tried again on the next
     * active ticks: {@link #strikeOnce}). Its circle is the warning on the ground; the burst reaches up too, so a player
     * on a pillar, on a tower of blocks or flying burns unless a block stands between: cover saves, height does not.
     */
    private void supernova(Telegraph zone, int ticks) {
        Vec3 core = position().add(0, getBbHeight() / 2, 0);
        Vec3 o = zone.origin();
        // a shell of white-gold light races out from its core over its whole reach, heat and embers after it; a ray of
        // its light reaches each whom it burns (in the open) and stops on the cover of each whom it spares
        fx(novaShell(o));
        fx(novaFront(o));
        fx(Fx2.pool(o, 9, 20).material(Fx2.Material.LIGHT).color(SUN_HOT));
        fx(Fx2.embers(o, 18, 10, 80).density(1.0));
        sl().sendParticles(ParticleTypes.FLAME, core.x, core.y, core.z, 40, 6, 3, 6, 0.3);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 4f, 0.4f);
        List<LivingEntity> burnt = new ArrayList<>();
        for (LivingEntity e : novaReach(core, o)) {
            HitResult cover = coverBetween(core, e);
            boolean open = cover.getType() == HitResult.Type.MISS;
            if (open) burnt.add(e);
            fx(Fx2.beam(core, open ? e.getEyePosition() : cover.getLocation(), 0.45, 14).inner(0.15).color(SUN_HOT));
        }
        strikeOnce(burnt, NOVA_DAMAGE, ticks - 1, null, true); // a hazard: it burns from wherever one stands in the open
    }

    /** Whom the supernova reaches: within its reach of its core and inside its circle round {@code o}, seen from above. */
    private List<LivingEntity> novaReach(Vec3 core, Vec3 o) {
        List<LivingEntity> out = enemiesIn(core, NOVA_REACH);
        out.removeIf(e -> Math.hypot(e.getX() - o.x, e.getZ() - o.z) > NOVA_REACH);
        return out;
    }

    /**
     * What stands between the supernova's core and a creature's eyes: a miss when nothing does (it burns), else where the
     * cover is (it is spared). The rule, the rays of the burst and the tell all read this.
     */
    public HitResult coverBetween(Vec3 core, LivingEntity e) {
        return level().clip(new ClipContext(core, e.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
    }

    /**
     * The supernova's cover tell (its charge's last {@link #NOVA_TELL} ticks, every {@link #NOVA_TELL_EVERY}): a thin aim
     * of its light from its core to the eyes of each player it would burn now (and its target, whatever it is), none to one
     * in cover, so who is exposed reads before the burst.
     */
    private void novaTell() {
        Vec3 core = position().add(0, getBbHeight() / 2, 0);
        for (LivingEntity e : novaReach(core, base(position()))) {
            if ((e instanceof Player || e == getTarget()) && coverBetween(core, e).getType() == HitResult.Type.MISS) {
                attackFx(Fx2.beam(core, e.getEyePosition(), 0.14, NOVA_TELL_EVERY + 1).inner(0.05).color(SUN_HOT).with(Fx2.PULSE));
            }
        }
    }

    /**
     * The supernova's shell: a low dome of white-hot light drawn as a rim of light ({@code Fx2.RIM}: clear over the arena,
     * bright where it is seen edge-on), spreading at constant speed out to its reach ({@link #NOVA_SHELL_HEIGHT} high).
     */
    public static Spec novaShell(Vec3 ground) {
        return Fx2.dome(ground, NOVA_REACH, NOVA_SHELL_TICKS).height(NOVA_SHELL_HEIGHT).with(Fx2.SPREAD).with(Fx2.RIM)
                .material(Fx2.Material.LIGHT).color(SUN_HOT);
    }

    /** The bright ring at the shell's foot, its leading edge: a ring pool spreading with it ({@code Fx2.SPREAD}). */
    public static Spec novaFront(Vec3 ground) {
        return Fx2.pool(ground, NOVA_REACH, NOVA_SHELL_TICKS).inner(NOVA_REACH - 2.5).height(0.3).material(Fx2.Material.LIGHT)
                .color(SUN_HOT).with(Fx2.SPREAD);
    }

    /** How high the supernova's shell stands over its middle (blocks). */
    public static final double NOVA_SHELL_HEIGHT = 7;

    /**
     * The supernova's charge: a sphere of white-hot light swelling round its core for the whole charge (a rim of light),
     * popping as it bursts, embers and heat rising round it.
     */
    private void novaCharge(int ticks) {
        Vec3 core = position().add(0, getBbHeight() / 2, 0);
        attackFx(StarFx.bubble(core, 2.4, ticks + 1, SUN_HOT));
        attackFx(Fx2.embers(base(position()), 7, 7, ticks).density(1.6));
    }

    // ------------------------------------------------------------------ heliacal_rise

    /** Where it hovers: {@link #RISE_HEIGHT} over where it stands, or as high as the room over it allows. */
    private Vec3 riseTop() {
        Vec3 from = position().add(0, getBbHeight(), 0);
        HitResult hit = level().clip(new ClipContext(from, from.add(0, RISE_HEIGHT, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double up = hit.getType() == HitResult.Type.BLOCK ? Math.max(0, hit.getLocation().y - from.y - 0.5) : RISE_HEIGHT;
        return position().add(0, up, 0);
    }

    /**
     * One tick of the rise ({@code i}: the attack tick): it crouches, rises to its hover over {@link #RISE_WINDUP} -
     * {@link #RISE_CROUCH} ticks, hovers facing its target while its rain falls, and comes down to its landing over
     * {@link #LAND_FALL} ticks once the landing's circle shows. Gravity is off while it runs.
     */
    private void riseTick(int i) {
        BossAttack a = currentAttack();
        int impact = a.impactTick();
        LivingEntity t = riseTarget != null && isEnemy(riseTarget) ? riseTarget : getTarget();
        if (i == RISE_CROUCH) {
            // it lifts off: the ground under it flashes, a column of embers rises with it and stays under it while it hovers
            Vec3 g = base(position());
            fx(Fx2.pool(g, 2.4, 24).material(Fx2.Material.LIGHT).color(SUN));
            attackFx(Fx2.embers(g, 2.2, RISE_HEIGHT + 3, impact - RISE_CROUCH + LAND_AT).density(1.6));
        }
        if (i < RISE_CROUCH) {
            setDeltaMovement(Vec3.ZERO);
        } else if (i < impact) {
            moveToward(riseTop, impact - i);
            if (i % 4 == 0) sl().sendParticles(ParticleTypes.FLAME, getX(), getY() - 0.2, getZ(), 4, 0.5, 0.1, 0.5, 0.05);
        } else if (landSpot == null) {
            setDeltaMovement(Vec3.ZERO);
            resetFallDistance();
        } else {
            moveToward(landSpot, Math.max(1, impact + LAND_AT - i));
        }
        if (landSpot != null && Math.hypot(landSpot.x - getX(), landSpot.z - getZ()) > 0.5) holdFacing(landSpot);
        else if (t != null) holdFacing(t.position());
    }

    /**
     * One wave of the rain: a glob aimed at each player it aims at (where it will be in {@link #RAIN_LEAD} ticks, at
     * most {@link #RAIN_JITTER} off; under its feet where that point has no ground it could reach, as in a wall beside
     * it: {@link #rainSpot}) and
     * {@link #RAIN_STRAYS} more round where it rose from. Each glob's circle fills while it falls; it strikes everyone in
     * the circle and leaves a small patch of sun fire there.
     */
    private void rainWave() {
        Set<LivingEntity> targets = aimTargets(riseTarget, ECLIPSE_REACH + 8);
        for (LivingEntity e : targets) {
            Vec3 lead = rainLead(e);
            double x = lead.x + Mth.clamp(random.nextGaussian() * 0.5, -RAIN_JITTER, RAIN_JITTER);
            double z = lead.z + Mth.clamp(random.nextGaussian() * 0.5, -RAIN_JITTER, RAIN_JITTER);
            Vec3 at = rainSpot(e, new Vec3(x, e.getY(), z));
            if (at != null) glob(at);
        }
        Vec3 base = Vec3.atBottomCenterOf(home());
        for (int k = 0; k < RAIN_STRAYS; k++) {
            double a = random.nextDouble() * Math.PI * 2, r = 3 + random.nextDouble() * (RAIN_SPREAD - 3);
            Vec3 at = groundUnder(getX() + Math.cos(a) * r, getZ() + Math.sin(a) * r, base.y, 8);
            if (at != null) glob(at);
        }
        playSound(SoundEvents.BLAZE_SHOOT, 2f, 0.7f);
    }

    /**
     * Where {@code e} will be in {@link #RAIN_LEAD} ticks, going by how it moves now. A player's walking never shows in
     * its delta movement on the server (the server only sets that from pushes, and a test player keeps its last
     * knockback in it forever), so a player's is its last move as its client sent it (getKnownMovement:
     * zero for a mock player, which sends none); anything else's is its delta movement. Level: the lead is horizontal.
     * A GameTest hook.
     */
    public Vec3 rainLead(LivingEntity e) {
        return e.position().add(e.getKnownMovement().multiply(RAIN_LEAD, 0, RAIN_LEAD));
    }

    /**
     * Where a glob aimed at {@code aim} for {@code e} comes down: the ground under the aim point; under {@code e}'s feet
     * instead where that point is inside a wall, a pillar or a door's side, or on ground higher than {@code e} could step
     * up to (the top of an open trapdoor's side, a block beside it: the jitter put it there, not {@code e}'s path); null
     * where neither has ground within 16 blocks. A GameTest hook (the rain aims its lead plus a random jitter).
     */
    public Vec3 rainSpot(LivingEntity e, Vec3 aim) {
        Vec3 at = groundUnder(aim.x, aim.z, e.getY(), 16);
        if (at != null && at.y <= e.getY() + e.maxUpStep() + 1e-6) return at;
        return groundUnder(e.getX(), e.getZ(), e.getY(), 16);
    }

    /** One glob of fire falling onto {@code at}: its circle, then the strike and a small patch of sun fire. */
    private void glob(Vec3 at) {
        Telegraph zone = Telegraph.circle(at, RAIN_RADIUS);
        telegraph(zone, stageColor(), RAIN_FALL);
        // a ball of fire flung down from where it hovers: a streak whose head (the glob) lands with the hit
        Fx2.Handle[] streak = {Fx2.Handle.NONE};
        later(RAIN_FALL - STREAK, () -> streak[0] = attackFx(Fx2.beam(position().add(0, getBbHeight() * 0.6, 0), at, 0.5, STREAK_LIFE)
                .inner(0.2).color(SUN_DEEP)));
        later(RAIN_FALL + 3, () -> streak[0].stop());
        later(RAIN_FALL, () -> {
            // its splash: molten drops, a flash on the ground
            // (no flash, no sheet over its little patch: a glob is two effects, so five waves on five players stay within
            // the clients' cap of effects a boss; its sun fire glows by itself)
            fx(Fx2.debris(at.add(0, 0.3, 0), at, RAIN_RADIUS + 0.4, Fx2.Piece.LAVA_BOMB, 26).count(6).height(1.2).inner(0.18));
            sl().sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.3, at.z, 6, 0.7, 0.3, 0.7, 0.08);
            for (LivingEntity e : enemiesIn(zone)) strikeHazard(e, RAIN_DAMAGE);
            ignitePatch(at, RAIN_FIRE_RADIUS, rainFireTicks(), false, false);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.6f, 1.5f);
        });
    }

    /**
     * The landing begins (as the last glob lands): where it comes down ({@link #landingSpot}), or straight down where it
     * hovers if a block stands in the way of its glide there ({@link #glideClear}: a pillar, a wall, a roof, which would
     * stop it on or against them, away from its circle), its circle filling for {@link #LAND_FALL} ticks while it
     * descends, then the landing itself.
     */
    private void landStart() {
        LivingEntity t = riseTarget != null && isEnemy(riseTarget) ? riseTarget : getTarget();
        Vec3 spot = landingSpot(t);
        if (!glideClear(spot)) {
            Vec3 down = groundUnder(getX(), getZ(), getY(), 24);
            if (down != null) spot = down;
        }
        landSpot = spot;
        landZone = Telegraph.circle(landSpot, LAND_RADIUS);
        telegraph(landZone, stageColor(), LAND_FALL);
        playSound(SoundEvents.BEACON_DEACTIVATE, 2.5f, 0.7f);
        later(LAND_FALL, this::land);
    }

    /**
     * Where it comes down: {@link #LAND_SHORT} blocks short of its target on the ground (so it lands beside it, not on
     * it), if that lies within the home leash and has ground; else straight under its hover; else on home's ground. The
     * ground is looked for from the feet ({@link #groundUnder}).
     */
    private Vec3 landingSpot(LivingEntity t) {
        Vec3 here = new Vec3(getX(), riseTop != null ? riseTop.y : getY(), getZ());
        List<Vec3> tries = new ArrayList<>();
        if (t != null && t.isAlive()) {
            Vec3 d = new Vec3(getX() - t.getX(), 0, getZ() - t.getZ());
            Vec3 off = d.lengthSqr() < 1e-4 ? Vec3.ZERO : d.normalize().scale(LAND_SHORT);
            tries.add(new Vec3(t.getX() + off.x, t.getY(), t.getZ() + off.z));
        }
        tries.add(here);
        for (Vec3 p : tries) {
            if (!withinLeash(p)) continue;
            Vec3 g = groundUnder(p.x, p.z, p.y, 24);
            if (g != null) return g;
        }
        Vec3 h = Vec3.atBottomCenterOf(home());
        Vec3 g = groundUnder(h.x, h.z, h.y, 24);
        return g != null ? g : h;
    }

    /**
     * Whether its body can glide in a straight line from where it is to {@code to} without meeting a block: its bounding
     * box (a hair smaller, so the ground it lands on does not count) at every half block along the way, the end
     * included (no room for it there, under a low roof, is a block in the way too).
     */
    private boolean glideClear(Vec3 to) {
        Vec3 way = to.subtract(position());
        int steps = Math.max(1, Mth.ceil(way.length() / 0.5));
        AABB box = getBoundingBox().deflate(0.05);
        for (int k = 1; k <= steps; k++) {
            if (!level().noCollision(this, box.move(way.scale((double) k / steps)))) return false;
        }
        return true;
    }

    /**
     * It lands: on its spot (gravity back), everyone in the circle as it lands is struck and thrown out (never off the
     * island), once each (a swallowed hit tried again on the next {@link #LAND_RETRY} ticks: {@link #strikeOnce}).
     */
    private void land() {
        Telegraph zone = landZone;
        Vec3 c = landSpot;
        if (zone == null || c == null) return;
        moveToward(c, 1);
        setNoGravity(false);
        // it lands: a ring of sunlight bursting out over its circle, the ground flashing, rock and embers thrown up
        fx(Fx2.pool(c, LAND_RADIUS, 7).inner(LAND_RADIUS - 1.6).material(Fx2.Material.LIGHT).color(SUN_HOT).with(Fx2.SPREAD));
        fx(Fx2.pool(c, LAND_RADIUS, 16).material(Fx2.Material.LIGHT).color(SUN));
        fx(Fx2.debris(c.add(0, 0.4, 0), c, LAND_RADIUS + 0.5, Fx2.Piece.ROCK, 30).count(12).height(2.2));
        fx(Fx2.embers(c, 3, 4, 40).density(1.4));
        sl().sendParticles(ParticleTypes.FLAME, c.x, c.y + 0.3, c.z, 16, 2.2, 0.3, 2.2, 0.15);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.7f);
        strikeOnce(enemiesIn(zone), LAND_DAMAGE, LAND_RETRY, e -> throwFrom(e, c, LAND_PUSH, LAND_LIFT));
    }

    /** Whether it is up in the air in its heliacal rise now (gravity off). A GameTest hook. */
    public boolean rising() {
        return currentAttack() != null && "heliacal_rise".equals(currentAttack().id) && isNoGravity();
    }

    // ------------------------------------------------------------------ sun fire

    /**
     * Sun fire over the cells of a patch (their middles within {@code radius} of {@code centre}) for {@code ticks}: timed
     * arena edits tagged {@link #SUN_FIRE}, in the air over sturdy ground (a full block's top, near the patch's level:
     * {@link #fireCell}), sparing the cells a creature stands in if asked. A cell burning already is skipped: it keeps its
     * own time (an edit of the state already there changes nothing, so it would keep the older expiry all the same and
     * only be counted twice). A patch none of whose cells could burn (arena edits refused) burns as a steady zone instead
     * ({@link FallbackPatch}). Its burn comes from {@link #passiveTick}.
     *
     * @return how many cells burn (0 for a fallback patch)
     */
    private int ignitePatch(Vec3 centre, double radius, int ticks, boolean spareStanding, boolean glow) {
        long until = level().getGameTime() + ticks;
        ArenaEdits.Group fire = arena().group(SUN_FIRE, until);
        int lit = 0, tried = 0;
        int r = Mth.ceil(radius);
        for (int x = Mth.floor(centre.x) - r; x <= Mth.floor(centre.x) + r; x++) {
            for (int z = Mth.floor(centre.z) - r; z <= Mth.floor(centre.z) + r; z++) {
                if (Math.hypot(x + 0.5 - centre.x, z + 0.5 - centre.z) > radius) continue;
                BlockPos cell = fireCell(x, z, centre.y);
                if (cell == null || level().getBlockState(cell).is(Stars.SUN_FIRE.get())) continue;
                if (spareStanding && !level().getEntitiesOfClass(LivingEntity.class, new AABB(cell).inflate(0.3), LivingEntity::isAlive).isEmpty()) continue;
                tried++;
                if (fire.set(cell, sunFire())) lit++;
            }
        }
        if (lit == 0 && tried > 0) {
            Telegraph area = Telegraph.circle(centre, radius).steady();
            fallbackPatches.add(new FallbackPatch(area, until, telegraph(area, stageColor(), ticks)));
        }
        if (glow && (lit > 0 || tried > 0)) fx(patchSpec(centre, radius, ticks)); // its sun fire's glow on the ground (late joiners get it)
        return lit;
    }

    /** A sun-fire patch's sheet: a glow of white-gold light over its cells for its whole time. */
    public static Spec patchSpec(Vec3 centre, double radius, int ticks) {
        return Fx2.pool(centre, radius + 0.4, ticks).height(0.2).material(Fx2.Material.LIGHT).color(SUN_DEEP);
    }

    /**
     * Heights a sun-fire cell may lie at from a patch's own level, the closest first: level, a step up, a step down. Not
     * two: the top of a pillar or a wall 2 high (or the bottom of a pit 2 deep) is no step.
     */
    private static final int[] CELL_STEPS = {0, 1, -1};

    /**
     * The cell sun fire may burn in over the column {@code x, z}, near the height {@code y} (a patch's ground): of the
     * cells at most a step above or below it ({@link #CELL_STEPS}), the one closest to it that {@link #burnable may burn}.
     * Looked for from the patch's own level outward, never from above: the roof over a player's low hut is no ground
     * for a patch on its floor (the cell on the floor is), and a pillar or a wall gives none (2 high or more: its top is
     * out of reach). Null where there is none (the void, a slab, a pit, a pillar, a wall).
     */
    private BlockPos fireCell(int x, int z, double y) {
        int level = Mth.floor(y + 1e-3);
        for (int dy : CELL_STEPS) {
            BlockPos cell = new BlockPos(x, level + dy, z);
            if (burnable(cell)) return cell;
        }
        return null;
    }

    /**
     * Whether sun fire may stand at {@code cell}: air (or a plant one may walk through: no fluid, no block entity, no
     * snow) over a full block's sturdy top.
     */
    private boolean burnable(BlockPos cell) {
        BlockState now = level().getBlockState(cell);
        if (!now.isAir() && !(now.canBeReplaced() && now.getFluidState().isEmpty() && !now.hasBlockEntity() && !now.is(Blocks.SNOW))) return false;
        BlockPos below = cell.below();
        BlockState ground = level().getBlockState(below);
        return ground.isFaceSturdy(level(), below, Direction.UP) && ground.getCollisionShape(level(), below).max(Direction.Axis.Y) <= 1 + 1e-6;
    }

    /**
     * Kindles {@code count} stage patches round home ({@link #patchSpots}), with the sun-fire hint the first time in a
     * stage. With {@code warn} ticks, their steady zones
     * show first (steady: they belong to no attack, so nothing cuts them short) and the fire comes after them; without,
     * they burn at once, sparing where anyone stands (the stage change, where nobody was warned).
     */
    private void kindle(int count, int warn) {
        List<Vec3> spots = patchSpots(count);
        if (spots.isEmpty()) return;
        // the heat over its arena: embers drifting up and a haze round whoever stands in it, until the next kindling
        heat.stop();
        heat = fx(heatSpec(Vec3.atBottomCenterOf(home())));
        if (sunFireHinted != phase()) {
            sunFireHinted = phase();
            hint("sun_fire"); // once a stage: the patches are no news after that
        }
        if (warn <= 0) {
            for (Vec3 s : spots) ignitePatch(s, PATCH_RADIUS, patchTicks(), true, true);
            return;
        }
        for (Vec3 s : spots) telegraph(Telegraph.circle(s, PATCH_RADIUS).steady(), stageColor(), warn + 2);
        playSound(SoundEvents.BLAZE_SHOOT, 2f, 0.5f);
        laterUnlessDead(warn, () -> {
            for (Vec3 s : spots) ignitePatch(s, PATCH_RADIUS, patchTicks(), false, true);
            playSound(SoundEvents.FIRECHARGE_USE, 2f, 0.6f);
        });
    }

    /** Ticks a stage sun-fire patch burns ({@link #PATCH_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int patchTicks() {
        return hazardTicks(PATCH_TICKS);
    }

    /** Ticks heliacal_rise's rain leaves its sun fire burning ({@link #RAIN_FIRE_TICKS}; x1.5 from tier IV on). */
    public int rainFireTicks() {
        return hazardTicks(RAIN_FIRE_TICKS);
    }

    /** The heat over its arena: a volume of embers over home's ground, out past its patches, until the next kindling. */
    public Spec heatSpec(Vec3 home) {
        double y = ZoneGround.groundY(level(), Mth.floor(home.x), Mth.floor(home.z), home.y + 1, 6);
        return Fx2.embers(new Vec3(home.x, Double.isNaN(y) ? home.y : y, home.z), PATCH_MAX + 3, 9, PATCH_EVERY + 60).density(0.7);
    }

    /** The heat over its arena now (NONE before stage 2): a GameTest hook. */
    public Fx2.Handle heat() {
        return heat;
    }

    /**
     * Up to {@code count} spots for stage patches: on the ground at home's level, {@link #PATCH_MIN} to
     * {@link #PATCH_MAX} blocks from home, {@link #PATCH_SPACING} apart and {@link #PATCH_CLEAR} from every enemy and the
     * herald, each on a block's middle, and over no cell burning already (its cells would keep the older patch's time
     * and go out with it, holes in the new one). Fewer if the arena has no room for them.
     */
    public List<Vec3> patchSpots(int count) {
        List<Vec3> out = new ArrayList<>();
        Vec3 h = Vec3.atBottomCenterOf(home());
        double level = ZoneGround.groundY(level(), home().getX(), home().getZ(), h.y + 1, 6);
        if (Double.isNaN(level)) level = h.y;
        List<LivingEntity> near = enemiesIn(h, PATCH_MAX + PATCH_CLEAR + 2);
        List<BlockPos> burning = arena().positions(SUN_FIRE);
        for (int k = 0; k < count * 40 && out.size() < count; k++) {
            double a = random.nextDouble() * Math.PI * 2, r = PATCH_MIN + random.nextDouble() * (PATCH_MAX - PATCH_MIN);
            int bx = Mth.floor(h.x + Math.cos(a) * r), bz = Mth.floor(h.z + Math.sin(a) * r);
            Vec3 c = new Vec3(bx + 0.5, level, bz + 0.5);
            BlockPos cell = fireCell(bx, bz, level);
            if (cell == null) continue;
            if (Math.hypot(c.x - getX(), c.z - getZ()) < PATCH_CLEAR + PATCH_RADIUS) continue;
            if (out.stream().anyMatch(o -> Math.hypot(o.x - c.x, o.z - c.z) < PATCH_SPACING)) continue;
            if (near.stream().anyMatch(e -> Math.hypot(e.getX() - c.x, e.getZ() - c.z) < PATCH_CLEAR)) continue;
            if (burning.stream().anyMatch(b -> Math.hypot(b.getX() + 0.5 - c.x, b.getZ() + 0.5 - c.z) <= PATCH_RADIUS)) continue;
            out.add(new Vec3(c.x, cell.getY(), c.z));
        }
        return out;
    }

    /**
     * Burns everyone standing in its sun fire (the cell their feet are in is one of its sun-fire edits) or in a fallback
     * patch's zone, wherever that lies: {@link #SUN_FIRE_DAMAGE} each, one burn a pulse however many cells they touch
     * ({@link #burn}).
     */
    private void burnStanding() {
        long now = level().getGameTime();
        fallbackPatches.removeIf(p -> p.until() <= now);
        List<BlockPos> fire = arena().positions(SUN_FIRE);
        if (fire.isEmpty() && fallbackPatches.isEmpty()) return;
        Set<LivingEntity> burning = new LinkedHashSet<>();
        if (!fire.isEmpty()) {
            Set<Long> cells = new HashSet<>();
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (BlockPos p : fire) {
                cells.add(p.asLong());
                x0 = Math.min(x0, p.getX());
                y0 = Math.min(y0, p.getY());
                z0 = Math.min(z0, p.getZ());
                x1 = Math.max(x1, p.getX());
                y1 = Math.max(y1, p.getY());
                z1 = Math.max(z1, p.getZ());
            }
            for (LivingEntity e : enemiesIn(new AABB(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1).inflate(1))) {
                if (cells.contains(BlockPos.containing(e.position()).asLong())) burning.add(e);
            }
        }
        for (FallbackPatch p : fallbackPatches) burning.addAll(enemiesIn(p.area()));
        for (LivingEntity e : burning) burn(e);
    }

    /**
     * One pulse of its sun fire on {@code e}: scaled boss damage ({@link #damageFactor()}) of its own type,
     * {@link SunFireDamage} (the herald's: no knockback, past shields, no fire damage), never to an ally. Not a blow:
     * {@link #strike} would knock the victim away from wherever the herald stands and a raised shield would block it.
     * Public for the B1 routing test.
     *
     * @return whether the burn landed
     */
    public boolean burn(LivingEntity e) {
        if (isAlly(e)) return false;
        return e.hurt(SunFireDamage.of(this), (float) (SUN_FIRE_DAMAGE * damageFactor()));
    }

    /** Where its stage patches stand as sun fire now (from the saved record). A GameTest hook. */
    public List<BlockPos> sunFireCells() {
        return arena().positions(SUN_FIRE);
    }

    /** The areas of its fallback patches burning now. A GameTest hook. */
    public List<Telegraph> fallbackPatches() {
        long now = level().getGameTime();
        return fallbackPatches.stream().filter(p -> p.until() > now).map(FallbackPatch::area).toList();
    }

    /** Game time of its next kindling of stage patches, or -1. A GameTest hook. */
    public long nextKindle() {
        return nextKindle;
    }

    /** Sets the game time of its next kindling (GameTest and screenshot hook: a kindling without waiting 30 s). */
    public void kindleAt(long gameTime) {
        nextKindle = gameTime;
    }

    /**
     * Sun fire over a patch of {@code radius} round {@code centre} for {@code ticks}, as its rain and its kindling make it
     * (a steady zone where arena edits are refused). GameTest and screenshot hook.
     *
     * @return how many cells burn (0 for a fallback patch)
     */
    public int ignite(Vec3 centre, double radius, int ticks) {
        return ignitePatch(centre, radius, ticks, false, true);
    }

    /** The ground its zones under a creature use ({@link #groundUnder}, 16 blocks deep), or null. A GameTest hook. */
    public Vec3 groundAt(double x, double z, double feetY) {
        return groundUnder(x, z, feetY, 16);
    }

    /** The solar flare's beam yaw now (degrees, as an entity's). A GameTest hook. */
    public float flareYaw() {
        return flareYaw;
    }

    /**
     * Outside scenes, also while staggered: its sun fire burns whoever stands in it every {@link #SUN_FIRE_EVERY} ticks.
     * Each staggered tick moves its next kindling on by a tick: the kindling is paused while it reels ({@link #auraTick})
     * and must not catch up on the first tick after, so one due in the stagger comes as long after its time as the
     * stagger lasted.
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        if (isStaggered() && nextKindle >= 0) nextKindle++;
        if (level().getGameTime() % SUN_FIRE_EVERY == 0) burnStanding();
    }

    /**
     * In stages 2 and 3 new patches kindle every {@link #PATCH_EVERY} ticks (the time saved, so a reload or an unload
     * keeps it) while it fights ({@link #fighting}); an idle herald's kindling waits for someone to come. A staggered
     * one's waits too (its own ambient attack: auraTick), its time moved on by the stagger's length ({@link #passiveTick}).
     */
    @Override
    protected void auraTick(LivingEntity target) {
        long now = level().getGameTime();
        if (phase() < 1) return;
        if (nextKindle < 0) nextKindle = now + PATCH_EVERY;
        else if (now >= nextKindle && fighting(target)) {
            nextKindle = now + PATCH_EVERY;
            kindle(STAGE_PATCHES[Math.min(phase(), STAGE_PATCHES.length - 1)], KINDLE_WARN);
        }
    }

    /** Whether it is in a fight: it has a target, or a player (an enemy: not creative) stands in its arena. */
    private boolean fighting(LivingEntity target) {
        if (target != null && isEnemy(target)) return true;
        Vec3 h = Vec3.atBottomCenterOf(home());
        for (LivingEntity e : enemiesIn(new AABB(h, h).inflate(ArenaEdits.RADIUS + 2, 24, ArenaEdits.RADIUS + 2))) {
            if (e instanceof Player) return true;
        }
        return false;
    }

    /**
     * A stage change, in its TRANSITION scene: no damage and no push (the scene's shockwave is the only one). A flare of
     * sunlight from its halo as the clip bursts open ({@link #phaseBurst}); once the shockwave's throw is over
     * ({@link #PATCH_DELAY}), the new stage's sun-fire patches kindle round home, sparing where anyone stands, and the next
     * kindling is due {@link #PATCH_EVERY} ticks later. They burn nobody until the scene is over ({@link #passiveTick} does
     * not run in it).
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        // laterUnlessDead: a stage change's own effect (the scene ends no attack it could belong to).
        laterUnlessDead(phaseBurst(), this::burst);
        int count = STAGE_PATCHES[Math.min(phase, STAGE_PATCHES.length - 1)];
        if (count <= 0) return;
        laterUnlessDead(Math.min(PATCH_DELAY, Math.max(1, sceneTicksLeft() - 2)), () -> {
            kindle(count, 0);
            playSound(SoundEvents.FIRECHARGE_USE, 2f, 0.5f);
        });
        nextKindle = level().getGameTime() + PATCH_EVERY;
    }

    // ------------------------------------------------------------------ animations: the intro, the stage change, the death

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

    /** Its halo's middle (model pixels, rest pose: behind its head). */
    public static final Vec3 HALO_AT = new Vec3(0, 55, 8);
    /** The foot of its staff (model pixels, rest pose: on the ground at its right side). */
    public static final Vec3 STAFF_FOOT = new Vec3(-11.5, 0, -0.2);

    /**
     * Ticks of the "intro" clip (sun_herald_anims.py reads them from the timings export): it kneels in an eclipse (its
     * moon over its sun), the moon slides off on {@link #INTRO_DAWN} (its halo flares: dawn), it rises and strikes its
     * staff on the ground on {@link #INTRO_PLANT}, standing by the veterans' 40 ticks; in the long intro it raises its
     * staff and proclaims, its halo blazing, from {@link #INTRO_PROCLAIM}.
     */
    public static final int INTRO_DAWN = 12, INTRO_PLANT = 30, INTRO_PROCLAIM = 70;

    /** Intro tick of the dawn: the clip's {@link #INTRO_DAWN}, shown {@link #clipLag()} ticks behind the scene. */
    public int introDawn() {
        return sceneTickOf(BossScene.INTRO, INTRO_DAWN);
    }

    /** Intro tick on which its staff strikes the ground. */
    public int introPlant() {
        return sceneTickOf(BossScene.INTRO, INTRO_PLANT);
    }

    /** Intro tick on which it proclaims (the long intro only). */
    public int introProclaim() {
        return sceneTickOf(BossScene.INTRO, INTRO_PROCLAIM);
    }

    /** How many dawns, staff strikes, proclamations and stage-change bursts it has shown (effects a test cannot see): GameTest hooks. */
    private int dawns, plants, proclaims, bursts, embers;

    public int dawns() {
        return dawns;
    }

    public int plants() {
        return plants;
    }

    public int proclaims() {
        return proclaims;
    }

    public int bursts() {
        return bursts;
    }

    public int embers() {
        return embers;
    }

    /**
     * The intro, in step with its clip ({@link #sceneTickOf}): sunlight from its halo as the moon slides off it
     * ({@link #introDawn}), a ring of fire round the foot of its staff as it strikes the ground ({@link #introPlant}),
     * both well before the veterans' 40-tick intro ends; in the long intro, a blaze from its halo as it proclaims. All
     * small and round it: nothing crosses the title card under it. laterUnlessDead: a herald killed mid-intro shows none
     * of them over its death (the proclamation's beacon would boom over its burning out); an effect past the intro's end
     * (the veterans') is not scheduled.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel)) return;
        laterUnlessDead(introDawn(), () -> {
            dawns++;
            haloRays(8, 3.0, 0.16, 12); // dawn: a burst of sunrays as the moon slides off its sun
            Vec3 h = modelPoint(HALO_AT);
            sl().sendParticles(ParticleTypes.FLAME, h.x, h.y, h.z, 4, 0.6, 0.6, 0.6, 0.04);
            playSound(SoundEvents.BEACON_POWER_SELECT, 2.5f, 1.4f);
        });
        laterUnlessDead(introPlant(), () -> {
            plants++;
            // its staff strikes the ground: a ring of sunlight running out over it, embers rising
            Vec3 f = modelPoint(STAFF_FOOT);
            fx(Fx2.pool(f, 3.2, 9).inner(1.8).material(Fx2.Material.LIGHT).color(SUN).with(Fx2.SPREAD));
            fx(Fx2.embers(f, 1.4, 2.5, 30).density(1.2));
            sl().sendParticles(ParticleTypes.SMALL_FLAME, f.x, f.y + 0.2, f.z, 4, 0.3, 0.1, 0.3, 0.02);
            playSound(SoundEvents.ANVIL_LAND, 0.8f, 0.6f);
            playSound(SoundEvents.FIRECHARGE_USE, 1.6f, 0.8f);
        });
        if (introProclaim() < ticks) {
            laterUnlessDead(introProclaim(), () -> {
                proclaims++;
                // it proclaims: its halo blazes, a flare of light round it, long rays
                Vec3 h = modelPoint(HALO_AT);
                haloRays(12, 4.6, 0.18, 14);
                sl().sendParticles(ParticleTypes.FLAME, h.x, h.y, h.z, 6, 0.9, 0.9, 0.9, 0.05);
                playSound(SoundEvents.BEACON_ACTIVATE, 3f, 1.2f);
            });
        }
    }

    /**
     * The herald's own burst as a stage change begins, in place of the framework's ground ring: a ring of sunlight racing
     * out over the ground under it ({@code Fx2.SPREAD}) as far as the shockwave pushes, low at its feet, so it never hides
     * the herald above the title card.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        fx(StarFx.stageRing(base(position()), SHOCKWAVE_RADIUS + getBbWidth() / 2, 1.8, Fx2.Material.LIGHT, SUN));
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.4f, 0.8f);
    }

    /** Tick of the "phase2"/"phase3" clips on which it bursts open, its halo flaring. */
    public static final int PHASE_BURST = 16;

    /** TRANSITION tick of the burst: the clip's {@link #PHASE_BURST} at the stage change's speed, behind by its lag. */
    public int phaseBurst() {
        return sceneTickOf(BossScene.TRANSITION, PHASE_BURST);
    }

    /** The stage change's flare: sunlight from its halo as it bursts open (small: the new stage's parts grow in there). */
    private void burst() {
        bursts++;
        // its sun bursts open: rays of sunlight round its halo, a flare of light swelling off the halo
        Vec3 h = modelPoint(HALO_AT);
        haloRays(12, 3.6, 0.16, 10); // thin rays round its halo, clear of its face
        sl().sendParticles(ParticleTypes.FLAME, h.x, h.y, h.z, 8, 1.0, 1.0, 1.0, 0.08);
        playSound(SoundEvents.BLAZE_SHOOT, 2.5f, 0.6f);
        playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.8f);
    }

    /**
     * Ticks of the "death" clip (sun_herald_anims.py reads them from the timings export): the blow, its knees striking the
     * ground (it sinks onto them, leaning on its staff), its moon sliding over its sun (the eclipse), and each part of it
     * burning out into embers (its halo, its arms with the staff, its head, its robe, its body: the anim script's
     * EMBER_PARTS), each gone {@link #DEATH_BURN} ticks after its beat (the export's "gone" beats, which the anim script
     * burns its parts away by).
     */
    public static final int DEATH_BLOW = 2, DEATH_KNEEL = 44, DEATH_ECLIPSE = 66, DEATH_BURN = 6;
    public static final List<Integer> DEATH_BURNOUT = List.of(92, 98, 102, 106, 110);
    /**
     * Where each part's middle is as it burns out (model pixels; the clip puts them there, points ember_0 to ember_4 of the
     * timings export, asserted by the anim script): kneeling, leaning on its staff.
     */
    public static final List<Vec3> DEATH_EMBERS = List.of(new Vec3(2.1, 42.4, 0.6), new Vec3(-10.4, 27.0, -20.9),
            new Vec3(0.8, 36.7, -9.7), new Vec3(0, 4.9, 0.3), new Vec3(0.5, 24.6, -1.8));

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body), each effect on the tick the
     * clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too: sparks from its chest as the blow lands;
     * a ring of ash round it as its knees strike the ground; its halo's light going out as the moon covers it; and as each
     * part burns out, embers drifting up from it, its body the last and largest. Nothing of it pushes.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // The beats' scene ticks, worked out once as the death begins (also for a herald loaded mid-death): the scene's
        // speed is fixed for the whole scene, so they never change.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 c = modelPoint(new Vec3(0, 38, -6));
            fx(StarFx.bubble(c, 0.8, 8, SUN_HOT)); // a flash on it
            sl.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 4, 0.3, 0.3, 0.3, 0.06);
            playSound(SoundEvents.BLAZE_HURT, 2f, 0.5f);
        }
        if (deathTime == beats.kneel()) {
            fx(Fx2.embers(position(), 2.0, 1.2, 30).inner(1.0).density(1.5)); // a ring of ash and embers kicked up round its knees
            playSound(SoundEvents.ANVIL_LAND, 0.6f, 0.5f);
        }
        if (deathTime == beats.eclipse()) {
            // its halo's light going out as the moon covers it: a last flare of light round it, popping
            Vec3 h = modelPoint(HALO_AT);
            fx(StarFx.bubble(h, 1.5, 14, SUN));
            playSound(SoundEvents.BEACON_DEACTIVATE, 3f, 0.6f);
        }
        for (int k = 0; k < beats.burnout().length; k++) {
            if (deathTime != beats.burnout()[k]) continue;
            boolean last = k == beats.burnout().length - 1;
            embers++;
            emberBurst(modelPoint(DEATH_EMBERS.get(k)), last ? 2 : 1);
            playSound(SoundEvents.FIRE_EXTINGUISH, 1.5f, 0.7f + 0.1f * k);
            if (last) playSound(SoundEvents.BEACON_DEACTIVATE, 2.5f, 0.9f);
        }
    }

    /**
     * A part burning out at {@code p}: a flash of sunlight, glowing embers drifting up from it (an embers volume round
     * it) with its ash.
     */
    private void emberBurst(Vec3 p, int size) {
        fx(StarFx.bubble(p, 0.6 * size, 10, SUN));
        fx(Fx2.embers(p.subtract(0, 0.5, 0), 0.9 * size, 2.5 * size, 40).density(1.6));
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow, the kneel, the eclipse and each
     * part's burning out (a tick into it: the clip's beat + 1, {@link #deathBurnoutTicks()}).
     */
    private record DeathBeats(int blow, int kneel, int eclipse, int[] burnout) {
        static DeathBeats of(SunHerald h) {
            return new DeathBeats(h.sceneTickOf(BossScene.DEATH, DEATH_BLOW), h.sceneTickOf(BossScene.DEATH, DEATH_KNEEL),
                    h.sceneTickOf(BossScene.DEATH, DEATH_ECLIPSE), h.deathBurnoutTicks());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The DEATH scene ticks of each part's embers (the clip's burnout beats + 1), halo first, in either mode. */
    public int[] deathBurnoutTicks() {
        int[] out = new int[DEATH_BURNOUT.size()];
        for (int k = 0; k < out.length; k++) out[k] = sceneTickOf(BossScene.DEATH, DEATH_BURNOUT.get(k) + 1);
        return out;
    }

    // ------------------------------------------------------------------ AI rules

    /**
     * A target hiding behind cover: it steps out of the light next to it (the default teleport) and swings its staff
     * (dawn_blade) if it can. It never breaks cover: its supernova asks players to find some.
     */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        if (!teleportNear(target)) return false;
        fx(Fx2.dome(position(), 1.6, 10).height(3.2).material(Fx2.Material.LIGHT).color(SUN_HOT).with(Fx2.RIM)); // it steps out of the light
        sl().sendParticles(ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 8, 0.6, 1.2, 0.6, 0.05);
        BossAttack blade = attack("dawn_blade");
        if (blade != null && canStart(blade, target)) startAttackInternal(blade, target);
        return true;
    }

    /** The hiding answer, for GameTests. */
    public boolean answerHidden(LivingEntity target) {
        return onTargetHidden(target);
    }

    /**
     * The timings the clips are made to beyond each attack's windows (sun_herald_anims.py reads them): the beam's end,
     * the ring's end, the sweeps, the eclipse's strikes, the spears' throws and landings, the sky spears' arrival, the
     * rise, the rain's waves and the landing; the moments of the intro, the stage change and the death that the server
     * times its effects to ({@link #onIntro}, {@link #burst}, {@link #deathFx}), and where each part of it burns out.
     */
    @Override
    protected void exportTimings(BossTimings.Extras x) {
        exportWalk(x);
        BossAttack flare = attack("solar_flare");
        x.beat("attack.solar_flare", "beam_end", flare.impactTick() + flare.activeTicks() - 1);
        x.beat("attack.corona_ring", "ring_end", attack("corona_ring").impactTick() + CORONA_TICKS);
        int dawn = attack("dawn_blade").impactTick();
        x.beat("attack.dawn_blade", "sweeps", series(dawn, DAWN_GAP, DAWN_SWEEPS));
        x.beat("attack.skyward_spears", "arrive", attack("skyward_spears").impactTick() + SKY_FLIGHT);
        int eclipse = attack("eclipse").impactTick();
        x.beat("attack.eclipse", "strikes", series(eclipse, ECLIPSE_STEP, ECLIPSE_STRIKES));
        int spears = attack("sunspear_volley").impactTick();
        x.beat("attack.sunspear_volley", "throws", series(spears - SPEAR_FLIGHT, SPEAR_GAP, SPEARS));
        x.beat("attack.sunspear_volley", "hits", series(spears, SPEAR_GAP, SPEARS));
        int rise = attack("heliacal_rise").impactTick();
        x.beat("attack.heliacal_rise", "rise", RISE_CROUCH);
        x.beat("attack.heliacal_rise", "waves", series(rise, RAIN_GAP, RAIN_WAVES));
        x.beat("attack.heliacal_rise", "descend", rise + LAND_ZONE_AT);
        x.beat("attack.heliacal_rise", "land", rise + LAND_AT);
        for (int k = 0; k < DEATH_EMBERS.size(); k++) x.point("ember_" + k, DEATH_EMBERS.get(k));
        x.beat("intro", "dawn", INTRO_DAWN);
        x.beat("intro", "plant", INTRO_PLANT);
        x.beat("intro", "proclaim", INTRO_PROCLAIM);
        x.beat("phase", "burst", PHASE_BURST);
        x.beat("death", "blow", DEATH_BLOW);
        x.beat("death", "kneel", DEATH_KNEEL);
        x.beat("death", "eclipse", DEATH_ECLIPSE);
        x.beat("death", "burnout", DEATH_BURNOUT.stream().mapToInt(Integer::intValue).toArray());
        x.beat("death", "gone", DEATH_BURNOUT.stream().mapToInt(b -> b + DEATH_BURN).toArray());
    }

    private static int[] series(int from, int step, int n) {
        int[] out = new int[n];
        for (int k = 0; k < n; k++) out[k] = from + k * step;
        return out;
    }

    /** Its death ends its kindling and its fallback patches (CelestialBoss.die takes their zones away too). */
    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (level().isClientSide || !dead) return;
        fallbackPatches.clear();
        nextKindle = -1; // its effects all ended with the death (CelestialBoss.die)
        flareBeam = flareStrip = heat = Fx2.Handle.NONE;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (nextKindle >= 0) tag.putLong("NextKindle", nextKindle);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        nextKindle = tag.contains("NextKindle") ? tag.getLong("NextKindle") : -1;
        // A rise is never saved: one unloaded in the air comes down again (it never hovers without its attack).
        setNoGravity(false);
    }
}
