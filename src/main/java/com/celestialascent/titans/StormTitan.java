package com.celestialascent.titans;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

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
 * <p>Its lightning is the vanilla bolt, visual only: no fire, no damage of its own, no charged creepers, no pig
 * turned piglin, no witch; the damage comes from the zones. A visual bolt still powers a lightning rod and cleans copper
 * of its weathering where it strikes, so it never strikes weathering copper or a lightning rod that is not the titan's
 * ({@link #lightningAt}); a natural bolt of its thunderstorm that a rod of the titan draws is made visual too
 * ({@link RodGuard}). A hidden target: the titan rides the lightning to it (it teleports, a bolt where it left and where
 * it lands).
 */
public class StormTitan extends TitanBoss {
    // ---- lightning_call ----
    public static final double LIGHTNING_RADIUS = 1.6;
    public static final float LIGHTNING_DAMAGE = 15;
    private static final int CALL_WINDUP = 25;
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
    private static final BlockState SPEAR = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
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
    /** Ticks between two links: the next link's circle fills meanwhile (step out of it). */
    public static final int CHAIN_HOP = 10;
    public static final float CHAIN_DAMAGE = 10;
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
     * How hard the storm draws everyone in it toward the eye each tick on land (blocks per tick). A pull settles at
     * pull x f/(1 - f) (f 0.546 on land): 0.084, below a walking player's own 0.098 a tick (walking out holds against it,
     * sprinting at 0.127 gets away), and a player walking in reaches the eye ahead of the wall from about 12 blocks
     * (plus what it walks in the windup). In water a tenth ({@link #PULL_IN_WATER}). From vanilla's movement code: test
     * players have no physics, so confirm by hand in a real client.
     */
    public static final double EYE_PULL = 0.07;
    /** How far inside the eye's rim the pull carries a player before it stops (blocks). */
    public static final double EYE_PULL_INSIDE = 1;
    /** Share of the eye's pull a target in water feels (water carries a push four times as far as land). */
    public static final double PULL_IN_WATER = 0.1;
    public static final float WALL_DAMAGE = 11;
    // ---- sky_bolt (anti-air) ----
    public static final double SKY_BOLT_RANGE = 40;
    public static final float SKY_BOLT_DAMAGE = 12;
    // ---- the sky's strikes (stage 2 on) ----
    public static final int SKY_STRIKE_EVERY = 50, SKY_STRIKE_WARN = 20;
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
    public static final double ROD_REACH = 3;
    public static final float ROD_DAMAGE = 9;
    /** Strikes of a storm point (a rod's stand-in without arena edits) before it fades. */
    public static final int ROD_FALLBACK_STRIKES = 5;
    private static final BlockState ROD = Blocks.LIGHTNING_ROD.defaultBlockState();

    public StormTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override public Element element() { return Element.STORM; }
    @Override public double baseMaxHealth() { return 500; }
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.ELECTRIC_SPARK; }
    @Override protected int animTransition() { return 0; } // vortex rings spin in whole turns
    @Override protected EntityType<? extends BossMinion> minionType() { return Titans.STORM_WISP.get(); }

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
                .onImpact((b, t, i) -> {
                    Set<UUID> hit = new HashSet<>();
                    for (Telegraph z : aimZones) {
                        lightningAt(z.origin());
                        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, z.origin().x, z.origin().y + 0.4, z.origin().z, 16, 0.6, 0.3, 0.6, 0.3);
                        for (LivingEntity e : enemiesIn(z)) {
                            if (!hit.contains(e.getUUID()) && strike(e, LIGHTNING_DAMAGE)) hit.add(e.getUUID());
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
                .windup(SPEAR_WINDUP).active(SPEAR_FLIGHT + 2).recovery(12).animation("attack.wind_gust")
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    Vec3 g = groundAt(t.getX(), t.getZ(), t.getY());
                    aimZone = Telegraph.circle(g != null ? g : t.position(), SPEAR_RADIUS);
                    // Full when the spear lands: SPEAR_FLIGHT after the impact (a zone made in onStart fills in windup + 1).
                    telegraph(aimZone, stageColor(), SPEAR_WINDUP + 1 + SPEAR_FLIGHT);
                    playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 2f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimZone.origin());
                })
                .onImpact((b, t, i) -> throwSpear()));

        // Anti-air: lightning strikes a flying or perched target directly and grounds it.
        attacks.add(BossAttack.of("sky_bolt").antiAir().range(0, SKY_BOLT_RANGE).cooldown(100).weight(10)
                .windup(CALL_WINDUP).active(3).recovery(12).animation("attack.lightning_call")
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
                .windup(16).active((CHAIN_LINKS - 1) * CHAIN_HOP + 2).recovery(12).animation("attack.thunder_clap")
                .onStart((b, t, i) -> {
                    hint("chain_lightning");
                    Vec3 g = groundAt(t.getX(), t.getZ(), t.getY());
                    aimZone = Telegraph.circle(g != null ? g : t.position(), CHAIN_ZONE);
                    telegraph(aimZone);
                    playSound(SoundEvents.BEACON_POWER_SELECT, 2f, 1.6f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> chainLightning(t)));

        // Charged circles under the players (and round the target) that pulse for 10 s.
        attacks.add(BossAttack.of("static_field").phase(1).range(0, 20).cooldown(240).weight(9)
                .windup(CALL_WINDUP).active(3).recovery(14).animation("attack.lightning_call")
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
        // Ultimate: a ring of lightning spreads outward. Two gaps drift around it; stand in one.
        attacks.add(BossAttack.of("tempest").ultimate().phase(2).range(0, 20).cooldown(360).weight(9)
                .windup(12).active(TEMPEST_TICKS).recovery(14).animation("attack.lightning_call")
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
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) {
                        if (i % 2 == 0) Fx.ring(sl(), ParticleTypes.ELECTRIC_SPARK, aimZone.origin().add(0, 0.3, 0), TEMPEST_START, 24, 0);
                        return;
                    }
                    if (b.currentWindow() == BossAttack.Window.ACTIVE) tempestTick(i - b.currentAttack().impactTick());
                }));

        // A wall of lightning closes in on the calm eye round the titan; the storm draws everyone toward the eye.
        attacks.add(BossAttack.of("eye_of_storm").phase(2).range(0, STORM_RADIUS).cooldown(260).weight(9)
                .windup(15).active(EYE_TICKS + 2).recovery(14).animation("phase")
                .when((b, t) -> !staticFieldStands()) // a static field in the eye would take away its calm
                .onStart((b, t, i) -> {
                    hint("eye_of_storm");
                    aimFrom = position();
                    aimZone = Telegraph.ring(floor(aimFrom), EYE_RADIUS, STORM_RADIUS + WALL_BAND);
                    telegraph(aimZone);
                    playSound(SoundEvents.ELYTRA_FLYING, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> ringHits = new HashSet<>())
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    if (k < EYE_TICKS) eyeTick(k);
                }));
    }

    // ------------------------------------------------------------------ lightning

    /**
     * A bolt of lightning seen striking {@code at}: the vanilla bolt, visual only (no fire, no damage, no creature
     * charged or turned). A visual bolt still powers a lightning rod and cleans weathering copper where it strikes (the
     * block under it, or the block a rod there stands on), so where that is weathering copper or a rod that is not the
     * titan's, it strikes a block higher (up to 3; else no bolt at all). Its hits come from the zones.
     */
    public void lightningAt(Vec3 at) {
        if (!(level() instanceof ServerLevel s)) return;
        Vec3 p = at;
        for (int k = 0; k < 3 && !boltSafe(strikeBlock(p)); k++) p = p.add(0, 1, 0);
        if (!boltSafe(strikeBlock(p))) return;
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(s);
        if (bolt == null) return;
        bolt.moveTo(p.x, p.y, p.z);
        bolt.setVisualOnly(true);
        s.addFreshEntity(bolt);
    }

    /** The block a bolt at {@code p} strikes (vanilla's strike position: the block just under it). */
    static BlockPos strikeBlock(Vec3 p) {
        return BlockPos.containing(p.x, p.y - 1.0E-6, p.z);
    }

    /** Whether a bolt striking this block changes nothing: no weathering copper, no rod but the titan's own. */
    boolean boltSafe(BlockPos strike) {
        BlockState s = level().getBlockState(strike);
        if (s.getBlock() instanceof WeatheringCopper) return false;
        if (s.getBlock() instanceof LightningRodBlock) {
            if (!isOwnRod(strike)) return false; // a player's rod: its redstone would fire
            BlockPos under = strike.relative(s.getValue(LightningRodBlock.FACING).getOpposite());
            return !(level().getBlockState(under).getBlock() instanceof WeatheringCopper);
        }
        return true;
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
            Vec3 g = groundAt(p.getX(), p.getZ(), p.getY());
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
        Fx.cone(sl(), ParticleTypes.CLOUD, origin, dir, GUST_REACH - 1, 4, 40);
        Fx.cone(sl(), ParticleTypes.GUST, origin, dir, GUST_REACH - 3, 3, 4);
        for (LivingEntity e : enemiesIn(aimZone)) {
            hitTarget(e, GUST_DAMAGE);
            throwSafely(e, new Vec3(dir.x * GUST_PUSH, GUST_LIFT, dir.z * GUST_PUSH));
        }
        playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 2f, 0.6f);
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
        Fx.ring(sl(), ParticleTypes.ELECTRIC_SPARK, g.add(0, 0.3, 0), CLAP_RADIUS - 0.5, 40, 0);
        Fx.ring(sl(), ParticleTypes.CLOUD, g.add(0, 0.3, 0), 3, 20, 0);
        playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2f, 1.2f);
    }

    /** The spear leaves its hand for the zone's middle and bursts there {@link #SPEAR_FLIGHT} ticks later. */
    private void throwSpear() {
        Telegraph zone = aimZone;
        Vec3 hand = front(1.2, 0.8).add(Vec3.directionFromRotation(0, getYRot() + 90).scale(1.0));
        Vec3 to = zone.origin().add(0, 0.4, 0);
        Fx.fly(sl(), hand, to, SPEAR, 0.22f, 2.8f, SPEAR_FLIGHT);
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.6f);
        later(SPEAR_FLIGHT, () -> spearBurst(zone));
    }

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
        Fx.ring(sl(), ParticleTypes.ELECTRIC_SPARK, c.add(0, 0.3, 0), SPEAR_RADIUS - 0.3, 30, 0);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.6f);
    }

    /** A target the sky bolt answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /**
     * The sky bolt: lightning strikes the target itself, if it is still in reach and sight, and pulls it down (grounded).
     * Only the target: nothing on the ground under it is hit.
     */
    private void skyBolt(LivingEntity t) {
        if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > SKY_BOLT_RANGE || !hasLineOfSight(t)) return;
        lightningAt(t.position());
        hitTarget(t, SKY_BOLT_DAMAGE);
        BossAi.groundTarget(this, t);
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 24, 0.4, 0.6, 0.4, 0.3);
    }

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
        if (step > 0) move(MoverType.SELF, new Vec3(dir.x * step, 0, dir.z * step));
        Vec3 now = position();
        Vec3 b = floor(now).add(dir.scale(DASH_REACH));
        Telegraph swept = Telegraph.line(from, new Vec3(b.x, from.y, b.z), DASH_HALF_WIDTH);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        for (LivingEntity e : enemiesIn(swept)) {
            if (!zone.contains(e.position()) || hit.contains(e.getUUID()) || !strike(e, DASH_DAMAGE)) continue;
            hit.add(e.getUUID());
            double s = e.position().subtract(now).dot(side) >= 0 ? 1 : -1;
            throwSafely(e, new Vec3(side.x * s * 1.0 + dir.x * 0.5, 0.45, side.z * s * 1.0 + dir.z * 0.5));
        }
        sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, now.x, now.y + 2, now.z, 8, 0.8, 1.2, 0.8, 0.2);
    }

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
        chainLink(0, front(1.0, 0.75), aimZone, null, reached, hit);
        playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 1.2f);
    }

    /** Link {@code k} of the chain: the bolt arcs from {@code from} to its circle (a player's) or to {@code relay} (a wisp). */
    private void chainLink(int k, Vec3 from, Telegraph zone, LivingEntity relay, Set<UUID> reached, Set<UUID> hit) {
        if (k > 0 && inScene()) return; // a stage change, the death scene: the chain breaks
        if (relay != null && !relay.isAlive()) return; // the wisp died: the chain breaks
        Vec3 to = relay != null ? relay.position().add(0, relay.getBbHeight() * 0.5, 0) : zone.origin().add(0, 0.15, 0);
        Fx.bolt(sl(), from, to, stageColor(), 6);
        if (zone != null) {
            for (LivingEntity e : enemiesIn(zone)) {
                reached.add(e.getUUID());
                if (!hit.contains(e.getUUID()) && strike(e, CHAIN_DAMAGE)) hit.add(e.getUUID());
            }
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y + 0.3, to.z, 14, 0.4, 0.3, 0.4, 0.3);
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
        Vec3 g = groundAt(next.getX(), next.getZ(), next.getY());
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
            Vec3 g = groundAt(e.getX(), e.getZ(), e.getY());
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
            Vec3 g = groundAt(e.getX(), e.getZ(), e.getY());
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
        Hazard h = Hazard.start(this, zone, STATIC_TICKS, STATIC_EVERY, e -> hitTarget(e, STATIC_DAMAGE));
        staticFields.removeIf(Hazard::gone);
        staticFields.add(h);
        Vec3 c = zone.origin();
        for (int k = STATIC_EVERY; k < STATIC_TICKS; k += STATIC_EVERY) {
            laterUnlessDead(k, () -> {
                if (h.gone()) return;
                sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y + 0.2, c.z, 10, STATIC_RADIUS * 0.45, 0.1, STATIC_RADIUS * 0.45, 0.15);
            });
        }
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
        for (double gap : new double[]{tempestAngle, tempestAngle + Math.PI}) {
            if (Math.abs(Math.IEEEremainder(angle - gap, Math.PI * 2)) < TEMPEST_GAP) return true;
        }
        return false;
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
        int n = 48;
        for (int s = 0; s < n; s++) {
            double a = Math.PI * 2 * s / n;
            if (inTempestGap(a)) continue;
            Vec3 q = ground(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, c.y);
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, q.x, q.y + 0.4, q.z, 1, 0.05, 0.3, 0.05, 0.02);
        }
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
            if (!strike(e, TEMPEST_DAMAGE)) continue;
            ringHits.add(e.getUUID());
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), this);
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 1, e.getZ(), 20, 0.4, 0.8, 0.4, 0.3);
        }
    }

    /** Ticks each zone of the closing wall shows: the stretch the wall sweeps meanwhile, then the next one. */
    public static final int WALL_ZONE_TICKS = 3;
    /** The zone of the wall's stretch now (eye_of_storm): its hits lie inside it. */
    private Telegraph wallZone;

    /** The radius of the eye's wall {@code k} ticks after its impact. */
    public static double wallRadius(int k) {
        return STORM_RADIUS - k * WALL_SPEED;
    }

    /**
     * One tick of eye_of_storm, {@code k} ticks after its impact: the wall of lightning at {@link #wallRadius}, closing
     * in, shown as a steady ring zone over the stretch it sweeps in the next {@link #WALL_ZONE_TICKS} ticks (so the
     * ring is seen closing in; the windup's zone showed the whole storm); it hits (once each) every enemy in the storm
     * within {@link #WALL_BAND} of it and inside that zone, outside the eye (a hit swallowed by the damage cooldown is
     * tried again while it is still on the wall). Everyone in the storm outside the eye is drawn toward the eye
     * ({@link #EYE_PULL}; less in water), never toward a drop with no ground a block ahead.
     */
    private void eyeTick(int k) {
        Vec3 c = aimFrom;
        double r = wallRadius(k);
        if (k % WALL_ZONE_TICKS == 0) {
            double inner = Math.max(EYE_RADIUS, wallRadius(k + WALL_ZONE_TICKS - 1) - WALL_BAND);
            wallZone = Telegraph.ring(aimZone.origin(), inner, r + WALL_BAND).steady();
            telegraph(wallZone, stageColor(), WALL_ZONE_TICKS);
        }
        int n = Math.max(16, (int) (r * 4));
        for (int s = 0; s < n; s++) {
            double a = Math.PI * 2 * s / n + k * 0.05;
            Vec3 q = ground(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, c.y);
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, q.x, q.y + 0.5, q.z, 1, 0.05, 0.4, 0.05, 0.02);
            if (s % 4 == 0) sl().sendParticles(ParticleTypes.CLOUD, q.x, q.y + 1.2, q.z, 1, 0.2, 0.3, 0.2, 0.01);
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
            if (d <= EYE_RADIUS || Math.abs(d - r) > WALL_BAND || ringHits.contains(e.getUUID()) || !strike(e, WALL_DAMAGE)) continue;
            ringHits.add(e.getUUID());
            sl().sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 1, e.getZ(), 20, 0.4, 0.8, 0.4, 0.3);
        }
        // The pull: everyone in the storm, until it is a block inside the eye (where it stops: the eye is calm), so one it
        // carries in never ends on the rim, where the wall's last stretch still reaches.
        for (LivingEntity e : enemiesIn(Telegraph.circle(aimZone.origin(), STORM_RADIUS + WALL_BAND))) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            Vec3 in = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            if (in.length() < EYE_RADIUS - EYE_PULL_INSIDE) continue;
            Vec3 dir = in.normalize();
            if (!SafePush.landsOnGround(level(), e.position(), dir)) continue; // no ground a block ahead: never into the void
            double pull = EYE_PULL * (inWater(e) ? PULL_IN_WATER : 1);
            e.push(dir.x * pull, 0, dir.z * pull);
            e.hurtMarked = true;
        }
        if (k % 10 == 0) playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.5f, 1.4f);
    }

    /** Whether the entity is in water: touching it (as its last tick saw), or its feet are in a water block now. */
    private static boolean inWater(LivingEntity e) {
        return e.isInWater() || e.level().getFluidState(BlockPos.containing(e.getX(), e.getY() + 0.05, e.getZ()))
                .is(net.minecraft.tags.FluidTags.WATER);
    }

    /** Whether one of its storm attacks runs (tempest, eye_of_storm): the sky's and the rods' strikes wait meanwhile. */
    public boolean stormBusy() {
        BossAttack a = currentAttack();
        return a != null && (a.id.equals("tempest") || a.id.equals("eye_of_storm"));
    }

    // ------------------------------------------------------------------ the sky's strikes and the rods

    @Override
    protected void passiveTick(LivingEntity target) {
        if (!(level() instanceof ServerLevel)) return;
        if (tickCount % 10 == 0) refreshRods();
        tickRods();
        // From stage 2 the sky itself attacks, near every player (not while the tempest or the eye runs).
        if (phase() >= 1 && tickCount % SKY_STRIKE_EVERY == 0 && !stormBusy() && !skyCalm) {
            for (Player p : playersNear(24)) {
                Vec3 s = groundAt(p.getX() + random.nextGaussian() * 3, p.getZ() + random.nextGaussian() * 3, p.getY());
                if (s != null) skyStrike(s);
            }
        }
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
     * stage change deals no damage).
     */
    private void skyStrike(Vec3 spot) {
        Telegraph z = Telegraph.circle(spot, SKY_STRIKE_RADIUS).steady();
        telegraph(z, stageColor(), SKY_STRIKE_WARN);
        laterUnlessDead(SKY_STRIKE_WARN, () -> {
            lightningAt(spot);
            if (inScene()) return;
            for (LivingEntity e : enemiesIn(z)) hitTarget(e, SKY_STRIKE_DAMAGE);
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

    private record RodStrike(BlockPos spot, boolean rod, Telegraph zone) {}

    /** Its standing rods' tips (a GameTest hook). */
    public Set<BlockPos> rodTips() {
        return Set.copyOf(rodTips);
    }

    /** Its storm points (a GameTest hook). */
    public List<BlockPos> stormPoints() {
        return List.copyOf(stormPoints);
    }

    /** Showcase and GameTest hook: the rods (and storm points) strike {@code ticks} from now, their warning first. */
    public void strikeRodsIn(int ticks) {
        if (rodTips.isEmpty() && stormPoints.isEmpty()) return;
        rodWarned.clear();
        rodNextStrike = level().getGameTime() + ticks;
    }

    /** Game time of the next strike of the rods (a GameTest hook; 0: none). */
    public long rodNextStrike() {
        return rodNextStrike;
    }

    /** Whether the block is one of its standing rods (either block of one). */
    boolean isOwnRod(BlockPos p) {
        return rodTips.contains(p) || rodTips.contains(p.above());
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
        if (rodTips.isEmpty()) WATCHED.remove(this);
        else WATCHED.add(this);
    }

    /**
     * The rods' strike cycle (also the storm points'), in game time so it survives a reload: {@link #ROD_WARN} ticks
     * before each strike a steady warning circle round every standing rod; on the strike lightning strikes each one still
     * standing and hits everyone in its circle. A cycle whose warning time falls in the tempest or the eye, or in a
     * scene, or right after a reload (no warning shown), strikes nothing.
     */
    private void tickRods() {
        if (rodNextStrike <= 0) return;
        if (rodTips.isEmpty() && stormPoints.isEmpty() && rodWarned.isEmpty()) {
            if (tickCount % 10 == 0) rodNextStrike = 0; // every rod is down (checked after a refresh)
            return;
        }
        long now = level().getGameTime();
        if (rodWarned.isEmpty() && now >= rodNextStrike - ROD_WARN && now < rodNextStrike) {
            if (stormBusy()) {
                rodNextStrike += ROD_EVERY;
                return;
            }
            for (BlockPos tip : rodTips) warnRod(tip.below(), tip, true);
            for (BlockPos p : stormPoints) warnRod(p, p, false);
            return;
        }
        if (now < rodNextStrike) return;
        boolean points = false;
        for (RodStrike s : rodWarned) {
            if (s.rod() && !rodTips.contains(s.spot())) continue; // broken during the warning
            points |= !s.rod();
            lightningAt(s.rod() ? Vec3.atBottomCenterOf(s.spot().above()) : s.zone().origin());
            for (LivingEntity e : enemiesIn(s.zone())) hitTarget(e, ROD_DAMAGE);
        }
        if (points && --stormPointStrikes <= 0) stormPoints.clear();
        rodWarned.clear();
        rodNextStrike = now + ROD_EVERY;
    }

    private void warnRod(BlockPos base, BlockPos spot, boolean rod) {
        Telegraph z = Telegraph.circle(new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5), ROD_REACH).steady();
        telegraph(z, stageColor(), ROD_WARN);
        rodWarned.add(new RodStrike(spot.immutable(), rod, z));
    }

    /**
     * Stage 2's rods: {@link #ROD_COUNT} spots in a ring {@link #ROD_RING} blocks round the titan; each rod grows a few
     * ticks after the last, with a bolt. A spot where none fits (no free room on ground near it) or whose edit is refused
     * gets a storm point instead; one without any ground gets nothing.
     */
    private void growRods() {
        Vec3 c = position();
        double a0 = random.nextDouble() * Math.PI * 2;
        List<BlockPos> planned = new ArrayList<>();
        for (int k = 0; k < ROD_COUNT; k++) {
            double a = a0 + Math.PI * 2 * k / ROD_COUNT;
            BlockPos spot = arena().allowed() ? rodSpot(c, a, planned) : null;
            if (spot == null) {
                Vec3 g = groundAt(c.x + Math.cos(a) * ROD_RING, c.z + Math.sin(a) * ROD_RING, getY());
                if (g == null) continue;
                BlockPos at = BlockPos.containing(g.x, Math.ceil(g.y - 0.2), g.z);
                planned.add(at);
                laterUnlessDead(4 + 3 * k, () -> addStormPoint(at));
                continue;
            }
            planned.add(spot);
            laterUnlessDead(4 + 3 * k, () -> raiseRod(spot));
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
        WATCHED.add(this);
        lightningAt(Vec3.atBottomCenterOf(base.above(2)));
        playSound(SoundEvents.COPPER_PLACE, 2f, 0.6f);
    }

    /** A storm point at the ground cell {@code at} (a rod's stand-in): it strikes as a rod for {@link #ROD_FALLBACK_STRIKES} strikes. */
    private void addStormPoint(BlockPos at) {
        stormPoints.add(at.immutable());
        stormPointStrikes = ROD_FALLBACK_STRIKES;
        lightningAt(Vec3.atBottomCenterOf(at));
    }

    /**
     * Storm Titans with standing rods (server thread). A natural bolt of the thunderstorm drawn to one of their rods is
     * made visual as it joins the level ({@link RodGuard}): it would set fire to no block (a rod's top holds no fire), but
     * it would strike, burn and charge whatever stands within 3 blocks of the rod. Removed titans drop out (weakly held).
     */
    private static final Set<StormTitan> WATCHED = Collections.newSetFromMap(new WeakHashMap<>());

    /** Natural lightning on a Storm Titan's rod is visual only. */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class RodGuard {
        private RodGuard() {}

        @SubscribeEvent
        public static void onJoin(EntityJoinLevelEvent e) {
            if (WATCHED.isEmpty() || e.getLevel().isClientSide() || !(e.getEntity() instanceof LightningBolt bolt)) return;
            BlockPos strike = strikeBlock(bolt.position());
            for (StormTitan t : List.copyOf(WATCHED)) {
                if (t.isRemoved()) {
                    WATCHED.remove(t);
                } else if (t.level() == e.getLevel() && t.isOwnRod(strike)) {
                    bolt.setVisualOnly(true);
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------ stage changes, hiding, saving

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. The static fields go. Stage 2: the lightning rods
     * grow in a ring, each with a bolt. Stage 3: a ring of harmless bolts. Either starts a thunderstorm.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        for (Hazard h : staticFields) h.discard();
        staticFields.clear();
        if (phase == 1) {
            growRods();
        } else {
            Vec3 c = position();
            for (int k = 0; k < 8; k++) {
                double a = Math.PI * 2 * k / 8;
                Vec3 g = groundAt(c.x + Math.cos(a) * 7, c.z + Math.sin(a) * 7, c.y);
                if (g != null) laterUnlessDead(4 + k * 3, () -> lightningAt(g));
            }
        }
        s.setWeatherParameters(0, 6000, true, true);
    }

    /** A hidden target: the titan rides the lightning to it (a teleport, with a bolt where it left and where it lands). */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        Vec3 from = position();
        if (!teleportNear(target)) return false;
        lightningAt(from);
        lightningAt(position());
        return true;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) WATCHED.remove(this);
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
