package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAnimations;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.CelestialBoss.AnimState;
import com.celestialascent.titans.Titans;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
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

    /** Bosses and minions this mod registers; a new one is checked without being listed here. */
    private static final int BOSSES = 10;

    // ------------------------------------------------------------------ completeness

    /** The animation names in an entity's animation file, read from the mod's own resources (client assets). */
    static Set<String> animationNames(String model) {
        Path file = ModList.get().getModFileById(CelestialAscent.MODID).getFile()
                .findResource("assets", CelestialAscent.MODID, "animations", "entity", model + ".animation.json");
        if (!Files.exists(file)) return null;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            return new HashSet<>(root.getAsJsonObject("animations").keySet());
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("unreadable animation file of " + model + ": " + e, e);
        }
    }

    /**
     * What a boss's animation file lacks: every animated attack's animation ({@link BossAttack#animationName()}) and, for
     * one that skips its windup in a chain, its "attack.&lt;id&gt;_chain"; every base and scene animation the main controller
     * plays must resolve through its fallback chain ({@link CelestialBoss#animationChain}), so must the shared
     * grounding pulse's; and with {@code strict} (a converted boss, {@link CelestialBoss#fullAnimationSet()}) the whole
     * 2.0 set must be there itself, no fallbacks.
     */
    static List<String> missingAnimations(CelestialBoss boss, Set<String> names, boolean strict) {
        Set<String> missing = new LinkedHashSet<>();
        for (BossAttack a : boss.moveset()) {
            if (!a.isAnimated()) continue;
            if (!names.contains(a.animationName())) missing.add(a.animationName());
            if (a.skipsWindupInChain() && !names.contains(a.chainAnimationName())) missing.add(a.chainAnimationName());
        }
        List<String> chained = new ArrayList<>(boss.fullAnimationNames());
        chained.add(BossAi.GROUNDING_PULSE.animationName());
        for (String name : chained) {
            List<String> chain = boss.animationChain(name);
            if (BossAnimations.pick(chain, names::contains) == null) missing.add(String.join(" / ", chain));
        }
        if (strict) {
            for (String name : boss.fullAnimationNames()) {
                if (!names.contains(name)) missing.add(name);
            }
        }
        return new ArrayList<>(missing);
    }

    /**
     * Every boss's animation file (assets/celestialascent/animations/entity/&lt;entity id&gt;.animation.json) has its attacks'
     * animations, the chained links', the 1.x base set its fallbacks lead to, and, once converted, the full 2.0 set;
     * every minion's has the minion set ({@link BossMinion#ANIMATIONS}). Each boss and minion of the mod is found in the
     * entity registry, so a new one is checked too.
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
            Set<String> names = animationNames(id.getPath());
            if (names == null) {
                problems.add(id + ": no animation file");
                continue;
            }
            if (e instanceof CelestialBoss boss) {
                bosses++;
                attacks += boss.moveset().size();
                List<String> missing = missingAnimations(boss, names, boss.fullAnimationSet());
                if (!missing.isEmpty()) problems.add(id + (boss.fullAnimationSet() ? " (converted)" : "") + " lacks " + missing);
            } else {
                minions++;
                List<String> missing = new ArrayList<>(BossMinion.ANIMATIONS);
                missing.removeAll(names);
                if (!missing.isEmpty()) problems.add(id + " (minion) lacks " + missing);
            }
        }
        CoreTests.eq(h, BOSSES, bosses, "bosses checked");
        h.assertTrue(minions >= 1, "at least one minion checked, was " + minions);
        h.assertTrue(attacks >= 4 * BOSSES, "attacks checked, was " + attacks);
        CoreTests.eq(h, List.of(), problems, "animation files");
        h.succeed();
    }

    /**
     * The checker cannot pass by checking nothing: with an animation file of the 1.x set only (idle, the move, death,
     * phase and the attacks), the strict check of a converted boss reports exactly the rest of the 2.0 set, while the
     * lenient one is satisfied (every fallback leads somewhere). An unconverted boss's own file fails the strict check. An
     * attack without its animation is reported, and so is a chained link without its "_chain"; a file without "phase"
     * breaks the stagger's, the stage changes' and the grounding pulse's fallbacks.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void strictAnimationCheckIsNotVacuous(GameTestHelper h) {
        CelestialBoss titan = Titans.FROST_TITAN.get().create(h.getLevel());
        String move = titan.moveAnimationName();
        Set<String> legacy = new HashSet<>(List.of("idle", move, "death", "phase"));
        for (BossAttack a : titan.moveset()) legacy.add(a.animationName());

        CoreTests.eq(h, List.of(), missingAnimations(titan, legacy, false), "lenient check of the 1.x set");
        CoreTests.eq(h, List.of("idle_p2", "idle_p3", move + "_p2", move + "_p3", "intro", "phase2", "phase3", "stagger"),
                missingAnimations(titan, legacy, true), "strict check of the 1.x set");

        // While a boss of the mod is still unconverted (until every lane is done), its own file fails the strict check.
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = EntityType.getKey(type);
            if (!id.getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss boss) || boss.fullAnimationSet()) continue;
            Set<String> own = animationNames(id.getPath());
            CoreTests.eq(h, List.of(), missingAnimations(boss, own, false), id + ", lenient");
            h.assertFalse(missingAnimations(boss, own, true).isEmpty(), id + " fails the strict check");
            break;
        }

        CelestialBoss probe = Titans.FROST_TITAN.get().create(h.getLevel());
        probe.addAttack(BossAttack.of("anim_probe").windup(5).active(1).chainSkipsWindup());
        CoreTests.eq(h, List.of("attack.anim_probe", "attack.anim_probe_chain"), missingAnimations(probe, legacy, false),
                "an attack without its animations");

        Set<String> noPhase = new HashSet<>(legacy);
        noPhase.remove("phase");
        CoreTests.eq(h, List.of("phase2 / phase", "phase3 / phase", "stagger / phase", "attack.grounding_pulse / phase"),
                missingAnimations(titan, noPhase, false), "fallbacks without \"phase\"");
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "boss_animation")
    public static void animationStatePriorities(GameTestHelper h) {
        ServerPlayer[] p = {null};
        CelestialBoss boss = quietBoss(h, p, true);
        CelestialBoss fresh = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(2, 1, 2)); // plays its intro
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, AnimState.INTRO, fresh.animState(true), "a fresh boss in its intro");
            fresh.discard();
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "standing");
            CoreTests.eq(h, AnimState.MOVE, boss.animState(true), "walking");
            boss.forceAttack("slam", p[0]);
            CoreTests.eq(h, AnimState.ATTACK, boss.animState(true), "attacking");
        });
        int slamEnd = 2 + boss.attack("slam").duration() + 2;
        h.runAfterDelay(slamEnd, () -> {
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "after the attack");
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(p[0], p[0]), (float) (0.07 * boss.effectiveMaxHealth()));
        });
        h.runAfterDelay(slamEnd + 2, () -> {
            h.assertTrue(boss.isStaggered(), "a 7% hit staggers");
            CoreTests.eq(h, AnimState.STAGGER, boss.animState(true), "staggered (walking does not matter)");
        });
        int staggerEnd = slamEnd + 2 + CelestialBoss.STAGGER_TICKS + 2;
        h.runAfterDelay(staggerEnd, () -> {
            h.assertFalse(boss.isStaggered(), "the stagger is over");
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "after the stagger");
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        h.runAfterDelay(staggerEnd + 2, () -> CoreTests.eq(h, AnimState.TRANSITION, boss.animState(true), "changing stage"));
        int sceneEnd = staggerEnd + 2 + CelestialBoss.TRANSITION_TICKS + 2;
        h.runAfterDelay(sceneEnd, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            CoreTests.eq(h, AnimState.IDLE, boss.animState(false), "after the stage change");
            boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, AnimState.DEATH, boss.animState(true), "dying");
            CoreTests.cleanUp(h, boss, p[0]); // its minions (from the stage change) go with it
            h.succeed();
        });
    }

    /** The base and scene animations a stage plays: "idle_p2" in stage 2, "walk_p3" in stage 3, the plain names in stage 1. */
    @GameTest(template = CoreTests.FLOOR)
    public static void phaseVariantNames(GameTestHelper h) {
        CoreTests.eq(h, "idle", CelestialBoss.phaseVariant("idle", 0), "stage 1 idle");
        CoreTests.eq(h, "idle_p2", CelestialBoss.phaseVariant("idle", 1), "stage 2 idle");
        CoreTests.eq(h, "walk_p3", CelestialBoss.phaseVariant("walk", 2), "stage 3 walk");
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = "boss_animation")
    public static void hurtFlinchCooldown(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 1, 8));
        boss.skipIntro();
        boss.setNoAi(true);
        var src = boss.damageSources().generic();
        CoreTests.eq(h, 0f, CelestialBoss.flinchCurve(0), "the curve at the hit");
        CoreTests.eq(h, 0f, CelestialBoss.flinchCurve(CelestialBoss.FLINCH_TICKS), "the curve at its end");
        h.assertTrue(CelestialBoss.flinchCurve(CelestialBoss.FLINCH_RISE) > 0.99f, "the curve peaks at its rise");
        h.assertTrue(CelestialBoss.FLINCH_TICKS <= CelestialBoss.FLINCH_COOLDOWN, "a flinch ends before the next may start");
        int[] start = {0};
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, 0f, boss.flinch(0.5f), "no flinch before a hit");
            boss.handleDamageEvent(src);
            start[0] = boss.tickCount;
        });
        h.runAfterDelay(3, () -> h.assertTrue(boss.flinch(0.5f) > 0.5f, "flinching just after the hit, " + boss.flinch(0.5f)));
        h.runAfterDelay(6, () -> boss.handleDamageEvent(src)); // within the cooldown: ignored
        h.runAfterDelay(2 + CelestialBoss.FLINCH_TICKS + 1, () -> {
            CoreTests.eq(h, 0f, boss.flinch(0.5f), "the flinch is over (the second hit did not restart it)");
        });
        h.runAfterDelay(2 + CelestialBoss.FLINCH_COOLDOWN + 1, () -> boss.handleDamageEvent(src));
        h.runAfterDelay(2 + CelestialBoss.FLINCH_COOLDOWN + 2, () -> {
            h.assertTrue(boss.flinch(0.5f) > 0.5f, "a hit after the cooldown flinches again, " + boss.flinch(0.5f));
            boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE);
            CoreTests.eq(h, 0f, boss.flinch(0.5f), "no flinch while dying");
            boss.discard();
            h.succeed();
        });
    }
}
