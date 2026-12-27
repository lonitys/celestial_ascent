package com.celestialascent.boss;

import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionRewards;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.FightPace;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.boss.difficulty.ScalingNotice;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.ModConfig;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.progress.Constellations;
import com.celestialascent.progress.Progress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Base class for every Celestial Ascent boss: boss bar, phases, multiplayer health scaling,
 * per-player loot, progression recording and anti-cheese rules. Subclasses declare attacks.
 *
 * <h2>Animation contract (GeckoLib)</h2>
 * A boss's animations live in assets/celestialascent/animations/entity/&lt;entity id&gt;.animation.json. A boss converted
 * to the 2.0 set ({@link #fullAnimationSet()}; {@link #fullAnimationNames()}) provides all of these:
 * <ul>
 *   <li>"idle", "idle_p2", "idle_p3": the stand loop of stage 1, 2 and 3 (each stage its own posture);</li>
 *   <li>the move loop {@link #moveAnimation()} ("walk", or "fly" for a flying boss) and its "_p2" and "_p3" forms;</li>
 *   <li>"intro": the INTRO scene, played once, then the stage's idle until the scene ends;</li>
 *   <li>"phase2", "phase3": the TRANSITION into stage 2 and 3, played once, then the new stage's idle;</li>
 *   <li>"death": the DEATH scene ({@link #DEATH_TICKS}), held on its last frame;</li>
 *   <li>"stagger": the exhaustion ({@link #STAGGER_TICKS}), played once, then the stage's idle until it ends;</li>
 *   <li>"attack.&lt;id&gt;" for every animated attack (or the animation {@link BossAttack#animation(String)} names), and
 *       "attack.&lt;id&gt;_chain" for every animated attack with {@link BossAttack#chainSkipsWindup()}.</li>
 * </ul>
 * Optional: "attack.grounding_pulse", the AI's fallback anti-air move ({@link BossAi#GROUNDING_PULSE}), else "phase".
 * There is no "hurt" animation: the flinch on a hit is procedural and additive (client.BossRenderer, {@link #flinch}),
 * on the bones {@link #flinchBones()} names.
 *
 * <p>Until a boss is converted its file has the 1.x set: "idle", the move loop, "death", "phase" and its attacks. Each
 * missing 2.0 name then falls back along its chain, defined in one place ({@link #animationChain}): "idle_p2" and
 * "idle_p3" to "idle", the move's "_p2" and "_p3" to the move, "intro" to "idle", and "phase2", "phase3" and "stagger"
 * to "phase". A boss with more looks ({@link #lookStages()}: the First Ascendant's five, his four realm phases and his
 * ascended form) adds "idle_p4" and "idle_p5", the move's "_p4" and "_p5", and "phase4" and "phase5", which fall back
 * the same way. The animation GameTest checks every boss's file against this contract.
 *
 * <p>Who plays what, by priority ({@link #animState}, from synced state, so a player who arrives late sees it too):
 * a scene (DEATH, INTRO, TRANSITION) on the "main" controller; else an attack, triggered by the server on the
 * "attack" controller, which overrides "main" (that stands aside meanwhile and blends back into its loop, started
 * afresh, when the clip ends; a converted boss's clip ends with its attack, since it is baked early by the lead), or keeps
 * the base loop while "attack" plays
 * nothing: a clip shorter than its attack, a player who came within range mid-attack); else the stagger on "main";
 * else the stage's move or idle loop. A scene and the stagger each stop a playing attack animation as they start and
 * play from their first frame, and an attack cut short takes its animation with it; scene and stagger animations end
 * the moment their state does.
 */
public abstract class CelestialBoss extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ATTACKING = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STAGGERED = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> SCENE = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.BYTE);
    /** The running scene's whole length in ticks, as it started (not what is left): the clip's speed follows it. */
    private static final EntityDataAccessor<Integer> SCENE_LENGTH = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.INT);
    /**
     * The game time the running scene started (set with {@link #SCENE_LENGTH} in the same tick, so both arrive in one
     * packet): a player who starts tracking the boss mid-scene works out the time left from it ({@link #joinSpeed}).
     */
    private static final EntityDataAccessor<Long> SCENE_START = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> WARDED = SynchedEntityData.defineId(CelestialBoss.class, EntityDataSerializers.BOOLEAN);

    // ---- scenes (spec 1.6) ----
    /** Ticks of the INTRO; {@link #INTRO_TICKS_SEEN} when every player around has defeated this boss before. */
    public static final int INTRO_TICKS = 120;
    public static final int INTRO_TICKS_SEEN = 40;
    /** Ticks of a stage change (TRANSITION), and without cinematic scenes. */
    public static final int TRANSITION_TICKS = 70;
    public static final int TRANSITION_TICKS_PLAIN = 30;
    /** Ticks from death to removal (DEATH); the loot appears on the last but one. Without cinematic scenes 80. */
    public static final int DEATH_TICKS = 140;
    public static final int DEATH_TICKS_PLAIN = 80;
    /** Players within this many blocks see a scene, and decide how long the intro is. */
    public static final double SCENE_RADIUS = 64;
    /**
     * A DEATH or TRANSITION clip plays faster to fit a shorter scene ({@link #sceneSpeed}), at most this much: the plain
     * 80-tick death plays the 140-tick clip at 1.75.
     */
    public static final double MAX_SCENE_SPEED = 2;
    /**
     * A client whose clip starts within this many ticks of the scene's start counts as there from the start
     * ({@link #joinSpeed}): the state takes a tick to arrive, and the client's clock can be a tick or two off the server's.
     */
    public static final int LATE_JOIN_GRACE = 5;
    /** The shockwave at the start of a stage change pushes everyone within this radius back. */
    public static final double SHOCKWAVE_RADIUS = 8;
    public static final double SHOCKWAVE_KNOCKBACK = 1.5;

    // ---- exhaustion (stagger) ----
    /** Ticks a stagger lasts. */
    public static final int STAGGER_TICKS = 50;
    /** Ticks of damage that count as poise: the last 3 s. */
    public static final int POISE_WINDOW = 60;
    /**
     * Share of max health that, lost within {@link #POISE_WINDOW}, staggers the boss (it must be exceeded). Decided in B1
     * (docs/bosses2/BALANCE.md): above what one capped hit takes from any boss through its armor, below what two take,
     * the shielded Astral Seraph's included. One hit alone never exhausts a boss.
     */
    public static final float POISE_SHARE = 0.09f;
    /** Ticks from one stagger until poise can stagger the boss again (20 s): no stun-lock. */
    public static final int STAGGER_LOCKOUT = 400;
    /** Damage multiplier while staggered, applied before the 8% per-hit cap like a weakness. */
    public static final float STAGGER_DAMAGE = 1.25f;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent;
    /**
     * Each player's damage as shares of the boss's max health, each hit counted against the max health when it landed
     * ({@link #eligibleIds}). Not saved, as before: a boss loaded mid-fight starts counting again.
     */
    private final Map<UUID, Double> lootShares = new HashMap<>();
    /** A rounding error in a sum of shares never costs a player the loot: a millionth of the max health. */
    private static final double LOOT_SHARE_EPS = 1e-6;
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
    /** Each zone this boss showed and the game time its hit came (its end), kept for {@link #zoneCovers} while it may ask. */
    private final java.util.ArrayDeque<ZoneHit> zoneHits = new java.util.ArrayDeque<>();
    private record ZoneHit(Telegraph area, long hitAt, AttackRun run, boolean outlives) {
        /**
         * Whether the zone, its hit come, still counts at {@code now}: until {@code grace} ticks past its hit and, for an
         * attack's zone, past the end of that attack's active part (its strikes may go on in the zone until then). Once its
         * attack ended early a zone never counts, but one that outlives its attack (a steady one, no channel: its damage
         * comes through {@link #laterUnlessDead}) as one of no attack, {@code grace} ticks past its hit.
         */
        boolean counts(long now, int grace) {
            if (run == null || run.endedEarly && outlives) return now - hitAt <= grace;
            return !run.endedEarly && now - Math.max(hitAt, run.activeUntil) <= grace;
        }
    }
    /** How long zoneHits keeps a zone past its hit and its attack's active part, in ticks (more than any grace a caller asks). */
    private static final int ZONE_HIT_RECORD = 20;

    /**
     * One run of an attack: marked when it ends before its last tick, so its zones and delayed hits are dropped, and the
     * effects started for it ({@link #attackFx}), stopped then.
     */
    private static final class AttackRun {
        /** Its number among this boss's runs, from 1 ({@link #attackRun}). */
        final int number;
        boolean endedEarly;
        /** The game time of the first tick past its active part: its recovery's first, or the one after its end; none yet. */
        long activeUntil = Long.MAX_VALUE;

        AttackRun(int number) {
            this.number = number;
        }

        final List<com.celestialascent.core.Fx2.Handle> effects = new ArrayList<>();
    }

    /**
     * A zone of this boss: the attack run that spawned it, the game time of its hit (a steady zone's: its spawn), and
     * whether it is a channel ({@link #telegraphChannel}), which goes whenever its run ends.
     */
    private record OwnedZone(WarningZone zone, AttackRun run, long hitAt, boolean channel) {}
    /** Ticks of the running INTRO or TRANSITION left (DEATH counts with deathTime). */
    private int sceneTicks;
    /**
     * Set on the boss's first AI tick, when its intro starts (or is skipped), and for a boss loaded from disk: it plays
     * its intro once, when it appears.
     */
    private boolean introDone;
    /** Length of this boss's DEATH scene, fixed when it dies (the config may change meanwhile). */
    private int deathTicks = DEATH_TICKS;
    /** Set from death until the end of the DEATH scene: the loot and XP, and the "defeated" messages, are still to come. Saved. */
    private boolean lootPending, defeatPending;
    /** What the boss died of, for the loot at the end of the DEATH scene. Not saved: after a reload it is generic. */
    private DamageSource lootSource;
    /**
     * Snapshot taken at death, saved with the DEATH scene: who gets loot (enough damage dealt), who last hurt the boss
     * and how recently (the XP), and for whom it was the first kill of this boss (the constellation message).
     */
    private List<UUID> lootRecipients;
    private UUID lootPlayerId;
    private int lootPlayerTime;
    private final List<UUID> firstKills = new ArrayList<>();
    /**
     * The loot recipients whose trophy comes with their loot (B2a: their first win at its tier), fixed as it dies and saved
     * with its death, as {@link #firstKills}.
     */
    private final List<UUID> ascensionTrophies = new ArrayList<>();
    /**
     * Of {@link #ascensionTrophies}, those whose trophy the payout at the end of the DEATH scene handed over
     * ({@link #dropFromLootTable}: {@link #giveLoot} answered true); filled during that payout only, not saved.
     * {@link #releaseUnpaidTrophies} spares them.
     */
    private final java.util.Set<UUID> trophiesPaid = new HashSet<>();
    /**
     * The tier it died at (B2a), fixed as it dies with the win it recorded and saved with its death: the splitters and the
     * trophy are paid at this tier even if {@code ascension.enabled} flips during the death scene. Null before a death
     * (and for a death saved before this field): the drop then reads {@link #activeTier()}.
     */
    @org.jetbrains.annotations.Nullable
    private AscensionTier deathTier;
    /** Where the death drops that would come at the boss land, set during the drop itself ({@link #safeDropSpot}); else null. */
    private DropSpot dropSpot;
    /**
     * A minor boss (an add, like the Ender Colossus's guards) plays no scenes of its own; B1's safety net and gear scaling
     * skip it ({@link #minorBoss()}). Saved.
     */
    private boolean minorBoss;
    /** Set as it dies with its parent boss ({@link #dieWithParent}): no loot, no XP, no kill record. Saved. */
    private boolean diesWithParent;
    /**
     * The boss rush run (B2b, trial.TrialRun) this boss fights in, or null outside a rush ({@link #setRushRun}). A rush
     * boss plays the veterans' short intro, drops nothing and records nothing at its death (the run pays and records at
     * its end); its kill credit and the armor resonance stay. Saved ("RushRun").
     */
    @org.jetbrains.annotations.Nullable
    private UUID rushRun;
    /** Players who have the running scene's payload; newcomers within range get the rest of it. */
    private final java.util.Set<UUID> sceneViewers = new java.util.HashSet<>();
    /** The boss's real effects (Fx 2.0): sent to the players tracking it, long ones again to newcomers ({@link #fx}). */
    private final BossFx fx = new BossFx(this);
    /** A forced attack refused inside an ending attack's onEnd, reported when that end is done ({@link #refuseWhileEnding}). */
    private String refusedStart;
    /**
     * Share of max health lost per game tick, a ring buffer over the last {@link #POISE_WINDOW} ticks (slot gameTime %
     * window). Shares, not health, so a rescale of max health (players arriving or leaving) does not change the poise.
     */
    private final float[] poiseLost = new float[POISE_WINDOW];
    /** Game time each poise slot holds; a slot from an older round of the ring counts as empty. */
    private final long[] poiseTime = new long[POISE_WINDOW];
    /** Ticks of the running stagger left, or 0. */
    private int staggerTicks;
    /** Game time the last stagger began, or a long time ago. */
    private long lastStaggerTime = Long.MIN_VALUE / 2;
    /** Set while the ending attack's onEnd runs: its damage is ordinary, and it cannot end the attack again. */
    private boolean endingAttack;
    private int globalCooldown = 40;
    private int unreachableTicks;
    /** Ticks the home teleport has waited for the running attack to end. */
    private int homeWait;
    /** A boss farther than this (blocks) from home goes back there (the anti-cheese); attacks that move it stay inside. */
    public static final int HOME_LEASH = 48;
    /** The home teleport waits at most this many ticks for a running attack to end. */
    public static final int HOME_WAIT_MAX = 60;
    private boolean scaledOnce;
    /** The players the last scaling update counted (at least 1; {@link #healBase()}). Not saved: 1 until the first. */
    private int scaledPlayers = 1;
    /**
     * The resolved difficulty at its Ascension tier ({@link #configTuning}), made again on every scaling update and after a
     * change of its tier, its retune or a load ({@link #tuning()}).
     */
    private BossTuning tuning;
    /** A GameTest's or the bench's tuning ({@link #retune}), used instead of the config (its tier still on top); never saved. */
    private BossTuning tuningOverride;
    /**
     * Its Ascension tier (B2a spec §1), set by its summoning block before it joins the level ({@link #setAscensionTier});
     * I for one that came any other way. Saved ("AscensionTier").
     */
    private AscensionTier ascensionTier = AscensionTier.I;
    /**
     * Whether it is in its rage (B2a spec §1, tier V): from the first time its health dropped below a quarter, for good.
     * Saved ("Rage").
     */
    private boolean rage;
    /**
     * The gear scaling's ratchet: each player's best ratios in this fight (B1 spec §2), before the boss's referenceGear.
     * Saved ("GearBest"). It lives as long as the boss entity, deliberately also across a party wipe: a party that comes
     * back to the same boss in weaker gear keeps counting with the best it showed. A new boss starts empty.
     * <p>
     * What shapes the defense ratio's hit, the tuning's damage (preset, global option, section) and the world's
     * difficulty, is frozen in each observation: the ratchet keeps the highest ratio a player has shown, so lowering
     * either later lowers no stored ratio. An operator steers through the referenceGear and the gear scaling's strength,
     * which apply live to every player's stored best ({@link GearScaling#multipliers(java.util.Collection, double, double)}).
     */
    private final GearScaling gear = new GearScaling();
    /** The gear scaling's multipliers since the last scaling update (x1 before the first, and always on a client). */
    private GearScaling.Multipliers gearMult = GearScaling.Multipliers.NONE;
    /**
     * When the participants hear that it adapts to their gear (B1 spec §3), one per boss. Not saved, deliberately
     * (accepted in review): after a reload the boss announces its scaling once more.
     */
    private final ScalingNotice notice = new ScalingNotice();
    /**
     * Whether the boss bar shows the Finale star now ({@link #refreshBarName} records it), so a scaling update notices a
     * preset change and resends the flag.
     */
    private boolean finaleShown;
    /** The tier its bar's name shows now ({@link #refreshBarName} records it), so a scaling update notices the switch. */
    private AscensionTier barTier = AscensionTier.I;
    private float damageScale = 1f;
    /**
     * The safety net's window (B1 spec §2): the shares of max health lost over the last {@link FightPace#WINDOW} ticks of
     * game time (monotonic, unlike {@code tickCount}, which starts again at 0 after a reload). Not saved, deliberately
     * (accepted in review): after a reload the window starts empty, so one extra window's share can get through once. A
     * reload needs the boss's chunk unloaded and loaded again, or the world reopened, which takes longer than the 5 s
     * window itself, so repeating it gains nothing over waiting.
     */
    private final FightPace pace = new FightPace();
    /** Health (attribute points) the safety net held back of the hit being dealt now; the poise counts it ({@link #hurt}). */
    private float absorbedThisHit;
    /** Game time of the last shimmer ({@link #shimmer}), and how many there were (a GameTest hook). Not saved. */
    private long lastShimmerTime = Long.MIN_VALUE / 2;
    private int absorbShimmers;
    /** What the safety net has held back so far, in shares of max health ({@link #netHeld}). Not saved. */
    private double netHeld;
    /** Where the boss belongs: its altar (summoned), else where it appeared (set on its first tick). Saved. */
    private BlockPos home;
    /** This boss's arena edits, made on first use. */
    private ArenaEdits arena;
    /** Loaded from disk in a scene: its goals that walk or turn it are switched off on its first tick. */
    private boolean sceneResumed;
    /** The AI rules (spec 1.8): ranged cheese, flying targets, hiding. */
    private final BossAi ai = new BossAi(this);

    protected CelestialBoss(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.bossEvent = new ServerBossEvent(getDisplayName(), barColor(), BossEvent.BossBarOverlay.NOTCHED_10);
        this.bossEvent.setDarkenScreen(false);
        this.xpReward = 500;
        registerAttacks();
        for (BossAttack a : attacks) a.validate();
        for (BossCombo c : combos) c.validate(this);
        clearPoise();
    }

    // ---- subclass contract -------------------------------------------------------------

    /** Progression id, e.g. celestialascent:frost_titan. */
    public abstract ResourceLocation bossId();

    /** Base max health before config and player scaling. */
    public abstract double baseMaxHealth();

    /**
     * Every boss but the First Ascendant ({@link #stagesOf}) evolves through three stages: the second starts at 66% health, the third at 33%.
     * Each stage changes its look (BossRenderer), unlocks attacks and gets a name (lang: boss.celestialascent.&lt;id&gt;.stage2/3).
     */
    public static final float[] STAGES = {0.66f, 0.33f};

    protected float[] phaseThresholds() {
        return STAGES;
    }

    /** The First Ascendant's thresholds (B3a decision E2): the Ender at 85 %, the Stars at 70 %, the Void at 55 %, the break at 40 %. */
    private static final float[] ASCENDANT_STAGES = {0.85f, 0.70f, 0.55f, 0.40f};

    /**
     * A boss's stage thresholds by its id path, also where no instance exists (the boss bar draws its notches and gems from
     * them, B3a decision E4h): {@link #STAGES} for the ten, four for the First Ascendant. A copy each time, so a caller may
     * change it; one that draws every frame keeps its own (the boss bar takes it once per stage payload).
     */
    public static float[] stagesOf(String bossPath) {
        return ("first_ascendant".equals(bossPath) ? ASCENDANT_STAGES : STAGES).clone();
    }

    /**
     * Element colour of each boss: for the ten, the same as the veins of their stage textures (tools/art/bosses/gen_stages.py);
     * the First Ascendant, who has one texture, in pale gold (B3a decision E4d).
     */
    private static final java.util.Map<String, Integer> ACCENT = java.util.Map.ofEntries(
            java.util.Map.entry("frost_titan", 0x7FE6F5), java.util.Map.entry("tide_titan", 0x5CA0FF),
            java.util.Map.entry("storm_titan", 0xFFE45C), java.util.Map.entry("magma_titan", 0xFF8228),
            java.util.Map.entry("sentinel_construct", 0xC77DFF), java.util.Map.entry("ender_colossus", 0x8E6BFF),
            java.util.Map.entry("astral_seraph", 0xFFECAA), java.util.Map.entry("nebula_leviathan", 0xC86EFF),
            java.util.Map.entry("sun_herald", 0xFFBE32), java.util.Map.entry("void_sovereign", 0x963CFF),
            java.util.Map.entry("first_ascendant", 0xF2D58A));

    /**
     * Accent colour (0xRRGGBB) of a boss by its id path, e.g. "frost_titan": its warning zones, boss bar, banner and
     * hints. White for a boss without an entry. The one colour source: {@link #stageColor()} reads it too.
     */
    public static int accentColor(String bossPath) {
        return ACCENT.getOrDefault(bossPath, 0xFFFFFF);
    }

    /** Colour of the boss bar, stage banner, hints and warning zones: {@link #accentColor(String)}. */
    public int stageColor() {
        return accentColor(bossId().getPath());
    }


    protected abstract BossEvent.BossBarColor barColor();

    /**
     * Fill {@link #attacks} (and {@link #combos}). Called from the constructor, which then validates them
     * ({@link BossAttack#validate()}, {@link BossCombo#validate}); lambdas run later.
     */
    protected abstract void registerAttacks();

    /**
     * Called as a stage change begins, at the start of its TRANSITION scene, after the shockwave: the place for the
     * arena changes and minions of the new stage.
     */
    protected void onPhaseChange(int newPhase) {}

    /**
     * Called as the boss's INTRO scene begins ({@link #introTicks}: {@link #INTRO_TICKS}, or {@link #INTRO_TICKS_SEEN}
     * when every player around has defeated it before), right after the scene started: the place for what the "intro"
     * animation needs around the boss (a shell it breaks out of). Not called when there is no intro (no cinematic
     * scenes, {@link #skipIntro}, loaded from disk). Schedule with {@link #laterUnlessDead}; give Fx displays their own
     * lifetime too, so a boss discarded mid-intro leaves nothing behind.
     */
    protected void onIntro(int ticks) {}

    /**
     * Called every server tick outside scenes, also while staggered: what the boss has placed in the arena keeps working
     * (pools, streams, fire patches, pits, pylons, rifts, the burn clock over them). Runs after {@link #auraTick}. Target
     * may be null.
     */
    protected void passiveTick(LivingEntity target) {}

    /**
     * Called every server tick outside scenes, but never while staggered: the boss's OWN auras and ambient attacks (a heat
     * round it, strikes from the sky it calls down, a darkness it spreads, new patches it kindles). An exhausted boss
     * reels, so they pause with it and come back as the stagger ends; what they already placed (a warned strike, a
     * kindled patch) runs on through {@link #passiveTick} and its own timers. Runs before passiveTick in the same tick.
     * Target may be null.
     */
    protected void auraTick(LivingEntity target) {}

    /**
     * What this boss adds to its timings file ({@link BossTimings}, tools/art/timings/&lt;boss&gt;.json): model points that
     * the gameplay and a clip share, and beats of its clips (several impacts, a throw, a scene clip's moments), each from
     * the constants the gameplay uses, so the art scripts read them instead of copies.
     */
    protected void exportTimings(BossTimings.Extras x) {}

    // ---- minions (boss overhaul) ----

    /** Most minions of one boss alive at a time, at tiers I to III ({@link #maxMinions()}: x1.5 from tier IV on). */
    public static final int MAX_MINIONS = 4;
    /** Minions appear this far from the boss's centre (blocks, horizontally), plus the part of its half width past a block. */
    public static final double MINION_MIN_DIST = 3, MINION_MAX_DIST = 6;

    /** Minions the boss calls as the stage change to each stage begins (index: the new phase; stage 2, then stage 3). */
    private static final int[] STAGE_MINIONS = {0, 2, 3};
    /** Spots tried per minion before it is left out. */
    private static final int MINION_SPOT_TRIES = 24;

    /** This boss's minion ({@link #summonMinions}), or null (the default): no minions. */
    protected EntityType<? extends BossMinion> minionType() {
        return null;
    }

    /**
     * The creature that fights at this boss's side, as recipe viewers (JEI) name it: its {@link #minionType()}, or null
     * for none. A boss with adds of its own instead of boss minions names those (the Void Sovereign its Void Wraiths).
     */
    public EntityType<?> shownMinion() {
        return minionType();
    }

    /**
     * The creatures recipe viewers name at this boss's side, one after another: its {@link #shownMinion()} alone (none
     * while it has none). A boss whose company changes in the fight names each kind in the order they come.
     */
    public List<EntityType<?>> shownMinions() {
        EntityType<?> minion = shownMinion();
        return minion == null ? List.of() : List.of(minion);
    }

    /** {@link #minionType()}, readable from outside the boss (GameTests): the boss minion it calls, or null. */
    public final EntityType<? extends BossMinion> ownMinionType() {
        return minionType();
    }

    /**
     * Whether the boss calls minions as a stage change begins (default true): two at the start of the TRANSITION to
     * stage 2, three to stage 3, still at most {@link #maxMinions()} alive. A boss with adds of its own opts out.
     */
    protected boolean minionsOnStageChange() {
        return true;
    }

    /** Whether bosses call minions ({@code fights.bossMinions}; the default before the config loads). */
    public static boolean minionsEnabled() {
        try {
            return ModConfig.BOSS_MINIONS.get();
        } catch (IllegalStateException notLoaded) {
            return ModConfig.BOSS_MINIONS.getDefault();
        }
    }

    /** Most of its minions alive at a time: {@link #MAX_MINIONS}, from tier IV on x1.5 (B2a spec §1, more adds). */
    public int maxMinions() {
        return scaledCap(MAX_MINIONS);
    }

    /**
     * An add cap of this boss at its tier ({@link AscensionTier#cap}): x1.5 from tier IV on, rounded down. Every strict cap
     * on adds takes its number from here (and every gate derived from one), the counting stays the boss's own.
     */
    public int scaledCap(int base) {
        return activeTier().cap(base);
    }

    /**
     * A lingering hazard's duration, or its count of pulses, at its tier ({@link AscensionTier#longer}): from tier IV on
     * x1.5, rounded down (B2a spec §1, longer hazards). Every arena hazard and lingering zone a boss leaves (a Hazard, a
     * timed arena edit, a field, a pool, a set of rifts) takes its time from here, its drawn effect too; an attack's own
     * windows and channels, the effects a hit leaves on a player and a defensive state (a shell, a shield, a heal) do
     * not. The damage per pulse stays (rule R3).
     */
    public int hazardTicks(int ticks) {
        return activeTier().longer(ticks);
    }

    /**
     * Calls up to {@code n} of its minions ({@link #minionType()}), at most {@link #maxMinions()} alive at a time: each on
     * safe ground {@link #MINION_MIN_DIST} to {@link #MINION_MAX_DIST} blocks from the boss that the boss can see (never
     * behind a wall or on another floor, never inside blocks, in liquid, fire or other creatures, never over the void or
     * a deep drop: a minion without such a spot is left out),
     * facing the boss's target or away from the boss, playing its spawn. None from a minor boss, without a minion type,
     * with {@code fights.bossMinions} off, or from a dying boss. Server only.
     *
     * @return how many appeared
     */
    public int summonMinions(int n) {
        if (n <= 0 || !(level() instanceof ServerLevel sl) || minorBoss || isRemoved() || isDeadOrDying() || !minionsEnabled()) return 0;
        EntityType<? extends BossMinion> type = minionType();
        if (type == null) return 0;
        int room = Math.min(n, maxMinions() - minionCount());
        int made = 0;
        LivingEntity target = getTarget();
        for (int i = 0; i < room; i++) {
            BossMinion m = type.create(sl);
            if (m == null) break;
            Vec3 at = minionSpot(m);
            if (at == null) continue;
            Vec3 look = target != null && target.isAlive() ? target.position() : at.add(at.subtract(position()));
            float yaw = (float) (Mth.atan2(look.z - at.z, look.x - at.x) * Mth.RAD_TO_DEG) - 90f;
            m.moveTo(at.x, at.y, at.z, yaw, 0);
            m.setYHeadRot(yaw);
            m.setYBodyRot(yaw);
            m.setBoss(this);
            if (target instanceof Player p) m.setTarget(p);
            m.startEmerging();
            sl.addFreshEntity(m);
            made++;
        }
        return made;
    }

    /** A free spot for a minion around the boss ({@link #summonMinions}), or null after {@link #MINION_SPOT_TRIES} tries. */
    @org.jetbrains.annotations.Nullable
    private Vec3 minionSpot(BossMinion m) {
        double extra = Math.max(0, getBbWidth() / 2 - 1);
        double min = MINION_MIN_DIST + extra, max = MINION_MAX_DIST + extra;
        // Ground within 3 blocks of the boss's feet; a flying boss looks further down.
        int depth = canFlyToTarget() ? 16 : 6;
        for (int k = 0; k < MINION_SPOT_TRIES; k++) {
            double a = random.nextDouble() * Math.PI * 2, r = min + random.nextDouble() * (max - min);
            double x = getX() + Math.cos(a) * r, z = getZ() + Math.sin(a) * r;
            double y = ZoneGround.groundY(level(), Mth.floor(x), Mth.floor(z), getY(), depth);
            if (Double.isNaN(y)) continue; // no ground: the void, a pit
            Vec3 at = new Vec3(x, y, z);
            if (minionFits(m, at)) return at;
        }
        return null;
    }

    /**
     * Whether a minion can stand at {@code at}: the boss sees the spot (from its eyes to the minion's), no blocks, liquid,
     * fire or living thing in its box, nothing harmful under it.
     */
    private boolean minionFits(BossMinion m, Vec3 at) {
        AABB box = m.getType().getDimensions().makeBoundingBox(at);
        if (!level().noCollision(m, box) || level().containsAnyLiquid(box)) return false;
        Vec3 eyes = at.add(0, m.getType().getDimensions().eyeHeight(), 0);
        if (level().clip(new net.minecraft.world.level.ClipContext(getEyePosition(), eyes, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        boolean harmful = level().getBlockStates(box.expandTowards(0, -0.6, 0)).anyMatch(s -> s.is(net.minecraft.tags.BlockTags.FIRE)
                || s.is(net.minecraft.tags.BlockTags.CAMPFIRES) || s.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.CACTUS) || s.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)
                || s.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH) || s.is(net.minecraft.world.level.block.Blocks.WITHER_ROSE));
        return !harmful && level().getEntities(m, box, e -> e instanceof LivingEntity && e.isAlive()).isEmpty();
    }

    /**
     * How many of its minions are alive (dying ones do not count), within {@link #MINION_RANGE}. Cheap enough for an
     * attack's check ({@link BossAttack#when}). Server only: 0 on the client.
     */
    public int minionCount() {
        return minions().size();
    }

    /**
     * Its minions alive around it, within {@link #MINION_RANGE} blocks of its box (they are leashed to it, so that is
     * every one of them; one knocked farther away is not counted, and leaves on its own once its boss is gone). Server
     * only: none on the client.
     */
    public List<BossMinion> minions() {
        return minions(false);
    }

    /** Blocks around the boss's box in which {@link #minions()} looks: twice the leash. */
    public static final int MINION_RANGE = 2 * BossMinion.LEASH;

    /** Its minions within {@link #MINION_RANGE}, the dying ones too if asked. */
    private List<BossMinion> minions(boolean dying) {
        if (level().isClientSide()) return List.of();
        UUID id = getUUID();
        return level().getEntitiesOfClass(BossMinion.class, getBoundingBox().inflate(MINION_RANGE),
                m -> !m.isRemoved() && (dying || m.isAlive()) && id.equals(m.bossId()));
    }

    /** Whether an entity is one of this boss's minions. */
    private boolean isOwnMinion(Entity e) {
        return e instanceof BossMinion m && getUUID().equals(m.bossId());
    }

    /** Players within radius (alive, not spectating). */
    public List<Player> playersNear(double radius) {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(radius),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative());
    }

    /**
     * The living things in a box that a boss attack may push, freeze or debuff directly: alive, and not one of its
     * allies ({@link #isAlly}: itself, its minions), another boss, a spectator or a creative player. {@link #hitArea}
     * takes its targets from here, and {@link #hitTarget} spares allies itself; every other per-entity loop of an attack
     * (a push, a freeze, an effect, a pull) must take its entities from here too, so the boss never knocks its own
     * minions about, chills them, or touches a creative player.
     */
    public List<LivingEntity> enemiesIn(AABB box) {
        return level().getEntitiesOfClass(LivingEntity.class, box, this::isEnemy); // a fresh list
    }

    /**
     * {@link #enemiesIn(AABB)} within {@code radius} of {@code center}, measured as {@link #hitArea} does: from the
     * centre to the entity's position, plus its width.
     */
    public List<LivingEntity> enemiesIn(Vec3 center, double radius) {
        List<LivingEntity> out = enemiesIn(new AABB(center, center).inflate(radius));
        out.removeIf(e -> e.position().distanceTo(center) > radius + e.getBbWidth());
        return out;
    }

    /**
     * {@link #enemiesIn(AABB)} that a telegraph contains ({@link Telegraph#contains}, by their position): the targets of
     * a zone's hit, exactly the area the zone showed. Keep the telegraph an attack showed and hit with this.
     */
    public List<LivingEntity> enemiesIn(Telegraph t) {
        double[] b = t.bounds();
        Vec3 o = t.origin();
        List<LivingEntity> out = enemiesIn(new AABB(b[0], o.y - Telegraph.HEIGHT_RANGE, b[1], b[2], o.y + Telegraph.REACH_UP + 0.01, b[3]));
        out.removeIf(e -> !t.contains(e.position()));
        return out;
    }

    /**
     * The enemies in the column over a zone, up to {@code up} blocks above it (and the zone's usual reach below): what a
     * hit that comes down from the sky through the zone (a falling lance or star, a beam or pillar from the sky) or rises
     * up through it strikes, a player climbing a ladder or flying over the zone too, where {@link #enemiesIn(Telegraph)}
     * reaches only {@link Telegraph#REACH_UP} over its ground.
     */
    protected List<LivingEntity> enemiesInColumn(Telegraph zone, double up) {
        return enemiesInColumn(zone, Telegraph.HEIGHT_RANGE, up);
    }

    /**
     * {@link #enemiesInColumn(Telegraph, double)} reaching {@code down} blocks under the zone instead of its usual reach
     * below ({@link Telegraph#HEIGHT_RANGE}): a column that goes deeper, where the ground under the zone is no ground (the
     * First Ascendant's islands over the void).
     */
    protected List<LivingEntity> enemiesInColumn(Telegraph zone, double down, double up) {
        double[] b = zone.bounds();
        Vec3 o = zone.origin();
        List<LivingEntity> out = enemiesIn(new AABB(b[0], o.y - down, b[1], b[2], o.y + up, b[3]));
        out.removeIf(e -> e.getY() < o.y - down || !zone.contains(new Vec3(e.getX(), o.y, e.getZ())));
        return out;
    }

    /**
     * Whether a boss attack may act on this entity directly: the test {@link #enemiesIn} applies (alive, no ally, no
     * boss, no spectator or creative player). For moves aimed at one entity (a grab, a volley at its target).
     */
    public boolean isEnemy(LivingEntity e) {
        return e.isAlive() && !isAlly(e) && !(e instanceof CelestialBoss) && !e.isSpectator()
                && !(e instanceof Player p && p.isCreative());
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

    /**
     * The ground under a creature, for a zone the boss puts under it: from its feet down at its very point
     * ({@link ZoneGround#groundUnder}, 16 deep), so a player in a low hut gets the zone on the hut's floor, not on the
     * roof over it, and one in a door, on a ladder or in an open trapdoor on the floor it stands on. Where there is none
     * (over the void, its feet in a wall) the old answer, {@link #ground} from its feet. Code that skips a zone without
     * ground calls {@link #groundAtFeet} (null) or ZoneGround.groundUnder (NaN).
     */
    public Vec3 groundUnder(LivingEntity e) {
        return groundUnder(e.getX(), e.getZ(), e.getY());
    }

    /** {@link #groundUnder(LivingEntity)} at a point by a creature (a spot a step or two off it), from its feet height. */
    public Vec3 groundUnder(double x, double z, double feetY) {
        double y = ZoneGround.groundUnder(level(), x, z, feetY, 16);
        return Double.isNaN(y) ? ground(x, z, feetY) : new Vec3(x, y, z);
    }

    /** {@link ZoneGround#groundUnder} (16 deep) as a point, or null where there is none: no zone there. */
    @org.jetbrains.annotations.Nullable
    public Vec3 groundAtFeet(double x, double z, double feetY) {
        double y = ZoneGround.groundUnder(level(), x, z, feetY, 16);
        return Double.isNaN(y) ? null : new Vec3(x, y, z);
    }

    /**
     * The ground under a point, looked for from the boss's own height ({@link #ground}): where a warning zone, a spike or a
     * wall stands. The usual origin for a telegraph. Not for a zone under a creature: {@link #groundUnder}.
     */
    public Vec3 floor(Vec3 p) {
        return ground(p.x, p.z, getY());
    }

    /**
     * Turns the boss to a point and keeps its head there this tick: an attack's aim, fixed as it starts, which the target
     * moving no longer changes. Call it from onTick (every tick it should hold): it wins over the AI step's turn toward
     * the target, which comes before the attack's tick. In RECOVERY onTick no longer runs, and the boss turns back to its
     * target.
     */
    public void holdFacing(Vec3 p) {
        faceTowards(p);
        getLookControl().setLookAt(p.x, getEyeY(), p.z, 360f, 90f);
    }

    /** Position of an attack origin in front of the boss at a height fraction of its body. */
    public Vec3 front(double forward, double heightFraction) {
        Vec3 look = Vec3.directionFromRotation(0, getYRot());
        return position().add(look.scale(forward)).add(0, getBbHeight() * heightFraction, 0);
    }

    /** Ambient particles shown around the boss on the client. */
    protected ParticleOptions ambientParticle() { return null; }

    protected String moveAnimation() { return "walk"; }

    /**
     * Blend ticks between base animations: 5 for every boss (parts that spin freely spin in the renderer,
     * {@link #spinningBones()}, keyed by no clip, so no blend can turn them back the long way).
     */
    protected int animTransition() { return 5; }

    /**
     * Blend ticks of the "attack" controller into an attack clip. GeckoLib holds a new clip on its first frame for the
     * blend, then starts it, so an attack clip shows {@link #attackClipLead()} ticks behind the server.
     */
    protected int attackBlend() { return fullAnimationSet() ? ATTACK_BLEND : LEGACY_ATTACK_BLEND; }

    /**
     * The default {@link #attackBlend()} of a boss with the 2.0 set, whose clips are baked {@link #attackClipLead()} ticks
     * early, and of an unconverted boss, whose 1.x clips are not (they keep the 2 ticks they were made with).
     */
    public static final int ATTACK_BLEND = 4, LEGACY_ATTACK_BLEND = 2;

    /** {@link #animTransition()}: "main"'s blend ticks (the timings export, tests). */
    public final int mainBlendTicks() {
        return animTransition();
    }

    /** {@link #attackBlend()}: the "attack" controller's blend ticks (the timings export, tests). */
    public final int attackBlendTicks() {
        return attackBlend();
    }

    /**
     * "main"'s blend ticks out of a clip cut short (client): "main" takes over from the "attack" controller while the clip
     * {@code cutClip} was still short of its end ({@link #CUT_MARGIN}), for {@code next} (a scene, the stagger, or the loop
     * after an attack that ended early), or a scene cuts its own "stagger" short; it starts with the clip
     * {@code nextClip}. GeckoLib blends each Euler angle on its own from the frame last shown, and from a frame mid-swing
     * that path can sweep a long prop through the floor or the body where the clips' own keys never would; a shorter blend
     * pops instead. The length holds for that one blend; the next one has {@link #animTransition()} again. Default
     * {@link #animTransition()}: no boss blends otherwise.
     */
    public int cutBlendTicks(String cutClip, AnimState next, String nextClip) {
        return animTransition();
    }

    /**
     * An attack clip counts as played out when "main" takes over within this many ticks of its end (client; the clip's
     * content ends {@link #attackClipLead()} ticks before the clip, and a normal end arrives about a tick after it), so a
     * normal end never takes {@link #cutBlendTicks}. Exported to the timings of a boss that pops a cut clip
     * ({@code cutMargin}, next to {@code cutPops}): its art script checks the frames a normal end blends from by it.
     */
    public static final int CUT_MARGIN = 1;

    /**
     * Ticks an attack clip shows behind the server's attack (tools/art: the art scripts place every beat this much
     * earlier, so the impact pose lands on the server's impact tick). The trigger goes out a tick before the attack's
     * tick 0 ({@link #startAttack}) and arrives a tick later, so only the {@link #attackBlend()} is left.
     */
    public final int attackClipLead() {
        return attackBlend();
    }

    /**
     * Ticks a scene's or the stagger's clip shows behind the server at speed 1: the state arrives a tick later, then
     * "main" blends {@link #animTransition()} ticks into the clip's first frame. {@link #sceneTickOf} adds the speed.
     */
    public final int clipLag() {
        return animTransition() + 1;
    }

    /**
     * How fast a scene's clip plays: DEATH and TRANSITION fit their clip into the scene ({@code clipTicks / sceneTicks},
     * from 1 to {@link #MAX_SCENE_SPEED}), so the plain 80-tick death still shows the 140-tick clip's end; everything
     * else, INTRO included (its veterans' cut at 40 ticks is authored into the clip), plays at 1. GeckoLib multiplies the
     * time since the clip began by it, blend included, so it stays the same through the scene.
     */
    public static double sceneSpeed(BossScene s, double clipTicks, int sceneTicks) {
        if ((s != BossScene.DEATH && s != BossScene.TRANSITION) || clipTicks <= 0 || sceneTicks <= 0) return 1;
        return Mth.clamp(clipTicks / sceneTicks, 1, MAX_SCENE_SPEED);
    }

    /**
     * Length in ticks of the clip this boss plays for a scene: "death", the stage change into its stage
     * ({@link #transitionClip}), "intro".
     */
    public double sceneClipTicks(BossScene s) {
        return switch (s) {
            case DEATH -> BossAnimations.length(this, animationChain("death"));
            case TRANSITION -> BossAnimations.length(this, animationChain(transitionClip(phase())));
            case INTRO -> BossAnimations.length(this, animationChain("intro"));
            case NONE -> 0;
        };
    }

    /**
     * The speed of this boss's clip in scene {@code s} ({@link #sceneSpeed}), for the length it has or would have now. The
     * running scene's speed is worked out once and kept (it is fixed for the whole scene), so {@link #sceneTickOf} costs
     * a few sums: call it as often as a {@link #deathFx} needs.
     */
    public double sceneSpeed(BossScene s) {
        if (s != BossScene.DEATH && s != BossScene.TRANSITION) return 1;
        boolean running = s == scene();
        if (running && speedScene == s && speedPhase == phase() && speedLength == sceneLength()) return speedValue;
        double v = sceneSpeed(s, sceneClipTicks(s), sceneLengthFor(s));
        if (running) {
            speedScene = s;
            speedPhase = phase();
            speedLength = sceneLength();
            speedValue = v;
        }
        return v;
    }

    /** The running scene's clip speed ({@link #sceneSpeed(BossScene)}), kept with what it was worked out for. */
    private BossScene speedScene;
    private int speedPhase, speedLength;
    private double speedValue;

    /**
     * The speed a client plays a DEATH or TRANSITION clip at when its clip starts {@code elapsed} ticks into a scene of
     * {@code sceneTicks}: fitted into the time left ({@code clamp(clipTicks / ticksLeft, 1, MAX_SCENE_SPEED)}), so a player
     * who starts tracking the boss mid-scene (its clip restarts at frame 0 for them) still sees the clip's end before the
     * scene is over. Within {@link #LATE_JOIN_GRACE} ticks of the start it is exactly {@link #sceneSpeed}'s full-length
     * speed: a player there from the start sees what the server times its effects to ({@link #sceneTickOf}). The client
     * works it out once, as its clip starts, and keeps it for that clip (GeckoLib multiplies the time since the clip
     * began by it).
     */
    public static double joinSpeed(BossScene s, double clipTicks, int sceneTicks, long elapsed) {
        if (elapsed <= LATE_JOIN_GRACE) return sceneSpeed(s, clipTicks, sceneTicks);
        return sceneSpeed(s, clipTicks, (int) Math.max(1, sceneTicks - elapsed));
    }

    /** The game time the running scene started (synced), or 0 outside scenes. */
    public long sceneStart() {
        return inScene() ? entityData.get(SCENE_START) : 0;
    }

    /**
     * The scene tick on which the scene's clip shows its tick {@code clipTick}, counted as the scene counts: the DEATH by
     * {@code deathTime} (1 on its first tick), INTRO and TRANSITION from their start ({@link #onIntro}, {@link
     * #onPhaseChange}: a {@link #laterUnlessDead} of that many ticks). The state takes a tick to arrive, then "main"
     * blends {@link #animTransition()} ticks and plays the clip at {@link #sceneSpeed}: both the blend and the clip run
     * that much faster. Effects in step with a clip's beat ({@link #deathFx}, an intro shell) fire on it in every mode.
     */
    public int sceneTickOf(BossScene s, int clipTick) {
        return (int) Math.round(1 + (animTransition() + clipTick) / sceneSpeed(s));
    }

    /** Flying bosses skip the "pillar up" anti-cheese teleport and the AI's flying rule (they chase instead). */
    protected boolean canFlyToTarget() { return false; }

    /** Whether it is in flight now, so that a push throws it off no ground ({@link SafePush#flies}). Asked on the server. */
    public boolean flies() { return false; }

    /**
     * The AI's hiding rule ({@link BossAi}): the target has been out of sight for {@link BossAi#HIDDEN_TICKS} ticks within
     * {@link BossAi#HIDDEN_RANGE} blocks, and is still hidden now that the boss is free (no attack runs). By default the
     * boss teleports next to it ({@link #teleportNear}); a boss may break the cover instead ({@link #breakCover}, which
     * falls back to the teleport) or pull the target out, also with an attack of its own ({@link #startAttackInternal}).
     * Never called in a scene, while staggered, or for a creative or spectator target.
     *
     * @return true if it answered; false (no free spot to teleport to, say) has the rule ask again on its next check
     */
    protected boolean onTargetHidden(LivingEntity target) {
        return teleportNear(target);
    }

    /**
     * Whether an entity fights on this boss's side: the boss itself, its minions ({@link BossMinion}), and the
     * projectiles any of them own (a reflected arrow comes home as the boss's). Their damage is no evidence for the AI's
     * ranged rule and adds no poise, the projectile ward does not reflect their projectiles, a minion's damage never
     * reaches the boss ({@link #hurt}), and the boss's hits never reach its minions ({@link #hitArea}, {@link #hitTarget}).
     */
    public boolean isAlly(Entity e) {
        if (e == null) return false;
        if (e == this || isOwnMinion(e)) return true;
        return e instanceof net.minecraft.world.entity.projectile.Projectile p && p.getOwner() != null
                && (p.getOwner() == this || isOwnMinion(p.getOwner()));
    }

    /**
     * Opens the cover between this boss and its target: the blocks on the line from its eyes to the target's, at most
     * {@link BossAi#COVER_MAX_BLOCKS}, become air through its arena edits ({@link #arena()}), so all of it is restored
     * after the fight. If the cover is thicker or an edit is refused (protected blocks, claims, mob griefing or arena
     * changes off), it teleports next to the target instead ({@link #teleportNear}).
     *
     * @return true if it answered (the line is open, or the boss teleported), false if neither was possible
     */
    public boolean breakCover(LivingEntity target) {
        return BossAi.breakCover(this, target);
    }

    // ---- static helpers (unit-tested) --------------------------------------------------

    /** Max health for n players within range: base * (1 + perPlayer * (n - 1)). */
    public static double scaledHealth(double base, int players, double perPlayer) {
        return base * (1.0 + perPlayer * Math.max(0, players - 1));
    }

    /**
     * What a heal given as a share of max health counts: the max health without the per-player bonus (spec §4,
     * self-heals), {@code maxHealth / (1 + perPlayer x (players - 1))}; no player counts as one. A group's damage grows
     * only about x1.2 (the boss's hurt immunity), its health x(1 + perPlayer x (n - 1)), so a share of the full health
     * would cost a group more of its fight time than it costs one player: at 4 players under Standard about 1.33 times
     * (health x1.6 against damage x1.2, at +20 % per extra player since 2026-12-04; about twice at the old +50 %). The
     * gear multiplier, the preset's health and the Ascension tier's (B2a) stay in it: they are in the max health, and a
     * tier changes no health per player.
     */
    public static double healBase(double maxHealth, int players, double perPlayer) {
        return maxHealth / (1.0 + perPlayer * Math.max(0, players - 1));
    }

    /**
     * {@link #healBase(double, int, double)} for this boss now: its max health and the players its last scaling update
     * counted, at its tuning's health per player. The self-heals use it: the Astral Seraph's choir, the Ender Colossus's
     * crystals, the Sentinel Construct's self-repair (and the damage that breaks it off). A new boss self-heal given as a
     * share of max health uses it. Server side ({@link #tuning()}).
     * <p>
     * It is in attribute health points, as {@link #heal} and {@link #getMaxHealth()} are. Above the
     * {@link #ATTRIBUTE_CAP} the hurt divisor ({@code damageScale}) shrinks every hit by the same factor, so a share of
     * the attribute is the same share of the effective health: that is why it is not {@link #effectiveMaxHealth()}.
     * <p>
     * The count is not saved, so a new or reloaded boss has 1 until its first scaling update. That update runs at the
     * start of its first AI step ({@code customServerAiStep}, while it has not scaled), before {@link #passiveTick} and its
     * attacks in the same step; the Colossus's crystal upkeep runs in its {@code tick} after {@code super.tick()}, so after
     * it too. No heal sees that 1 while the boss's AI runs. A boss with its AI off (NoAI) does not scale on its own (only
     * through {@link #rescaleNow} or {@link #retune}), so its max health and this count stay those of its last update, or
     * the saved health and 1 after a reload.
     */
    public float healBase() {
        return (float) healBase(getMaxHealth(), scaledPlayers, tuning().perPlayer());
    }

    /**
     * Phase index for a health fraction: number of thresholds at or above the fraction. A fraction within
     * {@link #PHASE_EPSILON} above a threshold counts as reaching it: health set to exactly a threshold share
     * ({@code max * 0.6f}) divides back to an ulp above it for some maxima, which would otherwise never change stage.
     */
    public static int phaseFor(float fraction, float[] thresholds) {
        int p = 0;
        for (float t : thresholds) if (fraction <= t + PHASE_EPSILON) p++;
        return p;
    }

    /** Float slack in {@link #phaseFor}: far below one hit point of any boss, above float rounding. */
    public static final float PHASE_EPSILON = 1e-5f;

    // ---- setup ---------------------------------------------------------------------------

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PHASE, 0);
        b.define(ATTACKING, false);
        b.define(STAGGERED, false);
        b.define(SCENE, (byte) 0);
        b.define(SCENE_LENGTH, 0);
        b.define(SCENE_START, 0L);
        b.define(WARDED, false);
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

    /** A player's ally (a set ability's sentinel or image, armor.AbilityTargets.ally) is never a boss's target. */
    @Override
    public boolean canAttack(LivingEntity target) {
        return !com.celestialascent.armor.AbilityTargets.ally(target) && super.canAttack(target);
    }

    /** As {@link #canAttack}: whatever picks a player's ally (the hurt-by goal when an allied sentinel strikes), it is refused. */
    @Override
    public void setTarget(@org.jetbrains.annotations.Nullable LivingEntity target) {
        if (com.celestialascent.armor.AbilityTargets.ally(target)) return;
        super.setTarget(target);
    }

    public int phase() { return entityData.get(PHASE); }
    public boolean isAttacking() { return entityData.get(ATTACKING); }
    /**
     * The running scene ({@link BossScene}): INTRO when the boss appears, TRANSITION when it changes stage, DEATH while it
     * dies. In any scene it ignores damage that does not bypass invulnerability, stands still, does nothing else, and
     * its cooldowns wait. Synced: the client knows it too.
     */
    public BossScene scene() { return BossScene.byId(entityData.get(SCENE)); }
    public boolean inScene() { return scene() != BossScene.NONE; }
    /** True during a stage change's TRANSITION scene. */
    public boolean inTransition() { return scene() == BossScene.TRANSITION; }
    /**
     * The running scene's whole length in ticks, as it started: {@link #INTRO_TICKS} or {@link #INTRO_TICKS_SEEN},
     * {@link #transitionTicks} (70 or 30 for most stages), {@link #DEATH_TICKS} or {@link #DEATH_TICKS_PLAIN};
     * 0 outside scenes. Synced, so the client plays a DEATH or TRANSITION clip at the speed that fits it
     * ({@link #sceneSpeed}), though the config ({@code cinematicScenes}, server side) and a minor boss's plain scenes are
     * unknown there and no scene payload reaches a player out of range.
     */
    public int sceneLength() {
        return inScene() ? entityData.get(SCENE_LENGTH) : 0;
    }

    /**
     * How long a scene of this boss would last if it began now: the running one's {@link #sceneLength()}, else
     * INTRO {@link #INTRO_TICKS} (the veterans' cut is not known before it starts, and does not change the clip's
     * speed), TRANSITION and DEATH by the config and {@link #minorBoss()}. Server side (the config).
     * For a TRANSITION it answers the change into the current stage ({@link #phase()}): while one runs, that is the
     * stage it leads into.
     */
    public int sceneLengthFor(BossScene s) {
        if (scene() == s && sceneLength() > 0) return sceneLength();
        return switch (s) {
            case NONE -> 0;
            case INTRO -> scenesOn() ? INTRO_TICKS : 0;
            case TRANSITION -> transitionTicks(phase(), scenesOn());
            case DEATH -> scenesOn() ? DEATH_TICKS : DEATH_TICKS_PLAIN;
        };
    }

    /**
     * How long the TRANSITION into stage index {@code newPhase} lasts: {@link #TRANSITION_TICKS} with cinematic scenes,
     * {@link #TRANSITION_TICKS_PLAIN} without. A boss whose change into one stage is a scene of its own overrides it for that
     * stage (the First Ascendant's break into his ascended form). {@link #beginPhase}, {@link #sceneLengthFor} and the
     * load's clamp read it, and the timings file writes the lengths of a boss whose stages differ
     * ({@code transitionByStage}). Public for the tests, as {@link #cutBlendTicks}.
     */
    public int transitionTicks(int newPhase, boolean cinematic) {
        return cinematic ? TRANSITION_TICKS : TRANSITION_TICKS_PLAIN;
    }

    /** Ticks the running scene still lasts (DEATH: until removal), or 0. Server only. */
    public int sceneTicksLeft() {
        return switch (scene()) {
            case NONE -> 0;
            case DEATH -> Math.max(0, deathTicks - deathTime);
            default -> sceneTicks;
        };
    }

    /**
     * GameTest and screenshot hook: no intro for this boss. Before its first tick it never starts one; during one it
     * ends now. (A summon with {@code {IntroDone:1b}} does the same.)
     */
    public void skipIntro() {
        introDone = true;
        if (scene() == BossScene.INTRO) endScene();
    }

    /**
     * A minor boss (an add that joins another boss's fight, like the Ender Colossus's guards) plays no scenes: no
     * intro, the plain stage-change and death lengths ({@link #TRANSITION_TICKS_PLAIN}, {@link #DEATH_TICKS_PLAIN}),
     * no letterbox, title card or stage banner, so it never covers the main boss's. Saved ("MinorBoss"). B1's safety
     * net and gear scaling skip it ({@link #minorBoss()}); a boss that has already scaled rescales at once.
     */
    public void setMinorBoss(boolean minor) {
        minorBoss = minor;
        if (minor) skipIntro();
        if (scaledOnce) updateScaling();
    }

    /**
     * Whether this is a minor boss ({@link #setMinorBoss}). B1 (spec §2) skips it: the safety net meters the fight against
     * the main boss, and the gear scaling raises the main boss, so a minor boss has no minimum fight length
     * ({@link #minFightTicks} 0: its hits pass whole, nothing is recorded) and no gear multipliers (x1, nothing observed).
     * It keeps the rest of its type's tuning (the preset's and global health and damage, the health per player), the 8 %
     * per-hit cap and its poise.
     */
    public boolean minorBoss() { return minorBoss; }

    /** Whether this boss plays cinematic scenes: they are on in the config and it is no minor boss. */
    private boolean scenesOn() {
        return cinematicScenes() && !minorBoss;
    }

    /** Whether boss scenes are on ({@code fights.cinematicScenes}; the default before the config loads). */
    public static boolean cinematicScenes() {
        try {
            return ModConfig.CINEMATIC_SCENES.get();
        } catch (IllegalStateException notLoaded) {
            return ModConfig.CINEMATIC_SCENES.getDefault();
        }
    }

    /**
     * Ticks of a boss's INTRO: none without cinematic scenes, {@link #INTRO_TICKS_SEEN} when every player around has
     * defeated it before, else {@link #INTRO_TICKS}.
     */
    public static int introTicks(boolean cinematic, boolean allDefeated) {
        return !cinematic ? 0 : allDefeated ? INTRO_TICKS_SEEN : INTRO_TICKS;
    }
    /**
     * True while the boss is exhausted (staggered, {@link #STAGGER_TICKS}): after losing more than
     * {@link #POISE_SHARE} of its max health within {@link #POISE_WINDOW} ticks (at most once per
     * {@link #STAGGER_LOCKOUT} ticks), and after every ultimate that completes. It then starts nothing, stands still,
     * does not turn and takes {@link #STAGGER_DAMAGE} times the damage; its cooldowns and the hazards it placed
     * ({@link #passiveTick}) keep going, its own auras and ambient attacks ({@link #auraTick}) pause. Synced: true on the
     * client too.
     */
    public boolean isStaggered() { return entityData.get(STAGGERED); }
    /**
     * True while the projectile ward is up ({@link BossAi#raiseWard}): projectiles that hit the boss bounce back as its
     * own. Synced: the client draws the shell.
     */
    public boolean isWarded() { return entityData.get(WARDED); }
    void setWarded(boolean warded) { entityData.set(WARDED, warded); }
    /** The AI rules of this boss (spec 1.8). Server only: on the client it holds nothing. */
    public BossAi ai() { return ai; }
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

    /** Ticks until the combo may be picked again; its cooldown starts when it ends. Server only. */
    public int cooldownLeft(BossCombo c) { return comboCooldowns.getOrDefault(c.id, 0); }

    /** Ticks until the boss may pick its next attack (the global gap after an attack). Server only; a GameTest hook. */
    public int globalCooldownLeft() {
        return globalCooldown;
    }

    /**
     * Puts an attack's cooldown lane (its {@link BossAttack#baseId()}) on cooldown for that many ticks: a GameTest hook, and
     * the Void Sovereign's throne respite from tier IV (B2a).
     */
    public void setCooldown(BossAttack a, int ticks) { cooldowns.put(a.baseId(), ticks); }

    /**
     * GameTest hook: adds an attack to this boss's moveset (server side only: the client's animation controllers never
     * learn of it, so give it {@link BossAttack#noAnimation()}), checked like the boss's own ({@link BossAttack#validate}).
     */
    public void addAttack(BossAttack a) {
        a.validate();
        attacks.add(a);
    }

    /** GameTest hook: adds a combo to this boss's pool, so the AI may pick it; checked like the boss's own ({@link BossCombo#validate}). */
    public void addCombo(BossCombo c) {
        c.validate(this);
        combos.add(c);
    }

    /**
     * Whether the attack could be picked against this target now: off cooldown, in its phases (as {@link #phaseFor}
     * lists them: a threat from {@link #attackPhase()}, a defence from its real stage), range and check.
     */
    public boolean canStart(BossAttack a, LivingEntity target) {
        return startable(a, target, phaseFor(a));
    }

    /**
     * Whether the combo could be picked against this target now: off cooldown, in its phase and range, every link
     * allowed in the stage {@link #phaseFor(BossCombo)} gives the whole combo, and its first link could start on its own
     * in that stage (off cooldown, range and check). The later links' range and cooldown don't matter: once started, the
     * chain is committed.
     */
    public boolean canStart(BossCombo c, LivingEntity target) {
        int stage = phaseFor(c);
        return cooldownLeft(c) == 0 && c.usable(this, target, stage) && startable(c.link(0, this), target, stage);
    }

    /** Off cooldown and usable in that stage (its phases, range and check). */
    private boolean startable(BossAttack a, LivingEntity target, int stage) {
        return cooldownLeft(a) == 0 && a.usable(this, target, stage);
    }

    /**
     * The stage whose attack and combo lists the boss draws from (B2a spec §1, tier III's earlier moves): its own; from
     * tier III on the next one, never past its last ({@link AscensionTier#attackPhase}). Only the lists, and only for
     * threats ({@link #phaseFor}): an attack's own behaviour, the stage's auras, ambient hazards, minions, arena changes
     * and the gap after an attack follow its real stage ({@link #phase()}).
     */
    public int attackPhase() {
        return AscensionTier.attackPhase(phase(), phaseThresholds().length, activeTier());
    }

    /**
     * The stage an attack is gated by: a threat's is {@link #attackPhase()}, so tier III brings it one stage early; a
     * defence with a cooldown floor ({@link BossAttack#hasCooldownFloor}: a heal, a shield, an immunity) keeps its real
     * stage ({@link #phase()}) at every tier. Earlier moves bring threats forward, never defences, as the rage speeds
     * threats and leaves defences at their pace (coordinator decision after the tier bench, 2026-12-06: the Seraph's
     * crystal_choir, gained a stage early, stretched its tier V fight to 1.26 x its health factor, over the bench's 1.15).
     */
    public int phaseFor(BossAttack a) {
        return a.hasCooldownFloor() ? phase() : attackPhase();
    }

    /**
     * The stage a combo is gated by, as one unit: its real stage ({@link #phase()}) if any link is a defence with a
     * cooldown floor ({@link BossCombo#hasFlooredLink}), so a combo never brings a defence forward; else
     * {@link #attackPhase()}.
     */
    public int phaseFor(BossCombo c) {
        return c.hasFlooredLink(this) ? phase() : attackPhase();
    }

    public void setHome(BlockPos pos) { this.home = pos; }

    /**
     * Where the boss belongs: its altar or summoning block, else (spawned with /summon, or before 2.0) where it was on its
     * first tick. The anti-cheese rules pull it back there, and its arena edits stay within reach of it.
     */
    public BlockPos home() { return home != null ? home : blockPosition(); }

    /**
     * This boss's arena edits (spec 1.7): the only way it changes blocks. Every edit is restored after the fight (see
     * {@link ArenaEdits}).
     */
    public ArenaEdits arena() {
        if (arena == null) arena = new ArenaEdits(this);
        return arena;
    }

    /**
     * What this boss leaves standing in its arena, by tag (spikes, edit groups, hazards): what a burst finds and ends
     * ({@link BossArtifacts}).
     */
    public BossArtifacts artifacts() {
        if (artifacts == null) artifacts = new BossArtifacts(this);
        return artifacts;
    }

    private BossArtifacts artifacts;

    /** Models reach well past the hitbox (wings, halos, stage parts), so culling uses a larger box. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        float w = getBbWidth();
        return getBoundingBox().inflate(w * 0.8 + 1.5, getBbHeight() * 0.35 + 1, w * 0.8 + 1.5);
    }

    // ---- ticking ---------------------------------------------------------------------------

    /**
     * Before the AI step, so its rules see them: a boss without a home (spawned with /summon) takes the place it is at as
     * its home; a boss loaded in a scene switches off its walking and turning goals at once; and every
     * {@link ArenaEdits#HEARTBEAT} ticks, its first included, it tells its arena data it is loaded. Out here rather than
     * in the AI step, so all of it runs during scenes (and the DEATH scene) too.
     */
    /**
     * GameTest audit: {@code -Dcelestialascent.test.lateBoss=N} makes every boss start ticking N server ticks after it was
     * added, as a boss in a freshly loaded chunk can (the late-ticking boss of docs/bosses2/PHASE3.md), so a suite run
     * shows the tests that time a boss by the test's ticks. 0 (the default): off. Never in production: a stray
     * system property must not hold real bosses back.
     */
    private static final int LATE_START = net.neoforged.fml.loading.FMLLoader.isProduction() ? 0
            : Integer.getInteger("celestialascent.test.lateBoss", 0);
    /** Ticks this boss still waits ({@link #LATE_START}). */
    private int lateLeft = LATE_START;

    @Override
    public void tick() {
        if (lateLeft > 0 && !level().isClientSide) {
            lateLeft--;
            tickCount--; // the level counted this tick: as if it had not ticked at all
            return;
        }
        if (!level().isClientSide) {
            if (home == null) home = blockPosition();
            if (sceneResumed) {
                sceneResumed = false;
                updateControlFlags();
            }
            // The level counts tickCount up before it ticks the entity: 1 on the first tick.
            if (tickCount % ArenaEdits.HEARTBEAT == 1) arena().heartbeat();
            if (tickCount % 20 == 0) fx.prune();
        }
        super.tick();
        if (level().isClientSide) {
            ParticleOptions p = ambientParticle();
            if (p != null && random.nextInt(2) == 0) {
                level().addParticle(p, getRandomX(1.2), getRandomY(), getRandomZ(1.2), 0, 0.02, 0);
            }
        }
    }

    /**
     * Entity event: the boss blinks (a teleport) this tick. Sent to the clients tracking it right before the move, so the
     * next position they hear of is put down at once ({@link #lerpTo}) instead of glided to.
     */
    public static final byte BLINK_EVENT = 102;
    /** Entity event: the safety net held damage back; the clients show a short shimmer of the ward's shell. */
    public static final byte ABSORB_EVENT = 103;
    /** Client ticks a blink's flag waits for the position it announced, at most (the server sends a move every 3 ticks). */
    public static final int BLINK_WAIT = 10;

    /** Server: blinks announced so far (a GameTest hook). */
    private int blinks;
    /** Client: the tick a {@link #BLINK_EVENT} came, or -1: the next move it hears of snaps. */
    private int blinkAt = -1;

    /** How many blinks this boss has announced to its clients (server, a GameTest hook). */
    public int blinkCount() {
        return blinks;
    }

    /**
     * Tells the clients tracking this boss that its next move, to {@code to}, is a blink, so they put it there at once.
     * Every teleport of a boss calls it before moving ({@link #teleportTo} does): the hiding and home teleports, the
     * anti-cheese blink, the Void Sovereign's shadow step and Unmaking, the Ender Colossus's rifts; one by
     * {@code setPos} or {@code moveTo} calls it itself (the Leviathan's set-down at home). A move by walking, a dash or a
     * fall never does: those glide as vanilla's, however fast. A teleport that goes nowhere announces nothing
     * ({@link #blinkMoves}).
     */
    protected void announceBlink(Vec3 to) {
        if (level().isClientSide || !blinkMoves(position(), to)) return;
        blinks++;
        level().broadcastEntityEvent(this, BLINK_EVENT);
    }

    /**
     * Below this squared distance a teleport goes nowhere: vanilla's smallest move it sends to the clients
     * ({@code ServerEntity}'s position tolerance, about 0.003 blocks).
     */
    public static final double BLINK_MIN_MOVE_SQR = 7.6293945E-6F;

    /**
     * Whether a teleport from {@code from} to {@code to} is a blink worth announcing: it goes somewhere the clients will
     * hear of ({@link #BLINK_MIN_MOVE_SQR}). One to where the boss already is sends no move, so its flag would wait its
     * {@link #BLINK_WAIT} ticks for none and snap the next real move instead (a dash or a lunge right after it).
     */
    public static boolean blinkMoves(Vec3 from, Vec3 to) {
        return from.distanceToSqr(to) >= BLINK_MIN_MOVE_SQR;
    }

    /** A boss's every teleport is a blink ({@link #announceBlink}), unless it goes nowhere. */
    @Override
    public void teleportTo(double x, double y, double z) {
        announceBlink(new Vec3(x, y, z));
        super.teleportTo(x, y, z);
    }

    /**
     * Whether the client puts a boss at {@code to} at once rather than glide there: only a move announced as a blink
     * ({@code blinking}: a {@link #BLINK_EVENT} came and no move has used it), and only one that goes somewhere
     * ({@code to} is not the {@code target} it glides to already: a packet with only a new turn keeps the flag). A move
     * without the flag glides as vanilla's whatever its length: a dash or a fall seen in steps of three ticks (the
     * boss's update interval) is still one smooth slide.
     */
    public static boolean snapsOnLerp(boolean blinking, Vec3 target, Vec3 to) {
        return blinking && to.distanceToSqr(target) > 1e-8;
    }

    /** What a lerp does with the client's blink flag ({@link #blinkLerp}): whether it snaps, and the flag after it. */
    public record BlinkLerp(boolean snaps, int blinkAt) {}

    /**
     * The client's blink flag at a lerp toward {@code to}, the boss gliding to {@code target} so far. The flag
     * ({@code blinkAt}: the client tick a {@link #BLINK_EVENT} came, -1 for none) holds for {@link #BLINK_WAIT} ticks
     * ({@code now - blinkAt <= BLINK_WAIT}). The move it announced uses it up: that move snaps ({@link #snapsOnLerp}) and
     * the flag is -1. A packet with only a new turn keeps it for the move still to come. Once it is older than its wait,
     * the next lerp drops it and glides.
     */
    public static BlinkLerp blinkLerp(int blinkAt, int now, Vec3 target, Vec3 to) {
        boolean blinking = blinkAt >= 0 && now - blinkAt <= BLINK_WAIT;
        if (snapsOnLerp(blinking, target, to)) return new BlinkLerp(true, -1);
        return new BlinkLerp(false, blinking ? blinkAt : -1);
    }

    /**
     * The client's move toward a position the server sent. Vanilla glides a mob there over {@code steps} ticks (3 for a
     * teleport), so a boss that blinks 10 to 30 blocks streaks across the arena. A move announced as a blink
     * ({@link #snapsOnLerp}) puts it there now instead, its old positions too, so no frame draws it on the way (and its
     * walk animation sees no step); only its turn still eases in over one tick.
     */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (level().isClientSide) {
            BlinkLerp b = blinkLerp(blinkAt, tickCount, new Vec3(lerpTargetX(), lerpTargetY(), lerpTargetZ()), new Vec3(x, y, z));
            blinkAt = b.blinkAt();
            if (b.snaps()) {
                setPos(x, y, z);
                xo = xOld = x;
                yo = yOld = y;
                zo = zOld = z;
                steps = 1;
            }
        }
        super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!scaledOnce || tickCount % SCALING_EVERY == 0) updateScaling();
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (!introDone) beginIntro();

        int newPhase = phaseFor(getHealth() / getMaxHealth(), phaseThresholds());
        if (newPhase > phase()) beginPhase(newPhase);
        updateRage(); // health set some other way than a hit (a command) still starts it

        // Scenes: the one guard, before everything the boss does, so a scene pauses it all: its cooldowns (the global
        // one too), auras and ambient hazards, the stagger and poise, attacks and the anti-cheese rules. The goals
        // that walk or turn it are off (updateControlFlags). A scene of n ticks takes the n AI ticks from its start;
        // on the next one it ends and the boss acts again.
        if (inScene()) {
            if (sceneTicks > 0) {
                sceneTicks--;
                getNavigation().stop();
                if (sceneTicks % 10 == 0) sendSceneToNewcomers();
                return;
            }
            endScene();
        }
        cooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        comboCooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        LivingEntity target = getTarget();
        if (target != null && !target.isAlive()) target = null;
        // Its own auras and ambient attacks pause while it reels; the hazards it placed in the arena work on.
        if (!isStaggered()) auraTick(target);
        passiveTick(target);

        // Exhaustion: a staggered boss reels. It starts nothing, stands still and does not turn (updateControlFlags);
        // its cooldowns (the global one too) and the hazards it placed keep going, its auras wait (auraTick).
        if (staggerTicks > 0) {
            if (globalCooldown > 0) globalCooldown--;
            getNavigation().stop();
            if (--staggerTicks == 0) endStagger();
            return;
        }
        if (poiseBroken()) {
            stagger();
            return;
        }

        // AI rules (ranged cheese, flying targets, hiding): after the scene and stagger guards, so they wait in both.
        ai.tick(target);
        if (current != null) {
            if (target == null && !current.persists) {
                // A lost target (dead or gone) ends a targeted move at once. A persisting one (a channelled area move,
                // BossAttack.persists) runs on to its end without one: its zones hit whoever stands in them.
                endAttack(null);
            } else {
                // RECOVERY is the player's opening: the boss holds still even in a mobile attack and only turns toward
                // its target, its attack logic is over (current.tick), and no new attack starts until endAttack.
                // Without a target (a persisting attack's) it turns nowhere, and its callbacks get null.
                if (current.locksMovement || inRecovery()) getNavigation().stop();
                if (target != null) getLookControl().setLookAt(target, 30f, 30f);
                AttackRun ticking = run;
                current.tick(this, target, attackTick);
                // The attack's own logic may have ended it (abortAttack) or started another one, even itself again: a
                // new run then starts at its own tick 0.
                if (run == ticking) {
                    attackTick++;
                    // Its last active tick done (a recovery comes next, or its end): what its zones announced has struck.
                    if (inRecovery() && run.activeUntil == Long.MAX_VALUE) run.activeUntil = level().getGameTime() + 1;
                    if (attackTick >= current.duration()) endAttack(target);
                }
            }
        } else if (target != null && !ai.startPending(target)) {
            // An attack a rule asked for comes first when the boss is free; otherwise it picks one of its own.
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

    /**
     * Starts an attack right away for the boss's own rules (the AI rules' gap closer), past its cooldown, phase and
     * range. Unlike the test hook {@link #forceAttack} it refuses quietly: on the client, once removed, during a scene,
     * while dying or staggered, inside an ending attack's onEnd or without a target it starts nothing and returns false.
     * A running attack ends early first, and its onEnd runs: if that onEnd tries to start an attack, the end still
     * throws in development once it is done ({@link #refuseWhileEnding}), as every end does.
     */
    public boolean startAttackInternal(BossAttack a, LivingEntity target) {
        if (target == null || level().isClientSide() || isRemoved() || inScene() || isDeadOrDying() || isStaggered()
                || endingAttack) return false;
        if (current != null) endAttack(target);
        if (current != null) return false; // defensive: the running attack could not end
        globalCooldown = 0;
        startAttack(a, target, 0);
        return true;
    }

    /**
     * GameTest hook: starts any attack right away, even one that is not in this boss's moveset. Not during a scene (it
     * throws: skip the intro with {@link #skipIntro}, wait out a stage change), and not from an ending attack's onEnd
     * (see {@link #refuseWhileEnding}). The boss's own rules use {@link #startAttackInternal}.
     */
    public void forceAttack(BossAttack a, LivingEntity target) {
        if (refuseWhileEnding("forceAttack(" + a.id + ")")) return;
        refuseInScene("forceAttack(" + a.id + ")");
        if (current != null) endAttack(target);
        endStagger(); // a forced attack runs right away, also out of a stagger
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
     * boss's combos and one {@link BossCombo#validate} would refuse. Its links by id must be attacks of this boss
     * ({@link BossCombo#ofAttacks} takes any attacks).
     */
    public void forceCombo(BossCombo c, LivingEntity target) {
        for (int i = 0; i < c.size(); i++) {
            if (c.link(i, this) == null) throw new IllegalArgumentException(c + ": link " + i + " is no attack of " + bossId());
        }
        if (refuseWhileEnding("forceCombo(" + c.id + ")")) return;
        refuseInScene("forceCombo(" + c.id + ")");
        if (current != null) endAttack(target);
        endStagger();
        globalCooldown = 0;
        startCombo(c, target);
    }

    /**
     * An ending attack's onEnd cannot start another attack: the end would then go on and wipe it, or chain the old
     * combo into it (chain attacks in a {@link BossCombo} instead). Inside an onEnd the start is refused and logged;
     * in development the end throws once it is done, so the boss is left consistent either way.
     *
     * @return true if refused
     */
    private boolean refuseWhileEnding(String what) {
        if (!endingAttack) return false;
        refusedStart = what + " on " + bossId() + " from the onEnd of " + current.id
                + ": an ending attack cannot start another one (chain them in a combo)";
        LOGGER.warn(refusedStart);
        return true;
    }

    /** A forced attack cannot run during a scene: it would wait, frozen, until the scene ends. */
    private void refuseInScene(String what) {
        if (inScene()) throw new IllegalStateException(what + " on " + bossId() + " during its " + scene() + " scene");
    }

    /**
     * Starts a combo's first link; {@link #endAttack} starts the others. The combo's cooldown starts when it ends
     * ({@link #finishCombo}).
     */
    private void startCombo(BossCombo c, LivingEntity target) {
        combo = c;
        comboLink = 0;
        startAttack(c.link(0, this), target, 0);
    }

    /**
     * Starts an attack at attack tick {@code fromTick}: 0, or the impact tick for a chained link that skips its windup
     * (it then plays its "&lt;id&gt;_chain" animation, and its hit lands on its first tick).
     */
    private void startAttack(BossAttack a, LivingEntity target, int fromTick) {
        current = a;
        attackTick = fromTick;
        run = new AttackRun(++runs);
        impactGameTime = level().getGameTime() + 1 + a.impactTick() - fromTick;
        entityData.set(ATTACKING, true);
        if (a.animated) triggerAnim("attack", fromTick > 0 ? a.id + BossAttack.CHAIN_SUFFIX : a.id);
        a.onStart.run(this, target, fromTick);
    }

    /**
     * Cancels the running attack (a combo's current link included) as an early end, on whatever tick it is, even its
     * last: the combo ends with it, the attack's warning zones whose hit is still to come and its delayed hits
     * ({@link #later}) go, onEnd runs (with a target), its cooldown starts and the global cooldown follows. An
     * ultimate cut short does not exhaust the boss. Nothing happens when no attack runs, or inside the attack's onEnd.
     * Safe from the attack's own callbacks (onStart, onTick, a {@link #later} hit). Used by the stagger and every scene.
     */
    public void abortAttack() {
        if (current == null || endingAttack) return;
        finishCombo();
        endAttack(getTarget(), true);
    }

    /**
     * Inside an attack's onEnd: whether it ends early (aborted by a stagger or a scene, its target lost, another attack
     * forced over it), so its delayed hits ({@link #later}) are dropped; an effect that showed them stops with it, while
     * a finished attack's effects run out on their own. False outside an onEnd.
     */
    protected boolean attackEndedEarly() {
        return endingAttack && run != null && run.endedEarly;
    }

    /**
     * Ends the running attack, early if it has not reached its last tick (target lost and the attack does not
     * {@link BossAttack#persists()}, another attack forced over it).
     */
    private void endAttack(LivingEntity target) {
        endAttack(target, false);
    }

    /**
     * Ends the running attack: normally after its last tick, or early when {@code abort} is set or it has not reached
     * its last tick. A completed ultimate exhausts the boss (it staggers), and a combo never chains past it. A start
     * its onEnd tried is reported once the end is done ({@link #refuseWhileEnding}).
     */
    private void endAttack(LivingEntity target, boolean abort) {
        if (current == null || endingAttack) return;
        finishAttack(target, abort);
        String refused = refusedStart;
        refusedStart = null;
        if (refused != null && !FMLEnvironment.production) throw new IllegalStateException(refused);
    }

    private void finishAttack(LivingEntity target, boolean abort) {
        BossAttack ended = current;
        // Ended early (aborted, target lost, another attack forced, stage change): the hits still to come won't, so
        // their telegraphs go and its delayed hits (later) are dropped.
        boolean early = abort || attackTick < ended.duration();
        if (early) {
            run.endedEarly = true;
            discardTelegraphs(run);
            // Its animation goes with it, so it never plays on over what comes next (a new attack triggers its own).
            if (ended.animated) stopTriggeredAnim("attack", null);
        }
        discardChannels(run); // a channel (a breath's cone) ends with its attack, however it ends
        // onEnd runs on every end, also with the target lost (null): cleanup must not wait for a target.
        endingAttack = true;
        try {
            ended.onEnd.run(this, target, attackTick);
        } finally {
            endingAttack = false;
            // its effects (attackFx): cut short, they stop now (what they showed will not come); finished, they run out
            if (early) for (com.celestialascent.core.Fx2.Handle h : run.effects) h.stop();
            run.effects.clear();
        }
        // Its cooldown at the tuning's pace; in rage a threat's x0.8, a defence's (a floored cooldown) its own (B2a).
        cooldowns.put(ended.baseId(), cooldownAfter(ended));
        current = null;
        run = null;
        if (ended.ultimate && !early) {
            // Every ultimate that completes exhausts the boss, even within the poise lockout; nothing chains past it.
            finishCombo();
            stagger();
        } else if (combo != null && !early && target != null && comboLink + 1 < combo.size()) {
            // A combo goes on with its next link on this very tick, without the global cooldown, unless this link ended
            // early: then the combo ends here, and the links already done keep their delayed hits. Never without a
            // target: a persisting link that lost its own (and got no new one) ends the combo too.
            comboLink++;
            BossAttack next = combo.link(comboLink, this);
            startAttack(next, target, next.skipsWindupInChain() ? next.impactTick() : 0);
            return;
        }
        finishCombo();
        entityData.set(ATTACKING, false);
        // A clip baked earlier by the lead plays on that many ticks past the server's end, holding its last pose: stop it
        // with the attack, so "main" blends from that pose into the boss's walk or idle at once (no feet sliding under a
        // held pose when it walks off). A 1.x set's clips are not baked early and keep playing as they always did.
        if (ended.animated && !early && fullAnimationSet()) stopTriggeredAnim("attack", null);
        // The gap after an attack, at the tuning's attack pace (B1), x0.8 in rage (B2a; pacedGap's floor of 20 and its
        // shorter gaps stay): windups, active windows and scenes never change.
        globalCooldown = BossTuning.pacedGap(phase() >= 2 ? 6 : phase() == 1 ? 12 : 20, threatPace());
    }

    /**
     * The cooldown an attack starts as it ends ({@link #finishAttack}): at its tuning's attack pace; in rage a threat's at
     * {@link #threatPace()}, while a defence's (a floored cooldown, {@link BossAttack#hasCooldownFloor}: B1 decision 25)
     * keeps the tuning's pace ({@link AscensionTier#cooldownAfter}). Read from the cached {@link #tuning()}. The one
     * expression for it: a boss that sets an attack's cooldown from what its end would store (the Void Sovereign's throne
     * respite) reads it here, so the rage changes both.
     */
    protected int cooldownAfter(BossAttack a) {
        return AscensionTier.cooldownAfter(a, tuning().attackPace(), rage());
    }

    /** Ends the running combo, if any: its cooldown starts now, when it ends, whether it completed or was cut short. */
    private void finishCombo() {
        if (combo == null) return;
        comboCooldowns.put(combo.id, BossTuning.pacedGap(combo.cooldown, comboPace()));
        combo = null;
    }

    /**
     * The pace of its combo cooldowns: its threats' pace ({@link #threatPace()}: in rage x0.8); from tier III on, for a
     * boss whose attacks no stage gates (it has no earlier moves to gain), that pace x{@link AscensionTier#FALLBACK_COMBO_PACE}
     * instead (B2a spec §1).
     */
    private double comboPace() {
        double pace = threatPace();
        return activeTier().earlierMoves() && !stageGated() ? pace * AscensionTier.FALLBACK_COMBO_PACE : pace;
    }

    /**
     * Whether any of its threats (attacks and combos {@link #phaseFor} gates by {@link #attackPhase()}) is gated by stage:
     * a first stage above 0, or a last below its last stage. Its floored defences don't count: earlier moves never bring
     * them forward, so a boss gated only by them has no earlier moves to gain.
     */
    private boolean stageGated() {
        int last = phaseThresholds().length;
        for (BossAttack a : attacks) if (!a.hasCooldownFloor() && (a.minPhase > 0 || a.maxPhase < last)) return true;
        for (BossCombo c : combos) if (!c.hasFlooredLink(this) && c.minPhase > 0) return true;
        return false;
    }

    // ---- exhaustion (stagger) ------------------------------------------------------------------

    /** Records health this boss lost for its poise, as a share of its max health now (server). */
    private void recordPoise(float lost) {
        if (lost <= 0) return;
        float share = lost / getMaxHealth();
        long now = level().getGameTime();
        int slot = (int) Math.floorMod(now, (long) POISE_WINDOW);
        if (poiseTime[slot] != now) {
            poiseTime[slot] = now;
            poiseLost[slot] = 0;
        }
        poiseLost[slot] += share;
    }

    /**
     * Share of its max health (0 to 1) this boss lost in the last {@link #POISE_WINDOW} ticks, this one included, each
     * hit counted against the max health it had then. Server only.
     */
    public float poise() {
        long now = level().getGameTime();
        float sum = 0;
        for (int i = 0; i < POISE_WINDOW; i++) {
            if (now - poiseTime[i] < POISE_WINDOW) sum += poiseLost[i];
        }
        return sum;
    }

    /**
     * GameTest and showcase hook: adds {@code share} of its max health to the poise on this tick, as health lost to an
     * attacker would; the boss staggers on its next AI tick if that breaks the poise (and the lockout allows).
     */
    public void addPoise(float share) {
        recordPoise(share * getMaxHealth());
    }

    /** Forgets the poise (a new boss; a stage change starts it afresh). */
    private void clearPoise() {
        java.util.Arrays.fill(poiseTime, Long.MIN_VALUE / 2);
    }

    /**
     * Whether the poise exceeds {@link #POISE_SHARE} of max health and the last stagger lies far enough back, and not
     * while {@link #poiseLocked} holds; never in a scene (the AI step's scene guard comes first anyway).
     */
    private boolean poiseBroken() {
        return !isDeadOrDying() && !inScene() && !poiseLocked() && level().getGameTime() - lastStaggerTime >= STAGGER_LOCKOUT
                && poise() > POISE_SHARE;
    }

    /**
     * Whether its poise may not stagger it now: never, by default. A boss whose channelled move must not be staggered away
     * answers true while that move runs (the First Ascendant's Last Ascension, while it charges and strikes); its poise is
     * still recorded, and the stagger a completed ultimate brings ({@link #finishAttack}) still comes. Public for the
     * tests.
     */
    public boolean poiseLocked() {
        return false;
    }

    /**
     * Staggers the boss for {@link #STAGGER_TICKS}: aborts what runs ({@link #abortAttack}), drops its projectile ward,
     * stops it, stops a still playing attack animation (a completed ultimate's) so the "stagger" animation shows (the
     * main controller plays it from the synced state; the client falls back to "phase") and shows the "Exhausted" tag on
     * the boss bar. Poise can stagger it again only {@link #STAGGER_LOCKOUT} ticks later; damage while staggered does not
     * extend it. Never dead or in a scene.
     */
    private void stagger() {
        if (isDeadOrDying() || inScene()) return;
        lastStaggerTime = level().getGameTime();
        staggerTicks = STAGGER_TICKS;
        abortAttack();
        ai.interrupt(); // the ward drops: an exhausted boss is open to arrows too
        entityData.set(STAGGERED, true);
        getNavigation().stop();
        updateControlFlags();
        stopTriggeredAnim("attack", null);
        syncBar();
    }

    /**
     * Staggers the boss now, as a completed ultimate does: also within the poise lockout, which it starts again. For a
     * boss mechanic that breaks it (a channel interrupted by enough damage). It aborts the running attack, also when
     * called from that attack's own callbacks. Nothing while dying, in a scene or already staggered.
     */
    protected final void staggerNow() {
        if (isStaggered()) return;
        stagger();
    }

    /** Ends a running stagger (its time is up, a scene, a forced attack). */
    private void endStagger() {
        staggerTicks = 0;
        if (!isStaggered()) return;
        entityData.set(STAGGERED, false);
        updateControlFlags();
        syncBar();
    }

    /**
     * A staggered boss, and one in a scene, neither walks nor turns: the goals that move it or turn its head are
     * switched off (Mob.tick renews this every 5 ticks), and those running stop at once. A switched-off flag alone stops
     * a running goal only on the selector's next full tick (every other tick); one that ticks every tick in between
     * (RandomLookAroundGoal) would still turn the head to its spot on the scene's second tick, and the scene's body turn
     * would follow it (the intro facing flake).
     */
    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (isStaggered() || inScene()) {
            goalSelector.setControlFlag(Goal.Flag.MOVE, false);
            goalSelector.setControlFlag(Goal.Flag.LOOK, false);
            for (WrappedGoal g : goalSelector.getAvailableGoals()) {
                if (g.isRunning() && (g.getFlags().contains(Goal.Flag.MOVE) || g.getFlags().contains(Goal.Flag.LOOK))) g.stop();
            }
        }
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
        return ownedZone(t, color, ticks, false);
    }

    /**
     * A channel: the running attack's steady area while it lasts (a breath's cone, a storm's reach), shown at once for at
     * most {@code ticks}, and taken away the moment the attack ends, however it ends (normally, early, aborted, its target
     * lost, a stagger, a scene, the boss's death). Hit inside it from onTick ({@link #enemiesIn(Telegraph)}). Unlike a
     * steady hazard ({@link #telegraph(Telegraph, int, int)} with {@link Telegraph#steady()}), it never outlives its
     * attack. Only for the attack running now: from its onStart, onTick or onImpact, or a {@link #later} of that same
     * attack while it still runs. Asked between attacks, or from a later() of an attack that has ended (another one may
     * run by then), it would belong to a run that is over and never go: it fails in development and logs (null) in
     * production.
     */
    public WarningZone telegraphChannel(Telegraph t, int ticks) {
        if (current == null || currentRunOwner() != run) {
            String what = "telegraphChannel(" + t + ") on " + bossId() + (current == null ? " with no attack running"
                    : " from a later() of an attack that has ended (" + current.id + " runs now)");
            LOGGER.warn(what);
            if (!FMLEnvironment.production) throw new IllegalStateException(what);
            return null;
        }
        return ownedZone(t.isSteady() ? t : t.steady(), stageColor(), ticks, true);
    }

    /**
     * A zone of the boss's arena itself, with its own timing, that belongs to no attack (a pylon's zap warning shown
     * every few seconds, a hazard's pulse): an attack cut short meanwhile, even one running as it was shown, never takes
     * it along. It goes with the boss ({@link #remove}) or at the end of its life. Hit with {@link #laterUnlessDead}.
     */
    public WarningZone arenaZone(Telegraph t, int color, int ticks) {
        return ownedZone(t, color, ticks, false, null);
    }

    /**
     * Whether {@code pos} lies in the outline of one of this boss's warning zones ({@link #telegraph}, its channels,
     * {@link #arenaZone}), at any height ({@link Telegraph#containsFlat}: some blows strike a zone's whole column,
     * {@link #enemiesInColumn(Telegraph, double)}): one shown now, or one whose hit has come. A zone discards itself on its
     * impact tick, while its attack may go on striking in it (a charge down its line, a wave, a hit tried again, the
     * delayed hits of {@link #later}): it still counts until its attack's recovery begins (or the attack ends), and
     * {@code ticks} ticks past that or past its hit, whichever came later; one of no attack, {@code ticks} ticks past its
     * hit. Once its attack ended early, none (its hits never come), but a steady one, which outlives its attack as its hit
     * does (chain_lightning's next circle), {@code ticks} ticks past its hit. A query: a player's socket dodge asks it, as
     * no dodge works against what a warning zone announced (evolution.socket.ArmorPowers.inWarningZone); it may count a
     * zone a little too long (a sweep's part already passed, a steady one whose own strikes stop with its attack), never
     * too short.
     */
    public boolean zoneCovers(Vec3 pos, int ticks) {
        long now = level().getGameTime();
        for (OwnedZone o : telegraphs) if (!o.zone().isRemoved() && o.zone().telegraph().containsFlat(pos)) return true;
        for (ZoneHit z : zoneHits) if (now >= z.hitAt() && z.counts(now, ticks) && z.area().containsFlat(pos)) return true;
        return false;
    }

    /**
     * The number of the attack run whose part runs now (a {@link #later} part its attack's, even past the attack's end), or
     * 0 between attacks. Each run has its own. A query: a move that marks its target only once {@link #strike} returned true
     * tries a refused blow again on its next ticks, and a player's dodge of that blow counts for those tries too
     * (evolution.socket.ArmorPowers).
     */
    public int attackRun() {
        AttackRun owner = currentRunOwner();
        return owner == null ? 0 : owner.number;
    }

    /** How many attack runs it has started ({@link AttackRun#number}). */
    private int runs;

    private WarningZone ownedZone(Telegraph t, int color, int ticks, boolean channel) {
        return ownedZone(t, color, ticks, channel, currentRunOwner());
    }

    private WarningZone ownedZone(Telegraph t, int color, int ticks, boolean channel, AttackRun owner) {
        if (!(level() instanceof ServerLevel sl)) return null;
        if (t.needsDirection()) t = t.facing(getYRot());
        WarningZone zone = Fx.warn(sl, t, ticks, color);
        if (zone != null) {
            telegraphs.removeIf(o -> o.zone().isRemoved());
            long now = level().getGameTime();
            telegraphs.add(new OwnedZone(zone, owner, t.isSteady() ? now : now + zone.life(), channel));
            zoneHits.removeIf(z -> !z.counts(now, ZONE_HIT_RECORD));
            zoneHits.addLast(new ZoneHit(zone.telegraph(), now + zone.life(), owner, t.isSteady() && !channel));
        }
        return zone;
    }

    /**
     * The attack run that owns zones and delayed parts made now: inside a {@link #later} callback the run that scheduled
     * it (so a later inside a later stays its attack's, even past the attack's end), else the running attack's run, or
     * null between attacks.
     */
    private AttackRun currentRunOwner() {
        return laterOwner != null ? laterOwner : run;
    }

    /** The run of the {@link #later} callback running now, or null. */
    private AttackRun laterOwner;

    /**
     * Runs a delayed part of the running attack (a staggered hit) after {@code ticks}, unless that attack ended early
     * or the boss is dead or gone by then. Use it for every hit an owned zone shows, so a cancelled attack never hits
     * where its warning vanished; a call past the attack's normal end still runs. For what must happen even after an
     * early end (a steady hazard's damage, cleanup scheduled from onEnd) use {@link #laterUnlessDead}.
     *
     * <p>The owner travels with it: a later() (or a zone) made inside a later() callback belongs to the same attack run
     * as the outer one, even when the outer callback runs after its attack ended normally, so a chain of waves stops as
     * a whole when its attack is cut short.
     */
    public void later(int ticks, Runnable r) {
        if (!(level() instanceof ServerLevel sl)) return;
        AttackRun owner = currentRunOwner();
        Scheduler.later(sl, ticks, () -> {
            if (isRemoved() || !isAlive() || (owner != null && owner.endedEarly)) return;
            AttackRun outer = laterOwner;
            laterOwner = owner;
            try {
                r.run();
            } finally {
                laterOwner = outer;
            }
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
     * Runs {@code r} after {@code ticks} unless the boss is gone (removed) by then, even if it is dying: for what a
     * scene's clip needs to finish once begun, like an intro shell that still bursts when the boss is killed mid-intro
     * ({@link #onIntro}). Everything else goes through {@link #later} or {@link #laterUnlessDead}; never a bare
     * Scheduler.later, which no rule of the boss's can see.
     */
    public void laterUnlessRemoved(int ticks, Runnable r) {
        if (!(level() instanceof ServerLevel sl)) return;
        Scheduler.later(sl, ticks, () -> {
            if (!isRemoved()) r.run();
        });
    }

    /**
     * Removes this boss's warning zones: those of an attack run that ended early whose hit is still to come (a hit
     * that already landed, or a steady hazard already shown, stays; its channels go too), or with {@code of} null every
     * zone.
     */
    private void discardTelegraphs(AttackRun of) {
        long now = level().getGameTime();
        telegraphs.removeIf(o -> {
            if (o.zone().isRemoved()) return true;
            if (of != null && (o.run() != of || (o.hitAt() <= now && !o.channel()))) return false;
            o.zone().discard();
            return true;
        });
    }

    /** Removes the channels ({@link #telegraphChannel}) of an attack run, which end with it on every path. */
    private void discardChannels(AttackRun of) {
        if (of == null) return;
        telegraphs.removeIf(o -> {
            if (o.zone().isRemoved()) return true;
            if (o.run() != of || !o.channel()) return false;
            o.zone().discard();
            return true;
        });
    }

    /**
     * Game time the last stage change was complete on the server: the end of its TRANSITION scene (Stage Breaker), or a
     * long time ago.
     */
    private long stageChangedAt = Long.MIN_VALUE / 2;
    /** Set while a delayed hit scheduled by an ultimate lands (see {@link #asUltimate}). */
    private boolean ultimateHit;

    /**
     * Ticks since this boss's last stage change was complete, at the end of its TRANSITION scene, so Stage Breaker's
     * window opens when the boss can be hurt again (server). During a TRANSITION it still counts from the change
     * before. (The client's grow-in of the new stage's parts and the boss bar's flash go by the stage itself, so they
     * play during the transition.)
     */
    public long ticksSinceStageChange() {
        return level().getGameTime() - stageChangedAt;
    }

    /**
     * True while damage this boss deals belongs to its ultimate: the running attack is one and has not reached
     * RECOVERY (its work is done there, so other hits then, e.g. from an aura, are ordinary damage), or a delayed hit
     * of one lands. Damage in the ultimate's onEnd is ordinary too: onEnd counts as after the attack's work, also when
     * the ultimate is cut short.
     */
    public boolean dealingUltimate() {
        return ultimateHit || (current != null && current.ultimate && !inRecovery() && !endingAttack);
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

    /**
     * A stage change: the TRANSITION scene (it ends the running attack and a stagger), poise afresh (the stagger
     * lockout stays), "phase2" / "phase3", a shockwave that pushes everyone back without damage, then the boss's own
     * {@link #onPhaseChange} (visuals, arena; no damage, spec 1.6), its minions ({@link #minionsOnStageChange}: two for
     * stage 2, three for stage 3, at most {@link #maxMinions()} alive) and the new stage's name. The Stage Breaker window
     * opens when the scene ends.
     */
    private void beginPhase(int newPhase) {
        entityData.set(PHASE, newPhase);
        clearPoise();
        startScene(BossScene.TRANSITION, transitionTicks(newPhase, scenesOn()));
        playSound(SoundEvents.WITHER_SPAWN, 2.0f, 0.6f + 0.1f * newPhase);
        if (level() instanceof ServerLevel sl) stageBurst(sl);
        shockwave(SHOCKWAVE_RADIUS + getBbWidth() / 2, SHOCKWAVE_KNOCKBACK);
        onPhaseChange(newPhase);
        if (minionsOnStageChange()) summonMinions(STAGE_MINIONS[Math.min(newPhase, STAGE_MINIONS.length - 1)]);
        announceStage(newPhase);
    }

    /**
     * The stage change's burst, as its TRANSITION begins: low at its feet and in a ring just outside its body, so the body
     * stays in view under the title card (rule 4.6; two explosion emitters at its middle covered it for about 12 ticks).
     * Dust of the ground it stands on, kicked out along the ground, a ring of its stage colour, and the boom. A stand-in
     * until Fx 2.0 gives it real geometry.
     */
    protected void stageBurst(ServerLevel sl) {
        Vec3 c = position();
        double r = getBbWidth() / 2 + 0.8;
        net.minecraft.world.level.block.state.BlockState ground = sl.getBlockState(BlockPos.containing(c.x, c.y - 0.2, c.z));
        ParticleOptions dust = ground.isAir() || ground.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE
                ? null : new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground);
        int rgb = stageColor();
        ParticleOptions flash = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(
                ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), 2.0f);
        int n = 28 + (int) (r * 6);
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2 * k / n, dx = Math.cos(a), dz = Math.sin(a);
            sl.sendParticles(flash, c.x + dx * r, c.y + 0.2, c.z + dz * r, 1, 0.08, 0.04, 0.08, 0);
            if (dust == null) continue;
            sl.sendParticles(dust, c.x + dx * r, c.y + 0.1, c.z + dz * r, 2, 0.2, 0.05, 0.2, 0.1);
            // Count 0: one particle moving out along the ground (its speed the last argument).
            sl.sendParticles(dust, c.x + dx * r, c.y + 0.15, c.z + dz * r, 0, dx, 0.15, dz, 0.35);
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 0.7f);
    }

    // ---- scenes ------------------------------------------------------------------------------

    /**
     * The stage change's shockwave: pushes every living thing but bosses, the boss's allies (its minions) and spectators
     * within {@code radius} straight away from the boss, without damage. It sets the push instead of adding it, so it
     * never compounds with movement already under way (another push, a fall, a sprint). It never pushes a player off
     * solid ground into the void: a push that would land without ground under it is shortened until it lands on ground,
     * or only lifts ({@link SafePush#of}). Over ground it is the full push. Movement collides, so it never puts anyone
     * into a wall either.
     */
    private void shockwave(double radius, double strength) {
        Vec3 c = position();
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius),
                e -> e != this && !(e instanceof CelestialBoss) && !isAlly(e) && e.isAlive() && !e.isSpectator())) {
            if (e.position().distanceTo(c) > radius + e.getBbWidth()) continue;
            Vec3 away = new Vec3(e.getX() - c.x, 0, e.getZ() - c.z);
            away = away.lengthSqr() < 1e-6 ? Vec3.directionFromRotation(0, getYRot()) : away.normalize();
            e.setDeltaMovement(SafePush.of(e,
                    new Vec3(away.x * strength, Math.max(e.getDeltaMovement().y, 0.35 * strength), away.z * strength)));
            e.hasImpulse = true;
            e.hurtMarked = true;
        }
    }

    /**
     * The boss's first AI tick: its INTRO ({@link #introTicks}), which every player within {@link #SCENE_RADIUS} sees,
     * facing the nearest of them. None without cinematic scenes, after {@link #skipIntro}, or for a boss loaded from disk.
     */
    private void beginIntro() {
        introDone = true;
        List<Player> watching = level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(SCENE_RADIUS),
                p -> !p.isSpectator() && p.isAlive() && p.distanceToSqr(this) <= SCENE_RADIUS * SCENE_RADIUS);
        // A rush boss always plays the veterans' intro (B2b: each boss of a rush with its short intro).
        int ticks = introTicks(scenesOn(), inRush() || Progress.allDefeated(watching, bossId()));
        if (ticks <= 0) return;
        Player nearest = level().getNearestPlayer(this, SCENE_RADIUS);
        // holdFacing, not faceTowards: the look goals ticked just before this step and may have left a look target
        // (cooldown 2), which the look control, ticking after it, would turn the head to, and the scene the body after it.
        if (nearest != null) holdFacing(nearest.position());
        startScene(BossScene.INTRO, ticks);
        onIntro(ticks);
    }

    /**
     * Starts a scene of {@code ticks}: the running attack ends ({@link #abortAttack}: its pending warning zones and
     * delayed hits go), so does a stagger; the boss stops, its goals that walk or turn it are off, and the animation of
     * a cut attack or stagger gives way to the scene's (the main controller plays it). Players within
     * {@link #SCENE_RADIUS} get the letterbox and title card.
     */
    private void startScene(BossScene s, int ticks) {
        abortAttack();
        endStagger();
        ai.interrupt();
        entityData.set(SCENE, (byte) s.ordinal());
        entityData.set(SCENE_LENGTH, ticks);
        entityData.set(SCENE_START, level().getGameTime()); // with the length, in the same packet (late joiners)
        sceneTicks = ticks;
        getNavigation().stop();
        updateControlFlags();
        stopTriggeredAnim("attack", null);
        sceneViewers.clear();
        sendSceneToNewcomers();
    }

    /** INTRO or TRANSITION is over: the boss fights again. A stage change is complete now (Stage Breaker). */
    private void endScene() {
        BossScene was = scene();
        entityData.set(SCENE, (byte) BossScene.NONE.ordinal());
        entityData.set(SCENE_LENGTH, 0);
        sceneTicks = 0;
        sceneViewers.clear();
        updateControlFlags();
        if (was == BossScene.TRANSITION) stageChangedAt = level().getGameTime();
    }

    /**
     * Sends the running scene, with the time it has left, to a player within {@link #SCENE_RADIUS}: at its start, to a
     * player who starts seeing the boss during it, and every 10 ticks to players who came within range meanwhile
     * ({@link #sendSceneToNewcomers}). Nothing without cinematic scenes or for a minor boss (no overlay then), or to
     * mock players and clients without the mod.
     */
    private void sendScene(ServerPlayer p) {
        int left = sceneTicksLeft();
        if (left <= 0 || !seesScene(p)) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
                new BossScenePayload(getId(), bossId(), scene().ordinal(), phase(), left, activeTier().number));
        sceneViewers.add(p.getUUID());
    }

    /** The running scene to every player within range who does not have it yet. */
    private void sendSceneToNewcomers() {
        if (!(level() instanceof ServerLevel sl)) return;
        for (ServerPlayer p : sl.players()) {
            if (!sceneViewers.contains(p.getUUID())) sendScene(p);
        }
    }

    /** Whether this player sees the running scene's title card, which then takes the place of the stage banner. */
    private boolean seesScene(ServerPlayer p) {
        return inScene() && scenesOn() && p.level() == level() && p.distanceToSqr(this) <= SCENE_RADIUS * SCENE_RADIUS
                && p.connection != null && p.connection.hasChannel(BossScenePayload.TYPE);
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
        MutableComponent name = Component.empty().append(getDisplayName());
        finaleShown = finaleMarked();
        AscensionTier tier = activeTier();
        barTier = tier;
        if (finaleShown) name.append(Component.literal(" \u2726").withColor(stageColor())); // Modpack Finale (B1)
        if (tier != AscensionTier.I) name.append(Component.literal(" " + tier.roman()).withColor(stageColor())); // its tier (B2a)
        if (stage != null) name.append(Component.literal(" \u00B7 ").withColor(0xAAAAAA)).append(stage.copy().withColor(stageColor()));
        bossEvent.setName(name);
    }

    /**
     * Every player watching the boss bar sees the stage banner (client: BossBarOverlay), except those who see the
     * TRANSITION's title card instead (client: SceneOverlay). A minor boss shows no banner, only its bar's flash.
     */
    private void announceStage(int newPhase) {
        refreshBarName();
        for (ServerPlayer p : bossEvent.getPlayers()) sendStage(p, !minorBoss && !seesScene(p));
    }

    /**
     * Tells a client which boss its bar belongs to, the current stage, the exhaustion, the Finale star
     * ({@link #finaleMarked}), its tier and its rage, for the custom boss bar.
     */
    private void sendStage(ServerPlayer p, boolean announce) {
        if (p.connection == null || !p.connection.hasChannel(BossStagePayload.TYPE)) return; // mock players, vanilla clients
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
                new BossStagePayload(bossEvent.getId(), bossId(), phase(), stageColor(), announce, isStaggered(), finaleMarked(),
                        activeTier().number, rage()));
    }

    /** Sends the boss bar's state (stage, exhaustion, Finale star, tier, rage) again to everyone watching it, without the banner. */
    private void syncBar() {
        for (ServerPlayer p : bossEvent.getPlayers()) sendStage(p, false);
    }

    // ---- client: the ward's shell ----

    /** Client tick the ward last rose or dropped, and the last projectile bounced off it. */
    private int wardChangedTick = -1000, wardHitTick = -1000;
    /** Ticks the shell takes to appear and to fade, and a hit's flash to fade. */
    private static final float WARD_IN = 5, WARD_OUT = 7, WARD_FLASH = 8;
    /** Client tick the safety net last held damage back ({@link #ABSORB_EVENT}). */
    private int absorbTick = -1000;
    /** Ticks the safety net's shimmer takes to fade. */
    private static final float ABSORB_FADE = 10;

    /**
     * How much of the ward's shell shows (client): 0 to 1, easing in over {@link #WARD_IN} ticks as it rises and out
     * over {@link #WARD_OUT} ticks after it drops; at least the safety net's shimmer ({@link #absorbShimmer}).
     */
    public float wardShell(float partialTick) {
        float age = tickCount + partialTick - wardChangedTick;
        float ward;
        if (isWarded()) {
            float t = Mth.clamp(age / WARD_IN, 0, 1);
            ward = 1 - (1 - t) * (1 - t) * (1 - t);
        } else {
            float t = Mth.clamp(age / WARD_OUT, 0, 1);
            ward = (1 - t) * (1 - t);
        }
        return Math.max(ward, absorbShimmer(partialTick));
    }

    /** The ward's shell as a shimmer when the safety net held damage back (client): 0.55, fading to nothing. */
    public float absorbShimmer(float partialTick) {
        float t = Mth.clamp((tickCount + partialTick - absorbTick) / ABSORB_FADE, 0, 1);
        return 0.55f * (1 - t) * (1 - t);
    }

    /** 1 as a projectile bounces off the ward, fading to 0 over {@link #WARD_FLASH} ticks (client). */
    public float wardFlash(float partialTick) {
        float t = Mth.clamp((tickCount + partialTick - wardHitTick) / WARD_FLASH, 0, 1);
        return (1 - t) * (1 - t);
    }

    /** Ticks since the ward last rose or dropped (client). */
    public float wardAge(float partialTick) {
        return tickCount + partialTick - wardChangedTick;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == BossAi.WARD_HIT_EVENT) {
            wardHitTick = tickCount;
            return;
        }
        if (id == BLINK_EVENT) {
            blinkAt = tickCount;
            return;
        }
        if (id == ABSORB_EVENT) {
            absorbTick = tickCount;
            return;
        }
        super.handleEntityEvent(id);
    }

    // ---- client: the hurt flinch ----

    /** Ticks a hurt flinch lasts: it rises over {@link #FLINCH_RISE} ticks, then eases back to nothing. */
    public static final int FLINCH_TICKS = 8;
    public static final float FLINCH_RISE = 1.5f;
    /** Ticks from one flinch's start until a hit can start the next (hits in between do not restart it). */
    public static final int FLINCH_COOLDOWN = 10;

    /** Tick the last flinch started, or long ago. */
    private int flinchTick = Integer.MIN_VALUE / 2;
    /** Its lean, away from the hit: backwards (1: hit from the front; -1 from behind) and sideways (1: hit from its right). */
    private float flinchBack = 1, flinchSide;

    /** A hit's damage event (client): the hurt flinch starts, unless one started within {@link #FLINCH_COOLDOWN} ticks. */
    @Override
    public void handleDamageEvent(DamageSource src) {
        super.handleDamageEvent(src);
        startFlinch(src);
    }

    /**
     * Starts a flinch leaning away from where the hit came from (straight back without a source position). Not while
     * dying, and not within {@link #FLINCH_COOLDOWN} ticks of the last one. Client logic; harmless on the server.
     */
    private void startFlinch(DamageSource src) {
        if (isDeadOrDying() || tickCount - flinchTick < FLINCH_COOLDOWN) return;
        flinchTick = tickCount;
        flinchBack = 1;
        flinchSide = 0;
        Vec3 from = src.getSourcePosition();
        if (from == null) return;
        double dx = from.x - getX(), dz = from.z - getZ(), len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-3) return;
        dx /= len;
        dz /= len;
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        // Its forward is (-sin, cos), its right (-cos, -sin): a hit from in front pushes it back, from its right to its left.
        flinchBack = (float) (-Mth.sin(yaw) * dx + Mth.cos(yaw) * dz);
        flinchSide = (float) (-Mth.cos(yaw) * dx - Mth.sin(yaw) * dz);
    }

    /**
     * How far into its hurt flinch the boss is (client): 0 to 1 over {@link #FLINCH_TICKS} after a hit
     * ({@link #flinchCurve}), 0 otherwise and while dying. client.BossRenderer adds it to the "body" and "head" bones.
     */
    public float flinch(float partialTick) {
        if (isDeadOrDying() || scene() == BossScene.DEATH) return 0;
        return flinchCurve(tickCount + partialTick - flinchTick);
    }

    /**
     * The bones the flinch tilts (client.BossRenderer), from the trunk outwards: the first leans as the trunk (a few
     * degrees), each later one a little more on top (the head). Default "body" and "head". A model whose legs hang from
     * "body" names its upper-body bone instead (e.g. "torso"), so the feet stay planted. Missing bones are skipped.
     */
    public List<String> flinchBones() {
        return DEFAULT_FLINCH_BONES;
    }

    /**
     * A bone that spins freely about one of its own axes ({@code axis}, y unless given), {@code degreesPerTick} at
     * {@link #spinSpeed} 1 (client.HeadLookModel turns it, on top of whatever the clips set).
     *
     * <p>GeckoLib turns a bone Z·Y·X: its x rotation first, then y, then z. The spin is added to the named axis, so it
     * turns in the bone's own plane only where no rotation applied before it tilts that plane: about y, a bone whose
     * rest rotation has no x part (a z tilt is fine); about x, any bone; about z, an untilted bone. A bone tilted about x
     * and spun about y wobbles round the parent's y axis instead. <b>Recommended: keep a spinning bone untilted and tilt
     * its parent bone</b> (a bone of its own between them, if need be): then the default y spin turns in the tilted plane.
     */
    public record SpinningBone(String bone, float degreesPerTick, net.minecraft.core.Direction.Axis axis) {
        /** A bone spinning about its own y axis (the default). */
        public SpinningBone(String bone, float degreesPerTick) {
            this(bone, degreesPerTick, net.minecraft.core.Direction.Axis.Y);
        }
    }

    /**
     * Bones that spin on their own (client.HeadLookModel): none by default. Their turn is added after the animations,
     * per entity, from its own time, so it runs on unbroken through every clip, blend, scene and stagger. No clip keys
     * them: "main"'s blend would turn a part keyed in whole turns back the long way (why the bosses with spinning halos
     * once had {@link #animTransition()} 0; with their parts here they blend 5 like every boss), and an attack clip's
     * blend-in would do the same.
     */
    public List<SpinningBone> spinningBones() {
        return List.of();
    }

    /**
     * How fast {@link #spinningBones()} turn now, as a share of their own rates (client; {@code moving}: the boss walks
     * or flies). Changes ease in (client.HeadLookModel), so a stage may simply spin faster.
     */
    public float spinSpeed(boolean moving) {
        return 1f;
    }

    /**
     * Bones of its model the boss shows and hides by its own state (client.BossRenderer, after the stage parts): parts
     * that come and go in a fight, such as the Magma Titan's obsidian shell. Default none.
     */
    public List<String> toggledBones() {
        return List.of();
    }

    /**
     * Client: how far one of {@link #toggledBones()} shows now, 0 hidden, up to 1 at its full size (it grows in about its
     * pivot). Read once per render, from synced state.
     */
    public float boneShown(String bone, float partialTick) {
        return 1f;
    }

    /**
     * Client: a colour (0xRRGGBB) that client.BossRenderer multiplies into one of the boss's bones and its children, on the
     * model's pass and its glow layer's, or -1 for none: the default, every bone as its textures draw it. Read once per
     * bone and render, from synced state.
     */
    public int boneTint(String bone) {
        return -1;
    }

    private static final List<String> DEFAULT_FLINCH_BONES = List.of("body", "head");

    /** The flinch's lean backwards (-1 to 1; forwards when hit from behind), fixed when it starts. */
    public float flinchBack() {
        return flinchBack;
    }

    /** The flinch's lean to its left (-1 to 1; to its right when hit from its left), fixed when it starts. */
    public float flinchSide() {
        return flinchSide;
    }

    /**
     * The flinch's shape over its age in ticks: from 0 at the hit it snaps up (steepest at the start) and eases into 1 at
     * {@link #FLINCH_RISE}, then eases back to 0 at {@link #FLINCH_TICKS}, with no slope at the peak or at the end, so it
     * settles without a pop; 0 outside.
     */
    public static float flinchCurve(float age) {
        if (age <= 0 || age >= FLINCH_TICKS) return 0;
        if (age < FLINCH_RISE) {
            float t = 1 - age / FLINCH_RISE;
            return 1 - t * t;
        }
        float u = (age - FLINCH_RISE) / (FLINCH_TICKS - FLINCH_RISE);
        return 1 - u * u * (3 - 2 * u);
    }

    // ---- client: growth when evolving ----

    private int stageChangedTick = -1000;
    private int stageBefore;
    private int stageNow;

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(WARDED) && level().isClientSide) wardChangedTick = tickCount;
        if (key.equals(ATTACKING) && level().isClientSide && !isAttacking()) dropUnplayedAttackClip();
        if (key.equals(PHASE) && level().isClientSide) {
            stageBefore = tickCount > 5 ? stageNow : phase();
            stageNow = phase();
            if (tickCount > 5) stageChangedTick = tickCount;
        }
    }

    /**
     * Client, as an attack ends: an attack clip the boss did not get to play goes. GeckoLib animates the boss only while it
     * is drawn, so a trigger that came while it was off screen waits on the "attack" controller, and a 1.x set gets no stop
     * at a normal end: the finished attack would play over the idle the next time the boss is drawn. A boss drawn since the
     * last client tick keeps a clip that plays on past the end, as before (a converted boss's end has stopped it already).
     */
    private void dropUnplayedAttackClip() {
        AnimatableManager<CelestialBoss> manager = getAnimatableInstanceCache().getManagerForId(getId());
        if (tickCount - manager.getLastUpdateTime() > 1) manager.stopTriggeredAnimation("attack", null);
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

    /** How much bigger the boss is drawn with every stage ({@link #stageScale}): 8 %. */
    public static final float STAGE_GROWTH = 0.08f;

    /** The render scale the boss settles at in its stage ({@link #stageScale} once grown): for points on the model. */
    public float stageSize() {
        return 1 + STAGE_GROWTH * phase();
    }

    /** What a walker keeps of its velocity each tick on ordinary ground: the block's friction 0.6 times the air's 0.91. */
    public static final double GROUND_KEEP = 0.6 * 0.91;

    /**
     * The boss's steady walking speed on ordinary ground in a stage (phase 0, 1, 2), blocks a tick. Its move control
     * drives it at full speed ({@code BossChaseGoal}'s modifier 1), so vanilla's travel gives: its input is its speed
     * attribute s ({@code Mob.setSpeed} sets zza to it), times 0.98 ({@code LivingEntity.aiStep}); each tick the input
     * times s is added to its velocity, it moves by that, and {@link #GROUND_KEEP} of it is kept for the next tick. So it
     * settles at moving 0.98 s&sup2; / (1 - k) a tick (k = 0.546: an attribute of 0.24 walks 0.124 blocks a tick, 2.5 a
     * second). The walk clips' planted feet slide back at this speed, scaled by the stage's size (exported as the point
     * {@code walk_speed}; TitanAnimTests, StarsAnimTests and EmpireAnimTests measure it in game).
     */
    public double walkSpeed(int phase) {
        double s = getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * stageSpeed(phase);
        return 0.98 * s * s / (1 - GROUND_KEEP);
    }

    /** How much faster than its base speed the boss moves in a stage (phase 0, 1, 2): 1, unless it speeds up. */
    protected double stageSpeed(int phase) {
        return 1;
    }

    /**
     * The walk's points for the timings file, for a boss that walks: {@code walk_speed}, its steady walking speed in
     * each of its looks ({@link #lookStages()}: stages 1, 2 and 3; the First Ascendant's four realms and his ascended
     * form; model pixels a second: {@link #walkSpeed} times 16 times 20), and {@code stage_size}, the render scale of
     * each stage ({@link #stageSize}). The walk clips scale their strides by them, so planted feet stay planted at each
     * stage's size and speed (tools/art/animkit/rig.py, {@code stride}).
     */
    protected void exportWalk(BossTimings.Extras x) {
        double[] speed = new double[lookStages()];
        for (int p = 0; p < speed.length; p++) speed[p] = walkSpeed(p) * 320;
        x.point("walk_speed", speed);
        exportStageSize(x);
    }

    /** The point {@code stage_size}: the render scale of each stage ({@link #stageSize}), for the art scripts' checks. */
    protected void exportStageSize(BossTimings.Extras x) {
        x.point("stage_size", 1.0, 1.0 + STAGE_GROWTH, 1.0 + 2 * STAGE_GROWTH);
    }

    /** Render scale: the boss grows {@link #STAGE_GROWTH} per stage, easing into its new size over a second. */
    public float stageScale(float partialTick) {
        float to = stageSize(), from = 1 + STAGE_GROWTH * Math.max(0, phase() - 1);
        float t = Math.min(1, (tickCount + partialTick - stageChangedTick) / 20f);
        t = t * t * (3 - 2 * t);
        return from + (to - from) * t;
    }

    /**
     * Client: how much larger than its renderer's own the boss's shadow is drawn now (client.BossRenderer). 1 for every
     * boss: their stage growth leaves the shadow as it is. A boss that grows to another size altogether (the First
     * Ascendant's giant) follows its scale.
     */
    public float shadowScale(float partialTick) {
        return 1f;
    }

    /** Vanilla caps the max-health attribute at 1024; health beyond that becomes damage resistance. */
    public static final double ATTRIBUTE_CAP = 1024;

    /** Damage divisor for bosses whose effective health exceeds the attribute cap (1 otherwise). */
    public static double damageScaleFor(double effectiveMax) {
        return effectiveMax > ATTRIBUTE_CAP ? effectiveMax / ATTRIBUTE_CAP : 1.0;
    }

    /** True maximum health: base x tuning x gear x player scaling (may exceed the 1024 attribute cap). */
    public double effectiveMaxHealth() {
        return getMaxHealth() * damageScale;
    }

    /** How often (ticks) a boss rescales to the players around it, their gear and the config. */
    public static final int SCALING_EVERY = 100;
    /**
     * Players within this many blocks of a boss are its participants: they scale its health, and their gear counts. "Within"
     * is a box, not a sphere: the boss's bounding box grown by this much on every side ({@link #participants()}).
     */
    public static final double PARTICIPANT_RADIUS = 64;

    /**
     * The boss's difficulty values (B1 spec §1) at its Ascension tier (B2a spec §1): a {@link #retune} if one is set, else
     * the config's for this boss type, read again on every scaling update, so a changed config takes effect within
     * {@link #SCALING_EVERY} ticks; then its active tier multiplies their health and damage ({@link #configTuning}), so the
     * health scaling, {@link #damageFactor()} and every damage path see it. Cached: a hit only reads it.
     * <p>
     * Server side only. The config (COMMON) is not synced: a client would read its own file, so on a client this is
     * {@link BossTuning#DEFAULT}, never the client's config, and nothing a player sees may depend on it (what players see
     * of the scaling comes from the server: the health attribute, the boss bar).
     */
    public BossTuning tuning() {
        if (tuningOverride == null && level().isClientSide) return BossTuning.DEFAULT;
        if (tuning == null) tuning = configTuning();
        return tuning;
    }

    /**
     * What {@link #tuning()} holds until it is made again: the retune's values if one is set, else this boss type's from the
     * config (its own section is {@code bosses.<path of bossId()>}), then its {@link #activeTier()} on top
     * ({@link AscensionTier#apply}). The one place the tier is applied: on a scaling update, and on the first read after
     * its tier, its retune or a load changed (the field is cleared then), never per hit, since the tier's config lists are
     * validated on every read. Server side.
     */
    private BossTuning configTuning() {
        return activeTier().apply(tuningOverride != null ? tuningOverride : BossTuning.forBoss(bossId().getPath()));
    }

    /**
     * GameTest and bench hook: uses {@code t} instead of the config (null: the config again) and rescales at once. {@code t}
     * is B1's tuning: its Ascension tier still applies on top, so pass one without it (not {@code tuning().with...} of a boss
     * above tier I, which would count the tier twice).
     */
    public void retune(@org.jetbrains.annotations.Nullable BossTuning t) {
        tuningOverride = t;
        tuning = null; // made again with it at the next read (a client does not rescale)
        rescaleNow();
    }

    /**
     * GameTest hook: the scaling update now (players, gear, config), as the AI step does every {@link #SCALING_EVERY}
     * ticks. Server side; nothing on a client.
     */
    public void rescaleNow() {
        updateScaling();
    }

    /**
     * Players within {@link #PARTICIPANT_RADIUS} blocks, alive and no spectators (creative players count, as in 1.x, for
     * the health per player; their gear doesn't count, {@link #scaleToGear}). "Within" is a box around the boss: its
     * bounding box inflated by the radius on every side (an AABB inflate), so a player near a corner of that box, more
     * than 64 blocks away in a straight line, still counts.
     */
    public List<Player> participants() {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(PARTICIPANT_RADIUS), p -> !p.isSpectator() && p.isAlive());
    }

    /**
     * The multiplier on every hit of this boss and its helpers (B1 spec §1, §2): its tuning's damage (preset, global
     * option, its own section) times the gear scaling's damage multiplier. Its minions, the Ender Colossus's bullets, the
     * Sun Herald's sun fire, the Tide Titan's thrown tridents and the Void Sovereign's wraiths use it too: a new damage
     * path of a boss multiplies by it. The effects a hit leaves (Wither and the like, of a boss or a minion) keep their
     * vanilla level and length: the hit is scaled, never its effect.
     * Server side, as damage is ({@link #tuning()}; on a client the gear scaling is x1).
     */
    public double damageFactor() {
        return tuning().damage() * gearMult.damage();
    }

    /** The gear scaling's multipliers since the last scaling update (x1 without it). Server side. */
    public GearScaling.Multipliers gearMultipliers() {
        return gearMult;
    }

    /** A player's best gear ratios in this fight (the ratchet, before the referenceGear), or null if never seen. Server side. */
    public @org.jetbrains.annotations.Nullable GearScaling.Ratios gearBest(UUID player) {
        return gear.best(player);
    }

    private void updateScaling() {
        if (level().isClientSide) return; // the config and the health attribute are the server's (tuning())
        scaledOnce = true;
        tuning = configTuning(); // the config (or the retune) and the tier's values (the config's lists, its switch) read again
        BossTuning t = tuning();
        List<Player> around = participants();
        int players = Math.max(1, around.size());
        scaledPlayers = players;
        gearMult = scaleToGear(around, t);
        double effective = scaledHealth(baseMaxHealth() * t.health() * gearMult.health(), players, t.perPlayer());
        double attribute = Math.min(effective, ATTRIBUTE_CAP);
        AttributeInstance inst = getAttribute(Attributes.MAX_HEALTH);
        damageScale = (float) damageScaleFor(effective);
        if (inst != null && Math.abs(inst.getBaseValue() - attribute) > 0.5) {
            float fraction = getHealth() / getMaxHealth();
            inst.setBaseValue(attribute);
            setHealth((float) (fraction * attribute));
        }
        if (finaleMarked() != finaleShown || activeTier() != barTier) { // the preset or the tier (its switch) changed: rename, resend
            refreshBarName();
            refreshBarColor(); // the switch also turns a begun rage's red off (or back on)
            syncBar();
        }
        // showScaling first: with the switch off the notice must not mark the line as said
        if (t.showScaling() && notice.update(gearMult.health(), gearMult.damage())) announceScaling(around);
    }

    /**
     * Gear scaling (B1 spec §2): each participant's ratios to this boss's reference go into the ratchet, and the mean of
     * the present players' best becomes the multipliers. The ratios are the player's offense over the reference offense,
     * and its defense over the reference defense, both against the boss's typical hit at its tuning's damage (the preset,
     * the global option, its section), before any gear scaling, so the damage multiplier never feeds back into the ratio.
     * That hit is taken as the world's difficulty scales it, as vanilla does to a mob's hit on a player before armor
     * ({@link GearScore#difficultyHit(CelestialBoss, double)}). The ratchet holds the ratios before the boss's
     * referenceGear, which divides them when the mean is taken, each counted as at least 1 there ({@link GearScaling}).
     * <p>
     * Creative players are not scored (no ratchet entry, not in the mean), so a bystander's hotbar never raises the boss;
     * they still count for the health per player. A ratio that is not finite is never observed (GearScore.sane makes it
     * unlikely). None, and nothing observed, for a minor boss ({@link #minorBoss()}: the gear scaling raises the main
     * boss, not its adds), a boss without a reference row or with gear scaling off.
     */
    private GearScaling.Multipliers scaleToGear(List<Player> around, BossTuning t) {
        if (minorBoss || BossReference.row(bossId().getPath()) == null || t.gearScaling() <= 0) return GearScaling.Multipliers.NONE;
        List<UUID> present = new ArrayList<>();
        for (Player p : around) {
            if (p.isCreative()) continue; // participants() already leaves spectators out
            GearScaling.Ratios r = gearRatios(p);
            if (r != null) gear.observe(p.getUUID(), r);
            present.add(p.getUUID());
        }
        return gear.multipliers(present, t.gearScaling(), t.referenceGear());
    }

    /**
     * One player's gear ratios to this boss's reference row, before the boss's referenceGear: offense over the reference
     * offense, defense over the reference defense against the typical hit at this tuning's damage, as the world's
     * difficulty scales it. The one place that computes them: the gear scaling and {@code /celestialascent boss info} both
     * call it. Null without a reference row, or if a ratio is not finite (then it is never observed). Server side.
     */
    public @org.jetbrains.annotations.Nullable GearScaling.Ratios gearRatios(Player p) {
        BossReference.Row row = BossReference.row(bossId().getPath());
        if (row == null) return null;
        // the typical hit carries the preset's and the tier's damage: player and reference gear face the same hit, so the ratio stays meaningful
        double hit = GearScore.difficultyHit(this, row.typicalHit() * tuning().damage());
        double offense = GearScore.offense(p, this) / row.offense();
        double defense = GearScore.defense(p, this, hit) / GearScore.referenceDefense(row, hit);
        return Double.isFinite(offense) && Double.isFinite(defense) ? new GearScaling.Ratios(offense, defense) : null;
    }

    /**
     * The chat line to the participants (B1 spec §3; {@link ScalingNotice} decides when): "The Frost Titan adapts to your
     * gear: health x1.6, damage x1.3", in the boss's colour. Every participant gets it, creative players too: they count for
     * the health per player and see the fight, though their gear is not scored. The boss's name with its article and the
     * decimals are translated by each reader's client.
     */
    private void announceScaling(List<Player> around) {
        Component msg = Component.translatable("message.celestialascent.boss_adapts",
                Component.translatable("boss." + bossId().getNamespace() + "." + bossId().getPath() + ".the"),
                ScalingNotice.decimal(gearMult.health()), ScalingNotice.decimal(gearMult.damage())).withColor(stageColor());
        for (Player p : around) if (p instanceof ServerPlayer sp) sp.sendSystemMessage(msg);
    }

    /** Whether its boss bar shows the Modpack Finale star (B1 spec §3). */
    public boolean finaleMarked() {
        return tuning().preset() == Preset.FINALE;
    }

    /** The vanilla boss bar's name (GameTest hook). */
    public Component barName() {
        return bossEvent.getName();
    }

    // ---- Ascension tiers (B2a: boss/ascension) ----

    /** Its Ascension tier as set ({@link #setAscensionTier}): I unless a summoning block chose another. */
    public AscensionTier ascensionTier() {
        return ascensionTier;
    }

    /** The tier that acts: its own while tiers are on ({@code ascension.enabled}), else I. Read where a tier acts. */
    public AscensionTier activeTier() {
        return AscensionTier.enabled() ? ascensionTier : AscensionTier.I;
    }

    /**
     * Sets its tier: a summoning block, before the boss joins the level; GameTests; the bench. Its damage follows at once
     * (the next {@link #tuning()} read carries the tier), its health too if it has scaled (it rescales, keeping its health
     * fraction; else its first AI step scales it), its bar's name and state too.
     */
    public void setAscensionTier(@org.jetbrains.annotations.Nullable AscensionTier t) {
        ascensionTier = t == null ? AscensionTier.I : t;
        tuning = null;
        if (level().isClientSide) return;
        if (scaledOnce) updateScaling();
        refreshBarName();
        refreshBarColor(); // a begun rage acts (and shows) only at tier V
        syncBar();
    }

    /** Whether its rage is on: begun, and its tier still V (tiers on). */
    public boolean rage() {
        return rage && activeTier().rage();
    }

    /** The pace of its threats now: its tuning's attack pace, x0.8 in rage ({@link AscensionTier#threatPace}). */
    private double threatPace() {
        return AscensionTier.threatPace(tuning().attackPace(), rage());
    }

    /**
     * Its rage begins the first time its health is below {@link AscensionTier#RAGE_SHARE} at tier V: roar, red burst, red
     * bar. From a hit ({@link #actuallyHurt}) and every AI step; once begun, the first check ends it. The config's switch
     * ({@link #activeTier()}) is read last, so a boss below tier V never reads it here.
     */
    private void updateRage() {
        if (rage || !ascensionTier.rage() || level().isClientSide || isDeadOrDying()
                || getHealth() >= getMaxHealth() * AscensionTier.RAGE_SHARE || !activeTier().rage()) return;
        rage = true;
        refreshBarColor();
        if (level() instanceof ServerLevel sl) com.celestialascent.boss.ascension.Rage.start(this, sl);
        syncBar();
    }

    /** The vanilla boss bar's colour: its own ({@link #barColor()}), red in rage. */
    private void refreshBarColor() {
        bossEvent.setColor(rage() ? BossEvent.BossBarColor.RED : barColor());
    }

    /** The vanilla boss bar's colour now: its own, red in rage (a GameTest hook). */
    public BossEvent.BossBarColor barColorNow() {
        return bossEvent.getColor();
    }

    /**
     * The 1.x anti-cheese, made to respect attacks. Neither teleport ever cuts into a running attack, so the boss never
     * jumps away from its warning zones or out of its recovery (the player's opening):
     * <ul>
     *   <li>a boss more than {@link #HOME_LEASH} blocks from home goes back there once its attack is over, or after
     *       {@link #HOME_WAIT_MAX} ticks of waiting at the latest (the attack is then cut short);</li>
     *   <li>one that cannot reach its target (stuck more than 6 blocks away, or the target pillared up above it) for 160
     *       ticks between its attacks teleports next to it. Only time without an attack counts, so a chain of attacks
     *       held in place never arms it for the next opening.</li>
     * </ul>
     */
    private void antiCheese(LivingEntity target) {
        if (home != null && distanceToSqr(Vec3.atCenterOf(home)) > (double) HOME_LEASH * HOME_LEASH) {
            if (current != null && homeWait < HOME_WAIT_MAX) {
                homeWait++;
                return;
            }
            homeWait = 0;
            abortAttack();
            teleportTo(home.getX() + 0.5, home.getY() + 1, home.getZ() + 0.5);
            setTarget(null);
            return;
        }
        homeWait = 0;
        if (target == null || canFlyToTarget()) {
            unreachableTicks = 0;
            return;
        }
        if (current != null) return; // an attack holds the boss still on purpose: that is not being stuck
        boolean stuck = getNavigation().isDone() && distanceTo(target) > 6;
        boolean above = target.getY() - getY() > 4 && horizontalDistance(target) < 8;
        unreachableTicks = (stuck || above) ? unreachableTicks + 1 : 0;
        if (unreachableTicks > 160) {
            unreachableTicks = 0;
            // The anti-cheese keeps its old way out: with no free spot, the random one anyway.
            Vec3 near = randomSpotNear(target);
            Vec3 to = spotNear(target, near);
            blinkTo(to != null ? to : near);
        }
    }

    /**
     * Teleports the boss next to a target (the AI's hiding rule, the anti-cheese rule): to a random spot up to 2 blocks
     * from it at its height if the boss fits there, else to the first spot around it where the boss fits with ground
     * under it. Never into a wall: without a free spot it stays where it is. A puff of reverse-portal particles where it
     * was, and an enderman's teleport sound.
     *
     * @return true if it teleported
     */
    public boolean teleportNear(LivingEntity target) {
        Vec3 to = spotNear(target, randomSpotNear(target));
        if (to == null) return false;
        blinkTo(to);
        return true;
    }

    /** The teleport itself: particles where the boss was, the move, the sound; the hiding rule counts afresh. */
    private void blinkTo(Vec3 to) {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1, getZ(), 40, 0.6, 1, 0.6, 0.05);
        }
        teleportTo(to.x, to.y, to.z);
        getNavigation().stop();
        playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 0.6f);
        ai.teleported();
    }

    /** A random spot up to 2 blocks from the target, at its height. */
    private Vec3 randomSpotNear(LivingEntity target) {
        return target.position().add((random.nextDouble() - 0.5) * 4, 0, (random.nextDouble() - 0.5) * 4);
    }

    /** Where {@link #teleportNear} puts the boss: {@code near} if it fits there, else a free spot around the target, or null. */
    @org.jetbrains.annotations.Nullable
    private Vec3 spotNear(LivingEntity target, Vec3 near) {
        if (fitsAt(near, false)) return near;
        double away = getBbWidth() / 2 + target.getBbWidth() / 2 + 0.6;
        for (double r : new double[]{away, away + 1.5}) {
            for (int i = 0; i < 8; i++) {
                double a = Math.PI / 4 * i;
                for (int dy : new int[]{0, 1, -1}) {
                    Vec3 at = new Vec3(target.getX() + Math.cos(a) * r, Math.floor(target.getY()) + dy, target.getZ() + Math.sin(a) * r);
                    if (fitsAt(at, true)) return at;
                }
            }
        }
        return null;
    }

    /** Whether the boss's box is free at {@code at} (and, if asked, stands on something there). */
    private boolean fitsAt(Vec3 at, boolean needsGround) {
        AABB box = getDimensions(getPose()).makeBoundingBox(at);
        if (!level().noCollision(this, box)) return false;
        return !needsGround || !level().noCollision(this, box.move(0, -0.5, 0).setMaxY(box.minY));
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

    /** The share of its max health a single hit takes at most (one-shot weapons, exploits), a build's bonus on it included. */
    public static final float HIT_CAP = 0.08f;

    /**
     * Scales and caps damage (see below). In a scene, or dying, the boss ignores every damage that does not bypass
     * invulnerability, without a hurt sound. Its minions' damage (their hits, their projectiles) never reaches it. Only
     * damage with an attacker entity (a player, a projectile's or a pet's owner, owned TNT) counts toward its poise: lava,
     * fire and unowned magic never stagger it, nor do its allies ({@link #isAlly}: its own reflected arrow).
     * <p>
     * In this order: the 8 % per-hit cap here ({@link #HIT_CAP}), on the hit as dealt (before armor); armor, enchantments
     * and effects; the bonus of the attacker's build ({@link #withBuild}); the boss's own cut ({@link #reduceFinalDamage}:
     * the Astral Seraph's ward, the Magma Titan's shell); then the safety net's window on what is left
     * ({@link #paceDamage}). The last three are one step ({@link #finalDamage}), inside {@code super.hurt}. The poise and
     * the ranged rule count what the net held back too: a stagger stays possible under every preset, and the boss still
     * answers an archer whose arrows the net holds back.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        Entity source = src.getEntity();
        if (source != null && source != this && isAlly(source)) return false;
        boolean bypass = src.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!bypass) {
            if (inScene() || isDeadOrDying()) return false;
            // Weaknesses, resistances, Celestial Oil and Stage Breaker scale a player's melee hit before the cap.
            amount *= com.celestialascent.weapons.BossCounters.bossHit(this, src);
            // An exhausted boss takes more damage of every kind, also before the cap.
            if (isStaggered()) amount *= STAGGER_DAMAGE;
            // A single hit can never take more than 8% of max health (one-shot weapons, exploits).
            amount = Math.min(amount, getMaxHealth() * HIT_CAP * damageScale) / damageScale;
        }
        float before = getHealth();
        float outer = absorbedThisHit; // a hit dealt from within another (a damage listener's) keeps that one's count
        absorbedThisHit = 0;
        boolean hit = super.hurt(src, amount);
        float absorbed = absorbedThisHit;
        absorbedThisHit = outer;
        if (hit && !level().isClientSide) {
            float lost = Math.max(0, before - getHealth());
            Entity attacker = src.getEntity();
            // The AI step staggers the boss when its poise breaks; what the safety net held back counts too, so a stagger
            // stays possible under every preset. An ally's damage (its own reflected arrow) adds none.
            if (attacker != null && !isAlly(attacker)) recordPoise(lost + absorbed);
            // The ranged rule: how the boss is attacked, so the hit as dealt (an archer the net holds back still shoots).
            ai.recordDamage(src, lost + absorbed);
        }
        return hit;
    }

    /**
     * Credits a player's loot share where the hit takes the health, once per hit: LivingEntity.hurt calls this, then
     * checks for death and calls {@link #die}, which fixes the loot recipients, so the killing blow's share counts. The
     * health actually lost: after armor, absorption and the damage events (the safety net's cut included: it runs in
     * {@code super.actuallyHurt}, before the health is set), in attribute points (the damage scale already divided the
     * hit in {@link #hurt}). Nothing for a hit that never gets here (a scene, invulnerability, a cancelled event).
     * <p>
     * The safety net's window records the same health lost, as a share of max health ({@link #paceDamage}).
     */
    @Override
    protected void actuallyHurt(DamageSource src, float amount) {
        float before = getHealth();
        super.actuallyHurt(src, amount);
        if (level().isClientSide) return;
        updateRage();
        float lost = Math.max(0, before - getHealth());
        if (paced(src)) pace.record(level().getGameTime(), lost / getMaxHealth());
        if (src.getEntity() instanceof Player p) creditShare(p.getUUID(), lost);
    }

    /**
     * Whether the safety net meters this damage: everything that goes through {@link #hurt} (players, their pets,
     * turrets, magic, damage over time, the environment), but never damage that bypasses invulnerability (/kill, the
     * void), which is neither held back nor recorded, nothing in a scene (it can't be hurt then anyway), and nothing on
     * a minor boss ({@link #minorBoss()}).
     */
    private boolean paced(DamageSource src) {
        return !minorBoss && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !inScene();
    }

    /**
     * The minimum fight length in ticks (B1 spec §2): its reference target length times its tuning's minFightShare; 0 (no
     * safety net) for a minor boss ({@link #minorBoss()}: the net meters the fight against the main boss), without a
     * reference row or without a share.
     */
    public int minFightTicks() {
        if (minorBoss) return 0;
        BossReference.Row row = BossReference.row(bossId().getPath());
        return row == null ? 0 : FightPace.minFightTicks(row.targetTicks(), tuning().minFightShare());
    }

    /** The share of its max health it may lose per {@link FightPace#WINDOW} ticks; infinite without a safety net. */
    public double paceWindowShare() {
        return FightPace.windowShare(minFightTicks());
    }

    /** The share of its max health it lost in the current window, damage the net doesn't meter left out (server). */
    public float paceLost() {
        return pace.lostIn(level().getGameTime());
    }

    /**
     * A hit's final damage step (B1 spec §2), called by {@link com.celestialascent.boss.difficulty.SafetyNet} at the
     * lowest priority of {@code LivingDamageEvent.Pre}, after the 8 % per-hit cap ({@link #hurt}), armor, enchantments,
     * effects and the other listeners: first the bonus of the attacker's build ({@link #withBuild}), then the boss's own
     * cut ({@link #reduceFinalDamage}), then the safety net's window on what is left ({@link #paceDamage}). One method, so
     * the order is structural, never a matter of how listeners were registered: a shell takes every whole hit, its bonus
     * included, and the net meters what the boss would really lose. Server side; a client's damage passes unchanged.
     *
     * @return the health the boss loses (before absorption)
     */
    public float finalDamage(DamageSource src, float damage) {
        return level().isClientSide ? damage : paceDamage(src, reduceFinalDamage(src, withBuild(src, damage)));
    }

    /**
     * A hit's final damage with the bonus of its player's build (perks, socket powers; ruling B.29): times
     * {@link Build#bossFactor}, so a build takes at most 1.30 times the health of the same hit without it. Not in
     * {@link #hurt}: armor takes a smaller share off a bigger hit, so before it the same factor took up to 1.46 times. The
     * bonus lifts a hit to at most {@link #HIT_CAP} of the max health, and never lowers one that is above that already
     * (another mod's listener).
     * <p>
     * The factor is still the swing's here: its marks (main target, crit, charge) stand for the tick, and its counters
     * (Focus, Armorbreaker) move only once a hit has landed. In the hurt cooldown vanilla compares the hits without the
     * bonus, which counts on the difference that lands.
     */
    private float withBuild(DamageSource src, float damage) {
        float factor = Build.bossFactor(this, src);
        if (factor == 1 || !(damage > 0)) return damage;
        return Math.max(damage, Math.min(damage * factor, getMaxHealth() * HIT_CAP));
    }

    /**
     * The boss's own cut of a hit's final damage (after armor, enchantments and effects, before the safety net): what a
     * shield, ward or shell of this boss takes away. None by default. Runs once per hit, server side, from
     * {@link #finalDamage}; a cut with side effects (a shell losing health) may rely on that.
     */
    protected float reduceFinalDamage(DamageSource src, float damage) {
        return damage;
    }

    /**
     * The safety net (B1 spec §2), from {@link #finalDamage} with a hit's final damage after the boss's own cut: cut
     * to what the window still allows. The part held back counts toward the poise ({@link #hurt}) and shows as a shimmer.
     * Never for damage the net doesn't meter ({@link #paced}), nor without a minimum fight length.
     */
    public float paceDamage(DamageSource src, float damage) {
        if (!(damage > 0) || level().isClientSide || !paced(src)) return damage;
        double share = paceWindowShare();
        if (Double.isInfinite(share)) return damage;
        float allowed = pace.allowed(level().getGameTime(), share) * getMaxHealth();
        if (damage <= allowed) return damage;
        absorbedThisHit += damage - allowed;
        netHeld += (damage - allowed) / getMaxHealth();
        shimmer();
        return allowed;
    }

    /** GameTest hook: how often the boss shimmered because the safety net held damage back. */
    public int absorbShimmers() {
        return absorbShimmers;
    }

    /**
     * Everything the safety net has held back from this boss so far, as shares of its max health, each hit's part counted
     * against the max health it had then (as the window counts). Not saved. For GameTests and the fight bench, and for a
     * counterplay that counts damage as the poise does: the Sentinel's repair break adds what was held back since the
     * repair began (SentinelConstruct.repairTaken).
     */
    public double netHeld() {
        return netHeld;
    }

    /**
     * The safety net's shimmer: a short flash of the ward's shell on the clients ({@link #ABSORB_EVENT},
     * {@link #absorbShimmer}) and a soft chime, at most every {@link FightPace#SHIMMER_EVERY} ticks. Server side.
     */
    private void shimmer() {
        long now = level().getGameTime();
        if (now - lastShimmerTime < FightPace.SHIMMER_EVERY) return;
        lastShimmerTime = now;
        absorbShimmers++;
        level().broadcastEntityEvent(this, ABSORB_EVENT);
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.6f, 1.4f);
    }

    /**
     * Applies scaled boss damage and its knockback to everything {@link #enemiesIn(Vec3, double)} finds within radius of
     * center: never bosses, its allies (its minions), spectators or creative players, and measured the same way. The
     * push away from the center (0.35 of it up) comes on top of the hit's own knockback, and the two together are made
     * safe ({@link SafePush#of}): never into the void, lava, fire or onto magma.
     */
    public void hitArea(Vec3 center, double radius, float damage, double knockback) {
        for (LivingEntity e : enemiesIn(center, radius)) {
            hitTarget(e, damage);
            if (knockback > 0) {
                Vec3 push = e.position().subtract(center).normalize().scale(knockback);
                e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(push.x, 0.35 * knockback, push.z)));
                e.hasImpulse = true;
                e.hurtMarked = true;
            }
        }
    }

    /**
     * Scaled boss damage ({@link #damageFactor()}) to one target; never to an ally (its minions). {@link #strike}
     * without its answer: a move that marks targets as struck uses strike.
     */
    public void hitTarget(LivingEntity e, float damage) {
        strike(e, damage);
    }

    /**
     * {@link #hitTarget}, telling whether the hit landed: scaled boss damage ({@link #damageFactor()}) to one
     * target, never to an ally, and true when the target's {@code hurt} took it. A hit stronger than the one that started
     * the target's damage immunity lands for the difference, and counts: true.
     * <p>
     * A hit blocked by a shield counts as landed: true, though it takes no health. Blocking is counterplay, and every
     * retry would cost the shield durability again. The target's own {@code hurt} tells: when its shield blocks the
     * hit (after NeoForge's {@code LivingShieldBlockEvent} has had its say), vanilla calls {@link #blockedByShield} on
     * the attacker. That comes before the damage immunity is checked, so a block within the immunity counts too (the
     * shield took it). A check before the hit ({@code isDamageSourceBlocked}) would also say true for a raised shield
     * that the hit never reaches. False, with no damage dealt, when:
     * <ul>
     * <li>the target's damage immunity swallowed it whole: a hit at least as strong in its last 10 ticks (vanilla's
     *     immunity after every hit);</li>
     * <li>the target cannot be hurt now: a player's spawn invulnerability (its first 60 ticks after joining or
     *     respawning) or one changing dimension, a creative or spectator player, peaceful difficulty for a player, a dead
     *     target, or a mod cancelling the damage. A raised shield changes nothing here: the hit never reaches it;</li>
     * <li>the target is an ally ({@link #isAlly}: itself, its minions); nothing happens.</li>
     * </ul>
     * A move that hits each target once marks a target struck only when strike returns true, so a swallowed hit is tried
     * again while the target is still in reach (marked anyway, it would never be retried):
     * <pre>{@code
     * if (!struck.contains(e.getUUID()) && strike(e, DAMAGE)) struck.add(e.getUUID());
     * }</pre>
     *
     * @return whether the hit landed ({@code hurt} returned true) or a shield blocked it
     */
    public boolean strike(LivingEntity e, float damage) {
        return strike(e, damage, false);
    }

    /**
     * {@link #strike} for a blow the boss announced though its target stands in no zone's outline: the Void Sovereign's
     * chains show a ring and yank whoever is beyond it. No player's dodge works against it, as none works in a zone
     * ({@link #announced}, which evolution.socket.ArmorPowers asks); else it is strike's blow, with its answer. Its mark names
     * the target, not the blow: a plain {@link #strike} at the same target from inside it (a listener's) counts as announced too.
     */
    public boolean strikeAnnounced(LivingEntity e, float damage) {
        LivingEntity outer = announcedTo;
        announcedTo = e;
        try {
            return strike(e, damage);
        } finally {
            announcedTo = outer;
        }
    }

    /** Whether the blow this boss deals {@code e} right now is one it announced ({@link #strikeAnnounced}). A query. */
    public boolean announced(LivingEntity e) {
        return announcedTo == e;
    }

    /** The target of the {@link #strikeAnnounced} running now, or null. */
    private LivingEntity announcedTo;

    /**
     * {@link #strike} for a hazard: the boss's {@link BossHazardDamage} instead of {@code mob_attack}, which no shield
     * blocks and which knocks nobody back. For area and environmental hazards, never for a directed blow:
     * <ul>
     * <li>burns, streams, pools, fire patches and every damage over time (an aura, a field that pulses);</li>
     * <li>what falls from above (rain, globs, meteors, strikes from the sky, a pillar coming down) or rises from below (a
     *     geyser, a pillar, the ground caving in);</li>
     * <li>an expanding nova or ring that is aimed at no one.</li>
     * </ul>
     * A blow stays a {@link #strike}: melee, charges, thrown or shot projectiles, beams aimed at a player, a shockwave from
     * the boss (a slam round it). Those a raised shield facing the boss blocks, and they knock back away from it. A push a
     * hazard gives on purpose (a geyser's lift, a meteor's throw out of its circle) is the move's own, as before. Same
     * answer as strike: true when the hit landed (a hazard is never blocked), false when swallowed or refused.
     */
    public boolean strikeHazard(LivingEntity e, float damage) {
        return strike(e, damage, true);
    }

    /**
     * {@link #strike} ({@code hazard} false: {@code mob_attack}, a blow) or {@link #strikeHazard} ({@code hazard} true:
     * {@link BossHazardDamage}). The one way a boss's hit is dealt: a boss that must see every hit (a counter, its own
     * cooldown rule) overrides this one.
     */
    public boolean strike(LivingEntity e, float damage, boolean hazard) {
        if (isAlly(e)) return false;
        LivingEntity outerTarget = striking;
        boolean outerBlocked = strikeBlocked;
        striking = e;
        strikeBlocked = false;
        try {
            DamageSource src = hazard ? BossHazardDamage.of(this) : damageSources().mobAttack(this);
            boolean landed = e.hurt(src, (float) (damage * damageFactor()));
            return landed || strikeBlocked;
        } finally {
            // Restored, not cleared: something the hit sets off (a death, a damage event) may strike again in between.
            striking = outerTarget;
            strikeBlocked = outerBlocked;
        }
    }

    /** The target {@link #strike} is hitting while its {@code hurt} runs, or null. */
    private LivingEntity striking;
    /** Whether that target's shield blocked the hit ({@link #blockedByShield}). */
    private boolean strikeBlocked;

    /**
     * Vanilla calls this on the attacker from inside the defender's {@code hurt} when the defender's shield blocks a
     * melee hit (not a projectile): after NeoForge's {@code LivingShieldBlockEvent} decided the block, before the damage
     * immunity is checked. Vanilla still knocks the defender back; {@link #strike} notes the block to count the hit as
     * landed.
     */
    @Override
    protected void blockedByShield(LivingEntity defender) {
        super.blockedByShield(defender);
        if (defender == striking) strikeBlocked = true;
    }

    // ---- death, loot, progression ----------------------------------------------------------

    /**
     * A boss that leaves the level (killed, discarded, unloaded) takes its warning zones with it. One removed for good
     * restores its arena edits right away: at the end of its DEATH scene (after the loot, {@link #tickDeath}), or when it
     * is discarded; its minions are discarded with it. A chunk unload never comes here (it goes through
     * setRemoved(UNLOADED_TO_CHUNK)); the reasons are checked anyway, so an unloaded boss keeps its edits for when it
     * comes back (its minions leave on their own if they stay loaded without it, within
     * {@link BossMinion#MAX_MISSED_CHECKS} checks of {@link BossMinion#BOSS_CHECK_TICKS} ticks). One destroyed
     * (killed or discarded) during its DEATH scene before the loot gives back the trophies it claimed
     * ({@link #releaseUnpaidTrophies}).
     */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            discardTelegraphs(null);
            fx.clear(); // its clients drop them with the entity anyway; nothing of them is saved
            if (reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
                arena().restoreForGood();
                for (BossMinion m : minions(true)) m.discard();
            }
            if (reason.shouldDestroy() && lootPending) releaseUnpaidTrophies(); // destroyed in its DEATH scene, before the payout
        }
        super.remove(reason);
    }

    /**
     * Gives back the trophy claims its death made ({@link #recordAscension}) whose trophy never dropped: each such recipient
     * online has that tier's trophy unclaimed again ({@link AscensionProgress#releaseTrophy}), so their next win at that
     * tier pays it, and leaves {@link #ascensionTrophies}. It runs only while the claims are still open, at two points of
     * the DEATH scene:
     * <ul>
     *   <li>the boss destroyed during the scene, before the payout ({@link #remove} while {@link #lootPending} is set:
     *       discarded, killed by a command, an entity clearer); not on a chunk unload or a change of dimension (no
     *       {@code shouldDestroy}), as such a boss resumes its scene where it is loaded again and pays then;</li>
     *   <li>the payout itself ({@link #finishDeath}), for every claim it handed no trophy over for ({@link #trophiesPaid}):
     *       with {@code doMobLoot} off vanilla skips the loot table, and the trophy with it; and a recipient
     *       {@link #giveLoot} refused (the First Ascendant's payout to one gone from his arena) was handed none.</li>
     * </ul>
     * A recipient offline then keeps the claim (a known limit, BALANCE.md).
     */
    private void releaseUnpaidTrophies() {
        if (ascensionTrophies.isEmpty() || getServer() == null) return;
        AscensionTier tier = deathTier != null ? deathTier : activeTier(); // the tier they were claimed at
        ascensionTrophies.removeIf(id -> {
            if (trophiesPaid.contains(id)) return false;
            ServerPlayer sp = getServer().getPlayerList().getPlayer(id);
            if (sp != null) AscensionProgress.releaseTrophy(sp, bossId(), tier);
            return true;
        });
    }

    /**
     * Dies because the boss it fights for died: a minor boss (the Ender Colossus's guards) dies with its parent as a
     * minion dies with its boss ({@link BossMinion#dieWithBoss}). Its DEATH scene plays as usual (a minor boss's plain
     * one) and its arena edits are restored as it is removed, but it drops no loot and no XP and counts as nobody's
     * kill, also when a player dealt it enough and hit it just before. Nothing for one already dead or dying.
     */
    public void dieWithParent() {
        if (!isAlive()) return;
        diesWithParent = true;
        kill();
        if (!isDeadOrDying()) diesWithParent = false; // an event cancelled the death: a later one is its own
    }

    /** Whether it dies, or died, with its parent boss ({@link #dieWithParent}). Saved. */
    public boolean diesWithParent() {
        return diesWithParent;
    }

    /** Makes this a boss of the rush run {@code run} (B2b); set it before the boss joins the level. */
    public void setRushRun(@org.jetbrains.annotations.Nullable UUID run) {
        this.rushRun = run;
    }

    /** The rush run it fights in, or null. */
    public @org.jetbrains.annotations.Nullable UUID rushRun() {
        return rushRun;
    }

    /** Whether it fights in a boss rush (B2b). */
    public boolean inRush() {
        return rushRun != null;
    }

    /**
     * Nobody's kill while it dies with its parent ({@link #dieWithParent}): vanilla's death would credit whoever hit it
     * last (its kill score: the mob-kill stat, the score, the {@code player_killed_entity} advancement trigger).
     */
    @Override
    @org.jetbrains.annotations.Nullable
    public LivingEntity getKillCredit() {
        return diesWithParent ? null : super.getKillCredit();
    }

    /**
     * The players (online or not) who dealt at least the configured share of max health ({@code bosses.lootShare}), each
     * hit counted as its share of the max health when it landed: a max health that rises later (players arriving, the
     * gear scaling) never takes a share away, and a later hit counts against the max health then.
     */
    private List<UUID> eligibleIds() {
        List<UUID> out = new ArrayList<>();
        double need = ModConfig.BOSS_LOOT_SHARE.get() - LOOT_SHARE_EPS;
        lootShares.forEach((id, share) -> {
            if (share >= need) out.add(id);
        });
        return out;
    }

    /**
     * Adds {@code lost} health points to a player's loot share, as a share of the max health now. Both in attribute
     * points: above the attribute cap the damage scale divides each the same, so the share is the share of the effective
     * max health.
     */
    private void creditShare(UUID player, float lost) {
        float max = getMaxHealth();
        if (max > 0) lootShares.merge(player, (double) lost / max, Double::sum);
    }

    /** Players who dealt at least the configured share of max health and are online, in any dimension. */
    public List<ServerPlayer> eligiblePlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        if (getServer() == null) return out;
        for (UUID id : eligibleIds()) {
            ServerPlayer sp = getServer().getPlayerList().getPlayer(id);
            if (sp != null) out.add(sp);
        }
        return out;
    }

    /** GameTest hook: a player's loot share so far, in shares of max health (0 for none). */
    public double lootShare(UUID player) {
        return lootShares.getOrDefault(player, 0.0);
    }

    /** Test hook: credits damage to a player as if dealt in combat. */
    public void creditDamage(Player p, float amount) {
        creditDamage(p.getUUID(), amount);
    }

    /**
     * Test hook: credits damage to a player by UUID, who may be offline (or no player at all), as a hit now would: its share
     * of the max health now.
     */
    public void creditDamage(UUID player, float amount) {
        creditShare(player, amount);
    }

    /**
     * The boss dies into its DEATH scene ({@link #DEATH_TICKS}, {@link #DEATH_TICKS_PLAIN} without cinematic scenes or
     * for a minor boss): the kill counts for the eligible players right away, while the loot, the XP, the constellation
     * message and the "defeated" broadcast come at the end of the scene ({@link #tickDeath}). Who gets them is fixed
     * now and saved with the scene. An eligible player who is offline now still gets loot (at the boss's
     * {@link #safeDropSpot}), but no kill record and so no constellation message. The running attack and a stagger
     * end, every warning zone of the boss goes, and its minions die with it ({@link BossMinion#dieWithBoss}: their death
     * plays, they drop nothing). A boss dying with its parent ({@link #dieWithParent}) has no loot recipients and records
     * no kill. Its Ascension win ({@link #recordAscension}) is recorded first, before the kills.
     */
    @Override
    public void die(DamageSource src) {
        boolean wasDead = dead;
        super.die(src); // defers the loot (dropAllDeathLoot)
        if (level().isClientSide || wasDead || !dead) return; // an event may cancel the death
        bossEvent.setProgress(0); // the AI step that updates the bar does not run while dying
        discardTelegraphs(null);
        fx.clear(); // the fight's effects end; the DEATH scene may start its own (deathFx)
        for (BossMinion m : minions()) m.dieWithBoss();
        // Dying with its parent: nobody's kill. A rush boss: the run records and pays at its end (B2b).
        lootRecipients = diesWithParent || inRush() ? new ArrayList<>() : eligibleIds();
        recordAscension(); // before the kills: a first kill counts from what the player had won before it
        firstKills.clear();
        for (UUID id : lootRecipients) {
            ServerPlayer sp = getServer().getPlayerList().getPlayer(id);
            if (sp != null && Progress.recordKill(sp, bossId())) {
                firstKills.add(id);
                AscensionProgress.sync(sp); // a kill is tier I won: the Codex's front page, also where no win was stored
            }
        }
        defeatPending = true;
        deathTicks = scenesOn() ? DEATH_TICKS : DEATH_TICKS_PLAIN;
        startScene(BossScene.DEATH, deathTicks);
    }

    /**
     * Its win for the Ascension tiers (B2a spec §2), as it dies: every participant (the players round it, as for its health
     * per player, and every loot recipient online: one who fought it and died or stepped away still fought it) goes up
     * under the group rule ({@link AscensionRewards#recordWin}), and each loot recipient online whose first win at its tier
     * this is gets the trophy with the loot ({@link #ascensionTrophies}). Before the kill records, so a first kill counts
     * from what the player had won before it (tier I, not II) and its rising tier is announced. Nothing for a minor boss
     * (an add's death is no win) or one dying with its parent.
     */
    private void recordAscension() {
        ascensionTrophies.clear();
        AscensionTier tier = activeTier();
        deathTier = tier; // fixed now, for the drop at the end of the scene
        if (minorBoss || diesWithParent || inRush()) return; // a rush records its wins at its end (B2b)
        LinkedHashMap<UUID, ServerPlayer> fought = new LinkedHashMap<>();
        for (Player p : participants()) if (p instanceof ServerPlayer sp) fought.put(sp.getUUID(), sp);
        for (UUID id : lootRecipients) {
            ServerPlayer sp = getServer().getPlayerList().getPlayer(id);
            if (sp != null) fought.putIfAbsent(id, sp);
        }
        for (ServerPlayer sp : fought.values()) AscensionRewards.recordWin(sp, bossId(), getDisplayName(), tier);
        // The trophy is claimed here on purpose, with the tier: two kills of this boss at this tier at once pay one trophy.
        // A boss destroyed mid-scene, before the payout, gives the claims back, as does a payout that drops no trophy
        // (releaseUnpaidTrophies); the trophy itself never expires on the ground (dropOwned).
        if (!tier.hasTrophy()) return;
        for (UUID id : lootRecipients) {
            ServerPlayer sp = fought.get(id); // every online recipient is in it
            if (sp != null && AscensionRewards.claimTrophy(sp, bossId(), tier)) ascensionTrophies.add(id);
        }
    }

    /** The loot recipients whose trophy comes with their loot (a GameTest hook). */
    public List<UUID> ascensionTrophies() {
        return List.copyOf(ascensionTrophies);
    }

    /**
     * The death loot and XP wait for the end of the DEATH scene: what the boss died of and who last hurt it (and how
     * recently, for the XP) are remembered here, the drop comes from {@link #finishDeath}. A boss dying with its parent
     * ({@link #dieWithParent}) drops nothing.
     */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource src) {
        if (diesWithParent || inRush()) return; // dying with its parent, or in a rush (B2b): no loot, no equipment, no XP
        lootPending = true;
        lootSource = src;
        lootPlayerId = lastHurtByPlayer == null ? null : lastHurtByPlayer.getUUID();
        lootPlayerTime = lastHurtByPlayerTime;
    }

    /**
     * The end of the DEATH scene: the loot (per recipient, {@link #dropFromLootTable}) and the XP, as of the moment the
     * boss died, then the constellation message for those who defeated it for the first time and the "defeated"
     * broadcast (not for a minor boss: an add's death is no server-wide news). Players are looked up server-wide, so one
     * in another dimension still gets the message. After a reload during the scene the source of death is gone: then it
     * counts as generic damage. Everything that would drop at the boss drops at one {@link #safeDropSpot}, fixed here.
     */
    private void finishDeath(ServerLevel sl) {
        net.minecraft.server.players.PlayerList players = sl.getServer().getPlayerList();
        if (lootPending) {
            lootPending = false;
            DamageSource src = lootSource != null ? lootSource : damageSources().generic();
            lastHurtByPlayer = lootPlayerId == null ? null : players.getPlayer(lootPlayerId);
            lastHurtByPlayerTime = lootPlayerTime; // the XP drops if a player hurt it shortly before it died
            lootSource = null;
            dropSpot = safeDropSpot(sl);
            trophiesPaid.clear();
            try {
                super.dropAllDeathLoot(sl, src);
            } finally {
                dropSpot = null;
            }
            releaseUnpaidTrophies(); // a claim whose trophy did not drop (doMobLoot off) is given back
        }
        if (!defeatPending) return;
        defeatPending = false;
        Constellations.Entry entry = Constellations.ALL.stream().filter(e -> e.boss().equals(bossId())).findFirst().orElse(null);
        if (entry != null) {
            for (UUID id : firstKills) {
                if (players.getPlayer(id) instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.translatable("message.celestialascent.constellation",
                            Component.translatable("constellation.celestialascent." + entry.key())).withColor(entry.color()));
                }
            }
        }
        firstKills.clear();
        if (minorBoss || diesWithParent || inRush()) return; // an add's death, one with its parent, a rush's boss: no news
        sl.getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("message.celestialascent.boss_defeated", getDisplayName()).withColor(0xFFD966), false);
    }

    /** Lifespan in ticks of owned loot left at the boss for a recipient who is not there (20 minutes; vanilla 5). */
    public static final int OWNED_AT_BOSS_LIFESPAN = 24_000;

    /**
     * Owned loot for every recipient fixed at death (or, outside the death scene, every eligible player). Every recipient
     * who is online, in any dimension, rolls with the same odds: as the killer, with their luck. Where it drops is
     * separate ({@link #giveLoot}): at the feet of a recipient alive in this level; at the boss's {@link #safeDropSpot}
     * (it must not land in lava or the void, nor where a dead one died) for one who is dead, elsewhere or offline, still
     * only theirs and lasting {@link #OWNED_AT_BOSS_LIFESPAN} ticks. Nobody eligible: the plain loot drop, at the same spot
     * ({@link #spawnAtLocation}).
     */
    @Override
    protected void dropFromLootTable(DamageSource src, boolean byPlayer) {
        if (!(level() instanceof ServerLevel sl)) {
            super.dropFromLootTable(src, byPlayer);
            return;
        }
        if (dropSpot == null) { // called outside the drop at the end of the DEATH scene: the same rule
            dropSpot = safeDropSpot(sl);
            try {
                dropFromLootTable(src, byPlayer);
            } finally {
                dropSpot = null;
            }
            return;
        }
        List<UUID> recipients = lootRecipients != null ? lootRecipients : eligibleIds();
        if (recipients.isEmpty()) {
            super.dropFromLootTable(src, byPlayer);
            return;
        }
        LootTable table = sl.getServer().reloadableRegistries().getLootTable(getLootTable());
        for (UUID id : recipients) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(id);
            boolean here = sp != null && sp.level() == sl && sp.isAlive();
            LootParams.Builder params = new LootParams.Builder(sl)
                    .withParameter(LootContextParams.THIS_ENTITY, this)
                    .withParameter(LootContextParams.ORIGIN, position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, src);
            if (sp != null) {
                params.withParameter(LootContextParams.ATTACKING_ENTITY, sp)
                        .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, sp)
                        .withLuck(sp.getLuck());
            }
            for (ItemStack stack : table.getRandomItems(params.create(LootContextParamSets.ENTITY))) {
                giveLoot(sl, id, sp, here, stack);
            }
            // Its Ascension rewards (B2a): splitters from tier II on, the trophy of a first win at its tier; none from an
            // add, nor without a death that fixed its recipients (no win was recorded).
            if (minorBoss || lootRecipients == null) continue;
            AscensionTier paid = deathTier != null ? deathTier : activeTier(); // the tier it died at; the fallback is an old save
            for (ItemStack stack : AscensionRewards.forWin(bossId(), paid, ascensionTrophies.contains(id))) {
                boolean trophy = stack.is(AscensionItems.TROPHY_ITEM.get());
                // Its claim is kept only when the trophy was handed over; a refused one is given back (releaseUnpaidTrophies).
                if (giveLoot(sl, id, sp, here, stack) && trophy) trophiesPaid.add(id);
            }
        }
    }

    /**
     * Hands one stack of a loot recipient's share over (B3a decision H): at the feet of a recipient here and alive
     * ({@link #giveOwned}), else at the drop spot, owned by them, as every boss has always done. The First Ascendant
     * overrides it in a Zenith run: each participant's loot goes through the Trial's give/owe path, never dropped (the XP
     * orbs, and the plain loot drop when no participant qualifies, still land at the drop spot, as for any boss).
     * Returns whether it handed the stack over: given at the recipient's feet, owed to them (an override's give/owe path)
     * or dropped owned by them at the drop spot all count, so here it always is. An override that refuses a recipient
     * answers false. Only a trophy's answer is read: a recipient refused theirs has the trophy claim given back
     * ({@link #releaseUnpaidTrophies}).
     */
    protected boolean giveLoot(ServerLevel sl, UUID id, @org.jetbrains.annotations.Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (here) giveOwned(sl, sp, stack);
        else hold(dropOwned(sl, id, dropSpot.pos(), stack), dropSpot).lifespan = OWNED_AT_BOSS_LIFESPAN;
        return true;
    }

    /** Drops let go deeper than this (blocks) above their ground count as having none ({@link #landingGround}). */
    public static final int DROP_GROUND_DEPTH = 16;

    /** Where death drops land: {@code pos}, {@code held} there (no gravity, no motion) when nothing safe is under it. */
    public record DropSpot(Vec3 pos, boolean held) {}

    /**
     * Where the death drops that would come at the boss come (the loot of recipients who are not here, the plain loot,
     * the XP), so those of a flier that dies over the void, or of a boss over lava, are not lost. The first of:
     * <ol>
     *   <li>the boss's position, with ground under it ({@link #landingGround});</li>
     *   <li>the position of the nearest loot recipient alive in this level (not a spectator), with ground under them;</li>
     *   <li>on top of the ground at the boss's {@link #home()} (its altar or summoning block);</li>
     *   <li>the boss's position, held: the drops float there.</li>
     * </ol>
     * Over ground nothing changes. Loot at a recipient's own feet ({@link #giveOwned}) does not use it.
     */
    public DropSpot safeDropSpot(ServerLevel sl) {
        if (landingGround(sl, blockPosition()) != null) return new DropSpot(position(), false);
        ServerPlayer nearest = null;
        for (UUID id : lootRecipients != null ? lootRecipients : eligibleIds()) {
            ServerPlayer sp = sl.getServer().getPlayerList().getPlayer(id);
            if (sp == null || sp.level() != sl || !sp.isAlive() || sp.isSpectator()) continue;
            if (landingGround(sl, sp.blockPosition()) == null) continue;
            if (nearest == null || distanceToSqr(sp) < distanceToSqr(nearest)) nearest = sp;
        }
        if (nearest != null) return new DropSpot(nearest.position(), false);
        BlockPos ground = landingGround(sl, home());
        if (ground != null) return new DropSpot(Vec3.atBottomCenterOf(ground.above()), false);
        return new DropSpot(position(), true);
    }

    /**
     * The block a drop let go at {@code from} comes to rest on: the first at or below it, at most
     * {@link #DROP_GROUND_DEPTH} down, that stops it (a collision shape, or water, where items float). Null when nothing
     * does (the void, a deeper fall, an unloaded spot) or the fall ends in lava or fire, which burn it.
     */
    public static BlockPos landingGround(ServerLevel sl, BlockPos from) {
        if (!sl.isLoaded(from)) return null;
        for (int dy = 0; dy <= DROP_GROUND_DEPTH; dy++) {
            BlockPos p = from.below(dy);
            if (p.getY() < sl.getMinBuildHeight()) return null;
            net.minecraft.world.level.block.state.BlockState s = sl.getBlockState(p);
            if (s.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || s.is(net.minecraft.tags.BlockTags.FIRE)) return null;
            if (!s.getFluidState().isEmpty() || !s.getCollisionShape(sl, p).isEmpty()) return p;
        }
        return null;
    }

    /** A drop at a held spot stays where it appears: no gravity, no motion. */
    private static <E extends Entity> E hold(E drop, DropSpot spot) {
        if (spot.held()) {
            drop.setNoGravity(true);
            drop.setDeltaMovement(Vec3.ZERO);
        }
        return drop;
    }

    /** During the death drop, what the boss drops itself (the plain loot, any equipment) comes at the drop spot. */
    @Override
    public ItemEntity spawnAtLocation(ItemStack stack, float offsetY) {
        ItemEntity item = super.spawnAtLocation(stack, offsetY);
        if (item != null && dropSpot != null) {
            item.setPos(dropSpot.pos().x, dropSpot.pos().y + offsetY, dropSpot.pos().z);
            hold(item, dropSpot);
        }
        return item;
    }

    /**
     * During the death drop, the XP comes at the drop spot; the rule for whether it drops is vanilla's (1.21.1
     * {@code LivingEntity.dropExperience}). Held orbs are not merged into orbs already there.
     */
    @Override
    protected void dropExperience(Entity killer) {
        if (dropSpot == null || !(level() instanceof ServerLevel sl)) {
            super.dropExperience(killer);
            return;
        }
        if (wasExperienceConsumed() || !(isAlwaysExperienceDropper() || lastHurtByPlayerTime > 0 && shouldDropExperience()
                && sl.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT))) return;
        int xp = net.neoforged.neoforge.event.EventHooks.getExperienceDrop(this, lastHurtByPlayer, getExperienceReward(sl, killer));
        Vec3 at = dropSpot.pos();
        if (!dropSpot.held()) {
            net.minecraft.world.entity.ExperienceOrb.award(sl, at, xp);
            return;
        }
        while (xp > 0) {
            int value = net.minecraft.world.entity.ExperienceOrb.getExperienceValue(xp);
            xp -= value;
            sl.addFreshEntity(hold(new net.minecraft.world.entity.ExperienceOrb(sl, at.x, at.y, at.z, value), dropSpot));
        }
    }

    /** Drops a stack at the player's feet that only they can pick up. */
    public static void giveOwned(ServerLevel sl, ServerPlayer sp, ItemStack stack) {
        dropOwned(sl, sp.getUUID(), sp.position(), stack);
    }

    /**
     * Drops a stack at a position that only that player can pick up; it glows, so it is found. An Ascension trophy never
     * expires there ({@link ItemEntity#setUnlimitedLifetime}: its age stays put, so no lifespan set afterwards, such as
     * {@link #OWNED_AT_BOSS_LIFESPAN}, ever ends it): a first win's trophy comes once and must not be lost to a full
     * inventory or a late return.
     */
    public static ItemEntity dropOwned(ServerLevel sl, UUID owner, Vec3 at, ItemStack stack) {
        ItemEntity item = new ItemEntity(sl, at.x, at.y + 0.5, at.z, stack);
        item.setTarget(owner);
        item.setPickUpDelay(10);
        item.setGlowingTag(true);
        if (stack.is(AscensionItems.TROPHY_ITEM.get())) item.setUnlimitedLifetime();
        sl.addFreshEntity(item);
        return item;
    }

    /**
     * The effects of the DEATH scene, on every tick of it ({@code deathTime} from 1): by default a puff of smoke every 4
     * ticks for the first 60, the 1.x look. A boss with its own "death" animation times its own effects to the clip's
     * beats instead, so they never hide the body while it breaks apart: {@code deathTime == sceneTickOf(DEATH, beat)}
     * fires on the tick the clip shows that beat ({@link #sceneTickOf}: the lag behind the scene, and the speed of the
     * plain 80-tick death, which plays the 140-tick clip faster), with cinematic scenes on or off.
     */
    protected void deathFx(ServerLevel sl, int deathTime) {
        if (deathTime % 4 == 0 && deathTime <= 60) {
            sl.sendParticles(ParticleTypes.EXPLOSION, getRandomX(1.5), getRandomY(), getRandomZ(1.5), 1, 0, 0, 0, 0);
        }
    }

    /**
     * The DEATH scene: the "death" animation and the boss's {@link #deathFx} on every tick, the loot on the last tick but
     * one, removal after {@link #deathTicks} ticks, which restores the arena edits ({@link #remove}).
     */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (!(level() instanceof ServerLevel sl) || isRemoved()) return;
        deathFx(sl, deathTime);
        if (deathTime % 10 == 0) sendSceneToNewcomers();
        if (deathTime >= deathTicks - 1 && (lootPending || defeatPending)) finishDeath(sl);
        if (deathTime >= deathTicks) {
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
        sendScene(player); // arriving during a scene: the rest of it
        fx.startSeenBy(player); // and the long effects running, each at the point it has reached
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
        fx.stopSeenBy(player);
    }

    // ---- real effects (Fx 2.0) -------------------------------------------------------------------

    /**
     * Starts a real effect ({@link com.celestialascent.core.Fx2}): every player tracking the boss draws it, a player who
     * starts tracking it later gets it at the point it has reached (effects longer than {@link BossFx#LONG} ticks), and
     * it ends on its own after its life, with {@link com.celestialascent.core.Fx2.Handle#stop}, or when the boss dies or
     * is removed. Server only (a client-side call does nothing). A spec that cannot be drawn throws in development and is
     * fixed and logged in production. Effects only show what happens: hits stay zone based, and a hit front that follows
     * an effect reads the same {@link com.celestialascent.core.Fx2Shapes} function the effect is drawn with.
     *
     * @return the running effect, or {@link com.celestialascent.core.Fx2.Handle#NONE} on the client
     */
    public com.celestialascent.core.Fx2.Handle fx(com.celestialascent.core.Fx2.Spec spec) {
        return fx.start(spec, 0);
    }

    /**
     * Test and showcase hook: an effect as if it had started {@code elapsed} ticks ago (a lifetime strip of the same
     * effect at several ages in one frame). Bosses use {@link #fx}.
     */
    public com.celestialascent.core.Fx2.Handle fxStartedAgo(com.celestialascent.core.Fx2.Spec spec, int elapsed) {
        return fx.start(spec, elapsed);
    }

    /**
     * Starts an effect of the running attack ({@link #fx}), kept on the attack's run: if the attack ends early (a stagger,
     * a scene, its target lost, another attack forced over it: its delayed hits are dropped, so what the effect showed
     * will not come) it stops then, fading out on the clients, after the attack's onEnd; a finished attack's effects run
     * out on their own. Started while no attack runs (between two, or by a delayed hit of one that finished) it is an
     * ordinary effect, tied to none. Server only.
     */
    public com.celestialascent.core.Fx2.Handle attackFx(com.celestialascent.core.Fx2.Spec spec) {
        return attackFx(fx(spec));
    }

    /**
     * Counts an effect started some other way (an instant beam started in the past, {@link #fxStartedAgo}) as the running
     * attack's, as {@link #attackFx(com.celestialascent.core.Fx2.Spec)} would have; returns it.
     */
    public com.celestialascent.core.Fx2.Handle attackFx(com.celestialascent.core.Fx2.Handle handle) {
        if (run != null && handle != null && handle != com.celestialascent.core.Fx2.Handle.NONE) run.effects.add(handle);
        return handle;
    }

    /**
     * Stops the running attack's effects ({@link #attackFx}) now, however the attack ends: for an attack whose effects
     * must never outlive it (a downpour, a closing wall), called in its onEnd.
     */
    protected void stopAttackFx() {
        if (run == null) return;
        for (com.celestialascent.core.Fx2.Handle h : run.effects) h.stop();
        run.effects.clear();
    }

    /** The running attack's effects ({@link #attackFx}) still running, oldest first; none between attacks (a GameTest hook). */
    public List<com.celestialascent.core.Fx2.Handle> attackFx() {
        return run == null ? List.of() : run.effects.stream().filter(com.celestialascent.core.Fx2.Handle::running).toList();
    }

    /** Ends every running effect of the boss on every client (they fade out); for scenes and resets. */
    public void clearFx() {
        fx.clear();
    }

    /** The boss's effects still running, oldest first (server). */
    public List<com.celestialascent.core.Fx2.Handle> runningFx() {
        return fx.running();
    }

    /**
     * Test hook (development runs): the last effect payloads the boss sent, oldest first, with whom they went to; its
     * re-aims are in {@link #fxAimed}.
     */
    public List<BossFx.Sent> fxSent() {
        return fx.sent();
    }

    /** Test hook (development runs): the last re-aims of its effects the boss sent ({@code BossFxPayload.AIM}), oldest first. */
    public List<BossFx.Sent> fxAimed() {
        return fx.aimed();
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        refreshBarName();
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
        tag.put("GearBest", gear.save());
        if (home != null) tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putBoolean("IntroDone", introDone);
        if (minorBoss) tag.putBoolean("MinorBoss", true);
        if (diesWithParent) tag.putBoolean("DiesWithParent", true);
        if (rushRun != null) tag.putUUID("RushRun", rushRun);
        if (ascensionTier != AscensionTier.I) tag.putInt("AscensionTier", ascensionTier.number);
        if (rage) tag.putBoolean("Rage", true);
        tag.putByte("Scene", (byte) scene().ordinal());
        tag.putInt("SceneTicks", sceneTicks);
        tag.putInt("SceneLength", entityData.get(SCENE_LENGTH));
        if (lootPending || defeatPending) {
            tag.putBoolean("DeathLootPending", lootPending);
            tag.putBoolean("DefeatPending", defeatPending);
            tag.putInt("DeathTicks", deathTicks);
            tag.put("LootRecipients", writeUuids(lootRecipients == null ? List.of() : lootRecipients));
            tag.put("FirstKills", writeUuids(firstKills));
            tag.put("AscensionTrophies", writeUuids(ascensionTrophies));
            if (deathTier != null) tag.putInt("DeathTier", deathTier.number);
            if (lootPlayerId != null) tag.putUUID("LootPlayer", lootPlayerId);
            tag.putInt("LootPlayerTime", lootPlayerTime);
        }
    }

    /**
     * Also runs for /summon (with only the tags given there) and /data merge. A boss saved before 2.0 has "Phase" but
     * no "IntroDone": it was loaded from disk too. A running INTRO or TRANSITION goes on for its saved ticks, at most its
     * full length (the transition still opens the Stage Breaker window when it ends); a boss saved while dying finishes
     * its DEATH scene, loot and messages for the players fixed at its death.
     */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        introDone = tag.contains("IntroDone") ? tag.getBoolean("IntroDone") : tag.contains("Phase");
        minorBoss = tag.getBoolean("MinorBoss");
        diesWithParent = tag.getBoolean("DiesWithParent");
        rushRun = tag.hasUUID("RushRun") ? tag.getUUID("RushRun") : null;
        BossScene s = BossScene.byId(tag.getByte("Scene"));
        int ticks = tag.getInt("SceneTicks");
        // The longest a resumed TRANSITION may run: the tag's own stage's (the phase is read below, so the tag picks it).
        int transitionMax = transitionTicks(tag.getInt("Phase"), true);
        if (tag.contains("DeathTicks")) {
            lootPending = tag.getBoolean("DeathLootPending");
            defeatPending = tag.getBoolean("DefeatPending");
            deathTicks = tag.getInt("DeathTicks");
            lootRecipients = readUuids(tag, "LootRecipients");
            firstKills.clear();
            firstKills.addAll(readUuids(tag, "FirstKills"));
            ascensionTrophies.clear();
            ascensionTrophies.addAll(readUuids(tag, "AscensionTrophies"));
            deathTier = tag.contains("DeathTier") ? AscensionTier.of(tag.getInt("DeathTier")) : null;
            lootPlayerId = tag.hasUUID("LootPlayer") ? tag.getUUID("LootPlayer") : null;
            lootPlayerTime = tag.getInt("LootPlayerTime");
            deathTicks = Mth.clamp(deathTicks, 2, DEATH_TICKS); // a crafted tag cannot keep it dying, untouchable, forever
            s = BossScene.DEATH;
            ticks = 0;
            bossEvent.setProgress(0);
        } else if (s == BossScene.DEATH || ticks <= 0) {
            s = BossScene.NONE;
            ticks = 0;
        } else {
            // A crafted tag cannot make it invulnerable for longer than its scene lasts (the stage's own TRANSITION).
            ticks = Math.min(ticks, s == BossScene.INTRO ? INTRO_TICKS : transitionMax);
        }
        int full = s == BossScene.DEATH ? deathTicks : s == BossScene.NONE ? 0
                : Mth.clamp(tag.getInt("SceneLength"), ticks, s == BossScene.INTRO ? INTRO_TICKS : transitionMax);
        entityData.set(SCENE_LENGTH, full);
        entityData.set(SCENE, (byte) s.ordinal());
        // A resumed scene started as long ago as it has run: the DEATH by deathTime (1 on the tick after it began), the
        // others by their full length less what is left, less the tick it began on (which already counted one down).
        int ran = s == BossScene.DEATH ? deathTime : full - ticks - 1;
        entityData.set(SCENE_START, level().getGameTime() - Math.max(0, ran));
        sceneTicks = ticks;
        sceneResumed = s != BossScene.NONE;
        entityData.set(PHASE, tag.getInt("Phase"));
        damageScale = tag.contains("DamageScale") ? Math.max(1f, tag.getFloat("DamageScale")) : 1f;
        if (tag.contains("GearBest")) gear.load(tag.getCompound("GearBest"));
        NbtUtils.readBlockPos(tag, "Home").ifPresent(p -> home = p);
        ascensionTier = AscensionTier.of(tag.getInt("AscensionTier")); // none (1.1.0, B1, a plain /summon): tier I
        tuning = null; // the next read carries the loaded tier
        rage = tag.getBoolean("Rage"); // a begun rage goes on after a reload
        refreshBarColor();
        refreshBarName();
    }

    private static net.minecraft.nbt.ListTag writeUuids(List<UUID> ids) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (UUID id : ids) list.add(NbtUtils.createUUID(id));
        return list;
    }

    private static List<UUID> readUuids(CompoundTag tag, String key) {
        List<UUID> out = new ArrayList<>();
        for (net.minecraft.nbt.Tag t : tag.getList(key, net.minecraft.nbt.Tag.TAG_INT_ARRAY)) out.add(NbtUtils.loadUUID(t));
        return out;
    }

    // ---- GeckoLib ----------------------------------------------------------------------------

    /** What the main animation controller plays ({@link #animState}), highest priority first. */
    public enum AnimState {
        /** The DEATH scene: "death". */
        DEATH(true),
        /** The INTRO scene: "intro", then the idle. */
        INTRO(true),
        /** A stage change's TRANSITION scene: "phase2", "phase3", ... ({@link #transitionClip}), then the new stage's idle. */
        TRANSITION(true),
        /**
         * An attack runs: the "attack" controller plays it and "main" stands aside, or, while "attack" plays nothing (a
         * clip shorter than its attack, a late joiner), "main" keeps the move or idle loop.
         */
        ATTACK(false),
        /** Exhausted: "stagger", then the stage's idle. */
        STAGGER(true),
        /** The stage's move loop. */
        MOVE(false),
        /** The stage's idle loop. */
        IDLE(false);

        /** Entering it plays its animation from the first frame (a scene, the stagger). */
        public final boolean playsFromStart;

        AnimState(boolean playsFromStart) {
            this.playsFromStart = playsFromStart;
        }
    }

    /**
     * The main controller's state now, by priority: a scene, then an attack, then the stagger, then the base loop (move
     * when {@code moving}, else idle). Only synced state decides it, so it is the same on the server and on every
     * client, and a scene's or the stagger's animation ends on the tick its state does.
     */
    public AnimState animState(boolean moving) {
        if (isDeadOrDying()) return AnimState.DEATH;
        switch (scene()) {
            case DEATH: return AnimState.DEATH;
            case INTRO: return AnimState.INTRO;
            case TRANSITION: return AnimState.TRANSITION;
            default: break;
        }
        if (isAttacking()) return AnimState.ATTACK;
        if (isStaggered()) return AnimState.STAGGER;
        return moving ? AnimState.MOVE : AnimState.IDLE;
    }

    /** An animation's name in a stage: the plain name in stage 1 (phase 0), "&lt;name&gt;_p2" in stage 2, "&lt;name&gt;_p3" in stage 3. */
    public static String phaseVariant(String name, int phase) {
        return phaseVariant(name, phase, 3);
    }

    /**
     * An animation's name in a stage for a boss with {@code looks} looks ({@link #lookStages()}): the plain name in stage 1
     * (phase 0), "&lt;name&gt;_p&lt;n&gt;" in stage n, the last look's past them. With three looks the two-argument form.
     */
    public static String phaseVariant(String name, int phase, int looks) {
        return phase <= 0 ? name : name + "_p" + (Math.min(phase, looks - 1) + 1);
    }

    /**
     * How many stages this boss's looks have (B3a decision E4c): one idle loop, one move loop and (after the first) one stage
     * change per look ({@link #stageLoop}, {@link #transitionClip}). 3 for every boss but the First Ascendant (5: his four
     * realm phases and his ascended form). The main controller, the 2.0 set, the fallbacks and the scene clip lengths read it.
     * It must stay the same for the entity's whole life (the client sizes its controllers' clip arrays from it once) and
     * be at least 2 (the main controller plays the TRANSITION clip of look index 1 and up).
     */
    public int lookStages() {
        return 3;
    }

    /**
     * A loop's name in a stage: the plain name in stage 1 (phase 0), "&lt;name&gt;_p&lt;n&gt;" in stage n, the last look's past
     * {@link #lookStages()} ({@link #phaseVariant(String, int, int)}). With three looks exactly {@link #phaseVariant}.
     */
    public String stageLoop(String name, int phase) {
        return phaseVariant(name, phase, lookStages());
    }

    /** The TRANSITION clip into stage index {@code phase} (1 up to lookStages() - 1, clamped): "phase2", "phase3", ... */
    public String transitionClip(int phase) {
        return "phase" + (Mth.clamp(phase, 1, lookStages() - 1) + 1);
    }

    /** The move loop's name ({@link #moveAnimation()}: "walk", or "fly" for a flying boss). */
    public final String moveAnimationName() {
        return moveAnimation();
    }

    /**
     * Whether this boss has the full 2.0 animation set ({@link #fullAnimationNames()}, the class doc's contract), so the
     * animation GameTest requires every one of them itself, no fallbacks. False until a boss is converted.
     */
    public boolean fullAnimationSet() {
        return false;
    }

    /**
     * The base and scene animations of the 2.0 set, in this order: the idle of each look ("idle", "idle_p2", "idle_p3",
     * and "idle_p4" for a fourth, {@link #lookStages()}), the move loop of each, "intro", the stage changes ("phase2",
     * "phase3", ...), "death", "stagger". (The attack animations come with the moveset.)
     */
    public final List<String> fullAnimationNames() {
        String move = moveAnimation();
        List<String> out = new ArrayList<>();
        for (int p = 0; p < lookStages(); p++) out.add(stageLoop("idle", p));
        for (int p = 0; p < lookStages(); p++) out.add(stageLoop(move, p));
        out.add("intro");
        for (int p = 1; p < lookStages(); p++) out.add(transitionClip(p));
        out.add("death");
        out.add("stagger");
        return List.copyOf(out);
    }

    /**
     * The one place that defines what plays when this boss's animation file lacks an animation: the name itself first,
     * then its fallbacks in order ({@link BossAnimations#resolve}). A later look's idle ("idle_p2", "idle_p3", ...) falls
     * back to "idle", its move loop to the move, "intro" to "idle", the stage changes ("phase2", "phase3", ...),
     * "stagger" and "attack.grounding_pulse" to "phase"; everything else (the 1.x base set, the attacks) has none.
     */
    public final List<String> animationChain(String name) {
        String move = moveAnimation();
        for (int p = 1; p < lookStages(); p++) {
            if (name.equals(stageLoop("idle", p))) return List.of(name, "idle");
            if (name.equals(stageLoop(move, p))) return List.of(name, move);
            if (name.equals(transitionClip(p))) return List.of(name, "phase");
        }
        if (name.equals("intro")) return List.of(name, "idle");
        if (name.equals("stagger") || name.equals(BossAi.GROUNDING_PULSE.animationName())) return List.of(name, "phase");
        return List.of(name);
    }

    /** The animation this boss plays for {@code name}: the first of its chain its file has, or null (client; see BossAnimations). */
    private String anim(String name) {
        return BossAnimations.resolve(this, animationChain(name));
    }

    /**
     * "main" plays from the synced state ({@link #animState}), so a player who arrives during a scene sees it too: the
     * scenes, the stagger and the stage's move or idle loop, each through its fallback chain; it stands aside while an
     * attack runs. "attack" plays what the server triggers: the attacks (and chained links, and the AI's grounding pulse).
     * A scene or the stagger stops it as it starts.
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Resolved here, on the client, where the model's animations are known (BossAnimations).
        int looks = lookStages();
        String[] idleName = new String[looks], moveName = new String[looks], transitionName = new String[looks];
        RawAnimation[] idle = new RawAnimation[looks], move = new RawAnimation[looks], stagger = new RawAnimation[looks],
                transition = new RawAnimation[looks];
        String stag = anim("stagger");
        for (int p = 0; p < looks; p++) {
            idleName[p] = anim(stageLoop("idle", p));
            idle[p] = idleName[p] == null ? null : RawAnimation.begin().thenLoop(idleName[p]);
            String m = anim(stageLoop(moveAnimation(), p));
            moveName[p] = m == null ? idleName[p] : m;
            move[p] = m == null ? idle[p] : RawAnimation.begin().thenLoop(m);
            stagger[p] = once(stag, idleName[p]);
        }
        String introName = anim("intro");
        RawAnimation intro = once(introName, idleName[0]);
        for (int p = 1; p < looks; p++) {
            transitionName[p] = anim(transitionClip(p));
            transition[p] = once(transitionName[p], idleName[p]);
        }
        String deathName = anim("death");
        RawAnimation death = deathName == null ? null : RawAnimation.begin().thenPlayAndHold(deathName);
        // The baked lengths of the clips a scene may speed up (sceneSpeed): the death, the stage changes.
        double deathTicks = sceneClipTicks(BossScene.DEATH);
        double[] transitionTicks = new double[looks];
        for (int p = 1; p < looks; p++) transitionTicks[p] = BossAnimations.length(this, animationChain(transitionClip(p)));
        // Declared first so "main" can see whether it plays anything; added after "main", so it overrides "main".
        AnimationController<CelestialBoss> attack = new AnimationController<>(this, "attack", attackBlend(), state -> PlayState.STOP);
        // The AI's fallback anti-air move, which is in no moveset.
        triggerable(attack, BossAi.GROUNDING_PULSE.id, anim(BossAi.GROUNDING_PULSE.animationName()));
        for (BossAttack a : attacks) {
            if (!a.animated) continue;
            triggerable(attack, a.id, anim(a.animation));
            if (a.skipsWindupInChain()) triggerable(attack, a.id + BossAttack.CHAIN_SUFFIX, anim(a.chainAnimationName()));
        }
        AnimationController<CelestialBoss> main = new AnimationController<>(this, "main", animTransition(), state -> {
            int p = Mth.clamp(phase(), 0, looks - 1);
            AnimState now = animState(state.isMoving());
            AnimationController<CelestialBoss> self = state.getController();
            // A blend out of a clip cut short (cutBlendTicks) is done: the next one has the normal length again.
            if (cutBlending && self.getAnimationState() == AnimationController.State.RUNNING) {
                self.transitionLength(animTransition());
                cutBlending = false;
            }
            // The clip "main" starts with in this state (for cutBlendTicks).
            String into = switch (now) {
                case DEATH -> deathName;
                case INTRO -> introName != null ? introName : idleName[0];
                case TRANSITION -> transitionName[Math.max(1, p)] != null ? transitionName[Math.max(1, p)] : idleName[p];
                case STAGGER -> stag != null ? stag : idleName[p];
                case MOVE, ATTACK -> state.isMoving() ? moveName[p] : idleName[p];
                case IDLE -> idleName[p];
            };
            // Entering a scene or the stagger starts its animation from its first frame, even when the same one played
            // before and "main" only stood aside meanwhile (a second stagger after an attack). A scene that cuts the
            // stagger short (it lasts as long as its clip) blends out of it as long as cutBlendTicks says.
            if (now != lastAnimState && now.playsFromStart) {
                state.getController().forceAnimationReset();
                if (lastAnimState == AnimState.STAGGER && stag != null) cutBlend(self, stag, now, into);
            }
            lastAnimState = now;
            RawAnimation play = switch (now) {
                case DEATH -> death;
                case INTRO -> intro;
                case TRANSITION -> transition[Math.max(1, p)];
                // The "attack" controller plays the attack. While it plays nothing, "main" keeps the base loop instead
                // of standing aside, or the boss would ease into the model's rest pose: for a player who came within
                // range during the attack (triggers are not replayed), after a clip shorter than its attack, and for an
                // attack without an animation. getTriggeredAnimation() is set from the trigger's arrival until "attack"
                // finds the clip over; isPlayingTriggeredAnimation() would still read false on the clip's first frame.
                case ATTACK -> attack.getTriggeredAnimation() != null ? null : state.isMoving() ? move[p] : idle[p];
                case STAGGER -> stagger[p];
                case MOVE -> move[p];
                case IDLE -> idle[p];
            };
            // The attack clip "main" stands aside for: from when, and up to when this client played it.
            RawAnimation clip = attack.getTriggeredAnimation();
            if (play == null && now == AnimState.ATTACK && clip != null) {
                if (clip != asideClip) {
                    asideClip = clip;
                    asideFrom = state.getAnimationTick();
                }
                asideTo = state.getAnimationTick();
            }
            // Back from standing aside for an attack clip: start the loop afresh, so GeckoLib blends into it from the pose
            // the clip left (as at every other change) instead of cutting back into the same loop mid-cycle. A clip cut
            // short (CUT_MARGIN) blends as long as cutBlendTicks says, for this blend only.
            if (play != null && mainStoodAside) {
                state.getController().forceAnimationReset();
                if (asideClip != null) {
                    String cut = asideClip.getAnimationStages().get(0).animationName();
                    if (asideTo - asideFrom < BossAnimations.length(this, List.of(cut)) - CUT_MARGIN) cutBlend(self, cut, now, into);
                }
            }
            if (play != null) asideClip = null;
            // GeckoLib's stuck state: stopped without an animation (its queue polled empty, client.HeadLookModel's
            // handleAnimations has how), where setting the same loop again never rebuilds the queue and the boss would
            // hold the model's rest pose until its loop changes. Start the loop afresh. Only that state (and the first
            // frame) has no current animation while there is one to play, so this never restarts a running loop.
            if (play != null && state.getController().getCurrentAnimation() == null
                    && state.getController().getAnimationState() == AnimationController.State.STOPPED) state.getController().forceAnimationReset();
            mainStoodAside = play == null && now == AnimState.ATTACK;
            return play == null ? PlayState.STOP : state.setAndContinue(play);
        });
        // A DEATH or TRANSITION clip fits its scene: faster when the scene is short (sceneSpeed, from the synced scene
        // length). Entering the scene restarts the clip (forceAnimationReset above) on the frame its state, length and
        // start arrive together. The speed is worked out once per scene as this client's clip starts and kept
        // (GeckoLib multiplies the time since the clip began by it, so it must stay constant): from the whole length for a
        // player there from the start, from the time left for one who started tracking the boss mid-scene (joinSpeed),
        // whose clip restarts at frame 0 and would otherwise outlast the scene.
        main.setAnimationSpeedHandler(b -> {
            AnimState st = b.animState(false);
            if (st != AnimState.DEATH && st != AnimState.TRANSITION) return 1.0;
            long start = b.sceneStart();
            if (st != clipSpeedState || start != clipSpeedStart || b.phase() != clipSpeedPhase) {
                BossScene s = st == AnimState.DEATH ? BossScene.DEATH : BossScene.TRANSITION;
                double clip = s == BossScene.DEATH ? deathTicks : transitionTicks[Mth.clamp(b.phase(), 1, looks - 1)];
                clipSpeedState = st;
                clipSpeedStart = start;
                clipSpeedPhase = b.phase();
                clipSpeed = joinSpeed(s, clip, b.sceneLength(), Math.max(0, b.level().getGameTime() - start));
            }
            return clipSpeed;
        });
        controllers.add(main);
        controllers.add(attack);
    }

    /** The main controller's state on its last frame (client), so entering a scene or the stagger restarts its animation. */
    private AnimState lastAnimState;
    /** This client's speed of the running DEATH or TRANSITION clip, fixed as the clip started, and what it is for (client). */
    private double clipSpeed = 1;
    private AnimState clipSpeedState;
    private long clipSpeedStart = Long.MIN_VALUE;
    private int clipSpeedPhase = -1;
    /** Whether "main" stood aside for an attack clip on its last frame (client), so its loop restarts when it returns. */
    private boolean mainStoodAside;
    /**
     * The attack clip "main" stands aside for, and the animation ticks of the first and the last frame it did so (client):
     * how far this client played the clip when "main" takes over ({@link #cutBlendTicks}).
     */
    private RawAnimation asideClip;
    private double asideFrom, asideTo;
    /** Whether "main"'s running blend is a cut clip's ({@link #cutBlendTicks}), its length to be put back after it. */
    private boolean cutBlending;

    /** "main" takes over from the clip {@code cut} cut short: this one blend as long as {@link #cutBlendTicks} says (client). */
    private void cutBlend(AnimationController<CelestialBoss> main, String cut, AnimState next, String into) {
        int ticks = cutBlendTicks(cut, next, into);
        if (ticks == animTransition()) return;
        main.transitionLength(ticks);
        cutBlending = true;
    }

    /** Registers a triggerable animation played once, unless the boss's file has none ({@code animation} null). */
    private static void triggerable(AnimationController<CelestialBoss> controller, String trigger, String animation) {
        if (animation != null) controller.triggerableAnim(trigger, RawAnimation.begin().thenPlay(animation));
    }

    /**
     * A scene's or the stagger's animation played once, then the stage's idle until its state ends; just the idle loop
     * without one, or when it fell back to that very idle ("intro" to "idle": the loop runs on unbroken as the scene
     * ends), and nothing without either.
     */
    private static RawAnimation once(String name, String idleName) {
        if (name == null || name.equals(idleName)) return idleName == null ? null : RawAnimation.begin().thenLoop(idleName);
        RawAnimation a = RawAnimation.begin().thenPlay(name);
        return idleName == null ? a : a.thenLoop(idleName);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /**
     * Whether the head looks where the boss looks (client.HeadLookModel turns the "head" bone): in its base state and
     * while it attacks; not in a scene (INTRO, TRANSITION, DEATH), not while staggered, so the scene's and the stagger's
     * animations own the head.
     */
    public boolean headLooks() {
        return !inScene() && !isStaggered() && !isDeadOrDying();
    }

    /**
     * The body turns with the head while the boss attacks, is staggered or is in a scene, on both sides. Only yaw and
     * head yaw reach the client: body yaw is never sent, and vanilla's {@code BodyRotationControl} keeps a standing mob's
     * body within {@link #getMaxHeadYRot()} (75 degrees) of its head and closes the rest only after the head has been
     * still for 10 ticks. So a scripted turn ({@link #holdFacing}, {@link #faceTowards}: the frozen grasp's half turn, an
     * aimed breath) would draw the body up to 75 degrees behind where the server faces. It closes in at
     * {@link #BODY_TURN} degrees a tick, not in one: as an attack starts the body may be up to 75 degrees behind, and a
     * snap there would pop; that still keeps up with every scripted turn (the grasp's 9 a tick, the look control's 30). In
     * the base state (walking, idle) vanilla's head turn and body smoothing stay.
     */
    @Override
    protected float tickHeadTurn(float yRot, float animStep) {
        if (isAttacking() || isStaggered() || inScene()) {
            yBodyRot = Mth.approachDegrees(yBodyRot, yHeadRot, BODY_TURN);
            return animStep;
        }
        return super.tickHeadTurn(yRot, animStep);
    }

    /** Degrees a tick the body closes in on the head while acting ({@link #tickHeadTurn}). */
    public static final float BODY_TURN = 40f;

    /** Smooth yaw towards a point (used by attacks that aim). */
    public void faceTowards(Vec3 p) {
        double dx = p.x - getX(), dz = p.z - getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }
}
