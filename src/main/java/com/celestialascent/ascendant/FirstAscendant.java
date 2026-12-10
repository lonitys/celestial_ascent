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
import com.celestialascent.boss.LineWall;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.core.Fx2;
import com.celestialascent.trial.RunLinked;
import com.celestialascent.trial.TrialRewards;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
    /** The Stars realm's stage index (stage 3): the client darkens the Zenith's sky while he is in it ({@link StarsSky}). */
    public static final int STARS = 2;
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
        registerEnder();
        registerStars();
        registerVoid();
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
    /**
     * The shortest way swept that leaves a lunge's shadow: the shortest line a warning zone draws (Telegraph's minimum
     * length), so the shadow's dark line can always be shown.
     */
    static final double SHADOW_MIN_SWEPT = 0.1;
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
     * this zone, and a pattern can be replayed from it (the Void realm's shadow, {@link #leaveShadow}).
     */
    public record Cone(Vec3 apex, Vec3 dir) {
        public Telegraph zone() {
            return Telegraph.cone(apex, dir, CROWN_HALF_ANGLE, CROWN_REACH);
        }
    }

    /**
     * An Ascendant Lunge's line as its warning was drawn: the grounded start, the flat direction, the length he can go and
     * the half width (the lunge's {@link #LUNGE_HALF_WIDTH}); Blink Chain's cuts are lines too (Task 12, {@link #between}).
     * Its hits come from it, and a pattern can be replayed from it (the Void realm's shadow, {@link #leaveShadow}).
     */
    public record Line(Vec3 from, Vec3 dir, double length, double halfWidth) {
        /** A lunge's line: {@link #LUNGE_HALF_WIDTH} to each side. */
        public Line(Vec3 from, Vec3 dir, double length) {
            this(from, dir, length, LUNGE_HALF_WIDTH);
        }

        /** The line from {@code a} to {@code b}: from a, along the flat direction to b, as long as their flat distance. */
        public static Line between(Vec3 a, Vec3 b, double halfWidth) {
            return new Line(a, flat(a, b), Math.hypot(b.x - a.x, b.z - a.z), halfWidth);
        }

        public Telegraph zone() {
            return zone(length);
        }

        /** The line's first {@code upTo} blocks (the way swept so far); turned to its direction even at length 0. */
        public Telegraph zone(double upTo) {
            return zone(0, upTo);
        }

        /**
         * The stretch from {@code a} to {@code b} blocks along the line (a no further than b): a crescent's way back swept
         * so far; turned to the line's direction even at length 0.
         */
        public Telegraph zone(double a, double b) {
            return Telegraph.line(from.add(dir.scale(a)), from.add(dir.scale(b)), halfWidth).facing(Telegraph.yawOf(dir));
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
     * nothing ({@link #land}): spec §2.2's riders come with every hit he lands, and a blocked one has not landed. A blow:
     * {@link #hit(LivingEntity, float, Set, boolean)} with {@code hazard} false.
     */
    public boolean hit(LivingEntity e, float damage, Set<UUID> pattern) {
        return hit(e, damage, pattern, false);
    }

    /**
     * {@link #hit} as a blow or as a hazard (LANE-GUIDE's strikeHazard row, PHASE3.md "Hazards and blows"). A blow
     * ({@code hazard} false) is his own: his blade, his charge, his slam, what he sends at a player from where he stands.
     * It goes through {@link CelestialBoss#strike}, so a shield raised toward him blocks it, it knocks back away from
     * him, and in the Elements realm the blade's element rides on it once it lands. A hazard ({@code hazard} true) is the
     * arena's, not his blade's: what falls from above, rises from below or pulses from a spot on the floor, a ring or a
     * zone aimed at no one. It goes through {@link CelestialBoss#strikeHazard}: no shield blocks it, it knocks nobody
     * back, and the blade's element never rides on it (a move's own effect, such as a cascade circle's element, is the
     * move's to add).
     */
    public boolean hit(LivingEntity e, float damage, Set<UUID> pattern, boolean hazard) {
        return land(e, damage, pattern, hazard) != Landing.MISSED;
    }

    /** What one hit of his did ({@link #land}). */
    private enum Landing {
        /** Not struck: the pattern had struck the victim already, its damage immunity swallowed the hit, or it was refused. */
        MISSED,
        /** Struck, but a raised shield blocked it ({@link #blockedByShield}): marked, no rider, no push of his own. */
        BLOCKED,
        /** Struck and landed: marked; a landed blow carries the blade's element ({@link #afterHit}), a hazard never does. */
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
     * another player is no hit of this pattern. A hazard ({@code hazard} true) is never blocked, and the blade's element
     * never rides on it: it lands bare.
     */
    private Landing land(LivingEntity e, float damage, Set<UUID> pattern, boolean hazard) {
        if (pattern.contains(e.getUUID())) return Landing.MISSED;
        LivingEntity outerHitting = hitting;
        boolean outerBlocked = hitBlocked;
        hitting = e;
        hitBlocked = false;
        boolean struck, blocked;
        try {
            struck = strike(e, damage, hazard);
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
        if (!hazard) afterHit(e, damage);
        return Landing.LANDED;
    }

    /** As CelestialBoss notes a block for strike's answer, and for {@link #land}: the hit in progress was blocked. */
    @Override
    protected void blockedByShield(LivingEntity defender) {
        super.blockedByShield(defender);
        if (defender == hitting) hitBlocked = true;
    }

    /** Every enemy in a zone, each once: one hit pattern of blows. How many it struck. */
    public int hitAll(Telegraph zone, float damage) {
        return hitAll(zone, damage, false);
    }

    /** {@link #hitAll(Telegraph, float)} as blows or as hazards ({@link #hit(LivingEntity, float, Set, boolean)}). */
    public int hitAll(Telegraph zone, float damage, boolean hazard) {
        Set<UUID> pattern = new HashSet<>();
        int n = 0;
        for (LivingEntity e : enemiesIn(zone)) if (hit(e, damage, pattern, hazard)) n++;
        return n;
    }

    /** What a blow of his carries once it lands: in the Elements realm the blade's element. */
    protected void afterHit(LivingEntity e, float damage) {
        Element el = element();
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

    /**
     * The life of a warning drawn as an attack starts (in its onStart, on attack tick {@code start}) for a hit of that
     * attack on attack tick {@code hit}: the attack's ticks run from the next game tick on, so the warning lives one tick
     * longer than the ticks between them and still stands, filled, on the hit's tick, as a warning drawn with
     * {@link #telegraph(Telegraph, int)} stands on the impact's. A warning that lived only the ticks between would be gone
     * on the tick before its hit.
     */
    static int untilHit(int start, int hit) {
        return hit - start + 1;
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

        // He rushes up to 12 blocks along a warning line at his target, as far as he can go: his gap closer. He starts it
        // only with at least 2 blocks he can walk before him; the AI's pick, the gap-closer rule and the combo (whose
        // first link it is) all check that condition. The check walks the same half-block samples his line is measured
        // with, so a lunge that starts always draws a line of at least 2 blocks.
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
                .onImpact((b, t, i) -> {
                    // The whole line stays warned, filling, until the slide ends: every hit of the slide lands while it
                    // stands, the far end's too.
                    if (lunge != null) telegraph(lunge.zone(), GOLD, LUNGE_ACTIVE);
                    playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (i < LUNGE_WINDUP) {
                        holdFacing(position().add(aim));
                    } else if (lunge != null) {
                        double swept = lungeStep(lunge);
                        // On the slide's last tick its shadow takes the way it swept, never more (decision E5).
                        if (i == LUNGE_WINDUP + LUNGE_ACTIVE - 1 && swept >= SHADOW_MIN_SWEPT) {
                            leaveShadow(lunge.zone(swept), AscendantDamage.LUNGE, false);
                        }
                    }
                }));

        // He leaps onto his target and slams down; a ring wave runs outward. The warning is the contract: the slam and the
        // ring hit exactly the zones drawn round aimTo, and a landing that no longer fits at the impact fizzles.
        attacks.add(BossAttack.of("verdict").phases(0, 3).range(0, 12).cooldown(140).weight(9)
                .windup(VERDICT_WINDUP).active(VERDICT_ACTIVE).recovery(VERDICT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aimTo = verdictLanding(t);
                    pendingLanding = aimTo;
                    telegraph(Telegraph.circle(aimTo, SLAM_RADIUS), GOLD);
                    telegraph(Telegraph.ring(aimTo, SLAM_RADIUS, RING_RADIUS), GOLD);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (i == VERDICT_WINDUP / 2) dust(position().add(0, 2, 0), GOLD, 20, 0.6);
                })
                .onImpact((b, t, i) -> {
                    pendingLanding = null;
                    if (verdictLand(aimTo)) {
                        verdictHits(aimTo, true);
                        // The ring wave's shadow only (decision E5); a fizzled Verdict hit nothing and leaves none.
                        leaveShadow(Telegraph.ring(aimTo, SLAM_RADIUS, RING_RADIUS), AscendantDamage.VERDICT_RING, false);
                        playSound(SoundEvents.ANVIL_LAND, 2f, 0.5f);
                    } else {
                        // The slam fizzles: gold dust and a soft hiss of its own, no hit, so nobody hears an impact.
                        dust(position().add(0, 0.3, 0), GOLD, 16, 0.8);
                        playSound(SoundEvents.FIRE_EXTINGUISH, 0.8f, 0.6f);
                    }
                })
                .onEnd((b, t, i) -> pendingLanding = null)); // cut short in its windup: no landing pending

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
        if (n == 2) leaveShadow(cone.zone(), crownDamage(2), false); // the last strike's cone (decision E5)
        if (n < 2) {
            crownStep = canWalk(aim, CROWN_STEP) ? position().add(aim.scale(CROWN_STEP)) : position();
            crown = new Cone(floor(crownStep), aim);
            telegraph(crown.zone(), GOLD, STRIKE_EVERY); // full on the next strike, standing until it lands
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
     * is hit, so a player behind a wall that stopped him is safe. Returns how far along the line he has swept.
     */
    private double lungeStep(Line line) {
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
        return swept;
    }

    /**
     * Verdict's landing (the flat spot, at the height of the ground he lands on): on the ground under his target, or 8
     * blocks towards it; where his body does not fit there ({@link #restAt}, from the target's feet), half a block at a time
     * back towards him, the first spot where it does, inside the leash and within his leap's height
     * ({@link #VERDICT_HEIGHT}) of him. Where none does, where he stands. The warning is drawn round it, and the hits
     * come from exactly there ({@link #verdictHits}): one origin, at his rest height.
     */
    Vec3 verdictLanding(LivingEntity t) {
        Vec3 at = restToward(t, VERDICT_LEAP);
        return at != null ? at : position();
    }

    /**
     * Where his body comes to rest on the way to {@code t} (the flat spot, at the height of the ground there): on the
     * ground under it, or {@code reach} blocks towards it; where his body does not fit there ({@link #restAt}, from the
     * target's feet), half a block at a time back towards him, the first spot where it does, inside the leash and within
     * his leap's height ({@link #VERDICT_HEIGHT}) of him. Null where none does. Verdict's landing, and Blink Chain's first
     * point (a target hugging a pillar's face still has its point beside it).
     */
    private @Nullable Vec3 restToward(LivingEntity t, double reach) {
        Vec3 dir = flat(position(), t.position());
        double dist = Math.min(Math.hypot(t.getX() - getX(), t.getZ() - getZ()), reach);
        for (double d = dist; d > WALK_STEP / 2; d -= WALK_STEP) {
            Vec3 p = position().add(dir.scale(d));
            if (!inLeash(p)) continue;
            double h = restAt(p, t.getY(), VERDICT_DEPTH);
            if (!Double.isNaN(h) && Math.abs(h - getY()) <= VERDICT_HEIGHT) return new Vec3(p.x, h, p.z);
        }
        return null;
    }

    /**
     * Verdict's impact: the landing checked again ({@link #restAt}: a hole opened, a pillar risen or a block placed since
     * the warning) and taken. Returns whether he landed where the warning showed; a leap onto the spot he stands on, with
     * the warning round him, always does. Where the landing no longer fits he stays where he stands and the slam fizzles,
     * with no hit at all: the warning is the contract, and a player never takes damage outside a drawn zone.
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
            Landing l = land(p, AscendantDamage.RIPOSTE, pattern, false);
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
     * when it is not (decision E8: after the intro or the TRANSITION, or after a reload) and its signature ticks; in the
     * Void realm a fall of his through a hole ends back on his home ({@link #voidFallGuard}).
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        BossAttack a = currentAttack();
        if (a != null && !a.id.equals("riposte_stance")) riposteLast = false;
        int p = phase();
        if (p < ASCENDED && realmUp != p) setUpRealm(p);
        if (realmUp >= 0 && !quiet) realmTick(target);
        if (realmUp == 3) voidFallGuard(throne());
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
     * (TrialEvents.onBreak). So is the Ender realm's cover: its pillars and the pylons' bodies, since spec §2.2 makes the
     * pillars the cover that blocks the beam and breaking the rods the answer to the pylons. Only the end rods
     * ({@link #rodTag}) and the holes keep plain tags: the rods are there to be broken (decision D9: a player may break a
     * boss's own blocks in a running arena).
     */
    public static final String TAG_ELEMENTS = ArenaEdits.fixed("realm_elements"), TAG_PILLARS = ArenaEdits.fixed("realm_pillars"),
            TAG_STARS = ArenaEdits.fixed("realm_stars"), TAG_CRACKS = ArenaEdits.fixed("realm_cracks"), TAG_HOLES = "realm_holes",
            TAG_LAMPS = ArenaEdits.fixed("realm_lamps");
    /** The two Ender pylons' columns and their end rods (Task 12). */
    public static final int PYLON_COUNT = 2;

    /** Pylon k's body, its purpur column: fixed, as the pillars ({@link #TAG_PILLARS}). */
    public static String pylonTag(int k) {
        return ArenaEdits.fixed("realm_pylon" + k);
    }

    /** Pylon k's two end rods: a plain tag, so a player breaks them (spec §2.2: both broken silence the pylon). */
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

    /**
     * The realm phase whose arena and signature stand: -1 none. After a reload the realm is set up again, from what was
     * saved of it ({@link #pendingRealm}).
     */
    private int realmUp = -1;
    /**
     * The standing realm as it was saved ({@link #addAdditionalSaveData}: its phase, its clock, each realm's own state in
     * a compound of its own), read back and waiting for the setup after the reload ({@link #setUpRealm}), which takes it
     * when the phase is the same; null when nothing waits.
     */
    private @Nullable CompoundTag pendingRealm;
    /** The Zenith throne the standing realm was set up on (its C), or null: {@link #throne()} while a realm stands. */
    private @Nullable BlockPos realmThrone;
    /** Bumped at every teardown: a realm's scheduled beats check it, so none outlives its realm. */
    private int realmEpoch;
    /** The game time the standing realm was set up: the signature clocks count from it. */
    private long realmSince;
    /** The standing realm's lingering zones (patches, afterglows, hole edges), discarded at its teardown. */
    private final List<Hazard> realmHazards = new ArrayList<>();
    /**
     * The standing realm's own warnings, owned by no attack (a pylon's beam line, Task 12; a constellation's lines and
     * stars, Task 13; a void hole's square and a shadow): discarded at its teardown, as the hit they warn of never comes
     * then (the realm's epoch), so no warning outlives its realm.
     */
    private final List<WarningZone> realmZones = new ArrayList<>();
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
     * stood. The arena changes stay, and the arena's upkeep keeps running while it is held: the Ender realm still raises a
     * pillar column or a pylon that a creature kept from rising, and arms that pylon ({@link #enderUpkeep}), since that
     * keeps the arena and is no signature beat. Not saved.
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

    /**
     * The realm of phase {@code p} set up: the floor its own again, the clock from now, the lamp lit, the realm's arena.
     * After a reload the saved realm of the same phase ({@link #pendingRealm}) carries on: its clock goes on from where it
     * stood (the blade's element, the pylons' and the constellations' beats keep their rhythm) and the realm is raised
     * again from its saved state (the Ender realm's rods and marked spots, the Void realm's holes in flight).
     */
    private void setUpRealm(int p) {
        if (realmUp >= 0) tearDownRealm();
        clearRealmTags(); // a reload's layers from before
        CompoundTag saved = pendingRealm != null && pendingRealm.getInt("Phase") == p ? pendingRealm : null;
        pendingRealm = null;
        realmThrone = liveThrone(); // the floor is its own again: C's block as the template has it
        realmUp = p;
        realmSince = level().getGameTime();
        heldTicks = 0;
        if (saved != null) realmClock(saved.getLong("Ticks"));
        realmLog.add(p);
        lightLamp(Realm.byPhase(p));
        switch (p) {
            case 0 -> setUpElements();
            case 1 -> setUpEnder(saved != null && saved.contains("Ender", Tag.TAG_COMPOUND) ? saved.getCompound("Ender") : null);
            case 2 -> setUpStars();
            case 3 -> setUpVoid(saved != null && saved.contains("Void", Tag.TAG_COMPOUND) ? saved.getCompound("Void") : null);
            default -> { }
        }
    }

    /**
     * The standing realm goes: its beats stop (the realm's epoch), its lingering zones and warnings go, its arena edits
     * are restored. The Void realm's restore closes its holes, so its fall guard runs once more after it: a hole that
     * closed round him leaves him on his home, not in the floor.
     */
    private void tearDownRealm() {
        int was = realmUp;
        BlockPos c = realmThrone;
        realmEpoch++;
        for (Hazard z : realmHazards) z.discard();
        realmHazards.clear();
        for (WarningZone z : realmZones) z.discard();
        realmZones.clear();
        clearRealmTags();
        realmUp = -1;
        realmThrone = null;
        if (was == 3) voidFallGuard(c);
    }

    private void clearRealmTags() {
        for (String tag : realmTags()) arena().expire(tag);
    }

    private void realmTick(@Nullable LivingEntity target) {
        switch (realmUp) {
            case 0 -> elementsTick();
            case 1 -> enderTick(target);
            case 2 -> starsTick();
            case 3 -> voidTick();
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

    /** The ticks a realm's floor change takes to spread from its inner edge to its outer one ({@link #spreadOverFloor}). */
    public static final int REALM_SPREAD_TICKS = 12;

    /**
     * A realm's floor change spreading outward ring by ring, the way the Frost Titan's freeze spreads (SpreadingRings),
     * for every realm that reskins the floor (the Elements quarters; Task 13's star glass; Task 14's cracked ring): the
     * Zenith floor's top blocks from {@code inner} to {@code outer} of C ({@link #floorTop}), grouped by their whole-block
     * flat distance r from C, each handed to {@code place} {@code (r - floor(inner)) * REALM_SPREAD_TICKS / (ceil(outer) -
     * floor(inner))} ticks after the setup (its innermost ring at once), so the change runs outward from its inner edge at
     * one speed and reaches its outer edge after {@link #REALM_SPREAD_TICKS}: some 2000 edits spread over 12 ticks instead
     * of one. A ring that starts away from C (the Void realm's cracks, 22 to 30 out) rises over the whole spread too,
     * its first ring on the first tick (the delay is measured from {@code inner}, not from C); one from C (the Elements
     * quarters, inner 0) keeps r * 12 / ceil(outer). Each later ring first checks the realm's epoch, and its
     * blocks again ({@link #zenithFloor}): a teardown during the spread ({@link #tearDownRealm}, instant: every realm tag
     * expires) has restored exactly what the rings before it placed, and the rest never comes. A reload restores the old
     * layers at once ({@link #setUpRealm}) and the spread runs again. The rings go through {@link #laterUnlessDead}: none
     * after his death or removal. Public for tests.
     */
    public void spreadOverFloor(BlockPos c, double inner, double outer, Consumer<BlockPos> place) {
        int start = Math.max(0, (int) Math.floor(inner));
        int span = Math.max(1, (int) Math.ceil(outer) - start);
        Map<Integer, List<BlockPos>> byDelay = new TreeMap<>();
        for (BlockPos pos : floorTop(c, inner, outer)) {
            int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
            int ring = (int) Math.sqrt(dx * dx + dz * dz);
            byDelay.computeIfAbsent(Math.max(0, ring - start) * REALM_SPREAD_TICKS / span, d -> new ArrayList<>()).add(pos);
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

    /**
     * The life to start a lingering zone with ({@link Hazard#start}) that pulses on the one clock every
     * {@link AscendantDamage#DOT_GATE} ticks for {@code ticks}: one tick more, since a Hazard pulses only at the ticks
     * below its life, so the pulse at {@code ticks} comes too and the zone pulses ticks / 20 times, one pulse a second as
     * decision E5's table counts them: the beam's afterglow (40 ticks) twice, 60 at tier IV three times; the magma patch
     * (120) six times, 180 at tier IV nine; a void hole's edge as the patch.
     */
    static int pulsedFor(int ticks) {
        return ticks + 1;
    }

    // ---- the Elements realm (Task 11) -------------------------------------------------------

    /**
     * The blade's four elements in their order, with their colour and their quarter's block: themed, harmless (none falls,
     * holds water or has a block entity), and none changes in place, so the restore always finds the block it put there.
     * No tool turns one into another block (an axe's scrape or strip, a shovel's path, a hoe's tilling), none weathers or
     * takes wax (oxidized copper would do both). Packed ice never melts, by light or anything else, and breaking it
     * leaves no water (plain ice does both). The storm's "storm stone" (spec §2.2) is chiseled tuff bricks, grey tiles
     * that read apart from the ice, the prismarine, the black bricks and the cream Zenith floor round them.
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

    /** The blade's element riding on a blow he landed on {@code e} (spec §2.2): the tide throws away from him. */
    private void bladeRider(Element el, LivingEntity e, float damage) {
        elementOn(el, e, damage, position());
    }

    /**
     * What element {@code el} does to {@code e}, struck by {@code damage}: frost slows, the tide throws back hard away from
     * {@code from} (measured flat; away from him for one standing right on it), the storm jumps on to the nearest other
     * player, magma leaves a burning patch at the feet. The blade's rider throws away from him; a cascade circle's
     * element, the move's own effect, throws out of its circle.
     */
    private void elementOn(Element el, LivingEntity e, float damage, Vec3 from) {
        switch (el) {
            case FROST -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FROST_TICKS, 1), this);
            case TIDE -> {
                double dx = from.x - e.getX(), dz = from.z - e.getZ();
                if (dx * dx + dz * dz < 1e-4) {
                    dx = getX() - e.getX();
                    dz = getZ() - e.getZ();
                }
                BossKnockback.knockback(e, TIDE_KNOCKBACK, dx, dz);
            }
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

    /**
     * Magma (spec §2.2): a burning 3 x 3 patch at the victim's feet for 6 s, drawn in magma's orange, pulsing once a second
     * on the one damage-over-time clock (R3), six times ({@link #pulsedFor}).
     */
    private void magmaPatch(Vec3 at) {
        Telegraph patch = Telegraph.square(floor(at), new Vec3(0, 0, 1), MAGMA_HALF);
        int epoch = realmEpoch;
        realmHazards.removeIf(Hazard::gone); // burnt out: the list keeps only the standing ones
        realmHazards.add(Hazard.start(this, patch, pulsedFor(magmaTicks()), AscendantDamage.DOT_GATE, Element.MAGMA.colour, v -> {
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
                        telegraph(Telegraph.circle(cascade[k], CASCADE_RADIUS), Element.values()[k].colour, untilHit(i, CASCADE_WINDUP + k * CASCADE_EVERY));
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

    /** The running cascade's pattern: each player once over all four circles. */
    private Set<UUID> cascadeHits = new HashSet<>();

    /**
     * Cascade circle k: its element erupts from the floor in the circle, a hazard (it rises from below, out of a circle
     * drawn on the floor, not from his blade): past every shield, no knockback from him, and the blade's own element
     * never rides on it. The circle's element is the move's own effect (spec §2.2: "each with its rider"): it comes with
     * every hit the circle lands, its tide throwing out of the circle ({@link #elementOn}).
     */
    private void cascadeCircle(int k, @Nullable Set<UUID> fresh) {
        if (fresh != null) cascadeHits = fresh;
        Element el = Element.values()[k];
        for (LivingEntity e : enemiesIn(Telegraph.circle(cascade[k], CASCADE_RADIUS))) {
            if (land(e, AscendantDamage.CASCADE, cascadeHits, true) == Landing.LANDED) elementOn(el, e, AscendantDamage.CASCADE, cascade[k]);
        }
        dust(cascade[k].add(0, 0.3, 0), el.colour, 30, CASCADE_RADIUS * 0.5);
    }

    // ---- the Ender realm (Task 12) ----------------------------------------------------------

    public static final List<String> ENDER_MOVES = List.of("blink_chain", "imperial_lance");
    /** The four broken pillars (cover, spec §2.2): (dx, dz) of a 2 x 2 column's north-west corner from C, and its height. */
    public static final int[][] PILLARS = {{11, 0, 4}, {-12, 0, 5}, {0, 11, 3}, {0, -12, 4}};
    /** The two pylons on the rim: (dx, dz) from C; a column of 4 purpur, two end rods on top. */
    public static final int[][] PYLONS = {{24, 0}, {-24, 0}};
    /** A pylon's purpur rows, and the ticks between two rows as the pillars and the pylons rise (LineWall). */
    public static final int PYLON_HEIGHT = 4, ROW_DELAY = 3;
    /**
     * Ticks from the Ender realm's setup until all of it stands: the end rods come then, after every pillar's and pylon's
     * last row (a 5-high pillar's top row rises at 12).
     */
    public static final int ENDER_RISE_TICKS = PYLON_HEIGHT * ROW_DELAY + 2;
    /**
     * The Ender realm's upkeep, every this many ticks while it stands ({@link #enderUpkeep}): a pillar column or a pylon
     * that could not rise for a creature in its way rises once the way is free, and a pylon gets its rods then.
     */
    public static final int ENDER_UPKEEP_TICKS = 20;
    /**
     * What the Ender realm raises: purpur pillar (the pillars), purpur (the pylons' bodies), end rods standing up. None
     * changes in place (no tool's change, no wax: EnderRealmTests checks it), as TrialEvents.editGuarded requires of every
     * block a boss places.
     */
    public static final BlockState PILLAR_STATE = Blocks.PURPUR_PILLAR.defaultBlockState(), PYLON_STATE = Blocks.PURPUR_BLOCK.defaultBlockState(),
            ROD_STATE = Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP);
    /** Decision E7: a beam every 160 ticks a pylon (the second half a beat later), warned 30 ticks, the first 40 ticks in. */
    public static final int BEAM_FIRST = 40, BEAM_EVERY = 160, BEAM_WARNING = 30;
    /**
     * The beam's line (its length and half width) and the height of its ray over the floor: chest high, so the pillars
     * block it. 56 long, measured from its pylon: from either pylon it reaches every floor column of the throne to its far
     * corner, the rim and the gates too (the farthest some 55 off), so silencing one pylon leaves no spot out of the
     * other's reach.
     */
    public static final double BEAM_LENGTH = 56, BEAM_HALF_WIDTH = 1.0, BEAM_HEIGHT = 1.2;
    /** The beam as it is seen: one Fx2 beam this wide, for this many ticks. */
    private static final double BEAM_GLOW = 0.35;
    private static final int BEAM_FX_TICKS = 10;
    /** A stand-in's column of light ({@link #markColumn}): shown every this many ticks to the players within MARK_SEEN of it. */
    private static final int MARK_EVERY = 10;
    private static final double MARK_SEEN = 64;
    /**
     * Blink Chain: three points, a blink every 10 ticks from the impact. Not sooner: a player's damage immunity lasts 10
     * ticks after a hit and swallows an equal one, so a player where two cuts meet takes both (18 each, decision E5).
     */
    public static final int BLINK_WINDUP = 24, BLINK_EVERY = 10, BLINK_ACTIVE = 22, BLINK_RECOVERY = 16;
    public static final double BLINK_STEP = 6, BLINK_HALF_WIDTH = 1.0;
    /** Imperial Lance: three rings 3 wide round its spot, one every 12 ticks from the impact. */
    public static final int LANCE_WINDUP = 18, LANCE_EVERY = 12, LANCE_ACTIVE = 26, LANCE_RECOVERY = 12;
    public static final double LANCE_RING = 3;

    /**
     * An Imperial Lance as it was thrown: the spot where it sticks in the floor. Its three rings come from it (as a
     * lunge's hits from its {@link Line}), so a pattern can be replayed from it.
     */
    public record Lance(Vec3 at) {
        /** Ring k (0 to 2) round the spot: the circle of 3 first, then 3 to 6, then 6 to 9. */
        public Telegraph ring(int k) {
            return k == 0 ? Telegraph.circle(at, LANCE_RING) : Telegraph.ring(at, LANCE_RING * k, LANCE_RING * (k + 1));
        }
    }

    /** The running Blink Chain's three points, where his body rests at each (a point that did not fit: the one before). */
    private final Vec3[] blink = new Vec3[3];
    /** Its three cuts as their warnings were drawn: from where he stood to the first point, then point to point; null for none. */
    private final Line[] blinkCuts = new Line[3];
    /** The warnings of its cuts (null for none): a chain that breaks off takes those still to come away. */
    private final WarningZone[] blinkWarnings = new WarningZone[3];
    /** Whether the running Blink Chain has ended early: a point that no longer fit when he got to it. */
    private boolean blinkStopped;
    private Lance lance = new Lance(Vec3.ZERO);

    /** Every pylon's bit ({@link #markedPylons}) and every rod's ({@link #rodsToPlace}). */
    private static final int ALL_PYLONS = (1 << PYLON_COUNT) - 1, ALL_RODS = (1 << 2 * PYLON_COUNT) - 1;
    /** Where each pylon's beam starts, floor level at its centre (a real pylon's or a marked spot's); set at the setup. */
    private final Vec3[] pylonAt = new Vec3[PYLON_COUNT];
    /**
     * The end rods still to place while the Ender realm stands, bit 2k + r for rod r (0 the lower) of pylon k. A rod
     * leaves it as it is placed, so none is ever placed twice: a rod a player broke stays broken. A pylon with none left
     * is armed ({@link #armed}). After a reload it holds the rods that stood at the save and those not placed yet.
     */
    private int rodsToPlace = ALL_RODS;
    /**
     * The marked spots, bit k for pylon k (the framework's stand-in, as the Sentinel Construct's marked pylons): a pylon
     * the arena refused (arena changes off, mob griefing, a claim), or every pylon away from a Zenith throne; never one
     * already armed. A marked spot fires on the pylons' clock with the same warning and beam; it has no rods, so nothing
     * silences it.
     */
    private int markedPylons;

    /** A pylon's end rods standing now (boss-placed blocks; broken ones are gone from the list). */
    public List<BlockPos> rods(int k) {
        return arena().positions(rodTag(k));
    }

    /** Whether pylon k is armed (while the Ender realm stands): every rod it gets is placed, and none comes back. */
    public boolean armed(int k) {
        return (rodsToPlace >> 2 * k & 3) == 0;
    }

    /** Whether pylon k is a marked spot (while the Ender realm stands): it fires with no pylon and no rods. */
    public boolean marked(int k) {
        return (markedPylons >> k & 1) != 0;
    }

    /**
     * Whether pylon k fires from its spot with no rod to break (while the Ender realm stands): a marked spot, or a pylon
     * not armed yet with no rod standing, kept down by a creature parked on its spot (an armor stand too) or still rising.
     * That stand-in fires at its beat as a marked spot does, its column of light shown ({@link #showsColumn}), until the
     * pylon has risen and been armed; from then on its rods decide ({@link #fires}). So no creature on a spot keeps a beam
     * off.
     */
    private boolean standIn(int k) {
        return marked(k) || !armed(k) && rods(k).isEmpty();
    }

    /**
     * Whether pylon k fires at its beat: a stand-in ({@link #standIn}) or a pylon with a rod standing. An armed pylon with
     * both its rods broken is silent for the rest of the phase: silenced means silent.
     */
    private boolean fires(int k) {
        return standIn(k) || !rods(k).isEmpty();
    }

    /** The beam's afterglow: 40 ticks, x1.5 from tier IV on (decision E7). */
    public int afterglowTicks() {
        return hazardTicks(AscendantDamage.AFTERGLOW_TICKS);
    }

    private static BlockPos pylonBase(BlockPos c, int k) {
        return c.offset(PYLONS[k][0], 0, PYLONS[k][1]);
    }

    /** The bottom blocks of a pillar's four columns. */
    private static List<BlockPos> pillarBases(BlockPos c, int[] s) {
        return List.of(c.offset(s[0], 0, s[1]), c.offset(s[0] + 1, 0, s[1]), c.offset(s[0], 0, s[1] + 1), c.offset(s[0] + 1, 0, s[1] + 1));
    }

    /**
     * The Ender realm's arena (spec §2.2 phase 2). On a throne the four broken pillars and the two pylons rise row by row
     * ({@link LineWall#raise}: each row on its row below, into free space only), then each pylon's two end rods,
     * {@link #ENDER_RISE_TICKS} after the setup, on a pylon whose top row stands ({@link #armPylon}). The pillars and the
     * pylons' bodies are fixed edits ({@link #TAG_PILLARS}, {@link #pylonTag}); the rods are plain, there to be broken. A
     * teardown while they rise stops the rest: a row rises only on its row below, which the teardown restored, and the
     * rods check the epoch. What a creature kept from rising rises later ({@link #enderUpkeep}).
     * <p>
     * Where the arena refuses a pylon, it becomes a marked spot ({@link #markedPylons}), decided pylon by pylon: one that
     * rose stays a real pylon. Away from a Zenith throne no block changes and the pylons are marked spots, measured from
     * his home, on the ground there looked for from his feet down ({@link ZoneGround#groundUnder}: a ledge a block or two
     * over his feet is never taken), or at the height of his feet where there is none in reach, so the line and the column
     * are never drawn in the void and the beam can hit. Where the arena refuses every change (arena changes off, no mob
     * griefing there) that is decided at once: every pylon not armed is a marked spot, their hint goes out now, and no
     * pillar is tried, then or later. The hint says which: marked spots when there is one. A pylon a creature keeps from
     * rising fires from its spot meanwhile ({@link #standIn}).
     * <p>
     * Realms are set up only outside attacks (after a scene, after a reload, or a knight loaded straight into a phase):
     * LineWall's rows are the running attack's laters ({@link CelestialBoss#later}), so a setup during an attack that was
     * then cut short would stop every row still to rise. The upkeep raises those too. After a reload {@code saved} (the
     * realm's saved state, {@link #enderState}) keeps the marked spots and the rods: a rod a player broke stays broken, so a
     * silenced pylon stays silent, and it never becomes a marked spot, refused or not (it is armed: nothing of it is left to
     * place).
     */
    private void setUpEnder(@Nullable CompoundTag saved) {
        boolean restored = saved != null && saved.contains("Rods");
        rodsToPlace = restored ? saved.getByte("Rods") & ALL_RODS : ALL_RODS;
        markedPylons = restored ? saved.getByte("Marked") & ALL_PYLONS : 0;
        BlockPos c = throne();
        BlockPos centre = c != null ? c : home();
        for (int k = 0; k < PYLON_COUNT; k++) {
            BlockPos base = pylonBase(centre, k);
            Vec3 foot = Vec3.atBottomCenterOf(base);
            if (c == null) {
                double y = ZoneGround.groundUnder(level(), base.getX() + .5, base.getZ() + .5, getY(), 16);
                foot = new Vec3(foot.x, Double.isNaN(y) ? getY() : y, foot.z);
            }
            pylonAt[k] = foot;
        }
        if (c == null || !arena().allowed()) {
            // Nothing rises: away from a throne no block changes, and where the arena refuses every change no pillar is
            // tried. Every pylon not armed is a marked spot at once; a silenced one stays silent.
            for (int k = 0; k < PYLON_COUNT; k++) if (!armed(k)) markedPylons |= 1 << k;
            hint(markedPylons != 0 ? "ender_marked" : "ender_pylons");
            return;
        }
        ArenaEdits.Group pillars = arena().group(TAG_PILLARS, ArenaEditData.FOREVER);
        for (int[] s : PILLARS) LineWall.raise(this, pillarBases(c, s), s[2], r -> PILLAR_STATE, ROW_DELAY, pillars);
        for (int k = 0; k < PYLON_COUNT; k++) {
            if (marked(k)) continue;
            LineWall body = LineWall.raise(this, List.of(pylonBase(c, k)), PYLON_HEIGHT, r -> PYLON_STATE, ROW_DELAY,
                    arena().group(pylonTag(k), ArenaEditData.FOREVER));
            if (body.refused() && !armed(k)) markedPylons |= 1 << k; // armed: nothing left to place, a silenced pylon stays silent
        }
        int epoch = realmEpoch;
        laterUnlessDead(ENDER_RISE_TICKS, () -> {
            if (epoch != realmEpoch) return;
            for (int k = 0; k < PYLON_COUNT; k++) armPylon(c, k);
        });
        enderUpkeep(c, epoch);
        hint(markedPylons != 0 ? "ender_marked" : "ender_pylons");
    }

    /**
     * The Ender realm's upkeep on the throne {@code c}, every {@link #ENDER_UPKEEP_TICKS} while the realm of {@code epoch}
     * stands: the missing rows of every pillar column and of every pylon not yet armed, one row a beat, bottom up, into
     * free space only (never into a creature: one standing on a spot holds that column back, an armor stand for good, and
     * a pylon held back fires from its spot meanwhile, {@link #standIn}), then, once its top row stands, that pylon's rods
     * ({@link #armPylon}). An armed pylon is left as it is, so rods a player broke never come back. A pylon row the arena
     * refuses makes that pylon a marked spot; a pillar's refused row leaves its column as it is.
     */
    private void enderUpkeep(BlockPos c, int epoch) {
        laterUnlessDead(ENDER_UPKEEP_TICKS, () -> {
            if (epoch != realmEpoch) return;
            ArenaEdits.Group pillars = arena().group(TAG_PILLARS, ArenaEditData.FOREVER);
            for (int[] s : PILLARS) {
                for (BlockPos base : pillarBases(c, s)) raiseMissing(base, s[2], TAG_PILLARS, PILLAR_STATE, pillars);
            }
            for (int k = 0; k < PYLON_COUNT; k++) {
                if (marked(k) || armed(k)) continue;
                int stood = raiseMissing(pylonBase(c, k), PYLON_HEIGHT, pylonTag(k), PYLON_STATE, arena().group(pylonTag(k), ArenaEditData.FOREVER));
                if (stood == -2) markPylon(k);
                else if (stood == PYLON_HEIGHT) armPylon(c, k);
            }
            enderUpkeep(c, epoch);
        });
    }

    /**
     * A column's next missing row: the lowest row whose own edit ({@code tag}) does not stand is set where the space is
     * free ({@link LineWall#free}: no block, no creature), one row a call, so a column held back rises row by row once it
     * is free, as at the setup, not all at once. How many rows stand now from the bottom, the whole column at
     * {@code height}; -2 when the arena refused a free row.
     */
    private int raiseMissing(BlockPos base, int height, String tag, BlockState state, ArenaEdits.Group group) {
        boolean raised = false;
        for (int r = 0; r < height; r++) {
            BlockPos at = base.above(r);
            if (tag.equals(arena().standingTag(at))) continue;
            if (raised || !LineWall.free(level(), at)) return r;
            if (!group.set(at, state)) return -2;
            raised = true;
        }
        return height;
    }

    /**
     * Pylon k's end rods on the throne {@code c}, once its top row stands as his own edit: each rod still to place
     * ({@link #rodsToPlace}), the lower first, into free space only; a creature or a block in the way leaves the rest for
     * the next try ({@link #enderUpkeep}). A rod placed leaves the list for good. A rod the arena refuses makes the pylon
     * a marked spot. Nothing for an armed pylon or a marked spot.
     */
    private void armPylon(BlockPos c, int k) {
        if (armed(k) || marked(k)) return;
        BlockPos base = pylonBase(c, k);
        if (!pylonTag(k).equals(arena().standingTag(base.above(PYLON_HEIGHT - 1)))) return;
        ArenaEdits.Group rods = arena().group(rodTag(k), ArenaEditData.FOREVER);
        for (int r = 0; r < 2; r++) {
            int bit = 1 << 2 * k + r;
            if ((rodsToPlace & bit) == 0) continue;
            BlockPos at = base.above(PYLON_HEIGHT + r);
            if (!LineWall.free(level(), at)) return;
            if (!rods.set(at, ROD_STATE)) {
                markPylon(k);
                return;
            }
            rodsToPlace &= ~bit;
        }
    }

    /** Pylon k becomes a marked spot (the arena refused it), and the players near hear how to answer it. */
    private void markPylon(int k) {
        if (marked(k)) return;
        markedPylons |= 1 << k;
        hint("ender_marked");
    }

    /**
     * The Ender realm's state for the save ({@link #addAdditionalSaveData}): {@code Rods}, the rods the setup after the
     * reload places (bit 2k + r: those standing now and those not placed yet; a silenced pylon, armed with none standing,
     * has none, so it stays silent), and {@code Marked}, the marked spots.
     */
    private CompoundTag enderState() {
        int rods = rodsToPlace;
        BlockPos c = realmThrone;
        if (c != null) {
            for (int k = 0; k < PYLON_COUNT; k++) {
                BlockPos base = pylonBase(c, k);
                for (BlockPos rod : rods(k)) {
                    int r = rod.getY() - base.getY() - PYLON_HEIGHT;
                    if (r >= 0 && r < 2) rods |= 1 << 2 * k + r;
                }
            }
        }
        CompoundTag t = new CompoundTag();
        t.putByte("Rods", (byte) rods);
        t.putByte("Marked", (byte) markedPylons);
        return t;
    }

    /**
     * The pylons' clock (decision E7, from the realm's setup): pylon k fires {@link #BEAM_FIRST} + k x 80 ticks in, then
     * every {@link #BEAM_EVERY}, unless it is silenced ({@link #fires}: a marked spot, a pylon not armed yet as its
     * stand-in, a pylon with a rod left), at {@link #beamTarget}. A spot that fires in place of a pylon shows its column
     * of light meanwhile ({@link #showsColumn}).
     */
    private void enderTick(@Nullable LivingEntity target) {
        long t = realmTicks();
        for (int k = 0; k < PYLON_COUNT; k++) {
            Vec3 from = pylonAt[k];
            if (from == null) continue;
            long since = t - BEAM_FIRST - (long) k * (BEAM_EVERY / 2);
            if (t % MARK_EVERY == 0 && showsColumn(k, since)) markColumn(from);
            if (since < 0 || since % BEAM_EVERY != 0 || !fires(k)) continue;
            LivingEntity at = beamTarget(from, target);
            if (at != null) beam(from, flat(from, at.position()));
        }
    }

    /**
     * Whether pylon k's column of light shows now, {@code since} ticks after its first beat on its clock (negative before
     * it): only where a spot really fires in place of a pylon, since the column is a signal. A marked spot's always. A
     * pylon kept down's (not armed, no rod: {@link #standIn}) from {@link #MARK_EVERY} before its first beat on, so it
     * shows before the first beam it fires from its spot; never an ordinary pylon's while it rises in the realm's first
     * ticks, to be armed long before its first beat.
     */
    private boolean showsColumn(int k, long since) {
        return marked(k) || standIn(k) && since >= -MARK_EVERY;
    }

    /**
     * Whom a beam from {@code from} aims at: his target, if it is an enemy within {@link #BEAM_LENGTH} of the pylon
     * (measured flat), else the enemy player nearest the pylon within that reach; null for none.
     */
    private @Nullable LivingEntity beamTarget(Vec3 from, @Nullable LivingEntity target) {
        if (target != null && isEnemy(target) && Math.hypot(target.getX() - from.x, target.getZ() - from.z) <= BEAM_LENGTH) return target;
        LivingEntity best = null;
        double nearest = BEAM_LENGTH;
        for (Player p : level().getEntitiesOfClass(Player.class, new AABB(from, from).inflate(BEAM_LENGTH, 16, BEAM_LENGTH), this::isEnemy)) {
            double d = Math.hypot(p.getX() - from.x, p.getZ() - from.z);
            if (d <= nearest) {
                nearest = d;
                best = p;
            }
        }
        return best;
    }

    /**
     * A stand-in's column of light over {@code foot} (a marked spot's, or a pylon's kept down: {@link #standIn}), so the
     * players see where its beam comes from: seen across the throne.
     */
    private void markColumn(Vec3 foot) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (ServerPlayer sp : sl.players()) {
            if (sp.distanceToSqr(foot) <= MARK_SEEN * MARK_SEEN) {
                sl.sendParticles(sp, ParticleTypes.END_ROD, true, foot.x, foot.y + 2.5, foot.z, 8, 0.12, 1.2, 0.12, 0);
            }
        }
    }

    /**
     * A pylon's beam from {@code from} (floor level at the pylon's centre, or a marked spot's) along the flat unit
     * {@code dir}: a warning line for 30 ticks, then 20 to each enemy on the line whom a chest-high ray from just outside
     * the pylon reaches (a pillar, or any block, between them blocks it: {@link #clearShot}), and an afterglow on the line,
     * 8 a pulse on the one clock for those the ray reaches, for 40 ticks (tier IV 60), twice (three times:
     * {@link #pulsedFor}). Both are hazards from the pylon, not blows of his ({@link CelestialBoss#strikeHazard}): a shield
     * raised toward him does not stop a beam from a pylon behind its holder, and nobody is knocked away from him. An arena
     * zone, owned by no attack; a teardown meanwhile (the realm's epoch) cancels the beam, takes its warning away and ends
     * its afterglow. Public for tests.
     */
    public void beam(Vec3 from, Vec3 dir) {
        Telegraph line = Telegraph.line(from, from.add(dir.scale(BEAM_LENGTH)), BEAM_HALF_WIDTH);
        WarningZone warning = arenaZone(line, Realm.ENDER.colour(), BEAM_WARNING);
        realmZones.removeIf(WarningZone::isRemoved); // run out: the list keeps only the standing ones
        if (warning != null) realmZones.add(warning);
        int epoch = realmEpoch;
        laterUnlessDead(BEAM_WARNING, () -> {
            if (epoch != realmEpoch) return;
            Vec3 eye = from.add(dir).add(0, BEAM_HEIGHT, 0);
            for (LivingEntity e : enemiesIn(line)) if (clearShot(eye, e)) strikeHazard(e, AscendantDamage.BEAM);
            realmHazards.removeIf(Hazard::gone); // burnt out: the list keeps only the standing ones
            realmHazards.add(Hazard.start(this, line, pulsedFor(afterglowTicks()), AscendantDamage.DOT_GATE, Realm.ENDER.colour(), v -> {
                if (epoch == realmEpoch && clearShot(eye, v)) dot.strike(this, v, AscendantDamage.AFTERGLOW);
            }));
            // The ray as it is seen: one beam up to the first block in its way, a pillar's shadow left dark.
            BlockHitResult stop = level().clip(new ClipContext(eye, eye.add(dir.scale(BEAM_LENGTH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            double reach = stop.getType() == HitResult.Type.MISS ? BEAM_LENGTH : stop.getLocation().distanceTo(eye);
            if (reach > 0.5) fx(Fx2.beam(eye, eye.add(dir.scale(reach)), BEAM_GLOW, BEAM_FX_TICKS).color(Realm.ENDER.colour()));
            playSound(SoundEvents.BEACON_DEACTIVATE, 2f, 1.6f);
        });
    }

    /** Whether a chest-high ray from {@code eye} reaches {@code e} (chest high too) without a block between. */
    private boolean clearShot(Vec3 eye, LivingEntity e) {
        Vec3 to = e.position().add(0, BEAM_HEIGHT, 0);
        return level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void registerEnder() {
        // He marks three points with warning lines, then blinks through all three, cutting along the lines.
        attacks.add(BossAttack.of("blink_chain").phases(1, 1).range(0, 24).cooldown(140).weight(10)
                .windup(BLINK_WINDUP).active(BLINK_ACTIVE).recovery(BLINK_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    planBlinks(t);
                    for (int k = 0; k < 3; k++) {
                        blinkWarnings[k] = blinkCuts[k] == null ? null
                                : telegraph(blinkCuts[k].zone(), Realm.ENDER.colour(), untilHit(i, BLINK_WINDUP + k * BLINK_EVERY));
                    }
                })
                .onImpact((b, t, i) -> blinkTo(0))
                .onTick((b, t, i) -> {
                    int k = i - BLINK_WINDUP;
                    if (k > 0 && k % BLINK_EVERY == 0 && k / BLINK_EVERY < 3) blinkTo(k / BLINK_EVERY);
                    else if (k < 0) holdFacing(position().add(aim));
                }));

        // He throws a spear of ender energy into the floor; three warning rings pulse round it.
        attacks.add(BossAttack.of("imperial_lance").phases(1, 1).range(0, 24).cooldown(120).weight(10)
                .windup(LANCE_WINDUP).active(LANCE_ACTIVE).recovery(LANCE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    lance = new Lance(floor(t.position()));
                    for (int k = 0; k < 3; k++) telegraph(lance.ring(k), Realm.ENDER.colour(), untilHit(i, LANCE_WINDUP + k * LANCE_EVERY));
                })
                .onImpact((b, t, i) -> lancePulse(0))
                .onTick((b, t, i) -> {
                    int k = i - LANCE_WINDUP;
                    if (k >= 0 && k % 4 == 0) for (int y = 0; y < 3; y++) particles(ParticleTypes.END_ROD, lance.at().add(0, y, 0), 1, 0);
                    if (k > 0 && k % LANCE_EVERY == 0 && k / LANCE_EVERY < 3) lancePulse(k / LANCE_EVERY);
                }));
    }

    /**
     * Blink Chain's points and cuts: the first point on the ground under his target, the next two {@link #BLINK_STEP} on
     * each, turned 60 degrees to one side and then back (a zigzag through the target). Each where his body rests
     * ({@link #restAt}: its ground looked for from the point before, the first from the target's feet, as Verdict's
     * landing is), at most Verdict's leap height ({@link #VERDICT_HEIGHT}) off the point before (he himself for the first),
     * inside the leash. Where his body does not fit at the first point (a target hugging a pillar's face), the point is
     * pulled back half a block at a time towards him, as Verdict's landing is ({@link #restToward}). A later point where
     * his body does not fit (a pillar, the rim, a hole, a wall), or a first one with no spot at all, is no blink: he stays
     * at the point before, and that cut is neither drawn nor made. The cuts run from where he stands to the first point,
     * then on from point to point, as lines {@link #BLINK_HALF_WIDTH} to each side.
     */
    private void planBlinks(LivingEntity t) {
        aim = flat(position(), t.position());
        Vec3[] raw = new Vec3[3];
        raw[0] = t.position();
        raw[1] = raw[0].add(aim.yRot((float) Math.toRadians(60)).scale(BLINK_STEP));
        raw[2] = raw[1].add(aim.yRot((float) Math.toRadians(-60)).scale(BLINK_STEP));
        blinkStopped = false;
        Vec3 prev = position(), cutFrom = floor(position());
        for (int k = 0; k < 3; k++) {
            Vec3 at;
            if (k == 0) {
                at = restToward(t, Double.MAX_VALUE);
            } else {
                Vec3 p = raw[k];
                double h = inLeash(p) ? restAt(p, prev.y, VERDICT_DEPTH) : Double.NaN;
                at = Double.isNaN(h) || Math.abs(h - prev.y) > VERDICT_HEIGHT ? null : new Vec3(p.x, h, p.z);
            }
            if (at == null) {
                blink[k] = prev;
                blinkCuts[k] = null;
                continue;
            }
            blink[k] = at;
            blinkCuts[k] = Line.between(cutFrom, at, BLINK_HALF_WIDTH);
            prev = at;
            cutFrom = at;
        }
    }

    /**
     * The k-th blink (announced: CelestialBoss.teleportTo) and its cut, each player once a cut. The point is checked again
     * as he takes it, as Verdict's landing is ({@link #restAt}: a hole opened, a block put there since the warning): one
     * that no longer fits ends the chain where he stands, with no cut, this one or any after it (the warning is the
     * contract: no hit beyond where he got), and takes the warnings of the cuts that will not come away.
     */
    private void blinkTo(int k) {
        Line cut = blinkCuts[k];
        if (blinkStopped || cut == null) return;
        Vec3 to = blink[k];
        double h = inLeash(to) ? restAt(to, to.y, VERDICT_DEPTH) : Double.NaN;
        if (Double.isNaN(h) || Math.abs(h - getY()) > VERDICT_HEIGHT) {
            blinkStopped = true;
            for (int j = k; j < 3; j++) {
                if (blinkWarnings[j] != null && !blinkWarnings[j].isRemoved()) blinkWarnings[j].discard();
            }
            dust(position().add(0, 1.2, 0), Realm.ENDER.colour(), 12, 0.6); // the chain breaks off: dust, no cut
            return;
        }
        particles(ParticleTypes.PORTAL, position().add(0, 1.5, 0), 20, 0.5);
        teleportTo(to.x, h, to.z);
        hitAll(cut.zone(), AscendantDamage.BLINK);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 1.5f, 0.8f);
    }

    /**
     * Ring k's pulse: each player in it once. A hazard: the rings pulse out from the spear planted in the floor, aimed at
     * no one, not from him (the spear itself strikes nobody as it lands), so they pass shields and knock nobody back.
     */
    private void lancePulse(int k) {
        hitAll(lance.ring(k), AscendantDamage.LANCE, true);
        for (int a = 0; a < 360; a += 20) {
            Vec3 d = new Vec3(0, 0, 1).yRot((float) Math.toRadians(a));
            dust(lance.at().add(d.scale(LANCE_RING * (k + 1))).add(0, 0.3, 0), Realm.ENDER.colour(), 1, 0.05);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 2f, 0.6f + 0.2f * k);
    }

    // ---- the Stars realm (Task 13) ----------------------------------------------------------

    public static final List<String> STARS_MOVES = List.of("starfall", "star_crescent");
    /** The star glass's reach from C. */
    public static final double STARS_RADIUS = 26;
    /**
     * The star glass and its stars below: black stained glass over the floor, a sea lantern in the brick layer under it.
     * Neither changes in place (no tool's change, no wax: StarsRealmTests checks it), as TrialEvents.editGuarded requires
     * of every block a boss places.
     */
    public static final BlockState STAR_GLASS = Blocks.BLACK_STAINED_GLASS.defaultBlockState(), STAR_LANTERN = Blocks.SEA_LANTERN.defaultBlockState();
    /** Decision E7: a constellation every 300 ticks, the first 60 ticks in; warned 60, 5 less each, never under 40. */
    public static final int CONSTELLATION_FIRST = 60, CONSTELLATION_EVERY = 300, CONSTELLATION_WARNING = 60, CONSTELLATION_MIN_WARNING = 40;
    /** A constellation's stars ({@link Constellation}) on the ring 6 to 22 from his home, at least 6 apart; its lines 1.5 wide; a star's own circle. */
    public static final double CONSTELLATION_INNER = 6, CONSTELLATION_REACH = 22, STAR_SPACING = 6, CONSTELLATION_HALF_WIDTH = 0.75, STAR_RADIUS = 1.0;
    /** Starfall: three waves, one every 14 ticks from the impact, a circle following each player. */
    public static final int STARFALL_WINDUP = 16, STARFALL_EVERY = 14, STARFALL_ACTIVE = 30, STARFALL_RECOVERY = 12;
    /** A wave's circle, the players it follows (within 32 of him), and the column over a circle its stars fall through. */
    public static final double STARFALL_RADIUS = 2.5, STARFALL_REACH = 32, STARFALL_HEIGHT = 24;
    /**
     * Light Crescent: from the impact it flies out along its line to the tip in CRESCENT_BACK / 2 ticks and back to him in
     * as many, home CRESCENT_BACK ticks after the impact ({@link #crescentAt}).
     */
    public static final int CRESCENT_WINDUP = 16, CRESCENT_BACK = 16, CRESCENT_ACTIVE = 18, CRESCENT_RECOVERY = 12;
    public static final double CRESCENT_LENGTH = 18, CRESCENT_HALF_WIDTH = 1.5;

    /** The n-th constellation's warning: 60, 5 less each, never under 40. */
    public static int constellationWarning(int n) {
        return Math.max(CONSTELLATION_MIN_WARNING, CONSTELLATION_WARNING - 5 * n);
    }

    /** The running Starfall's next circles (one on the ground under each player it follows) and the waves it has struck. */
    private final List<Vec3> starfallSpots = new ArrayList<>();
    private int starfallWaves;
    /** The running Light Crescent's line, as its warning was drawn: both its passes sweep it. */
    private Line crescent = new Line(Vec3.ZERO, new Vec3(0, 0, 1), CRESCENT_LENGTH, CRESCENT_HALF_WIDTH);
    /** Whom the running Light Crescent struck on its way out, and on its way back: each player once a pass. */
    private Set<UUID> crescentOut = new HashSet<>(), crescentBack = new HashSet<>();

    /**
     * How far along its line the Light Crescent flies {@code k} ticks after the impact: out to its tip
     * ({@link #CRESCENT_LENGTH}) over the first {@link #CRESCENT_BACK} / 2 ticks, back to him over the next as many; 0
     * before the impact and from its return on.
     */
    public static double crescentAt(int k) {
        int half = CRESCENT_BACK / 2;
        if (k <= 0 || k >= CRESCENT_BACK) return 0;
        return CRESCENT_LENGTH * (k <= half ? k : CRESCENT_BACK - k) / half;
    }

    /**
     * The Stars realm's arena (spec §2.2 phase 3, on a throne only): the Zenith floor's top within 26 of C turns to star
     * glass, spreading outward ring by ring ({@link #spreadOverFloor}), with a sea lantern in the brick layer under every
     * eleventh column as the stars below. Both are fixed edits ({@link #TAG_STARS}); a teardown restores them at once. The
     * sky darkens on the client from his synced phase ({@link StarsSky}). The hint comes on every preset and anywhere:
     * constellations change no blocks, so it does not wait for a throne.
     */
    private void setUpStars() {
        hint("stars_constellation");
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group g = arena().group(TAG_STARS, ArenaEditData.FOREVER);
        spreadOverFloor(c, 0, STARS_RADIUS, pos -> {
            g.set(pos, STAR_GLASS);
            int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
            // The lantern goes into the brick layer under the floor's top (the template's two layers under it are bricks).
            if (Math.floorMod(dx * 7 + dz * 13, 11) == 0 && level().getBlockState(pos.below()).is(ZenithBlocks.ZENITH_BRICKS.get())) {
                g.set(pos.below(), STAR_LANTERN);
            }
        });
    }

    /**
     * The constellations' clock (decision E7, from the realm's setup): the n-th (0 first) {@link #CONSTELLATION_FIRST} +
     * n x {@link #CONSTELLATION_EVERY} ticks in, warned {@link #constellationWarning}(n) ticks.
     */
    private void starsTick() {
        long t = realmTicks() - CONSTELLATION_FIRST;
        if (t < 0 || t % CONSTELLATION_EVERY != 0) return;
        int n = (int) (t / CONSTELLATION_EVERY);
        constellation(Constellation.draw(getRandom().nextLong(), n), constellationWarning(n));
    }

    /**
     * A constellation round his home's middle, on every preset and anywhere (it changes no blocks): its lines and stars
     * warned for {@code warning} ticks as the realm's own zones ({@link #realmZones}), then 22 once to each enemy under any
     * of them (decision E5); a player in its gaps takes nothing. The lines ignite over the platform aimed at no one: a
     * hazard ({@link CelestialBoss#strikeHazard}), so a shield raised toward him stops nothing and nobody is knocked away
     * from him. A teardown meanwhile (the realm's epoch) takes its warnings away and cancels the hit. Public for tests.
     */
    public void constellation(Constellation k, int warning) {
        Vec3 middle = Vec3.atBottomCenterOf(home());
        List<Telegraph> zones = k.zones(middle);
        realmZones.removeIf(WarningZone::isRemoved); // run out: the list keeps only the standing ones
        for (Telegraph z : zones) {
            WarningZone shown = arenaZone(z, Realm.STARS.colour(), warning);
            if (shown != null) realmZones.add(shown);
        }
        int epoch = realmEpoch;
        laterUnlessDead(warning, () -> {
            if (epoch != realmEpoch) return;
            // One pattern over all its lines and stars: a player is marked only where a strike struck, as hit() marks.
            Set<UUID> pattern = new HashSet<>();
            for (Telegraph z : zones) {
                for (LivingEntity e : enemiesIn(z)) if (!pattern.contains(e.getUUID()) && strikeHazard(e, AscendantDamage.CONSTELLATION)) pattern.add(e.getUUID());
            }
            for (Vec3 s : k.stars()) particles(ParticleTypes.FIREWORK, middle.add(s).add(0, 0.5, 0), 8, 0.3);
            playSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 2f, 1f);
        });
    }

    private void registerStars() {
        // Stars fall into warning circles, one following each player near, three waves.
        attacks.add(BossAttack.of("starfall").phases(2, 2).range(0, STARFALL_REACH).cooldown(140).weight(10).persists()
                .windup(STARFALL_WINDUP).active(STARFALL_ACTIVE).recovery(STARFALL_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    starfallWaves = 0;
                    markStarfall(true);
                })
                .onImpact((b, t, i) -> starfallWave())
                .onTick((b, t, i) -> {
                    int k = i - STARFALL_WINDUP;
                    if (k > 0 && k % STARFALL_EVERY == 0 && k / STARFALL_EVERY < 3) starfallWave();
                }));

        // A crescent of starlight flies out along its warning line and comes back along it, sweeping it both ways. His
        // slash, thrown: a blow, so a shield raised toward him blocks it.
        attacks.add(BossAttack.of("star_crescent").phases(2, 2).range(0, CRESCENT_LENGTH).cooldown(110).weight(10)
                .windup(CRESCENT_WINDUP).active(CRESCENT_ACTIVE).recovery(CRESCENT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    crescent = new Line(floor(position()), aim, CRESCENT_LENGTH, CRESCENT_HALF_WIDTH);
                    crescentOut = new HashSet<>();
                    crescentBack = new HashSet<>();
                    telegraph(crescent.zone(), Realm.STARS.colour());
                })
                .onImpact((b, t, i) -> {
                    // The whole line stays warned, filling, until the crescent is home: every hit of both passes lands
                    // while it stands.
                    telegraph(crescent.zone(), Realm.STARS.colour(), CRESCENT_BACK);
                    playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1.4f);
                })
                .onTick((b, t, i) -> {
                    int k = i - CRESCENT_WINDUP;
                    if (k < 0) {
                        holdFacing(position().add(aim));
                        return;
                    }
                    crescentPass(k);
                    dust(crescent.from().add(crescent.dir().scale(crescentAt(k))).add(0, 1.2, 0), Realm.STARS.colour(), 4, 0.4);
                    if (k == CRESCENT_BACK) playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1.0f);
                }));
    }

    /**
     * The Light Crescent {@code k} ticks after the impact, sweeping its line as the lunge sweeps his: on its way out the
     * stretch from him to where it flies now ({@link #crescentAt}), on its way back the stretch from where it flies now to
     * its tip, each player once a pass ({@link #hit}: one the victim's damage immunity swallowed is tried again while they
     * stay in the stretch swept so far). Nobody is hit before the crescent reaches them. It crosses a player 10 ticks apart
     * or more, past vanilla's 10-tick damage immunity, only up to some 6.5 blocks out. From some 7 to 13.5 blocks out both
     * hits still land: the return passes within the immunity, and {@link #hit} tries it again once the immunity ends, at
     * most 6 ticks after it passed and never later than k = 16, its home. Beyond 13.5 blocks the immunity swallows the
     * return's equal hit.
     */
    private void crescentPass(int k) {
        int half = CRESCENT_BACK / 2;
        if (k >= 1 && k <= half) {
            for (LivingEntity e : enemiesIn(crescent.zone(crescentAt(k)))) hit(e, AscendantDamage.CRESCENT, crescentOut);
        }
        if (k >= half && k <= CRESCENT_BACK) {
            for (LivingEntity e : enemiesIn(crescent.zone(crescentAt(k), CRESCENT_LENGTH))) hit(e, AscendantDamage.CRESCENT, crescentBack);
        }
    }

    /**
     * The next wave's circles, one on the ground under each enemy player near ({@link #groundUnder}): in the windup a
     * warning full at the impact, after a wave one full on the next wave, {@link #STARFALL_EVERY} ticks later. Each
     * stands, filling, until its stars fall, and goes with the attack if it is cut short.
     */
    private void markStarfall(boolean windup) {
        starfallSpots.clear();
        for (Player p : playersNear(STARFALL_REACH)) {
            if (!isEnemy(p)) continue;
            Vec3 spot = groundUnder(p);
            starfallSpots.add(spot);
            Telegraph circle = Telegraph.circle(spot, STARFALL_RADIUS);
            if (windup) telegraph(circle, Realm.STARS.colour());
            else telegraph(circle, Realm.STARS.colour(), STARFALL_EVERY);
        }
    }

    /**
     * One wave: the stars fall through the column over each marked circle ({@link #enemiesInColumn}, as every boss's
     * falling stars do), each player struck once a wave; then the next wave is marked where the players stand now. What
     * falls from the sky is a hazard: it passes shields and knocks nobody away from him.
     */
    private void starfallWave() {
        Set<UUID> pattern = new HashSet<>();
        for (Vec3 spot : starfallSpots) {
            for (LivingEntity e : enemiesInColumn(Telegraph.circle(spot, STARFALL_RADIUS), STARFALL_HEIGHT)) hit(e, AscendantDamage.STARFALL, pattern, true);
            particles(ParticleTypes.END_ROD, spot.add(0, 3, 0), 10, 0.4);
        }
        playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 2f, 0.8f);
        if (++starfallWaves < 3) markStarfall(false);
    }

    // ---- the Void realm (spec §2.2 phase 4; decisions E5, E7) -------------------------------

    public static final List<String> VOID_MOVES = List.of("void_grasp", "void_rift");
    /** The outer ring that cracks: from 22 to 30 blocks of C. */
    public static final double CRACKS_INNER = 22, CRACKS_OUTER = 30;
    /**
     * The cracked ring: cracked deepslate tiles, dark against the cream floor. It never changes in place (no tool's change,
     * no wax: VoidRealmTests checks it), as TrialEvents.editGuarded requires of every block a boss places.
     */
    public static final BlockState CRACKS = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
    /** Decision E7: a pattern every 120 ticks, the first 40 ticks in; four holes, warned 40, open 120 (tier IV 180). */
    public static final int HOLES_FIRST = 40, HOLES_EVERY = 120, HOLE_WARNING = 40, HOLE_OPEN = 120, HOLES_PER_PATTERN = 4;
    /** A hole resumed after a reload opens again only for at least this many ticks ({@link #resumeHoles}). */
    public static final int RESUMED_MIN_OPEN = 20;
    /** A hole 3 x 3; its burning edge 5 x 5; a pattern's hole centres in the ring 23 to 27. */
    public static final double HOLE_HALF = 1.5, HOLE_EDGE_HALF = 2.5, HOLE_RING_INNER = 23, HOLE_RING_OUTER = 27;
    /**
     * No hole takes a floor column whose middle lies within LANDING_KEEP (flat) of a pending Verdict's landing
     * ({@link #pendingLanding}), nor within HOME_KEEP of his home, where a fall of his ends ({@link #voidFallGuard}).
     */
    public static final double LANDING_KEEP = 2, HOME_KEEP = 1.5;
    /** Shadow Trail: 40 ticks after its hit, in a dark violet. */
    public static final int SHADOW_DELAY = 40, SHADOW_COLOUR = 0x2B1C44;
    /** Void Grasp: 2 s of pull from the impact, then the ring slash. */
    public static final int GRASP_WINDUP = 12, GRASP_PULL = 40, GRASP_ACTIVE = 42, GRASP_RECOVERY = 14;
    public static final double GRASP_RADIUS = 7, GRASP_REACH = 16, GRASP_LAND_PULL = 0.09;
    /**
     * Rift of the Void: its line, and the holes it opens along it on a throne from 2 blocks out (never under him) to a
     * block short of its end, all under its warning ({@link #riftHoles}).
     */
    public static final int RIFT_WINDUP = 20, RIFT_ACTIVE = 4, RIFT_RECOVERY = 16, RIFT_FIRST_HOLE = 2;
    public static final double RIFT_LENGTH = 16, RIFT_HALF_WIDTH = 1.0;

    /**
     * A void hole of a pattern in flight, warned or open: its middle column (floor level: the air block over the floor's
     * top; its 3 x 3 columns round it) and the game times it opens and closes at. Saved with the realm ({@link #voidState}).
     */
    private record VoidHole(BlockPos centre, long opensAt, long closesAt) {}

    /** What a floor column did as a hole opened ({@link #openColumn}). */
    private enum Column {
        /** Its floor taken, through the three layers. */
        OPENED,
        /** The arena refused it, or he is off a throne: a void zone's column ({@link #voidBurst}). */
        REFUSED,
        /** Spared ({@link #keepsFloor}), or no floor of the throne to take there (open already, beyond the disc). */
        KEPT
    }

    /** The standing Void realm's pattern holes in flight (warned or open), pruned as they close. */
    private final List<VoidHole> voidHoles = new ArrayList<>();
    /** The running Verdict's landing from its start to its impact, or null: none pending. */
    private @Nullable Vec3 pendingLanding;
    /** The running Void Grasp's centre, the ground under him at its start, as its warnings were drawn. */
    private Vec3 grasp = Vec3.ZERO;
    /** The running Rift of the Void's line, as its warning was drawn. */
    private Line rift = new Line(Vec3.ZERO, new Vec3(0, 0, 1), RIFT_LENGTH, RIFT_HALF_WIDTH);

    /** The open holes' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int holeOpenTicks() {
        return hazardTicks(HOLE_OPEN);
    }

    /**
     * The Verdict's landing while it is pending (its warning drawn round it, its impact to come), or null. No hole of his
     * takes the floor within {@link #LANDING_KEEP} of it ({@link #keepsFloor}): the warning is the Verdict's contract, and a
     * hole of his own would make it fizzle.
     */
    public @Nullable Vec3 pendingLanding() {
        return pendingLanding;
    }

    /**
     * The Void realm's arena (spec §2.2 phase 4). On a throne whose arena lets him the outer ring, 22 to 30 from C, cracks,
     * spreading out from its inner edge ({@link #spreadOverFloor}), a fixed edit ({@link #TAG_CRACKS}), and his hole
     * patterns open there ({@link #voidTick}). Where the arena refuses every change, or away from a throne, nothing cracks
     * and every hole is a void zone instead ({@link #openHole}), and the hint says so. After a reload {@code saved} (the
     * realm's saved state, {@link #voidState}) brings back the holes in flight ({@link #resumeHoles}).
     */
    private void setUpVoid(@Nullable CompoundTag saved) {
        voidHoles.clear();
        BlockPos c = throne();
        boolean opens = c != null && arena().allowed();
        if (opens) {
            ArenaEdits.Group g = arena().group(TAG_CRACKS, ArenaEditData.FOREVER);
            spreadOverFloor(c, CRACKS_INNER, CRACKS_OUTER, pos -> g.set(pos, CRACKS));
        }
        hint(opens ? "void_holes" : "void_marked");
        if (saved != null) resumeHoles(saved);
    }

    /**
     * The hole patterns' clock (decision E7, from the realm's setup): {@link #HOLES_FIRST} ticks in, then every
     * {@link #HOLES_EVERY}, four holes in the ring 23 to 27 round the throne's C (away from a throne round his home), one
     * in each quarter of the ring, at random.
     */
    private void voidTick() {
        long t = realmTicks() - HOLES_FIRST;
        if (t < 0 || t % HOLES_EVERY != 0) return;
        BlockPos c = throne() != null ? throne() : home();
        List<BlockPos> centres = new ArrayList<>();
        double base = getRandom().nextDouble() * 90;
        for (int k = 0; k < HOLES_PER_PATTERN; k++) {
            double a = Math.toRadians(base + 90 * k + getRandom().nextDouble() * 40 - 20);
            double r = HOLE_RING_INNER + getRandom().nextDouble() * (HOLE_RING_OUTER - HOLE_RING_INNER);
            centres.add(c.offset((int) Math.round(Math.sin(a) * r), 0, (int) Math.round(Math.cos(a) * r)));
        }
        openHoles(centres);
    }

    /**
     * A hole pattern at {@code centres} (each floor level, the air block over the floor's top): each hole warned 40 ticks,
     * then opened for {@link #holeOpenTicks} ({@link #warnHole}). Public for tests.
     */
    public void openHoles(List<BlockPos> centres) {
        for (BlockPos centre : centres) warnHole(centre, HOLE_WARNING, holeOpenTicks());
    }

    /**
     * Hole {@code centre} warned: its 3 x 3 square filling for {@code warning} ticks in the Void's colour, the realm's own
     * zone ({@link #realmZones}), so a teardown takes it away and the hole never opens (the realm's epoch). Then it opens
     * for {@code open} ticks ({@link #openHole}). It is among the holes in flight until it closes.
     */
    private void warnHole(BlockPos centre, int warning, int open) {
        Vec3 middle = holeMiddle(centre);
        realmZones.removeIf(WarningZone::isRemoved); // run out: the list keeps only the standing ones
        WarningZone shown = arenaZone(holeSquare(middle, HOLE_HALF), Realm.VOID.colour(), warning);
        if (shown != null) realmZones.add(shown);
        long now = level().getGameTime();
        VoidHole hole = new VoidHole(centre, now + warning, now + warning + open);
        voidHoles.removeIf(v -> v.closesAt() <= now); // closed: the list keeps only those in flight
        voidHoles.add(hole);
        int epoch = realmEpoch;
        laterUnlessDead(warning, () -> {
            if (epoch == realmEpoch) openHole(hole, middle, open);
        });
    }

    private static Telegraph holeSquare(Vec3 middle, double half) {
        return Telegraph.square(middle, new Vec3(0, 0, 1), half);
    }

    /**
     * Where a hole lies: on a throne the floor's top round its centre; away from one the ground there, looked for from his
     * feet down ({@link ZoneGround#groundUnder}: a ledge a block or two over his feet is never taken), or his feet's
     * height where there is none.
     */
    private Vec3 holeMiddle(BlockPos centre) {
        Vec3 m = Vec3.atBottomCenterOf(centre);
        if (throne() != null) return m;
        double y = ZoneGround.groundUnder(level(), m.x, m.z, getY(), 16);
        return new Vec3(m.x, Double.isNaN(y) ? getY() : y, m.z);
    }

    /**
     * Hole {@code hole} opens for {@code open} ticks: each of its 3 x 3 columns through the floor's three layers
     * ({@link #openColumn}), as arena edits that expire by themselves (decision E7). Round a hole that opened, its 5 x 5
     * edge burns 6 a pulse on the one clock while it is open, a hazard ({@link DotGate}), {@link #pulsedFor} so that it
     * pulses once a second. A column the arena refuses, and every column away from a throne (where no block changes), is
     * a void zone's instead ({@link #voidBurst}): the warning stood as a hole's does, and the players on it pay what the
     * fall would cost. A hole of which nothing opened has no edge and leaves the holes in flight.
     */
    private void openHole(VoidHole hole, Vec3 middle, int open) {
        BlockPos c = throne();
        long until = level().getGameTime() + open;
        Set<Long> refused = new HashSet<>();
        boolean opened = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos column = hole.centre().offset(dx, 0, dz);
                Column did = c == null ? Column.REFUSED : openColumn(column, until);
                if (did == Column.OPENED) opened = true;
                else if (did == Column.REFUSED) refused.add(flatKey(column.getX(), column.getZ()));
            }
        }
        if (!refused.isEmpty()) voidBurst(middle, refused);
        if (!opened) {
            voidHoles.remove(hole);
            return;
        }
        int epoch = realmEpoch;
        realmHazards.removeIf(Hazard::gone); // burnt out: the list keeps only the standing ones
        Telegraph edge = holeSquare(middle, HOLE_EDGE_HALF);
        realmHazards.add(Hazard.start(this, edge, pulsedFor(open), AscendantDamage.DOT_GATE, Realm.VOID.colour(), v -> {
            if (epoch == realmEpoch) dot.strike(this, v, AscendantDamage.HOLE_EDGE);
        }));
        particles(ParticleTypes.REVERSE_PORTAL, middle, 30, 1.2);
    }

    /**
     * A floor column at {@code column} (floor level) opened until game time {@code until}: its top (the cracked ring, the
     * floor's stone) and the two brick layers under it set to air, {@link #TAG_HOLES} edits that expire by themselves.
     * KEPT where {@link #keepsFloor} spares it or its top is no floor to take ({@link #holeable}); REFUSED where the arena
     * refuses its top (arena changes off, no mob griefing there, a claim).
     */
    private Column openColumn(BlockPos column, long until) {
        BlockPos top = column.below();
        if (keepsFloor(column) || !holeable(level().getBlockState(top))) return Column.KEPT;
        if (!arena().set(top, Blocks.AIR.defaultBlockState(), TAG_HOLES, until)) return Column.REFUSED;
        for (int y = 2; y <= ZenithArena.FLOOR_THICK; y++) {
            BlockPos pos = column.below(y);
            if (holeable(level().getBlockState(pos))) arena().set(pos, Blocks.AIR.defaultBlockState(), TAG_HOLES, until);
        }
        return Column.OPENED;
    }

    /**
     * Whether a hole spares the floor column at {@code column} (floor level): something stands on the floor there (the
     * dais, the Return Beacon, a gate's pillar, a block a player put down), so no hole leaves it hanging over the void; a
     * Verdict is pending and its landing lies within {@link #LANDING_KEEP} (flat) of the column's middle; or his home lies
     * within {@link #HOME_KEEP}, where a fall of his ends ({@link #voidFallGuard}).
     */
    private boolean keepsFloor(BlockPos column) {
        if (!level().getBlockState(column).isAir()) return true;
        double x = column.getX() + 0.5, z = column.getZ() + 0.5;
        if (pendingLanding != null && Math.hypot(x - pendingLanding.x, z - pendingLanding.z) <= LANDING_KEEP) return true;
        Vec3 h = Vec3.atBottomCenterOf(home());
        return Math.hypot(x - h.x, z - h.z) <= HOME_KEEP;
    }

    /**
     * A block a hole takes: the Zenith floor's stone and seam stone, the cracked ring over them, and the bricks of its two
     * lower layers (and of the arrival pad's top). Holes reach only the floor's three layers under C.y.
     */
    static boolean holeable(BlockState s) {
        return zenithFloor(s) || s.is(CRACKS.getBlock()) || s.is(ZenithBlocks.ZENITH_BRICKS.get());
    }

    /**
     * A void zone at the moment its hole would open (the arena refused it, or he is off a throne): each player standing on
     * one of its refused {@code columns} (by the column under their feet) pays what the fall through it would cost, the
     * fall rescue's {@code zenith_fall} ({@link FallRescue#pay}: a fifth of their max health, never their last point). No
     * boss damage: outside R1 to R3 and BossTuning, as the rescue is (decision G).
     */
    private void voidBurst(Vec3 middle, Set<Long> columns) {
        for (LivingEntity e : enemiesIn(holeSquare(middle, HOLE_HALF))) {
            if (e instanceof Player p && columns.contains(flatKey(Mth.floor(p.getX()), Mth.floor(p.getZ())))) FallRescue.pay(p);
        }
        particles(ParticleTypes.REVERSE_PORTAL, middle.add(0, 0.3, 0), 30, 1.2);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 1f, 0.5f);
    }

    private static long flatKey(int x, int z) {
        return BlockPos.asLong(x, 0, z);
    }

    /**
     * The Void realm's state for the save ({@link #addAdditionalSaveData}): {@code Holes}, its pattern holes in flight,
     * each its centre ({@code X}, {@code Y}, {@code Z}) and the ticks from the save until it opens ({@code Opens}, 0 or less
     * once open) and closes ({@code Closes}).
     */
    private CompoundTag voidState() {
        long now = level().getGameTime();
        ListTag holes = new ListTag();
        for (VoidHole v : voidHoles) {
            if (v.closesAt() <= now) continue;
            CompoundTag t = new CompoundTag();
            t.putInt("X", v.centre().getX());
            t.putInt("Y", v.centre().getY());
            t.putInt("Z", v.centre().getZ());
            t.putLong("Opens", v.opensAt() - now);
            t.putLong("Closes", v.closesAt() - now);
            holes.add(t);
        }
        CompoundTag t = new CompoundTag();
        t.put("Holes", holes);
        return t;
    }

    /**
     * The holes in flight at the save, after a reload. The reload's setup took their floor back ({@link #setUpRealm}), so
     * each is warned again, never for less than the cracks take to rise ({@link #REALM_SPREAD_TICKS}): a hole warned at the
     * save for what was left of its warning, one open at the save for those 12 ticks. Then it opens until it would have
     * closed. One left with less than {@link #RESUMED_MIN_OPEN} ticks of that is not opened again, since it would only
     * flicker open for a tick or two: its floor stays as the setup restored it. No hole opens without its warning
     * standing over it.
     */
    private void resumeHoles(CompoundTag saved) {
        for (Tag e : saved.getList("Holes", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            int warning = (int) Math.max(REALM_SPREAD_TICKS, t.getLong("Opens"));
            long open = t.getLong("Closes") - warning;
            if (open >= RESUMED_MIN_OPEN) warnHole(new BlockPos(t.getInt("X"), t.getInt("Y"), t.getInt("Z")), warning, (int) open);
        }
    }

    /**
     * How far under the floor's top of a throne his feet may be before he counts as fallen into a hole
     * ({@link #voidFallGuard}): on a throne there is no ground under its top but a hole's.
     */
    static final double FALL_GUARD_DEPTH = 0.5;

    /**
     * He fell into a hole on the throne {@code c} (his feet more than {@link #FALL_GUARD_DEPTH} under its floor's top), or
     * his body is in blocks (a hole's columns closed on him as he fell through their top layers; the restore lifts every
     * creature out of a closing hole but the boss whose edits they are): he is put back on his home, C, whose floor no hole
     * takes ({@link #HOME_KEEP}). Nothing off a throne. Every AI tick while the Void realm stands, and once as it is torn
     * down, after its floor is restored ({@link #tearDownRealm}), so no teardown leaves him in his own floor.
     */
    private void voidFallGuard(@Nullable BlockPos c) {
        if (c == null) return;
        if (getY() >= c.getY() - FALL_GUARD_DEPTH && level().noBlockCollision(this, getBoundingBox().deflate(1e-3))) return;
        teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
        setDeltaMovement(Vec3.ZERO);
        fallDistance = 0;
    }

    /**
     * Shadow Trail (spec §2.2 phase 4): in the Void realm a hit pattern strikes again 40 ticks later in the same place and
     * facing, with that hit's damage and its class, a blow as a blow and a hazard as a hazard ({@link #hit}), each player
     * once, whether the pattern struck them or not: it counts as part of its attack (decision E5), and phase 4's numbers
     * keep the attack and its shadow within R2. {@code zone} is the pattern's own record as it struck (a cone, a line, a
     * ring), never the running attack's aim, which the next attack overwrites. Shown dark meanwhile: a filling warning
     * that stands until it strikes, the realm's own zone, so a teardown takes it away and cancels the hit.
     */
    void leaveShadow(Telegraph zone, float damage, boolean hazard) {
        if (phase() != 3) return;
        realmZones.removeIf(WarningZone::isRemoved); // run out: the list keeps only the standing ones
        WarningZone shown = arenaZone(zone, SHADOW_COLOUR, SHADOW_DELAY);
        if (shown != null) realmZones.add(shown);
        int epoch = realmEpoch;
        laterUnlessDead(SHADOW_DELAY, () -> {
            if (epoch != realmEpoch) return;
            Set<UUID> pattern = new HashSet<>();
            for (LivingEntity e : enemiesIn(zone)) hit(e, damage, pattern, hazard);
            particles(ParticleTypes.SQUID_INK, zone.origin().add(0, 0.6, 0), 20, 1.0);
        });
    }

    private void registerVoid() {
        // He pulls every player near towards him for 2 seconds, then slashes round him: the pull deals nothing, the slash
        // is his blade's, a blow.
        attacks.add(BossAttack.of("void_grasp").phases(3, 3).range(0, GRASP_REACH).cooldown(160).weight(10)
                .windup(GRASP_WINDUP).active(GRASP_ACTIVE).recovery(GRASP_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    grasp = floor(position());
                    telegraph(Telegraph.ring(grasp, GRASP_REACH - 0.4, GRASP_REACH), Realm.VOID.colour());
                    hint("void_grasp");
                })
                // The slash's circle stands, filling, over the 2 s of the pull until the slash.
                .onImpact((b, t, i) -> telegraph(graspCircle(), Realm.VOID.colour(), GRASP_PULL))
                .onTick((b, t, i) -> {
                    int k = i - GRASP_WINDUP;
                    if (k >= 0 && k < GRASP_PULL) pull();
                    else if (k == GRASP_PULL) graspSlash();
                }));

        // A line of the void runs across the floor from him outward, shown by a warning line: the ground caves in along it,
        // a hazard (the floor's, aimed at no one), and on a throne its floor opens as a line of holes.
        attacks.add(BossAttack.of("void_rift").phases(3, 3).range(0, RIFT_LENGTH).cooldown(120).weight(10)
                .windup(RIFT_WINDUP).active(RIFT_ACTIVE).recovery(RIFT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    rift = new Line(floor(position()), aim, RIFT_LENGTH, RIFT_HALF_WIDTH);
                    telegraph(rift.zone(), Realm.VOID.colour());
                })
                .onTick((b, t, i) -> {
                    if (i < RIFT_WINDUP) holdFacing(position().add(aim));
                })
                .onImpact((b, t, i) -> {
                    Telegraph line = rift.zone();
                    hitAll(line, AscendantDamage.RIFT, true);
                    leaveShadow(line, AscendantDamage.RIFT, true);
                    riftHoles(rift);
                    playSound(SoundEvents.END_PORTAL_SPAWN, 1.5f, 1.4f);
                }));
    }

    private Telegraph graspCircle() {
        return Telegraph.circle(grasp, GRASP_RADIUS);
    }

    /**
     * One tick of the grasp's pull on every creature within 16 (not an armour stand) not at his feet already, towards
     * him: a sprinter gets away, a walker is drawn in ({@link SafePush#sprintablePull}), and none is pulled off solid
     * ground ({@link SafePush#of}). It deals nothing.
     */
    private void pull() {
        for (LivingEntity e : enemiesIn(grasp, GRASP_REACH)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue;
            Vec3 to = new Vec3(grasp.x - e.getX(), 0, grasp.z - e.getZ());
            if (to.lengthSqr() < 1.5 * 1.5) continue;
            Vec3 v = SafePush.of(e, to.normalize().scale(SafePush.sprintablePull(e, GRASP_LAND_PULL)));
            e.push(v.x, 0, v.z);
            e.hurtMarked = true;
        }
    }

    /** The ring slash round the grasp's centre (26 once, a blow), and its shadow. */
    private void graspSlash() {
        Telegraph circle = graspCircle();
        hitAll(circle, AscendantDamage.GRASP);
        leaveShadow(circle, AscendantDamage.GRASP, false);
        for (int a = 0; a < 360; a += 15) {
            dust(grasp.add(new Vec3(0, 0, 1).yRot((float) Math.toRadians(a)).scale(GRASP_RADIUS)).add(0, 1, 0), Realm.VOID.colour(), 2, 0.1);
        }
        playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 2f, 0.6f);
    }

    /**
     * The rift's holes on a throne: the floor column under each whole block of its line from {@link #RIFT_FIRST_HOLE} out,
     * the last a block short of its end (2 to 15 of its 16), opened through the three layers for as long as a pattern's
     * holes ({@link #openColumn}, so never where something stands on the floor, by a pending landing or by his home). None
     * opens beyond the warning: the column under the line's end point would reach up to a block past its drawn end, where
     * a player outside every warning would drop. A player whose box lies over the opened columns always stands in the
     * line: within a block of a point 2 to 15 out on it. The ground caving in is the rift's own hit: a column the arena
     * refuses stays whole, with no void zone of its own. Not saved: a reload takes them back, as it ends an attack in
     * flight.
     */
    private void riftHoles(Line line) {
        BlockPos c = throne();
        if (c == null) return;
        long until = level().getGameTime() + holeOpenTicks();
        for (int s = RIFT_FIRST_HOLE; s < line.length(); s++) {
            Vec3 at = line.from().add(line.dir().scale(s));
            BlockPos column = BlockPos.containing(at.x, c.getY(), at.z);
            if (openColumn(column, until) == Column.OPENED) particles(ParticleTypes.REVERSE_PORTAL, Vec3.atBottomCenterOf(column), 4, 0.3);
        }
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

    /**
     * His run link, and the standing realm so that a reload keeps its rhythm: {@code Realm} holds its {@code Phase}, its
     * clock ({@code Ticks}, {@link #realmTicks}: the blade's element, the pylons' and the constellations' beats all count
     * from it) and a compound of its own for each realm with more to keep ({@code Ender}: {@link #enderState}; {@code Void}:
     * {@link #voidState}). A knight saved again before his realm is set up after a reload keeps what still waits.
     */
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (runId != null) tag.putUUID("RunId", runId);
        if (realmUp >= 0) {
            CompoundTag realm = new CompoundTag();
            realm.putInt("Phase", realmUp);
            realm.putLong("Ticks", realmTicks());
            if (realmUp == 1) realm.put("Ender", enderState());
            if (realmUp == 3) realm.put("Void", voidState());
            tag.put("Realm", realm);
        } else if (pendingRealm != null) {
            tag.put("Realm", pendingRealm.copy());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        runId = tag.hasUUID("RunId") ? tag.getUUID("RunId") : null;
        pendingRealm = tag.contains("Realm", Tag.TAG_COMPOUND) ? tag.getCompound("Realm").copy() : null;
    }
}
