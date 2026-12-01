package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Storm Titan (500 HP), on the 2.0 framework (docs/bosses2/LANE-NOTES-titans.md has its decisions and numbers).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: lightning_call (bolts on warning circles under every player and round its target), wind_gust (a cone
 *       of wind that throws), thunder_clap (a circle round it), thunder_spear (a spear thrown at the target's ground, it
 *       bursts in a {@link #SPEAR_RADIUS}-block circle), sky_bolt (anti-air: lightning strikes a flier directly and
 *       grounds it);</li>
 *   <li>stage 2 adds storm_dash (the gap closer: a dash along a line through the target), chain_lightning (a bolt
 *       that leaps on to up to {@link #CHAIN_LINKS} players or its own Storm Wisps, each within {@link #CHAIN_RANGE}
 *       blocks of the last) and static_field ({@link #STATIC_FIELDS} circles that pulse every {@link #STATIC_EVERY}
 *       ticks for 10 s). The combo storm_surge chains storm_dash, thunder_clap and chain_lightning;</li>
 *   <li>stage 3 adds tempest (the ultimate: a ring of lightning spreads out, two drifting gaps in it) and eye_of_storm
 *       (a wall of lightning closes in on the calm eye round the titan while the storm draws everyone toward it).</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on its first tick) and RECOVERY. From stage
 * 2 the sky strikes near every player every {@link #SKY_STRIKE_EVERY} ticks (a warning circle first).
 *
 * <p>Its arena: as stage 2 begins, {@link #ROD_COUNT} copper lightning rods (two vanilla lightning rods stacked, timed
 * arena edits tagged {@link #RODS} that last the fight) grow in a ring round the titan, each with a bolt. Every
 * {@link #ROD_EVERY} ticks lightning strikes every rod and hits everyone within {@link #ROD_REACH} blocks of it, after a
 * warning circle. Players may break them: a rod with a block broken falls (its other block goes too) and is not
 * restored; the ground under it, and the plants the rods stood in, come back after the fight. Without arena edits (or
 * where a rod is refused) a storm point strikes in its place for {@link #ROD_FALLBACK_STRIKES} strikes.
 *
 * <p>Its lightning is drawn, never an entity (Fx 2.0, {@link #lightningAt}): real branching bolts from the storm above,
 * crackling arcs where its lightning leaps (the chain, the dash, the static fields, the tempest's ring), a cloud wall
 * closing in on the eye, rain over its arena from stage 2. Nothing in the world reacts to it (no fire, no charged
 * creepers, no rods powered, no copper cleaned); the damage comes from the zones, and where a drawn shape moves (the
 * eye's wall) its hit reads the shape's own function ({@code Fx2Hits.funnelRadius}). A natural bolt that one of its
 * rods draws is made visual and lifted {@link #BOLT_LIFT} above the rod ({@link RodGuard}). Its stage changes start a thunderstorm when the
 * world has a weather cycle, and the weather before it comes back when the fight ends. A hidden target: the titan rides
 * the lightning to it (it teleports, a bolt where it left and where it lands).
 *
 * <p>Its animations (tools/art/titans/storm_titan_anims.py) are the full 2.0 set, a posture per stage. Its vortex rings
 * and shoulder shards spin in the renderer ({@link #spinningBones()}), keyed by no clip, so "main" blends 5 ticks. The
 * intro (a bolt strikes the knot of storm it sleeps in, it bursts out of it, claps the thunder), the stage changes (the
 * rods rise on the clip's call) and the death (lightning arcs out of it, a last bolt, its vortex blows apart) are timed
 * to their clips ({@link #sceneTickOf}).
 */
public class StormTitan extends TitanBoss {
    // ---- lightning_call ----
    public static final double LIGHTNING_RADIUS = 1.6;
    public static final float LIGHTNING_DAMAGE = 15;
    private static final int CALL_WINDUP = 25;
    /** Ticks before lightning_call's impact the ground under its circles starts to crackle (an arc across each). */
    public static final int CALL_CRACKLE = 8;
    // ---- wind_gust ----
    public static final double GUST_HALF_ANGLE = 35, GUST_REACH = 13;
    /** The gust's throw (blocks a tick along it, and up), the 1.x values, shortened only over the void ({@link SafePush}). */
    public static final double GUST_PUSH = 2.6, GUST_LIFT = 0.7;
    public static final float GUST_DAMAGE = 6;
    // ---- thunder_clap ----
    public static final double CLAP_RADIUS = 6;
    public static final float CLAP_DAMAGE = 14;
    // ---- thunder_spear ----
    public static final double SPEAR_RADIUS = 3;
    /** Ticks the spear flies from the hand to the ground it bursts on (fixed: farther targets, a faster spear). */
    public static final int SPEAR_FLIGHT = 8;
    public static final float SPEAR_DAMAGE = 12;
    private static final int SPEAR_WINDUP = 14;
    // ---- storm_dash ----
    /** The dash: to the target and {@link #DASH_OVERSHOOT} past it, at most {@link #DASH_MAX}; shorter before a wall or a drop. */
    public static final double DASH_MAX = 18, DASH_OVERSHOOT = 2, DASH_HALF_WIDTH = 1.5, DASH_REACH = 1.5;
    public static final int DASH_TICKS = 6;
    public static final float DASH_DAMAGE = 13;
    private static final int DASH_WINDUP = 11;
    // ---- chain_lightning ----
    /** Links of the chain at most (the first included), and how far the bolt leaps from one to the next. */
    public static final int CHAIN_LINKS = 4;
    public static final double CHAIN_RANGE = 8, CHAIN_ZONE = 1.5;
    /**
     * Ticks between two links: the next link's circle shows meanwhile, long enough to step out of it (1.5 blocks: a
     * moment to react, then a few ticks of walking).
     */
    public static final int CHAIN_HOP = 15;
    public static final float CHAIN_DAMAGE = 10;
    /** Ticks the chain's arc from one link to the next crackles (it stands until the next link is nearly due). */
    public static final int CHAIN_ARC = 18;
    /** The chain's arc: its glow's and its core's width (thicker than a plain arc: it must read by day). */
    public static final double CHAIN_GLOW = 0.75, CHAIN_CORE = 0.13;
    // ---- static_field ----
    public static final int STATIC_FIELDS = 4, STATIC_TICKS = 200, STATIC_EVERY = 20;
    public static final double STATIC_RADIUS = 2.5;
    public static final float STATIC_DAMAGE = 3;
    // ---- tempest (ultimate) ----
    public static final double TEMPEST_START = 3, TEMPEST_SPEED = 0.25, TEMPEST_BAND = 0.8, TEMPEST_GAP = 0.45, TEMPEST_DRIFT = 0.035;
    public static final int TEMPEST_TICKS = 70;
    public static final float TEMPEST_DAMAGE = 11;
    // ---- eye_of_storm ----
    /** The calm eye round the titan, and the storm whose wall closes in on it from {@link #STORM_RADIUS}. */
    public static final double EYE_RADIUS = 4, STORM_RADIUS = 16, WALL_SPEED = 0.25, WALL_BAND = 0.8;
    /** Ticks the wall takes to close from the storm's edge to the eye. */
    public static final int EYE_TICKS = (int) Math.round((STORM_RADIUS - EYE_RADIUS) / WALL_SPEED);
    /**
     * How hard the storm draws everyone in it toward the eye each tick on land (blocks per tick), given to each victim
     * through {@link SafePush#walkablePull} (trap 10). On land it is itself (under the cap of 0.0733): it settles at
     * pull x f/(1 - f) (f 0.546 on land), 0.084, below a walking player's own 0.098 a tick (walking out holds against it,
     * sprinting at 0.127 gets away), and a player walking in reaches the eye ahead of the wall from about 12 blocks (plus
     * what it walks in the windup). On ice, in water and in the air walkablePull cuts it so it settles at 0.9 of the
     * victim's own push there. From vanilla's movement code: test players have no physics, so confirm by hand in a real
     * client.
     */
    public static final double EYE_PULL = 0.07;
    /** How far inside the eye's rim the pull carries a player before it stops (blocks). */
    public static final double EYE_PULL_INSIDE = 1;
    public static final float WALL_DAMAGE = 11;
    // ---- sky_bolt (anti-air) ----
    public static final double SKY_BOLT_RANGE = 40;
    public static final float SKY_BOLT_DAMAGE = 12;
    // ---- the sky's strikes (stage 2 on) ----
    public static final int SKY_STRIKE_EVERY = 50, SKY_STRIKE_WARN = 20;
    /**
     * Ticks a sky strike falls apart from the rods' strike at the least: a player's damage cooldown swallows a hit as
     * strong as the last within 10 ticks of it, so a sky strike and a rod strike (9 each) closer than this on one player
     * would cost it only one ({@link #skyStrikeWarn}).
     */
    public static final int STRIKE_GAP = 11;
    public static final double SKY_STRIKE_RADIUS = 1.3;
    public static final float SKY_STRIKE_DAMAGE = 9;
    // ---- the lightning rods (arena) ----
    /** Arena-edit tag of the lightning rods. */
    public static final String RODS = "storm_rods";
    public static final int ROD_COUNT = 6;
    /** How far from the titan the rods grow (blocks), and the least room between two of them. */
    public static final double ROD_RING = 7, ROD_SPACING = 3;
    /** Ticks between the rods' strikes, and how long each strike's warning circle shows before it. */
    public static final int ROD_EVERY = 120, ROD_WARN = 20;
    /**
     * Ticks a rod warning may come late, or be old at its strike, and still count: a warning that would come later (the
     * first passive tick after a reload inside the warning time) skips the cycle, one older at the strike (shown before a
     * time the cycle did not run) strikes nothing.
     */
    public static final int ROD_WARN_LATE = 2;
    public static final double ROD_REACH = 3;
    public static final float ROD_DAMAGE = 9;
    /** Strikes of a storm point (a rod's stand-in without arena edits) before it fades. */
    public static final int ROD_FALLBACK_STRIKES = 5;
    private static final BlockState ROD = Blocks.LIGHTNING_ROD.defaultBlockState();
    // ---- the thunderstorm of its stage changes ----
    /** Ticks the thunderstorm of a stage change lasts (the 1.x value), with the weather cycle on. */
    public static final int STORM_TICKS = 6000;
    /**
     * How far above a rod (blocks) a natural bolt is put that would strike one of its rods ({@link RodGuard}): it then
     * strikes the air over it, which nothing reacts to (a struck lightning rod powers its neighbours), and looks the same.
     * Its own (drawn) bolts come down on the rods' tips this far up too.
     */
    public static final double BOLT_LIFT = 0.01;

    public StormTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override public Element element() { return Element.STORM; }
    @Override public double baseMaxHealth() { return 500; }
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.ELECTRIC_SPARK; }
    /**
     * "main" blends 5 ticks, as for the titans with legs: its vortex rings and shoulder shards spin on their own
     * ({@link #spinningBones()}), so no clip keys them and no blend can turn them back the long way (1.x keyed them in
     * whole turns per clip, which is why it had none). With the blend the stages have postures of their own.
     */
    @Override protected int animTransition() { return 5; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Titans.STORM_WISP.get(); }

    /** The vortex rings (each the other way round, faster toward the tip) and the charged shards on its shoulders. */
    private static final List<SpinningBone> SPINNING = List.of(new SpinningBone("vortex_ring1", 7), new SpinningBone("vortex_ring2", -12),
            new SpinningBone("vortex_ring3", 17), new SpinningBone("vortex_ring4", -24), new SpinningBone("shard_right", 2.5f),
            new SpinningBone("shard_left", -2.5f));

    @Override
    public List<SpinningBone> spinningBones() {
        return SPINNING;
    }

    /** The storm spins up with the stages and as it moves, sputters while it is exhausted, and races as it dies. */
    @Override
    public float spinSpeed(boolean moving) {
        if (scene() == BossScene.DEATH) return 1.8f;
        if (isStaggered()) return 0.45f;
        return (1 + 0.35f * Mth.clamp(phase(), 0, 2)) * (moving ? 1.3f : 1f);
    }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart (or onImpact) ----
    /** Where the running attack was aimed from and toward (flat), and the zone (or zones) it showed. */
    private Vec3 aimFrom, aimDir;
    private Telegraph aimZone;
    private List<Telegraph> aimZones = List.of();
    /** How far the running dash goes. */
    private double dashLength;
    /** The running tempest's gaps (the angle of one; the other is opposite). */
    private double tempestAngle;
    /** Who the running tempest or eye_of_storm has hit (each once). */
    private Set<UUID> ringHits = new HashSet<>();
    /** The static fields standing. */
    private final List<Hazard> staticFields = new ArrayList<>();

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // From stage 2: the dash to close in, the clap where it ends, the chain from there.
        combos.add(BossCombo.of("storm_surge", "storm_dash", "thunder_clap", "chain_lightning").phase(1).weight(10).cooldown(360).range(6, 20));
    }

    private void registerStageOne() {
        // Bolts on warning circles: one under every player near, more round its target (more each stage).
        attacks.add(BossAttack.of("lightning_call").range(0, 30).cooldown(90).weight(13)
                .windup(CALL_WINDUP).active(3).recovery(12)
                .onStart((b, t, i) -> {
                    List<Telegraph> zones = new ArrayList<>();
                    for (Vec3 s : lightningSpots(t)) {
                        Telegraph z = Telegraph.circle(s, LIGHTNING_RADIUS);
                        zones.add(z);
                        telegraph(z);
                    }
                    aimZones = zones;
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.8f);
                })
                .onTick((b, t, i) -> {
                    // The ground under each circle charges before the bolts fall: an arc crackles across it.
                    if (i == b.currentAttack().impactTick() - CALL_CRACKLE) for (Telegraph z : aimZones) groundCrackle(z, LIGHTNING_RADIUS, CALL_CRACKLE + 1);
                })
                .onImpact((b, t, i) -> {
                    Set<UUID> hit = new HashSet<>();
                    for (Telegraph z : aimZones) {
                        lightningAt(z.origin());
                        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, z.origin().x, z.origin().y + 0.4, z.origin().z, 6, 0.6, 0.3, 0.6, 0.3);
                        for (LivingEntity e : enemiesIn(z)) {
                            if (!hit.contains(e.getUUID()) && strikeHazard(e, LIGHTNING_DAMAGE)) hit.add(e.getUUID());
                        }
                    }
                }));

        // A cone of wind before it: hits and throws (never off the ground into the void).
        attacks.add(BossAttack.of("wind_gust").range(0, 12).cooldown(70).weight(11)
                .windup(14).active(4).recovery(12)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(floor(aimFrom), aimDir, GUST_HALF_ANGLE, GUST_REACH);
                    telegraph(aimZone);
                    playSound(SoundEvents.BREEZE_INHALE, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimFrom.add(aimDir));
                })
                .onImpact((b, t, i) -> gust()));

        // A thunderclap round it: hits, throws back, dizzies.
        attacks.add(BossAttack.of("thunder_clap").range(0, 6).cooldown(80).weight(12)
                .windup(16).active(3).recovery(11)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimZone = Telegraph.circle(floor(aimFrom), CLAP_RADIUS);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> clap()));

        // A spear of lightning thrown at the target's ground: it bursts in a circle where it lands.
        attacks.add(BossAttack.of("thunder_spear").range(4, 24).cooldown(100).weight(10)
                .windup(SPEAR_WINDUP).active(SPEAR_FLIGHT + 2).recovery(12)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    Vec3 g = groundAtFeet(t.getX(), t.getZ(), t.getY());
                    aimZone = Telegraph.circle(g != null ? g : t.position(), SPEAR_RADIUS);
                    // Full when the spear lands: SPEAR_FLIGHT after the impact (a zone made in onStart fills in windup + 1).
                    telegraph(aimZone, stageColor(), SPEAR_WINDUP + 1 + SPEAR_FLIGHT);
                    playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 2f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimZone.origin());
                })
                .onImpact((b, t, i) -> throwSpear())
                .onEnd((b, t, i) -> endAttackFx()));

        // Anti-air: lightning strikes a flying or perched target directly and grounds it.
        attacks.add(BossAttack.of("sky_bolt").antiAir().range(0, SKY_BOLT_RANGE).cooldown(100).weight(10)
                .windup(CALL_WINDUP).active(3).recovery(12)
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    playSound(SoundEvents.BEACON_ACTIVATE, 2.5f, 1.4f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.sky_bolt").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> skyBolt(t)));
    }

    private void registerStageTwo() {
        // Gap closer: a dash along a line through the target, sweeping up whatever stands on it.
        attacks.add(BossAttack.of("storm_dash").gapCloser().phase(1).range(6, 24).cooldown(90).weight(10)
                .windup(DASH_WINDUP).active(DASH_TICKS + 1).recovery(14)
                .when((b, t) -> isEnemy(t)) // never dashes at a target it could not hurt (creative)
                .onStart((b, t, i) -> {
                    hint("storm_dash");
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    dashLength = dashSlide(t);
                    Vec3 from = floor(aimFrom);
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(dashLength + DASH_REACH)), DASH_HALF_WIDTH);
                    telegraph(aimZone);
                    playSound(SoundEvents.TRIDENT_RIPTIDE_2.value(), 2f, 0.7f);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aimDir)))
                .onImpact((b, t, i) -> dash()));

        // A bolt that leaps from its target on to the next player (or a Storm Wisp) within reach, up to four links.
        attacks.add(BossAttack.of("chain_lightning").phase(1).range(0, 16).cooldown(160).weight(9)
                .windup(16).active((CHAIN_LINKS - 1) * CHAIN_HOP + 2).recovery(12)
                .onStart((b, t, i) -> {
                    hint("chain_lightning");
                    Vec3 g = groundAtFeet(t.getX(), t.getZ(), t.getY());
                    aimZone = Telegraph.circle(g != null ? g : t.position(), CHAIN_ZONE);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> chainLightning(t)));

        // Charged circles under the players (and round the target) that pulse for 10 s. It persists (trap 13): its
        // impact makes the fields from the spots onStart chose and never reads the target.
        attacks.add(BossAttack.of("static_field").phase(1).range(0, 20).cooldown(240).weight(9)
                .windup(CALL_WINDUP).active(3).recovery(14).persists()
                .onStart((b, t, i) -> {
                    hint("static_field");
                    List<Telegraph> zones = new ArrayList<>();
                    for (Vec3 s : staticSpots(t)) {
                        Telegraph z = Telegraph.circle(s, STATIC_RADIUS);
                        zones.add(z);
                        telegraph(z);
                    }
                    aimZones = zones;
                    playSound(SoundEvents.BEACON_AMBIENT, 2.5f, 1.6f);
                })
                .onImpact((b, t, i) -> {
                    for (Telegraph z : aimZones) staticField(z);
                    playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 1.4f);
                }));
    }

    private void registerStageThree() {
        // Ultimate: a ring of lightning spreads outward. Two gaps drift around it; stand in one. It persists (trap 13:
        // its ring hits through its zone, from the centre onStart kept, and never reads the target), and waits for the
        // static fields to go (trap 7: a field in a gap would take its safety away).
        attacks.add(BossAttack.of("tempest").ultimate().phase(2).range(0, 20).cooldown(360).weight(9)
                .windup(12).active(TEMPEST_TICKS).recovery(14).persists()
                .when((b, t) -> !staticFieldStands())
                .onStart((b, t, i) -> {
                    hint("tempest");
                    aimFrom = position();
                    tempestAngle = random.nextDouble() * Math.PI * 2;
                    double reach = TEMPEST_START + (TEMPEST_TICKS - 1) * TEMPEST_SPEED + TEMPEST_BAND;
                    aimZone = Telegraph.ring(floor(aimFrom), TEMPEST_START - TEMPEST_BAND, reach);
                    telegraph(aimZone);
                    playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 0.6f);
                })
                .onImpact((b, t, i) -> {
                    ringHits = new HashSet<>();
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    // The storm breaks over the ring: a downpour over all of it while it spreads.
                    attackFx.add(fx(Fx2.rain(floor(aimFrom), TEMPEST_RAIN_RADIUS, 18, TEMPEST_TICKS + 6).wind(3, 0, 1.5).density(2)
                            .material(Fx2.Material.CLOUD)));
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        // the charge gathering round it: arcs crackling round the ring's start
                        if (i % 4 == 0) tempestRing(TEMPEST_START, 5, false);
                        return;
                    }
                    if (b.currentWindow() == BossAttack.Window.ACTIVE) tempestTick(i - b.currentAttack().impactTick());
                })
                .onEnd((b, t, i) -> stopAttackFx()));

        // A wall of lightning closes in on the calm eye round the titan; the storm draws everyone toward the eye. It
        // persists (trap 13: its wall and pull work through its zones round the centre onStart kept).
        attacks.add(BossAttack.of("eye_of_storm").phase(2).range(0, STORM_RADIUS).cooldown(260).weight(9)
                .windup(15).active(EYE_TICKS + 2).recovery(14).persists()
                .when((b, t) -> !staticFieldStands()) // a static field in the eye would take away its calm
                .onStart((b, t, i) -> {
                    hint("eye_of_storm");
                    aimFrom = position();
                    aimZone = Telegraph.ring(floor(aimFrom), EYE_RADIUS, STORM_RADIUS + WALL_BAND);
                    telegraph(aimZone);
                    // The storm gathers at its edge: its cloud wall spreads out to it and stands, turning, until it closes.
                    eyeWall = null;
                    eyeGather = fx(Fx2.funnel(aimZone.origin(), STORM_RADIUS * WALL_FLARE, WALL_HEIGHT, EYE_GATHER_LIFE)
                            .inner(STORM_RADIUS).material(Fx2.Material.CLOUD).with(Fx2.COUNTER_CLOCKWISE));
                    attackFx.add(eyeGather);
                    playSound(SoundEvents.ELYTRA_FLYING, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> {
                    ringHits = new HashSet<>();
                    // The wall closes in: the same funnel, now closing at the wall's speed (its hits read its radius).
                    Fx2.Spec wall = eyeWallSpec(aimZone.origin());
                    Fx2.Handle drawn = fx(wall);
                    attackFx.add(drawn);
                    eyeWall = drawn.spec() != null ? drawn.spec() : wall; // the hit reads the wall as it was sent
                    if (eyeGather != null) eyeGather.stop();
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    if (k < EYE_TICKS) eyeTick(k);
                })
                .onEnd((b, t, i) -> stopAttackFx()));
    }

    // ------------------------------------------------------------------ lightning

    /**
     * A bolt of lightning seen striking {@code at}: a real branching bolt (Fx 2.0, {@link #bolt}) from the storm above,
     * white-blue, with the sky flash and its thunder. It is drawn only: no entity, so nothing in the world reacts to it
     * (no fire, no creature charged or turned, no lightning rod powered, no copper cleaned: the vanilla visual bolt did
     * the last two). Its hits come from the zones.
     *
     * @return the bolt (a GameTest hook), or {@link Fx2.Handle#NONE} on the client
     */
    public Fx2.Handle lightningAt(Vec3 at) {
        if (!(level() instanceof ServerLevel)) return Fx2.Handle.NONE;
        return bolt(at, true);
    }

    // ------------------------------------------------------------------ its lightning, drawn (Fx 2.0)

    /** Its lightning's colour (white-blue, spec §2). */
    public static final int BOLT_COLOR = 0x9FC4FF;
    /** Its storm's cloud (the eye wall, the knot of the intro): the cloud material ({@code Fx2.Material.CLOUD}). */
    private static final Fx2.Material CLOUD = Fx2.Material.CLOUD;
    /** Ticks a bolt flickers. */
    public static final int BOLT_TICKS = 8;
    /** How high above its strike a bolt comes down from (the cloud base), and how far off straight up at most. */
    public static final double BOLT_SKY = 26, BOLT_SLANT = 4;

    /**
     * A branching bolt from the storm {@link #BOLT_SKY} above {@code strike} (a little off straight up) down to it,
     * flickering {@link #BOLT_TICKS} ticks; {@code flash}: it lights the sky near its strike (the renderer asks vanilla's
     * flash only for a strong strike, at most once per 36 ticks, and players can turn flashes off). With its thunder.
     */
    private Fx2.Handle bolt(Vec3 strike, boolean flash) {
        double a = random.nextDouble() * Math.PI * 2, d = random.nextDouble() * BOLT_SLANT;
        Fx2.Spec s = Fx2.bolt(strike.add(Math.cos(a) * d, BOLT_SKY, Math.sin(a) * d), strike, BOLT_TICKS).color(BOLT_COLOR);
        Fx2.Handle h = fx(flash ? s.with(Fx2.FLASH) : s);
        level().playSound(null, strike.x, strike.y, strike.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 4f,
                0.8f + random.nextFloat() * 0.2f);
        level().playSound(null, strike.x, strike.y, strike.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER, 2f,
                0.5f + random.nextFloat() * 0.2f);
        return h;
    }

    /** A crackling arc of its lightning from {@code a} to {@code b} for {@code ticks} (it re-forms every 2 ticks). */
    private Fx2.Handle arc(Vec3 a, Vec3 b, int ticks) {
        if (a.distanceToSqr(b) < 1e-4) return Fx2.Handle.NONE;
        return fx(Fx2.arc(a, b, ticks).color(BOLT_COLOR));
    }

    /** A thin arc of charge crackling across a circle on the ground ({@code zone}), just over it: the ground charges. */
    private Fx2.Handle groundCrackle(Telegraph zone, double radius, int ticks) {
        Vec3 c = zone.origin().add(0, 0.15, 0);
        double a = random.nextDouble() * Math.PI * 2, b = a + Math.PI + (random.nextDouble() - 0.5) * 1.2, r = radius * 0.85;
        return arc(c.add(Math.cos(a) * r, 0, Math.sin(a) * r), c.add(Math.cos(b) * r, 0.1, Math.sin(b) * r), ticks);
    }

    /**
     * A shock ring of its light spreading over the ground round {@code c} to {@code radius} (a light pool with a hollow
     * middle, white-blue): where a clap, a burst or a stage change hits. With {@code arcs} arcs of lightning thrown out
     * from {@code from} to points on the ring.
     */
    private void shockRing(Vec3 c, double radius, int ticks, Vec3 from, int arcs) {
        fx(Fx2.pool(c, radius, ticks).inner(Math.max(0, radius - 1.4)).height(0.05).material(Fx2.Material.LIGHT).color(BOLT_COLOR));
        double a0 = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < arcs; k++) {
            double a = a0 + Math.PI * 2 * k / arcs + (random.nextDouble() - 0.5) * 0.5, r = radius * (0.7 + 0.3 * random.nextDouble());
            Vec3 g = ground(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, c.y);
            arc(from, g.add(0, 0.1, 0), 6);
        }
    }

    /** The block a bolt at {@code p} strikes (vanilla's strike position: the block just under it). */
    static BlockPos strikeBlock(Vec3 p) {
        return BlockPos.containing(p.x, p.y - 1.0E-6, p.z);
    }

    /** The ground (top of the block one can stand on) under a point, looked for from {@code fromY}; null where there is none. */
    private Vec3 groundAt(double x, double z, double fromY) {
        double y = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), fromY, 16);
        return Double.isNaN(y) ? null : new Vec3(x, y, z);
    }

    // ------------------------------------------------------------------ attack parts

    /** lightning_call's spots: under every player within 30 blocks, and 3 + 2 per stage round its target (on ground only). */
    private List<Vec3> lightningSpots(LivingEntity t) {
        List<Vec3> spots = new ArrayList<>();
        for (Player p : playersNear(30)) {
            Vec3 g = groundAtFeet(p.getX(), p.getZ(), p.getY());
            if (g != null) spots.add(g);
        }
        int extra = 3 + phase() * 2;
        Vec3 c = t.position();
        for (int made = 0, tries = 0; made < extra && tries < extra * 4; tries++) {
            Vec3 g = groundAt(c.x + random.nextGaussian() * 5, c.z + random.nextGaussian() * 5, c.y);
            if (g == null) continue;
            spots.add(g);
            made++;
        }
        return spots;
    }

    /** The gust: everyone in its cone is hit and thrown along it (a shorter throw where the full one would land over the void). */
    private void gust() {
        Vec3 dir = aimDir;
        Vec3 origin = front(1, 0.6);
        windStreaks(dir);
        Fx.cone(sl(), ParticleTypes.GUST, origin, dir, GUST_REACH - 3, 3, 3);
        for (LivingEntity e : enemiesIn(aimZone)) {
            hitTarget(e, GUST_DAMAGE);
            throwSafely(e, new Vec3(dir.x * GUST_PUSH, GUST_LIFT, dir.z * GUST_PUSH));
        }
        playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 2f, 0.6f);
    }

    /** Wind streaks of the gust: thin, pale jets fanning out along the cone it showed, from its hands to its end. */
    public static final int GUST_STREAKS = 7, GUST_STREAK_TICKS = 10;
    /** The wind's streaks: a faint grey-blue light (additive, so a dim colour reads as pale air, not as water). */
    public static final int WIND_COLOR = 0x7C8A9C;

    /**
     * The gust's wind, drawn: {@link #GUST_STREAKS} thin pale streaks (a faint light, widening as they go) fanning
     * over the cone it showed, at a few heights, each shooting out from before its hands to the cone's end.
     */
    private void windStreaks(Vec3 dir) {
        Vec3 g = floor(aimFrom);
        for (int k = 0; k < GUST_STREAKS; k++) {
            double share = GUST_STREAKS == 1 ? 0 : 2.0 * k / (GUST_STREAKS - 1) - 1;
            double a = Math.toRadians(share * (GUST_HALF_ANGLE - 6) + (random.nextDouble() - 0.5) * 6);
            Vec3 d = new Vec3(dir.x * Math.cos(a) - dir.z * Math.sin(a), 0, dir.z * Math.cos(a) + dir.x * Math.sin(a));
            double y0 = 1.2 + random.nextDouble() * 2.2, y1 = 0.4 + random.nextDouble() * 1.6;
            Vec3 from = g.add(d.scale(1.6)).add(0, y0, 0), to = g.add(d.scale(GUST_REACH - 0.8 - random.nextDouble())).add(0, y1, 0);
            fx(Fx2.tube(from, to, 0.05, GUST_STREAK_TICKS).inner(0.24).height(0.3 + random.nextDouble() * 0.5)
                    .material(Fx2.Material.LIGHT).color(WIND_COLOR).with(Fx2.NO_BAND));
        }
    }

    /** Sets a throw on {@code e}, made safe ({@link SafePush#of}: never off the ground into the void). */
    private static void throwSafely(LivingEntity e, Vec3 push) {
        e.setDeltaMovement(SafePush.of(e, push));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** The clap: everyone in its circle is hit, thrown back and dizzied. */
    private void clap() {
        Vec3 c = aimFrom;
        for (LivingEntity e : enemiesIn(aimZone)) {
            hitTarget(e, CLAP_DAMAGE);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            throwSafely(e, new Vec3(away.x * 1.6, 0.56, away.z * 1.6));
            e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0), this);
        }
        Vec3 g = aimZone.origin();
        // The clap's shock: a ring of light racing out over its circle, lightning thrown from its hands to the ground
        // round it, and the ground's dust and chips flung up.
        shockRing(g, CLAP_RADIUS, CLAP_FX_TICKS, modelPoint(CLAP_HANDS), 6);
        fx(Fx2.debris(g.add(0, 0.2, 0), g, CLAP_RADIUS - 0.5, Fx2.Piece.ROCK, 30).count(16).height(1.4).inner(0.18));
        Fx.ring(sl(), ParticleTypes.ELECTRIC_SPARK, g.add(0, 0.3, 0), CLAP_RADIUS - 0.5, 16, 0);
        playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2f, 1.2f);
    }

    /** Ticks the clap's shock ring shows; where its hands meet as they clap (model pixels, before its chest). */
    public static final int CLAP_FX_TICKS = 12;
    public static final Vec3 CLAP_HANDS = new Vec3(0, 46, -26);

    /** The spear leaves its hand for the zone's middle and bursts there {@link #SPEAR_FLIGHT} ticks later. */
    private void throwSpear() {
        Telegraph zone = aimZone;
        Vec3 hand = modelPoint(SPEAR_HAND); // where the clip's right hand lets it go
        Vec3 to = zone.origin().add(0, 0.4, 0);
        // The spear, drawn: a lance of its lightning shooting from its hand to the ground it bursts on (its head lands on
        // the burst: a beam reaches its end in a sixth of its life, at most 6 ticks), gone as it bursts.
        int lead = SPEAR_FLIGHT - SPEAR_REACH;
        Fx2.Spec lance = Fx2.beam(hand, to, 0.32, SPEAR_REACH * 6).color(BOLT_COLOR).with(Fx2.PULSE);
        Fx2.Handle[] drawn = {Fx2.Handle.NONE};
        later(lead, () -> {
            drawn[0] = fx(lance);
            attackFx.add(drawn[0]); // an attack cut before the burst stops it (onEnd)
        });
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.6f);
        later(SPEAR_FLIGHT, () -> spearBurst(zone));
        laterUnlessDead(SPEAR_FLIGHT, () -> drawn[0].stop()); // gone as it bursts
    }

    /** Ticks the spear's lance takes to reach the ground (it shoots out over the last of the spear's flight). */
    public static final int SPEAR_REACH = 6;

    /** The spear bursts: a bolt where it landed, and everyone in its circle is hit and knocked out of it. */
    private void spearBurst(Telegraph zone) {
        Vec3 c = zone.origin();
        lightningAt(c);
        for (LivingEntity e : enemiesIn(zone)) {
            hitTarget(e, SPEAR_DAMAGE);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.ZERO : away.normalize();
            throwSafely(e, new Vec3(away.x * 0.7, 0.35, away.z * 0.7));
        }
        shockRing(c, SPEAR_RADIUS, 10, c.add(0, 0.6, 0), 4);
        Fx.ring(sl(), ParticleTypes.ELECTRIC_SPARK, c.add(0, 0.3, 0), SPEAR_RADIUS - 0.3, 12, 0);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.6f);
    }

    /** A target the sky bolt answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /**
     * Whether the sky bolt's target is still in the air at the impact: gliding, flying, or more than
     * {@link BossAi#FLY_HEIGHT} above the ground (not while it levitates), as the flying rule sees it. Not the rule's
     * time aloft ({@link #airborne}'s third test): the rule starts it afresh as the bolt begins.
     */
    private static boolean stillAirborne(LivingEntity t) {
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying)
                || (!t.hasEffect(MobEffects.LEVITATION) && BossAi.heightAboveGround(t) > BossAi.FLY_HEIGHT);
    }

    /**
     * The sky bolt: lightning strikes the target itself, if it is still in reach and sight, and pulls it down (grounded).
     * Only the target: nothing on the ground under it is hit. A target that obeyed the warning and came down (it is no
     * longer in the air) is not hit, but grounded all the same, so it cannot take off again at once. Lightning from the
     * sky: a hazard (strikeHazard), as the sky's other strikes, so a shield does not stop it and it knocks nobody back;
     * the pull down is the grounding's own.
     */
    private void skyBolt(LivingEntity t) {
        if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > SKY_BOLT_RANGE || !hasLineOfSight(t)) return;
        Vec3 body = t.position().add(0, t.getBbHeight() * 0.5, 0);
        lightningAt(body);
        // It is earthed: an arc runs on from the flier down to the ground under it (where the grounding pulls it).
        Vec3 g = groundAtFeet(t.getX(), t.getZ(), t.getY());
        if (g != null && body.y - g.y > 1) arc(body, g.add(0, 0.1, 0), SKY_BOLT_EARTH);
        if (stillAirborne(t)) strikeHazard(t, SKY_BOLT_DAMAGE);
        BossAi.groundTarget(this, t);
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, body.x, body.y, body.z, 10, 0.4, 0.6, 0.4, 0.3);
    }

    /** Ticks the sky bolt's arc from the flier down to the ground crackles. */
    public static final int SKY_BOLT_EARTH = 10;

    /**
     * How far the dash goes along {@link #aimDir}: to the target and {@link #DASH_OVERSHOOT} past it, at most
     * {@link #DASH_MAX}, and only as far as the titan fits (no wall, no step higher than it climbs, no drop of more than
     * two blocks, ground under it) and stays within {@link CelestialBoss#HOME_LEASH} (less a margin) of home.
     */
    private double dashSlide(LivingEntity t) {
        double want = Math.min(horizontalDistance(t) + DASH_OVERSHOOT, DASH_MAX);
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4, len = 0;
        for (double d = 0.5; d <= want + 1e-6; d += 0.5) {
            Vec3 p = aimFrom.add(aimDir.scale(d));
            if (Math.hypot(p.x - home.x, p.z - home.z) > max) break;
            double gy = ZoneGround.groundY(level(), Mth.floor(p.x), Mth.floor(p.z), getY(), 6);
            if (Double.isNaN(gy) || gy < getY() - 2.01 || gy > getY() + 1.61) break;
            AABB box = getBoundingBox().move(p.x - getX(), gy - getY() + 0.01, p.z - getZ());
            if (!level().noCollision(this, box)) break;
            len = d;
        }
        return len;
    }

    /**
     * The dash: the titan moves the same step every tick of ACTIVE, and whatever it has swept over so far, inside the
     * zone it showed, is hit once and flung aside. A hit counts once it lands: each step tries the whole way swept, so a
     * hit a victim's damage cooldown swallowed lands on a later step if the cooldown ends in time. The steps after the
     * first come through later(): a cut dash stops where it is.
     */
    private void dash() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir;
        Telegraph zone = aimZone;
        Vec3 from = zone.origin();
        double step = dashLength / DASH_TICKS;
        playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2f, 0.7f);
        for (int k = 0; k < DASH_TICKS; k++) {
            Runnable r = () -> dashStep(dir, step, zone, from, hit);
            if (k == 0) r.run();
            else later(k, r);
        }
    }

    private void dashStep(Vec3 dir, double step, Telegraph zone, Vec3 from, Set<UUID> hit) {
        Vec3 was = position();
        if (step > 0) move(MoverType.SELF, new Vec3(dir.x * step, 0, dir.z * step));
        Vec3 now = position();
        // Its lightning crackles on along the way it tore down (each step an arc from where it was), and down to the ground.
        arc(was.add(0, 1.4, 0), now.add(0, 1.4, 0).add(dir.scale(0.6)), DASH_TRAIL);
        arc(now.add(0, 1.6, 0), floor(now).add(-dir.z * 0.9, 0.1, dir.x * 0.9), DASH_TRAIL - 2);
        Vec3 b = floor(now).add(dir.scale(DASH_REACH));
        Telegraph swept = Telegraph.line(from, new Vec3(b.x, from.y, b.z), DASH_HALF_WIDTH);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        for (LivingEntity e : enemiesIn(swept)) {
            if (!zone.contains(e.position()) || hit.contains(e.getUUID()) || !strike(e, DASH_DAMAGE)) continue;
            hit.add(e.getUUID());
            double s = e.position().subtract(now).dot(side) >= 0 ? 1 : -1;
            throwSafely(e, new Vec3(side.x * s * 1.0 + dir.x * 0.5, 0.45, side.z * s * 1.0 + dir.z * 0.5));
        }
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, now.x, now.y + 2, now.z, 4, 0.8, 1.2, 0.8, 0.2);
    }

    /** Ticks each arc of the dash's trail crackles. */
    public static final int DASH_TRAIL = 10;

    /**
     * The chain: a bolt from its hands to the first circle (under its target), then on, every {@link #CHAIN_HOP} ticks,
     * to the next link within {@link #CHAIN_RANGE} blocks of the last: the nearest player or other creature it has not
     * reached yet that stands on the ground, or one of its own Storm Wisps (it carries the chain on and is not hurt).
     * Each player's link shows its circle as the bolt leaves the last one: step out of it. Each creature is hit once.
     * The leaps after the first link go on once it has struck, also if the attack ends meanwhile: the framework ends an
     * attack whose target is lost, and a first link that kills its target must not spare the players beyond it. So they
     * run through {@link #laterUnlessDead} with steady circles (trap 2: a zone made there belongs to no attack run, and a
     * filling one would vanish with whatever attack ends next while its hit still came). None in a scene (a stage change
     * deals no damage): the chain breaks there.
     */
    private void chainLightning(LivingEntity target) {
        Set<UUID> reached = new HashSet<>(), hit = new HashSet<>();
        reached.add(target.getUUID());
        chainLink(0, modelPoint(CHAIN_HAND), aimZone, null, reached, hit); // from the clip's right hand
        playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 1.2f);
    }

    /** Link {@code k} of the chain: the bolt arcs from {@code from} to its circle (a player's) or to {@code relay} (a wisp). */
    private void chainLink(int k, Vec3 from, Telegraph zone, LivingEntity relay, Set<UUID> reached, Set<UUID> hit) {
        if (k > 0 && inScene()) return; // a stage change, the death scene: the chain breaks
        if (relay != null && !relay.isAlive()) return; // the wisp died: the chain breaks
        Vec3 to = relay != null ? relay.position().add(0, relay.getBbHeight() * 0.5, 0) : zone.origin().add(0, 0.15, 0);
        // The bolt leaps as a crackling arc from the last link to this one (it lingers while the next one charges), and
        // lightning strikes where it lands.
        if (from.distanceToSqr(to) > 1e-4) fx(Fx2.arc(from, to, CHAIN_ARC).width(CHAIN_GLOW).inner(CHAIN_CORE).color(BOLT_COLOR));
        bolt(to.subtract(0, relay != null ? relay.getBbHeight() * 0.5 : 0.15, 0), false);
        if (zone != null) {
            for (LivingEntity e : enemiesIn(zone)) {
                reached.add(e.getUUID());
                if (!hit.contains(e.getUUID()) && strike(e, CHAIN_DAMAGE)) hit.add(e.getUUID());
            }
            // where it lands: the ground of the circle flashes and crackles
            fx(Fx2.pool(zone.origin(), CHAIN_ZONE, 10).height(0.05).material(Fx2.Material.LIGHT).color(BOLT_COLOR));
            groundCrackle(zone, CHAIN_ZONE, 8);
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y + 0.3, to.z, 6, 0.4, 0.3, 0.4, 0.3);
        }
        if (k + 1 >= CHAIN_LINKS) return;
        Vec3 at = relay != null ? relay.position() : zone.origin();
        LivingEntity next = nextLink(at, reached);
        if (next == null) return;
        reached.add(next.getUUID());
        if (next instanceof BossMinion) {
            laterUnlessDead(CHAIN_HOP, () -> chainLink(k + 1, to, null, next, reached, hit));
            return;
        }
        Vec3 g = groundAtFeet(next.getX(), next.getZ(), next.getY());
        Telegraph nz = Telegraph.circle(g != null ? g : next.position(), CHAIN_ZONE).steady();
        telegraph(nz, stageColor(), CHAIN_HOP);
        laterUnlessDead(CHAIN_HOP, () -> chainLink(k + 1, to, nz, null, reached, hit));
    }

    /**
     * The chain's next link from {@code at}: the nearest creature within {@link #CHAIN_RANGE} blocks it has not reached:
     * an enemy (no armour stand) standing on the ground (its own circle holds it), or one of the titan's Storm Wisps.
     */
    private LivingEntity nextLink(Vec3 at, Set<UUID> reached) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : enemiesIn(new AABB(at, at).inflate(CHAIN_RANGE))) {
            if (e instanceof ArmorStand || reached.contains(e.getUUID())) continue;
            double d = e.position().distanceTo(at);
            if (d > CHAIN_RANGE || d >= bestD) continue;
            Vec3 g = groundAtFeet(e.getX(), e.getZ(), e.getY());
            if (g == null || !Telegraph.circle(g, CHAIN_ZONE).contains(e.position())) continue; // in the air: no link
            best = e;
            bestD = d;
        }
        for (BossMinion m : minions()) {
            if (reached.contains(m.getUUID())) continue;
            double d = m.position().distanceTo(at);
            if (d <= CHAIN_RANGE && d < bestD) {
                best = m;
                bestD = d;
            }
        }
        return best;
    }

    /**
     * static_field's circles: one under every player within 24 blocks (on ground), the rest round its target, 3 to 10
     * blocks from it, none overlapping another; {@link #STATIC_FIELDS} at most.
     */
    private List<Vec3> staticSpots(LivingEntity t) {
        List<Vec3> spots = new ArrayList<>();
        List<LivingEntity> near = enemiesIn(position(), 24);
        near.sort((a, b) -> Double.compare(a.distanceToSqr(this), b.distanceToSqr(this)));
        for (LivingEntity e : near) {
            if (spots.size() >= STATIC_FIELDS) break;
            if (!(e instanceof Player)) continue;
            Vec3 g = groundAtFeet(e.getX(), e.getZ(), e.getY());
            if (g != null && apart(spots, g)) spots.add(g);
        }
        Vec3 c = t.position();
        for (int tries = 0; spots.size() < STATIC_FIELDS && tries < 32; tries++) {
            double a = random.nextDouble() * Math.PI * 2, r = 3 + random.nextDouble() * 7;
            Vec3 g = groundAt(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, c.y);
            if (g != null && apart(spots, g)) spots.add(g);
        }
        return spots;
    }

    private static boolean apart(List<Vec3> spots, Vec3 g) {
        for (Vec3 s : spots) {
            if (Math.hypot(s.x - g.x, s.z - g.z) < STATIC_RADIUS * 2 + 0.5) return false;
        }
        return true;
    }

    /** One static field: a steady circle that stings everyone in it every {@link #STATIC_EVERY} ticks (it outlives its attack). */
    private void staticField(Telegraph zone) {
        Hazard h = Hazard.start(this, zone, STATIC_TICKS, STATIC_EVERY, e -> strikeHazard(e, STATIC_DAMAGE));
        staticFields.removeIf(Hazard::gone);
        staticFields.add(h);
        Vec3 c = zone.origin();
        // The charged ground, drawn for the field's life: a disc of its light, arcs crackling across it all the time.
        List<Fx2.Handle> drawn = new ArrayList<>();
        drawn.add(fx(Fx2.pool(c, STATIC_RADIUS, STATIC_TICKS).height(0.04).material(Fx2.Material.LIGHT).color(BOLT_COLOR)));
        for (int k = 0; k < STATIC_ARCS; k++) drawn.add(groundCrackle(zone, STATIC_RADIUS, STATIC_TICKS));
        staticFx.keySet().removeIf(Hazard::gone);
        staticFx.put(h, drawn);
        for (int k = STATIC_EVERY; k < STATIC_TICKS; k += STATIC_EVERY) {
            laterUnlessDead(k, () -> {
                if (h.gone()) {
                    for (Fx2.Handle d : drawn) d.stop();
                    return;
                }
                staticPulse(c);
            });
        }
    }

    /** Arcs that crackle across a static field for its whole life. */
    public static final int STATIC_ARCS = 3;
    /** Each static field's drawn effects (its disc and arcs), stopped with it (a stage change takes the fields). */
    private final Map<Hazard, List<Fx2.Handle>> staticFx = new HashMap<>();

    /** A static field's pulse (its sting): zaps leap up off its rim to over its middle, sparks fly. */
    private void staticPulse(Vec3 c) {
        Vec3 top = c.add(0, 1.3, 0);
        double a0 = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < 4; k++) {
            double a = a0 + Math.PI / 2 * k;
            arc(c.add(Math.cos(a) * STATIC_RADIUS * 0.9, 0.1, Math.sin(a) * STATIC_RADIUS * 0.9), top, 4);
        }
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y + 0.2, c.z, 6, STATIC_RADIUS * 0.45, 0.1, STATIC_RADIUS * 0.45, 0.15);
    }

    /** The static fields' drawn effects still running (a GameTest hook). */
    public List<Fx2.Handle> staticFieldFx() {
        List<Fx2.Handle> out = new ArrayList<>();
        for (List<Fx2.Handle> l : staticFx.values()) for (Fx2.Handle d : l) if (d.running()) out.add(d);
        return out;
    }

    /** Whether a static field stands (eye_of_storm waits for it to go). */
    public boolean staticFieldStands() {
        staticFields.removeIf(Hazard::gone);
        return !staticFields.isEmpty();
    }

    /** The static fields standing (a GameTest hook). */
    public List<Hazard> staticFields() {
        staticFields.removeIf(Hazard::gone);
        return List.copyOf(staticFields);
    }

    /** Whether the tempest's ring has a gap at this angle (two gaps, opposite each other, about 50 degrees wide). */
    private boolean inTempestGap(double angle) {
        return inTempestGap(tempestAngle, angle);
    }

    /** Whether the tempest's ring, its gaps at {@code gapAngle} and opposite, has a gap at {@code angle} (the hit's own test). */
    public static boolean inTempestGap(double gapAngle, double angle) {
        for (double gap : new double[]{gapAngle, gapAngle + Math.PI}) {
            if (Math.abs(Math.IEEEremainder(angle - gap, Math.PI * 2)) < TEMPEST_GAP) return true;
        }
        return false;
    }

    /** The longest arc of the tempest's drawn ring (blocks along it). */
    public static final double TEMPEST_ARC_MAX = 5;

    /**
     * The tempest's drawn ring at radius {@code r}, its gaps at {@code gapAngle} and opposite: its two lit stretches, each
     * from one gap's exact edge ({@code gap + TEMPEST_GAP}) to the next one's ({@code gap + PI - TEMPEST_GAP}), split into
     * arcs of at most {@link #TEMPEST_ARC_MAX} blocks along the ring. Each arc as {a0, a1} (radians, a0 < a1, not wrapped):
     * the arcs cover exactly the angles the ring hits ({@link #inTempestGap}).
     */
    public static List<double[]> tempestArcs(double gapAngle, double r) {
        List<double[]> out = new ArrayList<>();
        for (double gap : new double[]{gapAngle, gapAngle + Math.PI}) {
            double a0 = gap + TEMPEST_GAP, a1 = gap + Math.PI - TEMPEST_GAP, len = (a1 - a0) * Math.max(r, 0.1);
            int n = Math.max(1, (int) Math.ceil(len / TEMPEST_ARC_MAX - 1e-9));
            for (int k = 0; k < n; k++) out.add(new double[]{a0 + (a1 - a0) * k / n, a0 + (a1 - a0) * (k + 1) / n});
        }
        return out;
    }

    /** How far the running (or last) dash goes (a GameTest hook). */
    public double dashLength() {
        return dashLength;
    }

    /** The running (or last) tempest's centre, its ring's (a GameTest hook). */
    public Vec3 tempestCentre() {
        return aimFrom;
    }

    /** The tempest's gaps' angle now (a GameTest hook: where a player is safe). */
    public double tempestAngle() {
        return tempestAngle;
    }

    /**
     * One tick of the tempest, {@code k} ticks after its impact: the ring at radius {@link #TEMPEST_START} +
     * {@link #TEMPEST_SPEED} k, its gaps drifting; it hits (once each, as ultimate damage) every enemy inside the zone it
     * showed whose distance is within {@link #TEMPEST_BAND} of the ring and who is not in a gap. A hit the victim's damage
     * cooldown swallowed is tried again while it is still on the ring.
     */
    private void tempestTick(int k) {
        Vec3 c = aimFrom;
        double r = TEMPEST_START + k * TEMPEST_SPEED;
        tempestAngle += TEMPEST_DRIFT;
        // The ring, drawn: arcs of lightning round it at its radius now, none across a gap (they re-form as it spreads).
        if (k % TEMPEST_RING_EVERY == 0) tempestRing(r, TEMPEST_ARC_TICKS, true);
        if (k % 6 == 0) {
            for (int s = 0; s < 3; s++) {
                double a = random.nextDouble() * Math.PI * 2;
                if (inTempestGap(a)) continue;
                Vec3 g = groundAt(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, c.y);
                if (g != null) lightningAt(g);
            }
        }
        for (LivingEntity e : enemiesIn(aimZone)) {
            double d = Math.hypot(e.getX() - c.x, e.getZ() - c.z);
            double a = Math.atan2(e.getZ() - c.z, e.getX() - c.x);
            if (Math.abs(d - r) > TEMPEST_BAND || inTempestGap(a) || ringHits.contains(e.getUUID())) continue;
            if (!strikeHazard(e, TEMPEST_DAMAGE)) continue;
            ringHits.add(e.getUUID());
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this);
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 1, e.getZ(), 8, 0.4, 0.8, 0.4, 0.3);
        }
    }

    /**
     * Ticks between two draws of the tempest's ring of arcs, and how long each set lives (two ticks longer: more of the
     * ring bright at once; drawn at the gaps' angle in the middle of its life, off by at most 1.5 ticks' drift, 3 degrees).
     */
    public static final int TEMPEST_RING_EVERY = 2, TEMPEST_ARC_TICKS = TEMPEST_RING_EVERY + 2;
    /** The tempest's downpour's radius: over the whole ring at its widest. */
    public static final double TEMPEST_RAIN_RADIUS = 22;
    /** The running attack's drawn effects that end with it (the tempest's rain, the eye's walls): stopped in its onEnd. */
    private final List<Fx2.Handle> attackFx = new ArrayList<>();

    private void stopAttackFx() {
        for (Fx2.Handle h : attackFx) h.stop();
        attackFx.clear();
    }

    /**
     * An attack's end (its onEnd): cut short ({@link #attackEndedEarly}), its drawn effects stop with it (what they showed
     * will not come); finished, they run out on their own. Either way the next attack starts with none of them.
     */
    private void endAttackFx() {
        if (attackEndedEarly()) stopAttackFx();
        else attackFx.clear();
    }

    /** The running attack's drawn effects still running (a GameTest hook). */
    public List<Fx2.Handle> attackFx() {
        return attackFx.stream().filter(Fx2.Handle::running).toList();
    }

    /**
     * The tempest's ring drawn at radius {@code r} for {@code ticks}: arcs of lightning round it, a block or so over the
     * ground, from point to point of it (about 5 blocks each), none across a gap ({@code gaps}: the ring's two drifting
     * gaps; the windup's ring has none yet).
     */
    private void tempestRing(double r, int ticks, boolean gaps) {
        Vec3 c = aimFrom;
        List<double[]> arcs;
        if (gaps) {
            // the gaps drift while the arcs stand: drawn where they are in the middle of the arcs' life (off by at most
            // one tick's drift, 2 degrees, at either end of it)
            arcs = tempestArcs(tempestAngle + TEMPEST_DRIFT * (ticks - 1) / 2.0, r);
        } else { // the windup's ring: no gaps yet
            arcs = new ArrayList<>();
            int n = Math.max(3, (int) Math.ceil(2 * Math.PI * r / TEMPEST_ARC_MAX));
            double off = random.nextDouble() * Math.PI * 2;
            for (int k = 0; k < n; k++) arcs.add(new double[]{off + Math.PI * 2 * k / n, off + Math.PI * 2 * (k + 1) / n});
        }
        for (double[] a : arcs) {
            Vec3 p = ground(c.x + Math.cos(a[0]) * r, c.z + Math.sin(a[0]) * r, c.y).add(0, 0.3 + random.nextDouble() * 0.4, 0);
            Vec3 q = ground(c.x + Math.cos(a[1]) * r, c.z + Math.sin(a[1]) * r, c.y).add(0, 0.3 + random.nextDouble() * 0.4, 0);
            arc(p, q, ticks);
        }
    }

    /**
     * Ticks between two steps of the closing wall's zone: each step shows the stretch the wall sweeps meanwhile and lives
     * one tick longer, a moving zone handed over to the next step ({@link Telegraph#moving()}).
     */
    public static final int WALL_ZONE_TICKS = 3;
    /** The zone of the wall's stretch now (eye_of_storm): its hits lie inside it. */
    private Telegraph wallZone;

    /** The radius of the eye's wall {@code k} ticks after its impact (the drawn wall's foot: {@link #eyeWallSpec}). */
    public static double wallRadius(int k) {
        return STORM_RADIUS - k * WALL_SPEED;
    }

    /** The eye's cloud wall: how much wider its top is than its foot, how high it stands. */
    public static final double WALL_FLARE = 1.12, WALL_HEIGHT = 10;
    /** Ticks the gathering wall of the windup lives at most (it is stopped as the wall starts closing). */
    public static final int EYE_GATHER_LIFE = 30;
    /** The running eye's gathering wall and its closing wall (null: none yet). */
    private Fx2.Handle eyeGather;
    private Fx2.Spec eyeWall;

    /**
     * The eye's closing wall round {@code c}: a funnel of storm cloud (the cloud material, turning) whose foot stands on
     * the storm's edge on the impact and closes at the wall's speed to the eye's rim by its end ({@link Fx2#CLOSING}), so
     * its foot is {@link #wallRadius} on every tick: {@code Fx2Hits.funnelRadius(spec, k, 0)}, which the wall's hits read.
     */
    public static Fx2.Spec eyeWallSpec(Vec3 c) {
        return Fx2.funnel(c, STORM_RADIUS * WALL_FLARE, WALL_HEIGHT, EYE_TICKS).inner(STORM_RADIUS).material(CLOUD)
                .with(Fx2.COUNTER_CLOCKWISE).closing(EYE_RADIUS / STORM_RADIUS);
    }

    /** The running (or last) eye's wall as it was sent, the spec its hits read (a GameTest hook). */
    public Fx2.Spec eyeWallHit() {
        return eyeWall;
    }

    /** Where the running eye's drawn wall stands {@code k} ticks after its impact: its foot's radius (its hits' ring). */
    private double drawnWall(int k) {
        return eyeWall != null ? Fx2Hits.funnelRadius(eyeWall, k, 0) : wallRadius(k);
    }

    /**
     * One tick of eye_of_storm, {@code k} ticks after its impact: the wall of lightning at {@link #wallRadius}, closing
     * in, shown as one step of a moving ring zone over the stretch it sweeps in the next {@link #WALL_ZONE_TICKS} ticks
     * (at full strength, re-made where the wall is every {@link #WALL_ZONE_TICKS} ticks with a life one longer, so each
     * step hands over to the next without a gap: the ring is seen closing in; the windup's zone showed the whole storm);
     * it hits (once each) every enemy in the storm within {@link #WALL_BAND} of it and inside the step shown now, outside
     * the eye (a hit swallowed by the damage cooldown is tried again while it is still on the wall). Everyone in the
     * storm outside the eye is drawn toward the eye ({@link #EYE_PULL} through {@link SafePush#walkablePull}: walkable on
     * land, ice, in water and in the air), never toward a drop with no ground a block ahead.
     */
    private void eyeTick(int k) {
        Vec3 c = aimFrom;
        double r = drawnWall(k);
        if (k % WALL_ZONE_TICKS == 0) {
            double inner = Math.max(EYE_RADIUS, drawnWall(k + WALL_ZONE_TICKS - 1) - WALL_BAND);
            wallZone = Telegraph.ring(aimZone.origin(), inner, r + WALL_BAND).moving();
            telegraph(wallZone, stageColor(), WALL_ZONE_TICKS + 1);
        }
        // Lightning crawls up the closing wall: arcs from its foot up into the cloud.
        if (k % 3 == 0) {
            for (int s = 0; s < 3; s++) {
                double a = random.nextDouble() * Math.PI * 2, rr = drawnWall(k + 2);
                Vec3 foot = ground(c.x + Math.cos(a) * rr, c.z + Math.sin(a) * rr, c.y);
                double up = 3 + random.nextDouble() * 4, a2 = a + (random.nextDouble() - 0.5) * 0.25;
                arc(foot.add(0, 0.2, 0), new Vec3(c.x + Math.cos(a2) * rr * 1.04, foot.y + up, c.z + Math.sin(a2) * rr * 1.04), 4);
            }
        }
        if (k % 6 == 0) {
            for (int s = 0; s < 3; s++) {
                double a = random.nextDouble() * Math.PI * 2;
                Vec3 g = groundAt(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, c.y);
                if (g != null) lightningAt(g);
            }
        }
        for (LivingEntity e : enemiesIn(wallZone)) {
            double d = Math.hypot(c.x - e.getX(), c.z - e.getZ());
            if (d <= EYE_RADIUS || Math.abs(d - r) > WALL_BAND || ringHits.contains(e.getUUID()) || !strikeHazard(e, WALL_DAMAGE)) continue;
            ringHits.add(e.getUUID());
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 1, e.getZ(), 8, 0.4, 0.8, 0.4, 0.3);
        }
        // The pull: everyone in the storm, until it is a block inside the eye (where it stops: the eye is calm), so one it
        // carries in never ends on the rim, where the wall's last stretch still reaches.
        for (LivingEntity e : enemiesIn(Telegraph.circle(aimZone.origin(), STORM_RADIUS + WALL_BAND))) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            Vec3 in = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            if (in.length() < EYE_RADIUS - EYE_PULL_INSIDE) continue;
            Vec3 dir = in.normalize();
            if (!SafePush.landsOnGround(level(), e.position(), dir)) continue; // no ground a block ahead: never into the void
            double pull = SafePush.walkablePull(e, EYE_PULL);
            e.push(dir.x * pull, 0, dir.z * pull);
            e.hurtMarked = true;
        }
        if (k % 10 == 0) playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.5f, 1.4f);
    }

    /** Whether one of its storm attacks runs (tempest, eye_of_storm): the sky's and the rods' strikes wait meanwhile. */
    public boolean stormBusy() {
        BossAttack a = currentAttack();
        return a != null && (a.id.equals("tempest") || a.id.equals("eye_of_storm"));
    }

    // ------------------------------------------------------------------ the sky's strikes and the rods

    /**
     * Its rods and storm points (placed in the arena): they strike on their own clock, also while it is staggered. And
     * its storm over the arena from stage 2 ({@link #storm}): started again when it ran out or after a reload.
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        if (!(level() instanceof ServerLevel)) return;
        if (tickCount % 10 == 0) refreshRods();
        tickRods();
        if (tickCount % 20 == 0) storm(false);
    }

    /** Its storm over the arena (stage 2 on): the rain. Not saved (re-made). */
    private Fx2.Handle stormRain;
    /** The storm's rain: radius (within the volumes' size limit), height, and its life before it is made again. */
    public static final double STORM_RAIN_RADIUS = 28, STORM_RAIN_HEIGHT = 24;
    public static final int STORM_FX_TICKS = 6000;

    /**
     * From stage 2 its storm hangs over the arena (always: the weather's thunderstorm needs the weather cycle): rain
     * falling over its home ({@link #STORM_RAIN_RADIUS}, slanted by the wind, heavier in stage 3; from outside its haze,
     * inside the storm's gloom). Started as a stage begins ({@code fresh}: a stage change makes it again), and again
     * whenever it is not running (its life ran out; a reload drops every effect). Death ends it with the boss's other
     * effects. (No cloud ceiling: a sheet as wide as the arena costs over twice the whole effects budget.)
     */
    private void storm(boolean fresh) {
        if (phase() < 1 || isDeadOrDying()) return;
        Vec3 c = Vec3.atBottomCenterOf(home());
        Vec3 g = groundAt(c.x, c.z, c.y + 2);
        Vec3 base = (g != null ? g : c).subtract(0, 2, 0);
        if (fresh || stormRain == null || !stormRain.running()) {
            if (stormRain != null) stormRain.stop();
            stormRain = fx(Fx2.rain(base, STORM_RAIN_RADIUS, STORM_RAIN_HEIGHT, STORM_FX_TICKS).wind(4, 0, 1.6).material(CLOUD)
                    .density(phase() >= 2 ? 1.4 : 1.0));
        }
    }

    /** Its storm's effects over the arena still running (the rain; a GameTest hook). */
    public List<Fx2.Handle> stormFx() {
        return stormRain != null && stormRain.running() ? List.of(stormRain) : List.of();
    }

    /**
     * From stage 2 the sky itself attacks, near every player (not while the tempest or the eye runs): its own ambient
     * attack, so none is called down while it is staggered (a strike already warned still falls).
     */
    @Override
    protected void auraTick(LivingEntity target) {
        if (!(level() instanceof ServerLevel)) return;
        if (phase() >= 1 && tickCount % SKY_STRIKE_EVERY == 0 && !stormBusy() && !skyCalm) {
            for (Player p : playersNear(24)) {
                Vec3 s = groundAtFeet(p.getX() + random.nextGaussian() * 3, p.getZ() + random.nextGaussian() * 3, p.getY());
                if (s != null) skyStrike(s);
            }
        }
    }

    /**
     * Ticks a sky strike called at {@code now} warns before it falls: {@link #SKY_STRIKE_WARN}, or longer when it would
     * fall within {@link #STRIKE_GAP} ticks of the rods' next strike ({@code rodNext}, 0: none), so it falls that long
     * after the rods' instead and both hit a player standing in both circles.
     */
    public static int skyStrikeWarn(long now, long rodNext) {
        long at = now + SKY_STRIKE_WARN;
        if (rodNext > 0 && Math.abs(at - rodNext) < STRIKE_GAP) return (int) (rodNext + STRIKE_GAP - now);
        return SKY_STRIKE_WARN;
    }

    /** Showcase and GameTest hook: a strike from the sky at {@code spot} now, as the sky calls them ({@link #skyStrike}). */
    public void skyStrikeAt(Vec3 spot) {
        skyStrike(spot);
    }

    /** GameTest hook: no strikes from the sky (they fall at random near the players and would blur a count of hits). */
    private boolean skyCalm;

    /** GameTest hook: calms the sky (no strikes from it) or lets it strike again. */
    public void setSkyCalm(boolean calm) {
        skyCalm = calm;
    }

    /**
     * A strike from the sky at {@code spot}: a steady warning circle (it belongs to no attack: an attack cut short does
     * not take it away), then {@link #SKY_STRIKE_WARN} ticks later the bolt, hitting everyone in it (not in a scene: a
     * stage change deals no damage); later when the rods strike near that time ({@link #skyStrikeWarn}: never within a
     * victim's damage cooldown of them). None at all once a storm move has begun meanwhile (trap 7: the tempest's gaps
     * and the calm eye stay safe).
     */
    private void skyStrike(Vec3 spot) {
        int warn = skyStrikeWarn(level().getGameTime(), rodNextStrike);
        Telegraph z = Telegraph.circle(spot, SKY_STRIKE_RADIUS).steady();
        telegraph(z, stageColor(), warn);
        laterUnlessDead(warn, () -> {
            if (stormBusy()) return;
            lightningAt(spot);
            if (inScene()) return;
            for (LivingEntity e : enemiesIn(z)) strikeHazard(e, SKY_STRIKE_DAMAGE);
        });
    }

    /** Tips of its standing lightning rods (the upper block of each), refreshed from the arena record every 10 ticks. */
    private final Set<BlockPos> rodTips = new HashSet<>();
    /** Storm points: where a rod could not grow (arena changes off, refused), ground cells that strike as a rod would. */
    private final List<BlockPos> stormPoints = new ArrayList<>();
    /** Strikes the storm points have left. */
    private int stormPointStrikes;
    /** Game time of the next strike of the rods and storm points (0: none). Saved. */
    private long rodNextStrike;
    /** The strikes warned for the coming strike time: the rod's tip (or the storm point) and its circle. Not saved. */
    private final List<RodStrike> rodWarned = new ArrayList<>();
    /** Game time the strikes in {@link #rodWarned} were warned. */
    private long rodWarnedAt;

    private record RodStrike(BlockPos spot, boolean rod, Telegraph zone) {}

    /** Its standing rods' tips (a GameTest hook). */
    public Set<BlockPos> rodTips() {
        return Set.copyOf(rodTips);
    }

    /** Its storm points (a GameTest hook). */
    public List<BlockPos> stormPoints() {
        return List.copyOf(stormPoints);
    }

    /**
     * Showcase and GameTest hook: the rods (and storm points) strike {@code ticks} from now, their warning first. At
     * least {@link #ROD_WARN} ticks: a sooner strike would have its warning come late, and the cycle would skip it.
     */
    public void strikeRodsIn(int ticks) {
        if (rodTips.isEmpty() && stormPoints.isEmpty()) return;
        rodWarned.clear();
        rodNextStrike = level().getGameTime() + Math.max(ticks, ROD_WARN);
    }

    /** Game time of the next strike of the rods (a GameTest hook; 0: none). */
    public long rodNextStrike() {
        return rodNextStrike;
    }

    /**
     * Its rods as the arena record has them: a rod stands while both its blocks do. A rod with one block broken falls:
     * its other block is restored at once (it is not restored itself: the player broke it).
     */
    void refreshRods() {
        Map<Long, List<BlockPos>> columns = new HashMap<>();
        for (BlockPos p : arena().positions(RODS)) columns.computeIfAbsent(BlockPos.asLong(p.getX(), 0, p.getZ()), c -> new ArrayList<>()).add(p);
        rodTips.clear();
        List<BlockPos> fallen = new ArrayList<>();
        for (List<BlockPos> col : columns.values()) {
            if (col.size() >= 2) rodTips.add(col.stream().max((a, b) -> Integer.compare(a.getY(), b.getY())).get());
            else fallen.addAll(col);
        }
        if (!fallen.isEmpty()) arena().restore(fallen);
    }

    /**
     * Whether the rod with this tip stands now: a rod it knows ({@link #rodTips}, looked at every 10 ticks) whose two
     * blocks are both still lightning rods (one a player broke since is no rod: it strikes nothing).
     */
    private boolean rodStands(BlockPos tip) {
        return rodTips.contains(tip) && level().getBlockState(tip).is(Blocks.LIGHTNING_ROD)
                && level().getBlockState(tip.below()).is(Blocks.LIGHTNING_ROD);
    }

    /**
     * The rods' strike cycle (also the storm points'), in game time so it survives a reload: {@link #ROD_WARN} ticks
     * before each strike a steady warning circle round every standing rod; on the strike lightning strikes each one still
     * standing and hits everyone in its circle. A cycle strikes nothing whose warning time falls in the tempest or the
     * eye, or in a scene, or right after a reload (no warning shown, or one that would come more than
     * {@link #ROD_WARN_LATE} ticks late: the next cycle gets its whole warning); nor when a storm move has begun since its
     * warning (trap 7), or its warning is older than {@link #ROD_WARN} + {@link #ROD_WARN_LATE} ticks (shown before a time
     * in which the cycle did not run: its circles are long gone). A stage change starts the cycle afresh, a whole one
     * after its scene.
     */
    private void tickRods() {
        if (rodNextStrike <= 0) return;
        if (rodTips.isEmpty() && stormPoints.isEmpty() && rodWarned.isEmpty()) {
            if (tickCount % 10 == 0) rodNextStrike = 0; // every rod is down (checked after a refresh)
            return;
        }
        long now = level().getGameTime();
        if (rodWarned.isEmpty() && now >= rodNextStrike - ROD_WARN && now < rodNextStrike) {
            // A storm move runs, or the warning would come late (the first passive tick after a reload inside the warning
            // time): this cycle strikes nothing, the next one gets its whole warning.
            if (stormBusy() || now > rodNextStrike - ROD_WARN + ROD_WARN_LATE) {
                rodNextStrike += ROD_EVERY;
                return;
            }
            for (BlockPos tip : rodTips) warnRod(tip.below(), tip, true);
            for (BlockPos p : stormPoints) warnRod(p, p, false);
            rodWarnedAt = now;
            return;
        }
        if (now < rodNextStrike) return;
        boolean points = false;
        if (now - rodWarnedAt <= ROD_WARN + ROD_WARN_LATE && !stormBusy()) {
            for (RodStrike s : rodWarned) {
                if (s.rod() && !rodStands(s.spot())) continue; // broken during the warning
                points |= !s.rod();
                // On the tip, just above it: the bolt strikes the air over the rod, so the rod powers nothing.
                lightningAt(s.rod() ? Vec3.atBottomCenterOf(s.spot().above()).add(0, BOLT_LIFT, 0) : s.zone().origin());
                for (LivingEntity e : enemiesIn(s.zone())) strikeHazard(e, ROD_DAMAGE);
            }
        }
        if (points && --stormPointStrikes <= 0) stormPoints.clear();
        rodWarned.clear();
        rodNextStrike = now + ROD_EVERY;
    }

    private void warnRod(BlockPos base, BlockPos spot, boolean rod) {
        Telegraph z = Telegraph.circle(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5), ROD_REACH).steady();
        telegraph(z, stageColor(), ROD_WARN);
        rodWarned.add(new RodStrike(spot.immutable(), rod, z));
        // The rod charges: an arc crackles up it (a storm point: across its circle) until the strike.
        if (rod) arc(Vec3.atBottomCenterOf(base).add(0, 0.05, 0), Vec3.atBottomCenterOf(spot.above()), ROD_WARN);
        else groundCrackle(z, ROD_REACH * 0.6, ROD_WARN);
    }

    /** Ticks between two rods growing (and between the stage-3 change's bolts), where the scene leaves room for it. */
    public static final int ROD_GROW_EVERY = 3;
    /** Harmless bolts of the stage-3 change, in a ring round it. */
    public static final int STAGE3_BOLTS = 8;

    /**
     * Ticks between {@code count} things that start on the clip's call ({@link #callTick()}) in the stage change now
     * beginning: {@link #ROD_GROW_EVERY}, or less where the scene would end before the last one (the plain 30-tick scene
     * calls on tick 11: eight bolts 3 ticks apart would end on tick 32), so the last comes at least 2 ticks before its end.
     */
    public int growEvery(int count) {
        int room = sceneTicksLeft() - 2 - callTick();
        return Math.max(1, Math.min(ROD_GROW_EVERY, room / Math.max(1, count - 1)));
    }

    /**
     * Stage 2's rods: {@link #ROD_COUNT} spots in a ring {@link #ROD_RING} blocks round the titan; the first grows as the
     * clip calls the lightning down ({@link #callTick()}), each next one {@link #ROD_GROW_EVERY} ticks after the last,
     * each with a bolt. A spot where none fits (no free room on ground near it) or whose edit is refused gets a storm
     * point instead; one without any ground gets nothing.
     */
    private void growRods() {
        Vec3 c = position();
        double a0 = random.nextDouble() * Math.PI * 2;
        int every = growEvery(ROD_COUNT);
        List<BlockPos> planned = new ArrayList<>();
        for (int k = 0; k < ROD_COUNT; k++) {
            double a = a0 + Math.PI * 2 * k / ROD_COUNT;
            BlockPos spot = arena().allowed() ? rodSpot(c, a, planned) : null;
            if (spot == null) {
                Vec3 g = groundAt(c.x + Math.cos(a) * ROD_RING, c.z + Math.sin(a) * ROD_RING, getY());
                if (g == null) continue;
                BlockPos at = BlockPos.containing(g.x, Math.ceil(g.y - 0.2), g.z);
                planned.add(at);
                laterUnlessDead(callTick() + every * k, () -> addStormPoint(at));
                continue;
            }
            planned.add(spot);
            laterUnlessDead(callTick() + every * k, () -> raiseRod(spot));
        }
        rodNextStrike = level().getGameTime() + sceneTicksLeft() + ROD_EVERY;
        hint("storm_rods");
    }

    /** Where a rod grows near the angle {@code a} of the ring: the first spot that fits, near its place first; or null. */
    private BlockPos rodSpot(Vec3 c, double a, List<BlockPos> planned) {
        for (double dr : new double[]{0, -1, 1, -2, 2}) {
            for (double da : new double[]{0, 0.12, -0.12, 0.24, -0.24}) {
                double r = ROD_RING + dr;
                double x = c.x + Math.cos(a + da) * r, z = c.z + Math.sin(a + da) * r;
                double gy = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), getY(), 6);
                if (Double.isNaN(gy)) continue;
                BlockPos base = BlockPos.containing(x, Math.ceil(gy - 0.2), z);
                if (!rodFits(base)) continue;
                boolean spaced = true;
                for (BlockPos p : planned) spaced &= Math.hypot(p.getX() - base.getX(), p.getZ() - base.getZ()) >= ROD_SPACING;
                if (spaced) return base;
            }
        }
        return null;
    }

    /**
     * Whether a rod fits with its lower block at {@code base}: both blocks are air or a low plant or a snow layer
     * ({@link TideTitan#WASHABLE}: they come back after the fight), with no fluid, no creature in the way (never a rod into
     * a creature), and away from the titan's own body.
     */
    private boolean rodFits(BlockPos base) {
        for (BlockPos p : new BlockPos[]{base, base.above()}) {
            BlockState s = level().getBlockState(p);
            if (!(s.isAir() || s.is(TideTitan.WASHABLE)) || !level().getFluidState(p).isEmpty()) return false;
        }
        AABB box = new AABB(base).expandTowards(0, 1, 0).inflate(0.3);
        if (!level().getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive()).isEmpty()) return false;
        return !getBoundingBox().inflate(1.5).intersects(box);
    }

    /** A rod grows at {@code base} (both blocks, or none: a refused upper block takes the lower back), with a bolt on it. */
    private void raiseRod(BlockPos base) {
        if (!rodFits(base) || !arena().set(base, ROD, RODS, ArenaEditData.FOREVER)) {
            addStormPoint(base);
            return;
        }
        if (!arena().set(base.above(), ROD, RODS, ArenaEditData.FOREVER)) {
            arena().restore(List.of(base));
            addStormPoint(base);
            return;
        }
        rodTips.add(base.above());
        lightningAt(Vec3.atBottomCenterOf(base.above(2)).add(0, BOLT_LIFT, 0)); // just above the tip: powers nothing
        playSound(SoundEvents.COPPER_PLACE, 2f, 0.6f);
    }

    /** A storm point at the ground cell {@code at} (a rod's stand-in): it strikes as a rod for {@link #ROD_FALLBACK_STRIKES} strikes. */
    private void addStormPoint(BlockPos at) {
        stormPoints.add(at.immutable());
        stormPointStrikes = ROD_FALLBACK_STRIKES;
        lightningAt(Vec3.atBottomCenterOf(at));
    }

    /**
     * Whether the block is one of a Storm Titan's lightning rods, as the arena record has it (a {@link #RODS} edit
     * standing there): also while the titan that grew it is unloaded and the rod's chunk is not.
     */
    static boolean isTitanRod(ServerLevel level, BlockPos p) {
        return RODS.equals(ArenaEditData.get(level).standingTag(level, p));
    }

    /**
     * Natural lightning on a Storm Titan's rod changes nothing. A bolt of a thunderstorm (lightning rods draw them from
     * 128 blocks round) or any other one that joins the level striking one of its rods (the arena record decides, so it
     * holds while the titan is unloaded) is made visual: it would strike, burn and charge whatever stands within 3
     * blocks of the rod. And it is put {@link #BOLT_LIFT} above the rod, so it strikes the air over it: the rod powers
     * none of its neighbours (a player's door, piston or TNT beside it would fire). It looks the same.
     */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class RodGuard {
        private RodGuard() {}

        @SubscribeEvent
        public static void onJoin(EntityJoinLevelEvent e) {
            if (e.getLevel().isClientSide() || !(e.getEntity() instanceof LightningBolt bolt) || !(e.getLevel() instanceof ServerLevel sl)) return;
            BlockPos strike = strikeBlock(bolt.position());
            if (!isTitanRod(sl, strike)) return;
            BlockPos top = strike;
            while (isTitanRod(sl, top.above())) top = top.above();
            bolt.setVisualOnly(true);
            bolt.setPos(bolt.getX(), top.getY() + 1 + BOLT_LIFT, bolt.getZ()); // it has not joined yet: nothing tracks it
        }
    }

    // ------------------------------------------------------------------ stage changes, hiding, saving

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. The static fields go. The rods' cycle starts
     * afresh: a warning shown before the scene is dropped (no passive tick runs in the scene, so its strike would come
     * as the scene ends, its circles long gone), and the rods strike next a whole cycle after the scene. On the clip's
     * call ({@link #callTick()}): stage 2's lightning rods grow in a ring, each with a bolt; stage 3 gets a ring of
     * harmless bolts; one after another ({@link #growEvery}), the last before the scene ends in either mode. Either starts
     * a thunderstorm where the weather cycle runs ({@link #startStorm}).
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        for (Hazard h : staticFields) h.discard();
        staticFields.clear();
        for (List<Fx2.Handle> l : staticFx.values()) for (Fx2.Handle d : l) d.stop();
        staticFx.clear();
        rodWarned.clear();
        storm(true);
        if (phase == 1) {
            growRods();
        } else {
            Vec3 c = position();
            int every = growEvery(STAGE3_BOLTS);
            for (int k = 0; k < STAGE3_BOLTS; k++) {
                double a = Math.PI * 2 * k / STAGE3_BOLTS;
                Vec3 g = groundAt(c.x + Math.cos(a) * 7, c.z + Math.sin(a) * 7, c.y);
                if (g != null) laterUnlessDead(callTick() + every * k, () -> lightningAt(g));
            }
        }
        if (rodNextStrike > 0) rodNextStrike = level().getGameTime() + sceneTicksLeft() + ROD_EVERY;
        startStorm(s);
    }

    /**
     * Its own stage-change burst (instead of the framework's ring of particles), as the shockwave goes out: a ring of its
     * light racing over the ground to the shockwave's reach, lightning thrown from its body down to the ground round it,
     * and {@link #BURST_BOLTS} bolts from the sky striking on the ring. Low and round it: the body stays in view above
     * the title card.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 c = floor(position());
        double r = CelestialBoss.SHOCKWAVE_RADIUS + getBbWidth() / 2;
        shockRing(c, r, 14, position().add(0, getBbHeight() * 0.35, 0), 8);
        double a0 = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < BURST_BOLTS; k++) {
            double a = a0 + Math.PI * 2 * k / BURST_BOLTS;
            bolt(ground(c.x + Math.cos(a) * r * 0.85, c.z + Math.sin(a) * r * 0.85, c.y), k == 0);
        }
        playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 0.8f);
    }

    /** Bolts from the sky striking on its stage-change burst's ring. */
    public static final int BURST_BOLTS = 5;

    /** A hidden target: the titan rides the lightning to it (a teleport, with a bolt where it left and where it lands). */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        Vec3 from = position();
        if (!teleportNear(target)) return false;
        lightningAt(from);
        lightningAt(position());
        return true;
    }

    // ------------------------------------------------------------------ animations, the intro and the death

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * Ticks of the "intro" clip (tools/art/titans/storm_titan_anims.py reads them from the timings export): it sleeps in
     * a knot of its storm until lightning strikes it ({@link #INTRO_STRIKE}), bursts up out of it ({@link #INTRO_WAKE}:
     * the cloud flies apart) and later claps its hands over its head ({@link #INTRO_CLAP}: thunder, bolts round it; only
     * in the full intro, the veterans' 40 ticks end before it).
     */
    public static final int INTRO_STRIKE = 12, INTRO_WAKE = 16, INTRO_CLAP = 84;
    /** Clip tick of "phase2" and "phase3" on which it calls the lightning down: the rods rise (stage 2), the bolts (stage 3). */
    public static final int PHASE_CALL = 14;
    /**
     * Ticks of the "death" clip: lightning arcs out of it into the ground ({@link #DEATH_ARCS}), a last bolt strikes it
     * ({@link #DEATH_LAST}), its vortex blows apart and the body scatters ({@link #DEATH_BURST}; gone 16 ticks later).
     */
    public static final int DEATH_ARCS = 24, DEATH_LAST = 80, DEATH_BURST = 96;
    /** How far out the death's arcs reach the ground, and the ticks they crackle. */
    public static final double DEATH_ARC_REACH = 3.5;
    public static final int DEATH_ARC_TICKS = 10;
    /**
     * Where its right hand lets the thunder spear go on the impact, and where it is as the chain lightning leaves it
     * (model pixels, Bedrock axes: in front of it, at its right). Exported as points; the clips put the hand there.
     */
    public static final Vec3 SPEAR_HAND = new Vec3(-13.5, 64.5, -28), CHAIN_HAND = new Vec3(-12, 46.5, -31.5);
    /**
     * Where its effects meet the model in the scenes (model pixels; exported as points): the intro's bolt strikes its
     * hunched back ({@code intro_strike}), its storm bursts out from its middle on the wake ({@code intro_wake}); in the
     * death the sparks fly off before its chest on the blow ({@code death_blow}), the arcs leave its chest
     * ({@code death_arcs}), the last bolt strikes its raised arms ({@code death_last}), its storm bursts out low
     * ({@code death_burst}).
     */
    public static final Vec3 INTRO_STRIKE_AT = new Vec3(0, 40, 0), INTRO_WAKE_AT = new Vec3(0, 34, 0), DEATH_BLOW_AT = new Vec3(0, 46, -11),
            DEATH_ARCS_AT = new Vec3(0, 44, 0), DEATH_LAST_AT = new Vec3(0, 58, 0), DEATH_BURST_AT = new Vec3(0, 22, 0);
    /**
     * The intro's knot of storm round it: three whirls of its cloud, a little off each other, turning against each other:
     * their radii at the top, their heights and their centres' offsets from it (x, z, blocks).
     */
    public static final double[] KNOT_RADII = {3.0, 2.6, 2.1}, KNOT_HEIGHTS = {5.5, 4.3, 3.2};
    private static final double[][] KNOT_OFFSETS = {{0.4, 0.1}, {-0.35, 0.4}, {-0.1, -0.5}};
    /** Arcs its storm throws out as it bursts (the intro's wake, the death's burst), and the ticks of the burst. */
    public static final int BURST_ARCS = 8, BURST_TICKS = 12;

    /** The TRANSITION scene tick on which the clip calls the lightning down ({@link #PHASE_CALL}), in either scene mode. */
    public int callTick() {
        return sceneTickOf(BossScene.TRANSITION, PHASE_CALL);
    }

    /** Intro tick on which lightning strikes the knot it sleeps in: the clip's {@link #INTRO_STRIKE}, as the scene counts. */
    public int introStrikeTick() {
        return sceneTickOf(BossScene.INTRO, INTRO_STRIKE);
    }

    /** Intro tick on which it bursts out of its knot of storm: the clip's {@link #INTRO_WAKE}, as the scene counts. */
    public int introWakeTick() {
        return sceneTickOf(BossScene.INTRO, INTRO_WAKE);
    }

    /** Intro tick of its thunderclap (the clip's {@link #INTRO_CLAP}): only in an intro long enough for it. */
    public int introClapTick() {
        return sceneTickOf(BossScene.INTRO, INTRO_CLAP);
    }

    /**
     * The intro: it wakes in a knot of its storm (the clip: hunched, arms wrapped round itself, the vortex drawn in).
     * The knot is drawn as three low whirls of its cloud wrapped round it from the first tick. Lightning strikes it
     * ({@link #introStrikeTick()}), it bursts up and the knot flies apart round it ({@link #introWakeTick()}: the whirl
     * bursts out wide and fades, arcs thrown out to its sides and behind it, clear of the players and the title card).
     * In the full intro it claps its hands over its head ({@link #introClapTick()}): bolts strike round it, at its sides
     * and behind it. All on the ticks the clip shows them ({@link #sceneTickOf}); through {@link #laterUnlessRemoved}, so
     * one killed mid-intro still wakes. Without cinematic scenes there is no intro.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        playSound(SoundEvents.ELYTRA_FLYING, 1.5f, 0.4f);
        // The knot of storm it sleeps in: three low whirls of cloud wrapped round it, a little off each other and turning
        // against each other (each its own seed), until it bursts out: they dissolve as it wakes (their last ticks).
        Vec3 feet = floor(position());
        for (int k = 0; k < KNOT_RADII.length; k++) {
            Fx2.Spec whirl = Fx2.funnel(feet.add(KNOT_OFFSETS[k][0], 0, KNOT_OFFSETS[k][1]), KNOT_RADII[k], KNOT_HEIGHTS[k],
                    introWakeTick() + 3).inner(KNOT_RADII[k] * 0.78).material(CLOUD);
            fx(k % 2 == 0 ? whirl.with(Fx2.COUNTER_CLOCKWISE) : whirl);
        }
        laterUnlessRemoved(introStrikeTick(), () -> {
            lightningAt(modelPoint(INTRO_STRIKE_AT));
            playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2.5f, 0.7f);
        });
        laterUnlessRemoved(introWakeTick(), () -> {
            stormBurst(modelPoint(INTRO_WAKE_AT), 3.8, false);
            playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 2f, 0.5f);
        });
        int clap = introClapTick();
        if (clap < ticks) {
            laterUnlessRemoved(clap, () -> {
                for (double a : new double[]{75, 140, 220, 285}) boltBeside(a, 6.0);
                playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 0.9f);
            });
        }
    }

    /**
     * Its storm bursts out round it: a ring of its light racing out over the ground from its feet ({@code reach}, gone in
     * {@link #BURST_TICKS}) and {@link #BURST_ARCS} arcs of lightning flung from {@code from} out to its sides
     * and behind it (never toward where it faces: the players, and the title card under it), a little up or down;
     * {@code death}: every way, as it blows apart.
     */
    private void stormBurst(Vec3 from, double reach, boolean death) {
        Vec3 feet = floor(position());
        // a ring of its light racing out over the ground (a whirl of cloud round the body read as a glass bucket)
        fx(Fx2.pool(feet, reach * 1.2, BURST_TICKS).inner(reach * 0.8).height(0.05).material(Fx2.Material.LIGHT).color(BOLT_COLOR));
        for (int k = 0; k < BURST_ARCS; k++) {
            double deg = death ? 360.0 * k / BURST_ARCS + random.nextDouble() * 20 : 60 + 240.0 * k / (BURST_ARCS - 1) + random.nextDouble() * 12 - 6;
            double r = reach * (0.8 + random.nextDouble() * 0.4);
            Vec3 to = from.add(round(deg).scale(r)).add(0, (random.nextDouble() - 0.6) * 2.2, 0);
            arc(from, to, 6 + random.nextInt(3));
        }
    }

    /** The flat unit direction {@code deg} degrees round (toward its right first) from where its body faces. */
    private Vec3 round(double deg) {
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double a = Math.toRadians(deg), fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        return new Vec3(fx * Math.cos(a) - fz * Math.sin(a), 0, fz * Math.cos(a) + fx * Math.sin(a));
    }

    /** A harmless bolt on the ground {@code r} blocks from it, {@code deg} degrees round from where it faces. */
    private void boltBeside(double deg, double r) {
        Vec3 d = round(deg);
        Vec3 g = groundAt(getX() + d.x * r, getZ() + d.z * r, getY());
        if (g != null) lightningAt(g);
    }

    /**
     * The death, in step with its clip (instead of the default smoke): sparks off its chest as the blow rocks it,
     * lightning arcing out of it into the ground beside and behind it ({@link #DEATH_ARCS}: three arcs), a last bolt
     * striking it ({@link #DEATH_LAST}), and as its vortex blows apart ({@link #DEATH_BURST}) its storm bursts out round it
     * ({@link #stormBurst}: a whirl of its cloud thrown wide, arcs flung every way). Each fires
     * on the tick the clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too. Small and off the body
     * until it scatters (the bolts are the one white flash it is allowed: its own lightning).
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // Worked out once as the death begins (also for a titan loaded mid-death): the scene's speed is fixed.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 p = modelPoint(DEATH_BLOW_AT); // just before its chest
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 10, 0.4, 0.4, 0.4, 0.25);
        }
        if (deathTime == beats.arcs()) {
            // lightning arcs out of its chest into the ground beside and behind it
            Vec3 chest = modelPoint(DEATH_ARCS_AT);
            for (double a : new double[]{100, 180, 260}) {
                Vec3 d = round(a);
                Vec3 g = groundAt(getX() + d.x * DEATH_ARC_REACH, getZ() + d.z * DEATH_ARC_REACH, getY());
                if (g != null) arc(chest, g.add(0, 0.1, 0), DEATH_ARC_TICKS);
            }
            playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 0.7f);
        }
        if (deathTime == beats.last()) {
            lightningAt(modelPoint(DEATH_LAST_AT)); // onto it, its arms flung up to the sky
            playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 0.6f);
        }
        if (deathTime == beats.burst()) {
            stormBurst(modelPoint(DEATH_BURST_AT), 4.5, true);
            Vec3 c = position();
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y + 1.6, c.z, 14, 0.7, 0.9, 0.7, 0.3);
            playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 3f, 0.4f);
        }
    }

    /** The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow (clip tick 2), the arcs, the last bolt, the burst. */
    private record DeathBeats(int blow, int arcs, int last, int burst) {
        static DeathBeats of(StormTitan t) {
            return new DeathBeats(t.sceneTickOf(BossScene.DEATH, 2), t.sceneTickOf(BossScene.DEATH, DEATH_ARCS),
                    t.deathLastTick(), t.deathBurstTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The DEATH scene tick on which lightning arcs out of it (the clip's {@link #DEATH_ARCS}), in either mode. */
    public int deathArcsTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_ARCS);
    }

    /** The DEATH scene tick of the last bolt (the clip's {@link #DEATH_LAST}), in either mode. */
    public int deathLastTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_LAST);
    }

    /** The DEATH scene tick on which its vortex blows apart (the clip's {@link #DEATH_BURST}), in either mode. */
    public int deathBurstTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_BURST);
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
     * The timings the clips are made to beyond each attack's windows (storm_titan_anims.py reads them): where the right
     * hand lets the spear go and sends the chain lightning, the moments inside an attack (the spear's burst, the dash's
     * end, the chain's leaps, the tempest's and the eye's end), and the moments of the intro, stage-change and death clips
     * the server times its effects to.
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        x.point("spear_hand", SPEAR_HAND);
        x.point("chain_hand", CHAIN_HAND);
        x.point("clap_hands", CLAP_HANDS);
        x.point("intro_strike", INTRO_STRIKE_AT);
        x.point("intro_wake", INTRO_WAKE_AT);
        x.point("death_blow", DEATH_BLOW_AT);
        x.point("death_arcs", DEATH_ARCS_AT);
        x.point("death_last", DEATH_LAST_AT);
        x.point("death_burst", DEATH_BURST_AT);
        x.beat("attack.thunder_spear", "burst", attack("thunder_spear").impactTick() + SPEAR_FLIGHT);
        x.beat("attack.storm_dash", "dash_end", attack("storm_dash").impactTick() + DASH_TICKS - 1);
        BossAttack chain = attack("chain_lightning");
        int[] leaps = new int[CHAIN_LINKS];
        for (int k = 0; k < CHAIN_LINKS; k++) leaps[k] = chain.impactTick() + k * CHAIN_HOP;
        x.beat("attack.chain_lightning", "leaps", leaps);
        x.beat("attack.tempest", "ring_end", attack("tempest").impactTick() + TEMPEST_TICKS - 1);
        x.beat("attack.eye_of_storm", "wall_end", attack("eye_of_storm").impactTick() + EYE_TICKS - 1);
        x.beat("intro", "strike", INTRO_STRIKE);
        x.beat("intro", "wake", INTRO_WAKE);
        x.beat("intro", "clap", INTRO_CLAP);
        x.beat("phase2", "call", PHASE_CALL);
        x.beat("phase3", "call", PHASE_CALL);
        x.beat("death", "arcs", DEATH_ARCS);
        x.beat("death", "last", DEATH_LAST);
        x.beat("death", "burst", DEATH_BURST);
    }

    // ------------------------------------------------------------------ the weather

    /**
     * Its stage change's thunderstorm ({@link #STORM_TICKS}, the 1.x storm), only where the weather cycle runs: with
     * doWeatherCycle false the storm's time would never run down (a lasting storm: monsters by day, real lightning
     * starting fires and charging creepers), so the weather stays as it is. The weather before it is the level's to keep
     * ({@link StormWeather}): the first titan's storm saves it, a second titan fighting meanwhile never takes the first
     * one's storm for it.
     */
    private void startStorm(ServerLevel s) {
        if (!s.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) return;
        StormWeather.get(s).begin(s, getUUID());
    }

    /**
     * The fight is over (its death, or a removal that is no unload): it lets go of the storm, and the last titan to let
     * go brings the weather before back while the storm still runs, or still thunders with the weather cycle turned off
     * since it began ({@link StormWeather#end}).
     */
    private void restoreWeather() {
        if (level() instanceof ServerLevel s) StormWeather.get(s).end(s, getUUID());
    }

    @Override
    public void die(DamageSource src) {
        boolean wasDead = dead;
        super.die(src);
        if (!level().isClientSide && !wasDead && dead) restoreWeather(); // an event may cancel the death
    }

    /** A removal for good (the end of the death scene, a discard) ends the fight: the weather comes back. An unload keeps it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
            restoreWeather();
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (rodNextStrike > 0) tag.putLong("RodNextStrike", rodNextStrike);
        if (!stormPoints.isEmpty()) {
            tag.putLongArray("StormPoints", stormPoints.stream().mapToLong(BlockPos::asLong).toArray());
            tag.putInt("StormPointStrikes", stormPointStrikes);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rodNextStrike = tag.getLong("RodNextStrike");
        stormPoints.clear();
        for (long p : tag.getLongArray("StormPoints")) stormPoints.add(BlockPos.of(p));
        stormPointStrikes = tag.getInt("StormPointStrikes");
    }
}
