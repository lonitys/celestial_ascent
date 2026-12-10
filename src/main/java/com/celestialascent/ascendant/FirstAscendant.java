package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.DotGate;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.trial.RunLinked;
import com.celestialascent.trial.TrialRewards;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The First Ascendant (B3 spec §2, B3a decisions E and F), the knight of the Zenith and the ladder's eleventh boss. Five
 * stages: the four realm phases, Elements, Ender, Stars and Void ({@code phase()} 0 to 3), and the ascended form (4, B3b).
 * In B3a the fight ends at the break, 40 % ({@link #ENDS_AT_BREAK}). He is linked to his Zenith run by his own saved
 * {@link #runId()} (decision E9), never by rushRun: he keeps his loot and records. Task 10 gave him his base kit, his
 * riposte and his damage-over-time clock (every number in {@link AscendantDamage}); Tasks 11 to 16 give him his realms
 * and his echoes.
 */
public class FirstAscendant extends CelestialBoss implements RunLinked {
    public static final double BASE_HEALTH = 4000;
    /**
     * B3a's temporary end (decision A): reaching the break kills him instead of starting stage 5's TRANSITION, with the
     * normal DEATH scene and his full loot, credited to the player who dealt the blow. B3b removes this constant and the two
     * places that read it ({@link #finalDamage}, {@link #customServerAiStep}) when it builds the armour break.
     */
    public static final boolean ENDS_AT_BREAK = true;
    /** The break: the share of his max health where stage 5 begins (his last threshold). */
    public static final float BREAK = 0.40f;
    /** Stage 5's index, the ascended form (B3b); the bound sky ends there. */
    public static final int ASCENDED = 4;
    /** His echoes at a time (decision E10), x1.5 from tier IV on through {@link #scaledCap}. */
    public static final int ECHO_CAP = 3;

    private static final float[] THRESHOLDS = CelestialBoss.stagesOf("first_ascendant");

    private @Nullable UUID runId;

    public FirstAscendant(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 6000;
    }

    /** As the Void Sovereign's (decision E1), with his health. */
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, BASE_HEALTH).add(Attributes.ATTACK_DAMAGE, 24)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 25).add(Attributes.ARMOR_TOUGHNESS, 15)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 2.0);
    }

    @Override public ResourceLocation bossId() { return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant"); }
    @Override public double baseMaxHealth() { return BASE_HEALTH; }
    @Override protected BossEvent.BossBarColor barColor() { return BossEvent.BossBarColor.YELLOW; }
    @Override protected float[] phaseThresholds() { return THRESHOLDS; }

    /** His base kit (decision E3: phases 1 to 4, indices 0 to 3) and its combo; Tasks 11 to 14 add each realm's two moves. */
    @Override
    protected void registerAttacks() {
        registerBaseKit();
        registerElements();
        combos.add(BossCombo.of(COMBO, "ascendant_lunge", "crown_combo", "verdict").weight(8).cooldown(300).range(6, 24));
    }

    /** His echoes are his own (Task 15): the framework's stage-change minions stay off. */
    @Override protected boolean minionsOnStageChange() { return false; }

    /** No stage growth (decision E4h): B3b's ascended form scales him its own way. */
    @Override public float stageSize() { return 1; }
    @Override public float stageScale(float partialTick) { return 1; }
    @Override protected void exportStageSize(BossTimings.Extras x) { x.point("stage_size", 1.0, 1.0, 1.0); }

    /** The most echoes alive at his tier: 3, from tier IV on 4. */
    public int echoCap() {
        return scaledCap(ECHO_CAP);
    }

    // ---- the base kit (Task 10, decisions E3, E5, E6) -----------------------------------------

    /** The four attacks of every realm phase. */
    public static final List<String> BASE_KIT = List.of("crown_combo", "ascendant_lunge", "verdict", "riposte_stance");
    /** Lunge, crown, verdict (spec §2.2). */
    public static final String COMBO = "ascendant_onslaught";
    /** His gold: the base kit's warning zones and sparks. */
    public static final int GOLD = 0xF2D58A;

    /** Crown Strike: three cones before him, the first at the impact, then one every STRIKE_EVERY ticks, a step forward each. */
    public static final int CROWN_WINDUP = 14, CROWN_ACTIVE = 22, CROWN_RECOVERY = 12, STRIKE_EVERY = 10;
    public static final double CROWN_REACH = 4.5, CROWN_HALF_ANGLE = 60, CROWN_STEP = 0.6;
    /**
     * Ascendant Lunge: up to 12 blocks along its warning line, as far as he walks ({@link #walk}) inside the leash. With
     * less than LUNGE_MIN (2) of it before him (a pillar or a wall right ahead, a hole's edge, the leash) he does not
     * lunge at all: the move's condition refuses it, so another attack is picked instead of a 36-tick whiff.
     */
    public static final int LUNGE_WINDUP = 16, LUNGE_ACTIVE = 6, LUNGE_RECOVERY = 14;
    public static final double LUNGE_LENGTH = 12, LUNGE_HALF_WIDTH = 1.0, LUNGE_MIN = 2;
    /** Verdict: a leap of at most 8 blocks onto his target, the slam's circle (3) and the ring wave's outer edge (9). */
    public static final int VERDICT_WINDUP = 22, VERDICT_ACTIVE = 4, VERDICT_RECOVERY = 18;
    public static final double VERDICT_LEAP = 8, SLAM_RADIUS = 3, RING_RADIUS = 9;
    /**
     * Verdict's landing: its ground is looked for from the target's feet this deep ({@link ZoneGround#groundY}), and lies at
     * most this far above or below him (his leap's height).
     */
    public static final int VERDICT_DEPTH = 8;
    public static final double VERDICT_HEIGHT = 4;
    /** Riposte: the window (decision E6: 30 ticks) and the counter's reach. */
    public static final int RIPOSTE_WINDUP = 8, RIPOSTE_WINDOW = 30, RIPOSTE_RECOVERY = 12;
    public static final double COUNTER_REACH = 16;
    /** How far from home his own moves may take him: the leash ({@link CelestialBoss#HOME_LEASH}, 48) less LANE-GUIDE §8's 4. */
    static final double LEASH_SAFE = HOME_LEASH - 4;
    /**
     * His walk ({@link #walk}, the Storm Titan's dash walk, StormTitan.dashSlide): half a block a step, the ground under him
     * at most 2 lower (MAX_DROP) and a step (1.6, MAX_RISE) higher than at the step before, looked for this deep.
     */
    public static final double WALK_STEP = 0.5, MAX_DROP = 2.01, MAX_RISE = 1.61;
    static final int WALK_DEPTH = 6;

    /** One attack run: who any of its hits landed on, and whether its storm jump (Task 11) was spent. */
    public static final class Strikes {
        final Set<UUID> struck = new HashSet<>();
        boolean jumped;
    }

    /**
     * A Crown Strike's cone as its warning was drawn: the grounded apex and the flat direction. The strike hits exactly
     * this zone, and a pattern can be replayed from it (the Void realm's shadow, Task 16).
     */
    public record Cone(Vec3 apex, Vec3 dir) {
        public Telegraph zone() {
            return Telegraph.cone(apex, dir, CROWN_HALF_ANGLE, CROWN_REACH);
        }
    }

    /**
     * An Ascendant Lunge's line as its warning was drawn: the grounded start, the flat direction and the length he can go.
     * Its hits come from it, and a pattern can be replayed from it (the Void realm's shadow, Task 16).
     */
    public record Line(Vec3 from, Vec3 dir, double length) {
        public Telegraph zone() {
            return zone(length);
        }

        /** The line's first {@code upTo} blocks (the way swept so far); turned to its direction even at length 0. */
        public Telegraph zone(double upTo) {
            return Telegraph.line(from, from.add(dir.scale(upTo)), LUNGE_HALF_WIDTH).facing(Telegraph.yawOf(dir));
        }

        /** How far along the line a point lies, measured flat from its start. */
        public double along(Vec3 p) {
            return (p.x - from.x) * dir.x + (p.z - from.z) * dir.z;
        }
    }

    private final DotGate dot = new DotGate(AscendantDamage.DOT_GATE);
    private Strikes strikes = new Strikes();
    /** The running attack's flat direction (held while it runs) and a verdict's landing. */
    private Vec3 aim = new Vec3(0, 0, 1), aimTo = Vec3.ZERO;
    /** The running Crown Strike's next cone and the spot that cone is drawn from (where his next step takes him). */
    private Cone crown = new Cone(Vec3.ZERO, new Vec3(0, 0, 1));
    private Vec3 crownStep = Vec3.ZERO;
    /** The running lunge's line, who it hit (each player once a lunge) and whether its slide ended early. */
    private @Nullable Line lunge;
    private Set<UUID> lungeHits = new HashSet<>();
    private boolean lungeStopped;
    private boolean riposteOpen, riposteLast;
    private final Set<UUID> riposteHitters = new LinkedHashSet<>();

    /** His damage-over-time clock, shared by every pulse of his (decision E4e). */
    public DotGate dot() {
        return dot;
    }

    /** Whether the riposte's window is open now. */
    public boolean riposteOpen() {
        return riposteOpen;
    }

    /** The players the open riposte has recorded so far, each once (a copy). */
    public Set<UUID> riposteHitters() {
        return Set.copyOf(riposteHitters);
    }

    /** The last lunge's length, as its warning line showed it (0 before any). */
    public double lungeLength() {
        return lunge != null ? lunge.length() : 0;
    }

    /** A combo of his by id, or null. */
    public @Nullable BossCombo combo(String id) {
        for (BossCombo c : combos) if (c.id.equals(id)) return c;
        return null;
    }

    /** A fresh record for an attack run: every attack's onStart calls it (tests may too). */
    public void freshStrikes() {
        strikes = new Strikes();
    }

    /**
     * His hit on {@code e} for one hit pattern (a strike, a wave, a line): once per pattern, through strike, then what the
     * blade carries in the Elements realm ({@link #afterHit}). Whether it struck: landed, or blocked by a shield.
     * {@code pattern} records whom the pattern struck, as {@link CelestialBoss#strike} documents it: only a hit that lands
     * or is blocked marks its victim, so one the victim's damage immunity swallowed is tried again by the pattern's next
     * check while the victim is still in its reach (a lunge's next tick, a cascade's next circle), and none strikes twice;
     * a blocked hit is not tried again (every retry would cost the shield again). A hit a raised shield blocked carries
     * nothing ({@link #land}): spec §2.2's riders come with every hit he lands, and a blocked one has not landed.
     */
    public boolean hit(LivingEntity e, float damage, Set<UUID> pattern) {
        return land(e, damage, pattern) != Landing.MISSED;
    }

    /** What one hit of his did ({@link #land}). */
    private enum Landing {
        /** Not struck: the pattern had struck the victim already, its damage immunity swallowed the hit, or it was refused. */
        MISSED,
        /** Struck, but a raised shield blocked it ({@link #blockedByShield}): marked, no rider, no push of his own. */
        BLOCKED,
        /** Struck and landed: marked, and what the blade carries came with it ({@link #afterHit}). */
        LANDED
    }

    /** The victim of the hit {@link #land} is dealing while its strike runs, or null; and whether its shield blocked it. */
    private @Nullable LivingEntity hitting;
    private boolean hitBlocked;

    /**
     * {@link #hit}, telling a blocked hit from a landed one. A shield's block is noted as {@link CelestialBoss#strike}
     * notes it, through {@link #blockedByShield}, which vanilla calls from inside the victim's hurt (before its damage
     * immunity is checked): a block, whole or (with a mod that lets some damage through) in part, carries no rider. The
     * victim is noted before the strike and forgotten right after it, before any rider: a storm jump's own strike on
     * another player is no hit of this pattern.
     */
    private Landing land(LivingEntity e, float damage, Set<UUID> pattern) {
        if (pattern.contains(e.getUUID())) return Landing.MISSED;
        LivingEntity outerHitting = hitting;
        boolean outerBlocked = hitBlocked;
        hitting = e;
        hitBlocked = false;
        boolean struck, blocked;
        try {
            struck = strike(e, damage);
            blocked = hitBlocked;
        } finally {
            // Restored, not cleared, as CelestialBoss.strike restores its own: the hit may set off another in between.
            hitting = outerHitting;
            hitBlocked = outerBlocked;
        }
        if (!struck) return Landing.MISSED;
        pattern.add(e.getUUID());
        strikes.struck.add(e.getUUID());
        if (blocked) return Landing.BLOCKED;
        afterHit(e, damage);
        return Landing.LANDED;
    }

    /** As CelestialBoss notes a block for strike's answer, and for {@link #land}: the hit in progress was blocked. */
    @Override
    protected void blockedByShield(LivingEntity defender) {
        super.blockedByShield(defender);
        if (defender == hitting) hitBlocked = true;
    }

    /** Every enemy in a zone, each once: one hit pattern. How many it landed on. */
    public int hitAll(Telegraph zone, float damage) {
        Set<UUID> pattern = new HashSet<>();
        int n = 0;
        for (LivingEntity e : enemiesIn(zone)) if (hit(e, damage, pattern)) n++;
        return n;
    }

    /** What a landed hit carries: in the Elements realm the blade's element (a cascade circle's own element over it). */
    protected void afterHit(LivingEntity e, float damage) {
        Element el = rider != null ? rider : element();
        if (el != null) bladeRider(el, e, damage);
    }

    /** Crown Strike's n-th strike (0 to 2), lowered in the Void realm so that the attack and its shadow keep R2. */
    public float crownDamage(int n) {
        boolean lowered = phase() >= 3;
        return switch (n) {
            case 0 -> lowered ? AscendantDamage.CROWN_1_P4 : AscendantDamage.CROWN_1;
            case 1 -> lowered ? AscendantDamage.CROWN_2_P4 : AscendantDamage.CROWN_2;
            default -> lowered ? AscendantDamage.CROWN_3_P4 : AscendantDamage.CROWN_3;
        };
    }

    private void registerBaseKit() {
        // Three sword strikes, stepping forward: melee.
        attacks.add(BossAttack.of("crown_combo").phases(0, 3).range(0, 5).cooldown(80).weight(14)
                .windup(CROWN_WINDUP).active(CROWN_ACTIVE).recovery(CROWN_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    crownStep = position();
                    crown = new Cone(floor(position()), aim);
                    telegraph(crown.zone(), GOLD);
                })
                .onImpact((b, t, i) -> crownStrike(0))
                .onTick((b, t, i) -> {
                    int k = i - CROWN_WINDUP;
                    if (k > 0 && k % STRIKE_EVERY == 0 && k / STRIKE_EVERY <= 2) crownStrike(k / STRIKE_EVERY);
                    else holdFacing(position().add(aim));
                }));

        // He rushes up to 12 blocks along a warning line at his target, as far as he can go: his gap closer. Only with
        // room for 2 of them (canStart: the AI's pick, the gap-closer rule and the combo, whose first link it is):
        // walking the first 2 is walking the line's first 2 (the same samples), so a line shorter than 2 never starts.
        attacks.add(BossAttack.of("ascendant_lunge").phases(0, 3).range(4, 24).cooldown(120).weight(10).gapCloser()
                .windup(LUNGE_WINDUP).active(LUNGE_ACTIVE).recovery(LUNGE_RECOVERY)
                .when((b, t) -> canWalk(flat(position(), t.position()), LUNGE_MIN))
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    lungeHits = new HashSet<>();
                    lungeStopped = false;
                    lunge = new Line(floor(position()), aim, lungeReach(position(), aim));
                    telegraph(lunge.zone(), GOLD);
                })
                .onImpact((b, t, i) -> playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f))
                .onTick((b, t, i) -> {
                    if (i < LUNGE_WINDUP) holdFacing(position().add(aim));
                    else if (lunge != null) lungeStep(lunge);
                }));

        // He leaps onto his target and slams down; a ring wave runs outward. The warning is the contract: the slam and the
        // ring hit exactly the zones drawn round aimTo, and a landing that no longer fits at the impact fizzles.
        attacks.add(BossAttack.of("verdict").phases(0, 3).range(0, 12).cooldown(140).weight(9)
                .windup(VERDICT_WINDUP).active(VERDICT_ACTIVE).recovery(VERDICT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aimTo = verdictLanding(t);
                    telegraph(Telegraph.circle(aimTo, SLAM_RADIUS), GOLD);
                    telegraph(Telegraph.ring(aimTo, SLAM_RADIUS, RING_RADIUS), GOLD);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (i == VERDICT_WINDUP / 2) dust(position().add(0, 2, 0), GOLD, 20, 0.6);
                })
                .onImpact((b, t, i) -> {
                    if (verdictLand(aimTo)) verdictHits(aimTo, true);
                    else dust(position().add(0, 0.3, 0), GOLD, 16, 0.8); // the slam fizzles: dust and the sound, no hit
                    playSound(SoundEvents.ANVIL_LAND, 2f, 0.5f);
                }));

        // He raises his blade, glowing white: every blow he takes is refused, and each who struck him is answered.
        attacks.add(BossAttack.of("riposte_stance").phases(0, 3).range(0, COUNTER_REACH).cooldown(200).weight(6)
                .windup(RIPOSTE_WINDUP).active(RIPOSTE_WINDOW).recovery(RIPOSTE_RECOVERY)
                .when((b, t) -> !riposteLast)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    riposteHitters.clear();
                    hint("riposte_stance");
                    playSound(SoundEvents.BEACON_ACTIVATE, 2f, 1.6f);
                })
                .onImpact((b, t, i) -> riposteOpen = true)
                .onTick((b, t, i) -> {
                    if (riposteOpen) dust(position().add(0, 2.2, 0), 0xFFFFFF, 3, 0.2);
                    if (i == RIPOSTE_WINDUP + RIPOSTE_WINDOW - 1) counter();
                })
                .onEnd((b, t, i) -> {
                    riposteOpen = false; // cut short (a stagger, a scene): the window closes without a counter
                    riposteHitters.clear();
                    riposteLast = true;
                }));
    }

    /**
     * Crown Strike's n-th strike: he steps to the spot the strike's warning was drawn from (if he still fits on the way:
     * {@link #stepTo}), strikes exactly the cone that warning showed, wherever he ended, and decides his next step before
     * he draws the next strike's warning from it: a blocked step (a block, the rim, a hole) leaves the apex where he stands.
     * A player outside a drawn cone is never hit.
     */
    private void crownStrike(int n) {
        if (n > 0) stepTo(crownStep);
        Cone cone = crown;
        hitAll(cone.zone(), crownDamage(n));
        if (n < 2) {
            crownStep = canWalk(aim, CROWN_STEP) ? position().add(aim.scale(CROWN_STEP)) : position();
            crown = new Cone(floor(crownStep), aim);
            telegraphChannel(crown.zone(), STRIKE_EVERY);
        }
        for (int a = -60; a <= 60; a += 20) {
            Vec3 d = cone.dir().yRot((float) Math.toRadians(a));
            particles(ParticleTypes.SWEEP_ATTACK, cone.apex().add(d.scale(CROWN_REACH * 0.7)).add(0, 1.2, 0), 1, 0);
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2f, 0.7f + 0.1f * n);
    }

    /**
     * Crown Strike's step to {@code to} (flat), checked again as he takes it ({@link #walk}: ground under him, his box
     * clear), moved with vanilla's collision; a step that no longer fits (a hole opened, a block placed) is not taken.
     */
    private void stepTo(Vec3 to) {
        Vec3 by = new Vec3(to.x - getX(), 0, to.z - getZ());
        double d = by.horizontalDistance();
        if (d > 1e-6 && canWalk(by.scale(1 / d), d)) move(MoverType.SELF, by);
    }

    /** Whether he can walk {@code d} blocks from where he stands along the flat unit {@code dir} ({@link #walk}). */
    private boolean canWalk(Vec3 dir, double d) {
        return walk(position(), getY(), dir, d) >= d - 1e-6;
    }

    /** How far a lunge from {@code from} along {@code dir} goes: up to 12 blocks, as far as he walks ({@link #walk}). */
    double lungeReach(Vec3 from, Vec3 dir) {
        return walk(from, from.y, dir, LUNGE_LENGTH);
    }

    /**
     * One tick of the lunge's slide (as StormTitan.dashStep): its share of the line, checked again from where he stands
     * ({@link #walk}: a hole that opened in the windup, a block placed since, stops him at its edge, and the slide ends
     * there), moved with vanilla's collision; then the way he has swept so far is hit, each player once a lunge
     * ({@link #hit}: a hit the victim's immunity swallowed is tried again on the next tick). Nothing beyond where he got
     * is hit, so a player behind a wall that stopped him is safe.
     */
    private void lungeStep(Line line) {
        if (!lungeStopped) {
            double done = line.along(position());
            double want = Math.min(line.length(), done + line.length() / LUNGE_ACTIVE) - done;
            if (want > 1e-6) {
                double ok = walk(position(), getY(), line.dir(), want);
                if (ok > 1e-6) move(MoverType.SELF, line.dir().scale(ok));
                if (ok < want - 1e-6) lungeStopped = true;
            }
        }
        double swept = Mth.clamp(line.along(position()), 0, line.length());
        for (LivingEntity e : enemiesIn(line.zone(swept))) hit(e, AscendantDamage.LUNGE, lungeHits);
        dust(position().add(0, 1.2, 0), GOLD, 6, 0.3);
    }

    /**
     * Verdict's landing (the flat spot, at the height of the ground he lands on): on the ground under his target, or 8
     * blocks towards it; where his body does not fit there ({@link #restAt}, from the target's feet), half a block at a time
     * back towards him, the first spot where it does, inside the leash and within his leap's height
     * ({@link #VERDICT_HEIGHT}) of him. Where none does, where he stands. The warning is drawn round it, and the hits
     * come from exactly there ({@link #verdictHits}): one origin, at his rest height.
     */
    Vec3 verdictLanding(LivingEntity t) {
        Vec3 dir = flat(position(), t.position());
        double dist = Math.min(Math.hypot(t.getX() - getX(), t.getZ() - getZ()), VERDICT_LEAP);
        for (double d = dist; d > WALK_STEP / 2; d -= WALK_STEP) {
            Vec3 p = position().add(dir.scale(d));
            if (!inLeash(p)) continue;
            double h = restAt(p, t.getY(), VERDICT_DEPTH);
            if (!Double.isNaN(h) && Math.abs(h - getY()) <= VERDICT_HEIGHT) return new Vec3(p.x, h, p.z);
        }
        return position();
    }

    /**
     * Verdict's impact: the landing checked again ({@link #restAt}: a hole opened, a pillar risen or a block placed since
     * the warning) and taken. Whether he landed where the warning showed (a leap where he stands, the warning round him,
     * always does). Where the landing no longer fits he stays where he stands and the slam fizzles, with no hit at all:
     * the warning is the contract, and a player never takes damage outside a drawn zone (the coordinator's decision, Task
     * 10 fix 2).
     */
    private boolean verdictLand(Vec3 to) {
        if (Math.hypot(to.x - getX(), to.z - getZ()) < 1e-6) return true;
        double h = restAt(to, to.y, VERDICT_DEPTH);
        if (Double.isNaN(h) || Math.abs(h - getY()) > VERDICT_HEIGHT || !inLeash(to)) return false;
        moveTo(to.x, h, to.z, getYRot(), getXRot());
        return true;
    }

    /**
     * How far his body walks from {@code from} (standing at height {@code y}) along the flat unit {@code dir}, up to
     * {@code want} blocks: every half block and at {@code want}, each spot inside the leash (measured flat) with his body
     * resting there ({@link #restAt}) at most 2 lower and a step higher than at the spot before. The first spot that fails
     * ends the walk: a wall, a block his body would be in, a drop of more than 2, the rim, a hole. StormTitan.dashSlide's
     * walk, with his box resting on the highest ground under it, so stepping off the 1-block dais (or onto it) is a step.
     */
    double walk(Vec3 from, double y, Vec3 dir, double want) {
        double len = 0;
        for (double d = Math.min(WALK_STEP, want); d > 1e-9; d = Math.min(d + WALK_STEP, want)) {
            Vec3 p = from.add(dir.scale(d));
            if (!inLeash(p)) break;
            double h = restAt(p, y, WALK_DEPTH);
            if (Double.isNaN(h) || h < y - MAX_DROP) break;
            y = h;
            len = d;
            if (d >= want - 1e-9) break;
        }
        return len;
    }

    /**
     * The height his body rests at with its centre on the flat point {@code p}: the highest ground
     * ({@link ZoneGround#groundY} looked for from {@code fromY}, {@code depth} deep) under his box's centre and corners that
     * is at most a step above {@code fromY}, as vanilla rests a body on the highest block under any part of it (at a
     * ledge's edge on the ledge, at a step's foot on the step). NaN where his centre has no ground in reach (the void, a
     * hole, the rim), where that ground is more than a step up (a wall), or where his box at that height is not clear.
     * The box is checked 1e-4 short at its foot and its head (touching faces never collide): clear of the ground he rests
     * on, and room under a ceiling exactly his 3 blocks up, as vanilla lets him stand there.
     */
    double restAt(Vec3 p, double fromY, int depth) {
        double centre = groundAt(p.x, p.z, fromY, depth);
        if (Double.isNaN(centre) || centre > fromY + MAX_RISE) return Double.NaN;
        double h = centre, r = getBbWidth() / 2 - 1e-3;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                double g = groundAt(p.x + sx * r, p.z + sz * r, fromY, depth);
                if (!Double.isNaN(g) && g > h && g <= fromY + MAX_RISE) h = g;
            }
        }
        AABB box = getBoundingBox().move(p.x - getX(), h - getY(), p.z - getZ()).deflate(0, 1e-4, 0);
        return level().noCollision(this, box) ? h : Double.NaN;
    }

    private double groundAt(double x, double z, double fromY, int depth) {
        return ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), fromY, depth);
    }

    /** Inside the leash he keeps for his own moves ({@link #LEASH_SAFE}), measured flat from home. */
    private boolean inLeash(Vec3 p) {
        Vec3 home = Vec3.atBottomCenterOf(home());
        return Math.hypot(p.x - home.x, p.z - home.z) <= LEASH_SAFE;
    }

    /**
     * The slam (30) inside 3 and the ring wave (22) out to 9, one pattern: each player once. Round {@code at}, the origin
     * and height their warnings were drawn at (Verdict's {@code aimTo}), so they hit exactly the zones those showed.
     */
    private void verdictHits(Vec3 at, boolean slam) {
        Set<UUID> pattern = new HashSet<>();
        if (slam) for (LivingEntity e : enemiesIn(Telegraph.circle(at, SLAM_RADIUS))) hit(e, AscendantDamage.VERDICT_SLAM, pattern);
        for (LivingEntity e : enemiesIn(Telegraph.ring(at, SLAM_RADIUS, RING_RADIUS))) hit(e, AscendantDamage.VERDICT_RING, pattern);
        for (int a = 0; a < 360; a += 15) {
            Vec3 d = new Vec3(0, 0, 1).yRot((float) Math.toRadians(a));
            dust(at.add(d.scale(RING_RADIUS)).add(0, 0.3, 0), GOLD, 2, 0.1);
        }
    }

    /**
     * The riposte's counter (decision E6): each recorded hitter within 16 blocks, once: 36, a slash line, and a knockback
     * of its own where it lands; a raised shield that blocks it takes the knockback with the hit ({@link #land}), as the
     * framework never pushes a blocker on screen (BossKnockback).
     */
    private void counter() {
        riposteOpen = false;
        Set<UUID> pattern = new HashSet<>();
        for (UUID id : List.copyOf(riposteHitters)) {
            if (!(level().getPlayerByUUID(id) instanceof Player p) || !p.isAlive() || p.isSpectator() || p.isCreative()
                    || p.distanceTo(this) > COUNTER_REACH) continue;
            Landing l = land(p, AscendantDamage.RIPOSTE, pattern);
            if (l == Landing.MISSED) continue;
            if (l == Landing.LANDED) BossKnockback.knockback(p, 1.4, getX() - p.getX(), getZ() - p.getZ());
            Vec3 from = position().add(0, 1.6, 0), to = p.position().add(0, 1, 0);
            for (int s = 0; s <= 10; s++) dust(from.lerp(to, s / 10.0), 0xFFFFFF, 1, 0);
        }
        riposteHitters.clear();
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 2f, 0.6f);
    }

    /**
     * The riposte (decision E6, CelestialBoss has no API for it: the Sentinel Construct's shield pattern, before super): in
     * the window a blow whose attacker is a player (melee, or a projectile's owner) is refused, no damage and no poise, its
     * attacker recorded once. The blow only: a projectile is left to vanilla's refused hit, as the Sentinel Construct leaves
     * it, so an arrow or a trident bounces off and keeps its item (a Loyalty trident comes home) and an ender pearl still
     * takes its thrower. Damage without a player attacker, and anything that bypasses invulnerability, goes on as ever.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (riposteOpen && !level().isClientSide && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !inScene()
                && !isDeadOrDying() && src.getEntity() instanceof Player p && !isAlly(p)) {
            riposteHitters.add(p.getUUID());
            playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 1.4f);
            return false;
        }
        return super.hurt(src, amount);
    }

    /**
     * Every AI tick outside scenes: "the riposte was the last" ends with another attack; the realm of the phase is set up
     * when it is not (decision E8: after the intro or the TRANSITION, or after a reload) and its signature ticks.
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        BossAttack a = currentAttack();
        if (a != null && !a.id.equals("riposte_stance")) riposteLast = false;
        int p = phase();
        if (p < ASCENDED && realmUp != p) setUpRealm(p);
        if (realmUp >= 0 && !quiet) realmTick(target);
    }

    /** The next TRANSITION begins: the realm in place goes, whichever it is (decision E4b: skipped realms never stood). */
    @Override
    protected void onPhaseChange(int newPhase) {
        tearDownRealm();
    }

    // ---- the realms (Tasks 11 to 14, decisions E4b, E7, E8) ------------------------------------

    /**
     * Arena-edit tags of the realms: every teardown expires all of them. The floor reskins (the Elements quarters, the
     * star glass, the cracked ring) and the lit gate lamp are fixed ({@link ArenaEdits#fixed}): no target of the fight, a
     * player's break would only dig a pit in his floor or a hole in the gate, so only a creative player breaks them
     * (TrialEvents.onBreak). His pillars, pylons and end rods (Task 12) and the holes keep plain tags: the rods are there
     * to be broken (decision D9's final fix lets a player break a boss's blocks in a running arena).
     */
    public static final String TAG_ELEMENTS = ArenaEdits.fixed("realm_elements"), TAG_PILLARS = "realm_pillars",
            TAG_STARS = ArenaEdits.fixed("realm_stars"), TAG_CRACKS = ArenaEdits.fixed("realm_cracks"), TAG_HOLES = "realm_holes",
            TAG_LAMPS = ArenaEdits.fixed("realm_lamps");
    /** The two Ender pylons' columns and their end rods (Task 12). */
    public static final int PYLON_COUNT = 2;

    public static String pylonTag(int k) {
        return "realm_pylon" + k;
    }

    public static String rodTag(int k) {
        return "realm_rods" + k;
    }

    static List<String> realmTags() {
        List<String> tags = new ArrayList<>(List.of(TAG_ELEMENTS, TAG_PILLARS, TAG_STARS, TAG_CRACKS, TAG_HOLES, TAG_LAMPS));
        for (int k = 0; k < PYLON_COUNT; k++) {
            tags.add(pylonTag(k));
            tags.add(rodTag(k));
        }
        return tags;
    }

    /** The realm phase whose arena and signature stand: -1 none. Not saved: after a reload the realm is set up again. */
    private int realmUp = -1;
    /** The Zenith throne the standing realm was set up on (its C), or null: {@link #throne()} while a realm stands. */
    private @Nullable BlockPos realmThrone;
    /** Bumped at every teardown: a realm's scheduled beats check it, so none outlives its realm. */
    private int realmEpoch;
    /** The game time the standing realm was set up: the signature clocks count from it. */
    private long realmSince;
    /** The standing realm's lingering zones (patches, afterglows, hole edges), discarded at its teardown. */
    private final List<Hazard> realmHazards = new ArrayList<>();
    /** The realms set up, in order (a skipped realm never is). */
    private final List<Integer> realmLog = new ArrayList<>();

    public int realmUp() {
        return realmUp;
    }

    /**
     * Tests: the realm held. Its signature beats are held (pylon beams, constellations, hole patterns, the blade's hints),
     * so only what a test calls happens, and its clock stands still ({@link #realmTicks}), so the blade keeps its element:
     * frost from the setup, or the one {@link #forceElement} or {@link #realmClock} gave it (a kit test that runs past 240
     * ticks still strikes with frost, never with the tide's push or a storm jump). Let go, the clock runs on from where it
     * stood. The arena changes stay. Not saved.
     */
    private boolean quiet;
    /** The standing realm's clock while {@link #quiet} holds it: what {@link #realmTicks} answers then. */
    private long heldTicks;

    public void quiet(boolean q) {
        if (q == quiet) return;
        if (q) heldTicks = realmTicks(); // read while it still runs
        else realmSince = level().getGameTime() - heldTicks;
        quiet = q;
    }

    public List<Integer> realmLog() {
        return List.copyOf(realmLog);
    }

    /** Ticks since the standing realm was set up (0 with none); standing still while {@link #quiet} holds the realm. */
    public long realmTicks() {
        if (realmUp < 0) return 0;
        return quiet ? heldTicks : level().getGameTime() - realmSince;
    }

    /**
     * Tests: the standing realm's clock set to {@code ticks} now ({@link #realmTicks} answers it this tick); it runs on from
     * there, or stands there while {@link #quiet} holds the realm. Nothing without a realm.
     */
    public void realmClock(long ticks) {
        if (realmUp < 0) return;
        realmSince = level().getGameTime() - ticks;
        heldTicks = ticks;
    }

    /**
     * The Zenith throne he fights on: his home C when the floor under it is Zenith Stone; else null (a /summon elsewhere).
     * While a realm stands it answers what the realm's setup found, for the whole realm: the realms change C's own floor
     * block (the Elements quarters reskin it, the Stars' glass covers it, a Void hole can open under it), so the block is
     * read only at the setup, after the floor is restored ({@link #setUpRealm}: the teardown before, or a reload's layers
     * cleared). Between realms (the TRANSITION) it reads the floor as it stands.
     */
    public @Nullable BlockPos throne() {
        return realmUp >= 0 ? realmThrone : liveThrone();
    }

    private @Nullable BlockPos liveThrone() {
        BlockPos c = home();
        return level().getBlockState(c.below()).is(ZenithBlocks.ZENITH_STONE.get()) ? c : null;
    }

    private void setUpRealm(int p) {
        if (realmUp >= 0) tearDownRealm();
        clearRealmTags(); // a reload's layers from before
        realmThrone = liveThrone(); // the floor is its own again: C's block as the template has it
        realmUp = p;
        realmSince = level().getGameTime();
        heldTicks = 0;
        realmLog.add(p);
        lightLamp(Realm.byPhase(p));
        switch (p) {
            case 0 -> setUpElements();
            default -> { }
        }
    }

    private void tearDownRealm() {
        realmEpoch++;
        for (Hazard z : realmHazards) z.discard();
        realmHazards.clear();
        clearRealmTags();
        realmUp = -1;
        realmThrone = null;
    }

    private void clearRealmTags() {
        for (String tag : realmTags()) arena().expire(tag);
    }

    private void realmTick(@Nullable LivingEntity target) {
        switch (realmUp) {
            case 0 -> elementsTick();
            default -> { }
        }
    }

    /** A realm's gate lamp lit, as an arena edit (decision E8), when the throne's lamp of that realm stands there. */
    private void lightLamp(Realm realm) {
        BlockPos c = throne();
        if (c == null) return;
        BlockPos at = c.offset(ZenithArena.lamp(realm));
        BlockState s = level().getBlockState(at);
        if (s.is(ZenithBlocks.ZENITH_LAMP.get()) && s.getValue(ZenithLampBlock.REALM) == realm) {
            arena().set(at, s.setValue(ZenithLampBlock.LIT, true), TAG_LAMPS, ArenaEditData.FOREVER);
        }
    }

    /** The Zenith floor's top blocks (stone, seam stone) from {@code inner} to {@code outer} blocks of C. */
    List<BlockPos> floorTop(BlockPos c, double inner, double outer) {
        List<BlockPos> out = new ArrayList<>();
        int r = (int) Math.ceil(outer);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d2 = dx * dx + dz * dz;
                if (d2 > outer * outer || d2 < inner * inner) continue;
                BlockPos pos = c.offset(dx, -1, dz);
                if (zenithFloor(level().getBlockState(pos))) out.add(pos);
            }
        }
        return out;
    }

    static boolean zenithFloor(BlockState s) {
        return s.is(ZenithBlocks.ZENITH_STONE.get()) || s.is(ZenithBlocks.ZENITH_SEAM_STONE.get());
    }

    /** The ticks a realm's floor change takes to spread from C to its edge ({@link #spreadOverFloor}). */
    public static final int REALM_SPREAD_TICKS = 12;

    /**
     * A realm's floor change spreading out from C ring by ring, the way the Frost Titan's freeze spreads (SpreadingRings),
     * for every realm that reskins the floor (the Elements quarters; Task 13's star glass; Task 14's cracked ring): the
     * Zenith floor's top blocks from {@code inner} to {@code outer} of C ({@link #floorTop}), grouped by their whole-block
     * flat distance r from C, each handed to {@code place} {@code r * REALM_SPREAD_TICKS / ceil(outer)} ticks after the
     * setup (the inner rings at once), so the change runs outward at one speed and reaches its edge after
     * {@link #REALM_SPREAD_TICKS}: some 2000 edits spread over 12 ticks instead of one. Each later ring first checks the
     * realm's epoch, and its blocks again ({@link #zenithFloor}): a teardown during the spread ({@link #tearDownRealm},
     * instant: every realm tag expires) has restored exactly what the rings before it placed, and the rest never comes. A
     * reload restores the old layers at once ({@link #setUpRealm}) and the spread runs again. The rings go through
     * {@link #laterUnlessDead}: none after his death or removal.
     */
    void spreadOverFloor(BlockPos c, double inner, double outer, Consumer<BlockPos> place) {
        int edge = Math.max(1, (int) Math.ceil(outer));
        Map<Integer, List<BlockPos>> byDelay = new TreeMap<>();
        for (BlockPos pos : floorTop(c, inner, outer)) {
            int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
            int ring = (int) Math.sqrt(dx * dx + dz * dz);
            byDelay.computeIfAbsent(ring * REALM_SPREAD_TICKS / edge, d -> new ArrayList<>()).add(pos);
        }
        int epoch = realmEpoch;
        for (Map.Entry<Integer, List<BlockPos>> at : byDelay.entrySet()) {
            List<BlockPos> ring = at.getValue();
            Runnable rise = () -> {
                if (epoch != realmEpoch) return;
                for (BlockPos pos : ring) if (zenithFloor(level().getBlockState(pos))) place.accept(pos);
            };
            if (at.getKey() == 0) rise.run();
            else laterUnlessDead(at.getKey(), rise);
        }
    }

    // ---- the Elements realm (Task 11) -------------------------------------------------------

    /**
     * The blade's four elements in their order, with their colour and their quarter's block: themed, harmless (none falls,
     * holds water or has a block entity), and none changes in place, so the restore always finds the block it put there.
     * No tool turns one into another block (an axe's scrape or strip, a shovel's path, a hoe's tilling), none weathers or
     * takes wax (oxidized copper did both: Task 11 fix), packed ice melts into nothing. The storm's "storm stone" (spec
     * §2.2) is chiseled tuff bricks, grey tiles that read apart from the ice, the prismarine, the black bricks and the
     * cream Zenith floor round them.
     */
    public enum Element {
        FROST(0x9ED8FF, Blocks.PACKED_ICE), TIDE(0x2FB6B0, Blocks.PRISMARINE), STORM(0xF5E26B, Blocks.CHISELED_TUFF_BRICKS),
        MAGMA(0xFF7A2E, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);

        public final int colour;
        private final Block floor;

        Element(int colour, Block floor) {
            this.colour = colour;
            this.floor = floor;
        }

        public BlockState floor() {
            return floor.defaultBlockState();
        }

        /**
         * The quarter of a column (dx, dz from C): south frost, east tide, north storm, west magma. The diagonals
         * (|dx| = |dz|) go to the south and north quarters: frost takes both southern ones and C itself, storm both
         * northern ones, so tide and magma hold only the columns strictly inside their quarter. Cosmetic: frost's and
         * storm's quarters are each one diagonal line larger.
         */
        public static Element quarter(int dx, int dz) {
            if (dz >= Math.abs(dx)) return FROST;
            if (dx > Math.abs(dz)) return TIDE;
            if (-dz >= Math.abs(dx)) return STORM;
            return MAGMA;
        }
    }

    public static final List<String> ELEMENTS_MOVES = List.of("elemental_cascade", "elemental_wave");
    /** The quarters' reach from C. */
    public static final double ELEMENTS_RADIUS = 26;
    /** Decision E7: 12 seconds an element, frost first. */
    public static final int ELEMENT_TICKS = 240;
    /** Frost's slowness (Slowness II, 3 s), tide's throw, storm's jump reach, magma's patch (6 s, 3 x 3). */
    public static final int FROST_TICKS = 60, MAGMA_TICKS = 120;
    public static final double TIDE_KNOCKBACK = 1.8, STORM_REACH = 6, MAGMA_HALF = 1.5;
    /** Fourfold Cascade: four circles, one every 8 ticks from the impact, at the target and 5 blocks round it. */
    public static final int CASCADE_WINDUP = 20, CASCADE_EVERY = 8, CASCADE_ACTIVE = 26, CASCADE_RECOVERY = 12;
    public static final double CASCADE_RADIUS = 3.5, CASCADE_OFFSET = 5;
    /** Elemental Wave: a cone of the blade's element. */
    public static final int WAVE_WINDUP = 18, WAVE_ACTIVE = 6, WAVE_RECOVERY = 14;
    public static final double WAVE_HALF_ANGLE = 35, WAVE_REACH = 14;

    /** A cascade circle's own element while its hits land; null otherwise. */
    private @Nullable Element rider;
    private final Vec3[] cascade = new Vec3[4];

    /** The element at {@code ticks} after the realm's setup. */
    public static Element elementAt(long ticks) {
        return Element.values()[(int) ((ticks / ELEMENT_TICKS) % 4)];
    }

    /** The blade's element now; null outside the Elements realm. */
    public @Nullable Element element() {
        return realmUp == 0 ? elementAt(realmTicks()) : null;
    }

    /**
     * Tests: the blade turned to {@code e} now ({@link #realmClock} at the start of e's 240 ticks: its rhythm goes on from
     * there, or stands still while {@link #quiet} holds the realm).
     */
    public void forceElement(Element e) {
        if (realmUp == 0) realmClock((long) e.ordinal() * ELEMENT_TICKS);
    }

    /** The burning patches' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int magmaTicks() {
        return hazardTicks(MAGMA_TICKS);
    }

    /** The four quarters within 26 of C, spreading out from C ({@link #spreadOverFloor}). */
    private void setUpElements() {
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group g = arena().group(TAG_ELEMENTS, ArenaEditData.FOREVER);
        spreadOverFloor(c, 0, ELEMENTS_RADIUS, pos -> g.set(pos, Element.quarter(pos.getX() - c.getX(), pos.getZ() - c.getZ()).floor()));
    }

    private void elementsTick() {
        long t = realmTicks();
        Element el = elementAt(t);
        if (t % ELEMENT_TICKS == 0) hint("blade_" + el.name().toLowerCase(Locale.ROOT));
        if (t % 5 == 0) dust(position().add(getLookAngle().scale(0.8)).add(0, 1.8, 0), el.colour, 4, 0.25);
    }

    private void bladeRider(Element el, LivingEntity e, float damage) {
        switch (el) {
            case FROST -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FROST_TICKS, 1), this);
            case TIDE -> BossKnockback.knockback(e, TIDE_KNOCKBACK, getX() - e.getX(), getZ() - e.getZ());
            case STORM -> stormJump(e, damage);
            case MAGMA -> magmaPatch(e.position());
        }
    }

    /** Storm (spec §2.2): once an attack, to the nearest other player within 6 the attack has not hit, at half (never under 11). */
    private void stormJump(LivingEntity from, float damage) {
        if (strikes.jumped) return;
        Player next = null;
        double best = STORM_REACH * STORM_REACH;
        for (Player p : level().players()) {
            if (p == from || !isEnemy(p) || strikes.struck.contains(p.getUUID())) continue;
            double d = p.distanceToSqr(from);
            if (d <= best) {
                best = d;
                next = p;
            }
        }
        if (next == null) return;
        strikes.jumped = true;
        strikes.struck.add(next.getUUID());
        if (strike(next, AscendantDamage.stormJump(damage))) {
            Vec3 a = from.position().add(0, 1, 0), b = next.position().add(0, 1, 0);
            for (int s = 0; s <= 8; s++) particles(ParticleTypes.ELECTRIC_SPARK, a.lerp(b, s / 8.0), 2, 0.05);
        }
    }

    /** Magma (spec §2.2): a burning 3 x 3 patch at the victim's feet, drawn in magma's orange, on the one damage-over-time clock (R3). */
    private void magmaPatch(Vec3 at) {
        Telegraph patch = Telegraph.square(floor(at), new Vec3(0, 0, 1), MAGMA_HALF);
        int epoch = realmEpoch;
        realmHazards.removeIf(Hazard::gone); // burnt out: the list keeps only the standing ones
        realmHazards.add(Hazard.start(this, patch, magmaTicks(), AscendantDamage.DOT_GATE, Element.MAGMA.colour, v -> {
            if (epoch == realmEpoch) dot.strike(this, v, AscendantDamage.MAGMA_PULSE);
        }));
        particles(ParticleTypes.LAVA, floor(at).add(0, 0.2, 0), 6, 0.8);
    }

    private void registerElements() {
        // Four warning circles strike one after another, one per element, each with its rider.
        attacks.add(BossAttack.of("elemental_cascade").phases(0, 0).range(0, 20).cooldown(140).weight(10)
                .windup(CASCADE_WINDUP).active(CASCADE_ACTIVE).recovery(CASCADE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    Vec3 at = floor(t.position());
                    cascade[0] = at;
                    for (int k = 1; k < 4; k++) cascade[k] = floor(at.add(aim.yRot((float) Math.toRadians(90 * k)).scale(CASCADE_OFFSET)));
                    for (int k = 0; k < 4; k++) {
                        telegraph(Telegraph.circle(cascade[k], CASCADE_RADIUS), Element.values()[k].colour, CASCADE_WINDUP + k * CASCADE_EVERY);
                    }
                })
                .onImpact((b, t, i) -> cascadeCircle(0, new HashSet<>()))
                .onTick((b, t, i) -> {
                    int k = i - CASCADE_WINDUP;
                    if (k > 0 && k % CASCADE_EVERY == 0 && k / CASCADE_EVERY < 4) cascadeCircle(k / CASCADE_EVERY, null);
                }));

        // A wave of the blade's element along a cone.
        attacks.add(BossAttack.of("elemental_wave").phases(0, 0).range(0, WAVE_REACH).cooldown(120).weight(10)
                .windup(WAVE_WINDUP).active(WAVE_ACTIVE).recovery(WAVE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    Element el = element();
                    telegraph(Telegraph.cone(floor(position()), aim, WAVE_HALF_ANGLE, WAVE_REACH), el != null ? el.colour : GOLD);
                })
                .onTick((b, t, i) -> holdFacing(position().add(aim)))
                .onImpact((b, t, i) -> {
                    hitAll(Telegraph.cone(floor(position()), aim, WAVE_HALF_ANGLE, WAVE_REACH), AscendantDamage.WAVE);
                    Element el = element();
                    for (int s = 2; s <= (int) WAVE_REACH; s += 2) {
                        for (int a = -30; a <= 30; a += 15) {
                            dust(position().add(aim.yRot((float) Math.toRadians(a)).scale(s)).add(0, 0.5, 0), el != null ? el.colour : GOLD, 1, 0.1);
                        }
                    }
                    playSound(SoundEvents.GENERIC_SPLASH, 2f, 0.6f);
                }));
    }

    /** One cascade circle with its element as the rider: each player once over all four circles. */
    private Set<UUID> cascadeHits = new HashSet<>();

    private void cascadeCircle(int k, @Nullable Set<UUID> fresh) {
        if (fresh != null) cascadeHits = fresh;
        Element el = Element.values()[k];
        rider = el;
        try {
            for (LivingEntity e : enemiesIn(Telegraph.circle(cascade[k], CASCADE_RADIUS))) hit(e, AscendantDamage.CASCADE, cascadeHits);
        } finally {
            rider = null;
        }
        dust(cascade[k].add(0, 0.3, 0), el.colour, 30, CASCADE_RADIUS * 0.5);
    }

    /** The flat unit direction from a to b (south when they stand on one spot). */
    static Vec3 flat(Vec3 a, Vec3 b) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        return d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
    }

    /** Coloured dust (0xRRGGBB) for the players near, the look of his hits until Task 19's clips carry them. */
    void dust(Vec3 at, int colour, int count, double spread) {
        Vector3f c = new Vector3f(((colour >> 16) & 255) / 255f, ((colour >> 8) & 255) / 255f, (colour & 255) / 255f);
        particles(new DustParticleOptions(c, 1.6f), at, count, spread);
    }

    void particles(ParticleOptions type, Vec3 at, int count, double spread) {
        if (level() instanceof ServerLevel sl) sl.sendParticles(type, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
    }

    // ---- the run link (decision E9) ----------------------------------------------------------

    @Override public @Nullable UUID runId() { return runId; }
    @Override public void setRunId(@Nullable UUID run) { this.runId = run; }

    /**
     * In a Zenith run (B3a decision H) each participant's loot goes through the Trial's give/owe path: only to one still
     * active in the run, alive and inside the arena at the payout. Their loot is never dropped (the inventory, else owed); the
     * XP orbs, and the plain loot drop when no participant qualifies, still land at the drop spot as for any boss, and
     * {@code TrialFlow.end} discards what is left. Summoned outside a run: as every boss.
     */
    @Override
    protected void giveLoot(ServerLevel sl, UUID id, @Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (runId == null) {
            super.giveLoot(sl, id, sp, here, stack);
            return;
        }
        TrialRun run = TrialRuns.get(sl.getServer()).byId(runId);
        if (run == null || sp == null || !sp.isAlive() || !run.isActive(id) || !sp.level().dimension().equals(run.arena().level())
                || !run.arena().inside(sp.position())) {
            return;
        }
        TrialRewards.giveOrOwe(sp, stack);
    }

    // ---- the temporary end (decision A) ------------------------------------------------------

    /** Whether his health is at or below the break while the temporary end holds. */
    public boolean pastTheBreak() {
        return ENDS_AT_BREAK && getHealth() / getMaxHealth() <= BREAK + PHASE_EPSILON;
    }

    /**
     * A hit that would take him to the break or below takes all his health instead (B3a): he dies of that hit, so the
     * kill, the DEATH scene and the loot are the blow's, and no TRANSITION to stage 5 begins. Absorption comes off the
     * returned amount after this step, so the blow takes his absorption hearts too: they cannot keep him up until his
     * next AI step.
     */
    @Override
    public float finalDamage(DamageSource src, float damage) {
        float lost = super.finalDamage(src, damage);
        if (ENDS_AT_BREAK && !level().isClientSide && lost > 0 && (getHealth() - lost) / getMaxHealth() <= BREAK + PHASE_EPSILON) {
            return getHealth() + getAbsorptionAmount();
        }
        return lost;
    }

    /** Health set below the break some other way (a command): the fight ends at the next AI step, before any stage change. */
    @Override
    protected void customServerAiStep() {
        if (pastTheBreak() && !isDeadOrDying()) {
            hurt(damageSources().genericKill(), Float.MAX_VALUE);
            return;
        }
        super.customServerAiStep();
    }

    // ---- saving ------------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (runId != null) tag.putUUID("RunId", runId);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        runId = tag.hasUUID("RunId") ? tag.getUUID("RunId") : null;
    }
}
