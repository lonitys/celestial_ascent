package com.celestialascent.titans;

import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossArtifacts;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.LineWall;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.SpreadingRings;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Frost Titan (400 HP), the pilot of the boss overhaul: the first boss on the 2.0 framework and the worked example the
 * other bosses follow (docs/bosses2/FROST-PILOT-NOTES.md has the patterns, the pitfalls and the timing table its
 * animations are made to).
 *
 * <p>Moveset by stage (phase 0, 1, 2):
 * <ul>
 *   <li>stage 1: slam, ice_spikes, frost_breath, frozen_grasp (gap closer), icicle_volley (anti-air);</li>
 *   <li>stage 2 adds blizzard, glacier_wall and avalanche;</li>
 *   <li>stage 3 adds absolute_zero (the ultimate) and shatter, and slam becomes slam_triple (its variant). The combo
 *       glacial_shatter chains slam_triple, ice_spikes and shatter.</li>
 * </ul>
 * Every attack runs WINDUP (its warning zone fills), ACTIVE (the hit lands on the first tick, {@code onImpact}) and
 * RECOVERY (the player's opening). Its arena: the ground freezes as each stage begins (radius {@link #FREEZE_RADIUS}),
 * and glacier walls stand for {@link #wallTicks()} ticks, as saved, timed arena edits. Without arena edits (config, mob
 * griefing, claims) the same moments become steady hazards that slow (and on a wall's line hurt). Its frost (walls,
 * stage-3 spikes, frost lines) is kept under the artifact tag {@link #FROST}, which shatter bursts. A hidden target's
 * cover is broken.
 *
 * <p>It has the full 2.0 animation set ({@link #fullAnimationSet}): a stand and a walk loop per stage, the intro (it
 * breaks out of an ice shell, {@link #onIntro}), both stage changes, the stagger, the death, and one clip per attack,
 * each as long as its attack, its hardest pose on the impact tick (tools/art/titans/frost_titan_anims.py).
 */
public class FrostTitan extends TitanBoss {
    private static final BlockState PACKED_ICE = Blocks.PACKED_ICE.defaultBlockState();
    private static final BlockState BLUE_ICE = Blocks.BLUE_ICE.defaultBlockState();
    private static final BlockState SNOW = Blocks.SNOW.defaultBlockState();

    /** The artifact and arena-edit tag of the titan's frost: what shatter bursts. */
    public static final String FROST = "frost";

    // ---- arena ----
    /** Radius (blocks) of the ground that freezes as each stage begins; index: the new phase (stage 2, stage 3). */
    public static final int[] FREEZE_RADIUS = {0, 8, 16};
    /** Ticks the frost takes per block outward, so it spreads during the stage change (faster when the scene is short). */
    public static final int FREEZE_STEP = 2;
    /** The freeze counts as refused when fewer than this share of the ground it should change could change. */
    public static final double FREEZE_MIN_SHARE = 0.25;
    /** Ticks the frost field of a refused freeze (no arena edits) lasts. */
    public static final int FREEZE_FALLBACK_TICKS = 100;
    /** Ticks a glacier wall stands before it melts (its timed edits end), unless shatter bursts it first. */
    public static final int WALL_TICKS = 600;
    /** Ticks the frost line of a refused glacier wall lasts. */
    public static final int WALL_FALLBACK_TICKS = 300;
    /** Each glacier wall runs from this far from the titan to that far, and is this many blocks high. */
    public static final double WALL_FROM = 3, WALL_TO = 14;
    public static final int WALL_HEIGHT = 3;
    /** Shatter hurts everything within about this many blocks of the titan's frost. */
    public static final double SHATTER_REACH = 3;
    /** Ticks the titan's ice spikes stand in stage 3, where shatter can burst them. */
    public static final int SPIKE_LINGER = 120;
    /** The slam's hit (stages 1 and 2), the titan's hardest; the one-shot cap's test strikes with it. */
    public static final float SLAM_DAMAGE = 14;

    // ---- frozen grasp ----
    /** Farthest the titan slides toward its target for the grasp (blocks), and how far short of it it stops. */
    public static final double GRASP_SLIDE = 16, GRASP_STOP = 2.5;
    /** Radius of the grasp around where the titan stops, and how far it throws (blocks). */
    public static final double GRASP_REACH = 4, GRASP_THROW = 10;
    /** Ticks the grasp holds its victim frozen before the throw. */
    public static final int GRASP_HOLD = 20;
    /**
     * The grasp's hand, in model pixels (Bedrock axes: +x the model's left, +y up, -z its front): the point of the right
     * fist the "attack.frozen_grasp" clip holds still through the hold. The clip (tools/art/titans/frost_titan_anims.py)
     * reads this very line, so the victim and the hand cannot drift apart.
     */
    public static final Vec3 GRASP_GRIP = new Vec3(-4, 33, -25);
    /** The share of the victim's height that sits in the hand (its chest, for a player). */
    public static final double GRASP_HELD_AT = 0.6;
    private static final int GRASP_WINDUP = 18, GRASP_SLIDE_FROM = 8;
    /** Horizontal and upward speed of the throw: about {@link #GRASP_THROW} blocks through the air and a short slide. */
    private static final double THROW_SPEED = 1.12, THROW_LIFT = 0.5;

    // ---- other timings shared by onStart, onTick and later() ----
    private static final int SPIKE_STEP = 2, SPIKE_SEGMENTS = 12;
    private static final double SPIKE_SPACING = 1.4, SPIKE_HALF_WIDTH = 1.2;
    private static final int TRIPLE_GAP = 13;
    private static final int AVALANCHE_FALL = 8;
    private static final double AVALANCHE_LENGTH = 20, AVALANCHE_HALF_WIDTH = 1.5;
    private static final int BLIZZARD_SPIKE = 14, BLIZZARD_SPIKES_MAX = 8;
    private static final double BLIZZARD_RADIUS = 14;
    private static final int ZERO_STEP = 20, ZERO_CHECKS = 4;
    private static final double ZERO_RADIUS = 24, ZERO_STILL = 2;
    private static final int VOLLEY_FLIGHT = 5;
    private static final double VOLLEY_RANGE = 40;

    // ---- real effects (Fx 2.0, stage c) ----
    /** The blizzard's snow: as tall as it stands, and how thick it falls (its material's own density times this). */
    public static final double BLIZZARD_HEIGHT = 18, BLIZZARD_DENSITY = 2.0;
    /** How far the blizzard's frost sheet creeps out round the titan under it (blocks). */
    public static final double BLIZZARD_FROST = 9;
    /** The frost breath's jet of ice crystals: its radius at the mouth and where it ends; it leaves this long before the impact. */
    public static final double BREATH_JET_RADIUS = 0.3, BREATH_JET_END = 0.95;
    public static final int BREATH_LEAD = 8;
    /** absolute_zero's diamond dust: a slow, thin snow over its whole reach; and the frost sheet round the titan. */
    public static final double ZERO_DUST_DENSITY = 0.7, ZERO_FROST = 5;
    /** Crystal clusters closing in round each still zone (short crystal walls across its edge). */
    public static final int STILL_CLUSTERS = 3;
    /** Its ambient accent (a few ice shards breaking off its crown) every this many ticks, outside scenes. */
    public static final int ACCENT_EVERY = 24;
    /** Where its crown stands on the model (model pixels): the accent's shards break off there. */
    private static final Vec3 CROWN = new Vec3(0, 66, -11);
    /** The glacier walls' crystals stand on the wall's top and lean out over it (looks only: the blocks are the wall). */
    public static final double WALL_CRYSTAL_HEIGHT = 1.8;

    public FrostTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override public Element element() { return Element.FROST; }
    @Override public double baseMaxHealth() { return 400; }
    /** No ambient particles: vanilla's snowflakes were the dull kind; its accent is real ice ({@link #crownAccent}). */
    @Override protected ParticleOptions ambientParticle() { return null; }
    @Override protected EntityType<? extends BossMinion> minionType() { return Titans.FROST_SHARDLING.get(); }

    private ServerLevel sl() { return (ServerLevel) level(); }

    private void chill(LivingEntity e, int freezeTicks, int slowAmp) {
        e.setTicksFrozen(Math.min(e.getTicksFrozen() + freezeTicks, 400));
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, slowAmp), this);
    }

    // ---- per-run state, set in each attack's onStart ----
    private Vec3 graspFrom, graspTo, graspAim;
    private Telegraph graspZone;
    private LivingEntity held;
    /** Where the running attack was aimed from and toward (flat), and the zone it showed. */
    private Vec3 aimFrom, aimDir;
    private Telegraph aimZone;
    private final List<WallPlan> wallPlans = new ArrayList<>();
    /** absolute_zero: each player's circle at the last check; still inside it at the next one, they freeze. */
    private final Map<UUID, Telegraph> stillZones = new HashMap<>();
    /**
     * The crystals of its frost standing (the stage-3 spikes and rings, the glacier walls' crystals, the frost lines), with
     * where each bursts from: shatter stops them and bursts each into ice shards.
     */
    private final List<FrostFx> frostFx = new ArrayList<>();

    /** One piece of frost's crystals: its effect, the line it stands along (a point: from = to), whether a glacier wall's. */
    private record FrostFx(Fx2.Handle handle, Vec3 from, Vec3 to, boolean wall) {}

    @Override
    protected void registerAttacks() {
        registerStageOne();
        registerStageTwo();
        registerStageThree();
        // Stage 3: the slam's three waves raise frost spikes, the spike line adds more, then all of it bursts.
        combos.add(BossCombo.of("glacial_shatter", "slam_triple", "ice_spikes", "shatter").phase(2).weight(10).cooldown(400).range(0, 6));
    }

    private void registerStageOne() {
        // A two-fisted slam around itself. Stages 1 and 2: stage 3 has slam_triple instead.
        attacks.add(BossAttack.of("slam").phases(0, 1).range(0, 5.5).cooldown(70).weight(14)
                .windup(18).active(4).recovery(16)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), 5);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> {
                    slamHit(aimZone, SLAM_DAMAGE, 1.2);
                    spikeRing(floor(position()), 3.5, 10, 26, false);
                }));

        // A line of spikes races out toward the target. In stage 3 the spikes stay, for shatter.
        attacks.add(BossAttack.of("ice_spikes").range(3, 18).cooldown(80).weight(12)
                .windup(14).active(SPIKE_STEP * SPIKE_SEGMENTS).recovery(14)
                .onStart((b, t, i) -> {
                    aimFrom = position();
                    aimDir = flatDirTo(t);
                    aimZone = spikeLine(0, SPIKE_SEGMENTS);
                    telegraph(aimZone);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(aimFrom.add(aimDir));
                })
                .onImpact((b, t, i) -> spikeWave()));

        // A freezing cone, aimed as it starts: step out of it. While it breathes, the cone is a channel: it goes with the
        // breath however the breath ends (its target lost or dead, a stagger, a scene).
        attacks.add(BossAttack.of("frost_breath").range(0, 9).cooldown(120).weight(10)
                .windup(12).active(36).recovery(16)
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    aimZone = Telegraph.cone(floor(position().add(aimDir.scale(0.8))), aimDir, 30, 9.5);
                    telegraph(aimZone);
                    playSound(SoundEvents.POWDER_SNOW_STEP, 2f, 0.4f);
                    BossAttack a = b.currentAttack();
                    // onStart runs a tick before onTick(0): the jet leaves the mouth BREATH_LEAD ticks before the impact
                    later(1 + a.impactTick() - BREATH_LEAD, () -> breathFx(a.activeTicks()));
                })
                .onTick((b, t, i) -> {
                    holdFacing(position().add(aimDir));
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    if (i % 4 == 0) {
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            hitTarget(e, 2.5f);
                            chill(e, 14, 2);
                        }
                    }
                    if (i % 8 == 0) playSound(SoundEvents.POWDER_SNOW_STEP, 2f, 0.5f);
                })
                .onImpact((b, t, i) -> telegraphChannel(aimZone, b.currentAttack().activeTicks())));

        // Gap closer: skates to its target, grabs whoever is in reach, swings round and hurls them into the arena.
        attacks.add(BossAttack.of("frozen_grasp").gapCloser().range(0, 20).cooldown(200).weight(8)
                .windup(GRASP_WINDUP).active(GRASP_HOLD + 2).recovery(18)
                .when((b, t) -> isEnemy(t)) // never skates after a target it could not grab (creative)
                .onStart((b, t, i) -> {
                    hint("frozen_grasp");
                    aimDir = flatDirTo(t);
                    graspFrom = position();
                    graspTo = position().add(aimDir.scale(graspSlide(horizontalDistance(t))));
                    graspAim = t.position();
                    graspZone = Telegraph.circle(floor(graspTo), GRASP_REACH);
                    telegraph(graspZone);
                    held = null;
                    playSound(SoundEvents.PLAYER_HURT_FREEZE, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (i < GRASP_WINDUP) {
                        holdFacing(graspAim);
                        // The skate: the same step every tick (blocked by walls, up steps), so it arrives as the windup
                        // ends and keeps no momentum into the hold.
                        if (i >= GRASP_SLIDE_FROM) {
                            Vec3 step = graspTo.subtract(graspFrom).scale(1.0 / (GRASP_WINDUP - GRASP_SLIDE_FROM));
                            move(MoverType.SELF, new Vec3(step.x, 0, step.z));
                        }
                        return;
                    }
                    // The hold: it turns half round, its victim frozen in its grip.
                    float turn = 180f * Math.min(1f, (i - GRASP_WINDUP + 1) / (float) GRASP_HOLD);
                    Vec3 facing = aimDir.yRot(-turn * Mth.DEG_TO_RAD);
                    holdFacing(position().add(facing)); // turns the body too: the hand goes round with it
                    if (held != null) pin(held);
                })
                .onImpact((b, t, i) -> {
                    setDeltaMovement(0, getDeltaMovement().y, 0); // plants its feet
                    held = graspVictim();
                    if (held == null) {
                        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.5f, 0.5f);
                        return;
                    }
                    LivingEntity victim = held;
                    victim.stopRiding(); // out of a boat or off a horse: the titan holds the rider alone
                    hitTarget(victim, 8);
                    Vec3 grip = modelPoint(GRASP_GRIP);
                    fx(Fx2.debris(grip, floor(grip), 1.6, Fx2.Piece.ICE_SHARD, 22).count(8).height(0.8));
                    victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), victim.getTicksRequiredToFreeze() + 2 * GRASP_HOLD));
                    playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.4f);
                    Vec3 back = aimDir.scale(-1); // where it faces once it has turned half round: into the arena it came from
                    later(GRASP_HOLD, () -> throwVictim(victim, back));
                })
                // Cut short (a stagger, a stage change, its target lost): the victim is let go, not thrown.
                .onEnd((b, t, i) -> held = null));

        // Anti-air: icicles flung at a flying or perched target, which they pull down (grounded).
        attacks.add(BossAttack.of("icicle_volley").antiAir().range(0, VOLLEY_RANGE).cooldown(120).weight(10)
                .windup(12).active(VOLLEY_FLIGHT + 1).recovery(14)
                .when((b, t) -> airborne(t))
                .onStart((b, t, i) -> {
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2.5f, 0.6f);
                    // The warning goes to the one it is aimed at, not to everyone on the ground.
                    if (t instanceof Player p) {
                        p.displayClientMessage(Component.translatable("message.celestialascent.hint.icicle_volley").withColor(stageColor()), true);
                    }
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(t.position());
                })
                .onImpact((b, t, i) -> volley(t)));
    }

    private void registerStageTwo() {
        // A storm around it, its reach a channel while it lasts: snow that chills and stings within it, and ice spikes
        // under every creature in it.
        // The storm itself: a blizzard of driven snow over its reach (whiteout inside, a wall of haze from outside), building
        // through the windup, and a frost sheet creeping out over the ground under it.
        attacks.add(BossAttack.of("blizzard").phase(1).range(0, 22).cooldown(200).weight(9).persists()
                .windup(16).active(60).recovery(20)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), BLIZZARD_RADIUS);
                    telegraph(aimZone);
                    BossAttack a = b.currentAttack();
                    attackFx(blizzardSpec(aimZone.origin(), a.impactTick() + a.activeTicks() + 10));
                })
                .onImpact((b, t, i) -> {
                    telegraphChannel(aimZone, b.currentAttack().activeTicks());
                    attackFx(Fx2.pool(aimZone.origin(), BLIZZARD_FROST, b.currentAttack().activeTicks() + 10).material(Fx2.Material.ICE));
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    int k = i - b.currentAttack().impactTick();
                    // The storm stings within the radius it shows.
                    if (k % 5 == 0) {
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            strikeHazard(e, 2);
                            chill(e, 12, 1);
                        }
                    }
                    // A spike under each creature every 12 ticks (at most 8); the last ones land before the storm ends.
                    if (k % 12 == 6 && k + BLIZZARD_SPIKE < b.currentAttack().activeTicks()) {
                        int n = 0;
                        for (LivingEntity e : enemiesIn(aimZone)) {
                            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not armour stands
                            if (n++ >= BLIZZARD_SPIKES_MAX) break;
                            blizzardSpike(e);
                        }
                    }
                    if (k % 20 == 0) playSound(SoundEvents.ELYTRA_FLYING, 1.5f, 0.6f);
                }));

        // Three walls of ice rise from it through the arena and split it; they melt after wallTicks(). From tier IV they
        // stand 900 ticks against its 500 cooldown, and a new wall crossing a standing one would rise on its top (6 high,
        // impassable): from tier IV it waits until none of its walls stand (wallsStand). Tiers I to III are unchanged.
        attacks.add(BossAttack.of("glacier_wall").phase(1).range(0, 24).cooldown(500).weight(7)
                .windup(20).active(6).recovery(18)
                .when((b, t) -> !activeTier().longerHazards() || !wallsStand())
                .onStart((b, t, i) -> {
                    hint("glacier_wall");
                    planWalls(t);
                    for (WallPlan w : wallPlans) telegraph(w.zone());
                    playSound(SoundEvents.GLASS_PLACE, 2f, 0.4f);
                })
                .onImpact((b, t, i) -> raiseWalls()));

        // A wide line of icicles falling from the sky, toward and past the target.
        attacks.add(BossAttack.of("avalanche").phase(1).range(4, 22).cooldown(110).weight(10)
                .windup(20).active(4).recovery(18)
                .onStart((b, t, i) -> {
                    aimDir = flatDirTo(t);
                    Vec3 from = floor(position().add(aimDir.scale(2)));
                    aimZone = Telegraph.line(from, from.add(aimDir.scale(AVALANCHE_LENGTH)), AVALANCHE_HALF_WIDTH);
                    telegraph(aimZone);
                    // The icicles leave the sky so that they land on the impact (onStart runs a tick before onTick(0)).
                    Telegraph zone = aimZone;
                    Vec3 dir = aimDir;
                    later(1 + b.currentAttack().impactTick() - AVALANCHE_FALL, () -> icicleRain(zone, dir));
                    playSound(SoundEvents.ELYTRA_FLYING, 2f, 1.4f);
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() == BossAttack.Window.WINDUP) holdFacing(position().add(aimDir));
                })
                .onImpact((b, t, i) -> {
                    for (LivingEntity e : enemiesIn(aimZone)) {
                        strikeHazard(e, 10);
                        chill(e, 80, 1);
                    }
                    avalancheLands(aimZone, aimDir);
                    playSound(SoundEvents.GLASS_BREAK, 2f, 0.6f);
                    playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.4f);
                }));
    }

    private void registerStageThree() {
        // The slam's stage-3 form: three waves, in, out, in. The last raises frost spikes around it.
        attacks.add(BossAttack.of("slam_triple").variantOf("slam").phase(2).range(0, 6).cooldown(90).weight(14)
                .windup(16).active(2 * TRIPLE_GAP + 4).recovery(18)
                .onStart((b, t, i) -> {
                    aimZone = Telegraph.circle(floor(position()), 4.5);
                    telegraph(aimZone);
                })
                .onImpact((b, t, i) -> tripleSlam()));

        // Ultimate: whoever stands still freezes solid. Each player's circle shows where not to stay.
        attacks.add(BossAttack.of("absolute_zero").ultimate().phase(2).range(0, ZERO_RADIUS).cooldown(400).weight(9).persists()
                .windup(ZERO_STEP).active(ZERO_STEP * (ZERO_CHECKS - 1) + 10).recovery(10)
                .onStart((b, t, i) -> {
                    hint("absolute_zero");
                    playSound(SoundEvents.GLASS_BREAK, 3f, 0.3f);
                    stillZones.clear();
                    for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS)) {
                        if (!(e instanceof Player)) continue;
                        Telegraph z = Telegraph.circle(groundUnder(e), ZERO_STILL);
                        stillZones.put(e.getUUID(), z);
                        telegraph(z);
                        stillFrost(z, ZERO_STEP);
                    }
                    // the air itself freezes: diamond dust glittering down over its whole reach, a frost sheet round it
                    BossAttack a = b.currentAttack();
                    int life = a.impactTick() + a.activeTicks() + 10;
                    Vec3 c = floor(position());
                    attackFx(Fx2.volume(c, ZERO_RADIUS, 9, life).material(Fx2.Material.ICE).wind(0.8, 0, 0.4).density(ZERO_DUST_DENSITY));
                    attackFx(Fx2.pool(c, ZERO_FROST, life).material(Fx2.Material.ICE));
                })
                .onImpact((b, t, i) -> freezeCheck(ZERO_CHECKS - 1)));

        // Every bit of frost the titan left standing bursts. Zones for the frost there as it starts; the hit, for the
        // frost still there at the impact.
        attacks.add(BossAttack.of("shatter").phase(2).range(0, 24).cooldown(160).weight(10)
                .windup(20).active(4).recovery(20)
                .when((b, t) -> hasFrost())
                .onStart((b, t, i) -> {
                    hint("shatter");
                    for (Telegraph z : artifacts().zones(FROST, SHATTER_REACH)) telegraph(z);
                    playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 3f, 0.5f);
                })
                .onImpact((b, t, i) -> shatter()));
    }

    // ------------------------------------------------------------------ attack parts

    /** A slam's hit: every enemy in its zone, pushed away from the titan (with the hit's knockback, made safe), and chilled. */
    private void slamHit(Telegraph zone, float damage, double knockback) {
        if (zone == null) return;
        Vec3 c = position();
        for (LivingEntity e : enemiesIn(zone)) {
            hitTarget(e, damage);
            chill(e, 80, 1);
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(away.x * knockback, 0.35 * knockback, away.z * knockback)));
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
        frostBurst(floor(c), zone.reach(), 24);
        playSound(SoundEvents.GLASS_BREAK, 2f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 0.7f);
    }

    /**
     * A slam's frost: a frost sheet spreading over its circle and ice shards flung out from its middle, landing over it
     * (looks only; the slam's zone is its hit).
     */
    private void frostBurst(Vec3 c, double radius, int ticks) {
        if (radius <= 5.5) attackFx(Fx2.pool(c, radius, ticks).material(Fx2.Material.ICE).height(0.05)); // the wide ring wave: its crystals
        attackFx(Fx2.debris(c.add(0, 0.6, 0), c, radius * 0.8, Fx2.Piece.ICE_SHARD, ticks + 4).count((int) Math.round(6 + 2 * radius))
                .height(1.0 + 0.2 * radius));
    }

    /**
     * A ring of ice spikes around a point: clusters of ice crystals bursting up round it at {@code radius} (half as many
     * clusters as {@code count} spikes, at least 5, each a short crystal wall across the ring), standing {@code life}
     * ticks. As {@code frost} they stay {@link #spikeLinger()} ticks instead, as frost that shatter can burst (everything
     * within its reach of them).
     */
    private void spikeRing(Vec3 c, double radius, int count, int life, boolean frost) {
        int ticks = frost ? spikeLinger() : life;
        int n = Math.max(5, (count + 1) / 2);
        double turn = random.nextDouble() * Math.PI * 2, chord = 2 * Math.PI * radius / n * 0.62;
        for (int k = 0; k < n; k++) {
            double a = turn + Math.PI * 2 * k / n;
            Vec3 at = ground(c.x + Math.cos(a) * radius, c.z + Math.sin(a) * radius, c.y);
            Vec3 along = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(chord / 2);
            Fx2.Spec crystals = Fx2.wall(at.subtract(along), at.add(along), 1.6 + random.nextDouble(), ticks).material(Fx2.Material.ICE).width(0.9);
            if (frost) addFrost(new FrostFx(fx(crystals), at.subtract(along), at.add(along), false));
            else attackFx(crystals);
        }
        if (frost) artifacts().spikes(FROST, new ArrayList<>(), Telegraph.circle(c, radius).grown(SHATTER_REACH), level().getGameTime() + ticks);
    }

    /** The spike line from segment {@code first} to segment {@code last} (exclusive) of the running ice_spikes. */
    private Telegraph spikeLine(int first, int last) {
        Vec3 from = floor(aimFrom.add(aimDir.scale(SPIKE_SPACING * first + 0.7)));
        Vec3 to = from.add(aimDir.scale(SPIKE_SPACING * (last - first)));
        return Telegraph.line(from, to, SPIKE_HALF_WIDTH);
    }

    /**
     * The ice_spikes hit: segment k bursts {@code k * SPIKE_STEP} ticks after the impact, segment 0 now, a cluster of ice
     * crystals racing out along the line (a crystal wall over each pair of segments, rising as its first segment bursts).
     * The later ones come through later(), so a cancelled attack stops its wave, and a zone over the segments still to
     * come fills with the wave's front. Each enemy is hit once. In stage 3 the crystals stay as frost.
     */
    private void spikeWave() {
        Set<UUID> hit = new HashSet<>();
        Vec3 dir = aimDir;
        Vec3 origin = aimFrom;
        boolean frost = phase() >= 2;
        int linger = spikeLinger();
        if (frost) {
            Telegraph row = Telegraph.line(spikeLine(0, SPIKE_SEGMENTS).origin(), spikeLine(0, SPIKE_SEGMENTS).origin()
                    .add(dir.scale(SPIKE_SPACING * SPIKE_SEGMENTS)), 0.45);
            artifacts().spikes(FROST, new ArrayList<>(), row.grown(SHATTER_REACH), level().getGameTime() + linger);
        }
        telegraph(spikeLine(1, SPIKE_SEGMENTS), stageColor(), SPIKE_STEP * (SPIKE_SEGMENTS - 1));
        playSound(SoundEvents.GLASS_BREAK, 2f, 0.7f);
        for (int k = 0; k < SPIKE_SEGMENTS; k++) {
            int seg = k;
            Runnable burst = () -> {
                Vec3 a = ground(origin.x + dir.x * (SPIKE_SPACING * seg + 0.7), origin.z + dir.z * (SPIKE_SPACING * seg + 0.7), origin.y);
                if (seg % 2 == 0) {
                    double len = SPIKE_SPACING * Math.min(2, SPIKE_SEGMENTS - seg);
                    Fx2.Spec wall = Fx2.wall(a, a.add(dir.scale(len)), 2.2 + random.nextDouble() * 1.0, frost ? linger : 34)
                            .material(Fx2.Material.ICE).width(0.9);
                    if (frost) addFrost(new FrostFx(fx(wall), a, a.add(dir.scale(len)), false));
                    else attackFx(wall);
                }
                for (LivingEntity e : enemiesIn(Telegraph.line(a, a.add(dir.scale(SPIKE_SPACING)), SPIKE_HALF_WIDTH))) {
                    if (!hit.add(e.getUUID())) continue;
                    hitTarget(e, 11);
                    chill(e, 120, 2);
                    // The lift stretches the hit's knockback's flight: the two together are made safe.
                    e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(0, 0.6, 0)));
                    e.hasImpulse = true;
                    e.hurtMarked = true;
                }
                playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.2f, 0.6f);
            };
            if (seg == 0) burst.run();
            else later(seg * SPIKE_STEP, burst);
        }
    }

    /**
     * The three waves of slam_triple: in (now), out, in, each with its own zone filling up to it. The waves after the
     * first are nested later() calls: they belong to this attack, so a stagger stops the rest of them.
     */
    private void tripleSlam() {
        Vec3 c = floor(position());
        slamHit(aimZone, 11, 0.9);
        spikeRing(c, 3, 8, 22, false);
        Telegraph out = Telegraph.ring(c, 4.5, 8.5);
        telegraph(out, stageColor(), TRIPLE_GAP);
        later(TRIPLE_GAP, () -> {
            slamHit(out, 11, 0.9);
            spikeRing(c, 6.5, 14, 22, false);
            Telegraph in = Telegraph.circle(c, 4.5);
            telegraph(in, stageColor(), TRIPLE_GAP);
            later(TRIPLE_GAP, () -> {
                slamHit(in, 12, 1.3);
                spikeRing(c, 3.5, 8, 26, phase() >= 2);
            });
        });
    }

    /** One blizzard spike under a creature: its zone fills for BLIZZARD_SPIKE ticks, then a cluster of ice crystals bursts up. */
    private void blizzardSpike(LivingEntity e) {
        Vec3 at = groundUnder(e.getX() + random.nextGaussian() * 1.2, e.getZ() + random.nextGaussian() * 1.2, e.getY());
        Telegraph zone = Telegraph.circle(at, 1.6);
        telegraph(zone, stageColor(), BLIZZARD_SPIKE);
        later(BLIZZARD_SPIKE, () -> {
            double a = random.nextDouble() * Math.PI;
            Vec3 d = new Vec3(Math.cos(a) * 0.7, 0, Math.sin(a) * 0.7);
            attackFx(Fx2.wall(at.subtract(d), at.add(d), 3.2, 30).material(Fx2.Material.ICE).width(1.0));
            for (LivingEntity hit : enemiesIn(zone)) {
                strikeHazard(hit, 10);
                chill(hit, 100, 2);
            }
            playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.6f);
        });
    }

    /** The avalanche's icicles: they fall along its line for AVALANCHE_FALL ticks and land on the impact. */
    private void icicleRain(Telegraph zone, Vec3 dir) {
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        Vec3 from = zone.origin();
        for (double d = 0.75; d < AVALANCHE_LENGTH; d += 1.5) {
            for (double s : new double[]{-0.75, 0.75}) {
                Vec3 p = from.add(dir.scale(d + random.nextDouble() * 0.6 - 0.3)).add(side.scale(s + random.nextDouble() * 0.5 - 0.25));
                Vec3 at = ground(p.x, p.z, from.y);
                Fx.fall(sl(), at, random.nextBoolean() ? BLUE_ICE : PACKED_ICE, 0.45f, 9f + random.nextFloat() * 2, AVALANCHE_FALL);
            }
        }
    }

    /**
     * Where the avalanche lands (its impact): along its line the ice smashes into shards flung out over it, bursts of snow
     * puff up off it, and a frost sheet is left under each burst. Looks only: the line's zone is its hit.
     */
    private void avalancheLands(Telegraph zone, Vec3 dir) {
        Vec3 from = zone.origin();
        for (int k = 0; k < 3; k++) {
            double d = 3 + 6.5 * k;
            Vec3 at = ground(from.x + dir.x * d, from.z + dir.z * d, from.y);
            attackFx(Fx2.debris(at.add(0, 0.4, 0), at, 2.4, Fx2.Piece.ICE_SHARD, 28).count(10).height(1.2));
            attackFx(Fx2.pool(at, 2.4, 40).material(Fx2.Material.ICE).height(0.05));
        }
        for (double d : new double[]{6.5, 13.5}) { // two bursts of snow puffing up off it
            Vec3 at = ground(from.x + dir.x * d, from.z + dir.z * d, from.y);
            attackFx(Fx2.blizzard(at, 3.4, 3.5, 22).wind(dir.x * 3, 0, dir.z * 3).density(2));
        }
    }

    /**
     * How far the grasp skates toward a target {@code distance} away: up to {@link #GRASP_STOP} short of it, at most
     * {@link #GRASP_SLIDE}, and never past {@link CelestialBoss#HOME_LEASH} (less a margin) from home, where the
     * anti-cheese would pull it back.
     */
    private double graspSlide(double distance) {
        double slide = Mth.clamp(distance - GRASP_STOP, 0, GRASP_SLIDE);
        Vec3 home = Vec3.atBottomCenterOf(home());
        double max = CelestialBoss.HOME_LEASH - 4;
        while (slide > 0) {
            Vec3 to = position().add(aimDir.scale(slide));
            if (Math.hypot(to.x - home.x, to.z - home.z) <= max) break;
            slide = Math.max(0, slide - 0.5);
        }
        return slide;
    }

    /** The grasp's victim: the nearest player in its zone within reach of the titan, else the nearest other creature. */
    private LivingEntity graspVictim() {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : enemiesIn(graspZone)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue; // not an armour stand
            double d = e.distanceTo(this);
            if (d > GRASP_REACH + getBbWidth() / 2 + 0.5) continue; // it was stopped on its way: only what it reaches
            double score = d + (e instanceof Player ? 0 : 100); // a player first
            if (score < bestScore) {
                best = e;
                bestScore = score;
            }
        }
        return best;
    }

    /**
     * Where a point of the model ({@code px}, model pixels as {@link #GRASP_GRIP}) is in the world now: turned with the
     * body ({@code yBodyRot}, which the client draws with: {@link CelestialBoss#tickHeadTurn} keeps it on the head while
     * attacking) and grown with the stage ({@link #stageSize}). The model's own pose is the clip's business.
     */
    public Vec3 modelPoint(Vec3 px) {
        double s = stageSize() / 16.0;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);      // forward
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);     // the titan's right
        double forward = -px.z * s, right = -px.x * s;     // Bedrock: -z is the front, -x the model's right
        return position().add(fx * forward + rx * right, px.y * s, fz * forward + rz * right);
    }

    /** Where the grasp's victim stands while held: its {@link #GRASP_HELD_AT} share in the hand ({@link #GRASP_GRIP}). */
    public Vec3 graspPin(LivingEntity victim) {
        return modelPoint(GRASP_GRIP).subtract(0, victim.getBbHeight() * GRASP_HELD_AT, 0);
    }

    /** Holds the grasp's victim in the titan's hand, off the ground and frozen; lets go of one gone or out of reach. */
    private void pin(LivingEntity victim) {
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level() || !isEnemy(victim)) {
            held = null;
            return;
        }
        Vec3 at = graspPin(victim);
        if (level().noCollision(victim, victim.getDimensions(victim.getPose()).makeBoundingBox(at))) {
            victim.teleportTo(at.x, at.y, at.z);
        }
        victim.setDeltaMovement(Vec3.ZERO);
        victim.resetFallDistance();
        victim.hurtMarked = true;
    }

    /**
     * The end of the hold: the victim flies about {@link #GRASP_THROW} blocks along {@code dir} (flat, unit), shorter
     * where that would land it in the void, lava or fire ({@link SafePush#of}).
     */
    private void throwVictim(LivingEntity victim, Vec3 dir) {
        held = null;
        if (!victim.isAlive() || victim.isRemoved() || victim.level() != level() || !isEnemy(victim)) return;
        victim.resetFallDistance();
        victim.setDeltaMovement(SafePush.of(victim, new Vec3(dir.x * THROW_SPEED, THROW_LIFT, dir.z * THROW_SPEED)));
        victim.hasImpulse = true;
        victim.hurtMarked = true; // a player's client gets the throw
        playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
    }

    /** The grasp's victim right now (held in its grip), or null: a GameTest hook. */
    public LivingEntity graspHeld() {
        return held;
    }

    /** A target the volley answers: gliding, flying, or high above the ground for as long as the flying rule waits. */
    private boolean airborne(LivingEntity t) {
        if (!isEnemy(t)) return false;
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying) || ai().airTicks() >= BossAi.HIGH_TICKS;
    }

    /** The volley: icicles fly to the target and pull it down when they arrive, if it is still in reach and sight. */
    private void volley(LivingEntity t) {
        Vec3 from = front(0.9, 0.85);
        Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0);
        for (int k = 0; k < 5; k++) {
            Vec3 jitter = new Vec3(random.nextGaussian() * 0.5, random.nextGaussian() * 0.3, random.nextGaussian() * 0.5);
            Vec3 a = from.add(jitter.scale(0.4)), b = to.add(jitter);
            Fx.fly(sl(), a, b, k % 2 == 0 ? BLUE_ICE : PACKED_ICE, 0.22f, 1.1f, VOLLEY_FLIGHT);
            // a frost trail behind each icicle: its head flies with it (a quarter of its life), then it is let go
            if (a.distanceToSqr(b) > 1) {
                Fx2.Handle trail = attackFx(Fx2.tube(a, b, 0.13, 4 * VOLLEY_FLIGHT).inner(0.05).material(Fx2.Material.ICE));
                laterUnlessDead(VOLLEY_FLIGHT + 2, trail::stop);
            }
        }
        playSound(SoundEvents.TRIDENT_THROW.value(), 2f, 0.6f);
        later(VOLLEY_FLIGHT, () -> {
            if (!t.isAlive() || t.level() != level() || !isEnemy(t) || distanceTo(t) > VOLLEY_RANGE || !hasLineOfSight(t)) return;
            hitTarget(t, 8);
            chill(t, 40, 1);
            BossAi.groundTarget(this, t);
            playSound(SoundEvents.GLASS_BREAK, 1.5f, 1.2f);
        });
    }

    /**
     * One absolute_zero check (an ultimate hit): a player still inside its circle freezes solid, the others are chilled.
     * Then, with checks left, new circles where they stand now and the next check {@link #ZERO_STEP} ticks later (a
     * nested later(), so a cut ultimate checks no more).
     */
    private void freezeCheck(int left) {
        asUltimate(() -> {
            for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS + 4)) {
                Telegraph z = stillZones.get(e.getUUID());
                if (z == null) continue;
                if (z.contains(e.position())) {
                    e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 160, e.getTicksFrozen() + 120));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3), this);
                    strikeHazard(e, 7);
                    // frozen solid: encased in crystal ice where it stood
                    fx(Fx2.dome(groundUnder(e), Math.max(0.9, e.getBbWidth() * 0.5 + 0.55), 30).height(e.getBbHeight() * 0.62 + 0.35)
                            .material(Fx2.Material.ICE));
                    playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.5f);
                } else {
                    chill(e, 20, 0);
                }
            }
        });
        stillZones.clear();
        if (left <= 0) return;
        for (LivingEntity e : enemiesIn(position(), ZERO_RADIUS)) {
            if (!(e instanceof Player)) continue;
            Telegraph z = Telegraph.circle(groundUnder(e), ZERO_STILL);
            stillZones.put(e.getUUID(), z);
            telegraph(z, stageColor(), ZERO_STEP);
            stillFrost(z, ZERO_STEP);
        }
        later(ZERO_STEP, () -> freezeCheck(left - 1));
    }

    /**
     * Crystals growing round a still zone's edge until its check: {@link #STILL_CLUSTERS} clusters of crystal ice (short
     * crystal walls across its edge) closing in on whoever stays, living exactly until the check (the next zone's come
     * as they go: never two sets at once).
     */
    private void stillFrost(Telegraph zone, int ticks) {
        Vec3 c = zone.origin();
        double turn = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < STILL_CLUSTERS; k++) {
            double a = turn + Math.PI * 2 * k / STILL_CLUSTERS;
            Vec3 at = c.add(Math.cos(a) * ZERO_STILL, 0, Math.sin(a) * ZERO_STILL);
            Vec3 along = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.7);
            attackFx(Fx2.wall(at.subtract(along), at.add(along), 1.3, ticks).material(Fx2.Material.ICE).width(0.8));
        }
    }

    // ------------------------------------------------------------------ real effects (Fx 2.0)

    /** A piece of frost's crystals joins the frost shatter bursts, the ended ones pruned (a long fight adds many). */
    private void addFrost(FrostFx f) {
        frostFx.removeIf(e -> !e.handle().running());
        frostFx.add(f);
    }

    /** The frost's crystals standing now (a GameTest hook: the pruned list). */
    public int frostPieces() {
        frostFx.removeIf(e -> !e.handle().running());
        return frostFx.size();
    }

    /**
     * Its ambient accent, every {@link #ACCENT_EVERY} ticks outside scenes (and not for a titan without AI: the showcase's
     * and the tests' stand-ins): a few small ice shards breaking off its crown
     * and falling round its feet (instead of vanilla's snowflakes).
     */
    private void crownAccent() {
        Vec3 crown = modelPoint(CROWN.add(random.nextGaussian() * 3, 0, random.nextGaussian() * 2));
        // tossed up over the crown first (against the sky, not its own ice), pale glinting ice of its own light (untinted
        // they read as grey slabs against the sky)
        fx(Fx2.debris(crown, floor(crown), 2.6, Fx2.Piece.ICE_SHARD, 26).count(ACCENT_SHARDS).height(1.2).inner(ACCENT_SIZE)
                .color(ACCENT_ICE));
    }

    /**
     * Shards in its crown accent and their size (what tells an accent from an attack's shards): five big ones (three of 0.2
     * were easy to miss).
     */
    private static final int ACCENT_SHARDS = 5;
    private static final float ACCENT_SIZE = 0.3f;
    /** The crown shards' ice: pale cyan-white, drawn in its own light (a tinted ice shard: DebrisPainter). */
    public static final int ACCENT_ICE = 0xD4F2FF;

    /** Whether a spec is its ambient accent (shards off its crown), not an attack's effect: a GameTest hook. */
    public static boolean accent(Fx2.Spec s) {
        return s.kind() == Fx2.Kind.DEBRIS && com.celestialascent.core.Fx2Shapes.debrisCount(s) == ACCENT_SHARDS && s.inner() == ACCENT_SIZE;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && isAlive() && !isNoAi() && scene() == BossScene.NONE && tickCount % ACCENT_EVERY == 0) crownAccent();
    }

    /**
     * The blizzard's snow over its reach ({@link #BLIZZARD_RADIUS}, {@link #BLIZZARD_HEIGHT} high): driven snow in
     * gusts on a wind from a side of its own each time, a whiteout fog for whoever is in it and a wall of haze seen
     * from outside; it fills in over its first ticks (the windup) and thins out over its last.
     */
    Fx2.Spec blizzardSpec(Vec3 centre, int ticks) {
        double a = random.nextDouble() * Math.PI * 2;
        return Fx2.blizzard(centre, BLIZZARD_RADIUS, BLIZZARD_HEIGHT, ticks).wind(Math.cos(a) * 11, 0, Math.sin(a) * 11)
                .density(BLIZZARD_DENSITY);
    }

    /**
     * The frost breath: a jet of ice crystals from its mouth along the cone's axis down to where it reaches the ground,
     * widening as it goes ({@link #BREATH_JET_RADIUS} to {@link #BREATH_JET_END}), in a mist of driven snow filling the
     * cone, and a frost sheet spreading over the ground under it. Its head lands as the hits begin; it holds through the
     * breath and its tail follows as it ends.
     */
    private void breathFx(int active) {
        Vec3 mouth = position().add(aimDir.scale(1.2)).add(0, getBbHeight() * 0.82, 0);
        Vec3 apex = aimZone.origin(), end = floor(apex.add(aimDir.scale(8))).add(0, 0.6, 0);
        attackFx(Fx2.tube(mouth, end, BREATH_JET_RADIUS, 2 * BREATH_LEAD + active).inner(BREATH_JET_END).material(Fx2.Material.ICE));
        Vec3 mid = floor(apex.add(aimDir.scale(5)));
        attackFx(Fx2.blizzard(mid, 4.6, 4, active + BREATH_LEAD + 6).wind(aimDir.x * 9, -1, aimDir.z * 9).density(1.6));
        attackFx(Fx2.pool(mid, 4.4, active + BREATH_LEAD + 14).material(Fx2.Material.ICE).height(0.05));
    }

    // ------------------------------------------------------------------ frost and shatter

    /**
     * Whether any frost stands: glacier walls (found through the saved arena record, also after a reload), stage-3
     * spikes or frost lines (in memory). What shatter needs.
     */
    public boolean hasFrost() {
        return artifacts().any(FROST);
    }

    /**
     * Shatter's hit, for the frost still standing at the impact: every enemy within reach of it, once; then all of it
     * bursts (walls end as if they melted, spikes break, frost lines go).
     */
    private void shatter() {
        Set<UUID> hit = new HashSet<>();
        for (Telegraph zone : artifacts().zones(FROST, SHATTER_REACH)) {
            for (LivingEntity e : enemiesIn(zone)) {
                if (!hit.add(e.getUUID())) continue;
                strikeHazard(e, 12);
                chill(e, 60, 1);
            }
        }
        shatterShards();
        artifacts().burst(FROST);
        playSound(SoundEvents.GLASS_BREAK, 3f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.5f, 1.2f);
    }

    /**
     * Every piece of frost bursts into ice shards: the crystals still standing (spikes, rings, the glacier walls' crystals,
     * frost lines) stop and fling shards out from along them, and the glacier walls' blocks (they end as the artifacts
     * burst) throw shards from along their lines too. Looks only.
     */
    private void shatterShards() {
        List<Vec3[]> lines = new ArrayList<>();
        boolean wallCrystals = false;
        for (FrostFx f : frostFx) {
            if (!f.handle().running()) continue;
            f.handle().stop();
            lines.add(new Vec3[]{f.from(), f.to()});
            wallCrystals |= f.wall();
        }
        frostFx.clear();
        if (!wallCrystals) { // walls standing without their crystals (after a reload): shards from their blocks
            for (Telegraph z : BossArtifacts.zonesAround(arena().positions(FROST), 0.6, 0)) {
                Vec3 a = z.origin(), b = a.add(Vec3.directionFromRotation(0, z.yaw()).scale(z.length()));
                lines.add(new Vec3[]{a, b});
            }
        }
        int budget = 12; // at most this many bursts: a wide frost field bursts from its biggest pieces
        lines.sort((x, y) -> Double.compare(y[0].distanceTo(y[1]), x[0].distanceTo(x[1])));
        for (Vec3[] l : lines) {
            if (budget-- <= 0) break;
            Vec3 mid = l[0].lerp(l[1], 0.5);
            double len = l[0].distanceTo(l[1]);
            fx(Fx2.debris(mid.add(0, 1.2, 0), mid, 1.5 + len * 0.5, Fx2.Piece.ICE_SHARD, 30).count((int) Math.min(40, 10 + len * 2.5))
                    .height(1.6));
        }
    }

    // ------------------------------------------------------------------ glacier walls

    /** One glacier wall, planned as its windup starts: its line, its zone and the block columns along it (bottom block). */
    private record WallPlan(Vec3 from, Vec3 to, Telegraph zone, List<BlockPos> columns) {}

    /**
     * Three walls 120 degrees apart from the titan, turned so the target stands between two of them, not on one. Thick
     * columns: a diagonal wall has no corner gaps.
     */
    private void planWalls(LivingEntity target) {
        wallPlans.clear();
        Vec3 c = position();
        Vec3 toTarget = flatDirTo(target);
        for (int k = 0; k < 3; k++) {
            Vec3 dir = toTarget.yRot((60 + 120 * k) * Mth.DEG_TO_RAD);
            Vec3 from = floor(c.add(dir.scale(WALL_FROM))), to = floor(c.add(dir.scale(WALL_TO)));
            wallPlans.add(new WallPlan(from, to, Telegraph.line(from, to, 0.6), LineWall.columns(this, from, to, true)));
        }
    }

    // ---- its lingering durations at its tier (B2a: CelestialBoss.hazardTicks) ----

    /** Ticks a glacier wall and its crystals stand ({@link #WALL_TICKS}; x1.5 from tier IV on). */
    public int wallTicks() {
        return hazardTicks(WALL_TICKS);
    }

    /**
     * Whether some of its glacier walls stand: its arena edits tagged {@link #FROST} ({@link #raiseWalls}; read from the
     * saved arena record, so after a reload too). From tier IV glacier_wall waits until none do.
     */
    public boolean wallsStand() {
        return !arena().positions(FROST).isEmpty();
    }

    /** Ticks a refused wall's frost line lasts ({@link #WALL_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int wallFallbackTicks() {
        return hazardTicks(WALL_FALLBACK_TICKS);
    }

    /** Ticks its stage-3 frost spikes stand ({@link #SPIKE_LINGER}; x1.5 from tier IV on). */
    public int spikeLinger() {
        return hazardTicks(SPIKE_LINGER);
    }

    /** Ticks a refused freeze's frost field lasts ({@link #FREEZE_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int freezeFallbackTicks() {
        return hazardTicks(FREEZE_FALLBACK_TICKS);
    }

    /**
     * The walls rise, a row every 2 ticks from the impact: timed arena edits tagged {@link #FROST}, saved, which end by
     * themselves after {@link #wallTicks()} (also with the titan unloaded or after a restart) and give back what was
     * under them, frozen ground too. A wall the arena refuses outright becomes a frost line instead: a hazard that hurts
     * and slows, frost too.
     */
    private void raiseWalls() {
        int life = wallTicks();
        ArenaEdits.Group frost = arena().group(FROST, level().getGameTime() + life);
        for (WallPlan w : wallPlans) {
            LineWall wall = LineWall.raise(this, w.columns(), WALL_HEIGHT, r -> r == WALL_HEIGHT - 1 ? BLUE_ICE : PACKED_ICE, WALL_ROW_DELAY, frost);
            if (wall.refused()) {
                frostLine(w);
                continue;
            }
            // the glacier's crystal: crystals standing up out of its top and leaning out over it, rising with its rows and
            // sinking as it melts (its blocks are the wall; the crystals are looks only, standing on its top in the open air,
            // where they are lit: drawn from inside the blocks they took the blocks' darkness)
            Vec3 up = new Vec3(0, WALL_HEIGHT + 0.05, 0);
            Fx2.Handle crystals = fx(Fx2.wall(w.from().add(up), w.to().add(up), WALL_CRYSTAL_HEIGHT, life)
                    .material(Fx2.Material.ICE).width(1.4));
            addFrost(new FrostFx(crystals, w.from(), w.to(), true));
        }
        playSound(SoundEvents.GLASS_PLACE, 2.5f, 0.5f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 0.6f);
    }

    /** The stand-in for a refused glacier wall: a frost line for {@link #wallFallbackTicks()} that hurts (2) and slows. */
    private void frostLine(WallPlan w) {
        int life = wallFallbackTicks();
        Hazard line = Hazard.start(this, Telegraph.line(w.from(), w.to(), 0.75), life, 20, e -> {
            strikeHazard(e, 2);
            chill(e, 30, 1);
        });
        artifacts().hazard(FROST, line, SHATTER_REACH);
        // a low ridge of ice crystals along its line (looks only)
        addFrost(new FrostFx(fx(Fx2.wall(w.from(), w.to(), 0.9, life).material(Fx2.Material.ICE).width(1.2)), w.from(), w.to(), false));
    }

    // ------------------------------------------------------------------ the frozen ground (stage changes)

    /**
     * A stage change, in its TRANSITION scene: no damage and no push (the scene's shockwave is the only one). The ground
     * around the titan freezes outward to {@link #FREEZE_RADIUS} blocks, finishing within the scene: natural soil and
     * snow get a snow layer on top, bare rock and sand turn to packed ice, all through arena edits restored after the
     * fight. A ring of small spikes rises where the frost stops, well away from the titan, so its silhouette stays free
     * during the stage card. If the arena refuses the freeze (as a whole), a frost field slows players for a while.
     */
    @Override
    protected void onPhaseChange(int phase) {
        if (!(level() instanceof ServerLevel s)) return;
        int radius = FREEZE_RADIUS[Math.min(phase, FREEZE_RADIUS.length - 1)];
        if (radius > 0) {
            Vec3 centre = floor(position());
            int step = SpreadingRings.step(radius, sceneTicksLeft(), FREEZE_STEP);
            SpreadingRings.spread(this, BlockPos.containing(getX(), getY(), getZ()), radius, step, FREEZE_MIN_SHARE, this::freezeColumn,
                    // No arena edits: a frost field that slows (no damage: the frozen ground it stands for does not hurt).
                    () -> Hazard.start(this, Telegraph.circle(centre, radius), freezeFallbackTicks(), 20, e -> chill(e, 30, 0)),
                    () -> spikeRing(centre, radius + 1.5, 12 + radius, Math.max(50, sceneTicksLeft() + 40), false));
        }
    }

    /**
     * Its own stage-change burst (instead of the framework's dust ring): a gust of snow whirled up round it, driven out on
     * the wind, and a ring of frost crystals bursting up just outside its body, low, so the body stays in view under the
     * title card; a ring of frost stays round it 40 ticks past the scene, so players see it once the card is gone (the
     * frozen ground's ring of crystals at its edge lasts as long).
     */
    @Override
    protected void stageBurst(ServerLevel sl) {
        Vec3 g = floor(position());
        double r = getBbWidth() / 2 * stageSize() + 2.4;
        double a = random.nextDouble() * Math.PI * 2;
        fx(Fx2.blizzard(g, r + 4, 6, 34).inner(r - 0.6).wind(Math.cos(a) * 7, 0, Math.sin(a) * 7).density(1.8));
        fx(Fx2.pool(g, r + 1.2, 30).inner(r - 0.6).material(Fx2.Material.ICE).height(0.05));
        // and a ring of frost left round it past the scene (the title card covers the burst): seen as the fight resumes
        fx(Fx2.pool(g, r + 2.2, sceneTicksLeft() + 40).inner(r).material(Fx2.Material.ICE).height(0.05));
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.7f);
        playSound(SoundEvents.POWDER_SNOW_BREAK, 2f, 0.6f);
    }

    /**
     * Freezes the top of one column if it is natural ground ({@link ArenaEdits#NATURAL_GROUND}) open to the sky: soil and
     * snow get a snow layer on top (where one can lie), rock, sand and the rest turn to packed ice. Grass and snow
     * layers on top are looked through; anything else on it (a flower, a build, water) leaves the column as it is.
     */
    private SpreadingRings.Result freezeColumn(int x, int z, int fromY) {
        Level level = level();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, fromY + 3, z);
        for (int i = 0; i < 10; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty())) continue;
            if (!s.is(ArenaEdits.NATURAL_GROUND)) return SpreadingRings.Result.NOTHING;
            BlockPos top = p.immutable(), up = top.above();
            BlockState above = level.getBlockState(up);
            if (above.is(Blocks.SNOW) || !above.getFluidState().isEmpty()) return SpreadingRings.Result.NOTHING; // snowy already, or under water
            boolean done;
            if (s.is(BlockTags.DIRT) || s.is(Blocks.SNOW_BLOCK)) {
                if (!SNOW.canSurvive(level, up)) return SpreadingRings.Result.NOTHING;
                done = arena().set(up, SNOW);
            } else {
                done = arena().set(top, PACKED_ICE);
            }
            return done ? SpreadingRings.Result.CHANGED : SpreadingRings.Result.REFUSED;
        }
        return SpreadingRings.Result.NOTHING;
    }

    // ------------------------------------------------------------------ animations and the intro

    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * Ticks of the "intro" clip (tools/art/titans/frost_titan_anims.py reads them from the timings export): the two
     * strains inside the shell, where the shell cracks, and where the titan bursts out of it.
     */
    public static final int INTRO_STRAIN_1 = 7, INTRO_STRAIN_2 = 11, INTRO_BURST = 15;

    /** Intro tick on which the shell bursts: the clip's {@link #INTRO_BURST}, shown {@link #clipLag()} ticks behind the scene. */
    public int shellBurst() {
        return sceneTickOf(BossScene.INTRO, INTRO_BURST);
    }
    /** Ticks the shell's shards take to fly apart and melt away after the burst. */
    public static final int SHELL_FLIGHT = 14;
    /** The shell: its radius and height round the crouched titan (blocks), and how far its centre sits in front of the titan's. */
    public static final double SHELL_RADIUS = 2.3, SHELL_HEIGHT = 3.5;
    private static final double SHELL_FORWARD = 0.4;
    /** Shards the shell bursts into. */
    public static final int SHELL_SHARDS = 34;

    /** The intro's shell while it stands (server), or {@link Fx2.Handle#NONE}: a GameTest hook. */
    private Fx2.Handle shell = Fx2.Handle.NONE, shellFrost = Fx2.Handle.NONE;

    /** The intro's shell of ice while it stands round the titan, or {@link Fx2.Handle#NONE} (a GameTest hook). */
    public Fx2.Handle introShell() {
        return shell;
    }

    /**
     * The intro: the titan wakes curled up inside a shell of crystal ice (an ice dome round it, bristling with shards, on
     * a ring of frost that hides its foot), which cracks as it strains (shards spring off it) and bursts on
     * {@link #shellBurst()}, in step with the animation ({@link #sceneTickOf}): the dome is gone and its ice flies apart
     * as shards, flung out away from the side it faces (the players, and the title card under it), tumbling, landing and
     * melting away within {@link #SHELL_FLIGHT} ticks, with a puff of snow. The veterans' short intro gets the same
     * shell, which bursts well before it ends. A titan removed mid-intro takes its effects with it (removal ends them);
     * they never survive a reload either.
     */
    @Override
    protected void onIntro(int ticks) {
        if (!(level() instanceof ServerLevel s)) return;
        int burst = shellBurst();
        Vec3 c = floor(position().add(Vec3.directionFromRotation(0, getYRot()).scale(SHELL_FORWARD)));
        shell = fx(Fx2.dome(c, SHELL_RADIUS, burst + 4).height(SHELL_HEIGHT).material(Fx2.Material.ICE));
        // its foot frosted over: a ring of frost round the base, so the dome grows out of rime, not out of the grass
        shellFrost = fx(Fx2.pool(c, SHELL_RADIUS + 0.9, burst + SHELL_FLIGHT + 6).inner(SHELL_RADIUS - 0.5).material(Fx2.Material.ICE)
                .height(0.05));
        playSound(SoundEvents.GLASS_PLACE, 2f, 0.5f);
        // laterUnlessRemoved, not laterUnlessDead: a titan killed mid-intro still bursts out of its shell. Gone
        // (discarded), its effects went with it.
        laterUnlessRemoved(sceneTickOf(BossScene.INTRO, INTRO_STRAIN_1), () -> crackShell(c, 1));
        laterUnlessRemoved(sceneTickOf(BossScene.INTRO, INTRO_STRAIN_2), () -> crackShell(c, -1));
        laterUnlessRemoved(burst, () -> burstShell(s, c));
    }

    /** A crack as the titan strains inside: a few shards spring off the shell ({@code sign}: which side). */
    private void crackShell(Vec3 c, int sign) {
        Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90 * sign);
        Vec3 at = c.add(side.scale(SHELL_RADIUS * 0.8)).add(0, SHELL_HEIGHT * 0.6, 0);
        fx(Fx2.debris(at, c.add(side.scale(SHELL_RADIUS + 1.5)), 1.0, Fx2.Piece.ICE_SHARD, 16).count(5).height(0.6));
        playSound(SoundEvents.GLASS_HIT, 2f, 0.5f);
    }

    /**
     * The burst: the dome is gone and its ice flies apart, {@link #SHELL_SHARDS} shards thrown up and out, landing round
     * it; those that would fly at the side it faces go out to the sides and a little back instead, so nothing flies at
     * the players watching or across the title card under the titan. A puff of snow goes up with them.
     */
    private void burstShell(ServerLevel s, Vec3 c) {
        shell.stop();
        shell = Fx2.Handle.NONE;
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        for (int side : new int[]{-1, 1}) { // two bursts, out to either side and back: clear of the card below it
            Vec3 out = new Vec3(-front.z, 0, front.x).scale(side).add(front.scale(-0.45)).normalize();
            fx(Fx2.debris(c.add(0, SHELL_HEIGHT * 0.55, 0), c.add(out.scale(3.4)), 2.4, Fx2.Piece.ICE_SHARD, SHELL_FLIGHT + 8)
                    .count(SHELL_SHARDS / 2).height(1.4));
        }
        fx(Fx2.blizzard(c, 3.6, 4.5, 24).inner(1.2).wind(-front.x * 3, 1.5, -front.z * 3).density(2));
        playSound(SoundEvents.GLASS_BREAK, 3f, 0.45f);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.3f);
    }

    /**
     * Ticks of the "death" clip (frost_titan_anims.py reads them from the timings export): where pieces of its armour
     * crack off (the clip's spasms peak 2 ticks after these) and where it shatters (gone 16 ticks later).
     */
    public static final List<Integer> DEATH_CRACKS = List.of(34, 44, 52, 58, 64);
    public static final int DEATH_SHATTER = 96;
    /** Shards it shatters into. */
    public static final int DEATH_SHARDS = 44;
    /** Where each piece comes off on the kneeling titan (model pixels): right shoulder, left shoulder, head, chest, arm. */
    private static final List<Vec3> DEATH_CRACK_AT = List.of(new Vec3(-22, 34, -6), new Vec3(22, 34, -6), new Vec3(0, 40, -16),
            new Vec3(0, 28, -14), new Vec3(-20, 22, -12));

    /**
     * The death, in step with its clip (instead of the default smoke, which hid the body): a puff of snow as the blow
     * rocks it, a crack of ice at each spasm where a piece of armour breaks loose (the shoulders, the head, the chest, in
     * turn, just outside the body), and at the shatter a burst of ice shards flying out from where it lay. Each fires on
     * the tick the clip shows its beat ({@link #sceneTickOf}), in the plain 80-tick death too.
     */
    @Override
    protected void deathFx(ServerLevel sl, int deathTime) {
        // The beats' scene ticks, worked out once as the death begins (also for a titan loaded mid-death): the scene's
        // speed is fixed for the whole scene, so they never change, and no tick asks sceneTickOf again.
        if (deathTime == 1 || deathBeats == null) deathBeats = DeathBeats.of(this);
        DeathBeats beats = deathBeats;
        Vec3 c = position();
        if (deathTime == beats.blow()) { // the blow: shards spring off its chest
            Vec3 chest = modelPoint(new Vec3(0, 30, -10));
            fx(Fx2.debris(chest, floor(chest.add(Vec3.directionFromRotation(0, getYRot()).scale(1.5))), 1.2, Fx2.Piece.ICE_SHARD, 18)
                    .count(6).height(0.6));
        }
        for (int k = 0; k < beats.cracks().length; k++) {
            if (deathTime != beats.cracks()[k]) continue;
            Vec3 p = modelPoint(DEATH_CRACK_AT.get(k));
            // a piece of its armour cracks off: shards springing off it, falling round it
            Vec3 out = new Vec3(p.x - c.x, 0, p.z - c.z);
            out = out.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, getYRot()) : out.normalize();
            fx(Fx2.debris(p, floor(p.add(out.scale(1.4))), 0.9, Fx2.Piece.ICE_SHARD, 18).count(6).height(0.5));
            sl.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 3, 0.2, 0.2, 0.2, 0.04);
            playSound(SoundEvents.GLASS_BREAK, 1.2f, 0.7f + 0.1f * k);
        }
        if (deathTime == beats.shatter()) {
            // it shatters: ice shards burst out from where it lay, a puff of snow, its frost left on the ground
            Vec3 g = floor(c);
            fx(Fx2.debris(g.add(0, 1.4, 0), g, 4.2, Fx2.Piece.ICE_SHARD, 34).count(DEATH_SHARDS).height(1.8).inner(0.42));
            fx(Fx2.blizzard(g, 4, 4, 30).inner(0.8).wind(1.5, 1.2, 0.5).density(2));
            fx(Fx2.pool(g, 3.6, 40).material(Fx2.Material.ICE).height(0.05));
            playSound(SoundEvents.GLASS_BREAK, 3f, 0.4f);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.5f);
        }
    }

    /**
     * The DEATH scene ticks of the death clip's beats ({@link #sceneTickOf}): the blow (clip tick 2), each crack (2 after
     * its {@link #DEATH_CRACKS} tick, where the spasm peaks) and the shatter ({@link #deathShatterTick()}). Lanes: work your
     * death's beats out like this, once, in your own {@code deathFx}.
     */
    private record DeathBeats(int blow, int[] cracks, int shatter) {
        static DeathBeats of(FrostTitan t) {
            int[] cracks = new int[DEATH_CRACKS.size()];
            for (int k = 0; k < cracks.length; k++) cracks[k] = t.sceneTickOf(BossScene.DEATH, DEATH_CRACKS.get(k) + 2);
            return new DeathBeats(t.sceneTickOf(BossScene.DEATH, 2), cracks, t.deathShatterTick());
        }
    }

    /** This death's beats ({@link DeathBeats}), from its first tick. */
    private DeathBeats deathBeats;

    /** Rows of a glacier wall rise this many ticks apart. */
    private static final int WALL_ROW_DELAY = 2;

    /**
     * The timings the clips are made to beyond each attack's windows (frost_titan_anims.py reads them): the grasp's hand,
     * the impacts, the throw and the checks inside an attack, and the moments of the intro and death clips that the
     * server times its effects to ({@link #onIntro}, {@link #deathFx}).
     */
    @Override
    protected void exportTimings(com.celestialascent.boss.BossTimings.Extras x) {
        x.point("grasp_grip", GRASP_GRIP);
        int tripleAt = attack("slam_triple").impactTick();
        x.beat("attack.slam_triple", "impacts", tripleAt, tripleAt + TRIPLE_GAP, tripleAt + 2 * TRIPLE_GAP);
        int spikesAt = attack("ice_spikes").impactTick();
        x.beat("attack.ice_spikes", "wave_end", spikesAt + SPIKE_STEP * (SPIKE_SEGMENTS - 1));
        BossAttack breath = attack("frost_breath");
        x.beat("attack.frost_breath", "breath_end", breath.impactTick() + breath.activeTicks() - 1);
        x.beat("attack.frozen_grasp", "grab", GRASP_WINDUP);
        x.beat("attack.frozen_grasp", "throw", GRASP_WINDUP + GRASP_HOLD);
        int volleyAt = attack("icicle_volley").impactTick();
        x.beat("attack.icicle_volley", "arrive", volleyAt + VOLLEY_FLIGHT);
        BossAttack storm = attack("blizzard");
        x.beat("attack.blizzard", "storm_end", storm.impactTick() + storm.activeTicks() - 1);
        int wallAt = attack("glacier_wall").impactTick();
        int[] rows = new int[WALL_HEIGHT];
        for (int r = 0; r < WALL_HEIGHT; r++) rows[r] = wallAt + r * WALL_ROW_DELAY;
        x.beat("attack.glacier_wall", "rows", rows);
        int avalancheAt = attack("avalanche").impactTick();
        x.beat("attack.avalanche", "fall_start", avalancheAt - AVALANCHE_FALL);
        int zeroAt = attack("absolute_zero").impactTick();
        int[] checks = new int[ZERO_CHECKS];
        for (int k = 0; k < ZERO_CHECKS; k++) checks[k] = zeroAt + k * ZERO_STEP;
        x.beat("attack.absolute_zero", "checks", checks);
        x.beat("intro", "strains", INTRO_STRAIN_1, INTRO_STRAIN_2);
        x.beat("intro", "burst", INTRO_BURST);
        x.beat("death", "cracks", DEATH_CRACKS.stream().mapToInt(Integer::intValue).toArray());
        x.beat("death", "shatter", DEATH_SHATTER);
        exportWalk(x);
    }

    /** The DEATH scene tick of the shatter's burst (the clip's {@link #DEATH_SHATTER} + 1), in either mode. */
    public int deathShatterTick() {
        return sceneTickOf(BossScene.DEATH, DEATH_SHATTER + 1);
    }

    // ------------------------------------------------------------------ AI rules

    /** A target hiding behind cover: the titan smashes through it (restored after the fight), or teleports if it cannot. */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        return breakCover(target);
    }
}
