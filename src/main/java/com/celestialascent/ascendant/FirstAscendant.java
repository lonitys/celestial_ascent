package com.celestialascent.ascendant;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.ascendant.finale.FinaleEdge;
import com.celestialascent.ascendant.finale.FinaleHost;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.ascendant.realm.ElementsRealm;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.ascendant.realm.EnderRealm;
import com.celestialascent.ascendant.realm.KnightRealm;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.ascendant.realm.StarsRealm;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossChaseGoal;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.DotGate;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.evolution.build.SideHits;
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
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The First Ascendant (B3 spec §2, B3a decisions E and F), the knight of the Zenith and the ladder's eleventh boss. Five
 * stages: the four realm phases, Elements, Ender, Stars and Void ({@code phase()} 0 to 3), and the ascended form (4, B3b).
 * At the break, 40 %, his armour breaks: a scene of its own ({@link #BREAK_TICKS}) into his ascended form, the flying giant
 * ({@link Finale}). In a Zenith run he is linked by his own saved {@link #runId()} (decision E9), not by rushRun: he keeps
 * his loot and records. In the Great Rush's last act he is a rush boss, linked by rushRun (TrialFlow.spawnBoss): no loot
 * or records of his own, the rush records its win at its end. He fights with his base kit, his riposte and his
 * damage-over-time clock (every number in {@link AscendantDamage}), and with each realm's two moves. Each realm is a class
 * of its own ({@link ElementsRealm}, {@link EnderRealm}, {@link StarsRealm}, {@link VoidRealm}); he runs the machinery
 * they share and offers them his services ({@link RealmHost}). His echoes ({@link Echoes}) arrive with each realm and
 * vanish with it.
 */
public class FirstAscendant extends CelestialBoss implements RunLinked, FinaleHost {
    /** His base health. Set by the B3b bench: a solo Standard fight at reference gear about 12,000 hurtable ticks. */
    public static final double BASE_HEALTH = 4200;
    /** The break: the share of his max health where stage 5 begins (his last threshold). */
    public static final float BREAK = 0.40f;
    /**
     * His break's scene (spec §2.1): the change into his ascended form is a TRANSITION of 140 ticks, 60 with cinematic
     * scenes off ({@link #transitionTicks}); his realm changes keep the framework's 70 and 30.
     */
    public static final int BREAK_TICKS = 140, BREAK_TICKS_PLAIN = 60;
    /** Stage 5's index, the ascended form; the bound sky ends in it, at the break's beat ({@link #skyFree}). */
    public static final int ASCENDED = 4;
    /** The Stars realm's stage index (stage 3): the client darkens the Zenith's sky while he is in it ({@link StarsSky}). */
    public static final int STARS = 2;
    /**
     * The Void realm's stage index (stage 4), his last realm phase: its holes, its shadow and his fall guard stand only
     * in it ({@link VoidRealm}), and tier III's union adds nothing to it ({@link #phaseFor(BossAttack)}).
     */
    public static final int VOID = 3;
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

    /** The break into stage 5 is a scene of its own ({@link #BREAK_TICKS}); the realm changes as every boss's. */
    @Override
    public int transitionTicks(int newPhase, boolean cinematic) {
        return newPhase == ASCENDED ? (cinematic ? BREAK_TICKS : BREAK_TICKS_PLAIN) : super.transitionTicks(newPhase, cinematic);
    }

    /**
     * Whether the sky is free of his binding (SkyBinding): in his break's scene from its beat on ({@link Finale}, tick 100
     * of its scene); in stage 5 outside that scene always, since a stage-5 knight outside his break is the ascended form
     * (the state his first AI step there completes, Finale's settle), even before that step.
     */
    public boolean skyFree() {
        return phase() >= ASCENDED && (finale.skyFree() || !inTransition());
    }

    /**
     * GameTest and screenshot hook, in the spirit of {@link #skipIntro}: he is as his break leaves him, without its 140
     * ticks. Loaded again from his own save in stage 5, his form set up and complete (Ascended, SkyFree, the giant's
     * Scale). Loaded, not stepped: a knight with his AI off stays where he is; one whose AI runs flies from his next step,
     * which also breaks a throne's seams if they still stand (Finale's settle, idempotent; SeamsBroken is the world's
     * state, so a load cannot set it), moving the players who stand on seams to the nearest island edges first, as the
     * break's tick 68 does. The giant's scale comes with the load, without settle's check that his grown body fits where
     * he is: his guard moves him if his AI runs; with his AI off he stays as he is. His loot shares stay (they are not
     * saved, and a load keeps them). A realm standing as he loads stays up (the load does not tear it down, and his
     * passive step keeps running it): call this on a knight about to die, or on one whose realm is not yet set up.
     */
    public void ascendNow() {
        CompoundTag t = saveWithoutId(new CompoundTag());
        t.putInt("Phase", ASCENDED);
        t.putBoolean("Ascended", true);
        t.putBoolean("SkyFree", true);
        t.putFloat("Scale", GIANT_SCALE);
        load(t);
    }

    /**
     * His base kit (decision E3: phases 1 to 4, indices 0 to 3) and its combo; each realm's class adds that realm's two moves.
     * The framework's constructor calls this before his own fields are initialised: the realms are made here. His ascended
     * form's state ({@link Finale}) is made here too. Then his ascended form's moves (stage 5, decision G), his ultimate
     * last of them ({@link LastAscension}), and its combo, after the knight's.
     */
    @Override
    protected void registerAttacks() {
        registerBaseKit();
        elements = new ElementsRealm(this);
        ender = new EnderRealm(this);
        stars = new StarsRealm(this);
        voids = new VoidRealm(this);
        finale = new Finale(this);
        for (KnightRealm r : List.of(elements, ender, stars, voids)) r.registerMoves(attacks);
        ascendedMoves = new AscendedMoves(this);
        ascendedMoves.registerMoves(attacks);
        giantMoves = new GiantMoves(this);
        giantMoves.registerMoves(attacks);
        lastAscension = new LastAscension(this);
        lastAscension.registerMoves(attacks);
        combos.add(BossCombo.of(COMBO, "ascendant_lunge", "crown_combo", "verdict").weight(8).cooldown(300).range(6, 24));
        combos.add(BossCombo.of(AscendedMoves.COMBO, "wing_gale", "crown_dive").phase(ASCENDED).weight(8).cooldown(300).range(0, 20));
    }

    /** His echoes are his own ({@link Echoes}): the framework's stage-change minions stay off. */
    @Override protected boolean minionsOnStageChange() { return false; }

    /**
     * The giant's scale (spec §2.3: from about 3 to about 9 blocks): his form's scale in his ascended form. Model, hitbox
     * and eyes follow it ({@link #formScale}).
     */
    public static final float GIANT_SCALE = 3.0f;
    /**
     * His form's scale (decision C): his own synced value, not the vanilla scale attribute (spec §4.3: the 1.20.x targets
     * lack it). 1 for the knight. Saved as {@code Scale}.
     */
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(FirstAscendant.class, EntityDataSerializers.FLOAT);
    /**
     * His form's scale at the end of the last two ticks, kept on both sides by {@link #tick}: a client eases his growth
     * between them ({@link #stageScale}); the server's copy is the one the tests read.
     */
    private float formScaleO = 1, formScaleNow = 1;

    /** His form's scale now: 1 as the knight, up to {@link #GIANT_SCALE} as the giant. */
    public float formScale() {
        return entityData.get(SCALE);
    }

    /**
     * His form's scale set (server), kept from 1 to {@link #GIANT_SCALE} (a value that is not finite, NaN or infinite, is
     * the knight's 1: the clamp would pass NaN through): his hitbox, eye height and name tag follow at once
     * ({@link #onSyncedDataUpdated} refreshes his dimensions here and on each client as the value arrives).
     */
    public void setFormScale(float scale) {
        float s = Mth.clamp(Float.isFinite(scale) ? scale : 1f, 1f, GIANT_SCALE);
        if (entityData.get(SCALE) != s) entityData.set(SCALE, s);
    }

    /** The type's dimensions (0.9 x 3) times his form's scale (2.7 x 9 as the giant). */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions d = super.getDefaultDimensions(pose);
        return entityData == null ? d : d.scale(formScale());
    }

    /**
     * His box grows about its feet: vanilla's nudge after a growth (Entity.refreshDimensions, for a box up to 4 x 4, his
     * scale to about 1.33) re-centres the box, which in open air sinks him half of each step's growth. His break grows him
     * only where his grown body fits ({@link Finale#grownFits}), and a load or a knight loaded into stage 5 takes the giant's
     * size at once (past 4 x 4, where vanilla nudges nothing), so the nudge has nothing to do for him.
     */
    @Override
    public boolean fudgePositionAfterSizeChange(EntityDimensions old) {
        return false;
    }

    /** His scale changed: his dimensions with it, on the server and on each client. */
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!SCALE.equals(key)) return;
        refreshDimensions();
        if (level().isClientSide && tickCount <= 1) formScaleO = formScaleNow = formScale(); // a giant coming into view: no growth
    }

    /**
     * His form's scale from the last tick, for {@link #stageScale}; then the framework's tick; then on the server his
     * aerial arena's soft edge ({@link FinaleEdge#tick}: once his sky is free on a throne), once a tick, after his AI step
     * and also through his DEATH scene, where no AI step runs while the run's drop rule goes on.
     */
    @Override
    public void tick() {
        formScaleO = formScaleNow;
        formScaleNow = formScale();
        super.tick();
        if (!level().isClientSide && !isRemoved()) finale.edge().tick();
    }

    /** His model's size: his form's scale (no stage growth of the framework's: decision E4h). */
    @Override public float stageSize() { return formScale(); }

    /** His drawn scale, eased between his last two ticks (so the break's growth runs smooth at any frame rate). */
    @Override public float stageScale(float partialTick) { return Mth.lerp(partialTick, formScaleO, formScaleNow); }

    /** His shadow grows with him. */
    @Override public float shadowScale(float partialTick) { return stageScale(partialTick); }

    /** The model's size per stage for the art scripts: the knight's 1 through the realms, the giant's in his ascended form. */
    @Override protected void exportStageSize(BossTimings.Extras x) { x.point("stage_size", new double[]{1.0, 1.0, 1.0, 1.0, GIANT_SCALE}); }

    /** The most echoes alive at his tier: 3, from tier IV on 4. */
    public int echoCap() {
        return scaledCap(ECHO_CAP);
    }

    /**
     * What recipe viewers name at his side: his echoes ({@link Echoes}), every kind each realm brings, realm by realm. He
     * calls no boss minions, so {@link #shownMinion()} stays null.
     */
    @Override
    public List<EntityType<?>> shownMinions() {
        List<EntityType<?>> out = new ArrayList<>();
        for (int realm = 0; realm <= VOID; realm++) out.addAll(Echoes.types(realm));
        return List.copyOf(out);
    }

    // ---- his look (decision E4c; B3b decision H) -----------------------------------------------

    /** The lit gems on his crown, one per realm phase (index = stage index): each shows only in its realm. */
    public static final List<String> GEMS = List.of("gem_elements_lit", "gem_ender_lit", "gem_stars_lit", "gem_void_lit");
    /** The bones B3b grows, its wings and its halo: shown in stage 5, grown in over his break ({@link #formShown}). */
    public static final List<String> B3B_BONES = List.of("b3b_wing_right", "b3b_wing_left", "b3b_halo");
    /** His plates, which his break shatters: shown in his four realms, shrinking away over the break, gone in stage 5. */
    public static final List<String> PLATES = List.of("plate_chest", "plate_back", "right_pauldron", "left_pauldron",
            "right_tasset", "left_tasset");
    /**
     * The riposte's tell (final review M2): a sheath of white light over his blade, a child of {@link #BLADE}, shown only
     * while his riposte window is open ({@link #riposteGlows}).
     */
    public static final String BLADE_GLOW = "blade_glow";
    private static final List<String> TOGGLED = Stream.of(GEMS, PLATES, B3B_BONES, List.of(BLADE_GLOW)).flatMap(List::stream).toList();
    /** How fast his halo turns in its plane, degrees per tick: a turn in 12 seconds. */
    public static final float HALO_SPIN = 1.5f;

    /** His look is bone visibility (BossRenderer's toggled bones): the gems, his plates, B3b's parts, the riposte's glow. */
    @Override
    public List<String> toggledBones() {
        return TOGGLED;
    }

    /**
     * A gem in its realm's phase: shown, else hidden (stage 5 lights none). His plates, wings and halo by his break's
     * progress ({@link #formShown}, {@link #breakProgress}), or whole once he is the giant: a break resumed after a reload
     * finishes at once (his scale with it) while its scene runs on, and his look follows his size, not the scene (in a
     * live break his scale reaches {@link #GIANT_SCALE} at the growth's end, where the look is whole anyway). The riposte's
     * glow while its window is open. From synced state only, so every client draws what the server's beats do.
     */
    @Override
    public float boneShown(String bone, float partialTick) {
        int gem = GEMS.indexOf(bone);
        if (gem >= 0) return gem == phase() ? 1f : 0f;
        if (BLADE_GLOW.equals(bone)) return riposteGlows() ? 1f : 0f;
        boolean grown = phase() >= ASCENDED && formScale() >= GIANT_SCALE;
        return formShown(bone, grown ? BREAK_TICKS : breakProgress(partialTick));
    }

    /**
     * How far one of his plates (else his wings and halo) shows at {@code progress} cinematic ticks into his break
     * ({@link #breakProgress}: -1 before it, {@link #BREAK_TICKS} after): the plates whole until the plates' beat
     * (Finale.PLATES_FROM, when their shards fly), gone by its end (PLATES_TO); the wings and the halo from nothing at the
     * growth's start (GROW_FROM) to whole at its end (GROW_TO), eased as his scale grows.
     */
    public static float formShown(String bone, double progress) {
        if (PLATES.contains(bone)) return (float) (1 - Finale.eased(progress, Finale.PLATES_FROM, Finale.PLATES_TO));
        return (float) Finale.eased(progress, Finale.GROW_FROM, Finale.GROW_TO);
    }

    /**
     * Where his break stands, in cinematic ticks: -1 before stage 5; in the break's scene its time, scaled to the
     * cinematic {@link #BREAK_TICKS} (a plain 60-tick scene runs it 7/3 as fast); after it (or dying in stage 5)
     * {@link #BREAK_TICKS}. From the synced stage, scene, start and length (the client's game time follows the server's).
     */
    public double breakProgress(float partialTick) {
        if (phase() < ASCENDED) return -1;
        int length = sceneLength();
        if (!inTransition() || length <= 0) return BREAK_TICKS;
        double t = level().getGameTime() - sceneStart() + partialTick;
        return Mth.clamp(t * BREAK_TICKS / length, 0, BREAK_TICKS);
    }

    /** His halo, turning slowly in its own plane (about its z: the plane faces front); no clip keys it. */
    private static final List<SpinningBone> SPINNING = List.of(new SpinningBone("b3b_halo", HALO_SPIN, net.minecraft.core.Direction.Axis.Z));

    /** His halo turns slowly in its own plane ({@link #SPINNING}). */
    @Override
    public List<SpinningBone> spinningBones() {
        return SPINNING;
    }

    /** His sword's bone: the hilt (grip, pommel, the guard and its star, the ricasso), in his gold whatever the realm. */
    public static final String SWORD = "sword";
    /**
     * His blade's bone, a child of {@link #SWORD} with no turn of its own: the blade and its burning fuller, which take the
     * Elemental Blade's colour (spec §2.2 phase 1, {@link #boneTint}).
     */
    public static final String BLADE = "blade";
    /**
     * The blade's element as the clients see it ({@link #bladeElement}): its ordinal, -1 for none, {@link #RIPOSTE_GLOW}
     * while his riposte window is open. Not saved: set every AI step, and to none at his death.
     */
    private static final EntityDataAccessor<Byte> BLADE_ELEMENT = SynchedEntityData.defineId(FirstAscendant.class, EntityDataSerializers.BYTE);
    /**
     * The value of {@link #BLADE_ELEMENT} kept for the riposte's window (one past the elements): his blade glows
     * ({@link #BLADE_GLOW}) and carries no element's colour over it.
     */
    private static final byte RIPOSTE_GLOW = (byte) Element.values().length;

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(BLADE_ELEMENT, (byte) -1);
        b.define(SCALE, 1f);
    }

    /**
     * The blade's element as his clients see it: {@link #element()}, synced at the end of each of his AI steps
     * ({@link #customServerAiStep}), so it changes as the element turns and goes with the Elements realm (its teardown at
     * the next TRANSITION). Null outside the Elements realm, from his death on ({@link #die}), and while his riposte
     * window is open (the blade glows white instead, {@link #riposteGlows}).
     */
    public @Nullable Element bladeElement() {
        int i = entityData.get(BLADE_ELEMENT);
        return i >= 0 && i < Element.values().length ? Element.values()[i] : null;
    }

    /** His riposte window is open, as his clients see it: his blade glows white ({@link #BLADE_GLOW}). */
    public boolean riposteGlows() {
        return entityData.get(BLADE_ELEMENT) == RIPOSTE_GLOW;
    }

    /**
     * In the Elements realm his blade takes the blade's element's colour (spec §2.2 phase 1: "its colour shows the current
     * element", and with only the realm's lamp lit the blade alone shows it): frost blue, tide teal, storm yellow, magma
     * orange, on its steel and on its burning fuller ({@link #BLADE}). The hilt ({@link #SWORD}) and every other bone, and
     * the blade outside that realm, as drawn.
     */
    @Override
    public int boneTint(String bone) {
        Element e = BLADE.equals(bone) ? bladeElement() : null;
        return e != null ? e.colour : -1;
    }

    private void syncBlade() {
        Element e = element();
        setBladeElement(riposteOpen ? RIPOSTE_GLOW : e == null ? -1 : (byte) e.ordinal());
    }

    private void setBladeElement(byte b) {
        if (entityData.get(BLADE_ELEMENT) != b) entityData.set(BLADE_ELEMENT, b);
    }

    /**
     * His four realm looks and his ascended form's (decision E4c; B3b decision H): idle, move and the stage change per
     * look, "idle_p5", "walk_p5" (his flight) and his break "phase5" in stage 5.
     */
    @Override
    public int lookStages() {
        return 5;
    }

    /**
     * The scene clips each of his attack clips, his stagger and his grounding pulse's clip ("phase", BossAi's
     * GROUNDING_PULSE: he has no clip of its own for it) pop into when a scene cuts them short ({@link #cutBlendTicks}):
     * the seams the scenes' first frames do not clear (tools/art/bosses/first_ascendant_anims.py blends every frame of
     * each cut clip into each scene's first frame as GeckoLib does and refuses any other seam that takes the blade into
     * the floor or his body). The scenes include those after a realm skipped: a realm change into a later realm than the
     * next, his break ("phase5") or the death from a realm before the last, which a command reaches (it can end the
     * fight in any realm, and beginPhase jumps realms when enough health goes between two of his steps). Exported to his
     * timings ({@code cutPops}), which the art script reads.
     */
    public static final Map<String, List<String>> CUT_POPS = Collections.unmodifiableSortedMap(new TreeMap<>(Map.ofEntries(
            Map.entry("attack.crown_combo", List.of("stagger", "phase2", "phase4", "phase5", "death")),
            Map.entry("attack.ascendant_lunge", List.of("stagger", "phase3", "phase4", "death")),
            Map.entry("attack.verdict", List.of("stagger", "phase2", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.riposte_stance", List.of("stagger", "phase4", "phase5")),
            Map.entry("attack.elemental_cascade", List.of("stagger", "phase4")),
            Map.entry("attack.elemental_wave", List.of("stagger", "phase4", "phase5")),
            Map.entry("attack.blink_chain", List.of("stagger", "phase2", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.imperial_lance", List.of("stagger", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.starfall", List.of("phase5", "death")),
            Map.entry("attack.star_crescent", List.of("stagger", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.void_grasp", List.of("stagger", "phase4", "phase5")),
            Map.entry("attack.void_rift", List.of("stagger", "phase4")),
            Map.entry("attack.four_realm_beam", List.of("stagger")),
            Map.entry("attack.final_ascension", List.of("stagger", "death")),
            Map.entry("attack.elemental_cascade_giant", List.of("stagger", "death")),
            Map.entry("attack.blink_chain_giant", List.of("stagger")),
            Map.entry("attack.void_grasp_giant", List.of("stagger")),
            Map.entry("phase", List.of("phase2", "phase4", "phase5", "death")),
            Map.entry("stagger", List.of("phase4")))));

    /** {@link #cutBlendTicks}' pop: no blend at all. */
    public static final int CUT_BLEND = 0;

    /**
     * Out of a clip cut short, "main" pops ({@link #CUT_BLEND}) instead of blending: always into the loop after an attack
     * that ended early (the target lost) or whose clip outlasts it (his grounding pulse's "phase"), and into a scene where
     * his {@link #CUT_POPS} say so. GeckoLib turns each Euler angle on its own from the frame last shown, and his
     * two-block blade, cut mid-swing, would sweep through the floor or through him on the way. The trade-off, only in
     * these cases: a pop, and the scene's clip runs up to {@link #clipLag()} - 1 ticks ahead of the effects the server
     * times to it ({@link #sceneTickOf} counts the full blend).
     */
    @Override
    public int cutBlendTicks(String cutClip, AnimState next, String nextClip) {
        if (next == AnimState.IDLE || next == AnimState.MOVE || next == AnimState.ATTACK) return CUT_BLEND;
        return CUT_POPS.getOrDefault(cutClip, List.of()).contains(nextClip) ? CUT_BLEND : super.cutBlendTicks(cutClip, next, nextClip);
    }

    /** His full 2.0 set: the loops of his four realms and of his ascended form, the scenes, an own clip per attack. */
    @Override
    public boolean fullAnimationSet() {
        return true;
    }

    /**
     * His walk's points for the timings file (walk_speed per stage, stage_size), which his walk clips are strided by;
     * the flight's floor ({@code flight_floor}: {@link FinaleMotion#FLIGHT_FLOOR}, the least his feet stay over the
     * islands in stage 5, which his stage-5 clips keep the blade and his cloth above); the beats inside his attacks
     * that his clips are keyed to: each strike, blink, lance pulse and star wave, the crescent's catch, the grasp's
     * slash, the riposte's counter, the dive's rise and plunge, the beam's quarters, the Last Ascension's rise and waves
     * and the giants' circles, waves, blinks and slash (tools/art asserts them, so a changed constant fails the art build
     * instead of drifting off the clip); his break's beats ({@link Finale}'s, in ticks of its cinematic scene, not of its
     * clip: the art script keys "phase5" to the clip ticks the scene shows them on); his cut pops ({@link #CUT_POPS}),
     * and the stages each attack clip runs in at tier III ({@link #drawPhase}), which the art script's seams read.
     */
    @Override
    protected void exportTimings(BossTimings.Extras x) {
        exportWalk(x);
        x.point("flight_floor", new double[]{FinaleMotion.FLIGHT_FLOOR});
        x.beat("attack.crown_combo", "strikes", every(CROWN_WINDUP, STRIKE_EVERY, STRIKES));
        x.beat("attack.riposte_stance", "counter", RIPOSTE_WINDUP + RIPOSTE_WINDOW - 1);
        x.beat("attack.blink_chain", "blinks", every(EnderRealm.BLINK_WINDUP, EnderRealm.BLINK_EVERY, EnderRealm.BLINKS));
        x.beat("attack.imperial_lance", "pulses", every(EnderRealm.LANCE_WINDUP, EnderRealm.LANCE_EVERY, EnderRealm.LANCE_PULSES));
        x.beat("attack.starfall", "waves", every(StarsRealm.STARFALL_WINDUP, StarsRealm.STARFALL_EVERY, StarsRealm.STARFALL_WAVES));
        x.beat("attack.star_crescent", "catch", StarsRealm.CRESCENT_WINDUP + StarsRealm.CRESCENT_BACK);
        x.beat("attack.void_grasp", "slash", VoidRealm.GRASP_WINDUP + VoidRealm.GRASP_PULL);
        x.beat("attack.crown_dive", "rise", AscendedMoves.DIVE_RISE);
        x.beat("attack.crown_dive", "plunge", AscendedMoves.DIVE_WINDUP - AscendedMoves.DIVE_PLUNGE);
        x.beat("attack.four_realm_beam", "quarters", every(AscendedMoves.BEAM_WINDUP, AscendedMoves.BEAM_QUARTER,
                AscendedMoves.BEAM_SWEEP / AscendedMoves.BEAM_QUARTER));
        x.beat("attack.final_ascension", "rise", LastAscension.RISE);
        x.beat("attack.final_ascension", "waves", LastAscension.WINDUP, LastAscension.WINDUP + LastAscension.WAVE_GAP);
        x.beat("attack.elemental_cascade_giant", "circles", every(GiantMoves.CASCADE_WINDUP, GiantMoves.CASCADE_EVERY, GiantMoves.CASCADE_CIRCLES));
        x.beat("attack.starfall_giant", "waves", every(GiantMoves.STARFALL_WINDUP, GiantMoves.STARFALL_EVERY, GiantMoves.STARFALL_WAVES));
        x.beat("attack.blink_chain_giant", "blinks", every(GiantMoves.BLINK_WINDUP, GiantMoves.BLINK_EVERY, GiantMoves.BLINKS));
        x.beat("attack.void_grasp_giant", "slash", GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL);
        // his break's beats in ticks of its cinematic scene (from its start), which the art script turns into clip ticks
        x.beat("phase5", "plates", Finale.PLATES_FROM);
        x.beat("phase5", "lift", Finale.LIFT_END);
        x.beat("phase5", "grow", Finale.GROW_FROM);
        x.beat("phase5", "sky", Finale.SKY_FREE);
        CUT_POPS.forEach((clip, scenes) -> x.cutPops(clip, scenes.toArray(String[]::new)));
        int stages = phaseThresholds().length + 1;
        for (BossAttack a : attacks) {
            if (!a.isAnimated()) continue;
            x.tierThreeStages(a.animationName(), IntStream.range(0, stages)
                    .filter(p -> a.allowedIn(drawPhase(a, p, true))).map(p -> p + 1).toArray());
        }
    }

    /** {@code n} ticks {@code step} apart from {@code first}. */
    private static int[] every(int first, int step, int n) {
        int[] out = new int[n];
        for (int k = 0; k < n; k++) out[k] = first + k * step;
        return out;
    }

    // ---- tier III's union (decision E4) --------------------------------------------------------

    /**
     * Tier III's earlier moves for him (spec §3.4, decision E4): in realm phase n below 3 he draws realm n's moves, the base
     * kit and the next realm's two moves; phase index 3 gets nothing extra, and the finale is B3b's. A move allowed in his
     * phase answers it (the base kit, his own realm's); one of the next realm's answers n + 1, where it is allowed; any
     * other answers his phase, where it is not. A defence with a cooldown floor keeps his phase, as CelestialBoss's rule
     * keeps it. Only the lists: the standing realm's signature, arena and floor rules stay its own (the Void realm's holes
     * and shadow only in its phase, {@link VoidRealm}). {@link CelestialBoss#attackPhase()} still answers the
     * framework's single stage for him (4 at tier III in the Void realm), which does not describe this union: every
     * selection of his goes through phaseFor, and so must any new one.
     */
    @Override
    public int phaseFor(BossAttack a) {
        return drawPhase(a, phase(), activeTier().earlierMoves());
    }

    /**
     * {@link #phaseFor(BossAttack)}'s rule in realm phase {@code p}, with tier III's earlier moves ({@code earlier}) or
     * without: the stage whose list he draws {@code a} from there. His timings export from it where each attack clip can
     * run at tier III ({@code tierThreeStages}, {@link #exportTimings}), which the art script's seams read.
     */
    public static int drawPhase(BossAttack a, int p, boolean earlier) {
        boolean early = earlier && !a.hasCooldownFloor() && p < VOID;
        return early && !a.allowedIn(p) && a.allowedIn(p + 1) ? p + 1 : p;
    }

    /** His combos (the base kit's in his realms, the ascended onslaught in stage 5): always his phase, at every tier. */
    @Override
    public int phaseFor(BossCombo c) {
        return phase();
    }

    /**
     * His Void echoes (wraiths, no boss minions: {@link Echoes}) are his allies too, as his minions are (decision E4f):
     * their blows on him and his on them are refused. So are his realm seals: his zones and blasts never strike them.
     */
    @Override
    public boolean isAlly(Entity e) {
        return super.isAlly(e) || (e instanceof VoidWraith w && getUUID().equals(w.sovereignId()))
                || (e instanceof RealmSeal s && getUUID().equals(s.ownerId()));
    }

    // ---- the base kit (decisions E3, E5, E6) -----------------------------------------

    /** The four attacks of every realm phase. */
    public static final List<String> BASE_KIT = List.of("crown_combo", "ascendant_lunge", "verdict", "riposte_stance");
    /** Lunge, crown, verdict (spec §2.2). */
    public static final String COMBO = "ascendant_onslaught";
    /** His gold: the base kit's warning zones and sparks. */
    public static final int GOLD = 0xF2D58A;

    /** Crown Strike: STRIKES cones before him, the first at the impact, then one every STRIKE_EVERY ticks, a step forward each. */
    public static final int CROWN_WINDUP = 14, CROWN_ACTIVE = 22, CROWN_RECOVERY = 12, STRIKE_EVERY = 10, STRIKES = 3;
    public static final double CROWN_REACH = 4.5, CROWN_HALF_ANGLE = 60, CROWN_STEP = 0.6;
    /**
     * Ascendant Lunge: up to 12 blocks along its warning line, as far as he walks ({@link KnightMotion#walk}) inside the
     * leash. With less than LUNGE_MIN (2) of it before him (a pillar or a wall right ahead, a hole's edge, the leash) he
     * does not lunge at all: the move's condition refuses it, so another attack is picked instead of a 36-tick whiff.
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

    /**
     * A Crown Strike's cone as its warning was drawn: the grounded apex and the flat direction. The strike hits exactly
     * this zone, and a pattern can be replayed from it (the Void realm's shadow, {@link VoidRealm#leaveShadow}).
     */
    public record Cone(Vec3 apex, Vec3 dir) {
        public Telegraph zone() {
            return Telegraph.cone(apex, dir, CROWN_HALF_ANGLE, CROWN_REACH);
        }
    }

    /**
     * An Ascendant Lunge's line as its warning was drawn: the grounded start, the flat direction, the length he can go and
     * the half width (the lunge's {@link #LUNGE_HALF_WIDTH}); Blink Chain's cuts are lines too ({@link #between}).
     * Its hits come from it, and a pattern can be replayed from it (the Void realm's shadow, {@link VoidRealm#leaveShadow}).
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
    /** The running Verdict's landing from its start to its impact, or null: none pending. */
    private @Nullable Vec3 pendingLanding;
    /** The running Crown Strike's next cone and the spot that cone is drawn from (where his next step takes him). */
    private Cone crown = new Cone(Vec3.ZERO, new Vec3(0, 0, 1));
    private Vec3 crownStep = Vec3.ZERO;
    /** The running lunge's line, who it hit (each player once a lunge) and whether its slide ended early. */
    private @Nullable Line lunge;
    private Set<UUID> lungeHits = new HashSet<>();
    private boolean lungeStopped;
    private boolean riposteOpen, riposteLast;
    /** The game time his riposte's window opened. */
    private long riposteSince;
    private final Set<UUID> riposteHitters = new LinkedHashSet<>();
    /** Where his body can go ({@link KnightMotion}). */
    private final KnightMotion motion = new KnightMotion(this);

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

    /**
     * The Verdict's landing while it is pending (its warning drawn round it, its impact to come), or null. No hole of his
     * takes the floor within {@link VoidRealm#LANDING_KEEP} of it (VoidRealm.keepsFloor): the warning is the Verdict's
     * contract, and a hole of his own would make it fizzle.
     */
    public @Nullable Vec3 pendingLanding() {
        return pendingLanding;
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

    @Override
    public Strikes strikes() {
        return strikes;
    }

    @Override
    public KnightMotion motion() {
        return motion;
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
    public Landing land(LivingEntity e, float damage, Set<UUID> pattern, boolean hazard) {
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
        if (el != null) elements.bladeRider(el, e, damage);
    }

    /** Crown Strike's n-th strike (0 to 2), lowered in the Void realm so that the attack and its shadow keep R2. */
    public float crownDamage(int n) {
        boolean lowered = phase() >= VOID;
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
    public static int untilHit(int start, int hit) {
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
                    if (k > 0 && k % STRIKE_EVERY == 0 && k / STRIKE_EVERY < STRIKES) crownStrike(k / STRIKE_EVERY);
                    else holdFacing(position().add(aim));
                }));

        // He rushes up to 12 blocks along a warning line at his target, as far as he can go: his gap closer. He starts it
        // only with at least 2 blocks he can walk before him; the AI's pick, the gap-closer rule and the combo (whose
        // first link it is) all check that condition. The check walks the same half-block samples his line is measured
        // with, so a lunge that starts always draws a line of at least 2 blocks.
        attacks.add(BossAttack.of("ascendant_lunge").phases(0, 3).range(4, 24).cooldown(120).weight(10).gapCloser()
                .windup(LUNGE_WINDUP).active(LUNGE_ACTIVE).recovery(LUNGE_RECOVERY)
                .when((b, t) -> motion.canWalk(flat(position(), t.position()), LUNGE_MIN))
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
                            voids.leaveShadow(lunge.zone(swept), AscendantDamage.LUNGE, false);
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
                        voids.leaveShadow(Telegraph.ring(aimTo, SLAM_RADIUS, RING_RADIUS), AscendantDamage.VERDICT_RING, false);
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
                .onImpact((b, t, i) -> {
                    riposteOpen = true;
                    riposteSince = level().getGameTime();
                })
                .onTick((b, t, i) -> {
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
        if (n == 2) voids.leaveShadow(cone.zone(), crownDamage(2), false); // the last strike's cone (decision E5)
        if (n < 2) {
            crownStep = motion.canWalk(aim, CROWN_STEP) ? position().add(aim.scale(CROWN_STEP)) : position();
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
     * Crown Strike's step to {@code to} (flat), checked again as he takes it ({@link KnightMotion#walk}: ground under him,
     * his box clear), moved with vanilla's collision; a step that no longer fits (a hole opened, a block placed) is not
     * taken.
     */
    private void stepTo(Vec3 to) {
        Vec3 by = new Vec3(to.x - getX(), 0, to.z - getZ());
        double d = by.horizontalDistance();
        if (d > 1e-6 && motion.canWalk(by.scale(1 / d), d)) move(MoverType.SELF, by);
    }

    /** How far a lunge from {@code from} along {@code dir} goes: up to 12 blocks, as far as he walks ({@link KnightMotion#walk}). */
    double lungeReach(Vec3 from, Vec3 dir) {
        return motion.walk(from, from.y, dir, LUNGE_LENGTH);
    }

    /**
     * One tick of the lunge's slide (as StormTitan.dashStep): its share of the line, checked again from where he stands
     * ({@link KnightMotion#walk}: a hole that opened in the windup, a block placed since, stops him at its edge, and the
     * slide ends there), moved with vanilla's collision; then the way he has swept so far is hit, each player once a lunge
     * ({@link #hit}: a hit the victim's immunity swallowed is tried again on the next tick). Nothing beyond where he got
     * is hit, so a player behind a wall that stopped him is safe. Returns how far along the line he has swept.
     */
    private double lungeStep(Line line) {
        if (!lungeStopped) {
            double done = line.along(position());
            double want = Math.min(line.length(), done + line.length() / LUNGE_ACTIVE) - done;
            if (want > 1e-6) {
                double ok = motion.walk(position(), getY(), line.dir(), want);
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
     * blocks towards it; where his body does not fit there ({@link KnightMotion#restAt}, from the target's feet), half a
     * block at a time back towards him, the first spot where it does, inside the leash and within his leap's height
     * ({@link #VERDICT_HEIGHT}) of him. Where none does, where he stands. The warning is drawn round it, and the hits
     * come from exactly there ({@link #verdictHits}): one origin, at his rest height.
     */
    Vec3 verdictLanding(LivingEntity t) {
        Vec3 at = motion.restToward(t, VERDICT_LEAP);
        return at != null ? at : position();
    }

    /**
     * Verdict's impact: the landing checked again ({@link KnightMotion#restAt}: a hole opened, a pillar risen or a block
     * placed since the warning) and taken. Returns whether he landed where the warning showed; a leap onto the spot he
     * stands on, with the warning round him, always does. Where the landing no longer fits he stays where he stands and
     * the slam fizzles, with no hit at all: the warning is the contract, and a player never takes damage outside a drawn
     * zone.
     */
    private boolean verdictLand(Vec3 to) {
        if (Math.hypot(to.x - getX(), to.z - getZ()) < 1e-6) return true;
        double h = motion.restAt(to, to.y, VERDICT_DEPTH);
        if (Double.isNaN(h) || Math.abs(h - getY()) > VERDICT_HEIGHT || !motion.inLeash(to)) return false;
        moveTo(to.x, h, to.z, getYRot(), getXRot());
        return true;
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
     * attacker recorded once if they strike him now ({@link #strikesNow}). The blow only: a projectile is left to vanilla's
     * refused hit, as the Sentinel Construct leaves it, so an arrow or a trident bounces off and keeps its item (a Loyalty
     * trident comes home) and an ender pearl still takes its thrower. Damage without a player attacker, and anything that
     * bypasses invulnerability, goes on as ever.
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (riposteOpen && !level().isClientSide && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !inScene()
                && !isDeadOrDying() && src.getEntity() instanceof Player p && !isAlly(p)) {
            if (strikesNow(src)) riposteHitters.add(p.getUUID());
            playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 1.4f);
            return false;
        }
        return super.hurt(src, amount);
    }

    /**
     * Whether a player's damage in the open window is a blow struck in it: not what an earlier hit left behind
     * ({@link SideHits#leftBehind}), and no projectile that was in the air before it opened (an arrow has ticked once for each
     * tick since it was loosed). So whoever stops in his windup is not answered, an archer as little as a swordsman.
     */
    private boolean strikesNow(DamageSource src) {
        if (SideHits.leftBehind(src)) return false;
        return !(src.getDirectEntity() instanceof Projectile shot) || shot.tickCount <= level().getGameTime() - riposteSince;
    }

    /**
     * Every AI tick outside scenes: "the riposte was the last" ends with another attack; the realm of the phase is set up
     * when it is not (decision E8: after the intro or the TRANSITION, or after a reload) and its signature ticks; in the
     * Void realm a fall of his through a hole ends back on his home ({@link VoidRealm#voidFallGuard}).
     */
    @Override
    protected void passiveTick(LivingEntity target) {
        BossAttack a = currentAttack();
        if (a != null && !a.id.equals("riposte_stance")) riposteLast = false;
        int p = phase();
        if (p < ASCENDED && realmUp != p) setUpRealm(p);
        if (realmUp >= 0 && !quiet) realmTick(target);
        if (realmUp == VOID) voids.voidFallGuard(throne());
    }

    /** The next TRANSITION begins: the realm in place goes, whichever it is (decision E4b: skipped realms never stood). */
    @Override
    protected void onPhaseChange(int newPhase) {
        tearDownRealm();
    }

    // ---- the realms (decisions E4b, E7, E8) ------------------------------------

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
    /** The two Ender pylons' columns and their end rods. */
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
     * The standing realm's own warnings, owned by no attack (a pylon's beam line; a constellation's lines and
     * stars; a void hole's square and a shadow): discarded at its teardown, as the hit they warn of never comes
     * then (the realm's epoch), so no warning outlives its realm.
     */
    private final List<WarningZone> realmZones = new ArrayList<>();
    /** The realms set up, in order (a skipped realm never is). */
    private final List<Integer> realmLog = new ArrayList<>();
    /**
     * His four realms, one of each for his whole life: made in {@link #registerAttacks}, which the framework's
     * constructor calls before his fields are initialised, so these have no initialiser.
     */
    private ElementsRealm elements;
    private EnderRealm ender;
    private StarsRealm stars;
    private VoidRealm voids;
    /** His ascended form (stage 5), one for his whole life: made in {@link #registerAttacks}, so it has no initialiser. */
    private Finale finale;
    /** His ascended form's own moves: made in {@link #registerAttacks}, so it has no initialiser. */
    private AscendedMoves ascendedMoves;
    /** His giant variants of his realms' moves: made in {@link #registerAttacks}, so it has no initialiser. */
    private GiantMoves giantMoves;
    /** His ultimate, the Last Ascension: made in {@link #registerAttacks}, so it has no initialiser. */
    private LastAscension lastAscension;

    public int realmUp() {
        return realmUp;
    }

    @Override
    public Finale finale() {
        return finale;
    }

    @Override
    public void moveSelf(Vec3 by) {
        move(MoverType.SELF, by);
    }

    /**
     * Whether he flies now: his ascended form (the AI's flying rule is off for him then). For the tests. Server only: the
     * ascended state is not synced.
     */
    @Override
    public boolean flies() {
        return canFlyToTarget();
    }

    /**
     * In his ascended form he flies after fliers (decision F): the AI's flying rule never grounds them. Server only: the
     * ascended state is not synced.
     */
    @Override
    protected boolean canFlyToTarget() {
        return phase() >= ASCENDED && finale.ascended();
    }

    /**
     * The hiding rule's answer (the framework's: a blink beside the hidden target), and in flight his guard at once, so he
     * is back inside his flight's bounds before the same AI step picks a move: a stage-5 move never starts from the
     * target's feet.
     */
    @Override
    protected boolean onTargetHidden(LivingEntity target) {
        boolean answered = super.onTargetHidden(target);
        if (answered && flies()) finale.motion().guard();
        return answered;
    }

    /**
     * In his ascended form he flies by his velocity alone (as FlyingBoss), moved with collision, keeping 0.91 of it; with
     * no AI (NoAi) he stays still, as vanilla keeps every mob it does not control.
     */
    @Override
    public void travel(Vec3 input) {
        if (!canFlyToTarget() || !isControlledByLocalInstance()) {
            super.travel(input);
            return;
        }
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.91));
    }

    /**
     * The framework's goals, but his chase walks only the knight (decision F): in his ascended form he flies
     * ({@link Finale}). The framework's constructor calls this before his fields exist: the goal reads them when it runs.
     */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g -> g instanceof BossChaseGoal);
        goalSelector.addGoal(2, new BossChaseGoal(this) {
            @Override
            public boolean canUse() {
                return !canFlyToTarget() && super.canUse();
            }
        });
    }

    /** The realm of realm phase {@code p} (0 to 3), or null for none. */
    private @Nullable KnightRealm realmOf(int p) {
        return switch (p) {
            case 0 -> elements;
            case 1 -> ender;
            case 2 -> stars;
            case 3 -> voids;
            default -> null;
        };
    }

    @Override
    public int realmEpoch() {
        return realmEpoch;
    }

    /**
     * A warning of the standing realm's own joins the list its teardown discards; the warnings that ran out leave it first,
     * so it keeps only the standing ones. A null (no zone shown) adds nothing. Nobody outside can clear the list.
     */
    @Override
    public void addRealmZone(@Nullable WarningZone zone) {
        realmZones.removeIf(WarningZone::isRemoved);
        if (zone != null) realmZones.add(zone);
    }

    /**
     * A lingering zone of the standing realm joins the list its teardown discards; the zones that burnt out leave it first,
     * so it keeps only the standing ones.
     */
    @Override
    public void addRealmHazard(Hazard hazard) {
        realmHazards.removeIf(Hazard::gone);
        realmHazards.add(hazard);
    }

    /**
     * Tests: the realm held. Its signature beats are held (pylon beams, constellations, hole patterns, the blade's hints),
     * so only what a test calls happens, and its clock stands still ({@link #realmTicks}), so the blade keeps its element:
     * frost from the setup, or the one {@link #forceElement} or {@link #realmClock} gave it (a kit test that runs past 240
     * ticks still strikes with frost, never with the tide's push or a storm jump). Let go, the clock runs on from where it
     * stood. The arena changes stay, and the arena's upkeep keeps running while it is held: the Ender realm still raises a
     * pillar column or a pylon that a creature kept from rising, and arms that pylon (EnderRealm.enderUpkeep), since that
     * keeps the arena and is no signature beat. No echoes arrive with a realm set up while it is held
     * ({@link Echoes}). Not saved.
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
     * The realm of phase {@code p} set up: the floor its own again, the clock from now, the lamp lit, the realm's arena,
     * and its echoes arrive ({@link Echoes#arrive}; not while quiet holds the realm). After a reload the saved
     * realm of the same phase ({@link #pendingRealm}) carries on: its clock goes on from where it stood (the blade's
     * element, the pylons' and the constellations' beats keep their rhythm) and the realm is raised again from its saved
     * state (the Ender realm's rods and marked spots, the Void realm's holes in flight); no new echoes come then, as the
     * realm's own come back with their chunks (each saves its flag, its tint, its life and its knight).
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
        KnightRealm r = realmOf(p);
        if (r != null) r.setUp(saved != null && saved.contains(r.key(), Tag.TAG_COMPOUND) ? saved.getCompound(r.key()) : null);
        if (!quiet && saved == null) Echoes.arrive(this, p);
    }

    /**
     * The standing realm goes: its beats stop (the realm's epoch), its lingering zones go, its echoes vanish
     * ({@link Echoes#vanish}), its warnings go, its arena edits are restored. The Void realm's restore closes its holes,
     * so its fall guard runs once more after it: a hole that closed round him leaves him on his home, not in the floor.
     */
    private void tearDownRealm() {
        int was = realmUp;
        BlockPos c = realmThrone;
        realmEpoch++;
        for (Hazard z : realmHazards) z.discard();
        realmHazards.clear();
        Echoes.vanish(this);
        for (WarningZone z : realmZones) z.discard();
        realmZones.clear();
        clearRealmTags();
        realmUp = -1;
        realmThrone = null;
        if (was == VOID) voids.voidFallGuard(c);
    }

    private void clearRealmTags() {
        for (String tag : realmTags()) arena().expire(tag);
    }

    private void realmTick(@Nullable LivingEntity target) {
        KnightRealm r = realmOf(realmUp);
        if (r != null) r.tick(target);
    }

    /**
     * A realm's gate lamp lit, when the throne's lamp of that realm stands there (decision E8): the throne's own signal of
     * the standing realm, no change of its ground, so it is lit as an arena signal ({@link ArenaEdits#signal}), even where
     * the arena refuses his other changes (mob griefing off, arena changes off). It is recorded as every edit of his, so
     * it goes dark as they are restored: at the teardown (its tag expires), at the end of his DEATH scene, when he is
     * removed (the run's end), and after a reload or a crash from the saved record (his setup expires it before it lights
     * the lamp again; the safety sweep, or the slot placed anew, for a knight who never comes back).
     */
    private void lightLamp(Realm realm) {
        BlockPos c = throne();
        if (c == null) return;
        BlockPos at = c.offset(ZenithArena.lamp(realm));
        BlockState s = level().getBlockState(at);
        if (s.is(ZenithBlocks.ZENITH_LAMP.get()) && s.getValue(ZenithLampBlock.REALM) == realm) {
            arena().signal(at, s.setValue(ZenithLampBlock.LIT, true), TAG_LAMPS, ArenaEditData.FOREVER);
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

    public static boolean zenithFloor(BlockState s) {
        return s.is(ZenithBlocks.ZENITH_STONE.get()) || s.is(ZenithBlocks.ZENITH_SEAM_STONE.get());
    }

    /** The ticks a realm's floor change takes to spread from its inner edge to its outer one ({@link #spreadOverFloor}). */
    public static final int REALM_SPREAD_TICKS = 12;

    /**
     * A realm's floor change spreading outward ring by ring, the way the Frost Titan's freeze spreads (SpreadingRings),
     * for every realm that reskins the floor (the Elements quarters, the Stars realm's star glass, the Void realm's cracked ring): the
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

    // ---- the realms' own state, answered by their classes -------------------------------------

    /** The blade's element now; null outside the Elements realm. */
    public @Nullable Element element() {
        return realmUp == 0 ? ElementsRealm.elementAt(realmTicks()) : null;
    }

    /**
     * Tests: the blade turned to {@code e} now ({@link #realmClock} at the start of e's 240 ticks: its rhythm goes on from
     * there, or stands still while {@link #quiet} holds the realm).
     */
    public void forceElement(Element e) {
        if (realmUp == 0) realmClock((long) e.ordinal() * ElementsRealm.ELEMENT_TICKS);
    }

    /** The burning patches' life ({@link ElementsRealm#magmaTicks}). */
    public int magmaTicks() {
        return elements.magmaTicks();
    }

    /** Pylon k's end rods standing now ({@link EnderRealm#rods}). */
    public List<BlockPos> rods(int k) {
        return ender.rods(k);
    }

    /** Whether pylon k is armed while the Ender realm stands ({@link EnderRealm#armed}). */
    public boolean armed(int k) {
        return ender.armed(k);
    }

    /** Whether pylon k is a marked spot while the Ender realm stands ({@link EnderRealm#marked}). */
    public boolean marked(int k) {
        return ender.marked(k);
    }

    /** The beam's afterglow ({@link EnderRealm#afterglowTicks}). */
    public int afterglowTicks() {
        return ender.afterglowTicks();
    }

    /** Tests: a pylon's beam from {@code from} along the flat unit {@code dir} ({@link EnderRealm#beam}). */
    public void beam(Vec3 from, Vec3 dir) {
        ender.beam(from, dir);
    }

    /** Tests: a constellation round his home's middle, warned {@code warning} ticks ({@link StarsRealm#constellation}). */
    public void constellation(Constellation k, int warning) {
        stars.constellation(k, warning);
    }

    /**
     * The constellation drawn last in the standing Stars realm ({@link StarsRealm#lastConstellation}), or null: none drawn
     * yet, or the Stars realm does not stand. Read only: what its warning shows (the arena proof of its gaps reads it).
     */
    public @Nullable Constellation lastConstellation() {
        return realmUp == STARS ? stars.lastConstellation() : null;
    }

    /** The open holes' life ({@link VoidRealm#holeOpenTicks}). */
    public int holeOpenTicks() {
        return voids.holeOpenTicks();
    }

    /** Tests: a hole pattern at {@code centres} ({@link VoidRealm#openHoles}). */
    public void openHoles(List<BlockPos> centres) {
        voids.openHoles(centres);
    }

    // ---- his services to the realms (RealmHost) -----------------------------------------------

    @Override
    public CelestialBoss boss() {
        return this;
    }

    /**
     * The players shown the shadow's line this fight ({@link #hintFirstShadow}): the fight's state, kept on him, not the
     * Void realm's. Not saved: a fight in the Zenith never goes on across a reload (a server stop calls the ascent off, and
     * a knight whose run is gone is discarded), so only a knight summoned outside a run and reloaded in his Void realm
     * shows the line once more.
     */
    private final Set<UUID> shadowShown = new HashSet<>();

    /**
     * The shadow's line (decision J: "dodge twice") on the action bar of each player near him (as {@link #hint}) who has
     * not seen it this fight: with his first shadow, and at a later one ({@link VoidRealm#leaveShadow}) only to a player
     * who was not near for an earlier one (far off on the throne, or come later). So each player sees it once.
     */
    @Override
    public void hintFirstShadow() {
        Component line = null;
        for (Player p : playersNear(48)) {
            if (!shadowShown.add(p.getUUID())) continue;
            if (line == null) line = Component.translatable("message.celestialascent.hint.void_shadow").withColor(stageColor());
            p.displayClientMessage(line, true);
        }
    }

    /** A run of his ascended form that took a Shadow Echo charge ({@link Finale#startRun}); never in a realm. */
    @Override
    public boolean shadowedRun() {
        return phase() >= ASCENDED && finale.shadowedRun();
    }

    @Override
    public void leaveShadow(Telegraph zone, float damage, boolean hazard, double up) {
        voids.leaveShadow(zone, damage, hazard, up);
    }

    @Override
    public void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double up) {
        voids.leaveShadow(zones, damage, hazard, up);
    }

    @Override
    public void leaveShadow(Telegraph zone, float damage, boolean hazard, double down, double up) {
        voids.leaveShadow(List.of(zone), damage, hazard, down, up);
    }

    @Override
    public void elementOn(Element el, LivingEntity e, float damage, Vec3 from, Predicate<? super Player> jumpTo) {
        elements.elementOn(el, e, damage, from, jumpTo);
    }

    @Override
    public void ultimateHit(Runnable r) {
        asUltimate(r);
    }

    /**
     * His poise cannot stagger the Last Ascension away at any point of it, its recovery included (decision B5): a group
     * cannot cut the charge short by damage, the seals are its answer. Its poise is still recorded. The one stagger is
     * the framework's, when it completes (after every ultimate), so it always comes at its end, and a group that presses
     * him harder never shortens the opening it gives (its recovery, then the stagger). That stagger starts the lockout
     * afresh (CelestialBoss.STAGGER_LOCKOUT, 400 ticks, far longer than the poise's window of 60), so the poise the attack
     * took cannot stagger him a second time after it.
     */
    @Override
    public boolean poiseLocked() {
        BossAttack a = currentAttack();
        return a != null && a.id.equals(LastAscension.ID);
    }

    /**
     * The ground under a point for a zone of his: as every boss's in his realms (looked for from his own height); in his
     * ascended form his form's ground under the point ({@link Finale#finaleGround}, decision C), never from his height in
     * flight, so what a realm's rider lays in stage 5 (the giant cascade's magma patch) lies on the floor under its victim.
     */
    @Override
    public Vec3 floor(Vec3 p) {
        return phase() >= ASCENDED ? finale.finaleGround(p) : super.floor(p);
    }

    /** As the framework's, open to his realms (Starfall's columns). */
    @Override
    public List<LivingEntity> enemiesInColumn(Telegraph zone, double up) {
        return super.enemiesInColumn(zone, up);
    }

    /** As the framework's, open to his moves: a column that reaches under the islands (FinaleMoves.columnDepth). */
    @Override
    public List<LivingEntity> enemiesInColumn(Telegraph zone, double down, double up) {
        return super.enemiesInColumn(zone, down, up);
    }

    /** Coloured dust (0xRRGGBB) for the players near. */
    public void dust(Vec3 at, int colour, int count, double spread) {
        Vector3f c = new Vector3f(((colour >> 16) & 255) / 255f, ((colour >> 8) & 255) / 255f, (colour & 255) / 255f);
        particles(new DustParticleOptions(c, 1.6f), at, count, spread);
    }

    public void particles(ParticleOptions type, Vec3 at, int count, double spread) {
        if (level() instanceof ServerLevel sl) sl.sendParticles(type, at.x, at.y, at.z, count, spread, spread * 0.5, spread, 0.02);
    }

    // ---- the run link (decision E9) ----------------------------------------------------------

    @Override public @Nullable UUID runId() { return runId; }
    @Override public void setRunId(@Nullable UUID run) { this.runId = run; }

    /**
     * In a Zenith run (B3a decision H) each participant's loot goes through the Trial's give/owe path: only to one still
     * active in the run, alive and inside the arena at the payout. Their loot is never dropped (the inventory, else owed); the
     * XP orbs, and the plain loot drop when no participant qualifies, still land at the drop spot as for any boss, and
     * {@code TrialFlow.end} discards what is left. Summoned outside a run: as every boss. It answers whether it handed the
     * stack over: a refused participant online has their trophy claim given back (CelestialBoss.releaseUnpaidTrophies),
     * not spent for nothing; one offline at his payout keeps it spent (B2a's known limit, BALANCE.md).
     */
    @Override
    protected boolean giveLoot(ServerLevel sl, UUID id, @Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (runId == null) return super.giveLoot(sl, id, sp, here, stack);
        TrialRun run = TrialRuns.get(sl.getServer()).byId(runId);
        if (run == null || sp == null || !sp.isAlive() || !run.isActive(id) || !sp.level().dimension().equals(run.arena().level())
                || !run.arena().inside(sp.position())) {
            return false; // refused (decision H): their trophy claim is given back by the payout
        }
        TrialRewards.giveOrOwe(sp, stack);
        return true;
    }

    /**
     * His death: once it has really come (an event may cancel it), his echoes vanish ({@link Echoes#vanish}); the echoes
     * vanished at the break already (its teardown), and this takes any left of a death in a realm. The framework's death
     * has sent his minions off by then, an echo among them discarded ({@link BossMinion#dieWithBoss}); this takes his Void
     * wraiths. He lets his realm seals go (each is discarded on its next tick). His blade lets its element go: a dying
     * knight takes no AI step to sync it ({@link #customServerAiStep}), so one killed in the Elements realm would hold its
     * colour through his DEATH scene.
     */
    @Override
    public void die(DamageSource src) {
        boolean wasDead = dead;
        super.die(src);
        if (!level().isClientSide && !wasDead && dead) {
            Echoes.vanish(this);
            finale.letSealsGo();
            setBladeElement((byte) -1);
        }
    }

    /**
     * Removed for good (not unloaded): his echoes go with him at once, as the framework sends his minions off, and he lets
     * his realm seals go (each is discarded on its next tick).
     */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
            Echoes.vanish(this);
            finale.letSealsGo();
        }
        super.remove(reason);
    }

    /**
     * The framework's AI step, then in stage 5 his ascended form's ({@link Finale#step}: the break's beats in its scene,
     * his flight after it); each step ends with the blade's element synced to the clients ({@link #bladeElement}).
     */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        finale.step(getTarget());
        syncBlade();
    }

    // ---- saving ------------------------------------------------------------------------------

    /**
     * His run link, and the standing realm so that a reload keeps its rhythm: {@code Realm} holds its {@code Phase}, its
     * clock ({@code Ticks}, {@link #realmTicks}: the blade's element, the pylons' and the constellations' beats all count
     * from it) and a compound of its own for each realm with more to keep ({@code Ender}: {@link EnderRealm#save};
     * {@code Void}: {@link VoidRealm#save}). A knight saved again before his realm is set up after a reload keeps what
     * still waits.
     */
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (runId != null) tag.putUUID("RunId", runId);
        tag.putFloat("Scale", formScale());
        finale.save(tag);
        if (realmUp >= 0) {
            CompoundTag realm = new CompoundTag();
            realm.putInt("Phase", realmUp);
            realm.putLong("Ticks", realmTicks());
            KnightRealm r = realmOf(realmUp);
            CompoundTag own = r != null ? r.save() : null;
            if (own != null) realm.put(r.key(), own);
            tag.put("Realm", realm);
        } else if (pendingRealm != null) {
            tag.put("Realm", pendingRealm.copy());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        runId = tag.hasUUID("RunId") ? tag.getUUID("RunId") : null;
        setFormScale(tag.contains("Scale", Tag.TAG_FLOAT) ? tag.getFloat("Scale") : 1f);
        finale.load(tag);
        pendingRealm = tag.contains("Realm", Tag.TAG_COMPOUND) ? tag.getCompound("Realm").copy() : null;
    }
}
