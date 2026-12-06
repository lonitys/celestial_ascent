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
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayDeque;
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
 * {@link #TIDE_TICKS} ticks. Water only goes into air or low plants ({@link #WASHABLE}), with a floor no water gets
 * into under it and, beside it, the reef wall or blocks no water comes into, not even as a new source (a waterloggable
 * block counts as open: {@link #sideTight}); so no flowing water and no new water source ever forms outside the record.
 * The whole layer is placed in one tick or not at all; not near lava, not where it would freeze, and never a wall
 * block into a creature. The titan watches the tide every tick: when something it rests on goes (its reef wall, the
 * floor, a wall beside it), the whole tide drains on the next tick, before water could flow out; with the titan away
 * (its chunk out of reach, on its way to unloading) the level goes on watching it ({@link #ORPHANS}). Without arena
 * edits a steady tide field slows instead (and the
 * attack's version stings too). A hidden target is dragged out of its cover by a water spout. The whirlpool's pull goes
 * through {@code SafePush.walkablePull} (walkable on land, ice, in water and in the air), the undertow's through
 * {@code SafePush.sprintablePull} (one to sprint out of: on land it draws a walker in and lets a sprinter go; on ice, in
 * water and in the air it settles below a sprinter's push there).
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
    /** Ticks of the pull (2 s); the water crashes around the titan on the last of them. */
    public static final int UNDERTOW_PULL = 40;
    /**
     * How hard the undertow pulls each tick on land (blocks per tick added toward the titan), given to every victim
     * through {@link SafePush#sprintablePull} (trap 10): it is one to sprint out of, not to walk out of. The server keeps
     * its own copy of a player's velocity, which only the pull and friction change (it never hears the player's input),
     * so a pull settles at pull x f/(1 - f) and the player's own push counts for one tick only. On land (f 0.546) it
     * settles at 0.108: below a sprinting player's own 0.127 a tick (it gets away, about 0.9 blocks over the 2 s), above a
     * walking one's 0.098 (drawn in slowly, about 0.3 blocks); standing still is drawn in about 4.2 blocks. On ice, in
     * water and in the air sprintablePull cuts it so it settles at 0.9 of a sprinter's own push there (phase 3 step B;
     * before, it was the land pull on ice and in the air, and a tenth of it in water, which still settled at 0.081
     * against a sprint-swimmer's 0.0196): in the tide (0.0176 settled) a sprint-swimmer gets away (about 0.2 blocks), a
     * wader too (a swim pushes 0.0196 sprinting or not), standing still is drawn in about 0.6; on packed ice (0.026
     * against a sprint of 0.029 and a walk of 0.0225) and in the air (0.023 against 0.0255 and 0.0196) only the sprinter
     * is sure to get away. (Worked out from vanilla's movement code: test players have no physics, so confirm by hand in
     * a real client.)
     */
    public static final double UNDERTOW_SPEED = 0.09;

    // ---- waves in the tide ----
    /**
     * Ticks a wave keeps trying a victim whose hit its damage cooldown swallowed (vanilla's 10): the crest passes a
     * standing player in a few ticks (the tsunami's in 3 to 5, BALANCE.md Task 26), so it also tries the stretch it
     * rolled over in the last this many ticks.
     */
    public static final int RETRY_TICKS = 10;
    /**
     * Feet this high over the ground (or the floor, under water) clear the tsunami: a jump, or swimming up. B1 balance:
     * the largest value at which a held jump clears at every phase of the crest's pass
     * ({@code BalanceTests.tsunamiCanBeJumpedAtAnyPhase}): vanilla's arc is this high on 10 of its 12 ticks, the two
     * low ones (its last tick in the air and the landing) come together, and the crest passes in at least 3 steps.
     */
    public static final double TSUNAMI_JUMP = 0.4;
    /**
     * Roll steps of the tsunami after its front has reached the zone's end ({@link #TSUNAMI_STEPS}): the front stays
     * there ({@code Fx2Hits.waveFront} clamps) while the wave begins to break, so the zone's last 0.2 blocks get a crest
     * pass of 3 steps like the rest of it (without it 2, the run ended on the tick the front arrived; a held jump was
     * caught there at 1 of its 12 phases). It runs through later() a tick after the roll's last step, past the attack's
     * ACTIVE (in its RECOVERY, where that step already runs), a tick after the zone's warning ends, while the wave is
     * still drawn there, breaking; like any later(), it is dropped if the attack has ended early by then
     * ({@code endedEarly}: a stagger on that very tick too). The attack's windows, the clip's timings and the zone's
     * fill are unchanged. Its break has only begun (1/20 of {@code Fx2Hits.WAVE_BREAK}), the reach takes the higher
     * crest of the step's start and end, and a player on the ground is within {@code Fx2Hits.WAVE_HIT_MARGIN} of any
     * crest: it is still reached there.
     */
    public static final int TSUNAMI_SETTLE = 1;

    // ---- other timings shared by onStart, onTick and later() ----
    // A later(k) from onImpact runs at the end of the server tick after the attack has counted that tick: the steps of a
    // wave (and the volley's arrival) need ACTIVE one tick longer than their last k, or the last one lands in RECOVERY.
    private static final int WAVE_STEPS = 12;
    private static final double WAVE_STEP = 1.1, WAVE_HALF_WIDTH = 3.0;
    private static final double WHIRL_RADIUS = 14, WHIRL_EYE = 3.5;
    /**
     * How hard the whirlpool draws in and round each tick on land (blocks per tick, toward its middle and sideways), each
     * given to every victim through {@link SafePush#walkablePull} (trap 10). The draw is just under walkablePull's land
     * cap (0.0733; the 1.x draw of 0.09 was over it): it settles at 0.088 against a walking player's own 0.098, so a
     * walker gets out, slowly (about 0.4 blocks over the 2 s), a sprinter at 0.127 easily, and one standing still is
     * drawn in about 3 blocks. On ice, in water and in the air walkablePull cuts both so they settle at 0.9 of the
     * victim's own push there: walking or swimming out always gets away. The spin (0.072 settled on land) carries a
     * victim round, never in.
     */
    private static final double WHIRL_PULL = 0.073, WHIRL_SPIN = 0.06;
    /** Ticks the drawn whirlpool takes to close after its channel (into the recovery). */
    private static final int WHIRL_CLOSE = 8;
    private static final double JET_LENGTH = 20, JET_HALF_WIDTH = 1.3;
    /** Ticks between the jet's hits, and between the whirlpool eye's: no hit falls in the victim's damage cooldown. */
    public static final int JET_EVERY = 10, WHIRL_EVERY = 10;
    private static final int VOLLEY_FLIGHT = 5, VOLLEY_SPEARS = 3;
    private static final double VOLLEY_RANGE = 40;
    /** The tsunami's roll steps while its front crosses the zone (its ACTIVE is one longer). */
    public static final int TSUNAMI_STEPS = 48;
    /** The tsunami's hit, the titan's hardest; the one-shot cap's test strikes with it. */
    public static final float TSUNAMI_DAMAGE = 12;
    private static final double TSUNAMI_SPEED = 0.55, TSUNAMI_HALF_WIDTH = 10.5, TSUNAMI_BAND = 0.9;
    /** A water spout lifts a hidden target out of its cover: it needs this many free blocks above it. */
    private static final double SPOUT_ROOM = 5;

    // ---- real effects (Fx 2.0, stage c) ----
    /**
     * Crest heights (blocks over the water's surface where it starts, or the ground): the tidal wave's, and the tsunami's
     * wall of water. Their hits reach as high as the crest drawn at each lane ({@code Fx2Hits.waveHits}).
     */
    public static final double WAVE_HEIGHT = 3.2, TSUNAMI_HEIGHT = 6.5;
    /** The jet's drawn radius at the trident and where it lands (its hit reaches {@link #JET_SPRAY} round it). */
    public static final double JET_RADIUS = 0.42, JET_END_RADIUS = 0.8;
    /**
     * The jet's tube runs this many ticks longer than its hits on each side: its head takes that long to land (its spec's
     * own extend, {@code Fx2Hits.tubeExtendTicks}, worked out from the spec; the jet leaves that long before the impact)
     * and its tail that long to follow after the last hit.
     */
    public static final int JET_LEAD = 8;
    /** How high the jet arcs over its straight line (blocks): a stream thrown, not a pipe. */
    public static final double JET_ARC = 0.8;
    /**
     * How far round the jet's drawn water its hit reaches (blocks): the spray it sheds onto the line under it. With the
     * drawn radius (0.42 at the trident to 0.8) it reaches 1.8 near the trident, where the jet's axis stands 2.9 high over
     * the zone's start: a player at the zone's side there has the head 1.73 from the axis, so the whole zone is hit up to
     * head height while the jet stands, as the zone shows.
     */
    public static final double JET_SPRAY = 1.4;
    /** Ticks between the splash rings where the jet lands. */
    private static final int JET_SPLASH_EVERY = 6;
    /**
     * The tsunami's pre-roll (ticks): its wave starts that far back along its path, out of sight behind the titan, so its
     * foot reaches the titan on the impact with its face already standing steep and curls as it crosses the zone (the wave
     * curls by how far along its path it has come); its foot crosses the zone at the same speed and on the same ticks.
     * Its path is {@code TSUNAMI_SPEED * TSUNAMI_PREROLL} blocks longer behind the titan.
     */
    public static final int TSUNAMI_PREROLL = 36;
    /** The undertow's waves: how many run in from its rim, their half width and their height. */
    public static final int UNDERTOW_WAVES = 5;
    private static final double UNDERTOW_WAVE_HALF = 4.0, UNDERTOW_WAVE_HEIGHT = 1.9;
    /** Ticks the risen tide's surface (an animated pool over its water) shows before it settles into the real water. */
    public static final int TIDE_SURFACE_TICKS = 60;
    /** The stage-3 sea storm: rain over the arena while the titan fights in stage 3, renewed when it runs out. */
    public static final int STORM_TICKS = 1200;
    /** The storm round the fight: as wide as a volume may be (the guide's 32), centred where the titan fights. */
    public static final double STORM_RADIUS = 32, STORM_HEIGHT = 16;
    /** How thick the sea storm's rain falls (its material's own times this): a squall the titan stays readable through, also at night. */
    public static final double STORM_DENSITY = 0.5;
    /** The storm moves with the fight: re-centred (already full) once the titan is this far from its middle. */
    public static final double STORM_MOVE = 10;
    /** Renewed this many ticks before it would end (before its fade): the new one starts already full, the old fades out. */
    private static final int STORM_RENEW = 40, STORM_FULL = 12;
    /** Its ambient accents (a drip of water off its body) every this many ticks, outside scenes. */
    public static final int ACCENT_EVERY = 24;

    public TideTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // It wades through its own tide as through air: water is no detour for its paths.
        setPathfindingMalus(PathType.WATER, 0f);
        setPathfindingMalus(PathType.WATER_BORDER, 0f);
    }

    @Override public Element element() { return Element.TIDE; }
    @Override public double baseMaxHealth() { return 450; }
    /** No ambient particles: vanilla's drips hung round its body as loose pixels; its water is drawn (Fx 2.0) where it acts. */
    @Override protected ParticleOptions ambientParticle() { return null; }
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
    /** The running water_jet's tube (its hits follow it), or null. */
    private Fx2.Handle jetFx;
    /** The running tsunami's wave (started in its windup, pre-rolled), or {@link Fx2.Handle#NONE}. */
    private Fx2.Handle tsunamiFx = Fx2.Handle.NONE;
    /** The spec the last wave's hits read (a GameTest hook: it must be the spec as sent, {@code handle.spec()}). */
    private Fx2.Spec waveHitSpec;
    /** Where the sea storm stands (its middle), or null. */
    private Vec3 stormAt;
    /** The risen tide's surface (an animated pool over its water as it rises), stopped as it drains; the sea storm's rain. */
    private Fx2.Handle tideFx = Fx2.Handle.NONE, stormFx = Fx2.Handle.NONE;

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
        // It turns to the target through the windup and as it throws, so the trident leaves its throwing hand in
        // front of it: throwTrident starts from front(), which reads its yaw, and a titan standing still keeps its yaw.
        attacks.add(BossAttack.of("trident_throw").range(4, 30).cooldown(60).weight(12)
                .windup(15).active(3).recovery(12)
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> {
                    holdFacing(t.position());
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
                .onImpact((b, t, i) -> tidalWave())
                .onEnd((b, t, i) -> forgetRunFx()));

        // A whirlpool around it: everything within its reach is drawn round and in, and its eye stings. Both are channels.
        // The whirlpool itself opens through the windup, its eye as wide as the eye that stings.
        // It persists (LANE-GUIDE rule 20): centred in onStart, it pulls and stings through its zone, so a lost target
        // stops nothing. In riptide_rush it is the last link, so no link waits on a target after it.
        attacks.add(BossAttack.of("whirlpool").range(0, 16).cooldown(160).weight(9).persists()
                .windup(10).active(40).recovery(14)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimZone = Telegraph.circle(floor(aimFrom), WHIRL_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, 2f, 0.6f);
                    BossAttack a = b.currentAttack();
                    settleTide();
                    attackFx(Fx2.whirlpool(waterTop(aimZone.origin()), whirlRadius(aimZone.origin()), a.impactTick() + a.activeTicks() + WHIRL_CLOSE)
                            .inner(WHIRL_EYE));
                })
                .onEnd((b, t, i) -> forgetRunFx())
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
                .windup(LUNGE_WINDUP).active(LUNGE_TICKS + 1).recovery(16)
                .when((b, t) -> isEnemy(t)) // never lunges at a target it could not hurt (creative)
                .onEnd((b, t, i) -> forgetRunFx())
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
                .windup(15).active(VOLLEY_FLIGHT + 2).recovery(12)
                .when((b, t) -> airborne(t))
                .onEnd((b, t, i) -> forgetRunFx())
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
        // The jet itself is a stream of water arcing from the trident's point to the line's end: it leaves the trident as
        // long before the impact as its head takes to land (worked out from its spec), so its head lands on the line's end
        // as the hits begin, and its tail follows once they end.
        attacks.add(BossAttack.of("water_jet").phase(1).range(2, 20).cooldown(100).weight(10)
                .windup(12).active(24).recovery(12)
                .onStart((b, t, i) -> {
                    jetFx = null;
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    Vec3 from = floor(aimFrom.add(aimDir));
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(jetLength())), JET_HALF_WIDTH);
                    telegraph(aimZone);
                    playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 2f, 0.7f);
                    BossAttack a = b.currentAttack();
                    Fx2.Spec jet = jetSpec(a.activeTicks());
                    int lead = jetLead(jet);
                    // onStart runs a tick before onTick(0): this starts it `lead` ticks before the impact
                    later(1 + a.impactTick() - lead, () -> jetFx = attackFx(jet));
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    Vec3 end = waterTop(floor(aimZone.origin().add(aimDir.scale(aimZone.length()))));
                    attackFx(Fx2.pool(end, 1.7, b.currentAttack().activeTicks() + 6).height(0.35));
                })
                .onEnd((b, t, i) -> forgetRunFx())
                .onTick((b, t, i) -> {
                    holdFacing(position().add(aimDir));
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    jet(k);
                }));

        // A water bubble round one creature: no air and a sting each second, until it is hit or its time is up.
        attacks.add(BossAttack.of("bubble_prison").phase(1).range(0, 18).cooldown(260).weight(8)
                .windup(14).active(4).recovery(16)
                .when((b, t) -> isEnemy(t) && (t instanceof Player || t instanceof Mob))
                .onStart((b, t, i) -> {
                    hint("bubble_prison");
                    aimZone = Telegraph.circle(groundUnder(t), BUBBLE_ZONE);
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
                .windup(16).active(6).recovery(18)
                .when((b, t) -> !hasTide())
                .onStart((b, t, i) -> {
                    hint("rising_tide");
                    aimZone = Telegraph.circle(floor(position()), TIDE_RADIUS);
                    telegraph(aimZone);
                    playSound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 2.5f, 0.6f);
                })
                .onImpact((b, t, i) -> {
                    int height = phase() >= 2 ? 2 : 1;
                    raiseTide(height, false);
                    surgeRing(height); // where the clip's trident strikes the ground
                }));
    }

    private void registerStageThree() {
        // Ultimate: a wall of water rolls across the arena. Only a jump clears it (in the tide: swimming up).
        // It persists (LANE-GUIDE rule 20): aimed in onStart, it hits through its zone, so a lost target stops nothing.
        attacks.add(BossAttack.of("tsunami").ultimate().phase(2).range(0, 22).cooldown(360).weight(9).persists()
                .windup(16).active(TSUNAMI_STEPS + 1).recovery(14)
                .onEnd((b, t, i) -> forgetRunFx())
                .onStart((b, t, i) -> {
                    hint("tsunami");
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    aimZone = tsunamiZone();
                    telegraph(aimZone);
                    playSound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 3f, 0.5f);
                    settleTide();
                    // The wave starts now, pre-rolled so that its foot reaches the titan on the impact: TSUNAMI_PREROLL ticks
                    // into its path then (onStart runs a tick before onTick(0), the impact impactTick ticks after that).
                    int ago = TSUNAMI_PREROLL - b.currentAttack().impactTick() - 1;
                    // pre-rolled for its timing only: it fades in (FADE_IN) instead of popping in behind the titan as a swell
                    tsunamiFx = fxStartedAgo(tsunamiSpec(aimZone.origin(), aimDir).with(Fx2.FADE_IN), Math.max(0, ago));
                    attackFx(tsunamiFx);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimFrom.add(aimDir));
                })
                .onImpact((b, t, i) -> tsunami()));

        // Everything within its reach is dragged toward it for 2 s (less in water); then the water crashes down around it.
        attacks.add(BossAttack.of("undertow").phase(2).range(4, UNDERTOW_RADIUS).cooldown(220).weight(9)
                .windup(16).active(UNDERTOW_PULL + 4).recovery(16)
                .onEnd((b, t, i) -> forgetRunFx())
                .onStart((b, t, i) -> {
                    settleTide();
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
                    undertowWaves(aimZone.origin());
                    later(UNDERTOW_PULL, () -> undertowCrash(crash, centre));
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    if (k < UNDERTOW_PULL) undertowPull(k);
                }));
    }

    // ------------------------------------------------------------------ attack parts

    /** One of its tridents ({@link #markTrident}: its hit goes through its damage factor, {@link Tridents}). */
    private void throwTrident(LivingEntity target, double spreadDeg) {
        Vec3 hand = front(0.8, 0.75).add(Vec3.directionFromRotation(0, getYRot() + 90).scale(1.1));
        ThrownTrident tr = new ThrownTrident(level(), this, new ItemStack(Items.TRIDENT));
        tr.setPos(hand.x, hand.y, hand.z);
        tr.pickup = AbstractArrow.Pickup.DISALLOWED;
        markTrident(tr);
        Vec3 aim = target.getEyePosition().subtract(hand);
        double yaw = Math.atan2(aim.z, aim.x) + Math.toRadians(spreadDeg);
        double flat = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
        tr.shoot(Math.cos(yaw) * flat, aim.y + flat * 0.08, Math.sin(yaw) * flat, 2.4f, 1.0f);
        level().addFreshEntity(tr);
        tridents.removeIf(ThrownTrident::isRemoved);
        tridents.add(tr);
        laterUnlessDead(80, tr::discard); // cleanup; a dead or removed titan's go in remove()
    }

    /** The persistent-data key that marks a thrown trident as a Tide Titan's (saved with the trident). */
    private static final String TRIDENT_TAG = CelestialAscent.MODID + ":tide_trident";

    /**
     * Marks a trident as a Tide Titan's, before it is added: it keeps the mark across unloads and restarts, and its hit
     * goes through the titan's damage factor ({@link Tridents}).
     */
    public static void markTrident(ThrownTrident trident) {
        trident.getPersistentData().putBoolean(TRIDENT_TAG, true);
    }

    /** Whether an entity is a trident a Tide Titan threw ({@link #markTrident}), whether or not its titan resolves. */
    public static boolean isTitanTrident(@org.jetbrains.annotations.Nullable Entity e) {
        return e instanceof ThrownTrident && e.getPersistentData().getBoolean(TRIDENT_TAG);
    }

    /**
     * Its thrown tridents hit through its damage factor (B1 spec §1): vanilla's trident hit (8, the trident's own
     * enchantments) times the titan's {@link #damageFactor()}, or, its titan gone (unloaded, dead, a restart: vanilla
     * then makes the trident itself the attacker), the Tide Titan type's tuning without gear scaling. One that strikes
     * an ally (the titan itself; its minions refuse its damage) is unscaled. Only its marked tridents
     * ({@link #markTrident}): a player's trident a warded boss reflects belongs to that boss on its way back, unmarked,
     * and hits as the player threw it.
     * <p>
     * At the highest priority of {@code LivingIncomingDamageEvent}, so the factor is the hit's first change, as
     * {@link #strike} applies it before {@code hurt}. A player's difficulty scaling (vanilla, in {@code Player.hurt})
     * comes before the event: the same on Normal and Hard, while on Easy the trident hits for (8 / 2 + 1) x factor
     * where a strike would hit for 8 x factor / 2 + 1.
     */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class Tridents {
        private Tridents() {}

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void incoming(LivingIncomingDamageEvent e) {
            if (e.getEntity().level().isClientSide() || !isTitanTrident(e.getSource().getDirectEntity())) return;
            Entity by = e.getSource().getEntity();
            double factor;
            if (by instanceof CelestialBoss b) {
                if (b.isAlly(e.getEntity())) return;
                factor = b.damageFactor();
            } else {
                factor = BossTuning.forBoss(Titans.TIDE_TITAN.getId().getPath()).damage();
            }
            e.setAmount((float) (e.getAmount() * factor));
        }
    }

    /**
     * The tidal wave's spec: a real wave ({@code Fx2.wave}) from the line's second step to its end, travelling the moving
     * zone's path in the zone's life ({@code WAVE_STEPS - 1} ticks), so its foot is the zone's fill front; as tall as
     * {@link #WAVE_HEIGHT} over the water it starts on.
     */
    Fx2.Spec tidalWaveSpec(Vec3 start, Vec3 dir) {
        return Fx2.wave(start.add(dir.scale(WAVE_STEP)), start.add(dir.scale(WAVE_STEP * WAVE_STEPS)), WAVE_HALF_WIDTH,
                WAVE_HEIGHT + waterDepth(start), WAVE_STEPS - 1);
    }

    /**
     * The tidal wave: a real wave rolls along the line ({@link #tidalWaveSpec}), and what it hits is what its crest
     * reaches ({@code Fx2Hits.waveHits}: its foot swept past, under the crest drawn at that lane, so a player on a pillar
     * under the crest is hit and one above it is not), inside the zone it showed, each enemy hit once and swept along.
     * Step k checks {@code k} ticks after the impact (step 0 now). A hit counts once it lands: each step tries what the
     * foot swept in the last {@link #RETRY_TICKS} ticks, so a hit the victim's damage cooldown swallowed as the crest
     * passed lands when the cooldown is over. The later steps come through later(), so a cut attack stops its hits (and
     * its wave, an {@code attackFx}), and a zone over the stretch still to come fills with the wave's foot.
     */
    private void tidalWave() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir, start = aimZone.origin();
        Telegraph zone = aimZone;
        telegraph(Telegraph.line(start.add(dir.scale(WAVE_STEP)), start.add(dir.scale(WAVE_STEP * WAVE_STEPS)), WAVE_HALF_WIDTH),
                stageColor(), WAVE_STEPS - 1);
        playSound(SoundEvents.GENERIC_SPLASH, 2f, 0.5f);
        Fx2.Spec spec = tidalWaveSpec(start, dir);
        Fx2.Spec wave = drawn(attackFx(spec), spec); // the spec as sent (its seed picked): the crest drawn is the crest that hits
        waveHitSpec = wave;
        for (int k = 0; k < WAVE_STEPS; k++) {
            int step = k;
            Runnable crest = () -> {
                double t1 = step, t0 = Math.max(0, step - RETRY_TICKS);
                for (LivingEntity e : enemiesIn(Fx2Hits.waveSweepBox(wave, t0, t1))) {
                    if (hit.contains(e.getUUID()) || !insideFlat(zone, e.position()) || !Fx2Hits.waveHits(wave, t0, t1, e.position())
                            || !strike(e, 9)) continue;
                    hit.add(e.getUUID());
                    e.push(dir.x * 1.6, 0.55, dir.z * 1.6);
                    e.hurtMarked = true;
                    e.clearFire();
                }
                if (step % 3 == 0) { // a few droplets at its foot: the accent, the wave itself is drawn
                    Vec3 f = Fx2Hits.waveFrontPoint(wave, step);
                    sl().sendParticles(ParticleTypes.SPLASH, f.x, f.y + 0.4, f.z, 6, WAVE_HALF_WIDTH * 0.5, 0.2, WAVE_HALF_WIDTH * 0.5, 0.2);
                }
            };
            if (step == 0) crest.run();
            else later(step, crest);
        }
    }

    /**
     * Whether a position lies over the zone's outline (its height left out): a wave's hit reaches as high as its crest
     * ({@code Fx2Hits.waveHits} checks that), where the zone's own {@code contains} stops a few blocks up.
     */
    static boolean insideFlat(Telegraph zone, Vec3 pos) {
        return zone.contains(new Vec3(pos.x, zone.origin().y, pos.z));
    }

    /**
     * The running attack ended: it forgets its jet and its tsunami (its effects, {@code attackFx}, stop with it when it is
     * cut short and run out on their own when it finishes: a wave breaks, a whirlpool closes).
     */
    private void forgetRunFx() {
        jetFx = null;
        tsunamiFx = Fx2.Handle.NONE;
    }

    /**
     * The spec an effect was sent with ({@code handle.spec()}: its seed picked, sanitised): what every client draws, so
     * what a hit reading its shape must read. {@code spec} itself where nothing was sent (a client, a removed boss).
     */
    static Fx2.Spec drawn(Fx2.Handle h, Fx2.Spec spec) {
        return h != null && h.spec() != null ? h.spec() : spec;
    }

    /** The running water_jet's tube, or null (a GameTest hook). */
    public Fx2.Handle jetFx() {
        return jetFx;
    }

    /** The spec the last wave's hits read (a GameTest hook). */
    public Fx2.Spec waveHitSpec() {
        return waveHitSpec;
    }

    /** The risen tide's surface settles into the real water now (a big move starts: its sheet would stack on the surface's). */
    private void settleTide() {
        tideFx.stop();
        tideFx = Fx2.Handle.NONE;
    }

    /**
     * How wide the whirlpool is drawn round {@code centre}: its reach, or in a standing tide as far as the water reaches
     * inside the reef wall (a whirlpool lying over the wall and the dry ground past it read wrong; the zone shows its pull's
     * reach past the wall).
     */
    private double whirlRadius(Vec3 centre) {
        if (!hasTide()) return WHIRL_RADIUS;
        int top = Integer.MIN_VALUE;
        for (BlockPos w : tideReef) top = Math.max(top, w.getY());
        double r = WHIRL_RADIUS;
        for (BlockPos w : tideReef) {
            if (w.getY() == top) r = Math.min(r, Math.hypot(w.getX() + 0.5 - centre.x, w.getZ() + 0.5 - centre.z) - 0.6);
        }
        return Math.max(WHIRL_EYE + 1.5, r);
    }

    /**
     * Where an effect lies on water: a ground point lifted to the top of the water standing on it (the tide), so a sheet
     * is drawn on the water's surface, not under it where the real water hides it; the point itself on dry ground.
     */
    Vec3 waterTop(Vec3 ground) {
        BlockPos p = BlockPos.containing(ground.x, ground.y + 0.05, ground.z);
        if (!level().getFluidState(p).is(FluidTags.WATER)) return ground;
        for (int i = 0; i < 8 && level().getFluidState(p.above()).is(FluidTags.WATER); i++) p = p.above();
        return new Vec3(ground.x, p.getY() + 0.9, ground.z);
    }

    /** How deep the water stands over a ground point (0 on dry ground). */
    double waterDepth(Vec3 ground) {
        return Math.max(0, waterTop(ground).y - ground.y);
    }

    /**
     * One tick of the whirlpool, {@code k} ticks after its impact: the pull (in and round, each through
     * {@link SafePush#walkablePull}: walkable on land, ice, in water and in the air), and the eye's sting every 10 ticks.
     */
    private void whirl(int k) {
        Vec3 c = aimFrom;
        if (k % 4 == 0) { // bubbles coming up in the eye: the accent, the whirlpool itself is drawn
            Vec3 eye = waterTop(aimZone.origin());
            sl().sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, eye.x, eye.y + 0.1, eye.z, 3, WHIRL_EYE * 0.4, 0.1, WHIRL_EYE * 0.4, 0.05);
        }
        Telegraph eye = Telegraph.circle(aimZone.origin(), WHIRL_EYE);
        for (LivingEntity e : enemiesIn(aimZone)) {
            Vec3 pull = c.subtract(e.position());
            pull = new Vec3(pull.x, 0, pull.z);
            double d = pull.length();
            if (d < 0.5) continue;
            Vec3 tangent = new Vec3(-pull.z, 0, pull.x).normalize().scale(SafePush.walkablePull(e, WHIRL_SPIN));
            Vec3 v = pull.normalize().scale(SafePush.walkablePull(e, WHIRL_PULL)).add(tangent);
            e.push(v.x, 0, v.z);
            e.hurtMarked = true;
        }
        if (k % WHIRL_EVERY == 0) {
            for (LivingEntity e : enemiesIn(eye)) strikeHazard(e, 4);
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
     * whatever its body and trident have swept over so far, inside the zone it showed, is hit once and flung aside. A hit
     * counts once it lands: the lunge is shorter than a damage cooldown, so each step tries the whole way swept, and a hit
     * a victim's cooldown swallowed lands on a later step if the cooldown ends in time. The steps after the first come
     * through later(): a cut lunge stops where it is.
     */
    private void lunge() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir;
        Telegraph zone = aimZone;
        Vec3 from = zone.origin();
        double step = lungeLength / LUNGE_TICKS;
        playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(), 2f, 0.7f);
        // Its riptide: a jet of water along the way, its head going with the titan (it shoots out in LUNGE_TICKS), then
        // its tail following; thinner toward where it ends.
        if (lungeLength > 1) {
            // a churning stream thrown along the way (not a pipe): it swells and tears into lumps, bows a little, and
            // splashes down where the lunge ends
            Vec3 a = waterTop(from).add(0, 1.3, 0), b = waterTop(floor(from.add(dir.scale(lungeLength)))).add(0, 1.0, 0);
            attackFx(Fx2.tube(a, b, 0.22, 4 * LUNGE_TICKS).inner(0.45).height(LUNGE_ARC).with(Fx2.TURBULENT));
            Vec3 land = waterTop(floor(from.add(dir.scale(lungeLength))));
            later(LUNGE_TICKS, () -> fx(Fx2.pool(land, 2.2, 16).inner(1.3).height(0.4)));
        }
        for (int k = 0; k < LUNGE_TICKS; k++) {
            Runnable r = () -> lungeStep(dir, step, zone, from, hit);
            if (k == 0) r.run();
            else later(k, r);
        }
    }

    private void lungeStep(Vec3 dir, double step, Telegraph zone, Vec3 from, Set<UUID> hit) {
        if (step > 0) move(MoverType.SELF, new Vec3(dir.x * step, 0, dir.z * step));
        Vec3 now = position();
        Vec3 b = floor(now).add(dir.scale(LUNGE_REACH));
        Telegraph swept = Telegraph.line(from, new Vec3(b.x, from.y, b.z), LUNGE_HALF_WIDTH);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        for (LivingEntity e : enemiesIn(swept)) {
            if (!zone.contains(e.position()) || hit.contains(e.getUUID()) || !strike(e, 10)) continue;
            hit.add(e.getUUID());
            double s = e.position().subtract(now).dot(side) >= 0 ? 1 : -1;
            e.push(side.x * s * 0.9 + dir.x * 0.4, 0.45, side.z * s * 0.9 + dir.z * 0.4);
            e.hurtMarked = true;
        }
        Vec3 c = position();
        sl().sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.8, c.z, 6, 0.8, 0.5, 0.8, 0.2);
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
            Vec3 a = from.add(jitter.scale(0.4)), b = to.add(jitter);
            Fx.fly(sl(), a, b, Blocks.PRISMARINE.defaultBlockState(), 0.18f, 1.8f, VOLLEY_FLIGHT);
            // A trail of water behind the spear: its head flies with it (its tube's head takes a quarter of its life),
            // then it is let go and falls apart.
            if (a.distanceToSqr(b) > 1) {
                Fx2.Handle trail = attackFx(Fx2.tube(a, b, 0.16, 4 * VOLLEY_FLIGHT).inner(0.07));
                laterUnlessDead(VOLLEY_FLIGHT + 2, trail::stop);
            }
        }
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.5f);
        later(VOLLEY_FLIGHT, () -> {
            if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > VOLLEY_RANGE || !hasLineOfSight(t)) return;
            hitTarget(t, 8);
            BossAi.groundTarget(this, t);
            sl().sendParticles(ParticleTypes.SPLASH, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 10, 0.4, 0.4, 0.4, 0.2);
            playSound(SoundEvents.TRIDENT_HIT, 1.5f, 0.8f);
        });
    }

    /**
     * Where the jet leaves the trident: 1.5 ahead along its line ({@code aimDir}) at shoulder height. Its tube starts
     * here ({@link #jetSpec}), and its length is measured from here ({@link #jetLength}), on the jet's own line,
     * whichever way the titan faced as the attack started.
     */
    private Vec3 jetStart() {
        return aimFrom.add(aimDir.scale(1.5)).add(0, getBbHeight() * 0.7, 0);
    }

    /**
     * How long the jet is: {@link #JET_LENGTH}, or to the first wall on its way, as it is drawn: from where it leaves
     * the trident ({@link #jetStart}) down to a block above the ground at its far end (a low step in front of the titan
     * does not cut it). Along the jet's own line, never the titan's facing: in onStart the titan has not turned yet.
     */
    private double jetLength() {
        Vec3 from = jetStart();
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
        if (k % JET_SPLASH_EVERY == 0) { // a splash ring where it lands, now and then
            Vec3 end = waterTop(floor(aimZone.origin().add(aimDir.scale(aimZone.length()))));
            attackFx(Fx2.pool(end, 1.9, 10).inner(1.0).height(0.4)); // the attack's: a cut jet stops them too
        }
        if (k % JET_EVERY == 0) {
            Fx2.Handle jet = jetFx;
            for (LivingEntity e : enemiesIn(aimZone)) {
                // what its water reaches now: the drawn tube from tail to head and its spray (the zone where none was sent);
                // a jet that was stopped draws no water and hits nobody
                if (jet != null && jet.spec() != null && (!jet.running()
                        || !Fx2Hits.tubeHits(jet.spec(), jet.age(), e.getBoundingBox(), JET_SPRAY))) continue;
                hitTarget(e, 3.5f);
                e.push(aimDir.x * 0.6, 0.15, aimDir.z * 0.6);
                e.hurtMarked = true;
            }
        }
        if (k % 6 == 0) playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5f, 0.6f);
    }

    /**
     * The jet's tube: from the trident's point (ahead at shoulder height, as the clip holds it) to a block over the line's
     * end (on the water there), {@link #JET_RADIUS} widening to {@link #JET_END_RADIUS}, arcing {@link #JET_ARC} over its
     * line; its head takes {@link #jetLead} ticks to land (the spec's extend: its tube is {@code active} plus
     * {@link #JET_LEAD} on each side long, and its extend comes to {@code JET_LEAD}), it holds through the hits, and its tail
     * follows in the recovery.
     */
    private Fx2.Spec jetSpec(int active) {
        Vec3 from = jetStart();
        Vec3 end = waterTop(floor(aimZone.origin().add(aimDir.scale(aimZone.length())))).add(0, 1.0, 0);
        // churning water thrown (TURBULENT: it swells and tears into lumps; looks only, its hit radius is the tube's)
        return Fx2.tube(from, end, JET_RADIUS, 2 * JET_LEAD + active).inner(JET_END_RADIUS).height(JET_ARC).with(Fx2.TURBULENT);
    }

    /** How far the riptide's stream bows over its line (blocks): a stream thrown, not a pipe. */
    public static final double LUNGE_ARC = 0.35;

    /**
     * Ticks the jet's head takes to land (its spec's own extend, rounded up): it leaves the trident that long before the
     * impact. Its tail starts the same time before its end, after the last hit ({@code jetIsATubeThatHits} checks both).
     */
    public static int jetLead(Fx2.Spec jet) {
        return (int) Math.ceil(Fx2Hits.tubeExtendTicks(jet) - 1e-9);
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
     * The tsunami rolls: a zone over its path fills with its front, and each tick of ACTIVE (and {@link #TSUNAMI_SETTLE}
     * more) the wall of water hits (once) every enemy inside the zone it showed that it rolled over without the enemy
     * clearing it. The crest's whole pass over an enemy decides ({@link #crestPass}, B1): clearing it on any tick of the
     * pass ({@link #clearsTheWave}: a jump, or in water swimming up; or standing above the crest) spares it for the rest
     * of the run; a pass that ends without a clearing tick (the front gone past, or the run's last step) reaches it. A
     * hit counts once it lands: an enemy reached whose damage cooldown swallowed the hit is tried again for
     * {@link #RETRY_TICKS} ticks while it stays in the zone, whatever it does then (a jump after it was reached clears
     * nothing; one that cleared the crest is never tried behind it), also past the roll's last step: retry steps follow
     * it, for those owed a hit only. Through later(), so a cut ultimate rolls no further: like any later(), a step is
     * dropped once the attack ends early ({@code endedEarly}), also by a stagger in its RECOVERY, where the settle step
     * and the retries run. Each hit lands as ultimate damage. The attack persists: a lost target does not stop the wave.
     */
    private void tsunami() {
        Set<UUID> hit = new HashSet<>();
        Map<UUID, Integer> owed = new HashMap<>(); // reached, the hit swallowed: tried again until that step
        Set<UUID> cleared = new HashSet<>(); // cleared the crest on a tick of its pass: spared for this run (B1)
        Map<UUID, Integer> under = new HashMap<>(); // low under the crest in its pass, not cleared yet: the last step seen in the zone (B1)
        Vec3 dir = aimDir, origin = aimZone.origin();
        Telegraph zone = aimZone;
        telegraph(aimZone, stageColor(), TSUNAMI_STEPS);
        // The wave started in the windup, pre-rolled: hit with it as it was sent, its foot TSUNAMI_PREROLL ticks into its
        // path now (its age on the server; started too late to pre-roll, or never sent: a wave started now from the titan).
        Fx2.Spec wave;
        int k0;
        if (tsunamiFx.running() && tsunamiFx.spec() != null) {
            wave = tsunamiFx.spec();
            k0 = tsunamiFx.age();
        } else {
            wave = drawn(attackFx(tsunamiSpec(origin, dir)), tsunamiSpec(origin, dir));
            k0 = TSUNAMI_PREROLL;
        }
        waveHitSpec = wave;
        int pre = k0, last = TSUNAMI_STEPS + TSUNAMI_SETTLE;
        for (int k = 0; k <= last + RETRY_TICKS; k++) { // past the roll's last step: the retries of those reached only
            int step = k;
            Runnable roll = () -> {
                if (step > last && owed.isEmpty()) return;
                double t0 = pre + Math.max(0, step - 1), t1 = pre + step;
                asUltimate(() -> {
                    for (LivingEntity e : enemiesIn(zoneBox(zone))) { // the wave's sweep lies in it, and those still owed a hit
                        UUID id = e.getUUID();
                        if (hit.contains(id) || !insideFlat(zone, e.position())) continue;
                        Integer until = owed.get(id);
                        if (until != null) {
                            if (step > until) continue; // once reached, owed: tried again whatever it does, until then
                        } else if (step > last || !crestPass(wave, t0, t1, e, step, step == last, under, cleared)) {
                            continue;
                        }
                        under.remove(id);
                        if (!strike(e, TSUNAMI_DAMAGE)) {
                            if (until == null) owed.put(id, step + RETRY_TICKS);
                            continue;
                        }
                        hit.add(id);
                        e.push(dir.x * 1.8, 0.55, dir.z * 1.8);
                        e.hurtMarked = true;
                        e.setAirSupply(Math.max(0, e.getAirSupply() - 100));
                    }
                });
                if (step > last) return;
                if (step % 4 == 0) { // droplets kicked up at its foot: the accent, the wall of water itself is drawn
                    Vec3 f = Fx2Hits.waveFrontPoint(wave, t1);
                    sl().sendParticles(ParticleTypes.SPLASH, f.x, f.y + 0.5, f.z, 10, TSUNAMI_HALF_WIDTH * 0.5, 0.3, TSUNAMI_HALF_WIDTH * 0.5, 0.2);
                }
                if (step % 6 == 0) playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2f, 0.5f);
            };
            if (step == 0) roll.run();
            else later(step, roll);
        }
    }

    /**
     * One step of the crest's pass over an enemy inside the zone, not reached yet (B1, spec §4: the tsunami is as
     * escapable by jumping as by swimming up, so the whole pass decides, not its first tick). Whether the pass reaches
     * it now:
     * <ul>
     * <li>it cleared the crest earlier in this run: never;</li>
     * <li>the sweep lies over it ({@code Fx2Hits.waveOver}) and the wave does not reach it ({@link #clearsTheWave}, or
     *     it stands above the crest, as at the wave's tapering sides, or far below its ground): it cleared the crest,
     *     spared for this run;</li>
     * <li>the sweep lies over it and reaches it: it is under the crest; reached only if this is the run's last step;</li>
     * <li>the sweep has left it: reached once the front has gone {@code WAVE_SWEEP_DEPTH} past it
     *     ({@code Fx2Hits.wavePassed}), or on the run's last step, if it was under the crest and in the zone on the step
     *     before. Knocked ahead of the front it waits for the sweep to come back (its pass goes on); away from the zone
     *     (out sideways) on the step before, it got out from under, and is no longer under the crest.</li>
     * </ul>
     *
     * @param under   the enemies under the crest, each with the last step it was seen in the zone
     * @param cleared the enemies that cleared the crest in this run
     */
    private static boolean crestPass(Fx2.Spec wave, double t0, double t1, LivingEntity e, int step, boolean lastStep,
                                     Map<UUID, Integer> under, Set<UUID> cleared) {
        UUID id = e.getUUID();
        if (cleared.contains(id)) return false;
        Vec3 pos = e.position();
        if (Fx2Hits.waveOver(wave, t0, t1, pos)) {
            if (!Fx2Hits.waveHits(wave, t0, t1, pos) || clearsTheWave(e)) {
                cleared.add(id);
                under.remove(id);
                return false;
            }
            under.put(id, step);
            return lastStep;
        }
        Integer seen = under.get(id);
        if (seen == null) return false;
        if (seen != step - 1) { // away from the zone since: it got out from under the crest
            under.remove(id);
            return false;
        }
        under.put(id, step);
        return lastStep || Fx2Hits.wavePassed(wave, t0, pos);
    }

    /**
     * The tsunami's spec: a wall of water ({@link #TSUNAMI_HEIGHT} over the water it starts on) as wide as its zone, its
     * foot travelling the zone's path in the zone's life ({@link #TSUNAMI_STEPS} ticks at {@link #TSUNAMI_SPEED}), so its
     * foot is the zone's fill front and the hit front; it breaks at the zone's end. Its path begins
     * {@link #TSUNAMI_PREROLL} ticks of travel behind the titan (the pre-roll: the wave is started that far into it).
     */
    Fx2.Spec tsunamiSpec(Vec3 origin, Vec3 dir) {
        return tsunamiSpec(origin, dir, waterDepth(origin));
    }

    /**
     * {@link #tsunamiSpec(Vec3, Vec3)} over {@code waterDepth} blocks of water (the stage-3 tide's 2): also what the
     * {@code fx_perf} gate's Tide scene draws ({@code client.FxShowcase}).
     */
    public static Fx2.Spec tsunamiSpec(Vec3 origin, Vec3 dir, double waterDepth) {
        return Fx2.wave(origin.subtract(dir.scale(TSUNAMI_SPEED * TSUNAMI_PREROLL)), origin.add(dir.scale(TSUNAMI_SPEED * TSUNAMI_STEPS)),
                TSUNAMI_HALF_WIDTH, TSUNAMI_HEIGHT + waterDepth, TSUNAMI_PREROLL + TSUNAMI_STEPS);
    }

    /** A zone's outline as a box from {@code HEIGHT_RANGE} under it to far over it: where to look for what it may hit. */
    private static AABB zoneBox(Telegraph zone) {
        double[] b = zone.bounds();
        return new AABB(b[0], zone.origin().y - Telegraph.HEIGHT_RANGE, b[1], b[2], zone.origin().y + 64, b[3]);
    }

    /**
     * Whether an enemy clears the tsunami's wall. On land: a jump (off the ground, feet {@link #TSUNAMI_JUMP} above it).
     * In water nobody jumps, so swimming up counts: feet that high over the floor, or off the floor and surfaced (eyes
     * above the water) or rising. Standing or wading on the floor never clears it, even with the eyes above a shallow
     * tide.
     */
    public static boolean clearsTheWave(LivingEntity e) {
        if (!inWater(e)) return !e.onGround() && BossAi.heightAboveGround(e) >= TSUNAMI_JUMP;
        double off = feetAboveFloor(e);
        if (off >= TSUNAMI_JUMP) return true;
        if (off < 0.1) return false;
        return !eyesUnderWater(e) || e.getY() - e.yo > 0.02;
    }

    /** Whether the entity is in water: touching it (as its last tick saw), or its feet are in a water block now. */
    static boolean inWater(LivingEntity e) {
        return e.isInWater() || e.level().getFluidState(BlockPos.containing(e.getX(), e.getY() + 0.05, e.getZ())).is(FluidTags.WATER);
    }

    /** Whether the entity's eyes are under the water's surface (vanilla's test for eyes in a fluid, read from the world now). */
    private static boolean eyesUnderWater(LivingEntity e) {
        double y = e.getEyeY() - 0.11111111;
        BlockPos pos = BlockPos.containing(e.getX(), y, e.getZ());
        FluidState f = e.level().getFluidState(pos);
        return f.is(FluidTags.WATER) && pos.getY() + f.getHeight(e.level(), pos) > y;
    }

    /** How high the feet are over the first block below with a collision (water ignored), up to 4 blocks; beyond: infinite. */
    private static double feetAboveFloor(LivingEntity e) {
        Level level = e.level();
        BlockPos.MutableBlockPos p = BlockPos.containing(e.getX(), e.getY() + 1e-4, e.getZ()).mutable();
        for (int i = 0; i <= 4; i++, p.move(Direction.DOWN)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = p.getY() + shape.max(Direction.Axis.Y);
            if (top <= e.getY() + 1e-4) return e.getY() - top;
        }
        return Double.POSITIVE_INFINITY;
    }

    /**
     * One tick of the undertow's pull, {@code k} ticks after its impact: everything in its reach drawn toward it, each
     * through {@link SafePush#sprintablePull} ({@link #UNDERTOW_SPEED}).
     */
    private void undertowPull(int k) {
        Vec3 c = aimFrom;
        for (LivingEntity e : enemiesIn(aimZone)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            Vec3 to = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            if (to.lengthSqr() < 1.5 * 1.5) continue;
            Vec3 v = to.normalize().scale(SafePush.sprintablePull(e, UNDERTOW_SPEED));
            e.push(v.x, 0, v.z);
            e.hurtMarked = true;
        }
        if (k % 10 == 0) playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2f, 0.5f);
    }

    /**
     * What the undertow draws: the water running in toward the titan, {@link #UNDERTOW_WAVES} low waves rolling in from
     * the rim of its reach over the pull's {@link #UNDERTOW_PULL} ticks, curling as they close in and breaking together
     * round it on the crash (their white water is the crash's). Looks only: the pull is what moves players, the crash
     * what hurts.
     */
    private void undertowWaves(Vec3 centre) {
        double turn = random.nextDouble() * Math.PI * 2;
        for (int n = 0; n < UNDERTOW_WAVES; n++) {
            double a = turn + Math.PI * 2 * n / UNDERTOW_WAVES;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 from = centre.add(out.scale(UNDERTOW_RADIUS - 1)), to = centre.add(out.scale(UNDERTOW_CRASH + 1.2));
            Vec3 f = waterTop(ground(from.x, from.z, centre.y)), e = waterTop(ground(to.x, to.z, centre.y));
            attackFx(Fx2.wave(f, e, UNDERTOW_WAVE_HALF, UNDERTOW_WAVE_HEIGHT, UNDERTOW_PULL));
        }
    }

    /**
     * The undertow's end: the water crashes down round the titan, hitting and throwing out everything in its circle. A
     * blast round the titan, so a blow ({@code strike}): a shield raised toward it blocks the hit, and the hit knocks back
     * away from it. The throw out comes on top of that knockback, the two made safe together ({@link SafePush#of}).
     */
    private void undertowCrash(Telegraph crash, Vec3 c) {
        for (LivingEntity e : enemiesIn(crash)) {
            strike(e, 10);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(away.x * 1.1, 0.45, away.z * 1.1)));
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
        // The water crashing down round it: a churned ring of water over the crash's circle (the waves break into it).
        Vec3 g = waterTop(floor(c));
        fx(Fx2.pool(g, UNDERTOW_CRASH + 1.2, 22).inner(1.3).height(0.5));
        sl().sendParticles(ParticleTypes.SPLASH, c.x, g.y + 0.6, c.z, 24, UNDERTOW_CRASH * 0.6, 0.4, UNDERTOW_CRASH * 0.6, 0.4);
        playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.4f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.4f);
    }

    // ------------------------------------------------------------------ the tide (arena)

    /**
     * Blocks the tide may wash over (its water or reef wall go there as edits; they come back after it): low natural
     * plants and the snow layer ({@code celestialascent:tide_washable}). Anything else in the way shrinks the pool.
     */
    public static final TagKey<Block> WASHABLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_washable"));
    /** No tide where lava lies within this many blocks of its water or reef wall: lava could flow over the wall into it. */
    public static final int TIDE_LAVA_GAP = 3;

    /**
     * Titans whose tide stands (server thread only). Their tide is also checked at the start of each level tick, before
     * the fluids tick: a fluid tick already due (a layer placed 5 ticks ago, any change beside the water) would move water
     * into a gap made since the titan's last tick before the titan's own tick could drain the tide. Removed and unloaded
     * titans drop out (weakly held).
     */
    private static final Set<TideTitan> WATCHED = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * Tides whose titan went away while they stood (its tracking ended as its chunk went out of reach, on its way to
     * unloading, or a player left with it: {@link #onRemovedFromLevel}; by the titan's UUID; server thread only). The
     * record ends them at their time, the titan or no titan, but their closure is the titan's to watch: a player
     * breaking the reef wall beside the titan's unloaded chunk let the water pour out, its flow free to make new sources
     * outside the record. So {@link TideWatch} goes on checking each one as the titan would ({@link #tideClosed(Level,
     * Set)}) and drains it through the record as soon as it opens; it lets go once its time is up or the titan is back
     * (its {@link #scanTide} takes its tide over again: a titan loaded again, or one whose chunk came back into reach
     * before it unloaded, {@link #tick}). Not saved: a server restart forgets them (the record still ends them at their
     * time).
     */
    private static final Map<UUID, OrphanTide> ORPHANS = new HashMap<>();

    /** A standing tide without its titan: its level, its water and the game time it drains. */
    private record OrphanTide(ServerLevel level, Set<BlockPos> water, long until) {}

    /** Checks every standing tide of the level as its tick begins (see {@link #WATCHED}). */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class TideWatch {
        private TideWatch() {}

        @SubscribeEvent
        public static void onLevelTick(LevelTickEvent.Pre e) {
            if (!(e.getLevel() instanceof ServerLevel level) || (WATCHED.isEmpty() && ORPHANS.isEmpty())) return;
            for (TideTitan t : List.copyOf(WATCHED)) {
                if (t.isRemoved()) WATCHED.remove(t);
                else if (t.level() == level) t.tickTide();
            }
            tickOrphans(level);
        }

        /** A level that unloads (a world closed, the server stopping) takes its orphaned tides with it: no level is held. */
        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload e) {
            if (e.getLevel() instanceof ServerLevel level) ORPHANS.values().removeIf(o -> o.level() == level);
        }

        /**
         * Each tide of this level whose titan is unloaded ({@link #ORPHANS}): drained through the record the moment it
         * is no longer closed (both layers, in loaded chunks now, the rest as their chunks load; a player's block that
         * took its water in gives it back, {@code ArenaEditData.takeBackWater}); let go once its time is up (the record
         * ends it then).
         */
        private static void tickOrphans(ServerLevel level) {
            long now = level.getGameTime();
            for (var it = ORPHANS.entrySet().iterator(); it.hasNext(); ) {
                var en = it.next();
                OrphanTide o = en.getValue();
                if (o.level() != level) continue;
                if (o.until() != 0 && now >= o.until()) {
                    it.remove();
                } else if (!tideClosed(level, o.water())) {
                    ArenaEditData data = ArenaEditData.get(level);
                    data.expire(level, en.getKey(), TIDE_HIGH);
                    data.expire(level, en.getKey(), TIDE);
                    it.remove();
                }
            }
        }

    }

    /** Whether the titan with that UUID left a standing tide behind as it unloaded (a GameTest hook). */
    public static boolean tideOrphaned(UUID titan) {
        return ORPHANS.containsKey(titan);
    }

    /**
     * Its tracking ends with its tide standing and no removal for good: the tide goes to {@link TideWatch}
     * ({@link #ORPHANS}), its closure still watched while the titan is away, and the titan stops watching it itself.
     * <p>
     * A real chunk unload ends the tracking <em>before</em> it marks the titan unloaded: the chunk goes out of reach
     * first ({@code PersistentEntitySectionManager.updateChunkStatus} to HIDDEN, {@code stopTracking}), which calls this
     * with no removal reason yet; only later is the titan stored and marked {@code UNLOADED_TO_CHUNK}
     * ({@code processChunkUnload}), when its section is out of reach and that removal no longer ends a tracking. So no
     * reason means its chunk left tracking (or it moved into one that had): it unloads next, or its chunk comes back into
     * reach before that and the titan takes its tide back on its next tick ({@link #tideHandedOff}). A player leaving
     * with it ({@code UNLOADED_WITH_PLAYER}) and a test's simulated unload ({@code setRemoved(UNLOADED_TO_CHUNK)} on a
     * tracked titan) hand it off too. A removal for good drains it instead ({@code remove}, the arena's restore).
     */
    @Override
    public void onRemovedFromLevel() {
        RemovalReason reason = getRemovalReason();
        if (level() instanceof ServerLevel sl && (reason == null || reason == RemovalReason.UNLOADED_TO_CHUNK || reason == RemovalReason.UNLOADED_WITH_PLAYER)
                && !tideWater.isEmpty()) {
            ORPHANS.put(getUUID(), new OrphanTide(sl, Set.copyOf(tideWater), tideUntil));
            WATCHED.remove(this);
            tideHandedOff = true;
        }
        super.onRemovedFromLevel();
    }

    /**
     * Whether this titan handed its tide to {@link TideWatch} as its tracking ended ({@link #onRemovedFromLevel}). If it
     * ticks again (its chunk came back into reach before it unloaded: vanilla calls no {@code onAddedToLevel} then, the
     * same instance just tracks and ticks again), it looks its tide up again from the record ({@link #scanTide}, which
     * takes it back from the watch): the watch may have drained it meanwhile, and a watch left on its old water would
     * later drain a new tide by the titan's tags.
     */
    private boolean tideHandedOff;

    /** The standing tide's water, both layers (kept in memory, read from the saved record after a reload). */
    private final Set<BlockPos> tideWater = new HashSet<>();
    /** Its reef wall, both layers. */
    private final List<BlockPos> tideReef = new ArrayList<>();
    /** Whether the tide has been looked up from the saved record since this titan was loaded. */
    private boolean tideScanned;
    /** Game time the standing tide drains (0 when unknown or none). */
    private long tideUntil;

    /** Whether its tide stands now (some of its water does). */
    public boolean hasTide() {
        if (!tideScanned) scanTide();
        return !tideWater.isEmpty();
    }

    /** Drains the standing tide now, as its time or a breach would (a GameTest hook). */
    public void drainTideForTests() {
        drainTide();
    }

    /** The standing tide's reef wall (a GameTest hook). */
    public List<BlockPos> tideReef() {
        if (!tideScanned) scanTide();
        return List.copyOf(tideReef);
    }

    /** The standing tide's water (a GameTest hook). */
    public Set<BlockPos> tideWater() {
        if (!tideScanned) scanTide();
        return Set.copyOf(tideWater);
    }

    // ---- its lingering durations at its tier (B2a: CelestialBoss.hazardTicks) ----

    /** Ticks the tide stands ({@link #TIDE_TICKS}; x1.5 from tier IV on). */
    public int tideTicks() {
        return hazardTicks(TIDE_TICKS);
    }

    /** Ticks a refused tide's field lasts ({@link #TIDE_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int tideFallbackTicks() {
        return hazardTicks(TIDE_FALLBACK_TICKS);
    }

    /**
     * Raises the tide around where the titan stands: the first layer now, the second ({@code height} 2) a few ticks
     * later, each with its reef wall, all draining {@link #tideTicks()} ticks from now. A tide still standing drains first
     * (in the same tick, so its water flows nowhere). If the first layer is refused (arena changes off, mob griefing,
     * a claim, another boss's edit, lava near, a biome cold enough to freeze it), a tide field stands in for it instead:
     * it slows, and for the attack's tide ({@code stageChange} false) it stings too. A refused second layer leaves the
     * first as it is.
     *
     * @return true if the tide rose
     */
    private boolean raiseTide(int height, boolean stageChange) {
        if (!(level() instanceof ServerLevel)) return false;
        drainTide();
        Vec3 ground = floor(position());
        int gy = Mth.ceil(ground.y - 0.01);
        BlockPos centre = BlockPos.containing(getX(), gy, getZ());
        long until = level().getGameTime() + tideTicks();
        if (!arena().allowed() || !fillLayer(centre, gy, TIDE, until, p -> false)) {
            tideField(ground, stageChange);
            return false;
        }
        tideUntil = until;
        tideSurface(centre, gy, until);
        playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.5f);
        playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 3f, 0.6f);
        if (height > 1) {
            Set<BlockPos> below = Set.copyOf(tideWater);
            laterUnlessDead(TIDE_LAYER_DELAY, () -> {
                if (tideUntil == until && hasTide() && fillLayer(centre, gy + 1, TIDE_HIGH, until, below::contains)) {
                    tideSurface(centre, gy + 1, until);
                    surgeSheet(Vec3.atBottomCenterOf(centre).add(0, 1, 0), 1);
                }
            });
        }
        return true;
    }

    /**
     * The tide's surface as it rises: an animated pool spreading over its water (its top layer at {@code y}) as the water
     * comes in, as wide as the water reaches inside its reef wall (the nearest wall block bounds it: a disc never laps over
     * the wall), its ripples running and a band of foam along its edge where it laps at the wall,
     * settling into the real water over {@link #TIDE_SURFACE_TICKS} ({@link #drainTide} stops it at once). The water
     * itself is the real water.
     */
    private void tideSurface(BlockPos centre, int y, long until) {
        tideFx.stop();
        int left = (int) Math.min(TIDE_SURFACE_TICKS, until - level().getGameTime());
        if (left < 2) return;
        // as wide as the water reaches without passing its reef wall anywhere: the nearest wall block, less its half
        double cx = centre.getX() + 0.5, cz = centre.getZ() + 0.5, r = TIDE_RADIUS + 0.4;
        for (BlockPos w : tideReef) {
            if (w.getY() != y) continue;
            r = Math.min(r, Math.hypot(w.getX() + 0.5 - cx, w.getZ() + 0.5 - cz) - 0.55);
        }
        if (r < 2) return;
        tideFx = fx(tideSurfaceSpec(new Vec3(cx, y + 0.9, cz), r, left));
    }

    /** The risen tide's surface over its water (its top layer under {@code at}): also what the {@code fx_perf} gate's Tide scene draws. */
    public static Fx2.Spec tideSurfaceSpec(Vec3 at, double radius, int ticks) {
        return Fx2.pool(at, radius, ticks).height(0.22);
    }

    /**
     * One layer of the tide at height {@code y}: plans its water and its reef wall ({@link #planLayer}), then places the
     * wall and the water as timed edits tagged {@code tag}, all in this tick. If any edit is refused, every edit of this
     * layer is taken back at once (no water was ever left to flow) and it returns false.
     */
    private boolean fillLayer(BlockPos centre, int y, String tag, long until, Predicate<BlockPos> ourWaterBelow) {
        Set<BlockPos> water = new LinkedHashSet<>(), reef = new LinkedHashSet<>();
        if (!planLayer(centre, y, ourWaterBelow, water, reef) || water.isEmpty()) return false;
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
        tideWater.addAll(water);
        WATCHED.add(this);
        Vec3 c = Vec3.atBottomCenterOf(centre);
        sl().sendParticles(ParticleTypes.SPLASH, c.x, y + 0.9, c.z, 24, TIDE_RADIUS * 0.5, 0.2, TIDE_RADIUS * 0.5, 0.2);
        return true;
    }

    /**
     * Plans one layer of the tide at height {@code y} within {@link #TIDE_RADIUS} of {@code centre}: its water (open
     * cells or washable ones, {@link #washable}, over a floor no water gets into, {@link #floorTight}, or over the layer
     * below's water) and its reef wall (every neighbour of the water that water could come into from beside,
     * {@link #sideTight}). Water whose neighbour is open but can take no wall block (something else is there, a creature
     * stands in it, an unloaded chunk is beside it) is left out, and its cell becomes wall in turn, until the pool is
     * closed all round: no water ever flows, no source ever forms outside it.
     *
     * @return false when the whole layer is refused: lava near ({@link #TIDE_LAVA_GAP}), or water that would freeze (a
     *         cold biome: its ice would outlive the tide)
     */
    private boolean planLayer(BlockPos centre, int y, Predicate<BlockPos> ourWaterBelow, Set<BlockPos> water, Set<BlockPos> reef) {
        Level level = level();
        int r = TIDE_RADIUS;
        // Creatures where the wall could go: a wall block never goes into one (it would suffocate, a crawler could die).
        List<AABB> bodies = new ArrayList<>();
        AABB around = new AABB(centre.getX() - r - 2, y - 2, centre.getZ() - r - 2, centre.getX() + r + 3, y + 2, centre.getZ() + r + 3);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, around, e -> !e.isSpectator())) bodies.add(e.getBoundingBox());
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r + r) continue; // a radius of r + 1/2: no lone cell at the four points
                BlockPos p = new BlockPos(centre.getX() + dx, y, centre.getZ() + dz);
                if (!editable(level, p) || level.getBlockState(p.above()).getBlock() instanceof Fallable) continue; // sand would fall into water
                BlockPos below = p.below();
                BlockState under = level.getBlockState(below);
                if (stalactite(under)) continue; // as the arena edit refuses: its tip would lose its support
                if (ourWaterBelow.test(below) || floorTight(level, below, under)) water.add(p);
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
                    if (!level.isLoaded(n) || (!sideTight(level, n, level.getBlockState(n)) && !wallFits(level, n, bodies))) {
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
                if (!water.contains(n) && !sideTight(level, n, level.getBlockState(n))) reef.add(n); // the wall fits (above)
            }
        }
        for (BlockPos p : water) {
            if (level.getBiome(p).value().coldEnoughToSnow(p)) return false;
        }
        return !lavaNear(level, y, water, reef);
    }

    /** A pointed dripstone hanging down: the arena edit refuses what would take away its support (no sturdy face above it). */
    private static boolean stalactite(BlockState s) {
        return s.getBlock() instanceof PointedDripstoneBlock && s.getValue(PointedDripstoneBlock.TIP_DIRECTION) == Direction.DOWN;
    }

    /**
     * Whether a reef wall block may go here: an edit may ({@link #editable}), no side lies in an unloaded chunk (the arena
     * edit refuses a block lava could reach from there), and no creature stands in it.
     */
    private boolean wallFits(Level level, BlockPos pos, List<AABB> bodies) {
        if (!editable(level, pos)) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (!level.isLoaded(pos.relative(d))) return false;
        }
        AABB cell = new AABB(pos);
        for (AABB b : bodies) {
            if (b.intersects(cell)) return false;
        }
        return true;
    }

    /** Whether lava lies within {@link #TIDE_LAVA_GAP} blocks (sideways) of the layer's water or wall, a block below to a few above. */
    private static boolean lavaNear(Level level, int y, Set<BlockPos> water, Set<BlockPos> reef) {
        int g = TIDE_LAVA_GAP, minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        List<BlockPos> cells = new ArrayList<>(water);
        cells.addAll(reef);
        for (BlockPos p : cells) {
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());
        }
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int x = minX - g; x <= maxX + g; x++) {
            for (int z = minZ - g; z <= maxZ + g; z++) {
                if (!level.isLoaded(q.set(x, y, z))) continue;
                for (int qy = y - 1; qy <= y + g + 1; qy++) {
                    if (!level.getFluidState(q.set(x, qy, z)).is(FluidTags.LAVA)) continue;
                    for (BlockPos c : cells) {
                        if (Math.abs(c.getX() - x) <= g && Math.abs(c.getZ() - z) <= g) return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Whether water can never come into this block from beside: no flow, and no source either. Vanilla makes a SOURCE in
     * a cell with two source neighbours over solid ground (FlowingFluid#getNewLiquid), and every waterloggable block
     * takes a source ({@code SimpleWaterloggedBlock#canPlaceLiquid}): a fence, slab, wall, pane, chest or lantern beside
     * the tide would be waterlogged within ticks and pour its water for ever once the tide drained. So a block that holds
     * liquid counts only if it takes no water source. A block holding a fluid never counts: water must never meet water
     * or lava the titan did not place.
     */
    static boolean sideTight(Level level, BlockPos pos, BlockState s) {
        if (!s.getFluidState().isEmpty()) return false;
        if (s.getBlock() instanceof LiquidBlockContainer c) return !c.canPlaceLiquid(null, level, pos, s, Fluids.WATER);
        return holdsNoFluid(s);
    }

    /**
     * Whether water can never come into this block from above: flowing water cannot (a waterloggable block takes none),
     * and a block that holds liquid has no water beside it, which with the source above would make it a source.
     */
    static boolean floorTight(Level level, BlockPos pos, BlockState s) {
        if (!s.getFluidState().isEmpty()) return false;
        if (s.getBlock() instanceof LiquidBlockContainer c) {
            if (c.canPlaceLiquid(null, level, pos, s, Fluids.FLOWING_WATER)) return false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = pos.relative(d);
                if (level.isLoaded(n) && !level.getFluidState(n).isEmpty()) return false;
            }
            return true;
        }
        return holdsNoFluid(s);
    }

    /**
     * Vanilla's rule for a block that holds no liquid (FlowingFluid#canHoldFluid, turned round): a solid block, a door,
     * sign, ladder, sugar cane or portal keeps water out. A moving piston counts as open (what it leaves may be).
     */
    private static boolean holdsNoFluid(BlockState s) {
        if (s.is(Blocks.MOVING_PISTON)) return false;
        if (s.getBlock() instanceof DoorBlock || s.is(BlockTags.SIGNS) || s.is(Blocks.LADDER) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.BUBBLE_COLUMN)
                || s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY) || s.is(Blocks.STRUCTURE_VOID)) return true;
        return s.blocksMotion();
    }

    /**
     * What the tide may replace: air, or a plant or snow layer in {@link #WASHABLE} that holds no fluid, holds no liquid
     * at all (no waterloggable), has no block entity and is no part of a two-block thing (the arena edit refuses those,
     * which would take the whole layer to the field).
     */
    static boolean washable(BlockState s) {
        if (s.isAir()) return true;
        return s.is(WASHABLE) && s.getFluidState().isEmpty() && !(s.getBlock() instanceof LiquidBlockContainer) && !s.hasBlockEntity()
                && !s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !s.hasProperty(BlockStateProperties.BED_PART);
    }

    /**
     * Whether the tide may put water or its reef wall here: loaded, within {@link ArenaEdits#RADIUS} of home, washable,
     * not protected, breakable (what {@link ArenaEdits#set} would accept; it still has the last word).
     */
    private boolean editable(Level level, BlockPos pos) {
        if (!level.isLoaded(pos) || !ArenaEdits.withinReach(home(), pos)) return false;
        BlockState s = level.getBlockState(pos);
        return washable(s) && !s.is(ArenaEdits.PROTECTED) && s.getDestroySpeed(level, pos) >= 0;
    }

    private static boolean waterlogged(BlockState s) {
        return s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED);
    }

    /**
     * The tide drains now: both layers, water and reef wall, in one tick. A player's block that its water waterlogged (a
     * slab put into it) loses that water too, or it would pour it out for ever (the only change made outside the arena
     * edits: it takes back the titan's own water).
     */
    private void drainTide() {
        if (!(level() instanceof ServerLevel)) return;
        if (!tideScanned) scanTide(); // its water and the players' blocks it soaked, after a reload or a hand-off
        List<BlockPos> soaked = new ArrayList<>();
        for (BlockPos p : tideWater) {
            if (level().isLoaded(p) && waterlogged(level().getBlockState(p))) soaked.add(p);
        }
        arena().expire(TIDE_HIGH);
        arena().expire(TIDE);
        tideFx.stop();
        tideFx = Fx2.Handle.NONE;
        for (BlockPos p : soaked) {
            BlockState s = level().getBlockState(p);
            if (waterlogged(s)) level().setBlock(p, s.setValue(BlockStateProperties.WATERLOGGED, false), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        tideReef.clear();
        tideWater.clear();
        tideUntil = 0;
        tideScanned = true;
        WATCHED.remove(this);
    }

    /**
     * Finds a standing tide in the saved record (after a reload): its reef wall and its water (the tagged positions that
     * hold them), and the players' blocks its water waterlogged (found beside its water: the record's block is gone there,
     * and the plan never borders a block holding a fluid).
     */
    private void scanTide() {
        tideScanned = true;
        if (!(level() instanceof ServerLevel)) return;
        ORPHANS.remove(getUUID()); // back: the tide is its own to watch again
        tideReef.clear();
        tideWater.clear();
        for (String tag : new String[]{TIDE, TIDE_HIGH}) {
            for (BlockPos p : arena().positions(tag)) {
                BlockState s = level().getBlockState(p);
                if (s.is(REEF.getBlock())) tideReef.add(p);
                else if (s.getFluidState().isSource()) tideWater.add(p);
            }
        }
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(tideWater);
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (tideWater.contains(n) || !level().isLoaded(n) || !waterlogged(level().getBlockState(n))) continue;
                tideWater.add(n);
                todo.add(n);
            }
        }
        if (!tideWater.isEmpty()) WATCHED.add(this);
    }

    /**
     * At the start of each level tick ({@link TideWatch}), before the fluids tick: the tide must stay closed
     * ({@link #tideClosed}). When something it rests on goes (a player breaks the reef wall, digs out the floor, mines a
     * wall beside it, a piston pulls one, a creeper), the whole tide drains at once, before any water could flow out.
     * Its own expiry ends it too. (A check in the titan's own tick as well would only repeat this one: nothing it could
     * catch earlier still reaches the fluids before the next level tick begins.)
     */
    private void tickTide() {
        if (!tideScanned) scanTide();
        if (tideWater.isEmpty()) {
            WATCHED.remove(this);
            return;
        }
        if ((tideUntil != 0 && level().getGameTime() >= tideUntil) || !tideClosed()) drainTide();
    }

    /**
     * Whether the tide is closed: beside every one of its water blocks is its own water, its reef wall or a block water
     * cannot come into from beside ({@link #sideTight}), and under each its own water or a floor water cannot come into
     * from above ({@link #floorTight}). Positions in unloaded chunks are skipped (their fluids do not tick).
     */
    private boolean tideClosed() {
        return tideClosed(level(), tideWater);
    }

    /** {@link #tideClosed()} for a tide's water, with or without its titan ({@link #ORPHANS}). */
    private static boolean tideClosed(Level level, Set<BlockPos> tideWater) {
        for (BlockPos w : tideWater) {
            if (!level.isLoaded(w)) continue;
            BlockPos below = w.below();
            if (!tideWater.contains(below) && !floorTight(level, below, level.getBlockState(below))) return false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = w.relative(d);
                if (tideWater.contains(n) || !level.isLoaded(n)) continue;
                BlockState s = level.getBlockState(n);
                if (!s.is(REEF.getBlock()) && !sideTight(level, n, s)) return false;
            }
        }
        return true;
    }

    /** The stand-in for a refused tide: a steady field that slows (wading), and for the attack's tide stings too. */
    private void tideField(Vec3 centre, boolean stageChange) {
        Telegraph area = Telegraph.circle(centre, TIDE_RADIUS);
        if (stageChange) {
            Hazard.start(this, area, tideFallbackTicks(), 20, this::wade); // no damage at a stage change
        } else {
            Hazard.start(this, area, tideFallbackTicks(), 20, e -> {
                strikeHazard(e, 2);
                wade(e);
            });
        }
    }

    private void wade(LivingEntity e) {
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1), this);
    }

    /**
     * A stage change, in its TRANSITION scene: no damage and no push. Bubbles let their creatures go and a standing tide
     * drains at once (its minions come out on dry ground). The clip ("phase2" / "phase3") raises the trident and drives
     * its butt into the ground on {@link #PHASE_SURGE}: on the tick the clip shows that ({@link #tideSurgeTick()}, in
     * either scene mode) the tide surges up round the titan, 1 block for stage 2, 2 for stage 3, with a splash ring
     * running out from the trident.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        popBubbles();
        drainTide();
        int height = phase >= 2 ? 2 : 1;
        laterUnlessDead(tideSurgeTick(), () -> {
            raiseTide(height, true);
            surgeRing(phase >= 2 ? 2 : 1);
        });
        if (phase >= 2) seaStorm();
        playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 2f, 0.8f);
    }

    /**
     * Its own stage-change burst (instead of the framework's dust ring): the water at its feet heaves, a ring of churned
     * water racing out from just outside its body, low, so the body stays in view under the title card. What players see
     * once the card is gone is the risen tide and its surface (its {@link #TIDE_SURFACE_TICKS} from the trident's strike
     * outlast the scene): a lingering ring on top of that put the stage-3 change over the budget with four players.
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 g = waterTop(floor(position()));
        double r = getBbWidth() / 2 * stageSize() + 3.2;
        fx(Fx2.pool(g, r, 16).inner(r - 1.8).height(0.45));
        // and the swell it threw racing on out over the water, from late in the scene to well after the card (40 ticks past
        // the scene's 70), so the stage change still reads once the card is gone (a SPREAD ring: its band's cost; started
        // after its first ring and the surge's, which with it put the stage change over the low budget)
        laterUnlessDead(BURST_SWELL_AFTER, () -> fx(Fx2.pool(waterTop(floor(position())), BURST_SWELL, BURST_SWELL_TICKS)
                .inner(BURST_SWELL - 1.5).height(0.55).with(Fx2.SPREAD)));
        sl.sendParticles(ParticleTypes.SPLASH, g.x, g.y + 0.3, g.z, 20, r * 0.5, 0.1, r * 0.5, 0.2);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.7f);
    }

    /**
     * The stage-3 sea storm: rain over the fight ({@link #STORM_RADIUS} wide, {@link #STORM_HEIGHT} high, centred where the
     * titan stands, so a player at the fight stands in it), started as stage 3 begins. Checked every 20 ticks
     * ({@link #tick}): once the titan is {@link #STORM_MOVE} from its middle it moves (stopped and started again round
     * the titan, already full), and {@link #STORM_RENEW} ticks before it would end it is renewed the same way, the old
     * one fading out over the new: it never thins out. Looks only, and gone with the titan.
     */
    private void seaStorm() {
        Vec3 here = floor(position());
        boolean running = stormFx.running();
        if (running && stormAt != null && Math.hypot(here.x - stormAt.x, here.z - stormAt.z) <= STORM_MOVE
                && stormFx.age() < STORM_TICKS - STORM_RENEW) return;
        stormFx.stop();
        stormAt = here;
        Fx2.Spec rain = seaStormSpec(here);
        stormFx = running ? fxStartedAgo(rain.with(Fx2.FADE_IN), STORM_FULL) : fx(rain); // re-centred: it fades in over the old
    }

    /** The sea storm's rain round {@code here} (its floor): also what the {@code fx_perf} gate's Tide scene draws. */
    public static Fx2.Spec seaStormSpec(Vec3 here) {
        return Fx2.rain(here, STORM_RADIUS, STORM_HEIGHT, STORM_TICKS).wind(3, 0, 1.2).density(STORM_DENSITY);
    }

    /** The sea storm now (a GameTest hook), or {@link Fx2.Handle#NONE}. */
    public Fx2.Handle seaStormFx() {
        return stormFx;
    }

    /**
     * Its ambient accent, every {@link #ACCENT_EVERY} ticks outside scenes (and not for a titan without AI: the showcase's
     * and the tests' stand-ins): water dripping off its body, a thin stream
     * from a shoulder, its claw or its trident to the ground with a small splash ring where it lands (instead of vanilla's
     * drips, which hung round it as loose pixels).
     */
    private void dripAccent() {
        double a = random.nextDouble() * Math.PI * 2, r = getBbWidth() * stageSize() * (0.35 + 0.15 * random.nextDouble());
        Vec3 from = position().add(Math.cos(a) * r, getBbHeight() * stageSize() * (0.45 + 0.3 * random.nextDouble()), Math.sin(a) * r);
        Vec3 land = waterTop(ground(from.x, from.z, getY()));
        if (from.y - land.y < 0.6) return;
        fx(Fx2.tube(from, land, DRIP_RADIUS, 12).inner(0.09));
        fx(Fx2.pool(land, DRIP_SPLASH, 12).inner(0.3).height(0.15));
    }

    /** How far the stage burst's swell races out (blocks) and in how many ticks (most of it after the title card). */
    public static final double BURST_SWELL = 17;
    public static final int BURST_SWELL_TICKS = 64, BURST_SWELL_AFTER = 44;

    /** The drip accent's stream radius and its splash ring's (what tells an accent from an attack's effect). */
    private static final float DRIP_RADIUS = 0.05f, DRIP_SPLASH = 0.7f;

    /** Whether a spec is one of its ambient accents (a drip's stream or splash), not an attack's effect: a GameTest hook. */
    public static boolean accent(Fx2.Spec s) {
        return (s.kind() == Fx2.Kind.TUBE && s.width() == DRIP_RADIUS) || (s.kind() == Fx2.Kind.POOL && s.width() == DRIP_SPLASH && s.inner() == 0.3f);
    }


    /**
     * The stage change's clip tick on which the trident strikes the ground and the tide surges: the clip's
     * {@link #PHASE_SURGE}, as the scene counts ({@link #sceneTickOf}: its lag, and a plain stage change's faster clip).
     */
    public int tideSurgeTick() {
        return sceneTickOf(BossScene.TRANSITION, PHASE_SURGE);
    }

    /**
     * Water thrown up where the trident struck (in front of the titan, at its right) and a ring of churned water running
     * out over the ground ({@link #surgeSheet}, wider for the higher surge, {@code rings} 2): the tide's surge, low and
     * away from the body.
     */
    private void surgeRing(int rings) {
        Vec3 butt = modelPoint(TRIDENT_BUTT);
        Vec3 g = floor(position());
        Vec3 at = waterTop(ground(butt.x, butt.z, g.y));
        // water thrown up where the butt strikes: a short burst straight up, falling back
        fx(Fx2.tube(at, at.add(0, 2.0 + 0.7 * rings, 0), 0.5, 10).inner(0.18));
        sl().sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.3, at.z, 12, 0.3, 0.1, 0.3, 0.3);
        surgeSheet(g, rings);
        playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.6f);
    }

    /**
     * The surge running out over the water (or the ground): a ring of churned water racing out from the titan to its
     * radius, low and away from the body, wider the higher the surge ({@code size} 1 or 2: 4.5 or 6.5 blocks). One ring a
     * surge (two put the stage-3 rise over the budget with four players: a ring pool costs as much as its disc); the
     * second layer of the tide brings its own.
     */
    private void surgeSheet(Vec3 g, int size) {
        double r = 4.5 + 2 * (Math.max(1, size) - 1);
        fx(Fx2.pool(waterTop(ground(g.x, g.z, g.y + 0.5)), r, 18).inner(r * 0.7).height(0.4));
    }

    /**
     * Finds a standing tide again after a reload, or after its chunk came back into reach before it unloaded
     * ({@link #tideHandedOff}: first thing, so nothing it does this tick sees the tide it handed off); from then on
     * {@link TideWatch} checks it as each level tick begins.
     */
    @Override
    public void tick() {
        if (tideHandedOff && !level().isClientSide && !isRemoved()) {
            tideHandedOff = false;
            tideScanned = false;
        }
        super.tick();
        if (!level().isClientSide && !isRemoved() && !tideScanned) scanTide();
        // the stage-3 sea storm runs on as long as it fights (also after a reload, which drops every effect), and moves
        // with the fight; the ambient drips, outside scenes
        if (!level().isClientSide && phase() >= 2 && isAlive() && scene() != BossScene.DEATH && tickCount % 20 == 0) seaStorm();
        if (!level().isClientSide && isAlive() && !isNoAi() && scene() == BossScene.NONE && tickCount % ACCENT_EVERY == 0) dripAccent();
    }

    /** Its bubbles and tridents go with it (discarded, killed, or the death scene over); its effects end with it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            WATCHED.remove(this);
            popBubbles();
            for (ThrownTrident tr : tridents) tr.discard();
            tridents.clear();
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------ animations, the intro and the death

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * Ticks of the "intro" clip (tools/art/titans/tide_titan_anims.py reads them from the timings export): the titan
     * crouches inside a whirl of water, which tightens round it as it shudders ({@link #INTRO_SWIRLS}), surges up out of
     * it ({@link #INTRO_SURGE}: the water flies apart) and later drives its trident's butt into the ground
     * ({@link #INTRO_SLAM}: a splash runs out; only in the full intro, the veterans' 40 ticks end before it).
     */
    public static final List<Integer> INTRO_SWIRLS = List.of(6, 11);
    public static final int INTRO_SURGE = 16, INTRO_SLAM = 88;
    /** Clip tick of "phase2" and "phase3" on which the trident's butt strikes the ground and the tide surges up. */
    public static final int PHASE_SURGE = 14;
    /**
     * Where the trident's butt strikes the ground (model pixels, Bedrock axes: in front of it, at its right): the stage
     * changes, rising_tide and the intro's slam. Exported as the point "trident_butt"; the clips put the butt there.
     */
    public static final Vec3 TRIDENT_BUTT = new Vec3(-17, 0, -17);

    /** The intro's vortex: its top and bottom radius and its height round the crouched titan (blocks). */
    private static final double VORTEX_TOP = 2.6, VORTEX_BOTTOM = 1.75, VORTEX_HEIGHT = 5.2;
    /** Ticks the vortex's water takes to fly apart and drain away after the surge. */
    public static final int WHIRL_FLIGHT = 12;
    /** Arcs of water flung off the vortex as the titan surges out of it. */
    public static final int WHIRL_ARCS = 8;

    /** The intro's vortex while it stands (server), or {@link Fx2.Handle#NONE}: a GameTest hook. */
    private Fx2.Handle introVortex = Fx2.Handle.NONE;

    /** The intro's vortex of water while it stands round the titan, or {@link Fx2.Handle#NONE} (a GameTest hook). */
    public Fx2.Handle introVortex() {
        return introVortex;
    }

    /** Intro tick on which the titan surges out of its whirl: the clip's {@link #INTRO_SURGE}, as the scene counts. */
    public int whirlSurge() {
        return sceneTickOf(BossScene.INTRO, INTRO_SURGE);
    }

    /**
     * The intro: the titan wakes crouched inside a vortex of water (a spinning funnel of water round it, its streaks
     * spiralling), which closes in on it as it shudders ({@link #INTRO_SWIRLS}: bubbles boil up inside); on
     * {@link #whirlSurge()} the titan surges up and the water flies apart: the vortex is gone and arcs of water are flung
     * out off it, turned away from the side it faces (the players, and the title card under it), landing within
     * {@link #WHIRL_FLIGHT} ticks, a ring of water running out over the ground. In the full intro the trident's butt
     * strikes the ground on {@link #INTRO_SLAM} (the surge's burst and ring). All on the ticks the clip shows them
     * ({@link #sceneTickOf}). A titan removed mid-intro takes its effects with it (removal ends them); they never
     * survive a reload either.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        int surge = whirlSurge();
        Vec3 base = waterTop(floor(position()));
        introVortex = fx(Fx2.funnel(base, VORTEX_TOP, VORTEX_HEIGHT, surge + 3).inner(VORTEX_BOTTOM).with(Fx2.COUNTER_CLOCKWISE));
        playSound(SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, 2.5f, 0.5f);
        // laterUnlessRemoved, not laterUnlessDead: a titan killed mid-intro still surges out of its whirl. Gone
        // (discarded), its effects went with it.
        int[] swirls = INTRO_SWIRLS.stream().mapToInt(k -> sceneTickOf(BossScene.INTRO, k)).toArray();
        for (int at : swirls) laterUnlessRemoved(at, () -> bubbleUp(s));
        laterUnlessRemoved(surge, () -> burstWhirl(s));
        int slam = sceneTickOf(BossScene.INTRO, INTRO_SLAM);
        if (slam < ticks) laterUnlessRemoved(slam, () -> surgeRing(1));
    }

    /** A shudder in the whirl: water boils up inside it. */
    private void bubbleUp(ServerLevel s) {
        Vec3 c = position();
        s.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, c.x, c.y + 0.3, c.z, 10, 1.2, 0.4, 1.2, 0.2);
        playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 2f, 0.6f);
    }

    /**
     * The surge: the vortex is gone, {@link #WHIRL_ARCS} arcs of water are flung out and down off it (jets arcing from
     * round the titan's shoulders to the ground a few blocks out, falling apart as they land), and a ring of water runs
     * out over the ground. Arcs on the side the titan faces fly out sideways and a little back instead, so nothing flies at
     * the players watching or across the title card under the titan.
     */
    private void burstWhirl(ServerLevel s) {
        introVortex.stop();
        introVortex = Fx2.Handle.NONE;
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        Vec3 side = new Vec3(-front.z, 0, front.x);
        Vec3 c = position(), g = waterTop(floor(c));
        for (int k = 0; k < WHIRL_ARCS; k++) {
            double a = Math.PI * 2 * (k + random.nextDouble() * 0.4) / WHIRL_ARCS;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            if (dir.dot(front) > 0) { // out to the nearer side and a little back instead: clear of the card below it
                double toSide = dir.dot(side) >= 0 ? 1 : -1;
                dir = side.scale(toSide).add(front.scale(-0.35)).normalize();
            }
            Vec3 from = c.add(dir.scale(VORTEX_TOP * 0.8)).add(0, 1.6 + random.nextDouble() * 1.4, 0);
            Vec3 land = ground(c.x + dir.x * (3.6 + random.nextDouble() * 1.6), c.z + dir.z * (3.6 + random.nextDouble() * 1.6), c.y);
            fx(Fx2.tube(from, waterTop(land), 0.34, WHIRL_FLIGHT).height(0.9 + random.nextDouble() * 0.6).inner(0.16));
        }
        fx(Fx2.pool(g, 4.8, WHIRL_FLIGHT + 8).inner(2.8).height(0.4));
        s.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 1.5, c.z, 20, 1.6, 1.2, 1.6, 0.4);
        playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.5f);
        playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2f, 0.6f);
    }

    /**
     * Ticks of the "death" clip (tide_titan_anims.py reads them from the timings export): it drops to its knees
     * ({@link #DEATH_KNEES}), its trident runs off as water ({@link #DEATH_TRIDENT}), it collapses forward onto its hands
     * ({@link #DEATH_FALL}) and dissolves into water ({@link #DEATH_DISSOLVE}; gone 16 ticks later).
     */
    public static final int DEATH_KNEES = 24, DEATH_TRIDENT = 36, DEATH_FALL = 80, DEATH_DISSOLVE = 96;
    /** Where those happen on the model (model pixels): its knees, the trident's middle, its hands as it falls. */
    private static final List<Vec3> DEATH_KNEES_AT = List.of(new Vec3(-7.5, 1, 5), new Vec3(7.5, 1, 5));
    private static final Vec3 DEATH_TRIDENT_AT = new Vec3(-27, 14, -9), DEATH_FALL_AT = new Vec3(0, 1, -30);

    /** The water its body collapses into: how far it spreads (blocks) and how long it lies before it has drained. */
    public static final double DEATH_POOL = 4.6;
    public static final int DEATH_POOL_TICKS = 46;

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body): a spray of water as the blow
     * rocks it, water splashing out round each knee as it drops onto them, its trident running off as a stream of water
     * pouring to the ground, water splashing out where its hands land as it collapses, and as it dissolves its body
     * slumps into a mound of water that bursts, spreading over the ground as a sheet of water ({@link #DEATH_POOL}) that
     * drains away, a ring of water racing out ahead of it. Each fires on the tick the clip shows its beat
     * ({@link #sceneTickOf}), in the plain 80-tick death too. Small and off the body until it dissolves.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // Worked out once as the death begins (also for a titan loaded mid-death): the scene's speed is fixed.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        if (deathTime == beats.blow()) {
            Vec3 p = modelPoint(new Vec3(0, 40, -12)); // just before its chest
            sl.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 10, 0.5, 0.4, 0.5, 0.2);
        }
        if (deathTime == beats.knees()) {
            for (Vec3 at : DEATH_KNEES_AT) {
                Vec3 p = modelPoint(at);
                fx(Fx2.pool(waterTop(ground(p.x, p.z, getY())), 1.3, 12).inner(0.5).height(0.3));
            }
            playSound(SoundEvents.GENERIC_SPLASH, 1.6f, 0.6f);
        }
        if (deathTime == beats.trident()) {
            Vec3 p = modelPoint(DEATH_TRIDENT_AT);
            Vec3 g = waterTop(ground(p.x, p.z, getY()));
            if (p.y - g.y > 0.5) fx(Fx2.tube(p, g, 0.2, 16).inner(0.42));
            fx(Fx2.pool(g, 1.3, 24).height(0.25));
            playSound(SoundEvents.BUCKET_EMPTY, 2f, 0.6f);
        }
        if (deathTime == beats.fall()) {
            Vec3 p = modelPoint(DEATH_FALL_AT);
            fx(Fx2.pool(waterTop(ground(p.x, p.z, getY())), 1.8, 14).inner(0.7).height(0.35));
            playSound(SoundEvents.GENERIC_SPLASH, 2f, 0.5f);
        }
        if (deathTime == beats.dissolve()) {
            Vec3 c = waterTop(floor(position()));
            fx(Fx2.dome(c, 2.1, 16).height(1.5));                                   // the body slumps into water, bursting
            fx(Fx2.pool(c, DEATH_POOL, DEATH_POOL_TICKS).height(0.3));               // the sheet of water, draining
            fx(Fx2.pool(c, DEATH_POOL + 1.2, 18).inner(DEATH_POOL - 0.6).height(0.4)); // its edge racing out
            sl.sendParticles(ParticleTypes.SPLASH, c.x, c.y + 0.6, c.z, 16, 1.2, 0.4, 1.2, 0.2);
            playSound(SoundEvents.GENERIC_SPLASH, 3f, 0.4f);
            playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 2f, 0.5f);
        }
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow (clip tick 2), the knees, the
     * trident, the fall and the dissolve ({@link #deathDissolveTick()}).
     */
    private record DeathBeats(int blow, int knees, int trident, int fall, int dissolve) {
        static DeathBeats of(TideTitan t) {
            return new DeathBeats(t.sceneTickOf(BossScene.DEATH, 2), t.sceneTickOf(BossScene.DEATH, DEATH_KNEES),
                    t.sceneTickOf(BossScene.DEATH, DEATH_TRIDENT), t.sceneTickOf(BossScene.DEATH, DEATH_FALL), t.deathDissolveTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** The DEATH scene tick on which it dissolves into water (the clip's {@link #DEATH_DISSOLVE}), in either mode. */
    public int deathDissolveTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_DISSOLVE);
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
     * The timings the clips are made to beyond each attack's windows (tide_titan_anims.py reads them): where the
     * trident's butt strikes, the moments inside an attack (the crest's end, the whirlpool's stings, the lunge's end, the
     * volley's arrival, the jet's hits, the second layer of the tide, the tsunami's end, the undertow's crash), and the
     * moments of the intro, stage-change and death clips the server times its effects to.
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        x.point("trident_butt", TRIDENT_BUTT);
        x.beat("attack.tidal_wave", "crest_end", attack("tidal_wave").impactTick() + WAVE_STEPS - 1);
        BossAttack whirlpool = attack("whirlpool");
        x.beat("attack.whirlpool", "stings", every(whirlpool, WHIRL_EVERY));
        x.beat("attack.whirlpool", "whirl_end", whirlpool.impactTick() + whirlpool.activeTicks() - 1);
        x.beat("attack.riptide_lunge", "lunge_end", attack("riptide_lunge").impactTick() + LUNGE_TICKS - 1);
        x.beat("attack.trident_volley", "arrive", attack("trident_volley").impactTick() + VOLLEY_FLIGHT);
        BossAttack jet = attack("water_jet");
        x.beat("attack.water_jet", "hits", every(jet, JET_EVERY));
        x.beat("attack.water_jet", "jet_end", jet.impactTick() + jet.activeTicks() - 1);
        x.beat("attack.rising_tide", "second_layer", attack("rising_tide").impactTick() + TIDE_LAYER_DELAY);
        x.beat("attack.tsunami", "wave_end", attack("tsunami").impactTick() + TSUNAMI_STEPS - 1);
        x.beat("attack.undertow", "crash", attack("undertow").impactTick() + UNDERTOW_PULL);
        x.beat("intro", "swirls", INTRO_SWIRLS.stream().mapToInt(Integer::intValue).toArray());
        x.beat("intro", "surge", INTRO_SURGE);
        x.beat("intro", "slam", INTRO_SLAM);
        x.beat("phase2", "surge", PHASE_SURGE);
        x.beat("phase3", "surge", PHASE_SURGE);
        x.beat("death", "knees", DEATH_KNEES);
        x.beat("death", "trident", DEATH_TRIDENT);
        x.beat("death", "fall", DEATH_FALL);
        x.beat("death", "dissolve", DEATH_DISSOLVE);
        exportWalk(x);
    }

    /** The ticks of an attack's ACTIVE on which a hit repeating every {@code every} ticks lands (from its impact on). */
    private static int[] every(BossAttack a, int every) {
        int n = (a.activeTicks() + every - 1) / every;
        int[] out = new int[n];
        for (int k = 0; k < n; k++) out[k] = a.impactTick() + k * every;
        return out;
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
        // the spout: a jet of water shooting up under it, its head with the throw
        Vec3 under = waterTop(groundUnder(target));
        fx(Fx2.tube(under, under.add(0, SPOUT_ROOM, 0), 0.7, 14).inner(0.3));
        s.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + 0.3, target.getZ(), 16, 0.4, 0.3, 0.4, 0.4);
        playSound(SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, 2f, 0.6f);
        if (target instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.celestialascent.hint.tide_spout").withColor(stageColor()), true);
        }
        return true;
    }
}
