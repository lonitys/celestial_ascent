package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Magma Titan (600 HP), on the 2.0 framework (docs/bosses2/LANE-NOTES-titans.md has its decisions and numbers).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: meteor (volleys of meteors on warning circles at every player), eruption (a circle round it),
 *       flame_breath (a cone, aimed as it starts), magma_fist (the gap closer: it charges at its target and punches the
 *       ground; a line of magma cracks runs on from the fist) and fire_geyser (anti-air: a geyser of fire bursts up
 *       under a flier and grounds it);</li>
 *   <li>stage 2 adds lava_pool (a lava pool under every player), obsidian_shell (a shell of obsidian with
 *       {@link #SHELL_SHARE} of its max health: while it holds, the titan loses {@link #SHELL_CUT} less health; broken,
 *       it staggers the titan) and lava_geysers ({@link #GEYSERS} geysers under the players, warning circles). The combo
 *       magma_surge chains magma_fist, eruption and lava_geysers;</li>
 *   <li>stage 3 adds cataclysm (the ultimate: six glowing fissures erupt, then six more, turned) and molten_rain
 *       (magma globs fall on warning circles round it for 5 s, hitting a creature at most {@link #RAIN_HITS} times); from
 *       stage 3 the heat round it scorches (an aura).</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on its first tick) and RECOVERY.
 *
 * <p>It sets nothing alight: every burn of 1.x is folded into its hits (vanilla fire ticks swallowed designed hits, and
 * Fire Resistance erased them), and no lava or fire is ever placed. Its arena: as stage 2 begins, magma cracks run out
 * from it ({@link #CRACK_LINES} jagged lines of magma blocks, fight-long arena edits tagged {@link #CRACKS}); as stage 3
 * begins, {@link #STREAM_COUNT} lava streams flow out from it: steady zones that burn whoever stands in them all fight
 * long ({@link #STREAM_DAMAGE} every {@link #STREAM_EVERY} ticks), the ground under them turned to magma (edits tagged
 * {@link #STREAMS}), never under a creature. Without arena edits the cracks are hazards for a while and the streams are
 * their zones alone. Its magma (cracks, stream ground, magma_fist's line) burns on its burn clock, not as vanilla's hot
 * floor, with the hot floor's escapes (sneaking, Frost Walker, Fire Resistance, fire immunity: {@link MagmaHotFloor}),
 * and every damage over time it deals one player in a second together (streams, the heat, pools, its magma or a crack
 * hazard) stays under {@link #BURN_CAP} (B1). The shapes (pools, streams, fissures, geysers, falling globs) are where
 * Fx 2.0 will draw real lava.
 * A hidden target: it melts through the cover ({@link #breakCover}).
 *
 * <p>Its scenes (tools/art/titans/magma_titan_anims.py, timed through {@link #exportTimings}): the intro bursts a crust of
 * cooled rock ({@link #onIntro}), the stage changes strike its fists onto the ground on the clip's beat (the cracks run,
 * the streams flow), the death kneels, slumps onto its fists and crumbles ({@link #deathFx}).
 */
public class MagmaTitan extends TitanBoss {
    // ---- meteor ----
    /** Volleys of meteors, ticks between them, and ticks a meteor falls (its circle fills meanwhile). */
    public static final int METEOR_VOLLEYS = 3, METEOR_EVERY = 12, METEOR_FALL = 20;
    public static final double METEOR_RADIUS = 2.5;
    public static final float METEOR_DAMAGE = 13;
    /** A meteor's size (a lava bomb's, blocks): a molten boulder. */
    public static final double METEOR_SIZE = 1.1;
    // ---- eruption ----
    public static final double ERUPTION_RADIUS = 6;
    public static final float ERUPTION_DAMAGE = 16;
    // ---- flame_breath ----
    public static final double BREATH_HALF_ANGLE = 28, BREATH_REACH = 10;
    /** Ticks between the breath's hits (each victim once per hit: no damage cooldown swallows one). */
    public static final int BREATH_EVERY = 12, BREATH_HITS = 3;
    public static final float BREATH_DAMAGE = 4;
    // ---- magma_fist (gap closer) ----
    /** The charge: it stops {@link #FIST_STOP} short of its target's centre, at most {@link #FIST_SLIDE_MAX} blocks, in {@link #FIST_SLIDE_TICKS} ticks. */
    public static final double FIST_STOP = 3, FIST_SLIDE_MAX = 14, FIST_REACH = 2.2, PUNCH_RADIUS = 2.5;
    public static final int FIST_SLIDE_TICKS = 6;
    /** The crack line beyond the punch: its length (one block a tick), half width, and how long its magma stays. */
    public static final int CRACK_LENGTH = 10, FIST_CRACK_TICKS = 200;
    public static final double CRACK_HALF_WIDTH = 1.0;
    public static final float FIST_DAMAGE = 15, CRACK_DAMAGE = 13;
    private static final int FIST_WINDUP = 14;
    // ---- fire_geyser (anti-air) ----
    public static final double GEYSER_RANGE = 40;
    /**
     * Ticks the ground under the flier bubbles before the geyser bursts; ticks the geyser's jet lives (up in 2.5), and how
     * long before the impact it shoots up (its head at the flier on the impact).
     */
    public static final int GEYSER_TELL = 8, GEYSER_TICKS = 10, FIRE_JET_LEAD = 3;
    public static final float FIRE_GEYSER_DAMAGE = 13;
    // ---- the burn clock (every damage over time) ----
    /**
     * The one clock of its damage over time: streams, the heat, the pools, its magma under a player's feet and the crack
     * hazards all burn on game time {@code % BURN_EVERY == 0}, one summed hit per victim per pulse, cut to
     * {@link #BURN_CAP}, so none lands inside another's damage cooldown.
     */
    public static final int BURN_EVERY = 20;
    /**
     * The most the burn clock deals one victim per pulse, every burn it stands in together (B1 balance, rule R3: half the
     * titan's typical hit per second; docs/bosses2/BALANCE.md). Without it all of them came to 4 + 1 + 5 + 1 = 11 a
     * second.
     */
    public static final float BURN_CAP = 6.5f;

    /** A pulse's summed burns, cut to {@link #BURN_CAP}. */
    public static float cappedBurn(float sum) {
        return Math.min(sum, BURN_CAP);
    }
    // ---- lava_pool ----
    public static final double POOL_RADIUS = 2.5;
    /** A pool burns {@link #POOL_PULSES} times on the burn clock (its zone stands at most {@link #POOL_TICKS} + 1 ticks), then goes. */
    public static final int POOL_TICKS = 100, POOL_EVERY = BURN_EVERY, POOL_PULSES = 5;
    public static final float POOL_DAMAGE = 5;
    // ---- obsidian_shell ----
    /** The shell's health, as a share of the titan's max health; the share of health a hit takes the titan loses less. */
    public static final float SHELL_SHARE = 0.15f, SHELL_CUT = 0.5f;
    /** Ticks the shell holds at most (it crumbles then, no stagger). */
    public static final int SHELL_TICKS = 400;
    /** Obsidian plates of the shell (one falls off for each share of the shell's health lost). */
    public static final int SHELL_PLATES = 8;
    // ---- lava_geysers ----
    public static final int GEYSERS = 5;
    public static final double GEYSER_RADIUS = 1.6, GEYSER_LIFT = 0.95;
    public static final float GEYSER_DAMAGE = 14;
    // ---- cataclysm (ultimate) ----
    public static final int FISSURES = 6;
    public static final double FISSURE_FROM = 2, FISSURE_TO = 16, FISSURE_HALF_WIDTH = 1.0;
    /** Ticks after the impact on which the second set of fissures shows, and on which it erupts. */
    public static final int FISSURE_SECOND_SHOWN = 12, FISSURE_SECOND = 30;
    public static final float FISSURE_DAMAGE = 14;
    // ---- molten_rain ----
    /**
     * Volleys of globs, ticks between them (each player's glob at most once in that time), ticks a glob falls. Every
     * volley falls, whoever the rain has hit (B1: the volleys set the attack's length and its animation beats), but a
     * player whose {@link #RAIN_HITS} hits have landed or are falling gets no more aimed globs, and the strays pass over
     * one it has hit that often.
     */
    public static final int RAIN_VOLLEYS = 7, RAIN_EVERY = 14, RAIN_FALL = 16, RAIN_STRAYS = 3;
    public static final double RAIN_RADIUS = 12, GLOB_RADIUS = 1.5;
    /**
     * A player's aimed glob lands at most {@code RAIN_AIM_SPREAD} off its feet; a stray lands {@code RAIN_STRAY_MIN} to
     * {@link #RAIN_RADIUS} from where the titan stood.
     */
    public static final double RAIN_AIM_SPREAD = 0.8, RAIN_STRAY_MIN = 3;
    /** A glob's size (a lava bomb's, blocks). */
    public static final double GLOB_SIZE = 0.6;
    /** B1 balance, rule R1: within half and twice the titan's typical hit (docs/bosses2/BALANCE.md). */
    public static final float GLOB_DAMAGE = 6.5f;
    /**
     * B1 balance, rule R2: one rain deals at most 2.5 typical hits to a player who stands still; its later globs pass over
     * a player it has hit RAIN_HITS times. Counts landed hits per creature over all the volleys of one cast. No glob is
     * aimed at a player whose hits landed and its own aimed globs still falling come to RAIN_HITS (no warning circle that
     * cannot hurt it); a stray glob passes over a creature hit RAIN_HITS times. At {@link #RAIN_VOLLEYS} or more it never
     * binds (a creature is hit at most once a volley).
     */
    public static final int RAIN_HITS = 5;
    // ---- the heat (stage 3 aura) ----
    public static final double AURA_RADIUS = 4.5;
    public static final int AURA_EVERY = BURN_EVERY;
    public static final float AURA_DAMAGE = 1;
    // ---- the arena ----
    /** Arena-edit tag of the stage-2 magma cracks, of the stage-3 streams' ground and of magma_fist's crack line. */
    public static final String CRACKS = "magma_cracks", STREAMS = "magma_streams", FIST_CRACKS = "magma_fist_cracks";
    /** Clip tick of the stage change on which its fists strike the ground and it cracks (stage 2) or the streams flow (stage 3). */
    public static final int PHASE_BEAT = 14;
    public static final int CRACK_LINES = 7;
    public static final double CRACK_FROM = 3, CRACK_TO = 14;
    /** Ticks the hazard of a crack line lasts whose magma could not be placed (no arena edits). */
    public static final int CRACK_FALLBACK_TICKS = 600;
    /**
     * A crack's burn on the burn clock: a crack hazard's (its magma refused), or its own magma under a player's feet
     * or stepped on since the last pulse ({@link #burnedByItsMagma}, with the hot floor's escapes; vanilla's hot floor, 1
     * a hit, is refused there: {@link MagmaHotFloor}). Once a pulse however many. A crack hazard is the titan's own and
     * burns whatever escapes the floor's burn.
     */
    public static final float CRACK_FALLBACK_DAMAGE = 1;
    public static final int STREAM_COUNT = 3, STREAM_SEGMENTS = 4;
    public static final double STREAM_FROM = 3, STREAM_TO = 14, STREAM_HALF_WIDTH = 1.0;
    /** Ticks between a stream's burns (the burn clock), and between two steps of its (moving, so steady at full strength) zones. */
    public static final int STREAM_EVERY = BURN_EVERY, STREAM_ZONE_EVERY = 40;
    public static final float STREAM_DAMAGE = 4;
    /** How far from home the shrine's own floor (polished blackstone) may crack; natural ground cracks anywhere. */
    public static final double SHRINE_RADIUS = 16;

    private static final BlockState MAGMA = Blocks.MAGMA_BLOCK.defaultBlockState();
    /** The magma shrine's floor (tools/make_shrines.py): it cracks too, near home. */
    private static final Set<Block> SHRINE_FLOOR = Set.of(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS,
            Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE);
    private static final ResourceLocation ENRAGE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "magma_enrage");

    public MagmaTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override public Element element() { return Element.MAGMA; }
    @Override public double baseMaxHealth() { return 600; }
    /** A few drips of lava off its body (vanilla's lava particle, a checkered square, is too coarse for its look). */
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.DRIPPING_LAVA; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Titans.MAGMA_BROOD.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    /** Where the running attack was aimed from and toward (flat), the zone (or zones) it showed, and its target then. */
    private Vec3 aimFrom, aimDir;
    private Telegraph aimZone, aimZone2;
    private List<Telegraph> aimZones = List.of();
    private LivingEntity aimTarget;
    /** How far the running magma_fist charges. */
    private double fistSlide;
    /** The cataclysm's first set of fissures' angle. */
    private double fissureAngle;
    /**
     * The running molten rain's count ({@link #RAIN_HITS}): a new one at each cast's start, so the globs still falling
     * from an earlier cast count against that one.
     */
    private RainCount rainCount = new RainCount();

    /** One molten rain's globs per creature: those that landed on it, and those aimed at it that are still falling. */
    private static final class RainCount {
        final Map<UUID, Integer> landed = new HashMap<>(), falling = new HashMap<>();

        /** Hit {@link MagmaTitan#RAIN_HITS} times: every later glob of this rain passes over it. */
        boolean spent(UUID id) {
            return landed.getOrDefault(id, 0) >= RAIN_HITS;
        }

        /** Room for one more aimed glob: its hits landed and its aimed globs still falling come to less than the budget. */
        boolean aimable(UUID id) {
            return landed.getOrDefault(id, 0) + falling.getOrDefault(id, 0) < RAIN_HITS;
        }
    }
    /** Its lava pools standing (a stage change takes them), each with the burns it has left. */
    private final List<Pool> pools = new ArrayList<>();

    /**
     * A lava pool: its zone (a hazard without pulses of its own: the burn clock burns it), the burns it has left, and the
     * pulse it last counted one down on (a pulse counts once, whether its burn landed then or on its retry).
     */
    private static final class Pool {
        final Hazard hazard;
        /** Its lava, drawn: it goes with the pool. */
        final Fx2.Handle drawn;
        int left;
        long counted = -1;

        Pool(Hazard hazard, Fx2.Handle drawn, int pulses) {
            this.hazard = hazard;
            this.drawn = drawn;
            this.left = pulses;
        }

        void discard() {
            hazard.discard();
            drawn.stop();
        }
    }
    /** Hazards standing in for magma that could not be placed (crack lines): a stage change takes them. */
    private final List<Hazard> crackHazards = new ArrayList<>();

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // From stage 2: the fist closes in, the eruption where it lands, the geysers under whoever got away.
        combos.add(BossCombo.of("magma_surge", "magma_fist", "eruption", "lava_geysers").phase(1).weight(10).cooldown(360).range(4, 20));
    }

    private void registerStageOne() {
        // Meteors fall in volleys, one on a warning circle at every player each volley. It persists (trap 13): its
        // volleys aim at the players near it then, never at the target.
        attacks.add(BossAttack.of("meteor").range(0, 32).cooldown(110).weight(12)
                .windup(METEOR_FALL).active((METEOR_VOLLEYS - 1) * METEOR_EVERY + 2).recovery(12).persists()
                .onStart((b, t, i) -> {
                    aimTarget = t;
                    meteorZones.clear();
                    playSound(SoundEvents.BLAZE_SHOOT, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    int k = i - b.currentAttack().impactTick();
                    if ((k + METEOR_FALL) % METEOR_EVERY == 0 && (k + METEOR_FALL) / METEOR_EVERY < METEOR_VOLLEYS) {
                        meteorVolley();
                    }
                    if (k >= 0 && k % METEOR_EVERY == 0 && k / METEOR_EVERY < METEOR_VOLLEYS) meteorsLand(k / METEOR_EVERY);
                }));

        // A circle round it erupts: hit and thrown back (never into the void or lava).
        attacks.add(BossAttack.of("eruption").range(0, 6.5).cooldown(80).weight(13)
                .windup(20).active(11).recovery(12)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimZone = Telegraph.circle(floor(aimFrom), ERUPTION_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.LAVA_AMBIENT, 2.5f, 0.5f);
                })
                .onImpact((b, t, i) -> eruption()));

        // A cone of fire, aimed as it starts (step out of it); while it breathes the cone is a channel.
        attacks.add(BossAttack.of("flame_breath").range(0, 10).cooldown(120).weight(10)
                .windup(12).active((BREATH_HITS - 1) * BREATH_EVERY + 2).recovery(12)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(floor(aimFrom.add(aimDir.scale(0.8))), aimDir, BREATH_HALF_ANGLE, BREATH_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.FIRECHARGE_USE, 2f, 0.4f);
                })
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks()))
                .onTick((b, t, i) -> {
                    holdFacing(aimFrom.add(aimDir));
                    // the flames shoot out of its maw so they fill the cone as the breath's first hit lands
                    int f = i - (b.currentAttack().impactTick() - BREATH_LEAD);
                    if (f == 0) { // its torrent leaves the maw BREATH_LEAD before the impact: its head reaches the cone's end on it
                        breathPuffs.clear();
                        breathHeat(b.currentAttack().activeTicks());
                        breathTorrent(b.currentAttack().activeTicks());
                    }
                    // smoke rises off its far end from just before its head gets there, while it breathes
                    if (f >= BREATH_LEAD - 2 && f < BREATH_LEAD + b.currentAttack().activeTicks() && f % BREATH_PUFF_EVERY == 0) breathSmoke();
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    breathTick(k);
                }));

        // Gap closer: it charges at its target, punches the ground before it, and a line of magma cracks runs on.
        attacks.add(BossAttack.of("magma_fist").gapCloser().range(3, 20).cooldown(120).weight(10)
                .windup(FIST_WINDUP).active(FIST_SLIDE_TICKS + 1 + CRACK_LENGTH + 2).recovery(14)
                .when((b, t) -> isEnemy(t)) // never charges at a target it could not hurt (creative)
                .onStart((b, t, i) -> {
                    hint("magma_fist");
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    fistSlide = fistSlide(t);
                    Vec3 fist = fistPoint();
                    aimZone = Telegraph.circle(fist, PUNCH_RADIUS);
                    aimZone2 = crackLine();
                    // Both full on the punch: the charge's end, FIST_SLIDE_TICKS after the impact (made in onStart: + 1).
                    telegraph(aimZone, stageColor(), FIST_WINDUP + 1 + FIST_SLIDE_TICKS);
                    telegraph(aimZone2, stageColor(), FIST_WINDUP + 1 + FIST_SLIDE_TICKS);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 0.6f);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aimDir)))
                .onImpact((b, t, i) -> magmaFist()));

        // Anti-air: a geyser of fire bursts up under a flying or perched target and grounds it.
        attacks.add(BossAttack.of("fire_geyser").antiAir().range(0, GEYSER_RANGE).cooldown(100).weight(10)
                .windup(16).active(3).recovery(12)
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    playSound(SoundEvents.LAVA_POP, 2.5f, 0.5f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.fire_geyser").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                    // the ground under the flier starts to bubble before the geyser bursts; the jet shoots up so its head
                    // reaches the flier on the impact
                    if (i == b.currentAttack().impactTick() - GEYSER_TELL) {
                        Vec3 g = groundAtFeet(t.getX(), t.getZ(), t.getY());
                        if (g != null) attackFx(Fx2.pool(g, 1.3, GEYSER_TELL + 10).material(LAVA));
                    }
                    if (i == b.currentAttack().impactTick() - FIRE_JET_LEAD) fireJet(t);
                })
                .onImpact((b, t, i) -> fireGeyser(t)));
    }

    private void registerStageTwo() {
        // A lava pool under every player near: hazards that burn for 5 s. It persists (trap 13): the pools come where
        // onStart showed them.
        attacks.add(BossAttack.of("lava_pool").phase(1).range(0, 20).cooldown(140).weight(10)
                .windup(16).active(3).recovery(11).persists()
                .onStart((b, t, i) -> {
                    List<Telegraph> zones = new ArrayList<>();
                    for (Vec3 s : spotsUnder(t, 20, POOL_RADIUS, 4, false)) {
                        Telegraph z = Telegraph.circle(s, POOL_RADIUS);
                        zones.add(z);
                        telegraph(z);
                    }
                    aimZones = zones;
                    playSound(SoundEvents.LAVA_AMBIENT, 2f, 0.6f);
                })
                .onImpact((b, t, i) -> {
                    for (Telegraph z : aimZones) lavaPool(z);
                    playSound(SoundEvents.LAVA_POP, 2f, 0.5f);
                }));

        // A shell of obsidian: while it holds, the titan loses half the health a hit takes; broken, it staggers. The
        // cooldown caps a defensive effect: a faster attack pace never shortens it (cooldownNeverShortened, spec §1).
        attacks.add(BossAttack.of("obsidian_shell").phase(1).range(0, 24).cooldown(600).cooldownNeverShortened().weight(8)
                .windup(15).active(3).recovery(12)
                .when((b, t) -> !shellHolds())
                .onStart((b, t, i) -> playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 2f, 0.5f))
                .onImpact((b, t, i) -> raiseShell()));

        // Geysers of lava under the players (and round the target), on warning circles: hit and thrown up. It persists
        // (trap 13): the geysers erupt where onStart showed them.
        attacks.add(BossAttack.of("lava_geysers").phase(1).range(0, 24).cooldown(140).weight(10)
                .windup(16).active(3).recovery(12).persists()
                .onStart((b, t, i) -> {
                    hint("lava_geysers");
                    List<Telegraph> zones = new ArrayList<>();
                    for (Vec3 s : spotsUnder(t, 24, GEYSER_RADIUS, GEYSERS, true)) {
                        Telegraph z = Telegraph.circle(s, GEYSER_RADIUS);
                        zones.add(z);
                        telegraph(z);
                    }
                    aimZones = zones;
                    geyserJets = List.of();
                    playSound(SoundEvents.LAVA_AMBIENT, 2.5f, 0.4f);
                })
                .onTick((b, t, i) -> {
                    int k = i - b.currentAttack().impactTick();
                    // the ground in each circle bubbles up, then the jets burst up out of it, at full height on the impact
                    if (k == -GEYSER_BUBBLE) {
                        for (Telegraph z : aimZones) attackFx(Fx2.pool(z.origin(), GEYSER_RADIUS * 0.75, GEYSER_BUBBLE + 4).material(LAVA));
                    }
                    if (k == -GEYSER_LEAD) {
                        List<Fx2.Spec> jets = new ArrayList<>();
                        for (Telegraph z : aimZones) {
                            Fx2.Spec jet = lavaJet(z.origin(), GEYSER_HEIGHT, 0.85, GEYSER_JET_TICKS);
                            Fx2.Handle drawn = fx(jet);
                            attackFx(drawn);
                            // a second, thinner churning jet a little off it: the geyser is not one smooth rod
                            Vec3 o = z.origin().add((random.nextDouble() - 0.5) * 0.5, 0, (random.nextDouble() - 0.5) * 0.5);
                            attackFx(lavaJet(o, GEYSER_HEIGHT * 0.8, 0.5, GEYSER_JET_TICKS));
                            jets.add(sent(drawn, jet)); // the hit reads the spec as it was sent
                        }
                        geyserJets = jets;
                    }
                })
                .onImpact((b, t, i) -> lavaGeysers()));
    }

    private void registerStageThree() {
        // Ultimate: six glowing fissures out from it erupt, then six more between them. It persists (trap 13): the
        // fissures are drawn from where it stood as it began.
        attacks.add(BossAttack.of("cataclysm").ultimate().phase(2).range(0, 18).cooldown(380).weight(9)
                .windup(20).active(FISSURE_SECOND + 2).recovery(14).persists()
                .onStart((b, t, i) -> {
                    hint("cataclysm");
                    aimFrom = position();
                    fissureAngle = random.nextDouble() * Math.PI * 2;
                    aimZones = fissures(fissureAngle);
                    for (Telegraph z : aimZones) telegraph(z);
                    seams(aimZones, b.currentAttack().impactTick() - FISSURE_RISE + 2);
                    playSound(SoundEvents.LAVA_AMBIENT, 3f, 0.4f);
                })
                .onImpact((b, t, i) -> erupt(aimZones))
                .onTick((b, t, i) -> {
                    int k = i - b.currentAttack().impactTick();
                    // each set's walls of lava burst up so they stand at full height as it erupts
                    if (k == -FISSURE_RISE) fissureWalls = walls(aimZones);
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    if (k == FISSURE_SECOND_SHOWN) {
                        aimZones = fissures(fissureAngle + Math.PI / FISSURES);
                        for (Telegraph z : aimZones) telegraph(z, stageColor(), FISSURE_SECOND - FISSURE_SECOND_SHOWN);
                        seams(aimZones, FISSURE_SECOND - FISSURE_SECOND_SHOWN - FISSURE_RISE + 2);
                        playSound(SoundEvents.LAVA_AMBIENT, 3f, 0.5f);
                    }
                    if (k == FISSURE_SECOND - FISSURE_RISE) fissureWalls = walls(aimZones);
                    if (k == FISSURE_SECOND) erupt(aimZones);
                }));

        // Magma globs fall round it for 5 s, one on a warning circle at every player each volley, more at random; one
        // cast hits a creature at most RAIN_HITS times (B1). It persists (trap 13): the rain falls round where it stood
        // as it began.
        attacks.add(BossAttack.of("molten_rain").phase(2).range(0, 16).cooldown(260).weight(9)
                .windup(15).active((RAIN_VOLLEYS - 1) * RAIN_EVERY + RAIN_FALL + 2).recovery(14).persists()
                .onStart((b, t, i) -> {
                    hint("molten_rain");
                    aimFrom = position();
                    rainCount = new RainCount(); // the cast's budget: RAIN_HITS a creature
                    playSound(SoundEvents.BLAZE_SHOOT, 2.5f, 0.4f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    if (k % RAIN_EVERY == 0 && k / RAIN_EVERY < RAIN_VOLLEYS) rainVolley();
                }));
    }

    // ------------------------------------------------------------------ its lava, drawn (Fx 2.0)

    private static final Fx2.Material LAVA = Fx2.Material.LAVA;
    /** The obsidian of its shell's shards (a rock piece tinted near-black violet). */
    public static final int OBSIDIAN_TINT = 0x2A1C3A;

    /**
     * A molten bomb thrown down from the sky onto {@code landing}, landing {@code in} ticks from now (its warning circle
     * fills meanwhile): lava-bomb debris with its ember trail, coming in on a slant from {@code side} blocks off. The fall
     * is closed form ({@link Fx2Shapes#debris}, from rest under the bombs' gravity), so the spec's own landing tick is
     * read off it and the bomb is thrown that much later: it lands on the tick its hit does (within half a tick).
     */
    private void lavaBomb(Vec3 landing, double size, int in, double side) {
        lavaBomb(landing, size, in, side, 0);
    }

    /**
     * As {@link #lavaBomb(Vec3, double, int, double)}, its fall {@code preroll} ticks longer (from higher up, already
     * falling fast as it first shows, started that far in its past): a meteor's ember trail is long from the first frame
     * (from rest it crept out of the sky and its trail bunched up short). It still lands on the tick its hit does.
     */
    private void lavaBomb(Vec3 landing, double size, int in, double side, int preroll) {
        double fall = Math.max(2, in - 4) + preroll;                     // ticks it falls (its start waits up to 4 more)
        double up = 0.5 * 0.06 * fall * fall + 0.3 * size;              // a lava bomb's gravity is 0.06 a tick squared
        double a = random.nextDouble() * Math.PI * 2;
        Vec3 from = landing.add(Math.cos(a) * side * (1 + preroll / 10.0), up, Math.sin(a) * side * (1 + preroll / 10.0));
        Fx2.Spec s = Fx2.debris(from, landing, 0.01, Fx2.Piece.LAVA_BOMB, in + BOMB_LIES + preroll).count(1).height(0).inner(size)
                .seed(random.nextLong() | 1L);
        int wait = (int) Math.round(in - landTick(s));
        if (wait < 0) fxStartedAgo(s, -wait);
        else if (wait == 0) fx(s);
        else later(wait, () -> fx(s));
    }

    /** Ticks of its fall a meteor is started into (it shows high up, already falling fast: a long trail). */
    public static final int METEOR_PREROLL = 10;

    /** The tick a debris spec's first piece first touches its floor (closed form; its life if never). */
    static double landTick(Fx2.Spec s) {
        double[] out = new double[Fx2Shapes.PIECE];
        for (double t = 0; t < s.ticks(); t += 0.25) {
            if (Fx2Shapes.debris(s, 0, t, out) && out[Fx2Shapes.P_LANDED] > 0) return t;
        }
        return s.ticks();
    }

    /**
     * A molten splash where something lands in lava's way ({@code c}, a circle of {@code radius}): a pool of lava splashed
     * over the circle, spreading and cooling ({@code ticks}), and molten gobs flung out over it.
     */
    private void lavaSplash(Vec3 c, double radius, int ticks, int gobs) {
        lavaSplash(c, radius, ticks, gobs, SPLASH_GOB_TICKS);
    }

    /** As {@link #lavaSplash(Vec3, double, int, int)}, its gobs living {@code gobTicks}. */
    private void lavaSplash(Vec3 c, double radius, int ticks, int gobs, int gobTicks) {
        fx(Fx2.pool(c, radius, ticks).material(LAVA));
        if (gobs > 0) {
            fx(Fx2.debris(c.add(0, 0.3, 0), c, radius, Fx2.Piece.LAVA_BOMB, gobTicks).count(gobs).height(1.4 + 0.25 * radius).inner(0.2));
        }
    }

    /**
     * A splash's gobs' life (ticks), and the molten rain's globs' (gone before the volley after next lands: with four
     * players at most two volleys' splashes stand at once, the boss's effects under FxStore.MAX_PER_ENTITY with room).
     */
    public static final int SPLASH_GOB_TICKS = 36, GLOB_GOB_TICKS = 24;
    /** How long a lava bomb lies after it landed (its splash takes over), ticks. */
    public static final int BOMB_LIES = 6;

    /**
     * A jet of lava up from the ground at {@code c} to {@code height} (a churning tube, {@link Fx2#TURBULENT}: thick at
     * its foot, thinner at its head, swelling and pinching), shooting up over a quarter of its {@code ticks} (at most 8):
     * {@code Fx2Hits.tubeHead}, which a jet's hit reads (the churn is looks only).
     */
    private static Fx2.Spec lavaJet(Vec3 c, double height, double radius, int ticks) {
        return Fx2.tube(c, c.add(0, height, 0.01), radius, ticks).inner(radius * 0.55).material(LAVA).with(Fx2.TURBULENT);
    }

    // ------------------------------------------------------------------ ground

    /** The ground (top of the block one can stand on) under a point, looked for from {@code fromY}; null where there is none. */
    private Vec3 groundAt(double x, double z, double fromY) {
        double y = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), fromY, 16);
        return Double.isNaN(y) ? null : new Vec3(x, y, z);
    }

    /**
     * Ground for a zone at a column: as {@link #groundAt}, but none where a fluid stands on it (lava round its Nether
     * shrine: no zone on the lava sea).
     */
    private Vec3 dryGroundAt(double x, double z, double fromY) {
        return dry(groundAt(x, z, fromY));
    }

    /** {@link #dryGroundAt} under or by a creature: from its feet down ({@link #groundAtFeet}), never on a roof over it. */
    private Vec3 dryGroundAtFeet(double x, double z, double feetY) {
        return dry(groundAtFeet(x, z, feetY));
    }

    private Vec3 dry(Vec3 g) {
        if (g == null) return null;
        return level().getFluidState(BlockPos.containing(g.x, g.y + 0.05, g.z)).isEmpty() ? g : null;
    }

    /**
     * Spots for circles of radius {@code r}: one under every enemy player within {@code reach} blocks (and its target;
     * dry ground only), with {@code fill} the rest round its target, 2 to 8 blocks from it; none overlapping another;
     * {@code count} at most.
     */
    private List<Vec3> spotsUnder(LivingEntity t, double reach, double r, int count, boolean fill) {
        List<Vec3> spots = new ArrayList<>();
        List<LivingEntity> near = enemiesIn(position(), reach);
        near.sort((a, b) -> Double.compare(a.distanceToSqr(this), b.distanceToSqr(this)));
        for (LivingEntity e : near) {
            if (spots.size() >= count) break;
            if (!(e instanceof Player) && e != t) continue;
            Vec3 g = dryGroundAtFeet(e.getX(), e.getZ(), e.getY());
            if (g != null && apart(spots, g, r)) spots.add(g);
        }
        Vec3 c = t.position();
        for (int tries = 0; fill && spots.size() < count && tries < 32; tries++) {
            double a = random.nextDouble() * Math.PI * 2, d = 2 + random.nextDouble() * 6;
            Vec3 g = dryGroundAt(c.x + Math.cos(a) * d, c.z + Math.sin(a) * d, c.y);
            if (g != null && apart(spots, g, r)) spots.add(g);
        }
        return spots;
    }

    private static boolean apart(List<Vec3> spots, Vec3 g, double r) {
        for (Vec3 s : spots) {
            if (Math.hypot(s.x - g.x, s.z - g.z) < r * 2 + 0.5) return false;
        }
        return true;
    }

    /** Sets a throw on {@code e}, made safe ({@link SafePush#of}: never off the ground into the void, onto lava or magma). */
    private static void throwSafely(LivingEntity e, Vec3 push) {
        e.setDeltaMovement(SafePush.of(e, push));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** The flat unit direction from {@code c} to {@code e} (or where the titan faces, if on top of it). */
    private Vec3 away(Vec3 c, LivingEntity e) {
        Vec3 d = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
        return d.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : d.normalize();
    }

    // ------------------------------------------------------------------ stage 1

    /**
     * One volley of meteors, {@link #METEOR_FALL} ticks before it lands: a meteor at every enemy player within 32 blocks
     * (a step or two off where it stands), or at the target the attack began with when no player is near; each with its
     * circle filling as it falls. They belong to this run: a cut attack drops them.
     */
    private void meteorVolley() {
        List<LivingEntity> victims = new ArrayList<>();
        for (Player p : playersNear(32)) if (isEnemy(p)) victims.add(p);
        if (victims.isEmpty() && aimTarget != null && aimTarget.isAlive() && isEnemy(aimTarget)) victims.add(aimTarget);
        List<Telegraph> zones = new ArrayList<>();
        for (LivingEntity v : victims) {
            double a = random.nextDouble() * Math.PI * 2, d = random.nextDouble() * 1.5;
            Vec3 g = dryGroundAtFeet(v.getX() + Math.cos(a) * d, v.getZ() + Math.sin(a) * d, v.getY());
            if (g == null) continue;
            Telegraph z = Telegraph.circle(g, METEOR_RADIUS);
            zones.add(z);
            telegraph(z, stageColor(), METEOR_FALL);
            lavaBomb(g, METEOR_SIZE, METEOR_FALL, 5, METEOR_PREROLL);
        }
        meteorZones.add(zones);
    }

    /** The volleys shown and not landed yet, in order (a run's own: each run starts with an empty list). */
    private final List<List<Telegraph>> meteorZones = new ArrayList<>();

    /** Volley {@code v} lands: each meteor hits everyone in its circle (once a volley) and knocks them out of it. */
    private void meteorsLand(int v) {
        if (meteorZones.isEmpty()) return;
        List<Telegraph> zones = meteorZones.remove(0);
        if (v == METEOR_VOLLEYS - 1) meteorZones.clear();
        Set<UUID> hit = new HashSet<>();
        for (Telegraph z : zones) {
            Vec3 c = z.origin();
            // it bursts over its circle: a splash of lava, gobs flung out (gone before the volley after next lands: with four
            // players three volleys' splashes would stand together, over the budget at low)
            lavaSplash(c, METEOR_RADIUS * 0.9, 20, 6);
            sl().sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 0.5, c.z, 6, 1, 0.5, 1, 0.05);
            for (LivingEntity e : enemiesIn(z)) {
                if (hit.contains(e.getUUID()) || !strikeHazard(e, METEOR_DAMAGE)) continue;
                hit.add(e.getUUID());
                Vec3 out = away(c, e);
                throwSafely(e, new Vec3(out.x * 0.8, 0.45, out.z * 0.8));
            }
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.7f);
    }

    /** The eruption: everyone in its circle is hit and thrown back; rings of basalt and magma spikes rise round it. */
    private void eruption() {
        Vec3 c = aimFrom;
        for (LivingEntity e : enemiesIn(aimZone)) {
            hitTarget(e, ERUPTION_DAMAGE);
            Vec3 out = away(c, e);
            throwSafely(e, new Vec3(out.x * 1.2, 0.5, out.z * 1.2));
        }
        // The ground erupts: a surge of lava races out over its circle as a ring, rings of lava jets burst up behind it
        // (2, 4, 6 blocks out, 3 ticks apart) and molten rock is flung out.
        Vec3 g = floor(c);
        fx(Fx2.pool(g, ERUPTION_RADIUS, 26).inner(ERUPTION_RADIUS * 0.62).height(0.45).material(LAVA));
        fx(Fx2.debris(g.add(0, 1, 0), g, ERUPTION_RADIUS, Fx2.Piece.LAVA_BOMB, 40).count(12).height(3).inner(0.3));
        fx(Fx2.debris(g.add(0, 0.8, 0), g, ERUPTION_RADIUS, Fx2.Piece.ROCK, 40).count(10).height(2.2).inner(0.32));
        for (int ring = 1; ring <= 3; ring++) {
            int r = ring;
            later(ring * 3, () -> {
                int n = 1 + r * 2;
                double off = random.nextDouble() * Math.PI * 2;
                for (int k = 0; k < n; k++) {
                    double a = Math.PI * 2 * k / n + off;
                    Vec3 p = ground(c.x + Math.cos(a) * r * 2, c.z + Math.sin(a) * r * 2, c.y);
                    double h = 3.2 - 0.5 * r + random.nextDouble();
                    fx(Fx2.tube(p, p.add(Math.cos(a) * 0.9, h, Math.sin(a) * 0.9), 0.42, 14).inner(0.2).height(0.5).material(LAVA));
                }
            });
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.6f);
    }

    /**
     * Tick {@code k} of the breath (after its impact): flames along the cone, and every {@link #BREATH_EVERY} ticks
     * everyone in the cone it showed is hit (the cone does not follow anyone: it was aimed as the breath began).
     */
    private void breathTick(int k) {
        if (k % 4 == 0) {
            // a few flames licking up inside the cone it showed (accents to the drawn jets): never past the zone's edge
            Vec3 apex = aimZone.origin();
            for (int n = 0; n < 5; n++) {
                double d = 0.8 + random.nextDouble() * (BREATH_REACH - 1.3);
                double a = Math.toRadians((random.nextDouble() * 2 - 1) * (BREATH_HALF_ANGLE - 4));
                double x = aimDir.x * Math.cos(a) - aimDir.z * Math.sin(a), z = aimDir.z * Math.cos(a) + aimDir.x * Math.sin(a);
                double y = apex.y + 0.2 + random.nextDouble() * 0.8;
                sl().sendParticles(n % 3 == 0 ? ParticleTypes.SMOKE : ParticleTypes.FLAME, apex.x + x * d, y, apex.z + z * d, 1, 0, 0, 0, 0);
            }
        }
        if (k % BREATH_EVERY == 0 && k / BREATH_EVERY < BREATH_HITS) {
            for (LivingEntity e : enemiesIn(aimZone)) hitTarget(e, BREATH_DAMAGE);
        }
        if (k % 10 == 0) playSound(SoundEvents.FIRECHARGE_USE, 2f, 0.5f);
    }

    /**
     * Ticks before the breath's impact its fire leaves the maw and its heat rises over the cone (the torrent's head takes
     * them to reach the cone's end: it fills the cone as the first hit lands).
     */
    public static final int BREATH_LEAD = 8;
    /**
     * Where its maw is as it breathes (model pixels, Bedrock axes: before its head, low, the jaw thrown wide): where the
     * flames leave it. Exported as the point "breath_mouth".
     */
    public static final Vec3 BREATH_MOUTH = new Vec3(0, 42, -26);
    /**
     * The breath's torrent: how wide its fire is at the cone's end (a share of the cone's half width there: its lumps at
     * their peak reach a little past the cone's edge, never more than half a block) and at its maw (blocks), and how far
     * along the cone its hot core reaches (a share of the reach) and how wide it gets there (a share of the half width).
     */
    public static final double BREATH_SPREAD = 0.62, BREATH_MAW = 0.3, BREATH_CORE_REACH = 0.62, BREATH_CORE_SPREAD = 0.32;
    /**
     * How far under its maw the outer torrent leaves it (blocks: off its lower jaw, so it falls under head height by the
     * titan's front), and how high over the floor the torrent's end and the core's end lie (the middle of each: the
     * flat fire's lower half sinks into the ground).
     */
    public static final double BREATH_JAW = 0.5, BREATH_END_LIFT = 0.55, BREATH_CORE_LIFT = 0.8;

    /** The heat over the breath's cone for its whole length: embers and haze rising (a camera in it sees the air shimmer). */
    private void breathHeat(int active) {
        double wide = Math.tan(Math.toRadians(BREATH_HALF_ANGLE)) * BREATH_REACH;
        attackFx(Fx2.embers(aimZone.origin().add(aimDir.scale(BREATH_REACH * 0.55)), wide * 0.75, 3.5, BREATH_LEAD + active + 4)
                .density(BREATH_EMBERS));
    }

    /**
     * The breath's fire: a torrent pouring out of its maw ({@link #BREATH_MOUTH}) over the cone it showed ({@link #breathFire}).
     * It leaves {@link #BREATH_LEAD} ticks before the impact (a tube's head comes in its first 8), stands through the breath
     * and pulls back after it; a cut breath stops it. Looks only (the cone is the hit).
     */
    private void breathTorrent(int active) {
        int life = BREATH_LEAD + active + 6;
        for (Fx2.Spec s : breathFire(modelPoint(BREATH_MOUTH), aimZone.origin(), aimDir, life, random.nextLong())) attackFx(s);
    }

    /**
     * The breath's fire, out of its maw {@code mouth} over the cone at {@code apex} along {@code dir} (flat): two wide layers
     * of the fire material (its detail is the material's: flame noise rushing along the jet, a colour ramp from white-yellow
     * at the maw through orange and red to a dark ember fading out at its end). A churning outer torrent leaves under the
     * maw ({@link #BREATH_JAW}) and runs out to the cone's reach, widening to {@link #BREATH_SPREAD} of the cone's width at
     * its end; a hot core leaves from the same point and runs along {@link #BREATH_CORE_REACH} of it (from the maw itself it
     * stood over the hits' reach just in front of the titan, at stage 3 up to 3.1 over the floor 1.1 out). Both lie flat ({@link Fx2#SHALLOW}): the drawn fire
     * stays inside what the breath hits, its lumps included, so nobody it misses is drawn in it (its top at most
     * {@link Telegraph#REACH_UP} + 0.5 over the floor, by the titan too, its sides at most half a block past the cone's:
     * {@code MagmaTitanTests.breathFireStaysInItsCone}). A camera standing in the cone is still in the fire (the fire's
     * near floor). {@code life} ticks; {@code seed} picks their noise.
     */
    public static List<Fx2.Spec> breathFire(Vec3 mouth, Vec3 apex, Vec3 dir, int life, long seed) {
        double wide = Math.tan(Math.toRadians(BREATH_HALF_ANGLE)) * BREATH_REACH;
        Vec3 end = apex.add(dir.scale(BREATH_REACH)).add(0, BREATH_END_LIFT, 0);
        Vec3 core = apex.add(dir.scale(BREATH_REACH * BREATH_CORE_REACH)).add(0, BREATH_CORE_LIFT, 0);
        return List.of(
                Fx2.tube(mouth.subtract(0, BREATH_JAW, 0), end, BREATH_MAW, life).inner(wide * BREATH_SPREAD)
                        .material(Fx2.Material.FIRE).with(Fx2.TURBULENT).with(Fx2.SHALLOW).seed(seed | 1L),
                Fx2.tube(mouth.subtract(0, BREATH_JAW, 0), core, BREATH_MAW * 0.5, life).inner(wide * BREATH_CORE_SPREAD)
                        .material(Fx2.Material.FIRE).color(0xFFF6E0).with(Fx2.SHALLOW).seed(seed * 0x9E3779B97F4A7C15L | 1L));
    }

    /** The cone the breath (and the other aimed attacks) last showed: a GameTest hook. */
    public Telegraph aimZone() {
        return aimZone;
    }

    /**
     * Smoke off the breath, every {@link #BREATH_PUFF_EVERY} ticks once its fire nears the cone's end: one soft vanilla
     * campfire puff over the far end and the upper edge of its fire ({@link #BREATH_PUFF_FROM} of the reach on, the middle
     * of the cone's width), {@link #BREATH_PUFF_LIFT} or more over the floor (over a standing player's head: nothing at
     * eye height), drifting up and on and fading: about ten over a breath. A few particles where a cloud of geometry stood
     * (it read as a dark fin by day; two puffs a time crowded a camera at the cone's end); looks only.
     */
    private void breathSmoke() {
        net.minecraft.util.RandomSource r = level().getRandom(); // not the boss's own: the attack's choices stay as they were
        Vec3 apex = aimZone.origin();
        double d = BREATH_REACH * (BREATH_PUFF_FROM + (1 - BREATH_PUFF_FROM) * r.nextDouble());
        double side = (r.nextDouble() * 2 - 1) * 0.6 * d * Math.tan(Math.toRadians(BREATH_HALF_ANGLE));
        double x = apex.x + aimDir.x * d - aimDir.z * side, z = apex.z + aimDir.z * d + aimDir.x * side;
        double y = apex.y + BREATH_PUFF_LIFT + 0.6 * r.nextDouble();
        sl().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z, 0, aimDir.x * 0.3, 1, aimDir.z * 0.3,
                0.025 + 0.012 * r.nextDouble());
        breathPuffs.add(new Vec3(x, y, z));
    }

    /** Where the current (or last) breath's smoke puffs rose, since its fire left the maw: a GameTest hook. */
    private final List<Vec3> breathPuffs = new ArrayList<>();

    public List<Vec3> breathPuffs() {
        return breathPuffs;
    }

    /** The breath's smoke puffs: every how many ticks, from how far along the cone (a share of its reach), how high. */
    public static final int BREATH_PUFF_EVERY = 3;
    public static final double BREATH_PUFF_FROM = 0.6, BREATH_PUFF_LIFT = 2.4;

    /** How dense the breath's embers and heat are (a volume's density). */
    public static final double BREATH_EMBERS = 2.5;

    /**
     * How far magma_fist charges along {@link #aimDir}: to {@link #FIST_STOP} short of the target's centre, at most
     * {@link #FIST_SLIDE_MAX}, and only as far as the titan fits (no wall, no step higher than it climbs, no drop of
     * more than two blocks, ground under its middle, its front edge and both its sides that holds no lava or water:
     * never onto lava, never a side over lava or air) and stays within {@link CelestialBoss#HOME_LEASH} (less a margin)
     * of home.
     */
    private double fistSlide(LivingEntity t) {
        double want = Mth.clamp(horizontalDistance(t) - FIST_STOP, 0, FIST_SLIDE_MAX);
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4, len = 0, half = getBbWidth() / 2;
        Vec3 side = new Vec3(-aimDir.z, 0, aimDir.x).scale(half);
        for (double d = 0.5; d <= want + 1e-6; d += 0.5) {
            Vec3 p = aimFrom.add(aimDir.scale(d));
            if (Math.hypot(p.x - home.x, p.z - home.z) > max) break;
            double gy = ZoneGround.groundY(level(), Mth.floor(p.x), Mth.floor(p.z), getY(), 6);
            if (Double.isNaN(gy) || gy < getY() - 2.01 || gy > getY() + 1.61) break;
            if (wet(p.x, p.z, gy)) break;
            Vec3 front = p.add(aimDir.scale(half));
            double fy = ZoneGround.groundY(level(), Mth.floor(front.x), Mth.floor(front.z), getY(), 6);
            if (Double.isNaN(fy) || wet(front.x, front.z, fy)) break;
            if (!sideHolds(p.add(side)) || !sideHolds(p.subtract(side))) break;
            AABB box = getBoundingBox().move(p.x - getX(), gy - getY() + 0.01, p.z - getZ());
            if (!level().noCollision(this, box)) break;
            len = d;
        }
        return len;
    }

    /** Whether the charge's side column at {@code p} has ground (no drop of more than two blocks) with no lava or water on it. */
    private boolean sideHolds(Vec3 p) {
        double sy = ZoneGround.groundY(level(), Mth.floor(p.x), Mth.floor(p.z), getY(), 6);
        return !Double.isNaN(sy) && sy >= getY() - 2.01 && !wet(p.x, p.z, sy);
    }

    /** Whether a fluid stands on the ground at a column (its surface at {@code groundY}): lava, water. */
    private boolean wet(double x, double z, double groundY) {
        return !level().getFluidState(BlockPos.containing(x, groundY + 0.05, z)).isEmpty();
    }

    /** Where the fist lands: {@link #FIST_REACH} before where the charge ends, on the ground. */
    private Vec3 fistPoint() {
        Vec3 p = aimFrom.add(aimDir.scale(fistSlide + FIST_REACH));
        Vec3 g = groundAt(p.x, p.z, aimFrom.y);
        return g != null ? g : new Vec3(p.x, floor(aimFrom).y, p.z);
    }

    /** The crack line: from the punch circle's rim {@link #CRACK_LENGTH} blocks on. */
    private Telegraph crackLine() {
        Vec3 fist = fistPoint();
        Vec3 from = fist.add(aimDir.scale(PUNCH_RADIUS));
        return Telegraph.line(from, from.add(aimDir.scale(CRACK_LENGTH)), CRACK_HALF_WIDTH);
    }

    /** How far the running (or last) magma_fist charges (a GameTest hook). */
    public double fistSlide() {
        return fistSlide;
    }

    /** The running (or last) cataclysm's first set of fissures' angle (a GameTest hook: where a player stands on one). */
    public double fissureAngle() {
        return fissureAngle;
    }

    /**
     * magma_fist: the titan charges the same step every tick for {@link #FIST_SLIDE_TICKS} ticks (it hits nothing on the
     * way), then punches: everyone in the punch circle is hit and thrown back. A line of cracks then runs on from the
     * circle's rim, a block a tick: everyone on the stretch it has run so far, inside the line it showed, is hit once
     * (a hit swallowed by the damage cooldown is tried again on the next steps; one the punch hit is spared), and the
     * ground there turns to magma for {@link #fistCrackTicks()} ticks (timed edits; refused, a hazard on the line).
     * Every step after the first comes through later(): a cut charge stops where it is and punches nothing.
     */
    private void magmaFist() {
        Vec3 dir = aimDir;
        double step = fistSlide / FIST_SLIDE_TICKS;
        Telegraph punch = aimZone, line = aimZone2;
        Set<UUID> struck = new HashSet<>();
        playSound(SoundEvents.RAVAGER_STEP, 2f, 0.5f);
        for (int k = 0; k < FIST_SLIDE_TICKS; k++) {
            Runnable r = () -> {
                if (step > 0) move(MoverType.SELF, new Vec3(dir.x * step, 0, dir.z * step));
                sl().sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 2, 0.6, 0.1, 0.6, 0.01);
            };
            if (k == 0) r.run();
            else later(k, r);
        }
        // the hits read the surge as it was sent (BossFx seeds a spec without one, and the crest's height varies with the
        // seed): seeded here, and the sent spec taken from its handle as it starts
        Fx2.Spec[] surge = {crackSurge(line, dir).seed(random.nextLong() | 1L)};
        later(FIST_SLIDE_TICKS, () -> {
            Vec3 c = punch.origin();
            for (LivingEntity e : enemiesIn(punch)) {
                if (!strike(e, FIST_DAMAGE)) continue;
                struck.add(e.getUUID());
                Vec3 out = away(c, e);
                throwSafely(e, new Vec3(out.x * 0.9, 0.5, out.z * 0.9));
            }
            // The fist bursts the ground: lava splashes up over the punch circle, rock flies; a surge of lava breaks out of
            // the ground at the circle's rim and runs on along the line (its front is the crack's hit).
            lavaSplash(c, PUNCH_RADIUS, 30, 8);
            fx(Fx2.debris(c.add(0, 0.5, 0), c, PUNCH_RADIUS + 0.5, Fx2.Piece.ROCK, 34).count(10).height(1.8).inner(0.3));
            surge[0] = sent(fx(surge[0]), surge[0]);
            surgeHit = surge[0];
            // molten spray flung ahead off its nose, along the line (seen head on it is not a smooth wedge)
            Vec3 nose = line.origin().add(0, 0.5, 0);
            fx(Fx2.debris(nose, line.origin().add(dir.scale(CRACK_LENGTH * 0.45)), CRACK_HALF_WIDTH + 0.4, Fx2.Piece.LAVA_BOMB, 22)
                    .count(7).height(1.6).inner(0.14));
            sl().sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 0.4, c.z, 6, 1.0, 0.3, 1.0, 0.03);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 0.5f);
            // The rest of the line keeps its warning while the cracks run along it.
            telegraph(line.steady(), stageColor(), CRACK_LENGTH + 1);
        });
        int[] refused = {0};
        int crackTicks = fistCrackTicks();
        long until = level().getGameTime() + FIST_SLIDE_TICKS + 1 + CRACK_LENGTH + crackTicks;
        for (int s = 0; s < CRACK_LENGTH; s++) {
            int seg = s;
            later(FIST_SLIDE_TICKS + 1 + s, () -> {
                Vec3 from = line.origin();
                // The surge's front swept on since the last tick (its own function, Fx2Hits.waveHits): what it ran over,
                // no higher than its crest drawn there, is hit once.
                int at = seg + 1;
                for (LivingEntity e : enemiesIn(Fx2Hits.waveSweepBox(surge[0], at - 1, at))) {
                    if (struck.contains(e.getUUID()) || !Fx2Hits.waveHits(surge[0], at - 1, at, e.position()) || !strike(e, CRACK_DAMAGE)) continue;
                    struck.add(e.getUUID());
                    throwSafely(e, new Vec3(0, 0.4, 0));
                }
                Vec3 cell = from.add(dir.scale(seg + 0.5));
                if (crack(cell, FIST_CRACKS, until) == Crack.REFUSED) refused[0]++;
                if (seg == CRACK_LENGTH - 1) {
                    // Heat and embers rise off the hot line for as long as its magma lasts.
                    for (double f : new double[]{0.28, 0.75}) {
                        fx(Fx2.embers(from.add(dir.scale(CRACK_LENGTH * f)), 2.4, 2.5, crackTicks).density(1.2));
                    }
                    if (refused[0] > 0) {
                        // Magma could not be placed (no arena edits, a claim): the hot line stands as a hazard instead
                        // (the burn clock burns it; no pulses of its own).
                        crackHazards.add(Hazard.start(this, line, crackTicks, crackTicks, e -> {}));
                    }
                }
            });
        }
    }

    /** The last crack surge as it was sent, the spec its hits read (a GameTest hook). */
    private Fx2.Spec surgeHit;

    public Fx2.Spec surgeHit() {
        return surgeHit;
    }

    /** The running lava_geysers' jets as they were sent, the specs their hits read (a GameTest hook). */
    public List<Fx2.Spec> geyserJets() {
        return List.copyOf(geyserJets);
    }

    /** The cataclysm's last set of walls as they were sent, the specs its hits read (a GameTest hook). */
    public List<Fx2.Spec> fissureWalls() {
        return List.copyOf(fissureWalls);
    }

    /**
     * The spec an effect was sent as (its handle's: {@code BossFx} gives a spec without a seed one, and shapes vary with
     * the seed), or {@code local} where there is none (a client-side call): what a hit that reads the shape must use.
     */
    static Fx2.Spec sent(Fx2.Handle h, Fx2.Spec local) {
        return h != null && h.spec() != null ? h.spec() : local;
    }

    /** The surge's crest height over the crack line (blocks). */
    public static final double SURGE_HEIGHT = 1.4;

    /**
     * magma_fist's crack line, drawn: a heavy surge of lava breaking out of the ground at the punch circle's rim and
     * running on along the line it showed, {@link #CRACK_HALF_WIDTH} to each side, a block a tick (its whole length in
     * {@link #CRACK_LENGTH} ticks), its crusted nose bulging and tearing open, then slumping. Its front is the crack's hit
     * ({@code Fx2Hits.waveHits}): the hit reads the surge's own function, so it lands where the surge is drawn.
     */
    public static Fx2.Spec crackSurge(Telegraph line, Vec3 dir) {
        Vec3 from = line.origin();
        return Fx2.wave(from, from.add(dir.scale(CRACK_LENGTH)), CRACK_HALF_WIDTH, SURGE_HEIGHT, CRACK_LENGTH).material(LAVA);
    }

    /** A target the fire geyser answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /** Whether the target is still in the air at the impact: gliding, flying, or high above the ground (not levitating). */
    private static boolean stillAirborne(LivingEntity t) {
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying)
                || (!t.hasEffect(MobEffects.LEVITATION) && BossAi.heightAboveGround(t) > BossAi.FLY_HEIGHT);
    }

    /**
     * The fire geyser: a column of fire bursts up from the ground under the target to it, if it is still in reach and
     * sight, and pulls it down (grounded). Only the target: nothing on the ground under it is hit (no zone was shown
     * there). A target that obeyed the warning and came down is not hit, but grounded all the same.
     */
    private void fireGeyser(LivingEntity t) {
        if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > GEYSER_RANGE || !hasLineOfSight(t)) return;
        Vec3 g = groundAtFeet(t.getX(), t.getZ(), t.getY());
        Vec3 foot = g != null ? g : t.position().subtract(0, 8, 0);
        Vec3 top = t.position().add(0, t.getBbHeight() + 0.8, 0);
        // its jet shot up from the ground under it ({@link #fireJet}); now it bursts round the flier, molten gobs falling
        // back round its foot
        fx(Fx2.debris(top, foot, 2.6, Fx2.Piece.LAVA_BOMB, 40).count(8).height(1.2).inner(0.26));
        lavaSplash(foot, 1.6, 24, 0);
        if (stillAirborne(t)) strikeHazard(t, FIRE_GEYSER_DAMAGE);
        BossAi.groundTarget(this, t);
        playSound(SoundEvents.FIRECHARGE_USE, 2.5f, 0.4f);
    }

    // ------------------------------------------------------------------ stage 2

    /**
     * One lava pool: a steady circle that burns everyone in it on the burn clock ({@link #burnTick}), {@link #poolPulses()}
     * times, then goes (it outlives its attack). Its zone stands until that last burn: that many pulses x
     * {@link #POOL_EVERY} + 1 ticks at most as a rule ({@link #POOL_TICKS} + 1 at tier I), as the clock's last pulse after
     * it comes by then; one pulse more where every burn of a pulse was swallowed and its retry too (a burn counts only
     * where it landed, or where no one stood in the pool).
     */
    private void lavaPool(Telegraph zone) {
        int pulses = poolPulses();
        int life = pulses * POOL_EVERY + BURN_EVERY + 1; // POOL_TICKS + BURN_EVERY + 1 at tier I (100 = 5 x 20)
        Hazard h = Hazard.start(this, zone, life, life, e -> {}); // no pulses of its own
        pools.removeIf(p -> p.hazard.gone());
        // Its lava: a pool welling up over the circle, molten in the middle under a drifting crust, shedding embers. Drawn
        // longer than the zone can stand (it never shrinks while it still burns) and stopped with it (it fades).
        Fx2.Handle drawn = fx(Fx2.pool(zone.origin(), POOL_RADIUS, life + 30).material(LAVA));
        Pool pool = new Pool(h, drawn, pulses);
        pools.add(pool);
        Vec3 c = zone.origin();
        for (int k = 10; k < life; k += 10) {
            laterUnlessDead(k, () -> {
                if (h.gone()) {
                    drawn.stop();
                    return;
                }
            });
        }
        laterUnlessDead(life + 1, drawn::stop);
    }

    /** The hazards standing in for magma that could not be placed (a GameTest hook). */
    public List<Hazard> crackHazards() {
        crackHazards.removeIf(Hazard::gone);
        return List.copyOf(crackHazards);
    }

    /**
     * The fire geyser's jet, {@link #FIRE_JET_LEAD} ticks before its impact: a churning jet of lava from the ground under
     * the flier to past it (its head there on the impact), gobs thrown up round it; stopped if the attack is cut.
     */
    private void fireJet(LivingEntity t) {
        Vec3 g = groundAtFeet(t.getX(), t.getZ(), t.getY());
        Vec3 foot = g != null ? g : t.position().subtract(0, 8, 0);
        Vec3 top = t.position().add(0, t.getBbHeight() + 0.8, 0);
        attackFx(Fx2.tube(foot, top, 0.8, GEYSER_TICKS).inner(0.45).material(LAVA).with(Fx2.TURBULENT));
        // embers thrown up round it as it climbs (no sheath of light: it read as a glass capsule by night; a rim-lit
        // one can come with the Stars lane's RIM mode at the merge)
        attackFx(Fx2.debris(foot.add(0, 0.4, 0), foot, 1.4, Fx2.Piece.LAVA_BOMB, GEYSER_TICKS + 6).count(6)
                .height(Math.max(2, top.y - foot.y) * 0.6).inner(0.12));
    }

    /** Its lava pools standing (a GameTest hook). */
    public List<Hazard> pools() {
        pools.removeIf(p -> p.hazard.gone());
        return pools.stream().map(p -> p.hazard).toList();
    }

    /** The burns its standing lava pools have left, oldest first (a GameTest hook). */
    public List<Integer> poolBurnsLeft() {
        pools.removeIf(p -> p.hazard.gone());
        return pools.stream().map(p -> p.left).toList();
    }

    // ---- its lingering durations at its tier (B2a: CelestialBoss.hazardTicks) ----

    /** Burns a lava pool has on the burn clock ({@link #POOL_PULSES}; x1.5 from tier IV on, so it stands that much longer). */
    public int poolPulses() {
        return hazardTicks(POOL_PULSES);
    }

    /** Ticks magma_fist's crack line stays magma ({@link #FIST_CRACK_TICKS}; x1.5 from tier IV on). */
    public int fistCrackTicks() {
        return hazardTicks(FIST_CRACK_TICKS);
    }

    /** Ticks a refused stage-2 crack line stands as a hazard ({@link #CRACK_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int crackFallbackTicks() {
        return hazardTicks(CRACK_FALLBACK_TICKS);
    }

    /** Its lava pools' drawn lava still running (a GameTest hook). */
    public List<Fx2.Handle> poolFx() {
        return pools.stream().map(p -> p.drawn).filter(Fx2.Handle::running).toList();
    }

    /** The lava geysers' jets: their height (blocks), ticks, and how many ticks before the impact they shoot up. */
    public static final double GEYSER_HEIGHT = 5.5;
    /** (the jets fall back soon after the hit: they stand 7 ticks past it, harmless, then their tails drop) */
    public static final int GEYSER_JET_TICKS = 12, GEYSER_LEAD = 5, GEYSER_BUBBLE = 9;
    /** The running lava_geysers' jets, one per circle in order (empty before they shoot up). */
    private List<Fx2.Spec> geyserJets = List.of();

    /**
     * How high above its circle the drawn jet of geyser {@code k} reaches on the impact, {@link #GEYSER_LEAD} ticks after
     * it shot up ({@code Fx2Hits.tubeHead}, the jet's own function); 0 when it has none.
     */
    private double jetReach(int k) {
        if (k >= geyserJets.size()) return 0;
        Fx2.Spec jet = geyserJets.get(k);
        return Fx2Hits.tubePoint(jet, Fx2Hits.tubeHead(jet, GEYSER_LEAD)).y - jet.from().y;
    }

    /**
     * The geysers erupt: everyone in a circle is hit (once, however many it stands in) and thrown up, up the whole
     * column of its drawn jet (a player on a pillar over the circle too, as high as the jet stands on the impact).
     */
    private void lavaGeysers() {
        Set<UUID> hit = new HashSet<>();
        for (int k = 0; k < aimZones.size(); k++) {
            Telegraph z = aimZones.get(k);
            Vec3 c = z.origin();
            fx(Fx2.debris(c.add(0, GEYSER_HEIGHT, 0), c, 2.8, Fx2.Piece.LAVA_BOMB, 30).count(9).height(1.4).inner(0.22)); // spray off its head
            lavaSplash(c, GEYSER_RADIUS + 0.4, 30, 0);
            double up = Math.max(Telegraph.REACH_UP, jetReach(k));
            for (LivingEntity e : enemiesInColumn(z, up)) {
                if (hit.contains(e.getUUID()) || !strikeHazard(e, GEYSER_DAMAGE)) continue;
                hit.add(e.getUUID());
                throwSafely(e, new Vec3(0, GEYSER_LIFT, 0));
            }
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.8f, 0.8f);
    }

    // ---- the obsidian shell ----

    /** The shell's health left and at its start, and the game time it crumbles (0: no shell). Saved. */
    private float shellHp, shellMax;
    private long shellUntil;
    /** Set when a hit broke the shell: the titan staggers on its next tick (not inside the hit). */
    private boolean shellBroke;
    /**
     * The shell's plates standing (0 to {@link #SHELL_PLATES}) and the game time they rose, synced: the renderer shows the
     * first that many of {@link #SHELL_BONES} (parts of the model, hidden otherwise), growing them in after the rise.
     */
    private static final EntityDataAccessor<Integer> SHELL_SHOWN = SynchedEntityData.defineId(MagmaTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SHELL_ROSE = SynchedEntityData.defineId(MagmaTitan.class, EntityDataSerializers.LONG);
    /**
     * The shell's plates, parts of its model (tools/art/titans/magma_titan.py, build_shell): a breastplate, a shield over
     * its back, pauldrons over its shoulder boulders, tassets over its thighs, vambraces over its forearms. The last falls
     * first.
     */
    public static final List<String> SHELL_BONES = List.of("shell_chest", "shell_back", "shell_right_shoulder", "shell_left_shoulder",
            "shell_right_thigh", "shell_left_thigh", "shell_right_forearm", "shell_left_forearm");
    /** Where each plate sits on the model (model pixels, at rest): where its shards fly from as it falls. */
    private static final Vec3[] SHELL_AT = {new Vec3(0, 39, -12), new Vec3(0, 46, 13), new Vec3(-21, 61, 1), new Vec3(21, 61, 1),
            new Vec3(-8, 17, -7), new Vec3(8, 17, -7), new Vec3(-27, 22, 0), new Vec3(27, 22, 0)};
    /** Ticks the plates take to grow in as the shell rises. */
    public static final int SHELL_GROW = 8;

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHELL_SHOWN, 0);
        b.define(SHELL_ROSE, 0L);
    }

    @Override
    public List<String> toggledBones() {
        return SHELL_BONES;
    }

    /** Client: a plate shows while the shell has it, grown in over {@link #SHELL_GROW} ticks after the shell rose. */
    @Override
    public float boneShown(String bone, float partialTick) {
        int k = SHELL_BONES.indexOf(bone);
        if (k < 0) return 1;
        if (k >= entityData.get(SHELL_SHOWN)) return 0;
        double t = Mth.clamp((level().getGameTime() + partialTick - entityData.get(SHELL_ROSE)) / SHELL_GROW, 0, 1);
        return (float) Math.max(0.02, 1 - (1 - t) * (1 - t) * (1 - t));
    }

    /** Whether the obsidian shell holds. */
    public boolean shellHolds() {
        return shellHp > 0 && level().getGameTime() < shellUntil;
    }

    /** The shell's health left (0: none). */
    public float shellHealth() {
        return shellHolds() ? shellHp : 0;
    }

    /**
     * The shell forms: health {@link #SHELL_SHARE} of the titan's max health, for {@link #SHELL_TICKS} ticks at most;
     * its obsidian plates grow over it (parts of its model), the lava under its feet crusting over as it cools.
     */
    private void raiseShell() {
        shellMax = getMaxHealth() * SHELL_SHARE;
        shellHp = shellMax;
        shellUntil = level().getGameTime() + SHELL_TICKS;
        shellBroke = false;
        entityData.set(SHELL_ROSE, level().getGameTime());
        entityData.set(SHELL_SHOWN, SHELL_PLATES);
        fx(Fx2.pool(floor(position()), 2.6, 30).material(LAVA));
        fx(Fx2.embers(floor(position()), 2.8, 5, 30).density(2));
        hint("obsidian_shell");
        playSound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 2f, 0.5f);
    }

    /**
     * A hit while the shell holds ({@link #reduceFinalDamage}, after armour and effects): the shell takes the hit up to
     * the health it has left, and of that part the titan loses only {@code 1 - }{@link #SHELL_CUT}; the rest of a hit
     * that breaks it goes through in full (5 shell left, a hit of 48: the titan loses 2.5 + 43). A plate falls off for
     * each eighth of the shell lost; the hit that breaks it makes the titan stagger on its next tick.
     *
     * @return the health the titan loses
     */
    float shellTakes(float damage) {
        if (!shellHolds() || damage <= 0) return damage;
        float absorbed = Math.min(damage, shellHp);
        shellHp -= absorbed;
        if (shellHp <= 0) {
            shellHp = 0;
            shellBroke = true;
            shatterPlates(true);
        } else {
            int keep = Mth.ceil(SHELL_PLATES * shellHp / shellMax);
            for (int k = shellPlates() - 1; k >= keep; k--) dropPlate(k, false);
            entityData.set(SHELL_SHOWN, Math.min(shellPlates(), keep));
            playSound(SoundEvents.DEEPSLATE_BREAK, 1.5f, 0.6f);
        }
        return absorbed * (1 - SHELL_CUT) + (damage - absorbed);
    }

    /**
     * Plate {@code k} falls off: it bursts into obsidian shards flung out and down from where it sat on the model, and a
     * gob or two of the lava under it ({@code crumble}: its time ran out, it falls apart in smaller pieces).
     */
    private void dropPlate(int k, boolean crumble) {
        if (!(level() instanceof ServerLevel s) || k < 0 || k >= SHELL_AT.length) return;
        Vec3 at = modelPoint(SHELL_AT[k]);
        Vec3 g = ground(at.x, at.z, getY() + 1);
        Vec3 out = new Vec3(at.x - getX(), 0, at.z - getZ());
        out = out.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : out.normalize();
        Vec3 land = g.add(out.scale(1.6));
        fx(Fx2.debris(at, land, 1.2, Fx2.Piece.ROCK, 34).count(crumble ? 6 : 4).height(0.8).inner(crumble ? 0.18 : 0.34).color(OBSIDIAN_TINT));
        if (!crumble) fx(Fx2.debris(at, land, 1.0, Fx2.Piece.LAVA_BOMB, 30).count(2).height(0.6).inner(0.2));
        s.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 2, 0.2, 0.3, 0.2, 0.02);
    }

    /** Every plate falls off (the shell broke, or crumbled with its time); broken: with a crash, shards and embers bursting off it. */
    private void shatterPlates(boolean broken) {
        for (int k = shellPlates() - 1; k >= 0; k--) dropPlate(k, !broken);
        entityData.set(SHELL_SHOWN, 0);
        if (broken) {
            Vec3 c = position().add(0, getBbHeight() * 0.45, 0), g = floor(position());
            fx(Fx2.debris(c, g, 4, Fx2.Piece.ROCK, 40).count(14).height(1.6).inner(0.3).color(OBSIDIAN_TINT));
            fx(Fx2.debris(c, g, 4.5, Fx2.Piece.LAVA_BOMB, 40).count(8).height(2).inner(0.24));
            playSound(SoundEvents.GLASS_BREAK, 2.5f, 0.4f);
            playSound(SoundEvents.ANVIL_LAND, 1.5f, 0.5f);
        } else {
            playSound(SoundEvents.DEEPSLATE_BREAK, 2f, 0.5f);
        }
    }

    /** The shell goes without a stagger (its time is up, a stage change, the titan's end). */
    private void dropShell() {
        boolean had = shellHp > 0;
        shellHp = 0;
        shellUntil = 0;
        if (had && shellPlates() > 0) shatterPlates(false);
        else entityData.set(SHELL_SHOWN, 0);
    }

    /** The shell's plates standing (a GameTest hook; the renderer shows as many). */
    public int shellPlates() {
        return entityData.get(SHELL_SHOWN);
    }

    /**
     * The shell cuts what the titan loses (spec: "takes 50% less damage") where every reduction is done: at the final
     * damage ({@link CelestialBoss#finalDamage}, in {@code LivingDamageEvent.Pre} at the lowest priority), after
     * armour, enchantments and effects (trap 4), so armour-piercing weapons pierce the armour but not the shell. The
     * shell takes the final number, after other mods, and before the safety net's window: it takes every whole hit and
     * breaks on schedule, and the window meters the titan's share. {@link #shellTakes} checks that the shell holds.
     */
    @Override
    protected float reduceFinalDamage(DamageSource src, float damage) {
        return shellTakes(damage);
    }

    // ------------------------------------------------------------------ stage 3

    /** The cataclysm's fissures: {@link #FISSURES} lines out from where it stood, starting at {@code base}. */
    private List<Telegraph> fissures(double base) {
        Vec3 c = floor(aimFrom);
        List<Telegraph> out = new ArrayList<>();
        for (int k = 0; k < FISSURES; k++) {
            double a = base + Math.PI * 2 * k / FISSURES;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            out.add(Telegraph.line(c.add(d.scale(FISSURE_FROM)), c.add(d.scale(FISSURE_TO)), FISSURE_HALF_WIDTH));
        }
        return out;
    }

    /** The fissures' walls of lava: their height (blocks), ticks, and how many ticks before each set erupts they rise. */
    public static final double FISSURE_WALL_HEIGHT = 3;
    /** (the walls fall back soon after their eruption: 9 ticks past it, falling from the 6th) */
    public static final int FISSURE_WALL_TICKS = 14, FISSURE_RISE = 5;
    /** The walls of the set that erupts next (or last), one per fissure in order. */
    private List<Fx2.Spec> fissureWalls = List.of();

    /** A fissure's line: from its start to its end (blocks), on its zone's ground. */
    private static Vec3[] fissureLine(Telegraph z) {
        Vec3 o = z.origin();
        double a = Math.toRadians(z.yaw());
        Vec3 d = new Vec3(-Math.sin(a), 0, Math.cos(a));
        return new Vec3[]{o, o.add(d.scale(z.length()))};
    }

    /** The glowing seams of a set of fissures while its warning fills: thin, low lines of lava along them, {@code ticks}. */
    private void seams(List<Telegraph> fissures, int ticks) {
        for (Telegraph z : fissures) {
            Vec3[] l = fissureLine(z);
            attackFx(Fx2.wall(l[0], l[1], 0.3, ticks).width(0.4).material(LAVA)); // gone as its wall rises
        }
    }

    /**
     * A set of fissures bursts open: a wall of lava rising along each line ({@link #FISSURE_WALL_HEIGHT}, up in
     * {@link #FISSURE_RISE} ticks: {@code Fx2Hits.wallHeight}, which the eruption's hit reads), holding, falling back.
     */
    private List<Fx2.Spec> walls(List<Telegraph> fissures) {
        List<Fx2.Spec> out = new ArrayList<>();
        for (Telegraph z : fissures) {
            Vec3[] l = fissureLine(z);
            Fx2.Spec w = Fx2.wall(l[0], l[1], FISSURE_WALL_HEIGHT, FISSURE_WALL_TICKS).width(1.2).material(LAVA);
            Fx2.Handle drawn = fx(w);
            attackFx(drawn);
            out.add(sent(drawn, w)); // the hit reads the spec as it was sent
        }
        return out;
    }

    /** How high fissure {@code k}'s drawn wall stands as its set erupts ({@link #FISSURE_RISE} ticks after it rose). */
    private double wallReach(int k) {
        return k < fissureWalls.size() ? Fx2Hits.wallHeight(fissureWalls.get(k), FISSURE_RISE) : 0;
    }

    /**
     * One set of fissures erupts: its walls of lava stand along them (raised {@link #FISSURE_RISE} ticks before), molten
     * rock is flung up along each, and everyone in one is hit once (as ultimate damage), up the whole wall drawn there (a
     * player on a pillar over a fissure too, as high as its wall stands).
     */
    private void erupt(List<Telegraph> fissures) {
        Set<UUID> hit = new HashSet<>();
        for (int k = 0; k < fissures.size(); k++) {
            Telegraph z = fissures.get(k);
            Vec3[] l = fissureLine(z);
            Vec3 mid = l[0].lerp(l[1], 0.5);
            fx(Fx2.debris(mid.add(0, 1, 0), mid, z.length() * 0.45, Fx2.Piece.LAVA_BOMB, 40).count(6).height(2.5).inner(0.28));
            double up = Math.max(Telegraph.REACH_UP, wallReach(k));
            for (LivingEntity e : enemiesInColumn(z, up)) {
                if (hit.contains(e.getUUID()) || !strikeHazard(e, FISSURE_DAMAGE)) continue;
                hit.add(e.getUUID());
                throwSafely(e, new Vec3(0, 0.4, 0));
            }
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 0.5f);
    }

    /**
     * One volley of the molten rain: a glob at every enemy player within {@link #RAIN_RADIUS} + 2 of where the titan
     * stood (at most {@link #RAIN_AIM_SPREAD} off where it stands), and {@link #RAIN_STRAYS} more at random,
     * {@link #RAIN_STRAY_MIN} to {@link #RAIN_RADIUS} from there; each
     * falls {@link #RAIN_FALL} ticks onto its warning circle and hits everyone in it (once a volley). B1, rule R2: one
     * cast hits a creature at most {@link #RAIN_HITS} times. A player gets no aimed glob once its hits landed and its own
     * aimed globs still falling come to that (a glob falls longer than the gap between volleys, so the next volley is
     * aimed before the last one lands): no warning circle that cannot hurt it. A glob that lands on a creature hit that
     * often (a stray, another player's) passes over it: no hit at all, so nothing of {@link #strikeHazard} happens to
     * it. Only landed hits count; a swallowed one is no hit.
     */
    private void rainVolley() {
        Vec3 c = aimFrom;
        RainCount count = rainCount; // this cast's: a later cast starts its own
        List<Telegraph> zones = new ArrayList<>();
        List<UUID> aimedAt = new ArrayList<>();
        for (Player p : playersNear(RAIN_RADIUS + 2 + horizontalDistanceTo(c))) {
            if (!isEnemy(p) || Math.hypot(p.getX() - c.x, p.getZ() - c.z) > RAIN_RADIUS + 2) continue;
            if (!count.aimable(p.getUUID())) continue; // its budget landed or falling: no circle that cannot hurt it
            double a = random.nextDouble() * Math.PI * 2, d = random.nextDouble() * RAIN_AIM_SPREAD;
            Vec3 g = dryGroundAtFeet(p.getX() + Math.cos(a) * d, p.getZ() + Math.sin(a) * d, p.getY());
            if (g == null) continue;
            zones.add(Telegraph.circle(g, GLOB_RADIUS));
            aimedAt.add(p.getUUID());
            count.falling.merge(p.getUUID(), 1, Integer::sum);
        }
        for (int s = 0, tries = 0; s < RAIN_STRAYS && tries < RAIN_STRAYS * 4; tries++) {
            double a = random.nextDouble() * Math.PI * 2, d = RAIN_STRAY_MIN + random.nextDouble() * (RAIN_RADIUS - RAIN_STRAY_MIN);
            Vec3 g = dryGroundAt(c.x + Math.cos(a) * d, c.z + Math.sin(a) * d, c.y);
            if (g == null) continue;
            zones.add(Telegraph.circle(g, GLOB_RADIUS));
            s++;
        }
        for (Telegraph z : zones) {
            telegraph(z, stageColor(), RAIN_FALL);
            lavaBomb(z.origin(), GLOB_SIZE, RAIN_FALL, 3);
        }
        later(RAIN_FALL, () -> {
            for (UUID id : aimedAt) count.falling.merge(id, -1, Integer::sum); // down now, whether they hit or not
            Set<UUID> hit = new HashSet<>();
            for (Telegraph z : zones) {
                Vec3 o = z.origin();
                lavaSplash(o, GLOB_RADIUS * 0.9, 14, 3, GLOB_GOB_TICKS); // gone before the next volley's: the budget with four players
                for (LivingEntity e : enemiesIn(z)) {
                    UUID id = e.getUUID();
                    if (hit.contains(id) || count.spent(id)) continue; // at the budget: passed over
                    if (strikeHazard(e, GLOB_DAMAGE)) {
                        hit.add(id);
                        count.landed.merge(id, 1, Integer::sum);
                    }
                }
            }
            playSound(SoundEvents.LAVA_POP, 2f, 0.6f);
        });
    }

    /** Horizontal distance from the titan to a point. */
    private double horizontalDistanceTo(Vec3 p) {
        return Math.hypot(p.x - getX(), p.z - getZ());
    }

    // ------------------------------------------------------------------ the arena: cracks and streams

    /** What a crack did at a column. */
    public enum Crack { CHANGED, NOTHING, REFUSED }

    /**
     * Turns the top of the ground at a column to magma ({@code tag}, until {@code until}): natural ground
     * ({@link ArenaEdits#NATURAL_GROUND}), or the magma shrine's floor near home ({@link #SHRINE_RADIUS}); only with
     * air above it (a plant, a torch or a carpet on it would pop off outside the record) and no creature standing on it
     * or in the air up to 3 blocks over it (a jump, a hover: it would land on magma).
     * Magma already there counts as changed. Anything else leaves the column as it is. (Public: a GameTest hook too.)
     */
    public Crack crack(Vec3 at, String tag, long until) {
        BlockPos.MutableBlockPos p = BlockPos.containing(at.x, at.y + 2, at.z).mutable();
        for (int i = 0; i < 6; i++, p.move(0, -1, 0)) {
            BlockState s = level().getBlockState(p);
            if (s.isAir()) continue;
            if (!crackable(s, p)) return Crack.NOTHING;
            BlockPos top = p.immutable(), up = top.above();
            if (!level().getBlockState(up).isAir() || !level().getFluidState(up).isEmpty()) return Crack.NOTHING;
            // Never under a creature, also one in the air over it (a jump, a hover): 3 blocks up.
            AABB over = new AABB(up).inflate(0.1, 0, 0.1).expandTowards(0, 3, 0);
            if (!level().getEntitiesOfClass(LivingEntity.class, over, LivingEntity::isAlive).isEmpty()) {
                return Crack.NOTHING;
            }
            return arena().set(top, MAGMA, tag, until) ? Crack.CHANGED : Crack.REFUSED;
        }
        return Crack.NOTHING;
    }

    /** Whether the titan may turn this ground block to magma (see {@link #crack}). */
    private boolean crackable(BlockState s, BlockPos p) {
        if (s.is(Blocks.MAGMA_BLOCK) || s.is(ArenaEdits.NATURAL_GROUND)) return true;
        Vec3 home = Vec3.atBottomCenterOf(home());
        return SHRINE_FLOOR.contains(s.getBlock()) && Math.hypot(p.getX() + 0.5 - home.x, p.getZ() + 0.5 - home.z) <= SHRINE_RADIUS;
    }

    /** The scene tick of a stage change on which its clip beats ({@link #PHASE_BEAT}): the cracks run, the streams flow. */
    public int beatTick() {
        return sceneTickOf(BossScene.TRANSITION, PHASE_BEAT);
    }

    /**
     * Runs {@code r} at game time {@code at}, unless the titan is dead or gone by then: now when that time has come (a
     * plan resumed after a reload), else through {@link #laterUnlessDead}.
     */
    private void atTime(long at, Runnable r) {
        long d = at - level().getGameTime();
        if (d <= 0) r.run();
        else laterUnlessDead((int) d, r);
    }

    /**
     * A crack line of stage 2: its straight line (from, to: where its hazard stands if a cell is refused) and its jagged
     * cells, a column every half block of its way.
     */
    private record CrackLine(Vec3 from, Vec3 to, List<Vec3> cells) {}

    /**
     * Stage 2's cracks as planned at the stage change, and the game time they start running (the clip's beat). Saved
     * while they run (as ticks from now: {@code CracksIn}), so a save or an unload in the scene still brings every one of
     * them; empty once they have run.
     */
    private final List<CrackLine> plannedCracks = new ArrayList<>();
    private long cracksAt;
    /** Set as a titan loads with a plan still running (cracks, streams): the rest of it is scheduled on its first tick. */
    private boolean resumePlans;

    /**
     * Stage 2's magma cracks: {@link #CRACK_LINES} jagged lines from {@link #CRACK_FROM} to {@link #CRACK_TO} blocks out
     * (unbroken: a column every half block of their way), planned now and run from the clip's beat ({@link #runCracks}).
     */
    private void spreadCracks() {
        Vec3 c = position();
        double a0 = random.nextDouble() * Math.PI * 2;
        plannedCracks.clear();
        for (int k = 0; k < CRACK_LINES; k++) {
            double base = a0 + Math.PI * 2 * k / CRACK_LINES + (random.nextDouble() - 0.5) * 0.3;
            List<Vec3> cells = new ArrayList<>();
            Set<Long> columns = new HashSet<>();
            double a = base, px = c.x + Math.cos(a) * CRACK_FROM, pz = c.z + Math.sin(a) * CRACK_FROM;
            for (double d = CRACK_FROM; d <= CRACK_TO; d += 0.5) {
                if ((int) (d * 2) % 2 == 0) a = Mth.clamp(a + (random.nextDouble() - 0.5) * 0.5, base - 0.45, base + 0.45);
                if (d > CRACK_FROM) {
                    px += Math.cos(a) * 0.5;
                    pz += Math.sin(a) * 0.5;
                }
                if (columns.add(BlockPos.asLong(Mth.floor(px), 0, Mth.floor(pz)))) cells.add(new Vec3(px, c.y, pz));
            }
            Vec3 from = new Vec3(c.x + Math.cos(base) * CRACK_FROM, c.y, c.z + Math.sin(base) * CRACK_FROM);
            Vec3 to = new Vec3(c.x + Math.cos(base) * CRACK_TO, c.y, c.z + Math.sin(base) * CRACK_TO);
            plannedCracks.add(new CrackLine(from, to, cells));
        }
        cracksAt = level().getGameTime() + beatTick();
        runCracks();
        hint("magma_cracks");
    }

    /** The cells of the stage-2 cracks still running, line by line (a GameTest hook; empty once they have run). */
    public List<List<Vec3>> crackPlan() {
        return plannedCracks.stream().map(CrackLine::cells).toList();
    }

    /**
     * The planned cracks run from {@link #cracksAt}: two cells of each line turn to magma every tick (fight-long edits
     * tagged {@link #CRACKS}), so they run out during the scene. A line with a cell refused (no arena edits, a claim) is
     * a hazard on its straight line instead for {@link #crackFallbackTicks()} ticks (it burns only once the scene is
     * over). Resumed after a reload: the cells already due crack again at once (magma already there changes nothing, and
     * counts its refusals again), the rest on their ticks.
     */
    private void runCracks() {
        long at = cracksAt;
        boolean editsOff = !arena().allowed();
        int span = 0;
        for (CrackLine l : plannedCracks) {
            List<Vec3> cells = l.cells();
            int[] refused = {0};
            for (int s = 0; s < cells.size(); s++) {
                Vec3 cell = cells.get(s);
                atTime(at + s / 2, () -> {
                    if (crack(cell, CRACKS, ArenaEditData.FOREVER) == Crack.REFUSED) refused[0]++;
                });
            }
            int end = cells.size() / 2 + 1;
            span = Math.max(span, end);
            // The lava breaks the ground open along the line as its magma runs out: a low surge running with it (drawn
            // only; not again for a plan resumed long after its beat).
            if (at + 2 >= level().getGameTime()) {
                atTime(at, () -> fx(Fx2.wave(floor(l.from()), floor(l.to()), 0.8, 0.8, end).material(LAVA)));
            }
            atTime(at + end, () -> {
                if (!editsOff && refused[0] == 0) return;
                Telegraph line = Telegraph.line(floor(l.from()), floor(l.to()), 1.0);
                // The burn clock burns it (never in a scene: passiveTick); no pulses of its own.
                int fallback = crackFallbackTicks();
                crackHazards.add(Hazard.start(this, line, fallback, fallback, e -> {}));
            });
        }
        atTime(at + span + 1, plannedCracks::clear);
    }

    /** Stage 3's lava streams once they flow: each a line of points on the ground (its segments' zones burn). Saved. */
    private final List<List<Vec3>> streams = new ArrayList<>();
    /**
     * Stage 3's streams as planned at the stage change, until they flow on the clip's beat, and the game time of that
     * beat. Saved (the time as ticks from now: {@code StreamsIn}), so a save or an unload in the scene before the beat
     * still brings them on time, and the magma under them.
     */
    private final List<List<Vec3>> plannedStreams = new ArrayList<>();
    private long streamsAt;
    /** Game time the streams' zones must be made again (their moving steps). */
    private long streamZonesNext;

    /**
     * The streams' segments as zones (their hit test and what is shown), stream k's segment j at
     * {@code k * STREAM_SEGMENTS + j}. A bend is at most about 10 degrees, so the wedge left open on its outer side is
     * under a tenth of a block (round joints drew a rim inside the stream, busier than the step).
     */
    public List<Telegraph> streamZones() {
        List<Telegraph> out = new ArrayList<>();
        for (List<Vec3> s : streams) {
            for (int k = 0; k + 1 < s.size(); k++) out.add(Telegraph.line(s.get(k), s.get(k + 1), STREAM_HALF_WIDTH));
        }
        return out;
    }

    /** The streams (each its points on the ground, from the inner end out; a GameTest and showcase hook). */
    public List<List<Vec3>> streams() {
        return List.copyOf(streams);
    }

    /**
     * Stage 3's lava streams: {@link #STREAM_COUNT} streams from {@link #STREAM_FROM} to {@link #STREAM_TO} blocks out,
     * {@link #STREAM_SEGMENTS} bending segments each, {@link #STREAM_HALF_WIDTH} each side of their line, planned now and
     * flowing from the clip's beat ({@link #runStreams}).
     */
    private void flowStreams() {
        Vec3 c = position();
        double a0 = random.nextDouble() * Math.PI * 2;
        List<List<Vec3>> made = new ArrayList<>();
        for (int k = 0; k < STREAM_COUNT; k++) {
            double a = a0 + Math.PI * 2 * k / STREAM_COUNT;
            List<Vec3> pts = new ArrayList<>();
            for (int s = 0; s <= STREAM_SEGMENTS; s++) {
                double d = STREAM_FROM + (STREAM_TO - STREAM_FROM) * s / STREAM_SEGMENTS;
                if (s > 0) a += (random.nextDouble() - 0.5) * 0.36;
                Vec3 g = groundAt(c.x + Math.cos(a) * d, c.z + Math.sin(a) * d, c.y);
                pts.add(g != null ? g : new Vec3(c.x + Math.cos(a) * d, floor(c).y, c.z + Math.sin(a) * d));
            }
            made.add(pts);
        }
        streams.clear();
        plannedStreams.clear();
        plannedStreams.addAll(made);
        streamsAt = level().getGameTime() + beatTick();
        runStreams();
    }

    /**
     * The planned streams flow at {@link #streamsAt} ({@link #releaseStreams}: their zones show, the burning starts once
     * the scene is over: passiveTick) and the ground under them turns to magma, a row a tick from the inner end out
     * (fight-long edits tagged {@link #STREAMS}, never under a creature, nothing where the edit is refused: the zone
     * burns all the same). Resumed after a reload: the streams flow on their time (at once if it has passed), the rows
     * already due crack again at once (magma already there changes nothing), the rest on their ticks.
     */
    private void runStreams() {
        long at = streamsAt;
        List<List<Vec3>> all = List.copyOf(plannedStreams.isEmpty() ? streams : plannedStreams);
        if (!plannedStreams.isEmpty()) atTime(at, this::releaseStreams);
        for (List<Vec3> pts : all) {
            List<List<Vec3>> rows = streamRows(pts);
            for (int r = 0; r < rows.size(); r++) {
                List<Vec3> row = rows.get(r);
                atTime(at + r, () -> {
                    for (Vec3 cell : row) {
                        crack(cell, STREAMS, ArenaEditData.FOREVER);
                    }
                });
            }
        }
    }

    /** The planned streams flow: their zones show at once (through the rest of the scene), then passiveTick's steps. */
    private void releaseStreams() {
        if (plannedStreams.isEmpty()) return;
        streams.clear();
        streams.addAll(plannedStreams);
        plannedStreams.clear();
        int life = Math.max(2, sceneTicksLeft() + 1);
        for (Telegraph z : streamZones()) telegraph(z.moving(), stageColor(), life);
        streamZonesNext = level().getGameTime() + life - 1;
        drawStreams(true);
        hint("lava_streams");
    }

    /** The streams' lava, drawn, each segment's in order (a GameTest hook: its handles, stream by stream). Not saved. */
    private final List<Fx2.Handle> streamFx = new ArrayList<>();
    /** Ticks the streams' and the cracks' drawn lava lives before it is made again; how deep a stream's lava is sunk. */
    public static final int ARENA_FX_TICKS = 6000;
    public static final double STREAM_SINK = 0.55, STREAM_LAVA_RADIUS = 0.95;
    /**
     * Segments of a stream one tube of its lava spans (its bends, about 10 degrees, put it at most a quarter block off the
     * magma's line, under its width): half the effects a stream would cost segment by segment.
     */
    public static final int STREAM_LAVA_SPAN = 2;
    /** How far a stream tube reaches past each joint into its neighbour (blocks: past its rounded end's taper). */
    public static final double STREAM_JOINT = 1.1;

    /**
     * How far a stream tube reaches past its joint at {@code at} toward its neighbour's far point {@code other}, the tube
     * running along {@code dir} (pointing away from the neighbour): {@link #STREAM_JOINT} where the stream runs on nearly
     * straight, down to a third of it at a bend of 45 degrees or more.
     */
    private static double joint(Vec3 other, Vec3 at, Vec3 dir) {
        Vec3 n = at.subtract(other);
        if (n.lengthSqr() < 1e-6) return STREAM_JOINT;
        double cos = n.normalize().dot(dir);
        return STREAM_JOINT * Mth.clamp((cos - 0.7) / 0.25, 0.33, 1);
    }

    /**
     * The streams' lava, drawn over the magma under them: along each segment a molten channel (a thick tube of lava half
     * sunk in the ground, so a strip about as wide as the stream shows, its crust drifting), flowing out from the inner
     * end ({@code flowing}: each segment once the one before it has filled, at a block a tick, as the magma rows run;
     * else all at once, after a reload or when its life ran out). Made again when it is not running.
     */
    private void drawStreams(boolean flowing) {
        for (Fx2.Handle h : streamFx) h.stop();
        streamFx.clear();
        for (List<Vec3> pts : streams) {
            double reach = 0;
            for (int k = 0; k + 1 < pts.size(); k += STREAM_LAVA_SPAN) {
                int e = Math.min(pts.size() - 1, k + STREAM_LAVA_SPAN);
                Vec3 a = sunk(pts, k), b = sunk(pts, e);
                // its rounded ends reach into the tubes before and after it (not past the stream's own ends), so the
                // joints where the stream bends show no pinch
                // (shorter at a sharp bend, so a rounded end never pokes out of the magma channel)
                Vec3 dir = b.subtract(a).normalize();
                Vec3 a1 = k > 0 ? a.subtract(dir.scale(joint(sunk(pts, Math.max(0, k - STREAM_LAVA_SPAN)), a, dir))) : a;
                Vec3 b1 = e < pts.size() - 1 ? b.add(dir.scale(joint(sunk(pts, Math.min(pts.size() - 1, e + STREAM_LAVA_SPAN)), b, dir.reverse()))) : b;
                Fx2.Spec seg = Fx2.tube(a1, b1, STREAM_LAVA_RADIUS, ARENA_FX_TICKS).material(LAVA).with(Fx2.NO_BAND); // half sunk: no hot band
                int wait = flowing ? (int) Math.round(reach) : 0;
                reach += a.distanceTo(b);
                if (wait <= 0) streamFx.add(fx(seg));
                else laterUnlessDead(wait, () -> streamFx.add(fx(seg)));
            }
        }
    }

    /** A stream's point {@code i}, sunk as its drawn lava is ({@link #STREAM_SINK}). */
    private static Vec3 sunk(List<Vec3> pts, int i) {
        return pts.get(i).subtract(0, STREAM_SINK, 0);
    }

    /** The streams' drawn lava still running (a GameTest hook). */
    public List<Fx2.Handle> streamFx() {
        return streamFx.stream().filter(Fx2.Handle::running).toList();
    }

    /** The last tick a row of magma is still to come under the streams (planned or flowing), from {@link #streamsAt}. */
    private long streamGroundEnd() {
        int rows = 0;
        for (List<Vec3> pts : plannedStreams.isEmpty() ? streams : plannedStreams) rows = Math.max(rows, streamRows(pts).size());
        return streamsAt + rows;
    }

    /** The block columns under a stream, in rows a block apart along it (from its inner end), each column once. */
    private static List<List<Vec3>> streamRows(List<Vec3> pts) {
        Set<Long> seen = new HashSet<>();
        List<List<Vec3>> rows = new ArrayList<>();
        for (int k = 0; k + 1 < pts.size(); k++) {
            Vec3 a = pts.get(k), b = pts.get(k + 1);
            Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
            double len = d.length();
            if (len < 1e-6) continue;
            Vec3 u = d.scale(1 / len), side = new Vec3(-u.z, 0, u.x);
            for (double s = 0; s < len; s += 1) {
                List<Vec3> row = new ArrayList<>();
                for (double w = -STREAM_HALF_WIDTH + 0.25; w <= STREAM_HALF_WIDTH - 0.25 + 1e-6; w += 0.5) {
                    for (double f = 0; f < 1; f += 0.5) {
                        double x = a.x + u.x * (s + f) + side.x * w, z = a.z + u.z * (s + f) + side.z * w;
                        if (seen.add(BlockPos.asLong(Mth.floor(x), 0, Mth.floor(z)))) {
                            row.add(new Vec3(Mth.floor(x) + 0.5, a.y + (b.y - a.y) * (s / len), Mth.floor(z) + 0.5));
                        }
                    }
                }
                if (!row.isEmpty()) rows.add(row);
            }
        }
        return rows;
    }

    /**
     * The streams' look each tick outside scenes: their zones made again every {@link #STREAM_ZONE_EVERY} ticks (moving
     * steps, so the steady stream shows at full strength without a flicker; also after a reload). They burn on the burn
     * clock ({@link #burnTick}).
     */
    private void tickStreams() {
        if (streams.isEmpty()) return;
        long now = level().getGameTime();
        List<Telegraph> zones = streamZones();
        if (now >= streamZonesNext) {
            for (Telegraph z : zones) telegraph(z.moving(), stageColor(), STREAM_ZONE_EVERY + 1);
            streamZonesNext = now + STREAM_ZONE_EVERY;
        }
        if (now % 20 == 0 && streamFx.stream().noneMatch(Fx2.Handle::running)) drawStreams(false); // ran out, or reloaded
    }

    /** The heat and embers rising off its cracked arena (stage 2 on), made again when not running. Not saved. */
    private Fx2.Handle crackHeat;

    /**
     * From stage 2, heat and embers rise off the magma its cracks laid in the arena: an embers volume over them (round
     * their middle, as far out as they run), sparse, made again when it ran out or after a reload.
     */
    private void tickCrackHeat() {
        if (phase() < 1 || level().getGameTime() % 20 != 0 || (crackHeat != null && crackHeat.running())) return;
        List<BlockPos> cells = arena().positions(CRACKS);
        if (cells.isEmpty()) return;
        double x = 0, y = 0, z = 0;
        for (BlockPos c : cells) {
            x += c.getX() + 0.5;
            y += c.getY() + 1;
            z += c.getZ() + 0.5;
        }
        int n = cells.size();
        crackHeat = fx(Fx2.embers(new Vec3(x / n, y / n, z / n), CRACK_TO + 2, 4.5, ARENA_FX_TICKS).density(0.6));
    }

    // ------------------------------------------------------------------ passive, stage changes, hiding

    /** The heat's drawn embers of the last pulse (stopped as the next one starts). */
    private Fx2.Handle heatFx;
    /** Game time the heat's zone last showed round it (stage 3), or 0. */
    private long auraShownAt;
    /** The heat's zone that burns on the pulse of {@link #heatAt} (null: shown, not burning yet), set by {@link #auraTick}. */
    private Telegraph heatZone;
    /** Game time of the pulse {@link #heatZone} is for. */
    private long heatAt = -1;
    /**
     * GameTest hook: no heat round it (the attack survey: it burns whoever stands near on every pulse, summed into the
     * same hit as a pool's burn, and would blur what an attack deals). Not saved.
     */
    private boolean heatCalm;

    /** GameTest hook: calms its stage-3 heat (no ring, no burn) or lets it burn again. */
    public void setHeatCalm(boolean calm) {
        heatCalm = calm;
    }

    /**
     * Its heat (stage 3), its own aura: on each pulse of the burn clock the ring round it shows, and burns from its second
     * pulse on (the clock sums it into that pulse's burn, {@link #burnTick}, which runs right after). Never while
     * staggered: the heat pauses, and after the stagger it shows once before it burns again.
     */
    @Override
    protected void auraTick(LivingEntity target) {
        if (!(level() instanceof ServerLevel) || phase() < 2 || heatCalm) return;
        long now = level().getGameTime();
        if (now % BURN_EVERY != 0) return;
        Telegraph z = Telegraph.circle(floor(position()), AURA_RADIUS).moving();
        boolean shown = auraShownAt > 0 && now - auraShownAt <= AURA_EVERY;
        telegraph(z, stageColor(), AURA_EVERY + 1);
        auraShownAt = now;
        heatZone = shown ? z : null;
        heatAt = now;
        // its heat, drawn round it: embers and ash rising, the air shimmering (a camera in it sees the haze); each pulse
        // a fresh volume where it stands, fading over the next one's start
        if (heatFx != null) heatFx.stop(); // one volume at a time
        heatFx = fx(Fx2.embers(floor(position()), AURA_RADIUS, 3.8, AURA_EVERY + 12).density(1.6));
        Fx.ring(sl(), ParticleTypes.FLAME, position().add(0, 0.2, 0), AURA_RADIUS, 10, 0);
    }

    /** What it laid in the arena, also while staggered: the streams' look and the burn clock over them. */
    @Override
    protected void passiveTick(LivingEntity target) {
        if (!(level() instanceof ServerLevel)) return;
        tickStreams();
        tickCrackHeat();
        burnTick();
    }

    /**
     * The burn clock: on game time {@code % }{@link #BURN_EVERY}{@code == 0} (outside scenes: passiveTick), every victim
     * takes ONE hit, the sum of what burns it: a stream ({@link #STREAM_DAMAGE}), the heat round the titan from stage 3
     * ({@link #AURA_DAMAGE}, shown as a ring that moves with it, burning from its second pulse: {@link #auraTick}, not
     * while staggered), a lava pool
     * ({@link #POOL_DAMAGE}) and a crack ({@link #CRACK_FALLBACK_DAMAGE}: a crack hazard, or its own magma under the
     * victim's feet or stepped on since the last pulse, {@link #burnedByItsMagma}); each kind once however many of its
     * zones the victim stands in. The sum is cut
     * to {@link #BURN_CAP} (B1: one cap for all its damage over time; all of them came to 11 a second, and its magma's
     * vanilla hot floor about 2 more outside the clock). Hits of separate clocks fell inside each other's damage cooldown
     * and were swallowed or cut short; one summed hit loses none of them.
     * <p>
     * Against a designed hit's damage cooldown (vanilla's 10 ticks): a burn it swallowed (a meteor a few ticks before the
     * pulse) is kept for that victim and tried once more as the cooldown ends, within {@link #COOLDOWN} ticks
     * ({@link #retryBurns}); and a designed hit right after a burn is dealt in full ({@link #strike}). A pool counts a
     * burn down when it landed on someone in it (on the pulse or its retry), or when no one stood in it.
     */
    private void burnTick() {
        long now = level().getGameTime();
        retryBurns(now);
        if (now % BURN_EVERY != 0) return;
        pendingBurns.clear(); // tried once, within the cooldown: never carried into the next pulse
        Map<LivingEntity, Float> burn = new LinkedHashMap<>();
        addBurn(burn, streamZones(), STREAM_DAMAGE);
        if (heatAt == now && heatZone != null) addBurn(burn, List.of(heatZone), AURA_DAMAGE); // the heat, shown this pulse
        pools.removeIf(p -> p.hazard.gone());
        Map<LivingEntity, List<Pool>> poolsOf = new LinkedHashMap<>();
        for (Pool p : pools) {
            for (LivingEntity e : enemiesIn(p.hazard.area())) poolsOf.computeIfAbsent(e, k -> new ArrayList<>()).add(p);
        }
        for (LivingEntity e : poolsOf.keySet()) burn.merge(e, POOL_DAMAGE, Float::sum); // once however many pools
        crackHazards.removeIf(Hazard::gone);
        // a crack, once however many: a crack hazard (its magma refused) or its own magma under the feet
        Set<LivingEntity> cracked = new LinkedHashSet<>();
        for (Hazard hz : crackHazards) cracked.addAll(enemiesIn(hz.area()));
        cracked.addAll(burnedByItsMagma());
        for (LivingEntity e : cracked) burn.merge(e, CRACK_FALLBACK_DAMAGE, Float::sum);
        Set<Pool> landed = new HashSet<>(), stoodIn = new HashSet<>();
        burn.forEach((e, damage) -> {
            float dealt = cappedBurn(damage); // B1: every burn together stays under one cap
            List<Pool> in = poolsOf.getOrDefault(e, List.of());
            stoodIn.addAll(in);
            if (burnOnce(e, dealt)) landed.addAll(in);
            else pendingBurns.put(e.getUUID(), new PendingBurn(e, dealt, in, now));
        });
        for (Pool p : List.copyOf(pools)) {
            if (!stoodIn.contains(p) || landed.contains(p)) countDown(p, now);
        }
    }

    /** Vanilla's damage cooldown: a hit within this many ticks of the last that is no stronger is swallowed. */
    private static final int COOLDOWN = 10;

    /** A burn a victim's damage cooldown swallowed on pulse {@code pulse}, with the pools it would count down. */
    private record PendingBurn(LivingEntity victim, float damage, List<Pool> pools, long pulse) {}

    /** The burns swallowed on the last pulse, by victim: each tried once more as its cooldown ends. */
    private final Map<UUID, PendingBurn> pendingBurns = new LinkedHashMap<>();

    /** A burn that landed: its damage source (which tells its cooldown from another hit's) and when. By victim. */
    private record BurnMark(DamageSource source, long at) {}

    private final Map<UUID, BurnMark> burnMarks = new LinkedHashMap<>();

    /**
     * Each swallowed burn ({@link #pendingBurns}) is tried once, on the first tick its victim's cooldown has ended
     * (within {@link #COOLDOWN} ticks of its pulse); landed, it counts its pools down for that pulse. A victim gone, or
     * still in a cooldown past that, is dropped. (passiveTick: never in a scene.)
     */
    private void retryBurns(long now) {
        burnMarks.values().removeIf(m -> now - m.at() > COOLDOWN);
        for (var it = pendingBurns.values().iterator(); it.hasNext(); ) {
            PendingBurn b = it.next();
            LivingEntity e = b.victim();
            if (now - b.pulse() > COOLDOWN || !isEnemy(e) || e.level() != level()) {
                it.remove();
            } else if (e.invulnerableTime <= COOLDOWN) {
                it.remove();
                if (burnOnce(e, b.damage())) {
                    for (Pool p : b.pools()) if (pools.contains(p)) countDown(p, b.pulse());
                }
            }
        }
    }

    /**
     * One burn on {@code e}, a hazard ({@link #strikeHazard}: past a shield, no knockback); landed, it is marked, so a
     * designed hit right after is dealt in full.
     */
    private boolean burnOnce(LivingEntity e, float damage) {
        DamageSource before = e.getLastDamageSource();
        boolean landed = strikeHazard(e, damage);
        DamageSource after = e.getLastDamageSource();
        if (landed && after != null && after != before && after.getEntity() == this) {
            burnMarks.put(e.getUUID(), new BurnMark(after, level().getGameTime()));
        }
        return landed;
    }

    /** A pool's burn for {@code pulse} counted (once per pulse); after its last it goes. */
    private void countDown(Pool p, long pulse) {
        if (p.counted == pulse) return;
        p.counted = pulse;
        if (--p.left <= 0) {
            p.discard();
            pools.remove(p);
        }
    }

    /**
     * {@link CelestialBoss#strike}, but a designed hit (a blow or a hazard) that comes while its target's damage cooldown
     * is one of its own burns (the burn clock's, the last hit that landed on it, within {@link #COOLDOWN} ticks) clears
     * that cooldown first, for this target only: the hit is dealt in full instead of for what it has over the burn (trap
     * 1: the titan's own hits never cut each other). Any other cooldown (another mob's hit, its own designed hit) stays.
     * A hit refused all the same (the target cannot be hurt now) leaves the target as it was: its cooldown back, and the
     * burn's mark, for the next designed hit.
     */
    @Override
    public boolean strike(LivingEntity e, float damage, boolean hazard) {
        BurnMark m = burnMarks.remove(e.getUUID());
        int cooldown = e.invulnerableTime;
        boolean cleared = m != null && e.invulnerableTime > COOLDOWN && e.getLastDamageSource() == m.source();
        if (cleared) e.invulnerableTime = 0;
        boolean landed = super.strike(e, damage, hazard);
        if (cleared && !landed) {
            e.invulnerableTime = cooldown;
            burnMarks.put(e.getUUID(), m);
        }
        return landed;
    }

    /** Adds {@code damage} to the burn of every enemy in any of {@code zones} (once however many it stands in). */
    private void addBurn(Map<LivingEntity, Float> burn, List<Telegraph> zones, float damage) {
        Set<LivingEntity> in = new LinkedHashSet<>();
        for (Telegraph z : zones) in.addAll(enemiesIn(z));
        for (LivingEntity e : in) burn.merge(e, damage, Float::sum);
    }

    /**
     * The enemies its magma burns on this pulse (one crack burn each, {@link #CRACK_FALLBACK_DAMAGE}; vanilla's hot floor
     * is refused on its magma, {@link MagmaHotFloor}): whoever stands on it now ({@link #onItsMagma}), and whoever
     * stepped on it since the last pulse and was refused vanilla's hot floor there ({@link MagmaHotFloor#lastStep}: a
     * sprinter crossing a crack line, a jumper touching down between two pulses), unless vanilla would have refused it
     * the hot floor anyway ({@link MagmaHotFloor#vanillaRefuses}: Fire Resistance, fire immunity, Frost Walker, the fire
     * damage game rule, the Ascendant set). The floor is vanilla's hazard moved onto the clock, so it keeps vanilla's
     * escapes; its other burns (a boss hazard, no fire) ignore them as before. A step counts on the pulse of its game
     * time too (a player's movement comes after the level's tick, so after that pulse), and is used up once burned, so
     * it never counts twice. Searched over the whole build height within its arena's reach of home (edits are bounded
     * only horizontally).
     */
    private List<LivingEntity> burnedByItsMagma() {
        if (arena().count() == 0 || !(level() instanceof ServerLevel s)) return List.of();
        BlockPos home = home();
        int r = ArenaEdits.RADIUS + 1;
        AABB reach = new AABB(home.getX() - r, s.getMinBuildHeight(), home.getZ() - r,
                home.getX() + r + 1, s.getMaxBuildHeight(), home.getZ() + r + 1);
        Set<LivingEntity> out = new LinkedHashSet<>();
        for (LivingEntity e : enemiesIn(reach)) if (onItsMagma(e)) out.add(e);
        MagmaHotFloor.stepsSince(s.getGameTime() - BURN_EVERY).forEach((e, step) -> {
            if (e.level() == s && isEnemy(e) && isItsMagma(step.pos())) out.add(e);
        });
        out.removeIf(e -> MagmaHotFloor.vanillaRefuses(s, e));
        for (LivingEntity e : out) {
            MagmaHotFloor.Step step = MagmaHotFloor.lastStep(e);
            if (step != null && isItsMagma(step.pos())) MagmaHotFloor.forget(e); // burned for it: once a pulse
        }
        return new ArrayList<>(out);
    }

    /**
     * Whether {@code e} stands on its own magma now: on the ground, the block it steps on (the one vanilla's
     * {@code MagmaBlock.stepOn} is given, {@code getOnPosLegacy}) one of this titan's magma edits, and not sneaking
     * ({@code isSteppingCarefully}, as {@code stepOn} asks).
     */
    @SuppressWarnings("deprecation") // getOnPosLegacy: the position vanilla steps on
    private boolean onItsMagma(LivingEntity e) {
        return e.onGround() && !e.isSteppingCarefully() && isItsMagma(e.getOnPosLegacy());
    }

    /** Whether the block is one of this titan's magma edits ({@link #CRACKS}, {@link #STREAMS}, {@link #FIST_CRACKS}) now. */
    private boolean isItsMagma(BlockPos p) {
        return MagmaHotFloor.magmaTag(arena().standingTag(p));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (resumePlans) {
            // Loaded with a plan still running (saved in the scene before the beat, or while its magma ran): its
            // scheduled steps were lost with the old titan, so the rest comes now and on time.
            resumePlans = false;
            if (isAlive() && !plannedCracks.isEmpty()) runCracks();
            if (isAlive() && resumeStreams) runStreams();
            resumeStreams = false;
        }
        if (shellBroke) {
            shellBroke = false;
            shellHp = 0;
            shellUntil = 0;
            staggerNow();
        } else if (shellHp > 0 && level().getGameTime() >= shellUntil) {
            dropShell(); // it crumbles with its time: no stagger
        }
        if (shellHp <= 0 && shellPlates() > 0) entityData.set(SHELL_SHOWN, 0);
    }

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. The lava pools and the hazards of refused cracks
     * go, and so does the shell (it crumbles, no stagger). On the clip's beat ({@link #beatTick()}: its fists strike the
     * ground, lava bursts up at them): stage 2's magma cracks run out, stage 3's lava streams flow. Stage 3 also enrages
     * it (faster).
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        for (Pool p : pools) p.discard();
        pools.clear();
        for (Hazard h : crackHazards) h.discard();
        crackHazards.clear();
        dropShell();
        // Its fists strike the ground on the clip's beat (lava bursts up at them): only seen (spec 1.6: no damage).
        laterUnlessDead(beatTick(), () -> fistsStrike(s, false));
        if (phase == 1) spreadCracks();
        if (phase == 2) {
            flowStreams();
            enrage();
        }
    }

    /**
     * Its own stage-change burst (instead of the framework's ring of particles), as the shockwave goes out: a ring of lava
     * surging out over the ground to the shockwave's reach, molten rock flung up out of it. Low, round its feet: the body
     * stays in view above the title card.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 c = floor(position());
        double r = CelestialBoss.SHOCKWAVE_RADIUS + getBbWidth() / 2;
        fx(Fx2.pool(c, r, 22).inner(r - 2).height(0.35).material(LAVA));
        fx(Fx2.debris(c.add(0, 0.5, 0), c, r - 1, Fx2.Piece.ROCK, 36).count(14).height(1.6).inner(0.3));
    }

    /** How much faster it moves in stage 3 (the 1.x enrage), a share of its base speed. */
    public static final double ENRAGE_SPEED = 0.25;

    /** Stage 3: it moves a quarter faster (the 1.x enrage; a transient modifier, so it is put back on load). */
    private void enrage() {
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(ENRAGE, ENRAGE_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** Stage 3 enrages it ({@link #ENRAGE_SPEED}): its walk clip strides for that. */
    @Override
    protected double stageSpeed(int phase) {
        return phase >= 2 ? 1 + ENRAGE_SPEED : 1;
    }

    /** A hidden target: it melts through the cover (arena edits, restored after the fight), or teleports if it cannot. */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        Vec3 from = getEyePosition(), to = target.getEyePosition();
        if (!breakCover(target)) return false;
        if (level() instanceof ServerLevel s) {
            // it melts through: a jet of lava bores along the opened line, smoke trailing it
            fx(Fx2.tube(from, to, 0.45, 14).inner(0.3).material(LAVA));
            for (double f = 0.1; f < 1; f += 0.16) {
                Vec3 p = from.lerp(to, f);
                s.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 1, 0.2, 0.2, 0.2, 0.01);
            }
        }
        playSound(SoundEvents.LAVA_EXTINGUISH, 2f, 0.5f);
        return true;
    }

    // ------------------------------------------------------------------ animations, the intro and the death

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * Ticks of the "intro" clip (tools/art/titans/magma_titan_anims.py reads them from the timings export): the titan
     * crouches as a heap of cooled rock under a crust of plates, which cracks open as it heaves ({@link #INTRO_HEAVES}:
     * lava glows out between them), bursts off as it rears up ({@link #INTRO_BURST}: the plates fly apart) and, in the
     * full intro only (the veterans' 40 ticks end before it), it pounds the ground with both fists ({@link #INTRO_SLAM}:
     * lava bursts up at them and in a ring).
     */
    public static final List<Integer> INTRO_HEAVES = List.of(6, 11);
    public static final int INTRO_BURST = 16, INTRO_SLAM = 88;
    /**
     * Where its right fist strikes the ground in the intro's slam and in the stage changes (model pixels, Bedrock axes:
     * before it, at its right; the left fist mirrored). Exported as the point "slam_fist"; the clips solve the fists there.
     */
    public static final Vec3 SLAM_FIST = new Vec3(-15, 0, -38);
    /**
     * Where its right fist strikes the ground in magma_fist's punch (model pixels): before it, a little right of its
     * middle, inside the punch circle ({@link #FIST_REACH} before it). Exported as the point "punch_fist".
     */
    public static final Vec3 PUNCH_FIST = new Vec3(-8, 0, -42);

    /** Pieces of the intro's crust: plates standing round it, plates over its back. */
    public static final int CRUST_SLABS = 9, CRUST_CAPS = 3;
    /** Ticks the crust's plates take to fly apart and crumble after the burst. */
    public static final int CRUST_FLIGHT = 14;
    /** Radius of the crust (blocks), and how far its centre sits in front of the titan's (it crouches forward in it). */
    private static final double CRUST_RADIUS = 1.6, CRUST_FORWARD = 0.35;

    /** The intro crust's pieces while they stand or fly (server): discarded with the titan. */
    private List<CrustPiece> crust = List.of();

    /** One piece of the crust: its display, the way it flies, its shape. */
    private record CrustPiece(Display.BlockDisplay display, Vec3 out, Vector3f offset, Quaternionf rot, Vector3f size, boolean cap) {}

    /** Intro tick on which the crust bursts: the clip's {@link #INTRO_BURST}, as the scene counts ({@link #sceneTickOf}). */
    public int crustBurst() {
        return sceneTickOf(BossScene.INTRO, INTRO_BURST);
    }

    /** The intro crust's pieces still standing or flying (a GameTest hook). */
    public int crustPieces() {
        return (int) crust.stream().filter(p -> !p.display().isRemoved()).count();
    }

    /**
     * The intro: the titan wakes as a heap of cooled rock, crouched under a crust of basalt and blackstone plates with
     * magma in the cracks (Fx displays round it, their tops leaning in, and plates over its back). On each heave of the
     * clip ({@link #INTRO_HEAVES}) the crust jolts and lava spits out between the plates; on {@link #crustBurst()} it
     * bursts: the plates fly out, turned away from the side it faces (the players, and the title card under it), tumble,
     * fall and crumble within {@link #CRUST_FLIGHT} ticks. In the full intro its fists strike the ground on
     * {@link #INTRO_SLAM} (lava at both fists and a ring of it round them). All on the ticks the clip shows them
     * ({@link #sceneTickOf}). A titan removed mid-intro takes its crust with it ({@link #remove}); every piece also has
     * its own lifetime, and Fx displays never survive a reload. Without cinematic scenes there is no intro.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        List<CrustPiece> pieces = buildCrust(s);
        crust = pieces;
        playSound(SoundEvents.BASALT_PLACE, 2f, 0.5f);
        // laterUnlessRemoved, not laterUnlessDead: a titan killed mid-intro still bursts out of its crust. Gone
        // (discarded), it took the pieces with it (remove).
        int burst = crustBurst();
        int sign = 1;
        for (int heave : INTRO_HEAVES) {
            int k = sign;
            laterUnlessRemoved(sceneTickOf(BossScene.INTRO, heave), () -> crackCrust(pieces, k));
            sign = -sign;
        }
        laterUnlessRemoved(burst, () -> burstCrust(s, pieces));
        laterUnlessRemoved(burst + CRUST_FLIGHT + 2, () -> {
            if (crust == pieces) crust = List.of();
        });
        int slam = sceneTickOf(BossScene.INTRO, INTRO_SLAM);
        if (slam < ticks) laterUnlessRemoved(slam, () -> fistsStrike(s, true));
    }

    private List<CrustPiece> buildCrust(ServerLevel s) {
        List<CrustPiece> out = new ArrayList<>();
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        Vec3 c = position().add(front.scale(CRUST_FORWARD));
        int life = crustBurst() + CRUST_FLIGHT + 2;
        for (int k = 0; k < CRUST_SLABS + CRUST_CAPS; k++) {
            boolean cap = k >= CRUST_SLABS;
            double a = cap ? Math.PI * 2 * (k - CRUST_SLABS) / CRUST_CAPS + 0.5 : Math.PI * 2 * k / CRUST_SLABS + random.nextDouble() * 0.3;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            float yaw = (float) Math.atan2(dir.x, dir.z);
            Quaternionf rot;
            Vector3f size, offset;
            if (cap) { // plates over its back, leaning out: a dome of rock
                size = new Vector3f(1.6f + random.nextFloat() * 0.3f, 0.5f, 1.5f);
                rot = new Quaternionf().rotateY(yaw).rotateX(0.35f + random.nextFloat() * 0.15f);
                offset = new Vector3f((float) dir.x * 0.55f, 2.6f + random.nextFloat() * 0.25f, (float) dir.z * 0.55f);
            } else { // slabs standing round it, their tops leaning in
                float r = (float) (CRUST_RADIUS + random.nextDouble() * 0.15);
                size = new Vector3f(1.3f + random.nextFloat() * 0.35f, 2.5f + random.nextFloat() * 0.6f, 0.45f);
                rot = new Quaternionf().rotateY(yaw).rotateX(-(0.22f + random.nextFloat() * 0.12f));
                offset = new Vector3f((float) dir.x * r, 0, (float) dir.z * r);
            }
            BlockState state = k % 4 == 3 ? MAGMA : k % 4 == 1 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.BASALT.defaultBlockState();
            Display.BlockDisplay d = Fx.block(s, c, state, crustShape(offset, rot, size), life);
            out.add(new CrustPiece(d, dir, offset, rot, size, cap));
        }
        return out;
    }

    /** A crust piece's shape: the block scaled to {@code size}, centred on its base, turned, moved to {@code offset}. */
    private static Transformation crustShape(Vector3f offset, Quaternionf rot, Vector3f size) {
        Vector3f t = new Vector3f(-size.x / 2f, 0, -size.z / 2f).rotate(rot).add(offset);
        return new Transformation(t, rot, size, new Quaternionf());
    }

    /** A heave inside the crust: every piece jolts a little ({@code sign}: which way) and lava spits out between them. */
    private void crackCrust(List<CrustPiece> pieces, int sign) {
        for (CrustPiece p : pieces) {
            Quaternionf r = new Quaternionf(p.rot()).rotateZ(sign * 0.05f * (random.nextFloat() + 0.5f));
            Vector3f o = new Vector3f(p.offset()).add((float) p.out().x * 0.07f, 0, (float) p.out().z * 0.07f);
            Fx.reshape(p.display(), crustShape(o, r, p.size()), 2);
        }
        playSound(SoundEvents.BASALT_BREAK, 2f, 0.5f);
        playSound(SoundEvents.LAVA_POP, 1.5f, 0.6f);
        Vec3 c = position();
        // lava wells up between the plates (a pool at its feet, spreading out under them) and spits out through the cracks
        if (sign > 0) fx(Fx2.pool(floor(c), CRUST_RADIUS + 0.9, crustBurst() - sceneTickOf(BossScene.INTRO, INTRO_HEAVES.get(0)) + 30).material(LAVA));
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        for (int k = 0; k < 3; k++) {
            double a = Math.PI * (0.35 + 1.3 * random.nextDouble()) + Math.atan2(front.z, front.x); // to its sides and behind it
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 from = c.add(d.scale(CRUST_RADIUS * 0.8)).add(0, 1.2 + random.nextDouble(), 0);
            fx(Fx2.tube(from, floor(c).add(d.scale(CRUST_RADIUS + 1.4 + random.nextDouble())), 0.16, 10).height(0.8).material(LAVA));
        }
        sl().sendParticles(ParticleTypes.SMOKE, c.x, c.y + 2.2, c.z, 4, 1.0, 0.6, 1.0, 0.02);
    }

    /**
     * The burst: each piece flies out and up, tumbling, then falls and crumbles away. Pieces on the side the titan faces
     * fly out sideways and a little back instead, so nothing flies at the players watching or across the title card
     * under the titan.
     */
    private void burstCrust(ServerLevel s, List<CrustPiece> pieces) {
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        Vec3 side = new Vec3(-front.z, 0, front.x);
        // The crust flies apart as molten rock: its plates (the displays) go, chunks of it and gobs of the lava under it
        // are flung out to its sides and a little back (clear of the players and the title card in front), and a ring of
        // lava runs out over the ground round it.
        for (CrustPiece p : pieces) p.display().discard();
        Vec3 c = floor(position());
        for (int k : new int[]{-1, 1}) {
            Vec3 land = c.add(side.scale(k * 2.6)).add(front.scale(-1.2));
            fx(Fx2.debris(c.add(0, 1.6, 0), land, 2.4, Fx2.Piece.ROCK, CRUST_FLIGHT + 26).count(8).height(1.8).inner(0.55));
            fx(Fx2.debris(c.add(0, 1.4, 0), land, 2.8, Fx2.Piece.LAVA_BOMB, CRUST_FLIGHT + 26).count(6).height(2.2).inner(0.3));
        }
        fx(Fx2.pool(c, CRUST_RADIUS + 2.4, 34).inner(CRUST_RADIUS + 0.4).height(0.3).material(LAVA));
        s.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 2.0, c.z, 6, 1.4, 0.8, 1.4, 0.04);
        playSound(SoundEvents.BASALT_BREAK, 3f, 0.4f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.8f);
    }

    /**
     * Its fists strike the ground ({@link #SLAM_FIST} and its mirror): lava and smoke burst up at both; with
     * {@code ring} a ring of lava runs out round them (the intro's slam). Seen only: no damage, no push.
     */
    private void fistsStrike(ServerLevel s, boolean ring) {
        for (int side : new int[]{1, -1}) {
            Vec3 p = modelPoint(new Vec3(SLAM_FIST.x * side, SLAM_FIST.y, SLAM_FIST.z));
            Vec3 g = ground(p.x, p.z, p.y + 1);
            lavaSplash(g, 1.4, 30, 5); // lava bursts up where each fist strikes
            s.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y + 0.4, p.z, 3, 0.4, 0.2, 0.4, 0.03);
        }
        if (ring) { // the intro's slam: a ring of lava runs out round its fists
            Vec3 m = modelPoint(new Vec3(0, 0, SLAM_FIST.z));
            fx(Fx2.pool(ground(m.x, m.z, m.y + 1), 3.2, 26).inner(2.0).height(0.3).material(LAVA));
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.6f);
    }

    /**
     * Ticks of the "death" clip (magma_titan_anims.py reads them from the timings export): it drops onto its knees
     * ({@link #DEATH_KNEES}), slumps forward onto its fists ({@link #DEATH_FISTS}) and crumbles into the ground as its
     * fire goes out ({@link #DEATH_CRUMBLE}; gone 16 ticks later).
     */
    public static final int DEATH_KNEES = 24, DEATH_FISTS = 60, DEATH_CRUMBLE = 96;
    /** The pool of lava it sinks into as it crumbles (blocks). */
    public static final double DEATH_POOL_RADIUS = 3.2;
    /**
     * Where those happen on the model (model pixels, the right side; the left mirrored): its right knee as it meets the
     * ground, its right fist as it lands. Exported as the points "death_knee" and "death_fist": the clip solves its fists
     * onto death_fist and checks that its knee comes down on death_knee (magma_titan_anims.py).
     */
    public static final Vec3 DEATH_KNEE = new Vec3(-9.2, 1, 5.3), DEATH_FIST = new Vec3(-17, 1, -40);
    /** Before its chest, where smoke and sparks fly off as the killing blow rocks it (model pixels; exported "death_blow"). */
    public static final Vec3 DEATH_BLOW_AT = new Vec3(0, 44, -16);

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body): smoke and sparks off its chest
     * as the blow rocks it, dust and lava at each knee as it drops onto them, lava splashing where its fists land as it
     * slumps onto them, and as it crumbles a ring of rock chunks flung out round it, magma spikes sinking back and smoke.
     * Each fires on the tick the clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too. Small and off
     * the body until it crumbles.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // Worked out once as the death begins (also for a titan loaded mid-death): the scene's speed is fixed.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 p = modelPoint(DEATH_BLOW_AT); // just before its chest
            sl.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 8, 0.4, 0.3, 0.4, 0.02);
        }
        if (deathTime == beats.knees()) {
            for (int side : new int[]{1, -1}) {
                Vec3 p = modelPoint(new Vec3(DEATH_KNEE.x * side, DEATH_KNEE.y, DEATH_KNEE.z));
                Vec3 g = ground(p.x, p.z, p.y + 1);
                fx(Fx2.debris(g.add(0, 0.3, 0), g, 1.2, Fx2.Piece.ROCK, 30).count(5).height(0.8).inner(0.22)); // the ground cracks
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 3, 0.3, 0.1, 0.3, 0.02);
            }
            playSound(SoundEvents.ANVIL_LAND, 1.2f, 0.4f);
        }
        if (deathTime == beats.fists()) {
            for (int side : new int[]{1, -1}) {
                Vec3 p = modelPoint(new Vec3(DEATH_FIST.x * side, DEATH_FIST.y, DEATH_FIST.z));
                lavaSplash(ground(p.x, p.z, p.y + 1), 1.3, 40, 4); // its lava splashes where its fists land
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 3, 0.35, 0.1, 0.35, 0.02);
            }
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.5f);
        }
        if (deathTime == beats.crumble()) {
            // It crumbles into its own lava: a pool of it spreading under it that it sinks into, its rock and its molten
            // gobs flung out round it, its embers rising.
            Vec3 c = floor(position());
            int left = Math.max(10, sceneLength() - deathTime + 6);
            fx(Fx2.pool(c, DEATH_POOL_RADIUS, left).material(LAVA));
            fx(Fx2.debris(c.add(0, 1.4, 0), c, 4.2, Fx2.Piece.ROCK, 44).count(14).height(2.2).inner(0.48));
            fx(Fx2.debris(c.add(0, 1.2, 0), c, 4.5, Fx2.Piece.LAVA_BOMB, 44).count(10).height(2.6).inner(0.3));
            fx(Fx2.embers(c, DEATH_POOL_RADIUS + 1, 5, left).density(1.5));
            Vec3 mid = c.add(0, 1.0, 0);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, mid.x, mid.y + 0.5, mid.z, 10, 1.4, 0.8, 1.4, 0.05);
            playSound(SoundEvents.BASALT_BREAK, 3f, 0.4f);
            playSound(SoundEvents.LAVA_EXTINGUISH, 2.5f, 0.5f);
        }
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow (clip tick 2), the knees, the fists
     * and the crumble ({@link #deathCrumbleTick()}).
     */
    private record DeathBeats(int blow, int knees, int fists, int crumble) {
        static DeathBeats of(MagmaTitan t) {
            return new DeathBeats(t.sceneTickOf(BossScene.DEATH, 2), t.sceneTickOf(BossScene.DEATH, DEATH_KNEES),
                    t.sceneTickOf(BossScene.DEATH, DEATH_FISTS), t.deathCrumbleTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The DEATH scene tick on which it crumbles (the clip's {@link #DEATH_CRUMBLE}), in either mode. */
    public int deathCrumbleTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_CRUMBLE);
    }

    /** A point of the model (model pixels, Bedrock axes) in the world: turned with the body, grown with the stage. */
    private Vec3 modelPoint(Vec3 px) {
        double s = stageSize() / 16.0;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);      // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);     // the titan's right
        double forward = -px.z * s, right = -px.x * s;     // Bedrock: -z is the front, -x the model's right
        return position().add(fx * forward + rx * right, px.y * s, fz * forward + rz * right);
    }

    /**
     * The timings the clips are made to beyond each attack's windows (magma_titan_anims.py reads them): where its fists
     * strike (the slam, the punch), the moments inside an attack (the meteors' calls and landings, the breath's hits,
     * the punch, the cataclysm's second set, the rain's volleys and end), and the moments of the intro, stage-change and
     * death clips the server times its effects to ({@link #onIntro}, {@link #onPhaseChange}, {@link #deathFx}).
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        x.point("slam_fist", SLAM_FIST);
        x.point("punch_fist", PUNCH_FIST);
        x.point("death_knee", DEATH_KNEE);
        x.point("death_fist", DEATH_FIST);
        x.point("breath_mouth", BREATH_MOUTH);
        x.point("death_blow", DEATH_BLOW_AT);
        for (int k = 0; k < SHELL_BONES.size(); k++) x.point(SHELL_BONES.get(k), SHELL_AT[k]); // where each plate sits
        int meteorAt = attack("meteor").impactTick();
        int[] landings = new int[METEOR_VOLLEYS], calls = new int[METEOR_VOLLEYS];
        for (int k = 0; k < METEOR_VOLLEYS; k++) {
            landings[k] = meteorAt + k * METEOR_EVERY;
            calls[k] = landings[k] - METEOR_FALL;
        }
        x.beat("attack.meteor", "calls", calls);
        x.beat("attack.meteor", "landings", landings);
        int breathAt = attack("flame_breath").impactTick();
        int[] breaths = new int[BREATH_HITS];
        for (int k = 0; k < BREATH_HITS; k++) breaths[k] = breathAt + k * BREATH_EVERY;
        x.beat("attack.flame_breath", "hits", breaths);
        int fistAt = attack("magma_fist").impactTick();
        x.beat("attack.magma_fist", "punch", fistAt + FIST_SLIDE_TICKS);
        x.beat("attack.magma_fist", "crack_end", fistAt + FIST_SLIDE_TICKS + CRACK_LENGTH);
        int cataAt = attack("cataclysm").impactTick();
        x.beat("attack.cataclysm", "second_shown", cataAt + FISSURE_SECOND_SHOWN);
        x.beat("attack.cataclysm", "second", cataAt + FISSURE_SECOND);
        int rainAt = attack("molten_rain").impactTick();
        int[] volleys = new int[RAIN_VOLLEYS];
        for (int k = 0; k < RAIN_VOLLEYS; k++) volleys[k] = rainAt + k * RAIN_EVERY;
        x.beat("attack.molten_rain", "volleys", volleys);
        x.beat("attack.molten_rain", "rain_end", volleys[RAIN_VOLLEYS - 1] + RAIN_FALL);
        x.beat("intro", "heaves", INTRO_HEAVES.stream().mapToInt(Integer::intValue).toArray());
        x.beat("intro", "burst", INTRO_BURST);
        x.beat("intro", "slam", INTRO_SLAM);
        x.beat("phase2", "strike", PHASE_BEAT);
        x.beat("phase3", "strike", PHASE_BEAT);
        x.beat("death", "knees", DEATH_KNEES);
        x.beat("death", "fists", DEATH_FISTS);
        x.beat("death", "crumble", DEATH_CRUMBLE);
        exportWalk(x);
    }

    // ------------------------------------------------------------------ end, saving

    @Override
    public void die(DamageSource src) {
        boolean wasDead = dead;
        super.die(src);
        if (!level().isClientSide && !wasDead && dead) dropShell(); // an event may cancel the death
    }

    /** The shell's plates and the intro crust go with the titan (on any removal: Fx displays never survive a reload anyway). */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            for (CrustPiece p : crust) p.display().discard();
            crust = List.of();
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (shellHp > 0) {
            tag.putFloat("ShellHp", shellHp);
            tag.putFloat("ShellMax", shellMax);
            tag.putLong("ShellUntil", shellUntil);
        }
        long now = level().getGameTime();
        if (!streams.isEmpty()) tag.put("Streams", writeLines(streams));
        // Plans still running (trap 5): their times as ticks from now, so an unload that stops the titan's clock while
        // the level's runs on keeps them in step with its scene.
        if (!plannedStreams.isEmpty()) tag.put("PlannedStreams", writeLines(plannedStreams));
        if (!plannedStreams.isEmpty() || (!streams.isEmpty() && now <= streamGroundEnd())) tag.putLong("StreamsIn", streamsAt - now);
        if (!plannedCracks.isEmpty()) {
            List<List<Vec3>> lines = new ArrayList<>();
            for (CrackLine l : plannedCracks) {
                List<Vec3> pts = new ArrayList<>(List.of(l.from(), l.to()));
                pts.addAll(l.cells());
                lines.add(pts);
            }
            tag.put("CrackPlan", writeLines(lines));
            tag.putLong("CracksIn", cracksAt - now);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shellHp = tag.getFloat("ShellHp");
        shellMax = tag.getFloat("ShellMax");
        shellUntil = tag.getLong("ShellUntil");
        // loaded with a shell: its plates stand again at once (the parts of the model it has left)
        entityData.set(SHELL_SHOWN, shellHp > 0 && shellMax > 0 ? Math.min(SHELL_PLATES, Mth.ceil(SHELL_PLATES * shellHp / shellMax)) : 0);
        long now = level().getGameTime();
        streams.clear();
        streams.addAll(readLines(tag, "Streams", 2));
        plannedStreams.clear();
        plannedStreams.addAll(readLines(tag, "PlannedStreams", 2));
        resumeStreams = tag.contains("StreamsIn");
        streamsAt = now + tag.getLong("StreamsIn");
        plannedCracks.clear();
        for (List<Vec3> pts : readLines(tag, "CrackPlan", 3)) plannedCracks.add(new CrackLine(pts.get(0), pts.get(1), List.copyOf(pts.subList(2, pts.size()))));
        cracksAt = now + tag.getLong("CracksIn");
        resumePlans = resumeStreams || !plannedCracks.isEmpty();
        streamZonesNext = 0;
        if (phase() >= 2) enrage();
    }

    /** Whether the streams' plan (their flowing, the magma under them) was saved still running: resumed on the first tick. */
    private boolean resumeStreams;

    /** Lines of points as NBT: a list per line, its points' x, y, z after each other. */
    private static ListTag writeLines(List<List<Vec3>> lines) {
        ListTag list = new ListTag();
        for (List<Vec3> s : lines) {
            ListTag pts = new ListTag();
            for (Vec3 p : s) {
                pts.add(DoubleTag.valueOf(p.x));
                pts.add(DoubleTag.valueOf(p.y));
                pts.add(DoubleTag.valueOf(p.z));
            }
            list.add(pts);
        }
        return list;
    }

    /** {@link #writeLines}' lines back, each with at least {@code min} points (shorter ones are dropped). */
    private static List<List<Vec3>> readLines(CompoundTag tag, String key, int min) {
        List<List<Vec3>> out = new ArrayList<>();
        for (Tag t : tag.getList(key, Tag.TAG_LIST)) {
            ListTag pts = (ListTag) t;
            List<Vec3> s = new ArrayList<>();
            for (int k = 0; k + 2 < pts.size(); k += 3) s.add(new Vec3(pts.getDouble(k), pts.getDouble(k + 1), pts.getDouble(k + 2)));
            if (s.size() >= min) out.add(s);
        }
        return out;
    }
}
