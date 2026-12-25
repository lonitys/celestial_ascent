package com.celestialascent.empire;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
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
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import org.jetbrains.annotations.Nullable;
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
 * Ender Colossus (900 HP), the Empire's last war machine, waiting on the Empty Throne, on the 2.0 framework.
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: void_slam (a shockwave round it), ender_beam (a beam from its ender-eye core sweeping a quarter circle
 *       at hip height: leave the wedge or take cover), rift_blink (the gap closer: it steps through a rift behind its
 *       target and slams), portal_ambush (it vanishes and steps out behind the farthest player, grabs and hurls them),
 *       sky_inversion (anti-air: gravity turns on a flier and slams it down, grounded);</li>
 *   <li>stage 2 adds shulker_barrage (homing shulker bullets), healing_crystals (an end crystal on each end stone pillar;
 *       each mends 1 % of its health a second until broken) and inversion (every player within 16 blocks floats for 2 s,
 *       then is slammed down); the combo rift_ambush chains rift_blink, portal_ambush and void_slam;</li>
 *   <li>stage 3 adds gravity_well (the ultimate: it drags everyone in, lifts and crushes them) and rift_storm (four rifts
 *       open round it and fire shulker bullets for 8 s).</li>
 * </ul>
 * Its arena: as stage 2 begins three end stone pillars rise around it (saved arena edits tagged {@link #PILLARS}); the
 * healing crystals stand on them, and a pillar whose crystal is broken sinks again (stage 3 raises the sunk ones). A
 * pillar the arena refuses (arena changes off, mob griefing, claims) leaves its crystal floating over a marked spot. Its
 * guards (Sentinel Constructs, minor bosses with no scenes) step out of rifts during each stage change, as in 1.x, and
 * die with it (no loot, no XP); its minions are Riftlings. A hidden target is answered with rift_blink, or a plain rift to its side.
 *
 * <p>Its arena is The End: every spot it steps to, every guard and every pillar needs ground under it (no-ground fallback:
 * that spot is left out, rule 4.8). Its legs hang from "body": the flinch tilts the torso. Every effect spares its own
 * minions and its guards (the framework's {@code enemiesIn}; its bullets are its own business, {@link #bulletHit}).
 *
 * <p>It has the full 2.0 animation set ({@link #fullAnimationSet}, tools/art/bosses/ender_colossus_anims.py, made to the
 * timings it exports, {@link #exportTimings}): it climbs out of an End portal in its intro ({@link #onIntro}), the void
 * surges through it at each stage change, and in its death it breaks apart and collapses into the void
 * ({@link #deathFx}); each effect on its clip's beat ({@link #sceneTickOf}), in both scene modes.
 */
public class EnderColossus extends CelestialBoss {
    // ---- void_slam ----
    public static final double SLAM_RADIUS = 6.5;
    /**
     * How high the void slam's and the crush's shells rise (blocks), and the least height a shell of void is drawn as a rim
     * from (lower, from a player's eyes it is edge-on all over).
     */
    public static final double SLAM_SHELL = 3.0, CRUSH_SHELL = 3.2, RIM_FROM = 2.4;
    public static final float SLAM_DAMAGE = 18;
    private static final int SLAM_WINDUP = 18;

    // ---- ender_beam ----
    /** ender_beam: its reach, the arc it sweeps (degrees, centred on its target) and its damage, once per creature. */
    public static final double BEAM_REACH = 24;
    public static final float BEAM_ARC = 90, BEAM_DAMAGE = 10;
    /** Height of the beam above its feet where it runs along the ground (hip height: jumping does not clear it). */
    public static final double BEAM_HEIGHT = 1.0;
    private static final int BEAM_WINDUP = 11, BEAM_ACTIVE = 32;

    // ---- rift_blink and portal_ambush ----
    /** rift_blink: how far behind its target it steps out, the slam's radius there and its damage. */
    public static final double BLINK_BEHIND = 3.0, BLINK_RADIUS = 4.5;
    public static final float BLINK_DAMAGE = 15;
    /** The windup tick on which it steps through the rift (its slam lands on the impact, BLINK_WINDUP). */
    public static final int BLINK_AT = 12;
    private static final int BLINK_WINDUP = 16;
    /** portal_ambush: how far behind the farthest player it steps out, the grab's reach (its zone) and damage. */
    public static final double AMBUSH_BEHIND = 2.5, AMBUSH_REACH = 3.5;
    public static final float AMBUSH_DAMAGE = 12;
    /**
     * The windup tick on which it steps out of the rift, the ticks it holds its victim before the throw, and the last
     * ticks of that hold over which it turns until its right side faces home (the clip flings the victim to its right).
     */
    public static final int AMBUSH_AT = 10, AMBUSH_HOLD = 20, AMBUSH_TURN = 10;
    private static final int AMBUSH_WINDUP = 24;
    /** Where it holds its victim (model pixels: -z its front, -x its right): before its chest, in its right fist. */
    public static final Vec3 AMBUSH_GRIP = new Vec3(-6, 56, -26);
    /**
     * The throw: at most {@link #THROW_DIST} blocks toward its home, landing on ground (a block shorter at a time over a
     * gap; none on the way: let go at its feet). Its upward speed, and its horizontal speed at most; the horizontal speed
     * is worked out from the flight ({@link #throwSpeed}, vanilla's air movement with {@link SafePush}'s numbers).
     */
    public static final double THROW_DIST = 6;
    private static final double THROW_LIFT = 0.45, THROW_MAX_SPEED = 1.0;

    // ---- bullets: shulker_barrage and rift_storm ----
    /**
     * Its shulker bullets: damage (a vanilla bullet's 4), levitation on a hit (ticks; vanilla's 200 floated a player
     * 9 blocks up), and the fewest ticks between two bullets that land on one creature. A bullet that reaches a creature
     * sooner bursts on it without effect: slow homing bullets from several rifts arrive at random gaps, and a creature
     * takes at most one bullet of the Colossus's every {@link #BULLET_GAP} ticks, each in full (past the immunity).
     */
    public static final float BULLET_DAMAGE = 4;
    public static final int BULLET_LEVITATION = 30, BULLET_GAP = 12;
    /**
     * Ticks a creature a bullet lifted stays down after its lift before a bullet lifts it again (B1 balance: no
     * levitation chains in rift_storm; the bullet still hurts). Two bullet gaps. A creature already levitating from
     * any source is not lifted either (its hit starts the rest). It holds for every bullet of the
     * Colossus (rift_storm and shulker_barrage alike: both fire through {@link #bulletHit}).
     */
    public static final int LEVITATION_REST = 2 * BULLET_GAP;

    /** Whether a bullet landing at {@code now} may lift a creature last lifted at {@code lastLift} (null: never). */
    public static boolean liftsAgain(Long lastLift, long now) {
        return lastLift == null || now - lastLift >= BULLET_LEVITATION + LEVITATION_REST;
    }
    /** shulker_barrage: shots, ticks between two, and the fewest ticks between two shots at one creature. */
    public static final int BARRAGE_SHOTS = 5, BARRAGE_EVERY = 6;
    private static final int BARRAGE_WINDUP = 12;
    /** rift_storm: rifts, how far out and how high they open, how long they fire, and each rift's ticks between shots. */
    public static final int RIFTS = 4, RIFT_TICKS = 160, RIFT_EVERY = 64;
    public static final double RIFT_RADIUS = 7, RIFT_HEIGHT = 4, RIFT_REACH = 24;
    private static final int RIFT_WINDUP = 20;

    // ---- healing crystals and their pillars ----
    /** The arena-edit tag of the end stone pillars. */
    public static final String PILLARS = "crystal_pillars";
    /** Pillars (and crystals), how far out they stand, how many blocks each, ticks between its rows. */
    public static final int PILLAR_COUNT = 3, PILLAR_HEIGHT = 3, PILLAR_ROW_DELAY = 3;
    public static final double PILLAR_RADIUS = 10;
    /**
     * Each crystal mends this share of its max health without the per-player bonus ({@link CelestialBoss#healBase()})
     * every {@link #CRYSTAL_HEAL_EVERY} ticks. B1 balance: all crystals, never broken, mend at most a quarter of its health
     * over their life (BALANCE.md).
     */
    public static final float CRYSTAL_HEAL = 0.0025f;
    public static final int CRYSTAL_HEAL_EVERY = 20;
    /** Ticks the crystals stand at most, even unbroken (one out of everyone's reach must not mend it for ever). */
    public static final int CRYSTAL_LIFE = 600;
    /** How high a crystal floats over a refused pillar's marked spot (within reach of a sword). */
    public static final double MARKED_CRYSTAL_Y = 1.5;
    private static final BlockState PILLAR_STONE = Blocks.END_STONE_BRICKS.defaultBlockState();
    private static final BlockState PILLAR_TOP = Blocks.OBSIDIAN.defaultBlockState();

    // ---- inversion and sky_inversion ----
    /** inversion: its radius, the levitation's ticks and strength, and the slam's damage at their end. */
    public static final double INVERSION_RADIUS = 16;
    public static final int INVERSION_HOLD = 40, INVERSION_LIFT = 1;
    /** How high inversion's void motes drift up through its circle (blocks). */
    public static final double INVERSION_MOTES_HEIGHT = 7;
    public static final float INVERSION_DAMAGE = 10;
    private static final int INVERSION_WINDUP = 20;
    /** sky_inversion (anti-air): its reach, height included, and damage. */
    public static final double SKY_RANGE = 40;
    public static final float SKY_DAMAGE = 9;
    private static final int SKY_WINDUP = 12, SKY_ACTIVE = 6;

    // ---- gravity_well ----
    /**
     * gravity_well: the pull's radius and strength (per tick), the crush's radius and damage, the lift's windup tick.
     * The pull must stay escapable on foot (trap 10): a player's velocity on the server is the pull and the land drag
     * alone (0.546 a tick), and it replaces the player's own every tick, so a per-tick push p settles at
     * p * 0.546 / 0.454 (0.036 for 0.03), below a walker's own push (0.098 a tick: speed 0.1 times the 0.98 input) and a
     * sprinter's (0.127). A walker from 2 blocks inside the crush circle gets out before the lift
     * ({@code EnderColossusTests.gravityWellCanBeWalkedOut}); one standing still drifts in about 1.2 blocks. Each victim
     * gets {@link SafePush#walkablePull} of it every tick, so on ice, in water and in the air (a sprint-jump) it settles
     * below that victim's own push there too ({@code gravityWellCanBeWalkedOutAnywhere}). To be confirmed by hand in a
     * real client.
     */
    public static final double WELL_PULL = 16, WELL_PULL_SPEED = 0.03, WELL_RADIUS = 7;
    public static final float WELL_DAMAGE = 20;
    public static final int WELL_LIFT_AT = 34;
    private static final int WELL_WINDUP = 46;

    // ---- guards ----
    /** Guards (minor Sentinel Constructs) that step out as each stage begins: one more than the new phase (1.x). */
    public static final double GUARD_MIN = 6, GUARD_MAX = 9;
    /** How far from it its death and removal reach its guards (blocks); one farther dies on its own check. */
    public static final double GUARD_REACH = 64;
    /** The most adds (its guards and Riftlings) alive at once (B1 balance: the stage-3 crowd; BALANCE.md), at tiers I to III. */
    public static final int ADD_CAP = 6;
    /** Guards of the stage change in progress that are called but have not stepped out yet (they count against {@link #addCap()}). */
    private int guardsPending;

    /** {@link #ADD_CAP} at its tier (x1.5 from tier IV on, B2a): the most guards and Riftlings alive at once. */
    public int addCap() {
        return scaledCap(ADD_CAP);
    }

    // ---- scenes: the clip ticks the server times its effects to (ender_colossus_anims.py reads them) ----
    /**
     * "intro": an End portal opens on the ground under it as the intro begins ({@link #onIntro}) and it climbs out of it,
     * crown first: its fists grip the portal's rim on {@link #INTRO_GRIP} (at {@link #INTRO_GRIP_RIGHT} and
     * {@link #INTRO_GRIP_LEFT}), it stands on both feet by {@link #INTRO_OUT}, the portal closes on {@link #INTRO_CLOSE}
     * (by the end of the veterans' 40-tick intro), and it roars on {@link #INTRO_ROAR}.
     */
    public static final int INTRO_GRIP = 12, INTRO_OUT = 30, INTRO_CLOSE = 34, INTRO_ROAR = 66;
    /** Where its fists grip the portal's rim in the intro (model pixels, on the ground; the clip puts them there). */
    public static final Vec3 INTRO_GRIP_RIGHT = new Vec3(-38, 0, -12), INTRO_GRIP_LEFT = new Vec3(38, 0, -12);
    /**
     * The rift of the intro and the void of the death (Fx 2.0): a whirlpool of void on the ground under it, its bowl sloping
     * into a dark eye, {@code PORTAL_RADIUS} / {@code VOID_RADIUS} blocks to its edge, its raised lip running round it
     * {@link #PORTAL_RIM} inside that; the intro's ring of End portal frames (0.8 blocks each, displays) stands
     * {@link #PORTAL_FRAMES} out. Its fists (2.49 blocks out at stage 1) come down on the lip, between the bowl inside it
     * and the edge, clear of the frames (from 2.8). The ticks the frames take to rise and sink; the rift opens and closes
     * over its own first and last ticks.
     */
    public static final double PORTAL_RADIUS = 2.7, VOID_RADIUS = 3.1, PORTAL_RIM = 0.55, PORTAL_FRAMES = 3.2;
    public static final int PORTAL_OPEN = 5, PORTAL_SHUT = 6;
    /** "phase2" / "phase3": the void surges through it on these clip ticks (a ring of void round its feet). */
    public static final int PHASE2_SURGE = 14, PHASE3_SURGE = 16;
    /**
     * "death": the blow rocks it; a crack of void light at each of {@link #DEATH_CRACKS} breaks a part off (its right
     * pauldron, the spires on its back, its crown); the void opens under the kneeling Colossus on {@link #DEATH_VOID}, it
     * collapses into it on {@link #DEATH_COLLAPSE} as fragments of end stone fly apart (gone 20 ticks later), and the void
     * closes on {@link #DEATH_CLOSE}.
     */
    public static final List<Integer> DEATH_CRACKS = List.of(14, 26, 38);
    public static final int DEATH_VOID = 64, DEATH_COLLAPSE = 96, DEATH_CLOSE = 124;
    /**
     * Where each crack flashes (model pixels): on the part it breaks off, where the clip shows that part 2 ticks after its
     * beat, as it tumbles away (the Colossus reeling and sinking toward its knees meanwhile). Exported as points:
     * ender_colossus_anims.py measures the death clip on them.
     */
    private static final List<Vec3> DEATH_CRACK_AT = List.of(new Vec3(-26, 75.5, 1.5), new Vec3(6, 83.5, 6), new Vec3(3.5, 79, -18.5));
    /** The parts of {@link #DEATH_CRACK_AT}, in order, as the timings export names their points ({@code death_crack_<part>}). */
    private static final List<String> DEATH_CRACK_PARTS = List.of("pauldron", "spires", "crown");

    // ---- real effects (Fx 2.0, stage c) ----
    /** Its ender violet: the void's glow round its beams, its rims, its rings. */
    public static final int ENDER = 0xA64DFF;
    /** The purpur of its shell and pillars, for the fragments that tint (debris armour pieces). */
    private static final int PURPUR_TINT = 0xA77BA7, OBSIDIAN_TINT = 0x221A30;
    /**
     * Its beams' sizes (glow and core radius; the hit radius is the core and half the glow, {@code Fx2Hits.beamRadius}):
     * the ender beam's ground beam (at hip height), the sky inversion's tether and its strike.
     */
    public static final double BEAM_GLOW = 0.5, BEAM_CORE = 0.17, TETHER_GLOW = 0.09, TETHER_CORE = 0.03;
    public static final double FLARE_GLOW = 0.26, FLARE_CORE = 0.09, SKY_GLOW = 0.45, SKY_CORE = 0.15;
    /** Ticks an instant beam is started in the past: past its shoot-out and swell ({@link EmpireFx#INSTANT}). */
    public static final int INSTANT = EmpireFx.INSTANT;
    /**
     * The ender beam's blade: over its ground beam two more beams of void along the same line, half way up and this high
     * over the ground it stands on (glow, core), swept with it. It strikes whoever stands in its slice up to this high, a
     * pillar or a jump no escape (leave the wedge, or be behind cover). (A sheet of void standing that high hid the boss
     * and filled a player's view with its texture.)
     */
    public static final double BLADE_HEIGHT = 4.5, BLADE_GLOW = 0.4, BLADE_CORE = 0.13;
    /** How far out its ender beam's drop from the core meets the ground beam (blocks, grown with its stage). */
    private static final double BEAM_KNEE = 3.5;
    /** A rift it steps through (an upright swirling disc of void): radius, ticks; a guard's is smaller. */
    public static final double RIFT_SHEET = 1.7, GUARD_RIFT = 1.2;
    public static final int RIFT_SHEET_TICKS = 18;
    /** rift_storm's rifts: their radius (a tear in the air that fires). */
    public static final double STORM_RIFT = 1.1;
    /** A bullet's burst (a small ball of void), radius. */
    public static final double BULLET_BURST = 0.55;
    /** inversion's star dust (its density, the guide's cap: bright enough to read by day; ender violet). */
    public static final double INVERSION_DUST = 2;

    public EnderColossus(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 1500;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 900).add(Attributes.ATTACK_DAMAGE, 18)
                .add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ARMOR, 20).add(Attributes.ARMOR_TOUGHNESS, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 2.0);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ender_colossus"); }
    /** Its legs hang from "body": the flinch tilts the torso, so the feet stay planted. */
    @Override public List<String> flinchBones() { return List.of("torso", "head"); }
    @Override public double baseMaxHealth() { return 900; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.PURPLE; }
    /** No vanilla ambient particles (portal squares): a puff of void motes round it now and then instead ({@link #tick}). */
    @Override protected ParticleOptions ambientParticle() { return null; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Empire.RIFTLING.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    /** Where the running attack aims (flat, unit), its zone, its beam's yaw (degrees). */
    private Vec3 aimDir;
    private Telegraph aimZone;
    private float beamYaw;
    /** Where rift_blink or portal_ambush steps out of its rift. */
    private Vec3 riftSpot;
    /**
     * The ender beam: along the ground from its pivot (what hits) and the drop from its core down to it (looks only),
     * re-aimed every tick; the ground beam as aimed the tick before ({@code Fx2Hits.beamSweepHits}). sky_inversion's
     * tether, its flare and its strike.
     */
    private Fx2.Handle groundFx = Fx2.Handle.NONE, dropFx = Fx2.Handle.NONE, bladeMid = Fx2.Handle.NONE, bladeTop = Fx2.Handle.NONE,
            tether = Fx2.Handle.NONE, flare = Fx2.Handle.NONE, skyFx = Fx2.Handle.NONE;
    private Fx2.Spec groundBefore;
    /** gravity_well's dark funnel while it pulls: its drawn radius is the pull's. */
    private Fx2.Handle well = Fx2.Handle.NONE;
    /** Who the running ender_beam has hit already (set in onStart; only its onTick reads it). */
    private final Set<UUID> struck = new HashSet<>();
    /** portal_ambush: the one it held now, and whether its grab's damage has landed. */
    private LivingEntity held;
    private boolean heldHurt;
    /** portal_ambush: where it faces at the throw (its right side toward home), or null (nothing grabbed, home right here). */
    private Vec3 throwFacing;
    /** sky_inversion: whether its strike has landed in this run. */
    private boolean skyStruck;
    /** shulker_barrage: the game time each creature was last aimed at in this run. */
    private final Map<UUID, Long> aimedAt = new HashMap<>();
    /** Per creature: the game time a bullet of the Colossus last landed on it ({@link #BULLET_GAP}). */
    private final Map<UUID, Long> bulletLanded = new HashMap<>();
    /**
     * Per creature: the game time a bullet of the Colossus last lifted it, or found it lifted ({@link #liftsAgain}). Keyed by UUID, so a
     * respawned player keeps their rest, which can only spare them. Not saved (a restart forgets it).
     */
    private final Map<UUID, Long> liftedAt = new HashMap<>();
    private int swallowed;

    // ---- arena state (saved) ----
    /** The pillars' feet, planned as stage 2 began; and of those, the ones the arena refused (marked spots instead). */
    private final List<BlockPos> pillarBases = new ArrayList<>();
    private final Set<BlockPos> markedPillars = new HashSet<>();
    /** The crystals standing, by the pillar they stand on; and the game time they shatter by themselves. */
    private final List<Crystal> crystals = new ArrayList<>();
    private long crystalsUntil;
    private int crystalClock;
    /** rift_storm's rifts while they fire, and from when to when (game time). */
    private final List<Rift> rifts = new ArrayList<>();
    private long riftsFrom, riftsUntil;

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 2 on: through a rift behind its target and down, out behind the farthest player and grab, then the slam.
        combos.add(BossCombo.of("rift_ambush", "rift_blink", "portal_ambush", "void_slam").phase(1).weight(10).cooldown(400).range(6, 30));
    }

    private void registerStageOne() {
        // It raises both fists and brings them down: a shockwave of void round it.
        attacks.add(BossAttack.of("void_slam").range(0, SLAM_RADIUS).cooldown(70).weight(13)
                .windup(SLAM_WINDUP).active(4).recovery(10)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), SLAM_RADIUS);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> {
                    Vec3 c = position();
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        hitTarget(e, SLAM_DAMAGE);
                        pushAway(e, c, 1.5, 0.45);
                    }
                    for (int k = 0; k < 14; k++) {
                        double a = Math.PI * 2 * k / 14;
                        double x = c.x + Math.cos(a) * 4.5, z = c.z + Math.sin(a) * 4.5;
                        double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), c.y, 6);
                        if (Double.isNaN(gy)) continue; // over the void: no spike
                        Fx.spike(sl(), new Vec3(x, gy, z), (k % 2 == 0 ? Blocks.OBSIDIAN : Blocks.PURPUR_PILLAR).defaultBlockState(),
                                0.7f, 1.8f + random.nextFloat(), 20, 3, 26, false);
                    }
                    shock(floor(c), SLAM_RADIUS, SLAM_SHELL, 16);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.5f);
                }));

        // A beam from its ender-eye core, down to hip height and along the ground, sweeping a quarter circle in front of
        // it: leave the wedge it shows, or be behind cover.
        attacks.add(BossAttack.of("ender_beam").range(4, BEAM_REACH).cooldown(110).weight(11)
                .windup(BEAM_WINDUP).active(BEAM_ACTIVE).recovery(12)
                .onStart((b, t, i) -> {
                    hint("ender_beam");
                    aimDir = flatDirTo(t);
                    beamYaw = Telegraph.yawOf(aimDir);
                    struck.clear();
                    aimZone = Telegraph.cone(floor(position()), aimDir, BEAM_ARC / 2, BEAM_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.ENDER_DRAGON_GROWL, 1.5f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        holdFacing(position().add(aimDir));
                        return;
                    }
                    int k = i - b.currentAttack().impactTick();
                    float to = beamSweepYaw(k);
                    holdFacing(position().add(flat(to)));
                    groundBeam(to, b.currentAttack().activeTicks());
                    beamHits(aimZone, to);
                    if (k == b.currentAttack().activeTicks() - 1) { // its sweep is over: it dies down
                        groundFx.stop();
                        dropFx.stop();
                        bladeMid.stop();
                        bladeTop.stop();
                    }
                    if (k % 10 == 0) playSound(SoundEvents.ENDER_DRAGON_GROWL, 1.2f, 1.8f);
                })
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks()))
                .onEnd((b, t, i) -> dropBeams()));

        // Gap closer: a rift opens behind its target (the zone shows where it will land), it steps through and slams.
        attacks.add(BossAttack.of("rift_blink").gapCloser().range(6, 30).cooldown(90).weight(11)
                .windup(BLINK_WINDUP).active(4).recovery(12)
                .when((b, t) -> isEnemy(t) && riftSpotBehind(t, BLINK_BEHIND) != null)
                .onStart((b, t, i) -> {
                    riftSpot = riftSpotBehind(t, BLINK_BEHIND);
                    if (riftSpot == null) {
                        abortAttack();
                        return;
                    }
                    aimZone = Telegraph.circle(riftSpot, BLINK_RADIUS);
                    telegraph(aimZone);
                    portalSwirl(position());
                    portalSwirl(riftSpot);
                    playSound(SoundEvents.PORTAL_TRIGGER, 1.0f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    // The spot is checked again as it steps through: a block put there or its ground gone gives the move up.
                    if (i == BLINK_AT && !riftTo(riftSpot, t.position())) abortAttack();
                    else if (i < BLINK_AT) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> {
                    Vec3 c = position();
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        hitTarget(e, BLINK_DAMAGE);
                        pushAway(e, c, 1.4, 0.4);
                    }
                    shock(floor(c), BLINK_RADIUS, 1.2, 12);
                    playSound(SoundEvents.IRON_GOLEM_ATTACK, 2f, 0.4f);
                }));

        // It sinks into a rift and steps out behind the farthest player, grabs them and hurls them back into the arena.
        attacks.add(BossAttack.of("portal_ambush").range(0, 30).cooldown(220).weight(8)
                .windup(AMBUSH_WINDUP).active(AMBUSH_HOLD + 2).recovery(16)
                .when((b, t) -> isEnemy(t) && ambushPlan(t) != null)
                .onStart((b, t, i) -> {
                    Object[] plan = ambushPlan(t);
                    if (plan == null) {
                        abortAttack();
                        return;
                    }
                    LivingEntity victim = (LivingEntity) plan[0];
                    riftSpot = (Vec3) plan[1];
                    aimDir = flatDir(riftSpot, victim.position());
                    aimZone = Telegraph.circle(riftSpot, AMBUSH_REACH);
                    telegraph(aimZone);
                    held = null;
                    heldHurt = false;
                    throwFacing = null;
                    hint("portal_ambush");
                    portalSwirl(position());
                    portalSwirl(riftSpot);
                    playSound(SoundEvents.PORTAL_TRIGGER, 1.0f, 1.3f);
                })
                .onTick((b, t, i) -> {
                    if (i < AMBUSH_WINDUP) {
                        if (i == AMBUSH_AT && !riftTo(riftSpot, riftSpot.add(aimDir))) abortAttack(); // checked again
                        else if (i > AMBUSH_AT) holdFacing(position().add(aimDir));
                        return;
                    }
                    holdFacing(position().add(ambushFacing(i - b.currentAttack().impactTick())));
                    if (held == null) return;
                    pin(held); // after the turn: the victim goes round with its fist
                    // A grab swallowed by the victim's damage immunity (another hit just before) is tried again.
                    if (held != null && !heldHurt) heldHurt = strike(held, AMBUSH_DAMAGE);
                })
                .onImpact((b, t, i) -> {
                    held = ambushVictim();
                    if (held == null) {
                        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 0.5f);
                        return;
                    }
                    LivingEntity victim = held;
                    victim.stopRiding();
                    throwFacing = facingRightTo(Vec3.atBottomCenterOf(home()));
                    playSound(SoundEvents.ENDERMAN_SCREAM, 1.2f, 0.6f);
                    later(AMBUSH_HOLD, () -> throwVictim(victim));
                })
                // Cut short (a stagger, a stage change, its death, its target lost): the victim is let go, not thrown;
                // over no ground (the turn carried it out past an island's edge) it drops at the Colossus's feet.
                .onEnd((b, t, i) -> {
                    if (held != null) letGo(held);
                    held = null;
                }));

        // Anti-air: gravity turns on a flier (a tether shows it first), slamming it down and grounding it.
        attacks.add(BossAttack.of("sky_inversion").antiAir().range(0, SKY_RANGE).cooldown(120).weight(10)
                .windup(SKY_WINDUP).active(SKY_ACTIVE).recovery(12)
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    skyStruck = false;
                    tether = attackFx(voidBeam(core(), chest(t), TETHER_GLOW, TETHER_CORE, b.currentAttack().impactTick() + 1));
                    flare = Fx2.Handle.NONE;
                    skyFx = Fx2.Handle.NONE;
                    playSound(SoundEvents.ENDER_EYE_DEATH, 2.5f, 0.6f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.sky_inversion").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    holdFacing(t.position());
                    Vec3 from = core(), to = clipBlocks(from, chest(t));
                    if (to.distanceToSqr(from) < 0.01) to = from.add(chest(t).subtract(from).normalize().scale(0.1)); // against a wall: a stub
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) {
                        // The tether follows the flier; over its last 5 windup ticks a wider beam of void swells along it.
                        tether.aim(from, to);
                        if (i == SKY_WINDUP - 5) flare = attackFx(voidBeam(from, to, FLARE_GLOW, FLARE_CORE, 7));
                        else flare.aim(from, to);
                        return;
                    }
                    if (i == b.currentAttack().impactTick()) {
                        tether.stop();
                        skyFx = attackFx(EmpireFx.instant(this, voidBeam(from, to, SKY_GLOW, SKY_CORE, b.currentAttack().activeTicks() + 6).with(Fx2.PULSE)));
                    } else {
                        skyFx.aim(from, to);
                    }
                    if (i == b.currentAttack().impactTick() + b.currentAttack().activeTicks() - 1) skyFx.stop(); // its window is over
                    // It strikes on the first ACTIVE tick that finds the flier in reach and in sight, once: the beam as drawn
                    // on it. The grounding is the move's point: it holds even when the flier's damage immunity swallows it.
                    if (skyStruck || !t.isAlive() || !isEnemy(t) || distanceTo(t) > SKY_RANGE || !hasLineOfSight(t) || !EmpireFx.touches(skyFx, t)) return;
                    skyStruck = true;
                    strike(t, SKY_DAMAGE);
                    BossAi.groundTarget(this, t);
                    Vec3 c = t.position();
                    fx(Fx2.motes(c.subtract(0, 1.5, 0), 1.6, 4, 24).density(1.6).wind(0, -6, 0)); // gravity turns on it
                    sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1, c.z, 5, 0.3, 0.6, 0.3, 0.2);
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.6f);
                })
                .onEnd((b, t, i) -> dropBeams()));
    }

    private void registerStageTwo() {
        // Shulker bullets from its shoulders, homing: shoot them down or keep moving.
        attacks.add(BossAttack.of("shulker_barrage").phase(1).range(0, 30).cooldown(120).weight(10)
                .windup(BARRAGE_WINDUP).active(BARRAGE_EVERY * (BARRAGE_SHOTS - 1) + 1).recovery(12)
                .onStart((b, t, i) -> {
                    aimedAt.clear();
                    playSound(SoundEvents.SHULKER_OPEN, 2f, 0.7f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        holdFacing(t.position());
                        return;
                    }
                    int k = i - b.currentAttack().impactTick();
                    if (k % BARRAGE_EVERY == 0) barrageShot(t, k / BARRAGE_EVERY);
                }));

        // An end crystal on each end stone pillar (raised where missing): while one stands it mends the Colossus.
        // The cooldown is a heal limit: a faster attack pace never shortens it (cooldownNeverShortened), and it counts again from
        // the moment the last crystal is gone (crystalsGone), so a set is never followed by the next within CRYSTAL_LIFE.
        attacks.add(BossAttack.of("healing_crystals").phase(1).range(0, 30).cooldown(CRYSTAL_LIFE).cooldownNeverShortened().weight(8)
                .windup(16).active(4).recovery(14)
                .when((b, t) -> crystals.isEmpty() && !minorBoss())
                .onStart((b, t, i) -> playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.6f))
                .onImpact((b, t, i) -> raiseCrystals()));

        // Gravity turns over: every player around floats for 2 s, then is slammed down (grounded).
        attacks.add(BossAttack.of("inversion").phase(1).range(0, INVERSION_RADIUS).cooldown(260).weight(8).persists()
                .windup(INVERSION_WINDUP).active(INVERSION_HOLD + 2).recovery(14)
                .onStart((b, t, i) -> {
                    hint("inversion");
                    aimZone = Telegraph.circle(floor(position()), INVERSION_RADIUS);
                    telegraph(aimZone);
                    // Gravity turns over in its circle: star dust drifts up through it from the windup to the slam (bright
                    // enough to read by day, where dark void motes did not).
                    attackFx(Fx2.stardust(floor(position()), INVERSION_RADIUS, INVERSION_MOTES_HEIGHT, b.currentAttack().impactTick() + INVERSION_HOLD + 4)
                            .density(INVERSION_DUST).color(ENDER).wind(0, 1.8, 0));
                    // and a ring of its light round the circle on the ground (on its ring grid: its band's cost), so the
                    // turned gravity reads from above by day too, where the dust's motes are specks
                    attackFx(Fx2.pool(floor(position()).add(0, 0.03, 0), INVERSION_RADIUS, b.currentAttack().impactTick() + INVERSION_HOLD + 4)
                            .inner(INVERSION_RADIUS - 1.3).height(0.15).material(Fx2.Material.LIGHT).color(ENDER).with(Fx2.RING));
                    playSound(SoundEvents.ENDER_DRAGON_AMBIENT, 2f, 0.5f);
                })
                .onImpact((b, t, i) -> {
                    List<LivingEntity> lifted = enemiesIn(aimZone);
                    for (LivingEntity e : lifted) {
                        e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, INVERSION_HOLD, INVERSION_LIFT), this);
                        Vec3 c = e.position();
                        // a ring of void under each one it lifts
                        fx(Fx2.pool(floor(c), 1.4, 14).inner(0.9).material(Fx2.Material.VOID));
                        sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 0.2, c.z, 6, 0.3, 0.1, 0.3, 0.1);
                    }
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.8f);
                    if (!lifted.isEmpty()) later(INVERSION_HOLD, () -> slamDown(lifted));
                })
                .onEnd((b, t, i) -> dropBeams()));
    }

    private void registerStageThree() {
        // Ultimate: it drags everyone around toward it, lifts those close and crushes them.
        attacks.add(BossAttack.of("gravity_well").ultimate().phase(2).range(0, 18).cooldown(160).weight(10).persists()
                .windup(WELL_WINDUP).active(4).recovery(10)
                .onStart((b, t, i) -> {
                    hint("gravity_well");
                    aimZone = Telegraph.circle(floor(position()), WELL_RADIUS);
                    telegraph(aimZone);
                    telegraphChannel(Telegraph.circle(floor(position()), WELL_PULL), WELL_WINDUP);
                    // A dark funnel of void over the whole pull, sloping into an eye as wide as the crush: what it pulls is
                    // what it draws (wellRadius). Drawn open from its first tick (started as far in the past as it takes to
                    // open), so one near its rim is pulled in full from the pull's first tick.
                    Fx2.Spec w = wellSpec(floor(position()), b.currentAttack().impactTick() + b.currentAttack().activeTicks());
                    int open = (int) Math.ceil(Fx2Hits.funnelGrow(w));
                    well = attackFx(fxStartedAgo(w.ticks(w.ticks() + open), open));
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.WINDUP) return;
                    Vec3 c = position();
                    if (i < WELL_LIFT_AT) {
                        for (LivingEntity e : enemiesIn(Telegraph.circle(floor(c), wellRadius()))) {
                            Vec3 pull = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
                            if (pull.lengthSqr() < 1e-4) continue;
                            // Walkable on ice, in water and in the air too (trap 10): the land pull, per victim.
                            pull = pull.normalize().scale(SafePush.walkablePull(e, WELL_PULL_SPEED));
                            e.push(pull.x, 0.0, pull.z);
                            e.hurtMarked = true;
                        }
                    } else if (i == WELL_LIFT_AT) {
                        for (LivingEntity e : enemiesIn(aimZone)) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 0), this);
                        playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.5f);
                    }
                })
                .onImpact((b, t, i) -> {
                    Vec3 c = position();
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        strikeHazard(e, WELL_DAMAGE);
                        e.removeEffect(MobEffects.LEVITATION);
                        e.setDeltaMovement(SafePush.of(e, new Vec3(e.getDeltaMovement().x, -0.8, e.getDeltaMovement().z)));
                        e.hurtMarked = true;
                    }
                    // The crush: a shell of void slams down over the circle, end stone bursts up out of it.
                    Vec3 f = floor(c);
                    EmpireFx.blast(this, f, WELL_RADIUS, CRUSH_SHELL, 10, Fx2.Material.VOID, 0, true);
                    fx(Fx2.debris(f.add(0, 0.3, 0), f, WELL_RADIUS * 0.9, Fx2.Piece.END_STONE, 34).count(22).height(2.4).inner(0.34));
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.6f);
                })
                .onEnd((b, t, i) -> dropBeams()));

        // Four rifts tear open round it and fire shulker bullets for 8 s (12 s from tier IV on: riftTicks), while it fights on.
        attacks.add(BossAttack.of("rift_storm").phase(2).range(0, RIFT_REACH).cooldown(400).weight(8).persists()
                .windup(RIFT_WINDUP).active(6).recovery(14)
                .when((b, t) -> rifts.isEmpty())
                .onStart((b, t, i) -> {
                    hint("rift_storm");
                    playSound(SoundEvents.END_PORTAL_SPAWN, 0.8f, 1.6f);
                })
                .onImpact((b, t, i) -> openRifts()));
    }

    // ------------------------------------------------------------------ helpers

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

    /** Its ender-eye core (model pixels 0, 63, -16): where its beams leave it. */
    private Vec3 core() {
        return modelPoint(new Vec3(0, 63, -16));
    }

    private static Vec3 chest(LivingEntity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    private static Vec3 flat(float yawDeg) {
        return Vec3.directionFromRotation(0, yawDeg);
    }

    private Vec3 flatDirTo(LivingEntity t) {
        return flatDir(position(), t.position());
    }

    private Vec3 flatDir(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1e-6 ? flat(getYRot()) : d.normalize();
    }

    /**
     * Pushes a creature straight away from {@code c} (or where the Colossus faces, for one right on it), never off solid
     * ground into the void ({@link #safePush}).
     */
    private void pushAway(LivingEntity e, Vec3 c, double strength, double lift) {
        Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
        away = away.lengthSqr() < 1e-6 ? flat(getYRot()) : away.normalize();
        safePush(e, new Vec3(away.x * strength, lift, away.z * strength));
    }

    /**
     * Adds {@code push} to a creature's velocity, made safe as a whole ({@link SafePush#of}: shortened until it lands on
     * ground): the hit just before has set a knockback of its own (0.4 for a player), which would carry it on.
     */
    private static void safePush(LivingEntity e, Vec3 push) {
        e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(push)));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** The first block between two points (where a beam stops), else {@code to}. */
    private Vec3 clipBlocks(Vec3 from, Vec3 to) {
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
    }

    /**
     * The framework's {@link CelestialBoss#strike} (whether the hit landed), counting the hits that did not land for the
     * tests.
     */
    @Override
    public boolean strike(LivingEntity e, float damage, boolean hazard) {
        boolean landed = super.strike(e, damage, hazard);
        if (!landed) swallowed++;
        return landed;
    }

    /** Its {@link #strike}s that did not land (damage immunity, a shield, an ally): a GameTest hook. */
    public int swallowedStrikes() {
        return swallowed;
    }

    /** A target sky_inversion answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    // ------------------------------------------------------------------ the ender beam

    /** The yaw of ender_beam on its k-th ACTIVE tick: from one end of its arc (k = 0) to the other. */
    private float beamSweepYaw(int k) {
        float f = Mth.clamp(k / (float) (BEAM_ACTIVE - 1), 0, 1);
        return beamYaw - BEAM_ARC / 2 + BEAM_ARC * f;
    }

    /** Where the beam turns and runs along the ground: the Colossus's centre at {@link #BEAM_HEIGHT}. */
    private Vec3 beamPivot() {
        return position().add(0, BEAM_HEIGHT, 0);
    }

    /**
     * Shows the beam at {@code yaw}: a beam of void along the ground from its pivot (the Colossus's centre at
     * {@link #BEAM_HEIGHT}) to its reach or the first block, and a drop from its core down onto it {@link #BEAM_KNEE} blocks
     * out (looks only: above the heads it passes). Made on the first ACTIVE tick as instant beams living through the ACTIVE
     * window ({@code life}), re-aimed after: every client eases them round between two ticks, and {@link #groundBefore}
     * keeps the ground beam as it was aimed the tick before for the hits.
     */
    private void groundBeam(float yaw, int life) {
        Vec3 dir = flat(yaw), pivot = beamPivot();
        Vec3 end = clipBlocks(pivot, pivot.add(dir.scale(BEAM_REACH)));
        if (end.distanceToSqr(pivot) < 0.01) end = pivot.add(dir.scale(0.1)); // a block right at it: a stub, never no beam
        Vec3 knee = pivot.add(dir.scale(Math.max(0.1, Math.min(BEAM_KNEE * stageSize(), end.distanceTo(pivot)))));
        Vec3 from = core();
        double ground = floor(position()).y, out = end.distanceTo(pivot);
        Vec3 midFrom = new Vec3(pivot.x, ground + BLADE_HEIGHT / 2 + BEAM_HEIGHT / 2, pivot.z), topFrom = new Vec3(pivot.x, ground + BLADE_HEIGHT, pivot.z);
        Vec3 midTo = midFrom.add(dir.scale(out)), topTo = topFrom.add(dir.scale(out));
        if (!groundFx.running()) {
            groundFx = attackFx(EmpireFx.instant(this, voidBeam(pivot, end, BEAM_GLOW, BEAM_CORE, life + 10).with(Fx2.PULSE)));
            dropFx = attackFx(EmpireFx.instant(this, voidBeam(from, knee, BEAM_GLOW * 0.85, BEAM_CORE * 0.85, life + 10)));
            // the blade: beams of void over it, half way up and at its top, swept with it
            bladeMid = attackFx(EmpireFx.instant(this, voidBeam(midFrom, midTo, BLADE_GLOW, BLADE_CORE, life + 10).with(Fx2.PULSE)));
            bladeTop = attackFx(EmpireFx.instant(this, voidBeam(topFrom, topTo, BLADE_GLOW, BLADE_CORE, life + 10).with(Fx2.PULSE)));
            groundBefore = groundFx.spec();
            return;
        }
        groundBefore = groundFx.spec();
        groundFx.aim(pivot, end);
        dropFx.aim(from, knee);
        bladeMid.aim(midFrom, midTo);
        bladeTop.aim(topFrom, topTo);
    }

    /**
     * The beam's hits as it turns on to {@code yaw} (its sweep always turns toward higher yaws): every enemy in the wedge it
     * showed, up to {@link #BLADE_HEIGHT} over its ground (its blade stands that high: a pillar or a jump is no escape),
     * that the beam's line crossed since the last tick as the clients draw it ({@code Fx2Hits.beamSweepHits} on the ground
     * beam's specs as sent, seen from above: whatever its height, out to its full reach), with no block between the beam's
     * pivot and it (cover). Each is hit once per run, counted once the hit has landed (one swallowed by its damage immunity
     * is tried again while the beam is still on it).
     */
    private void beamHits(Telegraph zone, float yaw) {
        if (!groundFx.running() || groundBefore == null) return;
        Vec3 pivot = beamPivot();
        Fx2.Spec before = flatReach(groundBefore, pivot), now = flatReach(groundFx.spec(), pivot);
        for (LivingEntity e : enemiesInColumn(zone, BLADE_HEIGHT)) {
            if (struck.contains(e.getUUID())) continue;
            AABB box = e.getBoundingBox(), slab = new AABB(box.minX, pivot.y - 0.05, box.minZ, box.maxX, pivot.y + 0.05, box.maxZ);
            if (!Fx2Hits.beamSweepHits(before, now, groundFx.age(), slab)) continue;
            Vec3 at = new Vec3(e.getX(), Math.max(pivot.y, e.getY() + 0.5), e.getZ());
            if (clipBlocks(pivot, at).distanceToSqr(pivot) < at.distanceToSqr(pivot) - 0.01) continue; // cover
            if (!strike(e, BEAM_DAMAGE)) continue;
            struck.add(e.getUUID());
            Vec3 along = flat(yaw + 90).scale(0.6);
            safePush(e, new Vec3(along.x, 0.3, along.z));
        }
    }

    /**
     * A ground beam's spec as its hits read it: level at the pivot's height, out along its drawn direction to its full
     * {@link #BEAM_REACH} (cover is the cover ray's business, height the blade's).
     */
    private static Fx2.Spec flatReach(Fx2.Spec s, Vec3 pivot) {
        Vec3 d = new Vec3(s.to().x - s.from().x, 0, s.to().z - s.from().z);
        if (d.lengthSqr() < 1e-8) return s;
        Vec3 from = new Vec3(s.from().x, pivot.y, s.from().z);
        return s.ends(from, from.add(d.normalize().scale(BEAM_REACH)));
    }

    /**
     * The running attack ends: it lets go of its beams' handles (its effects, {@code attackFx}, stop at once when it is
     * cut short, fading on the clients, and run out on their own when it finishes).
     */
    private void dropBeams() {
        groundFx = dropFx = bladeMid = bladeTop = tether = flare = skyFx = well = Fx2.Handle.NONE;
        groundBefore = null;
    }

    // ------------------------------------------------------------------ real effects (Fx 2.0)

    /** A beam of void (a dark core in its ender-violet glow): {@link EmpireFx#voidBeam}. */
    public static Fx2.Spec voidBeam(Vec3 from, Vec3 to, double glow, double core, int ticks) {
        return EmpireFx.voidBeam(from, to, glow, core, ticks);
    }

    /** A rift for its whole body to step through at its feet {@code feet}, facing {@code look}. */
    private void riftAt(Vec3 feet, Vec3 look) {
        double r = RIFT_SHEET * stageSize();
        fx(EmpireFx.riftSheet(feet.add(0, r * 0.95, 0), flatDir(feet, look), r, RIFT_SHEET_TICKS));
    }

    /**
     * A shock round {@code c} on the ground: a low shell of void swells over the circle it hit and pops (where it hurt),
     * chunks of end stone are thrown out.
     */
    private void shock(Vec3 c, double radius, double height, int pieces) {
        // a shell of void racing out over the circle (a rim of dark void with its violet edge once it is tall enough to
        // read as a shell from a player's eyes), its ring at its foot
        EmpireFx.blast(this, c, radius, height, 11, Fx2.Material.VOID, 0, height >= RIM_FROM);
        fx(Fx2.debris(c.add(0, 0.2, 0), c, radius * 0.85, Fx2.Piece.END_STONE, 30).count(pieces).height(1.4).inner(0.28));
    }

    /**
     * gravity_well's dark funnel: a whirlpool of void on the ground at {@code c}, as wide as the pull ({@link #WELL_PULL}),
     * sloping into an eye of half the crush's radius, turning toward it; it opens over its first ticks and closes over its
     * last (its radius is {@code Fx2Hits.funnelRadius} at its rim).
     */
    public static Fx2.Spec wellSpec(Vec3 c, int ticks) {
        return Fx2.whirlpool(c, WELL_PULL, ticks).inner(WELL_RADIUS * 0.5).material(Fx2.Material.VOID).with(Fx2.COUNTER_CLOCKWISE)
                .with(Fx2.SHALLOW);
    }

    /**
     * How far gravity_well pulls now: the drawn funnel's rim ({@code Fx2Hits.funnelRadius} at its edge, which opens over
     * its first ticks); its full {@link #WELL_PULL} without a funnel (none was drawn: a client-side call, a border).
     */
    public double wellRadius() {
        if (!well.running() || well.spec() == null) return WELL_PULL;
        return Fx2Hits.funnelRadius(well.spec(), well.age(), 1);
    }

    // ------------------------------------------------------------------ rifts: blink, ambush, hiding

    /**
     * Where it can step out of a rift {@code back} blocks behind {@code who} (its back to where it looks), else at one
     * of the spots round it: on ground from 2 blocks above to 3 below {@code who}'s feet (never over the void; groundY
     * scans from 3 above its height), with room for its
     * whole body, within its home leash; null without one.
     */
    @Nullable
    private Vec3 riftSpotBehind(LivingEntity who, double back) {
        Vec3 behind = Vec3.directionFromRotation(0, who.getYRot()).scale(-1);
        Vec3 home = Vec3.atBottomCenterOf(home());
        for (double turn : new double[]{0, 40, -40, 80, -80, 130, -130, 180}) {
            Vec3 dir = behind.yRot((float) Math.toRadians(turn));
            double r = Math.max(back, getBbWidth() / 2 + who.getBbWidth() / 2 + 0.6); // never inside its victim
            double x = who.getX() + dir.x * r, z = who.getZ() + dir.z * r;
            if (Math.hypot(x - home.x, z - home.z) > HOME_LEASH - 4) continue;
            double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), who.getY(), 6);
            if (Double.isNaN(gy)) continue;
            Vec3 at = new Vec3(x, gy, z);
            AABB box = getDimensions(getPose()).makeBoundingBox(at);
            if (level().noCollision(this, box)) return at;
        }
        return null;
    }

    /** portal_ambush's plan: {victim, where it steps out}: the farthest player within its reach it can get behind. */
    @Nullable
    private Object[] ambushPlan(LivingEntity target) {
        List<LivingEntity> players = new ArrayList<>();
        for (LivingEntity e : enemiesIn(position(), 30)) if (e instanceof Player) players.add(e);
        if (players.isEmpty() && isEnemy(target)) players.add(target);
        players.sort((a, b) -> Double.compare(b.distanceToSqr(this), a.distanceToSqr(this)));
        for (LivingEntity p : players) {
            Vec3 spot = riftSpotBehind(p, AMBUSH_BEHIND);
            if (spot != null) return new Object[]{p, spot};
        }
        return null;
    }

    /** portal_ambush's victim: the nearest player in its zone within its reach, else the nearest other creature. */
    @Nullable
    private LivingEntity ambushVictim() {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : enemiesIn(aimZone)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            double score = e.distanceTo(this) + (e instanceof Player ? 0 : 100);
            if (score < bestScore) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    /**
     * Where portal_ambush faces on the {@code k}-th tick from its impact: at its victim, then over the last
     * {@link #AMBUSH_TURN} ticks of the hold round (the shorter way) to {@link #throwFacing}, which it keeps after the
     * throw. The clip flings the victim to its right, so with home behind it the victim no longer flies back through it.
     */
    private Vec3 ambushFacing(int k) {
        if (throwFacing == null) return aimDir;
        float f = Mth.clamp((k - (AMBUSH_HOLD - AMBUSH_TURN)) / (float) AMBUSH_TURN, 0, 1);
        if (f <= 0) return aimDir;
        double turn = Math.atan2(aimDir.x * throwFacing.z - aimDir.z * throwFacing.x, aimDir.dot(throwFacing));
        return aimDir.yRot((float) (-turn * f));
    }

    /**
     * Where it must face for its right side to face {@code target} (flat, unit), or null when the target is about where
     * it stands (no throw goes there: {@link #throwVictim} lets go).
     */
    @Nullable
    private Vec3 facingRightTo(Vec3 target) {
        Vec3 d = new Vec3(target.x - getX(), 0, target.z - getZ());
        if (d.lengthSqr() < 1.5 * 1.5) return null;
        d = d.normalize();
        // Its right is its front turned a quarter clockwise seen from above (modelPoint): front (x, z) -> right (-z, x).
        return new Vec3(d.z, 0, -d.x);
    }

    /** Where portal_ambush holds its victim: its {@link #AMBUSH_GRIP} fist round the victim's middle. */
    public Vec3 ambushPin(LivingEntity victim) {
        return modelPoint(AMBUSH_GRIP).subtract(0, victim.getBbHeight() * 0.5, 0);
    }

    /** Holds the ambush's victim in its fist, off the ground; lets go of one gone or out of reach. */
    private void pin(LivingEntity victim) {
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level() || !isEnemy(victim)) {
            held = null;
            return;
        }
        Vec3 at = ambushPin(victim);
        if (level().noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(at))) {
            victim.teleportTo(at.x, at.y, at.z);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /**
     * The end of the hold: the victim flies toward the Colossus's home, into its arena, landing on ground. It lands
     * {@link #THROW_DIST} blocks away at most (never past home), where there is ground from 3 blocks above to 3 below
     * the Colossus's feet; over a gap a block shorter at a time; with no ground on the way it is let go at the Colossus's
     * feet (The End: never out over the void).
     *
     * <p>A victim whose build cuts a boss's push (evolution.build.Build.pushFactor: Bulwark, Firm Stance, Roots while
     * sneaking; at least half) is thrown that share of each reach: the ground is checked where the shorter throw really
     * comes down, and the throw is set through {@link SafePush#pull}, which cuts nothing again. Cut after the check, a
     * throw aimed across a gap would come down in it.
     */
    private void throwVictim(LivingEntity victim) {
        held = null;
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level() || !isEnemy(victim)) return;
        Vec3 home = Vec3.atBottomCenterOf(home());
        Vec3 dir = new Vec3(home.x - victim.getX(), 0, home.z - victim.getZ());
        double dist = dir.length();
        dir = dist < 1e-3 ? flat(getYRot()) : dir.scale(1 / dist);
        victim.resetFallDistance();
        double f = com.celestialascent.evolution.build.Build.pushFactor(victim);
        for (double reach = Math.min(dist, THROW_DIST); reach >= 1; reach -= 1) {
            double lands = reach * f;
            double x = victim.getX() + dir.x * lands, z = victim.getZ() + dir.z * lands;
            double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), getY(), 6);
            if (Double.isNaN(gy)) continue; // a gap: a shorter throw
            double speed = Math.min(THROW_MAX_SPEED, throwSpeed(lands, victim.getY() - gy));
            victim.setDeltaMovement(SafePush.pull(victim, new Vec3(dir.x * speed, THROW_LIFT, dir.z * speed))); // aimed at ground: unchanged there
            victim.hasImpulse = true;
            victim.hurtMarked = true;
            playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
            return;
        }
        // Nowhere on the way to land (or home is right here): let go over ground, under its fist or at its feet.
        letGo(victim);
    }

    /**
     * Lets go of portal_ambush's victim without a throw: where it is held when there is ground under it (from 2 blocks
     * above to 3 below the Colossus's feet), else at the Colossus's feet: never over the void.
     */
    private void letGo(LivingEntity victim) {
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level()) return;
        double under = ZoneGround.groundY(level(), victim.getBlockX(), victim.getBlockZ(), getY(), 6);
        if (Double.isNaN(under)) victim.teleportTo(getX(), getY(), getZ());
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /**
     * The horizontal speed that makes a throw land {@code reach} blocks away, {@code drop} blocks below where it starts
     * (negative: higher), going up at {@link #THROW_LIFT}: vanilla's flight, a tick at a time (it moves, then gravity and
     * drag act: {@link SafePush}'s numbers), until it comes down through that height.
     *
     * <p>Not {@link SafePush#of}: that lands a push where it comes back to its launch height, right for a push from the
     * ground (it errs on the far side), but the victim is let go from the fist about 3 blocks up and comes down some 4
     * ticks later, about 1.3 blocks farther at full speed: its guess would err toward the void, and it would shorten a
     * throw that arcs over a gap to ground beyond it into the gap.
     */
    static double throwSpeed(double reach, double drop) {
        double y = 0, vy = THROW_LIFT, along = 0, drag = 1;
        for (int t = 0; t < 100; t++) {
            y += vy;
            along += drag;
            drag *= SafePush.AIR_DRAG;
            vy = (vy - SafePush.GRAVITY) * SafePush.VERTICAL_DRAG;
            if (vy < 0 && y <= -drop) break;
        }
        return reach / along;
    }

    /** portal_ambush's throw of {@code victim} right now, as at the end of its hold: a GameTest hook. */
    public void throwVictimNow(LivingEntity victim) {
        throwVictim(victim);
    }

    /** Where the running rift_blink or portal_ambush steps out (planned in its onStart), or null: a GameTest hook. */
    @Nullable
    public Vec3 riftSpot() {
        return riftSpot;
    }

    /** portal_ambush's victim right now (held in its fist), or null: a GameTest hook. */
    public LivingEntity ambushHeld() {
        return held;
    }

    /**
     * Steps through a rift to {@code spot}, facing {@code look}: particles where it was and where it comes out, the sound.
     * The spot is checked again first ({@link #riftLanding}): rift_blink and portal_ambush plan it 10 to 12 ticks
     * earlier. False, and nothing happens, when it no longer has ground or room.
     */
    private boolean riftTo(Vec3 spot, Vec3 look) {
        Vec3 to = riftLanding(spot);
        if (to == null) return false;
        portalSwirl(position());
        teleportTo(to.x, to.y, to.z);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        Vec3 d = flatDir(to, look);
        float yaw = Telegraph.yawOf(d);
        if (!Float.isNaN(yaw)) {
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        portalSwirl(to);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 0.5f);
        return true;
    }

    /**
     * Where it comes out at a planned rift spot now: on the ground there, which may have risen or sunk by up to a block
     * since (a snow layer, a block set on it), with room for its whole body; null when the ground is gone (broken away,
     * the void) or something stands in the way.
     */
    @Nullable
    private Vec3 riftLanding(Vec3 spot) {
        double gy = ZoneGround.groundY(level(), Mth.floor(spot.x), Mth.floor(spot.z), spot.y, 5);
        if (Double.isNaN(gy) || Math.abs(gy - spot.y) > 1.01) return null;
        Vec3 at = new Vec3(spot.x, gy, spot.z);
        return level().noCollision(this, getDimensions(getPose()).makeBoundingBox(at)) ? at : null;
    }

    /** Where it steps into or out of a rift: an upright swirling disc of void round its body, a few portal sparks. */
    private void portalSwirl(Vec3 at) {
        LivingEntity t = getTarget();
        riftAt(at, t != null ? t.position() : at.add(flat(getYRot())));
        sl().sendParticles(ParticleTypes.PORTAL, at.x, at.y + 2, at.z, 6, 0.8, 1.6, 0.8, 0.4);
    }

    /**
     * A target hiding behind cover: it answers with rift_blink (behind the target and down) when it can start; else it
     * steps through a rift to a spot round the target where it stands on ground (never over the void). False if neither.
     */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        BossAttack blink = attack("rift_blink");
        if (blink != null && canStart(blink, target) && startAttackInternal(blink, target)) return true;
        Vec3 to = riftSpotBehind(target, 1.5);
        return to != null && riftTo(to, target.position());
    }

    // ------------------------------------------------------------------ inversion

    /** inversion's slam: each one it lifted, still about, is slammed down (grounded) and takes the slam's damage. */
    private void slamDown(List<LivingEntity> lifted) {
        for (LivingEntity e : lifted) {
            if (!e.isAlive() || e.isRemoved() || e.level() != level() || !isEnemy(e) || e.distanceTo(this) > INVERSION_RADIUS + 12) continue;
            e.removeEffect(MobEffects.LEVITATION);
            strikeHazard(e, INVERSION_DAMAGE);
            BossAi.groundTarget(this, e);
            Vec3 c = e.position();
            Vec3 f = floor(c);
            fx(Fx2.debris(f.add(0, 0.2, 0), f, 1.6, Fx2.Piece.END_STONE, 26).count(6).height(1.0).inner(0.24));
            sl().sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1, c.z, 6, 0.3, 0.6, 0.3, 0.2);
        }
        playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
    }

    // ------------------------------------------------------------------ bullets

    /**
     * One shot of shulker_barrage (shot {@code n}): at the creature in reach it aimed at longest ago (the target first,
     * then other players), none it aimed at in the last {@link #BULLET_GAP} ticks (a lone player gets every second
     * shot), from alternate shoulders.
     */
    private void barrageShot(LivingEntity target, int n) {
        long now = level().getGameTime();
        List<LivingEntity> aims = new ArrayList<>();
        if (isEnemy(target)) aims.add(target);
        for (LivingEntity e : enemiesIn(position(), 30)) if (e != target && e instanceof Player) aims.add(e);
        LivingEntity at = null;
        long oldest = Long.MAX_VALUE;
        for (LivingEntity e : aims) {
            long last = aimedAt.getOrDefault(e.getUUID(), Long.MIN_VALUE / 2);
            if (now - last < BULLET_GAP) continue;
            if (last < oldest) {
                oldest = last;
                at = e;
            }
        }
        if (at == null) return;
        aimedAt.put(at.getUUID(), now);
        Vec3 from = modelPoint(new Vec3(n % 2 == 0 ? -22 : 22, 82, 0));
        fireBullet(from, at);
    }

    private void fireBullet(Vec3 from, LivingEntity at) {
        ShulkerBullet bullet = new ShulkerBullet(level(), this, at, Direction.Axis.Y);
        bullet.setPos(from.x, from.y, from.z);
        markBullet(bullet);
        level().addFreshEntity(bullet);
        level().playSound(null, from.x, from.y, from.z, SoundEvents.SHULKER_SHOOT, getSoundSource(), 2f, 0.7f);
    }

    /**
     * One of its shulker bullets reaches a creature (instead of vanilla's hit, {@link Bullets}): it bursts; on an enemy
     * it hits for {@link #BULLET_DAMAGE} times its {@link #damageFactor()} as a projectile (the bullet's: a shield
     * blocks it by where the bullet is, Projectile Protection counts), unless a bullet of the Colossus landed on that
     * creature in the last {@link #BULLET_GAP} ticks. Only a hit that landed lifts it ({@link #BULLET_LEVITATION}
     * ticks) and starts the gap: a blocked bullet or one swallowed by the creature's damage immunity does neither, so
     * the next one may land. A hit lifts it unless it was lifted within the last BULLET_LEVITATION + LEVITATION_REST
     * ticks, or is levitating already from any source (inversion, gravity_well: such a hit adds nothing, never extends
     * or replaces that effect, and counts as a lift for the rest; the bullet still hurts): no levitation chain, for every bullet of the Colossus (rift_storm and
     * shulker_barrage). Its allies, its guards and its crystals take nothing. Public: also a GameTest hook.
     */
    public void bulletHit(ShulkerBullet bullet, Entity hit) {
        // it bursts: a small ball of void popping where it is
        fx(EmpireFx.sphere(bullet.position(), BULLET_BURST, 7).material(Fx2.Material.VOID).with(Fx2.NO_BAND));
        bullet.playSound(SoundEvents.SHULKER_BULLET_HIT, 1f, 1f);
        bullet.discard();
        if (!(hit instanceof LivingEntity e) || !isEnemy(e)) return;
        long now = level().getGameTime();
        bulletLanded.values().removeIf(t -> now - t > 200);
        liftedAt.values().removeIf(t -> now - t > 400);
        Long last = bulletLanded.get(e.getUUID());
        if (last != null && now - last < BULLET_GAP) return;
        float damage = (float) (BULLET_DAMAGE * damageFactor());
        if (!e.hurt(damageSources().mobProjectile(bullet, this), damage)) return; // blocked or swallowed: tried again
        bulletLanded.put(e.getUUID(), now);
        if (liftsAgain(liftedAt.get(e.getUUID()), now)) {
            // already levitating (inversion, gravity_well, an earlier bullet): never extended or replaced, but it counts as a lift
            boolean levitating = e.hasEffect(MobEffects.LEVITATION);
            liftedAt.put(e.getUUID(), now);
            if (!levitating) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, BULLET_LEVITATION, 0), this);
        }
    }

    /** The persistent-data key that marks a shulker bullet as the Colossus's (saved with the bullet). */
    private static final String BULLET_TAG = CelestialAscent.MODID + ":colossus_bullet";

    /** Marks a shulker bullet as the Colossus's, before it is added: it keeps the mark across unloads and restarts. */
    public static void markBullet(Projectile bullet) {
        bullet.getPersistentData().putBoolean(BULLET_TAG, true);
    }

    /** Whether a projectile is one of the Colossus's bullets ({@link #markBullet}), whether or not its owner resolves. */
    public static boolean isColossusBullet(Entity e) {
        return e instanceof ShulkerBullet && e.getPersistentData().getBoolean(BULLET_TAG);
    }

    /**
     * Its shulker bullets reach what they hit through the Colossus ({@link #bulletHit}); blocks as vanilla. One of its
     * bullets whose Colossus does not resolve (unloaded, gone, or after a restart) bursts on what it reaches without
     * effect, never as vanilla's (10 s of levitation).
     */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class Bullets {
        private Bullets() {}

        @SubscribeEvent
        public static void impact(ProjectileImpactEvent e) {
            if (!(e.getProjectile() instanceof ShulkerBullet b) || b.level().isClientSide) return;
            if (!(e.getRayTraceResult() instanceof EntityHitResult hit)) return;
            if (b.getOwner() instanceof EnderColossus c) {
                e.setCanceled(true);
                c.bulletHit(b, hit.getEntity());
            } else if (isColossusBullet(b)) {
                e.setCanceled(true);
                if (b.level() instanceof ServerLevel s) s.sendParticles(ParticleTypes.REVERSE_PORTAL, b.getX(), b.getY(), b.getZ(), 5, 0.1, 0.1, 0.1, 0.08);
                b.discard();
            }
        }
    }

    // ------------------------------------------------------------------ rift storm

    /** One of rift_storm's rifts: where it hangs, and its swirling disc of void (Fx 2.0; started again after a reload). */
    private static final class Rift {
        final Vec3 at;
        Fx2.Handle sheet = Fx2.Handle.NONE;

        Rift(Vec3 at) {
            this.at = at;
        }

        /** An upright disc of void turning in the air, facing the Colossus (it reads as a tear in the air). */
        void show(EnderColossus c, int life) {
            sheet = c.fx(EmpireFx.riftSheet(at, c.position().subtract(at), STORM_RIFT * c.stageSize(), life));
        }

        boolean shown() {
            return sheet.running();
        }

        void close() {
            sheet.stop();
            sheet = Fx2.Handle.NONE;
        }
    }

    /** rift_storm's impact: {@link #RIFTS} rifts open round it, {@link #RIFT_HEIGHT} up, and fire for {@link #riftTicks()}. */
    private void openRifts() {
        closeRifts();
        long now = level().getGameTime();
        riftsFrom = now;
        riftsUntil = now + riftTicks();
        for (int k = 0; k < RIFTS; k++) {
            double a = Math.toRadians(45 + 360.0 * k / RIFTS + getYRot());
            rifts.add(new Rift(position().add(Math.cos(a) * RIFT_RADIUS, RIFT_HEIGHT, Math.sin(a) * RIFT_RADIUS)));
        }
        showRifts();
        playSound(SoundEvents.END_PORTAL_FRAME_FILL, 2f, 0.6f);
    }

    /** Ticks rift_storm's rifts stay open and fire ({@link #RIFT_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int riftTicks() {
        return hazardTicks(RIFT_TICKS);
    }

    /**
     * Shows the rifts not shown yet (all of them after a reload, for the ticks they have left: effects are never saved,
     * and the clients dropped the old ones with the unloaded Colossus).
     */
    private void showRifts() {
        int life = (int) Math.max(1, riftsUntil - level().getGameTime());
        for (Rift r : rifts) {
            if (!r.shown()) r.show(this, life);
        }
    }

    private void closeRifts() {
        for (Rift r : rifts) r.close();
        rifts.clear();
        riftsUntil = 0;
    }

    /** The rifts' fire, from passiveTick: rift k shoots every {@link #RIFT_EVERY} ticks, a quarter of that after rift k-1. */
    private void riftTick() {
        if (rifts.isEmpty()) return;
        long now = level().getGameTime();
        if (now >= riftsUntil) {
            closeRifts(); // each disc closes over its last ticks on its own
            return;
        }
        showRifts();
        for (int k = 0; k < rifts.size(); k++) {
            long t = now - riftsFrom - (long) k * RIFT_EVERY / RIFTS;
            if (t < 0 || t % RIFT_EVERY != 0) continue;
            Rift r = rifts.get(k);
            LivingEntity at = nearestEnemyFrom(r.at);
            if (at == null) continue;
            fireBullet(r.at, at);
            fx(Fx2.pool(r.at.subtract(0, 0.1, 0), 0.9, 8).inner(0.5).material(Fx2.Material.VOID)); // the shot's flash
        }
    }

    @Nullable
    private LivingEntity nearestEnemyFrom(Vec3 at) {
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity e : enemiesIn(at, RIFT_REACH)) {
            double d = e.distanceToSqr(at);
            if (d < bd && clipBlocks(at, chest(e)).distanceToSqr(at) >= chest(e).distanceToSqr(at) - 0.01) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    /** The rifts open now (a GameTest hook): where they hang. */
    public List<Vec3> riftSpots() {
        return rifts.stream().map(r -> r.at).toList();
    }

    // ------------------------------------------------------------------ pillars and crystals

    /** A healing crystal: the pillar it stands on (its foot), whether that pillar was refused, and its entity. */
    private static final class Crystal {
        final BlockPos base;
        final boolean marked;
        HealingCrystal entity;
        WarningZone spot;

        Crystal(BlockPos base, boolean marked) {
            this.base = base;
            this.marked = marked;
        }

        boolean broken() {
            return entity != null && entity.isRemoved() && entity.getRemovalReason() == Entity.RemovalReason.KILLED;
        }
    }

    /**
     * A stage change, in its TRANSITION scene (no damage, no push): as stage 2 begins (or 3, for one that skips it) three
     * end stone pillars rise around it, row by row; as stage 3 begins, the pillars that sank rise again. Its guards step
     * out of rifts meanwhile, one more than the new phase (1.x), each where it stands on ground; none of its guards, old
     * or new, starts an attack before the scene is over.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        if (phase >= 1 && !minorBoss()) {
            if (pillarBases.isEmpty()) {
                planPillars();
                for (BlockPos base : pillarBases) raisePillar(base);
            } else {
                for (BlockPos base : pillarBases) {
                    if (!markedPillars.contains(base) && !pillarStands(base)) rebuildPillar(base);
                }
            }
        }
        // Its guards from an earlier stage start no attack in this scene either (those it calls now hold on arrival).
        for (SentinelConstruct g : guards()) g.holdAttacks(sceneTicksLeft() + 1);
        guardsPending += phase + 1;
        for (int k = 0; k < phase + 1; k++) laterUnlessDead(10 + k * 10, () -> callGuard(s));
        playSound(SoundEvents.ENDER_DRAGON_GROWL, 3f, 0.5f);
        // The void surges through it as the clip shows (its core flares, its arms fling wide): a ring of void round its
        // feet, outside the body, in either scene mode.
        laterUnlessDead(surgeTick(phase), () -> {
            fx(surgeSpec(floor(position())));
            playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 0.5f);
        });
    }

    /** The surge's ring of void: a ring of it running out round its feet to {@link #SURGE_RING} blocks, outside its body. */
    public static Fx2.Spec surgeSpec(Vec3 feet) {
        return Fx2.pool(feet, SURGE_RING, 16).inner(SURGE_RING - 0.9).material(Fx2.Material.VOID);
    }

    /** How far out the surge's ring of void runs (blocks). */
    public static final double SURGE_RING = 3.4;

    /**
     * The stage change's burst (instead of the framework's ground ring), low round its feet so it stands clear above the
     * title card: a shell of void swells over the ground and pops, end stone breaks up round it, void motes rise.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 feet = floor(position());
        double r = getBbWidth() / 2 + 2.4;
        EmpireFx.blast(this, feet, r, 1.2, 14, Fx2.Material.VOID, 0, false); // low, round its feet (the card is under its body)
        fx(Fx2.debris(feet.add(0, 0.2, 0), feet, r + 0.8, Fx2.Piece.END_STONE, 34).count(16).height(1.0).inner(0.3));
        fx(Fx2.motes(feet, r + 1, 6, 50).density(1.2).wind(0, 1.5, 0));
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.6f);
    }

    /** The TRANSITION tick on which the void surges through it into {@code phase}: the clip's surge, {@link #clipLag()} behind. */
    public int surgeTick(int phase) {
        return sceneTickOf(com.celestialascent.boss.BossScene.TRANSITION, phase >= 2 ? PHASE3_SURGE : PHASE2_SURGE);
    }

    /**
     * One guard: a Sentinel Construct, a minor boss (no scenes of its own over the Colossus's), out of a rift
     * {@link #GUARD_MIN} to {@link #GUARD_MAX} blocks away on the side away from its target (it must not stand between
     * the camera and the Colossus under the title card), on ground with room for it; none without such a spot. It knows
     * this Colossus and dies with it ({@link SentinelConstruct#setGuardOf}), and starts no attack before the stage-change
     * scene it arrives in is over ({@link SentinelConstruct#holdAttacks}). It gets no tier of its own: it hits at this
     * Colossus's tier and keeps tier I's health ({@link SentinelConstruct#damageFactor}). A rush Colossus's guard shares its
     * rush ({@code setRushRun}, B2b): killed on its own it drops nothing and records nothing.
     */
    private void callGuard(ServerLevel s) {
        guardsPending = Math.max(0, guardsPending - 1);
        SentinelConstruct guard = Empire.SENTINEL.get().create(s);
        if (guard == null) return;
        LivingEntity t = getTarget();
        Vec3 away = t != null ? flatDir(t.position(), position()) : flat(getYRot() + 180);
        Vec3 home = Vec3.atBottomCenterOf(home());
        for (int k = 0; k < 16; k++) {
            Vec3 dir = away.yRot((float) Math.toRadians((random.nextDouble() - 0.5) * 160));
            double r = GUARD_MIN + random.nextDouble() * (GUARD_MAX - GUARD_MIN);
            double x = getX() + dir.x * r, z = getZ() + dir.z * r;
            if (Math.hypot(x - home.x, z - home.z) > HOME_LEASH - 4) continue;
            double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), getY(), 6);
            if (Double.isNaN(gy)) continue; // the void
            Vec3 at = new Vec3(x, gy, z);
            if (!s.noCollision(guard, guard.getDimensions(guard.getPose()).makeBoundingBox(at))) continue;
            float yaw = Telegraph.yawOf(flatDir(at, t != null ? t.position() : position()));
            guard.moveTo(at.x, at.y, at.z, Float.isNaN(yaw) ? 0 : yaw, 0);
            guard.setMinorBoss(true); // the Colossus's guards join its fight: no scenes of their own over its own
            guard.setGuardOf(this);   // it dies with the Colossus
            if (inRush()) guard.setRushRun(rushRun()); // a rush's guard drops nothing and records nothing either (B2b final fix)
            guard.holdAttacks(sceneTicksLeft() + 1); // no attack while the Colossus's stage-change scene runs
            s.addFreshEntity(guard);
            fx(EmpireFx.riftSheet(at.add(0, GUARD_RIFT * 1.35, 0), flatDir(at, t != null ? t.position() : position()), GUARD_RIFT * 1.4, RIFT_SHEET_TICKS));
            s.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, getSoundSource(), 1.5f, 0.6f);
            dismissSurplusRiftlings(s);
            return;
        }
        guard.discard();
    }

    /**
     * The pillars' feet: {@link #PILLAR_COUNT} spots {@link #PILLAR_RADIUS} blocks out (closer if need be), a third of a
     * circle apart, each on the ground where its column and the crystal's room above it are free; one without such a
     * spot (the void, a wall) is left out. Around the Colossus, or around its home when it stands so far from home that
     * pillars around it would fall outside the arena's reach. One stands right behind it and two 60 degrees to each side
     * of where it faces, so none rises between it and the players it faces under the stage change's card (rule 4.6).
     */
    private void planPillars() {
        pillarBases.clear();
        markedPillars.clear();
        Vec3 centre = position();
        Vec3 home = Vec3.atBottomCenterOf(home());
        if (Math.hypot(centre.x - home.x, centre.z - home.z) > ArenaEdits.RADIUS - PILLAR_RADIUS - 1) centre = home;
        for (int k = 0; k < PILLAR_COUNT; k++) {
            double a = Math.toRadians(150 + 360.0 * k / PILLAR_COUNT + getYRot()); // k = 1 right behind it, 0 and 2 60 degrees off its front
            BlockPos base = null;
            for (double r = PILLAR_RADIUS; r >= PILLAR_RADIUS - 4 && base == null; r -= 1) {
                BlockPos at = pillarFoot(Mth.floor(centre.x + Math.cos(a) * r), Mth.floor(centre.z + Math.sin(a) * r), centre.y);
                if (at != null && columnFree(at)) base = at;
            }
            if (base != null) pillarBases.add(base);
        }
    }

    /**
     * The foot of a pillar at column (x, z): the first free block on the ground within 8 blocks below {@code fromY} + 3,
     * a cover on the ground replaced; null without ground there. The same rule as {@code LineWall.base}, which raises the
     * column from the foot it finds (as SentinelConstruct.pylonFoot).
     */
    @Nullable
    private BlockPos pillarFoot(int x, int z, double fromY) {
        double top = ZoneGround.groundY(level(), x, z, fromY, 8);
        if (Double.isNaN(top)) return null;
        int y = Mth.ceil(top - 1e-3);
        BlockState below = level().getBlockState(new BlockPos(x, y - 1, z));
        if (below.canBeReplaced() && below.getFluidState().isEmpty() && !below.isAir()) y--;
        return new BlockPos(x, y, z);
    }

    /** Its column and the crystal's two blocks above it are free. */
    private boolean columnFree(BlockPos base) {
        for (int y = 0; y < PILLAR_HEIGHT + 2; y++) {
            if (!LineWall.free(level(), base.above(y))) return false;
        }
        return true;
    }

    private static BlockState pillarRow(int r) {
        return r == PILLAR_HEIGHT - 1 ? PILLAR_TOP : PILLAR_STONE;
    }

    /** Raises one pillar (with the fight: restored at its end); a pillar the arena refuses becomes a marked spot. */
    private void raisePillar(BlockPos base) {
        ArenaEdits.Group group = arena().group(PILLARS, ArenaEditData.FOREVER);
        LineWall pillar = LineWall.raise(this, List.of(base), PILLAR_HEIGHT, EnderColossus::pillarRow, PILLAR_ROW_DELAY, group);
        if (pillar.refused()) markedPillars.add(base);
        else level().playSound(null, base, SoundEvents.END_PORTAL_FRAME_FILL, getSoundSource(), 1.5f, 0.6f);
    }

    /**
     * Raises a pillar, or a sunk one again, at once: every missing block of its column, where the column is free (a
     * creature in it keeps it free: the pillar stays short); refused, a marked spot. At once, so a healing_crystals cut
     * short (LineWall's rows come through the attack's later()) leaves no stump under a crystal.
     */
    private void rebuildPillar(BlockPos base) {
        ArenaEdits.Group group = arena().group(PILLARS, ArenaEditData.FOREVER);
        for (int r = 0; r < PILLAR_HEIGHT; r++) {
            BlockPos p = base.above(r);
            if (level().getBlockState(p) == pillarRow(r)) continue;
            if (!LineWall.free(level(), p)) return;
            if (!group.set(p, pillarRow(r))) {
                markedPillars.add(base);
                return;
            }
        }
        level().playSound(null, base, SoundEvents.END_PORTAL_FRAME_FILL, getSoundSource(), 1.5f, 0.6f);
    }

    /** Whether a pillar stands whole (its top, its own edit, not broken). */
    private boolean pillarStands(BlockPos base) {
        return arena().positions(PILLARS).contains(base.above(PILLAR_HEIGHT - 1));
    }

    /** How many of a pillar's rows stand, from its foot up (0 for a refused one). */
    private int pillarRows(BlockPos base) {
        int n = 0;
        while (n < PILLAR_HEIGHT && level().getBlockState(base.above(n)).is(pillarRow(n).getBlock())) n++;
        return n;
    }

    /**
     * Where a crystal stands: on top of its pillar when the pillar stands whole; else {@link #MARKED_CRYSTAL_Y} over what
     * stands of it (a refused pillar's marked spot, or a pillar a creature kept short), within a sword's reach, never
     * floating out of reach over a stump.
     */
    private Vec3 crystalAt(Crystal c) {
        int rows = pillarRows(c.base);
        return Vec3.atBottomCenterOf(c.base.above(rows)).add(0, rows == PILLAR_HEIGHT ? 0 : MARKED_CRYSTAL_Y, 0);
    }

    /** A pillar sinks: its blocks go back to what they were, from the top down, a row every few ticks. */
    private void sinkPillar(BlockPos base) {
        for (int r = PILLAR_HEIGHT - 1; r >= 0; r--) {
            BlockPos p = base.above(r);
            laterUnlessDead((PILLAR_HEIGHT - 1 - r) * PILLAR_ROW_DELAY + 1, () -> arena().restore(List.of(p)));
        }
        level().playSound(null, base, SoundEvents.PISTON_CONTRACT, getSoundSource(), 1.5f, 0.5f);
    }

    /**
     * healing_crystals' impact: pillars planned now if no stage change did (loaded straight into stage 2), missing ones
     * raised at once, and a crystal on each (over the marked spot of a refused one, {@link #crystalAt}). They stand at
     * most {@link #CRYSTAL_LIFE}.
     */
    private void raiseCrystals() {
        if (pillarBases.isEmpty()) planPillars();
        for (BlockPos base : pillarBases) {
            if (!markedPillars.contains(base) && !pillarStands(base)) rebuildPillar(base); // at once
        }
        dropCrystals();
        for (BlockPos base : pillarBases) crystals.add(new Crystal(base, markedPillars.contains(base)));
        if (crystals.isEmpty()) return;
        crystalsUntil = level().getGameTime() + CRYSTAL_LIFE;
        for (Crystal c : crystals) placeCrystal(c);
        hint("healing_crystals");
        playSound(SoundEvents.BEACON_ACTIVATE, 2f, 0.6f);
    }

    /**
     * Puts a crystal's entity in place ({@link #crystalAt}: on its pillar, or over its marked spot with a steady circle
     * under it), as this Colossus's ({@link HealingCrystal#setOwner}). A crystal still at that pillar goes first: an
     * unload of the Colossus never calls its remove(), so one whose chunk stayed loaded may still stand there when it
     * loads again and puts its crystals back.
     */
    private void placeCrystal(Crystal c) {
        HealingCrystal e = Empire.HEALING_CRYSTAL.get().create(level());
        if (e == null) return;
        AABB column = new AABB(c.base).expandTowards(0, PILLAR_HEIGHT + 2, 0).deflate(0.3, 0, 0.3);
        for (HealingCrystal old : level().getEntitiesOfClass(HealingCrystal.class, column)) old.discard();
        Vec3 at = crystalAt(c);
        e.moveTo(at.x, at.y, at.z, 0, 0);
        e.setOwner(this);
        e.setBeamTarget(BlockPos.containing(position().add(0, getBbHeight() * 0.6, 0)));
        level().addFreshEntity(e);
        c.entity = e;
        if (c.marked && (c.spot == null || c.spot.isRemoved())) {
            int life = (int) Math.max(1, crystalsUntil - level().getGameTime());
            c.spot = arenaZone(Telegraph.circle(Vec3.atBottomCenterOf(c.base), 1.2).steady(), stageColor(), life);
        }
        sl().sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 10, 0.3, 0.4, 0.3, 0.05);
    }

    /**
     * The last crystal is gone, broken or expired: the next set may rise no sooner than the attack's cooldown (at least
     * {@link #CRYSTAL_LIFE}, whatever the attack pace) from now, so unbroken crystals are never renewed back to back.
     */
    private void crystalsGone() {
        BossAttack a = attack("healing_crystals");
        setCooldown(a, Math.max(cooldownLeft(a), a.cooldownAt(tuning().attackPace())));
    }

    /** Takes the crystals away without breaking them (the Colossus is gone or they are replaced). */
    private void dropCrystals() {
        for (Crystal c : crystals) {
            if (c.entity != null) c.entity.discard();
            if (c.spot != null) c.spot.discard();
        }
        crystals.clear();
        crystalsUntil = 0;
    }

    /**
     * The crystals' upkeep, every server tick: a broken one goes and its pillar sinks; one gone with its chunk comes back
     * when the chunk is there again; at their end of life the rest shatter. Outside scenes ({@code heal}) each one mends
     * the Colossus {@link #CRYSTAL_HEAL} of its max health without the per-player bonus ({@link #healBase()}) every
     * {@link #CRYSTAL_HEAL_EVERY} ticks, its beam on its chest.
     */
    private void crystalTick(boolean heal) {
        if (crystals.isEmpty()) return;
        long now = level().getGameTime();
        if (now >= crystalsUntil) {
            for (Crystal c : new ArrayList<>(crystals)) {
                if (c.entity != null && !c.entity.isRemoved()) c.entity.shatter();
                if (!c.marked) sinkPillar(c.base);
            }
            dropCrystals();
            crystalsGone();
            return;
        }
        crystals.removeIf(c -> {
            if (!c.broken()) return false;
            if (c.spot != null) c.spot.discard();
            if (!c.marked) sinkPillar(c.base);
            return true;
        });
        BlockPos chest = BlockPos.containing(position().add(0, getBbHeight() * 0.6, 0));
        for (Crystal c : crystals) {
            if ((c.entity == null || c.entity.isRemoved()) && level().isLoaded(c.base)) placeCrystal(c);
            if (c.entity != null && !c.entity.isRemoved() && !chest.equals(c.entity.getBeamTarget())) c.entity.setBeamTarget(chest);
        }
        if (crystals.isEmpty()) {
            crystalsUntil = 0;
            crystalsGone();
            return;
        }
        if (!heal || ++crystalClock % CRYSTAL_HEAL_EVERY != 0 || isDeadOrDying()) return;
        int live = (int) crystals.stream().filter(c -> c.entity != null && !c.entity.isRemoved()).count();
        if (live > 0) heal(healBase() * CRYSTAL_HEAL * live);
    }

    /** The healing crystals standing now (a GameTest hook; server). */
    public List<HealingCrystal> healingCrystals() {
        List<HealingCrystal> out = new ArrayList<>();
        for (Crystal c : crystals) if (c.entity != null && !c.entity.isRemoved()) out.add(c.entity);
        return out;
    }

    /** The pillars' feet planned (a GameTest hook), and those refused (marked spots). */
    public List<BlockPos> pillarBases() {
        return List.copyOf(pillarBases);
    }

    public Set<BlockPos> markedPillars() {
        return Set.copyOf(markedPillars);
    }

    // ------------------------------------------------------------------ passive, lifecycle

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) return;
        // Healing waits through scenes (it is invulnerable then, and nothing else of the fight runs).
        crystalTick(!inScene());
        // Its ambient: a puff of void motes drifting up round it (they stay where they rose; the next follows it).
        if (tickCount % AMBIENT_EVERY == 0 && !isDeadOrDying()) {
            fx(Fx2.motes(position(), getBbWidth() * 0.75 + 0.6, getBbHeight() * 0.9, AMBIENT_EVERY + 20).density(0.5).wind(0, 0.6, 0));
        }
    }

    /** Ticks between two of its ambient puffs of void motes. */
    private static final int AMBIENT_EVERY = 40;

    /** The rifts' fire (outside scenes, so also while staggered). */
    @Override
    protected void passiveTick(LivingEntity target) {
        riftTick();
    }

    /**
     * As it dies: its crystals shatter, its rifts close, its bullets in flight burst, and its guards die with it
     * ({@link CelestialBoss#dieWithParent}: no loot, no XP, nobody's kill). Only once it has really died: an event may
     * cancel the death, and a Colossus that lives on keeps them.
     */
    @Override
    public void die(DamageSource src) {
        boolean wasDead = dead;
        super.die(src);
        if (level().isClientSide || wasDead || !dead) return;
        for (Crystal c : crystals) if (c.entity != null && !c.entity.isRemoved()) c.entity.shatter();
        dropCrystals();
        closeRifts();
        dropBullets();
        held = null;
        for (SentinelConstruct g : guards()) g.dieWithParent();
    }

    /**
     * Its Riftlings fill only what its guards leave of {@link #addCap()}: the guards alive and those the stage change has
     * called but that are still stepping out (the framework calls its minions first). The framework's cap of minions
     * ({@link #maxMinions()}) stays; {@code n} is how many more to add.
     */
    @Override
    public int summonMinions(int n) {
        // guards() counts only guards within GUARD_REACH (64), a guard's own leash and death range: a far guard holds no slot.
        int guards = (int) guards().stream().filter(g -> g.isAlive()).count() + guardsPending;
        return super.summonMinions(Math.min(n, Math.max(0, addCap() - guards - minionCount())));
    }

    /**
     * A guard has joined: while its guards and Riftlings alive stand over {@link #addCap()}, the youngest Riftling (the one
     * least invested in the fight) goes back into a rift: discarded (no drops, no XP), with a small rift and a sound where
     * it stood. The guards are never cut (they are the 1.x stage change). {@code tickCount} is not saved: after a reload
     * "youngest" falls back to the list order, which is harmless (the cap holds all the same).
     */
    private void dismissSurplusRiftlings(ServerLevel s) {
        while (true) {
            // guards() counts only guards within GUARD_REACH (64), a guard's own leash and death range: a far guard holds no slot.
            int guards = (int) guards().stream().filter(g -> g.isAlive()).count();
            List<BossMinion> rifts = minions();
            if (rifts.isEmpty() || guards + rifts.size() <= addCap()) return;
            BossMinion youngest = rifts.get(0);
            for (BossMinion m : rifts) if (m.tickCount < youngest.tickCount) youngest = m;
            Vec3 at = youngest.position();
            fx(EmpireFx.riftSheet(at.add(0, 0.5, 0), flatDir(at, position()), 0.8, RIFT_SHEET_TICKS));
            s.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, getSoundSource(), 1.0f, 1.2f);
            youngest.discard();
        }
    }

    /** Its guards within {@link #GUARD_REACH} (those its stage changes called); one farther finds it on its own check. */
    private List<SentinelConstruct> guards() {
        UUID id = getUUID();
        return level().getEntitiesOfClass(SentinelConstruct.class, getBoundingBox().inflate(GUARD_REACH), g -> id.equals(g.guardOf()));
    }

    /**
     * Whether the 3x3 chunks around {@code pos} all have their entities loaded: something looked for there and not
     * found is gone, not still loading (BossMinion's rule; its crystals and its guards look for it so).
     */
    static boolean entitiesLoadedAround(ServerLevel sl, BlockPos pos) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!sl.areEntitiesLoaded(ChunkPos.asLong(cx + dx, cz + dz))) return false;
            }
        }
        return true;
    }

    /**
     * Its shulker bullets still in flight burst: once it is gone a bullet has no owner to hit through
     * ({@link Bullets}) and would hit as vanilla's (10 s of levitation).
     */
    private void dropBullets() {
        for (ShulkerBullet b : level().getEntitiesOfClass(ShulkerBullet.class, getBoundingBox().inflate(64), b -> b.getOwner() == this)) {
            sl().sendParticles(ParticleTypes.REVERSE_PORTAL, b.getX(), b.getY(), b.getZ(), 5, 0.1, 0.1, 0.1, 0.08);
            b.discard();
        }
    }

    /**
     * Its beams, rifts, crystals and bullets go with it at once, and its living guards with it, quietly (discarded; dying
     * ones finish their death). A chunk unload never comes here: it goes through setRemoved(UNLOADED_TO_CHUNK), which
     * keeps everything saved (its crystals' and rifts' record, its bullets, its guards). What it leaves standing in chunks
     * that stay loaded then looks after itself: its crystals leave on their own once their owner is gone
     * ({@link HealingCrystal}), its rifts' displays end with their lifetime, its bullets burst harmlessly
     * ({@link Bullets}), its guards wait for it ({@link SentinelConstruct#guardOf}); and as it loads again it puts its
     * crystals and rifts back over anything left at their spots. The unload reasons are checked anyway, as the framework
     * does.
     */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            boolean forGood = reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER;
            // (Its effects end with it: the framework's.) The intro's portal frames and the death's void go with it (each piece also has its own lifetime, and Fx displays
            // never load back from disk: an unload that keeps their chunk loaded leaves them only until that runs out).
            for (PortalPiece p : portal) p.display().discard();
            for (PortalPiece p : deathVoid) p.display().discard();
            portal = List.of();
            deathVoid = List.of();
            if (forGood) dropBullets();
            for (Rift r : rifts) r.close();
            for (Crystal c : crystals) {
                if (c.entity != null) c.entity.discard();
                if (c.spot != null) c.spot.discard();
            }
            if (forGood) {
                crystals.clear();
                rifts.clear();
                for (SentinelConstruct g : guards()) if (!g.isDeadOrDying()) g.discard();
            }
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("PillarBases", new LongArrayTag(pillarBases.stream().mapToLong(BlockPos::asLong).toArray()));
        tag.put("MarkedPillars", new LongArrayTag(markedPillars.stream().mapToLong(BlockPos::asLong).toArray()));
        if (!crystals.isEmpty()) {
            tag.put("Crystals", new LongArrayTag(crystals.stream().mapToLong(c -> c.base.asLong()).toArray()));
            tag.putLong("CrystalsUntil", crystalsUntil);
        }
        if (!rifts.isEmpty()) {
            ListTag list = new ListTag();
            for (Rift r : rifts) {
                CompoundTag t = new CompoundTag();
                t.putDouble("X", r.at.x);
                t.putDouble("Y", r.at.y);
                t.putDouble("Z", r.at.z);
                list.add(t);
            }
            tag.put("Rifts", list);
            tag.putLong("RiftsFrom", riftsFrom);
            tag.putLong("RiftsUntil", riftsUntil);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        pillarBases.clear();
        markedPillars.clear();
        crystals.clear();
        rifts.clear();
        for (long p : tag.getLongArray("PillarBases")) pillarBases.add(BlockPos.of(p));
        for (long p : tag.getLongArray("MarkedPillars")) markedPillars.add(BlockPos.of(p));
        for (long p : tag.getLongArray("Crystals")) {
            BlockPos base = BlockPos.of(p);
            crystals.add(new Crystal(base, markedPillars.contains(base)));
        }
        crystalsUntil = tag.getLong("CrystalsUntil");
        for (Tag t : tag.getList("Rifts", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            rifts.add(new Rift(new Vec3(c.getDouble("X"), c.getDouble("Y"), c.getDouble("Z"))));
        }
        riftsFrom = tag.getLong("RiftsFrom");
        riftsUntil = tag.getLong("RiftsUntil");
    }

    // ------------------------------------------------------------------ timings, animations, intro and death

    /**
     * The timings its clips are made to beyond each attack's windows (ender_colossus_anims.py reads them): where it holds
     * the ambush's victim, the rift steps, the throw, the beam's sweep, the barrage's shots, the tether's flare, the lift
     * and the slam of its gravity moves, and the moments of its scene clips the server times its effects to
     * ({@link #onIntro}, {@link #onPhaseChange}, {@link #deathFx}), with the points those effects come from.
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        exportWalk(x);
        x.point("ambush_grip", AMBUSH_GRIP);
        x.point("intro_grip_right", INTRO_GRIP_RIGHT);
        x.point("intro_grip_left", INTRO_GRIP_LEFT);
        for (int k = 0; k < DEATH_CRACK_AT.size(); k++) x.point("death_crack_" + DEATH_CRACK_PARTS.get(k), DEATH_CRACK_AT.get(k));
        x.beat("attack.ender_beam", "sweep_end", attack("ender_beam").impactTick() + BEAM_ACTIVE - 1);
        x.beat("attack.rift_blink", "step", BLINK_AT);
        x.beat("attack.portal_ambush", "step", AMBUSH_AT);
        x.beat("attack.portal_ambush", "throw", attack("portal_ambush").impactTick() + AMBUSH_HOLD);
        x.beat("attack.sky_inversion", "flare", SKY_WINDUP - 5);
        int barrageAt = attack("shulker_barrage").impactTick();
        int[] shots = new int[BARRAGE_SHOTS];
        for (int k = 0; k < BARRAGE_SHOTS; k++) shots[k] = barrageAt + k * BARRAGE_EVERY;
        x.beat("attack.shulker_barrage", "shots", shots);
        x.beat("attack.inversion", "slam", attack("inversion").impactTick() + INVERSION_HOLD);
        x.beat("attack.gravity_well", "lift", WELL_LIFT_AT);
        x.beat("intro", "grip", INTRO_GRIP);
        x.beat("intro", "out", INTRO_OUT);
        x.beat("intro", "close", INTRO_CLOSE);
        x.beat("intro", "roar", INTRO_ROAR);
        x.beat("phase2", "surge", PHASE2_SURGE);
        x.beat("phase3", "surge", PHASE3_SURGE);
        x.beat("death", "cracks", DEATH_CRACKS.stream().mapToInt(Integer::intValue).toArray());
        x.beat("death", "void", DEATH_VOID);
        x.beat("death", "collapse", DEATH_COLLAPSE);
        x.beat("death", "close", DEATH_CLOSE);
    }

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /** The intro's portal frames while they stand (server): discarded with the Colossus; each has its own lifetime too. */
    private List<PortalPiece> portal = List.of();
    /** The death's void (it has no frames: an empty list, kept for the old bookkeeping). */
    private List<PortalPiece> deathVoid = List.of();
    /** The intro's rift and the death's void (Fx 2.0 whirlpools of void) while they turn. */
    private Fx2.Handle portalFx = Fx2.Handle.NONE, voidFx = Fx2.Handle.NONE;

    /**
     * The intro, in step with its clip ({@link #sceneTickOf}): an End portal opens on the ground under it (a black pool in
     * a violet rim, a ring of portal frames with their eyes rising round it); its fists grip the rim with a puff of end
     * stone dust, the portal closes once it stands on both feet, and it roars. Each beat only if the scene
     * ({@code ticks} long) shows it: the veterans' 40-tick intro cuts the clip before the roar, so it has none (else it
     * would ring and growl some 30 ticks into the fight, for a roar the cut clip never shows). The grip and the roar are
     * the Colossus's own ({@link #laterUnlessDead}: one killed mid-intro neither grips nor roars while it dies); the
     * portal closes unless the Colossus was removed ({@link #laterUnlessRemoved}: one killed mid-intro still shuts it), by
     * the end of the scene at the latest. With no ground under it (nothing to open a portal in) only the sounds play.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        int close = Math.min(sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_CLOSE), ticks);
        List<PortalPiece> pieces = openPortal(s, PORTAL_RADIUS, true, close + PORTAL_SHUT + 2);
        portal = pieces;
        playSound(SoundEvents.END_PORTAL_SPAWN, 1.5f, 0.8f);
        if (introGripTick() < ticks) laterUnlessDead(introGripTick(), () -> {
            BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.END_STONE.defaultBlockState());
            for (Vec3 g : List.of(INTRO_GRIP_RIGHT, INTRO_GRIP_LEFT)) {
                Vec3 p = modelPoint(g);
                s.sendParticles(dust, p.x, p.y + 0.1, p.z, 12, 0.3, 0.05, 0.3, 0.1);
                fx(Fx2.debris(p.add(0, 0.2, 0), p, 0.9, Fx2.Piece.END_STONE, 22).count(5).height(0.8).inner(0.22));
            }
            playSound(SoundEvents.STONE_BREAK, 2f, 0.5f);
        });
        laterUnlessRemoved(close, () -> {
            shutPortal(pieces);
            playSound(SoundEvents.END_PORTAL_FRAME_FILL, 1.5f, 0.5f);
        });
        laterUnlessRemoved(close + PORTAL_SHUT + 2, () -> {
            if (portal == pieces) portal = List.of();
        });
        if (introRoarTick() < ticks) laterUnlessDead(introRoarTick(), () -> {
            fx(roarSpec(floor(position())));
            playSound(SoundEvents.ENDER_DRAGON_GROWL, 2.5f, 0.6f);
        });
    }

    /** The roar's ring of void running out round its feet. */
    public static Fx2.Spec roarSpec(Vec3 feet) {
        return Fx2.pool(feet, 3.6, 18).inner(2.8).material(Fx2.Material.VOID);
    }

    /** The INTRO tick on which its fists grip the portal's rim: the clip's {@link #INTRO_GRIP}, {@link #clipLag()} behind. */
    public int introGripTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_GRIP);
    }

    /** The INTRO tick on which it roars: the clip's {@link #INTRO_ROAR}. */
    public int introRoarTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.INTRO, INTRO_ROAR);
    }

    /** One piece of a portal: its display and its open and shut shapes (it opens from the shut one). */
    private record PortalPiece(Display.BlockDisplay display, Transformation open, Transformation shut) {}

    /**
     * A portal on the ground under it ({@code frames}: the intro's End portal, a ring of portal frames
     * {@link #PORTAL_FRAMES} out; else the death's void): a black pool in a violet rim, which grows from nothing over
     * {@link #PORTAL_OPEN} ticks, gone after {@code life} ticks whatever happens. Square to its body (one square's sides
     * face its front and its sides, the frames start at its right), so its intro fists always come down on the rim
     * ({@link #portalEdgesToward}). None without ground under it.
     */
    private List<PortalPiece> openPortal(ServerLevel s, double radius, boolean frames, int life) {
        double gy = ZoneGround.groundY(level(), getBlockX(), getBlockZ(), getY(), 6);
        if (Double.isNaN(gy)) return List.of();
        Vec3 at = new Vec3(getX(), gy, getZ());
        portalTurn = -yBodyRot * Mth.DEG_TO_RAD;
        // The rift itself: a whirlpool of void turning on the ground under it (it opens and closes over its own ticks).
        Fx2.Handle rift = fx(portalSpec(at, radius, life - 2));
        if (frames) portalFx = rift;
        else voidFx = rift;
        List<PortalPiece> out = new ArrayList<>();
        if (frames) {
            BlockState frame = Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(net.minecraft.world.level.block.EndPortalFrameBlock.HAS_EYE, true);
            float right = (yBodyRot + 180) * Mth.DEG_TO_RAD; // its right, as an angle from +x toward +z
            for (int k = 0; k < 12; k++) {
                float a = right + Mth.TWO_PI * k / 12;
                Vec3 o = new Vec3(Mth.cos(a) * PORTAL_FRAMES, 0, Mth.sin(a) * PORTAL_FRAMES);
                out.add(portalPiece(s, at, frame, frameShape(o, a, 0), frameShape(o, a, -0.8f), life, false));
            }
        }
        return out;
    }

    /** A rift on the ground: a whirlpool of void {@code radius} wide at {@code at}, its eye a fifth of that, for {@code ticks}. */
    public static Fx2.Spec portalSpec(Vec3 at, double radius, int ticks) {
        return Fx2.whirlpool(at, radius, Math.max(1, ticks)).inner(radius * 0.2).material(Fx2.Material.VOID);
    }

    /** The intro's rift and the death's void while they turn (a GameTest hook, server). */
    public List<Fx2.Handle> portalEffects() {
        List<Fx2.Handle> out = new ArrayList<>();
        if (portalFx.running()) out.add(portalFx);
        if (voidFx.running()) out.add(voidFx);
        return out;
    }

    /** The turn (radians, a display's rotation about y) of the last portal it opened: square to its body then. */
    private float portalTurn;

    /**
     * The intro portal's pool edge and rim edge toward {@code p} (blocks from its middle, in p's direction), as the last
     * portal it opened stands: its fists' grips must lie between the two (a GameTest hook, server).
     */
    public double[] portalEdgesToward(Vec3 p) {
        // A whirlpool is round: its lip runs round it PORTAL_RIM inside its edge, whatever the direction.
        return new double[]{PORTAL_RADIUS - PORTAL_RIM, PORTAL_RADIUS};
    }

    private PortalPiece portalPiece(ServerLevel s, Vec3 at, BlockState state, Transformation open, Transformation shut, int life, boolean glow) {
        Display.BlockDisplay d = Fx.block(s, at, state, shut, life);
        if (glow) d.setBrightnessOverride(new Brightness(15, 15));
        laterUnlessRemoved(2, () -> Fx.reshape(d, open, PORTAL_OPEN)); // the client needs its first state to ease from
        return new PortalPiece(d, open, shut);
    }

    /** A portal closes: its frames ease back into their shut shape (they sink); the rift closes over its own last ticks. */
    private static void shutPortal(List<PortalPiece> pieces) {
        for (PortalPiece p : pieces) Fx.reshape(p.display(), p.shut(), PORTAL_SHUT);
    }

    /** A portal frame block (0.8 wide) at offset {@code o}, its inner side to the centre, its foot {@code y} up. */
    private static Transformation frameShape(Vec3 o, float angle, float y) {
        Quaternionf rot = new Quaternionf().rotateY(-angle - Mth.HALF_PI);
        Vector3f t = new Vector3f(-0.4f, 0, -0.4f).rotate(rot).add((float) o.x, y, (float) o.z);
        return new Transformation(t, rot, new Vector3f(0.8f, 0.8f, 0.8f), new Quaternionf());
    }

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body): a burst of void at its core as
     * the blow lands, a crack of void light where each part breaks off (a puff of end stone and a fragment flying off, just
     * outside the body), the void opening under it as it kneels, the collapse into it with fragments of end stone and
     * purpur flying apart, and the void closing. Each on the tick the clip shows its beat ({@link #sceneTickOf}), in the
     * plain 80-tick death too. Nothing pushes anyone: every effect is particles and displays with lifetimes of their own.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // Worked out once as the death begins (the scene's speed is fixed for the whole scene).
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 c = core();
            fx(Fx2.dome(c.subtract(0, 0.7, 0), 0.7, 8).with(Fx2.SPHERE).height(0.7).material(Fx2.Material.VOID).with(Fx2.NO_BAND));
            playSound(SoundEvents.ENDER_DRAGON_HURT, 2f, 0.5f);
        }
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.END_STONE.defaultBlockState());
        for (int k = 0; k < beats.cracks().length; k++) {
            if (deathTime != beats.cracks()[k]) continue;
            Vec3 p = modelPoint(DEATH_CRACK_AT.get(k));
            sl.sendParticles(dust, p.x, p.y, p.z, 10, 0.2, 0.2, 0.2, 0.12);
            Vec3 out = p.subtract(position().add(0, p.y - getY(), 0));
            out = out.lengthSqr() < 1e-4 ? flat(yBodyRot) : out.normalize();
            // the part breaks off: chunks of end stone thrown out from it, landing round its feet
            Vec3 land = floor(p.add(out.scale(2.2)));
            fx(Fx2.debris(p, land, 1.0, Fx2.Piece.END_STONE, 40).count(4).height(0.6).inner(0.4).seed(0x5EED00L + k));
            playSound(SoundEvents.STONE_BREAK, 1.5f, 0.6f + 0.1f * k);
            playSound(SoundEvents.ENDER_EYE_DEATH, 1.2f, 0.8f - 0.1f * k);
        }
        if (deathTime == beats.voidOpen()) {
            deathVoid = openPortal(sl, VOID_RADIUS, false, beats.close() - beats.voidOpen() + PORTAL_SHUT + 2);
            playSound(SoundEvents.PORTAL_TRIGGER, 1.0f, 0.5f);
            playSound(SoundEvents.END_PORTAL_SPAWN, 1.2f, 0.5f);
        }
        if (deathTime == beats.collapse()) {
            // It collapses into the void: a shell of void folds in over it, fragments of its end stone and purpur shell fly
            // apart and clatter down round the void, void motes rush up.
            Vec3 mid = position().add(0, 1.4, 0), feet = floor(position());
            fx(Fx2.dome(feet, 3.2, 12).height(3.4).material(Fx2.Material.VOID).with(Fx2.RIM)); // a shell of void, its edge glowing
            fx(Fx2.debris(mid, feet, 5.0, Fx2.Piece.END_STONE, 70).count(12).height(2.2).inner(0.45).seed(0xC0111AL));
            fx(Fx2.debris(mid, feet, 5.0, Fx2.Piece.ARMOR, 70).count(5).height(2.6).inner(0.5).color(PURPUR_TINT).seed(0xC0111BL));
            fx(Fx2.debris(mid, feet, 4.0, Fx2.Piece.ARMOR, 70).count(3).height(2.0).inner(0.45).color(OBSIDIAN_TINT).seed(0xC0111CL));
            fx(Fx2.motes(feet, VOID_RADIUS + 0.5, 7, 40).density(2).wind(0, 3.5, 0));
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
            playSound(SoundEvents.ENDER_DRAGON_DEATH, 0.8f, 1.4f);
        }
        if (deathTime == beats.close()) {
            shutPortal(deathVoid);
            playSound(SoundEvents.END_PORTAL_FRAME_FILL, 1.2f, 0.5f);
        }
    }

    /** The DEATH tick it collapses into the void (the clip's {@link #DEATH_COLLAPSE} + 1), in either mode. */
    public int deathCollapseTick() {
        return sceneTickOf(com.celestialascent.boss.BossScene.DEATH, DEATH_COLLAPSE + 1);
    }

    /**
     * The DEATH ticks of the death clip's beats: the blow (clip tick 2), each crack (2 after its tick, where the part
     * flies), the void opening, the collapse, the void closing.
     */
    private record DeathBeats(int blow, int[] cracks, int voidOpen, int collapse, int close) {
        static DeathBeats of(EnderColossus c) {
            com.celestialascent.boss.BossScene d = com.celestialascent.boss.BossScene.DEATH;
            int[] cracks = new int[DEATH_CRACKS.size()];
            for (int k = 0; k < cracks.length; k++) cracks[k] = c.sceneTickOf(d, DEATH_CRACKS.get(k) + 2);
            return new DeathBeats(c.sceneTickOf(d, 2), cracks, c.sceneTickOf(d, DEATH_VOID), c.deathCollapseTick(),
                    c.sceneTickOf(d, DEATH_CLOSE));
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The intro's portal and the death's void standing now (their displays; a GameTest hook, server). */
    public List<Display.BlockDisplay> portalDisplays() {
        List<Display.BlockDisplay> out = new ArrayList<>();
        for (PortalPiece p : portal) if (!p.display().isRemoved()) out.add(p.display());
        for (PortalPiece p : deathVoid) if (!p.display().isRemoved()) out.add(p.display());
        return out;
    }
}
