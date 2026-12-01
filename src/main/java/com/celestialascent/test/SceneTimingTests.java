package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Scene clips fit the scene (Task 12a): the running scene's whole length is synced for every scene kind and mode, a
 * DEATH or TRANSITION clip plays faster in a shorter scene ({@link CelestialBoss#sceneSpeed}), and what the server does
 * in step with a clip's beat lands on it in every mode ({@link CelestialBoss#sceneTickOf}): the Frost Titan's death
 * still shatters in the plain 80-tick death. The clip lags come from the blends, not from numbers kept by hand.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SceneTimingTests {
    private SceneTimingTests() {}

    private static final String BATCH = "scene_timing";
    private static final String BATCH_OFF = "scene_timing_off";

    /** A survival mock player north of the titan, kept at full health; the titan's target. */
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 3)));
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        return p;
    }

    /**
     * With cinematic scenes, the synced length is each scene's whole length as it started: the full intro (a player who
     * never beat it), the stage change, the death; 0 between scenes. A converted boss's clips are as long as their scenes,
     * so each plays at speed 1, and what it does in step with a beat comes {@link CelestialBoss#clipLag()} ticks after
     * the clip's tick.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = BATCH)
    public static void sceneLengthsAreSynced(GameTestHelper h) {
        ServerPlayer p = player(h);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
        clock.at(3, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS, boss.sceneLength(), "synced intro length");
            CoreTests.eq(h, 1.0, boss.sceneSpeed(BossScene.INTRO), "the intro is never sped up");
            CoreTests.eq(h, FrostTitan.INTRO_BURST + boss.clipLag(), boss.sceneTickOf(BossScene.INTRO, FrostTitan.INTRO_BURST), "intro beat");
            boss.skipIntro();
            CoreTests.eq(h, 0, boss.sceneLength(), "no scene, no length");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(6, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change runs");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, boss.sceneLength(), "synced transition length");
            CoreTests.eq(h, (double) CelestialBoss.TRANSITION_TICKS, boss.sceneClipTicks(BossScene.TRANSITION), "phase2 clip ticks");
            CoreTests.eq(h, 1.0, boss.sceneSpeed(BossScene.TRANSITION), "a cinematic stage change at speed 1");
        });
        clock.at(80, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            CoreTests.eq(h, 0, boss.sceneLength(), "length cleared with the scene");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(82, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the death runs");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS, boss.sceneLength(), "synced death length");
            CoreTests.eq(h, (double) CelestialBoss.DEATH_TICKS, boss.sceneClipTicks(BossScene.DEATH), "death clip ticks (its file)");
            CoreTests.eq(h, 1.0, boss.sceneSpeed(BossScene.DEATH), "a cinematic death at speed 1");
            CoreTests.eq(h, FrostTitan.DEATH_SHATTER + 1 + boss.clipLag(), boss.deathShatterTick(), "the shatter, its lag after the clip's tick");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /** A minor boss plays the plain lengths whatever the config says, and its clips speed up to fit them. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = BATCH)
    public static void minorBossScenesArePlain(GameTestHelper h) {
        ServerPlayer p = player(h);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        boss.setMinorBoss(true);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
        clock.at(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(5, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "a minor boss's stage change");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, boss.sceneLength(), "its plain length");
            CoreTests.eq(h, CelestialBoss.MAX_SCENE_SPEED, boss.sceneSpeed(BossScene.TRANSITION), "70 ticks into 30: as fast as allowed");
        });
        clock.at(40, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        clock.at(42, () -> {
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "a minor boss's plain death");
            CoreTests.eq(h, 1.75, boss.sceneSpeed(BossScene.DEATH), "the 140-tick clip into 80 ticks");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The clip lags are derived from the controllers' blends for every boss (none kept by hand): an attack clip leads by
     * the "attack" blend, a scene clip lags by "main"'s blend plus the tick the state takes, and at speed 1 a scene beat
     * comes exactly that lag after the clip's tick. The speed rule itself: DEATH and TRANSITION fit the scene, from 1 to
     * 2; INTRO and the rest never change.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void clipLagsComeFromTheBlends(GameTestHelper h) {
        int bosses = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = EntityType.getKey(type);
            if (!id.getNamespace().equals(CelestialAscent.MODID) || !(type.create(h.getLevel()) instanceof CelestialBoss boss)) continue;
            bosses++;
            CoreTests.eq(h, boss.attackBlendTicks(), boss.attackClipLead(), id + ": attack lead");
            // A converted boss's clips are baked early by the lead, so its blend can be the smoother 4 ticks; a 1.x set is not.
            CoreTests.eq(h, boss.fullAnimationSet() ? CelestialBoss.ATTACK_BLEND : CelestialBoss.LEGACY_ATTACK_BLEND, boss.attackBlendTicks(),
                    id + ": attack blend");
            CoreTests.eq(h, boss.mainBlendTicks() + 1, boss.clipLag(), id + ": scene lag");
            CoreTests.eq(h, 30 + boss.clipLag(), boss.sceneTickOf(BossScene.INTRO, 30), id + ": an intro beat");
            boss.discard();
        }
        h.assertTrue(bosses >= 10, "bosses checked: " + bosses);
        CoreTests.eq(h, 1.75, CelestialBoss.sceneSpeed(BossScene.DEATH, 140, 80), "death 140 into 80");
        CoreTests.eq(h, 2.0, CelestialBoss.sceneSpeed(BossScene.TRANSITION, 70, 30), "transition 70 into 30, at most 2");
        CoreTests.eq(h, 1.0, CelestialBoss.sceneSpeed(BossScene.DEATH, 56, 80), "a short clip is never slowed down");
        CoreTests.eq(h, 1.0, CelestialBoss.sceneSpeed(BossScene.INTRO, 120, 40), "the intro is never sped up");
        CoreTests.eq(h, 1.0, CelestialBoss.sceneSpeed(BossScene.DEATH, 0, 80), "no clip, speed 1");
        h.succeed();
    }

    /** The config before {@link #plainScenesFitTheirClips} changed it, or null. */
    private static Boolean scenesBefore;

    @AfterBatch(batch = BATCH_OFF)
    public static void restoreScenes(ServerLevel level) {
        if (scenesBefore != null) ModConfig.CINEMATIC_SCENES.set(scenesBefore);
        scenesBefore = null;
    }

    /**
     * {@code fights.cinematicScenes=false}: the synced lengths are the plain 30 and 80 ticks, the clips speed up to fit
     * (the stage change as fast as allowed, the death at 1.75), and the Frost Titan's death effects reach the shatter
     * before the titan is removed: its burst of ice shards flies on the tick the faster clip shatters
     * ({@link FrostTitan#deathShatterTick()}), not 103 ticks in, after the plain death is long over. In a batch of its
     * own, since the config is global; it is put back as soon as the death has begun (the death keeps the length it
     * began with; left off, it broke a later batch's trident test), and after the batch whatever happened.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = BATCH_OFF)
    public static void plainScenesFitTheirClips(GameTestHelper h) {
        scenesBefore = ModConfig.CINEMATIC_SCENES.get();
        ModConfig.CINEMATIC_SCENES.set(false);
        ServerPlayer p = player(h);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        AABB around = new AABB(boss.blockPosition()).inflate(10);
        int[] shardsAt = {-1};
        // Fx displays standing as it dies (the stage change's ring of spikes) are not its shards.
        java.util.Set<java.util.UUID> before = new java.util.HashSet<>();
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
            if (shardsAt[0] < 0 && boss.isDeadOrDying() && !boss.isRemoved() && boss.runningFx().stream()
                    .anyMatch(f -> f.spec().kind() == com.celestialascent.core.Fx2.Kind.DEBRIS
                            && com.celestialascent.core.Fx2Shapes.debrisCount(f.spec()) == FrostTitan.DEATH_SHARDS)) {
                shardsAt[0] = boss.deathTime; // its burst of ice shards (Fx 2.0 debris)
            }
        });
        clock.at(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(5, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the plain stage change");
            CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, boss.sceneLength(), "synced plain transition length");
            CoreTests.eq(h, CelestialBoss.MAX_SCENE_SPEED, boss.sceneSpeed(BossScene.TRANSITION), "the stage change sped up");
        });
        clock.at(40, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the plain stage change is over");
            for (Display d : h.getLevel().getEntitiesOfClass(Display.class, around)) before.add(d.getUUID());
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        clock.at(42, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "the plain death");
            CoreTests.eq(h, CelestialBoss.DEATH_TICKS_PLAIN, boss.sceneLength(), "synced plain death length");
            CoreTests.eq(h, 1.75, boss.sceneSpeed(BossScene.DEATH), "the 140-tick clip into the 80-tick death");
            int shatter = boss.deathShatterTick();
            h.assertTrue(shatter < CelestialBoss.DEATH_TICKS_PLAIN - 10, "the shatter comes well before the end: " + shatter);
            CoreTests.eq(h, (int) Math.round(1 + (boss.mainBlendTicks() + FrostTitan.DEATH_SHATTER + 1) / 1.75), shatter, "the shatter tick");
            restoreScenes(h.getLevel()); // the death keeps the length it began with
        });
        clock.at(130, () -> {
            h.assertTrue(boss.isRemoved(), "removed after the plain death");
            CoreTests.eq(h, boss.deathShatterTick(), shardsAt[0], "the ice shards flew on the shatter's tick");
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }

    /**
     * Late joiners (a player who starts tracking the boss mid-scene, whose clip restarts at frame 0): the scene's start
     * is synced with its length, in the same tick, and kept through a reload; a clip that starts within
     * {@link CelestialBoss#LATE_JOIN_GRACE} ticks plays at exactly the full-length speed (what the server times its effects
     * to), a later one fits the time left (at most {@link CelestialBoss#MAX_SCENE_SPEED}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = BATCH)
    public static void lateJoinersFitTheTimeLeft(GameTestHelper h) {
        for (long early = 0; early <= CelestialBoss.LATE_JOIN_GRACE; early++) {
            CoreTests.eq(h, CelestialBoss.sceneSpeed(BossScene.DEATH, 140, 80), CelestialBoss.joinSpeed(BossScene.DEATH, 140, 80, early),
                    "a plain death joined " + early + " ticks in: the full-length speed");
            CoreTests.eq(h, 1.0, CelestialBoss.joinSpeed(BossScene.DEATH, 140, 140, early), "a cinematic death joined " + early + " ticks in");
        }
        CoreTests.eq(h, 140 / 110.0, CelestialBoss.joinSpeed(BossScene.DEATH, 140, 140, 30), "joined 30 ticks into the cinematic death");
        CoreTests.eq(h, 2.0, CelestialBoss.joinSpeed(BossScene.DEATH, 140, 140, 70), "joined halfway: twice as fast");
        CoreTests.eq(h, CelestialBoss.MAX_SCENE_SPEED, CelestialBoss.joinSpeed(BossScene.DEATH, 140, 140, 120), "late in the scene: at most 2");
        CoreTests.eq(h, CelestialBoss.MAX_SCENE_SPEED, CelestialBoss.joinSpeed(BossScene.DEATH, 140, 140, 400), "past its end: at most 2");
        CoreTests.eq(h, 1.0, CelestialBoss.joinSpeed(BossScene.INTRO, 120, 120, 60), "the intro is never sped up");
        CoreTests.eq(h, 70 / 40.0, CelestialBoss.joinSpeed(BossScene.TRANSITION, 70, 70, 30), "joined 30 ticks into a stage change");

        ServerPlayer p = player(h);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        FrostTitan[] copy = {null};
        long[] startedAt = {0};
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
        clock.at(2, () -> {
            startedAt[0] = h.getLevel().getGameTime();
            boss.setHealth(boss.getMaxHealth() * 0.6f); // the stage change starts on its next AI tick
        });
        clock.at(4, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change runs");
            CoreTests.eq(h, startedAt[0] + 1, boss.sceneStart(), "the synced start: the tick the scene began");
            // A reload mid-scene keeps when it started (the time it has run, from what is left).
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            boss.saveWithoutId(tag);
            copy[0] = Titans.FROST_TITAN.get().create(h.getLevel());
            copy[0].load(tag);
            CoreTests.eq(h, boss.sceneStart(), copy[0].sceneStart(), "the start after a reload");
            copy[0].discard();
        });
        clock.at(80, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            CoreTests.eq(h, 0L, boss.sceneStart(), "no scene, no start");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }
}
