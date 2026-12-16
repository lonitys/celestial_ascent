package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAnimations;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.CelestialBoss.AnimState;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Boss animations (boss overhaul, Task 9): every boss's and minion's animation file has what its controllers play (the
 * contract in {@link CelestialBoss}'s and {@link BossMinion}'s class docs), the main controller's priorities follow the
 * synced state (no animation outlives its scene or stagger), and the client's hurt flinch keeps its cooldown.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AnimationTests {
    private AnimationTests() {}

    /** The bosses of 1.x, at least, must be found (more are checked without being listed here). */
    private static final int MIN_BOSSES = 10;

    // ------------------------------------------------------------------ completeness

    /**
     * The animations in an entity's animation file and their lengths in ticks (animation_length x 20), read from the
     * mod's own resources (client assets); null without a file.
     */
    static Map<String, Float> animationClips(String model) {
        return com.celestialascent.boss.BossClips.read(model);
    }

    /**
     * What a boss's animation file (its clips and their lengths in ticks) lacks for these attacks:
     * <ul>
     *   <li>every animated attack's animation ({@link BossAttack#animationName()}) and, for one that skips its windup in
     *       a chain, its "attack.&lt;id&gt;_chain";</li>
     *   <li>every base and scene animation the main controller plays must resolve through its fallback chain
     *       ({@link CelestialBoss#animationChain}), so must the shared grounding pulse's;</li>
     *   <li>with {@code strict} (a converted boss, {@link CelestialBoss#fullAnimationSet()}): the whole 2.0 set itself, no
     *       fallbacks; every attack plays its own "attack.&lt;id&gt;" (no other attack's clip, ultimates included, spec 2);
     *       and every clip lasts its attack ({@code length >= duration()}, a chained clip from the impact on).</li>
     * </ul>
     */
    static List<String> missingAnimations(CelestialBoss boss, List<BossAttack> attacks, Map<String, Float> clips, boolean strict) {
        Set<String> missing = new LinkedHashSet<>();
        for (BossAttack a : attacks) {
            if (!a.isAnimated()) continue;
            String clip = a.animationName(), own = "attack." + a.id;
            if (!clips.containsKey(clip)) missing.add(clip);
            if (a.skipsWindupInChain() && !clips.containsKey(a.chainAnimationName())) missing.add(a.chainAnimationName());
            if (!strict) continue;
            if (!clip.equals(own)) missing.add(own + " (plays " + clip + ")");
            if (clips.containsKey(clip) && clips.get(clip) < a.duration()) {
                missing.add(clip + ": " + Math.round(clips.get(clip)) + " < " + a.duration() + " ticks of " + a.id);
            }
            int afterImpact = a.duration() - a.impactTick();
            if (a.skipsWindupInChain() && clips.containsKey(a.chainAnimationName()) && clips.get(a.chainAnimationName()) < afterImpact) {
                missing.add(a.chainAnimationName() + ": " + Math.round(clips.get(a.chainAnimationName())) + " < " + afterImpact + " ticks");
            }
        }
        List<String> chained = new ArrayList<>(boss.fullAnimationNames());
        chained.add(BossAi.GROUNDING_PULSE.animationName());
        for (String name : chained) {
            List<String> chain = boss.animationChain(name);
            if (BossAnimations.pick(chain, clips::containsKey) == null) missing.add(String.join(" / ", chain));
        }
        if (strict) {
            for (String name : boss.fullAnimationNames()) {
                if (!clips.containsKey(name)) missing.add(name);
            }
        }
        return new ArrayList<>(missing);
    }

    /**
     * Every boss's animation file (assets/celestialascent/animations/entity/&lt;entity id&gt;.animation.json) has its attacks'
     * animations, the chained links', the 1.x base set its fallbacks lead to, and, once converted, the full 2.0 set
     * with an own, long enough clip per attack; every minion's has the minion set ({@link BossMinion#animationNames()}).
     * Each boss and minion of the mod is found in the entity registry, so a new one is checked too.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void animationSetsComplete(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        int bosses = 0, minions = 0, attacks = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = EntityType.getKey(type);
            if (!id.getNamespace().equals(CelestialAscent.MODID)) continue;
            Entity e = type.create(h.getLevel());
            if (!(e instanceof CelestialBoss) && !(e instanceof BossMinion)) continue;
            Map<String, Float> clips = animationClips(id.getPath());
            if (clips == null) {
                problems.add(id + ": no animation file");
                continue;
            }
            if (e instanceof CelestialBoss boss) {
                bosses++;
                attacks += boss.moveset().size();
                List<String> missing = missingAnimations(boss, boss.moveset(), clips, boss.fullAnimationSet());
                if (!missing.isEmpty()) problems.add(id + (boss.fullAnimationSet() ? " (converted)" : "") + " lacks " + missing);
            } else if (e instanceof BossMinion minion) {
                minions++;
                List<String> missing = new ArrayList<>(minion.animationNames());
                missing.removeAll(clips.keySet());
                if (!missing.isEmpty()) problems.add(id + " (minion) lacks " + missing);
            }
        }
        h.assertTrue(bosses >= MIN_BOSSES, "bosses checked, was " + bosses);
        h.assertTrue(minions >= 1, "at least one minion checked, was " + minions);
        h.assertTrue(attacks >= 4 * MIN_BOSSES, "attacks checked, was " + attacks);
        CoreTests.eq(h, List.of(), problems, "animation files");
        h.succeed();
    }

    /**
     * The clips of an animation file ({@code animations}, its "animations" object) that key the rotation of one of
     * {@code bones}, as "clip/bone".
     */
    static List<String> keyedRotations(com.google.gson.JsonObject animations, List<String> bones) {
        List<String> keyed = new ArrayList<>();
        for (String name : animations.keySet()) {
            com.google.gson.JsonObject clip = animations.getAsJsonObject(name).getAsJsonObject("bones");
            if (clip == null) continue;
            for (String bone : bones) {
                if (clip.has(bone) && clip.getAsJsonObject(bone).has("rotation")) keyed.add(name + "/" + bone);
            }
        }
        return keyed;
    }

    /**
     * No clip of a boss's animation file keys the rotation of one of its spinning bones
     * ({@link CelestialBoss#spinningBones()}: client.HeadLookModel turns them after the clips). Every blend ("main"'s
     * and the attack controller's blend-in alike) would turn a keyed one back the long way, the legacy "phase" clip's
     * too (the grounding pulse falls back to it). Every boss of the mod with spinning bones is found in the entity
     * registry, so a new adopter is checked as well. The check itself is shown on a synthetic file first.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void spinningBonesAreNeverKeyed(GameTestHelper h) {
        com.google.gson.JsonObject sample = com.google.gson.JsonParser.parseString(
                "{\"a\":{\"bones\":{\"ring\":{\"rotation\":[0,1,0]},\"arm\":{\"rotation\":[1,0,0]}}},"
                        + "\"b\":{\"bones\":{\"ring\":{\"position\":[0,1,0]}}},\"c\":{}}").getAsJsonObject();
        CoreTests.eq(h, List.of("a/ring"), keyedRotations(sample, List.of("ring")), "the check on a synthetic file");
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = EntityType.getKey(type);
            if (!id.getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss boss) || boss.spinningBones().isEmpty()) continue;
            checked++;
            List<String> bones = boss.spinningBones().stream().map(CelestialBoss.SpinningBone::bone).toList();
            java.nio.file.Path file = net.neoforged.fml.ModList.get().getModFileById(CelestialAscent.MODID).getFile()
                    .findResource("assets", CelestialAscent.MODID, "animations", "entity", id.getPath() + ".animation.json");
            try {
                com.google.gson.JsonObject anims = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file))
                        .getAsJsonObject().getAsJsonObject("animations");
                for (String k : keyedRotations(anims, bones)) problems.add(id.getPath() + ": " + k);
            } catch (java.io.IOException | RuntimeException e) {
                problems.add(id.getPath() + ": unreadable animation file (" + e + ")");
            }
        }
        h.assertTrue(checked >= 4, "bosses with spinning bones checked (the Storm Titan, the Seraph, the Herald, the Sovereign), was "
                + checked);
        CoreTests.eq(h, List.of(), problems, "clips that key a spinning bone's rotation");
        h.succeed();
    }

    /**
     * The checker cannot pass by checking nothing, shown on synthetic attacks and clips (not a real moveset, which the
     * bosses' conversions change): with a 1.x file (idle, the move, death, phase and the attacks), the strict check of a
     * converted boss reports exactly the rest of the 2.0 set plus an attack reusing another's clip (also too short for
     * it), while the lenient one is satisfied. Clips shorter than their attack, chained clips shorter than the part after
     * the impact, missing attack and chain clips and a file without "phase" are reported. An unconverted boss's own file
     * fails the strict check.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void strictAnimationCheckIsNotVacuous(GameTestHelper h) {
        CelestialBoss titan = Titans.FROST_TITAN.get().create(h.getLevel());
        String move = titan.moveAnimationName();
        BossAttack strike = BossAttack.of("probe_strike").windup(10).active(5).recovery(5); // 20 ticks
        BossAttack link = BossAttack.of("probe_link").windup(6).active(2).recovery(4).chainSkipsWindup(); // 12, 6 after the impact
        BossAttack ultimate = BossAttack.of("probe_ultimate").ultimate().duration(30).animation("attack.probe_strike");
        List<BossAttack> attacks = List.of(strike, link, ultimate);
        Map<String, Float> legacy = new HashMap<>(Map.of("idle", 60f, move, 40f, "death", 140f, "phase", 40f,
                "attack.probe_strike", 20f, "attack.probe_link", 12f, "attack.probe_link_chain", 6f));

        CoreTests.eq(h, List.of(), missingAnimations(titan, attacks, legacy, false), "lenient check of the 1.x set");
        CoreTests.eq(h, List.of("attack.probe_ultimate (plays attack.probe_strike)", "attack.probe_strike: 20 < 30 ticks of probe_ultimate",
                        "idle_p2", "idle_p3", move + "_p2", move + "_p3", "intro", "phase2", "phase3", "stagger"),
                missingAnimations(titan, attacks, legacy, true), "strict check of the 1.x set");
        // A boss with a fourth and a fifth look (the First Ascendant's realms and his ascended form): the strict check asks for
        // its fourth and fifth idle, walk and change.
        CelestialBoss knight = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CoreTests.eq(h, List.of("idle_p2", "idle_p3", "idle_p4", "idle_p5", "walk_p2", "walk_p3", "walk_p4", "walk_p5", "intro", "phase2",
                        "phase3", "phase4", "phase5", "stagger"),
                missingAnimations(knight, List.of(), Map.of("idle", 60f, "walk", 40f, "death", 140f, "phase", 40f), true),
                "strict check of a five-look 1.x set");
        knight.discard();

        Map<String, Float> shortClips = new HashMap<>(legacy);
        shortClips.put("attack.probe_link", 11f);
        shortClips.put("attack.probe_link_chain", 5f);
        CoreTests.eq(h, List.of("attack.probe_link: 11 < 12 ticks of probe_link", "attack.probe_link_chain: 5 < 6 ticks"),
                missingAnimations(titan, List.of(strike, link), shortClips, true).subList(0, 2), "strict check of short clips");

        Map<String, Float> noClips = new HashMap<>(legacy);
        noClips.remove("attack.probe_link");
        noClips.remove("attack.probe_link_chain");
        CoreTests.eq(h, List.of("attack.probe_link", "attack.probe_link_chain"), missingAnimations(titan, attacks, noClips, false),
                "an attack without its animations");

        Map<String, Float> noPhase = new HashMap<>(legacy);
        noPhase.remove("phase");
        CoreTests.eq(h, List.of("phase2 / phase", "phase3 / phase", "stagger / phase", "attack.grounding_pulse / phase"),
                missingAnimations(titan, attacks, noPhase, false), "fallbacks without phase");

        // While a boss of the mod is still unconverted (until every lane is done), its own file fails the strict check.
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = EntityType.getKey(type);
            if (!id.getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss boss) || boss.fullAnimationSet()) continue;
            Map<String, Float> own = animationClips(id.getPath());
            CoreTests.eq(h, List.of(), missingAnimations(boss, boss.moveset(), own, false), id + ", lenient");
            h.assertFalse(missingAnimations(boss, boss.moveset(), own, true).isEmpty(), id + " fails the strict check");
            break;
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ priorities

    /** A frost titan with its attacks on cooldown, aiming at a mock player in front of it (set every tick). */
    private static CelestialBoss quietBoss(GameTestHelper h, ServerPlayer[] target, boolean skipIntro) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 4)));
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 11));
        if (skipIntro) boss.skipIntro();
        boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 10_000);
        target[0] = p;
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            if (boss.isAlive()) boss.setTarget(p);
        });
        return boss;
    }

    /**
     * The main controller's state, by priority: a scene, then an attack, then the stagger, then the base loop (move or
     * idle). Each comes from synced state, so a scene's or the stagger's animation ends the tick its state does: right
     * after a stagger, an attack and a stage change the boss is back to its base loop.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 320, batch = "boss_animation")
    public static void animationStatePriorities(GameTestHelper h) {
        ServerPlayer[] p = {null};
        CelestialBoss boss = quietBoss(h, p, true);
        BossClock clock = BossClock.of(h, boss);
        CelestialBoss fresh = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(2, 1, 2)); // plays its intro
        clock.at(2, () -> {
            CoreTests.eq(h, AnimState.INTRO, fresh.animState(true), "a fresh boss in its intro");
            fresh.discard();
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "standing");
            CoreTests.eq(h, AnimState.MOVE, boss.animState(true), "walking");
            boss.forceAttack("slam", p[0]);
            CoreTests.eq(h, AnimState.ATTACK, boss.animState(true), "attacking");
        });
        int slamEnd = 2 + boss.attack("slam").duration() + 2;
        clock.at(slamEnd, () -> {
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "after the attack");
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p[0], p[0]), (float) (0.07 * boss.effectiveMaxHealth()));
            boss.addPoise(CelestialBoss.POISE_SHARE);
        });
        clock.at(slamEnd + 2, () -> {
            h.assertTrue(boss.isStaggered(), "a 7% hit on a topped-up poise staggers");
            CoreTests.eq(h, AnimState.STAGGER, boss.animState(true), "staggered (walking does not matter)");
        });
        int staggerEnd = slamEnd + 2 + CelestialBoss.STAGGER_TICKS + 2;
        clock.at(staggerEnd, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "after the stagger");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        clock.at(staggerEnd + 2, () -> CoreTests.eq(h, AnimState.TRANSITION, boss.animState(true), "changing stage"));
        int sceneEnd = staggerEnd + 2 + CelestialBoss.TRANSITION_TICKS + 2;
        clock.at(sceneEnd, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "after the stage change");
            boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, AnimState.DEATH, boss.animState(true), "dying");
            CoreTests.cleanUp(h, boss, p[0]); // its minions (from the stage change) go with it
            h.succeed();
        });
    }

    /**
     * Overlaps resolve to one state: a stage threshold crossed mid-attack cuts the attack for the TRANSITION (no longer
     * attacking); a kill mid-stagger ends the stagger for DEATH; a completed ultimate leaves the boss staggered, not
     * attacking.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "boss_animation")
    public static void stageChangeMidAttack(GameTestHelper h) {
        ServerPlayer[] p = {null};
        CelestialBoss boss = quietBoss(h, p, true);
        h.runAfterDelay(2, () -> {
            boss.forceAttack("slam", p[0]);
            CoreTests.eq(h, AnimState.ATTACK, boss.animState(false), "attacking");
        });
        h.runAfterDelay(4, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(6, () -> {
            CoreTests.eq(h, AnimState.TRANSITION, boss.animState(false), "a stage change mid-attack");
            h.assertFalse(boss.isAttacking(), "the stage change cut the attack");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /** See {@link #stageChangeMidAttack}: a kill mid-stagger. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "boss_animation")
    public static void deathMidStagger(GameTestHelper h) {
        ServerPlayer[] p = {null};
        CelestialBoss boss = quietBoss(h, p, true);
        BossClock clock = BossClock.of(h, boss);
        clock.at(2, () -> {
            boss.hurt(boss.damageSources().indirectMagic(p[0], p[0]), (float) (0.07 * boss.effectiveMaxHealth()));
            boss.addPoise(CelestialBoss.POISE_SHARE);
        });
        clock.at(4, () -> {
            CoreTests.eq(h, AnimState.STAGGER, boss.animState(false), "staggered");
            boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, AnimState.DEATH, boss.animState(false), "killed mid-stagger");
            h.assertFalse(boss.isStaggered(), "death ended the stagger");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /** See {@link #stageChangeMidAttack}: a completed ultimate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "boss_animation")
    public static void staggerAfterCompletedUltimate(GameTestHelper h) {
        ServerPlayer[] p = {null};
        CelestialBoss boss = quietBoss(h, p, true);
        BossClock clock = BossClock.of(h, boss);
        BossAttack ultimate = BossAttack.of("test_ultimate").ultimate().duration(5).noAnimation();
        clock.at(2, () -> {
            boss.forceAttack(ultimate, p[0]);
            CoreTests.eq(h, AnimState.ATTACK, boss.animState(false), "the ultimate runs");
        });
        clock.at(2 + ultimate.duration() + 2, () -> {
            CoreTests.eq(h, AnimState.STAGGER, boss.animState(false), "after a completed ultimate");
            h.assertFalse(boss.isAttacking(), "no longer attacking");
            CoreTests.cleanUp(h, boss, p[0]);
            h.succeed();
        });
    }

    /** The base and scene animations a stage plays: "idle_p2" in stage 2, "walk_p3" in stage 3, the plain names in stage 1. */
    @GameTest(template = CoreTests.FLOOR)
    public static void phaseVariantNames(GameTestHelper h) {
        CoreTests.eq(h, "idle", CelestialBoss.phaseVariant("idle", 0), "stage 1 idle");
        CoreTests.eq(h, "idle_p2", CelestialBoss.phaseVariant("idle", 1), "stage 2 idle");
        CoreTests.eq(h, "walk_p3", CelestialBoss.phaseVariant("walk", 2), "stage 3 walk");
        CoreTests.eq(h, "walk_p3", CelestialBoss.phaseVariant("walk", 4), "past the third look: the third");
        CoreTests.eq(h, "idle_p3", CelestialBoss.phaseVariant("idle", 3, 3), "three looks: the two-argument form");
        CoreTests.eq(h, "idle_p4", CelestialBoss.phaseVariant("idle", 3, 4), "a fourth look (the First Ascendant's realms)");
        CoreTests.eq(h, "walk_p4", CelestialBoss.phaseVariant("walk", 4, 4), "past the fourth look: the fourth");
        CelestialBoss titan = Titans.FROST_TITAN.get().create(h.getLevel());
        CoreTests.eq(h, List.of("idle_p3", "idle"), titan.animationChain("idle_p3"), "stage 3 idle falls back to idle");
        CoreTests.eq(h, List.of("walk_p2", "walk"), titan.animationChain("walk_p2"), "stage 2 walk falls back to walk");
        CoreTests.eq(h, List.of("intro", "idle"), titan.animationChain("intro"), "intro falls back to idle");
        CoreTests.eq(h, List.of("stagger", "phase"), titan.animationChain("stagger"), "stagger falls back to phase");
        CoreTests.eq(h, List.of("death"), titan.animationChain("death"), "death has no fallback");
        CelestialBoss seraph = com.celestialascent.stars.Stars.SERAPH.get().create(h.getLevel());
        CoreTests.eq(h, List.of("fly_p3", "fly"), seraph.animationChain("fly_p3"), "a flying boss's stage 3 move");
        h.succeed();
    }

    // ------------------------------------------------------------------ hurt flinch

    /**
     * The hurt flinch (client logic, run here on the server entity): a damage event starts it, it rises and decays to
     * nothing within {@link CelestialBoss#FLINCH_TICKS}; another event within {@link CelestialBoss#FLINCH_COOLDOWN} ticks
     * of its start does not restart it, one after does; a dying boss does not flinch.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = "boss_animation")
    public static void hurtFlinchCooldown(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 8));
        BossClock clock = BossClock.of(h, boss);
        boss.skipIntro();
        boss.setNoAi(true);
        var src = boss.damageSources().generic();
        CoreTests.eq(h, 0f, CelestialBoss.flinchCurve(0), "the curve at the hit");
        CoreTests.eq(h, 0f, CelestialBoss.flinchCurve(CelestialBoss.FLINCH_TICKS), "the curve at its end");
        h.assertTrue(CelestialBoss.flinchCurve(CelestialBoss.FLINCH_RISE) > 0.99f, "the curve peaks at its rise");
        h.assertTrue(CelestialBoss.FLINCH_TICKS <= CelestialBoss.FLINCH_COOLDOWN, "a flinch ends before the next may start");
        clock.at(2, () -> {
            CoreTests.eq(h, 0f, boss.flinch(0.5f), "no flinch before a hit");
            boss.handleDamageEvent(src);
        });
        clock.at(3, () -> h.assertTrue(boss.flinch(0.5f) > 0.5f, "flinching just after the hit, " + boss.flinch(0.5f)));
        clock.at(6, () -> boss.handleDamageEvent(src)); // within the cooldown: ignored
        clock.at(2 + CelestialBoss.FLINCH_TICKS + 1, () -> {
            CoreTests.eq(h, 0f, boss.flinch(0.5f), "the flinch is over (the second hit did not restart it)");
        });
        clock.at(2 + CelestialBoss.FLINCH_COOLDOWN + 1, () -> boss.handleDamageEvent(src));
        clock.at(2 + CelestialBoss.FLINCH_COOLDOWN + 2, () -> {
            h.assertTrue(boss.flinch(0.5f) > 0.5f, "a hit after the cooldown flinches again, " + boss.flinch(0.5f));
            boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, 0f, boss.flinch(0.5f), "no flinch while dying");
            boss.discard();
            h.succeed();
        });
    }
}
