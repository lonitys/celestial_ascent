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
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
    /** Ascendant Lunge: up to 12 blocks along its warning line, short of the leash and of a drop. */
    public static final int LUNGE_WINDUP = 16, LUNGE_ACTIVE = 6, LUNGE_RECOVERY = 14;
    public static final double LUNGE_LENGTH = 12, LUNGE_HALF_WIDTH = 1.0;
    /** Verdict: a leap of at most 8 blocks onto his target, the slam's circle (3) and the ring wave's outer edge (9). */
    public static final int VERDICT_WINDUP = 22, VERDICT_ACTIVE = 4, VERDICT_RECOVERY = 18;
    public static final double VERDICT_LEAP = 8, SLAM_RADIUS = 3, RING_RADIUS = 9;
    /** Riposte: the window (decision E6: 30 ticks) and the counter's reach. */
    public static final int RIPOSTE_WINDUP = 8, RIPOSTE_WINDOW = 30, RIPOSTE_RECOVERY = 12;
    public static final double COUNTER_REACH = 16;
    /** How far from home his own moves may take him: the leash ({@link CelestialBoss#HOME_LEASH}, 48) less LANE-GUIDE §8's 4. */
    static final double LEASH_SAFE = HOME_LEASH - 4;

    /** One attack run: who any of its hits landed on, and whether its storm jump (Task 11) was spent. */
    public static final class Strikes {
        final Set<UUID> struck = new HashSet<>();
        boolean jumped;
    }

    private final DotGate dot = new DotGate(AscendantDamage.DOT_GATE);
    private Strikes strikes = new Strikes();
    /** The running attack's flat direction, start and end (a lunge's line, a verdict's landing). */
    private Vec3 aim = new Vec3(0, 0, 1), aimFrom = Vec3.ZERO, aimTo = Vec3.ZERO;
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
     * His hit on {@code e} for one hit pattern (a strike, a wave, a line): once per pattern ({@code pattern} records who it
     * hit), through strike, then what the blade carries in the Elements realm ({@link #afterHit}). Whether it landed.
     */
    public boolean hit(LivingEntity e, float damage, Set<UUID> pattern) {
        if (!pattern.add(e.getUUID())) return false;
        if (!strike(e, damage)) return false;
        strikes.struck.add(e.getUUID());
        afterHit(e, damage);
        return true;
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
                    telegraph(crownCone(position()), GOLD);
                })
                .onImpact((b, t, i) -> crownStrike(0))
                .onTick((b, t, i) -> {
                    int k = i - CROWN_WINDUP;
                    if (k > 0 && k % STRIKE_EVERY == 0 && k / STRIKE_EVERY <= 2) crownStrike(k / STRIKE_EVERY);
                    else holdFacing(position().add(aim));
                }));

        // He rushes 12 blocks along a warning line at his target: his gap closer.
        attacks.add(BossAttack.of("ascendant_lunge").phases(0, 3).range(4, 24).cooldown(120).weight(10).gapCloser()
                .windup(LUNGE_WINDUP).active(LUNGE_ACTIVE).recovery(LUNGE_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aim = flat(position(), t.position());
                    aimFrom = position();
                    aimTo = lungeEnd(aimFrom, aim);
                    telegraph(lungeLine(), GOLD);
                })
                .onImpact((b, t, i) -> {
                    hitAll(lungeLine(), AscendantDamage.LUNGE);
                    playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (i < LUNGE_WINDUP) {
                        holdFacing(position().add(aim));
                        return;
                    }
                    Vec3 at = aimFrom.lerp(aimTo, (i - LUNGE_WINDUP + 1) / (double) LUNGE_ACTIVE);
                    moveTo(at.x, at.y, at.z, getYRot(), getXRot());
                    dust(at.add(0, 1.2, 0), GOLD, 6, 0.3);
                }));

        // He leaps onto his target and slams down; a ring wave runs outward.
        attacks.add(BossAttack.of("verdict").phases(0, 3).range(0, 12).cooldown(140).weight(9)
                .windup(VERDICT_WINDUP).active(VERDICT_ACTIVE).recovery(VERDICT_RECOVERY)
                .onStart((b, t, i) -> {
                    freshStrikes();
                    aimTo = verdictLanding(t);
                    telegraph(Telegraph.circle(floor(aimTo), SLAM_RADIUS), GOLD);
                    telegraph(Telegraph.ring(floor(aimTo), SLAM_RADIUS, RING_RADIUS), GOLD);
                    playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.2f);
                })
                .onTick((b, t, i) -> {
                    if (i == VERDICT_WINDUP / 2) dust(position().add(0, 2, 0), GOLD, 20, 0.6);
                })
                .onImpact((b, t, i) -> {
                    moveTo(aimTo.x, aimTo.y, aimTo.z, getYRot(), getXRot());
                    verdictHits(aimTo, true);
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

    private Telegraph crownCone(Vec3 from) {
        return Telegraph.cone(floor(from), aim, CROWN_HALF_ANGLE, CROWN_REACH);
    }

    private void crownStrike(int n) {
        if (n > 0) stepForward(CROWN_STEP);
        hitAll(crownCone(position()), crownDamage(n));
        if (n < 2) telegraphChannel(crownCone(position().add(aim.scale(CROWN_STEP))), STRIKE_EVERY);
        for (int a = -60; a <= 60; a += 20) {
            Vec3 d = aim.yRot((float) Math.toRadians(a));
            particles(ParticleTypes.SWEEP_ATTACK, position().add(d.scale(CROWN_REACH * 0.7)).add(0, 1.2, 0), 1, 0);
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2f, 0.7f + 0.1f * n);
    }

    /** A step forward, only where his box fits (in a test floor he stays). */
    private void stepForward(double d) {
        Vec3 by = aim.scale(d);
        if (level().noCollision(this, getBoundingBox().move(by))) setPos(getX() + by.x, getY(), getZ() + by.z);
    }

    private Telegraph lungeLine() {
        return Telegraph.line(floor(aimFrom), floor(aimTo), LUNGE_HALF_WIDTH);
    }

    /** Where a lunge from {@code from} along {@code dir} ends: up to 12 blocks, within the leash, over something solid. */
    Vec3 lungeEnd(Vec3 from, Vec3 dir) {
        for (double len = LUNGE_LENGTH; len >= 1; len -= 1) {
            Vec3 to = from.add(dir.scale(len));
            if (standable(to)) return to;
        }
        return from;
    }

    /** Verdict's landing: on his target, or 8 blocks towards it, within the leash, over something solid; else where he stands. */
    Vec3 verdictLanding(LivingEntity t) {
        Vec3 to = new Vec3(t.getX(), getY(), t.getZ());
        if (to.distanceTo(position()) > VERDICT_LEAP) to = position().add(flat(position(), to).scale(VERDICT_LEAP));
        return standable(to) ? to : position();
    }

    /** Within the leash, and a block at his feet or under them (a void hole or the rim's edge is no landing). */
    private boolean standable(Vec3 to) {
        if (to.distanceTo(Vec3.atBottomCenterOf(home())) > LEASH_SAFE) return false;
        BlockPos feet = BlockPos.containing(to.x, to.y + 0.01, to.z);
        return !level().getBlockState(feet).isAir() || !level().getBlockState(feet.below()).isAir();
    }

    /** The slam (30) inside 3 and the ring wave (22) out to 9, one pattern: each player once. */
    private void verdictHits(Vec3 at, boolean slam) {
        Set<UUID> pattern = new HashSet<>();
        if (slam) for (LivingEntity e : enemiesIn(Telegraph.circle(floor(at), SLAM_RADIUS))) hit(e, AscendantDamage.VERDICT_SLAM, pattern);
        for (LivingEntity e : enemiesIn(Telegraph.ring(floor(at), SLAM_RADIUS, RING_RADIUS))) hit(e, AscendantDamage.VERDICT_RING, pattern);
        for (int a = 0; a < 360; a += 15) {
            Vec3 d = new Vec3(0, 0, 1).yRot((float) Math.toRadians(a));
            dust(at.add(d.scale(RING_RADIUS)).add(0, 0.3, 0), GOLD, 2, 0.1);
        }
    }

    /** The riposte's counter (decision E6): each recorded hitter within 16 blocks, once: 36, knockback, a slash line. */
    private void counter() {
        riposteOpen = false;
        Set<UUID> pattern = new HashSet<>();
        for (UUID id : List.copyOf(riposteHitters)) {
            if (!(level().getPlayerByUUID(id) instanceof Player p) || !p.isAlive() || p.isSpectator() || p.isCreative()
                    || p.distanceTo(this) > COUNTER_REACH) continue;
            if (hit(p, AscendantDamage.RIPOSTE, pattern)) {
                BossKnockback.knockback(p, 1.4, getX() - p.getX(), getZ() - p.getZ());
                Vec3 from = position().add(0, 1.6, 0), to = p.position().add(0, 1, 0);
                for (int s = 0; s <= 10; s++) dust(from.lerp(to, s / 10.0), 0xFFFFFF, 1, 0);
            }
        }
        riposteHitters.clear();
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 2f, 0.6f);
    }

    /**
     * The riposte (decision E6, CelestialBoss has no API for it: the Sentinel Construct's shield pattern, before super): in
     * the window a blow whose attacker is a player (melee, or a projectile's owner) is refused, no damage and no poise, its
     * attacker recorded once, the projectile stopped. Damage without a player attacker, and anything that bypasses
     * invulnerability, goes on as ever.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (riposteOpen && !level().isClientSide && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !inScene()
                && !isDeadOrDying() && src.getEntity() instanceof Player p && !isAlly(p)) {
            riposteHitters.add(p.getUUID());
            if (src.getDirectEntity() instanceof Projectile shot) shot.discard();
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

    /** Arena-edit tags of the realms: every teardown expires all of them. */
    public static final String TAG_ELEMENTS = "realm_elements", TAG_PILLARS = "realm_pillars", TAG_STARS = "realm_stars",
            TAG_CRACKS = "realm_cracks", TAG_HOLES = "realm_holes", TAG_LAMPS = "realm_lamps";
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
     * Tests: the realm's signature beats held (pylon beams, constellations, hole patterns, the blade's hints), so only what
     * a test calls happens; the arena changes and the blade's element stay. Not saved.
     */
    private boolean quiet;

    public void quiet(boolean q) {
        quiet = q;
    }

    public List<Integer> realmLog() {
        return List.copyOf(realmLog);
    }

    /** Ticks since the standing realm was set up (0 with none). */
    public long realmTicks() {
        return realmUp < 0 ? 0 : level().getGameTime() - realmSince;
    }

    /**
     * The Zenith throne he fights on: his home C when the floor under it is Zenith Stone; else null (a /summon elsewhere).
     * It reads the block under C as it stands: a realm that reskins C's own floor block (the Elements quarters) answers
     * null until its teardown, so a realm reads it at its setup, before its own edits.
     */
    public @Nullable BlockPos throne() {
        BlockPos c = home();
        return level().getBlockState(c.below()).is(ZenithBlocks.ZENITH_STONE.get()) ? c : null;
    }

    private void setUpRealm(int p) {
        if (realmUp >= 0) tearDownRealm();
        clearRealmTags(); // a reload's layers from before
        realmUp = p;
        realmSince = level().getGameTime();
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

    // ---- the Elements realm (Task 11) -------------------------------------------------------

    /** The blade's four elements in their order, with their colour and their quarter's block (themed, harmless). */
    public enum Element {
        FROST(0x9ED8FF, Blocks.PACKED_ICE), TIDE(0x2FB6B0, Blocks.PRISMARINE), STORM(0xF5E26B, Blocks.OXIDIZED_COPPER),
        MAGMA(0xFF7A2E, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);

        public final int colour;
        private final net.minecraft.world.level.block.Block floor;

        Element(int colour, net.minecraft.world.level.block.Block floor) {
            this.colour = colour;
            this.floor = floor;
        }

        public BlockState floor() {
            return floor.defaultBlockState();
        }

        /** The quarter of a column (dx, dz from C): south frost, east tide, north storm, west magma. */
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

    /** Tests: the blade turned to {@code e} now (the clock moved, so its rhythm goes on from there). */
    public void forceElement(Element e) {
        if (realmUp != 0) return;
        realmSince = level().getGameTime() - (long) e.ordinal() * ELEMENT_TICKS;
    }

    /** The burning patches' life: 6 s, x1.5 from tier IV on (decision E7). */
    public int magmaTicks() {
        return hazardTicks(MAGMA_TICKS);
    }

    private void setUpElements() {
        BlockPos c = throne();
        if (c == null) return;
        ArenaEdits.Group g = arena().group(TAG_ELEMENTS, ArenaEditData.FOREVER);
        for (BlockPos pos : floorTop(c, 0, ELEMENTS_RADIUS)) g.set(pos, Element.quarter(pos.getX() - c.getX(), pos.getZ() - c.getZ()).floor());
    }

    private void elementsTick() {
        long t = realmTicks();
        Element el = elementAt(t);
        if (t % ELEMENT_TICKS == 0) hint("blade_" + el.name().toLowerCase(java.util.Locale.ROOT));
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

    /** Magma (spec §2.2): a burning 3 x 3 patch at the victim's feet, on the one damage-over-time clock (R3). */
    private void magmaPatch(Vec3 at) {
        Telegraph patch = Telegraph.square(floor(at), new Vec3(0, 0, 1), MAGMA_HALF);
        int epoch = realmEpoch;
        realmHazards.removeIf(Hazard::gone); // burnt out: the list keeps only the standing ones
        realmHazards.add(Hazard.start(this, patch, magmaTicks(), AscendantDamage.DOT_GATE, v -> {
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
