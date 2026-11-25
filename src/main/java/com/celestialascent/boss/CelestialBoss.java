package com.celestialascent.boss;

import com.celestialascent.core.Fx;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Constellations;
import com.celestialascent.progress.Progress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Base class for every Celestial Ascent boss: boss bar, phases, multiplayer health scaling,
 * per-player loot, progression recording and anti-cheese rules. Subclasses declare attacks.
 *
 * Animation contract (GeckoLib): "idle", "walk" (or {@link #moveAnimation()}), "death",
 * "phase" and "attack.&lt;attackId&gt;" for every animated attack, plus "attack.&lt;attackId&gt;_chain" for every
 * animated attack with {@link BossAttack#chainSkipsWindup()}.
 */
public abstract class CelestialBoss extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ATTACKING = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.BOOLEAN);
    public static final int DEATH_TICKS = 60;
    public static final int PHASE_TICKS = 40;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent;
    private final Map<UUID, Float> damageBy = new HashMap<>();
    protected final List<BossAttack> attacks = new ArrayList<>();
    /** Chains of {@link #attacks}, filled in {@link #registerAttacks()} too. */
    protected final List<BossCombo> combos = new ArrayList<>();
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    /** Ticks left per attack lane: an attack's {@link BossAttack#baseId()}, so a variant shares its base's cooldown. */
    private final Map<String, Integer> cooldowns = new HashMap<>();
    /** Ticks left per combo id. */
    private final Map<String, Integer> comboCooldowns = new HashMap<>();

    private BossAttack current;
    private int attackTick;
    /** The running combo, or null; {@link #current} is then its link number {@link #comboLink}. */
    private BossCombo combo;
    private int comboLink;
    /**
     * Game time on which the running attack's hit lands: startAttack's tick + 1 + the ticks left to its impact (the
     * windup, or none for a chained link that skips it; see {@link #telegraph}).
     */
    private long impactGameTime;
    /** The running attack, for the zones and delayed hits it owns; null between attacks. */
    private AttackRun run;
    /** Warning zones spawned through {@link #telegraph}, while they live. */
    private final List<OwnedZone> telegraphs = new ArrayList<>();

    /** One run of an attack: marked when it ends before its last tick, so its zones and delayed hits are dropped. */
    private static final class AttackRun {
        boolean endedEarly;
    }

    /** A zone of this boss: the attack run that spawned it and the game time of its hit (a steady zone's: its spawn). */
    private record OwnedZone(WarningZone zone, AttackRun run, long hitAt) {}
    private int transitionTicks;
    private int globalCooldown = 40;
    private int unreachableTicks;
    private boolean scaledOnce;
    private float damageScale = 1f;
    private BlockPos home;

    protected CelestialBoss(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.bossEvent = new ServerBossEvent(getDisplayName(), barColor(), BossEvent.BossBarOverlay.NOTCHED_10);
        this.bossEvent.setDarkenScreen(false);
        this.xpReward = 500;
        registerAttacks();
        for (BossAttack a : attacks) a.validate();
        for (BossCombo c : combos) c.validate(this);
    }

    // ---- subclass contract -------------------------------------------------------------

    /** Progression id, e.g. celestialascent:frost_titan. */
    public abstract ResourceLocation bossId();

    /** Base max health before config and player scaling. */
    public abstract double baseMaxHealth();

    /**
     * Every boss evolves through three stages: the second starts at 66% health, the third at 33%.
     * Each stage changes its look (BossRenderer), unlocks attacks and gets a name (lang: boss.celestialascent.&lt;id&gt;.stage2/3).
     */
    public static final float[] STAGES = {0.66f, 0.33f};

    protected float[] phaseThresholds() {
        return STAGES;
    }

    /** Element colour of each boss (same as the veins of its stage textures, tools/art/bosses/gen_stages.py). */
    private static final java.util.Map<String, Integer> ACCENT = java.util.Map.of(
            "frost_titan", 0x7FE6F5, "tide_titan", 0x5CA0FF, "storm_titan", 0xFFE45C, "magma_titan", 0xFF8228,
            "sentinel_construct", 0xC77DFF, "ender_colossus", 0x8E6BFF, "astral_seraph", 0xFFECAA,
            "nebula_leviathan", 0xC86EFF, "sun_herald", 0xFFBE32, "void_sovereign", 0x963CFF);

    /**
     * Accent colour (0xRRGGBB) of a boss by its id path, e.g. "frost_titan": its warning zones, boss bar, banner and
     * hints. White for a boss without an entry. The one colour source: {@link #stageColor()} reads it too.
     */
    public static int accentColor(String bossPath) {
        return ACCENT.getOrDefault(bossPath, 0xFFFFFF);
    }

    /** Colour of the boss bar, stage banner, hints and warning zones: {@link #accentColor(String)}. */
    protected int stageColor() {
        return accentColor(bossId().getPath());
    }


    protected abstract BossEvent.BossBarColor barColor();

    /**
     * Fill {@link #attacks} (and {@link #combos}). Called from the constructor, which then validates them
     * ({@link BossAttack#validate()}, {@link BossCombo#validate}); lambdas run later.
     */
    protected abstract void registerAttacks();

    protected void onPhaseChange(int newPhase) {}

    /** Called every server tick outside phase transitions (auras, ambient hazards). Target may be null. */
    protected void passiveTick(LivingEntity target) {}

    /** Players within radius (alive, not spectating). */
    public List<Player> playersNear(double radius) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(radius),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative());
    }

    /**
     * Ground position: the top of the first block one can stand on at or below y + 3 (16 blocks deep at most), as one
     * sees it, so a zone placed there sits on one snow layer or a carpet instead of under it ({@link ZoneGround#groundY}).
     * Without ground there it keeps its old answer, the bottom of the search ({@code floor(y + 3) - 16}), so bosses
     * not yet converted behave as before; code that must tell "no ground" apart calls ZoneGround.groundY (NaN), and
     * each converted boss picks its own fallback.
     */
    public Vec3 ground(double x, double z, double fromY) {
        double y = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), fromY, 16);
        return new Vec3(x, Double.isNaN(y) ? Mth.floor(fromY + 3) - 16 : y, z);
    }

    /** Position of an attack origin in front of the boss at a height fraction of its body. */
    public Vec3 front(double forward, double heightFraction) {
        Vec3 look = Vec3.directionFromRotation(0, getYRot());
        return position().add(look.scale(forward)).add(0, getBbHeight() * heightFraction, 0);
    }

    /** Ambient particles shown around the boss on the client. */
    protected ParticleOptions ambientParticle() { return null; }

    protected String moveAnimation() { return "walk"; }

    /** Blend ticks between base animations (0 for models with free-spinning parts). */
    protected int animTransition() { return 5; }

    /** Flying bosses skip the "pillar up" anti-cheese teleport. */
    protected boolean canFlyToTarget() { return false; }

    // ---- static helpers (unit-tested) --------------------------------------------------

    /** Max health for n players within range: base * (1 + perPlayer * (n - 1)). */
    public static double scaledHealth(double base, int players, double perPlayer) {
        return base * (1.0 + perPlayer * Math.max(0, players - 1));
    }

    /** Phase index for a health fraction: number of thresholds at or above the fraction. */
    public static int phaseFor(float fraction, float[] thresholds) {
        int p = 0;
        for (float t : thresholds) if (fraction <= t) p++;
        return p;
    }

    // ---- setup ---------------------------------------------------------------------------

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PHASE, 0);
        b.define(ATTACKING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new BossChaseGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 32f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public int phase() { return entityData.get(PHASE); }
    public boolean isAttacking() { return entityData.get(ATTACKING); }
    public boolean inTransition() { return transitionTicks > 0; }
    /** The running attack (a combo's current link included), or null. Server only: always null on the client. */
    public BossAttack currentAttack() { return current; }
    /**
     * Window of the running attack at its current tick, or null when no attack runs. Server only: always null on the
     * client.
     */
    public BossAttack.Window currentWindow() { return current == null ? null : current.window(attackTick); }
    /**
     * True in the running attack's RECOVERY: the player's opening, in which the boss holds still and starts nothing.
     * Server only: always false on the client.
     */
    public boolean inRecovery() { return currentWindow() == BossAttack.Window.RECOVERY; }
    /**
     * The running combo, or null. It stays set from its first link to the end of its last: each next link starts on
     * the tick the previous one ends. Server only: always null on the client.
     */
    public BossCombo currentCombo() { return combo; }

    /** This boss's attacks, read-only. */
    public List<BossAttack> moveset() { return java.util.Collections.unmodifiableList(attacks); }

    /** This boss's attack with that id, or null. */
    public BossAttack attack(String id) {
        for (BossAttack a : attacks) {
            if (a.id.equals(id)) return a;
        }
        return null;
    }

    /** Ticks until the attack may be picked again; a variant shares its base's cooldown. Server only. */
    public int cooldownLeft(BossAttack a) { return cooldowns.getOrDefault(a.baseId(), 0); }

    /** Ticks until the combo may be picked again. Server only. */
    public int cooldownLeft(BossCombo c) { return comboCooldowns.getOrDefault(c.id, 0); }

    /** Whether the attack could be picked against this target now: off cooldown, in its phases, range and check. */
    public boolean canStart(BossAttack a, LivingEntity target) {
        return cooldownLeft(a) == 0 && a.usable(this, target, phase());
    }

    /**
     * Whether the combo could be picked against this target now: off cooldown, in its phase and range, every link
     * allowed in this phase, and its first link could start on its own ({@link #canStart(BossAttack, LivingEntity)}).
     * The later links' range and cooldown don't matter: once started, the chain is committed.
     */
    public boolean canStart(BossCombo c, LivingEntity target) {
        return cooldownLeft(c) == 0 && c.usable(this, target, phase()) && canStart(c.link(0, this), target);
    }

    public void setHome(BlockPos pos) { this.home = pos; }

    /** Models reach well past the hitbox (wings, halos, stage parts), so culling uses a larger box. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        float w = getBbWidth();
        return getBoundingBox().inflate(w * 0.8 + 1.5, getBbHeight() * 0.35 + 1, w * 0.8 + 1.5);
    }

    // ---- ticking ---------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            ParticleOptions p = ambientParticle();
            if (p != null && random.nextInt(2) == 0) {
                level().addParticle(p, getRandomX(1.2), getRandomY(), getRandomZ(1.2), 0, 0.02, 0);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!scaledOnce || tickCount % 100 == 0) updateScaling();
        bossEvent.setProgress(getHealth() / getMaxHealth());

        int newPhase = phaseFor(getHealth() / getMaxHealth(), phaseThresholds());
        if (newPhase > phase()) beginPhase(newPhase);

        if (transitionTicks > 0) {
            transitionTicks--;
            getNavigation().stop();
            return;
        }
        cooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        comboCooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        LivingEntity target = getTarget();
        if (target != null && !target.isAlive()) target = null;
        passiveTick(target);

        if (current != null) {
            if (target == null) {
                endAttack(null);
            } else {
                // RECOVERY is the player's opening: the boss holds still even in a mobile attack and only turns toward
                // its target, its attack logic is over (current.tick), and no new attack starts until endAttack.
                if (current.locksMovement || inRecovery()) getNavigation().stop();
                getLookControl().setLookAt(target, 30f, 30f);
                current.tick(this, target, attackTick);
                attackTick++;
                if (attackTick >= current.duration()) endAttack(target);
            }
        } else if (target != null) {
            if (globalCooldown > 0) globalCooldown--;
            else pickAttack(target);
        }
        antiCheese(target);
    }

    /** Picks by weight among the attacks and combos that could start now ({@link #canStart}). */
    private void pickAttack(LivingEntity target) {
        int total = 0;
        List<BossAttack> options = new ArrayList<>();
        for (BossAttack a : attacks) {
            if (canStart(a, target)) {
                options.add(a);
                total += a.weight;
            }
        }
        List<BossCombo> comboOptions = new ArrayList<>();
        for (BossCombo c : combos) {
            if (canStart(c, target)) {
                comboOptions.add(c);
                total += c.weight;
            }
        }
        if (options.isEmpty() && comboOptions.isEmpty()) return;
        int roll = random.nextInt(total);
        for (BossAttack a : options) {
            roll -= a.weight;
            if (roll < 0) {
                startAttack(a, target, 0);
                return;
            }
        }
        for (BossCombo c : comboOptions) {
            roll -= c.weight;
            if (roll < 0) {
                startCombo(c, target);
                return;
            }
        }
    }

    /** Starts an attack right away, ignoring cooldowns (GameTests and the screenshot tour). */
    public void forceAttack(String id, LivingEntity target) {
        BossAttack a = attack(id);
        if (a == null) throw new IllegalArgumentException("no attack " + id + " on " + bossId());
        forceAttack(a, target);
    }

    /** GameTest hook: starts any attack right away, even one that is not in this boss's moveset. */
    public void forceAttack(BossAttack a, LivingEntity target) {
        if (current != null) endAttack(target);
        globalCooldown = 0;
        startAttack(a, target, 0);
    }

    /** Starts one of this boss's combos right away, ignoring cooldowns, phase and range (GameTests). */
    public void forceCombo(String id, LivingEntity target) {
        for (BossCombo c : combos) {
            if (c.id.equals(id)) {
                forceCombo(c, target);
                return;
            }
        }
        throw new IllegalArgumentException("no combo " + id + " on " + bossId());
    }

    /**
     * GameTest hook: starts any combo right away, ignoring cooldowns, phase and range, even one that is not among this
     * boss's combos. Its links by id must be attacks of this boss ({@link BossCombo#ofAttacks} takes any attacks).
     */
    public void forceCombo(BossCombo c, LivingEntity target) {
        for (int i = 0; i < c.size(); i++) {
            if (c.link(i, this) == null) throw new IllegalArgumentException(c + ": link " + i + " is no attack of " + bossId());
        }
        if (current != null) endAttack(target);
        globalCooldown = 0;
        startCombo(c, target);
    }

    /** Starts a combo's first link; {@link #endAttack} starts the others. The combo's cooldown starts now. */
    private void startCombo(BossCombo c, LivingEntity target) {
        combo = c;
        comboLink = 0;
        comboCooldowns.put(c.id, c.cooldown);
        startAttack(c.link(0, this), target, 0);
    }

    /**
     * Starts an attack at attack tick {@code fromTick}: 0, or the impact tick for a chained link that skips its windup
     * (it then plays its "&lt;id&gt;_chain" animation, and its hit lands on its first tick).
     */
    private void startAttack(BossAttack a, LivingEntity target, int fromTick) {
        current = a;
        attackTick = fromTick;
        run = new AttackRun();
        impactGameTime = level().getGameTime() + 1 + a.impactTick() - fromTick;
        entityData.set(ATTACKING, true);
        if (a.animated) triggerAnim("attack", fromTick > 0 ? a.id + BossAttack.CHAIN_SUFFIX : a.id);
        a.onStart.run(this, target, fromTick);
    }

    private void endAttack(LivingEntity target) {
        if (current == null) return;
        // Ended early (cancelled, target lost, another attack forced, stage change): the hits still to come won't,
        // so their telegraphs go and its delayed hits (later) are dropped.
        boolean early = attackTick < current.duration();
        if (early) {
            run.endedEarly = true;
            discardTelegraphs(run);
        }
        if (target != null) current.onEnd.run(this, target, attackTick);
        cooldowns.put(current.baseId(), current.cooldown);
        current = null;
        run = null;
        // A combo goes on with its next link on this very tick, without the global cooldown, unless this link ended
        // early: then the combo ends here, and the links already done keep their delayed hits.
        if (combo != null && !early && target != null && comboLink + 1 < combo.size()) {
            comboLink++;
            BossAttack next = combo.link(comboLink, this);
            startAttack(next, target, next.skipsWindupInChain() ? next.impactTick() : 0);
            return;
        }
        combo = null;
        entityData.set(ATTACKING, false);
        globalCooldown = phase() >= 2 ? 6 : phase() == 1 ? 12 : 20;
    }

    // ---- warning zones ------------------------------------------------------------------------

    /**
     * Shows where the running attack lands: spawns the telegraph's warning zone in this boss's accent colour, timed to
     * be full on the attack's impact tick whether it is called in onStart or in onTick. Only during the WINDUP, at
     * least 2 ticks before the impact; other zones (after the impact, between attacks, staggered hits) take their own
     * time with {@link #telegraph(Telegraph, int, int)}. Outside that it fails in development and logs (no zone) in
     * production. A line or cone without a direction faces where the boss faces. Put its origin on the ground with
     * {@link #ground}, so it sits on snow layers and carpets.
     *
     * <p>Keep the telegraph for the hit test ({@link Telegraph#contains}). The zone belongs to the attack: if the
     * attack ends early, its zones whose hit is still to come go with it, and all of them go with the boss. So the
     * hits of an owned zone must come from onImpact or onTick, or from {@link #later}, never from a bare
     * Scheduler.later, or a cancelled attack would still hit where its warning vanished. A steady hazard already shown
     * stays when its attack is cancelled: its damage goes through {@link #laterUnlessDead}.
     *
     * @return the zone, or null on a production server for a zone that cannot be shown (see {@link Fx#warn})
     */
    public WarningZone telegraph(Telegraph t) {
        return telegraph(t, stageColor());
    }

    /** {@link #telegraph(Telegraph)} in another colour (0xRRGGBB). */
    public WarningZone telegraph(Telegraph t, int color) {
        long ticks = current == null ? -1 : impactGameTime - level().getGameTime();
        if (ticks < 2) {
            String what = "telegraph(" + t + ") on " + bossId() + " outside an attack's windup ("
                    + (current == null ? "no attack running" : ticks + " ticks to the impact")
                    + "): use telegraph(t, color, ticks) for a zone with its own timing";
            LOGGER.warn(what);
            if (!FMLEnvironment.production) throw new IllegalStateException(what);
            return null;
        }
        return telegraph(t, color, (int) ticks);
    }

    /**
     * A zone full after {@code ticks} instead of on the attack's impact: staggered hits of one attack (land them with
     * {@link #later} after the same ticks), or a steady hazard's duration. Owned like {@link #telegraph(Telegraph)}.
     */
    public WarningZone telegraph(Telegraph t, int color, int ticks) {
        if (!(level() instanceof ServerLevel sl)) return null;
        if (t.needsDirection()) t = t.facing(getYRot());
        WarningZone zone = Fx.warn(sl, t, ticks, color);
        if (zone != null) {
            telegraphs.removeIf(o -> o.zone().isRemoved());
            long now = level().getGameTime();
            telegraphs.add(new OwnedZone(zone, run, t.isSteady() ? now : now + zone.life()));
        }
        return zone;
    }

    /**
     * Runs a delayed part of the running attack (a staggered hit) after {@code ticks}, unless that attack ended early
     * or the boss is dead or gone by then. Use it for every hit an owned zone shows, so a cancelled attack never hits
     * where its warning vanished; a call past the attack's normal end still runs. For what must happen even after an
     * early end (a steady hazard's damage, cleanup scheduled from onEnd) use {@link #laterUnlessDead}.
     */
    public void later(int ticks, Runnable r) {
        if (!(level() instanceof ServerLevel sl)) return;
        AttackRun owner = run;
        Scheduler.later(sl, ticks, () -> {
            if (isRemoved() || !isAlive() || (owner != null && owner.endedEarly)) return;
            r.run();
        });
    }

    /**
     * Runs {@code r} after {@code ticks} unless the boss is dead or gone by then, whatever happens to the attack that
     * scheduled it: for the damage of a steady hazard already shown (it stays when its attack is cancelled) and for
     * cleanup scheduled from onEnd. Hits of an attack's own telegraphs go through {@link #later}.
     */
    public void laterUnlessDead(int ticks, Runnable r) {
        if (!(level() instanceof ServerLevel sl)) return;
        Scheduler.later(sl, ticks, () -> {
            if (!isRemoved() && isAlive()) r.run();
        });
    }

    /**
     * Removes this boss's warning zones: those of an attack run that ended early whose hit is still to come (a hit
     * that already landed, or a steady hazard already shown, stays), or with {@code of} null every zone.
     */
    private void discardTelegraphs(AttackRun of) {
        long now = level().getGameTime();
        telegraphs.removeIf(o -> {
            if (o.zone().isRemoved()) return true;
            if (of != null && (o.run() != of || o.hitAt() <= now)) return false;
            o.zone().discard();
            return true;
        });
    }

    /** Game time of the last stage change on the server (Stage Breaker), or a long time ago. */
    private long stageChangedAt = Long.MIN_VALUE / 2;
    /** Set while a delayed hit scheduled by an ultimate lands (see {@link #asUltimate}). */
    private boolean ultimateHit;

    /** Ticks since this boss last changed stage (server). */
    public long ticksSinceStageChange() {
        return level().getGameTime() - stageChangedAt;
    }

    /**
     * True while damage this boss deals belongs to its ultimate: the running attack is one and has not reached
     * RECOVERY (its work is done there, so other hits then, e.g. from an aura, are ordinary damage), or a delayed hit
     * of one lands.
     */
    public boolean dealingUltimate() {
        return ultimateHit || (current != null && current.ultimate && !inRecovery());
    }

    /** Runs a delayed part of an ultimate (scheduled after the attack itself may have ended) as ultimate damage. */
    protected void asUltimate(Runnable r) {
        ultimateHit = true;
        try {
            r.run();
        } finally {
            ultimateHit = false;
        }
    }

    private void beginPhase(int newPhase) {
        entityData.set(PHASE, newPhase);
        stageChangedAt = level().getGameTime();
        if (current != null) endAttack(getTarget());
        transitionTicks = PHASE_TICKS;
        triggerAnim("attack", "phase");
        playSound(SoundEvents.WITHER_SPAWN, 2.0f, 0.6f + 0.1f * newPhase);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + getBbHeight() / 2, getZ(), 2, 0.5, 0.5, 0.5, 0);
        }
        onPhaseChange(newPhase);
        announceStage(newPhase);
    }

    /** A short instruction on nearby players' action bars, so a new attack can be answered the first time. */
    public void hint(String key) {
        Component msg = Component.translatable("message.celestialascent.hint." + key).withColor(stageColor());
        for (Player p : playersNear(48)) p.displayClientMessage(msg, true);
    }

    /** Name of the current stage, or null in the first stage. */
    public Component stageName() {
        return phase() == 0 ? null : Component.translatable("boss." + bossId().getNamespace() + "." + bossId().getPath() + ".stage" + (phase() + 1));
    }

    private void refreshBarName() {
        Component stage = stageName();
        bossEvent.setName(stage == null ? getDisplayName()
                : Component.empty().append(getDisplayName()).append(Component.literal(" \u00B7 ").withColor(0xAAAAAA)).append(stage.copy().withColor(stageColor())));
    }

    /** Every player watching the boss bar sees the stage banner (client: StageBanner / BossBarOverlay). */
    private void announceStage(int newPhase) {
        refreshBarName();
        for (ServerPlayer p : bossEvent.getPlayers()) sendStage(p, true);
    }

    /** Tells a client which boss its bar belongs to and the current stage, for the custom boss bar. */
    private void sendStage(ServerPlayer p, boolean announce) {
        if (p.connection == null || !p.connection.hasChannel(BossStagePayload.TYPE)) return; // mock players, vanilla clients
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new BossStagePayload(bossEvent.getId(), bossId(), phase(), stageColor(), announce));
    }

    // ---- client: growth when evolving ----

    private int stageChangedTick = -1000;
    private int stageBefore;
    private int stageNow;

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(PHASE) && level().isClientSide) {
            stageBefore = tickCount > 5 ? stageNow : phase();
            stageNow = phase();
            if (tickCount > 5) stageChangedTick = tickCount;
        }
    }

    /** 0 to 1 over the second after the last stage change (eased); 1 otherwise. */
    public float stageGrowth(float partialTick) {
        float t = Math.min(1, Math.max(0, (tickCount + partialTick - stageChangedTick) / 20f));
        return t * t * (3 - 2 * t);
    }

    /** The stage before the last change (client). */
    public int stageBefore() {
        return stageBefore;
    }

    /** Render scale: the boss grows 8% per stage, easing into its new size over a second. */
    public float stageScale(float partialTick) {
        float to = 1 + 0.08f * phase(), from = 1 + 0.08f * Math.max(0, phase() - 1);
        float t = Math.min(1, (tickCount + partialTick - stageChangedTick) / 20f);
        t = t * t * (3 - 2 * t);
        return from + (to - from) * t;
    }

    /** Vanilla caps the max-health attribute at 1024; health beyond that becomes damage resistance. */
    public static final double ATTRIBUTE_CAP = 1024;

    /** Damage divisor for bosses whose effective health exceeds the attribute cap (1 otherwise). */
    public static double damageScaleFor(double effectiveMax) {
        return effectiveMax > ATTRIBUTE_CAP ? effectiveMax / ATTRIBUTE_CAP : 1.0;
    }

    /** True maximum health: base x config x player scaling (may exceed the 1024 attribute cap). */
    public double effectiveMaxHealth() {
        return getMaxHealth() * damageScale;
    }

    private void updateScaling() {
        scaledOnce = true;
        int players = Math.max(1, level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(64),
                p -> !p.isSpectator() && p.isAlive()).size());
        double effective = scaledHealth(baseMaxHealth() * ModConfig.BOSS_HEALTH_MULT.get(), players, ModConfig.BOSS_SCALE_PER_PLAYER.get());
        double attribute = Math.min(effective, ATTRIBUTE_CAP);
        AttributeInstance inst = getAttribute(Attributes.MAX_HEALTH);
        damageScale = (float) damageScaleFor(effective);
        if (inst != null && Math.abs(inst.getBaseValue() - attribute) > 0.5) {
            float fraction = getHealth() / getMaxHealth();
            inst.setBaseValue(attribute);
            setHealth((float) (fraction * attribute));
        }
    }

    private void antiCheese(LivingEntity target) {
        if (home != null && distanceToSqr(Vec3.atCenterOf(home)) > 48 * 48) {
            teleportTo(home.getX() + 0.5, home.getY() + 1, home.getZ() + 0.5);
            setTarget(null);
            return;
        }
        if (target == null || canFlyToTarget()) {
            unreachableTicks = 0;
            return;
        }
        boolean stuck = getNavigation().isDone() && distanceTo(target) > 6;
        boolean above = target.getY() - getY() > 4 && horizontalDistance(target) < 8;
        unreachableTicks = (stuck || above) ? unreachableTicks + 1 : 0;
        if (unreachableTicks > 160) {
            unreachableTicks = 0;
            Vec3 p = target.position().add((random.nextDouble() - 0.5) * 4, 0, (random.nextDouble() - 0.5) * 4);
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1, getZ(), 40, 0.6, 1, 0.6, 0.05);
            }
            teleportTo(p.x, target.getY(), p.z);
            playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 0.6f);
        }
    }

    public double horizontalDistance(Entity e) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---- damage --------------------------------------------------------------------------

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        if (src.is(DamageTypes.IN_WALL) || src.is(DamageTypes.DROWN) || src.is(DamageTypes.FALL)
                || src.is(DamageTypes.CACTUS) || src.is(DamageTypes.SWEET_BERRY_BUSH) || src.is(DamageTypes.CRAMMING)
                || src.is(DamageTypes.FLY_INTO_WALL)) {
            return true;
        }
        return super.isInvulnerableTo(src);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        boolean bypass = src.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!bypass) {
            if (transitionTicks > 0 || isDeadOrDying()) return false;
            // Weaknesses, resistances, Celestial Oil and Stage Breaker scale a player's melee hit before the cap.
            amount *= com.celestialascent.weapons.BossCounters.bossHit(this, src);
            // A single hit can never take more than 8% of max health (one-shot weapons, exploits).
            amount = Math.min(amount, getMaxHealth() * 0.08f * damageScale) / damageScale;
        }
        float before = getHealth();
        boolean hit = super.hurt(src, amount);
        if (hit && !level().isClientSide) {
            Entity attacker = src.getEntity();
            if (attacker instanceof Player p) {
                damageBy.merge(p.getUUID(), Math.max(0, before - getHealth()), Float::sum);
            }
        }
        return hit;
    }

    /** Applies scaled boss damage to everything (except bosses) within radius of center. */
    public void hitArea(Vec3 center, double radius, float damage, double knockback) {
        AABB box = new AABB(center, center).inflate(radius);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box, e -> e != this && !(e instanceof CelestialBoss) && e.isAlive())) {
            if (e.position().distanceTo(center) > radius + e.getBbWidth()) continue;
            hitTarget(e, damage);
            if (knockback > 0) {
                Vec3 push = e.position().subtract(center).normalize().scale(knockback);
                e.push(push.x, 0.35 * knockback, push.z);
                e.hurtMarked = true;
            }
        }
    }

    public void hitTarget(LivingEntity e, float damage) {
        e.hurt(damageSources().mobAttack(this), (float) (damage * ModConfig.BOSS_DAMAGE_MULT.get()));
    }

    // ---- death, loot, progression ----------------------------------------------------------

    /** A boss that leaves the level (killed, discarded, unloaded) takes its warning zones with it. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) discardTelegraphs(null);
        super.remove(reason);
    }

    /** Players who dealt at least the configured share of max health. */
    public List<ServerPlayer> eligiblePlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        float need = (float) (getMaxHealth() * ModConfig.BOSS_LOOT_SHARE.get());
        damageBy.forEach((id, dmg) -> {
            if (dmg >= need && sl.getPlayerByUUID(id) instanceof ServerPlayer sp) out.add(sp);
        });
        return out;
    }

    /** Test hook: credits damage to a player as if dealt in combat. */
    public void creditDamage(Player p, float amount) {
        damageBy.merge(p.getUUID(), amount, Float::sum);
    }

    @Override
    public void die(DamageSource src) {
        if (!level().isClientSide) {
            discardTelegraphs(null);
            List<ServerPlayer> players = eligiblePlayers();
            Constellations.Entry entry = Constellations.ALL.stream().filter(e -> e.boss().equals(bossId())).findFirst().orElse(null);
            for (ServerPlayer sp : players) {
                if (Progress.recordKill(sp, bossId()) && entry != null) {
                    sp.sendSystemMessage(Component.translatable("message.celestialascent.constellation",
                            Component.translatable("constellation.celestialascent." + entry.key())).withColor(entry.color()));
                }
            }
            if (getServer() != null) {
                getServer().getPlayerList().broadcastSystemMessage(
                        Component.translatable("message.celestialascent.boss_defeated", getDisplayName()).withColor(0xFFD966), false);
            }
        }
        super.die(src);
    }

    @Override
    protected void dropFromLootTable(DamageSource src, boolean byPlayer) {
        List<ServerPlayer> players = eligiblePlayers();
        if (players.isEmpty() || !(level() instanceof ServerLevel sl)) {
            super.dropFromLootTable(src, byPlayer);
            return;
        }
        LootTable table = sl.getServer().reloadableRegistries().getLootTable(getLootTable());
        for (ServerPlayer sp : players) {
            LootParams params = new LootParams.Builder(sl)
                    .withParameter(LootContextParams.THIS_ENTITY, this)
                    .withParameter(LootContextParams.ORIGIN, position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, src)
                    .withParameter(LootContextParams.ATTACKING_ENTITY, sp)
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, sp)
                    .withLuck(sp.getLuck())
                    .create(LootContextParamSets.ENTITY);
            for (ItemStack stack : table.getRandomItems(params)) {
                giveOwned(sl, sp, stack);
            }
        }
    }

    /** Drops a stack at the player's feet that only they can pick up. */
    public static void giveOwned(ServerLevel sl, ServerPlayer sp, ItemStack stack) {
        ItemEntity item = new ItemEntity(sl, sp.getX(), sp.getY() + 0.5, sp.getZ(), stack);
        item.setTarget(sp.getUUID());
        item.setPickUpDelay(10);
        item.setGlowingTag(true);
        sl.addFreshEntity(item);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (level() instanceof ServerLevel sl && deathTime % 4 == 0) {
            sl.sendParticles(ParticleTypes.EXPLOSION, getRandomX(1.5), getRandomY(), getRandomZ(1.5), 1, 0, 0, 0, 0);
        }
        if (deathTime >= DEATH_TICKS && !level().isClientSide && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    // ---- boss bar --------------------------------------------------------------------------

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
        sendStage(player, false);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        bossEvent.setName(getDisplayName());
    }

    // ---- persistence & anti-cheese flags ------------------------------------------------------

    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean requiresCustomPersistence() { return true; }
    @Override public void checkDespawn() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean startRiding(Entity vehicle, boolean force) { return false; }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase());
        tag.putFloat("DamageScale", damageScale);
        if (home != null) tag.put("Home", NbtUtils.writeBlockPos(home));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(PHASE, tag.getInt("Phase"));
        damageScale = tag.contains("DamageScale") ? Math.max(1f, tag.getFloat("DamageScale")) : 1f;
        NbtUtils.readBlockPos(tag, "Home").ifPresent(p -> home = p);
        refreshBarName();
    }

    // ---- GeckoLib ----------------------------------------------------------------------------

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("death");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation move = RawAnimation.begin().thenLoop(moveAnimation());
        controllers.add(new AnimationController<>(this, "main", animTransition(), state -> {
            if (isDeadOrDying()) return state.setAndContinue(DEATH);
            if (isAttacking() || inTransition()) return PlayState.STOP;
            return state.setAndContinue(state.isMoving() ? move : IDLE);
        }));
        AnimationController<CelestialBoss> attack = new AnimationController<>(this, "attack", 2, state -> PlayState.STOP);
        attack.triggerableAnim("phase", RawAnimation.begin().thenPlay("phase"));
        for (BossAttack a : attacks) {
            if (!a.animated) continue;
            attack.triggerableAnim(a.id, RawAnimation.begin().thenPlay(a.animation));
            if (a.skipsWindupInChain()) {
                attack.triggerableAnim(a.id + BossAttack.CHAIN_SUFFIX, RawAnimation.begin().thenPlay("attack." + a.id + BossAttack.CHAIN_SUFFIX));
            }
        }
        controllers.add(attack);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** Smooth yaw towards a point (used by attacks that aim). */
    public void faceTowards(Vec3 p) {
        double dx = p.x - getX(), dz = p.z - getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }
}
