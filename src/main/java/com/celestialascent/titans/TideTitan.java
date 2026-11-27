package com.celestialascent.titans;

import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Tide Titan (450 HP), on the 2.0 framework (docs/bosses2/LANE-NOTES-titans.md has its decisions and numbers).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: trident_throw, tidal_wave, whirlpool, riptide_lunge (gap closer: it spears forward
 *       {@link #LUNGE_DISTANCE} blocks), trident_volley (anti-air);</li>
 *   <li>stage 2 adds water_jet, bubble_prison (one creature trapped in a water bubble, {@link TideBubble}, for
 *       {@link #BUBBLE_TICKS} ticks without air; hitting the bubble pops it) and rising_tide (the arena floods). The combo
 *       riptide_rush chains trident_throw, riptide_lunge and whirlpool;</li>
 *   <li>stage 3 adds tsunami (the ultimate) and undertow (every enemy within {@link #UNDERTOW_RADIUS} blocks is pulled
 *       toward it for 2 s, then the water crashes around it).</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on its first tick) and RECOVERY.
 *
 * <p>Its arena: the tide rises, 1 block at stage 2 and 2 blocks at stage 3, at each stage change and again with
 * rising_tide once it has drained. The tide is a pool of water sources inside a reef wall of dark prismarine, both as
 * timed arena edits tagged {@link #TIDE} (and {@link #TIDE_HIGH} for the second layer) that drain after
 * {@link #TIDE_TICKS} ticks. Water only goes into open air with water-tight ground under it and water-tight blocks or the
 * reef wall beside it, so no flowing water and no new water source ever forms outside the record; the whole layer is
 * placed in one tick or not at all; and a gap in the reef wall (a player broke it, an explosion) drains the whole tide
 * on the next tick, before the water could flow out of it. Without arena edits a steady tide field slows instead (and
 * the attack's version stings too). A hidden target is dragged out of its cover by a water spout.
 */
public class TideTitan extends TitanBoss {
    // ---- the tide (arena) ----
    /** Arena-edit tags of the tide: its first layer with its reef wall, and the second layer (stage 3) with its own. */
    public static final String TIDE = "tide", TIDE_HIGH = "tide_high";
    /** Radius (blocks) of the tide around where the titan stands. */
    public static final int TIDE_RADIUS = 10;
    /** Ticks the tide stands before it drains (its timed edits end). */
    public static final int TIDE_TICKS = 600;
    /** Ticks the tide field of a refused tide (no arena edits) lasts. */
    public static final int TIDE_FALLBACK_TICKS = 200;
    /** Ticks between the first and the second layer rising. */
    public static final int TIDE_LAYER_DELAY = 6;
    /** The block of the reef wall that holds the tide in. */
    public static final BlockState REEF = Blocks.DARK_PRISMARINE.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();

    // ---- riptide lunge ----
    /** How far the lunge spears forward (blocks), at most; shorter before a wall, a drop or the home leash. */
    public static final double LUNGE_DISTANCE = 12;
    /** Ticks the lunge takes (it moves the same step every tick), its zone's half width and its reach past the body. */
    public static final int LUNGE_TICKS = 6;
    public static final double LUNGE_HALF_WIDTH = 1.5, LUNGE_REACH = 1.5;
    private static final int LUNGE_WINDUP = 12;

    // ---- bubble prison ----
    /** Ticks a creature stays trapped in the bubble (unless it is hit first), and the radius of the zone it must leave. */
    public static final int BUBBLE_TICKS = 60;
    public static final double BUBBLE_ZONE = 1.8;
    /** The bubble stings for this much every {@link #BUBBLE_PULSE} ticks while it holds. */
    public static final float BUBBLE_DAMAGE = 2;
    public static final int BUBBLE_PULSE = 20;

    // ---- undertow ----
    public static final double UNDERTOW_RADIUS = 16, UNDERTOW_CRASH = 4;
    /** Ticks of the pull; the water crashes around the titan on the last of them. */
    public static final int UNDERTOW_PULL = 36;
    /** How hard the undertow pulls each tick (blocks per tick added toward the titan). */
    public static final double UNDERTOW_SPEED = 0.16;

    // ---- other timings shared by onStart, onTick and later() ----
    // A later(k) from onImpact runs at the end of the server tick after the attack has counted that tick: the steps of a
    // wave (and the volley's arrival) need ACTIVE one tick longer than their last k, or the last one lands in RECOVERY.
    private static final int WAVE_STEPS = 12;
    private static final double WAVE_STEP = 1.1, WAVE_HALF_WIDTH = 3.0;
    private static final double WHIRL_RADIUS = 14, WHIRL_EYE = 3.5;
    private static final double JET_LENGTH = 20, JET_HALF_WIDTH = 1.3;
    /** Ticks between the jet's hits, and between the whirlpool eye's: no hit falls in the victim's damage cooldown. */
    public static final int JET_EVERY = 10, WHIRL_EVERY = 10;
    private static final int VOLLEY_FLIGHT = 5, VOLLEY_SPEARS = 3;
    private static final double VOLLEY_RANGE = 40;
    private static final int TSUNAMI_STEPS = 48;
    private static final double TSUNAMI_SPEED = 0.55, TSUNAMI_HALF_WIDTH = 10.5, TSUNAMI_BAND = 0.9;
    /** A water spout lifts a hidden target out of its cover: it needs this many free blocks above it. */
    private static final double SPOUT_ROOM = 5;

    public TideTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // It wades through its own tide as through air: water is no detour for its paths.
        setPathfindingMalus(PathType.WATER, 0f);
        setPathfindingMalus(PathType.WATER_BORDER, 0f);
    }

    @Override public Element element() { return Element.TIDE; }
    @Override public double baseMaxHealth() { return 450; }
    @Override protected ParticleOptions ambientParticle() { return ParticleTypes.DRIPPING_WATER; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Titans.BRINE_CRAWLER.get(); }

    /** A creature of the deep: it never drowns. */
    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    /** It walks through water as on land (its tide is up to its knees), and swims nowhere. */
    @Override
    public boolean isAffectedByFluids() {
        return !isInWater();
    }

    private ServerLevel sl() { return (ServerLevel) level(); }

    // ---- per-run state, set in each attack's onStart ----
    /** Where the running attack was aimed from and toward (flat), and the zone it showed. */
    private Vec3 aimFrom, aimDir;
    private Telegraph aimZone;
    /** How far the running lunge goes. */
    private double lungeLength;
    /** The bubbles it made that may still hold someone. */
    private final List<TideBubble> bubbles = new ArrayList<>();
    /** Its tridents in flight or stuck in the ground (discarded after 80 ticks, or with the titan). */
    private final List<ThrownTrident> tridents = new ArrayList<>();

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // From stage 2: a trident to open, the lunge after it, the whirlpool where the lunge ends.
        combos.add(BossCombo.of("riptide_rush", "trident_throw", "riptide_lunge", "whirlpool").phase(1).weight(10).cooldown(360).range(6, 20));
    }

    private void registerStageOne() {
        // One trident at the target (three in a fan from stage 2). Projectiles: no ground zone, the throw is the tell.
        attacks.add(BossAttack.of("trident_throw").range(4, 30).cooldown(60).weight(12)
                .windup(15).active(3).recovery(12)
                .onImpact((b, t, i) -> {
                    throwTrident(t, 0);
                    if (phase() >= 1) {
                        throwTrident(t, -12);
                        throwTrident(t, 12);
                    }
                    playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.6f);
                }));

        // A wave rolls out toward the target; its line fills, then the crest runs along it a step a tick.
        attacks.add(BossAttack.of("tidal_wave").range(0, 14).cooldown(90).weight(12)
                .windup(16).active(WAVE_STEPS + 1).recovery(12)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    Vec3 from = floor(aimFrom);
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(WAVE_STEP * WAVE_STEPS)), WAVE_HALF_WIDTH);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimFrom.add(aimDir));
                })
                .onImpact((b, t, i) -> tidalWave()));

        // A whirlpool around it: everything within its reach is drawn round and in, and its eye stings. Both are channels.
        attacks.add(BossAttack.of("whirlpool").range(0, 16).cooldown(160).weight(9)
                .windup(10).active(40).recovery(14)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimZone = Telegraph.circle(floor(aimFrom), WHIRL_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 2f, 0.6f);
                })
                .onImpact((b, t, i) -> {
                    int active = b.currentAttack().activeTicks();
                    telegraphChannel(aimZone, active);
                    telegraphChannel(Telegraph.circle(aimZone.origin(), WHIRL_EYE), active);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    whirl(k);
                }));

        // Gap closer: spears forward like a riptide trident, through whatever stands on its line.
        attacks.add(BossAttack.of("riptide_lunge").gapCloser().range(4, 20).cooldown(180).weight(8)
                .windup(LUNGE_WINDUP).active(LUNGE_TICKS + 1).recovery(16).animation("attack.water_jet")
                .when((b, t) -> isEnemy(t)) // never lunges at a target it could not hurt (creative)
                .onStart((b, t, i) -> {
                    hint("riptide_lunge");
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    lungeLength = lungeSlide();
                    Vec3 from = floor(aimFrom);
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(lungeLength + LUNGE_REACH)), LUNGE_HALF_WIDTH);
                    telegraph(aimZone);
                    playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 2f, 0.6f);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aimDir)))
                .onImpact((b, t, i) -> lunge()));

        // Anti-air: spears of water flung at a flying or perched target, which they pull down (grounded).
        attacks.add(BossAttack.of("trident_volley").antiAir().range(0, VOLLEY_RANGE).cooldown(120).weight(10)
                .windup(15).active(VOLLEY_FLIGHT + 2).recovery(12).animation("attack.trident_throw")
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    playSound(SoundEvents.TRIDENT_RETURN, 2.5f, 0.6f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.trident_volley").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> volley(t)));
    }

    private void registerStageTwo() {
        // A jet of water along a line fixed as it starts (step out of it); the line is a channel while it sprays.
        attacks.add(BossAttack.of("water_jet").phase(1).range(2, 20).cooldown(100).weight(10)
                .windup(12).active(24).recovery(12)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    Vec3 from = floor(aimFrom.add(aimDir));
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(jetLength())), JET_HALF_WIDTH);
                    telegraph(aimZone);
                    playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks()))
                .onTick((b, t, i) -> {
                    holdFacing(position().add(aimDir));
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    jet(k);
                }));

        // A water bubble round one creature: no air and a sting each second, until it is hit or its time is up.
        attacks.add(BossAttack.of("bubble_prison").phase(1).range(0, 18).cooldown(260).weight(8)
                .windup(14).active(4).recovery(16).animation("attack.water_jet")
                .when((b, t) -> isEnemy(t) && (t instanceof Player || t instanceof Mob))
                .onStart((b, t, i) -> {
                    hint("bubble_prison");
                    aimZone = Telegraph.circle(floor(t.position()), BUBBLE_ZONE);
                    telegraph(aimZone);
                    playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 2f, 0.8f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> {
                    LivingEntity victim = bubbleVictim(t, aimZone);
                    if (victim == null) {
                        playSound(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.5f, 0.6f);
                        return;
                    }
                    TideBubble bubble = TideBubble.trap(this, victim, BUBBLE_TICKS);
                    if (bubble != null) bubbles.add(bubble);
                }));

        // The tide rises again once it has drained: 1 block in stage 2, 2 in stage 3 (arena edits; a tide field without).
        attacks.add(BossAttack.of("rising_tide").phase(1).range(0, 24).cooldown(500).weight(7)
                .windup(16).active(6).recovery(18).animation("phase")
                .when((b, t) -> !hasTide())
                .onStart((b, t, i) -> {
                    hint("rising_tide");
                    aimZone = Telegraph.circle(floor(position()), TIDE_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 2.5f, 0.6f);
                })
                .onImpact((b, t, i) -> raiseTide(phase() >= 2 ? 2 : 1, false)));
    }

    private void registerStageThree() {
        // Ultimate: a wall of water rolls across the arena. Only a jump clears it (in water there is no jumping).
        attacks.add(BossAttack.of("tsunami").ultimate().phase(2).range(0, 22).cooldown(360).weight(9)
                .windup(16).active(TSUNAMI_STEPS + 1).recovery(14).animation("attack.tidal_wave")
                .onStart((b, t, i) -> {
                    hint("tsunami");
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    aimZone = tsunamiZone();
                    telegraph(aimZone);
                    playSound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 3f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimFrom.add(aimDir));
                })
                .onImpact((b, t, i) -> tsunami()));

        // Everything within its reach is dragged toward it for 2 s; then the water crashes down around it.
        attacks.add(BossAttack.of("undertow").phase(2).range(4, UNDERTOW_RADIUS).cooldown(220).weight(9)
                .windup(16).active(UNDERTOW_PULL + 4).recovery(16).animation("attack.whirlpool")
                .onStart((b, t, i) -> {
                    hint("undertow");
                    aimFrom = position();
                    aimZone = Telegraph.circle(floor(aimFrom), UNDERTOW_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, UNDERTOW_PULL);
                    Telegraph crash = Telegraph.circle(aimZone.origin(), UNDERTOW_CRASH);
                    telegraph(crash, stageColor(), UNDERTOW_PULL);
                    Vec3 centre = aimFrom;
                    later(UNDERTOW_PULL, () -> undertowCrash(crash, centre));
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    if (k < UNDERTOW_PULL) undertowPull(k);
                }));
    }

    // ------------------------------------------------------------------ attack parts

    private void throwTrident(LivingEntity target, double spreadDeg) {
        Vec3 hand = front(0.8, 0.75).add(Vec3.directionFromRotation(0, getYRot() + 90).scale(1.1));
        ThrownTrident tr = new ThrownTrident(level(), this, new ItemStack(Items.TRIDENT));
        tr.setPos(hand.x, hand.y, hand.z);
        tr.pickup = AbstractArrow.Pickup.DISALLOWED;
        Vec3 aim = target.getEyePosition().subtract(hand);
        double yaw = Math.atan2(aim.z, aim.x) + Math.toRadians(spreadDeg);
        double flat = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        tr.shoot(Math.cos(yaw) * flat, aim.y + flat * 0.08, Math.sin(yaw) * flat, 2.4f, 1.0f);
        level().addFreshEntity(tr);
        tridents.removeIf(ThrownTrident::isRemoved);
        tridents.add(tr);
        laterUnlessDead(80, tr::discard); // cleanup; a dead or removed titan's go in remove()
    }

    /**
     * The tidal wave's crest: step k rolls over its stretch of the line {@code k} ticks after the impact (step 0 now),
     * each enemy hit once and swept along. The later steps come through later(), so a cut attack stops its wave, and a
     * zone over the stretch still to come fills with the crest.
     */
    private void tidalWave() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir, start = aimZone.origin();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        telegraph(Telegraph.line(start.add(dir.scale(WAVE_STEP)), start.add(dir.scale(WAVE_STEP * WAVE_STEPS)), WAVE_HALF_WIDTH),
                stageColor(), WAVE_STEPS - 1);
        playSound(SoundEvents.GENERIC_SPLASH, 2f, 0.5f);
        for (int k = 0; k < WAVE_STEPS; k++) {
            int step = k;
            Runnable crest = () -> {
                Vec3 a = start.add(dir.scale(step * WAVE_STEP)), b = a.add(dir.scale(WAVE_STEP));
                for (int s = -3; s <= 3; s++) {
                    Vec3 p = ground(b.x + side.x * s * 0.9, b.z + side.z * s * 0.9, start.y);
                    sl().sendParticles(ParticleTypes.SPLASH, p.x, p.y + 0.6, p.z, 4, 0.3, 0.4, 0.3, 0.3);
                    if (s % 2 == 0) Fx.spike(sl(), p, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), 0.9f, 1.4f, 0, 2, 6, false);
                }
                for (LivingEntity e : enemiesIn(Telegraph.line(a, b, WAVE_HALF_WIDTH))) {
                    if (!hit.add(e.getUUID())) continue;
                    hitTarget(e, 9);
                    e.push(dir.x * 1.6, 0.55, dir.z * 1.6);
                    e.hurtMarked = true;
                    e.clearFire();
                }
            };
            if (step == 0) crest.run();
            else later(step, crest);
        }
    }

    /** One tick of the whirlpool, {@code k} ticks after its impact: the pull, and the eye's sting every 10 ticks. */
    private void whirl(int k) {
        Vec3 c = aimFrom;
        double r = 2 + (k % 20) * 0.6;
        for (int n = 0; n < 4; n++) {
            double a = (k * 0.35) + n * Math.PI / 2;
            sl().sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
            sl().sendParticles(ParticleTypes.SPLASH, c.x + Math.cos(a) * r, c.y + 0.5, c.z + Math.sin(a) * r, 2, 0.1, 0.1, 0.1, 0);
        }
        Telegraph eye = Telegraph.circle(aimZone.origin(), WHIRL_EYE);
        for (LivingEntity e : enemiesIn(aimZone)) {
            Vec3 pull = c.subtract(e.position());
            pull = new Vec3(pull.x, 0, pull.z);
            double d = pull.length();
            if (d < 0.5) continue;
            Vec3 tangent = new Vec3(-pull.z, 0, pull.x).normalize().scale(0.06);
            Vec3 v = pull.normalize().scale(0.11).add(tangent);
            e.push(v.x, 0, v.z);
            e.hurtMarked = true;
        }
        if (k % WHIRL_EVERY == 0) {
            for (LivingEntity e : enemiesIn(eye)) hitTarget(e, 4);
        }
        if (k % 15 == 0) playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2f, 0.7f);
    }

    /**
     * How far the lunge spears along {@link #aimDir}: {@link #LUNGE_DISTANCE} at most, and only as far as the titan fits
     * (no wall, no step higher than it climbs, no drop of more than two blocks, ground under it) and stays within
     * {@link CelestialBoss#HOME_LEASH} (less a margin) of home, where the anti-cheese would pull it back.
     */
    private double lungeSlide() {
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4, len = 0;
        for (double d = 0.5; d <= LUNGE_DISTANCE + 1e-6; d += 0.5) {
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
     * The lunge: the titan moves the same step every tick of ACTIVE (blocked by walls, up steps, no momentum after), and
     * whatever its body and trident sweep over in that tick, inside the zone it showed, is hit once and flung aside.
     * The steps after the first come through later(): a cut lunge stops where it is.
     */
    private void lunge() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir;
        Telegraph zone = aimZone;
        double step = lungeLength / LUNGE_TICKS;
        playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2f, 0.7f);
        for (int k = 0; k < LUNGE_TICKS; k++) {
            Runnable r = () -> lungeStep(dir, step, zone, hit);
            if (k == 0) r.run();
            else later(k, r);
        }
    }

    private void lungeStep(Vec3 dir, double step, Telegraph zone, Set<UUID> hit) {
        Vec3 before = position();
        if (step > 0) move(MoverType.SELF, new Vec3(dir.x * step, 0, dir.z * step));
        Vec3 now = position();
        Vec3 a = floor(before), b = floor(now).add(dir.scale(LUNGE_REACH));
        Telegraph swept = Telegraph.line(new Vec3(a.x, a.y, a.z), new Vec3(b.x, a.y, b.z), LUNGE_HALF_WIDTH);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        for (LivingEntity e : enemiesIn(swept)) {
            if (!zone.contains(e.position()) || !hit.add(e.getUUID())) continue;
            hitTarget(e, 10);
            double s = e.position().subtract(now).dot(side) >= 0 ? 1 : -1;
            e.push(side.x * s * 0.9 + dir.x * 0.4, 0.45, side.z * s * 0.9 + dir.z * 0.4);
            e.hurtMarked = true;
        }
        Vec3 c = position();
        sl().sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.8, c.z, 10, 0.8, 0.5, 0.8, 0.2);
        sl().sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y + 1.5, c.z, 4, 0.6, 0.6, 0.6, 0.05);
    }

    /** A target the volley answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /** The volley: spears fly to the target and pull it down when they arrive, if it is still in reach and sight. */
    private void volley(LivingEntity t) {
        // From in front of its throwing hand (the clip holds the trident out there), clear of the body.
        Vec3 from = front(2.0, 0.75).add(Vec3.directionFromRotation(0, getYRot() + 90).scale(0.9));
        Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0);
        for (int k = 0; k < VOLLEY_SPEARS; k++) {
            Vec3 jitter = new Vec3(random.nextGaussian() * 0.5, random.nextGaussian() * 0.3, random.nextGaussian() * 0.5);
            Fx.fly(sl(), from.add(jitter.scale(0.4)), to.add(jitter), Blocks.PRISMARINE.defaultBlockState(), 0.18f, 1.8f, VOLLEY_FLIGHT);
        }
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.5f);
        later(VOLLEY_FLIGHT, () -> {
            if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > VOLLEY_RANGE || !hasLineOfSight(t)) return;
            hitTarget(t, 8);
            BossAi.groundTarget(this, t);
            sl().sendParticles(ParticleTypes.SPLASH, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 16, 0.4, 0.4, 0.4, 0.2);
            playSound(SoundEvents.TRIDENT_HIT, 1.5f, 0.8f);
        });
    }

    /**
     * How long the jet is: {@link #JET_LENGTH}, or to the first wall on its way, as it is drawn: from the trident down to a
     * block above the ground at its far end (a low step in front of the titan does not cut it).
     */
    private double jetLength() {
        Vec3 from = front(1.5, 0.7);
        Vec3 far = floor(aimFrom.add(aimDir.scale(JET_LENGTH + 1))).add(0, 1.0, 0);
        HitResult r = level().clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = r.getType() == HitResult.Type.MISS ? far : r.getLocation();
        double d = Math.hypot(end.x - aimFrom.x, end.z - aimFrom.z);
        return Mth.clamp(d - 1.5, 1, JET_LENGTH);
    }

    /**
     * One tick of the jet, {@code k} ticks after its impact: the spray along its line, a hit every {@link #JET_EVERY}
     * ticks (1.x hit every 4, but a player ignores a hit no stronger than the last for 10 ticks: two of three were lost).
     */
    private void jet(int k) {
        Vec3 from = front(1.5, 0.7);
        Vec3 end = aimZone.origin().add(aimDir.scale(aimZone.length())).add(0, 1.0, 0);
        Fx.line(sl(), ParticleTypes.SPLASH, from, end, 0.6);
        Fx.line(sl(), ParticleTypes.BUBBLE_POP, from, end, 1.2);
        if (k % JET_EVERY == 0) {
            for (LivingEntity e : enemiesIn(aimZone)) {
                hitTarget(e, 3.5f);
                e.push(aimDir.x * 0.6, 0.15, aimDir.z * 0.6);
                e.hurtMarked = true;
            }
        }
        if (k % 6 == 0) playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5f, 0.6f);
    }

    /** The bubble's catch: the target if it is still in the zone, else the nearest player there, else the nearest creature. */
    private LivingEntity bubbleVictim(LivingEntity target, Telegraph zone) {
        if (zone == null) return null;
        if (target != null && target.isAlive() && isEnemy(target) && (target instanceof Player || target instanceof Mob)
                && zone.contains(target.position())) return target;
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : enemiesIn(zone)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            double score = e.distanceToSqr(zone.origin()) + (e instanceof Player ? 0 : 1000);
            if (score < bestScore) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    /** The bubbles that still hold someone (a GameTest hook). */
    public List<TideBubble> bubbles() {
        bubbles.removeIf(TideBubble::isRemoved);
        return List.copyOf(bubbles);
    }

    /** Every bubble lets its creature go (a stage change, the titan gone). */
    private void popBubbles() {
        for (TideBubble b : bubbles) b.pop();
        bubbles.clear();
    }

    /** The tsunami's band: its whole path, as wide as the wave. */
    private Telegraph tsunamiZone() {
        Vec3 from = floor(aimFrom);
        return Telegraph.line(from, from.add(aimDir.scale(TSUNAMI_SPEED * TSUNAMI_STEPS)), TSUNAMI_HALF_WIDTH);
    }

    /**
     * The tsunami rolls: a zone over its path fills with its front, and each tick of ACTIVE the wall of water hits (once)
     * every enemy at its front that is not in the air: in water there is no jumping over it. Through later(), so a cut
     * ultimate rolls no further; each hit lands as ultimate damage.
     */
    private void tsunami() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir, origin = aimZone.origin();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        telegraph(aimZone, stageColor(), TSUNAMI_STEPS);
        for (int k = 0; k < TSUNAMI_STEPS; k++) {
            int step = k;
            Runnable roll = () -> {
                double dist = step * TSUNAMI_SPEED;
                Vec3 front = origin.add(dir.scale(dist));
                for (int s = -10; s <= 10; s += 2) {
                    Vec3 q = ground(front.x + side.x * s, front.z + side.z * s, origin.y);
                    sl().sendParticles(ParticleTypes.SPLASH, q.x, q.y + 0.6, q.z, 3, 0.4, 0.5, 0.4, 0.1);
                    if ((s + step) % 4 == 0) sl().sendParticles(ParticleTypes.FALLING_WATER, q.x, q.y + 1.4, q.z, 2, 0.3, 0.2, 0.3, 0);
                }
                Telegraph band = Telegraph.line(origin.add(dir.scale(Math.max(0, dist - TSUNAMI_BAND))), front.add(dir.scale(TSUNAMI_BAND)), TSUNAMI_HALF_WIDTH);
                asUltimate(() -> {
                    for (LivingEntity e : enemiesIn(band)) {
                        boolean low = e.onGround() || BossAi.heightAboveGround(e) < 0.8; // in water: 0, no jumping
                        if (!low || !hit.add(e.getUUID())) continue;
                        hitTarget(e, 12);
                        e.push(dir.x * 1.8, 0.55, dir.z * 1.8);
                        e.hurtMarked = true;
                        e.setAirSupply(Math.max(0, e.getAirSupply() - 100));
                    }
                });
                // The wall of water itself: blue glass rising and sinking along the front, every other tick.
                if (step % 2 == 0) {
                    for (int s = -10; s <= 10; s += 2) {
                        Vec3 q = ground(front.x + side.x * s, front.z + side.z * s, origin.y);
                        Fx.spike(sl(), q, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), 1.7f, 2.4f + random.nextFloat() * 0.6f, 0, 2, 7, false);
                    }
                }
                if (step % 6 == 0) playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2f, 0.5f);
            };
            if (step == 0) roll.run();
            else later(step, roll);
        }
    }

    /** One tick of the undertow's pull, {@code k} ticks after its impact: everything in its reach drawn toward it. */
    private void undertowPull(int k) {
        Vec3 c = aimFrom;
        for (LivingEntity e : enemiesIn(aimZone)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            Vec3 to = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            if (to.lengthSqr() < 1.5 * 1.5) continue;
            Vec3 v = to.normalize().scale(UNDERTOW_SPEED);
            e.push(v.x, 0, v.z);
            e.hurtMarked = true;
        }
        if (k % 3 == 0) {
            double r = UNDERTOW_RADIUS * (1 - (double) k / UNDERTOW_PULL);
            Fx.ring(sl(), ParticleTypes.SPLASH, aimZone.origin(), Math.max(1.5, r), 24, 0.3);
        }
        if (k % 10 == 0) playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2f, 0.5f);
    }

    /** The undertow's end: the water crashes down round the titan, hitting and throwing out everything in its circle. */
    private void undertowCrash(Telegraph crash, Vec3 c) {
        for (LivingEntity e : enemiesIn(crash)) {
            hitTarget(e, 10);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            e.push(away.x * 1.1, 0.45, away.z * 1.1);
            e.hurtMarked = true;
        }
        sl().sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.6, c.z, 40, UNDERTOW_CRASH * 0.6, 0.4, UNDERTOW_CRASH * 0.6, 0.4);
        sl().sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y + 1, c.z, 16, 2, 0.6, 2, 0.1);
        playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.4f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.4f);
    }

    // ------------------------------------------------------------------ the tide (arena)

    /** The standing tide's reef wall (kept in memory, found again from the saved record after a reload). */
    private final List<BlockPos> tideReef = new ArrayList<>();
    /** The first layer's water, the floor the second layer may stand on. */
    private final Set<BlockPos> tideWater = new HashSet<>();
    /** Whether the reef wall has been looked up from the saved record since this titan was loaded. */
    private boolean tideScanned;
    /** Game time the standing tide drains (0 when unknown or none). */
    private long tideUntil;

    /** Whether its tide stands now (its reef wall does). */
    public boolean hasTide() {
        if (!tideScanned) scanTide();
        return !tideReef.isEmpty();
    }

    /** The standing tide's reef wall (a GameTest hook). */
    public List<BlockPos> tideReef() {
        if (!tideScanned) scanTide();
        return List.copyOf(tideReef);
    }

    /**
     * Raises the tide around where the titan stands: the first layer now, the second ({@code height} 2) a few ticks
     * later, each with its reef wall, all draining {@link #TIDE_TICKS} ticks from now. A tide still standing drains first
     * (in the same tick, so its water flows nowhere). If the first layer is refused (arena changes off, mob griefing,
     * a claim, another boss's edit, lava near), a tide field stands in for it instead: it slows, and for the attack's
     * tide ({@code stageChange} false) it stings too. A refused second layer leaves the first as it is.
     *
     * @return true if the tide rose
     */
    private boolean raiseTide(int height, boolean stageChange) {
        if (!(level() instanceof ServerLevel)) return false;
        drainTide();
        Vec3 ground = floor(position());
        int gy = Mth.ceil(ground.y - 0.01);
        BlockPos centre = BlockPos.containing(getX(), gy, getZ());
        long until = level().getGameTime() + TIDE_TICKS;
        if (!arena().allowed() || !fillLayer(centre, gy, TIDE, until, p -> false)) {
            tideField(ground, stageChange);
            return false;
        }
        tideUntil = until;
        playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.5f);
        playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 3f, 0.6f);
        if (height > 1) {
            Set<BlockPos> below = Set.copyOf(tideWater);
            laterUnlessDead(TIDE_LAYER_DELAY, () -> {
                if (tideUntil == until && hasTide()) fillLayer(centre, gy + 1, TIDE_HIGH, until, below::contains);
            });
        }
        return true;
    }

    /**
     * One layer of the tide at height {@code y}: plans its water and its reef wall ({@link #planLayer}), then places the
     * wall and the water as timed edits tagged {@code tag}, all in this tick. If any edit is refused, every edit of this
     * layer is taken back at once (no water was ever left to flow) and it returns false.
     */
    private boolean fillLayer(BlockPos centre, int y, String tag, long until, Predicate<BlockPos> ourWaterBelow) {
        Set<BlockPos> water = new LinkedHashSet<>(), reef = new LinkedHashSet<>();
        planLayer(centre, y, ourWaterBelow, water, reef);
        if (water.isEmpty()) return false;
        ArenaEdits.Group group = arena().group(tag, until);
        boolean ok = true;
        for (BlockPos p : reef) {
            if (!(ok = group.set(p, REEF))) break;
        }
        if (ok) {
            for (BlockPos p : water) {
                if (!(ok = group.set(p, WATER))) break;
            }
        }
        if (!ok) {
            arena().expire(tag);
            return false;
        }
        tideReef.addAll(reef);
        if (tag.equals(TIDE)) tideWater.addAll(water);
        Vec3 c = Vec3.atBottomCenterOf(centre);
        sl().sendParticles(ParticleTypes.SPLASH, c.x, y + 0.9, c.z, 60, TIDE_RADIUS * 0.5, 0.2, TIDE_RADIUS * 0.5, 0.2);
        return true;
    }

    /**
     * Plans one layer of the tide at height {@code y} within {@link #TIDE_RADIUS} of {@code centre}: its water (open
     * cells, or cells with something light in them that water would wash away, with a water-tight floor or the layer
     * below's water under them) and its reef wall (every neighbour of the water that water could flow into, where an
     * edit can go). Water that would border something it could flow into but no edit may replace (a banner, a fluid)
     * is left out, and its cell becomes reef in turn, until the pool is closed all round: no water ever flows, and no
     * cell outside it ever borders two of its sources.
     */
    private void planLayer(BlockPos centre, int y, Predicate<BlockPos> ourWaterBelow, Set<BlockPos> water, Set<BlockPos> reef) {
        Level level = level();
        int r = TIDE_RADIUS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r + r) continue; // a radius of r + 1/2: no lone cell at the four points
                BlockPos p = new BlockPos(centre.getX() + dx, y, centre.getZ() + dz);
                if (!editable(level, p) || level.getBlockState(p.above()).getBlock() instanceof Fallable) continue; // sand would fall into water
                BlockPos below = p.below();
                if (ourWaterBelow.test(below) || waterTight(level, below, level.getBlockState(below))) water.add(p);
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var it = water.iterator(); it.hasNext(); ) {
                BlockPos p = it.next();
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos n = p.relative(d);
                    if (water.contains(n)) continue;
                    if (!level.isLoaded(n) || (!waterTight(level, n, level.getBlockState(n)) && !editable(level, n))) {
                        it.remove();
                        changed = true;
                        break;
                    }
                }
            }
        }
        for (BlockPos p : water) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (!water.contains(n) && !waterTight(level, n, level.getBlockState(n))) reef.add(n); // editable (above)
            }
        }
    }

    /**
     * Whether flowing water can never enter this block (vanilla's rule, FlowingFluid#canHoldFluid, turned round): a
     * solid block, a waterloggable one (flowing water never waterlogs), a door, sign, ladder, sugar cane or portal. A
     * block holding a fluid counts as open: water must never meet water or lava the titan did not place.
     */
    static boolean waterTight(Level level, BlockPos pos, BlockState s) {
        if (!s.getFluidState().isEmpty()) return false;
        Block b = s.getBlock();
        if (b instanceof LiquidBlockContainer c) return !c.canPlaceLiquid(null, level, pos, s, Fluids.FLOWING_WATER);
        if (b instanceof DoorBlock || s.is(BlockTags.SIGNS) || s.is(Blocks.LADDER) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.BUBBLE_COLUMN)
                || s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY) || s.is(Blocks.STRUCTURE_VOID)) return true;
        return s.blocksMotion();
    }

    /**
     * Whether the tide may put water or its reef wall here: loaded, within {@link ArenaEdits#RADIUS} of home, not
     * water-tight, no fluid, no block entity, not part of a two-block thing, not protected, breakable (what
     * {@link ArenaEdits#set} would accept; it still has the last word).
     */
    private boolean editable(Level level, BlockPos pos) {
        if (!level.isLoaded(pos) || !ArenaEdits.withinReach(home(), pos)) return false;
        BlockState s = level.getBlockState(pos);
        return !waterTight(level, pos, s) && s.getFluidState().isEmpty() && !s.hasBlockEntity()
                && !s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !s.hasProperty(BlockStateProperties.BED_PART)
                && !s.is(ArenaEdits.PROTECTED) && s.getDestroySpeed(level, pos) >= 0;
    }

    /** The tide drains now: both layers, water and reef wall, in one tick. */
    private void drainTide() {
        if (!(level() instanceof ServerLevel)) return;
        arena().expire(TIDE_HIGH);
        arena().expire(TIDE);
        tideReef.clear();
        tideWater.clear();
        tideUntil = 0;
        tideScanned = true;
    }

    /** Finds a standing tide's reef wall and water in the saved record (after a reload). */
    private void scanTide() {
        tideScanned = true;
        if (!(level() instanceof ServerLevel)) return;
        tideReef.clear();
        tideWater.clear();
        for (String tag : new String[]{TIDE, TIDE_HIGH}) {
            for (BlockPos p : arena().positions(tag)) {
                BlockState s = level().getBlockState(p);
                if (s.is(REEF.getBlock())) tideReef.add(p);
                else if (tag.equals(TIDE) && s.getFluidState().isSource()) tideWater.add(p);
            }
        }
    }

    /**
     * Every tick: a gap in the reef wall (a player broke it, an explosion; the tide draining by itself as well) drains
     * the whole tide at once, before the water could flow out of it (water first moves 5 ticks after a change beside it).
     */
    private void tickTide() {
        if (!tideScanned) scanTide();
        if (tideReef.isEmpty()) return;
        for (BlockPos p : tideReef) {
            if (level().isLoaded(p) && !level().getBlockState(p).is(REEF.getBlock())) {
                drainTide();
                return;
            }
        }
    }

    /** The stand-in for a refused tide: a steady field that slows (wading), and for the attack's tide stings too. */
    private void tideField(Vec3 centre, boolean stageChange) {
        Telegraph area = Telegraph.circle(centre, TIDE_RADIUS);
        if (stageChange) {
            Hazard.start(this, area, TIDE_FALLBACK_TICKS, 20, this::wade); // no damage at a stage change
        } else {
            Hazard.start(this, area, TIDE_FALLBACK_TICKS, 20, e -> {
                hitTarget(e, 2);
                wade(e);
            });
        }
    }

    private void wade(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1), this);
    }

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. Bubbles let their creatures go, a standing tide
     * drains at once (its minions come out on dry ground), and a third of the way into the scene the tide rises round
     * the titan: 1 block for stage 2, 2 for stage 3.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        popBubbles();
        drainTide();
        int height = phase >= 2 ? 2 : 1;
        laterUnlessDead(Math.max(4, sceneTicksLeft() * 2 / 7), () -> raiseTide(height, true));
        Vec3 c = position();
        s.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 1, c.z, 40, 2, 1, 2, 0.3);
        playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 2f, 0.8f);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && !isRemoved()) tickTide();
    }

    /** Its bubbles and tridents go with it (discarded, killed, or the death scene over). */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            popBubbles();
            for (ThrownTrident tr : tridents) tr.discard();
            tridents.clear();
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------ AI rules

    /**
     * A target hiding behind cover: a water spout under it lifts it out and throws it toward the titan. Under a roof
     * (no room above it) the titan teleports next to it instead.
     */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        if (!(level() instanceof ServerLevel s) || !isEnemy(target)) return teleportNear(target);
        if (!level().noCollision(target, target.getBoundingBox().expandTowards(0, SPOUT_ROOM, 0))) return teleportNear(target);
        Vec3 in = new Vec3(getX() - target.getX(), 0, getZ() - target.getZ());
        in = in.lengthSqr() < 1e-6 ? Vec3.ZERO : in.normalize();
        target.resetFallDistance();
        target.setDeltaMovement(in.x * 0.55, 1.05, in.z * 0.55);
        target.hasImpulse = true;
        target.hurtMarked = true;
        s.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + 0.3, target.getZ(), 30, 0.4, 0.3, 0.4, 0.4);
        s.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, target.getX(), target.getY() + 0.5, target.getZ(), 20, 0.3, 1.2, 0.3, 0.2);
        playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 2f, 0.6f);
        if (target instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.celestialascent.hint.tide_spout").withColor(stageColor()), true);
        }
        return true;
    }
}
