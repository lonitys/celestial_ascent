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
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx2;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Nebula Leviathan (1,400 HP), a star serpent that flies: it circles its target at a hover height and steers directly
 * ({@link FlyingBoss}). Converted to the 2.0 framework: windows, warning zones, new moves, its arena and its minion,
 * and its own 2.0 animation set ({@link #fullAnimationSet}): a hover and a glide loop per stage, the intro (it coils
 * out of a nebula rift, {@link #onIntro}), both stage changes (its star-pattern scales flare, {@link #onPhaseChange}),
 * the stagger, the death (it unravels into stardust, {@link #deathFx}) and one clip per attack
 * (tools/art/bosses/nebula_leviathan_anims.py).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: void_bite (it lunges at its target and its jaws close over a circle there), nebula_breath (a cone of
 *       nebula that darkens and hurts in pulses), coil (it circles its target and squeezes the ring it encloses),
 *       tail_whip (it turns its back on its target and sweeps a wide cone with its tail);</li>
 *   <li>stage 2 adds star_rain (stars fall into circles round every player), burrow_dive (the gap closer: it dives
 *       into the ground, swims under it and bursts up through a circle under its target) and starspawn (two Starlings,
 *       its minion); the combo constrict chains coil, void_bite and nebula_breath;</li>
 *   <li>stage 3 adds devour (the ultimate: it sinks low and inhales everything toward its maw, then swallows the circle
 *       before it) and gravity_tide (six waves, pull and push in turn, for 6 s; its maw crushes who is pulled in).</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on the first tick, {@code onImpact}) and
 * RECOVERY (the player's opening: it holds still where the attack left it, often low). Its channelled area moves (the
 * breath, the coil, the star rain, the devour, the tide) {@link BossAttack#persists() persist}: their target dying or
 * lost ends them for nobody else; they hit through zones set up in {@code onStart}, never through the live target. The
 * targeted ones (the bite's lunge, the tail's sweep, the burrow under its target, the starspawn) end with their target. No attack is {@code mobile()}:
 * the bite, the coil, the whip, the burrow and the devour move it themselves, tick by tick ({@link #moveToward}).
 *
 * <p>Its arena: as stage 3 begins, the edge of the island it fights over breaks away into the void (saved arena edits,
 * {@link #RIM}): every column of the rim with void beside it and at least {@link #RIM_MIN_THICK} blocks of island under
 * its top, never one somebody stands on, will land on, or something hangs on. Refused (config, mob griefing, claims), the rim becomes nebula rifts
 * ({@link Hazard}s that strike who stands on the edge). On ground with no void edge nothing breaks.
 *
 * <p>A flier: it has no anti-air move (the flying rule never asks a flying boss) and chases a flying target instead,
 * faster and level with it ({@link #chasingFlier()}). Its moves aim at a flier where it flies ({@link #aimGround}): its
 * zones lie at the flier's height and hit there (never a teammate on the ground under them), the falling stars and the
 * burst of its burrow hit the column over their circle. Over the void a zone lies at the height of whom it aims at
 * ({@link #lowGround}). A target hiding behind cover sees it burrow up under it (stage 2 on), else it blinks next to it.
 *
 * <p>Every designed hit lands: hits of one run on one victim come {@link #HIT_GAP} ticks apart (breath pulses, coil
 * squeezes, star waves) or 40 (the tide's crushes); the bite, the burrow's burst and the devour hit each victim once and
 * mark it struck only when its hit landed ({@link #strike}), trying again while it is in reach. Its pulls and pushes
 * (the devour, the tide) never beat a player's own walk, swim or flight ({@link #dragFor}).
 *
 * <p>Nothing of it moves a player off solid ground into the void: no drag without ground a step ahead
 * ({@link #groundAhead}), its throws and its hits' knockback shortened until they land on ground ({@link #thrust},
 * the framework's {@link com.celestialascent.boss.BossKnockback}), the devour's circle drawn back onto the island, and the rim breaking only once the stage change's
 * shockwave has set everyone down, sparing where somebody stands, will land, or something hangs.
 */
public class NebulaLeviathan extends FlyingBoss {

    /** A starstone block (the falling stars), read when needed, after the registries. */
    private static BlockState starstone() {
        return Stars.STARSTONE.get().defaultBlockState();
    }

    /** A player ignores a hit no stronger than the last for this many ticks after it (vanilla). */
    public static final int IMMUNE_TICKS = 10;
    /** Ticks between the hits of one run on one victim: more than {@link #IMMUNE_TICKS}, with a margin for tick order. */
    public static final int HIT_GAP = IMMUNE_TICKS + 2;
    /** How far in front of its position its jaws are (blocks): its head reaches past its hitbox. */
    public static final double MAW_FORWARD = 2.4;

    // ---- void_bite ----
    /** The bite's windup, and the windup tick its lunge begins (it rears back before). */
    public static final int BITE_WINDUP = 14, BITE_LUNGE_FROM = 8;
    public static final double BITE_RADIUS = 2.2, BITE_REACH = 16;
    public static final float BITE_DAMAGE = 20;
    /** Ticks of the Wither II its bite gives. */
    public static final int BITE_WITHER = 60;

    // ---- nebula_breath ----
    public static final double BREATH_REACH = 14, BREATH_HALF_ANGLE = 25;
    public static final int BREATH_PULSES = 3, BREATH_GAP = HIT_GAP, BREATH_DARKNESS = 80;
    public static final float BREATH_DAMAGE = 8;

    // ---- coil ----
    /** The coiled ring's radius, the path its body circles on, the windup, the squeezes and how fast it laps (ticks a lap). */
    public static final double COIL_RADIUS = 4, COIL_PATH = 4.5;
    /**
     * How high over the ground the coil holds it (blocks; {@link #coilPoint}). Exported (the point "coil_hover", with
     * "stage_size"): nebula_leviathan_anims.py keeps the coiling body over that ground at every stage's size.
     */
    public static final double COIL_HOVER = 0.4;
    public static final int COIL_WINDUP = 20, COIL_SQUEEZES = 4, COIL_GAP = HIT_GAP, COIL_LAP = 16;
    /** The windup tick it starts to swoop round its target. */
    public static final int COIL_SWOOP_FROM = 6;
    public static final float COIL_DAMAGE = 6;
    /** Ticks of the Slowness II each squeeze gives: until just after the next one, so the grip lets go with the coil. */
    public static final int COIL_SLOW_TICKS = COIL_GAP + 2;

    // ---- tail_whip ----
    /** The sweep's reach and half angle; it ends its turn this far from its target, its tail toward it. */
    public static final double TAIL_REACH = 12, TAIL_HALF_ANGLE = 70, TAIL_BACK = 6;
    /** The windup tick its turn and back-off are done. */
    public static final int TAIL_WINDUP = 16, TAIL_TURN = 12;
    public static final float TAIL_DAMAGE = 14;
    private static final double TAIL_PUSH = 0.8, TAIL_LIFT = 0.3;

    // ---- star_rain ----
    /** Ticks a star falls (its circle fills meanwhile), the ticks between waves, the waves. */
    public static final int STAR_FALL = 20, STAR_STEP = HIT_GAP, STAR_WAVES = 3;
    /** A star's circle and how high it falls from; a stray star lands this far from its player. */
    public static final double STAR_RADIUS = 2.4, STAR_HEIGHT = 24, STAR_STRAY_MIN = 3.5, STAR_STRAY_MAX = 6.5;
    /** Most an aimed star lands off where it aims, along each axis; it aims where its player will be this many ticks on. */
    private static final double STAR_JITTER = 0.6, STAR_LEAD = 10;
    public static final float STAR_DAMAGE = 14;

    // ---- burrow_dive ----
    /**
     * The burrow's windup: it rears up ({@link #BURROW_REAR} ticks), plunges into the ground, the circle under its target
     * shows at {@link #BURROW_MARK} (full on the impact), it swims under the ground to below the circle and rises the last
     * {@link #BURROW_RISE} ticks; on the impact it bursts out, and rises through its {@link #BURROW_ACTIVE} active ticks.
     */
    public static final int BURROW_WINDUP = 30, BURROW_REAR = 4, BURROW_MARK = 10, BURROW_RISE = 4, BURROW_ACTIVE = 6;
    /** The circle; how deep it swims under its target; how high over the circle the burst reaches and it hovers after. */
    public static final double BURROW_RADIUS = 2.5, BURROW_DEPTH = 6, BURROW_REACH_UP = 5, BURROW_HOVER = 3;
    public static final float BURROW_DAMAGE = 18;
    private static final double BURROW_LIFT = 0.8;
    /**
     * How hard the burrow's burst throws its victims out of its circle (blocks a tick, away from its middle, on top of
     * {@link #BURROW_LIFT}): about 4 blocks out over the throw's flight, past {@link #BURROW_RADIUS} and the leviathan
     * rising there.
     */
    private static final double BURROW_THROW = 0.45;
    /** Blocks a tick it rises out of blocks it was left in (a burrow cut short, a reload mid-burrow). */
    public static final double SURFACE_SPEED = 0.5;
    /** Ticks it rises before it is set down on the ground at its home instead (40 blocks of rising). */
    public static final int SURFACE_LIMIT = 80;

    // ---- starspawn ----
    public static final int STARLINGS_SUMMONED = 2;

    // ---- devour ----
    /** The devour's windup (the inhale); it sinks low by {@link #DEVOUR_SINK}, its pull starts at {@link #DEVOUR_PULL_FROM}. */
    public static final int DEVOUR_WINDUP = 50, DEVOUR_SINK = 12, DEVOUR_PULL_FROM = 6;
    /** The swallowed circle before its maw, the pull's reach, how low it hovers. */
    public static final double DEVOUR_RADIUS = 5, DEVOUR_REACH = 20, DEVOUR_HOVER = 1.5;
    /** The inhale's per-tick pull (blocks a tick), before the escape cap ({@link #dragFor}). */
    public static final double DEVOUR_PULL = 0.06;
    public static final float DEVOUR_DAMAGE = 24;
    public static final int DEVOUR_WITHER = 80;
    private static final double DEVOUR_SPIT = 0.6, DEVOUR_SPIT_LIFT = 0.4;

    // ---- gravity_tide ----
    /** Waves (pull first, then push, in turn), each this many ticks: 6 s. */
    public static final int TIDE_WAVES = 6, TIDE_WAVE = 20;
    /** The tide's reach round the ground under it, its maw's core (crushes who is pulled in), the per-tick pull or push. */
    public static final double TIDE_REACH = 16, TIDE_CORE = 3.5, TIDE_PULL = 0.06;
    public static final float TIDE_DAMAGE = 12;

    // ---- pulls and pushes on players (the brief's trap 10) ----
    /**
     * How much of its velocity a player keeps per tick, as the server works it out: on land (block friction 0.6 times
     * 0.91), in water, in the air.
     */
    public static final double LAND_FRICTION = 0.546, WATER_FRICTION = 0.8, AIR_FRICTION = 0.91;
    /**
     * A pull or push settles at p f / (1 - f) (the server replaces a dragged player's velocity with its own value each
     * tick; the player's input counts for one tick). It is capped so that this drift is at most this share of the
     * player's own push in its medium: walking (sprint left out, its Slowness and Speed counted), swimming, flying.
     */
    public static final double ESCAPE_SHARE = 0.75;

    // ---- the rim (stage 3) ----
    /** Tag of the rim's arena edits. */
    public static final String RIM = "leviathan_rim";
    /**
     * The rim is looked for this far round home; a rim column is within {@link #RIM_WIDTH} of a void column (nothing to
     * stand on within {@link #VOID_DEPTH} below the island's top), its island {@link #RIM_MIN_THICK} to
     * {@link #RIM_MAX_THICK} blocks thick with air under it (an island, never a cliff), and more than
     * {@link #RIM_KEEP_CENTRE} from home (its altar's dais stays).
     */
    public static final int RIM_SCAN = 24, RIM_WIDTH = 2, RIM_MIN_THICK = 3, RIM_MAX_THICK = 16, VOID_DEPTH = 24, RIM_KEEP_CENTRE = 6;
    /** A column with a creature standing within this many blocks of it is spared (nobody drops into the void). */
    public static final double RIM_SPARE = 2.5;
    /**
     * The rim breaks in {@link #RIM_BATCHES} batches round home, {@link #RIM_BATCH_GAP} ticks apart, the first
     * {@link #RIM_START} ticks into the stage change: after its shockwave's throw (1.5 out, 0.525 up: about 14 ticks in
     * the air) has set everyone down, and the last on tick 28, within the plain stage change too (its scene takes the AI
     * ticks 0 to 29; a {@code later(30)} would run after AI tick 30, when the leviathan acts again).
     */
    public static final int RIM_BATCHES = 7, RIM_START = 16, RIM_BATCH_GAP = 2;
    /**
     * A rim column within this many blocks of where a creature in the air will come down ({@link #landing}) waits for the
     * last batch, and is spared if it still would then.
     */
    public static final double RIM_LAND_SPARE = 4;
    /** Ticks of a fall followed at most, to where it comes down. */
    private static final int LAND_LOOKAHEAD = 60;
    /** A refused rim's nebula rifts: their radius, how long each lasts (renewed while stage 3 lasts), how often and how hard they strike, at most how many. */
    public static final double RIFT_RADIUS = 2.5;
    public static final int RIFT_TICKS = 600, RIFT_EVERY = 20, RIFTS_MAX = 12;
    public static final float RIFT_DAMAGE = 6;
    /**
     * B2b: the rifts' ring where no rim breaks ({@link #riftRing}): each on the ground top nearest {@link #RIFT_RING} blocks
     * out, tried from {@link #RIFT_RING_MIN} to {@link #RIFT_RING_MAX}, reached over ground level with home's within
     * {@link #RIFT_RING_STEP} all the way out.
     */
    public static final int RIFT_RING = 17, RIFT_RING_MIN = 14, RIFT_RING_MAX = 20, RIFT_RING_STEP = 1;
    /** The radii a ring spot is tried at, nearest {@link #RIFT_RING} first. */
    private static final int[] RIFT_RING_ORDER = {17, 16, 18, 15, 19, 14, 20};

    // ---- real effects (Fx 2.0, stage c) ----
    /** Its nebula's two lights: violet and teal (rays, streaks and threads; the nebula sheets use the material's colours). */
    public static final int VIOLET = 0xB98CFF, TEAL = 0x6FE8DA;
    /**
     * A falling star: a thin streak of light (a beam) from {@link #STAR_HEIGHT} up and {@link #STAR_SLANT} to one side onto
     * its circle, its head the star: it falls over its last {@link #STAR_STREAK} ticks (a beam shoots out over a sixth of
     * its life: {@link #STAR_STREAK_LIFE}) and lands with the star's hit, put out {@link #STAR_STREAK_HOLD} ticks after.
     */
    public static final int STAR_STREAK = 6, STAR_STREAK_LIFE = 6 * STAR_STREAK, STAR_STREAK_HOLD = 3;
    public static final double STAR_SLANT = 7;
    /** Life of a landed star's fragments: under two waves, so a shower on four players stays within the clients' cap. */
    public static final int STAR_SHARDS_TICKS = 22;
    /** The push wave's ring: pale violet light (a nebula ring over the void read faint). */
    public static final int PUSH_GLOW = 0xD2B4FF;
    /** How many effects the rim's falling rock takes at most, each batch's broken columns in at most this many groups. */
    public static final int RIM_ROCK_GROUPS = 3;
    /** The breath's jet of nebula starts this many ticks before the impact, so it stands whole on the first pulse. */
    public static final int BREATH_JET_LEAD = 8;
    /** The coil's wall of nebula starts on this windup tick (as it swoops round), open by the impact. */
    public static final int COIL_WALL_FROM = 8;

    // ---- the chase ----
    /** Flying, hover height and orbit while chasing a flying target. */
    public static final double CHASE_SPEED = 0.9, CHASE_HOVER = 1.5, CHASE_ORBIT = 5;
    /** The chase ends once its target has been down for this many ticks. */
    public static final int CHASE_OFF_TICKS = 20;

    public NebulaLeviathan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 2200;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1400).add(Attributes.ATTACK_DAMAGE, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FLYING_SPEED, 0.6).add(Attributes.ARMOR, 20).add(Attributes.ARMOR_TOUGHNESS, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "nebula_leviathan"); }
    @Override public double baseMaxHealth() { return 1400; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.PURPLE; }
    @Override protected String moveAnimation() { return "fly"; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Stars.STARLING.get(); }

    /** The serpent body trails far beyond the hitbox; keep rendering while any of it is on screen. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(8, 4, 8);
    }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    private Vec3 aimDir;
    private Telegraph aimZone;
    /** void_bite: the circle's centre, where it rears back to and where its lunge ends. */
    private Vec3 biteCentre, rearTo, lungeTo;
    /** coil: the ring's centre and the angle its lap starts at. */
    private Vec3 coilCentre;
    private double coilAngle;
    /** tail_whip: where it turns. */
    private Vec3 whipTo;
    /** burrow_dive: where it rears up to, plunges to, the circle's centre (null before the mark) and the point under it. */
    private Vec3 burrowRear, burrowDown, burrowCentre, burrowUnder;
    /** devour: where it sinks to; the pull's reach and the swallowed circle. */
    private Vec3 devourAt;
    private Telegraph devourReach;
    /** gravity_tide: its reach and its core. */
    private Telegraph tideZone, tideCore;
    /** Whether it is in blocks on purpose (a burrow); saved, so a reload mid-burrow surfaces it. */
    private boolean burrowing;
    /** The level a burrow went under (the ground under it, or its target's height, the lower). */
    private double burrowLevel;
    /** Whether it rises out of the ground it was left in, to which height, and for how long it has. */
    private boolean surfacing;
    private double surfaceTo = Double.NaN;
    private int surfaceTicks;
    /** Whether it chases a flying target now, and for how long its target is up, or down. */
    private boolean chasing;
    private int aloftTicks, downTicks;
    private UUID chased;
    /** The rifts of a refused rim (saved: renewed while stage 3 lasts), and the hazards showing them now. */
    private final List<BlockPos> riftSpots = new ArrayList<>();
    private final List<Hazard> rifts = new ArrayList<>();
    /** The rifts' swirling nebula (one per rift), stopped as the rifts are started again or end. */
    private final List<Fx2.Handle> riftFx = new ArrayList<>();
    /** star_rain: the side its stars come in from (a unit vector, flat), one way for the whole shower. */
    private Vec3 starSlant = new Vec3(1, 0, 0);

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 2: it coils round its target, bites what it holds and breathes its nebula over it.
        combos.add(BossCombo.of("constrict", "coil", "void_bite", "nebula_breath").phase(1).weight(9).cooldown(400).range(0, 18));
    }

    private void registerStageOne() {
        // It rears back and lunges at its target: its jaws close over a circle where the target stood.
        attacks.add(BossAttack.of("void_bite").range(3, BITE_REACH).cooldown(60).weight(13)
                .windup(BITE_WINDUP).active(4).recovery(14)
                .when((b, t) -> isEnemy(t))
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    biteCentre = aimGround(t.position(), t);
                    aimZone = Telegraph.circle(biteCentre, BITE_RADIUS);
                    telegraph(aimZone);
                    rearTo = position().subtract(aimDir).add(0, 0.6, 0);
                    lungeTo = new Vec3(biteCentre.x - aimDir.x * MAW_FORWARD, biteCentre.y + 0.2, biteCentre.z - aimDir.z * MAW_FORWARD);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.6f, 1.3f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.WINDUP) return;
                    holdFacing(biteCentre);
                    if (i < BITE_LUNGE_FROM) moveToward(rearTo, BITE_LUNGE_FROM - i);
                    else moveToward(lungeTo, BITE_WINDUP - i);                          // there on the impact
                })
                .onImpact((b, t, i) -> bite(b.currentAttack().activeTicks())));

        // A cone of nebula toward its target: it hurts in pulses and darkens the eyes.
        attacks.add(BossAttack.of("nebula_breath").range(0, BREATH_REACH).cooldown(110).weight(11)
                .windup(14).active((BREATH_PULSES - 1) * BREATH_GAP + 2).recovery(16)
                .persists()                                                     // a channelled cone, aimed in onStart
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(aimGround(maw(aimDir), t), aimDir, BREATH_HALF_ANGLE, BREATH_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.WARDEN_SONIC_CHARGE, 1.5f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    holdFacing(position().add(aimDir.scale(4)));
                    if (i == b.currentAttack().impactTick() - BREATH_JET_LEAD) attackFx(breathJet(aimZone));
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    attackFx(breathCloud(aimZone, b.currentAttack().activeTicks() + 8));
                    breathPulses(aimZone);
                }));

        // It swoops round its target and squeezes the ring it coils round: get out before it closes.
        attacks.add(BossAttack.of("coil").range(0, 18).cooldown(150).weight(9)
                .windup(COIL_WINDUP).active((COIL_SQUEEZES - 1) * COIL_GAP + 2).recovery(14)
                .persists()                                                     // a channelled ring, placed in onStart
                .onStart((b, t, i) -> {
                    hint("coil");
                    coilCentre = aimGround(t.position(), t);
                    aimZone = Telegraph.circle(coilCentre, COIL_RADIUS);
                    telegraph(aimZone);
                    coilAngle = Math.atan2(getZ() - coilCentre.z, getX() - coilCentre.x);
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    int impact = b.currentAttack().impactTick();
                    double a = coilAngle + Math.max(0, i - impact) * Math.PI * 2 / COIL_LAP;
                    Vec3 tangent = new Vec3(-Math.sin(a), 0, Math.cos(a));
                    holdFacing(position().add(tangent.scale(4)));
                    if (i == COIL_WALL_FROM) attackFx(coilWall(coilCentre, impact - COIL_WALL_FROM + b.currentAttack().activeTicks() + 10));
                    if (i < COIL_SWOOP_FROM) return;
                    moveToward(coilPoint(a), i < impact ? impact - i : 1);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    squeezes(aimZone);
                }));

        // It turns its back on its target, backing toward it, and sweeps a wide cone with its tail: run past its head.
        attacks.add(BossAttack.of("tail_whip").range(0, 18).cooldown(90).weight(10)
                .windup(TAIL_WINDUP).active(4).recovery(14)
                .onStart((b, t, i) -> {
                    hint("tail_whip");
                    Vec3 away = flatDirTo(t).reverse();                                 // from the target toward it
                    Vec3 apex = aimGround(t.position().add(away.scale(TAIL_BACK)), t);
                    whipTo = apex.add(0, 1.0, 0);
                    aimDir = away.reverse();
                    aimZone = Telegraph.cone(apex, aimDir, TAIL_HALF_ANGLE, TAIL_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.5f, 0.8f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.WINDUP) return;
                    holdFacing(position().subtract(aimDir.scale(4)));                   // its back to the target
                    if (i < TAIL_TURN) moveToward(whipTo, TAIL_TURN - i);
                })
                .onImpact((b, t, i) -> whip(b.currentAttack().activeTicks())));
    }

    private void registerStageTwo() {
        // Stars fall round every player in three waves, a circle under each as it falls.
        attacks.add(BossAttack.of("star_rain").phase(1).range(0, 40).cooldown(140).weight(10)
                .windup(STAR_FALL + 2).active((STAR_WAVES - 1) * STAR_STEP + 2).recovery(16)
                .persists()                                                     // stars on every player; starTargets takes a null target
                .onStart((b, t, i) -> {
                    double a = random.nextDouble() * Math.PI * 2;
                    starSlant = new Vec3(Math.cos(a), 0, Math.sin(a));
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    // Wave k lands k * STAR_STEP ticks after the impact, so it starts falling STAR_FALL ticks before.
                    int k = i - (b.currentAttack().impactTick() - STAR_FALL);
                    if (k < 0 || k % STAR_STEP != 0 || k / STAR_STEP >= STAR_WAVES) return;
                    for (LivingEntity e : starTargets(t)) {
                        starAt(e, true);
                        if (e instanceof Player) starAt(e, false);
                    }
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.7f);
                }));

        // Gap closer: it dives into the ground, swims under it and bursts up through a circle under its target.
        attacks.add(BossAttack.of("burrow_dive").phase(1).gapCloser().range(6, 40).cooldown(160).weight(10)
                .windup(BURROW_WINDUP).active(BURROW_ACTIVE).recovery(16)
                .when((b, t) -> isEnemy(t) && withinLeash(t.position()))
                .onStart((b, t, i) -> {
                    hint("burrow_dive");
                    burrowLevel = Math.min(lowGround(position(), t.getY()).y, t.getY());
                    burrowRear = position().add(0, 1.0, 0);
                    burrowDown = new Vec3(getX(), burrowLevel - BURROW_DEPTH, getZ());
                    burrowCentre = null;
                    burrowing = true;
                    noPhysics = true;
                    playSound(SoundEvents.PHANTOM_SWOOP, 2f, 0.4f);
                })
                .onTick((b, t, i) -> burrowStep(t, i))
                .onImpact((b, t, i) -> burst(b.currentAttack().activeTicks()))
                .onEnd((b, t, i) -> {
                    endBurrow();
                }));

        // Two Starlings appear round it (at most its cap of minions alive: 4, at tier IV 6).
        attacks.add(BossAttack.of("starspawn").phase(1).range(0, 40).cooldown(600).weight(6)
                .windup(16).active(4).recovery(14)
                .when((b, t) -> minionsEnabled() && minionCount() < maxMinions() - 1)
                .onStart((b, t, i) -> playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2f, 1.6f))
                .onImpact((b, t, i) -> {
                    summonMinions(STARLINGS_SUMMONED);
                    // star shards flung out to its sides, where the starlings come; a few motes
                    Vec3 c = position().add(0, getBbHeight() / 2, 0);
                    float face = yBodyRot * Mth.DEG_TO_RAD;
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3 out = new Vec3(Math.cos(face + side * Math.PI / 2), 0, Math.sin(face + side * Math.PI / 2));
                        fx(Fx2.debris(c, lowGround(c.add(out.scale(4)), getY()), 1.8, Fx2.Piece.STAR, 26).count(6).height(1.0));
                    }
                    playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 1.4f);
                }));
    }

    private void registerStageThree() {
        // Ultimate: it sinks low and inhales everything toward its maw, then swallows the circle before it.
        attacks.add(BossAttack.of("devour").ultimate().phase(2).range(0, 26).cooldown(380).weight(9)
                .windup(DEVOUR_WINDUP).active(4).recovery(20)
                .persists()                                                     // inhale and swallow through zones set in onStart
                .onStart((b, t, i) -> {
                    hint("devour");
                    aimDir = flatDirTo(t);
                    Vec3 mawGround = devourCentre(t);
                    aimZone = Telegraph.circle(mawGround, DEVOUR_RADIUS);
                    devourReach = Telegraph.circle(mawGround, DEVOUR_REACH);
                    devourAt = new Vec3(getX(), aimGround(position(), t).y + DEVOUR_HOVER, getZ());
                    telegraph(aimZone);
                    telegraphChannel(devourReach, b.currentAttack().impactTick());
                    playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3f, 0.4f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.WINDUP) return;
                    holdFacing(position().add(aimDir.scale(4)));
                    if (i < DEVOUR_SINK) moveToward(devourAt, DEVOUR_SINK - i);
                    if (i == DEVOUR_PULL_FROM) devourWhirl(b.currentAttack().impactTick() - DEVOUR_PULL_FROM + 6);
                    if (i >= DEVOUR_PULL_FROM) inhale(i);
                })
                .onImpact((b, t, i) -> swallow(b.currentAttack().activeTicks())));

        // Six waves for 6 s, pull and push in turn: walk against them; its maw crushes who is pulled in.
        attacks.add(BossAttack.of("gravity_tide").phase(2).range(0, TIDE_REACH).cooldown(260).weight(8)
                .windup(16).active(TIDE_WAVES * TIDE_WAVE + 2).recovery(16)
                .persists()                                                     // waves and crushes through zones set in onStart
                .onStart((b, t, i) -> {
                    hint("gravity_tide");
                    Vec3 c = aimGround(position(), t);
                    tideZone = Telegraph.circle(c, TIDE_REACH);
                    tideCore = Telegraph.circle(c, TIDE_CORE);
                    telegraph(tideZone);
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.ACTIVE) tide(i - b.currentAttack().impactTick());
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(tideZone, b.currentAttack().activeTicks());
                    tideCrushes();
                }));
    }

    // ------------------------------------------------------------------ aim and ground

    /** The direction to a target, flat (along the ground); the way it faces when it is over it. */
    private Vec3 flatDirTo(LivingEntity target) {
        Vec3 d = target.position().subtract(position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : flat.normalize();
    }

    /** Its maw, {@link #MAW_FORWARD} along {@code dir} from its position, at mid height. */
    private Vec3 maw(Vec3 dir) {
        return position().add(dir.x * MAW_FORWARD, getBbHeight() * 0.5, dir.z * MAW_FORWARD);
    }

    /**
     * The ground under a point, looked for from {@code refY} (the height of whom the attack aims at: it flies above the
     * ground it strikes). Its no-ground answer (rule 4.8): {@code refY} itself, so a zone over the void (the leviathan
     * often circles beyond its island's edge) still lies at the island's level, where its target stands.
     */
    public Vec3 lowGround(Vec3 p, double refY) {
        double y = ZoneGround.groundY(level(), Mth.floor(p.x), Mth.floor(p.z), refY, 16);
        return new Vec3(p.x, Double.isNaN(y) ? refY : y, p.z);
    }

    /**
     * Where a move aimed at {@code t} lies at the point {@code p}: for a target in the air ({@link #aloft}) at its height,
     * so a flier is inside the zone it is shown and nobody on the ground under it; else on the ground ({@link #lowGround}).
     */
    public Vec3 aimGround(Vec3 p, LivingEntity t) {
        if (aloft(t)) return new Vec3(p.x, t.getY(), p.z);
        // From its feet down at the point (ZoneGround.groundUnder): never on a roof over it; none there, lowGround's answer.
        Vec3 g = groundAtFeet(p.x, p.z, t.getY());
        return g != null ? g : lowGround(p, t.getY());
    }

    /** Whether a creature is in the air for its aim and its chase: gliding, flying, or high above the ground. */
    public static boolean aloft(LivingEntity t) {
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || BossAi.heightAboveGround(t) > BossAi.FLY_HEIGHT;
    }

    /** Whether a point is within the home leash with room to spare: a gap closer must end where it may stay. */
    private boolean withinLeash(Vec3 p) {
        Vec3 h = Vec3.atBottomCenterOf(home());
        return Math.hypot(p.x - h.x, p.z - h.z) <= CelestialBoss.HOME_LEASH - 4;
    }

    /** One step of a scripted flight: the rest of the way to {@code to}, shared out over the ticks left (blocked by walls, except while it burrows). */
    private void moveToward(Vec3 to, int ticksLeft) {
        Vec3 rest = to.subtract(position());
        move(MoverType.SELF, rest.scale(1.0 / Math.max(1, ticksLeft)));
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    // ------------------------------------------------------------------ attack parts

    /**
     * The bite's jaws close over the circle: everyone in it is bitten once (and withered), on the impact or, if the hit
     * was swallowed, on one of the next active ticks while still in the circle.
     */
    private void bite(int ticks) {
        Telegraph zone = aimZone;
        Vec3 c = biteCentre;
        Set<UUID> bitten = new HashSet<>();
        playSound(SoundEvents.EVOKER_FANGS_ATTACK, 2f, 0.6f);
        playSound(SoundEvents.PHANTOM_BITE, 2f, 0.5f);
        // its jaws snap shut over the circle: a shell of nebula closing on it, a flash of nebula over the ground
        fx(Fx2.dome(c, BITE_RADIUS / StarFx.SHELL_SWELL, 9).height(1.6).material(Fx2.Material.NEBULA));
        fx(Fx2.pool(c, BITE_RADIUS, 12).material(Fx2.Material.NEBULA));
        for (int k = 0; k < ticks; k++) {
            Runnable snap = () -> {
                for (LivingEntity e : enemiesIn(zone)) {
                    if (bitten.contains(e.getUUID()) || !strike(e, BITE_DAMAGE)) continue; // swallowed: tried again next tick
                    bitten.add(e.getUUID());
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, BITE_WITHER, 1), this);
                }
            };
            if (k == 0) snap.run();
            else later(k, snap);
        }
    }

    /**
     * The breath's jet: a tube of nebula from its maw down the cone, thin at the maw and as wide as the cone toward its
     * end, its head out by the first pulse ({@link #BREATH_JET_LEAD}: a tube's head comes in a quarter of its life), whole
     * through the third, its tail drawn after.
     */
    private Fx2.Spec breathJet(Telegraph zone) {
        Vec3 mouth = maw(aimDir);
        Vec3 end = zone.origin().add(aimDir.scale(BREATH_REACH - 1)).add(0, 1.2, 0);
        double far = (BREATH_REACH - 1) * Math.tan(Math.toRadians(BREATH_HALF_ANGLE)) * 0.6;
        return Fx2.tube(mouth, end, 0.45, 4 * BREATH_JET_LEAD + 8).inner(far).material(Fx2.Material.NEBULA);
    }

    /**
     * The breath's coloured cloud: star dust in nebula colours over the cone's far part while it breathes, thin (one who
     * stands in the breath still sees out of it: the jet's nebula thins near the camera too, {@code SheetPainter}).
     */
    private Fx2.Spec breathCloud(Telegraph zone, int ticks) {
        Vec3 c = zone.origin().add(aimDir.scale(BREATH_REACH * 0.72));
        return Fx2.stardust(c, BREATH_REACH * 0.24, 3.5, ticks).density(0.9);
    }

    /** The breath's pulses: now, then every {@link #BREATH_GAP} ticks; each hurts and darkens everyone in its zone. */
    private void breathPulses(Telegraph zone) {
        for (int k = 0; k < BREATH_PULSES; k++) {
            Runnable pulse = () -> {
                for (LivingEntity e : enemiesIn(zone)) {
                    hitTarget(e, BREATH_DAMAGE);
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, BREATH_DARKNESS, 0), this);
                }
                playSound(SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 1.8f);
            };
            if (k == 0) pulse.run();
            else later(k * BREATH_GAP, pulse);
        }
    }

    /**
     * The coil's wall: a low, spinning wall of nebula standing on the ring's edge (a short funnel nearly as wide at its
     * foot as at its top), open by the impact, closing after the last squeeze.
     */
    private static Fx2.Spec coilWall(Vec3 c, int ticks) {
        return Fx2.funnel(c, COIL_RADIUS + 0.25, 1.8, ticks).inner(COIL_RADIUS - 0.1).material(Fx2.Material.NEBULA).with(Fx2.COUNTER_CLOCKWISE);
    }

    /** A point of the coil's lap: on the ring's path at angle {@code a}, its body just over the ground. */
    private Vec3 coilPoint(double a) {
        return new Vec3(coilCentre.x + Math.cos(a) * COIL_PATH, coilCentre.y + COIL_HOVER, coilCentre.z + Math.sin(a) * COIL_PATH);
    }

    /**
     * The coil's squeezes: now, then every {@link #COIL_GAP} ticks; each hurts everyone inside the ring and slows them
     * until just after the next (the grip lets go as the coil ends: nothing of it lasts into the next move).
     */
    private void squeezes(Telegraph zone) {
        for (int k = 0; k < COIL_SQUEEZES; k++) {
            Runnable squeeze = () -> {
                for (LivingEntity e : enemiesIn(zone)) {
                    strikeHazard(e, COIL_DAMAGE);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, COIL_SLOW_TICKS, 1), this);
                }
                Vec3 c = zone.origin();
                fx(Fx2.pool(c, COIL_RADIUS - 0.2, 10).material(Fx2.Material.NEBULA)); // the squeeze: nebula pressed over the ring
                playSound(SoundEvents.ELDER_GUARDIAN_FLOP, 1.2f, 0.6f);
            };
            if (k == 0) squeeze.run();
            else later(k * COIL_GAP, squeeze);
        }
    }

    /**
     * The tail's sweep: everyone in the cone is hurt and thrown away from its apex ({@link #thrust}: never into the
     * void), once each, on the impact or, if the hit was swallowed (damage immunity), on one of the next active ticks
     * while still in the cone.
     */
    private void whip(int ticks) {
        Telegraph zone = aimZone;
        Vec3 apex = zone.origin(), dir = aimDir;
        Set<UUID> struck = new HashSet<>();
        // the sweep, drawn the instant it lands: a fan of violet and teal starlight over the whole cone, star shards
        // flung down it
        for (int k = 0; k < 9; k++) {
            double a = Math.toRadians(-TAIL_HALF_ANGLE * 0.9 + 1.8 * TAIL_HALF_ANGLE * k / 8);
            Vec3 end = apex.add(dir.yRot((float) a).scale(TAIL_REACH * 0.95)).add(0, 0.2, 0);
            fx(Fx2.beam(apex.add(0, 1.0, 0), end, 0.22, 7).inner(0.07).color(k % 2 == 0 ? VIOLET : TEAL));
        }
        for (int n = -1; n <= 1; n++) {
            Vec3 d = dir.yRot((float) Math.toRadians(n * TAIL_HALF_ANGLE * 0.6));
            fx(Fx2.debris(apex.add(0, 1.0, 0), apex.add(d.scale(TAIL_REACH * 0.6)), 2.5, Fx2.Piece.STAR, 22).count(5).height(1.2));
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2f, 0.5f);
        playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.6f);
        for (int k = 0; k < ticks; k++) {
            Runnable lash = () -> {
                for (LivingEntity e : enemiesIn(zone)) {
                    if (struck.contains(e.getUUID()) || !strike(e, TAIL_DAMAGE)) continue; // swallowed: tried again next tick
                    struck.add(e.getUUID());
                    Vec3 out = new Vec3(e.getX() - apex.x, 0, e.getZ() - apex.z);
                    out = out.lengthSqr() < 1e-4 ? dir : out.normalize();
                    thrust(e, new Vec3(out.x * TAIL_PUSH, TAIL_LIFT, out.z * TAIL_PUSH));
                }
            };
            if (k == 0) lash.run();
            else later(k, lash);
        }
    }

    /**
     * Where an aimed star leads {@code e} to: {@link #STAR_LEAD} ticks ahead, going by how it moves now, level. A player's
     * walking never shows in its delta movement on the server (the server only sets that from pushes, and a test player
     * keeps its last knockback in it for ever), so a player's is its last move as its client sent it
     * ({@code getKnownMovement}: zero for a mock player, which sends none); anything else's is its delta movement (the
     * Sun Herald's rain leads the same way). A GameTest hook.
     */
    public Vec3 starLead(LivingEntity e) {
        return e.position().add(e.getKnownMovement().multiply(STAR_LEAD, 0, STAR_LEAD));
    }

    /** The stars' targets: the attack's target and every other enemy player within 40 blocks. */
    private Set<LivingEntity> starTargets(LivingEntity t) {
        Set<LivingEntity> out = new LinkedHashSet<>();
        if (t != null && isEnemy(t)) out.add(t);
        for (LivingEntity e : enemiesIn(position(), 40)) if (e instanceof Player) out.add(e);
        return out;
    }

    /**
     * One star: aimed where {@code e} will be (on the ground, or where a flier flies), or a stray one a few blocks from
     * it. Its circle fills while it falls; it shatters there, hitting everyone in the column it fell through.
     */
    private void starAt(LivingEntity e, boolean aimed) {
        double x, z;
        if (aimed) {
            Vec3 lead = starLead(e);
            x = lead.x + Mth.clamp(random.nextGaussian() * 0.5, -STAR_JITTER, STAR_JITTER);
            z = lead.z + Mth.clamp(random.nextGaussian() * 0.5, -STAR_JITTER, STAR_JITTER);
        } else {
            double a = random.nextDouble() * Math.PI * 2, r = STAR_STRAY_MIN + random.nextDouble() * (STAR_STRAY_MAX - STAR_STRAY_MIN);
            x = e.getX() + Math.cos(a) * r;
            z = e.getZ() + Math.sin(a) * r;
        }
        Vec3 at = aimGround(new Vec3(x, 0, z), e);
        Telegraph zone = Telegraph.circle(at, STAR_RADIUS);
        telegraph(zone, stageColor(), STAR_FALL);
        Fx2.Spec star = starStreak(at, starSlant, aimed);
        Fx2.Handle[] streak = {Fx2.Handle.NONE};
        later(STAR_FALL - STAR_STREAK, () -> streak[0] = attackFx(star));
        later(STAR_FALL + STAR_STREAK_HOLD, () -> streak[0].stop()); // its trail goes out after it (fading)
        later(STAR_FALL, () -> {
            starImpact(at, aimed);
            for (LivingEntity hit : enemiesInColumn(zone, STAR_HEIGHT)) strikeHazard(hit, STAR_DAMAGE);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.6f, 1.6f);
        });
    }

    /**
     * A falling star onto {@code at}: a thin streak of starlight (a beam) from {@link #STAR_HEIGHT} up and
     * {@link #STAR_SLANT} out along {@code slant} (the shower comes in one way), its head (the star: the beam's flare as it
     * shoots out) falling over {@link #STAR_STREAK} ticks onto the circle's middle with the hit ({@code Fx2Hits.beamReach}
     * reaches 1); put out {@link #STAR_STREAK_HOLD} ticks after (it fades). A beam: sixteen falling at once on four players
     * stay cheap. Aimed stars violet, strays teal.
     */
    public static Fx2.Spec starStreak(Vec3 at, Vec3 slant, boolean aimed) {
        Vec3 from = at.add(slant.x * STAR_SLANT, STAR_HEIGHT, slant.z * STAR_SLANT);
        return Fx2.beam(from, at, 0.3, STAR_STREAK_LIFE).inner(0.1).color(aimed ? VIOLET : TEAL);
    }

    /**
     * Where a star lands: star fragments bursting over its circle, an aimed star's flash of nebula on the ground, a few
     * chips.
     */
    private void starImpact(Vec3 at, boolean aimed) {
        fx(Fx2.debris(at.add(0, 0.4, 0), at, STAR_RADIUS, Fx2.Piece.STAR, STAR_SHARDS_TICKS).count(8).height(1.6).inner(0.2));
        if (aimed) fx(Fx2.pool(at, STAR_RADIUS, 16).material(Fx2.Material.NEBULA));
        sl().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, starstone()), at.x, at.y + 0.4, at.z, 6, 0.6, 0.4, 0.6, 0.15);
    }

    /** The running attack's effects still running: a GameTest hook. */
    public List<Fx2.Handle> runFx() {
        return attackFx();
    }

    /**
     * One tick of the burrow's windup and rise: it rears up, plunges into the ground (it passes through blocks while it
     * burrows), marks the circle under its target at {@link #BURROW_MARK}, swims under the ground to below it, and rises
     * so that it bursts out on the impact; through the active ticks it rises over the circle, then it is solid again.
     */
    private void burrowStep(LivingEntity t, int i) {
        BossAttack a = currentAttack();
        int impact = a.impactTick(), riseFrom = impact - BURROW_RISE;
        if (i == BURROW_MARK) {
            burrowCentre = aimGround(t.position(), t);
            aimZone = Telegraph.circle(burrowCentre, BURROW_RADIUS);
            telegraph(aimZone);
            burrowUnder = burrowCentre.subtract(0, BURROW_DEPTH, 0);
            playSound(SoundEvents.WARDEN_DIG, 2f, 0.8f);
        }
        holdFacing(burrowCentre != null ? burrowCentre : t.position());
        if (i < BURROW_REAR) moveToward(burrowRear, BURROW_REAR - i);
        else if (i < BURROW_MARK) moveToward(burrowDown, BURROW_MARK - i);
        else if (i < riseFrom) moveToward(burrowUnder, riseFrom - i);
        else if (i < impact) moveToward(burrowCentre.subtract(0, 1.0, 0), impact - i);  // its head at the surface on the impact
        else {
            int last = impact + a.activeTicks() - 1;
            moveToward(burrowCentre.add(0, BURROW_HOVER, 0), Math.max(1, last - i));
            if (i == last) endBurrow();
        }
        if (i == BURROW_REAR + 2) {
            // it breaks into the ground: rock thrown up where it dives, a flash of nebula over the hole
            Vec3 g = lowGround(position(), burrowLevel);
            fx(Fx2.debris(g.add(0, 0.3, 0), g, 2.4, Fx2.Piece.ROCK, 30).count(12).height(2.2));
            fx(Fx2.pool(g, 2.2, 16).material(Fx2.Material.NEBULA));
        }
    }

    /**
     * It bursts out of the ground: everyone in the column over the circle is hurt and thrown up and out of the circle,
     * once each, on the impact or, if the hit was swallowed, as it rises through the next active ticks.
     */
    private void burst(int ticks) {
        Telegraph zone = aimZone;
        Vec3 c = burrowCentre;
        Vec3 dove = burrowRear == null ? Vec3.ZERO : new Vec3(c.x - burrowRear.x, 0, c.z - burrowRear.z);
        Set<UUID> struck = new HashSet<>();
        BlockState ground = level().getBlockState(BlockPos.containing(c.x, c.y - 0.5, c.z));
        // it breaks the surface: a column of nebula bursting up through the circle (as high as the burst reaches), rock
        // flung up out of it and raining back round it, a flash of nebula over it, a cloud of star dust where it rises
        fx(Fx2.dome(c, BURROW_RADIUS / StarFx.SHELL_SWELL, 12).height(BURROW_REACH_UP / StarFx.SHELL_SWELL).material(Fx2.Material.NEBULA));
        fx(Fx2.debris(c.add(0, 0.4, 0), c, BURROW_RADIUS + 1, Fx2.Piece.ROCK, 36).count(18).height(BURROW_REACH_UP * 0.7));
        fx(Fx2.pool(c, BURROW_RADIUS + 0.4, 18).material(Fx2.Material.NEBULA));
        fx(Fx2.stardust(c, BURROW_RADIUS, BURROW_REACH_UP, 30).density(1.4));
        if (!ground.isAir()) sl().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), c.x, c.y + 0.2, c.z, 12, 1.2, 0.3, 1.2, 0.2);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
        playSound(SoundEvents.RAVAGER_ROAR, 2f, 0.6f);
        for (int k = 0; k < ticks; k++) {
            Runnable rise = () -> {
                for (LivingEntity e : enemiesInColumn(zone, BURROW_REACH_UP)) {
                    if (struck.contains(e.getUUID()) || !strikeHazard(e, BURROW_DAMAGE)) continue; // swallowed: tried again
                    struck.add(e.getUUID());
                    thrust(e, burstThrow(e, c, dove)); // a hazard knocks nobody back: the throw is all the push
                }
            };
            if (k == 0) rise.run();
            else later(k, rise);
        }
    }

    /**
     * The burst's throw on {@code e}: {@link #BURROW_LIFT} up and {@link #BURROW_THROW} away from the circle's middle
     * {@code c}, so it comes down outside the circle rather than on the leviathan rising there. One right on the middle
     * (the target it aimed at) is thrown on along the way the leviathan dove ({@code dove}), or the way it faces.
     */
    private Vec3 burstThrow(LivingEntity e, Vec3 c, Vec3 dove) {
        Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
        if (away.lengthSqr() < 0.04) away = dove.lengthSqr() > 1e-6 ? dove : Vec3.directionFromRotation(0, getYRot());
        away = away.normalize().scale(BURROW_THROW);
        return new Vec3(away.x, BURROW_LIFT, away.z);
    }

    /**
     * The burrow is over (its end, or any early end): it is solid again. Cut short under the ground (or under its island,
     * in the void below it), it rises back up through the ground to the level it went under, and out of any block.
     */
    private void endBurrow() {
        if (!burrowing) return;
        burrowing = false;
        noPhysics = false;
        if (getY() < burrowLevel || !level().noCollision(this)) {
            surfacing = true;
            surfaceTicks = 0;
            surfaceTo = burrowLevel + 1;
        }
    }

    /** Whether it burrows now (in the ground on purpose), or is still rising out of blocks: GameTest hooks. */
    public boolean burrowing() {
        return burrowing;
    }

    public boolean surfacing() {
        return surfacing;
    }

    /**
     * The devour's circle centre: on the ground before its maw, or at a flier's height ({@link #aimGround}). When its maw
     * reaches out over the void (it hovers past the island's edge), the centre is drawn back toward its target, half a
     * block at a time, until there is ground under it ({@link #lowGround}'s 16 blocks), so neither its circle nor its
     * inhale's pull lies over the void; at worst it lies at its target's feet.
     */
    private Vec3 devourCentre(LivingEntity t) {
        Vec3 m = maw(aimDir);
        if (aloft(t)) return aimGround(m, t);
        Vec3 to = new Vec3(t.getX() - m.x, 0, t.getZ() - m.z);
        double len = to.length();
        for (double s = 0; s < len; s += 0.5) {
            Vec3 p = m.add(to.scale(s / len));
            double y = ZoneGround.groundUnder(level(), p.x, p.z, t.getY(), 16);
            if (!Double.isNaN(y)) return new Vec3(p.x, y, p.z);
        }
        return lowGround(t.position(), t.getY());
    }

    /**
     * The inhale: everyone in its reach is drawn toward the swallowed circle's middle (never beyond what they can walk out
     * of, {@link #dragFor}, nor off the edge, {@link #groundAhead}), a thread of nebula from each to its maw.
     */
    private void inhale(int i) {
        Vec3 c = devourReach.origin();
        Vec3 mouth = maw(aimDir);
        for (LivingEntity e : enemiesIn(devourReach)) {
            Vec3 to = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            if (to.lengthSqr() > 1.0) drag(e, to.normalize(), DEVOUR_PULL);
            // a thread of its pull from each to its maw, now and then
            if (i % 4 == 0) fx(Fx2.beam(e.position().add(0, 1, 0), mouth, 0.14, 5).inner(0.05).color(i % 8 == 0 ? VIOLET : TEAL));
        }
    }

    /**
     * The devour's vortex: a funnel of nebula lying on its side, its narrow end at its maw and its wide end out over the
     * circle, tilted up so its whole mouth stands clear of the ground (its lowest edge over the ground it sinks to),
     * spinning into its maw while it inhales, closing into it as it swallows.
     */
    private Fx2.Spec devourVortex(int ticks) {
        Vec3 mouth = maw(aimDir);
        Vec3 out = mouth.add(aimDir.scale(DEVOUR_VORTEX_REACH)).add(0, DEVOUR_VORTEX_LIFT, 0);
        return Fx2.funnelAlong(mouth, out, DEVOUR_VORTEX_RADIUS, ticks).inner(0.6).material(Fx2.Material.NEBULA).with(Fx2.SPIRAL);
    }

    /**
     * The devour as a whirlpool of the nebula (the polish pass: one sheet read as a flag): the vortex ({@link #devourVortex})
     * and inside it a second spiral band of nebula, narrower and shorter, turning the other way (and faster: a funnel turns
     * faster the narrower it is), a glowing throat of violet light at its maw, and star dust streaming in along it toward the
     * maw. Looks only: the pull and the swallow are the circle's (unchanged).
     */
    private void devourWhirl(int ticks) {
        attackFx(devourVortex(ticks));
        Vec3 mouth = maw(aimDir), axis = aimDir.scale(DEVOUR_VORTEX_REACH).add(0, DEVOUR_VORTEX_LIFT, 0);
        attackFx(Fx2.funnelAlong(mouth, mouth.add(axis.scale(0.72)), DEVOUR_VORTEX_RADIUS * 0.58, ticks).inner(0.35)
                .material(Fx2.Material.NEBULA).with(Fx2.COUNTER_CLOCKWISE).with(Fx2.SPIRAL));
        attackFx(Fx2.funnelAlong(mouth, mouth.add(axis.scale(0.45)), DEVOUR_VORTEX_RADIUS * 0.3, ticks).inner(0.12)
                .material(Fx2.Material.NEBULA).with(Fx2.SPIRAL)); // a third, tightest band turning fastest, the first way
        attackFx(Fx2.funnelAlong(mouth, mouth.add(axis.scale(0.16)), 1.1, ticks).inner(0.12).material(Fx2.Material.LIGHT)
                .color(DEVOUR_THROAT));
        Vec3 pull = axis.normalize().scale(-DEVOUR_STREAM); // toward the maw, blocks a second
        attackFx(Fx2.stardust(mouth.add(axis.scale(0.55)).subtract(0, DEVOUR_VORTEX_RADIUS * 0.7, 0), DEVOUR_VORTEX_RADIUS * 0.8,
                DEVOUR_VORTEX_RADIUS * 1.4, ticks).density(2.6).color(VIOLET).wind(pull.x, pull.y, pull.z));
    }

    /** The devour's glowing throat (light at its maw) and how fast its star dust streams in (blocks a second). */
    public static final int DEVOUR_THROAT = 0xE2C4FF;
    public static final double DEVOUR_STREAM = 7;

    /**
     * The devour's vortex: how far out its wide end reaches, how much higher than its maw it lies, how wide it opens (a
     * mouth 4.4 wide filled the view of a player standing in the circle at eye level; nebula thins near the camera too).
     */
    public static final double DEVOUR_VORTEX_REACH = 6.5, DEVOUR_VORTEX_LIFT = 2.0, DEVOUR_VORTEX_RADIUS = 2.8;

    /**
     * The swallow: everyone in the circle before its maw is hurt (ultimate damage: the running ultimate's active ticks),
     * withered and spat out a little, once each, on the impact or on a later active tick if swallowed.
     */
    private void swallow(int ticks) {
        Telegraph zone = aimZone;
        Vec3 c = zone.origin(), dir = aimDir;
        Set<UUID> struck = new HashSet<>();
        Vec3 mouth = maw(aimDir);
        // its jaws close over the circle: a shell of nebula snapping shut on it, a flash of nebula over the ground
        fx(Fx2.dome(c, DEVOUR_RADIUS / StarFx.SHELL_SWELL, 12).height(2.8).material(Fx2.Material.NEBULA));
        fx(Fx2.pool(c, DEVOUR_RADIUS, 16).material(Fx2.Material.NEBULA));
        playSound(SoundEvents.RAVAGER_ROAR, 3f, 0.4f);
        for (int k = 0; k < ticks; k++) {
            Runnable gulp = () -> {
                for (LivingEntity e : enemiesIn(zone)) {
                    if (struck.contains(e.getUUID()) || !strike(e, DEVOUR_DAMAGE)) continue;
                    struck.add(e.getUUID());
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, DEVOUR_WITHER, 1), this);
                    Vec3 out = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
                    out = out.lengthSqr() < 1e-4 ? dir : out.normalize();
                    thrust(e, new Vec3(out.x * DEVOUR_SPIT, DEVOUR_SPIT_LIFT, out.z * DEVOUR_SPIT));
                }
            };
            if (k == 0) gulp.run();
            else later(k, gulp);
        }
    }

    /** Whether wave {@code k} of the tide pulls (the first does, then they take turns). */
    public static boolean tidePulls(int k) {
        return k % 2 == 0;
    }

    /**
     * One tick of the tide, {@code t} ticks after its impact: everyone in its reach drawn toward the ground under it or
     * pushed away from it, by its wave (never beyond what they can walk against, {@link #dragFor}); rings of nebula run
     * in (a pull) or out (a push).
     */
    private void tide(int t) {
        int k = t / TIDE_WAVE;
        if (k >= TIDE_WAVES) return;
        boolean pull = tidePulls(k);
        Vec3 c = tideZone.origin();
        for (LivingEntity e : enemiesIn(tideZone)) {
            Vec3 d = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            if (d.lengthSqr() < 0.25) continue;
            d = d.normalize();
            drag(e, pull ? d.reverse() : d, TIDE_PULL);
        }
        if (t % TIDE_WAVE == 0) {
            attackFx(tideWave(c, pull));
            playSound(pull ? SoundEvents.WARDEN_SONIC_CHARGE : SoundEvents.ENDER_DRAGON_FLAP, 2f, pull ? 0.6f : 0.5f);
        }
    }

    /**
     * One wave of the tide over its whole reach: a pull is a whirlpool of nebula spinning down into its core, a push a
     * ring of nebula racing out from it to the reach's edge ({@code Fx2.SPREAD}), each as long as its wave.
     */
    public static Fx2.Spec tideWave(Vec3 c, boolean pull) {
        if (pull) return Fx2.whirlpool(c, TIDE_REACH, TIDE_WAVE).inner(TIDE_CORE * 0.6).material(Fx2.Material.NEBULA);
        return Fx2.pool(c, TIDE_REACH, TIDE_WAVE).inner(TIDE_REACH - 3).height(0.3).material(Fx2.Material.LIGHT).color(PUSH_GLOW)
                .with(Fx2.SPREAD);
    }

    /**
     * The tide's crushes: at the end of each pull wave its core strikes everyone the pull brought into it (40 ticks
     * apart); the core's circle fills through each pull wave. Through later(): a cut tide stops.
     */
    private void tideCrushes() {
        Telegraph core = tideCore;
        for (int k = 0; k < TIDE_WAVES; k++) {
            if (!tidePulls(k)) continue;
            Runnable wave = () -> {
                telegraph(core, stageColor(), TIDE_WAVE - 1);
                later(TIDE_WAVE - 1, () -> {
                    Vec3 c = core.origin();
                    // the crush: a shell of nebula slamming shut over the core, its circle and no more
                    fx(Fx2.dome(c, TIDE_CORE / StarFx.SHELL_SWELL, 10).height(2.2).material(Fx2.Material.NEBULA));
                    for (LivingEntity e : enemiesIn(core)) hitTarget(e, TIDE_DAMAGE);
                    playSound(SoundEvents.EVOKER_FANGS_ATTACK, 1.6f, 0.5f);
                });
            };
            if (k == 0) wave.run();
            else later(k * TIDE_WAVE, wave);
        }
    }

    // ------------------------------------------------------------------ pulls and pushes

    /**
     * One tick of a pull or push on {@code e} along the flat unit {@code dir}, as strong as {@link #dragFor} allows, and
     * none where there is no ground a step ahead ({@link #groundAhead}): a drag never carries anyone off the island.
     */
    private void drag(LivingEntity e, Vec3 dir, double p) {
        double s = dragFor(e, p);
        if (s <= 0 || !groundAhead(e, dir)) return;
        e.push(dir.x * s, 0, dir.z * s);
        e.hurtMarked = true;
    }

    /**
     * Whether there is ground a step (a block) from {@code e} along the flat unit {@code dir}: something to stand on at
     * most {@link SafePush#GROUND_DROP} blocks below its feet (or water to fall into), as {@link SafePush#landsOnGround}
     * judges a push's landing. A player in creative-style flight cannot fall: always. At the island's edge a pull or push
     * toward the void stops with the player's middle a block from the edge; the drift it had carries it a tenth of a block
     * on (0.072 a tick at most, times 0.546 / 0.454), and it falls only past 0.3 beyond the edge.
     */
    public static boolean groundAhead(LivingEntity e, Vec3 dir) {
        if (e instanceof Player p && p.getAbilities().flying) return true;
        return SafePush.landsOnGround(e.level(), e.position(), new Vec3(dir.x, 0, dir.z));
    }

    /**
     * {@code e} thrown by {@code push} on top of the velocity it has (a hit's knockback included): the sum set as its
     * velocity through {@link SafePush#of}, which follows {@code e} itself ({@link SafePush#landing(LivingEntity, Vec3)}:
     * its gravity, Slow Falling, down to the ground under it when it is in the air) and wants safe ground under both its
     * near and far landing; a throw that would come down with nothing under it is shortened until it lands on ground, or
     * keeps only its lift. Never into the void.
     */
    private static void thrust(LivingEntity e, Vec3 push) {
        e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(push)));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /**
     * Where {@code e}, in the air, comes down through the level {@code y} (a rim column's top): its position and velocity
     * followed as vanilla moves a creature in the air (it moves by its velocity, then keeps {@link SafePush#AIR_DRAG} of
     * its horizontal speed, loses its gravity, Slow Falling's 0.01 falling, and keeps {@link SafePush#VERTICAL_DRAG} of
     * its vertical one), at most {@link #LAND_LOOKAHEAD} ticks. Null if it does not come down through that level from
     * above in that time (below it already, or still rising). The rim's own: {@link SafePush#landing(LivingEntity, Vec3)}
     * follows a creature down to the ground within 7 blocks under where it is now, else only to its own height, while
     * the rim asks where a creature high over the island (or over the void, drifting in) comes down onto a column's
     * level.
     */
    public static Vec3 landing(LivingEntity e, double y) {
        Vec3 v = e.getDeltaMovement();
        double px = e.getX(), py = e.getY(), pz = e.getZ(), vx = v.x, vy = v.y, vz = v.z;
        double g = SafePush.gravity(e), gDown = e.hasEffect(MobEffects.SLOW_FALLING) ? Math.min(g, SafePush.SLOW_FALLING_GRAVITY) : g;
        for (int k = 0; k < LAND_LOOKAHEAD; k++) {
            double prev = py;
            px += vx;
            py += vy;
            pz += vz;
            if (prev >= y && py < y) return new Vec3(px, y, pz);
            vy = (vy - (vy <= 0 ? gDown : g)) * SafePush.VERTICAL_DRAG;
            vx *= SafePush.AIR_DRAG;
            vz *= SafePush.AIR_DRAG;
        }
        return null;
    }

    /**
     * How hard a per-tick pull or push of {@code p} may drag {@code e} (the brief's trap 10): the server replaces a dragged
     * player's velocity with its own each tick, so the drag settles at {@code p f / (1 - f)} ({@link #settled}), with f
     * its medium's friction, and the player's own input counts for one tick. Capped so that this settled drift stays
     * {@link #ESCAPE_SHARE} of the player's own push in its medium ({@link #ownPush}): walking (on land), swimming (in
     * water), flying or drifting (in the air), with its Slowness or Speed. Whoever is dragged can always walk, swim or fly
     * out of it, however slow. A glider (elytra) is not dragged.
     */
    public static double dragFor(LivingEntity e, double p) {
        if (e.isFallFlying()) return 0;
        return capped(p, friction(e), ownPush(e));
    }

    /** Where a pull of {@code p} a tick settles with friction {@code f}: the dragged one's velocity, with no input of its own. */
    public static double settled(double p, double f) {
        return p * f / (1 - f);
    }

    /** {@code p}, capped so that its settled drift with friction {@code f} is {@link #ESCAPE_SHARE} of a push {@code own} at most. */
    public static double capped(double p, double f, double own) {
        return Math.min(p, ESCAPE_SHARE * own * (1 - f) / f);
    }

    /** The friction of the block under {@code e} (0.6 for most blocks, 0.98 for ice). */
    private static double blockFriction(LivingEntity e) {
        BlockPos below = BlockPos.containing(e.getX(), e.getBoundingBox().minY - 0.5000001, e.getZ());
        return e.level().getBlockState(below).getFriction(e.level(), below, e);
    }

    /**
     * How much of its velocity {@code e} keeps per tick where it is: in water, in the air (flying too), or on land (its
     * block's friction times 0.91: {@link #LAND_FRICTION} on most blocks).
     */
    public static double friction(LivingEntity e) {
        if (e.isInWater()) return WATER_FRICTION;
        if (!e.onGround() || (e instanceof Player p && p.getAbilities().flying)) return AIR_FRICTION;
        return blockFriction(e) * 0.91;
    }

    /**
     * Its own push per tick where it is (blocks a tick, its input times 0.98): in water 0.02, flying its flying speed,
     * otherwise in the air 0.02, and on land its movement speed scaled by its block's grip (0.216 / friction cubed: 1 on
     * most blocks, a fifth on ice), without the sprint's share: what it can always do against a drag.
     */
    public static double ownPush(LivingEntity e) {
        if (e.isInWater()) return 0.02 * 0.98;
        if (e instanceof Player p && p.getAbilities().flying) return p.getAbilities().getFlyingSpeed() * 0.98;
        if (!e.onGround()) return 0.02 * 0.98;
        double speed = e.getAttributeValue(Attributes.MOVEMENT_SPEED);
        if (e.isSprinting()) speed /= 1.3;
        double bf = blockFriction(e);
        return Math.max(0, speed) * 0.98 * (0.21600002 / (bf * bf * bf));
    }

    // ------------------------------------------------------------------ the rim (stage 3)

    /**
     * The island's edge breaks away as stage 3 begins ({@link #rimColumns}), in {@link #RIM_BATCHES} batches round home
     * within the stage change, from {@link #RIM_START} ticks in (once the stage change's shockwave has set down whom it
     * threw: the throw lands on ground, and that ground must still be there): every block of each rim column becomes air
     * (arena edits tagged {@link #RIM}, standing with the fight, restored after it), its top falling away into the void.
     * Spared when its batch comes ({@link #breakColumn}): a column somebody stands on or near (within {@link #RIM_SPARE};
     * its own minions are not spared: they may fall), one something hangs on (item frames, paintings: their items would
     * drop into the void). A column near where a creature in the air will come down ({@link #RIM_LAND_SPARE}) waits for
     * the last batch, and is spared if that still holds then. Refused columns (config, mob griefing, claims) become nebula
     * rifts ({@link #startRifts}). On ground with no void edge they open on a ring of that ground instead
     * ({@link #riftRing}, B2b); with no ground at home nothing happens.
     */
    private void breakRim() {
        List<BlockPos> cols = rimColumns();
        if (cols.isEmpty()) {
            // No void edge within reach (a flat arena, the Trial's colosseum): the rifts open on a ring of the ground (B2b).
            // The ring ignores arena().allowed() on purpose: rifts are hazards, not arena edits, so they open with arena
            // changes off, mob griefing off or under a claim as well.
            List<BlockPos> ring = riftRing();
            if (ring.isEmpty()) return; // no ground at home either: nothing happens, as before
            hint("nebula_rifts"); // nothing breaks away here: the rifts open in the floor (coordinator answer 2)
            setRifts(ring);
            return;
        }
        hint("island_edge");
        if (!arena().allowed()) {
            setRifts(cols);
            return;
        }
        BlockPos h = home();
        cols.sort(Comparator.comparingDouble(p -> Math.atan2(p.getZ() - h.getZ(), p.getX() - h.getX())));
        int per = Math.max(1, (int) Math.ceil(cols.size() / (double) RIM_BATCHES));
        List<BlockPos> refused = new ArrayList<>(), waiting = new ArrayList<>();
        for (int b = 0; b * per < cols.size(); b++) {
            List<BlockPos> batch = new ArrayList<>(cols.subList(b * per, Math.min(cols.size(), (b + 1) * per)));
            boolean last = (b + 1) * per >= cols.size();
            laterUnlessDead(RIM_START + b * RIM_BATCH_GAP, () -> {
                List<BlockPos> todo = new ArrayList<>(batch);
                if (last) {
                    todo.addAll(waiting);
                    waiting.clear();
                }
                List<LivingEntity> airborne = airborne();
                Set<BlockPos> held = hangingSupports();
                List<BlockPos> broke = new ArrayList<>();
                for (BlockPos top : todo) {
                    Crumble c = breakColumn(top, airborne, held);
                    if (c == Crumble.REFUSED) refused.add(top);
                    else if (c == Crumble.LANDING && !last) waiting.add(top);
                    else if (c == Crumble.BROKE) broke.add(top);
                }
                rimRock(broke);
                playSound(SoundEvents.DEEPSLATE_BREAK, 2f, 0.6f);
                if (last && !refused.isEmpty()) setRifts(refused);
            });
        }
    }

    /** How far below the rim its falling rock's floor lies (out of sight in the void: the rock fades as it falls). */
    public static final double RIM_FALL = 90;
    /**
     * How long the rim's rock tumbles before it has faded: tossed up over the rim first ({@link #RIM_TOSS}), it falls
     * past the island's foot as the title card goes (it fell under the card, 44 ticks, from 16 to 28 ticks in).
     */
    public static final int RIM_ROCK_TICKS = 66;
    /** How high the rim's rock is tossed up as it breaks away (each piece's arc tops out 0.55 to 1.15 times this). */
    public static final double RIM_TOSS = 3;

    /**
     * The rock of one batch's broken columns breaking away and tumbling down into the void: the batch (round home, in
     * order) in at most {@link #RIM_ROCK_GROUPS} groups, one debris each from the group's middle, its pieces landing far
     * below over the group's stretch (four a column, at most 40): at most 21 effects for the whole rim, within the clients'
     * cap of effects a boss.
     */
    private void rimRock(List<BlockPos> broke) {
        if (broke.isEmpty()) return;
        int groups = Math.min(RIM_ROCK_GROUPS, broke.size()), per = (int) Math.ceil(broke.size() / (double) groups);
        for (int g = 0; g * per < broke.size(); g++) {
            List<BlockPos> part = broke.subList(g * per, Math.min(broke.size(), (g + 1) * per));
            double x = 0, y = 0, z = 0;
            for (BlockPos p : part) {
                x += p.getX() + 0.5;
                y += p.getY();
                z += p.getZ() + 0.5;
            }
            Vec3 mid = new Vec3(x / part.size(), y / part.size(), z / part.size());
            double spread = 1;
            for (BlockPos p : part) spread = Math.max(spread, Math.hypot(p.getX() + 0.5 - mid.x, p.getZ() + 0.5 - mid.z));
            fx(Fx2.debris(mid.add(0, 0.5, 0), mid.subtract(0, RIM_FALL, 0), spread + 2.5, Fx2.Piece.ROCK, RIM_ROCK_TICKS)
                    .count(Math.min(40, 4 * part.size())).height(RIM_TOSS).inner(0.45));
        }
    }

    /** What became of a rim column when its batch came. */
    private enum Crumble { BROKE, SPARED, LANDING, REFUSED }

    /**
     * Breaks one rim column away, top down, unless it is spared: somebody stands on or near it (within
     * {@link #RIM_SPARE}), something hangs on one of its blocks ({@code held}), or one of the {@code airborne} comes down
     * within {@link #RIM_LAND_SPARE} of it (LANDING: tried again on the last batch). REFUSED if the arena refused its top.
     * The top block falls away into the void.
     */
    private Crumble breakColumn(BlockPos top, List<LivingEntity> airborne, Set<BlockPos> held) {
        AABB near = new AABB(top.getX() - RIM_SPARE, top.getY() - 1, top.getZ() - RIM_SPARE,
                top.getX() + 1 + RIM_SPARE, top.getY() + 5, top.getZ() + 1 + RIM_SPARE);
        if (!level().getEntitiesOfClass(LivingEntity.class, near, e -> e.isAlive() && !isAlly(e)).isEmpty()) return Crumble.SPARED;
        BlockPos.MutableBlockPos q = top.mutable();
        for (int k = 0; k < RIM_MAX_THICK && solid(q); k++, q.move(0, -1, 0)) if (held.contains(q.immutable())) return Crumble.SPARED;
        if (landsNear(top, airborne)) return Crumble.LANDING;
        ArenaEdits.Group group = arena().group(RIM, ArenaEditData.FOREVER);
        BlockState topState = level().getBlockState(top);
        BlockPos.MutableBlockPos p = top.mutable();
        for (int k = 0; k < RIM_MAX_THICK && solid(p); k++, p.move(0, -1, 0)) {
            if (!group.set(p.immutable(), Blocks.AIR.defaultBlockState())) {
                if (k == 0) return Crumble.REFUSED;
                break;
            }
        }
        Vec3 c = Vec3.atBottomCenterOf(top); // its rock falls away with its batch's (rimRock)
        sl().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, topState), c.x, c.y + 0.5, c.z, 3, 0.4, 0.3, 0.4, 0.05);
        return Crumble.BROKE;
    }

    /**
     * The creatures in the air round home now (thrown, jumping, falling), whose landing the rim waits for: alive, none of
     * its own, no spectator; not standing, swimming, flying (creative-style, an elytra, no gravity) or levitating.
     */
    private List<LivingEntity> airborne() {
        AABB around = new AABB(home()).inflate(RIM_SCAN + 24, 48, RIM_SCAN + 24);
        return level().getEntitiesOfClass(LivingEntity.class, around, e -> e.isAlive() && !isAlly(e) && !e.isSpectator()
                && !e.onGround() && !e.isInWater() && !e.isNoGravity() && !e.isFallFlying() && !e.hasEffect(MobEffects.LEVITATION)
                && walks(e));
    }

    /**
     * Whether {@code e} is a walker the rim waits for when it is in the air: a player not in creative-style flight, or a
     * mob that walks (its navigation a ground one). Not a flier, whose "fall" would be no fall at all: bees, parrots,
     * allays (flying navigation), phantoms and ghasts ({@link FlyingMob}, a ground navigation of the default kind), bats
     * and vexes (their own flight, a default navigation), nor what is no mob (an armor stand).
     */
    private static boolean walks(LivingEntity e) {
        if (e instanceof Player p) return !p.getAbilities().flying;
        return e instanceof Mob m && m.getNavigation() instanceof GroundPathNavigation
                && !(e instanceof FlyingMob) && !(e instanceof FlyingAnimal) && !(e instanceof Bat) && !(e instanceof Vex);
    }

    /** Whether one of the {@code airborne} comes down ({@link #landing}, on the column top's level) within {@link #RIM_LAND_SPARE} of it. */
    private static boolean landsNear(BlockPos top, List<LivingEntity> airborne) {
        double cx = top.getX() + 0.5, cz = top.getZ() + 0.5;
        for (LivingEntity e : airborne) {
            Vec3 at = landing(e, top.getY() + 1);
            if (at != null && Math.hypot(at.x - cx, at.z - cz) <= RIM_LAND_SPARE) return true;
        }
        return false;
    }

    /**
     * The blocks things hang on round home: behind an item frame or a painting (all the blocks its back covers, as
     * vanilla's survival check reads them), a leash knot's fence. A rim column holding one is spared.
     */
    private Set<BlockPos> hangingSupports() {
        Set<BlockPos> out = new HashSet<>();
        int reach = RIM_SCAN + RIM_WIDTH + 4;
        for (BlockAttachedEntity e : level().getEntitiesOfClass(BlockAttachedEntity.class, new AABB(home()).inflate(reach, RIM_MAX_THICK + 8, reach))) {
            if (e instanceof HangingEntity hanging) {
                Direction d = hanging.getDirection();
                AABB back = e.getBoundingBox().move(-d.getStepX() * 0.5, -d.getStepY() * 0.5, -d.getStepZ() * 0.5).deflate(1.0E-7);
                BlockPos.betweenClosedStream(back).forEach(p -> out.add(p.immutable()));
            } else {
                out.add(e.getPos());
            }
        }
        return out;
    }

    /** Whether a block is something to stand on (a collision shape, no fluid). */
    private boolean solid(BlockPos p) {
        BlockState s = level().getBlockState(p);
        return !s.getCollisionShape(level(), p).isEmpty() && s.getFluidState().isEmpty();
    }

    /** The top block of a column within {@code dy} of {@code y} (scanning down from y + 3), or null. */
    private BlockPos topAt(int x, int z, int y) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y + 3, z);
        for (int k = 0; k <= 7; k++, p.move(0, -1, 0)) if (solid(p)) return p.immutable();
        return null;
    }

    /** Whether a column is void: nothing to stand on from {@code y + 3} down to {@link #VOID_DEPTH} below {@code y}. */
    private boolean voidAt(int x, int z, int y) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y + 3, z);
        for (int k = 0; k <= VOID_DEPTH + 3; k++, p.move(0, -1, 0)) if (solid(p)) return false;
        return true;
    }

    /**
     * The rim of the island round home: the top blocks of the columns within {@link #RIM_SCAN} of home and more than
     * {@link #RIM_KEEP_CENTRE} from it, whose top lies near the island's level, whose island under the top is
     * {@link #RIM_MIN_THICK} to {@link #RIM_MAX_THICK} blocks thick with air under it (an island, never a cliff or a thin
     * bridge), and that lie within {@link #RIM_WIDTH} of a void column. Empty without ground at home.
     */
    public List<BlockPos> rimColumns() {
        List<BlockPos> out = new ArrayList<>();
        BlockPos h = home();
        BlockPos homeTop = topAt(h.getX(), h.getZ(), h.getY());
        if (homeTop == null) {
            double y = ZoneGround.groundY(level(), h.getX(), h.getZ(), h.getY(), 16);
            if (Double.isNaN(y)) return out;
            homeTop = BlockPos.containing(h.getX(), y - 0.5, h.getZ());
        }
        int y0 = homeTop.getY(), n = RIM_SCAN + RIM_WIDTH, size = 2 * n + 1;
        boolean[] open = new boolean[size * size];
        for (int dx = -n; dx <= n; dx++) {
            for (int dz = -n; dz <= n; dz++) open[(dx + n) * size + dz + n] = voidAt(h.getX() + dx, h.getZ() + dz, y0);
        }
        for (int dx = -RIM_SCAN; dx <= RIM_SCAN; dx++) {
            for (int dz = -RIM_SCAN; dz <= RIM_SCAN; dz++) {
                double r2 = dx * dx + dz * dz;
                if (r2 > RIM_SCAN * RIM_SCAN || r2 <= RIM_KEEP_CENTRE * RIM_KEEP_CENTRE || open[(dx + n) * size + dz + n]) continue;
                boolean edge = false;
                for (int ex = -RIM_WIDTH; ex <= RIM_WIDTH && !edge; ex++) {
                    for (int ez = -RIM_WIDTH; ez <= RIM_WIDTH && !edge; ez++) {
                        if (ex * ex + ez * ez <= RIM_WIDTH * RIM_WIDTH && open[(dx + ex + n) * size + dz + ez + n]) edge = true;
                    }
                }
                if (!edge) continue;
                BlockPos top = topAt(h.getX() + dx, h.getZ() + dz, y0);
                if (top == null || Math.abs(top.getY() - y0) > 3) continue;
                int thick = 0;
                BlockPos.MutableBlockPos p = top.mutable();
                while (thick <= RIM_MAX_THICK && solid(p)) {
                    thick++;
                    p.move(0, -1, 0);
                }
                if (thick >= RIM_MIN_THICK && thick <= RIM_MAX_THICK) out.add(top);
            }
        }
        return out;
    }

    /**
     * Where no rim breaks (B2b, decision A2: a flat arena, the Trial's colosseum, any ground without a void edge within
     * reach): {@link #RIFTS_MAX} spots on the ground round home, one at the middle of each stretch of the rim
     * ({@link #setRifts} picks one per stretch), each the ground top nearest {@link #RIFT_RING} blocks out
     * ({@link #RIFT_RING_ORDER}) that its ray from home reaches over level ground: every column from home out to it within
     * {@link #RIFT_RING_STEP} of home's ground (a gap, a step, a wall or a pillar on the way stops the ray, so the ring
     * stays on the ground home stands on: never another GameTest's floor beyond a gap, never the bench's barrier wall).
     * Rays are sampled one block at a time: a void line one block wide on a diagonal can be crossed, and an obstacle one
     * block high is within the tolerance, so a spot can land on top of it; acceptable in an arena.
     * Empty without ground at home. Public: a GameTest hook.
     */
    public List<BlockPos> riftRing() {
        List<BlockPos> out = new ArrayList<>();
        BlockPos h = home();
        BlockPos homeTop = topAt(h.getX(), h.getZ(), h.getY());
        if (homeTop == null) {
            double y = ZoneGround.groundY(level(), h.getX(), h.getZ(), h.getY(), 16);
            if (Double.isNaN(y)) return out;
            homeTop = BlockPos.containing(h.getX(), y - 0.5, h.getZ());
        }
        int y0 = homeTop.getY();
        for (int k = 0; k < RIFTS_MAX; k++) {
            double a = -Math.PI + (k + 0.5) * 2 * Math.PI / RIFTS_MAX;
            int reach = 0; // how far out the ground stays level along this ray
            for (int r = 1; r <= RIFT_RING_MAX; r++) {
                BlockPos t = topAt(h.getX() + (int) Math.round(Math.cos(a) * r), h.getZ() + (int) Math.round(Math.sin(a) * r), y0);
                if (t == null || Math.abs(t.getY() - y0) > RIFT_RING_STEP) break;
                reach = r;
            }
            for (int r : RIFT_RING_ORDER) {
                if (r > reach) continue;
                out.add(topAt(h.getX() + (int) Math.round(Math.cos(a) * r), h.getZ() + (int) Math.round(Math.sin(a) * r), y0));
                break;
            }
        }
        return out;
    }

    /**
     * A refused rim's stand-in: up to {@link #RIFTS_MAX} nebula rifts on it, one per stretch of the rim round home (the
     * refused column nearest the middle of each), saved, and shown as hazards ({@link #startRifts}).
     */
    private void setRifts(List<BlockPos> refused) {
        BlockPos h = home();
        List<BlockPos> chosen = new ArrayList<>();
        for (int k = 0; k < RIFTS_MAX; k++) {
            double mid = -Math.PI + (k + 0.5) * 2 * Math.PI / RIFTS_MAX, half = Math.PI / RIFTS_MAX;
            BlockPos best = null;
            double bestOff = Double.MAX_VALUE;
            for (BlockPos p : refused) {
                double a = Math.atan2(p.getZ() - h.getZ(), p.getX() - h.getX());
                double off = Math.abs(Mth.wrapDegrees(Math.toDegrees(a - mid)));
                if (off <= Math.toDegrees(half) && off < bestOff) {
                    best = p;
                    bestOff = off;
                }
            }
            if (best != null) chosen.add(best);
        }
        riftSpots.clear();
        riftSpots.addAll(chosen);
        startRifts();
    }

    /**
     * The rifts: a steady zone on each spot that strikes ({@link #RIFT_DAMAGE}) whoever stands in it every
     * {@link #RIFT_EVERY} ticks, never during a scene (the stage change deals no damage); each lasts
     * {@link #riftTicks()} and is started again from {@link #passiveTick} while stage 3 lasts (also after a reload).
     * A rift's zone already on its spot goes first (trap 11): after a chunk unload that kept the zones' chunks loaded,
     * the old leviathan's zones stay on (an unload calls no remove()), and the reloaded one would show each rift twice.
     */
    private void startRifts() {
        rifts.forEach(Hazard::discard);
        rifts.clear();
        riftFx.forEach(Fx2.Handle::stop);
        riftFx.clear();
        int ticks = riftTicks();
        for (BlockPos p : riftSpots) {
            Vec3 at = Vec3.atBottomCenterOf(p.above());
            riftFx.add(fx(riftSpec(at, ticks))); // a swirl of nebula sinking into the rift for its whole time (late joiners get it)
            for (WarningZone old : level().getEntitiesOfClass(WarningZone.class, new AABB(at, at).inflate(0.5),
                    z -> z.isSteady() && z.shape() == Telegraph.Shape.CIRCLE && Math.abs(z.size() - RIFT_RADIUS) < 1e-3
                            && z.position().distanceToSqr(at) < 1e-4)) {
                old.discard();
            }
            rifts.add(Hazard.start(this, Telegraph.circle(at, RIFT_RADIUS), ticks, RIFT_EVERY, e -> {
                if (inScene()) return;
                strikeHazard(e, RIFT_DAMAGE);
            }));
        }
    }

    /** A rift's swirl: a small whirlpool of nebula on its circle for its whole time at tier I. */
    public static Fx2.Spec riftSpec(Vec3 at) {
        return riftSpec(at, RIFT_TICKS);
    }

    /** A rift's swirl on its circle for {@code ticks}. */
    public static Fx2.Spec riftSpec(Vec3 at, int ticks) {
        return Fx2.whirlpool(at, RIFT_RADIUS, ticks).material(Fx2.Material.NEBULA);
    }

    /** Ticks a nebula rift lasts before it is renewed ({@link #RIFT_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int riftTicks() {
        return hazardTicks(RIFT_TICKS);
    }

    /** The rifts of a refused rim now (their spots): a GameTest hook. */
    public List<BlockPos> riftSpots() {
        return List.copyOf(riftSpots);
    }

    // ------------------------------------------------------------------ passive, stage changes

    /** A refused rim's rifts, started again when their time is up (also after a reload) while stage 3 lasts. */
    @Override
    protected void passiveTick(LivingEntity target) {
        super.passiveTick(target);
        if (!(level() instanceof ServerLevel) || riftSpots.isEmpty() || tickCount % 20 != 0) return;
        if (phase() < 2) return;
        if (rifts.isEmpty() || rifts.stream().allMatch(Hazard::gone)) startRifts();
    }

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. A puff of nebula as it coils in, then its
     * star-pattern scales flare in step with the clip ({@link #phaseFlare}: starlight along its whole body); as stage 3
     * begins, the island's edge breaks away ({@link #breakRim}).
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        // laterUnlessDead: a stage change's own effect (the scene ends no attack it could belong to).
        laterUnlessDead(phaseFlare(), this::flare);
        if (phase == 2) breakRim();
    }


    /**
     * The leviathan's own burst as a stage change begins, in place of the framework's ground ring: a ring of nebula
     * racing out over the ground under it ({@code Fx2.SPREAD}) as far as the shockwave pushes, low under it, so it never
     * hides the leviathan above the title card.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 c = lowGround(position(), getY());
        double r = SHOCKWAVE_RADIUS + getBbWidth() / 2;
        fx(StarFx.stageRing(c, r, 1.8, Fx2.Material.NEBULA, 0));
        playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.5f, 0.6f);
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

    /** Its head (model pixels, rest pose), and its body's middle line, head to tail (each part's middle, rest pose). */
    public static final Vec3 HEAD_AT = new Vec3(0, 25.5, -18);
    public static final List<Vec3> SPINE = List.of(new Vec3(0, 15, 10), new Vec3(-0.5, 14.2, 23.4), new Vec3(-1.8, 12.3, 33.6),
            new Vec3(-3.4, 10.2, 43.3), new Vec3(-4.1, 9.5, 52.6), new Vec3(-3.1, 10.4, 61.5), new Vec3(-0.9, 12.1, 69.5),
            new Vec3(1.3, 13.1, 77.1), new Vec3(1.9, 12.9, 84.4), new Vec3(0.5, 13, 91.1));

    /**
     * Ticks of the "intro" clip (nebula_leviathan_anims.py reads them from the timings export): it lies coiled in the
     * rift that opens behind it as the intro begins ({@link #RIFT_OPEN} ticks to open), uncoils out of it from
     * {@link #INTRO_UNCOIL}, the rift closes from {@link #INTRO_CLOSE} (gone {@link #RIFT_SHUT} ticks later, before
     * the veterans' 40-tick intro ends), and it roars on {@link #INTRO_ROAR}.
     */
    public static final int INTRO_UNCOIL = 12, INTRO_CLOSE = 28, INTRO_ROAR = 60;
    public static final int RIFT_OPEN = 8, RIFT_SHUT = 5;
    /** The rift: how far behind it (blocks), how high over its feet, how wide each of its plates is. */
    public static final double RIFT_BACK = 3.6, RIFT_UP = 1.0;
    public static final float RIFT_SIZE = 4.4f;
    /** The rift (an Fx vortex) while it is open, else {@link Fx2.Handle#NONE}: it ends with the leviathan. */
    private Fx2.Handle rift = Fx2.Handle.NONE;

    /** Intro tick on which it starts to uncoil: the clip's {@link #INTRO_UNCOIL}, shown {@link #clipLag()} ticks behind the scene. */
    public int introUncoil() {
        return sceneTickOf(BossScene.INTRO, INTRO_UNCOIL);
    }

    /** Intro tick on which the rift starts to close; it is gone {@link #RIFT_SHUT} ticks later. */
    public int introClose() {
        return sceneTickOf(BossScene.INTRO, INTRO_CLOSE);
    }

    /** The rift now (NONE before the intro and once it closed; check {@code running()}): a GameTest hook. */
    public Fx2.Handle rift() {
        return rift;
    }

    /**
     * The intro: a nebula rift opens behind it (a dark twelve-pointed star of Fx displays rimmed with purple light,
     * upright, facing the way it faces), out of which it uncoils on {@link #introUncoil()}, in step with the clip
     * ({@link #sceneTickOf}); the rift closes behind it from {@link #introClose()}, well before the veterans' 40-tick intro
     * ends. Nothing comes toward the players watching or across the title card under it. laterUnlessRemoved: a leviathan
     * killed mid-intro still finishes its rift; the displays have lifetimes of their own and go with the leviathan
     * ({@link #remove}).
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        Fx2.Handle opened = fx(riftSpec());
        rift = opened;
        Vec3 rc = riftCentre();
        playSound(SoundEvents.PORTAL_TRIGGER, 1.2f, 1.6f);
        laterUnlessRemoved(introUncoil(), () -> {
            // it uncoils out of the rift: star shards shaken off its head
            Vec3 c = modelPoint(HEAD_AT);
            fx(Fx2.debris(c, lowGround(c, getY()), 2.2, Fx2.Piece.STAR, 26).count(8).height(0.8));
            playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.6f);
        });
        laterUnlessRemoved(introClose(), () -> {
            Vec3 c = riftCentre();
            playSound(SoundEvents.PORTAL_TRAVEL, 0.5f, 1.8f);
        });
        laterUnlessRemoved(introClose() + RIFT_SHUT + 1, () -> {
            if (rift == opened) rift = Fx2.Handle.NONE;
        });
        laterUnlessRemoved(sceneTickOf(BossScene.INTRO, INTRO_ROAR), () -> playSound(SoundEvents.ENDER_DRAGON_GROWL, 3f, 0.7f));
    }

    /** The rift's middle: {@link #RIFT_BACK} behind it, {@link #RIFT_UP} over its feet. */
    private Vec3 riftCentre() {
        Vec3 back = Vec3.directionFromRotation(0, yBodyRot).reverse();
        return position().add(back.scale(RIFT_BACK * stageSize())).add(0, RIFT_UP, 0);
    }

    /**
     * The rift: a vortex of nebula standing upright {@link #RIFT_BACK} behind it, facing the way it faces (a funnel lying
     * on its side, barely deep: a spinning disc of nebula with a dark eye), {@link #RIFT_SIZE} across; it opens as the
     * intro begins and closes into its eye after {@link #introClose()} (a funnel opens and closes over a fifth of its
     * life), gone {@link #RIFT_SHUT} ticks later. An effect of the leviathan: it ends with it.
     */
    private Fx2.Spec riftSpec() {
        Vec3 c = riftCentre();
        Vec3 face = Vec3.directionFromRotation(0, yBodyRot);
        double r = RIFT_SIZE * stageSize() / 2;
        return Fx2.funnelAlong(c.subtract(face.scale(0.3)), c.add(face.scale(0.5)), r, introClose() + RIFT_SHUT).inner(r * 0.18)
                .material(Fx2.Material.NEBULA);
    }

    /** The rift goes with the leviathan (discarded or killed mid-intro): its effects end with it ({@code CelestialBoss}). */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) rift = Fx2.Handle.NONE;
        super.remove(reason);
    }

    /** Tick of the "phase2"/"phase3" clips on which its star-pattern scales flare. */
    public static final int PHASE_FLARE = 16;

    /** TRANSITION tick of the flare: the clip's {@link #PHASE_FLARE} at the stage change's speed, behind by its lag. */
    public int phaseFlare() {
        return sceneTickOf(BossScene.TRANSITION, PHASE_FLARE);
    }

    /** How many flares and death bursts of stardust it has made (effects a test cannot see otherwise): GameTest hooks. */
    private int flares, dustBursts;

    public int flares() {
        return flares;
    }

    public int dustBursts() {
        return dustBursts;
    }

    /** The flare: starlight along its whole body, head to tail, as its scales blaze up; small and close to it. */
    private void flare() {
        flares++;
        // its scales blaze up: star shards shed along its whole body, head to tail, a little starlight
        for (int k = 0; k < SPINE.size(); k++) {
            Vec3 p = modelPoint(SPINE.get(k));
            if (k % 2 == 0) fx(Fx2.debris(p, p.subtract(0, 3, 0), 1.4, Fx2.Piece.STAR, 24).count(4).height(1.2));
        }
        Vec3 h = modelPoint(HEAD_AT);
        fx(Fx2.debris(h, h.subtract(0, 3, 0), 1.6, Fx2.Piece.STAR, 24).count(6).height(1.4));
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3f, 0.6f);
        playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 1.4f);
    }

    /**
     * Ticks of the "death" clip (nebula_leviathan_anims.py reads them from the timings export): the blow, the moment it
     * goes slack after its death throes, and each part of it unravelling into stardust, tail first ({@link #DEATH_PARTS}:
     * the tail with its fan, seg8 ... seg1, then its body with its head), each shrinking away over
     * {@link #DEATH_SHRINK} ticks from its beat.
     */
    public static final int DEATH_BLOW = 2, DEATH_SLACK = 70, DEATH_SHRINK = 4;
    public static final List<Integer> DEATH_UNRAVEL = List.of(82, 85, 88, 91, 94, 97, 100, 103, 106, 110);
    public static final List<String> DEATH_PARTS = List.of("tail", "seg8", "seg7", "seg6", "seg5", "seg4", "seg3", "seg2", "seg1", "body");
    /**
     * Where each part's middle is as it unravels (model pixels; the clip puts them there, points dust_0 to dust_9 of the
     * timings export, asserted by the anim script): the slack body hanging in a loose curve, tail first.
     */
    public static final List<Vec3> DEATH_DUST = List.of(new Vec3(4.9, 3.1, 89.4), new Vec3(6.9, 1.0, 83.0), new Vec3(6.9, -0.2, 75.7),
            new Vec3(5.2, -2.1, 68.1), new Vec3(2.6, -4.1, 60.3), new Vec3(0.4, -5.1, 51.7), new Vec3(-0.7, -3.9, 42.4),
            new Vec3(-0.8, -0.9, 32.9), new Vec3(-0.5, 2.7, 23.1), new Vec3(0, 6.0, 10.0));
    /** Where its head is as it goes with its body, the last part (model pixels; point death_head, asserted the same way). */
    public static final Vec3 DEATH_HEAD = new Vec3(2.9, 24.8, -12.6);
    /**
     * Room its slack body needs under it (blocks): a leviathan dying lower (after its devour, over its tide) rises
     * {@link #DEATH_RISE} blocks a tick until it has this much air under it (or it goes slack), so its sagging body never
     * sinks into the ground.
     */
    public static final double DEATH_ROOM = 2.0, DEATH_RISE = 0.2;

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body), each effect on the tick the
     * clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too: a puff of nebula from its head as the
     * blow lands; a low moan as it goes slack; as each part unravels, tail first, a burst of stardust from it that drifts
     * down onto the island under it, its head the last and largest. Until it goes slack it keeps {@link #DEATH_ROOM} of
     * air under it (not while it rises out of the ground it died in). Nothing of it pushes; its drops land where the
     * base's {@link #safeDropSpot} puts them (over the void: at the nearest recipient on ground, else on its home's ground).
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // The beats' scene ticks, worked out once as the death begins (also for a leviathan loaded mid-death): the scene's
        // speed is fixed for the whole scene, so they never change.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (!surfacing) {
            boolean rise = deathTime < beats.slack() && BossAi.heightAboveGround(this) < DEATH_ROOM;
            setDeltaMovement(0, rise ? DEATH_RISE : 0, 0);
        }
        if (deathTime == beats.blow()) {
            Vec3 h = modelPoint(HEAD_AT);
            fx(Fx2.dome(h.subtract(0, 0.9, 0), 0.9, 8).height(0.9).with(Fx2.SPHERE).material(Fx2.Material.NEBULA)); // a puff of nebula
            playSound(SoundEvents.ENDER_DRAGON_HURT, 3f, 0.6f);
        }
        if (deathTime == beats.slack()) playSound(SoundEvents.ELDER_GUARDIAN_DEATH, 2f, 0.6f);
        for (int k = 0; k < beats.unravel().length; k++) {
            if (deathTime != beats.unravel()[k]) continue;
            boolean last = k == beats.unravel().length - 1;
            dustBursts++;
            stardust(sl, modelPoint(DEATH_DUST.get(k)), last ? 2 : 1);
            if (last) stardust(sl, modelPoint(DEATH_HEAD), 2);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 0.6f + 0.08f * k);
            if (last) playSound(SoundEvents.BEACON_DEACTIVATE, 2.5f, 0.8f);
        }
    }

    /**
     * A part unravelling into stardust at {@code p}: a puff of nebula, star fragments falling from it onto the ground under
     * it, a cloud of star dust drifting down (its head's the largest), a little starlight.
     */
    private void stardust(ServerLevel sl, Vec3 p, int size) {
        fx(Fx2.dome(p.subtract(0, 0.6 * size, 0), 0.6 * size, 10).height(0.6 * size).with(Fx2.SPHERE).material(Fx2.Material.NEBULA));
        fx(Fx2.debris(p, lowGround(p, p.y), 1.2 * size, Fx2.Piece.STAR, 30).count(3 * size + 2).height(0.6));
        if (size > 1) fx(Fx2.stardust(lowGround(p, p.y), 4, Math.max(3, p.y - lowGround(p, p.y).y + 1.5), 60).density(1.5));
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow, going slack, and each part's
     * unravelling (a tick into its shrinking: the clip's beat + 1, {@link #deathUnravelTicks()}).
     */
    private record DeathBeats(int blow, int slack, int[] unravel) {
        static DeathBeats of(NebulaLeviathan l) {
            return new DeathBeats(l.sceneTickOf(BossScene.DEATH, DEATH_BLOW), l.deathSlackTick(), l.deathUnravelTicks());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The DEATH scene ticks of each part's stardust (the clip's unravel beats + 1), tail first, in either mode. */
    public int[] deathUnravelTicks() {
        int[] out = new int[DEATH_UNRAVEL.size()];
        for (int k = 0; k < out.length; k++) out[k] = sceneTickOf(BossScene.DEATH, DEATH_UNRAVEL.get(k) + 1);
        return out;
    }

    /** The DEATH scene tick on which it goes slack (its rise for room ends there). */
    public int deathSlackTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_SLACK);
    }

    /**
     * The timings the clips are made to beyond each attack's windows (nebula_leviathan_anims.py reads them): the bite's
     * lunge, the breath's pulses, the coil's swoop and squeezes, the tail's turn, the star waves, the burrow's rear,
     * mark and rise, the devour's inhale and sink, the tide's waves and crushes; the moments of the intro, the stage
     * change and the death that the server times its effects to ({@link #onIntro}, {@link #flare}, {@link #deathFx}),
     * and where each part of it is as it unravels.
     */
    @Override
    protected void exportTimings(BossTimings.Extras x) {
        x.point("coil_hover", COIL_HOVER, 0, 0);
        exportStageSize(x);
        for (int k = 0; k < DEATH_DUST.size(); k++) x.point("dust_" + k, DEATH_DUST.get(k));
        x.point("death_head", DEATH_HEAD);
        x.beat("attack.void_bite", "lunge", BITE_LUNGE_FROM);
        x.beat("attack.nebula_breath", "pulses", series(attack("nebula_breath").impactTick(), BREATH_GAP, BREATH_PULSES));
        x.beat("attack.coil", "swoop", COIL_SWOOP_FROM);
        x.beat("attack.coil", "squeezes", series(attack("coil").impactTick(), COIL_GAP, COIL_SQUEEZES));
        x.beat("attack.tail_whip", "turn", TAIL_TURN);
        x.beat("attack.star_rain", "waves", series(attack("star_rain").impactTick(), STAR_STEP, STAR_WAVES));
        int burrow = attack("burrow_dive").impactTick();
        x.beat("attack.burrow_dive", "rear", BURROW_REAR);
        x.beat("attack.burrow_dive", "mark", BURROW_MARK);
        x.beat("attack.burrow_dive", "rise", burrow - BURROW_RISE);
        x.beat("attack.devour", "pull", DEVOUR_PULL_FROM);
        x.beat("attack.devour", "sink", DEVOUR_SINK);
        int tide = attack("gravity_tide").impactTick();
        x.beat("attack.gravity_tide", "waves", series(tide, TIDE_WAVE, TIDE_WAVES));
        x.beat("attack.gravity_tide", "crushes", series(tide + TIDE_WAVE - 1, 2 * TIDE_WAVE, (TIDE_WAVES + 1) / 2));
        x.beat("intro", "uncoil", INTRO_UNCOIL);
        x.beat("intro", "close", INTRO_CLOSE);
        x.beat("intro", "roar", INTRO_ROAR);
        x.beat("phase", "flare", PHASE_FLARE);
        x.beat("death", "blow", DEATH_BLOW);
        x.beat("death", "slack", DEATH_SLACK);
        x.beat("death", "unravel", DEATH_UNRAVEL.stream().mapToInt(Integer::intValue).toArray());
    }

    /** {@code n} ticks from {@code from}, {@code step} apart. */
    private static int[] series(int from, int step, int n) {
        int[] out = new int[n];
        for (int k = 0; k < n; k++) out[k] = from + k * step;
        return out;
    }

    // ------------------------------------------------------------------ AI: the chase, hiding, surfacing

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

    @Override protected double hoverHeight() { return chasing ? CHASE_HOVER : 4; }
    @Override protected double orbitRadius() { return chasing ? CHASE_ORBIT : 12; }
    @Override protected double flySpeed() { return chasing ? CHASE_SPEED : 0.6; }

    /**
     * It rises out of the ground it was left in (a burrow cut short, a reload or a death mid-burrow),
     * {@link #SURFACE_SPEED} blocks a tick through it, until it is back at the level it went under and free. After
     * {@link #SURFACE_LIMIT} ticks (40 blocks: under a mountain) it is set down on the ground at its home instead
     * ({@link #surfaceAtHome}); with no room there either, it rises on until it is free. It never stops inside blocks.
     *
     * <p>And its ambient accent in place of vanilla's particles round it: every {@link StarFx#AMBIENT_EVERY} ticks two
     * small star shards fall from a point along its body (not in its intro, inside its rift; not while it is in the
     * ground; too short to be stored for late joiners).
     */
    @Override
    public void tick() {
        if (StarFx.ambientDue(this) && !burrowing && !surfacing) {
            Vec3 p = modelPoint(SPINE.get(random.nextInt(SPINE.size())));
            fx(Fx2.debris(p, p.subtract(0, 3, 0), 1.2, Fx2.Piece.STAR, 30).count(2).height(0.6).inner(0.12));
        }
        if (!level().isClientSide && surfacing) {
            noPhysics = true;
            setPos(getX(), getY() + SURFACE_SPEED, getZ());
            setDeltaMovement(Vec3.ZERO);
            boolean up = Double.isNaN(surfaceTo) || getY() >= surfaceTo;
            if ((up && level().noCollision(this)) || (++surfaceTicks == SURFACE_LIMIT + 1 && surfaceAtHome())) {
                noPhysics = false;
                surfacing = false;
                surfaceTicks = 0;
                surfaceTo = Double.NaN;
            } else if (surfaceTicks > SURFACE_LIMIT) {
                surfaceTo = Double.NaN;                                         // no room at home: up until free
            }
        }
        super.tick();
    }

    /**
     * Sets it down on the ground at its home ({@code home()}'s ground, looked for 32 blocks down from it), or on the first
     * free spot over that ground within 32 blocks: true if there was room.
     */
    private boolean surfaceAtHome() {
        BlockPos h = home();
        double ground = ZoneGround.groundY(level(), h.getX(), h.getZ(), h.getY(), 32);
        double base = Double.isNaN(ground) ? h.getY() : ground;
        for (int k = 0; k <= 32; k++) {
            Vec3 at = new Vec3(h.getX() + 0.5, base + k, h.getZ() + 0.5);
            if (level().noCollision(this, getDimensions(getPose()).makeBoundingBox(at))) {
                announceBlink(at); // set down at home at once: a blink, not a flight across the arena
                setPos(at);
                return true;
            }
        }
        return false;
    }

    /**
     * A target hiding behind cover: from stage 2 it burrows up under it, through its cover (no arena edit: it swims
     * through the ground), if its burrow can start; else it blinks next to it.
     */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        BossAttack burrow = attack("burrow_dive");
        if (burrow != null && canStart(burrow, target) && startAttackInternal(burrow, target)) return true;
        return teleportNear(target);
    }

    /** {@link #onTargetHidden}, as the hiding rule calls it: a GameTest hook. */
    public boolean answerHidden(LivingEntity target) {
        return onTargetHidden(target);
    }

    /** Its death ends a refused rim's rifts (CelestialBoss.die takes its zones away as well). */
    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (level().isClientSide || !dead) return;
        rifts.forEach(Hazard::discard);
        rifts.clear();
        riftSpots.clear();
        riftFx.clear(); // its effects all ended with the death (CelestialBoss.die)
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (burrowing || surfacing) tag.putDouble("SurfaceTo", burrowing ? burrowLevel + 1 : surfaceTo);
        if (!riftSpots.isEmpty()) tag.putLongArray("Rifts", riftSpots.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        surfacing = tag.contains("SurfaceTo");
        surfaceTo = surfacing ? tag.getDouble("SurfaceTo") : Double.NaN;
        burrowing = false;
        riftSpots.clear();
        for (long l : tag.getLongArray("Rifts")) riftSpots.add(BlockPos.of(l));
    }
}
